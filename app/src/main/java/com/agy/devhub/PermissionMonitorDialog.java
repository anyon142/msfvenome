package com.agy.devhub;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Live Permission Monitor Dashboard & Chronological Timeline:
 * - Real-time Camera, Microphone, Location active sensor cards
 * - Alert & Background-access anomaly highlighting
 * - Filterable & searchable chronological Timeline (RecyclerView)
 * - Incident response actions (AppOps ignore, force-stop, app settings)
 * - Background Live Guard Service toggle & full JSON timeline export
 */
public final class PermissionMonitorDialog {

    private PermissionMonitorDialog() {
    }

    public static void show(
            Activity activity,
            ShizukuHelper shizuku,
            boolean ar,
            Runnable onLaunchJsonExport
    ) {
        LivePermissionMonitorEngine engine = LivePermissionMonitorEngine.get(activity);
        engine.attachShizuku(shizuku);
        engine.attachNativeWatchers();

        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);

        // 1. Live Guard Controls Card
        LinearLayout ctrlCard = UiKit.makeCard(activity, false);
        TextView engineInfo = new TextView(activity);
        engineInfo.setTextColor(UiKit.TEXT_SUB);
        engineInfo.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        engineInfo.setTypeface(Typeface.MONOSPACE);
        engineInfo.setLineSpacing(UiKit.dp(activity, 3), 1f);
        ctrlCard.addView(engineInfo);

        LinearLayout btnRow1 = new LinearLayout(activity);
        btnRow1.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams br1Lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        br1Lp.topMargin = UiKit.dp(activity, 8);
        btnRow1.setLayoutParams(br1Lp);

        TextView guardToggleBtn = UiKit.makePill(activity, "",
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 11.5f, 9);
        LinearLayout.LayoutParams gLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        gLp.setMarginEnd(UiKit.dp(activity, 6));
        guardToggleBtn.setLayoutParams(gLp);
        btnRow1.addView(guardToggleBtn);

        TextView syncNowBtn = UiKit.makePill(activity, Strings.t(ar, "فحص وتحديث الآن", "Scan & Sync Now"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_MAIN, 11.5f, 9);
        btnRow1.addView(syncNowBtn);
        ctrlCard.addView(btnRow1);

        LinearLayout btnRow2 = new LinearLayout(activity);
        btnRow2.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams br2Lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        br2Lp.topMargin = UiKit.dp(activity, 6);
        btnRow2.setLayoutParams(br2Lp);

        TextView exportBtn = UiKit.makePill(activity, Strings.t(ar, "تصدير JSON", "Export JSON"),
                UiKit.BG_CARD_ALT, UiKit.ACCENT_BLUE, UiKit.TEXT_MAIN, 11.5f, 9);
        LinearLayout.LayoutParams exLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        exLp.setMarginEnd(UiKit.dp(activity, 6));
        exportBtn.setLayoutParams(exLp);
        btnRow2.addView(exportBtn);

        TextView notifToggleBtn = UiKit.makePill(activity, "",
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_MAIN, 11f, 9);
        LinearLayout.LayoutParams ntLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        ntLp.setMarginEnd(UiKit.dp(activity, 5));
        notifToggleBtn.setLayoutParams(ntLp);
        btnRow2.addView(notifToggleBtn);

        TextView freezeToggleBtn = UiKit.makePill(activity, "",
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_MAIN, 11f, 9);
        LinearLayout.LayoutParams fzLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        fzLp.setMarginEnd(UiKit.dp(activity, 5));
        freezeToggleBtn.setLayoutParams(fzLp);
        btnRow2.addView(freezeToggleBtn);

        TextView clearBtn = UiKit.makePill(activity, Strings.t(ar, "مسح", "Clear"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.ACCENT_DANGER, 11f, 9);
        btnRow2.addView(clearBtn);
        ctrlCard.addView(btnRow2);
        body.addView(ctrlCard);

        // 2. Live 3-Sensor Strip (Camera | Mic | Location)
        LinearLayout sensorStrip = new LinearLayout(activity);
        sensorStrip.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams ssLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        ssLp.bottomMargin = UiKit.dp(activity, 10);
        sensorStrip.setLayoutParams(ssLp);

        TextView camBadge = makeSensorTile(activity);
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        cLp.setMarginEnd(UiKit.dp(activity, 6));
        sensorStrip.addView(camBadge, cLp);

        TextView micBadge = makeSensorTile(activity);
        LinearLayout.LayoutParams mLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        mLp.setMarginEnd(UiKit.dp(activity, 6));
        sensorStrip.addView(micBadge, mLp);

        TextView locBadge = makeSensorTile(activity);
        sensorStrip.addView(locBadge, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        body.addView(sensorStrip);

        // 3. Search + Category Filter Strip
        EditText searchInput = new EditText(activity);
        searchInput.setHint(Strings.t(ar, "ابحث بالتطبيق أو الإذن في Timeline...", "Filter Timeline by app or op..."));
        searchInput.setSingleLine(true);
        searchInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        searchInput.setTextColor(UiKit.TEXT_MAIN);
        searchInput.setHintTextColor(UiKit.TEXT_SUB);
        searchInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        GradientDrawable sb = new GradientDrawable();
        sb.setColor(UiKit.BG_CARD);
        sb.setCornerRadius(UiKit.dp(activity, 10));
        sb.setStroke(UiKit.dp(activity, 1), UiKit.BORDER);
        searchInput.setBackground(sb);
        int pad = UiKit.dp(activity, 10);
        searchInput.setPadding(pad, pad, pad, pad);
        LinearLayout.LayoutParams siLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        siLp.bottomMargin = UiKit.dp(activity, 8);
        searchInput.setLayoutParams(siLp);
        body.addView(searchInput);

        HorizontalScrollView catScroll = new HorizontalScrollView(activity);
        catScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout.LayoutParams csLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        csLp.bottomMargin = UiKit.dp(activity, 10);
        catScroll.setLayoutParams(csLp);
        LinearLayout filterStrip = new LinearLayout(activity);
        filterStrip.setOrientation(LinearLayout.HORIZONTAL);
        catScroll.addView(filterStrip);
        body.addView(catScroll);

        // 4. Chronological Timeline RecyclerView
        final String[] activeFilter = {"ALL"}; // ALL, ALERTS, CAMERA, MIC, LOCATION, PERM_CHANGE
        final String[] searchQuery = {""};
        final List<LivePermissionMonitorEngine.PermissionEvent> visibleEvents = new ArrayList<>();

        RecyclerView timelineRecycler = new RecyclerView(activity);
        timelineRecycler.setLayoutManager(new LinearLayoutManager(activity));
        timelineRecycler.setNestedScrollingEnabled(true);
        timelineRecycler.setItemViewCacheSize(12);
        TimelineAdapter adapter = new TimelineAdapter(activity, ar, visibleEvents, event ->
                showIncidentResponseSheet(activity, shizuku, ar, event));
        timelineRecycler.setAdapter(adapter);
        body.addView(timelineRecycler, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, UiKit.dp(activity, 360)));

        TextView emptyView = new TextView(activity);
        emptyView.setTextColor(UiKit.TEXT_SUB);
        emptyView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        emptyView.setGravity(Gravity.CENTER);
        emptyView.setPadding(pad, UiKit.dp(activity, 20), pad, UiKit.dp(activity, 20));
        body.addView(emptyView);

        final boolean[] dismissed = {false};
        Runnable[] refreshUiHolder = new Runnable[1];
        refreshUiHolder[0] = () -> {
            if (dismissed[0] || activity.isFinishing() || activity.isDestroyed()) return;
            List<LivePermissionMonitorEngine.PermissionEvent> all = engine.getTimelineCopy();
            int alerts = 0, camCount = 0, micCount = 0, locCount = 0, permCount = 0;
            for (LivePermissionMonitorEngine.PermissionEvent ev : all) {
                if (LivePermissionMonitorEngine.SEV_ALERT.equals(ev.severity)) alerts++;
                if (LivePermissionMonitorEngine.CAT_CAMERA.equals(ev.category)) camCount++;
                else if (LivePermissionMonitorEngine.CAT_MIC.equals(ev.category)) micCount++;
                else if (LivePermissionMonitorEngine.CAT_LOCATION.equals(ev.category)) locCount++;
                else if (LivePermissionMonitorEngine.CAT_PERM_CHANGE.equals(ev.category)) permCount++;
            }

            boolean guardActive = PermissionMonitorService.isRunning;
            boolean nativeOk = engine.isNativeActiveWatcherAttached();
            boolean statsPerm = engine.hasGetAppOpsStatsPermission();
            boolean szReady = shizuku != null && shizuku.hasShizukuPermission();

            engineInfo.setText(
                    "• Watchers: " + (nativeOk ? "Native AppOps ACTIVE" : "AppOps Standby")
                            + " | " + (szReady ? "Shizuku Telemetry ON" : "Shizuku OFF") + "\n"
                            + "• GET_APP_OPS_STATS: " + (statsPerm ? "GRANTED" : "NOT GRANTED (Tap Sync)") + "\n"
                            + "• Timeline Events: " + all.size() + "  |  Alerts: " + alerts
                            + "\n• Platform: Android " + Build.VERSION.RELEASE + " (" + Build.MANUFACTURER + ")"
            );

            guardToggleBtn.setText(guardActive
                    ? Strings.t(ar, "إيقاف الحارس الحي", "Stop Live Guard")
                    : Strings.t(ar, "تشغيل الحارس بالخلفية", "Start Live Guard"));
            guardToggleBtn.setBackground(UiKit.rippleRound(activity,
                    guardActive ? UiKit.ACCENT_DANGER : UiKit.ACCENT_BLUE, Color.TRANSPARENT, 9));

            notifToggleBtn.setText(engine.isAlertNotificationsEnabled()
                    ? Strings.t(ar, "تنبيهات: ON", "Alerts: ON")
                    : Strings.t(ar, "تنبيهات: OFF", "Alerts: OFF"));
            boolean fzOn = engine.isAutoFreezeOnAlert();
            freezeToggleBtn.setText(fzOn
                    ? Strings.t(ar, "إيقاف تلقائي: ON", "Watchdog: ON")
                    : Strings.t(ar, "إيقاف تلقائي: OFF", "Watchdog: OFF"));
            freezeToggleBtn.setBackground(UiKit.rippleRound(activity,
                    fzOn ? UiKit.ACCENT_ORANGE : UiKit.BG_CARD_ALT,
                    fzOn ? Color.TRANSPARENT : UiKit.BORDER, 9));
            freezeToggleBtn.setTextColor(fzOn ? Color.WHITE : UiKit.TEXT_SUB);

            // Update live sensor badges
            Map<String, String> active = engine.getActiveSensorsCopy();
            updateSensorBadge(activity, camBadge, "CAMERA", active.get(LivePermissionMonitorEngine.CAT_CAMERA));
            updateSensorBadge(activity, micBadge, "MIC", active.get(LivePermissionMonitorEngine.CAT_MIC));
            updateSensorBadge(activity, locBadge, "LOC", active.get(LivePermissionMonitorEngine.CAT_LOCATION));

            // Rebuild filter strip
            filterStrip.removeAllViews();
            String[][] filters = {
                    {"ALL", Strings.t(ar, "Timeline (" + all.size() + ")", "All (" + all.size() + ")")},
                    {"ALERTS", Strings.t(ar, "تنبيهات (" + alerts + ")", "Alerts (" + alerts + ")")},
                    {"CAMERA", Strings.t(ar, "الكاميرا (" + camCount + ")", "Camera (" + camCount + ")")},
                    {"MIC", Strings.t(ar, "المايك (" + micCount + ")", "Mic (" + micCount + ")")},
                    {"LOCATION", Strings.t(ar, "الموقع (" + locCount + ")", "Location (" + locCount + ")")},
                    {"PERM_CHANGE", Strings.t(ar, "تغيير الأذونات (" + permCount + ")", "Perm Changes (" + permCount + ")")}
            };
            for (String[] f : filters) {
                boolean sel = f[0].equals(activeFilter[0]);
                TextView p = UiKit.makePill(activity, f[1],
                        sel ? UiKit.ACCENT_BLUE : UiKit.BG_CARD_ALT,
                        sel ? Color.TRANSPARENT : UiKit.BORDER,
                        sel ? Color.WHITE : UiKit.TEXT_SUB,
                        11f, 16);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                lp.setMarginEnd(UiKit.dp(activity, 6));
                p.setLayoutParams(lp);
                p.setOnClickListener(v -> {
                    activeFilter[0] = f[0];
                    refreshUiHolder[0].run();
                });
                filterStrip.addView(p);
            }

            // Filter timeline
            visibleEvents.clear();
            String q = searchQuery[0].toLowerCase(Locale.ROOT);
            for (LivePermissionMonitorEngine.PermissionEvent ev : all) {
                if ("ALERTS".equals(activeFilter[0]) && !LivePermissionMonitorEngine.SEV_ALERT.equals(ev.severity)) {
                    continue;
                } else if (!"ALL".equals(activeFilter[0]) && !"ALERTS".equals(activeFilter[0])
                        && !activeFilter[0].equals(ev.category)) {
                    continue;
                }
                if (!q.isEmpty()
                        && !ev.appLabel.toLowerCase(Locale.ROOT).contains(q)
                        && !ev.packageName.toLowerCase(Locale.ROOT).contains(q)
                        && !ev.opName.toLowerCase(Locale.ROOT).contains(q)
                        && !ev.reason.toLowerCase(Locale.ROOT).contains(q)) {
                    continue;
                }
                if (visibleEvents.size() >= 250) break;
                visibleEvents.add(ev);
            }
            adapter.notifyDataSetChanged();
            emptyView.setVisibility(visibleEvents.isEmpty() ? View.VISIBLE : View.GONE);
            if (visibleEvents.isEmpty()) {
                emptyView.setText(Strings.t(ar,
                        "لا توجد أحداث مطابقة بعد — اضغط «فحص وتحديث الآن» لقراءة سجل AppOps.",
                        "No matching events yet — tap Scan & Sync Now to load AppOps timeline."));
            }
        };

        LivePermissionMonitorEngine.UpdateListener listener = () -> refreshUiHolder[0].run();
        engine.addListener(listener);

        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery[0] = s != null ? s.toString().trim() : "";
                refreshUiHolder[0].run();
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        guardToggleBtn.setOnClickListener(v -> {
            Intent svc = new Intent(activity, PermissionMonitorService.class);
            if (PermissionMonitorService.isRunning) {
                activity.stopService(svc);
                Toast.makeText(activity, Strings.t(ar, "تم إيقاف الحارس الحي", "Live Guard stopped"), Toast.LENGTH_SHORT).show();
            } else {
                if (Build.VERSION.SDK_INT >= 26) activity.startForegroundService(svc);
                else activity.startService(svc);
                Toast.makeText(activity, Strings.t(ar, "تم تشغيل الحارس الحي بالخلفية", "Live Guard running"), Toast.LENGTH_SHORT).show();
            }
            new Handler(Looper.getMainLooper()).postDelayed(refreshUiHolder[0], 300);
        });

        syncNowBtn.setOnClickListener(v -> {
            Toast.makeText(activity, Strings.t(ar, "جاري فحص AppOps والأذونات...", "Syncing AppOps & Permissions..."), Toast.LENGTH_SHORT).show();
            engine.grantStatsAndSyncAsync(shizuku, ar, refreshUiHolder[0]);
        });

        notifToggleBtn.setOnClickListener(v -> {
            engine.setAlertNotificationsEnabled(!engine.isAlertNotificationsEnabled());
            refreshUiHolder[0].run();
        });

        freezeToggleBtn.setOnClickListener(v -> {
            boolean next = !engine.isAutoFreezeOnAlert();
            engine.setAutoFreezeOnAlert(next);
            Toast.makeText(activity, next
                    ? Strings.t(ar, "تفعيل الإيقاف التلقائي عبر Shizuku عند كشف تجسس بالخلفية", "Shizuku Watchdog ON: auto force-stops abusive background apps")
                    : Strings.t(ar, "تم إيقاف قاعدة الإيقاف التلقائي", "Watchdog Auto-Freeze disabled"), Toast.LENGTH_SHORT).show();
            refreshUiHolder[0].run();
        });

        exportBtn.setOnClickListener(v -> {
            if (onLaunchJsonExport != null) onLaunchJsonExport.run();
        });

        clearBtn.setOnClickListener(v -> {
            engine.clearTimeline();
            Toast.makeText(activity, Strings.t(ar, "تم مسح السجل", "Timeline cleared"), Toast.LENGTH_SHORT).show();
        });

        refreshUiHolder[0].run();
        engine.grantStatsAndSyncIfStaleAsync(shizuku, ar, refreshUiHolder[0]);

        AlertDialog dialog = UiKit.showStyledModal(
                activity,
                Strings.t(ar, "MSFVENOME — مراقب الأذونات الحي", "MSFVENOME — Live Permission Monitor"),
                Strings.t(ar, "الخط الزمني للوصول إلى الكاميرا، المايك، الموقع، وتغييرات الأذونات",
                        "Real-time Timeline of Camera, Mic, Location & Permission Changes"),
                body,
                Strings.t(ar, "إغلاق", "Close")
        );
        dialog.setOnDismissListener(d -> {
            dismissed[0] = true;
            engine.removeListener(listener);
        });
        if (dialog.getWindow() != null) {
            dialog.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
        }
    }

    private static void showIncidentResponseSheet(
            Activity activity,
            ShizukuHelper shizuku,
            boolean ar,
            LivePermissionMonitorEngine.PermissionEvent ev
    ) {
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);

        TextView detail = new TextView(activity);
        detail.setTextColor(UiKit.TEXT_MAIN);
        detail.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        detail.setTypeface(Typeface.MONOSPACE);
        detail.setLineSpacing(UiKit.dp(activity, 4), 1f);
        detail.setText("App: " + ev.appLabel + " (" + ev.packageName + ")\n"
                + "Time: " + ev.timeDisplay + "\n"
                + "Op / Perm: " + ev.opName + " [" + ev.action + "]\n"
                + "Process State: " + ev.uidState + "\n"
                + "Duration: " + (ev.durationMs > 0 ? (ev.durationMs + " ms") : "-") + "\n"
                + "Source: " + ev.source + "\n"
                + "Note: " + ev.reason);
        detail.setPadding(0, 0, 0, UiKit.dp(activity, 12));
        body.addView(detail);

        String qPkg = ShizukuHelper.shellQuote(ev.packageName);
        if (!LivePermissionMonitorEngine.CAT_PERM_CHANGE.equals(ev.category)) {
            LinearLayout revokeRow = UiKit.makeOptionRow(activity,
                    Strings.t(ar, "سحب الوصول عبر AppOps (ignore)", "Block " + ev.opName + " via AppOps (ignore)"),
                    "cmd appops set " + ev.packageName + " " + ev.opName + " ignore",
                    false, UiKit.ACCENT_DANGER);
            revokeRow.setOnClickListener(v -> {
                if (shizuku == null || !shizuku.hasShizukuPermission()) {
                    Toast.makeText(activity, Strings.t(ar, "يتطلب تفعيل Shizuku", "Shizuku permission required"), Toast.LENGTH_SHORT).show();
                    return;
                }
                shizuku.runCommandAsync(
                        "cmd appops set " + qPkg + " " + ShizukuHelper.shellQuote(ev.opName) + " ignore",
                        r -> Toast.makeText(activity, r.ok ? ("Blocked " + ev.opName) : r.output, Toast.LENGTH_LONG).show());
            });
            body.addView(revokeRow);
        }

        LinearLayout stopRow = UiKit.makeOptionRow(activity,
                Strings.t(ar, "إيقاف التطبيق فوراً (Force Stop)", "Force Stop App Now"),
                "am force-stop " + ev.packageName, false, UiKit.ACCENT_BLUE);
        stopRow.setOnClickListener(v -> {
            if (shizuku == null || !shizuku.hasShizukuPermission()) {
                Toast.makeText(activity, Strings.t(ar, "يتطلب تفعيل Shizuku", "Shizuku permission required"), Toast.LENGTH_SHORT).show();
                return;
            }
            shizuku.runCommandAsync(
                    "am force-stop " + qPkg,
                    r -> Toast.makeText(activity, r.ok ? ("Stopped " + ev.appLabel) : r.output, Toast.LENGTH_LONG).show());
        });
        body.addView(stopRow);

        LinearLayout sysRow = UiKit.makeOptionRow(activity,
                Strings.t(ar, "فتح صفحة أذونات التطبيق في النظام", "Open System App Info / Permissions"),
                ev.packageName, false, UiKit.TEXT_SUB);
        sysRow.setOnClickListener(v -> {
            try {
                Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ev.packageName));
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                activity.startActivity(i);
            } catch (Throwable ignored) {
            }
        });
        body.addView(sysRow);

        UiKit.showStyledModal(activity, ev.appLabel, ev.timeDisplay, body, Strings.t(ar, "رجوع", "Back"));
    }

    private static TextView makeSensorTile(Context ctx) {
        TextView tv = new TextView(ctx);
        tv.setTextColor(UiKit.TEXT_SUB);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        tv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(UiKit.dp(ctx, 8), UiKit.dp(ctx, 8), UiKit.dp(ctx, 8), UiKit.dp(ctx, 8));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(UiKit.BG_CARD);
        bg.setCornerRadius(UiKit.dp(ctx, 10));
        bg.setStroke(UiKit.dp(ctx, 1), UiKit.BORDER);
        tv.setBackground(bg);
        return tv;
    }

    private static void updateSensorBadge(Context ctx, TextView tv, String name, String activeVal) {
        boolean isActive = activeVal != null && !activeVal.isEmpty();
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(isActive ? Color.parseColor("#2A1115") : UiKit.BG_CARD);
        bg.setCornerRadius(UiKit.dp(ctx, 10));
        bg.setStroke(UiKit.dp(ctx, 1), isActive ? UiKit.ACCENT_DANGER : UiKit.BORDER);
        tv.setBackground(bg);
        if (isActive) {
            int sep = activeVal.indexOf('|');
            String lbl = sep >= 0 ? activeVal.substring(sep + 1) : activeVal;
            tv.setTextColor(UiKit.ACCENT_DANGER);
            tv.setText("● " + name + "\n" + (lbl.length() > 11 ? lbl.substring(0, 10) + "…" : lbl));
        } else {
            tv.setTextColor(UiKit.TEXT_SUB);
            tv.setText("○ " + name + "\nIDLE");
        }
    }

    private static final class TimelineAdapter extends RecyclerView.Adapter<TimelineAdapter.VH> {

        interface OnEventClick {
            void onClick(LivePermissionMonitorEngine.PermissionEvent ev);
        }

        private final Context ctx;
        private final boolean ar;
        private final List<LivePermissionMonitorEngine.PermissionEvent> items;
        private final OnEventClick listener;

        TimelineAdapter(Context ctx, boolean ar, List<LivePermissionMonitorEngine.PermissionEvent> items, OnEventClick listener) {
            this.ctx = ctx;
            this.ar = ar;
            this.items = items;
            this.listener = listener;
        }

        static final class VH extends RecyclerView.ViewHolder {
            final View dot;
            final TextView timeView;
            final TextView appView;
            final TextView badgeView;
            final TextView detailView;
            final LinearLayout card;

            VH(LinearLayout root, View dot, TextView timeView, TextView appView, TextView badgeView, TextView detailView, LinearLayout card) {
                super(root);
                this.dot = dot;
                this.timeView = timeView;
                this.appView = appView;
                this.badgeView = badgeView;
                this.detailView = detailView;
                this.card = card;
            }
        }

        @Override
        public VH onCreateViewHolder(ViewGroup parent, int viewType) {
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setLayoutParams(new RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            // Left timeline rail + dot
            LinearLayout rail = new LinearLayout(ctx);
            rail.setOrientation(LinearLayout.VERTICAL);
            rail.setGravity(Gravity.CENTER_HORIZONTAL);
            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(UiKit.dp(ctx, 20), ViewGroup.LayoutParams.MATCH_PARENT);
            rLp.setMarginEnd(UiKit.dp(ctx, 6));
            rail.setLayoutParams(rLp);

            View dot = new View(ctx);
            LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(UiKit.dp(ctx, 9), UiKit.dp(ctx, 9));
            dLp.topMargin = UiKit.dp(ctx, 14);
            rail.addView(dot, dLp);

            View line = new View(ctx);
            line.setBackgroundColor(UiKit.BORDER);
            LinearLayout.LayoutParams lLp = new LinearLayout.LayoutParams(UiKit.dp(ctx, 1), ViewGroup.LayoutParams.MATCH_PARENT);
            lLp.topMargin = UiKit.dp(ctx, 4);
            rail.addView(line, lLp);
            row.addView(rail);

            // Right Timeline Event Card
            LinearLayout card = UiKit.makeCard(ctx, true);
            card.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            ((LinearLayout.LayoutParams) card.getLayoutParams()).bottomMargin = UiKit.dp(ctx, 8);

            LinearLayout top = new LinearLayout(ctx);
            top.setOrientation(LinearLayout.HORIZONTAL);
            top.setGravity(Gravity.CENTER_VERTICAL);

            TextView timeView = new TextView(ctx);
            timeView.setTextColor(UiKit.TEXT_SUB);
            timeView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
            timeView.setTypeface(Typeface.MONOSPACE);
            timeView.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            top.addView(timeView);

            TextView badgeView = new TextView(ctx);
            badgeView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
            badgeView.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            badgeView.setPadding(UiKit.dp(ctx, 6), UiKit.dp(ctx, 2), UiKit.dp(ctx, 6), UiKit.dp(ctx, 2));
            top.addView(badgeView);
            card.addView(top);

            TextView appView = new TextView(ctx);
            appView.setTextColor(UiKit.TEXT_MAIN);
            appView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
            appView.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            appView.setPadding(0, UiKit.dp(ctx, 4), 0, UiKit.dp(ctx, 2));
            card.addView(appView);

            TextView detailView = new TextView(ctx);
            detailView.setTextColor(UiKit.TEXT_SUB);
            detailView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
            card.addView(detailView);

            row.addView(card);
            return new VH(row, dot, timeView, appView, badgeView, detailView, card);
        }

        @Override
        public void onBindViewHolder(VH h, int pos) {
            LivePermissionMonitorEngine.PermissionEvent ev = items.get(pos);
            int accent = LivePermissionMonitorEngine.SEV_ALERT.equals(ev.severity)
                    ? UiKit.ACCENT_DANGER
                    : (LivePermissionMonitorEngine.SEV_WARN.equals(ev.severity)
                    ? Color.parseColor("#F59E0B")
                    : UiKit.ACCENT_BLUE);

            GradientDrawable dotBg = new GradientDrawable();
            dotBg.setShape(GradientDrawable.OVAL);
            dotBg.setColor(accent);
            h.dot.setBackground(dotBg);

            String dur = ev.durationMs > 0
                    ? String.format(Locale.US, " • %.1fs", ev.durationMs / 1000.0)
                    : "";
            h.timeView.setText(ev.timeDisplay + dur);

            h.badgeView.setText(ev.opName);
            h.badgeView.setTextColor(accent);
            GradientDrawable bBg = new GradientDrawable();
            bBg.setColor(UiKit.BG_CARD_ALT);
            bBg.setCornerRadius(UiKit.dp(ctx, 6));
            bBg.setStroke(UiKit.dp(ctx, 1), accent);
            h.badgeView.setBackground(bBg);

            h.appView.setText(ev.appLabel + "  [" + ev.uidState + "]");
            h.detailView.setText(ev.reason + "\n" + ev.packageName);
            h.detailView.setTextColor(LivePermissionMonitorEngine.SEV_ALERT.equals(ev.severity) ? UiKit.ACCENT_DANGER : UiKit.TEXT_SUB);
            h.card.setOnClickListener(v -> listener.onClick(ev));
        }

        @Override
        public int getItemCount() {
            return items.size();
        }
    }
}
