package io.github.blackorange.themes;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

// Sets of status bar icons: mobile signal, Wi-Fi, battery. SystemUI tints them itself (white or black), so they are drawn in
// one colour. The sizes and places repeat the phone's own drawables, since the network type and the bolt are drawn over them.
final class StatusIcons {
    private StatusIcons() {}

    static final String[] KEYS = {"dots", "solid", "thin"};
    private static final float OFF = .28f;

    // ---- drawables, by SystemUI's names; only those this SystemUI has

    static void add(String set, Arsc.Table t, Arsc.Builder b, Map<String, byte[]> files) {
        if (set == null || set.isEmpty() || set.equals("import")) return; // imported ones are pictures
        Map<String, byte[]> m = new LinkedHashMap<>();
        for (int i = 0; i <= 5; i++) {
            byte[] v = Arsc.vector(0xff000000, 21.5f, 14, signal(set, i));
            m.put("signal_cellular_" + i + "_bar", v);
            m.put("signal_cellular_" + i + "_bar_single", v);
        }
        for (int i = 0; i <= 4; i++) for (int gen : new int[]{0, 6, 7}) for (boolean net : new boolean[]{true, false}) {
            byte[] v = Arsc.vector(0xff000000, 15, 14, wifi(set, i, gen, !net));
            String[] n = gen == 0 ? net ? new String[]{"zte_stat_sys_wifi_signal_" + i + "_fully", "signal_wifi_" + i + "_link_bar"}
                    : new String[]{"signal_wifi_" + i + "_no_link_bar", "signal_wifi_statusbar_connected_no_internet" + (i == 0 ? "" : "_" + i)}
                    : gen == 6 ? net ? new String[]{"signal_wifi6_" + i + "_bar", "signal_wifi6_" + i + "_link_bar"} : new String[]{"signal_wifi6_" + i + "_no_bar", "signal_wifi6_" + i + "_no_link_bar"}
                    : net ? new String[]{"statusbar_wifi7_" + i, "statusbar_wifi7_hs_" + i} : new String[]{"statusbar_wifi7_nointernet_" + i, "statusbar_wifi7_hs_nointernet_" + i};
            for (String x : n) m.put(x, v);
        }
        m.put("sys_stat_battery_outside", Arsc.vector(0xff000000, 23, 14, shell(set)));
        for (int i = 1; i <= 10; i++) {
            String n = i == 10 ? "full" : String.valueOf(i * 10);
            m.put("sys_stat_battery_" + n, Arsc.vector(0xff000000, 23, 14, charge(set, i, false)));
            byte[] v = Arsc.vector(0xff000000, 23, 14, charge(set, i, true));
            for (String k : new String[]{"fast_charging", "lightning_charging", "super_fast_charging", "game"}) m.put("statusbar_battery_" + k + "_" + n, v);
        }
        Set<String> have = new HashSet<>();
        for (Arsc.FileRes f : t.files) if (f.type.equals("drawable")) have.add(f.name);
        for (Map.Entry<String, byte[]> e : m.entrySet()) {
            if (!have.contains(e.getKey())) continue;
            String p = "res/drawable/" + e.getKey() + ".xml";
            files.put(p, e.getValue());
            b.add("drawable", e.getKey(), Arsc.config(false, 0), p);
        }
    }

    // ---- the pictures

    static List<Arsc.Line> signal(String set, int level) { // field 21.5 x 14, the network type covers the left 5
        List<Arsc.Line> l = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            float a = i < level ? 1 : OFF;
            if (set.equals("dots")) l.add(fill(circle(6.7f + 3.1f * i, 7, 1.15f), a));
            else if (set.equals("thin")) l.add(line("M" + n(6.8f + 3.1f * i) + ",11.4L" + n(6.8f + 3.1f * i) + "," + n(9.6f - 1.8f * i), 1, a));
        }
        if (set.equals("solid")) { // a wedge, filled from the left
            l.add(fill(wedge(5), OFF));
            if (level > 0) l.add(fill(wedge(level), 1));
        }
        return l;
    }

    private static String wedge(int level) {
        float x = 6 + 14f * level / 5, y = 11.8f - 9.6f * level / 5;
        return "M6,11.8L" + n(x) + "," + n(y) + "L" + n(x) + ",11.8Z";
    }

    static List<Arsc.Line> wifi(String set, int level, int gen, boolean noNet) { // field 15 x 14
        List<Arsc.Line> l = new ArrayList<>();
        float cy = set.equals("solid") ? 12.4f : 11.4f, x = 7.5f;
        if (set.equals("solid")) {
            l.add(fill(sector(x, cy, 10.4f), OFF));
            if (level > 0) l.add(fill(sector(x, cy, 10.4f * new float[]{0, .4f, .6f, .8f, 1}[level]), 1));
        } else if (set.equals("thin")) {
            l.add(fill(circle(x, cy, .95f), level > 0 ? 1 : OFF));
            for (int i = 1; i <= 3; i++) l.add(line(arc(x, cy, .4f + 2.8f * i, 43), .95f, i < level ? 1 : OFF));
        } else { // rows of dots spread like the waves
            l.add(fill(circle(x, cy, 1.1f), level > 0 ? 1 : OFF));
            for (int i = 1; i <= 3; i++) for (int k = 0; k <= i; k++) {
                double a = Math.toRadians(-90 + (k - i / 2.0) * 84.0 / i);
                float r = .3f + 2.9f * i;
                l.add(fill(circle(x + r * (float) Math.cos(a), cy + r * (float) Math.sin(a), 1), i < level ? 1 : OFF));
            }
        }
        // the generation at the bottom left, "!" at the bottom right
        if (gen == 6) { l.add(line("M3,8.6L1.7,10.9", .85f, 1)); l.add(line(circle(2.5f, 11.6f, 1.15f), .85f, 1)); }
        if (gen == 7) l.add(line("M1.2,8.9L3.6,8.9L2.1,12.7", .85f, 1));
        if (noNet) { l.add(line("M13.2,7.9L13.2,10.8", 1.2f, 1)); l.add(fill(circle(13.2f, 12.6f, .75f), 1)); }
        return l;
    }

    static List<Arsc.Line> shell(String set) { // field 23 x 14
        List<Arsc.Line> l = new ArrayList<>();
        boolean solid = set.equals("solid");
        float r = solid ? 1.6f : set.equals("dots") ? 4.6f : 2.6f, w = solid ? 1.1f : set.equals("thin") ? .8f : .9f;
        l.add(line(rect(1.8f, 2.4f, 19.5f, 11.6f, r), w, 1));
        l.add(line("M21.3,5.7L21.3,8.3", w + .2f, 1));
        return l;
    }

    // bolt: the middle stays free for the charging sign
    static List<Arsc.Line> charge(String set, int tens, boolean bolt) {
        List<Arsc.Line> l = new ArrayList<>();
        float a = 3.2f, b = 18.1f;
        if (set.equals("dots")) {
            for (int i = 0; i < 5; i++) {
                if (tens < 2 * i + 1 || bolt && (i == 1 || i == 2 || i == 3)) continue;
                l.add(fill(circle(4.9f + 2.88f * i, 7, 1.15f), tens == 2 * i + 1 && tens > 1 ? .5f : 1));
            }
            return l;
        }
        float end = a + (b - a) * tens / 10, y1 = set.equals("thin") ? 5.4f : 3.9f, y2 = 14 - y1;
        float[][] parts = bolt ? new float[][]{{a, Math.min(end, 6.6f)}, {14.8f, end}} : new float[][]{{a, end}};
        for (float[] p : parts) if (p[1] - p[0] > .3f) l.add(fill(rect(p[0], y1, p[1], y2, Math.min(.7f, (p[1] - p[0]) / 2)), 1));
        return l;
    }

    // ---- geometry: absolute M, L, C, Z only, so that the preview can draw the same strings

    private static Arsc.Line fill(String d, float a) { return new Arsc.Line(d, 0, a); }
    private static Arsc.Line line(String d, float w, float a) { return new Arsc.Line(d, w, a); }
    private static String n(float v) { return String.format(Locale.ROOT, "%.3f", v); }
    private static String p(double x, double y) { return n((float) x) + "," + n((float) y); }

    private static String circle(float x, float y, float r) {
        float k = r * .5523f;
        return "M" + p(x, y - r) + "C" + p(x + k, y - r) + "," + p(x + r, y - k) + "," + p(x + r, y) + "C" + p(x + r, y + k) + "," + p(x + k, y + r) + "," + p(x, y + r)
                + "C" + p(x - k, y + r) + "," + p(x - r, y + k) + "," + p(x - r, y) + "C" + p(x - r, y - k) + "," + p(x - k, y - r) + "," + p(x, y - r) + "Z";
    }

    private static String rect(float a, float t, float b, float d, float r) {
        float k = r * .4477f;
        return "M" + p(a + r, t) + "L" + p(b - r, t) + "C" + p(b - k, t) + "," + p(b, t + k) + "," + p(b, t + r) + "L" + p(b, d - r) + "C" + p(b, d - k) + "," + p(b - k, d) + "," + p(b - r, d)
                + "L" + p(a + r, d) + "C" + p(a + k, d) + "," + p(a, d - k) + "," + p(a, d - r) + "L" + p(a, t + r) + "C" + p(a, t + k) + "," + p(a + k, t) + "," + p(a + r, t) + "Z";
    }

    // an arc around "up", half degrees to each side
    private static String arc(float x, float y, float r, double half) {
        double h = Math.toRadians(half), k = r * 4 / 3 * Math.tan(h / 2), s = Math.sin(h), c = Math.cos(h);
        return "M" + p(x - r * s, y - r * c) + "C" + p(x - r * s + k * c, y - r * c - k * s) + "," + p(x + r * s - k * c, y - r * c - k * s) + "," + p(x + r * s, y - r * c);
    }

    private static String sector(float x, float y, float r) { return arc(x, y, r, 43) + "L" + p(x, y) + "Z"; }
}
