/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.settings.exynos;

import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Shared parts of the Dolby pages: grouped rows (big corners at the ends of a group, small
 * between), switch rows, sliders, menus and choice chips. Each page rebuilds its content
 * when the engine reports a change, so everything shown always matches what's applied.
 */
abstract class DolbyPage extends PageActivity {

    protected DolbyEngine mEngine;
    private final Runnable mRefresh = this::refresh;

    @Override
    protected void onCreate(android.os.Bundle savedInstanceState) {
        mEngine = DolbyEngine.get(this);
        super.onCreate(savedInstanceState);
    }

    @Override
    protected void onResume() {
        super.onResume();
        mEngine.addListener(mRefresh);
        refresh();
    }

    @Override
    protected void onPause() {
        mEngine.removeListener(mRefresh);
        super.onPause();
    }

    /** Updates what's on screen from the engine. */
    protected abstract void refresh();

    protected int profile() {
        return mEngine.profile();
    }

    // ---- groups and rows -------------------------------------------------------------

    /** Rows stacked into one rounded group. */
    LinearLayout group(View... rows) {
        final LinearLayout g = new LinearLayout(this);
        g.setOrientation(LinearLayout.VERTICAL);
        g.setLayoutParams(lpMargins(MATCH, WRAP, 16, 0, 16, 0));
        final List<View> shown = new ArrayList<>();
        for (View v : rows) if (v != null) shown.add(v);
        for (int i = 0; i < shown.size(); i++) {
            final View v = shown.get(i);
            final float big = dp(Ver.SEVENTEEN ? 28 : 24), small = dp(Ver.SEVENTEEN ? 8 : 4);
            final float top = i == 0 ? big : small, bottom = i == shown.size() - 1 ? big : small;
            final GradientDrawable bg = new GradientDrawable();
            bg.setColor(mC.card);
            bg.setCornerRadii(new float[] {top, top, top, top, bottom, bottom, bottom, bottom});
            if (v.isClickable()) {
                v.setBackground(new android.graphics.drawable.RippleDrawable(
                        android.content.res.ColorStateList.valueOf(PerfWidgets.withAlpha(mC.onSurface, .12f)),
                        bg, bg));
            } else {
                v.setBackground(bg);
            }
            g.addView(v, lpMargins(MATCH, WRAP, 0, i == 0 ? 0 : 2, 0, 0));
        }
        return g;
    }

    /** Section title in the accent colour. */
    TextView title(int res) {
        return header(res);
    }

    TextView caption(CharSequence s) {
        final TextView t = text(14, mC.onSurfaceVariant, 400, 100f);
        t.setText(s);
        t.setLineSpacing(dp(2), 1f);
        t.setPadding(dp(28), 0, dp(28), dp(12));
        return t;
    }

    ImageView tintedIcon(String path, int bg, int fg) {
        final ImageView v = new ImageView(this);
        v.setImageDrawable(new FilledIcon(path, fg));
        v.setPadding(dp(10), dp(10), dp(10), dp(10));
        final GradientDrawable d = new GradientDrawable();
        d.setColor(bg);
        d.setCornerRadius(dp(Ver.SEVENTEEN ? 14 : 20));
        v.setBackground(d);
        return v;
    }

    /** title / summary row with an optional icon, chevron or switch on the end. */
    LinearLayout row(String icon, CharSequence title, CharSequence summary, View end,
            View.OnClickListener click) {
        final LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(14), dp(16), dp(14));
        row.setMinimumHeight(dp(72));
        if (icon != null) {
            final ImageView ic = tintedIcon(icon, mC.secondaryContainer, mC.onSecondaryContainer);
            row.addView(ic, lpMargins(dp(40), dp(40), 0, 0, 16, 0));
        }
        final LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        final TextView t = text(17, mC.onSurface, Ver.SEVENTEEN ? 600 : 500, 100f);
        t.setText(title);
        col.addView(t);
        if (summary != null) {
            final TextView s = text(14, mC.onSurfaceVariant, 400, 100f);
            s.setText(summary);
            s.setLineSpacing(dp(1), 1f);
            col.addView(s);
        }
        row.addView(col, new LinearLayout.LayoutParams(0, WRAP, 1f));
        if (end != null) row.addView(end);
        if (click != null) {
            row.setClickable(true);
            row.setOnClickListener(click);
        }
        return row;
    }

    View chevron() {
        final ImageView v = new ImageView(this);
        v.setImageDrawable(new PerfWidgets.IconDrawable("M9 6l6 6-6 6", mC.onSurfaceVariant));
        v.setLayoutParams(lp(dp(24), dp(24)));
        return v;
    }

    interface OnToggle {
        void onToggle(boolean on);
    }

    LinearLayout switchRow(String icon, int title, int summary, boolean on, OnToggle t) {
        final Switch sw = new Switch(this);
        sw.setChecked(on);
        sw.setOnCheckedChangeListener((b, v) -> t.onToggle(v));
        final LinearLayout r = row(icon, getString(title), summary == 0 ? null : getString(summary), sw,
                v -> sw.toggle());
        sw.setContentDescription(getString(title));
        return r;
    }

    interface Fmt {
        String fmt(float v);
    }

    /** A labelled slider block (label on the left, value on the right). */
    LinearLayout slider(int label, float min, float max, float step, float value, Fmt fmt,
            boolean centered, DolbyWidgets.OnSlide onSlide) {
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(12), dp(18), dp(8));
        final LinearLayout head = new LinearLayout(this);
        final TextView l = text(15, mC.onSurface, 500, 100f);
        if (label != 0) l.setText(label);
        head.addView(l, new LinearLayout.LayoutParams(0, WRAP, 1f));
        final TextView v = text(14, Ver.SEVENTEEN ? mC.onTertiaryContainer : mC.onPrimaryContainer, 600, 100f);
        v.setPadding(dp(10), dp(2), dp(10), dp(2));
        final GradientDrawable chip = new GradientDrawable();
        chip.setColor(Ver.SEVENTEEN ? mC.tertiaryContainer : mC.primaryContainer);
        chip.setCornerRadius(dp(10));
        v.setBackground(chip);
        v.setFontFeatureSettings("tnum");
        v.setText(fmt.fmt(value));
        head.addView(v);
        box.addView(head);
        final DolbyWidgets.Slider s = new DolbyWidgets.Slider(this, mC);
        s.setRange(min, max, step, centered);
        s.setValue(value);
        if (label != 0) s.setContentDescription(getString(label));
        s.setOnSlide((val, done) -> {
            v.setText(fmt.fmt(val));
            onSlide.onSlide(val, done);
        });
        box.addView(s, lp(MATCH, WRAP));
        box.setTag(s);
        return box;
    }

    /** A row that opens a list to pick one item from. */
    LinearLayout menuRow(String icon, int title, CharSequence current, CharSequence[] items,
            int checked, OnPick pick) {
        return row(icon, getString(title), current, chevron(),
                v -> choose(getString(title), null, items, checked, pick));
    }

    interface OnPick {
        void onPick(int which);
    }

    void choose(CharSequence title, CharSequence message, CharSequence[] items, int checked, OnPick pick) {
        final AlertDialog.Builder b = new AlertDialog.Builder(this).setTitle(title)
                .setSingleChoiceItems(items, checked, (d, which) -> {
                    d.dismiss();
                    pick.onPick(which);
                })
                .setNegativeButton(android.R.string.cancel, null);
        // A dialog shows either a message or a list, so the message goes under the title.
        if (message != null) {
            final TextView head = text(20, mC.onSurface, 500, 100f);
            head.setText(title);
            final TextView sub = text(14, mC.onSurfaceVariant, 400, 100f);
            sub.setText(message);
            final LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setPadding(dp(24), dp(20), dp(24), dp(4));
            box.addView(head);
            box.addView(sub);
            b.setCustomTitle(box);
        }
        b.show();
    }

    /** Segmented buttons (one picked). */
    LinearLayout segmented(CharSequence[] labels, int selected, OnPick pick) {
        final LinearLayout bar = new LinearLayout(this);
        bar.setPadding(dp(16), dp(6), dp(16), dp(10));
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            final boolean on = i == selected;
            final TextView b = text(14, on ? mC.onSecondaryContainer : mC.onSurface, on ? 600 : 500, 100f);
            b.setText(labels[i]);
            b.setGravity(Gravity.CENTER);
            b.setMinHeight(dp(40));
            final GradientDrawable d = new GradientDrawable();
            final float r = dp(20), s = dp(Ver.SEVENTEEN ? 8 : 4);
            final float l = i == 0 ? r : s, rr = i == labels.length - 1 ? r : s;
            d.setCornerRadii(new float[] {l, l, rr, rr, rr, rr, l, l});
            d.setColor(on ? mC.secondaryContainer : Color.TRANSPARENT);
            d.setStroke(on ? 0 : dp(1), mC.outlineVariant);
            b.setBackground(ripple(d, r));
            b.setOnClickListener(v -> pick.onPick(idx));
            final LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, WRAP, 1f);
            p.setMargins(i == 0 ? 0 : dp(2), 0, 0, 0);
            bar.addView(b, p);
        }
        return bar;
    }

    /** A plain block inside a group (sliders, segmented buttons). */
    LinearLayout block(View... children) {
        final LinearLayout b = new LinearLayout(this);
        b.setOrientation(LinearLayout.VERTICAL);
        b.setPadding(0, dp(4), 0, dp(4));
        for (View c : children) if (c != null) b.addView(c);
        return b;
    }

    /** The big heading over a group of effects, with its symbol. */
    View fxHead(String icon, int title, int sub) {
        final LinearLayout l = new LinearLayout(this);
        l.setGravity(Gravity.CENTER_VERTICAL);
        l.setPadding(dp(24), dp(26), dp(24), dp(12));
        final DolbyWidgets.Glyph g = new DolbyWidgets.Glyph(this, mC);
        g.set(icon, true, false);
        l.addView(g, lp(dp(36), dp(36)));
        final LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(14), 0, 0, 0);
        final TextView t = text(18, mC.onSurface, Ver.SEVENTEEN ? 650 : 500, 100f);
        t.setText(title);
        col.addView(t);
        if (sub != 0) {
            final TextView s = text(13.5f, mC.onSurfaceVariant, 400, 100f);
            s.setText(sub);
            col.addView(s);
        }
        l.addView(col);
        return l;
    }

    void open(Class<?> page) {
        startActivity(new Intent(this, page));
    }

    /** Rebuilds the content below the big title. */
    void rebuild(Runnable build) {
        final int y = mScroll.getScrollY();
        while (mContent.getChildCount() > 2) mContent.removeViewAt(2);
        build.run();
        mScroll.post(() -> mScroll.scrollTo(0, y));
    }

    /** A filled symbol drawable (the Dolby symbols are solid shapes). */
    static final class FilledIcon extends android.graphics.drawable.Drawable {
        private final android.graphics.Path mPath;
        private final android.graphics.Paint mPaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);

        FilledIcon(String data, int color) {
            mPath = android.util.PathParser.createPathFromPathData(data);
            mPaint.setColor(color);
        }

        @Override
        public void draw(android.graphics.Canvas c) {
            final float s = Math.min(getBounds().width(), getBounds().height()) / 24f;
            c.save();
            c.translate(getBounds().left, getBounds().top);
            c.scale(s, s);
            c.drawPath(mPath, mPaint);
            c.restore();
        }

        @Override
        public void setAlpha(int a) {
            mPaint.setAlpha(a);
        }

        @Override
        public void setColorFilter(android.graphics.ColorFilter cf) {
            mPaint.setColorFilter(cf);
        }

        @Override
        public int getOpacity() {
            return android.graphics.PixelFormat.TRANSLUCENT;
        }
    }

    static FrameLayout.LayoutParams frame(int w, int h, int gravity) {
        return new FrameLayout.LayoutParams(w, h, gravity);
    }
}
