/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.settings.exynos;

import android.animation.ValueAnimator;
import android.app.ActivityManager;
import android.content.ComponentCallbacks;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.hardware.display.DisplayManager;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.Log;
import android.util.TypedValue;
import android.view.Display;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executor;

/**
 * What Game Mode puts over a game: a handle on the left edge that opens the game panel, the
 * panel itself (boost, level, and tiles for calls, notifications, brightness lock, the
 * meter, a screenshot, screen recording, mistouch prevention and colour plus), and the FPS
 * and RAM meter, which can be held and dragged anywhere.
 *
 * Android 15 and 16 get the rounded, tonal look of their Performance pages; Android 17 the
 * gradient squircles and the panel with live numbers, as on its Performance pages.
 */
final class GameOverlay {

    private static final String TAG = "ExynosGame";
    private static final String[] LEVELS = {"light", "smooth", "fast", "max", "oc1", "oc2"};

    private final GameWatch mWatch;
    private final boolean mPreview;
    private final Context mWin;
    private final WindowManager mWm;
    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private PageActivity.C mC;
    private int mTask = -1;
    private boolean mHidden, mPanelOpen, mRemoved;

    private HandleView mHandle;
    private FrameLayout mMeter;
    private WindowManager.LayoutParams mMeterLp;
    private TextView mMeterFps, mMeterRam;
    private GameArt.Spark mSpark;
    private FrameLayout mPanelRoot;
    private TextView mLiveFps, mLiveRam, mLiveTemp;

    private Object mFpsCallback;
    private float mFps = -1f;

    GameOverlay(Context c, GameWatch watch, boolean preview) {
        mWatch = watch;
        mPreview = preview;
        final Display d = c.getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY);
        mWin = c.createWindowContext(d, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null);
        mWm = mWin.getSystemService(WindowManager.class);
        mC = new PageActivity.C(mWin);
    }

    boolean isPreview() {
        return mPreview;
    }

    // ---- lifecycle ----------------------------------------------------------------------

    void show(int task) {
        mTask = task;
        mWin.registerComponentCallbacks(mConfig);
        try {
            addHandle();
            addMeter();
        } catch (RuntimeException e) {
            Log.e(TAG, "Can't show the game sidebar", e);
        }
        if (mPreview) openPanel();
        updateFps();
        mHandler.post(mLive);
    }

    void setTask(int task) {
        if (task == mTask) return;
        mTask = task;
        listenFps(false);
        updateFps();
    }

    /** A setting changed (here or on the page): show the new state. */
    void refresh() {
        if (mRemoved) return;
        updateHandle();
        buildMeter();
        if (mMeter != null) {
            mMeter.setVisibility(!mHidden && GameMode.get(mWin, GameMode.METER) ? View.VISIBLE : View.GONE);
        }
        if (mPanelOpen) buildPanel();
        updateFps();
    }

    void setHidden(boolean hidden) {
        mHidden = hidden;
        if (hidden && mPanelOpen) closePanel(false);
        refresh();
    }

    void remove() {
        mRemoved = true;
        mHandler.removeCallbacksAndMessages(null);
        listenFps(false);
        try {
            mWin.unregisterComponentCallbacks(mConfig);
        } catch (RuntimeException e) {
            // not registered
        }
        for (View v : new View[] {mHandle, mMeter, mPanelRoot}) {
            if (v != null && v.isAttachedToWindow()) {
                try {
                    mWm.removeViewImmediate(v);
                } catch (RuntimeException e) {
                    Log.w(TAG, "Overlay already gone", e);
                }
            }
        }
    }

    private final ComponentCallbacks mConfig = new ComponentCallbacks() {
        @Override
        public void onConfigurationChanged(Configuration cfg) {
            // turned sideways, or the theme changed: new colours, new places
            mC = new PageActivity.C(mWin);
            mHandler.post(() -> {
                if (mRemoved) return;
                if (mHandle != null) mHandle.invalidate();
                placeMeter(false);
                refresh();
            });
        }

        @Override
        public void onLowMemory() {}
    };

    // ---- helpers ------------------------------------------------------------------------

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                mWin.getResources().getDisplayMetrics()));
    }

    private String str(int res, Object... args) {
        return mWin.getString(res, args);
    }

    private TextView text(float sp, int color, int weight) {
        final TextView t = new TextView(mWin);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setTypeface(Typeface.create(Typeface.DEFAULT, weight, false));
        t.setSingleLine(false);
        return t;
    }

    private static GradientDrawable shape(int color, float r) {
        final GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(r);
        return d;
    }

    private static GradientDrawable gradient(int a, int b, float r) {
        final GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[] {a, b});
        d.setCornerRadius(r);
        return d;
    }

    private Drawable ripple(Drawable content, float r) {
        return new RippleDrawable(ColorStateList.valueOf(GameArt.alpha(mC.onSurface, 0.12f)), content,
                shape(Color.WHITE, r));
    }

    private ImageView icon(String d, int color, int size) {
        final ImageView v = new ImageView(mWin);
        v.setImageDrawable(new GameArt.Icon(d, color));
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(size), dp(size)));
        return v;
    }

    private WindowManager.LayoutParams params(int w, int h) {
        final WindowManager.LayoutParams p = new WindowManager.LayoutParams(w, h,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        p.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        p.gravity = Gravity.TOP | Gravity.LEFT;
        return p;
    }

    private Rect screen() {
        return mWm.getCurrentWindowMetrics().getBounds();
    }

    // ---- the handle -------------------------------------------------------------------

    private void addHandle() {
        mHandle = new HandleView(mWin);
        mHandle.setContentDescription(str(R.string.gm_handle_desc));
        final WindowManager.LayoutParams p = params(dp(28), dp(96));
        p.gravity = Gravity.LEFT | Gravity.CENTER_VERTICAL;
        p.setTitle("GameModeHandle");
        mWm.addView(mHandle, p);
        updateHandle();
    }

    private void updateHandle() {
        if (mHandle == null) return;
        final boolean show = !mHidden && !mPanelOpen && GameMode.get(mWin, GameMode.SIDEBAR);
        mHandle.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    /** A glowing bar on the screen edge that breathes a little; tap or swipe it in. */
    private final class HandleView extends View {
        private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF mR = new RectF();
        private ValueAnimator mLoop;
        private float mDownX;
        private boolean mOpened;

        HandleView(Context c) {
            super(c);
            setOnTouchListener((v, e) -> {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        mDownX = e.getRawX();
                        mOpened = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        if (!mOpened && e.getRawX() - mDownX > dp(16)) {
                            mOpened = true;
                            openPanel();
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (!mOpened) openPanel();
                        return true;
                    default:
                        return true;
                }
            });
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (!PerfWidgets.motionOn()) return;
            mLoop = ValueAnimator.ofFloat(0f, 1f);
            mLoop.setDuration(2400);
            mLoop.setRepeatCount(ValueAnimator.INFINITE);
            mLoop.setInterpolator(new LinearInterpolator());
            mLoop.addUpdateListener(a -> invalidate());
            mLoop.start();
        }

        @Override
        protected void onDetachedFromWindow() {
            if (mLoop != null) mLoop.cancel();
            super.onDetachedFromWindow();
        }

        @Override
        protected void onDraw(Canvas c) {
            final float k = mLoop == null ? 0f : (float) mLoop.getAnimatedValue();
            final float x = dp(6) + dp(3) * (float) (0.5 - 0.5 * Math.cos(k * 2 * Math.PI));
            final float w = dp(Ver.SEVENTEEN ? 8 : 6), h = dp(70), y = (getHeight() - h) / 2f;
            mR.set(x, y, x + w, y + h);
            mPaint.setShader(null);
            // glow
            mPaint.setColor(GameArt.alpha(Ver.SEVENTEEN ? mC.primary : Color.WHITE, 0.25f));
            final RectF g = new RectF(mR.left - dp(3), mR.top - dp(3), mR.right + dp(3), mR.bottom + dp(3));
            c.drawRoundRect(g, dp(7), dp(7), mPaint);
            if (Ver.SEVENTEEN) {
                mPaint.setShader(new android.graphics.LinearGradient(0, mR.top, 0, mR.bottom, mC.primary,
                        mC.tertiary, android.graphics.Shader.TileMode.CLAMP));
            } else {
                mPaint.setColor(GameArt.alpha(Color.WHITE, 0.75f));
            }
            c.drawRoundRect(mR, w / 2, w / 2, mPaint);
        }
    }

    // ---- the meter ----------------------------------------------------------------------

    private void addMeter() {
        mMeter = new FrameLayout(mWin);
        buildMeter();
        mMeterLp = params(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT);
        mMeterLp.setTitle("GameModeMeter");
        mMeter.setVisibility(GameMode.get(mWin, GameMode.METER) ? View.VISIBLE : View.GONE);
        mMeter.setOnTouchListener(new MeterDrag());
        mWm.addView(mMeter, mMeterLp);
        // its size is known once laid out: then put it where it was left (top right at first)
        mMeter.post(() -> placeMeter(false));
    }

    private void buildMeter() {
        if (mMeter == null) return;
        mMeter.removeAllViews();
        final boolean solid = GameMode.get(mWin, GameMode.SOLID);
        final LinearLayout row = new LinearLayout(mWin);
        row.setGravity(Gravity.CENTER_VERTICAL);
        final int fg;
        if (Ver.SEVENTEEN) {
            fg = solid ? mC.onPrimaryContainer : Color.WHITE;
            row.setBackground(shape(solid ? GameArt.mix(0xFF0A0C14, mC.primaryContainer, 0.9f) : 0x470A0C14,
                    dp(solid ? 18 : 16)));
            row.setPadding(dp(10), dp(6), dp(10), dp(6));
            mMeterFps = meterValue(row, fg, R.string.gm_m_fps, solid);
            mMeterRam = meterValue(row, fg, R.string.gm_m_free, solid);
            mSpark = new GameArt.Spark(mWin, solid ? mC.tertiary : Color.WHITE);
            row.addView(mSpark, new LinearLayout.LayoutParams(dp(46), dp(22)));
        } else {
            fg = solid ? mC.onSurface : Color.WHITE;
            final GradientDrawable bg = shape(solid ? mC.card : 0x470A0C14, dp(99));
            if (solid) bg.setStroke(Math.max(1, dp(1)), GameArt.alpha(mC.onSurface, 0.12f));
            row.setBackground(bg);
            row.setPadding(dp(12), dp(7), dp(12), dp(7));
            final View dot = new View(mWin);
            final GradientDrawable dd = new GradientDrawable();
            dd.setShape(GradientDrawable.OVAL);
            dd.setColor(mC.primary);
            dot.setBackground(dd);
            final LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(dp(8), dp(8));
            dl.setMarginEnd(dp(8));
            row.addView(dot, dl);
            mMeterFps = meterText(row, fg, true);
            meterText(row, fg, false).setText(" " + str(R.string.gm_m_fps));
            final View sep = new View(mWin);
            sep.setBackgroundColor(GameArt.alpha(fg, 0.3f));
            final LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(Math.max(1, dp(1)), dp(12));
            sl.setMargins(dp(8), 0, dp(8), 0);
            row.addView(sep, sl);
            meterText(row, fg, false).setText(str(R.string.gm_m_ram) + " ");
            mMeterRam = meterText(row, fg, true);
            meterText(row, fg, false).setText(" " + str(R.string.gm_m_free));
            mSpark = null;
        }
        if (!solid) {
            // no tile: a shadow keeps the white numbers readable on bright games
            for (int i = 0; i < row.getChildCount(); i++) shadow(row.getChildAt(i));
        }
        mMeter.addView(row, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        showNumbers();
    }

    private void shadow(View v) {
        if (v instanceof TextView) {
            ((TextView) v).setShadowLayer(dp(3), 0, dp(1), 0xCC000000);
        } else if (v instanceof ViewGroup) {
            final ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) shadow(g.getChildAt(i));
        }
    }

    private TextView meterText(LinearLayout row, int fg, boolean bold) {
        final TextView t = text(12, fg, bold ? 700 : 500);
        t.setFontFeatureSettings("tnum");
        t.setSingleLine(true);
        row.addView(t);
        return t;
    }

    /** Android 17: a big number over its label. */
    private TextView meterValue(LinearLayout row, int fg, int label, boolean solid) {
        final LinearLayout col = new LinearLayout(mWin);
        col.setOrientation(LinearLayout.VERTICAL);
        final TextView v = text(17, fg, 700);
        v.setFontFeatureSettings("tnum");
        v.setSingleLine(true);
        col.addView(v);
        final TextView l = text(10, GameArt.alpha(fg, 0.75f), 500);
        l.setText(label);
        l.setSingleLine(true);
        col.addView(l);
        final LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        p.setMarginEnd(dp(12));
        row.addView(col, p);
        return v;
    }

    /** Puts the meter where it was left, as a share of the screen, so turning it keeps its corner. */
    private void placeMeter(boolean save) {
        if (mMeter == null || mMeterLp == null || mRemoved) return;
        final Rect s = screen();
        final int w = mMeter.getWidth() > 0 ? mMeter.getWidth() : dp(170);
        final int h = mMeter.getHeight() > 0 ? mMeter.getHeight() : dp(30);
        final SharedPreferences p = GameMode.prefs(mWin);
        final int minX = dp(16), maxX = Math.max(minX, s.width() - w - dp(16));
        final int minY = dp(10), maxY = Math.max(minY, s.height() - h - dp(10));
        if (save) {
            p.edit().putFloat(GameMode.METER_X, (mMeterLp.x - minX) / (float) Math.max(1, maxX - minX))
                    .putFloat(GameMode.METER_Y, (mMeterLp.y - minY) / (float) Math.max(1, maxY - minY)).apply();
            return;
        }
        // first time: the top right corner, clear of the screen's rounded corner
        final float fx = p.getFloat(GameMode.METER_X, 1f), fy = p.getFloat(GameMode.METER_Y, 0f);
        mMeterLp.x = minX + Math.round(Math.max(0f, Math.min(1f, fx)) * (maxX - minX));
        mMeterLp.y = minY + Math.round(Math.max(0f, Math.min(1f, fy)) * (maxY - minY));
        if (mMeter.isAttachedToWindow()) mWm.updateViewLayout(mMeter, mMeterLp);
    }

    /** Hold the meter, then drag it. A plain touch does nothing, so a game tap can't move it. */
    private final class MeterDrag implements View.OnTouchListener {
        private float mDownX, mDownY;
        private int mStartX, mStartY;
        private boolean mDragging, mCancelled;
        private final Runnable mLift = () -> {
            mDragging = true;
            mMeter.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
            mMeter.animate().scaleX(1.08f).scaleY(1.08f).setDuration(150).start();
        };

        @Override
        public boolean onTouch(View v, MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    mDownX = e.getRawX();
                    mDownY = e.getRawY();
                    mStartX = mMeterLp.x;
                    mStartY = mMeterLp.y;
                    mDragging = false;
                    mCancelled = false;
                    mHandler.postDelayed(mLift, ViewConfiguration.getLongPressTimeout() * 2 / 3);
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    final float dx = e.getRawX() - mDownX, dy = e.getRawY() - mDownY;
                    if (!mDragging) {
                        if (!mCancelled && Math.hypot(dx, dy) > ViewConfiguration.get(mWin).getScaledTouchSlop()) {
                            mCancelled = true;
                            mHandler.removeCallbacks(mLift);
                        }
                        return true;
                    }
                    final Rect s = screen();
                    mMeterLp.x = Math.round(Math.max(dp(16), Math.min(mStartX + dx, s.width() - v.getWidth() - dp(16))));
                    mMeterLp.y = Math.round(Math.max(dp(10), Math.min(mStartY + dy, s.height() - v.getHeight() - dp(10))));
                    mWm.updateViewLayout(mMeter, mMeterLp);
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    mHandler.removeCallbacks(mLift);
                    if (mDragging) {
                        mMeter.animate().scaleX(1f).scaleY(1f).setDuration(200).start();
                        placeMeter(true);
                    }
                    mDragging = false;
                    return true;
                default:
                    return true;
            }
        }
    }

    // ---- live numbers -------------------------------------------------------------------

    private final Runnable mLive = new Runnable() {
        @Override
        public void run() {
            if (mRemoved) return;
            showNumbers();
            mHandler.postDelayed(this, 1000);
        }
    };

    private void showNumbers() {
        final String fps = mFps < 0 ? "--" : String.valueOf(Math.round(mFps));
        final String ram = String.format(Locale.getDefault(), "%.1f", freeRamGb());
        if (mMeterFps != null) mMeterFps.setText(fps);
        if (mMeterRam != null) mMeterRam.setText(ram);
        if (mLiveFps != null) mLiveFps.setText(fps);
        if (mLiveRam != null) mLiveRam.setText(ram);
        if (mLiveTemp != null) mLiveTemp.setText(batteryTemp());
    }

    private float freeRamGb() {
        final ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        mWin.getSystemService(ActivityManager.class).getMemoryInfo(mi);
        return mi.availMem / (1024f * 1024f * 1024f);
    }

    private String batteryTemp() {
        final Intent b = mWin.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (b == null) return "--";
        return Math.round(b.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f) + "°";
    }

    /** Frame rate of the game's task, from SurfaceFlinger, while something shows it. */
    private void updateFps() {
        final boolean need = !mHidden && mTask >= 0
                && (GameMode.get(mWin, GameMode.METER) || (mPanelOpen && Ver.SEVENTEEN));
        listenFps(need);
    }

    private void listenFps(boolean on) {
        try {
            if (on && mFpsCallback == null) {
                final android.window.TaskFpsCallback cb = new android.window.TaskFpsCallback() {
                    @Override
                    public void onFpsReported(float fps) {
                        mFps = fps;
                        if (mSpark != null) mSpark.add(fps);
                    }
                };
                WindowManager.class.getMethod("registerTaskFpsCallback", int.class, Executor.class,
                        android.window.TaskFpsCallback.class).invoke(mWm, mTask, mWin.getMainExecutor(), cb);
                mFpsCallback = cb;
            } else if (!on && mFpsCallback != null) {
                WindowManager.class.getMethod("unregisterTaskFpsCallback", android.window.TaskFpsCallback.class)
                        .invoke(mWm, mFpsCallback);
                mFpsCallback = null;
                mFps = -1f;
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            Log.w(TAG, "No frame rate for task " + mTask, e);
            mFpsCallback = null;
        }
    }

    // ---- the panel ----------------------------------------------------------------------

    private void openPanel() {
        if (mPanelOpen || mRemoved) return;
        mPanelOpen = true;
        mPanelRoot = new FrameLayout(mWin);
        final View scrim = new View(mWin);
        scrim.setBackgroundColor(0x59000000);
        scrim.setOnClickListener(v -> closePanel(true));
        mPanelRoot.addView(scrim, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        final WindowManager.LayoutParams p = params(WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT);
        p.setTitle("GameModePanel");
        mWm.addView(mPanelRoot, p);
        buildPanel();
        updateHandle();
        updateFps();
        if (PerfWidgets.motionOn()) {
            scrim.setAlpha(0f);
            scrim.animate().alpha(1f).setDuration(250).start();
            final View panel = mPanelRoot.getChildAt(1);
            panel.setAlpha(0f);
            panel.setTranslationX(-dp(30));
            panel.animate().alpha(1f).translationX(0f).setDuration(450).setInterpolator(PerfWidgets.EMPHASIZED).start();
        }
    }

    private void closePanel(boolean animated) {
        if (!mPanelOpen) return;
        mPanelOpen = false;
        final View root = mPanelRoot;
        mPanelRoot = null;
        mLiveFps = mLiveRam = mLiveTemp = null;
        final Runnable gone = () -> {
            if (root.isAttachedToWindow()) mWm.removeViewImmediate(root);
            if (mPreview) mWatch.previewDone();
        };
        if (animated && PerfWidgets.motionOn() && root.isAttachedToWindow()) {
            root.animate().alpha(0f).setDuration(180).withEndAction(gone).start();
        } else {
            gone.run();
        }
        updateHandle();
        updateFps();
    }

    private void buildPanel() {
        if (mPanelRoot == null) return;
        while (mPanelRoot.getChildCount() > 1) mPanelRoot.removeViewAt(1);
        final Rect s = screen();
        final int wDp = Math.round(s.width() / mWin.getResources().getDisplayMetrics().density);
        final boolean wide17 = Ver.SEVENTEEN && wDp >= 640;
        final int width = Math.min(dp(wide17 ? 600 : 430), s.width() - dp(28));

        final ScrollView scroll = new ScrollView(mWin);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setBackground(shape(GameArt.alpha(Ver.SEVENTEEN ? mC.bg : mC.card, 0.95f), dp(Ver.SEVENTEEN ? 32 : 28)));
        scroll.setClipToOutline(true);
        final LinearLayout col = new LinearLayout(mWin);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(14), dp(12), dp(14), dp(14));
        scroll.addView(col);
        col.addView(header());

        if (wide17) {
            final LinearLayout two = new LinearLayout(mWin);
            final LinearLayout left = new LinearLayout(mWin);
            left.setOrientation(LinearLayout.VERTICAL);
            left.addView(live(true));
            left.addView(boost(), lpm(-1, -2, 0, 10, 0, 0));
            left.addView(levels(), lpm(-1, -2, 0, 8, 0, 0));
            two.addView(left, new LinearLayout.LayoutParams(dp(236), ViewGroup.LayoutParams.WRAP_CONTENT));
            final LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            rp.setMarginStart(dp(10));
            two.addView(tiles(2), rp);
            col.addView(two);
        } else {
            if (Ver.SEVENTEEN) col.addView(live(false), lpm(-1, -2, 0, 0, 0, 10));
            col.addView(boost());
            col.addView(levels(), lpm(-1, -2, 0, 8, 0, 8));
            col.addView(tiles(Ver.SEVENTEEN ? 2 : 4));
        }
        final FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(width, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.LEFT | Gravity.CENTER_VERTICAL);
        p.setMargins(dp(14), dp(14), dp(14), dp(14));
        // swallow taps on the panel's gaps so they don't close it
        scroll.setOnClickListener(v -> { });
        mPanelRoot.addView(scroll, p);
        showNumbers();
    }

    private LinearLayout.LayoutParams lpm(int w, int h, int l, int t, int r, int b) {
        final LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w == -1 ? ViewGroup.LayoutParams.MATCH_PARENT
                : ViewGroup.LayoutParams.WRAP_CONTENT, h == -1 ? ViewGroup.LayoutParams.MATCH_PARENT
                : ViewGroup.LayoutParams.WRAP_CONTENT);
        p.setMargins(dp(l), dp(t), dp(r), dp(b));
        return p;
    }

    private View header() {
        final LinearLayout h = new LinearLayout(mWin);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.setPadding(dp(4), dp(2), 0, dp(10));
        final TextView t = text(18, mC.onSurface, Ver.SEVENTEEN ? 600 : 500);
        t.setText(R.string.gm_title);
        h.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final ImageView gear = icon(GameArt.GEAR, mC.onSurfaceVariant, 40);
        gear.setPadding(dp(10), dp(10), dp(10), dp(10));
        gear.setBackground(ripple(shape(Color.TRANSPARENT, dp(20)), dp(20)));
        gear.setContentDescription(str(R.string.gm_settings_desc));
        gear.setOnClickListener(v -> {
            closePanel(false);
            final Intent i = new Intent(mWin, PerformanceActivity.class)
                    .putExtra(PerformanceActivity.EXTRA_SECTION, PerformanceActivity.SECTION_GAMING)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try {
                mWin.startActivity(i);
            } catch (RuntimeException e) {
                Log.w(TAG, "Can't open Game Mode", e);
            }
        });
        h.addView(gear);
        return h;
    }

    /** Android 17: FPS, free RAM and battery temperature, live. */
    private View live(boolean stacked) {
        final LinearLayout box = new LinearLayout(mWin);
        box.setOrientation(stacked ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        final TextView[] v = new TextView[3];
        final int[] labels = {R.string.gm_live_fps, R.string.gm_live_ram, R.string.gm_live_temp};
        for (int i = 0; i < 3; i++) {
            final LinearLayout cell = new LinearLayout(mWin);
            cell.setOrientation(stacked ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
            cell.setGravity(stacked ? Gravity.CENTER_VERTICAL : Gravity.START);
            cell.setPadding(dp(12), dp(stacked ? 8 : 10), dp(12), dp(stacked ? 8 : 10));
            cell.setBackground(gradient(GameArt.mix(mC.cardHigh, mC.primary, 0.26f),
                    GameArt.mix(mC.cardHigh, mC.tertiary, 0.26f), dp(18)));
            v[i] = text(22, mC.onSurface, 700);
            v[i].setFontFeatureSettings("tnum");
            v[i].setSingleLine(true);
            cell.addView(v[i]);
            final TextView l = text(11, mC.onSurfaceVariant, 400);
            l.setText(labels[i]);
            l.setSingleLine(true);
            final LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            if (stacked) ll.setMarginStart(dp(8));
            cell.addView(l, ll);
            final LinearLayout.LayoutParams cp = stacked
                    ? new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    : new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) {
                if (stacked) cp.topMargin = dp(6); else cp.setMarginStart(dp(6));
            }
            box.addView(cell, cp);
        }
        mLiveFps = v[0];
        mLiveRam = v[1];
        mLiveTemp = v[2];
        return box;
    }

    /** Gaming boost: on and off right from the game. */
    private View boost() {
        final boolean on = PerfProfiles.gaming();
        final LinearLayout card = new LinearLayout(mWin);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(12), dp(9), dp(12), dp(9));
        final int bg = on && Ver.SEVENTEEN ? GameArt.mix(mC.cardHigh, mC.tertiary, 0.18f) : mC.cardHigh;
        card.setBackground(ripple(shape(bg, dp(Ver.SEVENTEEN ? 18 : 22)), dp(Ver.SEVENTEEN ? 18 : 22)));
        final FrameLayout key = new FrameLayout(mWin);
        final float kr = dp(Ver.SEVENTEEN ? 14 : 18);
        key.setBackground(on ? (Ver.SEVENTEEN ? gradient(mC.primary, mC.tertiary, kr) : shape(mC.primary, kr))
                : shape(mC.card, kr));
        final ImageView bolt = icon(GameArt.BOLT, on ? mC.onPrimary : mC.onSurfaceVariant, 22);
        key.addView(bolt, new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER));
        card.addView(key, new LinearLayout.LayoutParams(dp(64), dp(36)));
        final LinearLayout col = new LinearLayout(mWin);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(14), 0, 0, 0);
        final TextView t = text(15, mC.onSurface, 500);
        t.setText(R.string.gm_boost);
        col.addView(t);
        final TextView s = text(12, mC.onSurfaceVariant, 400);
        s.setText(on ? str(R.string.gm_boost_on_line, str(GameMode.levelTitle(GameMode.levelNow())))
                : str(R.string.gm_boost_off_line));
        col.addView(s);
        card.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.setOnClickListener(v -> {
            mWatch.setBoost(!on);
            buildPanel();
        });
        return card;
    }

    /**
     * The gaming level: the four normal ones, plus OC 1 / OC 2 when that overclock profile is
     * the one running (OC 2 brings both), the same rule as the Game Mode page.
     */
    private View levels() {
        final boolean on = PerfProfiles.gaming();
        final String running = PerfProfiles.active();
        final List<String> lv = new ArrayList<>();
        for (String l : LEVELS) {
            if (PerfProfiles.gameLevelOk(l, running)) lv.add(l);
        }
        final String cur = GameMode.levelNow();
        final boolean grid = Ver.SEVENTEEN && lv.size() > 4 && mPanelRoot != null
                && Math.round(screen().width() / mWin.getResources().getDisplayMetrics().density) >= 640;
        final LinearLayout box = new LinearLayout(mWin);
        box.setOrientation(LinearLayout.VERTICAL);
        LinearLayout row = null;
        final int perRow = grid ? 3 : lv.size();
        for (int i = 0; i < lv.size(); i++) {
            if (i % perRow == 0) {
                row = new LinearLayout(mWin);
                final LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                if (i > 0) rp.topMargin = dp(3);
                box.addView(row, rp);
            }
            final String k = lv.get(i);
            final boolean sel = k.equals(cur), oc = k.startsWith("oc");
            final TextView b = text(12, sel ? (Ver.SEVENTEEN ? mC.onPrimary : (oc ? mC.onTertiaryContainer
                    : mC.onPrimaryContainer)) : (oc ? mC.tertiary : mC.onSurfaceVariant), 500);
            b.setGravity(Gravity.CENTER);
            b.setSingleLine(true);
            b.setEllipsize(TextUtils.TruncateAt.END);
            b.setPadding(dp(2), dp(9), dp(2), dp(9));
            b.setText(oc ? str("oc1".equals(k) ? R.string.gm_oc1_chip : R.string.gm_oc2_chip) : str(GameMode.levelTitle(k)));
            final int col = i % perRow, last = Math.min(perRow, lv.size() - (i / perRow) * perRow) - 1;
            final float big = dp(18), small = dp(grid ? 10 : 8);
            final float l = sel || (!grid && col == 0) ? big : small, r = sel || (!grid && col == last) ? big : small;
            final GradientDrawable d;
            if (sel && Ver.SEVENTEEN) {
                d = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                        oc ? new int[] {mC.tertiary, mC.primary} : new int[] {mC.primary, mC.tertiary});
            } else {
                d = new GradientDrawable();
                d.setColor(sel ? (oc ? mC.tertiaryContainer : mC.primaryContainer) : mC.cardHigh);
            }
            d.setCornerRadii(new float[] {l, l, r, r, r, r, l, l});
            b.setBackground(ripple(d, big));
            final LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (col > 0) bp.setMarginStart(dp(3));
            row.addView(b, bp);
            b.setOnClickListener(v -> {
                mWatch.setLevel(k);
                buildPanel();
            });
        }
        // the grid's last row: keep the chips the same width as above
        if (grid && lv.size() % perRow != 0) {
            for (int i = lv.size() % perRow; i < perRow; i++) {
                final LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(0, 1, 1f);
                sp.setMarginStart(dp(3));
                row.addView(new View(mWin), sp);
            }
        }
        box.setAlpha(on ? 1f : 0.5f);
        if (!on) {
            for (int i = 0; i < box.getChildCount(); i++) {
                final ViewGroup r = (ViewGroup) box.getChildAt(i);
                for (int j = 0; j < r.getChildCount(); j++) r.getChildAt(j).setEnabled(false);
            }
        }
        return box;
    }

    private interface Tap {
        void run();
    }

    private View tiles(int columns) {
        final String calls = GameMode.calls(mWin), notif = GameMode.notifications(mWin);
        final boolean bright = GameMode.get(mWin, GameMode.BRIGHTNESS), meter = GameMode.get(mWin, GameMode.METER);
        final boolean touch = GameMode.get(mWin, GameMode.MISTOUCH), colour = GameMode.get(mWin, GameMode.COLOUR);
        final boolean rec = mWatch.recording();
        final LinearLayout grid = new LinearLayout(mWin);
        grid.setOrientation(LinearLayout.VERTICAL);
        final View[] t = {
            tile(GameArt.CALL, R.string.gm_t_calls, str(GameMode.callsTitle(calls)), !GameMode.CALLS_FULL.equals(calls),
                    columns, () -> GameMode.setChoice(mWin, GameMode.CALLS, GameMode.next(GameMode.CALL_MODES, calls))),
            tile(GameArt.BELL, R.string.gm_t_notif, str(GameMode.notifTitle(notif)), !GameMode.NOTIF_DEFAULT.equals(notif),
                    columns, () -> GameMode.setChoice(mWin, GameMode.NOTIFICATIONS, GameMode.next(GameMode.NOTIFS, notif))),
            tile(GameArt.BRLOCK, R.string.gm_t_bright, str(bright ? R.string.gm_on : R.string.gm_off), bright,
                    columns, () -> GameMode.set(mWin, GameMode.BRIGHTNESS, !bright)),
            tile(GameArt.METER, R.string.gm_t_meter, str(meter ? R.string.gm_shown : R.string.gm_hidden), meter,
                    columns, () -> GameMode.set(mWin, GameMode.METER, !meter)),
            tile(GameArt.SHOT, R.string.gm_t_shot, str(R.string.gm_t_shot_value), false, columns, () -> {
                closePanel(false);
                mWatch.screenshot();
            }),
            tile(GameArt.REC, R.string.gm_t_rec, str(rec ? R.string.gm_t_rec_on : R.string.gm_t_rec_start), rec,
                    columns, () -> {
                        closePanel(false);
                        mWatch.record(!rec);
                    }),
            tile(GameArt.TOUCHOFF, R.string.gm_t_touch, str(touch ? R.string.gm_on : R.string.gm_off), touch,
                    columns, () -> GameMode.set(mWin, GameMode.MISTOUCH, !touch)),
            tile(GameArt.PALETTE, R.string.gm_t_colour, str(colour ? R.string.gm_on : R.string.gm_off), colour,
                    columns, () -> GameMode.set(mWin, GameMode.COLOUR, !colour)),
        };
        LinearLayout row = null;
        for (int i = 0; i < t.length; i++) {
            if (i % columns == 0) {
                row = new LinearLayout(mWin);
                final LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                if (i > 0) rp.topMargin = dp(6);
                grid.addView(row, rp);
            }
            final LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
            if (i % columns > 0) p.setMarginStart(dp(6));
            row.addView(t[i], p);
        }
        return grid;
    }

    /**
     * One tile. Android 15/16 (four across): symbol in a circle over two short lines, the
     * secondary container when on. Android 17 (two across): a rounded square symbol beside
     * the lines, primary-to-tertiary when on.
     */
    private View tile(String glyph, int title, String value, boolean on, int columns, Tap tap) {
        final boolean narrow = columns >= 4;
        final LinearLayout t = new LinearLayout(mWin);
        t.setOrientation(narrow ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        t.setGravity(narrow ? Gravity.CENTER_HORIZONTAL : Gravity.CENTER_VERTICAL);
        t.setPadding(dp(narrow ? 4 : 8), dp(narrow ? 7 : 8), dp(narrow ? 4 : 8), dp(narrow ? 6 : 8));
        final int bg;
        final int fg;
        if (Ver.SEVENTEEN) {
            bg = on ? GameArt.mix(mC.cardHigh, mC.tertiary, 0.18f) : mC.cardHigh;
            fg = mC.onSurface;
        } else {
            bg = on ? mC.secondaryContainer : mC.cardHigh;
            fg = on ? mC.onSecondaryContainer : mC.onSurface;
        }
        final float r = dp(Ver.SEVENTEEN ? 16 : 18);
        t.setBackground(ripple(shape(bg, r), r));
        final FrameLayout ic = new FrameLayout(mWin);
        final int size = narrow ? 32 : 34;
        if (on) {
            ic.setBackground(Ver.SEVENTEEN ? gradient(mC.primary, mC.tertiary, dp(12)) : oval(mC.primary));
        } else {
            ic.setBackground(Ver.SEVENTEEN ? shape(mC.card, dp(12)) : oval(mC.card));
        }
        ic.addView(icon(glyph, on ? mC.onPrimary : mC.onSurfaceVariant, 20),
                new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER));
        t.addView(ic, new LinearLayout.LayoutParams(dp(size), dp(size)));
        final LinearLayout col = new LinearLayout(mWin);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(narrow ? Gravity.CENTER_HORIZONTAL : Gravity.START);
        final TextView a = text(narrow ? 12 : 13, fg, 500);
        a.setText(title);
        a.setGravity(narrow ? Gravity.CENTER : Gravity.START);
        a.setMaxLines(2);
        if (!narrow) {
            a.setSingleLine(true);
            a.setEllipsize(TextUtils.TruncateAt.END);
        }
        col.addView(a);
        final TextView b = text(11, Ver.SEVENTEEN || !on ? mC.onSurfaceVariant : mC.onSecondaryContainer, 400);
        b.setText(value);
        b.setSingleLine(true);
        b.setEllipsize(TextUtils.TruncateAt.END);
        b.setGravity(narrow ? Gravity.CENTER : Gravity.START);
        col.addView(b);
        final LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(narrow ? ViewGroup.LayoutParams.MATCH_PARENT : 0,
                ViewGroup.LayoutParams.WRAP_CONTENT, narrow ? 0f : 1f);
        if (narrow) cp.topMargin = dp(4); else cp.setMarginStart(dp(10));
        t.addView(col, cp);
        t.setContentDescription(str(title) + ", " + value);
        t.setOnClickListener(v -> tap.run());
        return t;
    }

    private static GradientDrawable oval(int color) {
        final GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(color);
        return d;
    }
}
