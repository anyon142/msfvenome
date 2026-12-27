package com.agy.devhub;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Workspace Management System for MSFVENOME v18.0:
 * - Custom workspaces (General, Research, OSINT, Development, Privacy Testing, Personal)
 * - Custom name, icon, color, independent non-private tab collections, notes, & protection mode
 * - Restore, Export JSON, Delete
 * - Strict privacy isolation: NEVER persists or exports private tabs
 */
public final class WorkspaceManager {

    private static final String PREFS = "devhub_workspaces_v18";
    private static final String KEY_WORKSPACES = "workspaces_json";
    private static final String KEY_ACTIVE_WS = "active_workspace_id";

    public static final class TabSpec {
        public final String title;
        public final String url;

        public TabSpec(String title, String url) {
            this.title = title;
            this.url = url;
        }
    }

    public static final class Workspace {
        public String id;
        public String name;
        public int colorHex;
        public int iconRes;
        public String notes;
        public String protectionMode; // standard | strict | raw
        public final List<TabSpec> tabs = new ArrayList<>();

        public Workspace(String id, String name, int colorHex, int iconRes, String notes, String protectionMode) {
            this.id = id;
            this.name = name;
            this.colorHex = colorHex;
            this.iconRes = iconRes;
            this.notes = notes;
            this.protectionMode = protectionMode;
        }
    }

    public interface HostBridge {
        List<TabSpec> exportCurrentNormalTabs();
        void restoreWorkspaceTabs(List<TabSpec> tabs, String protectionMode);
    }

    private WorkspaceManager() {}

    public static String getActiveWorkspaceId(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_ACTIVE_WS, "general");
    }

    public static List<Workspace> loadAll(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String raw = sp.getString(KEY_WORKSPACES, "");
        List<Workspace> out = new ArrayList<>();
        if (!raw.isEmpty()) {
            try {
                JSONArray arr = new JSONArray(raw);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    Workspace ws = new Workspace(
                            o.optString("id", "ws_" + i),
                            o.optString("name", "Workspace"),
                            o.optInt("color", UiKit.ACCENT_PURPLE),
                            o.optInt("icon", R.drawable.ic_vec_layers),
                            o.optString("notes", ""),
                            o.optString("mode", "standard")
                    );
                    JSONArray tArr = o.optJSONArray("tabs");
                    if (tArr != null) {
                        for (int j = 0; j < tArr.length(); j++) {
                            JSONObject to = tArr.optJSONObject(j);
                            if (to != null && !to.optString("url", "").isEmpty()) {
                                ws.tabs.add(new TabSpec(to.optString("title", "Tab"), to.optString("url", "")));
                            }
                        }
                    }
                    out.add(ws);
                }
            } catch (Throwable ignored) {}
        }
        if (out.isEmpty()) {
            out.add(new Workspace("general", "General Browsing", Color.parseColor("#9333EA"), R.drawable.ic_vec_globe, "", "standard"));
            out.add(new Workspace("research", "Research", Color.parseColor("#2DD4BF"), R.drawable.ic_vec_reader, "", "standard"));
            out.add(new Workspace("osint", "OSINT", Color.parseColor("#F59E0B"), R.drawable.ic_vec_search, "", "strict"));
            out.add(new Workspace("dev", "Development", Color.parseColor("#3B82F6"), R.drawable.ic_vec_terminal, "", "standard"));
            out.add(new Workspace("privacy", "Privacy Testing", Color.parseColor("#22C55E"), R.drawable.ic_vec_shield, "", "strict"));
            saveAll(ctx, out);
        }
        return out;
    }

    public static void saveAll(Context ctx, List<Workspace> list) {
        JSONArray arr = new JSONArray();
        for (Workspace ws : list) {
            try {
                JSONObject o = new JSONObject()
                        .put("id", ws.id)
                        .put("name", ws.name)
                        .put("color", ws.colorHex)
                        .put("icon", ws.iconRes)
                        .put("notes", ws.notes != null ? ws.notes : "")
                        .put("mode", ws.protectionMode != null ? ws.protectionMode : "standard");
                JSONArray tArr = new JSONArray();
                for (TabSpec t : ws.tabs) {
                    tArr.put(new JSONObject().put("title", t.title).put("url", t.url));
                }
                o.put("tabs", tArr);
                arr.put(o);
            } catch (Throwable ignored) {}
        }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_WORKSPACES, arr.toString()).apply();
    }

    public static void showDialog(Activity activity, boolean ar, HostBridge bridge) {
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);
        final AlertDialog[] holder = new AlertDialog[1];

        Runnable[] render = new Runnable[1];
        render[0] = () -> {
            body.removeAllViews();
            List<Workspace> list = loadAll(activity);
            String activeId = getActiveWorkspaceId(activity);

            // Create new workspace bar
            TextView newBtn = UiKit.makePill(activity,
                    Strings.t(ar, "+ إنشاء مساحة عمل جديدة", "+ Create New Workspace"),
                    UiKit.ACCENT_PURPLE, Color.TRANSPARENT, Color.WHITE, 11.5f, 10);
            newBtn.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams nbLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            nbLp.bottomMargin = UiKit.dp(activity, 8);
            newBtn.setOnClickListener(v -> showCreateWorkspaceDialog(activity, ar, list, render[0]));
            body.addView(newBtn, nbLp);

            for (int i = 0; i < list.size(); i++) {
                Workspace ws = list.get(i);
                boolean isAct = ws.id.equals(activeId);

                LinearLayout card = UiKit.makeCard(activity, 16, 12);
                LinearLayout top = new LinearLayout(activity);
                top.setOrientation(LinearLayout.HORIZONTAL);
                top.setGravity(Gravity.CENTER_VERTICAL);
                top.addView(UiKit.makeIconBadge(activity, ws.iconRes, ws.colorHex, 34, 17));

                LinearLayout col = new LinearLayout(activity);
                col.setOrientation(LinearLayout.VERTICAL);
                col.setPadding(UiKit.dp(activity, 10), 0, 0, 0);
                TextView title = new TextView(activity);
                title.setText(ws.name + (isAct ? "  • ACTIVE" : ""));
                title.setTextColor(UiKit.TEXT_MAIN);
                title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
                title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                col.addView(title);

                TextView sub = new TextView(activity);
                sub.setText(Strings.t(ar,
                        "تبويبات محفوظة: " + ws.tabs.size() + "  |  الحماية: " + ws.protectionMode.toUpperCase(),
                        "Saved tabs: " + ws.tabs.size() + "  |  Shield: " + ws.protectionMode.toUpperCase()));
                sub.setTextColor(UiKit.TEXT_SUB);
                sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
                col.addView(sub);
                top.addView(col, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                card.addView(top);

                if (ws.notes != null && !ws.notes.trim().isEmpty()) {
                    TextView nTv = new TextView(activity);
                    nTv.setText(ws.notes);
                    nTv.setTextColor(UiKit.TEXT_SUB);
                    nTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
                    nTv.setPadding(0, UiKit.dp(activity, 6), 0, 0);
                    card.addView(nTv);
                }

                LinearLayout btns = new LinearLayout(activity);
                btns.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                bLp.topMargin = UiKit.dp(activity, 8);
                btns.setLayoutParams(bLp);

                TextView saveTabs = UiKit.makePill(activity, Strings.t(ar, "حفظ التبويبات", "Save Tabs"),
                        UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.ACCENT_GREEN, 10f, 8);
                TextView restoreBtn = UiKit.makePill(activity, Strings.t(ar, "استعادة", "Restore"),
                        UiKit.ACCENT_PURPLE, Color.TRANSPARENT, Color.WHITE, 10f, 8);
                TextView expBtn = UiKit.makePill(activity, Strings.t(ar, "تصدير", "Export"),
                        UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.ACCENT_BLUE, 10f, 8);
                TextView delBtn = UiKit.makePill(activity, Strings.t(ar, "حذف", "Del"),
                        UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.ACCENT_DANGER, 10f, 8);

                TextView[] rowBtns = {saveTabs, restoreBtn, expBtn, delBtn};
                for (int b = 0; b < rowBtns.length; b++) {
                    rowBtns[b].setGravity(Gravity.CENTER);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                    if (b < rowBtns.length - 1) lp.setMarginEnd(UiKit.dp(activity, 4));
                    btns.addView(rowBtns[b], lp);
                }
                card.addView(btns);

                saveTabs.setOnClickListener(v -> {
                    if (bridge != null) {
                        ws.tabs.clear();
                        ws.tabs.addAll(bridge.exportCurrentNormalTabs());
                        saveAll(activity, list);
                        activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                                .putString(KEY_ACTIVE_WS, ws.id).apply();
                        Toast.makeText(activity, Strings.t(ar,
                                "تم حفظ " + ws.tabs.size() + " تبويب عادي (بدون التبويبات الخاصة)",
                                "Saved " + ws.tabs.size() + " normal tabs (private tabs excluded)"), Toast.LENGTH_SHORT).show();
                        render[0].run();
                    }
                });

                restoreBtn.setOnClickListener(v -> {
                    activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                            .putString(KEY_ACTIVE_WS, ws.id).apply();
                    if (bridge != null) bridge.restoreWorkspaceTabs(ws.tabs, ws.protectionMode);
                    if (holder[0] != null) holder[0].dismiss();
                });

                expBtn.setOnClickListener(v -> {
                    try {
                        JSONObject exp = new JSONObject()
                                .put("name", ws.name)
                                .put("mode", ws.protectionMode)
                                .put("notes", ws.notes);
                        JSONArray ta = new JSONArray();
                        for (TabSpec t : ws.tabs) ta.put(new JSONObject().put("title", t.title).put("url", t.url));
                        exp.put("tabs", ta);
                        ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
                        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("Workspace", exp.toString(2)));
                        Toast.makeText(activity, Strings.t(ar, "تم نسخ JSON مساحة العمل", "Workspace JSON copied"), Toast.LENGTH_SHORT).show();
                    } catch (Throwable ignored) {}
                });

                final int idx = i;
                delBtn.setOnClickListener(v -> {
                    if (list.size() <= 1) return;
                    list.remove(idx);
                    saveAll(activity, list);
                    render[0].run();
                });

                body.addView(card);
            }
        };
        render[0].run();

        holder[0] = UiKit.showStyledModal(activity,
                Strings.t(ar, "مساحات العمل (Workspaces)", "Workspace Manager"),
                Strings.t(ar, "فصل كامل للتبويبات العادية عن الخاصة", "Normal tabs only — Private tabs are never persisted"),
                body, Strings.t(ar, "إغلاق", "Close"));
    }

    private static void showCreateWorkspaceDialog(Activity a, boolean ar, List<Workspace> list, Runnable onDone) {
        LinearLayout form = new LinearLayout(a);
        form.setOrientation(LinearLayout.VERTICAL);

        EditText nameIn = new EditText(a);
        nameIn.setHint(Strings.t(ar, "اسم مساحة العمل", "Workspace Name"));
        nameIn.setTextColor(UiKit.TEXT_MAIN);
        nameIn.setHintTextColor(UiKit.TEXT_SUB);
        form.addView(nameIn);

        EditText notesIn = new EditText(a);
        notesIn.setHint(Strings.t(ar, "ملاحظات (اختياري)", "Notes (optional)"));
        notesIn.setTextColor(UiKit.TEXT_MAIN);
        notesIn.setHintTextColor(UiKit.TEXT_SUB);
        form.addView(notesIn);

        new AlertDialog.Builder(a)
                .setTitle(Strings.t(ar, "مساحة عمل جديدة", "New Workspace"))
                .setView(form)
                .setPositiveButton(Strings.t(ar, "إنشاء", "Create"), (d, w) -> {
                    String n = nameIn.getText().toString().trim();
                    if (n.isEmpty()) return;
                    list.add(new Workspace("ws_" + System.currentTimeMillis(), n,
                            UiKit.ACCENT_PURPLE, R.drawable.ic_vec_layers,
                            notesIn.getText().toString().trim(), "standard"));
                    saveAll(a, list);
                    if (onDone != null) onDone.run();
                })
                .setNegativeButton(Strings.t(ar, "إلغاء", "Cancel"), null)
                .show();
    }
}
