package io.github.blackorange.themes;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

// Dialogs, menus, their buttons and the short messages of ZTE's apps in the colours of the theme. All of them take the ground from a few
// names of one library. A theme that says nothing gets a light touch of its accent; text keeps ZTE's black or white, so the ground
// must stay light by day and dark at night
final class Windows {
    private Windows() {}

    static final int DAY = 0, NIGHT = 1, TOAST = 2, TOAST_NIGHT = 3;

    // ---- reading

    static final class Finder {
        private final int[] colour = new int[4], rank = new int[4];
        private static final Pattern PLATE = Pattern.compile("(miuix_appcompat_)?(dialog_bg|dropdown_listview_bg)(_light|_dark)?");
        private static final Pattern COLOUR = Pattern.compile("<color\\s+name=\"(?:miuix_appcompat_)?(dialog_bg_color|dropdown_popup_backgr?ou?n?d_color)(_light|_dark)\"\\s*>\\s*#([0-9a-fA-F]{8}|[0-9a-fA-F]{6})\\s*<");

        private static int from(String low) { return low.contains("framework") || low.matches("(.*/)?android/.*") ? 3 : low.contains("com.android.settings/") ? 4 : low.matches("(.*/)?com\\.(android|miui)\\..*") ? 1 : 0; }

        void picture(String low, String n, byte[] b) {
            boolean toast = n.equals("toast_frame") && low.contains("framework") | low.matches("(.*/)?android/.*");
            if (!toast && !PLATE.matcher(n).matches() || from(low) == 0 || b.length > 400000) return;
            Bitmap m = BitmapFactory.decodeByteArray(b, 0, b.length);
            if (m == null) return;
            int c = m.getPixel(m.getWidth() / 2, m.getHeight() / 2);
            m.recycle();
            boolean night = low.contains("nightmode/") || n.endsWith("_dark");
            take(toast ? night ? TOAST_NIGHT : TOAST : night ? NIGHT : DAY, from(low) * 2 + (n.contains("dialog") ? 1 : 0), c, toast ? 60 : 200);
        }

        void text(String low, String s) {
            if (from(low) == 0) return;
            for (Matcher m = COLOUR.matcher(s); m.find(); ) {
                int c = (int) Long.parseLong(m.group(3), 16);
                if (m.group(3).length() == 6) c |= 0xff000000;
                take(low.contains("nightmode/") || m.group(2).equals("_dark") ? NIGHT : DAY, from(low) * 2 + (m.group(1).startsWith("dialog") ? 1 : 0), c, 200);
            }
        }

        private void take(int k, int r, int c, int solid) { if (r > rank[k] && c >>> 24 >= solid) { rank[k] = r; colour[k] = c | 0xff000000; } }

        void write(File parts) throws IOException {
            Properties p = new Properties();
            for (int i = 0; i < 4; i++) if (colour[i] != 0) p.setProperty("c" + i, Integer.toHexString(colour[i]));
            if (!p.isEmpty()) try (OutputStream o = new FileOutputStream(new File(parts, "ground_windows"))) { p.store(o, null); }
        }
    }

    // null when the theme says nothing
    static int[] read(File parts) {
        File f = new File(parts, "ground_windows");
        if (!f.exists()) return null;
        int[] r = new int[4];
        try {
            Properties p = new Properties();
            p.load(new ByteArrayInputStream(MainActivity.bytes(f)));
            for (int i = 0; i < 4; i++) if (p.containsKey("c" + i)) r[i] = (int) Long.parseLong(p.getProperty("c" + i), 16);
        } catch (IOException | RuntimeException e) { return null; }
        return r;
    }

    // ---- colours

    static int ground(int[] theme, int accent, boolean night) {
        int c = theme == null ? 0 : theme[night ? NIGHT : DAY];
        if (c != 0 && (night ? Tone.light(c) <= .32f : Tone.light(c) >= .78f)) return c;
        return night ? Tone.mix(0xff1f2023, accent | 0xff000000, .13f) : Tone.mix(0xffffffff, accent | 0xff000000, .07f);
    }
    // state: 0 usual, 1 pressed, 2 disabled
    static int button(int ground, int accent, boolean night, int state) { return Tone.mix(ground, accent | 0xff000000, new float[][]{{.09f, .2f, .04f}, {.1f, .22f, .05f}}[night ? 1 : 0][state]); }
    static int toast(int[] theme, int accent) { // the text on it is white
        for (int k : new int[]{TOAST_NIGHT, TOAST}) if (theme != null && theme[k] != 0 && Tone.light(theme[k]) < .4f) return theme[k];
        return Tone.mix(0xff2a2b2e, accent | 0xff000000, .2f);
    }

    // ---- into the overlay of an app

    static void add(int[] theme, int accent, Arsc.Table t, Arsc.Builder b, Map<String, byte[]> files) {
        List<Arsc.Variant> text = t.colors.get("mfvc_primary_foreground_color_transp_90");
        if (!t.colors.containsKey("mfvc_popup_bg_color") || text == null) return;
        // the ground may be dark only where the text on it is white at night
        Integer white = null;
        for (Arsc.Variant v : text) if (v.night()) white = t.resolve(v.value, true);
        boolean dark = white != null && Tone.light(white) > .7f;
        for (int n = 0; n < (dark ? 2 : 1); n++) {
            boolean night = n == 1;
            int g = ground(theme, accent, night);
            put(t, b, "mfvc_popup_bg_color", night, g);
            String[] l = {"mfv_common_btn_default_bg", "mfv_common_btn_pressed_bg", "mfv_common_btn_disabled_bg"};
            if (dark) for (int i = 0; i < 3; i++) put(t, b, l[i], night, button(g, accent, night, i));
        }
        if (t.apk.isEmpty()) return;
        int to = toast(theme, accent) & 0xffffff;
        try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(t.apk)) {
            for (Arsc.FileRes f : t.files) {
                if (!f.name.equals("toast_frame_zte_light") || !f.path.endsWith(".png")) continue;
                byte[] in;
                try (java.io.InputStream s = z.getInputStream(z.getEntry(f.path))) { in = Fonts.all(s); }
                byte[] r = Icons.recolour(in, c -> c >>> 24 == 0 ? c : c & 0xff000000 | to);
                if (r == null) continue;
                files.put(f.path, r);
                b.remove(f.type, f.name);
            }
            for (Arsc.FileRes f : t.files) if (f.name.equals("toast_frame_zte_light") && files.containsKey(f.path)) b.add(f.type, f.name, f.config, f.path);
        } catch (IOException | RuntimeException ignored) {} // stays as it was
    }

    private static void put(Arsc.Table t, Arsc.Builder b, String n, boolean night, int c) {
        if (!t.colors.containsKey(n)) return;
        if (!night) b.remove("color", n);
        b.add("color", n, Arsc.config(night, 0), Arsc.ARGB8, c);
    }
}
