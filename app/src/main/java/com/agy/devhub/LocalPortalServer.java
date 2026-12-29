package com.agy.devhub;

import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Serves the Primary Portal HTML (built-in launchpad.html or user-replaced primary file)
 * and any user-imported HTML files over a local loopback HTTP origin so GeckoView
 * (or an external browser) gets a real Secure Context.
 */
public final class LocalPortalServer {

    private static final int PREFERRED_PORT = 47832;
    private static final String CUSTOM_DIR = "custom_pages";
    private static final String PRIMARY_OVERRIDE_FILE = "primary_override.html";
    private static final String PREFS_CUSTOM = "devhub_custom_files";
    private static final String KEY_ITEMS = "items_json";
    private static final String KEY_PRIMARY_NAME = "primary_override_name";
    private static final String KEY_PRIMARY_SIZE = "primary_override_size";

    public static final class CustomHtmlEntry {
        public final String id;
        public final String name;
        public final long sizeBytes;

        public CustomHtmlEntry(String id, String name, long sizeBytes) {
            this.id = id;
            this.name = name;
            this.sizeBytes = sizeBytes;
        }
    }

    public static final class PrimaryFileInfo {
        public final boolean isCustomOverride;
        public final String name;
        public final long sizeBytes;

        public PrimaryFileInfo(boolean isCustomOverride, String name, long sizeBytes) {
            this.isCustomOverride = isCustomOverride;
            this.name = name;
            this.sizeBytes = sizeBytes;
        }
    }

    public static final class TabPreview {
        public final int index;
        public final String title;
        public final String url;
        public final String snippet;
        public final boolean active;

        public TabPreview(int index, String title, String url, String snippet, boolean active) {
            this.index = index;
            this.title = title;
            this.url = url;
            this.snippet = snippet;
            this.active = active;
        }
    }

    public interface TabSnapshotProvider {
        List<TabPreview> getTabsSnapshot();
    }

    private static volatile TabSnapshotProvider sTabProvider;

    public static void setTabSnapshotProvider(TabSnapshotProvider provider) {
        sTabProvider = provider;
    }

    private final Context appContext;
    private final byte[] defaultHtmlBytes;
    private ServerSocket serverSocket;
    private ExecutorService executor;
    private volatile boolean running;
    private int boundPort = PREFERRED_PORT;

    public LocalPortalServer(Context context) throws IOException {
        this.appContext = context.getApplicationContext();
        this.defaultHtmlBytes = readAsset(appContext, "launchpad.html");
        File override = new File(new File(appContext.getFilesDir(), CUSTOM_DIR), PRIMARY_OVERRIDE_FILE);
        if (override.exists() && override.isFile() && override.length() == 491158L) {
            clearPrimaryOverride(appContext);
        }
    }

    public synchronized void start() throws IOException {
        if (running) return;
        InetAddress loopback = InetAddress.getByName("127.0.0.1");
        try {
            serverSocket = new ServerSocket(PREFERRED_PORT, 16, loopback);
        } catch (IOException busy) {
            serverSocket = new ServerSocket(0, 16, loopback);
        }
        boundPort = serverSocket.getLocalPort();
        running = true;
        executor = Executors.newCachedThreadPool();
        Thread acceptThread = new Thread(this::acceptLoop, "portal-http-accept");
        acceptThread.setDaemon(true);
        acceptThread.start();
    }

    public synchronized void stop() {
        running = false;
        if (serverSocket != null) {
            try {
                serverSocket.close();
            } catch (IOException ignored) {
            }
            serverSocket = null;
        }
        if (executor != null) {
            executor.shutdownNow();
            executor = null;
        }
    }

    public String getStartHubUrl() {
        return "http://127.0.0.1:" + boundPort + "/home";
    }

    public String getPrimaryUrl() {
        return "http://127.0.0.1:" + boundPort + "/";
    }

    public String getCustomUrl(String id) {
        return "http://127.0.0.1:" + boundPort + "/custom/" + id;
    }

    public String resolveUrlForSelection(String selectionKey) {
        if ("home".equals(selectionKey) || "standalone".equals(selectionKey)) {
            return getStartHubUrl();
        }
        if (selectionKey != null && selectionKey.startsWith("custom:")) {
            String id = selectionKey.substring("custom:".length());
            for (CustomHtmlEntry e : listCustomHtml(appContext)) {
                if (e.id.equals(id)) {
                    return getCustomUrl(id);
                }
            }
        }
        return getPrimaryUrl();
    }

    // --- Primary File Override Management ---

    public static PrimaryFileInfo getPrimaryFileInfo(Context ctx, boolean ar) {
        File override = new File(new File(ctx.getFilesDir(), CUSTOM_DIR), PRIMARY_OVERRIDE_FILE);
        SharedPreferences sp = ctx.getSharedPreferences(PREFS_CUSTOM, Context.MODE_PRIVATE);
        if (override.exists() && override.isFile()) {
            String name = sp.getString(KEY_PRIMARY_NAME, "custom_primary.html");
            long size = sp.getLong(KEY_PRIMARY_SIZE, override.length());
            return new PrimaryFileInfo(true, name, size);
        }
        return new PrimaryFileInfo(false,
                Strings.t(ar, "بوابة OSINT v2 Pro المدمجة (1,916 أداة)", "OSINT Launchpad v2 Pro (Built-in)"),
                491663L);
    }

    public static PrimaryFileInfo setPrimaryOverride(Context ctx, Uri uri) throws IOException {
        String name = resolveDisplayName(ctx, uri);
        if (name == null || name.trim().isEmpty()) {
            name = "primary.html";
        }
        File dir = new File(ctx.getFilesDir(), CUSTOM_DIR);
        if (!dir.exists() && !dir.mkdirs()) {
            throw new IOException("Cannot create custom_pages dir");
        }
        File outFile = new File(dir, PRIMARY_OVERRIDE_FILE);
        long total = copyUriToFile(ctx, uri, outFile);
        ctx.getSharedPreferences(PREFS_CUSTOM, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_PRIMARY_NAME, name)
                .putLong(KEY_PRIMARY_SIZE, total)
                .apply();
        return new PrimaryFileInfo(true, name, total);
    }

    public static void clearPrimaryOverride(Context ctx) {
        File outFile = new File(new File(ctx.getFilesDir(), CUSTOM_DIR), PRIMARY_OVERRIDE_FILE);
        if (outFile.exists()) {
            //noinspection ResultOfMethodCallIgnored
            outFile.delete();
        }
        ctx.getSharedPreferences(PREFS_CUSTOM, Context.MODE_PRIVATE)
                .edit()
                .remove(KEY_PRIMARY_NAME)
                .remove(KEY_PRIMARY_SIZE)
                .apply();
    }

    // --- Custom HTML File Storage ---

    public static CustomHtmlEntry importCustomHtml(Context ctx, Uri uri) throws IOException {
        String displayName = resolveDisplayName(ctx, uri);
        if (displayName == null || displayName.trim().isEmpty()) {
            displayName = "page.html";
        }
        String id = "p" + System.currentTimeMillis();
        File dir = new File(ctx.getFilesDir(), CUSTOM_DIR);
        if (!dir.exists() && !dir.mkdirs()) {
            throw new IOException("Cannot create custom_pages dir");
        }
        File outFile = new File(dir, id + ".html");
        long total = copyUriToFile(ctx, uri, outFile);

        List<CustomHtmlEntry> list = listCustomHtml(ctx);
        CustomHtmlEntry entry = new CustomHtmlEntry(id, displayName, total);
        list.add(0, entry);
        saveCustomList(ctx, list);
        return entry;
    }

    public static CustomHtmlEntry importCustomHtmlBytes(Context ctx, String displayName, byte[] data) throws IOException {
        if (displayName == null || displayName.trim().isEmpty()) {
            displayName = "saved_page.html";
        }
        String id = "p" + System.currentTimeMillis() + "_" + (int) (Math.random() * 900 + 100);
        File dir = new File(ctx.getFilesDir(), CUSTOM_DIR);
        if (!dir.exists() && !dir.mkdirs()) {
            throw new IOException("Cannot create custom_pages dir");
        }
        File outFile = new File(dir, id + ".html");
        try (FileOutputStream fos = new FileOutputStream(outFile)) {
            fos.write(data);
        }
        List<CustomHtmlEntry> list = listCustomHtml(ctx);
        CustomHtmlEntry entry = new CustomHtmlEntry(id, displayName, data.length);
        list.add(0, entry);
        saveCustomList(ctx, list);
        return entry;
    }

    public static byte[] readCustomHtmlBytes(Context ctx, String id) {
        if (id == null || id.isEmpty()) return null;
        File f = new File(new File(ctx.getFilesDir(), CUSTOM_DIR), id + ".html");
        if (!f.exists()) return null;
        try (FileInputStream fis = new FileInputStream(f);
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            int r;
            while ((r = fis.read(buf)) != -1) {
                bos.write(buf, 0, r);
            }
            return bos.toByteArray();
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static List<CustomHtmlEntry> listCustomHtml(Context ctx) {
        List<CustomHtmlEntry> out = new ArrayList<>();
        SharedPreferences sp = ctx.getSharedPreferences(PREFS_CUSTOM, Context.MODE_PRIVATE);
        String raw = sp.getString(KEY_ITEMS, "[]");
        try {
            JSONArray arr = new JSONArray(raw);
            File dir = new File(ctx.getFilesDir(), CUSTOM_DIR);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String id = o.optString("id", "");
                String name = o.optString("name", "page.html");
                long size = o.optLong("size", 0L);
                if (!id.isEmpty() && new File(dir, id + ".html").exists()) {
                    out.add(new CustomHtmlEntry(id, name, size));
                }
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    public static void deleteCustomHtml(Context ctx, String id) {
        File f = new File(new File(ctx.getFilesDir(), CUSTOM_DIR), id + ".html");
        if (f.exists()) {
            //noinspection ResultOfMethodCallIgnored
            f.delete();
        }
        List<CustomHtmlEntry> list = listCustomHtml(ctx);
        List<CustomHtmlEntry> updated = new ArrayList<>();
        for (CustomHtmlEntry e : list) {
            if (!e.id.equals(id)) updated.add(e);
        }
        saveCustomList(ctx, updated);
    }

    private static long copyUriToFile(Context ctx, Uri uri, File outFile) throws IOException {
        long total = 0;
        try (InputStream is = ctx.getContentResolver().openInputStream(uri);
             FileOutputStream fos = new FileOutputStream(outFile)) {
            if (is == null) throw new IOException("Cannot open selected file");
            byte[] buf = new byte[8192];
            int n;
            while ((n = is.read(buf)) != -1) {
                fos.write(buf, 0, n);
                total += n;
                if (total > 20 * 1024 * 1024) {
                    throw new IOException("File too large (>20MB)");
                }
            }
        }
        return total;
    }

    private static void saveCustomList(Context ctx, List<CustomHtmlEntry> list) {
        JSONArray arr = new JSONArray();
        for (CustomHtmlEntry e : list) {
            try {
                JSONObject o = new JSONObject();
                o.put("id", e.id);
                o.put("name", e.name);
                o.put("size", e.sizeBytes);
                arr.put(o);
            } catch (Throwable ignored) {
            }
        }
        ctx.getSharedPreferences(PREFS_CUSTOM, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_ITEMS, arr.toString())
                .apply();
    }

    private static String resolveDisplayName(Context ctx, Uri uri) {
        try (Cursor c = ctx.getContentResolver().query(uri, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) return c.getString(idx);
            }
        } catch (Throwable ignored) {
        }
        String last = uri.getLastPathSegment();
        return last != null ? last : "custom.html";
    }

    // --- Loopback HTTP Handling ---

    private void acceptLoop() {
        while (running && serverSocket != null && !serverSocket.isClosed()) {
            try {
                Socket client = serverSocket.accept();
                ExecutorService pool = executor;
                if (pool != null && !pool.isShutdown()) {
                    pool.execute(() -> handleClient(client));
                } else {
                    client.close();
                }
            } catch (IOException ignored) {
                if (!running) break;
            }
        }
    }

    private void handleClient(Socket socket) {
        try (Socket s = socket) {
            s.setSoTimeout(5000);
            InputStream in = s.getInputStream();
            byte[] buf = new byte[2048];
            int read = in.read(buf);
            if (read <= 0) return;

            String req = new String(buf, 0, read, StandardCharsets.US_ASCII);
            String[] lines = req.split("\r\n");
            String firstLine = lines.length > 0 ? lines[0] : "";
            String[] parts = firstLine.split(" ");
            String method = parts.length > 0 ? parts[0] : "GET";
            String path = parts.length > 1 ? parts[1] : "/";
            int q = path.indexOf('?');
            if (q >= 0) path = path.substring(0, q);

            OutputStream out = s.getOutputStream();

            // Security Audit: Validate Host & Origin headers to prevent DNS rebinding & external CSRF
            String hostHdr = "";
            String originHdr = "";
            for (int i = 1; i < lines.length; i++) {
                String l = lines[i];
                int col = l.indexOf(':');
                if (col > 0) {
                    String k = l.substring(0, col).trim().toLowerCase(java.util.Locale.ROOT);
                    String v = l.substring(col + 1).trim().toLowerCase(java.util.Locale.ROOT);
                    if ("host".equals(k)) hostHdr = v;
                    else if ("origin".equals(k)) originHdr = v;
                }
            }
            if (!hostHdr.isEmpty() && !hostHdr.startsWith("127.0.0.1") && !hostHdr.startsWith("localhost")) {
                out.write("HTTP/1.1 403 Forbidden\r\nConnection: close\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
                out.flush();
                return;
            }
            if (!originHdr.isEmpty() && !originHdr.startsWith("http://127.0.0.1")
                    && !originHdr.startsWith("http://localhost") && !"null".equals(originHdr)) {
                out.write("HTTP/1.1 403 Forbidden\r\nConnection: close\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
                out.flush();
                return;
            }
            if (path.contains("..")) {
                out.write("HTTP/1.1 400 Bad Request\r\nConnection: close\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
                out.flush();
                return;
            }
            if (!"GET".equals(method) && !"HEAD".equals(method)) {
                out.write("HTTP/1.1 405 Method Not Allowed\r\nConnection: close\r\n\r\n"
                        .getBytes(StandardCharsets.US_ASCII));
                out.flush();
                return;
            }

            byte[] payload = null;
            if ("/home".equals(path) || "/hub".equals(path)) {
                payload = buildStartHubHtml(appContext).getBytes(StandardCharsets.UTF_8);
            } else if ("/".equals(path) || "/index.html".equals(path) || "/launchpad.html".equals(path)) {
                File override = new File(new File(appContext.getFilesDir(), CUSTOM_DIR), PRIMARY_OVERRIDE_FILE);
                if (override.exists() && override.isFile()) {
                    payload = readFile(override);
                } else {
                    payload = defaultHtmlBytes;
                }
            } else if ("/builtin".equals(path)) {
                payload = defaultHtmlBytes;
            } else if ("/reset-primary".equals(path)) {
                clearPrimaryOverride(appContext);
                payload = defaultHtmlBytes;
            } else if (path.startsWith("/custom/")) {
                String id = path.substring("/custom/".length()).replaceAll("[^A-Za-z0-9_-]", "");
                if (!id.isEmpty()) {
                    File f = new File(new File(appContext.getFilesDir(), CUSTOM_DIR), id + ".html");
                    if (f.exists() && f.isFile()) {
                        payload = readFile(f);
                    }
                }
            }

            if (payload != null) {
                String headers = "HTTP/1.1 200 OK\r\n"
                        + "Content-Type: text/html; charset=utf-8\r\n"
                        + "Content-Length: " + payload.length + "\r\n"
                        + "X-Content-Type-Options: nosniff\r\n"
                        + "X-Frame-Options: SAMEORIGIN\r\n"
                        + "Referrer-Policy: no-referrer\r\n"
                        + "Cache-Control: no-store\r\n"
                        + "Connection: close\r\n\r\n";
                out.write(headers.getBytes(StandardCharsets.US_ASCII));
                if ("GET".equals(method)) {
                    out.write(payload);
                }
            } else {
                out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
                        .getBytes(StandardCharsets.US_ASCII));
            }
            out.flush();
        } catch (IOException ignored) {
        }
    }

    private static String buildStartHubHtml(Context ctx) {
        boolean ar = ctx.getSharedPreferences("devhub_prefs", Context.MODE_PRIVATE).getBoolean("lang_ar", true);
        PrimaryFileInfo prim = getPrimaryFileInfo(ctx, ar);
        List<CustomHtmlEntry> customs = listCustomHtml(ctx);
        String dir = ar ? "rtl" : "ltr";

        StringBuilder tabsHtml = new StringBuilder();
        TabSnapshotProvider prov = sTabProvider;
        if (prov != null) {
            List<TabPreview> tabs = prov.getTabsSnapshot();
            if (tabs != null && !tabs.isEmpty()) {
                tabsHtml.append("<div class='sec'>").append(ar ? "التبويبات المفتوحة (" + tabs.size() + ")" : "OPEN TABS (" + tabs.size() + ")").append("</div>")
                        .append("<div class='tabsGrid'>");
                for (TabPreview tp : tabs) {
                    String tTitle = (tp.title != null && !tp.title.trim().isEmpty()) ? tp.title.trim() : (ar ? "تبويب" : "Tab");
                    String tUrl = tp.url != null ? tp.url : "";
                    String host = "";
                    try {
                        String h = Uri.parse(tUrl).getHost();
                        if (h != null) host = h.startsWith("www.") ? h.substring(4) : h;
                    } catch (Throwable ignored) {}
                    if (host.isEmpty()) host = "MSFVENOME";
                    String snip = (tp.snippet != null && !tp.snippet.trim().isEmpty())
                            ? tp.snippet.trim()
                            : (tUrl.isEmpty() ? (ar ? "صفحة البداية" : "Start Hub") : tUrl);
                    tabsHtml.append("<div class='tabCard").append(tp.active ? " act" : "").append("'>")
                            .append("<div class='tabHead'>")
                            .append("<span class='tabHost'>").append(escapeHtml(host)).append("</span>")
                            .append(tp.index > 0
                                    ? "<a class='tabX' href='msf://tab/close?i=" + tp.index + "'>&#10005;</a>"
                                    : "")
                            .append("</div>")
                            .append("<a class='tabBody' href='msf://tab/switch?i=" + tp.index + "'>")
                            .append("<div class='tabTitle'>").append(escapeHtml(tTitle)).append("</div>")
                            .append("<div class='tabPreview'>").append(escapeHtml(snip)).append("</div>")
                            .append("</a></div>");
                }
                tabsHtml.append("</div>");
            }
        }

        StringBuilder recentHtml = new StringBuilder();
        try {
            String histRaw = ctx.getSharedPreferences("devhub_prefs", Context.MODE_PRIVATE).getString("portal_history_json", "[]");
            org.json.JSONArray hArr = new org.json.JSONArray(histRaw);
            if (hArr.length() > 0) {
                recentHtml.append("<div class='sec'>").append(ar ? "زرته مؤخراً (RECENTLY VISITED)" : "RECENTLY VISITED").append("</div><div class='qlinks'>");
                int added = 0;
                for (int i = 0; i < hArr.length() && added < 6; i++) {
                    org.json.JSONObject o = hArr.optJSONObject(i);
                    if (o == null) continue;
                    String u = o.optString("url", "");
                    String t = o.optString("title", u);
                    if (!u.startsWith("http")) continue;
                    if (t.length() > 22) t = t.substring(0, 21) + "…";
                    recentHtml.append("<a class='ql' href='").append(escapeHtml(u)).append("'><span class='qdot' style='background:#0EA5E9;color:#fff'>&#8634;</span><span style='overflow:hidden;text-overflow:ellipsis;white-space:nowrap'>").append(escapeHtml(t)).append("</span></a>");
                    added++;
                }
                recentHtml.append("</div>");
            }
        } catch (Throwable ignored) {}

        StringBuilder bmHtml = new StringBuilder();
        try {
            List<PortalExtrasHelper.BookmarkItem> bms = PortalExtrasHelper.getBookmarks(ctx);
            if (!bms.isEmpty()) {
                bmHtml.append("<div class='sec'>").append(ar ? "الإشارات المرجعية (BOOKMARKS)" : "BOOKMARKS").append("</div><div class='qlinks'>");
                for (int i = 0; i < Math.min(6, bms.size()); i++) {
                    PortalExtrasHelper.BookmarkItem b = bms.get(i);
                    String bt = b.title.length() > 22 ? b.title.substring(0, 21) + "…" : b.title;
                    bmHtml.append("<a class='ql' href='").append(escapeHtml(b.url)).append("'><span class='qdot' style='background:#2DD4BF;color:#0F172A'>&#9733;</span><span style='overflow:hidden;text-overflow:ellipsis;white-space:nowrap'>").append(escapeHtml(bt)).append("</span></a>");
                }
                bmHtml.append("</div>");
            }
        } catch (Throwable ignored) {}

        StringBuilder toolsHtml = new StringBuilder();
        String rocketSvg = "<svg width='20' height='20' viewBox='0 0 24 24' fill='none' stroke='#fff' stroke-width='2'><path d='M4.5 16.5c-1.5 1.26-2 5-2 5s3.74-.5 5-2c.71-.84.7-2.13-.09-2.91a2.18 2.18 0 0 0-2.91-.09z'/><path d='M12 15l-3-3a22 22 0 0 1 2-3.95A12.88 12.88 0 0 1 22 2c0 2.72-.78 7.5-6 11a22.35 22.35 0 0 1-4 2z'/></svg>";
        String docSvg = "<svg width='20' height='20' viewBox='0 0 24 24' fill='none' stroke='#fff' stroke-width='2'><path d='M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z'/><polyline points='14 2 14 8 20 8'/></svg>";
        toolsHtml.append("<a class='tcard primary' href='/'>")
                .append("<div class='tico p'>").append(rocketSvg).append("</div>")
                .append("<div class='tmid'><div class='badge'>PRIMARY</div>")
                .append("<div class='t'>").append(escapeHtml(prim.name)).append("</div>")
                .append("<div class='s'>").append(ar ? "واجهة متقدمة بأدوات وميزات محسّنة" : "Advanced launchpad with enhanced tools and features.").append("</div></div>")
                .append("<div class='arr'>&#8250;</div></a>");

        if (prim.isCustomOverride) {
            toolsHtml.append("<a class='tcard' href='/builtin'>")
                    .append("<div class='tico'>").append(docSvg).append("</div>")
                    .append("<div class='tmid'><div class='badge'>BUILT-IN</div>")
                    .append("<div class='t'>OSINT Launchpad v2 Pro</div>")
                    .append("<div class='s'>").append(ar ? "البوابة المدمجة الكاملة (1,916 أداة OSINT)" : "Built-in v2 Pro launchpad (1,916 OSINT tools).").append("</div></div>")
                    .append("<div class='arr'>&#8250;</div></a>");
            toolsHtml.append("<a class='tcard' href='/reset-primary'>")
                    .append("<div class='tico'>").append(rocketSvg).append("</div>")
                    .append("<div class='tmid'><div class='badge'>RESET</div>")
                    .append("<div class='t'>").append(ar ? "استعادة البوابة المدمجة كرئيسية" : "Restore Built-in Launchpad").append("</div>")
                    .append("<div class='s'>").append(ar ? "إلغاء الملف المخصص القديم وتشغيل v2 Pro" : "Clear custom override & load built-in v2 Pro.").append("</div></div>")
                    .append("<div class='arr'>&#8250;</div></a>");
        }

        for (CustomHtmlEntry e : customs) {
            toolsHtml.append("<a class='tcard' href='/custom/").append(escapeHtml(e.id)).append("'>")
                    .append("<div class='tico'>").append(docSvg).append("</div>")
                    .append("<div class='tmid'><div class='badge'>HTML</div>")
                    .append("<div class='t'>").append(escapeHtml(e.name)).append("</div>")
                    .append("<div class='s'>").append(e.sizeBytes / 1024).append(" KB</div></div>")
                    .append("<div class='arr'>&#8250;</div></a>");
        }

        return "<!DOCTYPE html><html dir='" + dir + "'><head><meta charset='utf-8'>"
                + "<meta name='viewport' content='width=device-width,initial-scale=1,maximum-scale=1'>"
                + "<title>MSFVENOME Start Hub</title>"
                + "<style>"
                + ":root{--bg1:#090B1A;--bg2:#141132;--card:rgba(24,23,54,.84);--card2:rgba(36,34,76,.88);--bd:rgba(124,58,237,.35);--tx:#F8FAFC;--sub:#94A3B8;--bl:#2563EB;--vio:#7C3AED;}"
                + "*{box-sizing:border-box;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif;}"
                + "body{margin:0;min-height:100vh;background:linear-gradient(165deg,var(--bg1),var(--bg2));color:var(--tx);padding:14px 14px 28px;}"
                + ".wrap{max-width:680px;margin:0 auto;}"
                + ".sRow{display:flex;align-items:center;gap:8px;background:rgba(18,17,40,.92);border:1px solid var(--bd);border-radius:999px;padding:6px 6px 6px 14px;margin-bottom:12px;box-shadow:0 4px 20px rgba(0,0,0,.3);}"
                + "input{flex:1;min-width:0;background:transparent;border:none;color:#fff;font-size:14px;outline:none;padding:6px 4px;}"
                + "button.go{background:var(--bl);color:#fff;border:none;border-radius:999px;padding:9px 20px;font-weight:700;font-size:13.5px;cursor:pointer;}"
                + ".engRow{display:flex;justify-content:center;gap:10px;margin-bottom:20px;}"
                + ".engBtn{display:inline-flex;align-items:center;gap:7px;font-size:12.5px;font-weight:600;padding:8px 18px;border-radius:999px;background:var(--card);border:1px solid var(--bd);color:var(--sub);cursor:pointer;}"
                + ".engBtn.active{border-color:#A855F7;color:#fff;background:linear-gradient(135deg,rgba(109,40,217,.65),rgba(59,130,246,.45));}"
                + ".sec{font-size:11px;font-weight:700;color:#CBD5E1;letter-spacing:.9px;margin:16px 4px 10px;text-transform:uppercase;}"
                + ".tlist{display:flex;flex-direction:column;gap:10px;}"
                + ".tcard{display:flex;align-items:center;gap:12px;text-decoration:none;background:var(--card);border:1px solid var(--bd);border-radius:18px;padding:13px 14px;color:var(--tx);}"
                + ".tcard.primary{border-color:rgba(139,92,246,.55);background:linear-gradient(135deg,rgba(36,28,74,.92),rgba(22,21,48,.92));}"
                + ".tico{width:44px;height:44px;border-radius:13px;background:rgba(59,130,246,.22);border:1px solid rgba(96,165,250,.35);display:flex;align-items:center;justify-content:center;flex-shrink:0;}"
                + ".tico.p{background:rgba(139,92,246,.28);border-color:rgba(167,139,250,.45);}"
                + ".tmid{flex:1;min-width:0;}"
                + ".badge{display:inline-block;font-size:9.5px;font-weight:800;padding:2px 8px;border-radius:6px;background:rgba(59,130,246,.25);color:#93C5FD;margin-bottom:4px;letter-spacing:.5px;}"
                + ".tcard.primary .badge{background:rgba(139,92,246,.32);color:#DDD6FE;}"
                + ".t{font-size:14.5px;font-weight:700;margin-bottom:2px;word-break:break-word;}"
                + ".s{font-size:11.5px;color:var(--sub);line-height:1.35;}"
                + ".arr{font-size:20px;color:var(--sub);padding:0 4px;}"
                + ".qlinks{display:grid;grid-template-columns:1fr 1fr;gap:9px;}"
                + ".ql{display:flex;align-items:center;gap:9px;text-decoration:none;background:var(--card);border:1px solid var(--bd);color:var(--tx);padding:10px 13px;border-radius:999px;font-size:12.5px;font-weight:600;}"
                + ".ql.wide{grid-column:1 / -1;}"
                + ".qdot{width:20px;height:20px;border-radius:50%;display:inline-flex;align-items:center;justify-content:center;font-size:11px;font-weight:800;flex-shrink:0;}"
                + ".tabsGrid{display:grid;grid-template-columns:1fr 1fr;gap:10px;margin-bottom:14px;}"
                + ".tabCard{display:flex;flex-direction:column;min-height:132px;background:var(--card);border:1px solid var(--bd);border-radius:18px;padding:11px;overflow:hidden;}"
                + ".tabCard.act{border-color:#A855F7;box-shadow:0 0 12px rgba(168,85,247,.25);}"
                + ".tabHead{display:flex;align-items:center;justify-content:space-between;gap:6px;margin-bottom:6px;padding-bottom:5px;border-bottom:1px solid rgba(148,163,184,.16);}"
                + ".tabHost{font-size:10.5px;font-weight:700;color:#93C5FD;overflow:hidden;text-overflow:ellipsis;white-space:nowrap;}"
                + ".tabX{text-decoration:none;color:#F87171;font-size:12px;font-weight:800;padding:2px 6px;border-radius:6px;background:rgba(239,68,68,.15);}"
                + ".tabBody{text-decoration:none;color:var(--tx);flex:1;display:flex;flex-direction:column;gap:5px;}"
                + ".tabTitle{font-size:13px;font-weight:700;line-height:1.25;display:-webkit-box;-webkit-line-clamp:2;-webkit-box-orient:vertical;overflow:hidden;}"
                + ".tabPreview{font-size:11px;color:var(--sub);line-height:1.35;background:rgba(9,11,26,.45);border-radius:10px;padding:7px;flex:1;overflow:hidden;display:-webkit-box;-webkit-line-clamp:3;-webkit-box-orient:vertical;word-break:break-word;}"
                + ".addModal{display:none;background:var(--card2);border:1px solid #A855F7;border-radius:16px;padding:12px;margin-top:10px;gap:8px;flex-direction:column;}"
                + ".addModal input{background:rgba(9,11,26,.7);border:1px solid var(--bd);border-radius:10px;padding:9px 12px;color:#fff;font-size:13px;}"
                + "</style></head><body><div class='wrap'>"
                + "<form class='sRow' onsubmit='return goNav();'>"
                + "<svg width='16' height='16' viewBox='0 0 24 24' fill='none' stroke='#94A3B8' stroke-width='2'><circle cx='11' cy='11' r='8'/><line x1='21' y1='21' x2='16.65' y2='16.65'/></svg>"
                + "<input id='q' type='text' placeholder='" + (ar ? "ابحث في الويب أو اكتب رابطاً..." : "Search the web or enter URL...") + "' autocomplete='off'>"
                + "<button class='go' type='submit'>" + (ar ? "انتقال" : "Go") + "</button>"
                + "</form><div class='engRow'>"
                + "<span id='eg' class='engBtn active' onclick=\"setEng('google')\"><span class='qdot' style='background:#fff;color:#4285F4'>G</span>Google</span>"
                + "<span id='ed' class='engBtn' onclick=\"setEng('ddg')\"><span class='qdot' style='background:#DE5833;color:#fff'>D</span>DuckDuckGo</span>"
                + "</div>"
                + tabsHtml
                + recentHtml
                + bmHtml
                + "<div class='sec'>" + (ar ? "الأدوات المدمجة والمخصصة" : "BUILT-IN & CUSTOM TOOLS") + "</div>"
                + "<div class='tlist'>" + toolsHtml + "</div>"
                + "<div class='sec' style='display:flex;justify-content:space-between;align-items:center;'>"
                + "<span>" + (ar ? "روابط سريعة وفحص الخصوصية" : "QUICK LINKS & PRIVACY TESTS") + "</span>"
                + "<button type='button' onclick='toggleAddSite()' style='background:rgba(124,58,237,.35);color:#fff;border:1px solid #A855F7;border-radius:999px;padding:4px 12px;font-size:12px;font-weight:700;cursor:pointer;'>+ " + (ar ? "إضافة موقع" : "Add Site") + "</button>"
                + "</div>"
                + "<div id='addBox' class='addModal'>"
                + "<input id='sn' type='text' placeholder='" + (ar ? "اسم الموقع (مثلاً: YouTube)" : "Site Name (e.g. YouTube)") + "'>"
                + "<input id='su' type='text' placeholder='" + (ar ? "الرابط (https://...)" : "URL (https://...)") + "'>"
                + "<button type='button' class='go' onclick='saveCustomSite()' style='padding:9px;'>" + (ar ? "حفظ الموقع" : "Save Site") + "</button>"
                + "</div>"
                + "<div id='qlinks' class='qlinks'>"
                + "<a class='ql' href='https://www.google.com'><span class='qdot' style='background:#fff;color:#4285F4'>G</span>Google</a>"
                + "<a class='ql' href='https://duckduckgo.com'><span class='qdot' style='background:#DE5833;color:#fff'>D</span>DuckDuckGo</a>"
                + "<a class='ql' href='https://github.com'><span class='qdot' style='background:#1F2937;color:#fff'>&#8997;</span>GitHub</a>"
                + "<a class='ql' href='https://coveryourtracks.eff.org/'><span class='qdot' style='background:#4F46E5;color:#fff'>&#128065;</span>Cover Your Tracks</a>"
                + "<a class='ql' href='https://abrahamjuliot.github.io/creepjs/'><span class='qdot' style='background:#7C3AED;color:#fff'>&#9737;</span>CreepJS</a>"
                + "<a class='ql' href='https://browserleaks.com/webrtc'><span class='qdot' style='background:#0284C7;color:#fff'>&#127760;</span>BrowserLeaks</a>"
                + "<a class='ql wide' href='https://mullvad.net/en/check'><span class='qdot' style='background:#D97706;color:#fff'>M</span>Mullvad Check</a>"
                + "</div></div>"
                + "<script>"
                + "var eng=localStorage.getItem('msf_eng')||'google';"
                + "function syncEng(){document.getElementById('eg').className='engBtn'+(eng==='google'?' active':'');document.getElementById('ed').className='engBtn'+(eng==='ddg'?' active':'');}"
                + "function setEng(e){eng=e;localStorage.setItem('msf_eng',e);syncEng();}"
                + "function toggleAddSite(){var b=document.getElementById('addBox');b.style.display=b.style.display==='flex'?'none':'flex';}"
                + "function renderCustomSites(){var list=[];try{list=JSON.parse(localStorage.getItem('msf_home_sites')||'[]')||[];}catch(e){}"
                + "var box=document.getElementById('qlinks');box.querySelectorAll('.customSite').forEach(function(el){el.remove();});"
                + "list.forEach(function(it,idx){var a=document.createElement('a');a.className='ql customSite';a.href=it.url;"
                + "var d=document.createElement('span');d.className='qdot';d.style.background='#7C3AED';d.style.color='#fff';d.textContent=(it.name||'S').charAt(0).toUpperCase();"
                + "var sp=document.createElement('span');sp.style.flex='1';sp.textContent=it.name;"
                + "var del=document.createElement('span');del.textContent='×';del.style.color='#F87171';del.style.padding='0 4px';del.onclick=function(ev){ev.preventDefault();list.splice(idx,1);localStorage.setItem('msf_home_sites',JSON.stringify(list));renderCustomSites();};"
                + "a.appendChild(d);a.appendChild(sp);a.appendChild(del);box.appendChild(a);});}"
                + "function saveCustomSite(){var n=(document.getElementById('sn').value||'').trim(),u=(document.getElementById('su').value||'').trim();"
                + "if(!n||!u)return;if(!/^https?:\\/\\//i.test(u))u='https://'+u;"
                + "var list=[];try{list=JSON.parse(localStorage.getItem('msf_home_sites')||'[]')||[];}catch(e){}"
                + "list.push({name:n,url:u});localStorage.setItem('msf_home_sites',JSON.stringify(list));"
                + "document.getElementById('sn').value='';document.getElementById('su').value='';toggleAddSite();renderCustomSites();}"
                + "function goNav(){var v=(document.getElementById('q').value||'').trim();if(!v)return false;"
                + "if(/^https?:\\/\\//i.test(v)){location.href=v;}"
                + "else if(!/\\s/.test(v)&&v.indexOf('.')>0){location.href='https://'+v;}"
                + "else{location.href=(eng==='ddg'?'https://duckduckgo.com/?q=':'https://www.google.com/search?q=')+encodeURIComponent(v);}"
                + "return false;}"
                + "syncEng();renderCustomSites();</script></body></html>";
    }

    private static String escapeHtml(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }

    private static byte[] readFile(File file) throws IOException {
        try (FileInputStream fis = new FileInputStream(file);
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int n;
            while ((n = fis.read(buffer)) != -1) {
                bos.write(buffer, 0, n);
            }
            return bos.toByteArray();
        }
    }

    private static byte[] readAsset(Context context, String name) throws IOException {
        try (InputStream is = context.getAssets().open(name);
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int n;
            while ((n = is.read(buffer)) != -1) {
                bos.write(buffer, 0, n);
            }
            return bos.toByteArray();
        }
    }
}
