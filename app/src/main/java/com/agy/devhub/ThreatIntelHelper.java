package com.agy.devhub;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

import java.net.URLEncoder;
import java.util.Locale;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import okhttp3.FormBody;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * Live Threat Intelligence Verifier (no API key needed):
 * - URL & Domain check via URLhaus (abuse.ch) + Cloudflare Malware Blocking DoH (security.cloudflare-dns.com)
 * - SHA-256 APK / File Hash lookup via MalwareBazaar (abuse.ch)
 */
public final class ThreatIntelHelper {

    private static final OkHttpClient CLIENT = new OkHttpClient.Builder()
            .connectTimeout(7, TimeUnit.SECONDS)
            .readTimeout(9, TimeUnit.SECONDS)
            .build();

    private ThreatIntelHelper() {
    }

    public static void showDialog(Activity activity, String prefillQuery, boolean ar) {
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);

        EditText input = new EditText(activity);
        input.setHint(Strings.t(ar, "أدخل رابط URL أو دومين أو Hash SHA-256...",
                "Enter URL, domain, IP, or SHA-256 hash..."));
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        input.setSingleLine(true);
        input.setTextColor(UiKit.TEXT_MAIN);
        input.setHintTextColor(UiKit.TEXT_SUB);
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(UiKit.BG_CARD);
        bg.setCornerRadius(UiKit.dp(activity, 10));
        bg.setStroke(UiKit.dp(activity, 1), UiKit.BORDER);
        input.setBackground(bg);
        int p = UiKit.dp(activity, 10);
        input.setPadding(p, p, p, p);
        if (prefillQuery != null && !prefillQuery.isEmpty()) input.setText(prefillQuery);
        LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        iLp.bottomMargin = UiKit.dp(activity, 8);
        body.addView(input, iLp);

        LinearLayout topRow = new LinearLayout(activity);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tLp.bottomMargin = UiKit.dp(activity, 8);

        TextView scanBtn = UiKit.makePill(activity,
                Strings.t(ar, "فحص التهديدات (VT + Abuse.ch)", "Run Scan (VT + Abuse.ch)"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 11.5f, 10);
        scanBtn.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams s1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.5f);
        s1.setMarginEnd(UiKit.dp(activity, 6));
        topRow.addView(scanBtn, s1);

        boolean vtReady = VirusTotalHelper.hasApiKey(activity);
        TextView vtKeyBtn = UiKit.makePill(activity,
                vtReady ? "VT Key: ON" : Strings.t(ar, "مفتاح VirusTotal", "Set VT Key"),
                UiKit.BG_CARD_ALT,
                vtReady ? UiKit.ACCENT_GREEN : UiKit.ACCENT_ORANGE,
                vtReady ? UiKit.ACCENT_GREEN : UiKit.ACCENT_ORANGE, 11f, 10);
        vtKeyBtn.setGravity(Gravity.CENTER);
        topRow.addView(vtKeyBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.9f));
        body.addView(topRow, tLp);

        vtKeyBtn.setOnClickListener(v -> VirusTotalHelper.showApiKeySetupDialog(activity, ar, () -> {
            boolean ready = VirusTotalHelper.hasApiKey(activity);
            vtKeyBtn.setText(ready ? "VT Key: ON" : Strings.t(ar, "مفتاح VirusTotal", "Set VT Key"));
            vtKeyBtn.setBackground(UiKit.rippleRound(activity, UiKit.BG_CARD_ALT,
                    ready ? UiKit.ACCENT_GREEN : UiKit.ACCENT_ORANGE, 10));
            vtKeyBtn.setTextColor(ready ? UiKit.ACCENT_GREEN : UiKit.ACCENT_ORANGE);
        }));

        TextView out = new TextView(activity);
        out.setTextColor(UiKit.TEXT_MAIN);
        out.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        out.setTypeface(Typeface.MONOSPACE);
        GradientDrawable obg = new GradientDrawable();
        obg.setColor(Color.parseColor("#07090D"));
        obg.setCornerRadius(UiKit.dp(activity, 10));
        obg.setStroke(UiKit.dp(activity, 1), UiKit.BORDER);
        out.setBackground(obg);
        out.setPadding(p, p, p, p);
        out.setText(Strings.t(ar, "جاهز للفحص عبر VirusTotal + URLhaus + MalwareBazaar + CF...",
                "Ready for VirusTotal + URLhaus + MalwareBazaar + Cloudflare lookup..."));
        body.addView(out);

        Handler h = new Handler(Looper.getMainLooper());
        Runnable runLookup = () -> {
            String q = input.getText().toString().trim();
            if (q.isEmpty()) return;
            out.setTextColor(UiKit.TEXT_SUB);
            out.setText(Strings.t(ar, "جاري الاستعلام من VirusTotal و URLhaus و MalwareBazaar...",
                    "Querying VirusTotal v3, URLhaus, MalwareBazaar & Cloudflare..."));
            Executors.newSingleThreadExecutor().execute(() -> {
                String report = querySync(activity, q, ar);
                h.post(() -> {
                    out.setTextColor(report.contains("MALICIOUS") || report.contains("THREAT") || report.contains("SUSPICIOUS")
                            ? UiKit.ACCENT_DANGER : UiKit.ACCENT_GREEN);
                    out.setText(report);
                });
            });
        };

        scanBtn.setOnClickListener(v -> runLookup.run());
        if (prefillQuery != null && !prefillQuery.isEmpty()) {
            runLookup.run();
        }

        android.app.AlertDialog d = UiKit.showStyledModal(
                activity,
                Strings.t(ar, "فاحص التهديدات و VirusTotal", "Threat Intel & VirusTotal Scanner"),
                Strings.t(ar, "فحص فوري ضد VirusTotal (بمفتاحك) و MalwareBazaar و URLhaus و Cloudflare",
                        "Query VirusTotal v3 (with your API key), MalwareBazaar, URLhaus & Cloudflare"),
                body,
                Strings.t(ar, "إغلاق", "Close")
        );
        if (d.getWindow() != null) {
            d.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    | WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
        }
    }

    public static String querySync(String rawInput, boolean ar) {
        return querySync(null, rawInput, ar);
    }

    public static String querySync(Context ctx, String rawInput, boolean ar) {
        String q = rawInput.trim();
        StringBuilder sb = new StringBuilder();
        sb.append("Target: ").append(q).append("\n\n");

        boolean isSha256 = q.matches("^[A-Fa-f0-9]{64}$");
        if (isSha256) {
            sb.append("[1] MalwareBazaar (abuse.ch):\n");
            try {
                Request req = new Request.Builder()
                        .url("https://mb-api.abuse.ch/api/v1/")
                        .post(new FormBody.Builder()
                                .add("query", "get_info")
                                .add("hash", q.toLowerCase(Locale.ROOT))
                                .build())
                        .build();
                try (Response resp = CLIENT.newCall(req).execute()) {
                    String raw = resp.body() != null ? resp.body().string() : "";
                    JSONObject obj = new JSONObject(raw);
                    String st = obj.optString("query_status", "");
                    if ("ok".equals(st)) {
                        sb.append("  VERDICT: MALICIOUS / KNOWN MALWARE SAMPLE!\n")
                                .append("  Details: ").append(raw.substring(0, Math.min(260, raw.length()))).append("\n");
                    } else if ("hash_not_found".equals(st)) {
                        sb.append("  VERDICT: CLEAN / Not listed in MalwareBazaar.\n");
                    } else {
                        sb.append("  Status: ").append(st).append("\n");
                    }
                }
            } catch (Throwable t) {
                sb.append("  Lookup error: ").append(t.getMessage()).append("\n");
            }
            if (ctx != null) {
                sb.append("\n[2] VirusTotal v3 API:\n  ")
                        .append(VirusTotalHelper.lookupAuto(ctx, q, ar).replace("\n", "\n  "))
                        .append("\n");
            }
            return sb.toString();
        }

        // Extract host
        String host = q.replaceFirst("^https?://", "").split("[/:?#]")[0].toLowerCase(Locale.ROOT);
        boolean isUrl = q.startsWith("http://") || q.startsWith("https://");

        sb.append("[1] URLhaus (abuse.ch):\n");
        try {
            FormBody fb = isUrl
                    ? new FormBody.Builder().add("url", q).build()
                    : new FormBody.Builder().add("host", host).build();
            Request req = new Request.Builder()
                    .url(isUrl ? "https://urlhaus-api.abuse.ch/v1/url/" : "https://urlhaus-api.abuse.ch/v1/host/")
                    .post(fb)
                    .build();
            try (Response resp = CLIENT.newCall(req).execute()) {
                String raw = resp.body() != null ? resp.body().string() : "";
                JSONObject obj = new JSONObject(raw);
                String st = obj.optString("query_status", "");
                if ("ok".equals(st)) {
                    String threat = obj.optString("threat", obj.optString("urlhaus_reference", "Malware host"));
                    sb.append("  VERDICT: THREAT DETECTED! -> ").append(threat).append("\n");
                } else if ("no_results".equals(st)) {
                    sb.append("  VERDICT: CLEAN / Not flagged on URLhaus.\n");
                } else {
                    sb.append("  Status: ").append(st).append("\n");
                }
            }
        } catch (Throwable t) {
            sb.append("  Error: ").append(t.getMessage()).append("\n");
        }

        sb.append("\n[2] Cloudflare Security DoH (1.1.1.2):\n");
        try {
            Request req = new Request.Builder()
                    .url("https://security.cloudflare-dns.com/dns-query?name="
                            + URLEncoder.encode(host, "UTF-8") + "&type=A")
                    .header("Accept", "application/dns-json")
                    .build();
            try (Response resp = CLIENT.newCall(req).execute()) {
                String raw = resp.body() != null ? resp.body().string() : "";
                JSONObject obj = new JSONObject(raw);
                if (raw.contains("\"0.0.0.0\"") || obj.optInt("Status", 0) == 2) {
                    sb.append("  VERDICT: BLOCKED BY CLOUDFLARE MALWARE FILTER!\n");
                } else {
                    sb.append("  VERDICT: Allowed (Status ").append(obj.optInt("Status", -1)).append(")\n");
                }
            }
        } catch (Throwable t) {
            sb.append("  Error: ").append(t.getMessage()).append("\n");
        }

        if (ctx != null) {
            sb.append("\n[3] VirusTotal v3 API:\n  ")
                    .append(VirusTotalHelper.lookupAuto(ctx, q, ar).replace("\n", "\n  "))
                    .append("\n");
        }
        return sb.toString();
    }
}
