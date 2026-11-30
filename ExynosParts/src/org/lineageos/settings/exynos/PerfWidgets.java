/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.settings.exynos;

import android.animation.ArgbEvaluator;
import android.animation.TimeInterpolator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.graphics.Typeface;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.util.PathParser;
import android.view.View;
import android.view.animation.LinearInterpolator;
import android.view.animation.PathInterpolator;

/**
 * The drawn parts of the Performance page, in the Material 3 Expressive style: shapes that
 * morph and spin, springy motion, stroke icons. Everything takes its colours from the
 * caller (ExynosStyle), so it follows the wallpaper colours and dark theme.
 */
final class PerfWidgets {

    /** Overshooting "spring" for things that appear, grow or move into place. */
    static final TimeInterpolator SPRING = new PathInterpolator(0.34f, 1.56f, 0.64f, 1f);
    /** Softer spring for big moves (the gauge). */
    static final TimeInterpolator SPRING_SOFT = new PathInterpolator(0.34f, 1.25f, 0.64f, 1f);
    static final TimeInterpolator EMPHASIZED = new PathInterpolator(0.05f, 0.7f, 0.1f, 1f);

    /** Icons, as 24x24 SVG stroke paths. */
    static final String ICON_STOCK = "M5 19c0-8 6-14 14-14 0 8-6 14-14 14zM5 19l7-7";
    static final String ICON_LIGHT = "M20 4C11 4 6 9 5 18l-1 2M8 14h7M10 10h7";
    static final String ICON_SMOOTH = "M3 9c1.8-2.4 3.6-2.4 5.4 0s3.6 2.4 5.4 0 3.6-2.4 5.4 0"
            + "M3 15c1.8-2.4 3.6-2.4 5.4 0s3.6 2.4 5.4 0 3.6-2.4 5.4 0";
    static final String ICON_FAST = "M13 2L4 14h7l-1 8 9-12h-7z";
    static final String ICON_MAX = "M3.5 17a8.5 8.5 0 1 1 17 0M12 17l4.5-6M7 17h.01M17 17h.01";
    static final String ICON_OC1 = "M12 3c1 4 6 6 6 11a6 6 0 0 1-12 0c0-3 2-4 2-6 1 1 2 2 2 3 1-3 2-5 2-8z";
    static final String ICON_OC2 = "M12 2c3 2.5 5 6 5 10l-2 4H9l-2-4c0-4 2-7.5 5-10z"
            + "M9 16l-2.5 4 3.5-1.5M15 16l2.5 4-3.5-1.5M12 8.5a1.5 1.5 0 1 0 0 3 1.5 1.5 0 0 0 0-3z";
    static final String ICON_BACK = "M19 12H5M12 19l-7-7 7-7";
    static final String ICON_WARN = "M12 3L2 20h20L12 3zM12 10v4M12 17h.01";
    static final String ICON_RESTART = "M3 12a9 9 0 1 0 2.7-6.4L3 8M3 3v5h5";
    static final String ICON_CLOSE = "M6 6l12 12M18 6L6 18";
    static final String ICON_HEAT = "M14 14.76V4a2 2 0 0 0-4 0v10.76a4 4 0 1 0 4 0z";
    static final String ICON_GAME = "M6 8h12a4 4 0 0 1 4 4v2a3.5 3.5 0 0 1-6.2 2.2L14.5 15h-5"
            + "l-1.3 1.2A3.5 3.5 0 0 1 2 14v-2a4 4 0 0 1 4-4zM7.5 10.5v4M5.5 12.5h4M15.5 11.5h.01M17.5 13.5h.01";
    static final String ICON_APPS_ADD = "M4 4h6v6H4zM14 4h6v6h-6zM4 14h6v6H4zM17 14v6M14 17h6";
    static final String ICON_APP = "M3.8 16.5a8.5 8.5 0 1 1 16.4 0M12.8 7.5l-2.6 4.6h3.6l-2.6 4.6";
    /** Memory section: a RAM chip, stacked apps, squeeze (zram), a drive, a sparkle. */
    static final String ICON_RAM = "M6 6h12v12H6zM9 3v3M12 3v3M15 3v3M9 18v3M12 18v3M15 18v3"
            + "M3 9h3M3 15h3M18 9h3M18 15h3M10 10h4v4h-4z";
    static final String ICON_APPS = "M12 3l9 5-9 5-9-5 9-5zM3 13l9 5 9-5M3 17.5l9 5 9-5";
    static final String ICON_ZRAM = "M12 2v6M9 5l3 3 3-3M12 22v-6M9 19l3-3 3 3M4 12h16";
    static final String ICON_STORAGE = "M5 4h10l4 4v12H5zM8.5 8v3M11.5 8v3M14.5 8v3M8 16h8";
    static final String ICON_OFF = "M5 12h14";
    static final String ICON_SPARKLE = "M11 3l1.8 5.2L18 10l-5.2 1.8L11 17l-1.8-5.2L4 10l5.2-1.8z"
            + "M18.5 14.5l.8 2.2 2.2.8-2.2.8-.8 2.2-.8-2.2-2.2-.8 2.2-.8z";

    private PerfWidgets() {}

    static String iconFor(String profile) {
        switch (profile) {
            case "stock": return ICON_STOCK;
            case "light": return ICON_LIGHT;
            case "fast": return ICON_FAST;
            case "max": return ICON_MAX;
            case "oc1": return ICON_OC1;
            case "oc2": return ICON_OC2;
            default: return ICON_SMOOTH;
        }
    }

    /** A rounded "cookie" (M3 shape): a circle of radius r with `lobes` soft bumps. */
    static Path cookie(int lobes, float r, float amp, float cx, float cy) {
        final Path p = new Path();
        final int steps = 180;
        for (int i = 0; i <= steps; i++) {
            final double t = i * 2 * Math.PI / steps;
            final double rr = r + amp * Math.cos(lobes * t);
            final float x = (float) (cx + rr * Math.cos(t - Math.PI / 2));
            final float y = (float) (cy + rr * Math.sin(t - Math.PI / 2));
            if (i == 0) p.moveTo(x, y); else p.lineTo(x, y);
        }
        p.close();
        return p;
    }

    /** A squircle (superellipse, n = 4.2): the Android 17 icon shape. */
    static Path squircle(float cx, float cy, float r) {
        final Path p = new Path();
        final int steps = 120;
        for (int i = 0; i <= steps; i++) {
            final double a = i * 2 * Math.PI / steps, c = Math.cos(a), s = Math.sin(a);
            final float x = (float) (cx + r * Math.signum(c) * Math.pow(Math.abs(c), 2 / 4.2));
            final float y = (float) (cy + r * Math.signum(s) * Math.pow(Math.abs(s), 2 / 4.2));
            if (i == 0) p.moveTo(x, y); else p.lineTo(x, y);
        }
        p.close();
        return p;
    }

    static int mix(int a, int b, float k) {
        k = Math.max(0f, Math.min(1f, k));
        final int ar = Color.red(a), ag = Color.green(a), ab = Color.blue(a), aa = Color.alpha(a);
        return Color.argb(Math.round(aa + (Color.alpha(b) - aa) * k), Math.round(ar + (Color.red(b) - ar) * k),
                Math.round(ag + (Color.green(b) - ag) * k), Math.round(ab + (Color.blue(b) - ab) * k));
    }

    /** False when "Remove animations" is on. */
    static boolean motionOn() {
        return ValueAnimator.areAnimatorsEnabled();
    }

    /** Loops 0..1 forever (for spinning shapes); paused while the view is detached. */
    static ValueAnimator loop(View v, long ms) {
        final ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
        a.setDuration(ms);
        a.setRepeatCount(ValueAnimator.INFINITE);
        a.setInterpolator(new LinearInterpolator());
        a.addUpdateListener(x -> v.invalidate());
        return a;
    }

    // ---------------------------------------------------------------------------------

    /** A 24x24 stroke icon, scaled to its bounds. */
    static final class IconDrawable extends Drawable {
        private final Path mPath;
        private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float mStroke;

        IconDrawable(String data, int color) {
            this(data, color, 2f);
        }

        IconDrawable(String data, int color, float stroke) {
            mPath = PathParser.createPathFromPathData(data);
            mStroke = stroke;
            mPaint.setStyle(Paint.Style.STROKE);
            mPaint.setStrokeCap(Paint.Cap.ROUND);
            mPaint.setStrokeJoin(Paint.Join.ROUND);
            mPaint.setColor(color);
        }

        void setColor(int color) {
            mPaint.setColor(color);
            invalidateSelf();
        }

        @Override
        public void draw(Canvas canvas) {
            final float s = Math.min(getBounds().width(), getBounds().height()) / 24f;
            mPaint.setStrokeWidth(mStroke);
            canvas.save();
            canvas.translate(getBounds().left, getBounds().top);
            canvas.scale(s, s);
            canvas.drawPath(mPath, mPaint);
            canvas.restore();
        }

        @Override
        public void setAlpha(int alpha) {
            mPaint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter cf) {
            mPaint.setColorFilter(cf);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    // ---------------------------------------------------------------------------------

    /**
     * Leading icon of a profile or memory row.
     *
     * Android 16: a rounded square that, once the row is selected, spins away and gives way
     * to a cookie shape (spinning slowly for a profile), with a solid symbol on it.
     * Android 17: a squircle that, once selected, turns into a primary-to-tertiary squircle
     * with a quarter turn and a little overshoot, with a two-tone symbol on it.
     */
    static final class LeadIcon extends View {
        private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mIconPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mGlyphPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF mRect = new RectF();
        private final ArgbEvaluator mArgb = new ArgbEvaluator();
        private Path mIcon;
        private String mGlyph;
        private Path mCookie, mSquircle;
        private LinearGradient mGradient;
        private float mProgress;     // 0 = square, 1 = cookie / gradient squircle
        private boolean mSelected, mSpin;
        private int mSquare, mShape, mShape2, mIconOff, mAccentOff, mIconOn;
        private ValueAnimator mMorph, mLoop;

        LeadIcon(Context c) {
            super(c);
            mIconPaint.setStyle(Paint.Style.STROKE);
            mIconPaint.setStrokeCap(Paint.Cap.ROUND);
            mIconPaint.setStrokeJoin(Paint.Join.ROUND);
            mLoop = loop(this, 16000);
        }

        /** A plain stroke icon (24x24 path data). */
        void setIcon(String data) {
            mIcon = PathParser.createPathFromPathData(data);
            mGlyph = null;
            invalidate();
        }

        /** One of the symbols in Glyphs (a profile id, "apps:...", "zram:..", "wb:.."). */
        void setGlyph(String id) {
            if (!Glyphs.has(id)) return;
            mGlyph = id;
            mIcon = null;
            invalidate();
        }

        /** square: colour when not selected; shape: the selected shape; icon colours off and on it. */
        void setColors(int square, int shape, int iconOff, int iconOn) {
            setColors(square, shape, shape, iconOff, iconOff, iconOn);
        }

        /** Android 17: the selected squircle blends shape into shape2; accentOff: the symbol's second colour. */
        void setColors(int square, int shape, int shape2, int iconOff, int accentOff, int iconOn) {
            mSquare = square;
            mShape = shape;
            mShape2 = shape2;
            mIconOff = iconOff;
            mAccentOff = accentOff;
            mIconOn = iconOn;
            mGradient = null;
            invalidate();
        }

        void setSpin(boolean spin) {
            mSpin = spin;
            updateLoop();
        }

        /** Replays the selected shape's entrance (the hero shows a newly chosen profile). */
        void pop() {
            if (!mSelected || !motionOn()) return;
            if (mMorph != null) mMorph.cancel();
            mProgress = 0.35f;
            mMorph = ValueAnimator.ofFloat(mProgress, 1f);
            mMorph.setDuration(600);
            mMorph.setInterpolator(SPRING);
            mMorph.addUpdateListener(a -> {
                mProgress = (float) a.getAnimatedValue();
                invalidate();
            });
            mMorph.start();
        }

        void setSelectedShape(boolean selected, boolean animated) {
            if (mSelected == selected && mMorph == null) {
                mProgress = selected ? 1f : 0f;
                invalidate();
                return;
            }
            mSelected = selected;
            if (mMorph != null) mMorph.cancel();
            mMorph = null;
            if (!animated || !motionOn()) {
                mProgress = selected ? 1f : 0f;
                invalidate();
                updateLoop();
                return;
            }
            mMorph = ValueAnimator.ofFloat(mProgress, selected ? 1f : 0f);
            mMorph.setDuration(selected ? 550 : 300);
            mMorph.setInterpolator(selected ? SPRING : EMPHASIZED);
            mMorph.addUpdateListener(a -> {
                mProgress = (float) a.getAnimatedValue();
                invalidate();
            });
            mMorph.start();
            updateLoop();
        }

        private void updateLoop() {
            if (mSelected && mSpin && !Ver.SEVENTEEN && isAttachedToWindow() && motionOn()) {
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
            mCookie = cookie(9, r * 0.86f, r * 0.095f, w / 2f, h / 2f);
            mSquircle = squircle(w / 2f, h / 2f, r * 0.96f);
            mGradient = null;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final float w = getWidth(), h = getHeight(), cx = w / 2f, cy = h / 2f;
            final float p = Math.max(0f, mProgress);
            final float sq = Math.min(1f, p);
            int cut;

            if (Ver.SEVENTEEN) {
                if (sq < 1f && mSquircle != null) {
                    mPaint.setShader(null);
                    mPaint.setColor(mSquare);
                    mPaint.setAlpha(Math.round(255 * (1f - sq)));
                    canvas.drawPath(mSquircle, mPaint);
                }
                if (p > 0f && mSquircle != null) {
                    if (mGradient == null) {
                        mGradient = new LinearGradient(0, 0, w, h, mShape, mShape2, Shader.TileMode.CLAMP);
                    }
                    canvas.save();
                    canvas.rotate(-90f * (1f - p), cx, cy);
                    final float s = 0.7f + 0.3f * p;
                    canvas.scale(s, s, cx, cy);
                    mPaint.setColor(Color.WHITE);
                    mPaint.setShader(mGradient);
                    mPaint.setAlpha(Math.round(255 * Math.min(1f, p * 1.6f)));
                    canvas.drawPath(mSquircle, mPaint);
                    mPaint.setShader(null);
                    canvas.restore();
                }
                cut = mix(mSquare, mShape, sq);
            } else {
                // The square shrinks and turns away.
                if (sq < 1f) {
                    canvas.save();
                    final float s = 1f - 0.6f * sq;
                    canvas.rotate(45f * sq, cx, cy);
                    canvas.scale(s, s, cx, cy);
                    mPaint.setColor(mSquare);
                    mPaint.setAlpha(Math.round(255 * (1f - sq)));
                    final float rad = w / 3f;
                    mRect.set(0, 0, w, h);
                    canvas.drawRoundRect(mRect, rad, rad, mPaint);
                    canvas.restore();
                }
                // The cookie grows in, overshooting a little.
                if (p > 0f && mCookie != null) {
                    canvas.save();
                    final float spin = mLoop.isStarted() ? 360f * (float) mLoop.getAnimatedValue() : 0f;
                    canvas.rotate(-90f * (1f - Math.min(1f, p)) + spin, cx, cy);
                    canvas.scale(p, p, cx, cy);
                    mPaint.setColor(mShape);
                    mPaint.setAlpha(Math.round(255 * Math.min(1f, p * 1.5f)));
                    canvas.drawPath(mCookie, mPaint);
                    canvas.restore();
                }
                cut = sq > 0.5f ? mShape : mSquare;
            }

            final int fg = (int) mArgb.evaluate(sq, mIconOff, mIconOn);
            if (mGlyph != null) {
                final float size = w * 0.625f;
                Glyphs.draw(canvas, mGlyph, cx - size / 2f, cy - size / 2f, size, fg,
                        (int) mArgb.evaluate(sq, mAccentOff, mIconOn), cut, mGlyphPaint);
            } else if (mIcon != null) {
                final float size = w / 2f;
                final float s = size / 24f;
                canvas.save();
                canvas.translate(cx - size / 2f, cy - size / 2f);
                canvas.scale(s, s);
                mIconPaint.setStrokeWidth(2f);
                mIconPaint.setColor(fg);
                canvas.drawPath(mIcon, mIconPaint);
                canvas.restore();
            }
        }
    }

    // ---------------------------------------------------------------------------------

    /**
     * The Android 16 speed dial of the hero card: a 240 degree track and, over it, a wavy arc
     * up to the chosen profile's level, ending in a dot; in the middle the chosen profile's
     * symbol on a slowly turning cookie. A newly chosen profile's symbol pops in.
     */
    static final class Gauge extends View {
        private static final float VW = 200f, VH = 172f, CX = 100f, CY = 100f, R = 76f;
        private static final float START = 150f, SWEEP = 240f;
        private static final int WAVES = 22;

        private final Paint mTrack = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mArc = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mGlyphPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path mWave = new Path();
        private final Path mCookie = cookie(9, 40f, 3.4f, CX, CY);
        private String mGlyph;
        private float mFrac, mPop = 1f;
        private boolean mOc;
        private int mOnContainer, mPrimary, mError, mOnPrimary, mOnError;
        private ValueAnimator mFracAnim, mPopAnim;
        private final ValueAnimator mLoop;

        Gauge(Context c) {
            super(c);
            for (Paint p : new Paint[] {mTrack, mArc}) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeCap(Paint.Cap.ROUND);
                p.setStrokeJoin(Paint.Join.ROUND);
                p.setStrokeWidth(12f);
            }
            mLoop = loop(this, 18000);
        }

        void setColors(int onContainer, int primary, int error, int onPrimary, int onError) {
            mOnContainer = onContainer;
            mPrimary = primary;
            mError = error;
            mOnPrimary = onPrimary;
            mOnError = onError;
            invalidate();
        }

        /** level 0..6 of the chosen profile, its symbol (Glyphs id). */
        void setLevel(int level, boolean oc, String glyph, boolean animated) {
            mOc = oc;
            final boolean newGlyph = mGlyph != null && !mGlyph.equals(glyph);
            mGlyph = glyph;
            final float target = (level + 0.6f) / 6.6f;
            if (mFracAnim != null) mFracAnim.cancel();
            if (animated && motionOn()) {
                mFracAnim = ValueAnimator.ofFloat(mFrac, target);
                mFracAnim.setDuration(1100);
                mFracAnim.setInterpolator(SPRING_SOFT);
                mFracAnim.addUpdateListener(a -> {
                    mFrac = (float) a.getAnimatedValue();
                    invalidate();
                });
                mFracAnim.start();
            } else {
                mFrac = target;
            }
            if (newGlyph && animated && motionOn()) {
                if (mPopAnim != null) mPopAnim.cancel();
                mPopAnim = ValueAnimator.ofFloat(0f, 1f);
                mPopAnim.setDuration(650);
                mPopAnim.setInterpolator(SPRING);
                mPopAnim.addUpdateListener(a -> {
                    mPop = (float) a.getAnimatedValue();
                    invalidate();
                });
                mPopAnim.start();
            }
            updateLoop();
            invalidate();
        }

        private void updateLoop() {
            if (isAttachedToWindow() && motionOn()) {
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
        protected void onMeasure(int wSpec, int hSpec) {
            final int w = MeasureSpec.getSize(wSpec);
            setMeasuredDimension(w, Math.round(w * VH / VW));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final float s = getWidth() / VW;
            final float t = mLoop.isStarted() ? (float) mLoop.getAnimatedValue() : 0f;
            canvas.save();
            canvas.scale(s, s);
            final int accent = mOc ? mError : mPrimary;
            final float frac = Math.max(0.02f, Math.min(1.06f, mFrac));
            final float end = SWEEP * frac;

            // The rest of the track, a small gap after the wave, and a dot at its end.
            mTrack.setColor(withAlpha(mOnContainer, 0.16f));
            if (end + 8f < SWEEP) canvas.drawArc(CX - R, CY - R, CX + R, CY + R, START + end + 8f,
                    SWEEP - end - 8f, false, mTrack);
            mFill.setColor(accent);
            final double tip = Math.toRadians(START + SWEEP);
            canvas.drawCircle(CX + R * (float) Math.cos(tip), CY + R * (float) Math.sin(tip), 4f, mFill);

            // The wave: it drifts along the arc (still with "Remove animations" on).
            mWave.rewind();
            final double phase = 2 * Math.PI * 18 * t;
            final int steps = Math.max(2, Math.round(end / 1.5f));
            for (int i = 0; i <= steps; i++) {
                final double a = Math.toRadians(START + end * i / steps);
                final double k = Math.toRadians(end * i / steps);
                final double rr = R + 3.2 * Math.sin(WAVES * k - phase);
                final float x = (float) (CX + rr * Math.cos(a)), y = (float) (CY + rr * Math.sin(a));
                if (i == 0) mWave.moveTo(x, y); else mWave.lineTo(x, y);
            }
            mArc.setColor(accent);
            canvas.drawPath(mWave, mArc);

            // The cookie and the chosen profile's symbol, popping in when it changes.
            canvas.save();
            canvas.rotate(360f * t, CX, CY);
            canvas.drawPath(mCookie, mFill);
            canvas.restore();
            if (mGlyph != null) {
                final float pop = Math.max(0f, mPop);
                canvas.save();
                canvas.rotate(-70f * (1f - pop), CX, CY);
                final float k = 0.4f + 0.6f * pop;
                canvas.scale(k, k, CX, CY);
                Glyphs.draw(canvas, mGlyph, CX - 22f, CY - 22f, 44f, mOc ? mOnError : mOnPrimary,
                        mOc ? mOnError : mOnPrimary, accent, mGlyphPaint);
                canvas.restore();
            }
            canvas.restore();
        }
    }

    /**
     * One live clock on Android 17: a thick ring that fills primary-into-tertiary up to the
     * clock's share of its maximum, with the speed written inside.
     */
    static final class ClockRing extends View {
        private final Paint mTrack = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mArc = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mValue = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mUnit = new Paint(Paint.ANTI_ALIAS_FLAG);
        private SweepGradient mGradient;
        private int mA, mB;
        private float mFrac;
        private String mText = "", mUnitText = "";
        private ValueAnimator mAnim;

        ClockRing(Context c) {
            super(c);
            for (Paint p : new Paint[] {mTrack, mArc}) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeCap(Paint.Cap.ROUND);
            }
            mValue.setTextAlign(Paint.Align.CENTER);
            mValue.setTypeface(Typeface.create(Typeface.DEFAULT, 650, false));
            mUnit.setTextAlign(Paint.Align.CENTER);
        }

        void setColors(int track, int a, int b, int text, int unit) {
            mTrack.setColor(track);
            mA = a;
            mB = b;
            mGradient = null;
            mValue.setColor(text);
            mUnit.setColor(unit);
            invalidate();
        }

        void setValue(String text, String unit, float frac) {
            mText = text;
            mUnitText = unit;
            frac = Math.max(0.02f, Math.min(1f, frac));
            if (mAnim != null) mAnim.cancel();
            if (!motionOn() || !isAttachedToWindow()) {
                mFrac = frac;
                invalidate();
                return;
            }
            mAnim = ValueAnimator.ofFloat(mFrac, frac);
            mAnim.setDuration(900);
            mAnim.setInterpolator(SPRING_SOFT);
            mAnim.addUpdateListener(a -> {
                mFrac = (float) a.getAnimatedValue();
                invalidate();
            });
            mAnim.start();
        }

        @Override
        protected void onMeasure(int wSpec, int hSpec) {
            final int w = MeasureSpec.getSize(wSpec);
            setMeasuredDimension(w, w);
        }

        @Override
        protected void onSizeChanged(int w, int h, int ow, int oh) {
            mGradient = null;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final float w = getWidth(), cx = w / 2f, cy = getHeight() / 2f;
            final float stroke = w * 0.105f, r = w / 2f - stroke;
            mTrack.setStrokeWidth(stroke);
            mArc.setStrokeWidth(stroke);
            canvas.drawCircle(cx, cy, r, mTrack);
            if (mGradient == null) {
                mGradient = new SweepGradient(cx, cy, new int[] {mA, mB, mA}, new float[] {0f, 0.8f, 1f});
                final android.graphics.Matrix m = new android.graphics.Matrix();
                m.setRotate(-90f, cx, cy);
                mGradient.setLocalMatrix(m);
            }
            mArc.setShader(mGradient);
            canvas.drawArc(cx - r, cy - r, cx + r, cy + r, -90f, 360f * Math.min(1f, mFrac), false, mArc);
            mValue.setTextSize(w * 0.24f);
            mUnit.setTextSize(w * 0.13f);
            canvas.drawText(mText, cx, cy + w * 0.05f, mValue);
            canvas.drawText(mUnitText, cx, cy + w * 0.22f, mUnit);
        }
    }

    static int withAlpha(int color, float alpha) {
        return (color & 0x00FFFFFF) | (Math.round(255 * alpha * ((color >>> 24) / 255f)) << 24);
    }

    // ---------------------------------------------------------------------------------

    /** Radio button whose dot springs in. */
    static final class Radio extends View {
        private final Paint mRingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mDotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path mTick = PathParser.createPathFromPathData("M6.5 12.5l3.6 3.6 7.6-8.1");
        private final RectF mBox = new RectF();
        private float mDot;
        private int mOff, mOn, mTickColor = Color.WHITE;
        private ValueAnimator mAnim;

        Radio(Context c) {
            super(c);
            mRingPaint.setStyle(Paint.Style.STROKE);
        }

        void setColors(int off, int on) {
            mOff = off;
            mOn = on;
            invalidate();
        }

        /** Android 17: colour of the tick in the filled box. */
        void setTickColor(int color) {
            mTickColor = color;
            invalidate();
        }

        void setChecked(boolean checked, boolean animated) {
            if (mAnim != null) mAnim.cancel();
            if (!animated || !motionOn()) {
                mDot = checked ? 1f : 0f;
                invalidate();
                return;
            }
            mAnim = ValueAnimator.ofFloat(mDot, checked ? 1f : 0f);
            mAnim.setDuration(checked ? 350 : 200);
            mAnim.setInterpolator(checked ? SPRING : EMPHASIZED);
            mAnim.addUpdateListener(a -> {
                mDot = (float) a.getAnimatedValue();
                invalidate();
            });
            mAnim.start();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final float d = getWidth();
            final float stroke = d / 10f;
            if (Ver.SEVENTEEN) {
                // A rounded box: outlined when off; filled with a tick that springs in when on.
                mBox.set(stroke / 2f, stroke / 2f, d - stroke / 2f, d - stroke / 2f);
                final float rad = d * 0.3f;
                if (mDot < 1f) {
                    mRingPaint.setStyle(Paint.Style.STROKE);
                    mRingPaint.setStrokeWidth(stroke);
                    mRingPaint.setColor(mOff);
                    canvas.drawRoundRect(mBox, rad, rad, mRingPaint);
                }
                if (mDot > 0f) {
                    canvas.save();
                    final float k = 0.6f + 0.4f * mDot;
                    canvas.scale(k, k, d / 2f, d / 2f);
                    mDotPaint.setStyle(Paint.Style.FILL);
                    mDotPaint.setColor(mOn);
                    mDotPaint.setAlpha(Math.round(255 * Math.min(1f, mDot)));
                    mBox.set(0, 0, d, d);
                    canvas.drawRoundRect(mBox, rad, rad, mDotPaint);
                    canvas.scale(d / 24f, d / 24f);
                    mDotPaint.setStyle(Paint.Style.STROKE);
                    mDotPaint.setStrokeWidth(2.6f);
                    mDotPaint.setStrokeCap(Paint.Cap.ROUND);
                    mDotPaint.setStrokeJoin(Paint.Join.ROUND);
                    mDotPaint.setColor(mTickColor);
                    canvas.drawPath(mTick, mDotPaint);
                    canvas.restore();
                }
                return;
            }
            mRingPaint.setStyle(Paint.Style.STROKE);
            mRingPaint.setStrokeWidth(stroke);
            mRingPaint.setColor(mDot > 0.01f ? mOn : mOff);
            canvas.drawCircle(d / 2f, d / 2f, d / 2f - stroke / 2f, mRingPaint);
            if (mDot > 0f) {
                mDotPaint.setColor(mOn);
                canvas.drawCircle(d / 2f, d / 2f, d / 4f * mDot, mDotPaint);
            }
        }
    }

    // ---------------------------------------------------------------------------------

    /** Five capsules showing how strong a profile is. */
    static final class Pills extends View {
        private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF mRect = new RectF();
        private int mFilled, mOn, mOn2, mOff;

        Pills(Context c) {
            super(c);
        }

        void set(int filled, int on, int off) {
            set(filled, on, on, off);
        }

        /** Android 17: the filled dots blend on into on2. */
        void set(int filled, int on, int on2, int off) {
            mFilled = filled;
            mOn = on;
            mOn2 = on2;
            mOff = off;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (Ver.SEVENTEEN) {
                final float d = getHeight(), gap = d * 0.5f;
                for (int i = 0; i < 5; i++) {
                    final float x = i * (d + gap);
                    mPaint.setColor(i < mFilled ? mix(mOn, mOn2, i / 4f) : mOff);
                    mRect.set(x, 0, x + d, d);
                    canvas.drawRoundRect(mRect, d * 0.38f, d * 0.38f, mPaint);
                }
                return;
            }
            final float h = getHeight(), unit = h * 3f, wide = h * 4f, gap = h * 0.67f;
            float x = 0;
            for (int i = 0; i < 5; i++) {
                final boolean on = i < mFilled;
                final float w = on ? wide : unit;
                mPaint.setColor(on ? mOn : mOff);
                mRect.set(x, 0, x + w, h);
                canvas.drawRoundRect(mRect, h / 2f, h / 2f, mPaint);
                x += w + gap;
            }
        }
    }

    // ---------------------------------------------------------------------------------

    /**
     * Bar for a live clock; glides to each new value. On Android 16 the filled part is a
     * wave that keeps drifting (M3 Expressive wavy progress), a gap and the plain track after it.
     */
    static final class Bar extends View {
        private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mLine = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF mRect = new RectF();
        private final Path mPath = new Path();
        private final ValueAnimator mLoop;
        private float mFrac;
        private int mTrack, mFill;
        private ValueAnimator mAnim;

        Bar(Context c) {
            super(c);
            mLine.setStyle(Paint.Style.STROKE);
            mLine.setStrokeCap(Paint.Cap.ROUND);
            mLine.setStrokeJoin(Paint.Join.ROUND);
            mLoop = loop(this, 1200);
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (!Ver.SEVENTEEN && motionOn()) mLoop.start();
        }

        @Override
        protected void onDetachedFromWindow() {
            mLoop.cancel();
            super.onDetachedFromWindow();
        }

        void setColors(int track, int fill) {
            mTrack = track;
            mFill = fill;
            invalidate();
        }

        void setFraction(float frac) {
            frac = Math.max(0.04f, Math.min(1f, frac));
            if (mAnim != null) mAnim.cancel();
            if (!motionOn() || !isAttachedToWindow()) {
                mFrac = frac;
                invalidate();
                return;
            }
            mAnim = ValueAnimator.ofFloat(mFrac, frac);
            mAnim.setDuration(900);
            mAnim.setInterpolator(SPRING_SOFT);
            mAnim.addUpdateListener(a -> {
                mFrac = (float) a.getAnimatedValue();
                invalidate();
            });
            mAnim.start();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final float w = getWidth(), h = getHeight();
            if (!Ver.SEVENTEEN) {
                final float stroke = h / 3f, amp = h / 6f, cy = h / 2f, x0 = stroke / 2f;
                final float end = x0 + (w - stroke) * Math.max(0f, Math.min(1f, mFrac));
                mLine.setStrokeWidth(stroke);
                mLine.setColor(mTrack);
                if (end + stroke * 2.2f < w - x0) canvas.drawLine(end + stroke * 2.2f, cy, w - x0, cy, mLine);
                final double phase = mLoop.isStarted() ? 2 * Math.PI * (float) mLoop.getAnimatedValue() : 0;
                final float wl = h * 1.6f;
                mPath.rewind();
                mPath.moveTo(x0, cy);
                for (float x = x0; x <= end; x += 1.5f) {
                    mPath.lineTo(x, cy + amp * (float) Math.sin(2 * Math.PI * x / wl - phase));
                }
                mLine.setColor(mFill);
                canvas.drawPath(mPath, mLine);
                return;
            }
            mPaint.setColor(mTrack);
            mRect.set(0, 0, w, h);
            canvas.drawRoundRect(mRect, h / 2f, h / 2f, mPaint);
            mPaint.setColor(mFill);
            mRect.set(0, 0, Math.max(h, w * Math.min(1f, mFrac)), h);
            canvas.drawRoundRect(mRect, h / 2f, h / 2f, mPaint);
        }
    }

    // ---------------------------------------------------------------------------------

    /**
     * RAM in use as an M3 Expressive wavy ring: a plain track and, over it, a wavy arc for
     * the used part. The arc glides to each new reading and its wave drifts slowly while
     * the ring is on screen (a still wave when "Remove animations" is on).
     */
    static final class RamRing extends View {
        private static final int WAVES = 12;
        private final Paint mTrackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path mPath = new Path();
        private final ValueAnimator mLoop;
        private float mFrac;
        private ValueAnimator mAnim;

        RamRing(Context c) {
            super(c);
            for (Paint p : new Paint[] {mTrackPaint, mFillPaint}) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeCap(Paint.Cap.ROUND);
                p.setStrokeJoin(Paint.Join.ROUND);
            }
            mLoop = loop(this, 7000);
        }

        void setColors(int track, int fill) {
            mTrackPaint.setColor(track);
            mFillPaint.setColor(fill);
            invalidate();
        }

        void setFraction(float frac) {
            frac = Math.max(0.02f, Math.min(1f, frac));
            if (mAnim != null) mAnim.cancel();
            if (!motionOn() || !isAttachedToWindow()) {
                mFrac = frac;
                invalidate();
                return;
            }
            mAnim = ValueAnimator.ofFloat(mFrac, frac);
            mAnim.setDuration(900);
            mAnim.setInterpolator(SPRING_SOFT);
            mAnim.addUpdateListener(a -> {
                mFrac = (float) a.getAnimatedValue();
                invalidate();
            });
            mAnim.start();
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (motionOn()) mLoop.start();
        }

        @Override
        protected void onDetachedFromWindow() {
            mLoop.cancel();
            super.onDetachedFromWindow();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final float w = getWidth(), cx = w / 2f, cy = getHeight() / 2f;
            final float stroke = w * 0.075f;
            final float r = Math.min(w, getHeight()) / 2f - stroke * 1.4f;
            final float amp = stroke * 0.32f;
            final float phase = mLoop.isStarted() ? (float) (2 * Math.PI * (float) mLoop.getAnimatedValue()) : 0f;
            mTrackPaint.setStrokeWidth(stroke);
            mFillPaint.setStrokeWidth(stroke);

            // Track: the rest of the circle, with a small gap at both ends of the wave.
            final float sweep = 360f * Math.min(1f, Math.max(0f, mFrac));
            final float gap = sweep >= 359f ? 0f : (float) Math.toDegrees(stroke * 1.6f / r);
            if (sweep + 2 * gap < 360f) {
                final float start = -90f + sweep + gap;
                canvas.drawArc(cx - r, cy - r, cx + r, cy + r, start, 360f - sweep - 2 * gap,
                        false, mTrackPaint);
            }

            // Used part: a wave along the circle, clockwise from the top.
            mPath.rewind();
            final int steps = Math.max(2, Math.round(sweep / 2f));
            for (int i = 0; i <= steps; i++) {
                final double t = Math.toRadians(-90f + sweep * i / steps);
                final double rr = r + amp * Math.sin(WAVES * (t + Math.PI / 2) + phase);
                final float x = (float) (cx + rr * Math.cos(t));
                final float y = (float) (cy + rr * Math.sin(t));
                if (i == 0) mPath.moveTo(x, y); else mPath.lineTo(x, y);
            }
            canvas.drawPath(mPath, mFillPaint);
        }
    }

    // ---------------------------------------------------------------------------------

    /** M3 Expressive loading indicator: a shape that keeps turning and changing form. */
    static final class Loader extends View {
        private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final ValueAnimator mLoop;

        Loader(Context c, int color) {
            super(c);
            mPaint.setColor(color);
            mLoop = loop(this, 1600);
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (motionOn()) mLoop.start();
        }

        @Override
        protected void onDetachedFromWindow() {
            mLoop.cancel();
            super.onDetachedFromWindow();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final float t = mLoop.isStarted() ? (float) mLoop.getAnimatedValue() : 0f;
            final float w = getWidth(), r = w / 2f * 0.82f;
            // Bumps come and go twice per turn: circle -> cookie -> circle -> soft burst.
            final float amp = r * 0.14f * (float) Math.abs(Math.sin(2 * Math.PI * t));
            final int lobes = t < 0.5f ? 7 : 5;
            final float scale = 1f + 0.06f * (float) Math.sin(4 * Math.PI * t);
            canvas.save();
            canvas.rotate(360f * t, w / 2f, w / 2f);
            canvas.scale(scale, scale, w / 2f, w / 2f);
            canvas.drawPath(cookie(lobes, r - amp * 0.3f, amp, w / 2f, w / 2f), mPaint);
            canvas.restore();
        }
    }
}
