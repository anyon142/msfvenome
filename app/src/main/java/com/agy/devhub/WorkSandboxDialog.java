package com.agy.devhub;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Shizuku App Sandbox & Secondary Work-Profile Isolation Center:
 * 1) Universal Strict App Cage (strips CAMERA/MIC/LOC/CLIPBOARD/BACKGROUND AppOps & deep-freezes apps;
 *    tap "Run Temporarily" to unfreeze & launch, then "Re-Freeze All").
 * 2) Android Secondary User / Work Profile Manager (`pm list users`, `pm create-user`, `pm install-existing --user`).
 */
public final class WorkSandboxDialog {

    public static final String KEY_CAGED_APPS = "msf_caged_apps_json";

    private WorkSandboxDialog() {
    }

    public static void show(Activity activity, ShizukuHelper shizuku, boolean ar, Runnable onChanged) {
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);

        final int[] tab = {0}; // 0=Strict App Cage, 1=Work Profile Users
        LinearLayout tabRow = new LinearLayout(activity);
        tabRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tLp.bottomMargin = UiKit.dp(activity, 10);
        root.addView(tabRow, tLp);

        LinearLayout host = new LinearLayout(activity);
        host.setOrientation(LinearLayout.VERTICAL);
        root.addView(host);

        Runnable[] renderTabs = new Runnable[1];
        Runnable[] renderBody = new Runnable[1];

        renderTabs[0] = () -> {
            tabRow.removeAllViews();
            String[] labels = {
                    Strings.t(ar, "قفص العزل وتجميد التطبيقات", "Strict App Cage & Freeze"),
                    Strings.t(ar, "مستخدم / مساحة عمل (Work)", "Secondary User / Profile")
            };
            for (int i = 0; i < 2; i++) {
                int idx = i;
                boolean sel = tab[0] == idx;
                TextView p = UiKit.makePill(activity, labels[i],
                        sel ? UiKit.ACCENT_PURPLE : UiKit.BG_CARD_ALT,
                        sel ? Color.TRANSPARENT : UiKit.BORDER,
                        sel ? Color.WHITE : UiKit.TEXT_SUB, 11f, 10);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                if (i == 0) lp.setMarginEnd(UiKit.dp(activity, 6));
                p.setOnClickListener(v -> {
                    tab[0] = idx;
                    renderTabs[0].run();
                    renderBody[0].run();
                });
                tabRow.addView(p, lp);
            }
        };

        renderBody[0] = () -> {
            host.removeAllViews();
            if (tab[0] == 0) {
                buildCageTab(activity, shizuku, ar, host, renderBody[0], onChanged);
            } else {
                buildProfileTab(activity, shizuku, ar, host, renderBody[0]);
            }
        };

        renderTabs[0].run();
        renderBody[0].run();

        UiKit.showStyledModal(
                activity,
                Strings.t(ar, "صندوق العزل ومساحة العمل (App Sandbox)", "App Sandbox & Work Profile"),
                Strings.t(ar, "تشغيل التطبيقات المريبة داخل عزل AppOps صارم + تجميد كامل عبر Shizuku",
                        "Cage risky apps with strict AppOps + zero-battery freeze or secondary user"),
                root,
                Strings.t(ar, "إغلاق", "Close")
        );
    }

    private static void buildCageTab(
            Activity activity,
            ShizukuHelper shizuku,
            boolean ar,
            LinearLayout host,
            Runnable refresh,
            Runnable onChanged
    ) {
        LinearLayout ctrl = UiKit.makeCard(activity, 13, 12);
        TextView info = new TextView(activity);
        info.setText(Strings.t(ar,
                "يقوم القفص بسحب أذونات الكاميرا والمايك والموقع والحافظة والتشغيل الخلفي ثم تجميد التطبيق. شغّله مؤقتاً وقت الحاجة ثم أعد التجميد.",
                "Strips Camera, Mic, Location, Clipboard & Background AppOps + freezes app. Thaw temporarily to run, then re-freeze."));
        info.setTextColor(UiKit.TEXT_SUB);
        info.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        info.setPadding(0, 0, 0, UiKit.dp(activity, 8));
        ctrl.addView(info);

        LinearLayout btnRow = new LinearLayout(activity);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView addBtn = UiKit.makePill(activity, Strings.t(ar, "+ إضافة تطبيق للقفص", "+ Cage an App"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 11.5f, 9);
        addBtn.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.2f);
        aLp.setMarginEnd(UiKit.dp(activity, 6));
        btnRow.addView(addBtn, aLp);

        TextView freezeAllBtn = UiKit.makePill(activity, Strings.t(ar, "إعادة تجميد الكل", "Re-Freeze All"),
                UiKit.BG_CARD_ALT, UiKit.ACCENT_ORANGE, UiKit.ACCENT_ORANGE, 11.5f, 9);
        freezeAllBtn.setGravity(Gravity.CENTER);
        btnRow.addView(freezeAllBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        ctrl.addView(btnRow);
        host.addView(ctrl);

        addBtn.setOnClickListener(v -> showPickUserAppDialog(activity, pkg -> {
            if (shizuku == null || !shizuku.hasShizukuPermission()) {
                Toast.makeText(activity, Strings.t(ar, "فعّل Shizuku أولاً", "Enable Shizuku first"), Toast.LENGTH_SHORT).show();
                return;
            }
            addCagedPkg(activity, pkg);
            cageAndFreezePkg(shizuku, pkg, r -> {
                Toast.makeText(activity, Strings.t(ar, "تم عزل وتجميد: ", "Caged & Frozen: ") + pkg, Toast.LENGTH_SHORT).show();
                refresh.run();
                if (onChanged != null) onChanged.run();
            });
        }));

        freezeAllBtn.setOnClickListener(v -> {
            if (shizuku == null || !shizuku.hasShizukuPermission()) {
                Toast.makeText(activity, Strings.t(ar, "فعّل Shizuku أولاً", "Enable Shizuku first"), Toast.LENGTH_SHORT).show();
                return;
            }
            List<String> pkgs = getCagedPkgs(activity);
            if (pkgs.isEmpty()) return;
            StringBuilder cmd = new StringBuilder();
            for (String p : pkgs) {
                cmd.append(buildCageCmd(p)).append("; ");
            }
            shizuku.runCommandAsync(cmd.toString(), r -> {
                Toast.makeText(activity, Strings.t(ar, "تم تجميد جميع التطبيقات المعزولة", "All caged apps re-frozen"), Toast.LENGTH_SHORT).show();
                refresh.run();
            });
        });

        List<String> caged = getCagedPkgs(activity);
        if (caged.isEmpty()) {
            TextView em = new TextView(activity);
            em.setText(Strings.t(ar, "لا توجد تطبيقات في القفص بعد.", "No apps in MSF Cage yet."));
            em.setTextColor(UiKit.TEXT_SUB);
            em.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            host.addView(em);
            return;
        }

        PackageManager pm = activity.getPackageManager();
        for (String pkg : caged) {
            LinearLayout card = UiKit.makeCard(activity, false);
            String label = pkg;
            boolean disabled = false;
            try {
                ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
                label = ai.loadLabel(pm).toString() + " (" + pkg + ")";
                disabled = !ai.enabled;
            } catch (Throwable ignored) {
            }

            TextView t = new TextView(activity);
            t.setText(label + (disabled ? "  [FROZEN]" : "  [THAWED]"));
            t.setTextColor(disabled ? UiKit.ACCENT_PURPLE : UiKit.ACCENT_GREEN);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            card.addView(t);

            LinearLayout actRow = new LinearLayout(activity);
            actRow.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rLp.topMargin = UiKit.dp(activity, 8);

            TextView runTmp = UiKit.makePill(activity, Strings.t(ar, "تشغيل مؤقت", "Run Temporarily"),
                    UiKit.ACCENT_GREEN, Color.TRANSPARENT, Color.BLACK, 11f, 8);
            LinearLayout.LayoutParams p1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            p1.setMarginEnd(UiKit.dp(activity, 5));
            actRow.addView(runTmp, p1);

            TextView frz = UiKit.makePill(activity, Strings.t(ar, "تجميد", "Freeze"),
                    UiKit.BG_CARD_ALT, UiKit.ACCENT_ORANGE, UiKit.ACCENT_ORANGE, 11f, 8);
            LinearLayout.LayoutParams p2 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.8f);
            p2.setMarginEnd(UiKit.dp(activity, 5));
            actRow.addView(frz, p2);

            TextView rem = UiKit.makePill(activity, Strings.t(ar, "إفراج", "Uncage"),
                    UiKit.BG_CARD_ALT, UiKit.ACCENT_DANGER, UiKit.ACCENT_DANGER, 11f, 8);
            actRow.addView(rem, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.8f));
            card.addView(actRow, rLp);

            runTmp.setOnClickListener(v -> {
                if (shizuku == null || !shizuku.hasShizukuPermission()) return;
                shizuku.runCommandAsync("pm enable --user 0 " + pkg + "; pm unsuspend --user 0 " + pkg + " 2>/dev/null", r -> {
                    Intent launch = pm.getLaunchIntentForPackage(pkg);
                    if (launch != null) {
                        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        activity.startActivity(launch);
                    }
                    refresh.run();
                });
            });

            frz.setOnClickListener(v -> {
                if (shizuku == null || !shizuku.hasShizukuPermission()) return;
                cageAndFreezePkg(shizuku, pkg, r -> refresh.run());
            });

            rem.setOnClickListener(v -> {
                removeCagedPkg(activity, pkg);
                if (shizuku != null && shizuku.hasShizukuPermission()) {
                    shizuku.runCommandAsync("pm enable --user 0 " + pkg + "; pm unsuspend --user 0 " + pkg + " 2>/dev/null", r -> refresh.run());
                } else {
                    refresh.run();
                }
            });

            host.addView(card);
        }
    }

    private static void buildProfileTab(
            Activity activity,
            ShizukuHelper shizuku,
            boolean ar,
            LinearLayout host,
            Runnable refresh
    ) {
        LinearLayout card = UiKit.makeCard(activity, 13, 12);
        TextView out = new TextView(activity);
        out.setTextColor(UiKit.TEXT_MAIN);
        out.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        out.setTypeface(Typeface.MONOSPACE);

        if (shizuku == null || !shizuku.hasShizukuPermission()) {
            out.setText(Strings.t(ar, "يتطلب Shizuku لإدارة المستخدمين الثانويين ومساحات العمل.", "Requires Shizuku to manage secondary Android profiles/users."));
            card.addView(out);
            host.addView(card);
            return;
        }

        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        TextView createBtn = UiKit.makePill(activity, Strings.t(ar, "إنشاء مساحة Sandbox", "Create Sandbox User"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 11f, 9);
        createBtn.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.2f);
        cLp.setMarginEnd(UiKit.dp(activity, 6));
        row.addView(createBtn, cLp);

        TextView installBtn = UiKit.makePill(activity, Strings.t(ar, "تثبيت تطبيق في مساحة", "Clone App to User"),
                UiKit.BG_CARD_ALT, UiKit.ACCENT_GREEN, UiKit.ACCENT_GREEN, 11f, 9);
        installBtn.setGravity(Gravity.CENTER);
        row.addView(installBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(row);

        out.setPadding(0, UiKit.dp(activity, 8), 0, 0);
        out.setText("Loading Android users...");
        card.addView(out);
        host.addView(card);

        Runnable loadUsers = () -> shizuku.runCommandAsync("pm list users", r -> {
            out.setText((r.ok ? r.output : ("Error: " + r.output))
                    + "\n\nNote: Some OEMs (e.g. Samsung One UI) cap max_users at 1; use Strict App Cage tab for universal isolation.");
        });
        loadUsers.run();

        createBtn.setOnClickListener(v -> {
            out.setText("Creating MSF_Sandbox secondary user...");
            shizuku.runCommandAsync("pm create-user --profileOf 0 --managed MSF_Sandbox || pm create-user MSF_Sandbox", r -> {
                Toast.makeText(activity, r.output, Toast.LENGTH_LONG).show();
                loadUsers.run();
            });
        });

        installBtn.setOnClickListener(v -> showPickUserAppDialog(activity, pkg -> {
            android.widget.EditText uidEt = new android.widget.EditText(activity);
            uidEt.setHint("User ID (e.g. 10 or 11)");
            new AlertDialog.Builder(activity)
                    .setTitle(Strings.t(ar, "رقم المستخدم الثانوي", "Target User ID"))
                    .setView(uidEt)
                    .setPositiveButton(Strings.t(ar, "استنساخ وبدء", "Install & Start"), (d, w) -> {
                        String uid = uidEt.getText().toString().trim();
                        if (uid.isEmpty()) return;
                        shizuku.runCommandAsync(
                                "am start-user " + uid + "; pm install-existing --user " + uid + " " + pkg,
                                r -> Toast.makeText(activity, r.output, Toast.LENGTH_LONG).show());
                    })
                    .setNegativeButton(Strings.t(ar, "إلغاء", "Cancel"), null)
                    .show();
        }));
    }

    private static void cageAndFreezePkg(ShizukuHelper shizuku, String pkg, ShizukuHelper.CommandCallback cb) {
        shizuku.runCommandAsync(buildCageCmd(pkg), cb);
    }

    private static String buildCageCmd(String pkg) {
        return "for op in CAMERA RECORD_AUDIO COARSE_LOCATION FINE_LOCATION READ_CLIPBOARD RUN_IN_BACKGROUND RUN_ANY_IN_BACKGROUND; do "
                + "cmd appops set " + pkg + " $op ignore 2>/dev/null; done; "
                + "am force-stop " + pkg + " 2>/dev/null; "
                + "pm disable-user --user 0 " + pkg + " 2>/dev/null || pm suspend --user 0 " + pkg;
    }

    private static void showPickUserAppDialog(Activity activity, java.util.function.Consumer<String> onPicked) {
        PackageManager pm = activity.getPackageManager();
        List<ApplicationInfo> apps = pm.getInstalledApplications(0);
        List<String> labels = new ArrayList<>();
        List<String> pkgs = new ArrayList<>();
        List<ApplicationInfo> userApps = new ArrayList<>();
        for (ApplicationInfo ai : apps) {
            if ((ai.flags & ApplicationInfo.FLAG_SYSTEM) == 0 && !activity.getPackageName().equals(ai.packageName)) {
                userApps.add(ai);
            }
        }
        Collections.sort(userApps, (a, b) -> a.loadLabel(pm).toString().compareToIgnoreCase(b.loadLabel(pm).toString()));
        for (ApplicationInfo ai : userApps) {
            labels.add(ai.loadLabel(pm).toString() + " (" + ai.packageName + ")");
            pkgs.add(ai.packageName);
        }
        if (pkgs.isEmpty()) return;
        new AlertDialog.Builder(activity)
                .setTitle("Select App")
                .setItems(labels.toArray(new String[0]), (d, which) -> onPicked.accept(pkgs.get(which)))
                .show();
    }

    public static List<String> getCagedPkgs(Context ctx) {
        List<String> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(ctx.getSharedPreferences("devhub_prefs", Context.MODE_PRIVATE)
                    .getString(KEY_CAGED_APPS, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                String p = arr.optString(i, "").trim();
                if (!p.isEmpty()) out.add(p);
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    private static void addCagedPkg(Context ctx, String pkg) {
        List<String> cur = getCagedPkgs(ctx);
        if (!cur.contains(pkg)) {
            cur.add(pkg);
            ctx.getSharedPreferences("devhub_prefs", Context.MODE_PRIVATE)
                    .edit().putString(KEY_CAGED_APPS, new JSONArray(cur).toString()).apply();
        }
    }

    private static void removeCagedPkg(Context ctx, String pkg) {
        List<String> cur = getCagedPkgs(ctx);
        cur.remove(pkg);
        ctx.getSharedPreferences("devhub_prefs", Context.MODE_PRIVATE)
                .edit().putString(KEY_CAGED_APPS, new JSONArray(cur).toString()).apply();
    }
}
