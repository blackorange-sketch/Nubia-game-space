package io.github.blackorange.themes;

import java.util.HashMap;
import java.util.Map;

// Colours of app icons, on plain pixels: a sign cut out of a picture, its colours on a dark plate, a whole icon in one tone
final class Tone {
    static float step(float a, float b, float x) { float t = Math.max(0, Math.min(1, (x - a) / (b - a))); return t * t * (3 - 2 * t); }

    static float dist(int a, int b) {
        int r = (a >> 16 & 255) - (b >> 16 & 255), g = (a >> 8 & 255) - (b >> 8 & 255), k = (a & 255) - (b & 255);
        return (float) Math.sqrt(.3 * r * r + .5 * g * g + .2 * k * k) / 255f;
    }

    static float light(int c) { return (.299f * (c >> 16 & 255) + .587f * (c >> 8 & 255) + .114f * (c & 255)) / 255; }
    static float vivid(int c) { int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255, m = Math.max(r, Math.max(g, b)); return m == 0 ? 0 : (m - Math.min(r, Math.min(g, b))) / 255f; }
    static float cover(int[] p) { int n = 0; for (int x : p) if (x >>> 24 > 200) n++; return n / (float) p.length; }

    // what lies under the sign of a picture filled to the edges: one colour or an even gradient, judged by its rim
    static final class Plate {
        final int color, size;
        final boolean picture; // a photo or a drawing: no plate a sign could be lifted from
        private final float[][] k = new float[3][3];
        private final int[] deep; // steps to the nearest transparent pixel, up to 32

        Plate(int[] p, int s) {
            size = s;
            deep = new int[s * s];
            for (int y = 0; y < s; y++) for (int x = 0; x < s; x++) { int i = y * s + x; deep[i] = p[i] >>> 24 < 200 ? 0 : Math.min(32, 1 + Math.min(x == 0 ? 0 : deep[i - 1], y == 0 ? 0 : deep[i - s])); }
            for (int y = s - 1; y >= 0; y--) for (int x = s - 1; x >= 0; x--) { int i = y * s + x; if (deep[i] > 0) deep[i] = Math.min(deep[i], 1 + Math.min(x == s - 1 ? 0 : deep[i + 1], y == s - 1 ? 0 : deep[i + s])); }
            int n = 0;
            int[] at = new int[s * s];
            for (int i = 0; i < p.length; i++) if (deep[i] >= 13 && deep[i] <= 16) at[n++] = i;
            float near = 9;
            for (int round = 0; round < 4; round++) { // fitted again without what stands out: signs reaching the edge
                double[][] m = new double[3][6];
                int used = 0;
                for (int j = 0; j < n; j++) {
                    int i = at[j];
                    if (round > 0 && dist(p[i], at(i)) > near) continue;
                    used++;
                    double[] v = {1, (double) (i % s) / s - .5, (double) (i / s) / s - .5};
                    for (int a = 0; a < 3; a++) {
                        for (int b = 0; b < 3; b++) m[a][b] += v[a] * v[b];
                        for (int c = 0; c < 3; c++) m[a][3 + c] += v[a] * (p[i] >> 16 - 8 * c & 255);
                    }
                }
                if (used < 40) break;
                for (int a = 0; a < 3; a++) m[a][a] += 1e-3;
                for (int a = 0; a < 3; a++) for (int b = 0; b < 3; b++) if (b != a) { double f = m[b][a] / m[a][a]; for (int c = a; c < 6; c++) m[b][c] -= f * m[a][c]; }
                for (int c = 0; c < 3; c++) for (int a = 0; a < 3; a++) k[c][a] = (float) (m[a][3 + c] / m[a][a]);
                near = round == 0 ? .25f : .14f;
            }
            int good = 0;
            for (int j = 0; j < n; j++) if (dist(p[at[j]], at(at[j])) < .15f) good++;
            picture = good < n * .6f;
            color = at(s / 2 * s + s / 2);
        }

        int at(int i) {
            float x = (float) (i % size) / size - .5f, y = (float) (i / size) / size - .5f;
            int r = 0xff;
            for (float[] c : k) r = r << 8 | Math.max(0, Math.min(255, Math.round(c[0] + c[1] * x + c[2] * y)));
            return r;
        }

        // how much a pixel belongs to the sign; the shine and shade along the edge of the plate do not
        float sign(int c, int i) { return step(.10f, .30f, dist(c, at(i))) * step(7, 13, deep[i]); }
    }

    // the usual colour of the sign, or of the whole picture without a plate
    static int main(int[] p, Plate under) {
        Map<Integer, Integer> n = new HashMap<>();
        for (int i = 0; i < p.length; i += 3) if (p[i] >>> 24 > 200 && (under == null || under.sign(p[i], i) > .6f)) count(n, p[i]);
        return top(n);
    }

    static void count(Map<Integer, Integer> n, int c) { int k = c & 0xf0f0f0; Integer v = n.get(k); n.put(k, v == null ? 1 : v + 1); }
    static int top(Map<Integer, Integer> n) {
        int best = 0xffffff, t = 0;
        for (Map.Entry<Integer, Integer> e : n.entrySet()) if (e.getValue() > t) { t = e.getValue(); best = e.getKey() | 0x080808; }
        return 0xff000000 | best;
    }

    // the sign of a picture in one colour; details stay visible as a lighter tone
    static void sign(int[] p, Plate under, int color) {
        int main = main(p, under);
        for (int i = 0; i < p.length; i++) {
            float a = (p[i] >>> 24) / 255f;
            if (under != null) a *= under.sign(p[i], i);
            a *= 1 - .6f * step(.15f, .8f, dist(p[i], main));
            p[i] = Math.round(255 * a) << 24 | color & 0xffffff;
        }
    }

    // the sign in its own colours, for a dark plate. A white or black sign takes the colour its plate had
    static void night(int[] p, Plate under, int plate) {
        boolean lend = vivid(plate) > .22f;
        int tint = lend ? bright(plate) : 0xfff2f3f5, main = main(p, under);
        boolean pale = lend && light(main) > .7f && vivid(main) < .4f, plain = pale || vivid(main) < .14f; // else its white parts are details of a coloured sign
        for (int i = 0; i < p.length; i++) {
            float a = (p[i] >>> 24) / 255f;
            if (under != null) a *= under.sign(p[i], i);
            int c = p[i];
            float grey = 1 - step(pale ? .4f : .10f, pale ? .55f : .24f, vivid(c));
            if (plain && grey > 0) c = mix(c, tint, grey * step(.0f, .3f, lend ? 1 : 1 - light(c))); // black turns white, white stays or is lent the plate's colour
            c = mix(c, bright(c), 1);
            p[i] = Math.round(255 * a) << 24 | c & 0xffffff;
        }
    }

    // light enough to be seen on black, the hue stays
    static int bright(int c) {
        float l = light(c), k = .42f;
        if (l >= k) return c;
        return mix(c, 0xffffffff, (k - l) / (1 - l));
    }

    // a whole icon in greys (color 0) or in shades of one colour, its own contrast stretched
    static void tone(int[] p, int color) {
        int[] h = new int[256];
        int all = 0;
        for (int x : p) if (x >>> 24 > 128) { h[Math.round(light(x) * 255)]++; all++; }
        if (all == 0) return;
        int lo = 0, hi = 255;
        for (int n = 0; lo < 255 && (n += h[lo]) < all * .02f; ) lo++;
        for (int n = 0; hi > 0 && (n += h[hi]) < all * .02f; ) hi--;
        float a = lo / 255f, b = hi / 255f, need = .45f;
        if (b - a < need) { float m = (a + b) / 2; a = Math.max(0, Math.min(1 - need, m - need / 2)); b = a + need; }
        int[] to = new int[256];
        for (int i = 0; i < 256; i++) {
            float t = Math.max(0, Math.min(1, (i / 255f - a) / (b - a)));
            if (color == 0) { int g = Math.round(24 + 222 * t); to[i] = g << 16 | g << 8 | g; }
            else {
                int dark = mix(color, 0xff0c0d10, .80f), pale = mix(color, 0xffffffff, light(color) > .75f ? .5f : .82f);
                to[i] = (t < .55f ? mix(dark, color, t / .55f) : mix(color, pale, (t - .55f) / .45f)) & 0xffffff;
            }
        }
        for (int i = 0; i < p.length; i++) p[i] = p[i] & 0xff000000 | to[Math.round(light(p[i]) * 255)];
    }

    static int mix(int a, int b, float t) {
        int r = 0xff;
        for (int s = 16; s >= 0; s -= 8) r = r << 8 | Math.round((a >> s & 255) * (1 - t) + (b >> s & 255) * t);
        return r;
    }
}
