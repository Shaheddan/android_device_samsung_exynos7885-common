/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.settings.exynos;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.PathParser;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Settings > Display > Screen colours: picks the panel's colour mode (see ScreenColours).
 * A pick applies at once, no restart, and stays after one.
 *
 * Android 15 and 16: the modes as rows, each with its colour dots; the chosen one's dots sit
 * on a slowly turning 8-lobed shape, and the new colours spread over the sample picture in a
 * circle from the row that was tapped. Android 17: a row of swatches of the picture, each
 * tinted to hint at its mode, a card with the chosen mode's name, what it does and its
 * saturation / contrast / warmth, and a sweep across the picture.
 */
public class ScreenColoursActivity extends PageActivity {

    private int mMode;
    private ScreenArt mArt;
    private final List<ModeRow> mRows = new ArrayList<>();
    private final List<Swatch> mSwatches = new ArrayList<>();
    private TextView mName, mDesc, mBadge;
    private Bars mBars;

    @Override
    protected int titleRes() {
        return R.string.screen_title;
    }

    @Override
    protected void buildContent() {
        mMode = ScreenColours.mode();

        final LinearLayout hero = hero();
        hero.setPadding(dp(10), dp(10), dp(10), dp(12));
        mArt = new ScreenArt(this, ScreenArt.FULL, Ver.SEVENTEEN ? 28 : 24);
        mArt.setChip(getString(ScreenColours.title(mMode)), mMode);
        hero.addView(mArt, lp(MATCH, WRAP));
        final TextView note = text(12.5f, mC.onSurfaceVariant, 400, 100f);
        note.setText(R.string.screen_note);
        note.setLineSpacing(dp(2), 1f);
        note.setPadding(dp(6), dp(8), dp(6), 0);
        hero.addView(note, lp(MATCH, WRAP));
        mContent.addView(hero);

        if (!Ver.SEVENTEEN) {
            mContent.addView(header(R.string.screen_header));
            final LinearLayout group = new LinearLayout(this);
            group.setOrientation(LinearLayout.VERTICAL);
            group.setLayoutParams(lpMargins(MATCH, WRAP, 16, 0, 16, 0));
            final int n = ScreenColours.ORDER.length;
            for (int i = 0; i < n; i++) {
                final ModeRow r = new ModeRow(ScreenColours.ORDER[i], i, n);
                mRows.add(r);
                group.addView(r.view, lpMargins(MATCH, WRAP, 0, 0, 0, 2));
            }
            mContent.addView(group);
        } else {
            final LinearLayout row = new LinearLayout(this);
            row.setPadding(dp(12), dp(18), dp(12), dp(6));
            row.setClipChildren(false);
            row.setClipToPadding(false);
            for (int m : ScreenColours.ORDER) {
                final Swatch s = new Swatch(m);
                mSwatches.add(s);
                row.addView(s.view, new LinearLayout.LayoutParams(0, WRAP, 1f));
            }
            mContent.addView(row, lp(MATCH, WRAP));
            mContent.addView(detailCard());
        }

        mContent.addView(footer(getString(R.string.screen_footer)));
        update(false);
    }

    private void pick(int mode, View from) {
        if (mode == mMode) return;
        final int old = mMode;
        mMode = mode;
        ScreenColours.set(mode);
        // Where the new colours start: the middle of what was tapped, seen from the picture.
        final int[] a = new int[2], b = new int[2];
        mArt.getLocationInWindow(a);
        from.getLocationInWindow(b);
        final float x = b[0] - a[0] + from.getWidth() / 2f, y = b[1] - a[1] + from.getHeight() / 2f;
        mArt.change(getString(ScreenColours.title(mode)), mode, old, Ver.SEVENTEEN ? 0 : x, y);
        update(true);
    }

    private void update(boolean animated) {
        for (ModeRow r : mRows) r.update(animated);
        for (Swatch s : mSwatches) s.update(animated);
        if (mName != null) {
            mName.setText(ScreenColours.title(mMode));
            mBadge.setVisibility(mMode == ScreenColours.DEFAULT ? View.VISIBLE : View.GONE);
            mDesc.setText(ScreenColours.desc(mMode));
            mBars.set(ScreenColours.bars(mMode), animated);
        }
    }

    private TextView badge() {
        final TextView b = text(11.5f, Ver.SEVENTEEN ? mC.onTertiaryContainer : mC.onSecondaryContainer, 600, 100f);
        b.setText(R.string.perf_badge_default);
        b.setPadding(dp(8), dp(3), dp(8), dp(3));
        b.setBackground(shape(Ver.SEVENTEEN ? mC.tertiaryContainer : mC.secondaryContainer,
                dp(Ver.SEVENTEEN ? 12 : 8)));
        return b;
    }

    // ---- Android 15 and 16: rows ---------------------------------------------------------

    private final class ModeRow {
        final int mode;
        final LinearLayout view;
        final GradientDrawable bg = new GradientDrawable();
        final GradientDrawable mask = new GradientDrawable();
        final ModeIcon icon;
        final TextView title, desc;
        final PerfWidgets.Radio radio;
        final float outerTop, outerBottom;
        float corner = -1;
        ValueAnimator cornerAnim;
        Boolean selected;

        ModeRow(int mode, int index, int count) {
            this.mode = mode;
            final float big = dp(28), small = dp(8);
            outerTop = index == 0 ? big : small;
            outerBottom = index == count - 1 ? big : small;
            view = new LinearLayout(ScreenColoursActivity.this);
            view.setGravity(Gravity.CENTER_VERTICAL);
            view.setPadding(dp(16), dp(16), dp(18), dp(16));
            mask.setColor(Color.WHITE);
            view.setBackground(new RippleDrawable(ColorStateList.valueOf(
                    PerfWidgets.withAlpha(mC.onSurface, 0.12f)), bg, mask));
            view.setOnClickListener(v -> pick(mode, v));
            view.setFocusable(true);

            icon = new ModeIcon(ScreenColoursActivity.this, mode, mC.cardHigh, mC.primaryContainer);
            view.addView(icon, lp(dp(48), dp(48)));

            final LinearLayout col = new LinearLayout(ScreenColoursActivity.this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setPadding(dp(16), 0, dp(12), 0);
            final LinearLayout titleLine = new LinearLayout(ScreenColoursActivity.this);
            titleLine.setGravity(Gravity.CENTER_VERTICAL);
            title = text(17, mC.onSurface, 550, 100f);
            title.setText(ScreenColours.title(mode));
            titleLine.addView(title);
            final TextView def = badge();
            def.setVisibility(mode == ScreenColours.DEFAULT ? View.VISIBLE : View.GONE);
            titleLine.addView(def, lpMargins(WRAP, WRAP, 8, 0, 0, 0));
            col.addView(titleLine);
            desc = text(14, mC.onSurfaceVariant, 400, 100f);
            desc.setText(ScreenColours.desc(mode));
            col.addView(desc, lpMargins(MATCH, WRAP, 0, 2, 0, 0));
            view.addView(col, new LinearLayout.LayoutParams(0, WRAP, 1f));

            radio = new PerfWidgets.Radio(ScreenColoursActivity.this);
            radio.setColors(mC.onSurfaceVariant, mC.primary);
            view.addView(radio, lp(dp(20), dp(20)));
        }

        void update(boolean animated) {
            final boolean sel = mode == mMode;
            final boolean changed = selected == null || selected != sel;
            selected = sel;
            final int on = sel ? mC.onSecondaryContainer : mC.onSurface;
            bg.setColor(sel ? mC.secondaryContainer : mC.card);
            title.setTextColor(on);
            desc.setTextColor(sel ? on : mC.onSurfaceVariant);
            if (changed) {
                icon.setChosen(sel, animated);
                radio.setChecked(sel, animated);
                setCorner(sel ? dp(28) : 0, animated);
            }
            view.setSelected(sel);
        }

        private void setCorner(float target, boolean animated) {
            if (cornerAnim != null) cornerAnim.cancel();
            if (corner < 0 || !animated || !PerfWidgets.motionOn()) {
                corner = target;
                applyCorner();
                return;
            }
            cornerAnim = ValueAnimator.ofFloat(corner, target);
            cornerAnim.setDuration(450);
            cornerAnim.setInterpolator(PerfWidgets.SPRING);
            cornerAnim.addUpdateListener(a -> {
                corner = (float) a.getAnimatedValue();
                applyCorner();
            });
            cornerAnim.start();
        }

        private void applyCorner() {
            final float t = Math.max(outerTop, corner), b = Math.max(outerBottom, corner);
            final float[] radii = {t, t, t, t, b, b, b, b};
            bg.setCornerRadii(radii);
            mask.setCornerRadii(radii);
            view.invalidate();
        }
    }

    /**
     * A mode's colour dots on a rounded square, or, when chosen, on an 8-lobed shape that
     * turns slowly and pops in.
     */
    private static final class ModeIcon extends View {
        private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF mRect = new RectF();
        private final int mMode, mSquare, mShape;
        private final ValueAnimator mLoop;
        private Path mCookie;
        private float mOn, mPop = 1f;
        private boolean mChosen;
        private ValueAnimator mAnim;

        ModeIcon(Context c, int mode, int square, int shape) {
            super(c);
            mMode = mode;
            mSquare = square;
            mShape = shape;
            mLoop = PerfWidgets.loop(this, 16000);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        void setChosen(boolean chosen, boolean animated) {
            final boolean picked = chosen && !mChosen;
            mChosen = chosen;
            if (mAnim != null) mAnim.cancel();
            if (!animated || !PerfWidgets.motionOn()) {
                mOn = chosen ? 1f : 0f;
                mPop = 1f;
                invalidate();
                updateLoop();
                return;
            }
            final float from = mOn;
            if (picked) mPop = 0f;
            mAnim = ValueAnimator.ofFloat(0f, 1f);
            mAnim.setDuration(chosen ? 600 : 260);
            mAnim.setInterpolator(chosen ? PerfWidgets.SPRING : PerfWidgets.EMPHASIZED);
            mAnim.addUpdateListener(a -> {
                final float k = (float) a.getAnimatedValue();
                mOn = from + ((chosen ? 1f : 0f) - from) * Math.min(1f, k);
                if (picked) mPop = k;
                invalidate();
            });
            mAnim.start();
            updateLoop();
        }

        private void updateLoop() {
            if (mChosen && isAttachedToWindow() && PerfWidgets.motionOn()) {
                if (!mLoop.isStarted()) mLoop.start();
            } else {
                mLoop.cancel();
            }
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            updateLoop();
        }

        @Override
        protected void onDetachedFromWindow() {
            mLoop.cancel();
            super.onDetachedFromWindow();
        }

        @Override
        protected void onSizeChanged(int w, int h, int ow, int oh) {
            final float r = Math.min(w, h) / 2f;
            mCookie = PerfWidgets.cookie(8, r * 0.88f, r * 0.08f, w / 2f, h / 2f);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final float w = getWidth(), h = getHeight(), cx = w / 2f, cy = h / 2f;
            final float on = Math.max(0f, Math.min(1f, mOn));
            canvas.save();
            if (mPop < 1f) {
                final float s = 0.5f + 0.5f * mPop;
                canvas.rotate(-50f * (1f - mPop), cx, cy);
                canvas.scale(s, s, cx, cy);
            }
            if (on < 1f) {
                mPaint.setColor(mSquare);
                mPaint.setAlpha(Math.round(Color.alpha(mSquare) * (1f - on)));
                mRect.set(0, 0, w, h);
                canvas.drawRoundRect(mRect, w / 3f, w / 3f, mPaint);
            }
            if (on > 0f && mCookie != null) {
                canvas.save();
                final float spin = mLoop.isStarted() ? 360f * (float) mLoop.getAnimatedValue() : 0f;
                canvas.rotate(spin, cx, cy);
                mPaint.setColor(mShape);
                mPaint.setAlpha(Math.round(255 * on));
                canvas.drawPath(mCookie, mPaint);
                canvas.restore();
            }
            ScreenArt.dots(canvas, cx, cy, w, mMode, mPaint);
            canvas.restore();
        }
    }

    // ---- Android 17: swatches and the detail card ------------------------------------

    private final class Swatch {
        final int mode;
        final LinearLayout view;
        final FrameLayout frame;
        final ScreenArt thumb;
        final Tick tick;
        final TextView label;
        final GradientDrawable ring = new GradientDrawable();
        Boolean selected;

        Swatch(int mode) {
            this.mode = mode;
            view = new LinearLayout(ScreenColoursActivity.this);
            view.setOrientation(LinearLayout.VERTICAL);
            view.setGravity(Gravity.CENTER_HORIZONTAL);
            view.setClipChildren(false);
            view.setOnClickListener(v -> pick(mode, v));
            view.setContentDescription(getString(ScreenColours.title(mode)));
            frame = new FrameLayout(ScreenColoursActivity.this);
            frame.setPadding(dp(4), dp(4), dp(4), dp(4));
            ring.setCornerRadius(dp(23));
            ring.setColor(Color.TRANSPARENT);
            frame.setBackground(ring);
            thumb = new ScreenArt(ScreenColoursActivity.this, ScreenArt.THUMB, 20);
            frame.addView(thumb, new FrameLayout.LayoutParams(dp(56), dp(56)));
            tick = new Tick(ScreenColoursActivity.this, mC.primary, mC.tertiary, mC.onPrimary);
            final FrameLayout.LayoutParams tp = new FrameLayout.LayoutParams(dp(22), dp(22),
                    Gravity.END | Gravity.BOTTOM);
            tp.setMargins(0, 0, dp(4), dp(4));
            frame.addView(tick, tp);
            view.addView(frame, lp(dp(64), dp(64)));
            label = text(12, mC.onSurfaceVariant, 400, 100f);
            label.setText(ScreenColours.shortTitle(mode));
            label.setGravity(Gravity.CENTER);
            label.setSingleLine(true);
            view.addView(label, lpMargins(WRAP, WRAP, 0, 4, 0, 0));
        }

        void update(boolean animated) {
            final boolean sel = mode == mMode;
            thumb.setLook(ScreenArt.look(mode, mMode));
            final boolean changed = selected == null || selected != sel;
            selected = sel;
            if (!changed) return;
            ring.setStroke(dp(3), sel ? mC.primary : Color.TRANSPARENT);
            label.setTextColor(sel ? mC.onSurface : mC.onSurfaceVariant);
            label.setTypeface(android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT,
                    sel ? 600 : 400, false));
            final float s = sel ? 1.06f : 1f;
            if (animated && PerfWidgets.motionOn()) {
                frame.animate().scaleX(s).scaleY(s).setDuration(450)
                        .setInterpolator(PerfWidgets.EMPHASIZED).start();
            } else {
                frame.setScaleX(s);
                frame.setScaleY(s);
            }
            tick.show(sel, animated);
        }
    }

    /** The tick on the chosen swatch: a primary-to-tertiary rounded square that turns in. */
    private static final class Tick extends View {
        private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mLine = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path mTick = PathParser.createPathFromPathData("M6.5 12.5l3.6 3.6 7.6-8.1");
        private final RectF mRect = new RectF();
        private final int mFrom, mTo;
        private float mShown;
        private ValueAnimator mAnim;

        Tick(Context c, int from, int to, int line) {
            super(c);
            mFrom = from;
            mTo = to;
            mLine.setStyle(Paint.Style.STROKE);
            mLine.setStrokeCap(Paint.Cap.ROUND);
            mLine.setStrokeJoin(Paint.Join.ROUND);
            mLine.setColor(line);
        }

        void show(boolean show, boolean animated) {
            if (mAnim != null) mAnim.cancel();
            if (!animated || !PerfWidgets.motionOn()) {
                mShown = show ? 1f : 0f;
                invalidate();
                return;
            }
            mAnim = ValueAnimator.ofFloat(mShown, show ? 1f : 0f);
            mAnim.setDuration(show ? 500 : 200);
            mAnim.setInterpolator(PerfWidgets.EMPHASIZED);
            mAnim.addUpdateListener(a -> {
                mShown = (float) a.getAnimatedValue();
                invalidate();
            });
            mAnim.start();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (mShown <= 0f) return;
            final float w = getWidth(), h = getHeight();
            canvas.save();
            final float s = 0.7f + 0.3f * mShown;
            canvas.rotate(90f * (1f - mShown), w / 2f, h / 2f);
            canvas.scale(s, s, w / 2f, h / 2f);
            mPaint.setShader(new LinearGradient(0, 0, w, h, mFrom, mTo, Shader.TileMode.CLAMP));
            mPaint.setAlpha(Math.round(255 * Math.min(1f, mShown * 1.4f)));
            mRect.set(0, 0, w, h);
            canvas.drawRoundRect(mRect, w * 0.36f, w * 0.36f, mPaint);
            final float k = w / 24f;
            canvas.scale(k, k);
            mLine.setStrokeWidth(2.6f);
            canvas.drawPath(mTick, mLine);
            canvas.restore();
        }
    }

    private View detailCard() {
        final LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(shape(mC.card, dp(30)));
        card.setPadding(dp(20), dp(18), dp(20), dp(18));
        card.setLayoutParams(lpMargins(MATCH, WRAP, 16, 6, 16, 0));
        final LinearLayout line = new LinearLayout(this);
        line.setGravity(Gravity.CENTER_VERTICAL);
        mName = text(26, mC.onSurface, 600, 100f);
        mName.setLetterSpacing(-0.015f);
        line.addView(mName);
        mBadge = badge();
        line.addView(mBadge, lpMargins(WRAP, WRAP, 10, 0, 0, 0));
        card.addView(line);
        mDesc = text(14, mC.onSurfaceVariant, 400, 100f);
        mDesc.setLineSpacing(dp(2), 1f);
        card.addView(mDesc, lpMargins(MATCH, WRAP, 0, 6, 0, 0));
        mBars = new Bars(this, mC.cardHigh, mC.primary, mC.tertiary);
        card.addView(mBars, lpMargins(MATCH, dp(34), 0, 14, 0, 0));
        final LinearLayout labels = new LinearLayout(this);
        final int[] names = {R.string.screen_saturation, R.string.screen_contrast, R.string.screen_warmth};
        for (int i = 0; i < 3; i++) {
            final TextView t = text(11, mC.onSurfaceVariant, 400, 100f);
            t.setText(names[i]);
            t.setGravity(i == 0 ? Gravity.START : i == 1 ? Gravity.CENTER_HORIZONTAL : Gravity.END);
            labels.addView(t, new LinearLayout.LayoutParams(0, WRAP, 1f));
        }
        card.addView(labels, lpMargins(MATCH, WRAP, 0, 6, 0, 0));
        return card;
    }

    /** Three bars (saturation, contrast, warmth) that grow and shrink to the chosen mode. */
    private static final class Bars extends View {
        private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF mRect = new RectF();
        private final int mTrack, mFrom, mTo;
        private final float[] mNow = new float[3];
        private float[] mStart = new float[3], mTarget = new float[3];
        private ValueAnimator mAnim;

        Bars(Context c, int track, int from, int to) {
            super(c);
            mTrack = track;
            mFrom = from;
            mTo = to;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        void set(float[] target, boolean animated) {
            if (mAnim != null) mAnim.cancel();
            mStart = mNow.clone();
            mTarget = target.clone();
            if (!animated || !PerfWidgets.motionOn()) {
                System.arraycopy(mTarget, 0, mNow, 0, 3);
                invalidate();
                return;
            }
            mAnim = ValueAnimator.ofFloat(0f, 1f);
            mAnim.setDuration(500);
            mAnim.setInterpolator(PerfWidgets.SPRING_SOFT);
            mAnim.addUpdateListener(a -> {
                final float k = (float) a.getAnimatedValue();
                for (int i = 0; i < 3; i++) mNow[i] = mStart[i] + (mTarget[i] - mStart[i]) * k;
                invalidate();
            });
            mAnim.start();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final float w = getWidth(), h = getHeight();
            final float gap = h * 0.18f, bw = (w - 2 * gap) / 3f, r = h * 0.18f;
            for (int i = 0; i < 3; i++) {
                final float x = i * (bw + gap);
                mRect.set(x, 0, x + bw, h);
                mPaint.setShader(null);
                mPaint.setColor(mTrack);
                canvas.drawRoundRect(mRect, r, r, mPaint);
                final float bh = h * (0.24f + 0.76f * Math.max(0f, Math.min(1.1f, mNow[i])));
                mRect.set(x, h - Math.min(h, bh), x + bw, h);
                mPaint.setColor(Color.WHITE);
                mPaint.setShader(new LinearGradient(0, mRect.top, 0, h, mFrom,
                        i < 2 ? mTo : PerfWidgets.withAlpha(mTo, 0.8f), Shader.TileMode.CLAMP));
                canvas.drawRoundRect(mRect, r, r, mPaint);
            }
            mPaint.setShader(null);
        }
    }
}
