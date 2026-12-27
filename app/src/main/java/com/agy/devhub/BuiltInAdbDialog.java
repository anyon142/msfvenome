package com.agy.devhub;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.provider.Settings;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.concurrent.Executors;

/**
 * In-app Shizuku & Wireless Debugging ADB Activator (Zero-Emoji).
 * Lets the user pair Wireless Debugging, connect MSFVENOME's built-in ADB shell,
 * and bootstrap external Shizuku without leaving the app or using a PC.
 */
public final class BuiltInAdbDialog {

    private BuiltInAdbDialog() {
    }

    public static void show(Activity activity, ShizukuHelper shizuku, boolean ar, Runnable onChanged) {
        BuiltInAdbManager adb = BuiltInAdbManager.get(activity);

        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);

        // Live status summary box
        LinearLayout statusCard = UiKit.makeCard(activity, false);
        TextView statusTv = new TextView(activity);
        statusTv.setTextColor(UiKit.TEXT_MAIN);
        statusTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        statusTv.setTypeface(Typeface.MONOSPACE);
        statusTv.setLineSpacing(UiKit.dp(activity, 3), 1f);
        statusCard.addView(statusTv);

        Runnable refreshStatusText = () -> {
            boolean builtIn = adb.isConnectedSafe();
            boolean extPerm = shizuku != null && shizuku.isExternalShizukuAuthorized();
            boolean extBinder = shizuku != null && shizuku.isBinderReady();
            boolean writeSec = BuiltInAdbManager.hasWriteSecureSettings(activity);
            StringBuilder sb = new StringBuilder();
            sb.append(Strings.t(ar, "النواة المدمجة (Built-in ADB): ", "Built-in ADB Shell: "))
                    .append(builtIn ? "ACTIVE (uid=2000)" : "STANDBY").append("\n");
            sb.append(Strings.t(ar, "خدمة Shizuku: ", "External Shizuku: "))
                    .append(extPerm ? "AUTHORIZED" : (extBinder ? "RUNNING (Need Perm)" : "STOPPED")).append("\n");
            sb.append(Strings.t(ar, "تفعيل اللاسلكي التلقائي (WRITE_SECURE): ", "Self-Enable Wireless Debug: "))
                    .append(writeSec ? "READY (1-Tap)" : "NEEDS 1-TIME PAIR");
            statusTv.setText(sb.toString());
        };
        refreshStatusText.run();
        body.addView(statusCard);

        final LinearLayout[] autoRowHolder = new LinearLayout[1];
        boolean autoStartOn = BuiltInAdbManager.isAutoStartEnabled(activity);
        LinearLayout autoStartRow = UiKit.makeOptionRow(
                activity,
                Strings.t(ar, "تشغيل Shizuku وتصحيح اللاسلكي تلقائياً عند فتح التطبيق",
                        "Auto-Enable Wireless Debug & Start Shizuku on Launch"),
                Strings.t(ar, "يفعّل Wireless Debugging تلقائياً ويشغّل Shizuku المدمج والخارجي بدون فتح تطبيق Shizuku",
                        "Self-starts Wireless ADB & Shizuku server inside MSFVENOME without opening Shizuku app"),
                autoStartOn,
                UiKit.ACCENT_GREEN
        );
        autoStartRow.setOnClickListener(v -> {
            boolean next = !BuiltInAdbManager.isAutoStartEnabled(activity);
            BuiltInAdbManager.setAutoStartEnabled(activity, next);
            autoStartRow.setBackground(UiKit.rippleRound(activity,
                    next ? Color.parseColor("#162338") : UiKit.BG_CARD_ALT,
                    next ? UiKit.ACCENT_GREEN : UiKit.BORDER, 14));
            if (autoStartRow.getChildAt(0) instanceof TextView) {
                ((TextView) autoStartRow.getChildAt(0)).setText((next ? "[ACTIVE] " : "")
                        + Strings.t(ar, "تشغيل Shizuku وتصحيح اللاسلكي تلقائياً عند فتح التطبيق",
                        "Auto-Enable Wireless Debug & Start Shizuku on Launch"));
            }
        });
        body.addView(autoStartRow);

        // Quick 1-Tap Actions (Auto-Connect / Grant Shizuku / Root)
        LinearLayout quickRow = new LinearLayout(activity);
        quickRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams qrLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        qrLp.bottomMargin = UiKit.dp(activity, 8);
        quickRow.setLayoutParams(qrLp);

        TextView autoBtn = UiKit.makePill(activity,
                Strings.t(ar, "تشغيل فوري (Auto-Connect)", "Auto-Start & Connect"),
                UiKit.ACCENT_GREEN, Color.TRANSPARENT, Color.WHITE, 12f, 10);
        LinearLayout.LayoutParams abLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        abLp.setMarginEnd(UiKit.dp(activity, 6));
        quickRow.addView(autoBtn, abLp);

        TextView openDevBtn = UiKit.makePill(activity,
                Strings.t(ar, "فتح تصحيح اللاسلكي", "Wireless Debug Settings"),
                UiKit.BG_CARD_ALT, UiKit.ACCENT_BLUE, UiKit.ACCENT_BLUE, 11.5f, 10);
        quickRow.addView(openDevBtn);
        body.addView(quickRow);

        openDevBtn.setOnClickListener(v -> {
            try {
                activity.startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
            } catch (Throwable t) {
                Toast.makeText(activity, Strings.t(ar, "افتح خيارات المطور ثم تصحيح أخطاء الشبكة اللاسلكية", "Open Developer Options -> Wireless Debugging"), Toast.LENGTH_LONG).show();
            }
        });

        // Wireless Debugging TLS Pairing Box
        LinearLayout pairCard = UiKit.makeCard(activity, false);
        TextView pairTitle = new TextView(activity);
        pairTitle.setText(Strings.t(ar, "الاقتران التلقائي بـ Wireless Debugging (من داخل التطبيق)",
                "Wireless Debugging Pairing (In-App)"));
        pairTitle.setTextColor(UiKit.ACCENT_BLUE);
        pairTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        pairTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        pairTitle.setPadding(0, 0, 0, UiKit.dp(activity, 6));
        pairCard.addView(pairTitle);

        TextView pairHint = new TextView(activity);
        pairHint.setText(Strings.t(ar,
                "فعّل Wireless Debugging -> اختر (اقتران برمز الاقتران). سيكتشف المنفذ تلقائياً أو أدخله يدوياً:",
                "Enable Wireless Debugging -> Pair device with pairing code. Port auto-detects via mDNS:"));
        pairHint.setTextColor(UiKit.TEXT_SUB);
        pairHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        pairHint.setPadding(0, 0, 0, UiKit.dp(activity, 8));
        pairCard.addView(pairHint);

        LinearLayout netRow = new LinearLayout(activity);
        netRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams nrLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        nrLp.bottomMargin = UiKit.dp(activity, 8);
        netRow.setLayoutParams(nrLp);

        EditText hostInput = makeInput(activity, "Host (127.0.0.1)", InputType.TYPE_CLASS_TEXT);
        hostInput.setText("127.0.0.1");
        LinearLayout.LayoutParams hiLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.2f);
        hiLp.setMarginEnd(UiKit.dp(activity, 6));
        netRow.addView(hostInput, hiLp);

        EditText pairPortInput = makeInput(activity, Strings.t(ar, "منفذ الاقتران", "Pair Port"), InputType.TYPE_CLASS_NUMBER);
        netRow.addView(pairPortInput, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        pairCard.addView(netRow);

        EditText codeInput = makeInput(activity, Strings.t(ar, "رمز الاقتران (6 أرقام)", "6-digit Pairing Code"), InputType.TYPE_CLASS_NUMBER);
        LinearLayout.LayoutParams ciLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        ciLp.bottomMargin = UiKit.dp(activity, 8);
        pairCard.addView(codeInput, ciLp);

        EditText connectPortInput = makeInput(activity, Strings.t(ar, "منفذ الاتصال الاختياري (تلقائي عبر mDNS)", "Optional Connect Port (auto mDNS)"), InputType.TYPE_CLASS_NUMBER);
        LinearLayout.LayoutParams cpLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cpLp.bottomMargin = UiKit.dp(activity, 8);
        pairCard.addView(connectPortInput, cpLp);

        TextView discStatusTv = new TextView(activity);
        discStatusTv.setText(Strings.t(ar, "mDNS: جاري البحث عن منافذ تصحيح الأخطاء...", "mDNS: Listening for Wireless Debugging ports..."));
        discStatusTv.setTextColor(UiKit.TEXT_SUB);
        discStatusTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        discStatusTv.setTypeface(Typeface.MONOSPACE);
        discStatusTv.setPadding(0, 0, 0, UiKit.dp(activity, 8));
        pairCard.addView(discStatusTv);

        LinearLayout pairBtns = new LinearLayout(activity);
        pairBtns.setOrientation(LinearLayout.HORIZONTAL);
        TextView pairStartBtn = UiKit.makePill(activity,
                Strings.t(ar, "اقتران وتشغيل الآن", "Pair & Start Built-in"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 12f, 10);
        LinearLayout.LayoutParams psLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.3f);
        psLp.setMarginEnd(UiKit.dp(activity, 6));
        pairBtns.addView(pairStartBtn, psLp);

        TextView rootBtn = UiKit.makePill(activity,
                Strings.t(ar, "Root (su)", "Root (su)"),
                UiKit.BG_CARD_ALT, UiKit.BORDER_STRONG, UiKit.ACCENT_FIREFOX, 12f, 10);
        pairBtns.addView(rootBtn);
        pairCard.addView(pairBtns);
        body.addView(pairCard);

        TextView logView = new TextView(activity);
        logView.setTextColor(UiKit.ACCENT_GREEN);
        logView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        logView.setTypeface(Typeface.MONOSPACE);
        GradientDrawable lBg = new GradientDrawable();
        lBg.setColor(Color.parseColor("#07090D"));
        lBg.setCornerRadius(UiKit.dp(activity, 10));
        lBg.setStroke(UiKit.dp(activity, 1), UiKit.BORDER);
        logView.setBackground(lBg);
        int lp = UiKit.dp(activity, 10);
        logView.setPadding(lp, lp, lp, lp);
        logView.setText(Strings.t(ar, "جاهز لتشغيل Shizuku المدمج أو الخارجي...", "Ready to pair or activate ADB / Shizuku..."));
        body.addView(logView);

        adb.startDiscovery(new BuiltInAdbManager.DiscoveryListener() {
            @Override
            public void onPairingServiceFound(String host, int port) {
                hostInput.setText(host);
                pairPortInput.setText(String.valueOf(port));
                discStatusTv.setTextColor(UiKit.ACCENT_GREEN);
                discStatusTv.setText(Strings.t(ar,
                        "تم اكتشاف منفذ الاقتران تلقائياً: " + host + ":" + port,
                        "Pairing port detected: " + host + ":" + port));
            }

            @Override
            public void onConnectServiceFound(String host, int port) {
                if (hostInput.getText().toString().trim().isEmpty()) hostInput.setText(host);
                connectPortInput.setText(String.valueOf(port));
                discStatusTv.setTextColor(UiKit.ACCENT_GREEN);
                discStatusTv.setText(Strings.t(ar,
                        "تم اكتشاف منفذ الاتصال: " + host + ":" + port,
                        "ADB Connect port ready: " + host + ":" + port));
            }
        });

        autoBtn.setOnClickListener(v -> {
            logView.setText(Strings.t(ar,
                    "جاري تفعيل Wireless Debugging تلقائياً والاتصال بـ Shizuku من داخل التطبيق...",
                    "Self-enabling Wireless Debugging, connecting ADB TLS & starting Shizuku..."));
            int cPort = safeParsePort(connectPortInput.getText().toString());
            String host = hostInput.getText().toString().trim();
            Executors.newSingleThreadExecutor().execute(() -> {
                BuiltInAdbManager.enableWirelessDebuggingDirectly(activity);
                ShizukuHelper.ExecResult autoRes = adb.autoStartWirelessAndShizukuBlocking(activity);
                String msg;
                if (autoRes.ok) {
                    msg = "AUTO-STARTED -> " + autoRes.output;
                } else {
                    boolean manualOk = cPort > 0 && adb.connectBest(activity, host, cPort);
                    if (manualOk) {
                        ShizukuHelper.ExecResult boot = adb.bootstrapShizukuAndGrants();
                        msg = "CONNECTED -> " + boot.output;
                    } else if (shizuku != null && shizuku.isExternalShizukuAuthorized()) {
                        shizuku.runCommandAsync(
                                "P=$(pm path moe.shizuku.privileged.api | sed 's/package://;s|/base.apk||'); "
                                        + "pm grant " + activity.getPackageName() + " android.permission.WRITE_SECURE_SETTINGS; "
                                        + "settings put global adb_wifi_enabled 1; echo WIRELESS_ENABLED",
                                r -> {});
                        msg = Strings.t(ar, "تم تفعيل تصحيح اللاسلكي عبر Shizuku النشط!", "Wireless Debug activated via active Shizuku!");
                    } else {
                        msg = autoRes.output;
                    }
                }
                activity.runOnUiThread(() -> {
                    logView.setText(msg);
                    refreshStatusText.run();
                    if (onChanged != null) onChanged.run();
                });
            });
        });

        pairStartBtn.setOnClickListener(v -> {
            String host = hostInput.getText().toString().trim();
            int pPort = safeParsePort(pairPortInput.getText().toString());
            String code = codeInput.getText().toString().trim();
            int cPort = safeParsePort(connectPortInput.getText().toString());
            if (pPort <= 0 || code.length() < 6) {
                Toast.makeText(activity, Strings.t(ar, "أدخل منفذ الاقتران ورمز الـ 6 أرقام", "Enter Pairing Port & 6-digit code"), Toast.LENGTH_SHORT).show();
                return;
            }
            logView.setText(Strings.t(ar, "جاري الاقتران TLSv1.3 على " + host + ":" + pPort + "...", "Pairing TLS on " + host + ":" + pPort + "..."));
            Executors.newSingleThreadExecutor().execute(() -> {
                String msg;
                try {
                    boolean paired = adb.pairWireless(host, pPort, code);
                    if (paired) {
                        boolean conn = adb.connectBest(activity, host, cPort);
                        if (conn) {
                            ShizukuHelper.ExecResult boot = adb.bootstrapShizukuAndGrants();
                            msg = "PAIRED & ACTIVE -> " + boot.output;
                        } else {
                            msg = Strings.t(ar,
                                    "تم الاقتران بنجاح! اضغط الآن (تشغيل فوري Auto-Connect) للاتصال",
                                    "Paired OK! Now tap Auto-Start & Connect.");
                        }
                    } else {
                        msg = Strings.t(ar, "فشل الاقتران — تأكد من المنفذ والرمز", "Pairing returned false — check port & code");
                    }
                } catch (Throwable t) {
                    msg = "Pair error: " + t.getMessage();
                }
                final String finalMsg = msg;
                activity.runOnUiThread(() -> {
                    logView.setText(finalMsg);
                    refreshStatusText.run();
                    if (onChanged != null) onChanged.run();
                });
            });
        });

        rootBtn.setOnClickListener(v -> {
            logView.setText(Strings.t(ar, "محاولة التشغيل بصلاحية Root (su)...", "Attempting su bootstrap..."));
            Executors.newSingleThreadExecutor().execute(() -> {
                ShizukuHelper.ExecResult res = BuiltInAdbManager.tryRootBootstrap(activity);
                activity.runOnUiThread(() -> {
                    logView.setText(res.output);
                    refreshStatusText.run();
                    if (onChanged != null) onChanged.run();
                });
            });
        });

        AlertDialog d = UiKit.showStyledModal(
                activity,
                Strings.t(ar, "Shizuku المدمج ومنفذ ADB اللاسلكي", "Built-in Shizuku & Wireless ADB"),
                Strings.t(ar, "تشغيل وتوصيل الصلاحيات من داخل MSFVENOME بدون كمبيوتر", "Activate uid=2000 shell & Shizuku directly in-app"),
                body,
                Strings.t(ar, "إغلاق", "Close")
        );
        d.setOnDismissListener(dialog -> adb.stopDiscovery());
        if (d.getWindow() != null) {
            d.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    | WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
        }
    }

    private static int safeParsePort(String s) {
        try {
            return Integer.parseInt(s != null ? s.trim() : "");
        } catch (Throwable ignored) {
            return -1;
        }
    }

    private static EditText makeInput(Activity a, String hint, int type) {
        EditText et = new EditText(a);
        et.setHint(hint);
        et.setInputType(type);
        et.setSingleLine(true);
        et.setTextColor(UiKit.TEXT_MAIN);
        et.setHintTextColor(UiKit.TEXT_SUB);
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(UiKit.BG_CANVAS);
        bg.setCornerRadius(UiKit.dp(a, 10));
        bg.setStroke(UiKit.dp(a, 1), UiKit.BORDER);
        et.setBackground(bg);
        int p = UiKit.dp(a, 10);
        et.setPadding(p, p, p, p);
        return et;
    }
}
