package com.agy.devhub;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * Manages the app's visible branding (default MSFVENOME + Cat icon),
 * user-uploaded custom photo & custom name (persisted across restarts),
 * Home Screen launcher alias switching (<activity-alias>), and custom pinned shortcuts.
 */
public final class AppBrandingManager {

    private static final String PREFS = "devhub_branding";
    private static final String KEY_CUSTOM_NAME = "custom_app_name";
    private static final String KEY_ACTIVE_ALIAS = "active_launcher_alias";
    private static final String KEY_V32_PHOTO_MIGRATED = "migrated_v32_photo";
    private static final String AVATAR_FILE = "custom_avatar.png";
    public static final String DEFAULT_NAME = "MSFVENOME";

    public static final String[][] PRESET_ALIASES = {
            {"AliasCat", "MSFVENOME (الصورة الرئيسية)", "MSFVENOME (Main Icon)"},
            {"AliasNotes", "Notes (ملاحظات)", "Notes"},
            {"AliasSystem", "Device Info (معلومات النظام)", "Device Info"},
            {"AliasBrowser", "Fast Web (متصفح سريع)", "Fast Web"},
            {"AliasTerminal", "Dev Console (طرفية)", "Dev Console"}
    };

    private AppBrandingManager() {
    }

    public static String getDisplayName(Context ctx) {
        String name = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_CUSTOM_NAME, DEFAULT_NAME);
        return (name == null || name.trim().isEmpty()) ? DEFAULT_NAME : name.trim();
    }

    public static void setDisplayName(Context ctx, String name) {
        String clean = (name == null || name.trim().isEmpty()) ? DEFAULT_NAME : name.trim();
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_CUSTOM_NAME, clean)
                .apply();
    }

    public static String getActiveAlias(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_ACTIVE_ALIAS, "AliasCat");
    }

    public static void switchLauncherAlias(Context ctx, String targetAlias) {
        PackageManager pm = ctx.getPackageManager();
        String pkg = ctx.getPackageName();

        // Enable target first so the package never has zero enabled launcher activities
        ComponentName targetComp = new ComponentName(pkg, pkg + "." + targetAlias);
        pm.setComponentEnabledSetting(
                targetComp,
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP
        );

        for (String[] preset : PRESET_ALIASES) {
            String alias = preset[0];
            if (!alias.equals(targetAlias)) {
                ComponentName other = new ComponentName(pkg, pkg + "." + alias);
                pm.setComponentEnabledSetting(
                        other,
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                        PackageManager.DONT_KILL_APP
                );
            }
        }

        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_ACTIVE_ALIAS, targetAlias)
                .apply();
    }

    public static Bitmap saveCustomAvatar(Context ctx, Uri uri) throws IOException {
        Bitmap decoded;
        try (InputStream is = ctx.getContentResolver().openInputStream(uri)) {
            if (is == null) throw new IOException("Cannot read image");
            decoded = BitmapFactory.decodeStream(is);
        }
        if (decoded == null) {
            throw new IOException("Unsupported image format");
        }

        int maxDim = 256;
        int w = decoded.getWidth();
        int h = decoded.getHeight();
        float scale = Math.min((float) maxDim / Math.max(1, w), (float) maxDim / Math.max(1, h));
        Bitmap finalBmp = decoded;
        if (scale < 1f) {
            finalBmp = Bitmap.createScaledBitmap(
                    decoded,
                    Math.max(1, Math.round(w * scale)),
                    Math.max(1, Math.round(h * scale)),
                    true
            );
            if (finalBmp != decoded) decoded.recycle();
        }

        File out = new File(ctx.getFilesDir(), AVATAR_FILE);
        try (FileOutputStream fos = new FileOutputStream(out)) {
            finalBmp.compress(Bitmap.CompressFormat.PNG, 95, fos);
        }
        return finalBmp;
    }

    public static void ensureV32DefaultIcon(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (!sp.getBoolean(KEY_V32_PHOTO_MIGRATED, false)) {
            clearCustomAvatar(ctx);
            switchLauncherAlias(ctx, "AliasCat");
            sp.edit().putBoolean(KEY_V32_PHOTO_MIGRATED, true).apply();
        }
    }

    public static Bitmap loadCustomAvatar(Context ctx) {
        File f = new File(ctx.getFilesDir(), AVATAR_FILE);
        if (!f.exists()) return null;
        try {
            return BitmapFactory.decodeFile(f.getAbsolutePath());
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static void clearCustomAvatar(Context ctx) {
        File f = new File(ctx.getFilesDir(), AVATAR_FILE);
        if (f.exists()) {
            //noinspection ResultOfMethodCallIgnored
            f.delete();
        }
    }

    public static boolean pinCustomShortcut(Context ctx, String label, Bitmap customAvatar) {
        ShortcutManager sm = ctx.getSystemService(ShortcutManager.class);
        if (sm == null || !sm.isRequestPinShortcutSupported()) {
            return false;
        }
        Bitmap iconBmp = customAvatar != null ? customAvatar : renderDefaultCatBitmap(ctx);
        Intent launchIntent = new Intent(ctx, MainActivity.class);
        launchIntent.setAction(Intent.ACTION_MAIN);

        ShortcutInfo info = new ShortcutInfo.Builder(ctx, "custom_" + System.currentTimeMillis())
                .setShortLabel(label != null && !label.trim().isEmpty() ? label.trim() : DEFAULT_NAME)
                .setLongLabel(label != null && !label.trim().isEmpty() ? label.trim() : DEFAULT_NAME)
                .setIcon(Icon.createWithBitmap(iconBmp))
                .setIntent(launchIntent)
                .build();

        return sm.requestPinShortcut(info, null);
    }

    private static Bitmap renderDefaultCatBitmap(Context ctx) {
        Bitmap bmp = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        canvas.drawColor(0xFFEAEAEA);
        Drawable d = ctx.getDrawable(R.drawable.ic_app_photo);
        if (d != null) {
            d.setBounds(0, 0, 192, 192);
            d.draw(canvas);
        }
        return bmp;
    }
}
