/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.settings.exynos;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;

/**
 * The summaries of the Battery health, Extreme Charging Mode and Charging optimisation
 * entries in Settings > Battery (the Settings patch asks with the entry's key as arg).
 */
public class BatterySummaryProvider extends ContentProvider {

    private static final String METHOD_GET_DYNAMIC_SUMMARY = "getDynamicSummary";
    private static final String KEY_SUMMARY = "com.android.settings.summary";

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Bundle call(String method, String uri, Bundle extras) {
        if (!METHOD_GET_DYNAMIC_SUMMARY.equals(method)) return null;
        final String summary;
        if ("battery_health".equals(uri)) {
            summary = BatteryHealth.summary(getContext());
        } else if ("extreme_charging".equals(uri)) {
            summary = ExtremeCharging.summary(getContext());
        } else if ("device_charging".equals(uri)) {
            summary = chargingSummary();
        } else {
            return null;
        }
        final Bundle bundle = new Bundle();
        bundle.putString(KEY_SUMMARY, summary);
        return bundle;
    }

    /** Bypass now / Off / Limit to 80% / Automatic schedule / Custom schedule. */
    private String chargingSummary() {
        if (BypassService.isBypassNow(getContext())) return getContext().getString(R.string.chg_summary_bypass);
        final ChargingEngine e = new ChargingEngine(getContext());
        if (!e.isControlSupported() || !e.isEnabled()) return getContext().getString(R.string.chg_summary_off);
        switch (e.getMode()) {
            case ChargingEngine.MODE_LIMIT:
                return getContext().getString(R.string.chg_summary_limit, e.getLimit());
            case ChargingEngine.MODE_AUTO:
                return getContext().getString(R.string.chg_summary_auto);
            default:
                return getContext().getString(R.string.chg_summary_custom);
        }
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs,
            String sortOrder) {
        return null;
    }

    @Override
    public String getType(Uri uri) {
        return null;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }
}
