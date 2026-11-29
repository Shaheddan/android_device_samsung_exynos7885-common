/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.settings.exynos;

/**
 * Which look the pages use. The Android 16 branches draw solid symbols on Material
 * shapes and wavy indicators; the Android 17 branches draw two-tone symbols on squircles,
 * segmented bars and rings. This is the only file that differs between the two.
 */
final class Ver {
    static final boolean SEVENTEEN = false;

    private Ver() {}
}
