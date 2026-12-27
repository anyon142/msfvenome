package com.agy.devhub;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

/**
 * Advanced System Engineering & Hardware Control Suite:
 * 1) Battery Health HAL, Current/Voltage & Thermal + Top CPU Inspector
 * 2) UFS Flash FSTRIM & ART Bytecode Compiler Turbo
 * 3) Display Peak Refresh Rate (60/90/120Hz), Resolution/DPI & Animation Speed
 * 4) Phantom Process Limit Unlock (Android 12-17) & Active WakeLock Hunter
 */
public final class SystemDeepToolsDialog {

    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private SystemDeepToolsDialog() {
    }

    public static void show(Activity activity, ShizukuHelper shizuku, boolean ar, int initialTab, Runnable onRefresh) {
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);

        final int[] tab = {Math.max(0, Math.min(3, initialTab))};
        final AlertDialog[] holder = new AlertDialog[1];

        LinearLayout tabRow = new LinearLayout(activity);
        tabRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams trLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        trLp.bottomMargin = UiKit.dp(activity, 10);
        tabRow.setLayoutParams(trLp);

        String[] labels = {
                Strings.t(ar, "بطارية/حرارة", "Battery/CPU"),
                Strings.t(ar, "تخزين/ART", "TRIM/ART"),
                Strings.t(ar, "شاشة/Hz", "Display/Hz"),
                Strings.t(ar, "WakeLocks", "Phantom/WL")
        };
        TextView[] pills = new TextView[4];
        for (int i = 0; i < 4; i++) {
            pills[i] = UiKit.makePill(activity, labels[i], UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_SUB, 10f, 9);
            pills[i].setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            if (i < 3) lp.setMarginEnd(UiKit.dp(activity, 4));
            tabRow.addView(pills[i], lp);
        }
        root.addView(tabRow);

        LinearLayout host = new LinearLayout(activity);
        host.setOrientation(LinearLayout.VERTICAL);
        root.addView(host);

        Runnable[] render = new Runnable[1];
        render[0] = () -> {
            for (int i = 0; i < 4; i++) {
                boolean active = tab[0] == i;
                pills[i].setBackground(UiKit.rippleRound(activity,
                        active ? UiKit.ACCENT_BLUE : UiKit.BG_CARD_ALT,
                        active ? Color.TRANSPARENT : UiKit.BORDER, 9));
                pills[i].setTextColor(active ? Color.WHITE : UiKit.TEXT_SUB);
            }
            host.removeAllViews();
            if (tab[0] == 0) buildBatteryThermalTab(activity, shizuku, host, ar);
            else if (tab[0] == 1) buildStorageArtTab(activity, shizuku, host, ar);
            else if (tab[0] == 2) buildDisplayHzTab(activity, shizuku, host, ar, onRefresh);
            else buildPhantomWakeTab(activity, shizuku, host, ar, onRefresh);
        };

        for (int i = 0; i < 4; i++) {
            final int idx = i;
            pills[i].setOnClickListener(v -> {
                tab[0] = idx;
                render[0].run();
            });
        }
        render[0].run();

        holder[0] = UiKit.showStyledModal(
                activity,
                Strings.t(ar, "مختبر هندسة النظام المتقدم", "Deep System Engineering Suite"),
                Strings.t(ar, "تحليل البطارية والحرارة، FSTRIM و ART Turbo، تردد الشاشة Hz، وWakeLocks بدون روت",
                        "Battery HAL & Thermal, UFS FSTRIM & ART, Display Refresh Hz, & Phantom Procs"),
                root,
                Strings.t(ar, "إغلاق", "Close")
        );
    }

    private static void buildBatteryThermalTab(Activity activity, ShizukuHelper shizuku, LinearLayout host, boolean ar) {
        LinearLayout card = UiKit.makeCard(activity, 13, 12);
        TextView hdr = new TextView(activity);
        hdr.setText(Strings.t(ar, "قياسات البطارية والعتاد الفورية", "Native Battery HAL & Thermal Telemetry"));
        hdr.setTextColor(UiKit.ACCENT_GREEN);
        hdr.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        hdr.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        card.addView(hdr);

        TextView hwTv = new TextView(activity);
        hwTv.setTextColor(UiKit.TEXT_MAIN);
        hwTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        hwTv.setTypeface(Typeface.MONOSPACE);
        hwTv.setLineSpacing(UiKit.dp(activity, 2), 1f);
        hwTv.setPadding(0, UiKit.dp(activity, 6), 0, UiKit.dp(activity, 8));
        hwTv.setText(readNativeBatteryStats(activity));
        card.addView(hwTv);

        TextView shTv = new TextView(activity);
        shTv.setTextColor(UiKit.TEXT_SUB);
        shTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        shTv.setTypeface(Typeface.MONOSPACE);
        shTv.setLineSpacing(UiKit.dp(activity, 2), 1f);
        shTv.setPadding(0, 0, 0, UiKit.dp(activity, 8));
        shTv.setText(Strings.t(ar, "اضغط قراءة حرارة المعالج وCPU عبر Shizuku...", "Tap below to sample dumpsys thermalservice & top CPU hogs..."));
        card.addView(shTv);

        TextView probeBtn = UiKit.makePill(activity, Strings.t(ar, "فحص الحرارة وأعلى عمليات CPU", "Inspect Thermal & Top CPU"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 11.5f, 9);
        probeBtn.setGravity(Gravity.CENTER);
        probeBtn.setOnClickListener(v -> {
            hwTv.setText(readNativeBatteryStats(activity));
            if (shizuku == null || !shizuku.hasShizukuPermission()) {
                shTv.setText(Strings.t(ar, "Shizuku غير متصل.", "Connect Shizuku first."));
                return;
            }
            shTv.setText("Sampling thermalservice & cpuinfo...");
            String cmd = "dumpsys thermalservice | grep -E 'Thermal Status:|Temperature\\{' | head -n 10; "
                    + "echo '--- TOP CPU ---'; "
                    + "dumpsys cpuinfo | grep -E '%|TOTAL:' | head -n 12";
            shizuku.runCommandAsync(cmd, res -> shTv.setText(res.output));
        });
        card.addView(probeBtn);
        host.addView(card);
    }

    private static void buildStorageArtTab(Activity activity, ShizukuHelper shizuku, LinearLayout host, boolean ar) {
        LinearLayout card = UiKit.makeCard(activity, 13, 12);
        TextView hdr = new TextView(activity);
        hdr.setText(Strings.t(ar, "صيانة ذاكرة UFS ومترجم ART Turbo", "UFS Flash FSTRIM & ART Bytecode Turbo"));
        hdr.setTextColor(UiKit.ACCENT_ORANGE);
        hdr.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        hdr.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        card.addView(hdr);

        TextView desc = new TextView(activity);
        desc.setText(Strings.t(ar,
                "• sm fstrim: يزيل البلوكات المهملة في ذاكرة الهاتف (NAND TRIM) لاستعادة سرعة القراءة والكتابة.\n"
                        + "• ART Speed Profile Compile: يترجم ملفات التطبيقات مسبقاً إلى كود معالج لتسريع الفتح وتقليل التقطيع.",
                "• sm fstrim: Reclaims stale flash NAND blocks to restore UFS write throughput.\n"
                        + "• ART speed-profile compile: Pre-compiles bytecode profiles ahead of time for faster cold starts."));
        desc.setTextColor(UiKit.TEXT_SUB);
        desc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        desc.setPadding(0, UiKit.dp(activity, 4), 0, UiKit.dp(activity, 8));
        card.addView(desc);

        TextView outTv = new TextView(activity);
        outTv.setTextColor(UiKit.ACCENT_GREEN);
        outTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.8f);
        outTv.setTypeface(Typeface.MONOSPACE);
        outTv.setPadding(0, UiKit.dp(activity, 6), 0, UiKit.dp(activity, 6));
        outTv.setText(Strings.t(ar, "جاهز لتنفيذ صيانة النظام...", "Ready to run storage / ART maintenance..."));

        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        TextView trimBtn = UiKit.makePill(activity, Strings.t(ar, "تنفيذ FSTRIM الآن", "Run UFS FSTRIM"),
                UiKit.ACCENT_GREEN, Color.TRANSPARENT, Color.WHITE, 11f, 9);
        trimBtn.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        tLp.setMarginEnd(UiKit.dp(activity, 6));
        row.addView(trimBtn, tLp);

        TextView artBtn = UiKit.makePill(activity, Strings.t(ar, "تسريع ART للتطبيق", "ART Turbo (This App)"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 11f, 9);
        artBtn.setGravity(Gravity.CENTER);
        row.addView(artBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(row);

        TextView trimCacheBtn = UiKit.makePill(activity, Strings.t(ar, "تنظيف كاش النظام الحر (trim-caches 999G)", "Deep Free-Space Trim Caches"),
                UiKit.BG_CARD_ALT, UiKit.ACCENT_ORANGE, UiKit.ACCENT_ORANGE, 11f, 9);
        trimCacheBtn.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tcLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tcLp.topMargin = UiKit.dp(activity, 8);
        card.addView(trimCacheBtn, tcLp);
        card.addView(outTv);

        trimBtn.setOnClickListener(v -> {
            if (shizuku == null || !shizuku.hasShizukuPermission()) {
                outTv.setText(Strings.t(ar, "شغّل Shizuku أولاً.", "Connect Shizuku first."));
                return;
            }
            outTv.setText("Running sm fstrim -v...");
            shizuku.runCommandAsync("sm fstrim -v && df -h /data | tail -n 2", res -> outTv.setText(res.output));
        });
        artBtn.setOnClickListener(v -> {
            if (shizuku == null || !shizuku.hasShizukuPermission()) {
                outTv.setText(Strings.t(ar, "شغّل Shizuku أولاً.", "Connect Shizuku first."));
                return;
            }
            outTv.setText("Compiling ART speed profile for " + activity.getPackageName() + "...");
            shizuku.runCommandAsync("cmd package compile -m speed -f " + activity.getPackageName(),
                    res -> outTv.setText("ART Compile -> " + res.output));
        });
        trimCacheBtn.setOnClickListener(v -> {
            if (shizuku == null || !shizuku.hasShizukuPermission()) {
                outTv.setText(Strings.t(ar, "شغّل Shizuku أولاً.", "Connect Shizuku first."));
                return;
            }
            outTv.setText("Trimming orphaned app caches...");
            shizuku.runCommandAsync("pm trim-caches 999999999999 && df -h /data | tail -n 1",
                    res -> outTv.setText("TRIM CACHES DONE:\n" + res.output));
        });
        host.addView(card);
    }

    private static void buildDisplayHzTab(
            Activity activity, ShizukuHelper shizuku, LinearLayout host, boolean ar, Runnable onRefresh
    ) {
        LinearLayout card = UiKit.makeCard(activity, 13, 12);
        TextView hdr = new TextView(activity);
        hdr.setText(Strings.t(ar, "تردد الشاشة Refresh Hz وسرعة الرسوميات", "Display Refresh Rate (Hz) & Animation Scale"));
        hdr.setTextColor(UiKit.ACCENT_BLUE);
        hdr.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        hdr.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        card.addView(hdr);

        String curPeak = readSystemSafe(activity, "peak_refresh_rate", "default");
        String curMin = readSystemSafe(activity, "min_refresh_rate", "default");
        String anim = readGlobalSafe(activity, "window_animation_scale", "1.0");
        TextView curTv = new TextView(activity);
        curTv.setText("Peak Hz: " + curPeak + "  |  Min Hz: " + curMin + "  |  Anim: " + anim + "x");
        curTv.setTextColor(UiKit.ACCENT_GREEN);
        curTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        curTv.setTypeface(Typeface.MONOSPACE);
        curTv.setPadding(0, UiKit.dp(activity, 4), 0, UiKit.dp(activity, 8));
        card.addView(curTv);

        LinearLayout hzRow = new LinearLayout(activity);
        hzRow.setOrientation(LinearLayout.HORIZONTAL);
        String[][] hzModes = {
                {"60", "60 Hz (Eco)"},
                {"90", "90 Hz"},
                {"120", "120 Hz (Max)"}
        };
        for (int i = 0; i < hzModes.length; i++) {
            final String hz = hzModes[i][0];
            TextView b = UiKit.makePill(activity, hzModes[i][1], UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_MAIN, 10.5f, 9);
            b.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            if (i < hzModes.length - 1) lp.setMarginEnd(UiKit.dp(activity, 5));
            b.setOnClickListener(v -> runSz(activity, shizuku, ar,
                    "settings put system peak_refresh_rate " + hz + ".0; settings put system min_refresh_rate " + ("60".equals(hz) ? "60.0" : hz + ".0") + "; echo SET_HZ_" + hz,
                    onRefresh, () -> curTv.setText("Applied Peak/Min Hz -> " + hz + " Hz")));
            hzRow.addView(b, lp);
        }
        card.addView(hzRow);

        LinearLayout animRow = new LinearLayout(activity);
        animRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        aLp.topMargin = UiKit.dp(activity, 8);
        String[][] animScales = {{"0", "0x Instant"}, {"0.25", "0.25x"}, {"0.5", "0.5x Fast"}, {"1", "1.0x Stock"}};
        for (int i = 0; i < animScales.length; i++) {
            final String sc = animScales[i][0];
            TextView b = UiKit.makePill(activity, animScales[i][1], UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.ACCENT_BLUE, 10f, 9);
            b.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            if (i < animScales.length - 1) lp.setMarginEnd(UiKit.dp(activity, 4));
            b.setOnClickListener(v -> runSz(activity, shizuku, ar,
                    "settings put global window_animation_scale " + sc
                            + "; settings put global transition_animation_scale " + sc
                            + "; settings put global animator_duration_scale " + sc + "; echo ANIM_" + sc,
                    onRefresh, () -> curTv.setText("Animation Speed set to " + sc + "x")));
            animRow.addView(b, lp);
        }
        card.addView(animRow, aLp);

        TextView wmResetBtn = UiKit.makePill(activity, Strings.t(ar, "استعادة أبعاد الشاشة و DPI الافتراضية", "Reset wm size & density to Stock"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_SUB, 11f, 9);
        wmResetBtn.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams wLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        wLp.topMargin = UiKit.dp(activity, 10);
        wmResetBtn.setOnClickListener(v -> runSz(activity, shizuku, ar,
                "wm size reset && wm density reset && echo DISPLAY_RESET_OK",
                onRefresh, () -> Toast.makeText(activity, "Display reset OK", Toast.LENGTH_SHORT).show()));
        card.addView(wmResetBtn, wLp);
        host.addView(card);
    }

    private static void buildPhantomWakeTab(
            Activity activity, ShizukuHelper shizuku, LinearLayout host, boolean ar, Runnable onRefresh
    ) {
        LinearLayout card = UiKit.makeCard(activity, 13, 12);
        TextView hdr = new TextView(activity);
        hdr.setText(Strings.t(ar, "قاتل العمليات الشبحية و WakeLocks الخلفية", "Phantom Process Killer Fix & Active WakeLocks"));
        hdr.setTextColor(UiKit.ACCENT_PURPLE);
        hdr.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        hdr.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        card.addView(hdr);

        TextView sub = new TextView(activity);
        sub.setText(Strings.t(ar,
                "في Android 12–17 يقتل النظام عمليات الخلفية والطرفية تلقائياً إذا زادت عن 32 عملية. هنا يمكنك فتح الحد الأقصى (2147483647) ورصد أقفال البطارية WakeLocks.",
                "Android 12–17 kills child processes past 32 (Phantom Process Killer). Unlock limit cleanly & inspect power WakeLocks keeping CPU awake."));
        sub.setTextColor(UiKit.TEXT_SUB);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        sub.setPadding(0, UiKit.dp(activity, 4), 0, UiKit.dp(activity, 8));
        card.addView(sub);

        TextView outTv = new TextView(activity);
        outTv.setTextColor(UiKit.TEXT_MAIN);
        outTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.8f);
        outTv.setTypeface(Typeface.MONOSPACE);
        outTv.setPadding(0, UiKit.dp(activity, 6), 0, UiKit.dp(activity, 6));
        outTv.setText("Tap Inspect WakeLocks / Phantom Status...");

        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        TextView fixBtn = UiKit.makePill(activity, Strings.t(ar, "إلغاء قتل العمليات الشبحية", "Disable Phantom Killer"),
                UiKit.ACCENT_GREEN, Color.TRANSPARENT, Color.WHITE, 11f, 9);
        fixBtn.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams f1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.15f);
        f1.setMarginEnd(UiKit.dp(activity, 6));
        row.addView(fixBtn, f1);

        TextView wlBtn = UiKit.makePill(activity, Strings.t(ar, "فحص WakeLocks", "Inspect WakeLocks"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 11f, 9);
        wlBtn.setGravity(Gravity.CENTER);
        row.addView(wlBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(row);
        card.addView(outTv);

        fixBtn.setOnClickListener(v -> runSz(activity, shizuku, ar,
                "settings put global settings_enable_monitor_phantom_procs false; "
                        + "device_config set_sync_disabled_for_tests persistent 2>/dev/null || true; "
                        + "device_config put activity_manager max_phantom_processes 2147483647; "
                        + "echo PHANTOM_KILLER_UNLOCKED",
                onRefresh, () -> outTv.setText("Phantom Process Limit unlocked to 2147483647 (Monitor OFF)!")));

        wlBtn.setOnClickListener(v -> {
            if (shizuku == null || !shizuku.hasShizukuPermission()) {
                outTv.setText(Strings.t(ar, "شغّل Shizuku أولاً.", "Connect Shizuku first."));
                return;
            }
            outTv.setText("Inspecting dumpsys power WakeLocks & Phantom config...");
            String cmd = "echo \"monitor_phantom=$(settings get global settings_enable_monitor_phantom_procs)\"; "
                    + "echo \"max_phantom=$(device_config get activity_manager max_phantom_processes)\"; "
                    + "echo '--- ACTIVE WAKELOCKS ---'; "
                    + "dumpsys power | grep -A 14 'Wake Locks:'";
            shizuku.runCommandAsync(cmd, res -> outTv.setText(res.output));
        });
        host.addView(card);
    }

    private static void runSz(
            Activity activity, ShizukuHelper shizuku, boolean ar, String cmd, Runnable onRefresh, Runnable onUiOk
    ) {
        if (shizuku == null || !shizuku.hasShizukuPermission()) {
            Toast.makeText(activity, Strings.t(ar, "شغّل Shizuku المدمج أولاً", "Activate Built-in Shizuku first"), Toast.LENGTH_SHORT).show();
            return;
        }
        shizuku.runCommandAsync(cmd, res -> {
            if (onUiOk != null) onUiOk.run();
            if (onRefresh != null) onRefresh.run();
            Toast.makeText(activity, res.ok ? "Applied OK" : res.output, Toast.LENGTH_SHORT).show();
        });
    }

    private static String readNativeBatteryStats(Context ctx) {
        try {
            BatteryManager bm = (BatteryManager) ctx.getSystemService(Context.BATTERY_SERVICE);
            Intent bat = ctx.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            int lvl = bat != null ? bat.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) : -1;
            int volt = bat != null ? bat.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1) : -1;
            int temp = bat != null ? bat.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) : 0;
            int health = bat != null ? bat.getIntExtra(BatteryManager.EXTRA_HEALTH, -1) : -1;
            String tech = bat != null ? bat.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY) : "-";
            int cycles = (Build.VERSION.SDK_INT >= 34 && bat != null) ? bat.getIntExtra("android.os.extra.CYCLE_COUNT", -1) : -1;

            int chargeUah = bm != null ? bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER) : -1;
            int curUa = bm != null ? bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) : 0;
            String hTxt = health == BatteryManager.BATTERY_HEALTH_GOOD ? "GOOD"
                    : (health == BatteryManager.BATTERY_HEALTH_OVERHEAT ? "OVERHEAT" : ("CODE_" + health));

            return String.format(Locale.US,
                    "Level: %d%% | Health: %s | Tech: %s\n"
                            + "Voltage: %d mV | Temp: %.1f C\n"
                            + "Current Now: %d mA | Charge Counter: %d mAh\n"
                            + "Charge Cycles (API34+): %s",
                    lvl, hTxt, tech != null ? tech : "-",
                    volt, temp / 10.0f,
                    curUa / 1000, chargeUah / 1000,
                    cycles >= 0 ? String.valueOf(cycles) : "N/A on OEM HAL");
        } catch (Throwable t) {
            return "Battery telemetry error: " + t.getMessage();
        }
    }

    private static String readGlobalSafe(Context ctx, String k, String fb) {
        try {
            String v = Settings.Global.getString(ctx.getContentResolver(), k);
            return v != null ? v : fb;
        } catch (Throwable ignored) {
            return fb;
        }
    }

    private static String readSystemSafe(Context ctx, String k, String fb) {
        try {
            String v = Settings.System.getString(ctx.getContentResolver(), k);
            return v != null ? v : fb;
        } catch (Throwable ignored) {
            return fb;
        }
    }
}
