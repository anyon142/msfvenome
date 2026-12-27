package com.agy.devhub;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.text.InputType;
import android.util.Base64;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.security.spec.KeySpec;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Portable Zero-Knowledge Encrypted Backup Engine (.msfbak):
 * Uses PBKDF2WithHmacSHA256 (120,000 iterations, random 16-byte salt) + AES-256-GCM.
 * Exports/Restores Password Vault, Cookie Vault, VirusTotal key, Bookmarks,
 * DNS Custom Block/Allow lists, Playbooks settings, and Caged Apps across ANY device.
 */
public final class ZeroKnowledgeBackupManager {

    public static final int REQ_ZK_EXPORT = 4501;
    public static final int REQ_ZK_IMPORT = 4502;
    private static final int ITERATIONS = 120_000;
    private static final int SALT_LEN = 16;
    private static final int IV_LEN = 12;
    private static final SecureRandom RNG = new SecureRandom();

    private static volatile String pendingPassphrase = "";

    private ZeroKnowledgeBackupManager() {
    }

    public static void showDialog(Activity activity, boolean ar) {
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);

        LinearLayout infoCard = UiKit.makeCard(activity, 13, 12);
        TextView h = new TextView(activity);
        h.setText(Strings.t(ar, "النسخ الاحتياطي المشفر Zero-Knowledge (.msfbak)", "Zero-Knowledge Portable Vault (.msfbak)"));
        h.setTextColor(UiKit.ACCENT_GREEN);
        h.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        h.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        infoCard.addView(h);

        TextView s = new TextView(activity);
        s.setText(Strings.t(ar,
                "يُشفّر خزنة كلمات المرور، Cookie Vault، الإشارات، قواعد DNS، وبيانات العزل بمفتاح AES-256-GCM مشتق من كلمة مرورك فقط (PBKDF2 120k) — ينقلك إلى أي هاتف جديد بأمان تام.",
                "Encrypts Passwords, Cookie Vault, Bookmarks, VT Key, Custom DNS Blocklist & Caged Apps with AES-256-GCM + PBKDF2(120k) using ONLY your passphrase."));
        s.setTextColor(UiKit.TEXT_SUB);
        s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        s.setPadding(0, UiKit.dp(activity, 6), 0, 0);
        infoCard.addView(s);
        body.addView(infoCard);

        LinearLayout btnRow = new LinearLayout(activity);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView expBtn = UiKit.makePill(activity, Strings.t(ar, "تصدير .msfbak مشفر", "Export .msfbak"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 12f, 10);
        expBtn.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams b1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        b1.setMarginEnd(UiKit.dp(activity, 6));
        btnRow.addView(expBtn, b1);

        TextView impBtn = UiKit.makePill(activity, Strings.t(ar, "استيراد وفك التشفير", "Restore .msfbak"),
                UiKit.BG_CARD_ALT, UiKit.ACCENT_GREEN, UiKit.ACCENT_GREEN, 12f, 10);
        impBtn.setGravity(Gravity.CENTER);
        btnRow.addView(impBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        body.addView(btnRow);

        expBtn.setOnClickListener(v -> promptPassphrase(activity, ar, true, pass -> {
            pendingPassphrase = pass;
            String stamp = new SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(new Date());
            Intent create = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            create.addCategory(Intent.CATEGORY_OPENABLE);
            create.setType("application/octet-stream");
            create.putExtra(Intent.EXTRA_TITLE, "msfvenome_vault_" + stamp + ".msfbak");
            activity.startActivityForResult(create, REQ_ZK_EXPORT);
        }));

        impBtn.setOnClickListener(v -> promptPassphrase(activity, ar, false, pass -> {
            pendingPassphrase = pass;
            Intent open = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            open.addCategory(Intent.CATEGORY_OPENABLE);
            open.setType("*/*");
            activity.startActivityForResult(open, REQ_ZK_IMPORT);
        }));

        UiKit.showStyledModal(
                activity,
                Strings.t(ar, "خزنة النسخ المشفر Zero-Knowledge", "Zero-Knowledge Backup Vault"),
                Strings.t(ar, "حماية شاملة ضد السرقة أو فقدان الهاتف", "Portable AES-256-GCM encrypted backup across devices"),
                body,
                Strings.t(ar, "إغلاق", "Close")
        );
    }

    public static void handleExportResult(Activity activity, Uri uri, boolean ar) {
        if (uri == null || pendingPassphrase.isEmpty()) return;
        String pass = pendingPassphrase;
        pendingPassphrase = "";
        try {
            JSONObject payload = collectAllData(activity);
            byte[] encryptedEnvelope = encryptEnvelope(payload.toString().getBytes(StandardCharsets.UTF_8), pass);
            try (OutputStream os = activity.getContentResolver().openOutputStream(uri)) {
                if (os != null) os.write(encryptedEnvelope);
            }
            Toast.makeText(activity, Strings.t(ar, "تم تصدير النسخة المشفرة .msfbak بنجاح", "Zero-Knowledge .msfbak exported!"), Toast.LENGTH_LONG).show();
        } catch (Throwable t) {
            Toast.makeText(activity, "ZK Export failed: " + t.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    public static void handleImportResult(Activity activity, Uri uri, boolean ar, Runnable onRestored) {
        if (uri == null || pendingPassphrase.isEmpty()) return;
        String pass = pendingPassphrase;
        pendingPassphrase = "";
        try (InputStream is = activity.getContentResolver().openInputStream(uri);
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            if (is == null) return;
            byte[] buf = new byte[8192];
            int n;
            while ((n = is.read(buf)) != -1) bos.write(buf, 0, n);
            byte[] plain = decryptEnvelope(bos.toByteArray(), pass);
            JSONObject root = new JSONObject(new String(plain, StandardCharsets.UTF_8));
            applyAllData(activity, root);
            if (onRestored != null) onRestored.run();
            Toast.makeText(activity, Strings.t(ar, "تمت استعادة كامل الخزنة والإعدادات بنجاح!", "Zero-Knowledge Vault restored!"), Toast.LENGTH_LONG).show();
        } catch (Throwable t) {
            Toast.makeText(activity, Strings.t(ar, "كلمة المرور خاطئة أو الملف تالف: ", "Wrong passphrase or corrupt file: ") + t.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private static JSONObject collectAllData(Context ctx) throws Exception {
        SharedPreferences sp = ctx.getSharedPreferences("devhub_prefs", Context.MODE_PRIVATE);
        JSONObject root = new JSONObject();
        root.put("schema", "msfvenome-zk-backup-v12");
        root.put("exportedAt", System.currentTimeMillis());

        root.put("passwordVault", EncryptedVaultDialog.loadVaultRoot(ctx));

        JSONArray ckArr = new JSONArray();
        for (CookieVaultHelper.CookieSessionEntry e : CookieVaultHelper.loadAllSessions(ctx)) {
            JSONObject o = new JSONObject();
            o.put("id", e.id);
            o.put("domain", e.domain);
            o.put("url", e.url);
            o.put("title", e.title);
            o.put("savedAt", e.savedAt);
            o.put("cookies", e.cookies);
            ckArr.put(o);
        }
        root.put("cookieVault", ckArr);

        root.put("vtApiKey", VirusTotalHelper.getApiKey(ctx));
        root.put("bookmarks", sp.getString(PortalExtrasHelper.KEY_BOOKMARKS, "[]"));
        root.put("customBlockDomains", new JSONArray(LocalDnsVpnService.getCustomBlockSet(ctx)));
        root.put("customAllowDomains", new JSONArray(LocalDnsVpnService.getCustomAllowSet(ctx)));
        root.put("cagedApps", sp.getString(WorkSandboxDialog.KEY_CAGED_APPS, "[]"));
        root.put("customContainers", sp.getString(PortalExtrasHelper.KEY_CUSTOM_CONTAINERS, "[]"));
        root.put("uaProfile", sp.getString(PortalExtrasHelper.KEY_UA_PROFILE, "mobile"));
        root.put("pbOpenWifi", SecurityPlaybooksManager.isOpenWifiRuleEnabled(ctx));
        root.put("pbSensorRevoke", SecurityPlaybooksManager.isSensorRevokeRuleEnabled(ctx));
        return root;
    }

    private static void applyAllData(Context ctx, JSONObject root) throws Exception {
        if (!"msfvenome-zk-backup-v12".equals(root.optString("schema"))) {
            throw new IllegalArgumentException("Invalid backup schema");
        }
        JSONObject pv = root.optJSONObject("passwordVault");
        if (pv != null) EncryptedVaultDialog.saveVaultRoot(ctx, pv);

        JSONArray ckArr = root.optJSONArray("cookieVault");
        if (ckArr != null) {
            List<CookieVaultHelper.CookieSessionEntry> list = new ArrayList<>();
            for (int i = 0; i < ckArr.length(); i++) {
                JSONObject o = ckArr.optJSONObject(i);
                if (o == null) continue;
                list.add(new CookieVaultHelper.CookieSessionEntry(
                        o.optString("id"), o.optString("domain"), o.optString("url"),
                        o.optString("title"), o.optString("savedAt"), o.optJSONArray("cookies")));
            }
            CookieVaultHelper.persistSessions(ctx, list);
        }

        String vt = root.optString("vtApiKey", "");
        if (!vt.isEmpty()) VirusTotalHelper.saveApiKey(ctx, vt);

        SharedPreferences.Editor ed = ctx.getSharedPreferences("devhub_prefs", Context.MODE_PRIVATE).edit();
        if (root.has("bookmarks")) ed.putString(PortalExtrasHelper.KEY_BOOKMARKS, root.optString("bookmarks", "[]"));
        if (root.has("cagedApps")) ed.putString(WorkSandboxDialog.KEY_CAGED_APPS, root.optString("cagedApps", "[]"));
        if (root.has("customContainers")) ed.putString(PortalExtrasHelper.KEY_CUSTOM_CONTAINERS, root.optString("customContainers", "[]"));
        if (root.has("uaProfile")) ed.putString(PortalExtrasHelper.KEY_UA_PROFILE, root.optString("uaProfile", "mobile"));
        ed.putBoolean("pb_rule_open_wifi_lockdown", root.optBoolean("pbOpenWifi", true));
        ed.putBoolean("pb_rule_sensor_revoke", root.optBoolean("pbSensorRevoke", false));

        JSONArray blk = root.optJSONArray("customBlockDomains");
        if (blk != null) {
            Set<String> s = new java.util.HashSet<>();
            for (int i = 0; i < blk.length(); i++) s.add(blk.optString(i));
            ed.putStringSet("vpn_custom_block_domains", s);
        }
        JSONArray alw = root.optJSONArray("customAllowDomains");
        if (alw != null) {
            Set<String> s = new java.util.HashSet<>();
            for (int i = 0; i < alw.length(); i++) s.add(alw.optString(i));
            ed.putStringSet("vpn_custom_allow_domains", s);
        }
        ed.apply();
    }

    private static byte[] encryptEnvelope(byte[] plaintext, String passphrase) throws Exception {
        byte[] salt = new byte[SALT_LEN];
        RNG.nextBytes(salt);
        byte[] iv = new byte[IV_LEN];
        RNG.nextBytes(iv);
        SecretKey key = deriveKey(passphrase, salt);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(128, iv));
        byte[] ct = c.doFinal(plaintext);

        JSONObject env = new JSONObject();
        env.put("format", "msfvenome-zk-v1");
        env.put("kdf", "PBKDF2WithHmacSHA256");
        env.put("iter", ITERATIONS);
        env.put("salt", Base64.encodeToString(salt, Base64.NO_WRAP));
        env.put("iv", Base64.encodeToString(iv, Base64.NO_WRAP));
        env.put("data", Base64.encodeToString(ct, Base64.NO_WRAP));
        return env.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] decryptEnvelope(byte[] raw, String passphrase) throws Exception {
        JSONObject env = new JSONObject(new String(raw, StandardCharsets.UTF_8));
        if (!"msfvenome-zk-v1".equals(env.optString("format"))) {
            throw new IllegalArgumentException("Unsupported .msfbak format");
        }
        byte[] salt = Base64.decode(env.getString("salt"), Base64.DEFAULT);
        byte[] iv = Base64.decode(env.getString("iv"), Base64.DEFAULT);
        byte[] ct = Base64.decode(env.getString("data"), Base64.DEFAULT);
        SecretKey key = deriveKey(passphrase, salt);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, iv));
        return c.doFinal(ct);
    }

    private static SecretKey deriveKey(String passphrase, byte[] salt) throws Exception {
        SecretKeyFactory f = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
        KeySpec spec = new PBEKeySpec(passphrase.toCharArray(), salt, ITERATIONS, 256);
        byte[] raw = f.generateSecret(spec).getEncoded();
        return new SecretKeySpec(raw, "AES");
    }

    private static void promptPassphrase(
            Activity activity,
            boolean ar,
            boolean isExport,
            java.util.function.Consumer<String> onConfirmed
    ) {
        EditText et = new EditText(activity);
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        et.setHint(Strings.t(ar, "كلمة مرور التشفير (8 أحرف على الأقل)", "Encryption passphrase (min 6 chars)"));
        new AlertDialog.Builder(activity)
                .setTitle(isExport
                        ? Strings.t(ar, "تعيين كلمة مرور لملف .msfbak", "Set Backup Passphrase")
                        : Strings.t(ar, "أدخل كلمة مرور فك التشفير", "Enter Backup Passphrase"))
                .setView(et)
                .setPositiveButton(Strings.t(ar, "متابعة", "Continue"), (d, w) -> {
                    String p = et.getText().toString();
                    if (p.length() < 6) {
                        Toast.makeText(activity, Strings.t(ar, "أدخل كلمة مرور أطول (6+ أحرف)", "Use a stronger passphrase (6+ chars)"), Toast.LENGTH_SHORT).show();
                        return;
                    }
                    onConfirmed.accept(p);
                })
                .setNegativeButton(Strings.t(ar, "إلغاء", "Cancel"), null)
                .show();
    }
}
