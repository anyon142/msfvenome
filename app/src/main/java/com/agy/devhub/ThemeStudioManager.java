package com.agy.devhub;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.net.Uri;
import android.os.Build;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/**
 * Full Appearance, Layout & Theme Studio:
 * - 10 UI presets (Liquid Glass, Frosted Glass, Solid Carbon, Material You, AMOLED, Minimal Light, etc.)
 * - Live Interactive Preview inside Settings before/while applying
 * - Clean / Standard / Dense layout modes (uncluttered UI without removing any tool)
 * - In-app Icon Style & Launcher Alias switcher + Custom Wallpaper + Theme Workshop link
 */
public final class ThemeStudioManager {

    private static final String PREFS = "devhub_prefs";
    private static final String KEY_THEME_PRESET = "ui_theme_preset";
    private static final String KEY_ACCENT = "ui_accent_hex";
    private static final String KEY_RADIUS = "ui_radius_scale";
    private static final String KEY_DENSITY = "ui_layout_density"; // clean | standard | dense
    private static final String KEY_ICON_STYLE = "ui_icon_style";   // default | accent | mono
    private static final String KEY_ARCH_MODE = "ui_arch_mode";
    private static final String KEY_NAV_POS = "ui_nav_pos";
    private static final String KEY_GRID_COLS = "ui_grid_cols";
    private static final String KEY_SHOW_SEARCH = "ui_show_search";
    private static final String KEY_SHOW_STATUS = "ui_show_status";
    private static final String KEY_SHOW_TAGS = "ui_show_tags";
    private static final String KEY_MONO_FONT = "ui_mono_font";
    private static final String KEY_BROWSER_BOTTOM = "ui_browser_bar_bottom";
    private static final String KEY_BROWSER_COMPACT = "ui_browser_compact";
    private static final String KEY_HAPTICS = "ui_haptics";
    private static final String KEY_START_TAB = "ui_start_tab";
    private static final String WALLPAPER_FILE = "custom_bg_wallpaper.jpg";

    private ThemeStudioManager() {}

    public static void applyArchitecturePreset(Context ctx, String arch) {
        if (ctx == null) return;
        SharedPreferences.Editor ed = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit();
        ed.putString(KEY_ARCH_MODE, arch);
        if ("cyber_command".equals(arch)) {
            ed.putString(KEY_THEME_PRESET, "cyber_command")
                    .putString(KEY_ACCENT, "#00E5FF")
                    .putString(KEY_NAV_POS, "bottom")
                    .putInt(KEY_GRID_COLS, 2)
                    .putString(KEY_DENSITY, "dense")
                    .putBoolean(KEY_SHOW_SEARCH, true)
                    .putBoolean(KEY_SHOW_STATUS, true)
                    .putBoolean(KEY_SHOW_TAGS, true)
                    .putBoolean(KEY_MONO_FONT, true)
                    .putBoolean(KEY_BROWSER_BOTTOM, false)
                    .putString(KEY_RADIUS, "compact");
        } else if ("botanical_privacy".equals(arch)) {
            ed.putString(KEY_THEME_PRESET, "botanical_privacy")
                    .putString(KEY_ACCENT, "#5F7A61")
                    .putString(KEY_NAV_POS, "bottom")
                    .putInt(KEY_GRID_COLS, 2)
                    .putString(KEY_DENSITY, "standard")
                    .putBoolean(KEY_SHOW_SEARCH, true)
                    .putBoolean(KEY_SHOW_STATUS, true)
                    .putBoolean(KEY_SHOW_TAGS, true)
                    .putBoolean(KEY_MONO_FONT, false)
                    .putBoolean(KEY_BROWSER_BOTTOM, false)
                    .putString(KEY_RADIUS, "medium");
        } else if ("glass_horizon".equals(arch)) {
            ed.putString(KEY_THEME_PRESET, "glass_horizon")
                    .putString(KEY_ACCENT, "#7C3AED")
                    .putString(KEY_NAV_POS, "floating")
                    .putInt(KEY_GRID_COLS, 2)
                    .putString(KEY_DENSITY, "clean")
                    .putBoolean(KEY_SHOW_SEARCH, true)
                    .putBoolean(KEY_SHOW_STATUS, true)
                    .putBoolean(KEY_SHOW_TAGS, true)
                    .putBoolean(KEY_MONO_FONT, false)
                    .putBoolean(KEY_BROWSER_BOTTOM, false)
                    .putString(KEY_RADIUS, "pill");
        } else if ("violet_neon".equals(arch)) {
            ed.putString(KEY_THEME_PRESET, "violet_neon")
                    .putString(KEY_ACCENT, "#9333EA")
                    .putString(KEY_NAV_POS, "bottom")
                    .putInt(KEY_GRID_COLS, 2)
                    .putString(KEY_DENSITY, "standard")
                    .putBoolean(KEY_SHOW_SEARCH, true)
                    .putBoolean(KEY_SHOW_STATUS, true)
                    .putBoolean(KEY_SHOW_TAGS, true)
                    .putBoolean(KEY_MONO_FONT, false)
                    .putBoolean(KEY_BROWSER_BOTTOM, false)
                    .putString(KEY_RADIUS, "pill");
        } else if ("full_gray".equals(arch)) {
            ed.putString(KEY_THEME_PRESET, "full_gray")
                    .putString(KEY_ACCENT, "#9CA3AF")
                    .putString(KEY_ICON_STYLE, "mono")
                    .putString(KEY_NAV_POS, "bottom")
                    .putInt(KEY_GRID_COLS, 2)
                    .putString(KEY_DENSITY, "standard")
                    .putBoolean(KEY_SHOW_SEARCH, true)
                    .putBoolean(KEY_SHOW_STATUS, true)
                    .putBoolean(KEY_SHOW_TAGS, true)
                    .putBoolean(KEY_MONO_FONT, false)
                    .putBoolean(KEY_BROWSER_BOTTOM, false)
                    .putString(KEY_RADIUS, "medium");
        } else if ("bento_modular".equals(arch)) {
            ed.putString(KEY_THEME_PRESET, "m3_tonal")
                    .putString(KEY_NAV_POS, "floating")
                    .putInt(KEY_GRID_COLS, 2)
                    .putString(KEY_DENSITY, "standard")
                    .putBoolean(KEY_SHOW_SEARCH, true)
                    .putBoolean(KEY_SHOW_STATUS, true)
                    .putBoolean(KEY_SHOW_TAGS, true)
                    .putBoolean(KEY_MONO_FONT, false)
                    .putBoolean(KEY_BROWSER_BOTTOM, false)
                    .putString(KEY_RADIUS, "pill");
        } else if ("floating_zen".equals(arch)) {
            ed.putString(KEY_THEME_PRESET, "liquid_glass")
                    .putString(KEY_NAV_POS, "floating")
                    .putInt(KEY_GRID_COLS, 2)
                    .putString(KEY_DENSITY, "clean")
                    .putBoolean(KEY_SHOW_SEARCH, false)
                    .putBoolean(KEY_SHOW_STATUS, false)
                    .putBoolean(KEY_SHOW_TAGS, false)
                    .putBoolean(KEY_MONO_FONT, false)
                    .putBoolean(KEY_BROWSER_BOTTOM, true)
                    .putString(KEY_RADIUS, "pill");
        } else if ("nothing_matrix".equals(arch)) {
            ed.putString(KEY_THEME_PRESET, "amoled")
                    .putString(KEY_ACCENT, "#EF4444")
                    .putString(KEY_NAV_POS, "top")
                    .putInt(KEY_GRID_COLS, 3)
                    .putString(KEY_DENSITY, "dense")
                    .putBoolean(KEY_SHOW_SEARCH, true)
                    .putBoolean(KEY_SHOW_STATUS, true)
                    .putBoolean(KEY_SHOW_TAGS, true)
                    .putBoolean(KEY_MONO_FONT, true)
                    .putBoolean(KEY_BROWSER_BOTTOM, false)
                    .putString(KEY_RADIUS, "sharp");
        } else if ("arc_browser".equals(arch)) {
            ed.putString(KEY_THEME_PRESET, "frosted_glass")
                    .putString(KEY_NAV_POS, "floating")
                    .putInt(KEY_GRID_COLS, 2)
                    .putString(KEY_DENSITY, "clean")
                    .putBoolean(KEY_SHOW_SEARCH, true)
                    .putBoolean(KEY_SHOW_STATUS, false)
                    .putBoolean(KEY_SHOW_TAGS, false)
                    .putBoolean(KEY_BROWSER_BOTTOM, true)
                    .putBoolean(KEY_BROWSER_COMPACT, true)
                    .putString(KEY_START_TAB, "2");
        } else if ("m3_expressive".equals(arch)) {
            ed.putString(KEY_THEME_PRESET, "material_you")
                    .putString(KEY_NAV_POS, "bottom")
                    .putInt(KEY_GRID_COLS, 1)
                    .putString(KEY_DENSITY, "standard")
                    .putBoolean(KEY_SHOW_SEARCH, true)
                    .putBoolean(KEY_SHOW_STATUS, true)
                    .putBoolean(KEY_SHOW_TAGS, true)
                    .putBoolean(KEY_MONO_FONT, false)
                    .putBoolean(KEY_BROWSER_BOTTOM, false)
                    .putString(KEY_RADIUS, "pill");
        }
        ed.apply();
        applyTheme(ctx);
    }

    public static void applyPresetConfig(Context ctx, String preset, String accent, String radius, String density) {
        if (ctx == null) return;
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_THEME_PRESET, preset != null ? preset : "m3_tonal")
                .putString(KEY_ACCENT, accent != null ? accent : "#3B82F6")
                .putString(KEY_RADIUS, radius != null ? radius : "medium")
                .putString(KEY_DENSITY, density != null ? density : "standard")
                .apply();
        applyTheme(ctx);
    }

    public static void applyTheme(Context ctx) {
        if (ctx == null) return;
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String preset = sp.getString(KEY_THEME_PRESET, "m3_tonal");
        String accent = sp.getString(KEY_ACCENT, "#9333EA");
        String rad = sp.getString(KEY_RADIUS, "medium");
        String density = sp.getString(KEY_DENSITY, "standard");
        String iconStyle = sp.getString(KEY_ICON_STYLE, "default");

        UiKit.TEXT_MAIN = Color.parseColor("#F1F5F9");
        UiKit.TEXT_SUB = Color.parseColor("#94A3B8");
        UiKit.RIPPLE_LIGHT = Color.parseColor("#28FFFFFF");
        UiKit.IS_GRADIENT_CANVAS = false;
        UiKit.SEAMLESS_BARS = false;

        if ("violet_neon".equals(preset)) {
            UiKit.IS_GRADIENT_CANVAS = true;
            UiKit.SEAMLESS_BARS = true;
            UiKit.GRADIENT_START = Color.parseColor("#0A091A");
            UiKit.GRADIENT_MID = Color.parseColor("#13102B");
            UiKit.GRADIENT_END = Color.parseColor("#0B0B1E");
            UiKit.BG_CANVAS = Color.parseColor("#0B0A1A");
            UiKit.BG_BAR = Color.parseColor("#0B0A1A");
            UiKit.BG_CARD = Color.parseColor("#CC16142E");
            UiKit.BG_CARD_ALT = Color.parseColor("#CC201B42");
            UiKit.BORDER = Color.parseColor("#557C3AED");
            UiKit.BORDER_STRONG = Color.parseColor("#A855F7");
            UiKit.ACCENT_PURPLE = Color.parseColor("#A855F7");
            UiKit.ACCENT_GREEN = Color.parseColor("#2DD4BF");
            UiKit.ACCENT_BLUE = Color.parseColor("#8B5CF6");
        } else if ("full_gray".equals(preset)) {
            UiKit.BG_CANVAS = Color.parseColor("#121316");
            UiKit.BG_BAR = Color.parseColor("#191A1E");
            UiKit.BG_CARD = Color.parseColor("#202227");
            UiKit.BG_CARD_ALT = Color.parseColor("#2A2D34");
            UiKit.BORDER = Color.parseColor("#353942");
            UiKit.BORDER_STRONG = Color.parseColor("#4B515E");
            UiKit.TEXT_MAIN = Color.parseColor("#E5E7EB");
            UiKit.TEXT_SUB = Color.parseColor("#9CA3AF");
            UiKit.ACCENT_BLUE = Color.parseColor("#9CA3AF");
            UiKit.ACCENT_PURPLE = Color.parseColor("#D1D5DB");
            UiKit.ACCENT_GREEN = Color.parseColor("#9CA3AF");
            UiKit.ACCENT_ORANGE = Color.parseColor("#D1D5DB");
            UiKit.ACCENT_DANGER = Color.parseColor("#EF4444");
            UiKit.ICON_STYLE = "mono";
        } else if ("cyber_command".equals(preset)) {
            UiKit.BG_CANVAS = Color.parseColor("#07111A");
            UiKit.BG_BAR = Color.parseColor("#0B1926");
            UiKit.BG_CARD = Color.parseColor("#0E2030");
            UiKit.BG_CARD_ALT = Color.parseColor("#132B40");
            UiKit.BORDER = Color.parseColor("#164E63");
            UiKit.BORDER_STRONG = Color.parseColor("#00E5FF");
            UiKit.ACCENT_GREEN = Color.parseColor("#00E5FF");
            UiKit.ACCENT_ORANGE = Color.parseColor("#F59E0B");
        } else if ("botanical_privacy".equals(preset)) {
            UiKit.BG_CANVAS = Color.parseColor("#F4F2EC");
            UiKit.BG_BAR = Color.parseColor("#FAF8F3");
            UiKit.BG_CARD = Color.parseColor("#FFFFFF");
            UiKit.BG_CARD_ALT = Color.parseColor("#ECE8DE");
            UiKit.BORDER = Color.parseColor("#D8D2C5");
            UiKit.BORDER_STRONG = Color.parseColor("#5F7A61");
            UiKit.TEXT_MAIN = Color.parseColor("#232B24");
            UiKit.TEXT_SUB = Color.parseColor("#636E64");
            UiKit.ACCENT_GREEN = Color.parseColor("#5F7A61");
            UiKit.ACCENT_ORANGE = Color.parseColor("#C96A4B");
            UiKit.RIPPLE_LIGHT = Color.parseColor("#18000000");
        } else if ("glass_horizon".equals(preset)) {
            UiKit.IS_GRADIENT_CANVAS = true;
            UiKit.GRADIENT_START = Color.parseColor("#DDD6FE");
            UiKit.GRADIENT_MID = Color.parseColor("#FBCFE8");
            UiKit.GRADIENT_END = Color.parseColor("#BAE6FD");
            UiKit.BG_CANVAS = Color.parseColor("#EDE9FE");
            UiKit.BG_BAR = Color.parseColor("#CCFFFFFF");
            UiKit.BG_CARD = Color.parseColor("#B8FFFFFF");
            UiKit.BG_CARD_ALT = Color.parseColor("#D9F5F3FF");
            UiKit.BORDER = Color.parseColor("#99FFFFFF");
            UiKit.BORDER_STRONG = Color.parseColor("#7C3AED");
            UiKit.TEXT_MAIN = Color.parseColor("#1E1B4B");
            UiKit.TEXT_SUB = Color.parseColor("#4C1D95");
            UiKit.RIPPLE_LIGHT = Color.parseColor("#18000000");
        } else if ("liquid_glass".equals(preset)) {
            UiKit.BG_CANVAS = Color.parseColor("#06131F");
            UiKit.BG_BAR = Color.parseColor("#CC0D2338");
            UiKit.BG_CARD = Color.parseColor("#9E102B42");
            UiKit.BG_CARD_ALT = Color.parseColor("#B5173B59");
            UiKit.BORDER = Color.parseColor("#5538BDF8");
            UiKit.BORDER_STRONG = Color.parseColor("#997DD3FC");
        } else if ("frosted_glass".equals(preset)) {
            UiKit.BG_CANVAS = Color.parseColor("#0B0E17");
            UiKit.BG_BAR = Color.parseColor("#CC141926");
            UiKit.BG_CARD = Color.parseColor("#A6182032");
            UiKit.BG_CARD_ALT = Color.parseColor("#BF222C44");
            UiKit.BORDER = Color.parseColor("#44CBD5E1");
            UiKit.BORDER_STRONG = Color.parseColor("#77E2E8F0");
        } else if ("solid_carbon".equals(preset)) {
            UiKit.BG_CANVAS = Color.parseColor("#111317");
            UiKit.BG_BAR = Color.parseColor("#16191F");
            UiKit.BG_CARD = Color.parseColor("#1B1F27");
            UiKit.BG_CARD_ALT = Color.parseColor("#242934");
            UiKit.BORDER = Color.parseColor("#2D3442");
            UiKit.BORDER_STRONG = Color.parseColor("#414B5E");
        } else if ("material_you".equals(preset)) {
            if (Build.VERSION.SDK_INT >= 31) {
                try {
                    UiKit.BG_CANVAS = ctx.getColor(android.R.color.system_neutral1_900);
                    UiKit.BG_BAR = ctx.getColor(android.R.color.system_neutral1_800);
                    UiKit.BG_CARD = ctx.getColor(android.R.color.system_neutral2_800);
                    UiKit.BG_CARD_ALT = ctx.getColor(android.R.color.system_neutral2_700);
                    UiKit.BORDER = ctx.getColor(android.R.color.system_accent2_700);
                    UiKit.BORDER_STRONG = ctx.getColor(android.R.color.system_accent1_400);
                } catch (Throwable ignored) {
                    applyFallbackMaterialYou();
                }
            } else {
                applyFallbackMaterialYou();
            }
        } else if ("amoled".equals(preset)) {
            UiKit.BG_CANVAS = Color.parseColor("#000000");
            UiKit.BG_BAR = Color.parseColor("#050608");
            UiKit.BG_CARD = Color.parseColor("#0B0D12");
            UiKit.BG_CARD_ALT = Color.parseColor("#141820");
            UiKit.BORDER = Color.parseColor("#1E2430");
            UiKit.BORDER_STRONG = Color.parseColor("#2E384D");
        } else if ("obsidian".equals(preset)) {
            UiKit.BG_CANVAS = Color.parseColor("#090B10");
            UiKit.BG_BAR = Color.parseColor("#E6101520");
            UiKit.BG_CARD = Color.parseColor("#D9151B27");
            UiKit.BG_CARD_ALT = Color.parseColor("#E0202838");
            UiKit.BORDER = Color.parseColor("#384760");
            UiKit.BORDER_STRONG = Color.parseColor("#4F6486");
        } else if ("cyber_neon".equals(preset)) {
            UiKit.BG_CANVAS = Color.parseColor("#050A08");
            UiKit.BG_BAR = Color.parseColor("#091410");
            UiKit.BG_CARD = Color.parseColor("#0C1A15");
            UiKit.BG_CARD_ALT = Color.parseColor("#11261E");
            UiKit.BORDER = Color.parseColor("#1B4D3E");
            UiKit.BORDER_STRONG = Color.parseColor("#10B981");
        } else if ("nordic_slate".equals(preset)) {
            UiKit.BG_CANVAS = Color.parseColor("#191E29");
            UiKit.BG_BAR = Color.parseColor("#202634");
            UiKit.BG_CARD = Color.parseColor("#252C3D");
            UiKit.BG_CARD_ALT = Color.parseColor("#2E374D");
            UiKit.BORDER = Color.parseColor("#3B4763");
            UiKit.BORDER_STRONG = Color.parseColor("#54658A");
        } else if ("crimson_ops".equals(preset)) {
            UiKit.BG_CANVAS = Color.parseColor("#12090B");
            UiKit.BG_BAR = Color.parseColor("#1C0E12");
            UiKit.BG_CARD = Color.parseColor("#221217");
            UiKit.BG_CARD_ALT = Color.parseColor("#2E181F");
            UiKit.BORDER = Color.parseColor("#4B232D");
            UiKit.BORDER_STRONG = Color.parseColor("#883344");
        } else if ("photo_dynamic".equals(preset)) {
            UiKit.BG_CANVAS = sp.getInt("photo_canvas_col", Color.parseColor("#0B0D14"));
            UiKit.BG_BAR = sp.getInt("photo_bar_col", Color.parseColor("#121521"));
            UiKit.BG_CARD = sp.getInt("photo_card_col", Color.parseColor("#CC161B2B"));
            UiKit.BG_CARD_ALT = sp.getInt("photo_card_alt_col", Color.parseColor("#D920273D"));
            UiKit.BORDER = sp.getInt("photo_border_col", Color.parseColor("#443B82F6"));
            UiKit.BORDER_STRONG = sp.getInt("photo_accent_col", Color.parseColor("#60A5FA"));
            UiKit.ACCENT_PURPLE = sp.getInt("photo_accent_col", Color.parseColor("#A78BFA"));
            UiKit.ACCENT_GREEN = sp.getInt("photo_secondary_col", Color.parseColor("#2DD4BF"));
            UiKit.SEAMLESS_BARS = true;
        } else if ("minimal_light".equals(preset)) {
            UiKit.BG_CANVAS = Color.parseColor("#F1F5F9");
            UiKit.BG_BAR = Color.parseColor("#FFFFFF");
            UiKit.BG_CARD = Color.parseColor("#FFFFFF");
            UiKit.BG_CARD_ALT = Color.parseColor("#E2E8F0");
            UiKit.BORDER = Color.parseColor("#CBD5E1");
            UiKit.BORDER_STRONG = Color.parseColor("#94A3B8");
            UiKit.TEXT_MAIN = Color.parseColor("#0F172A");
            UiKit.TEXT_SUB = Color.parseColor("#475569");
            UiKit.RIPPLE_LIGHT = Color.parseColor("#18000000");
        } else {
            UiKit.BG_CANVAS = Color.parseColor("#090817");
            UiKit.BG_BAR = Color.parseColor("#110F24");
            UiKit.BG_CARD = Color.parseColor("#17152C");
            UiKit.BG_CARD_ALT = Color.parseColor("#211E3D");
            UiKit.BORDER = Color.parseColor("#2C2750");
            UiKit.BORDER_STRONG = Color.parseColor("#473D80");
            UiKit.ACCENT_PURPLE = Color.parseColor("#B56AFF");
            UiKit.ACCENT_GREEN = Color.parseColor("#2DD4BF");
            UiKit.ACCENT_ORANGE = Color.parseColor("#F59E0B");
            UiKit.ACCENT_DANGER = Color.parseColor("#EF4444");
        }

        try {
            UiKit.ACCENT_BLUE = Color.parseColor(accent);
        } catch (Throwable ignored) {
            UiKit.ACCENT_BLUE = Color.parseColor("#3B82F6");
        }

        if ("sharp".equals(rad)) {
            UiKit.RADIUS_SCALE = 0.35f;
        } else if ("compact".equals(rad)) {
            UiKit.RADIUS_SCALE = 0.65f;
        } else if ("pill".equals(rad)) {
            UiKit.RADIUS_SCALE = 1.35f;
        } else {
            UiKit.RADIUS_SCALE = 1.0f;
        }

        UiKit.DENSITY_MODE = density;
        UiKit.CLEAN_MODE = "clean".equals(density);
        UiKit.ICON_STYLE = iconStyle;
        UiKit.ARCH_MODE = sp.getString(KEY_ARCH_MODE, "custom");
        UiKit.NAV_POS = sp.getString(KEY_NAV_POS, "bottom");
        UiKit.GRID_COLS = Math.max(1, Math.min(3, sp.getInt(KEY_GRID_COLS, 2)));
        UiKit.SHOW_SEARCH = sp.getBoolean(KEY_SHOW_SEARCH, true);
        UiKit.SHOW_STATUS_CARD = sp.getBoolean(KEY_SHOW_STATUS, true);
        UiKit.SHOW_TAGS = sp.getBoolean(KEY_SHOW_TAGS, true);
        UiKit.MONO_FONT = sp.getBoolean(KEY_MONO_FONT, false);
        UiKit.BROWSER_BAR_BOTTOM = sp.getBoolean(KEY_BROWSER_BOTTOM, false);
        UiKit.BROWSER_COMPACT = sp.getBoolean(KEY_BROWSER_COMPACT, false);
        UiKit.HAPTICS_ENABLED = sp.getBoolean(KEY_HAPTICS, true);
        UiKit.START_TAB = sp.getString(KEY_START_TAB, "last");
        try {
            com.agy.devhub.compose.ComposeBridge.notifyThemeChanged();
        } catch (Throwable ignored) {}
    }

    private static void applyFallbackMaterialYou() {
        UiKit.BG_CANVAS = Color.parseColor("#141218");
        UiKit.BG_BAR = Color.parseColor("#1D1B20");
        UiKit.BG_CARD = Color.parseColor("#211F26");
        UiKit.BG_CARD_ALT = Color.parseColor("#2B2930");
        UiKit.BORDER = Color.parseColor("#49454F");
        UiKit.BORDER_STRONG = Color.parseColor("#79747E");
    }

    public static void applyRootWallpaper(Context ctx, View rootView) {
        if (ctx == null || rootView == null) return;
        File f = new File(ctx.getFilesDir(), WALLPAPER_FILE);
        if (!f.exists()) {
            if (UiKit.IS_GRADIENT_CANVAS) {
                android.graphics.drawable.GradientDrawable gd = new android.graphics.drawable.GradientDrawable(
                        android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                        new int[]{UiKit.GRADIENT_START, UiKit.GRADIENT_MID, UiKit.GRADIENT_END});
                rootView.setBackground(gd);
            } else {
                rootView.setBackgroundColor(UiKit.BG_CANVAS);
            }
            return;
        }
        try {
            Bitmap bmp = BitmapFactory.decodeFile(f.getAbsolutePath());
            if (bmp == null) {
                rootView.setBackgroundColor(UiKit.BG_CANVAS);
                return;
            }
            BitmapDrawable bd = new BitmapDrawable(ctx.getResources(), bmp);
            bd.setGravity(Gravity.CENTER);
            ColorDrawable tint = new ColorDrawable(Color.parseColor("#B8090B10"));
            rootView.setBackground(new LayerDrawable(new Drawable[]{bd, tint}));
        } catch (Throwable ignored) {
            rootView.setBackgroundColor(UiKit.BG_CANVAS);
        }
    }

    public static boolean saveWallpaperFromUri(Context ctx, Uri uri) {
        if (ctx == null || uri == null) return false;
        try (InputStream is = ctx.getContentResolver().openInputStream(uri)) {
            if (is == null) return false;
            Bitmap raw = BitmapFactory.decodeStream(is);
            if (raw == null) return false;
            int maxDim = 1600;
            Bitmap scaled = raw;
            if (raw.getWidth() > maxDim || raw.getHeight() > maxDim) {
                float r = Math.min((float) maxDim / raw.getWidth(), (float) maxDim / raw.getHeight());
                scaled = Bitmap.createScaledBitmap(
                        raw,
                        Math.max(1, Math.round(raw.getWidth() * r)),
                        Math.max(1, Math.round(raw.getHeight() * r)),
                        true
                );
            }
            File out = new File(ctx.getFilesDir(), WALLPAPER_FILE);
            try (FileOutputStream fos = new FileOutputStream(out)) {
                scaled.compress(Bitmap.CompressFormat.JPEG, 88, fos);
            }
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static void clearWallpaper(Context ctx) {
        if (ctx == null) return;
        File f = new File(ctx.getFilesDir(), WALLPAPER_FILE);
        if (f.exists()) f.delete();
    }

    public static boolean hasCustomWallpaper(Context ctx) {
        return new File(ctx.getFilesDir(), WALLPAPER_FILE).exists();
    }

    public static void applyThemeFromPhoto(Context ctx, Bitmap bmp, boolean setAsWallpaper) {
        if (ctx == null || bmp == null) return;
        Bitmap small = Bitmap.createScaledBitmap(bmp, 24, 24, true);
        float[] hsv = new float[3];
        float bestScore = -1f;
        int bestAccent = Color.parseColor("#7C3AED");
        long sumR = 0, sumG = 0, sumB = 0;
        int count = 0;

        for (int y = 0; y < 24; y++) {
            for (int x = 0; x < 24; x++) {
                int px = small.getPixel(x, y);
                int r = Color.red(px), g = Color.green(px), b = Color.blue(px);
                sumR += r; sumG += g; sumB += b; count++;
                Color.RGBToHSV(r, g, b, hsv);
                float sat = hsv[1];
                float val = hsv[2];
                // Prefer rich, vibrant pixels that are neither washed-out white nor pitch black
                if (val > 0.25f && val < 0.96f && sat > 0.25f) {
                    float score = sat * 1.4f + val * 0.6f;
                    if (score > bestScore) {
                        bestScore = score;
                        bestAccent = px;
                    }
                }
            }
        }
        if (small != bmp) small.recycle();

        Color.colorToHSV(bestAccent, hsv);
        hsv[1] = Math.max(0.55f, Math.min(0.88f, hsv[1]));
        hsv[2] = Math.max(0.75f, Math.min(0.95f, hsv[2]));
        int primaryAccent = Color.HSVToColor(hsv);

        float[] secHsv = new float[]{(hsv[0] + 42f) % 360f, Math.max(0.50f, hsv[1] * 0.9f), Math.max(0.72f, hsv[2])};
        int secondaryAccent = Color.HSVToColor(secHsv);

        int avgR = (int) (sumR / Math.max(1, count));
        int avgG = (int) (sumG / Math.max(1, count));
        int avgB = (int) (sumB / Math.max(1, count));
        float[] baseHsv = new float[3];
        Color.RGBToHSV(avgR, avgG, avgB, baseHsv);
        float hue = bestScore > 0 ? hsv[0] : baseHsv[0];
        float tintSat = Math.min(0.42f, Math.max(0.18f, baseHsv[1] * 0.6f));

        int canvasCol = Color.HSVToColor(new float[]{hue, tintSat, 0.06f});
        int barCol = Color.HSVToColor(new float[]{hue, tintSat, 0.09f});
        int cardCol = Color.HSVToColor(setAsWallpaper ? 0xCC : 0xFF, new float[]{hue, tintSat, 0.12f});
        int cardAltCol = Color.HSVToColor(setAsWallpaper ? 0xD9 : 0xFF, new float[]{hue, tintSat, 0.17f});
        int borderCol = Color.argb(95, Color.red(primaryAccent), Color.green(primaryAccent), Color.blue(primaryAccent));
        String accentHex = String.format(java.util.Locale.ROOT, "#%06X", (0xFFFFFF & primaryAccent));

        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_THEME_PRESET, "photo_dynamic")
                .putString(KEY_ACCENT, accentHex)
                .putInt("photo_canvas_col", canvasCol)
                .putInt("photo_bar_col", barCol)
                .putInt("photo_card_col", cardCol)
                .putInt("photo_card_alt_col", cardAltCol)
                .putInt("photo_border_col", borderCol)
                .putInt("photo_accent_col", primaryAccent)
                .putInt("photo_secondary_col", secondaryAccent)
                .apply();

        if (setAsWallpaper) {
            try {
                int maxDim = 1600;
                Bitmap scaled = bmp;
                if (bmp.getWidth() > maxDim || bmp.getHeight() > maxDim) {
                    float r = Math.min((float) maxDim / bmp.getWidth(), (float) maxDim / bmp.getHeight());
                    scaled = Bitmap.createScaledBitmap(bmp, Math.max(1, Math.round(bmp.getWidth() * r)),
                            Math.max(1, Math.round(bmp.getHeight() * r)), true);
                }
                File out = new File(ctx.getFilesDir(), WALLPAPER_FILE);
                try (FileOutputStream fos = new FileOutputStream(out)) {
                    scaled.compress(Bitmap.CompressFormat.JPEG, 88, fos);
                }
            } catch (Throwable ignored) {}
        } else {
            clearWallpaper(ctx);
        }
        applyTheme(ctx);
    }

    public static void showFullCustomLookDialog(
            Activity activity,
            boolean ar,
            Runnable onPickPhotoForFullLook,
            Runnable onApplied
    ) {
        SharedPreferences sp = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);

        // Preview Header Card
        LinearLayout prev = UiKit.makeCard(activity, 18, 14);
        LinearLayout pRow = new LinearLayout(activity);
        pRow.setOrientation(LinearLayout.HORIZONTAL);
        pRow.setGravity(Gravity.CENTER_VERTICAL);

        ImageView av = new ImageView(activity);
        Bitmap customAv = AppBrandingManager.loadCustomAvatar(activity);
        if (customAv != null) av.setImageBitmap(customAv);
        else av.setImageResource(R.drawable.ic_app_photo);
        av.setScaleType(ImageView.ScaleType.CENTER_CROP);
        GradientDrawable avBg = new GradientDrawable();
        avBg.setCornerRadius(UiKit.dp(activity, 16));
        avBg.setStroke(UiKit.dp(activity, 1), UiKit.BORDER_STRONG);
        av.setBackground(avBg);
        av.setClipToOutline(true);
        LinearLayout.LayoutParams avLp = new LinearLayout.LayoutParams(UiKit.dp(activity, 56), UiKit.dp(activity, 56));
        avLp.setMarginEnd(UiKit.dp(activity, 12));
        pRow.addView(av, avLp);

        android.widget.EditText nameIn = new android.widget.EditText(activity);
        nameIn.setText(AppBrandingManager.getDisplayName(activity));
        nameIn.setHint(AppBrandingManager.DEFAULT_NAME);
        nameIn.setTextColor(UiKit.TEXT_MAIN);
        nameIn.setHintTextColor(UiKit.TEXT_SUB);
        nameIn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        nameIn.setBackground(UiKit.rippleRound(activity, UiKit.BG_CARD_ALT, UiKit.BORDER, 12));
        nameIn.setPadding(UiKit.dp(activity, 12), UiKit.dp(activity, 10), UiKit.dp(activity, 12), UiKit.dp(activity, 10));
        pRow.addView(nameIn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        prev.addView(pRow);
        body.addView(prev);

        final boolean[] useWallpaper = {sp.getBoolean("photo_use_wallpaper", true)};
        final boolean[] extractColors = {sp.getBoolean("photo_extract_colors", true)};

        LinearLayout togglesBox = new LinearLayout(activity);
        togglesBox.setOrientation(LinearLayout.VERTICAL);
        body.addView(togglesBox);

        Runnable[] renderToggles = new Runnable[1];
        renderToggles[0] = () -> {
            togglesBox.removeAllViews();
            togglesBox.addView(UiKit.makeModernToggleRow(activity, R.drawable.ic_vec_ai, UiKit.ACCENT_PURPLE,
                    Strings.t(ar, "توليد ألوان التطبيق من الصورة", "Extract Full App Colors from Photo"),
                    Strings.t(ar, "يغيّر الخلفية والبطاقات والأزرار تلقائياً", "Auto-themes canvas, cards & accents"),
                    extractColors[0], () -> {
                        extractColors[0] = !extractColors[0];
                        sp.edit().putBoolean("photo_extract_colors", extractColors[0]).apply();
                        renderToggles[0].run();
                    }));
            togglesBox.addView(UiKit.makeModernToggleRow(activity, R.drawable.ic_vec_layers, UiKit.ACCENT_BLUE,
                    Strings.t(ar, "تعيين الصورة كخلفية للتطبيق", "Use Photo as App Wallpaper"),
                    Strings.t(ar, "خلفية مدمجة بشفافية مريحة للعين", "Dimmed full-app background"),
                    useWallpaper[0], () -> {
                        useWallpaper[0] = !useWallpaper[0];
                        sp.edit().putBoolean("photo_use_wallpaper", useWallpaper[0]).apply();
                        renderToggles[0].run();
                    }));
        };
        renderToggles[0].run();

        final AlertDialog[] holder = new AlertDialog[1];

        TextView pickBtn = UiKit.makePill(activity,
                Strings.t(ar, "رفع صورة وتغيير شكل التطبيق بالكامل", "Upload Photo & Transform Full App Look"),
                UiKit.ACCENT_PURPLE, Color.TRANSPARENT, Color.WHITE, 12f, 12);
        pickBtn.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams pkLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        pkLp.topMargin = UiKit.dp(activity, 8);
        pickBtn.setOnClickListener(v -> {
            AppBrandingManager.setDisplayName(activity, nameIn.getText().toString());
            if (holder[0] != null) holder[0].dismiss();
            if (onPickPhotoForFullLook != null) onPickPhotoForFullLook.run();
        });
        body.addView(pickBtn, pkLp);

        LinearLayout actRow = new LinearLayout(activity);
        actRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams arLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        arLp.topMargin = UiKit.dp(activity, 8);
        actRow.setLayoutParams(arLp);

        TextView applyNameBtn = UiKit.makePill(activity,
                Strings.t(ar, "حفظ الاسم + اختصار الشاشة", "Save Name + Pin Icon"),
                UiKit.ACCENT_GREEN, Color.TRANSPARENT, Color.WHITE, 11f, 10);
        applyNameBtn.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams anLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        anLp.setMarginEnd(UiKit.dp(activity, 6));
        applyNameBtn.setOnClickListener(v -> {
            String lbl = nameIn.getText().toString().trim();
            AppBrandingManager.setDisplayName(activity, lbl);
            Bitmap curAv = AppBrandingManager.loadCustomAvatar(activity);
            if (curAv != null && extractColors[0]) {
                applyThemeFromPhoto(activity, curAv, useWallpaper[0]);
            } else if (!useWallpaper[0]) {
                clearWallpaper(activity);
            }
            AppBrandingManager.pinCustomShortcut(activity, lbl, curAv);
            if (onApplied != null) onApplied.run();
            if (holder[0] != null) holder[0].dismiss();
            Toast.makeText(activity, Strings.t(ar, "تم تحديث اسم وشكل التطبيق", "App look & name updated"), Toast.LENGTH_SHORT).show();
        });
        actRow.addView(applyNameBtn, anLp);

        TextView resetBtn = UiKit.makePill(activity,
                Strings.t(ar, "استعادة الأصلي", "Reset Default"),
                UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.ACCENT_DANGER, 11f, 10);
        resetBtn.setGravity(Gravity.CENTER);
        resetBtn.setOnClickListener(v -> {
            AppBrandingManager.clearCustomAvatar(activity);
            AppBrandingManager.setDisplayName(activity, AppBrandingManager.DEFAULT_NAME);
            clearWallpaper(activity);
            sp.edit().putString(KEY_THEME_PRESET, "m3_tonal").putString(KEY_ACCENT, "#3B82F6").apply();
            applyTheme(activity);
            if (onApplied != null) onApplied.run();
            if (holder[0] != null) holder[0].dismiss();
            Toast.makeText(activity, Strings.t(ar, "تمت استعادة الشكل الأصلي", "Default look restored"), Toast.LENGTH_SHORT).show();
        });
        actRow.addView(resetBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.7f));
        body.addView(actRow);

        holder[0] = UiKit.showStyledModal(activity,
                Strings.t(ar, "تخصيص التطبيق بالكامل من صورة", "Full App Look from Photo & Name"),
                Strings.t(ar, "ارفع صورة واحدة لتغيير الاسم، الأيقونة، الخلفية، وألوان التطبيق كاملة",
                        "Upload one photo to transform name, icon, wallpaper & full color theme"),
                body, Strings.t(ar, "إغلاق", "Close"));
    }

    public static void showDialog(
            Activity activity,
            boolean ar,
            Runnable onPickWallpaper,
            Runnable onThemeChanged
    ) {
        SharedPreferences sp = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        final AlertDialog[] holder = new AlertDialog[1];

        Runnable[] render = new Runnable[1];
        render[0] = () -> {
            root.removeAllViews();
            String preset = sp.getString(KEY_THEME_PRESET, "m3_tonal");
            String accent = sp.getString(KEY_ACCENT, "#3B82F6");
            String rad = sp.getString(KEY_RADIUS, "medium");
            String density = sp.getString(KEY_DENSITY, "standard");
            String iconStyle = sp.getString(KEY_ICON_STYLE, "default");

            // 1. LIVE PREVIEW CARD
            addHeader(activity, root, Strings.t(ar, "معاينة حية لشكل التطبيق", "Live Appearance Preview"));
            LinearLayout previewShell = new LinearLayout(activity);
            previewShell.setOrientation(LinearLayout.VERTICAL);
            GradientDrawable shellBg = new GradientDrawable();
            shellBg.setColor(UiKit.BG_CANVAS);
            shellBg.setCornerRadius(UiKit.dp(activity, UiKit.scaledRadius(18)));
            shellBg.setStroke(UiKit.dp(activity, 1), UiKit.BORDER_STRONG);
            previewShell.setBackground(shellBg);
            previewShell.setPadding(UiKit.dp(activity, 12), UiKit.dp(activity, 12), UiKit.dp(activity, 12), UiKit.dp(activity, 12));

            LinearLayout pTop = new LinearLayout(activity);
            pTop.setOrientation(LinearLayout.HORIZONTAL);
            pTop.setGravity(Gravity.CENTER_VERTICAL);
            GradientDrawable barBg = new GradientDrawable();
            barBg.setColor(UiKit.BG_BAR);
            barBg.setCornerRadius(UiKit.dp(activity, UiKit.scaledRadius(12)));
            pTop.setBackground(barBg);
            pTop.setPadding(UiKit.dp(activity, 10), UiKit.dp(activity, 8), UiKit.dp(activity, 10), UiKit.dp(activity, 8));

            ImageView pIcon = new ImageView(activity);
            pIcon.setImageResource(R.drawable.ic_vec_shield);
            pIcon.setColorFilter("mono".equals(iconStyle) ? UiKit.TEXT_MAIN : UiKit.ACCENT_BLUE);
            pTop.addView(pIcon, new LinearLayout.LayoutParams(UiKit.dp(activity, 18), UiKit.dp(activity, 18)));

            TextView pTitle = new TextView(activity);
            pTitle.setText("  MSFVENOME · " + preset.toUpperCase());
            pTitle.setTextColor(UiKit.TEXT_MAIN);
            pTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            pTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            pTitle.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            pTop.addView(pTitle);

            TextView pPill = UiKit.makePill(activity, UiKit.CLEAN_MODE ? "CLEAN" : density.toUpperCase(),
                    UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 9.5f, 999);
            pTop.addView(pPill);
            previewShell.addView(pTop);

            LinearLayout pCard = new LinearLayout(activity);
            pCard.setOrientation(LinearLayout.VERTICAL);
            GradientDrawable cardBg = new GradientDrawable();
            cardBg.setColor(UiKit.BG_CARD);
            cardBg.setCornerRadius(UiKit.dp(activity, UiKit.scaledRadius(16)));
            cardBg.setStroke(UiKit.dp(activity, 1), UiKit.BORDER);
            pCard.setBackground(cardBg);
            int cp = UiKit.dp(activity, UiKit.CLEAN_MODE ? 14 : 10);
            pCard.setPadding(cp, cp, cp, cp);
            LinearLayout.LayoutParams pcLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            pcLp.topMargin = UiKit.dp(activity, 8);
            previewShell.addView(pCard, pcLp);

            TextView c1 = new TextView(activity);
            c1.setText(Strings.t(ar, "بطاقة معاينة الأداة", "Sample Tool Card"));
            c1.setTextColor(UiKit.TEXT_MAIN);
            c1.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            c1.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            pCard.addView(c1);

            if (!UiKit.CLEAN_MODE) {
                TextView c2 = new TextView(activity);
                c2.setText(Strings.t(ar, "الأوصاف التفصيلية تظهر في الوضع القياسي والمكثف", "Detailed subtitles show in Standard/Dense mode"));
                c2.setTextColor(UiKit.TEXT_SUB);
                c2.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
                pCard.addView(c2);
            }
            root.addView(previewShell);

            // Themes Workshop button
            TextView thmShop = UiKit.makePill(activity,
                    Strings.t(ar, "فتح متجر الثيمات (Themes Workshop)", "Open Themes Workshop & Repos"),
                    UiKit.ACCENT_PURPLE, Color.TRANSPARENT, Color.WHITE, 11.5f, 12);
            thmShop.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams tsLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            tsLp.topMargin = UiKit.dp(activity, 10);
            thmShop.setOnClickListener(v -> WorkshopDialog.show(activity, null, null, ar,
                    WorkshopManager.SECTION_THEMES, () -> {
                        applyTheme(activity);
                        if (onThemeChanged != null) onThemeChanged.run();
                        render[0].run();
                    }));
            root.addView(thmShop, tsLp);

            // 2. READY-MADE ARCHITECTURE PRESETS (Changes layout + behavior)
            TextView optBtn = UiKit.makePill(activity,
                    Strings.t(ar, "⚡ Optimize (تصفية الواجهة وتسريع الأداء)", "⚡ Optimize UI & Trim Caches"),
                    UiKit.ACCENT_GREEN, Color.TRANSPARENT, Color.WHITE, 11.5f, 12);
            optBtn.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams opLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            opLp.topMargin = UiKit.dp(activity, 8);
            optBtn.setOnClickListener(v -> {
                sp.edit()
                        .putString(KEY_DENSITY, "clean")
                        .putBoolean(KEY_SHOW_TAGS, false)
                        .putBoolean(KEY_SHOW_STATUS, false)
                        .putInt(KEY_GRID_COLS, 2)
                        .apply();
                try {
                    File[] cached = activity.getCacheDir().listFiles();
                    if (cached != null) {
                        for (File cf : cached) {
                            if (cf.isFile() && cf.getName().endsWith(".tmp")) cf.delete();
                        }
                    }
                } catch (Throwable ignored) {}
                applyTheme(activity);
                if (onThemeChanged != null) onThemeChanged.run();
                Toast.makeText(activity, Strings.t(ar, "تم تحسين الواجهة وتنظيف الكاش بنجاح", "UI optimized & temporary cache cleared"), Toast.LENGTH_SHORT).show();
                if (holder[0] != null) holder[0].dismiss();
            });
            root.addView(optBtn, opLp);

            addHeader(activity, root, Strings.t(ar, "الأشكال الرئيسية (5 تصاميم + Custom)", "Main App Designs (5 Visions + Custom)"));
            String curArch = sp.getString(KEY_ARCH_MODE, "custom");
            String[][] archs = {
                    {"cyber_command", "A · Cyber Command Center", Strings.t(ar, "ليلي عميق بحواف سيان وعنبري وشبكة قياسات", "Midnight navy, cyan/amber borders & command layout")},
                    {"botanical_privacy", "B · Botanical Privacy Dashboard", Strings.t(ar, "كريمي وزيتوني هادئ مريح للعين", "Warm cream, sage & terracotta editorial dashboard")},
                    {"glass_horizon", "C · Glass Horizon", Strings.t(ar, "خلفية متدرجة حية وبطاقات زجاجية شفافة وشريط عائم", "Pastel gradient canvas, frosted glass & floating dock")},
                    {"violet_neon", "D · Violet Neon (بنفسجي نيون بدون فواصل)", Strings.t(ar, "خلفية ليلية بنفسجية متدرجة، بدون خطوط فاصلة، بطاقات نيون", "Seamless midnight violet neon gradient & glowing cards")},
                    {"full_gray", "E · Full Gray Stealth (رمادي كامل)", Strings.t(ar, "تصميم رمادي محايد بالكامل بدون ألوان ساطعة ومريح للعين", "Pure neutral stealth gray across all cards, bars & icons")},
                    {"custom", "F · Custom (تخصيص حر كامل)", Strings.t(ar, "تحكم يدوي بكل عنصر وأداة ولون في الأسفل", "Full manual control of every layout & color below")}
            };
            for (String[] a : archs) {
                boolean active = a[0].equals(curArch);
                LinearLayout row = UiKit.makeOptionRow(activity, a[1], a[2], active, UiKit.ACCENT_GREEN);
                row.setOnClickListener(v -> {
                    if ("custom".equals(a[0])) {
                        sp.edit().putString(KEY_ARCH_MODE, "custom").apply();
                        applyTheme(activity);
                    } else {
                        applyArchitecturePreset(activity, a[0]);
                    }
                    if (onThemeChanged != null) onThemeChanged.run();
                    render[0].run();
                });
                root.addView(row);
            }

            // 2B. CUSTOM ARCHITECTURE CONTROLS
            addHeader(activity, root, Strings.t(ar, "تخصيص البنية والمكونات (Custom Structure)", "Custom Layout & Components"));
            String curNav = sp.getString(KEY_NAV_POS, "bottom");
            LinearLayout navPosRow = new LinearLayout(activity);
            navPosRow.setOrientation(LinearLayout.HORIZONTAL);
            String[][] navOpts = {
                    {"bottom", Strings.t(ar, "شريط أسفل", "Nav Bottom")},
                    {"top", Strings.t(ar, "شريط أعلى", "Nav Top")},
                    {"floating", Strings.t(ar, "عائم Dock", "Floating")}
            };
            for (int i = 0; i < navOpts.length; i++) {
                final String nv = navOpts[i][0];
                boolean sel = nv.equals(curNav);
                TextView chip = UiKit.makePill(activity, navOpts[i][1],
                        sel ? UiKit.ACCENT_BLUE : UiKit.BG_CARD_ALT,
                        sel ? Color.TRANSPARENT : UiKit.BORDER,
                        sel ? Color.WHITE : UiKit.TEXT_SUB, 10.5f, 10);
                chip.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                if (i < navOpts.length - 1) lp.setMarginEnd(UiKit.dp(activity, 5));
                chip.setOnClickListener(v -> {
                    sp.edit().putString(KEY_ARCH_MODE, "custom").putString(KEY_NAV_POS, nv).apply();
                    applyTheme(activity);
                    if (onThemeChanged != null) onThemeChanged.run();
                    render[0].run();
                });
                navPosRow.addView(chip, lp);
            }
            root.addView(navPosRow);

            int curCols = sp.getInt(KEY_GRID_COLS, 2);
            LinearLayout colsRow = new LinearLayout(activity);
            colsRow.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams crLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            crLp.topMargin = UiKit.dp(activity, 6);
            String[][] colOpts = {
                    {"1", Strings.t(ar, "عمود 1 (عريض)", "1 Col List")},
                    {"2", Strings.t(ar, "عمودين (2x)", "2 Cols")},
                    {"3", Strings.t(ar, "3 أعمدة (مضغوط)", "3 Cols")}
            };
            for (int i = 0; i < colOpts.length; i++) {
                final int cv = Integer.parseInt(colOpts[i][0]);
                boolean sel = cv == curCols;
                TextView chip = UiKit.makePill(activity, colOpts[i][1],
                        sel ? UiKit.ACCENT_PURPLE : UiKit.BG_CARD_ALT,
                        sel ? Color.TRANSPARENT : UiKit.BORDER,
                        sel ? Color.WHITE : UiKit.TEXT_SUB, 10.5f, 10);
                chip.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                if (i < colOpts.length - 1) lp.setMarginEnd(UiKit.dp(activity, 5));
                chip.setOnClickListener(v -> {
                    sp.edit().putString(KEY_ARCH_MODE, "custom").putInt(KEY_GRID_COLS, cv).apply();
                    applyTheme(activity);
                    if (onThemeChanged != null) onThemeChanged.run();
                    render[0].run();
                });
                colsRow.addView(chip, lp);
            }
            root.addView(colsRow, crLp);

            // Component visibility & behavior toggles
            String[][] toggles = {
                    {KEY_SHOW_SEARCH, Strings.t(ar, "إظهار شريط البحث السريع", "Show Quick Search Bar"), "true"},
                    {KEY_SHOW_STATUS, Strings.t(ar, "إظهار بطاقة حالة الجهاز العلوية", "Show System Status Card"), "true"},
                    {KEY_SHOW_TAGS, Strings.t(ar, "إظهار شارات الحالة (ON/OFF)", "Show Status Badges (ON/OFF)"), "true"},
                    {KEY_BROWSER_BOTTOM, Strings.t(ar, "شريط المتصفح في الأسفل (Arc Style)", "Bottom Browser Address Bar"), "false"},
                    {KEY_MONO_FONT, Strings.t(ar, "خط تقني أحادي (Nothing Mono)", "Monospace Technical Font"), "false"}
            };
            for (String[] tg : toggles) {
                boolean defVal = "true".equals(tg[2]);
                boolean on = sp.getBoolean(tg[0], defVal);
                LinearLayout row = UiKit.makeOptionRow(activity, tg[1],
                        on ? Strings.t(ar, "ظاهر / مفعّل", "Visible / ON") : Strings.t(ar, "مخفي / معطّل", "Hidden / OFF"),
                        on, UiKit.ACCENT_BLUE);
                row.setOnClickListener(v -> {
                    sp.edit().putString(KEY_ARCH_MODE, "custom").putBoolean(tg[0], !on).apply();
                    applyTheme(activity);
                    if (onThemeChanged != null) onThemeChanged.run();
                    render[0].run();
                });
                root.addView(row);
            }

            // Start Tab on Launch
            addHeader(activity, root, Strings.t(ar, "الشاشة الافتراضية عند فتح التطبيق", "Start Screen on Launch"));
            String curStart = sp.getString(KEY_START_TAB, "last");
            LinearLayout stRow = new LinearLayout(activity);
            stRow.setOrientation(LinearLayout.HORIZONTAL);
            String[][] startOpts = {
                    {"last", Strings.t(ar, "آخر تبويب", "Last")},
                    {"0", "Shield"},
                    {"1", "System"},
                    {"2", "Browser"},
                    {"4", "OSINT"}
            };
            for (int i = 0; i < startOpts.length; i++) {
                final String sv = startOpts[i][0];
                boolean sel = sv.equals(curStart);
                TextView chip = UiKit.makePill(activity, startOpts[i][1],
                        sel ? UiKit.ACCENT_GREEN : UiKit.BG_CARD_ALT,
                        sel ? Color.TRANSPARENT : UiKit.BORDER,
                        sel ? Color.WHITE : UiKit.TEXT_SUB, 9.5f, 10);
                chip.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                if (i < startOpts.length - 1) lp.setMarginEnd(UiKit.dp(activity, 4));
                chip.setOnClickListener(v -> {
                    sp.edit().putString(KEY_START_TAB, sv).apply();
                    applyTheme(activity);
                    render[0].run();
                });
                stRow.addView(chip, lp);
            }
            root.addView(stRow);

            // 2C. LAYOUT DENSITY (Clean / Standard / Dense)
            addHeader(activity, root, Strings.t(ar, "أسلوب تنظيم الواجهة (Layout Mode)", "Layout Clarity & Density"));
            LinearLayout denRow = new LinearLayout(activity);
            denRow.setOrientation(LinearLayout.HORIZONTAL);
            String[][] densities = {
                    {"clean", Strings.t(ar, "صافي (Clean)", "Clean")},
                    {"standard", Strings.t(ar, "متوازن", "Standard")},
                    {"dense", Strings.t(ar, "مكثف", "Dense")}
            };
            for (int i = 0; i < densities.length; i++) {
                final String dv = densities[i][0];
                boolean sel = dv.equals(density);
                TextView chip = UiKit.makePill(activity, densities[i][1],
                        sel ? UiKit.ACCENT_GREEN : UiKit.BG_CARD_ALT,
                        sel ? Color.TRANSPARENT : UiKit.BORDER,
                        sel ? Color.WHITE : UiKit.TEXT_SUB, 11f, 10);
                chip.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                if (i < densities.length - 1) lp.setMarginEnd(UiKit.dp(activity, 6));
                chip.setOnClickListener(v -> {
                    sp.edit().putString(KEY_DENSITY, dv).apply();
                    applyTheme(activity);
                    if (onThemeChanged != null) onThemeChanged.run();
                    render[0].run();
                });
                denRow.addView(chip, lp);
            }
            root.addView(denRow);

            // 3. THEME PRESETS (10 Styles)
            addHeader(activity, root, Strings.t(ar, "الأشكال والثيمات (10 أنماط)", "UI Theme Styles (10 Presets)"));
            String[][] presets = {
                    {"liquid_glass", "Liquid Glass (زجاج سائل)", Strings.t(ar, "شفافية زجاجية بحواف مائية مضيئة", "Translucent cyan-edged liquid glass")},
                    {"frosted_glass", "Frosted Glass (زجاج ضبابي)", Strings.t(ar, "بطاقات زجاجية ضبابية ناعمة", "Smoky frosted translucent cards")},
                    {"solid_carbon", "Solid Carbon (كربون صلب)", Strings.t(ar, "تصميم صلب صافي بدون شفافية", "Matte opaque carbon surfaces")},
                    {"material_you", "Material You (تكيّف أندرويد)", Strings.t(ar, "ألوان النظام الديناميكية", "Dynamic Android system tonal colors")},
                    {"m3_tonal", "Material 3 Tonal Dark", Strings.t(ar, "رمادي-أزرق عميق متوازن", "Layered deep slate containers")},
                    {"amoled", "AMOLED Pure Black", Strings.t(ar, "أسود نقي #000000 للبطارية", "True #000000 pitch-black OLED")},
                    {"obsidian", "Obsidian Glass", Strings.t(ar, "بطاقات شفافة ممتازة مع الخلفية", "Translucent glass over wallpaper")},
                    {"cyber_neon", "Cyber Neon", Strings.t(ar, "داكن تقني بحواف زمردية", "Cyber dark with emerald edges")},
                    {"nordic_slate", "Nordic Slate", Strings.t(ar, "أزرق رمادي هادئ", "Calm Nordic slate-blue")},
                    {"minimal_light", "Minimal Light (نهاري صافي)", Strings.t(ar, "واجهة بيضاء صافية للنهار", "Crisp daylight light theme")}
            };
            for (String[] p : presets) {
                boolean active = p[0].equals(preset);
                LinearLayout row = UiKit.makeOptionRow(activity, p[1], p[2], active, UiKit.ACCENT_BLUE);
                row.setOnClickListener(v -> {
                    sp.edit().putString(KEY_THEME_PRESET, p[0]).apply();
                    applyTheme(activity);
                    if (onThemeChanged != null) onThemeChanged.run();
                    render[0].run();
                });
                root.addView(row);
            }

            // 4. ACCENT COLOR
            addHeader(activity, root, Strings.t(ar, "لون التمييز الرئيسي (Accent Color)", "Primary Accent Color"));
            LinearLayout accRow = new LinearLayout(activity);
            accRow.setOrientation(LinearLayout.HORIZONTAL);
            String[][] accents = {
                    {"#3B82F6", Strings.t(ar, "أزرق", "Blue")},
                    {"#38BDF8", Strings.t(ar, "سماوي", "Cyan")},
                    {"#2DD4BF", Strings.t(ar, "فيروزي", "Teal")},
                    {"#A78BFA", Strings.t(ar, "بنفسجي", "Violet")},
                    {"#EF4444", Strings.t(ar, "قرمزي", "Red")},
                    {"#F59E0B", Strings.t(ar, "ذهبي", "Amber")}
            };
            for (int i = 0; i < accents.length; i++) {
                final String hex = accents[i][0];
                int col = Color.parseColor(hex);
                boolean sel = hex.equalsIgnoreCase(accent);
                TextView chip = UiKit.makePill(activity, accents[i][1],
                        sel ? col : UiKit.BG_CARD_ALT,
                        sel ? Color.WHITE : col,
                        sel ? Color.WHITE : col, 9.5f, 999);
                chip.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                if (i < accents.length - 1) lp.setMarginEnd(UiKit.dp(activity, 4));
                chip.setOnClickListener(v -> {
                    sp.edit().putString(KEY_ACCENT, hex).apply();
                    applyTheme(activity);
                    if (onThemeChanged != null) onThemeChanged.run();
                    render[0].run();
                });
                accRow.addView(chip, lp);
            }
            root.addView(accRow);

            // 5. CORNER RADIUS
            addHeader(activity, root, Strings.t(ar, "انحناء الحواف (Corner Geometry)", "Card Corner Geometry"));
            LinearLayout radRow = new LinearLayout(activity);
            radRow.setOrientation(LinearLayout.HORIZONTAL);
            String[][] rads = {
                    {"sharp", Strings.t(ar, "حادة", "Sharp")},
                    {"compact", Strings.t(ar, "مربعة", "Compact")},
                    {"medium", Strings.t(ar, "قياسي", "Standard")},
                    {"pill", Strings.t(ar, "زجاجية", "Liquid")}
            };
            for (int i = 0; i < rads.length; i++) {
                final String rv = rads[i][0];
                boolean sel = rv.equals(rad);
                TextView chip = UiKit.makePill(activity, rads[i][1],
                        sel ? UiKit.ACCENT_BLUE : UiKit.BG_CARD_ALT,
                        sel ? Color.TRANSPARENT : UiKit.BORDER,
                        sel ? Color.WHITE : UiKit.TEXT_SUB, 10.5f, 10);
                chip.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                if (i < rads.length - 1) lp.setMarginEnd(UiKit.dp(activity, 5));
                chip.setOnClickListener(v -> {
                    sp.edit().putString(KEY_RADIUS, rv).apply();
                    applyTheme(activity);
                    if (onThemeChanged != null) onThemeChanged.run();
                    render[0].run();
                });
                radRow.addView(chip, lp);
            }
            root.addView(radRow);

            // 6. IN-APP ICON STYLE & LAUNCHER ICON ALIASES
            addHeader(activity, root, Strings.t(ar, "أسلوب الأيقونات وأيقونة التطبيق", "Icon Style & App Launcher Icon"));
            LinearLayout icoRow = new LinearLayout(activity);
            icoRow.setOrientation(LinearLayout.HORIZONTAL);
            String[][] icoStyles = {
                    {"default", Strings.t(ar, "افتراضي", "Default")},
                    {"accent", Strings.t(ar, "ملوّن", "Accent")},
                    {"mono", Strings.t(ar, "أحادي", "Mono")}
            };
            for (int i = 0; i < icoStyles.length; i++) {
                final String iv = icoStyles[i][0];
                boolean sel = iv.equals(iconStyle);
                TextView chip = UiKit.makePill(activity, icoStyles[i][1],
                        sel ? UiKit.ACCENT_PURPLE : UiKit.BG_CARD_ALT,
                        sel ? Color.TRANSPARENT : UiKit.BORDER,
                        sel ? Color.WHITE : UiKit.TEXT_SUB, 10.5f, 10);
                chip.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                if (i < icoStyles.length - 1) lp.setMarginEnd(UiKit.dp(activity, 5));
                chip.setOnClickListener(v -> {
                    sp.edit().putString(KEY_ICON_STYLE, iv).apply();
                    applyTheme(activity);
                    if (onThemeChanged != null) onThemeChanged.run();
                    render[0].run();
                });
                icoRow.addView(chip, lp);
            }
            root.addView(icoRow);

            LinearLayout aliasRow = new LinearLayout(activity);
            aliasRow.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams alLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            alLp.topMargin = UiKit.dp(activity, 8);
            String[][] aliases = {
                    {".AliasCat", "Cat"},
                    {".AliasBrowser", "Web"},
                    {".AliasNotes", "Notes"},
                    {".AliasSystem", "Sys"},
                    {".AliasTerminal", "Term"}
            };
            for (int i = 0; i < aliases.length; i++) {
                final String cls = aliases[i][0];
                TextView chip = UiKit.makePill(activity, aliases[i][1],
                        UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.TEXT_MAIN, 10f, 10);
                chip.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                if (i < aliases.length - 1) lp.setMarginEnd(UiKit.dp(activity, 4));
                chip.setOnClickListener(v -> {
                    AppBrandingManager.switchLauncherAlias(activity, cls);
                    Toast.makeText(activity, Strings.t(ar, "تم تغيير أيقونة التطبيق: " + cls, "App icon switched: " + cls), Toast.LENGTH_SHORT).show();
                });
                aliasRow.addView(chip, lp);
            }
            root.addView(aliasRow, alLp);

            // 7. WALLPAPER
            addHeader(activity, root, Strings.t(ar, "خلفية التطبيق الداخلية (Wallpaper)", "Custom App Wallpaper"));
            LinearLayout wpRow = new LinearLayout(activity);
            wpRow.setOrientation(LinearLayout.HORIZONTAL);
            TextView pickWp = UiKit.makePill(activity,
                    Strings.t(ar, "اختيار صورة خلفية", "Pick Wallpaper"),
                    UiKit.ACCENT_BLUE, Color.TRANSPARENT, Color.WHITE, 11.5f, 10);
            pickWp.setGravity(Gravity.CENTER);
            pickWp.setOnClickListener(v -> {
                if (holder[0] != null) holder[0].dismiss();
                if (onPickWallpaper != null) onPickWallpaper.run();
            });
            LinearLayout.LayoutParams w1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.4f);
            w1.setMarginEnd(UiKit.dp(activity, 6));
            wpRow.addView(pickWp, w1);

            TextView clearWp = UiKit.makePill(activity,
                    Strings.t(ar, "إزالة الخلفية", "Reset BG"),
                    UiKit.BG_CARD_ALT, UiKit.BORDER, UiKit.ACCENT_DANGER, 11.5f, 10);
            clearWp.setGravity(Gravity.CENTER);
            clearWp.setOnClickListener(v -> {
                clearWallpaper(activity);
                if (onThemeChanged != null) onThemeChanged.run();
                Toast.makeText(activity, Strings.t(ar, "تمت إعادة الخلفية الافتراضية", "Default background restored"), Toast.LENGTH_SHORT).show();
                render[0].run();
            });
            wpRow.addView(clearWp, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            root.addView(wpRow);
        };

        render[0].run();
        holder[0] = UiKit.showStyledModal(
                activity,
                Strings.t(ar, "استوديو الشكل والمظهر (Appearance Studio)", "Appearance & Theme Studio"),
                Strings.t(ar, "معاينة حية، 10 ثيمات، الوضع الصافي، الأيقونات، ومتجر الثيمات",
                        "Live preview, 10 themes, Clean layout mode, icons & Theme Workshop"),
                root,
                Strings.t(ar, "تم", "Done")
        );
    }

    private static void addHeader(Context ctx, LinearLayout parent, String txt) {
        TextView tv = new TextView(ctx);
        tv.setText(txt);
        tv.setTextColor(UiKit.TEXT_MAIN);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setPadding(0, UiKit.dp(ctx, 10), 0, UiKit.dp(ctx, 6));
        parent.addView(tv);
    }
}
