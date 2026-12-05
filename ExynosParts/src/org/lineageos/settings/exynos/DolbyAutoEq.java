/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.settings.exynos;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.zip.GZIPInputStream;

/**
 * Headphone correction: measured curves for thousands of headphones (the AutoEq project,
 * as packed by the DolbyProfiles repository the Lunaris app reads), turned into the 20
 * Dolby equalizer bands. The list is downloaded once and kept for a week; a curve is
 * downloaded when it is picked. Call from a background thread.
 */
final class DolbyAutoEq {

    private static final String BASE = "https://raw.githubusercontent.com/Pong-Development/DolbyProfiles/main";
    private static final long KEEP_MS = 7L * 24 * 3600 * 1000;

    static final class Entry {
        final String id, name, source, rig, key;

        Entry(String id, String name, String source, String rig, String key) {
            this.id = id;
            this.name = name;
            this.source = source;
            this.rig = rig;
            this.key = key;
        }
    }

    private DolbyAutoEq() {}

    private static byte[] fetch(String url) throws IOException {
        final HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        c.setRequestProperty("User-Agent", "ExynosParts-Dolby/1.0");
        try (InputStream in = c.getInputStream()) {
            final ByteArrayOutputStream out = new ByteArrayOutputStream();
            final byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return out.toByteArray();
        } finally {
            c.disconnect();
        }
    }

    private static String gunzip(byte[] data) throws IOException {
        try (InputStream in = new GZIPInputStream(new java.io.ByteArrayInputStream(data))) {
            final ByteArrayOutputStream out = new ByteArrayOutputStream();
            final byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return out.toString(StandardCharsets.UTF_8.name());
        }
    }

    /** All headphones, from the copy on the phone when it's fresh enough. */
    static List<Entry> index(Context c) throws Exception {
        final File f = new File(c.getFilesDir(), "autoeq_index.json");
        String json = null;
        if (f.exists() && System.currentTimeMillis() - f.lastModified() < KEEP_MS) {
            try (FileInputStream in = new FileInputStream(f)) {
                json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
        }
        if (json == null) {
            try {
                json = gunzip(fetch(BASE + "/index.json.gz"));
                try (FileOutputStream out = new FileOutputStream(f)) {
                    out.write(json.getBytes(StandardCharsets.UTF_8));
                }
            } catch (IOException e) {
                if (!f.exists()) throw e;
                try (FileInputStream in = new FileInputStream(f)) {
                    json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                }
            }
        }
        final JSONArray a = new JSONObject(json).getJSONArray("profiles");
        final List<Entry> list = new ArrayList<>(a.length());
        for (int i = 0; i < a.length(); i++) {
            final JSONObject o = a.getJSONObject(i);
            final String name = o.optString("name");
            list.add(new Entry(o.getString("id"), name, o.optString("source"),
                    o.optString("measurementRig"), o.optString("searchKey", key(name))));
        }
        return list;
    }

    static String key(String s) {
        return s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    static List<Entry> search(List<Entry> all, String query, int max) {
        final String q = key(query);
        final List<Entry> out = new ArrayList<>();
        for (Entry e : all) {
            if (q.isEmpty() || e.key.contains(q)) {
                out.add(e);
                if (out.size() >= max) break;
            }
        }
        return out;
    }

    /** The headphone's correction as 20 Dolby band gains (tenths of a dB). */
    static int[] gains(Entry e) throws Exception {
        final JSONObject o = new JSONObject(gunzip(fetch(BASE + "/profiles/" + e.id + ".json.gz")));
        return parse(o.getString("graphicEq"));
    }

    /** "GraphicEQ: 20 -0.6; 21 -0.2; ..." read at the band centres (log-frequency steps). */
    static int[] parse(String graphicEq) {
        String s = graphicEq.trim();
        final int colon = s.indexOf(':');
        if (colon >= 0) s = s.substring(colon + 1);
        final List<double[]> pts = new ArrayList<>();
        for (String part : s.split(";")) {
            final String[] fv = part.trim().split("\\s+");
            if (fv.length < 2) continue;
            try {
                pts.add(new double[] {Double.parseDouble(fv[0]), Double.parseDouble(fv[1])});
            } catch (NumberFormatException ignored) {
            }
        }
        final int[] g = new int[20];
        if (pts.isEmpty()) return g;
        for (int i = 0; i < 20; i++) {
            final double f = DolbyEffect.GEQ_FREQ[i];
            double v;
            if (f <= pts.get(0)[0]) {
                v = pts.get(0)[1];
            } else if (f >= pts.get(pts.size() - 1)[0]) {
                v = pts.get(pts.size() - 1)[1];
            } else {
                int k = 1;
                while (pts.get(k)[0] < f) k++;
                final double[] a = pts.get(k - 1), b = pts.get(k);
                final double t = (Math.log(f) - Math.log(a[0])) / (Math.log(b[0]) - Math.log(a[0]));
                v = a[1] + (b[1] - a[1]) * t;
            }
            g[i] = Math.max(-150, Math.min(150, (int) Math.round(v * 10)));
        }
        return g;
    }
}
