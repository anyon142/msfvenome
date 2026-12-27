package com.agy.devhub;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.Executors;

/**
 * Non-Root Shizuku Power Center compatible across Android 8 (API 26) through Android 17+ (API 37)
 * with runtime API-level & service checks across Samsung, Xiaomi, Pixel, OPPO/OnePlus:
 * 1) ART Speed Compilation + Game Mode / FPS Scaling (API 31+)
 * 2) NetPolicy Background Data Firewall (per-UID cellular/background block)
 * 3) Deep Doze Idle & App Standby Buckets (API 28+/30+)
 * 4) Resolution / DPI Presets, Per-App Locale (API 33+), and device_config (API 29+)
 */
public final class PowerTuningDialog {

    private static final class PkgItem {
        final String pkg;
        final String label;
        final int uid;
        final boolean isSystem;

        PkgItem(String pkg, String label, int uid, boolean isSystem) {
            this.pkg = pkg;
            this.label = label;
            this.uid = uid;
            this.isSystem = isSystem;
        }
    }

    private PowerTuningDialog() {
    }

    public static void show(Activity activity, ShizukuHelper shizuku, boolean ar, Runnable onRefresh) {
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);

        final int[] activeTab = {0}; // 0=Speed/Game, 1=NetFirewall, 2=Doze/Standby, 3=Display/Locale/Config
        LinearLayout tabRow = new LinearLayout(activity);
        tabRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tLp.bottomMargin = UiKit.dp(activity, 10);
        tabRow.setLayoutParams(tLp);
        body.addView(tabRow);

        TextView consoleOut = makeMonoBox(activity,
                "Android " + Build.VERSION.RELEASE + " (SDK " + Build.VERSION.SDK_INT + " • " + Build.MANUFACTURER + ") Ready");
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cLp.bottomMargin = UiKit.dp(activity, 10);
        consoleOut.setLayoutParams(cLp);
        body.addView(consoleOut);

        LinearLayout contentHost = new LinearLayout(activity);
        contentHost.setOrientation(LinearLayout.VERTICAL);
        body.addView(contentHost);

        Runnable[] renderTabs = new Runnable[1];
        Runnable[] renderBody = new Runnable[1];

        java.util.function.BiConsumer<String, String> exec = (title, cmd) -> {
            consoleOut.setText("> " + title + " ...");
            shizuku.runCommandAsync(cmd, res -> {
                if (res.ok) {
                    consoleOut.setTextColor(UiKit.ACCENT_GREEN);
                    consoleOut.setText("OK: " + title + (res.output.isEmpty() ? "" : "\n" + res.output));
                    Toast.makeText(activity, "OK: " + title, Toast.LENGTH_SHORT).show();
                    if (onRefresh != null) onRefresh.run();
                } else {
                    consoleOut.setTextColor(UiKit.ACCENT_DANGER);
                    consoleOut.setText("ERR: " + res.output);
                    if (res.needsSetup && shizuku.isBinderReady() && !shizuku.hasShizukuPermission()) {
                        shizuku.requestPermission();
                    }
                }
            });
        };

        renderTabs[0] = () -> {
            tabRow.removeAllViews();
            String[] labels = {
                    Strings.t(ar, "الأداء والألعاب", "ART / Game"),
                    Strings.t(ar, "جدار الشبكة", "Firewall"),
                    Strings.t(ar, "السبات والخمول", "Doze / Idle"),
                    Strings.t(ar, "الشاشة والنظام", "Display / Config")
            };
            for (int i = 0; i < labels.length; i++) {
                int idx = i;
                boolean sel = activeTab[0] == idx;
                TextView p = UiKit.makePill(activity, labels[i],
                        sel ? UiKit.ACCENT_BLUE : UiKit.BG_CARD_ALT,
                        sel ? Color.TRANSPARENT : UiKit.BORDER,
                        sel ? Color.WHITE : UiKit.TEXT_SUB,
                        10.5f, 8);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                if (i < labels.length - 1) lp.setMarginEnd(UiKit.dp(activity, 4));
                p.setLayoutParams(lp);
                p.setOnClickListener(v -> {
                    activeTab[0] = idx;
                    renderTabs[0].run();
                    renderBody[0].run();
                });
                tabRow.addView(p);
            }
        };

        renderBody[0] = () -> {
            contentHost.removeAllViews();
            switch (activeTab[0]) {
                case 0:
                    buildArtAndGameTab(activity, shizuku, ar, contentHost, exec);
                    break;
                case 1:
                    buildNetPolicyTab(activity, shizuku, ar, contentHost, exec);
                    break;
                case 2:
                    buildDozeAndBucketsTab(activity, shizuku, ar, contentHost, exec);
                    break;
                default:
                    buildDisplayLocaleConfigTab(activity, shizuku, ar, contentHost, exec);
                    break;
            }
        };

        renderTabs[0].run();
        renderBody[0].run();

        AlertDialog d = UiKit.showStyledModal(
                activity,
                Strings.t(ar, "مركز القوة بدون روت (متوافق مع الكل)", "Universal Non-Root Power Center"),
                Strings.t(ar, "ART Compiler، جدار NetPolicy، السبات، الدقة، وdevice_config",
                        "ART AOT, NetPolicy Firewall, Doze, Display & device_config"),
                body,
                Strings.t(ar, "إغلاق", "Close")
        );
        if (d.getWindow() != null) {
            d.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
        }
    }

    // ==================== Tab 0: ART AOT + Game Mode ====================

    private static void buildArtAndGameTab(
            Activity activity, ShizukuHelper shizuku, boolean ar, LinearLayout host,
            java.util.function.BiConsumer<String, String> exec
    ) {
        boolean hasGameService = Build.VERSION.SDK_INT >= 31;
        TextView info = makeNote(activity, Strings.t(ar,
                "• تسريع ART (speed) متاح على جميع الإصدارات (8–17).\n• وضع الألعاب والفريمات (cmd game): "
                        + (hasGameService ? "مدعوم على جهازك " : "يتطلب أندرويد 12+"),
                "• ART Speed Compile works on all Android 8–17 devices.\n• Game Mode & FPS (cmd game): "
                        + (hasGameService ? "Supported on this SDK " : "Requires Android 12+")));
        host.addView(info);

        TextView dexOptAllBtn = UiKit.makePill(activity,
                Strings.t(ar, "تحسين تشغيل كل تطبيقات الهاتف (bg-dexopt-job)", "Optimize System DexOpt Job"),
                UiKit.BG_CARD_ALT, UiKit.ACCENT_BLUE, UiKit.TEXT_MAIN, 11.5f, 9);
        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        dLp.bottomMargin = UiKit.dp(activity, 8);
        dexOptAllBtn.setLayoutParams(dLp);
        dexOptAllBtn.setOnClickListener(v -> exec.accept("DexOpt Job", "cmd package bg-dexopt-job"));
        host.addView(dexOptAllBtn);

        buildPkgSearchList(activity, ar, false, host, item -> showAppSpeedGameSheet(activity, ar, item, hasGameService, exec));
    }

    private static void showAppSpeedGameSheet(
            Activity activity, boolean ar, PkgItem item, boolean hasGameService,
            java.util.function.BiConsumer<String, String> exec
    ) {
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);
        String qPkg = ShizukuHelper.shellQuote(item.pkg);

        LinearLayout compileSpeed = UiKit.makeOptionRow(activity,
                Strings.t(ar, "تسريع فوري بالتجميع الكامل (ART speed)", "Force Full ART Speed Compile"),
                "cmd package compile -m speed -f " + item.pkg, false, UiKit.ACCENT_BLUE);
        compileSpeed.setOnClickListener(v -> exec.accept("ART Speed: " + item.label,
                "cmd package compile -m speed -f " + qPkg));
        body.addView(compileSpeed);

        LinearLayout compileProfile = UiKit.makeOptionRow(activity,
                Strings.t(ar, "تسريع متوازن (speed-profile)", "Balanced Profile Compile"),
                "cmd package compile -m speed-profile " + item.pkg, false, UiKit.TEXT_SUB);
        compileProfile.setOnClickListener(v -> exec.accept("ART Profile: " + item.label,
                "cmd package compile -m speed-profile " + qPkg));
        body.addView(compileProfile);

        if (hasGameService) {
            LinearLayout gPerf = UiKit.makeOptionRow(activity,
                    Strings.t(ar, "وضع الألعاب: أقصى أداء + 120 FPS", "Game Mode: Performance + 120 FPS"),
                    "cmd game mode performance " + item.pkg, false, UiKit.ACCENT_GREEN);
            gPerf.setOnClickListener(v -> exec.accept("Game Perf: " + item.label,
                    "cmd game set --fps 120 " + qPkg + " 2>/dev/null; cmd game mode performance " + qPkg));
            body.addView(gPerf);

            LinearLayout gBatt = UiKit.makeOptionRow(activity,
                    Strings.t(ar, "وضع الألعاب: توفير البطارية + 60 FPS", "Game Mode: Battery + 60 FPS"),
                    "cmd game mode battery " + item.pkg, false, UiKit.ACCENT_BLUE);
            gBatt.setOnClickListener(v -> exec.accept("Game Battery: " + item.label,
                    "cmd game set --fps 60 " + qPkg + " 2>/dev/null; cmd game mode battery " + qPkg));
            body.addView(gBatt);

            LinearLayout gScale = UiKit.makeOptionRow(activity,
                    Strings.t(ar, "تقليل دقة اللعبة 75% لرفع السلاسة", "Downscale Game Resolution (0.75x)"),
                    "cmd game set --downscale 0.75 " + item.pkg, false, UiKit.TEXT_SUB);
            gScale.setOnClickListener(v -> exec.accept("Downscale 0.75x: " + item.label,
                    "cmd game set --downscale 0.75 " + qPkg));
            body.addView(gScale);

            LinearLayout gStd = UiKit.makeOptionRow(activity,
                    Strings.t(ar, "إرجاع وضع اللعبة للوضع الافتراضي", "Reset Game Mode to Standard"),
                    "cmd game mode standard " + item.pkg, false, UiKit.TEXT_SUB);
            gStd.setOnClickListener(v -> exec.accept("Game Standard: " + item.label,
                    "cmd game mode standard " + qPkg));
            body.addView(gStd);
        }

        UiKit.showStyledModal(activity, item.label, item.pkg, body, Strings.t(ar, "إغلاق", "Close"));
    }

    // ==================== Tab 1: NetPolicy Firewall ====================

    private static void buildNetPolicyTab(
            Activity activity, ShizukuHelper shizuku, boolean ar, LinearLayout host,
            java.util.function.BiConsumer<String, String> exec
    ) {
        LinearLayout dsRow = new LinearLayout(activity);
        dsRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        dLp.bottomMargin = UiKit.dp(activity, 8);
        dsRow.setLayoutParams(dLp);

        TextView dsOn = UiKit.makePill(activity, Strings.t(ar, "تفعيل Data Saver", "Data Saver ON"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 11.5f, 9);
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp1.setMarginEnd(UiKit.dp(activity, 6));
        dsOn.setLayoutParams(lp1);
        dsOn.setOnClickListener(v -> exec.accept("Data Saver ON", "cmd netpolicy set restrict-background true"));
        dsRow.addView(dsOn);

        TextView dsOff = UiKit.makePill(activity, Strings.t(ar, "إيقاف Data Saver", "Data Saver OFF"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_MAIN, 11.5f, 9);
        dsOff.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        dsOff.setOnClickListener(v -> exec.accept("Data Saver OFF", "cmd netpolicy set restrict-background false"));
        dsRow.addView(dsOff);
        host.addView(dsRow);

        TextView checkBtn = UiKit.makePill(activity,
                Strings.t(ar, "عرض التطبيقات المحظورة من نت الخلفية الآن", "List Blocked Background-Data UIDs"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_MAIN, 11.5f, 9);
        LinearLayout.LayoutParams chLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        chLp.bottomMargin = UiKit.dp(activity, 8);
        checkBtn.setLayoutParams(chLp);
        checkBtn.setOnClickListener(v -> exec.accept("Blocked NetPolicy UIDs", "cmd netpolicy list restrict-background-blacklist"));
        host.addView(checkBtn);

        buildPkgSearchList(activity, ar, false, host, item -> {
            LinearLayout b = new LinearLayout(activity);
            b.setOrientation(LinearLayout.VERTICAL);

            LinearLayout blockRow = UiKit.makeOptionRow(activity,
                    Strings.t(ar, "حظر إنترنت الخلفية لهذا التطبيق (Blacklist UID " + item.uid + ")",
                            "Block Background Data (UID " + item.uid + ")"),
                    "cmd netpolicy add restrict-background-blacklist " + item.uid, false, UiKit.ACCENT_DANGER);
            blockRow.setOnClickListener(v -> exec.accept("Blocked Net: " + item.label,
                    "cmd netpolicy add restrict-background-blacklist " + item.uid));
            b.addView(blockRow);

            LinearLayout allowRow = UiKit.makeOptionRow(activity,
                    Strings.t(ar, "السماح بإنترنت الخلفية (Remove Blacklist)", "Allow Background Data"),
                    "cmd netpolicy remove restrict-background-blacklist " + item.uid, false, UiKit.ACCENT_GREEN);
            allowRow.setOnClickListener(v -> exec.accept("Allowed Net: " + item.label,
                    "cmd netpolicy remove restrict-background-blacklist " + item.uid));
            b.addView(allowRow);

            UiKit.showStyledModal(activity, item.label, "UID " + item.uid + " • " + item.pkg, b, Strings.t(ar, "إغلاق", "Close"));
        });
    }

    // ==================== Tab 2: Doze & Standby Buckets ====================

    private static void buildDozeAndBucketsTab(
            Activity activity, ShizukuHelper shizuku, boolean ar, LinearLayout host,
            java.util.function.BiConsumer<String, String> exec
    ) {
        LinearLayout dozeRow = new LinearLayout(activity);
        dozeRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        dLp.bottomMargin = UiKit.dp(activity, 8);
        dozeRow.setLayoutParams(dLp);

        TextView forceDoze = UiKit.makePill(activity, Strings.t(ar, "سبات عميق الآن (Doze)", "Force Deep Doze"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 11.5f, 9);
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp1.setMarginEnd(UiKit.dp(activity, 6));
        forceDoze.setLayoutParams(lp1);
        forceDoze.setOnClickListener(v -> exec.accept("Force Doze", "dumpsys deviceidle force-idle"));
        dozeRow.addView(forceDoze);

        TextView unforceDoze = UiKit.makePill(activity, Strings.t(ar, "إلغاء السبات (Unforce)", "Restore Doze"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_MAIN, 11.5f, 9);
        unforceDoze.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        unforceDoze.setOnClickListener(v -> exec.accept("Unforce Doze", "dumpsys deviceidle unforce"));
        dozeRow.addView(unforceDoze);
        host.addView(dozeRow);

        buildPkgSearchList(activity, ar, false, host, item -> {
            LinearLayout b = new LinearLayout(activity);
            b.setOrientation(LinearLayout.VERTICAL);
            String qPkg = ShizukuHelper.shellQuote(item.pkg);

            if (Build.VERSION.SDK_INT >= 28) {
                String restrictedBucket = Build.VERSION.SDK_INT >= 30 ? "restricted" : "rare";
                LinearLayout rRow = UiKit.makeOptionRow(activity,
                        Strings.t(ar, "تقييد أقصى في الخلفية (" + restrictedBucket + ")", "Set Standby Bucket: " + restrictedBucket),
                        "am set-standby-bucket " + item.pkg + " " + restrictedBucket, false, UiKit.ACCENT_DANGER);
                rRow.setOnClickListener(v -> exec.accept("Bucket " + restrictedBucket,
                        "am set-standby-bucket " + qPkg + " " + restrictedBucket));
                b.addView(rRow);

                LinearLayout aRow = UiKit.makeOptionRow(activity,
                        Strings.t(ar, "أولوية نشطة (active)", "Set Standby Bucket: active"),
                        "am set-standby-bucket " + item.pkg + " active", false, UiKit.ACCENT_GREEN);
                aRow.setOnClickListener(v -> exec.accept("Bucket active",
                        "am set-standby-bucket " + qPkg + " active"));
                b.addView(aRow);
            }

            LinearLayout wAdd = UiKit.makeOptionRow(activity,
                    Strings.t(ar, "استثناء من السبات (Whitelist +)", "Add to Doze Whitelist (+)"),
                    "dumpsys deviceidle whitelist +" + item.pkg, false, UiKit.ACCENT_BLUE);
            wAdd.setOnClickListener(v -> exec.accept("Whitelist +", "dumpsys deviceidle whitelist +" + qPkg));
            b.addView(wAdd);

            LinearLayout wRem = UiKit.makeOptionRow(activity,
                    Strings.t(ar, "إزالة من استثناء السبات (Whitelist -)", "Remove from Doze Whitelist (-)"),
                    "dumpsys deviceidle whitelist -" + item.pkg, false, UiKit.TEXT_SUB);
            wRem.setOnClickListener(v -> exec.accept("Whitelist -", "dumpsys deviceidle whitelist -" + qPkg));
            b.addView(wRem);

            UiKit.showStyledModal(activity, item.label, item.pkg, b, Strings.t(ar, "إغلاق", "Close"));
        });
    }

    // ==================== Tab 3: Display Size/DPI, Per-App Locale & device_config ====================

    private static void buildDisplayLocaleConfigTab(
            Activity activity, ShizukuHelper shizuku, boolean ar, LinearLayout host,
            java.util.function.BiConsumer<String, String> exec
    ) {
        // 1. Resolution & DPI presets
        host.addView(makeNote(activity, Strings.t(ar,
                "تعديل الدقة والـ DPI (مع زر Reset للأمان الكامل على أي هاتف):",
                "Display Resolution & DPI Presets (with one-tap Reset):")));

        LinearLayout dispRow1 = new LinearLayout(activity);
        dispRow1.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams dlp1 = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        dlp1.bottomMargin = UiKit.dp(activity, 6);
        dispRow1.setLayoutParams(dlp1);

        TextView hdBtn = UiKit.makePill(activity, "720×1560 (Battery)",
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_MAIN, 11f, 9);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        hp.setMarginEnd(UiKit.dp(activity, 6));
        hdBtn.setLayoutParams(hp);
        hdBtn.setOnClickListener(v -> exec.accept("Display 720p", "wm size 720x1560 && wm density 300"));
        dispRow1.addView(hdBtn);

        TextView fhdBtn = UiKit.makePill(activity, "1080×2340 (Sharp)",
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_MAIN, 11f, 9);
        fhdBtn.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        fhdBtn.setOnClickListener(v -> exec.accept("Display 1080p", "wm size 1080x2340 && wm density 420"));
        dispRow1.addView(fhdBtn);
        host.addView(dispRow1);

        TextView resetDisp = UiKit.makePill(activity,
                Strings.t(ar, "استعادة الدقة والـ DPI الأصلي للهاتف (Reset)", "Reset Physical Size & DPI"),
                UiKit.BG_CARD_ALT, UiKit.ACCENT_BLUE, UiKit.TEXT_MAIN, 11.5f, 9);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rlp.bottomMargin = UiKit.dp(activity, 12);
        resetDisp.setLayoutParams(rlp);
        resetDisp.setOnClickListener(v -> exec.accept("Display Reset", "wm size reset && wm density reset"));
        host.addView(resetDisp);

        // 2. device_config (Android 10+)
        if (Build.VERSION.SDK_INT >= 29) {
            TextView phantomBtn = UiKit.makePill(activity,
                    Strings.t(ar, "منع النظام من قتل عمليات الخلفية (Phantom Processes OFF)", "Disable Phantom Process Killer (Android 12+)"),
                    UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_MAIN, 11.5f, 9);
            LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            pLp.bottomMargin = UiKit.dp(activity, 12);
            phantomBtn.setLayoutParams(pLp);
            phantomBtn.setOnClickListener(v -> exec.accept("Phantom Processes OFF",
                    "device_config set_sync_disabled_for_tests persistent 2>/dev/null; "
                            + "device_config put activity_manager max_phantom_processes 2147483647 && "
                            + "device_config get activity_manager max_phantom_processes"));
            host.addView(phantomBtn);
        }

        // 3. Per-App Language (Android 13+)
        if (Build.VERSION.SDK_INT >= 33) {
            host.addView(makeNote(activity, Strings.t(ar,
                    "تغيير لغة أي تطبيق (أندرويد 13+): اضغط أي تطبيق لتعيين العربية أو الإنجليزية له فقط:",
                    "Per-App Language (Android 13+): tap any app to set Arabic/English/System:")));
            buildPkgSearchList(activity, ar, false, host, item -> {
                LinearLayout b = new LinearLayout(activity);
                b.setOrientation(LinearLayout.VERTICAL);
                String qPkg = ShizukuHelper.shellQuote(item.pkg);

                LinearLayout arRow = UiKit.makeOptionRow(activity, "العربية (ar)", "cmd locale set-app-locales " + item.pkg + " --locales ar", false, UiKit.ACCENT_BLUE);
                arRow.setOnClickListener(v -> exec.accept("Locale ar: " + item.label, "cmd locale set-app-locales " + qPkg + " --locales ar"));
                b.addView(arRow);

                LinearLayout enRow = UiKit.makeOptionRow(activity, "English (en)", "cmd locale set-app-locales " + item.pkg + " --locales en", false, UiKit.ACCENT_BLUE);
                enRow.setOnClickListener(v -> exec.accept("Locale en: " + item.label, "cmd locale set-app-locales " + qPkg + " --locales en"));
                b.addView(enRow);

                LinearLayout sysRow = UiKit.makeOptionRow(activity, Strings.t(ar, "لغة النظام", "System Default"), "clear override", false, UiKit.TEXT_SUB);
                sysRow.setOnClickListener(v -> exec.accept("Locale default: " + item.label, "cmd locale set-app-locales " + qPkg));
                b.addView(sysRow);

                UiKit.showStyledModal(activity, item.label, item.pkg, b, Strings.t(ar, "إغلاق", "Close"));
            });
        }
    }

    private interface PkgCallback {
        void onPick(PkgItem item);
    }

    private static void buildPkgSearchList(
            Activity activity, boolean ar, boolean includeSystem, LinearLayout host, PkgCallback cb
    ) {
        EditText search = new EditText(activity);
        search.setHint(Strings.t(ar, "بحث باسم التطبيق أو الحزمة...", "Search app name or package..."));
        search.setSingleLine(true);
        search.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        search.setTextColor(UiKit.TEXT_MAIN);
        search.setHintTextColor(UiKit.TEXT_SUB);
        search.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(UiKit.BG_CARD);
        bg.setCornerRadius(UiKit.dp(activity, 10));
        bg.setStroke(UiKit.dp(activity, 1), UiKit.BORDER);
        search.setBackground(bg);
        int p = UiKit.dp(activity, 10);
        search.setPadding(p, p, p, p);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = UiKit.dp(activity, 8);
        search.setLayoutParams(lp);
        host.addView(search);

        LinearLayout listHost = new LinearLayout(activity);
        listHost.setOrientation(LinearLayout.VERTICAL);
        host.addView(listHost);

        List<PkgItem> all = new ArrayList<>();
        Handler h = new Handler(Looper.getMainLooper());

        Runnable render = () -> {
            listHost.removeAllViews();
            String q = search.getText() != null ? search.getText().toString().trim().toLowerCase(Locale.ROOT) : "";
            int n = 0;
            for (PkgItem item : all) {
                if (!includeSystem && item.isSystem) continue;
                if (!q.isEmpty() && !item.label.toLowerCase(Locale.ROOT).contains(q)
                        && !item.pkg.toLowerCase(Locale.ROOT).contains(q)) {
                    continue;
                }
                if (n >= 45) break;
                n++;
                LinearLayout row = UiKit.makeOptionRow(activity, item.label,
                        item.pkg + "  •  UID " + item.uid, false, UiKit.ACCENT_BLUE);
                row.setOnClickListener(v -> cb.onPick(item));
                listHost.addView(row);
            }
        };

        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { render.run(); }
            @Override public void afterTextChanged(Editable s) {}
        });

        Executors.newSingleThreadExecutor().execute(() -> {
            PackageManager pm = activity.getPackageManager();
            List<ApplicationInfo> apps = pm.getInstalledApplications(0);
            List<PkgItem> built = new ArrayList<>(apps.size());
            for (ApplicationInfo ai : apps) {
                boolean isSys = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0
                        && (ai.flags & ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0;
                CharSequence lbl = pm.getApplicationLabel(ai);
                built.add(new PkgItem(ai.packageName, lbl != null ? lbl.toString() : ai.packageName, ai.uid, isSys));
            }
            Collections.sort(built, (a, b) -> a.label.compareToIgnoreCase(b.label));
            h.post(() -> {
                all.clear();
                all.addAll(built);
                render.run();
            });
        });
    }

    private static TextView makeNote(Activity ctx, String txt) {
        TextView tv = new TextView(ctx);
        tv.setText(txt);
        tv.setTextColor(UiKit.TEXT_SUB);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        tv.setLineSpacing(UiKit.dp(ctx, 3), 1f);
        tv.setPadding(0, 0, 0, UiKit.dp(ctx, 8));
        return tv;
    }

    private static TextView makeMonoBox(Activity ctx, String txt) {
        TextView tv = new TextView(ctx);
        tv.setText(txt);
        tv.setTextColor(UiKit.TEXT_MAIN);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        tv.setTypeface(Typeface.MONOSPACE);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#07090D"));
        bg.setCornerRadius(UiKit.dp(ctx, 10));
        bg.setStroke(UiKit.dp(ctx, 1), UiKit.BORDER);
        tv.setBackground(bg);
        int p = UiKit.dp(ctx, 10);
        tv.setPadding(p, p, p, p);
        return tv;
    }
}
