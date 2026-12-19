/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.settings.exynos;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.hardware.display.DisplayManager;
import android.media.AudioAttributes;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.media.AudioPlaybackConfiguration;
import android.os.Handler;
import android.os.Looper;
import android.view.Display;
import android.widget.Toast;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Keeps Dolby in step with the phone: the output in use (speaker, headphones, Bluetooth,
 * USB), the screen rotation (the speaker tuning follows it), calls, and what is playing,
 * for "Switch profiles by app" and "Detect what's playing". Also re-opens the effect after
 * the audio server restarts (it comes back with new devices and new playback).
 */
final class DolbyWatch {

    /** Video apps that don't say "movie" in their audio. */
    private static final Set<String> VIDEO_APPS = new HashSet<>(Arrays.asList(
            "com.google.android.youtube", "com.google.android.youtube.tv",
            "app.revanced.android.youtube", "app.rvx.android.youtube", "com.netflix.mediaclient",
            "org.videolan.vlc", "com.mxtech.videoplayer.ad", "com.mxtech.videoplayer.pro",
            "is.xyz.mpv", "org.courville.nova", "org.xbmc.kodi", "com.plexapp.android",
            "org.jellyfin.mobile", "com.amazon.avod.thirdpartyclient", "com.disney.disneyplus",
            "in.startv.hotstar", "com.wbd.stream", "com.hbo.hbonow", "com.hulu.plus",
            "tv.twitch.android.app", "com.crunchyroll.crunchyroid", "com.bilibili.app.in",
            "tv.danmaku.bili", "com.apple.atve.androidtv.appletv", "com.google.android.videos",
            "com.zhiliaoapp.musically", "com.ss.android.ugc.trill"));

    /** Waits this long after playback stops before going back (gaps between songs). */
    private static final long RELEASE_MS = 2500;

    private static DolbyWatch sInstance;

    private final Context mContext;
    private final DolbyEngine mEngine;
    private final AudioManager mAudio;
    private final PackageManager mPm;
    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private Method mClientUid, mIsActive;
    private boolean mWatchServer;

    static synchronized void start(Context c) {
        if (sInstance != null) return;
        sInstance = new DolbyWatch(c.getApplicationContext());
        sInstance.begin();
    }

    static void refreshPlayback() {
        final DolbyWatch w = sInstance;
        if (w == null) return;
        w.mHandler.removeCallbacks(w.mRelease);
        if (w.mEngine.masterEnabled()) {
            w.mEngine.refreshOutput();
            w.evaluate(w.mAudio.getActivePlaybackConfigurations());
        }
    }

    static SharedPreferences apps(Context c) {
        return c.getSharedPreferences("dolby_apps", Context.MODE_PRIVATE);
    }

    private DolbyWatch(Context c) {
        mContext = c;
        mEngine = DolbyEngine.get(c);
        mAudio = c.getSystemService(AudioManager.class);
        mPm = c.getPackageManager();
        try {
            mClientUid = AudioPlaybackConfiguration.class.getMethod("getClientUid");
            mIsActive = AudioPlaybackConfiguration.class.getMethod("isActive");
        } catch (ReflectiveOperationException ignored) {
        }
    }

    private void begin() {
        try {
            mAudio.setAudioServerStateCallback(mContext.getMainExecutor(),
                    new AudioManager.AudioServerStateCallback() {
                        @Override public void onAudioServerDown() { mEngine.onServerDown(); }
                        @Override public void onAudioServerUp() { mEngine.onServerUp(); }
                    });
            mWatchServer = true;
        } catch (RuntimeException e) {
            android.util.Log.w("ExynosDolby", "Using binder death checks", e);
        }
        mEngine.syncMaster();
        mAudio.registerAudioDeviceCallback(new AudioDeviceCallback() {
            @Override
            public void onAudioDevicesAdded(AudioDeviceInfo[] added) {
                mEngine.onOutputChanged();
            }

            @Override
            public void onAudioDevicesRemoved(AudioDeviceInfo[] removed) {
                mEngine.onOutputChanged();
            }
        }, mHandler);
        mAudio.registerAudioPlaybackCallback(new AudioManager.AudioPlaybackCallback() {
            @Override
            public void onPlaybackConfigChanged(List<AudioPlaybackConfiguration> configs) {
                if (!mEngine.masterEnabled()) return;
                if (!mWatchServer) mEngine.checkServer();
                mEngine.onOutputChanged();
                evaluate(configs);
            }
        }, mHandler);
        mAudio.addOnModeChangedListener(mContext.getMainExecutor(),
                mode -> evaluate(mAudio.getActivePlaybackConfigurations()));
        final DisplayManager dm = mContext.getSystemService(DisplayManager.class);
        dm.registerDisplayListener(new DisplayManager.DisplayListener() {
            @Override
            public void onDisplayAdded(int id) {
            }

            @Override
            public void onDisplayRemoved(int id) {
            }

            @Override
            public void onDisplayChanged(int id) {
                if (id != Display.DEFAULT_DISPLAY) return;
                final Display d = dm.getDisplay(id);
                if (d != null) mEngine.setRotation(d.getRotation());
            }
        }, mHandler);
    }

    private boolean active(AudioPlaybackConfiguration c) {
        try {
            return mIsActive == null || (Boolean) mIsActive.invoke(c);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return true;
        }
    }

    private String packageOf(AudioPlaybackConfiguration c) {
        try {
            final int uid = (Integer) mClientUid.invoke(c);
            final String[] pk = mPm.getPackagesForUid(uid);
            return pk != null && pk.length > 0 ? pk[0] : null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /** Picks the profile for what's playing now, if any rule asks for one. */
    private void evaluate(List<AudioPlaybackConfiguration> configs) {
        if (!mEngine.masterEnabled()) return;
        final SharedPreferences g = mEngine.prefs();
        final boolean byApp = g.getBoolean(DolbyEngine.K_APP_SWITCH, true);
        final boolean hpOnly = g.getBoolean(DolbyEngine.K_APP_HP_ONLY, false);
        final boolean detect = g.getBoolean(DolbyEngine.K_AUTO, false);
        int want = -1;
        String reason = null;

        final int mode = mAudio.getMode();
        if (detect && (mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION)) {
            want = DolbyEngine.PROFILE_VOICE;
            reason = "call";
        } else if (configs != null) {
            for (AudioPlaybackConfiguration c : configs) {
                if (!active(c)) continue;
                final AudioAttributes a = c.getAudioAttributes();
                final int usage = a.getUsage();
                if (usage != AudioAttributes.USAGE_MEDIA && usage != AudioAttributes.USAGE_GAME
                        && usage != AudioAttributes.USAGE_UNKNOWN) continue;
                final String pkg = packageOf(c);
                if (byApp && pkg != null && (!hpOnly || !mEngine.onSpeaker())) {
                    final int p = apps(mContext).getInt(pkg, -1);
                    if (p >= 0) {
                        want = p;
                        reason = pkg;
                        break;
                    }
                }
                if (detect && want < 0) {
                    want = detect(usage, a.getContentType(), pkg);
                    reason = "detect";
                }
            }
        }
        if (want >= 0) {
            mHandler.removeCallbacks(mRelease);
            apply(want, reason);
        } else if (mEngine.overrideReason() != null) {
            mHandler.removeCallbacks(mRelease);
            mHandler.postDelayed(mRelease, RELEASE_MS);
        }
    }

    private final Runnable mRelease = () -> apply(-1, null);

    private void apply(int profile, String reason) {
        if (!mEngine.masterEnabled()) return;
        final int before = mEngine.profile();
        mEngine.setOverride(profile, reason);
        final int after = mEngine.profile();
        if (after != before && mEngine.prefs().getBoolean(DolbyEngine.K_TOASTS, false)) {
            Toast.makeText(mContext, mContext.getString(R.string.dolby_toast_profile,
                    mContext.getString(DolbyText.profileName(after))), Toast.LENGTH_SHORT).show();
        }
    }

    /** Game, Movie, Voice or Music from how the app labels its sound. */
    private int detect(int usage, int content, String pkg) {
        ApplicationInfo ai = null;
        if (pkg != null) {
            try {
                ai = mPm.getApplicationInfo(pkg, 0);
            } catch (PackageManager.NameNotFoundException ignored) {
            }
        }
        final boolean game = usage == AudioAttributes.USAGE_GAME || (ai != null
                && (ai.category == ApplicationInfo.CATEGORY_GAME
                        || (ai.flags & ApplicationInfo.FLAG_IS_GAME) != 0));
        if (game) return DolbyEngine.PROFILE_GAME;
        if (content == AudioAttributes.CONTENT_TYPE_MOVIE
                || (ai != null && ai.category == ApplicationInfo.CATEGORY_VIDEO)
                || (pkg != null && VIDEO_APPS.contains(pkg))) {
            return DolbyEngine.PROFILE_MOVIE;
        }
        if (content == AudioAttributes.CONTENT_TYPE_SPEECH) return DolbyEngine.PROFILE_VOICE;
        return DolbyEngine.PROFILE_MUSIC;
    }
}
