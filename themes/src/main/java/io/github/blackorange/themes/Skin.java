package io.github.blackorange.themes;

// How the panel of an imported theme is painted, read from its pictures whatever the theme is: plate of a switched-on tile (two
// colours, for a gradient), its sign, the brightness slider, the player, the volume panel. No Android classes here
final class Skin {
    static final int LEFT = 0, RIGHT = 1, SIGN = 2, TRACK = 3, TRACK_EDGE = 4, TRACK_WIDTH = 5, LEVEL_A = 6, LEVEL_B = 7, LEVEL_EDGE = 8, LEVEL_WIDTH = 9, PLAYER = 10, VEIL = 11, SLIDER = 12, ROUND = 13, PARTS = 14;
    // widths are in tenths of a dp, ROUND in percent of a full circle; 0 anywhere: the theme does not say

    static final int RING = 4; // index in paint(): the middle is empty, only a ring is drawn

    // colours of a picture at its left and right, its edge and the width of that; whether it is only a ring; percent of roundness
    static int[] paint(int[] p, int w, int h, float scale) {
        int[] c = NoteLook.card(p, w, h, scale);
        if (c == null) return null;
        int y = h / 2, l = p[y * w + w / 5], r = p[y * w + w - 1 - w / 5], mid = p[y * w + w / 2];
        boolean ring = mid >>> 24 < 16;
        if (ring) { l = side(p, w, y, 0, 1); r = side(p, w, y, w - 1, -1); }
        else { if (l >>> 24 < 16) l = mid; if (r >>> 24 < 16) r = mid; }
        return new int[]{l, r, c[1], c[2], ring ? 1 : 0, Math.round(c[3] / 10f * scale * 200 / Math.min(w, h))};
    }

    // the strongest colour from a side towards the middle
    private static int side(int[] p, int w, int y, int x, int step) {
        int best = 0;
        for (int i = 0; i < w / 3; i++) { int c = p[y * w + x + step * i]; if (c >>> 24 > best >>> 24) best = c; }
        return best;
    }

    static int fade(int c, float k) { return Math.min(255, Math.round((c >>> 24) * k)) << 24 | c & 0xffffff; }

    // as seen over the dimmed blurred screen
    static int over(int c) { return Tone.mix(0xff2a2a2c, c | 0xff000000, (c >>> 24) / 255f); }

    static boolean seen(int sign, int ground) { return Tone.dist(sign, over(ground)) > .28f; }
    static int readable(int sign, int ground) { return sign != 0 && seen(sign, ground) ? sign | 0xff000000 : Tone.light(over(ground)) > .6f ? 0xff202124 : 0xffffffff; }

    static boolean has(int[] s, int part) { return s != null && s.length == PARTS && s[part] != 0; }
    static boolean slider(int[] s) { return has(s, TRACK) || has(s, LEVEL_A) || has(s, LEVEL_EDGE); }

    // the sun lies on the level or, when it is low, on the track: it has to be seen on both
    static int sun(int sun, int[] s) {
        int level = has(s, LEVEL_A) ? s[LEVEL_A] : has(s, LEVEL_EDGE) ? 0x30ffffff : 0xffffffff, track = has(s, TRACK) ? s[TRACK] : 0x24ffffff;
        if (sun != 0 && seen(sun, level) && seen(sun, track)) return sun | 0xff000000;
        return seen(0xffffffff, level) && seen(0xffffffff, track) ? 0xffffffff : 0xff8a8a8a;
    }
}
