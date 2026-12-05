/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.settings.exynos;

import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Game Mode > Notifications and Game Mode > Calls: a picture of what turns up over a game
 * with the option that is picked, then the options. Android 15/16 rows with a radio button
 * (the secondary container when picked); Android 17 rows with a tick box and a
 * primary-to-tertiary bar on the picked one.
 */
public class GameChoiceActivity extends PageActivity {

    static final String EXTRA_KIND = "kind";
    static final String KIND_NOTIFICATIONS = "notifications", KIND_CALLS = "calls";

    private boolean mNotifications;
    private String[] mOptions;
    private GameArt.Pic mPic;
    private Row[] mRows;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        mNotifications = !KIND_CALLS.equals(getIntent().getStringExtra(EXTRA_KIND));
        mOptions = mNotifications ? GameMode.NOTIFS : GameMode.CALL_MODES;
        super.onCreate(savedInstanceState);
    }

    @Override
    protected int titleRes() {
        return mNotifications ? R.string.gm_notif : R.string.gm_calls;
    }

    private String current() {
        return mNotifications ? GameMode.notifications(this) : GameMode.calls(this);
    }

    @Override
    protected void buildContent() {
        final LinearLayout hero = hero();
        hero.setPadding(0, 0, 0, 0);
        mPic = new GameArt.Pic(this, mC, mNotifications ? GameArt.Pic.NOTIFICATIONS : GameArt.Pic.CALLS);
        hero.addView(mPic, lp(MATCH, dp(170)));
        mContent.addView(hero);

        final LinearLayout group = new LinearLayout(this);
        group.setOrientation(LinearLayout.VERTICAL);
        mRows = new Row[mOptions.length];
        for (int i = 0; i < mOptions.length; i++) {
            mRows[i] = new Row(mOptions[i], i);
            group.addView(mRows[i].view, lpMargins(MATCH, WRAP, 0, i == 0 ? 0 : 2, 0, 0));
        }
        mContent.addView(group, lpMargins(MATCH, WRAP, 16, 12, 16, 0));
        mContent.addView(footer(getString(R.string.gm_choice_footer)));
        update(false);
    }

    private void pick(String value) {
        if (value.equals(current())) return;
        GameMode.setChoice(this, mNotifications ? GameMode.NOTIFICATIONS : GameMode.CALLS, value);
        update(true);
    }

    private void update(boolean animated) {
        final String cur = current();
        mPic.setChoice(cur);
        for (Row r : mRows) r.update(r.value.equals(cur), animated);
    }

    private final class Row {
        final String value;
        final int index;
        final FrameLayout view;
        final GradientDrawable bg = new GradientDrawable();
        final TextView title, desc;
        final PerfWidgets.Radio radio;
        final View bar;
        Boolean selected;

        Row(String value, int index) {
            this.value = value;
            this.index = index;
            view = new FrameLayout(GameChoiceActivity.this);
            view.setBackground(ripple(bg, dp(24)));
            final LinearLayout line = new LinearLayout(GameChoiceActivity.this);
            line.setGravity(Gravity.CENTER_VERTICAL);
            line.setPadding(dp(20), dp(16), dp(20), dp(16));
            line.setMinimumHeight(dp(72));
            final LinearLayout col = new LinearLayout(GameChoiceActivity.this);
            col.setOrientation(LinearLayout.VERTICAL);
            title = text(17, mC.onSurface, Ver.SEVENTEEN ? 550 : 500, 100f);
            title.setText(mNotifications ? GameMode.notifTitle(value) : GameMode.callsTitle(value));
            col.addView(title);
            desc = text(14, mC.onSurfaceVariant, 400, 100f);
            desc.setText(mNotifications ? GameMode.notifDesc(value) : GameMode.callsDesc(value));
            desc.setPadding(0, dp(2), 0, 0);
            col.addView(desc);
            line.addView(col, new LinearLayout.LayoutParams(0, WRAP, 1f));
            radio = new PerfWidgets.Radio(GameChoiceActivity.this);
            radio.setColors(mC.onSurfaceVariant, mC.primary);
            final LinearLayout.LayoutParams rlp = lp(dp(20), dp(20));
            rlp.setMarginStart(dp(12));
            line.addView(radio, rlp);
            view.addView(line, new FrameLayout.LayoutParams(MATCH, WRAP));
            // Android 17: a short primary-to-tertiary bar marks the picked row
            bar = new View(GameChoiceActivity.this);
            final GradientDrawable bd = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[] {mC.primary, mC.tertiary});
            bd.setCornerRadius(dp(2));
            bar.setBackground(bd);
            final FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(dp(4), MATCH, Gravity.START);
            bp.setMargins(0, dp(18), 0, dp(18));
            view.addView(bar, bp);
            bar.setVisibility(View.GONE);
            view.setOnClickListener(v -> pick(value));
        }

        void update(boolean sel, boolean animated) {
            final float big = dp(24), small = dp(4), r = sel ? big : small;
            final float top = index == 0 ? big : r, bottom = index == mOptions.length - 1 ? big : r;
            if (Ver.SEVENTEEN) {
                bg.setColor(sel ? GameArt.mix(mC.card, mC.primary, 0.12f) : mC.card);
                bg.setCornerRadii(new float[] {top, top, top, top, bottom, bottom, bottom, bottom});
                title.setTextColor(mC.onSurface);
                desc.setTextColor(mC.onSurfaceVariant);
                bar.setVisibility(sel ? View.VISIBLE : View.GONE);
            } else {
                bg.setColor(sel ? mC.secondaryContainer : mC.card);
                bg.setCornerRadii(new float[] {top, top, top, top, bottom, bottom, bottom, bottom});
                title.setTextColor(sel ? mC.onSecondaryContainer : mC.onSurface);
                desc.setTextColor(sel ? mC.onSecondaryContainer : mC.onSurfaceVariant);
            }
            if (selected == null || selected != sel) {
                radio.setChecked(sel, animated && selected != null);
                selected = sel;
            }
            view.setSelected(sel);
        }
    }
}
