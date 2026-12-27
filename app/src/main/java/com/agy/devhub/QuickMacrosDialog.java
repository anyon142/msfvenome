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
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Multi-step Shizuku Quick Macros: prebuilt non-root automation sequences + user custom macros.
 */
public final class QuickMacrosDialog {

    private static final String PREF = "devhub_macros";
    private static final String KEY_CUSTOM_MACROS = "custom_macros_json";

    private QuickMacrosDialog() {
    }

    public static void show(Activity activity, ShizukuHelper shizuku, boolean ar, Runnable onRefresh) {
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);

        TextView outConsole = new TextView(activity);
        outConsole.setTextColor(UiKit.TEXT_MAIN);
        outConsole.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        outConsole.setTypeface(Typeface.MONOSPACE);
        GradientDrawable cb = new GradientDrawable();
        cb.setColor(Color.parseColor("#07090D"));
        cb.setCornerRadius(UiKit.dp(activity, 10));
        cb.setStroke(UiKit.dp(activity, 1), UiKit.BORDER);
        outConsole.setBackground(cb);
        int p = UiKit.dp(activity, 10);
        outConsole.setPadding(p, p, p, p);
        outConsole.setText(Strings.t(ar, "> جاهز لتشغيل الماكرو بضغطة واحدة...", "> Ready to run chained non-root macros..."));
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cLp.bottomMargin = UiKit.dp(activity, 10);
        outConsole.setLayoutParams(cLp);
        body.addView(outConsole);

        java.util.function.BiConsumer<String, String> runMacro = (name, script) -> {
            outConsole.setTextColor(UiKit.TEXT_SUB);
            outConsole.setText("> Running: " + name + " ...");
            shizuku.runCommandAsync(script, res -> {
                if (res.ok) {
                    outConsole.setTextColor(UiKit.ACCENT_GREEN);
                    outConsole.setText("" + name + "\n" + res.output);
                    Toast.makeText(activity, "" + name, Toast.LENGTH_SHORT).show();
                    if (onRefresh != null) onRefresh.run();
                } else {
                    outConsole.setTextColor(UiKit.ACCENT_DANGER);
                    outConsole.setText("" + res.output);
                    if (res.needsSetup && shizuku.isBinderReady() && !shizuku.hasShizukuPermission()) {
                        shizuku.requestPermission();
                    }
                }
            });
        };

        // Prebuilt System Macros
        String[][] builtIn = {
                {
                        Strings.t(ar, "تنظيف عميق وتسريع الرام والكاش", "Deep RAM & Cache Boost"),
                        Strings.t(ar, "قتل الخلفيات + مسح الكاش + تقليل الرسوميات 0.5x", "am kill-all + trim-caches 100G + 0.5x anims"),
                        "am kill-all; pm trim-caches 100G >/dev/null 2>&1; "
                                + "settings put global window_animation_scale 0.5; "
                                + "settings put global transition_animation_scale 0.5; "
                                + "settings put global animator_duration_scale 0.5; echo BOOST_DONE"
                },
                {
                        Strings.t(ar, "تجميد شامل وتوفير البطارية الأقصى", "Total Standby Battery Lockdown"),
                        Strings.t(ar, "سبات عميق + توفير الطاقة + تعطيل مسح Wi-Fi + مهلة 30ث", "Force Doze + Low Power + Wi-Fi scan off"),
                        "dumpsys deviceidle force-idle 2>/dev/null; "
                                + "settings put global low_power 1; "
                                + "settings put global wifi_scan_always_enabled 0; "
                                + "settings put global cached_apps_freezer enabled; "
                                + "settings put system screen_off_timeout 30000; echo LOCKDOWN_DONE"
                },
                {
                        Strings.t(ar, "استعادة الوضع الطبيعي بالكامل", "Restore All Normal States"),
                        Strings.t(ar, "فك السبات + استعادة البطارية الحقيقية + حركات 1x", "Unforce Doze + Battery reset + 1.0x anims"),
                        "dumpsys deviceidle unforce 2>/dev/null; "
                                + "dumpsys battery reset 2>/dev/null; "
                                + "settings put global low_power 0; "
                                + "settings put global window_animation_scale 1.0; "
                                + "settings put global transition_animation_scale 1.0; "
                                + "settings put global animator_duration_scale 1.0; echo RESTORED_DONE"
                }
        };

        for (String[] m : builtIn) {
            LinearLayout row = UiKit.makeOptionRow(activity, m[0], m[1], false, UiKit.ACCENT_BLUE);
            row.setOnClickListener(v -> runMacro.accept(m[0], m[2]));
            body.addView(row);
        }

        // Custom User Macros Section
        LinearLayout customHost = new LinearLayout(activity);
        customHost.setOrientation(LinearLayout.VERTICAL);
        body.addView(customHost);

        LinearLayout addCard = UiKit.makeCard(activity, false);
        TextView hdr = new TextView(activity);
        hdr.setText(Strings.t(ar, "إنشاء ماكرو مخصّص جديد", "Create Custom Shell Macro"));
        hdr.setTextColor(UiKit.TEXT_MAIN);
        hdr.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        hdr.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        hdr.setPadding(0, 0, 0, UiKit.dp(activity, 6));
        addCard.addView(hdr);

        EditText nameInput = makeBox(activity, Strings.t(ar, "اسم الماكرو...", "Macro title..."), true);
        addCard.addView(nameInput);

        EditText cmdInput = makeBox(activity, Strings.t(ar, "الأوامر (مثال: pm trim-caches 50G; wm density reset)", "Shell commands..."), false);
        LinearLayout.LayoutParams cmLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cmLp.topMargin = UiKit.dp(activity, 6);
        cmdInput.setLayoutParams(cmLp);
        addCard.addView(cmdInput);

        TextView saveBtn = UiKit.makePill(activity, Strings.t(ar, "حفظ الماكرو", "Save Macro"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 12f, 9);
        LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sbLp.topMargin = UiKit.dp(activity, 8);
        saveBtn.setLayoutParams(sbLp);
        addCard.addView(saveBtn);
        body.addView(addCard);

        Runnable[] rebuildCustom = new Runnable[1];
        rebuildCustom[0] = () -> {
            customHost.removeAllViews();
            List<String[]> list = loadCustomMacros(activity);
            for (int i = 0; i < list.size(); i++) {
                String[] item = list.get(i);
                int idx = i;
                LinearLayout card = UiKit.makeCard(activity, true);
                LinearLayout row = new LinearLayout(activity);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);

                LinearLayout col = new LinearLayout(activity);
                col.setOrientation(LinearLayout.VERTICAL);
                col.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                TextView t = new TextView(activity);
                t.setText(item[0]);
                t.setTextColor(UiKit.TEXT_MAIN);
                t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
                t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                col.addView(t);

                TextView sub = new TextView(activity);
                sub.setText(item[1]);
                sub.setTextColor(UiKit.TEXT_SUB);
                sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
                sub.setTypeface(Typeface.MONOSPACE);
                col.addView(sub);
                row.addView(col);

                TextView del = UiKit.makePill(activity, "Del", UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.ACCENT_DANGER, 11.5f, 8);
                del.setOnClickListener(dv -> {
                    list.remove(idx);
                    saveCustomMacros(activity, list);
                    rebuildCustom[0].run();
                });
                row.addView(del);
                card.addView(row);
                card.setOnClickListener(cv -> runMacro.accept(item[0], item[1]));
                customHost.addView(card);
            }
        };

        saveBtn.setOnClickListener(v -> {
            String n = nameInput.getText() != null ? nameInput.getText().toString().trim() : "";
            String c = cmdInput.getText() != null ? cmdInput.getText().toString().trim() : "";
            if (n.isEmpty() || c.isEmpty()) {
                Toast.makeText(activity, Strings.t(ar, "أدخل الاسم والأمر", "Enter title and command"), Toast.LENGTH_SHORT).show();
                return;
            }
            List<String[]> list = loadCustomMacros(activity);
            list.add(0, new String[]{n, c});
            saveCustomMacros(activity, list);
            nameInput.setText("");
            cmdInput.setText("");
            rebuildCustom[0].run();
        });

        rebuildCustom[0].run();

        AlertDialog d = UiKit.showStyledModal(
                activity,
                Strings.t(ar, "الماكرو والأتمتة السريعة", "Shizuku Quick Macros"),
                Strings.t(ar, "تشغيل سلاسل أوامر كاملة بضغطة واحدة", "One-tap multi-command sequences without root"),
                body,
                Strings.t(ar, "إغلاق", "Close")
        );
        if (d.getWindow() != null) {
            d.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
        }
    }

    private static List<String[]> loadCustomMacros(Context ctx) {
        List<String[]> out = new ArrayList<>();
        SharedPreferences sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        try {
            JSONArray arr = new JSONArray(sp.getString(KEY_CUSTOM_MACROS, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o != null) {
                    out.add(new String[]{o.optString("name", "Macro"), o.optString("cmd", "")});
                }
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    private static void saveCustomMacros(Context ctx, List<String[]> list) {
        JSONArray arr = new JSONArray();
        for (String[] m : list) {
            try {
                JSONObject o = new JSONObject();
                o.put("name", m[0]);
                o.put("cmd", m[1]);
                arr.put(o);
            } catch (Throwable ignored) {
            }
        }
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_CUSTOM_MACROS, arr.toString())
                .apply();
    }

    private static EditText makeBox(Context ctx, String hint, boolean singleLine) {
        EditText et = new EditText(ctx);
        et.setHint(hint);
        et.setSingleLine(singleLine);
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                | (singleLine ? 0 : InputType.TYPE_TEXT_FLAG_MULTI_LINE));
        et.setTextColor(UiKit.TEXT_MAIN);
        et.setHintTextColor(UiKit.TEXT_SUB);
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(UiKit.BG_CARD_ALT);
        bg.setCornerRadius(UiKit.dp(ctx, 10));
        bg.setStroke(UiKit.dp(ctx, 1), UiKit.BORDER);
        et.setBackground(bg);
        int p = UiKit.dp(ctx, 10);
        et.setPadding(p, p, p, p);
        return et;
    }
}
