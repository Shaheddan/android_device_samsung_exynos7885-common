/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.settings.exynos;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.KeyguardManager;
import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.hardware.input.InputManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.ServiceManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.telecom.TelecomManager;
import android.telephony.TelephonyManager;
import android.util.Log;
import android.view.InputDevice;
import android.view.InputEvent;
import android.view.KeyCharacterMap;
import android.view.KeyEvent;

import java.lang.reflect.Method;
import java.util.List;

/**
 * Game Mode at work: follows which app is in front (a task stack listener in this persistent
 * process) and, while Game Mode is on and a game from the list is open, applies the
 * "While you play" settings and shows the sidebar and the meter. Leaving the game puts
 * everything back.
 *
 * What it changed is written down before changing it, so if this process dies in a game the
 * next start still puts the phone back (pop-ups, Do not disturb, auto-brightness and the
 * screen colours are settings that outlive the process; the status bar lock does not).
 */
final class GameWatch {

    private static final String TAG = "ExynosGame";
    private static final String SAVED = "game_mode_saved";
    private static final String K_HEADS_UP = "heads_up", K_FILTER = "filter", K_BRIGHT = "brightness_mode",
            K_SCREEN = "screen_mode";
    private static final String HEADS_UP = "heads_up_notifications_enabled";
    /** android.hardware.power.Mode.GAME */
    private static final int MODE_GAME = 15;
    /** StatusBarManager.DISABLE_EXPAND (View.STATUS_BAR_DISABLE_EXPAND) */
    private static final int DISABLE_EXPAND = 0x00010000;
    /** SystemUI's screen recorder, started the way its own Screen record tile starts it. */
    private static final ComponentName RECORDER = new ComponentName("com.android.systemui",
            "com.android.systemui.screenrecord.RecordingService");

    private static GameWatch sWatch;

    private final Context mContext;
    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private final ActivityManager mAm;
    private boolean mActive, mScreenHidden, mExpandBlocked, mCallHeadsUp, mRecording;
    private String mPkg;
    private int mTask = -1;
    private GameOverlay mOverlay;
    private Object mStatusBar;

    static void start(Context c) {
        if (sWatch != null) return;
        try {
            sWatch = new GameWatch(c.getApplicationContext());
            sWatch.init();
        } catch (Throwable t) {
            // Never take the rest of the app down: Game Mode's page still works without it.
            Log.e(TAG, "Can't follow the app in front, Game Mode only changes the boost", t);
        }
    }

    static GameWatch get() {
        return sWatch;
    }

    /** A Game Mode setting changed: a running game session applies it at once. */
    static void settingsChanged() {
        final GameWatch w = sWatch;
        if (w != null) w.mHandler.post(w::onSettings);
    }

    /** Shows the sidebar and the meter over the current screen, for "See it in a game". */
    static void preview() {
        final GameWatch w = sWatch;
        if (w != null) w.mHandler.post(w::showPreview);
    }

    private GameWatch(Context c) {
        mContext = c;
        mAm = c.getSystemService(ActivityManager.class);
    }

    private void init() throws ReflectiveOperationException {
        restore();
        final Object atm = Class.forName("android.app.ActivityTaskManager").getMethod("getService").invoke(null);
        Method register = null;
        for (Method m : atm.getClass().getMethods()) {
            if (m.getName().equals("registerTaskStackListener")) register = m;
        }
        if (register == null) throw new NoSuchMethodException("registerTaskStackListener");
        register.invoke(atm, new android.app.TaskStackListener() {
            @Override
            public void onTaskStackChanged() {
                // binder thread; several come in a row while an app opens
                mHandler.removeCallbacks(mCheck);
                mHandler.postDelayed(mCheck, 200);
            }
        });
        mHandler.post(mCheck);
    }

    private final Runnable mCheck = this::check;

    private void check() {
        String pkg = null;
        int task = -1;
        try {
            final List<ActivityManager.RunningTaskInfo> tasks = mAm.getRunningTasks(1);
            if (!tasks.isEmpty()) {
                final ActivityManager.RunningTaskInfo i = tasks.get(0);
                // the task's first activity: a game's own pop-ups (permissions, sign-in) keep it
                final ComponentName base = i.baseActivity != null ? i.baseActivity : i.topActivity;
                if (base != null) pkg = base.getPackageName();
                task = i.taskId;
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "Can't read the app in front", e);
            return;
        }
        final boolean game = pkg != null && !pkg.equals(mContext.getPackageName())
                && GameMode.isGame(mContext, pkg);
        if (game) {
            if (!mActive) {
                if (PerfProfiles.gaming()) begin(pkg, task);
            } else if (task != mTask || !pkg.equals(mPkg)) {
                mPkg = pkg;
                mTask = task;
                if (mOverlay != null) mOverlay.setTask(task);
            }
        } else if (mActive) {
            end();
        } else if (mOverlay != null && (!mOverlay.isPreview() || !mContext.getPackageName().equals(pkg))) {
            // a preview only lasts while Game Mode's page is in front
            removeOverlay();
        }
    }

    // ---- a game session ---------------------------------------------------------------

    private void begin(String pkg, int task) {
        Log.i(TAG, "Game Mode for " + pkg);
        mActive = true;
        mPkg = pkg;
        mTask = task;
        apply();
        final IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_SCREEN_ON);
        f.addAction(Intent.ACTION_USER_PRESENT);
        f.addAction(TelephonyManager.ACTION_PHONE_STATE_CHANGED);
        mContext.registerReceiver(mReceiver, f, Context.RECEIVER_EXPORTED);
        removeOverlay();
        mOverlay = new GameOverlay(mContext, this, false);
        mOverlay.show(task);
    }

    private void end() {
        Log.i(TAG, "Game Mode off for " + mPkg);
        mActive = false;
        mPkg = null;
        mTask = -1;
        try {
            mContext.unregisterReceiver(mReceiver);
        } catch (IllegalArgumentException e) {
            // not registered
        }
        removeOverlay();
        endCallHeadsUp();
        restore();
    }

    private void removeOverlay() {
        if (mOverlay != null) mOverlay.remove();
        mOverlay = null;
    }

    private void showPreview() {
        if (mActive) return;
        removeOverlay();
        // the meter counts the frames of the page it is shown over
        int task = -1;
        try {
            final List<ActivityManager.RunningTaskInfo> t = mAm.getRunningTasks(1);
            if (!t.isEmpty()) task = t.get(0).taskId;
        } catch (RuntimeException e) {
            // no frame rate then
        }
        mOverlay = new GameOverlay(mContext, this, true);
        mOverlay.show(task);
    }

    /** The preview's panel was closed. */
    void previewDone() {
        if (!mActive) removeOverlay();
    }

    boolean active() {
        return mActive;
    }

    int task() {
        return mTask;
    }

    private void onSettings() {
        if (!mActive) return;
        apply();
        if (mOverlay != null) mOverlay.refresh();
    }

    private final BroadcastReceiver mReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            final String a = intent.getAction();
            if (TelephonyManager.ACTION_PHONE_STATE_CHANGED.equals(a)) {
                if (TelephonyManager.EXTRA_STATE_RINGING.equals(intent.getStringExtra(TelephonyManager.EXTRA_STATE))) {
                    onRinging();
                } else {
                    endCallHeadsUp();
                }
                return;
            }
            // nothing over the lock screen
            final KeyguardManager km = context.getSystemService(KeyguardManager.class);
            final boolean hide = Intent.ACTION_SCREEN_OFF.equals(a)
                    || (Intent.ACTION_SCREEN_ON.equals(a) && km != null && km.isKeyguardLocked());
            if (hide != mScreenHidden) {
                mScreenHidden = hide;
                if (mOverlay != null) mOverlay.setHidden(hide);
            }
        }
    };

    // ---- what changes while a game is open -------------------------------------------

    private SharedPreferences saved() {
        return mContext.getSharedPreferences(SAVED, Context.MODE_PRIVATE);
    }

    /** Applies every "While you play" setting; safe to call again after a change. */
    private void apply() {
        final ContentResolver cr = mContext.getContentResolver();
        final SharedPreferences s = saved();
        final String notif = GameMode.notifications(mContext);

        // Minimal: no pop-ups over the game (they wait in the shade)
        if (GameMode.NOTIF_MINIMAL.equals(notif)) {
            if (!s.contains(K_HEADS_UP)) {
                s.edit().putInt(K_HEADS_UP, Settings.Global.getInt(cr, HEADS_UP, 1)).commit();
            }
            if (!mCallHeadsUp) Settings.Global.putInt(cr, HEADS_UP, 0);
        } else {
            restoreHeadsUp();
        }

        // Off: Do not disturb (priority only) for the game, unless it was on anyway
        final NotificationManager nm = mContext.getSystemService(NotificationManager.class);
        if (GameMode.NOTIF_OFF.equals(notif)) {
            if (!s.contains(K_FILTER) && nm.getCurrentInterruptionFilter()
                    == NotificationManager.INTERRUPTION_FILTER_ALL) {
                s.edit().putInt(K_FILTER, NotificationManager.INTERRUPTION_FILTER_ALL).commit();
                nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY);
            }
        } else {
            restoreFilter();
        }

        // Brightness lock: auto-brightness off, at the brightness the screen has now
        if (GameMode.get(mContext, GameMode.BRIGHTNESS)) {
            if (!s.contains(K_BRIGHT) && Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, 0)
                    == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC) {
                s.edit().putInt(K_BRIGHT, Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC).commit();
                final float now = brightness();
                Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE,
                        Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
                if (now >= 0f) setBrightness(now);
            }
        } else {
            restoreBrightness();
        }

        // Mistouch prevention: the notification shade can't be pulled down
        expandBlocked(GameMode.get(mContext, GameMode.MISTOUCH));

        // Game colour plus: the screen's Vivid mode while playing
        if (GameMode.get(mContext, GameMode.COLOUR)) {
            if (!s.contains(K_SCREEN) && ScreenColours.mode() != ScreenColours.VIVID) {
                s.edit().putInt(K_SCREEN, ScreenColours.mode()).commit();
                ScreenColours.set(ScreenColours.VIVID);
            }
        } else {
            restoreScreen();
        }
    }

    /** Puts back everything a game session changed. */
    private void restore() {
        restoreHeadsUp();
        restoreFilter();
        restoreBrightness();
        restoreScreen();
        expandBlocked(false);
    }

    private void restoreHeadsUp() {
        final SharedPreferences s = saved();
        if (!s.contains(K_HEADS_UP)) return;
        Settings.Global.putInt(mContext.getContentResolver(), HEADS_UP, s.getInt(K_HEADS_UP, 1));
        s.edit().remove(K_HEADS_UP).commit();
    }

    private void restoreFilter() {
        final SharedPreferences s = saved();
        if (!s.contains(K_FILTER)) return;
        final NotificationManager nm = mContext.getSystemService(NotificationManager.class);
        // only if it is still ours: someone may have changed Do not disturb since
        if (nm.getCurrentInterruptionFilter() == NotificationManager.INTERRUPTION_FILTER_PRIORITY) {
            nm.setInterruptionFilter(s.getInt(K_FILTER, NotificationManager.INTERRUPTION_FILTER_ALL));
        }
        s.edit().remove(K_FILTER).commit();
    }

    private void restoreBrightness() {
        final SharedPreferences s = saved();
        if (!s.contains(K_BRIGHT)) return;
        final ContentResolver cr = mContext.getContentResolver();
        if (Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, 0)
                == Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL) {
            Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, s.getInt(K_BRIGHT,
                    Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC));
        }
        s.edit().remove(K_BRIGHT).commit();
    }

    private void restoreScreen() {
        final SharedPreferences s = saved();
        if (!s.contains(K_SCREEN)) return;
        if (ScreenColours.mode() == ScreenColours.VIVID) ScreenColours.set(s.getInt(K_SCREEN, ScreenColours.DEFAULT));
        s.edit().remove(K_SCREEN).commit();
    }

    // DisplayManager.getBrightness / setBrightness are hidden; reflection keeps this file the
    // same on every branch. Without them the lock still works, the level may just jump once.
    private float brightness() {
        try {
            final Object dm = mContext.getSystemService(Context.DISPLAY_SERVICE);
            return (float) dm.getClass().getMethod("getBrightness", int.class).invoke(dm, 0);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return -1f;
        }
    }

    private void setBrightness(float v) {
        try {
            final Object dm = mContext.getSystemService(Context.DISPLAY_SERVICE);
            dm.getClass().getMethod("setBrightness", int.class, float.class).invoke(dm, 0, v);
        } catch (ReflectiveOperationException | RuntimeException e) {
            Log.w(TAG, "Can't keep the brightness", e);
        }
    }

    private void expandBlocked(boolean blocked) {
        if (blocked == mExpandBlocked) return;
        try {
            if (mStatusBar == null) mStatusBar = mContext.getSystemService(Context.STATUS_BAR_SERVICE);
            mStatusBar.getClass().getMethod("disable", int.class).invoke(mStatusBar, blocked ? DISABLE_EXPAND : 0);
            mExpandBlocked = blocked;
        } catch (ReflectiveOperationException | RuntimeException e) {
            Log.w(TAG, "Can't lock the notification shade", e);
        }
    }

    // ---- calls -------------------------------------------------------------------------

    private void onRinging() {
        if (!mActive) return;
        final TelecomManager tc = mContext.getSystemService(TelecomManager.class);
        try {
            switch (GameMode.calls(mContext)) {
                case GameMode.CALLS_REFUSE:
                    tc.endCall();
                    break;
                case GameMode.CALLS_FULL:
                    tc.showInCallScreen(false);
                    break;
                default:
                    // Pop-up: with pop-ups off for the game, let the call's pop-up through
                    if (saved().contains(K_HEADS_UP)) {
                        mCallHeadsUp = true;
                        Settings.Global.putInt(mContext.getContentResolver(), HEADS_UP, 1);
                    }
                    break;
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "Can't handle the call", e);
        }
    }

    private void endCallHeadsUp() {
        if (!mCallHeadsUp) return;
        mCallHeadsUp = false;
        if (mActive && saved().contains(K_HEADS_UP)) {
            Settings.Global.putInt(mContext.getContentResolver(), HEADS_UP, 0);
        }
    }

    // ---- from the sidebar --------------------------------------------------------------

    void setBoost(boolean on) {
        PerfProfiles.setGaming(on);
        reapplyBoost();
    }

    void setLevel(String level) {
        PerfProfiles.setGameLevel(level);
        reapplyBoost();
    }

    /**
     * The power HAL picks the gaming level when a game comes to the front. To make a change
     * from the sidebar count now, end the GAME mode and start it again once init has turned
     * the new level into its property.
     */
    private void reapplyBoost() {
        mHandler.removeCallbacks(mGameModeAgain);
        if (mActive) mHandler.postDelayed(mGameModeAgain, 300);
    }

    private final Runnable mGameModeAgain = () -> {
        if (!mActive) return;
        try {
            final IBinder b = ServiceManager.getService(Context.POWER_SERVICE);
            final Object pm = Class.forName("android.os.IPowerManager$Stub")
                    .getMethod("asInterface", IBinder.class).invoke(null, b);
            final Method set = pm.getClass().getMethod("setPowerMode", int.class, boolean.class);
            set.invoke(pm, MODE_GAME, false);
            set.invoke(pm, MODE_GAME, true);
        } catch (ReflectiveOperationException | RuntimeException e) {
            Log.w(TAG, "The new level applies when the game opens again", e);
        }
    };

    /** A screenshot of the game: the key Android takes one with (after the panel is gone). */
    void screenshot() {
        mHandler.postDelayed(() -> {
            try {
                final InputManager im = mContext.getSystemService(InputManager.class);
                final Method inject = InputManager.class.getMethod("injectInputEvent", InputEvent.class, int.class);
                final long now = SystemClock.uptimeMillis();
                for (int action : new int[] {KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP}) {
                    inject.invoke(im, new KeyEvent(now, now, action, KeyEvent.KEYCODE_SYSRQ, 0, 0,
                            KeyCharacterMap.VIRTUAL_KEYBOARD, 0, 0, InputDevice.SOURCE_KEYBOARD), 0);
                }
            } catch (ReflectiveOperationException | RuntimeException e) {
                Log.w(TAG, "Can't take a screenshot", e);
            }
        }, 450);
    }

    /** Whether SystemUI's screen recorder is running. */
    boolean recording() {
        try {
            for (ActivityManager.RunningServiceInfo s : mAm.getRunningServices(200)) {
                if (RECORDER.equals(s.service) && s.started) return true;
            }
            return false;
        } catch (RuntimeException e) {
            return mRecording;
        }
    }

    /** Starts (game sound, no touches shown) or stops SystemUI's screen recorder. */
    void record(boolean start) {
        try {
            final Intent i = new Intent(start ? "com.android.systemui.screenrecord.START"
                    : "com.android.systemui.screenrecord.STOP").setComponent(RECORDER);
            if (start) {
                i.putExtra("extra_resultCode", Activity.RESULT_OK)
                        .putExtra("extra_useAudio", 1 /* ScreenRecordingAudioSource.INTERNAL */)
                        .putExtra("extra_showTaps", false);
                mContext.startForegroundService(i);
            } else {
                mContext.startService(i);
            }
            mRecording = start;
        } catch (RuntimeException e) {
            Log.w(TAG, "Can't " + (start ? "start" : "stop") + " the screen recorder", e);
        }
    }
}
