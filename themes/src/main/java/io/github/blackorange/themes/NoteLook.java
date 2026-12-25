package io.github.blackorange.themes;

import java.util.List;
import java.util.Map;

// The plate under a notification. Its text keeps the phone's colours, white at night and black by day, so the plate stays dark or
// light with it. Notifications that pop up over an app have a blurred plate of their own, and it is left alone
final class NoteLook {
    static final String GLASS = "glass", TINT = "tint", THEME = "import";
    // of an imported theme: fill and edge by day, fill and edge at night (0: the theme has none), width of the edge in tenths of a dp
    static final int PARTS = 5;

    static int solid(String look) { return look.equals(GLASS) ? 14 : 100; } // usual opacity, percent of what ZTE draws
    static int most(String look) { return look.equals(GLASS) ? 40 : 100; }  // more white would drown the white text

    static int fill(String look, int opacity, int accent, boolean night, int[] theme) {
        if (look.equals(THEME)) {
            int f = theme == null ? 0 : theme[night ? 2 : 0];
            if (f == 0) f = night ? 0xff1b1b1b : 0xffffffff;
            return opacity > 0 ? Math.round((f >>> 24) * opacity / 100f) << 24 | f & 0xffffff : f;
        }
        int p = opacity > 0 ? Math.min(opacity, most(look)) : solid(look), c;
        if (look.equals(GLASS)) { c = 0xffffff; if (!night) p = Math.min(100, p + 45); }
        else if (look.equals(TINT)) c = night ? Tone.mix(accent, 0xff0e0f12, .72f) : Tone.mix(accent, 0xffffffff, .80f);
        else c = night ? 0x1b1b1b : 0xffffff;
        return Math.round(2.55f * p) << 24 | c & 0xffffff;
    }

    static int edge(String look, boolean night, int[] theme) { return look.equals(THEME) ? theme == null ? 0 : theme[night ? 3 : 1] : !look.equals(GLASS) ? 0 : night ? 0x4dffffff : 0x99ffffff; }

    static void add(String look, int opacity, int accent, int[] theme, Arsc.Table t, Arsc.Builder b, Map<String, byte[]> files) {
        if (look.isEmpty() && (opacity == 0 || opacity == 100)) return;
        String n = "zte_notification_material_bg";
        int found = 0;
        for (Arsc.FileRes f : t.files) if (f.type.equals("drawable") && f.name.equals(n)) found++;
        if (found != 1) return;
        float width = look.equals(THEME) && theme != null ? theme[4] / 10f : 1;
        b.remove("drawable", n);
        for (boolean night : new boolean[]{false, true}) {
            String f = "res/drawable" + (night ? "-night" : "") + "/" + n + ".xml";
            files.put(f, plate(fill(look, opacity, accent, night, theme), edge(look, night, theme), width, night ? 0x30ffffff : 0x28000000));
            b.add("drawable", n, Arsc.config(night, 0), f);
        }
        // the head of an open group and the player: SystemUI draws the plates above with 85 %, these as they are
        for (String c : new String[]{"notification_children_container_header_bg_color", "media_notification_bg_color_zte"}) {
            List<Arsc.Variant> l = t.colors.get(c);
            if (l == null) continue;
            b.remove("color", c);
            for (Arsc.Variant v : l) {
                int k = fill(look, opacity, accent, v.night(), theme);
                b.add("color", c, v.config, Arsc.ARGB8, Math.round((k >>> 24) * .85f) << 24 | k & 0xffffff);
            }
        }
    }

    // What a card drawn for another phone looks like: fill, edge, width of the edge and radius of the corners in tenths of a dp.
    // null: not a card. scale: its pixels per dp
    static int[] card(int[] p, int w, int h, float scale) {
        boolean marks = false, only = true; // a stretchable picture as drawn has black marks in a frame of one pixel
        for (int i = 0; i < p.length; i++) {
            int x = i % w, y = i / w;
            if (x != 0 && y != 0 && x != w - 1 && y != h - 1) continue;
            if (p[i] == 0xff000000) marks = true; else if (p[i] >>> 24 != 0) only = false;
        }
        int m = marks && only ? 1 : 0, l = w, t = h, r = -1, b = -1;
        for (int y = m; y < h - m; y++) for (int x = m; x < w - m; x++) if (p[y * w + x] >>> 24 > 24) { l = Math.min(l, x); r = Math.max(r, x); t = Math.min(t, y); b = Math.max(b, y); }
        if (r - l < 12 || b - t < 12) return null;
        int cx = (l + r) / 2, cy = (t + b) / 2, fill = p[cy * w + cx];
        // from the middle of each side inwards until the picture is as plain as deep inside
        int wide = 99, sides = 0, opaque = 0, edge = 0, width = 0;
        float lively = -1;
        int[][] from = {{cx, t, 0, 1}, {cx, b, 0, -1}, {l, cy, 1, 0}, {r, cy, -1, 0}};
        for (int[] f : from) {
            int k = 0, best = 0;
            float far = 0;
            for (; k < 6 * scale; k++) {
                int c = p[(f[1] + f[3] * k) * w + f[0] + f[2] * k];
                float d = differ(c, fill);
                if (d > far && c >>> 24 > 40) { far = d; best = c; }
            }
            if (far < .12f) continue;
            int n = 0;
            for (k = 0; k < 6 * scale; k++) if (differ(p[(f[1] + f[3] * k) * w + f[0] + f[2] * k], best) < far * .5f) n++;
            wide = Math.min(wide, n);
            sides++;
            opaque += best >>> 24;
            if (Tone.vivid(best) > lively) { lively = Tone.vivid(best); edge = best; } // the sides may differ: one colour, not a mud of them all
        }
        if (sides >= 2) {
            edge = opaque / sides << 24 | edge & 0xffffff;
            width = Math.max(5, Math.min(30, Math.round(10f * wide / scale)));
        } else edge = 0;
        int d = 0;
        while (d < Math.min(r - l, b - t) / 2 && p[(t + d) * w + l + d] >>> 24 < 40) d++;
        return new int[]{fill, edge, width, Math.round(10 * d / .293f / scale)};
    }

    private static float differ(int a, int b) { return Math.max(Math.abs((a >>> 24) - (b >>> 24)) / 255f, (a >>> 24) < 24 ? 1 : Tone.dist(a, b)); }

    // SystemUI draws the plate with 216/255; brings back what was lost, and keeps the phone's text readable on it. 0: unusable
    static int usable(int c, boolean night) {
        int a = Math.min(255, Math.round((c >>> 24) * 255 / 216f));
        float l = Tone.light(c), dark = .1f; // the blurred screen behind it
        if (night) { if (l > .5f) a = Math.min(a, Math.round(255 * (.45f - dark) / (l - dark))); } // white text
        else if (l * a / 255f * .85f + dark * (1 - a / 255f) < .42f) return 0;                       // black text
        return a << 24 | c & 0xffffff;
    }

    // SystemUI looks for a shape in the first layer and rounds its corners itself
    private static byte[] plate(int fill, int edge, float width, int ripple) {
        Arsc.Node s = new Arsc.Node("shape").set("shape", 0x0101019a, 0x10, 0).add(new Arsc.Node("solid").set("color", 0x010101a5, Arsc.ARGB8, fill));
        if (edge != 0) s.add(new Arsc.Node("stroke").set("width", 0x01010159, 5, Arsc.dp(width)).set("color", 0x010101a5, Arsc.ARGB8, edge));
        return Arsc.xml(new Arsc.Node("ripple").set("color", 0x010101a5, Arsc.ARGB8, ripple).add(new Arsc.Node("item").add(s)));
    }
}
