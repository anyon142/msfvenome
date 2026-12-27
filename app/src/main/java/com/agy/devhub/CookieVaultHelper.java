package com.agy.devhub;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;
import org.mozilla.geckoview.GeckoRuntime;
import org.mozilla.geckoview.StorageController;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Encrypted Cookie Locker & Session Teleportation Vault:
 * - Captures live site cookies (including HttpOnly/Secure/SameSite) via msf_shield WebExtension,
 *   saves them encrypted inside MSFVENOME (AES-256-GCM), and immediately wipes the cookies from
 *   the live browser so the website leaves ZERO traces on disk.
 * - Restores any locked session back into the browser on demand and opens the saved URL directly.
 */
public final class CookieVaultHelper {

    private static final String LOCKER_FILE = "cookie_locker_enc.dat";
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());
    private static final Map<String, Consumer<JSONObject>> PENDING_REQUESTS = new ConcurrentHashMap<>();

    public static final class CookieSessionEntry {
        public final String id;
        public final String domain;
        public final String url;
        public final String title;
        public final String savedAt;
        public final JSONArray cookies;

        public CookieSessionEntry(String id, String domain, String url, String title,
                                  String savedAt, JSONArray cookies) {
            this.id = id;
            this.domain = domain;
            this.url = url;
            this.title = title;
            this.savedAt = savedAt;
            this.cookies = cookies != null ? cookies : new JSONArray();
        }
    }

    private CookieVaultHelper() {
    }

    public static void handleExtensionBridgeMessage(Context ctx, JSONObject obj) {
        if (obj == null) return;
        String reqId = obj.optString("requestId", "");
        Consumer<JSONObject> cb = PENDING_REQUESTS.remove(reqId);
        if (cb != null) {
            MAIN_HANDLER.post(() -> cb.accept(obj));
        }
    }

    public static void stashAndWipeSiteCookies(
            Activity activity,
            GeckoRuntime runtime,
            String activeUrl,
            String activeTitle,
            boolean ar,
            Runnable onDone
    ) {
        String host = extractBaseDomain(activeUrl);
        if (host.isEmpty()) {
            Toast.makeText(activity, Strings.t(ar, "افتح موقعاً حقيقياً أولاً لحفظ جلسته", "Open a website first to stash its cookies"), Toast.LENGTH_SHORT).show();
            return;
        }
        if (!PortalPrivacyShield.hasActivePort()) {
            Toast.makeText(activity, Strings.t(ar, "إضافة المتصفح قيد التهيئة — جرب بعد لحظة", "Browser shield initializing — retry in a second"), Toast.LENGTH_SHORT).show();
            return;
        }

        String reqId = "cap_" + System.currentTimeMillis();
        PENDING_REQUESTS.put(reqId, resp -> {
            JSONArray cookies = resp.optJSONArray("cookies");
            if (cookies == null || cookies.length() == 0) {
                Toast.makeText(activity,
                        Strings.t(ar, "لم يتم العثور على كوكيز مسجلة لـ " + host, "No cookies found for " + host),
                        Toast.LENGTH_SHORT).show();
                return;
            }
            saveSessionEntry(activity, host, activeUrl, activeTitle, cookies);
            wipeSiteFromGeckoStorage(runtime, host);
            Toast.makeText(activity,
                    Strings.t(ar,
                            "تم حفظ " + cookies.length() + " كوكيز مشفّرة في خزنة التطبيق ومسحها من الموقع!",
                            "Locked " + cookies.length() + " encrypted cookies in Vault & wiped them from browser!"),
                    Toast.LENGTH_LONG).show();
            if (onDone != null) onDone.run();
        });

        try {
            JSONObject msg = new JSONObject();
            msg.put("type", "capture_cookies");
            msg.put("requestId", reqId);
            msg.put("domain", host);
            msg.put("wipeSiteAfter", true);
            PortalPrivacyShield.sendBridgeMessage(msg);
        } catch (Throwable t) {
            PENDING_REQUESTS.remove(reqId);
            Toast.makeText(activity, "Cookie capture error: " + t.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    public static void restoreAndOpenSession(
            Activity activity,
            CookieSessionEntry entry,
            boolean ar,
            Consumer<String> onOpenUrl
    ) {
        if (entry == null) return;
        if (!PortalPrivacyShield.hasActivePort()) {
            if (onOpenUrl != null) onOpenUrl.accept(entry.url);
            return;
        }
        String reqId = "res_" + System.currentTimeMillis();
        PENDING_REQUESTS.put(reqId, resp -> {
            int ok = resp.optInt("count", 0);
            Toast.makeText(activity,
                    Strings.t(ar,
                            "تم حقن واستعادة " + ok + " كوكيز للجلسة — جاري فتح " + entry.domain,
                            "Restored " + ok + " cookies cleanly — opening " + entry.domain),
                    Toast.LENGTH_SHORT).show();
            if (onOpenUrl != null) onOpenUrl.accept(entry.url);
        });

        try {
            JSONObject msg = new JSONObject();
            msg.put("type", "restore_cookies");
            msg.put("requestId", reqId);
            msg.put("cookies", entry.cookies);
            msg.put("targetUrl", entry.url);
            PortalPrivacyShield.sendBridgeMessage(msg);
        } catch (Throwable t) {
            PENDING_REQUESTS.remove(reqId);
            Toast.makeText(activity, "Restore error: " + t.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    public static void showVaultDialog(
            Activity activity,
            GeckoRuntime runtime,
            String activeUrl,
            String activeTitle,
            boolean ar,
            Consumer<String> onOpenUrl
    ) {
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);
        final AlertDialog[] holder = new AlertDialog[1];

        String host = extractBaseDomain(activeUrl);
        if (!host.isEmpty()) {
            TextView lockBtn = UiKit.makePill(activity,
                    Strings.t(ar, "سحب وتشفير كوكيز (" + host + ") ومسحها من المتصفح",
                            "Stash & Lock (" + host + ") + Wipe Site"),
                    UiKit.ACCENT_GREEN, Color.TRANSPARENT, Color.parseColor("#0B1118"), 12f, 999);
            LinearLayout.LayoutParams lb = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lb.bottomMargin = UiKit.dp(activity, 10);
            lockBtn.setLayoutParams(lb);
            lockBtn.setOnClickListener(v -> stashAndWipeSiteCookies(activity, runtime, activeUrl, activeTitle, ar, () -> {
                if (holder[0] != null) holder[0].dismiss();
                showVaultDialog(activity, runtime, activeUrl, activeTitle, ar, onOpenUrl);
            }));
            body.addView(lockBtn);
        }

        LinearLayout listHost = new LinearLayout(activity);
        listHost.setOrientation(LinearLayout.VERTICAL);
        body.addView(listHost);

        Runnable render = () -> {
            listHost.removeAllViews();
            List<CookieSessionEntry> list = loadAllSessions(activity);
            if (list.isEmpty()) {
                TextView empty = new TextView(activity);
                empty.setText(Strings.t(ar,
                        "الخزنة فارغة.\nافتح أي موقع وسجل دخولك ثم اضغط (سحب وتشفير كوكيز)؛ سيتم حفظ الجلسة هنا وتختفي تماماً من المتصفح حتى تستعيدها أنت.",
                        "Vault empty.\nLog into a site and tap Stash & Lock Cookies: the session moves into AES-256 storage here and is wiped from the browser until you restore it."));
                empty.setTextColor(UiKit.TEXT_SUB);
                empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
                listHost.addView(empty);
                return;
            }
            for (CookieSessionEntry e : list) {
                LinearLayout card = UiKit.makeCard(activity, false);
                TextView t = new TextView(activity);
                t.setText(e.domain + " (" + e.cookies.length() + " cookies)");
                t.setTextColor(UiKit.TEXT_MAIN);
                t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
                t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                card.addView(t);

                TextView sub = new TextView(activity);
                sub.setText((e.title != null && !e.title.isEmpty() ? e.title + " • " : "") + e.savedAt + "\n" + e.url);
                sub.setTextColor(UiKit.TEXT_SUB);
                sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
                sub.setTypeface(Typeface.MONOSPACE);
                card.addView(sub);

                LinearLayout row = new LinearLayout(activity);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                rp.topMargin = UiKit.dp(activity, 8);
                row.setLayoutParams(rp);

                TextView restoreBtn = UiKit.makePill(activity,
                        Strings.t(ar, "استعادة وفتح الجلسة", "Restore & Open"),
                        UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 11.5f, 999);
                LinearLayout.LayoutParams r1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.3f);
                r1.setMarginEnd(UiKit.dp(activity, 6));
                restoreBtn.setOnClickListener(v -> {
                    if (holder[0] != null) holder[0].dismiss();
                    restoreAndOpenSession(activity, e, ar, onOpenUrl);
                });
                row.addView(restoreBtn, r1);

                TextView wipeBtn = UiKit.makePill(activity,
                        Strings.t(ar, "مسح من المتصفح", "Wipe Live"),
                        UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.ACCENT_ORANGE, 11f, 999);
                LinearLayout.LayoutParams r2 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.9f);
                r2.setMarginEnd(UiKit.dp(activity, 6));
                wipeBtn.setOnClickListener(v -> {
                    wipeSiteFromGeckoStorage(runtime, e.domain);
                    Toast.makeText(activity, Strings.t(ar, "تم مسح كوكيز الموقع الحية (المحفوظة بالخزنة بأمان)", "Live site cookies wiped (vault copy safe)"), Toast.LENGTH_SHORT).show();
                });
                row.addView(wipeBtn, r2);

                TextView delBtn = UiKit.makePill(activity, Strings.t(ar, "حذف", "Del"),
                        UiKit.BG_CARD_ALT, UiKit.ACCENT_DANGER, UiKit.ACCENT_DANGER, 11f, 999);
                delBtn.setOnClickListener(v -> {
                    deleteSessionById(activity, e.id);
                    if (holder[0] != null) holder[0].dismiss();
                    showVaultDialog(activity, runtime, activeUrl, activeTitle, ar, onOpenUrl);
                });
                row.addView(delBtn);

                card.addView(row);
                listHost.addView(card);
            }
        };
        render.run();

        holder[0] = UiKit.showStyledModal(
                activity,
                Strings.t(ar, "خزنة الكوكيز المشفرة (Cookie Locker)", "Encrypted Cookie Vault"),
                Strings.t(ar, "تخزين جلسات المواقع مشفّرة داخل التطبيق دون بقائها في الموقع أو المتصفح",
                        "Zero cookies left on site — AES-256 encrypted session teleportation"),
                body,
                Strings.t(ar, "إغلاق", "Close")
        );
    }

    public static void wipeAllLockedSessions(Context ctx) {
        File f = new File(ctx.getFilesDir(), LOCKER_FILE);
        if (f.exists()) f.delete();
    }

    private static void wipeSiteFromGeckoStorage(GeckoRuntime runtime, String host) {
        if (runtime == null || host == null || host.isEmpty()) return;
        try {
            runtime.getStorageController().clearDataFromBaseDomain(
                    host,
                    StorageController.ClearFlags.COOKIES
                            | StorageController.ClearFlags.DOM_STORAGES
                            | StorageController.ClearFlags.AUTH_SESSIONS
            );
        } catch (Throwable ignored) {
        }
    }

    private static String extractBaseDomain(String rawUrl) {
        if (rawUrl == null || !rawUrl.startsWith("http")) return "";
        try {
            String host = Uri.parse(rawUrl).getHost();
            if (host == null) return "";
            host = host.toLowerCase(Locale.ROOT);
            if ("127.0.0.1".equals(host) || "localhost".equals(host)) return "";
            String[] parts = host.split("\\.");
            if (parts.length >= 2) {
                return parts[parts.length - 2] + "." + parts[parts.length - 1];
            }
            return host;
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static synchronized void saveSessionEntry(
            Context ctx, String domain, String url, String title, JSONArray cookies
    ) {
        List<CookieSessionEntry> list = loadAllSessions(ctx);
        list.removeIf(x -> x.domain.equalsIgnoreCase(domain));
        String ts = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date());
        list.add(0, new CookieSessionEntry("ck_" + System.currentTimeMillis(), domain, url, title, ts, cookies));
        persistSessions(ctx, list);
    }

    private static synchronized void deleteSessionById(Context ctx, String id) {
        List<CookieSessionEntry> list = loadAllSessions(ctx);
        list.removeIf(x -> x.id.equals(id));
        persistSessions(ctx, list);
    }

    public static synchronized List<CookieSessionEntry> loadAllSessions(Context ctx) {
        List<CookieSessionEntry> out = new ArrayList<>();
        File f = new File(ctx.getFilesDir(), LOCKER_FILE);
        if (!f.exists()) return out;
        try (FileInputStream fis = new FileInputStream(f);
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = fis.read(buf)) != -1) bos.write(buf, 0, n);
            String plain = EncryptedCryptoBox.decrypt(new String(bos.toByteArray(), StandardCharsets.UTF_8));
            JSONArray arr = new JSONArray(plain);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                out.add(new CookieSessionEntry(
                        o.optString("id"),
                        o.optString("domain"),
                        o.optString("url"),
                        o.optString("title"),
                        o.optString("savedAt"),
                        o.optJSONArray("cookies")
                ));
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    public static synchronized void persistSessions(Context ctx, List<CookieSessionEntry> list) {
        try {
            JSONArray arr = new JSONArray();
            for (CookieSessionEntry e : list) {
                JSONObject o = new JSONObject();
                o.put("id", e.id);
                o.put("domain", e.domain);
                o.put("url", e.url);
                o.put("title", e.title);
                o.put("savedAt", e.savedAt);
                o.put("cookies", e.cookies);
                arr.put(o);
            }
            String cipher = EncryptedCryptoBox.encrypt(arr.toString());
            try (FileOutputStream fos = new FileOutputStream(new File(ctx.getFilesDir(), LOCKER_FILE))) {
                fos.write(cipher.getBytes(StandardCharsets.UTF_8));
            }
        } catch (Throwable ignored) {
        }
    }
}
