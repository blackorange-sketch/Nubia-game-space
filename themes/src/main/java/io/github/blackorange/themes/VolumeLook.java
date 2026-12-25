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

    // SystemUI lays a blurred screenshot under the panel, whatever the veil. Of a shot 3 px high nothing is left once it is made
    // six times smaller; its code catches that error and goes on without the picture, so the screen itself is seen
    static void clear(Arsc.Table t, Arsc.Builder b) {
        b.remove("dimen", "mifavor_volume_dialog_ringer_total_height");
        b.add("dimen", "mifavor_volume_dialog_ringer_total_height", Arsc.config(false, 0), 5, 3 << 8);
        colour(t, b, "volume_dialog_shadow_color", 0); // it would show through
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

    // ---- the button under the notifications that clears them; its cross is white

    // theme: fill, edge
    static int fill(String look, int accent, int[] theme) {
        return look.equals(THEME) && theme != null ? theme[0] : look.equals(TINT) ? (Tone.light(accent) > .62f ? Tone.mix(accent, 0xff000000, .35f) : accent) & 0xffffff | 0xe6000000 : 0x2effffff;
    }
    static int edge(String look, int[] theme) { return look.equals(THEME) && theme != null ? theme[1] : look.equals(GLASS) ? 0x59ffffff : 0; }

    // A round button of 42 dp: a plate and over it a cross in a ring, which turns when pressed. SystemUI casts the cross to an
    // animation, so only the picture that turns is replaced; the animation finds it by the name of its group
    static void button(String look, int accent, int[] theme, Arsc.Table t, Arsc.Builder b, Map<String, byte[]> files) {
        String plate = "zte_dismiss_circle_background", cross = "$x_anim__0";
        int found = 0;
        for (Arsc.FileRes f : t.files) if (f.type.equals("drawable") && (f.name.equals(plate) || f.name.equals(cross))) found++;
        if (look.isEmpty() || found != 2) return;
        file(b, files, plate, "clear_plate", new Arsc.Node("shape").set("shape", 0x0101019a, 0x10, 1).add(new Arsc.Node("solid").set("color", 0x010101a5, Arsc.ARGB8, fill(look, accent, theme))));
        int half = Float.floatToIntBits(21), field = Float.floatToIntBits(42);
        Arsc.Node g = new Arsc.Node("group").set("name", 0x01010003, "group").set("pivotX", 0x010101b5, 4, half).set("pivotY", 0x010101b6, 4, half);
        if (edge(look, theme) != 0) g.add(line("M21,.6C32.27,.6,41.4,9.73,41.4,21C41.4,32.27,32.27,41.4,21,41.4C9.73,41.4,.6,32.27,.6,21C.6,9.73,9.73,.6,21,.6Z", edge(look, theme), 1.2f));
        g.add(line("M14.8,14.8L27.2,27.2M27.2,14.8L14.8,27.2", -1, 2.5f));
        file(b, files, cross, "clear_cross", new Arsc.Node("vector").set("height", 0x01010155, 5, Arsc.dp(42)).set("width", 0x01010159, 5, Arsc.dp(42))
                .set("viewportWidth", 0x01010402, 4, field).set("viewportHeight", 0x01010403, 4, field).add(g));
    }

    private static Arsc.Node line(String d, int c, float w) {
        return new Arsc.Node("path").set("pathData", 0x01010405, d).set("strokeColor", 0x01010406, Arsc.ARGB8, c).set("strokeWidth", 0x01010407, 4, Float.floatToIntBits(w)).set("strokeLineCap", 0x0101040b, 0x10, 1);
    }

    private static void file(Arsc.Builder b, Map<String, byte[]> files, String name, String file, Arsc.Node n) {
        String f = "res/drawable/" + file + ".xml";
        files.put(f, Arsc.xml(n));
        b.remove("drawable", name);
        b.add("drawable", name, Arsc.config(false, 0), f);
    }
}
