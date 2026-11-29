/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.settings.exynos;

import android.content.Intent;
import android.graphics.drawable.Icon;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** Quick Settings tile for Extreme Charging Mode. */
public class ExtremeChargingTile extends TileService {

    @Override
    public void onStartListening() {
        update();
    }

    @Override
    public void onClick() {
        final boolean on = ExtremeCharging.isOn(this);
        ExtremeCharging.set(this, !on);
        update();
    }

    private void update() {
        final Tile tile = getQsTile();
        if (tile == null) return;
        final Intent b = ExtremeCharging.battery(this);
        final int reason = ExtremeCharging.reason(this, b);
        tile.setIcon(Icon.createWithResource(this, R.drawable.ic_qs_extreme));
        tile.setLabel(getString(R.string.extreme_tile));
        if (ExtremeCharging.isOn(this)) {
            tile.setState(Tile.STATE_ACTIVE);
            tile.setSubtitle(getString(R.string.extreme_tile_on));
        } else if (reason == ExtremeCharging.OK) {
            tile.setState(Tile.STATE_INACTIVE);
            tile.setSubtitle(getString(R.string.extreme_tile_off));
        } else {
            tile.setState(Tile.STATE_UNAVAILABLE);
            tile.setSubtitle(getString(reason == ExtremeCharging.BYPASS
                    ? R.string.extreme_tile_bypass : R.string.extreme_tile_unavailable));
        }
        tile.updateTile();
    }
}
