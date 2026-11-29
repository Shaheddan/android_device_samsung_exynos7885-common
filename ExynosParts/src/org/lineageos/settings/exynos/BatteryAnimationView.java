/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.settings.exynos;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.PathInterpolator;

/**
 * The battery across the top of the Charging page's status card.
 *
 * Android 16: a capsule battery whose charge has a wavy edge that moves while charging,
 * and a turning 7-sided shape in its middle whose symbol morphs: a bolt while charging,
 * a pause sign while bypass holds the battery, a tick when full, a faint bolt on battery.
 * Android 17: a plain battery with a flat fill and a soft sheen running through it while
 * charging, the charge limit marked on it, and a round badge on its corner whose symbol
 * morphs the same way.
 *
 * Level changes glide. Animations stop when the view is off screen and follow the system
 * "remove animations" setting.
 */
public class BatteryAnimationView extends View {

    public enum State { DISCHARGING, CHARGING, BYPASS, FULL }

    private static final PathInterpolator EMPHASIZED = new PathInterpolator(0.05f, 0.7f, 0.1f, 1f);

    private State mState = State.DISCHARGING;
    private float mLevel, mTargetLevel;     // 0..1
    private float mMark = 3;                // 0 bolt, 1 pause, 2 tick, 3 faint bolt (eased)
    private int mLimit = -1;

    private int mTrackColor, mFillColor, mBadgeColor, mOnBadgeColor, mCardColor;

    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF mRect = new RectF();
    private final Path mPath = new Path();

    private ValueAnimator mLoop;
    private ValueAnimator mLevelAnim;
    private boolean mVisible;
    private long mStart = System.currentTimeMillis();

    public BatteryAnimationView(Context context) {
        this(context, null);
    }

    public BatteryAnimationView(Context context, AttributeSet attrs) {
        super(context, attrs);
        mStroke.setStyle(Paint.Style.STROKE);
        mStroke.setStrokeCap(Paint.Cap.ROUND);
        mStroke.setStrokeJoin(Paint.Join.ROUND);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    /** Colours come from the card so the battery always matches it. */
    public void setColors(int track, int fill, int badge, int onBadge, int card) {
        mTrackColor = track;
        mFillColor = fill;
        mBadgeColor = badge;
        mOnBadgeColor = onBadge;
        mCardColor = card;
        invalidate();
    }

    /** Android 17 marks the charge limit on the battery; -1 for none. */
    public void setLimitMark(int percent) {
        mLimit = percent;
        invalidate();
    }

    /** @param percent 0..100, or negative when unknown (drawn empty). */
    public void setBattery(State state, int percent) {
        final float target = Math.max(0, Math.min(100, percent)) / 100f;
        mState = state;
        if (!isLaidOut() || !ValueAnimator.areAnimatorsEnabled()) {
            if (mLevelAnim != null) mLevelAnim.cancel();
            mLevel = mTargetLevel = target;
            mMark = markOf(state);
        } else if (target != mTargetLevel) {
            mTargetLevel = target;
            if (mLevelAnim != null) mLevelAnim.cancel();
            mLevelAnim = ValueAnimator.ofFloat(mLevel, target);
            mLevelAnim.setDuration(700);
            mLevelAnim.setInterpolator(EMPHASIZED);
            mLevelAnim.addUpdateListener(a -> {
                mLevel = (float) a.getAnimatedValue();
                invalidate();
            });
            mLevelAnim.start();
        }
        updateLoop();
        invalidate();
    }

    private static int markOf(State s) {
        switch (s) {
            case CHARGING: return 0;
            case BYPASS: return 1;
            case FULL: return 2;
            default: return 3;
        }
    }

    // ---- loop animation life cycle --------------------------------------------------

    @Override
    public void onVisibilityAggregated(boolean isVisible) {
        super.onVisibilityAggregated(isVisible);
        mVisible = isVisible;
        updateLoop();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        mVisible = false;
        updateLoop();
        if (mLevelAnim != null) mLevelAnim.cancel();
    }

    /** The loop runs while on screen; on battery only until the symbol has settled. */
    private void updateLoop() {
        final boolean run = mVisible && ValueAnimator.areAnimatorsEnabled();
        if (run && mLoop == null) {
            mLoop = PerfWidgets.loop(this, 60_000);
            mLoop.start();
        } else if (!run && mLoop != null) {
            mLoop.cancel();
            mLoop = null;
            mMark = markOf(mState);
            invalidate();
        }
    }

    private float time() {
        return (System.currentTimeMillis() - mStart) / 1000f;
    }

    // ---- drawing --------------------------------------------------------------------

    private void bolt(Canvas c, float s, int col) {
        mPath.rewind();
        mPath.moveTo(0.1f * s, -0.5f * s);
        mPath.lineTo(-0.32f * s, 0.08f * s);
        mPath.lineTo(-0.02f * s, 0.08f * s);
        mPath.lineTo(-0.1f * s, 0.5f * s);
        mPath.lineTo(0.32f * s, -0.08f * s);
        mPath.lineTo(0.02f * s, -0.08f * s);
        mPath.close();
        mPaint.setShader(null);
        mPaint.setColor(col);
        c.drawPath(mPath, mPaint);
    }

    /** The state's symbol, cross-fading and scaling between the four. */
    private void marks(Canvas c, float cx, float cy, float sc) {
        for (int i = 0; i < 4; i++) {
            final float a = Math.max(0f, 1f - Math.abs(mMark - i));
            if (a <= 0f) continue;
            c.save();
            c.translate(cx, cy);
            final float k = (0.6f + 0.4f * a) * sc;
            c.scale(k, k);
            final int col = PerfWidgets.withAlpha(mOnBadgeColor, (i == 3 ? 0.7f : 1f) * a);
            if (i == 0) {
                bolt(c, 36, col);
            } else if (i == 1) {
                mPaint.setShader(null);
                mPaint.setColor(col);
                mRect.set(-11, -14, -3, 14);
                c.drawRoundRect(mRect, 3, 3, mPaint);
                mRect.set(3, -14, 11, 14);
                c.drawRoundRect(mRect, 3, 3, mPaint);
            } else if (i == 2) {
                mStroke.setColor(col);
                mStroke.setStrokeWidth(6);
                mPath.rewind();
                mPath.moveTo(-12, 0);
                mPath.lineTo(-3, 9);
                mPath.lineTo(13, -9);
                c.drawPath(mPath, mStroke);
            } else {
                bolt(c, 28, col);
            }
            c.restore();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        final float d = getResources().getDisplayMetrics().density;
        final float t = mLoop != null ? time() : 0f;
        if (mLoop != null) mMark += (markOf(mState) - mMark) * 0.1f;
        final float w = getWidth() / d, h = getHeight() / d, cy = h / 2;
        final boolean chg = mState == State.CHARGING, off = mState == State.DISCHARGING;
        final float lv = mLevel;
        canvas.save();
        canvas.scale(d, d);
        mPaint.setShader(null);

        if (!Ver.SEVENTEEN) {
            final float bw = Math.min(260, w - 60), bh = 104, bx = (w - bw) / 2 - 6, by = cy - bh / 2;
            mPaint.setColor(mTrackColor);
            mRect.set(bx, by, bx + bw, by + bh);
            canvas.drawRoundRect(mRect, 32, 32, mPaint);
            mRect.set(bx + bw + 4, cy - 18, bx + bw + 16, cy + 18);
            canvas.drawRoundRect(mRect, 6, 6, mPaint);
            canvas.save();
            mPath.rewind();
            mPath.addRoundRect(bx, by, bx + bw, by + bh, 32, 32, Path.Direction.CW);
            canvas.clipPath(mPath);
            mPaint.setColor(off ? PerfWidgets.mix(mFillColor, mTrackColor, 0.45f) : mFillColor);
            final float fx = bx + bw * lv;
            final Path fill = new Path();
            fill.moveTo(bx, by);
            for (float y = by; y <= by + bh; y += 3) {
                fill.lineTo(fx + (chg ? 7 : 0) * (float) Math.sin(y / 14 + t * 3), y);
            }
            fill.lineTo(bx, by + bh);
            fill.close();
            if (lv > 0.005f) canvas.drawPath(fill, mPaint);
            canvas.restore();
            final float cx = bx + bw / 2, r = 30 + 2 * (float) Math.sin(t * 2);
            mPaint.setColor(mBadgeColor);
            canvas.drawPath(HealthArt.shape(cx, cy, r, 7, 0.1f, t * (chg ? 0.8f : 0.15f)), mPaint);
            marks(canvas, cx, cy, 1f);
        } else {
            final float bw = Math.min(250, w - 70), bh = 92, bx = (w - bw) / 2 - 6, by = cy - bh / 2 + 4;
            mPaint.setColor(mTrackColor);
            mRect.set(bx, by, bx + bw, by + bh);
            canvas.drawRoundRect(mRect, 28, 28, mPaint);
            mRect.set(bx + bw + 4, cy + 4 - 15, bx + bw + 14, cy + 4 + 15);
            canvas.drawRoundRect(mRect, 5, 5, mPaint);
            canvas.save();
            mPath.rewind();
            mPath.addRoundRect(bx, by, bx + bw, by + bh, 28, 28, Path.Direction.CW);
            canvas.clipPath(mPath);
            mPaint.setColor(off ? PerfWidgets.mix(mFillColor, mTrackColor, 0.5f) : mFillColor);
            canvas.drawRect(bx, by, bx + bw * lv, by + bh, mPaint);
            if (chg && lv > 0.02f) {
                // A soft sheen running through the charge.
                final float sx = bx + ((t * 0.6f) % 1.4f) * bw * lv - 40;
                mPaint.setShader(new LinearGradient(sx - 40, 0, sx + 40, 0,
                        new int[] {0x00FFFFFF, 0x47FFFFFF, 0x00FFFFFF}, null, Shader.TileMode.CLAMP));
                canvas.drawRect(Math.max(bx, sx - 40), by, Math.min(bx + bw * lv, sx + 40), by + bh, mPaint);
                mPaint.setShader(null);
            }
            canvas.restore();
            if (mLimit > 0 && mLimit < 100) {
                final float mx = bx + bw * mLimit / 100f;
                mStroke.setColor(mOnBadgeColor);
                mStroke.setStrokeWidth(2);
                mStroke.setPathEffect(new DashPathEffect(new float[] {5, 5}, 0));
                canvas.drawLine(mx, by - 6, mx, by + bh + 6, mStroke);
                mStroke.setPathEffect(null);
            }
            final float cxb = bx + bw - 6, cyb = by + 6;
            final float bs = 1 + 0.06f * (float) Math.sin(t * 3) * (chg ? 1 : 0);
            mPaint.setColor(mBadgeColor);
            canvas.drawCircle(cxb, cyb, 24 * bs, mPaint);
            mStroke.setColor(mCardColor);
            mStroke.setStrokeWidth(4);
            canvas.drawCircle(cxb, cyb, 24 * bs, mStroke);
            marks(canvas, cxb, cyb, 0.62f);
        }
        canvas.restore();
    }
}
