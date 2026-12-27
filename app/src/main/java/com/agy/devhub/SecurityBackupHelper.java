package com.agy.devhub;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.biometrics.BiometricManager;
import android.hardware.biometrics.BiometricPrompt;
import android.net.Uri;
import android.os.Build;
import android.os.CancellationSignal;
import android.text.InputType;
import android.util.Base64;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Handles Feature #8 (In-app PIN + System Biometric/Device Credential Lock)
 * and Feature #9 (Full JSON Backup & Restore of prefs, bookmarks, favorite settings, and HTML files).
 */
public final class SecurityBackupHelper {

    private static final String PREF_SEC = "devhub_security";
    private static final String KEY_LOCK_ENABLED = "lock_enabled";
    private static final String KEY_PIN_HASH = "pin_sha256";
    private static final String KEY_DECOY_HASH = "decoy_pin_sha256";
    private static final String KEY_PREF_BIO = "prefer_device_credential";

    private SecurityBackupHelper() {
    }

    // ==================== Feature #8: App Lock ====================

    public static boolean isLockEnabled(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(PREF_SEC, Context.MODE_PRIVATE);
        return sp.getBoolean(KEY_LOCK_ENABLED, false)
                && (hasPin(ctx) || sp.getBoolean(KEY_PREF_BIO, false));
    }

    public static boolean hasPin(Context ctx) {
        String h = ctx.getSharedPreferences(PREF_SEC, Context.MODE_PRIVATE).getString(KEY_PIN_HASH, "");
        return h != null && !h.isEmpty();
    }

    public static void setPinLock(Context ctx, String pin, boolean allowDeviceCred) {
        ctx.getSharedPreferences(PREF_SEC, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_LOCK_ENABLED, true)
                .putString(KEY_PIN_HASH, sha256(pin))
                .putBoolean(KEY_PREF_BIO, allowDeviceCred)
                .apply();
    }

    public static void enableDeviceCredOnlyLock(Context ctx) {
        ctx.getSharedPreferences(PREF_SEC, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_LOCK_ENABLED, true)
                .putBoolean(KEY_PREF_BIO, true)
                .apply();
    }

    public static void disableLock(Context ctx) {
        ctx.getSharedPreferences(PREF_SEC, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_LOCK_ENABLED, false)
                .apply();
    }

    public static boolean verifyPin(Context ctx, String rawPin) {
        String saved = ctx.getSharedPreferences(PREF_SEC, Context.MODE_PRIVATE).getString(KEY_PIN_HASH, "");
        return !saved.isEmpty() && saved.equals(sha256(rawPin));
    }

    public static void setDecoyPin(Context ctx, String pin) {
        ctx.getSharedPreferences(PREF_SEC, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_DECOY_HASH, sha256(pin))
                .apply();
    }

    public static boolean verifyDecoyPin(Context ctx, String rawPin) {
        String saved = ctx.getSharedPreferences(PREF_SEC, Context.MODE_PRIVATE).getString(KEY_DECOY_HASH, "");
        return !saved.isEmpty() && saved.equals(sha256(rawPin));
    }

    public static void performEmergencyPanicWipe(Context ctx) {
        ctx.getSharedPreferences("devhub_prefs", Context.MODE_PRIVATE)
                .edit()
                .remove(PortalExtrasHelper.KEY_BOOKMARKS)
                .remove(PortalExtrasHelper.KEY_AUTOSCRIPTS)
                .remove(PortalExtrasHelper.KEY_DOWNLOADS_LOG)
                .remove("saved_open_tabs_v1")
                .apply();
        LivePermissionMonitorEngine.get(ctx).clearTimeline();
        PrivacySecuritySuite.wipeClipboardNow(ctx, false);
        CookieVaultHelper.wipeAllLockedSessions(ctx);
        EncryptedVaultDialog.wipeAllEncryptedSecrets(ctx);
        VirusTotalHelper.clearApiKey(ctx);
    }

    public static LinearLayout buildEntrySplashOverlay(Activity activity, boolean ar) {
        LinearLayout overlay = new LinearLayout(activity);
        overlay.setOrientation(LinearLayout.VERTICAL);
        overlay.setGravity(Gravity.CENTER);
        overlay.setBackgroundColor(UiKit.BG_CANVAS);
        overlay.setClickable(true);

        ImageView avatar = new ImageView(activity);
        Bitmap custom = AppBrandingManager.loadCustomAvatar(activity);
        if (custom != null) avatar.setImageBitmap(custom);
        else avatar.setImageResource(R.drawable.ic_app_photo);
        avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);
        GradientDrawable avBg = new GradientDrawable();
        avBg.setColor(UiKit.BG_CARD);
        avBg.setCornerRadius(UiKit.dp(activity, 24));
        avBg.setStroke(UiKit.dp(activity, 2), UiKit.ACCENT_BLUE);
        avatar.setBackground(avBg);
        avatar.setClipToOutline(true);
        LinearLayout.LayoutParams avLp = new LinearLayout.LayoutParams(UiKit.dp(activity, 84), UiKit.dp(activity, 84));
        avLp.bottomMargin = UiKit.dp(activity, 16);
        overlay.addView(avatar, avLp);

        TextView title = new TextView(activity);
        title.setText(AppBrandingManager.getDisplayName(activity));
        title.setTextColor(UiKit.TEXT_MAIN);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        title.setLetterSpacing(0.08f);
        overlay.addView(title);

        TextView sub = new TextView(activity);
        sub.setText(Strings.t(ar, "وحدة الأمان والتحكم بالنظام", "STEALTH PRIVACY & SYSTEM CONSOLE"));
        sub.setTextColor(UiKit.TEXT_SUB);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        sub.setTypeface(Typeface.MONOSPACE);
        sub.setPadding(0, UiKit.dp(activity, 6), 0, 0);
        overlay.addView(sub);

        avatar.setScaleX(0.88f);
        avatar.setScaleY(0.88f);
        avatar.setAlpha(0f);
        avatar.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(240).start();
        return overlay;
    }

    public static boolean isDeviceSecure(Context ctx) {
        KeyguardManager km = (KeyguardManager) ctx.getSystemService(Context.KEYGUARD_SERVICE);
        return km != null && km.isDeviceSecure();
    }

    @SuppressWarnings("deprecation")
    public static boolean launchDeviceUnlockPrompt(
            Activity activity, int requestCode, boolean ar, Runnable onSuccess
    ) {
        if (Build.VERSION.SDK_INT >= 28) {
            try {
                BiometricPrompt.Builder builder = new BiometricPrompt.Builder(activity)
                        .setTitle(AppBrandingManager.getDisplayName(activity))
                        .setSubtitle(Strings.t(ar, "تأكيد البصمة أو قفل الهاتف", "Authenticate with Biometrics or Device Lock"));
                if (Build.VERSION.SDK_INT >= 30) {
                    builder.setAllowedAuthenticators(
                            BiometricManager.Authenticators.BIOMETRIC_WEAK
                                    | BiometricManager.Authenticators.DEVICE_CREDENTIAL);
                } else {
                    builder.setNegativeButton(Strings.t(ar, "إلغاء", "Cancel"), activity.getMainExecutor(), (d, w) -> {});
                }
                BiometricPrompt prompt = builder.build();
                prompt.authenticate(new CancellationSignal(), activity.getMainExecutor(),
                        new BiometricPrompt.AuthenticationCallback() {
                            @Override
                            public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result) {
                                activity.runOnUiThread(() -> {
                                    if (onSuccess != null) onSuccess.run();
                                });
                            }

                            @Override
                            public void onAuthenticationError(int errorCode, CharSequence errString) {
                                if (Build.VERSION.SDK_INT < 30 && errorCode != BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED) {
                                    launchLegacyKeyguard(activity, requestCode, ar);
                                }
                            }
                        });
                return true;
            } catch (Throwable ignored) {
            }
        }
        return launchLegacyKeyguard(activity, requestCode, ar);
    }

    @SuppressWarnings("deprecation")
    private static boolean launchLegacyKeyguard(Activity activity, int requestCode, boolean ar) {
        KeyguardManager km = (KeyguardManager) activity.getSystemService(Context.KEYGUARD_SERVICE);
        if (km == null || !km.isDeviceSecure()) return false;
        Intent intent = km.createConfirmDeviceCredentialIntent(
                AppBrandingManager.getDisplayName(activity),
                Strings.t(ar, "تأكيد الهوية لفتح MSFVENOME", "Verify identity to unlock MSFVENOME"));
        if (intent != null) {
            activity.startActivityForResult(intent, requestCode);
            return true;
        }
        return false;
    }

    public static LinearLayout buildLockScreenOverlay(
            Activity activity,
            boolean ar,
            int reqCodeDeviceUnlock,
            Runnable onUnlocked
    ) {
        LinearLayout overlay = new LinearLayout(activity);
        overlay.setOrientation(LinearLayout.VERTICAL);
        overlay.setGravity(Gravity.CENTER);
        overlay.setBackgroundColor(UiKit.BG_CANVAS);
        int p = UiKit.dp(activity, 28);
        overlay.setPadding(p, p, p, p);
        overlay.setClickable(true);
        overlay.setFocusable(true);

        ImageView avatar = new ImageView(activity);
        Bitmap custom = AppBrandingManager.loadCustomAvatar(activity);
        if (custom != null) avatar.setImageBitmap(custom);
        else avatar.setImageResource(R.drawable.ic_app_photo);
        avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);
        GradientDrawable avBg = new GradientDrawable();
        avBg.setColor(UiKit.BG_CARD);
        avBg.setCornerRadius(UiKit.dp(activity, 24));
        avBg.setStroke(UiKit.dp(activity, 2), UiKit.ACCENT_BLUE);
        avatar.setBackground(avBg);
        avatar.setClipToOutline(true);
        LinearLayout.LayoutParams avLp = new LinearLayout.LayoutParams(UiKit.dp(activity, 88), UiKit.dp(activity, 88));
        avLp.bottomMargin = UiKit.dp(activity, 14);
        overlay.addView(avatar, avLp);

        TextView title = new TextView(activity);
        title.setText(AppBrandingManager.getDisplayName(activity));
        title.setTextColor(UiKit.TEXT_MAIN);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        title.setGravity(Gravity.CENTER);
        overlay.addView(title);

        TextView sub = new TextView(activity);
        sub.setText(Strings.t(ar, "الوصول مقفل — أدخل الرمز السري أو أكد البصمة", "Vault Locked — Enter PIN or Biometrics"));
        sub.setTextColor(UiKit.TEXT_SUB);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, UiKit.dp(activity, 4), 0, UiKit.dp(activity, 18));
        overlay.addView(sub);

        if (hasPin(activity)) {
            EditText pinInput = new EditText(activity);
            pinInput.setHint(Strings.t(ar, "أدخل الرمز السري", "Enter PIN"));
            pinInput.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
            pinInput.setSingleLine(true);
            pinInput.setGravity(Gravity.CENTER);
            pinInput.setTextColor(UiKit.TEXT_MAIN);
            pinInput.setHintTextColor(UiKit.TEXT_SUB);
            pinInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
            GradientDrawable pb = new GradientDrawable();
            pb.setColor(UiKit.BG_CARD);
            pb.setCornerRadius(UiKit.dp(activity, 14));
            pb.setStroke(UiKit.dp(activity, 1), UiKit.BORDER);
            pinInput.setBackground(pb);
            pinInput.setPadding(UiKit.dp(activity, 16), UiKit.dp(activity, 12), UiKit.dp(activity, 16), UiKit.dp(activity, 12));
            LinearLayout.LayoutParams piLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            piLp.bottomMargin = UiKit.dp(activity, 10);
            overlay.addView(pinInput, piLp);

            TextView unlockBtn = UiKit.makePill(activity,
                    Strings.t(ar, "فتح بالرمز السري", "Unlock with PIN"),
                    UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 14f, 12);
            LinearLayout.LayoutParams uLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            uLp.bottomMargin = UiKit.dp(activity, 10);
            unlockBtn.setLayoutParams(uLp);
            unlockBtn.setOnClickListener(v -> {
                String val = pinInput.getText() != null ? pinInput.getText().toString().trim() : "";
                if (verifyDecoyPin(activity, val)) {
                    pinInput.setText("");
                    performEmergencyPanicWipe(activity);
                    if (onUnlocked != null) onUnlocked.run();
                } else if (verifyPin(activity, val)) {
                    pinInput.setText("");
                    if (onUnlocked != null) onUnlocked.run();
                } else {
                    Toast.makeText(activity, Strings.t(ar, "رمز خاطئ", "Invalid PIN"), Toast.LENGTH_SHORT).show();
                }
            });
            overlay.addView(unlockBtn);
        }

        SharedPreferences sp = activity.getSharedPreferences(PREF_SEC, Context.MODE_PRIVATE);
        if (sp.getBoolean(KEY_PREF_BIO, true) && isDeviceSecure(activity)) {
            TextView bioBtn = UiKit.makePill(activity,
                    Strings.t(ar, "فتح بالبصمة / قفل الهاتف", "Unlock with Biometrics"),
                    UiKit.BG_CARD, UiKit.ACCENT_GREEN, UiKit.ACCENT_GREEN, 13.5f, 12);
            bioBtn.setLayoutParams(new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            bioBtn.setOnClickListener(v -> launchDeviceUnlockPrompt(activity, reqCodeDeviceUnlock, ar, onUnlocked));
            overlay.addView(bioBtn);
            overlay.postDelayed(() -> launchDeviceUnlockPrompt(activity, reqCodeDeviceUnlock, ar, onUnlocked), 220L);
        }

        return overlay;
    }

    public static void showLockSetupDialog(Activity activity, boolean ar) {
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);
        final AlertDialog[] holder = new AlertDialog[1];

        boolean enabled = isLockEnabled(activity);
        TextView state = new TextView(activity);
        state.setTextColor(enabled ? UiKit.ACCENT_GREEN : UiKit.TEXT_SUB);
        state.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        state.setText(enabled
                ? Strings.t(ar, "قفل التطبيق مفعّل حالياً", "App Lock is currently ENABLED")
                : Strings.t(ar, "قفل التطبيق غير مفعّل", "App Lock is currently OFF"));
        state.setPadding(0, 0, 0, UiKit.dp(activity, 10));
        body.addView(state);

        EditText pinInput = new EditText(activity);
        pinInput.setHint(Strings.t(ar, "رمز PIN جديد (4 أرقام على الأقل)", "New PIN (4+ digits)"));
        pinInput.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        pinInput.setSingleLine(true);
        pinInput.setTextColor(UiKit.TEXT_MAIN);
        pinInput.setHintTextColor(UiKit.TEXT_SUB);
        GradientDrawable pb = new GradientDrawable();
        pb.setColor(UiKit.BG_CARD_ALT);
        pb.setCornerRadius(UiKit.dp(activity, 12));
        pb.setStroke(UiKit.dp(activity, 1), UiKit.BORDER);
        pinInput.setBackground(pb);
        int p = UiKit.dp(activity, 11);
        pinInput.setPadding(p, p, p, p);
        body.addView(pinInput);

        TextView savePinBtn = UiKit.makePill(activity,
                Strings.t(ar, "تفعيل القفل بهذا الرمز (+ البصمة)", "Enable Lock with PIN (+ Biometrics)"),
                UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 12.5f, 10);
        LinearLayout.LayoutParams spLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        spLp.topMargin = UiKit.dp(activity, 10);
        savePinBtn.setLayoutParams(spLp);
        savePinBtn.setOnClickListener(v -> {
            String pin = pinInput.getText() != null ? pinInput.getText().toString().trim() : "";
            if (pin.length() < 4) {
                Toast.makeText(activity, Strings.t(ar, "أدخل 4 أرقام على الأقل", "Enter at least 4 digits"), Toast.LENGTH_SHORT).show();
                return;
            }
            setPinLock(activity, pin, true);
            Toast.makeText(activity, Strings.t(ar, "تم تفعيل قفل التطبيق", "App Lock enabled"), Toast.LENGTH_SHORT).show();
            if (holder[0] != null) holder[0].dismiss();
        });
        body.addView(savePinBtn);

        EditText decoyInput = new EditText(activity);
        decoyInput.setHint(Strings.t(ar, "رمز تمويه/طوارئ لمسح السجلات (اختياري)", "Decoy Panic Wipe PIN (optional)"));
        decoyInput.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        decoyInput.setSingleLine(true);
        decoyInput.setTextColor(UiKit.TEXT_MAIN);
        decoyInput.setHintTextColor(UiKit.TEXT_SUB);
        decoyInput.setBackground(pb);
        decoyInput.setPadding(p, p, p, p);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = UiKit.dp(activity, 10);
        body.addView(decoyInput, dlp);

        TextView saveDecoyBtn = UiKit.makePill(activity,
                Strings.t(ar, "حفظ رمز الطوارئ (Emergency Wipe PIN)", "Save Decoy Wipe PIN"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_MAIN, 12f, 10);
        LinearLayout.LayoutParams sdLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sdLp.topMargin = UiKit.dp(activity, 6);
        saveDecoyBtn.setLayoutParams(sdLp);
        saveDecoyBtn.setOnClickListener(v -> {
            String dp = decoyInput.getText() != null ? decoyInput.getText().toString().trim() : "";
            if (dp.length() < 4) {
                Toast.makeText(activity, Strings.t(ar, "أدخل 4 أرقام على الأقل", "Enter at least 4 digits"), Toast.LENGTH_SHORT).show();
                return;
            }
            setDecoyPin(activity, dp);
            Toast.makeText(activity, Strings.t(ar, "تم حفظ رمز الطوارئ", "Decoy Panic PIN saved"), Toast.LENGTH_SHORT).show();
        });
        body.addView(saveDecoyBtn);

        if (isDeviceSecure(activity)) {
            TextView bioOnlyBtn = UiKit.makePill(activity,
                    Strings.t(ar, "تفعيل ببصمة/قفل الهاتف فقط", "Enable Device Biometric/Lock Only"),
                    UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.ACCENT_GREEN, 12.5f, 10);
            LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            bLp.topMargin = UiKit.dp(activity, 8);
            bioOnlyBtn.setLayoutParams(bLp);
            bioOnlyBtn.setOnClickListener(v -> {
                enableDeviceCredOnlyLock(activity);
                Toast.makeText(activity, Strings.t(ar, "تم التفعيل بقفل الهاتف/البصمة", "Biometric/Device Lock enabled"), Toast.LENGTH_SHORT).show();
                if (holder[0] != null) holder[0].dismiss();
            });
            body.addView(bioOnlyBtn);
        }

        if (enabled) {
            TextView offBtn = UiKit.makePill(activity,
                    Strings.t(ar, "إيقاف قفل التطبيق", "Disable App Lock"),
                    UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.ACCENT_DANGER, 12.5f, 10);
            LinearLayout.LayoutParams oLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            oLp.topMargin = UiKit.dp(activity, 8);
            offBtn.setLayoutParams(oLp);
            offBtn.setOnClickListener(v -> {
                disableLock(activity);
                Toast.makeText(activity, Strings.t(ar, "تم إيقاف قفل التطبيق", "App Lock disabled"), Toast.LENGTH_SHORT).show();
                if (holder[0] != null) holder[0].dismiss();
            });
            body.addView(offBtn);
        }

        holder[0] = UiKit.showStyledModal(
                activity,
                Strings.t(ar, "قفل التطبيق والأمان", "App Security & Lock"),
                Strings.t(ar, "حماية الأدوات والبوابة برمز سري أو بصمة الهاتف", "Protect tools & portal with PIN or device lock"),
                body,
                Strings.t(ar, "إغلاق", "Close")
        );
        if (holder[0].getWindow() != null) {
            holder[0].getWindow().clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
        }
    }

    // ==================== Feature #9: Full Backup & Restore ====================

    public static String buildBackupJson(Context ctx) throws Exception {
        JSONObject root = new JSONObject();
        root.put("app", "MSFVENOME");
        root.put("version", "3.2");
        root.put("exportedAt", System.currentTimeMillis());

        SharedPreferences mainPrefs = ctx.getSharedPreferences("devhub_prefs", Context.MODE_PRIVATE);
        JSONObject pObj = new JSONObject();
        pObj.put("lang_ar", mainPrefs.getBoolean("lang_ar", true));
        pObj.put("private_links", mainPrefs.getBoolean("private_links", true));
        pObj.put("open_external_browser", mainPrefs.getBoolean("open_external_browser", false));
        pObj.put("external_browser_pkg", mainPrefs.getString("external_browser_pkg", ""));
        pObj.put("quick_tile_dns_host", mainPrefs.getString(DnsQuickTileService.KEY_TILE_HOST, DnsQuickTileService.DEFAULT_TILE_HOST));
        pObj.put("portal_bookmarks_json", mainPrefs.getString(PortalExtrasHelper.KEY_BOOKMARKS, "[]"));
        pObj.put("desktop_ua", mainPrefs.getBoolean("portal_desktop_ua", false));
        pObj.put("etp_strict", mainPrefs.getBoolean("portal_etp_strict", true));
        Set<String> favs = mainPrefs.getStringSet("favorite_setting_keys", Collections.emptySet());
        pObj.put("favorite_setting_keys", new JSONArray(favs));
        root.put("prefs", pObj);

        JSONObject brand = new JSONObject();
        brand.put("displayName", AppBrandingManager.getDisplayName(ctx));
        brand.put("activeAlias", AppBrandingManager.getActiveAlias(ctx));
        root.put("branding", brand);

        JSONArray filesArr = new JSONArray();
        List<LocalPortalServer.CustomHtmlEntry> customList = LocalPortalServer.listCustomHtml(ctx);
        for (LocalPortalServer.CustomHtmlEntry e : customList) {
            byte[] data = LocalPortalServer.readCustomHtmlBytes(ctx, e.id);
            if (data != null) {
                JSONObject f = new JSONObject();
                f.put("name", e.name);
                f.put("base64", Base64.encodeToString(data, Base64.NO_WRAP));
                filesArr.put(f);
            }
        }
        root.put("customHtmlFiles", filesArr);
        return root.toString(2);
    }

    public static int restoreBackupJson(Context ctx, String jsonStr) throws Exception {
        JSONObject root = new JSONObject(jsonStr);
        JSONObject pObj = root.optJSONObject("prefs");
        SharedPreferences.Editor ed = ctx.getSharedPreferences("devhub_prefs", Context.MODE_PRIVATE).edit();
        if (pObj != null) {
            if (pObj.has("lang_ar")) ed.putBoolean("lang_ar", pObj.optBoolean("lang_ar", true));
            if (pObj.has("private_links")) ed.putBoolean("private_links", pObj.optBoolean("private_links", true));
            if (pObj.has("open_external_browser")) ed.putBoolean("open_external_browser", pObj.optBoolean("open_external_browser", false));
            if (pObj.has("external_browser_pkg")) ed.putString("external_browser_pkg", pObj.optString("external_browser_pkg", ""));
            if (pObj.has("quick_tile_dns_host")) ed.putString(DnsQuickTileService.KEY_TILE_HOST, pObj.optString("quick_tile_dns_host", DnsQuickTileService.DEFAULT_TILE_HOST));
            if (pObj.has("portal_bookmarks_json")) ed.putString(PortalExtrasHelper.KEY_BOOKMARKS, pObj.optString("portal_bookmarks_json", "[]"));
            if (pObj.has("desktop_ua")) ed.putBoolean("portal_desktop_ua", pObj.optBoolean("desktop_ua", false));
            if (pObj.has("etp_strict")) ed.putBoolean("portal_etp_strict", pObj.optBoolean("etp_strict", true));
            JSONArray favArr = pObj.optJSONArray("favorite_setting_keys");
            if (favArr != null) {
                Set<String> s = new HashSet<>();
                for (int i = 0; i < favArr.length(); i++) {
                    String item = favArr.optString(i, "");
                    if (!item.isEmpty()) s.add(item);
                }
                ed.putStringSet("favorite_setting_keys", s);
            }
        }
        ed.apply();

        JSONObject brand = root.optJSONObject("branding");
        if (brand != null) {
            String dn = brand.optString("displayName", "");
            if (!dn.isEmpty()) AppBrandingManager.setDisplayName(ctx, dn);
        }

        int restoredFiles = 0;
        JSONArray filesArr = root.optJSONArray("customHtmlFiles");
        if (filesArr != null) {
            for (int i = 0; i < filesArr.length(); i++) {
                JSONObject f = filesArr.optJSONObject(i);
                if (f == null) continue;
                String name = f.optString("name", "restored.html");
                String b64 = f.optString("base64", "");
                if (!b64.isEmpty()) {
                    byte[] raw = Base64.decode(b64, Base64.DEFAULT);
                    LocalPortalServer.importCustomHtmlBytes(ctx, name, raw);
                    restoredFiles++;
                }
            }
        }
        return restoredFiles;
    }

    public static void writeBackupToUri(Context ctx, Uri uri) throws Exception {
        String json = buildBackupJson(ctx);
        try (OutputStream os = ctx.getContentResolver().openOutputStream(uri)) {
            if (os == null) throw new Exception("Cannot open destination URI");
            os.write(json.getBytes(StandardCharsets.UTF_8));
        }
    }

    public static int restoreBackupFromUri(Context ctx, Uri uri) throws Exception {
        StringBuilder sb = new StringBuilder();
        try (InputStream is = ctx.getContentResolver().openInputStream(uri);
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            if (is == null) throw new Exception("Cannot open backup file");
            byte[] buf = new byte[8192];
            int r;
            while ((r = is.read(buf)) != -1) {
                bos.write(buf, 0, r);
            }
            sb.append(bos.toString(StandardCharsets.UTF_8.name()));
        }
        return restoreBackupJson(ctx, sb.toString());
    }

    private static String sha256(String input) {
        if (input == null) return "";
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(("msfvenome_salt:" + input).getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (byte b : hash) {
                String h = Integer.toHexString(0xff & b);
                if (h.length() == 1) hex.append('0');
                hex.append(h);
            }
            return hex.toString();
        } catch (Throwable t) {
            return input;
        }
    }
}
