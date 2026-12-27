package com.agy.devhub;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

/**
 * Lightweight persistent foreground security guard keeping native AppOpsManager live watchers
 * active without hammering system_server with dumpsys polling.
 */
public class PermissionMonitorService extends Service {

    private static final String CHANNEL_GUARD = "msf_perm_guard";
    private static final int NOTIF_ID = 3101;
    private static final long PERM_DIFF_INTERVAL_MS = 60_000L;

    public static volatile boolean isRunning = false;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private LivePermissionMonitorEngine engine;

    private final Runnable diffTask = new Runnable() {
        @Override
        public void run() {
            if (!isRunning) return;
            boolean ar = getSharedPreferences("devhub_prefs", MODE_PRIVATE).getBoolean("lang_ar", true);
            if (engine != null) {
                engine.syncLightweightBackgroundTick(ar);
            }
            SecurityPlaybooksManager.evaluateBackgroundTick(PermissionMonitorService.this, ar);
            handler.postDelayed(this, PERM_DIFF_INTERVAL_MS);
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        isRunning = true;
        engine = LivePermissionMonitorEngine.get(this);
        engine.attachNativeWatchers();
        startAsForeground();
        handler.postDelayed(diffTask, PERM_DIFF_INTERVAL_MS);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && "STOP_MONITOR".equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        isRunning = false;
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void startAsForeground() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null && Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL_GUARD,
                    "MSFVENOME Live Permission Guard",
                    NotificationManager.IMPORTANCE_LOW
            );
            nm.createNotificationChannel(ch);
        }

        Intent openApp = new Intent(this, MainActivity.class);
        openApp.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(this, 10, openApp, PendingIntent.FLAG_IMMUTABLE);

        Notification notif = (Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL_GUARD)
                : new Notification.Builder(this))
                .setSmallIcon(R.drawable.ic_vec_shield)
                .setContentTitle("MSFVENOME - Live Permission Guard")
                .setContentText("Monitoring Camera, Microphone, Location & Permission changes")
                .setContentIntent(pi)
                .setOngoing(true)
                .build();

        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        } else {
            startForeground(NOTIF_ID, notif);
        }
    }
}
