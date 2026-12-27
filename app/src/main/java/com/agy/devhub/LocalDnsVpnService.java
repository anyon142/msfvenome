package com.agy.devhub;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.net.VpnService;
import android.os.Build;
import android.os.Environment;
import android.os.ParcelFileDescriptor;

import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.Socket;
import java.net.UnknownHostException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import javax.net.SocketFactory;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * Non-Root Local Loopback VpnService:
 * - Intercepts device DNS queries on 10.88.0.1:53 without dropping regular TCP/UDP flows.
 * - Filters against FilterListManager (55k tracker/ad/malware rules) returning NXDOMAIN instantly.
 * - Records every queried & blocked domain live and buffers raw IPv4 packets for Wireshark .pcap export.
 */
public class LocalDnsVpnService extends VpnService {

    public static final String ACTION_START = "com.agy.devhub.LOCAL_VPN_START";
    public static final String ACTION_STOP = "com.agy.devhub.LOCAL_VPN_STOP";
    private static final String CHANNEL_ID = "msf_local_vpn_fw";
    private static final int NOTIF_ID = 3209;
    private static final int MAX_LOG_ENTRIES = 250;
    private static final int MAX_PCAP_PACKETS = 600;

    public static final class DnsQueryLog {
        public final String time;
        public final String domain;
        public final boolean blocked;
        public final long rttMs;
        public final String tag;

        public DnsQueryLog(String time, String domain, boolean blocked, long rttMs, String tag) {
            this.time = time;
            this.domain = domain;
            this.blocked = blocked;
            this.rttMs = rttMs;
            this.tag = tag;
        }
    }

    private static final class PcapFrame {
        final long timeMs;
        final byte[] ipPacket;

        PcapFrame(long timeMs, byte[] ipPacket) {
            this.timeMs = timeMs;
            this.ipPacket = ipPacket;
        }
    }

    public static volatile boolean isRunning = false;
    public static volatile long totalQueries = 0;
    public static volatile long totalBlocked = 0;
    public static volatile String upstreamDnsIp = "1.1.1.1";
    public static volatile boolean useDohUpstream = true;
    private static final String PREF_CUSTOM_BLOCK = "vpn_custom_block_domains";
    private static final String PREF_CUSTOM_ALLOW = "vpn_custom_allow_domains";
    private OkHttpClient dohClient;

    private static final LinkedList<DnsQueryLog> LOG_BUFFER = new LinkedList<>();
    private static final LinkedList<PcapFrame> PCAP_BUFFER = new LinkedList<>();
    private static final Object LOCK = new Object();

    private ParcelFileDescriptor tunInterface;
    private ExecutorService forwardPool;
    private Thread readerThread;

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopVpn();
            stopSelf();
            return START_NOT_STICKY;
        }
        String up = intent != null ? intent.getStringExtra("upstream_dns") : null;
        if (up != null && !up.trim().isEmpty()) {
            upstreamDnsIp = up.trim();
        }
        startAsForeground();
        FilterListManager.get(this).reloadFromDisk();
        ensurePrivateDnsDoesNotBypassVpn();
        startTunLoop();
        return START_STICKY;
    }

    private void ensurePrivateDnsDoesNotBypassVpn() {
        try {
            String mode = android.provider.Settings.Global.getString(getContentResolver(), "private_dns_mode");
            if ("hostname".equals(mode)) {
                if (checkSelfPermission(android.Manifest.permission.WRITE_SECURE_SETTINGS)
                        == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                    android.provider.Settings.Global.putString(getContentResolver(), "private_dns_mode", "off");
                }
            }
        } catch (Throwable ignored) {}
    }

    @Override
    public void onDestroy() {
        stopVpn();
        super.onDestroy();
    }

    public static List<DnsQueryLog> getRecentLogs() {
        synchronized (LOCK) {
            return new ArrayList<>(LOG_BUFFER);
        }
    }

    public static int getPcapBufferedCount() {
        synchronized (LOCK) {
            return PCAP_BUFFER.size();
        }
    }

    public static void clearBuffers() {
        synchronized (LOCK) {
            LOG_BUFFER.clear();
            PCAP_BUFFER.clear();
            totalQueries = 0;
            totalBlocked = 0;
        }
    }

    public static File exportPcapToCaptures(Context ctx) throws Exception {
        List<PcapFrame> snap;
        synchronized (LOCK) {
            snap = new ArrayList<>(PCAP_BUFFER);
        }
        File base = Environment.getExternalStorageDirectory();
        File capDir = new File(base, "MSFVENOME/Captures");
        if (!capDir.exists() && !capDir.mkdirs()) {
            capDir = new File(ctx.getFilesDir(), "captures");
            if (!capDir.exists()) capDir.mkdirs();
        }
        String stamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        File out = new File(capDir, "msf_dns_" + stamp + ".pcap");

        // Little-endian standard libpcap with LINKTYPE_RAW (101 = Raw IPv4)
        ByteBuffer hdr = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN);
        hdr.putInt(0xa1b2c3d4);
        hdr.putShort((short) 2);
        hdr.putShort((short) 4);
        hdr.putInt(0);
        hdr.putInt(0);
        hdr.putInt(65535);
        hdr.putInt(101); // LINKTYPE_RAW

        try (DataOutputStream dos = new DataOutputStream(new FileOutputStream(out))) {
            dos.write(hdr.array());
            for (PcapFrame pf : snap) {
                int sec = (int) (pf.timeMs / 1000L);
                int usec = (int) ((pf.timeMs % 1000L) * 1000L);
                ByteBuffer rec = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN);
                rec.putInt(sec);
                rec.putInt(usec);
                rec.putInt(pf.ipPacket.length);
                rec.putInt(pf.ipPacket.length);
                dos.write(rec.array());
                dos.write(pf.ipPacket);
            }
        }
        return out;
    }

    private void startAsForeground() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null && Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL_ID, "MSFVENOME DNS Firewall & PCAP", NotificationManager.IMPORTANCE_LOW);
            nm.createNotificationChannel(ch);
        }
        Intent openApp = new Intent(this, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(this, 12, openApp, PendingIntent.FLAG_IMMUTABLE);
        Notification n = (Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this))
                .setSmallIcon(R.drawable.ic_vec_vpn)
                .setContentTitle("MSFVENOME Local DNS Firewall")
                .setContentText("Filtering trackers via 55k Shield & capturing DNS PCAP")
                .setContentIntent(pi)
                .setOngoing(true)
                .build();
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        } else {
            startForeground(NOTIF_ID, n);
        }
    }

    public static boolean isDohUpstreamEnabled(Context ctx) {
        return ctx.getSharedPreferences("devhub_prefs", Context.MODE_PRIVATE)
                .getBoolean("vpn_use_doh_upstream", true);
    }

    public static void setDohUpstreamEnabled(Context ctx, boolean on) {
        useDohUpstream = on;
        ctx.getSharedPreferences("devhub_prefs", Context.MODE_PRIVATE)
                .edit().putBoolean("vpn_use_doh_upstream", on).apply();
    }

    public static Set<String> getCustomBlockSet(Context ctx) {
        return new HashSet<>(ctx.getSharedPreferences("devhub_prefs", Context.MODE_PRIVATE)
                .getStringSet(PREF_CUSTOM_BLOCK, Collections.emptySet()));
    }

    public static Set<String> getCustomAllowSet(Context ctx) {
        return new HashSet<>(ctx.getSharedPreferences("devhub_prefs", Context.MODE_PRIVATE)
                .getStringSet(PREF_CUSTOM_ALLOW, Collections.emptySet()));
    }

    public static void toggleCustomBlock(Context ctx, String domain) {
        if (domain == null || domain.trim().isEmpty()) return;
        String d = domain.trim().toLowerCase(Locale.ROOT);
        SharedPreferences sp = ctx.getSharedPreferences("devhub_prefs", Context.MODE_PRIVATE);
        Set<String> blk = getCustomBlockSet(ctx);
        Set<String> alw = getCustomAllowSet(ctx);
        if (blk.contains(d)) blk.remove(d);
        else {
            blk.add(d);
            alw.remove(d);
        }
        sp.edit().putStringSet(PREF_CUSTOM_BLOCK, blk).putStringSet(PREF_CUSTOM_ALLOW, alw).apply();
    }

    public static void toggleCustomAllow(Context ctx, String domain) {
        if (domain == null || domain.trim().isEmpty()) return;
        String d = domain.trim().toLowerCase(Locale.ROOT);
        SharedPreferences sp = ctx.getSharedPreferences("devhub_prefs", Context.MODE_PRIVATE);
        Set<String> blk = getCustomBlockSet(ctx);
        Set<String> alw = getCustomAllowSet(ctx);
        if (alw.contains(d)) alw.remove(d);
        else {
            alw.add(d);
            blk.remove(d);
        }
        sp.edit().putStringSet(PREF_CUSTOM_BLOCK, blk).putStringSet(PREF_CUSTOM_ALLOW, alw).apply();
    }

    public static String classifyDomainTag(String qname) {
        if (qname == null || qname.isEmpty()) return "CLEAN";
        String d = qname.toLowerCase(Locale.ROOT);
        // DNS Tunneling / DGA Anomaly check: long leftmost label with high Shannon entropy
        int dot = d.indexOf('.');
        String leftLabel = dot > 0 ? d.substring(0, dot) : d;
        if (leftLabel.length() >= 28 && shannonEntropy(leftLabel) >= 3.85) {
            return "DNS_TUNNEL";
        }
        if (d.contains("nip.io") || d.contains("xip.io") || d.contains("sslip.io") || d.contains("rebind")) {
            return "REBIND";
        }
        if (d.contains("doubleclick") || d.contains("adservice") || d.contains("admob") || d.contains("ads.") || d.contains("unityads")) {
            return "AD";
        }
        if (d.contains("telemetry") || d.contains("analytics") || d.contains("metrics") || d.contains("crashlytics")
                || d.contains("app-measurement") || d.contains("mixpanel") || d.contains("branch.io") || d.contains("appsflyer")) {
            return "TELEMETRY";
        }
        if (d.contains("pixel.") || d.contains("track") || d.contains("beacon") || d.contains("sentry")) {
            return "TRACKER";
        }
        if (d.contains("graph.facebook") || d.contains("graph.instagram") || d.contains("tiktokv") || d.contains("snapchat")) {
            return "SOCIAL";
        }
        return "CLEAN";
    }

    private static double shannonEntropy(String s) {
        int[] freq = new int[128];
        int len = s.length();
        for (int i = 0; i < len; i++) {
            char c = s.charAt(i);
            if (c < 128) freq[c]++;
        }
        double e = 0.0;
        double log2 = Math.log(2.0);
        for (int f : freq) {
            if (f == 0) continue;
            double p = (double) f / len;
            e -= p * (Math.log(p) / log2);
        }
        return e;
    }

    private boolean isDomainBlockedEffective(String qname) {
        if (qname == null || qname.isEmpty()) return false;
        String d = qname.toLowerCase(Locale.ROOT);
        if (getCustomAllowSet(this).contains(d)) return false;
        if (getCustomBlockSet(this).contains(d)) return true;
        return FilterListManager.get(this).isDomainBlocked(d);
    }

    private synchronized OkHttpClient getProtectedDohClient() {
        if (dohClient != null) return dohClient;
        SocketFactory sf = new SocketFactory() {
            private final SocketFactory def = SocketFactory.getDefault();
            @Override public Socket createSocket() throws IOException {
                Socket s = def.createSocket();
                protect(s);
                return s;
            }
            @Override public Socket createSocket(String h, int p) throws IOException, UnknownHostException {
                Socket s = createSocket();
                s.connect(new java.net.InetSocketAddress(h, p));
                return s;
            }
            @Override public Socket createSocket(String h, int p, InetAddress lh, int lp) throws IOException {
                Socket s = createSocket();
                s.bind(new java.net.InetSocketAddress(lh, lp));
                s.connect(new java.net.InetSocketAddress(h, p));
                return s;
            }
            @Override public Socket createSocket(InetAddress h, int p) throws IOException {
                Socket s = createSocket();
                s.connect(new java.net.InetSocketAddress(h, p));
                return s;
            }
            @Override public Socket createSocket(InetAddress h, int p, InetAddress lh, int lp) throws IOException {
                Socket s = createSocket();
                s.bind(new java.net.InetSocketAddress(lh, lp));
                s.connect(new java.net.InetSocketAddress(h, p));
                return s;
            }
        };
        dohClient = new OkHttpClient.Builder()
                .socketFactory(sf)
                .connectTimeout(3500, TimeUnit.MILLISECONDS)
                .readTimeout(3500, TimeUnit.MILLISECONDS)
                .build();
        return dohClient;
    }

    private synchronized void startTunLoop() {
        useDohUpstream = isDohUpstreamEnabled(this);
        if (isRunning && tunInterface != null) return;
        try {
            Builder b = new Builder();
            b.setSession("MSFVENOME DNS Firewall");
            b.setMtu(1500);
            b.addAddress("10.88.0.2", 32);
            b.addAddress("fd00:10:88::2", 128);
            b.addDnsServer("10.88.0.1");
            b.addRoute("10.88.0.1", 32);
            b.addRoute("fd00:10:88::", 48);
            try {
                b.addDisallowedApplication(getPackageName());
            } catch (Throwable ignored) {
            }
            tunInterface = b.establish();
            if (tunInterface == null) {
                isRunning = false;
                return;
            }
            isRunning = true;
            forwardPool = Executors.newFixedThreadPool(6);

            final ParcelFileDescriptor pfd = tunInterface;
            final FileOutputStream tunOut = new FileOutputStream(pfd.getFileDescriptor());
            final FileInputStream tunIn = new FileInputStream(pfd.getFileDescriptor());

            readerThread = new Thread(() -> {
                byte[] buf = new byte[4096];
                while (isRunning) {
                    try {
                        int n = tunIn.read(buf);
                        if (n <= 0) {
                            Thread.sleep(15);
                            continue;
                        }
                        byte[] pkt = Arrays.copyOf(buf, n);
                        handleTunPacket(pkt, tunOut);
                    } catch (Throwable t) {
                        if (!isRunning) break;
                    }
                }
            }, "msf_vpn_tun_reader");
            readerThread.start();
        } catch (Throwable t) {
            isRunning = false;
        }
    }

    private synchronized void stopVpn() {
        isRunning = false;
        try {
            if (tunInterface != null) {
                tunInterface.close();
                tunInterface = null;
            }
        } catch (Throwable ignored) {
        }
        if (forwardPool != null) {
            forwardPool.shutdownNow();
            forwardPool = null;
        }
        if (readerThread != null) {
            readerThread.interrupt();
            readerThread = null;
        }
    }

    private void handleTunPacket(byte[] pkt, FileOutputStream tunOut) {
        if (pkt.length < 28) return;
        int ver = (pkt[0] >> 4) & 0xF;
        if (ver != 4) return;
        int ihl = (pkt[0] & 0xF) * 4;
        if (ihl < 20 || pkt.length < ihl + 8) return;
        int proto = pkt[9] & 0xFF;
        if (proto != 17) return; // UDP only

        int srcPort = ((pkt[ihl] & 0xFF) << 8) | (pkt[ihl + 1] & 0xFF);
        int dstPort = ((pkt[ihl + 2] & 0xFF) << 8) | (pkt[ihl + 3] & 0xFF);
        if (dstPort != 53) return;

        int udpLen = ((pkt[ihl + 4] & 0xFF) << 8) | (pkt[ihl + 5] & 0xFF);
        int dnsOffset = ihl + 8;
        int dnsLen = Math.min(pkt.length - dnsOffset, Math.max(0, udpLen - 8));
        if (dnsLen < 12) return;

        byte[] dnsQuery = Arrays.copyOfRange(pkt, dnsOffset, dnsOffset + dnsLen);
        byte[] srcIp = Arrays.copyOfRange(pkt, 12, 16);
        byte[] dstIp = Arrays.copyOfRange(pkt, 16, 20);
        String qname = parseDnsQname(dnsQuery);

        recordPcap(pkt);
        totalQueries++;

        String tag = classifyDomainTag(qname);
        boolean blocked = isDomainBlockedEffective(qname);
        if (blocked) {
            totalBlocked++;
            FilterListManager.get(this).recordBlockedHit(qname, "DNS_VPN");
            recordDnsLog(qname, true, 0, getCustomBlockSet(this).contains(qname) ? "CUSTOM" : tag);
            byte[] nx = buildNxDomainResponse(dnsQuery);
            byte[] respIp = wrapIpv4Udp(dstIp, 53, srcIp, srcPort, nx);
            recordPcap(respIp);
            writeSafe(tunOut, respIp);
            return;
        }

        if (forwardPool != null && !forwardPool.isShutdown()) {
            forwardPool.execute(() -> {
                long t0 = System.currentTimeMillis();
                byte[] dnsResp = forwardDnsUpstream(dnsQuery);
                long rtt = System.currentTimeMillis() - t0;
                recordDnsLog(qname.isEmpty() ? "<query>" : qname, false, rtt, tag);
                if (dnsResp != null && dnsResp.length > 0) {
                    byte[] respIp = wrapIpv4Udp(dstIp, 53, srcIp, srcPort, dnsResp);
                    recordPcap(respIp);
                    writeSafe(tunOut, respIp);
                }
            });
        }
    }

    private static synchronized void writeSafe(FileOutputStream out, byte[] data) {
        try {
            out.write(data);
        } catch (Throwable ignored) {
        }
    }

    private byte[] forwardDnsUpstream(byte[] query) {
        if (useDohUpstream) {
            try {
                Request req = new Request.Builder()
                        .url("https://1.1.1.1/dns-query")
                        .header("Accept", "application/dns-message")
                        .header("Content-Type", "application/dns-message")
                        .post(RequestBody.create(query, MediaType.parse("application/dns-message")))
                        .build();
                try (Response resp = getProtectedDohClient().newCall(req).execute()) {
                    if (resp.isSuccessful() && resp.body() != null) {
                        byte[] ans = resp.body().bytes();
                        if (ans.length >= 12) return ans;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        try (DatagramSocket sock = new DatagramSocket()) {
            protect(sock);
            sock.setSoTimeout(3500);
            InetAddress up = InetAddress.getByName(upstreamDnsIp);
            sock.send(new DatagramPacket(query, query.length, up, 53));
            byte[] rx = new byte[2048];
            DatagramPacket p = new DatagramPacket(rx, rx.length);
            sock.receive(p);
            return Arrays.copyOf(rx, p.getLength());
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static String parseDnsQname(byte[] dns) {
        try {
            StringBuilder sb = new StringBuilder();
            int pos = 12;
            while (pos < dns.length) {
                int len = dns[pos++] & 0xFF;
                if (len == 0 || len > 63 || pos + len > dns.length) break;
                if (sb.length() > 0) sb.append('.');
                for (int i = 0; i < len; i++) {
                    sb.append((char) (dns[pos + i] & 0xFF));
                }
                pos += len;
            }
            return sb.toString().toLowerCase(Locale.ROOT);
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static byte[] buildNxDomainResponse(byte[] q) {
        byte[] r = Arrays.copyOf(q, q.length);
        if (r.length >= 12) {
            r[2] = (byte) ((q[2] & 0x01) | 0x81); // QR=1, keep RD
            r[3] = (byte) 0x83; // RA=1, RCODE=3 (NXDOMAIN)
            r[6] = 0;
            r[7] = 0;
            r[8] = 0;
            r[9] = 0;
            r[10] = 0;
            r[11] = 0;
        }
        return r;
    }

    private static byte[] wrapIpv4Udp(byte[] srcIp, int srcPort, byte[] dstIp, int dstPort, byte[] payload) {
        int udpLen = 8 + payload.length;
        int totalLen = 20 + udpLen;
        byte[] pkt = new byte[totalLen];
        pkt[0] = 0x45;
        pkt[2] = (byte) ((totalLen >> 8) & 0xFF);
        pkt[3] = (byte) (totalLen & 0xFF);
        pkt[8] = 64; // TTL
        pkt[9] = 17; // UDP
        System.arraycopy(srcIp, 0, pkt, 12, 4);
        System.arraycopy(dstIp, 0, pkt, 16, 4);

        // IPv4 header checksum
        int sum = 0;
        for (int i = 0; i < 20; i += 2) {
            if (i == 10) continue;
            sum += ((pkt[i] & 0xFF) << 8) | (pkt[i + 1] & 0xFF);
        }
        while ((sum >> 16) != 0) sum = (sum & 0xFFFF) + (sum >> 16);
        int ipCsum = (~sum) & 0xFFFF;
        pkt[10] = (byte) ((ipCsum >> 8) & 0xFF);
        pkt[11] = (byte) (ipCsum & 0xFF);

        // UDP header (checksum 0 valid for IPv4)
        pkt[20] = (byte) ((srcPort >> 8) & 0xFF);
        pkt[21] = (byte) (srcPort & 0xFF);
        pkt[22] = (byte) ((dstPort >> 8) & 0xFF);
        pkt[23] = (byte) (dstPort & 0xFF);
        pkt[24] = (byte) ((udpLen >> 8) & 0xFF);
        pkt[25] = (byte) (udpLen & 0xFF);
        System.arraycopy(payload, 0, pkt, 28, payload.length);
        return pkt;
    }

    private static void recordDnsLog(String domain, boolean blocked, long rtt, String tag) {
        String ts = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date());
        synchronized (LOCK) {
            LOG_BUFFER.addFirst(new DnsQueryLog(ts, domain, blocked, rtt, tag));
            while (LOG_BUFFER.size() > MAX_LOG_ENTRIES) {
                LOG_BUFFER.removeLast();
            }
        }
    }

    private static void recordPcap(byte[] ipPacket) {
        synchronized (LOCK) {
            PCAP_BUFFER.addLast(new PcapFrame(System.currentTimeMillis(), ipPacket));
            while (PCAP_BUFFER.size() > MAX_PCAP_PACKETS) {
                PCAP_BUFFER.removeFirst();
            }
        }
    }
}
