/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.settings.exynos;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.PathParser;
import android.view.View;

/**
 * The picture at the top of Extreme Charging Mode: a battery filled to the current level
 * with a soft wave at its edge, and a badge with a fast bolt and speed lines on its left.
 * Everything moves faster while the mode is on.
 * Android 16: the badge is a 5-pointed soft burst in primary. Android 17: close to Pixel's
 * own picture, a two-tone battery and a calmer 9-sided badge.
 */
final class ExtremeArt extends View {

    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mLine = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF mRect = new RectF();
    private final Path mPath = new Path();
    private final Path mBolt17 = PathParser.createPathFromPathData("M14 2 7 13h5l-1 9 8-12h-5z");
    private final PageActivity.C mC;
    private final android.animation.ValueAnimator mClock;
    private long mStart;
    private float mLevel = -1, mSpeed;
    private int mTargetLevel;
    private boolean mOn;

    ExtremeArt(Context c, PageActivity.C colors) {
        super(c);
        mC = colors;
        mLine.setStyle(Paint.Style.STROKE);
        mLine.setStrokeCap(Paint.Cap.ROUND);
        mClock = PerfWidgets.loop(this, 60_000);
    }

    void set(int level, boolean on) {
        mTargetLevel = Math.max(0, Math.min(100, level));
        if (mLevel < 0 || !mClock.isStarted()) mLevel = mTargetLevel;
        mOn = on;
        if (!mClock.isStarted()) mSpeed = on ? 1 : 0;
        invalidate();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        mStart = System.currentTimeMillis();
        if (PerfWidgets.motionOn()) mClock.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        mClock.cancel();
        super.onDetachedFromWindow();
    }

    private void bolt(Canvas c, float cx, float cy, float s, int col) {
        mPath.rewind();
        mPath.moveTo(cx + 0.1f * s, cy - 0.5f * s);
        mPath.lineTo(cx - 0.32f * s, cy + 0.08f * s);
        mPath.lineTo(cx - 0.02f * s, cy + 0.08f * s);
        mPath.lineTo(cx - 0.1f * s, cy + 0.5f * s);
        mPath.lineTo(cx + 0.32f * s, cy - 0.08f * s);
        mPath.lineTo(cx + 0.02f * s, cy - 0.08f * s);
        mPath.close();
        mPaint.setColor(col);
        c.drawPath(mPath, mPaint);
    }

    /** The battery's fill: up to fx, with a wave of amplitude amp at its edge. */
    private Path fill(float bx, float by, float bh, float fx, float amp, float freq, float phase) {
        final Path p = new Path();
        p.moveTo(bx, by);
        for (float y = by; y <= by + bh; y += 3) {
            p.lineTo(fx + amp * (float) Math.sin(y / freq + phase), y);
        }
        p.lineTo(bx, by + bh);
        p.close();
        return p;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        final float d = getResources().getDisplayMetrics().density;
        final boolean motion = mClock.isStarted();
        final float t = motion ? (System.currentTimeMillis() - mStart) / 1000f : 0f;
        if (motion) {
            mLevel += (mTargetLevel - mLevel) * 0.06f;
            mSpeed += ((mOn ? 1 : 0) - mSpeed) * 0.05f;
        }
        final float sp = mSpeed, fill = mLevel / 100f;
        final float w = getWidth() / d, h = getHeight() / d, cy = h / 2;
        canvas.save();
        canvas.scale(d, d);
        if (!Ver.SEVENTEEN) {
            final float bw = 150, bh = 96, bx = w / 2 - 20, by = cy - bh / 2;
            mPaint.setColor(mC.primaryContainer);
            mRect.set(bx, by, bx + bw, by + bh);
            canvas.drawRoundRect(mRect, 24, 24, mPaint);
            mRect.set(bx + bw, cy - 16, bx + bw + 10, cy + 16);
            canvas.drawRoundRect(mRect, 5, 5, mPaint);
            canvas.save();
            mPath.rewind();
            mPath.addRoundRect(bx, by, bx + bw, by + bh, 24, 24, Path.Direction.CW);
            canvas.clipPath(mPath);
            mPaint.setColor(PerfWidgets.mix(mC.primary, mC.primaryContainer, 0.25f));
            canvas.drawPath(fill(bx, by, bh, bx + bw * fill, 6, 12, t * (2 + 6 * sp)), mPaint);
            canvas.restore();
            bolt(canvas, bx + bw * 0.62f, cy, 44, mC.onPrimaryContainer);
            final float sx = bx - 6, rot = t * (0.3f + 1.6f * sp);
            mPaint.setColor(mC.primary);
            canvas.drawPath(HealthArt.shape(sx, cy, 46 + 3 * (float) Math.sin(t * 2), 5, 0.14f + 0.05f * sp, rot), mPaint);
            bolt(canvas, sx + 4, cy, 34, mC.onPrimary);
            mLine.setColor(mC.onPrimary);
            mLine.setStrokeWidth(3);
            for (int i = 0; i < 3; i++) {
                final float off = ((t * (1 + 3 * sp) + i * 0.33f) % 1) * 10;
                canvas.drawLine(sx - 26 - off, cy - 10 + i * 10, sx - 16 - off, cy - 10 + i * 10, mLine);
            }
        } else {
            final float bw = 176, bh = 104, bx = w / 2 - bw / 2 + 26, by = cy - bh / 2;
            mPaint.setColor(mC.primaryContainer);
            mRect.set(bx + bw, cy - 16, bx + bw + 11, cy + 16);
            canvas.drawRoundRect(mRect, 5, 5, mPaint);
            canvas.save();
            mPath.rewind();
            mPath.addRoundRect(bx, by, bx + bw, by + bh, 30, 30, Path.Direction.CW);
            canvas.clipPath(mPath);
            canvas.drawRect(bx, by, bx + bw, by + bh, mPaint);
            final float split = bx + bw * Math.max(0.06f, fill) + bw * 0.04f * (float) Math.sin(t * 0.8f);
            mPaint.setColor(PerfWidgets.mix(mC.primary, mC.primaryContainer, 0.35f));
            canvas.drawPath(fill(bx, by, bh, split, 5 + 2 * sp, 11, t * (1.2f + 3 * sp)), mPaint);
            canvas.restore();
            bolt(canvas, bx + bw * 0.74f, cy, 42, mC.onPrimaryContainer);
            final float sx = bx - 2, rot = t * (0.15f + 0.9f * sp);
            mPaint.setColor(PerfWidgets.mix(mC.cardHigh, mC.secondaryContainer, 0.5f));
            canvas.drawPath(HealthArt.shape(sx, cy, 48, 9, 0.06f, rot), mPaint);
            canvas.save();
            canvas.translate(sx - 13, cy - 12);
            canvas.scale(1.05f, 1.05f);
            mPaint.setColor(mC.onSurface);
            canvas.drawPath(mBolt17, mPaint);
            canvas.restore();
            mLine.setColor(mC.onSurface);
            mLine.setStrokeWidth(3);
            for (int i = 0; i < 3; i++) {
                final float off = sp * ((t * 2 + i * 0.33f) % 1) * 5;
                canvas.drawLine(sx - 22 - off, cy - 6 + i * 6, sx - 14 - off - (i == 1 ? 3 : 0),
                        cy - 6 + i * 6, mLine);
            }
        }
        canvas.restore();
    }
}
