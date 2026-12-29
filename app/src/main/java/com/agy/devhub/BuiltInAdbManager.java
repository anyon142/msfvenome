package com.agy.devhub;

import android.content.Context;
import android.content.pm.PackageManager;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;

import org.conscrypt.Conscrypt;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.Security;
import java.security.Signature;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.concurrent.TimeUnit;

import io.github.muntashirakon.adb.AbsAdbConnectionManager;
import io.github.muntashirakon.adb.AdbStream;

/**
 * Built-in Native ADB TLS + Wireless Debugging Controller for MSFVENOME.
 * Allows pairing via Android 11+ Wireless Debugging, executing uid=2000 shell commands
 * directly inside the app without needing external Shizuku running, and bootstrapping
 * moe.shizuku.privileged.api when installed.
 */
public final class BuiltInAdbManager extends AbsAdbConnectionManager {

    public interface DiscoveryListener {
        void onPairingServiceFound(String host, int port);
        void onConnectServiceFound(String host, int port);
    }

    private static volatile BuiltInAdbManager sInstance;
    private static volatile boolean conscryptInstalled = false;

    private final Context appCtx;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private PrivateKey privateKey;
    private Certificate certificate;

    private NsdManager nsdManager;
    private NsdManager.DiscoveryListener pairingDiscListener;
    private NsdManager.DiscoveryListener connectDiscListener;

    private BuiltInAdbManager(Context ctx) {
        this.appCtx = ctx.getApplicationContext();
        setApi(Build.VERSION.SDK_INT);
        setTimeout(8, TimeUnit.SECONDS);
    }

    public static BuiltInAdbManager get(Context ctx) {
        BuiltInAdbManager inst = sInstance;
        if (inst == null) {
            synchronized (BuiltInAdbManager.class) {
                inst = sInstance;
                if (inst == null) {
                    inst = new BuiltInAdbManager(ctx);
                    sInstance = inst;
                }
            }
        }
        return inst;
    }

    private static void installConscryptSafe() {
        if (conscryptInstalled) return;
        try {
            if (Security.getProvider("Conscrypt") == null) {
                Security.insertProviderAt(Conscrypt.newProvider(), 1);
            }
            conscryptInstalled = true;
        } catch (Throwable ignored) {
        }
    }

    @Override
    protected PrivateKey getPrivateKey() {
        return privateKey;
    }

    @Override
    protected Certificate getCertificate() {
        return certificate;
    }

    @Override
    protected String getDeviceName() {
        return "MSFVENOME@" + Build.MODEL;
    }

    public boolean isConnectedSafe() {
        try {
            return isConnected();
        } catch (Throwable ignored) {
            return false;
        }
    }

    public synchronized boolean pairWireless(String host, int port, String code) throws Exception {
        installConscryptSafe();
        loadOrCreateIdentity();
        String h = (host == null || host.trim().isEmpty()) ? "127.0.0.1" : host.trim();
        return pair(h, port, code.trim());
    }

    public static final String PREF_AUTO_START_SHIZUKU = "adb_auto_start_shizuku";

    public static boolean isAutoStartEnabled(Context ctx) {
        return ctx.getSharedPreferences("devhub_prefs", Context.MODE_PRIVATE)
                .getBoolean(PREF_AUTO_START_SHIZUKU, true);
    }

    public static void setAutoStartEnabled(Context ctx, boolean enabled) {
        ctx.getSharedPreferences("devhub_prefs", Context.MODE_PRIVATE)
                .edit().putBoolean(PREF_AUTO_START_SHIZUKU, enabled).apply();
    }

    public static boolean hasWriteSecureSettings(Context ctx) {
        try {
            return ctx.checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS")
                    == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean enableWirelessDebuggingDirectly(Context ctx) {
        if (!hasWriteSecureSettings(ctx)) return false;
        try {
            Settings.Global.putInt(ctx.getContentResolver(), "adb_wifi_enabled", 1);
            return Settings.Global.getInt(ctx.getContentResolver(), "adb_wifi_enabled", 0) == 1;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public synchronized ShizukuHelper.ExecResult autoStartWirelessAndShizukuBlocking(Context ctx) {
        boolean wifiAutoEnabled = false;
        if (!isConnectedSafe()) {
            wifiAutoEnabled = enableWirelessDebuggingDirectly(ctx);
            if (wifiAutoEnabled) {
                try {
                    Thread.sleep(1100);
                } catch (InterruptedException ignored) {
                }
            }
            for (int attempt = 0; attempt < 2; attempt++) {
                if (connectBest(ctx, "", 0)) break;
                try {
                    Thread.sleep(900);
                } catch (InterruptedException ignored) {
                }
            }
        }
        if (isConnectedSafe()) {
            ShizukuHelper.ExecResult boot = bootstrapShizukuAndGrants();
            String prefix = wifiAutoEnabled ? "[WirelessDebug=AUTO_ON] " : "";
            return new ShizukuHelper.ExecResult(true, 0, prefix + boot.output, false);
        }
        // Fallback: if external Shizuku app binder is already alive (e.g. started earlier), bootstrap via Shizuku
        return new ShizukuHelper.ExecResult(
                false,
                -1,
                wifiAutoEnabled
                        ? "Wireless Debugging enabled, but first-time Pairing Code is needed once."
                        : (hasWriteSecureSettings(ctx)
                                ? "Enable Wireless Debugging or enter 6-digit Pairing Code once."
                                : "Grant first-time Wireless Pair below once; afterward Auto-Start works 1-tap."),
                true
        );
    }

    public synchronized boolean connectBest(Context ctx, String manualHost, int manualPort) {
        installConscryptSafe();
        loadOrCreateIdentity();
        if (isConnectedSafe()) return true;
        try {
            if (manualPort > 0) {
                String h = (manualHost == null || manualHost.trim().isEmpty()) ? "127.0.0.1" : manualHost.trim();
                if (connect(h, manualPort)) return true;
            }
        } catch (Throwable ignored) {
        }
        try {
            if (autoConnect(ctx.getApplicationContext(), 4500)) return true;
        } catch (Throwable ignored) {
        }
        try {
            if (connect("127.0.0.1", 5555)) return true;
        } catch (Throwable ignored) {
        }
        return isConnectedSafe();
    }

    public synchronized ShizukuHelper.ExecResult runShellBlocking(String command) {
        if (!isConnectedSafe()) {
            return new ShizukuHelper.ExecResult(false, -1, "Built-in ADB not connected", true);
        }
        try {
            String wrapped = "sh -c " + ShizukuHelper.shellQuote(command)
                    + " 2>&1; printf '\\n__MSF_EXIT__:%d\\n' \"$?\"";
            try (AdbStream stream = openStream("shell:" + wrapped)) {
                InputStream in = stream.openInputStream();
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                byte[] buf = new byte[4096];
                int n;
                while ((n = in.read(buf)) != -1) {
                    bos.write(buf, 0, n);
                }
                String raw = new String(bos.toByteArray(), StandardCharsets.UTF_8);
                int idx = raw.lastIndexOf("__MSF_EXIT__:");
                int code = 0;
                String body = raw;
                if (idx >= 0) {
                    body = raw.substring(0, idx).trim();
                    String tail = raw.substring(idx + "__MSF_EXIT__:".length()).trim();
                    try {
                        code = Integer.parseInt(tail.split("\\s+")[0]);
                    } catch (Throwable ignored) {
                        code = 0;
                    }
                }
                return new ShizukuHelper.ExecResult(code == 0, code, body.trim(), false);
            }
        } catch (Throwable t) {
            return new ShizukuHelper.ExecResult(false, -1,
                    t.getMessage() != null ? t.getMessage() : t.getClass().getSimpleName(), false);
        }
    }

    public ShizukuHelper.ExecResult bootstrapShizukuAndGrants() {
        String pkg = appCtx.getPackageName();
        String cmd = "pm grant " + pkg + " android.permission.WRITE_SECURE_SETTINGS >/dev/null 2>&1 || true; "
                + "pm grant " + pkg + " android.permission.GET_APP_OPS_STATS >/dev/null 2>&1 || true; "
                + "pm grant " + pkg + " android.permission.PACKAGE_USAGE_STATS >/dev/null 2>&1 || true; "
                + "P=$(pm path moe.shizuku.privileged.api 2>/dev/null | sed 's/package://;s|/base.apk||'); "
                + "if [ -n \"$P\" ] && [ -x \"$P/lib/arm64/libshizuku.so\" ]; then "
                + "  \"$P/lib/arm64/libshizuku.so\" && echo SHIZUKU_STARTED; "
                + "elif [ -f /sdcard/Android/data/moe.shizuku.privileged.api/start.sh ]; then "
                + "  sh /sdcard/Android/data/moe.shizuku.privileged.api/start.sh && echo SHIZUKU_STARTED; "
                + "else "
                + "  echo ADB_BUILTIN_READY; "
                + "fi";
        return runShellBlocking(cmd);
    }

    public static ShizukuHelper.ExecResult tryRootBootstrap(Context ctx) {
        Process p = null;
        try {
            String pkg = ctx.getPackageName();
            String script = "pm grant " + pkg + " android.permission.WRITE_SECURE_SETTINGS >/dev/null 2>&1; "
                    + "P=$(pm path moe.shizuku.privileged.api 2>/dev/null | sed 's/package://;s|/base.apk||'); "
                    + "if [ -n \"$P\" ] && [ -x \"$P/lib/arm64/libshizuku.so\" ]; then \"$P/lib/arm64/libshizuku.so\"; fi; "
                    + "echo ROOT_OK";
            p = new ProcessBuilder("su", "-c", script).redirectErrorStream(true).start();
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[1024];
            int n;
            while ((n = p.getInputStream().read(buf)) != -1) {
                bos.write(buf, 0, n);
            }
            int code = p.waitFor();
            String out = new String(bos.toByteArray(), StandardCharsets.UTF_8).trim();
            return new ShizukuHelper.ExecResult(code == 0, code, out, false);
        } catch (Throwable t) {
            return new ShizukuHelper.ExecResult(false, -1, "Root (su) unavailable", false);
        } finally {
            if (p != null) {
                try {
                    p.destroy();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    public void startDiscovery(DiscoveryListener listener) {
        stopDiscovery();
        try {
            nsdManager = (NsdManager) appCtx.getSystemService(Context.NSD_SERVICE);
            if (nsdManager == null) return;

            pairingDiscListener = makeNsdDiscovery(true, listener);
            connectDiscListener = makeNsdDiscovery(false, listener);
            nsdManager.discoverServices("_adb-tls-pairing._tcp", NsdManager.PROTOCOL_DNS_SD, pairingDiscListener);
            nsdManager.discoverServices("_adb-tls-connect._tcp", NsdManager.PROTOCOL_DNS_SD, connectDiscListener);
        } catch (Throwable ignored) {
        }
    }

    public void stopDiscovery() {
        if (nsdManager == null) return;
        try {
            if (pairingDiscListener != null) nsdManager.stopServiceDiscovery(pairingDiscListener);
        } catch (Throwable ignored) {
        }
        try {
            if (connectDiscListener != null) nsdManager.stopServiceDiscovery(connectDiscListener);
        } catch (Throwable ignored) {
        }
        pairingDiscListener = null;
        connectDiscListener = null;
    }

    @SuppressWarnings("deprecation")
    private NsdManager.DiscoveryListener makeNsdDiscovery(boolean isPairing, DiscoveryListener cb) {
        return new NsdManager.DiscoveryListener() {
            @Override
            public void onDiscoveryStarted(String regType) {
            }

            @Override
            public void onServiceFound(NsdServiceInfo serviceInfo) {
                try {
                    nsdManager.resolveService(serviceInfo, new NsdManager.ResolveListener() {
                        @Override
                        public void onResolveFailed(NsdServiceInfo info, int errorCode) {
                        }

                        @Override
                        public void onServiceResolved(NsdServiceInfo info) {
                            String host = info.getHost() != null ? info.getHost().getHostAddress() : "127.0.0.1";
                            int port = info.getPort();
                            if (port > 0 && cb != null) {
                                mainHandler.post(() -> {
                                    if (isPairing) cb.onPairingServiceFound(host, port);
                                    else cb.onConnectServiceFound(host, port);
                                });
                            }
                        }
                    });
                } catch (Throwable ignored) {
                }
            }

            @Override
            public void onServiceLost(NsdServiceInfo serviceInfo) {
            }

            @Override
            public void onDiscoveryStopped(String serviceType) {
            }

            @Override
            public void onStartDiscoveryFailed(String serviceType, int errorCode) {
            }

            @Override
            public void onStopDiscoveryFailed(String serviceType, int errorCode) {
            }
        };
    }

    // ==================== Persistent RSA-2048 & Self-Signed X.509 Identity ====================

    private synchronized void loadOrCreateIdentity() {
        if (privateKey != null && certificate != null) return;
        File dir = new File(appCtx.getFilesDir(), "adb_identity");
        if (!dir.exists()) dir.mkdirs();
        File keyFile = new File(dir, "msf_adb.key");
        File certFile = new File(dir, "msf_adb.crt");

        if (keyFile.exists() && certFile.exists()) {
            try {
                byte[] kBytes = readAll(keyFile);
                byte[] cBytes = readAll(certFile);
                PrivateKey pk = KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(kBytes));
                Certificate cert = CertificateFactory.getInstance("X.509")
                        .generateCertificate(new ByteArrayInputStream(cBytes));
                this.privateKey = pk;
                this.certificate = cert;
                return;
            } catch (Throwable ignored) {
                keyFile.delete();
                certFile.delete();
            }
        }

        try {
            KeyPairGenerator kpg = KeyPairGenerator.getInstance("RSA");
            kpg.initialize(2048);
            KeyPair kp = kpg.generateKeyPair();
            byte[] certDer = buildSelfSignedX509Der(kp.getPublic(), kp.getPrivate());
            Certificate cert = CertificateFactory.getInstance("X.509")
                    .generateCertificate(new ByteArrayInputStream(certDer));
            cert.verify(kp.getPublic());

            writeAll(keyFile, kp.getPrivate().getEncoded());
            writeAll(certFile, certDer);
            this.privateKey = kp.getPrivate();
            this.certificate = cert;
        } catch (Throwable ignored) {
        }
    }

    private static byte[] readAll(File f) throws Exception {
        byte[] buf = new byte[(int) f.length()];
        try (DataInputStream dis = new DataInputStream(new FileInputStream(f))) {
            dis.readFully(buf);
        }
        return buf;
    }

    private static void writeAll(File f, byte[] data) throws Exception {
        try (FileOutputStream fos = new FileOutputStream(f)) {
            fos.write(data);
        }
    }

    private static byte[] buildSelfSignedX509Der(PublicKey pub, PrivateKey priv) throws Exception {
        // sha256WithRSAEncryption OID 1.2.840.113549.1.1.11 + NULL
        byte[] oidSha256Rsa = derTlv(0x06, new byte[]{
                0x2a, (byte) 0x86, 0x48, (byte) 0x86, (byte) 0xf7, 0x0d, 0x01, 0x01, 0x0b
        });
        byte[] algId = derSeq(concat(oidSha256Rsa, derTlv(0x05, new byte[0])));

        // [0] EXPLICIT INTEGER v3 (2)
        byte[] version = derTlv(0xA0, derTlv(0x02, new byte[]{0x02}));

        byte[] serialRaw = new BigInteger(63, new SecureRandom()).add(BigInteger.ONE).toByteArray();
        byte[] serial = derTlv(0x02, serialRaw);

        // Name: SEQUENCE { SET { SEQUENCE { OID 2.5.4.3, UTF8String "MSFVENOME" } } }
        byte[] cnAttr = derSeq(concat(
                derTlv(0x06, new byte[]{0x55, 0x04, 0x03}),
                derTlv(0x0C, "MSFVENOME".getBytes(StandardCharsets.UTF_8))
        ));
        byte[] name = derSeq(derTlv(0x31, cnAttr));

        // Validity: UTCTime 2020-2049
        byte[] notBefore = derTlv(0x17, "200101000000Z".getBytes(StandardCharsets.US_ASCII));
        byte[] notAfter = derTlv(0x17, "490101000000Z".getBytes(StandardCharsets.US_ASCII));
        byte[] validity = derSeq(concat(notBefore, notAfter));

        byte[] spki = pub.getEncoded();
        byte[] tbs = derSeq(concat(version, serial, algId, name, validity, name, spki));

        Signature sig = Signature.getInstance("SHA256withRSA");
        sig.initSign(priv);
        sig.update(tbs);
        byte[] sigBytes = sig.sign();

        byte[] sigBitStr = new byte[sigBytes.length + 1];
        sigBitStr[0] = 0x00;
        System.arraycopy(sigBytes, 0, sigBitStr, 1, sigBytes.length);

        return derSeq(concat(tbs, algId, derTlv(0x03, sigBitStr)));
    }

    private static byte[] derSeq(byte[] content) {
        return derTlv(0x30, content);
    }

    private static byte[] derTlv(int tag, byte[] content) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(tag);
        int len = content.length;
        if (len < 128) {
            out.write(len);
        } else if (len <= 0xFF) {
            out.write(0x81);
            out.write(len);
        } else if (len <= 0xFFFF) {
            out.write(0x82);
            out.write((len >> 8) & 0xFF);
            out.write(len & 0xFF);
        } else {
            out.write(0x83);
            out.write((len >> 16) & 0xFF);
            out.write((len >> 8) & 0xFF);
            out.write(len & 0xFF);
        }
        out.write(content, 0, content.length);
        return out.toByteArray();
    }

    private static byte[] concat(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] p : parts) {
            out.write(p, 0, p.length);
        }
        return out.toByteArray();
    }
}
