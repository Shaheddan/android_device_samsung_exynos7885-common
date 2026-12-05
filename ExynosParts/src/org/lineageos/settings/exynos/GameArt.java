/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.settings.exynos;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.util.PathParser;
import android.util.TypedValue;
import android.view.View;
import android.view.animation.LinearInterpolator;

/**
 * Pictures and symbols of Game Mode: the page's hero (Android 16: the gamepad on a turning
 * six-lobed shape with rumble rings; Android 17: the squircle mark with orbiting buttons),
 * the picture on the Notifications and Calls pages, and the filled 24x24 symbols of the
 * page, the sidebar and the meter.
 *
 * Self-contained on purpose: the same file builds on every branch, Android 15 included,
 * whatever PerfWidgets has there.
 */
final class GameArt {

    private GameArt() {}

    // ---- symbols (filled, 24x24) ------------------------------------------------------

    static final String PAD = "M6.5 7h11a4.5 4.5 0 0 1 4.4 5.4l-.9 4.2a2.6 2.6 0 0 1-4.6 1.1L14.8 16H9.2"
            + "l-1.6 1.7a2.6 2.6 0 0 1-4.6-1.1l-.9-4.2A4.5 4.5 0 0 1 6.5 7zM7 9.5v1.5H5.5v2H7v1.5h2V13h1.5"
            + "v-2H9V9.5zm8.5.5a1 1 0 1 0 0 2 1 1 0 0 0 0-2zm2 2a1 1 0 1 0 0 2 1 1 0 0 0 0-2z";
    static final String PAD_BODY = "M6.5 7h11a4.5 4.5 0 0 1 4.4 5.4l-.9 4.2a2.6 2.6 0 0 1-4.6 1.1L14.8 16"
            + "H9.2l-1.6 1.7a2.6 2.6 0 0 1-4.6-1.1l-.9-4.2A4.5 4.5 0 0 1 6.5 7z";
    static final String BOLT = "M11 21h-1l1-7H7.5c-.6 0-.6-.3-.4-.6L13 3h1l-1 7h3.5c.5 0 .6.3.4.6z";
    static final String SIDE = "M5 3h14a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2zm0 2v14"
            + "h5V5zm7 0v14h7V5zM6.5 7h2v2h-2zm0 4h2v2h-2zm0 4h2v2h-2z";
    static final String METER = "M20.4 8.6l-1.3 1.9A7 7 0 0 1 18.6 17H5.4A7 7 0 0 1 15.5 6.9l1.9-1.3A9 9 0 0 0"
            + " 3.7 18a2 2 0 0 0 1.7 1h13.2a2 2 0 0 0 1.7-1 9 9 0 0 0 .1-9.4zm-10.7 6.1a2 2 0 0 0 2.8 0"
            + "l5.7-8.5-8.5 5.7a2 2 0 0 0 0 2.8z";
    static final String BELL = "M12 22a2 2 0 0 0 2-2h-4a2 2 0 0 0 2 2zm6-6v-5c0-3.1-1.6-5.6-4.5-6.3V4"
            + "a1.5 1.5 0 0 0-3 0v.7C7.6 5.4 6 7.9 6 11v5l-2 2v1h16v-1z";
    static final String CALL = "M20 15.5c-1.2 0-2.4-.2-3.6-.6a1 1 0 0 0-1 .2l-2.2 2.2a15 15 0 0 1-6.6-6.6"
            + "l2.2-2.2a1 1 0 0 0 .3-1A11 11 0 0 1 8.5 4a1 1 0 0 0-1-1H4a1 1 0 0 0-1 1 17 17 0 0 0 17 17"
            + " 1 1 0 0 0 1-1v-3.5a1 1 0 0 0-1-1z";
    static final String BRLOCK = "M9.5 7a5 5 0 1 0 4.5 7.2V9.8A5 5 0 0 0 9.5 7zm-.9-5h1.8v3H8.6zm0 17h1.8v3"
            + "H8.6zM1 11.1h3v1.8H1zm2.2-6.6 1.3-1.3 2.1 2.1-1.3 1.3zm0 15 2.1-2.1 1.3 1.3-2.1 2.1zM22 15"
            + "h-.8v-1.5a2.7 2.7 0 0 0-5.4 0V15H15a1 1 0 0 0-1 1v4a1 1 0 0 0 1 1h7a1 1 0 0 0 1-1v-4a1 1 0"
            + " 0 0-1-1zm-2.4 0h-2.2v-1.5a1.1 1.1 0 0 1 2.2 0z";
    static final String TOUCHOFF = "M2.1 3.5 3.5 2.1l18.4 18.4-1.4 1.4-3.3-3.3-.1.6a2 2 0 0 1-2 1.8H9.8"
            + "a2 2 0 0 1-1.5-.7L4.1 15.2l.9-.9a1.5 1.5 0 0 1 1.9-.2l2.1 1.4V10zM10.5 3.5A1.5 1.5 0 0 1 12"
            + " 5v4.9l4.4.9a2 2 0 0 1 1.6 2.3l-.3 1.8L9 6.1V5a1.5 1.5 0 0 1 1.5-1.5z";
    static final String PALETTE = "M12 3a9 9 0 0 0 0 18 1.5 1.5 0 0 0 1.1-2.5 1.5 1.5 0 0 1 1.1-2.5H16"
            + "a5 5 0 0 0 5-5c0-4.4-4-8-9-8zM6.5 12a1.5 1.5 0 1 1 0-3 1.5 1.5 0 0 1 0 3zm3-4a1.5 1.5 0 1 1"
            + " 0-3 1.5 1.5 0 0 1 0 3zm5 0a1.5 1.5 0 1 1 0-3 1.5 1.5 0 0 1 0 3zm3 4a1.5 1.5 0 1 1 0-3 1.5"
            + " 1.5 0 0 1 0 3z";
    static final String SHOT = "M4 4h5V2H4a2 2 0 0 0-2 2v5h2zm16 0v5h2V4a2 2 0 0 0-2-2h-5v2zM4 20v-5H2v5"
            + "a2 2 0 0 0 2 2h5v-2zm16 0h-5v2h5a2 2 0 0 0 2-2v-5h-2zM7 7h10v10H7z";
    static final String REC = "M12 7a5 5 0 1 0 0 10 5 5 0 0 0 0-10zm0-5a10 10 0 1 0 0 20 10 10 0 0 0 0-20z"
            + "m0 18a8 8 0 1 1 0-16 8 8 0 0 1 0 16z";
    static final String GEAR = "M19.4 13a7.5 7.5 0 0 0 0-2l2.1-1.6-2-3.5-2.5 1a7 7 0 0 0-1.7-1L15 3h-4"
            + "l-.4 2.9a7 7 0 0 0-1.7 1l-2.5-1-2 3.5L6.5 11a7.5 7.5 0 0 0 0 2l-2.1 1.6 2 3.5 2.5-1a7 7 0 0 0"
            + " 1.7 1L11 21h4l.4-2.9a7 7 0 0 0 1.7-1l2.5 1 2-3.5zM13 15.5a3.5 3.5 0 1 1 0-7 3.5 3.5 0 0 1"
            + " 0 7z";
    static final String CHEVRON = "M9.3 6.7 10.7 5.3 17.4 12l-6.7 6.7-1.4-1.4 5.3-5.3z";

    static Path path(String d) {
        final Path p = PathParser.createPathFromPathData(d);
        p.setFillType(Path.FillType.EVEN_ODD);
        return p;
    }

    /** A filled 24x24 symbol, scaled to its bounds. */
    static final class Icon extends Drawable {
        private final Path mPath;
        private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        Icon(String d, int color) {
            mPath = path(d);
            mPaint.setColor(color);
        }

        void setColor(int color) {
            mPaint.setColor(color);
            invalidateSelf();
        }

        @Override
        public void draw(Canvas c) {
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
        public void setColorFilter(ColorFilter cf) {
            mPaint.setColorFilter(cf);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    // ---- shapes -----------------------------------------------------------------------

    /** A circle of radius r with `lobes` soft bumps (amp is a share of r), turned by rot. */
    static Path lobed(float cx, float cy, float r, int lobes, float amp, float rot) {
        final Path p = new Path();
        for (int i = 0; i <= 180; i++) {
            final double a = i * Math.PI * 2 / 180;
            final double rr = r * (1 - amp + amp * Math.cos(lobes * (a + rot)));
            final float x = (float) (cx + rr * Math.cos(a)), y = (float) (cy + rr * Math.sin(a));
            if (i == 0) p.moveTo(x, y); else p.lineTo(x, y);
        }
        p.close();
        return p;
    }

    /** A squircle (superellipse, n = 4.2): the Android 17 icon shape. */
    static Path squircle(float cx, float cy, float r) {
        final Path p = new Path();
        for (int i = 0; i <= 120; i++) {
            final double a = i * 2 * Math.PI / 120, c = Math.cos(a), s = Math.sin(a);
            final float x = (float) (cx + r * Math.signum(c) * Math.pow(Math.abs(c), 2 / 4.2));
            final float y = (float) (cy + r * Math.signum(s) * Math.pow(Math.abs(s), 2 / 4.2));
            if (i == 0) p.moveTo(x, y); else p.lineTo(x, y);
        }
        p.close();
        return p;
    }

    static int alpha(int color, float a) {
        return (color & 0x00FFFFFF) | (Math.round(255 * Math.max(0f, Math.min(1f, a))
                * ((color >>> 24) / 255f)) << 24);
    }

    static int mix(int a, int b, float k) {
        k = Math.max(0f, Math.min(1f, k));
        return Color.argb(Math.round(Color.alpha(a) + (Color.alpha(b) - Color.alpha(a)) * k),
                Math.round(Color.red(a) + (Color.red(b) - Color.red(a)) * k),
                Math.round(Color.green(a) + (Color.green(b) - Color.green(a)) * k),
                Math.round(Color.blue(a) + (Color.blue(b) - Color.blue(a)) * k));
    }

    static float dp(Context c, float v) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics());
    }

    // ---- animated views ---------------------------------------------------------------

    /** A view that redraws every frame while attached, unless "Remove animations" is on. */
    abstract static class Looping extends View {
        private ValueAnimator mLoop;
        protected float mT, mOn, mOnTarget;
        private long mLast;

        Looping(Context c) {
            super(c);
        }

        void setOn(boolean on, boolean animated) {
            mOnTarget = on ? 1f : 0f;
            if (!animated || !PerfWidgets.motionOn()) mOn = mOnTarget;
            invalidate();
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (!PerfWidgets.motionOn()) return;
            mLoop = ValueAnimator.ofFloat(0f, 1f);
            mLoop.setDuration(1000);
            mLoop.setRepeatCount(ValueAnimator.INFINITE);
            mLoop.setInterpolator(new LinearInterpolator());
            mLoop.addUpdateListener(a -> invalidate());
            mLast = 0;
            mLoop.start();
        }

        @Override
        protected void onDetachedFromWindow() {
            if (mLoop != null) mLoop.cancel();
            mLoop = null;
            super.onDetachedFromWindow();
        }

        @Override
        protected final void onDraw(Canvas c) {
            final long now = System.nanoTime();
            final float dt = mLast == 0 ? 0f : Math.min(0.1f, (now - mLast) / 1e9f);
            mLast = now;
            if (mLoop != null) {
                mT += dt;
                // ease the on/off state the way the page's preview did (about 0.2 s)
                mOn += (mOnTarget - mOn) * Math.min(1f, dt * 5f);
            } else {
                mOn = mOnTarget;
            }
            draw(c, mT, mOn);
        }

        abstract void draw(Canvas c, float t, float on);
    }

    /** Android 15/16 hero: the gamepad on a six-lobed shape that turns while Game Mode is on. */
    static final class Hero16 extends Looping {
        private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path mPad = path(PAD);
        private final Matrix mM = new Matrix();
        private final Path mTmp = new Path();
        private final PageActivity.C mC;

        Hero16(Context ctx, PageActivity.C c) {
            super(ctx);
            mC = c;
        }

        @Override
        void draw(Canvas c, float t, float on) {
            final float cx = getWidth() / 2f, cy = getHeight() / 2f, u = dp(getContext(), 1);
            // rumble rings ripple out of the shape while boosted
            if (on > 0.02f) {
                mPaint.setStyle(Paint.Style.STROKE);
                mPaint.setStrokeWidth(3 * u);
                for (int i = 0; i < 3; i++) {
                    final float k = (t * 0.6f + i / 3f) % 1f;
                    mPaint.setColor(alpha(mC.primary, (1 - k) * 0.45f * on));
                    c.drawPath(lobed(cx, cy, (52 + k * 44) * u, 6, 0.1f, t * 0.3f + i), mPaint);
                }
            }
            mPaint.setStyle(Paint.Style.FILL);
            mPaint.setColor(on > 0.5f ? mC.primaryContainer : mC.cardHigh);
            c.drawPath(lobed(cx, cy, 54 * u, 6, 0.1f, t * 0.35f * on), mPaint);
            mM.reset();
            mM.setScale(2.85f * u, 2.85f * u);
            mM.postTranslate(cx - 34 * u, cy - 34 * u);
            mPad.transform(mM, mTmp);
            mPaint.setColor(on > 0.5f ? mC.onPrimaryContainer : mC.onSurfaceVariant);
            c.drawPath(mTmp, mPaint);
        }
    }

    /** Android 17 hero mark: a primary-to-tertiary squircle; four buttons orbit it when on. */
    static final class Mark17 extends Looping {
        private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path mPad = path(PAD);
        private final Matrix mM = new Matrix();
        private final Path mTmp = new Path();
        private final PageActivity.C mC;

        Mark17(Context ctx, PageActivity.C c) {
            super(ctx);
            mC = c;
        }

        @Override
        void draw(Canvas c, float t, float on) {
            final float u = dp(getContext(), 1);
            final float cx = getWidth() - 96 * u, cy = getHeight() / 2f - 4 * u, r = 62 * u;
            mPaint.setStyle(Paint.Style.FILL);
            mPaint.setShader(new LinearGradient(cx - r, cy - r, cx + r, cy + r, mC.primary, mC.tertiary,
                    Shader.TileMode.CLAMP));
            mPaint.setAlpha(Math.round(255 * (0.45f + 0.55f * on)));
            c.drawPath(squircle(cx, cy, r), mPaint);
            mPaint.setShader(null);
            mPaint.setAlpha(255);
            if (on > 0.02f) {
                final int[] cols = {mC.primary, mC.tertiary, mC.onPrimaryContainer, mC.tertiary};
                for (int i = 0; i < 4; i++) {
                    final double a = t * 1.1 + i * Math.PI / 2;
                    mPaint.setColor(alpha(cols[i], on));
                    c.drawCircle(cx + (float) Math.cos(a) * (r + 14 * u),
                            cy + (float) Math.sin(a) * (r + 14 * u), 4.5f * u, mPaint);
                }
            }
            mM.reset();
            mM.setScale(3.25f * u, 3.25f * u);
            mM.postTranslate(cx - 39 * u, cy - 40 * u);
            mPad.transform(mM, mTmp);
            mPaint.setColor(mC.onPrimary);
            c.drawPath(mTmp, mPaint);
        }
    }

    /**
     * The picture on the Notifications and Calls pages: a game on a small screen and, every
     * four seconds, what turns up over it with the option that is picked.
     */
    static final class Pic extends Looping {
        static final int NOTIFICATIONS = 0, CALLS = 1;
        private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF mR = new RectF();
        private final PageActivity.C mC;
        private final int mKind;
        private String mChoice = "";

        Pic(Context ctx, PageActivity.C c, int kind) {
            super(ctx);
            mC = c;
            mKind = kind;
        }

        void setChoice(String choice) {
            mChoice = choice;
            invalidate();
        }

        private void rr(Canvas c, float x, float y, float w, float h, float rad, int color) {
            mPaint.setStyle(Paint.Style.FILL);
            mPaint.setShader(null);
            mPaint.setColor(color);
            mR.set(x, y, x + w, y + h);
            c.drawRoundRect(mR, rad, rad, mPaint);
        }

        private void dot(Canvas c, float x, float y, float r, int color) {
            mPaint.setStyle(Paint.Style.FILL);
            mPaint.setShader(null);
            mPaint.setColor(color);
            c.drawCircle(x, y, r, mPaint);
        }

        @Override
        void draw(Canvas c, float t, float on) {
            final float u = dp(getContext(), 1);
            final float W = Math.min(getWidth() - 40 * u, 300 * u), H = 130 * u;
            final float X = (getWidth() - W) / 2f, Y = (getHeight() - H) / 2f;
            final float rad = (Ver.SEVENTEEN ? 22 : 16) * u;
            mPaint.setStyle(Paint.Style.FILL);
            mPaint.setShader(new LinearGradient(X, Y, X + W, Y + H, 0xFF1B1440, 0xFF3A1C5C, Shader.TileMode.CLAMP));
            mR.set(X, Y, X + W, Y + H);
            c.drawRoundRect(mR, rad, rad, mPaint);
            mPaint.setShader(null);
            mPaint.setStyle(Paint.Style.STROKE);
            mPaint.setStrokeWidth(2 * u);
            mPaint.setColor(0x8800E5FF);
            final Path road = new Path();
            road.moveTo(X + W * 0.3f, Y + H);
            road.lineTo(X + W * 0.5f, Y + H * 0.45f);
            road.lineTo(X + W * 0.7f, Y + H);
            c.drawPath(road, mPaint);

            // with motion off the overlay simply stays up
            final float k = (t % 4f) / 4f;
            final boolean show = !PerfWidgets.motionOn() || (k > 0.15f && k < 0.8f);
            final float a = !PerfWidgets.motionOn() ? 1f
                    : Math.min(1f, Math.max(0f, (k - 0.15f) * 10)) * Math.min(1f, Math.max(0f, (0.8f - k) * 10));
            final int layer = c.saveLayerAlpha(null, Math.round(255 * (show ? a : 0f)));
            if (mKind == NOTIFICATIONS) {
                if (GameMode.NOTIF_DEFAULT.equals(mChoice)) {
                    rr(c, X + W * 0.18f, Y + 10 * u, W * 0.64f, 34 * u, 12 * u, mC.cardHigh);
                    dot(c, X + W * 0.18f + 18 * u, Y + 27 * u, 8 * u, mC.primary);
                    rr(c, X + W * 0.18f + 34 * u, Y + 20 * u, W * 0.34f, 5 * u, 2 * u, mC.onSurface);
                    rr(c, X + W * 0.18f + 34 * u, Y + 30 * u, W * 0.24f, 4 * u, 2 * u, mC.onSurfaceVariant);
                } else if (GameMode.NOTIF_MINIMAL.equals(mChoice)) {
                    dot(c, X + W - 16 * u, Y + 16 * u, 5 * u, mC.tertiary);
                }
            } else {
                if (GameMode.CALLS_FULL.equals(mChoice)) {
                    rr(c, X, Y, W, H, rad, alpha(mC.card, 0.96f));
                    mPaint.setColor(mC.onSurface);
                    mPaint.setTextSize(15 * u);
                    mPaint.setFakeBoldText(true);
                    mPaint.setTextAlign(Paint.Align.CENTER);
                    c.drawText(getContext().getString(R.string.gm_pic_incoming), X + W / 2, Y + 44 * u, mPaint);
                    dot(c, X + W * 0.35f, Y + H - 34 * u, 14 * u, 0xFFE53935);
                    dot(c, X + W * 0.65f, Y + H - 34 * u, 14 * u, 0xFF43A047);
                } else if (GameMode.CALLS_POPUP.equals(mChoice)) {
                    rr(c, X + W * 0.2f, Y + 10 * u, W * 0.6f, 36 * u, 18 * u, mC.cardHigh);
                    dot(c, X + W * 0.8f - 18 * u, Y + 28 * u, 10 * u, 0xFF43A047);
                    dot(c, X + W * 0.8f - 42 * u, Y + 28 * u, 10 * u, 0xFFE53935);
                    rr(c, X + W * 0.2f + 16 * u, Y + 22 * u, W * 0.22f, 5 * u, 2 * u, mC.onSurface);
                    rr(c, X + W * 0.2f + 16 * u, Y + 31 * u, W * 0.14f, 4 * u, 2 * u, mC.onSurfaceVariant);
                } else {
                    dot(c, X + W - 20 * u, Y + 20 * u, 10 * u, 0xFFE53935);
                    mPaint.setStyle(Paint.Style.STROKE);
                    mPaint.setStrokeWidth(2.5f * u);
                    mPaint.setColor(Color.WHITE);
                    c.drawLine(X + W - 25 * u, Y + 15 * u, X + W - 15 * u, Y + 25 * u, mPaint);
                    c.drawLine(X + W - 15 * u, Y + 15 * u, X + W - 25 * u, Y + 25 * u, mPaint);
                }
            }
            c.restoreToCount(layer);
            // Do not disturb stays on for the whole game, so its sign doesn't blink
            if (mKind == NOTIFICATIONS && GameMode.NOTIF_OFF.equals(mChoice)) {
                dot(c, X + W - 20 * u, Y + 20 * u, 11 * u, alpha(mC.cardHigh, 0.9f));
                rr(c, X + W - 26 * u, Y + 19 * u, 12 * u, 3 * u, 1.5f * u, mC.onSurface);
            }
        }
    }

    /** Android 17 meter: a short line of the last frame rates. */
    static final class Spark extends View {
        private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float[] mFps = new float[20];
        private int mN;

        Spark(Context c, int color) {
            super(c);
            mPaint.setStyle(Paint.Style.STROKE);
            mPaint.setStrokeCap(Paint.Cap.ROUND);
            mPaint.setStrokeJoin(Paint.Join.ROUND);
            mPaint.setStrokeWidth(dp(c, 2));
            mPaint.setColor(color);
        }

        void setColor(int color) {
            mPaint.setColor(color);
            invalidate();
        }

        void add(float fps) {
            System.arraycopy(mFps, 1, mFps, 0, mFps.length - 1);
            mFps[mFps.length - 1] = fps;
            mN = Math.min(mFps.length, mN + 1);
            invalidate();
        }

        @Override
        protected void onDraw(Canvas c) {
            final float w = getWidth(), h = getHeight(), pad = dp(getContext(), 2);
            if (mN < 2) {
                c.drawLine(pad, h / 2, w - pad, h / 2, mPaint);
                return;
            }
            float lo = Float.MAX_VALUE, hi = 0;
            for (int i = mFps.length - mN; i < mFps.length; i++) {
                lo = Math.min(lo, mFps[i]);
                hi = Math.max(hi, mFps[i]);
            }
            // at least a 10 fps range, so a steady game draws a calm line
            final float span = Math.max(10f, hi - lo), mid = (hi + lo) / 2f;
            final Path p = new Path();
            for (int i = mFps.length - mN, j = 0; i < mFps.length; i++, j++) {
                final float x = pad + (w - 2 * pad) * j / (mN - 1f);
                final float y = h / 2f - (mFps[i] - mid) / span * (h - 2 * pad);
                if (j == 0) p.moveTo(x, y); else p.lineTo(x, y);
            }
            c.drawPath(p, mPaint);
        }
    }
}
