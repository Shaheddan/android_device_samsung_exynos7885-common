/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.settings.exynos;

import android.text.format.DateFormat;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.NumberFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Settings > Battery > Battery health: the battery's measured health, where the number
 * comes from, its charge cycles and age (see BatteryHealth), and a few tips.
 */
public class BatteryHealthActivity extends PageActivity {

    private HealthArt.Badge mBadge;
    private HealthArt.CapacityBar mBar;
    private TextView mStatus, mStatusBody, mBig, mSource;
    private LinearLayout mFacts;

    @Override
    protected int titleRes() {
        return R.string.health_title;
    }

    @Override
    protected void buildContent() {
        final LinearLayout hero = hero();
        mBadge = new HealthArt.Badge(this, mC.night);
        hero.addView(mBadge, lp(MATCH, dp(190)));
        mStatus = text(30, mC.onSurface, Ver.SEVENTEEN ? 650 : 400, 100f);
        mStatus.setGravity(Gravity.CENTER);
        hero.addView(mStatus, lpMargins(WRAP, WRAP, 0, 2, 0, 0));
        mStatusBody = text(15, mC.onSurfaceVariant, 400, 100f);
        mStatusBody.setGravity(Gravity.CENTER);
        mStatusBody.setLineSpacing(dp(2), 1f);
        hero.addView(mStatusBody, lpMargins(WRAP, WRAP, 0, 8, 0, 0));
        mContent.addView(hero);

        // Capacity, where it comes from, and the other numbers.
        final LinearLayout cap = new LinearLayout(this);
        cap.setOrientation(LinearLayout.VERTICAL);
        final LinearLayout line = new LinearLayout(this);
        line.setGravity(Gravity.BOTTOM);
        mBig = text(44, mC.onSurface, Ver.SEVENTEEN ? 650 : 400, 100f);
        mBig.setFontFeatureSettings("tnum");
        line.addView(mBig);
        final TextView pct = text(20, mC.onSurface, 400, 100f);
        pct.setText("%");
        pct.setPadding(dp(6), 0, 0, dp(8));
        line.addView(pct, new LinearLayout.LayoutParams(0, WRAP, 1f));
        cap.addView(line, lpMargins(MATCH, WRAP, 0, 4, 0, 0));
        mBar = new HealthArt.CapacityBar(this, mC.night);
        cap.addView(mBar, lpMargins(MATCH, dp(30), 0, 6, 0, 0));
        mSource = text(13.5f, mC.onSurfaceVariant, 400, 100f);
        mSource.setLineSpacing(dp(2), 1f);
        cap.addView(mSource, lpMargins(MATCH, WRAP, 0, 8, 0, 6));
        mFacts = new LinearLayout(this);
        mFacts.setOrientation(LinearLayout.VERTICAL);
        cap.addView(mFacts, lp(MATCH, WRAP));
        mContent.addView(expandable(R.string.health_capacity, cap, true));

        final TextView tips = text(14.5f, mC.onSurfaceVariant, 400, 100f);
        tips.setText(R.string.health_tips_body);
        tips.setLineSpacing(dp(3), 1f);
        mContent.addView(expandable(R.string.health_tips, tips, false));

        mContent.addView(footer(getString(R.string.health_footer)));
    }

    @Override
    protected void onResume() {
        super.onResume();
        update();
    }

    private String date(long ms, boolean day) {
        final String skeleton = day ? "dMMMyyyy" : "MMMMyyyy";
        return DateFormat.format(DateFormat.getBestDateTimePattern(Locale.getDefault(), skeleton),
                new Date(ms)).toString();
    }

    private void update() {
        final BatteryHealth.Info i = BatteryHealth.read(this);
        final int band = BatteryHealth.band(i.health);
        mBadge.setHealth(i.health);
        final int[] col = BatteryHealth.colors(i.health, mC.night);
        final int[] words = {R.string.health_normal, R.string.health_reduced, R.string.health_replace};
        final int[] bodies = {R.string.health_normal_body, R.string.health_reduced_body,
                R.string.health_replace_body};
        if (band < 0) {
            mStatus.setText(R.string.health_unknown);
            mStatus.setTextColor(mC.onSurface);
            mStatusBody.setText(R.string.health_unknown_body);
            mBig.setText("–");
        } else {
            mStatus.setText(words[band]);
            mStatus.setTextColor(col[0]);
            mStatusBody.setText(getString(bodies[band]) + "\n"
                    + getString(R.string.health_holds, i.health));
            mBig.setText(String.valueOf(i.health));
        }
        mBar.set(i.health, mC.night ? mC.cardHigh : PerfWidgets.withAlpha(mC.onSurface, 0.1f),
                mC.onSurfaceVariant);

        // Where the number comes from.
        String source;
        switch (i.source) {
            case BatteryHealth.SRC_PHONE:
                source = getString(R.string.health_src_phone, date(i.measuredAt, true),
                        NumberFormat.getInstance().format(i.capacityMah),
                        NumberFormat.getInstance().format(i.designMah));
                break;
            case BatteryHealth.SRC_SAMSUNG:
                source = getString(R.string.health_src_samsung, date(i.measuredAt, true));
                break;
            case BatteryHealth.SRC_GAUGE:
                source = getString(R.string.health_src_gauge);
                break;
            default:
                source = "";
        }
        source = (source.isEmpty() ? "" : source + " ") + (i.measuring
                ? getString(R.string.health_measuring, i.measuringFrom)
                : getString(R.string.health_how_measured));
        mSource.setText(source);

        mFacts.removeAllViews();
        final String rom = String.format(Locale.getDefault(), "%.0f", Math.floor(i.romCycles));
        if (i.samsungCycles >= 0) {
            mFacts.addView(keyValue(getString(R.string.health_cycles), getString(
                    R.string.health_cycles_value, i.samsungCycles, date(i.samsungCyclesAt, false), rom)));
        } else {
            mFacts.addView(keyValue(getString(R.string.health_cycles), getString(
                    R.string.health_cycles_rom, rom, date(i.romCyclesSince, false))));
        }
        if (i.madeAt > 0) {
            mFacts.addView(keyValue(getString(R.string.health_made), date(i.madeAt, false)));
        }
        if (i.cableCount >= 0) {
            mFacts.addView(keyValue(getString(R.string.health_cables),
                    NumberFormat.getInstance().format(i.cableCount)));
        }
        mFacts.addView(keyValue(getString(R.string.health_design),
                getString(R.string.health_mah, NumberFormat.getInstance().format(i.designMah))));
    }
}
