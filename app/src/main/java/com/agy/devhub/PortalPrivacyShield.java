package com.agy.devhub;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.util.TypedValue;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;
import org.mozilla.geckoview.ContentBlocking;
import org.mozilla.geckoview.GeckoResult;
import org.mozilla.geckoview.GeckoRuntime;
import org.mozilla.geckoview.GeckoRuntimeSettings;
import org.mozilla.geckoview.GeckoSession;
import org.mozilla.geckoview.WebExtension;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Advanced Browser Fingerprint & Tracker Shield for GeckoView:
 * - C++ ResistFingerprinting (RFP) + FDLIBM deterministic math + HTTPS-Only + LAN Tracker Block
 * - dFPI Total Cookie Protection + Strict AntiTracking (Ad/Analytic/Social/Crypto/FP/STP/Email)
 * - Browser-level DNS-over-HTTPS (Mullvad AdBlock / AdGuard / Quad9 / Cloudflare)
 * - Built-in WebExtension (msf_shield) running document_start across all frames + webRequest blocking
 *   fed by live always-updated FilterListManager rules (EasyPrivacy, Peter Lowe, AdGuard, HaGeZi, StevenBlack)
 */
public final class PortalPrivacyShield {

    private static final String PREFS = "devhub_prefs";
    private static final String EXT_ID = "msf_shield@msfvenome.local";
    private static final String EXT_LOC = "resource://android/assets/msf_shield/";

    private static final String KEY_RFP = "shield_rfp_enabled";
    private static final String KEY_WEBRTC = "shield_webrtc_block";
    private static final String KEY_GEO_MODE = "shield_geo_mode";
    private static final String KEY_GEO_LAT = "shield_geo_lat";
    private static final String KEY_GEO_LON = "shield_geo_lon";
    private static final String KEY_GEO_NAME = "shield_geo_name";
    private static final String KEY_TZ_ID = "shield_tz_id";
    private static final String KEY_TZ_OFFSET = "shield_tz_offset";
    private static final String KEY_HW_SPOOF = "shield_hw_spoof";
    private static final String KEY_WEBGL_MASK = "shield_webgl_mask";
    private static final String KEY_SCREEN_NORM = "shield_screen_norm";
    private static final String KEY_UNIFORM_LANG = "shield_uniform_lang";
    private static final String KEY_WEBFONTS_BLOCK = "shield_block_webfonts";
    private static final String KEY_NOISE_MODE = "shield_canvas_audio_noise";
    private static final String KEY_HTTPS_ONLY = "shield_https_only";
    private static final String KEY_DOH_MODE = "shield_doh_mode"; // mullvad_adblock, adguard, quad9, cf_sec, off
    private static final String KEY_RAW_MODE = "shield_raw_browsing";
    private static final String KEY_CF_BYPASS = "shield_cf_bypass";
    private static final String KEY_PROXY_ENABLED = "shield_proxy_enabled";
    private static final String KEY_PROXY_TYPE = "shield_proxy_type"; // socks | http
    private static final String KEY_PROXY_HOST = "shield_proxy_host";
    private static final String KEY_PROXY_PORT = "shield_proxy_port";
    private static final String KEY_SITE_RULES_JSON = "shield_site_rules_json";

    private static volatile int sessionNoiseSeed = generateNewSeed();
    private static WebExtension.Port activeExtPort;
    private static Runnable onBlockedUiCallback;

    private static int generateNewSeed() {
        int s = (int) ((System.nanoTime() ^ System.currentTimeMillis() ^ 0x5F3759DF) & 0x7FFFFFFF);
        return s == 0 ? 48271 : s;
    }

    public static void rotateSessionNoiseSeed() {
        sessionNoiseSeed = generateNewSeed();
    }

    public static void resetNetworkOverrides(Context ctx) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putBoolean(KEY_PROXY_ENABLED, false)
                .putString(KEY_DOH_MODE, "off")
                .putBoolean(KEY_HTTPS_ONLY, false)
                .apply();
    }

    public static boolean isRawBrowsingEnabled(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_RAW_MODE, false);
    }

    public static void setRawBrowsingEnabled(Context ctx, boolean raw) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_RAW_MODE, raw).apply();
    }

    public static boolean isCfBypassEnabled(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_CF_BYPASS, true);
    }

    public static void setCfBypassEnabled(Context ctx, boolean enabled) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_CF_BYPASS, enabled).apply();
    }

    public static boolean hasActivePort() {
        return activeExtPort != null;
    }

    public static void sendBridgeMessage(JSONObject msg) {
        WebExtension.Port p = activeExtPort;
        if (p != null && msg != null) {
            p.postMessage(msg);
        }
    }

    public static boolean isProxyEnabled(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_PROXY_ENABLED, false);
    }

    public static void setProxyConfig(Context ctx, boolean enabled, String type, String host, int port) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putBoolean(KEY_PROXY_ENABLED, enabled)
                .putString(KEY_PROXY_TYPE, "http".equalsIgnoreCase(type) ? "http" : "socks")
                .putString(KEY_PROXY_HOST, host != null && !host.trim().isEmpty() ? host.trim() : "127.0.0.1")
                .putInt(KEY_PROXY_PORT, port > 0 && port <= 65535 ? port : 9050)
                .apply();
    }

    public static String getProxySummary(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (!sp.getBoolean(KEY_PROXY_ENABLED, false)) return "OFF";
        String type = sp.getString(KEY_PROXY_TYPE, "socks").toUpperCase(Locale.ROOT);
        String host = sp.getString(KEY_PROXY_HOST, "127.0.0.1");
        int port = sp.getInt(KEY_PROXY_PORT, 9050);
        return type + " " + host + ":" + port;
    }

    public static JSONObject getSiteRulesJson(Context ctx) {
        try {
            return new JSONObject(ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_SITE_RULES_JSON, "{}"));
        } catch (Throwable ignored) {
            return new JSONObject();
        }
    }

    public static String getSiteRule(Context ctx, String host) {
        if (host == null || host.trim().isEmpty()) return "";
        return getSiteRulesJson(ctx).optString(host.toLowerCase(Locale.ROOT), "");
    }

    public static void setSiteRule(Context ctx, String host, String mode) {
        if (host == null || host.trim().isEmpty()) return;
        try {
            JSONObject obj = getSiteRulesJson(ctx);
            String h = host.toLowerCase(Locale.ROOT);
            if (mode == null || mode.isEmpty()) obj.remove(h);
            else obj.put(h, mode);
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit().putString(KEY_SITE_RULES_JSON, obj.toString()).apply();
            syncExtensionState(ctx);
        } catch (Throwable ignored) {
        }
    }

    public static void applyNormalSafeDefaults(Context ctx) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putBoolean(KEY_RAW_MODE, false)
                .putBoolean(KEY_CF_BYPASS, true)
                .putBoolean(KEY_RFP, false)
                .putBoolean(KEY_WEBRTC, false)
                .putBoolean(KEY_WEBGL_MASK, false)
                .putBoolean(KEY_SCREEN_NORM, false)
                .putBoolean(KEY_UNIFORM_LANG, false)
                .putBoolean(KEY_HW_SPOOF, false)
                .putBoolean(KEY_HTTPS_ONLY, false)
                .putBoolean(KEY_NOISE_MODE, false)
                .putBoolean(KEY_WEBFONTS_BLOCK, false)
                .putString(KEY_TZ_ID, "real")
                .putInt(KEY_TZ_OFFSET, 0)
                .putString(KEY_GEO_MODE, "real")
                .putString(KEY_DOH_MODE, "off")
                .putString(PortalExtrasHelper.KEY_UA_PROFILE, "mobile")
                .apply();
    }

    public static String resolvePlatformForUa(String uaProfile) {
        if ("linux".equals(uaProfile)) return "Linux x86_64";
        if ("win".equals(uaProfile) || "rfp_win".equals(uaProfile)) return "Win32";
        if ("iphone".equals(uaProfile)) return "iPhone";
        return "Linux armv8l";
    }

    private PortalPrivacyShield() {
    }

    public static boolean isRfpEnabled(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_RFP, false);
    }

    public static boolean isWebRtcBlocked(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_WEBRTC, false);
    }

    public static String getGeoMode(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_GEO_MODE, "real");
    }

    public static String getGeoName(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_GEO_NAME, "Real GPS");
    }

    public static String getTzId(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_TZ_ID, "real");
    }

    public static boolean isHwSpoofEnabled(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_HW_SPOOF, false);
    }

    public static boolean isWebGlMasked(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_WEBGL_MASK, false);
    }

    public static boolean isScreenNormalized(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_SCREEN_NORM, false);
    }

    public static boolean isUniformLang(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_UNIFORM_LANG, false);
    }

    public static boolean isWebFontsBlocked(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_WEBFONTS_BLOCK, false);
    }

    public static boolean isAggressiveNoise(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_NOISE_MODE, false);
    }

    public static boolean isHttpsOnly(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_HTTPS_ONLY, false);
    }

    public static String getDohMode(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_DOH_MODE, "off");
    }

    public static void applyRuntimeSettings(Context ctx, GeckoRuntime runtime) {
        if (runtime == null) return;
        try {
            boolean rawMode = isRawBrowsingEnabled(ctx);
            boolean cfBypass = isCfBypassEnabled(ctx);
            GeckoRuntimeSettings gs = runtime.getSettings();
            ContentBlocking.Settings cb = gs.getContentBlocking();

            if (rawMode) {
                gs.setFingerprintingProtection(false);
                gs.setFingerprintingProtectionPrivateBrowsing(false);
                gs.setBaselineFingerprintingProtection(false);
                gs.setFdlibmMathEnabled(false);
                gs.setWebFontsEnabled(true);
                gs.setLnaBlocking(false);
                gs.setLnaBlockTrackers(false);
                gs.setCookieBehaviorOptInPartitioning(false);
                gs.setCookieBehaviorOptInPartitioningPBM(false);
                gs.setGlobalPrivacyControl(false);
                gs.setAllowInsecureConnections(GeckoRuntimeSettings.ALLOW_ALL);
                gs.setTrustedRecursiveResolverMode(GeckoRuntimeSettings.TRR_MODE_OFF);

                cb.setAntiTracking(ContentBlocking.AntiTracking.NONE);
                cb.setEnhancedTrackingProtectionLevel(ContentBlocking.EtpLevel.NONE);
                cb.setStrictSocialTrackingProtection(false);
                cb.setEmailTrackerBlockingPrivateBrowsing(false);
                cb.setQueryParameterStrippingEnabled(false);
                cb.setQueryParameterStrippingPrivateBrowsingEnabled(false);
                cb.setQueryParameterStrippingStripList(new String[0]);
                cb.setCookieBehavior(ContentBlocking.CookieBehavior.ACCEPT_ALL);
                cb.setCookieBehaviorPrivateMode(ContentBlocking.CookieBehavior.ACCEPT_ALL);
                cb.setCookiePurging(false);
                cb.setBounceTrackingProtectionMode(
                        ContentBlocking.BounceTrackingProtectionMode.BOUNCE_TRACKING_PROTECTION_MODE_DISABLED);
            } else if (cfBypass) {
                // Disable ONLY the protections that break Cloudflare Turnstile / Interactive Challenge
                // while keeping 55k Tracker/Ad Shield, Query Strip, and DoH active!
                String dohMode = getDohMode(ctx);
                gs.setFingerprintingProtection(false);
                gs.setFingerprintingProtectionPrivateBrowsing(false);
                gs.setBaselineFingerprintingProtection(false);
                gs.setFdlibmMathEnabled(false);
                gs.setWebFontsEnabled(true);
                gs.setLnaBlocking(false);
                gs.setLnaBlockTrackers(false);
                gs.setCookieBehaviorOptInPartitioning(false);
                gs.setCookieBehaviorOptInPartitioningPBM(false);
                gs.setGlobalPrivacyControl(false);
                gs.setAllowInsecureConnections(GeckoRuntimeSettings.ALLOW_ALL);

                String dohUri = resolveDohUri(dohMode);
                if (dohUri != null) {
                    gs.setTrustedRecursiveResolverExcludedDomains(Arrays.asList("127.0.0.1", "localhost"));
                    gs.setTrustedRecursiveResolverUri(dohUri);
                    gs.setTrustedRecursiveResolverMode(GeckoRuntimeSettings.TRR_MODE_FIRST);
                } else {
                    gs.setTrustedRecursiveResolverMode(GeckoRuntimeSettings.TRR_MODE_OFF);
                }

                cb.setAntiTracking(ContentBlocking.AntiTracking.NONE);
                cb.setEnhancedTrackingProtectionLevel(ContentBlocking.EtpLevel.NONE);
                cb.setStrictSocialTrackingProtection(false);
                cb.setEmailTrackerBlockingPrivateBrowsing(false);
                boolean stripClean = PrivacySecuritySuite.isCleanLinksEnabled(ctx);
                cb.setQueryParameterStrippingEnabled(stripClean);
                cb.setQueryParameterStrippingPrivateBrowsingEnabled(stripClean);
                cb.setQueryParameterStrippingStripList(stripClean
                        ? PrivacySecuritySuite.TRACKING_QUERY_PARAMS
                        : new String[0]);
                cb.setCookieBehavior(ContentBlocking.CookieBehavior.ACCEPT_ALL);
                cb.setCookieBehaviorPrivateMode(ContentBlocking.CookieBehavior.ACCEPT_ALL);
                cb.setCookiePurging(false);
                cb.setBounceTrackingProtectionMode(
                        ContentBlocking.BounceTrackingProtectionMode.BOUNCE_TRACKING_PROTECTION_MODE_DISABLED);
            } else {
                boolean rfp = isRfpEnabled(ctx);
                boolean blockFonts = isWebFontsBlocked(ctx);
                boolean httpsOnly = isHttpsOnly(ctx);
                String dohMode = getDohMode(ctx);

                gs.setFingerprintingProtection(rfp);
                gs.setFingerprintingProtectionPrivateBrowsing(rfp);
                gs.setBaselineFingerprintingProtection(rfp);
                gs.setFdlibmMathEnabled(true);
                gs.setWebFontsEnabled(!blockFonts);
                gs.setLnaBlocking(true);
                gs.setLnaBlockTrackers(true);
                gs.setCookieBehaviorOptInPartitioning(true);
                gs.setCookieBehaviorOptInPartitioningPBM(true);
                gs.setGlobalPrivacyControl(true);
                gs.setPostQuantumKeyExchangeEnabled(true);
                gs.setCertificateTransparencyMode(2);
                gs.setAllowInsecureConnections(httpsOnly
                        ? GeckoRuntimeSettings.HTTPS_ONLY
                        : GeckoRuntimeSettings.ALLOW_ALL);

                // Browser-level Encrypted DNS-over-HTTPS (TRR)
                String dohUri = resolveDohUri(dohMode);
                if (dohUri != null) {
                    gs.setTrustedRecursiveResolverExcludedDomains(Arrays.asList("127.0.0.1", "localhost"));
                    gs.setTrustedRecursiveResolverUri(dohUri);
                    gs.setTrustedRecursiveResolverMode(
                            NetworkLeakAuditorDialog.isStrictDohOnly(ctx)
                                    ? GeckoRuntimeSettings.TRR_MODE_ONLY
                                    : GeckoRuntimeSettings.TRR_MODE_FIRST);
                } else {
                    gs.setTrustedRecursiveResolverMode(GeckoRuntimeSettings.TRR_MODE_OFF);
                }

                // Maximum ContentBlocking & dFPI Cookie Isolation
                cb.setAntiTracking(ContentBlocking.AntiTracking.STRICT
                        | ContentBlocking.AntiTracking.STP
                        | ContentBlocking.AntiTracking.EMAIL);
                cb.setEnhancedTrackingProtectionLevel(ContentBlocking.EtpLevel.STRICT);
                cb.setStrictSocialTrackingProtection(true);
                cb.setEmailTrackerBlockingPrivateBrowsing(true);
                boolean stripClean = PrivacySecuritySuite.isCleanLinksEnabled(ctx);
                cb.setQueryParameterStrippingEnabled(stripClean);
                cb.setQueryParameterStrippingPrivateBrowsingEnabled(stripClean);
                cb.setQueryParameterStrippingStripList(stripClean
                        ? PrivacySecuritySuite.TRACKING_QUERY_PARAMS
                        : new String[0]);
                cb.setCookieBehavior(ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY_AND_ISOLATE_OTHERS);
                cb.setCookieBehaviorPrivateMode(ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY_AND_ISOLATE_OTHERS);
                cb.setCookiePurging(true);
                cb.setBounceTrackingProtectionMode(
                        ContentBlocking.BounceTrackingProtectionMode.BOUNCE_TRACKING_PROTECTION_MODE_ENABLED);
            }
        } catch (Throwable ignored) {
        }
        syncExtensionState(ctx);
    }

    private static String resolveDohUri(String mode) {
        if ("mullvad_adblock".equals(mode)) return "https://adblock.dns.mullvad.net/dns-query";
        if ("adguard".equals(mode)) return "https://dns.adguard-dns.com/dns-query";
        if ("quad9".equals(mode)) return "https://dns.quad9.net/dns-query";
        if ("cf_sec".equals(mode)) return "https://security.cloudflare-dns.com/dns-query";
        return null;
    }

    public static void installAndSyncExtension(Context ctx, GeckoRuntime runtime, Runnable onBlockedUpdate) {
        if (runtime == null) return;
        onBlockedUiCallback = onBlockedUpdate;
        final Context appCtx = ctx.getApplicationContext();

        try {
            runtime.getWebExtensionController()
                    .ensureBuiltIn(EXT_LOC, EXT_ID)
                    .accept(ext -> {
                        if (ext == null) return;
                        try {
                            runtime.getWebExtensionController().setAllowedInPrivateBrowsing(ext, true);
                        } catch (Throwable ignored) {
                        }
                        ext.setMessageDelegate(new WebExtension.MessageDelegate() {
                            @Override
                            public void onConnect(WebExtension.Port port) {
                                activeExtPort = port;
                                port.setDelegate(new WebExtension.PortDelegate() {
                                    @Override
                                    public void onPortMessage(Object message, WebExtension.Port p) {
                                        if (message instanceof JSONObject) {
                                            JSONObject obj = (JSONObject) message;
                                            String type = obj.optString("type");
                                            if ("blocked".equals(type)) {
                                                FilterListManager.get(appCtx).recordBlockedHit(
                                                        obj.optString("host", ""),
                                                        obj.optString("kind", "TRACKER")
                                                );
                                                if (onBlockedUiCallback != null) {
                                                    onBlockedUiCallback.run();
                                                }
                                            } else if ("cookies_captured".equals(type) || "cookies_restored".equals(type)) {
                                                CookieVaultHelper.handleExtensionBridgeMessage(appCtx, obj);
                                            } else if ("devtools_dump".equals(type)) {
                                                MiniDevToolsDialog.handleBridgeMessage(obj);
                                            } else if ("login_captured".equals(type)) {
                                                EncryptedVaultDialog.autoCaptureFromBrowser(appCtx, obj);
                                            }
                                        }
                                    }

                                    @Override
                                    public void onDisconnect(WebExtension.Port p) {
                                        if (activeExtPort == p) activeExtPort = null;
                                    }
                                });
                                syncExtensionState(appCtx);
                            }
                        }, "msf_shield");
                    });
        } catch (Throwable ignored) {
        }

        // Background 24h auto-update check for filter lists
        FilterListManager.get(appCtx).autoUpdateIfStaleAsync(() -> syncExtensionState(appCtx));
    }

    public static void syncExtensionState(Context ctx) {
        WebExtension.Port port = activeExtPort;
        if (port == null) return;
        try {
            SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            FilterListManager flm = FilterListManager.get(ctx);
            boolean rawMode = isRawBrowsingEnabled(ctx);
            boolean cfBypass = !rawMode && isCfBypassEnabled(ctx);
            boolean disableFpHooks = rawMode || cfBypass;
            String uaProf = sp.getString(PortalExtrasHelper.KEY_UA_PROFILE, "rfp_android");
            boolean deskUa = "rfp_win".equals(uaProf)
                    || "win".equals(uaProf)
                    || "linux".equals(uaProf);

            JSONObject shield = new JSONObject();
            shield.put("rawMode", rawMode);
            shield.put("cfBypass", cfBypass);
            shield.put("blockWebRtc", !disableFpHooks && isWebRtcBlocked(ctx));
            shield.put("geoMode", disableFpHooks ? "real" : getGeoMode(ctx));
            shield.put("geoLat", parseDouble(sp.getString(KEY_GEO_LAT, "47.3769"), 47.3769));
            shield.put("geoLon", parseDouble(sp.getString(KEY_GEO_LON, "8.5417"), 8.5417));
            shield.put("tzId", disableFpHooks ? "real" : getTzId(ctx));
            shield.put("tzOffset", sp.getInt(KEY_TZ_OFFSET, 0));
            shield.put("hwSpoof", !disableFpHooks && isHwSpoofEnabled(ctx));
            shield.put("maskWebGl", !disableFpHooks && isWebGlMasked(ctx));
            String customUa = FingerprintSpoofStudio.getEffectiveUserAgent(ctx);
            String customPlat = FingerprintSpoofStudio.getEffectivePlatform(ctx);
            int customSw = FingerprintSpoofStudio.getEffectiveScreenW(ctx);
            int customSh = FingerprintSpoofStudio.getEffectiveScreenH(ctx);
            float customDpr = FingerprintSpoofStudio.getEffectiveDpr(ctx);

            shield.put("screenNormalize", !disableFpHooks && isScreenNormalized(ctx));
            shield.put("screenMode", (deskUa || (!customUa.isEmpty() && FingerprintSpoofStudio.isDesktopMode(ctx))) ? "desktop" : "mobile");
            shield.put("screenW", customSw);
            shield.put("screenH", customSh);
            shield.put("screenDpr", customDpr > 0 ? customDpr : (deskUa ? 1.0f : 2.0f));
            shield.put("uaProfile", uaProf);
            shield.put("customUa", disableFpHooks ? "" : customUa);
            shield.put("platform", !customPlat.isEmpty() ? customPlat : resolvePlatformForUa(uaProf));
            shield.put("lang", FingerprintSpoofStudio.getEffectiveLang(ctx));
            shield.put("hwCores", FingerprintSpoofStudio.getEffectiveCores(ctx));
            shield.put("webglVendor", FingerprintSpoofStudio.getEffectiveGlVendor(ctx));
            shield.put("webglRenderer", FingerprintSpoofStudio.getEffectiveGlRenderer(ctx));
            shield.put("fontPack", disableFpHooks ? "" : FingerprintSpoofStudio.getEffectiveFontPack(ctx));
            shield.put("sessionSeed", sessionNoiseSeed);
            shield.put("uniformLang", !disableFpHooks && isUniformLang(ctx));
            shield.put("maskCanvasNoise", !disableFpHooks && isAggressiveNoise(ctx));
            shield.put("maskAudioNoise", !disableFpHooks && isAggressiveNoise(ctx));
            shield.put("cosmeticHide", !rawMode && !cfBypass && flm.isBlockerEnabled());

            JSONArray white = new JSONArray();
            for (String w : flm.getWhitelist()) white.put(w);

            JSONObject proxyObj = new JSONObject();
            proxyObj.put("enabled", !rawMode && isProxyEnabled(ctx));
            proxyObj.put("type", sp.getString(KEY_PROXY_TYPE, "socks"));
            proxyObj.put("host", sp.getString(KEY_PROXY_HOST, "127.0.0.1"));
            proxyObj.put("port", sp.getInt(KEY_PROXY_PORT, 9050));
            proxyObj.put("proxyDNS", true);

            JSONObject cfgMsg = new JSONObject();
            cfgMsg.put("type", "config");
            cfgMsg.put("rawMode", rawMode);
            cfgMsg.put("cfBypass", cfBypass);
            cfgMsg.put("blockerEnabled", !rawMode && flm.isBlockerEnabled());
            cfgMsg.put("stripParams", !rawMode && PrivacySecuritySuite.isCleanLinksEnabled(ctx));
            cfgMsg.put("blockBeacons", !disableFpHooks);
            cfgMsg.put("uniformHeaders", !disableFpHooks && isUniformLang(ctx));
            cfgMsg.put("trimReferer", !disableFpHooks);
            cfgMsg.put("stripClientHints", !disableFpHooks);
            cfgMsg.put("proxy", proxyObj);
            cfgMsg.put("siteRules", getSiteRulesJson(ctx));
            cfgMsg.put("shield", shield);
            cfgMsg.put("whitelist", white);
            port.postMessage(cfgMsg);

            // Stream filter domains in clean chunks so Binder never overflows
            List<String> all = flm.getDomainsForExtensionSync();
            final int chunkSz = 6000;
            for (int i = 0; i < all.size(); i += chunkSz) {
                int end = Math.min(i + chunkSz, all.size());
                JSONArray arr = new JSONArray();
                for (int j = i; j < end; j++) arr.put(all.get(j));
                JSONObject rMsg = new JSONObject();
                rMsg.put("type", "rules_chunk");
                rMsg.put("reset", i == 0);
                rMsg.put("domains", arr);
                port.postMessage(rMsg);
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * Legacy fallback kept as a light reinforcement on top of document_start WebExtension.
     */
    public static void injectSpoofScript(Context ctx, GeckoSession session) {
        syncExtensionState(ctx);
    }

    public static void showDialog(
            Activity activity,
            GeckoRuntime runtime,
            boolean ar,
            java.util.function.Consumer<String> onOpenVerifyUrl,
            Runnable onApplied
    ) {
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);
        SharedPreferences sp = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        FilterListManager flm = FilterListManager.get(activity);
        final AlertDialog[] holder = new AlertDialog[1];
        final int[] subTab = {0}; // 0 = Fingerprint Shield, 1 = Filter Lists & Trackers

        LinearLayout tabRow = new LinearLayout(activity);
        tabRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams trLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        trLp.bottomMargin = UiKit.dp(activity, 10);
        tabRow.setLayoutParams(trLp);

        TextView tabFp = UiKit.makePill(activity, Strings.t(ar, "درع البصمة والتزييف", "Fingerprint Shield"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 11.5f, 10);
        LinearLayout.LayoutParams t1Lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        t1Lp.setMarginEnd(UiKit.dp(activity, 6));
        tabRow.addView(tabFp, t1Lp);

        TextView tabRules = UiKit.makePill(activity, Strings.t(ar, "قواعد الحجب المحدثة", "Filter Lists & Rules"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_SUB, 11.5f, 10);
        tabRow.addView(tabRules, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        body.addView(tabRow);

        LinearLayout contentHost = new LinearLayout(activity);
        contentHost.setOrientation(LinearLayout.VERTICAL);
        body.addView(contentHost);

        Runnable[] rebuild = new Runnable[1];
        rebuild[0] = () -> {
            tabFp.setBackground(UiKit.rippleRound(activity, subTab[0] == 0 ? UiKit.ACCENT_BLUE : UiKit.BG_CARD_ALT,
                    subTab[0] == 0 ? Color.TRANSPARENT : UiKit.BORDER, 10));
            tabFp.setTextColor(subTab[0] == 0 ? Color.WHITE : UiKit.TEXT_SUB);
            tabRules.setBackground(UiKit.rippleRound(activity, subTab[0] == 1 ? UiKit.ACCENT_BLUE : UiKit.BG_CARD_ALT,
                    subTab[0] == 1 ? Color.TRANSPARENT : UiKit.BORDER, 10));
            tabRules.setTextColor(subTab[0] == 1 ? Color.WHITE : UiKit.TEXT_SUB);

            contentHost.removeAllViews();
            if (subTab[0] == 0) {
                buildFingerprintTab(activity, contentHost, sp, runtime, ar, holder, onOpenVerifyUrl, () -> {
                    applyRuntimeSettings(activity, runtime);
                    if (onApplied != null) onApplied.run();
                    rebuild[0].run();
                });
            } else {
                buildFilterListsTab(activity, contentHost, flm, ar, () -> {
                    syncExtensionState(activity);
                    if (onApplied != null) onApplied.run();
                    rebuild[0].run();
                });
            }
        };

        tabFp.setOnClickListener(v -> {
            subTab[0] = 0;
            rebuild[0].run();
        });
        tabRules.setOnClickListener(v -> {
            subTab[0] = 1;
            rebuild[0].run();
        });

        rebuild[0].run();

        holder[0] = UiKit.showStyledModal(
                activity,
                Strings.t(ar, "درع البصمة وقواعد الحجب", "Fingerprint & Filter Shield"),
                Strings.t(ar, "حماية شاملة من التتبع وتوحيد البصمة ضد CreepJS و CoverYourTracks",
                        "Document-start anti-fingerprinting & live updating tracker filter lists"),
                body,
                Strings.t(ar, "إغلاق", "Close")
        );
        if (holder[0].getWindow() != null) {
            holder[0].getWindow().clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
        }
    }

    private static void buildFingerprintTab(
            Activity activity, LinearLayout body, SharedPreferences sp, GeckoRuntime runtime,
            boolean ar, AlertDialog[] holder, java.util.function.Consumer<String> onOpenUrl, Runnable refresh
    ) {
        boolean cfOn = isCfBypassEnabled(activity);
        LinearLayout cfRow = UiKit.makeOptionRow(
                activity,
                Strings.t(ar,
                        cfOn ? "إصلاح تحقق Cloudflare: مفعّل (CF Fix ON)" : "حل مشكلة تحقق Cloudflare (CF Fix)",
                        cfOn ? "Cloudflare Challenge Fix: ON" : "Fix Cloudflare Turnstile Loop (CF Fix)"),
                Strings.t(ar,
                        "يوقف RFP وقيود الكوكيز وتعديلات البصمة المؤثرة على تحقق Cloudflare فقط، مع إبقاء حجب الإعلانات 55k وDoH",
                        "Disables RFP, strict cookie partitioning & FP hooks blocking Cloudflare while keeping 55k Blocker & DoH active"),
                cfOn,
                UiKit.ACCENT_GREEN
        );
        cfRow.setOnClickListener(v -> {
            setCfBypassEnabled(activity, !cfOn);
            Toast.makeText(activity,
                    !cfOn
                            ? Strings.t(ar, "تم تفعيل وضع تجاوز عوائق Cloudflare — أعد تحميل الصفحة", "Cloudflare Fix ON — Reload page to verify")
                            : Strings.t(ar, "تم إيقاف وضع CF Fix وعودة تشديد البصمة", "Cloudflare Fix OFF — Strict FP shields restored"),
                    Toast.LENGTH_SHORT).show();
            refresh.run();
        });
        body.addView(cfRow);

        // 0. Master Raw / Unfiltered Browsing Bypass Switch + Ghost/Daily Mode Toggle
        boolean rawOn = isRawBrowsingEnabled(activity);
        LinearLayout rawRow = UiKit.makeOptionRow(
                activity,
                Strings.t(ar,
                        rawOn ? "وضع التصفح العادي: مفعّل (جميع الدروع متوقفة)" : "تعطيل كل الحماية (تصفح عادي بدون قيود)",
                        rawOn ? "Unfiltered Browsing: ON (All Shields Disabled)" : "Disable All Shields (Vanilla Browsing)"),
                Strings.t(ar,
                        "يلغي RFP و WebRTC و حظر التراكرز و DoH و تنظيف الروابط لتعمل المواقع بشكل طبيعي، ويمكنك إعادته بأي وقت",
                        "Turns off RFP, WebRTC block, 55k Shield, DoH & fingerprint hooks for unfiltered browsing (reversible anytime)"),
                rawOn,
                UiKit.ACCENT_DANGER
        );
        rawRow.setOnClickListener(v -> {
            setRawBrowsingEnabled(activity, !rawOn);
            Toast.makeText(activity,
                    !rawOn
                            ? Strings.t(ar, "تم إيقاف جميع دروع التصفح — وضع التصفح العادي", "All shields disabled — Vanilla browsing active")
                            : Strings.t(ar, "تمت إعادة تفعيل جميع دروع الحماية", "All privacy & fingerprint shields restored"),
                    Toast.LENGTH_SHORT).show();
            refresh.run();
        });
        body.addView(rawRow);

        // 1. Quick Preset Selector (Normal CF-Safe vs Uniform Crowd vs Max Strict)
        LinearLayout presetCard = UiKit.makeCard(activity, false);
        TextView pHead = makeSectionTitle(activity, Strings.t(ar, "وضع التصفح والحماية:", "Browsing & Privacy Preset:"));
        pHead.setPadding(0, 0, 0, UiKit.dp(activity, 8));
        presetCard.addView(pHead);

        TextView btnNormal = UiKit.makePill(activity,
                Strings.t(ar, "تصفح عادي سريع (افتراضي — آمن لـ Cloudflare)", "Normal Fast Browser (Default — Cloudflare Safe)"),
                cfOn && !isRfpEnabled(activity) ? UiKit.ACCENT_BLUE : UiKit.BG_CARD_ALT,
                Color.TRANSPARENT, cfOn && !isRfpEnabled(activity) ? Color.WHITE : UiKit.TEXT_MAIN, 11.5f, 9);
        LinearLayout.LayoutParams bnLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        bnLp.bottomMargin = UiKit.dp(activity, 8);
        btnNormal.setOnClickListener(v -> {
            applyNormalSafeDefaults(activity);
            Toast.makeText(activity, Strings.t(ar, "تم التبديل لوضع التصفح العادي وتوافق Cloudflare", "Switched to Normal Browser Mode (Cloudflare OK)"), Toast.LENGTH_SHORT).show();
            refresh.run();
        });
        presetCard.addView(btnNormal, bnLp);

        LinearLayout pRow = new LinearLayout(activity);
        pRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView btnCrowd = UiKit.makePill(activity,
                Strings.t(ar, "تطابق جماعي (موصى للخصوصية)", "Uniform Crowd"),
                !cfOn && isRfpEnabled(activity) && !isAggressiveNoise(activity) ? UiKit.ACCENT_GREEN : UiKit.BG_CARD_ALT,
                Color.TRANSPARENT, !cfOn && isRfpEnabled(activity) && !isAggressiveNoise(activity) ? Color.WHITE : UiKit.TEXT_MAIN, 11.5f, 9);
        LinearLayout.LayoutParams b1Lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        b1Lp.setMarginEnd(UiKit.dp(activity, 6));
        btnCrowd.setOnClickListener(v -> {
            sp.edit()
                    .putBoolean(KEY_CF_BYPASS, false)
                    .putBoolean(KEY_RAW_MODE, false)
                    .putBoolean(KEY_RFP, true)
                    .putBoolean(KEY_WEBRTC, true)
                    .putBoolean(KEY_WEBGL_MASK, true)
                    .putBoolean(KEY_SCREEN_NORM, true)
                    .putBoolean(KEY_UNIFORM_LANG, true)
                    .putBoolean(KEY_HW_SPOOF, true)
                    .putBoolean(KEY_HTTPS_ONLY, true)
                    .putBoolean(KEY_NOISE_MODE, false)
                    .putBoolean(KEY_WEBFONTS_BLOCK, false)
                    .putString(KEY_TZ_ID, "UTC")
                    .putInt(KEY_TZ_OFFSET, 0)
                    .apply();
            Toast.makeText(activity, Strings.t(ar, "تم تفعيل التطابق الجماعي (Uniform Crowd)", "Applied Uniform Crowd Profile"), Toast.LENGTH_SHORT).show();
            refresh.run();
        });
        pRow.addView(btnCrowd, b1Lp);

        TextView btnAggr = UiKit.makePill(activity,
                Strings.t(ar, "تشديد أقصى (حظر الخطوط + ضجيج)", "Max Strict (No Fonts + Noise)"),
                isAggressiveNoise(activity) ? UiKit.ACCENT_BLUE : UiKit.BG_CARD_ALT,
                Color.TRANSPARENT, isAggressiveNoise(activity) ? Color.WHITE : UiKit.TEXT_MAIN, 11.5f, 9);
        btnAggr.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        btnAggr.setOnClickListener(v -> {
            sp.edit()
                    .putBoolean(KEY_CF_BYPASS, false)
                    .putBoolean(KEY_RAW_MODE, false)
                    .putBoolean(KEY_RFP, true)
                    .putBoolean(KEY_WEBRTC, true)
                    .putBoolean(KEY_WEBGL_MASK, true)
                    .putBoolean(KEY_SCREEN_NORM, true)
                    .putBoolean(KEY_UNIFORM_LANG, true)
                    .putBoolean(KEY_HW_SPOOF, true)
                    .putBoolean(KEY_HTTPS_ONLY, true)
                    .putBoolean(KEY_NOISE_MODE, true)
                    .putBoolean(KEY_WEBFONTS_BLOCK, true)
                    .putString(KEY_TZ_ID, "UTC")
                    .putInt(KEY_TZ_OFFSET, 0)
                    .apply();
            Toast.makeText(activity, Strings.t(ar, "تم تفعيل التشديد الأقصى", "Applied Max Strict + WebFonts Block"), Toast.LENGTH_SHORT).show();
            refresh.run();
        });
        pRow.addView(btnAggr);
        presetCard.addView(pRow);
        body.addView(presetCard);

        // 2. Hardening Toggles
        addToggle(activity, body, sp, KEY_RFP, true,
                Strings.t(ar, "محرك Gecko RFP + FDLIBM Math", "Gecko C++ RFP + FDLIBM Math"),
                Strings.t(ar, "توحيد دوال الرياضيات و Canvas في C++ قبل أي سكربت", "Native C++ anti-fingerprinting & deterministic math"), refresh);
        addToggle(activity, body, sp, KEY_WEBRTC, true,
                Strings.t(ar, "منع تسريب IP عبر WebRTC", "Block WebRTC IP Leaks"),
                Strings.t(ar, "تعطيل RTCPeerConnection في الصفحة والـ iframes", "Blocks WebRTC & device enumeration at document_start"), refresh);
        addToggle(activity, body, sp, KEY_WEBGL_MASK, true,
                Strings.t(ar, "إخفاء نوع معالج الرسوميات (WebGL GPU Mask)", "Mask WebGL GPU Vendor & Renderer"),
                Strings.t(ar, "يمنع كشف موديل Adreno / Mali الفريد لهاتفك", "Hides exact Adreno/Mali GPU fingerprint"), refresh);
        addToggle(activity, body, sp, KEY_SCREEN_NORM, true,
                Strings.t(ar, "توحيد أبعاد الشاشة والدقة (Screen Bucket)", "Normalize Screen Resolution & DPR"),
                Strings.t(ar, "يقرب أبعاد الشاشة إلى 360x800 أو 1920x1080 الشائعة", "Snaps rare phone dimensions to common crowd buckets"), refresh);
        addToggle(activity, body, sp, KEY_UNIFORM_LANG, true,
                Strings.t(ar, "توحيد لغة HTTP و JS (en-US)", "Uniform Accept-Language & navigator.languages"),
                Strings.t(ar, "يمنع كشف التناقض بين لغة المتصفح والصفحة", "Eliminates HTTP-vs-JS language mismatch leaks"), refresh);
        addToggle(activity, body, sp, KEY_HTTPS_ONLY, true,
                Strings.t(ar, "إجبار HTTPS-Only + حظر فحص الشبكة المحلية", "Force HTTPS-Only + Block LAN Probing"),
                Strings.t(ar, "يمنع المواقع من فحص منافذ 127.0.0.1 و 192.168.x.x", "Stops sites from scanning local phone/router ports"), refresh);
        addToggle(activity, body, sp, KEY_WEBFONTS_BLOCK, false,
                Strings.t(ar, "حظر خطوط الويب (@font-face)", "Block Remote WebFonts (@font-face)"),
                Strings.t(ar, "يوقف قياس عرض الخطوط في Cover Your Tracks", "Blocks font-metric fingerprinting"), refresh);
        addToggle(activity, body, sp, KEY_NOISE_MODE, false,
                Strings.t(ar, "ضجيج إضافي لـ Canvas و AudioContext", "Aggressive Canvas & Audio Noise"),
                Strings.t(ar, "مفيد للمواقع العادية؛ قد يكشفه CreepJS عند التشديد", "Adds subtle salt; keep OFF for CreepJS crowd blend"), refresh);

        // 3. Browser DoH Selector
        body.addView(makeSectionTitle(activity, Strings.t(ar, "DNS مشفّر داخل المتصفح (DoH / TRR):", "In-Browser Encrypted DNS (DoH):")));
        String curDoh = getDohMode(activity);
        String[][] dohs = {
                {"mullvad_adblock", "Mullvad AdBlock DoH (adblock.dns.mullvad.net)"},
                {"adguard", "AdGuard DNS DoH (dns.adguard-dns.com)"},
                {"quad9", "Quad9 Security DoH (dns.quad9.net)"},
                {"cf_sec", "Cloudflare Security DoH (security.cloudflare-dns.com)"},
                {"off", Strings.t(ar, "تعطيل DoH المتصفح (استخدام DNS الهاتف)", "Off (Use System DNS)")}
        };
        for (String[] d : dohs) {
            LinearLayout row = UiKit.makeOptionRow(activity, d[1], null, d[0].equals(curDoh), UiKit.ACCENT_GREEN);
            row.setOnClickListener(v -> {
                sp.edit().putString(KEY_DOH_MODE, d[0]).apply();
                refresh.run();
            });
            body.addView(row);
        }

        // 4. Timezone & Geo Spoof
        body.addView(makeSectionTitle(activity, Strings.t(ar, "المنطقة الزمنية (Timezone):", "Timezone Spoof:")));
        String curTz = getTzId(activity);
        Object[][] tzPresets = {
                {"UTC", "UTC (GMT+0) — Matches Gecko RFP Crowd", 0},
                {"Europe/Zurich", "Europe/Zurich (UTC+1)", -60},
                {"America/New_York", "America/New_York (UTC-5)", 300},
                {"real", Strings.t(ar, "التوقيت الحقيقي للهاتف", "Device Real Timezone"), 0}
        };
        for (Object[] tp : tzPresets) {
            String id = (String) tp[0];
            LinearLayout row = UiKit.makeOptionRow(activity, (String) tp[1], null, id.equals(curTz), UiKit.ACCENT_BLUE);
            row.setOnClickListener(v -> {
                sp.edit().putString(KEY_TZ_ID, id).putInt(KEY_TZ_OFFSET, (Integer) tp[2]).apply();
                refresh.run();
            });
            body.addView(row);
        }

        // 5. Verification Tests
        body.addView(makeSectionTitle(activity, Strings.t(ar, "اختبر بصمتك وحظر التراكرز الآن:", "Live Privacy & Fingerprint Tests:")));
        String[][] tests = {
                {"Cover Your Tracks (EFF)", "https://coveryourtracks.eff.org/"},
                {"CreepJS Fingerprint Audit", "https://abrahamjuliot.github.io/creepjs/"},
                {"BrowserLeaks WebRTC & Canvas", "https://browserleaks.com/webrtc"},
                {"Mullvad Privacy Check", "https://mullvad.net/en/check"}
        };
        for (String[] ts : tests) {
            TextView tBtn = UiKit.makePill(activity, ts[0], UiKit.BG_CARD_ALT, UiKit.ACCENT_BLUE, UiKit.TEXT_MAIN, 11.5f, 9);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = UiKit.dp(activity, 6);
            tBtn.setOnClickListener(v -> {
                if (holder[0] != null) holder[0].dismiss();
                if (onOpenUrl != null) onOpenUrl.accept(ts[1]);
            });
            body.addView(tBtn, lp);
        }
    }

    private static void buildFilterListsTab(
            Activity activity, LinearLayout body, FilterListManager flm, boolean ar, Runnable refresh
    ) {
        LinearLayout statCard = UiKit.makeCard(activity, false);
        TextView statTv = new TextView(activity);
        statTv.setTextColor(UiKit.TEXT_MAIN);
        statTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        statTv.setTypeface(Typeface.MONOSPACE);
        statTv.setLineSpacing(UiKit.dp(activity, 3), 1f);
        statTv.setText(
                Strings.t(ar, "النطاقات المحجوبة النشطة: ", "Active Block Rules: ") + flm.getActiveDomainCount() + "\n"
                        + Strings.t(ar, "تم حظره في هذه الجلسة: ", "Blocked This Session: ") + flm.getTotalBlockedCount() + "\n"
                        + Strings.t(ar, "آخر تحديث للقوائم: ", "Last Sync: ") + flm.getLastSyncDisplay(ar)
        );
        statCard.addView(statTv);

        LinearLayout btnRow = new LinearLayout(activity);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams brLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        brLp.topMargin = UiKit.dp(activity, 10);
        btnRow.setLayoutParams(brLp);

        TextView updateBtn = UiKit.makePill(activity,
                Strings.t(ar, "تحديث القوائم الآن", "Update Filter Lists Now"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 12f, 9);
        LinearLayout.LayoutParams uLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        uLp.setMarginEnd(UiKit.dp(activity, 6));
        updateBtn.setOnClickListener(v -> {
            updateBtn.setText(Strings.t(ar, "جاري التحميل...", "Syncing..."));
            flm.updateEnabledListsAsync(
                    msg -> statTv.setText(msg),
                    (ok, total, summary) -> {
                        Toast.makeText(activity, summary, Toast.LENGTH_LONG).show();
                        refresh.run();
                    }
            );
        });
        btnRow.addView(updateBtn, uLp);

        boolean blkOn = flm.isBlockerEnabled();
        TextView toggleBtn = UiKit.makePill(activity,
                blkOn ? Strings.t(ar, "الحجب: مفعّل", "Blocker: ON") : Strings.t(ar, "الحجب: معطّل", "Blocker: OFF"),
                UiKit.BG_CARD_ALT, blkOn ? UiKit.ACCENT_GREEN : UiKit.ACCENT_DANGER,
                blkOn ? UiKit.ACCENT_GREEN : UiKit.ACCENT_DANGER, 12f, 9);
        toggleBtn.setOnClickListener(v -> {
            flm.setBlockerEnabled(!blkOn);
            refresh.run();
        });
        btnRow.addView(toggleBtn);
        statCard.addView(btnRow);
        body.addView(statCard);

        // Official Filter Feeds
        body.addView(makeSectionTitle(activity, Strings.t(ar, "مصادر قواعد الحجب العالمية (Live Feeds):", "Official Live Blocklist Sources:")));
        for (FilterListManager.FilterSource src : FilterListManager.BUILTIN_SOURCES) {
            boolean en = flm.isSourceEnabled(src);
            LinearLayout row = UiKit.makeOptionRow(activity,
                    Strings.t(ar, src.nameAr, src.nameEn), src.url, en, UiKit.ACCENT_GREEN);
            row.setOnClickListener(v -> {
                flm.setSourceEnabled(src.id, !en);
                refresh.run();
            });
            body.addView(row);
        }

        // Add Custom Rule or Filter URL
        body.addView(makeSectionTitle(activity, Strings.t(ar, "إضافة نطاق محجوب / استثناء / رابط قائمة:", "Add Custom Domain, Allowlist or Filter URL:")));
        EditText domInput = makeBox(activity, Strings.t(ar, "مثال: tracker.com أو https://.../list.txt", "e.g. tracker.com or https://.../list.txt"));
        body.addView(domInput);

        LinearLayout addRow = new LinearLayout(activity);
        addRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams arLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        arLp.topMargin = UiKit.dp(activity, 8);
        addRow.setLayoutParams(arLp);

        TextView addBlockBtn = UiKit.makePill(activity, Strings.t(ar, "حظر نطاق", "Block Domain"),
                UiKit.BG_CARD_ALT, UiKit.ACCENT_DANGER, UiKit.ACCENT_DANGER, 11.5f, 9);
        LinearLayout.LayoutParams a1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        a1.setMarginEnd(UiKit.dp(activity, 6));
        addBlockBtn.setOnClickListener(v -> {
            String raw = domInput.getText().toString().trim();
            if (raw.startsWith("http://") || raw.startsWith("https://")) {
                flm.addCustomFilterUrl(raw);
                Toast.makeText(activity, Strings.t(ar, "أضيف رابط القائمة — اضغط تحديث", "Added filter URL — tap Update"), Toast.LENGTH_SHORT).show();
            } else {
                flm.addCustomBlockDomain(raw);
                Toast.makeText(activity, "Blocked: " + raw, Toast.LENGTH_SHORT).show();
            }
            domInput.setText("");
            refresh.run();
        });
        addRow.addView(addBlockBtn, a1);

        TextView addAllowBtn = UiKit.makePill(activity, Strings.t(ar, "استثناء (Whitelist)", "Allow Domain"),
                UiKit.BG_CARD_ALT, UiKit.ACCENT_GREEN, UiKit.ACCENT_GREEN, 11.5f, 9);
        addAllowBtn.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        addAllowBtn.setOnClickListener(v -> {
            String raw = domInput.getText().toString().trim();
            flm.addWhitelistDomain(raw);
            domInput.setText("");
            Toast.makeText(activity, "Allowed: " + raw, Toast.LENGTH_SHORT).show();
            refresh.run();
        });
        addRow.addView(addAllowBtn);
        body.addView(addRow);

        // Recent Blocked Trackers Log
        List<FilterListManager.BlockedHit> hits = flm.getRecentBlockedCopy();
        body.addView(makeSectionTitle(activity, Strings.t(ar, "آخر المتعقبات المحجوبة (" + hits.size() + "):", "Recently Blocked Requests (" + hits.size() + "):")));
        if (hits.isEmpty()) {
            TextView empty = new TextView(activity);
            empty.setText(Strings.t(ar, "لا توجد عناصر محجوبة مسجلة بعد — تصفح أي موقع في البوابة.", "No blocked requests recorded yet in this session."));
            empty.setTextColor(UiKit.TEXT_SUB);
            empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            body.addView(empty);
        } else {
            int max = Math.min(20, hits.size());
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < max; i++) {
                FilterListManager.BlockedHit h = hits.get(i);
                sb.append("[").append(h.time).append("] ").append(h.kind).append(" -> ").append(h.host).append("\n");
            }
            TextView logTv = new TextView(activity);
            logTv.setText(sb.toString().trim());
            logTv.setTextColor(UiKit.TEXT_SUB);
            logTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
            logTv.setTypeface(Typeface.MONOSPACE);
            body.addView(logTv);
        }
    }

    private static void addToggle(
            Activity activity, LinearLayout body, SharedPreferences sp, String key, boolean defVal,
            String title, String sub, Runnable refresh
    ) {
        boolean cur = sp.getBoolean(key, defVal);
        LinearLayout row = UiKit.makeOptionRow(activity, title, sub, cur, UiKit.ACCENT_GREEN);
        row.setOnClickListener(v -> {
            sp.edit().putBoolean(key, !cur).apply();
            refresh.run();
        });
        body.addView(row);
    }

    private static TextView makeSectionTitle(Context ctx, String txt) {
        TextView tv = new TextView(ctx);
        tv.setText(txt);
        tv.setTextColor(UiKit.TEXT_MAIN);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setPadding(0, UiKit.dp(ctx, 10), 0, UiKit.dp(ctx, 6));
        return tv;
    }

    private static EditText makeBox(Context ctx, String hint) {
        EditText et = new EditText(ctx);
        et.setHint(hint);
        et.setInputType(InputType.TYPE_CLASS_TEXT);
        et.setSingleLine(true);
        et.setTextColor(UiKit.TEXT_MAIN);
        et.setHintTextColor(UiKit.TEXT_SUB);
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(UiKit.BG_CARD_ALT);
        bg.setCornerRadius(UiKit.dp(ctx, 9));
        bg.setStroke(UiKit.dp(ctx, 1), UiKit.BORDER);
        et.setBackground(bg);
        int p = UiKit.dp(ctx, 9);
        et.setPadding(p, p, p, p);
        return et;
    }

    private static double parseDouble(String s, double fb) {
        try {
            return Double.parseDouble(s.trim());
        } catch (Throwable ignored) {
            return fb;
        }
    }
}
