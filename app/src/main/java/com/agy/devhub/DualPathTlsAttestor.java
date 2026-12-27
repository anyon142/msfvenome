package com.agy.devhub;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.net.InetSocketAddress;
import java.net.URL;
import java.security.MessageDigest;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/**
 * Dual-Path TLS Attestation:
 * Connects to the same HTTPS host over Wi-Fi AND Cellular networks independently
 * and compares their X.509 SPKI SHA-256 pins to detect public Wi-Fi MITM / rogue proxies.
 */
public final class DualPathTlsAttestor {

    private static final ExecutorService IO = Executors.newCachedThreadPool();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private DualPathTlsAttestor() {
    }

    public static void showDialog(Activity activity, String prefillHost, boolean ar) {
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);

        EditText hostEt = new EditText(activity);
        hostEt.setHint("cloudflare.com");
        hostEt.setText(prefillHost != null && !prefillHost.isEmpty() ? prefillHost : "cloudflare.com");
        hostEt.setSingleLine(true);
        hostEt.setTextColor(UiKit.TEXT_MAIN);
        hostEt.setHintTextColor(UiKit.TEXT_SUB);
        hostEt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(UiKit.BG_CARD_ALT);
        bg.setCornerRadius(UiKit.dp(activity, 10));
        bg.setStroke(UiKit.dp(activity, 1), UiKit.BORDER);
        hostEt.setBackground(bg);
        int p = UiKit.dp(activity, 10);
        hostEt.setPadding(p, p, p, p);
        body.addView(hostEt);

        TextView runBtn = UiKit.makePill(activity,
                Strings.t(ar, "فحص المسار المزدوج (Wi-Fi مقابل الخلوي)", "Run Dual-Path TLS Check"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 11.5f, 10);
        runBtn.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        bLp.topMargin = UiKit.dp(activity, 8);
        body.addView(runBtn, bLp);

        TextView outTv = new TextView(activity);
        outTv.setText(Strings.t(ar,
                "يقارن شهادة TLS لنفس الموقع عبر Wi-Fi وعبر بيانات الهاتف لاكتشاف أي اعتراض أو بروكسي خبيث (MITM).",
                "Compares live X.509 SPKI pins over Wi-Fi vs Cellular to expose public Wi-Fi MITM/proxies."));
        outTv.setTextColor(UiKit.TEXT_MAIN);
        outTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        outTv.setTypeface(Typeface.MONOSPACE);
        GradientDrawable obg = new GradientDrawable();
        obg.setColor(Color.parseColor("#07090D"));
        obg.setCornerRadius(UiKit.dp(activity, 10));
        obg.setStroke(UiKit.dp(activity, 1), UiKit.BORDER);
        outTv.setBackground(obg);
        outTv.setPadding(p, p, p, p);
        LinearLayout.LayoutParams oLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        oLp.topMargin = UiKit.dp(activity, 10);
        body.addView(outTv, oLp);

        runBtn.setOnClickListener(v -> {
            String host = cleanHost(hostEt.getText().toString());
            if (host.isEmpty()) return;
            outTv.setTextColor(UiKit.TEXT_SUB);
            outTv.setText("Probing TLS SPKI pin across available networks for " + host + "...");
            IO.execute(() -> {
                String res = runAttestation(activity, host);
                MAIN.post(() -> {
                    outTv.setTextColor(res.contains("MITM ALERT") ? UiKit.ACCENT_DANGER
                            : (res.contains("MATCH") ? UiKit.ACCENT_GREEN : UiKit.ACCENT_ORANGE));
                    outTv.setText(res);
                });
            });
        });

        UiKit.showStyledModal(
                activity,
                Strings.t(ar, "فحص المسار المزدوج لشهادات TLS", "Dual-Path TLS Attestation"),
                Strings.t(ar, "كشف حقن الشهادات والـ MITM على الشبكات العامة", "Wi-Fi vs Cellular SPKI pin verification"),
                body,
                Strings.t(ar, "إغلاق", "Close")
        );
    }

    public static String runAttestation(Context ctx, String host) {
        ConnectivityManager cm = (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) return "ConnectivityManager unavailable.";
        Network wifiNet = null;
        Network cellNet = null;
        for (Network n : cm.getAllNetworks()) {
            NetworkCapabilities nc = cm.getNetworkCapabilities(n);
            if (nc == null) continue;
            if (nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) && wifiNet == null) wifiNet = n;
            if (nc.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) && cellNet == null) cellNet = n;
        }

        StringBuilder sb = new StringBuilder();
        sb.append("=== DUAL-PATH TLS ATTESTATION: ").append(host).append(" ===\n\n");

        CertProbe wifiProbe = wifiNet != null ? probeNetwork(wifiNet, host) : null;
        CertProbe cellProbe = cellNet != null ? probeNetwork(cellNet, host) : null;

        sb.append("[WI-FI PATH]\n  ").append(wifiProbe != null ? wifiProbe.format() : "Not connected").append("\n\n");
        sb.append("[CELLULAR PATH]\n  ").append(cellProbe != null ? cellProbe.format() : "Not connected").append("\n\n");

        if (wifiProbe != null && wifiProbe.ok && cellProbe != null && cellProbe.ok) {
            if (wifiProbe.spkiPin.equals(cellProbe.spkiPin)) {
                sb.append("VERDICT: [MATCH] Clean TLS path — SPKI pin identical on Wi-Fi & Cellular.");
            } else {
                sb.append("VERDICT: [MITM ALERT!] Different TLS SPKI pins between Wi-Fi and Cellular! Possible proxy/interception.");
            }
        } else {
            sb.append("VERDICT: [SINGLE-PATH] Connect both Wi-Fi & Mobile Data for full dual-path comparison.");
        }
        return sb.toString();
    }

    private static final class CertProbe {
        final boolean ok;
        final String spkiPin;
        final String issuer;
        final String error;

        CertProbe(boolean ok, String spkiPin, String issuer, String error) {
            this.ok = ok;
            this.spkiPin = spkiPin;
            this.issuer = issuer;
            this.error = error;
        }

        String format() {
            if (!ok) return "Error: " + error;
            return "SPKI: sha256/" + spkiPin + "\n  Issuer: " + issuer;
        }
    }

    private static CertProbe probeNetwork(Network net, String host) {
        SSLSocket s = null;
        try {
            SSLSocketFactory sf = (SSLSocketFactory) SSLSocketFactory.getDefault();
            s = (SSLSocket) net.getSocketFactory().createSocket();
            s.connect(new InetSocketAddress(host, 443), 5000);
            s.setSoTimeout(5000);
            s = (SSLSocket) sf.createSocket(s, host, 443, true);
            s.startHandshake();
            Certificate[] certs = s.getSession().getPeerCertificates();
            if (certs != null && certs.length > 0 && certs[0] instanceof X509Certificate) {
                X509Certificate x = (X509Certificate) certs[0];
                byte[] spki = x.getPublicKey().getEncoded();
                String pin = Base64.encodeToString(MessageDigest.getInstance("SHA-256").digest(spki), Base64.NO_WRAP);
                return new CertProbe(true, pin, x.getIssuerX500Principal().getName(), "");
            }
            return new CertProbe(false, "", "", "No X.509 cert returned");
        } catch (Throwable t) {
            return new CertProbe(false, "", "", t.getMessage());
        } finally {
            try { if (s != null) s.close(); } catch (Throwable ignored) {}
        }
    }

    private static String cleanHost(String raw) {
        if (raw == null) return "";
        String t = raw.trim().replace("https://", "").replace("http://", "");
        int sl = t.indexOf('/');
        return sl > 0 ? t.substring(0, sl) : t;
    }
}
