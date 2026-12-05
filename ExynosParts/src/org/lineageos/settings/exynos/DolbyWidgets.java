/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.settings.exynos;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.PathParser;
import android.util.TypedValue;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

import java.util.Locale;

/** The drawn parts of the Dolby pages. Colours come from PageActivity.C. */
final class DolbyWidgets {

    private DolbyWidgets() {}

    static float dp(Context c, float v) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics());
    }

    /** A rounded square with soft (superellipse) corners, the Android 17 icon shape. */
    static Path squircle(float cx, float cy, float r) {
        final Path p = new Path();
        final int steps = 96;
        for (int i = 0; i <= steps; i++) {
            final double t = i * 2 * Math.PI / steps;
            final double c = Math.cos(t), s = Math.sin(t);
            final float x = (float) (cx + r * Math.signum(c) * Math.pow(Math.abs(c), 0.5));
            final float y = (float) (cy + r * Math.signum(s) * Math.pow(Math.abs(s), 0.5));
            if (i == 0) p.moveTo(x, y);
            else p.lineTo(x, y);
        }
        p.close();
        return p;
    }

    static String hz(int f) {
        if (f < 1000) return f + " Hz";
        final String k = String.format(Locale.ROOT, f >= 10000 ? "%.1f" : "%.2f", f / 1000f)
                .replaceAll("\\.?0+$", "");
        return k + " kHz";
    }

    static String hzShort(int f) {
        if (f < 1000) return String.valueOf(f);
        return String.format(Locale.ROOT, "%.1f", f / 1000f).replace(".0", "") + "k";
    }

    static String db(int tenths) {
        return String.format(Locale.ROOT, "%s%.1f dB", tenths > 0 ? "+" : "", tenths / 10f);
    }

    // ---------------------------------------------------------------------------------

    /**
     * A profile or feature symbol on its shape. Android 16: a rounded square that turns into
     * a slowly turning cookie once chosen. Android 17: a soft square that fills with the
     * primary-to-tertiary blend once chosen.
     */
    static final class Glyph extends View {
        private final PageActivity.C mC;
        private final Paint mBg = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mFg = new Paint(Paint.ANTI_ALIAS_FLAG);
        private Path mGlyph;
        private Path mShape, mCookie;
        private boolean mOn;
        private final ValueAnimator mLoop;

        Glyph(Context c, PageActivity.C colors) {
            super(c);
            mC = colors;
            mFg.setStyle(Paint.Style.FILL);
            mLoop = PerfWidgets.loop(this, 18000);
        }

        void set(String glyph, boolean on, boolean animate) {
            mGlyph = PathParser.createPathFromPathData(glyph);
            final boolean changed = on != mOn;
            mOn = on;
            updateLoop();
            invalidate();
            if (changed && on && animate && PerfWidgets.motionOn()) {
                setScaleX(0.82f);
                setScaleY(0.82f);
                animate().scaleX(1f).scaleY(1f).setDuration(420).setInterpolator(PerfWidgets.SPRING).start();
            }
        }

        private void updateLoop() {
            if (!Ver.SEVENTEEN && mOn && isAttachedToWindow() && PerfWidgets.motionOn()) {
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
            mShape = squircle(w / 2f, h / 2f, r * 0.96f);
            mCookie = PerfWidgets.cookie(8, r * 0.9f, r * 0.08f, w / 2f, h / 2f);
            if (Ver.SEVENTEEN) {
                mBg.setShader(null);
            }
        }

        @Override
        protected void onDraw(Canvas c) {
            final float w = getWidth(), h = getHeight(), s = Math.min(w, h);
            if (Ver.SEVENTEEN) {
                if (mOn) {
                    mBg.setShader(new LinearGradient(0, 0, w, h, mC.primaryContainer,
                            mC.tertiaryContainer, Shader.TileMode.CLAMP));
                } else {
                    mBg.setShader(null);
                    mBg.setColor(mC.cardHigh);
                }
                c.drawPath(mShape, mBg);
            } else if (mOn) {
                mBg.setShader(null);
                mBg.setColor(mC.primaryContainer);
                c.save();
                if (mLoop.isStarted()) c.rotate(360f * (float) mLoop.getAnimatedValue(), w / 2f, h / 2f);
                c.drawPath(mCookie, mBg);
                c.restore();
            } else {
                mBg.setShader(null);
                mBg.setColor(mC.cardHigh);
                final float r = s * 14f / 48f;
                c.drawRoundRect(new RectF((w - s) / 2f + s * .04f, (h - s) / 2f + s * .04f,
                        (w + s) / 2f - s * .04f, (h + s) / 2f - s * .04f), r, r, mBg);
            }
            if (mGlyph == null) return;
            mFg.setColor(mOn ? mC.onPrimaryContainer : mC.onSurfaceVariant);
            final float g = s / 2f, k = g / 24f;
            c.save();
            c.translate((w - g) / 2f, (h - g) / 2f);
            c.scale(k, k);
            c.drawPath(mGlyph, mFg);
            c.restore();
        }
    }

    // ---------------------------------------------------------------------------------

    /**
     * The moving picture on the Dolby card. Android 16: a wavy row of rounded bars. Android
     * 17: arcs rising over the bars (sound from above) in the primary-to-tertiary blend.
     * It settles flat when Dolby is off and stands still with "Remove animations".
     */
    static final class Wave extends View {
        private final PageActivity.C mC;
        private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF mR = new RectF();
        private final ValueAnimator mLoop;
        private float mOn, mTarget;
        private long mLast;

        Wave(Context c, PageActivity.C colors) {
            super(c);
            mC = colors;
            mLoop = PerfWidgets.loop(this, 60000);
        }

        void setOn(boolean on) {
            mTarget = on ? 1f : 0f;
            if (!PerfWidgets.motionOn()) mOn = mTarget;
            invalidate();
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (PerfWidgets.motionOn()) mLoop.start();
        }

        @Override
        protected void onDetachedFromWindow() {
            mLoop.cancel();
            super.onDetachedFromWindow();
        }

        private float amp(int i, int n, float t) {
            final double a = .5 + .5 * Math.sin(i * .55 + t * 3.1) * Math.sin(i * .21 - t * 1.7);
            final double env = Math.sin(Math.PI * (i + .5) / n);
            return (float) ((.12 + .88 * a * env) * mOn + .06);
        }

        @Override
        protected void onDraw(Canvas c) {
            final long now = System.currentTimeMillis();
            final float dt = mLast == 0 ? 0 : Math.min(.1f, (now - mLast) / 1000f);
            mLast = now;
            mOn += (mTarget - mOn) * Math.min(1f, dt * 4f);
            if (Math.abs(mTarget - mOn) < .002f || !PerfWidgets.motionOn()) mOn = mTarget;
            final float t = PerfWidgets.motionOn() ? (now % 600000) / 1000f : 0f;
            final float w = getWidth(), h = getHeight();
            if (!Ver.SEVENTEEN) {
                final int n = 34;
                final float gap = dp(getContext(), 4), bw = (w - (n - 1) * gap) / n;
                for (int i = 0; i < n; i++) {
                    final float a = amp(i, n, t), bh = Math.max(dp(getContext(), 4), a * (h - 6));
                    mR.set(i * (bw + gap), (h - bh) / 2f, i * (bw + gap) + bw, (h + bh) / 2f);
                    mPaint.setShader(null);
                    mPaint.setColor(mOn > .5f ? PerfWidgets.withAlpha(mC.primary, .45f + .55f * a) : mC.cardHigh);
                    c.drawRoundRect(mR, bw / 2f, bw / 2f, mPaint);
                }
                return;
            }
            final Shader g = new LinearGradient(0, 0, w, 0, mC.primary, mC.tertiary, Shader.TileMode.CLAMP);
            mPaint.setShader(g);
            mPaint.setStyle(Paint.Style.STROKE);
            mPaint.setStrokeWidth(dp(getContext(), 2.5f));
            if (mOn > .05f) {
                for (int k = 0; k < 3; k++) {
                    final float ph = (t * .5f + k / 3f) % 1f;
                    mPaint.setAlpha((int) (255 * (1 - ph) * .55f * mOn));
                    mR.set(w / 2f - w * (.2f + .3f * ph), h - h * (.35f + .6f * ph),
                            w / 2f + w * (.2f + .3f * ph), h + h * (.35f + .6f * ph));
                    c.drawArc(mR, 180, 180, false, mPaint);
                }
            }
            mPaint.setAlpha(255);
            mPaint.setStyle(Paint.Style.FILL);
            final int n = 26;
            final float bw = dp(getContext(), 6), gap = (w * .62f - n * bw) / (n - 1), x0 = w * .19f;
            for (int i = 0; i < n; i++) {
                final float bh = Math.max(dp(getContext(), 5), amp(i, n, t) * (h * .62f));
                mR.set(x0 + i * (bw + gap), h - bh - 2, x0 + i * (bw + gap) + bw, h - 2);
                if (mOn > .5f) {
                    mPaint.setShader(g);
                } else {
                    mPaint.setShader(null);
                    mPaint.setColor(mC.cardHigh);
                }
                c.drawRoundRect(mR, 3 * getResources().getDisplayMetrics().density,
                        3 * getResources().getDisplayMetrics().density, mPaint);
            }
            mPaint.setShader(null);
        }
    }

    // ---------------------------------------------------------------------------------

    interface OnSlide {
        /** done: the finger came off (save then). */
        void onSlide(float value, boolean done);
    }

    /**
     * A thick Material 3 slider: a filled track with a handle bar. A centred one fills from
     * zero, for gains. Steps snap; every step gives a light tick.
     */
    static final class Slider extends View {
        private final PageActivity.C mC;
        private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF mR = new RectF();
        private float mMin, mMax = 1, mStep = 1, mValue;
        private boolean mCentered;
        private OnSlide mListener;

        Slider(Context c, PageActivity.C colors) {
            super(c);
            mC = colors;
            setMinimumHeight((int) dp(c, 44));
        }

        void setRange(float min, float max, float step, boolean centered) {
            mMin = min;
            mMax = max;
            mStep = step;
            mCentered = centered;
            invalidate();
        }

        void setValue(float v) {
            mValue = Math.max(mMin, Math.min(mMax, v));
            invalidate();
        }

        float value() {
            return mValue;
        }

        void setOnSlide(OnSlide l) {
            mListener = l;
        }

        @Override
        protected void onMeasure(int w, int h) {
            setMeasuredDimension(MeasureSpec.getSize(w), (int) dp(getContext(), 44));
        }

        private float frac(float v) {
            return (v - mMin) / (mMax - mMin);
        }

        @Override
        protected void onDraw(Canvas c) {
            final float w = getWidth(), h = getHeight(), pad = dp(getContext(), 8);
            final float th = dp(getContext(), Ver.SEVENTEEN ? 16 : 12), cy = h / 2f;
            final float x = pad + (w - 2 * pad) * frac(mValue);
            final float gapPx = dp(getContext(), 6), handleW = dp(getContext(), 4);
            final float zero = mCentered ? pad + (w - 2 * pad) * frac(0) : pad;
            final float r = th / 2f;
            // Inactive track, with a gap round the handle.
            mPaint.setShader(null);
            mPaint.setColor(mC.secondaryContainer);
            mR.set(pad, cy - th / 2f, Math.max(pad, x - gapPx), cy + th / 2f);
            if (!mCentered) {
                mR.set(Math.min(w - pad, x + gapPx), cy - th / 2f, w - pad, cy + th / 2f);
                c.drawRoundRect(mR, r, r, mPaint);
            } else {
                mR.set(pad, cy - th / 2f, w - pad, cy + th / 2f);
                c.drawRoundRect(mR, r, r, mPaint);
            }
            // Active part.
            final float a = Math.min(zero, x), b = Math.max(zero, x);
            if (b - a > 1) {
                if (Ver.SEVENTEEN) {
                    mPaint.setShader(new LinearGradient(pad, 0, w - pad, 0, mC.primary, mC.tertiary,
                            Shader.TileMode.CLAMP));
                } else {
                    mPaint.setColor(mC.primary);
                }
                mR.set(a, cy - th / 2f, mCentered ? b : Math.max(a, x - gapPx), cy + th / 2f);
                c.drawRoundRect(mR, r, r, mPaint);
                mPaint.setShader(null);
            }
            if (mCentered) {
                mPaint.setColor(mC.onSurfaceVariant);
                mR.set(zero - dp(getContext(), 1), cy - th / 2f - dp(getContext(), 3),
                        zero + dp(getContext(), 1), cy + th / 2f + dp(getContext(), 3));
                c.drawRect(mR, mPaint);
            }
            // Handle.
            mPaint.setColor(Ver.SEVENTEEN && frac(mValue) > .5f ? mC.tertiary : mC.primary);
            mR.set(x - handleW / 2f, cy - dp(getContext(), 22) + dp(getContext(), 2),
                    x + handleW / 2f, cy + dp(getContext(), 22) - dp(getContext(), 2));
            c.drawRoundRect(mR, handleW / 2f, handleW / 2f, mPaint);
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            if (!isEnabled()) return false;
            final float pad = dp(getContext(), 8);
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    getParent().requestDisallowInterceptTouchEvent(true);
                    // fall through
                case MotionEvent.ACTION_MOVE: {
                    final float f = Math.max(0f, Math.min(1f, (e.getX() - pad) / (getWidth() - 2 * pad)));
                    float v = mMin + f * (mMax - mMin);
                    v = Math.round(v / mStep) * mStep;
                    v = Math.max(mMin, Math.min(mMax, v));
                    if (v != mValue) {
                        mValue = v;
                        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                        invalidate();
                        if (mListener != null) mListener.onSlide(v, false);
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (mListener != null) mListener.onSlide(mValue, true);
                    return true;
            }
            return true;
        }
    }

    // ---------------------------------------------------------------------------------

    interface OnBand {
        void onBand(int band, int tenths, boolean done);
    }

    /**
     * The equalizer as a curve: drag a point to change it (±15 dB). The chosen band is
     * marked and named in a small tag at the top right.
     */
    static final class EqCurve extends View {
        private final PageActivity.C mC;
        private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mText = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF mR = new RectF();
        private int[] mFreq = new int[0];
        private int[] mGain = new int[0];
        private int mSel;
        private OnBand mListener;
        private final ValueAnimator mLoop;

        EqCurve(Context c, PageActivity.C colors) {
            super(c);
            mC = colors;
            mText.setTextSize(dp(c, 10));
            mLoop = PerfWidgets.loop(this, 4000);
        }

        void set(int[] freq, int[] gains, int selected) {
            mFreq = freq;
            mGain = gains.clone();
            mSel = Math.min(selected, gains.length - 1);
            invalidate();
        }

        void setOnBand(OnBand l) {
            mListener = l;
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (PerfWidgets.motionOn()) mLoop.start();
        }

        @Override
        protected void onDetachedFromWindow() {
            mLoop.cancel();
            super.onDetachedFromWindow();
        }

        @Override
        protected void onMeasure(int w, int h) {
            setMeasuredDimension(MeasureSpec.getSize(w), (int) dp(getContext(), 210));
        }

        private float pl() {
            return dp(getContext(), 30);
        }

        private float px(int i) {
            final float pr = dp(getContext(), 12);
            return pl() + (getWidth() - pl() - pr) * i / (float) Math.max(1, mGain.length - 1);
        }

        private float py(float tenths) {
            final float pt = dp(getContext(), 30), pb = dp(getContext(), 26);
            return pt + (getHeight() - pt - pb) * (150 - tenths) / 300f;
        }

        private int gainAt(float y) {
            final float pt = dp(getContext(), 30), pb = dp(getContext(), 26);
            final float g = 150 - (y - pt) / (getHeight() - pt - pb) * 300;
            return Math.max(-150, Math.min(150, Math.round(g)));
        }

        @Override
        protected void onDraw(Canvas c) {
            final float w = getWidth(), h = getHeight();
            final int n = mGain.length;
            mPaint.setShader(null);
            mPaint.setStyle(Paint.Style.FILL);
            mPaint.setColor(PerfWidgets.withAlpha(mC.primary, Ver.SEVENTEEN ? .07f : .1f));
            mR.set(0, 0, w, h);
            final float rr = dp(getContext(), Ver.SEVENTEEN ? 22 : 18);
            c.drawRoundRect(mR, rr, rr, mPaint);
            mText.setColor(mC.onSurfaceVariant);
            mText.setTextAlign(Paint.Align.RIGHT);
            for (int g : new int[] {150, 0, -150}) {
                final float y = py(g);
                mPaint.setColor(PerfWidgets.withAlpha(mC.onSurfaceVariant, g == 0 ? .35f : .18f));
                c.drawRect(pl(), y - .5f, w - dp(getContext(), 12), y + .5f, mPaint);
                c.drawText((g > 0 ? "+" : "") + g / 10, pl() - dp(getContext(), 6), y + dp(getContext(), 3), mText);
            }
            if (n < 2) return;
            mText.setTextAlign(Paint.Align.CENTER);
            for (int i = 0; i < n; i++) {
                if (n > 10 && i % 2 == 1) continue;
                c.drawText(hzShort(mFreq[i]), px(i), h - dp(getContext(), 8), mText);
            }
            final Path line = new Path();
            line.moveTo(px(0), py(mGain[0]));
            for (int i = 0; i < n - 1; i++) {
                final float x1 = px(i), y1 = py(mGain[i]), x2 = px(i + 1), y2 = py(mGain[i + 1]);
                final float mx = (x1 + x2) / 2f;
                line.cubicTo(mx, y1, mx, y2, x2, y2);
            }
            final Path fill = new Path(line);
            fill.lineTo(px(n - 1), py(-150));
            fill.lineTo(px(0), py(-150));
            fill.close();
            mPaint.setColor(PerfWidgets.withAlpha(mC.primary, .16f));
            c.drawPath(fill, mPaint);
            mPaint.setStyle(Paint.Style.STROKE);
            mPaint.setStrokeWidth(dp(getContext(), 3));
            mPaint.setStrokeCap(Paint.Cap.ROUND);
            mPaint.setShader(new LinearGradient(0, 0, w, 0, mC.primary,
                    Ver.SEVENTEEN ? mC.tertiary : mC.primary, Shader.TileMode.CLAMP));
            c.drawPath(line, mPaint);
            mPaint.setShader(null);
            mPaint.setStyle(Paint.Style.FILL);
            final float pulse = mLoop.isStarted() ? (float) Math.sin(2 * Math.PI * (float) mLoop.getAnimatedValue()) : 0f;
            for (int i = 0; i < n; i++) {
                final boolean sel = i == mSel;
                final float x = px(i), y = py(mGain[i]);
                if (sel) {
                    mPaint.setStyle(Paint.Style.STROKE);
                    mPaint.setStrokeWidth(dp(getContext(), 6));
                    mPaint.setColor(PerfWidgets.withAlpha(mC.primary, .35f + .25f * pulse));
                    c.drawCircle(x, y, dp(getContext(), 11), mPaint);
                    mPaint.setStyle(Paint.Style.FILL);
                }
                mPaint.setColor(sel ? (Ver.SEVENTEEN ? mC.tertiary : mC.primary) : mC.onSurface);
                c.drawCircle(x, y, dp(getContext(), sel ? 7 : 4), mPaint);
            }
            // Tag for the chosen band.
            final String tag = hz(mFreq[mSel]) + " · " + db(mGain[mSel]);
            mText.setTextAlign(Paint.Align.LEFT);
            mText.setTextSize(dp(getContext(), 12));
            final float tw = mText.measureText(tag) + dp(getContext(), 20);
            mR.set(w - tw - dp(getContext(), 8), dp(getContext(), 4), w - dp(getContext(), 8), dp(getContext(), 26));
            mPaint.setColor(Ver.SEVENTEEN ? mC.tertiaryContainer : mC.primaryContainer);
            c.drawRoundRect(mR, dp(getContext(), 11), dp(getContext(), 11), mPaint);
            mText.setColor(Ver.SEVENTEEN ? mC.onTertiaryContainer : mC.onPrimaryContainer);
            c.drawText(tag, mR.left + dp(getContext(), 10), mR.bottom - dp(getContext(), 7), mText);
            mText.setTextSize(dp(getContext(), 10));
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            final int n = mGain.length;
            if (n == 0) return false;
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: {
                    getParent().requestDisallowInterceptTouchEvent(true);
                    int best = 0;
                    for (int i = 1; i < n; i++) {
                        if (Math.abs(px(i) - e.getX()) < Math.abs(px(best) - e.getX())) best = i;
                    }
                    mSel = best;
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    // fall through
                }
                case MotionEvent.ACTION_MOVE: {
                    final int g = gainAt(e.getY());
                    if (g != mGain[mSel]) {
                        mGain[mSel] = g;
                        if (mListener != null) mListener.onBand(mSel, g, false);
                    }
                    invalidate();
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (mListener != null) mListener.onBand(mSel, mGain[mSel], true);
                    return true;
            }
            return true;
        }
    }

    /** The equalizer as a row of upright sliders, value on top and frequency below. */
    static final class EqBars extends View {
        private final PageActivity.C mC;
        private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mText = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF mR = new RectF();
        private int[] mFreq = new int[0];
        private int[] mGain = new int[0];
        private int mSel, mDrag = -1;
        private OnBand mListener;

        EqBars(Context c, PageActivity.C colors) {
            super(c);
            mC = colors;
            mText.setTextAlign(Paint.Align.CENTER);
        }

        void set(int[] freq, int[] gains, int selected) {
            mFreq = freq;
            mGain = gains.clone();
            mSel = Math.min(selected, gains.length - 1);
            invalidate();
        }

        void setOnBand(OnBand l) {
            mListener = l;
        }

        @Override
        protected void onMeasure(int w, int h) {
            setMeasuredDimension(MeasureSpec.getSize(w), (int) dp(getContext(), 230));
        }

        private float top() {
            return dp(getContext(), 22);
        }

        private float bottom() {
            return getHeight() - dp(getContext(), 22);
        }

        @Override
        protected void onDraw(Canvas c) {
            final int n = mGain.length;
            if (n == 0) return;
            final float col = getWidth() / (float) n, tw = Math.min(dp(getContext(), 10), col * .45f);
            mText.setTextSize(dp(getContext(), n > 15 ? 8 : n > 10 ? 9 : 10));
            for (int i = 0; i < n; i++) {
                final float cx = col * (i + .5f), y0 = top(), y1 = bottom();
                final float y = y0 + (y1 - y0) * (150 - mGain[i]) / 300f, mid = (y0 + y1) / 2f;
                final boolean sel = i == mSel;
                mPaint.setColor(sel ? mC.secondaryContainer : PerfWidgets.withAlpha(mC.secondaryContainer, .7f));
                mR.set(cx - tw / 2f, y0, cx + tw / 2f, y1);
                c.drawRoundRect(mR, tw / 2f, tw / 2f, mPaint);
                mPaint.setColor(Ver.SEVENTEEN && mGain[i] > 0 ? mC.tertiary : mC.primary);
                mR.set(cx - tw / 2f, Math.min(y, mid), cx + tw / 2f, Math.max(y, mid));
                c.drawRoundRect(mR, tw / 2f, tw / 2f, mPaint);
                mPaint.setColor(sel ? mC.onSurface : mC.primary);
                mR.set(cx - tw * .9f, y - dp(getContext(), 2), cx + tw * .9f, y + dp(getContext(), 2));
                c.drawRoundRect(mR, dp(getContext(), 2), dp(getContext(), 2), mPaint);
                mText.setColor(sel ? mC.primary : mC.onSurfaceVariant);
                c.drawText(String.format(Locale.ROOT, "%s%.1f", mGain[i] > 0 ? "+" : "", mGain[i] / 10f),
                        cx, y0 - dp(getContext(), 8), mText);
                c.drawText(hzShort(mFreq[i]), cx, getHeight() - dp(getContext(), 6), mText);
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            final int n = mGain.length;
            if (n == 0) return false;
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    getParent().requestDisallowInterceptTouchEvent(true);
                    mDrag = Math.max(0, Math.min(n - 1, (int) (e.getX() / (getWidth() / (float) n))));
                    mSel = mDrag;
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    // fall through
                case MotionEvent.ACTION_MOVE: {
                    if (mDrag < 0) return true;
                    final float y0 = top(), y1 = bottom();
                    final int g = Math.max(-150, Math.min(150, Math.round(150 - (e.getY() - y0) / (y1 - y0) * 300)));
                    if (g != mGain[mDrag]) {
                        mGain[mDrag] = g;
                        if (mListener != null) mListener.onBand(mDrag, g, false);
                        invalidate();
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (mDrag >= 0 && mListener != null) mListener.onBand(mDrag, mGain[mDrag], true);
                    mDrag = -1;
                    return true;
            }
            return true;
        }
    }
}
