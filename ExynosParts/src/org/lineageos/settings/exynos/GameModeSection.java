/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.settings.exynos;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * The Game Mode page (Performance > Game Mode, and its own app icon): what used to be the
 * Gaming page grows the Game Mode hero, the "While you play" settings and the app drawer
 * switch around the gaming level rows, which Performance still builds itself.
 *
 * Android 15/16: a hero with the gamepad on a turning six-lobed shape, Android 16's big main
 * switch for the boost and the settings as rows. Android 17: a big On / Off with the squircle
 * mark and a Turn on / off button, three facts, and the settings as toggle tiles.
 */
final class GameModeSection {

    private final Activity mA;
    private final PageActivity.C mC;
    private final Runnable mPickApps, mOnBoost;
    private final Handler mHandler = new Handler(Looper.getMainLooper());

    // hero
    private GameArt.Hero16 mHero16;
    private GameArt.Mark17 mMark17;
    private TextView mHeroTitle, mHeroLine, mBig, mName, mButton;
    private TextView mFactGames, mFactSide, mFactMeter;
    private LinearLayout mBar;
    private TextView mBarText;
    private ImageView mBarIcon;
    private Switch mBarSwitch;
    private int mGames = -1;
    private Boolean mWasOn;

    private final List<Runnable> mUpdates = new ArrayList<>();

    GameModeSection(Activity a, Runnable pickApps, Runnable onBoostChanged) {
        mA = a;
        mC = new PageActivity.C(a);
        mPickApps = pickApps;
        mOnBoost = onBoostChanged;
    }

    // ---- helpers ----------------------------------------------------------------------

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                mA.getResources().getDisplayMetrics()));
    }

    private TextView text(float sp, int color, int weight) {
        final TextView t = new TextView(mA);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setTypeface(Typeface.create(Typeface.DEFAULT, weight, false));
        return t;
    }

    private static GradientDrawable shape(int color, float r) {
        final GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(r);
        return d;
    }

    private Drawable ripple(Drawable content, float r) {
        return new RippleDrawable(ColorStateList.valueOf(GameArt.alpha(mC.onSurface, 0.12f)), content,
                shape(Color.WHITE, r));
    }

    private LinearLayout.LayoutParams lpm(int w, int h, int l, int t, int r, int b) {
        final LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(dp(l), dp(t), dp(r), dp(b));
        return p;
    }

    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    private TextView header(int res) {
        final TextView t = text(14, mC.primary, 600);
        t.setText(res);
        t.setLetterSpacing(0.015f);
        t.setPadding(dp(32), dp(28), dp(32), dp(10));
        return t;
    }

    private TextView caption(int res) {
        final TextView t = text(14, mC.onSurfaceVariant, 400);
        t.setText(res);
        t.setLineSpacing(dp(2), 1f);
        t.setPadding(dp(32), dp(10), dp(32), 0);
        return t;
    }

    private ImageView icon(String d, int color, int size) {
        final ImageView v = new ImageView(mA);
        v.setImageDrawable(new GameArt.Icon(d, color));
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(size), dp(size)));
        return v;
    }

    private void boost(boolean on) {
        PerfProfiles.setGaming(on);
        mOnBoost.run();
        refresh();
    }

    // ---- building ---------------------------------------------------------------------

    /** The hero, the boost switch, Games (with the existing game list row) and While you play. */
    void addTop(LinearLayout content, View gameListRow) {
        if (Ver.SEVENTEEN) hero17(content); else hero16(content);
        content.addView(header(R.string.gm_header_games));
        content.addView(gameListRow);
        content.addView(header(R.string.gm_header_play));
        if (Ver.SEVENTEEN) tiles17(content); else rows16(content);
        countGames();
        refresh();
    }

    /** Shortcut (the app drawer switch) and the small print. */
    void addBottom(LinearLayout content) {
        content.addView(header(R.string.gm_header_shortcut));
        content.addView(drawerRow(), lpm(MATCH, WRAP, 16, 0, 16, 0));
        content.addView(footer());
    }

    private void hero16(LinearLayout content) {
        final LinearLayout card = new LinearLayout(mA);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setBackground(shape(mC.card, dp(32)));
        card.setPadding(dp(20), dp(8), dp(20), dp(18));
        mHero16 = new GameArt.Hero16(mA, mC);
        card.addView(mHero16, new LinearLayout.LayoutParams(MATCH, dp(178)));
        mHeroTitle = text(24, mC.onSurface, 400);
        mHeroTitle.setGravity(Gravity.CENTER);
        card.addView(mHeroTitle, new LinearLayout.LayoutParams(MATCH, WRAP));
        mHeroLine = text(15, mC.onSurfaceVariant, 400);
        mHeroLine.setGravity(Gravity.CENTER);
        mHeroLine.setPadding(0, dp(4), 0, 0);
        card.addView(mHeroLine, new LinearLayout.LayoutParams(MATCH, WRAP));
        content.addView(card, lpm(MATCH, WRAP, 16, 0, 16, 0));

        // Android 16's main switch: a big pill that takes the primary container when on
        mBar = new LinearLayout(mA);
        mBar.setGravity(Gravity.CENTER_VERTICAL);
        mBar.setMinimumHeight(dp(76));
        mBar.setPadding(dp(26), 0, dp(22), 0);
        mBarIcon = icon(GameArt.BOLT, mC.onSurface, 24);
        mBar.addView(mBarIcon);
        mBarText = text(20, mC.onSurface, 500);
        mBarText.setText(R.string.gm_boost);
        mBarText.setPadding(dp(12), 0, 0, 0);
        mBar.addView(mBarText, new LinearLayout.LayoutParams(0, WRAP, 1f));
        mBarSwitch = new Switch(mA);
        mBarSwitch.setClickable(false);
        mBarSwitch.setFocusable(false);
        mBar.addView(mBarSwitch);
        mBar.setOnClickListener(v -> boost(!PerfProfiles.gaming()));
        content.addView(mBar, lpm(MATCH, WRAP, 16, 12, 16, 0));
        content.addView(caption(R.string.gm_boost_caption));
    }

    private void hero17(LinearLayout content) {
        final FrameLayout card = new FrameLayout(mA);
        card.setBackground(shape(mC.card, dp(36)));
        card.setClipToOutline(true);
        mMark17 = new GameArt.Mark17(mA, mC);
        card.addView(mMark17, new FrameLayout.LayoutParams(MATCH, dp(196), Gravity.TOP));

        final LinearLayout t = new LinearLayout(mA);
        t.setOrientation(LinearLayout.VERTICAL);
        final TextView label = text(14, mC.onSurfaceVariant, 400);
        label.setText(R.string.gm_title);
        t.addView(label);
        mBig = text(52, mC.onSurface, 600);
        mBig.setLetterSpacing(-0.03f);
        mBig.setPadding(0, dp(6), 0, dp(8));
        t.addView(mBig);
        mName = text(16, mC.onSurfaceVariant, 600);
        t.addView(mName);
        mButton = text(16, mC.onPrimary, 600);
        mButton.setGravity(Gravity.CENTER);
        mButton.setPadding(dp(24), 0, dp(24), 0);
        mButton.setOnClickListener(v -> boost(!PerfProfiles.gaming()));
        t.addView(mButton, lpm(WRAP, dp(48), 0, 16, 0, 0));
        final FrameLayout.LayoutParams tp = new FrameLayout.LayoutParams(MATCH, WRAP, Gravity.TOP);
        tp.setMargins(dp(24), dp(22), dp(180), 0);
        card.addView(t, tp);

        final LinearLayout facts = new LinearLayout(mA);
        mFactGames = fact(facts, R.string.gm_fact_games, 0);
        mFactSide = fact(facts, R.string.gm_fact_sidebar, 6);
        mFactMeter = fact(facts, R.string.gm_fact_meter, 6);
        final FrameLayout.LayoutParams fp = new FrameLayout.LayoutParams(MATCH, WRAP, Gravity.BOTTOM);
        fp.setMargins(dp(16), 0, dp(16), dp(14));
        card.addView(facts, fp);
        content.addView(card, lpm(MATCH, dp(292), 16, 0, 16, 0));
    }

    private TextView fact(LinearLayout row, int label, int gap) {
        final LinearLayout cell = new LinearLayout(mA);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER_HORIZONTAL);
        cell.setPadding(dp(4), dp(9), dp(4), dp(9));
        cell.setBackground(shape(mC.cardHigh, dp(14)));
        final TextView v = text(16, mC.onSurface, 600);
        v.setFontFeatureSettings("tnum");
        cell.addView(v);
        final TextView l = text(12, mC.onSurfaceVariant, 400);
        l.setText(label);
        cell.addView(l);
        final LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, WRAP, 1f);
        p.setMarginStart(dp(gap));
        row.addView(cell, p);
        return v;
    }

    // ---- While you play: Android 15/16 rows ------------------------------------------

    private void rows16(LinearLayout content) {
        final LinearLayout g = new LinearLayout(mA);
        g.setOrientation(LinearLayout.VERTICAL);
        final List<View> rows = new ArrayList<>();
        rows.add(switchRow(GameArt.SIDE, R.string.gm_sidebar, R.string.gm_sidebar_desc, 0, GameMode.SIDEBAR));
        rows.add(switchRow(GameArt.METER, R.string.gm_meter, R.string.gm_meter_desc, 0, GameMode.METER));
        rows.add(switchRow(GameArt.PALETTE, R.string.gm_solid, R.string.gm_solid_on, R.string.gm_solid_off,
                GameMode.SOLID));
        rows.add(choiceRow(GameArt.BELL, R.string.gm_notif, true));
        rows.add(choiceRow(GameArt.CALL, R.string.gm_calls, false));
        rows.add(switchRow(GameArt.BRLOCK, R.string.gm_bright, R.string.gm_bright_desc, 0, GameMode.BRIGHTNESS));
        rows.add(switchRow(GameArt.TOUCHOFF, R.string.gm_touch, R.string.gm_touch_desc, 0, GameMode.MISTOUCH));
        rows.add(switchRow(GameArt.PALETTE, R.string.gm_colour, R.string.gm_colour_desc, 0, GameMode.COLOUR));
        for (int i = 0; i < rows.size(); i++) {
            final float big = dp(24), small = dp(4);
            final float top = i == 0 ? big : small, bottom = i == rows.size() - 1 ? big : small;
            final GradientDrawable bg = new GradientDrawable();
            bg.setColor(mC.card);
            bg.setCornerRadii(new float[] {top, top, top, top, bottom, bottom, bottom, bottom});
            rows.get(i).setBackground(ripple(bg, big));
            g.addView(rows.get(i), lpm(MATCH, WRAP, 0, i == 0 ? 0 : 2, 0, 0));
        }
        content.addView(g, lpm(MATCH, WRAP, 16, 0, 16, 0));
    }

    private LinearLayout rowBase(String glyph, int title, TextView[] summaryOut) {
        final LinearLayout row = new LinearLayout(mA);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(20), dp(16), dp(20), dp(16));
        row.setMinimumHeight(dp(72));
        final ImageView ic = icon(glyph, mC.onSurfaceVariant, 24);
        row.addView(ic);
        final LinearLayout col = new LinearLayout(mA);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(20), 0, dp(12), 0);
        final TextView t = text(17, mC.onSurface, 500);
        t.setText(title);
        col.addView(t);
        final TextView s = text(14, mC.onSurfaceVariant, 400);
        s.setPadding(0, dp(2), 0, 0);
        col.addView(s);
        summaryOut[0] = s;
        row.addView(col, new LinearLayout.LayoutParams(0, WRAP, 1f));
        return row;
    }

    private View switchRow(String glyph, int title, int onText, int offText, String key) {
        final TextView[] s = new TextView[1];
        final LinearLayout row = rowBase(glyph, title, s);
        final Switch sw = new Switch(mA);
        sw.setClickable(false);
        sw.setFocusable(false);
        row.addView(sw);
        row.setOnClickListener(v -> {
            GameMode.set(mA, key, !GameMode.get(mA, key));
            refresh();
        });
        mUpdates.add(() -> {
            final boolean on = GameMode.get(mA, key);
            sw.setChecked(on);
            s[0].setText(offText != 0 && !on ? offText : onText);
        });
        return row;
    }

    private View choiceRow(String glyph, int title, boolean notifications) {
        final TextView[] s = new TextView[1];
        final LinearLayout row = rowBase(glyph, title, s);
        final ImageView chev = icon(GameArt.CHEVRON, mC.onSurfaceVariant, 24);
        row.addView(chev);
        row.setOnClickListener(v -> openChoice(notifications));
        mUpdates.add(() -> {
            if (notifications) {
                final String n = GameMode.notifications(mA);
                s[0].setText(mA.getString(GameMode.notifTitle(n)) + " · " + mA.getString(GameMode.notifShort(n)));
            } else {
                final String c = GameMode.calls(mA);
                s[0].setText(mA.getString(GameMode.callsTitle(c)) + " · " + mA.getString(GameMode.callsShort(c)));
            }
        });
        return row;
    }

    private void openChoice(boolean notifications) {
        mA.startActivity(new Intent(mA, GameChoiceActivity.class).putExtra(GameChoiceActivity.EXTRA_KIND,
                notifications ? GameChoiceActivity.KIND_NOTIFICATIONS : GameChoiceActivity.KIND_CALLS));
    }

    // ---- While you play: Android 17 tiles --------------------------------------------

    private void tiles17(LinearLayout content) {
        final LinearLayout grid = new LinearLayout(mA);
        grid.setOrientation(LinearLayout.VERTICAL);
        final List<View> t = new ArrayList<>();
        t.add(toggleTile(GameArt.SIDE, R.string.gm_sidebar, GameMode.SIDEBAR, R.string.gm_on, R.string.gm_off));
        t.add(toggleTile(GameArt.METER, R.string.gm_t_meter, GameMode.METER, R.string.gm_shown, R.string.gm_hidden));
        t.add(choiceTile(GameArt.BELL, R.string.gm_notif, true));
        t.add(choiceTile(GameArt.CALL, R.string.gm_calls, false));
        t.add(toggleTile(GameArt.BRLOCK, R.string.gm_bright, GameMode.BRIGHTNESS, R.string.gm_on, R.string.gm_off));
        t.add(toggleTile(GameArt.TOUCHOFF, R.string.gm_touch, GameMode.MISTOUCH, R.string.gm_on, R.string.gm_off));
        t.add(toggleTile(GameArt.PALETTE, R.string.gm_colour, GameMode.COLOUR, R.string.gm_on, R.string.gm_off));
        t.add(toggleTile(GameArt.METER, R.string.gm_meter_bg, GameMode.SOLID, R.string.gm_solid_tile,
                R.string.gm_see_through));
        for (int i = 0; i < t.size(); i += 2) {
            final LinearLayout row = new LinearLayout(mA);
            row.addView(t.get(i), new LinearLayout.LayoutParams(0, MATCH, 1f));
            final LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, MATCH, 1f);
            p.setMarginStart(dp(8));
            row.addView(t.get(i + 1), p);
            grid.addView(row, lpm(MATCH, WRAP, 0, i == 0 ? 0 : 8, 0, 0));
        }
        // "See it in a game": the sidebar and the meter over this page, for real
        final LinearLayout wide = new LinearLayout(mA);
        wide.setGravity(Gravity.CENTER_VERTICAL);
        wide.setPadding(dp(14), dp(14), dp(14), dp(13));
        wide.setBackground(ripple(shape(mC.card, dp(24)), dp(24)));
        final FrameLayout box = iconBox(GameArt.SIDE, false);
        wide.addView(box, new LinearLayout.LayoutParams(dp(40), dp(40)));
        final LinearLayout col = new LinearLayout(mA);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(14), 0, 0, 0);
        final TextView a = text(15, mC.onSurface, 600);
        a.setText(R.string.gm_see_it);
        col.addView(a);
        final TextView b = text(13, mC.onSurfaceVariant, 400);
        b.setText(R.string.gm_see_it_desc);
        col.addView(b);
        wide.addView(col, new LinearLayout.LayoutParams(0, WRAP, 1f));
        wide.setOnClickListener(v -> GameWatch.preview());
        grid.addView(wide, lpm(MATCH, WRAP, 0, 8, 0, 0));
        content.addView(grid, lpm(MATCH, WRAP, 16, 0, 16, 0));
    }

    private FrameLayout iconBox(String glyph, boolean on) {
        final FrameLayout box = new FrameLayout(mA);
        final GradientDrawable d = on
                ? new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[] {mC.primary, mC.tertiary})
                : new GradientDrawable();
        if (!on) d.setColor(mC.cardHigh);
        d.setCornerRadius(dp(on ? 20 : 14));
        box.setBackground(d);
        box.addView(icon(glyph, on ? mC.onPrimary : mC.onSurfaceVariant, 22),
                new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER));
        return box;
    }

    private LinearLayout tileBase(String glyph, int title, TextView[] valueOut, FrameLayout[] boxOut) {
        final LinearLayout t = new LinearLayout(mA);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setPadding(dp(14), dp(14), dp(14), dp(13));
        t.setMinimumHeight(dp(92));
        final FrameLayout box = new FrameLayout(mA);
        t.addView(box, lpm(dp(40), dp(40), 0, 0, 0, 8));
        boxOut[0] = box;
        final TextView a = text(15, mC.onSurface, 600);
        a.setText(title);
        t.addView(a);
        final TextView b = text(13, mC.onSurfaceVariant, 400);
        b.setPadding(0, dp(2), 0, 0);
        t.addView(b);
        valueOut[0] = b;
        return t;
    }

    private void paintTile(LinearLayout t, FrameLayout box, String glyph, boolean on) {
        t.setBackground(ripple(shape(on ? GameArt.mix(mC.card, mC.tertiary, 0.16f) : mC.card, dp(on ? 30 : 24)),
                dp(on ? 30 : 24)));
        box.removeAllViews();
        final GradientDrawable d = on
                ? new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[] {mC.primary, mC.tertiary})
                : new GradientDrawable();
        if (!on) d.setColor(mC.cardHigh);
        d.setCornerRadius(dp(on ? 20 : 14));
        box.setBackground(d);
        box.addView(icon(glyph, on ? mC.onPrimary : mC.onSurfaceVariant, 22),
                new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER));
    }

    private View toggleTile(String glyph, int title, String key, int onText, int offText) {
        final TextView[] v = new TextView[1];
        final FrameLayout[] box = new FrameLayout[1];
        final LinearLayout t = tileBase(glyph, title, v, box);
        t.setOnClickListener(x -> {
            GameMode.set(mA, key, !GameMode.get(mA, key));
            refresh();
        });
        final Boolean[] last = {null};
        mUpdates.add(() -> {
            final boolean on = GameMode.get(mA, key);
            v[0].setText(on ? onText : offText);
            if (last[0] == null || last[0] != on) {
                paintTile(t, box[0], glyph, on);
                if (last[0] != null && PerfWidgets.motionOn()) {
                    box[0].setScaleX(0.85f);
                    box[0].setScaleY(0.85f);
                    box[0].animate().scaleX(1f).scaleY(1f).setDuration(350).setInterpolator(PerfWidgets.SPRING).start();
                }
                last[0] = on;
            }
        });
        return t;
    }

    private View choiceTile(String glyph, int title, boolean notifications) {
        final TextView[] v = new TextView[1];
        final FrameLayout[] box = new FrameLayout[1];
        final LinearLayout t = tileBase(glyph, title, v, box);
        t.setOnClickListener(x -> openChoice(notifications));
        mUpdates.add(() -> {
            final boolean on;
            if (notifications) {
                final String n = GameMode.notifications(mA);
                v[0].setText(GameMode.notifTitle(n));
                on = !GameMode.NOTIF_DEFAULT.equals(n);
            } else {
                final String c = GameMode.calls(mA);
                v[0].setText(GameMode.callsTitle(c));
                on = !GameMode.CALLS_FULL.equals(c);
            }
            paintTile(t, box[0], glyph, on);
        });
        return t;
    }

    // ---- shortcut and footer ------------------------------------------------------------

    private View drawerRow() {
        final ComponentName home = new ComponentName(mA, GameModeHome.class);
        final PackageManager pm = mA.getPackageManager();
        final LinearLayout row = new LinearLayout(mA);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(14), dp(20), dp(14));
        row.setMinimumHeight(dp(76));
        row.setBackground(ripple(shape(mC.card, dp(24)), dp(24)));
        final ImageView icon = new ImageView(mA);
        icon.setImageDrawable(mA.getDrawable(R.drawable.ic_game_mode));
        final LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(44), dp(44));
        ilp.setMarginEnd(dp(16));
        row.addView(icon, ilp);
        final LinearLayout col = new LinearLayout(mA);
        col.setOrientation(LinearLayout.VERTICAL);
        final TextView t = text(17, mC.onSurface, Ver.SEVENTEEN ? 550 : 500);
        t.setText(R.string.gm_drawer);
        col.addView(t);
        final TextView s = text(14, mC.onSurfaceVariant, 400);
        s.setText(R.string.gm_drawer_desc);
        s.setPadding(0, dp(2), 0, 0);
        col.addView(s);
        row.addView(col, new LinearLayout.LayoutParams(0, WRAP, 1f));
        final Switch sw = new Switch(mA);
        sw.setClickable(false);
        sw.setFocusable(false);
        row.addView(sw);
        row.setOnClickListener(v -> {
            final boolean show = !sw.isChecked();
            sw.setChecked(show);
            pm.setComponentEnabledSetting(home, show ? PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
                    : PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP);
        });
        mUpdates.add(() -> sw.setChecked(pm.getComponentEnabledSetting(home)
                != PackageManager.COMPONENT_ENABLED_STATE_DISABLED));
        return row;
    }

    private View footer() {
        final LinearLayout line = new LinearLayout(mA);
        line.setPadding(dp(32), dp(24), dp(32), 0);
        final ImageView i = new ImageView(mA);
        i.setImageDrawable(new PerfWidgets.IconDrawable(
                "M12 22a10 10 0 1 1 0-20 10 10 0 0 1 0 20zM12 16v-5M12 8h.01", mC.onSurfaceVariant));
        line.addView(i, new LinearLayout.LayoutParams(dp(20), dp(20)));
        final TextView t = text(13.5f, mC.onSurfaceVariant, 400);
        t.setText(R.string.gm_footer);
        t.setLineSpacing(dp(2), 1f);
        t.setPadding(dp(12), 0, 0, 0);
        line.addView(t, new LinearLayout.LayoutParams(0, WRAP, 1f));
        return line;
    }

    // ---- state ------------------------------------------------------------------------

    private void countGames() {
        new Thread(() -> {
            final int n = GameMode.countGames(mA);
            mHandler.post(() -> {
                mGames = n;
                refresh();
            });
        }, "ExynosGameCount").start();
    }

    /** The game list changed: count the games again. */
    void gamesChanged() {
        countGames();
    }

    /** Everything from the switch, the level and the settings as they are now. */
    void refresh() {
        final boolean on = PerfProfiles.gaming();
        final boolean animated = mWasOn != null && mWasOn != on;
        final String level = mA.getString(GameMode.levelTitle(GameMode.levelNow()));
        final String games = mGames < 0 ? "…" : String.valueOf(mGames);
        final boolean side = GameMode.get(mA, GameMode.SIDEBAR), meter = GameMode.get(mA, GameMode.METER);
        if (Ver.SEVENTEEN) {
            if (mMark17 != null) {
                mMark17.setOn(on, animated);
                mBig.setText(on ? R.string.gm_state_on : R.string.gm_state_off);
                mName.setText(on ? level : mA.getString(R.string.gm_off_line));
                mButton.setText(on ? R.string.gm_turn_off : R.string.gm_turn_on);
                mButton.setTextColor(on ? mC.onTertiaryContainer : mC.onPrimary);
                mButton.setBackground(ripple(shape(on ? mC.tertiaryContainer : mC.primary, dp(16)), dp(16)));
                mFactGames.setText(games);
                mFactSide.setText(side ? R.string.gm_on : R.string.gm_off);
                mFactMeter.setText(meter ? R.string.gm_on : R.string.gm_off);
            }
        } else if (mHero16 != null) {
            mHero16.setOn(on, animated);
            mHeroTitle.setText(on ? R.string.gm_is_on : R.string.gm_is_off);
            final String g = mGames < 0 ? "…" : mA.getResources().getQuantityString(R.plurals.gm_games, mGames, mGames);
            final String sb = mA.getString(side ? R.string.gm_sidebar_on : R.string.gm_sidebar_off);
            mHeroLine.setText(on ? level + " · " + g + " · " + sb : g + " · " + sb);
            mBar.setBackground(ripple(shape(on ? mC.primaryContainer : mC.cardHigh, dp(28)), dp(28)));
            mBarText.setTextColor(on ? mC.onPrimaryContainer : mC.onSurface);
            ((GameArt.Icon) mBarIcon.getDrawable()).setColor(on ? mC.onPrimaryContainer : mC.onSurface);
            mBarSwitch.setChecked(on);
        }
        mWasOn = on;
        for (Runnable r : mUpdates) r.run();
    }
}
