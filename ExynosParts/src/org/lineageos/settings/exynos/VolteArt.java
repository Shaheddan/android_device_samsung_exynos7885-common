/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.settings.exynos;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.util.PathParser;
import android.view.View;

/**
 * The VoLTE picture. Android 16: a handset on an 8-pointed Material shape that sends out
 * waves while 4G calling is allowed. Android 17: a handset on a rounded tile next to four
 * signal bars that light up in turn, with a voice line running under them while allowed.
 */
public class VolteArt extends View {

    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mLine = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF mRect = new RectF();
    private final Path mHandset = PathParser.createPathFromPathData("M6.6 10.8a15.1 15.1 0 0 0 6.6 6.6"
            + "l2.2-2.2c.3-.3.7-.4 1-.2 1.1.4 2.3.6 3.6.6.6 0 1 .4 1 1V20c0 .6-.4 1-1 1A17 17 0 0 1 3 4"
            + "c0-.6.4-1 1-1h3.5c.6 0 1 .4 1 1 0 1.3.2 2.5.6 3.6.1.3 0 .7-.2 1z");
    private final Path mWave = new Path();
    private ValueAnimator mLoop;
    private boolean mOn;
    private float mShown = -1;
    private final long mStart = System.currentTimeMillis();

    public VolteArt(Context c, AttributeSet attrs) {
        super(c, attrs);
        mLine.setStyle(Paint.Style.STROKE);
        mLine.setStrokeCap(Paint.Cap.ROUND);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    void setOn(boolean on) {
        mOn = on;
        if (mShown < 0 || mLoop == null) mShown = on ? 1 : 0;
        invalidate();
    }

    @Override
    public void onVisibilityAggregated(boolean visible) {
        super.onVisibilityAggregated(visible);
        if (visible && ValueAnimator.areAnimatorsEnabled() && mLoop == null) {
            mLoop = PerfWidgets.loop(this, 60_000);
            mLoop.start();
        } else if (!visible && mLoop != null) {
            mLoop.cancel();
            mLoop = null;
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        final float d = getResources().getDisplayMetrics().density;
        final float t = mLoop != null ? (System.currentTimeMillis() - mStart) / 1000f : 0f;
        if (mLoop != null) mShown += ((mOn ? 1 : 0) - mShown) * 0.08f; else mShown = mOn ? 1 : 0;
        final float on = mShown;
        final Context c = getContext();
        final float w = getWidth() / d, h = getHeight() / d, cx = w / 2, cy = h / 2;
        canvas.save();
        canvas.scale(d, d);
        if (!Ver.SEVENTEEN) {
            final int pri = ExynosStyle.primary(c), cont = ExynosStyle.primaryContainer(c);
            if (on > 0.05f) {
                for (int i = 0; i < 3; i++) {
                    final float k = (t * 0.45f + i / 3f) % 1;
                    mLine.setColor(PerfWidgets.withAlpha(pri, (1 - k) * 0.6f * on));
                    mLine.setStrokeWidth(3);
                    canvas.drawPath(HealthArt.shape(cx, cy, 52 + k * 40, 8, 0.09f, t * 0.2f), mLine);
                }
            }
            mPaint.setColor(on > 0.5f ? cont : ExynosStyle.surfaceContainer(c));
            final float pop = HealthArt.spring(t / 1f);
            canvas.drawPath(HealthArt.shape(cx, cy, 46 + 4 * pop, 8, 0.09f + 0.03f * on, t * 0.2f * on), mPaint);
            final int fg = on > 0.5f ? ExynosStyle.onPrimaryContainer(c) : ExynosStyle.onSurfaceVariant(c);
            canvas.save();
            canvas.translate(cx - 18, cy - 18);
            canvas.scale(1.5f, 1.5f);
            mPaint.setColor(fg);
            canvas.drawPath(mHandset, mPaint);
            canvas.restore();
            mPaint.setTypeface(Typeface.create(Typeface.DEFAULT, 700, false));
            mPaint.setTextSize(13);
            mPaint.setTextAlign(Paint.Align.CENTER);
            mPaint.setColor(PerfWidgets.withAlpha(fg, 0.3f + 0.7f * on));
            canvas.drawText("4G", cx + 16, cy - 8, mPaint);
        } else {
            final int pri = ExynosStyle.primary(c);
            final int ter = c.getColor(android.R.color.system_accent3_200);
            final float tw = 96, tx = cx - tw / 2 - 40, ty = cy - tw / 2;
            mPaint.setColor(on > 0.5f ? c.getColor(isNight() ? android.R.color.system_accent3_700
                    : android.R.color.system_accent3_100) : ExynosStyle.surfaceContainer(c));
            mRect.set(tx, ty, tx + tw, ty + tw);
            canvas.drawRoundRect(mRect, 30, 30, mPaint);
            canvas.save();
            canvas.translate(tx + tw / 2 - 21, ty + tw / 2 - 21);
            canvas.scale(1.75f, 1.75f);
            mPaint.setColor(on > 0.5f ? c.getColor(isNight() ? android.R.color.system_accent3_100
                    : android.R.color.system_accent3_900) : ExynosStyle.onSurfaceVariant(c));
            canvas.drawPath(mHandset, mPaint);
            canvas.restore();
            final float bx = cx + 30;
            for (int i = 0; i < 4; i++) {
                final float hh = 18 + i * 14, x = bx + i * 16;
                final boolean lit = on > 0.5f && ((int) Math.floor(t * 3) % 6) >= i;
                mPaint.setColor(lit ? PerfWidgets.mix(pri, ter, i / 4f) : ExynosStyle.surfaceContainer(c));
                mRect.set(x, cy + 30 - hh, x + 11, cy + 30);
                canvas.drawRoundRect(mRect, 5, 5, mPaint);
            }
            mPaint.setTypeface(Typeface.create(Typeface.DEFAULT, 700, false));
            mPaint.setTextSize(14);
            mPaint.setTextAlign(Paint.Align.LEFT);
            mPaint.setColor(on > 0.5f ? ter : ExynosStyle.onSurfaceVariant(c));
            canvas.drawText(on > 0.5f ? "VoLTE" : "2G/3G", bx, cy - 40, mPaint);
            if (on > 0.05f) {
                mLine.setColor(PerfWidgets.withAlpha(pri, 0.8f * on));
                mLine.setStrokeWidth(3);
                mWave.rewind();
                for (float x = 6; x < w - 6; x += 2) {
                    final double env = Math.sin(x / w * Math.PI);
                    final float y = (float) (cy + 58 + env * 8 * Math.sin(x / 7 - t * 8)
                            * (0.5 + 0.5 * Math.sin(x / 23 + t * 2)));
                    if (x == 6) mWave.moveTo(x, y); else mWave.lineTo(x, y);
                }
                canvas.drawPath(mWave, mLine);
            }
        }
        canvas.restore();
    }

    private boolean isNight() {
        return (getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES;
    }
}
