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
import android.view.View;

/** The pictures of the Battery health page. Coordinates are in dp of a 190 dp tall box. */
final class HealthArt {

    private HealthArt() {}

    /** spring-like ease used for things that pop in (0..1 -> overshoots a little). */
    static float spring(float k) {
        k = Math.max(0f, Math.min(1f, k));
        return (float) (1 - Math.exp(-6 * k) * Math.cos(9 * k));
    }

    static float easeOut(float k) {
        k = Math.max(0f, Math.min(1f, k));
        return 1 - (1 - k) * (1 - k) * (1 - k);
    }

    /** A polygon with soft bumps (radius r, n bumps of depth amp*r), turned by rot (radians). */
    static Path shape(float cx, float cy, float r, int n, float amp, float rot) {
        final Path p = new Path();
        for (int i = 0; i <= 180; i++) {
            final double a = i / 180.0 * Math.PI * 2;
            final double rr = r * (1 - amp + amp * Math.cos(n * (a + rot)));
            final float x = (float) (cx + rr * Math.cos(a)), y = (float) (cy + rr * Math.sin(a));
            if (i == 0) p.moveTo(x, y); else p.lineTo(x, y);
        }
        p.close();
        return p;
    }

    /**
     * The big badge. The colour goes green, amber, red with the health.
     * Android 16: a 12-sided shape with a softer ring breathing out of it; in the middle a
     * tick that draws itself (80% and up), a "!" (70-79%) or two arrows going round
     * ("swap the battery", below 70%).
     * Android 17: a tonal circle with a battery that fills up to the health, and a small
     * badge on its corner: a tick, or a "!" below 80%.
     */
    static final class Badge extends View {
        private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF mRect = new RectF();
        private final Path mPath = new Path();
        private final boolean mNight;
        private final ValueAnimator mClock;
        private int mHealth = -1;
        private float mShown = -1;
        private long mStart;

        Badge(Context c, boolean night) {
            super(c);
            mNight = night;
            mStroke.setStyle(Paint.Style.STROKE);
            mStroke.setStrokeCap(Paint.Cap.ROUND);
            mStroke.setStrokeJoin(Paint.Join.ROUND);
            mClock = PerfWidgets.loop(this, 60_000);
        }

        void setHealth(int health) {
            mHealth = health;
            if (mShown < 0) mShown = health < 0 ? 100 : health;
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

        @Override
        protected void onDraw(Canvas canvas) {
            final float d = getResources().getDisplayMetrics().density;
            final boolean motion = mClock.isStarted();
            final float t = motion ? (System.currentTimeMillis() - mStart) / 1000f : 10f;
            final float target = mHealth < 0 ? 100 : mHealth;
            mShown = motion ? mShown + (target - mShown) * 0.12f : target;
            final int[] col = BatteryHealth.colors(mShown, mNight);
            final int band = BatteryHealth.band(mHealth < 0 ? 100 : mHealth);
            canvas.save();
            canvas.translate(getWidth() / 2f, getHeight() / 2f + 4 * d);
            canvas.scale(d, d);
            final float k = Math.min(1f, t / 1.2f), s = spring(k);
            if (!Ver.SEVENTEEN) draw16(canvas, t, s, col, band);
            else draw17(canvas, t, k, col, band);
            canvas.restore();
        }

        private void draw16(Canvas c, float t, float s, int[] col, int band) {
            final float pulse = (t % 3.2f) / 3.2f;
            mStroke.setColor(PerfWidgets.withAlpha(col[0], 0.5f * (1 - pulse)));
            mStroke.setStrokeWidth(2);
            c.drawPath(shape(0, 0, 70 * s + pulse * 26, 12, 0.05f, t * 0.12f), mStroke);
            mPaint.setColor(col[1]);
            c.drawPath(shape(0, 0, 70 * s, 12, 0.05f, t * 0.12f), mPaint);
            mPaint.setColor(col[0]);
            c.drawPath(shape(0, 0, 48 * s, 12, 0.06f, -t * 0.2f), mPaint);
            final float tk = Math.max(0f, Math.min(1f, (t - 0.5f) / 0.5f));
            mStroke.setColor(col[1]);
            mPaint.setColor(col[1]);
            mStroke.setStrokeWidth(9);
            if (band == 0) {
                // The tick draws itself: down stroke, then the long one.
                final float L1 = 20, L2 = 40, dd = tk * (L1 + L2);
                mPath.rewind();
                mPath.moveTo(-20, 1);
                if (dd <= L1) {
                    mPath.lineTo(-20 + 14 * dd / L1, 1 + 14 * dd / L1);
                } else {
                    mPath.lineTo(-6, 15);
                    final float e = (dd - L1) / L2;
                    mPath.lineTo(-6 + 28 * e, 15 - 29 * e);
                }
                if (tk > 0) c.drawPath(mPath, mStroke);
            } else if (band == 1) {
                // "!": the bar drops in, then the dot springs up under it.
                if (tk > 0) c.drawLine(0, -22, 0, -22 + 26 * tk, mStroke);
                final float dk = spring((t - 0.95f) / 0.5f);
                if (dk > 0) c.drawCircle(0, 17, 6 * dk, mPaint);
            } else {
                // Two arrows chasing each other round: they spin in, then keep turning slowly.
                final float r = 20, len = 2.1f * tk;
                final float rot = -1.6f * (1 - spring(tk)) + Math.max(0, t - 1.2f) * 0.35f;
                mStroke.setStrokeWidth(7);
                if (len > 0) {
                    for (float base : new float[] {rot - 2.6f, rot + (float) Math.PI - 2.6f}) {
                        final float a1 = base + len;
                        mRect.set(-r, -r, r, r);
                        c.drawArc(mRect, (float) Math.toDegrees(base), (float) Math.toDegrees(len), false, mStroke);
                        final float ex = r * (float) Math.cos(a1), ey = r * (float) Math.sin(a1);
                        final float tx = -(float) Math.sin(a1), ty = (float) Math.cos(a1);
                        final float nx = (float) Math.cos(a1), ny = (float) Math.sin(a1);
                        final float hs = 9 * Math.min(1, tk * 1.5f);
                        mPath.rewind();
                        mPath.moveTo(ex + tx * hs, ey + ty * hs);
                        mPath.lineTo(ex + nx * hs * 0.8f, ey + ny * hs * 0.8f);
                        mPath.lineTo(ex - nx * hs * 0.8f, ey - ny * hs * 0.8f);
                        mPath.close();
                        c.drawPath(mPath, mPaint);
                    }
                }
            }
        }

        private void draw17(Canvas c, float t, float k, int[] col, int band) {
            final float R = 74 * spring(k);
            final float v = (mShown / 100f) * easeOut((t - 0.3f) / 1.1f);
            mPaint.setColor(col[1]);
            c.drawCircle(0, 0, Math.max(0, R), mPaint);
            final float bw = 50, bh = 82, bx = -bw / 2, by = -bh / 2 + 4;
            mPaint.setColor(col[0]);
            mRect.set(-11, by - 8, 11, by + 2);
            c.drawRoundRect(mRect, 4, 4, mPaint);
            mStroke.setColor(col[0]);
            mStroke.setStrokeWidth(5);
            mRect.set(bx, by, bx + bw, by + bh);
            c.drawRoundRect(mRect, 14, 14, mStroke);
            final float fh = (bh - 14) * Math.max(0, v);
            if (fh > 0) {
                mRect.set(bx + 7, by + bh - 7 - fh, bx + bw - 7, by + bh - 7);
                c.drawRoundRect(mRect, Math.min(8, fh / 2), Math.min(8, fh / 2), mPaint);
            }
            final float bk = spring((t - 1.1f) / 0.6f);
            if (bk > 0) {
                c.drawCircle(36, 38, 20 * bk, mPaint);
                mStroke.setColor(col[1]);
                mPaint.setColor(col[1]);
                mStroke.setStrokeWidth(4.5f * bk);
                if (band <= 0) {
                    mPath.rewind();
                    mPath.moveTo(27, 38);
                    mPath.lineTo(33, 44);
                    mPath.lineTo(45, 32);
                    c.drawPath(mPath, mStroke);
                } else {
                    c.drawLine(36, 29, 36, 40, mStroke);
                    c.drawCircle(36, 46, 2.6f * bk, mPaint);
                }
            }
        }
    }

    /**
     * Capacity bar with a line at 80% (where the health stops being "normal").
     * Android 16: one thick rounded line; Android 17: ten rounded segments.
     */
    static final class CapacityBar extends View {
        private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF mRect = new RectF();
        private final boolean mNight;
        private int mTrack, mMark;
        private float mFrac;

        CapacityBar(Context c, boolean night) {
            super(c);
            mNight = night;
            mPaint.setStrokeCap(Paint.Cap.ROUND);
        }

        void set(int health, int track, int mark) {
            mTrack = track;
            mMark = mark;
            final float target = Math.max(0, health) / 100f;
            if (PerfWidgets.motionOn()) {
                PageActivity.glide(0f, target, 1100, a -> {
                    mFrac = (float) a.getAnimatedValue();
                    invalidate();
                }).start();
            } else {
                mFrac = target;
                invalidate();
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            final float d = getResources().getDisplayMetrics().density;
            final float w = getWidth(), h = getHeight(), cy = h / 2f;
            final int fill = BatteryHealth.colors(mFrac * 100, mNight)[0];
            if (!Ver.SEVENTEEN) {
                mPaint.setStyle(Paint.Style.STROKE);
                mPaint.setStrokeWidth(10 * d);
                mPaint.setColor(mTrack);
                canvas.drawLine(6 * d, cy, w - 6 * d, cy, mPaint);
                mPaint.setColor(fill);
                if (mFrac > 0.01f) canvas.drawLine(6 * d, cy, 6 * d + (w - 12 * d) * Math.min(1f, mFrac), cy, mPaint);
            } else {
                mPaint.setStyle(Paint.Style.FILL);
                final int n = 10;
                final float gap = 4 * d, sw = (w - 4 * d - gap * (n - 1)) / n, r = 5 * d;
                for (int i = 0; i < n; i++) {
                    final float x = 2 * d + i * (sw + gap);
                    final float f = Math.max(0f, Math.min(1f, mFrac * n - i));
                    mPaint.setColor(mTrack);
                    mRect.set(x, cy - 8 * d, x + sw, cy + 8 * d);
                    canvas.drawRoundRect(mRect, r, r, mPaint);
                    if (f > 0) {
                        mPaint.setColor(fill);
                        mRect.set(x, cy - 8 * d, x + sw * f, cy + 8 * d);
                        canvas.drawRoundRect(mRect, r, r, mPaint);
                    }
                }
            }
            mPaint.setStyle(Paint.Style.FILL);
            mPaint.setColor(mMark);
            final float mx = 6 * d + (w - 12 * d) * 0.8f;
            canvas.drawRect(mx - d, cy - 12 * d, mx + d, cy + 12 * d, mPaint);
        }
    }
}
