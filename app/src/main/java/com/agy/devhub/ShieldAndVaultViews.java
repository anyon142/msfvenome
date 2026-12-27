package com.agy.devhub;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import org.mozilla.geckoview.GeckoRuntime;
import org.mozilla.geckoview.StorageController;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Renders the dedicated Tab 0 (Shield Security Dashboard) and Tab 3 (Vault Stealth & Identity Settings).
 * Strictly zero-emoji: uses vector drawables and clean Stealth Carbon cards.
 */
public final class ShieldAndVaultViews {

    public interface Callbacks {
        boolean isArabic();
        ShizukuHelper getShizukuHelper();
        GeckoRuntime getGeckoRuntime();
        void onRefreshAll();
        void onSwitchSection(int section);
        void onOpenUrlInPortal(String url);
        void onExportPermJson();
        void onLaunchImagePicker();
        void onLaunchBackupExport();
        void onLaunchBackupImport();
        void onRestartApp();
        boolean isPrivateLinksMode();
        void setPrivateLinksMode(boolean val);
        boolean isEtpStrictMode();
        void setEtpStrictMode(boolean val);
        void onPortalPrivacyChanged();
        void onLaunchToolEntry(DeviceToolsRegistry.ToolEntry entry);
        void onPickWallpaper();
        void onPickExifImage();
        void onPickShredFile();
        String getActivePortalUrl();
        String getActivePortalTitle();
        void onThemeChanged();
        void onOpenAppSettings(int initialTab);
        void onPickForensicFile();
        void onOpenIsolatedSandboxTab(String url, String usernameOrEmail, String password);
    }

    private static String shieldSearchQuery = "";

    private ShieldAndVaultViews() {
    }

    // ==================== Tab 0: Shield Dashboard ====================

    public static void renderShieldDashboard(Activity activity, LinearLayout host, Callbacks cb) {
        if (host == null) return;
        host.removeAllViews();
        final boolean ar = cb.isArabic();
        final ShizukuHelper shizuku = cb.getShizukuHelper();

        // 0. Material 3 Tonal Pill Search Bar
        LinearLayout searchCard = new LinearLayout(activity);
        searchCard.setOrientation(LinearLayout.HORIZONTAL);
        searchCard.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable scBg = new GradientDrawable();
        scBg.setColor(UiKit.BG_CARD);
        scBg.setCornerRadius(UiKit.dp(activity, 999));
        scBg.setStroke(UiKit.dp(activity, 1), UiKit.BORDER);
        searchCard.setBackground(scBg);
        searchCard.setPadding(UiKit.dp(activity, 14), UiKit.dp(activity, 5), UiKit.dp(activity, 14), UiKit.dp(activity, 5));
        LinearLayout.LayoutParams scLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        scLp.bottomMargin = UiKit.dp(activity, 12);
        searchCard.setLayoutParams(scLp);

        ImageView sIcon = new ImageView(activity);
        sIcon.setImageResource(R.drawable.ic_vec_search);
        sIcon.setColorFilter(UiKit.TEXT_SUB);
        LinearLayout.LayoutParams siLp = new LinearLayout.LayoutParams(UiKit.dp(activity, 18), UiKit.dp(activity, 18));
        siLp.setMarginEnd(UiKit.dp(activity, 10));
        searchCard.addView(sIcon, siLp);

        EditText shieldSearchInput = new EditText(activity);
        shieldSearchInput.setHint(Strings.t(ar, "ابحث في الأدوات والدروع وإعدادات النظام...", "Search tools, shields & apps..."));
        shieldSearchInput.setTextColor(UiKit.TEXT_MAIN);
        shieldSearchInput.setHintTextColor(UiKit.TEXT_SUB);
        shieldSearchInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        shieldSearchInput.setSingleLine(true);
        shieldSearchInput.setBackground(null);
        shieldSearchInput.setPadding(0, UiKit.dp(activity, 7), 0, UiKit.dp(activity, 7));
        shieldSearchInput.setText(shieldSearchQuery);
        shieldSearchInput.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        searchCard.addView(shieldSearchInput);
        host.addView(searchCard);
        if (!UiKit.SHOW_SEARCH) searchCard.setVisibility(android.view.View.GONE);

        LinearLayout searchResultsBox = new LinearLayout(activity);
        searchResultsBox.setOrientation(LinearLayout.VERTICAL);
        host.addView(searchResultsBox);

        LinearLayout mainDashboardContent = new LinearLayout(activity);
        mainDashboardContent.setOrientation(LinearLayout.VERTICAL);
        host.addView(mainDashboardContent);

        // 1. Material 3 Expressive 2x2 Quick Tonal Controls (Concept 3 Hero)
        boolean cfOn = !PortalPrivacyShield.isRawBrowsingEnabled(activity) && PortalPrivacyShield.isCfBypassEnabled(activity);
        boolean localPcapOn = LocalDnsVpnService.isRunning;
        boolean ghost = PrivacySecuritySuite.isGhostMode(activity);
        boolean panicOn = PrivacySecuritySuite.isSensorPanicActive(activity);

        LinearLayout m3Row1 = new LinearLayout(activity);
        m3Row1.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams m3r1Lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        m3r1Lp.bottomMargin = UiKit.dp(activity, 8);
        m3Row1.setLayoutParams(m3r1Lp);

        LinearLayout cfTile = UiKit.makeExpressiveToggleCard(
                activity, R.drawable.ic_vec_network,
                Strings.t(ar, cfOn ? "CF Fix: مفعّل" : "CF Fix: متوقف", cfOn ? "CF Fix: ON" : "CF Fix: OFF"),
                Strings.t(ar, "توافق Cloudflare", "Turnstile Safe"),
                cfOn, Color.parseColor("#132A29"), UiKit.ACCENT_GREEN,
                () -> {
                    PortalPrivacyShield.setCfBypassEnabled(activity, !cfOn);
                    cb.onPortalPrivacyChanged();
                    cb.onRefreshAll();
                });
        LinearLayout.LayoutParams t1Lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        t1Lp.setMarginEnd(UiKit.dp(activity, 8));
        m3Row1.addView(cfTile, t1Lp);

        LinearLayout pcapTile = UiKit.makeExpressiveToggleCard(
                activity, R.drawable.ic_vec_vpn,
                Strings.t(ar, "راصد PCAP VPN", "Local PCAP VPN"),
                localPcapOn ? (LocalDnsVpnService.totalBlocked + " blocked") : Strings.t(ar, "جدار DNS محلي", "DNS Firewall"),
                localPcapOn, Color.parseColor("#16253A"), UiKit.ACCENT_BLUE,
                () -> {
                    if (localPcapOn) {
                        android.content.Intent stop = new android.content.Intent(activity, LocalDnsVpnService.class);
                        stop.setAction(LocalDnsVpnService.ACTION_STOP);
                        activity.startService(stop);
                        host.postDelayed(cb::onRefreshAll, 300);
                    } else {
                        TrafficMonitorDialog.show(activity, shizuku, ar, cb::onRefreshAll);
                    }
                });
        m3Row1.addView(pcapTile, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        mainDashboardContent.addView(m3Row1);

        LinearLayout m3Row2 = new LinearLayout(activity);
        m3Row2.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams m3r2Lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        m3r2Lp.bottomMargin = UiKit.dp(activity, 10);
        m3Row2.setLayoutParams(m3r2Lp);

        LinearLayout ghostTile = UiKit.makeExpressiveToggleCard(
                activity, R.drawable.ic_vec_shield,
                Strings.t(ar, ghost ? "وضع الشبح: مفعّل" : "الوضع اليومي", ghost ? "Ghost Mode" : "Daily Mode"),
                Strings.t(ar, ghost ? "يمسح عند الخروج" : "يحفظ الدخول", ghost ? "Auto-Wipe" : "Persistent"),
                ghost, Color.parseColor("#1F1E38"), UiKit.ACCENT_PURPLE,
                () -> {
                    boolean nextGhost = !ghost;
                    PrivacySecuritySuite.setGhostMode(activity, nextGhost);
                    cb.setPrivateLinksMode(nextGhost);
                    cb.onPortalPrivacyChanged();
                    cb.onRefreshAll();
                });
        LinearLayout.LayoutParams t3Lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        t3Lp.setMarginEnd(UiKit.dp(activity, 8));
        m3Row2.addView(ghostTile, t3Lp);

        LinearLayout panicTile = UiKit.makeExpressiveToggleCard(
                activity, R.drawable.ic_vec_alert,
                Strings.t(ar, "طوارئ الحساسات", "Sensor Panic"),
                Strings.t(ar, panicOn ? "الكاميرا/المايك محظور" : "حماية جاهزة", panicOn ? "Sensors Blocked" : "Tap to lock"),
                panicOn, Color.parseColor("#2E2314"), UiKit.ACCENT_ORANGE,
                () -> PrivacySecuritySuite.toggleSensorPanicAsync(activity, shizuku, ar, cb::onRefreshAll));
        m3Row2.addView(panicTile, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        mainDashboardContent.addView(m3Row2);

        // 2. Hero Security Posture Card (Tonal M3 Telemetry)
        LinearLayout scoreCard = UiKit.makeCard(activity, false);
        LinearLayout topRow = new LinearLayout(activity);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        FrameLayout heroBadge = UiKit.makeIconBadge(activity, R.drawable.ic_vec_shield,
                UiKit.BG_CARD_ALT, UiKit.BORDER_STRONG, UiKit.ACCENT_BLUE, 38);
        LinearLayout.LayoutParams hbLp = new LinearLayout.LayoutParams(UiKit.dp(activity, 38), UiKit.dp(activity, 38));
        hbLp.setMarginEnd(UiKit.dp(activity, 10));
        topRow.addView(heroBadge, hbLp);

        LinearLayout titleCol = new LinearLayout(activity);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        titleCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView heroLabel = new TextView(activity);
        heroLabel.setText(Strings.t(ar, "الحالة الأمنية والنظام", "SECURITY & TUNNEL POSTURE"));
        heroLabel.setTextColor(UiKit.TEXT_MAIN);
        heroLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        heroLabel.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        titleCol.addView(heroLabel);

        TextView heroSub = new TextView(activity);
        heroSub.setText(Strings.t(ar, "تقييم حي للأنفاق والحساسات والشبكة", "Live telemetry for VPN, DNS, Shizuku & Lock"));
        heroSub.setTextColor(UiKit.TEXT_SUB);
        heroSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        titleCol.addView(heroSub);
        topRow.addView(titleCol);

        int score = PrivacySecuritySuite.computeSecurityScore(activity);
        int scoreColor = score >= 75 ? UiKit.ACCENT_GREEN : (score >= 45 ? UiKit.ACCENT_BLUE : UiKit.ACCENT_DANGER);
        TextView scoreTv = new TextView(activity);
        scoreTv.setText(score + "%");
        scoreTv.setTextColor(scoreColor);
        scoreTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f);
        scoreTv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        scoreTv.setPadding(UiKit.dp(activity, 8), 0, 0, 0);
        topRow.addView(scoreTv);
        scoreCard.addView(topRow);

        ProgressBar pb = new ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal);
        pb.setMax(100);
        pb.setProgress(score);
        pb.setProgressTintList(ColorStateList.valueOf(scoreColor));
        pb.setProgressBackgroundTintList(ColorStateList.valueOf(UiKit.BORDER));
        LinearLayout.LayoutParams pbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, UiKit.dp(activity, 6));
        pbLp.topMargin = UiKit.dp(activity, 12);
        pbLp.bottomMargin = UiKit.dp(activity, 12);
        scoreCard.addView(pb, pbLp);

        // Live Status Grid (2x2 clean telemetry chips)
        boolean vpnOn = VpnControlDialog.isAnyVpnTunnelActive(activity);
        String dnsMode = readGlobalSafe(activity, "private_dns_mode", "auto");
        boolean guardOn = PermissionMonitorService.isRunning
                || LivePermissionMonitorEngine.get(activity).isNativeActiveWatcherAttached();
        boolean lockOn = SecurityBackupHelper.isLockEnabled(activity);

        LinearLayout chipRow1 = new LinearLayout(activity);
        chipRow1.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams cr1Lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cr1Lp.bottomMargin = UiKit.dp(activity, 8);
        chipRow1.setLayoutParams(cr1Lp);

        boolean shieldVpnOn = LocalDnsVpnService.isRunning;
        LinearLayout vpnChip = buildStatusChip(activity, R.drawable.ic_vec_vpn,
                Strings.t(ar, "VPN الدرع", "SHIELD VPN"),
                shieldVpnOn ? Strings.t(ar, "يعمل (اضغط للإطفاء)", "ON (TAP TO STOP)")
                        : (vpnOn ? Strings.t(ar, "VPN آخر نشط", "OTHER VPN ON") : Strings.t(ar, "متوقف (اضغط للتشغيل)", "OFF (1-TAP START)")),
                shieldVpnOn ? UiKit.ACCENT_GREEN : (vpnOn ? UiKit.ACCENT_BLUE : UiKit.TEXT_SUB),
                () -> toggleShieldVpnOneTap(activity, ar, cb));
        LinearLayout.LayoutParams c1Lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        c1Lp.setMarginEnd(UiKit.dp(activity, 8));
        chipRow1.addView(vpnChip, c1Lp);

        boolean dnsCustom = "hostname".equals(dnsMode);
        LinearLayout dnsChip = buildStatusChip(activity, R.drawable.ic_vec_dns,
                "DNS", dnsCustom ? "CUSTOM" : dnsMode.toUpperCase(Locale.ROOT),
                dnsCustom ? UiKit.ACCENT_GREEN : UiKit.TEXT_SUB,
                () -> SystemTweaksDialogs.showPrivateDnsDialog(activity, shizuku, ar, cb::onRefreshAll));
        chipRow1.addView(dnsChip, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        scoreCard.addView(chipRow1);

        LinearLayout chipRow2 = new LinearLayout(activity);
        chipRow2.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout guardChip = buildStatusChip(activity, R.drawable.ic_vec_shield,
                Strings.t(ar, "الحراسة", "GUARD"), guardOn ? Strings.t(ar, "يعمل", "LIVE") : Strings.t(ar, "جاهز", "IDLE"),
                guardOn ? UiKit.ACCENT_GREEN : UiKit.ACCENT_BLUE,
                () -> PermissionMonitorDialog.show(activity, shizuku, ar, cb::onExportPermJson));
        LinearLayout.LayoutParams c2Lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        c2Lp.setMarginEnd(UiKit.dp(activity, 8));
        chipRow2.addView(guardChip, c2Lp);

        LinearLayout lockChip = buildStatusChip(activity, R.drawable.ic_vec_lock,
                Strings.t(ar, "القفل", "LOCK"), lockOn ? Strings.t(ar, "مفعل", "LOCKED") : Strings.t(ar, "مفتوح", "OPEN"),
                lockOn ? UiKit.ACCENT_GREEN : UiKit.ACCENT_DANGER,
                () -> SecurityBackupHelper.showLockSetupDialog(activity, ar));
        chipRow2.addView(lockChip, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        scoreCard.addView(chipRow2);

        boolean adbBuiltIn = BuiltInAdbManager.get(activity).isConnectedSafe();
        boolean szActive = shizuku != null && shizuku.hasShizukuPermission();
        LinearLayout chipRow3 = new LinearLayout(activity);
        chipRow3.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams cr3Lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cr3Lp.topMargin = UiKit.dp(activity, 8);
        chipRow3.setLayoutParams(cr3Lp);

        LinearLayout szChip = buildStatusChip(activity, R.drawable.ic_vec_terminal,
                Strings.t(ar, "SHIZUKU المدمج", "SHIZUKU / ADB"),
                adbBuiltIn ? Strings.t(ar, "المدمج نشط", "BUILT-IN ON")
                        : (szActive ? Strings.t(ar, "متصل", "ACTIVE") : Strings.t(ar, "اضغط للتشغيل", "ACTIVATE")),
                (adbBuiltIn || szActive) ? UiKit.ACCENT_GREEN : UiKit.ACCENT_BLUE,
                () -> BuiltInAdbDialog.show(activity, shizuku, ar, cb::onRefreshAll));
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        sLp.setMarginEnd(UiKit.dp(activity, 8));
        chipRow3.addView(szChip, sLp);

        boolean raw = PortalPrivacyShield.isRawBrowsingEnabled(activity);
        LinearLayout webChip = buildStatusChip(activity, R.drawable.ic_vec_network,
                Strings.t(ar, "المتصفح", "PORTAL"),
                raw ? Strings.t(ar, "عادي (بدون دروع)", "RAW (OFF)")
                        : (ghost ? Strings.t(ar, "شبح + 55k", "GHOST + 55k") : Strings.t(ar, "يومي + 55k", "DAILY + 55k")),
                raw ? UiKit.ACCENT_DANGER : (ghost ? UiKit.ACCENT_PURPLE : UiKit.ACCENT_BLUE),
                () -> cb.onSwitchSection(2));
        chipRow3.addView(webChip, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        scoreCard.addView(chipRow3);

        int shdPlg = WorkshopManager.getInstalledForSection(activity, WorkshopManager.SECTION_SHIELD).size();
        int activeRulesTop = FilterListManager.get(activity).getActiveDomainCount();
        LinearLayout chipRow4 = new LinearLayout(activity);
        chipRow4.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams cr4Lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cr4Lp.topMargin = UiKit.dp(activity, 8);
        chipRow4.setLayoutParams(cr4Lp);

        LinearLayout blocklistsTopChip = buildStatusChip(activity, R.drawable.ic_vec_shield,
                Strings.t(ar, "حواجب الـ VPN", "VPN BLOCKLISTS"),
                (activeRulesTop / 1000) + "k " + Strings.t(ar, "قاعدة", "RULES"),
                UiKit.ACCENT_GREEN,
                () -> showShieldVpnBlocklistsModal(activity, ar, cb));
        LinearLayout.LayoutParams c4Lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        c4Lp.setMarginEnd(UiKit.dp(activity, 8));
        chipRow4.addView(blocklistsTopChip, c4Lp);

        LinearLayout shdShopChip = buildStatusChip(activity, R.drawable.ic_vec_shield,
                Strings.t(ar, "متجر الدرع", "SHIELD STORE"),
                shdPlg > 0 ? (shdPlg + " PLUGINS") : Strings.t(ar, "إضافات ومصادر", "PLUGINS & REPOS"),
                UiKit.ACCENT_PURPLE,
                () -> WorkshopDialog.show(activity, shizuku, cb.getGeckoRuntime(), ar,
                        WorkshopManager.SECTION_SHIELD, cb::onPortalPrivacyChanged));
        chipRow4.addView(shdShopChip, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        scoreCard.addView(chipRow4);

        mainDashboardContent.addView(scoreCard);

        // 1B. Dedicated Fingerprint Spoofs & Coherent Persona Card
        LinearLayout spoofCard = UiKit.makeCard(activity, false);
        spoofCard.addView(makeSectionTitle(activity,
                Strings.t(ar, "استوديو تزييف البصمات (SPOOF STUDIO)", "FINGERPRINT SPOOFS & PERSONAS")));
        String spPlat = FingerprintSpoofStudio.getEffectivePlatform(activity);
        String spFonts = FingerprintSpoofStudio.getEffectiveFontPack(activity);
        String spTz = PortalPrivacyShield.getTzId(activity);
        TextView spSub = new TextView(activity);
        spSub.setText(Strings.t(ar,
                "الهوية الحالية: " + (spPlat.isEmpty() ? "افتراضي" : spPlat)
                        + "  |  الخطوط: " + (spFonts.isEmpty() ? "النظام" : spFonts.toUpperCase(Locale.ROOT))
                        + "  |  الوقت: " + spTz,
                "Active: " + (spPlat.isEmpty() ? "Default" : spPlat)
                        + "  |  Fonts: " + (spFonts.isEmpty() ? "Native" : spFonts.toUpperCase(Locale.ROOT))
                        + "  |  TZ: " + spTz));
        spSub.setTextColor(UiKit.ACCENT_PURPLE);
        spSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        spSub.setTypeface(Typeface.MONOSPACE);
        spSub.setPadding(0, 0, 0, UiKit.dp(activity, 8));
        spoofCard.addView(spSub);

        LinearLayout spRow = new LinearLayout(activity);
        spRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView openSpoofBtn = UiKit.makePill(activity,
                Strings.t(ar, "البروفايلات المتطابقة (12)", "Spoof Studio (12 Profiles)"),
                UiKit.ACCENT_PURPLE, Color.TRANSPARENT, Color.WHITE, 11.5f, 10);
        openSpoofBtn.setGravity(Gravity.CENTER);
        openSpoofBtn.setOnClickListener(v -> FingerprintSpoofStudio.show(activity, cb.getGeckoRuntime(), ar,
                u -> { cb.onSwitchSection(2); cb.onOpenUrlInPortal(u); }, cb::onPortalPrivacyChanged));
        LinearLayout.LayoutParams sp1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.35f);
        sp1.setMarginEnd(UiKit.dp(activity, 6));
        spRow.addView(openSpoofBtn, sp1);

        TextView shufBtn = UiKit.makePill(activity,
                Strings.t(ar, "خلط متطابق", "Shuffle All"),
                UiKit.BG_CARD_ALT, UiKit.ACCENT_GREEN, UiKit.ACCENT_GREEN, 11.5f, 10);
        shufBtn.setGravity(Gravity.CENTER);
        shufBtn.setOnClickListener(v -> {
            FingerprintSpoofStudio.PersonaPreset p = FingerprintSpoofStudio.coherentShuffle(activity, cb.getGeckoRuntime());
            cb.onPortalPrivacyChanged();
            Toast.makeText(activity, Strings.t(ar,
                    "هوية مخلوطة: " + p.nameAr,
                    "Shuffled Persona: " + p.nameEn), Toast.LENGTH_SHORT).show();
            cb.onRefreshAll();
        });
        spRow.addView(shufBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        spoofCard.addView(spRow);
        mainDashboardContent.addView(spoofCard);

        // 2. Active Privacy Defenses Card (Compact — Sensor Panic moved to top 2x2 Expressive grid)
        LinearLayout defCard = UiKit.makeCard(activity, false);
        defCard.addView(makeSectionTitle(activity,
                Strings.t(ar, "خصوصية الجلسة والحافظة", "PRIVACY GUARDS")));

        boolean privacyScreen = PrivacySecuritySuite.isPrivacyScreenEnabled(activity);
        defCard.addView(UiKit.makeCleanSwitchRow(
                activity,
                R.drawable.ic_vec_lock,
                Strings.t(ar, "شاشة الخصوصية (FLAG_SECURE)", "Privacy Screen Shield"),
                Strings.t(ar, "منع لقطات الشاشة وإخفاء التطبيق في الخلفية", "Block screenshots & mask Recents thumbnail"),
                privacyScreen,
                () -> {
                    PrivacySecuritySuite.setPrivacyScreenEnabled(activity, !privacyScreen);
                    cb.onRefreshAll();
                }
        ));

        boolean clipGuard = PrivacySecuritySuite.isClipboardGuardEnabled(activity);
        defCard.addView(UiKit.makeCleanSwitchRow(
                activity,
                R.drawable.ic_vec_trash,
                Strings.t(ar, "تنظيف الحافظة التلقائي", "Clipboard Auto-Wipe Guard"),
                Strings.t(ar, "مسح الحافظة تلقائياً بعد 20 ثانية", "Auto-clear clipboard 20 seconds after resume"),
                clipGuard,
                () -> {
                    PrivacySecuritySuite.setClipboardGuardEnabled(activity, !clipGuard);
                    cb.onRefreshAll();
                }
        ));
        mainDashboardContent.addView(defCard);

        // 3. Cleanly Organized Security, Network & Shizuku Categories
        mainDashboardContent.addView(makeSectionTitle(activity,
                Strings.t(ar, "الفحص الأمني وكشف التجسس والملفات", "SECURITY AUDIT & APK FORENSICS")));
        List<LinearLayout> auditTiles = new ArrayList<>();
        auditTiles.add(UiKit.makeModuleTile(activity, R.drawable.ic_vec_shield,
                Strings.t(ar, "فحص متتبعات الـ APK", "APK Tracker Scanner"),
                Strings.t(ar, "تحليل DEX و Manifest و SDKs", "Offline Exodus SDK & leak scan"),
                "DEX SCAN", UiKit.ACCENT_FIREFOX));
        auditTiles.get(0).setOnClickListener(v -> ApkSecurityScannerDialog.show(activity, ar));

        auditTiles.add(UiKit.makeModuleTile(activity, R.drawable.ic_vec_alert,
                Strings.t(ar, "فاحص التهديدات (Intel)", "Threat Intel Lookup"),
                Strings.t(ar, "URLhaus و MalwareBazaar و CF", "Hash, IP & URL malware check"),
                "INTEL", UiKit.ACCENT_DANGER));
        auditTiles.get(1).setOnClickListener(v -> ThreatIntelHelper.showDialog(activity, "", ar));

        auditTiles.add(UiKit.makeModuleTile(activity, R.drawable.ic_vec_shield,
                Strings.t(ar, "مراقب الأذونات الحي", "Permission Monitor"),
                Strings.t(ar, "الخط الزمني وتصدير JSON", "Camera, Mic, Location timeline"),
                guardOn ? "GUARD ON" : "MONITOR", guardOn ? UiKit.ACCENT_GREEN : UiKit.ACCENT_BLUE));
        auditTiles.get(2).setOnClickListener(v -> PermissionMonitorDialog.show(activity, shizuku, ar, cb::onExportPermJson));

        auditTiles.add(UiKit.makeModuleTile(activity, R.drawable.ic_vec_search,
                Strings.t(ar, "مدقق التجسس والحافظة", "Spyware & Clip Auditor"),
                Strings.t(ar, "كشف تطبيقات Accessibility والحافظة", "Risk score, Accessibility & Clipboard"),
                "AUDIT", UiKit.ACCENT_BLUE));
        auditTiles.get(3).setOnClickListener(v -> PrivacySecuritySuite.showSecurityAuditorDialog(activity, shizuku, ar));

        auditTiles.add(UiKit.makeModuleTile(activity, R.drawable.ic_vec_trash,
                Strings.t(ar, "ماسح EXIF وتمزيق الملفات", "EXIF Wiper & Shredder"),
                Strings.t(ar, "حذف GPS الصور وفرم الملفات 3x", "Strip photo EXIF & 3-pass shred"),
                "FORENSIC", UiKit.ACCENT_ORANGE));
        auditTiles.get(4).setOnClickListener(v -> ExifAndShredderDialog.showDialog(activity, ar, cb::onPickExifImage, cb::onPickShredFile));

        auditTiles.add(UiKit.makeModuleTile(activity, R.drawable.ic_vec_network,
                Strings.t(ar, "فاحص الشبكة LAN /24", "Wi-Fi / LAN Scanner"),
                Strings.t(ar, "كشف الأجهزة والمنافذ بدون روت", "Discover LAN hosts & TCP ports"),
                "SCAN", UiKit.ACCENT_GREEN));
        auditTiles.get(5).setOnClickListener(v -> LanScannerDialog.showDialog(activity, ar));

        auditTiles.add(UiKit.makeModuleTile(activity, R.drawable.ic_vec_search,
                Strings.t(ar, "واجهة OSINT المستقلة", "OSINT Command Center"),
                Strings.t(ar, "استطلاع مباشر بدون بورتل + IOCs", "Direct DNS/TLS/crt.sh/IOC lab"),
                "TAB 3", UiKit.ACCENT_PURPLE));
        auditTiles.get(6).setOnClickListener(v -> cb.onSwitchSection(4));

        auditTiles.add(UiKit.makeModuleTile(activity, R.drawable.ic_vec_shield,
                Strings.t(ar, "مدقق التسربات وشهادات SSL", "Leak Audit & SSL Inspector"),
                Strings.t(ar, "TRR_ONLY، WebRTC و User CA MITM", "IP/DNS/CA leak & Cert Pin hash"),
                "TLS AUDIT", UiKit.ACCENT_GREEN));
        auditTiles.get(7).setOnClickListener(v -> NetworkLeakAuditorDialog.show(
                activity, cb.getGeckoRuntime(), cb.getActivePortalUrl(), ar, cb::onPortalPrivacyChanged));

        auditTiles.add(UiKit.makeModuleTile(activity, R.drawable.ic_vec_network,
                Strings.t(ar, "رادار Evil-Twin و BLE", "Wi-Fi & BLE Radar"),
                Strings.t(ar, "كشف الشبكات المزيفة و AirTag", "Evil-Twin AP & tracker tags"),
                "RADAR", UiKit.ACCENT_ORANGE));
        auditTiles.get(8).setOnClickListener(v -> WirelessRadarDialog.show(activity, shizuku, ar));

        auditTiles.add(UiKit.makeModuleTile(activity, R.drawable.ic_vec_alert,
                Strings.t(ar, "بلاي بوك الأتمتة الأمنية", "Security Playbooks"),
                Strings.t(ar, "قواعد تلقائية وقفّل بضغطة واحدة", "Auto triggers & lockdown rules"),
                "RULES", UiKit.ACCENT_DANGER));
        auditTiles.get(9).setOnClickListener(v -> SecurityPlaybooksManager.show(activity, shizuku, ar, cb::onRefreshAll));

        LinearLayout auditGrid = new LinearLayout(activity);
        auditGrid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams agLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        agLp.bottomMargin = UiKit.dp(activity, 10);
        auditGrid.setLayoutParams(agLp);
        addTwoColumnGrid(activity, auditGrid, auditTiles);
        mainDashboardContent.addView(auditGrid);

        mainDashboardContent.addView(makeSectionTitle(activity,
                Strings.t(ar, "الشبكة وجدار الحماية ودرع التصفح", "NETWORK, VPN FIREWALL & BROWSER")));
        List<LinearLayout> netTiles = new ArrayList<>();
        netTiles.add(UiKit.makeModuleTile(activity, R.drawable.ic_vec_vpn,
                Strings.t(ar, "جدار DNS و PCAP", "DNS Firewall & PCAP"),
                Strings.t(ar, "راصد التطبيقات وتصدير .pcap", "Live domains, sockets & Wireshark"),
                LocalDnsVpnService.isRunning ? "ON" : "PCAP",
                LocalDnsVpnService.isRunning ? UiKit.ACCENT_GREEN : UiKit.ACCENT_BLUE));
        netTiles.get(0).setOnClickListener(v -> TrafficMonitorDialog.show(activity, shizuku, ar, cb::onRefreshAll));

        int activeRules = FilterListManager.get(activity).getActiveDomainCount();
        netTiles.add(UiKit.makeModuleTile(activity, R.drawable.ic_vec_shield,
                Strings.t(ar, "حواجب الـ VPN والقوائم", "VPN Shield Blocklists"),
                Strings.t(ar, "تفعيل/إلغاء HaGeZi وAdGuard وURLhaus", "Toggle 30+ blocklists & sync VPN"),
                (activeRules / 1000) + "k RULES",
                UiKit.ACCENT_PURPLE));
        netTiles.get(1).setOnClickListener(v -> showShieldVpnBlocklistsModal(activity, ar, cb));

        netTiles.add(UiKit.makeModuleTile(activity, R.drawable.ic_vec_vpn,
                Strings.t(ar, "مدير الـ VPN وإصلاح WARP", "VPN Controller & Fix"),
                Strings.t(ar, "تشغيل الأنفاق وإصلاح زر موافق", "Tunnels, Kill Switch & OK Fix"),
                vpnOn ? "VPN ON" : "CONTROL", vpnOn ? UiKit.ACCENT_GREEN : UiKit.TEXT_SUB));
        netTiles.get(2).setOnClickListener(v -> VpnControlDialog.show(activity, shizuku, ar, cb::onRefreshAll));

        boolean spoofOn = PortalPrivacyShield.isWebRtcBlocked(activity);
        netTiles.add(UiKit.makeModuleTile(activity, R.drawable.ic_vec_dns,
                Strings.t(ar, "درع البصمة وقواعد 55k", "Fingerprint & 55k Shield"),
                Strings.t(ar, "WebRTC و CF Fix وقواعد الحجب", "RFP, CF Fix, DoH & filter lists"),
                spoofOn ? "SHIELD ON" : "NORMAL", spoofOn ? UiKit.ACCENT_GREEN : UiKit.ACCENT_BLUE));
        netTiles.get(3).setOnClickListener(v -> PortalPrivacyShield.showDialog(activity, cb.getGeckoRuntime(), ar,
                url -> {
                    cb.onSwitchSection(2);
                    cb.onOpenUrlInPortal(url);
                }, cb::onRefreshAll));

        netTiles.add(UiKit.makeModuleTile(activity, R.drawable.ic_vec_dns,
                Strings.t(ar, "Private DNS", "Private DNS"),
                Strings.t(ar, "تغيير DNS النظام مباشرة", "Instant system DoT resolver"),
                dnsCustom ? "CUSTOM" : dnsMode.toUpperCase(Locale.ROOT), dnsCustom ? UiKit.ACCENT_GREEN : UiKit.TEXT_SUB));
        netTiles.get(4).setOnClickListener(v -> SystemTweaksDialogs.showPrivateDnsDialog(activity, shizuku, ar, cb::onRefreshAll));

        netTiles.add(UiKit.makeModuleTile(activity, R.drawable.ic_vec_network,
                Strings.t(ar, "Logcat و NetStat و TLS", "Logcat & NetStat"),
                Strings.t(ar, "السجلات والمنافذ والاتصالات", "Live logs & sockets inspector"),
                "LIVE", UiKit.ACCENT_BLUE));
        netTiles.get(5).setOnClickListener(v -> LiveLogcatAndNetStatDialog.show(activity, shizuku, ar));

        netTiles.add(UiKit.makeModuleTile(activity, R.drawable.ic_vec_network,
                Strings.t(ar, "مراقب الشبكة والـ Ping", "Net Monitor & Probe"),
                Strings.t(ar, "Ping و TCP وفحص الـ IP العام", "Ping, ports & telemetry"),
                "PROBE", UiKit.TEXT_SUB));
        netTiles.get(6).setOnClickListener(v -> NetworkMonitorAndSettingsDialog.showNetworkMonitor(activity, shizuku, ar));

        int swCount = ShizuWallDialog.getBlockedPackages(activity).size();
        netTiles.add(UiKit.makeModuleTile(activity, R.drawable.ic_vec_shield,
                Strings.t(ar, "جدار ShizuWall (بدون VPN)", "ShizuWall No-VPN Firewall"),
                Strings.t(ar, "عزل نت التطبيقات عبر Shizuku", "Per-app OS net kill (VPN stays free)"),
                swCount > 0 ? ("BLK:" + swCount) : "SHIZUKU", swCount > 0 ? UiKit.ACCENT_DANGER : UiKit.ACCENT_GREEN));
        netTiles.get(7).setOnClickListener(v -> ShizuWallDialog.show(activity, shizuku, ar, cb::onRefreshAll));

        netTiles.add(UiKit.makeModuleTile(activity, R.drawable.ic_vec_lock,
                Strings.t(ar, "هوية العزل للتسجيل (Sandbox)", "Sandbox ID & Burner Signup"),
                Strings.t(ar, "بريد مؤقت + حاوية معزولة + AES", "Disposable alias & isolated tab"),
                "SANDBOX", UiKit.ACCENT_PURPLE));
        netTiles.get(8).setOnClickListener(v -> SandboxIdentityDialog.show(
                activity, cb.getActivePortalUrl(), ar, cb::onOpenIsolatedSandboxTab));

        LinearLayout netGrid = new LinearLayout(activity);
        netGrid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams ngLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        ngLp.bottomMargin = UiKit.dp(activity, 10);
        netGrid.setLayoutParams(ngLp);
        addTwoColumnGrid(activity, netGrid, netTiles);
        mainDashboardContent.addView(netGrid);

        mainDashboardContent.addView(makeSectionTitle(activity,
                Strings.t(ar, "التحكم العميق وأدوات Shizuku", "SHIZUKU PRO & SYSTEM CONTROL")));
        List<LinearLayout> sysTiles = new ArrayList<>();
        sysTiles.add(UiKit.makeModuleTile(activity, R.drawable.ic_vec_terminal,
                Strings.t(ar, "Shizuku Pro & Split APK", "Pro Shizuku Toolkit"),
                Strings.t(ar, "Debloat Canta وتثبيت وبقايا", "UAD Debloat, Split APK & Cache"),
                "PRO", UiKit.ACCENT_BLUE));
        sysTiles.get(0).setOnClickListener(v -> ProShizukuToolsDialog.show(activity, shizuku, ar, cb::onRefreshAll));

        sysTiles.add(UiKit.makeModuleTile(activity, R.drawable.ic_vec_terminal,
                Strings.t(ar, "لوحة Shizuku المدمجة", "Built-in Shizuku / ADB"),
                Strings.t(ar, "تشغيل Shizuku والبطارية و DPI", "Wireless ADB & control panel"),
                (adbBuiltIn || szActive) ? "READY" : "ACTIVATE", (adbBuiltIn || szActive) ? UiKit.ACCENT_GREEN : UiKit.ACCENT_BLUE));
        sysTiles.get(1).setOnClickListener(v -> SystemTweaksDialogs.showShizukuPanelDialog(activity, shizuku, ar, cb::onRefreshAll));

        sysTiles.add(UiKit.makeModuleTile(activity, R.drawable.ic_vec_apps,
                Strings.t(ar, "مدير التطبيقات", "App Manager"),
                Strings.t(ar, "إيقاف وتجميد وسحب APK", "Force-stop, freeze & extract"),
                "SHIZUKU", UiKit.TEXT_SUB));
        sysTiles.get(2).setOnClickListener(v -> AppManagerDialog.show(activity, shizuku, ar));

        sysTiles.add(UiKit.makeModuleTile(activity, R.drawable.ic_vec_terminal,
                Strings.t(ar, "مركز القوة والسبات", "Power & Firewall"),
                Strings.t(ar, "ART، جدار البيانات، والبطارية", "Firewall, Doze & optimization"),
                "NO-ROOT", UiKit.ACCENT_BLUE));
        sysTiles.get(3).setOnClickListener(v -> PowerTuningDialog.show(activity, shizuku, ar, cb::onRefreshAll));

        sysTiles.add(UiKit.makeModuleTile(activity, R.drawable.ic_vec_shield,
                Strings.t(ar, "الخصوصية و AppOps", "Privacy & AppOps"),
                Strings.t(ar, "تقييد الأذونات والأنشطة المخفية", "AppOps & activity launcher"),
                "AUDIT", UiKit.ACCENT_BLUE));
        sysTiles.get(4).setOnClickListener(v -> PrivacyAndAppOpsDialog.show(activity, shizuku, ar));

        sysTiles.add(UiKit.makeModuleTile(activity, R.drawable.ic_vec_shield,
                Strings.t(ar, "فحص SHA-256 و Debloat", "Integrity & Debloat"),
                Strings.t(ar, "فحص التوقيع ونقطة استرجاع", "Cert hashes & bloat snapshot"),
                "VERIFY", UiKit.TEXT_SUB));
        sysTiles.get(5).setOnClickListener(v -> ApkIntegrityAndDebloatDialog.show(activity, shizuku, ar));

        int cagedCnt = WorkSandboxDialog.getCagedPkgs(activity).size();
        sysTiles.add(UiKit.makeModuleTile(activity, R.drawable.ic_vec_lock,
                Strings.t(ar, "قفص العزل و Sandbox", "App Sandbox & Cage"),
                Strings.t(ar, "تجميد التطبيقات أو مساحة عمل", "Strict AppOps cage & Work user"),
                cagedCnt > 0 ? ("CAGE:" + cagedCnt) : "SANDBOX", UiKit.ACCENT_PURPLE));
        sysTiles.get(6).setOnClickListener(v -> WorkSandboxDialog.show(activity, shizuku, ar, cb::onRefreshAll));

        LinearLayout sysGrid = new LinearLayout(activity);
        sysGrid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams sgLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sgLp.bottomMargin = UiKit.dp(activity, 10);
        sysGrid.setLayoutParams(sgLp);
        addTwoColumnGrid(activity, sysGrid, sysTiles);
        mainDashboardContent.addView(sysGrid);

        // 4. Live Permission Timeline Preview Card
        LinearLayout tlCard = UiKit.makeCard(activity, false);
        LinearLayout tlHead = new LinearLayout(activity);
        tlHead.setOrientation(LinearLayout.HORIZONTAL);
        tlHead.setGravity(Gravity.CENTER_VERTICAL);

        TextView tlTitle = makeSectionTitle(activity,
                Strings.t(ar, "آخر نشاطات الحساسات (Timeline)", "RECENT SENSOR TIMELINE"));
        tlTitle.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        tlTitle.setPadding(0, 0, 0, 0);
        tlHead.addView(tlTitle);

        TextView tlOpenBtn = UiKit.makePill(activity,
                Strings.t(ar, "السجل الكامل", "Full Log"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.ACCENT_BLUE, 11f, 8);
        tlOpenBtn.setOnClickListener(v -> PermissionMonitorDialog.show(activity, shizuku, ar, cb::onExportPermJson));
        tlHead.addView(tlOpenBtn);
        tlCard.addView(tlHead);

        LivePermissionMonitorEngine engine = LivePermissionMonitorEngine.get(activity);
        Map<String, String> activeSensors = engine.getActiveSensorsCopy();
        if (!activeSensors.isEmpty()) {
            TextView liveAlert = new TextView(activity);
            liveAlert.setText(Strings.t(ar,
                    "نشط الآن: " + activeSensors.size() + " حساس قيد الاستخدام",
                    "LIVE NOW: " + activeSensors.size() + " sensor(s) currently active"));
            liveAlert.setTextColor(UiKit.ACCENT_GREEN);
            liveAlert.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            liveAlert.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            liveAlert.setPadding(0, UiKit.dp(activity, 8), 0, UiKit.dp(activity, 4));
            tlCard.addView(liveAlert);
        }

        List<LivePermissionMonitorEngine.PermissionEvent> events = engine.getTimelineCopy();
        int shown = Math.min(3, events.size());
        if (shown == 0) {
            TextView empty = new TextView(activity);
            empty.setText(Strings.t(ar,
                    "لا توجد أحداث مسجلة بعد. افتح مراقب الأذونات للمسح عبر Shizuku أو فعّل الحراسة الحية.",
                    "No sensor events logged yet. Open Permission Monitor to scan or start live guard."));
            empty.setTextColor(UiKit.TEXT_SUB);
            empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            empty.setPadding(0, UiKit.dp(activity, 8), 0, 0);
            tlCard.addView(empty);
        } else {
            for (int i = 0; i < shown; i++) {
                LivePermissionMonitorEngine.PermissionEvent ev = events.get(i);
                LinearLayout row = new LinearLayout(activity);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setBackground(UiKit.rippleRound(activity, UiKit.BG_CARD_ALT, UiKit.BORDER, 10));
                row.setPadding(UiKit.dp(activity, 10), UiKit.dp(activity, 8), UiKit.dp(activity, 10), UiKit.dp(activity, 8));
                LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                rLp.topMargin = UiKit.dp(activity, 7);
                row.setLayoutParams(rLp);

                int sevColor = LivePermissionMonitorEngine.SEV_ALERT.equals(ev.severity)
                        ? UiKit.ACCENT_DANGER
                        : (LivePermissionMonitorEngine.SEV_WARN.equals(ev.severity) ? UiKit.ACCENT_ORANGE : UiKit.ACCENT_BLUE);

                FrameLayout iv = UiKit.makeIconBadge(activity,
                        LivePermissionMonitorEngine.SEV_ALERT.equals(ev.severity) ? R.drawable.ic_vec_alert : R.drawable.ic_vec_shield,
                        UiKit.BG_CARD, sevColor, sevColor, 28);
                LinearLayout.LayoutParams ivLp = new LinearLayout.LayoutParams(UiKit.dp(activity, 28), UiKit.dp(activity, 28));
                ivLp.setMarginEnd(UiKit.dp(activity, 9));
                row.addView(iv, ivLp);

                LinearLayout col = new LinearLayout(activity);
                col.setOrientation(LinearLayout.VERTICAL);
                col.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

                TextView t = new TextView(activity);
                t.setText(ev.appLabel + " - " + ev.category + " (" + ev.action + ")");
                t.setTextColor(UiKit.TEXT_MAIN);
                t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
                t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                t.setSingleLine(true);
                col.addView(t);

                TextView s = new TextView(activity);
                s.setText(ev.timeDisplay + " | " + ev.uidState + (ev.reason != null && !ev.reason.isEmpty() ? " - " + ev.reason : ""));
                s.setTextColor(UiKit.TEXT_SUB);
                s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
                s.setSingleLine(true);
                col.addView(s);

                row.addView(col);
                row.setOnClickListener(v -> PermissionMonitorDialog.show(activity, shizuku, ar, cb::onExportPermJson));
                tlCard.addView(row);
            }
        }
        mainDashboardContent.addView(tlCard);

        Runnable applyShieldSearch = () -> {
            String q = shieldSearchQuery != null ? shieldSearchQuery.trim().toLowerCase(Locale.ROOT) : "";
            searchResultsBox.removeAllViews();
            if (q.isEmpty()) {
                searchResultsBox.setVisibility(android.view.View.GONE);
                mainDashboardContent.setVisibility(android.view.View.VISIBLE);
                return;
            }
            searchResultsBox.setVisibility(android.view.View.VISIBLE);
            mainDashboardContent.setVisibility(android.view.View.GONE);

            List<String[]> quickCatalog = new ArrayList<>();
            quickCatalog.add(new String[]{Strings.t(ar, "مراقب الأذونات الحي", "Permission Monitor"), "camera mic location timeline json", "perm"});
            quickCatalog.add(new String[]{Strings.t(ar, "مدقق التجسس والحافظة", "Spyware & Clip Auditor"), "spyware risk clipboard accessibility", "audit"});
            quickCatalog.add(new String[]{Strings.t(ar, "درع البصمة وقواعد 55k و CF Fix", "Fingerprint Shield 55k & CF Fix"), "fingerprint webrtc cloudflare cf doh filter", "fp"});
            quickCatalog.add(new String[]{Strings.t(ar, "استوديو تزييف البصمة (12 بروفايل وخلط ذكي)", "Fingerprint Spoof Studio (Profiles, Fonts, TZ & Shuffle)"), "spoof fonts timezone useragent webgl shuffle mixer persona mac windows linux", "spoof"});
            quickCatalog.add(new String[]{Strings.t(ar, "مدير الـ VPN", "VPN Manager"), "vpn tunnel wireguard killswitch", "vpn"});
            quickCatalog.add(new String[]{Strings.t(ar, "إصلاح زر موافق VPN (WARP / Overlay)", "Auto-Fix VPN OK (WARP / Overlay)"), "warp 1.1.1.1 ok vpn overlay alwayson lockdown", "vpnfix"});
            quickCatalog.add(new String[]{Strings.t(ar, "Private DNS", "Private DNS"), "dns adguard mullvad quad9 cloudflare dot", "dns"});
            quickCatalog.add(new String[]{Strings.t(ar, "Shizuku المدمج و ADB اللاسلكي", "Built-in Shizuku & Wireless ADB"), "shizuku adb wireless debug pair root", "adb"});
            quickCatalog.add(new String[]{Strings.t(ar, "لوحة Shizuku (بطارية / DPI)", "Shizuku Core (Battery / DPI)"), "battery spoof dpi animations shell", "sz"});
            quickCatalog.add(new String[]{Strings.t(ar, "مدير التطبيقات", "App Manager"), "apps freeze force stop apk", "apps"});
            quickCatalog.add(new String[]{Strings.t(ar, "مركز القوة والسبات", "Power Center"), "art doze firewall power", "power"});
            quickCatalog.add(new String[]{Strings.t(ar, "الخصوصية و AppOps", "Privacy & AppOps"), "appops hidden activities privacy", "appops"});
            quickCatalog.add(new String[]{Strings.t(ar, "Logcat و NetStat", "Logcat & NetStat"), "logcat sockets tls network", "logcat"});
            quickCatalog.add(new String[]{Strings.t(ar, "فحص التوقيع و Debloat", "SHA-256 & Debloat"), "sha256 debloat integrity", "debloat"});
            quickCatalog.add(new String[]{Strings.t(ar, "مراقب الشبكة", "Net Monitor"), "ping port network telemetry", "net"});
            quickCatalog.add(new String[]{Strings.t(ar, "مفاتيح النظام", "Settings Keys"), "global secure system settings", "keys"});
            quickCatalog.add(new String[]{Strings.t(ar, "القفل والنسخ الاحتياطي", "Lock & Backup"), "pin biometric backup json", "lock"});
            quickCatalog.add(new String[]{Strings.t(ar, "الماكرو والأتمتة", "Quick Macros"), "macros automation chains", "macros"});
            quickCatalog.add(new String[]{Strings.t(ar, "جدار DNS و PCAP واتصالات التطبيقات", "Local DNS Firewall, PCAP & App Sockets"), "pcap vpn firewall wireshark sockets traffic domain", "pcap"});
            quickCatalog.add(new String[]{Strings.t(ar, "ماسح متتبعات الـ APK (Exodus Offline)", "Offline APK Tracker & Manifest Scanner"), "exodus dex tracker apk sdk manifest security scan", "dexscan"});
            quickCatalog.add(new String[]{Strings.t(ar, "أدوات Shizuku Pro (Debloat / Split APK / Cache)", "Pro Shizuku Toolkit (Canta / Install / Orphan)"), "canta uad debloat split apks apkm xapk install options cache orphan", "prosz"});
            quickCatalog.add(new String[]{Strings.t(ar, "فاحص التهديدات (URLhaus / MalwareBazaar)", "Threat Intel Lookup (URL / Hash / IP)"), "urlhaus malwarebazaar threat intel virustotal hash", "intel"});
            quickCatalog.add(new String[]{Strings.t(ar, "خزنة كلمات المرور والمولد العشوائي", "AES-256 Passwords & Auto-Save Vault"), "password generator autofill logins notes vault aes256", "passvault"});
            quickCatalog.add(new String[]{Strings.t(ar, "خزنة الكوكيز المشفرة (Cookie Vault)", "Encrypted Cookie Locker"), "cookies stash teleport restore session wipe", "cookies"});
            quickCatalog.add(new String[]{Strings.t(ar, "أدوات المطور وبروكسي Tor / SOCKS5", "Mini DevTools, Site Rules & Proxy/Tor"), "devtools headers dom proxy tor socks5 site rules", "devtools"});
            quickCatalog.add(new String[]{Strings.t(ar, "ماسح EXIF الصور وممزق الملفات", "EXIF GPS Wiper & 3-Pass File Shredder"), "exif gps photo strip shred delete forensic", "exif"});
            quickCatalog.add(new String[]{Strings.t(ar, "فاحص الشبكة المحلية (LAN / Wi-Fi Scanner)", "Local Wi-Fi / LAN /24 Port Scanner"), "lan wifi scanner subnet ports ip", "lan"});
            quickCatalog.add(new String[]{Strings.t(ar, "استوديو المظهر (AMOLED / خلفية / ألوان)", "UI Theme Studio (AMOLED / Glass / Wallpaper)"), "theme amoled obsidian wallpaper accent color radius", "theme"});
            quickCatalog.add(new String[]{Strings.t(ar, "إعدادات التطبيق والجديد في التحديث (About)", "App Settings, What's New & About"), "settings about version changelog whatsnew update posture score", "about"});
            quickCatalog.add(new String[]{Strings.t(ar, "جدار ShizuWall بدون VPN (عزل شبكة التطبيقات)", "ShizuWall No-VPN Per-App Firewall"), "shizuwall firewall no vpn chain3 block internet package", "shizuwall"});
            quickCatalog.add(new String[]{Strings.t(ar, "مدقق التسربات وشهادات SSL و MITM", "TLS ECH / Leak Auditor & SSL Cert Inspector"), "leak audit webrtc dns doh strict trr ssl certificate pinning mitm ca", "sslaudit"});
            quickCatalog.add(new String[]{Strings.t(ar, "مختبر OSINT وتحليل الملفات الجنائي", "Native OSINT & Forensic File Lab"), "osint whois dns asn geo magic bytes entropy sha256 file analyzer", "osintlab"});
            quickCatalog.add(new String[]{Strings.t(ar, "مولد هويات العزل والبريد المؤقت", "Sandbox Identity & Burner Signup"), "sandbox identity burner alias email isolated signup container", "sandbox"});
            quickCatalog.add(new String[]{Strings.t(ar, "مختبر النظام: البطارية، FSTRIM، تردد Hz و Phantom Procs", "Deep System Lab: Battery HAL, UFS FSTRIM, ART, 120Hz & WakeLocks"), "battery thermal fstrim art compile refresh rate hz 120 90 phantom wakelocks system", "deeptools"});
            quickCatalog.add(new String[]{Strings.t(ar, "رادار Evil-Twin Wi-Fi ومتتبعات BLE", "Wi-Fi Evil-Twin & BLE Tracker Radar"), "wifi evil twin bssid bluetooth ble airtag smarttag tile tracker radar", "radar"});
            quickCatalog.add(new String[]{Strings.t(ar, "محرك الأتمتة الأمنية (Security Playbooks)", "Security Playbooks & Auto-Triggers"), "playbooks automation trigger open wifi lockdown camera mic auto revoke", "playbooks"});
            quickCatalog.add(new String[]{Strings.t(ar, "قفص العزل ومساحة العمل (App Sandbox)", "App Sandbox, Freeze Cage & Work User"), "sandbox cage freeze suspend work profile secondary user isolation", "worksandbox"});
            quickCatalog.add(new String[]{Strings.t(ar, "النسخ الاحتياطي المشفر Zero-Knowledge (.msfbak)", "Zero-Knowledge Encrypted Backup (.msfbak)"), "backup zero knowledge msfbak aes pbkdf2 restore vault", "zkbackup"});

            int shownHits = 0;
            for (String[] item : quickCatalog) {
                if ((item[0] + " " + item[1]).toLowerCase(Locale.ROOT).contains(q)) {
                    shownHits++;
                    LinearLayout rowCard = UiKit.makeCard(activity, true);
                    TextView tv = new TextView(activity);
                    tv.setText(item[0]);
                    tv.setTextColor(UiKit.TEXT_MAIN);
                    tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
                    tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                    rowCard.addView(tv);
                    String id = item[2];
                    rowCard.setOnClickListener(v -> {
                        if ("perm".equals(id)) PermissionMonitorDialog.show(activity, shizuku, ar, cb::onExportPermJson);
                        else if ("audit".equals(id)) PrivacySecuritySuite.showSecurityAuditorDialog(activity, shizuku, ar);
                        else if ("fp".equals(id)) PortalPrivacyShield.showDialog(activity, cb.getGeckoRuntime(), ar, u -> { cb.onSwitchSection(2); cb.onOpenUrlInPortal(u); }, cb::onRefreshAll);
                        else if ("spoof".equals(id)) FingerprintSpoofStudio.show(activity, cb.getGeckoRuntime(), ar, u -> { cb.onSwitchSection(2); cb.onOpenUrlInPortal(u); }, cb::onPortalPrivacyChanged);
                        else if ("vpn".equals(id)) VpnControlDialog.show(activity, shizuku, ar, cb::onRefreshAll);
                        else if ("vpnfix".equals(id)) VpnControlDialog.runAutoFixVpnOk(activity, shizuku, ar, "com.cloudflare.onedotonedotonedotone", cb::onRefreshAll);
                        else if ("dns".equals(id)) SystemTweaksDialogs.showPrivateDnsDialog(activity, shizuku, ar, cb::onRefreshAll);
                        else if ("adb".equals(id)) BuiltInAdbDialog.show(activity, shizuku, ar, cb::onRefreshAll);
                        else if ("sz".equals(id)) SystemTweaksDialogs.showShizukuPanelDialog(activity, shizuku, ar, cb::onRefreshAll);
                        else if ("apps".equals(id)) AppManagerDialog.show(activity, shizuku, ar);
                        else if ("power".equals(id)) PowerTuningDialog.show(activity, shizuku, ar, cb::onRefreshAll);
                        else if ("appops".equals(id)) PrivacyAndAppOpsDialog.show(activity, shizuku, ar);
                        else if ("logcat".equals(id)) LiveLogcatAndNetStatDialog.show(activity, shizuku, ar);
                        else if ("debloat".equals(id)) ApkIntegrityAndDebloatDialog.show(activity, shizuku, ar);
                        else if ("net".equals(id)) NetworkMonitorAndSettingsDialog.showNetworkMonitor(activity, shizuku, ar);
                        else if ("keys".equals(id)) NetworkMonitorAndSettingsDialog.showSettingsExplorer(activity, shizuku, ar, cb::onRefreshAll);
                        else if ("lock".equals(id)) SecurityBackupHelper.showLockSetupDialog(activity, ar);
                        else if ("macros".equals(id)) QuickMacrosDialog.show(activity, shizuku, ar, cb::onRefreshAll);
                        else if ("pcap".equals(id)) TrafficMonitorDialog.show(activity, shizuku, ar, cb::onRefreshAll);
                        else if ("dexscan".equals(id)) ApkSecurityScannerDialog.show(activity, ar);
                        else if ("prosz".equals(id)) ProShizukuToolsDialog.show(activity, shizuku, ar, cb::onRefreshAll);
                        else if ("intel".equals(id)) ThreatIntelHelper.showDialog(activity, "", ar);
                        else if ("passvault".equals(id)) EncryptedVaultDialog.showDialog(activity, cb.getActivePortalUrl(), ar);
                        else if ("cookies".equals(id)) CookieVaultHelper.showVaultDialog(activity, cb.getGeckoRuntime(), cb.getActivePortalUrl(), cb.getActivePortalTitle(), ar, u -> { cb.onSwitchSection(2); cb.onOpenUrlInPortal(u); });
                        else if ("devtools".equals(id)) MiniDevToolsDialog.showDialog(activity, cb.getActivePortalUrl(), ar, cb::onPortalPrivacyChanged);
                        else if ("exif".equals(id)) ExifAndShredderDialog.showDialog(activity, ar, cb::onPickExifImage, cb::onPickShredFile);
                        else if ("lan".equals(id)) LanScannerDialog.showDialog(activity, ar);
                        else if ("theme".equals(id)) ThemeStudioManager.showDialog(activity, ar, cb::onPickWallpaper, cb::onThemeChanged);
                        else if ("about".equals(id)) cb.onOpenAppSettings(0);
                        else if ("shizuwall".equals(id)) ShizuWallDialog.show(activity, shizuku, ar, cb::onRefreshAll);
                        else if ("sslaudit".equals(id)) NetworkLeakAuditorDialog.show(activity, cb.getGeckoRuntime(), cb.getActivePortalUrl(), ar, cb::onPortalPrivacyChanged);
                        else if ("osintlab".equals(id)) cb.onSwitchSection(4);
                        else if ("sandbox".equals(id)) SandboxIdentityDialog.show(activity, cb.getActivePortalUrl(), ar, cb::onOpenIsolatedSandboxTab);
                        else if ("deeptools".equals(id)) SystemDeepToolsDialog.show(activity, shizuku, ar, 0, cb::onRefreshAll);
                        else if ("radar".equals(id)) WirelessRadarDialog.show(activity, shizuku, ar);
                        else if ("playbooks".equals(id)) SecurityPlaybooksManager.show(activity, shizuku, ar, cb::onRefreshAll);
                        else if ("worksandbox".equals(id)) WorkSandboxDialog.show(activity, shizuku, ar, cb::onRefreshAll);
                        else if ("zkbackup".equals(id)) ZeroKnowledgeBackupManager.showDialog(activity, ar);
                    });
                    searchResultsBox.addView(rowCard);
                }
            }

            List<DeviceToolsRegistry.ToolEntry> sysTools = DeviceToolsRegistry.buildAllTools(activity, ar);
            for (DeviceToolsRegistry.ToolEntry entry : sysTools) {
                if ((entry.title + " " + entry.desc).toLowerCase(Locale.ROOT).contains(q)) {
                    shownHits++;
                    LinearLayout rowCard = UiKit.makeCard(activity, true);
                    TextView tv = new TextView(activity);
                    tv.setText(entry.title);
                    tv.setTextColor(UiKit.TEXT_MAIN);
                    tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                    tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                    rowCard.addView(tv);
                    TextView dv = new TextView(activity);
                    dv.setText(entry.desc);
                    dv.setTextColor(UiKit.TEXT_SUB);
                    dv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
                    rowCard.addView(dv);
                    rowCard.setOnClickListener(v -> cb.onLaunchToolEntry(entry));
                    searchResultsBox.addView(rowCard);
                }
            }

            if (shownHits == 0) {
                TextView emptyRes = new TextView(activity);
                emptyRes.setText(Strings.t(ar, "لا توجد نتائج مطابقة", "No matching items found"));
                emptyRes.setTextColor(UiKit.TEXT_SUB);
                emptyRes.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                emptyRes.setGravity(Gravity.CENTER);
                emptyRes.setPadding(0, UiKit.dp(activity, 18), 0, UiKit.dp(activity, 18));
                searchResultsBox.addView(emptyRes);
            }
        };

        applyShieldSearch.run();
        shieldSearchInput.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                shieldSearchQuery = s != null ? s.toString() : "";
                applyShieldSearch.run();
            }
            @Override public void afterTextChanged(android.text.Editable s) {}
        });
    }

    // ==================== Tab 3: Vault Stealth & Identity Dashboard ====================

    public static void renderVaultDashboard(Activity activity, LinearLayout host, Callbacks cb) {
        if (host == null) return;
        host.removeAllViews();
        final boolean ar = cb.isArabic();

        // 0. Dedicated App Settings, Changelog & About Center Card
        LinearLayout aboutCard = UiKit.makeCard(activity, false);
        aboutCard.addView(makeSectionTitle(activity,
                Strings.t(ar, "إعدادات التطبيق والتحديثات (ABOUT & CHANGELOG)", "APP SETTINGS, WHAT'S NEW & ABOUT")));
        TextView aboutSub = new TextView(activity);
        aboutSub.setText(Strings.t(ar,
                "الإصدار الحالي: v" + AppSettingsAboutDialog.getVersionName(activity)
                        + " (Build " + AppSettingsAboutDialog.getVersionCode(activity) + ") — سجل التحديثات، التفضيلات ومؤشر الأمان",
                "Current Version: v" + AppSettingsAboutDialog.getVersionName(activity)
                        + " (Build " + AppSettingsAboutDialog.getVersionCode(activity) + ") — Changelog, App Settings & Diagnostics"));
        aboutSub.setTextColor(UiKit.ACCENT_BLUE);
        aboutSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        aboutSub.setPadding(0, 0, 0, UiKit.dp(activity, 8));
        aboutCard.addView(aboutSub);

        LinearLayout aboutBtns = new LinearLayout(activity);
        aboutBtns.setOrientation(LinearLayout.HORIZONTAL);
        TextView stBtn = UiKit.makePill(activity, Strings.t(ar, "إعدادات التطبيق", "App Settings"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 11.5f, 10);
        stBtn.setGravity(Gravity.CENTER);
        stBtn.setOnClickListener(v -> cb.onOpenAppSettings(0));
        LinearLayout.LayoutParams s1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        s1.setMarginEnd(UiKit.dp(activity, 5));
        aboutBtns.addView(stBtn, s1);

        TextView wnBtn = UiKit.makePill(activity, Strings.t(ar, "الجديد بالتحديث", "What's New"),
                UiKit.BG_CARD_ALT, UiKit.ACCENT_GREEN, UiKit.ACCENT_GREEN, 11.5f, 10);
        wnBtn.setGravity(Gravity.CENTER);
        wnBtn.setOnClickListener(v -> cb.onOpenAppSettings(1));
        LinearLayout.LayoutParams s2 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        s2.setMarginEnd(UiKit.dp(activity, 5));
        aboutBtns.addView(wnBtn, s2);

        TextView abBtn = UiKit.makePill(activity, Strings.t(ar, "حول التطبيق", "About"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_MAIN, 11.5f, 10);
        abBtn.setGravity(Gravity.CENTER);
        abBtn.setOnClickListener(v -> cb.onOpenAppSettings(2));
        aboutBtns.addView(abBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.9f));
        aboutCard.addView(aboutBtns);

        // Quick Language + All Plugins + Appearance row inside merged Settings
        LinearLayout extraRow = new LinearLayout(activity);
        extraRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams extraRowLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        extraRowLp.topMargin = UiKit.dp(activity, 8);
        extraRow.setLayoutParams(extraRowLp);

        TextView langBtn = UiKit.makePill(activity, ar ? "اللغة: العربية / EN" : "Lang: EN / العربية",
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_MAIN, 11f, 10);
        langBtn.setGravity(Gravity.CENTER);
        langBtn.setOnClickListener(v -> {
            if (activity instanceof MainActivity) {
                ((MainActivity) activity).toggleLanguageFromSettings();
            }
        });
        LinearLayout.LayoutParams l1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        l1.setMarginEnd(UiKit.dp(activity, 5));
        extraRow.addView(langBtn, l1);

        TextView allPlgBtn = UiKit.makePill(activity, Strings.t(ar, "كل الإضافات (Plugins)", "All Plugins"),
                UiKit.ACCENT_PURPLE, Color.TRANSPARENT, Color.WHITE, 11f, 10);
        allPlgBtn.setGravity(Gravity.CENTER);
        allPlgBtn.setOnClickListener(v -> WorkshopDialog.show(activity, cb.getShizukuHelper(),
                cb.getGeckoRuntime(), ar, WorkshopManager.SECTION_SYSTEM, false, cb::onRefreshAll));
        extraRow.addView(allPlgBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        aboutCard.addView(extraRow);

        host.addView(aboutCard);

        // 1. Entry Security, Lock & Emergency Wipe Card
        LinearLayout lockCard = UiKit.makeCard(activity, false);
        lockCard.addView(makeSectionTitle(activity,
                Strings.t(ar, "بوابة القفل وخزنة الطوارئ", "ENTRY LOCK & PANIC VAULT")));

        boolean lockOn = SecurityBackupHelper.isLockEnabled(activity);
        TextView lockSub = new TextView(activity);
        lockSub.setText(lockOn
                ? Strings.t(ar, "الحالة: قفل الدخول مفعّل (بصمة / PIN / رمز طوارئ)", "Status: Entry lock ACTIVE (Biometric / PIN / Decoy)")
                : Strings.t(ar, "الحالة: مفتوح — يُنصح بتفعيل قفل الدخول ورمز الطوارئ", "Status: Unlocked — enable Entry Lock & Decoy Panic PIN"));
        lockSub.setTextColor(lockOn ? UiKit.ACCENT_GREEN : UiKit.TEXT_SUB);
        lockSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        lockSub.setPadding(0, 0, 0, UiKit.dp(activity, 10));
        lockCard.addView(lockSub);

        LinearLayout lockBtns = new LinearLayout(activity);
        lockBtns.setOrientation(LinearLayout.HORIZONTAL);

        TextView cfgLockBtn = UiKit.makePill(activity,
                lockOn ? Strings.t(ar, "إعدادات القفل ورمز الطوارئ", "Manage Lock & Decoy PIN")
                       : Strings.t(ar, "تفعيل القفل الآن", "Enable App Lock"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 12f, 10);
        LinearLayout.LayoutParams clLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        clLp.setMarginEnd(UiKit.dp(activity, 8));
        lockBtns.addView(cfgLockBtn, clLp);
        cfgLockBtn.setOnClickListener(v -> SecurityBackupHelper.showLockSetupDialog(activity, ar));

        TextView wipeNowBtn = UiKit.makePill(activity,
                Strings.t(ar, "مسح الأثر الآن", "Wipe Trace"),
                UiKit.BG_CARD_ALT, UiKit.ACCENT_DANGER, UiKit.ACCENT_DANGER, 12f, 10);
        wipeNowBtn.setOnClickListener(v -> {
            SecurityBackupHelper.performEmergencyPanicWipe(activity);
            GeckoRuntime rt = cb.getGeckoRuntime();
            if (rt != null) {
                try {
                    rt.getStorageController().clearData(StorageController.ClearFlags.ALL);
                } catch (Throwable ignored) {
                }
            }
            Toast.makeText(activity, Strings.t(ar, "تم مسح الآثار والبيانات المؤقتة", "Wiped portal data, timeline & clipboard"), Toast.LENGTH_LONG).show();
            cb.onRefreshAll();
        });
        lockBtns.addView(wipeNowBtn);
        lockCard.addView(lockBtns);
        host.addView(lockCard);

        // 2. Stealth & Portal Privacy Hardening Switches
        LinearLayout privCard = UiKit.makeCard(activity, false);
        privCard.addView(makeSectionTitle(activity,
                Strings.t(ar, "تشديد الخصوصية والمتصفح", "STEALTH & PORTAL HARDENING")));

        boolean privScreen = PrivacySecuritySuite.isPrivacyScreenEnabled(activity);
        privCard.addView(UiKit.makeCleanSwitchRow(activity, R.drawable.ic_vec_lock,
                Strings.t(ar, "منع التصوير واللقطات (FLAG_SECURE)", "Privacy Screen (FLAG_SECURE)"),
                Strings.t(ar, "حجب الشاشة في تطبيقات التصوير والمهام الحديثة", "Prevent screenshots and Recents preview"),
                privScreen, () -> {
                    PrivacySecuritySuite.setPrivacyScreenEnabled(activity, !privScreen);
                    cb.onRefreshAll();
                }));

        boolean clipGuard = PrivacySecuritySuite.isClipboardGuardEnabled(activity);
        privCard.addView(UiKit.makeCleanSwitchRow(activity, R.drawable.ic_vec_trash,
                Strings.t(ar, "تنظيف الحافظة (20 ثانية)", "Clipboard Auto-Wipe (20s)"),
                Strings.t(ar, "حماية الرموز والروابط المنسوخة من التجسس", "Automatically purge clipboard after 20s"),
                clipGuard, () -> {
                    PrivacySecuritySuite.setClipboardGuardEnabled(activity, !clipGuard);
                    cb.onRefreshAll();
                }));

        boolean ghostMode = PrivacySecuritySuite.isGhostMode(activity);
        privCard.addView(UiKit.makeCleanSwitchRow(activity, R.drawable.ic_vec_shield,
                Strings.t(ar,
                        ghostMode ? "وضع التصفح الشبح (Ghost Mode — الافتراضي)" : "وضع التصفح اليومي (Daily Persistent Mode)",
                        ghostMode ? "Ghost Mode (Default — Wipes on Exit)" : "Daily Persistent Mode (Keeps Logins)"),
                Strings.t(ar,
                        "الشبح يمسح الكوكيز والكاش فور الخروج؛ اليومي يحفظ جلسات الدخول مع إبقاء Shield و DoH وتنظيف الروابط فعّالة",
                        "Ghost wipes cookies/cache on exit; Daily keeps sessions & logins with 55k Shield + DoH + link cleaning active"),
                ghostMode, () -> {
                    boolean nextGhost = !ghostMode;
                    PrivacySecuritySuite.setGhostMode(activity, nextGhost);
                    cb.setPrivateLinksMode(nextGhost);
                    cb.onPortalPrivacyChanged();
                    cb.onRefreshAll();
                }));

        boolean cfFix = PortalPrivacyShield.isCfBypassEnabled(activity);
        privCard.addView(UiKit.makeCleanSwitchRow(activity, R.drawable.ic_vec_check,
                Strings.t(ar, "إصلاح تحقق Cloudflare (CF Fix)", "Cloudflare Challenge Compatibility"),
                Strings.t(ar, "يوقف العناصر المانعة لتحقق Cloudflare (RFP وعزل الكوكيز وهوكس البصمة) فقط", "Disables RFP, strict cookie isolation & JS hooks that block Cloudflare verification"),
                cfFix, () -> {
                    PortalPrivacyShield.setCfBypassEnabled(activity, !cfFix);
                    cb.onPortalPrivacyChanged();
                    cb.onRefreshAll();
                }));

        boolean rawMode = PortalPrivacyShield.isRawBrowsingEnabled(activity);
        privCard.addView(UiKit.makeCleanSwitchRow(activity, R.drawable.ic_vec_network,
                Strings.t(ar, "تعطيل كل الحماية (التصفح العادي Raw)", "Vanilla Unfiltered Browsing (Disable All Shields)"),
                Strings.t(ar, "إيقاف كافة دروع البصمة وحظر التراكرز و DoH مؤقتاً للتصفح الطبيعي", "Temporarily disable all shields for normal unfiltered browsing"),
                rawMode, () -> {
                    PortalPrivacyShield.setRawBrowsingEnabled(activity, !rawMode);
                    cb.onPortalPrivacyChanged();
                    cb.onRefreshAll();
                }));

        boolean cleanLinks = PrivacySecuritySuite.isCleanLinksEnabled(activity);
        privCard.addView(UiKit.makeCleanSwitchRow(activity, R.drawable.ic_vec_search,
                Strings.t(ar, "تطهير روابط التتبع", "Tracking Query Cleaner"),
                Strings.t(ar, "حذف utm_ و fbclid و gclid و igsh تلقائياً", "Strip utm_*, fbclid, gclid, igsh before load"),
                cleanLinks, () -> {
                    PrivacySecuritySuite.setCleanLinksEnabled(activity, !cleanLinks);
                    cb.onRefreshAll();
                }));

        boolean isolatedTabs = PrivacySecuritySuite.isIsolatedContainersEnabled(activity);
        privCard.addView(UiKit.makeCleanSwitchRow(activity, R.drawable.ic_vec_folder,
                Strings.t(ar, "عزل التبويبات في حاويات مستقلة", "Isolated Tab Containers"),
                Strings.t(ar, "contextId مستقل لكل تبويب لمنع تتبع الجلسات", "Per-tab GeckoView contextId isolation"),
                isolatedTabs, () -> {
                    PrivacySecuritySuite.setIsolatedContainersEnabled(activity, !isolatedTabs);
                    cb.onRefreshAll();
                }));

        boolean etpStrict = cb.isEtpStrictMode();
        privCard.addView(UiKit.makeCleanSwitchRow(activity, R.drawable.ic_vec_shield,
                Strings.t(ar, "حماية التعقب الصارمة (ETP Strict)", "Strict Tracking Protection"),
                Strings.t(ar, "حظر المتعقبات والكوكيز العابرة للمواقع في Firefox", "Block trackers & cross-site cookies"),
                etpStrict, () -> {
                    cb.setEtpStrictMode(!etpStrict);
                    cb.onPortalPrivacyChanged();
                    cb.onRefreshAll();
                }));

        boolean privLinks = cb.isPrivateLinksMode();
        privCard.addView(UiKit.makeCleanSwitchRow(activity, R.drawable.ic_vec_dns,
                Strings.t(ar, "فتح الروابط بوضع خاص افتراضياً", "Open Tabs Private by Default"),
                Strings.t(ar, "تشغيل تبويبات المتصفح المدمج بالوضع الخاص", "Launch new Portal tabs in private mode"),
                privLinks, () -> {
                    cb.setPrivateLinksMode(!privLinks);
                    cb.onRefreshAll();
                }));

        host.addView(privCard);

        // 2B. AES-256 Encrypted Secrets: Passwords, Auto-Save & Cookie Locker + UI Theme Studio
        LinearLayout encCard = UiKit.makeCard(activity, false);
        encCard.addView(makeSectionTitle(activity,
                Strings.t(ar, "خزنة كلمات المرور والكوكيز والمظهر", "AES-256 VAULT, COOKIE LOCKER & UI THEME")));

        int savedLoginsCnt = EncryptedVaultDialog.loadLogins(activity).size();
        int lockedCookiesCnt = CookieVaultHelper.loadAllSessions(activity).size();
        TextView encSub = new TextView(activity);
        encSub.setText(Strings.t(ar,
                "حسابات محمية: " + savedLoginsCnt + "  |  جلسات كوكيز مخزنة: " + lockedCookiesCnt,
                "Encrypted logins: " + savedLoginsCnt + "  |  Locked cookie sessions: " + lockedCookiesCnt));
        encSub.setTextColor(UiKit.ACCENT_GREEN);
        encSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        encSub.setPadding(0, 0, 0, UiKit.dp(activity, 8));
        encCard.addView(encSub);

        LinearLayout encRow = new LinearLayout(activity);
        encRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView passBtn = UiKit.makePill(activity,
                Strings.t(ar, "كلمات المرور والمولد", "Passwords & Gen"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 11.5f, 10);
        passBtn.setGravity(Gravity.CENTER);
        passBtn.setOnClickListener(v -> EncryptedVaultDialog.showDialog(activity, cb.getActivePortalUrl(), ar));
        LinearLayout.LayoutParams pvLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        pvLp.setMarginEnd(UiKit.dp(activity, 6));
        encRow.addView(passBtn, pvLp);

        TextView ckBtn = UiKit.makePill(activity,
                Strings.t(ar, "خزنة الكوكيز المشفرة", "Cookie Vault"),
                UiKit.BG_CARD_ALT, UiKit.ACCENT_GREEN, UiKit.ACCENT_GREEN, 11.5f, 10);
        ckBtn.setGravity(Gravity.CENTER);
        ckBtn.setOnClickListener(v -> CookieVaultHelper.showVaultDialog(
                activity, cb.getGeckoRuntime(), cb.getActivePortalUrl(), cb.getActivePortalTitle(), ar,
                u -> {
                    cb.onSwitchSection(2);
                    cb.onOpenUrlInPortal(u);
                }));
        encRow.addView(ckBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        encCard.addView(encRow);

        TextView fullLookBtn = UiKit.makePill(activity,
                Strings.t(ar, "تغيير شكل التطبيق كامل من صورة + الاسم", "Transform Full App Look from Photo + Name"),
                UiKit.ACCENT_PURPLE, Color.TRANSPARENT, Color.WHITE, 11.5f, 10);
        fullLookBtn.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams flLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        flLp.topMargin = UiKit.dp(activity, 8);
        fullLookBtn.setOnClickListener(v -> ThemeStudioManager.showFullCustomLookDialog(activity, ar, () -> {
            android.content.Intent pick = new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT);
            pick.addCategory(android.content.Intent.CATEGORY_OPENABLE);
            pick.setType("image/*");
            activity.startActivityForResult(pick, 9306);
        }, cb::onThemeChanged));
        encCard.addView(fullLookBtn, flLp);

        TextView themeBtn = UiKit.makePill(activity,
                Strings.t(ar, "تخصيص المظهر الداخلي (AMOLED / Glass / خلفية)", "Customize UI Look (Theme Studio & Wallpaper)"),
                UiKit.BG_CARD_ALT, UiKit.ACCENT_PURPLE, UiKit.ACCENT_PURPLE, 11.5f, 10);
        themeBtn.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams thLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        thLp.topMargin = UiKit.dp(activity, 8);
        themeBtn.setOnClickListener(v -> ThemeStudioManager.showDialog(activity, ar, cb::onPickWallpaper, cb::onThemeChanged));
        encCard.addView(themeBtn, thLp);
        host.addView(encCard);

        // 3. Identity & Disguise Card
        LinearLayout brandCard = UiKit.makeCard(activity, false);
        brandCard.addView(makeSectionTitle(activity,
                Strings.t(ar, "الهوية والتمويه (الاسم والأيقونة)", "IDENTITY & DISGUISE")));

        LinearLayout previewRow = new LinearLayout(activity);
        previewRow.setOrientation(LinearLayout.HORIZONTAL);
        previewRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams prLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        prLp.bottomMargin = UiKit.dp(activity, 10);
        previewRow.setLayoutParams(prLp);

        ImageView av = new ImageView(activity);
        Bitmap customAv = AppBrandingManager.loadCustomAvatar(activity);
        if (customAv != null) av.setImageBitmap(customAv);
        else av.setImageResource(R.drawable.ic_app_photo);
        av.setScaleType(ImageView.ScaleType.CENTER_CROP);
        GradientDrawable avBg = new GradientDrawable();
        avBg.setColor(UiKit.BG_CARD_ALT);
        avBg.setCornerRadius(UiKit.dp(activity, 14));
        avBg.setStroke(UiKit.dp(activity, 1), UiKit.BORDER_STRONG);
        av.setBackground(avBg);
        av.setClipToOutline(true);
        LinearLayout.LayoutParams avLp = new LinearLayout.LayoutParams(UiKit.dp(activity, 48), UiKit.dp(activity, 48));
        avLp.setMarginEnd(UiKit.dp(activity, 10));
        previewRow.addView(av, avLp);

        EditText nameInput = new EditText(activity);
        nameInput.setTextColor(UiKit.TEXT_MAIN);
        nameInput.setHintTextColor(UiKit.TEXT_SUB);
        nameInput.setText(AppBrandingManager.getDisplayName(activity));
        nameInput.setHint(AppBrandingManager.DEFAULT_NAME);
        GradientDrawable nBg = new GradientDrawable();
        nBg.setColor(UiKit.BG_CARD_ALT);
        nBg.setCornerRadius(UiKit.dp(activity, 10));
        nBg.setStroke(UiKit.dp(activity, 1), UiKit.BORDER);
        nameInput.setBackground(nBg);
        nameInput.setPadding(UiKit.dp(activity, 12), UiKit.dp(activity, 9), UiKit.dp(activity, 12), UiKit.dp(activity, 9));
        nameInput.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        previewRow.addView(nameInput);
        brandCard.addView(previewRow);

        LinearLayout brandBtns = new LinearLayout(activity);
        brandBtns.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams bbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        bbLp.bottomMargin = UiKit.dp(activity, 8);
        brandBtns.setLayoutParams(bbLp);

        TextView upBtn = UiKit.makePill(activity, Strings.t(ar, "تغيير الصورة", "Upload Photo"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.ACCENT_BLUE, 11.5f, 9);
        LinearLayout.LayoutParams b1Lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        b1Lp.setMarginEnd(UiKit.dp(activity, 6));
        upBtn.setOnClickListener(v -> {
            AppBrandingManager.setDisplayName(activity, nameInput.getText().toString());
            cb.onLaunchImagePicker();
        });
        brandBtns.addView(upBtn, b1Lp);

        TextView resetBtn = UiKit.makePill(activity, Strings.t(ar, "استعادة", "Reset"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_MAIN, 11.5f, 9);
        LinearLayout.LayoutParams b2Lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.8f);
        b2Lp.setMarginEnd(UiKit.dp(activity, 6));
        resetBtn.setOnClickListener(v -> {
            AppBrandingManager.clearCustomAvatar(activity);
            AppBrandingManager.setDisplayName(activity, AppBrandingManager.DEFAULT_NAME);
            Toast.makeText(activity, Strings.t(ar, "تمت الاستعادة", "Restored defaults"), Toast.LENGTH_SHORT).show();
            cb.onRefreshAll();
        });
        brandBtns.addView(resetBtn, b2Lp);

        TextView saveRestartBtn = UiKit.makePill(activity, Strings.t(ar, "حفظ وإعادة تشغيل", "Apply & Restart"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 11.5f, 9);
        saveRestartBtn.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        saveRestartBtn.setOnClickListener(v -> {
            AppBrandingManager.setDisplayName(activity, nameInput.getText().toString());
            cb.onRestartApp();
        });
        brandBtns.addView(saveRestartBtn);
        brandCard.addView(brandBtns);

        TextView pinBtn = UiKit.makePill(activity,
                Strings.t(ar, "تثبيت اختصار بالصورة والاسم على الشاشة الرئيسية", "Pin Custom Home Screen Shortcut"),
                UiKit.BG_CARD_ALT, UiKit.BORDER_STRONG, UiKit.TEXT_MAIN, 11.5f, 9);
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        pLp.bottomMargin = UiKit.dp(activity, 12);
        pinBtn.setOnClickListener(v -> {
            String customLabel = nameInput.getText().toString().trim();
            AppBrandingManager.setDisplayName(activity, customLabel);
            boolean ok = AppBrandingManager.pinCustomShortcut(activity, customLabel, AppBrandingManager.loadCustomAvatar(activity));
            Toast.makeText(activity,
                    ok ? Strings.t(ar, "تم إرسال طلب الاختصار", "Shortcut pin requested")
                       : Strings.t(ar, "اللانشر لا يدعم التثبيت التلقائي", "Launcher does not support pinned shortcuts"),
                    Toast.LENGTH_LONG).show();
            cb.onRefreshAll();
        });
        brandCard.addView(pinBtn, pLp);

        TextView aliasHead = new TextView(activity);
        aliasHead.setText(Strings.t(ar, "أيقونة اللانشر المدمجة (تمويه التطبيق):", "Disguise Launcher Icon Preset:"));
        aliasHead.setTextColor(UiKit.TEXT_SUB);
        aliasHead.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        aliasHead.setPadding(0, 0, 0, UiKit.dp(activity, 6));
        brandCard.addView(aliasHead);

        String activeAlias = AppBrandingManager.getActiveAlias(activity);
        for (String[] preset : AppBrandingManager.PRESET_ALIASES) {
            String alias = preset[0];
            String label = Strings.t(ar, preset[1], preset[2]);
            boolean selected = alias.equals(activeAlias);
            LinearLayout row = UiKit.makeOptionRow(activity, label, null, selected, UiKit.ACCENT_GREEN);
            row.setOnClickListener(v -> {
                AppBrandingManager.switchLauncherAlias(activity, alias);
                Toast.makeText(activity,
                        Strings.t(ar, "تم التبديل إلى " + label, "Switched launcher preset to " + label),
                        Toast.LENGTH_LONG).show();
                cb.onRefreshAll();
            });
            brandCard.addView(row);
        }
        host.addView(brandCard);

        // 4. Encrypted/JSON Backup & Restore Card
        LinearLayout backupCard = UiKit.makeCard(activity, false);
        backupCard.addView(makeSectionTitle(activity,
                Strings.t(ar, "النسخ الاحتياطي والاستعادة", "BACKUP & RECOVERY")));

        LinearLayout bkRow = new LinearLayout(activity);
        bkRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView exBtn = UiKit.makePill(activity, Strings.t(ar, "تصدير نسخة JSON", "Export Backup"),
                UiKit.BG_CARD_ALT, UiKit.ACCENT_BLUE, UiKit.ACCENT_BLUE, 12f, 10);
        LinearLayout.LayoutParams exLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        exLp.setMarginEnd(UiKit.dp(activity, 8));
        exBtn.setOnClickListener(v -> cb.onLaunchBackupExport());
        bkRow.addView(exBtn, exLp);

        TextView imBtn = UiKit.makePill(activity, Strings.t(ar, "استعادة من JSON", "Restore Backup"),
                UiKit.BG_CARD_ALT, UiKit.ACCENT_GREEN, UiKit.ACCENT_GREEN, 12f, 10);
        imBtn.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        imBtn.setOnClickListener(v -> cb.onLaunchBackupImport());
        bkRow.addView(imBtn);
        backupCard.addView(bkRow);

        TextView zkBtn = UiKit.makePill(activity,
                Strings.t(ar, "خزنة النسخ المشفر Zero-Knowledge (.msfbak)", "Zero-Knowledge Encrypted Backup (.msfbak)"),
                UiKit.ACCENT_PURPLE, Color.TRANSPARENT, Color.WHITE, 11.5f, 10);
        zkBtn.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams zkLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        zkLp.topMargin = UiKit.dp(activity, 8);
        zkBtn.setOnClickListener(v -> ZeroKnowledgeBackupManager.showDialog(activity, ar));
        backupCard.addView(zkBtn, zkLp);

        TextView totpBtn = UiKit.makePill(activity,
                Strings.t(ar, "خزنة رموز التحقق 2FA / TOTP (مشفّرة)", "Encrypted 2FA / TOTP Authenticator"),
                UiKit.BG_CARD_ALT, UiKit.ACCENT_GREEN, UiKit.ACCENT_GREEN, 11.5f, 10);
        totpBtn.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams totpLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        totpLp.topMargin = UiKit.dp(activity, 8);
        totpBtn.setOnClickListener(v -> TotpVaultDialog.show(activity, ar));
        backupCard.addView(totpBtn, totpLp);
        host.addView(backupCard);
    }

    // ==================== Shared UI Helpers ====================

    private static TextView makeSectionTitle(Activity activity, String title) {
        TextView tv = new TextView(activity);
        tv.setText(title);
        tv.setTextColor(UiKit.TEXT_MAIN);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        tv.setPadding(0, 0, 0, UiKit.dp(activity, 8));
        return tv;
    }

    private static LinearLayout buildStatusChip(
            Activity activity, int iconRes, String label, String value, int valueColor, Runnable onClick
    ) {
        LinearLayout chip = new LinearLayout(activity);
        chip.setOrientation(LinearLayout.HORIZONTAL);
        chip.setGravity(Gravity.CENTER_VERTICAL);
        chip.setBackground(UiKit.rippleRound(activity, UiKit.BG_CARD_ALT, UiKit.BORDER, 10));
        chip.setPadding(UiKit.dp(activity, 10), UiKit.dp(activity, 8), UiKit.dp(activity, 10), UiKit.dp(activity, 8));

        ImageView iv = new ImageView(activity);
        iv.setImageResource(iconRes);
        iv.setColorFilter(valueColor);
        LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(UiKit.dp(activity, 16), UiKit.dp(activity, 16));
        iLp.setMarginEnd(UiKit.dp(activity, 8));
        chip.addView(iv, iLp);

        LinearLayout col = new LinearLayout(activity);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView k = new TextView(activity);
        k.setText(label);
        k.setTextColor(UiKit.TEXT_SUB);
        k.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        k.setTypeface(Typeface.MONOSPACE);
        col.addView(k);

        TextView v = new TextView(activity);
        v.setText(value);
        v.setTextColor(valueColor);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        v.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        v.setSingleLine(true);
        col.addView(v);

        chip.addView(col);
        chip.setOnClickListener(view -> {
            if (onClick != null) onClick.run();
        });
        return chip;
    }

    private static void addTwoColumnGrid(Activity activity, LinearLayout host, List<LinearLayout> tiles) {
        int cols = Math.max(1, Math.min(3, UiKit.GRID_COLS));
        for (int i = 0; i < tiles.size(); i += cols) {
            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            if (i + cols < tiles.size()) rLp.bottomMargin = UiKit.dp(activity, 8);
            row.setLayoutParams(rLp);

            for (int c = 0; c < cols; c++) {
                if (i + c < tiles.size()) {
                    LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                    if (c < cols - 1) iLp.setMarginEnd(UiKit.dp(activity, 8));
                    row.addView(tiles.get(i + c), iLp);
                } else if (cols > 1) {
                    android.view.View spacer = new android.view.View(activity);
                    row.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));
                }
            }
            host.addView(row);
        }
    }

    private static void toggleShieldVpnOneTap(Activity activity, boolean ar, Callbacks cb) {
        if (LocalDnsVpnService.isRunning) {
            android.content.Intent stopIntent = new android.content.Intent(activity, LocalDnsVpnService.class);
            stopIntent.setAction(LocalDnsVpnService.ACTION_STOP);
            activity.startService(stopIntent);
            Toast.makeText(activity, Strings.t(ar, "تم إيقاف VPN الدرع", "Shield VPN stopped"), Toast.LENGTH_SHORT).show();
            cb.onRefreshAll();
            return;
        }
        android.content.Intent prep = android.net.VpnService.prepare(activity);
        if (prep != null) {
            activity.startActivityForResult(prep, 9402);
            return;
        }
        android.content.Intent startIntent = new android.content.Intent(activity, LocalDnsVpnService.class);
        startIntent.setAction(LocalDnsVpnService.ACTION_START);
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            activity.startForegroundService(startIntent);
        } else {
            activity.startService(startIntent);
        }
        int rules = FilterListManager.get(activity).getActiveDomainCount();
        Toast.makeText(activity, Strings.t(ar,
                "تم تشغيل VPN الدرع (" + rules + " قاعدة حجب)",
                "Shield VPN active (" + rules + " block rules)"), Toast.LENGTH_SHORT).show();
        cb.onRefreshAll();
    }

    public static void showShieldVpnBlocklistsModal(Activity activity, boolean ar, Callbacks cb) {
        FilterListManager flm = FilterListManager.get(activity);
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);

        TextView status = new TextView(activity);
        status.setTextColor(UiKit.TEXT_SUB);
        status.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        status.setPadding(0, 0, 0, UiKit.dp(activity, 8));
        body.addView(status);

        LinearLayout topBtns = new LinearLayout(activity);
        topBtns.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tbLp.bottomMargin = UiKit.dp(activity, 10);
        topBtns.setLayoutParams(tbLp);

        TextView vpnBtn = UiKit.makePill(activity,
                LocalDnsVpnService.isRunning
                        ? Strings.t(ar, "إيقاف VPN الدرع", "Stop Shield VPN")
                        : Strings.t(ar, "تشغيل VPN الدرع", "Start Shield VPN"),
                LocalDnsVpnService.isRunning ? UiKit.ACCENT_DANGER : UiKit.ACCENT_GREEN,
                Color.TRANSPARENT, Color.WHITE, 11.5f, 10);
        vpnBtn.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams b1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        b1.setMarginEnd(UiKit.dp(activity, 6));
        topBtns.addView(vpnBtn, b1);

        TextView syncBtn = UiKit.makePill(activity,
                Strings.t(ar, "تحديث القوائم المفعّلة", "Sync Enabled Lists"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 11.5f, 10);
        syncBtn.setGravity(Gravity.CENTER);
        topBtns.addView(syncBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        body.addView(topBtns);

        LinearLayout listHost = new LinearLayout(activity);
        listHost.setOrientation(LinearLayout.VERTICAL);
        body.addView(listHost);

        final boolean[] listToggled = {false};
        Runnable[] render = new Runnable[1];
        render[0] = () -> {
            status.setText(Strings.t(ar,
                    "القواعد النشطة الآن: " + flm.getActiveDomainCount() + "  |  VPN: "
                            + (LocalDnsVpnService.isRunning ? "يعمل" : "متوقف"),
                    "Active Rules: " + flm.getActiveDomainCount() + "  |  VPN: "
                            + (LocalDnsVpnService.isRunning ? "RUNNING" : "OFF")));
            vpnBtn.setText(LocalDnsVpnService.isRunning
                    ? Strings.t(ar, "إيقاف VPN الدرع", "Stop Shield VPN")
                    : Strings.t(ar, "تشغيل VPN الدرع", "Start Shield VPN"));
            vpnBtn.setBackground(UiKit.rippleRound(activity,
                    LocalDnsVpnService.isRunning ? UiKit.ACCENT_DANGER : UiKit.ACCENT_GREEN,
                    Color.TRANSPARENT, 10));

            listHost.removeAllViews();
            for (FilterListManager.FilterSource src : FilterListManager.BUILTIN_SOURCES) {
                boolean on = flm.isSourceEnabled(src);
                LinearLayout row = UiKit.makeOptionRow(activity,
                        Strings.t(ar, src.nameAr, src.nameEn),
                        src.url,
                        on,
                        UiKit.ACCENT_GREEN);
                row.setOnClickListener(v -> {
                    flm.setSourceEnabled(src.id, !on);
                    listToggled[0] = true;
                    render[0].run();
                });
                listHost.addView(row);
            }
        };

        vpnBtn.setOnClickListener(v -> {
            if (LocalDnsVpnService.isRunning) {
                android.content.Intent stopIntent = new android.content.Intent(activity, LocalDnsVpnService.class);
                stopIntent.setAction(LocalDnsVpnService.ACTION_STOP);
                activity.startService(stopIntent);
                Toast.makeText(activity, Strings.t(ar, "تم إيقاف VPN الدرع", "Shield VPN stopped"), Toast.LENGTH_SHORT).show();
                render[0].run();
                cb.onRefreshAll();
            } else {
                if (listToggled[0]) {
                    listToggled[0] = false;
                    flm.updateEnabledListsAsync(null, (ok, total, summary) -> {
                        PortalPrivacyShield.syncExtensionState(activity);
                        render[0].run();
                    });
                }
                android.content.Intent prep = android.net.VpnService.prepare(activity);
                if (prep != null) {
                    activity.startActivityForResult(prep, 9402);
                } else {
                    android.content.Intent startIntent = new android.content.Intent(activity, LocalDnsVpnService.class);
                    startIntent.setAction(LocalDnsVpnService.ACTION_START);
                    if (android.os.Build.VERSION.SDK_INT >= 26) {
                        activity.startForegroundService(startIntent);
                    } else {
                        activity.startService(startIntent);
                    }
                    Toast.makeText(activity, Strings.t(ar, "تم تشغيل VPN الدرع", "Shield VPN active"), Toast.LENGTH_SHORT).show();
                    render[0].run();
                    cb.onRefreshAll();
                }
            }
        });

        syncBtn.setOnClickListener(v -> {
            syncBtn.setText(Strings.t(ar, "جاري المزامنة...", "Syncing..."));
            syncBtn.setEnabled(false);
            flm.updateEnabledListsAsync(
                    msg -> syncBtn.setText(msg),
                    (ok, total, summary) -> {
                        syncBtn.setEnabled(true);
                        syncBtn.setText(Strings.t(ar, "تحديث القوائم المفعّلة", "Sync Enabled Lists"));
                        Toast.makeText(activity, summary, Toast.LENGTH_LONG).show();
                        PortalPrivacyShield.syncExtensionState(activity);
                        render[0].run();
                        cb.onRefreshAll();
                    });
        });

        render[0].run();
        UiKit.showStyledModal(
                activity,
                Strings.t(ar, "حواجب الـ VPN وقوائم الحظر (30+)", "Shield VPN Blocklists (30+ Lists)"),
                Strings.t(ar, "فعّل أو ألغِ أي قائمة ثم اضغط تحديث القوائم المفعّلة",
                        "Toggle any blocklist ON/OFF, then sync & start Shield VPN"),
                body,
                Strings.t(ar, "إغلاق", "Close")
        );
    }

    private static String readGlobalSafe(Activity activity, String key, String fallback) {
        try {
            String val = Settings.Global.getString(activity.getContentResolver(), key);
            return val != null ? val : fallback;
        } catch (Throwable ignored) {
            return fallback;
        }
    }
}
