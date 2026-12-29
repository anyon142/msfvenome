package com.agy.devhub;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Environment;
import android.os.StatFs;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.mozilla.geckoview.GeckoRuntime;

import java.util.Locale;

/**
 * Dedicated MSFVENOME App Settings, What's New Changelog, and About & Diagnostics Center.
 */
public final class AppSettingsAboutDialog {

    public static final String PREF_KEEP_SESSION_STATE = "app_keep_session_state";
    public static final String PREF_AUTO_WHATS_NEW = "app_auto_whats_new_on_update";
    public static final String PREF_HOMOGRAPH_GUARD = "app_homograph_url_guard";
    private static final String PREF_LAST_SEEN_VC = "app_last_seen_version_code";

    public interface Actions {
        void onToggleLanguage();
        void onOpenThemeStudio();
        void onOpenVaultPasswords();
        void onOpenCookieVault();
        void onOpenAppLock();
        void onOpenBranding();
        void onBackupExport();
        void onBackupImport();
        void onRefreshUi();
        String getActiveUrl();
        String getActiveTitle();
        GeckoRuntime getGeckoRuntime();
        void onOpenUrlInPortal(String url);
    }

    private AppSettingsAboutDialog() {
    }

    public static boolean isKeepSessionStateEnabled(Context ctx) {
        return ctx.getSharedPreferences("devhub_prefs", Context.MODE_PRIVATE)
                .getBoolean(PREF_KEEP_SESSION_STATE, true);
    }

    public static boolean isHomographGuardEnabled(Context ctx) {
        return ctx.getSharedPreferences("devhub_prefs", Context.MODE_PRIVATE)
                .getBoolean(PREF_HOMOGRAPH_GUARD, true);
    }

    public static boolean isAutoWhatsNewEnabled(Context ctx) {
        return ctx.getSharedPreferences("devhub_prefs", Context.MODE_PRIVATE)
                .getBoolean(PREF_AUTO_WHATS_NEW, true);
    }

    public static String getVersionName(Context ctx) {
        try {
            PackageInfo pi = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
            return pi.versionName != null ? pi.versionName : "9.1";
        } catch (Throwable ignored) {
            return "9.1";
        }
    }

    public static long getVersionCode(Context ctx) {
        try {
            PackageInfo pi = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
            if (Build.VERSION.SDK_INT >= 28) return pi.getLongVersionCode();
            return pi.versionCode;
        } catch (Throwable ignored) {
            return 24L;
        }
    }

    public static boolean consumeShouldShowWhatsNewOnUpdate(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences("devhub_prefs", Context.MODE_PRIVATE);
        long cur = getVersionCode(ctx);
        long seen = sp.getLong(PREF_LAST_SEEN_VC, 0L);
        if (cur > seen) {
            sp.edit().putLong(PREF_LAST_SEEN_VC, cur).apply();
            return isAutoWhatsNewEnabled(ctx);
        }
        return false;
    }

    public static void show(Activity activity, ShizukuHelper shizuku, boolean ar, Actions actions) {
        show(activity, shizuku, ar, 0, actions);
    }

    public static void show(Activity activity, ShizukuHelper shizuku, boolean ar, int initialTab, Actions actions) {
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);

        final int[] tab = {Math.max(0, Math.min(2, initialTab))}; // 0=Settings, 1=What's New, 2=About
        final AlertDialog[] holder = new AlertDialog[1];

        LinearLayout tabRow = new LinearLayout(activity);
        tabRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams trLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        trLp.bottomMargin = UiKit.dp(activity, 10);
        tabRow.setLayoutParams(trLp);

        TextView t0 = UiKit.makePill(activity, Strings.t(ar, "إعدادات التطبيق", "Settings"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 11f, 10);
        TextView t1 = UiKit.makePill(activity, Strings.t(ar, "الجديد في التحديث", "What's New"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_SUB, 11f, 10);
        TextView t2 = UiKit.makePill(activity, Strings.t(ar, "حول التطبيق", "About"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_SUB, 11f, 10);

        TextView[] tabs = {t0, t1, t2};
        for (int i = 0; i < tabs.length; i++) {
            tabs[i].setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            if (i < tabs.length - 1) lp.setMarginEnd(UiKit.dp(activity, 5));
            tabRow.addView(tabs[i], lp);
        }
        root.addView(tabRow);

        LinearLayout host = new LinearLayout(activity);
        host.setOrientation(LinearLayout.VERTICAL);
        root.addView(host);

        final boolean[] curAr = {ar};
        Runnable[] render = new Runnable[1];
        render[0] = () -> {
            t0.setText(Strings.t(curAr[0], "إعدادات التطبيق", "Settings"));
            t1.setText(Strings.t(curAr[0], "الجديد في التحديث", "What's New"));
            t2.setText(Strings.t(curAr[0], "حول التطبيق", "About"));
            for (int i = 0; i < tabs.length; i++) {
                boolean active = tab[0] == i;
                tabs[i].setBackground(UiKit.rippleRound(activity,
                        active ? UiKit.ACCENT_BLUE : UiKit.BG_CARD_ALT,
                        active ? Color.TRANSPARENT : UiKit.BORDER, 10));
                tabs[i].setTextColor(active ? Color.WHITE : UiKit.TEXT_SUB);
            }
            host.removeAllViews();
            if (tab[0] == 0) {
                buildSettingsTab(activity, host, curAr, holder, actions, render[0]);
            } else if (tab[0] == 1) {
                buildWhatsNewTab(activity, host, curAr[0]);
            } else {
                buildAboutTab(activity, shizuku, host, curAr[0]);
            }
        };

        for (int i = 0; i < tabs.length; i++) {
            final int idx = i;
            tabs[i].setOnClickListener(v -> {
                tab[0] = idx;
                render[0].run();
            });
        }

        render[0].run();

        String vName = getVersionName(activity);
        long vCode = getVersionCode(activity);
        holder[0] = UiKit.showStyledModal(
                activity,
                AppBrandingManager.getDisplayName(activity) + " — v" + vName,
                Strings.t(curAr[0],
                        "الإصدار v" + vName + " (Build " + vCode + ") • الإعدادات والتحديثات ومعلومات التطبيق",
                        "Version v" + vName + " (Build " + vCode + ") • App Settings, Changelog & Info"),
                root,
                Strings.t(curAr[0], "إغلاق", "Close")
        );
    }

    private static void buildSettingsTab(
            Activity activity,
            LinearLayout host,
            boolean[] curAr,
            AlertDialog[] holder,
            Actions actions,
            Runnable refreshSelf
    ) {
        boolean ar = curAr[0];
        SharedPreferences sp = activity.getSharedPreferences("devhub_prefs", Context.MODE_PRIVATE);

        addSectionHeader(activity, host, Strings.t(ar, "التفضيلات العامة والحماية", "GENERAL & APP PREFERENCES"));

        LinearLayout langRow = UiKit.makeOptionRow(
                activity,
                Strings.t(ar, "لغة الواجهة: العربية / English", "Interface Language: Arabic / English"),
                Strings.t(ar, "الوضع الحالي: العربية (اضغط للتبديل الفوري)", "Current: English (tap to toggle)"),
                ar,
                UiKit.ACCENT_BLUE
        );
        langRow.setOnClickListener(v -> {
            curAr[0] = !curAr[0];
            if (actions != null) actions.onToggleLanguage();
            refreshSelf.run();
        });
        host.addView(langRow);

        boolean keepState = isKeepSessionStateEnabled(activity);
        LinearLayout stateRow = UiKit.makeOptionRow(
                activity,
                Strings.t(ar, "حفظ آخر قسم ونوافذ المتصفح", "Preserve Last Section & Browser Tabs"),
                Strings.t(ar, "استرجاع آخر مكان تركت فيه التطبيق وكل التبويبات تلقائياً (في الوضع اليومي)",
                        "Restore active section and open tabs across restarts (when Ghost Mode is OFF)"),
                keepState,
                UiKit.ACCENT_GREEN
        );
        stateRow.setOnClickListener(v -> {
            sp.edit().putBoolean(PREF_KEEP_SESSION_STATE, !keepState).apply();
            refreshSelf.run();
        });
        host.addView(stateRow);

        boolean homographOn = isHomographGuardEnabled(activity);
        LinearLayout homoRow = UiKit.makeOptionRow(
                activity,
                Strings.t(ar, "درع الروابط الخبيثة والتصيّد (IDN Guard)", "Anti-Phishing IDN / Punycode URL Guard"),
                Strings.t(ar, "ينبهك فوراً إذا احتوى الرابط على نطاق متشابه بصرياً (xn--) أو تسجيل دخول غير مشفر HTTP",
                        "Alerts when visiting spoofed xn-- lookalike domains or insecure HTTP credential pages"),
                homographOn,
                UiKit.ACCENT_GREEN
        );
        homoRow.setOnClickListener(v -> {
            sp.edit().putBoolean(PREF_HOMOGRAPH_GUARD, !homographOn).apply();
            refreshSelf.run();
        });
        host.addView(homoRow);

        boolean autoNews = isAutoWhatsNewEnabled(activity);
        LinearLayout newsRow = UiKit.makeOptionRow(
                activity,
                Strings.t(ar, "عرض نافذة «الجديد في التحديث» عند الترقية", "Auto-Show What's New After Update"),
                Strings.t(ar, "يفتح سجل التغييرات تلقائياً مرة واحدة بعد تثبيت أي إصدار جديد",
                        "Automatically shows changelog once when a newer version is installed"),
                autoNews,
                UiKit.ACCENT_BLUE
        );
        newsRow.setOnClickListener(v -> {
            sp.edit().putBoolean(PREF_AUTO_WHATS_NEW, !autoNews).apply();
            refreshSelf.run();
        });
        host.addView(newsRow);

        LinearLayout permsRow = UiKit.makeOptionRow(
                activity,
                Strings.t(ar, "دليل الصلاحيات وإعداد Shizuku", "Permissions & Shizuku Guide"),
                Strings.t(ar, "عرض جميع الصلاحيات وسبب الوصول ورابط تحميل Shizuku",
                        "Review every permission, what it accesses & Shizuku download link"),
                true,
                UiKit.ACCENT_GREEN
        );
        permsRow.setOnClickListener(v -> {
            if (holder[0] != null) holder[0].dismiss();
            PermissionsOnboardingDialog.show(activity, null, ar, false);
        });
        host.addView(permsRow);

        addSectionHeader(activity, host, Strings.t(ar, "التخصيص والخزنة والأمان", "APPEARANCE, VAULTS & SECURITY"));

        LinearLayout row1 = makeTwoRow(activity);
        addActionTile(activity, row1,
                Strings.t(ar, "استوديو المظهر (Theme)", "UI Theme Studio"),
                Strings.t(ar, "AMOLED / Glass / خلفية", "Colors, Radius & Wallpaper"),
                UiKit.ACCENT_PURPLE,
                () -> {
                    if (holder[0] != null) holder[0].dismiss();
                    if (actions != null) actions.onOpenThemeStudio();
                });
        addActionTile(activity, row1,
                Strings.t(ar, "الاسم وأيقونة التطبيق", "App Name & Icon"),
                AppBrandingManager.getDisplayName(activity),
                UiKit.ACCENT_BLUE,
                () -> {
                    if (holder[0] != null) holder[0].dismiss();
                    if (actions != null) actions.onOpenBranding();
                });
        host.addView(row1);

        LinearLayout row2 = makeTwoRow(activity);
        addActionTile(activity, row2,
                Strings.t(ar, "خزنة كلمات المرور AES-256", "Password & Notes Vault"),
                Strings.t(ar, "توليد عشوائي + حفظ تلقائي", "Encrypted Auto-Save & Fill"),
                UiKit.ACCENT_GREEN,
                () -> {
                    if (holder[0] != null) holder[0].dismiss();
                    if (actions != null) actions.onOpenVaultPasswords();
                });
        addActionTile(activity, row2,
                Strings.t(ar, "خزنة الكوكيز المشفرة", "Encrypted Cookie Locker"),
                Strings.t(ar, "حفظ الجلسات ومسح الموقع", "Zero-Trace Stash & Wipe"),
                UiKit.ACCENT_ORANGE,
                () -> {
                    if (holder[0] != null) holder[0].dismiss();
                    if (actions != null) actions.onOpenCookieVault();
                });
        host.addView(row2);

        LinearLayout row3 = makeTwoRow(activity);
        addActionTile(activity, row3,
                Strings.t(ar, "قفل التطبيق ورمز الطوارئ", "App Lock & Panic PIN"),
                SecurityBackupHelper.isLockEnabled(activity) ? "LOCKED / ACTIVE" : "UNLOCKED",
                SecurityBackupHelper.isLockEnabled(activity) ? UiKit.ACCENT_GREEN : UiKit.ACCENT_DANGER,
                () -> {
                    if (holder[0] != null) holder[0].dismiss();
                    if (actions != null) actions.onOpenAppLock();
                });
        addActionTile(activity, row3,
                Strings.t(ar, "نسخ احتياطي / استعادة", "Backup / Restore JSON"),
                Strings.t(ar, "تصدير واستيراد الإعدادات", "Settings, Rules & Bookmarks"),
                UiKit.TEXT_MAIN,
                () -> {
                    if (holder[0] != null) holder[0].dismiss();
                    if (actions != null) actions.onBackupExport();
                });
        host.addView(row3);

        LinearLayout row4 = makeTwoRow(activity);
        addActionTile(activity, row4,
                Strings.t(ar, "استيراد نسخة احتياطية JSON", "Restore From JSON"),
                Strings.t(ar, "استرجاع الإعدادات", "Import Backup File"),
                UiKit.ACCENT_GREEN,
                () -> {
                    if (holder[0] != null) holder[0].dismiss();
                    if (actions != null) actions.onBackupImport();
                });
        boolean vtOn = VirusTotalHelper.hasApiKey(activity);
        addActionTile(activity, row4,
                Strings.t(ar, "مفتاح VirusTotal API", "VirusTotal v3 Key"),
                vtOn ? "ENCRYPTED ON" : "TAP TO SET KEY",
                vtOn ? UiKit.ACCENT_GREEN : UiKit.ACCENT_ORANGE,
                () -> {
                    if (holder[0] != null) holder[0].dismiss();
                    VirusTotalHelper.showApiKeySetupDialog(activity, ar, refreshSelf);
                });
        host.addView(row4);
    }

    private static void buildWhatsNewTab(Activity activity, LinearLayout host, boolean ar) {
        String vName = getVersionName(activity);
        long vCode = getVersionCode(activity);

        LinearLayout banner = UiKit.makeCard(activity, 14, 13);
        TextView bh = new TextView(activity);
        bh.setText("MSFVENOME v" + vName + "  (Build " + vCode + ")");
        bh.setTextColor(UiKit.ACCENT_GREEN);
        bh.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        bh.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        banner.addView(bh);

        TextView bs = new TextView(activity);
        bs.setText(Strings.t(ar,
                "سجل التحديثات والميزات الحديثة المضافة — متاح دائماً من زر الإعدادات بالأعلى.",
                "Complete release notes & recent capabilities — always accessible from top App Settings."));
        bs.setTextColor(UiKit.TEXT_SUB);
        bs.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        bs.setPadding(0, UiKit.dp(activity, 4), 0, 0);
        banner.addView(bs);
        host.addView(banner);

        addChangelogRelease(activity, host,
                "v20.0  —  Build 57  " + Strings.t(ar, "[الحالي]", "[CURRENT]"),
                UiKit.ACCENT_GREEN,
                Strings.t(ar,
                        "• الترقية الكبرى للأمان والذكاء الاصطناعي (v20.0):\n"
                                + "  - كاشف التجسس الصامت (Background Spy Detector): رصد التطبيقات التي تستخدم الكاميرا أو الميكروفون أو الموقع أو الحافظة في الخلفية عبر AppOps مع حظر فوري بضغطة واحدة.\n"
                                + "  - حارس الواي فاي و DNS (Wi-Fi & DNS Hijack Guard): فحص تلاعب DNS وبوابات الشبكات العامة مع تفعيل Quad9 / Cloudflare DoT بضغطة واحدة.\n"
                                + "  - زر «اسأل AI» داخل نتائج فحص الـ APK وكاشف التجسس وحارس الشبكة لشرح المخاطر واقتراح الحلول.\n"
                                + "  - إزالة حد الـ 50 تطبيقاً في القوائم وإضافة خيار عرض تطبيقات النظام والمحذوفة جزئياً.",
                        "• Major Security & AI Integration Release (v20.0):\n"
                                + "  - Background Spy Detector: Audits silent/background Camera, Mic, Location, Clipboard & Contacts AppOps via Shizuku with 1-tap Ignore.\n"
                                + "  - Wi-Fi & DNS Hijack Guard: Probes active link, gateway, DNS servers & captive portals with 1-tap Quad9/Cloudflare DoT fix.\n"
                                + "  - Inline «Ask AI» Explain & Fix buttons inside APK Scanner, Spy Detector, and Wi-Fi Guard.\n"
                                + "  - Removed 50-app list caps (added Show All pagination) and added System Apps toggle."
                ));

        addChangelogRelease(activity, host,
                "v19.6  —  Build 56",
                UiKit.ACCENT_BLUE,
                Strings.t(ar,
                        "• تصميم جديد بالكامل لواجهة MSFVENOME AI (v19.6):\n"
                                + "  - شريط علوي نظيف (القائمة + الموديل والتوكنات + زر الأدوات) وقائمة جلسات منسدلة.\n"
                                + "  - بطاقة عمل حية أثناء التنفيذ توضح الخطوات والأمر الجاري مع زر إيقاف فوري.\n"
                                + "  - بطاقة موافقة برتقالية واضحة لأوامر Shizuku (موافقة / رفض) وتفاصيل قابلة للطي في الردود.\n"
                                + "  - نافذة الأدوات السفلية (الذاكرة، Shizuku، Auto Pool، Auto-Loop، توليد الصور) وشريط إدخال أحادي الصف (+).",
                        "• Clean Redesigned MSFVENOME AI Interface (v19.6):\n"
                                + "  - Minimal top header (Sessions menu, active model/tokens, Tools pill) with clean Sessions drawer.\n"
                                + "  - Live Working Progress card showing step checklist, active command box, and Stop button.\n"
                                + "  - Amber Command Approval card (Approve / Reject) for Shizuku commands and collapsible reply details.\n"
                                + "  - Dedicated Tools bottom sheet (Memory, Shizuku, Auto Pool, Auto-Loop, Image Gen) and single-row (+) composer."
                ));

        addChangelogRelease(activity, host,
                "v19.5  —  Build 55",
                UiKit.ACCENT_BLUE,
                Strings.t(ar,
                        "• إصلاح تجمّد التطبيق (ANR) وتسريع الإقلاع (v19.5):\n"
                                + "  - نقل تحميل قوائم الحجب (226k+ نطاق) إلى خيط خلفي غير حاجز (Non-blocking) لمنع تجمّد الشاشة الرئيسية.\n"
                                + "  - إزالة تهيئة RSA/Conscrypt المتزامنة من الخيط الرئيسي في BuiltInAdbManager.\n"
                                + "  - إيقاف مؤقت التحديث الحي (0.5s) تلقائياً عند الخروج من تبويب System لتخفيف استهلاك المعالج.",
                        "• ANR Fix & Fast Cold-Start Optimization (v19.5):\n"
                                + "  - Moved 226k+ FilterListManager domain loading off the main UI thread with instant cached rule counts.\n"
                                + "  - Removed blocking Conscrypt/RSA identity I/O from BuiltInAdbManager.get() on the UI thread.\n"
                                + "  - Paused the 0.5s System telemetry ticker when MainActivity is paused to prevent excessive CPU usage."
                ));

        addChangelogRelease(activity, host,
                "v19.4  —  Build 54",
                UiKit.ACCENT_BLUE,
                Strings.t(ar,
                        "• إصلاح بوابة المواقع (OSINT Launchpad v2 Pro Fixed) (v19.4):\n"
                                + "  - استبدال ملف البوابة المدمج بالنسخة المُصلحة (launchpad_v2_pro_fixed.html) وإصلاح خطأ JavaScript في كود الحركة.\n"
                                + "  - تحديث قاعدة أدوات OSINT المدمجة ومسح أي نسخة قديمة مُخزنة تلقائياً لضمان عمل البوابة دون أخطاء.",
                        "• OSINT Launchpad v2 Pro Portal Fix (v19.4):\n"
                                + "  - Updated built-in launchpad.html to launchpad_v2_pro_fixed.html, fixing the JS syntax error and refreshing the curated OSINT links.\n"
                                + "  - Auto-clears stale cached 491,158-byte primary_override.html on upgrade so the fixed Portal loads immediately."
                ));

        addChangelogRelease(activity, host,
                "v19.3  —  Build 53",
                UiKit.ACCENT_BLUE,
                Strings.t(ar,
                        "• ترقية أدوات Shield و System وإصلاح بوابة OSINT (v19.3):\n"
                                + "  - التأكد من بوابة OSINT Launchpad v2 Pro المدمجة (1,916 أداة) + إضافة زر استعادة فورية للبوابة المدمجة (/reset-primary) في Start Hub.\n"
                                + "  - ترقية فاحص الـ APK (ApkSecurityScanner): 67+ توقيع SDK تتبع + فحص الصلاحيات الخطرة (SMS/Mic/Cam/Location) + فحص مباشر عبر VirusTotal v3 + فحص جماعي سريع لكل التطبيقات.\n"
                                + "  - ترقية مدير التطبيقات (System App Manager): تنظيف كاش التطبيق + حذف عبر Shizuku (--user 0) + استخراج APK.",
                        "• Shield, System & OSINT Portal Upgrade (v19.3):\n"
                                + "  - Verified built-in OSINT Launchpad v2 Pro (1,916 tools) + added 1-tap Restore Built-in Launchpad (/reset-primary) in Start Hub.\n"
                                + "  - Upgraded APK Security Scanner: 67+ tracker SDKs, Dangerous Permissions audit (SMS/Mic/Cam/Location), inline VirusTotal v3 scan & Batch Audit All APKs.\n"
                                + "  - Upgraded System App Manager: per-app Clear Cache, Shizuku Uninstall (--user 0) & APK extraction."
                ));

        addChangelogRelease(activity, host,
                "v19.2  —  Build 52",
                UiKit.ACCENT_BLUE,
                Strings.t(ar,
                        "• دليل الصلاحيات وإعداد Shizuku عند أول تشغيل (v19.2):\n"
                                + "  - نافذة ترحيب تلقائية تشرح كل صلاحية يحتاجها التطبيق وما الذي يصل إليه ولماذا (الإشعارات، الموقع/الشبكة، البلوتوث، إحصائيات الاستخدام، VPN، البصمة والحزم).\n"
                                + "  - توضيح وجوب تثبيت Shizuku مع روابط التحميل المباشرة (GitHub & Google Play) وأزرار منح الصلاحيات بضغطة واحدة.",
                        "• First-Launch Permissions & Shizuku Guide (v19.2):\n"
                                + "  - Automatic onboarding dialog explaining every permission MSFVENOME needs, what it accesses, and why (Notifications, Location/Wi-Fi, Bluetooth, Usage Access, VPN, Biometric & Packages).\n"
                                + "  - Explains why Shizuku is required with direct download links (GitHub Releases & Google Play) and 1-tap grant buttons."
                ));

        addChangelogRelease(activity, host,
                "v19.1  —  Build 51",
                UiKit.ACCENT_BLUE,
                Strings.t(ar,
                        "• تحديث الأداء والسرعة الشامل (v19.1):\n"
                                + "  - إقلاع فوري للتطبيق عبر التحميل الكسول للواجهات (Lazy Tab Mounting) وتقليص زمن البداية وتأجيل مراقب الأذونات.\n"
                                + "  - إزالة لاق المتصفح (Portal / GeckoView): إيقاف تصيير التبويبات الخلفية تلقائياً (setActive) عند التبديل أو الخروج من المتصفح.\n"
                                + "  - تحديد معدل تحديث شريط التحميل وشارة الحظر (Throttle) ونقل حفظ الجلسة إلى خيط خلفي.\n"
                                + "  - شريط الاستخدام والموديل النشط في AI Studio + تنفيذ أوامر التطبيق عند الطلب فقط.",
                        "• MSFVENOME v19.1 Performance & Smoothness Update:\n"
                                + "  - Instant Cold Startup via Lazy Tab Mounting, reduced splash delay & deferred native watcher attach.\n"
                                + "  - Smoother GeckoView Portal: automatic background session pause (setActive) when switching tabs or sections.\n"
                                + "  - Throttled progress/badge UI updates & background session state persistence.\n"
                                + "  - AI Usage Bar, active model telemetry & on-demand app control."
                ));

        addChangelogRelease(activity, host,
                "v19.0  —  Build 50",
                UiKit.ACCENT_BLUE,
                Strings.t(ar,
                        "• تحديث Omni-Suite الشامل (v19.0):\n"
                                + "  - تصميم شاشات التطبيق في Figma + ترحيل شاشات Shield و Settings و OSINT و AI إلى Kotlin + Jetpack Compose (Material 3) بالكامل.\n"
                                + "  - كرة الذكاء الاصطناعي الزجاجية العائمة (Floating Glass AI Orb): تظهر فوق كل الشاشات وتتخصص تلقائياً حسب الواجهة المفتوحة (System / Shield / Portal / OSINT / Settings).\n"
                                + "  - وكيل Shizuku التلقائي (Auto-Loop Agent) مع سجل التفكير والعمل المباشر داخل الشات + جسر الأوامر الداخلية وربط VirusTotal لفحص الروابط والهاشات.\n"
                                + "  - محادثات متعددة + حفظ المحادثات + الذاكرة الدائمة (Keep Memory) + مجمع الموديلات التلقائي (Auto Pool) + تحليل وتوليد الصور والملفات.\n"
                                + "  - ربط الـ AI بجميع إعدادات التطبيق وصفحاته (`nav.*` + `settings.*`): تغيير الثيم واللغة وإعدادات الخصوصية والانتقال لأي تبويب أو نافذة بالاسم فقط.\n"
                                + "  - مراقبة النظام الحية كل 0.5 ثانية (RAM / Storage / CPU / GPU) + تفريغ الرام وتنظيف كاش التطبيقات + إصلاح تحديث الثيمات الفوري لكل شاشات Compose.",
                        "• MSFVENOME v19.0 Omni-Suite Upgrade:\n"
                                + "  - Figma design specs + full Jetpack Compose migration across System, Shield, OSINT, Settings & AI.\n"
                                + "  - Floating Glass AI Orb: draggable glassmorphic assistant that adapts to the active screen (System / Shield / Portal / OSINT / Settings).\n"
                                + "  - Shizuku Auto-Loop Agent with live thinking trace + Internal App Action Bridge & VirusTotal v3 scanning.\n"
                                + "  - Multi-Chat sessions, Export/Save Chat, Keep Memory, True Auto Model Pool & Multimodal Vision/Image Gen.\n"
                                + "  - Full AI Settings & Navigation Bridge (`nav.*` + `settings.*`): switch themes, language, privacy toggles & jump to any screen or dialog by name.\n"
                                + "  - 0.5s Live System Monitor (RAM/Storage/CPU/GPU) + Purge RAM & Fast Cache Clean + instant Compose live theme reactivity."
                ));

        addChangelogRelease(activity, host,
                "v18.0  —  Build 49",
                UiKit.ACCENT_BLUE,
                Strings.t(ar,
                        "• ترقية الواجهة إلى Kotlin 2.2 + Jetpack Compose (Material 3):\n"
                                + "  - لوحة النظام (System Dashboard) بتصميم Bento الاحترافي مع شريط تنقل سفلي عائم مصغّر.\n"
                                + "  - إضافة الشكل الخامس: الرمادي الكامل (Full Gray Stealth) + استوديو تغيير شكل التطبيق بالكامل من صورة.\n"
                                + "• محرك الذكاء الاصطناعي ومراقبة الصحة:\n"
                                + "  - نظام AI Failover ذكي (كشف 503 / 429 / انقطاع الاتصال والتبديل التلقائي مع حفظ السياق) + لوحة صحة المزودين.\n"
                                + "  - واجهة محادثة منظمة + قراءة صوتية TTS + وضع Local-Only واستثناء النطاقات.\n"
                                + "• أدوات احترافية جديدة وإصلاحات:\n"
                                + "  - لوحة الأوامر السريعة (Command Palette: Ctrl+Shift+P)، مساحات العمل (Workspaces)، والخط الزمني للأحداث الأمنية.\n"
                                + "  - إصلاح أدوات Shizuku لتغيير البطارية (cmd battery + dumpsys fallback) وإضافة أدوات 120Hz وPhantom Kill والوضع الداكن وتدقيق LocalPortalServer.",
                        "• Kotlin 2.2 + Jetpack Compose (Material 3) UI Upgrade:\n"
                                + "  - Bento Obsidian System Dashboard + compact Floating Pill Bottom Dock.\n"
                                + "  - Added 5th Design Preset: Full Gray Stealth + Full App Look from Photo.\n"
                                + "• AI Failover & Health Monitor Engine:\n"
                                + "  - Multi-provider failover (503/429/timeout detection, exponential backoff & context preservation) + Health Dashboard.\n"
                                + "  - Organized Chat UI, TTS, Local-Only mode & domain exclusions.\n"
                                + "• Pro Browser Systems & Shizuku Fixes:\n"
                                + "  - Global Command Palette (Ctrl+Shift+P), Workspaces, Security Event Timeline & LocalPortalServer audit.\n"
                                + "  - Fixed Shizuku Battery Spoofer (cmd battery + dumpsys fallback) + added 120Hz, Dark Mode, Phantom Kill & Grant Secure Settings."
                ));

        addChangelogRelease(activity, host,
                "v17.0  —  Build 48",
                UiKit.ACCENT_BLUE,
                Strings.t(ar,
                        "• ترقية شاملة للمتصفح والواجهة (v17.0 Roadmap):\n"
                                + "  - شريط العنوان: حالة أمان الموقع، إيقاف/إعادة تحميل، البحث الصوتي (Voice)، ماسح QR، واقتراحات الإكمال التلقائي.\n"
                                + "  - صفحة البداية (Start Hub): زرته مؤخراً، الإشارات المرجعية، التبويبات المفتوحة، والروابط القابلة للتخصيص.\n"
                                + "  - وضع القراءة (Reader Mode + TTS + حفظ أوفلاين)، مدير التنزيلات، مدير الإشارات المرجعية، ومدير أذونات المواقع (كاميرا/مايك/موقع/إشعارات).\n"
                                + "  - لوحة الإعدادات السريعة + لوحة الخصوصية الحية بإحصائيات حقيقية + مساعد الذكاء الاصطناعي متعدد النماذج (AI Hub).\n"
                                + "  - إدارة التبويبات: تبويبات خاصة، استعادة المغلقة، السبات الذكي (Sleeping Tabs)، وتعيين كمتصفح افتراضي (RoleManager).",
                        "• Major v17.0 Browser & UX Upgrade:\n"
                                + "  - Address Bar: Site security badge, Stop/Reload, Voice Search, QR Scanner & live Autocomplete.\n"
                                + "  - Start Hub: Recently Visited, Bookmarks, Open Tabs & Custom Shortcuts.\n"
                                + "  - Reader Mode (+ TTS & offline save), Download Center, Bookmark Manager & Website Permission Manager.\n"
                                + "  - Quick Settings Panel, Real-Time Privacy Dashboard & Multi-Model AI Assistant (with user consent).\n"
                                + "  - Private Tabs, Restore Closed Tabs, Sleeping Tabs & 1-tap Default Browser role."
                ));

        addChangelogRelease(activity, host,
                "v16.1  —  Build 46",
                UiKit.ACCENT_BLUE,
                Strings.t(ar,
                        "• زر Home في المتصفح + فتح الهوم عند دخول المتصفح مع عرض التبويبات المفتوحة كمربعات طولية كبيرة وإمكانية إضافة مواقع بـ (+).\n"
                                + "• درع المتصفح يعرض حالة الموقع الحالي فقط (Standard / Strict / OFF) + عدد المحظورات + خيار (Forget me when I close).\n"
                                + "• إضافة السجل (History) وكل إعدادات الحماية الكاملة في قائمة ⋮ + بطاقات تبويبات طولية كبيرة + بقاء التطبيق مفتوحاً في الخلفية.",
                        "• Added Browser Home button + Start Hub landing with large vertical open-tab cards & (+ Add Site).\n"
                                + "• Site Shield popup now shows current site status (Standard/Strict/OFF), blocked count & Forget Me When I Close.\n"
                                + "• Added History & full protection controls to ⋮ menu + tall preview tab cards + moveTaskToBack persistence."
                ));

        addChangelogRelease(activity, host,
                "v16.0  —  Build 45",
                UiKit.ACCENT_BLUE,
                Strings.t(ar,
                        "• إزالة الشريط العلوي بالكامل لتوسيع الشاشة + تصغير الشريط السفلي ودمج الإعدادات واللغة والإضافات في تبويب (Settings).\n"
                                + "• تسجيل التطبيق كمتصفح افتراضي كامل للنظام (http/https) مع استقبال الروابط الخارجية ودعم ملء الشاشة للفيديو.\n"
                                + "• قائمة ⋮ عمودية قابلة للتمديد (Accordion) في المتصفح: Settings، Fullscreen، Desktop Mode، PAGE & PORTAL TOOLS، NETWORK & IDENTITY، PROTECTION.\n"
                                + "• استعادة شعار البنت الأصلي لتطبيق MSFVENOME.",
                        "• Removed top bar completely, slimmed bottom bar, and merged Vault, Language & Plugins into Settings tab.\n"
                                + "• Registered MSFVENOME as full System Default Browser (http/https intent-filter + onNewIntent + fullscreen video).\n"
                                + "• Added vertical expandable ⋮ Browser Menu (Settings, Fullscreen, Desktop Mode, Page/Network/Protection accordions).\n"
                                + "• Restored original girl logo."
                ));

        addChangelogRelease(activity, host,
                "v15.6  —  Build 44",
                UiKit.ACCENT_BLUE,
                Strings.t(ar,
                        "• إضافة الشكل الرابع الجديد: Violet Neon (خلفية ليلية بنفسجية متدرجة بدون خطوط فاصلة، بطاقات وأزرار نيون متوهجة).\n"
                                + "• تحديث شاشة بداية البورتل (Start Hub) بالتصميم الجديد + توسيع شاشة المتصفح تلقائياً عند فتح المواقع.\n"
                                + "• تحديث شعار وأيقونة التطبيق إلى تصميم 2D Stylized.",
                        "• Added 4th Design Preset: Violet Neon (seamless midnight violet gradient, glowing cards & no divider lines).\n"
                                + "• Upgraded Portal Start Hub UI + auto-expanded browser viewport on external sites.\n"
                                + "• Updated app logo & launcher icon to 2D Stylized illustration."
                ));

        addChangelogRelease(activity, host,
                "v15.5  —  Build 43",
                UiKit.ACCENT_BLUE,
                Strings.t(ar,
                        "• حصر التصاميم في الإعدادات إلى الأشكال الرئيسية + Custom وإصلاح ألوان الأيقونات والأشرطة.",
                        "• Streamlined Settings designs + Custom and fixed icon/bar tinting across themes."
                ));

        addChangelogRelease(activity, host,
                "v15.4  —  Build 42",
                UiKit.ACCENT_BLUE,
                Strings.t(ar,
                        "• إضافة التصاميم الثلاثة الكاملة في الإعدادات: Cyber Command Center، Botanical Privacy Dashboard، وGlass Horizon (بخلفية Gradient وبطاقات زجاجية).\n"
                                + "• تصغير وتنظيف الشريط العلوي (إبقاء VPN وPlugins والإعدادات واللغة فقط ونقل التفاصيل إلى About) + زر ⚡ Optimize في الإعدادات.\n"
                                + "• إغلاق تسرب IPv6 DNS في VPN الدرع ومزامنة القوائم تلقائياً عند التفعيل.",
                        "• Added 3 full Vision Designs in Settings: Cyber Command Center, Botanical Privacy Dashboard & Glass Horizon.\n"
                                + "• Slimmed top bar (VPN, Plugins, Settings, Lang only) + ⚡ Optimize button in Settings.\n"
                                + "• Fixed IPv6 DNS leak in Shield VPN & auto-sync on toggle."
                ));

        addChangelogRelease(activity, host,
                "v15.3  —  Build 41",
                UiKit.ACCENT_BLUE,
                Strings.t(ar,
                        "• نقل زر تشغيل VPN الدرع وحواجب الـ VPN للأعلى بضغطة واحدة وإصلاح حظر النطاقات داخل المتصفح والهاتف.",
                        "• Moved 1-tap Shield VPN & Blocklists to the top row and fixed browser/device-wide domain blocking."
                ));

        addChangelogRelease(activity, host,
                "v15.2  —  Build 40",
                UiKit.ACCENT_BLUE,
                Strings.t(ar,
                        "• ترقية VPN الدرع في قسم Shield مع 30+ قائمة حجب قابلة للتفعيل/الإلغاء الفردي (URLhaus، PhishTank، Malware Domain List، عائلة HaGeZi الكاملة حتى Ultimate، عائلة StevenBlack، عائلة AdGuard، EasyList، EasyPrivacy، Peter Lowe، HostsVN، ABPVN، OISD، 1Hosts، GoodbyeAds، Phishing Army، ThreatFox).\n"
                                + "• بلاطة اختصار سريعة جديدة للـ VPN (MSF Shield VPN) في لوحة الهاتف السريعة للتشغيل والإطفاء بدون فتح التطبيق.\n"
                                + "• تطوير بلاطة MSFVENOME DNS لتبديل خوادم DNS بالترتيب من الأسفل للأعلى عند كل ضغطة مع عرض الوضع النشط فوراً.",
                        "• Upgraded Shield VPN with 30+ individually toggleable blocklists (URLhaus, PhishTank, Malware Domain List, full HaGeZi suite, StevenBlack, AdGuard, EasyList, EasyPrivacy, Peter Lowe, HostsVN, ABPVN, OISD, 1Hosts, GoodbyeAds, Phishing Army, ThreatFox).\n"
                                + "• Added MSF Shield VPN Quick Settings Tile for 1-tap toggle from phone shade.\n"
                                + "• Upgraded MSFVENOME DNS Quick Tile to cycle bottom-to-top on every tap and announce active DNS."
                ));

        addChangelogRelease(activity, host,
                "v15.1  —  Build 39",
                UiKit.ACCENT_BLUE,
                Strings.t(ar,
                        "• استوديو التخطيط والمعمارية الكامل في الإعدادات (5 أشكال جاهزة: Bento Modular، Floating Zen، Nothing OS Matrix، Arc Browser-First، Material 3 Expressive + وضع Custom حر).\n"
                                + "• تغيير فعلي لمكان شريط التنقل (أسفل / أعلى / كبسولة عائمة)، أعمدة الأدوات (1 / 2 / 3)، شريط المتصفح، إظهار/إخفاء المكونات، تبويب البداية، وتحديث أيقونة التطبيق.\n"
                                + "• فصل زر Plugins العلوي ليفتح متجر القسم الحالي وحده فقط.",
                        "• Full Architecture & Layout Studio in Settings (5 presets: Bento Modular, Floating Zen, Nothing OS Matrix, Arc Browser-First, Material 3 Expressive + Custom).\n"
                                + "• Real structural switching: Nav position (Bottom/Top/Floating), Grid columns (1/2/3), Browser bar position, component visibility, start tab & new app icon.\n"
                                + "• Exclusive per-section Plugins button."
                ));

        addChangelogRelease(activity, host,
                "v15.0  —  Build 38",
                UiKit.ACCENT_BLUE,
                Strings.t(ar,
                        "• إضافة استوديو المظهر (10 ثيمات: Liquid Glass، Frosted Glass، Material You، Solid Carbon، Minimal Light...) مع المعاينة الحية والوضع الصافي.\n"
                                + "• ربط متجر المتصفح بمتجر موزيلا الحي (Mozilla AMO API) مع التثبيت التلقائي لروابط .xpi، وربط الدرع بفهرس FilterLists العالمي.",
                        "• Added 10 UI Themes (Liquid Glass, Frosted Glass, Material You, Solid Carbon, Minimal Light) with Live Preview & Clean Mode.\n"
                                + "• Live Mozilla AMO Add-ons Store + auto .xpi interception & live FilterLists.com directory."
                ));

        addChangelogRelease(activity, host,
                "v14.4  —  Build 37",
                UiKit.ACCENT_BLUE,
                Strings.t(ar,
                        "• إطلاق نظام الـ Workshop (متاجر إضافات لـ System وShield وOSINT وBrowser) مع التحكم الكامل بالمصادر الخارجية والخاصة وفحص SHA-256.",
                        "• Introduced modular Workshop stores for System, Shield, OSINT & Browser with controllable private/external JSON repos & SHA-256 verification."
                ));

        addChangelogRelease(activity, host,
                "v14.3  —  Build 35",
                UiKit.ACCENT_BLUE,
                Strings.t(ar,
                        "• إضافة صفحة تشخيص وإصلاح أخطاء تحميل المواقع (onLoadError) بأزرار إصلاح فوري (تعطيل البروكسي/DoH أو Raw Mode).\n"
                                + "• دمج روابط expp الـ 1,347 داخل الفئات الـ 31 الأصلية في launchpad.html (1,863 رابطاً بدون تكرار).",
                        "• Added interactive browser load-error diagnostics & 1-tap network recovery page (msf://recover).\n"
                                + "• Merged 1,347 expp OSINT links into the original 31 Launchpad categories (1,863 total)."
                ));

        addChangelogRelease(activity, host,
                "v14.2  —  Build 34",
                UiKit.ACCENT_BLUE,
                Strings.t(ar,
                        "• توسيع بوابة المواقع المدمجة (launchpad.html) بإضافة 1,347 رابط OSINT فريد مستخرج من تطبيقَي OSINT Tools v1.3.6 & v2.0.2 (موزعة على 6 فئات جديدة: تهديدات، نطاقات وشبكات، أشخاص، خرائط، بحث، وأدوات متنوعة).\n"
                                + "• إجمالي الروابط داخل البوابة الآن: 1,916 رابط OSINT في 37 فئة بدون تكرار.",
                        "• Expanded built-in Portal Launchpad (launchpad.html) with 1,347 unique OSINT links merged from OSINT Tools v1.3.6 & v2.0.2 across 6 new categories (Threat, Domains, People, Geo, Search, General).\n"
                                + "• Total deduplicated OSINT directory inside Portal: 1,916 tools across 37 categories."
                ));

        addChangelogRelease(activity, host,
                "v14.1  —  Build 33",
                UiKit.ACCENT_BLUE,
                Strings.t(ar,
                        "• ترقية بوابة المواقع المدمجة (launchpad.html) إلى النسخة المطوّرة v2 Pro:\n"
                                + "  - إضافة 12 أداة OSINT جديدة منتقاة عبر الذكاء الاصطناعي (DNSlytics, CertSpotter, LeakIX, Criminal IP, BGP.tools, ThreatMiner, Maltiverse, Feodo Tracker, OpenPhish, PhishTank, Sourcegraph, DualMaps) مع الحفاظ على كامل الروابط السابقة (516 رابطاً).\n"
                                + "  - أدوات مدمجة في البوابة: استطلاع OSINT مباشر (🛰️ DoH + Geo/ASN + RDAP)، ومستخرج IOCs وفك التشفير (🧪)، وتصدير تقرير التحقيق (.md)، والعرض المضغوط.",
                        "• Upgraded built-in Portal Launchpad (launchpad.html) to v2 Pro:\n"
                                + "  - Added 12 AI-curated OSINT tools (DNSlytics, CertSpotter, LeakIX, Criminal IP, BGP.tools, ThreatMiner, Maltiverse, Feodo Tracker, OpenPhish, PhishTank, Sourcegraph, DualMaps) while keeping all 504 original links intact (516 total).\n"
                                + "  - Built-in Live OSINT Recon (🛰️), Offline IOC Extractor & Decoder (🧪), Case Markdown Export (.md) & Compact Density mode."
                ));

        addChangelogRelease(activity, host,
                "v14.0  —  Build 32",
                UiKit.ACCENT_BLUE,
                Strings.t(ar,
                        "• توسيع شاشة المتصفح بنسبة ~40% (Slim Single-Row Omnibar): دمج شريط الأدوات في صف واحد رشيق مع إخفاء الأشرطة الزائدة افتراضياً.\n"
                                + "• زر الدرع البارز فوق المتصفح (Shield Hub): أيقونة درع تفاعلية يتغير لونها حسب الحماية وتفتح جميع أدوات الخصوصية والحجب و VPN و Spoof في مكان واحد (والضغط المطوّل يبدّل الحماية فوراً).\n"
                                + "• محوّل التبويبات المنبثق (Tab Switcher Modal): عرض عدد التبويبات، إضافة تبويب عادي أو Sandbox، أو إغلاق الكل بدون استهلاك مساحة دائمة.\n"
                                + "• وضع ملء الشاشة الكامل (Immersive Focus Mode): يخفي شريط التطبيق العلوي والسفلي أثناء التصفح مع زر عائم أنيق للدرع/الخروج.",
                        "• ~40% Larger Browser Viewport (Slim Single-Row Omnibar): merged stacked browser bars into one sleek top bar.\n"
                                + "• Prominent Shield Hub Icon above browser: color-coded live shield status opening all privacy, 55k shield, VPN, Spoof & Vault controls (long-press toggles protection).\n"
                                + "• Pop-up Tab Switcher Modal (`[N]` pill): switch, close, or open Normal/Sandbox tabs without a permanent tab strip.\n"
                                + "• True Immersive Focus Mode: hides app header & bottom navigation while browsing, with a floating Shield/Exit pill."
                ));

        addChangelogRelease(activity, host,
                "v13.0  —  Build 31",
                UiKit.ACCENT_BLUE,
                Strings.t(ar,
                        "• فحص المسار المزدوج لشهادات TLS (Dual-Path Attestation) داخل تبويب OSINT: مقارنة بصمة SPKI بين Wi-Fi وبيانات الهاتف لكشف هجمات MITM.\n"
                                + "• كاشف شذوذ الـ DNS داخل الـ VPN المحلي: رصد أنفاق DNS (DNS_TUNNEL بالإنتروبيا وطول الاسم) و DNS Rebinding.\n"
                                + "• خزنة رموز التحقق 2FA / TOTP مشفّرة بالكامل (RFC 6238 + AES-256-GCM) داخل تبويب الخزنة.",
                        "• Dual-Path TLS Attestation inside OSINT tab: compares live X.509 SPKI pins over Wi-Fi vs Cellular to expose MITM/proxies.\n"
                                + "• DNS Anomaly Detector in LocalDnsVpnService: flags DNS_TUNNEL (entropy/label-length) & DNS REBINDING.\n"
                                + "• Encrypted offline 2FA / TOTP Authenticator Vault (RFC 6238 + AndroidKeyStore AES-256-GCM) inside Vault."
                ));

        addChangelogRelease(activity, host,
                "v12.0  —  Build 30",
                UiKit.ACCENT_BLUE,
                Strings.t(ar,
                        "• واجهة OSINT مستقلة كلياً في الشريط السفلي (بدون الحاجة لفتح البورتل): استعلام DoH DNS و Geo/ASN و RDAP WHOIS وشهادة TLS + SPKI Pinning واكتشاف النطاقات الفرعية crt.sh ومستخرج IOCs الآلي وفحص VirusTotal ومختبر الملفات الجنائي وسجل Dossiers.\n"
                                + "• حاويات المتصفح المعزولة v2: إنشاء حاويات مخصصة وتدمير بيانات أي حاوية بنقرة واحدة (contextId + StorageController).\n"
                                + "• جدار VPN الذكي v2: تمرير مشفّر عبر DoH 1.1.1.1 داخل النفق، تصنيف تهديدات الدومينات (Tracker/Telemetry/Ad)، وحظر/سماح مخصص بنقرة.\n"
                                + "• رادار Evil-Twin Wi-Fi و BLE Trackers: كشف شبكات Wi-Fi المزيفة وأجهزة التتبع القريبة (AirTag / SmartTag / Tile).\n"
                                + "• محرك الأتمتة الأمنية (Playbooks): قواعد تلقائية عند Wi-Fi عام أو أذونات كاميرا/مايك مريبة + أوضاع Travel و Max Ghost.\n"
                                + "• قفص العزل (App Sandbox / Freeze) ونسخ احتياطي مشفر Zero-Knowledge (.msfbak بـ PBKDF2 120k + AES-256-GCM).",
                        "• Standalone Top-Level OSINT Command Center Tab (zero WebPortal required): DoH DNS, Geo/ASN, RDAP/WHOIS, Live TLS X.509 Cert + SPKI Pin, crt.sh Subdomains, Offline IOC Extractor, VirusTotal & File Forensics.\n"
                                + "• Multi-Container Profiles v2: Custom containers & 1-tap isolated storage nuke.\n"
                                + "• Local VPN Firewall v2: Protected DoH 1.1.1.1 upstream, live tracker tagging & per-domain Block/Allow actions.\n"
                                + "• Wireless Evil-Twin Wi-Fi & BLE Tracker-Tag Radar (AirTag / SmartTag / Tile).\n"
                                + "• Automated Security Playbooks & Triggers + Shizuku Strict App Cage / Freeze + Portable Zero-Knowledge .msfbak Vault Backup (PBKDF2 120k + AES-256-GCM)."
                ));

        addChangelogRelease(activity, host,
                "v11.1  —  Build 29",
                UiKit.ACCENT_BLUE,
                Strings.t(ar,
                        "• ربط مباشر مع VirusTotal API v3 عبر مفتاحك الخاص (مشفّر بـ AES-256-GCM):\n"
                                + "  - فحص التهديدات (Threat Intel): فحص الروابط والنطاقات والـ IP و SHA-256 ضد +70 محرك VirusTotal.\n"
                                + "  - المختبر الجنائي للملفات (Forensic File Lab) و OSINT: فحص بصمة أي ملف أو رفعه (<32MB) مباشرة لـ VirusTotal.\n"
                                + "  - فاحص الـ APK (Exodus Offline): فحص SHA-256 التطبيق على VirusTotal + MalwareBazaar بضغطة واحدة.",
                        "• Full VirusTotal API v3 integration powered by your encrypted (AES-256-GCM) API Key:\n"
                                + "  - Threat Intel Scanner: 70+ AV engine lookups for URLs (auto-submits new URLs), Domains, IPs & SHA-256.\n"
                                + "  - OSINT & Forensic File Lab: Query domain/IP reputation and check/upload (<32MB) analyzed files to VT.\n"
                                + "  - APK Security Scanner: 1-tap APK SHA-256 check across VirusTotal & MalwareBazaar."
                ));

        addChangelogRelease(activity, host,
                "v11.0  —  Build 28",
                UiKit.ACCENT_BLUE,
                Strings.t(ar,
                        "• تشغيل Shizuku وتصحيح اللاسلكي ذاتياً (Auto-Start): تفعيل Wireless Debugging تلقائياً وتشغيل Shizuku المدمج والخارجي من داخل MSFVENOME بدون الحاجة لفتح تطبيق Shizuku.\n"
                                + "• مختبر هندسة النظام المتقدم (Deep System Lab): فحص صحة البطارية Battery HAL والحرارة، صيانة UFS FSTRIM وتسريع ART، تحكم تردد الشاشة 60/90/120Hz، ورصد WakeLocks وإلغاء قتل العمليات الشبحية.\n"
                                + "• تعميم تزييف الهوية على الهاتف كله (TZ + Mock GPS عبر Shizuku) وتصدير Userscript .user.js للمتصفحات الأخرى من داخل استوديو البصمات.",
                        "• Self-Starting Shizuku & Wireless Debug: Auto-enables adb_wifi_enabled & boots Built-in/External Shizuku straight from MSFVENOME without opening Shizuku app.\n"
                                + "• Deep System Engineering Lab: Native Battery HAL & Thermal/CPU monitor, UFS Flash FSTRIM & ART bytecode turbo, Display 60/90/120Hz & Animations, WakeLocks & Phantom Process Limit unlocker.\n"
                                + "• Phone-Wide Spoof (OS Timezone + Mock GPS via Shizuku) & 1-tap .user.js Userscript exporter inside Fingerprint Spoof Studio."
                ));

        addChangelogRelease(activity, host,
                "v10.1  —  Build 27",
                UiKit.ACCENT_BLUE,
                Strings.t(ar,
                        "• قسم استوديو البصمات المستقل (Fingerprint Spoof Studio): 12 شخصية كاملة متطابقة في كل طبقاتها (User-Agent + النظام + حزمة الخطوط + التايم زون + GPS + اللغة + كرت الشاشة WebGL + الأبعاد).\n"
                                + "• زر الخلط المتطابق الذكي (Coherent Shuffle) الذي يغيّر الهوية والمنطقة وبذور التتبع عشوائياً بدون أي تناقض بين النظام والفونتس، مع زر خلط شامل ومدقق توافق فوري.",
                        "• Dedicated Fingerprint Spoof Studio: 12 zero-mismatch coherent personas synchronizing OS, User-Agent, Font Pack, Timezone, GPS, Language, WebGL GPU, & Screen.\n"
                                + "• Smart Coherent Shuffle (mixes matched hardware + region + Canvas/Audio noise seed with zero OS/Font contradiction) + Layer Mixer & CreepJS tester."
                ));

        addChangelogRelease(activity, host,
                "v10.0  —  Build 26",
                UiKit.ACCENT_BLUE,
                Strings.t(ar,
                        "• محرك ShizuWall (جدار حماية بدون VPN): حظر الإنترنت عن أي تطبيق عبر نظام OEM_DENY_3 و netpolicy ليبقى منفذ VPN حراً لـ WARP أو WireGuard + عزل تلقائي عند تنبيه Watchdog.\n"
                                + "• مدقق التسربات وفاحص SSL/TLS: التزام DoH Strict (TRR_MODE_ONLY)، فحص تسرب IP/DNS/WebRTC/CA، وقراءة سلسلة الشهادات وبصمة SHA-256 Pin.\n"
                                + "• مختبر OSINT الأصلي والملفات الجنائي: استعلام DNS/ASN/Geo/Headers أوفلاين + فحص البصمة السداسية Magic Bytes والانتروبي و SHA-256 لأي ملف.\n"
                                + "• مولد الهويات المعزولة (Sandbox ID): توليد إيميل مؤقت + يوزرنيم + كلمة سر AES-256 وفتح تبويب Container معزول وتعبئته تلقائياً.\n"
                                + "• اختصار الطوارئ في شريط النظام (MSF Panic Wipe Tile) لمسح الحافظة والجلسة فوراً من أي مكان.",
                        "• ShizuWall No-VPN Firewall: Per-app network kill-switch via OEM_DENY_3 & netpolicy over Shizuku (keeps VPN slot free for WARP/WireGuard + Watchdog auto-isolate).\n"
                                + "• TLS Leak Auditor & SSL Inspector: Strict DoH-only TRR_MODE_ONLY, IP/DNS/WebRTC/User-CA leak probe, cipher suite & SHA-256 SPKI Pin inspection.\n"
                                + "• Native OSINT & Forensic File Lab: Instant DoH DNS/IP/ASN/Headers recon + Magic-Bytes extension spoofing detector, Shannon Entropy & SHA-256/MD5.\n"
                                + "• Sandbox Identity & Burner Signup: Generate throwaway alias email + AES-256 SecureRandom password, save, & launch isolated container tab.\n"
                                + "• Android System Quick Settings Tile (MSF Panic Wipe) for 1-tap instant clipboard/session wipe."
                ));

        addChangelogRelease(activity, host,
                "v9.1  —  Build 24-25",
                UiKit.ACCENT_BLUE,
                Strings.t(ar,
                        "• مركز إعدادات التطبيق وسجل التحديثات و«حول التطبيق» بتصميم منظم.\n"
                                + "• مقياس قوة الأمان الحي (Security Posture Score 0-100) مع تقرير تشخيص للنسخ بضغطة زر.\n"
                                + "• درع روابط التصيد والنطاقات المقلدة (IDN Punycode xn-- & HTTP Login Alert) داخل المتصفح.\n"
                                + "• نافذة تلقائية ذكية لعرض الجديد فور أي تحديث قادم مع خيار التحكم من الإعدادات.",
                        "• Dedicated App Settings, What's New Changelog & About Diagnostics center.\n"
                                + "• Live Security Posture Score (0-100) + 1-tap Diagnostic Snapshot copy.\n"
                                + "• Anti-Phishing IDN Punycode (xn--) lookalike & insecure HTTP URL warning guard.\n"
                                + "• Automatic update-aware What's New briefing (toggleable in Settings)."
                ));

        addChangelogRelease(activity, host,
                "v9.0  —  Build 23",
                UiKit.ACCENT_BLUE,
                Strings.t(ar,
                        "• مولد كلمات مرور عشوائية بـ SecureRandom مع الحفظ التلقائي وتعبئة الصفحات (AES-256-GCM).\n"
                                + "• خزنة الكوكيز المشفرة (Cookie Locker): احفظ جلسة الموقع مشفرة وامسحها تماماً من الموقع.\n"
                                + "• استعادة آخر تبويبات متصفح وآخر قسم عند إعادة فتح التطبيق (في الوضع اليومي).\n"
                                + "• استوديو المظهر المخصص (M3 Tonal / AMOLED Black / Obsidian Glass + خلفية مخصصة).\n"
                                + "• Mini DevTools (ترويسات HTTP + DOM + قواعد لكل موقع) وتوجيه بروكسي SOCKS5 / Tor.\n"
                                + "• ماسح EXIF للصور وممزق الملفات 3-Pass + فاحص الشبكة LAN /24 + Watchdog Auto-Freeze.",
                        "• Cryptographic Random Password Generator + auto-save & in-page autofill (AES-256-GCM).\n"
                                + "• Encrypted Cookie Locker: stash site cookies & wipe live browser trace completely.\n"
                                + "• Persistent app section + open browser tabs restoration across restarts.\n"
                                + "• Custom UI Theme Studio (Material 3 / AMOLED / Obsidian Glass + Wallpaper picker).\n"
                                + "• Mini DevTools (HTTP Headers, DOM, Per-Site Rules & SOCKS5 / Tor Proxy Router).\n"
                                + "• Image EXIF/GPS Wiper, 3-Pass File Shredder, LAN /24 Scanner & Watchdog Auto-Freeze."
                ));

        addChangelogRelease(activity, host,
                "v8.0  —  Build 22",
                UiKit.ACCENT_PURPLE,
                Strings.t(ar,
                        "• تصميم Material 3 Tonal Expressive الاحترافي مع أشرطة شرائح وإزالة الإيموجي بالكامل.\n"
                                + "• أدوات Shizuku Pro: مزيل تطبيقات النظام (Canta)، مثبت Split APKs، ومنظف الكاش والأيتام.\n"
                                + "• فاحص متتبعات الـ APK أوفلاين (Exodus DEX Scanner) وراصد DNS Firewall + PCAP.",
                        "• Material 3 Tonal Expressive dark UI with vector iconography & zero-emoji polish.\n"
                                + "• Pro Shizuku Toolkit: System Debloater, Split APK Installer, Cache & Orphan Cleaner.\n"
                                + "• Offline APK Tracker & Manifest Scanner + Local DNS Firewall & PCAP Capture."
                ));

        addChangelogRelease(activity, host,
                "v7.x  —  GeckoView 162 & Shizuku Core",
                UiKit.TEXT_SUB,
                Strings.t(ar,
                        "• محرك Firefox GeckoView 162 مع إضافة msf_shield (55k قائمة حجب + بصمة Canvas/WebGL/Audio).\n"
                                + "• إصلاح تحقق Cloudflare Turnstile (CF Fix) + وضع التصفح العادي (Raw) + إصلاح زر موافق VPN.\n"
                                + "• لوحة Shizuku المدمجة بالوايرلس + مراقب الأذونات الحي (AppOps Timeline) + تصدير JSON.",
                        "• Mozilla GeckoView 162 + msf_shield 55k filter lists & native prototype anti-fingerprinting.\n"
                                + "• Cloudflare Challenge Fix (CF Fix), Vanilla Raw Mode & Auto-Fix VPN OK Dialog.\n"
                                + "• Built-in Wireless ADB Shizuku Controller & Live Permission Monitor Timeline."
                ));
    }

    private static void buildAboutTab(Activity activity, ShizukuHelper shizuku, LinearLayout host, boolean ar) {
        String vName = getVersionName(activity);
        long vCode = getVersionCode(activity);

        // Hero identity card
        LinearLayout hero = UiKit.makeCard(activity, 16, 14);
        LinearLayout top = new LinearLayout(activity);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        ImageView av = new ImageView(activity);
        Bitmap customAv = AppBrandingManager.loadCustomAvatar(activity);
        if (customAv != null) av.setImageBitmap(customAv);
        else av.setImageResource(R.drawable.ic_app_photo);
        av.setScaleType(ImageView.ScaleType.CENTER_CROP);
        GradientDrawable avBg = new GradientDrawable();
        avBg.setColor(UiKit.BG_CARD_ALT);
        avBg.setCornerRadius(UiKit.dp(activity, 18));
        avBg.setStroke(UiKit.dp(activity, 2), UiKit.ACCENT_BLUE);
        av.setBackground(avBg);
        av.setClipToOutline(true);
        LinearLayout.LayoutParams avLp = new LinearLayout.LayoutParams(UiKit.dp(activity, 56), UiKit.dp(activity, 56));
        avLp.setMarginEnd(UiKit.dp(activity, 12));
        top.addView(av, avLp);

        LinearLayout info = new LinearLayout(activity);
        info.setOrientation(LinearLayout.VERTICAL);
        TextView nameTv = new TextView(activity);
        nameTv.setText(AppBrandingManager.getDisplayName(activity));
        nameTv.setTextColor(UiKit.TEXT_MAIN);
        nameTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        nameTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        info.addView(nameTv);

        TextView verTv = new TextView(activity);
        verTv.setText("v" + vName + "  (versionCode " + vCode + ")  |  " + activity.getPackageName());
        verTv.setTextColor(UiKit.ACCENT_GREEN);
        verTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        verTv.setTypeface(Typeface.MONOSPACE);
        info.addView(verTv);

        TextView tagTv = new TextView(activity);
        tagTv.setText(Strings.t(ar, "منصة خصوصية وأمان وتحكم متقدم بالنظام بدون روت",
                "Rootless Privacy Browser, AES-256 Vault & System Telemetry Suite"));
        tagTv.setTextColor(UiKit.TEXT_SUB);
        tagTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        info.addView(tagTv);

        top.addView(info);
        hero.addView(top);

        TextView overviewTv = new TextView(activity);
        overviewTv.setText(Strings.t(ar,
                "MSFVENOME هو منصة أمنية وخصوصية وهندسة نظام شاملة لهواتف Android تعمل بدون صلاحيات Root، عبر الدمج بين محرك Firefox GeckoView 162 المخصّص، وخزنة تشفير عتادية AES-256-GCM، ومراقب حزم وشبكة محلي، وتحكم عميق بالنظام عبر Shizuku ADB (uid=2000).",
                "MSFVENOME is a comprehensive rootless Android privacy, browser hardening, OSINT, and system-engineering suite combining a custom Mozilla GeckoView 162 engine, hardware-backed AES-256-GCM encrypted vaults, local PCAP/DNS firewalling, and Shizuku ADB (uid=2000) deep OS control."));
        overviewTv.setTextColor(UiKit.TEXT_MAIN);
        overviewTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        overviewTv.setLineSpacing(UiKit.dp(activity, 3), 1f);
        overviewTv.setPadding(0, UiKit.dp(activity, 10), 0, 0);
        hero.addView(overviewTv);
        host.addView(hero);

        // Detailed Module & Pillar Encyclopedia Card
        LinearLayout descCard = UiKit.makeCard(activity, 14, 13);
        TextView dh = new TextView(activity);
        dh.setText(Strings.t(ar, "وصف أقسام التطبيق ومكوناته بالتفصيل", "COMPLETE PLATFORM CAPABILITIES"));
        dh.setTextColor(UiKit.ACCENT_PURPLE);
        dh.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        dh.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        dh.setPadding(0, 0, 0, UiKit.dp(activity, 8));
        descCard.addView(dh);

        addAboutBlock(activity, descCard,
                Strings.t(ar, "0. واجهة v18.0 الحديثة (Jetpack Compose & AI)", "0. v18.0 Jetpack Compose, AI Failover & Pro Systems"),
                Strings.t(ar,
                        "• واجهة Kotlin + Jetpack Compose (Material 3): تصميم Bento الاحترافي للوحة النظام، الشريط السفلي العائم المصغر، وثيم الرمادي الكامل (Full Gray) ضمن 5 تصاميم رئيسية.\n"
                                + "• محرك الذكاء الاصطناعي (AI Failover & Health): شات منظّم يدعم التبديل التلقائي عند أخطاء 503/429، مراقبة صحة وزمن استجابة المزودين، والقراءة الصوتية.\n"
                                + "• لوحة الأوامر السريعة (Ctrl+Shift+P)، مساحات العمل (Workspaces)، والخط الزمني للأحداث الأمنية، مع إصلاح أدوات Shizuku للبطارية والنظام.",
                        "• Kotlin + Jetpack Compose (Material 3): Bento Obsidian System Dashboard, compact Floating Pill Dock, and 5th Full Gray Stealth theme.\n"
                                + "• AI Failover & Health Monitor: Organized multi-turn chat with automatic 503/429 failover, latency/HTTP health dashboard & TTS.\n"
                                + "• Command Palette (Ctrl+Shift+P), Workspaces, Security Event Timeline & upgraded Shizuku Battery/System controls."));

        addAboutBlock(activity, descCard,
                Strings.t(ar, "1. قسم الحماية والفحص الجنائي (Shield)", "1. Shield & Forensics Dashboard"),
                Strings.t(ar,
                        "• درع التصفح 55k: حجب المتتبعات والإعلانات، تنظيف معاملات التتبع (fbclid/gclid/utm_*)، وعزل التبويبات.\n"
                                + "• مراقب الأذونات الحي: رصد وصول التطبيقات للكاميرا والمايك والموقع بالخلفية عبر AppOpsManager مع حارس الإيقاف التلقائي Watchdog Auto-Freeze.\n"
                                + "• فحص الـ APK والتهديدات: تحليل متتبعات وSDKs ملفات APK أوفلاين (Exodus DEX Scanner) وفحص الروابط/الهاشات عبر URLhaus وMalwareBazaar.\n"
                                + "• جدار DNS المحلي والتقاط PCAP: مراقبة نطاقات كل تطبيق وتصدير حزم الشبكة بصيغة Wireshark .pcap.\n"
                                + "• أدوات ميدانية: ماسح بيانات EXIF/GPS للصور + ممزق الملفات 3-Pass + فاحص الشبكة LAN /24 بدون روت.",
                        "• 55k Filter & Fingerprint Shield: Tracker blocking, tracking URL stripping, & WebRTC/Canvas/WebGL/Audio noise.\n"
                                + "• Live Permission Monitor: Real-time AppOps timeline for Camera/Mic/Location + Shizuku Watchdog Auto-Freeze.\n"
                                + "• APK & Threat Forensics: Offline Exodus DEX/Manifest tracker audit + URLhaus/MalwareBazaar threat lookup.\n"
                                + "• Local DNS Firewall & PCAP: Per-app domain logging + Wireshark .pcap capture without root.\n"
                                + "• Field Tools: Image EXIF/GPS wiper, 3-Pass cryptographic file shredder, and rootless LAN /24 TCP port scanner."));

        addAboutBlock(activity, descCard,
                Strings.t(ar, "2. قسم النظام و Shizuku المتقدم (System)", "2. System Telemetry & Shizuku Pro"),
                Strings.t(ar,
                        "• تحكم Shizuku المدمج واللاسلكي: تشغيل وتفعيل ADB Shell (uid=2000) لاسلكياً مع وحدة تحكم بالبطارية، DPI، والأنيميشن.\n"
                                + "• أدوات Shizuku Pro: إزالة تطبيقات النظام بأمان (Canta Debloat)، تثبيت حزم Split APK (apks/apkm/xapk)، وتنظيف مخلفات النظام والكاش.\n"
                                + "• الشبكة والأذونات: تبديل Private DNS (DoT) الفوري، مدير الـ VPN وإصلاح تعليق زر موافق WARP/Overlay، استعراض Logcat وNetStat وAppOps الخفية.",
                        "• Built-in Wireless Shizuku ADB: Execute shell telemetry, spoof battery/DPI/animations, & toggle Private DNS.\n"
                                + "• Pro Shizuku Toolkit: Rootless Canta system debloater, Split APK (APKS/APKM/XAPK) installer, & cache/orphan cleaner.\n"
                                + "• Diagnostics & Control: App Manager (freeze/extract APK), VPN/WARP OK button auto-fix, Live Logcat, NetStat & hidden Android activities."));

        addAboutBlock(activity, descCard,
                Strings.t(ar, "3. بوابة المتصفح الآمن (Firefox GeckoView Portal)", "3. Hardened GeckoView 162 Web Portal"),
                Strings.t(ar,
                        "• محرك Firefox GeckoView 162 مع إضافة msf_shield المدمجة وخادم بوابة محلي لأدوات HTML/OSINT.\n"
                                + "• دعم أوضاع التصفح: الوضع اليومي (يحفظ الجلسات والعمل مع الدروع)، وضع الشبح Ghost (يمسح كل الكوكيز فور الخروج)، وضع CF Fix لتوافق Cloudflare Turnstile، ووضع Raw للتصفح الطبيعي.\n"
                                + "• Mini DevTools وبروكسي مستقل: فحص ترويسات HTTP وDOM، قواعد مخصصة لكل موقع، توجيه عبر SOCKS5 / Tor / HTTP مع proxyDNS، وحماية من روابط التصيّد المقلدة xn--.",
                        "• Mozilla GeckoView 162 + msf_shield WebExtension + embedded Local Portal HTML/OSINT launchpad server.\n"
                                + "• Flexible Privacy Modes: Daily Persistent (keeps tabs/logins under shields), Ghost (zero-trace wipe on exit), Cloudflare CF Fix, and Raw Mode.\n"
                                + "• Mini DevTools & Proxy Router: Live HTTP headers/DOM inspector, per-site shield overrides, SOCKS5/Tor proxyDNS routing, & IDN Punycode phishing guard."));

        addAboutBlock(activity, descCard,
                Strings.t(ar, "4. الخزنة المشفرة والمظهر (Vault & Theme Studio)", "4. AES-256 Vault, Cookie Locker & Theme Studio"),
                Strings.t(ar,
                        "• خزنة كلمات المرور والملاحظات: تشفير عتادي عبر AndroidKeyStore AES-256-GCM، مولّد كلمات سر عشوائية، التقاط تلقائي وتعبئة في الصفحات، ومحو الحافظة.\n"
                                + "• خزنة الكوكيز (Cookie Locker): تخزين جلسات المواقع مشفّرة داخل التطبيق ومسحها نهائياً من الموقع والمتصفح دون ترك أي أثر.\n"
                                + "• القفل والطوارئ والتمويه: قفل بصمة/PIN مع رمز طوارئ Decoy PIN يمسح الأسرار والجلسات، منع التصوير FLAG_SECURE، تغيير الاسم والأيقونة، واستوديو المظهر (M3 Tonal / AMOLED / Obsidian Glass وخلفية مخصصة).",
                        "• Password & Notes Vault: Hardware AndroidKeyStore AES-256-GCM storage, SecureRandom generator, in-page capture/autofill, & auto-wiping clipboard.\n"
                                + "• Encrypted Cookie Locker: Extract & encrypt site cookies (including HttpOnly), wipe live browser state, and teleport back with 1 tap.\n"
                                + "• Anti-Theft & Disguise: Biometric/PIN entry lock + Panic Decoy wipe, FLAG_SECURE screenshot blocker, custom launcher branding, & live Theme Studio."));

        addAboutBlock(activity, descCard,
                Strings.t(ar, "5. التوسعات الميدانية في v10.0 (ShizuWall / SSL / OSINT / Panic Tile)", "5. v10.0 Next-Gen Modules"),
                Strings.t(ar,
                        "• ShizuWall Engine: جدار حماية نظامي بدون VPN عبر Shizuku OEM_DENY_3 وربطه بحارس الكاميرا والمايك Watchdog.\n"
                                + "• TLS Leak & SSL Inspector: فحص تسرب IP/DNS/WebRTC وتدقيق شهادات الخوادم والشهادات المزروعة + TRR_MODE_ONLY.\n"
                                + "• OSINT & File Lab + Sandbox ID + Panic Tile: فحص النطاقات وMagic-Bytes والانتروبي + هويات عزل مؤقتة + زر شريط الإشعارات السريع.",
                        "• ShizuWall Engine: Rootless per-app firewall over Shizuku OEM_DENY_3 leaving VPN slot free + Watchdog auto-isolation.\n"
                                + "• TLS Leak & SSL Inspector: IP/DNS/WebRTC leak self-test, cert chain & User MITM CA inspection + TRR_MODE_ONLY.\n"
                                + "• OSINT/File Lab, Sandbox ID & Panic Tile: Domain/IP recon, binary Magic-Bytes/Entropy audit, burner signups, & QS Panic Tile."));

        host.addView(descCard);

        // Live Security Posture Score Card
        int score = 20; // Baseline GeckoView + Shield engine
        StringBuilder checks = new StringBuilder();
        boolean lockOn = SecurityBackupHelper.isLockEnabled(activity);
        if (lockOn) score += 18;
        checks.append(lockOn ? "[OK] " : "[--] ").append(Strings.t(ar, "قفل التطبيق ورمز الطوارئ", "App Lock & Panic PIN")).append("\n");

        boolean flagSecure = PrivacySecuritySuite.isPrivacyScreenEnabled(activity);
        if (flagSecure) score += 12;
        checks.append(flagSecure ? "[OK] " : "[--] ").append(Strings.t(ar, "منع التصوير واللقطات (FLAG_SECURE)", "Screenshot Blocker (FLAG_SECURE)")).append("\n");

        boolean clipGuard = PrivacySecuritySuite.isClipboardGuardEnabled(activity);
        if (clipGuard) score += 10;
        checks.append(clipGuard ? "[OK] " : "[--] ").append(Strings.t(ar, "تنظيف الحافظة التلقائي (20s)", "Clipboard Auto-Wipe (20s)")).append("\n");

        boolean shield55k = !PortalPrivacyShield.isRawBrowsingEnabled(activity) && FilterListManager.get(activity).isBlockerEnabled();
        if (shield55k) score += 15;
        checks.append(shield55k ? "[OK] " : "[--] ").append(Strings.t(ar, "درع المتعقبات 55k + تنظيف الروابط", "55k Tracker Blocker & Clean URLs")).append("\n");

        boolean vpnActive = VpnControlDialog.isAnyVpnTunnelActive(activity) || LocalDnsVpnService.isRunning;
        if (vpnActive) score += 15;
        checks.append(vpnActive ? "[OK] " : "[--] ").append(Strings.t(ar, "نفق VPN / جدار DNS المحلي", "VPN Tunnel / Local DNS Firewall")).append("\n");

        boolean guardOn = PermissionMonitorService.isRunning || LivePermissionMonitorEngine.get(activity).isNativeActiveWatcherAttached();
        if (guardOn) score += 10;
        checks.append(guardOn ? "[OK] " : "[--] ").append(Strings.t(ar, "مراقب أذونات الكاميرا والمايك الحي", "Live Sensor Permission Watchdog")).append("\n");

        boolean shizuWallOn = !ShizuWallDialog.getBlockedPackages(activity).isEmpty();
        if (shizuWallOn) score += 5;
        checks.append(shizuWallOn ? "[OK] " : "[--] ").append(Strings.t(ar, "جدار ShizuWall (عزل شبكة التطبيقات)", "ShizuWall No-VPN Per-App Firewall"));
        if (score > 100) score = 100;

        int scoreColor = score >= 80 ? UiKit.ACCENT_GREEN : (score >= 55 ? UiKit.ACCENT_ORANGE : UiKit.ACCENT_DANGER);
        LinearLayout scoreCard = UiKit.makeCard(activity, 14, 12);
        TextView scHead = new TextView(activity);
        scHead.setText(Strings.t(ar,
                "مؤشر جاهزية الأمان والخصوصية: " + score + " / 100",
                "Live Security Posture Score: " + score + " / 100"));
        scHead.setTextColor(scoreColor);
        scHead.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        scHead.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        scHead.setPadding(0, 0, 0, UiKit.dp(activity, 6));
        scoreCard.addView(scHead);

        TextView scBody = new TextView(activity);
        scBody.setText(checks.toString());
        scBody.setTextColor(UiKit.TEXT_MAIN);
        scBody.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        scBody.setTypeface(Typeface.MONOSPACE);
        scBody.setLineSpacing(UiKit.dp(activity, 2), 1f);
        scoreCard.addView(scBody);
        host.addView(scoreCard);

        // Architecture & Device Telemetry Card
        String techSpec = buildDiagnosticsString(activity, shizuku, vName, vCode, score);
        LinearLayout techCard = UiKit.makeCard(activity, 14, 12);
        TextView th = new TextView(activity);
        th.setText(Strings.t(ar, "البنية التقنية وحالة النظام", "ARCHITECTURE & SYSTEM TELEMETRY"));
        th.setTextColor(UiKit.ACCENT_BLUE);
        th.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        th.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        th.setPadding(0, 0, 0, UiKit.dp(activity, 6));
        techCard.addView(th);

        TextView tb = new TextView(activity);
        tb.setText(techSpec);
        tb.setTextColor(UiKit.TEXT_SUB);
        tb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.8f);
        tb.setTypeface(Typeface.MONOSPACE);
        tb.setLineSpacing(UiKit.dp(activity, 2), 1f);
        techCard.addView(tb);

        TextView copyBtn = UiKit.makePill(activity, Strings.t(ar, "نسخ تقرير التشخيص والمعلومات", "Copy Diagnostics Snapshot"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 11.5f, 10);
        copyBtn.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams cbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cbLp.topMargin = UiKit.dp(activity, 10);
        copyBtn.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("msfvenome_diag", techSpec));
                Toast.makeText(activity, Strings.t(ar, "تم نسخ معلومات النظام والإصدار", "Diagnostics copied"), Toast.LENGTH_SHORT).show();
            }
        });
        techCard.addView(copyBtn, cbLp);
        host.addView(techCard);
    }

    private static String buildDiagnosticsString(Context ctx, ShizukuHelper shizuku, String vName, long vCode, int score) {
        String ram = "-";
        String storage = "-";
        try {
            ActivityManager am = (ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null) {
                ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                am.getMemoryInfo(mi);
                ram = String.format(Locale.US, "%.1f GB free / %.1f GB",
                        mi.availMem / (1024.0 * 1024.0 * 1024.0),
                        mi.totalMem / (1024.0 * 1024.0 * 1024.0));
            }
            StatFs sf = new StatFs(Environment.getDataDirectory().getPath());
            storage = String.format(Locale.US, "%.1f GB free / %.1f GB",
                    (sf.getAvailableBlocksLong() * sf.getBlockSizeLong()) / (1024.0 * 1024.0 * 1024.0),
                    (sf.getBlockCountLong() * sf.getBlockSizeLong()) / (1024.0 * 1024.0 * 1024.0));
        } catch (Throwable ignored) {
        }
        String dnsMode = "default";
        try {
            String m = Settings.Global.getString(ctx.getContentResolver(), "private_dns_mode");
            if (m != null) dnsMode = m;
        } catch (Throwable ignored) {
        }
        boolean szOk = shizuku != null && shizuku.hasShizukuPermission();
        return "App: " + AppBrandingManager.getDisplayName(ctx) + " v" + vName + " (" + vCode + ")\n"
                + "Package: " + ctx.getPackageName() + "\n"
                + "Engine: Mozilla GeckoView 162 + msf_shield WebExt\n"
                + "Crypto: AndroidKeyStore AES-256-GCM + SHA-256 PIN\n"
                + "Device: " + Build.MANUFACTURER + " " + Build.MODEL + " (" + Build.SUPPORTED_ABIS[0] + ")\n"
                + "Android: " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")\n"
                + "RAM: " + ram + "\n"
                + "Disk: " + storage + "\n"
                + "Shizuku: " + (szOk ? "CONNECTED" : "STANDBY") + " | PrivateDNS: " + dnsMode + "\n"
                + "Posture Score: " + score + "/100";
    }

    private static void addChangelogRelease(Activity activity, LinearLayout host, String title, int color, String notes) {
        LinearLayout card = UiKit.makeCard(activity, 13, 12);
        TextView t = new TextView(activity);
        t.setText(title);
        t.setTextColor(color);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        t.setPadding(0, 0, 0, UiKit.dp(activity, 5));
        card.addView(t);

        TextView b = new TextView(activity);
        b.setText(notes);
        b.setTextColor(UiKit.TEXT_MAIN);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        b.setLineSpacing(UiKit.dp(activity, 3), 1f);
        card.addView(b);
        host.addView(card);
    }

    private static void addAboutBlock(Context ctx, LinearLayout host, String title, String body) {
        TextView t = new TextView(ctx);
        t.setText(title);
        t.setTextColor(UiKit.ACCENT_GREEN);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        t.setPadding(0, UiKit.dp(ctx, 6), 0, UiKit.dp(ctx, 3));
        host.addView(t);

        TextView b = new TextView(ctx);
        b.setText(body);
        b.setTextColor(UiKit.TEXT_MAIN);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        b.setLineSpacing(UiKit.dp(ctx, 2), 1f);
        b.setPadding(0, 0, 0, UiKit.dp(ctx, 6));
        host.addView(b);
    }

    private static void addSectionHeader(Context ctx, LinearLayout parent, String txt) {
        TextView tv = new TextView(ctx);
        tv.setText(txt);
        tv.setTextColor(UiKit.ACCENT_BLUE);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        tv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        tv.setPadding(0, UiKit.dp(ctx, 8), 0, UiKit.dp(ctx, 6));
        parent.addView(tv);
    }

    private static LinearLayout makeTwoRow(Context ctx) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = UiKit.dp(ctx, 8);
        row.setLayoutParams(lp);
        return row;
    }

    private static void addActionTile(
            Context ctx, LinearLayout row, String title, String sub, int accent, Runnable action
    ) {
        LinearLayout tile = new LinearLayout(ctx);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setBackground(UiKit.rippleRound(ctx, UiKit.BG_CARD, UiKit.BORDER, UiKit.scaledRadius(12)));
        tile.setPadding(UiKit.dp(ctx, 11), UiKit.dp(ctx, 9), UiKit.dp(ctx, 11), UiKit.dp(ctx, 9));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        if (row.getChildCount() > 0) lp.setMarginStart(UiKit.dp(ctx, 8));
        tile.setLayoutParams(lp);

        TextView t = new TextView(ctx);
        t.setText(title);
        t.setTextColor(UiKit.TEXT_MAIN);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        t.setSingleLine(true);
        tile.addView(t);

        TextView s = new TextView(ctx);
        s.setText(sub);
        s.setTextColor(accent);
        s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        s.setTypeface(Typeface.MONOSPACE);
        s.setSingleLine(true);
        tile.addView(s);

        tile.setOnClickListener(v -> {
            if (action != null) action.run();
        });
        row.addView(tile);
    }
}
