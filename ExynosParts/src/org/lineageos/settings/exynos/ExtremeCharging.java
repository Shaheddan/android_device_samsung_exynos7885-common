/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.settings.exynos;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.provider.Settings;
import android.service.quicksettings.TileService;
import android.util.Log;

/**
 * Extreme Charging Mode, like Pixel's: while the battery is below 50% on a wired charger,
 * background work that can wait (app updates, backups, syncs and other scheduled jobs)
 * is held back so the charge goes into the battery. Calls, messages and notifications
 * keep working. It turns itself off at 50%, on unplugging, or when "Bypass now" is on.
 *
 * The state is the global setting below: the job scheduler (a framework patch) holds
 * deferrable jobs while it is 1, and the lock screen shows it. Fast charging is never
 * touched: the charging speed stays exactly as the user set it.
 */
final class ExtremeCharging {

    private static final String TAG = "ExynosExtreme";

    static final String SETTING = "exynos_extreme_charging";
    /** Available below this level, and turns off when it is reached. */
    static final int LIMIT = 50;

    static final int OK = 0, NO_CHARGER = 1, BYPASS = 2, TOO_HIGH = 3;

    private ExtremeCharging() {}

    static boolean isOn(Context c) {
        return Settings.Global.getInt(c.getContentResolver(), SETTING, 0) == 1;
    }

    static Intent battery(Context c) {
        return c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
    }

    static int level(Intent b) {
        if (b == null) return -1;
        final int level = b.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        final int scale = b.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        return level < 0 || scale <= 0 ? -1 : Math.round(level * 100f / scale);
    }

    static boolean wired(Intent b) {
        if (b == null) return false;
        final int plugged = b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
        return plugged == BatteryManager.BATTERY_PLUGGED_AC || plugged == BatteryManager.BATTERY_PLUGGED_USB;
    }

    /** Why it can't be on now (OK if it can). */
    static int reason(Context c, Intent b) {
        if (!wired(b)) return NO_CHARGER;
        if (BypassService.isBypassNow(c)) return BYPASS;
        final int level = level(b);
        if (level < 0 || level >= LIMIT) return TOO_HIGH;
        return OK;
    }

    static boolean set(Context c, boolean on) {
        if (on && reason(c, battery(c)) != OK) return false;
        if (on == isOn(c)) return true;
        Settings.Global.putInt(c.getContentResolver(), SETTING, on ? 1 : 0);
        Log.i(TAG, "Extreme charging " + (on ? "on" : "off"));
        updateTile(c);
        return true;
    }

    static void updateTile(Context c) {
        try {
            TileService.requestListeningState(c, new ComponentName(c, ExtremeChargingTile.class));
        } catch (Exception e) {
            // The tile is not in Quick Settings.
        }
    }

    /** Called from the app process on every battery update. */
    static void onBattery(Context c, Intent b) {
        if (isOn(c) && reason(c, b) != OK) set(c, false);
        // The tile shows whether it can be turned on: refresh it when that changes.
        final boolean ok = reason(c, b) == OK;
        if (ok != sLastOk) {
            sLastOk = ok;
            updateTile(c);
        }
    }

    private static boolean sLastOk;

    /** At boot it always starts off: whatever was on was for the last charge. */
    static void onBoot(Context c) {
        if (isOn(c)) Settings.Global.putInt(c.getContentResolver(), SETTING, 0);
    }

    /** The one-line summary in Settings > Battery. */
    static String summary(Context c) {
        return c.getString(isOn(c) ? R.string.extreme_summary_on : R.string.extreme_summary_off);
    }
}
