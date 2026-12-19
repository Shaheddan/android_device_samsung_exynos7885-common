/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.settings.exynos;

import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

/**
 * Settings > Sound & vibration > Dolby Atmos: on/off, the six sound profiles, the
 * intelligent equalizer and the ways into the equalizer, sound effects and per-app pages.
 */
public class DolbyActivity extends DolbyPage {

    private DolbyWidgets.Wave mWave;

    @Override
    protected int titleRes() {
        return R.string.dolby_title;
    }

    @Override
    protected void buildContent() {
        build();
    }

    @Override
    protected void refresh() {
        rebuild(this::build);
    }

    private void build() {
        final boolean use = mEngine.masterEnabled();
        mContent.addView(group(switchRow(DolbyIcons.DOLBY, R.string.dolby_master,
                use ? R.string.dolby_master_on : R.string.dolby_master_off,
                use, value -> {
                    mEngine.setMasterEnabled(value);
                    DolbyWatch.refreshPlayback();
                })));
        if (!use) {
            mWave = null;
            mContent.addView(footer(getString(R.string.dolby_master_restore)));
            return;
        }
        final boolean on = mEngine.enabled();
        final int p = profile();
        mContent.addView(hero(on, p));

        final LinearLayout rest = new LinearLayout(this);
        rest.setOrientation(LinearLayout.VERTICAL);
        rest.setAlpha(on ? 1f : .6f);

        rest.addView(title(R.string.dolby_header_profile));
        final View[] rows = new View[DolbyEngine.PROFILES.length];
        for (int i = 0; i < rows.length; i++) rows[i] = profileRow(DolbyEngine.PROFILES[i], p);
        rest.addView(group(rows));

        rest.addView(title(R.string.dolby_header_ieq));
        rest.addView(ieqTiles(p));
        final int ieq = mEngine.getInt(p, DolbyEngine.P_IEQ);
        rest.addView(caption(getString(DolbyText.IEQ_DESC[ieq])));
        if (ieq != DolbyEngine.IEQ_OFF) {
            rest.addView(group(slider(R.string.dolby_ieq_strength, 1, 16, 1,
                    mEngine.getInt(p, DolbyEngine.P_IEQ_AMOUNT), v -> String.valueOf((int) v), false,
                    (v, done) -> mEngine.setInt(DolbyEngine.P_IEQ_AMOUNT, (int) v))));
        }

        rest.addView(title(R.string.dolby_header_finetune));
        final String eqName = mEngine.eqName(p);
        final String eqSum = getString(R.string.dolby_eq_summary,
                eqName == null ? getString(R.string.dolby_preset_flat) : eqName, mEngine.bandCount());
        final int fx = DolbyFxActivity.countOn(mEngine, p);
        final int apps = DolbyWatch.apps(this).getAll().size();
        rest.addView(group(
                row(DolbyIcons.EQ, getString(R.string.dolby_eq_title), eqSum, chevron(),
                        v -> open(DolbyEqActivity.class)),
                row(DolbyIcons.FX, getString(R.string.dolby_fx_title),
                        fx > 0 ? getResources().getQuantityString(R.plurals.dolby_fx_on, fx, fx)
                                : getString(R.string.dolby_fx_summary), chevron(),
                        v -> open(DolbyFxActivity.class)),
                row(DolbyIcons.APPS, getString(R.string.dolby_apps_title),
                        mEngine.flag(DolbyEngine.K_APP_SWITCH, true)
                                ? getResources().getQuantityString(R.plurals.dolby_apps_on, apps, apps)
                                : getResources().getQuantityString(R.plurals.dolby_apps_off, apps, apps),
                        chevron(), v -> open(DolbyAppsActivity.class))));

        rest.addView(title(R.string.dolby_header_auto));
        rest.addView(group(
                switchRow(DolbyIcons.SMART, R.string.dolby_auto_title, R.string.dolby_auto_summary,
                        mEngine.flag(DolbyEngine.K_AUTO, false),
                        v -> mEngine.setFlag(DolbyEngine.K_AUTO, v)),
                switchRow(DolbyIcons.HP, R.string.dolby_memory_title, R.string.dolby_memory_summary,
                        mEngine.flag(DolbyEngine.K_DEVICE_MEMORY, false),
                        v -> mEngine.setFlag(DolbyEngine.K_DEVICE_MEMORY, v)),
                switchRow(DolbyIcons.DOLBY, R.string.dolby_toasts_title, R.string.dolby_toasts_summary,
                        mEngine.flag(DolbyEngine.K_TOASTS, false),
                        v -> mEngine.setFlag(DolbyEngine.K_TOASTS, v))));
        rest.addView(footer(getString(R.string.dolby_footer)));
        mContent.addView(rest);
    }

    private View hero(boolean on, int p) {
        final LinearLayout card = hero();
        card.setGravity(Gravity.NO_GRAVITY);
        card.setPadding(dp(18), dp(18), dp(18), dp(14));
        final LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        final DolbyWidgets.Glyph g = new DolbyWidgets.Glyph(this, mC);
        g.set(DolbyIcons.DOLBY, on, false);
        top.addView(g, lp(dp(56), dp(56)));
        final LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(14), 0, dp(8), 0);
        final TextView t = text(22, mC.onSurface, Ver.SEVENTEEN ? 700 : 500, 100f);
        t.setText(R.string.dolby_title);
        final TextView s = text(14, mC.onSurfaceVariant, 400, 100f);
        s.setText(DolbyText.summary(this));
        col.addView(t);
        col.addView(s);
        top.addView(col, new LinearLayout.LayoutParams(0, WRAP, 1f));
        final Switch sw = new Switch(this);
        sw.setChecked(on);
        sw.setContentDescription(getString(R.string.dolby_title));
        sw.setOnCheckedChangeListener((b, v) -> {
            if (mWave != null) mWave.setOn(v);
            mEngine.setEnabled(v);
        });
        top.addView(sw);
        card.addView(top);

        mWave = new DolbyWidgets.Wave(this, mC);
        mWave.setOn(on);
        card.addView(mWave, lpMargins(MATCH, dp(64), 0, 14, 0, 10));

        final TextView chip = text(13, mC.onSecondaryContainer, 500, 100f);
        chip.setText(getString(R.string.dolby_playing_through, DolbyText.output(this)));
        chip.setCompoundDrawablesRelative(sized(new FilledIcon(DolbyText.outputIcon(mEngine.port()),
                mC.onSecondaryContainer), 16), null, null, null);
        chip.setCompoundDrawablePadding(dp(6));
        chip.setPadding(dp(12), dp(6), dp(14), dp(6));
        final GradientDrawable cb = new GradientDrawable();
        cb.setColor(mC.secondaryContainer);
        cb.setCornerRadius(dp(Ver.SEVENTEEN ? 10 : 16));
        chip.setBackground(cb);
        final LinearLayout.LayoutParams cp = lp(WRAP, WRAP);
        cp.gravity = Gravity.CENTER_HORIZONTAL;
        card.addView(chip, cp);

        final String why = mEngine.overrideReason();
        if (why != null) {
            final TextView o = text(13, mC.onSurfaceVariant, 400, 100f);
            o.setGravity(Gravity.CENTER);
            o.setText(getString(R.string.dolby_switched, getString(DolbyText.profileName(p)), reasonLabel(why)));
            card.addView(o, lpMargins(MATCH, WRAP, 0, 8, 0, 0));
        }
        return card;
    }

    private String reasonLabel(String why) {
        if ("call".equals(why)) return getString(R.string.dolby_reason_call);
        if ("detect".equals(why)) return getString(R.string.dolby_reason_detect);
        try {
            return getPackageManager().getApplicationLabel(
                    getPackageManager().getApplicationInfo(why, 0)).toString();
        } catch (Exception e) {
            return why;
        }
    }

    private android.graphics.drawable.Drawable sized(android.graphics.drawable.Drawable d, int sizeDp) {
        d.setBounds(0, 0, dp(sizeDp), dp(sizeDp));
        return d;
    }

    private View profileRow(int profile, int current) {
        final boolean sel = profile == current;
        final LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(14), dp(18), dp(14));
        final DolbyWidgets.Glyph g = new DolbyWidgets.Glyph(this, mC);
        g.set(DolbyText.profileIcon(profile), sel, false);
        row.addView(g, lp(dp(44), dp(44)));
        final LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(14), 0, dp(10), 0);
        final LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        final TextView t = text(17, sel ? mC.primary : mC.onSurface, sel || Ver.SEVENTEEN ? 600 : 500, 100f);
        t.setText(DolbyText.profileName(profile));
        head.addView(t);
        if (profile == DolbyEngine.PROFILE_SMART) head.addView(badge(R.string.dolby_badge_default));
        col.addView(head);
        final TextView s = text(14, mC.onSurfaceVariant, 400, 100f);
        s.setText(DolbyText.profileDesc(profile));
        col.addView(s);
        row.addView(col, new LinearLayout.LayoutParams(0, WRAP, 1f));
        final View dot = new View(this);
        final GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        if (sel) {
            d.setColor(mC.primary);
        } else {
            d.setStroke(dp(2), mC.outline);
        }
        dot.setBackground(d);
        row.addView(dot, lp(dp(sel ? 14 : 18), dp(sel ? 14 : 18)));
        row.setClickable(true);
        row.setContentDescription(getString(DolbyText.profileName(profile)));
        row.setOnClickListener(v -> {
            if (profile != mEngine.profile()) {
                g.set(DolbyText.profileIcon(profile), true, true);
                mEngine.setProfile(profile);
            }
        });
        return row;
    }

    private TextView badge(int res) {
        final TextView b = text(11, mC.onTertiaryContainer, 600, 100f);
        b.setText(res);
        b.setPadding(dp(8), dp(1), dp(8), dp(1));
        final GradientDrawable d = new GradientDrawable();
        d.setColor(mC.tertiaryContainer);
        d.setCornerRadius(dp(8));
        b.setBackground(d);
        final LinearLayout.LayoutParams p = lp(WRAP, WRAP);
        p.setMargins(dp(8), 0, 0, 0);
        b.setLayoutParams(p);
        return b;
    }

    private View ieqTiles(int p) {
        final LinearLayout l = new LinearLayout(this);
        l.setPadding(dp(16), 0, dp(16), dp(10));
        final int cur = mEngine.getInt(p, DolbyEngine.P_IEQ);
        for (int i = 0; i < DolbyText.IEQ_ORDER.length; i++) {
            final int v = DolbyText.IEQ_ORDER[i];
            final boolean on = v == cur;
            final LinearLayout tile = new LinearLayout(this);
            tile.setOrientation(LinearLayout.VERTICAL);
            tile.setGravity(Gravity.CENTER);
            tile.setPadding(0, dp(14), 0, dp(12));
            final GradientDrawable d = new GradientDrawable();
            d.setColor(on ? (Ver.SEVENTEEN ? mC.tertiaryContainer : mC.primaryContainer) : mC.card);
            d.setCornerRadius(dp(on ? (Ver.SEVENTEEN ? 28 : 24) : (Ver.SEVENTEEN ? 16 : 20)));
            tile.setBackground(ripple(d, dp(20)));
            final int fg = on ? (Ver.SEVENTEEN ? mC.onTertiaryContainer : mC.onPrimaryContainer) : mC.onSurfaceVariant;
            final android.widget.ImageView ic = new android.widget.ImageView(this);
            ic.setImageDrawable(new FilledIcon(DolbyText.IEQ_ICONS[v], fg));
            tile.addView(ic, lp(dp(24), dp(24)));
            final TextView t = text(13, on ? fg : mC.onSurface, on ? 600 : 500, 100f);
            t.setText(DolbyText.IEQ_NAMES[v]);
            t.setPadding(0, dp(6), 0, 0);
            tile.addView(t);
            tile.setContentDescription(getString(DolbyText.IEQ_NAMES[v]));
            tile.setOnClickListener(x -> {
                mEngine.setInt(DolbyEngine.P_IEQ, v);
                if (PerfWidgets.motionOn()) {
                    tile.animate().scaleX(.94f).scaleY(.94f).setDuration(90)
                            .withEndAction(this::refresh).start();
                } else {
                    refresh();
                }
            });
            final LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, WRAP, 1f);
            lp.setMargins(i == 0 ? 0 : dp(6), 0, 0, 0);
            l.addView(tile, lp);
        }
        return l;
    }
}
