package com.agy.devhub;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;
import org.mozilla.geckoview.GeckoRuntime;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * Modular Workshop Engine for MSFVENOME:
 * Dedicated plugin stores for System, Shield, OSINT, and Browser,
 * with controllable external/private JSON sources, SHA-256 verification,
 * and live integration with ShizukuHelper, FilterListManager, PortalExtrasHelper, and GeckoView.
 */
public final class WorkshopManager {

    public static final String SECTION_SYSTEM = "system";
    public static final String SECTION_SHIELD = "shield";
    public static final String SECTION_OSINT = "osint";
    public static final String SECTION_BROWSER = "browser";
    public static final String SECTION_THEMES = "themes";

    private static final String PREF = "devhub_workshop";
    private static final String KEY_SOURCES = "workshop_sources_json";
    private static final String KEY_REMOTE_PLUGINS = "workshop_remote_plugins_json";
    private static final String KEY_INSTALLED = "workshop_installed_json";
    private static final String KEY_PRIVATE_ONLY = "workshop_private_sources_only";

    private static final ExecutorService EXEC = Executors.newCachedThreadPool();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final OkHttpClient HTTP = new OkHttpClient.Builder()
            .followRedirects(true)
            .build();

    public static final class WorkshopSource {
        public String id;
        public String name;
        public String url;
        public String section; // all | system | shield | osint | browser
        public boolean enabled;
        public String authToken;
        public long lastSyncMs;
        public int lastCount;
        public boolean builtin;

        public JSONObject toJson() {
            JSONObject o = new JSONObject();
            try {
                o.put("id", id);
                o.put("name", name);
                o.put("url", url);
                o.put("section", section);
                o.put("enabled", enabled);
                o.put("authToken", authToken != null ? authToken : "");
                o.put("lastSyncMs", lastSyncMs);
                o.put("lastCount", lastCount);
                o.put("builtin", builtin);
            } catch (Throwable ignored) {}
            return o;
        }

        public static WorkshopSource fromJson(JSONObject o) {
            WorkshopSource s = new WorkshopSource();
            s.id = o.optString("id", "src_" + System.currentTimeMillis());
            s.name = o.optString("name", "Custom Source");
            s.url = o.optString("url", "");
            s.section = o.optString("section", "all");
            s.enabled = o.optBoolean("enabled", true);
            s.authToken = o.optString("authToken", "");
            s.lastSyncMs = o.optLong("lastSyncMs", 0L);
            s.lastCount = o.optInt("lastCount", 0);
            s.builtin = o.optBoolean("builtin", false);
            return s;
        }
    }

    public static final class WorkshopPlugin {
        public String id;
        public String section; // system | shield | osint | browser
        public String kind;    // shizuku_cmd | filter_url | domains | osint_pack | userscript | xpi
        public String nameAr;
        public String nameEn;
        public String descAr;
        public String descEn;
        public String version;
        public String author;
        public String sourceId;
        public String payload; // command, filter URL, JS code, XPI URL, or JSON array of links/domains
        public String matchHost;
        public String sha256;

        public JSONObject toJson() {
            JSONObject o = new JSONObject();
            try {
                o.put("id", id);
                o.put("section", section);
                o.put("kind", kind);
                o.put("nameAr", nameAr);
                o.put("nameEn", nameEn);
                o.put("descAr", descAr);
                o.put("descEn", descEn);
                o.put("version", version);
                o.put("author", author);
                o.put("sourceId", sourceId);
                o.put("payload", payload);
                o.put("matchHost", matchHost != null ? matchHost : "*");
                o.put("sha256", sha256 != null ? sha256 : "");
            } catch (Throwable ignored) {}
            return o;
        }

        public static WorkshopPlugin fromJson(JSONObject o) {
            WorkshopPlugin p = new WorkshopPlugin();
            p.id = o.optString("id", "plg_" + Math.abs(o.toString().hashCode()));
            p.section = o.optString("section", SECTION_OSINT).toLowerCase(Locale.ROOT);
            p.kind = o.optString("kind", "osint_pack").toLowerCase(Locale.ROOT);
            p.nameAr = o.optString("nameAr", o.optString("name", "Plugin"));
            p.nameEn = o.optString("nameEn", o.optString("name", "Plugin"));
            p.descAr = o.optString("descAr", o.optString("desc", ""));
            p.descEn = o.optString("descEn", o.optString("desc", ""));
            p.version = o.optString("version", "1.0");
            p.author = o.optString("author", "MSFVENOME");
            p.sourceId = o.optString("sourceId", "builtin");
            p.payload = o.optString("payload", "");
            p.matchHost = o.optString("matchHost", "*");
            p.sha256 = o.optString("sha256", "");
            return p;
        }
    }

    private WorkshopManager() {}

    public static boolean isPrivateSourcesOnly(Context ctx) {
        return ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getBoolean(KEY_PRIVATE_ONLY, false);
    }

    public static void setPrivateSourcesOnly(Context ctx, boolean only) {
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putBoolean(KEY_PRIVATE_ONLY, only).apply();
    }

    public static List<WorkshopSource> getSources(Context ctx) {
        List<WorkshopSource> out = new ArrayList<>();
        SharedPreferences sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        String raw = sp.getString(KEY_SOURCES, null);
        if (raw == null) {
            out = buildDefaultSources();
            saveSources(ctx, out);
            return out;
        }
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o != null) out.add(WorkshopSource.fromJson(o));
            }
        } catch (Throwable ignored) {}
        if (out.isEmpty()) {
            out = buildDefaultSources();
            saveSources(ctx, out);
        }
        return out;
    }

    public static void saveSources(Context ctx, List<WorkshopSource> list) {
        JSONArray arr = new JSONArray();
        for (WorkshopSource s : list) arr.put(s.toJson());
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putString(KEY_SOURCES, arr.toString()).apply();
    }

    public static void addCustomSource(Context ctx, String name, String url, String section, String authToken) {
        List<WorkshopSource> list = getSources(ctx);
        WorkshopSource s = new WorkshopSource();
        s.id = "custom_" + System.currentTimeMillis();
        s.name = name != null && !name.trim().isEmpty() ? name.trim() : "Private Repo";
        s.url = url != null ? url.trim() : "";
        s.section = section != null ? section : "all";
        s.enabled = true;
        s.authToken = authToken != null ? authToken.trim() : "";
        s.builtin = false;
        list.add(0, s);
        saveSources(ctx, list);
    }

    public static void removeSource(Context ctx, String sourceId) {
        List<WorkshopSource> list = getSources(ctx);
        list.removeIf(s -> s.id.equals(sourceId));
        saveSources(ctx, list);
    }

    public static void toggleSource(Context ctx, String sourceId, boolean enabled) {
        List<WorkshopSource> list = getSources(ctx);
        for (WorkshopSource s : list) {
            if (s.id.equals(sourceId)) s.enabled = enabled;
        }
        saveSources(ctx, list);
    }

    private static List<WorkshopSource> buildDefaultSources() {
        List<WorkshopSource> list = new ArrayList<>();
        WorkshopSource core = new WorkshopSource();
        core.id = "builtin_msf";
        core.name = "MSFVENOME Official Internal Catalog";
        core.url = "internal://msfvenome/workshop";
        core.section = "all";
        core.enabled = true;
        core.builtin = true;
        core.lastCount = getBuiltinPlugins().size();
        list.add(core);
        return list;
    }

    public static List<WorkshopPlugin> getCatalogForSection(Context ctx, String section) {
        Map<String, WorkshopPlugin> merged = new LinkedHashMap<>();
        List<WorkshopSource> sources = getSources(ctx);
        boolean builtinEnabled = false;
        for (WorkshopSource s : sources) {
            if ("builtin_msf".equals(s.id) && s.enabled) builtinEnabled = true;
        }
        if (builtinEnabled) {
            for (WorkshopPlugin p : getBuiltinPlugins()) {
                if (section == null || "all".equals(section) || section.equals(p.section)) {
                    merged.put(p.id, p);
                }
            }
        }
        try {
            JSONArray arr = new JSONArray(ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                    .getString(KEY_REMOTE_PLUGINS, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                WorkshopPlugin p = WorkshopPlugin.fromJson(o);
                boolean srcActive = isSourceEnabled(sources, p.sourceId);
                if (!srcActive) continue;
                if (section == null || "all".equals(section) || section.equals(p.section)) {
                    merged.put(p.id, p);
                }
            }
        } catch (Throwable ignored) {}
        return new ArrayList<>(merged.values());
    }

    private static boolean isSourceEnabled(List<WorkshopSource> sources, String sourceId) {
        if (sourceId == null || sourceId.isEmpty() || "builtin".equals(sourceId)) return true;
        for (WorkshopSource s : sources) {
            if (s.id.equals(sourceId)) return s.enabled;
        }
        return false;
    }

    public static List<WorkshopPlugin> getInstalledForSection(Context ctx, String section) {
        List<WorkshopPlugin> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                    .getString(KEY_INSTALLED, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                WorkshopPlugin p = WorkshopPlugin.fromJson(o);
                if (section == null || "all".equals(section) || section.equals(p.section)) {
                    out.add(p);
                }
            }
        } catch (Throwable ignored) {}
        return out;
    }

    public static boolean isInstalled(Context ctx, String pluginId) {
        for (WorkshopPlugin p : getInstalledForSection(ctx, null)) {
            if (p.id.equals(pluginId)) return true;
        }
        return false;
    }

    private static void saveInstalledPlugin(Context ctx, WorkshopPlugin plugin) {
        try {
            JSONArray arr = new JSONArray(ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                    .getString(KEY_INSTALLED, "[]"));
            JSONArray next = new JSONArray();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o != null && !plugin.id.equals(o.optString("id"))) {
                    next.put(o);
                }
            }
            next.put(plugin.toJson());
            ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
                    .putString(KEY_INSTALLED, next.toString()).apply();
        } catch (Throwable ignored) {}
    }

    public static void uninstallPlugin(Context ctx, WorkshopPlugin plugin, GeckoRuntime runtime) {
        try {
            JSONArray arr = new JSONArray(ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                    .getString(KEY_INSTALLED, "[]"));
            JSONArray next = new JSONArray();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o != null && !plugin.id.equals(o.optString("id"))) {
                    next.put(o);
                }
            }
            ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
                    .putString(KEY_INSTALLED, next.toString()).apply();

            if (SECTION_SHIELD.equals(plugin.section) && "filter_url".equals(plugin.kind)) {
                FilterListManager.get(ctx).removeCustomFilterUrl(plugin.payload);
            } else if (SECTION_BROWSER.equals(plugin.section) && "userscript".equals(plugin.kind)) {
                removeUserScriptByName(ctx, plugin.nameEn);
            }
        } catch (Throwable ignored) {}
    }

    public interface ActionCallback {
        void onDone(boolean ok, String message);
    }

    public static void installPluginAsync(
            Context ctx,
            WorkshopPlugin plugin,
            ShizukuHelper shizuku,
            GeckoRuntime runtime,
            boolean ar,
            ActionCallback cb
    ) {
        EXEC.execute(() -> {
            try {
                if (SECTION_SYSTEM.equals(plugin.section)) {
                    saveInstalledPlugin(ctx, plugin);
                    if ("shizuku_cmd".equals(plugin.kind) && shizuku != null && shizuku.hasShizukuPermission()) {
                        shizuku.runCommandAsync(plugin.payload, res -> MAIN.post(() -> cb.onDone(res.ok, Strings.t(ar,
                                "تم تثبيت وتشغيل إضافة النظام:\n" + res.output,
                                "System plugin installed & executed:\n" + res.output))));
                    } else {
                        MAIN.post(() -> cb.onDone(true, Strings.t(ar,
                                "تم تثبيت إضافة النظام (اضغط تشغيل لتنفيذها عبر Shizuku)",
                                "System plugin installed (tap Run to execute via Shizuku)")));
                    }
                    return;
                }

                if (SECTION_SHIELD.equals(plugin.section)) {
                    FilterListManager flm = FilterListManager.get(ctx);
                    if ("filter_url".equals(plugin.kind)) {
                        flm.addCustomFilterUrl(plugin.payload);
                        saveInstalledPlugin(ctx, plugin);
                        flm.updateEnabledListsAsync(null, (ok, count, msg) -> {
                            PortalPrivacyShield.syncExtensionState(ctx);
                            MAIN.post(() -> cb.onDone(true, Strings.t(ar,
                                    "تم تفعيل ومزامنة إضافة الدرع (" + count + " نطاق محجوب)",
                                    "Shield plugin installed & synced (" + count + " domains)")));
                        });
                        return;
                    } else if ("domains".equals(plugin.kind)) {
                        JSONArray doms = new JSONArray(plugin.payload);
                        for (int i = 0; i < doms.length(); i++) {
                            flm.addCustomBlockDomain(doms.optString(i));
                        }
                        saveInstalledPlugin(ctx, plugin);
                        PortalPrivacyShield.syncExtensionState(ctx);
                        MAIN.post(() -> cb.onDone(true, Strings.t(ar,
                                "تمت إضافة " + doms.length() + " نطاقاً إلى جدار الحماية",
                                "Added " + doms.length() + " domains to Shield blocklist")));
                        return;
                    }
                }

                if (SECTION_THEMES.equals(plugin.section) && "theme_preset".equals(plugin.kind)) {
                    JSONObject cfg = new JSONObject(plugin.payload);
                    ThemeStudioManager.applyPresetConfig(
                            ctx,
                            cfg.optString("preset", "m3_tonal"),
                            cfg.optString("accent", "#3B82F6"),
                            cfg.optString("radius", "medium"),
                            cfg.optString("density", "standard")
                    );
                    saveInstalledPlugin(ctx, plugin);
                    MAIN.post(() -> cb.onDone(true, Strings.t(ar,
                            "تم تثبيت وتطبيق الثيم بنجاح",
                            "Theme installed & applied")));
                    return;
                }

                if (SECTION_OSINT.equals(plugin.section)) {
                    int added = addOsintLinksToBookmarks(ctx, plugin.payload);
                    saveInstalledPlugin(ctx, plugin);
                    MAIN.post(() -> cb.onDone(true, Strings.t(ar,
                            "تم تثبيت حزمة OSINT وإضافة " + added + " روابط إلى الإشارات",
                            "OSINT pack installed (" + added + " tools added to Bookmarks)")));
                    return;
                }

                if (SECTION_BROWSER.equals(plugin.section)) {
                    if ("userscript".equals(plugin.kind)) {
                        addUserScript(ctx, plugin.nameEn, plugin.matchHost, plugin.payload);
                        saveInstalledPlugin(ctx, plugin);
                        MAIN.post(() -> cb.onDone(true, Strings.t(ar,
                                "تم تثبيت السكربت للمتصفح بنجاح",
                                "Browser UserScript installed")));
                        return;
                    } else if ("xpi".equals(plugin.kind)) {
                        if (runtime == null) {
                            MAIN.post(() -> cb.onDone(false, Strings.t(ar,
                                    "افتح تبويب المتصفح أولاً لتشغيل محرك GeckoView",
                                    "Open Browser tab first to initialize GeckoView")));
                            return;
                        }
                        String xpiUri = plugin.payload;
                        if (plugin.sha256 != null && !plugin.sha256.trim().isEmpty()) {
                            byte[] bytes = downloadBytes(xpiUri, null);
                            String actual = sha256Hex(bytes);
                            if (!actual.equalsIgnoreCase(plugin.sha256.trim())) {
                                MAIN.post(() -> cb.onDone(false, Strings.t(ar,
                                        "فشل فحص بصمة SHA-256 للملف!",
                                        "SHA-256 verification failed!")));
                                return;
                            }
                            File f = new File(ctx.getCacheDir(), plugin.id + ".xpi");
                            try (FileOutputStream fos = new FileOutputStream(f)) {
                                fos.write(bytes);
                            }
                            xpiUri = "file://" + f.getAbsolutePath();
                        }
                        final String installTarget = xpiUri;
                        MAIN.post(() -> {
                            try {
                                runtime.getWebExtensionController().install(installTarget)
                                        .accept(ext -> {
                                            saveInstalledPlugin(ctx, plugin);
                                            cb.onDone(true, Strings.t(ar,
                                                    "تم تثبيت إضافة المتصفح (.xpi) بنجاح",
                                                    "Browser extension (.xpi) installed"));
                                        }, err -> cb.onDone(false, Strings.t(ar,
                                                "تعذر تثبيت الإضافة: " + err.getMessage(),
                                                "Failed to install .xpi: " + err.getMessage())));
                            } catch (Throwable t) {
                                cb.onDone(false, t.getMessage());
                            }
                        });
                        return;
                    }
                }
                saveInstalledPlugin(ctx, plugin);
                MAIN.post(() -> cb.onDone(true, Strings.t(ar, "تم التثبيت", "Installed")));
            } catch (Throwable t) {
                MAIN.post(() -> cb.onDone(false, String.valueOf(t.getMessage())));
            }
        });
    }

    public static void syncAllSourcesAsync(Context ctx, boolean ar, ActionCallback cb) {
        EXEC.execute(() -> {
            List<WorkshopSource> sources = getSources(ctx);
            JSONArray remotePlugins = new JSONArray();
            int syncedSources = 0;
            StringBuilder errors = new StringBuilder();

            for (WorkshopSource src : sources) {
                if (!src.enabled || src.builtin || src.url == null || src.url.startsWith("internal://")) {
                    continue;
                }
                try {
                    byte[] raw = downloadBytes(src.url, src.authToken);
                    String text = new String(raw, StandardCharsets.UTF_8).trim();
                    JSONArray arr;
                    if (text.startsWith("{")) {
                        JSONObject root = new JSONObject(text);
                        arr = root.optJSONArray("plugins");
                        if (arr == null) arr = new JSONArray();
                    } else {
                        arr = new JSONArray(text);
                    }
                    int count = 0;
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject po = arr.optJSONObject(i);
                        if (po == null) continue;
                        po.put("sourceId", src.id);
                        remotePlugins.put(po);
                        count++;
                    }
                    src.lastSyncMs = System.currentTimeMillis();
                    src.lastCount = count;
                    syncedSources++;
                } catch (Throwable t) {
                    errors.append(src.name).append(": ").append(t.getMessage()).append("\n");
                }
            }
            saveSources(ctx, sources);
            ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
                    .putString(KEY_REMOTE_PLUGINS, remotePlugins.toString()).apply();

            int total = remotePlugins.length();
            int finalSynced = syncedSources;
            MAIN.post(() -> {
                if (errors.length() > 0 && finalSynced == 0) {
                    cb.onDone(false, errors.toString().trim());
                } else {
                    cb.onDone(true, Strings.t(ar,
                            "تمت مزامنة " + finalSynced + " مصدر (" + total + " إضافة خارجية)",
                            "Synced " + finalSynced + " source(s) (" + total + " remote plugins)"));
                }
            });
        });
    }

    public static int importCatalogJsonString(Context ctx, String rawJson, String sourceName) throws Exception {
        String text = rawJson.trim();
        JSONArray arr = text.startsWith("{")
                ? new JSONObject(text).optJSONArray("plugins")
                : new JSONArray(text);
        if (arr == null) throw new IllegalArgumentException("Missing 'plugins' JSON array");

        String srcId = "local_" + System.currentTimeMillis();
        WorkshopSource s = new WorkshopSource();
        s.id = srcId;
        s.name = sourceName != null && !sourceName.isEmpty() ? sourceName : "Imported Local Pack";
        s.url = "local://imported";
        s.section = "all";
        s.enabled = true;
        s.lastSyncMs = System.currentTimeMillis();
        s.lastCount = arr.length();
        List<WorkshopSource> sources = getSources(ctx);
        sources.add(0, s);
        saveSources(ctx, sources);

        JSONArray existing = new JSONArray(ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .getString(KEY_REMOTE_PLUGINS, "[]"));
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o != null) {
                o.put("sourceId", srcId);
                existing.put(o);
            }
        }
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
                .putString(KEY_REMOTE_PLUGINS, existing.toString()).apply();
        return arr.length();
    }

    private static int addOsintLinksToBookmarks(Context ctx, String payloadJson) {
        int added = 0;
        try {
            JSONArray links = new JSONArray(payloadJson);
            SharedPreferences sp = ctx.getSharedPreferences(PortalExtrasHelper.PREFS, Context.MODE_PRIVATE);
            JSONArray bm = new JSONArray(sp.getString(PortalExtrasHelper.KEY_BOOKMARKS, "[]"));
            for (int i = 0; i < links.length(); i++) {
                JSONObject lo = links.optJSONObject(i);
                if (lo == null) continue;
                String url = lo.optString("url", "").trim();
                String title = lo.optString("title", url).trim();
                if (url.isEmpty()) continue;
                boolean dup = false;
                for (int j = 0; j < bm.length(); j++) {
                    if (url.equalsIgnoreCase(bm.optJSONObject(j).optString("url"))) {
                        dup = true;
                        break;
                    }
                }
                if (!dup) {
                    JSONObject entry = new JSONObject();
                    entry.put("title", "[OSINT] " + title);
                    entry.put("url", url);
                    entry.put("ts", System.currentTimeMillis());
                    bm.put(entry);
                    added++;
                }
            }
            sp.edit().putString(PortalExtrasHelper.KEY_BOOKMARKS, bm.toString()).apply();
        } catch (Throwable ignored) {}
        return added;
    }

    private static void addUserScript(Context ctx, String name, String matchHost, String code) {
        try {
            SharedPreferences sp = ctx.getSharedPreferences(PortalExtrasHelper.PREFS, Context.MODE_PRIVATE);
            JSONArray arr = new JSONArray(sp.getString(PortalExtrasHelper.KEY_AUTOSCRIPTS, "[]"));
            JSONArray next = new JSONArray();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o != null && !name.equals(o.optString("name"))) next.put(o);
            }
            JSONObject obj = new JSONObject();
            obj.put("name", name);
            obj.put("host", matchHost != null && !matchHost.isEmpty() ? matchHost : "*");
            obj.put("code", code);
            obj.put("enabled", true);
            next.put(obj);
            sp.edit().putString(PortalExtrasHelper.KEY_AUTOSCRIPTS, next.toString()).apply();
        } catch (Throwable ignored) {}
    }

    private static void removeUserScriptByName(Context ctx, String name) {
        try {
            SharedPreferences sp = ctx.getSharedPreferences(PortalExtrasHelper.PREFS, Context.MODE_PRIVATE);
            JSONArray arr = new JSONArray(sp.getString(PortalExtrasHelper.KEY_AUTOSCRIPTS, "[]"));
            JSONArray next = new JSONArray();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o != null && !name.equals(o.optString("name"))) next.put(o);
            }
            sp.edit().putString(PortalExtrasHelper.KEY_AUTOSCRIPTS, next.toString()).apply();
        } catch (Throwable ignored) {}
    }

    private static byte[] downloadBytes(String urlStr, String authToken) throws Exception {
        Request.Builder rb = new Request.Builder()
                .url(urlStr)
                .header("User-Agent", "MSFVENOME-Workshop/14.4");
        if (authToken != null && !authToken.trim().isEmpty()) {
            String tok = authToken.trim();
            rb.header("Authorization", tok.contains(" ") ? tok : ("Bearer " + tok));
        }
        try (Response resp = HTTP.newCall(rb.build()).execute()) {
            if (!resp.isSuccessful() || resp.body() == null) {
                throw new IllegalStateException("HTTP " + resp.code());
            }
            return resp.body().bytes();
        }
    }

    private static String sha256Hex(byte[] data) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        byte[] digest = md.digest(data);
        StringBuilder sb = new StringBuilder();
        for (byte b : digest) sb.append(String.format(Locale.US, "%02x", b));
        return sb.toString();
    }

    public static String getRepoTemplateJson() {
        return "{\n"
                + "  \"repo\": \"My Private MSFVENOME Workshop\",\n"
                + "  \"plugins\": [\n"
                + "    {\n"
                + "      \"id\": \"my_shield_list\",\n"
                + "      \"section\": \"shield\",\n"
                + "      \"kind\": \"filter_url\",\n"
                + "      \"nameAr\": \"قائمة حجب مخصصة\",\n"
                + "      \"nameEn\": \"Custom Shield List\",\n"
                + "      \"descAr\": \"حجب التتبع والإعلانات من مصدري الخاص\",\n"
                + "      \"descEn\": \"Blocks trackers from my private source\",\n"
                + "      \"version\": \"1.0\",\n"
                + "      \"author\": \"Me\",\n"
                + "      \"payload\": \"https://example.com/blocklist.txt\"\n"
                + "    },\n"
                + "    {\n"
                + "      \"id\": \"my_sys_tweak\",\n"
                + "      \"section\": \"system\",\n"
                + "      \"kind\": \"shizuku_cmd\",\n"
                + "      \"nameAr\": \"تنظيف كاش النظام\",\n"
                + "      \"nameEn\": \"Trim App Caches\",\n"
                + "      \"descAr\": \"تحرير مساحة التخزين عبر Shizuku\",\n"
                + "      \"descEn\": \"Free cache storage via Shizuku\",\n"
                + "      \"version\": \"1.0\",\n"
                + "      \"author\": \"Me\",\n"
                + "      \"payload\": \"pm trim-caches 1024M\"\n"
                + "    }\n"
                + "  ]\n"
                + "}";
    }

    private static List<WorkshopPlugin> getBuiltinPlugins() {
        List<WorkshopPlugin> list = new ArrayList<>();

        // --- SYSTEM WORKSHOP PLUGINS ---
        list.add(make("sys_trim_caches", SECTION_SYSTEM, "shizuku_cmd",
                "تحرير الكاش الشامل (Trim Caches)", "Global Cache Trimmer",
                "ينظف الكاش المؤقت للتطبيقات عبر Shizuku لتسريع الهاتف",
                "Trims system & app caches via Shizuku to reclaim space",
                "1.0", "pm trim-caches 2048M", "*"));

        list.add(make("sys_disable_analytics", SECTION_SYSTEM, "shizuku_cmd",
                "تعطيل تقارير الأعطال والـ Telemetry", "System Telemetry Blocker",
                "يوقف إرسال تقارير التشخيص والأخطاء لنظام أندرويد",
                "Disables Android diagnostic & usage reporting settings",
                "1.1", "settings put global send_action_app_error 0 && settings put secure user_setup_complete 1", "*"));

        list.add(make("sys_anim_fast", SECTION_SYSTEM, "shizuku_cmd",
                "تسريع واجهة النظام 0.5x", "0.5x Snappy UI Animations",
                "يجعل تنقلات النظام وفتح النوافذ أسرع بمرتين",
                "Sets window, transition & animator scale to 0.5x via Shizuku",
                "1.0", "settings put global window_animation_scale 0.5 && settings put global transition_animation_scale 0.5 && settings put global animator_duration_scale 0.5", "*"));

        list.add(make("sys_wifi_scan_unthrottle", SECTION_SYSTEM, "shizuku_cmd",
                "فتح حد فحص شبكات Wi-Fi", "Disable Wi-Fi Scan Throttling",
                "يرفع قيد أندرويد على سرعة مسح شبكات Wi-Fi لأدوات الشبكة",
                "Disables Android Wi-Fi scan throttling for faster radar scans",
                "1.0", "settings put global wifi_scan_throttle_enabled 0", "*"));

        list.add(make("sys_art_speed", SECTION_SYSTEM, "shizuku_cmd",
                "تسريع تشغيل التطبيقات (ART Speed)", "ART Speed Profile Compile",
                "يعيد تجميع حزم التطبيقات بوضع speed-profile لأداء أعلى",
                "Runs background dexopt speed-profile compilation via cmd package",
                "1.0", "cmd package bg-dexopt-job", "*"));

        list.add(make("sys_net_dns_reset", SECTION_SYSTEM, "shizuku_cmd",
                "إعادة ضبط Private DNS للتلقائي", "Reset Private DNS to Auto",
                "يعيد إعداد DNS النظام إلى الوضع التلقائي إذا تعثر الاتصال",
                "Resets system private_dns_mode back to opportunistic",
                "1.0", "settings put global private_dns_mode opportunistic", "*"));

        // --- SHIELD WORKSHOP PLUGINS ---
        list.add(make("shd_oisd_small", SECTION_SHIELD, "filter_url",
                "قائمة OISD Basic (حجب إعلانات وتتبع)", "OISD Basic Blocklist",
                "قائمة نظيفة وخفيفة لحظر المتعقبات والنوافذ المزعجة",
                "Clean, low-false-positive ad & tracker blocklist",
                "2.0", "https://small.oisd.nl/domainswild2", "*"));

        list.add(make("shd_oisd_big", SECTION_SHIELD, "filter_url",
                "قائمة OISD Big (حماية شاملة)", "OISD Big Comprehensive List",
                "قائمة OISD الكاملة لحجب الإعلانات والمتعقبات والبرمجيات الخبيثة",
                "Full OISD blocklist covering ads, trackers & telemetry",
                "2.0", "https://big.oisd.nl/domainswild2", "*"));

        list.add(make("shd_urlhaus", SECTION_SHIELD, "filter_url",
                "URLhaus Malware Domains", "URLhaus Malware Domains",
                "حظر نطاقات البرمجيات الخبيثة والتصيد النشطة من abuse.ch",
                "Blocks active malware & phishing domains from abuse.ch",
                "1.5", "https://urlhaus.abuse.ch/downloads/hostfile/", "*"));

        list.add(make("shd_hagezi_pro", SECTION_SHIELD, "filter_url",
                "HaGeZi Multi PRO", "HaGeZi Multi PRO Blocklist",
                "أقوى قائمة شاملة لحظر التتبع والقياس عن بُعد والإعلانات",
                "Comprehensive tracker, telemetry & ad blocklist by HaGeZi",
                "3.0", "https://cdn.jsdelivr.net/gh/hagezi/dns-blocklists@latest/domains/pro.txt", "*"));

        list.add(make("shd_phishing_army", SECTION_SHIELD, "filter_url",
                "Phishing Army (مكافحة التصيد)", "Phishing Army Blocklist",
                "حظر مواقع التصيد والاحتيال المحدّثة يومياً",
                "Daily updated phishing & scam domain blocklist",
                "1.2", "https://phishing.army/download/phishing_army_blocklist.txt", "*"));

        list.add(make("shd_telemetry_pack", SECTION_SHIELD, "domains",
                "حزمة حظر Telemetry الهاتف", "OEM & SDK Telemetry Pack",
                "يحظر نطاقات التحليلات المشهورة في التطبيقات والمتصفح",
                "Blocks common mobile analytics & fingerprinting endpoints",
                "1.0", "[\"app-measurement.com\",\"firebaselogging-pa.googleapis.com\",\"metrics.icloud.com\",\"telemetry.mozilla.org\",\"data.mistat.xiaomi.com\"]", "*"));

        // --- OSINT WORKSHOP PLUGINS ---
        list.add(make("osint_threat_pack", SECTION_OSINT, "osint_pack",
                "حزمة استخبارات التهديدات (Threat Pack)", "Threat Intel Quick Pack",
                "يضيف VirusTotal وAbuseIPDB وurlscan.io وShodan وcrt.sh إلى إشاراتك",
                "Adds VirusTotal, AbuseIPDB, urlscan.io, Shodan & crt.sh to Bookmarks",
                "1.2", "[{\"title\":\"urlscan.io\",\"url\":\"https://urlscan.io/\"},{\"title\":\"AbuseIPDB\",\"url\":\"https://www.abuseipdb.com/\"},{\"title\":\"Shodan\",\"url\":\"https://www.shodan.io/\"},{\"title\":\"crt.sh\",\"url\":\"https://crt.sh/\"},{\"title\":\"Censys\",\"url\":\"https://search.censys.io/\"}]", "*"));

        list.add(make("osint_breach_pack", SECTION_OSINT, "osint_pack",
                "حزمة فحص التسريبات والهويات", "Breach & Identity OSINT Pack",
                "يضيف HaveIBeenPwned وEpieos وWhatsMyName وIntelX مباشرة",
                "Adds HaveIBeenPwned, Epieos, WhatsMyName & IntelX to Bookmarks",
                "1.1", "[{\"title\":\"HaveIBeenPwned\",\"url\":\"https://haveibeenpwned.com/\"},{\"title\":\"Epieos\",\"url\":\"https://epieos.com/\"},{\"title\":\"WhatsMyName\",\"url\":\"https://whatsmyname.app/\"},{\"title\":\"IntelX\",\"url\":\"https://intelx.io/\"}]", "*"));

        list.add(make("osint_geo_pack", SECTION_OSINT, "osint_pack",
                "حزمة الخرائط والطيران والسفن", "Geo, Aviation & Maritime Pack",
                "يضيف FlightRadar24 وADS-B Exchange وMarineTraffic وSentinel Hub",
                "Adds FlightRadar24, ADS-B Exchange, MarineTraffic & Sentinel Hub",
                "1.0", "[{\"title\":\"ADS-B Exchange\",\"url\":\"https://globe.adsbexchange.com/\"},{\"title\":\"FlightRadar24\",\"url\":\"https://www.flightradar24.com/\"},{\"title\":\"MarineTraffic\",\"url\":\"https://www.marinetraffic.com/\"},{\"title\":\"Sentinel Hub\",\"url\":\"https://apps.sentinel-hub.com/eo-browser/\"}]", "*"));

        list.add(make("osint_malware_pack", SECTION_OSINT, "osint_pack",
                "حزمة فحص البرمجيات الخبيثة (Sandboxes)", "Malware & Sandbox Pack",
                "يضيف ANY.RUN وHybrid Analysis وMalwareBazaar وJoe Sandbox",
                "Adds ANY.RUN, Hybrid Analysis, MalwareBazaar & Joe Sandbox",
                "1.0", "[{\"title\":\"ANY.RUN\",\"url\":\"https://app.any.run/\"},{\"title\":\"Hybrid Analysis\",\"url\":\"https://www.hybrid-analysis.com/\"},{\"title\":\"MalwareBazaar\",\"url\":\"https://bazaar.abuse.ch/\"},{\"title\":\"Joe Sandbox\",\"url\":\"https://www.joesandbox.com/\"}]", "*"));

        // --- BROWSER / PORTAL WORKSHOP PLUGINS (REAL MOZILLA XPI + USERSCRIPTS) ---
        list.add(make("brw_ublock_xpi", SECTION_BROWSER, "xpi",
                "uBlock Origin (موزيلا الرسمي)", "uBlock Origin (Mozilla .xpi)",
                "أشهر مانع إعلانات ومتعقبات لمتصفح Firefox / GeckoView",
                "Official Mozilla Add-on: efficient wide-spectrum blocker",
                "AMO", "https://addons.mozilla.org/firefox/downloads/latest/ublock-origin/latest.xpi", "*"));

        list.add(make("brw_darkreader_xpi", SECTION_BROWSER, "xpi",
                "Dark Reader (الوضع الليلي لموزيلا)", "Dark Reader (Mozilla .xpi)",
                "يحول أي موقع للوضع الداكن تلقائياً من إضافات موزيلا",
                "Official Mozilla Add-on: dark theme for every website",
                "AMO", "https://addons.mozilla.org/firefox/downloads/latest/darkreader/latest.xpi", "*"));

        list.add(make("brw_privacybadger_xpi", SECTION_BROWSER, "xpi",
                "Privacy Badger (حماية موزيلا EFF)", "Privacy Badger (Mozilla .xpi)",
                "يكتشف ويحظر المتعقبات الخفية تلقائياً من منظمة EFF",
                "Official Mozilla Add-on: automatically learns to block invisible trackers",
                "AMO", "https://addons.mozilla.org/firefox/downloads/latest/privacy-badger17/latest.xpi", "*"));

        list.add(make("brw_cookie_editor_xpi", SECTION_BROWSER, "xpi",
                "Cookie-Editor (محرر الكوكيز)", "Cookie-Editor (Mozilla .xpi)",
                "عرض وتعديل وتصدير واستيراد الكوكيز لأي موقع بسهولة",
                "Official Mozilla Add-on: create, edit, import & export cookies",
                "AMO", "https://addons.mozilla.org/firefox/downloads/latest/cookie-editor/latest.xpi", "*"));

        list.add(make("brw_wappalyzer_xpi", SECTION_BROWSER, "xpi",
                "Wappalyzer (كاشف تقنيات المواقع)", "Wappalyzer (Mozilla .xpi)",
                "يكشف السيرفر والبرمجيات والأطر المستخدمة في أي موقع",
                "Official Mozilla Add-on: identify technologies on any website",
                "AMO", "https://addons.mozilla.org/firefox/downloads/latest/wappalyzer/latest.xpi", "*"));

        list.add(make("brw_clearurls_xpi", SECTION_BROWSER, "xpi",
                "ClearURLs (تنظيف روابط التتبع)", "ClearURLs (Mozilla .xpi)",
                "يزيل معاملات التتبع من الروابط تلقائياً قبل فتحها",
                "Official Mozilla Add-on: removes tracking elements from URLs",
                "AMO", "https://addons.mozilla.org/firefox/downloads/latest/clearurls/latest.xpi", "*"));

        list.add(make("brw_bitwarden_xpi", SECTION_BROWSER, "xpi",
                "Bitwarden (مدير كلمات المرور)", "Bitwarden (Mozilla .xpi)",
                "إضافة موزيلا الرسمية لإدارة وملء كلمات المرور المشفرة",
                "Official Mozilla Add-on: secure & free password manager",
                "AMO", "https://addons.mozilla.org/firefox/downloads/latest/bitwarden-password-manager/latest.xpi", "*"));

        list.add(make("brw_singlefile_xpi", SECTION_BROWSER, "xpi",
                "SingleFile (حفظ الصفحة كاملة)", "SingleFile (Mozilla .xpi)",
                "يحفظ أي صفحة ويب كاملة في ملف HTML واحد للعمل أوفلاين",
                "Official Mozilla Add-on: save complete web pages as a single HTML file",
                "AMO", "https://addons.mozilla.org/firefox/downloads/latest/single-file/latest.xpi", "*"));

        list.add(make("brw_canvasblocker_xpi", SECTION_BROWSER, "xpi",
                "CanvasBlocker (حماية البصمة)", "CanvasBlocker (Mozilla .xpi)",
                "يمنع المواقع من تتبع بصمة Canvas وAudio وWebGL",
                "Official Mozilla Add-on: prevents JS fingerprinting APIs",
                "AMO", "https://addons.mozilla.org/firefox/downloads/latest/canvasblocker/latest.xpi", "*"));

        list.add(make("brw_ioc_extractor", SECTION_BROWSER, "userscript",
                "مستخرج IOCs والروابط من أي صفحة", "Page IOC & Email Extractor",
                "يضيف زراً عائماً لاستخراج الإيميلات والـ IPs والروابط من الصفحة المفتوحة",
                "Adds a floating extractor for emails, IPs & domains on any page",
                "1.0", "if(!document.getElementById('msf-ioc-fab')){let b=document.createElement('button');b.id='msf-ioc-fab';b.textContent='IOC';b.style='position:fixed;bottom:16px;right:16px;z-index:999999;background:#2563eb;color:#fff;border:none;border-radius:999px;padding:8px 12px;font:bold 11px sans-serif;opacity:.85';b.onclick=()=>{let t=document.body.innerText||'';let em=[...new Set(t.match(/[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}/g)||[])];let ip=[...new Set(t.match(/\\b(?:\\d{1,3}\\.){3}\\d{1,3}\\b/g)||[])];alert('Emails ('+em.length+'):\\n'+em.slice(0,15).join('\\n')+'\\n\\nIPs ('+ip.length+'):\\n'+ip.slice(0,15).join('\\n'));};document.body.appendChild(b);}", "*"));

        list.add(make("brw_enable_copy", SECTION_BROWSER, "userscript",
                "فك قفل النسخ والزر الأيمن", "Unlock Copy & Right-Click",
                "يزيل قيود منع النسخ وتحديد النص في المواقع المقيدة",
                "Re-enables text selection, copy & context menu on locked sites",
                "1.0", "['copy','cut','paste','contextmenu','selectstart'].forEach(e=>document.addEventListener(e,ev=>ev.stopPropagation(),true));let st=document.createElement('style');st.textContent='*{user-select:text!important;-webkit-user-select:text!important;}';document.head.appendChild(st);", "*"));

        // --- THEMES WORKSHOP PLUGINS ---
        list.add(make("thm_liquid_glass", SECTION_THEMES, "theme_preset",
                "زجاج سائل (Liquid Glass)", "Liquid Glass Theme",
                "خلفيات زجاجية شفافة بحواف مائية مضيئة وزوايا ناعمة جداً",
                "Translucent liquid glass surfaces with luminous cyan borders & pill curves",
                "1.0", "{\"preset\":\"liquid_glass\",\"accent\":\"#38BDF8\",\"radius\":\"pill\",\"density\":\"clean\"}", "*"));

        list.add(make("thm_frosted_glass", SECTION_THEMES, "theme_preset",
                "زجاج ضبابي (Frosted Glass)", "Frosted Glass Theme",
                "تأثير زجاجي داكن هادئ مع تباين مريح للعين",
                "Smoky frosted glass cards with balanced slate contrast",
                "1.0", "{\"preset\":\"frosted_glass\",\"accent\":\"#818CF8\",\"radius\":\"medium\",\"density\":\"standard\"}", "*"));

        list.add(make("thm_material_you", SECTION_THEMES, "theme_preset",
                "ماتيريال يو (Material You Dynamic)", "Material You Dynamic",
                "ألوان ديناميكية متناغمة مستوحاة من أندرويد 14/15",
                "Dynamic Android tonal palette with soft rounded Material surfaces",
                "1.0", "{\"preset\":\"material_you\",\"accent\":\"#A78BFA\",\"radius\":\"pill\",\"density\":\"standard\"}", "*"));

        list.add(make("thm_solid_carbon", SECTION_THEMES, "theme_preset",
                "كربون صلب صافي (Solid Clean)", "Solid Carbon Clean",
                "مظهر صلب بدون شفافية ووضع صافي غير مزدحم",
                "Crisp matte solid dark cards in Clean uncluttered mode",
                "1.0", "{\"preset\":\"solid_carbon\",\"accent\":\"#3B82F6\",\"radius\":\"compact\",\"density\":\"clean\"}", "*"));

        list.add(make("thm_cyber_neon", SECTION_THEMES, "theme_preset",
                "سايبر نيون (Cyber Neon)", "Cyber Neon Theme",
                "مظهر تقني داكن بإضاءة خضراء سيبرانية حادة",
                "High-contrast cyber dark surfaces with emerald neon borders",
                "1.0", "{\"preset\":\"cyber_neon\",\"accent\":\"#10B981\",\"radius\":\"sharp\",\"density\":\"standard\"}", "*"));

        list.add(make("thm_minimal_light", SECTION_THEMES, "theme_preset",
                "الوضع النهاري الصافي (Minimal Light)", "Minimal Light Theme",
                "واجهة نهارية بيضاء صافية ومريحة للقراءة الطويلة",
                "Clean daylight light-mode UI with soft slate borders",
                "1.0", "{\"preset\":\"minimal_light\",\"accent\":\"#2563EB\",\"radius\":\"medium\",\"density\":\"clean\"}", "*"));

        return list;
    }

    public interface SearchCallback {
        void onResults(boolean ok, List<WorkshopPlugin> results, String message);
    }

    public static void searchMozillaAmoAsync(String query, SearchCallback cb) {
        EXEC.execute(() -> {
            try {
                String q = query == null ? "" : query.trim();
                String url = "https://addons.mozilla.org/api/v5/addons/search/?q="
                        + java.net.URLEncoder.encode(q.isEmpty() ? "privacy" : q, "UTF-8")
                        + "&app=android&type=extension&sort=users&page_size=15";
                byte[] raw = downloadBytes(url, null);
                JSONObject root = new JSONObject(new String(raw, StandardCharsets.UTF_8));
                JSONArray results = root.optJSONArray("results");
                List<WorkshopPlugin> out = new ArrayList<>();
                if (results != null) {
                    for (int i = 0; i < results.length(); i++) {
                        JSONObject item = results.optJSONObject(i);
                        if (item == null) continue;
                        String slug = item.optString("slug", "");
                        String name = extractLocalized(item.opt("name"), slug);
                        String summary = extractLocalized(item.opt("summary"), "Mozilla Firefox Add-on");
                        JSONObject curVer = item.optJSONObject("current_version");
                        String ver = curVer != null ? curVer.optString("version", "latest") : "latest";
                        String xpiUrl = "";
                        if (curVer != null && curVer.optJSONObject("file") != null) {
                            xpiUrl = curVer.optJSONObject("file").optString("url", "");
                        }
                        if (xpiUrl.isEmpty() && !slug.isEmpty()) {
                            xpiUrl = "https://addons.mozilla.org/firefox/downloads/latest/" + slug + "/latest.xpi";
                        }
                        if (xpiUrl.isEmpty()) continue;
                        WorkshopPlugin p = make("amo_" + slug, SECTION_BROWSER, "xpi",
                                name, name, summary, summary, ver, xpiUrl, "*");
                        p.sourceId = "amo_live";
                        out.add(p);
                    }
                }
                MAIN.post(() -> cb.onResults(true, out, "AMO: " + out.size()));
            } catch (Throwable t) {
                MAIN.post(() -> cb.onResults(false, new ArrayList<>(), String.valueOf(t.getMessage())));
            }
        });
    }

    public static void searchFilterListsAsync(String query, SearchCallback cb) {
        EXEC.execute(() -> {
            try {
                String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
                byte[] raw = downloadBytes("https://api.filterlists.com/lists", null);
                JSONArray arr = new JSONArray(new String(raw, StandardCharsets.UTF_8));
                List<WorkshopPlugin> out = new ArrayList<>();
                for (int i = 0; i < arr.length() && out.size() < 20; i++) {
                    JSONObject item = arr.optJSONObject(i);
                    if (item == null) continue;
                    String name = item.optString("name", "").trim();
                    String desc = item.optString("description", "").trim();
                    JSONArray viewUrls = item.optJSONArray("viewUrls");
                    String listUrl = (viewUrls != null && viewUrls.length() > 0) ? viewUrls.optString(0, "") : "";
                    if (listUrl.isEmpty() || !listUrl.startsWith("http")) continue;
                    if (!q.isEmpty() && !name.toLowerCase(Locale.ROOT).contains(q)
                            && !desc.toLowerCase(Locale.ROOT).contains(q)) {
                        continue;
                    }
                    int id = item.optInt("id", i);
                    WorkshopPlugin p = make("fl_" + id, SECTION_SHIELD, "filter_url",
                            name, name,
                            desc.isEmpty() ? listUrl : desc,
                            desc.isEmpty() ? listUrl : desc,
                            "FilterLists", listUrl, "*");
                    p.sourceId = "filterlists_live";
                    out.add(p);
                }
                MAIN.post(() -> cb.onResults(true, out, "FilterLists: " + out.size()));
            } catch (Throwable t) {
                MAIN.post(() -> cb.onResults(false, new ArrayList<>(), String.valueOf(t.getMessage())));
            }
        });
    }

    private static String extractLocalized(Object obj, String fallback) {
        if (obj instanceof String) return (String) obj;
        if (obj instanceof JSONObject) {
            JSONObject jo = (JSONObject) obj;
            if (jo.has("ar")) return jo.optString("ar", fallback);
            if (jo.has("en-US")) return jo.optString("en-US", fallback);
            java.util.Iterator<String> it = jo.keys();
            if (it.hasNext()) return jo.optString(it.next(), fallback);
        }
        return fallback;
    }

    private static WorkshopPlugin make(
            String id, String section, String kind,
            String nameAr, String nameEn, String descAr, String descEn,
            String version, String payload, String matchHost) {
        WorkshopPlugin p = new WorkshopPlugin();
        p.id = id;
        p.section = section;
        p.kind = kind;
        p.nameAr = nameAr;
        p.nameEn = nameEn;
        p.descAr = descAr;
        p.descEn = descEn;
        p.version = version;
        p.author = "MSFVENOME";
        p.sourceId = "builtin_msf";
        p.payload = payload;
        p.matchHost = matchHost;
        p.sha256 = "";
        return p;
    }
}
