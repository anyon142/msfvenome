package com.agy.devhub;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.pm.ApplicationInfo;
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
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.Executors;

/**
 * Shizuku-powered App Manager: inspect live background apps, force-stop,
 * restrict background auto-start, freeze/disable or re-enable, and extract APKs.
 */
public final class AppManagerDialog {

    private static final Set<String> PROTECTED_PKGS = new HashSet<>(Arrays.asList(
            "android",
            "com.android.systemui",
            "com.android.settings",
            "com.android.shell",
            "com.agy.devhub",
            ShizukuHelper.SHIZUKU_PKG
    ));

    private static final class AppItem {
        final String pkg;
        final String label;
        final boolean isSystem;
        boolean enabled;
        boolean running;

        AppItem(String pkg, String label, boolean isSystem, boolean enabled, boolean running) {
            this.pkg = pkg;
            this.label = label;
            this.isSystem = isSystem;
            this.enabled = enabled;
            this.running = running;
        }
    }

    private AppManagerDialog() {
    }

    public static void show(Activity activity, ShizukuHelper shizuku, boolean ar) {
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);

        TextView banner = new TextView(activity);
        banner.setTextColor(UiKit.TEXT_SUB);
        banner.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        banner.setText(Strings.t(ar, "جاري فحص التطبيقات والعمليات النشطة...", "Scanning installed apps & running processes..."));
        banner.setPadding(0, 0, 0, UiKit.dp(activity, 8));
        body.addView(banner);

        EditText searchInput = new EditText(activity);
        searchInput.setHint(Strings.t(ar, "ابحث باسم التطبيق أو الحزمة...", "Search app name or package..."));
        searchInput.setSingleLine(true);
        searchInput.setTextColor(UiKit.TEXT_MAIN);
        searchInput.setHintTextColor(UiKit.TEXT_SUB);
        searchInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        GradientDrawable sb = new GradientDrawable();
        sb.setColor(UiKit.BG_CARD);
        sb.setCornerRadius(UiKit.dp(activity, 12));
        sb.setStroke(UiKit.dp(activity, 1), UiKit.BORDER);
        searchInput.setBackground(sb);
        int p = UiKit.dp(activity, 11);
        searchInput.setPadding(p, p, p, p);
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sLp.bottomMargin = UiKit.dp(activity, 8);
        searchInput.setLayoutParams(sLp);
        body.addView(searchInput);

        // Filter row: user / running / disabled / all
        LinearLayout filterRow = new LinearLayout(activity);
        filterRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams fLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        fLp.bottomMargin = UiKit.dp(activity, 10);
        filterRow.setLayoutParams(fLp);
        body.addView(filterRow);

        LinearLayout listHost = new LinearLayout(activity);
        listHost.setOrientation(LinearLayout.VERTICAL);
        body.addView(listHost);

        final List<AppItem> allApps = new ArrayList<>();
        final String[] activeFilter = {"user"}; // "user", "running", "disabled", "all"
        final String[] queryText = {""};

        final Runnable[] renderListHolder = new Runnable[1];

        Runnable buildFilters = new Runnable() {
            @Override
            public void run() {
                filterRow.removeAllViews();
                String[][] tabs = {
                        {"user", Strings.t(ar, "المستخدم", "User")},
                        {"running", Strings.t(ar, "نشطة الآن", "Running")},
                        {"disabled", Strings.t(ar, "معطّلة", "Disabled")},
                        {"all", Strings.t(ar, "الكل", "All")}
                };
                for (int i = 0; i < tabs.length; i++) {
                    String key = tabs[i][0];
                    String label = tabs[i][1];
                    boolean sel = key.equals(activeFilter[0]);
                    TextView pill = UiKit.makePill(activity, label,
                            sel ? UiKit.ACCENT_BLUE : UiKit.BG_CARD_ALT,
                            sel ? Color.TRANSPARENT : UiKit.BORDER,
                            sel ? Color.WHITE : UiKit.TEXT_SUB,
                            11.5f, 11);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                    if (i < tabs.length - 1) lp.setMarginEnd(UiKit.dp(activity, 5));
                    pill.setLayoutParams(lp);
                    pill.setOnClickListener(v -> {
                        activeFilter[0] = key;
                        this.run();
                        if (renderListHolder[0] != null) renderListHolder[0].run();
                    });
                    filterRow.addView(pill);
                }
            }
        };

        renderListHolder[0] = () -> {
            listHost.removeAllViews();
            String q = queryText[0].toLowerCase(Locale.ROOT);
            int shown = 0;
            for (AppItem item : allApps) {
                if ("user".equals(activeFilter[0]) && item.isSystem) continue;
                if ("running".equals(activeFilter[0]) && !item.running) continue;
                if ("disabled".equals(activeFilter[0]) && item.enabled) continue;
                if (!q.isEmpty()
                        && !item.label.toLowerCase(Locale.ROOT).contains(q)
                        && !item.pkg.toLowerCase(Locale.ROOT).contains(q)) {
                    continue;
                }
                if (shown >= 80) break; // keep UI crisp and responsive
                shown++;

                StringBuilder statusSub = new StringBuilder(item.pkg);
                if (item.running) statusSub.append("  •  ● ").append(Strings.t(ar, "نشط", "Running"));
                if (!item.enabled) statusSub.append("  •  ").append(Strings.t(ar, "مجمّد", "Disabled"));

                LinearLayout row = UiKit.makeOptionRow(
                        activity,
                        item.label,
                        statusSub.toString(),
                        item.running,
                        item.enabled ? UiKit.ACCENT_GREEN : UiKit.ACCENT_DANGER
                );
                row.setOnClickListener(v -> showSingleAppActions(activity, shizuku, ar, item, renderListHolder[0]));
                listHost.addView(row);
            }
            if (shown == 0) {
                TextView empty = new TextView(activity);
                empty.setText(Strings.t(ar, "لا توجد تطبيقات مطابقة", "No matching apps"));
                empty.setTextColor(UiKit.TEXT_SUB);
                empty.setPadding(UiKit.dp(activity, 8), UiKit.dp(activity, 12), UiKit.dp(activity, 8), UiKit.dp(activity, 12));
                listHost.addView(empty);
            }
        };

        searchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                queryText[0] = s != null ? s.toString().trim() : "";
                renderListHolder[0].run();
            }
            @Override
            public void afterTextChanged(Editable s) {}
        });

        buildFilters.run();

        // Populate apps + running processes cleanly off main thread
        Runnable loadData = () -> {
            shizuku.runCommandAsync("ps -A -o NAME= 2>/dev/null || ps -o NAME=", psRes -> {
                Set<String> runningPkgs = new HashSet<>();
                if (psRes.ok && psRes.output != null) {
                    for (String line : psRes.output.split("\\r?\\n")) {
                        String trimmed = line.trim();
                        int colon = trimmed.indexOf(':');
                        String pkg = colon > 0 ? trimmed.substring(0, colon) : trimmed;
                        if (pkg.contains(".")) runningPkgs.add(pkg);
                    }
                }
                Executors.newSingleThreadExecutor().execute(() -> {
                    PackageManager pm = activity.getPackageManager();
                    List<ApplicationInfo> installed = pm.getInstalledApplications(PackageManager.GET_META_DATA);
                    List<AppItem> built = new ArrayList<>(installed.size());
                    int runningCount = 0;
                    for (ApplicationInfo ai : installed) {
                        boolean isSys = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0
                                && (ai.flags & ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0;
                        String lbl;
                        try {
                            CharSequence cs = pm.getApplicationLabel(ai);
                            lbl = cs != null ? cs.toString() : ai.packageName;
                        } catch (Throwable ignored) {
                            lbl = ai.packageName;
                        }
                        boolean isRun = runningPkgs.contains(ai.packageName);
                        if (isRun) runningCount++;
                        built.add(new AppItem(ai.packageName, lbl, isSys, ai.enabled, isRun));
                    }
                    Collections.sort(built, (a, b) -> {
                        if (a.running != b.running) return a.running ? -1 : 1;
                        return a.label.compareToIgnoreCase(b.label);
                    });

                    int finalRunningCount = runningCount;
                    new Handler(Looper.getMainLooper()).post(() -> {
                        allApps.clear();
                        allApps.addAll(built);
                        banner.setText(Strings.t(ar,
                                "الإجمالي: " + built.size() + " تطبيق  |  نشط الآن: " + finalRunningCount
                                        + (shizuku.hasShizukuPermission() ? "" : "\n(شغّل Shizuku لتفعيل الإيقاف والتجميد وسحب الـ APK)"),
                                "Total: " + built.size() + " apps  |  Running: " + finalRunningCount
                                        + (shizuku.hasShizukuPermission() ? "" : "\n(Authorize Shizuku for force-stop, freeze & APK extract)")));
                        renderListHolder[0].run();
                    });
                });
            });
        };
        loadData.run();

        AlertDialog d = UiKit.showStyledModal(
                activity,
                Strings.t(ar, "مدير التطبيقات والتحكم بالخلفية", "App Manager & Background Freezer"),
                Strings.t(ar, "إيقاف، منع التشغيل التلقائي، تجميد، أو سحب APK", "Force-stop, restrict auto-start, freeze/enable, or extract APK"),
                body,
                Strings.t(ar, "إغلاق", "Close")
        );
        if (d.getWindow() != null) {
            d.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
        }
    }

    private static void showSingleAppActions(
            Activity activity,
            ShizukuHelper shizuku,
            boolean ar,
            AppItem item,
            Runnable refreshList
    ) {
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);

        final AlertDialog[] holder = new AlertDialog[1];
        String qPkg = ShizukuHelper.shellQuote(item.pkg);

        // 1. Force Stop
        LinearLayout stopRow = UiKit.makeOptionRow(activity,
                Strings.t(ar, "إيقاف قسري الآن (Force Stop)", "Force Stop Now"),
                Strings.t(ar, "يُغلق عمليات التطبيق فوراً من الرام", "Immediately terminates running app processes"),
                false, UiKit.ACCENT_FIREFOX);
        stopRow.setOnClickListener(v -> shizuku.runCommandAsync("am force-stop " + qPkg + " && echo STOPPED", r -> {
            showResultToast(activity, ar, r, Strings.t(ar, "تم إيقاف التطبيق", "Force-stopped " + item.label));
            if (r.ok) {
                item.running = false;
                if (refreshList != null) refreshList.run();
                if (holder[0] != null) holder[0].dismiss();
            }
        }));
        body.addView(stopRow);

        // 2. Restrict Background Auto-Start
        LinearLayout bgIgnoreRow = UiKit.makeOptionRow(activity,
                Strings.t(ar, "منع التشغيل التلقائي في الخلفية", "Block Auto-Start / Background"),
                Strings.t(ar, "يمنع RUN_IN_BACKGROUND ويجعله خاملاً", "Sets AppOps RUN_IN_BACKGROUND & standby inactive"),
                false, UiKit.ACCENT_PURPLE);
        bgIgnoreRow.setOnClickListener(v -> {
            String cmd = "cmd appops set " + qPkg + " RUN_IN_BACKGROUND ignore; "
                    + "cmd appops set " + qPkg + " RUN_ANY_IN_BACKGROUND ignore; "
                    + "am set-inactive " + qPkg + " true; "
                    + "am force-stop " + qPkg + " && echo RESTRICTED";
            shizuku.runCommandAsync(cmd, r -> {
                showResultToast(activity, ar, r, Strings.t(ar, "تم منعه من العمل التلقائي بالخلفية", "Background restricted for " + item.label));
                if (r.ok) {
                    item.running = false;
                    if (refreshList != null) refreshList.run();
                    if (holder[0] != null) holder[0].dismiss();
                }
            });
        });
        body.addView(bgIgnoreRow);

        // 3. Allow Background
        LinearLayout bgAllowRow = UiKit.makeOptionRow(activity,
                Strings.t(ar, "السماح بالعمل في الخلفية", "Allow Background Execution"),
                Strings.t(ar, "إعادة صلاحية التشغيل التلقائي كالوضع الطبيعي", "Restores AppOps background allowance"),
                false, UiKit.ACCENT_GREEN);
        bgAllowRow.setOnClickListener(v -> {
            String cmd = "cmd appops set " + qPkg + " RUN_IN_BACKGROUND allow; "
                    + "cmd appops set " + qPkg + " RUN_ANY_IN_BACKGROUND allow && echo ALLOWED";
            shizuku.runCommandAsync(cmd, r -> {
                showResultToast(activity, ar, r, Strings.t(ar, "تمت إعادة السماح بالخلفية", "Allowed background for " + item.label));
                if (r.ok && holder[0] != null) holder[0].dismiss();
            });
        });
        body.addView(bgAllowRow);

        // 4. Freeze / Enable Toggle (with protection guard)
        if (!PROTECTED_PKGS.contains(item.pkg)) {
            boolean willDisable = item.enabled;
            LinearLayout toggleRow = UiKit.makeOptionRow(activity,
                    willDisable
                            ? Strings.t(ar, "تجميد / تعطيل التطبيق بالكامل", "Freeze / Disable App")
                            : Strings.t(ar, "إعادة تفعيل التطبيق", "Re-Enable App"),
                    willDisable
                            ? Strings.t(ar, "يختفي من الواجهة ولا يعمل نهائياً حتى تُعيد تفعيله", "Disables package completely until re-enabled")
                            : Strings.t(ar, "يُعيد التطبيق للعمل والظهور", "Re-enables disabled package"),
                    !item.enabled,
                    willDisable ? UiKit.ACCENT_DANGER : UiKit.ACCENT_GREEN);
            toggleRow.setOnClickListener(v -> {
                String cmd = (willDisable ? "pm disable-user --user 0 " : "pm enable ") + qPkg;
                shizuku.runCommandAsync(cmd, r -> {
                    showResultToast(activity, ar, r, willDisable
                            ? Strings.t(ar, "تم تجميد التطبيق", "App frozen")
                            : Strings.t(ar, "تم تفعيل التطبيق", "App re-enabled"));
                    if (r.ok) {
                        item.enabled = !willDisable;
                        if (willDisable) item.running = false;
                        if (refreshList != null) refreshList.run();
                        if (holder[0] != null) holder[0].dismiss();
                    }
                });
            });
            body.addView(toggleRow);
        }

        // 5. Extract APK to /storage/emulated/0/MSFVENOME/APKs/
        LinearLayout apkRow = UiKit.makeOptionRow(activity,
                Strings.t(ar, "استخراج ملف APK إلى مجلدك", "Extract APK to MSFVENOME/APKs"),
                "/storage/emulated/0/MSFVENOME/APKs/" + item.pkg + ".apk",
                false, UiKit.ACCENT_BLUE);
        apkRow.setOnClickListener(v -> {
            String dest = "/storage/emulated/0/MSFVENOME/APKs/" + item.pkg + ".apk";
            String cmd = "SRC=$(pm path " + qPkg + " | head -n 1 | sed 's/^package://'); "
                    + "mkdir -p /storage/emulated/0/MSFVENOME/APKs && cp \"$SRC\" "
                    + ShizukuHelper.shellQuote(dest) + " && ls -lh " + ShizukuHelper.shellQuote(dest);
            shizuku.runCommandAsync(cmd, r -> {
                showResultToast(activity, ar, r, Strings.t(ar, "تم حفظ الـ APK في MSFVENOME/APKs", "APK saved to MSFVENOME/APKs"));
                if (r.ok && holder[0] != null) holder[0].dismiss();
            });
        });
        body.addView(apkRow);

        // 6. Clear App Cache via Shizuku
        LinearLayout cacheRow = UiKit.makeOptionRow(activity,
                Strings.t(ar, "تنظيف كاش التطبيق (Clear Cache)", "Clear App Cache"),
                Strings.t(ar, "حذف الملفات المؤقتة لهذا التطبيق فقط بدون مسح بياناته", "Clears temporary cache without wiping login data"),
                false, UiKit.ACCENT_ORANGE);
        cacheRow.setOnClickListener(v -> {
            String cmd = "rm -rf /sdcard/Android/data/" + item.pkg + "/cache/* /data/user/0/" + item.pkg + "/cache/* 2>/dev/null; pm trim-caches 128M && echo CACHE_CLEARED";
            shizuku.runCommandAsync(cmd, r -> {
                showResultToast(activity, ar, r, Strings.t(ar, "تم تنظيف كاش " + item.label, "Cleared cache for " + item.label));
                if (r.ok && holder[0] != null) holder[0].dismiss();
            });
        });
        body.addView(cacheRow);

        // 7. Uninstall User App via Shizuku (--user 0)
        if (!item.isSystem && !PROTECTED_PKGS.contains(item.pkg)) {
            LinearLayout uninstRow = UiKit.makeOptionRow(activity,
                    Strings.t(ar, "إلغاء تثبيت التطبيق (Uninstall --user 0)", "Uninstall App (--user 0)"),
                    Strings.t(ar, "حذف التطبيق نهائياً من المستخدم الرئيسي عبر Shizuku", "Uninstalls package cleanly via Shizuku"),
                    false, UiKit.ACCENT_DANGER);
            uninstRow.setOnClickListener(v -> {
                new AlertDialog.Builder(activity)
                        .setTitle(item.label)
                        .setMessage(Strings.t(ar, "هل تريد حذف " + item.pkg + "؟", "Uninstall " + item.pkg + "?"))
                        .setPositiveButton(Strings.t(ar, "حذف", "Uninstall"), (dlg, w) -> {
                            shizuku.runCommandAsync("pm uninstall --user 0 " + qPkg, r -> {
                                showResultToast(activity, ar, r, Strings.t(ar, "تم حذف " + item.label, "Uninstalled " + item.label));
                                if (r.ok) {
                                    if (holder[0] != null) holder[0].dismiss();
                                }
                            });
                        })
                        .setNegativeButton(Strings.t(ar, "إلغاء", "Cancel"), null)
                        .show();
            });
            body.addView(uninstRow);
        }

        holder[0] = UiKit.showStyledModal(activity, item.label, item.pkg, body, Strings.t(ar, "رجوع", "Back"));
    }

    private static void showResultToast(Activity activity, boolean ar, ShizukuHelper.ExecResult r, String successMsg) {
        if (r.ok) {
            Toast.makeText(activity, successMsg, Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(activity,
                    Strings.t(ar, "يتطلب تشغيل Shizuku وصلاحيته:\n", "Requires authorized Shizuku:\n") + r.output,
                    Toast.LENGTH_LONG).show();
        }
    }
}
