package com.agy.devhub;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.WindowManager;
import android.webkit.URLUtil;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;
import org.mozilla.geckoview.GeckoSession;
import org.mozilla.geckoview.GeckoSessionSettings;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;

/**
 * Portal browser power features:
 * - Persistent Bookmarks manager
 * - Offline HTML snapshot saver (downloads page into LocalPortalServer)
 * - In-page Find via GeckoView SessionFinder
 */
public final class PortalExtrasHelper {

    public static final String PREFS = "devhub_prefs";
    public static final String KEY_BOOKMARKS = "portal_bookmarks_json";
    public static final String KEY_AUTOSCRIPTS = "portal_autoscripts_json";
    public static final String KEY_DOWNLOADS_LOG = "portal_downloads_json";
    public static final String KEY_UA_PROFILE = "portal_ua_profile"; // mobile, win, linux, iphone
    public static final String KEY_ACTIVE_CONTAINER = "portal_active_container";
    public static final String KEY_CUSTOM_CONTAINERS = "portal_custom_containers_json";

    public static String getActiveContainerId(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_ACTIVE_CONTAINER, "default");
    }

    public static List<String[]> getAllContainerProfiles(Context ctx, boolean ar) {
        List<String[]> list = new ArrayList<>();
        list.add(new String[]{"default", Strings.t(ar, "الافتراضي (Default)", "Default Space"), Strings.t(ar, "تصفح عام ومتوافق", "Standard persistent workspace")});
        list.add(new String[]{"osint", Strings.t(ar, "مساحة البحث والاستخبارات (OSINT Lab)", "OSINT Research Lab"), Strings.t(ar, "حاوية كوكيز وبيانات معزولة للأدوات والروابط", "Isolated cookies & storage for OSINT")});
        list.add(new String[]{"work", Strings.t(ar, "مساحة الحسابات والعمل (Work)", "Work / Accounts"), Strings.t(ar, "حفظ تسجيلات الدخول بعيداً عن التبويبات الأخرى", "Separate logins isolated from personal web")});
        list.add(new String[]{"banking", Strings.t(ar, "مساحة مالية مشددة (Banking)", "Strict Banking"), Strings.t(ar, "حاوية معزولة للخدمات المالية والحساسة", "Isolated container for sensitive accounts")});
        list.add(new String[]{"sandbox", Strings.t(ar, "صندوق الرمل التجريبي (Sandbox)", "Disposable Sandbox"), Strings.t(ar, "عزل تام للمواقع المجهولة والاختبارات", "Isolated container for untrusted sites")});
        try {
            JSONArray arr = new JSONArray(ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_CUSTOM_CONTAINERS, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                String id = arr.optString(i, "").trim().toLowerCase(java.util.Locale.ROOT);
                if (!id.isEmpty()) {
                    list.add(new String[]{id, Strings.t(ar, "حاوية مخصصة: ", "Custom Container: ") + id.toUpperCase(java.util.Locale.ROOT),
                            Strings.t(ar, "مساحة معزولة مخصصة (contextId: msf_profile_" + id + ")", "Isolated profile (msf_profile_" + id + ")")});
                }
            }
        } catch (Throwable ignored) {
        }
        return list;
    }

    public static void showContainersDialog(
            Activity activity,
            boolean ar,
            java.util.function.Consumer<String> onSelected
    ) {
        showContainersDialog(activity, null, ar, onSelected);
    }

    public static void showContainersDialog(
            Activity activity,
            org.mozilla.geckoview.GeckoRuntime runtime,
            boolean ar,
            java.util.function.Consumer<String> onSelected
    ) {
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);
        final AlertDialog[] holder = new AlertDialog[1];
        String cur = getActiveContainerId(activity);

        for (String[] p : getAllContainerProfiles(activity, ar)) {
            boolean sel = p[0].equals(cur);
            LinearLayout row = UiKit.makeOptionRow(activity, p[1], p[2], sel, UiKit.ACCENT_PURPLE);
            row.setOnClickListener(v -> {
                activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                        .edit().putString(KEY_ACTIVE_CONTAINER, p[0]).apply();
                if (holder[0] != null) holder[0].dismiss();
                if (onSelected != null) onSelected.accept(p[0]);
            });
            if (runtime != null && !"default".equals(p[0])) {
                row.setOnLongClickListener(v -> {
                    runtime.getStorageController().clearDataForSessionContext("msf_profile_" + p[0]);
                    Toast.makeText(activity, Strings.t(ar,
                            "تم مسح بيانات الحاوية بالكامل: " + p[0],
                            "Container data destroyed: " + p[0]), Toast.LENGTH_SHORT).show();
                    return true;
                });
            }
            body.addView(row);
        }

        if (runtime != null) {
            LinearLayout toolsRow = new LinearLayout(activity);
            toolsRow.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            tLp.topMargin = UiKit.dp(activity, 8);

            TextView addBtn = UiKit.makePill(activity, Strings.t(ar, "+ حاوية جديدة", "+ New Container"),
                    UiKit.ACCENT_PURPLE, Color.TRANSPARENT, Color.WHITE, 11.5f, 10);
            addBtn.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            aLp.setMarginEnd(UiKit.dp(activity, 6));
            toolsRow.addView(addBtn, aLp);

            TextView nukeBtn = UiKit.makePill(activity, Strings.t(ar, "تدمير بيانات الحالية", "Nuke Current"),
                    UiKit.BG_CARD_ALT, UiKit.ACCENT_DANGER, UiKit.ACCENT_DANGER, 11.5f, 10);
            nukeBtn.setGravity(Gravity.CENTER);
            toolsRow.addView(nukeBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            body.addView(toolsRow, tLp);

            addBtn.setOnClickListener(v -> {
                EditText nameEt = new EditText(activity);
                nameEt.setHint("e.g. crypto / news");
                nameEt.setSingleLine(true);
                new AlertDialog.Builder(activity)
                        .setTitle(Strings.t(ar, "اسم الحاوية المعزولة", "New Container Name"))
                        .setView(nameEt)
                        .setPositiveButton(Strings.t(ar, "إنشاء", "Create"), (d, w) -> {
                            String id = nameEt.getText().toString().trim().toLowerCase(java.util.Locale.ROOT)
                                    .replaceAll("[^a-z0-9_]", "");
                            if (id.isEmpty()) return;
                            SharedPreferences sp = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
                            try {
                                JSONArray arr = new JSONArray(sp.getString(KEY_CUSTOM_CONTAINERS, "[]"));
                                arr.put(id);
                                sp.edit().putString(KEY_CUSTOM_CONTAINERS, arr.toString())
                                        .putString(KEY_ACTIVE_CONTAINER, id).apply();
                            } catch (Throwable ignored) {
                            }
                            if (holder[0] != null) holder[0].dismiss();
                            if (onSelected != null) onSelected.accept(id);
                        })
                        .setNegativeButton(Strings.t(ar, "إلغاء", "Cancel"), null)
                        .show();
            });

            nukeBtn.setOnClickListener(v -> {
                if ("default".equals(cur)) {
                    runtime.getStorageController().clearData(
                            org.mozilla.geckoview.StorageController.ClearFlags.ALL);
                } else {
                    runtime.getStorageController().clearDataForSessionContext("msf_profile_" + cur);
                }
                Toast.makeText(activity, Strings.t(ar,
                        "تم مسح كوكيز وبيانات الحاوية: " + cur,
                        "Wiped container cookies & storage: " + cur), Toast.LENGTH_SHORT).show();
            });
        }

        holder[0] = UiKit.showStyledModal(activity,
                Strings.t(ar, "مساحات التصفح المعزولة (Containers)", "Multi-Container Profiles"),
                Strings.t(ar, "فصل كامل للكوكيز والبيانات لكل حاوية (ضغط مطوّل على أي حاوية لمسح بياناتها)",
                        "Full cookie/storage isolation via GeckoView contextId (long-press any profile to nuke its data)"),
                body, Strings.t(ar, "إغلاق", "Close"));
    }

    public static final class BookmarkItem {
        public final String title;
        public final String url;

        public BookmarkItem(String title, String url) {
            this.title = title;
            this.url = url;
        }
    }

    private PortalExtrasHelper() {
    }

    public static List<BookmarkItem> getBookmarks(Context ctx) {
        List<BookmarkItem> list = new ArrayList<>();
        String raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_BOOKMARKS, "[]");
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String url = o.optString("url", "");
                String title = o.optString("title", url);
                if (!url.isEmpty()) {
                    list.add(new BookmarkItem(title, url));
                }
            }
        } catch (Throwable ignored) {
        }
        return list;
    }

    public static void saveBookmarks(Context ctx, List<BookmarkItem> items) {
        JSONArray arr = new JSONArray();
        for (BookmarkItem item : items) {
            try {
                JSONObject o = new JSONObject();
                o.put("title", item.title);
                o.put("url", item.url);
                arr.put(o);
            } catch (Throwable ignored) {
            }
        }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_BOOKMARKS, arr.toString())
                .apply();
    }

    public static void addBookmark(Context ctx, String title, String url) {
        if (url == null || url.trim().isEmpty()) return;
        String cleanUrl = url.trim();
        String cleanTitle = (title != null && !title.trim().isEmpty()) ? title.trim() : cleanUrl;
        List<BookmarkItem> list = getBookmarks(ctx);
        for (int i = 0; i < list.size(); i++) {
            if (cleanUrl.equals(list.get(i).url)) {
                list.remove(i);
                break;
            }
        }
        list.add(0, new BookmarkItem(cleanTitle, cleanUrl));
        saveBookmarks(ctx, list);
    }

    public static void showPageToolsAndBookmarks(
            Activity activity,
            String currentUrl,
            String currentTitle,
            GeckoSession activeSession,
            boolean ar,
            java.util.function.Consumer<String> onOpenUrl
    ) {
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);
        final AlertDialog[] holder = new AlertDialog[1];

        // 1. Find in Page card
        LinearLayout findCard = UiKit.makeCard(activity, false);
        TextView findHdr = makeTitle(activity, Strings.t(ar, "البحث داخل الصفحة", "Find in Page"), UiKit.ACCENT_BLUE);
        findCard.addView(findHdr);

        LinearLayout findRow = new LinearLayout(activity);
        findRow.setOrientation(LinearLayout.HORIZONTAL);
        findRow.setGravity(Gravity.CENTER_VERTICAL);

        EditText findInput = new EditText(activity);
        findInput.setHint(Strings.t(ar, "كلمة البحث...", "Search text..."));
        findInput.setSingleLine(true);
        findInput.setInputType(InputType.TYPE_CLASS_TEXT);
        findInput.setTextColor(UiKit.TEXT_MAIN);
        findInput.setHintTextColor(UiKit.TEXT_SUB);
        findInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        GradientDrawable fb = new GradientDrawable();
        fb.setColor(UiKit.BG_CARD_ALT);
        fb.setCornerRadius(UiKit.dp(activity, 12));
        fb.setStroke(UiKit.dp(activity, 1), UiKit.BORDER);
        findInput.setBackground(fb);
        int p = UiKit.dp(activity, 10);
        findInput.setPadding(p, p, p, p);
        LinearLayout.LayoutParams fiLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        fiLp.setMarginEnd(UiKit.dp(activity, 6));
        findInput.setLayoutParams(fiLp);
        findRow.addView(findInput);

        TextView findBtn = UiKit.makePill(activity, Strings.t(ar, "بحث", "Find"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 12f, 11);
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        bLp.setMarginEnd(UiKit.dp(activity, 6));
        findBtn.setLayoutParams(bLp);
        findBtn.setOnClickListener(v -> {
            String q = findInput.getText() != null ? findInput.getText().toString().trim() : "";
            if (!q.isEmpty() && activeSession != null) {
                activeSession.getFinder().find(q, 0).then(result -> {
                    int total = result != null ? result.total : 0;
                    Toast.makeText(activity,
                            Strings.t(ar, "النتائج: " + total, "Matches: " + total),
                            Toast.LENGTH_SHORT).show();
                    return null;
                });
            }
        });
        findRow.addView(findBtn);

        TextView clearFind = UiKit.makePill(activity, "Clear",
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_SUB, 12f, 11);
        clearFind.setOnClickListener(v -> {
            if (activeSession != null) activeSession.getFinder().clear();
            findInput.setText("");
        });
        findRow.addView(clearFind);
        findCard.addView(findRow);
        body.addView(findCard);

        // 2. Quick Page Actions (Bookmark + Save Offline)
        if (currentUrl != null && !currentUrl.isEmpty()) {
            LinearLayout actRow = new LinearLayout(activity);
            actRow.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams arLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            arLp.bottomMargin = UiKit.dp(activity, 12);
            actRow.setLayoutParams(arLp);

            TextView addBmBtn = UiKit.makePill(activity,
                    Strings.t(ar, "حفظ في المفضلة", "Bookmark Page"),
                    UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 12f, 10);
            LinearLayout.LayoutParams bmLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            bmLp.setMarginEnd(UiKit.dp(activity, 6));
            addBmBtn.setLayoutParams(bmLp);
            actRow.addView(addBmBtn);

            TextView saveOffBtn = UiKit.makePill(activity,
                    Strings.t(ar, "حفظ بدون نت", "Save Offline"),
                    UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_MAIN, 12f, 10);
            saveOffBtn.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            saveOffBtn.setOnClickListener(v -> saveCurrentPageOffline(activity, currentUrl, currentTitle, ar));
            actRow.addView(saveOffBtn);

            body.addView(actRow);

            // 2b. Portal DevTools: Endpoint / Link Extractor + JS Injector
            LinearLayout devCard = UiKit.makeCard(activity, false);
            devCard.addView(makeTitle(activity, Strings.t(ar, "أدوات المطورين وفحص الصفحة", "Page Inspector & Script Runner"), UiKit.TEXT_MAIN));

            LinearLayout devBtns = new LinearLayout(activity);
            devBtns.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams dbLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            dbLp.bottomMargin = UiKit.dp(activity, 8);
            devBtns.setLayoutParams(dbLp);

            TextView extractBtn = UiKit.makePill(activity,
                    Strings.t(ar, "استخراج الروابط والـ Scripts", "Extract Links / Endpoints"),
                    UiKit.BG_CARD_ALT, UiKit.ACCENT_BLUE, UiKit.TEXT_MAIN, 11.5f, 9);
            LinearLayout.LayoutParams exLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            exLp.setMarginEnd(UiKit.dp(activity, 6));
            extractBtn.setLayoutParams(exLp);
            extractBtn.setOnClickListener(v -> showEndpointExtractorModal(activity, currentUrl, ar));
            devBtns.addView(extractBtn);

            TextView unlockCopyBtn = UiKit.makePill(activity,
                    Strings.t(ar, "فك قفل النسخ والـ Select", "Unlock Copy / Select"),
                    UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_MAIN, 11.5f, 9);
            unlockCopyBtn.setOnClickListener(v -> {
                if (activeSession != null) {
                    activeSession.loadUri("javascript:(function(){document.querySelectorAll('*').forEach(function(e){e.style.userSelect='text';e.oncopy=null;e.oncontextmenu=null;});})()");
                    Toast.makeText(activity, Strings.t(ar, "تم تفعيل النسخ والتحديد", "Copy & selection unlocked"), Toast.LENGTH_SHORT).show();
                }
            });
            devBtns.addView(unlockCopyBtn);
            devCard.addView(devBtns);

            EditText jsInput = new EditText(activity);
            jsInput.setHint(Strings.t(ar, "تنفيذ كود JavaScript في التبويب الحالي...", "Run JavaScript snippet in active tab..."));
            jsInput.setSingleLine(true);
            jsInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
            jsInput.setTextColor(UiKit.TEXT_MAIN);
            jsInput.setHintTextColor(UiKit.TEXT_SUB);
            jsInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            GradientDrawable jb = new GradientDrawable();
            jb.setColor(UiKit.BG_CARD_ALT);
            jb.setCornerRadius(UiKit.dp(activity, 10));
            jb.setStroke(UiKit.dp(activity, 1), UiKit.BORDER);
            jsInput.setBackground(jb);
            int jp = UiKit.dp(activity, 9);
            jsInput.setPadding(jp, jp, jp, jp);
            devCard.addView(jsInput);

            TextView runJsBtn = UiKit.makePill(activity,
                    Strings.t(ar, "تنفيذ JavaScript", "Execute JS"),
                    UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 12f, 9);
            LinearLayout.LayoutParams rjLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rjLp.topMargin = UiKit.dp(activity, 7);
            runJsBtn.setLayoutParams(rjLp);
            runJsBtn.setOnClickListener(v -> {
                String code = jsInput.getText() != null ? jsInput.getText().toString().trim() : "";
                if (!code.isEmpty() && activeSession != null) {
                    activeSession.loadUri("javascript:(function(){" + code + "})()");
                    Toast.makeText(activity, "JS Executed", Toast.LENGTH_SHORT).show();
                    if (holder[0] != null) holder[0].dismiss();
                }
            });
            devCard.addView(runJsBtn);
            body.addView(devCard);

            final Runnable[] rebuildBookmarksHolder = new Runnable[1];
            addBmBtn.setOnClickListener(v -> {
                addBookmark(activity, currentTitle, currentUrl);
                Toast.makeText(activity, Strings.t(ar, "تم الحفظ في المفضلة", "Bookmarked"), Toast.LENGTH_SHORT).show();
                if (rebuildBookmarksHolder[0] != null) rebuildBookmarksHolder[0].run();
            });

            // 3. Bookmarks List
            body.addView(makeTitle(activity, Strings.t(ar, "المواقع المفضلة", "Saved Bookmarks"), UiKit.ACCENT_FIREFOX));
            LinearLayout bmHost = new LinearLayout(activity);
            bmHost.setOrientation(LinearLayout.VERTICAL);
            body.addView(bmHost);

            rebuildBookmarksHolder[0] = new Runnable() {
                @Override
                public void run() {
                    bmHost.removeAllViews();
                    List<BookmarkItem> bms = getBookmarks(activity);
                    if (bms.isEmpty()) {
                        TextView empty = new TextView(activity);
                        empty.setText(Strings.t(ar, "لا توجد مواقع مفضلة بعد", "No bookmarks yet"));
                        empty.setTextColor(UiKit.TEXT_SUB);
                        bmHost.addView(empty);
                        return;
                    }
                    for (int i = 0; i < bms.size(); i++) {
                        BookmarkItem item = bms.get(i);
                        LinearLayout row = UiKit.makeCard(activity, true);
                        LinearLayout inner = new LinearLayout(activity);
                        inner.setOrientation(LinearLayout.HORIZONTAL);
                        inner.setGravity(Gravity.CENTER_VERTICAL);

                        LinearLayout txtCol = new LinearLayout(activity);
                        txtCol.setOrientation(LinearLayout.VERTICAL);
                        txtCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                        TextView t = new TextView(activity);
                        t.setText("" + item.title);
                        t.setTextColor(UiKit.TEXT_MAIN);
                        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
                        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                        txtCol.addView(t);
                        TextView u = new TextView(activity);
                        u.setText(item.url);
                        u.setTextColor(UiKit.TEXT_SUB);
                        u.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
                        txtCol.addView(u);
                        inner.addView(txtCol);

                        TextView del = UiKit.makePill(activity, "Del", UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.ACCENT_DANGER, 12f, 10);
                        int idx = i;
                        del.setOnClickListener(dv -> {
                            List<BookmarkItem> updated = getBookmarks(activity);
                            if (idx < updated.size()) updated.remove(idx);
                            saveBookmarks(activity, updated);
                            this.run();
                        });
                        inner.addView(del);
                        row.addView(inner);
                        row.setOnClickListener(rv -> {
                            if (holder[0] != null) holder[0].dismiss();
                            if (onOpenUrl != null) onOpenUrl.accept(item.url);
                        });
                        bmHost.addView(row);
                    }
                }
            };
            rebuildBookmarksHolder[0].run();
        }

        holder[0] = UiKit.showStyledModal(
                activity,
                Strings.t(ar, "أدوات الصفحة والمفضلة", "Page Tools & Bookmarks"),
                currentUrl,
                body,
                Strings.t(ar, "إغلاق", "Close")
        );
        if (holder[0].getWindow() != null) {
            holder[0].getWindow().clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
        }
    }

    private static void saveCurrentPageOffline(Activity activity, String url, String title, boolean ar) {
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            Toast.makeText(activity, Strings.t(ar, "هذه الصفحة محلية بالفعل", "Already a local page"), Toast.LENGTH_SHORT).show();
            return;
        }
        Toast.makeText(activity, Strings.t(ar, "جاري حفظ الصفحة بدون نت...", "Saving offline copy..."), Toast.LENGTH_SHORT).show();
        Handler h = new Handler(Looper.getMainLooper());
        Executors.newSingleThreadExecutor().execute(() -> {
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) new URL(url).openConnection();
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(12000);
                conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Android) MSFVENOME");
                try (InputStream is = conn.getInputStream();
                     ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
                    byte[] buf = new byte[8192];
                    int r;
                    while ((r = is.read(buf)) != -1) {
                        bos.write(buf, 0, r);
                        if (bos.size() > 8 * 1024 * 1024) break;
                    }
                    String host = Uri.parse(url).getHost();
                    String name = (title != null && !title.trim().isEmpty())
                            ? title.trim().replaceAll("[^a-zA-Z0-9._\\-\\u0600-\\u06FF ]", "") + ".html"
                            : ((host != null ? host : "offline") + ".html");
                    LocalPortalServer.CustomHtmlEntry entry =
                            LocalPortalServer.importCustomHtmlBytes(activity, "Offline: " + name, bos.toByteArray());
                    h.post(() -> Toast.makeText(activity,
                            Strings.t(ar, "حُفظت في قائمة ملفات البوابة: " + entry.name, "Saved offline in Portal Files: " + entry.name),
                            Toast.LENGTH_LONG).show());
                }
            } catch (Throwable t) {
                h.post(() -> Toast.makeText(activity,
                        Strings.t(ar, "تعذر الحفظ: ", "Save failed: ") + t.getMessage(),
                        Toast.LENGTH_LONG).show());
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
    }

    private static void showEndpointExtractorModal(Activity activity, String url, boolean ar) {
        TextView tv = new TextView(activity);
        tv.setTextColor(UiKit.TEXT_MAIN);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setLineSpacing(UiKit.dp(activity, 3), 1f);
        tv.setText("Extracting URLs & Scripts from " + url + " ...");

        Handler h = new Handler(Looper.getMainLooper());
        Executors.newSingleThreadExecutor().execute(() -> {
            StringBuilder out = new StringBuilder();
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) new URL(url).openConnection();
                conn.setConnectTimeout(7000);
                conn.setReadTimeout(10000);
                conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Android) MSFVENOME");
                try (InputStream is = conn.getInputStream();
                     ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
                    byte[] buf = new byte[8192];
                    int r;
                    while ((r = is.read(buf)) != -1) {
                        bos.write(buf, 0, r);
                        if (bos.size() > 2 * 1024 * 1024) break;
                    }
                    String html = bos.toString("UTF-8");
                    java.util.regex.Matcher m = java.util.regex.Pattern
                            .compile("https?://[^\\s\"'<>()]+")
                            .matcher(html);
                    java.util.LinkedHashSet<String> urls = new java.util.LinkedHashSet<>();
                    while (m.find() && urls.size() < 120) {
                        urls.add(m.group());
                    }
                    out.append("Found ").append(urls.size()).append(" URLs / Endpoints:\n\n");
                    for (String u : urls) {
                        out.append("• ").append(u).append("\n");
                    }
                }
            } catch (Throwable t) {
                out.append("Error: ").append(t.getMessage());
            } finally {
                if (conn != null) conn.disconnect();
            }
            String txt = out.toString();
            h.post(() -> tv.setText(txt));
        });

        UiKit.showStyledModal(activity, Strings.t(ar, "الروابط والـ Endpoints المستخرجة", "Extracted URLs & Endpoints"),
                url, tv, Strings.t(ar, "إغلاق", "Close"));
    }

    public static void showUaProfilesDialog(
            Activity activity,
            boolean ar,
            java.util.function.Consumer<String> onSelected
    ) {
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);
        final AlertDialog[] holder = new AlertDialog[1];

        String cur = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_UA_PROFILE, "rfp_android");
        String[][] presets = {
                {"rfp_android", Strings.t(ar, "Firefox Android (تطابق بصمة موحّد - موصى به)", "Firefox Android (Uniform Crowd - Recommended)"), "Gecko Mobile ESR 128"},
                {"rfp_win", Strings.t(ar, "Firefox Windows ESR (بصمة ديسكتوب موحّدة)", "Firefox Windows ESR (Uniform Desktop)"), "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:128.0)"},
                {"mobile", Strings.t(ar, "هاتف أندرويد الافتراضي", "Android Mobile (Native)"), "Firefox / Mobile GeckoView"},
                {"linux", Strings.t(ar, "كمبيوتر Linux Firefox", "Desktop Linux Firefox"), "Mozilla/5.0 (X11; Linux x86_64; rv:133.0) Firefox/133.0"},
                {"win", Strings.t(ar, "كمبيوتر Windows Chrome", "Desktop Windows Chrome"), "Chrome/131 UA"},
                {"iphone", Strings.t(ar, "آيفون Safari iOS", "iPhone Safari iOS"), "Safari/604.1 UA"}
        };
        for (String[] p : presets) {
            boolean sel = p[0].equals(cur);
            LinearLayout row = UiKit.makeOptionRow(activity, p[1], p[2], sel, UiKit.ACCENT_BLUE);
            row.setOnClickListener(v -> {
                activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_UA_PROFILE, p[0]).apply();
                if (holder[0] != null) holder[0].dismiss();
                if (onSelected != null) onSelected.accept(p[0]);
            });
            body.addView(row);
        }

        holder[0] = UiKit.showStyledModal(activity,
                Strings.t(ar, "هوية المتصفح (User-Agent)", "Browser User-Agent Profile"),
                Strings.t(ar, "تغيير فوري لشكل وهوية الصفحات", "Instant UA spoof for active & future tabs"),
                body, Strings.t(ar, "إغلاق", "Close"));
    }

    public static void applyUaProfileToSettings(Context ctx, GeckoSessionSettings settings) {
        if (PortalPrivacyShield.isRawBrowsingEnabled(ctx) || PortalPrivacyShield.isCfBypassEnabled(ctx)) {
            settings.setUserAgentOverride(null);
            return;
        }
        String customUa = FingerprintSpoofStudio.getEffectiveUserAgent(ctx);
        if (customUa != null && !customUa.isEmpty()) {
            settings.setUserAgentMode(FingerprintSpoofStudio.isDesktopMode(ctx)
                    ? GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
                    : GeckoSessionSettings.USER_AGENT_MODE_MOBILE);
            settings.setUserAgentOverride(customUa);
            return;
        }
        String prof = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_UA_PROFILE, "mobile");
        if ("rfp_win".equals(prof)) {
            settings.setUserAgentMode(GeckoSessionSettings.USER_AGENT_MODE_DESKTOP);
            settings.setUserAgentOverride("Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:128.0) Gecko/20100101 Firefox/128.0");
        } else if ("rfp_android".equals(prof)) {
            settings.setUserAgentMode(GeckoSessionSettings.USER_AGENT_MODE_MOBILE);
            settings.setUserAgentOverride("Mozilla/5.0 (Android 14; Mobile; rv:128.0) Gecko/128.0 Firefox/128.0");
        } else if ("win".equals(prof)) {
            settings.setUserAgentMode(GeckoSessionSettings.USER_AGENT_MODE_DESKTOP);
            settings.setUserAgentOverride("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36");
        } else if ("linux".equals(prof)) {
            settings.setUserAgentMode(GeckoSessionSettings.USER_AGENT_MODE_DESKTOP);
            settings.setUserAgentOverride("Mozilla/5.0 (X11; Linux x86_64; rv:133.0) Gecko/20100101 Firefox/133.0");
        } else if ("iphone".equals(prof)) {
            settings.setUserAgentMode(GeckoSessionSettings.USER_AGENT_MODE_MOBILE);
            settings.setUserAgentOverride("Mozilla/5.0 (iPhone; CPU iPhone OS 18_1 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.1 Mobile/15E148 Safari/604.1");
        } else {
            settings.setUserAgentMode(GeckoSessionSettings.USER_AGENT_MODE_MOBILE);
            settings.setUserAgentOverride(null);
        }
    }

    public static void injectDarkReaderCss(GeckoSession session) {
        if (session == null) return;
        session.loadUri("javascript:(function(){var id='msf-dark-css';var el=document.getElementById(id);"
                + "if(el){el.remove();return;}"
                + "var s=document.createElement('style');s.id=id;"
                + "s.textContent='html{filter:invert(0.92) hue-rotate(180deg)!important;background:#0d0f14!important;}"
                + "img,video,picture,canvas,svg{filter:invert(1) hue-rotate(180deg)!important;}';"
                + "document.documentElement.appendChild(s);})();");
    }

    public static void enqueueDownload(Activity activity, String url, String mimeType, boolean ar) {
        try {
            DownloadManager dm = (DownloadManager) activity.getSystemService(Context.DOWNLOAD_SERVICE);
            if (dm == null) throw new Exception("DownloadManager unavailable");
            String fileName = URLUtil.guessFileName(url, null, mimeType);
            DownloadManager.Request req = new DownloadManager.Request(Uri.parse(url));
            req.setTitle(fileName);
            req.setDescription("MSFVENOME Web Portal");
            req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            req.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "MSFVENOME/" + fileName);
            dm.enqueue(req);
            recordDownload(activity, fileName, url);
            Toast.makeText(activity,
                    Strings.t(ar, "بدأ التحميل في Download/MSFVENOME/" + fileName, "Downloading to Download/MSFVENOME/" + fileName),
                    Toast.LENGTH_LONG).show();
        } catch (Throwable t) {
            Toast.makeText(activity,
                    Strings.t(ar, "تعذر التحميل، سيتم الفتح خارجياً: ", "Download fallback: ") + t.getMessage(),
                    Toast.LENGTH_SHORT).show();
            try {
                Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                activity.startActivity(i);
            } catch (Throwable ignored) {
            }
        }
    }

    private static void recordDownload(Context ctx, String name, String url) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        try {
            JSONArray arr = new JSONArray(sp.getString(KEY_DOWNLOADS_LOG, "[]"));
            JSONObject o = new JSONObject();
            o.put("name", name);
            o.put("url", url);
            o.put("ts", System.currentTimeMillis());
            JSONArray next = new JSONArray();
            next.put(o);
            for (int i = 0; i < Math.min(arr.length(), 29); i++) next.put(arr.opt(i));
            sp.edit().putString(KEY_DOWNLOADS_LOG, next.toString()).apply();
        } catch (Throwable ignored) {
        }
    }

    public static void applyMatchingScripts(Context ctx, GeckoSession session, String url) {
        if (session == null || url == null || url.isEmpty()) return;
        String raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_AUTOSCRIPTS, "[]");
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String match = o.optString("match", "*").trim();
                String code = o.optString("code", "").trim();
                if (code.isEmpty()) continue;
                if ("*".equals(match) || url.toLowerCase().contains(match.toLowerCase())) {
                    session.loadUri("javascript:(function(){" + code + "})();");
                }
            }
        } catch (Throwable ignored) {
        }
    }

    public static void showDownloadsAndScriptsModal(Activity activity, boolean ar) {
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);

        final int[] tab = {0}; // 0=Downloads, 1=Auto UserScripts
        LinearLayout tabRow = new LinearLayout(activity);
        tabRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tLp.bottomMargin = UiKit.dp(activity, 10);
        tabRow.setLayoutParams(tLp);
        body.addView(tabRow);

        LinearLayout host = new LinearLayout(activity);
        host.setOrientation(LinearLayout.VERTICAL);
        body.addView(host);

        Runnable[] renderTabs = new Runnable[1];
        Runnable[] renderHost = new Runnable[1];

        renderTabs[0] = () -> {
            tabRow.removeAllViews();
            String[] lbls = {
                    Strings.t(ar, "التنزيلات (Download/MSFVENOME)", "Downloads"),
                    Strings.t(ar, "سكربتات تلقائية (Auto-JS)", "Auto UserScripts")
            };
            for (int i = 0; i < 2; i++) {
                int idx = i;
                boolean sel = tab[0] == idx;
                TextView p = UiKit.makePill(activity, lbls[i],
                        sel ? UiKit.ACCENT_BLUE : UiKit.BG_CARD_ALT,
                        sel ? Color.TRANSPARENT : UiKit.BORDER,
                        sel ? Color.WHITE : UiKit.TEXT_SUB,
                        11.5f, 9);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                if (i == 0) lp.setMarginEnd(UiKit.dp(activity, 6));
                p.setLayoutParams(lp);
                p.setOnClickListener(v -> {
                    tab[0] = idx;
                    renderTabs[0].run();
                    renderHost[0].run();
                });
                tabRow.addView(p);
            }
        };

        renderHost[0] = () -> {
            host.removeAllViews();
            SharedPreferences sp = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            if (tab[0] == 0) {
                TextView openSysDl = UiKit.makePill(activity,
                        Strings.t(ar, "فتح مجلد التنزيلات في النظام", "Open System Downloads App"),
                        UiKit.BG_CARD_ALT, UiKit.ACCENT_BLUE, UiKit.TEXT_MAIN, 12f, 9);
                LinearLayout.LayoutParams oLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                oLp.bottomMargin = UiKit.dp(activity, 8);
                openSysDl.setLayoutParams(oLp);
                openSysDl.setOnClickListener(v -> {
                    try {
                        activity.startActivity(new Intent(DownloadManager.ACTION_VIEW_DOWNLOADS));
                    } catch (Throwable ignored) {
                    }
                });
                host.addView(openSysDl);

                try {
                    JSONArray arr = new JSONArray(sp.getString(KEY_DOWNLOADS_LOG, "[]"));
                    if (arr.length() == 0) {
                        TextView empty = new TextView(activity);
                        empty.setText(Strings.t(ar, "لا توجد تنزيلات مسجلة من البوابة بعد", "No portal downloads yet"));
                        empty.setTextColor(UiKit.TEXT_SUB);
                        host.addView(empty);
                    }
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject o = arr.optJSONObject(i);
                        if (o == null) continue;
                        host.addView(UiKit.makeOptionRow(activity, o.optString("name"), o.optString("url"), false, UiKit.ACCENT_BLUE));
                    }
                } catch (Throwable ignored) {
                }
            } else {
                LinearLayout addCard = UiKit.makeCard(activity, false);
                EditText matchIn = makeBox(activity, Strings.t(ar, "الدومين المطابق أو * للكل", "Host match (or * for all)"), true);
                matchIn.setText("*");
                addCard.addView(matchIn);

                EditText jsIn = makeBox(activity, Strings.t(ar, "كود JavaScript التلقائي...", "JavaScript snippet..."), false);
                LinearLayout.LayoutParams jLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                jLp.topMargin = UiKit.dp(activity, 6);
                jsIn.setLayoutParams(jLp);
                addCard.addView(jsIn);

                TextView addBtn = UiKit.makePill(activity, Strings.t(ar, "حفظ وتفعيل", "Save Auto-Script"),
                        UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 12f, 9);
                LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                aLp.topMargin = UiKit.dp(activity, 8);
                addBtn.setLayoutParams(aLp);
                addBtn.setOnClickListener(v -> {
                    String m = matchIn.getText() != null ? matchIn.getText().toString().trim() : "*";
                    String c = jsIn.getText() != null ? jsIn.getText().toString().trim() : "";
                    if (c.isEmpty()) return;
                    try {
                        JSONArray arr = new JSONArray(sp.getString(KEY_AUTOSCRIPTS, "[]"));
                        JSONObject o = new JSONObject();
                        o.put("match", m.isEmpty() ? "*" : m);
                        o.put("code", c);
                        arr.put(o);
                        sp.edit().putString(KEY_AUTOSCRIPTS, arr.toString()).apply();
                        jsIn.setText("");
                        renderHost[0].run();
                    } catch (Throwable ignored) {
                    }
                });
                addCard.addView(addBtn);
                host.addView(addCard);

                try {
                    JSONArray arr = new JSONArray(sp.getString(KEY_AUTOSCRIPTS, "[]"));
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject o = arr.optJSONObject(i);
                        if (o == null) continue;
                        int idx = i;
                        LinearLayout row = UiKit.makeOptionRow(activity, "Match: " + o.optString("match"),
                                o.optString("code") + "\n" + Strings.t(ar, "(اضغط للحذف)", "(Tap to delete)"), false, UiKit.ACCENT_BLUE);
                        row.setOnClickListener(rv -> {
                            JSONArray next = new JSONArray();
                            for (int j = 0; j < arr.length(); j++) {
                                if (j != idx) next.put(arr.opt(j));
                            }
                            sp.edit().putString(KEY_AUTOSCRIPTS, next.toString()).apply();
                            renderHost[0].run();
                        });
                        host.addView(row);
                    }
                } catch (Throwable ignored) {
                }
            }
        };

        renderTabs[0].run();
        renderHost[0].run();

        AlertDialog d = UiKit.showStyledModal(activity,
                Strings.t(ar, "التنزيلات والسكربتات التلقائية", "Downloads & Auto-UserScripts"),
                "Download/MSFVENOME & Auto-Inject JS", body, Strings.t(ar, "إغلاق", "Close"));
        if (d.getWindow() != null) {
            d.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
        }
    }

    private static EditText makeBox(Context ctx, String hint, boolean singleLine) {
        EditText et = new EditText(ctx);
        et.setHint(hint);
        et.setSingleLine(singleLine);
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                | (singleLine ? 0 : InputType.TYPE_TEXT_FLAG_MULTI_LINE));
        et.setTextColor(UiKit.TEXT_MAIN);
        et.setHintTextColor(UiKit.TEXT_SUB);
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(UiKit.BG_CARD_ALT);
        bg.setCornerRadius(UiKit.dp(ctx, 10));
        bg.setStroke(UiKit.dp(ctx, 1), UiKit.BORDER);
        et.setBackground(bg);
        int p = UiKit.dp(ctx, 9);
        et.setPadding(p, p, p, p);
        return et;
    }

    private static TextView makeTitle(Context ctx, String txt, int color) {
        TextView tv = new TextView(ctx);
        tv.setText(txt);
        tv.setTextColor(color);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setPadding(0, 0, 0, UiKit.dp(ctx, 8));
        return tv;
    }
}
