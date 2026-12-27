package com.agy.devhub;

import android.Manifest;
import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import rikka.shizuku.Shizuku;

/**
 * Coordinates Shizuku binder state, permission checks, UserService shell execution,
 * and direct Settings.Global / Private DNS updates.
 */
public final class ShizukuHelper {

    public static final String SHIZUKU_PKG = "moe.shizuku.privileged.api";
    private static final int REQ_PERMISSION = 7101;
    private static final int USER_SERVICE_VERSION = 6;

    public interface StatusListener {
        void onShizukuStatusChanged();
    }

    public interface CommandCallback {
        void onComplete(ExecResult result);
    }

    public static final class ExecResult {
        public final boolean ok;
        public final int exitCode;
        public final String output;
        public final boolean needsSetup;

        public ExecResult(boolean ok, int exitCode, String output, boolean needsSetup) {
            this.ok = ok;
            this.exitCode = exitCode;
            this.output = output != null ? output : "";
            this.needsSetup = needsSetup;
        }
    }

    public static final class DnsPreset {
        public final String titleAr;
        public final String titleEn;
        public final String descAr;
        public final String descEn;
        public final String mode;      // "hostname", "opportunistic", "off"
        public final String hostname;  // non-empty for "hostname"
        public final int badgeColor;

        public DnsPreset(String titleAr, String titleEn, String descAr, String descEn,
                         String mode, String hostname, int badgeColor) {
            this.titleAr = titleAr;
            this.titleEn = titleEn;
            this.descAr = descAr;
            this.descEn = descEn;
            this.mode = mode;
            this.hostname = hostname;
            this.badgeColor = badgeColor;
        }
    }

    private final Context appContext;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Object lock = new Object();

    private StatusListener statusListener;
    private IShellService shellService;
    private CountDownLatch pendingBindLatch;
    private boolean initialized = false;

    private final Shizuku.UserServiceArgs userServiceArgs;

    private final Shizuku.OnBinderReceivedListener binderReceivedListener = () -> notifyStatusChanged();
    private final Shizuku.OnBinderDeadListener binderDeadListener = () -> {
        synchronized (lock) {
            shellService = null;
        }
        notifyStatusChanged();
    };
    private final Shizuku.OnRequestPermissionResultListener permissionResultListener =
            (requestCode, grantResult) -> notifyStatusChanged();

    private final ServiceConnection serviceConnection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            synchronized (lock) {
                shellService = IShellService.Stub.asInterface(service);
                if (pendingBindLatch != null) {
                    pendingBindLatch.countDown();
                }
            }
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            synchronized (lock) {
                shellService = null;
            }
        }
    };

    public ShizukuHelper(Context context) {
        this.appContext = context.getApplicationContext();
        this.userServiceArgs = new Shizuku.UserServiceArgs(
                new ComponentName(appContext.getPackageName(), ShellUserService.class.getName()))
                .daemon(false)
                .processNameSuffix("shizuku_shell")
                .debuggable(false)
                .version(USER_SERVICE_VERSION);
    }

    public void init(StatusListener listener) {
        this.statusListener = listener;
        if (initialized) return;
        initialized = true;
        try {
            Shizuku.addBinderReceivedListenerSticky(binderReceivedListener);
            Shizuku.addBinderDeadListener(binderDeadListener);
            Shizuku.addRequestPermissionResultListener(permissionResultListener);
        } catch (Throwable ignored) {
        }
    }

    public void destroy() {
        statusListener = null;
        if (initialized) {
            initialized = false;
            try {
                Shizuku.removeBinderReceivedListener(binderReceivedListener);
                Shizuku.removeBinderDeadListener(binderDeadListener);
                Shizuku.removeRequestPermissionResultListener(permissionResultListener);
            } catch (Throwable ignored) {
            }
        }
        try {
            if (isBinderReady() && shellService != null) {
                Shizuku.unbindUserService(userServiceArgs, serviceConnection, true);
            }
        } catch (Throwable ignored) {
        }
        synchronized (lock) {
            shellService = null;
        }
        executor.shutdownNow();
    }

    private void notifyStatusChanged() {
        mainHandler.post(() -> {
            if (statusListener != null) {
                statusListener.onShizukuStatusChanged();
            }
        });
    }

    public boolean isShizukuInstalled() {
        try {
            appContext.getPackageManager().getPackageInfo(SHIZUKU_PKG, 0);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public boolean isBinderReady() {
        try {
            return Shizuku.pingBinder();
        } catch (Throwable ignored) {
            return false;
        }
    }

    public boolean isExternalShizukuAuthorized() {
        try {
            return isBinderReady() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public boolean isBuiltInAdbConnected() {
        return BuiltInAdbManager.get(appContext).isConnectedSafe();
    }

    public boolean hasShizukuPermission() {
        return isExternalShizukuAuthorized() || isBuiltInAdbConnected();
    }

    public int getShizukuUid() {
        try {
            return isBinderReady() ? Shizuku.getUid() : -1;
        } catch (Throwable ignored) {
            return -1;
        }
    }

    public boolean hasWriteSecureSettings() {
        try {
            return appContext.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS)
                    == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public boolean requestPermission() {
        if (!isBinderReady()) return false;
        try {
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                notifyStatusChanged();
                return true;
            }
            Shizuku.requestPermission(REQ_PERMISSION);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public boolean openShizukuApp(Context activityCtx) {
        try {
            Intent launch = activityCtx.getPackageManager().getLaunchIntentForPackage(SHIZUKU_PKG);
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                activityCtx.startActivity(launch);
                return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    public String getStatusSummary(boolean ar) {
        if (isExternalShizukuAuthorized()) {
            int uid = getShizukuUid();
            String priv = uid == 0 ? "Root (uid=0)" : "ADB Shell (uid=" + uid + ")";
            return Strings.t(ar, "متصل ومصرّح • " + priv, "Connected & Authorized • " + priv);
        }
        if (isBuiltInAdbConnected()) {
            return Strings.t(ar, "Shizuku المدمج متصل • ADB Shell (uid=2000)", "Built-in Shizuku Active • ADB (uid=2000)");
        }
        if (isBinderReady()) {
            return Strings.t(ar, "يعمل — بانتظار منح الصلاحية للتطبيق", "Running — Tap to grant permission");
        }
        if (isShizukuInstalled()) {
            return Strings.t(ar, "متوقف — شغّله من الزر المدمج بالأسفل", "Stopped — Activate via Built-in Controller");
        }
        return Strings.t(ar, "المدمج جاهز للتفعيل اللاسلكي (بدون روت)", "Built-in ADB ready (Wireless Debug)");
    }

    public void runCommandAsync(String command, CommandCallback callback) {
        executor.execute(() -> {
            ExecResult res = runCommandBlocking(command);
            mainHandler.post(() -> {
                if (callback != null) callback.onComplete(res);
            });
        });
    }

    private ExecResult runCommandBlocking(String command) {
        if (isExternalShizukuAuthorized()) {
            for (int attempt = 0; attempt < 2; attempt++) {
                IShellService svc = ensureBoundService();
                if (svc != null) {
                    try {
                        String raw = svc.exec(command);
                        return parseRawResult(raw);
                    } catch (Throwable t) {
                        synchronized (lock) {
                            shellService = null;
                        }
                        if (attempt == 1 && !isBuiltInAdbConnected()) {
                            return new ExecResult(false, -1, t.getMessage(), false);
                        }
                    }
                }
            }
        }
        if (isBuiltInAdbConnected()) {
            return BuiltInAdbManager.get(appContext).runShellBlocking(command);
        }
        if (!isBinderReady()) {
            return new ExecResult(false, -1, "Shizuku / Built-in ADB not connected yet", true);
        }
        return new ExecResult(false, -1, "Shizuku permission not granted", true);
    }

    private IShellService ensureBoundService() {
        CountDownLatch latchToWait;
        synchronized (lock) {
            if (shellService != null && shellService.asBinder().pingBinder()) {
                return shellService;
            }
            shellService = null;
            pendingBindLatch = new CountDownLatch(1);
            latchToWait = pendingBindLatch;
        }
        try {
            Shizuku.bindUserService(userServiceArgs, serviceConnection);
            latchToWait.await(5, TimeUnit.SECONDS);
        } catch (Throwable ignored) {
        }
        synchronized (lock) {
            return shellService;
        }
    }

    private static ExecResult parseRawResult(String raw) {
        if (raw == null) {
            return new ExecResult(false, -1, "Null response", false);
        }
        int nl = raw.indexOf('\n');
        if (nl < 0) {
            int code = safeInt(raw.trim(), 0);
            return new ExecResult(code == 0, code, "", false);
        }
        int code = safeInt(raw.substring(0, nl).trim(), 0);
        String body = raw.substring(nl + 1);
        return new ExecResult(code == 0, code, body, false);
    }

    private static int safeInt(String s, int fallback) {
        try {
            return Integer.parseInt(s);
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    public static String shellQuote(String value) {
        if (value == null) return "''";
        return "'" + value.replace("'", "'\\''") + "'";
    }

    public void applyPrivateDnsAsync(String mode, String hostname, CommandCallback callback) {
        String cleanMode = mode != null ? mode.trim() : "opportunistic";
        String cleanHost = hostname != null ? hostname.trim() : "";

        // Path 1: Direct Settings.Global write when WRITE_SECURE_SETTINGS is already granted
        if (hasWriteSecureSettings()) {
            try {
                ContentResolver cr = appContext.getContentResolver();
                Settings.Global.putString(cr, "private_dns_mode", cleanMode);
                if ("hostname".equals(cleanMode) && !cleanHost.isEmpty()) {
                    Settings.Global.putString(cr, "private_dns_specifier", cleanHost);
                }
                String label = "hostname".equals(cleanMode) ? cleanHost : cleanMode;
                mainHandler.post(() -> {
                    if (callback != null) {
                        callback.onComplete(new ExecResult(true, 0, "Applied directly: " + label, false));
                    }
                });
                return;
            } catch (Throwable ignored) {
                // Fall through to Shizuku shell
            }
        }

        // Path 2: Shizuku shell command (+ auto-grant WRITE_SECURE_SETTINGS for future instant changes)
        StringBuilder cmd = new StringBuilder();
        cmd.append("pm grant ").append(shellQuote(appContext.getPackageName()))
                .append(" android.permission.WRITE_SECURE_SETTINGS >/dev/null 2>&1; ");
        cmd.append("settings put global private_dns_mode ").append(shellQuote(cleanMode));
        if ("hostname".equals(cleanMode) && !cleanHost.isEmpty()) {
            cmd.append(" && settings put global private_dns_specifier ").append(shellQuote(cleanHost));
        }
        cmd.append(" && echo DNS_OK:$(settings get global private_dns_mode)/$(settings get global private_dns_specifier)");
        runCommandAsync(cmd.toString(), callback);
    }

    public void putGlobalSettingAsync(String key, String value, CommandCallback callback) {
        if (hasWriteSecureSettings()) {
            try {
                Settings.Global.putString(appContext.getContentResolver(), key, value);
                mainHandler.post(() -> {
                    if (callback != null) {
                        callback.onComplete(new ExecResult(true, 0, key + "=" + value, false));
                    }
                });
                return;
            } catch (Throwable ignored) {
            }
        }
        String cmd = "settings put global " + shellQuote(key) + " " + shellQuote(value)
                + " && settings get global " + shellQuote(key);
        runCommandAsync(cmd, callback);
    }

    public void grantSelfSecureSettingsAsync(CommandCallback callback) {
        String cmd = "pm grant " + shellQuote(appContext.getPackageName())
                + " android.permission.WRITE_SECURE_SETTINGS && echo GRANTED_OK";
        runCommandAsync(cmd, callback);
    }

    public static List<DnsPreset> getDnsPresets() {
        List<DnsPreset> list = new ArrayList<>();
        list.add(new DnsPreset(
                "AdGuard DNS (حجب الإعلانات)",
                "AdGuard DNS (Ad Blocker)",
                "يحجب الإعلانات والمتتبعات على مستوى الهاتف بالكامل",
                "System-wide ad & tracker blocking (dns.adguard.com)",
                "hostname",
                "dns.adguard.com",
                UiKit.ACCENT_GREEN
        ));
        list.add(new DnsPreset(
                "AdGuard Family (حماية العائلة)",
                "AdGuard Family (Safe Search)",
                "حجب الإعلانات + المحتوى غير اللائق والبحث الآمن",
                "Blocks ads, trackers & adult sites (family.adguard-dns.com)",
                "hostname",
                "family.adguard-dns.com",
                UiKit.ACCENT_GREEN
        ));
        list.add(new DnsPreset(
                "Cloudflare 1.1.1.1 (أسرع DNS)",
                "Cloudflare 1.1.1.1 (Fastest)",
                "استجابة فائقة السرعة وخصوصية بدون تسجيل",
                "Ultra-low latency private DNS (one.one.one.one)",
                "hostname",
                "one.one.one.one",
                UiKit.ACCENT_FIREFOX
        ));
        list.add(new DnsPreset(
                "Cloudflare Security (حماية البرمجيات الخبيثة)",
                "Cloudflare Malware Block",
                "سريع مع حظر المواقع الضارة والتصيد الاحتيالي",
                "Fast DNS + malware & phishing block (security.cloudflare-dns.com)",
                "hostname",
                "security.cloudflare-dns.com",
                UiKit.ACCENT_BLUE
        ));
        list.add(new DnsPreset(
                "Quad9 Secure (أمان قوي)",
                "Quad9 Security DNS",
                "حظر التهديدات الأمنية وروابط التصيد عالية الخطورة",
                "Threat intelligence & phishing protection (dns.quad9.net)",
                "hostname",
                "dns.quad9.net",
                UiKit.ACCENT_PURPLE
        ));
        list.add(new DnsPreset(
                "Mullvad Adblock DNS (خصوصية + إعلانات)",
                "Mullvad Adblock DNS",
                "خصوصية صارمة بدون سجلات مع حظر الإعلانات والتتبع",
                "Strict no-logs DNS + ad/tracker filter (adblock.dns.mullvad.net)",
                "hostname",
                "adblock.dns.mullvad.net",
                UiKit.ACCENT_BLUE
        ));
        list.add(new DnsPreset(
                "Google Public DNS",
                "Google Public DNS",
                "ثبات عالٍ وموثوقية عالمية (dns.google)",
                "Reliable global resolver (dns.google)",
                "hostname",
                "dns.google",
                UiKit.ACCENT_BLUE
        ));
        list.add(new DnsPreset(
                "CleanBrowsing Security",
                "CleanBrowsing Security",
                "حماية من البرمجيات الخبيثة والاحتيال",
                "Security-filtered DNS (security-filter-dns.cleanbrowsing.org)",
                "hostname",
                "security-filter-dns.cleanbrowsing.org",
                UiKit.ACCENT_PURPLE
        ));
        list.add(new DnsPreset(
                "تلقائي (Automatic DoT)",
                "Automatic (DoT)",
                "يستخدم DNS الشبكة مع التشفير إذا كان متاحاً",
                "Android opportunistic DNS-over-TLS mode",
                "opportunistic",
                "",
                UiKit.TEXT_SUB
        ));
        list.add(new DnsPreset(
                "إيقاف DNS الخاص (Off)",
                "Off (Default ISP/Wi-Fi DNS)",
                "تعطيل Private DNS والرجوع لـ DNS الشبكة الافتراضي",
                "Disable Private DNS completely",
                "off",
                "",
                UiKit.ACCENT_DANGER
        ));
        return list;
    }
}
