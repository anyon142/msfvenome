package com.agy.devhub;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.provider.Settings;
import android.util.TypedValue;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Discovers all VPN apps installed on the phone (via android.net.VpnService),
 * monitors active VPN tunnel state (TRANSPORT_VPN / tun0 / always_on_vpn_app),
 * and lets the user launch, authorize AppOps ACTIVATE_VPN, enable Always-On VPN
 * + Kill Switch, or disconnect VPNs directly from inside MSFVENOME.
 */
public final class VpnControlDialog {

    public static final class VpnAppEntry {
        public final String packageName;
        public final String serviceName;
        public final String label;

        public VpnAppEntry(String packageName, String serviceName, String label) {
            this.packageName = packageName;
            this.serviceName = serviceName;
            this.label = label;
        }
    }

    private VpnControlDialog() {
    }

    public static List<VpnAppEntry> discoverInstalledVpns(Context ctx) {
        Map<String, VpnAppEntry> map = new LinkedHashMap<>();
        try {
            PackageManager pm = ctx.getPackageManager();
            Intent intent = new Intent("android.net.VpnService");
            List<ResolveInfo> services = pm.queryIntentServices(intent, PackageManager.GET_META_DATA);
            for (ResolveInfo ri : services) {
                if (ri.serviceInfo == null) continue;
                String pkg = ri.serviceInfo.packageName;
                if (map.containsKey(pkg)) continue;
                String lbl = pkg;
                try {
                    CharSequence cs = pm.getApplicationLabel(ri.serviceInfo.applicationInfo);
                    if (cs != null && cs.length() > 0) lbl = cs.toString();
                } catch (Throwable ignored) {
                }
                map.put(pkg, new VpnAppEntry(pkg, ri.serviceInfo.name, lbl));
            }
        } catch (Throwable ignored) {
        }
        List<VpnAppEntry> out = new ArrayList<>(map.values());
        Collections.sort(out, (a, b) -> a.label.compareToIgnoreCase(b.label));
        return out;
    }

    public static boolean isAnyVpnTunnelActive(Context ctx) {
        try {
            ConnectivityManager cm = (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm != null) {
                Network[] nets = cm.getAllNetworks();
                for (Network n : nets) {
                    NetworkCapabilities nc = cm.getNetworkCapabilities(n);
                    if (nc != null && nc.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                        return true;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return !readTunnelIp().isEmpty();
    }

    private static String readTunnelIp() {
        try {
            Enumeration<NetworkInterface> nis = NetworkInterface.getNetworkInterfaces();
            while (nis != null && nis.hasMoreElements()) {
                NetworkInterface ni = nis.nextElement();
                String name = ni.getName() != null ? ni.getName().toLowerCase() : "";
                if (!ni.isUp() || !(name.startsWith("tun") || name.startsWith("ppp") || name.startsWith("wg"))) {
                    continue;
                }
                Enumeration<InetAddress> addrs = ni.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    InetAddress addr = addrs.nextElement();
                    if (addr instanceof Inet4Address) {
                        return name + ": " + addr.getHostAddress();
                    }
                }
                return name + " (UP)";
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    public static void show(Activity activity, ShizukuHelper shizuku, boolean ar, Runnable onRefresh) {
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);

        LinearLayout statusCard = UiKit.makeCard(activity, false);
        TextView statusText = new TextView(activity);
        statusText.setTextColor(UiKit.TEXT_MAIN);
        statusText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        statusText.setTypeface(Typeface.MONOSPACE);
        statusText.setLineSpacing(UiKit.dp(activity, 4), 1f);
        statusCard.addView(statusText);

        LinearLayout topBtns = new LinearLayout(activity);
        topBtns.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tbLp.topMargin = UiKit.dp(activity, 8);
        topBtns.setLayoutParams(tbLp);

        TextView sysVpnBtn = UiKit.makePill(activity,
                Strings.t(ar, "إعدادات VPN النظام", "System VPN Settings"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_MAIN, 11.5f, 9);
        LinearLayout.LayoutParams svLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        svLp.setMarginEnd(UiKit.dp(activity, 6));
        sysVpnBtn.setLayoutParams(svLp);
        sysVpnBtn.setOnClickListener(v -> {
            try {
                activity.startActivity(new Intent(Settings.ACTION_VPN_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (Throwable ignored) {
            }
        });
        topBtns.addView(sysVpnBtn);

        TextView clearAlwaysBtn = UiKit.makePill(activity,
                Strings.t(ar, "فصل / إيقاف Always-On", "Clear Always-On"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.ACCENT_DANGER, 11.5f, 9);
        topBtns.addView(clearAlwaysBtn);
        statusCard.addView(topBtns);

        TextView fixVpnOkBtn = UiKit.makePill(activity,
                Strings.t(ar, "إصلاح تلقائي لزر موافق VPN (WARP / Overlay / Always-On)",
                        "Auto-Fix VPN OK Button (Clear Overlays & Lockdown)"),
                UiKit.ACCENT_GREEN, Color.TRANSPARENT, Color.WHITE, 11.5f, 9);
        LinearLayout.LayoutParams fvLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        fvLp.topMargin = UiKit.dp(activity, 8);
        fixVpnOkBtn.setLayoutParams(fvLp);
        statusCard.addView(fixVpnOkBtn);
        body.addView(statusCard);

        LinearLayout listHost = new LinearLayout(activity);
        listHost.setOrientation(LinearLayout.VERTICAL);
        body.addView(listHost);

        Runnable[] rebuildHolder = new Runnable[1];
        rebuildHolder[0] = () -> {
            boolean active = isAnyVpnTunnelActive(activity);
            String tunIp = readTunnelIp();
            String alwaysOn = readSecure(activity, "always_on_vpn_app", "");
            String lockdown = readSecure(activity, "always_on_vpn_lockdown", "0");

            statusText.setText(
                    "• Tunnel: " + (active ? ("CONNECTED " + (!tunIp.isEmpty() ? "(" + tunIp + ")" : "")) : "DISCONNECTED") + "\n"
                            + "• Always-On VPN: " + (alwaysOn.isEmpty() ? "None" : alwaysOn) + "\n"
                            + "• Kill Switch (Lockdown): " + ("1".equals(lockdown) ? "ON" : "OFF")
            );
            statusText.setTextColor(active ? UiKit.ACCENT_GREEN : UiKit.TEXT_MAIN);

            listHost.removeAllViews();
            List<VpnAppEntry> vpns = discoverInstalledVpns(activity);
            if (vpns.isEmpty()) {
                TextView empty = new TextView(activity);
                empty.setTextColor(UiKit.TEXT_SUB);
                empty.setText(Strings.t(ar, "لم يتم العثور على تطبيقات VPN مثبّتة", "No installed VPN apps detected"));
                listHost.addView(empty);
                return;
            }
            for (VpnAppEntry v : vpns) {
                boolean isAlways = v.packageName.equals(alwaysOn);
                String sub = v.packageName + (isAlways ? "  •  [Always-On]" : "");
                LinearLayout row = UiKit.makeOptionRow(activity, v.label, sub, isAlways, UiKit.ACCENT_GREEN);
                row.setOnClickListener(view -> showVpnActionModal(activity, shizuku, ar, v, isAlways, () -> {
                    rebuildHolder[0].run();
                    if (onRefresh != null) onRefresh.run();
                }));
                listHost.addView(row);
            }
        };

        clearAlwaysBtn.setOnClickListener(v -> {
            String curAlways = readSecure(activity, "always_on_vpn_app", "");
            StringBuilder cmd = new StringBuilder();
            cmd.append("settings delete secure always_on_vpn_app; settings put secure always_on_vpn_lockdown 0; ");
            if (!curAlways.isEmpty()) {
                cmd.append("am force-stop ").append(ShizukuHelper.shellQuote(curAlways)).append("; ");
            }
            cmd.append("echo VPN_CLEARED");
            shizuku.runCommandAsync(cmd.toString(), r -> {
                Toast.makeText(activity, r.ok ? Strings.t(ar, "تم فصل وإزالة Always-On VPN", "Cleared Always-On VPN") : r.output, Toast.LENGTH_LONG).show();
                rebuildHolder[0].run();
                if (onRefresh != null) onRefresh.run();
            });
        });

        fixVpnOkBtn.setOnClickListener(v -> runAutoFixVpnOk(activity, shizuku, ar, "com.cloudflare.onedotonedotonedotone", () -> {
            rebuildHolder[0].run();
            if (onRefresh != null) onRefresh.run();
        }));

        rebuildHolder[0].run();

        UiKit.showStyledModal(
                activity,
                Strings.t(ar, "مدير الـ VPN على الهاتف", "Phone VPN Manager"),
                Strings.t(ar, "اكتشاف شبكات VPN وتشغيلها أو ربطها بـ Always-On من داخل التطبيق",
                        "Discover, authorize, launch & set Always-On VPNs inside MSFVENOME"),
                body,
                Strings.t(ar, "إغلاق", "Close")
        );
    }

    private static void showVpnActionModal(
            Activity activity,
            ShizukuHelper shizuku,
            boolean ar,
            VpnAppEntry vpn,
            boolean isAlwaysOn,
            Runnable onUpdated
    ) {
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);
        final AlertDialog[] holder = new AlertDialog[1];
        String qPkg = ShizukuHelper.shellQuote(vpn.packageName);

        // 1. Grant ACTIVATE_VPN & Launch VPN App directly
        LinearLayout launchRow = UiKit.makeOptionRow(activity,
                Strings.t(ar, "تشغيل وتفعيل " + vpn.label, "Launch & Authorize " + vpn.label),
                Strings.t(ar, "يمنح إذن ACTIVATE_VPN عبر Shizuku ويفتح الاتصال مباشرة",
                        "Grants ACTIVATE_VPN via Shizuku and opens VPN"),
                false, UiKit.ACCENT_GREEN);
        launchRow.setOnClickListener(v -> {
            if (shizuku != null && shizuku.hasShizukuPermission()) {
                String cmd = "cmd appops set " + qPkg + " ACTIVATE_VPN allow 2>/dev/null; "
                        + "cmd appops set " + qPkg + " ACTIVATE_PLATFORM_VPN allow 2>/dev/null; "
                        + "am startservice -n " + ShizukuHelper.shellQuote(vpn.packageName + "/" + vpn.serviceName) + " 2>/dev/null || true";
                shizuku.runCommandAsync(cmd, r -> {});
            }
            Intent launch = activity.getPackageManager().getLaunchIntentForPackage(vpn.packageName);
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                activity.startActivity(launch);
            } else {
                Toast.makeText(activity, Strings.t(ar, "التطبيق خدمة خلفية بدون واجهة", "Background VPN service has no UI"), Toast.LENGTH_SHORT).show();
            }
            if (holder[0] != null) holder[0].dismiss();
        });
        body.addView(launchRow);

        // 2. Bind as System Always-On VPN (starts service automatically at OS level!)
        LinearLayout alwaysRow = UiKit.makeOptionRow(activity,
                Strings.t(ar, "تشغيل تلقائي من النظام (Always-On VPN)", "Set & Start Always-On VPN (OS Level)"),
                Strings.t(ar, "يربط أندرويد مباشرة بهذه الخدمة لتبقى شغالة دائماً عبر Shizuku",
                        "Binds Android Always-On VPN directly to this service via Shizuku"),
                isAlwaysOn, UiKit.ACCENT_BLUE);
        alwaysRow.setOnClickListener(v -> {
            String cmd = "cmd appops set " + qPkg + " ACTIVATE_VPN allow 2>/dev/null; "
                    + "settings put secure always_on_vpn_app " + qPkg + " && "
                    + "settings put secure always_on_vpn_lockdown 0 && echo ALWAYS_ON_SET";
            shizuku.runCommandAsync(cmd, r -> {
                Toast.makeText(activity,
                        r.ok ? Strings.t(ar, "تم تعيين وتفعيل Always-On لـ " + vpn.label, "Always-On active for " + vpn.label)
                             : Strings.t(ar, "يتطلب Shizuku: ", "Requires Shizuku: ") + r.output,
                        Toast.LENGTH_LONG).show();
                if (onUpdated != null) onUpdated.run();
                if (holder[0] != null) holder[0].dismiss();
            });
        });
        body.addView(alwaysRow);

        // 3. Always-On + Kill Switch (Lockdown)
        LinearLayout killRow = UiKit.makeOptionRow(activity,
                Strings.t(ar, "تفعيل Always-On + Kill Switch (منع التسريب)", "Enable Always-On + Lockdown Kill Switch"),
                Strings.t(ar, "يقطع الإنترنت عن الهاتف فوراً إذا انفصل الـ VPN",
                        "Blocks all non-VPN traffic if tunnel drops (always_on_vpn_lockdown=1)"),
                false, UiKit.ACCENT_DANGER);
        killRow.setOnClickListener(v -> {
            String cmd = "cmd appops set " + qPkg + " ACTIVATE_VPN allow 2>/dev/null; "
                    + "settings put secure always_on_vpn_app " + qPkg + " && "
                    + "settings put secure always_on_vpn_lockdown 1 && echo LOCKDOWN_SET";
            shizuku.runCommandAsync(cmd, r -> {
                Toast.makeText(activity, r.ok ? "VPN + Kill Switch ON" : r.output, Toast.LENGTH_LONG).show();
                if (onUpdated != null) onUpdated.run();
                if (holder[0] != null) holder[0].dismiss();
            });
        });
        body.addView(killRow);

        // 4. Disconnect / Force Stop VPN
        LinearLayout stopRow = UiKit.makeOptionRow(activity,
                Strings.t(ar, "إيقاف وفصل هذا الـ VPN", "Disconnect / Stop VPN"),
                "am force-stop " + vpn.packageName,
                false, UiKit.TEXT_SUB);
        stopRow.setOnClickListener(v -> {
            String cmd = "if [ \"$(settings get secure always_on_vpn_app)\" = " + qPkg + " ]; then "
                    + "settings delete secure always_on_vpn_app; settings put secure always_on_vpn_lockdown 0; fi; "
                    + "am force-stop " + qPkg + " && echo STOPPED";
            shizuku.runCommandAsync(cmd, r -> {
                Toast.makeText(activity, r.ok ? ("Stopped " + vpn.label) : r.output, Toast.LENGTH_SHORT).show();
                if (onUpdated != null) onUpdated.run();
                if (holder[0] != null) holder[0].dismiss();
            });
        });
        body.addView(stopRow);

        // 5. Auto-Fix Blocked OK Dialog for this VPN
        LinearLayout fixRow = UiKit.makeOptionRow(activity,
                Strings.t(ar, "إصلاح زر الموافقة (OK) لهذا الـ VPN", "Fix Blocked VPN OK Dialog"),
                Strings.t(ar, "تصفير Always-On/Lockdown، منح ACTIVATE_VPN، وإيقاف طبقات الشاشة المتعارضة مؤقتاً",
                        "Clears Lockdown/Always-On, grants ACTIVATE_VPN & stops obscuring overlays"),
                false, UiKit.ACCENT_GREEN);
        fixRow.setOnClickListener(v -> runAutoFixVpnOk(activity, shizuku, ar, vpn.packageName, () -> {
            if (onUpdated != null) onUpdated.run();
            if (holder[0] != null) holder[0].dismiss();
        }));
        body.addView(fixRow);

        holder[0] = UiKit.showStyledModal(activity, vpn.label, vpn.packageName, body, Strings.t(ar, "رجوع", "Back"));
    }

    public static void runAutoFixVpnOk(
            Activity activity,
            ShizukuHelper shizuku,
            boolean ar,
            String targetPkg,
            Runnable onDone
    ) {
        if (shizuku == null || !shizuku.hasShizukuPermission()) {
            Toast.makeText(activity,
                    Strings.t(ar, "يتطلب تشغيل Shizuku المدمج أو الخارجي أولاً", "Requires Built-in or External Shizuku first"),
                    Toast.LENGTH_LONG).show();
            return;
        }
        StringBuilder cmd = new StringBuilder();
        cmd.append("settings put secure always_on_vpn_lockdown 0; ");
        cmd.append("settings delete secure always_on_vpn_app >/dev/null 2>&1 || true; ");
        cmd.append("settings delete secure always_on_vpn_lockdown_whitelist >/dev/null 2>&1 || true; ");
        cmd.append("settings put secure reduce_bright_colors_activated 0 >/dev/null 2>&1 || true; ");
        cmd.append("am force-stop com.samsung.android.sidegesturepad >/dev/null 2>&1 || true; ");
        for (VpnAppEntry entry : discoverInstalledVpns(activity)) {
            String qp = ShizukuHelper.shellQuote(entry.packageName);
            cmd.append("appops set ").append(qp).append(" ACTIVATE_VPN allow >/dev/null 2>&1 || true; ");
            cmd.append("appops set ").append(qp).append(" ACTIVATE_PLATFORM_VPN allow >/dev/null 2>&1 || true; ");
        }
        if (targetPkg != null && !targetPkg.isEmpty()) {
            String qt = ShizukuHelper.shellQuote(targetPkg);
            cmd.append("appops set ").append(qt).append(" ACTIVATE_VPN allow >/dev/null 2>&1 || true; ");
            cmd.append("appops set ").append(qt).append(" ACTIVATE_PLATFORM_VPN allow >/dev/null 2>&1 || true; ");
        }
        cmd.append("for p in $(pm list packages -3 --user 0 | cut -d: -f2); do ");
        cmd.append("case \"$p\" in com.agy|com.agy.devhub|com.cloudflare.onedotonedotonedotone|moe.shizuku.privileged.api) continue ;; esac; ");
        cmd.append("if appops get \"$p\" SYSTEM_ALERT_WINDOW 2>/dev/null | grep -q 'allow'; then ");
        cmd.append("am force-stop \"$p\" >/dev/null 2>&1 || true; ");
        cmd.append("fi; done; echo VPN_OK_FIXED");

        shizuku.runCommandAsync(cmd.toString(), r -> {
            Toast.makeText(activity,
                    r.ok
                            ? Strings.t(ar, "تم الإصلاح التلقائي! يمكنك الآن تفعيل الـ VPN والضغط على موافق بسلاسة",
                                    "Auto-Fix Complete! You can now confirm & start your VPN cleanly")
                            : (Strings.t(ar, "خطأ أثناء الإصلاح: ", "Fix error: ") + r.output),
                    Toast.LENGTH_LONG).show();
            if (onDone != null) onDone.run();
        });
    }

    private static String readSecure(Context ctx, String key, String fallback) {
        try {
            String v = Settings.Secure.getString(ctx.getContentResolver(), key);
            return v != null ? v : fallback;
        } catch (Throwable ignored) {
            return fallback;
        }
    }
}
