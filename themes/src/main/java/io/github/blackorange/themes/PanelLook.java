package io.github.blackorange.themes;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

// Tiles of the panel in the manner of MIUI: white ones with coloured signs, black ones with white signs, or grey glass. ZTE takes the plate, its sign and the
// slider from resources, but writes on the wide tiles in white whatever the theme says; a dark edge makes that readable on white
final class PanelLook {
    static final String WHITE = "white", GLASS = "glass", DARK = "dark";
    static final int SUN = 0xffff9d00;

    static final int DIM = 35; // percent of black ZTE lays over the blurred screen behind the panel

    static int solid(String look) { return look.isEmpty() || look.equals(DARK) ? 100 : look.equals(WHITE) ? 75 : 45; } // usual opacity, percent
    // opacity: 0 = the usual one
    static int plate(String look, int tiles, int opacity) {
        return Math.round(2.55f * (opacity > 0 ? opacity : solid(look))) << 24 | (look.isEmpty() ? tiles : look.equals(DARK) ? 0 : 0xffffff) & 0xffffff;
    }
    static int sign(String look, int tiles) { return look.equals(WHITE) ? tiles : 0xffffffff; }

    // tiles: the colour chosen for the panel; font: family of the tile labels on this phone
    static void add(String look, int tiles, int opacity, int dim, int round, int sun, String font, Arsc.Table t, Arsc.Builder b, Map<String, byte[]> files) {
        if (dim >= 0) colour(t, b, "mfv_gauss_mask_color", Math.round(2.55f * dim) << 24); // SystemUI reads it once, when it starts
        if (look.isEmpty() && opacity == 0) return;
        int plate = plate(look, tiles, opacity);
        for (String n : new String[]{"mfv_qs_tile_bg_circle_on", "mfv_qs_tile_bg_circle_on_left", "mfv_qs_tile_bg_circle_on_right"}) colour(t, b, n, plate);
        if (look.isEmpty()) return;
        colour(t, b, "mfv_qs_icon_on", sign(look, tiles));
        colour(t, b, "mifavor_qs_progressbar_icon_color", look.equals(WHITE) ? sun != 0 ? sun : SUN : look.equals(DARK) ? 0xff8a8a8a : 0xffffffff); // black tiles: the sign lies now on the white level, now on the black field
        // the slider: a thin frame, a thick one up to the level
        byte[] plain = Arsc.config(false, 0);
        if (one(t, "brightness_progress")) file(b, files, "brightness_progress", plain, slider(look.equals(DARK)));
        if (one(t, "brightness_auto_checked")) file(b, files, "brightness_auto_checked", plain, auto(plate, sign(look, tiles), round));
        if (look.equals(WHITE)) {
            int family = b.string(font);
            b.bag("style", "TextAppearance.QS.TileLabel", plain, 0, new int[][]{ // everything the original sets, and the shadow; by attribute id
                    {0x01010095, 5, Arsc.sp(14)}, {0x01010161, Arsc.ARGB8, 0xfe000000}, {0x01010162, 4, 0}, {0x01010163, 4, Float.floatToIntBits(2)}, {0x01010164, 4, Float.floatToIntBits(2)},
                    {0x010103ac, Arsc.STRING, family}, {0x010104b6, 4, Float.floatToIntBits(.01f)}, {0x0101057f, 5, Arsc.sp(20)}});
        }
    }

    private static void colour(Arsc.Table t, Arsc.Builder b, String n, int c) {
        List<Arsc.Variant> l = t.colors.get(n);
        if (l == null) return;
        b.remove("color", n);
        for (Arsc.Variant v : l) b.add("color", n, v.config, Arsc.ARGB8, c);
    }

    private static boolean one(Arsc.Table t, String n) {
        int c = 0;
        for (Arsc.FileRes f : t.files) if (f.type.equals("drawable") && f.name.equals(n)) c++;
        return c == 1;
    }

    private static void file(Arsc.Builder b, Map<String, byte[]> files, String n, byte[] config, byte[] xml) {
        String f = "res/drawable/" + n + ".xml";
        files.put(f, xml);
        b.remove("drawable", n);
        b.add("drawable", n, config, f);
    }

    private static final int WIDTH = 0x01010159, HEIGHT = 0x01010155, GRAVITY = 0x010100af, ID = 0x010100d0, COLOR = 0x010101a5, SHAPE = 0x0101019a, RADIUS = 0x010101a8, ORIENT = 0x0101020a;

    private static Arsc.Node shape(int fill, int edge, float width) {
        return new Arsc.Node("shape").set("shape", SHAPE, 0x10, 0)
                .add(new Arsc.Node("size").set("height", HEIGHT, 5, Arsc.dp(40)))
                .add(new Arsc.Node("solid").set("color", COLOR, Arsc.ARGB8, fill))
                .add(new Arsc.Node("stroke").set("width", WIDTH, 5, Arsc.dp(width)).set("color", COLOR, Arsc.ARGB8, edge))
                .add(new Arsc.Node("corners").set("radius", RADIUS, 5, Arsc.dp(20))); // SystemUI sets its own afterwards
    }

    private static byte[] slider(boolean dark) {
        return Arsc.xml(new Arsc.Node("layer-list")
                .add(new Arsc.Node("item").set("gravity", GRAVITY, 0x11, 0x17).set("id", ID, Arsc.REF, 0x01020000).add(dark ? shape(0xff000000, 0xe6ffffff, 1.2f) : shape(0x24ffffff, 0x38ffffff, .8f)))
                .add(new Arsc.Node("item").set("gravity", GRAVITY, 0x11, 0x17).set("id", ID, Arsc.REF, 0x0102000d)
                        .add(new Arsc.Node("clip").set("gravity", GRAVITY, 0x11, 3).set("clipOrientation", ORIENT, 0x11, 1).add(dark ? shape(0xffffffff, 0xffffffff, 1) : shape(0x30ffffff, 0xe6ffffff, 4)))));
    }

    // ZTE's letter A in a filled circle, 40 dp
    private static byte[] auto(int plate, int sign, int round) {
        float r = Math.max(.1f, .2f * round), k = r * .4477f, e = 40 - r, m = 40 - k;
        String edge = "M" + r + ",0L" + e + ",0C" + m + ",0,40," + k + ",40," + r + "L40," + e + "C40," + m + "," + m + ",40," + e + ",40L" + r + ",40C" + k + ",40,0," + m + ",0," + e + "L0," + r + "C0," + k + "," + k + ",0," + r + ",0Z";
        return Arsc.vector(0, 40, 40, Arrays.asList(
                new Arsc.Line(edge, plate),
                new Arsc.Line("M26.03,25.57L20.54,13.56C20.2,12.81,18.93,12.81,18.59,13.56L13.1,25.57C12.86,26.1,13.08,26.72,13.6,26.96C14.13,27.21,14.74,26.98,14.99,26.45L16.23,23.73L22.89,23.73L24.14,26.45C24.31,26.84,24.69,27.06,25.08,27.06C25.23,27.06,25.38,27.03,25.52,26.97C26.04,26.72,26.27,26.1,26.03,25.57ZM17.19,21.63L19.56,16.44L21.94,21.63Z", sign)));
    }
}
