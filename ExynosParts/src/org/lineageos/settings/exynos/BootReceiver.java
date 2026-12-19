/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.settings.exynos;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.SystemProperties;
import android.os.UserHandle;
import android.provider.Settings;
import android.util.Log;

/**
 * Starts the bypass service at boot, so "Bypass now" survives a reboot, and starts the
 * 3 minute count of an overclock profile on trial.
 */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            BypassService.refresh(context);
            PerfProfiles.onBootCompleted(context);
            restoreGloveMode(context);
        }
    }

    private static void restoreGloveMode(Context context) {
        // YAAP persists the switch in Secure, but its debug property resets at boot.
        // Leave the default-off panel alone and respect any earlier live selection.
        if (UserHandle.myUserId() != UserHandle.USER_SYSTEM
                || !context.getResources().getBoolean(
                        com.android.internal.R.bool.config_supportGloveMode)) {
            return;
        }
        try {
            if (Settings.Secure.getInt(context.getContentResolver(),
                    Settings.Secure.TOUCH_SENSITIVITY_ENABLED, 0) == 1
                    && SystemProperties.get("debug.touch_sensitivity_mode").isEmpty()) {
                SystemProperties.set("debug.touch_sensitivity_mode", "1");
            }
        } catch (RuntimeException e) {
            Log.w("ExynosParts", "Cannot restore touch sensitivity", e);
        }
    }
}
