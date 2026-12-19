/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.settings.exynos;

import android.content.ComponentName;
import android.content.Context;
import android.graphics.drawable.Icon;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** Quick Settings tile: Dolby Atmos on and off, with the profile in use underneath. */
public class DolbyTile extends TileService {

    static void requestUpdate(Context c) {
        try {
            TileService.requestListeningState(c, new ComponentName(c, DolbyTile.class));
        } catch (RuntimeException ignored) {
        }
    }

    @Override
    public void onStartListening() {
        update();
    }

    @Override
    public void onClick() {
        final DolbyEngine e = DolbyEngine.get(this);
        if (e.masterEnabled()) e.setEnabled(!e.enabled());
        update();
    }

    private void update() {
        final Tile t = getQsTile();
        if (t == null) return;
        final DolbyEngine e = DolbyEngine.get(this);
        if (!e.masterEnabled()) {
            t.setLabel(getString(R.string.dolby_title));
            t.setSubtitle(getString(R.string.dolby_master_disabled));
            t.setState(Tile.STATE_UNAVAILABLE);
            t.updateTile();
            return;
        }
        final boolean on = e.enabled();
        t.setState(on ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        t.setLabel(getString(R.string.dolby_title));
        t.setSubtitle(on ? getString(DolbyText.profileName(e.profile())) : getString(R.string.dolby_off));
        t.setIcon(Icon.createWithResource(this, R.drawable.ic_qs_dolby));
        t.updateTile();
    }
}
