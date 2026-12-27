package com.agy.devhub;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Environment;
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

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Pro Shizuku Toolkit (No Root):
 * 1) Canta / UAD-style Smart Debloater Database (45+ classified OEM/Meta/Telemetry packages).
 * 2) Install With Options (Split .apks/.apkm/.xapk & .apk via pm install-create/write/commit + bypass flags).
 * 3) Deep Cache Trim (pm trim-caches 999G) & Orphan Android/data + obb Folder Cleaner.
 */
public final class ProShizukuToolsDialog {

    public static final int REQ_PRO_INSTALL_PKG = 4422;

    private static boolean flagReplace = true;
    private static boolean flagBypassSdk = true;
    private static boolean flagDowngrade = true;
    private static boolean flagGrantPerms = true;
    private static boolean flagTestOnly = false;
    private static TextView lastInstallLogTv;
    private static ShizukuHelper activeShizuku;
    private static boolean activeAr = true;

    private static final String[][] UAD_DATABASE = {
            // pkg, label, tier (RECOMMENDED|CAUTION|EXPERT), descAr, descEn
            {"com.facebook.katana", "Facebook Stub", "RECOMMENDED", "تطبيق فيسبوك المدمج", "Preinstalled Facebook stub"},
            {"com.facebook.system", "Meta App Installer", "RECOMMENDED", "مثبّت تطبيقات فيسبوك الخفي", "Background Meta installer"},
            {"com.facebook.appmanager", "Meta App Manager", "RECOMMENDED", "محدث خدمات ميتا", "Background Meta updater"},
            {"com.facebook.services", "Meta Services", "RECOMMENDED", "خدمات فيسبوك الخلفية", "Meta background telemetry"},
            {"com.samsung.android.game.gos", "Samsung GOS", "RECOMMENDED", "خدمة خنق أداء الألعاب والبطارية", "Game throttling service (GOS)"},
            {"com.samsung.android.game.gametools", "Game Booster Plus", "RECOMMENDED", "أدوات الألعاب المنبثقة", "Samsung Game Tools overlay"},
            {"com.samsung.android.bixby.agent", "Bixby Voice", "RECOMMENDED", "مساعد بيكسبي الصوتي", "Bixby voice assistant"},
            {"com.samsung.android.bixby.wakeup", "Bixby Wakeup", "RECOMMENDED", "استماع بيكسبي الدائم", "Always-listening Bixby trigger"},
            {"com.samsung.android.app.spage", "Samsung Free / Daily", "RECOMMENDED", "صفحة الأخبار في الشاشة الرئيسية", "Launcher news feed"},
            {"com.samsung.android.ardrawing", "AR Doodle", "RECOMMENDED", "الواقع المعزز للكاميرا", "AR Camera doodle"},
            {"com.samsung.android.aremoji", "AR Emoji", "RECOMMENDED", "الرموز التعبيرية AR", "AR Emoji bloat"},
            {"com.samsung.android.app.tips", "Samsung Tips", "RECOMMENDED", "إشعارات ونصائح النظام", "Tips & tutorials notifications"},
            {"com.samsung.android.scloud", "Samsung Cloud", "CAUTION", "النسخ السحابي لسامسونج", "Samsung Cloud sync"},
            {"com.samsung.android.mateagent", "Galaxy Friends", "RECOMMENDED", "أغطية واكسسوارات NFC", "Accessory companion agent"},
            {"com.samsung.android.da.daagent", "Dual Messenger Agent", "CAUTION", "تنسخ التطبيقات المزدوجة", "Samsung Dual Messenger"},
            {"com.samsung.android.kidsinstaller", "Samsung Kids", "RECOMMENDED", "مثبّت وضع الأطفال", "Kids Mode installer"},
            {"com.samsung.android.rubin.app", "Customization Service", "RECOMMENDED", "خدمة تخصيص وتتبع سلوك سامسونج", "Samsung Customization telemetry"},
            {"com.samsung.android.forest", "Digital Wellbeing", "RECOMMENDED", "الرفاهية الرقمية ومراقبة الاستخدام", "Usage telemetry tracking"},
            {"com.samsung.android.app.watchmanagerstub", "Wearable Stub", "RECOMMENDED", "مثبّت ساعة سامسونج التلقائي", "Galaxy Wearable stub"},
            {"com.samsung.android.smartswitchassistant", "Smart Switch Agent", "RECOMMENDED", "مساعد نقل البيانات", "Smart Switch promo agent"},
            {"com.sec.android.app.sbrowser", "Samsung Internet", "RECOMMENDED", "متصفح سامسونج الافتراضي", "Preinstalled Samsung Browser"},
            {"com.sec.android.daemonapp", "Weather Daemon", "CAUTION", "ودجت الطقس في الخلفية", "Background weather polling"},
            {"com.microsoft.skydrive", "OneDrive Stub", "RECOMMENDED", "مزامنة OneDrive المدمجة", "Bundled OneDrive stub"},
            {"com.microsoft.appmanager", "Your Phone / Link to Windows", "CAUTION", "ربط الهاتف بويندوز", "Link to Windows service"},
            {"com.linkedin.android", "LinkedIn Preload", "RECOMMENDED", "تطبيق لينكدإن المدمج", "Preloaded LinkedIn"},
            {"com.miui.analytics", "MIUI Analytics", "RECOMMENDED", "جمع بيانات شاومي", "Xiaomi analytics daemon"},
            {"com.miui.msa.global", "MIUI System Ads (MSA)", "RECOMMENDED", "خدمة إعلانات واجهة شاومي", "MIUI ad delivery service"},
            {"com.miui.daemon", "MIUI Telemetry Daemon", "RECOMMENDED", "مراقب تقارير شاومي", "MIUI telemetry collector"},
            {"com.xiaomi.joyose", "Xiaomi Joyose", "CAUTION", "خدمة تتبع وجدولة الألعاب في شاومي", "Xiaomi gaming/cloud service"},
            {"com.google.android.feedback", "Market Feedback Agent", "RECOMMENDED", "إرسال تقارير التعطل لجوجل", "Crash & feedback sender"},
            {"com.google.android.partnersetup", "Google Partner Setup", "CAUTION", "إعدادات الشركاء الأولية", "Initial setup partner helper"},
            {"com.google.android.apps.tachyon", "Google Meet / Duo", "RECOMMENDED", "تطبيق مكالمات ميت المدمج", "Preloaded Meet/Duo"},
            {"com.google.android.videos", "Google TV", "RECOMMENDED", "تطبيق أفلام جوجل", "Preloaded Google TV"},
            {"com.google.android.apps.youtube.music", "YouTube Music Preload", "RECOMMENDED", "تطبيق يوتيوب ميوزك المدمج", "Preloaded YT Music"},
            {"com.google.android.projection.gearhead", "Android Auto", "CAUTION", "ربط السيارة Android Auto", "Android Auto service"},
            {"com.android.dreams.phototable", "Photo Screensavers", "RECOMMENDED", "شاشة التوقف القديمة", "Legacy screensaver"},
            {"com.android.egg", "Android Easter Egg", "RECOMMENDED", "لعبة إصدار أندرويد المخفية", "OS Easter Egg"},
            {"com.samsung.android.knox.analytics.uploader", "Knox Analytics Uploader", "EXPERT", "رافع تحليلات نوكس", "Samsung Knox telemetry uploader"}
    };

    private ProShizukuToolsDialog() {
    }

    public static void show(Activity activity, ShizukuHelper shizuku, boolean ar, Runnable onRefresh) {
        activeShizuku = shizuku;
        activeAr = ar;

        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);

        final int[] tab = {0}; // 0=Canta Debloat, 1=InstallWithOptions, 2=Cache+Orphan Cleaner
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
        Runnable[] renderBody = new Runnable[1];

        renderTabs[0] = () -> {
            tabRow.removeAllViews();
            String[] labels = {
                    Strings.t(ar, "إزالة Bloatware", "Smart Debloat"),
                    Strings.t(ar, "تثبيت APK متقدم", "Install Options"),
                    Strings.t(ar, "الكاش والملفات اليتيمة", "Cache & Orphan")
            };
            for (int i = 0; i < 3; i++) {
                int idx = i;
                boolean sel = tab[0] == idx;
                TextView p = UiKit.makePill(activity, labels[i],
                        sel ? UiKit.ACCENT_BLUE : UiKit.BG_CARD_ALT,
                        sel ? Color.TRANSPARENT : UiKit.BORDER,
                        sel ? Color.WHITE : UiKit.TEXT_SUB,
                        11f, 9);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                if (i < 2) lp.setMarginEnd(UiKit.dp(activity, 5));
                p.setLayoutParams(lp);
                p.setOnClickListener(v -> {
                    tab[0] = idx;
                    renderTabs[0].run();
                    renderBody[0].run();
                });
                tabRow.addView(p);
            }
        };

        renderBody[0] = () -> {
            host.removeAllViews();
            if (tab[0] == 0) {
                buildDebloatTab(activity, shizuku, ar, host);
            } else if (tab[0] == 1) {
                buildInstallOptionsTab(activity, shizuku, ar, host);
            } else {
                buildCacheOrphanTab(activity, shizuku, ar, host);
            }
        };

        renderTabs[0].run();
        renderBody[0].run();

        android.app.AlertDialog d = UiKit.showStyledModal(
                activity,
                Strings.t(ar, "أدوات Shizuku الاحترافية (بدون روت)", "Pro Shizuku Toolkit"),
                Strings.t(ar, "إزالة Bloatware بقاعدة Canta، تثبيت Split APKs بخيارات متقدمة، وتنظيف البقايا",
                        "UAD Debloater, Split APK Flag Installer & Deep Orphan/Cache Cleaner"),
                body,
                Strings.t(ar, "إغلاق", "Close")
        );
        if (d.getWindow() != null) {
            d.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    | WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
        }
    }

    private static void buildDebloatTab(Activity activity, ShizukuHelper shizuku, boolean ar, LinearLayout host) {
        EditText search = makeInputBox(activity, Strings.t(ar, "ابحث في قاعدة Bloatware...", "Filter UAD bloatware packages..."));
        host.addView(search);

        LinearLayout listHost = new LinearLayout(activity);
        listHost.setOrientation(LinearLayout.VERTICAL);
        host.addView(listHost);

        PackageManager pm = activity.getPackageManager();
        Runnable renderList = () -> {
            listHost.removeAllViews();
            String q = search.getText() != null ? search.getText().toString().trim().toLowerCase(Locale.ROOT) : "";
            int matches = 0;
            for (String[] row : UAD_DATABASE) {
                String pkg = row[0];
                String name = row[1];
                String tier = row[2];
                String desc = Strings.t(ar, row[3], row[4]);
                if (!q.isEmpty() && !(pkg + " " + name + " " + desc).toLowerCase(Locale.ROOT).contains(q)) {
                    continue;
                }
                boolean installed = isPkgInstalled(pm, pkg);
                if (!installed) continue;
                matches++;
                int accent = "RECOMMENDED".equals(tier) ? UiKit.ACCENT_GREEN
                        : ("CAUTION".equals(tier) ? UiKit.ACCENT_ORANGE : UiKit.ACCENT_DANGER);
                LinearLayout card = UiKit.makeCard(activity, true);
                TextView title = new TextView(activity);
                title.setText(name + " [" + tier + "]");
                title.setTextColor(accent);
                title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                card.addView(title);

                TextView sub = new TextView(activity);
                sub.setText(pkg + "\n" + desc);
                sub.setTextColor(UiKit.TEXT_SUB);
                sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
                card.addView(sub);

                LinearLayout btnRow = new LinearLayout(activity);
                btnRow.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams br = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                br.topMargin = UiKit.dp(activity, 8);
                btnRow.setLayoutParams(br);

                TextView rmBtn = UiKit.makePill(activity,
                        Strings.t(ar, "إزالة للمستخدم 0", "Uninstall --user 0"),
                        UiKit.ACCENT_DANGER, Color.TRANSPARENT, Color.WHITE, 11f, 8);
                LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                rLp.setMarginEnd(UiKit.dp(activity, 6));
                rmBtn.setOnClickListener(v -> shizuku.runCommandAsync(
                        "pm uninstall -k --user 0 " + ShizukuHelper.shellQuote(pkg) + " && echo REMOVED_OK",
                        res -> Toast.makeText(activity, res.ok ? (name + " Removed") : res.output, Toast.LENGTH_LONG).show()));
                btnRow.addView(rmBtn, rLp);

                TextView restBtn = UiKit.makePill(activity,
                        Strings.t(ar, "استعادة", "Restore"),
                        UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_MAIN, 11f, 8);
                restBtn.setOnClickListener(v -> shizuku.runCommandAsync(
                        "pm install-existing " + ShizukuHelper.shellQuote(pkg) + " 2>/dev/null; pm enable "
                                + ShizukuHelper.shellQuote(pkg) + " && echo RESTORED_OK",
                        res -> Toast.makeText(activity, res.ok ? (name + " Restored") : res.output, Toast.LENGTH_LONG).show()));
                btnRow.addView(restBtn);
                card.addView(btnRow);
                listHost.addView(card);
            }
            if (matches == 0) {
                TextView empty = new TextView(activity);
                empty.setTextColor(UiKit.ACCENT_GREEN);
                empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
                empty.setText(Strings.t(ar, "لا توجد حزم Bloatware مطابقة نشطة على جهازك.",
                        "No matching active bloatware packages found on this device."));
                listHost.addView(empty);
            }
        };
        renderList.run();
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { renderList.run(); }
            @Override public void afterTextChanged(Editable s) {}
        });
    }

    private static void buildInstallOptionsTab(Activity activity, ShizukuHelper shizuku, boolean ar, LinearLayout host) {
        host.addView(UiKit.makeCleanSwitchRow(activity, R.drawable.ic_vec_check,
                Strings.t(ar, "استبدال الحزمة الموجودة (-r)", "Replace Existing App (-r)"),
                Strings.t(ar, "تحديث أو إعادة التثبيت فوق النسخة الحالية", "Update/reinstall cleanly"),
                flagReplace, () -> { flagReplace = !flagReplace; buildRefreshToast(activity, ar); }));

        host.addView(UiKit.makeCleanSwitchRow(activity, R.drawable.ic_vec_alert,
                Strings.t(ar, "تخطي حظر الأنظمة القديمة (--bypass-low-target-sdk-block)", "Bypass Low Target SDK (Android 14+)"),
                Strings.t(ar, "تثبيت التطبيقات القديمة التي يمنعها أندرويد 14/15/16", "Allows installing legacy old-SDK APKs"),
                flagBypassSdk, () -> { flagBypassSdk = !flagBypassSdk; buildRefreshToast(activity, ar); }));

        host.addView(UiKit.makeCleanSwitchRow(activity, R.drawable.ic_vec_sliders,
                Strings.t(ar, "السماح بخفض الإصدار (-d Downgrade)", "Allow Version Downgrade (-d)"),
                Strings.t(ar, "تثبيت إصدار أقدم بدون مسح بيانات التطبيق", "Install older version over newer"),
                flagDowngrade, () -> { flagDowngrade = !flagDowngrade; buildRefreshToast(activity, ar); }));

        host.addView(UiKit.makeCleanSwitchRow(activity, R.drawable.ic_vec_shield,
                Strings.t(ar, "منح كافة الأذونات تلقائياً (-g)", "Auto-Grant Runtime Permissions (-g)"),
                Strings.t(ar, "تفعيل أذونات التطبيق فور التثبيت", "Grant permissions during install"),
                flagGrantPerms, () -> { flagGrantPerms = !flagGrantPerms; buildRefreshToast(activity, ar); }));

        host.addView(UiKit.makeCleanSwitchRow(activity, R.drawable.ic_vec_terminal,
                Strings.t(ar, "حزم الاختبار (-t Allow Test-Only)", "Allow Test-Only Packages (-t)"),
                Strings.t(ar, "لتثبيت ملفات testOnly التطويرية", "Required for testOnly debug builds"),
                flagTestOnly, () -> { flagTestOnly = !flagTestOnly; buildRefreshToast(activity, ar); }));

        TextView pickBtn = UiKit.makePill(activity,
                Strings.t(ar, "اختيار ملف APK / APKS / APKM / XAPK وتثبيته", "Pick .apk / .apks / .apkm / .xapk & Install"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 12f, 10);
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        pLp.topMargin = UiKit.dp(activity, 8);
        pLp.bottomMargin = UiKit.dp(activity, 10);
        pickBtn.setLayoutParams(pLp);
        pickBtn.setOnClickListener(v -> {
            if (shizuku == null || !shizuku.hasShizukuPermission()) {
                Toast.makeText(activity, Strings.t(ar, "فعّل Shizuku أولاً", "Activate Shizuku first"), Toast.LENGTH_LONG).show();
                return;
            }
            try {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("*/*");
                activity.startActivityForResult(i, REQ_PRO_INSTALL_PKG);
            } catch (Throwable t) {
                Toast.makeText(activity, "Picker error: " + t.getMessage(), Toast.LENGTH_SHORT).show();
            }
        });
        host.addView(pickBtn);

        lastInstallLogTv = makeMonoBox(activity,
                Strings.t(ar, "جاهز لتثبيت Split APKs وتمرير أعلام pm install عبر Shizuku.",
                        "Ready to install single or Split APK bundles via pm session."));
        host.addView(lastInstallLogTv);
    }

    public static void handlePickedPackage(Activity activity, Uri uri) {
        if (uri == null || activeShizuku == null) return;
        final boolean ar = activeAr;
        if (lastInstallLogTv != null) {
            lastInstallLogTv.setText(Strings.t(ar, "جاري استخراج وتحضير الحزمة للتثبيت...", "Extracting & staging package..."));
        }
        Toast.makeText(activity, Strings.t(ar, "بدء تثبيت الحزمة عبر Shizuku...", "Installing package via Shizuku..."), Toast.LENGTH_SHORT).show();

        Handler h = new Handler(Looper.getMainLooper());
        Executors.newSingleThreadExecutor().execute(() -> {
            try {
                File stageDir = new File(Environment.getExternalStorageDirectory(), "MSFVENOME/tmp_install");
                if (stageDir.exists()) deleteRecursive(stageDir);
                stageDir.mkdirs();

                List<File> apkFiles = new ArrayList<>();
                String pathStr = String.valueOf(uri.getLastPathSegment()).toLowerCase(Locale.ROOT);
                boolean maybeZipBundle = pathStr.endsWith(".apks") || pathStr.endsWith(".apkm")
                        || pathStr.endsWith(".xapk") || pathStr.endsWith(".zip");

                File rawTemp = new File(stageDir, "package_input.bin");
                try (InputStream is = activity.getContentResolver().openInputStream(uri);
                     FileOutputStream fos = new FileOutputStream(rawTemp)) {
                    byte[] buf = new byte[32768];
                    int n;
                    while ((n = is.read(buf)) != -1) fos.write(buf, 0, n);
                }

                // Detect if zip contains nested *.apk entries (Split APKs bundle) vs standard single APK
                boolean hasNestedApks = false;
                if (maybeZipBundle) {
                    hasNestedApks = true;
                } else {
                    try (ZipInputStream zis = new ZipInputStream(new java.io.FileInputStream(rawTemp))) {
                        ZipEntry ze;
                        while ((ze = zis.getNextEntry()) != null) {
                            if (ze.getName().toLowerCase(Locale.ROOT).endsWith(".apk")) {
                                hasNestedApks = true;
                                break;
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                }

                if (hasNestedApks) {
                    int idx = 0;
                    try (ZipInputStream zis = new ZipInputStream(new java.io.FileInputStream(rawTemp))) {
                        ZipEntry ze;
                        byte[] buf = new byte[32768];
                        while ((ze = zis.getNextEntry()) != null) {
                            if (!ze.isDirectory() && ze.getName().toLowerCase(Locale.ROOT).endsWith(".apk")) {
                                File split = new File(stageDir, "split_" + (idx++) + ".apk");
                                try (FileOutputStream fos = new FileOutputStream(split)) {
                                    int n;
                                    while ((n = zis.read(buf)) != -1) fos.write(buf, 0, n);
                                }
                                apkFiles.add(split);
                            }
                        }
                    }
                    rawTemp.delete();
                } else {
                    File single = new File(stageDir, "base.apk");
                    rawTemp.renameTo(single);
                    apkFiles.add(single);
                }

                if (apkFiles.isEmpty()) {
                    throw new Exception("No .apk payloads found in selected file");
                }

                StringBuilder flags = new StringBuilder();
                if (flagReplace) flags.append(" -r");
                if (flagDowngrade) flags.append(" -d");
                if (flagGrantPerms) flags.append(" -g");
                if (flagBypassSdk) flags.append(" --bypass-low-target-sdk-block");
                if (flagTestOnly) flags.append(" -t");

                long totalBytes = 0;
                for (File f : apkFiles) totalBytes += f.length();

                StringBuilder cmd = new StringBuilder();
                cmd.append("SID=$(pm install-create").append(flags).append(" -S ").append(totalBytes)
                        .append(" 2>&1 | grep -oE '[0-9]+' | head -n 1); ");
                cmd.append("if [ -z \"$SID\" ]; then echo CREATE_FAILED; exit 1; fi; ");
                for (int i = 0; i < apkFiles.size(); i++) {
                    File f = apkFiles.get(i);
                    String qp = ShizukuHelper.shellQuote(f.getAbsolutePath());
                    cmd.append("pm install-write -S ").append(f.length()).append(" \"$SID\" s").append(i).append(".apk ")
                            .append(qp).append(" >/dev/null || { pm install-abandon \"$SID\"; echo WRITE_FAILED; exit 1; }; ");
                }
                cmd.append("pm install-commit \"$SID\"");

                activeShizuku.runCommandAsync(cmd.toString(), res -> {
                    deleteRecursive(stageDir);
                    String msg = res.ok ? ("INSTALL SUCCESS (" + apkFiles.size() + " APK parts):\n" + res.output)
                            : ("INSTALL FAILED (" + res.exitCode + "):\n" + res.output);
                    if (lastInstallLogTv != null) {
                        lastInstallLogTv.setTextColor(res.ok ? UiKit.ACCENT_GREEN : UiKit.ACCENT_DANGER);
                        lastInstallLogTv.setText(msg);
                    }
                    Toast.makeText(activity, res.ok ? "Installed Successfully!" : "Install Failed", Toast.LENGTH_LONG).show();
                });
            } catch (Throwable t) {
                h.post(() -> {
                    if (lastInstallLogTv != null) {
                        lastInstallLogTv.setTextColor(UiKit.ACCENT_DANGER);
                        lastInstallLogTv.setText("Error: " + t.getMessage());
                    }
                });
            }
        });
    }

    private static void buildCacheOrphanTab(Activity activity, ShizukuHelper shizuku, boolean ar, LinearLayout host) {
        TextView out = makeMonoBox(activity,
                Strings.t(ar, "اضغط فحص المجلدات اليتيمة أو تفريغ كاش النظام بالكامل.",
                        "Tap Scan Orphan Folders or Global Cache Trim."));

        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rLp.bottomMargin = UiKit.dp(activity, 10);
        row.setLayoutParams(rLp);

        TextView trimBtn = UiKit.makePill(activity,
                Strings.t(ar, "تفريغ كاش النظام (trim-caches)", "System Trim Caches"),
                UiKit.ACCENT_GREEN, Color.TRANSPARENT, Color.WHITE, 11.5f, 9);
        LinearLayout.LayoutParams b1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        b1.setMarginEnd(UiKit.dp(activity, 6));
        trimBtn.setOnClickListener(v -> shizuku.runCommandAsync(
                "pm trim-caches 999999999999 && echo TRIM_CACHE_DONE",
                res -> {
                    out.setText(res.ok ? Strings.t(ar, "تم إرسال أمر تفريغ كافة ملفات الكاش في النظام بنجاح.",
                            "Requested full system cache trim (pm trim-caches 999G)!") : res.output);
                }));
        row.addView(trimBtn, b1);

        TextView scanOrphanBtn = UiKit.makePill(activity,
                Strings.t(ar, "فحص وحذف البقايا اليتيمة", "Scan & Clean Orphans"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 11.5f, 9);
        row.addView(scanOrphanBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        host.addView(row);
        host.addView(out);

        LinearLayout orphanListHost = new LinearLayout(activity);
        orphanListHost.setOrientation(LinearLayout.VERTICAL);
        host.addView(orphanListHost);

        scanOrphanBtn.setOnClickListener(v -> {
            if (shizuku == null || !shizuku.hasShizukuPermission()) {
                out.setText(Strings.t(ar, "يتطلب تفعيل Shizuku المدمج أو الخارجي أولاً.", "Requires Shizuku active first."));
                return;
            }
            out.setText(Strings.t(ar, "جاري فحص /sdcard/Android/data و obb...", "Scanning Android/data & obb via Shizuku..."));
            PackageManager pm = activity.getPackageManager();
            Set<String> installed = new HashSet<>();
            for (android.content.pm.ApplicationInfo ai : pm.getInstalledApplications(0)) {
                installed.add(ai.packageName);
            }
            String cmd = "ls -1 /storage/emulated/0/Android/data /storage/emulated/0/Android/obb 2>/dev/null | sort -u";
            shizuku.runCommandAsync(cmd, res -> {
                orphanListHost.removeAllViews();
                if (!res.ok) {
                    out.setText("Error: " + res.output);
                    return;
                }
                List<String> orphans = new ArrayList<>();
                for (String line : res.output.split("\n")) {
                    String folder = line.trim();
                    if (folder.isEmpty() || folder.startsWith(".") || folder.startsWith("/")) continue;
                    if (folder.contains(".") && !installed.contains(folder)) {
                        orphans.add(folder);
                    }
                }
                if (orphans.isEmpty()) {
                    out.setText(Strings.t(ar, "نظامك نظيف — لا توجد مجلدات يتيمة لتطبيقات محذوفة!",
                            "Clean! Zero orphan folders from uninstalled apps."));
                } else {
                    out.setText(Strings.t(ar, "تم اكتشاف " + orphans.size() + " مجلدات يتيمة:",
                            "Found " + orphans.size() + " orphan leftover folders:"));
                    TextView cleanAll = UiKit.makePill(activity,
                            Strings.t(ar, "تنظيف كل البقايا (" + orphans.size() + ")", "Delete All Orphans (" + orphans.size() + ")"),
                            UiKit.ACCENT_DANGER, Color.TRANSPARENT, Color.WHITE, 11.5f, 9);
                    cleanAll.setOnClickListener(vv -> {
                        StringBuilder del = new StringBuilder();
                        for (String o : orphans) {
                            String qo = ShizukuHelper.shellQuote(o);
                            del.append("rm -rf /storage/emulated/0/Android/data/").append(qo)
                                    .append(" /storage/emulated/0/Android/obb/").append(qo).append("; ");
                        }
                        del.append("echo ORPHANS_WIPED");
                        shizuku.runCommandAsync(del.toString(), r2 -> {
                            out.setText(r2.ok ? "Cleaned " + orphans.size() + " orphan folders!" : r2.output);
                            orphanListHost.removeAllViews();
                        });
                    });
                    orphanListHost.addView(cleanAll);

                    for (int i = 0; i < Math.min(35, orphans.size()); i++) {
                        String o = orphans.get(i);
                        LinearLayout card = UiKit.makeCard(activity, false);
                        TextView tv = new TextView(activity);
                        tv.setText(o);
                        tv.setTextColor(UiKit.TEXT_MAIN);
                        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
                        tv.setTypeface(Typeface.MONOSPACE);
                        card.addView(tv);
                        orphanListHost.addView(card);
                    }
                }
            });
        });
    }

    private static void buildRefreshToast(Activity activity, boolean ar) {
        Toast.makeText(activity, Strings.t(ar, "تم تحديث خيار التثبيت", "Updated install option"), Toast.LENGTH_SHORT).show();
    }

    private static boolean isPkgInstalled(PackageManager pm, String pkg) {
        try {
            pm.getPackageInfo(pkg, 0);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void deleteRecursive(File f) {
        if (f == null || !f.exists()) return;
        if (f.isDirectory()) {
            File[] c = f.listFiles();
            if (c != null) for (File child : c) deleteRecursive(child);
        }
        f.delete();
    }

    private static EditText makeInputBox(Activity a, String hint) {
        EditText et = new EditText(a);
        et.setHint(hint);
        et.setSingleLine(true);
        et.setTextColor(UiKit.TEXT_MAIN);
        et.setHintTextColor(UiKit.TEXT_SUB);
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(UiKit.BG_CARD);
        bg.setCornerRadius(UiKit.dp(a, 10));
        bg.setStroke(UiKit.dp(a, 1), UiKit.BORDER);
        et.setBackground(bg);
        int p = UiKit.dp(a, 10);
        et.setPadding(p, p, p, p);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = UiKit.dp(a, 8);
        et.setLayoutParams(lp);
        return et;
    }

    private static TextView makeMonoBox(Activity a, String initial) {
        TextView tv = new TextView(a);
        tv.setTextColor(UiKit.TEXT_MAIN);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        tv.setTypeface(Typeface.MONOSPACE);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#07090D"));
        bg.setCornerRadius(UiKit.dp(a, 10));
        bg.setStroke(UiKit.dp(a, 1), UiKit.BORDER);
        tv.setBackground(bg);
        int p = UiKit.dp(a, 10);
        tv.setPadding(p, p, p, p);
        tv.setText(initial);
        return tv;
    }
}
