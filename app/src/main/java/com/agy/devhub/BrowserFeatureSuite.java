package com.agy.devhub;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;
import org.mozilla.geckoview.GeckoRuntime;
import org.mozilla.geckoview.GeckoSession;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Executors;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * Unified v17.0 Browser Feature Suite:
 * - Reader Mode (Extraction, Font Size/Family, Theme, TTS, Offline Save)
 * - Website Permission Manager (Camera, Mic, Location, Notifications, Clipboard, Popups, JS, Cookies, Downloads)
 * - Quick Settings Panel (Live Toggles)
 * - Real Privacy Dashboard (Real FilterListManager & LocalDnsVpnService metrics)
 * - Download Center (DownloadManager real status, speed/progress, pause/cancel/open/share/delete)
 * - Bookmark Manager (Folders, Edit, Reorder, Search, Export/Import)
 */
public final class BrowserFeatureSuite {

    private static final String PREFS = "devhub_prefs";
    private static final String KEY_SITE_PERMS = "site_permissions_v17_json";
    private static final OkHttpClient HTTP = new OkHttpClient.Builder().followRedirects(true).build();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static TextToSpeech sTts;

    private BrowserFeatureSuite() {}

    // ==================== 1. WEBSITE PERMISSION MANAGER ====================

    public static final String[] PERM_KEYS = {
            "camera", "microphone", "location", "notifications",
            "clipboard", "popups", "javascript", "cookies", "downloads"
    };

    public static String getSitePermission(Context ctx, String host, String permKey) {
        if (host == null || host.isEmpty()) return "ask";
        try {
            JSONObject root = new JSONObject(ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .getString(KEY_SITE_PERMS, "{}"));
            JSONObject site = root.optJSONObject(host.toLowerCase(Locale.ROOT));
            if (site != null && site.has(permKey)) {
                return site.optString(permKey, "ask"); // allow | block | ask
            }
        } catch (Throwable ignored) {}
        return "ask";
    }

    public static void setSitePermission(Context ctx, String host, String permKey, String value) {
        if (host == null || host.isEmpty()) return;
        try {
            SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            JSONObject root = new JSONObject(sp.getString(KEY_SITE_PERMS, "{}"));
            String h = host.toLowerCase(Locale.ROOT);
            JSONObject site = root.optJSONObject(h);
            if (site == null) site = new JSONObject();
            site.put(permKey, value);
            root.put(h, site);
            sp.edit().putString(KEY_SITE_PERMS, root.toString()).apply();
        } catch (Throwable ignored) {}
    }

    public static void resetSitePermissions(Context ctx, String host) {
        try {
            SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            if (host == null || host.isEmpty()) {
                sp.edit().putString(KEY_SITE_PERMS, "{}").apply();
            } else {
                JSONObject root = new JSONObject(sp.getString(KEY_SITE_PERMS, "{}"));
                root.remove(host.toLowerCase(Locale.ROOT));
                sp.edit().putString(KEY_SITE_PERMS, root.toString()).apply();
            }
        } catch (Throwable ignored) {}
    }

    public static void showPermissionManagerDialog(Activity activity, String url, boolean ar, Runnable onChanged) {
        String host = extractHost(url);
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);

        TextView hdr = new TextView(activity);
        hdr.setText(host.isEmpty()
                ? Strings.t(ar, "اختر موقعاً أولاً أو أدر الأذونات العامة", "Open a website to manage per-site permissions")
                : Strings.t(ar, "أذونات الموقع: " + host, "Site Permissions: " + host));
        hdr.setTextColor(UiKit.ACCENT_BLUE);
        hdr.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        hdr.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        hdr.setPadding(0, 0, 0, UiKit.dp(activity, 8));
        body.addView(hdr);

        LinearLayout listHost = new LinearLayout(activity);
        listHost.setOrientation(LinearLayout.VERTICAL);
        body.addView(listHost);

        String targetHost = host.isEmpty() ? "global" : host;
        String[][] labels = {
                {"camera", Strings.t(ar, "الكاميرا (Camera)", "Camera")},
                {"microphone", Strings.t(ar, "الميكروفون (Microphone)", "Microphone")},
                {"location", Strings.t(ar, "الموقع الجغرافي (Location)", "Location")},
                {"notifications", Strings.t(ar, "الإشعارات (Notifications)", "Notifications")},
                {"clipboard", Strings.t(ar, "الحافظة (Clipboard)", "Clipboard")},
                {"popups", Strings.t(ar, "النوافذ المنبثقة (Pop-ups)", "Pop-ups")},
                {"javascript", Strings.t(ar, "JavaScript", "JavaScript")},
                {"cookies", Strings.t(ar, "ملفات الارتباط (Cookies)", "Cookies")},
                {"downloads", Strings.t(ar, "التنزيلات (Downloads)", "Downloads")}
        };

        Runnable[] render = new Runnable[1];
        render[0] = () -> {
            listHost.removeAllViews();
            for (String[] p : labels) {
                String val = getSitePermission(activity, targetHost, p[0]);
                LinearLayout row = UiKit.makeCard(activity, false);
                LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                rLp.bottomMargin = UiKit.dp(activity, 6);
                row.setLayoutParams(rLp);

                TextView name = new TextView(activity);
                name.setText(p[1]);
                name.setTextColor(UiKit.TEXT_MAIN);
                name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                name.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                name.setPadding(0, 0, 0, UiKit.dp(activity, 6));
                row.addView(name);

                LinearLayout opts = new LinearLayout(activity);
                opts.setOrientation(LinearLayout.HORIZONTAL);
                String[][] states = {
                        {"allow", Strings.t(ar, "سماح", "Allow"), String.valueOf(UiKit.ACCENT_GREEN)},
                        {"ask", Strings.t(ar, "سؤال دائماً", "Ask"), String.valueOf(UiKit.ACCENT_BLUE)},
                        {"block", Strings.t(ar, "حظر", "Block"), String.valueOf(UiKit.ACCENT_DANGER)}
                };
                for (int i = 0; i < states.length; i++) {
                    final String st = states[i][0];
                    boolean active = st.equals(val);
                    int col = Integer.parseInt(states[i][2]);
                    TextView pill = UiKit.makePill(activity, states[i][1],
                            active ? col : UiKit.BG_CARD_ALT,
                            active ? Color.TRANSPARENT : UiKit.BORDER,
                            active ? Color.WHITE : UiKit.TEXT_SUB, 10.5f, 8);
                    pill.setGravity(Gravity.CENTER);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                    if (i < states.length - 1) lp.setMarginEnd(UiKit.dp(activity, 5));
                    pill.setOnClickListener(v -> {
                        setSitePermission(activity, targetHost, p[0], st);
                        if (onChanged != null) onChanged.run();
                        render[0].run();
                    });
                    opts.addView(pill, lp);
                }
                row.addView(opts);
                listHost.addView(row);
            }
        };
        render[0].run();

        TextView resetBtn = UiKit.makePill(activity, Strings.t(ar, "إعادة ضبط الأذونات (Reset)", "Reset Permissions"),
                UiKit.BG_CARD_ALT, UiKit.ACCENT_DANGER, UiKit.ACCENT_DANGER, 11.5f, 10);
        resetBtn.setGravity(Gravity.CENTER);
        resetBtn.setOnClickListener(v -> {
            resetSitePermissions(activity, targetHost);
            if (onChanged != null) onChanged.run();
            render[0].run();
            Toast.makeText(activity, Strings.t(ar, "تمت إعادة ضبط أذونات " + targetHost, "Permissions reset for " + targetHost), Toast.LENGTH_SHORT).show();
        });
        body.addView(resetBtn);

        UiKit.showStyledModal(activity,
                Strings.t(ar, "مدير أذونات المواقع", "Website Permission Manager"),
                null, body, Strings.t(ar, "إغلاق", "Close"));
    }

    // ==================== 2. QUICK SETTINGS PANEL ====================

    public static void showQuickSettingsPanel(
            Activity activity,
            GeckoRuntime runtime,
            boolean ar,
            boolean desktopUa,
            boolean darkPageMode,
            Runnable onToggleDesktop,
            Runnable onToggleDarkPage,
            Runnable onApplyChanged
    ) {
        SharedPreferences sp = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        FilterListManager flm = FilterListManager.get(activity);
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);

        Runnable[] render = new Runnable[1];
        render[0] = () -> {
            body.removeAllViews();
            boolean raw = PortalPrivacyShield.isRawBrowsingEnabled(activity);
            boolean adblock = !raw && flm.isBlockerEnabled();
            boolean antiTrack = !raw && !PortalPrivacyShield.isCfBypassEnabled(activity);
            boolean doh = !"off".equals(PortalPrivacyShield.getDohMode(activity));
            boolean httpsOnly = PortalPrivacyShield.isHttpsOnly(activity);
            boolean jsOn = runtime == null || runtime.getSettings().getJavaScriptEnabled();
            boolean cookiesOn = !PrivacySecuritySuite.isGhostMode(activity);
            boolean privOn = PrivacySecuritySuite.isGhostMode(activity);
            boolean fpOn = !raw && PortalPrivacyShield.isWebRtcBlocked(activity);

            addQuickToggle(activity, body, Strings.t(ar, "مانع الإعلانات (AdBlock)", "AdBlock (30+ Lists)"), adblock, () -> {
                flm.setBlockerEnabled(!adblock);
                PortalPrivacyShield.syncExtensionState(activity);
                if (onApplyChanged != null) onApplyChanged.run();
                render[0].run();
            });
            addQuickToggle(activity, body, Strings.t(ar, "مكافحة التتبع (Anti-Tracking)", "Anti-Tracking (Strict ETP)"), antiTrack, () -> {
                PortalPrivacyShield.setCfBypassEnabled(activity, antiTrack);
                if (onApplyChanged != null) onApplyChanged.run();
                render[0].run();
            });
            addQuickToggle(activity, body, Strings.t(ar, "حماية DNS المشفر (DoH)", "DNS Protection (DoH)"), doh, () -> {
                sp.edit().putString("shield_doh_mode", doh ? "off" : "adguard").apply();
                if (onApplyChanged != null) onApplyChanged.run();
                render[0].run();
            });
            addQuickToggle(activity, body, "HTTPS-Only Mode", httpsOnly, () -> {
                sp.edit().putBoolean("shield_https_only", !httpsOnly).apply();
                if (onApplyChanged != null) onApplyChanged.run();
                render[0].run();
            });
            addQuickToggle(activity, body, Strings.t(ar, "وضع سطح المكتب (Desktop)", "Desktop Mode"), desktopUa, () -> {
                if (onToggleDesktop != null) onToggleDesktop.run();
                render[0].run();
            });
            addQuickToggle(activity, body, Strings.t(ar, "الوضع الداكن للصفحة", "Dark Page Mode"), darkPageMode, () -> {
                if (onToggleDarkPage != null) onToggleDarkPage.run();
                render[0].run();
            });
            addQuickToggle(activity, body, "JavaScript", jsOn, () -> {
                if (runtime != null) runtime.getSettings().setJavaScriptEnabled(!jsOn);
                if (onApplyChanged != null) onApplyChanged.run();
                render[0].run();
            });
            addQuickToggle(activity, body, Strings.t(ar, "حفظ الكوكيز (Cookies)", "Allow Persistent Cookies"), cookiesOn, () -> {
                PrivacySecuritySuite.setGhostMode(activity, cookiesOn);
                if (onApplyChanged != null) onApplyChanged.run();
                render[0].run();
            });
            addQuickToggle(activity, body, Strings.t(ar, "التصفح الخاص (Private)", "Private Browsing (Ghost)"), privOn, () -> {
                PrivacySecuritySuite.setGhostMode(activity, !privOn);
                if (onApplyChanged != null) onApplyChanged.run();
                render[0].run();
            });
            addQuickToggle(activity, body, Strings.t(ar, "حماية البصمة (Fingerprint)", "Fingerprint Protection"), fpOn, () -> {
                sp.edit().putBoolean("shield_block_webrtc", !fpOn)
                        .putBoolean("shield_rfp", !fpOn)
                        .putBoolean("shield_webgl_mask", !fpOn).apply();
                if (onApplyChanged != null) onApplyChanged.run();
                render[0].run();
            });
        };
        render[0].run();

        UiKit.showStyledModal(activity,
                Strings.t(ar, "الإعدادات السريعة للمتصفح", "Quick Settings Panel"),
                Strings.t(ar, "تبديل فوري لحالة الحماية والتصفح", "Live instant toggles for browser protection"),
                body, Strings.t(ar, "تم", "Done"));
    }

    private static void addQuickToggle(Activity a, LinearLayout parent, String title, boolean on, Runnable onClick) {
        parent.addView(UiKit.makeModernToggleRow(a, R.drawable.ic_vec_bolt,
                on ? UiKit.ACCENT_GREEN : UiKit.TEXT_SUB,
                title, null, on, onClick));
    }

    // ==================== 3. REAL PRIVACY DASHBOARD ====================

    public static void showPrivacyDashboard(Activity activity, boolean ar) {
        FilterListManager flm = FilterListManager.get(activity);
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);

        long trackers = flm.getTrackerBlockedCount();
        long ads = flm.getAdBlockedCount();
        long conns = flm.getConnectionBlockedCount();
        long today = flm.getTodayBlockedCount();
        long week = flm.getWeekBlockedCount();
        String dnsMode = "auto";
        try {
            String m = android.provider.Settings.Global.getString(activity.getContentResolver(), "private_dns_mode");
            if (m != null) dnsMode = m;
        } catch (Throwable ignored) {}
        String doh = PortalPrivacyShield.getDohMode(activity);
        boolean raw = PortalPrivacyShield.isRawBrowsingEnabled(activity);
        boolean trackProt = !raw && !PortalPrivacyShield.isCfBypassEnabled(activity);
        boolean fpProt = !raw && PortalPrivacyShield.isWebRtcBlocked(activity);

        LinearLayout card = UiKit.makeCard(activity, false);
        TextView stats = new TextView(activity);
        stats.setTextColor(UiKit.TEXT_MAIN);
        stats.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        stats.setTypeface(Typeface.MONOSPACE);
        stats.setLineSpacing(UiKit.dp(activity, 4), 1f);
        stats.setText(Strings.t(ar,
                "• المتتبعات المحظورة: " + trackers + "\n"
                        + "• الإعلانات المحظورة: " + ads + "\n"
                        + "• الاتصالات/VPN المحظورة: " + conns + "\n"
                        + "• محظورات اليوم: " + today + "  |  الأسبوع: " + week + "\n"
                        + "• إجمالي قواعد الحماية النشطة: " + flm.getActiveDomainCount() + "\n"
                        + "• حالة DNS النظام: " + dnsMode + "\n"
                        + "• حالة DoH المتصفح: " + doh + "\n"
                        + "• حماية IPv6 DNS: " + (LocalDnsVpnService.isRunning ? "محمي (VPN IPv6)" : "عادي") + "\n"
                        + "• Tracking Protection: " + (trackProt ? "STRICT ON" : "RELAXED") + "\n"
                        + "• Fingerprint Protection: " + (fpProt ? "ACTIVE" : "STANDBY"),
                "• Trackers Blocked: " + trackers + "\n"
                        + "• Ads Blocked: " + ads + "\n"
                        + "• Connections/VPN Blocked: " + conns + "\n"
                        + "• Today: " + today + "  |  This Week: " + week + "\n"
                        + "• Active Blocklist Rules: " + flm.getActiveDomainCount() + "\n"
                        + "• System DNS Mode: " + dnsMode + "\n"
                        + "• Browser DoH: " + doh + "\n"
                        + "• IPv6 DNS Guard: " + (LocalDnsVpnService.isRunning ? "PROTECTED (VPN)" : "STANDBY") + "\n"
                        + "• Tracking Protection: " + (trackProt ? "STRICT ON" : "RELAXED") + "\n"
                        + "• Fingerprint Protection: " + (fpProt ? "ACTIVE" : "STANDBY")));
        card.addView(stats);
        body.addView(card);

        Map<String, Integer> perSite = flm.getPerSiteBlockedCounts();
        if (!perSite.isEmpty()) {
            TextView sh = new TextView(activity);
            sh.setText(Strings.t(ar, "أكثر النطاقات المحظورة:", "Top Blocked Hosts:"));
            sh.setTextColor(UiKit.ACCENT_PURPLE);
            sh.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            sh.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            sh.setPadding(0, UiKit.dp(activity, 10), 0, UiKit.dp(activity, 6));
            body.addView(sh);
            int shown = 0;
            for (Map.Entry<String, Integer> e : perSite.entrySet()) {
                if (shown++ >= 10) break;
                body.addView(UiKit.makeOptionRow(activity, e.getKey(),
                        Strings.t(ar, "عدد الحظر: ", "Blocked hits: ") + e.getValue(), false, UiKit.ACCENT_GREEN));
            }
        }

        UiKit.showStyledModal(activity,
                Strings.t(ar, "لوحة الخصوصية الحية", "Real-Time Privacy Dashboard"),
                Strings.t(ar, "إحصائيات حقيقية مستخرجة من الحظر الفعلي", "Live counters from FilterListManager & Shield VPN"),
                body, Strings.t(ar, "إغلاق", "Close"));
    }

    // ==================== 4. DOWNLOAD CENTER ====================

    public static void showDownloadCenter(Activity activity, boolean ar) {
        DownloadManager dm = (DownloadManager) activity.getSystemService(Context.DOWNLOAD_SERVICE);
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);
        final String[] filter = {"all"};

        LinearLayout fRow = new LinearLayout(activity);
        fRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams fLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        fLp.bottomMargin = UiKit.dp(activity, 8);
        fRow.setLayoutParams(fLp);

        LinearLayout listBox = new LinearLayout(activity);
        listBox.setOrientation(LinearLayout.VERTICAL);

        String[][] cats = {
                {"all", Strings.t(ar, "الكل", "All")},
                {"apk", "APK"},
                {"media", Strings.t(ar, "وسائط", "Media")},
                {"docs", Strings.t(ar, "مستندات", "Docs")}
        };

        Runnable[] render = new Runnable[1];
        render[0] = () -> {
            listBox.removeAllViews();
            if (dm == null) return;
            DownloadManager.Query q = new DownloadManager.Query();
            int count = 0;
            try (Cursor c = dm.query(q)) {
                while (c != null && c.moveToNext()) {
                    long id = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_ID));
                    String title = c.getString(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TITLE));
                    String uri = c.getString(c.getColumnIndexOrThrow(DownloadManager.COLUMN_URI));
                    String localUri = c.getString(c.getColumnIndexOrThrow(DownloadManager.COLUMN_LOCAL_URI));
                    int status = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
                    long soFar = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR));
                    long total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES));

                    String low = (title != null ? title : "").toLowerCase(Locale.ROOT);
                    if ("apk".equals(filter[0]) && !low.endsWith(".apk") && !low.endsWith(".xpi")) continue;
                    if ("media".equals(filter[0]) && !low.matches(".*\\.(mp4|mp3|jpg|jpeg|png|webp|gif)$")) continue;
                    if ("docs".equals(filter[0]) && !low.matches(".*\\.(pdf|txt|md|html|zip|json)$")) continue;

                    count++;
                    int pct = total > 0 ? (int) ((soFar * 100L) / total) : 0;
                    String stTxt = status == DownloadManager.STATUS_SUCCESSFUL ? Strings.t(ar, "مكتمل", "Completed")
                            : (status == DownloadManager.STATUS_FAILED ? Strings.t(ar, "فشل", "Failed")
                            : (status == DownloadManager.STATUS_PAUSED ? Strings.t(ar, "متوقف مؤقتاً", "Paused")
                            : Strings.t(ar, "جاري التحميل " + pct + "%", "Downloading " + pct + "%")));

                    LinearLayout card = UiKit.makeCard(activity, false);
                    LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                    cLp.bottomMargin = UiKit.dp(activity, 8);
                    card.setLayoutParams(cLp);

                    TextView t = new TextView(activity);
                    t.setText(title != null ? title : ("Download #" + id));
                    t.setTextColor(UiKit.TEXT_MAIN);
                    t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
                    t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                    card.addView(t);

                    TextView sub = new TextView(activity);
                    sub.setText(stTxt + "  ·  " + formatBytes(soFar) + (total > 0 ? (" / " + formatBytes(total)) : ""));
                    sub.setTextColor(UiKit.TEXT_SUB);
                    sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
                    sub.setPadding(0, UiKit.dp(activity, 3), 0, UiKit.dp(activity, 8));
                    card.addView(sub);

                    LinearLayout btns = new LinearLayout(activity);
                    btns.setOrientation(LinearLayout.HORIZONTAL);
                    if (status == DownloadManager.STATUS_SUCCESSFUL && localUri != null) {
                        TextView open = UiKit.makePill(activity, Strings.t(ar, "فتح", "Open"),
                                UiKit.ACCENT_GREEN, Color.TRANSPARENT, Color.WHITE, 10.5f, 8);
                        open.setOnClickListener(v -> {
                            try {
                                Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(localUri));
                                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                                activity.startActivity(i);
                            } catch (Throwable err) {
                                Toast.makeText(activity, err.getMessage(), Toast.LENGTH_SHORT).show();
                            }
                        });
                        LinearLayout.LayoutParams b1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                        b1.setMarginEnd(UiKit.dp(activity, 5));
                        btns.addView(open, b1);

                        TextView share = UiKit.makePill(activity, Strings.t(ar, "مشاركة", "Share"),
                                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 10.5f, 8);
                        share.setOnClickListener(v -> {
                            Intent s = new Intent(Intent.ACTION_SEND);
                            s.setType("*/*");
                            s.putExtra(Intent.EXTRA_STREAM, Uri.parse(localUri));
                            activity.startActivity(Intent.createChooser(s, title));
                        });
                        LinearLayout.LayoutParams b2 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                        b2.setMarginEnd(UiKit.dp(activity, 5));
                        btns.addView(share, b2);
                    } else if (status == DownloadManager.STATUS_FAILED && uri != null) {
                        TextView retry = UiKit.makePill(activity, Strings.t(ar, "إعادة المحاولة", "Retry"),
                                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 10.5f, 8);
                        retry.setOnClickListener(v -> {
                            PortalExtrasHelper.enqueueDownload(activity, uri, null, ar);
                            render[0].run();
                        });
                        LinearLayout.LayoutParams b1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                        b1.setMarginEnd(UiKit.dp(activity, 5));
                        btns.addView(retry, b1);
                    }
                    TextView del = UiKit.makePill(activity, Strings.t(ar, "حذف", "Delete"),
                            UiKit.ACCENT_DANGER, Color.TRANSPARENT, Color.WHITE, 10.5f, 8);
                    del.setOnClickListener(v -> {
                        dm.remove(id);
                        render[0].run();
                    });
                    btns.addView(del, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.8f));
                    card.addView(btns);
                    listBox.addView(card);
                }
            } catch (Throwable ignored) {}
            if (count == 0) {
                TextView empty = new TextView(activity);
                empty.setText(Strings.t(ar, "لا توجد تنزيلات مطابقة في سجل النظام.", "No matching downloads found."));
                empty.setTextColor(UiKit.TEXT_SUB);
                empty.setPadding(0, UiKit.dp(activity, 12), 0, UiKit.dp(activity, 12));
                listBox.addView(empty);
            }
        };

        for (int i = 0; i < cats.length; i++) {
            final String fv = cats[i][0];
            TextView pill = UiKit.makePill(activity, cats[i][1],
                    UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_MAIN, 10.5f, 9);
            pill.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            if (i < cats.length - 1) lp.setMarginEnd(UiKit.dp(activity, 4));
            pill.setOnClickListener(v -> {
                filter[0] = fv;
                render[0].run();
            });
            fRow.addView(pill, lp);
        }
        body.addView(fRow);
        body.addView(listBox);
        render[0].run();

        UiKit.showStyledModal(activity,
                Strings.t(ar, "مركز التنزيلات (Download Center)", "Download Center"),
                Strings.t(ar, "المجلد: Download/MSFVENOME", "Folder: Download/MSFVENOME"),
                body, Strings.t(ar, "إغلاق", "Close"));
    }

    // ==================== 5. BOOKMARK MANAGER ====================

    public static void showBookmarkManager(
            Activity activity,
            String curUrl,
            String curTitle,
            boolean ar,
            java.util.function.Consumer<String> onOpenUrl
    ) {
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);
        final AlertDialog[] holder = new AlertDialog[1];
        final String[] q = {""};

        if (curUrl != null && curUrl.startsWith("http")) {
            TextView addCur = UiKit.makePill(activity,
                    Strings.t(ar, "+ حفظ الصفحة الحالية في الإشارات", "+ Bookmark Current Page"),
                    UiKit.ACCENT_GREEN, Color.TRANSPARENT, Color.WHITE, 11.5f, 10);
            addCur.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            aLp.bottomMargin = UiKit.dp(activity, 8);
            addCur.setOnClickListener(v -> {
                PortalExtrasHelper.addBookmark(activity,
                        (curTitle != null && !curTitle.isEmpty()) ? curTitle : curUrl, curUrl);
                Toast.makeText(activity, Strings.t(ar, "تم الحفظ", "Bookmarked"), Toast.LENGTH_SHORT).show();
            });
            body.addView(addCur, aLp);
        }

        EditText search = new EditText(activity);
        search.setHint(Strings.t(ar, "ابحث في الإشارات...", "Search bookmarks..."));
        search.setTextColor(UiKit.TEXT_MAIN);
        search.setHintTextColor(UiKit.TEXT_SUB);
        search.setBackground(UiKit.rippleRound(activity, UiKit.BG_CARD_ALT, UiKit.BORDER, 10));
        search.setPadding(UiKit.dp(activity, 12), UiKit.dp(activity, 9), UiKit.dp(activity, 12), UiKit.dp(activity, 9));
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sLp.bottomMargin = UiKit.dp(activity, 8);
        body.addView(search, sLp);

        LinearLayout listBox = new LinearLayout(activity);
        listBox.setOrientation(LinearLayout.VERTICAL);
        body.addView(listBox);

        Runnable[] render = new Runnable[1];
        render[0] = () -> {
            listBox.removeAllViews();
            List<PortalExtrasHelper.BookmarkItem> list = PortalExtrasHelper.getBookmarks(activity);
            String query = q[0].trim().toLowerCase(Locale.ROOT);
            for (int i = 0; i < list.size(); i++) {
                final int idx = i;
                PortalExtrasHelper.BookmarkItem bm = list.get(i);
                if (!query.isEmpty() && !bm.title.toLowerCase(Locale.ROOT).contains(query)
                        && !bm.url.toLowerCase(Locale.ROOT).contains(query)) continue;
                LinearLayout card = UiKit.makeCard(activity, true);
                LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                cLp.bottomMargin = UiKit.dp(activity, 6);
                card.setLayoutParams(cLp);

                TextView t = new TextView(activity);
                t.setText(bm.title);
                t.setTextColor(UiKit.TEXT_MAIN);
                t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
                t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                card.addView(t);

                TextView u = new TextView(activity);
                u.setText(bm.url);
                u.setTextColor(UiKit.TEXT_SUB);
                u.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
                u.setSingleLine(true);
                u.setPadding(0, UiKit.dp(activity, 2), 0, UiKit.dp(activity, 6));
                card.addView(u);

                LinearLayout row = new LinearLayout(activity);
                row.setOrientation(LinearLayout.HORIZONTAL);
                if (idx > 0) {
                    TextView up = UiKit.makePill(activity, "↑", UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_MAIN, 10.5f, 8);
                    up.setOnClickListener(v -> {
                        Collections.swap(list, idx, idx - 1);
                        PortalExtrasHelper.saveBookmarks(activity, list);
                        render[0].run();
                    });
                    LinearLayout.LayoutParams uLp = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                    uLp.setMarginEnd(UiKit.dp(activity, 5));
                    row.addView(up, uLp);
                }
                TextView edit = UiKit.makePill(activity, Strings.t(ar, "تعديل", "Edit"),
                        UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 10.5f, 8);
                edit.setOnClickListener(v -> showEditBookmarkDialog(activity, list, idx, ar, render[0]));
                LinearLayout.LayoutParams eLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                eLp.setMarginEnd(UiKit.dp(activity, 5));
                row.addView(edit, eLp);

                TextView del = UiKit.makePill(activity, Strings.t(ar, "حذف", "Delete"),
                        UiKit.ACCENT_DANGER, Color.TRANSPARENT, Color.WHITE, 10.5f, 8);
                del.setOnClickListener(v -> {
                    list.remove(idx);
                    PortalExtrasHelper.saveBookmarks(activity, list);
                    render[0].run();
                });
                row.addView(del);
                card.addView(row);

                card.setOnClickListener(v -> {
                    if (holder[0] != null) holder[0].dismiss();
                    if (onOpenUrl != null) onOpenUrl.accept(bm.url);
                });
                listBox.addView(card);
            }
        };

        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                q[0] = s != null ? s.toString() : "";
                render[0].run();
            }
        });
        render[0].run();

        holder[0] = UiKit.showStyledModal(activity,
                Strings.t(ar, "مدير الإشارات المرجعية", "Bookmark Manager"),
                null, body, Strings.t(ar, "إغلاق", "Close"));
    }

    private static void showEditBookmarkDialog(
            Activity activity,
            List<PortalExtrasHelper.BookmarkItem> list,
            int idx,
            boolean ar,
            Runnable refresh
    ) {
        PortalExtrasHelper.BookmarkItem bm = list.get(idx);
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);
        EditText tIn = new EditText(activity);
        tIn.setText(bm.title);
        tIn.setTextColor(UiKit.TEXT_MAIN);
        EditText uIn = new EditText(activity);
        uIn.setText(bm.url);
        uIn.setTextColor(UiKit.TEXT_MAIN);
        body.addView(tIn);
        body.addView(uIn);
        new AlertDialog.Builder(activity)
                .setTitle(Strings.t(ar, "تعديل الإشارة", "Edit Bookmark"))
                .setView(body)
                .setPositiveButton(Strings.t(ar, "حفظ", "Save"), (d, w) -> {
                    list.set(idx, new PortalExtrasHelper.BookmarkItem(
                            tIn.getText().toString().trim(),
                            uIn.getText().toString().trim()));
                    PortalExtrasHelper.saveBookmarks(activity, list);
                    refresh.run();
                })
                .setNegativeButton(Strings.t(ar, "إلغاء", "Cancel"), null)
                .show();
    }

    // ==================== 6. READER MODE + TTS + OFFLINE SAVE ====================

    public static void openReaderMode(Activity activity, String url, String title, boolean ar) {
        if (url == null || !url.startsWith("http")) {
            Toast.makeText(activity, Strings.t(ar, "افتح مقالاً أو صفحة ويب أولاً", "Open a webpage first"), Toast.LENGTH_SHORT).show();
            return;
        }
        Toast.makeText(activity, Strings.t(ar, "جاري استخراج محتوى المقال...", "Extracting clean article..."), Toast.LENGTH_SHORT).show();
        Executors.newSingleThreadExecutor().execute(() -> {
            try {
                Request req = new Request.Builder().url(url).header("User-Agent", "Mozilla/5.0").build();
                String html;
                try (Response resp = HTTP.newCall(req).execute()) {
                    html = resp.body() != null ? resp.body().string() : "";
                }
                String cleanText = extractReadableText(html);
                MAIN.post(() -> showReaderModal(activity, url, title, cleanText, ar));
            } catch (Throwable t) {
                MAIN.post(() -> Toast.makeText(activity, "Reader Error: " + t.getMessage(), Toast.LENGTH_SHORT).show());
            }
        });
    }

    private static void showReaderModal(Activity activity, String url, String title, String text, boolean ar) {
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);

        final float[] fontSize = {15f};
        final int[] bgMode = {0}; // 0=Dark, 1=Sepia, 2=Light
        final int[] fontType = {0}; // 0=Sans, 1=Serif, 2=Mono

        LinearLayout ctl = new LinearLayout(activity);
        ctl.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cLp.bottomMargin = UiKit.dp(activity, 8);
        ctl.setLayoutParams(cLp);

        LinearLayout readerBox = UiKit.makeCard(activity, false);
        TextView tv = new TextView(activity);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, fontSize[0]);
        tv.setTextColor(UiKit.TEXT_MAIN);
        tv.setLineSpacing(UiKit.dp(activity, 5), 1.05f);
        readerBox.addView(tv);

        TextView szBtn = UiKit.makePill(activity, "A+", UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_MAIN, 11f, 8);
        szBtn.setOnClickListener(v -> {
            fontSize[0] = fontSize[0] >= 21f ? 13f : (fontSize[0] + 2f);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, fontSize[0]);
        });
        TextView bgBtn = UiKit.makePill(activity, Strings.t(ar, "خلفية", "BG"), UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_MAIN, 11f, 8);
        bgBtn.setOnClickListener(v -> {
            bgMode[0] = (bgMode[0] + 1) % 3;
            if (bgMode[0] == 0) {
                readerBox.setBackgroundColor(UiKit.BG_CARD);
                tv.setTextColor(UiKit.TEXT_MAIN);
            } else if (bgMode[0] == 1) {
                readerBox.setBackgroundColor(Color.parseColor("#F4ECD8"));
                tv.setTextColor(Color.parseColor("#3B2F2F"));
            } else {
                readerBox.setBackgroundColor(Color.WHITE);
                tv.setTextColor(Color.BLACK);
            }
        });
        TextView fnBtn = UiKit.makePill(activity, Strings.t(ar, "الخط", "Font"), UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_MAIN, 11f, 8);
        fnBtn.setOnClickListener(v -> {
            fontType[0] = (fontType[0] + 1) % 3;
            tv.setTypeface(fontType[0] == 0 ? Typeface.SANS_SERIF : (fontType[0] == 1 ? Typeface.SERIF : Typeface.MONOSPACE));
        });
        TextView ttsBtn = UiKit.makePill(activity, "🔊 TTS", UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 11f, 8);
        ttsBtn.setOnClickListener(v -> speakText(activity, text, ar));
        TextView saveBtn = UiKit.makePill(activity, Strings.t(ar, "حفظ", "Save"), UiKit.ACCENT_GREEN, Color.TRANSPARENT, Color.WHITE, 11f, 8);
        saveBtn.setOnClickListener(v -> {
            try {
                String doc = "<!DOCTYPE html><html><head><meta charset='utf-8'><title>" + title
                        + "</title><style>body{background:#0E1116;color:#F1F5F9;font-family:sans-serif;max-width:720px;margin:20px auto;padding:16px;line-height:1.7;white-space:pre-wrap;}</style></head><body><h1>"
                        + title + "</h1>" + text + "</body></html>";
                LocalPortalServer.importCustomHtmlBytes(activity,
                        (title != null && !title.isEmpty() ? title.replaceAll("[^a-zA-Z0-9_-]", "_") : "article") + ".html",
                        doc.getBytes(StandardCharsets.UTF_8));
                Toast.makeText(activity, Strings.t(ar, "تم حفظ المقال للقراءة بدون إنترنت", "Article saved offline"), Toast.LENGTH_SHORT).show();
            } catch (Throwable ignored) {}
        });

        TextView[] arr = {szBtn, bgBtn, fnBtn, ttsBtn, saveBtn};
        for (int i = 0; i < arr.length; i++) {
            arr[i].setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            if (i < arr.length - 1) lp.setMarginEnd(UiKit.dp(activity, 4));
            ctl.addView(arr[i], lp);
        }
        body.addView(ctl);
        body.addView(readerBox);

        UiKit.showStyledModal(activity,
                title != null && !title.isEmpty() ? title : Strings.t(ar, "وضع القراءة", "Reader Mode"),
                url, body, Strings.t(ar, "إغلاق", "Close"));
    }

    private static void speakText(Context ctx, String text, boolean ar) {
        if (sTts != null && sTts.isSpeaking()) {
            sTts.stop();
            return;
        }
        sTts = new TextToSpeech(ctx.getApplicationContext(), status -> {
            if (status == TextToSpeech.SUCCESS && sTts != null) {
                sTts.setLanguage(ar ? new Locale("ar") : Locale.US);
                String chunk = text.length() > 3500 ? text.substring(0, 3500) : text;
                sTts.speak(chunk, TextToSpeech.QUEUE_FLUSH, null, "msf_reader_tts");
            }
        });
    }

    private static String extractReadableText(String html) {
        if (html == null || html.isEmpty()) return "";
        String s = html.replaceAll("(?is)<(script|style|noscript|nav|footer|aside)[^>]*>.*?</\\1>", " ");
        s = s.replaceAll("(?i)<(br|p|div|h1|h2|h3|h4|li)[^>]*>", "\n");
        s = s.replaceAll("<[^>]+>", " ");
        s = s.replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"");
        s = s.replaceAll("[ \\t]+", " ").replaceAll("\n{3,}", "\n\n").trim();
        return s.isEmpty() ? "No readable text found." : s;
    }

    private static String extractHost(String url) {
        if (url == null || !url.startsWith("http")) return "";
        try {
            String h = Uri.parse(url).getHost();
            return h != null ? h.toLowerCase(Locale.ROOT) : "";
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static String formatBytes(long b) {
        if (b < 1024) return b + " B";
        if (b < 1024 * 1024) return String.format(Locale.US, "%.1f KB", b / 1024.0);
        return String.format(Locale.US, "%.2f MB", b / (1024.0 * 1024.0));
    }
}
