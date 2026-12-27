package com.agy.devhub;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.Socket;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Root-free Local Wi-Fi / LAN Subnet Device & Open Port Scanner.
 */
public final class LanScannerDialog {

    private static final int[] PROBE_PORTS = {22, 80, 443, 445, 5555, 8080, 3389};
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private LanScannerDialog() {
    }

    public static void showDialog(Activity activity, boolean ar) {
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);

        String localIp = findLocalIpv4();
        String prefix = localIp.contains(".") ? localIp.substring(0, localIp.lastIndexOf('.') + 1) : "";

        LinearLayout infoCard = UiKit.makeCard(activity, 12, 11);
        TextView ipTv = new TextView(activity);
        ipTv.setText(Strings.t(ar,
                localIp.isEmpty() ? "غير متصل بشبكة محلية Wi-Fi/LAN" : "عنوان جهازك: " + localIp + " | النطاق: " + prefix + "0/24",
                localIp.isEmpty() ? "No active IPv4 LAN interface" : "Local IP: " + localIp + " | Subnet: " + prefix + "0/24"));
        ipTv.setTextColor(localIp.isEmpty() ? UiKit.ACCENT_DANGER : UiKit.ACCENT_GREEN);
        ipTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        ipTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        infoCard.addView(ipTv);

        TextView statusTv = new TextView(activity);
        statusTv.setText(Strings.t(ar, "اضغط بدء الفحص لاكتشاف الأجهزة المتصلة والمنافذ المفتوحة (22, 80, 443, 445, 5555, 8080).",
                "Tap Start Scan to discover live LAN hosts and open ports (22, 80, 443, 445, 5555, 8080)."));
        statusTv.setTextColor(UiKit.TEXT_SUB);
        statusTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        statusTv.setPadding(0, UiKit.dp(activity, 4), 0, UiKit.dp(activity, 8));
        infoCard.addView(statusTv);

        LinearLayout resultsHost = new LinearLayout(activity);
        resultsHost.setOrientation(LinearLayout.VERTICAL);

        TextView scanBtn = UiKit.makePill(activity, Strings.t(ar, "بدء فحص الشبكة (/24)", "Start LAN /24 Scan"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 12f, 10);
        scanBtn.setGravity(Gravity.CENTER);
        infoCard.addView(scanBtn);
        root.addView(infoCard);
        root.addView(resultsHost);

        final boolean[] scanning = {false};
        scanBtn.setOnClickListener(v -> {
            if (prefix.isEmpty() || scanning[0]) return;
            scanning[0] = true;
            scanBtn.setEnabled(false);
            resultsHost.removeAllViews();
            statusTv.setText(Strings.t(ar, "جاري فحص 254 عنوان IP...", "Probing 254 hosts concurrently..."));

            AtomicInteger done = new AtomicInteger(0);
            AtomicInteger found = new AtomicInteger(0);
            ExecutorService pool = Executors.newFixedThreadPool(24);
            for (int host = 1; host <= 254; host++) {
                final String ip = prefix + host;
                pool.submit(() -> {
                    boolean alive = false;
                    List<Integer> open = new ArrayList<>();
                    try {
                        InetAddress addr = InetAddress.getByName(ip);
                        if (addr.isReachable(180)) alive = true;
                    } catch (Throwable ignored) {
                    }
                    for (int p : PROBE_PORTS) {
                        try (Socket s = new Socket()) {
                            s.connect(new InetSocketAddress(ip, p), 140);
                            open.add(p);
                            alive = true;
                        } catch (Throwable ignored) {
                        }
                    }
                    if (alive) {
                        found.incrementAndGet();
                        final boolean isSelf = ip.equals(localIp);
                        MAIN.post(() -> {
                            LinearLayout row = UiKit.makeCard(activity, 10, 9);
                            TextView t = new TextView(activity);
                            t.setText(ip + (isSelf ? "  [THIS DEVICE]" : ""));
                            t.setTextColor(isSelf ? UiKit.ACCENT_BLUE : UiKit.TEXT_MAIN);
                            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
                            t.setTypeface(Typeface.MONOSPACE);
                            row.addView(t);

                            TextView pTv = new TextView(activity);
                            pTv.setText(open.isEmpty()
                                    ? Strings.t(ar, "مستجيب (لا توجد منافذ شائعة مفتوحة)", "Reachable (common TCP ports filtered)")
                                    : ("Open TCP: " + joinInts(open)));
                            pTv.setTextColor(open.isEmpty() ? UiKit.TEXT_SUB : UiKit.ACCENT_GREEN);
                            pTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
                            row.addView(pTv);
                            resultsHost.addView(row);
                        });
                    }
                    int d = done.incrementAndGet();
                    if (d % 16 == 0 || d == 254) {
                        MAIN.post(() -> statusTv.setText(Strings.t(ar,
                                "التقدم: " + d + "/254  |  أجهزة نشطة: " + found.get(),
                                "Progress: " + d + "/254  |  Live hosts: " + found.get())));
                    }
                });
            }
            new Thread(() -> {
                pool.shutdown();
                try {
                    pool.awaitTermination(20, TimeUnit.SECONDS);
                } catch (InterruptedException ignored) {
                }
                MAIN.post(() -> {
                    scanning[0] = false;
                    scanBtn.setEnabled(true);
                    statusTv.setText(Strings.t(ar,
                            "اكتمل الفحص — الأجهزة المكتشفة: " + found.get(),
                            "Scan complete — Live hosts found: " + found.get()));
                });
            }).start();
        });

        UiKit.showStyledModal(
                activity,
                Strings.t(ar, "فاحص الشبكة المحلية (LAN Scanner)", "Local Wi-Fi / LAN Scanner"),
                Strings.t(ar, "كشف الأجهزة والمنافذ المفتوحة على الشبكة المتصلة بدون روت",
                        "Rootless subnet discovery & TCP service port probe"),
                root,
                Strings.t(ar, "إغلاق", "Close")
        );
    }

    private static String findLocalIpv4() {
        try {
            for (NetworkInterface nif : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!nif.isUp() || nif.isLoopback()) continue;
                for (InetAddress addr : Collections.list(nif.getInetAddresses())) {
                    if (addr instanceof Inet4Address && addr.isSiteLocalAddress()) {
                        return addr.getHostAddress();
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    private static String joinInts(List<Integer> list) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append(list.get(i));
        }
        return sb.toString();
    }
}
