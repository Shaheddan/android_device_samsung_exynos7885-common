/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.settings.exynos;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.PathParser;

import java.util.HashMap;
import java.util.Map;

/**
 * The symbol of every Performance profile and memory option, on a 24x24 grid: a body and
 * an accent part.
 *
 * Android 16 draws them bold: filled bodies, with a detail over a filled body cut out of it
 * (drawn in the colour of the shape behind). Android 17 draws the body as an outline and
 * the accent in a second colour (tertiary), so the two versions look clearly different.
 */
final class Glyphs {

    private static final int FILL = 0, STROKE = 1, LINE = 2;

    private static final class G {
        final Path body, accent;
        final int bodyType, accentType;

        G(String body, int bodyType, String accent, int accentType) {
            this.body = PathParser.createPathFromPathData(body);
            this.bodyType = bodyType;
            this.accent = accent.isEmpty() ? null : PathParser.createPathFromPathData(accent);
            this.accentType = accentType;
        }
    }

    private static final Map<String, G> GLYPHS = new HashMap<>();

    private static void put(String id, String body, int bodyType, String accent, int accentType) {
        GLYPHS.put(id, new G(body, bodyType, accent, accentType));
    }

    private static final String CHIP = "M4 6.5h16a1.5 1.5 0 0 1 1.5 1.5v7a1.5 1.5 0 0 1-1.5 1.5H4"
            + "A1.5 1.5 0 0 1 2.5 15V8A1.5 1.5 0 0 1 4 6.5ZM6 16.5v3M10 16.5v3M14 16.5v3M18 16.5v3";
    private static final String CELL1 = "M5.2 9.3h2.6v4.4H5.2Z", CELL2 = "M9.2 9.3h2.6v4.4H9.2Z",
            CELL3 = "M13.2 9.3h2.6v4.4h-2.6Z", CELL4 = "M17.2 9.3h2.6v4.4h-2.6Z";
    private static final String CARD = "M8.5 2.5h9A1.5 1.5 0 0 1 19 4v16a1.5 1.5 0 0 1-1.5 1.5h-11"
            + "A1.5 1.5 0 0 1 5 20V6Z";
    private static final String PINS = "M9.5 5.5v2.5M12.5 5.5v2.5M15.5 5.5v2.5";

    static {
        // Profiles: a leaf, a feather, waves, a bolt, a gauge, a flame, a rocket.
        put("stock", "M4 20C3.5 10 9.5 4 20.5 3.5 20 14.5 14 20.5 4 20Z", FILL,
                "M8 16 14.5 9.5M11.5 12.5V9M11.5 12.5H15", STROKE);
        put("light", "M20.5 3.5C14 4.5 10 8.5 8.8 15.2L10.8 17.2C17.5 16 20 11 20.5 3.5Z", FILL,
                "M3.5 20.5 17 7M14.6 12.4 17.4 12.6M16.6 9 19 9.2", STROKE);
        put("smooth", "M3 8.5c2.2-2 4-2 6 0s3.8 2 6 0 3.8-2 6 0M3 13.5c2.2-2 4-2 6 0s3.8 2 6 0 3.8-2 6 0",
                STROKE, "M3 18.5c2.2-2 4-2 6 0s3.8 2 6 0 3.8-2 6 0", STROKE);
        put("fast", "M14 2.5 6.5 13.5H12L11 21.5 18.5 10.5H13Z", FILL, "M1.8 9h3M1.3 13h3M1.8 17h3",
                STROKE);
        put("max", "M4 17a8 8 0 1 1 16 0", STROKE,
                "M12 17l4.2-5.2M10.2 17a1.8 1.8 0 1 0 3.6 0a1.8 1.8 0 1 0-3.6 0", STROKE);
        put("oc1", "M12 2.5c1 3.5 5.5 5.5 5.5 11a5.5 5.5 0 0 1-11 0c0-3 1.5-4.5 2.5-6.5.5 1.5 1.5 2.5"
                + " 2.5 3 .5-2.5.5-5 .5-7.5Z", FILL,
                "M12 21a2.5 2.5 0 0 0 2.5-2.5c0-2-2.5-3.5-2.5-5-1 1.5-2.5 3-2.5 5A2.5 2.5 0 0 0 12 21Z",
                FILL);
        put("oc2", "M12 2.5c3 2 4.5 5.5 4.5 9.5l1.5 3-2 2h-8l-2-2 1.5-3c0-4 1.5-7.5 4.5-9.5Z", FILL,
                "M10.2 10a1.8 1.8 0 1 0 3.6 0a1.8 1.8 0 1 0-3.6 0M10 18.5 12 22l2-3.5Z", FILL);

        // Background apps: one, two, three layers.
        put("apps:" + PerfProfiles.Memory.FEWER, "M12 7 21 12 12 17 3 12Z", FILL, "", LINE);
        put("apps:" + PerfProfiles.Memory.BALANCED, "M12 4.5 21 9.5 12 14.5 3 9.5Z", FILL,
                "M3 14.5 12 19.5 21 14.5", LINE);
        put("apps:" + PerfProfiles.Memory.MORE, "M12 3 21 7.5 12 12 3 7.5Z", FILL,
                "M3 12 12 16.5 21 12M3 16 12 20.5 21 16", LINE);
        // Compressed RAM: a RAM chip whose cells fill up.
        put("zram:25", CHIP, STROKE, CELL1, FILL);
        put("zram:50", CHIP, STROKE, CELL1 + CELL2, FILL);
        put("zram:75", CHIP, STROKE, CELL1 + CELL2 + CELL3, FILL);
        put("zram:100", CHIP, STROKE, CELL1 + CELL2 + CELL3 + CELL4, FILL);
        // Swap to storage: a storage card with more bars, crossed out when off.
        put("wb:0", CARD, FILL, PINS + "M2.5 2.5 21.5 21.5", STROKE);
        put("wb:512", CARD, FILL, PINS + "M9 17.5h6", STROKE);
        put("wb:1024", CARD, FILL, PINS + "M9 17.5h6M9 14.5h6", STROKE);
        put("wb:2048", CARD, FILL, PINS + "M9 17.5h6M9 14.5h6M9 11.5h6", STROKE);
    }

    private Glyphs() {}

    static boolean has(String id) {
        return id != null && GLYPHS.containsKey(id);
    }

    /**
     * Draws glyph `id` into the square (left, top, size).
     *
     * @param fg     the symbol's colour
     * @param accent Android 17: colour of the accent part
     * @param cut    Android 16: colour of the shape behind (details cut out of a solid body)
     */
    static void draw(Canvas c, String id, float left, float top, float size, int fg, int accent,
            int cut, Paint paint) {
        final G g = GLYPHS.get(id);
        if (g == null) return;
        final float s = size / 24f;
        c.save();
        c.translate(left, top);
        c.scale(s, s);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        if (!Ver.SEVENTEEN) {
            paint.setColor(fg);
            if (g.bodyType == FILL) {
                paint.setStyle(Paint.Style.FILL);
            } else {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(2.6f);
            }
            c.drawPath(g.body, paint);
            if (g.accent != null) {
                paint.setColor(g.bodyType == FILL && g.accentType != LINE ? cut : fg);
                if (g.accentType == FILL) {
                    paint.setStyle(Paint.Style.FILL);
                } else {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(g.accentType == LINE ? 2.4f : 2f);
                }
                c.drawPath(g.accent, paint);
            }
        } else {
            paint.setColor(fg);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.9f);
            c.drawPath(g.body, paint);
            if (g.accent != null) {
                paint.setColor(accent);
                if (g.accentType == FILL) {
                    paint.setStyle(Paint.Style.FILL);
                } else {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(2.1f);
                }
                c.drawPath(g.accent, paint);
            }
        }
        c.restore();
    }
}
