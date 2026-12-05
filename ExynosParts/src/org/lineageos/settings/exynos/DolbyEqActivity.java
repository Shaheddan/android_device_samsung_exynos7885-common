/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.settings.exynos;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Dolby Atmos > Equalizer: presets, 10/15/20 bands, a curve or sliders to drag, a band
 * tuner in 0.1 dB steps, headphone correction and saving, sharing and loading presets.
 */
public class DolbyEqActivity extends DolbyPage {

    private static final int REQ_EXPORT = 1, REQ_IMPORT = 2;

    /** Built-in curves, 20 bands each (tenths of a dB). */
    static final int[] PRESET_NAMES = {R.string.dolby_preset_flat, R.string.dolby_preset_bass_boost,
            R.string.dolby_preset_treble, R.string.dolby_preset_vocal_boost, R.string.dolby_preset_rock,
            R.string.dolby_preset_jazz, R.string.dolby_preset_pop, R.string.dolby_preset_classical,
            R.string.dolby_preset_hiphop, R.string.dolby_preset_blues, R.string.dolby_preset_electronic,
            R.string.dolby_preset_metal, R.string.dolby_preset_acoustic, R.string.dolby_preset_bass,
            R.string.dolby_preset_beats, R.string.dolby_preset_clear, R.string.dolby_preset_deep,
            R.string.dolby_preset_dubstep, R.string.dolby_preset_hardstyle, R.string.dolby_preset_movie,
            R.string.dolby_preset_rnb, R.string.dolby_preset_vocal, R.string.dolby_preset_dynamic,
            R.string.dolby_preset_cinema, R.string.dolby_preset_studio, R.string.dolby_preset_crisp};
    static final String[] PRESETS = {
        "0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0",
        "3,48,48,-6,-16,-48,-48,-144,-144,-144,-144,-144,-144,-144,-144,-144,-144,-144,-144,-144",
        "16,48,48,16,-16,-80,-112,-112,-112,-112,-112,-112,-80,-80,-80,-16,16,48,48,48",
        "-144,-144,10,-80,-112,-112,-80,-16,48,48,16,-3,-16,-16,-48,-96,-144,-144,-144,-144",
        "90,54,18,-18,-54,-36,-18,-12,-6,-30,-54,-30,-6,-30,-54,-24,6,48,90,90",
        "12,12,12,12,12,0,-12,-12,-12,-36,-60,-30,0,6,12,12,12,12,12,12",
        "-20,-2,17,-38,-92,-44,5,17,29,29,29,23,17,-14,-44,-14,17,23,29,29",
        "-48,-48,-48,-48,-48,-48,-48,-42,-36,-6,24,0,-24,36,96,48,0,48,96,96",
        "78,42,6,-30,-66,-36,-6,-6,-6,-36,-66,-36,-6,0,6,6,6,30,54,54",
        "42,42,42,-54,-150,-102,-54,6,66,42,18,6,-6,6,18,6,-6,18,42,42",
        "75,51,27,3,-21,-9,3,-3,-9,-39,-69,-39,-9,-3,3,3,3,3,3,3",
        "60,36,12,12,12,-6,-24,-18,-12,-48,-84,-36,12,12,12,12,12,12,12,12",
        "50,45,40,35,15,10,15,15,20,30,35,40,37,30,30,30,25,20,15,15",
        "100,88,85,65,25,15,0,0,0,0,0,0,0,0,0,0,0,0,0,0",
        "-55,-50,-45,-42,-35,-30,-19,0,0,0,0,0,0,0,0,0,0,0,0,0",
        "35,55,65,95,80,65,35,25,13,50,70,90,100,110,90,85,75,65,55,45",
        "120,80,0,-67,-120,-90,-35,-35,-61,0,-30,-50,0,12,30,25,20,15,10,5",
        "120,100,5,-10,-30,-50,-50,-48,-45,-25,-10,0,-25,-25,0,0,0,0,0,0",
        "61,70,120,61,-50,-120,-25,30,65,0,-22,-45,-61,-92,-100,-95,-90,-85,-80,-75",
        "30,30,61,85,90,70,61,61,50,80,35,35,80,100,80,75,70,65,60,55",
        "30,30,70,61,45,15,-15,-20,-15,20,25,30,35,38,40,38,35,32,30,28",
        "-15,-20,-30,-30,-5,15,35,35,35,30,20,15,0,0,-15,-12,-10,-8,-6,-4",
        "42,38,30,18,8,0,-6,-4,4,12,18,22,26,28,32,36,38,34,28,22",
        "56,52,44,28,10,-8,-12,-4,14,26,32,28,20,18,24,32,38,36,28,20",
        "32,28,22,12,4,0,2,6,10,14,16,18,20,24,28,32,34,30,24,18",
        "24,20,14,4,-8,-10,-4,8,18,24,28,34,40,46,50,52,48,42,34,26",
    };

    private final ExecutorService mBg = Executors.newSingleThreadExecutor();
    private final Handler mMain = new Handler(Looper.getMainLooper());
    private int mBand;
    private int[] mShown;
    private DolbyWidgets.EqCurve mCurve;
    private DolbyWidgets.EqBars mBars;
    private LinearLayout mTuner;

    static SharedPreferences userPresets(Context c) {
        return c.getSharedPreferences("dolby_presets", Context.MODE_PRIVATE);
    }

    @Override
    protected int titleRes() {
        return R.string.dolby_eq_title;
    }

    @Override
    protected void buildContent() {
        build();
    }

    @Override
    protected void refresh() {
        rebuild(this::build);
    }

    @Override
    protected void onDestroy() {
        mBg.shutdownNow();
        super.onDestroy();
    }

    private boolean curveView() {
        return mEngine.prefs().getBoolean("eq_curve", true);
    }

    private void build() {
        final int p = profile();
        final int n = mEngine.bandCount();
        mShown = mEngine.shownGains(p, n);
        mBand = Math.min(mBand, n - 1);
        final int[] freq = new int[n];
        final int[] idx = DolbyEngine.bandIndex(n);
        for (int i = 0; i < n; i++) freq[i] = DolbyEffect.GEQ_FREQ[idx[i]];

        // Preset
        final List<String> names = new ArrayList<>();
        final List<String> values = new ArrayList<>();
        for (int i = 0; i < PRESETS.length; i++) {
            names.add(getString(PRESET_NAMES[i]));
            values.add(PRESETS[i]);
        }
        for (Map.Entry<String, ?> e : new TreeMap<>(userPresets(this).getAll()).entrySet()) {
            names.add(e.getKey());
            values.add(String.valueOf(e.getValue()));
        }
        final String cur = mEngine.eqName(p);
        final int sel = cur == null ? 0 : names.indexOf(cur);
        mContent.addView(group(menuRow(DolbyIcons.EQ, R.string.dolby_eq_preset,
                cur == null ? getString(R.string.dolby_preset_flat) : cur,
                names.toArray(new CharSequence[0]), sel, w -> {
                    mEngine.setGains(DolbyEngine.parse(values.get(w)), names.get(w));
                    refresh();
                })));

        // Bands and view
        mContent.addView(title(R.string.dolby_eq_bands));
        final TextView bandsCap = caption(getString(R.string.dolby_eq_bands_caption));
        bandsCap.setPadding(dp(18), dp(10), dp(18), 0);
        final TextView viewCap = caption(getString(R.string.dolby_eq_view));
        viewCap.setPadding(dp(18), dp(4), dp(18), 0);
        mContent.addView(group(block(bandsCap,
                segmented(new CharSequence[] {getString(R.string.dolby_eq_n_bands, 10),
                                getString(R.string.dolby_eq_n_bands, 15), getString(R.string.dolby_eq_n_bands, 20)},
                        n == 10 ? 0 : n == 15 ? 1 : 2, w -> {
                            mEngine.setBandCount(w == 0 ? 10 : w == 1 ? 15 : 20);
                            refresh();
                        }),
                viewCap,
                segmented(new CharSequence[] {getString(R.string.dolby_eq_view_curve),
                                getString(R.string.dolby_eq_view_sliders)}, curveView() ? 0 : 1, w -> {
                            mEngine.prefs().edit().putBoolean("eq_curve", w == 0).apply();
                            refresh();
                        }))));

        // Curve or sliders
        final LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(10), dp(12), dp(10), dp(10));
        final TextView head = text(14, mC.onSurfaceVariant, 400, 100f);
        head.setText(getString(R.string.dolby_eq_drag, DolbyWidgets.hz(freq[0]), DolbyWidgets.hz(freq[n - 1])));
        head.setPadding(dp(8), 0, dp(8), dp(8));
        card.addView(head);
        final DolbyWidgets.OnBand onBand = (band, g, done) -> {
            mBand = band;
            mShown[band] = g;
            mEngine.setShownGains(mShown, getString(R.string.dolby_preset_custom));
            updateTuner(freq);
            if (mCurve != null) mCurve.set(freq, mShown, mBand);
            if (mBars != null) mBars.set(freq, mShown, mBand);
        };
        if (curveView()) {
            mCurve = new DolbyWidgets.EqCurve(this, mC);
            mCurve.set(freq, mShown, mBand);
            mCurve.setOnBand(onBand);
            mBars = null;
            card.addView(mCurve, lp(MATCH, WRAP));
        } else {
            mBars = new DolbyWidgets.EqBars(this, mC);
            mBars.set(freq, mShown, mBand);
            mBars.setOnBand(onBand);
            mCurve = null;
            card.addView(mBars, lp(MATCH, WRAP));
        }
        mContent.addView(group(card));

        // Band tuner
        mContent.addView(title(R.string.dolby_eq_tuner));
        mTuner = new LinearLayout(this);
        mTuner.setOrientation(LinearLayout.VERTICAL);
        mContent.addView(group(mTuner));
        updateTuner(freq);

        // More
        mContent.addView(title(R.string.dolby_eq_more));
        final String corr = mEngine.correctionName();
        mContent.addView(group(
                row(DolbyIcons.HP, getString(R.string.dolby_autoeq_title),
                        corr != null ? corr : getString(R.string.dolby_autoeq_summary), chevron(),
                        v -> pickCorrection()),
                row(DolbyIcons.SAVE, getString(R.string.dolby_save_title),
                        getString(R.string.dolby_save_summary), chevron(), v -> savePreset()),
                row(DolbyIcons.SHARE, getString(R.string.dolby_share_title),
                        getString(R.string.dolby_share_summary), chevron(), v -> sharePresets())));
        mContent.addView(footer(getString(R.string.dolby_eq_footer)));
    }

    private void updateTuner(int[] freq) {
        if (mTuner == null) return;
        mTuner.removeAllViews();
        final int n = mShown.length;
        final TextView cap = caption(getString(R.string.dolby_eq_tuner_caption));
        cap.setPadding(dp(18), dp(10), dp(18), 0);
        mTuner.addView(cap);
        final LinearLayout nav = new LinearLayout(this);
        nav.setGravity(Gravity.CENTER_VERTICAL);
        nav.setPadding(dp(10), 0, dp(10), 0);
        final ImageView prev = new ImageView(this), next = new ImageView(this);
        prev.setImageDrawable(new FilledIcon(DolbyIcons.LEFT, mC.onSurface));
        next.setImageDrawable(new FilledIcon(DolbyIcons.RIGHT, mC.onSurface));
        for (ImageView b : new ImageView[] {prev, next}) {
            b.setPadding(dp(12), dp(12), dp(12), dp(12));
            b.setBackground(ripple(shape(mC.cardHigh, dp(24)), dp(24)));
        }
        prev.setContentDescription(getString(R.string.dolby_eq_prev));
        next.setContentDescription(getString(R.string.dolby_eq_next));
        prev.setOnClickListener(v -> step(freq, -1));
        next.setOnClickListener(v -> step(freq, 1));
        final TextView label = text(15, mC.onSurface, 600, 100f);
        label.setGravity(Gravity.CENTER);
        label.setText(getString(R.string.dolby_eq_band_of, mBand + 1, n));
        nav.addView(prev, lp(dp(48), dp(48)));
        nav.addView(label, new LinearLayout.LayoutParams(0, WRAP, 1f));
        nav.addView(next, lp(dp(48), dp(48)));
        mTuner.addView(nav);
        mTuner.addView(slider(0, -150, 150, 1, mShown[mBand], v -> DolbyWidgets.db((int) v), true,
                (v, done) -> setBand(freq, (int) v)));
        ((TextView) ((LinearLayout) ((LinearLayout) mTuner.getChildAt(2)).getChildAt(0)).getChildAt(0))
                .setText(getString(R.string.dolby_eq_band_freq, mBand + 1, DolbyWidgets.hz(freq[mBand])));
        final LinearLayout steps = new LinearLayout(this);
        steps.setPadding(dp(16), dp(4), dp(16), dp(14));
        final int[][] actions = {{-1, R.string.dolby_eq_minus}, {0, R.string.dolby_eq_zero}, {1, R.string.dolby_eq_plus}};
        for (int[] a : actions) {
            final TextView b = button(mC.secondaryContainer, mC.onSecondaryContainer);
            b.setText(a[1]);
            b.setTextSize(14);
            b.setMinHeight(dp(40));
            b.setOnClickListener(v -> setBand(freq, a[0] == 0 ? 0 : mShown[mBand] + a[0]));
            final LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(40), 1f);
            lp.setMargins(a[0] == -1 ? 0 : dp(8), 0, 0, 0);
            steps.addView(b, lp);
        }
        mTuner.addView(steps);
    }

    private void step(int[] freq, int d) {
        mBand = Math.max(0, Math.min(mShown.length - 1, mBand + d));
        updateTuner(freq);
        if (mCurve != null) mCurve.set(freq, mShown, mBand);
        if (mBars != null) mBars.set(freq, mShown, mBand);
    }

    private void setBand(int[] freq, int g) {
        mShown[mBand] = Math.max(-150, Math.min(150, g));
        mEngine.setShownGains(mShown, getString(R.string.dolby_preset_custom));
        if (mCurve != null) mCurve.set(freq, mShown, mBand);
        if (mBars != null) mBars.set(freq, mShown, mBand);
        final LinearLayout box = (LinearLayout) mTuner.getChildAt(2);
        final DolbyWidgets.Slider s = (DolbyWidgets.Slider) box.getTag();
        s.setValue(mShown[mBand]);
        ((TextView) ((LinearLayout) box.getChildAt(0)).getChildAt(1)).setText(DolbyWidgets.db(mShown[mBand]));
    }

    // ---- presets ---------------------------------------------------------------------

    private void savePreset() {
        final EditText name = new EditText(this);
        name.setSingleLine();
        name.setHint(R.string.dolby_save_hint);
        final LinearLayout box = new LinearLayout(this);
        box.setPadding(dp(24), dp(8), dp(24), 0);
        box.addView(name, lp(MATCH, WRAP));
        new AlertDialog.Builder(this).setTitle(R.string.dolby_save_title).setView(box)
                .setPositiveButton(R.string.dolby_save_ok, (d, w) -> {
                    final String n = name.getText().toString().trim();
                    if (n.isEmpty()) return;
                    final String g = DolbyEngine.join(mEngine.gains(profile()));
                    userPresets(this).edit().putString(n, g).apply();
                    mEngine.setGains(DolbyEngine.parse(g), n);
                    Toast.makeText(this, getString(R.string.dolby_saved, n), Toast.LENGTH_SHORT).show();
                    refresh();
                })
                .setNegativeButton(android.R.string.cancel, null).show();
    }

    private void sharePresets() {
        final CharSequence[] items = {getString(R.string.dolby_share_export),
                getString(R.string.dolby_share_import), getString(R.string.dolby_share_delete)};
        choose(getString(R.string.dolby_share_title), null, items, -1, w -> {
            if (w == 0) {
                final Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT)
                        .addCategory(Intent.CATEGORY_OPENABLE).setType("application/json")
                        .putExtra(Intent.EXTRA_TITLE, "dolby-presets.json");
                startActivityForResult(i, REQ_EXPORT);
            } else if (w == 1) {
                final Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                        .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
                startActivityForResult(i, REQ_IMPORT);
            } else {
                deletePreset();
            }
        });
    }

    private void deletePreset() {
        final List<String> names = new ArrayList<>(new TreeMap<>(userPresets(this).getAll()).keySet());
        if (names.isEmpty()) {
            Toast.makeText(this, R.string.dolby_no_presets, Toast.LENGTH_SHORT).show();
            return;
        }
        choose(getString(R.string.dolby_share_delete), null, names.toArray(new CharSequence[0]), -1, w -> {
            userPresets(this).edit().remove(names.get(w)).apply();
            refresh();
        });
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        final Uri uri = data.getData();
        try {
            if (req == REQ_EXPORT) {
                final JSONArray a = new JSONArray();
                final Map<String, ?> all = userPresets(this).getAll();
                final String cur = mEngine.eqName(profile());
                if (all.isEmpty()) {
                    // Nothing saved yet: share the curve in use.
                    final JSONObject o = new JSONObject();
                    o.put("name", cur == null ? getString(R.string.dolby_preset_custom) : cur);
                    o.put("gains", new JSONArray(DolbyEngine.join(mEngine.gains(profile())).split(",")));
                    a.put(o);
                }
                for (Map.Entry<String, ?> e : new TreeMap<>(all).entrySet()) {
                    final JSONObject o = new JSONObject();
                    o.put("name", e.getKey());
                    final JSONArray g = new JSONArray();
                    for (int v : DolbyEngine.parse(String.valueOf(e.getValue()))) g.put(v);
                    o.put("gains", g);
                    a.put(o);
                }
                try (OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
                    out.write(new JSONObject().put("dolbyPresets", a).toString(2)
                            .getBytes(StandardCharsets.UTF_8));
                }
                Toast.makeText(this, getString(R.string.dolby_exported, a.length()), Toast.LENGTH_SHORT).show();
            } else if (req == REQ_IMPORT) {
                String json;
                try (InputStream in = getContentResolver().openInputStream(uri)) {
                    json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                }
                final JSONArray a = json.trim().startsWith("[") ? new JSONArray(json)
                        : new JSONObject(json).getJSONArray("dolbyPresets");
                final SharedPreferences.Editor e = userPresets(this).edit();
                int count = 0;
                for (int i = 0; i < a.length(); i++) {
                    final JSONObject o = a.getJSONObject(i);
                    final JSONArray g = o.getJSONArray("gains");
                    final int[] v = new int[20];
                    for (int k = 0; k < Math.min(20, g.length()); k++) v[k] = g.getInt(k);
                    e.putString(o.getString("name"), DolbyEngine.join(v));
                    count++;
                }
                e.apply();
                Toast.makeText(this, getString(R.string.dolby_imported, count), Toast.LENGTH_SHORT).show();
                refresh();
            }
        } catch (Exception ex) {
            Toast.makeText(this, R.string.dolby_share_failed, Toast.LENGTH_LONG).show();
        }
    }

    // ---- headphone correction --------------------------------------------------------

    private void pickCorrection() {
        if (mEngine.onSpeaker()) {
            new AlertDialog.Builder(this).setTitle(R.string.dolby_autoeq_title)
                    .setMessage(R.string.dolby_autoeq_connect)
                    .setPositiveButton(android.R.string.ok, null).show();
            return;
        }
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        final TextView info = text(14, mC.onSurfaceVariant, 400, 100f);
        info.setText(getString(R.string.dolby_autoeq_for, DolbyText.output(this)));
        box.addView(info);
        final EditText search = new EditText(this);
        search.setSingleLine();
        search.setHint(R.string.dolby_autoeq_search);
        box.addView(search, lp(MATCH, WRAP));
        final ProgressBar wait = new ProgressBar(this);
        box.addView(wait, lp(WRAP, WRAP));
        final ListView list = new ListView(this);
        box.addView(list, lp(MATCH, dp(320)));
        final AlertDialog dlg = new AlertDialog.Builder(this).setTitle(R.string.dolby_autoeq_title)
                .setView(box)
                .setNeutralButton(R.string.dolby_autoeq_off, (d, w) -> mEngine.setCorrection(null, null))
                .setNegativeButton(android.R.string.cancel, null).create();
        dlg.setOnDismissListener(d -> refresh());
        dlg.show();
        final List<DolbyAutoEq.Entry>[] all = new List[1];
        final List<DolbyAutoEq.Entry> shown = new ArrayList<>();
        final ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1,
                new ArrayList<>());
        list.setAdapter(adapter);
        final Runnable filter = () -> {
            if (all[0] == null) return;
            shown.clear();
            shown.addAll(DolbyAutoEq.search(all[0], search.getText().toString(), 200));
            adapter.clear();
            for (DolbyAutoEq.Entry e : shown) {
                adapter.add(e.name + (e.source.isEmpty() ? "" : "  ·  " + e.source));
            }
            adapter.notifyDataSetChanged();
        };
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                filter.run();
            }
        });
        mBg.execute(() -> {
            try {
                final List<DolbyAutoEq.Entry> l = DolbyAutoEq.index(this);
                mMain.post(() -> {
                    all[0] = l;
                    wait.setVisibility(View.GONE);
                    filter.run();
                });
            } catch (Exception e) {
                mMain.post(() -> {
                    wait.setVisibility(View.GONE);
                    info.setText(R.string.dolby_autoeq_offline);
                });
            }
        });
        list.setOnItemClickListener((parent, view, pos, id) -> {
            final DolbyAutoEq.Entry e = shown.get(pos);
            wait.setVisibility(View.VISIBLE);
            mBg.execute(() -> {
                try {
                    final int[] g = DolbyAutoEq.gains(e);
                    mMain.post(() -> {
                        mEngine.setCorrection(e.name, g);
                        Toast.makeText(this, getString(R.string.dolby_autoeq_applied, e.name),
                                Toast.LENGTH_SHORT).show();
                        dlg.dismiss();
                    });
                } catch (Exception ex) {
                    mMain.post(() -> {
                        wait.setVisibility(View.GONE);
                        Toast.makeText(this, R.string.dolby_autoeq_offline, Toast.LENGTH_LONG).show();
                    });
                }
            });
        });
    }
}
