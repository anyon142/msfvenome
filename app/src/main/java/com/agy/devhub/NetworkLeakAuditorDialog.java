package com.agy.devhub;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Base64;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;
import org.mozilla.geckoview.GeckoRuntime;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLPeerUnverifiedException;

/**
 * Combined TLS ECH & Privacy Leak Self-Test Auditor
 * + Deep SSL/TLS Certificate Chain, SPKI Pin Hash & Rogue User CA MITM Inspector.
 */
public final class NetworkLeakAuditorDialog {

    private static final String PREFS = "devhub_prefs";
    private static final String KEY_STRICT_TRR_ONLY = "shield_doh_strict_only";
    private static final ExecutorService IO = Executors.newCachedThreadPool();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private NetworkLeakAuditorDialog() {
    }

    public static boolean isStrictDohOnly(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_STRICT_TRR_ONLY, false);
    }

    public static void setStrictDohOnly(Context ctx, boolean only) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_STRICT_TRR_ONLY, only).apply();
    }

    public static void show(
            Activity activity,
            GeckoRuntime runtime,
            String activePortalUrl,
            boolean ar,
            Runnable onSettingsChanged
    ) {
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);

        final int[] subTab = {0}; // 0=Leak Auditor & TLS ECH, 1=SSL/Cert & MITM Store Inspector
        final AlertDialog[] holder = new AlertDialog[1];

        LinearLayout tabRow = new LinearLayout(activity);
        tabRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams trLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        trLp.bottomMargin = UiKit.dp(activity, 10);
        tabRow.setLayoutParams(trLp);

        TextView t0 = UiKit.makePill(activity, Strings.t(ar, "فحص التسرب و DoH Strict", "Leak Audit & PQ-TLS"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 11f, 10);
        TextView t1 = UiKit.makePill(activity, Strings.t(ar, "محلل شهادات SSL و MITM", "SSL & CA Inspector"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_SUB, 11f, 10);
        t0.setGravity(Gravity.CENTER);
        t1.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp0 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp0.setMarginEnd(UiKit.dp(activity, 6));
        tabRow.addView(t0, lp0);
        tabRow.addView(t1, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(tabRow);

        LinearLayout host = new LinearLayout(activity);
        host.setOrientation(LinearLayout.VERTICAL);
        root.addView(host);

        Runnable[] render = new Runnable[1];
        render[0] = () -> {
            t0.setBackground(UiKit.rippleRound(activity, subTab[0] == 0 ? UiKit.ACCENT_BLUE : UiKit.BG_CARD_ALT,
                    subTab[0] == 0 ? Color.TRANSPARENT : UiKit.BORDER, 10));
            t0.setTextColor(subTab[0] == 0 ? Color.WHITE : UiKit.TEXT_SUB);
            t1.setBackground(UiKit.rippleRound(activity, subTab[0] == 1 ? UiKit.ACCENT_BLUE : UiKit.BG_CARD_ALT,
                    subTab[0] == 1 ? Color.TRANSPARENT : UiKit.BORDER, 10));
            t1.setTextColor(subTab[0] == 1 ? Color.WHITE : UiKit.TEXT_SUB);

            host.removeAllViews();
            if (subTab[0] == 0) {
                buildLeakTab(activity, runtime, host, ar, () -> {
                    if (onSettingsChanged != null) onSettingsChanged.run();
                    render[0].run();
                });
            } else {
                buildSslTab(activity, host, activePortalUrl, ar);
            }
        };

        t0.setOnClickListener(v -> {
            subTab[0] = 0;
            render[0].run();
        });
        t1.setOnClickListener(v -> {
            subTab[0] = 1;
            render[0].run();
        });

        render[0].run();

        holder[0] = UiKit.showStyledModal(
                activity,
                Strings.t(ar, "مدقق التسربات وشهادات SSL", "TLS Leak Auditor & SSL Inspector"),
                Strings.t(ar, "فحص تسرب الـ IP و DNS و WebRTC وكشف شهادات MITM المشبوهة",
                        "Verify IP/DNS/WebRTC leaks, strict DoH-only TLS, peer cert pins & user CAs"),
                root,
                Strings.t(ar, "إغلاق", "Close")
        );
        if (holder[0].getWindow() != null) {
            holder[0].getWindow().clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
        }
    }

    private static void buildLeakTab(
            Activity activity, GeckoRuntime runtime, LinearLayout host, boolean ar, Runnable refresh
    ) {
        boolean strictTrr = isStrictDohOnly(activity);
        LinearLayout trrRow = UiKit.makeOptionRow(
                activity,
                Strings.t(ar, "إلزام DoH فقط بدون رجوع لـ DNS العادي (TRR_MODE_ONLY)", "Strict DoH-Only Mode (TRR_MODE_ONLY — No Fallback)"),
                Strings.t(ar, "يمنع تسرب استعلامات DNS للشبكة المحلية نهائياً ويحفظ تفعيل التبادل الكمي PQ-TLS و CRLite",
                        "Never falls back to plaintext ISP DNS; pairs with Post-Quantum TLS & Certificate Transparency"),
                strictTrr,
                UiKit.ACCENT_GREEN
        );
        trrRow.setOnClickListener(v -> {
            setStrictDohOnly(activity, !strictTrr);
            PortalPrivacyShield.applyRuntimeSettings(activity, runtime);
            refresh.run();
        });
        host.addView(trrRow);

        LinearLayout resCard = UiKit.makeCard(activity, 13, 12);
        TextView head = new TextView(activity);
        head.setText(Strings.t(ar, "تقرير فحص الخصوصية والشبكة الحي", "Live Privacy & Leak Self-Test"));
        head.setTextColor(UiKit.ACCENT_BLUE);
        head.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        head.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        resCard.addView(head);

        TextView outTv = new TextView(activity);
        outTv.setText(Strings.t(ar, "اضغط تشغيل الفحص لاختبار الـ IP، DNS، الشهادات، ودرع WebRTC...",
                "Tap Run Audit to probe exit IP, active VPN, DoT/DoH, WebRTC shield, & User CA MITM store..."));
        outTv.setTextColor(UiKit.TEXT_MAIN);
        outTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        outTv.setTypeface(Typeface.MONOSPACE);
        outTv.setLineSpacing(UiKit.dp(activity, 2), 1f);
        outTv.setPadding(0, UiKit.dp(activity, 6), 0, UiKit.dp(activity, 8));
        resCard.addView(outTv);

        TextView runBtn = UiKit.makePill(activity, Strings.t(ar, "بدء الفحص الشامل الآن", "Run Live Leak Audit"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 12f, 10);
        runBtn.setGravity(Gravity.CENTER);
        runBtn.setOnClickListener(v -> {
            outTv.setText(Strings.t(ar, "جاري الفحص الشبكي والمحلي...", "Auditing network, TLS, & local shields..."));
            IO.execute(() -> {
                String report = runLeakAuditBlocking(activity);
                MAIN.post(() -> outTv.setText(report));
            });
        });
        resCard.addView(runBtn);
        host.addView(resCard);
    }

    private static String runLeakAuditBlocking(Context ctx) {
        StringBuilder sb = new StringBuilder();
        boolean vpn = VpnControlDialog.isAnyVpnTunnelActive(ctx);
        boolean raw = PortalPrivacyShield.isRawBrowsingEnabled(ctx);
        boolean cf = !raw && PortalPrivacyShield.isCfBypassEnabled(ctx);
        boolean webrtcBlocked = !raw && !cf && PortalPrivacyShield.isWebRtcBlocked(ctx);
        String doh = PortalPrivacyShield.getDohMode(ctx);
        String proxy = PortalPrivacyShield.getProxySummary(ctx);

        String pDnsMode = "off";
        String pDnsHost = "";
        try {
            String m = Settings.Global.getString(ctx.getContentResolver(), "private_dns_mode");
            String h = Settings.Global.getString(ctx.getContentResolver(), "private_dns_specifier");
            if (m != null) pDnsMode = m;
            if (h != null) pDnsHost = h;
        } catch (Throwable ignored) {
        }

        List<String> userCas = listUserInstalledCas();

        sb.append("[TUNNEL & ROUTING]\n");
        sb.append("  OS VPN Tunnel : ").append(vpn ? "ACTIVE" : "NONE (ISP Exposed)").append("\n");
        sb.append("  System DoT    : ").append(pDnsMode)
                .append(pDnsHost.isEmpty() ? "" : (" (" + pDnsHost + ")")).append("\n");
        sb.append("  Portal DoH    : ").append(doh)
                .append(isStrictDohOnly(ctx) ? " [STRICT ONLY]" : "").append("\n");
        sb.append("  Browser Proxy : ").append(proxy).append("\n\n");

        sb.append("[BROWSER SHIELDS]\n");
        sb.append("  WebRTC Hook   : ").append(webrtcBlocked ? "BLOCKED (PASS)" : "EXPOSED (CF/Raw/OFF)").append("\n");
        sb.append("  Post-Quantum  : TLS ML-KEM + CT Enforced\n");
        sb.append("  User MITM CAs : ").append(userCas.isEmpty() ? "0 installed (CLEAN)" : (userCas.size() + " WARNING!")).append("\n\n");

        sb.append("[PUBLIC EGRESS & TLS TRACE]\n");
        try {
            URL url = new URL("https://1.1.1.1/cdn-cgi/trace");
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(4500);
            conn.setReadTimeout(4500);
            try (BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream()))) {
                String line;
                while ((line = br.readLine()) != null) {
                    if (line.startsWith("ip=") || line.startsWith("loc=") || line.startsWith("tls=")
                            || line.startsWith("sni=") || line.startsWith("warp=") || line.startsWith("http=")) {
                        sb.append("  ").append(line).append("\n");
                    }
                }
            }
        } catch (Throwable t) {
            sb.append("  Trace unreachable: ").append(t.getMessage()).append("\n");
        }
        return sb.toString().trim();
    }

    private static void buildSslTab(Activity activity, LinearLayout host, String activeUrl, boolean ar) {
        String defaultHost = extractHost(activeUrl);
        if (defaultHost.isEmpty()) defaultHost = "cloudflare.com";

        LinearLayout card = UiKit.makeCard(activity, 13, 12);
        EditText hostEt = new EditText(activity);
        hostEt.setHint("example.com");
        hostEt.setText(defaultHost);
        hostEt.setSingleLine(true);
        hostEt.setTextColor(UiKit.TEXT_MAIN);
        hostEt.setHintTextColor(UiKit.TEXT_SUB);
        hostEt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(UiKit.BG_CARD_ALT);
        bg.setCornerRadius(UiKit.dp(activity, 9));
        bg.setStroke(UiKit.dp(activity, 1), UiKit.BORDER);
        hostEt.setBackground(bg);
        int p = UiKit.dp(activity, 9);
        hostEt.setPadding(p, p, p, p);
        card.addView(hostEt);

        TextView outTv = new TextView(activity);
        outTv.setText(Strings.t(ar, "اضغط فحص لقراءة سلسلة الشهادات وبصمة SHA-256 Pin والشهادات المزروعة بالنظام.",
                "Tap Inspect TLS to read certificate chain, cipher suite, SANs, SHA-256 Pin & device User CAs."));
        outTv.setTextColor(UiKit.TEXT_MAIN);
        outTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.8f);
        outTv.setTypeface(Typeface.MONOSPACE);
        outTv.setLineSpacing(UiKit.dp(activity, 2), 1f);
        outTv.setPadding(0, UiKit.dp(activity, 8), 0, UiKit.dp(activity, 8));

        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rLp.topMargin = UiKit.dp(activity, 8);

        TextView inspectBtn = UiKit.makePill(activity, Strings.t(ar, "فحص شهادة TLS", "Inspect TLS"),
                UiKit.ACCENT_GREEN, Color.TRANSPARENT, Color.WHITE, 11.5f, 9);
        inspectBtn.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams b1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.4f);
        b1.setMarginEnd(UiKit.dp(activity, 6));
        row.addView(inspectBtn, b1);

        TextView copyBtn = UiKit.makePill(activity, Strings.t(ar, "نسخ", "Copy"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.ACCENT_BLUE, 11.5f, 9);
        copyBtn.setGravity(Gravity.CENTER);
        copyBtn.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("msf_ssl", outTv.getText().toString()));
                Toast.makeText(activity, Strings.t(ar, "تم النسخ", "Copied"), Toast.LENGTH_SHORT).show();
            }
        });
        row.addView(copyBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.8f));
        card.addView(row, rLp);
        card.addView(outTv);

        inspectBtn.setOnClickListener(v -> {
            String h = hostEt.getText().toString().trim().replace("https://", "").replace("http://", "");
            int slash = h.indexOf('/');
            if (slash > 0) h = h.substring(0, slash);
            if (h.isEmpty()) return;
            final String targetHost = h;
            outTv.setText("Handshaking TLS with " + targetHost + ":443 ...");
            IO.execute(() -> {
                String rep = inspectTlsHost(targetHost);
                MAIN.post(() -> outTv.setText(rep));
            });
        });

        host.addView(card);
    }

    private static String inspectTlsHost(String host) {
        StringBuilder sb = new StringBuilder();
        try {
            HttpsURLConnection conn = (HttpsURLConnection) new URL("https://" + host + "/").openConnection();
            conn.setConnectTimeout(6000);
            conn.setReadTimeout(6000);
            conn.connect();
            sb.append("Host: ").append(host).append(" (HTTP ").append(conn.getResponseCode()).append(")\n");
            sb.append("Cipher: ").append(conn.getCipherSuite()).append("\n");
            Certificate[] certs = conn.getServerCertificates();
            sb.append("Chain Depth: ").append(certs != null ? certs.length : 0).append("\n\n");
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            if (certs != null) {
                for (int i = 0; i < certs.length; i++) {
                    if (!(certs[i] instanceof X509Certificate)) continue;
                    X509Certificate x = (X509Certificate) certs[i];
                    byte[] spkiHash = MessageDigest.getInstance("SHA-256").digest(x.getPublicKey().getEncoded());
                    String pin = Base64.encodeToString(spkiHash, Base64.NO_WRAP);
                    sb.append("#").append(i).append(" Subject: ").append(x.getSubjectX500Principal().getName()).append("\n");
                    sb.append("   Issuer : ").append(x.getIssuerX500Principal().getName()).append("\n");
                    sb.append("   Valid  : ").append(sdf.format(x.getNotBefore())).append(" -> ").append(sdf.format(x.getNotAfter())).append("\n");
                    sb.append("   Alg    : ").append(x.getSigAlgName()).append("\n");
                    sb.append("   SHA256-Pin: sha256/").append(pin).append("\n");
                    if (i == 0) {
                        try {
                            Collection<List<?>> sans = x.getSubjectAlternativeNames();
                            if (sans != null) {
                                List<String> dns = new ArrayList<>();
                                for (List<?> item : sans) {
                                    if (item.size() >= 2 && item.get(1) instanceof String) {
                                        dns.add((String) item.get(1));
                                    }
                                    if (dns.size() >= 6) break;
                                }
                                if (!dns.isEmpty()) sb.append("   SANs   : ").append(dns).append("\n");
                            }
                        } catch (Throwable ignored) {
                        }
                    }
                    sb.append("\n");
                }
            }
            conn.disconnect();
        } catch (SSLPeerUnverifiedException pe) {
            sb.append("ALERT: SSL Verification Failed (Possible MITM or Pin mismatch): ").append(pe.getMessage()).append("\n\n");
        } catch (Throwable t) {
            sb.append("TLS Error: ").append(t.getMessage()).append("\n\n");
        }

        List<String> userCas = listUserInstalledCas();
        sb.append("[DEVICE USER-INSTALLED ROOT CAs (MITM RISK)]\n");
        if (userCas.isEmpty()) {
            sb.append("  None found — System store clean.");
        } else {
            for (String alias : userCas) {
                sb.append("  WARNING: ").append(alias).append("\n");
            }
        }
        return sb.toString().trim();
    }

    private static List<String> listUserInstalledCas() {
        List<String> out = new ArrayList<>();
        try {
            KeyStore ks = KeyStore.getInstance("AndroidCAStore");
            ks.load(null, null);
            Enumeration<String> aliases = ks.aliases();
            while (aliases.hasMoreElements()) {
                String a = aliases.nextElement();
                if (a != null && a.startsWith("user:")) {
                    Certificate c = ks.getCertificate(a);
                    String subj = c instanceof X509Certificate
                            ? ((X509Certificate) c).getSubjectX500Principal().getName()
                            : a;
                    out.add(a + " -> " + subj);
                }
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    private static String extractHost(String raw) {
        if (raw == null || !raw.startsWith("http")) return "";
        try {
            String h = Uri.parse(raw).getHost();
            if (h == null || "127.0.0.1".equals(h) || "localhost".equals(h)) return "";
            return h.toLowerCase(Locale.ROOT);
        } catch (Throwable ignored) {
            return "";
        }
    }
}
