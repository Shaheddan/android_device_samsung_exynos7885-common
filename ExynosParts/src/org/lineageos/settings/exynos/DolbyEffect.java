/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.settings.exynos;

import android.media.audiofx.AudioEffect;
import android.util.Log;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * The Dolby Atmos (DAX3) effect on the global output mix, plus the spatial sound effect
 * that ships next to it. Everything the Dolby service understands goes through here as a
 * raw parameter block: the profile, per-profile settings ("DAP" parameters, also per output
 * port) and the processing values the engine takes directly ("CPDP", four-letter codes).
 *
 * The constructor and setParameter(int, byte[]) of AudioEffect are hidden, so they are
 * reached by reflection; that keeps this file building the same on every Android version.
 */
final class DolbyEffect {

    private static final String TAG = "ExynosDolby";

    /** TYPE_NULL (hidden): "any type", the effect is picked by its UUID. */
    private static final UUID TYPE_NULL = UUID.fromString("ec7178ec-e5e1-4432-a3f4-4657e6795210");
    static final UUID TYPE_DAP = UUID.fromString("9d4921da-8225-4f29-aefa-39537a04bcaa");
    private static final UUID TYPE_SST = UUID.fromString("80c18fc2-44f4-4ea0-875b-0002a5d5c51b");
    private static final UUID UUID_SST = UUID.fromString("01325f27-2882-44f7-bdec-e7ce4ea3a581");

    // Effect-level parameters.
    private static final int PARAM_ENABLE = 0;
    private static final int PARAM_TUNING_LIST = 1;
    private static final int PARAM_TUNING_LEN = 2;
    private static final int PARAM_TUNING_DEVICE = 4;
    private static final int PARAM_VALUES = 5;
    private static final int PARAM_PROFILE = 167772160;
    private static final int PARAM_SET_PROFILE = 16777216;
    private static final int PARAM_SET_PROFILE_PORT = 33554432;
    private static final int PARAM_GET_PROFILE = 16777221;
    private static final int PARAM_GET_PROFILE_PORT = 33554437;
    private static final int PARAM_RESET_PROFILE = 201326592;
    private static final int PARAM_ROTATION = 234881024;

    // Spatial sound (separate effect): bypass on/off and "closing now".
    private static final int SST_BYPASS = 1000;
    private static final int SST_CLOSING = 100;

    // Output ports the tuning knows.
    static final int PORT_SPEAKER = 0, PORT_HDMI = 1, PORT_MIRACAST = 2, PORT_HEADPHONE = 3,
            PORT_BLUETOOTH = 4, PORT_USB = 5;

    /** Per-profile settings: id and value count. */
    enum Dap {
        HEADPHONE_VIRTUALIZER(101), SPEAKER_VIRTUALIZER(102), VOLUME_LEVELER_ENABLE(103),
        IEQ_PRESET(104), DIALOGUE_ENHANCER_ENABLE(105), GRAPHIC_EQUALIZER_ENABLE(106),
        IEQ_AMOUNT(107), DIALOGUE_ENHANCER_AMOUNT(108), DIALOGUE_ENHANCER_DUCKING(109),
        GEQ_BAND_GAINS(110, 20), BASS_ENHANCER_ENABLE(111), VIRTUAL_BASS_ENABLE(112),
        STEREO_WIDENING_AMOUNT(113), REVERB_SUPPRESSION_ENABLE(114),
        REVERB_SUPPRESSION_AMOUNT(115), VOLUME_LEVELER_AMOUNT(116);

        final int id, length;

        Dap(int id) {
            this(id, 1);
        }

        Dap(int id, int length) {
            this.id = id;
            this.length = length;
        }
    }

    // Engine values, named by their four-letter codes.
    static final int GEQ_ENABLE = 1852794215, GEQ_BANDS = 1935828327;
    static final int VB_MODE = 7168630, VB_OVERALL_GAIN = 1735352950, VB_SLOPE_GAIN = 1735615094,
            VB_HARMONICS = 1734894198, VB_BLEND = 1734500982;
    static final int SURROUND_BOOST = 6452068, SURROUND_DECODER = 1852794734;
    static final int MI_STEERING = 1700951661, MI_ADAPTIVE_VIRT = 1702257005,
            MI_SURROUND_COMPRESSOR = 1701016429;
    static final int VIRT_LR_ANGLE = 1634888808, VIRT_FRONT_ANGLE = 1634952804,
            VIRT_SURROUND_ANGLE = 6386532, VIRT_HEIGHT_ANGLE = 1634953316,
            HEIGHT_FILTER = 1835427940, DIFFUSE_FRONT = 1634100339, VIRT_START_BAND = 1651734131,
            STEERER_DIST = 1685287798;
    static final int HP_VIRT_MODE = 7173736, SPK_VIRT_MODE = 7173747,
            HP_VIRT_CONFIG = 1668445800, SPK_VIRT_CONFIG = 1668445811;
    static final int BASS_ENABLE = 1852794210, BASS_BOOST = 6448482, BASS_CUTOFF = 1717790050,
            BASS_WIDTH = 7824738;
    static final int VOLMAX_BOOST = 6450550, CALIBRATION_BOOST = 6450288,
            VOLUME_MODELER = 1701672548, AUDIO_OPTIMIZER = 1852796769,
            PROCESS_OPTIMIZER = 1852796784, REGULATOR = 1852797537,
            REGULATOR_SIBILANCE = 1702065010, REGULATOR_TIMBRE = 1886679649;

    /** The 20 equalizer band centres the engine is given. */
    static final int[] GEQ_FREQ = {31, 62, 124, 219, 313, 438, 563, 688, 875, 1688, 2250, 3000,
            3750, 4688, 5813, 7125, 9000, 11250, 13875, 19688};

    // Engine values go out once for every output device the effect knows.
    private static final int[] CPDP_DEVICES = {1073741824, 2, 4, 8, 128, 16384, 67108864};

    private static Constructor<AudioEffect> sCtor;
    private static Method sSetParam, sGetParam;

    private final AudioEffect mEffect;
    private AudioEffect mSst;
    private boolean mSstTried;
    private Boolean mLastOn;
    private int mLastProfile = -1;
    private final Map<Integer, int[]> mSentCpdp = new HashMap<>();

    // Speaker tuning names (portrait, and turned 270 degrees) per profile, read once.
    private final Map<Integer, String> mSpkTuning = new HashMap<>();
    private final Map<Integer, String> mSpkTuning270 = new HashMap<>();
    private String mSpkDefault = "default_internal_speaker";
    private String mSpkDefault270 = "default_internal_speaker";
    private boolean mTuningRead;

    @SuppressWarnings("unchecked")
    private static synchronized void reflect() throws ReflectiveOperationException {
        if (sCtor != null) return;
        sCtor = AudioEffect.class.getDeclaredConstructor(UUID.class, UUID.class, int.class, int.class);
        sCtor.setAccessible(true);
        sSetParam = AudioEffect.class.getDeclaredMethod("setParameter", int.class, byte[].class);
        sSetParam.setAccessible(true);
        sGetParam = AudioEffect.class.getDeclaredMethod("getParameter", int.class, byte[].class);
        sGetParam.setAccessible(true);
    }

    /** Throws when the Dolby effect isn't there (or the audio server is down). */
    DolbyEffect(int priority) throws ReflectiveOperationException {
        reflect();
        mEffect = sCtor.newInstance(TYPE_NULL, TYPE_DAP, priority, 0);
    }

    AudioEffect raw() {
        return mEffect;
    }

    boolean hasControl() {
        try {
            return mEffect.hasControl();
        } catch (RuntimeException e) {
            return false;
        }
    }

    // A successful getParameter returns a byte count. Only a dead binder means
    // we must replace the handle. Unsupported vendor queries are not a death signal.
    boolean dead() {
        try {
            final byte[] b = new byte[12];
            put(PARAM_ENABLE, b, 0);
            return status(sGetParam.invoke(mEffect, PARAM_ENABLE + PARAM_VALUES, b))
                    == AudioEffect.ERROR_DEAD_OBJECT;
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return false;
        }
    }

    void release() {
        mLastOn = null;
        mLastProfile = -1;
        mSentCpdp.clear();
        try {
            mEffect.release();
        } catch (RuntimeException ignored) {
        }
        if (mSst != null) {
            final byte[] b = new byte[4];
            put(1, b, 0);
            try {
                sSetParam.invoke(mSst, SST_BYPASS, b);
                sSetParam.invoke(mSst, SST_CLOSING, b);
                mSst.setEnabled(false);
            } catch (ReflectiveOperationException | RuntimeException ignored) {
            }
            try {
                mSst.release();
            } catch (RuntimeException ignored) {
            }
        }
        mSst = null;
        mSstTried = false;
    }

    // ---- on/off and profile ----------------------------------------------------------

    boolean setOn(boolean on, boolean force) {
        if (!force && mLastOn != null && mLastOn == on) return true;
        try {
            if (mEffect.setEnabled(on) != AudioEffect.SUCCESS) return false;
        } catch (RuntimeException e) {
            Log.w(TAG, "setEnabled(" + on + ") failed", e);
            return false;
        }
        try {
            setInt(PARAM_ENABLE, on ? 1 : 0);
        } catch (Exception e) {
            Log.w(TAG, "enable failed: " + e.getMessage());
            return false;
        }
        mLastOn = on;
        return true;
    }

    int getProfile() throws Exception {
        return getInt(PARAM_PROFILE);
    }

    boolean setProfile(int profile, boolean force) {
        if (!force && mLastProfile == profile) return true;
        try {
            setInt(PARAM_PROFILE, profile);
        } catch (Exception e) {
            Log.w(TAG, "setProfile(" + profile + ") failed: " + e.getMessage());
            return false;
        }
        mLastProfile = profile;
        mSentCpdp.clear();
        return true;
    }

    void resetProfile(int profile) {
        mSentCpdp.clear();
        try {
            setInt(PARAM_RESET_PROFILE, profile);
        } catch (Exception e) {
            Log.w(TAG, "reset of profile " + profile + " failed: " + e.getMessage());
        }
    }

    /** Lets the speaker tuning follow the screen (some tunings swap left and right). */
    void setRotation(int degrees) {
        if (degrees != 90 && degrees != 180 && degrees != 270) degrees = 0;
        try {
            setInt(PARAM_ROTATION, degrees);
        } catch (Exception ignored) {
        }
    }

    // ---- per-profile settings --------------------------------------------------------

    void setDap(Dap p, int[] values, int profile) {
        mSentCpdp.clear();
        final byte[] b = new byte[(values.length + 4) * 4];
        put(PARAM_SET_PROFILE, b, 0);
        put(values.length + 1, b, 4);
        put(profile, b, 8);
        put(p.id, b, 12);
        putAll(values, b, 16);
        try {
            status(sSetParam.invoke(mEffect, PARAM_VALUES, b));
        } catch (ReflectiveOperationException | RuntimeException e) {
            Log.w(TAG, "setDap " + p + " failed", e);
        }
    }

    void setDap(Dap p, int value, int profile) {
        setDap(p, new int[] {value}, profile);
    }

    void setDap(Dap p, boolean value, int profile) {
        setDap(p, new int[] {value ? 1 : 0}, profile);
    }

    void setDapPort(Dap p, int[] values, int port, int profile) {
        mSentCpdp.clear();
        final byte[] b = new byte[(values.length + 5) * 4];
        put(PARAM_SET_PROFILE_PORT, b, 0);
        put(values.length + 2, b, 4);
        put(profile, b, 8);
        put(port, b, 12);
        put(p.id, b, 16);
        putAll(values, b, 20);
        try {
            sSetParam.invoke(mEffect, PARAM_VALUES, b);
        } catch (ReflectiveOperationException | RuntimeException e) {
            Log.w(TAG, "setDapPort " + p + " failed", e);
        }
    }

    /** The service's own value for a profile (its tuning, or what was set last). */
    int[] getDap(Dap p, int profile) throws Exception {
        final byte[] b = new byte[(p.length + 2) * 4];
        final int id = (p.id << 16) + (profile << 8) + PARAM_GET_PROFILE;
        if (status(sGetParam.invoke(mEffect, id, b)) < p.length * 4) throw new IllegalStateException("status");
        return getAll(b, p.length);
    }

    int getDapInt(Dap p, int profile) throws Exception {
        return getDap(p, profile)[0];
    }

    // ---- engine values ---------------------------------------------------------------

    /**
     * Sends engine values; with force=false only those that changed since the last send
     * (a slider drag would otherwise resend all 36 every frame).
     */
    void setCpdp(List<int[]> params, boolean force) {
        final List<int[]> send = new ArrayList<>();
        for (int[] p : params) {
            final int[] last = mSentCpdp.get(p[0]);
            if (force || last == null || !Arrays.equals(last, p)) send.add(p);
        }
        if (send.isEmpty()) return;
        int words = 0;
        for (int[] p : send) words += p.length - 1 + 3;
        final byte[] b = new byte[(words * CPDP_DEVICES.length + 2) * 4];
        put(1073741824, b, 0);
        put(send.size() * CPDP_DEVICES.length, b, 4);
        int at = 8;
        for (int dev : CPDP_DEVICES) {
            for (int[] p : send) {
                put(dev, b, at);
                put(p[0], b, at + 4);
                put(p.length - 1, b, at + 8);
                for (int i = 1; i < p.length; i++) put(p[i], b, at + 8 + i * 4);
                at += (p.length - 1 + 3) * 4;
            }
        }
        try {
            if (status(sSetParam.invoke(mEffect, PARAM_VALUES, b)) == 0) {
                for (int[] p : send) mSentCpdp.put(p[0], p.clone());
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            Log.w(TAG, "engine values failed", e);
        }
    }

    /** One engine value: code followed by its values. */
    static int[] cpdp(int code, int... values) {
        final int[] p = new int[values.length + 1];
        p[0] = code;
        System.arraycopy(values, 0, p, 1, values.length);
        return p;
    }

    /** The 20-band equalizer block: count, the 20 frequencies, the 20 gains. */
    static int[] geqBands(int[] gains) {
        final int[] v = new int[41];
        v[0] = 20;
        for (int i = 0; i < 20; i++) {
            v[i + 1] = GEQ_FREQ[i];
            v[i + 21] = Math.max(-576, Math.min(576, i < gains.length ? gains[i] : 0));
        }
        return v;
    }

    // ---- speaker tuning --------------------------------------------------------------

    private int nameLength(int port) {
        try {
            final byte[] b = new byte[4];
            if (status(sGetParam.invoke(mEffect, (port << 16) + PARAM_TUNING_LEN, b)) < 4) return 0;
            return Math.max(0, get(b, 0));
        } catch (ReflectiveOperationException | RuntimeException e) {
            return 0;
        }
    }

    private String readString(int port, int param) {
        final int len = nameLength(port);
        if (len <= 0 || len > 65536) return null;
        try {
            final byte[] b = new byte[((len + 4) >> 2) * 4];
            if (status(sGetParam.invoke(mEffect, (port << 16) + param, b)) < len - 1) return null;
            return new String(b, StandardCharsets.UTF_8).substring(0, Math.max(len - 1, 0));
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    private void readSpeakerTunings() {
        if (mTuningRead) return;
        mTuningRead = true;
        final String all = readString(PORT_SPEAKER, PARAM_TUNING_LIST);
        if (all == null) return;
        for (String name : all.split("[,;\\n\\r\\u0000]+")) {
            final String n = name.trim();
            if (n.isEmpty()) continue;
            final String l = n.toLowerCase(Locale.ROOT);
            final boolean turned = l.contains("270");
            final Map<Integer, String> to = turned ? mSpkTuning270 : mSpkTuning;
            if (l.contains("music")) to.put(2, n);
            else if (l.contains("movie")) to.put(1, n);
            else if (l.contains("game")) to.put(8, n);
            else if (l.equals("default_internal_speaker_270")) mSpkDefault270 = n;
            else if (l.equals("default_internal_speaker")) mSpkDefault = n;
        }
    }

    /** Picks the speaker tuning for the profile and the way the phone is held. */
    void updateSpeakerTuning(int profile, int rotation) {
        readSpeakerTunings();
        String want;
        if (rotation == 270 && !mSpkTuning270.isEmpty()) {
            want = mSpkTuning270.getOrDefault(profile, mSpkDefault270);
        } else {
            want = mSpkTuning.getOrDefault(profile, mSpkDefault);
        }
        final String now = readString(PORT_SPEAKER, PARAM_TUNING_DEVICE);
        final String cur = now == null ? null : now.trim();
        if ((cur != null && !cur.equals(want)) || (cur == null && !mSpkTuning.isEmpty())) {
            final byte[] name = want.getBytes(StandardCharsets.UTF_8);
            final byte[] b = new byte[name.length + 4];
            put(PORT_SPEAKER, b, 0);
            System.arraycopy(name, 0, b, 4, name.length);
            try {
                sSetParam.invoke(mEffect, PARAM_TUNING_DEVICE, b);
            } catch (ReflectiveOperationException | RuntimeException ignored) {
            }
        }
    }

    // ---- spatial sound ---------------------------------------------------------------

    private AudioEffect sst() {
        if (mSst != null) {
            boolean ok;
            try {
                ok = mSst.hasControl();
            } catch (RuntimeException e) {
                ok = false;
            }
            if (ok) return mSst;
            try {
                mSst.release();
            } catch (RuntimeException ignored) {
            }
            mSst = null;
            mSstTried = false;
        }
        if (mSstTried) return null;
        mSstTried = true;
        for (UUID type : new UUID[] {TYPE_SST, TYPE_NULL}) {
            try {
                mSst = sCtor.newInstance(type, UUID_SST, 0, 0);
                return mSst;
            } catch (ReflectiveOperationException | RuntimeException ignored) {
            }
        }
        return null;
    }

    void setSpatialSound(boolean on) {
        if (!on && mSst == null) return;
        final AudioEffect e = sst();
        if (e == null) return;
        final byte[] b = new byte[4];
        try {
            if (on) e.setEnabled(true);
            put(on ? 0 : 1, b, 0);
            sSetParam.invoke(e, SST_BYPASS, b);
        } catch (ReflectiveOperationException | RuntimeException ex) {
            Log.w(TAG, "spatial sound " + on + " failed", ex);
        }
    }

    // ---- plumbing --------------------------------------------------------------------

    private void setInt(int param, int value) throws Exception {
        final byte[] b = new byte[12];
        put(param, b, 0);
        put(1, b, 4);
        put(value, b, 8);
        if (status(sSetParam.invoke(mEffect, PARAM_VALUES, b)) != 0) {
            throw new IllegalStateException("bad status");
        }
    }

    private int getInt(int param) throws Exception {
        final byte[] b = new byte[12];
        put(param, b, 0);
        if (status(sGetParam.invoke(mEffect, param + PARAM_VALUES, b)) < 4) {
            throw new IllegalStateException("bad status");
        }
        return get(b, 0);
    }

    private static int status(Object o) {
        return o instanceof Integer ? (Integer) o : -1;
    }

    private static void put(int v, byte[] b, int at) {
        b[at] = (byte) v;
        b[at + 1] = (byte) (v >>> 8);
        b[at + 2] = (byte) (v >>> 16);
        b[at + 3] = (byte) (v >>> 24);
    }

    private static void putAll(int[] v, byte[] b, int at) {
        for (int x : v) {
            put(x, b, at);
            at += 4;
        }
    }

    private static int get(byte[] b, int at) {
        return (b[at] & 0xff) | (b[at + 1] & 0xff) << 8 | (b[at + 2] & 0xff) << 16 | (b[at + 3] & 0xff) << 24;
    }

    private static int[] getAll(byte[] b, int n) {
        final int c = Math.min(n, b.length >> 2);
        final int[] v = new int[c];
        for (int i = 0; i < c; i++) v[i] = get(b, i * 4);
        return v;
    }
}
