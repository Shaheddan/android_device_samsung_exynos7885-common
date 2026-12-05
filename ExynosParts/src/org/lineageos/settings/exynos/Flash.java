/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.settings.exynos;

import android.content.Context;
import android.os.ServiceManager;
import android.provider.Settings;
import android.util.Log;

import vendor.samsung_ext.hardware.camera.flashlight.FlashlightState;
import vendor.samsung_ext.hardware.camera.flashlight.IFlashlight;

/**
 * The rear flashlight through Samsung-ext's flashlight HAL: on / off and the five torch
 * levels. The HAL keeps the level (persist.ext.flashlight.last_brightness), also while the
 * light is off, and FlashControl's service puts it back whenever Quick Settings turns the
 * torch on.
 */
final class Flash {

    private static final String TAG = "ExynosFlash";
    private static final String SERVICE = "vendor.samsung_ext.hardware.camera.flashlight.IFlashlight/default";

    static final int LEVELS = 5;

    /** Torch step the driver gets for each level (1001, 1002, 1004, 1006, 1009 - 1000). */
    static final int[] STEP = {1, 2, 4, 6, 9};

    static final int[] NAME = {R.string.flash_level_1, R.string.flash_level_2, R.string.flash_level_3,
            R.string.flash_level_4, R.string.flash_level_5};
    static final int[] DESC = {R.string.flash_level_1_desc, R.string.flash_level_2_desc,
            R.string.flash_level_3_desc, R.string.flash_level_4_desc, R.string.flash_level_5_desc};

    /** What the page shows. */
    static final class State {
        final boolean available, on, fromQs;
        final int level;

        State(boolean available, boolean on, boolean fromQs, int level) {
            this.available = available;
            this.on = on;
            this.fromQs = fromQs;
            this.level = Math.max(1, Math.min(LEVELS, level));
        }
    }

    private static IFlashlight sHal;

    private Flash() {}

    private static synchronized IFlashlight hal() {
        if (sHal == null || !sHal.asBinder().isBinderAlive()) {
            sHal = IFlashlight.Stub.asInterface(ServiceManager.waitForDeclaredService(SERVICE));
        }
        return sHal;
    }

    /** Quick Settings (or anything else going through the camera service) has the torch on. */
    static boolean fromQs(Context c) {
        return Settings.Secure.getInt(c.getContentResolver(), Settings.Secure.FLASHLIGHT_ENABLED, 0) != 0;
    }

    static State state(Context c) {
        final boolean qs = fromQs(c);
        try {
            final IFlashlight h = hal();
            if (h == null) return new State(false, qs, qs, 1);
            final FlashlightState s = h.getState();
            return new State(true, s.enabled || qs, qs, s.brightnessLevel);
        } catch (Exception e) {
            Log.e(TAG, "Can't read the flashlight state", e);
            sHal = null;
            return new State(false, qs, qs, 1);
        }
    }

    static boolean setOn(boolean on) {
        try {
            final IFlashlight h = hal();
            if (h == null) return false;
            h.enableFlash(on);
            return true;
        } catch (Exception e) {
            Log.e(TAG, "enableFlash(" + on + ") failed", e);
            sHal = null;
            return false;
        }
    }

    /** Saves the level; the HAL applies it at once if the light is on. */
    static boolean setLevel(int level) {
        if (level < 1 || level > LEVELS) return false;
        try {
            final IFlashlight h = hal();
            if (h == null) return false;
            h.setBrightness(level);
            return true;
        } catch (Exception e) {
            Log.e(TAG, "setBrightness(" + level + ") failed", e);
            sHal = null;
            return false;
        }
    }

    static String name(Context c, int level) {
        return c.getString(NAME[Math.max(1, Math.min(LEVELS, level)) - 1]);
    }
}
