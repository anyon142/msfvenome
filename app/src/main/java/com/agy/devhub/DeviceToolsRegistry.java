package com.agy.devhub;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.webkit.WebView;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Discovers hidden Android developer tools, OEM menus, special permissions, and installed browsers
 * dynamically so the hub works cleanly across Samsung, Xiaomi/HyperOS, Pixel/AOSP, OPPO/OnePlus, etc.
 */
public final class DeviceToolsRegistry {

    public static final String CAT_ALL = "all";
    public static final String CAT_LABS = "labs";
    public static final String CAT_NETWORK = "network";
    public static final String CAT_BATTERY = "battery";
    public static final String CAT_ACCESS = "access";
    public static final String CAT_DISPLAY = "display";

    public static final int ACCENT_BLUE = Color.parseColor("#60A5FA");
    public static final int ACCENT_GREEN = Color.parseColor("#94A3B8");
    public static final int ACCENT_AMBER = Color.parseColor("#CBD5E1");
    public static final int ACCENT_PURPLE = Color.parseColor("#94A3B8");
    public static final int ACCENT_ORANGE = Color.parseColor("#CBD5E1");
    public static final int ACCENT_PINK = Color.parseColor("#94A3B8");
    public static final int ACCENT_LIGHT = Color.parseColor("#E2E8F0");

    public static final class ToolEntry {
        public final String category;
        public final String title;
        public final String desc;
        public final int accentColor;
        public final Intent primary;
        public final Intent secondary;
        public final String fallbackPkg;
        public final String tip;

        public ToolEntry(String category, String title, String desc, int accentColor,
                         Intent primary, Intent secondary, String fallbackPkg, String tip) {
            this.category = category;
            this.title = title;
            this.desc = desc;
            this.accentColor = accentColor;
            this.primary = primary;
            this.secondary = secondary;
            this.fallbackPkg = fallbackPkg;
            this.tip = tip;
        }
    }

    public static final class BrowserInfo {
        public final String label;
        public final String packageName;

        public BrowserInfo(String label, String packageName) {
            this.label = label;
            this.packageName = packageName;
        }
    }

    private DeviceToolsRegistry() {
    }

    public static List<ToolEntry> buildAllTools(Context ctx, boolean ar) {
        List<ToolEntry> out = new ArrayList<>();
        PackageManager pm = ctx.getPackageManager();

        // =========================
        // 1. HIDDEN LABS & DEV UIs
        // =========================
        String activeWebViewPkg = "com.google.android.webview";
        PackageInfo wvPkg = WebView.getCurrentWebViewPackage();
        if (wvPkg != null && wvPkg.packageName != null) {
            activeWebViewPkg = wvPkg.packageName;
        }
        out.add(new ToolEntry(
                CAT_LABS,
                "WebView DevTools",
                Strings.t(ar,
                        "أعلام واختبارات محرك عرض الويب للنظام (" + activeWebViewPkg + ")",
                        "System WebView flags & developer UI (" + activeWebViewPkg + ")"),
                ACCENT_BLUE,
                new Intent("com.android.webview.SHOW_DEV_UI"),
                comp(activeWebViewPkg, "org.chromium.android_webview.devui.MainActivity"),
                activeWebViewPkg,
                null
        ));

        addIfResolvable(out, pm, new ToolEntry(
                CAT_LABS,
                Strings.t(ar, "اختيار مزوّد WebView", "WebView Implementation Picker"),
                Strings.t(ar, "تبديل مزوّد WebView الافتراضي للنظام", "Switch the system WebView provider"),
                ACCENT_BLUE,
                new Intent(Settings.ACTION_WEBVIEW_SETTINGS),
                null,
                "com.android.settings",
                null
        ));

        if (isPackageInstalled(pm, "com.android.devicediagnostics")) {
            out.add(new ToolEntry(
                    CAT_LABS,
                    Strings.t(ar, "Device Diagnostics (فحص الجهاز)", "Device Diagnostics"),
                    Strings.t(ar,
                            "فحص صحة البطارية، التخزين، الشاشة، واللمس",
                            "Check battery health, storage, display & touch"),
                    ACCENT_GREEN,
                    comp("com.android.devicediagnostics", "com.android.devicediagnostics.MainActivity"),
                    null,
                    "com.android.devicediagnostics",
                    null
            ));
        }

        if (isPackageInstalled(pm, "com.android.traceur")) {
            out.add(new ToolEntry(
                    CAT_LABS,
                    Strings.t(ar, "System Tracing (تتبع الأداء)", "System Tracing"),
                    Strings.t(ar,
                            "تسجيل وتحليل أداء النظام والرسوميات",
                            "Record and inspect system & graphics traces"),
                    ACCENT_AMBER,
                    comp("com.android.traceur", "com.android.traceur.MainActivity"),
                    new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS),
                    "com.android.traceur",
                    Strings.t(ar,
                            "إذا لم يفتح مباشرةً: خيارات المطورين -> تتبع النظام",
                            "If blocked: open Developer Options -> System Tracing")
            ));
        }

        Intent testingIntent = comp("com.android.settings", "com.android.settings.TestingSettings");
        Intent radioIntent = comp("com.android.phone", "com.android.phone.settings.RadioInfo");
        if (canResolve(pm, testingIntent) || canResolve(pm, radioIntent)) {
            out.add(new ToolEntry(
                    CAT_LABS,
                    Strings.t(ar, "اختبار الهاتف والشبكة (*#*#4636#*#*)", "Phone & Radio Info (*#*#4636#*#*)"),
                    Strings.t(ar,
                            "نوع الشبكة المفضل، قوة الإشارة، وإحصاءات الاستخدام",
                            "Preferred network type, signal & usage stats"),
                    ACCENT_ORANGE,
                    canResolve(pm, testingIntent) ? testingIntent : radioIntent,
                    radioIntent,
                    "com.android.settings",
                    null
            ));
        }

        // Samsung OEM Labs
        if (isPackageInstalled(pm, "com.samsung.gpuwatchapp")) {
            out.add(new ToolEntry(
                    CAT_LABS,
                    Strings.t(ar, "GPUWatch (سامسونج)", "GPUWatch (Samsung)"),
                    Strings.t(ar,
                            "عدّاد FPS وحمل المعالج والرسوميات فوق الألعاب",
                            "Real-time FPS, CPU & GPU overlay for apps/games"),
                    ACCENT_PURPLE,
                    comp("com.samsung.gpuwatchapp", "com.samsung.gpuwatchapp.ui.ActivityMain"),
                    null,
                    "com.samsung.gpuwatchapp",
                    null
            ));
        }

        Intent intelWifi = new Intent("android.settings.WIFI_INTELLIGENT_SETTINGS");
        if (canResolve(pm, intelWifi)) {
            out.add(new ToolEntry(
                    CAT_LABS,
                    Strings.t(ar, "Connectivity Labs (ذكاء Wi-Fi)", "Connectivity Labs (Intelligent Wi-Fi)"),
                    Strings.t(ar,
                            "مختبر الشبكات: اضغط 7 مرات على رقم الإصدار داخل الصفحة",
                            "Network lab: tap the version number 7 times inside"),
                    ACCENT_BLUE,
                    intelWifi,
                    comp("com.android.settings", "com.android.settings.Settings$IntelligentWifiSettingsActivity"),
                    "com.android.settings",
                    Strings.t(ar,
                            "اضغط 7 مرات متتالية على رقم الإصدار لفتح Connectivity Labs",
                            "Tap the version number 7 times to unlock Connectivity Labs")
            ));
        }

        if (isPackageInstalled(pm, "com.sec.android.gallery3d")) {
            out.add(new ToolEntry(
                    CAT_LABS,
                    Strings.t(ar, "Gallery Labs (مختبر الاستوديو)", "Gallery Labs (Samsung Gallery)"),
                    Strings.t(ar,
                            "الضبط -> حول الاستوديو -> 10 نقرات على الإصدار",
                            "Settings -> About Gallery -> tap version 10 times"),
                    ACCENT_AMBER,
                    pm.getLaunchIntentForPackage("com.sec.android.gallery3d"),
                    null,
                    "com.sec.android.gallery3d",
                    Strings.t(ar,
                            "القائمة -> الضبط -> حول الاستوديو -> اضغط 10 مرات على الإصدار",
                            "Menu -> Settings -> About Gallery -> tap version 10 times")
            ));
        }

        if (isPackageInstalled(pm, "com.samsung.systemui.notilus")) {
            out.add(new ToolEntry(
                    CAT_LABS,
                    "NotiStar",
                    Strings.t(ar, "سجل وتخصيص الإشعارات المتقدم", "Advanced notification history & filters"),
                    ACCENT_PURPLE,
                    pm.getLaunchIntentForPackage("com.samsung.systemui.notilus"),
                    null,
                    "com.samsung.systemui.notilus",
                    Strings.t(ar, "يُفتح عبر Good Lock إذا لم يفتح مباشرة", "Launch via Good Lock if needed")
            ));
        }

        if (isPackageInstalled(pm, "com.samsung.android.goodlock")) {
            out.add(new ToolEntry(
                    CAT_LABS,
                    "Good Lock",
                    Strings.t(ar, "مركز وحدات تخصيص One UI من سامسونج", "Samsung One UI customization suite"),
                    ACCENT_PURPLE,
                    pm.getLaunchIntentForPackage("com.samsung.android.goodlock"),
                    null,
                    "com.samsung.android.goodlock",
                    null
            ));
        }

        // Xiaomi / MIUI / HyperOS OEM Labs
        if (isPackageInstalled(pm, "com.miui.cit")) {
            out.add(new ToolEntry(
                    CAT_LABS,
                    Strings.t(ar, "CIT فحص العتاد (شاومي)", "CIT Hardware Test (Xiaomi)"),
                    Strings.t(ar, "اختبار الشاشة والحساسات والبطارية", "Hardware & sensor diagnostic menu"),
                    ACCENT_ORANGE,
                    pm.getLaunchIntentForPackage("com.miui.cit"),
                    comp("com.miui.cit", "com.miui.cit.CitLauncherActivity"),
                    "com.miui.cit",
                    null
            ));
        }

        if (isPackageInstalled(pm, "com.miui.securitycenter")) {
            out.add(new ToolEntry(
                    CAT_LABS,
                    Strings.t(ar, "حماية شاومي / Game Turbo", "Xiaomi Security / Game Turbo"),
                    Strings.t(ar, "أدوات الأداء والبطارية والتسريع", "Performance, Game Turbo & cleanup suite"),
                    ACCENT_ORANGE,
                    pm.getLaunchIntentForPackage("com.miui.securitycenter"),
                    null,
                    "com.miui.securitycenter",
                    null
            ));
        }

        // OPPO / Realme / OnePlus OEM Labs
        if (isPackageInstalled(pm, "com.oplus.engineermode")) {
            out.add(new ToolEntry(
                    CAT_LABS,
                    Strings.t(ar, "Engineer Mode (أوبو / ون بلس / ريلمي)", "Engineer Mode (OPlus)"),
                    Strings.t(ar, "قائمة فحص العتاد والشبكات الهندسية", "Engineering hardware & network tests"),
                    ACCENT_ORANGE,
                    pm.getLaunchIntentForPackage("com.oplus.engineermode"),
                    null,
                    "com.oplus.engineermode",
                    null
            ));
        }

        out.add(new ToolEntry(
                CAT_LABS,
                Strings.t(ar, "خيارات المطورين (Developer Options)", "Developer Options"),
                Strings.t(ar, "سرعة الرسوميات، تصحيح USB، وأعلام النظام", "Animations, USB debugging & driver flags"),
                ACCENT_BLUE,
                new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS),
                new Intent(Settings.ACTION_DEVICE_INFO_SETTINGS),
                "com.android.settings",
                Strings.t(ar,
                        "إذا لم تفتح: حول الهاتف -> اضغط 7 مرات على رقم البناء",
                        "If disabled: About Phone -> tap Build Number 7 times")
        ));

        // =========================
        // 2. NETWORK & PRIVACY
        // =========================
        addIfResolvable(out, pm, new ToolEntry(
                CAT_NETWORK,
                Strings.t(ar, "إعدادات Wi-Fi", "Wi-Fi Settings"),
                Strings.t(ar, "الشبكات المحفوظة، MAC العشوائي، وIntelligent Wi-Fi", "Saved networks, randomized MAC & options"),
                ACCENT_BLUE,
                new Intent(Settings.ACTION_WIFI_SETTINGS),
                null,
                "com.android.settings",
                null
        ));

        addIfResolvable(out, pm, new ToolEntry(
                CAT_NETWORK,
                Strings.t(ar, "الشبكات المتقدمة و Private DNS", "Network & Private DNS"),
                Strings.t(ar, "إعدادات وضع الطيران، نقطة الاتصال، وPrivate DNS", "Wireless settings, hotspot & Private DNS"),
                ACCENT_BLUE,
                new Intent(Settings.ACTION_WIRELESS_SETTINGS),
                null,
                "com.android.settings",
                null
        ));

        addIfResolvable(out, pm, new ToolEntry(
                CAT_NETWORK,
                Strings.t(ar, "إعدادات VPN", "VPN Settings"),
                Strings.t(ar, "إدارة شبكات VPN والتشغيل الدائم (Always-on)", "Manage VPN profiles & Always-on VPN"),
                ACCENT_GREEN,
                new Intent(Settings.ACTION_VPN_SETTINGS),
                null,
                "com.android.settings",
                null
        ));

        addIfResolvable(out, pm, new ToolEntry(
                CAT_NETWORK,
                Strings.t(ar, "استهلاك البيانات وتوفير الإنترنت", "Data Usage & Saver"),
                Strings.t(ar, "منع التطبيقات من سحب البيانات بالخلفية", "Control data usage & restrict background data"),
                ACCENT_GREEN,
                new Intent(Settings.ACTION_DATA_USAGE_SETTINGS),
                new Intent(Settings.ACTION_IGNORE_BACKGROUND_DATA_RESTRICTIONS_SETTINGS),
                "com.android.settings",
                null
        ));

        addIfResolvable(out, pm, new ToolEntry(
                CAT_NETWORK,
                Strings.t(ar, "نقاط الوصول (APN)", "Mobile APN Settings"),
                Strings.t(ar, "إعدادات أسماء نقاط الوصول لشبكة الجوال", "Access Point Names for mobile data"),
                ACCENT_AMBER,
                new Intent(Settings.ACTION_APN_SETTINGS),
                null,
                "com.android.settings",
                null
        ));

        addIfResolvable(out, pm, new ToolEntry(
                CAT_NETWORK,
                Strings.t(ar, "لوحة الخصوصية (Privacy Dashboard)", "Privacy Dashboard"),
                Strings.t(ar, "معرفة أي تطبيق استخدم الكاميرا والمايك والموقع", "See which apps used camera, mic & location"),
                ACCENT_PINK,
                new Intent(Settings.ACTION_PRIVACY_SETTINGS),
                null,
                "com.android.settings",
                null
        ));

        addIfResolvable(out, pm, new ToolEntry(
                CAT_NETWORK,
                Strings.t(ar, "خدمات الموقع (Location)", "Location & Scanning"),
                Strings.t(ar, "الدقة العالية والبحث بالخلفية وأذونات الموقع", "Location accuracy, background scan & permissions"),
                ACCENT_AMBER,
                new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS),
                null,
                "com.android.settings",
                null
        ));

        addIfResolvable(out, pm, new ToolEntry(
                CAT_NETWORK,
                Strings.t(ar, "الأمان والحماية", "Security Settings"),
                Strings.t(ar, "القفل، التشفير، وتحديث أمان Google Play", "Lock screen, encryption & security updates"),
                ACCENT_GREEN,
                new Intent(Settings.ACTION_SECURITY_SETTINGS),
                null,
                "com.android.settings",
                null
        ));

        // =========================
        // 3. BATTERY & PERFORMANCE
        // =========================
        addIfResolvable(out, pm, new ToolEntry(
                CAT_BATTERY,
                Strings.t(ar, "توفير البطارية للتطبيقات", "Battery Optimization"),
                Strings.t(ar, "استثناء أو تقييد التطبيقات في الخلفية", "Review unrestricted & optimized background apps"),
                ACCENT_GREEN,
                new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
                new Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS),
                "com.android.settings",
                null
        ));

        addIfResolvable(out, pm, new ToolEntry(
                CAT_BATTERY,
                Strings.t(ar, "وضع توفير الطاقة", "Battery Saver"),
                Strings.t(ar, "إعدادات وجدولة توفير البطارية", "Battery saver toggle & schedule"),
                ACCENT_GREEN,
                new Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS),
                null,
                "com.android.settings",
                null
        ));

        if (isPackageInstalled(pm, "com.samsung.android.lool")) {
            out.add(new ToolEntry(
                    CAT_BATTERY,
                    Strings.t(ar, "العناية بالجهاز (Device Care)", "Samsung Device Care"),
                    Strings.t(ar, "البطارية، الرام، التخزين، وحماية البطارية", "Battery, RAM, storage & device protection"),
                    ACCENT_GREEN,
                    pm.getLaunchIntentForPackage("com.samsung.android.lool"),
                    null,
                    "com.samsung.android.lool",
                    null
            ));
        }

        if (isPackageInstalled(pm, "com.miui.powerkeeper")) {
            out.add(new ToolEntry(
                    CAT_BATTERY,
                    Strings.t(ar, "إدارة بطارية MIUI / HyperOS", "MIUI / HyperOS Battery Keeper"),
                    Strings.t(ar, "إعدادات توفير الطاقة وقيود الخلفية", "Background battery & thermal controls"),
                    ACCENT_GREEN,
                    pm.getLaunchIntentForPackage("com.miui.powerkeeper"),
                    null,
                    "com.miui.powerkeeper",
                    null
            ));
        }

        addIfResolvable(out, pm, new ToolEntry(
                CAT_BATTERY,
                Strings.t(ar, "التخزين الداخلي والمساحة", "Internal Storage"),
                Strings.t(ar, "تحليل استهلاك التطبيقات والملفات للذاكرة", "Inspect app & file storage usage"),
                ACCENT_AMBER,
                new Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS),
                null,
                "com.android.settings",
                null
        ));

        if (Build.VERSION.SDK_INT >= 34) {
            addIfResolvable(out, pm, new ToolEntry(
                    CAT_BATTERY,
                    Strings.t(ar, "حماية الذاكرة المتقدمة (MTE)", "Advanced Memory Protection"),
                    Strings.t(ar, "حماية العتاد للذاكرة إن دعمها المعالج", "Hardware memory tagging protection"),
                    ACCENT_PURPLE,
                    new Intent(Settings.ACTION_ADVANCED_MEMORY_PROTECTION_SETTINGS),
                    null,
                    "com.android.settings",
                    null
            ));
        }

        // =========================
        // 4. SPECIAL ACCESS & APPS
        // =========================
        addIfResolvable(out, pm, new ToolEntry(
                CAT_ACCESS,
                Strings.t(ar, "كل التطبيقات وإدارة الكاش", "All Apps Manager"),
                Strings.t(ar, "إيقاف إجباري، مسح الكاش، أو تعطيل أي تطبيق", "Force stop, clear cache, or disable apps"),
                ACCENT_LIGHT,
                new Intent(Settings.ACTION_MANAGE_ALL_APPLICATIONS_SETTINGS),
                new Intent(Settings.ACTION_APPLICATION_SETTINGS),
                "com.android.settings",
                null
        ));

        addIfResolvable(out, pm, new ToolEntry(
                CAT_ACCESS,
                Strings.t(ar, "التطبيقات الافتراضية", "Default Apps"),
                Strings.t(ar, "تغيير المتصفح، المساعد الرقمي، والهاتف الافتراضي", "Change default browser, assistant & dialer"),
                ACCENT_BLUE,
                new Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS),
                null,
                "com.android.settings",
                null
        ));

        addIfResolvable(out, pm, new ToolEntry(
                CAT_ACCESS,
                Strings.t(ar, "الوصول للاستخدام (Usage Access)", "Usage Access"),
                Strings.t(ar, "التطبيقات المصرح لها بقراءة نشاط الاستخدام", "Apps allowed to inspect app usage"),
                ACCENT_LIGHT,
                new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS),
                null,
                "com.android.settings",
                null
        ));

        addIfResolvable(out, pm, new ToolEntry(
                CAT_ACCESS,
                Strings.t(ar, "الوصول للإشعارات (Notification Access)", "Notification Listeners"),
                Strings.t(ar, "التطبيقات التي تستطيع قراءة محتوى إشعاراتك", "Apps permitted to read your notifications"),
                ACCENT_PINK,
                new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
                null,
                "com.android.settings",
                null
        ));

        addIfResolvable(out, pm, new ToolEntry(
                CAT_ACCESS,
                Strings.t(ar, "الظهور فوق التطبيقات (Overlay)", "Display Over Other Apps"),
                Strings.t(ar, "مراقبة النوافذ العائمة فوق الشاشة", "Control floating overlays"),
                ACCENT_AMBER,
                new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION),
                null,
                "com.android.settings",
                null
        ));

        addIfResolvable(out, pm, new ToolEntry(
                CAT_ACCESS,
                Strings.t(ar, "تعديل إعدادات النظام (Write Settings)", "Modify System Settings"),
                Strings.t(ar, "التطبيقات القادرة على تغيير السطوع والصوت والنظام", "Apps allowed to modify system settings"),
                ACCENT_AMBER,
                new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS),
                null,
                "com.android.settings",
                null
        ));

        addIfResolvable(out, pm, new ToolEntry(
                CAT_ACCESS,
                Strings.t(ar, "تثبيت التطبيقات المجهولة (APK)", "Install Unknown Apps"),
                Strings.t(ar, "التحكم بالتطبيقات المسموح لها بتثبيت ملفات APK", "Control which apps can install APKs"),
                ACCENT_ORANGE,
                new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES),
                null,
                "com.android.settings",
                null
        ));

        if (Build.VERSION.SDK_INT >= 30) {
            addIfResolvable(out, pm, new ToolEntry(
                    CAT_ACCESS,
                    Strings.t(ar, "الوصول لجميع الملفات", "All Files Access"),
                    Strings.t(ar, "التطبيقات التي تقرأ وتكتب كل ملفات الهاتف", "Apps with full shared storage access"),
                    ACCENT_PINK,
                    new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),
                    null,
                    "com.android.settings",
                    null
            ));
        }

        if (Build.VERSION.SDK_INT >= 33) {
            addIfResolvable(out, pm, new ToolEntry(
                    CAT_ACCESS,
                    Strings.t(ar, "لغة كل تطبيق على حدة", "Per-App Languages"),
                    Strings.t(ar, "تغيير لغة تطبيق معين دون تغيير لغة الهاتف", "Set language individually per app"),
                    ACCENT_BLUE,
                    new Intent(Settings.ACTION_APP_LOCALE_SETTINGS),
                    null,
                    "com.android.settings",
                    null
            ));
        }

        // =========================
        // 5. DISPLAY, SOUND & SYSTEM
        // =========================
        addIfResolvable(out, pm, new ToolEntry(
                CAT_DISPLAY,
                Strings.t(ar, "سجل الإشعارات (Notification History)", "Notification History"),
                Strings.t(ar, "عرض الإشعارات الممسوحة أو الفائتة", "Inspect dismissed & recent notifications"),
                ACCENT_AMBER,
                new Intent("android.settings.NOTIFICATION_HISTORY"),
                new Intent(Settings.ACTION_ALL_APPS_NOTIFICATION_SETTINGS),
                "com.android.settings",
                null
        ));

        addIfResolvable(out, pm, new ToolEntry(
                CAT_DISPLAY,
                Strings.t(ar, "إعدادات الشاشة والتحديث", "Display & Refresh Rate"),
                Strings.t(ar, "معدل التحديث (Hz)، السطوع، والوضع الداكن", "Refresh rate, brightness & dark theme"),
                ACCENT_BLUE,
                new Intent(Settings.ACTION_DISPLAY_SETTINGS),
                null,
                "com.android.settings",
                null
        ));

        addIfResolvable(out, pm, new ToolEntry(
                CAT_DISPLAY,
                Strings.t(ar, "راحة العين / الضوء الليلي", "Night Light / Eye Comfort"),
                Strings.t(ar, "تصفية الضوء الأزرق في الشاشة", "Blue light filter & night display"),
                ACCENT_AMBER,
                new Intent(Settings.ACTION_NIGHT_DISPLAY_SETTINGS),
                null,
                "com.android.settings",
                null
        ));

        addIfResolvable(out, pm, new ToolEntry(
                CAT_DISPLAY,
                Strings.t(ar, "إمكانية الوصول (التعتيم الإضافي)", "Accessibility (Extra Dim & TalkBack)"),
                Strings.t(ar, "التعتيم الإضافي، الاختيار للنطق، وحجم الخط", "Extra Dim, Select to Speak & display size"),
                ACCENT_LIGHT,
                new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
                null,
                "com.android.settings",
                null
        ));

        addIfResolvable(out, pm, new ToolEntry(
                CAT_DISPLAY,
                Strings.t(ar, "الصوت والاهتزاز", "Sound & Vibration"),
                Strings.t(ar, "جودة الصوت، الرنين، والمؤثرات", "Sound quality, volume & haptics"),
                ACCENT_PURPLE,
                new Intent(Settings.ACTION_SOUND_SETTINGS),
                null,
                "com.android.settings",
                null
        ));

        addIfResolvable(out, pm, new ToolEntry(
                CAT_DISPLAY,
                Strings.t(ar, "لوحات المفاتيح والإدخال", "Keyboards & Input Methods"),
                Strings.t(ar, "تبديل الكيبورد وإدارة لوحات المفاتيح", "Switch or configure installed keyboards"),
                ACCENT_LIGHT,
                new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS),
                null,
                "com.android.settings",
                null
        ));

        addIfResolvable(out, pm, new ToolEntry(
                CAT_DISPLAY,
                Strings.t(ar, "التحديثات وحول الهاتف", "About Phone & System Update"),
                Strings.t(ar, "معلومات البناء، الرقم التسلسلي، وتحديث النظام", "Build info, IMEI/model & OS updates"),
                ACCENT_LIGHT,
                new Intent(Settings.ACTION_SYSTEM_UPDATE_SETTINGS),
                new Intent(Settings.ACTION_DEVICE_INFO_SETTINGS),
                "com.android.settings",
                null
        ));

        return out;
    }

    public static List<BrowserInfo> findInstalledBrowsers(Context ctx) {
        PackageManager pm = ctx.getPackageManager();
        Intent probe = new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com"));
        probe.addCategory(Intent.CATEGORY_BROWSABLE);

        List<ResolveInfo> resolved;
        if (Build.VERSION.SDK_INT >= 33) {
            resolved = pm.queryIntentActivities(probe,
                    PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL));
        } else {
            resolved = pm.queryIntentActivities(probe, PackageManager.MATCH_ALL);
        }

        Map<String, BrowserInfo> unique = new LinkedHashMap<>();
        String selfPkg = ctx.getPackageName();
        if (resolved != null) {
            for (ResolveInfo ri : resolved) {
                if (ri.activityInfo == null) continue;
                String pkg = ri.activityInfo.packageName;
                if (pkg == null || pkg.equals(selfPkg)) continue;
                if ("android".equals(pkg) || pkg.startsWith("com.android.internal")) continue;
                if (!unique.containsKey(pkg)) {
                    CharSequence label = ri.loadLabel(pm);
                    String name = label != null ? label.toString().trim() : pkg;
                    unique.put(pkg, new BrowserInfo(name, pkg));
                }
            }
        }
        return new ArrayList<>(unique.values());
    }

    public static String getBrandLabel() {
        String m = Build.MANUFACTURER == null ? "" : Build.MANUFACTURER.trim();
        String model = Build.MODEL == null ? "" : Build.MODEL.trim();
        return m.toUpperCase() + " " + model + " • Android " + Build.VERSION.RELEASE;
    }

    private static void addIfResolvable(List<ToolEntry> out, PackageManager pm, ToolEntry entry) {
        if (canResolve(pm, entry.primary) || canResolve(pm, entry.secondary)) {
            out.add(entry);
        }
    }

    private static Intent comp(String pkg, String cls) {
        return new Intent().setComponent(new ComponentName(pkg, cls));
    }

    public static boolean canResolve(PackageManager pm, Intent intent) {
        if (intent == null) return false;
        try {
            List<ResolveInfo> list = pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY);
            if (list != null && !list.isEmpty()) return true;
            return pm.resolveActivity(intent, 0) != null;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean isPackageInstalled(PackageManager pm, String pkg) {
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0));
            } else {
                pm.getPackageInfo(pkg, 0);
            }
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }
}
