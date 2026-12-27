package com.agy.devhub;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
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

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Offline Exodus-Style APK Tracker SDK & Manifest Security Scanner:
 * - Scans classes*.dex inside installed APKs for 40+ Tracker/Analytics/Ad SDK bytecode patterns.
 * - Inspects AndroidManifest flags (debuggable, allowBackup, cleartext) & exported attack surface.
 * - Computes Privacy Risk Score & integrates 1-tap MalwareBazaar SHA-256 lookup.
 */
public final class ApkSecurityScannerDialog {

    private static final String[][] TRACKER_SIGS = {
            {"Facebook / Meta AppEvents", "com/facebook/appevents"},
            {"Facebook Login / Graph SDK", "com/facebook/GraphRequest"},
            {"Meta Audience Network", "com/facebook/ads/"},
            {"Google Firebase Analytics", "com/google/firebase/analytics/"},
            {"Google AdMob / DoubleClick", "com/google/android/gms/ads/"},
            {"Google Crashlytics", "com/google/firebase/crashlytics/"},
            {"Google TagManager", "com/google/android/gms/tagmanager/"},
            {"AppsFlyer Attribution", "com/appsflyer/"},
            {"Adjust SDK", "com/adjust/sdk/"},
            {"Branch.io Deep Links", "io/branch/"},
            {"AppLovin MAX", "com/applovin/"},
            {"Unity3D Ads", "com/unity3d/ads/"},
            {"IronSource Ads", "com/ironsource/"},
            {"ByteDance / Pangle Ads", "com/bytedance/sdk/openadsdk"},
            {"TikTok Business SDK", "com/tiktok/"},
            {"Tencent Bugly", "com/tencent/bugly/"},
            {"Yandex AppMetrica", "com/yandex/metrica/"},
            {"AppMetrica SDK", "io/appmetrica/analytics/"},
            {"Amplitude Analytics", "com/amplitude/"},
            {"Mixpanel Analytics", "com/mixpanel/"},
            {"Segment Analytics", "com/segment/analytics/"},
            {"Sentry Telemetry", "io/sentry/"},
            {"OneSignal Push Tracker", "com/onesignal/"},
            {"Braze / Appboy Marketing", "com/braze/"},
            {"CleverTap", "com/clevertap/"},
            {"MoEngage", "com/moengage/"},
            {"Kochava Attribution", "com/kochava/"},
            {"Singular Attribution", "com/singular/sdk/"},
            {"InMobi Ads", "com/inmobi/"},
            {"Chartboost Ads", "com/chartboost/"},
            {"Vungle / Liftoff Ads", "com/vungle/"},
            {"Flurry Analytics", "com/flurry/android/"},
            {"Datadog Mobile RUM", "com/datadog/android/"},
            {"Bugsnag Crash Reporter", "com/bugsnag/android/"},
            {"UrbanAirship / Airship", "com/urbanairship/"},
            {"Huawei HMS Analytics", "com/huawei/hms/analytics/"},
            {"Xiaomi MiPush", "com/xiaomi/mipush/"},
            {"Mintegral / Mobvista Ads", "com/mbridge/msdk/"},
            {"Start.io / StartApp Ads", "com/startapp/sdk/"},
            {"Batch Push Analytics", "com/batch/android/"},
            {"Microsoft AppCenter", "com/microsoft/appcenter/"},
            {"Countly Analytics", "ly/count/android/"}
    };

    private static final class ScanResult {
        final String sha256;
        final List<String> trackers = new ArrayList<>();
        final List<String> warnings = new ArrayList<>();
        int exportedTotal = 0;
        int riskScore = 0;

        ScanResult(String sha256) {
            this.sha256 = sha256;
        }
    }

    private ApkSecurityScannerDialog() {
    }

    public static void show(Activity activity, boolean ar) {
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);

        EditText search = new EditText(activity);
        search.setHint(Strings.t(ar, "ابحث عن تطبيق لفحص التراكرز والثغرات...", "Search installed app to scan APK & DEX..."));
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
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sLp.bottomMargin = UiKit.dp(activity, 8);
        body.addView(search, sLp);

        LinearLayout listHost = new LinearLayout(activity);
        listHost.setOrientation(LinearLayout.VERTICAL);
        body.addView(listHost);

        PackageManager pm = activity.getPackageManager();
        List<ApplicationInfo> allApps = new ArrayList<>();
        for (ApplicationInfo ai : pm.getInstalledApplications(0)) {
            if ((ai.flags & ApplicationInfo.FLAG_SYSTEM) == 0) {
                allApps.add(ai);
            }
        }
        Collections.sort(allApps, (a, b) -> a.loadLabel(pm).toString()
                .compareToIgnoreCase(b.loadLabel(pm).toString()));

        Runnable[] render = new Runnable[1];
        render[0] = () -> {
            listHost.removeAllViews();
            String q = search.getText() != null ? search.getText().toString().trim().toLowerCase(Locale.ROOT) : "";
            int count = 0;
            for (ApplicationInfo ai : allApps) {
                String label = ai.loadLabel(pm).toString();
                if (!q.isEmpty() && !label.toLowerCase(Locale.ROOT).contains(q)
                        && !ai.packageName.toLowerCase(Locale.ROOT).contains(q)) {
                    continue;
                }
                count++;
                if (count > 50) break;
                LinearLayout row = UiKit.makeOptionRow(activity, label, ai.packageName, false, UiKit.ACCENT_BLUE);
                row.setOnClickListener(v -> scanAndShowReport(activity, pm, ai, label, ar));
                listHost.addView(row);
            }
        };

        render[0].run();
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { render[0].run(); }
            @Override public void afterTextChanged(Editable s) {}
        });

        android.app.AlertDialog d = UiKit.showStyledModal(
                activity,
                Strings.t(ar, "ماسح متتبعات وبيانات الـ APK (Exodus Offline)", "Offline APK Tracker & Manifest Scanner"),
                Strings.t(ar, "تحليل ملفات classes.dex والمكونات المكشوفة دون اتصال بالإنترنت",
                        "Inspect embedded SDK trackers, exported attack surface & binary manifest flags"),
                body,
                Strings.t(ar, "إغلاق", "Close")
        );
        if (d.getWindow() != null) {
            d.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    | WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
        }
    }

    private static void scanAndShowReport(
            Activity activity, PackageManager pm, ApplicationInfo ai, String label, boolean ar
    ) {
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);

        TextView out = new TextView(activity);
        out.setTextColor(UiKit.TEXT_MAIN);
        out.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        out.setTypeface(Typeface.MONOSPACE);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#07090D"));
        bg.setCornerRadius(UiKit.dp(activity, 10));
        bg.setStroke(UiKit.dp(activity, 1), UiKit.BORDER);
        out.setBackground(bg);
        int p = UiKit.dp(activity, 10);
        out.setPadding(p, p, p, p);
        out.setText(Strings.t(ar, "جاري فحص classes.dex و AndroidManifest.xml...", "Scanning DEX bytecode & Manifest..."));
        body.addView(out);

        LinearLayout btns = new LinearLayout(activity);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        bLp.topMargin = UiKit.dp(activity, 10);
        btns.setLayoutParams(bLp);

        TextView intelBtn = UiKit.makePill(activity,
                Strings.t(ar, "فحص VirusTotal + MalwareBazaar", "VirusTotal + MalwareBazaar"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 11f, 9);
        LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        iLp.setMarginEnd(UiKit.dp(activity, 6));
        btns.addView(intelBtn, iLp);

        TextView copyBtn = UiKit.makePill(activity, Strings.t(ar, "نسخ التقرير", "Copy"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_MAIN, 11.5f, 9);
        btns.addView(copyBtn);
        body.addView(btns);

        final String[] shaHolder = {""};
        Handler h = new Handler(Looper.getMainLooper());
        Executors.newSingleThreadExecutor().execute(() -> {
            ScanResult sr = performOfflineApkScan(pm, ai, ar);
            shaHolder[0] = sr.sha256;
            StringBuilder r = new StringBuilder();
            r.append("App: ").append(label).append("\n");
            r.append("Pkg: ").append(ai.packageName).append("\n");
            r.append("Risk Score: ").append(sr.riskScore).append("/100\n");
            r.append("APK SHA-256:\n").append(sr.sha256).append("\n\n");

            r.append("=== EMBEDDED TRACKERS FOUND (").append(sr.trackers.size()).append(") ===\n");
            if (sr.trackers.isEmpty()) {
                r.append("  No known tracker SDK bytecode signatures found!\n");
            } else {
                for (String t : sr.trackers) r.append("  - ").append(t).append("\n");
            }

            r.append("\n=== MANIFEST & SURFACE AUDIT ===\n");
            r.append("  Exported Components: ").append(sr.exportedTotal).append("\n");
            if (sr.warnings.isEmpty()) {
                r.append("  No critical manifest misconfigurations.\n");
            } else {
                for (String w : sr.warnings) r.append("  ! ").append(w).append("\n");
            }

            String text = r.toString();
            h.post(() -> {
                out.setTextColor(sr.riskScore >= 60 ? UiKit.ACCENT_DANGER
                        : (sr.riskScore >= 25 ? UiKit.ACCENT_ORANGE : UiKit.ACCENT_GREEN));
                out.setText(text);
            });
        });

        intelBtn.setOnClickListener(v -> {
            if (!shaHolder[0].isEmpty()) {
                ThreatIntelHelper.showDialog(activity, shaHolder[0], ar);
            }
        });
        copyBtn.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("msf_apk_scan", out.getText()));
            Toast.makeText(activity, Strings.t(ar, "تم النسخ", "Copied"), Toast.LENGTH_SHORT).show();
        });

        UiKit.showStyledModal(activity, label, ai.packageName, body, Strings.t(ar, "إغلاق", "Close"));
    }

    @SuppressWarnings("deprecation")
    private static ScanResult performOfflineApkScan(PackageManager pm, ApplicationInfo ai, boolean ar) {
        String sha = computeSha256(ai.publicSourceDir);
        ScanResult sr = new ScanResult(sha);

        if ((ai.flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            sr.warnings.add("FLAG_DEBUGGABLE = true (Allows JDWP attach / memory dump)");
            sr.riskScore += 25;
        }
        if ((ai.flags & ApplicationInfo.FLAG_ALLOW_BACKUP) != 0) {
            sr.warnings.add("allowBackup = true (App data exposed to ADB backup)");
            sr.riskScore += 10;
        }
        if ((ai.flags & ApplicationInfo.FLAG_USES_CLEARTEXT_TRAFFIC) != 0) {
            sr.warnings.add("usesCleartextTraffic = true (Allows plain HTTP traffic)");
            sr.riskScore += 15;
        }

        try {
            PackageInfo pi = pm.getPackageInfo(ai.packageName,
                    PackageManager.GET_ACTIVITIES | PackageManager.GET_SERVICES
                            | PackageManager.GET_RECEIVERS | PackageManager.GET_PROVIDERS);
            if (pi.activities != null) {
                for (ActivityInfo x : pi.activities) if (x.exported) sr.exportedTotal++;
            }
            if (pi.services != null) {
                for (android.content.pm.ServiceInfo x : pi.services) if (x.exported) sr.exportedTotal++;
            }
            if (pi.receivers != null) {
                for (ActivityInfo x : pi.receivers) if (x.exported) sr.exportedTotal++;
            }
            if (pi.providers != null) {
                for (android.content.pm.ProviderInfo x : pi.providers) if (x.exported) sr.exportedTotal++;
            }
            if (sr.exportedTotal >= 12) {
                sr.warnings.add("High exported component surface (" + sr.exportedTotal + " endpoints)");
                sr.riskScore += 10;
            }
        } catch (Throwable ignored) {
        }

        // Fast streaming DEX scan across classes*.dex entries
        Set<String> matched = new LinkedHashSet<>();
        if (ai.publicSourceDir != null) {
            try (ZipFile zip = new ZipFile(ai.publicSourceDir)) {
                Enumeration<? extends ZipEntry> entries = zip.entries();
                byte[] overlap = new byte[0];
                byte[] chunk = new byte[128 * 1024];
                while (entries.hasMoreElements()) {
                    ZipEntry ze = entries.nextElement();
                    String name = ze.getName();
                    if (!name.startsWith("classes") || !name.endsWith(".dex")) continue;
                    overlap = new byte[0];
                    try (InputStream is = zip.getInputStream(ze)) {
                        int n;
                        while ((n = is.read(chunk)) != -1) {
                            byte[] combined = new byte[overlap.length + n];
                            System.arraycopy(overlap, 0, combined, 0, overlap.length);
                            System.arraycopy(chunk, 0, combined, overlap.length, n);
                            String hay = new String(combined, StandardCharsets.ISO_8859_1);
                            for (String[] sig : TRACKER_SIGS) {
                                if (!matched.contains(sig[0]) && hay.contains(sig[1])) {
                                    matched.add(sig[0]);
                                }
                            }
                            int keep = Math.min(128, combined.length);
                            overlap = new byte[keep];
                            System.arraycopy(combined, combined.length - keep, overlap, 0, keep);
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        sr.trackers.addAll(matched);
        sr.riskScore = Math.min(100, sr.riskScore + sr.trackers.size() * 7);
        return sr;
    }

    private static String computeSha256(String path) {
        if (path == null) return "unavailable";
        try (FileInputStream fis = new FileInputStream(new File(path))) {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[32768];
            int n;
            while ((n = fis.read(buf)) != -1) {
                md.update(buf, 0, n);
            }
            byte[] dig = md.digest();
            StringBuilder sb = new StringBuilder();
            for (byte b : dig) sb.append(String.format(Locale.US, "%02x", b & 0xFF));
            return sb.toString();
        } catch (Throwable t) {
            return "error";
        }
    }
}
