package com.agy.devhub;

import android.Manifest;
import android.app.AppOpsManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * MSFVENOME Live Permission Monitor Engine.
 * Combines:
 * 1) Real-time AppOpsManager listeners (OnOpActiveChangedListener API 30+, OnOpChangedListener API 26+)
 * 2) Shizuku dumpsys appops Discrete History (Android 12+) & legacy Access/Reject dumps (Android 8-11 / One UI)
 * 3) Runtime permission grant/revoke diffing via PackageManager
 * 4) Anomaly & background-access alert engine + persistent JSON timeline
 */
public final class LivePermissionMonitorEngine {

    public static final String CAT_CAMERA = "CAMERA";
    public static final String CAT_MIC = "MIC";
    public static final String CAT_LOCATION = "LOCATION";
    public static final String CAT_PERM_CHANGE = "PERM_CHANGE";

    public static final String SEV_INFO = "INFO";
    public static final String SEV_WARN = "WARN";
    public static final String SEV_ALERT = "ALERT";

    private static final String PREFS = "devhub_perm_monitor";
    private static final String KEY_PERM_SNAP = "runtime_perm_snapshot";
    private static final String KEY_MODE_SNAP = "appops_mode_snapshot";
    private static final String KEY_ALERT_NOTIFS = "alert_notifications_enabled";
    private static final String TIMELINE_FILE = "perm_timeline.json";
    private static final String CHANNEL_ALERTS = "msf_perm_alerts";
    private static final int MAX_EVENTS = 1200;

    private static final String[] WATCHED_APP_OPS = {
            AppOpsManager.OPSTR_CAMERA,
            AppOpsManager.OPSTR_RECORD_AUDIO,
            AppOpsManager.OPSTR_FINE_LOCATION,
            AppOpsManager.OPSTR_COARSE_LOCATION
    };

    private static final String[] WATCHED_RUNTIME_PERMS = {
            Manifest.permission.CAMERA,
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
    };

    private static final Set<String> TRUSTED_CAMERA_OR_TELEPHONY = new HashSet<>(Arrays.asList(
            "android",
            "com.android.systemui",
            "com.android.phone",
            "com.sec.android.app.camera",
            "com.android.camera",
            "com.android.camera2",
            "com.google.android.GoogleCamera",
            "com.sec.epdg",
            "com.sec.imsservice",
            "com.samsung.android.smartface",
            "com.google.android.gms"
    ));

    public interface UpdateListener {
        void onMonitorUpdated();
    }

    public static final class PermissionEvent {
        public final String dedupeKey;
        public final long timestampMs;
        public final String timeDisplay;
        public final String packageName;
        public final String appLabel;
        public final String category;   // CAMERA, MIC, LOCATION, PERM_CHANGE
        public final String opName;
        public final String action;     // ACTIVE_NOW, ENDED, ACCESS, REJECTED, MODE_CHANGED, PERM_GRANTED, PERM_REVOKED
        public final String uidState;   // top, fgsvc, bg, cch, pers-s, runtime
        public final long durationMs;
        public final String severity;   // INFO, WARN, ALERT
        public final String reason;
        public final String source;     // APPOPS_LIVE, DISCRETE_DB, DUMPSYS_OP, PERM_DIFF

        public PermissionEvent(
                String dedupeKey, long timestampMs, String timeDisplay,
                String packageName, String appLabel, String category, String opName,
                String action, String uidState, long durationMs,
                String severity, String reason, String source
        ) {
            this.dedupeKey = dedupeKey;
            this.timestampMs = timestampMs;
            this.timeDisplay = timeDisplay;
            this.packageName = packageName;
            this.appLabel = appLabel;
            this.category = category;
            this.opName = opName;
            this.action = action;
            this.uidState = uidState;
            this.durationMs = durationMs;
            this.severity = severity;
            this.reason = reason;
            this.source = source;
        }

        public JSONObject toJson() {
            JSONObject o = new JSONObject();
            try {
                o.put("id", dedupeKey);
                o.put("timestampMs", timestampMs);
                o.put("time", timeDisplay);
                o.put("packageName", packageName);
                o.put("appLabel", appLabel);
                o.put("category", category);
                o.put("opName", opName);
                o.put("action", action);
                o.put("uidState", uidState);
                o.put("durationMs", durationMs);
                o.put("severity", severity);
                o.put("reason", reason);
                o.put("source", source);
            } catch (Throwable ignored) {
            }
            return o;
        }

        public static PermissionEvent fromJson(JSONObject o) {
            if (o == null) return null;
            return new PermissionEvent(
                    o.optString("id", ""),
                    o.optLong("timestampMs", 0L),
                    o.optString("time", ""),
                    o.optString("packageName", ""),
                    o.optString("appLabel", ""),
                    o.optString("category", CAT_PERM_CHANGE),
                    o.optString("opName", ""),
                    o.optString("action", "ACCESS"),
                    o.optString("uidState", ""),
                    o.optLong("durationMs", 0L),
                    o.optString("severity", SEV_INFO),
                    o.optString("reason", ""),
                    o.optString("source", "")
            );
        }
    }

    private static LivePermissionMonitorEngine sInstance;

    private final Context appContext;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService ioExecutor = Executors.newSingleThreadExecutor();
    private final CopyOnWriteArrayList<UpdateListener> listeners = new CopyOnWriteArrayList<>();

    private final List<PermissionEvent> timeline = new ArrayList<>();
    private final Set<String> seenKeys = new HashSet<>();
    private final Map<String, String> activeSensors = new HashMap<>(); // opName -> pkg|label
    private final Map<String, String> labelCache = new HashMap<>();
    private final Map<String, Boolean> sysAppCache = new HashMap<>();
    private final AtomicBoolean isSyncing = new AtomicBoolean(false);
    private final Object notifyLock = new Object();

    private AppOpsManager.OnOpActiveChangedListener activeListener;
    private AppOpsManager.OnOpChangedListener modeListener;
    private boolean nativeActiveWatcherAttached = false;
    private boolean nativeModeWatcherAttached = false;
    private String watcherStatusNote = "";
    private int alertCounter = 0;
    private volatile long lastFullSyncMs = 0L;
    private volatile long lastNotifMs = 0L;
    private boolean notifyScheduled = false;

    public static synchronized LivePermissionMonitorEngine get(Context ctx) {
        if (sInstance == null) {
            sInstance = new LivePermissionMonitorEngine(ctx.getApplicationContext());
        }
        return sInstance;
    }

    private LivePermissionMonitorEngine(Context appContext) {
        this.appContext = appContext;
        loadTimelineFromDisk();
    }

    public void addListener(UpdateListener listener) {
        if (listener != null && !listeners.contains(listener)) {
            listeners.add(listener);
        }
    }

    public void removeListener(UpdateListener listener) {
        listeners.remove(listener);
    }

    private void notifyListeners() {
        synchronized (notifyLock) {
            if (notifyScheduled) return;
            notifyScheduled = true;
        }
        mainHandler.postDelayed(() -> {
            synchronized (notifyLock) {
                notifyScheduled = false;
            }
            for (UpdateListener l : listeners) {
                try {
                    l.onMonitorUpdated();
                } catch (Throwable ignored) {
                }
            }
        }, 350L);
    }

    public synchronized List<PermissionEvent> getTimelineCopy() {
        return new ArrayList<>(timeline);
    }

    public synchronized Map<String, String> getActiveSensorsCopy() {
        return new HashMap<>(activeSensors);
    }

    public boolean isNativeActiveWatcherAttached() {
        return nativeActiveWatcherAttached;
    }

    public boolean isNativeModeWatcherAttached() {
        return nativeModeWatcherAttached;
    }

    public String getWatcherStatusNote() {
        return watcherStatusNote;
    }

    private ShizukuHelper attachedShizuku;

    public void attachShizuku(ShizukuHelper sz) {
        if (sz != null) this.attachedShizuku = sz;
    }

    public boolean isAlertNotificationsEnabled() {
        return appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getBoolean(KEY_ALERT_NOTIFS, true);
    }

    public void setAlertNotificationsEnabled(boolean enabled) {
        appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_ALERT_NOTIFS, enabled).apply();
    }

    public boolean isAutoFreezeOnAlert() {
        return appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getBoolean("perm_auto_freeze_alert", false);
    }

    public void setAutoFreezeOnAlert(boolean enabled) {
        appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean("perm_auto_freeze_alert", enabled).apply();
    }

    public synchronized void clearTimeline() {
        timeline.clear();
        seenKeys.clear();
        alertCounter = 0;
        saveTimelineToDiskAsync();
        notifyListeners();
    }

    public boolean hasGetAppOpsStatsPermission() {
        return appContext.checkSelfPermission("android.permission.GET_APP_OPS_STATS")
                == PackageManager.PERMISSION_GRANTED;
    }

    public void attachNativeWatchers() {
        AppOpsManager aom = (AppOpsManager) appContext.getSystemService(Context.APP_OPS_SERVICE);
        if (aom == null) {
            watcherStatusNote = "AppOpsManager unavailable";
            return;
        }
        boolean changed = false;

        if (Build.VERSION.SDK_INT >= 30 && !nativeActiveWatcherAttached) {
            try {
                activeListener = new AppOpsManager.OnOpActiveChangedListener() {
                    @Override
                    public void onOpActiveChanged(String op, int uid, String packageName, boolean active) {
                        handleLiveActiveOp(op, uid, packageName, active);
                    }

                    @Override
                    public void onOpActiveChanged(String op, int uid, String packageName, String attributionTag,
                                                  int virtualDeviceId, boolean active, int attributionFlags, int attributionChainId) {
                        handleLiveActiveOp(op, uid, packageName, active);
                    }
                };
                aom.startWatchingActive(WATCHED_APP_OPS, ioExecutor, activeListener);
                nativeActiveWatcherAttached = true;
                changed = true;
            } catch (SecurityException se) {
                nativeActiveWatcherAttached = false;
                watcherStatusNote = "GET_APP_OPS_STATS / Shizuku fallback active";
            } catch (Throwable t) {
                nativeActiveWatcherAttached = false;
                watcherStatusNote = t.getMessage() != null ? t.getMessage() : "Watcher restricted";
            }
        }

        if (!nativeModeWatcherAttached) {
            try {
                modeListener = (op, packageName) -> handleLiveModeChanged(op, packageName);
                for (String op : WATCHED_APP_OPS) {
                    aom.startWatchingMode(op, null, 0, modeListener);
                }
                nativeModeWatcherAttached = true;
                changed = true;
            } catch (Throwable ignored) {
                nativeModeWatcherAttached = false;
            }
        }
        if (changed) notifyListeners();
    }

    public void detachNativeWatchers() {
        AppOpsManager aom = (AppOpsManager) appContext.getSystemService(Context.APP_OPS_SERVICE);
        if (aom != null) {
            try {
                if (activeListener != null && Build.VERSION.SDK_INT >= 30) {
                    aom.stopWatchingActive(activeListener);
                }
            } catch (Throwable ignored) {
            }
            try {
                if (modeListener != null) {
                    aom.stopWatchingMode(modeListener);
                }
            } catch (Throwable ignored) {
            }
        }
        nativeActiveWatcherAttached = false;
        nativeModeWatcherAttached = false;
    }

    private void handleLiveActiveOp(String op, int uid, String pkg, boolean active) {
        if (pkg == null || pkg.isEmpty()) return;
        String normOp = normalizeOpName(op);
        String cat = opToCategory(normOp);
        String label = resolveAppLabel(pkg);

        synchronized (this) {
            if (active) {
                activeSensors.put(cat, pkg + "|" + label);
            } else {
                activeSensors.remove(cat);
            }
        }

        long now = System.currentTimeMillis();
        String timeStr = formatTime(now);
        boolean isSystemOrTrusted = isSystemApp(pkg) || TRUSTED_CAMERA_OR_TELEPHONY.contains(pkg);
        String sev = (active && !isSystemOrTrusted && (CAT_CAMERA.equals(cat) || CAT_MIC.equals(cat)))
                ? SEV_WARN : SEV_INFO;
        String reason = active
                ? ("Live " + cat + " stream started (UID " + uid + ")")
                : ("Live " + cat + " stream ended");

        String key = "LIVE|" + pkg + "|" + normOp + "|" + active + "|" + (now / 1000L);
        PermissionEvent ev = new PermissionEvent(
                key, now, timeStr, pkg, label, cat, normOp,
                active ? "ACTIVE_NOW" : "ENDED", "live", 0L, sev, reason, "APPOPS_LIVE"
        );
        addEventInternal(ev, false);
        notifyListeners();
    }

    private void handleLiveModeChanged(String op, String pkg) {
        if (pkg == null || pkg.isEmpty()) return;
        ioExecutor.execute(() -> {
            long now = System.currentTimeMillis();
            String timeStr = formatTime(now);
            String normOp = normalizeOpName(op);
            String label = resolveAppLabel(pkg);
            String mode = readAppOpModeSafely(normOp, pkg);
            String sev = "allow".equals(mode) ? SEV_ALERT : SEV_WARN;
            String reason = "AppOps mode changed: " + normOp + " -> " + mode;
            String key = "MODE|" + pkg + "|" + normOp + "|" + mode + "|" + (now / 2000L);

            PermissionEvent ev = new PermissionEvent(
                    key, now, timeStr, pkg, label, CAT_PERM_CHANGE, normOp,
                    "MODE_CHANGED", "policy", 0L, sev, reason, "APPOPS_LIVE"
            );
            addEventInternal(ev, true);
            notifyListeners();
        });
    }

    public void grantStatsAndSyncIfStaleAsync(ShizukuHelper shizuku, boolean ar, Runnable onDone) {
        long now = System.currentTimeMillis();
        if (now - lastFullSyncMs < 15_000L || isSyncing.get()) {
            attachNativeWatchers();
            if (onDone != null) mainHandler.post(onDone);
            return;
        }
        grantStatsAndSyncAsync(shizuku, ar, onDone);
    }

    public void syncLightweightBackgroundTick(boolean ar) {
        if (isSyncing.get()) return;
        ioExecutor.execute(() -> {
            if (!isSyncing.compareAndSet(false, true)) return;
            try {
                attachNativeWatchers();
                syncRuntimePermissionsSnapshot(ar);
            } catch (Throwable ignored) {
            } finally {
                isSyncing.set(false);
            }
        });
    }

    public void grantStatsAndSyncAsync(ShizukuHelper shizuku, boolean ar, Runnable onDone) {
        if (!isSyncing.compareAndSet(false, true)) {
            if (onDone != null) mainHandler.post(onDone);
            return;
        }
        if (shizuku != null && shizuku.hasShizukuPermission()) {
            String pkg = ShizukuHelper.shellQuote(appContext.getPackageName());
            String grantCmd = "pm grant " + pkg + " android.permission.GET_APP_OPS_STATS 2>/dev/null; "
                    + "pm grant " + pkg + " android.permission.PACKAGE_USAGE_STATS 2>/dev/null; "
                    + "pm grant " + pkg + " android.permission.POST_NOTIFICATIONS 2>/dev/null; "
                    + "cmd appops set " + pkg + " GET_USAGE_STATS allow 2>/dev/null; echo GRANTED";
            shizuku.runCommandAsync(grantCmd, r -> {
                attachNativeWatchers();
                runSyncSourcesInternal(shizuku, ar, onDone);
            });
        } else {
            attachNativeWatchers();
            runSyncSourcesInternal(shizuku, ar, onDone);
        }
    }

    public void syncAllSourcesAsync(ShizukuHelper shizuku, boolean ar, Runnable onDone) {
        if (!isSyncing.compareAndSet(false, true)) {
            if (onDone != null) mainHandler.post(onDone);
            return;
        }
        runSyncSourcesInternal(shizuku, ar, onDone);
    }

    private void runSyncSourcesInternal(ShizukuHelper shizuku, boolean ar, Runnable onDone) {
        ioExecutor.execute(() -> {
            try {
                syncRuntimePermissionsSnapshot(ar);
            } catch (Throwable ignored) {
            }
            if (shizuku == null || !shizuku.hasShizukuPermission()) {
                lastFullSyncMs = System.currentTimeMillis();
                isSyncing.set(false);
                notifyListeners();
                if (onDone != null) mainHandler.post(onDone);
                return;
            }

            // Capped lightweight dumpsys query per op to avoid AppOpsService lock stalls on system_server
            String cmd;
            if (Build.VERSION.SDK_INT >= 31) {
                cmd = "echo '===DISCRETE==='; "
                        + "for op in CAMERA RECORD_AUDIO FINE_LOCATION COARSE_LOCATION; do "
                        + "dumpsys appops --history --include-discrete 15 --op $op 2>/dev/null | head -n 120; "
                        + "done; "
                        + "echo '===RUNNING==='; "
                        + "for op in CAMERA RECORD_AUDIO FINE_LOCATION COARSE_LOCATION; do "
                        + "dumpsys appops --op $op 2>/dev/null | grep -E '^    Package |^      (CAMERA|RECORD_AUDIO|FINE_LOCATION|COARSE_LOCATION):|\\(running\\)' | head -n 120; "
                        + "done";
            } else {
                cmd = "echo '===LEGACY==='; "
                        + "for op in CAMERA RECORD_AUDIO FINE_LOCATION COARSE_LOCATION; do "
                        + "echo \"--OP:$op--\"; "
                        + "dumpsys appops --op $op 2>/dev/null | grep -E '^    Package |^      [A-Z_]+:|Access:|Reject:' | head -n 120; "
                        + "done";
            }

            shizuku.runCommandAsync(cmd, res -> ioExecutor.execute(() -> {
                try {
                    if (res != null && res.ok && res.output != null) {
                        parseShizukuDump(res.output, ar);
                    }
                    saveTimelineToDiskAsync();
                } catch (Throwable ignored) {
                } finally {
                    lastFullSyncMs = System.currentTimeMillis();
                    isSyncing.set(false);
                    notifyListeners();
                    if (onDone != null) mainHandler.post(onDone);
                }
            }));
        });
    }

    private void syncRuntimePermissionsSnapshot(boolean ar) {
        SharedPreferences sp = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String rawPrev = sp.getString(KEY_PERM_SNAP, "");
        Map<String, String> prevMap = decodeStringMap(rawPrev);
        Map<String, String> nextMap = new HashMap<>();

        PackageManager pm = appContext.getPackageManager();
        List<PackageInfo> packages;
        try {
            packages = pm.getInstalledPackages(PackageManager.GET_PERMISSIONS);
        } catch (Throwable ignored) {
            return;
        }

        boolean hasBaseline = !prevMap.isEmpty();
        long now = System.currentTimeMillis();
        String timeStr = formatTime(now);

        for (PackageInfo pi : packages) {
            if (pi.requestedPermissions == null || pi.requestedPermissionsFlags == null) continue;
            String pkg = pi.packageName;
            StringBuilder grantedBits = new StringBuilder();
            for (int i = 0; i < pi.requestedPermissions.length; i++) {
                String perm = pi.requestedPermissions[i];
                for (String watched : WATCHED_RUNTIME_PERMS) {
                    if (watched.equals(perm)) {
                        boolean granted = i < pi.requestedPermissionsFlags.length
                                && (pi.requestedPermissionsFlags[i] & PackageInfo.REQUESTED_PERMISSION_GRANTED) != 0;
                        grantedBits.append(shortPerm(perm)).append(granted ? ":1;" : ":0;");
                    }
                }
            }
            String curState = grantedBits.toString();
            if (curState.isEmpty()) continue;
            nextMap.put(pkg, curState);

            if (hasBaseline) {
                String oldState = prevMap.get(pkg);
                if (oldState == null || !oldState.equals(curState)) {
                    for (String watched : WATCHED_RUNTIME_PERMS) {
                        String tokenOn = shortPerm(watched) + ":1;";
                        boolean wasOn = oldState != null && oldState.contains(tokenOn);
                        boolean isOn = curState.contains(tokenOn);
                        if (wasOn != isOn) {
                            String lbl = resolveAppLabel(pkg);
                            String action = isOn ? "PERM_GRANTED" : "PERM_REVOKED";
                            String sev = (isOn && !isSystemApp(pkg)) ? SEV_ALERT : SEV_INFO;
                            String reason = isOn
                                    ? Strings.t(ar, "تم منح إذن " + shortPerm(watched) + " للتطبيق", "Granted " + shortPerm(watched) + " permission")
                                    : Strings.t(ar, "تم سحب إذن " + shortPerm(watched) + " من التطبيق", "Revoked " + shortPerm(watched) + " permission");
                            PermissionEvent ev = new PermissionEvent(
                                    "PERM|" + pkg + "|" + watched + "|" + action + "|" + (now / 3000L),
                                    now, timeStr, pkg, lbl, CAT_PERM_CHANGE, shortPerm(watched),
                                    action, "runtime", 0L, sev, reason, "PERM_DIFF"
                            );
                            addEventInternal(ev, isOn && !isSystemApp(pkg));
                        }
                    }
                }
            }
        }
        sp.edit().putString(KEY_PERM_SNAP, encodeStringMap(nextMap)).apply();
    }

    private void parseShizukuDump(String raw, boolean ar) {
        String[] lines = raw.split("\\r?\\n");
        String section = "";
        String currentPkg = "";
        String currentOp = "";
        Map<String, String> runningNow = new HashMap<>();

        SharedPreferences sp = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        Map<String, String> prevModes = decodeStringMap(sp.getString(KEY_MODE_SNAP, ""));
        Map<String, String> nextModes = new HashMap<>(prevModes);
        boolean hasModeBaseline = !prevModes.isEmpty();

        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US);
        Pattern legacyAccessPat = Pattern.compile("(Access|Reject):\\s*(?:\\[([^\\]]+)\\])?\\s*(\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}\\.\\d{3})(?:.*?duration=\\+?([^\\s]+))?");
        List<PermissionEvent> batch = new ArrayList<>();
        PermissionEvent latestRecentAlert = null;

        for (String line : lines) {
            if (batch.size() >= 400) break;
            String trimmed = line.trim();
            if ("===DISCRETE===".equals(trimmed)) { section = "DISCRETE"; continue; }
            if ("===RUNNING===".equals(trimmed)) { section = "RUNNING"; continue; }
            if ("===LEGACY===".equals(trimmed)) { section = "LEGACY"; continue; }

            if ("DISCRETE".equals(section)) {
                // UID|PACKAGE_NAME|DEVICE_ID|OP_NAME|ATTRIBUTION_TAG|ACCESS_TIME|ACCESS_COUNTS|REJECT_COUNTS|DURATION|UID_STATE|...
                if (!Character.isDigit(trimmed.isEmpty() ? ' ' : trimmed.charAt(0))) continue;
                String[] parts = trimmed.split("\\|");
                if (parts.length < 10) continue;
                String pkg = parts[1].trim();
                String opName = parts[3].trim();
                String accessTime = parts[5].trim();
                long accessCount = safeLong(parts[6], 0);
                long rejectCount = safeLong(parts[7], 0);
                long durationMs = safeLong(parts[8], 0);
                String uidState = parts[9].trim();

                if (accessCount == 0 && durationMs == 0 && rejectCount == 0) continue;
                long ts = parseTimestamp(sdf, accessTime);
                String cat = opToCategory(opName);
                String lbl = resolveAppLabel(pkg);
                String action = rejectCount > 0 ? "REJECTED" : "ACCESS";

                Evaluation eval = evaluateAnomaly(pkg, cat, opName, action, uidState, durationMs, rejectCount, ar);
                String key = "DISC|" + pkg + "|" + opName + "|" + accessTime + "|" + action + "|" + durationMs;
                PermissionEvent ev = new PermissionEvent(
                        key, ts, trimMillis(accessTime), pkg, lbl, cat, opName,
                        action, uidState, durationMs, eval.severity, eval.reason, "DISCRETE_DB"
                );
                batch.add(ev);
                if (SEV_ALERT.equals(eval.severity)) latestRecentAlert = ev;
            } else if ("RUNNING".equals(section) || "LEGACY".equals(section)) {
                if (trimmed.startsWith("--OP:")) {
                    currentOp = trimmed.substring(5, trimmed.length() - 2);
                    continue;
                }
                if (line.startsWith("    Package ") && trimmed.endsWith(":")) {
                    currentPkg = trimmed.substring("Package ".length(), trimmed.length() - 1).trim();
                    continue;
                }
                if (currentPkg.isEmpty()) continue;

                if (trimmed.matches("^(CAMERA|RECORD_AUDIO|FINE_LOCATION|COARSE_LOCATION):.*")) {
                    int colon = trimmed.indexOf(':');
                    currentOp = trimmed.substring(0, colon).trim();
                    String rest = trimmed.substring(colon + 1);
                    int mIdx = rest.indexOf("mode=");
                    if (mIdx >= 0) {
                        String mode = rest.substring(mIdx + 5).split("\\s+")[0].trim();
                        String mk = currentPkg + "|" + currentOp;
                        nextModes.put(mk, mode);
                        if (hasModeBaseline) {
                            String oldMode = prevModes.get(mk);
                            if (oldMode != null && !oldMode.equals(mode)) {
                                long now = System.currentTimeMillis();
                                String sev = "allow".equals(mode) ? SEV_ALERT : SEV_WARN;
                                String reason = Strings.t(ar,
                                        "تغيّر وضع " + currentOp + ": " + oldMode + " -> " + mode,
                                        currentOp + " mode changed: " + oldMode + " -> " + mode);
                                PermissionEvent ev = new PermissionEvent(
                                        "MDIFF|" + mk + "|" + mode + "|" + (now / 3000L),
                                        now, formatTime(now), currentPkg, resolveAppLabel(currentPkg),
                                        CAT_PERM_CHANGE, currentOp, "MODE_CHANGED", "policy", 0L,
                                        sev, reason, "APPOPS_MODE"
                                );
                                batch.add(ev);
                                if (SEV_ALERT.equals(sev)) latestRecentAlert = ev;
                            }
                        }
                    }
                    if (trimmed.contains("(running)")) {
                        runningNow.put(opToCategory(currentOp), currentPkg + "|" + resolveAppLabel(currentPkg));
                    }
                    continue;
                }

                if ("LEGACY".equals(section) && !currentOp.isEmpty()
                        && (trimmed.startsWith("Access:") || trimmed.startsWith("Reject:"))) {
                    Matcher m = legacyAccessPat.matcher(trimmed);
                    if (m.find()) {
                        String kind = "Reject".equals(m.group(1)) ? "REJECTED" : "ACCESS";
                        String uidState = m.group(2) != null ? m.group(2) : "unknown";
                        String timeStr = m.group(3);
                        long ts = parseTimestamp(sdf, timeStr);
                        long durMs = parseDurationString(m.group(4));
                        String cat = opToCategory(currentOp);
                        Evaluation eval = evaluateAnomaly(currentPkg, cat, currentOp, kind, uidState, durMs,
                                "REJECTED".equals(kind) ? 1 : 0, ar);
                        String key = "LEG|" + currentPkg + "|" + currentOp + "|" + timeStr + "|" + kind;
                        PermissionEvent ev = new PermissionEvent(
                                key, ts, trimMillis(timeStr), currentPkg, resolveAppLabel(currentPkg),
                                cat, currentOp, kind, uidState, durMs, eval.severity, eval.reason, "DUMPSYS_OP"
                        );
                        batch.add(ev);
                        if (SEV_ALERT.equals(eval.severity)) latestRecentAlert = ev;
                    }
                }
            }
        }
        addEventsBatch(batch, latestRecentAlert);

        if ("RUNNING".equals(section)) {
            synchronized (this) {
                for (Map.Entry<String, String> e : runningNow.entrySet()) {
                    activeSensors.put(e.getKey(), e.getValue());
                }
            }
        }
        sp.edit().putString(KEY_MODE_SNAP, encodeStringMap(nextModes)).apply();
    }

    private static final class Evaluation {
        final String severity;
        final String reason;

        Evaluation(String severity, String reason) {
            this.severity = severity;
            this.reason = reason;
        }
    }

    private Evaluation evaluateAnomaly(
            String pkg, String cat, String opName, String action,
            String uidState, long durationMs, long rejectCount, boolean ar
    ) {
        String st = uidState != null ? uidState.toLowerCase(Locale.ROOT) : "";
        boolean isBg = !st.isEmpty() && !st.startsWith("top") && !st.equals("fg") && !st.equals("live");
        boolean isThirdParty = !isSystemApp(pkg) && !TRUSTED_CAMERA_OR_TELEPHONY.contains(pkg);

        if ("REJECTED".equals(action) || rejectCount > 0) {
            return new Evaluation(SEV_WARN, Strings.t(ar,
                    "محاولة وصول مرفوضة إلى " + opName + " (" + uidState + ")",
                    "Blocked attempt to access " + opName + " (" + uidState + ")"));
        }
        if (isBg && isThirdParty && (CAT_CAMERA.equals(cat) || CAT_MIC.equals(cat))) {
            return new Evaluation(SEV_ALERT, Strings.t(ar,
                    "وصول بالخلفية إلى " + opName + " أثناء حالة [" + uidState + "]",
                    "Background " + opName + " access while in [" + uidState + "]"));
        }
        if (isBg && isThirdParty && CAT_LOCATION.equals(cat) && durationMs > 60000) {
            return new Evaluation(SEV_ALERT, Strings.t(ar,
                    "تتبع موقع طويل بالخلفية (" + (durationMs / 1000) + "ث)",
                    "Extended background location tracking (" + (durationMs / 1000) + "s)"));
        }
        if (isBg && isThirdParty && CAT_LOCATION.equals(cat)) {
            return new Evaluation(SEV_WARN, Strings.t(ar,
                    "وصول للموقع خارج الواجهة [" + uidState + "]",
                    "Non-foreground location access [" + uidState + "]"));
        }
        return new Evaluation(SEV_INFO, Strings.t(ar,
                "استخدام طبيعي في [" + (uidState.isEmpty() ? "foreground" : uidState) + "]",
                "Foreground / expected usage [" + (uidState.isEmpty() ? "foreground" : uidState) + "]"));
    }

    private void addEventsBatch(List<PermissionEvent> batch, PermissionEvent latestAlert) {
        if (batch == null || batch.isEmpty()) return;
        boolean addedAny = false;
        synchronized (this) {
            for (PermissionEvent ev : batch) {
                if (ev == null || ev.dedupeKey.isEmpty() || seenKeys.contains(ev.dedupeKey)) continue;
                seenKeys.add(ev.dedupeKey);
                timeline.add(ev);
                addedAny = true;
            }
            if (addedAny) {
                Collections.sort(timeline, (a, b) -> Long.compare(b.timestampMs, a.timestampMs));
                while (timeline.size() > MAX_EVENTS) {
                    PermissionEvent removed = timeline.remove(timeline.size() - 1);
                    seenKeys.remove(removed.dedupeKey);
                }
            }
        }
        if (addedAny && latestAlert != null && isAlertNotificationsEnabled()
                && Math.abs(System.currentTimeMillis() - latestAlert.timestampMs) < 120_000L) {
            dispatchAlertNotification(latestAlert);
        }
    }

    private void addEventInternal(PermissionEvent ev, boolean notifyIfRecentAlert) {
        if (ev == null || ev.dedupeKey.isEmpty()) return;
        boolean added = false;
        synchronized (this) {
            if (seenKeys.contains(ev.dedupeKey)) return;
            seenKeys.add(ev.dedupeKey);
            timeline.add(0, ev);
            if (timeline.size() > 1 && timeline.get(0).timestampMs < timeline.get(1).timestampMs) {
                Collections.sort(timeline, (a, b) -> Long.compare(b.timestampMs, a.timestampMs));
            }
            while (timeline.size() > MAX_EVENTS) {
                PermissionEvent removed = timeline.remove(timeline.size() - 1);
                seenKeys.remove(removed.dedupeKey);
            }
            added = true;
        }
        // Only raise push notification for genuinely recent events (within last 2 minutes)
        if (added && notifyIfRecentAlert && Math.abs(System.currentTimeMillis() - ev.timestampMs) < 120_000L) {
            if (isAlertNotificationsEnabled()) {
                dispatchAlertNotification(ev);
            }
            if (isAutoFreezeOnAlert() && SEV_ALERT.equals(ev.severity)
                    && ev.packageName != null && !ev.packageName.isEmpty()
                    && !appContext.getPackageName().equals(ev.packageName)
                    && !isSystemApp(ev.packageName)) {
                autoFreezeOffendingApp(ev.packageName, ev.appLabel, ev.opName);
            }
        }
    }

    private void autoFreezeOffendingApp(String pkg, String label, String opName) {
        if (!pkg.matches("[a-zA-Z0-9._]+")) return;
        ioExecutor.execute(() -> {
            try {
                boolean stopped = false;
                if (attachedShizuku != null && attachedShizuku.hasShizukuPermission()) {
                    attachedShizuku.runCommandAsync("am force-stop " + pkg, r -> {});
                    ShizuWallDialog.blockPackageViaShizukuAsync(appContext, attachedShizuku, pkg, true, null);
                    stopped = true;
                } else if (BuiltInAdbManager.get(appContext).isConnected()) {
                    BuiltInAdbManager.get(appContext).runShellBlocking("am force-stop " + pkg);
                    ShizuWallDialog.blockPackageViaShizukuAsync(appContext, null, pkg, true, null);
                    stopped = true;
                }
                if (stopped) {
                    long now = System.currentTimeMillis();
                    PermissionEvent stopEv = new PermissionEvent(
                            "AUTOFZ|" + pkg + "|" + (now / 5000L),
                            now, formatTime(now), pkg, label, CAT_PERM_CHANGE,
                            "AUTO_FREEZE", "FORCE_STOP + NET_BLOCK", "watchdog", 0L,
                            SEV_WARN, "Watchdog Force-Stopped & ShizuWall-Blocked after unexpected " + opName, "SHIZUKU_WATCHDOG"
                    );
                    addEventInternal(stopEv, false);
                }
            } catch (Throwable ignored) {
            }
        });
    }

    private void dispatchAlertNotification(PermissionEvent ev) {
        long now = System.currentTimeMillis();
        if (now - lastNotifMs < 5_000L) return;
        lastNotifMs = now;
        try {
            NotificationManager nm = (NotificationManager) appContext.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationChannel ch = new NotificationChannel(
                        CHANNEL_ALERTS,
                        "MSFVENOME Security Alerts",
                        NotificationManager.IMPORTANCE_HIGH
                );
                ch.setDescription("Unexpected background Camera/Mic/Location & Permission alerts");
                nm.createNotificationChannel(ch);
            }
            Intent openIntent = new Intent(appContext, MainActivity.class);
            openIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent pi = PendingIntent.getActivity(
                    appContext, 101, openIntent, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

            Notification.Builder b = Build.VERSION.SDK_INT >= 26
                    ? new Notification.Builder(appContext, CHANNEL_ALERTS)
                    : new Notification.Builder(appContext);
            b.setSmallIcon(R.drawable.ic_vec_shield)
                    .setContentTitle("MSFVENOME Alert: " + ev.appLabel)
                    .setContentText(ev.opName + " — " + ev.reason)
                    .setContentIntent(pi)
                    .setAutoCancel(true);

            nm.notify(4000 + (++alertCounter % 20), b.build());
        } catch (Throwable ignored) {
        }
    }

    public String buildExportJsonString() {
        List<PermissionEvent> copy = getTimelineCopy();
        JSONObject root = new JSONObject();
        try {
            root.put("tool", "MSFVENOME Live Permission Monitor");
            root.put("exportedAt", formatTime(System.currentTimeMillis()));
            root.put("device", Build.MANUFACTURER + " " + Build.MODEL);
            root.put("androidVersion", Build.VERSION.RELEASE + " (SDK " + Build.VERSION.SDK_INT + ")");
            root.put("nativeActiveWatcherAttached", nativeActiveWatcherAttached);
            root.put("nativeModeWatcherAttached", nativeModeWatcherAttached);

            int alerts = 0, cam = 0, mic = 0, loc = 0, perms = 0;
            JSONArray arr = new JSONArray();
            for (PermissionEvent e : copy) {
                arr.put(e.toJson());
                if (SEV_ALERT.equals(e.severity)) alerts++;
                if (CAT_CAMERA.equals(e.category)) cam++;
                else if (CAT_MIC.equals(e.category)) mic++;
                else if (CAT_LOCATION.equals(e.category)) loc++;
                else if (CAT_PERM_CHANGE.equals(e.category)) perms++;
            }
            JSONObject summary = new JSONObject();
            summary.put("totalEvents", copy.size());
            summary.put("alerts", alerts);
            summary.put("cameraEvents", cam);
            summary.put("micEvents", mic);
            summary.put("locationEvents", loc);
            summary.put("permissionChanges", perms);
            root.put("summary", summary);
            root.put("timeline", arr);
            return root.toString(2);
        } catch (Throwable t) {
            return "{\"error\":\"" + t.getMessage() + "\"}";
        }
    }

    public void writeExportToUri(android.net.Uri uri) throws Exception {
        String json = buildExportJsonString();
        try (OutputStream os = appContext.getContentResolver().openOutputStream(uri)) {
            if (os == null) throw new Exception("Cannot write URI");
            os.write(json.getBytes(StandardCharsets.UTF_8));
        }
    }

    private void loadTimelineFromDisk() {
        File f = new File(appContext.getFilesDir(), TIMELINE_FILE);
        if (!f.exists()) return;
        try (FileInputStream fis = new FileInputStream(f);
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            int r;
            while ((r = fis.read(buf)) != -1) bos.write(buf, 0, r);
            JSONArray arr = new JSONArray(bos.toString(StandardCharsets.UTF_8.name()));
            synchronized (this) {
                timeline.clear();
                seenKeys.clear();
                for (int i = 0; i < arr.length(); i++) {
                    PermissionEvent ev = PermissionEvent.fromJson(arr.optJSONObject(i));
                    if (ev != null && !ev.dedupeKey.isEmpty() && !seenKeys.contains(ev.dedupeKey)) {
                        seenKeys.add(ev.dedupeKey);
                        timeline.add(ev);
                    }
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private void saveTimelineToDiskAsync() {
        List<PermissionEvent> copy = getTimelineCopy();
        ioExecutor.execute(() -> {
            try {
                JSONArray arr = new JSONArray();
                for (PermissionEvent e : copy) arr.put(e.toJson());
                File f = new File(appContext.getFilesDir(), TIMELINE_FILE);
                try (FileOutputStream fos = new FileOutputStream(f)) {
                    fos.write(arr.toString().getBytes(StandardCharsets.UTF_8));
                }
            } catch (Throwable ignored) {
            }
        });
    }

    private String resolveAppLabel(String pkg) {
        synchronized (labelCache) {
            String cached = labelCache.get(pkg);
            if (cached != null) return cached;
        }
        String label = pkg;
        try {
            PackageManager pm = appContext.getPackageManager();
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            CharSequence cs = pm.getApplicationLabel(ai);
            if (cs != null && cs.length() > 0) label = cs.toString();
        } catch (Throwable ignored) {
        }
        synchronized (labelCache) {
            labelCache.put(pkg, label);
        }
        return label;
    }

    private boolean isSystemApp(String pkg) {
        if ("android".equals(pkg) || "root".equals(pkg) || "shell".equals(pkg)) return true;
        synchronized (sysAppCache) {
            Boolean cached = sysAppCache.get(pkg);
            if (cached != null) return cached;
        }
        boolean sys = false;
        try {
            ApplicationInfo ai = appContext.getPackageManager().getApplicationInfo(pkg, 0);
            sys = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0
                    && (ai.flags & ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0;
        } catch (Throwable ignored) {
        }
        synchronized (sysAppCache) {
            sysAppCache.put(pkg, sys);
        }
        return sys;
    }

    private String readAppOpModeSafely(String op, String pkg) {
        try {
            AppOpsManager aom = (AppOpsManager) appContext.getSystemService(Context.APP_OPS_SERVICE);
            int uid = appContext.getPackageManager().getApplicationInfo(pkg, 0).uid;
            int mode = aom.checkOpNoThrow(op, uid, pkg);
            if (mode == AppOpsManager.MODE_ALLOWED) return "allow";
            if (mode == AppOpsManager.MODE_IGNORED) return "ignore";
            if (mode == AppOpsManager.MODE_ERRORED) return "errored";
            if (mode == AppOpsManager.MODE_DEFAULT) return "default";
            if (Build.VERSION.SDK_INT >= 29 && mode == 4) return "foreground";
            return String.valueOf(mode);
        } catch (Throwable ignored) {
            return "unknown";
        }
    }

    private static String normalizeOpName(String op) {
        if (op == null) return "";
        String u = op.toUpperCase(Locale.ROOT);
        if (u.contains("CAMERA")) return "CAMERA";
        if (u.contains("RECORD_AUDIO")) return "RECORD_AUDIO";
        if (u.contains("FINE_LOCATION")) return "FINE_LOCATION";
        if (u.contains("COARSE_LOCATION")) return "COARSE_LOCATION";
        return u;
    }

    private static String opToCategory(String opName) {
        if (opName == null) return CAT_PERM_CHANGE;
        String u = opName.toUpperCase(Locale.ROOT);
        if (u.contains("CAMERA")) return CAT_CAMERA;
        if (u.contains("AUDIO") || u.contains("MIC")) return CAT_MIC;
        if (u.contains("LOCATION")) return CAT_LOCATION;
        return CAT_PERM_CHANGE;
    }

    private static String shortPerm(String perm) {
        if (perm == null) return "";
        int dot = perm.lastIndexOf('.');
        return dot >= 0 ? perm.substring(dot + 1) : perm;
    }

    private static String formatTime(long ts) {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date(ts));
    }

    private static String trimMillis(String s) {
        int dot = s.indexOf('.');
        return dot > 0 ? s.substring(0, dot) : s;
    }

    private static long parseTimestamp(SimpleDateFormat sdf, String str) {
        try {
            Date d = sdf.parse(str);
            if (d != null) return d.getTime();
        } catch (Throwable ignored) {
        }
        return System.currentTimeMillis();
    }

    private static long safeLong(String s, long fallback) {
        try {
            return Long.parseLong(s.trim());
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    private static long parseDurationString(String dur) {
        if (dur == null || dur.isEmpty()) return 0L;
        long total = 0L;
        try {
            Matcher m = Pattern.compile("(\\d+)(d|h|m|s|ms)").matcher(dur);
            while (m.find()) {
                long v = Long.parseLong(m.group(1));
                String u = m.group(2);
                if ("ms".equals(u)) total += v;
                else if ("s".equals(u)) total += v * 1000L;
                else if ("m".equals(u)) total += v * 60_000L;
                else if ("h".equals(u)) total += v * 3_600_000L;
                else if ("d".equals(u)) total += v * 86_400_000L;
            }
        } catch (Throwable ignored) {
        }
        return total;
    }

    private static Map<String, String> decodeStringMap(String raw) {
        Map<String, String> map = new HashMap<>();
        if (raw == null || raw.isEmpty()) return map;
        try {
            JSONObject o = new JSONObject(raw);
            JSONArray names = o.names();
            if (names != null) {
                for (int i = 0; i < names.length(); i++) {
                    String k = names.getString(i);
                    map.put(k, o.optString(k, ""));
                }
            }
        } catch (Throwable ignored) {
        }
        return map;
    }

    private static String encodeStringMap(Map<String, String> map) {
        JSONObject o = new JSONObject();
        try {
            for (Map.Entry<String, String> e : map.entrySet()) {
                o.put(e.getKey(), e.getValue());
            }
        } catch (Throwable ignored) {
        }
        return o.toString();
    }
}
