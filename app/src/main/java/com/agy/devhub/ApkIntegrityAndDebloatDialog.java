package com.agy.devhub;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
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

import org.json.JSONArray;

import java.io.File;
import java.io.FileInputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executors;

/**
 * Engineering Module:
 * 1) APK Signature SHA-256 & File Integrity Verifier.
 * 2) Safe System Debloat with JSON Snapshot Restore.
 */
public final class ApkIntegrityAndDebloatDialog {

    private static final String PREF_DEBLOAT = "devhub_debloat";
    private static final String KEY_SNAPSHOT = "disabled_snapshot_json";

    private static final List<String[]> BLOAT_CANDIDATES = Arrays.asList(
            new String[]{"com.facebook.katana", "Facebook (User/Stub)"},
            new String[]{"com.facebook.system", "Facebook App Installer"},
            new String[]{"com.facebook.appmanager", "Facebook App Manager"},
            new String[]{"com.facebook.services", "Facebook Services"},
            new String[]{"com.samsung.android.bixby.agent", "Samsung Bixby Voice"},
            new String[]{"com.samsung.android.app.spage", "Samsung Free / Daily"},
            new String[]{"com.samsung.android.game.gos", "Samsung Game Optimizing Service (GOS)"},
            new String[]{"com.samsung.android.ardrawing", "AR Doodle"},
            new String[]{"com.samsung.android.aremoji", "AR Emoji"},
            new String[]{"com.miui.analytics", "MIUI Analytics"},
            new String[]{"com.miui.msa.global", "MIUI System Ads (MSA)"},
            new String[]{"com.google.android.feedback", "Market Feedback Agent"},
            new String[]{"com.google.android.partnersetup", "Google Partner Setup"}
    );

    private ApkIntegrityAndDebloatDialog() {
    }

    public static void show(Activity activity, ShizukuHelper shizuku, boolean ar) {
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);

        final int[] activeTab = {0}; // 0 = SHA-256 Verifier, 1 = Debloat Snapshot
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
                    Strings.t(ar, "فحص التوقيع (SHA-256)", "Signature & SHA-256"),
                    Strings.t(ar, "تنظيف النظام + لقطة استرجاع", "Debloat & Snapshot")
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
                buildIntegrityView(activity, ar, contentHost);
            } else {
                buildDebloatView(activity, shizuku, ar, contentHost);
            }
        };

        renderTabs[0].run();
        renderBody[0].run();

        AlertDialog d = UiKit.showStyledModal(
                activity,
                Strings.t(ar, "التحقق من التطبيقات وتنظيف النظام", "APK Integrity & Safe Debloat"),
                Strings.t(ar, "بصمة الشهادة SHA-256 وتعطيل التتبع مع إمكانية الاسترجاع", "Certificate SHA-256 hashes & reversible bloat freeze"),
                body,
                Strings.t(ar, "إغلاق", "Close")
        );
        if (d.getWindow() != null) {
            d.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
        }
    }

    private static void buildIntegrityView(Activity activity, boolean ar, LinearLayout host) {
        EditText search = new EditText(activity);
        search.setHint(Strings.t(ar, "بحث باسم التطبيق أو الحزمة...", "Search app name or package..."));
        search.setSingleLine(true);
        search.setTextColor(UiKit.TEXT_MAIN);
        search.setHintTextColor(UiKit.TEXT_SUB);
        search.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(UiKit.BG_CARD);
        bg.setCornerRadius(UiKit.dp(activity, 10));
        bg.setStroke(UiKit.dp(activity, 1), UiKit.BORDER);
        search.setBackground(bg);
        int p = UiKit.dp(activity, 10);
        search.setPadding(p, p, p, p);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = UiKit.dp(activity, 8);
        search.setLayoutParams(lp);
        host.addView(search);

        LinearLayout listHost = new LinearLayout(activity);
        listHost.setOrientation(LinearLayout.VERTICAL);
        host.addView(listHost);

        List<String[]> apps = new ArrayList<>();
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
                row.setOnClickListener(v -> showPackageDigestModal(activity, ar, a[0], a[1]));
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

    @SuppressWarnings("deprecation")
    private static void showPackageDigestModal(Activity activity, boolean ar, String pkg, String label) {
        TextView tv = new TextView(activity);
        tv.setTextColor(UiKit.TEXT_MAIN);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setLineSpacing(UiKit.dp(activity, 4), 1f);
        tv.setText("Computing SHA-256...");

        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);
        body.addView(tv);

        TextView copyBtn = UiKit.makePill(activity, Strings.t(ar, "نسخ التقرير", "Copy Report"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 12f, 10);
        LinearLayout.LayoutParams cpLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cpLp.topMargin = UiKit.dp(activity, 10);
        copyBtn.setLayoutParams(cpLp);
        copyBtn.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText(pkg, tv.getText()));
            Toast.makeText(activity, Strings.t(ar, "تم النسخ", "Copied"), Toast.LENGTH_SHORT).show();
        });
        body.addView(copyBtn);

        Handler h = new Handler(Looper.getMainLooper());
        Executors.newSingleThreadExecutor().execute(() -> {
            StringBuilder sb = new StringBuilder();
            try {
                PackageManager pm = activity.getPackageManager();
                int flags = Build.VERSION.SDK_INT >= 28
                        ? PackageManager.GET_SIGNING_CERTIFICATES
                        : PackageManager.GET_SIGNATURES;
                PackageInfo pi = pm.getPackageInfo(pkg, flags);
                sb.append("Package: ").append(pkg).append("\n");
                sb.append("Version: ").append(pi.versionName).append(" (").append(
                        Build.VERSION.SDK_INT >= 28 ? pi.getLongVersionCode() : pi.versionCode).append(")\n");
                if (pi.applicationInfo != null) {
                    sb.append("Target SDK: ").append(pi.applicationInfo.targetSdkVersion).append("\n");
                    sb.append("UID: ").append(pi.applicationInfo.uid).append("\n");
                }
                if (Build.VERSION.SDK_INT >= 30) {
                    try {
                        String inst = pm.getInstallSourceInfo(pkg).getInstallingPackageName();
                        sb.append("Installer: ").append(inst != null ? inst : "sideload/system").append("\n");
                    } catch (Throwable ignored) {
                    }
                }

                Signature[] sigs = null;
                if (Build.VERSION.SDK_INT >= 28 && pi.signingInfo != null) {
                    sigs = pi.signingInfo.hasMultipleSigners()
                            ? pi.signingInfo.getApkContentsSigners()
                            : pi.signingInfo.getSigningCertificateHistory();
                } else {
                    sigs = pi.signatures;
                }
                if (sigs != null && sigs.length > 0) {
                    byte[] certBytes = sigs[0].toByteArray();
                    sb.append("\nCert SHA-256:\n").append(digestBytes(certBytes, "SHA-256")).append("\n");
                    sb.append("\nCert SHA-1:\n").append(digestBytes(certBytes, "SHA-1")).append("\n");
                }

                if (pi.applicationInfo != null && pi.applicationInfo.sourceDir != null) {
                    File apkFile = new File(pi.applicationInfo.sourceDir);
                    if (apkFile.exists() && apkFile.canRead()) {
                        sb.append("\nAPK Size: ").append(String.format(Locale.US, "%.2f MB", apkFile.length() / (1024.0 * 1024.0))).append("\n");
                        sb.append("APK SHA-256:\n").append(digestFile(apkFile, "SHA-256"));
                    }
                }
            } catch (Throwable t) {
                sb.append("Error: ").append(t.getMessage());
            }
            String out = sb.toString();
            h.post(() -> tv.setText(out));
        });

        UiKit.showStyledModal(activity, label, pkg, body, Strings.t(ar, "رجوع", "Back"));
    }

    private static void buildDebloatView(
            Activity activity, ShizukuHelper shizuku, boolean ar, LinearLayout host
    ) {
        TextView restoreBtn = UiKit.makePill(activity,
                Strings.t(ar, "استعادة الحزم المعطّلة من آخر لقطة (Snapshot Restore)", "Restore All Packages from Snapshot"),
                UiKit.BG_CARD_ALT, UiKit.ACCENT_BLUE, UiKit.TEXT_MAIN, 12f, 10);
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rLp.bottomMargin = UiKit.dp(activity, 10);
        restoreBtn.setLayoutParams(rLp);
        host.addView(restoreBtn);

        LinearLayout listHost = new LinearLayout(activity);
        listHost.setOrientation(LinearLayout.VERTICAL);
        host.addView(listHost);

        Runnable[] rebuild = new Runnable[1];
        rebuild[0] = () -> {
            listHost.removeAllViews();
            PackageManager pm = activity.getPackageManager();
            int foundCount = 0;
            for (String[] cand : BLOAT_CANDIDATES) {
                String pkg = cand[0];
                String name = cand[1];
                try {
                    ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
                    foundCount++;
                    boolean enabled = ai.enabled;
                    LinearLayout row = UiKit.makeOptionRow(
                            activity,
                            name,
                            pkg + "  •  " + (enabled ? Strings.t(ar, "مفعّل", "Enabled") : Strings.t(ar, "معطّل/مجمّد", "Disabled")),
                            !enabled,
                            !enabled ? UiKit.ACCENT_GREEN : UiKit.ACCENT_BLUE
                    );
                    row.setOnClickListener(v -> {
                        String qPkg = ShizukuHelper.shellQuote(pkg);
                        String cmd = (enabled ? "pm disable-user --user 0 " : "pm enable ") + qPkg;
                        shizuku.runCommandAsync(cmd, res -> {
                            if (res.ok) {
                                if (enabled) saveToSnapshot(activity, pkg);
                                Toast.makeText(activity,
                                        enabled ? ("Disabled " + pkg) : ("Enabled " + pkg),
                                        Toast.LENGTH_SHORT).show();
                                rebuild[0].run();
                            } else {
                                Toast.makeText(activity, Strings.t(ar, "يتطلب Shizuku: ", "Requires Shizuku: ") + res.output, Toast.LENGTH_LONG).show();
                            }
                        });
                    });
                    listHost.addView(row);
                } catch (PackageManager.NameNotFoundException ignored) {
                }
            }
            if (foundCount == 0) {
                TextView clean = new TextView(activity);
                clean.setTextColor(UiKit.TEXT_SUB);
                clean.setText(Strings.t(ar, "جهازك نظيف من حزم التتبع الشائعة المحددة.", "None of the listed bloat/telemetry stubs were found."));
                listHost.addView(clean);
            }
        };

        restoreBtn.setOnClickListener(v -> {
            List<String> snap = loadSnapshot(activity);
            if (snap.isEmpty()) {
                Toast.makeText(activity, Strings.t(ar, "لا توجد حزم محفوظة في اللقطة", "Snapshot is empty"), Toast.LENGTH_SHORT).show();
                return;
            }
            StringBuilder cmd = new StringBuilder();
            for (String p : snap) {
                cmd.append("pm enable ").append(ShizukuHelper.shellQuote(p)).append("; ");
            }
            shizuku.runCommandAsync(cmd.toString(), res -> {
                if (res.ok) {
                    activity.getSharedPreferences(PREF_DEBLOAT, Context.MODE_PRIVATE).edit().remove(KEY_SNAPSHOT).apply();
                    Toast.makeText(activity, Strings.t(ar, "تمت استعادة " + snap.size() + " حزم", "Restored " + snap.size() + " packages"), Toast.LENGTH_LONG).show();
                    rebuild[0].run();
                } else {
                    Toast.makeText(activity, res.output, Toast.LENGTH_LONG).show();
                }
            });
        });

        rebuild[0].run();
    }

    private static void saveToSnapshot(Context ctx, String pkg) {
        List<String> list = loadSnapshot(ctx);
        if (!list.contains(pkg)) list.add(pkg);
        JSONArray arr = new JSONArray(list);
        ctx.getSharedPreferences(PREF_DEBLOAT, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_SNAPSHOT, arr.toString())
                .apply();
    }

    private static List<String> loadSnapshot(Context ctx) {
        List<String> list = new ArrayList<>();
        SharedPreferences sp = ctx.getSharedPreferences(PREF_DEBLOAT, Context.MODE_PRIVATE);
        try {
            JSONArray arr = new JSONArray(sp.getString(KEY_SNAPSHOT, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                String p = arr.optString(i, "");
                if (!p.isEmpty()) list.add(p);
            }
        } catch (Throwable ignored) {
        }
        return list;
    }

    private static String digestBytes(byte[] data, String alg) throws Exception {
        MessageDigest md = MessageDigest.getInstance(alg);
        return toColonedHex(md.digest(data));
    }

    private static String digestFile(File file, String alg) throws Exception {
        MessageDigest md = MessageDigest.getInstance(alg);
        try (FileInputStream fis = new FileInputStream(file)) {
            byte[] buf = new byte[16384];
            int r;
            while ((r = fis.read(buf)) != -1) {
                md.update(buf, 0, r);
            }
        }
        return toHex(md.digest());
    }

    private static String toColonedHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < bytes.length; i++) {
            if (i > 0) sb.append(':');
            sb.append(String.format(Locale.US, "%02X", bytes[i]));
        }
        return sb.toString();
    }

    private static String toHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) {
            sb.append(String.format(Locale.US, "%02x", b));
        }
        return sb.toString();
    }
}
