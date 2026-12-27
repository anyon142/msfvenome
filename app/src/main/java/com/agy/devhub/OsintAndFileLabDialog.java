package com.agy.devhub;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.URL;
import java.net.URLEncoder;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Native OSINT Domain/IP Recon Lab (DNS Records via DoH JSON, Security Headers, ASN/Geo)
 * + Offline Forensic File Analyzer (Magic Bytes vs Extension mismatch, SHA-256, MD5, Shannon Entropy).
 */
public final class OsintAndFileLabDialog {

    private static final ExecutorService IO = Executors.newCachedThreadPool();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static TextView activeFileOutTv;
    private static TextView embeddedFileOutTv;
    private static boolean activeFileAr = false;
    static volatile String lastAnalyzedSha256 = "";
    static volatile Uri lastAnalyzedUri = null;

    public static void setEmbeddedFileOutputView(TextView tv) {
        embeddedFileOutTv = tv;
    }

    private OsintAndFileLabDialog() {
    }

    public static void show(
            Activity activity,
            String activePortalUrl,
            boolean ar,
            Runnable onPickFileToAnalyze
    ) {
        activeFileAr = ar;
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);

        final int[] tab = {0}; // 0=OSINT Recon, 1=Forensic File Lab
        final AlertDialog[] holder = new AlertDialog[1];

        LinearLayout tabRow = new LinearLayout(activity);
        tabRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams trLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        trLp.bottomMargin = UiKit.dp(activity, 10);
        tabRow.setLayoutParams(trLp);

        TextView t0 = UiKit.makePill(activity, Strings.t(ar, "استخبارات النطاق والـ IP", "Domain / IP OSINT"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 11f, 10);
        TextView t1 = UiKit.makePill(activity, Strings.t(ar, "المختبر الجنائي للملفات", "Forensic File Lab"),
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
            t0.setBackground(UiKit.rippleRound(activity, tab[0] == 0 ? UiKit.ACCENT_BLUE : UiKit.BG_CARD_ALT,
                    tab[0] == 0 ? Color.TRANSPARENT : UiKit.BORDER, 10));
            t0.setTextColor(tab[0] == 0 ? Color.WHITE : UiKit.TEXT_SUB);
            t1.setBackground(UiKit.rippleRound(activity, tab[0] == 1 ? UiKit.ACCENT_BLUE : UiKit.BG_CARD_ALT,
                    tab[0] == 1 ? Color.TRANSPARENT : UiKit.BORDER, 10));
            t1.setTextColor(tab[0] == 1 ? Color.WHITE : UiKit.TEXT_SUB);

            host.removeAllViews();
            if (tab[0] == 0) {
                buildOsintTab(activity, host, activePortalUrl, ar);
            } else {
                buildFileLabTab(activity, host, ar, onPickFileToAnalyze);
            }
        };

        t0.setOnClickListener(v -> {
            tab[0] = 0;
            render[0].run();
        });
        t1.setOnClickListener(v -> {
            tab[0] = 1;
            render[0].run();
        });
        render[0].run();

        holder[0] = UiKit.showStyledModal(
                activity,
                Strings.t(ar, "مختبر OSINT وتحليل الملفات الجنائي", "Native OSINT & Forensic File Lab"),
                Strings.t(ar, "سجلات DNS، Geo/ASN، ترويسات الأمان، وتحليل البصمة الحقيقية للملفات",
                        "DoH DNS lookup, IP/ASN recon, HTTP security headers & Magic-Bytes/Entropy file lab"),
                root,
                Strings.t(ar, "إغلاق", "Close")
        );
        if (holder[0].getWindow() != null) {
            holder[0].getWindow().clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
        }
    }

    private static void buildOsintTab(Activity activity, LinearLayout host, String activeUrl, boolean ar) {
        String prefill = extractHost(activeUrl);
        if (prefill.isEmpty()) prefill = "cloudflare.com";

        LinearLayout card = UiKit.makeCard(activity, 13, 12);
        EditText targetEt = new EditText(activity);
        targetEt.setHint("domain.com or 1.1.1.1");
        targetEt.setText(prefill);
        targetEt.setSingleLine(true);
        targetEt.setTextColor(UiKit.TEXT_MAIN);
        targetEt.setHintTextColor(UiKit.TEXT_SUB);
        targetEt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(UiKit.BG_CARD_ALT);
        bg.setCornerRadius(UiKit.dp(activity, 9));
        bg.setStroke(UiKit.dp(activity, 1), UiKit.BORDER);
        targetEt.setBackground(bg);
        int p = UiKit.dp(activity, 9);
        targetEt.setPadding(p, p, p, p);
        card.addView(targetEt);

        TextView outTv = new TextView(activity);
        outTv.setText(Strings.t(ar,
                "أدخل دومين أو عنوان IP للفحص الفوري (DNS A/MX/NS/TXT + Geo/ASN + HTTP Security Headers).",
                "Enter domain or IP to query DoH DNS records, Geo/ASN, & HTTP security headers natively."));
        outTv.setTextColor(UiKit.TEXT_MAIN);
        outTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.8f);
        outTv.setTypeface(Typeface.MONOSPACE);
        outTv.setLineSpacing(UiKit.dp(activity, 2), 1f);
        outTv.setPadding(0, UiKit.dp(activity, 8), 0, UiKit.dp(activity, 6));

        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rLp.topMargin = UiKit.dp(activity, 8);

        TextView runBtn = UiKit.makePill(activity, Strings.t(ar, "استعلام OSINT فوري", "Run Recon"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 11.5f, 9);
        runBtn.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams b1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.5f);
        b1.setMarginEnd(UiKit.dp(activity, 6));
        row.addView(runBtn, b1);

        TextView copyBtn = UiKit.makePill(activity, Strings.t(ar, "نسخ", "Copy"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.ACCENT_GREEN, 11.5f, 9);
        copyBtn.setGravity(Gravity.CENTER);
        copyBtn.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("msf_osint", outTv.getText().toString()));
                Toast.makeText(activity, Strings.t(ar, "تم النسخ", "Copied"), Toast.LENGTH_SHORT).show();
            }
        });
        row.addView(copyBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.7f));
        card.addView(row, rLp);
        card.addView(outTv);

        runBtn.setOnClickListener(v -> {
            String raw = targetEt.getText().toString().trim()
                    .replace("https://", "").replace("http://", "");
            int sl = raw.indexOf('/');
            if (sl > 0) raw = raw.substring(0, sl);
            if (raw.isEmpty()) return;
            final String target = raw;
            outTv.setText("Running DoH DNS + IP/ASN + Header audit"
                    + (VirusTotalHelper.hasApiKey(activity) ? " + VirusTotal..." : "..."));
            IO.execute(() -> {
                String res = performOsintRecon(activity, target);
                MAIN.post(() -> outTv.setText(res));
            });
        });

        host.addView(card);
    }

    private static void buildFileLabTab(Activity activity, LinearLayout host, boolean ar, Runnable onPickFile) {
        LinearLayout card = UiKit.makeCard(activity, 13, 12);
        TextView h = new TextView(activity);
        h.setText(Strings.t(ar, "تحليل الهوية الحقيقية للملف (Forensic Analyzer)", "Magic Bytes, Hashes & Entropy Lab"));
        h.setTextColor(UiKit.ACCENT_GREEN);
        h.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        h.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        card.addView(h);

        TextView s = new TextView(activity);
        s.setText(Strings.t(ar,
                "يفحص البايتات الأولى (Magic Header) لفضح الملفات المزوّرة الامتداد، ويحسب SHA-256 و MD5 ومعدل الانتروبي (0-8) مع ربط مباشر بـ VirusTotal.",
                "Inspects raw Magic Bytes, SHA-256/MD5, Shannon Entropy (0-8), & 1-tap VirusTotal v3 hash/file scan."));
        s.setTextColor(UiKit.TEXT_SUB);
        s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        s.setPadding(0, UiKit.dp(activity, 4), 0, UiKit.dp(activity, 8));
        card.addView(s);

        LinearLayout topBtns = new LinearLayout(activity);
        topBtns.setOrientation(LinearLayout.HORIZONTAL);
        TextView pickBtn = UiKit.makePill(activity, Strings.t(ar, "اختيار ملف للفحص", "Pick File to Analyze"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 11.5f, 10);
        pickBtn.setGravity(Gravity.CENTER);
        pickBtn.setOnClickListener(v -> {
            if (onPickFile != null) onPickFile.run();
        });
        LinearLayout.LayoutParams p1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.3f);
        p1.setMarginEnd(UiKit.dp(activity, 6));
        topBtns.addView(pickBtn, p1);

        TextView vtKeyBtn = UiKit.makePill(activity,
                VirusTotalHelper.hasApiKey(activity) ? "VT Key: ON" : Strings.t(ar, "مفتاح VT", "Set VT Key"),
                UiKit.BG_CARD_ALT, UiKit.ACCENT_ORANGE, UiKit.ACCENT_ORANGE, 11f, 10);
        vtKeyBtn.setGravity(Gravity.CENTER);
        vtKeyBtn.setOnClickListener(v -> VirusTotalHelper.showApiKeySetupDialog(activity, ar, () -> {
            vtKeyBtn.setText(VirusTotalHelper.hasApiKey(activity) ? "VT Key: ON" : Strings.t(ar, "مفتاح VT", "Set VT Key"));
        }));
        topBtns.addView(vtKeyBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.8f));
        card.addView(topBtns);

        TextView resTv = new TextView(activity);
        resTv.setText(Strings.t(ar, "اختر ملفاً لعرض التقرير الجنائي...", "Select a file to inspect its true binary signature..."));
        resTv.setTextColor(UiKit.TEXT_MAIN);
        resTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.8f);
        resTv.setTypeface(Typeface.MONOSPACE);
        resTv.setLineSpacing(UiKit.dp(activity, 2), 1f);
        resTv.setPadding(0, UiKit.dp(activity, 10), 0, UiKit.dp(activity, 8));
        activeFileOutTv = resTv;
        card.addView(resTv);

        LinearLayout vtRow = new LinearLayout(activity);
        vtRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView vtHashBtn = UiKit.makePill(activity,
                Strings.t(ar, "فحص البصمة على VirusTotal", "VT Hash Lookup"),
                UiKit.BG_CARD_ALT, UiKit.ACCENT_GREEN, UiKit.ACCENT_GREEN, 11f, 9);
        vtHashBtn.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams v1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        v1.setMarginEnd(UiKit.dp(activity, 6));
        vtRow.addView(vtHashBtn, v1);

        TextView vtUpBtn = UiKit.makePill(activity,
                Strings.t(ar, "رفع الملف لـ VirusTotal (<32MB)", "Upload to VT (<32MB)"),
                UiKit.BG_CARD_ALT, UiKit.ACCENT_PURPLE, UiKit.ACCENT_PURPLE, 11f, 9);
        vtUpBtn.setGravity(Gravity.CENTER);
        vtRow.addView(vtUpBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(vtRow);

        vtHashBtn.setOnClickListener(v -> {
            if (lastAnalyzedSha256.isEmpty()) {
                Toast.makeText(activity, Strings.t(ar, "اختر ملفاً أولاً", "Analyze a file first"), Toast.LENGTH_SHORT).show();
                return;
            }
            if (!VirusTotalHelper.hasApiKey(activity)) {
                VirusTotalHelper.showApiKeySetupDialog(activity, ar, null);
                return;
            }
            resTv.setText("Querying VirusTotal v3 for SHA-256 " + lastAnalyzedSha256 + " ...");
            IO.execute(() -> {
                String rep = VirusTotalHelper.lookupAuto(activity, lastAnalyzedSha256, ar);
                MAIN.post(() -> resTv.setText(rep));
            });
        });

        vtUpBtn.setOnClickListener(v -> {
            if (lastAnalyzedUri == null) {
                Toast.makeText(activity, Strings.t(ar, "اختر ملفاً أولاً", "Analyze a file first"), Toast.LENGTH_SHORT).show();
                return;
            }
            if (!VirusTotalHelper.hasApiKey(activity)) {
                VirusTotalHelper.showApiKeySetupDialog(activity, ar, null);
                return;
            }
            resTv.setText("Uploading file securely to VirusTotal v3...");
            IO.execute(() -> {
                String rep = VirusTotalHelper.uploadUriToVt(activity, lastAnalyzedUri, ar);
                MAIN.post(() -> resTv.setText(rep));
            });
        });

        host.addView(card);
    }

    public static void handlePickedFileResult(Context ctx, Uri uri) {
        if (ctx == null || uri == null) return;
        lastAnalyzedUri = uri;
        if (activeFileOutTv != null) {
            activeFileOutTv.post(() -> activeFileOutTv.setText("Analyzing binary signature & hashes..."));
        }
        if (embeddedFileOutTv != null) {
            embeddedFileOutTv.post(() -> embeddedFileOutTv.setText("Analyzing binary signature & hashes..."));
        }
        IO.execute(() -> {
            String rep = analyzeFileUri(ctx, uri);
            MAIN.post(() -> {
                if (activeFileOutTv != null) activeFileOutTv.setText(rep);
                if (embeddedFileOutTv != null) embeddedFileOutTv.setText(rep);
                Toast.makeText(ctx, Strings.t(activeFileAr, "اكتمل الفحص الجنائي للملف", "File forensic audit complete"), Toast.LENGTH_SHORT).show();
            });
        });
    }

    public static String analyzeFileUri(Context ctx, Uri uri) {
        String name = "unknown";
        try (Cursor c = ctx.getContentResolver().query(uri, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0 && c.getString(idx) != null) name = c.getString(idx);
            }
        } catch (Throwable ignored) {
        }

        try (InputStream is = ctx.getContentResolver().openInputStream(uri)) {
            if (is == null) return "Unable to open input stream.";
            MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
            MessageDigest md5 = MessageDigest.getInstance("MD5");
            long[] counts = new long[256];
            long total = 0;
            byte[] header = new byte[16];
            int headerLen = 0;
            byte[] buf = new byte[16384];
            int n;
            while ((n = is.read(buf)) != -1) {
                if (headerLen < header.length) {
                    int cp = Math.min(n, header.length - headerLen);
                    System.arraycopy(buf, 0, header, headerLen, cp);
                    headerLen += cp;
                }
                sha256.update(buf, 0, n);
                md5.update(buf, 0, n);
                for (int i = 0; i < n; i++) counts[buf[i] & 0xFF]++;
                total += n;
            }

            double entropy = 0.0;
            if (total > 0) {
                double log2 = Math.log(2.0);
                for (long c : counts) {
                    if (c == 0) continue;
                    double p = (double) c / total;
                    entropy -= p * (Math.log(p) / log2);
                }
            }

            String magicHex = toHex(header, Math.min(headerLen, 12));
            String trueType = detectMagicType(header, headerLen);
            String verdict = entropy > 7.4
                    ? "HIGH ENTROPY (Compressed / Encrypted / Packed)"
                    : (entropy > 5.5 ? "MODERATE ENTROPY (Structured binary)" : "LOW ENTROPY (Text / Unpacked)");

            String shaHex = toHex(sha256.digest(), 32);
            lastAnalyzedSha256 = shaHex;
            StringBuilder sb = new StringBuilder();
            sb.append("File Name   : ").append(name).append("\n");
            sb.append("Exact Size  : ").append(total).append(" bytes\n");
            sb.append("Magic Header: ").append(magicHex).append("\n");
            sb.append("True Type   : ").append(trueType).append("\n");
            sb.append(String.format(Locale.US, "Entropy     : %.3f / 8.000 (%s)\n", entropy, verdict));
            sb.append("SHA-256     :\n  ").append(shaHex).append("\n");
            sb.append("MD5         :\n  ").append(toHex(md5.digest(), 16));
            return sb.toString();
        } catch (Throwable t) {
            return "Analysis error: " + t.getMessage();
        }
    }

    public static String performOsintRecon(Context ctx, String target) {
        StringBuilder sb = new StringBuilder();
        sb.append("=== TARGET: ").append(target).append(" ===\n\n");

        // 1. Local resolution
        String firstIp = target;
        try {
            InetAddress[] addrs = InetAddress.getAllByName(target);
            sb.append("[RESOLVED IPs]\n");
            for (int i = 0; i < Math.min(addrs.length, 6); i++) {
                String ha = addrs[i].getHostAddress();
                if (i == 0 && ha != null) firstIp = ha;
                sb.append("  ").append(ha).append("\n");
            }
            sb.append("\n");
        } catch (Throwable t) {
            sb.append("[RESOLVED IPs] Failed: ").append(t.getMessage()).append("\n\n");
        }

        // 2. IP Geo & ASN via ipwho.is
        try {
            String geoRaw = httpGet("https://ipwho.is/" + URLEncoder.encode(firstIp, "UTF-8"));
            JSONObject g = new JSONObject(geoRaw);
            if (g.optBoolean("success", false)) {
                JSONObject conn = g.optJSONObject("connection");
                sb.append("[IP GEOLOCATION & ASN]\n");
                sb.append("  IP      : ").append(g.optString("ip")).append("\n");
                sb.append("  Location: ").append(g.optString("country")).append(" / ").append(g.optString("city")).append("\n");
                if (conn != null) {
                    sb.append("  ASN/ISP : AS").append(conn.optInt("asn")).append(" — ").append(conn.optString("isp")).append("\n");
                    sb.append("  Org     : ").append(conn.optString("org")).append("\n");
                }
                sb.append("\n");
            }
        } catch (Throwable ignored) {
        }

        // 3. DoH JSON DNS Records (A, AAAA, MX, NS, TXT) if domain
        if (target.matches(".*[a-zA-Z].*")) {
            sb.append("[DNS RECORDS VIA DoH 1.1.1.1]\n");
            for (String type : new String[]{"A", "MX", "NS", "TXT"}) {
                try {
                    String url = "https://cloudflare-dns.com/dns-query?name="
                            + URLEncoder.encode(target, "UTF-8") + "&type=" + type;
                    HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                    c.setRequestProperty("Accept", "application/dns-json");
                    c.setConnectTimeout(4500);
                    c.setReadTimeout(4500);
                    String body = readAll(c);
                    JSONObject obj = new JSONObject(body);
                    JSONArray ans = obj.optJSONArray("Answer");
                    if (ans != null && ans.length() > 0) {
                        for (int i = 0; i < Math.min(ans.length(), 4); i++) {
                            sb.append("  ").append(type).append(": ")
                                    .append(ans.optJSONObject(i).optString("data")).append("\n");
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
            sb.append("\n");

            // 4. HTTP Security Headers Check
            try {
                HttpURLConnection hc = (HttpURLConnection) new URL("https://" + target + "/").openConnection();
                hc.setRequestMethod("HEAD");
                hc.setConnectTimeout(4500);
                hc.setReadTimeout(4500);
                int code = hc.getResponseCode();
                sb.append("[HTTP SECURITY HEADERS (Code ").append(code).append(")]\n");
                String[] check = {"Strict-Transport-Security", "Content-Security-Policy", "X-Frame-Options", "Server"};
                for (String h : check) {
                    String val = hc.getHeaderField(h);
                    sb.append("  ").append(h).append(": ").append(val != null ? val : "(missing)").append("\n");
                }
                hc.disconnect();
            } catch (Throwable ignored) {
            }
        }
        if (VirusTotalHelper.hasApiKey(ctx)) {
            sb.append("\n[VIRUSTOTAL v3 REPUTATION]\n  ")
                    .append(VirusTotalHelper.lookupAuto(ctx, target, activeFileAr).replace("\n", "\n  "));
        }
        return sb.toString().trim();
    }

    private static String detectMagicType(byte[] h, int len) {
        if (len >= 4 && h[0] == 0x50 && h[1] == 0x4B && (h[2] == 0x03 || h[2] == 0x05)) {
            return "ZIP Archive / Android APK / DOCX (PK..)";
        }
        if (len >= 4 && h[0] == 0x7F && h[1] == 'E' && h[2] == 'L' && h[3] == 'F') {
            return "Linux/Android Native ELF Executable";
        }
        if (len >= 4 && h[0] == '%' && h[1] == 'P' && h[2] == 'D' && h[3] == 'F') {
            return "PDF Document (%PDF)";
        }
        if (len >= 2 && h[0] == 'M' && h[1] == 'Z') {
            return "Windows PE/EXE/DLL Binary (MZ)";
        }
        if (len >= 8 && (h[0] & 0xFF) == 0x89 && h[1] == 'P' && h[2] == 'N' && h[3] == 'G') {
            return "PNG Image";
        }
        if (len >= 3 && (h[0] & 0xFF) == 0xFF && (h[1] & 0xFF) == 0xD8 && (h[2] & 0xFF) == 0xFF) {
            return "JPEG Image";
        }
        if (len >= 2 && (h[0] & 0xFF) == 0x1F && (h[1] & 0xFF) == 0x8B) {
            return "GZIP Compressed Stream";
        }
        if (len >= 6 && h[0] == 'S' && h[1] == 'Q' && h[2] == 'L' && h[3] == 'i') {
            return "SQLite Database";
        }
        return "ASCII Text / Raw Data / Unrecognized Binary";
    }

    public static String httpGet(String urlStr) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(urlStr).openConnection();
        c.setConnectTimeout(4500);
        c.setReadTimeout(4500);
        return readAll(c);
    }

    private static String readAll(HttpURLConnection c) throws Exception {
        try (BufferedReader br = new BufferedReader(new InputStreamReader(c.getInputStream()))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
            return sb.toString();
        } finally {
            c.disconnect();
        }
    }

    private static String toHex(byte[] b, int limit) {
        StringBuilder sb = new StringBuilder();
        int n = Math.min(b.length, limit);
        for (int i = 0; i < n; i++) sb.append(String.format(Locale.US, "%02x", b[i] & 0xFF));
        return sb.toString();
    }

    private static String extractHost(String raw) {
        if (raw == null || !raw.startsWith("http")) return "";
        try {
            String h = android.net.Uri.parse(raw).getHost();
            if (h == null || "127.0.0.1".equals(h) || "localhost".equals(h)) return "";
            return h.toLowerCase(Locale.ROOT);
        } catch (Throwable ignored) {
            return "";
        }
    }
}
