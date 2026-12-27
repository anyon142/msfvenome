package com.agy.devhub;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.BatteryManager;
import android.provider.Settings;
import android.text.InputType;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

/**
 * In-app modals for direct phone configuration (Private DNS switcher list +
 * Shizuku elevated system control panel such as battery spoofing, animation scales,
 * display DPI, freezer, Wi-Fi scan, blurs, caches, and shell console).
 */
public final class SystemTweaksDialogs {

    private SystemTweaksDialogs() {
    }

    public static void showPrivateDnsDialog(
            Activity activity,
            ShizukuHelper shizuku,
            boolean ar,
            Runnable onAppliedRefresh
    ) {
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);

        TextView currentBanner = new TextView(activity);
        currentBanner.setTextColor(UiKit.TEXT_MAIN);
        currentBanner.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        currentBanner.setLineSpacing(UiKit.dp(activity, 4), 1f);
        LinearLayout bannerCard = UiKit.makeCard(activity, false);
        bannerCard.addView(currentBanner);

        LinearLayout setupRow = new LinearLayout(activity);
        setupRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams srLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        srLp.topMargin = UiKit.dp(activity, 8);
        setupRow.setLayoutParams(srLp);
        bannerCard.addView(setupRow);
        body.addView(bannerCard);

        LinearLayout presetsHost = new LinearLayout(activity);
        presetsHost.setOrientation(LinearLayout.VERTICAL);
        body.addView(presetsHost);

        // Custom DNS Hostname Box
        LinearLayout customCard = UiKit.makeCard(activity, false);
        TextView customTitle = makeSectionTitle(activity,
                Strings.t(ar, "خادم DNS مخصّص (Hostname)", "Custom Private DNS Hostname"),
                UiKit.ACCENT_PURPLE);
        customCard.addView(customTitle);

        EditText hostInput = makeInputBox(activity,
                Strings.t(ar, "مثال: dns.nextdns.io/xxxx أو doh...", "Example: dns.nextdns.io"),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        customCard.addView(hostInput);

        TextView applyCustomBtn = UiKit.makePill(activity,
                Strings.t(ar, "تفعيل DNS المخصّص مباشرة", "Apply Custom DNS Now"),
                UiKit.ACCENT_PURPLE, Color.TRANSPARENT, Color.WHITE, 13f, 12);
        LinearLayout.LayoutParams acLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        acLp.topMargin = UiKit.dp(activity, 8);
        applyCustomBtn.setLayoutParams(acLp);
        customCard.addView(applyCustomBtn);
        body.addView(customCard);

        TextView openSysDnsBtn = UiKit.makePill(activity,
                Strings.t(ar, "فتح صفحة الشبكة والإنترنت في النظام ↗", "Open System Network & DNS Settings ↗"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_MAIN, 12.5f, 12);
        openSysDnsBtn.setOnClickListener(v -> openWirelessSettings(activity, ar));
        body.addView(openSysDnsBtn);

        final Runnable[] refreshHolder = new Runnable[1];

        java.util.function.BiConsumer<String, String> applyDnsAction = (mode, host) -> {
            shizuku.applyPrivateDnsAsync(mode, host, res -> {
                if (res.ok) {
                    if ("hostname".equals(mode) && host != null && !host.isEmpty()) {
                        activity.getSharedPreferences(DnsQuickTileService.PREF_NAME, Context.MODE_PRIVATE)
                                .edit()
                                .putString(DnsQuickTileService.KEY_TILE_HOST, host)
                                .apply();
                    }
                    String shown = "hostname".equals(mode) ? host : mode;
                    Toast.makeText(activity,
                            Strings.t(ar, "تم تفعيل Private DNS: " + shown, "Private DNS applied: " + shown),
                            Toast.LENGTH_SHORT).show();
                    if (refreshHolder[0] != null) refreshHolder[0].run();
                    if (onAppliedRefresh != null) onAppliedRefresh.run();
                } else {
                    if (host != null && !host.isEmpty()) {
                        copyText(activity, host);
                    }
                    String msg = res.needsSetup
                            ? Strings.t(ar,
                                "لتغييره تلقائياً من داخل التطبيق بدون إعدادات النظام: شغّل Shizuku وامنح الصلاحية.\n"
                                        + (host != null && !host.isEmpty() ? "تم نسخ العنوان (" + host + ") — يمكنك لصقه في إعدادات DNS." : ""),
                                "To switch DNS silently inside the app, enable Shizuku or grant WRITE_SECURE_SETTINGS.\n"
                                        + (host != null && !host.isEmpty() ? "Copied hostname (" + host + ") to clipboard." : ""))
                            : res.output;
                    Toast.makeText(activity, msg, Toast.LENGTH_LONG).show();
                    if (res.needsSetup && !shizuku.hasShizukuPermission() && shizuku.isBinderReady()) {
                        shizuku.requestPermission();
                    }
                }
            });
        };

        applyCustomBtn.setOnClickListener(v -> {
            String host = hostInput.getText() != null ? hostInput.getText().toString().trim() : "";
            if (host.isEmpty() || host.contains(" ") || !host.contains(".")) {
                Toast.makeText(activity,
                        Strings.t(ar, "أدخل اسم خادم صحيح مثل dns.adguard.com", "Enter a valid hostname such as dns.adguard.com"),
                        Toast.LENGTH_SHORT).show();
                return;
            }
            applyDnsAction.accept("hostname", host);
        });

        refreshHolder[0] = () -> {
            String curMode = readGlobal(activity, "private_dns_mode", "opportunistic");
            String curHost = readGlobal(activity, "private_dns_specifier", "");
            boolean directReady = shizuku.hasWriteSecureSettings() || shizuku.hasShizukuPermission();

            String modeDisplay;
            if ("hostname".equals(curMode) && !curHost.isEmpty()) {
                modeDisplay = curHost + " (" + Strings.t(ar, "مخصّص", "Hostname") + ")";
            } else if ("off".equals(curMode)) {
                modeDisplay = Strings.t(ar, "معطّل (Off)", "Off");
            } else {
                modeDisplay = Strings.t(ar, "تلقائي (Automatic)", "Automatic (opportunistic)");
            }

            currentBanner.setText(
                    "● " + Strings.t(ar, "الـ DNS الحالي: ", "Active DNS: ") + modeDisplay + "\n"
                            + "• " + Strings.t(ar, "التطبيق المباشر من داخل MSFVENOME: ", "Direct in-app apply: ")
                            + (directReady
                            ? Strings.t(ar, "جاهز ", "Ready ")
                            : Strings.t(ar, "يحتاج إذن Shizuku", "Needs Shizuku / Secure Settings"))
            );

            setupRow.removeAllViews();
            if (!directReady) {
                setupRow.setVisibility(LinearLayout.VISIBLE);
                if (shizuku.isBinderReady()) {
                    TextView authBtn = UiKit.makePill(activity,
                            Strings.t(ar, "منح صلاحية Shizuku", "Authorize Shizuku"),
                            UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 12f, 12);
                    authBtn.setOnClickListener(v -> shizuku.requestPermission());
                    setupRow.addView(authBtn);
                } else if (shizuku.isShizukuInstalled()) {
                    TextView openSz = UiKit.makePill(activity,
                            Strings.t(ar, "فتح تطبيق Shizuku لتشغيله", "Start Shizuku App"),
                            UiKit.ACCENT_FIREFOX, Color.TRANSPARENT, Color.WHITE, 12f, 12);
                    openSz.setOnClickListener(v -> shizuku.openShizukuApp(activity));
                    setupRow.addView(openSz);
                }
            } else {
                setupRow.setVisibility(LinearLayout.GONE);
            }

            presetsHost.removeAllViews();
            for (ShizukuHelper.DnsPreset preset : ShizukuHelper.getDnsPresets()) {
                boolean active = preset.mode.equals(curMode)
                        && (!"hostname".equals(preset.mode) || preset.hostname.equalsIgnoreCase(curHost));
                String title = Strings.t(ar, preset.titleAr, preset.titleEn);
                String sub = Strings.t(ar, preset.descAr, preset.descEn)
                        + (!preset.hostname.isEmpty() ? "\n" + preset.hostname : "");
                LinearLayout row = UiKit.makeOptionRow(activity, title, sub, active, preset.badgeColor);
                row.setOnClickListener(v -> applyDnsAction.accept(preset.mode, preset.hostname));
                presetsHost.addView(row);
            }
        };

        refreshHolder[0].run();

        AlertDialog dialog = UiKit.showStyledModal(
                activity,
                Strings.t(ar, "قائمة Private DNS السريعة", "Quick Private DNS Switcher"),
                Strings.t(ar, "اختر DNS ليُطبّق فوراً ويُربط مع زر الإشعارات السريع",
                        "Tap any DNS preset to apply directly & sync with Notification Quick Tile"),
                body,
                Strings.t(ar, "إغلاق", "Close")
        );
        enableDialogImeInput(dialog);
    }

    public static void showShizukuPanelDialog(
            Activity activity,
            ShizukuHelper shizuku,
            boolean ar,
            Runnable onAppliedRefresh
    ) {
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);

        // 1. Shizuku Status + Action Header Card
        LinearLayout statusCard = UiKit.makeCard(activity, false);
        TextView statusTitle = makeSectionTitle(activity,
                Strings.t(ar, "حالة Shizuku والصلاحيات", "Shizuku Connection & Permissions"),
                UiKit.ACCENT_BLUE);
        statusCard.addView(statusTitle);

        TextView statusText = new TextView(activity);
        statusText.setTextColor(UiKit.TEXT_MAIN);
        statusText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        statusText.setLineSpacing(UiKit.dp(activity, 4), 1f);
        statusCard.addView(statusText);

        LinearLayout authActionsRow = new LinearLayout(activity);
        authActionsRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams aaLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        aaLp.topMargin = UiKit.dp(activity, 10);
        authActionsRow.setLayoutParams(aaLp);
        statusCard.addView(authActionsRow);
        body.addView(statusCard);

        // Output console preview (shared live feedback for any button clicked)
        TextView outputBox = new TextView(activity);
        outputBox.setTextColor(UiKit.ACCENT_GREEN);
        outputBox.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        outputBox.setTypeface(Typeface.MONOSPACE);
        outputBox.setPadding(UiKit.dp(activity, 12), UiKit.dp(activity, 10), UiKit.dp(activity, 12), UiKit.dp(activity, 10));
        GradientDrawable outBg = new GradientDrawable();
        outBg.setColor(Color.parseColor("#080D16"));
        outBg.setCornerRadius(UiKit.dp(activity, 12));
        outBg.setStroke(UiKit.dp(activity, 1), UiKit.BORDER);
        outputBox.setBackground(outBg);
        outputBox.setText(Strings.t(ar, "> جاهز لتنفيذ أوامر Shizuku...", "> Ready for Shizuku commands..."));
        LinearLayout.LayoutParams obLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        obLp.bottomMargin = UiKit.dp(activity, 10);
        outputBox.setLayoutParams(obLp);
        body.addView(outputBox);

        final Runnable[] refreshStateHolder = new Runnable[1];

        java.util.function.BiConsumer<String, String> execCmd = (label, cmd) -> {
            outputBox.setTextColor(UiKit.TEXT_SUB);
            outputBox.setText("" + label + " ...");
            shizuku.runCommandAsync(cmd, res -> {
                if (res.ok) {
                    outputBox.setTextColor(UiKit.ACCENT_GREEN);
                    String bodyTxt = res.output.isEmpty() ? Strings.t(ar, "تم بنجاح", "OK") : res.output;
                    outputBox.setText("" + label + "\n" + bodyTxt);
                    Toast.makeText(activity, "" + label, Toast.LENGTH_SHORT).show();
                    if (refreshStateHolder[0] != null) refreshStateHolder[0].run();
                    outputBox.postDelayed(() -> {
                        if (refreshStateHolder[0] != null) refreshStateHolder[0].run();
                    }, 300);
                    if (onAppliedRefresh != null) onAppliedRefresh.run();
                } else {
                    outputBox.setTextColor(UiKit.ACCENT_DANGER);
                    outputBox.setText("" + label + " (code " + res.exitCode + ")\n" + res.output);
                    if (res.needsSetup && shizuku.isBinderReady() && !shizuku.hasShizukuPermission()) {
                        shizuku.requestPermission();
                    }
                }
            });
        };

        // 2. Battery Spoofer & Controls Card
        LinearLayout battCard = UiKit.makeCard(activity, false);
        battCard.addView(makeSectionTitle(activity,
                Strings.t(ar, "التحكم بالبطارية وتغيير النسبة (Spoof)", "Battery Spoof & Charging Control"),
                UiKit.ACCENT_GREEN));

        TextView currentBattView = new TextView(activity);
        currentBattView.setTextColor(UiKit.TEXT_SUB);
        currentBattView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        LinearLayout.LayoutParams cbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cbLp.bottomMargin = UiKit.dp(activity, 8);
        currentBattView.setLayoutParams(cbLp);
        battCard.addView(currentBattView);

        LinearLayout battInputRow = new LinearLayout(activity);
        battInputRow.setOrientation(LinearLayout.HORIZONTAL);
        battInputRow.setGravity(Gravity.CENTER_VERTICAL);

        EditText battInput = makeInputBox(activity,
                Strings.t(ar, "نسبة البطارية (0 - 100)", "Battery % (0 - 100)"),
                InputType.TYPE_CLASS_NUMBER);
        LinearLayout.LayoutParams biLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        biLp.setMarginEnd(UiKit.dp(activity, 8));
        battInput.setLayoutParams(biLp);
        battInputRow.addView(battInput);

        TextView setBattBtn = UiKit.makePill(activity,
                Strings.t(ar, "تعيين %", "Set %"),
                UiKit.ACCENT_GREEN, Color.TRANSPARENT, Color.WHITE, 12.5f, 12);
        setBattBtn.setOnClickListener(v -> {
            String raw = battInput.getText() != null ? battInput.getText().toString().trim() : "";
            int pct;
            try {
                pct = Integer.parseInt(raw);
            } catch (Throwable ignored) {
                Toast.makeText(activity, Strings.t(ar, "أدخل رقم من 0 إلى 100", "Enter 0–100"), Toast.LENGTH_SHORT).show();
                return;
            }
            if (pct < 0 || pct > 100) {
                Toast.makeText(activity, Strings.t(ar, "النسبة يجب أن تكون بين 0 و 100", "Range is 0–100"), Toast.LENGTH_SHORT).show();
                return;
            }
            execCmd.accept(
                    Strings.t(ar, "تغيير رقم البطارية إلى " + pct + "%", "Battery level -> " + pct + "%"),
                    "(cmd battery set level " + pct + " 2>/dev/null || dumpsys battery set level " + pct + ") && echo BATTERY=" + pct + "%"
            );
        });
        battInputRow.addView(setBattBtn);
        battCard.addView(battInputRow);

        // Battery Level Quick Presets + Charging + Reset
        LinearLayout battPresetsRow = makeHorizontalStrip(activity);
        int[] presetLevels = {1, 15, 50, 88, 100};
        for (int lvl : presetLevels) {
            TextView pBtn = makeChip(activity, lvl + "%", UiKit.ACCENT_GREEN);
            pBtn.setOnClickListener(v -> {
                battInput.setText(String.valueOf(lvl));
                execCmd.accept(
                        Strings.t(ar, "البطارية " + lvl + "%", "Battery " + lvl + "%"),
                        "(cmd battery set level " + lvl + " 2>/dev/null || dumpsys battery set level " + lvl + ") && echo BATTERY=" + lvl + "%"
                );
            });
            battPresetsRow.addView(pBtn);
        }
        addChipScroll(battCard, battPresetsRow, 8);

        LinearLayout battStateRow = makeHorizontalStrip(activity);
        TextView chAc = makeChip(activity, Strings.t(ar, "شحن سريع AC", "AC Charge"), UiKit.ACCENT_BLUE);
        chAc.setOnClickListener(v -> execCmd.accept("Battery AC Charging",
                "(cmd battery set ac 1 2>/dev/null || dumpsys battery set ac 1) && (cmd battery set status 2 2>/dev/null || dumpsys battery set status 2) && echo AC=1"));
        battStateRow.addView(chAc);

        TextView chUsb = makeChip(activity, Strings.t(ar, "شحن USB", "USB Charge"), UiKit.ACCENT_BLUE);
        chUsb.setOnClickListener(v -> execCmd.accept("Battery USB Charging",
                "(cmd battery set usb 1 2>/dev/null || dumpsys battery set usb 1) && (cmd battery set status 2 2>/dev/null || dumpsys battery set status 2) && echo USB=1"));
        battStateRow.addView(chUsb);

        TextView chWl = makeChip(activity, Strings.t(ar, "شحن لاسلكي", "Wireless"), UiKit.ACCENT_PURPLE);
        chWl.setOnClickListener(v -> execCmd.accept("Battery Wireless Charging",
                "(cmd battery set wireless 1 2>/dev/null || dumpsys battery set wireless 1) && (cmd battery set status 2 2>/dev/null || dumpsys battery set status 2) && echo WIRELESS=1"));
        battStateRow.addView(chWl);

        TextView unplug = makeChip(activity, Strings.t(ar, "فصل الشاحن", "Unplug"), UiKit.ACCENT_FIREFOX);
        unplug.setOnClickListener(v -> execCmd.accept("Battery Unplug",
                "(cmd battery unplug 2>/dev/null || dumpsys battery unplug) && (cmd battery set status 3 2>/dev/null || dumpsys battery set status 3) && echo UNPLUGGED"));
        battStateRow.addView(unplug);

        TextView resetBatt = makeChip(activity, Strings.t(ar, "↺ استعادة الحقيقية", "↺ Reset Real"), UiKit.ACCENT_DANGER);
        resetBatt.setOnClickListener(v -> execCmd.accept(
                Strings.t(ar, "استعادة البطارية الحقيقية", "Reset Real Battery"),
                "(cmd battery reset 2>/dev/null || dumpsys battery reset) && echo RESET_OK"));
        battStateRow.addView(resetBatt);
        addChipScroll(battCard, battStateRow, 8);
        body.addView(battCard);

        // 3. Animations & Display DPI Card
        LinearLayout dispCard = UiKit.makeCard(activity, false);
        dispCard.addView(makeSectionTitle(activity,
                Strings.t(ar, "سرعة الرسوميات وحجم الشاشة (DPI)", "Animation Speed & Screen DPI"),
                UiKit.ACCENT_FIREFOX));

        TextView animLbl = makeSubLabel(activity,
                Strings.t(ar, "سرعة الحركات (Window / Transition / Animator):", "Animation scales (all 3):"));
        dispCard.addView(animLbl);

        LinearLayout animRow = makeHorizontalStrip(activity);
        String[] scales = {"0", "0.25", "0.5", "1.0"};
        for (String sc : scales) {
            String scLabel = "0".equals(sc) ? Strings.t(ar, "0x إيقاف", "0x Off") : sc + "x";
            TextView c = makeChip(activity, scLabel, UiKit.ACCENT_FIREFOX);
            c.setOnClickListener(v -> execCmd.accept(
                    Strings.t(ar, "الرسوميات " + sc + "x", "Animations " + sc + "x"),
                    "settings put global window_animation_scale " + sc
                            + " && settings put global transition_animation_scale " + sc
                            + " && settings put global animator_duration_scale " + sc
                            + " && echo ANIM=" + sc
            ));
            animRow.addView(c);
        }
        addChipScroll(dispCard, animRow, 6);

        DisplayMetrics dm = activity.getResources().getDisplayMetrics();
        TextView dpiLbl = makeSubLabel(activity,
                Strings.t(ar, "كثافة الشاشة الحالية: " + dm.densityDpi + " dpi (" + dm.widthPixels + "×" + dm.heightPixels + ")",
                        "Current DPI: " + dm.densityDpi + " (" + dm.widthPixels + "×" + dm.heightPixels + ")"));
        dpiLbl.setPadding(0, UiKit.dp(activity, 10), 0, UiKit.dp(activity, 4));
        dispCard.addView(dpiLbl);

        LinearLayout dpiRow = new LinearLayout(activity);
        dpiRow.setOrientation(LinearLayout.HORIZONTAL);
        dpiRow.setGravity(Gravity.CENTER_VERTICAL);
        EditText dpiInput = makeInputBox(activity,
                Strings.t(ar, "DPI (160 - 720)", "DPI (160 - 720)"),
                InputType.TYPE_CLASS_NUMBER);
        dpiInput.setText(String.valueOf(dm.densityDpi));
        LinearLayout.LayoutParams diLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        diLp.setMarginEnd(UiKit.dp(activity, 8));
        dpiInput.setLayoutParams(diLp);
        dpiRow.addView(dpiInput);

        TextView setDpiBtn = UiKit.makePill(activity,
                Strings.t(ar, "تطبيق", "Apply"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 12f, 12);
        LinearLayout.LayoutParams sdLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sdLp.setMarginEnd(UiKit.dp(activity, 6));
        setDpiBtn.setLayoutParams(sdLp);
        setDpiBtn.setOnClickListener(v -> {
            int dpi;
            try {
                dpi = Integer.parseInt(dpiInput.getText().toString().trim());
            } catch (Throwable ignored) {
                Toast.makeText(activity, Strings.t(ar, "رقم غير صحيح", "Invalid number"), Toast.LENGTH_SHORT).show();
                return;
            }
            if (dpi < 160 || dpi > 720) {
                Toast.makeText(activity, Strings.t(ar, "الأمان: بين 160 و 720 فقط", "Safety limit: 160–720"), Toast.LENGTH_SHORT).show();
                return;
            }
            execCmd.accept("DPI -> " + dpi, "wm density " + dpi);
        });
        dpiRow.addView(setDpiBtn);

        TextView resetDpiBtn = UiKit.makePill(activity,
                Strings.t(ar, "افتراضي", "Reset"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.ACCENT_DANGER, 12f, 12);
        resetDpiBtn.setOnClickListener(v -> execCmd.accept("Reset DPI", "wm density reset"));
        dpiRow.addView(resetDpiBtn);
        dispCard.addView(dpiRow);
        body.addView(dispCard);

        // 4. Deep System & Power Tweaks Card
        LinearLayout sysCard = UiKit.makeCard(activity, false);
        sysCard.addView(makeSectionTitle(activity,
                Strings.t(ar, "تعديلات النظام العميقة (تطبيق فوري)", "Deep System & Power Tweaks"),
                UiKit.ACCENT_PURPLE));

        LinearLayout sysRow1 = makeHorizontalStrip(activity);
        addSettingChip(sysRow1, activity, execCmd,
                Strings.t(ar, "تجميد الخلفية: مفعّل", "Freezer: ON"),
                "settings put global cached_apps_freezer enabled && echo FREEZER=enabled", UiKit.ACCENT_GREEN);
        addSettingChip(sysRow1, activity, execCmd,
                Strings.t(ar, "تجميد: افتراضي", "Freezer: Default"),
                "settings put global cached_apps_freezer device_default && echo FREEZER=default", UiKit.TEXT_SUB);
        addSettingChip(sysRow1, activity, execCmd,
                Strings.t(ar, "توفير الطاقة ON", "Battery Saver ON"),
                "settings put global low_power 1 && echo LOW_POWER=1", UiKit.ACCENT_FIREFOX);
        addSettingChip(sysRow1, activity, execCmd,
                Strings.t(ar, "توفير الطاقة OFF", "Battery Saver OFF"),
                "settings put global low_power 0 && echo LOW_POWER=0", UiKit.TEXT_SUB);
        addChipScroll(sysCard, sysRow1, 6);

        LinearLayout sysRow2 = makeHorizontalStrip(activity);
        addSettingChip(sysRow2, activity, execCmd,
                Strings.t(ar, "إيقاف مسح Wi-Fi الخلفي", "Wi-Fi Scan OFF"),
                "settings put global wifi_scan_always_enabled 0 && echo WIFI_SCAN=0", UiKit.ACCENT_GREEN);
        addSettingChip(sysRow2, activity, execCmd,
                Strings.t(ar, "تفعيل مسح Wi-Fi", "Wi-Fi Scan ON"),
                "settings put global wifi_scan_always_enabled 1 && echo WIFI_SCAN=1", UiKit.TEXT_SUB);
        addSettingChip(sysRow2, activity, execCmd,
                Strings.t(ar, "تعطيل ضبابية النوافذ", "Disable Blurs"),
                "settings put global disable_window_blurs 1 && echo BLURS=disabled", UiKit.ACCENT_BLUE);
        addSettingChip(sysRow2, activity, execCmd,
                Strings.t(ar, "تفعيل الضبابية", "Enable Blurs"),
                "settings put global disable_window_blurs 0 && echo BLURS=enabled", UiKit.TEXT_SUB);
        addChipScroll(sysCard, sysRow2, 8);

        LinearLayout sysRow3 = makeHorizontalStrip(activity);
        addSettingChip(sysRow3, activity, execCmd,
                Strings.t(ar, "مهلة الشاشة: 5 د", "Screen 5m"),
                "settings put system screen_off_timeout 300000 && echo TIMEOUT=5m", UiKit.ACCENT_PURPLE);
        addSettingChip(sysRow3, activity, execCmd,
                Strings.t(ar, "مهلة الشاشة: 30 ث", "Screen 30s"),
                "settings put system screen_off_timeout 30000 && echo TIMEOUT=30s", UiKit.ACCENT_PURPLE);
        addSettingChip(sysRow3, activity, execCmd,
                Strings.t(ar, "تنظيف كاش التطبيقات", "Trim App Caches"),
                "pm trim-caches 100G && echo CACHE_TRIMMED", UiKit.ACCENT_GREEN);
        addSettingChip(sysRow3, activity, execCmd,
                Strings.t(ar, "إغلاق الخلفية", "Kill Cached Apps"),
                "am kill-all && echo KILLED_CACHED", UiKit.ACCENT_ORANGE);
        addChipScroll(sysCard, sysRow3, 8);

        LinearLayout sysRow4 = makeHorizontalStrip(activity);
        addSettingChip(sysRow4, activity, execCmd,
                Strings.t(ar, "الوضع الداكن ON", "Dark Mode ON"),
                "cmd uimode night yes && echo NIGHT=YES", UiKit.ACCENT_BLUE);
        addSettingChip(sysRow4, activity, execCmd,
                Strings.t(ar, "الوضع الفاتح", "Dark Mode OFF"),
                "cmd uimode night no && echo NIGHT=NO", UiKit.TEXT_SUB);
        addSettingChip(sysRow4, activity, execCmd,
                Strings.t(ar, "120Hz شاشة", "120Hz Peak"),
                "settings put system peak_refresh_rate 120.0 && echo HZ=120", UiKit.ACCENT_GREEN);
        addSettingChip(sysRow4, activity, execCmd,
                Strings.t(ar, "60Hz توفير", "60Hz Save"),
                "settings put system peak_refresh_rate 60.0 && echo HZ=60", UiKit.TEXT_SUB);
        addSettingChip(sysRow4, activity, execCmd,
                Strings.t(ar, "منع قتل Phantom", "Disable Phantom Kill"),
                "settings put global settings_enable_monitor_phantom_procs false && echo PHANTOM=OFF", UiKit.ACCENT_PURPLE);
        addSettingChip(sysRow4, activity, execCmd,
                Strings.t(ar, "منح WRITE_SECURE", "Grant SECURE_SETTINGS"),
                "pm grant com.agy.devhub android.permission.WRITE_SECURE_SETTINGS && echo SECURE_GRANTED", UiKit.ACCENT_GREEN);
        addChipScroll(sysCard, sysRow4, 8);
        body.addView(sysCard);

        // 5. Custom Shizuku Shell Console Card
        LinearLayout shellCard = UiKit.makeCard(activity, false);
        shellCard.addView(makeSectionTitle(activity,
                Strings.t(ar, "تنفيذ أمر Shizuku مخصّص", "Custom Shizuku Shell Command"),
                UiKit.ACCENT_BLUE));

        EditText cmdInput = makeInputBox(activity,
                Strings.t(ar, "مثال: dumpsys battery أو settings list global", "Example: dumpsys battery"),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        shellCard.addView(cmdInput);

        TextView runShellBtn = UiKit.makePill(activity,
                Strings.t(ar, "تنفيذ عبر Shizuku", "Run via Shizuku"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 13f, 12);
        LinearLayout.LayoutParams rsLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rsLp.topMargin = UiKit.dp(activity, 8);
        runShellBtn.setLayoutParams(rsLp);
        runShellBtn.setOnClickListener(v -> {
            String cmd = cmdInput.getText() != null ? cmdInput.getText().toString().trim() : "";
            if (cmd.isEmpty()) {
                Toast.makeText(activity, Strings.t(ar, "اكتب أمر أولاً", "Enter a command first"), Toast.LENGTH_SHORT).show();
                return;
            }
            execCmd.accept("Shell: " + cmd, cmd);
        });
        shellCard.addView(runShellBtn);
        body.addView(shellCard);

        refreshStateHolder[0] = () -> {
            statusText.setText(
                    "• Shizuku: " + shizuku.getStatusSummary(ar) + "\n"
                            + "• WRITE_SECURE_SETTINGS: "
                            + (shizuku.hasWriteSecureSettings()
                            ? Strings.t(ar, "ممنوحة للتطبيق ", "Granted ")
                            : Strings.t(ar, "غير ممنوحة بعد", "Not granted yet"))
            );

            int[] batt = readBatteryState(activity);
            currentBattView.setText(String.format(Locale.US, "%s %d%%  (%s)",
                    Strings.t(ar, "القراءة الحالية للبطارية:", "Current reported battery:"),
                    batt[0],
                    describePlugged(batt[1], ar)));

            authActionsRow.removeAllViews();
            TextView builtInBtn = UiKit.makePill(activity,
                    Strings.t(ar, "مشغل Shizuku المدمج (Wireless ADB)", "Built-in Shizuku Activator"),
                    UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 11.5f, 12);
            LinearLayout.LayoutParams builtInLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            builtInLp.setMarginEnd(UiKit.dp(activity, 8));
            builtInBtn.setLayoutParams(builtInLp);
            builtInBtn.setOnClickListener(v -> BuiltInAdbDialog.show(activity, shizuku, ar, () -> {
                refreshStateHolder[0].run();
                if (onAppliedRefresh != null) onAppliedRefresh.run();
            }));
            authActionsRow.addView(builtInBtn);

            if (!shizuku.isBinderReady()) {
                if (shizuku.isShizukuInstalled()) {
                    TextView openSzBtn = UiKit.makePill(activity,
                            Strings.t(ar, "تطبيق Shizuku", "Shizuku App"),
                            UiKit.BG_CARD_ALT, UiKit.ACCENT_FIREFOX, UiKit.ACCENT_FIREFOX, 11.5f, 12);
                    openSzBtn.setOnClickListener(v -> shizuku.openShizukuApp(activity));
                    authActionsRow.addView(openSzBtn);
                }
            } else if (!shizuku.isExternalShizukuAuthorized()) {
                TextView reqBtn = UiKit.makePill(activity,
                        Strings.t(ar, "منح صلاحية Shizuku", "Authorize Shizuku"),
                        UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 11.5f, 12);
                reqBtn.setOnClickListener(v -> shizuku.requestPermission());
                authActionsRow.addView(reqBtn);
            } else if (!shizuku.hasWriteSecureSettings()) {
                TextView grantSec = UiKit.makePill(activity,
                        Strings.t(ar, "تفعيل تعديل النظام الدائم", "Grant Secure Settings"),
                        UiKit.ACCENT_GREEN, Color.TRANSPARENT, Color.WHITE, 11.5f, 12);
                grantSec.setOnClickListener(v -> execCmd.accept("Grant WRITE_SECURE_SETTINGS",
                        "pm grant " + ShizukuHelper.shellQuote(activity.getPackageName())
                                + " android.permission.WRITE_SECURE_SETTINGS && echo GRANTED_OK"));
                authActionsRow.addView(grantSec);
            }

            TextView refreshPill = UiKit.makePill(activity,
                    Strings.t(ar, "تحديث", "Refresh"),
                    UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_MAIN, 11.5f, 12);
            LinearLayout.LayoutParams rpLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            if (authActionsRow.getChildCount() > 0) rpLp.setMarginStart(UiKit.dp(activity, 8));
            refreshPill.setLayoutParams(rpLp);
            refreshPill.setOnClickListener(v -> refreshStateHolder[0].run());
            authActionsRow.addView(refreshPill);
        };

        refreshStateHolder[0].run();

        AlertDialog dialog = UiKit.showStyledModal(
                activity,
                Strings.t(ar, "لوحة تحكم Shizuku المباشرة", "Shizuku Live Control Panel"),
                Strings.t(ar, "البطارية، الرسوميات، DPI، وتعديلات النظام من داخل التطبيق",
                        "Battery spoof, animations, DPI & direct system tweaks"),
                body,
                Strings.t(ar, "إغلاق", "Close")
        );
        enableDialogImeInput(dialog);
    }

    private static void addSettingChip(
            LinearLayout strip,
            Activity activity,
            java.util.function.BiConsumer<String, String> execCmd,
            String label,
            String cmd,
            int accent
    ) {
        TextView chip = makeChip(activity, label, accent);
        chip.setOnClickListener(v -> execCmd.accept(label, cmd));
        strip.addView(chip);
    }

    private static TextView makeSectionTitle(Context ctx, String text, int color) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextColor(color);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = UiKit.dp(ctx, 8);
        tv.setLayoutParams(lp);
        return tv;
    }

    private static TextView makeSubLabel(Context ctx, String text) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextColor(UiKit.TEXT_SUB);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        return tv;
    }

    private static EditText makeInputBox(Context ctx, String hint, int inputType) {
        EditText et = new EditText(ctx);
        et.setHint(hint);
        et.setInputType(inputType);
        et.setSingleLine(true);
        et.setTextColor(UiKit.TEXT_MAIN);
        et.setHintTextColor(UiKit.TEXT_SUB);
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(UiKit.BG_CARD_ALT);
        bg.setCornerRadius(UiKit.dp(ctx, 12));
        bg.setStroke(UiKit.dp(ctx, 1), UiKit.BORDER);
        et.setBackground(bg);
        int p = UiKit.dp(ctx, 11);
        et.setPadding(p, p, p, p);
        return et;
    }

    private static LinearLayout makeHorizontalStrip(Context ctx) {
        LinearLayout strip = new LinearLayout(ctx);
        strip.setOrientation(LinearLayout.HORIZONTAL);
        return strip;
    }

    private static void addChipScroll(LinearLayout parent, LinearLayout strip, int topDp) {
        HorizontalScrollView sv = new HorizontalScrollView(parent.getContext());
        sv.setHorizontalScrollBarEnabled(false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = UiKit.dp(parent.getContext(), topDp);
        sv.setLayoutParams(lp);
        sv.addView(strip);
        parent.addView(sv);
    }

    private static TextView makeChip(Context ctx, String text, int textColor) {
        TextView tv = UiKit.makePill(ctx, text, UiKit.BG_CARD_ALT, UiKit.BORDER, textColor, 12f, 12);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMarginEnd(UiKit.dp(ctx, 7));
        tv.setLayoutParams(lp);
        return tv;
    }

    private static int[] readBatteryState(Context ctx) {
        try {
            Intent intent = ctx.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (intent != null) {
                int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
                int plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
                int pct = scale > 0 ? Math.round((level * 100f) / scale) : level;
                return new int[]{pct, plugged};
            }
        } catch (Throwable ignored) {
        }
        return new int[]{-1, 0};
    }

    private static String describePlugged(int plugged, boolean ar) {
        if (plugged == BatteryManager.BATTERY_PLUGGED_AC) return Strings.t(ar, "شحن AC", "AC Plugged");
        if (plugged == BatteryManager.BATTERY_PLUGGED_USB) return Strings.t(ar, "شحن USB", "USB Plugged");
        if (plugged == BatteryManager.BATTERY_PLUGGED_WIRELESS) return Strings.t(ar, "شحن لاسلكي", "Wireless");
        return Strings.t(ar, "على البطارية", "Discharging");
    }

    private static String readGlobal(Context ctx, String key, String fallback) {
        try {
            String val = Settings.Global.getString(ctx.getContentResolver(), key);
            return val != null ? val : fallback;
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    private static void copyText(Context ctx, String text) {
        try {
            ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("MSFVENOME", text));
            }
        } catch (Throwable ignored) {
        }
    }

    private static void openWirelessSettings(Activity activity, boolean ar) {
        try {
            Intent i = new Intent(Settings.ACTION_WIRELESS_SETTINGS);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            activity.startActivity(i);
        } catch (Throwable t) {
            try {
                Intent i = new Intent(Settings.ACTION_SETTINGS);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                activity.startActivity(i);
            } catch (Throwable ignored) {
                Toast.makeText(activity, Strings.t(ar, "تعذر فتح الإعدادات", "Could not open Settings"), Toast.LENGTH_SHORT).show();
            }
        }
    }

    public static void showProfilesDialog(
            Activity activity,
            ShizukuHelper shizuku,
            boolean ar,
            Runnable onPrivacyApplied,
            Runnable onAppliedRefresh
    ) {
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);

        final AlertDialog[] holder = new AlertDialog[1];

        java.util.function.BiConsumer<String, String> runProfile = (title, cmd) -> {
            shizuku.runCommandAsync(cmd, res -> {
                if (res.ok) {
                    Toast.makeText(activity, "" + title, Toast.LENGTH_SHORT).show();
                    if (onAppliedRefresh != null) onAppliedRefresh.run();
                    if (holder[0] != null) holder[0].dismiss();
                } else {
                    Toast.makeText(activity,
                            Strings.t(ar, "يتطلب تشغيل Shizuku وصلاحيته:\n", "Requires authorized Shizuku:\n") + res.output,
                            Toast.LENGTH_LONG).show();
                    if (res.needsSetup && shizuku.isBinderReady() && !shizuku.hasShizukuPermission()) {
                        shizuku.requestPermission();
                    }
                }
            });
        };

        LinearLayout gameRow = UiKit.makeOptionRow(activity,
                Strings.t(ar, "وضع الألعاب والأداء القوي", "Gaming & Max Performance"),
                Strings.t(ar, "حركات 0x + إيقاف الضبابية + إلغاء توفير الطاقة + تنظيف الكاش",
                        "0x animations + disable window blurs + Battery Saver OFF + trim caches"),
                false, UiKit.ACCENT_FIREFOX);
        gameRow.setOnClickListener(v -> runProfile.accept(
                Strings.t(ar, "تم تفعيل وضع الأداء", "Performance Profile Active"),
                "settings put global window_animation_scale 0; "
                        + "settings put global transition_animation_scale 0; "
                        + "settings put global animator_duration_scale 0; "
                        + "settings put global disable_window_blurs 1; "
                        + "settings put global low_power 0; "
                        + "pm trim-caches 100G >/dev/null 2>&1; echo PERF_OK"
        ));
        body.addView(gameRow);

        LinearLayout battRow = UiKit.makeOptionRow(activity,
                Strings.t(ar, "وضع البطارية القصوى", "Ultra Battery Saver"),
                Strings.t(ar, "توفير الطاقة ON + تجميد الخلفية + إيقاف مسح Wi-Fi + مهلة 30ث",
                        "Battery Saver ON + App Freezer ON + Wi-Fi Scan OFF + 30s timeout"),
                false, UiKit.ACCENT_GREEN);
        battRow.setOnClickListener(v -> runProfile.accept(
                Strings.t(ar, "تم تفعيل وضع البطارية", "Ultra Battery Active"),
                "settings put global low_power 1; "
                        + "settings put global cached_apps_freezer enabled; "
                        + "settings put global wifi_scan_always_enabled 0; "
                        + "settings put global disable_window_blurs 1; "
                        + "settings put system screen_off_timeout 30000; echo BATT_OK"
        ));
        body.addView(battRow);

        LinearLayout privRow = UiKit.makeOptionRow(activity,
                Strings.t(ar, "وضع الخصوصية ومنع الإعلانات", "Privacy & AdBlock Shield"),
                Strings.t(ar, "تفعيل AdGuard DNS + وضع التصفح الخاص وحظر المتتبعات في البوابة",
                        "Enable AdGuard DNS + Private Tabs & Strict Tracker Blocking"),
                false, UiKit.ACCENT_PURPLE);
        privRow.setOnClickListener(v -> shizuku.applyPrivateDnsAsync("hostname", "dns.adguard.com", res -> {
            if (res.ok) {
                if (onPrivacyApplied != null) onPrivacyApplied.run();
                if (onAppliedRefresh != null) onAppliedRefresh.run();
                Toast.makeText(activity, Strings.t(ar, "تم تفعيل وضع الخصوصية", "Privacy Shield Active"), Toast.LENGTH_SHORT).show();
                if (holder[0] != null) holder[0].dismiss();
            } else {
                Toast.makeText(activity, Strings.t(ar, "يتطلب Shizuku أو WRITE_SECURE_SETTINGS", "Requires Shizuku"), Toast.LENGTH_LONG).show();
            }
        }));
        body.addView(privRow);

        LinearLayout balRow = UiKit.makeOptionRow(activity,
                Strings.t(ar, "↺ استعادة الوضع المتوازن الافتراضي", "↺ Balanced System Default"),
                Strings.t(ar, "حركات 1x + تفعيل الضبابية + إطفاء توفير الطاقة + مهلة دقيقة",
                        "1.0x animations + blurs enabled + Battery Saver OFF + 1m timeout"),
                false, UiKit.ACCENT_BLUE);
        balRow.setOnClickListener(v -> runProfile.accept(
                Strings.t(ar, "تمت استعادة الوضع المتوازن", "Balanced Default Restored"),
                "settings put global window_animation_scale 1.0; "
                        + "settings put global transition_animation_scale 1.0; "
                        + "settings put global animator_duration_scale 1.0; "
                        + "settings put global disable_window_blurs 0; "
                        + "settings put global low_power 0; "
                        + "settings put system screen_off_timeout 60000; echo BAL_OK"
        ));
        body.addView(balRow);

        holder[0] = UiKit.showStyledModal(
                activity,
                Strings.t(ar, "بروفيلات الهاتف بضغطة واحدة", "One-Tap System Profiles"),
                Strings.t(ar, "تبديل كامل لحالة الأداء أو البطارية أو الخصوصية فوراً", "Switch full device tuning with a single tap"),
                body,
                Strings.t(ar, "إغلاق", "Close")
        );
    }

    private static void enableDialogImeInput(AlertDialog dialog) {
        if (dialog != null && dialog.getWindow() != null) {
            dialog.getWindow().clearFlags(
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM
            );
            dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
    }
}
