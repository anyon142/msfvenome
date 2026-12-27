package com.agy.devhub;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.text.InputType;
import android.util.Base64;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

import okhttp3.FormBody;
import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * VirusTotal API v3 Integration:
 * - Stores user's x-apikey encrypted with hardware AndroidKeyStore AES-256-GCM.
 * - Supports File Hash (MD5/SHA1/SHA256), URL lookup + scan submission, Domain, IPv4,
 *   and optional small-file upload (<= 32 MB).
 */
public final class VirusTotalHelper {

    private static final String KEY_FILE = "vt_apikey_enc.dat";
    private static final long MAX_UPLOAD_BYTES = 32L * 1024L * 1024L;
    private static final OkHttpClient CLIENT = new OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .build();

    private VirusTotalHelper() {
    }

    public static synchronized boolean hasApiKey(Context ctx) {
        return !getApiKey(ctx).isEmpty();
    }

    public static synchronized void saveApiKey(Context ctx, String rawKey) {
        if (ctx == null) return;
        String clean = rawKey != null ? rawKey.trim() : "";
        if (clean.isEmpty()) {
            clearApiKey(ctx);
            return;
        }
        try {
            String enc = EncryptedCryptoBox.encrypt(clean);
            File f = new File(ctx.getFilesDir(), KEY_FILE);
            try (FileOutputStream fos = new FileOutputStream(f)) {
                fos.write(enc.getBytes(StandardCharsets.UTF_8));
            }
        } catch (Throwable ignored) {
        }
    }

    public static synchronized String getApiKey(Context ctx) {
        if (ctx == null) return "";
        File f = new File(ctx.getFilesDir(), KEY_FILE);
        if (!f.exists()) return "";
        try (FileInputStream fis = new FileInputStream(f);
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[1024];
            int n;
            while ((n = fis.read(buf)) != -1) bos.write(buf, 0, n);
            return EncryptedCryptoBox.decrypt(new String(bos.toByteArray(), StandardCharsets.UTF_8)).trim();
        } catch (Throwable ignored) {
            return "";
        }
    }

    public static synchronized void clearApiKey(Context ctx) {
        if (ctx == null) return;
        File f = new File(ctx.getFilesDir(), KEY_FILE);
        if (f.exists()) f.delete();
    }

    public static void showApiKeySetupDialog(Activity activity, boolean ar, Runnable onChanged) {
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);

        boolean configured = hasApiKey(activity);
        TextView info = new TextView(activity);
        info.setText(Strings.t(ar,
                configured
                        ? "الحالة: مفتاح VirusTotal محفوظ ومشفّر (AES-256-GCM).\nأدخل مفتاحاً جديداً لاستبداله أو امسحه:"
                        : "أدخل مفتاح VirusTotal API v3 الخاص بك لربط فحص الروابط والنطاقات والملفات والـ APK بـ 70+ محرك حماية:",
                configured
                        ? "Status: VirusTotal API Key stored encrypted (AES-256-GCM).\nEnter a new key to replace it, or clear:"
                        : "Enter your free/pro VirusTotal v3 API key (encrypted with AES-256-GCM) to enable multi-engine scanning:"));
        info.setTextColor(configured ? UiKit.ACCENT_GREEN : UiKit.TEXT_SUB);
        info.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        info.setPadding(0, 0, 0, UiKit.dp(activity, 8));
        body.addView(info);

        EditText keyEt = new EditText(activity);
        keyEt.setHint("Paste 64-char VirusTotal x-apikey...");
        keyEt.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        keyEt.setSingleLine(true);
        keyEt.setTextColor(UiKit.TEXT_MAIN);
        keyEt.setHintTextColor(UiKit.TEXT_SUB);
        keyEt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        keyEt.setTypeface(Typeface.MONOSPACE);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(UiKit.BG_CARD_ALT);
        bg.setCornerRadius(UiKit.dp(activity, 10));
        bg.setStroke(UiKit.dp(activity, 1), UiKit.BORDER);
        keyEt.setBackground(bg);
        int p = UiKit.dp(activity, 10);
        keyEt.setPadding(p, p, p, p);
        body.addView(keyEt);

        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rLp.topMargin = UiKit.dp(activity, 10);

        final AlertDialog[] holder = new AlertDialog[1];

        TextView saveBtn = UiKit.makePill(activity, Strings.t(ar, "حفظ مشفر (AES-256)", "Save Encrypted"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 11.5f, 9);
        saveBtn.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams s1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.4f);
        s1.setMarginEnd(UiKit.dp(activity, 6));
        row.addView(saveBtn, s1);

        TextView clearBtn = UiKit.makePill(activity, Strings.t(ar, "حذف المفتاح", "Remove"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.ACCENT_DANGER, 11.5f, 9);
        clearBtn.setGravity(Gravity.CENTER);
        row.addView(clearBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.8f));
        body.addView(row, rLp);

        saveBtn.setOnClickListener(v -> {
            String k = keyEt.getText() != null ? keyEt.getText().toString().trim() : "";
            if (k.length() < 16) {
                Toast.makeText(activity, Strings.t(ar, "أدخل مفتاح VirusTotal API صحيح", "Enter a valid VirusTotal API key"), Toast.LENGTH_SHORT).show();
                return;
            }
            saveApiKey(activity, k);
            Toast.makeText(activity, Strings.t(ar, "تم حفظ مفتاح VirusTotal مشفراً بنجاح", "VirusTotal API key saved encrypted"), Toast.LENGTH_SHORT).show();
            if (holder[0] != null) holder[0].dismiss();
            if (onChanged != null) onChanged.run();
        });

        clearBtn.setOnClickListener(v -> {
            clearApiKey(activity);
            Toast.makeText(activity, Strings.t(ar, "تم حذف المفتاح", "VirusTotal API key removed"), Toast.LENGTH_SHORT).show();
            if (holder[0] != null) holder[0].dismiss();
            if (onChanged != null) onChanged.run();
        });

        holder[0] = UiKit.showStyledModal(
                activity,
                Strings.t(ar, "إعداد مفتاح VirusTotal API", "VirusTotal v3 API Key"),
                Strings.t(ar, "يُحفظ المفتاح مشفراً بالعتاد ويُمسح تلقائياً مع رمز الطوارئ",
                        "Stored via hardware AES-256-GCM; auto-wiped on Panic PIN"),
                body,
                Strings.t(ar, "إغلاق", "Close")
        );
        if (holder[0].getWindow() != null) {
            holder[0].getWindow().setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE);
            holder[0].getWindow().clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
        }
    }

    public static String lookupAuto(Context ctx, String rawTarget, boolean ar) {
        String apiKey = getApiKey(ctx);
        if (apiKey.isEmpty()) {
            return Strings.t(ar,
                    "مفتاح VirusTotal غير مضبوط — اضغط «مفتاح VirusTotal» لإدخاله.",
                    "VirusTotal API key not configured — tap VT Key button above to add it.");
        }
        String q = rawTarget != null ? rawTarget.trim() : "";
        if (q.isEmpty()) return "Empty target.";

        try {
            if (q.matches("^[A-Fa-f0-9]{32}$") || q.matches("^[A-Fa-f0-9]{40}$") || q.matches("^[A-Fa-f0-9]{64}$")) {
                return queryFileHash(apiKey, q.toLowerCase(Locale.ROOT), ar);
            }
            if (q.startsWith("http://") || q.startsWith("https://")) {
                return queryOrSubmitUrl(apiKey, q, ar);
            }
            if (q.matches("^\\d{1,3}(\\.\\d{1,3}){3}$")) {
                return queryIp(apiKey, q, ar);
            }
            String host = q.replaceFirst("^https?://", "").split("[/:?#]")[0].toLowerCase(Locale.ROOT);
            return queryDomain(apiKey, host, ar);
        } catch (Throwable t) {
            return "VirusTotal Error: " + t.getMessage();
        }
    }

    private static String queryFileHash(String apiKey, String hash, boolean ar) throws Exception {
        Request req = new Request.Builder()
                .url("https://www.virustotal.com/api/v3/files/" + hash)
                .header("x-apikey", apiKey)
                .build();
        try (Response resp = CLIENT.newCall(req).execute()) {
            String body = resp.body() != null ? resp.body().string() : "";
            if (resp.code() == 404) {
                return Strings.t(ar,
                        "البصمة غير موجودة بعد في قاعدة VirusTotal (404). يمكنك رفع الملف لفحصه.",
                        "Hash not found in VirusTotal database (404). Use Upload Scan for unknown files.");
            }
            if (resp.code() == 401 || resp.code() == 403) {
                return "Auth Error (" + resp.code() + "): Invalid VirusTotal API Key.";
            }
            if (!resp.isSuccessful()) {
                return "HTTP " + resp.code() + ": " + trimError(body);
            }
            return formatVtAttributes("FILE", hash, new JSONObject(body));
        }
    }

    private static String queryOrSubmitUrl(String apiKey, String url, boolean ar) throws Exception {
        String urlId = Base64.encodeToString(
                url.getBytes(StandardCharsets.UTF_8),
                Base64.URL_SAFE | Base64.NO_PADDING | Base64.NO_WRAP
        );
        Request req = new Request.Builder()
                .url("https://www.virustotal.com/api/v3/urls/" + urlId)
                .header("x-apikey", apiKey)
                .build();
        try (Response resp = CLIENT.newCall(req).execute()) {
            String body = resp.body() != null ? resp.body().string() : "";
            if (resp.code() == 404) {
                // Auto-submit URL for scanning
                Request submitReq = new Request.Builder()
                        .url("https://www.virustotal.com/api/v3/urls")
                        .header("x-apikey", apiKey)
                        .post(new FormBody.Builder().add("url", url).build())
                        .build();
                try (Response subResp = CLIENT.newCall(submitReq).execute()) {
                    String sBody = subResp.body() != null ? subResp.body().string() : "";
                    if (!subResp.isSuccessful()) {
                        return "URL Submit Error (" + subResp.code() + "): " + trimError(sBody);
                    }
                    String analysisId = new JSONObject(sBody).optJSONObject("data") != null
                            ? new JSONObject(sBody).getJSONObject("data").optString("id", "")
                            : "";
                    return Strings.t(ar,
                            "تم إرسال الرابط إلى VirusTotal للفحص الآن!\nAnalysis ID: " + analysisId + "\nأعد الفحص بعد 5 ثوانٍ لعرض النتيجة.",
                            "URL submitted to VirusTotal for live scan!\nAnalysis ID: " + analysisId + "\nRe-run scan in ~5s for engine verdicts.");
                }
            }
            if (!resp.isSuccessful()) {
                return "VT URL HTTP " + resp.code() + ": " + trimError(body);
            }
            return formatVtAttributes("URL", url, new JSONObject(body));
        }
    }

    private static String queryDomain(String apiKey, String domain, boolean ar) throws Exception {
        Request req = new Request.Builder()
                .url("https://www.virustotal.com/api/v3/domains/" + URLEncoder.encode(domain, "UTF-8"))
                .header("x-apikey", apiKey)
                .build();
        try (Response resp = CLIENT.newCall(req).execute()) {
            String body = resp.body() != null ? resp.body().string() : "";
            if (!resp.isSuccessful()) return "VT Domain HTTP " + resp.code() + ": " + trimError(body);
            return formatVtAttributes("DOMAIN", domain, new JSONObject(body));
        }
    }

    private static String queryIp(String apiKey, String ip, boolean ar) throws Exception {
        Request req = new Request.Builder()
                .url("https://www.virustotal.com/api/v3/ip_addresses/" + URLEncoder.encode(ip, "UTF-8"))
                .header("x-apikey", apiKey)
                .build();
        try (Response resp = CLIENT.newCall(req).execute()) {
            String body = resp.body() != null ? resp.body().string() : "";
            if (!resp.isSuccessful()) return "VT IP HTTP " + resp.code() + ": " + trimError(body);
            return formatVtAttributes("IP", ip, new JSONObject(body));
        }
    }

    public static String uploadUriToVt(Context ctx, Uri uri, boolean ar) {
        String apiKey = getApiKey(ctx);
        if (apiKey.isEmpty()) {
            return Strings.t(ar, "اضبط مفتاح VirusTotal API أولاً.", "Configure VirusTotal API Key first.");
        }
        String name = "sample.bin";
        long size = -1L;
        try (Cursor c = ctx.getContentResolver().query(uri, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int nIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                int sIdx = c.getColumnIndex(OpenableColumns.SIZE);
                if (nIdx >= 0 && c.getString(nIdx) != null) name = c.getString(nIdx);
                if (sIdx >= 0) size = c.getLong(sIdx);
            }
        } catch (Throwable ignored) {
        }
        if (size > MAX_UPLOAD_BYTES) {
            return Strings.t(ar,
                    "حجم الملف يتجاوز حد الرفع المجاني 32MB — استخدم فحص البصمة SHA-256.",
                    "File exceeds 32MB free upload limit — check via SHA-256 hash instead.");
        }
        try (InputStream is = ctx.getContentResolver().openInputStream(uri);
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            if (is == null) return "Cannot read file.";
            byte[] buf = new byte[16384];
            int n;
            long total = 0;
            while ((n = is.read(buf)) != -1) {
                total += n;
                if (total > MAX_UPLOAD_BYTES) return "File exceeds 32MB upload limit.";
                bos.write(buf, 0, n);
            }
            RequestBody filePart = RequestBody.create(bos.toByteArray(), MediaType.parse("application/octet-stream"));
            RequestBody multi = new MultipartBody.Builder()
                    .setType(MultipartBody.FORM)
                    .addFormDataPart("file", name, filePart)
                    .build();
            Request req = new Request.Builder()
                    .url("https://www.virustotal.com/api/v3/files")
                    .header("x-apikey", apiKey)
                    .post(multi)
                    .build();
            try (Response resp = CLIENT.newCall(req).execute()) {
                String body = resp.body() != null ? resp.body().string() : "";
                if (!resp.isSuccessful()) return "VT Upload HTTP " + resp.code() + ": " + trimError(body);
                String aid = "";
                JSONObject o = new JSONObject(body).optJSONObject("data");
                if (o != null) aid = o.optString("id", "");
                return Strings.t(ar,
                        "تم رفع الملف (" + name + ") إلى VirusTotal بنجاح!\nAnalysis ID: " + aid + "\nانتظر قليلاً ثم افحص البصمة SHA-256 لقراءة نتيجة المحركات.",
                        "Uploaded " + name + " to VirusTotal!\nAnalysis ID: " + aid + "\nRe-check SHA-256 shortly for engine verdicts.");
            }
        } catch (Throwable t) {
            return "Upload Error: " + t.getMessage();
        }
    }

    private static String formatVtAttributes(String kind, String target, JSONObject root) {
        JSONObject data = root.optJSONObject("data");
        if (data == null) return "No data returned.";
        JSONObject attr = data.optJSONObject("attributes");
        if (attr == null) return "No attributes returned.";

        JSONObject stats = attr.optJSONObject("last_analysis_stats");
        int mal = stats != null ? stats.optInt("malicious", 0) : 0;
        int susp = stats != null ? stats.optInt("suspicious", 0) : 0;
        int harm = stats != null ? stats.optInt("harmless", 0) : 0;
        int undet = stats != null ? stats.optInt("undetected", 0) : 0;
        int total = mal + susp + harm + undet;
        int rep = attr.optInt("reputation", 0);

        StringBuilder sb = new StringBuilder();
        sb.append("VirusTotal [").append(kind).append("]: ").append(mal > 0 ? "MALICIOUS!" : (susp > 0 ? "SUSPICIOUS" : "CLEAN")).append("\n");
        sb.append("  Detections : ").append(mal).append(" malicious, ").append(susp)
                .append(" suspicious / ").append(total).append(" engines\n");
        sb.append("  Reputation : ").append(rep).append("\n");

        if (attr.has("meaningful_name")) {
            sb.append("  Name       : ").append(attr.optString("meaningful_name")).append("\n");
        }
        if (attr.has("as_owner")) {
            sb.append("  AS Owner   : AS").append(attr.optInt("asn")).append(" ")
                    .append(attr.optString("as_owner")).append(" (").append(attr.optString("country")).append(")\n");
        }
        if (attr.has("registrar")) {
            sb.append("  Registrar  : ").append(attr.optString("registrar")).append("\n");
        }
        JSONObject ptc = attr.optJSONObject("popular_threat_classification");
        if (ptc != null && ptc.has("suggested_threat_label")) {
            sb.append("  Threat Tag : ").append(ptc.optString("suggested_threat_label")).append("\n");
        }

        // List up to 6 engines that flagged it
        JSONObject results = attr.optJSONObject("last_analysis_results");
        if (results != null && (mal > 0 || susp > 0)) {
            sb.append("  Flagged By : ");
            int shown = 0;
            Iterator<String> it = results.keys();
            while (it.hasNext() && shown < 6) {
                String eng = it.next();
                JSONObject eo = results.optJSONObject(eng);
                if (eo == null) continue;
                String cat = eo.optString("category", "");
                if ("malicious".equals(cat) || "suspicious".equals(cat)) {
                    if (shown > 0) sb.append(", ");
                    sb.append(eng).append(" (").append(eo.optString("result", cat)).append(")");
                    shown++;
                }
            }
            sb.append("\n");
        }
        return sb.toString().trim();
    }

    private static String trimError(String raw) {
        if (raw == null) return "";
        return raw.length() > 180 ? raw.substring(0, 180) + "..." : raw;
    }
}
