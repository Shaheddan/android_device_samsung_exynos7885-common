/*
 * SPDX-FileCopyrightText: 2023-2025 The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.settings.exynos;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.BatteryManager;
import android.os.BatteryStatsManager;
import android.os.BatteryUsageStats;
import android.text.format.DateFormat;
import android.text.format.DateUtils;
import android.util.Log;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;

/**
 * Charging control (limit, automatic schedule, custom schedule) for ROMs without the
 * Lineage SDK's health service.
 *
 * This is LineageOS's ChargingControlController with its Toggle provider and notification,
 * moved into this app: same modes, same defaults, same 80 % / time-to-full logic, same
 * "Cancel" action. The HAL call that turned charging on and off becomes a write to the
 * battery driver's hmt_ta_charge node (ChargerNode), which is what the health HAL wrote
 * on these phones anyway, so charging is held in bypass exactly as before.
 *
 * Settings live in this app's device protected preferences instead of LineageSettings.
 */
final class ChargingControl {

    private static final String TAG = "ExynosCharging";

    static final int MODE_NONE = 0;
    static final int MODE_AUTO = 1;
    static final int MODE_MANUAL = 2;
    static final int MODE_LIMIT = 3;

    private static final String KEY_ENABLED = "cc_enabled";
    private static final String KEY_MODE = "cc_mode";
    private static final String KEY_LIMIT = "cc_limit";
    private static final String KEY_START = "cc_start_time";
    private static final String KEY_TARGET = "cc_target_time";

    // LineageOS's defaults (lineage-sdk config.xml)
    private static final boolean DEFAULT_ENABLED = false;
    private static final int DEFAULT_MODE = MODE_AUTO;
    private static final int DEFAULT_LIMIT = 80;
    private static final int DEFAULT_START_TIME = 22 * 3600;
    private static final int DEFAULT_TARGET_TIME = 6 * 3600;
    private static final long TIME_MARGIN_MS = 30 * DateUtils.MINUTE_IN_MILLIS;
    // The node is a true bypass: the phone runs off the charger while charging is held, so
    // the level stays put and one percent is enough of a margin.
    private static final int LIMIT_MARGIN = 1;
    // Schedules only hold charging once the battery is past this level.
    private static final int CHARGE_CTRL_MIN_LEVEL = 80;

    private static final int NOTIFICATION_ID = 1000;
    private static final String CHANNEL_ID = "ExynosChargingControl";
    private static final String ACTION_CANCEL_ONCE =
            "org.lineageos.settings.exynos.CHARGING_CONTROL_CANCEL_ONCE";

    private enum Stage { NONE, INITIAL, WAITING, CONTINUE }

    private static ChargingControl sInstance;

    private final Context mContext;
    private final SharedPreferences mPrefs;
    private final NotificationManager mNotificationManager;

    private boolean mStarted;
    private boolean mIsEnabled;
    private float mBatteryPct;
    private boolean mIsPowerConnected;
    private boolean mIsControlCancelledOnce;
    private boolean mProviderEnabled;

    // Toggle provider state
    private boolean mIsLimitSet;
    private long mSavedTargetTime;
    private long mEstimatedFullTime;
    private Stage mStage = Stage.NONE;

    // Notification state
    private boolean mIsNotificationPosted;
    private boolean mIsDoneNotification;

    private BroadcastReceiver mBattReceiver;
    private BroadcastReceiver mAlarmReceiver;
    private BroadcastReceiver mDisconnectReceiver;

    static synchronized ChargingControl get(Context context) {
        if (sInstance == null) {
            sInstance = new ChargingControl(context.getApplicationContext());
        }
        return sInstance;
    }

    private ChargingControl(Context context) {
        mContext = context;
        mPrefs = BypassService.prefs(context);
        mNotificationManager = context.getSystemService(NotificationManager.class);
    }

    static boolean isSupported() {
        return ChargerNode.isBypassSupported();
    }

    /** Called once when the app starts (it is persistent, so at every boot). */
    void start() {
        if (mStarted || !isSupported()) return;
        mStarted = true;
        mContext.registerReceiver(new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                setChargingCancelledOnce();
            }
        }, new IntentFilter(ACTION_CANCEL_ONCE), Context.RECEIVER_NOT_EXPORTED);
        handleSettingChange();
    }

    // ---- settings ---------------------------------------------------------------------

    boolean isEnabled() {
        return mPrefs.getBoolean(KEY_ENABLED, DEFAULT_ENABLED);
    }

    void setEnabled(boolean enabled) {
        mPrefs.edit().putBoolean(KEY_ENABLED, enabled).commit();
        handleSettingChange();
    }

    int getMode() {
        final int mode = mPrefs.getInt(KEY_MODE, DEFAULT_MODE);
        return mode < MODE_NONE || mode > MODE_LIMIT ? DEFAULT_MODE : mode;
    }

    void setMode(int mode) {
        if (mode < MODE_NONE || mode > MODE_LIMIT) return;
        mPrefs.edit().putInt(KEY_MODE, mode).commit();
        handleSettingChange();
    }

    int getLimit() {
        return mPrefs.getInt(KEY_LIMIT, DEFAULT_LIMIT);
    }

    void setLimit(int limit) {
        if (limit < 0 || limit > 100) return;
        mPrefs.edit().putInt(KEY_LIMIT, limit).commit();
        handleSettingChange();
    }

    int getStartTime() {
        return mPrefs.getInt(KEY_START, DEFAULT_START_TIME);
    }

    void setStartTime(int secondOfDay) {
        if (secondOfDay < 0 || secondOfDay > 24 * 3600) return;
        mPrefs.edit().putInt(KEY_START, secondOfDay).commit();
        handleSettingChange();
    }

    int getTargetTime() {
        return mPrefs.getInt(KEY_TARGET, DEFAULT_TARGET_TIME);
    }

    void setTargetTime(int secondOfDay) {
        if (secondOfDay < 0 || secondOfDay > 24 * 3600) return;
        mPrefs.edit().putInt(KEY_TARGET, secondOfDay).commit();
        handleSettingChange();
    }

    // ---- controller -------------------------------------------------------------------

    private void handleSettingChange() {
        if (!mStarted) return;
        if (mIsEnabled != isEnabled()) {
            mIsEnabled = isEnabled();
            if (mIsEnabled) {
                watchBattery(true);
                Log.i(TAG, "Enabled charging control, start monitoring battery");
            } else {
                watchBattery(false);
                Log.i(TAG, "Disabled charging control, stop monitoring battery");
            }
        }
        resetInternalState();
        updateBatteryInfo(mContext.registerReceiver(null,
                new IntentFilter(Intent.ACTION_BATTERY_CHANGED)));
        updateChargeControl();
    }

    private void watchBattery(boolean watch) {
        if (mBattReceiver != null) {
            mContext.unregisterReceiver(mBattReceiver);
            mBattReceiver = null;
        }
        if (!watch) return;
        mBattReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                updateBatteryInfo(intent);
                updateChargeControl();
            }
        };
        mContext.registerReceiver(mBattReceiver,
                new IntentFilter(Intent.ACTION_BATTERY_CHANGED), Context.RECEIVER_EXPORTED);
    }

    private void updateBatteryInfo(Intent intent) {
        if (intent == null) return;
        final int status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        final int plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
        if (status == BatteryManager.BATTERY_STATUS_FULL) {
            mIsControlCancelledOnce = false;
        }
        mIsPowerConnected = plugged != 0 || (status != BatteryManager.BATTERY_STATUS_DISCHARGING
                && status != BatteryManager.BATTERY_STATUS_UNKNOWN);
        if (!mIsPowerConnected) {
            // Cable out: start over next time, as the stock service did.
            mIsControlCancelledOnce = false;
            resetProvider();
            cancelNotification();
        }
        final int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        final int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
        if (level == -1 || scale == -1) return;
        mBatteryPct = level * 100 / (float) scale;
    }

    private void resetInternalState() {
        mIsControlCancelledOnce = false;
        cancelNotification();
        resetProvider();
    }

    private void setChargingCancelledOnce() {
        mIsControlCancelledOnce = true;
        disableProvider();
        cancelNotification();
    }

    private void updateChargeControl() {
        if (!isEnabled() || mIsControlCancelledOnce || !mIsPowerConnected) {
            disableProvider();
            cancelNotification();
            watchAlarm(false);
            return;
        }

        final int mode = getMode();
        enableProvider();

        if (mode == MODE_LIMIT) {
            final int limit = getLimit();
            if (onBatteryChanged(mBatteryPct, limit)) {
                postNotification(null, limit, mBatteryPct >= limit);
            }
        } else if (mode == MODE_AUTO || mode == MODE_MANUAL) {
            final long[] times = getChargeTime(mode);
            if (times != null) {
                if (onBatteryChanged(mBatteryPct, times[0], times[1])) {
                    postNotification(times[1], 0, mBatteryPct == 100);
                } else {
                    cancelNotification();
                }
            }
        }

        watchAlarm(mode == MODE_AUTO);
    }

    private void watchAlarm(boolean watch) {
        if (watch && mAlarmReceiver == null) {
            mAlarmReceiver = new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    Log.i(TAG, "Alarm changed, update charge times");
                    updateChargeControl();
                }
            };
            mContext.registerReceiver(mAlarmReceiver,
                    new IntentFilter(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED),
                    Context.RECEIVER_EXPORTED);
        } else if (!watch && mAlarmReceiver != null) {
            mContext.unregisterReceiver(mAlarmReceiver);
            mAlarmReceiver = null;
        }
    }

    /** @return {start, target} in ms, or null when there is nothing to plan for */
    private long[] getChargeTime(int mode) {
        final long currentTime = System.currentTimeMillis();
        long targetTime;
        long startTime;

        if (mode == MODE_AUTO) {
            // The next alarm is the target, as in stock: charging starts 9 hours before it.
            final AlarmManager am = mContext.getSystemService(AlarmManager.class);
            final AlarmManager.AlarmClockInfo alarm = am != null ? am.getNextAlarmClock() : null;
            if (alarm == null) {
                Log.w(TAG, "No alarm found, auto charging control has no effect");
                cancelNotification();
                return null;
            }
            targetTime = alarm.getTriggerTime();
            startTime = targetTime - DateUtils.HOUR_IN_MILLIS * 9;
        } else {
            startTime = millisFromSecondOfDay(getStartTime());
            targetTime = millisFromSecondOfDay(getTargetTime());
            if (startTime > targetTime) {
                if (currentTime > targetTime) {
                    targetTime += DateUtils.DAY_IN_MILLIS;
                } else {
                    startTime -= DateUtils.DAY_IN_MILLIS;
                }
            } else if (currentTime >= targetTime) {
                startTime += DateUtils.DAY_IN_MILLIS;
                targetTime += DateUtils.DAY_IN_MILLIS;
            }
        }
        return new long[] { startTime, targetTime };
    }

    private static long millisFromSecondOfDay(int secondOfDay) {
        return ZonedDateTime.of(LocalDate.now(), LocalTime.ofSecondOfDay(
                Math.min(secondOfDay, 24 * 3600 - 1)), ZoneId.systemDefault())
                .toInstant().toEpochMilli();
    }

    // ---- toggle provider (hmt_ta_charge) ----------------------------------------------

    private void enableProvider() {
        if (mProviderEnabled) return;
        mProviderEnabled = true;
        resetProvider();
    }

    private void disableProvider() {
        if (!mProviderEnabled) return;
        mProviderEnabled = false;
        resetProvider();
    }

    private void resetProvider() {
        mIsLimitSet = false;
        mSavedTargetTime = 0;
        mEstimatedFullTime = 0;
        mStage = Stage.NONE;
        setChargingEnabled(true);
    }

    /** Limit mode. @return whether to show the notification */
    private boolean onBatteryChanged(float currentPct, int targetPct) {
        if (!mProviderEnabled) return false;
        mIsLimitSet = mIsLimitSet ? currentPct >= targetPct - LIMIT_MARGIN
                : currentPct >= targetPct;
        return setChargingEnabled(!mIsLimitSet);
    }

    /** Schedules. @return whether to show the notification */
    private boolean onBatteryChanged(float batteryPct, long startTime, long targetTime) {
        if (!mProviderEnabled) return false;
        mStage = nextStage(batteryPct, startTime, targetTime);
        switch (mStage) {
            case INITIAL:
            case CONTINUE:
                return setChargingEnabled(true);
            case WAITING:
                return setChargingEnabled(false);
            default:
                setChargingEnabled(true);
                return false;
        }
    }

    private Stage nextStage(float batteryPct, long startTime, long targetTime) {
        final long currentTime = System.currentTimeMillis();
        Stage stage = mStage;
        final Intent battery = mContext.registerReceiver(null,
                new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        final boolean plugged = battery != null
                && battery.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1) != 0;

        if (startTime > currentTime && stage != Stage.CONTINUE) {
            return Stage.NONE;      // not in the time frame yet
        }
        if (mSavedTargetTime != targetTime
                && (mSavedTargetTime == 0 || mSavedTargetTime >= currentTime)) {
            mSavedTargetTime = targetTime;
            stage = Stage.INITIAL;
        }

        long remaining = -1;
        final BatteryStatsManager bsm = mContext.getSystemService(BatteryStatsManager.class);
        if (bsm != null) {
            try (BatteryUsageStats stats = bsm.getBatteryUsageStats()) {
                remaining = stats.getChargeTimeRemainingMs();
            } catch (Exception e) {
                Log.w(TAG, "No charge time estimate", e);
            }
        }
        if (remaining != -1) remaining += TIME_MARGIN_MS;
        final long deltaTime = targetTime - currentTime;

        switch (stage) {
            case NONE:
            case INITIAL:
                if (!plugged || batteryPct < CHARGE_CTRL_MIN_LEVEL || remaining == -1) {
                    return Stage.INITIAL;
                } else if (deltaTime > remaining) {
                    mEstimatedFullTime = remaining;
                    return Stage.WAITING;
                }
                return Stage.CONTINUE;
            case WAITING:
                return deltaTime <= mEstimatedFullTime ? Stage.CONTINUE : Stage.WAITING;
            case CONTINUE:
                return plugged ? Stage.CONTINUE : Stage.INITIAL;
        }
        return Stage.NONE;
    }

    private boolean setChargingEnabled(boolean enabled) {
        // "Bypass now" owns the node while it is on; leave it alone.
        if (BypassService.isBypassNow(mContext)) return true;
        final Boolean paused = ChargerNode.isPaused();
        if (paused != null && paused == !enabled) return true;
        return ChargerNode.setPaused(!enabled);
    }

    // ---- notification -----------------------------------------------------------------

    private void postNotification(Long targetTime, int limit, boolean done) {
        if (mIsNotificationPosted && mIsDoneNotification == done) return;
        if (mIsNotificationPosted) cancelNotification();

        final String message;
        if (done) {
            message = targetTime != null
                    ? mContext.getString(R.string.cc_notification_target_reached)
                    : mContext.getString(R.string.cc_notification_limit_reached, limit);
        } else {
            message = targetTime != null
                    ? mContext.getString(R.string.cc_notification_target,
                            DateFormat.getTimeFormat(mContext).format(targetTime))
                    : mContext.getString(R.string.cc_notification_limit, limit);
        }

        final Intent page = new Intent(mContext, ChargingActivity.class)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        final Notification.Builder builder = new Notification.Builder(mContext, CHANNEL_ID)
                .setContentTitle(mContext.getString(R.string.cc_notification_title))
                .setContentText(message)
                .setContentIntent(PendingIntent.getActivity(mContext, 0, page,
                        PendingIntent.FLAG_IMMUTABLE))
                .setSmallIcon(R.drawable.ic_charging_control)
                .setOngoing(!done);
        // Stock offers "Cancel" while it is holding, and on the limit once it is reached.
        if (!done || targetTime == null) {
            final Intent cancel = new Intent(ACTION_CANCEL_ONCE).setPackage(
                    mContext.getPackageName());
            builder.addAction(R.drawable.ic_charging_control,
                    mContext.getString(R.string.cc_notification_cancel_once),
                    PendingIntent.getBroadcast(mContext, 0, cancel,
                            PendingIntent.FLAG_IMMUTABLE));
        }

        if (mNotificationManager.getNotificationChannel(CHANNEL_ID) == null) {
            final NotificationChannel channel = new NotificationChannel(CHANNEL_ID,
                    mContext.getString(R.string.cc_notification_channel),
                    NotificationManager.IMPORTANCE_LOW);
            channel.setBlockable(true);
            mNotificationManager.createNotificationChannel(channel);
        }
        mNotificationManager.notify(NOTIFICATION_ID, builder.build());
        mIsNotificationPosted = true;
        mIsDoneNotification = done;
    }

    private void cancelNotification() {
        mNotificationManager.cancel(NOTIFICATION_ID);
        mIsNotificationPosted = false;
    }
}
