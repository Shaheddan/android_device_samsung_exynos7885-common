/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.settings.exynos;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.util.PathParser;
import android.util.TypedValue;
import android.view.View;

/**
 * The sample picture of Screen colours: a sunset with balloons over hills, skin tones,
 * strong colours and a grey ramp, so the colour modes are easy to tell apart.
 *
 * FULL is the picture at the top of the page; it is drawn as it is, so on the phone it
 * shows the panel's real colours. A newly picked mode spreads over it from where it was
 * picked (Android 15 and 16: a growing circle; 17: a sweep from left to right): the part
 * not reached yet keeps a rough imitation of the old mode. THUMB is a square crop for
 * Android 17's swatches, tinted to hint at a mode other than the one on screen.
 */
final class ScreenArt extends View {

    static final int FULL = 0, THUMB = 1;
    /** The picture's own size, in its units. */
    private static final float W = 360, H = 232;

    private final int mKind;
    private final float mDp;
    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint mChipPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF mRect = new RectF();
    private final Path mClip = new Path();
    private Bitmap mBitmap;
    private BitmapShader mShader;
    private float mCorner;
    private ColorMatrixColorFilter mLook, mOldLook;
    private float mReveal = 1f, mX, mY;
    private String mChip;
    private int mChipMode = -1;
    private float mChipPop = 1f;
    private ValueAnimator mAnim, mChipAnim;

    ScreenArt(Context c, int kind, float cornerDp) {
        super(c);
        mKind = kind;
        mDp = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 1, c.getResources().getDisplayMetrics());
        mCorner = cornerDp * mDp;
        mText.setColor(Color.WHITE);
        mText.setTypeface(Typeface.create(Typeface.DEFAULT, 500, false));
        mText.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 14,
                c.getResources().getDisplayMetrics()));
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    /** How a mode looks next to the one on screen (null: as it is). */
    static ColorMatrixColorFilter look(int mode, int onScreen) {
        if (mode == onScreen) return null;
        final float s = ScreenColours.saturation(mode) / ScreenColours.saturation(onScreen);
        final float k = ScreenColours.contrast(mode) / ScreenColours.contrast(onScreen);
        final ColorMatrix m = new ColorMatrix();
        m.setSaturation(s);
        final float t = 127.5f * (1f - k);
        m.postConcat(new ColorMatrix(new float[] {
            k, 0, 0, 0, t,
            0, k, 0, 0, t,
            0, 0, k, 0, t,
            0, 0, 0, 1, 0}));
        return new ColorMatrixColorFilter(m);
    }

    /** THUMB: the hint of the mode this swatch stands for. */
    void setLook(ColorMatrixColorFilter look) {
        mLook = look;
        invalidate();
    }

    /** FULL: the label on the picture (Android 15 and 16 also show the mode's dots). */
    void setChip(String label, int mode) {
        mChip = label;
        mChipMode = mode;
        invalidate();
    }

    /**
     * FULL: a mode was picked at (x, y) (in this view; may be outside it). oldMode is what
     * the screen showed before.
     */
    void change(String label, int mode, int oldMode, float x, float y) {
        mChip = label;
        mChipMode = mode;
        if (mAnim != null) mAnim.cancel();
        if (mChipAnim != null) mChipAnim.cancel();
        if (!PerfWidgets.motionOn() || oldMode == mode) {
            mReveal = 1f;
            mChipPop = 1f;
            invalidate();
            return;
        }
        mOldLook = look(oldMode, mode);
        mX = x;
        mY = y;
        mReveal = 0f;
        mAnim = ValueAnimator.ofFloat(0f, 1f);
        mAnim.setDuration(Ver.SEVENTEEN ? 700 : 750);
        mAnim.setInterpolator(PerfWidgets.EMPHASIZED);
        mAnim.addUpdateListener(a -> {
            mReveal = (float) a.getAnimatedValue();
            invalidate();
        });
        mAnim.start();
        if (!Ver.SEVENTEEN) {
            mChipPop = 0f;
            mChipAnim = ValueAnimator.ofFloat(0f, 1f);
            mChipAnim.setDuration(600);
            mChipAnim.setInterpolator(PerfWidgets.SPRING);
            mChipAnim.addUpdateListener(a -> {
                mChipPop = (float) a.getAnimatedValue();
                invalidate();
            });
            mChipAnim.start();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        if (mAnim != null) mAnim.cancel();
        if (mChipAnim != null) mChipAnim.cancel();
        mReveal = 1f;
        mChipPop = 1f;
        super.onDetachedFromWindow();
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        final int w = MeasureSpec.getSize(wSpec);
        setMeasuredDimension(w, mKind == FULL ? Math.round(w * H / W) : w);
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        if (w <= 0 || h <= 0) return;
        if (mBitmap != null) mBitmap.recycle();
        mBitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        final Canvas c = new Canvas(mBitmap);
        if (mKind == FULL) {
            // Fill the view, cropping the picture's longer side (like "slice").
            final float s = Math.max(w / W, h / H);
            c.translate((w - W * s) / 2f, (h - H * s) / 2f);
            c.scale(s, s);
        } else {
            // A square from the middle: sky, a balloon, the sun and the hills.
            final float s = w / 200f;
            c.scale(s, s);
            c.translate(-40, -30);
        }
        drawScene(c);
        mShader = new BitmapShader(mBitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
    }

    private static Path p(String d) {
        return PathParser.createPathFromPathData(d);
    }

    /** The picture in its own units (360 x 232). */
    private static void drawScene(Canvas c) {
        final Paint f = new Paint(Paint.ANTI_ALIAS_FLAG);
        f.setShader(new LinearGradient(0, 0, 0, 200,
                new int[] {0xFF1E3A8A, 0xFF7C3AED, 0xFFF97316, 0xFFFDE68A},
                new float[] {0f, 0.45f, 0.75f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, W, 200, f);
        f.setShader(new RadialGradient(252, 128, 60, new int[] {0xFFFFF7D6, 0xCCFFD27A, 0x00FF9A3C},
                new float[] {0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(252, 128, 60, f);
        f.setShader(null);
        f.setColor(0xFFFFF3C4);
        c.drawCircle(252, 128, 22, f);
        f.setColor(0xD94338CA);
        c.drawPath(p("M0 140 60 96 110 130 170 84 230 132 290 92 360 128V200H0Z"), f);
        f.setColor(0xFF0E7490);
        c.drawPath(p("M0 160 70 122 130 150 200 116 260 152 320 126 360 144V200H0Z"), f);
        f.setColor(0xFF15803D);
        c.drawPath(p("M0 176C60 160 120 186 190 168S300 160 360 172V200H0Z"), f);

        final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        line.setStyle(Paint.Style.STROKE);
        // three balloons
        f.setColor(0xFFEF4444);
        c.drawOval(68, 40, 104, 84, f);
        f.setColor(0xFF7C2D12);
        c.drawPath(p("M76 80h20l-4 8h-12z"), f);
        line.setColor(0xFFFDE68A);
        line.setStrokeWidth(3);
        c.drawLine(86, 40, 86, 84, line);
        f.setColor(0xFFFACC15);
        c.drawOval(137, 24, 163, 56, f);
        f.setColor(0xFF7C2D12);
        c.drawPath(p("M143 54h14l-3 6h-8z"), f);
        f.setColor(0xFF06B6D4);
        c.drawOval(297, 39, 327, 77, f);
        f.setColor(0xFF7C2D12);
        c.drawPath(p("M303 74h18l-4 7h-10z"), f);
        line.setColor(0xFFF472B6);
        line.setStrokeWidth(4);
        c.drawLine(297, 58, 327, 58, line);

        // skin tones, strong colours and a grey ramp along the bottom
        f.setColor(0xFF111111);
        c.drawRect(0, 200, W, H, f);
        final int[] sw = {0xFFE0AC8A, 0xFFC68863, 0xFFD32F2F, 0xFFF57C00, 0xFF388E3C, 0xFF1976D2, 0xFF7B1FA2};
        for (int i = 0; i < sw.length; i++) {
            f.setColor(sw[i]);
            c.drawRoundRect(6 + i * 36, 205, 38 + i * 36, 227, 5, 5, f);
        }
        f.setShader(new LinearGradient(258, 0, 354, 0, Color.WHITE, Color.BLACK, Shader.TileMode.CLAMP));
        c.drawRoundRect(258, 205, 354, 227, 5, 5, f);
        f.setShader(null);
    }

    /** The mode's four colour dots (red, yellow, blue, green), stronger for stronger modes. */
    static void dots(Canvas c, float cx, float cy, float size, int mode, Paint paint) {
        final ColorMatrix m = new ColorMatrix();
        m.setSaturation(mode == ScreenColours.NATURAL ? 0.75f : ScreenColours.saturation(mode));
        paint.setColorFilter(new ColorMatrixColorFilter(m));
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        final float s = size / 48f, r = 4.5f * s, a = 5f * s;
        final int[] col = {0xFFE53935, 0xFFFBC02D, 0xFF1E88E5, 0xFF43A047};
        final float[][] at = {{-a, -a}, {a, -a}, {-a, a}, {a, a}};
        for (int i = 0; i < 4; i++) {
            paint.setColor(col[i]);
            c.drawCircle(cx + at[i][0], cy + at[i][1], r, paint);
        }
        paint.setColorFilter(null);
    }

    private void drawPicture(Canvas canvas, ColorMatrixColorFilter look) {
        mPaint.setShader(mShader);
        mPaint.setColorFilter(look);
        canvas.drawRoundRect(mRect, mCorner, mCorner, mPaint);
        mPaint.setColorFilter(null);
        mPaint.setShader(null);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (mShader == null) return;
        final float w = getWidth(), h = getHeight();
        mRect.set(0, 0, w, h);
        if (mKind == THUMB) {
            drawPicture(canvas, mLook);
            return;
        }
        if (mReveal < 1f) {
            drawPicture(canvas, mOldLook);
            canvas.save();
            mClip.rewind();
            if (Ver.SEVENTEEN) {
                // A sweep with a soft leading edge.
                final float edge = (w + 40 * mDp) * mReveal;
                mClip.addRect(0, 0, edge, h, Path.Direction.CW);
            } else {
                final float far = (float) Math.max(Math.max(Math.hypot(mX, mY), Math.hypot(w - mX, mY)),
                        Math.max(Math.hypot(mX, h - mY), Math.hypot(w - mX, h - mY)));
                mClip.addCircle(mX, mY, far * mReveal, Path.Direction.CW);
            }
            canvas.clipPath(mClip);
            drawPicture(canvas, null);
            canvas.restore();
        } else {
            drawPicture(canvas, null);
        }
        drawChip(canvas, w);
    }

    private void drawChip(Canvas canvas, float w) {
        if (mChip == null) return;
        final float pad = 14 * mDp, textW = mText.measureText(mChip);
        final Paint.FontMetrics fm = mText.getFontMetrics();
        canvas.save();
        if (Ver.SEVENTEEN) {
            final float cw = textW + 24 * mDp, ch = 32 * mDp, x = w - pad - cw;
            mRect.set(x, pad, x + cw, pad + ch);
            mChipPaint.setColor(0x8C141418);
            canvas.drawRoundRect(mRect, 14 * mDp, 14 * mDp, mChipPaint);
            canvas.drawText(mChip, x + 12 * mDp, pad + ch / 2f - (fm.ascent + fm.descent) / 2f, mText);
        } else {
            final float ch = 38 * mDp, cw = textW + 52 * mDp, x = pad;
            if (mChipPop < 1f) {
                final float s = 0.5f + 0.5f * mChipPop;
                canvas.rotate(-50f * (1f - mChipPop), x + ch / 2f, pad + ch / 2f);
                canvas.scale(s, s, x + ch / 2f, pad + ch / 2f);
            }
            mRect.set(x, pad, x + cw, pad + ch);
            mChipPaint.setColor(0x6B000000);
            canvas.drawRoundRect(mRect, ch / 2f, ch / 2f, mChipPaint);
            if (mChipMode >= 0) dots(canvas, x + ch / 2f, pad + ch / 2f, 26 * mDp, mChipMode, mChipPaint);
            canvas.drawText(mChip, x + 40 * mDp, pad + ch / 2f - (fm.ascent + fm.descent) / 2f, mText);
        }
        canvas.restore();
    }
}
