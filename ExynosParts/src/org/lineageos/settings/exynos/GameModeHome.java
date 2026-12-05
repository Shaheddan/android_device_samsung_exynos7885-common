/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.settings.exynos;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/**
 * Game Mode's own app drawer icon. A small activity of its own (in its own task) rather than
 * an alias of Performance, so it doesn't just bring back an open Performance page: it opens
 * the Game Mode page and gets out of the way. The page's "Show in app drawer" switch turns
 * this component off.
 */
public class GameModeHome extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        startActivity(new Intent(this, PerformanceActivity.class)
                .putExtra(PerformanceActivity.EXTRA_SECTION, PerformanceActivity.SECTION_GAMING));
        finish();
    }
}
