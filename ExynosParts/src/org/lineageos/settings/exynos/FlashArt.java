/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.settings.exynos;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.util.PathParser;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

/**
 * Pictures of the Flashlight page. Android 16 (and 15): a torch on a turning 12-lobed
 * shape with a fan of rays that widens and brightens per level. Android 17: a tall
 * five-step light column (tap or drag to set the level) with a glow and motes of light
 * over it while it's on. Every animation follows "Remove animations".
 */
final class FlashArt {

    /** The torch, head up, with its button cut out (24x24). */
    static final String TORCH = "M8 11h8v1.5l-1.5 2.5v6.2a.8.8 0 0 1-.8.8h-3.4a.8.8 0 0 1-.8-.8V15L8 12.5Z"
            + "M11.2 16v2.5h1.6V16Z";

    private FlashArt() {}

    static int mix(int a, int b, float k) {
        k = Math.max(0f, Math.min(1f, k));
        return Color.argb(Math.round(Color.alpha(a) + (Color.alpha(b) - Color.alpha(a)) * k),
                Math.round(Color.red(a) + (Color.red(b) - Color.red(a)) * k),
                Math.round(Color.green(a) + (Color.green(b) - Color.green(a)) * k),
                Math.round(Color.blue(a) + (Color.blue(b) - Color.blue(a)) * k));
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

    /** Base of the two hero pictures: eases on / off and the level, frame by frame. */
    abstract static class Hero extends View {
        protected final PageActivity.C mC;
        protected final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        protected final Path mTorch = PathParser.createPathFromPathData(TORCH);
        protected final float mDp;
        private final ValueAnimator mLoop;
        protected boolean mOn;
        protected int mLevel = 1;
        protected float mShownOn = -1f, mShownLevel = 1f;
        private long mLast;

        Hero(Context c, PageActivity.C colors) {
            super(c);
            mC = colors;
            mDp = c.getResources().getDisplayMetrics().density;
            mLoop = PerfWidgets.loop(this, 10000);
        }

        void set(boolean on, int level) {
            mOn = on;
            mLevel = level;
            if (mShownOn < 0f || !PerfWidgets.motionOn()) {
                mShownOn = on ? 1f : 0f;
                mShownLevel = level;
            }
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

        /** Seconds since boot, after moving the shown values one frame closer. */
        protected float step() {
            final long now = SystemClock.uptimeMillis();
            final float dt = mLast == 0 ? 0.016f : Math.min(0.05f, (now - mLast) / 1000f);
            mLast = now;
            if (PerfWidgets.motionOn()) {
                mShownOn += ((mOn ? 1f : 0f) - mShownOn) * Math.min(1f, dt * 5f);
                mShownLevel += (mLevel - mShownLevel) * Math.min(1f, dt * 7f);
            } else {
                mShownOn = mOn ? 1f : 0f;
                mShownLevel = mLevel;
            }
            return now / 1000f;
        }

        protected void drawTorch(Canvas c, float left, float top, float unit, int color) {
            c.save();
            c.translate(left, top);
            c.scale(unit, unit);
            mPaint.setShader(null);
            mPaint.setStyle(Paint.Style.FILL);
            mPaint.setColor(color);
            c.drawPath(mTorch, mPaint);
            c.restore();
        }
    }

    /** Android 15 / 16: torch on a turning 12-lobed shape, a fan of rays per level. */
    static final class Hero16 extends Hero {
        private float mAngle;

        Hero16(Context c, PageActivity.C colors) {
            super(c, colors);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final float t = step(), on = Math.max(0f, Math.min(1f, mShownOn)), lv = mShownLevel, d = mDp;
            final float w = getWidth(), h = getHeight(), cx = w / 2f, cy = h - 56 * d, head = cy - 16 * d;
            final boolean motion = PerfWidgets.motionOn();
            if (on > 0.02f) {
                final float top = 6 * d, spread = 0.22f + lv * 0.085f, len = head - top;
                final Path fan = new Path();
                fan.moveTo(cx - 12 * d, head);
                fan.lineTo(cx - 12 * d - len * spread, top);
                fan.lineTo(cx + 12 * d + len * spread, top);
                fan.lineTo(cx + 12 * d, head);
                fan.close();
                mPaint.setStyle(Paint.Style.FILL);
                mPaint.setShader(new LinearGradient(0, head, 0, top,
                        PerfWidgets.withAlpha(mC.primary, (0.2f + lv * 0.06f) * on),
                        PerfWidgets.withAlpha(mC.primary, 0f), Shader.TileMode.CLAMP));
                canvas.drawPath(fan, mPaint);
                mPaint.setShader(null);

                // One ray per level, with a bit of light running out along each.
                final int n = Math.round(lv);
                mPaint.setStyle(Paint.Style.STROKE);
                mPaint.setStrokeCap(Paint.Cap.ROUND);
                final int shimmer = mix(mC.primary, Color.WHITE, 0.5f);
                for (int i = 0; i < n; i++) {
                    final double a = n > 1 ? (i / (double) (n - 1) - 0.5) * 2 * Math.atan(spread * 0.8) : 0;
                    final float r0 = 50 * d, r1 = (float) ((len + 4 * d) / Math.cos(a)) * (0.55f + 0.45f * on);
                    final float sx = (float) Math.sin(a), sy = (float) -Math.cos(a), oy = head + 30 * d;
                    mPaint.setColor(PerfWidgets.withAlpha(mC.primary, 0.45f * on));
                    mPaint.setStrokeWidth(3.5f * d);
                    canvas.drawLine(cx + sx * r0, oy + sy * r0, cx + sx * r1, oy + sy * r1, mPaint);
                    if (!motion) continue;
                    final float k = (t * (0.55f + lv * 0.08f) + i * 0.23f) % 1f;
                    final float s0 = r0 + (r1 - r0) * k, s1 = Math.min(r1, s0 + 22 * d);
                    mPaint.setColor(PerfWidgets.withAlpha(shimmer, (1f - k) * on));
                    mPaint.setStrokeWidth(4f * d);
                    canvas.drawLine(cx + sx * s0, oy + sy * s0, cx + sx * s1, oy + sy * s1, mPaint);
                }
            }
            if (motion) mAngle = (mAngle + 0.24f * on) % 360f;   // about 14 degrees a second
            final float amp = 0.05f + 0.02f * on, r = 46 * d;
            mPaint.setStyle(Paint.Style.FILL);
            mPaint.setColor(mix(mC.cardHigh, mC.primaryContainer, on));
            canvas.save();
            canvas.rotate(mAngle, cx, cy);
            canvas.drawPath(PerfWidgets.cookie(12, r * (1f - amp), r * amp, cx, cy), mPaint);
            canvas.restore();
            drawTorch(canvas, cx - 36 * d, cy - 49.5f * d, 3 * d,
                    mix(mC.onSurfaceVariant, mC.onPrimaryContainer, on));
        }
    }

    /** Android 17: the five-step light column on the right; tap or drag it to pick a level. */
    static final class Hero17 extends Hero {
        interface OnLevel {
            void onLevel(int level);
        }

        private final RectF mCol = new RectF();
        private final Path mClip = new Path();
        private OnLevel mListener;
        private boolean mDragging;

        Hero17(Context c, PageActivity.C colors) {
            super(c, colors);
            setFocusable(false);
        }

        void setOnLevel(OnLevel l) {
            mListener = l;
        }

        @Override
        void set(boolean on, int level) {
            super.set(on, level);
            setContentDescription(getContext().getString(R.string.flash_level_of, level));
        }

        @Override
        protected void onSizeChanged(int w, int h, int ow, int oh) {
            final float d = mDp, cw = 86 * d;
            mCol.set(w - cw - 22 * d, 20 * d, w - 22 * d, h - 20 * d);
            mClip.reset();
            mClip.addRoundRect(mCol, 30 * d, 30 * d, Path.Direction.CW);
        }

        private int levelAt(float y) {
            final float step = mCol.height() / Flash.LEVELS;
            return Math.max(1, Math.min(Flash.LEVELS, (int) Math.ceil((mCol.bottom - y) / step)));
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    if (e.getX() < mCol.left - 12 * mDp || e.getY() < mCol.top - 8 * mDp
                            || e.getY() > mCol.bottom + 8 * mDp) {
                        return false;
                    }
                    mDragging = true;
                    getParent().requestDisallowInterceptTouchEvent(true);
                    // fall through
                case MotionEvent.ACTION_MOVE:
                    if (!mDragging) return false;
                    final int n = levelAt(e.getY());
                    if (n != mLevel) {
                        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                        if (mListener != null) mListener.onLevel(n);
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    if (mDragging) performClick();
                    // fall through
                case MotionEvent.ACTION_CANCEL:
                    mDragging = false;
                    return true;
                default:
                    return mDragging;
            }
        }

        @Override
        public boolean performClick() {
            return super.performClick();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final float t = step(), on = Math.max(0f, Math.min(1f, mShownOn)), lv = mShownLevel, d = mDp;
            final float w = getWidth(), h = getHeight();
            final float fillH = mCol.height() * lv / Flash.LEVELS, topY = mCol.bottom - fillH, mid = mCol.centerX();
            if (on > 0.02f) {
                mPaint.setStyle(Paint.Style.FILL);
                mPaint.setShader(new RadialGradient(mid, topY, (90 + lv * 26) * d,
                        PerfWidgets.withAlpha(mC.tertiary, (0.2f + 0.06f * lv) * on),
                        PerfWidgets.withAlpha(mC.tertiary, 0f), Shader.TileMode.CLAMP));
                canvas.drawRect(0, 0, w, h, mPaint);
                mPaint.setShader(null);
                if (PerfWidgets.motionOn()) {
                    final int motes = Math.round(8 + lv * 4);
                    for (int i = 0; i < motes; i++) {
                        final float k = (t * (0.18f + lv * 0.03f) + i * 0.137f) % 1f;
                        final float x = mid + (float) Math.sin(i * 2.3 + t) * (14 + k * 46) * d;
                        final float y = topY - k * (topY - 4 * d);
                        mPaint.setColor(PerfWidgets.withAlpha(i % 2 == 0 ? mC.tertiary : mC.primary,
                                (1f - k) * 0.8f * on));
                        canvas.drawCircle(x, y, (1.6f + (i % 3) * 0.8f) * d, mPaint);
                    }
                }
            }
            mPaint.setStyle(Paint.Style.FILL);
            mPaint.setColor(mC.cardHigh);
            canvas.drawPath(mClip, mPaint);
            canvas.save();
            canvas.clipPath(mClip);
            mPaint.setShader(new LinearGradient(0, mCol.bottom, 0, mCol.top, mC.primary, mC.tertiary,
                    Shader.TileMode.CLAMP));
            mPaint.setAlpha(Math.round(255 * (0.4f + 0.6f * on)));
            canvas.drawRect(mCol.left, topY, mCol.right, mCol.bottom, mPaint);
            mPaint.setShader(null);
            mPaint.setAlpha(255);
            if (on > 0.02f) {
                final float pulse = PerfWidgets.motionOn() ? 0.7f + 0.3f * (float) Math.sin(t * 3) : 1f;
                mPaint.setShader(new LinearGradient(0, topY, 0, topY + 26 * d,
                        PerfWidgets.withAlpha(Color.WHITE, 0.5f * on * pulse), PerfWidgets.withAlpha(Color.WHITE, 0f),
                        Shader.TileMode.CLAMP));
                canvas.drawRect(mCol.left, topY, mCol.right, Math.min(mCol.bottom, topY + 26 * d), mPaint);
                mPaint.setShader(null);
            }
            // gaps between the five steps
            mPaint.setColor(mC.card);
            for (int i = 1; i < Flash.LEVELS; i++) {
                final float y = mCol.top + mCol.height() * i / Flash.LEVELS;
                canvas.drawRect(mCol.left, y - 1.5f * d, mCol.right, y + 1.5f * d, mPaint);
            }
            canvas.restore();
            drawTorch(canvas, mid - 21.6f * d, mCol.bottom - 52 * d, 1.8f * d, mC.onPrimary);
        }
    }

    /**
     * A level's icon: Android 16, a rounded square that turns into a slowly spinning
     * 9-lobed shape when picked; Android 17, a squircle that fills with primary into
     * tertiary when picked. The symbol is the torch with one ray per level.
     */
    static final class LevelIcon extends View {
        private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mGlyphPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF mRect = new RectF();
        private final ArgbEvaluator mArgb = new ArgbEvaluator();
        private final ValueAnimator mLoop;
        private final String mGlyph;
        private Path mCookie, mSquircle;
        private LinearGradient mGradient;
        private float mProgress;
        private boolean mSelected;
        private int mSquare, mShape, mShape2, mIconOff, mAccentOff, mIconOn;
        private ValueAnimator mMorph;

        LevelIcon(Context c, int level) {
            super(c);
            mGlyph = "fl:" + level;
            mLoop = PerfWidgets.loop(this, 16000);
        }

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

        void setChosen(boolean selected, boolean animated) {
            if (mSelected == selected && mMorph == null) {
                mProgress = selected ? 1f : 0f;
                invalidate();
                updateLoop();
                return;
            }
            mSelected = selected;
            if (mMorph != null) mMorph.cancel();
            mMorph = null;
            if (!animated || !PerfWidgets.motionOn()) {
                mProgress = selected ? 1f : 0f;
                invalidate();
                updateLoop();
                return;
            }
            mMorph = ValueAnimator.ofFloat(mProgress, selected ? 1f : 0f);
            mMorph.setDuration(selected ? 550 : 300);
            mMorph.setInterpolator(selected ? PerfWidgets.SPRING : PerfWidgets.EMPHASIZED);
            mMorph.addUpdateListener(a -> {
                mProgress = (float) a.getAnimatedValue();
                invalidate();
            });
            mMorph.start();
            updateLoop();
        }

        private void updateLoop() {
            if (mSelected && !Ver.SEVENTEEN && isAttachedToWindow() && PerfWidgets.motionOn()) {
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
            mCookie = PerfWidgets.cookie(9, r * 0.86f, r * 0.095f, w / 2f, h / 2f);
            mSquircle = squircle(w / 2f, h / 2f, r * 0.96f);
            mGradient = null;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final float w = getWidth(), h = getHeight(), cx = w / 2f, cy = h / 2f;
            final float p = Math.max(0f, mProgress), sq = Math.min(1f, p);
            final int cut;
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
                if (sq < 1f) {
                    canvas.save();
                    final float s = 1f - 0.6f * sq;
                    canvas.rotate(45f * sq, cx, cy);
                    canvas.scale(s, s, cx, cy);
                    mPaint.setColor(mSquare);
                    mPaint.setAlpha(Math.round(255 * (1f - sq)));
                    mRect.set(0, 0, w, h);
                    canvas.drawRoundRect(mRect, w / 3f, w / 3f, mPaint);
                    canvas.restore();
                }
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
            final float size = w * 0.625f;
            Glyphs.draw(canvas, mGlyph, cx - size / 2f, cy - size / 2f, size,
                    (int) mArgb.evaluate(sq, mIconOff, mIconOn), (int) mArgb.evaluate(sq, mAccentOff, mIconOn),
                    cut, mGlyphPaint);
        }
    }

    /** Android 17: how bright the picked level is next to Dim (the driver's own steps). */
    static final class RelBar extends View {
        private final PageActivity.C mC;
        private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float mDp;
        private float mFrac = -1f;
        private int mLevel = 1;
        private ValueAnimator mAnim;

        RelBar(Context c, PageActivity.C colors) {
            super(c);
            mC = colors;
            mDp = c.getResources().getDisplayMetrics().density;
        }

        void set(int level, boolean animated) {
            mLevel = level;
            final float to = Flash.STEP[level - 1] / 9f;
            if (mAnim != null) mAnim.cancel();
            if (mFrac < 0f || !animated || !PerfWidgets.motionOn()) {
                mFrac = to;
                invalidate();
                return;
            }
            mAnim = PageActivity.glide(mFrac, to, 500, a -> {
                mFrac = (float) a.getAnimatedValue();
                invalidate();
            });
            mAnim.start();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final float d = mDp, w = getWidth(), r = 5 * d, top = 4 * d, bottom = 14 * d;
            mPaint.setShader(null);
            mPaint.setColor(mC.cardHigh);
            canvas.drawRoundRect(0, top, w, bottom, r, r, mPaint);
            final float end = Math.max(2 * r, w * Math.max(0f, Math.min(1f, mFrac)));
            mPaint.setShader(new LinearGradient(0, 0, end, 0, mC.primary, mC.tertiary, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(0, top, end, bottom, r, r, mPaint);
            mPaint.setShader(null);
            for (int i = 0; i < Flash.LEVELS; i++) {
                final float x = Math.max(3 * d, Math.min(w - 3 * d, w * Flash.STEP[i] / 9f));
                mPaint.setColor(i < mLevel ? mC.tertiary : PerfWidgets.withAlpha(mC.outline, 0.6f));
                canvas.drawCircle(x, 24 * d, 3 * d, mPaint);
            }
        }
    }
}
