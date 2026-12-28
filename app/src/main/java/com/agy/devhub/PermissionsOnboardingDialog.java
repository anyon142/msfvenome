package com.agy.devhub;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.AppOpsManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Process;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import java.util.ArrayList;
import java.util.List;

/**
 * First-launch & on-demand Permissions, Privacy Transparency & Shizuku Setup Guide.
 */
public final class PermissionsOnboardingDialog {

    public static final String PREF_KEY_DONE = "onboarding_perms_v192_done";
    public static final int REQ_RUNTIME_PERMS = 9512;
    public static final String SHIZUKU_GITHUB_URL = "https://github.com/RikkaApps/Shizuku/releases";
    public static final String SHIZUKU_PLAY_URL = "https://play.google.com/store/apps/details?id=moe.shizuku.privileged.api";

    private PermissionsOnboardingDialog() {}

    public static boolean shouldShowOnFirstLaunch(Context ctx) {
        return !ctx.getSharedPreferences("devhub_prefs", Context.MODE_PRIVATE).getBoolean(PREF_KEY_DONE, false);
    }

    public static void markDone(Context ctx) {
        ctx.getSharedPreferences("devhub_prefs", Context.MODE_PRIVATE).edit().putBoolean(PREF_KEY_DONE, true).apply();
    }

    public static void show(Activity activity, ShizukuHelper shizuku, boolean ar, boolean markDoneOnDismiss) {
        if (activity == null || activity.isFinishing()) return;

        ScrollView scroll = new ScrollView(activity);
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(UiKit.dp(activity, 2), UiKit.dp(activity, 2), UiKit.dp(activity, 2), UiKit.dp(activity, 6));
        scroll.addView(body);

        // 1. Shizuku Required Banner + Download Links
        boolean szInstalled = isPackageInstalled(activity, "moe.shizuku.privileged.api");
        ShizukuHelper szRef = shizuku != null ? shizuku : new ShizukuHelper(activity);
        boolean szConnected = szRef.hasShizukuPermission();

        LinearLayout szCard = UiKit.makeCard(activity, UiKit.BG_CARD_ALT, szConnected ? UiKit.ACCENT_GREEN : UiKit.ACCENT_ORANGE);
        TextView szTitle = new TextView(activity);
        szTitle.setText(Strings.t(ar,
                "1) تطبيق Shizuku (مطلوب للتحكم الكامل بالنظام)",
                "1) Shizuku App (Required for Full System Control)"));
        szTitle.setTextColor(UiKit.TEXT_MAIN);
        szTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        szTitle.setTypeface(Typeface.DEFAULT_BOLD);
        szCard.addView(szTitle);

        TextView szStatus = new TextView(activity);
        szStatus.setText(szConnected
                ? Strings.t(ar, "الحالة: مثبت ومتصل بصلاحية uid=2000", "Status: Installed & Connected (uid=2000)")
                : (szInstalled
                ? Strings.t(ar, "الحالة: مثبت — يرجى تشغيله ومنح الصلاحية لـ MSFVENOME", "Status: Installed — start Shizuku & grant permission")
                : Strings.t(ar, "الحالة: غير مثبت — يجب تحميله من الرابط أدناه", "Status: Not installed — download from link below")));
        szStatus.setTextColor(szConnected ? UiKit.ACCENT_GREEN : UiKit.ACCENT_ORANGE);
        szStatus.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        szStatus.setTypeface(Typeface.DEFAULT_BOLD);
        szStatus.setPadding(0, UiKit.dp(activity, 4), 0, UiKit.dp(activity, 6));
        szCard.addView(szStatus);

        TextView szWhy = new TextView(activity);
        szWhy.setText(Strings.t(ar,
                "• لماذا نحتاجه؟ لتغيير Private DNS تلقائياً، تشغيل جدار الحماية ShizuWall بدون VPN، تفريغ الرام وإغلاق تطبيقات الخلفية، تنظيف كاش التطبيقات، إزالة تطبيقات النظام، وتنفيذ أوامر وكيل الذكاء الاصطناعي (AI Shizuku Agent) بدون روت.\n"
                        + "• رابط التحميل الرسمي:\n  " + SHIZUKU_GITHUB_URL,
                "• Why is it needed? Auto-switch Private DNS, run ShizuWall no-VPN firewall, Purge RAM, Fast Cache Clean, System Debloater, and AI Shizuku Agent without root.\n"
                        + "• Official Download Link:\n  " + SHIZUKU_GITHUB_URL));
        szWhy.setTextColor(UiKit.TEXT_SUB);
        szWhy.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        szWhy.setLineSpacing(0f, 1.2f);
        szCard.addView(szWhy);

        LinearLayout szBtns = new LinearLayout(activity);
        szBtns.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams sbp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sbp.topMargin = UiKit.dp(activity, 8);
        szBtns.setLayoutParams(sbp);

        TextView dlGithub = UiKit.makePill(activity,
                Strings.t(ar, "تحميل Shizuku (GitHub)", "Download Shizuku"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 11f, 10);
        dlGithub.setGravity(Gravity.CENTER);
        dlGithub.setOnClickListener(v -> openExternalUrl(activity, SHIZUKU_GITHUB_URL));
        LinearLayout.LayoutParams b1Lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        b1Lp.setMarginEnd(UiKit.dp(activity, 6));
        szBtns.addView(dlGithub, b1Lp);

        TextView dlPlay = UiKit.makePill(activity,
                szInstalled ? Strings.t(ar, "فتح / تفعيل", "Open / Grant") : "Google Play",
                UiKit.BG_CARD, UiKit.BORDER_STRONG, UiKit.TEXT_MAIN, 11f, 10);
        dlPlay.setGravity(Gravity.CENTER);
        dlPlay.setOnClickListener(v -> {
            if (szInstalled) {
                if (!szRef.hasShizukuPermission()) {
                    szRef.requestPermission();
                }
                Intent launch = activity.getPackageManager().getLaunchIntentForPackage("moe.shizuku.privileged.api");
                if (launch != null) activity.startActivity(launch);
            } else {
                openExternalUrl(activity, SHIZUKU_PLAY_URL);
            }
        });
        szBtns.addView(dlPlay, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        szCard.addView(szBtns);
        body.addView(szCard);

        // 2. Permissions & Transparency Cards
        addSectionHeader(activity, body, Strings.t(ar,
                "الصلاحيات المطلوبة وسبب الوصول لكل منها",
                "Required Permissions & What Each Accesses"));

        boolean notifOk = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(activity, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
        boolean locOk = ContextCompat.checkSelfPermission(activity, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        boolean btOk = Build.VERSION.SDK_INT < 31 || ContextCompat.checkSelfPermission(activity, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED;
        boolean usageOk = hasUsageStatsPermission(activity);

        addPermItem(activity, body,
                Strings.t(ar, "الإشعارات (POST_NOTIFICATIONS)", "Notifications (POST_NOTIFICATIONS)"),
                notifOk, ar,
                Strings.t(ar,
                        "تُستخدم لإظهار تنبيهات درع VPN ومراقب الأذونات الحي وحالة المهام في الخلفية.",
                        "Used for VPN Shield status, Live Permission Monitor alerts, and background task updates."),
                null, null);

        addPermItem(activity, body,
                Strings.t(ar, "الموقع والشبكة (LOCATION & WIFI)", "Location & Wi-Fi (FINE_LOCATION)"),
                locOk, ar,
                Strings.t(ar,
                        "يشترط أندرويد صلاحية الموقع لفحص شبكات Wi-Fi القريبة وأجهزة الشبكة المحلية LAN /24 في رادار الشبكة فقط (لا يتم تتبع موقعك).",
                        "Required by Android to scan nearby Wi-Fi SSIDs and LAN /24 hosts in Wireless Radar (no location tracking)."),
                null, null);

        addPermItem(activity, body,
                Strings.t(ar, "البلوتوث (BLUETOOTH_SCAN / CONNECT)", "Bluetooth (BLUETOOTH_SCAN / CONNECT)"),
                btOk, ar,
                Strings.t(ar,
                        "يُستخدم حصراً في أداة Wireless Radar لاكتشاف أجهزة البلوتوث القريبة.",
                        "Used strictly inside Wireless Radar to detect nearby Bluetooth devices."),
                null, null);

        addPermItem(activity, body,
                Strings.t(ar, "إحصائيات الاستخدام (USAGE_ACCESS)", "Usage Access (PACKAGE_USAGE_STATS)"),
                usageOk, ar,
                Strings.t(ar,
                        "يُستخدم لقراءة نشاط التطبيقات المستهلكة للبطارية وسجل استخدام الأذونات في مراقب الأذونات الحي.",
                        "Used to inspect app usage/battery drain and permission activity in Live Permission Monitor."),
                Strings.t(ar, "فتح الإعدادات", "Open Settings"),
                () -> {
                    try {
                        activity.startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
                    } catch (Throwable ignored) {}
                });

        addPermItem(activity, body,
                Strings.t(ar, "خدمة VPN المحلية (LocalDnsVpnService)", "Local VPN Service (On-Device Filter)"),
                LocalDnsVpnService.isRunning, ar,
                Strings.t(ar,
                        "لتصفية الإعلانات والمتتبعات والنطاقات الخبيثة محلياً على جهازك فقط دون إرسال بياناتك لأي خادم خارجي.",
                        "Filters ads, trackers & malicious domains locally on your device without external VPN servers."),
                null, null);

        addPermItem(activity, body,
                Strings.t(ar, "البصمة والتطبيقات المثبتة (BIOMETRIC / PACKAGES)", "Biometric & App List (QUERY_ALL_PACKAGES)"),
                true, ar,
                Strings.t(ar,
                        "• البصمة: لقفل التطبيق والخزنة المشفرة (AndroidKeyStore AES-256-GCM).\n• الحزم المثبتة: لفاحص متتبعات APK وتنظيف الكاش ومدير التطبيقات.",
                        "• Biometric: App Lock & encrypted vaults (AndroidKeyStore AES-256-GCM).\n• Installed Packages: APK Tracker Scanner, Cache Cleaner & App Manager."),
                null, null);

        // One-tap Grant All Runtime Permissions Button
        TextView grantBtn = UiKit.makePill(activity,
                Strings.t(ar, "منح صلاحيات التشغيل الآن (إشعارات + موقع + بلوتوث)", "Grant Runtime Permissions Now"),
                UiKit.ACCENT_GREEN, Color.TRANSPARENT, Color.BLACK, 12f, 12);
        grantBtn.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        gp.topMargin = UiKit.dp(activity, 8);
        grantBtn.setLayoutParams(gp);
        grantBtn.setOnClickListener(v -> requestRuntimePermissions(activity, ar));
        body.addView(grantBtn);

        final AlertDialog[] dlg = new AlertDialog[1];
        dlg[0] = UiKit.showStyledModal(
                activity,
                Strings.t(ar, "دليل الصلاحيات وإعداد Shizuku", "Permissions & Shizuku Guide"),
                Strings.t(ar, "شفافية كاملة: ما يصل إليه التطبيق ولماذا", "Full transparency: what MSFVENOME accesses & why"),
                scroll,
                Strings.t(ar, "فهمت / متابعة", "Got It / Continue")
        );
        if (markDoneOnDismiss && dlg[0] != null) {
            dlg[0].setOnDismissListener(d -> markDone(activity));
        }
    }

    public static void requestRuntimePermissions(Activity activity, boolean ar) {
        List<String> req = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(activity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            req.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        if (ContextCompat.checkSelfPermission(activity, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            req.add(Manifest.permission.ACCESS_FINE_LOCATION);
        }
        if (ContextCompat.checkSelfPermission(activity, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            req.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        }
        if (Build.VERSION.SDK_INT >= 31) {
            if (ContextCompat.checkSelfPermission(activity, Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED) {
                req.add(Manifest.permission.BLUETOOTH_SCAN);
            }
            if (ContextCompat.checkSelfPermission(activity, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                req.add(Manifest.permission.BLUETOOTH_CONNECT);
            }
        }
        if (req.isEmpty()) {
            Toast.makeText(activity, Strings.t(ar, "جميع صلاحيات التشغيل ممنوحة بالفعل!", "All runtime permissions are already granted!"), Toast.LENGTH_SHORT).show();
        } else {
            ActivityCompat.requestPermissions(activity, req.toArray(new String[0]), REQ_RUNTIME_PERMS);
        }
    }

    private static void addSectionHeader(Context ctx, LinearLayout host, String title) {
        TextView tv = new TextView(ctx);
        tv.setText(title);
        tv.setTextColor(UiKit.ACCENT_PURPLE);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = UiKit.dp(ctx, 10);
        lp.bottomMargin = UiKit.dp(ctx, 6);
        host.addView(tv, lp);
    }

    private static void addPermItem(
            Context ctx, LinearLayout host, String title, boolean granted, boolean ar,
            String reason, String actionLabel, Runnable action
    ) {
        LinearLayout card = UiKit.makeCard(ctx, UiKit.BG_CARD, UiKit.BORDER);
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        TextView t = new TextView(ctx);
        t.setText(title);
        t.setTextColor(UiKit.TEXT_MAIN);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        row.addView(t, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView badge = UiKit.makePill(ctx,
                granted ? Strings.t(ar, "ممنوحة", "Granted") : Strings.t(ar, "مطلوبة", "Needed"),
                UiKit.BG_CARD_ALT,
                granted ? UiKit.ACCENT_GREEN : UiKit.ACCENT_ORANGE,
                granted ? UiKit.ACCENT_GREEN : UiKit.ACCENT_ORANGE,
                9.5f, 8);
        row.addView(badge);
        card.addView(row);

        TextView r = new TextView(ctx);
        r.setText(reason);
        r.setTextColor(UiKit.TEXT_SUB);
        r.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        r.setLineSpacing(0f, 1.15f);
        r.setPadding(0, UiKit.dp(ctx, 4), 0, 0);
        card.addView(r);

        if (actionLabel != null && action != null) {
            TextView btn = UiKit.makePill(ctx, actionLabel, UiKit.BG_CARD_ALT, UiKit.BORDER_STRONG, UiKit.ACCENT_BLUE, 10.5f, 8);
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            bp.topMargin = UiKit.dp(ctx, 6);
            btn.setOnClickListener(v -> action.run());
            card.addView(btn, bp);
        }

        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cp.bottomMargin = UiKit.dp(ctx, 6);
        host.addView(card, cp);
    }

    private static boolean isPackageInstalled(Context ctx, String pkg) {
        try {
            ctx.getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean hasUsageStatsPermission(Context ctx) {
        try {
            AppOpsManager appOps = (AppOpsManager) ctx.getSystemService(Context.APP_OPS_SERVICE);
            if (appOps == null) return false;
            int mode = appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.getPackageName());
            return mode == AppOpsManager.MODE_ALLOWED;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void openExternalUrl(Context ctx, String url) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
        } catch (Throwable t) {
            Toast.makeText(ctx, url, Toast.LENGTH_LONG).show();
        }
    }
}
