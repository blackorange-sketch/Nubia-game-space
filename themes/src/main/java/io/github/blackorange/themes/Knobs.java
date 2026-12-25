package io.github.blackorange.themes;

import java.util.Map;

// Sizes and roundness inside SystemUI, each as a percentage of the phone's own value
final class Knobs {
    static final int DP = 1, PX = 0;

    static final class Knob {
        final String key, en, ua;
        final int from, to;
        final String[] names; // dimen=value, all scaled alike
        final int unit;
        Knob(String key, String en, String ua, int from, int to, int unit, String... names) { this.key = key; this.en = en; this.ua = ua; this.from = from; this.to = to; this.unit = unit; this.names = names; }
    }

    static final Knob[] ALL = {
            new Knob("round", "Roundness of the tiles", "Округлення плиток", 0, 100, DP,
                    "mfv_qs_tile_icon_corner_top_left=30", "mfv_qs_tile_icon_corner_top_right=30", "mfv_qs_tile_icon_corner_bottom_left=30", "mfv_qs_tile_icon_corner_bottom_right=30",
                    "mfv_qs_brightness_corner_top_left=20", "mfv_qs_brightness_corner_top_right=20", "mfv_qs_brightness_corner_bottom_left=20", "mfv_qs_brightness_corner_bottom_right=20"),
            new Knob("label", "Size of the labels", "Розмір підписів", 80, 115, DP, "mifavor_qs_tile_text_size=12", "mifavor_qs_wide_tile_text_size=14", "mifavor_qs_wide_tile_second_line_text_size=10"),
            new Knob("clock", "Size of the clock", "Розмір годинника", 60, 115, DP, "control_center_header_clock_text_size=48", "control_center_header_clock_height=57"),
            new Knob("blur", "Blur behind the panel", "Розмиття за шторкою", 10, 100, PX, "max_window_blur_radius=200"),
            new Knob("notes", "Roundness of notifications", "Округлення сповіщень", 0, 115, DP, "notification_corner_radius=28"),
            new Knob("vwide", "Width of the volume sliders", "Ширина стовпців гучності", 60, 200, DP, "mfvc_track_height_color_seekbar=20", "mfvc_thumb_radius_color_seekbar=10", "mfvc_thumb_inner_radius_color_seekbar=6",
                    "mfvc_topLeftRadius_color_seekbar=20", "mfvc_topRightRadius_color_seekbar=20", "mfvc_bottomLeftRadius_color_seekbar=20", "mfvc_bottomRightRadius_color_seekbar=20"),
            new Knob("sclock", "Size of the clock", "Розмір годинника", 80, 130, DP, "mifavor_status_bar_clock_text_size=12"),
            new Knob("sicon", "Size of the icons", "Розмір значків", 80, 130, DP, "mifavor_status_bar_icon_size=14", "mifavor_status_bar_icon_width_size=16", "mifavor_status_bar_icon_drawing_size=14", "mifavor_status_bar_icon_drawing_size_dark=14")};

    static Knob of(String key) { for (Knob k : ALL) if (k.key.equals(key)) return k; throw new IllegalArgumentException(key); }
    static int get(Map<String, Integer> m, String key) { Integer v = m.get(key); return v == null ? 100 : v; }

    static void add(Map<String, Integer> m, Arsc.Builder b) {
        for (Knob k : ALL) {
            int p = get(m, k.key);
            if (p == 100) continue;
            for (String n : k.names) {
                int e = n.indexOf('=');
                float v = Float.parseFloat(n.substring(e + 1)) * p / 100;
                if (p > 120 && n.startsWith("mfvc_thumb_inner_radius")) v = 0; // the white dot inside would grow into a second knob
                b.remove("dimen", n.substring(0, e));
                b.add("dimen", n.substring(0, e), Arsc.config(false, 0), 5, k.unit == PX ? Math.round(v) << 8 : Arsc.dp(v)); // whole pixels: radix 0, unit 0
            }
        }
    }
}
