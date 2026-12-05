/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.settings.exynos;

import android.content.ComponentName;
import android.content.pm.PackageManager;
import android.database.ContentObserver;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

/**
 * Settings > System > Flashlight (and the Flashlight icon in the app drawer): the rear
 * flashlight on / off and its five levels. A level can be picked any time; the HAL keeps
 * it, and the Quick Settings flashlight uses it too. Only Quick Settings can turn off a
 * flashlight it turned on. Leaving the page turns off a flashlight turned on here.
 */
public class FlashActivity extends PageActivity {

    private static final String LAUNCHER = "org.lineageos.settings.exynos.FlashLauncher";

    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private final ContentObserver mQsObserver = new ContentObserver(mHandler) {
        @Override
        public void onChange(boolean selfChange) {
            // FlashControl puts the saved level back ~25 ms after Quick Settings turns the
            // torch on: read the state after that.
            mHandler.removeCallbacks(mRefresh);
            mHandler.postDelayed(mRefresh, 80);
        }
    };
    private final Runnable mRefresh = () -> refresh(true);

    private Flash.State mState;

    // Android 16 (and 15)
    private FlashArt.Hero16 mHero16;
    private TextView mHeroTitle, mHeroLine, mBarText;
    private LinearLayout mBar;
    private Switch mBarSwitch;
    private final LevelRow[] mRows = new LevelRow[Flash.LEVELS];

    // Android 17
    private FlashArt.Hero17 mHero17;
    private TextView mBig, mName, mLevelLine, mButton;
    private TextView mDetName, mDetDesc, mDetRel;
    private FlashArt.RelBar mRelBar;
    private final TextView[] mSeg = new TextView[Flash.LEVELS];

    private View mQsLine, mUnavailable;

    @Override
    protected int titleRes() {
        return R.string.flash_title;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        mState = Flash.state(this);
        super.onCreate(savedInstanceState);
    }

    @Override
    protected void buildContent() {
        if (Ver.SEVENTEEN) build17(); else build16();

        mContent.addView(header(R.string.flash_shortcut));
        mContent.addView(drawerRow(), lpMargins(MATCH, WRAP, 16, 0, 16, 0));
        mContent.addView(footer(getString(R.string.flash_footer)));
        update(false);
    }

    @Override
    protected void onResume() {
        super.onResume();
        getContentResolver().registerContentObserver(
                Settings.Secure.getUriFor(Settings.Secure.FLASHLIGHT_ENABLED), false, mQsObserver);
        refresh(false);
    }

    @Override
    protected void onPause() {
        getContentResolver().unregisterContentObserver(mQsObserver);
        mHandler.removeCallbacks(mRefresh);
        // Don't leave a flashlight turned on here burning; Quick Settings' own stays.
        final Flash.State s = Flash.state(this);
        if (s.available && s.on && !s.fromQs) Flash.setOn(false);
        super.onPause();
    }

    private void refresh(boolean animated) {
        mState = Flash.state(this);
        update(animated);
    }

    private void turn(boolean on) {
        if (!mState.available || mState.fromQs) {
            update(false);
            return;
        }
        Flash.setOn(on);
        refresh(true);
    }

    private void pick(int level) {
        if (!mState.available || level == mState.level) return;
        Flash.setLevel(level);
        refresh(true);
    }

    // ---- Android 16 (and 15) ---------------------------------------------------------

    private void build16() {
        final LinearLayout hero = hero();
        mHero16 = new FlashArt.Hero16(this, mC);
        hero.addView(mHero16, lp(MATCH, dp(196)));
        mHeroTitle = text(24, mC.onSurface, 400, 100f);
        mHeroTitle.setGravity(Gravity.CENTER);
        hero.addView(mHeroTitle, lp(MATCH, WRAP));
        mHeroLine = text(15, mC.onSurfaceVariant, 400, 100f);
        mHeroLine.setGravity(Gravity.CENTER);
        mHeroLine.setPadding(0, dp(4), 0, 0);
        hero.addView(mHeroLine, lp(MATCH, WRAP));
        mContent.addView(hero);

        // Android 16's main switch: a big pill that takes the primary container when on.
        mBar = new LinearLayout(this);
        mBar.setGravity(Gravity.CENTER_VERTICAL);
        mBar.setMinimumHeight(dp(76));
        mBar.setPadding(dp(26), 0, dp(22), 0);
        mBarText = text(20, mC.onSurface, 500, 100f);
        mBarText.setText(R.string.flash_use);
        mBar.addView(mBarText, new LinearLayout.LayoutParams(0, WRAP, 1f));
        mBarSwitch = new Switch(this);
        mBarSwitch.setClickable(false);
        mBarSwitch.setFocusable(false);
        mBar.addView(mBarSwitch);
        mBar.setOnClickListener(v -> turn(!mState.on));
        mContent.addView(mBar, lpMargins(MATCH, WRAP, 16, 12, 16, 0));

        addNotes();

        mContent.addView(header(R.string.flash_brightness));
        final TextView caption = text(14, mC.onSurfaceVariant, 400, 100f);
        caption.setText(R.string.flash_brightness_caption);
        caption.setLineSpacing(dp(2), 1f);
        caption.setPadding(dp(32), 0, dp(32), dp(12));
        mContent.addView(caption, lp(MATCH, WRAP));
        final LinearLayout group = new LinearLayout(this);
        group.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < Flash.LEVELS; i++) {
            mRows[i] = new LevelRow(i + 1);
            group.addView(mRows[i].view, lpMargins(MATCH, WRAP, 0, i == 0 ? 0 : 2, 0, 0));
        }
        mContent.addView(group, lpMargins(MATCH, WRAP, 16, 0, 16, 0));
    }

    /** One level in the Android 16 list: the same row as a Performance profile. */
    private final class LevelRow {
        final int level;
        final LinearLayout view;
        final GradientDrawable bg = new GradientDrawable();
        final FlashArt.LevelIcon icon;
        final TextView title, desc;
        final PerfWidgets.Pills pills;
        final PerfWidgets.Radio radio;
        Boolean selected;

        LevelRow(int level) {
            this.level = level;
            view = new LinearLayout(FlashActivity.this);
            view.setGravity(Gravity.CENTER_VERTICAL);
            view.setPadding(dp(16), dp(16), dp(20), dp(16));
            view.setMinimumHeight(dp(88));
            view.setBackground(ripple(bg, dp(24)));
            setCorners(false);

            icon = new FlashArt.LevelIcon(FlashActivity.this, level);
            icon.setColors(mC.cardHigh, mC.primary, mC.tertiary, mC.onSurfaceVariant, mC.onSurfaceVariant,
                    mC.onPrimary);
            final LinearLayout.LayoutParams ilp = lp(dp(48), dp(48));
            ilp.setMarginEnd(dp(16));
            view.addView(icon, ilp);

            final LinearLayout col = new LinearLayout(FlashActivity.this);
            col.setOrientation(LinearLayout.VERTICAL);
            title = text(17, mC.onSurface, 550, 100f);
            title.setText(Flash.NAME[level - 1]);
            col.addView(title);
            desc = text(14, mC.onSurfaceVariant, 400, 100f);
            desc.setText(Flash.DESC[level - 1]);
            desc.setPadding(0, dp(2), 0, 0);
            col.addView(desc);
            pills = new PerfWidgets.Pills(FlashActivity.this);
            col.addView(pills, lpMargins(dp(136), dp(6), 0, 8, 0, 2));
            view.addView(col, new LinearLayout.LayoutParams(0, WRAP, 1f));

            radio = new PerfWidgets.Radio(FlashActivity.this);
            radio.setColors(mC.onSurfaceVariant, mC.primary);
            final LinearLayout.LayoutParams rlp = lp(dp(20), dp(20));
            rlp.setMarginStart(dp(12));
            view.addView(radio, rlp);

            view.setContentDescription(getString(Flash.NAME[level - 1]));
            view.setOnClickListener(v -> pick(level));
        }

        void setCorners(boolean sel) {
            final float big = dp(24), small = dp(4), r = sel ? big : small;
            final float top = level == 1 ? big : r, bottom = level == Flash.LEVELS ? big : r;
            bg.setCornerRadii(new float[] {top, top, top, top, bottom, bottom, bottom, bottom});
        }

        void update(boolean sel, boolean animated) {
            bg.setColor(sel ? mC.secondaryContainer : mC.card);
            title.setTextColor(sel ? mC.onSecondaryContainer : mC.onSurface);
            desc.setTextColor(sel ? mC.onSecondaryContainer : mC.onSurfaceVariant);
            pills.set(level, mC.primary, sel ? PerfWidgets.withAlpha(mC.onSecondaryContainer, 0.18f)
                    : (mC.night ? mC.cardHigh : PerfWidgets.withAlpha(mC.onSurface, 0.1f)));
            if (selected == null || selected != sel) {
                icon.setChosen(sel, animated && selected != null);
                radio.setChecked(sel, animated && selected != null);
                setCorners(sel);
                selected = sel;
            }
            view.setSelected(sel);
            view.setEnabled(mState.available);
            view.setAlpha(mState.available ? 1f : 0.5f);
        }
    }

    // ---- Android 17 ------------------------------------------------------------------

    private void build17() {
        final FrameLayout card = new FrameLayout(this);
        card.setBackground(shape(mC.card, dp(36)));
        mHero17 = new FlashArt.Hero17(this, mC);
        mHero17.setOnLevel(this::pick);
        card.addView(mHero17, new FrameLayout.LayoutParams(MATCH, dp(262)));

        final LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        final TextView label = text(14, mC.onSurfaceVariant, 500, 100f);
        label.setText(R.string.flash_title);
        texts.addView(label);
        mBig = text(56, mC.onSurface, 650, 100f);
        mBig.setLetterSpacing(-0.02f);
        mBig.setPadding(0, dp(6), 0, dp(12));
        texts.addView(mBig);
        mName = text(20, mC.onSurface, 600, 100f);
        texts.addView(mName);
        mLevelLine = text(14, mC.onSurfaceVariant, 400, 100f);
        texts.addView(mLevelLine);
        mButton = button(mC.primary, mC.onPrimary);
        mButton.setOnClickListener(v -> turn(!mState.on));
        texts.addView(mButton, lpMargins(WRAP, dp(52), 0, 18, 0, 0));
        final FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(MATCH, WRAP, Gravity.TOP | Gravity.START);
        tlp.setMargins(dp(24), dp(26), dp(130), 0);
        card.addView(texts, tlp);
        mContent.addView(card, lpMargins(MATCH, dp(262), 16, 0, 16, 0));

        addNotes();

        // The picked level: what it's for, how bright next to Dim, and a 1-5 button group.
        final LinearLayout det = new LinearLayout(this);
        det.setOrientation(LinearLayout.VERTICAL);
        det.setBackground(shape(mC.card, dp(30)));
        det.setPadding(dp(22), dp(20), dp(22), dp(20));
        mDetName = text(26, mC.onSurface, 650, 100f);
        det.addView(mDetName);
        mDetDesc = text(14, mC.onSurfaceVariant, 400, 100f);
        mDetDesc.setLineSpacing(dp(2), 1f);
        mDetDesc.setPadding(0, dp(4), 0, 0);
        det.addView(mDetDesc);
        mRelBar = new FlashArt.RelBar(this, mC);
        det.addView(mRelBar, lpMargins(MATCH, dp(30), 0, 16, 0, 2));
        final LinearLayout labels = new LinearLayout(this);
        final TextView rel = text(12, mC.onSurfaceVariant, 400, 100f);
        rel.setText(R.string.flash_rel);
        labels.addView(rel, new LinearLayout.LayoutParams(0, WRAP, 1f));
        mDetRel = text(12, mC.onSurfaceVariant, 500, 100f);
        labels.addView(mDetRel);
        det.addView(labels, lp(MATCH, WRAP));
        final LinearLayout seg = new LinearLayout(this);
        for (int i = 0; i < Flash.LEVELS; i++) {
            final int level = i + 1;
            final TextView b = text(16, mC.onSurfaceVariant, 600, 100f);
            b.setGravity(Gravity.CENTER);
            b.setText(String.valueOf(level));
            b.setContentDescription(getString(Flash.NAME[i]));
            b.setOnClickListener(v -> pick(level));
            final LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, dp(46), 1f);
            if (i > 0) blp.setMarginStart(dp(4));
            seg.addView(b, blp);
            mSeg[i] = b;
        }
        det.addView(seg, lpMargins(MATCH, WRAP, 0, 16, 0, 0));
        mContent.addView(det, lpMargins(MATCH, WRAP, 16, 10, 16, 0));
    }

    // ---- shared ----------------------------------------------------------------------

    /** "Turned on from Quick Settings" and "the service isn't running" lines. */
    private void addNotes() {
        mQsLine = note(R.string.flash_qs_note, Ver.SEVENTEEN ? mC.tertiary : mC.primary);
        mContent.addView(mQsLine);
        mUnavailable = note(R.string.flash_unavailable, mC.error);
        mContent.addView(mUnavailable);
    }

    private View note(int res, int iconColor) {
        final LinearLayout line = new LinearLayout(this);
        line.setPadding(dp(28), dp(12), dp(28), 0);
        final ImageView i = new ImageView(this);
        i.setImageDrawable(new PerfWidgets.IconDrawable(
                "M12 22a10 10 0 1 1 0-20 10 10 0 0 1 0 20zM12 16v-5M12 8h.01", iconColor));
        line.addView(i, lp(dp(18), dp(18)));
        final TextView t = text(13.5f, mC.onSurfaceVariant, 400, 100f);
        t.setText(res);
        t.setLineSpacing(dp(2), 1f);
        t.setPadding(dp(10), 0, 0, 0);
        line.addView(t, new LinearLayout.LayoutParams(0, WRAP, 1f));
        return line;
    }

    /** Show in app drawer: turns the Flashlight icon in the app list on or off. */
    private View drawerRow() {
        final ComponentName alias = new ComponentName(this, LAUNCHER);
        final PackageManager pm = getPackageManager();
        final LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(14), dp(20), dp(14));
        row.setMinimumHeight(dp(76));
        row.setBackground(ripple(shape(mC.card, dp(24)), dp(24)));
        final ImageView icon = new ImageView(this);
        icon.setImageDrawable(getDrawable(R.drawable.ic_flashlight));
        final LinearLayout.LayoutParams ilp = lp(dp(44), dp(44));
        ilp.setMarginEnd(dp(16));
        row.addView(icon, ilp);
        final LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        final TextView t = text(17, mC.onSurface, Ver.SEVENTEEN ? 550 : 500, 100f);
        t.setText(R.string.flash_drawer_title);
        col.addView(t);
        final TextView s = text(14, mC.onSurfaceVariant, 400, 100f);
        s.setText(R.string.flash_drawer_summary);
        s.setPadding(0, dp(2), 0, 0);
        col.addView(s);
        row.addView(col, new LinearLayout.LayoutParams(0, WRAP, 1f));
        final Switch sw = new Switch(this);
        sw.setClickable(false);
        sw.setFocusable(false);
        sw.setChecked(pm.getComponentEnabledSetting(alias)
                != PackageManager.COMPONENT_ENABLED_STATE_DISABLED);
        row.addView(sw);
        row.setOnClickListener(v -> {
            final boolean show = !sw.isChecked();
            sw.setChecked(show);
            pm.setComponentEnabledSetting(alias, show
                    ? PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
                    : PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP);
        });
        return row;
    }

    private void update(boolean animated) {
        final Flash.State s = mState;
        final String name = Flash.name(this, s.level);
        final boolean canTurn = s.available && !s.fromQs;
        if (Ver.SEVENTEEN) {
            mHero17.set(s.on, s.level);
            mHero17.setEnabled(s.available);
            mBig.setText(s.on ? R.string.flash_state_on : R.string.flash_state_off);
            mName.setText(name);
            mLevelLine.setText(getString(R.string.flash_level_of, s.level));
            final int bg, fg;
            if (!canTurn) {
                mButton.setText(s.fromQs ? R.string.flash_button_qs : R.string.flash_turn_on);
                bg = PerfWidgets.withAlpha(mC.onSurface, 0.12f);
                fg = PerfWidgets.withAlpha(mC.onSurface, 0.5f);
            } else if (s.on) {
                mButton.setText(R.string.flash_turn_off);
                bg = mC.tertiaryContainer;
                fg = mC.onTertiaryContainer;
            } else {
                mButton.setText(R.string.flash_turn_on);
                bg = mC.primary;
                fg = mC.onPrimary;
            }
            mButton.setBackground(ripple(shape(bg, dp(16)), dp(16)));
            mButton.setTextColor(fg);
            mButton.setEnabled(canTurn);

            mDetName.setText(name);
            mDetDesc.setText(Flash.DESC[s.level - 1]);
            mRelBar.set(s.level, animated);
            final int step = Flash.STEP[s.level - 1];
            mDetRel.setText(step == 1 ? getString(R.string.flash_rel_base)
                    : getString(R.string.flash_rel_times, step));
            for (int i = 0; i < Flash.LEVELS; i++) {
                final boolean sel = i + 1 == s.level;
                final float big = dp(23), small = dp(10);
                final GradientDrawable d = sel
                        ? new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                                new int[] {mC.primary, mC.tertiary})
                        : new GradientDrawable();
                if (!sel) d.setColor(mC.cardHigh);
                final float l = sel || i == 0 ? big : small, r = sel || i == Flash.LEVELS - 1 ? big : small;
                d.setCornerRadii(new float[] {l, l, r, r, r, r, l, l});
                mSeg[i].setBackground(ripple(d, big));
                mSeg[i].setTextColor(sel ? mC.onPrimary : mC.onSurfaceVariant);
                mSeg[i].setSelected(sel);
                mSeg[i].setEnabled(s.available);
            }
        } else {
            mHero16.set(s.on, s.level);
            mHeroTitle.setText(s.on ? R.string.flash_is_on : R.string.flash_is_off);
            mHeroLine.setText(getString(s.fromQs ? R.string.flash_line_qs : R.string.flash_line, name, s.level));
            mBar.setBackground(ripple(shape(s.on ? mC.primaryContainer : mC.cardHigh, dp(28)), dp(28)));
            mBarText.setTextColor(s.on ? mC.onPrimaryContainer : mC.onSurface);
            mBarSwitch.setChecked(s.on);
            mBar.setEnabled(canTurn);
            mBar.setAlpha(canTurn ? 1f : 0.55f);
            for (LevelRow r : mRows) r.update(r.level == s.level, animated);
        }
        mQsLine.setVisibility(s.fromQs ? View.VISIBLE : View.GONE);
        mUnavailable.setVisibility(s.available ? View.GONE : View.VISIBLE);
    }
}
