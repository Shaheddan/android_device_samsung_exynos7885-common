/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.settings.exynos;

import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.Collator;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Dolby Atmos > Per-app profiles: a profile for each app, used while it plays sound. */
public class DolbyAppsActivity extends DolbyPage {

    private static final class App {
        final String pkg, label;
        final Drawable icon;

        App(String pkg, String label, Drawable icon) {
            this.pkg = pkg;
            this.label = label;
            this.icon = icon;
        }
    }

    private final Handler mMain = new Handler(Looper.getMainLooper());
    private List<App> mApps;
    private String mQuery = "";
    private LinearLayout mList;

    @Override
    protected int titleRes() {
        return R.string.dolby_apps_title;
    }

    @Override
    protected void buildContent() {
        build();
        new Thread(() -> {
            final PackageManager pm = getPackageManager();
            final List<App> apps = new ArrayList<>();
            final Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            for (ResolveInfo ri : pm.queryIntentActivities(main, 0)) {
                final String pkg = ri.activityInfo.packageName;
                boolean dup = false;
                for (App a : apps) if (a.pkg.equals(pkg)) dup = true;
                if (dup || pkg.equals(getPackageName())) continue;
                apps.add(new App(pkg, ri.loadLabel(pm).toString(), ri.loadIcon(pm)));
            }
            final Collator col = Collator.getInstance();
            apps.sort((a, b) -> col.compare(a.label, b.label));
            mMain.post(() -> {
                mApps = apps;
                fillList();
            });
        }).start();
    }

    @Override
    protected void refresh() {
        rebuild(this::build);
    }

    private void build() {
        mContent.addView(group(
                switchRow(DolbyIcons.APPS, R.string.dolby_apps_switch, R.string.dolby_apps_switch_summary,
                        mEngine.flag(DolbyEngine.K_APP_SWITCH, true),
                        v -> mEngine.setFlag(DolbyEngine.K_APP_SWITCH, v)),
                switchRow(DolbyIcons.HP, R.string.dolby_apps_hp_only, R.string.dolby_apps_hp_only_summary,
                        mEngine.flag(DolbyEngine.K_APP_HP_ONLY, false),
                        v -> mEngine.setFlag(DolbyEngine.K_APP_HP_ONLY, v))));

        final LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(18), 0, dp(18), 0);
        final GradientDrawable bg = new GradientDrawable();
        bg.setColor(mC.cardHigh);
        bg.setCornerRadius(dp(28));
        bar.setBackground(bg);
        final ImageView si = new ImageView(this);
        si.setImageDrawable(new FilledIcon(DolbyIcons.SEARCH, mC.onSurfaceVariant));
        bar.addView(si, lp(dp(24), dp(24)));
        final EditText search = new EditText(this);
        search.setHint(R.string.dolby_apps_search);
        search.setSingleLine();
        search.setBackground(null);
        search.setText(mQuery);
        search.setTextColor(mC.onSurface);
        search.setHintTextColor(mC.onSurfaceVariant);
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                mQuery = s.toString();
                fillList();
            }
        });
        bar.addView(search, new LinearLayout.LayoutParams(0, dp(56), 1f));
        mContent.addView(bar, lpMargins(MATCH, WRAP, 16, 20, 16, 12));

        mList = new LinearLayout(this);
        mList.setOrientation(LinearLayout.VERTICAL);
        mList.setAlpha(mEngine.flag(DolbyEngine.K_APP_SWITCH, true) ? 1f : .55f);
        mContent.addView(mList);
        fillList();
    }

    private void fillList() {
        if (mList == null) return;
        mList.removeAllViews();
        if (mApps == null) {
            mList.addView(caption(getString(R.string.dolby_apps_loading)));
            return;
        }
        final SharedPreferences map = DolbyWatch.apps(this);
        final String q = mQuery.toLowerCase(Locale.ROOT).trim();
        final List<View> rows = new ArrayList<>();
        for (App a : mApps) {
            if (!q.isEmpty() && !a.label.toLowerCase(Locale.ROOT).contains(q)) continue;
            rows.add(appRow(a, map.getInt(a.pkg, -1)));
        }
        if (rows.isEmpty()) {
            mList.addView(caption(getString(R.string.dolby_apps_none)));
            return;
        }
        mList.addView(group(rows.toArray(new View[0])));
    }

    private View appRow(App a, int profile) {
        final LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(12), dp(16), dp(12));
        final ImageView ic = new ImageView(this);
        ic.setImageDrawable(a.icon);
        row.addView(ic, lp(dp(40), dp(40)));
        final LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(14), 0, dp(8), 0);
        final TextView t = text(16, mC.onSurface, 500, 100f);
        t.setText(a.label);
        t.setSingleLine();
        final TextView s = text(13, mC.onSurfaceVariant, 400, 100f);
        s.setText(profile >= 0 ? R.string.dolby_apps_own : R.string.dolby_apps_follows);
        col.addView(t);
        col.addView(s);
        row.addView(col, new LinearLayout.LayoutParams(0, WRAP, 1f));
        final TextView chip = text(13, profile >= 0 ? mC.onSecondaryContainer : mC.onSurfaceVariant, 600, 100f);
        chip.setText(profile >= 0 ? getString(DolbyText.profileName(profile)) : getString(R.string.dolby_apps_default));
        chip.setPadding(dp(12), dp(6), dp(12), dp(6));
        final GradientDrawable cb = new GradientDrawable();
        if (profile >= 0) cb.setColor(mC.secondaryContainer);
        else cb.setStroke(dp(1), mC.outlineVariant);
        cb.setCornerRadius(dp(Ver.SEVENTEEN ? 10 : 16));
        chip.setBackground(cb);
        row.addView(chip);
        row.setClickable(true);
        row.setOnClickListener(v -> {
            final CharSequence[] items = new CharSequence[DolbyEngine.PROFILES.length + 1];
            items[0] = getString(R.string.dolby_apps_default);
            int checked = 0;
            for (int i = 0; i < DolbyEngine.PROFILES.length; i++) {
                items[i + 1] = getString(DolbyText.profileName(DolbyEngine.PROFILES[i]));
                if (DolbyEngine.PROFILES[i] == profile) checked = i + 1;
            }
            choose(a.label, getString(R.string.dolby_apps_pick_summary), items, checked, w -> {
                final SharedPreferences.Editor e = DolbyWatch.apps(this).edit();
                if (w == 0) e.remove(a.pkg);
                else e.putInt(a.pkg, DolbyEngine.PROFILES[w - 1]);
                e.apply();
                fillList();
            });
        });
        return row;
    }
}
