/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.settings.exynos;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Base of the Battery health and Extreme Charging Mode pages: an edge-to-edge page with a
 * big title that hands over to a small one in the top bar while scrolling, like
 * Performance. Colours come from the wallpaper (Material You); every animation follows
 * "Remove animations".
 */
abstract class PageActivity extends Activity {

    static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    /** Material 3 colour roles of the current wallpaper colours and theme. */
    static final class C {
        final boolean night;
        final int bg, card, cardHigh, onSurface, onSurfaceVariant, outline, outlineVariant;
        final int primary, onPrimary, primaryContainer, onPrimaryContainer;
        final int secondaryContainer, onSecondaryContainer;
        final int tertiary, tertiaryContainer, onTertiaryContainer;
        final int error, errorContainer, onErrorContainer;

        C(Context c) {
            night = (c.getResources().getConfiguration().uiMode
                    & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
            bg = pick(c, android.R.color.system_surface_container_light, android.R.color.system_surface_dark);
            card = pick(c, android.R.color.system_surface_container_lowest_light,
                    android.R.color.system_surface_container_dark);
            cardHigh = pick(c, android.R.color.system_surface_container_high_light,
                    android.R.color.system_surface_container_highest_dark);
            onSurface = pick(c, android.R.color.system_on_surface_light, android.R.color.system_on_surface_dark);
            onSurfaceVariant = pick(c, android.R.color.system_on_surface_variant_light,
                    android.R.color.system_on_surface_variant_dark);
            outline = pick(c, android.R.color.system_outline_light, android.R.color.system_outline_dark);
            outlineVariant = pick(c, android.R.color.system_outline_variant_light,
                    android.R.color.system_outline_variant_dark);
            primary = pick(c, android.R.color.system_primary_light, android.R.color.system_primary_dark);
            onPrimary = pick(c, android.R.color.system_on_primary_light, android.R.color.system_on_primary_dark);
            primaryContainer = pick(c, android.R.color.system_primary_container_light,
                    android.R.color.system_primary_container_dark);
            onPrimaryContainer = pick(c, android.R.color.system_on_primary_container_light,
                    android.R.color.system_on_primary_container_dark);
            secondaryContainer = pick(c, android.R.color.system_secondary_container_light,
                    android.R.color.system_secondary_container_dark);
            onSecondaryContainer = pick(c, android.R.color.system_on_secondary_container_light,
                    android.R.color.system_on_secondary_container_dark);
            tertiary = pick(c, android.R.color.system_tertiary_light, android.R.color.system_tertiary_dark);
            tertiaryContainer = pick(c, android.R.color.system_tertiary_container_light,
                    android.R.color.system_tertiary_container_dark);
            onTertiaryContainer = pick(c, android.R.color.system_on_tertiary_container_light,
                    android.R.color.system_on_tertiary_container_dark);
            error = pick(c, android.R.color.system_error_light, android.R.color.system_error_dark);
            errorContainer = pick(c, android.R.color.system_error_container_light,
                    android.R.color.system_error_container_dark);
            onErrorContainer = pick(c, android.R.color.system_on_error_container_light,
                    android.R.color.system_on_error_container_dark);
        }

        private int pick(Context c, int light, int dark) {
            return c.getColor(night ? dark : light);
        }
    }

    protected C mC;
    protected FrameLayout mRoot;
    protected ScrollView mScroll;
    protected LinearLayout mContent;
    private View mTopBar;
    private TextView mTopTitle, mBigTitle;

    /** The page's title. */
    protected abstract int titleRes();

    /** Adds the page's views to mContent. */
    protected abstract void buildContent();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mC = new C(this);
        getWindow().setBackgroundDrawable(new ColorDrawable(mC.bg));
        buildPage();
        setContentView(mRoot);
        final WindowInsetsController wic = getWindow().getInsetsController();
        if (wic != null) {
            final int light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                    | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            wic.setSystemBarsAppearance(mC.night ? 0 : light, light);
        }
    }

    private void buildPage() {
        mRoot = new FrameLayout(this);
        mScroll = new ScrollView(this);
        mScroll.setClipToPadding(false);
        mScroll.setVerticalScrollBarEnabled(false);
        mContent = new LinearLayout(this);
        mContent.setOrientation(LinearLayout.VERTICAL);
        mScroll.addView(mContent, new ScrollView.LayoutParams(MATCH, WRAP));
        mRoot.addView(mScroll, new FrameLayout.LayoutParams(MATCH, MATCH));

        final View topSpace = new View(this);
        mContent.addView(topSpace, lp(MATCH, dp(64)));
        mBigTitle = text(36, mC.onSurface, Ver.SEVENTEEN ? 650 : 500, Ver.SEVENTEEN ? 100f : 108f);
        mBigTitle.setText(titleRes());
        mBigTitle.setPadding(dp(24), dp(12), dp(24), dp(20));
        mContent.addView(mBigTitle, lp(MATCH, WRAP));

        buildContent();

        final LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        final LinearLayout inner = new LinearLayout(this);
        inner.setGravity(Gravity.CENTER_VERTICAL);
        inner.setPadding(dp(8), 0, dp(16), 0);
        final ImageView back = new ImageView(this);
        back.setImageDrawable(new PerfWidgets.IconDrawable(PerfWidgets.ICON_BACK, mC.onSurface));
        back.setPadding(dp(12), dp(12), dp(12), dp(12));
        back.setBackground(ripple(shape(Color.TRANSPARENT, dp(24)), dp(24)));
        back.setContentDescription(getString(R.string.perf_back));
        back.setOnClickListener(v -> finish());
        inner.addView(back, lp(dp(48), dp(48)));
        mTopTitle = text(22, mC.onSurface, Ver.SEVENTEEN ? 600 : 500, 100f);
        mTopTitle.setText(titleRes());
        mTopTitle.setPadding(dp(8), 0, 0, 0);
        mTopTitle.setAlpha(0f);
        inner.addView(mTopTitle);
        bar.addView(inner, lp(MATCH, dp(64)));
        mTopBar = bar;
        mRoot.addView(bar, new FrameLayout.LayoutParams(MATCH, WRAP, Gravity.TOP));

        mScroll.setOnScrollChangeListener((v, x, y, ox, oy) -> {
            final float start = mBigTitle.getTop() + mBigTitle.getHeight() * 0.5f - mTopBar.getHeight();
            mTopTitle.setAlpha(Math.max(0f, Math.min(1f, (y - start) / dp(24))));
            mTopBar.setBackgroundColor(PerfWidgets.withAlpha(mC.bg, Math.min(1f, y / (float) dp(16))));
        });
        mRoot.setOnApplyWindowInsetsListener((v, insets) -> {
            final android.graphics.Insets bars = insets.getInsets(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            mTopBar.setPadding(bars.left, bars.top, bars.right, 0);
            topSpace.getLayoutParams().height = dp(64) + bars.top;
            topSpace.requestLayout();
            mContent.setPadding(bars.left, 0, bars.right, bars.bottom + dp(32));
            return WindowInsets.CONSUMED;
        });
    }

    // ---- helpers ---------------------------------------------------------------------

    int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                getResources().getDisplayMetrics()));
    }

    TextView text(float sp, int color, int weight, float width) {
        final TextView t = new TextView(this);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setTypeface(Typeface.create(Typeface.DEFAULT, weight, false));
        if (width != 100f) t.setFontVariationSettings("'wdth' " + width);
        return t;
    }

    static GradientDrawable shape(int color, float radius) {
        final GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radius);
        return d;
    }

    Drawable ripple(Drawable content, float radius) {
        final int ripple = PerfWidgets.withAlpha(mC.onSurface, 0.12f);
        return new RippleDrawable(ColorStateList.valueOf(ripple), content, shape(Color.WHITE, radius));
    }

    LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    LinearLayout.LayoutParams lpMargins(int w, int h, int l, int t, int r, int b) {
        final LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(dp(l), dp(t), dp(r), dp(b));
        return p;
    }

    TextView header(int res) {
        final TextView t = text(14, mC.primary, 600, 100f);
        t.setText(res);
        t.setLetterSpacing(0.015f);
        t.setPadding(dp(32), dp(28), dp(32), dp(10));
        return t;
    }

    /** The big coloured card at the top of a page. */
    LinearLayout hero() {
        final LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setBackground(shape(mC.card, dp(Ver.SEVENTEEN ? 36 : 32)));
        card.setPadding(dp(20), dp(16), dp(20), dp(22));
        card.setLayoutParams(lpMargins(MATCH, WRAP, 16, 0, 16, 0));
        return card;
    }

    /** A card whose body opens and closes under its title (with a turning chevron). */
    LinearLayout expandable(int titleRes, View body, boolean open) {
        final LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(shape(mC.card, dp(28)));
        card.setLayoutParams(lpMargins(MATCH, WRAP, 16, 12, 16, 0));
        final LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(20), dp(18), dp(16), dp(18));
        head.setBackground(ripple(shape(Color.TRANSPARENT, dp(28)), dp(28)));
        final TextView t = text(17, mC.onSurface, Ver.SEVENTEEN ? 600 : 500, 100f);
        t.setText(titleRes);
        head.addView(t, new LinearLayout.LayoutParams(0, WRAP, 1f));
        final ImageView chev = new ImageView(this);
        chev.setImageDrawable(new PerfWidgets.IconDrawable("M6 9l6 6 6-6", mC.onSurfaceVariant));
        chev.setRotation(open ? 180f : 0f);
        head.addView(chev, lp(dp(24), dp(24)));
        card.addView(head);
        body.setPadding(dp(20), 0, dp(20), dp(20));
        body.setVisibility(open ? View.VISIBLE : View.GONE);
        card.addView(body, lp(MATCH, WRAP));
        head.setOnClickListener(v -> {
            final boolean show = body.getVisibility() != View.VISIBLE;
            if (PerfWidgets.motionOn()) {
                chev.animate().rotation(show ? 180f : 0f).setDuration(300)
                        .setInterpolator(PerfWidgets.EMPHASIZED).start();
            } else {
                chev.setRotation(show ? 180f : 0f);
            }
            body.setVisibility(show ? View.VISIBLE : View.GONE);
            if (show && PerfWidgets.motionOn()) {
                body.setAlpha(0f);
                body.setTranslationY(-dp(8));
                body.animate().alpha(1f).translationY(0f).setDuration(320)
                        .setInterpolator(PerfWidgets.EMPHASIZED).start();
            }
        });
        return card;
    }

    /** One "label    value" line. */
    View keyValue(String key, String value) {
        final LinearLayout l = new LinearLayout(this);
        l.setPadding(0, dp(12), 0, dp(12));
        final TextView k = text(15, mC.onSurface, 400, 100f);
        k.setText(key);
        l.addView(k, new LinearLayout.LayoutParams(0, WRAP, 1f));
        final TextView v = text(15, mC.onSurfaceVariant, 400, 100f);
        v.setText(value);
        v.setGravity(Gravity.END);
        v.setFontFeatureSettings("tnum");
        l.addView(v, new LinearLayout.LayoutParams(0, WRAP, 1.2f));
        return l;
    }

    /** Small print under the page, with an info symbol. */
    View footer(String s) {
        final LinearLayout line = new LinearLayout(this);
        line.setPadding(dp(32), dp(24), dp(32), 0);
        final ImageView i = new ImageView(this);
        i.setImageDrawable(new PerfWidgets.IconDrawable(
                "M12 22a10 10 0 1 1 0-20 10 10 0 0 1 0 20zM12 16v-5M12 8h.01", mC.onSurfaceVariant));
        line.addView(i, lp(dp(20), dp(20)));
        final TextView t = text(13.5f, mC.onSurfaceVariant, 400, 100f);
        t.setText(s);
        t.setLineSpacing(dp(2), 1f);
        t.setPadding(dp(12), 0, 0, 0);
        line.addView(t, new LinearLayout.LayoutParams(0, WRAP, 1f));
        return line;
    }

    /** A filled button (Android 17: a rounded square, Android 16: a pill). */
    TextView button(int bg, int fg) {
        final TextView b = text(16, fg, 600, 100f);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(28), 0, dp(28), 0);
        b.setBackground(ripple(shape(bg, dp(Ver.SEVENTEEN ? 16 : 28)), dp(Ver.SEVENTEEN ? 16 : 28)));
        b.setOnTouchListener((v, e) -> {
            final int a = e.getAction();
            if (a == android.view.MotionEvent.ACTION_DOWN || a == android.view.MotionEvent.ACTION_UP
                    || a == android.view.MotionEvent.ACTION_CANCEL) {
                final float s = a == android.view.MotionEvent.ACTION_DOWN ? 0.95f : 1f;
                v.animate().scaleX(s).scaleY(s).setDuration(180).setInterpolator(PerfWidgets.SPRING).start();
            }
            return false;
        });
        return b;
    }

    /** Lets a value glide (spring) and calls back on every frame. */
    static ValueAnimator glide(float from, float to, long ms, ValueAnimator.AnimatorUpdateListener l) {
        final ValueAnimator a = ValueAnimator.ofFloat(from, to);
        a.setDuration(ms);
        a.setInterpolator(PerfWidgets.SPRING_SOFT);
        a.addUpdateListener(l);
        return a;
    }
}
