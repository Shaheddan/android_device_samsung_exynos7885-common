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
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;
import android.view.animation.LinearInterpolator;

/**
 * A gaming level's icon on the Performance page (symbols in Glyphs, "game:<level>").
 *
 * Not chosen: the symbol on a rounded square (Android 15 and 16) or a squircle (17), like a
 * profile's. Chosen, Android 15 and 16: an 8-lobed shape in the tertiary colour that turns
 * the other way from the profiles' shape, with the symbol bobbing like an idle game
 * character; it hops in when picked. Android 17: a squircle whose tertiary-to-primary blend
 * slowly turns round; it presses in with a ring going out when picked.
 *
 * The hop and the ring go a little outside the view: its parent must not clip children.
 * Everything stops with "Remove animations" and while the view is off screen.
 */
final class GameIcon extends View {

    private static final long TURN_MS = 9000, BOB_MS = 2200, BLEND_MS = 7000;

    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mRing = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mGlyphPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF mRect = new RectF();
    private final Matrix mMatrix = new Matrix();
    private final ArgbEvaluator mArgb = new ArgbEvaluator();
    private final ValueAnimator mLoop;
    private final long mStart = SystemClock.uptimeMillis();
    private String mGlyph;
    private Path mCookie, mSquircle;
    private LinearGradient mGradient;
    private boolean mChosen;
    private float mOn;          // 0 = not chosen .. 1 = chosen
    private float mPick = 1f;   // the hop / press when picked: 0 .. 1 (1 = done)
    private int mSquare, mShape, mShape2, mIconOff, mAccentOff, mIconOn;
    private ValueAnimator mFade, mPickAnim;

    GameIcon(Context c) {
        super(c);
        mRing.setStyle(Paint.Style.STROKE);
        mLoop = ValueAnimator.ofFloat(0f, 1f);
        mLoop.setDuration(60_000);
        mLoop.setRepeatCount(ValueAnimator.INFINITE);
        mLoop.setInterpolator(new LinearInterpolator());
        mLoop.addUpdateListener(a -> invalidate());
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    void setGlyph(String id) {
        mGlyph = id;
        invalidate();
    }

    /**
     * square: behind the symbol when not chosen; shape, shape2: the chosen shape (Android 17
     * blends the two); iconOff, accentOff: the symbol when not chosen; iconOn: on the shape.
     */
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

    void setChosen(boolean chosen, boolean animated) {
        if (mFade != null) mFade.cancel();
        if (mPickAnim != null) mPickAnim.cancel();
        final boolean picked = chosen && !mChosen;
        mChosen = chosen;
        if (!animated || !PerfWidgets.motionOn()) {
            mOn = chosen ? 1f : 0f;
            mPick = 1f;
            invalidate();
            updateLoop();
            return;
        }
        mFade = ValueAnimator.ofFloat(mOn, chosen ? 1f : 0f);
        mFade.setDuration(chosen ? 420 : 260);
        mFade.setInterpolator(PerfWidgets.EMPHASIZED);
        mFade.addUpdateListener(a -> {
            mOn = (float) a.getAnimatedValue();
            invalidate();
        });
        mFade.start();
        if (picked) {
            mPickAnim = ValueAnimator.ofFloat(0f, 1f);
            mPickAnim.setDuration(Ver.SEVENTEEN ? 800 : 750);
            mPickAnim.setInterpolator(new LinearInterpolator());
            mPickAnim.addUpdateListener(a -> {
                mPick = (float) a.getAnimatedValue();
                invalidate();
            });
            mPickAnim.start();
        }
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
        mCookie = PerfWidgets.cookie(8, r * 0.84f, r * 0.12f, w / 2f, h / 2f);
        mSquircle = squircle(w / 2f, h / 2f, r * 0.96f);
        mGradient = null;
    }

    /** A squircle (superellipse, n = 4.2), the Android 17 icon shape. */
    private static Path squircle(float cx, float cy, float r) {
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

    /** Seconds since the view was made, while the loop runs; 0 otherwise. */
    private float clock() {
        return mLoop.isStarted() ? (SystemClock.uptimeMillis() - mStart) / 1000f : 0f;
    }

    private static float lerp(float a, float b, float k) {
        return a + (b - a) * k;
    }

    private static float easeOut(float k) {
        return 1f - (1f - k) * (1f - k);
    }

    /**
     * The hop (Android 15 and 16) as {dy (in heights), sx, sy, degrees}: up and a little
     * turned, a squash on landing, a small bounce, still.
     */
    private static float[] hop(float k) {
        if (k < 0.35f) {
            final float e = easeOut(k / 0.35f);
            return new float[] {lerp(0f, -0.29f, e), lerp(0.6f, 1.08f, e), lerp(0.6f, 1.08f, e), lerp(0f, 12f, e)};
        } else if (k < 0.62f) {
            final float e = (k - 0.35f) / 0.27f;
            return new float[] {lerp(-0.29f, 0f, e * e), lerp(1.08f, 1.14f, e), lerp(1.08f, 0.84f, e), lerp(12f, 0f, e)};
        } else if (k < 0.8f) {
            final float e = easeOut((k - 0.62f) / 0.18f);
            return new float[] {lerp(0f, -0.0625f, e), lerp(1.14f, 0.97f, e), lerp(0.84f, 1.04f, e), 0f};
        }
        final float e = easeOut((k - 0.8f) / 0.2f);
        return new float[] {lerp(-0.0625f, 0f, e), lerp(0.97f, 1f, e), lerp(1.04f, 1f, e), 0f};
    }

    @Override
    protected void onDraw(Canvas canvas) {
        final float w = getWidth(), h = getHeight(), cx = w / 2f, cy = h / 2f;
        final float on = Math.max(0f, Math.min(1f, mOn)), t = clock();
        int cut;

        canvas.save();
        if (Ver.SEVENTEEN) {
            // The press: in, past full size, back.
            if (mPick < 1f) {
                final float s = mPick < 0.55f ? lerp(0.76f, 1.07f, easeOut(mPick / 0.55f))
                        : lerp(1.07f, 1f, easeOut((mPick - 0.55f) / 0.45f));
                canvas.scale(s, s, cx, cy);
            }
            if (on < 1f && mSquircle != null) {
                mPaint.setShader(null);
                mPaint.setColor(mSquare);
                mPaint.setAlpha(Math.round(Color.alpha(mSquare) * (1f - on)));
                canvas.drawPath(mSquircle, mPaint);
            }
            if (on > 0f && mSquircle != null) {
                if (mGradient == null) {
                    mGradient = new LinearGradient(0, 0, w, h, mShape, mShape2, Shader.TileMode.CLAMP);
                }
                mMatrix.setRotate(360f * (t * 1000f % BLEND_MS) / BLEND_MS, cx, cy);
                mGradient.setLocalMatrix(mMatrix);
                mPaint.setColor(Color.WHITE);
                mPaint.setShader(mGradient);
                mPaint.setAlpha(Math.round(255 * on));
                canvas.drawPath(mSquircle, mPaint);
                mPaint.setShader(null);
            }
            cut = mix(mSquare, mShape, on);
        } else {
            if (mPick < 1f) {
                final float[] k = hop(mPick);
                canvas.translate(0f, k[0] * h);
                canvas.rotate(k[3], cx, h);
                canvas.scale(k[1], k[2], cx, h);
            }
            if (on < 1f) {
                mPaint.setShader(null);
                mPaint.setColor(mSquare);
                mPaint.setAlpha(Math.round(Color.alpha(mSquare) * (1f - on)));
                mRect.set(0, 0, w, h);
                canvas.drawRoundRect(mRect, w / 3f, w / 3f, mPaint);
            }
            if (on > 0f && mCookie != null) {
                canvas.save();
                canvas.rotate(-360f * (t * 1000f % TURN_MS) / TURN_MS, cx, cy);
                canvas.scale(0.6f + 0.4f * on, 0.6f + 0.4f * on, cx, cy);
                mPaint.setShader(null);
                mPaint.setColor(mShape);
                mPaint.setAlpha(Math.round(255 * on));
                canvas.drawPath(mCookie, mPaint);
                canvas.restore();
            }
            cut = on > 0.5f ? mShape : mSquare;
        }

        if (mGlyph != null) {
            final float size = w * 0.625f;
            // The idle bob: up and down by a pixel or two while chosen (Android 15 and 16).
            final float bob = Ver.SEVENTEEN ? 0f : -h * 0.033f * on
                    * (0.5f - 0.5f * (float) Math.cos(2 * Math.PI * (t * 1000f % BOB_MS) / BOB_MS));
            Glyphs.draw(canvas, mGlyph, cx - size / 2f, cy - size / 2f + bob, size,
                    (int) mArgb.evaluate(on, mIconOff, mIconOn),
                    (int) mArgb.evaluate(on, mAccentOff, mIconOn), cut, mGlyphPaint);
        }
        canvas.restore();

        // Android 17: the ring going out from a newly picked level.
        if (Ver.SEVENTEEN && mPick < 1f) {
            final float k = easeOut(mPick);
            mRing.setColor(mShape);
            mRing.setAlpha(Math.round(230 * (1f - mPick)));
            mRing.setStrokeWidth(w * 0.06f);
            final float s = 0.9f + 0.8f * k;
            canvas.save();
            canvas.scale(s, s, cx, cy);
            if (mSquircle != null) canvas.drawPath(mSquircle, mRing);
            canvas.restore();
        }
    }

    private static int mix(int a, int b, float k) {
        k = Math.max(0f, Math.min(1f, k));
        return Color.argb(Math.round(Color.alpha(a) + (Color.alpha(b) - Color.alpha(a)) * k),
                Math.round(Color.red(a) + (Color.red(b) - Color.red(a)) * k),
                Math.round(Color.green(a) + (Color.green(b) - Color.green(a)) * k),
                Math.round(Color.blue(a) + (Color.blue(b) - Color.blue(a)) * k));
    }
}
