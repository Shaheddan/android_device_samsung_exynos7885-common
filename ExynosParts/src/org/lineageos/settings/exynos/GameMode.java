/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.settings.exynos;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;

/**
 * Game Mode's settings: what happens while a game from the list is open. Game Mode itself
 * is the Gaming boost switch (PerfProfiles.gaming()); everything here only applies while it
 * is on and a game is in front, and goes back to normal when the game is left.
 *
 * Kept in this app's own preferences: only this (persistent) process reads them.
 */
final class GameMode {

    private GameMode() {}

    static final String PREFS = "game_mode";

    static final String SIDEBAR = "sidebar", METER = "meter", SOLID = "meter_solid",
            NOTIFICATIONS = "notifications", CALLS = "calls", BRIGHTNESS = "brightness_lock",
            MISTOUCH = "mistouch", COLOUR = "colour_plus", METER_X = "meter_x", METER_Y = "meter_y";

    static final String NOTIF_DEFAULT = "default", NOTIF_MINIMAL = "minimal", NOTIF_OFF = "off";
    static final String[] NOTIFS = {NOTIF_DEFAULT, NOTIF_MINIMAL, NOTIF_OFF};
    static final String CALLS_FULL = "full", CALLS_POPUP = "popup", CALLS_REFUSE = "refuse";
    static final String[] CALL_MODES = {CALLS_FULL, CALLS_POPUP, CALLS_REFUSE};

    static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static boolean get(Context c, String key) {
        return prefs(c).getBoolean(key, defaultOf(key));
    }

    static boolean defaultOf(String key) {
        switch (key) {
            case SIDEBAR:
            case METER:
            case SOLID:
            case BRIGHTNESS:
                return true;
            default:
                return false;
        }
    }

    /** Changes one switch and tells a running game session, which applies it at once. */
    static void set(Context c, String key, boolean on) {
        prefs(c).edit().putBoolean(key, on).apply();
        GameWatch.settingsChanged();
    }

    static String notifications(Context c) {
        return pick(prefs(c).getString(NOTIFICATIONS, NOTIF_MINIMAL), NOTIFS, NOTIF_MINIMAL);
    }

    static String calls(Context c) {
        return pick(prefs(c).getString(CALLS, CALLS_POPUP), CALL_MODES, CALLS_POPUP);
    }

    static void setChoice(Context c, String key, String value) {
        prefs(c).edit().putString(key, value).apply();
        GameWatch.settingsChanged();
    }

    /** The next choice, for the sidebar tiles that step through them. */
    static String next(String[] all, String now) {
        for (int i = 0; i < all.length; i++) {
            if (all[i].equals(now)) return all[(i + 1) % all.length];
        }
        return all[0];
    }

    private static String pick(String v, String[] all, String def) {
        for (String a : all) {
            if (a.equals(v)) return v;
        }
        return def;
    }

    static int notifTitle(String v) {
        switch (v) {
            case NOTIF_DEFAULT: return R.string.gm_notif_default;
            case NOTIF_OFF: return R.string.gm_notif_off;
            default: return R.string.gm_notif_minimal;
        }
    }

    static int notifDesc(String v) {
        switch (v) {
            case NOTIF_DEFAULT: return R.string.gm_notif_default_desc;
            case NOTIF_OFF: return R.string.gm_notif_off_desc;
            default: return R.string.gm_notif_minimal_desc;
        }
    }

    static int notifShort(String v) {
        switch (v) {
            case NOTIF_DEFAULT: return R.string.gm_notif_default_short;
            case NOTIF_OFF: return R.string.gm_notif_off_short;
            default: return R.string.gm_notif_minimal_short;
        }
    }

    static int callsTitle(String v) {
        switch (v) {
            case CALLS_FULL: return R.string.gm_calls_full;
            case CALLS_REFUSE: return R.string.gm_calls_refuse;
            default: return R.string.gm_calls_popup;
        }
    }

    static int callsDesc(String v) {
        switch (v) {
            case CALLS_FULL: return R.string.gm_calls_full_desc;
            case CALLS_REFUSE: return R.string.gm_calls_refuse_desc;
            default: return R.string.gm_calls_popup_desc;
        }
    }

    static int callsShort(String v) {
        switch (v) {
            case CALLS_FULL: return R.string.gm_calls_full_short;
            case CALLS_REFUSE: return R.string.gm_calls_refuse_short;
            default: return R.string.gm_calls_popup_short;
        }
    }

    static int levelTitle(String level) {
        switch (level) {
            case "light": return R.string.perf_light;
            case "fast": return R.string.perf_fast;
            case "max": return R.string.perf_max;
            case "oc1": return R.string.perf_oc1;
            case "oc2": return R.string.perf_oc2;
            default: return R.string.perf_smooth;
        }
    }

    /** The level games really get with the profile running now (Max for a locked one). */
    static String levelNow() {
        final String lv = PerfProfiles.gameLevel();
        return PerfProfiles.gameLevelOk(lv, PerfProfiles.active()) ? lv : "max";
    }

    /** A game: the Play Store lists it as one, or it was added to the game list. */
    static boolean isGame(Context c, String pkg) {
        if (pkg == null) return false;
        try {
            final ApplicationInfo ai = c.getPackageManager().getApplicationInfo(pkg, 0);
            if (ai.category == ApplicationInfo.CATEGORY_GAME) return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
        return PerfProfiles.gamingApps(c).contains(pkg);
    }

    /** How many apps on the phone count as games. Slow: not on the main thread. */
    static int countGames(Context c) {
        final java.util.Set<String> added = PerfProfiles.gamingApps(c);
        int n = 0;
        for (ApplicationInfo ai : c.getPackageManager().getInstalledApplications(0)) {
            if (ai.category == ApplicationInfo.CATEGORY_GAME || added.contains(ai.packageName)) n++;
        }
        return n;
    }
}
