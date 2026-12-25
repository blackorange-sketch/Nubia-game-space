package io.github.blackorange.themes;

import java.util.List;
import java.util.Map;

// The plate under a notification. Its text keeps the phone's colours, white at night and black by day, so the plate stays dark or
// light with it. Notifications that pop up over an app have a blurred plate of their own, and it is left alone
final class NoteLook {
    static final String GLASS = "glass", TINT = "tint";

    static int solid(String look) { return look.equals(GLASS) ? 14 : 100; } // usual opacity, percent of what ZTE draws
    static int most(String look) { return look.equals(GLASS) ? 40 : 100; }  // more white would drown the white text

    static int fill(String look, int opacity, int accent, boolean night) {
        int p = opacity > 0 ? Math.min(opacity, most(look)) : solid(look), c;
        if (look.equals(GLASS)) { c = 0xffffff; if (!night) p = Math.min(100, p + 45); }
        else if (look.equals(TINT)) c = night ? Tone.mix(accent, 0xff0e0f12, .72f) : Tone.mix(accent, 0xffffffff, .80f);
        else c = night ? 0x1b1b1b : 0xffffff;
        return Math.round(2.55f * p) << 24 | c & 0xffffff;
    }

    static int edge(String look, boolean night) { return !look.equals(GLASS) ? 0 : night ? 0x4dffffff : 0x99ffffff; }

    static void add(String look, int opacity, int accent, Arsc.Table t, Arsc.Builder b, Map<String, byte[]> files) {
        if (look.isEmpty() && (opacity == 0 || opacity == 100)) return;
        String n = "zte_notification_material_bg";
        int found = 0;
        for (Arsc.FileRes f : t.files) if (f.type.equals("drawable") && f.name.equals(n)) found++;
        if (found != 1) return;
        b.remove("drawable", n);
        for (boolean night : new boolean[]{false, true}) {
            String f = "res/drawable" + (night ? "-night" : "") + "/" + n + ".xml";
            files.put(f, plate(fill(look, opacity, accent, night), edge(look, night), night ? 0x30ffffff : 0x28000000));
            b.add("drawable", n, Arsc.config(night, 0), f);
        }
        // the head of an open group and the player: SystemUI draws the plates above with 85 %, these as they are
        for (String c : new String[]{"notification_children_container_header_bg_color", "media_notification_bg_color_zte"}) {
            List<Arsc.Variant> l = t.colors.get(c);
            if (l == null) continue;
            b.remove("color", c);
            for (Arsc.Variant v : l) {
                int k = fill(look, opacity, accent, v.night());
                b.add("color", c, v.config, Arsc.ARGB8, Math.round((k >>> 24) * .85f) << 24 | k & 0xffffff);
            }
        }
    }

    // SystemUI looks for a shape in the first layer and rounds its corners itself
    private static byte[] plate(int fill, int edge, int ripple) {
        Arsc.Node s = new Arsc.Node("shape").set("shape", 0x0101019a, 0x10, 0).add(new Arsc.Node("solid").set("color", 0x010101a5, Arsc.ARGB8, fill));
        if (edge != 0) s.add(new Arsc.Node("stroke").set("width", 0x01010159, 5, Arsc.dp(1)).set("color", 0x010101a5, Arsc.ARGB8, edge));
        return Arsc.xml(new Arsc.Node("ripple").set("color", 0x010101a5, Arsc.ARGB8, ripple).add(new Arsc.Node("item").add(s)));
    }
}
