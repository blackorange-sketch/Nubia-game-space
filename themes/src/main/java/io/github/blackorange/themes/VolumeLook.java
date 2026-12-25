package io.github.blackorange.themes;

import java.util.List;
import java.util.Map;

// The volume panel: ZTE lays a light veil over the blurred screen and writes on it in dark. And the button that clears notifications
final class VolumeLook {
    static final String DARK = "dark", GLASS = "glass", TINT = "tint", THEME = "import";

    static int solid(String look) { return look.isEmpty() ? 85 : look.equals(DARK) ? 70 : 16; } // usual opacity of the veil, percent
    static int veil(String look, int opacity) { return Math.round(2.55f * (opacity > 0 ? opacity : solid(look))) << 24 | (look.equals(DARK) ? 0x17191e : 0xffffff); }
    static int most(String look) { return look.equals(GLASS) ? 40 : 100; } // its signs are white

    // slider: 0 = the accent
    static void add(String look, int opacity, int slider, Arsc.Table t, Arsc.Builder b, Map<String, byte[]> files) {
        if (slider != 0) for (String n : new String[]{"mfv_common_sel_on", "volume_seekbar_color_pressed"}) colour(t, b, n, slider | 0xff000000);
        if (!look.isEmpty() || opacity > 0) {
            colour(t, b, "volume_dialog_background_color", veil(look, opacity));
            colour(t, b, "volume_dialog_background_color_no_gauss", look.equals(GLASS) ? 0xf23a3d44 : veil(look, 95)); // without the blur white signs need a dark ground
        }
        if (look.isEmpty()) return;
        colour(t, b, "volume_seekbar_color", 0xccffffff);
        colour(t, b, "volume_icon_color", 0xccffffff);
        colour(t, b, "volume_ringer_divider", 0x30ffffff);
        // the colour of its text is shared with dialogs on white, so the two styles that use it here are written anew
        Integer on = slider != 0 ? Integer.valueOf(slider | 0xff000000) : value(b, "mfv_common_sel_on");
        String f = "res/color/volume_text_tint_color.xml";
        Arsc.Node s = new Arsc.Node("selector");
        s.add(new Arsc.Node("item").set("state_checked", 0x010100a0, 0x12, 0).set("color", 0x010101a5, Arsc.ARGB8, 0xe6ffffff));
        s.add(new Arsc.Node("item").set("state_checked", 0x010100a0, 0x12, -1).set("color", 0x010101a5, Arsc.ARGB8, on == null ? -1 : on));
        files.put(f, Arsc.xml(s));
        b.remove("color", "volume_text_tint_color");
        b.add("color", "volume_text_tint_color", Arsc.config(false, 0), f);
        b.bag("style", "MfvVolumeHeader", Arsc.config(false, 0), 0, new int[][]{ // by attribute id
                {0x01010095, 5, Arsc.sp(16)}, {0x01010098, Arsc.ARGB8, 0xe6ffffff}, {0x010103ac, Arsc.STRING, b.string("NotoSansCJKsc-Regular")},
                {0x01010535, 0x10, 1}, {0x01010538, 5, Arsc.sp(10)}, {0x01010546, 5, Arsc.sp(16)}});
    }

    private static Integer value(Arsc.Builder b, String n) {
        Map<String, List<Arsc.Variant>> m = b.types.get("color");
        List<Arsc.Variant> l = m == null ? null : m.get(n);
        return l == null || l.isEmpty() ? null : l.get(0).value.data;
    }

    private static void colour(Arsc.Table t, Arsc.Builder b, String n, int c) {
        List<Arsc.Variant> l = t.colors.get(n);
        if (l == null) return;
        b.remove("color", n);
        for (Arsc.Variant v : l) b.add("color", n, v.config, Arsc.ARGB8, c);
    }

    // ---- "Clear all": its text is white whatever the theme says

    // theme: fill, edge
    static int fill(String look, int accent, int[] theme) {
        return look.equals(THEME) && theme != null ? theme[0] : look.equals(TINT) ? (Tone.light(accent) > .62f ? Tone.mix(accent, 0xff000000, .35f) : accent) & 0xffffff | 0xe6000000 : 0x2effffff;
    }
    static int edge(String look, int[] theme) { return look.equals(THEME) && theme != null ? theme[1] : look.equals(GLASS) ? 0x59ffffff : 0; }

    static void button(String look, int accent, int[] theme, Arsc.Table t, Arsc.Builder b, Map<String, byte[]> files) {
        String n = "notif_footer_btn_background";
        int found = 0;
        for (Arsc.FileRes f : t.files) if (f.type.equals("drawable") && f.name.equals(n)) found++;
        if (look.isEmpty() || found != 1) return;
        Arsc.Node s = new Arsc.Node("shape").set("shape", 0x0101019a, 0x10, 0)
                .add(new Arsc.Node("corners").set("radius", 0x010101a8, 5, Arsc.dp(20)))
                .add(new Arsc.Node("padding").set("left", 0x010101ad, 5, Arsc.dp(20)).set("right", 0x010101af, 5, Arsc.dp(20)))
                .add(new Arsc.Node("solid").set("color", 0x010101a5, Arsc.ARGB8, fill(look, accent, theme)));
        if (edge(look, theme) != 0) s.add(new Arsc.Node("stroke").set("width", 0x01010159, 5, Arsc.dp(1)).set("color", 0x010101a5, Arsc.ARGB8, edge(look, theme)));
        String f = "res/drawable/" + n + ".xml";
        files.put(f, Arsc.xml(new Arsc.Node("ripple").set("color", 0x010101a5, Arsc.ARGB8, 0x40ffffff)
                .add(new Arsc.Node("item").add(new Arsc.Node("inset").set("insetTop", 0x010101b9, 5, Arsc.dp(4)).set("insetBottom", 0x010101ba, 5, Arsc.dp(4)).add(s)))));
        b.remove("drawable", n);
        b.add("drawable", n, Arsc.config(false, 0), f);
    }
}
