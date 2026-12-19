/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.settings.exynos;

import android.content.Context;

/** Names, descriptions and symbols of the Dolby profiles and choices. */
final class DolbyText {

    private DolbyText() {}

    static int profileName(int p) {
        switch (p) {
            case DolbyEngine.PROFILE_MOVIE: return R.string.dolby_profile_movie;
            case DolbyEngine.PROFILE_MUSIC: return R.string.dolby_profile_music;
            case DolbyEngine.PROFILE_GAME: return R.string.dolby_profile_game;
            case DolbyEngine.PROFILE_VOICE: return R.string.dolby_profile_voice;
            case DolbyEngine.PROFILE_CUSTOM: return R.string.dolby_profile_custom;
            default: return R.string.dolby_profile_smart;
        }
    }

    static int profileDesc(int p) {
        switch (p) {
            case DolbyEngine.PROFILE_MOVIE: return R.string.dolby_profile_movie_desc;
            case DolbyEngine.PROFILE_MUSIC: return R.string.dolby_profile_music_desc;
            case DolbyEngine.PROFILE_GAME: return R.string.dolby_profile_game_desc;
            case DolbyEngine.PROFILE_VOICE: return R.string.dolby_profile_voice_desc;
            case DolbyEngine.PROFILE_CUSTOM: return R.string.dolby_profile_custom_desc;
            default: return R.string.dolby_profile_smart_desc;
        }
    }

    static String profileIcon(int p) {
        switch (p) {
            case DolbyEngine.PROFILE_MOVIE: return DolbyIcons.MOVIE;
            case DolbyEngine.PROFILE_MUSIC: return DolbyIcons.MUSIC;
            case DolbyEngine.PROFILE_GAME: return DolbyIcons.GAME;
            case DolbyEngine.PROFILE_VOICE: return DolbyIcons.VOICE;
            case DolbyEngine.PROFILE_CUSTOM: return DolbyIcons.CUSTOM;
            default: return DolbyIcons.SMART;
        }
    }

    static final int[] IEQ_NAMES = {R.string.dolby_ieq_off, R.string.dolby_ieq_detailed,
            R.string.dolby_ieq_balanced, R.string.dolby_ieq_warm};
    static final int[] IEQ_DESC = {R.string.dolby_ieq_off_desc, R.string.dolby_ieq_detailed_desc,
            R.string.dolby_ieq_balanced_desc, R.string.dolby_ieq_warm_desc};
    static final String[] IEQ_ICONS = {DolbyIcons.OFF, DolbyIcons.DETAILED, DolbyIcons.BALANCED,
            DolbyIcons.WARM};
    /** Tile order on the page: Off, Detailed, Balanced, Warm. */
    static final int[] IEQ_ORDER = {DolbyEngine.IEQ_OFF, DolbyEngine.IEQ_DETAILED,
            DolbyEngine.IEQ_BALANCED, DolbyEngine.IEQ_WARM};

    static final int[] BASS_CURVES = {R.string.dolby_bass_curve_balanced,
            R.string.dolby_bass_curve_sub, R.string.dolby_bass_curve_punch};
    static final int[] HEIGHT_MODES = {R.string.dolby_height_off, R.string.dolby_height_front,
            R.string.dolby_height_full};
    static final int[] STAGES = {R.string.dolby_stage_narrow, R.string.dolby_stage_natural,
            R.string.dolby_stage_wide, R.string.dolby_stage_ultra};
    static final int[] STAGE_VALUES = {16, 32, 48, 64};

    /** "On · Movie" or "Off", for Settings and the tile. */
    static String summary(Context c) {
        final DolbyEngine e = DolbyEngine.get(c);
        if (!e.masterEnabled()) return c.getString(R.string.dolby_master_disabled);
        if (!e.enabled()) return c.getString(R.string.dolby_off);
        return c.getString(R.string.dolby_on_profile, c.getString(profileName(e.profile())));
    }

    /** Where the sound goes, for the chip on the page. */
    static String output(Context c) {
        final DolbyEngine e = DolbyEngine.get(c);
        final String name = e.outputName();
        switch (e.port()) {
            case DolbyEffect.PORT_HEADPHONE: return c.getString(R.string.dolby_out_wired);
            case DolbyEffect.PORT_BLUETOOTH:
                return name.isEmpty() ? c.getString(R.string.dolby_out_bt)
                        : c.getString(R.string.dolby_out_bt_named, name);
            case DolbyEffect.PORT_USB:
                return name.isEmpty() ? c.getString(R.string.dolby_out_usb) : name;
            case DolbyEffect.PORT_HDMI: return c.getString(R.string.dolby_out_hdmi);
            case DolbyEffect.PORT_MIRACAST: return c.getString(R.string.dolby_out_cast);
            default: return c.getString(R.string.dolby_out_speaker);
        }
    }

    static String outputIcon(int port) {
        switch (port) {
            case DolbyEffect.PORT_HEADPHONE:
            case DolbyEffect.PORT_USB:
                return DolbyIcons.HP;
            case DolbyEffect.PORT_BLUETOOTH:
                return DolbyIcons.BT;
            default:
                return DolbyIcons.SPK;
        }
    }
}
