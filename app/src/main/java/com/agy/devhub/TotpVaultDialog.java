package com.agy.devhub;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Offline Encrypted TOTP / 2FA Authenticator Vault (RFC 6238 HMAC-SHA1).
 * Stored inside AndroidKeyStore AES-256-GCM via EncryptedCryptoBox.
 */
public final class TotpVaultDialog {

    private static final String FILE_NAME = "totp_vault_enc.dat";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private TotpVaultDialog() {
    }

    public static void show(Activity activity, boolean ar) {
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);

        final boolean[] alive = {true};
        final Runnable[] renderList = new Runnable[1];

        // Add New Secret Card
        LinearLayout addCard = UiKit.makeCard(activity, 13, 12);
        EditText labelEt = makeBox(activity, Strings.t(ar, "اسم الحساب (مثال: GitHub / Google)", "Account Label (e.g. GitHub)"));
        addCard.addView(labelEt);

        EditText secretEt = makeBox(activity, Strings.t(ar, "مفتاح Base32 السري (مثال: JBSWY3DPEHPK3PXP)", "Base32 Secret Key"));
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sLp.topMargin = UiKit.dp(activity, 6);
        addCard.addView(secretEt, sLp);

        TextView addBtn = UiKit.makePill(activity, Strings.t(ar, "+ حفظ مفتاح 2FA مشفّر", "+ Add Encrypted 2FA Key"),
                UiKit.ACCENT_GREEN, Color.TRANSPARENT, Color.BLACK, 11.5f, 9);
        addBtn.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        bLp.topMargin = UiKit.dp(activity, 8);
        addCard.addView(addBtn, bLp);
        root.addView(addCard);

        LinearLayout listBox = new LinearLayout(activity);
        listBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(listBox);

        addBtn.setOnClickListener(v -> {
            String lbl = labelEt.getText().toString().trim();
            String sec = secretEt.getText().toString().trim().replace(" ", "").toUpperCase(Locale.ROOT);
            if (lbl.isEmpty() || sec.length() < 8) {
                Toast.makeText(activity, Strings.t(ar, "أدخل اسماً ومفتاح Base32 صحيحاً", "Enter label & valid Base32 secret"), Toast.LENGTH_SHORT).show();
                return;
            }
            addEntry(activity, lbl, sec);
            labelEt.setText("");
            secretEt.setText("");
            renderList[0].run();
        });

        renderList[0] = () -> {
            listBox.removeAllViews();
            JSONArray arr = loadAll(activity);
            long step = (System.currentTimeMillis() / 1000L) / 30L;
            int left = (int) (30L - ((System.currentTimeMillis() / 1000L) % 30L));
            if (arr.length() == 0) {
                TextView em = new TextView(activity);
                em.setText(Strings.t(ar, "لا توجد رموز 2FA محفوظة بعد.", "No TOTP secrets saved yet."));
                em.setTextColor(UiKit.TEXT_SUB);
                em.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
                listBox.addView(em);
                return;
            }
            for (int i = 0; i < arr.length(); i++) {
                final int idx = i;
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String lbl = o.optString("label");
                String sec = o.optString("secret");
                String code = computeTotp(sec, step);

                LinearLayout card = UiKit.makeCard(activity, true);
                LinearLayout row = new LinearLayout(activity);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);

                LinearLayout col = new LinearLayout(activity);
                col.setOrientation(LinearLayout.VERTICAL);
                col.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

                TextView lt = new TextView(activity);
                lt.setText(lbl + "  (" + left + "s)");
                lt.setTextColor(UiKit.TEXT_SUB);
                lt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
                col.addView(lt);

                TextView ct = new TextView(activity);
                ct.setText(code.length() == 6 ? (code.substring(0, 3) + " " + code.substring(3)) : code);
                ct.setTextColor(left <= 5 ? UiKit.ACCENT_DANGER : UiKit.ACCENT_GREEN);
                ct.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f);
                ct.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
                col.addView(ct);
                row.addView(col);

                TextView del = UiKit.makePill(activity, Strings.t(ar, "حذف", "Del"),
                        UiKit.BG_CARD_ALT, UiKit.ACCENT_DANGER, UiKit.ACCENT_DANGER, 10.5f, 8);
                del.setOnClickListener(v -> {
                    deleteAt(activity, idx);
                    renderList[0].run();
                });
                row.addView(del);
                card.addView(row);

                card.setOnClickListener(v -> {
                    ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) {
                        cm.setPrimaryClip(ClipData.newPlainText("msf_totp", code));
                        Toast.makeText(activity, Strings.t(ar, "تم نسخ رمز 2FA: ", "Copied 2FA code: ") + code, Toast.LENGTH_SHORT).show();
                    }
                });
                listBox.addView(card);
            }
        };

        renderList[0].run();
        Runnable tick = new Runnable() {
            @Override
            public void run() {
                if (!alive[0]) return;
                renderList[0].run();
                MAIN.postDelayed(this, 1000L);
            }
        };
        MAIN.postDelayed(tick, 1000L);

        android.app.AlertDialog d = UiKit.showStyledModal(
                activity,
                Strings.t(ar, "خزنة رموز التحقق 2FA / TOTP", "Encrypted TOTP / 2FA Vault"),
                Strings.t(ar, "مشفّرة محلياً بـ AndroidKeyStore AES-256-GCM (بدون إنترنت)", "Offline RFC 6238 authenticator stored in AES-256-GCM"),
                root,
                Strings.t(ar, "إغلاق", "Close")
        );
        d.setOnDismissListener(x -> alive[0] = false);
    }

    private static String computeTotp(String base32Secret, long timeStep) {
        try {
            byte[] key = base32Decode(base32Secret);
            byte[] data = ByteBuffer.allocate(8).putLong(timeStep).array();
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(key, "HmacSHA1"));
            byte[] h = mac.doFinal(data);
            int offset = h[h.length - 1] & 0x0F;
            int bin = ((h[offset] & 0x7F) << 24)
                    | ((h[offset + 1] & 0xFF) << 16)
                    | ((h[offset + 2] & 0xFF) << 8)
                    | (h[offset + 3] & 0xFF);
            int otp = bin % 1_000_000;
            return String.format(Locale.US, "%06d", otp);
        } catch (Throwable ignored) {
            return "ERRKEY";
        }
    }

    private static byte[] base32Decode(String s) {
        String alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        int buffer = 0, bitsLeft = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '=') break;
            int val = alphabet.indexOf(c);
            if (val < 0) continue;
            buffer = (buffer << 5) | val;
            bitsLeft += 5;
            if (bitsLeft >= 8) {
                bos.write((buffer >> (bitsLeft - 8)) & 0xFF);
                bitsLeft -= 8;
            }
        }
        return bos.toByteArray();
    }

    private static JSONArray loadAll(Context ctx) {
        File f = new File(ctx.getFilesDir(), FILE_NAME);
        if (!f.exists()) return new JSONArray();
        try (FileInputStream fis = new FileInputStream(f);
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = fis.read(buf)) != -1) bos.write(buf, 0, n);
            return new JSONArray(EncryptedCryptoBox.decrypt(new String(bos.toByteArray(), StandardCharsets.UTF_8)));
        } catch (Throwable ignored) {
            return new JSONArray();
        }
    }

    private static void saveAll(Context ctx, JSONArray arr) {
        try {
            String enc = EncryptedCryptoBox.encrypt(arr.toString());
            try (FileOutputStream fos = new FileOutputStream(new File(ctx.getFilesDir(), FILE_NAME))) {
                fos.write(enc.getBytes(StandardCharsets.UTF_8));
            }
        } catch (Throwable ignored) {
        }
    }

    private static void addEntry(Context ctx, String label, String secret) {
        try {
            JSONArray arr = loadAll(ctx);
            JSONObject o = new JSONObject();
            o.put("label", label);
            o.put("secret", secret);
            arr.put(o);
            saveAll(ctx, arr);
        } catch (Throwable ignored) {
        }
    }

    private static void deleteAt(Context ctx, int idx) {
        JSONArray arr = loadAll(ctx);
        JSONArray next = new JSONArray();
        for (int i = 0; i < arr.length(); i++) {
            if (i != idx) next.put(arr.opt(i));
        }
        saveAll(ctx, next);
    }

    private static EditText makeBox(Activity a, String hint) {
        EditText et = new EditText(a);
        et.setHint(hint);
        et.setSingleLine(true);
        et.setTextColor(UiKit.TEXT_MAIN);
        et.setHintTextColor(UiKit.TEXT_SUB);
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(UiKit.BG_CARD_ALT);
        bg.setCornerRadius(UiKit.dp(a, 9));
        bg.setStroke(UiKit.dp(a, 1), UiKit.BORDER);
        et.setBackground(bg);
        int p = UiKit.dp(a, 9);
        et.setPadding(p, p, p, p);
        return et;
    }
}
