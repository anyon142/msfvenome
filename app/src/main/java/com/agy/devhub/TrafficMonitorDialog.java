package com.agy.devhub;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.VpnService;
import android.os.Build;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Advanced Non-Root Traffic Monitor, Local Loopback VpnService Firewall + PCAP Exporter,
 * and Live Per-App /proc/net Socket Attribution Inspector (via Shizuku).
 */
public final class TrafficMonitorDialog {

    public static final int REQ_LOCAL_VPN_PREPARE = 4421;

    private static int streamFilter = 0; // 0=All, 1=Blocked Only, 2=Trackers/Telemetry/Ads

    private TrafficMonitorDialog() {
    }

    public static void startLocalVpnAfterPrepare(Activity activity) {
        Intent i = new Intent(activity, LocalDnsVpnService.class);
        i.setAction(LocalDnsVpnService.ACTION_START);
        if (Build.VERSION.SDK_INT >= 26) activity.startForegroundService(i);
        else activity.startService(i);
    }

    public static void show(Activity activity, ShizukuHelper shizuku, boolean ar, Runnable onChanged) {
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);

        final int[] tab = {0}; // 0=Local VPN + PCAP, 1=Per-App Live Sockets
        LinearLayout tabRow = new LinearLayout(activity);
        tabRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tLp.bottomMargin = UiKit.dp(activity, 10);
        tabRow.setLayoutParams(tLp);
        body.addView(tabRow);

        LinearLayout host = new LinearLayout(activity);
        host.setOrientation(LinearLayout.VERTICAL);
        body.addView(host);

        Runnable[] renderTabs = new Runnable[1];
        Runnable[] renderBody = new Runnable[1];

        renderTabs[0] = () -> {
            tabRow.removeAllViews();
            String[] labels = {
                    Strings.t(ar, "راصد VPN و PCAP", "DNS Firewall & PCAP"),
                    Strings.t(ar, "اتصالات التطبيقات الحية", "Per-App Live Sockets")
            };
            for (int i = 0; i < 2; i++) {
                int idx = i;
                boolean sel = tab[0] == idx;
                TextView p = UiKit.makePill(activity, labels[i],
                        sel ? UiKit.ACCENT_BLUE : UiKit.BG_CARD_ALT,
                        sel ? Color.TRANSPARENT : UiKit.BORDER,
                        sel ? Color.WHITE : UiKit.TEXT_SUB,
                        11.5f, 10);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                if (i == 0) lp.setMarginEnd(UiKit.dp(activity, 6));
                p.setLayoutParams(lp);
                p.setOnClickListener(v -> {
                    tab[0] = idx;
                    renderTabs[0].run();
                    renderBody[0].run();
                });
                tabRow.addView(p);
            }
        };

        renderBody[0] = () -> {
            host.removeAllViews();
            if (tab[0] == 0) {
                buildLocalVpnPcapTab(activity, ar, host, () -> {
                    renderBody[0].run();
                    if (onChanged != null) onChanged.run();
                });
            } else {
                buildAppSocketsTab(activity, shizuku, ar, host);
            }
        };

        renderTabs[0].run();
        renderBody[0].run();

        UiKit.showStyledModal(
                activity,
                Strings.t(ar, "راصد الشبكة الجنائي و PCAP", "Traffic Forensics & Local Firewall"),
                Strings.t(ar, "مراقبة النطاقات وحجب المتتبعات محلياً + فحص اتصالات كل تطبيق",
                        "Local VpnService DNS Sinkhole, Wireshark .pcap & live app sockets"),
                body,
                Strings.t(ar, "إغلاق", "Close")
        );
    }

    private static void buildLocalVpnPcapTab(Activity activity, boolean ar, LinearLayout host, Runnable refresh) {
        boolean running = LocalDnsVpnService.isRunning;

        LinearLayout statCard = UiKit.makeCard(activity, false);
        TextView statTv = new TextView(activity);
        statTv.setTextColor(running ? UiKit.ACCENT_GREEN : UiKit.TEXT_MAIN);
        statTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        statTv.setTypeface(Typeface.MONOSPACE);
        statTv.setLineSpacing(UiKit.dp(activity, 3), 1f);
        boolean dohOn = LocalDnsVpnService.isDohUpstreamEnabled(activity);
        statTv.setText(
                Strings.t(ar, "الحالة: ", "Status: ") + (running ? "ACTIVE (10.88.0.1)" : "STOPPED")
                        + " • " + (dohOn ? "DoH 1.1.1.1" : ("UDP " + LocalDnsVpnService.upstreamDnsIp)) + "\n"
                        + Strings.t(ar, "الاستعلامات المسجلة: ", "Logged DNS Queries: ") + LocalDnsVpnService.totalQueries + "\n"
                        + Strings.t(ar, "النطاقات المحجوبة: ", "Blocked Domains: ") + LocalDnsVpnService.totalBlocked
                        + " (" + LocalDnsVpnService.getCustomBlockSet(activity).size() + " custom)\n"
                        + Strings.t(ar, "الحزم الجاهزة لـ PCAP: ", "Buffered PCAP Frames: ") + LocalDnsVpnService.getPcapBufferedCount()
        );
        statCard.addView(statTv);

        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rLp.topMargin = UiKit.dp(activity, 10);
        row.setLayoutParams(rLp);

        TextView toggleBtn = UiKit.makePill(activity,
                running ? Strings.t(ar, "إيقاف الجدار المحلي", "Stop Local VPN")
                        : Strings.t(ar, "تشغيل الجدار + التسجيل", "Start Local Firewall"),
                running ? UiKit.ACCENT_DANGER : UiKit.ACCENT_GREEN, Color.TRANSPARENT, Color.WHITE, 11.5f, 9);
        LinearLayout.LayoutParams b1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        b1.setMarginEnd(UiKit.dp(activity, 6));
        toggleBtn.setOnClickListener(v -> {
            if (running) {
                Intent stop = new Intent(activity, LocalDnsVpnService.class);
                stop.setAction(LocalDnsVpnService.ACTION_STOP);
                activity.startService(stop);
                statCard.postDelayed(refresh, 300);
            } else {
                Intent prep = VpnService.prepare(activity);
                if (prep != null) {
                    activity.startActivityForResult(prep, REQ_LOCAL_VPN_PREPARE);
                } else {
                    startLocalVpnAfterPrepare(activity);
                    statCard.postDelayed(refresh, 400);
                }
            }
        });
        row.addView(toggleBtn, b1);

        TextView pcapBtn = UiKit.makePill(activity,
                Strings.t(ar, "تصدير .pcap", "Export .pcap"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 11.5f, 9);
        pcapBtn.setOnClickListener(v -> {
            try {
                File out = LocalDnsVpnService.exportPcapToCaptures(activity);
                Toast.makeText(activity,
                        Strings.t(ar, "تم التصدير: ", "Exported: ") + out.getAbsolutePath(),
                        Toast.LENGTH_LONG).show();
            } catch (Throwable t) {
                Toast.makeText(activity, "Export failed: " + t.getMessage(), Toast.LENGTH_LONG).show();
            }
        });
        row.addView(pcapBtn);
        statCard.addView(row);

        TextView dohToggle = UiKit.makePill(activity,
                dohOn ? Strings.t(ar, "تشفير DoH داخل VPN: مفعّل (1.1.1.1 HTTPS)", "VPN Upstream DoH: ON (1.1.1.1 HTTPS)")
                      : Strings.t(ar, "تشفير DoH داخل VPN: متوقف (UDP 53)", "VPN Upstream DoH: OFF (UDP 53)"),
                UiKit.BG_CARD_ALT,
                dohOn ? UiKit.ACCENT_GREEN : UiKit.BORDER_STRONG,
                dohOn ? UiKit.ACCENT_GREEN : UiKit.TEXT_SUB,
                11f, 9);
        dohToggle.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        dLp.topMargin = UiKit.dp(activity, 8);
        dohToggle.setOnClickListener(v -> {
            LocalDnsVpnService.setDohUpstreamEnabled(activity, !dohOn);
            refresh.run();
        });
        statCard.addView(dohToggle, dLp);
        host.addView(statCard);

        LinearLayout filterRow = new LinearLayout(activity);
        filterRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        flp.bottomMargin = UiKit.dp(activity, 8);
        String[] fLabels = {
                Strings.t(ar, "الكل", "All"),
                Strings.t(ar, "المحجوب فقط", "Blocked"),
                Strings.t(ar, "المتتبعات والقياس", "Trackers / Telemetry")
        };
        for (int i = 0; i < 3; i++) {
            int fIdx = i;
            boolean sel = streamFilter == fIdx;
            TextView fp = UiKit.makePill(activity, fLabels[i],
                    sel ? UiKit.ACCENT_PURPLE : UiKit.BG_CARD_ALT,
                    sel ? Color.TRANSPARENT : UiKit.BORDER,
                    sel ? Color.WHITE : UiKit.TEXT_SUB, 10.5f, 8);
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) plp.setMarginStart(UiKit.dp(activity, 5));
            fp.setOnClickListener(v -> {
                streamFilter = fIdx;
                refresh.run();
            });
            filterRow.addView(fp, plp);
        }
        host.addView(filterRow, flp);

        LinearLayout hdrRow = new LinearLayout(activity);
        hdrRow.setOrientation(LinearLayout.HORIZONTAL);
        hdrRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView hdr = new TextView(activity);
        hdr.setText(Strings.t(ar, "آخر النطاقات المطلوبة (مباشر):", "Live DNS Stream:"));
        hdr.setTextColor(UiKit.TEXT_MAIN);
        hdr.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        hdr.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        hdr.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        hdrRow.addView(hdr);

        TextView clrBtn = UiKit.makePill(activity, Strings.t(ar, "تحديث", "Refresh"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_SUB, 10.5f, 8);
        clrBtn.setOnClickListener(v -> refresh.run());
        hdrRow.addView(clrBtn);
        host.addView(hdrRow);

        List<LocalDnsVpnService.DnsQueryLog> logs = LocalDnsVpnService.getRecentLogs();
        if (logs.isEmpty()) {
            TextView empty = new TextView(activity);
            empty.setText(Strings.t(ar, "لا توجد استعلامات بعد — اضغط تشغيل الجدار المحلي ثم تصفح بأي تطبيق",
                    "No DNS queries captured yet — start Local Firewall and use any app."));
            empty.setTextColor(UiKit.TEXT_SUB);
            empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            empty.setPadding(0, UiKit.dp(activity, 8), 0, 0);
            host.addView(empty);
        } else {
            int shown = 0;
            for (int i = 0; i < logs.size() && shown < 50; i++) {
                LocalDnsVpnService.DnsQueryLog q = logs.get(i);
                if (streamFilter == 1 && !q.blocked) continue;
                if (streamFilter == 2 && "CLEAN".equals(q.tag)) continue;
                shown++;
                boolean suspiciousTag = !"CLEAN".equals(q.tag);
                LinearLayout item = UiKit.makeCard(activity, true);
                TextView t = new TextView(activity);
                t.setText(q.domain + (q.blocked ? "  [BLOCKED:" + q.tag + "]" : (suspiciousTag ? "  [" + q.tag + " " + q.rttMs + "ms]" : "  (" + q.rttMs + "ms)")));
                t.setTextColor(q.blocked ? UiKit.ACCENT_DANGER : (suspiciousTag ? UiKit.ACCENT_ORANGE : UiKit.TEXT_MAIN));
                t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
                t.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
                item.addView(t);

                TextView sub = new TextView(activity);
                sub.setText(q.time + " • " + (q.blocked ? "NXDOMAIN Sinkhole" : (LocalDnsVpnService.useDohUpstream ? "DoH Encrypted" : "UDP " + LocalDnsVpnService.upstreamDnsIp))
                        + Strings.t(ar, " • اضغط للتحكم أو الفحص", " • Tap to Block / Inspect"));
                sub.setTextColor(UiKit.TEXT_SUB);
                sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
                item.addView(sub);

                item.setOnClickListener(v -> showDomainActionSheet(activity, q.domain, ar, refresh));
                host.addView(item);
            }
            if (shown == 0) {
                TextView empty = new TextView(activity);
                empty.setText(Strings.t(ar, "لا توجد عناصر مطابقة للفلتر.", "No DNS queries match this filter."));
                empty.setTextColor(UiKit.TEXT_SUB);
                empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
                host.addView(empty);
            }
        }
    }

    private static void buildAppSocketsTab(Activity activity, ShizukuHelper shizuku, boolean ar, LinearLayout host) {
        TextView out = new TextView(activity);
        out.setTextColor(UiKit.TEXT_MAIN);
        out.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        out.setTypeface(Typeface.MONOSPACE);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#07090D"));
        bg.setCornerRadius(UiKit.dp(activity, 10));
        bg.setStroke(UiKit.dp(activity, 1), UiKit.BORDER);
        out.setBackground(bg);
        int p = UiKit.dp(activity, 10);
        out.setPadding(p, p, p, p);
        out.setText(Strings.t(ar, "جاري قراءة مقابس الشبكة لكل تطبيق عبر Shizuku...", "Reading per-app active sockets via Shizuku..."));
        host.addView(out);

        if (shizuku == null || !shizuku.hasShizukuPermission()) {
            out.setText(Strings.t(ar, "يتطلب تفعيل Shizuku المدمج أو الخارجي لقراءة UID واتصالات التطبيقات.",
                    "Requires Built-in or External Shizuku to inspect /proc/net UID sockets."));
            return;
        }

        PackageManager pm = activity.getPackageManager();
        Map<Integer, String> uidNames = new HashMap<>();
        for (ApplicationInfo ai : pm.getInstalledApplications(0)) {
            if (!uidNames.containsKey(ai.uid)) {
                uidNames.put(ai.uid, ai.loadLabel(pm).toString() + " (" + ai.packageName + ")");
            }
        }

        String cmd = "echo '===TCP6==='; cat /proc/net/tcp6 2>/dev/null; "
                + "echo '===TCP4==='; cat /proc/net/tcp 2>/dev/null; "
                + "echo '===UDP6==='; cat /proc/net/udp6 2>/dev/null";
        shizuku.runCommandAsync(cmd, res -> {
            if (!res.ok) {
                out.setText("Error: " + res.output);
                return;
            }
            List<String> rows = parseProcNetOutput(res.output, uidNames);
            if (rows.isEmpty()) {
                out.setText(Strings.t(ar, "لا توجد اتصالات خارجية نشطة حالياً.", "No active external app sockets right now."));
            } else {
                StringBuilder sb = new StringBuilder();
                sb.append(Strings.t(ar, "الاتصالات النشطة حسب التطبيق:\n\n", "Live Sockets by App:\n\n"));
                int limit = Math.min(60, rows.size());
                for (int i = 0; i < limit; i++) {
                    sb.append(rows.get(i)).append("\n");
                }
                out.setText(sb.toString());
            }
        });
    }

    private static List<String> parseProcNetOutput(String raw, Map<Integer, String> uidMap) {
        List<String> list = new ArrayList<>();
        if (raw == null) return list;
        String proto = "TCP";
        for (String line : raw.split("\n")) {
            String t = line.trim();
            if (t.isEmpty()) continue;
            if (t.contains("===TCP")) { proto = "TCP"; continue; }
            if (t.contains("===UDP")) { proto = "UDP"; continue; }
            if (t.startsWith("sl")) continue;
            String[] cols = t.split("\\s+");
            if (cols.length < 8) continue;
            String remote = cols[2];
            String stHex = cols[3];
            if ("0A".equalsIgnoreCase(stHex) && "TCP".equals(proto)) continue; // skip passive listeners
            int colon = remote.lastIndexOf(':');
            if (colon <= 0) continue;
            String ipHex = remote.substring(0, colon);
            int port = safeHex(remote.substring(colon + 1));
            String ip = decodeHexIp(ipHex);
            if (port == 0 || "0.0.0.0".equals(ip) || "::".equals(ip) || "127.0.0.1".equals(ip)) continue;
            int uid = safeInt(cols[7]);
            String app = uidMap.get(uid);
            if (app == null) app = "UID " + uid;
            String stateName = "01".equalsIgnoreCase(stHex) ? "ESTAB" : ("02".equalsIgnoreCase(stHex) ? "SYN" : proto);
            list.add("[" + proto + " " + stateName + "] " + app + "\n   -> " + ip + ":" + port);
        }
        return list;
    }

    private static int safeHex(String s) {
        try { return Integer.parseInt(s, 16); } catch (Throwable ignored) { return 0; }
    }

    private static int safeInt(String s) {
        try { return Integer.parseInt(s); } catch (Throwable ignored) { return -1; }
    }

    private static String decodeHexIp(String hex) {
        try {
            if (hex.length() == 8) {
                byte[] b = new byte[4];
                for (int i = 0; i < 4; i++) {
                    b[3 - i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
                }
                return InetAddress.getByAddress(b).getHostAddress();
            }
            if (hex.length() == 32) {
                if (hex.startsWith("0000000000000000FFFF0000")) {
                    String v4 = hex.substring(24);
                    byte[] b = new byte[4];
                    for (int i = 0; i < 4; i++) {
                        b[3 - i] = (byte) Integer.parseInt(v4.substring(i * 2, i * 2 + 2), 16);
                    }
                    return InetAddress.getByAddress(b).getHostAddress();
                }
                byte[] b = new byte[16];
                for (int w = 0; w < 4; w++) {
                    for (int i = 0; i < 4; i++) {
                        int pos = (w * 8) + ((3 - i) * 2);
                        b[w * 4 + i] = (byte) Integer.parseInt(hex.substring(pos, pos + 2), 16);
                    }
                }
                return InetAddress.getByAddress(b).getHostAddress();
            }
        } catch (Throwable ignored) {
        }
        return hex;
    }

    private static void showDomainActionSheet(Activity activity, String domain, boolean ar, Runnable refresh) {
        if (domain == null || domain.isEmpty() || "<query>".equals(domain)) return;
        boolean inCustomBlock = LocalDnsVpnService.getCustomBlockSet(activity).contains(domain);
        boolean inCustomAllow = LocalDnsVpnService.getCustomAllowSet(activity).contains(domain);
        String[] items = {
                inCustomBlock
                        ? Strings.t(ar, "إلغاء الحجب المخصص لهذا النطاق", "Remove Custom Block")
                        : Strings.t(ar, "حجب هذا النطاق فوراً (Custom Sinkhole)", "Block Domain Permanently"),
                inCustomAllow
                        ? Strings.t(ar, "إزالة من قائمة السماح (Allowlist)", "Remove Allowlist Override")
                        : Strings.t(ar, "السماح دائماً لهذا النطاق (Bypass 55k)", "Allowlist Domain (Bypass 55k)"),
                Strings.t(ar, "فحص التهديدات و VirusTotal لهذا النطاق", "Scan Domain on VirusTotal / Intel"),
                Strings.t(ar, "فحص OSINT و الشهادات للنطاق", "Run OSINT / SSL Recon")
        };
        new android.app.AlertDialog.Builder(activity)
                .setTitle(domain)
                .setItems(items, (d, which) -> {
                    if (which == 0) {
                        LocalDnsVpnService.toggleCustomBlock(activity, domain);
                        Toast.makeText(activity, Strings.t(ar, "تم تحديث الحجب المخصص", "Custom blocklist updated"), Toast.LENGTH_SHORT).show();
                        refresh.run();
                    } else if (which == 1) {
                        LocalDnsVpnService.toggleCustomAllow(activity, domain);
                        Toast.makeText(activity, Strings.t(ar, "تم تحديث قائمة السماح", "Allowlist updated"), Toast.LENGTH_SHORT).show();
                        refresh.run();
                    } else if (which == 2) {
                        ThreatIntelHelper.showDialog(activity, domain, ar);
                    } else if (which == 3) {
                        OsintAndFileLabDialog.show(activity, "https://" + domain, ar, null);
                    }
                })
                .show();
    }
}
