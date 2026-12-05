/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.settings.exynos;

import android.content.Context;
import android.os.SystemProperties;

/**
 * Charging control and charging speed behind the Charging page.
 *
 * On LineageOS this went through the Lineage SDK's health service. YAAP has no such
 * service, so charging control runs in this app (ChargingControl, the same logic the
 * service used) and charging speed is a property that vendor init turns into the
 * charger's afc_disable node, which is all the health HAL did for it here.
 */
final class ChargingEngine {

    static final int MODE_AUTO = ChargingControl.MODE_AUTO;
    static final int MODE_MANUAL = ChargingControl.MODE_MANUAL;
    static final int MODE_LIMIT = ChargingControl.MODE_LIMIT;

    // Same values as vendor.lineage.health's FastChargeMode, so the page is unchanged.
    static final int SPEED_SLOW = 1;
    static final int SPEED_FAST = 2;
    static final int SPEED_SUPER_FAST = 4;

    // Set at build time on the phones whose charger has the AFC switch (not the A10).
    private static final String PROP_SPEED_SUPPORTED = "ro.exynos.fast_charge";
    // false = afc_disable 1 (5 V only), true or unset = fast charging (the kernel default)
    private static final String PROP_FAST = "persist.exynos.fast_charge";

    private final ChargingControl mControl;

    ChargingEngine(Context context) {
        mControl = ChargingControl.get(context);
    }

    boolean isControlSupported() {
        return ChargingControl.isSupported();
    }

    /** The node toggles charging, so the limit works (as with the stock toggle provider). */
    boolean isLimitSupported() {
        return isControlSupported();
    }

    boolean isEnabled() {
        return mControl.isEnabled();
    }

    void setEnabled(boolean enabled) {
        mControl.setEnabled(enabled);
    }

    /** The mode, falling back to automatic for "none" or anything unknown. */
    int getMode() {
        final int mode = mControl.getMode();
        return mode == MODE_MANUAL || mode == MODE_LIMIT ? mode : MODE_AUTO;
    }

    void setMode(int mode) {
        mControl.setMode(mode);
    }

    int getLimit() {
        return mControl.getLimit();
    }

    void setLimit(int limit) {
        mControl.setLimit(limit);
    }

    /** Seconds after midnight. */
    int getStartTime() {
        return mControl.getStartTime();
    }

    void setStartTime(int secondOfDay) {
        mControl.setStartTime(secondOfDay);
    }

    /** Seconds after midnight. */
    int getTargetTime() {
        return mControl.getTargetTime();
    }

    void setTargetTime(int secondOfDay) {
        mControl.setTargetTime(secondOfDay);
    }

    boolean isSpeedSupported() {
        return SystemProperties.getBoolean(PROP_SPEED_SUPPORTED, false);
    }

    int[] getSpeeds() {
        return isSpeedSupported() ? new int[] { SPEED_SLOW, SPEED_FAST } : new int[0];
    }

    int getSpeed() {
        return SystemProperties.getBoolean(PROP_FAST, true) ? SPEED_FAST : SPEED_SLOW;
    }

    void setSpeed(int mode) {
        SystemProperties.set(PROP_FAST, mode == SPEED_SLOW ? "false" : "true");
    }
}
