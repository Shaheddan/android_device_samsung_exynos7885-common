/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.settings.exynos;

import android.os.Build;
import android.os.SystemProperties;

/**
 * Settings > Display > Screen colours: the colour mode of Samsung's display engine (mDNIe)
 * in the panel driver, /sys/class/mdnie/mdnie/mode.
 *
 * The page only sets persist.exynos.screen_mode; vendor init writes it to the panel right
 * away and again at every boot, so a choice applies at once and stays after a restart.
 * The kernel boots in Auto (4), whose colours are Cinema's on these panels; init sets
 * AMOLED Cinema (3) unless something else was picked.
 */
final class ScreenColours {

    static final String PROP = "persist.exynos.screen_mode";

    static final int VIVID = 0, STANDARD = 1, NATURAL = 2, CINEMA = 3, ADAPTIVE = 4;
    static final int DEFAULT = CINEMA;
    /** The order of the page: the default first, then from mildest to strongest. */
    static final int[] ORDER = {CINEMA, NATURAL, VIVID, STANDARD, ADAPTIVE};

    private ScreenColours() {}

    static int mode() {
        final int m = SystemProperties.getInt(PROP, DEFAULT);
        return m >= VIVID && m <= ADAPTIVE ? m : DEFAULT;
    }

    static void set(int mode) {
        SystemProperties.set(PROP, String.valueOf(mode));
    }

    /** A10 and A20e have an LCD, so their Cinema mode isn't called "AMOLED". */
    private static boolean lcd() {
        final String d = Build.DEVICE;
        return d.startsWith("a10") || d.startsWith("a20e");
    }

    static int title(int mode) {
        switch (mode) {
            case VIVID: return R.string.screen_vivid;
            case STANDARD: return R.string.screen_standard;
            case NATURAL: return R.string.screen_natural;
            case ADAPTIVE: return R.string.screen_adaptive;
            default: return lcd() ? R.string.screen_cinema_short : R.string.screen_cinema;
        }
    }

    /** The name under an Android 17 swatch. */
    static int shortTitle(int mode) {
        return mode == CINEMA ? R.string.screen_cinema_short : title(mode);
    }

    static int desc(int mode) {
        switch (mode) {
            case VIVID: return R.string.screen_vivid_desc;
            case STANDARD: return R.string.screen_standard_desc;
            case NATURAL: return R.string.screen_natural_desc;
            case ADAPTIVE: return R.string.screen_adaptive_desc;
            default: return R.string.screen_cinema_desc;
        }
    }

    /**
     * Roughly how saturated and contrasty each mode looks next to Cinema. Only for the
     * page's pictures: the swatches hint at the other modes, and a newly picked mode spreads
     * over the old one. The panel itself shows the real colours.
     */
    static float saturation(int mode) {
        switch (mode) {
            case VIVID: return 1.45f;
            case STANDARD: return 1.15f;
            case NATURAL: return 0.82f;
            case ADAPTIVE: return 1.02f;
            default: return 1f;
        }
    }

    static float contrast(int mode) {
        switch (mode) {
            case VIVID: return 1.1f;
            case STANDARD: return 1.04f;
            case NATURAL: return 0.96f;
            default: return 1f;
        }
    }

    /** Android 17's detail card: saturation, contrast and warmth, 0..1. */
    static float[] bars(int mode) {
        switch (mode) {
            case VIVID: return new float[] {1f, 1f, 0.4f};
            case STANDARD: return new float[] {0.65f, 0.7f, 0.5f};
            case NATURAL: return new float[] {0.25f, 0.4f, 0.65f};
            case ADAPTIVE: return new float[] {0.5f, 0.55f, 0.55f};
            default: return new float[] {0.5f, 0.55f, 0.5f};
        }
    }
}
