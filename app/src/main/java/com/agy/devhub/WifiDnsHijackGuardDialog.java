package com.agy.devhub;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.RouteInfo;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.net.InetAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * Wi-Fi & DNS Hijack Guard (v20.0):
 * Inspects active transport (Wi-Fi/Cellular/VPN), gateway, DNS servers, Private DNS mode,
 * and flags unencrypted ISP DNS or suspicious local DNS hijacking, with 1-tap Quad9/Cloudflare fix
 * and "Ask AI" diagnosis.
 */
public final class WifiDnsHijackGuardDialog {

    private WifiDnsHijackGuardDialog() {}

    public static void show(
            Activity activity,
            ShizukuHelper shizuku,
            boolean ar,
            Consumer<String> onAskAi
    ) {
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);

        TextView statusBadge = UiKit.makePill(activity,
                Strings.t(ar, "جاري فحص الشبكة...", "Probing network & DNS..."),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_MAIN, 12f, 10);
        statusBadge.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sbLp.bottomMargin = UiKit.dp(activity, 8);
        body.addView(statusBadge, sbLp);

        TextView reportView = new TextView(activity);
        reportView.setTextColor(UiKit.TEXT_MAIN);
        reportView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        reportView.setTypeface(android.graphics.Typeface.MONOSPACE);
        reportView.setLineSpacing(UiKit.dp(activity, 4), 1f);
        reportView.setPadding(UiKit.dp(activity, 10), UiKit.dp(activity, 10), UiKit.dp(activity, 10), UiKit.dp(activity, 10));
        reportView.setBackground(UiKit.rippleRound(activity, UiKit.BG_CARD, UiKit.BORDER, 12));
        body.addView(reportView);

        LinearLayout fixRow = new LinearLayout(activity);
        fixRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams frLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        frLp.topMargin = UiKit.dp(activity, 10);
        fixRow.setLayoutParams(frLp);

        TextView quad9Btn = UiKit.makePill(activity,
                Strings.t(ar, "تفعيل DNS Quad9", "Enable Quad9 DoT"),
                UiKit.ACCENT_GREEN, Color.TRANSPARENT, Color.BLACK, 11f, 9);
        quad9Btn.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams qLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        qLp.setMarginEnd(UiKit.dp(activity, 6));
        fixRow.addView(quad9Btn, qLp);

        TextView cfBtn = UiKit.makePill(activity,
                Strings.t(ar, "تفعيل Cloudflare", "Enable Cloudflare"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 11f, 9);
        cfBtn.setGravity(Gravity.CENTER);
        fixRow.addView(cfBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        body.addView(fixRow);

        TextView askAiBtn = UiKit.makePill(activity,
                Strings.t(ar, "اسأل AI عن أمان هذه الشبكة", "Ask AI to Analyze Network"),
                UiKit.ACCENT_PURPLE, Color.TRANSPARENT, Color.WHITE, 11.5f, 10);
        askAiBtn.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        aLp.topMargin = UiKit.dp(activity, 8);
        body.addView(askAiBtn, aLp);

        final AlertDialog[] dlgHolder = new AlertDialog[1];
        Handler h = new Handler(Looper.getMainLooper());

        Runnable runProbe = () -> Executors.newSingleThreadExecutor().execute(() -> {
            StringBuilder sb = new StringBuilder();
            int risk = 0;
            List<String> warnings = new ArrayList<>();

            String dnsMode = "auto";
            String dnsHost = "";
            try {
                dnsMode = Settings.Global.getString(activity.getContentResolver(), "private_dns_mode");
                dnsHost = Settings.Global.getString(activity.getContentResolver(), "private_dns_specifier");
                if (dnsMode == null) dnsMode = "opportunistic";
                if (dnsHost == null) dnsHost = "";
            } catch (Throwable ignored) {}

            sb.append("=== PRIVATE DNS ===\n");
            sb.append("Mode: ").append(dnsMode).append("\n");
            if (!dnsHost.isEmpty()) sb.append("Host: ").append(dnsHost).append("\n");
            if (!"hostname".equalsIgnoreCase(dnsMode)) {
                risk += 35;
                warnings.add(ar ? "Private DNS المشفر غير مفروض (عرضة لتسميم DNS)."
                        : "Strict Private DNS (DoT) is NOT enforced (vulnerable to DNS spoofing).");
            }

            ConnectivityManager cm = (ConnectivityManager) activity.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm != null) {
                Network activeNet = cm.getActiveNetwork();
                NetworkCapabilities caps = activeNet != null ? cm.getNetworkCapabilities(activeNet) : null;
                LinkProperties lp = activeNet != null ? cm.getLinkProperties(activeNet) : null;

                sb.append("\n=== ACTIVE LINK ===\n");
                if (caps != null) {
                    boolean isWifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
                    boolean isVpn = caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN);
                    boolean isCell = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR);
                    boolean captive = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL);
                    sb.append("Transport: ").append(isVpn ? "VPN " : "")
                            .append(isWifi ? "Wi-Fi " : "")
                            .append(isCell ? "Cellular " : "").append("\n");
                    if (captive) {
                        risk += 30;
                        warnings.add(ar ? "الشبكة تحتوي على Captive Portal (واي فاي عام مقيد)."
                                : "Captive Portal detected (untrusted public Wi-Fi gateway).");
                    }
                }
                if (lp != null) {
                    sb.append("Interface: ").append(lp.getInterfaceName()).append("\n");
                    for (LinkAddress la : lp.getLinkAddresses()) {
                        sb.append("Local IP: ").append(la.toString()).append("\n");
                    }
                    for (RouteInfo ri : lp.getRoutes()) {
                        if (ri.isDefaultRoute() && ri.getGateway() != null) {
                            sb.append("Gateway: ").append(ri.getGateway().getHostAddress()).append("\n");
                        }
                    }
                    sb.append("DNS Servers:\n");
                    for (InetAddress dns : lp.getDnsServers()) {
                        String hostAddr = dns.getHostAddress();
                        sb.append("  - ").append(hostAddr).append("\n");
                        if (hostAddr != null && (hostAddr.startsWith("192.168.") || hostAddr.startsWith("10."))
                                && !"hostname".equalsIgnoreCase(dnsMode)) {
                            risk += 25;
                            warnings.add(ar ? "الراوتر المحلي (" + hostAddr + ") يعمل كخادم DNS غير مشفر."
                                    : "Local router (" + hostAddr + ") is intercepting unencrypted DNS.");
                        }
                    }
                }
            }

            sb.append("\n=== VERDICT ===\n");
            if (warnings.isEmpty()) {
                sb.append(ar ? "آمن: DNS المشفر مفعّل ولا توجد مؤشرات اختطاف.\n"
                        : "SAFE: Encrypted Private DNS active, no hijack indicators.\n");
            } else {
                for (String w : warnings) sb.append("⚠ ").append(w).append("\n");
            }

            final int finalRisk = Math.min(100, risk);
            final String reportText = sb.toString();
            h.post(() -> {
                reportView.setText(reportText);
                if (finalRisk >= 50) {
                    statusBadge.setText(Strings.t(ar, "تحذير: خطر تنصت أو تلاعب DNS (" + finalRisk + "%)",
                            "WARNING: DNS / Wi-Fi Risk (" + finalRisk + "%)"));
                    statusBadge.setTextColor(UiKit.ACCENT_DANGER);
                } else if (finalRisk > 0) {
                    statusBadge.setText(Strings.t(ar, "حماية متوسطة (" + finalRisk + "% خطر)",
                            "MODERATE (" + finalRisk + "% risk)"));
                    statusBadge.setTextColor(UiKit.ACCENT_ORANGE);
                } else {
                    statusBadge.setText(Strings.t(ar, "الشبكة محمية (0% خطر DNS)",
                            "PROTECTED (0% DNS Hijack Risk)"));
                    statusBadge.setTextColor(UiKit.ACCENT_GREEN);
                }
            });
        });

        quad9Btn.setOnClickListener(v -> applyPrivateDns(activity, shizuku, "dns.quad9.net", ar, runProbe));
        cfBtn.setOnClickListener(v -> applyPrivateDns(activity, shizuku, "1dot1dot1dot1.cloudflare-dns.com", ar, runProbe));

        askAiBtn.setOnClickListener(v -> {
            if (onAskAi == null) return;
            if (dlgHolder[0] != null) dlgHolder[0].dismiss();
            onAskAi.accept((ar
                    ? "حلل تقرير أمان شبكة الواي فاي وDNS التالي وهل هناك خطر اختطاف أو تنصت:\n\n"
                    : "Analyze this Wi-Fi & DNS security probe report for hijacking or MITM risks:\n\n")
                    + reportView.getText().toString());
        });

        runProbe.run();

        AlertDialog d = UiKit.showStyledModal(
                activity,
                Strings.t(ar, "حارس الواي فاي و DNS", "Wi-Fi & DNS Hijack Guard"),
                Strings.t(ar, "كشف تلاعب DNS والشبكات العامة مع تفعيل الحماية المشفرة فوراً",
                        "Detect local DNS interception & captive portals with 1-tap encrypted DNS"),
                body,
                Strings.t(ar, "إغلاق", "Close")
        );
        dlgHolder[0] = d;
        if (d.getWindow() != null) {
            d.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
        }
    }

    private static void applyPrivateDns(
            Activity activity, ShizukuHelper shizuku, String host, boolean ar, Runnable onDone
    ) {
        if (shizuku == null || !shizuku.hasShizukuPermission()) {
            Toast.makeText(activity, Strings.t(ar, "يتطلب تفعيل Shizuku لتغيير Private DNS تلقائياً",
                    "Requires Shizuku to enforce Private DNS automatically"), Toast.LENGTH_SHORT).show();
            return;
        }
        String cmd = "settings put global private_dns_mode hostname && settings put global private_dns_specifier "
                + ShizukuHelper.shellQuote(host);
        shizuku.runCommandAsync(cmd, res -> {
            Toast.makeText(activity,
                    res.ok ? Strings.t(ar, "تم تفعيل " + host, "Enabled " + host) : res.output,
                    Toast.LENGTH_SHORT).show();
            onDone.run();
        });
    }
}
