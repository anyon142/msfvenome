package com.agy.devhub;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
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

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Real-Time Security Event Timeline for MSFVENOME v18.0:
 * Tracks actual browser security events (blocked trackers/ads/domains, HTTPS status,
 * DNS/DoH protection, permission requests, cookie wipes, mode/extension changes).
 * Never stores passwords, auth tokens, or private message content.
 */
public final class SecurityTimelineManager {

    private static final String PREFS = "devhub_sec_timeline_v18";
    private static final String KEY_EVENTS = "events_json";
    private static final int MAX_EVENTS = 250;

    public static final class SecEvent {
        public final long tsMs;
        public final String timeStr;
        public final String category; // TRACKER | AD | MALICIOUS | DNS | HTTPS | PERMISSION | COOKIE | SHIELD | EXTENSION
        public final String domain;
        public final String action;
        public final String status;
        public final String details;

        public SecEvent(long tsMs, String timeStr, String category, String domain,
                        String action, String status, String details) {
            this.tsMs = tsMs;
            this.timeStr = timeStr;
            this.category = category;
            this.domain = domain;
            this.action = action;
            this.status = status;
            this.details = details;
        }
    }

    private SecurityTimelineManager() {}

    public static synchronized void logEvent(
            Context ctx, String category, String domain, String action, String status, String details
    ) {
        if (ctx == null) return;
        try {
            long now = System.currentTimeMillis();
            String ts = new SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(new Date(now));
            SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            JSONArray arr = new JSONArray(sp.getString(KEY_EVENTS, "[]"));
            JSONObject obj = new JSONObject()
                    .put("ts", now)
                    .put("t", ts)
                    .put("cat", category != null ? category : "SHIELD")
                    .put("dom", domain != null ? domain : "")
                    .put("act", action != null ? action : "")
                    .put("st", status != null ? status : "PROTECTED")
                    .put("det", details != null ? details : "");
            JSONArray next = new JSONArray().put(obj);
            for (int i = 0; i < arr.length() && next.length() < MAX_EVENTS; i++) {
                next.put(arr.get(i));
            }
            sp.edit().putString(KEY_EVENTS, next.toString()).apply();
        } catch (Throwable ignored) {}
    }

    public static List<SecEvent> loadEvents(Context ctx) {
        List<SecEvent> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_EVENTS, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                out.add(new SecEvent(
                        o.optLong("ts", 0L),
                        o.optString("t", ""),
                        o.optString("cat", "SHIELD"),
                        o.optString("dom", ""),
                        o.optString("act", ""),
                        o.optString("st", ""),
                        o.optString("det", "")
                ));
            }
        } catch (Throwable ignored) {}
        return out;
    }

    public static void clearEvents(Context ctx) {
        if (ctx != null) ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_EVENTS, "[]").apply();
    }

    public static void showDialog(Activity activity, boolean ar) {
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);

        EditText searchIn = new EditText(activity);
        searchIn.setHint(Strings.t(ar, "بحث في الأحداث أو النطاق...", "Search events or domain..."));
        searchIn.setTextColor(UiKit.TEXT_MAIN);
        searchIn.setHintTextColor(UiKit.TEXT_SUB);
        searchIn.setSingleLine(true);
        searchIn.setBackground(UiKit.rippleRound(activity, UiKit.BG_CARD_ALT, UiKit.BORDER, 10));
        searchIn.setPadding(UiKit.dp(activity, 12), UiKit.dp(activity, 9), UiKit.dp(activity, 12), UiKit.dp(activity, 9));
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sLp.bottomMargin = UiKit.dp(activity, 8);
        body.addView(searchIn, sLp);

        final String[] catFilter = {"ALL"};
        final boolean[] weekOnly = {false};

        LinearLayout filterRow = new LinearLayout(activity);
        filterRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams fLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        fLp.bottomMargin = UiKit.dp(activity, 8);
        filterRow.setLayoutParams(fLp);

        String[] cats = {"ALL", "TRACKER", "AD", "DNS", "PERMISSION", "COOKIE"};
        LinearLayout listHost = new LinearLayout(activity);
        listHost.setOrientation(LinearLayout.VERTICAL);

        Runnable[] render = new Runnable[1];
        render[0] = () -> {
            filterRow.removeAllViews();
            for (int i = 0; i < cats.length; i++) {
                final String c = cats[i];
                boolean sel = c.equals(catFilter[0]);
                TextView p = UiKit.makePill(activity, c,
                        sel ? UiKit.ACCENT_PURPLE : UiKit.BG_CARD_ALT,
                        sel ? Color.TRANSPARENT : UiKit.BORDER,
                        sel ? Color.WHITE : UiKit.TEXT_SUB, 9f, 8);
                p.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                if (i < cats.length - 1) lp.setMarginEnd(UiKit.dp(activity, 3));
                p.setOnClickListener(v -> { catFilter[0] = c; render[0].run(); });
                filterRow.addView(p, lp);
            }

            listHost.removeAllViews();
            List<SecEvent> all = loadEvents(activity);
            String q = searchIn.getText().toString().trim().toLowerCase(Locale.ROOT);
            long cutoff = System.currentTimeMillis() - (weekOnly[0] ? 7L : 1L) * 24L * 3600L * 1000L;

            int shown = 0;
            for (SecEvent ev : all) {
                if (ev.tsMs > 0 && ev.tsMs < cutoff) continue;
                if (!"ALL".equals(catFilter[0]) && !ev.category.equalsIgnoreCase(catFilter[0])) continue;
                if (!q.isEmpty()
                        && !ev.domain.toLowerCase(Locale.ROOT).contains(q)
                        && !ev.action.toLowerCase(Locale.ROOT).contains(q)
                        && !ev.details.toLowerCase(Locale.ROOT).contains(q)) continue;

                int col = "MALICIOUS".equals(ev.category) || "COOKIE".equals(ev.category) ? UiKit.ACCENT_DANGER
                        : ("DNS".equals(ev.category) || "HTTPS".equals(ev.category) ? UiKit.ACCENT_GREEN
                        : ("PERMISSION".equals(ev.category) ? UiKit.ACCENT_ORANGE : UiKit.ACCENT_PURPLE));

                LinearLayout card = UiKit.makeCard(activity, 12, 10);
                TextView hdr = new TextView(activity);
                hdr.setText("[" + ev.category + "]  " + (ev.domain.isEmpty() ? "System" : ev.domain) + "  •  " + ev.timeStr);
                hdr.setTextColor(col);
                hdr.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
                hdr.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                card.addView(hdr);

                TextView det = new TextView(activity);
                det.setText(ev.action + "  (" + ev.status + ")" + (ev.details.isEmpty() ? "" : "\n" + ev.details));
                det.setTextColor(UiKit.TEXT_MAIN);
                det.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
                det.setPadding(0, UiKit.dp(activity, 2), 0, 0);
                card.addView(det);
                listHost.addView(card);
                shown++;
                if (shown >= 60) break;
            }

            if (shown == 0) {
                TextView empty = new TextView(activity);
                empty.setText(Strings.t(ar, "لا توجد أحداث أمنية مسجلة في هذه الفترة", "No security events recorded in this range"));
                empty.setTextColor(UiKit.TEXT_SUB);
                empty.setPadding(0, UiKit.dp(activity, 12), 0, UiKit.dp(activity, 12));
                listHost.addView(empty);
            }
        };

        LinearLayout actionRow = new LinearLayout(activity);
        actionRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        aLp.bottomMargin = UiKit.dp(activity, 8);
        actionRow.setLayoutParams(aLp);

        TextView rangeBtn = UiKit.makePill(activity, Strings.t(ar, "المدى: يومي / أسبوعي", "Range: 24h / 7d"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.ACCENT_BLUE, 10f, 8);
        TextView expBtn = UiKit.makePill(activity, Strings.t(ar, "تصدير التقرير", "Export Report"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.ACCENT_GREEN, 10f, 8);
        TextView clrBtn = UiKit.makePill(activity, Strings.t(ar, "مسح السجل", "Clear"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.ACCENT_DANGER, 10f, 8);
        TextView[] ab = {rangeBtn, expBtn, clrBtn};
        for (int i = 0; i < ab.length; i++) {
            ab[i].setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            if (i < ab.length - 1) lp.setMarginEnd(UiKit.dp(activity, 4));
            actionRow.addView(ab[i], lp);
        }

        rangeBtn.setOnClickListener(v -> {
            weekOnly[0] = !weekOnly[0];
            rangeBtn.setText(weekOnly[0] ? Strings.t(ar, "المدى: أسبوعي (7d)", "Range: Weekly (7d)")
                    : Strings.t(ar, "المدى: يومي (24h)", "Range: Daily (24h)"));
            render[0].run();
        });
        expBtn.setOnClickListener(v -> {
            String raw = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_EVENTS, "[]");
            ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("MSF Security Report", raw));
            Toast.makeText(activity, Strings.t(ar, "تم نسخ تقرير الأمان (JSON)", "Security Report JSON copied"), Toast.LENGTH_SHORT).show();
        });
        clrBtn.setOnClickListener(v -> {
            clearEvents(activity);
            render[0].run();
        });

        searchIn.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) { render[0].run(); }
        });

        body.addView(filterRow);
        body.addView(actionRow);
        body.addView(listHost);
        render[0].run();

        UiKit.showStyledModal(activity,
                Strings.t(ar, "الخط الزمني للأحداث الأمنية", "Security Event Timeline"),
                Strings.t(ar, "تتبع فوري للحجب، DNS، الأذونات، والكوكيز", "Real-time tracker, DNS, permission & cookie telemetry"),
                body, Strings.t(ar, "إغلاق", "Close"));
    }
}
