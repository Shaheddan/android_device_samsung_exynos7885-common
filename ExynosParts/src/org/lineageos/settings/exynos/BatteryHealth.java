/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.settings.exynos;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.os.SystemProperties;
import android.util.Log;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Calendar;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What the phone really knows about its battery's health. Nothing here is guessed from age.
 *
 * 1. Samsung's own measurements, kept in /efs/FactoryApp (the /factory partition) from the
 *    years the phone ran One UI: bsoh = state of health in % (written when One UI last
 *    measured it), batt_discharge_level = everything the battery ever gave out, in % of a
 *    full charge (so cycles x 100), batt_after_manufactured = the battery's age in months
 *    when that was written, batt_cable_count = charger connections.
 * 2. A measurement of its own: whenever the phone charges from 30% or less to full in one
 *    go, the current going into the battery is added up (sampled every 20 s from the
 *    battery driver) and divided by the share of a full charge it filled. That gives the
 *    capacity today; compared to the design capacity, the health.
 * 3. Charge cycles counted from here on: every 1% the battery loses off the charger adds
 *    1/100 of a cycle, on top of Samsung's saved count.
 *
 * The fuel gauge's own state of health (fg_asoc) is only used when it has learned
 * something (below 100%); on these gauges it reads 100 until it has.
 */
final class BatteryHealth {

    private static final String TAG = "ExynosHealth";

    private static final String[] EFS = {"/factory/FactoryApp/", "/efs/FactoryApp/",
            "/mnt/vendor/efs/FactoryApp/"};
    // The real sysfs path: system_app may not follow the /sys/class/power_supply links.
    private static final String BATT = "/sys/devices/platform/battery/power_supply/battery/";

    private static final String P_MEAS_PCT = "meas_pct", P_MEAS_MAH = "meas_mah", P_MEAS_AT = "meas_at";
    private static final String P_SES_LEVEL = "ses_level", P_SES_UAH = "ses_uah", P_SES_T = "ses_t",
            P_SES_UA = "ses_ua";
    private static final String P_CYCLE_PCT = "cycle_pct", P_CYCLE_LEVEL = "cycle_level",
            P_CYCLE_SINCE = "cycle_since";

    /** Start a measurement at or below this level. */
    private static final int START_MAX = 30;
    private static final long SAMPLE_MS = 20_000;

    /** Everything the page shows. -1 / 0 = not known. */
    static final class Info {
        int health = -1;            // %
        int source;                 // SRC_*
        long measuredAt;            // ms
        int capacityMah = -1;       // measured by the phone
        int designMah = -1;
        int samsungCycles = -1;
        long samsungCyclesAt;
        float romCycles;
        long romCyclesSince;
        long madeAt;                // ms, month the battery was made
        int cableCount = -1;
        boolean measuring;
        int measuringFrom;
    }

    static final int SRC_NONE = 0, SRC_PHONE = 1, SRC_SAMSUNG = 2, SRC_GAUGE = 3;

    private static Handler sHandler;
    private static Context sContext;

    private BatteryHealth() {}

    static SharedPreferences prefs(Context c) {
        return c.createDeviceProtectedStorageContext()
                .getSharedPreferences("battery_health", Context.MODE_PRIVATE);
    }

    // ---- reading -------------------------------------------------------------------

    private static File efs(String name) {
        for (String dir : EFS) {
            final File f = new File(dir + name);
            if (f.canRead()) return f;
        }
        return null;
    }

    private static final Pattern NUMBER = Pattern.compile("-?\\d+(\\.\\d+)?");

    /** The first number in a small text file, or NaN. */
    static double number(File f) {
        if (f == null) return Double.NaN;
        try {
            final String s = new String(Files.readAllBytes(f.toPath()), StandardCharsets.US_ASCII);
            final Matcher m = NUMBER.matcher(s);
            return m.find() ? Double.parseDouble(m.group()) : Double.NaN;
        } catch (Exception e) {
            Log.w(TAG, "Cannot read " + f + ": " + e);
            return Double.NaN;
        }
    }

    static double sysfs(String node) {
        return number(new File(BATT + node));
    }

    /** Design capacity in mAh: the driver's charge_full, else the known battery of the model. */
    static int designMah() {
        final double full = sysfs("charge_full");
        if (!Double.isNaN(full) && full > 1_000_000) return (int) Math.round(full / 1000);
        switch (SystemProperties.get("ro.product.vendor.device", SystemProperties.get("ro.product.device"))) {
            case "a10": return 3400;
            case "a20e": return 3000;
            case "a40": return 3100;
            default: return 4000;   // a20, a30, a30s
        }
    }

    static Info read(Context c) {
        final Info i = new Info();
        final SharedPreferences p = prefs(c);
        i.designMah = designMah();

        // Samsung's last measurement.
        final File bsohFile = efs("bsoh") != null ? efs("bsoh") : efs("ubsoh");
        double bsoh = number(bsohFile);
        if (bsoh > 100 && bsoh <= 1000) bsoh /= 10;     // stored in tenths on some firmware
        final boolean samsungOk = bsoh >= 20 && bsoh <= 100;

        // Our own measurement wins: it is always the newer one.
        if (p.contains(P_MEAS_PCT)) {
            i.health = p.getInt(P_MEAS_PCT, -1);
            i.capacityMah = p.getInt(P_MEAS_MAH, -1);
            i.measuredAt = p.getLong(P_MEAS_AT, 0);
            i.source = SRC_PHONE;
        } else if (samsungOk) {
            i.health = (int) Math.round(bsoh);
            i.measuredAt = bsohFile.lastModified();
            i.source = SRC_SAMSUNG;
        } else {
            final double asoc = sysfs("fg_asoc");
            if (asoc >= 20 && asoc < 100) {
                i.health = (int) Math.round(asoc);
                i.source = SRC_GAUGE;
            }
        }

        // Cycles: Samsung's count (total discharge in % of a full charge) plus ours.
        final File dl = efs("batt_discharge_level");
        final double discharged = number(dl);
        if (discharged > 0) {
            i.samsungCycles = (int) Math.round(discharged / 100);
            i.samsungCyclesAt = dl.lastModified();
        }
        i.romCycles = p.getFloat(P_CYCLE_PCT, 0f) / 100f;
        i.romCyclesSince = p.getLong(P_CYCLE_SINCE, 0);

        // Made: its age in months when One UI last wrote it, counted back from that day.
        final File am = efs("batt_after_manufactured");
        final double months = number(am);
        if (months >= 0 && months < 240 && am.lastModified() > 0) {
            final Calendar cal = Calendar.getInstance();
            cal.setTimeInMillis(am.lastModified());
            cal.add(Calendar.MONTH, -(int) Math.round(months));
            i.madeAt = cal.getTimeInMillis();
        }
        final double cables = number(efs("batt_cable_count"));
        if (cables >= 0) i.cableCount = (int) cables;

        i.measuring = p.contains(P_SES_LEVEL);
        i.measuringFrom = p.getInt(P_SES_LEVEL, -1);
        return i;
    }

    // ---- words and colours ---------------------------------------------------------

    /** 0 = normal (80% and up), 1 = reduced (70-79%), 2 = replace (below 70%), -1 unknown. */
    static int band(int health) {
        if (health < 0) return -1;
        if (health >= 80) return 0;
        if (health >= 70) return 1;
        return 2;
    }

    private static final int[] GOOD = {0xFF2F6B3E, 0xFFC2EFC9, 0xFF9BD5A6, 0xFF264D31};
    private static final int[] AMBER = {0xFF8A6100, 0xFFFFDF99, 0xFFF1C46B, 0xFF5A4300};
    private static final int[] RED = {0xFFBA1A1A, 0xFFFFDAD6, 0xFFFFB4AB, 0xFF93000A};

    /**
     * {colour, container} for a health %: green from 85%, blending to amber at 75% and to red
     * at 65% and below.
     */
    static int[] colors(float health, boolean night) {
        final int o = night ? 2 : 0;
        if (health < 0) return new int[] {GOOD[o], GOOD[o + 1]};
        if (health >= 85) return new int[] {GOOD[o], GOOD[o + 1]};
        if (health >= 75) {
            final float k = (85 - health) / 10f;
            return new int[] {PerfWidgets.mix(GOOD[o], AMBER[o], k), PerfWidgets.mix(GOOD[o + 1], AMBER[o + 1], k)};
        }
        if (health >= 65) {
            final float k = (75 - health) / 10f;
            return new int[] {PerfWidgets.mix(AMBER[o], RED[o], k), PerfWidgets.mix(AMBER[o + 1], RED[o + 1], k)};
        }
        return new int[] {RED[o], RED[o + 1]};
    }

    /** The one-line summary in Settings > Battery. */
    static String summary(Context c) {
        final Info i = read(c);
        if (i.health < 0) return c.getString(R.string.health_summary_unknown);
        final int[] words = {R.string.health_normal, R.string.health_reduced, R.string.health_replace};
        return c.getString(R.string.health_summary, c.getString(words[band(i.health)]), i.health);
    }

    // ---- measuring -----------------------------------------------------------------

    private static final Runnable SAMPLE = new Runnable() {
        @Override
        public void run() {
            if (sContext == null) return;
            sample(sContext, SystemClock.elapsedRealtime());
            sHandler.postDelayed(this, SAMPLE_MS);
        }
    };

    /** Battery current in uA, positive while charging; Long.MIN_VALUE if unknown. */
    private static long currentUa() {
        final double ua = sysfs("batt_current_ua_now");
        return Double.isNaN(ua) ? Long.MIN_VALUE : (long) ua;
    }

    /** Adds the charge since the last sample (trapezoid). */
    private static void sample(Context c, long now) {
        final SharedPreferences p = prefs(c);
        if (!p.contains(P_SES_LEVEL)) return;
        final long ua = currentUa();
        if (ua == Long.MIN_VALUE) return;
        final long lastT = p.getLong(P_SES_T, now);
        final long lastUa = p.getLong(P_SES_UA, ua);
        final long dt = now - lastT;
        double uah = p.getFloat(P_SES_UAH, 0f);
        // Only count gaps the phone was awake for; a longer gap (deep sleep while charging
        // is rare, but a frozen process is not) counts at the last known current.
        if (dt > 0 && dt < 10 * 60_000) {
            uah += Math.max(0, (ua + lastUa) / 2.0) * dt / 3_600_000.0;
        }
        p.edit().putFloat(P_SES_UAH, (float) uah).putLong(P_SES_T, now).putLong(P_SES_UA, ua).apply();
    }

    private static void stopSession(Context c, String why) {
        final SharedPreferences p = prefs(c);
        if (p.contains(P_SES_LEVEL)) Log.i(TAG, "Capacity measurement stopped: " + why);
        p.edit().remove(P_SES_LEVEL).remove(P_SES_UAH).remove(P_SES_T).remove(P_SES_UA).apply();
        sHandler.removeCallbacks(SAMPLE);
    }

    /** Called from the app process on every battery update. */
    static void onBattery(Context c, Intent battery) {
        if (sHandler == null) {
            sHandler = new Handler(Looper.getMainLooper());
            sContext = c.getApplicationContext();
        }
        final int level = battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        final int scale = battery.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        if (level < 0 || scale <= 0) return;
        final int pct = Math.round(level * 100f / scale);
        final boolean plugged = battery.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
        final int status = battery.getIntExtra(BatteryManager.EXTRA_STATUS, 0);
        final SharedPreferences p = prefs(c);
        final long now = SystemClock.elapsedRealtime();

        // Cycles: whatever the battery gives out off the charger.
        final int lastLevel = p.getInt(P_CYCLE_LEVEL, -1);
        final SharedPreferences.Editor e = p.edit();
        if (!p.contains(P_CYCLE_SINCE)) e.putLong(P_CYCLE_SINCE, System.currentTimeMillis());
        if (!plugged && lastLevel > pct) {
            e.putFloat(P_CYCLE_PCT, p.getFloat(P_CYCLE_PCT, 0f) + (lastLevel - pct));
        }
        if (lastLevel != pct) e.putInt(P_CYCLE_LEVEL, pct);
        e.apply();

        // Capacity: from 30% or less to full in one go, charging all the way.
        final boolean session = p.contains(P_SES_LEVEL);
        final boolean paused = Boolean.TRUE.equals(ChargerNode.isPaused());
        if (session) {
            if (!plugged) {
                stopSession(c, "unplugged");
            } else if (paused) {
                stopSession(c, "charging paused");
            } else if (pct >= 100 || status == BatteryManager.BATTERY_STATUS_FULL) {
                sample(c, now);
                finish(c);
            }
        } else if (plugged && !paused && pct <= START_MAX
                && status == BatteryManager.BATTERY_STATUS_CHARGING && currentUa() != Long.MIN_VALUE) {
            p.edit().putInt(P_SES_LEVEL, pct).putFloat(P_SES_UAH, 0f).putLong(P_SES_T, now)
                    .putLong(P_SES_UA, currentUa()).apply();
            Log.i(TAG, "Capacity measurement started at " + pct + "%");
        }
        if (p.contains(P_SES_LEVEL)) {
            if (!sHandler.hasCallbacks(SAMPLE)) sHandler.postDelayed(SAMPLE, SAMPLE_MS);
        } else {
            sHandler.removeCallbacks(SAMPLE);
        }
    }

    private static void finish(Context c) {
        final SharedPreferences p = prefs(c);
        final int from = p.getInt(P_SES_LEVEL, 100);
        final double mah = p.getFloat(P_SES_UAH, 0f) / 1000.0;
        final double share = (100 - from) / 100.0;
        final int design = designMah();
        stopSession(c, "full");
        if (share < 0.7 || mah <= 0) return;
        final int capacity = (int) Math.round(mah / share);
        final int health = (int) Math.round(capacity * 100.0 / design);
        // A reading far off is a bad one (a charger that came and went, a stuck gauge).
        if (health < 40 || health > 115) {
            Log.w(TAG, "Capacity measurement thrown away: " + capacity + " mAh of " + design);
            return;
        }
        p.edit().putInt(P_MEAS_PCT, Math.min(100, health)).putInt(P_MEAS_MAH, capacity)
                .putLong(P_MEAS_AT, System.currentTimeMillis()).apply();
        Log.i(TAG, "Measured capacity " + capacity + " mAh of " + design + " (" + health + "%)");
    }
}
