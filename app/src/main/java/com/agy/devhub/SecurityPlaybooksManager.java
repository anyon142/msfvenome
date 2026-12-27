package com.agy.devhub;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.VpnService;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Security Playbooks & Automated Trigger Engine (If-This-Then-That).
 * Hooks into PermissionMonitorService ticks and offers 1-tap tactical playbooks.
 */
public final class SecurityPlaybooksManager {

    private static final String PREFS = "devhub_prefs";
    private static final String KEY_RULE_OPEN_WIFI = "pb_rule_open_wifi_lockdown";
    private static final String KEY_RULE_SENSOR_GUARD = "pb_rule_sensor_revoke";
    private static final String KEY_PB_LOG = "pb_execution_log_json";
    private static final String NOTIF_CH = "msf_playbooks_alerts";
    private static long lastOpenWifiTriggerMs = 0L;
    private static String lastHandledEventId = "";

    private SecurityPlaybooksManager() {
    }

    public static boolean isOpenWifiRuleEnabled(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_RULE_OPEN_WIFI, true);
    }

    public static boolean isSensorRevokeRuleEnabled(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_RULE_SENSOR_GUARD, false);
    }

    public static void show(Activity activity, ShizukuHelper shizuku, boolean ar, Runnable onChanged) {
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);

        final Runnable[] renderHolder = new Runnable[1];
        renderHolder[0] = () -> {
            root.removeAllViews();
            boolean rWifi = isOpenWifiRuleEnabled(activity);
            boolean rSens = isSensorRevokeRuleEnabled(activity);

            // Auto Trigger Rules Card
            LinearLayout rulesCard = UiKit.makeCard(activity, 13, 12);
            TextView rh = new TextView(activity);
            rh.setText(Strings.t(ar, "القواعد التلقائية (Auto-Triggers)", "AUTOMATED SECURITY TRIGGERS"));
            rh.setTextColor(UiKit.ACCENT_BLUE);
            rh.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            rh.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            rulesCard.addView(rh);

            rulesCard.addView(UiKit.makeCleanSwitchRow(
                    activity, R.drawable.ic_vec_network,
                    Strings.t(ar, "حماية تلقائية عند Wi-Fi عام/مفتوح", "Open/Public Wi-Fi Auto-Shield"),
                    Strings.t(ar, "تشغيل جدار DNS المحلي وتنبيهك عند اتصال شبكة غير مشفرة", "Auto-start Local DNS VPN & alert on open Wi-Fi"),
                    rWifi,
                    () -> {
                        activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                                .edit().putBoolean(KEY_RULE_OPEN_WIFI, !rWifi).apply();
                        renderHolder[0].run();
                    }
            ));

            rulesCard.addView(UiKit.makeCleanSwitchRow(
                    activity, R.drawable.ic_vec_alert,
                    Strings.t(ar, "سحب أذونات الكاميرا/المايك المريبة تلقائياً", "Auto-Revoke Rogue Camera/Mic"),
                    Strings.t(ar, "يسحب إذن AppOps عبر Shizuku فور رصد استخدام مفاجئ بالخلفية", "Revoke AppOps via Shizuku on ALERT sensor events"),
                    rSens,
                    () -> {
                        activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                                .edit().putBoolean(KEY_RULE_SENSOR_GUARD, !rSens).apply();
                        renderHolder[0].run();
                    }
            ));
            root.addView(rulesCard);

            // 1-Tap Playbooks Card
            LinearLayout pbCard = UiKit.makeCard(activity, 13, 12);
            TextView ph = new TextView(activity);
            ph.setText(Strings.t(ar, "بلاي بوك تكتيكي بنقرة واحدة (1-Tap Playbooks)", "TACTICAL PLAYBOOKS"));
            ph.setTextColor(UiKit.ACCENT_PURPLE);
            ph.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            ph.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            pbCard.addView(ph);

            LinearLayout r1 = new LinearLayout(activity);
            r1.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp1.topMargin = UiKit.dp(activity, 8);

            TextView travelBtn = UiKit.makePill(activity, Strings.t(ar, "وضع السفر / شبكات عامة", "Travel Lockdown"),
                    UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 11.5f, 9);
            travelBtn.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams b1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            b1.setMarginEnd(UiKit.dp(activity, 6));
            r1.addView(travelBtn, b1);

            TextView ghostBtn = UiKit.makePill(activity, Strings.t(ar, "قفل الشبح الأقصى", "Max Ghost Lockdown"),
                    UiKit.ACCENT_DANGER, Color.TRANSPARENT, Color.WHITE, 11.5f, 9);
            ghostBtn.setGravity(Gravity.CENTER);
            r1.addView(ghostBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            pbCard.addView(r1, lp1);

            travelBtn.setOnClickListener(v -> {
                runTravelLockdown(activity, shizuku, ar);
                if (onChanged != null) onChanged.run();
                renderHolder[0].run();
            });
            ghostBtn.setOnClickListener(v -> {
                runMaxGhostLockdown(activity, shizuku, ar);
                if (onChanged != null) onChanged.run();
                renderHolder[0].run();
            });
            root.addView(pbCard);

            // Audit Log Card
            LinearLayout logCard = UiKit.makeCard(activity, 13, 12);
            TextView lh = new TextView(activity);
            lh.setText(Strings.t(ar, "سجل تنفيذ القواعد (Playbook Audit)", "EXECUTION AUDIT LOG"));
            lh.setTextColor(UiKit.TEXT_MAIN);
            lh.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            lh.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            logCard.addView(lh);

            TextView lBody = new TextView(activity);
            lBody.setText(getFormattedLog(activity, ar));
            lBody.setTextColor(UiKit.TEXT_SUB);
            lBody.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
            lBody.setTypeface(Typeface.MONOSPACE);
            lBody.setPadding(0, UiKit.dp(activity, 6), 0, 0);
            logCard.addView(lBody);
            root.addView(logCard);
        };

        renderHolder[0].run();

        UiKit.showStyledModal(
                activity,
                Strings.t(ar, "محرك الأتمتة الأمنية (Playbooks)", "Security Playbooks & Auto-Triggers"),
                Strings.t(ar, "تنفيذ قواعد الحماية تلقائياً عند الاتصال بشبكة أو استخدام أذونات حساسة",
                        "Automated security triggers & 1-tap tactical lockdown playbooks"),
                root,
                Strings.t(ar, "إغلاق", "Close")
        );
    }

    public static void evaluateBackgroundTick(Context ctx, boolean ar) {
        try {
            if (isOpenWifiRuleEnabled(ctx) && isConnectedToOpenWifi(ctx)) {
                long now = System.currentTimeMillis();
                if (now - lastOpenWifiTriggerMs > 180_000L) {
                    lastOpenWifiTriggerMs = now;
                    appendLog(ctx, "AUTO-TRIGGER: Open/Unencrypted Wi-Fi detected -> Arming Local VPN");
                    if (!LocalDnsVpnService.isRunning && VpnService.prepare(ctx) == null) {
                        Intent i = new Intent(ctx, LocalDnsVpnService.class);
                        i.setAction(LocalDnsVpnService.ACTION_START);
                        if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i);
                        else ctx.startService(i);
                    }
                    postAlert(ctx,
                            Strings.t(ar, "تنبيه شبكة Wi-Fi مفتوحة!", "Open Wi-Fi Triggered Shield"),
                            Strings.t(ar, "تم رصد شبكة بدون تشفير وتفعيل جدار DNS المحلي تلقائياً.",
                                    "Unencrypted Wi-Fi detected; Local DNS VPN firewall armed."));
                }
            }

            if (isSensorRevokeRuleEnabled(ctx)) {
                List<LivePermissionMonitorEngine.PermissionEvent> tl = LivePermissionMonitorEngine.get(ctx).getTimelineCopy();
                if (!tl.isEmpty()) {
                    LivePermissionMonitorEngine.PermissionEvent latest = tl.get(0);
                    if (latest.dedupeKey != null && !latest.dedupeKey.equals(lastHandledEventId)
                            && LivePermissionMonitorEngine.SEV_ALERT.equals(latest.severity)
                            && (LivePermissionMonitorEngine.CAT_CAMERA.equals(latest.category)
                            || LivePermissionMonitorEngine.CAT_MIC.equals(latest.category))) {
                        lastHandledEventId = latest.dedupeKey;
                        String op = LivePermissionMonitorEngine.CAT_CAMERA.equals(latest.category)
                                ? "CAMERA" : "RECORD_AUDIO";
                        ShizukuHelper sh = new ShizukuHelper(ctx);
                        if (sh.hasShizukuPermission()) {
                            sh.runCommandAsync("cmd appops set " + latest.packageName + " " + op + " ignore", r -> {
                                appendLog(ctx, "AUTO-REVOKE: " + op + " -> " + latest.packageName + " (" + (r.ok ? "OK" : "ERR") + ")");
                            });
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static void runTravelLockdown(Activity activity, ShizukuHelper shizuku, boolean ar) {
        PrivacySecuritySuite.setPrivacyScreenEnabled(activity, true);
        PrivacySecuritySuite.setClipboardGuardEnabled(activity, true);
        clearClipboard(activity);
        if (!LocalDnsVpnService.isRunning && VpnService.prepare(activity) == null) {
            TrafficMonitorDialog.startLocalVpnAfterPrepare(activity);
        }
        if (shizuku != null && shizuku.hasShizukuPermission()) {
            shizuku.runCommandAsync("settings put global adb_wifi_enabled 0", null);
        }
        appendLog(activity, "PLAYBOOK: Travel Lockdown executed (VPN + PrivacyScreen + Clipboard + ADB Wi-Fi OFF)");
        Toast.makeText(activity, Strings.t(ar, "تم تفعيل وضع السفر والحماية العامة", "Travel Lockdown active"), Toast.LENGTH_LONG).show();
    }

    private static void runMaxGhostLockdown(Activity activity, ShizukuHelper shizuku, boolean ar) {
        PrivacySecuritySuite.setPrivacyScreenEnabled(activity, true);
        PrivacySecuritySuite.setClipboardGuardEnabled(activity, true);
        PrivacySecuritySuite.setGhostMode(activity, true);
        PortalPrivacyShield.setRawBrowsingEnabled(activity, false);
        clearClipboard(activity);
        if (!LocalDnsVpnService.isRunning && VpnService.prepare(activity) == null) {
            TrafficMonitorDialog.startLocalVpnAfterPrepare(activity);
        }
        if (shizuku != null && shizuku.hasShizukuPermission()) {
            shizuku.runCommandAsync("settings put global adb_wifi_enabled 0; settings put global adb_enabled 0", null);
        }
        appendLog(activity, "PLAYBOOK: Max Ghost Lockdown executed");
        Toast.makeText(activity, Strings.t(ar, "تم تفعيل قفل الشبح الأقصى!", "Max Ghost Lockdown armed"), Toast.LENGTH_LONG).show();
    }

    private static boolean isConnectedToOpenWifi(Context ctx) {
        ConnectivityManager cm = (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) return false;
        Network active = cm.getActiveNetwork();
        if (active == null) return false;
        NetworkCapabilities nc = cm.getNetworkCapabilities(active);
        if (nc == null || !nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return false;
        WifiManager wm = (WifiManager) ctx.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        if (wm == null) return false;
        if (Build.VERSION.SDK_INT >= 31) {
            WifiInfo wi = wm.getConnectionInfo();
            if (wi != null) {
                int sec = wi.getCurrentSecurityType();
                return sec == WifiInfo.SECURITY_TYPE_OPEN || sec == WifiInfo.SECURITY_TYPE_OWE;
            }
        }
        return false;
    }

    private static void clearClipboard(Context ctx) {
        try {
            ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                if (Build.VERSION.SDK_INT >= 28) cm.clearPrimaryClip();
                else cm.setPrimaryClip(ClipData.newPlainText("", ""));
            }
        } catch (Throwable ignored) {
        }
    }

    private static void appendLog(Context ctx, String msg) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        try {
            JSONArray arr = new JSONArray(sp.getString(KEY_PB_LOG, "[]"));
            String ts = new SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(new Date());
            arr.put("[" + ts + "] " + msg);
            while (arr.length() > 20) arr.remove(0);
            sp.edit().putString(KEY_PB_LOG, arr.toString()).apply();
        } catch (Throwable ignored) {
        }
    }

    private static String getFormattedLog(Context ctx, boolean ar) {
        try {
            JSONArray arr = new JSONArray(ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_PB_LOG, "[]"));
            if (arr.length() == 0) {
                return Strings.t(ar, "لم تُنفّذ أي قواعد بعد.", "No playbook triggers executed yet.");
            }
            StringBuilder sb = new StringBuilder();
            for (int i = arr.length() - 1; i >= 0; i--) {
                sb.append(arr.optString(i)).append("\n");
            }
            return sb.toString().trim();
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static void postAlert(Context ctx, String title, String text) {
        try {
            NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            if (Build.VERSION.SDK_INT >= 26) {
                nm.createNotificationChannel(new NotificationChannel(
                        NOTIF_CH, "MSFVENOME Playbook Alerts", NotificationManager.IMPORTANCE_HIGH));
            }
            Notification n = (Build.VERSION.SDK_INT >= 26
                    ? new Notification.Builder(ctx, NOTIF_CH)
                    : new Notification.Builder(ctx))
                    .setSmallIcon(R.drawable.ic_vec_shield)
                    .setContentTitle(title)
                    .setContentText(text)
                    .setAutoCancel(true)
                    .build();
            nm.notify(3381, n);
        } catch (Throwable ignored) {
        }
    }
}
