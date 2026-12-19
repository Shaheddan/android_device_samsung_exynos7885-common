/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.settings.exynos;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.media.audiofx.LoudnessEnhancer;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Dolby Atmos: the saved settings and how they turn into what the Dolby engine is told.
 *
 * Every profile keeps its own settings. A setting nobody has touched yet starts from the
 * Dolby service's own tuning for that profile (read from the effect once, then kept), so
 * a fresh phone sounds exactly like the tuning file. The way the controls on the pages map
 * onto the engine (equalizer offsets for surround, virtualizer widths and angles, bass and
 * volume values) follows the Lunaris Dolby app the sound was tuned with.
 *
 * One instance lives in the ExynosParts process, which is persistent, so the effect and its
 * settings stay applied from boot on whether or not a page is open.
 */
final class DolbyEngine {

    private static final String TAG = "ExynosDolby";

    static final int PROFILE_SMART = 0, PROFILE_MOVIE = 1, PROFILE_MUSIC = 2,
            PROFILE_CUSTOM = 3, PROFILE_GAME = 8, PROFILE_VOICE = 9;
    /** In the order the page lists them. */
    static final int[] PROFILES = {PROFILE_SMART, PROFILE_MOVIE, PROFILE_MUSIC, PROFILE_GAME,
            PROFILE_VOICE, PROFILE_CUSTOM};

    static final int IEQ_OFF = 0, IEQ_DETAILED = 1, IEQ_BALANCED = 2, IEQ_WARM = 3;

    /** Display band picks out of the 20 engine bands, for 10 and 15 bands. */
    static final int[] BANDS_10 = {0, 1, 2, 4, 7, 9, 11, 13, 16, 19};
    static final int[] BANDS_15 = {0, 1, 2, 3, 4, 6, 7, 8, 9, 10, 11, 13, 14, 16, 19};

    static final int WIDEN_MIN = 4, WIDEN_MAX = 64;
    /** Volume boost, in tenths of a dB. */
    static final int BOOST_MAX = 60;

    private static final int PRIORITY = 100;
    private static final int GAIN_MIN = -150, GAIN_MAX = 150;
    private static final float BASS_MULT = 1.4f, MID_MULT = 1.3f, TREBLE_MULT = 1.5f;
    private static final float[][] BASS_CURVES = {
        {1f, 1f, .95f, .9f, .8f, .7f, .55f, .4f, .25f, .15f, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0},
        {1.2f, 1.15f, 1.05f, .9f, .7f, .55f, .4f, .25f, .1f, .05f, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0},
        {.9f, .95f, 1f, 1f, .9f, .75f, .6f, .45f, .3f, .2f, .1f, .05f, 0, 0, 0, 0, 0, 0, 0, 0},
    };

    // Global settings.
    static final String K_ENABLED = "enabled", K_PROFILE = "profile", K_BANDS = "bands",
            K_AUTO = "auto_profile", K_DEVICE_MEMORY = "device_memory", K_TOASTS = "toasts",
            K_APP_SWITCH = "app_switch", K_APP_HP_ONLY = "app_hp_only", K_BOOST = "volume_boost";
    // Per-profile settings.
    static final String P_EQ = "eq", P_EQ_NAME = "eq_name", P_GAINS = "gains", P_IEQ = "ieq",
            P_IEQ_AMOUNT = "ieq_amount", P_BASS = "bass", P_BASS_LEVEL = "bass_level",
            P_BASS_CURVE = "bass_curve", P_BASS_CUTOFF = "bass_cutoff", P_VBASS = "vbass",
            P_VBASS_LEVEL = "vbass_level", P_MID = "mid", P_MID_LEVEL = "mid_level",
            P_TREBLE = "treble", P_TREBLE_LEVEL = "treble_level", P_OPTIMIZER = "optimizer",
            P_LEVELER = "leveler", P_LEVELER_AMOUNT = "leveler_amount", P_VOLMAX = "volmax",
            P_MODELER = "modeler", P_HP_VIRT = "hp_virt", P_SPK_VIRT = "spk_virt",
            P_DECODER = "decoder", P_VIRT_STRENGTH = "virt_strength",
            P_SURROUND_BOOST = "surround_boost", P_FRONT = "front_angle",
            P_SURROUND = "surround_angle", P_HEIGHT = "height_angle", P_DIFFUSION = "diffusion",
            P_ROOM = "room", P_WIDEN = "widen", P_WIDEN_AMOUNT = "widen_amount",
            P_SPATIAL = "spatial", P_SPATIAL_AMOUNT = "spatial_amount",
            P_SPATIAL_ANGLE = "spatial_angle", P_HEIGHT_MODE = "height_mode",
            P_DIALOGUE = "dialogue", P_DIALOGUE_AMOUNT = "dialogue_amount",
            P_DUCKING = "ducking", P_REVERB = "reverb", P_REVERB_AMOUNT = "reverb_amount";

    private static DolbyEngine sInstance;

    private final Context mContext;
    private final AudioManager mAudio;
    private final SharedPreferences mPrefs;
    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private final List<Runnable> mListeners = new CopyOnWriteArrayList<>();
    private static final AudioAttributes MEDIA = new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();

    private DolbyEffect mFx;
    private LoudnessEnhancer mBoost;
    private int mRetry;
    private final Runnable mRetryStart = this::start;
    private boolean mServerDown;
    private int mLastHalProfile = -1;

    // Where the sound goes right now.
    private int mPort = DolbyEffect.PORT_SPEAKER;
    private boolean mOnSpeaker = true;
    private String mDeviceKey = "speaker";
    private String mDeviceName = "";
    private int mDeviceType = AudioDeviceInfo.TYPE_BUILTIN_SPEAKER;
    private int mRotation;

    // A profile picked for the app that's playing, or by what's playing; -1 = none.
    private int mOverride = -1;
    private String mOverrideReason;

    static synchronized DolbyEngine get(Context c) {
        if (sInstance == null) sInstance = new DolbyEngine(c.getApplicationContext());
        return sInstance;
    }

    private DolbyEngine(Context c) {
        mContext = c;
        mAudio = c.getSystemService(AudioManager.class);
        mPrefs = c.getSharedPreferences("dolby", Context.MODE_PRIVATE);
    }

    Context context() {
        return mContext;
    }

    // ---- listeners (pages) -----------------------------------------------------------

    void addListener(Runnable r) {
        mListeners.add(r);
    }

    void removeListener(Runnable r) {
        mListeners.remove(r);
    }

    void notifyChanged() {
        for (Runnable r : mListeners) mHandler.post(r);
        DolbyTile.requestUpdate(mContext);
    }

    // ---- the effect ------------------------------------------------------------------

    // This switch is global. The existing switch belongs to the output profile.
    private static final String MASTER = "built_in_engine";
    private static final String ACTIVE = "exynos.dolby.active";

    boolean masterEnabled() {
        return mPrefs.getBoolean(MASTER, true);
    }

    void setMasterEnabled(boolean on) {
        if (on == masterEnabled()) return;
        mPrefs.edit().putBoolean(MASTER, on).apply();
        syncMaster();
        notifyChanged();
    }

    void syncMaster() {
        final boolean on = masterEnabled();
        if (!on) {
            mOverride = -1;
            mOverrideReason = null;
            // Release every client before init stops the service. This does
            // not change the stored profile, per-device preference or boost.
            if (mFx != null && mFx.hasControl()) mFx.setOn(false, true);
            releaseEffects();
        }
        try {
            android.os.SystemProperties.set(ACTIVE, on ? "1" : "0");
        } catch (RuntimeException e) {
            Log.e(TAG, "Cannot signal Dolby service", e);
            android.widget.Toast.makeText(mContext, R.string.dolby_master_error,
                    android.widget.Toast.LENGTH_LONG).show();
            return;
        }
        if (on) {
            mHandler.removeCallbacks(mRetryStart);
            mHandler.postDelayed(mRetryStart, 500);
        }
    }

    // Keep the handle across playback changes. DMS may start later than AudioFlinger.
    void start() {
        mHandler.removeCallbacks(mRetryStart);
        if (!masterEnabled() || mServerDown) return;
        refreshOutput();
        if (openEffect()) applyAll();
        else retry();
    }

    private void retry() {
        if (!masterEnabled() || mServerDown || mRetry >= 8 || mHandler.hasCallbacks(mRetryStart)) return;
        mHandler.postDelayed(mRetryStart, 500L << Math.min(mRetry++, 4));
    }

    private boolean openEffect() {
        if (mFx != null) return true;
        try {
            mFx = new DolbyEffect(PRIORITY);
            mLastHalProfile = -1;
            mFx.raw().setControlStatusListener((effect, granted) -> {
                if (granted) mHandler.post(() -> {
                    if (mFx == null || mFx.raw() != effect) return;
                    mLastHalProfile = -1;
                    applyAll();
                });
            });
            Log.i(TAG, "Dolby effect opened");
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            Log.w(TAG, "Dolby effect not available yet: " + e);
            if (mFx != null) mFx.release();
            mFx = null;
            return false;
        }
    }

    private void releaseEffects() {
        mHandler.removeCallbacks(mRetryStart);
        mHandler.removeCallbacks(mApplyLater);
        mHandler.removeCallbacks(mOutputCheck);
        if (mFx != null) mFx.release();
        mFx = null;
        mLastHalProfile = -1;
        releaseBoost();
        mRetry = 0;
    }

    private void releaseBoost() {
        if (mBoost == null) return;
        try {
            mBoost.setEnabled(false);
        } catch (RuntimeException ignored) {
        }
        try {
            mBoost.release();
        } catch (RuntimeException ignored) {
        }
        mBoost = null;
    }

    void onServerDown() {
        mServerDown = true;
        releaseEffects();
    }

    void onServerUp() {
        mServerDown = false;
        start();
    }

    // Only needed on builds that deny the audio server state callback.
    void checkServer() {
        if (mFx != null && mFx.dead()) {
            releaseEffects();
            start();
        }
    }

    boolean available() {
        return mFx != null;
    }

    // ---- output device ---------------------------------------------------------------

    /** Reads where media plays now; true if that changed. */
    boolean refreshOutput() {
        AudioDeviceInfo dev = null;
        try {
            final List<AudioDeviceInfo> l = mAudio.getAudioDevicesForAttributes(MEDIA);
            if (l != null && !l.isEmpty()) dev = l.get(0);
        } catch (RuntimeException e) {
            Log.w(TAG, "can't read the media output", e);
        }
        final int type = dev == null ? AudioDeviceInfo.TYPE_BUILTIN_SPEAKER : dev.getType();
        final int port = portOf(type);
        String key;
        String name;
        if (port == DolbyEffect.PORT_SPEAKER) {
            key = "speaker";
            name = "";
        } else {
            final String addr = dev.getAddress() == null ? "" : dev.getAddress();
            final String prod = dev.getProductName() == null ? "" : dev.getProductName().toString();
            key = port + "_" + (addr.isEmpty() ? prod : addr).replaceAll("[^A-Za-z0-9]", "");
            name = prod;
        }
        final boolean changed = !key.equals(mDeviceKey) || port != mPort;
        mPort = port;
        mOnSpeaker = port == DolbyEffect.PORT_SPEAKER;
        mDeviceKey = key;
        mDeviceName = name;
        mDeviceType = type;
        return changed;
    }

    static int portOf(int type) {
        switch (type) {
            case AudioDeviceInfo.TYPE_BUILTIN_SPEAKER:
            case 24: // BUILTIN_SPEAKER_SAFE
                return DolbyEffect.PORT_SPEAKER;
            case AudioDeviceInfo.TYPE_BUILTIN_EARPIECE:
            case AudioDeviceInfo.TYPE_WIRED_HEADSET:
            case AudioDeviceInfo.TYPE_WIRED_HEADPHONES:
            case AudioDeviceInfo.TYPE_LINE_ANALOG:
            case AudioDeviceInfo.TYPE_LINE_DIGITAL:
            case AudioDeviceInfo.TYPE_AUX_LINE:
                return DolbyEffect.PORT_HEADPHONE;
            case AudioDeviceInfo.TYPE_BLUETOOTH_SCO:
            case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP:
            case AudioDeviceInfo.TYPE_HEARING_AID:
            case 26: // BLE_HEADSET
            case 27: // BLE_SPEAKER
            case 30: // BLE_BROADCAST
                return DolbyEffect.PORT_BLUETOOTH;
            case AudioDeviceInfo.TYPE_HDMI:
            case AudioDeviceInfo.TYPE_HDMI_ARC:
            case 29: // HDMI_EARC
                return DolbyEffect.PORT_HDMI;
            case AudioDeviceInfo.TYPE_USB_DEVICE:
            case AudioDeviceInfo.TYPE_USB_ACCESSORY:
            case AudioDeviceInfo.TYPE_USB_HEADSET:
                return DolbyEffect.PORT_USB;
            case 25: // REMOTE_SUBMIX
                return DolbyEffect.PORT_MIRACAST;
            default:
                return DolbyEffect.PORT_SPEAKER;
        }
    }

    /** Called when outputs come and go; re-applies once routing has settled. */
    void onOutputChanged() {
        if (!masterEnabled()) return;
        mHandler.removeCallbacks(mOutputCheck);
        mHandler.postDelayed(mOutputCheck, 350);
    }

    private final Runnable mOutputCheck = () -> {
        if (refreshOutput()) {
            applyAll();
            notifyChanged();
        }
    };

    boolean onSpeaker() {
        return mOnSpeaker;
    }

    int port() {
        return mPort;
    }

    int outputType() {
        return mDeviceType;
    }

    String outputName() {
        return mDeviceName;
    }

    String deviceKey() {
        return mDeviceKey;
    }

    void setRotation(int rotation) {
        int deg = rotation == 1 ? 90 : rotation == 2 ? 180 : rotation == 3 ? 270 : 0;
        if (deg == mRotation) return;
        mRotation = deg;
        if (mFx == null) return;
        if (mOnSpeaker) mFx.updateSpeakerTuning(profile(), deg);
        mFx.setRotation(deg);
    }

    // ---- settings storage ------------------------------------------------------------

    private boolean deviceMemory() {
        return mPrefs.getBoolean(K_DEVICE_MEMORY, false);
    }

    /** With "Remember for each device" on, the output's own copy of a setting. */
    private String dk(String key) {
        return deviceMemory() ? key + "@" + mDeviceKey : key;
    }

    SharedPreferences prefs() {
        return mPrefs;
    }

    private SharedPreferences pp(int profile) {
        if (!deviceMemory()) return mContext.getSharedPreferences("dolby_p" + profile, Context.MODE_PRIVATE);
        final SharedPreferences dev = mContext.getSharedPreferences(
                "dolby_p" + profile + "_" + mDeviceKey, Context.MODE_PRIVATE);
        if (!dev.getBoolean("_init", false)) {
            // A device seen for the first time starts from the settings in use before.
            final SharedPreferences.Editor e = dev.edit();
            for (java.util.Map.Entry<String, ?> en : mContext.getSharedPreferences(
                    "dolby_p" + profile, Context.MODE_PRIVATE).getAll().entrySet()) {
                final Object v = en.getValue();
                if (v instanceof Boolean) e.putBoolean(en.getKey(), (Boolean) v);
                else if (v instanceof Integer) e.putInt(en.getKey(), (Integer) v);
                else if (v instanceof String) e.putString(en.getKey(), (String) v);
            }
            e.putBoolean("_init", true).commit();
        }
        return dev;
    }

    boolean enabled() {
        return mPrefs.getBoolean(dk(K_ENABLED), mPrefs.getBoolean(K_ENABLED, true));
    }

    /** The profile chosen on the page (not one picked for an app). */
    int baseProfile() {
        return normalize(mPrefs.getInt(dk(K_PROFILE), mPrefs.getInt(K_PROFILE, PROFILE_SMART)));
    }

    /** The profile in use: an app's or detected profile while it plays, else the chosen one. */
    int profile() {
        return mOverride >= 0 ? mOverride : baseProfile();
    }

    String overrideReason() {
        return mOverride >= 0 ? mOverrideReason : null;
    }

    static int normalize(int p) {
        for (int x : PROFILES) if (x == p) return p;
        return PROFILE_SMART;
    }

    boolean flag(String key, boolean def) {
        return mPrefs.getBoolean(key, def);
    }

    void setFlag(String key, boolean on) {
        if (K_DEVICE_MEMORY.equals(key) && on && !deviceMemory()) {
            // Carry what's in use over to this device's own copy.
            final boolean en = enabled();
            final int p = baseProfile();
            mPrefs.edit().putBoolean(key, true).commit();
            mPrefs.edit().putBoolean(dk(K_ENABLED), en).putInt(dk(K_PROFILE), p).apply();
        } else {
            mPrefs.edit().putBoolean(key, on).apply();
        }
        if (K_DEVICE_MEMORY.equals(key)) applyAll();
        notifyChanged();
    }

    // ---- top level -------------------------------------------------------------------

    void setEnabled(boolean on) {
        if (!masterEnabled()) return;
        mPrefs.edit().putBoolean(dk(K_ENABLED), on).apply();
        applyAll();
        notifyChanged();
    }

    void setProfile(int profile) {
        mPrefs.edit().putInt(dk(K_PROFILE), normalize(profile)).apply();
        mOverride = -1;
        mOverrideReason = null;
        applyAll();
        notifyChanged();
    }

    /** An app's or detected profile while it plays; -1 goes back to the chosen one. */
    void setOverride(int profile, String reason) {
        if (!masterEnabled()) return;
        if (profile >= 0) profile = normalize(profile);
        if (profile == baseProfile()) profile = -1;
        if (profile == mOverride) return;
        mOverride = profile;
        mOverrideReason = profile >= 0 ? reason : null;
        applyAll();
        notifyChanged();
    }

    int boost() {
        return Math.max(0, Math.min(BOOST_MAX, mPrefs.getInt(K_BOOST, 0)));
    }

    void setBoost(int tenthsDb) {
        mPrefs.edit().putInt(K_BOOST, Math.max(0, Math.min(BOOST_MAX, tenthsDb))).apply();
        applyBoost();
        notifyChanged();
    }

    /** Puts every setting of the profile in use back to the tuning's defaults. */
    void resetProfile(int profile) {
        pp(profile).edit().clear().putBoolean("_init", true).commit();
        if (mFx != null) mFx.resetProfile(profile);
        applyAll();
        notifyChanged();
    }

    // ---- reading settings (pref, else the service's own value, else the tuning default) --

    private boolean dapBool(int p, String key, DolbyEffect.Dap dap, boolean def) {
        final SharedPreferences s = pp(p);
        if (s.contains(key)) return s.getBoolean(key, def);
        boolean v = def;
        if (mFx != null) {
            try {
                v = mFx.getDapInt(dap, p) == 1;
            } catch (Exception ignored) {
            }
        }
        s.edit().putBoolean(key, v).apply();
        return v;
    }

    private int dapInt(int p, String key, DolbyEffect.Dap dap, int def, int min, int max) {
        final SharedPreferences s = pp(p);
        if (s.contains(key)) return s.getInt(key, def);
        int v = def;
        if (mFx != null) {
            try {
                v = clamp(mFx.getDapInt(dap, p), min, max);
            } catch (Exception ignored) {
            }
        }
        s.edit().putInt(key, v).apply();
        return v;
    }

    boolean getBool(int p, String key) {
        switch (key) {
            case P_BASS: {
                final SharedPreferences s = pp(p);
                if (!s.contains(key) && s.getInt(P_BASS_LEVEL, 0) > 0) return true;
                return dapBool(p, key, DolbyEffect.Dap.BASS_ENHANCER_ENABLE,
                        (p == 0 || p == 1 || p == 9) && mOnSpeaker);
            }
            case P_LEVELER:
                return dapBool(p, key, DolbyEffect.Dap.VOLUME_LEVELER_ENABLE, levelerDefault(p));
            case P_HP_VIRT:
                return dapBool(p, key, DolbyEffect.Dap.HEADPHONE_VIRTUALIZER, p == 0 || p == 1 || p == 8);
            case P_SPK_VIRT:
                return dapBool(p, key, DolbyEffect.Dap.SPEAKER_VIRTUALIZER, p == 1);
            case P_DIALOGUE:
                return dapBool(p, key, DolbyEffect.Dap.DIALOGUE_ENHANCER_ENABLE, dialogueDefault(p));
            case P_REVERB:
                return dapBool(p, key, DolbyEffect.Dap.REVERB_SUPPRESSION_ENABLE, false);
            case P_MID:
                return pp(p).getBoolean(key, pp(p).getInt(P_MID_LEVEL, 0) > 0);
            case P_TREBLE:
                return pp(p).getBoolean(key, pp(p).getInt(P_TREBLE_LEVEL, 0) > 0);
            case P_DECODER:
                return pp(p).getBoolean(key, true);
            case P_EQ:
                return pp(p).getBoolean(key, true);
            default: // vbass, optimizer, modeler, widen, spatial
                return pp(p).getBoolean(key, false);
        }
    }

    int getInt(int p, String key) {
        final SharedPreferences s = pp(p);
        switch (key) {
            case P_IEQ:
                return dapInt(p, key, DolbyEffect.Dap.IEQ_PRESET, ieqDefault(p), 0, 3);
            case P_IEQ_AMOUNT:
                return dapInt(p, key, DolbyEffect.Dap.IEQ_AMOUNT, ieqAmountDefault(p), 1, 16);
            case P_LEVELER_AMOUNT:
                return dapInt(p, key, DolbyEffect.Dap.VOLUME_LEVELER_AMOUNT, 2, 0, 10);
            case P_DIALOGUE_AMOUNT:
                return dapInt(p, key, DolbyEffect.Dap.DIALOGUE_ENHANCER_AMOUNT, dialogueAmountDefault(p), 0, 16);
            case P_DUCKING:
                return dapInt(p, key, DolbyEffect.Dap.DIALOGUE_ENHANCER_DUCKING, 0, 0, 16);
            case P_REVERB_AMOUNT:
                return dapInt(p, key, DolbyEffect.Dap.REVERB_SUPPRESSION_AMOUNT,
                        (p == 8 || p == 9) ? 1 : 9, 0, 9);
            case P_WIDEN_AMOUNT: {
                if (s.contains(key)) return clamp(s.getInt(key, 32), WIDEN_MIN, WIDEN_MAX);
                // The service's value only counts when it is a real stage width.
                int v = 32;
                if (mFx != null) {
                    try {
                        final int raw = mFx.getDapInt(DolbyEffect.Dap.STEREO_WIDENING_AMOUNT, p);
                        if (raw >= WIDEN_MIN && raw <= WIDEN_MAX) v = raw;
                    } catch (Exception ignored) {
                    }
                }
                s.edit().putInt(key, v).apply();
                return v;
            }
            case P_BASS_LEVEL:
            case P_MID_LEVEL:
            case P_TREBLE_LEVEL:
            case P_BASS_CURVE:
            case P_VOLMAX:
                return clamp(s.getInt(key, 0), 0, key.equals(P_BASS_CURVE) ? 2 : 100);
            case P_BASS_CUTOFF:
                return clamp(s.getInt(key, 200), 40, 250);
            case P_VBASS_LEVEL:
                return clamp(s.getInt(key, 65), 0, 100);
            case P_VIRT_STRENGTH:
                return clamp(s.getInt(key, 60), 0, 100);
            case P_SURROUND_BOOST:
                return clamp(s.getInt(key, clamp((surroundBoostRaw(p) * 100 + 48) / 96, 0, 100)), 0, 100);
            case P_FRONT:
            case P_SURROUND:
            case P_HEIGHT:
                return clamp(s.getInt(key, 10), 5, 30);
            case P_DIFFUSION:
                return clamp(s.getInt(key, 50), 0, 100);
            case P_ROOM:
                return clamp(s.getInt(key, 35), 0, 100);
            case P_SPATIAL_AMOUNT:
                return clamp(s.getInt(key, 70), 0, 100);
            case P_SPATIAL_ANGLE:
                return clamp(s.getInt(key, 45), 15, 90);
            case P_HEIGHT_MODE:
                return clamp(s.getInt(key, 1), 0, 2);
            default:
                return s.getInt(key, 0);
        }
    }

    void setBool(String key, boolean v) {
        final int p = profile();
        pp(p).edit().putBoolean(key, v).apply();
        changed(key);
    }

    void setInt(String key, int v) {
        final int p = profile();
        pp(p).edit().putInt(key, v).apply();
        changed(key);
    }

    /**
     * Re-applies after a change; drags arrive often, so they are bunched up a little. The
     * page that made the change already shows it, so pages aren't told (a rebuild would
     * take the slider away from under the finger).
     */
    private void changed(String key) {
        mHandler.removeCallbacks(mApplyLater);
        mHandler.postDelayed(mApplyLater, 40);
    }

    private final Runnable mApplyLater = this::applyAll;

    // ---- Dolby tuning defaults per profile (speaker / headphones) --------------------

    private boolean levelerDefault(int p) {
        if (p == 0 || p == 1) return true;
        if (p == 2) return mOnSpeaker;
        return p == 9;
    }

    private boolean dialogueDefault(int p) {
        if (p == 0) return mOnSpeaker;
        return p == 1 || p == 8 || p == 9;
    }

    private int dialogueAmountDefault(int p) {
        switch (p) {
            case 0: return mOnSpeaker ? 7 : 4;
            case 1: return mOnSpeaker ? 7 : 8;
            case 8: return mOnSpeaker ? 7 : 9;
            case 9: return mOnSpeaker ? 8 : 9;
            default: return 6;
        }
    }

    private int ieqDefault(int p) {
        if (p == 0) return mOnSpeaker ? 0 : 2;
        return (p == 9 && mOnSpeaker) ? 1 : 0;
    }

    private int ieqAmountDefault(int p) {
        switch (p) {
            case 0: return mOnSpeaker ? 6 : 4;
            case 1: return mOnSpeaker ? 16 : 4;
            case 2: return mOnSpeaker ? 6 : 3;
            case 8: return mOnSpeaker ? 6 : 8;
            case 9: return mOnSpeaker ? 11 : 8;
            default: return 6;
        }
    }

    private int surroundBoostRaw(int p) {
        switch (p) {
            case 0: return mOnSpeaker ? 0 : 16;
            case 1: return mOnSpeaker ? 63 : 48;
            case 8: return mOnSpeaker ? 0 : 16;
            case 9: return mOnSpeaker ? 32 : 64;
            default: return 0;
        }
    }

    private int volmaxRaw(int p) {
        switch (p) {
            case 0: return mOnSpeaker ? 58 : 81;
            case 1: return mOnSpeaker ? 55 : 43;
            case 2: return mOnSpeaker ? 56 : 49;
            case 3: return mOnSpeaker ? 64 : 49;
            case 8: return mOnSpeaker ? 52 : 49;
            case 9: return mOnSpeaker ? 53 : 27;
            default: return mOnSpeaker ? 58 : 49;
        }
    }

    private static int hvrcWidthDefault(int p) {
        return (p == 0 || p == 8) ? 35 : 103;
    }

    private int startBandDefault(int p) {
        return (p == 1 && mOnSpeaker) ? 13 : 0;
    }

    // ---- equalizer -------------------------------------------------------------------

    int bandCount() {
        final int n = mPrefs.getInt(K_BANDS, 10);
        return n == 15 || n == 20 ? n : 10;
    }

    void setBandCount(int n) {
        mPrefs.edit().putInt(K_BANDS, n).apply();
        notifyChanged();
    }

    static int[] bandIndex(int n) {
        if (n == 10) return BANDS_10;
        if (n == 15) return BANDS_15;
        final int[] all = new int[20];
        for (int i = 0; i < 20; i++) all[i] = i;
        return all;
    }

    /** The user's 20 equalizer gains (tenths of a dB). */
    int[] gains(int p) {
        return parse(pp(p).getString(P_GAINS, null));
    }

    /** Gains as shown for n bands. */
    int[] shownGains(int p, int n) {
        final int[] g = gains(p);
        final int[] idx = bandIndex(n);
        final int[] out = new int[idx.length];
        for (int i = 0; i < idx.length; i++) out[i] = g[idx[i]];
        return out;
    }

    /**
     * Sets the gains from n shown bands; the engine bands in between are filled along a
     * straight line on the log-frequency scale so the curve stays smooth.
     */
    void setShownGains(int[] shown, String name) {
        final int n = shown.length;
        final int[] idx = bandIndex(n);
        final int[] g = new int[20];
        for (int i = 0; i < 20; i++) {
            int lo = 0;
            while (lo + 1 < n && idx[lo + 1] <= i) lo++;
            if (idx[lo] == i || lo + 1 >= n) {
                g[i] = shown[lo];
            } else {
                final double f = Math.log(DolbyEffect.GEQ_FREQ[i]), a = Math.log(DolbyEffect.GEQ_FREQ[idx[lo]]),
                        b = Math.log(DolbyEffect.GEQ_FREQ[idx[lo + 1]]);
                g[i] = (int) Math.round(shown[lo] + (shown[lo + 1] - shown[lo]) * (f - a) / (b - a));
            }
        }
        setGains(g, name);
    }

    void setGains(int[] g20, String name) {
        final int p = profile();
        final SharedPreferences.Editor e = pp(p).edit().putString(P_GAINS, join(g20));
        if (name != null) e.putString(P_EQ_NAME, name);
        e.apply();
        changed(P_GAINS);
    }

    String eqName(int p) {
        return pp(p).getString(P_EQ_NAME, null);
    }

    /** Headphone correction for the output in use (20 gains), or null. */
    int[] correction() {
        if (mOnSpeaker) return null;
        final String s = mPrefs.getString("autoeq_gains@" + mDeviceKey, null);
        return s == null ? null : parse(s);
    }

    String correctionName() {
        return mOnSpeaker ? null : mPrefs.getString("autoeq_name@" + mDeviceKey, null);
    }

    void setCorrection(String name, int[] g20) {
        final SharedPreferences.Editor e = mPrefs.edit();
        if (g20 == null) {
            e.remove("autoeq_gains@" + mDeviceKey).remove("autoeq_name@" + mDeviceKey);
        } else {
            e.putString("autoeq_gains@" + mDeviceKey, join(g20)).putString("autoeq_name@" + mDeviceKey, name);
        }
        e.apply();
        changed("autoeq");
    }

    /** User EQ + headphone correction + bass/mid/treble enhancers. */
    private int[] rawGains(int p) {
        final int[] g = getBool(p, P_EQ) ? gains(p) : new int[20];
        final int[] c = correction();
        if (c != null) for (int i = 0; i < 20; i++) g[i] = clamp(g[i] + c[i], GAIN_MIN, GAIN_MAX);
        final int bassLevel = getInt(p, P_BASS_LEVEL);
        if (getBool(p, P_BASS) && bassLevel > 0) {
            final float[] curve = BASS_CURVES[getInt(p, P_BASS_CURVE)];
            final int cutoff = getInt(p, P_BASS_CUTOFF);
            final float amount = bassLevel * BASS_MULT;
            final float shape = Math.max(.4f, Math.min(1.6f, cutoff / 150f));
            for (int i = 0; i < 20; i++) {
                final int f = DolbyEffect.GEQ_FREQ[i];
                float k = 1f;
                if (f > cutoff) k = Math.min(shape, 1.2f) * Math.max(.15f, Math.min(1f, (float) cutoff / f));
                g[i] = clamp(g[i] + (int) (curve[i] * amount * k), GAIN_MIN, GAIN_MAX);
            }
        }
        final int mid = getInt(p, P_MID_LEVEL);
        if (getBool(p, P_MID) && mid > 0) {
            for (int i = 5; i < 14; i++) g[i] = clamp(g[i] + (int) (mid * MID_MULT), GAIN_MIN, GAIN_MAX);
        }
        final int treble = getInt(p, P_TREBLE_LEVEL);
        if (getBool(p, P_TREBLE) && treble > 0) {
            for (int i = 14; i < 20; i++) g[i] = clamp(g[i] + (int) (treble * TREBLE_MULT), GAIN_MIN, GAIN_MAX);
        }
        return g;
    }

    /**
     * What the engine's equalizer gets: the raw gains plus the colouring the surround,
     * stereo widening, spatial audio and loudness controls add to the band levels.
     */
    int[] effectiveGains(int p) {
        final boolean on = enabled();
        final int[] g = on ? rawGains(p) : new int[20];
        if (on && getBool(p, P_VBASS)) {
            final int l = getInt(p, P_VBASS_LEVEL);
            final int[] add = {l * 40 / 100, l * 32 / 100, l * 20 / 100, l * 10 / 100};
            for (int i = 0; i < 4; i++) g[i] = clamp(g[i] + add[i], GAIN_MIN, GAIN_MAX);
        }
        final boolean virt = on && getBool(p, mOnSpeaker ? P_SPK_VIRT : P_HP_VIRT);
        if (virt) {
            final int st = getInt(p, P_VIRT_STRENGTH), sb = getInt(p, P_SURROUND_BOOST);
            final boolean dec = getBool(p, P_DECODER);
            final int fa = getInt(p, P_FRONT), sa = getInt(p, P_SURROUND), ha = getInt(p, P_HEIGHT);
            final int df = getInt(p, P_DIFFUSION), rm = getInt(p, P_ROOM);
            final int a = rm * 22 / 100 + sb * 16 / 100, b = rm * 28 / 100 + sb * 12 / 100;
            add(g, 0, 1, a / 2);
            add(g, 1, 3, a);
            add(g, 3, 4, b);
            add(g, 4, 5, b / 2);
            add(g, 4, 7, df * 26 / 100);
            add(g, 9, 11, -((df - 50) * 16 / 50));
            final int f = (fa - 5) * 30 / 25;
            add(g, 7, 9, f / 3);
            add(g, 10, 13, f);
            add(g, 11, 16, (sa - 5) * 32 / 25 + st * 24 / 100 + sb * 14 / 100 + (dec ? 12 : 0));
            final int h = (ha - 5) * 34 / 25;
            add(g, 15, 16, h / 2);
            add(g, 16, 20, h + st * 20 / 100 + sb * 20 / 100);
        }
        if (on && getBool(p, P_WIDEN)) {
            final int amt = getInt(p, P_WIDEN_AMOUNT);
            final int w = (amt - WIDEN_MIN) * 26 / Math.max(WIDEN_MAX - WIDEN_MIN, 1) + 4;
            add(g, 8, 10, w / 2);
            add(g, 10, 17, w);
            add(g, 17, 18, w / 2);
        }
        final int si = getInt(p, P_SPATIAL_AMOUNT);
        if (getBool(p, P_SPATIAL) && si > 0) {
            final int ang = getInt(p, P_SPATIAL_ANGLE) - 15, hm = getInt(p, P_HEIGHT_MODE);
            add(g, 0, 4, si * 16 / 100 + ang * 6 / 75);
            add(g, 6, 12, ang * 24 / 75 + 4 + si * 12 / 100);
            final int c = si * 20 / 100 + ang * 14 / 75;
            if (hm == 0) {
                add(g, 12, 16, c);
                add(g, 16, 20, c / 2);
            } else if (hm == 1) {
                add(g, 12, 17, c + 12);
                add(g, 17, 20, c + 8);
            } else {
                add(g, 12, 16, c + 18);
                add(g, 16, 20, c + 24);
            }
        }
        final int vm = getInt(p, P_VOLMAX);
        if (on && getBool(p, P_LEVELER) && vm > 0) add(g, 0, 20, vm * 16 / 100);
        if (on && getBool(p, P_OPTIMIZER)) {
            int mx = 0;
            for (int x : g) mx = Math.max(mx, x);
            if (mx > 110) {
                final float k = 110f / mx;
                for (int i = 0; i < 20; i++) if (g[i] > 0) g[i] = clamp((int) (g[i] * k), GAIN_MIN, GAIN_MAX);
            }
        }
        return g;
    }

    private static void add(int[] g, int from, int to, int v) {
        for (int i = from; i < to; i++) g[i] = clamp(g[i] + v, GAIN_MIN, GAIN_MAX);
    }

    // ---- applying --------------------------------------------------------------------

    private boolean spatialOn(int p) {
        return getBool(p, P_SPATIAL) && getInt(p, P_SPATIAL_AMOUNT) > 0;
    }

    private int[] tuningPorts() {
        final int[] base = {DolbyEffect.PORT_SPEAKER, DolbyEffect.PORT_HEADPHONE,
                DolbyEffect.PORT_BLUETOOTH, DolbyEffect.PORT_USB};
        for (int x : base) if (x == mPort) return base;
        final int[] all = Arrays.copyOf(base, 5);
        all[4] = mPort;
        return all;
    }

    /** Sends everything for the profile in use. */
    void applyAll() {
        mHandler.removeCallbacks(mApplyLater);
        if (!masterEnabled() || mFx == null) return;
        try {
            final int p = profile();
            final boolean on = enabled();
            if (mLastHalProfile != p) {
                if (!mFx.setProfile(p, true)) {
                    retry();
                    return;
                }
                mLastHalProfile = p;
            }
            syncTuning(p);
            applyProfileSettings(p);
            applyGains(p);
            if (!mFx.setOn(on || spatialOn(p), false)) {
                retry();
                return;
            }
            mHandler.removeCallbacks(mRetryStart);
            mRetry = 0;
            applyBoost();
        } catch (RuntimeException e) {
            Log.w(TAG, "applying Dolby settings failed", e);
            retry();
        }
    }

    private void syncTuning(int p) {
        if (mPort == DolbyEffect.PORT_SPEAKER || mOnSpeaker) mFx.updateSpeakerTuning(p, mRotation);
        mFx.setRotation(mRotation);
    }

    private void applyProfileSettings(int p) {
        final boolean on = enabled();
        final int ieq = on ? getInt(p, P_IEQ) : 0;
        mFx.setDap(DolbyEffect.Dap.IEQ_PRESET, ieq, p);
        mFx.setDapPort(DolbyEffect.Dap.IEQ_PRESET, new int[] {ieq}, DolbyEffect.PORT_SPEAKER, p);
        mFx.setDapPort(DolbyEffect.Dap.IEQ_PRESET, new int[] {ieq}, DolbyEffect.PORT_HEADPHONE, p);
        if (mPort != DolbyEffect.PORT_SPEAKER && mPort != DolbyEffect.PORT_HEADPHONE) {
            mFx.setDapPort(DolbyEffect.Dap.IEQ_PRESET, new int[] {ieq}, mPort, p);
        }
        mFx.setDap(DolbyEffect.Dap.IEQ_AMOUNT, getInt(p, P_IEQ_AMOUNT), p);
        syncVirtualizer(p);
        mFx.setDap(DolbyEffect.Dap.DIALOGUE_ENHANCER_ENABLE, on && getBool(p, P_DIALOGUE), p);
        mFx.setDap(DolbyEffect.Dap.DIALOGUE_ENHANCER_AMOUNT, getInt(p, P_DIALOGUE_AMOUNT), p);
        mFx.setDap(DolbyEffect.Dap.DIALOGUE_ENHANCER_DUCKING, getInt(p, P_DUCKING), p);
        mFx.setDap(DolbyEffect.Dap.BASS_ENHANCER_ENABLE, on && getBool(p, P_BASS), p);
        // On the speaker the tuning always wants the virtual bass part running.
        mFx.setDap(DolbyEffect.Dap.VIRTUAL_BASS_ENABLE, on && (getBool(p, P_VBASS) || mOnSpeaker), p);
        mFx.setDap(DolbyEffect.Dap.REVERB_SUPPRESSION_ENABLE, on && getBool(p, P_REVERB), p);
        mFx.setDap(DolbyEffect.Dap.REVERB_SUPPRESSION_AMOUNT, getInt(p, P_REVERB_AMOUNT), p);
        mFx.setDap(DolbyEffect.Dap.VOLUME_LEVELER_ENABLE, on && getBool(p, P_LEVELER), p);
        mFx.setDap(DolbyEffect.Dap.VOLUME_LEVELER_AMOUNT,
                clamp(getInt(p, P_LEVELER_AMOUNT) + (getBool(p, P_MODELER) ? 1 : 0), 0, 10), p);
    }

    private void syncVirtualizer(int p) {
        final boolean on = enabled();
        final boolean widen = on && getBool(p, P_WIDEN);
        final boolean spatial = spatialOn(p);
        final int hp = (on && getBool(p, P_HP_VIRT)) || widen || spatial ? 1 : 0;
        final int spk = (on && getBool(p, P_SPK_VIRT)) || widen || spatial ? 1 : 0;
        mFx.setDap(DolbyEffect.Dap.HEADPHONE_VIRTUALIZER, hp, p);
        mFx.setDap(DolbyEffect.Dap.SPEAKER_VIRTUALIZER, spk, p);
        final int width = effectiveWidening(p);
        mFx.setDap(DolbyEffect.Dap.STEREO_WIDENING_AMOUNT, width, p);
        for (int port : tuningPorts()) {
            mFx.setDapPort(DolbyEffect.Dap.HEADPHONE_VIRTUALIZER, new int[] {hp}, port, p);
            mFx.setDapPort(DolbyEffect.Dap.SPEAKER_VIRTUALIZER, new int[] {spk}, port, p);
            mFx.setDapPort(DolbyEffect.Dap.STEREO_WIDENING_AMOUNT, new int[] {width}, port, p);
        }
        mFx.setSpatialSound(spatial);
    }

    /** One stage width out of widening, the virtualizer and spatial audio together. */
    private int effectiveWidening(int p) {
        final boolean on = enabled();
        final boolean widen = on && getBool(p, P_WIDEN);
        final boolean virt = on && getBool(p, mOnSpeaker ? P_SPK_VIRT : P_HP_VIRT);
        final int si = getInt(p, P_SPATIAL_AMOUNT);
        final boolean spatial = getBool(p, P_SPATIAL) && si > 0;
        if (!widen && !virt && !spatial) return 32;
        int w = widen ? getInt(p, P_WIDEN_AMOUNT) : 0;
        int vw = 0, sw = 0;
        if (virt) {
            vw = clamp(getInt(p, P_VIRT_STRENGTH) * 14 / 100 + 8 + getInt(p, P_SURROUND_BOOST) * 8 / 100
                    + (getInt(p, P_FRONT) - 5) * 8 / 25 + (getInt(p, P_SURROUND) - 5) * 10 / 25
                    + (getInt(p, P_HEIGHT) - 5) * 4 / 25 + getInt(p, P_ROOM) * 4 / 100
                    + (100 - getInt(p, P_DIFFUSION)) * 4 / 100 + (getBool(p, P_DECODER) ? 6 : 0),
                    WIDEN_MIN, WIDEN_MAX);
        }
        if (spatial) {
            sw = clamp(si * 22 / 100 + 10 + (getInt(p, P_SPATIAL_ANGLE) - 15) * 20 / 75
                    + getInt(p, P_HEIGHT_MODE) * 5, WIDEN_MIN, WIDEN_MAX);
        }
        if (widen && (virt || spatial)) w += (vw + sw) / 4;
        else if (!widen) w = virt && spatial ? (vw + sw) / 2 + 8 : virt ? vw : sw;
        return clamp(w, WIDEN_MIN, WIDEN_MAX);
    }

    private void applyGains(int p) {
        final int[] g = effectiveGains(p);
        mFx.setDap(DolbyEffect.Dap.GRAPHIC_EQUALIZER_ENABLE, true, p);
        mFx.setDap(DolbyEffect.Dap.GEQ_BAND_GAINS, g, p);
        for (int port : tuningPorts()) {
            mFx.setDapPort(DolbyEffect.Dap.GRAPHIC_EQUALIZER_ENABLE, new int[] {1}, port, p);
            mFx.setDapPort(DolbyEffect.Dap.GEQ_BAND_GAINS, g, port, p);
        }
        syncEngine(p, g);
    }

    /**
     * The engine values behind the surround, spatial, bass and volume controls. The numbers
     * blend the virtualizer, stereo widening and spatial audio settings into the engine's
     * widths, angles and boosts the way the tuning was made with.
     */
    private void syncEngine(int p, int[] gains) {
        final boolean on = enabled();
        final boolean spk = mOnSpeaker;
        final boolean hpVirt = on && getBool(p, P_HP_VIRT);
        final boolean spkVirt = on && getBool(p, P_SPK_VIRT);
        final boolean virt = spk ? spkVirt : hpVirt;
        final int st = getInt(p, P_VIRT_STRENGTH), sb = getInt(p, P_SURROUND_BOOST);
        final boolean dec = getBool(p, P_DECODER);
        final int fa = getInt(p, P_FRONT), sa = getInt(p, P_SURROUND), ha = getInt(p, P_HEIGHT);
        final int df = getInt(p, P_DIFFUSION), rm = getInt(p, P_ROOM);
        final int si = getInt(p, P_SPATIAL_AMOUNT);
        final boolean spatial = getBool(p, P_SPATIAL) && si > 0;
        final int sang = getInt(p, P_SPATIAL_ANGLE), hfm = getInt(p, P_HEIGHT_MODE);
        final boolean widen = on && getBool(p, P_WIDEN);

        final int vssd = (widen || spatial || virt) ? clamp(effectiveWidening(p), 4, 64) : 4;
        final int hvrc = hvrcWidthDefault(p);
        final int virtW = clamp(st * 42 / 100 + 20 + sb * 20 / 100 + (fa - 5) * 24 / 25
                + (sa - 5) * 28 / 25 + (ha - 5) * 10 / 25 + rm * 12 / 100 + (100 - df) * 8 / 100
                + (dec ? 16 : 0), 10, 160);
        final int a15 = sang - 15;
        final int spW = clamp(hvrc + si * 52 / 100 + a15 * 32 / 75 + hfm * 12, 10, 160);
        final int wid = clamp(vssd * 160 / 64, 10, 160);
        int hpW;
        if (widen && virt && spatial) hpW = clamp((wid + virtW + spW) / 3, 10, 160);
        else if (widen && spatial) hpW = clamp((wid * 84 / 100 + spW) / 2, 10, 160);
        else if (widen && virt) hpW = clamp((wid + virtW) / 2, 10, 160);
        else if (widen) hpW = wid;
        else if (spatial && virt) hpW = clamp((virtW + spW) / 2, 10, 160);
        else if (spatial) hpW = spW;
        else if (virt) hpW = virtW;
        else hpW = hvrc;
        final int spkW = (widen || spatial || virt) ? clamp((vssd * 2 + hpW) / 3, 10, 160) : 35;
        final int hpMode = (hpVirt || widen || spatial) ? 2 : 0;
        final int spkMode = (spkVirt || widen || spatial) ? 2 : 0;

        int spBoost = si * 84 / 100 + a15 * 24 / 75 + hfm * 10;
        if (!spk) spBoost = spBoost * 84 / 100;
        final int vBoost = clamp(sb * 124 / 100 + st * 20 / 100 + (dec ? 16 : 0), 0, 160);
        final int surroundBoost;
        if (virt && spatial) surroundBoost = clamp(vBoost + spBoost, 0, 160);
        else if (virt) surroundBoost = vBoost;
        else if (spatial) surroundBoost = clamp(spBoost, 0, 160);
        else surroundBoost = on ? surroundBoostRaw(p) : 0;

        final int front, surround, diffuse, startBand;
        if (virt && spatial) {
            front = clamp(fa + (st - 50) * 4 / 100 + (sang - 45) * 6 / 45, 5, 30);
            surround = clamp(sa + (st - 50) * 4 / 100 + (sang - 45) * 8 / 45, 5, 30);
            diffuse = clamp((clamp((df * 70 + (100 - si) * 30) / 100, 0, 100) * 8 + 50) / 100, 0, 8);
        } else if (virt) {
            front = clamp(fa + (st - 50) * 4 / 100, 5, 30);
            surround = clamp(sa + (st - 50) * 4 / 100, 5, 30);
            diffuse = clamp((df * 8 + 50) / 100, 0, 8);
        } else if (spatial) {
            front = clamp(a15 * 25 / 75 + 5, 5, 30);
            surround = front;
            diffuse = clamp((clamp(100 - si * 85 / 100, 0, 100) * 8 + 50) / 100, 0, 8);
        } else {
            front = 10;
            surround = 10;
            diffuse = 0;
        }
        if (virt) startBand = (100 - st) * 13 / 100;
        else if (spatial) startBand = (100 - si) * 8 / 100;
        else startBand = startBandDefault(p);

        final int decoder = on ? ((!virt || dec) ? 1 : 0) : (spatial ? 1 : 0);
        final boolean smartDefault = on && p == PROFILE_SMART;
        final int steering = (!virt && (spatial || smartDefault)) ? 1 : 0;
        final int compressor = (spatial || smartDefault) ? 1 : 0;

        int lr;
        if (spatial && virt) {
            lr = clamp((si * 65 / 100 + 35) * a15 / 100 + 15 + (sa - 10) * 14 / 20 + (fa - 10) * 10 / 20
                    + (dec ? 10 : 0), 15, 90);
        } else if (spatial) {
            lr = clamp((si * 65 / 100 + 35) * a15 / 100 + 15, 15, 90);
        } else if (virt) {
            lr = clamp((fa + sa - 10) * 65 / 50 + 15 + (dec ? 12 : 0), 15, 90);
        } else {
            lr = 45;
        }
        int hbase = hfm == 1 ? clamp(si * 14 / 100 + 6, 5, 25) : hfm == 2 ? clamp(si * 20 / 100 + 10, 5, 30) : 5;
        final int height;
        if (virt && spatial) height = clamp((hbase + ha) / 2, 5, 30);
        else if (virt) height = clamp(ha, 5, 30);
        else if (spatial) height = hbase;
        else height = 10;
        final int heightFilter;
        if (spatial && virt) heightFilter = Math.max(hfm, ha >= 20 ? 2 : ha >= 12 ? 1 : 0);
        else if (spatial) heightFilter = hfm;
        else if (virt && ha >= 20) heightFilter = 2;
        else if (virt && ha >= 10) heightFilter = 1;
        else heightFilter = 0;

        int c2;
        if (virt && spatial) c2 = clamp(32568 - df * 5000 / 100 - si * 2000 / 100, 22000, 32568);
        else if (virt) c2 = clamp(32568 - df * 6500 / 100, 24000, 32568);
        else if (spatial) c2 = clamp(32568 - si * 3200 / 100, 26000, 32568);
        else c2 = 32568;
        final int v3 = st * 6800 / 100 + 5500 + sb * 5600 / 100 + (sa - 5) * 3400 / 25
                + (fa - 5) * 1800 / 25 + (dec ? 4200 : 0);
        final int s3 = si * 9600 / 100 + 7000 + a15 * 4800 / 75 + hfm * 2200;
        final int c3 = virt && spatial ? clamp((v3 + s3) / 2, 4000, 30000)
                : virt ? clamp(v3, 4000, 28000) : spatial ? clamp(s3, 4000, 28000) : 11164;
        final int v4 = rm * 14500 / 100 + 1200 + (ha - 5) * 2800 / 25 + df * 1500 / 100;
        final int s4 = si * 6500 / 100 + 2500 + hfm * 2400 + a15 * 1800 / 75;
        final int c4 = virt && spatial ? clamp((v4 + s4) / 2, 820, 22000)
                : virt ? clamp(v4, 820, 20000) : spatial ? clamp(s4, 820, 20000) : 5090;

        final boolean bass = on && getBool(p, P_BASS);
        final int bassLevel = getInt(p, P_BASS_LEVEL);
        final int bassBoost = bass ? (bassLevel > 0 ? clamp(bassLevel * 3, 32, 300) : 192) : 0;
        final boolean vb = on && getBool(p, P_VBASS);
        final int vbl = vb ? getInt(p, P_VBASS_LEVEL) : 0;
        final boolean leveler = on && getBool(p, P_LEVELER);
        final int volmax = getInt(p, P_VOLMAX);
        final boolean modeler = on && getBool(p, P_MODELER);
        final int volmaxOut;
        if (leveler && volmax > 0) {
            final int d = volmaxRaw(p);
            volmaxOut = clamp(d + (192 - d) * volmax / 100, 0, 192);
        } else {
            volmaxOut = leveler && modeler ? volmaxRaw(p) : 0;
        }
        final int calibration = leveler && volmax > 0 ? volmax * 96 / 100 : 0;
        final int optimizer = on && getBool(p, P_OPTIMIZER) ? 1 : 0;

        final List<int[]> v = new ArrayList<>(36);
        v.add(DolbyEffect.cpdp(DolbyEffect.GEQ_ENABLE, 1));
        v.add(DolbyEffect.cpdp(DolbyEffect.GEQ_BANDS, DolbyEffect.geqBands(gains)));
        v.add(DolbyEffect.cpdp(DolbyEffect.HP_VIRT_MODE, hpMode));
        v.add(DolbyEffect.cpdp(DolbyEffect.SPK_VIRT_MODE, spkMode));
        v.add(DolbyEffect.cpdp(DolbyEffect.SURROUND_BOOST, surroundBoost));
        v.add(DolbyEffect.cpdp(DolbyEffect.VIRT_FRONT_ANGLE, front));
        v.add(DolbyEffect.cpdp(DolbyEffect.VIRT_SURROUND_ANGLE, surround));
        v.add(DolbyEffect.cpdp(DolbyEffect.DIFFUSE_FRONT, diffuse));
        v.add(DolbyEffect.cpdp(DolbyEffect.VIRT_START_BAND, startBand));
        v.add(DolbyEffect.cpdp(DolbyEffect.STEERER_DIST, vssd));
        v.add(DolbyEffect.cpdp(DolbyEffect.HP_VIRT_CONFIG, hpW, c2, c3, c4, 0, 3, 3, 3));
        v.add(DolbyEffect.cpdp(DolbyEffect.SPK_VIRT_CONFIG, spkW, c2, c3, c4, 0, 3, 3, 3));
        v.add(DolbyEffect.cpdp(DolbyEffect.SURROUND_DECODER, decoder));
        v.add(DolbyEffect.cpdp(DolbyEffect.MI_STEERING, steering));
        v.add(DolbyEffect.cpdp(DolbyEffect.MI_ADAPTIVE_VIRT, steering));
        v.add(DolbyEffect.cpdp(DolbyEffect.MI_SURROUND_COMPRESSOR, compressor));
        v.add(DolbyEffect.cpdp(DolbyEffect.VIRT_LR_ANGLE, lr));
        v.add(DolbyEffect.cpdp(DolbyEffect.VIRT_HEIGHT_ANGLE, height));
        v.add(DolbyEffect.cpdp(DolbyEffect.HEIGHT_FILTER, heightFilter));
        v.add(DolbyEffect.cpdp(DolbyEffect.BASS_ENABLE, bass ? 1 : 0));
        v.add(DolbyEffect.cpdp(DolbyEffect.BASS_BOOST, bassBoost));
        v.add(DolbyEffect.cpdp(DolbyEffect.BASS_CUTOFF, getInt(p, P_BASS_CUTOFF)));
        v.add(DolbyEffect.cpdp(DolbyEffect.BASS_WIDTH, 16));
        v.add(DolbyEffect.cpdp(DolbyEffect.VB_MODE, vb ? 3 : 0));
        v.add(DolbyEffect.cpdp(DolbyEffect.VB_OVERALL_GAIN, vbl * 144 / 100));
        v.add(DolbyEffect.cpdp(DolbyEffect.VB_SLOPE_GAIN, 0));
        v.add(DolbyEffect.cpdp(DolbyEffect.VB_BLEND, vb ? vbl * 24 / 100 : 0));
        v.add(vb ? DolbyEffect.cpdp(DolbyEffect.VB_HARMONICS, vbl * 128 / 100, vbl * 48 / 100,
                vbl * 16 / 100, vbl * 64 / 100)
                : DolbyEffect.cpdp(DolbyEffect.VB_HARMONICS, -2080, 48, 48, 48));
        v.add(DolbyEffect.cpdp(DolbyEffect.VOLMAX_BOOST, volmaxOut));
        v.add(DolbyEffect.cpdp(DolbyEffect.CALIBRATION_BOOST, calibration));
        v.add(DolbyEffect.cpdp(DolbyEffect.VOLUME_MODELER, modeler ? 1 : 0));
        v.add(DolbyEffect.cpdp(DolbyEffect.AUDIO_OPTIMIZER, optimizer));
        v.add(DolbyEffect.cpdp(DolbyEffect.PROCESS_OPTIMIZER, optimizer));
        v.add(DolbyEffect.cpdp(DolbyEffect.REGULATOR, 1));
        v.add(DolbyEffect.cpdp(DolbyEffect.REGULATOR_SIBILANCE, optimizer));
        v.add(DolbyEffect.cpdp(DolbyEffect.REGULATOR_TIMBRE, 12));
        mFx.setCpdp(v, false);
    }

    /**
     * Volume boost: a loudness enhancer on the output mix, after Dolby. It works whether
     * Dolby is on or off and has its own limiter, so the boost doesn't clip.
     */
    private void applyBoost() {
        if (!masterEnabled() || mServerDown || mFx == null) return;
        final int b = boost();
        try {
            if (b <= 0) {
                if (mBoost != null) {
                    mBoost.setEnabled(false);
                    mBoost.release();
                    mBoost = null;
                }
                return;
            }
            if (mBoost == null) mBoost = new LoudnessEnhancer(0);
            mBoost.setTargetGain(b * 10);
            mBoost.setEnabled(true);
        } catch (RuntimeException e) {
            Log.w(TAG, "volume boost failed", e);
            releaseBoost();
        }
    }

    // ---- helpers ---------------------------------------------------------------------

    static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    static int[] parse(String s) {
        final int[] g = new int[20];
        if (s == null || s.isEmpty()) return g;
        final String[] parts = s.split(",");
        for (int i = 0; i < Math.min(20, parts.length); i++) {
            try {
                g[i] = clamp(Integer.parseInt(parts[i].trim()), GAIN_MIN, GAIN_MAX);
            } catch (NumberFormatException ignored) {
            }
        }
        return g;
    }

    static String join(int[] g) {
        final StringBuilder b = new StringBuilder();
        for (int i = 0; i < g.length; i++) {
            if (i > 0) b.append(',');
            b.append(g[i]);
        }
        return b.toString();
    }

    static String profileKey(int p) {
        return String.format(Locale.ROOT, "%d", p);
    }
}
