package com.agy.devhub;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executors;

/**
 * Engineering Module:
 * 1) AppOps Privacy Auditor (audit & restrict Camera, Mic, Location, Clipboard, Background).
 * 2) Hidden Activity & Component Explorer (discover non-exported Activities and launch via Shizuku).
 */
public final class PrivacyAndAppOpsDialog {

    private static final List<String> SENSITIVE_OPS = Arrays.asList(
            "CAMERA",
            "RECORD_AUDIO",
            "FINE_LOCATION",
            "COARSE_LOCATION",
            "READ_CLIPBOARD",
            "WRITE_CLIPBOARD",
            "RUN_IN_BACKGROUND",
            "RUN_ANY_IN_BACKGROUND"
    );

    private PrivacyAndAppOpsDialog() {
    }

    public static void show(Activity activity, ShizukuHelper shizuku, boolean ar) {
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);

        final int[] activeTab = {0}; // 0 = Privacy AppOps, 1 = Activity Explorer
        LinearLayout tabRow = new LinearLayout(activity);
        tabRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tLp.bottomMargin = UiKit.dp(activity, 10);
        tabRow.setLayoutParams(tLp);
        body.addView(tabRow);

        LinearLayout contentHost = new LinearLayout(activity);
        contentHost.setOrientation(LinearLayout.VERTICAL);
        body.addView(contentHost);

        Runnable[] renderTabs = new Runnable[1];
        Runnable[] renderBody = new Runnable[1];

        renderTabs[0] = () -> {
            tabRow.removeAllViews();
            String[] labels = {
                    Strings.t(ar, "تدقيق الخصوصية (AppOps)", "Privacy Audit (AppOps)"),
                    Strings.t(ar, "مستكشف الأنشطة المخفية", "Hidden Activities")
            };
            for (int i = 0; i < 2; i++) {
                int idx = i;
                boolean sel = activeTab[0] == idx;
                TextView p = UiKit.makePill(activity, labels[i],
                        sel ? UiKit.ACCENT_BLUE : UiKit.BG_CARD_ALT,
                        sel ? Color.TRANSPARENT : UiKit.BORDER,
                        sel ? Color.WHITE : UiKit.TEXT_SUB,
                        12f, 10);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                if (i == 0) lp.setMarginEnd(UiKit.dp(activity, 6));
                p.setLayoutParams(lp);
                p.setOnClickListener(v -> {
                    activeTab[0] = idx;
                    renderTabs[0].run();
                    renderBody[0].run();
                });
                tabRow.addView(p);
            }
        };

        renderBody[0] = () -> {
            contentHost.removeAllViews();
            if (activeTab[0] == 0) {
                buildPrivacyAuditView(activity, shizuku, ar, contentHost);
            } else {
                buildComponentExplorerView(activity, shizuku, ar, contentHost);
            }
        };

        renderTabs[0].run();
        renderBody[0].run();

        AlertDialog d = UiKit.showStyledModal(
                activity,
                Strings.t(ar, "وحدة الخصوصية والأنشطة المخفية", "Privacy Auditor & Activity Launcher"),
                Strings.t(ar, "إدارة صلاحيات AppOps الحساسة وتشغيل الشاشات المخفية", "Control sensitive AppOps & launch hidden components"),
                body,
                Strings.t(ar, "إغلاق", "Close")
        );
        if (d.getWindow() != null) {
            d.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
        }
    }

    private static void buildPrivacyAuditView(
            Activity activity, ShizukuHelper shizuku, boolean ar, LinearLayout host
    ) {
        TextView quickAuditBtn = UiKit.makePill(activity,
                Strings.t(ar, "فحص الوصول للكاميرا / المايك / الموقع / الحافظة", "Scan Camera / Mic / Location / Clipboard"),
                UiKit.BG_CARD_ALT, UiKit.ACCENT_BLUE, UiKit.TEXT_MAIN, 12f, 10);
        LinearLayout.LayoutParams qbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        qbLp.bottomMargin = UiKit.dp(activity, 8);
        quickAuditBtn.setLayoutParams(qbLp);
        host.addView(quickAuditBtn);

        TextView auditConsole = new TextView(activity);
        auditConsole.setTextColor(UiKit.TEXT_MAIN);
        auditConsole.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        auditConsole.setTypeface(Typeface.MONOSPACE);
        GradientDrawable cb = new GradientDrawable();
        cb.setColor(Color.parseColor("#07090D"));
        cb.setCornerRadius(UiKit.dp(activity, 10));
        cb.setStroke(UiKit.dp(activity, 1), UiKit.BORDER);
        auditConsole.setBackground(cb);
        int pad = UiKit.dp(activity, 10);
        auditConsole.setPadding(pad, pad, pad, pad);
        auditConsole.setText(Strings.t(ar,
                "اضغط الفحص لعرض التطبيقات ذات الوصول أو ابحث عن حزمة بالأسفل.",
                "Run scan above or search any app package below to inspect/revoke AppOps."));
        LinearLayout.LayoutParams acLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        acLp.bottomMargin = UiKit.dp(activity, 10);
        auditConsole.setLayoutParams(acLp);
        host.addView(auditConsole);

        quickAuditBtn.setOnClickListener(v -> {
            auditConsole.setText("Scanning AppOps...");
            String cmd = "for op in CAMERA RECORD_AUDIO FINE_LOCATION READ_CLIPBOARD; do "
                    + "echo \"=== $op ===\"; "
                    + "cmd appops query-op --user 0 $op allow 2>/dev/null | head -n 12; "
                    + "done";
            shizuku.runCommandAsync(cmd, res -> {
                if (res.ok) {
                    auditConsole.setText(res.output.isEmpty() ? "No allowed entries returned" : res.output);
                } else {
                    auditConsole.setText(Strings.t(ar, "يتطلب Shizuku: ", "Requires Shizuku: ") + res.output);
                }
            });
        });

        buildPackagePickerList(activity, ar, host, (pkg, label) ->
                showSinglePackageAppOps(activity, shizuku, ar, pkg, label));
    }

    private static void showSinglePackageAppOps(
            Activity activity, ShizukuHelper shizuku, boolean ar, String pkg, String label
    ) {
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);

        TextView status = new TextView(activity);
        status.setTextColor(UiKit.TEXT_SUB);
        status.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        status.setTypeface(Typeface.MONOSPACE);
        status.setPadding(0, 0, 0, UiKit.dp(activity, 8));
        status.setText("Loading AppOps for " + pkg + "...");
        body.addView(status);

        LinearLayout rowsHost = new LinearLayout(activity);
        rowsHost.setOrientation(LinearLayout.VERTICAL);
        body.addView(rowsHost);

        Runnable reload = new Runnable() {
            @Override
            public void run() {
                String qPkg = ShizukuHelper.shellQuote(pkg);
                shizuku.runCommandAsync("cmd appops get " + qPkg, res -> {
                    rowsHost.removeAllViews();
                    String raw = res.ok ? res.output : "";
                    status.setText(res.ok
                            ? Strings.t(ar, "اضغط أي صلاحية لتبديل allow ↔ ignore", "Tap any op to toggle allow / ignore")
                            : Strings.t(ar, "يتطلب Shizuku: ", "Requires Shizuku: ") + res.output);
                    for (String op : SENSITIVE_OPS) {
                        boolean isIgnored = raw.contains(op + ": ignore") || raw.contains(op + ": deny");
                        String stateText = raw.isEmpty()
                                ? "Tap to set ignore/allow"
                                : (isIgnored ? "RESTRICTED (ignore)" : "ALLOWED / DEFAULT");
                        LinearLayout row = UiKit.makeOptionRow(
                                activity,
                                op,
                                stateText,
                                isIgnored,
                                isIgnored ? UiKit.ACCENT_DANGER : UiKit.ACCENT_BLUE
                        );
                        row.setOnClickListener(v -> {
                            String nextMode = isIgnored ? "allow" : "ignore";
                            shizuku.runCommandAsync("cmd appops set " + qPkg + " " + op + " " + nextMode, wr -> {
                                if (wr.ok) {
                                    Toast.makeText(activity, op + " -> " + nextMode, Toast.LENGTH_SHORT).show();
                                    this.run();
                                } else {
                                    Toast.makeText(activity, wr.output, Toast.LENGTH_LONG).show();
                                }
                            });
                        });
                        rowsHost.addView(row);
                    }
                });
            }
        };
        reload.run();

        UiKit.showStyledModal(activity, label, pkg, body, Strings.t(ar, "إغلاق", "Close"));
    }

    private static void buildComponentExplorerView(
            Activity activity, ShizukuHelper shizuku, boolean ar, LinearLayout host
    ) {
        TextView hint = new TextView(activity);
        hint.setTextColor(UiKit.TEXT_SUB);
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        hint.setText(Strings.t(ar,
                "اختر أي تطبيق لعرض شاشاته الداخلية (Activities) وتشغيلها عبر Shizuku:",
                "Pick any app to inspect all internal Activities and launch via Shizuku:"));
        hint.setPadding(0, 0, 0, UiKit.dp(activity, 8));
        host.addView(hint);

        buildPackagePickerList(activity, ar, host, (pkg, label) ->
                showAppActivitiesModal(activity, shizuku, ar, pkg, label));
    }

    private static void showAppActivitiesModal(
            Activity activity, ShizukuHelper shizuku, boolean ar, String pkg, String label
    ) {
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);

        EditText filterBox = makeSearchBox(activity,
                Strings.t(ar, "تصفية اسم الشاشة...", "Filter activity name..."));
        body.addView(filterBox);

        LinearLayout actHost = new LinearLayout(activity);
        actHost.setOrientation(LinearLayout.VERTICAL);
        body.addView(actHost);

        List<ActivityInfo> found = new ArrayList<>();
        try {
            PackageInfo pi = activity.getPackageManager().getPackageInfo(pkg, PackageManager.GET_ACTIVITIES);
            if (pi.activities != null) {
                Collections.addAll(found, pi.activities);
            }
        } catch (Throwable ignored) {
        }

        Runnable render = () -> {
            actHost.removeAllViews();
            String q = filterBox.getText() != null ? filterBox.getText().toString().trim().toLowerCase(Locale.ROOT) : "";
            int count = 0;
            for (ActivityInfo ai : found) {
                if (!q.isEmpty() && !ai.name.toLowerCase(Locale.ROOT).contains(q)) continue;
                if (count >= 70) break;
                count++;
                String shortName = ai.name.startsWith(pkg) ? ai.name.substring(pkg.length()) : ai.name;
                String sub = ai.name + (ai.exported ? "  [exported]" : "  [internal/shizuku]");
                LinearLayout row = UiKit.makeOptionRow(activity, shortName, sub, false, UiKit.ACCENT_BLUE);
                row.setOnClickListener(v -> {
                    if (ai.exported) {
                        try {
                            Intent i = new Intent();
                            i.setComponent(new ComponentName(pkg, ai.name));
                            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                            activity.startActivity(i);
                            return;
                        } catch (Throwable ignored) {
                        }
                    }
                    String comp = pkg + "/" + ai.name;
                    shizuku.runCommandAsync("am start -n " + ShizukuHelper.shellQuote(comp), r -> {
                        Toast.makeText(activity,
                                r.ok ? ("Launched " + shortName) : ("Failed: " + r.output),
                                Toast.LENGTH_LONG).show();
                    });
                });
                actHost.addView(row);
            }
            if (count == 0) {
                TextView empty = new TextView(activity);
                empty.setText(Strings.t(ar, "لا توجد أنشطة مطابقة", "No matching activities"));
                empty.setTextColor(UiKit.TEXT_SUB);
                actHost.addView(empty);
            }
        };

        filterBox.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { render.run(); }
            @Override public void afterTextChanged(Editable s) {}
        });
        render.run();

        AlertDialog d = UiKit.showStyledModal(activity, label + " (" + found.size() + ")", pkg, body,
                Strings.t(ar, "رجوع", "Back"));
        if (d.getWindow() != null) {
            d.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
        }
    }

    private interface AppSelectCallback {
        void onSelect(String pkg, String label);
    }

    private static void buildPackagePickerList(
            Activity activity, boolean ar, LinearLayout host, AppSelectCallback cb
    ) {
        EditText search = makeSearchBox(activity,
                Strings.t(ar, "بحث بالاسم أو package...", "Search app name or package..."));
        host.addView(search);

        LinearLayout listHost = new LinearLayout(activity);
        listHost.setOrientation(LinearLayout.VERTICAL);
        host.addView(listHost);

        List<String[]> apps = new ArrayList<>(); // [pkg, label]
        Handler h = new Handler(Looper.getMainLooper());
        final int[] displayLimit = {50};

        Runnable[] renderHolder = new Runnable[1];
        renderHolder[0] = () -> {
            listHost.removeAllViews();
            String q = search.getText() != null ? search.getText().toString().trim().toLowerCase(Locale.ROOT) : "";
            List<String[]> matched = new ArrayList<>();
            for (String[] a : apps) {
                if (!q.isEmpty() && !a[0].toLowerCase(Locale.ROOT).contains(q) && !a[1].toLowerCase(Locale.ROOT).contains(q)) {
                    continue;
                }
                matched.add(a);
            }
            int cap = q.isEmpty() ? Math.min(displayLimit[0], matched.size()) : matched.size();
            for (int i = 0; i < cap; i++) {
                String[] a = matched.get(i);
                LinearLayout row = UiKit.makeOptionRow(activity, a[1], a[0], false, UiKit.ACCENT_BLUE);
                row.setOnClickListener(v -> cb.onSelect(a[0], a[1]));
                listHost.addView(row);
            }
            if (q.isEmpty() && cap < matched.size()) {
                TextView moreBtn = UiKit.makePill(activity,
                        Strings.t(ar, "عرض الكل (" + matched.size() + " تطبيق)", "Show All (" + matched.size() + " apps)"),
                        UiKit.BG_CARD_ALT, UiKit.ACCENT_BLUE, UiKit.ACCENT_BLUE, 11.5f, 10);
                moreBtn.setGravity(android.view.Gravity.CENTER);
                LinearLayout.LayoutParams mLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                mLp.topMargin = UiKit.dp(activity, 8);
                moreBtn.setOnClickListener(v -> {
                    displayLimit[0] = matched.size();
                    renderHolder[0].run();
                });
                listHost.addView(moreBtn, mLp);
            }
        };
        Runnable render = renderHolder[0];

        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { render.run(); }
            @Override public void afterTextChanged(Editable s) {}
        });

        Executors.newSingleThreadExecutor().execute(() -> {
            PackageManager pm = activity.getPackageManager();
            List<ApplicationInfo> list = pm.getInstalledApplications(PackageManager.MATCH_UNINSTALLED_PACKAGES);
            List<String[]> built = new ArrayList<>(list.size());
            for (ApplicationInfo ai : list) {
                CharSequence lbl = pm.getApplicationLabel(ai);
                built.add(new String[]{ai.packageName, lbl != null ? lbl.toString() : ai.packageName});
            }
            Collections.sort(built, (a, b) -> a[1].compareToIgnoreCase(b[1]));
            h.post(() -> {
                apps.clear();
                apps.addAll(built);
                render.run();
            });
        });
    }

    private static EditText makeSearchBox(Activity activity, String hint) {
        EditText et = new EditText(activity);
        et.setHint(hint);
        et.setSingleLine(true);
        et.setTextColor(UiKit.TEXT_MAIN);
        et.setHintTextColor(UiKit.TEXT_SUB);
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(UiKit.BG_CARD);
        bg.setCornerRadius(UiKit.dp(activity, 10));
        bg.setStroke(UiKit.dp(activity, 1), UiKit.BORDER);
        et.setBackground(bg);
        int p = UiKit.dp(activity, 10);
        et.setPadding(p, p, p, p);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = UiKit.dp(activity, 8);
        et.setLayoutParams(lp);
        return et;
    }
}
