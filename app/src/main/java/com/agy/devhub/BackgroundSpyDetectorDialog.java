package com.agy.devhub;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Background Spy Detector (v20.0):
 * Audits recent/active background AppOps (CAMERA, RECORD_AUDIO, FINE_LOCATION, COARSE_LOCATION,
 * READ_CLIPBOARD, READ_CONTACTS, READ_SMS) across all installed packages via Shizuku,
 * lets the user revoke/ignore any suspicious background op in 1 tap, or send the report to AI.
 */
public final class BackgroundSpyDetectorDialog {

    private BackgroundSpyDetectorDialog() {}

    private static final class SpyHit {
        final String pkg;
        final String label;
        final boolean isSystem;
        final List<String> ops = new ArrayList<>();
        final List<String> details = new ArrayList<>();
        boolean activeNow = false;

        SpyHit(String pkg, String label, boolean isSystem) {
            this.pkg = pkg;
            this.label = label;
            this.isSystem = isSystem;
        }
    }

    public static void show(
            Activity activity,
            ShizukuHelper shizuku,
            boolean ar,
            Consumer<String> onAskAi
    ) {
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);

        TextView banner = new TextView(activity);
        banner.setTextColor(UiKit.TEXT_SUB);
        banner.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        banner.setPadding(0, 0, 0, UiKit.dp(activity, 8));
        banner.setText(Strings.t(ar,
                "جاري فحص سجل AppOps للوصول الصامت (كاميرا، ميكروفون، موقع، حافظة، جهات اتصال)...",
                "Auditing AppOps for silent/background access (Camera, Mic, Location, Clipboard, Contacts)..."));
        body.addView(banner);

        LinearLayout topBtns = new LinearLayout(activity);
        topBtns.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tbLp.bottomMargin = UiKit.dp(activity, 8);
        topBtns.setLayoutParams(tbLp);

        TextView rescanBtn = UiKit.makePill(activity,
                Strings.t(ar, "إعادة الفحص", "Re-Scan"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 11.5f, 10);
        rescanBtn.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        rLp.setMarginEnd(UiKit.dp(activity, 6));
        topBtns.addView(rescanBtn, rLp);

        TextView askAiBtn = UiKit.makePill(activity,
                Strings.t(ar, "اسأل AI للتحليل والحل", "Ask AI to Explain & Fix"),
                UiKit.ACCENT_GREEN, Color.TRANSPARENT, Color.BLACK, 11.5f, 10);
        askAiBtn.setGravity(Gravity.CENTER);
        topBtns.addView(askAiBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.3f));
        body.addView(topBtns);

        LinearLayout listHost = new LinearLayout(activity);
        listHost.setOrientation(LinearLayout.VERTICAL);
        body.addView(listHost);

        final StringBuilder lastReport = new StringBuilder();
        final AlertDialog[] dlgHolder = new AlertDialog[1];

        Runnable runAudit = () -> {
            listHost.removeAllViews();
            lastReport.setLength(0);
            if (shizuku == null || !shizuku.hasShizukuPermission()) {
                banner.setText(Strings.t(ar,
                        "هذه الميزة تتطلب صلاحية Shizuku لقراءة سجل AppOps للنظام والتطبيقات.",
                        "Requires Shizuku permission to read system-wide AppOps access history."));
                return;
            }
            banner.setText(Strings.t(ar, "جاري تحليل سجل AppOps عبر Shizuku...", "Scanning AppOps via Shizuku..."));

            String cmd = "dumpsys appops 2>/dev/null | grep -E 'Package |CAMERA|RECORD_AUDIO|FINE_LOCATION|COARSE_LOCATION|READ_CLIPBOARD|READ_CONTACTS|READ_SMS|running|time=|rejectTime=' | head -n 1200";
            shizuku.runCommandAsync(cmd, res -> {
                if (!res.ok) {
                    banner.setText("Error: " + res.output);
                    return;
                }
                PackageManager pm = activity.getPackageManager();
                Map<String, SpyHit> hits = parseAppOpsDump(pm, res.output, activity.getPackageName());
                List<SpyHit> sorted = new ArrayList<>(hits.values());
                sorted.sort((a, b) -> {
                    if (a.activeNow != b.activeNow) return a.activeNow ? -1 : 1;
                    if (a.isSystem != b.isSystem) return a.isSystem ? 1 : -1;
                    return Integer.compare(b.ops.size(), a.ops.size());
                });

                new Handler(Looper.getMainLooper()).post(() -> {
                    listHost.removeAllViews();
                    if (sorted.isEmpty()) {
                        banner.setText(Strings.t(ar,
                                "ممتاز! لم يتم رصد وصول حساس حديث في سجل AppOps.",
                                "Clean! No recent sensitive AppOps accesses detected."));
                        return;
                    }
                    banner.setText(Strings.t(ar,
                            "تم رصد " + sorted.size() + " تطبيقاً بسجل وصول حساس (الكاميرا/الميكروفون/الموقع/الحافظة):",
                            "Detected " + sorted.size() + " apps with sensitive AppOps access history:"));

                    lastReport.append("Background Spy Detector Audit (").append(sorted.size()).append(" apps):\n");
                    int cap = Math.min(40, sorted.size());
                    for (int i = 0; i < cap; i++) {
                        SpyHit h = sorted.get(i);
                        String opsJoined = String.join(", ", h.ops);
                        lastReport.append("- ").append(h.label).append(" (").append(h.pkg).append("): ")
                                .append(opsJoined).append(h.activeNow ? " [ACTIVE NOW]" : "").append("\n");

                        String sub = h.pkg + "\n"
                                + (h.activeNow ? (ar ? "نشط الآن • " : "ACTIVE NOW • ") : "")
                                + opsJoined;
                        int accent = h.activeNow ? UiKit.ACCENT_DANGER : (h.isSystem ? UiKit.TEXT_SUB : UiKit.ACCENT_ORANGE);
                        LinearLayout row = UiKit.makeOptionRow(activity, h.label, sub, h.activeNow, accent);

                        TextView revokeBtn = UiKit.makePill(activity,
                                Strings.t(ar, "منع الصلاحيات (" + h.ops.size() + ")", "Ignore Ops (" + h.ops.size() + ")"),
                                UiKit.ACCENT_DANGER, Color.TRANSPARENT, Color.WHITE, 10.5f, 8);
                        LinearLayout.LayoutParams rvLp = new LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                        rvLp.topMargin = UiKit.dp(activity, 6);
                        revokeBtn.setOnClickListener(v -> {
                            StringBuilder setCmd = new StringBuilder();
                            for (String op : h.ops) {
                                setCmd.append("cmd appops set ").append(ShizukuHelper.shellQuote(h.pkg))
                                        .append(" ").append(op).append(" ignore; ");
                            }
                            setCmd.append("echo OP_IGNORED");
                            shizuku.runCommandAsync(setCmd.toString(), r2 -> {
                                Toast.makeText(activity,
                                        r2.ok ? Strings.t(ar, "تم منع " + opsJoined + " عن " + h.label,
                                                "Ignored " + opsJoined + " for " + h.label)
                                                : r2.output,
                                        Toast.LENGTH_SHORT).show();
                            });
                        });
                        row.addView(revokeBtn, rvLp);
                        listHost.addView(row);
                    }
                });
            });
        };

        rescanBtn.setOnClickListener(v -> runAudit.run());
        askAiBtn.setOnClickListener(v -> {
            if (onAskAi == null) return;
            if (lastReport.length() == 0) {
                Toast.makeText(activity, Strings.t(ar, "انتظر اكتمال الفحص أولاً", "Wait for scan to finish"), Toast.LENGTH_SHORT).show();
                return;
            }
            if (dlgHolder[0] != null) dlgHolder[0].dismiss();
            onAskAi.accept((ar
                    ? "هذا تقرير كاشف التجسس الصامت (AppOps) لهاتفي. حلل التطبيقات الخطرة واشرح أي صلاحية يجب إغلاقها مع أوامر Shizuku الآمنة:\n\n"
                    : "Here is my Background Spy Detector (AppOps) audit. Explain any risky apps and suggest safe Shizuku cmd appops fixes:\n\n")
                    + lastReport);
        });

        runAudit.run();

        AlertDialog d = UiKit.showStyledModal(
                activity,
                Strings.t(ar, "كاشف التجسس الصامت (AppOps)", "Background Spy Detector"),
                Strings.t(ar, "رصد استخدام الكاميرا والميكروفون والموقع والحافظة في الخلفية",
                        "Detect silent camera, mic, location & clipboard access via Shizuku"),
                body,
                Strings.t(ar, "إغلاق", "Close")
        );
        dlgHolder[0] = d;
        if (d.getWindow() != null) {
            d.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
        }
    }

    private static Map<String, SpyHit> parseAppOpsDump(PackageManager pm, String raw, String selfPkg) {
        Map<String, SpyHit> map = new LinkedHashMap<>();
        if (raw == null || raw.isEmpty()) return map;

        String curPkg = "";
        String curOp = "";
        String[] watched = {"CAMERA", "RECORD_AUDIO", "FINE_LOCATION", "COARSE_LOCATION", "READ_CLIPBOARD", "READ_CONTACTS", "READ_SMS"};

        for (String line : raw.split("\n")) {
            String t = line.trim();
            if (t.startsWith("Package ")) {
                int sp = t.indexOf(' ', 8);
                curPkg = (sp > 8 ? t.substring(8, sp) : t.substring(8)).replace(":", "").trim();
                curOp = "";
                continue;
            }
            if (curPkg.isEmpty() || curPkg.equals(selfPkg)) continue;

            for (String w : watched) {
                if (t.startsWith(w + " ") || t.contains(" " + w + " ") || t.startsWith(w + ":")) {
                    curOp = w;
                    if (!t.contains("mode=ignore") && !t.contains("mode=errored")) {
                        SpyHit hit = map.get(curPkg);
                        if (hit == null) {
                            String lbl = curPkg;
                            boolean sys = false;
                            try {
                                ApplicationInfo ai = pm.getApplicationInfo(curPkg, 0);
                                lbl = pm.getApplicationLabel(ai).toString();
                                sys = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
                            } catch (Throwable ignored) {}
                            hit = new SpyHit(curPkg, lbl, sys);
                            map.put(curPkg, hit);
                        }
                        if (!hit.ops.contains(w)) hit.ops.add(w);
                        if (t.contains("running")) hit.activeNow = true;
                    }
                    break;
                }
            }
            if (!curOp.isEmpty() && (t.contains("running") || t.contains("time=+"))) {
                SpyHit hit = map.get(curPkg);
                if (hit != null && t.contains("running")) {
                    hit.activeNow = true;
                }
            }
        }
        return map;
    }
}
