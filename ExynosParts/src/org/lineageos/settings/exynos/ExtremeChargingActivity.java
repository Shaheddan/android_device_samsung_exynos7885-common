/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.settings.exynos;

import android.app.StatusBarManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.ContentObserver;
import android.graphics.drawable.Icon;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Settings > Battery > Extreme Charging Mode. See ExtremeCharging. */
public class ExtremeChargingActivity extends PageActivity {

    private ExtremeArt mArt;
    private TextView mButton, mState;

    private final BroadcastReceiver mBattery = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            update(intent);
        }
    };

    private final ContentObserver mObserver = new ContentObserver(new Handler(Looper.getMainLooper())) {
        @Override
        public void onChange(boolean selfChange) {
            update(ExtremeCharging.battery(ExtremeChargingActivity.this));
        }
    };

    @Override
    protected int titleRes() {
        return R.string.extreme_title;
    }

    @Override
    protected void buildContent() {
        final LinearLayout hero = hero();
        hero.setPadding(dp(8), dp(8), dp(8), dp(8));
        hero.setBackground(shape(Ver.SEVENTEEN ? mC.card : mC.cardHigh, dp(Ver.SEVENTEEN ? 36 : 32)));
        mArt = new ExtremeArt(this, mC);
        hero.addView(mArt, lp(MATCH, dp(210)));
        mContent.addView(hero);

        final TextView about = text(16, mC.onSurface, 400, 100f);
        about.setText(R.string.extreme_about);
        about.setLineSpacing(dp(3), 1f);
        about.setPadding(dp(24), dp(20), dp(24), dp(18));
        mContent.addView(about);

        mState = text(14, mC.onSurfaceVariant, 500, 100f);
        mState.setGravity(Gravity.CENTER);
        mContent.addView(mState, lpMargins(MATCH, WRAP, 24, 0, 24, 10));
        mButton = button(mC.primary, mC.onPrimary);
        final LinearLayout.LayoutParams bp = lpMargins(WRAP, dp(52), 0, 0, 0, 8);
        bp.gravity = Gravity.CENTER_HORIZONTAL;
        mContent.addView(mButton, bp);
        mButton.setOnClickListener(v -> {
            ExtremeCharging.set(this, !ExtremeCharging.isOn(this));
            update(ExtremeCharging.battery(this));
        });

        final TextView what = text(14.5f, mC.onSurfaceVariant, 400, 100f);
        what.setText(R.string.extreme_what_body);
        what.setLineSpacing(dp(3), 1f);
        mContent.addView(expandable(R.string.extreme_what, what, false));

        // Quick Settings: offer to add the tile.
        final LinearLayout tileRow = new LinearLayout(this);
        tileRow.setGravity(Gravity.CENTER_VERTICAL);
        tileRow.setBackground(ripple(shape(mC.card, dp(28)), dp(28)));
        tileRow.setPadding(dp(20), dp(16), dp(20), dp(16));
        final LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        final TextView tt = text(17, mC.onSurface, Ver.SEVENTEEN ? 600 : 500, 100f);
        tt.setText(R.string.extreme_tile_add);
        final TextView ts = text(14, mC.onSurfaceVariant, 400, 100f);
        ts.setText(R.string.extreme_tile_add_summary);
        col.addView(tt);
        col.addView(ts);
        tileRow.addView(col, new LinearLayout.LayoutParams(0, WRAP, 1f));
        tileRow.setOnClickListener(v -> addTile());
        mContent.addView(tileRow, lpMargins(MATCH, WRAP, 16, 12, 16, 0));

        mContent.addView(footer(getString(R.string.extreme_footer)));
    }

    private void addTile() {
        final StatusBarManager sbm = getSystemService(StatusBarManager.class);
        if (sbm == null) return;
        sbm.requestAddTileService(new ComponentName(this, ExtremeChargingTile.class),
                getString(R.string.extreme_tile),
                Icon.createWithResource(this, R.drawable.ic_qs_extreme), getMainExecutor(), r -> { });
    }

    @Override
    protected void onResume() {
        super.onResume();
        final Intent b = registerReceiver(mBattery, new IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                Context.RECEIVER_EXPORTED);
        getContentResolver().registerContentObserver(
                Settings.Global.getUriFor(ExtremeCharging.SETTING), false, mObserver);
        update(b);
    }

    @Override
    protected void onPause() {
        unregisterReceiver(mBattery);
        getContentResolver().unregisterContentObserver(mObserver);
        super.onPause();
    }

    private void update(Intent b) {
        final boolean on = ExtremeCharging.isOn(this);
        final int reason = ExtremeCharging.reason(this, b);
        mArt.set(Math.max(0, ExtremeCharging.level(b)), on);
        final boolean enabled = on || reason == ExtremeCharging.OK;
        if (on) {
            mButton.setText(R.string.extreme_turn_off);
            mState.setText(R.string.extreme_state_on);
        } else {
            mButton.setText(R.string.extreme_turn_on);
            switch (reason) {
                case ExtremeCharging.NO_CHARGER: mState.setText(R.string.extreme_need_charger); break;
                case ExtremeCharging.BYPASS: mState.setText(R.string.extreme_need_no_bypass); break;
                case ExtremeCharging.TOO_HIGH: mState.setText(R.string.extreme_need_below); break;
                default: mState.setText(R.string.extreme_state_ready);
            }
        }
        final int bg = on ? mC.secondaryContainer : enabled ? mC.primary
                : PerfWidgets.withAlpha(mC.onSurface, 0.12f);
        final int fg = on ? mC.onSecondaryContainer : enabled ? mC.onPrimary
                : PerfWidgets.withAlpha(mC.onSurface, 0.38f);
        final float r = dp(Ver.SEVENTEEN ? 16 : 28);
        mButton.setBackground(ripple(shape(bg, r), r));
        mButton.setTextColor(fg);
        mButton.setEnabled(enabled);
    }
}
