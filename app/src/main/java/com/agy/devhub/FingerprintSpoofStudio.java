package com.agy.devhub;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Environment;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.mozilla.geckoview.GeckoRuntime;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Locale;

/**
 * Dedicated Anti-Fingerprint Spoof & Identity Profile Studio:
 * - 12 Self-Consistent Matched Personas (matching OS, User-Agent, Platform, WebGL GPU,
 *   OS Font Pack, Screen & DPR, Timezone, Geolocation, Language & CPU Cores).
 * - Smart Coherent Shuffle (mixes hardware + locale coherently without contradictions)
 *   and Total Chaos Randomizer (scrambles every layer individually + rotates noise seed).
 * - Layer-by-Layer Customizer + Built-in Consistency Auditor & CreepJS/BrowserLeaks tester.
 */
public final class FingerprintSpoofStudio {

    private static final String PREFS = "devhub_prefs";
    private static final String KEY_PERSONA_ID = "spoof_active_persona_id";
    private static final String KEY_UA = "spoof_custom_ua";
    private static final String KEY_DESKTOP = "spoof_is_desktop";
    private static final String KEY_PLATFORM = "spoof_custom_platform";
    private static final String KEY_LANG = "spoof_custom_lang";
    private static final String KEY_TZ_ID = "shield_tz_id";
    private static final String KEY_TZ_OFF = "shield_tz_offset";
    private static final String KEY_GEO_MODE = "shield_geo_mode";
    private static final String KEY_GEO_NAME = "shield_geo_name";
    private static final String KEY_GEO_LAT = "shield_geo_lat";
    private static final String KEY_GEO_LON = "shield_geo_lon";
    private static final String KEY_SW = "spoof_screen_w";
    private static final String KEY_SH = "spoof_screen_h";
    private static final String KEY_DPR = "spoof_screen_dpr";
    private static final String KEY_CORES = "spoof_hw_cores";
    private static final String KEY_GL_VENDOR = "spoof_webgl_vendor";
    private static final String KEY_GL_RENDERER = "spoof_webgl_renderer";
    private static final String KEY_FONT_PACK = "spoof_font_pack";

    private static final SecureRandom RNG = new SecureRandom();

    public static final class PersonaPreset {
        public final String id;
        public final String nameAr;
        public final String nameEn;
        public final String category; // Desktop | Mobile | Privacy
        public final boolean desktop;
        public final String ua;
        public final String platform;
        public final String fontPack; // win | mac | linux | android | ios
        public final String tzId;
        public final int tzOffset; // JS Date.getTimezoneOffset() minutes (UTC - local)
        public final String geoName;
        public final String lat;
        public final String lon;
        public final String lang;
        public final int screenW;
        public final int screenH;
        public final float dpr;
        public final int cores;
        public final String glVendor;
        public final String glRenderer;

        public PersonaPreset(
                String id, String nameAr, String nameEn, String category, boolean desktop,
                String ua, String platform, String fontPack,
                String tzId, int tzOffset, String geoName, String lat, String lon, String lang,
                int screenW, int screenH, float dpr, int cores, String glVendor, String glRenderer
        ) {
            this.id = id;
            this.nameAr = nameAr;
            this.nameEn = nameEn;
            this.category = category;
            this.desktop = desktop;
            this.ua = ua;
            this.platform = platform;
            this.fontPack = fontPack;
            this.tzId = tzId;
            this.tzOffset = tzOffset;
            this.geoName = geoName;
            this.lat = lat;
            this.lon = lon;
            this.lang = lang;
            this.screenW = screenW;
            this.screenH = screenH;
            this.dpr = dpr;
            this.cores = cores;
            this.glVendor = glVendor;
            this.glRenderer = glRenderer;
        }
    }

    public static final PersonaPreset[] PRESETS = {
            new PersonaPreset("win11_ny_rtx",
                    "Windows 11 Pro — نيويورك (RTX 3060 / 1080p)",
                    "Windows 11 Pro — New York (RTX 3060 / 1080p)",
                    "Desktop", true,
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36",
                    "Win32", "win",
                    "America/New_York", 300, "New York, USA", "40.7128", "-74.0060", "en-US",
                    1920, 1080, 1.0f, 8,
                    "Google Inc. (NVIDIA)", "ANGLE (NVIDIA, NVIDIA GeForce RTX 3060 Direct3D11 vs_5_0 ps_5_0, D3D11)"),
            new PersonaPreset("win11_de_iris",
                    "Windows 11 — فرانكفورت (Intel Iris Xe / 1440p)",
                    "Windows 11 — Frankfurt (Intel Iris Xe / 1440p)",
                    "Desktop", true,
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:136.0) Gecko/20100101 Firefox/136.0",
                    "Win32", "win",
                    "Europe/Berlin", -60, "Frankfurt, DE", "50.1109", "8.6821", "de-DE",
                    2560, 1440, 1.0f, 12,
                    "Intel", "ANGLE (Intel, Intel(R) Iris(R) Xe Graphics Direct3D11 vs_5_0 ps_5_0, D3D11)"),
            new PersonaPreset("win10_uk_gtx",
                    "Windows 10 — لندن (GTX 1660 / 1080p)",
                    "Windows 10 — London (GTX 1660 / 1080p)",
                    "Desktop", true,
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/133.0.0.0 Safari/537.36 Edg/133.0.0.0",
                    "Win32", "win",
                    "Europe/London", 0, "London, UK", "51.5074", "-0.1278", "en-GB",
                    1920, 1080, 1.0f, 6,
                    "Google Inc. (NVIDIA)", "ANGLE (NVIDIA, NVIDIA GeForce GTX 1660 Direct3D11 vs_5_0 ps_5_0, D3D11)"),
            new PersonaPreset("mac_m2_zurich",
                    "macOS Sonoma M2 — زيورخ (Retina / CET)",
                    "macOS Sonoma M2 — Zurich (Retina / CET)",
                    "Desktop", true,
                    "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.2 Safari/605.1.15",
                    "MacIntel", "mac",
                    "Europe/Zurich", -60, "Zurich, CH", "47.3769", "8.5417", "de-CH",
                    1440, 900, 2.0f, 8,
                    "Apple Inc.", "Apple GPU"),
            new PersonaPreset("mac_m1_tokyo",
                    "macOS Ventura M1 — طوكيو (Retina / JST)",
                    "macOS Ventura M1 — Tokyo (Retina / JST)",
                    "Desktop", true,
                    "Mozilla/5.0 (Macintosh; Intel Mac OS X 14.4; rv:135.0) Gecko/20100101 Firefox/135.0",
                    "MacIntel", "mac",
                    "Asia/Tokyo", -540, "Tokyo, JP", "35.6762", "139.6503", "ja-JP",
                    1680, 1050, 2.0f, 8,
                    "Apple Inc.", "Apple M1 Pro"),
            new PersonaPreset("linux_ubuntu_hel",
                    "Ubuntu 24.04 — هلسنكي (Mesa Intel / X11)",
                    "Ubuntu 24.04 — Helsinki (Mesa Intel / X11)",
                    "Desktop", true,
                    "Mozilla/5.0 (X11; Ubuntu; Linux x86_64; rv:136.0) Gecko/20100101 Firefox/136.0",
                    "Linux x86_64", "linux",
                    "Europe/Helsinki", -120, "Helsinki, FI", "60.1699", "24.9384", "en-US",
                    1920, 1080, 1.0f, 8,
                    "Intel", "Mesa Intel(R) UHD Graphics 630 (CFL GT2)"),
            new PersonaPreset("linux_fedora_tor",
                    "Fedora 41 — تورونتو (Mesa AMD / 1440p)",
                    "Fedora 41 — Toronto (Mesa AMD / 1440p)",
                    "Desktop", true,
                    "Mozilla/5.0 (X11; Fedora; Linux x86_64; rv:135.0) Gecko/20100101 Firefox/135.0",
                    "Linux x86_64", "linux",
                    "America/Toronto", 300, "Toronto, CA", "43.6532", "-79.3832", "en-US",
                    2560, 1440, 1.0f, 16,
                    "AMD", "AMD Radeon RX 6600 (radeonsi, navi23, LLVM 18.1.8)"),
            new PersonaPreset("tor_rfp_utc",
                    "Tor / Tails Baseline — توحيد UTC (1280x720)",
                    "Tor / Tails Baseline — Strict UTC (1280x720)",
                    "Privacy", true,
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:128.0) Gecko/20100101 Firefox/128.0",
                    "Win32", "win",
                    "UTC", 0, "UTC Neutral", "51.5000", "0.0000", "en-US",
                    1280, 720, 1.0f, 2,
                    "Mozilla", "Mozilla"),
            new PersonaPreset("pixel8_berlin",
                    "Google Pixel 8 Pro — برلين (Mali-G715)",
                    "Google Pixel 8 Pro — Berlin (Mali-G715)",
                    "Mobile", false,
                    "Mozilla/5.0 (Linux; Android 15; Pixel 8 Pro) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Mobile Safari/537.36",
                    "Linux armv8l", "android",
                    "Europe/Berlin", -60, "Berlin, DE", "52.5200", "13.4050", "de-DE",
                    412, 915, 2.625f, 8,
                    "ARM", "Mali-G715"),
            new PersonaPreset("s24_sg_adreno",
                    "Galaxy S24 Ultra — سنغافورة (Adreno 750)",
                    "Galaxy S24 Ultra — Singapore (Adreno 750)",
                    "Mobile", false,
                    "Mozilla/5.0 (Linux; Android 15; SM-S928B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Mobile Safari/537.36",
                    "Linux armv8l", "android",
                    "Asia/Singapore", -480, "Singapore, SG", "1.3521", "103.8198", "en-GB",
                    412, 915, 3.0f, 8,
                    "Qualcomm", "Adreno (TM) 750"),
            new PersonaPreset("iphone15_paris",
                    "iPhone 15 Pro (iOS 18) — باريس (Apple GPU)",
                    "iPhone 15 Pro (iOS 18) — Paris (Apple GPU)",
                    "Mobile", false,
                    "Mozilla/5.0 (iPhone; CPU iPhone OS 18_2 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.2 Mobile/15E148 Safari/604.1",
                    "iPhone", "ios",
                    "Europe/Paris", -60, "Paris, FR", "48.8566", "2.3522", "fr-FR",
                    393, 852, 3.0f, 6,
                    "Apple Inc.", "Apple GPU"),
            new PersonaPreset("android_ff_ams",
                    "Firefox Android 14 — أمستردام (Adreno 650)",
                    "Firefox Android 14 — Amsterdam (Adreno 650)",
                    "Mobile", false,
                    "Mozilla/5.0 (Android 14; Mobile; rv:136.0) Gecko/136.0 Firefox/136.0",
                    "Linux armv8l", "android",
                    "Europe/Amsterdam", -60, "Amsterdam, NL", "52.3676", "4.9041", "en-US",
                    360, 800, 2.0f, 4,
                    "Qualcomm", "Adreno (TM) 650")
    };

    private static final String[][] REGION_POOL = {
            {"America/New_York", "300", "New York, USA", "40.7128", "-74.0060", "en-US"},
            {"America/Los_Angeles", "480", "Los Angeles, USA", "34.0522", "-118.2437", "en-US"},
            {"America/Toronto", "300", "Toronto, CA", "43.6532", "-79.3832", "en-US"},
            {"Europe/London", "0", "London, UK", "51.5074", "-0.1278", "en-GB"},
            {"Europe/Berlin", "-60", "Berlin, DE", "52.5200", "13.4050", "de-DE"},
            {"Europe/Zurich", "-60", "Zurich, CH", "47.3769", "8.5417", "de-CH"},
            {"Europe/Paris", "-60", "Paris, FR", "48.8566", "2.3522", "fr-FR"},
            {"Europe/Amsterdam", "-60", "Amsterdam, NL", "52.3676", "4.9041", "nl-NL"},
            {"Europe/Helsinki", "-120", "Helsinki, FI", "60.1699", "24.9384", "en-US"},
            {"Asia/Tokyo", "-540", "Tokyo, JP", "35.6762", "139.6503", "ja-JP"},
            {"Asia/Singapore", "-480", "Singapore, SG", "1.3521", "103.8198", "en-GB"},
            {"Asia/Dubai", "-240", "Dubai, UAE", "25.2048", "55.2708", "ar-AE"},
            {"Asia/Riyadh", "-180", "Riyadh, SA", "24.7136", "46.6753", "ar-SA"},
            {"UTC", "0", "UTC Neutral", "51.5000", "0.0000", "en-US"}
    };

    private static final String[][] FONT_PACKS = {
            {"win", "Windows 11/10 (Segoe UI, Consolas, Calibri)"},
            {"mac", "macOS Sonoma (SF Pro, Helvetica Neue, Menlo)"},
            {"linux", "Ubuntu/Linux (Ubuntu, Liberation Sans, DejaVu)"},
            {"android", "Android Stock (Roboto, Noto Sans, Droid Sans)"},
            {"ios", "Apple iOS 18 (SF Pro Text, Avenir Next, Menlo)"}
    };

    private static final String[][] GPU_POOL = {
            {"win", "Google Inc. (NVIDIA)", "ANGLE (NVIDIA, NVIDIA GeForce RTX 3060 Direct3D11 vs_5_0 ps_5_0, D3D11)"},
            {"win", "Intel", "ANGLE (Intel, Intel(R) Iris(R) Xe Graphics Direct3D11 vs_5_0 ps_5_0, D3D11)"},
            {"mac", "Apple Inc.", "Apple GPU"},
            {"mac", "Apple Inc.", "Apple M2"},
            {"linux", "Intel", "Mesa Intel(R) UHD Graphics 630 (CFL GT2)"},
            {"linux", "AMD", "AMD Radeon RX 6600 (radeonsi, navi23, LLVM 18.1.8)"},
            {"android", "Qualcomm", "Adreno (TM) 750"},
            {"android", "ARM", "Mali-G715"},
            {"ios", "Apple Inc.", "Apple GPU"}
    };

    private static final String[][] SCREEN_POOL = {
            {"Desktop 1080p", "1920", "1080", "1.0"},
            {"Desktop 1440p", "2560", "1440", "1.0"},
            {"MacBook Retina", "1440", "900", "2.0"},
            {"Tor Bucket", "1280", "720", "1.0"},
            {"Pixel 8 Pro", "412", "915", "2.625"},
            {"iPhone 15 Pro", "393", "852", "3.0"},
            {"Android Bucket", "360", "800", "2.0"}
    };

    private FingerprintSpoofStudio() {
    }

    public static String getActivePersonaId(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_PERSONA_ID, "");
    }

    public static String getEffectiveUserAgent(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_UA, "");
    }

    public static boolean isDesktopMode(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_DESKTOP, false);
    }

    public static String getEffectivePlatform(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_PLATFORM, "");
    }

    public static String getEffectiveLang(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_LANG, "en-US");
    }

    public static int getEffectiveScreenW(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_SW, 0);
    }

    public static int getEffectiveScreenH(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_SH, 0);
    }

    public static float getEffectiveDpr(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getFloat(KEY_DPR, 0f);
    }

    public static int getEffectiveCores(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_CORES, 4);
    }

    public static String getEffectiveGlVendor(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_GL_VENDOR, "Mozilla");
    }

    public static String getEffectiveGlRenderer(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_GL_RENDERER, "Mozilla");
    }

    public static String getEffectiveFontPack(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_FONT_PACK, "");
    }

    public static void applyPersona(Context ctx, PersonaPreset p, GeckoRuntime runtime) {
        if (ctx == null || p == null) return;
        SharedPreferences.Editor ed = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit();
        ed.putString(KEY_PERSONA_ID, p.id);
        ed.putString(KEY_UA, p.ua);
        ed.putBoolean(KEY_DESKTOP, p.desktop);
        ed.putString(KEY_PLATFORM, p.platform);
        ed.putString(KEY_LANG, p.lang);
        ed.putString(KEY_TZ_ID, p.tzId);
        ed.putInt(KEY_TZ_OFF, p.tzOffset);
        ed.putString(KEY_GEO_MODE, "spoof");
        ed.putString(KEY_GEO_NAME, p.geoName);
        ed.putString(KEY_GEO_LAT, p.lat);
        ed.putString(KEY_GEO_LON, p.lon);
        ed.putInt(KEY_SW, p.screenW);
        ed.putInt(KEY_SH, p.screenH);
        ed.putFloat(KEY_DPR, p.dpr);
        ed.putInt(KEY_CORES, p.cores);
        ed.putString(KEY_GL_VENDOR, p.glVendor);
        ed.putString(KEY_GL_RENDERER, p.glRenderer);
        ed.putString(KEY_FONT_PACK, p.fontPack);
        // Enable all anti-fingerprinting hooks & switch off blockers that disable hooks
        ed.putBoolean("shield_raw_browsing", false);
        ed.putBoolean("shield_cf_bypass", false);
        ed.putBoolean("shield_webrtc_block", true);
        ed.putBoolean("shield_hw_spoof", true);
        ed.putBoolean("shield_webgl_mask", true);
        ed.putBoolean("shield_screen_norm", true);
        ed.putBoolean("shield_uniform_lang", true);
        ed.putBoolean("shield_canvas_audio_noise", true);
        ed.apply();

        PortalPrivacyShield.rotateSessionNoiseSeed();
        PortalPrivacyShield.applyRuntimeSettings(ctx, runtime);
    }

    public static PersonaPreset coherentShuffle(Context ctx, GeckoRuntime runtime) {
        PersonaPreset hw = PRESETS[RNG.nextInt(PRESETS.length)];
        String[] reg = REGION_POOL[RNG.nextInt(REGION_POOL.length)];
        // Add tiny ±0.03 deg GPS jitter so exact coordinates vary cleanly while matching the city
        double baseLat = parseDouble(reg[3], 51.5) + ((RNG.nextDouble() - 0.5) * 0.04);
        double baseLon = parseDouble(reg[4], 0.0) + ((RNG.nextDouble() - 0.5) * 0.04);
        PersonaPreset mixed = new PersonaPreset(
                "coherent_" + hw.fontPack + "_" + reg[2],
                hw.nameAr.split("—")[0].trim() + " + " + reg[2],
                hw.nameEn.split("—")[0].trim() + " + " + reg[2],
                hw.category,
                hw.desktop,
                hw.ua,
                hw.platform,
                hw.fontPack,
                reg[0],
                Integer.parseInt(reg[1]),
                reg[2],
                String.format(Locale.US, "%.4f", baseLat),
                String.format(Locale.US, "%.4f", baseLon),
                reg[5],
                hw.screenW,
                hw.screenH,
                hw.dpr,
                hw.cores,
                hw.glVendor,
                hw.glRenderer
        );
        applyPersona(ctx, mixed, runtime);
        return mixed;
    }

    public static void chaosScrambleAll(Context ctx, GeckoRuntime runtime) {
        PersonaPreset uaSrc = PRESETS[RNG.nextInt(PRESETS.length)];
        String[] reg = REGION_POOL[RNG.nextInt(REGION_POOL.length)];
        String[] scr = SCREEN_POOL[RNG.nextInt(SCREEN_POOL.length)];
        String[] fp = FONT_PACKS[RNG.nextInt(FONT_PACKS.length)];
        String[] gpu = GPU_POOL[RNG.nextInt(GPU_POOL.length)];
        int[] coreChoices = {2, 4, 6, 8, 12, 16};
        int cores = coreChoices[RNG.nextInt(coreChoices.length)];

        PersonaPreset chaos = new PersonaPreset(
                "chaos_" + System.currentTimeMillis(),
                "Chaos Mix",
                "Chaos Mix",
                "Mixed",
                uaSrc.desktop,
                uaSrc.ua,
                uaSrc.platform,
                fp[0],
                reg[0],
                Integer.parseInt(reg[1]),
                reg[2],
                reg[3],
                reg[4],
                reg[5],
                Integer.parseInt(scr[1]),
                Integer.parseInt(scr[2]),
                Float.parseFloat(scr[3]),
                cores,
                gpu[1],
                gpu[2]
        );
        applyPersona(ctx, chaos, runtime);
    }

    public static void clearCustomSpoof(Context ctx, GeckoRuntime runtime) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .remove(KEY_PERSONA_ID)
                .remove(KEY_UA)
                .remove(KEY_DESKTOP)
                .remove(KEY_PLATFORM)
                .remove(KEY_FONT_PACK)
                .remove(KEY_SW)
                .remove(KEY_SH)
                .remove(KEY_DPR)
                .remove(KEY_CORES)
                .remove(KEY_GL_VENDOR)
                .remove(KEY_GL_RENDERER)
                .putString(KEY_TZ_ID, "real")
                .putInt(KEY_TZ_OFF, 0)
                .putString(KEY_GEO_MODE, "real")
                .putString(KEY_GEO_NAME, "Real GPS")
                .apply();
        PortalPrivacyShield.applyRuntimeSettings(ctx, runtime);
    }

    public static void show(
            Activity activity,
            GeckoRuntime runtime,
            boolean ar,
            java.util.function.Consumer<String> onOpenUrl,
            Runnable onApplied
    ) {
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);

        final int[] subTab = {0}; // 0=Matched Personas, 1=Layer Mixer, 2=Leak/FP Tests
        final AlertDialog[] holder = new AlertDialog[1];
        SharedPreferences sp = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE);

        LinearLayout tabRow = new LinearLayout(activity);
        tabRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams trLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        trLp.bottomMargin = UiKit.dp(activity, 10);
        tabRow.setLayoutParams(trLp);

        TextView t0 = UiKit.makePill(activity, Strings.t(ar, "بروفايلات متطابقة", "Matched Profiles"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 10.5f, 10);
        TextView t1 = UiKit.makePill(activity, Strings.t(ar, "خلط وتخصيص يدوي", "Layer Mixer"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_SUB, 10.5f, 10);
        TextView t2 = UiKit.makePill(activity, Strings.t(ar, "فحص البصمة", "FP Test"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_SUB, 10.5f, 10);

        TextView[] tabs = {t0, t1, t2};
        for (int i = 0; i < tabs.length; i++) {
            tabs[i].setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            if (i < tabs.length - 1) lp.setMarginEnd(UiKit.dp(activity, 5));
            tabRow.addView(tabs[i], lp);
        }
        root.addView(tabRow);

        LinearLayout statusBox = UiKit.makeCard(activity, 13, 11);
        root.addView(statusBox);

        LinearLayout host = new LinearLayout(activity);
        host.setOrientation(LinearLayout.VERTICAL);
        root.addView(host);

        Runnable[] render = new Runnable[1];
        render[0] = () -> {
            for (int i = 0; i < tabs.length; i++) {
                boolean active = subTab[0] == i;
                tabs[i].setBackground(UiKit.rippleRound(activity,
                        active ? UiKit.ACCENT_BLUE : UiKit.BG_CARD_ALT,
                        active ? Color.TRANSPARENT : UiKit.BORDER, 10));
                tabs[i].setTextColor(active ? Color.WHITE : UiKit.TEXT_SUB);
            }

            renderSummaryAndShuffleBar(activity, runtime, sp, statusBox, ar, () -> {
                if (onApplied != null) onApplied.run();
                render[0].run();
            });

            host.removeAllViews();
            if (subTab[0] == 0) {
                buildPresetsTab(activity, runtime, sp, host, ar, () -> {
                    if (onApplied != null) onApplied.run();
                    render[0].run();
                });
            } else if (subTab[0] == 1) {
                buildMixerTab(activity, runtime, sp, host, ar, () -> {
                    if (onApplied != null) onApplied.run();
                    render[0].run();
                });
            } else {
                buildVerifyTab(activity, host, ar, holder, onOpenUrl);
            }
        };

        for (int i = 0; i < tabs.length; i++) {
            final int idx = i;
            tabs[i].setOnClickListener(v -> {
                subTab[0] = idx;
                render[0].run();
            });
        }

        render[0].run();

        holder[0] = UiKit.showStyledModal(
                activity,
                Strings.t(ar, "استوديو تزييف البصمة والهويات", "Fingerprint Spoof & Profile Studio"),
                Strings.t(ar, "توافق تام بين User-Agent، الفونتس، التايم زون، كرت الشاشة، واللغة لمنع كشف التناقض",
                        "Zero-mismatch spoofing across OS, UA, Fonts, Timezone, WebGL GPU & Screen"),
                root,
                Strings.t(ar, "إغلاق", "Close")
        );
        if (holder[0].getWindow() != null) {
            holder[0].getWindow().clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
        }
    }

    private static void renderSummaryAndShuffleBar(
            Activity activity,
            GeckoRuntime runtime,
            SharedPreferences sp,
            LinearLayout box,
            boolean ar,
            Runnable refresh
    ) {
        box.removeAllViews();
        boolean rawOrCf = PortalPrivacyShield.isRawBrowsingEnabled(activity) || PortalPrivacyShield.isCfBypassEnabled(activity);
        String plat = getEffectivePlatform(activity);
        String fPack = getEffectiveFontPack(activity);
        String tz = PortalPrivacyShield.getTzId(activity);
        String geo = PortalPrivacyShield.getGeoName(activity);
        String lang = getEffectiveLang(activity);
        int sw = getEffectiveScreenW(activity);
        int sh = getEffectiveScreenH(activity);
        String glRen = getEffectiveGlRenderer(activity);
        int cores = getEffectiveCores(activity);

        boolean osConsistent = isPersonaCoherent(plat, fPack, glRen);
        String verdict = rawOrCf
                ? Strings.t(ar, "تنبيه: وضع Raw أو CF Fix معطل لبصمات التزييف حالياً", "NOTE: Raw or CF Fix is bypassing JS fingerprint hooks")
                : (osConsistent
                        ? Strings.t(ar, "تطابق مثالي 100% — كل المعطيات متناسقة", "100% COHERENT — No OS/Font/GPU mismatch")
                        : Strings.t(ar, "خلط يدوي: يوجد اختلاف بين النظام والفونت أو كرت الشاشة", "CUSTOM MIX: OS / FontPack / GPU differ"));

        TextView vTv = new TextView(activity);
        vTv.setText(verdict);
        vTv.setTextColor(rawOrCf ? UiKit.ACCENT_ORANGE : (osConsistent ? UiKit.ACCENT_GREEN : UiKit.ACCENT_PURPLE));
        vTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        vTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        box.addView(vTv);

        TextView detTv = new TextView(activity);
        detTv.setText("OS/Plat: " + (plat.isEmpty() ? "Native Default" : plat)
                + "  |  Fonts: " + (fPack.isEmpty() ? "Native" : fPack.toUpperCase(Locale.ROOT))
                + "  |  Cores: " + cores + "\n"
                + "TZ/Geo : " + tz + " (" + geo + ")  |  Lang: " + lang + "\n"
                + "Screen : " + (sw > 0 ? (sw + "x" + sh) : "Auto")
                + "  |  GPU: " + (glRen.length() > 30 ? glRen.substring(0, 30) + "..." : glRen));
        detTv.setTextColor(UiKit.TEXT_SUB);
        detTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        detTv.setTypeface(Typeface.MONOSPACE);
        detTv.setLineSpacing(UiKit.dp(activity, 2), 1f);
        detTv.setPadding(0, UiKit.dp(activity, 4), 0, UiKit.dp(activity, 8));
        box.addView(detTv);

        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);

        TextView smartMix = UiKit.makePill(activity,
                Strings.t(ar, "خلط متطابق ذكي", "Coherent Shuffle"),
                UiKit.ACCENT_GREEN, Color.TRANSPARENT, Color.WHITE, 11f, 9);
        smartMix.setGravity(Gravity.CENTER);
        smartMix.setOnClickListener(v -> {
            PersonaPreset chosen = coherentShuffle(activity, runtime);
            Toast.makeText(activity, Strings.t(ar,
                    "هوية متطابقة جديدة: " + chosen.nameAr,
                    "Shuffled Coherent Identity: " + chosen.nameEn), Toast.LENGTH_SHORT).show();
            refresh.run();
        });
        LinearLayout.LayoutParams s1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.25f);
        s1.setMarginEnd(UiKit.dp(activity, 5));
        row.addView(smartMix, s1);

        TextView chaosMix = UiKit.makePill(activity,
                Strings.t(ar, "خلط كل شيء", "Chaos Mix All"),
                UiKit.ACCENT_PURPLE, Color.TRANSPARENT, Color.WHITE, 11f, 9);
        chaosMix.setGravity(Gravity.CENTER);
        chaosMix.setOnClickListener(v -> {
            chaosScrambleAll(activity, runtime);
            Toast.makeText(activity, Strings.t(ar,
                    "تم خلط وتوليد بصمة عشوائية بالكامل",
                    "Randomized every fingerprint layer & seed"), Toast.LENGTH_SHORT).show();
            refresh.run();
        });
        LinearLayout.LayoutParams s2 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.15f);
        s2.setMarginEnd(UiKit.dp(activity, 5));
        row.addView(chaosMix, s2);

        TextView resetBtn = UiKit.makePill(activity,
                Strings.t(ar, "إلغاء", "Reset"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.ACCENT_DANGER, 11f, 9);
        resetBtn.setGravity(Gravity.CENTER);
        resetBtn.setOnClickListener(v -> {
            clearCustomSpoof(activity, runtime);
            Toast.makeText(activity, Strings.t(ar, "تمت العودة للبصمة الأصلية", "Restored real identity"), Toast.LENGTH_SHORT).show();
            refresh.run();
        });
        row.addView(resetBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.7f));
        box.addView(row);

        // Phone-Wide System Spoof + External Browser Userscript Export Row
        LinearLayout sysRow = new LinearLayout(activity);
        sysRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams srLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        srLp.topMargin = UiKit.dp(activity, 6);

        TextView sysApply = UiKit.makePill(activity,
                Strings.t(ar, "تطبيق على الهاتف كله (TZ + GPS)", "Phone-Wide TZ+GPS"),
                UiKit.BG_CARD_ALT, UiKit.ACCENT_BLUE, UiKit.ACCENT_BLUE, 10.5f, 9);
        sysApply.setGravity(Gravity.CENTER);
        sysApply.setOnClickListener(v -> applyPhoneWideViaShizuku(activity, sp, ar));
        LinearLayout.LayoutParams saLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.3f);
        saLp.setMarginEnd(UiKit.dp(activity, 5));
        sysRow.addView(sysApply, saLp);

        TextView sysReset = UiKit.makePill(activity,
                Strings.t(ar, "استعادة النظام", "Revert OS"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_SUB, 10.5f, 9);
        sysReset.setGravity(Gravity.CENTER);
        sysReset.setOnClickListener(v -> revertPhoneWideViaShizuku(activity, ar));
        LinearLayout.LayoutParams sreLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.8f);
        sreLp.setMarginEnd(UiKit.dp(activity, 5));
        sysRow.addView(sysReset, sreLp);

        TextView expJsBtn = UiKit.makePill(activity,
                Strings.t(ar, "سكربت متصفحات", "Export .user.js"),
                UiKit.BG_CARD_ALT, UiKit.ACCENT_ORANGE, UiKit.ACCENT_ORANGE, 10.5f, 9);
        expJsBtn.setGravity(Gravity.CENTER);
        expJsBtn.setOnClickListener(v -> exportPersonaUserscript(activity, sp, ar));
        sysRow.addView(expJsBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f));
        box.addView(sysRow, srLp);
    }

    public static void applyPhoneWideViaShizuku(Context ctx, SharedPreferences sp, boolean ar) {
        String tz = sp.getString(KEY_TZ_ID, "real");
        if ("real".equals(tz) || tz.isEmpty()) tz = "Europe/London";
        if (!tz.matches("[a-zA-Z0-9_/+\\-]+")) tz = "UTC";
        String lat = sp.getString(KEY_GEO_LAT, "51.5074").replaceAll("[^0-9.\\-]", "");
        String lon = sp.getString(KEY_GEO_LON, "-0.1278").replaceAll("[^0-9.\\-]", "");
        if (lat.isEmpty()) lat = "51.5074";
        if (lon.isEmpty()) lon = "-0.1278";

        String cmd = "settings put global auto_time_zone 0; "
                + "cmd alarm set-timezone " + tz + "; "
                + "appops set " + ctx.getPackageName() + " android:mock_location allow 2>/dev/null || true; "
                + "appops set com.android.shell android:mock_location allow 2>/dev/null || true; "
                + "cmd location providers add-test-provider gps --requiresNetwork --supportsAltitude 2>/dev/null || true; "
                + "cmd location providers set-test-provider-enabled gps true 2>/dev/null || true; "
                + "cmd location providers set-test-provider-location gps --location " + lat + "," + lon + " --accuracy 8; "
                + "echo PHONE_SPOOF_OK";
        final String finalTz = tz;
        final String finalLat = lat;
        final String finalLon = lon;
        ShizukuHelper sz = new ShizukuHelper(ctx);
        sz.runCommandAsync(cmd, res -> {
            Toast.makeText(ctx,
                    res.ok
                            ? Strings.t(ar, "تم تعميم الوقت والموقع على الهاتف كله: " + finalTz + " (" + finalLat + "," + finalLon + ")",
                                    "Phone-Wide TZ & Mock GPS active: " + finalTz)
                            : Strings.t(ar, "يلزم Shizuku لتغيير وقت وGPS النظام: ", "Need Shizuku: ") + res.output,
                    Toast.LENGTH_LONG).show();
            sz.destroy();
        });
    }

    public static void revertPhoneWideViaShizuku(Context ctx, boolean ar) {
        String cmd = "cmd location providers remove-test-provider gps 2>/dev/null || true; "
                + "settings put global auto_time_zone 1; "
                + "echo PHONE_REVERT_OK";
        ShizukuHelper sz = new ShizukuHelper(ctx);
        sz.runCommandAsync(cmd, res -> {
            Toast.makeText(ctx,
                    Strings.t(ar, "تمت استعادة وقت شبكة الهاتف وGPS الحقيقي", "Restored real OS timezone & GPS"),
                    Toast.LENGTH_SHORT).show();
            sz.destroy();
        });
    }

    private static void exportPersonaUserscript(Context ctx, SharedPreferences sp, boolean ar) {
        String ua = sp.getString(KEY_UA, "");
        String plat = getEffectivePlatform(ctx);
        String lang = getEffectiveLang(ctx);
        String tz = PortalPrivacyShield.getTzId(ctx);
        int off = sp.getInt(KEY_TZ_OFF, 0);
        String glVen = getEffectiveGlVendor(ctx);
        String glRen = getEffectiveGlRenderer(ctx);
        int cores = getEffectiveCores(ctx);
        int sw = getEffectiveScreenW(ctx);
        int sh = getEffectiveScreenH(ctx);

        String js = "// ==UserScript==\n"
                + "// @name         MSFVENOME Persona Spoof Guard\n"
                + "// @namespace    com.agy.devhub\n"
                + "// @version      10.1\n"
                + "// @match        *://*/*\n"
                + "// @run-at       document-start\n"
                + "// ==/UserScript==\n"
                + "(function(){'use strict';\n"
                + "const def=(o,p,fn)=>{try{Object.defineProperty(o,p,{get:fn,configurable:true});}catch(e){}};\n"
                + (plat.isEmpty() ? "" : ("def(Navigator.prototype,'platform',()=>" + quoteJs(plat) + ");\n"))
                + (ua.isEmpty() ? "" : ("def(Navigator.prototype,'userAgent',()=>" + quoteJs(ua) + ");\n"))
                + "def(Navigator.prototype,'language',()=>" + quoteJs(lang) + ");\n"
                + "def(Navigator.prototype,'hardwareConcurrency',()=>" + cores + ");\n"
                + ("real".equals(tz) ? "" : ("if(Intl&&Intl.DateTimeFormat){const ro=Intl.DateTimeFormat.prototype.resolvedOptions;Intl.DateTimeFormat.prototype.resolvedOptions=function(){const o=ro.apply(this,arguments);try{o.timeZone=" + quoteJs(tz) + ";}catch(e){}return o;};}\nDate.prototype.getTimezoneOffset=function(){return " + off + ";};\n"))
                + "const glPatch=(pr)=>{if(!pr||!pr.getParameter)return;const g=pr.getParameter;pr.getParameter=function(p){if(p===0x9245||p===0x1F00)return " + quoteJs(glVen) + ";if(p===0x9246||p===0x1F01)return " + quoteJs(glRen) + ";return g.apply(this,arguments);};};\n"
                + "if(window.WebGLRenderingContext)glPatch(WebGLRenderingContext.prototype);\n"
                + "if(window.WebGL2RenderingContext)glPatch(WebGL2RenderingContext.prototype);\n"
                + (sw > 0 ? ("def(Screen.prototype,'width',()=>" + sw + ");def(Screen.prototype,'height',()=>" + sh + ");\n") : "")
                + "})();\n";

        ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("msf_persona_userscript", js));
        try {
            File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "MSFVENOME");
            if (!dir.exists()) dir.mkdirs();
            File f = new File(dir, "msf_persona_spoof.user.js");
            try (FileOutputStream fos = new FileOutputStream(f)) {
                fos.write(js.getBytes(StandardCharsets.UTF_8));
            }
            Toast.makeText(ctx, Strings.t(ar,
                    "تم نسخ السكربت وحفظه في Download/MSFVENOME/msf_persona_spoof.user.js",
                    "Userscript copied & saved to Download/MSFVENOME/msf_persona_spoof.user.js"), Toast.LENGTH_LONG).show();
        } catch (Throwable t) {
            Toast.makeText(ctx, Strings.t(ar, "تم نسخ Userscript للحافظة", "Userscript copied to clipboard"), Toast.LENGTH_SHORT).show();
        }
    }

    private static String quoteJs(String s) {
        if (s == null) return "\"\"";
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    private static void buildPresetsTab(
            Activity activity, GeckoRuntime runtime, SharedPreferences sp, LinearLayout host, boolean ar, Runnable refresh
    ) {
        String activeId = getActivePersonaId(activity);
        for (PersonaPreset p : PRESETS) {
            boolean sel = p.id.equals(activeId);
            String title = "[" + p.category.toUpperCase(Locale.ROOT) + "]  " + (ar ? p.nameAr : p.nameEn);
            String sub = "UA+Fonts: " + p.fontPack.toUpperCase(Locale.ROOT)
                    + " | " + p.tzId + " | " + p.lang + " | " + p.screenW + "x" + p.screenH;
            LinearLayout row = UiKit.makeOptionRow(activity, title, sub, sel, UiKit.ACCENT_GREEN);
            row.setOnClickListener(v -> {
                applyPersona(activity, p, runtime);
                Toast.makeText(activity, Strings.t(ar,
                        "تم تفعيل البروفايل: " + p.nameAr,
                        "Applied Persona: " + p.nameEn), Toast.LENGTH_SHORT).show();
                refresh.run();
            });
            host.addView(row);
        }
    }

    private static void buildMixerTab(
            Activity activity, GeckoRuntime runtime, SharedPreferences sp, LinearLayout host, boolean ar, Runnable refresh
    ) {
        // 1. OS / User-Agent Selector
        addLabel(activity, host, Strings.t(ar, "1. نظام التشغيل و User-Agent", "1. OS & User-Agent Header"));
        String curUa = getEffectiveUserAgent(activity);
        for (PersonaPreset p : PRESETS) {
            boolean sel = p.ua.equals(curUa);
            LinearLayout r = UiKit.makeOptionRow(activity,
                    p.platform + " — " + (ar ? p.nameAr.split("—")[0].trim() : p.nameEn.split("—")[0].trim()),
                    p.ua, sel, UiKit.ACCENT_BLUE);
            r.setOnClickListener(v -> {
                sp.edit()
                        .putString(KEY_PERSONA_ID, "custom_mix")
                        .putString(KEY_UA, p.ua)
                        .putBoolean(KEY_DESKTOP, p.desktop)
                        .putString(KEY_PLATFORM, p.platform)
                        .putBoolean("shield_raw_browsing", false)
                        .putBoolean("shield_cf_bypass", false)
                        .apply();
                PortalPrivacyShield.applyRuntimeSettings(activity, runtime);
                refresh.run();
            });
            host.addView(r);
        }

        // 2. OS Font Pack
        addLabel(activity, host, Strings.t(ar, "2. حزمة الخطوط المكشوفة (Fonts Spoof)", "2. System Font Pack Allowlist"));
        String curFp = getEffectiveFontPack(activity);
        for (String[] fp : FONT_PACKS) {
            boolean sel = fp[0].equals(curFp);
            LinearLayout r = UiKit.makeOptionRow(activity, fp[1], null, sel, UiKit.ACCENT_PURPLE);
            r.setOnClickListener(v -> {
                sp.edit().putString(KEY_PERSONA_ID, "custom_mix").putString(KEY_FONT_PACK, fp[0]).apply();
                PortalPrivacyShield.applyRuntimeSettings(activity, runtime);
                refresh.run();
            });
            host.addView(r);
        }

        // 3. Timezone + Geo + Language Region
        addLabel(activity, host, Strings.t(ar, "3. المنطقة الزمنية والموقع واللغة", "3. Timezone, GPS Coordinates & Language"));
        String curTz = PortalPrivacyShield.getTzId(activity);
        for (String[] reg : REGION_POOL) {
            boolean sel = reg[0].equals(curTz);
            LinearLayout r = UiKit.makeOptionRow(activity,
                    reg[2] + "  (" + reg[0] + ")",
                    "Lang: " + reg[5] + "  |  GPS: " + reg[3] + ", " + reg[4],
                    sel, UiKit.ACCENT_GREEN);
            r.setOnClickListener(v -> {
                sp.edit()
                        .putString(KEY_PERSONA_ID, "custom_mix")
                        .putString(KEY_TZ_ID, reg[0])
                        .putInt(KEY_TZ_OFF, Integer.parseInt(reg[1]))
                        .putString(KEY_GEO_MODE, "spoof")
                        .putString(KEY_GEO_NAME, reg[2])
                        .putString(KEY_GEO_LAT, reg[3])
                        .putString(KEY_GEO_LON, reg[4])
                        .putString(KEY_LANG, reg[5])
                        .putBoolean("shield_uniform_lang", true)
                        .apply();
                PortalPrivacyShield.applyRuntimeSettings(activity, runtime);
                refresh.run();
            });
            host.addView(r);
        }

        // 4. WebGL GPU
        addLabel(activity, host, Strings.t(ar, "4. كرت الشاشة (WebGL Vendor/Renderer)", "4. WebGL GPU Mask"));
        String curRen = getEffectiveGlRenderer(activity);
        for (String[] gpu : GPU_POOL) {
            boolean sel = gpu[2].equals(curRen);
            LinearLayout r = UiKit.makeOptionRow(activity, gpu[1] + " (" + gpu[0].toUpperCase(Locale.ROOT) + ")", gpu[2], sel, UiKit.ACCENT_ORANGE);
            r.setOnClickListener(v -> {
                sp.edit()
                        .putString(KEY_PERSONA_ID, "custom_mix")
                        .putBoolean("shield_webgl_mask", true)
                        .putString(KEY_GL_VENDOR, gpu[1])
                        .putString(KEY_GL_RENDERER, gpu[2])
                        .apply();
                PortalPrivacyShield.applyRuntimeSettings(activity, runtime);
                refresh.run();
            });
            host.addView(r);
        }

        // 5. Screen & Cores
        addLabel(activity, host, Strings.t(ar, "5. أبعاد الشاشة وأنوية المعالج", "5. Screen Dimensions & CPU Cores"));
        int curSw = getEffectiveScreenW(activity);
        for (String[] scr : SCREEN_POOL) {
            boolean sel = Integer.parseInt(scr[1]) == curSw;
            LinearLayout r = UiKit.makeOptionRow(activity,
                    scr[0] + " (" + scr[1] + "x" + scr[2] + " @" + scr[3] + "x)", null, sel, UiKit.ACCENT_BLUE);
            r.setOnClickListener(v -> {
                sp.edit()
                        .putString(KEY_PERSONA_ID, "custom_mix")
                        .putBoolean("shield_screen_norm", true)
                        .putInt(KEY_SW, Integer.parseInt(scr[1]))
                        .putInt(KEY_SH, Integer.parseInt(scr[2]))
                        .putFloat(KEY_DPR, Float.parseFloat(scr[3]))
                        .apply();
                PortalPrivacyShield.applyRuntimeSettings(activity, runtime);
                refresh.run();
            });
            host.addView(r);
        }
    }

    private static void buildVerifyTab(
            Activity activity, LinearLayout host, boolean ar, AlertDialog[] holder, java.util.function.Consumer<String> onOpenUrl
    ) {
        String[][] sites = {
                {"CreepJS (Deep Fingerprint Consistency)", "https://abrahamjuliot.github.io/creepjs/"},
                {"BrowserLeaks WebGL & Fonts", "https://browserleaks.com/webgl"},
                {"BrowserLeaks JavaScript & TZ", "https://browserleaks.com/javascript"},
                {"CoverYourTracks (EFF)", "https://coveryourtracks.eff.org/"},
                {"Whoer / IP + TZ + DNS Check", "https://whoer.net/"}
        };
        for (String[] s : sites) {
            LinearLayout row = UiKit.makeOptionRow(activity, s[0], s[1], false, UiKit.ACCENT_BLUE);
            row.setOnClickListener(v -> {
                if (holder[0] != null) holder[0].dismiss();
                if (onOpenUrl != null) onOpenUrl.accept(s[1]);
            });
            host.addView(row);
        }
    }

    private static boolean isPersonaCoherent(String plat, String fontPack, String glRen) {
        if (plat.isEmpty() || fontPack.isEmpty()) return true;
        if ("Win32".equals(plat) && !"win".equals(fontPack)) return false;
        if ("MacIntel".equals(plat) && !"mac".equals(fontPack)) return false;
        if ("Linux x86_64".equals(plat) && !"linux".equals(fontPack)) return false;
        if ("Linux armv8l".equals(plat) && !"android".equals(fontPack)) return false;
        if ("iPhone".equals(plat) && !"ios".equals(fontPack)) return false;
        if ("Win32".equals(plat) && (glRen.contains("Apple") || glRen.contains("Adreno") || glRen.contains("Mali"))) return false;
        if ("MacIntel".equals(plat) && (glRen.contains("Direct3D11") || glRen.contains("Adreno") || glRen.contains("Mali"))) return false;
        return true;
    }

    private static void addLabel(Context ctx, LinearLayout parent, String txt) {
        TextView tv = new TextView(ctx);
        tv.setText(txt);
        tv.setTextColor(UiKit.ACCENT_BLUE);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setPadding(0, UiKit.dp(ctx, 10), 0, UiKit.dp(ctx, 5));
        parent.addView(tv);
    }

    private static double parseDouble(String s, double fb) {
        try {
            return Double.parseDouble(s);
        } catch (Throwable ignored) {
            return fb;
        }
    }
}
