package com.agy.devhub;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.KeyEvent;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Global Browser Command Palette (Ctrl+Shift+P or mobile quick button):
 * Fast categorized search across browser commands, tabs, bookmarks, extensions,
 * privacy controls, OSINT tools, workspaces, and AI actions.
 */
public final class CommandPaletteDialog {

    private static final String PREFS = "devhub_cmd_palette";
    private static final String KEY_RECENT = "recent_cmds_json";

    public static final class PaletteItem {
        public final String id;
        public final String category;
        public final String title;
        public final String subtitle;
        public final int iconRes;
        public final int accent;
        public final Runnable action;

        public PaletteItem(String id, String category, String title, String subtitle,
                           int iconRes, int accent, Runnable action) {
            this.id = id;
            this.category = category;
            this.title = title;
            this.subtitle = subtitle;
            this.iconRes = iconRes;
            this.accent = accent;
            this.action = action;
        }
    }

    private CommandPaletteDialog() {}

    public static void show(Activity activity, boolean ar, List<PaletteItem> items) {
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);

        EditText searchIn = new EditText(activity);
        searchIn.setHint(Strings.t(ar, "اكتب أمراً أو اسم تبويب أو أداة... (Ctrl+Shift+P)", "Type a command, tab, bookmark, or tool..."));
        searchIn.setTextColor(UiKit.TEXT_MAIN);
        searchIn.setHintTextColor(UiKit.TEXT_SUB);
        searchIn.setSingleLine(true);
        searchIn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        searchIn.setBackground(UiKit.rippleRound(activity, UiKit.BG_CARD_ALT, UiKit.BORDER_STRONG, 12));
        searchIn.setPadding(UiKit.dp(activity, 12), UiKit.dp(activity, 10), UiKit.dp(activity, 12), UiKit.dp(activity, 10));
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sLp.bottomMargin = UiKit.dp(activity, 8);
        body.addView(searchIn, sLp);

        LinearLayout resultsCol = new LinearLayout(activity);
        resultsCol.setOrientation(LinearLayout.VERTICAL);
        body.addView(resultsCol);

        final AlertDialog[] holder = new AlertDialog[1];
        final List<PaletteItem> currentMatches = new ArrayList<>();

        Runnable renderList = () -> {
            resultsCol.removeAllViews();
            currentMatches.clear();
            String q = searchIn.getText().toString().trim().toLowerCase(Locale.ROOT);
            List<String> recentIds = loadRecentIds(activity);

            if (q.isEmpty() && !recentIds.isEmpty()) {
                addCategoryHeader(activity, resultsCol, Strings.t(ar, "الأوامر الأخيرة", "RECENT"));
                for (String rid : recentIds) {
                    for (PaletteItem it : items) {
                        if (it.id.equals(rid) && currentMatches.size() < 4) {
                            currentMatches.add(it);
                            addItemRow(activity, resultsCol, it, holder);
                            break;
                        }
                    }
                }
            }

            String lastCat = "";
            int shown = 0;
            for (PaletteItem it : items) {
                boolean match = q.isEmpty()
                        || it.title.toLowerCase(Locale.ROOT).contains(q)
                        || (it.subtitle != null && it.subtitle.toLowerCase(Locale.ROOT).contains(q))
                        || it.category.toLowerCase(Locale.ROOT).contains(q);
                if (!match) continue;
                if (!it.category.equals(lastCat)) {
                    lastCat = it.category;
                    addCategoryHeader(activity, resultsCol, lastCat);
                }
                currentMatches.add(it);
                addItemRow(activity, resultsCol, it, holder);
                shown++;
                if (shown >= 35) break;
            }

            if (currentMatches.isEmpty()) {
                TextView empty = new TextView(activity);
                empty.setText(Strings.t(ar, "لا توجد نتائج مطابقة", "No matching commands"));
                empty.setTextColor(UiKit.TEXT_SUB);
                empty.setPadding(0, UiKit.dp(activity, 12), 0, UiKit.dp(activity, 12));
                resultsCol.addView(empty);
            }
        };

        searchIn.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) { renderList.run(); }
        });

        searchIn.setOnKeyListener((v, keyCode, event) -> {
            if (event.getAction() == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_ENTER && !currentMatches.isEmpty()) {
                PaletteItem first = currentMatches.get(0);
                recordRecent(activity, first.id);
                if (holder[0] != null) holder[0].dismiss();
                if (first.action != null) first.action.run();
                return true;
            }
            return false;
        });

        renderList.run();
        holder[0] = UiKit.showStyledModal(activity,
                Strings.t(ar, "لوحة الأوامر السريعة (Command Palette)", "Command Palette"),
                Strings.t(ar, "Ctrl+Shift+P  •  بحث فوري في الأوامر والتبويبات والأدوات", "Ctrl+Shift+P  •  Fast search across commands, tabs & tools"),
                body, Strings.t(ar, "إغلاق", "Close"));
        searchIn.requestFocus();
    }

    private static void addCategoryHeader(Activity a, LinearLayout parent, String label) {
        TextView tv = new TextView(a);
        tv.setText(label);
        tv.setTextColor(UiKit.ACCENT_PURPLE);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setPadding(UiKit.dp(a, 4), UiKit.dp(a, 6), 0, UiKit.dp(a, 4));
        parent.addView(tv);
    }

    private static void addItemRow(Activity a, LinearLayout parent, PaletteItem it, AlertDialog[] holder) {
        parent.addView(UiKit.makeModernMenuRow(a, it.iconRes, it.accent, it.title, it.subtitle, () -> {
            recordRecent(a, it.id);
            if (holder[0] != null) holder[0].dismiss();
            if (it.action != null) it.action.run();
        }));
    }

    private static void recordRecent(Context ctx, String id) {
        try {
            SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            JSONArray arr = new JSONArray(sp.getString(KEY_RECENT, "[]"));
            JSONArray next = new JSONArray().put(id);
            for (int i = 0; i < arr.length() && next.length() < 5; i++) {
                String v = arr.optString(i, "");
                if (!v.isEmpty() && !v.equals(id)) next.put(v);
            }
            sp.edit().putString(KEY_RECENT, next.toString()).apply();
        } catch (Throwable ignored) {}
    }

    private static List<String> loadRecentIds(Context ctx) {
        List<String> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_RECENT, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                String v = arr.optString(i, "");
                if (!v.isEmpty()) out.add(v);
            }
        } catch (Throwable ignored) {}
        return out;
    }
}
