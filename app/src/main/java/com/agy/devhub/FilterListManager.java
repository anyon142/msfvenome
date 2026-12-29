package com.agy.devhub;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Live Always-Updatable Tracker, Ad & Fingerprinter Filter Engine for MSFVENOME Portal:
 * - Pre-bundled baseline domains (zero-day offline protection)
 * - Live HTTPS sync from EasyPrivacy, Peter Lowe, AdGuard DNS, HaGeZi PRO/TIF, StevenBlack
 * - Custom user Blocklist, Whitelist, and custom remote Filter URL support
 * - Live blocked-tracker counter & recent blocked log
 */
public final class FilterListManager {

    private static final String PREF = "devhub_filter_lists";
    private static final String KEY_ENABLED_PREFIX = "src_enabled_";
    private static final String KEY_LAST_SYNC = "last_sync_ms";
    private static final String KEY_CUSTOM_BLOCK = "custom_block_json";
    private static final String KEY_WHITELIST = "custom_allow_json";
    private static final String KEY_CUSTOM_URLS = "custom_urls_json";
    private static final String KEY_BLOCKER_ENABLED = "tracker_blocker_enabled";
    private static final String KEY_CACHED_COUNT = "cached_domain_count";
    private static final String CACHE_FILE = "msf_blocklist.txt";
    private static final int MAX_SYNC_DOMAINS = 250000;
    private static final int MAX_EXT_DOMAINS = 55000;

    public static final class FilterSource {
        public final String id;
        public final String nameAr;
        public final String nameEn;
        public final String url;
        public final boolean defaultEnabled;

        public FilterSource(String id, String nameAr, String nameEn, String url, boolean defaultEnabled) {
            this.id = id;
            this.nameAr = nameAr;
            this.nameEn = nameEn;
            this.url = url;
            this.defaultEnabled = defaultEnabled;
        }
    }

    public static final class BlockedHit {
        public final String time;
        public final String host;
        public final String kind;

        public BlockedHit(String time, String host, String kind) {
            this.time = time;
            this.host = host;
            this.kind = kind;
        }
    }

    public static final List<FilterSource> BUILTIN_SOURCES = Arrays.asList(
            // Security, Malware & Phishing
            new FilterSource("urlhaus",
                    "URLhaus Malicious URL Blocklist",
                    "URLhaus Malicious URL Blocklist",
                    "https://urlhaus.abuse.ch/downloads/hostfile/", true),
            new FilterSource("phishtank",
                    "PhishTank Blocklist (مكافحة التصيد)",
                    "PhishTank Blocklist",
                    "https://raw.githubusercontent.com/mitchellkrogza/Phishing.Database/master/phishing-domains-ACTIVE.txt", false),
            new FilterSource("malware_domain_list",
                    "Malware Domain List",
                    "Malware Domain List",
                    "https://raw.githubusercontent.com/StevenBlack/hosts/master/data/add.Risk/hosts", false),
            new FilterSource("hagezi_tif",
                    "HaGeZi TIF (Threat Intelligence)",
                    "HaGeZi Threat Intelligence (TIF)",
                    "https://cdn.jsdelivr.net/gh/hagezi/dns-blocklists@latest/domains/tif.txt", true),
            new FilterSource("phishing_army",
                    "Phishing Army Extended (إضافي)",
                    "Phishing Army Extended",
                    "https://phishing.army/download/phishing_army_blocklist_extended.txt", false),
            new FilterSource("threatfox",
                    "ThreatFox C2 Domains (abuse.ch)",
                    "ThreatFox Malware C2 (abuse.ch)",
                    "https://threatfox.abuse.ch/downloads/hostfile/", false),

            // HaGeZi Family
            new FilterSource("hagezi_light",
                    "HaGeZi Light (خفيف)",
                    "HaGeZi Multi Light",
                    "https://cdn.jsdelivr.net/gh/hagezi/dns-blocklists@latest/domains/light.txt", false),
            new FilterSource("hagezi_normal",
                    "HaGeZi Normal (متوازن)",
                    "HaGeZi Multi Normal",
                    "https://cdn.jsdelivr.net/gh/hagezi/dns-blocklists@latest/domains/multi.txt", false),
            new FilterSource("hagezi_pro",
                    "HaGeZi Pro (قوي)",
                    "HaGeZi Multi PRO",
                    "https://cdn.jsdelivr.net/gh/hagezi/dns-blocklists@latest/domains/pro.txt", false),
            new FilterSource("hagezi_pro_plus",
                    "HaGeZi Pro++ (مشدّد)",
                    "HaGeZi Multi PRO++",
                    "https://cdn.jsdelivr.net/gh/hagezi/dns-blocklists@latest/domains/pro.plus.txt", false),
            new FilterSource("hagezi_ultimate",
                    "HaGeZi Ultimate (الأقصى)",
                    "HaGeZi Multi Ultimate",
                    "https://cdn.jsdelivr.net/gh/hagezi/dns-blocklists@latest/domains/ultimate.txt", false),

            // StevenBlack Family
            new FilterSource("stevenblack",
                    "StevenBlack Unified",
                    "StevenBlack Unified Hosts",
                    "https://raw.githubusercontent.com/StevenBlack/hosts/master/hosts", false),
            new FilterSource("stevenblack_social",
                    "StevenBlack Social (حجب التواصل)",
                    "StevenBlack + Social",
                    "https://raw.githubusercontent.com/StevenBlack/hosts/master/alternates/social/hosts", false),
            new FilterSource("stevenblack_gambling",
                    "StevenBlack Gambling (حجب المراهنات)",
                    "StevenBlack + Gambling",
                    "https://raw.githubusercontent.com/StevenBlack/hosts/master/alternates/gambling/hosts", false),
            new FilterSource("stevenblack_adult",
                    "StevenBlack Adult (حجب البالغين)",
                    "StevenBlack + Adult",
                    "https://raw.githubusercontent.com/StevenBlack/hosts/master/alternates/porn/hosts", false),

            // AdGuard, EasyList, Peter Lowe, VN & Recommended Extras
            new FilterSource("adguard_dns",
                    "AdGuard DNS (تتبع وإعلانات)",
                    "AdGuard DNS Filter",
                    "https://v.firebog.net/hosts/AdguardDNS.txt", true),
            new FilterSource("adguard_base",
                    "AdGuard Base Filter",
                    "AdGuard Base Filter",
                    "https://filters.adtidy.org/extension/ublock/filters/2.txt", false),
            new FilterSource("adguard_mobile",
                    "AdGuard Mobile Ads (إعلانات الجوال)",
                    "AdGuard Mobile Ads Filter",
                    "https://filters.adtidy.org/extension/ublock/filters/11.txt", false),
            new FilterSource("adguard_social",
                    "AdGuard Social Media",
                    "AdGuard Social Media Filter",
                    "https://filters.adtidy.org/extension/ublock/filters/4.txt", false),
            new FilterSource("easylist",
                    "EasyList (الإعلانات العالمية)",
                    "EasyList",
                    "https://v.firebog.net/hosts/Easylist.txt", false),
            new FilterSource("easyprivacy",
                    "EasyPrivacy (المتعقبات والتحليلات)",
                    "EasyPrivacy",
                    "https://v.firebog.net/hosts/Easyprivacy.txt", true),
            new FilterSource("peter_lowe",
                    "Peter Lowe's Ad & Tracking List",
                    "Peter Lowe's Ad and tracking server list",
                    "https://pgl.yoyo.org/adservers/serverlist.php?hostformat=hosts&showintro=0&mimetype=plaintext", true),
            new FilterSource("hostsvn",
                    "HostsVN (حجب إعلانات وتطبيقات)",
                    "HostsVN",
                    "https://raw.githubusercontent.com/bigdargon/hostsVN/master/hosts", false),
            new FilterSource("abpvn",
                    "ABPVN (فلتر إعلانات)",
                    "ABPVN List",
                    "https://raw.githubusercontent.com/abpvn/abpvn/master/filter/abpvn.txt", false),

            // Extra Researched Recommendations
            new FilterSource("oisd_small",
                    "OISD Small (نظيف وخفيف)",
                    "OISD Small (Recommended)",
                    "https://small.oisd.nl/domainswild2", false),
            new FilterSource("oisd_big",
                    "OISD Big (شامل بدون أعطال)",
                    "OISD Big (Recommended)",
                    "https://big.oisd.nl/domainswild2", false),
            new FilterSource("1hosts_lite",
                    "1Hosts Lite (تتبع وإعلانات الجوال)",
                    "1Hosts Lite",
                    "https://badmojr.github.io/1Hosts/Lite/domains.txt", false),
            new FilterSource("1hosts_pro",
                    "1Hosts Pro (حظر Telemetry قوي)",
                    "1Hosts Pro",
                    "https://badmojr.github.io/1Hosts/Pro/domains.txt", false),
            new FilterSource("goodbyeads",
                    "GoodbyeAds (إعلانات التطبيقات والهاتف)",
                    "GoodbyeAds (Mobile In-App)",
                    "https://raw.githubusercontent.com/jerryn70/GoodbyeAds/master/Hosts/GoodbyeAds.txt", false),
            new FilterSource("notracking",
                    "NoTracking (منع التجسس والبصمة)",
                    "NoTracking Hosts",
                    "https://raw.githubusercontent.com/notracking/hosts-blocklists/master/dnscrypt-proxy/dnscrypt-proxy.blacklist.txt", false)
    );

    private static final String[] BASELINE_DOMAINS = {
            // Fingerprinting & Session Replay
            "fingerprintjs.com", "fpjs.io", "fpnpmcdn.net", "fpcdn.io", "api.fpjs.io",
            "hotjar.com", "static.hotjar.com", "fullstory.com", "rs.fullstory.com",
            "clarity.ms", "c.clarity.ms", "logrocket.com", "cdn.logrocket.io",
            "mouseflow.com", "luckyorange.com", "smartlook.com", "inspectlet.com",
            "heap.io", "heapanalytics.com", "datadome.co", "js.datadome.co",
            "perimeterx.net", "px-cdn.net", "px-cloud.net", "kasada.io",
            // Analytics & Trackers
            "google-analytics.com", "www.google-analytics.com", "ssl.google-analytics.com",
            "googletagmanager.com", "www.googletagmanager.com", "analytics.google.com",
            "doubleclick.net", "stats.g.doubleclick.net", "adservice.google.com",
            "googlesyndication.com", "pagead2.googlesyndication.com", "googleadservices.com",
            "connect.facebook.net", "pixel.facebook.com", "an.facebook.com",
            "analytics.tiktok.com", "business-api.tiktok.com", "ads-api.twitter.com",
            "static.ads-twitter.com", "analytics.twitter.com", "t.co",
            "sc-static.net", "tr.snapchat.com", "px.ads.linkedin.com", "snap.licdn.com",
            "ct.pinterest.com", "log.pinterest.com", "trk.pinterest.com",
            "mixpanel.com", "api.mixpanel.com", "cdn.mxpnl.com",
            "segment.io", "api.segment.io", "cdn.segment.com", "segment.com",
            "amplitude.com", "api.amplitude.com", "cdn.amplitude.com",
            "sentry.io", "browser.sentry-cdn.com", "bugsnag.com", "notify.bugsnag.com",
            "newrelic.com", "js-agent.newrelic.com", "bam.nr-data.net",
            "branch.io", "app.link", "appsflyer.com", "onelink.me", "adjust.com",
            "app-measurement.com", "firebaseinstallations.googleapis.com",
            "criteo.com", "criteo.net", "taboola.com", "outbrain.com",
            "adnxs.com", "rubiconproject.com", "pubmatic.com", "openx.net",
            "casalemedia.com", "moatads.com", "scorecardresearch.com", "quantserve.com",
            "chartbeat.com", "omtrdc.net", "demdex.net", "krxd.net", "bluekai.com",
            "exelator.com", "rlcdn.com", "tapad.com", "liveintent.com",
            "bing.com", "bat.bing.com", "mc.yandex.ru", "yandex.ru",
            "coin-hive.com", "coinhive.com", "authedmine.com", "crypto-loot.com"
    };

    private static volatile FilterListManager sInstance;

    private final Context appCtx;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final AtomicBoolean isUpdating = new AtomicBoolean(false);

    private final Set<String> activeDomains = new LinkedHashSet<>();
    private final List<BlockedHit> recentBlocked = new ArrayList<>();
    private volatile int cachedDomainCount = BASELINE_DOMAINS.length;
    private volatile long totalBlockedCount = 0;
    private volatile long trackerBlockedCount = 0;
    private volatile long adBlockedCount = 0;
    private volatile long connectionBlockedCount = 0;
    private final java.util.Map<String, Integer> perSiteCounts = new java.util.LinkedHashMap<>();

    public static FilterListManager get(Context ctx) {
        FilterListManager inst = sInstance;
        if (inst == null) {
            synchronized (FilterListManager.class) {
                inst = sInstance;
                if (inst == null) {
                    inst = new FilterListManager(ctx.getApplicationContext());
                    sInstance = inst;
                }
            }
        }
        return inst;
    }

    private FilterListManager(Context ctx) {
        this.appCtx = ctx;
        this.cachedDomainCount = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .getInt(KEY_CACHED_COUNT, BASELINE_DOMAINS.length);
        synchronized (this) {
            activeDomains.addAll(Arrays.asList(BASELINE_DOMAINS));
        }
        executor.execute(this::reloadFromDisk);
    }

    public boolean isBlockerEnabled() {
        return appCtx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .getBoolean(KEY_BLOCKER_ENABLED, true);
    }

    public void setBlockerEnabled(boolean enabled) {
        appCtx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_BLOCKER_ENABLED, enabled).apply();
    }

    public boolean isSourceEnabled(FilterSource src) {
        return appCtx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .getBoolean(KEY_ENABLED_PREFIX + src.id, src.defaultEnabled);
    }

    public void setSourceEnabled(String id, boolean enabled) {
        appCtx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_ENABLED_PREFIX + id, enabled).apply();
    }

    public long getLastSyncMs() {
        return appCtx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getLong(KEY_LAST_SYNC, 0L);
    }

    public String getLastSyncDisplay(boolean ar) {
        long ms = getLastSyncMs();
        if (ms <= 0) return Strings.t(ar, "القواعد الافتراضية المدمجة (اضغط تحديث)", "Built-in baseline (Tap Update)");
        return new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date(ms));
    }

    public int getActiveDomainCount() {
        return cachedDomainCount;
    }

    public long getTotalBlockedCount() {
        return totalBlockedCount;
    }

    public synchronized List<BlockedHit> getRecentBlockedCopy() {
        return new ArrayList<>(recentBlocked);
    }

    public synchronized void recordBlockedHit(String host, String kind) {
        totalBlockedCount++;
        String k = kind != null ? kind.toUpperCase(Locale.ROOT) : "TRACKER";
        if (k.contains("AD")) adBlockedCount++;
        else if (k.contains("VPN") || k.contains("CONN") || k.contains("DNS")) connectionBlockedCount++;
        else trackerBlockedCount++;
        if (host != null && !host.isEmpty()) {
            String h = host.toLowerCase(Locale.ROOT);
            perSiteCounts.put(h, perSiteCounts.getOrDefault(h, 0) + 1);
        }
        persistDailyStat(1);
        SecurityTimelineManager.logEvent(appCtx,
                k.contains("AD") ? "AD" : (k.contains("DNS") || k.contains("VPN") ? "DNS" : "TRACKER"),
                host != null ? host : "",
                "Blocked request",
                "BLOCKED",
                "Rule match (" + k + ")");
        String ts = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date());
        recentBlocked.add(0, new BlockedHit(ts, host, kind));
        while (recentBlocked.size() > 150) {
            recentBlocked.remove(recentBlocked.size() - 1);
        }
    }

    private void persistDailyStat(int delta) {
        try {
            String day = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
            SharedPreferences sp = appCtx.getSharedPreferences(PREF, Context.MODE_PRIVATE);
            sp.edit().putLong("day_blk_" + day, sp.getLong("day_blk_" + day, 0L) + delta).apply();
        } catch (Throwable ignored) {}
    }

    public long getTrackerBlockedCount() { return trackerBlockedCount; }
    public long getAdBlockedCount() { return adBlockedCount; }
    public long getConnectionBlockedCount() { return connectionBlockedCount + LocalDnsVpnService.totalBlocked; }

    public long getTodayBlockedCount() {
        String day = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        return appCtx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getLong("day_blk_" + day, 0L);
    }

    public long getWeekBlockedCount() {
        SharedPreferences sp = appCtx.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        long sum = 0;
        java.util.Calendar cal = java.util.Calendar.getInstance();
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        for (int i = 0; i < 7; i++) {
            sum += sp.getLong("day_blk_" + fmt.format(cal.getTime()), 0L);
            cal.add(java.util.Calendar.DAY_OF_YEAR, -1);
        }
        return Math.max(sum, totalBlockedCount);
    }

    public synchronized java.util.Map<String, Integer> getPerSiteBlockedCounts() {
        return new java.util.LinkedHashMap<>(perSiteCounts);
    }

    public synchronized void clearStats() {
        totalBlockedCount = 0;
        recentBlocked.clear();
    }

    public List<String> getCustomBlockList() {
        return readStringList(KEY_CUSTOM_BLOCK);
    }

    public List<String> getWhitelist() {
        return readStringList(KEY_WHITELIST);
    }

    public List<String> getCustomUrls() {
        return readStringList(KEY_CUSTOM_URLS);
    }

    public void addCustomBlockDomain(String domain) {
        String clean = sanitizeDomain(domain);
        if (clean.isEmpty()) return;
        List<String> list = getCustomBlockList();
        if (!list.contains(clean)) {
            list.add(clean);
            writeStringList(KEY_CUSTOM_BLOCK, list);
            reloadFromDisk();
        }
    }

    public void removeCustomBlockDomain(String domain) {
        List<String> list = getCustomBlockList();
        if (list.remove(domain)) {
            writeStringList(KEY_CUSTOM_BLOCK, list);
            reloadFromDisk();
        }
    }

    public void addWhitelistDomain(String domain) {
        String clean = sanitizeDomain(domain);
        if (clean.isEmpty()) return;
        List<String> list = getWhitelist();
        if (!list.contains(clean)) {
            list.add(clean);
            writeStringList(KEY_WHITELIST, list);
            reloadFromDisk();
        }
    }

    public void removeWhitelistDomain(String domain) {
        List<String> list = getWhitelist();
        if (list.remove(domain)) {
            writeStringList(KEY_WHITELIST, list);
            reloadFromDisk();
        }
    }

    public void addCustomFilterUrl(String url) {
        String clean = url != null ? url.trim() : "";
        if (!clean.startsWith("https://") && !clean.startsWith("http://")) return;
        List<String> list = getCustomUrls();
        if (!list.contains(clean)) {
            list.add(clean);
            writeStringList(KEY_CUSTOM_URLS, list);
        }
    }

    public void removeCustomFilterUrl(String url) {
        List<String> list = getCustomUrls();
        if (list.remove(url)) {
            writeStringList(KEY_CUSTOM_URLS, list);
        }
    }

    public synchronized void reloadFromDisk() {
        Set<String> next = new LinkedHashSet<>(Arrays.asList(BASELINE_DOMAINS));
        File cache = new File(appCtx.getFilesDir(), CACHE_FILE);
        if (cache.exists()) {
            try (BufferedReader br = new BufferedReader(
                    new InputStreamReader(new FileInputStream(cache), StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) {
                    String d = line.trim();
                    if (!d.isEmpty()) next.add(d);
                    if (next.size() >= MAX_SYNC_DOMAINS) break;
                }
            } catch (Throwable ignored) {
            }
        }
        next.addAll(getCustomBlockList());
        for (String allow : getWhitelist()) {
            next.remove(allow);
        }
        next.remove("cloudflare.com");
        next.remove("challenges.cloudflare.com");
        next.remove("static.cloudflareinsights.com");
        synchronized (this) {
            activeDomains.clear();
            activeDomains.addAll(next);
            cachedDomainCount = activeDomains.size();
        }
        appCtx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .edit().putInt(KEY_CACHED_COUNT, cachedDomainCount).apply();
    }

    public synchronized List<String> getDomainsForExtensionSync() {
        if (activeDomains.size() <= MAX_EXT_DOMAINS) {
            return new ArrayList<>(activeDomains);
        }
        List<String> out = new ArrayList<>(MAX_EXT_DOMAINS);
        for (String d : activeDomains) {
            out.add(d);
            if (out.size() >= MAX_EXT_DOMAINS) break;
        }
        return out;
    }

    public synchronized boolean isDomainBlocked(String host) {
        if (host == null || host.isEmpty() || !isBlockerEnabled()) return false;
        String h = host.toLowerCase(Locale.ROOT).trim();
        if (getWhitelist().contains(h)) return false;
        while (!h.isEmpty()) {
            if (activeDomains.contains(h)) return true;
            int dot = h.indexOf('.');
            if (dot < 0 || dot + 1 >= h.length()) break;
            h = h.substring(dot + 1);
            if (getWhitelist().contains(h)) return false;
        }
        return false;
    }

    public void autoUpdateIfStaleAsync(Runnable onUpdated) {
        long last = getLastSyncMs();
        if (System.currentTimeMillis() - last < 24L * 3600_000L) {
            return;
        }
        updateEnabledListsAsync(null, (ok, count, msg) -> {
            if (ok && onUpdated != null) onUpdated.run();
        });
    }

    public interface UpdateCallback {
        void onComplete(boolean ok, int totalDomains, String summary);
    }

    public interface ProgressCallback {
        void onProgress(String msg);
    }

    public void updateEnabledListsAsync(ProgressCallback onProg, UpdateCallback onDone) {
        if (!isUpdating.compareAndSet(false, true)) {
            if (onDone != null) mainHandler.post(() -> onDone.onComplete(false, getActiveDomainCount(), "Already updating"));
            return;
        }
        executor.execute(() -> {
            Set<String> merged = new LinkedHashSet<>(Arrays.asList(BASELINE_DOMAINS));
            int okFeeds = 0;
            int failFeeds = 0;

            List<String[]> urls = new ArrayList<>();
            for (FilterSource src : BUILTIN_SOURCES) {
                if (isSourceEnabled(src)) {
                    urls.add(new String[]{src.nameEn, src.url});
                }
            }
            for (String cu : getCustomUrls()) {
                urls.add(new String[]{"Custom URL", cu});
            }

            for (String[] item : urls) {
                if (onProg != null) {
                    String msg = "Syncing: " + item[0];
                    mainHandler.post(() -> onProg.onProgress(msg));
                }
                int before = merged.size();
                boolean ok = fetchAndParseList(item[1], merged, MAX_SYNC_DOMAINS);
                if (ok) okFeeds++;
                else failFeeds++;
                if (merged.size() >= MAX_SYNC_DOMAINS) break;
                if (merged.size() == before && !ok) {
                    // continue with remaining sources
                }
            }

            merged.addAll(getCustomBlockList());
            for (String allow : getWhitelist()) {
                merged.remove(allow);
            }

            if (okFeeds > 0) {
                File cache = new File(appCtx.getFilesDir(), CACHE_FILE);
                try (FileOutputStream fos = new FileOutputStream(cache)) {
                    StringBuilder sb = new StringBuilder();
                    for (String d : merged) {
                        sb.append(d).append('\n');
                    }
                    fos.write(sb.toString().getBytes(StandardCharsets.UTF_8));
                    appCtx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                            .edit().putLong(KEY_LAST_SYNC, System.currentTimeMillis()).apply();
                } catch (Throwable ignored) {
                }
            }

            reloadFromDisk();
            isUpdating.set(false);
            int total = getActiveDomainCount();
            String summary = "Feeds OK: " + okFeeds + " | Failed: " + failFeeds + " | Rules: " + total;
            boolean success = okFeeds > 0;
            if (onDone != null) {
                mainHandler.post(() -> onDone.onComplete(success, total, summary));
            }
        });
    }

    private static boolean fetchAndParseList(String urlStr, Set<String> out, int limit) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(urlStr);
            conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(15000);
            conn.setRequestProperty("User-Agent", "MSFVENOME-FilterSync/1.0");
            if (conn.getResponseCode() != 200) return false;

            try (BufferedReader br = new BufferedReader(
                    new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) {
                    if (out.size() >= limit) break;
                    String dom = parseFilterLine(line);
                    if (!dom.isEmpty()) out.add(dom);
                }
            }
            return true;
        } catch (Throwable ignored) {
            return false;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    /**
     * Parses hosts format ("0.0.0.0 example.com"), AdBlock ("||example.com^"), or plain domains.
     */
    public static String parseFilterLine(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        if (s.isEmpty() || s.startsWith("#") || s.startsWith("!") || s.startsWith("[") || s.startsWith("@@")) {
            return "";
        }
        int hash = s.indexOf('#');
        if (hash > 0) s = s.substring(0, hash).trim();

        // AdBlock rule: ||domain.com^ or ||domain.com^$third-party
        if (s.startsWith("||")) {
            s = s.substring(2);
            int caret = s.indexOf('^');
            if (caret >= 0) s = s.substring(0, caret);
            int slash = s.indexOf('/');
            if (slash >= 0) s = s.substring(0, slash);
            int dollar = s.indexOf('$');
            if (dollar >= 0) s = s.substring(0, dollar);
            return sanitizeDomain(s);
        }

        // Plain URL feed (e.g. URLhaus / PhishTank URLs)
        if (s.startsWith("http://") || s.startsWith("https://")) {
            try {
                return sanitizeDomain(new URL(s).getHost());
            } catch (Throwable ignored) {
                return "";
            }
        }

        // Skip CSS cosmetic / path regex rules
        if (s.contains("##") || s.contains("#@#") || s.contains("/") || s.contains("*")) {
            return "";
        }

        // Hosts format: "0.0.0.0 tracker.com" or "127.0.0.1 tracker.com"
        if (s.startsWith("0.0.0.0") || s.startsWith("127.0.0.1") || s.startsWith("::")) {
            String[] parts = s.split("\\s+");
            if (parts.length >= 2) {
                return sanitizeDomain(parts[1]);
            }
            return "";
        }

        return sanitizeDomain(s);
    }

    public static String sanitizeDomain(String raw) {
        if (raw == null) return "";
        String s = raw.trim().toLowerCase(Locale.ROOT);
        if (s.startsWith("*.")) s = s.substring(2);
        if (s.startsWith(".")) s = s.substring(1);
        if (s.isEmpty() || s.length() > 253 || !s.contains(".")) return "";
        if ("localhost".equals(s) || "localhost.localdomain".equals(s) || "local".equals(s) || "0.0.0.0".equals(s)) {
            return "";
        }
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '.' || c == '-';
            if (!ok) return "";
        }
        return s;
    }

    private List<String> readStringList(String key) {
        List<String> out = new ArrayList<>();
        try {
            String raw = appCtx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString(key, "[]");
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                String v = arr.optString(i, "").trim();
                if (!v.isEmpty()) out.add(v);
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    private void writeStringList(String key, List<String> list) {
        JSONArray arr = new JSONArray();
        for (String s : list) arr.put(s);
        appCtx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .edit().putString(key, arr.toString()).apply();
    }
}
