package com.agy.devhub;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executors;

/**
 * Unified Security & Privacy Suite (Zero-Emoji, Cross-Version Android 8-17):
 * - Live Security Posture Score (0-100%)
 * - One-Tap Sensor Panic Kill Switch (AppOps ignore Camera/Mic/Loc for 3rd-party apps + Restore)
 * - FLAG_SECURE Privacy Screen (blocks screenshots & Recents thumbnail)
 * - Clipboard Auto-Wiper & READ_CLIPBOARD Background Auditor
 * - Spyware Risk Scorer + Accessibility & Notification Listener Auditor
 */
public final class PrivacySecuritySuite {

    private static final String PREF = "devhub_privacy_suite";
    private static final String KEY_PANIC_ACTIVE = "sensor_panic_active";
    private static final String KEY_PANIC_PKGS = "sensor_panic_pkgs_json";
    private static final String KEY_PRIVACY_SCREEN = "flag_secure_screen";
    private static final String KEY_CLIPBOARD_GUARD = "clipboard_auto_guard";
    private static final String KEY_ZERO_TRACE = "portal_zero_trace";
    private static final String KEY_CLEAN_LINKS = "portal_clean_tracking_links";
    private static final String KEY_ISOLATED_CONTAINERS = "portal_isolated_containers";

    private static final Handler CLIP_HANDLER = new Handler(Looper.getMainLooper());
    private static Runnable pendingWipeTask;

    private PrivacySecuritySuite() {
    }

    public static boolean isSensorPanicActive(Context ctx) {
        return ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getBoolean(KEY_PANIC_ACTIVE, false);
    }

    public static boolean isPrivacyScreenEnabled(Context ctx) {
        return ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getBoolean(KEY_PRIVACY_SCREEN, false);
    }

    public static void setPrivacyScreenEnabled(Activity activity, boolean enabled) {
        activity.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_PRIVACY_SCREEN, enabled).apply();
        applyPrivacyScreenFlag(activity);
    }

    public static void applyPrivacyScreenFlag(Activity activity) {
        if (activity == null || activity.getWindow() == null) return;
        if (isPrivacyScreenEnabled(activity)) {
            activity.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        } else {
            activity.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
        }
    }

    public static boolean isClipboardGuardEnabled(Context ctx) {
        return ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getBoolean(KEY_CLIPBOARD_GUARD, false);
    }

    public static void setClipboardGuardEnabled(Context ctx, boolean enabled) {
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_CLIPBOARD_GUARD, enabled).apply();
        if (enabled) scheduleClipboardWipe(ctx);
        else cancelClipboardWipe();
    }

    public static boolean isZeroTraceEnabled(Context ctx) {
        return ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getBoolean(KEY_ZERO_TRACE, false);
    }

    public static void setZeroTraceEnabled(Context ctx, boolean enabled) {
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_ZERO_TRACE, enabled).apply();
    }

    public static boolean isGhostMode(Context ctx) {
        return isZeroTraceEnabled(ctx);
    }

    public static void setGhostMode(Context ctx, boolean ghost) {
        setZeroTraceEnabled(ctx, ghost);
        ctx.getSharedPreferences("devhub_prefs", Context.MODE_PRIVATE)
                .edit().putBoolean("private_links", ghost).apply();
    }

    public static boolean isCleanLinksEnabled(Context ctx) {
        return ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getBoolean(KEY_CLEAN_LINKS, true);
    }

    public static void setCleanLinksEnabled(Context ctx, boolean enabled) {
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_CLEAN_LINKS, enabled).apply();
    }

    public static boolean isIsolatedContainersEnabled(Context ctx) {
        return ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getBoolean(KEY_ISOLATED_CONTAINERS, true);
    }

    public static void setIsolatedContainersEnabled(Context ctx, boolean enabled) {
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_ISOLATED_CONTAINERS, enabled).apply();
    }

    public static void scheduleClipboardWipe(Context ctx) {
        cancelClipboardWipe();
        if (!isClipboardGuardEnabled(ctx)) return;
        Context appCtx = ctx.getApplicationContext();
        pendingWipeTask = () -> wipeClipboardNow(appCtx, false);
        CLIP_HANDLER.postDelayed(pendingWipeTask, 20_000L);
    }

    public static void cancelClipboardWipe() {
        if (pendingWipeTask != null) {
            CLIP_HANDLER.removeCallbacks(pendingWipeTask);
            pendingWipeTask = null;
        }
    }

    public static void wipeClipboardNow(Context ctx, boolean showToast) {
        try {
            ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                if (Build.VERSION.SDK_INT >= 28) cm.clearPrimaryClip();
                else cm.setPrimaryClip(ClipData.newPlainText("", ""));
            }
            if (showToast) {
                Toast.makeText(ctx, "Clipboard wiped", Toast.LENGTH_SHORT).show();
            }
        } catch (Throwable ignored) {
        }
    }

    public static final String[] TRACKING_QUERY_PARAMS = {
            "utm_source", "utm_medium", "utm_campaign", "utm_term", "utm_content",
            "utm_id", "utm_name", "utm_reader", "utm_viz_id", "utm_pubreferrer",
            "fbclid", "fb_action_ids", "fb_action_types", "fb_source", "fb_ref",
            "gclid", "dclid", "gbraid", "wbraid", "msclkid",
            "mc_eid", "mc_cid", "yclid", "ysclid", "_openstat",
            "ttclid", "twclid", "igsh", "igshid", "si",
            "mkt_tok", "_hsenc", "_hsmi", "hsctatracking",
            "vero_id", "nr_email_referer", "oly_enc_id", "oly_anon_id",
            "s_cid", "icid", "ref_src", "ck_subscriber_id", "spm", "scm"
    };

    private static final java.util.Set<String> TRACKING_PARAM_SET =
            new java.util.HashSet<>(java.util.Arrays.asList(TRACKING_QUERY_PARAMS));

    /**
     * Strips tracking query parameters (utm_*, fbclid, gclid, msclkid, yclid, igsh, etc.) cleanly.
     */
    public static String cleanTrackingParams(Context ctx, String rawUrl) {
        if (!isCleanLinksEnabled(ctx) || rawUrl == null) return rawUrl;
        if (!rawUrl.startsWith("http://") && !rawUrl.startsWith("https://")) return rawUrl;
        String low = rawUrl.toLowerCase(Locale.ROOT);
        if (low.contains("challenges.cloudflare.com")
                || low.contains("/cdn-cgi/")
                || low.contains("__cf_chl_")
                || low.contains("cloudflare.com")) {
            return rawUrl;
        }
        try {
            Uri uri = Uri.parse(rawUrl);
            if (uri.getQuery() == null || uri.getQuery().isEmpty()) return rawUrl;
            Uri.Builder b = uri.buildUpon().clearQuery();
            boolean changed = false;
            for (String key : uri.getQueryParameterNames()) {
                String k = key.toLowerCase(Locale.ROOT);
                if (k.startsWith("utm_") || TRACKING_PARAM_SET.contains(k)) {
                    changed = true;
                    continue;
                }
                for (String val : uri.getQueryParameters(key)) {
                    b.appendQueryParameter(key, val);
                }
            }
            return changed ? b.build().toString() : rawUrl;
        } catch (Throwable ignored) {
            return rawUrl;
        }
    }

    public static int computeSecurityScore(Context ctx) {
        int score = 0;
        if (VpnControlDialog.isAnyVpnTunnelActive(ctx)) score += 20;
        String dns = "";
        try {
            dns = Settings.Global.getString(ctx.getContentResolver(), "private_dns_mode");
        } catch (Throwable ignored) {
        }
        if ("hostname".equals(dns)) score += 20;
        else if ("opportunistic".equals(dns)) score += 8;

        if (PermissionMonitorService.isRunning
                || LivePermissionMonitorEngine.get(ctx).isNativeActiveWatcherAttached()) {
            score += 20;
        }
        if (PortalPrivacyShield.isWebRtcBlocked(ctx) && PortalPrivacyShield.isRfpEnabled(ctx)) {
            score += 15;
        }
        if (isPrivacyScreenEnabled(ctx) || isSensorPanicActive(ctx)) score += 15;
        if (SecurityBackupHelper.isLockEnabled(ctx)) score += 10;
        return Math.min(100, score);
    }

    public static void toggleSensorPanicAsync(
            Activity activity, ShizukuHelper shizuku, boolean ar, Runnable onDone
    ) {
        if (shizuku == null || !shizuku.hasShizukuPermission()) {
            Toast.makeText(activity, Strings.t(ar, "يتطلب تشغيل وصلاحية Shizuku", "Requires authorized Shizuku"), Toast.LENGTH_LONG).show();
            return;
        }
        SharedPreferences sp = activity.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        boolean currentlyActive = isSensorPanicActive(activity);

        if (!currentlyActive) {
            Executors.newSingleThreadExecutor().execute(() -> {
                PackageManager pm = activity.getPackageManager();
                List<ApplicationInfo> apps = pm.getInstalledApplications(0);
                StringBuilder cmd = new StringBuilder();
                JSONArray saved = new JSONArray();
                String self = activity.getPackageName();

                for (ApplicationInfo ai : apps) {
                    boolean isSys = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0
                            && (ai.flags & ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0;
                    if (isSys || self.equals(ai.packageName)) continue;
                    saved.put(ai.packageName);
                    String qp = ShizukuHelper.shellQuote(ai.packageName);
                    cmd.append("cmd appops set ").append(qp).append(" CAMERA ignore 2>/dev/null; ");
                    cmd.append("cmd appops set ").append(qp).append(" RECORD_AUDIO ignore 2>/dev/null; ");
                    cmd.append("cmd appops set ").append(qp).append(" FINE_LOCATION ignore 2>/dev/null; ");
                }
                cmd.append("echo PANIC_ON");
                shizuku.runCommandAsync(cmd.toString(), r -> {
                    if (r.ok) {
                        sp.edit().putBoolean(KEY_PANIC_ACTIVE, true)
                                .putString(KEY_PANIC_PKGS, saved.toString()).apply();
                        Toast.makeText(activity,
                                Strings.t(ar, "تم تفعيل وضع الطوارئ: حظر الكاميرا والمايك والموقع لـ " + saved.length() + " تطبيق",
                                        "Sensor Panic ON: restricted " + saved.length() + " apps"),
                                Toast.LENGTH_LONG).show();
                    } else {
                        Toast.makeText(activity, r.output, Toast.LENGTH_LONG).show();
                    }
                    if (onDone != null) onDone.run();
                });
            });
        } else {
            StringBuilder cmd = new StringBuilder();
            try {
                JSONArray arr = new JSONArray(sp.getString(KEY_PANIC_PKGS, "[]"));
                for (int i = 0; i < arr.length(); i++) {
                    String pkg = arr.optString(i, "");
                    if (pkg.isEmpty()) continue;
                    String qp = ShizukuHelper.shellQuote(pkg);
                    cmd.append("cmd appops set ").append(qp).append(" CAMERA default 2>/dev/null; ");
                    cmd.append("cmd appops set ").append(qp).append(" RECORD_AUDIO default 2>/dev/null; ");
                    cmd.append("cmd appops set ").append(qp).append(" FINE_LOCATION default 2>/dev/null; ");
                }
            } catch (Throwable ignored) {
            }
            cmd.append("echo PANIC_OFF");
            shizuku.runCommandAsync(cmd.toString(), r -> {
                sp.edit().putBoolean(KEY_PANIC_ACTIVE, false).remove(KEY_PANIC_PKGS).apply();
                Toast.makeText(activity, Strings.t(ar, "تمت استعادة أذونات الحساسات", "Restored sensor AppOps defaults"), Toast.LENGTH_SHORT).show();
                if (onDone != null) onDone.run();
            });
        }
    }

    // ==================== Security Auditor Dialog (Spyware Risk + Accessibility + Clipboard) ====================

    public static void showSecurityAuditorDialog(Activity activity, ShizukuHelper shizuku, boolean ar) {
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);

        final int[] tab = {0}; // 0=Risk Scorer, 1=Accessibility/Notifs, 2=Clipboard Guard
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
                    Strings.t(ar, "تحليل المخاطر", "Risk Score"),
                    Strings.t(ar, "الوصول والإشعارات", "Access / Notifs"),
                    Strings.t(ar, "حارس الحافظة", "Clipboard")
            };
            for (int i = 0; i < labels.length; i++) {
                int idx = i;
                boolean sel = tab[0] == idx;
                TextView p = UiKit.makePill(activity, labels[i],
                        sel ? UiKit.ACCENT_BLUE : UiKit.BG_CARD_ALT,
                        sel ? Color.TRANSPARENT : UiKit.BORDER,
                        sel ? Color.WHITE : UiKit.TEXT_SUB,
                        11.5f, 8);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                if (i < labels.length - 1) lp.setMarginEnd(UiKit.dp(activity, 5));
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
            if (tab[0] == 0) buildRiskScorerView(activity, shizuku, ar, host);
            else if (tab[0] == 1) buildAccessibilityAuditorView(activity, shizuku, ar, host);
            else buildClipboardGuardView(activity, shizuku, ar, host);
        };

        renderTabs[0].run();
        renderBody[0].run();

        AlertDialog d = UiKit.showStyledModal(
                activity,
                Strings.t(ar, "مدقق التجسس والخصوصية المتقدم", "Spyware, Accessibility & Clipboard Auditor"),
                Strings.t(ar, "تقييم خطورة التطبيقات، صلاحيات قراءة الشاشة، وحماية الحافظة",
                        "App risk scoring, Accessibility/Notification listeners & Clipboard guard"),
                body,
                Strings.t(ar, "إغلاق", "Close")
        );
        if (d.getWindow() != null) {
            d.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
        }
    }

    private static final class RiskItem {
        final String pkg;
        final String label;
        final int score;
        final String flagsSummary;

        RiskItem(String pkg, String label, int score, String flagsSummary) {
            this.pkg = pkg;
            this.label = label;
            this.score = score;
            this.flagsSummary = flagsSummary;
        }
    }

    private static void buildRiskScorerView(Activity activity, ShizukuHelper shizuku, boolean ar, LinearLayout host) {
        EditText search = makeBox(activity, Strings.t(ar, "تصفية بالاسم...", "Filter by app name..."));
        host.addView(search);

        TextView status = new TextView(activity);
        status.setTextColor(UiKit.TEXT_SUB);
        status.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        status.setText(Strings.t(ar, "جاري تحليل أذونات التطبيقات...", "Analyzing app permissions & risk factors..."));
        status.setPadding(0, 0, 0, UiKit.dp(activity, 8));
        host.addView(status);

        LinearLayout listHost = new LinearLayout(activity);
        listHost.setOrientation(LinearLayout.VERTICAL);
        host.addView(listHost);

        List<RiskItem> risks = new ArrayList<>();
        Handler h = new Handler(Looper.getMainLooper());

        Runnable render = () -> {
            listHost.removeAllViews();
            String q = search.getText() != null ? search.getText().toString().trim().toLowerCase(Locale.ROOT) : "";
            int n = 0;
            for (RiskItem item : risks) {
                if (!q.isEmpty() && !item.label.toLowerCase(Locale.ROOT).contains(q)
                        && !item.pkg.toLowerCase(Locale.ROOT).contains(q)) {
                    continue;
                }
                if (n >= 50) break;
                n++;
                int accent = item.score >= 60 ? UiKit.ACCENT_DANGER : (item.score >= 30 ? Color.parseColor("#F59E0B") : UiKit.ACCENT_BLUE);
                LinearLayout row = UiKit.makeOptionRow(
                        activity,
                        "[RISK " + item.score + "] " + item.label,
                        item.pkg + "\n" + item.flagsSummary,
                        item.score >= 60,
                        accent
                );
                row.setOnClickListener(v -> showRiskActionSheet(activity, shizuku, ar, item));
                listHost.addView(row);
            }
        };

        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { render.run(); }
            @Override public void afterTextChanged(Editable s) {}
        });

        Executors.newSingleThreadExecutor().execute(() -> {
            PackageManager pm = activity.getPackageManager();
            List<PackageInfo> pkgs = pm.getInstalledPackages(PackageManager.GET_PERMISSIONS);
            List<RiskItem> built = new ArrayList<>();
            for (PackageInfo pi : pkgs) {
                if (pi.applicationInfo == null) continue;
                boolean isSys = (pi.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0
                        && (pi.applicationInfo.flags & ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0;
                if (isSys || activity.getPackageName().equals(pi.packageName)) continue;

                int score = 0;
                List<String> triggers = new ArrayList<>();
                if (pi.requestedPermissions != null && pi.requestedPermissionsFlags != null) {
                    for (int i = 0; i < pi.requestedPermissions.length; i++) {
                        boolean granted = i < pi.requestedPermissionsFlags.length
                                && (pi.requestedPermissionsFlags[i] & PackageInfo.REQUESTED_PERMISSION_GRANTED) != 0;
                        if (!granted) continue;
                        String p = pi.requestedPermissions[i];
                        if (Manifest.permission.CAMERA.equals(p)) { score += 20; triggers.add("CAMERA"); }
                        else if (Manifest.permission.RECORD_AUDIO.equals(p)) { score += 20; triggers.add("MIC"); }
                        else if (Manifest.permission.ACCESS_FINE_LOCATION.equals(p)) { score += 15; triggers.add("GPS"); }
                        else if (Manifest.permission.ACCESS_BACKGROUND_LOCATION.equals(p)) { score += 20; triggers.add("BG_LOC"); }
                        else if (Manifest.permission.SYSTEM_ALERT_WINDOW.equals(p)) { score += 15; triggers.add("OVERLAY"); }
                        else if (Manifest.permission.READ_SMS.equals(p) || Manifest.permission.READ_CONTACTS.equals(p)) {
                            score += 15;
                            triggers.add("PII");
                        }
                    }
                }
                if (Build.VERSION.SDK_INT >= 30) {
                    try {
                        String inst = pm.getInstallSourceInfo(pi.packageName).getInstallingPackageName();
                        if (inst == null || (!inst.contains("vending") && !inst.contains("samsung") && !inst.contains("xiaomi"))) {
                            score += 10;
                            triggers.add("SIDELOADED");
                        }
                    } catch (Throwable ignored) {
                    }
                }
                if (score == 0) continue;
                score = Math.min(100, score);
                CharSequence lbl = pm.getApplicationLabel(pi.applicationInfo);
                built.add(new RiskItem(pi.packageName, lbl != null ? lbl.toString() : pi.packageName,
                        score, String.join(" | ", triggers)));
            }
            Collections.sort(built, (a, b) -> Integer.compare(b.score, a.score));
            h.post(() -> {
                risks.clear();
                risks.addAll(built);
                status.setText(Strings.t(ar, "تم فحص التطبيقات — الأعلى خطورة في الأعلى:", "Analyzed user apps — highest risk first:"));
                render.run();
            });
        });
    }

    private static void showRiskActionSheet(Activity activity, ShizukuHelper shizuku, boolean ar, RiskItem item) {
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);
        String qPkg = ShizukuHelper.shellQuote(item.pkg);

        LinearLayout lockSensors = UiKit.makeOptionRow(activity,
                Strings.t(ar, "سحب الكاميرا والمايك والموقع والخلفية عبر AppOps", "Revoke Camera, Mic, GPS & Background"),
                "cmd appops set ... ignore", false, UiKit.ACCENT_DANGER);
        lockSensors.setOnClickListener(v -> shizuku.runCommandAsync(
                "cmd appops set " + qPkg + " CAMERA ignore; "
                        + "cmd appops set " + qPkg + " RECORD_AUDIO ignore; "
                        + "cmd appops set " + qPkg + " FINE_LOCATION ignore; "
                        + "cmd appops set " + qPkg + " RUN_IN_BACKGROUND ignore; am force-stop " + qPkg,
                r -> Toast.makeText(activity, r.ok ? ("Restricted " + item.label) : r.output, Toast.LENGTH_LONG).show()));
        body.addView(lockSensors);

        LinearLayout openInfo = UiKit.makeOptionRow(activity,
                Strings.t(ar, "فتح معلومات التطبيق في النظام", "Open System App Info"),
                item.pkg, false, UiKit.ACCENT_BLUE);
        openInfo.setOnClickListener(v -> {
            try {
                activity.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + item.pkg)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (Throwable ignored) {
            }
        });
        body.addView(openInfo);

        UiKit.showStyledModal(activity, item.label + " (Risk " + item.score + ")", item.flagsSummary, body, Strings.t(ar, "رجوع", "Back"));
    }

    private static void buildAccessibilityAuditorView(Activity activity, ShizukuHelper shizuku, boolean ar, LinearLayout host) {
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
        host.addView(out);

        String acc = readSecure(activity, "enabled_accessibility_services", "");
        String nls = readSecure(activity, "enabled_notification_listeners", "");
        out.setText("=== ACCESSIBILITY SERVICES ===\n"
                + (acc.isEmpty() || "null".equals(acc) ? "(None enabled)" : acc.replace(":", "\n"))
                + "\n\n=== NOTIFICATION LISTENERS ===\n"
                + (nls.isEmpty() || "null".equals(nls) ? "(None enabled)" : nls.replace(":", "\n")));

        TextView clearAcc = UiKit.makePill(activity,
                Strings.t(ar, "تعطيل كافة خدمات Accessibility فوراً (عبر Shizuku)", "Disable All Accessibility Services (Shizuku)"),
                UiKit.BG_CARD_ALT, UiKit.ACCENT_DANGER, UiKit.ACCENT_DANGER, 11.5f, 9);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = UiKit.dp(activity, 10);
        clearAcc.setLayoutParams(lp);
        clearAcc.setOnClickListener(v -> shizuku.runCommandAsync(
                "settings put secure accessibility_enabled 0 && settings delete secure enabled_accessibility_services && echo CLEARED",
                r -> Toast.makeText(activity, r.ok ? Strings.t(ar, "تم إيقاف خدمات الوصول", "Accessibility disabled") : r.output, Toast.LENGTH_LONG).show()));
        host.addView(clearAcc);
    }

    private static void buildClipboardGuardView(Activity activity, ShizukuHelper shizuku, boolean ar, LinearLayout host) {
        TextView wipeNow = UiKit.makePill(activity,
                Strings.t(ar, "مسح الحافظة الآن (Wipe Clipboard)", "Wipe Clipboard Immediately"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 12f, 9);
        LinearLayout.LayoutParams wp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        wp.bottomMargin = UiKit.dp(activity, 8);
        wipeNow.setLayoutParams(wp);
        wipeNow.setOnClickListener(v -> wipeClipboardNow(activity, true));
        host.addView(wipeNow);

        TextView out = new TextView(activity);
        out.setTextColor(UiKit.TEXT_MAIN);
        out.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        out.setTypeface(Typeface.MONOSPACE);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#07090D"));
        bg.setCornerRadius(UiKit.dp(activity, 10));
        bg.setStroke(UiKit.dp(activity, 1), UiKit.BORDER);
        out.setBackground(bg);
        int p = UiKit.dp(activity, 10);
        out.setPadding(p, p, p, p);
        out.setText("Querying READ_CLIPBOARD AppOps...");
        host.addView(out);

        shizuku.runCommandAsync("dumpsys appops --op READ_CLIPBOARD 2>/dev/null | grep -E '^    Package |Access:|mode=' | head -n 40", r -> {
            out.setText(r.ok ? (r.output.isEmpty() ? "No READ_CLIPBOARD records" : r.output) : ("Requires Shizuku: " + r.output));
        });
    }

    private static String readSecure(Context ctx, String key, String fb) {
        try {
            String v = Settings.Secure.getString(ctx.getContentResolver(), key);
            return v != null ? v : fb;
        } catch (Throwable ignored) {
            return fb;
        }
    }

    private static EditText makeBox(Context ctx, String hint) {
        EditText et = new EditText(ctx);
        et.setHint(hint);
        et.setSingleLine(true);
        et.setTextColor(UiKit.TEXT_MAIN);
        et.setHintTextColor(UiKit.TEXT_SUB);
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(UiKit.BG_CARD);
        bg.setCornerRadius(UiKit.dp(ctx, 10));
        bg.setStroke(UiKit.dp(ctx, 1), UiKit.BORDER);
        et.setBackground(bg);
        int p = UiKit.dp(ctx, 10);
        et.setPadding(p, p, p, p);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = UiKit.dp(ctx, 8);
        et.setLayoutParams(lp);
        return et;
    }
}
