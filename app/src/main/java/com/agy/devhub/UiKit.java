package com.agy.devhub;

import android.app.AlertDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Shared modern UI kit providing tactile RippleDrawables, smooth entrance animations,
 * and consistent dark-slate cards & modal sheets.
 */
public final class UiKit {

    public static int BG_CANVAS = Color.parseColor("#090817");
    public static int BG_BAR = Color.parseColor("#110F24");
    public static int BG_CARD = Color.parseColor("#17152C");
    public static int BG_CARD_ALT = Color.parseColor("#211E3D");
    public static int BORDER = Color.parseColor("#2C2750");
    public static int BORDER_STRONG = Color.parseColor("#473D80");
    public static int TEXT_MAIN = Color.parseColor("#F1F5F9");
    public static int TEXT_SUB = Color.parseColor("#94A3B8");
    public static int ACCENT_BLUE = Color.parseColor("#9333EA");
    public static int ACCENT_FIREFOX = Color.parseColor("#CBD5E1");
    public static int ACCENT_PURPLE = Color.parseColor("#B56AFF");
    public static int ACCENT_GREEN = Color.parseColor("#2DD4BF");
    public static int ACCENT_ORANGE = Color.parseColor("#F59E0B");
    public static int ACCENT_DANGER = Color.parseColor("#EF4444");
    public static int RIPPLE_LIGHT = Color.parseColor("#28FFFFFF");
    public static float RADIUS_SCALE = 1.0f;
    public static boolean CLEAN_MODE = false;
    public static String DENSITY_MODE = "standard"; // clean | standard | dense
    public static String ICON_STYLE = "default"; // default | accent | mono
    public static String ARCH_MODE = "custom"; // bento_modular | floating_zen | nothing_matrix | arc_browser | m3_expressive | custom
    public static String NAV_POS = "bottom"; // bottom | top | floating
    public static int GRID_COLS = 2; // 1 | 2 | 3
    public static boolean SHOW_SEARCH = true;
    public static boolean SHOW_STATUS_CARD = true;
    public static boolean SHOW_TAGS = true;
    public static boolean MONO_FONT = false;
    public static boolean BROWSER_BAR_BOTTOM = false;
    public static boolean BROWSER_COMPACT = false;
    public static boolean HAPTICS_ENABLED = true;
    public static String START_TAB = "last"; // last | 0 | 1 | 2 | 3 | 4
    public static boolean IS_GRADIENT_CANVAS = false;
    public static int GRADIENT_START = Color.parseColor("#E0C3FC");
    public static int GRADIENT_MID = Color.parseColor("#F5D0FE");
    public static int GRADIENT_END = Color.parseColor("#BAE6FD");
    public static boolean SEAMLESS_BARS = false;

    public static int scaledRadius(int baseDp) {
        if (baseDp >= 500) return baseDp;
        return Math.max(4, Math.round(baseDp * RADIUS_SCALE));
    }

    private UiKit() {
    }

    public static int dp(Context ctx, int value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                value,
                ctx.getResources().getDisplayMetrics()
        ));
    }

    public static Drawable rippleRound(Context ctx, int fillColor, int strokeColor, int radiusDp) {
        int r = dp(ctx, radiusDp);
        GradientDrawable content = new GradientDrawable();
        content.setColor(fillColor);
        content.setCornerRadius(r);
        if (strokeColor != Color.TRANSPARENT) {
            content.setStroke(dp(ctx, 1), strokeColor);
        }
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(Color.WHITE);
        mask.setCornerRadius(r);
        return new RippleDrawable(ColorStateList.valueOf(RIPPLE_LIGHT), content, mask);
    }

    public static LinearLayout makeCard(Context ctx, boolean clickable) {
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        int rad = scaledRadius(22);
        if (clickable) {
            card.setBackground(rippleRound(ctx, BG_CARD, BORDER, rad));
            card.setClickable(true);
            card.setFocusable(true);
        } else {
            GradientDrawable gd = new GradientDrawable();
            gd.setColor(BG_CARD);
            gd.setCornerRadius(dp(ctx, rad));
            gd.setStroke(dp(ctx, 1), BORDER);
            card.setBackground(gd);
        }
        int padDp = "clean".equals(DENSITY_MODE) ? 17 : ("dense".equals(DENSITY_MODE) ? 10 : 15);
        int p = dp(ctx, padDp);
        card.setPadding(p, p, p, p);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        lp.bottomMargin = dp(ctx, 10);
        card.setLayoutParams(lp);
        return card;
    }

    public static LinearLayout makeCard(Context ctx, int radiusDp, int padDp) {
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(BG_CARD);
        gd.setCornerRadius(dp(ctx, scaledRadius(radiusDp)));
        gd.setStroke(dp(ctx, 1), BORDER);
        card.setBackground(gd);
        int p = dp(ctx, padDp);
        card.setPadding(p, p, p, p);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        lp.bottomMargin = dp(ctx, 8);
        card.setLayoutParams(lp);
        return card;
    }

    public static LinearLayout makeExpressiveToggleCard(
            Context ctx,
            int iconResId,
            String title,
            String subLabel,
            boolean active,
            int activeBgColor,
            int activeAccentColor,
            Runnable onClick
    ) {
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        int fill = active ? activeBgColor : BG_CARD;
        int stroke = active ? activeAccentColor : BORDER;
        card.setBackground(rippleRound(ctx, fill, stroke, 22));
        int p = dp(ctx, 14);
        card.setPadding(p, dp(ctx, 13), p, dp(ctx, 13));
        card.setClickable(true);
        card.setFocusable(true);

        android.widget.ImageView iv = new android.widget.ImageView(ctx);
        iv.setImageResource(iconResId);
        iv.setColorFilter(active ? activeAccentColor : TEXT_SUB);
        card.addView(iv, new LinearLayout.LayoutParams(dp(ctx, 24), dp(ctx, 24)));

        TextView t = new TextView(ctx);
        t.setText(title);
        t.setTextColor(active ? Color.WHITE : TEXT_MAIN);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        t.setMaxLines(1);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tLp.topMargin = dp(ctx, 10);
        card.addView(t, tLp);

        if (subLabel != null && !subLabel.isEmpty()) {
            TextView s = new TextView(ctx);
            s.setText(subLabel);
            s.setTextColor(active ? activeAccentColor : TEXT_SUB);
            s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
            s.setMaxLines(1);
            card.addView(s);
        }

        // Material 3 Pill Switch Track Indicator
        LinearLayout track = new LinearLayout(ctx);
        track.setOrientation(LinearLayout.HORIZONTAL);
        track.setGravity(active ? (Gravity.CENTER_VERTICAL | Gravity.END) : (Gravity.CENTER_VERTICAL | Gravity.START));
        GradientDrawable trBg = new GradientDrawable();
        trBg.setColor(active ? activeAccentColor : BG_CARD_ALT);
        trBg.setCornerRadius(dp(ctx, 999));
        if (!active) trBg.setStroke(dp(ctx, 1), BORDER_STRONG);
        track.setBackground(trBg);
        track.setPadding(dp(ctx, 3), dp(ctx, 3), dp(ctx, 3), dp(ctx, 3));
        LinearLayout.LayoutParams trLp = new LinearLayout.LayoutParams(dp(ctx, 40), dp(ctx, 22));
        trLp.topMargin = dp(ctx, 10);
        track.setLayoutParams(trLp);

        View thumb = new View(ctx);
        GradientDrawable thBg = new GradientDrawable();
        thBg.setColor(active ? Color.parseColor("#0B1118") : TEXT_SUB);
        thBg.setCornerRadius(dp(ctx, 999));
        thumb.setBackground(thBg);
        track.addView(thumb, new LinearLayout.LayoutParams(dp(ctx, 16), dp(ctx, 16)));
        card.addView(track);

        card.setOnClickListener(v -> { if (onClick != null) onClick.run(); });
        return card;
    }

    public static TextView makePill(Context ctx, String text, int bgColor, int strokeColor, int fgColor, float sp, int radiusDp) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextColor(fgColor);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setGravity(Gravity.CENTER);
        tv.setBackground(rippleRound(ctx, bgColor, strokeColor, radiusDp));
        tv.setPadding(dp(ctx, 13), dp(ctx, 8), dp(ctx, 13), dp(ctx, 8));
        tv.setClickable(true);
        tv.setFocusable(true);
        return tv;
    }

    public static LinearLayout makeOptionRow(Context ctx, String title, String subtitle, boolean selected, int accentColor) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.VERTICAL);
        int fill = selected
                ? Color.argb(42, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor))
                : BG_CARD_ALT;
        int stroke = selected ? accentColor : BORDER;
        row.setBackground(rippleRound(ctx, fill, stroke, 14));
        row.setPadding(dp(ctx, 14), dp(ctx, 12), dp(ctx, 14), dp(ctx, 12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        lp.bottomMargin = dp(ctx, 8);
        row.setLayoutParams(lp);
        row.setClickable(true);
        row.setFocusable(true);

        TextView t = new TextView(ctx);
        t.setText(selected ? ("[ACTIVE] " + title) : title);
        t.setTextColor(TEXT_MAIN);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        row.addView(t);

        if (subtitle != null && !subtitle.isEmpty()) {
            TextView sub = new TextView(ctx);
            sub.setText(subtitle);
            sub.setTextColor(TEXT_SUB);
            sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            slp.topMargin = dp(ctx, 3);
            sub.setLayoutParams(slp);
            row.addView(sub);
        }
        return row;
    }

    public static void animateFadeSlide(View v) {
        v.animate().cancel();
        v.setAlpha(0f);
        v.setTranslationY(dp(v.getContext(), 10));
        v.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(190)
                .setInterpolator(new DecelerateInterpolator())
                .start();
    }

    public static AlertDialog showStyledModal(Context ctx, String title, String subtitle, View bodyView, String closeLabel) {
        LinearLayout wrapper = new LinearLayout(ctx);
        wrapper.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(BG_BAR);
        bg.setCornerRadius(dp(ctx, 26));
        bg.setStroke(dp(ctx, 1), BORDER);
        wrapper.setBackground(bg);
        int p = dp(ctx, 16);
        wrapper.setPadding(p, p, p, p);

        LinearLayout header = new LinearLayout(ctx);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout titleCol = new LinearLayout(ctx);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        titleCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView t = new TextView(ctx);
        t.setText(title);
        t.setTextColor(TEXT_MAIN);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        titleCol.addView(t);

        if (subtitle != null && !subtitle.isEmpty()) {
            TextView sub = new TextView(ctx);
            sub.setText(subtitle);
            sub.setTextColor(TEXT_SUB);
            sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            sub.setPadding(0, dp(ctx, 2), 0, 0);
            titleCol.addView(sub);
        }
        header.addView(titleCol);

        TextView closeBtn = makePill(ctx, closeLabel, BG_CARD_ALT, BORDER, TEXT_MAIN, 12f, 12);
        header.addView(closeBtn);
        wrapper.addView(header);

        View divider = new View(ctx);
        divider.setBackgroundColor(BORDER);
        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(ctx, 1)
        );
        dLp.topMargin = dp(ctx, 12);
        dLp.bottomMargin = dp(ctx, 12);
        divider.setLayoutParams(dLp);
        wrapper.addView(divider);

        ScrollView scroll = new ScrollView(ctx);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(bodyView);
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        wrapper.addView(scroll, sLp);

        AlertDialog dialog = new AlertDialog.Builder(ctx)
                .setView(wrapper)
                .create();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }
        closeBtn.setOnClickListener(v -> dialog.dismiss());
        dialog.show();
        return dialog;
    }

    public static LinearLayout makeModuleTile(
            Context ctx,
            int iconResId,
            String title,
            String subtitle,
            String tagText,
            int tagColor
    ) {
        LinearLayout tile = new LinearLayout(ctx);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setBackground(rippleRound(ctx, BG_CARD, BORDER, scaledRadius(16)));
        int p = dp(ctx, 12);
        tile.setPadding(p, dp(ctx, 11), p, dp(ctx, 11));
        tile.setClickable(true);
        tile.setFocusable(true);

        LinearLayout top = new LinearLayout(ctx);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        int badgeFill = withAlpha(tagColor, 28);
        int badgeStroke = withAlpha(tagColor, 72);
        int badgeTint = "mono".equals(ICON_STYLE) ? TEXT_MAIN : tagColor;
        android.widget.FrameLayout iconBox = makeIconBadge(
                ctx, iconResId, badgeFill, badgeStroke, badgeTint, 30);
        LinearLayout.LayoutParams ibLp = new LinearLayout.LayoutParams(dp(ctx, 30), dp(ctx, 30));
        ibLp.setMarginEnd(dp(ctx, 9));
        top.addView(iconBox, ibLp);

        LinearLayout titleCol = new LinearLayout(ctx);
        titleCol.setOrientation(LinearLayout.VERTICAL);

        TextView t = new TextView(ctx);
        t.setText(title);
        t.setTextColor(TEXT_MAIN);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        t.setMaxLines(1);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        titleCol.addView(t);

        if (subtitle != null && !subtitle.isEmpty()) {
            TextView sub = new TextView(ctx);
            sub.setText(subtitle);
            sub.setTextColor(TEXT_SUB);
            sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
            sub.setMaxLines(1);
            sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
            titleCol.addView(sub);
        }
        top.addView(titleCol, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        tile.addView(top);

        if (tagText != null && !tagText.isEmpty()) {
            TextView tag = makePill(ctx, tagText, withAlpha(tagColor, 24), withAlpha(tagColor, 70), tagColor, 9.5f, 999);
            tag.setGravity(Gravity.CENTER);
            tag.setPadding(dp(ctx, 8), dp(ctx, 3), dp(ctx, 8), dp(ctx, 3));
            LinearLayout.LayoutParams tgLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            tgLp.topMargin = dp(ctx, 9);
            tile.addView(tag, tgLp);
        }
        return tile;
    }

    public static android.widget.FrameLayout makeIconBadge(
            Context ctx, int iconResId, int bgColor, int strokeColor, int iconTint, int sizeDp
    ) {
        android.widget.FrameLayout box = new android.widget.FrameLayout(ctx);
        int sz = dp(ctx, sizeDp);
        box.setLayoutParams(new LinearLayout.LayoutParams(sz, sz));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(bgColor);
        bg.setCornerRadius(dp(ctx, 9));
        if (strokeColor != Color.TRANSPARENT) {
            bg.setStroke(dp(ctx, 1), strokeColor);
        }
        box.setBackground(bg);

        android.widget.ImageView iv = new android.widget.ImageView(ctx);
        iv.setImageResource(iconResId);
        iv.setColorFilter(iconTint);
        int iconSz = dp(ctx, Math.round(sizeDp * 0.56f));
        android.widget.FrameLayout.LayoutParams ivLp = new android.widget.FrameLayout.LayoutParams(
                iconSz, iconSz, Gravity.CENTER);
        box.addView(iv, ivLp);
        return box;
    }

    public static LinearLayout makeCleanSwitchRow(
            Context ctx, int iconResId, String title, String subtitle, boolean enabled, Runnable onToggle
    ) {
        LinearLayout card = makeCard(ctx, true);
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        android.widget.FrameLayout badge = makeIconBadge(
                ctx, iconResId,
                enabled ? Color.parseColor("#112824") : BG_CARD_ALT,
                enabled ? ACCENT_GREEN : BORDER,
                enabled ? ACCENT_GREEN : TEXT_SUB,
                34);
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(dp(ctx, 34), dp(ctx, 34));
        bLp.setMarginEnd(dp(ctx, 12));
        badge.setLayoutParams(bLp);
        row.addView(badge);

        LinearLayout info = new LinearLayout(ctx);
        info.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        iLp.setMarginEnd(dp(ctx, 10));
        info.setLayoutParams(iLp);

        TextView t = new TextView(ctx);
        t.setText(title);
        t.setTextColor(TEXT_MAIN);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        info.addView(t);

        if (subtitle != null && !subtitle.isEmpty()) {
            TextView d = new TextView(ctx);
            d.setText(subtitle);
            d.setTextColor(TEXT_SUB);
            d.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            dLp.topMargin = dp(ctx, 2);
            d.setLayoutParams(dLp);
            info.addView(d);
        }
        row.addView(info);

        TextView statePill = makePill(ctx, enabled ? "ON" : "OFF",
                enabled ? Color.parseColor("#103025") : BG_CARD_ALT,
                enabled ? ACCENT_GREEN : BORDER,
                enabled ? ACCENT_GREEN : TEXT_SUB,
                10.5f, 8);
        statePill.setPadding(dp(ctx, 10), dp(ctx, 5), dp(ctx, 10), dp(ctx, 5));
        row.addView(statePill);

        card.addView(row);
        card.setOnClickListener(v -> { if (onToggle != null) onToggle.run(); });
        statePill.setOnClickListener(v -> { if (onToggle != null) onToggle.run(); });
        return card;
    }

    public static LinearLayout makeBottomNavTab(Context ctx, int iconResId, String label) {
        LinearLayout tab = new LinearLayout(ctx);
        tab.setOrientation(LinearLayout.VERTICAL);
        tab.setGravity(Gravity.CENTER);
        tab.setClickable(true);
        tab.setFocusable(true);
        tab.setPadding(dp(ctx, 2), dp(ctx, 3), dp(ctx, 2), dp(ctx, 3));
        tab.setBackground(rippleRound(ctx, Color.TRANSPARENT, Color.TRANSPARENT, 14));

        android.widget.FrameLayout pillWrap = new android.widget.FrameLayout(ctx);
        pillWrap.setPadding(dp(ctx, 11), dp(ctx, 3), dp(ctx, 11), dp(ctx, 3));
        android.widget.ImageView iv = new android.widget.ImageView(ctx);
        iv.setImageResource(iconResId);
        android.widget.FrameLayout.LayoutParams ivLp = new android.widget.FrameLayout.LayoutParams(
                dp(ctx, 16), dp(ctx, 16), Gravity.CENTER);
        pillWrap.addView(iv, ivLp);
        tab.addView(pillWrap, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView tv = new TextView(ctx);
        tv.setText(label);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tLp.topMargin = dp(ctx, 1);
        tv.setLayoutParams(tLp);
        tab.addView(tv);
        return tab;
    }

    public static void styleBottomNavTab(LinearLayout tab, boolean active) {
        if (tab == null || tab.getChildCount() < 2) return;
        android.widget.FrameLayout pillWrap = (android.widget.FrameLayout) tab.getChildAt(0);
        android.widget.ImageView iv = (android.widget.ImageView) pillWrap.getChildAt(0);
        TextView tv = (TextView) tab.getChildAt(1);
        iv.setColorFilter(active ? ACCENT_BLUE : TEXT_SUB);
        tv.setTextColor(active ? TEXT_MAIN : TEXT_SUB);
        GradientDrawable pillBg = new GradientDrawable();
        int pillTint = Color.argb(64, Color.red(ACCENT_BLUE), Color.green(ACCENT_BLUE), Color.blue(ACCENT_BLUE));
        pillBg.setColor(active ? pillTint : Color.TRANSPARENT);
        pillBg.setCornerRadius(dp(tab.getContext(), 999));
        pillWrap.setBackground(pillBg);
    }

    public static android.widget.ImageView makeToolbarVectorIcon(Context ctx, int iconResId) {
        android.widget.ImageView iv = new android.widget.ImageView(ctx);
        iv.setImageResource(iconResId);
        iv.setColorFilter(TEXT_MAIN);
        iv.setScaleType(android.widget.ImageView.ScaleType.CENTER_INSIDE);
        iv.setBackground(rippleRound(ctx, Color.TRANSPARENT, Color.TRANSPARENT, 8));
        int h = dp(ctx, 8);
        int v = dp(ctx, 7);
        iv.setPadding(h, v, h, v);
        iv.setClickable(true);
        iv.setFocusable(true);
        return iv;
    }

    public static int withAlpha(int color, int alpha255) {
        return Color.argb(alpha255, Color.red(color), Color.green(color), Color.blue(color));
    }

    public static android.widget.FrameLayout makeIconBadge(Context ctx, int iconResId, int accentColor, int boxDp, int iconDp) {
        android.widget.FrameLayout box = new android.widget.FrameLayout(ctx);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(withAlpha(accentColor, 36));
        bg.setCornerRadius(dp(ctx, 10));
        bg.setStroke(dp(ctx, 1), withAlpha(accentColor, 64));
        box.setBackground(bg);

        android.widget.ImageView iv = new android.widget.ImageView(ctx);
        iv.setImageResource(iconResId);
        iv.setColorFilter(accentColor);
        android.widget.FrameLayout.LayoutParams lp = new android.widget.FrameLayout.LayoutParams(
                dp(ctx, iconDp), dp(ctx, iconDp), Gravity.CENTER);
        box.addView(iv, lp);
        box.setLayoutParams(new LinearLayout.LayoutParams(dp(ctx, boxDp), dp(ctx, boxDp)));
        return box;
    }

    public static LinearLayout makeModernMenuRow(
            Context ctx,
            int iconResId,
            int accentColor,
            String title,
            String subtitle,
            Runnable onClick
    ) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(rippleRound(ctx, BG_CARD, BORDER, 14));
        row.setPadding(dp(ctx, 11), dp(ctx, 10), dp(ctx, 12), dp(ctx, 10));
        row.setClickable(true);
        row.setFocusable(true);

        android.widget.FrameLayout badge = makeIconBadge(ctx, iconResId, accentColor, 34, 17);
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(dp(ctx, 34), dp(ctx, 34));
        bLp.setMarginEnd(dp(ctx, 11));
        row.addView(badge, bLp);

        LinearLayout textCol = new LinearLayout(ctx);
        textCol.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(ctx);
        t.setText(title);
        t.setTextColor(TEXT_MAIN);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        textCol.addView(t);

        if (subtitle != null && !subtitle.isEmpty()) {
            TextView s = new TextView(ctx);
            s.setText(subtitle);
            s.setTextColor(TEXT_SUB);
            s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
            s.setMaxLines(1);
            s.setEllipsize(android.text.TextUtils.TruncateAt.END);
            s.setPadding(0, dp(ctx, 1), 0, 0);
            textCol.addView(s);
        }
        row.addView(textCol, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        android.widget.ImageView chev = new android.widget.ImageView(ctx);
        chev.setImageResource(R.drawable.ic_vec_chevron_down);
        chev.setRotation(-90f);
        chev.setColorFilter(TEXT_SUB);
        chev.setAlpha(0.65f);
        row.addView(chev, new LinearLayout.LayoutParams(dp(ctx, 15), dp(ctx, 15)));

        row.setOnClickListener(v -> {
            if (HAPTICS_ENABLED) v.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
            if (onClick != null) onClick.run();
        });
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rLp.bottomMargin = dp(ctx, 6);
        row.setLayoutParams(rLp);
        return row;
    }

    public static LinearLayout makeModernToggleRow(
            Context ctx,
            int iconResId,
            int accentColor,
            String title,
            String subtitle,
            boolean active,
            Runnable onToggle
    ) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(rippleRound(ctx,
                active ? withAlpha(accentColor, 20) : BG_CARD,
                active ? withAlpha(accentColor, 95) : BORDER,
                14));
        row.setPadding(dp(ctx, 11), dp(ctx, 9), dp(ctx, 11), dp(ctx, 9));
        row.setClickable(true);
        row.setFocusable(true);

        android.widget.FrameLayout badge = makeIconBadge(ctx, iconResId, active ? accentColor : TEXT_SUB, 32, 16);
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(dp(ctx, 32), dp(ctx, 32));
        bLp.setMarginEnd(dp(ctx, 10));
        row.addView(badge, bLp);

        LinearLayout textCol = new LinearLayout(ctx);
        textCol.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(ctx);
        t.setText(title);
        t.setTextColor(TEXT_MAIN);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        textCol.addView(t);

        if (subtitle != null && !subtitle.isEmpty()) {
            TextView s = new TextView(ctx);
            s.setText(subtitle);
            s.setTextColor(TEXT_SUB);
            s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
            s.setMaxLines(1);
            s.setEllipsize(android.text.TextUtils.TruncateAt.END);
            textCol.addView(s);
        }
        row.addView(textCol, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        // Modern M3 pill switch track + thumb
        android.widget.FrameLayout track = new android.widget.FrameLayout(ctx);
        GradientDrawable trackBg = new GradientDrawable();
        trackBg.setCornerRadius(dp(ctx, 999));
        trackBg.setColor(active ? accentColor : BG_CARD_ALT);
        trackBg.setStroke(dp(ctx, 1), active ? accentColor : BORDER_STRONG);
        track.setBackground(trackBg);
        track.setPadding(dp(ctx, 3), dp(ctx, 3), dp(ctx, 3), dp(ctx, 3));

        View thumb = new View(ctx);
        GradientDrawable thumbBg = new GradientDrawable();
        thumbBg.setShape(GradientDrawable.OVAL);
        thumbBg.setColor(active ? Color.WHITE : TEXT_SUB);
        thumb.setBackground(thumbBg);
        android.widget.FrameLayout.LayoutParams thLp = new android.widget.FrameLayout.LayoutParams(
                dp(ctx, 16), dp(ctx, 16), active ? Gravity.END | Gravity.CENTER_VERTICAL : Gravity.START | Gravity.CENTER_VERTICAL);
        track.addView(thumb, thLp);
        row.addView(track, new LinearLayout.LayoutParams(dp(ctx, 42), dp(ctx, 22)));

        row.setOnClickListener(v -> {
            if (HAPTICS_ENABLED) v.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
            if (onToggle != null) onToggle.run();
        });
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rLp.bottomMargin = dp(ctx, 6);
        row.setLayoutParams(rLp);
        return row;
    }

    public static LinearLayout makeModernAccordion(
            Context ctx,
            LinearLayout parent,
            int iconResId,
            int accentColor,
            String title,
            boolean startExpanded
    ) {
        LinearLayout hdr = new LinearLayout(ctx);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        hdr.setBackground(rippleRound(ctx, BG_CARD_ALT, BORDER, 14));
        hdr.setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 10));
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        hLp.topMargin = dp(ctx, 8);
        hLp.bottomMargin = dp(ctx, 4);
        hdr.setLayoutParams(hLp);

        android.widget.FrameLayout badge = makeIconBadge(ctx, iconResId, accentColor, 28, 15);
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(dp(ctx, 28), dp(ctx, 28));
        bLp.setMarginEnd(dp(ctx, 10));
        hdr.addView(badge, bLp);

        TextView tv = new TextView(ctx);
        tv.setText(title);
        tv.setTextColor(TEXT_MAIN);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        hdr.addView(tv, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        android.widget.ImageView chev = new android.widget.ImageView(ctx);
        chev.setImageResource(R.drawable.ic_vec_chevron_down);
        chev.setColorFilter(accentColor);
        chev.setRotation(startExpanded ? 180f : 0f);
        hdr.addView(chev, new LinearLayout.LayoutParams(dp(ctx, 18), dp(ctx, 18)));

        LinearLayout content = new LinearLayout(ctx);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setVisibility(startExpanded ? View.VISIBLE : View.GONE);
        content.setPadding(dp(ctx, 2), dp(ctx, 2), dp(ctx, 2), dp(ctx, 4));

        hdr.setOnClickListener(v -> {
            boolean show = content.getVisibility() != View.VISIBLE;
            content.setVisibility(show ? View.VISIBLE : View.GONE);
            chev.animate().rotation(show ? 180f : 0f).setDuration(180).start();
        });

        parent.addView(hdr);
        parent.addView(content);
        return content;
    }
}
