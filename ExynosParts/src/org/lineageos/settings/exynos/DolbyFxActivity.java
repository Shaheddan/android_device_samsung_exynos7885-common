/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.settings.exynos;

import android.view.View;
import android.widget.LinearLayout;

import java.util.Locale;

/**
 * Dolby Atmos > Sound effects: bass and clarity, volume, surround, stereo widening, spatial
 * audio (with the volume boost) and dialogue, for the profile in use.
 */
public class DolbyFxActivity extends DolbyPage {

    private static final String[] COUNTED = {DolbyEngine.P_BASS, DolbyEngine.P_VBASS,
            DolbyEngine.P_MID, DolbyEngine.P_TREBLE, DolbyEngine.P_OPTIMIZER,
            DolbyEngine.P_LEVELER, DolbyEngine.P_MODELER, DolbyEngine.P_WIDEN,
            DolbyEngine.P_SPATIAL, DolbyEngine.P_DIALOGUE, DolbyEngine.P_REVERB};

    /** How many effects are on (the surround switch for the output in use counts too). */
    static int countOn(DolbyEngine e, int p) {
        int n = 0;
        for (String k : COUNTED) if (e.getBool(p, k)) n++;
        if (e.getBool(p, e.onSpeaker() ? DolbyEngine.P_SPK_VIRT : DolbyEngine.P_HP_VIRT)) n++;
        return n;
    }

    @Override
    protected int titleRes() {
        return R.string.dolby_fx_title;
    }

    @Override
    protected void buildContent() {
        build();
    }

    @Override
    protected void refresh() {
        rebuild(this::build);
    }

    private boolean b(String k) {
        return mEngine.getBool(profile(), k);
    }

    private int i(String k) {
        return mEngine.getInt(profile(), k);
    }

    /** A switch that also shows or hides its own settings. */
    private LinearLayout toggle(String icon, int title, int summary, String key) {
        return switchRow(icon, title, summary, b(key), v -> {
            mEngine.setBool(key, v);
            mContent.postDelayed(this::refresh, 220);
        });
    }

    private LinearLayout pct(int label, String key, int min, int max) {
        return slider(label, min, max, 1, i(key), v -> Math.round(v) + "%", false,
                (v, done) -> mEngine.setInt(key, (int) v));
    }

    private LinearLayout num(int label, String key, int min, int max) {
        return slider(label, min, max, 1, i(key), v -> String.valueOf((int) v), false,
                (v, done) -> mEngine.setInt(key, (int) v));
    }

    private LinearLayout deg(int label, String key, int min, int max) {
        return slider(label, min, max, 1, i(key), v -> Math.round(v) + "°", false,
                (v, done) -> mEngine.setInt(key, (int) v));
    }

    private CharSequence[] names(int[] res) {
        final CharSequence[] s = new CharSequence[res.length];
        for (int k = 0; k < res.length; k++) s[k] = getString(res[k]);
        return s;
    }

    private void build() {
        final int p = profile();
        mContent.addView(caption(getString(R.string.dolby_fx_caption,
                getString(DolbyText.profileName(p)))));

        // Bass and clarity
        mContent.addView(fxHead(DolbyIcons.BASS, R.string.dolby_fx_bass_head, R.string.dolby_fx_bass_sub));
        final int curve = i(DolbyEngine.P_BASS_CURVE);
        mContent.addView(group(
                toggle(DolbyIcons.BASS, R.string.dolby_bass_title, R.string.dolby_bass_summary, DolbyEngine.P_BASS),
                b(DolbyEngine.P_BASS) ? block(
                        menuRow(null, R.string.dolby_bass_curve, getString(DolbyText.BASS_CURVES[curve]),
                                names(DolbyText.BASS_CURVES), curve,
                                w -> { mEngine.setInt(DolbyEngine.P_BASS_CURVE, w); refresh(); }),
                        pct(R.string.dolby_bass_level, DolbyEngine.P_BASS_LEVEL, 0, 100),
                        slider(R.string.dolby_bass_cutoff, 40, 250, 10, i(DolbyEngine.P_BASS_CUTOFF),
                                v -> (int) v + " Hz", false,
                                (v, done) -> mEngine.setInt(DolbyEngine.P_BASS_CUTOFF, (int) v))) : null,
                toggle(DolbyIcons.SPK, R.string.dolby_vbass_title, R.string.dolby_vbass_summary, DolbyEngine.P_VBASS),
                b(DolbyEngine.P_VBASS) ? block(pct(R.string.dolby_vbass_level, DolbyEngine.P_VBASS_LEVEL, 0, 100)) : null,
                toggle(DolbyIcons.VOICE, R.string.dolby_mid_title, R.string.dolby_mid_summary, DolbyEngine.P_MID),
                b(DolbyEngine.P_MID) ? block(pct(R.string.dolby_mid_level, DolbyEngine.P_MID_LEVEL, 0, 100)) : null,
                toggle(DolbyIcons.DETAILED, R.string.dolby_treble_title, R.string.dolby_treble_summary, DolbyEngine.P_TREBLE),
                b(DolbyEngine.P_TREBLE) ? block(pct(R.string.dolby_treble_level, DolbyEngine.P_TREBLE_LEVEL, 0, 100)) : null,
                toggle(DolbyIcons.FX, R.string.dolby_optimizer_title, R.string.dolby_optimizer_summary, DolbyEngine.P_OPTIMIZER)));

        // Volume
        mContent.addView(fxHead(DolbyIcons.VOLUME, R.string.dolby_fx_volume_head, R.string.dolby_fx_volume_sub));
        mContent.addView(group(
                toggle(DolbyIcons.VOLUME, R.string.dolby_leveler_title, R.string.dolby_leveler_summary, DolbyEngine.P_LEVELER),
                b(DolbyEngine.P_LEVELER) ? block(
                        num(R.string.dolby_leveler_amount, DolbyEngine.P_LEVELER_AMOUNT, 0, 10),
                        pct(R.string.dolby_volmax, DolbyEngine.P_VOLMAX, 0, 100)) : null,
                toggle(DolbyIcons.EQ, R.string.dolby_modeler_title, R.string.dolby_modeler_summary, DolbyEngine.P_MODELER)));

        // Surround
        final boolean spk = mEngine.onSpeaker();
        final String virtKey = spk ? DolbyEngine.P_SPK_VIRT : DolbyEngine.P_HP_VIRT;
        mContent.addView(fxHead(DolbyIcons.SURROUND, R.string.dolby_fx_surround_head,
                spk ? R.string.dolby_fx_surround_sub_spk : R.string.dolby_fx_surround_sub_hp));
        mContent.addView(group(
                toggle(DolbyIcons.SURROUND, spk ? R.string.dolby_surround_spk : R.string.dolby_surround_hp,
                        R.string.dolby_surround_summary, virtKey),
                b(virtKey) ? block(
                        switchRow(null, R.string.dolby_decoder_title, R.string.dolby_decoder_summary,
                                b(DolbyEngine.P_DECODER), v -> mEngine.setBool(DolbyEngine.P_DECODER, v)),
                        pct(R.string.dolby_virt_strength, DolbyEngine.P_VIRT_STRENGTH, 0, 100),
                        pct(R.string.dolby_surround_boost, DolbyEngine.P_SURROUND_BOOST, 0, 100),
                        deg(R.string.dolby_front_angle, DolbyEngine.P_FRONT, 5, 30),
                        deg(R.string.dolby_surround_angle, DolbyEngine.P_SURROUND, 5, 30),
                        deg(R.string.dolby_height_angle, DolbyEngine.P_HEIGHT, 5, 30),
                        pct(R.string.dolby_diffusion, DolbyEngine.P_DIFFUSION, 0, 100),
                        pct(R.string.dolby_room, DolbyEngine.P_ROOM, 0, 100)) : null));

        // Stereo widening
        mContent.addView(fxHead(DolbyIcons.WIDEN, R.string.dolby_fx_widen_head, R.string.dolby_fx_widen_sub));
        final int amount = i(DolbyEngine.P_WIDEN_AMOUNT);
        int stage = -1;
        for (int k = 0; k < DolbyText.STAGE_VALUES.length; k++) if (DolbyText.STAGE_VALUES[k] == amount) stage = k;
        mContent.addView(group(
                toggle(DolbyIcons.WIDEN, R.string.dolby_widen_title, R.string.dolby_widen_summary, DolbyEngine.P_WIDEN),
                b(DolbyEngine.P_WIDEN) ? block(
                        menuRow(null, R.string.dolby_stage, stage >= 0 ? getString(DolbyText.STAGES[stage])
                                        : getString(R.string.dolby_stage_custom, amount),
                                names(DolbyText.STAGES), stage,
                                w -> { mEngine.setInt(DolbyEngine.P_WIDEN_AMOUNT, DolbyText.STAGE_VALUES[w]); refresh(); }),
                        num(R.string.dolby_stage_width, DolbyEngine.P_WIDEN_AMOUNT, DolbyEngine.WIDEN_MIN,
                                DolbyEngine.WIDEN_MAX)) : null));

        // Spatial audio, and the volume boost
        mContent.addView(fxHead(DolbyIcons.SPATIAL, R.string.dolby_fx_spatial_head, R.string.dolby_fx_spatial_sub));
        final int hm = i(DolbyEngine.P_HEIGHT_MODE);
        final LinearLayout boost = slider(R.string.dolby_boost_title, 0, DolbyEngine.BOOST_MAX, 5,
                mEngine.boost(), v -> v <= 0 ? getString(R.string.dolby_boost_off)
                        : String.format(Locale.ROOT, "+%.1f dB", v / 10f).replace(".0 ", " "), false,
                (v, done) -> {
                    if (done) mEngine.setBoost(Math.round(v));
                });
        boost.addView(caption(getString(R.string.dolby_boost_summary)));
        mContent.addView(group(
                toggle(DolbyIcons.SPATIAL, R.string.dolby_spatial_title, R.string.dolby_spatial_summary, DolbyEngine.P_SPATIAL),
                b(DolbyEngine.P_SPATIAL) ? block(
                        menuRow(null, R.string.dolby_height_mode, getString(DolbyText.HEIGHT_MODES[hm]),
                                names(DolbyText.HEIGHT_MODES), hm,
                                w -> { mEngine.setInt(DolbyEngine.P_HEIGHT_MODE, w); refresh(); }),
                        pct(R.string.dolby_spatial_amount, DolbyEngine.P_SPATIAL_AMOUNT, 0, 100),
                        deg(R.string.dolby_spatial_angle, DolbyEngine.P_SPATIAL_ANGLE, 15, 90)) : null,
                boost));

        // Dialogue
        mContent.addView(fxHead(DolbyIcons.DIALOG, R.string.dolby_fx_dialog_head, R.string.dolby_fx_dialog_sub));
        mContent.addView(group(
                toggle(DolbyIcons.DIALOG, R.string.dolby_dialogue_title, R.string.dolby_dialogue_summary, DolbyEngine.P_DIALOGUE),
                b(DolbyEngine.P_DIALOGUE) ? block(
                        num(R.string.dolby_dialogue_amount, DolbyEngine.P_DIALOGUE_AMOUNT, 0, 16),
                        num(R.string.dolby_ducking, DolbyEngine.P_DUCKING, 0, 16)) : null,
                toggle(DolbyIcons.REVERB, R.string.dolby_reverb_title, R.string.dolby_reverb_summary, DolbyEngine.P_REVERB),
                b(DolbyEngine.P_REVERB) ? block(num(R.string.dolby_reverb_amount, DolbyEngine.P_REVERB_AMOUNT, 0, 9)) : null));

        final View spacer = new View(this);
        mContent.addView(spacer, lp(MATCH, dp(16)));
        mContent.addView(group(row(DolbyIcons.RESET, getString(R.string.dolby_reset_title,
                getString(DolbyText.profileName(p))), getString(R.string.dolby_reset_summary), null,
                v -> new android.app.AlertDialog.Builder(this)
                        .setTitle(getString(R.string.dolby_reset_title, getString(DolbyText.profileName(p))))
                        .setMessage(R.string.dolby_reset_confirm)
                        .setPositiveButton(R.string.dolby_reset_ok, (d, w) -> {
                            mEngine.resetProfile(p);
                            android.widget.Toast.makeText(this, getString(R.string.dolby_reset_done,
                                    getString(DolbyText.profileName(p))), android.widget.Toast.LENGTH_SHORT).show();
                        })
                        .setNegativeButton(android.R.string.cancel, null).show())));
    }
}
