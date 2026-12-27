package com.agy.devhub;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.security.SecureRandom;
import java.util.Locale;

/**
 * Sandbox Identity Generator & Isolated 1-Tap Container Signup Helper:
 * Generates throwaway persona (username + alias email + AES-256 stored SecureRandom password),
 * saves it into EncryptedVaultDialog, and autofills / launches in an isolated Container tab.
 */
public final class SandboxIdentityDialog {

    private static final String PREFS = "devhub_prefs";
    private static final String KEY_ALIAS_DOMAIN = "sandbox_alias_domain";
    private static final SecureRandom RNG = new SecureRandom();
    private static final String[] ADJ = {
            "silent", "cobalt", "obsidian", "nordic", "cipher", "velvet", "echo", "quantum", "slate", "arctic"
    };
    private static final String[] NOUN = {
            "raven", "falcon", "vector", "nexus", "shadow", "orbit", "beacon", "prism", "ghost", "drift"
    };

    public interface Callback {
        void onOpenIsolatedSignupTab(String url, String usernameOrEmail, String password);
    }

    private SandboxIdentityDialog() {
    }

    public static void show(Activity activity, String activeUrl, boolean ar, Callback cb) {
        SharedPreferences sp = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);

        final AlertDialog[] holder = new AlertDialog[1];
        String savedDomain = sp.getString(KEY_ALIAS_DOMAIN, "duck.com");
        String defaultHost = extractHost(activeUrl);

        LinearLayout card = UiKit.makeCard(activity, 13, 12);
        TextView h = new TextView(activity);
        h.setText(Strings.t(ar, "مولد الهوية الوهمية والتسجيل المعزول", "Burner Alias & Isolated Signup"));
        h.setTextColor(UiKit.ACCENT_PURPLE);
        h.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        h.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        h.setPadding(0, 0, 0, UiKit.dp(activity, 6));
        card.addView(h);

        EditText siteEt = makeBox(activity, Strings.t(ar, "موقع التسجيل (مثال reddit.com)", "Target Domain / Site (e.g. github.com)"));
        if (!defaultHost.isEmpty()) siteEt.setText(defaultHost);
        card.addView(siteEt);

        EditText aliasDomEt = makeBox(activity, "Alias domain (duck.com / mozmail.com / custom)");
        aliasDomEt.setText(savedDomain);
        LinearLayout.LayoutParams adLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        adLp.topMargin = UiKit.dp(activity, 6);
        card.addView(aliasDomEt, adLp);

        EditText userEt = makeBox(activity, "Username");
        LinearLayout.LayoutParams uLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        uLp.topMargin = UiKit.dp(activity, 6);
        card.addView(userEt, uLp);

        EditText emailEt = makeBox(activity, "Burner Email Alias");
        LinearLayout.LayoutParams eLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        eLp.topMargin = UiKit.dp(activity, 6);
        card.addView(emailEt, eLp);

        EditText passEt = makeBox(activity, "Random Strong Password");
        passEt.setTypeface(Typeface.MONOSPACE);
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        pLp.topMargin = UiKit.dp(activity, 6);
        card.addView(passEt, pLp);

        Runnable rollPersona = () -> {
            String dom = aliasDomEt.getText().toString().trim().toLowerCase(Locale.ROOT);
            if (dom.isEmpty()) dom = "duck.com";
            sp.edit().putString(KEY_ALIAS_DOMAIN, dom).apply();
            String adj = ADJ[RNG.nextInt(ADJ.length)];
            String noun = NOUN[RNG.nextInt(NOUN.length)];
            int num = 100 + RNG.nextInt(899);
            String uname = adj + "_" + noun + num;
            String email = adj + "." + noun + "." + Integer.toHexString(1000 + RNG.nextInt(60000)) + "@" + dom;
            String pw = EncryptedVaultDialog.generateStrongPassword(18, true, true, true);
            userEt.setText(uname);
            emailEt.setText(email);
            passEt.setText(pw);
        };
        rollPersona.run();

        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rLp.topMargin = UiKit.dp(activity, 10);

        TextView reRoll = UiKit.makePill(activity, Strings.t(ar, "هوية جديدة", "Re-Roll"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_MAIN, 11f, 9);
        reRoll.setGravity(Gravity.CENTER);
        reRoll.setOnClickListener(v -> rollPersona.run());
        LinearLayout.LayoutParams rrLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.9f);
        rrLp.setMarginEnd(UiKit.dp(activity, 5));
        row.addView(reRoll, rrLp);

        TextView saveAndFill = UiKit.makePill(activity, Strings.t(ar, "حفظ في الخزنة + تعبئة بالمتصفح", "Save AES-256 & Fill"),
                UiKit.ACCENT_GREEN, Color.TRANSPARENT, Color.WHITE, 11f, 9);
        saveAndFill.setGravity(Gravity.CENTER);
        saveAndFill.setOnClickListener(v -> {
            String site = siteEt.getText().toString().trim().toLowerCase(Locale.ROOT);
            if (site.isEmpty()) site = "sandbox.local";
            String email = emailEt.getText().toString().trim();
            String pw = passEt.getText().toString();
            String urlToStore = (!activeUrl.isEmpty() && activeUrl.contains(site)) ? activeUrl : ("https://" + site);
            EncryptedVaultDialog.saveOrUpdateLogin(activity, site, urlToStore, email, pw);

            ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("msf_alias", email));
                PrivacySecuritySuite.scheduleClipboardWipe(activity);
            }

            if (PortalPrivacyShield.hasActivePort() && !defaultHost.isEmpty() && defaultHost.equals(site)) {
                try {
                    JSONObject msg = new JSONObject();
                    msg.put("type", "autofill_login");
                    msg.put("username", email);
                    msg.put("password", pw);
                    PortalPrivacyShield.sendBridgeMessage(msg);
                } catch (Throwable ignored) {
                }
            }
            Toast.makeText(activity, Strings.t(ar,
                    "تم حفظ الهوية مشفرة ونسخ الإيميل المؤقت",
                    "Burner persona saved encrypted & email copied"), Toast.LENGTH_LONG).show();
            if (holder[0] != null) holder[0].dismiss();
        });
        row.addView(saveAndFill, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.8f));
        card.addView(row, rLp);

        TextView isoBtn = UiKit.makePill(activity, Strings.t(ar, "فتح تبويب معزول للتسجيل بهذا البروفايل", "Open in Isolated Container & Fill"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 11.5f, 9);
        isoBtn.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        iLp.topMargin = UiKit.dp(activity, 8);
        isoBtn.setOnClickListener(v -> {
            String site = siteEt.getText().toString().trim().toLowerCase(Locale.ROOT);
            if (site.isEmpty()) {
                Toast.makeText(activity, Strings.t(ar, "أدخل رابط أو دومين الموقع", "Enter target site"), Toast.LENGTH_SHORT).show();
                return;
            }
            String email = emailEt.getText().toString().trim();
            String pw = passEt.getText().toString();
            String targetUrl = (!activeUrl.isEmpty() && activeUrl.contains(site)) ? activeUrl : ("https://" + site);
            EncryptedVaultDialog.saveOrUpdateLogin(activity, site, targetUrl, email, pw);
            if (holder[0] != null) holder[0].dismiss();
            if (cb != null) cb.onOpenIsolatedSignupTab(targetUrl, email, pw);
        });
        card.addView(isoBtn, iLp);
        root.addView(card);

        holder[0] = UiKit.showStyledModal(
                activity,
                Strings.t(ar, "هويات العزل والتسجيل السريع (Sandbox ID)", "Sandbox Identity & Burner Signup"),
                Strings.t(ar, "إنشاء بريد مؤقت وكلمة مرور عشوائية في خزنة AES-256 وحاوية تصفح مستقلة",
                        "Disposable alias + SecureRandom password saved encrypted in isolated tab container"),
                root,
                Strings.t(ar, "إغلاق", "Close")
        );
        if (holder[0].getWindow() != null) {
            holder[0].getWindow().setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE);
            holder[0].getWindow().clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
        }
    }

    private static EditText makeBox(Context ctx, String hint) {
        EditText et = new EditText(ctx);
        et.setHint(hint);
        et.setSingleLine(true);
        et.setTextColor(UiKit.TEXT_MAIN);
        et.setHintTextColor(UiKit.TEXT_SUB);
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(UiKit.BG_CARD_ALT);
        bg.setCornerRadius(UiKit.dp(ctx, 9));
        bg.setStroke(UiKit.dp(ctx, 1), UiKit.BORDER);
        et.setBackground(bg);
        int p = UiKit.dp(ctx, 9);
        et.setPadding(p, p, p, p);
        return et;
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
