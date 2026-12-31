package io.github.blackorange.themes;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;

import java.io.File;
import java.util.LinkedHashMap;
import java.util.Map;

// Turns the pictures of an imported theme into drawables of this phone: status bar, panel tile, rows of Settings
final class Pictures {
    private Pictures() {}

    // null also for a picture with nothing on it: some themes hide an icon that way because Xiaomi draws it elsewhere
    private static Bitmap load(File dir, String n) {
        File f = new File(dir, n + ".png");
        Bitmap b = f.exists() ? BitmapFactory.decodeFile(f.getPath()) : null;
        return b == null || blank(b) ? null : b;
    }

    static boolean blank(Bitmap b) { for (int x : pixels(b)) if (x >>> 24 > 24) return false; return true; }

    static boolean hasStatus(File dir) { return new File(dir, "stat_sys_signal_3.png").exists() && new File(dir, "stat_sys_wifi_signal_3.png").exists(); }
    static boolean hasSettings(File dir) { String[] l = dir.list(); if (l != null) for (String n : l) if (n.startsWith("set_")) return true; return false; }

    private static int[] pixels(Bitmap b) { int[] p = new int[b.getWidth() * b.getHeight()]; b.getPixels(p, 0, b.getWidth(), 0, 0, b.getWidth(), b.getHeight()); return p; }

    static boolean coloured(Bitmap b) {
        int n = 0, all = 0;
        for (int x : pixels(b)) {
            if (x >>> 24 < 200) continue;
            int r = x >> 16 & 255, g = x >> 8 & 255, k = x & 255;
            all++;
            if (Math.max(r, Math.max(g, k)) - Math.min(r, Math.min(g, k)) > 50) n++;
        }
        return all > 0 && n > all * .2f;
    }

    // Grey, but with light and shade of its own: painted in one colour by the phone, it would be a blot
    static boolean relief(Bitmap b) {
        int all = 0, dark = 0, light = 0;
        for (int x : pixels(b)) {
            if (x >>> 24 < 200) continue;
            all++;
            float l = Tone.light(x);
            if (l < .35f) dark++; else if (l > .5f) light++;
        }
        return all > 0 && dark > all * .15f && light > all * .15f;
    }
    static boolean own(Bitmap b) { return coloured(b) || relief(b); }

    // A battery with its percentage drawn in: the phone has ten steps, and the number would be wrong most of the time. Told by pixels that
    // go on and off again and again. What stays is the bare body; the phone writes its own percentage over it
    private static Bitmap[] unnumbered(Bitmap[] f) {
        if (f.length < 60) return null;
        int n = f.length, size = f[0].getWidth() * f[0].getHeight(), busy = 0, moving = 0;
        float[][] l = new float[n][];
        int[][] p = new int[n][];
        for (int i = 0; i < n; i++) { p[i] = pixels(f[i]); l[i] = new float[size]; for (int k = 0; k < size; k++) l[i][k] = Tone.light(p[i][k]) * (p[i][k] >>> 24) / 255; }
        for (int k = 0; k < size; k++) {
            int turns = 0;
            for (int i = 1; i < n; i++) if (Math.abs(l[i][k] - l[i - 1][k]) > .25f) turns++;
            if (turns > 0) moving++;
            if (turns > 8) busy++;
        }
        if (busy < size / 50 || busy < moving / 3) return null;
        int[] body = new int[size], ink = new int[3];
        int inks = 0;
        Integer[] order = new Integer[n];
        for (int k = 0; k < size; k++) {
            for (int i = 0; i < n; i++) order[i] = i;
            int at = k;
            java.util.Arrays.sort(order, (a, b) -> Float.compare(l[a][at], l[b][at]));
            body[k] = p[order[n / 20]][k]; // digits cover a point in fewer than half of the frames
            int top = p[order[n - 1]][k];
            if (l[order[n - 1]][k] - l[order[n / 20]][k] > .4f && top >>> 24 > 230) { inks++; for (int c = 0; c < 3; c++) ink[c] += top >> (16 - 8 * c) & 255; }
        }
        int w = f[0].getWidth(), h = f[0].getHeight(), colour = inks == 0 ? 0xffffffff : 0xff000000 | ink[0] / inks << 16 | ink[1] / inks << 8 | ink[2] / inks;
        Bitmap shell = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        shell.setPixels(body, 0, w, 0, 0, w, h);
        Rect q = box(shell);
        // the charge is told by a line along the lower edge
        Bitmap[] o = new Bitmap[11];
        Paint t = new Paint(Paint.ANTI_ALIAS_FLAG);
        t.setColor(colour);
        float bw = q.right - q.left, bh = q.bottom - q.top, left = q.left + bw * .1f, full = bw * .76f, y = q.bottom - bh * .17f;
        for (int i = 0; i <= 10; i++) {
            o[i] = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(o[i]);
            c.drawBitmap(shell, 0, 0, null);
            if (i > 0) c.drawRect(left, y, left + full * i / 10, y + bh * .09f, t);
        }
        return o;
    }

    static Rect box(Bitmap b) {
        int w = b.getWidth(), h = b.getHeight(), l = w, t = h, r = 0, o = 0;
        int[] p = pixels(b);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) if (p[y * w + x] >>> 24 > 20) { l = Math.min(l, x); r = Math.max(r, x + 1); t = Math.min(t, y); o = Math.max(o, y + 1); }
        return r <= l ? new Rect(0, 0, w, h) : new Rect(l, t, r, o);
    }

    // the part "from" of a picture inside "to" of a w x h field, right: against its right edge
    private static Bitmap place(Bitmap in, Rect from, int w, int h, RectF to, boolean right, int alpha) {
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        float fw = from.right - from.left, fh = from.bottom - from.top, k = Math.min((to.right - to.left) / fw, (to.bottom - to.top) / fh);
        float x = right ? to.right - fw * k : (to.left + to.right - fw * k) / 2, y = (to.top + to.bottom - fh * k) / 2;
        Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
        p.setAlpha(alpha);
        new Canvas(b).drawBitmap(in, from, new RectF(x, y, x + fw * k, y + fh * k), p);
        return b;
    }

    // drawn frames of the battery strip, one under another from empty to full
    private static Bitmap[] frames(Bitmap strip) {
        int w = strip.getWidth(), h = strip.getHeight(), n = 0;
        int[] p = pixels(strip);
        boolean was = false;
        for (int y = 0; y < h; y++) {
            boolean ink = false;
            for (int x = 0; x < w; x++) if (p[y * w + x] >>> 24 > 20) { ink = true; break; }
            if (ink && !was) n++;
            was = ink;
        }
        if (n < 4 || n > 101 || h % n != 0) { n = Math.round(h / 60f); if (n < 4) return new Bitmap[0]; }
        Bitmap[] f = new Bitmap[n];
        for (int i = 0; i < n; i++) f[i] = Bitmap.createBitmap(strip, 0, i * (h / n), w, h / n);
        return f;
    }

    // in some strips the battery jumps by a pixel or two from frame to frame: all of them go where the first one is
    private static Bitmap[] level(Bitmap[] f) {
        Rect r = box(f[0]);
        for (Bitmap b : f) { Rect q = box(b); if (Math.abs(q.right - q.left - r.right + r.left) > 2 || Math.abs(q.bottom - q.top - r.bottom + r.top) > 2) return f; } // no outline, only the charge
        Bitmap[] o = new Bitmap[f.length];
        for (int i = 0; i < f.length; i++) {
            Rect q = box(f[i]);
            if (q.left == r.left && q.top == r.top && q.right == r.right && q.bottom == r.bottom) { o[i] = f[i]; continue; }
            Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
            o[i] = Bitmap.createBitmap(f[i].getWidth(), f[i].getHeight(), Bitmap.Config.ARGB_8888);
            new Canvas(o[i]).drawBitmap(f[i], q, new RectF(r.left, r.top, r.right, r.bottom), p);
        }
        return o;
    }

    static Map<String, ThemeBuilder.Picture> status(File dir) {
        Map<String, ThemeBuilder.Picture> m = new LinkedHashMap<>();
        Bitmap full = load(dir, "stat_sys_signal_5");
        if (full == null) full = load(dir, "stat_sys_signal_4");
        if (full != null) {
            boolean c = own(full);
            Rect r = box(full);
            for (int i = 0; i <= 5; i++) {
                Bitmap b = load(dir, "stat_sys_signal_" + i);
                if (b == null || b.getWidth() != full.getWidth() || b.getHeight() != full.getHeight()) continue;
                ThemeBuilder.Picture p = new ThemeBuilder.Picture(Icons.png(place(b, r, 86, 56, new RectF(22, 7, 82, 49), true, 255)), c);
                m.put("signal_cellular_" + i + "_bar", p);
                m.put("signal_cellular_" + i + "_bar_single", p);
            }
        }
        full = load(dir, "stat_sys_wifi_signal_4");
        if (full != null) {
            boolean c = own(full);
            Rect r = box(full);
            for (int i = 0; i <= 4; i++) {
                Bitmap b = load(dir, "stat_sys_wifi_signal_" + i);
                if (b == null || b.getWidth() != full.getWidth() || b.getHeight() != full.getHeight()) continue;
                ThemeBuilder.Picture ok = new ThemeBuilder.Picture(Icons.png(place(b, r, 60, 56, new RectF(2, 7, 58, 49), false, 255)), c),
                        no = new ThemeBuilder.Picture(Icons.png(place(b, r, 60, 56, new RectF(2, 7, 58, 49), false, 150)), c); // no internet: pale
                for (String n : new String[]{"zte_stat_sys_wifi_signal_" + i + "_fully", "signal_wifi_" + i + "_link_bar", "signal_wifi6_" + i + "_bar", "signal_wifi6_" + i + "_link_bar", "statusbar_wifi7_" + i, "statusbar_wifi7_hs_" + i}) m.put(n, ok);
                for (String n : new String[]{"signal_wifi_" + i + "_no_link_bar", "signal_wifi_statusbar_connected_no_internet" + (i == 0 ? "" : "_" + i), "signal_wifi6_" + i + "_no_bar", "signal_wifi6_" + i + "_no_link_bar", "statusbar_wifi7_nointernet_" + i, "statusbar_wifi7_hs_nointernet_" + i}) m.put(n, no);
            }
        }
        Bitmap strip = load(dir, "stat_sys_battery");
        Bitmap[] f = strip == null ? new Bitmap[0] : frames(strip);
        if (f.length > 0) {
            Bitmap[] bare = unnumbered(f);
            if (bare != null) f = bare;
            boolean c = own(f[f.length - 1]) || bare != null;
            f = level(f);
            Rect r = box(f[f.length - 1]);
            for (Bitmap b : f) { Rect q = box(b); r = new Rect(Math.min(r.left, q.left), Math.min(r.top, q.top), Math.max(r.right, q.right), Math.max(r.bottom, q.bottom)); }
            int w = f[0].getWidth(), h = f[0].getHeight();
            // the body is what all frames share, without the coloured parts (the last bit of charge is there even at 0 %);
            // the phone fades the charge behind the percentage but not the body
            int[] body = pixels(f[f.length - 1]);
            boolean[] charged = new boolean[body.length];
            for (Bitmap b : f) {
                int[] p = pixels(b);
                for (int i = 0; i < p.length; i++) {
                    if (p[i] >>> 24 < body[i] >>> 24) body[i] = p[i];
                    int x = p[i] >> 16 & 255, y = p[i] >> 8 & 255, z = p[i] & 255;
                    if (p[i] >>> 24 > 100 && Math.max(x, Math.max(y, z)) - Math.min(x, Math.min(y, z)) > 60) charged[i] = true;
                }
            }
            int[] empty = pixels(f[0]);
            for (int i = 0; i < body.length; i++) if (bare != null) body[i] = empty[i]; else if (charged[i]) body[i] = 0;
            Bitmap shell = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            shell.setPixels(body, 0, w, 0, 0, w, h);
            RectF to = new RectF(3, 8, 89, 48);
            m.put("sys_stat_battery_outside", new ThemeBuilder.Picture(Icons.png(place(shell, r, 92, 56, to, false, 255)), c));
            for (int k = 1; k <= 10; k++) {
                int[] p = pixels(f[Math.min(f.length - 1, Math.round((f.length - 1) * k / 10f))]);
                for (int i = 0; i < p.length; i++) { int a = bare != null ? p[i] == empty[i] ? 0 : p[i] >>> 24 : (p[i] >>> 24) - (body[i] >>> 24); p[i] = p[i] & 0xffffff | Math.max(0, a) << 24; }
                Bitmap charge = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                charge.setPixels(p, 0, w, 0, 0, w, h);
                ThemeBuilder.Picture pic = new ThemeBuilder.Picture(Icons.png(place(charge, r, 92, 56, to, false, 255)), c);
                if (c) pic.layers = 3;
                String n = k == 10 ? "full" : String.valueOf(k * 10);
                m.put("sys_stat_battery_" + n, pic);
                for (String s : new String[]{"fast_charging", "lightning_charging", "super_fast_charging", "game"}) m.put("statusbar_battery_" + s + "_" + n, pic);
            }
        }
        return m;
    }

    // signal, Wi-Fi, battery for the preview
    static Bitmap[] sample(File dir) {
        Bitmap[] r = new Bitmap[3];
        Bitmap s = load(dir, "stat_sys_signal_3"), w = load(dir, "stat_sys_wifi_signal_3"), strip = load(dir, "stat_sys_battery");
        if (s != null) r[0] = place(s, box(s), 60, 56, new RectF(2, 7, 58, 49), false, 255);
        if (w != null) r[1] = place(w, box(w), 60, 56, new RectF(2, 7, 58, 49), false, 255);
        if (strip != null) { Bitmap[] f = frames(strip), bare = f.length > 0 ? unnumbered(f) : null; if (bare != null) f = bare; if (f.length > 0) { Bitmap b = f[f.length * 7 / 10]; r[2] = place(b, box(b), 92, 56, new RectF(3, 8, 89, 48), false, 255); } }
        return r;
    }

    // the round field behind the icons of the panel; the phone colours it itself, so only its outline is taken
    static ThemeBuilder.Picture tile(File dir) {
        Bitmap b = load(dir, "tile");
        if (b == null || Math.abs(b.getWidth() - b.getHeight()) > b.getWidth() / 8) return null; // some themes have a wide one there
        int[] p = pixels(b);
        int top = 1;
        for (int x : p) top = Math.max(top, x >>> 24);
        for (int i = 0; i < p.length; i++) p[i] = 0xffffff | Math.min(255, (p[i] >>> 24) * 255 / top) << 24;
        Bitmap w = Bitmap.createBitmap(b.getWidth(), b.getHeight(), Bitmap.Config.ARGB_8888);
        w.setPixels(p, 0, w.getWidth(), 0, 0, w.getWidth(), w.getHeight());
        return new ThemeBuilder.Picture(Icons.png(place(w, box(w), 160, 160, new RectF(0, 0, 160, 160), false, 255)), false);
    }

    // Icons of the panel: Xiaomi's name and state -> ZTE's drawables. When a tile is switched on, ZTE plays an animation and leaves
    // its last frame there, so the animations are replaced too. The torch is not in the list: the lock screen casts its animation
    // to AnimatedVectorDrawable and SystemUI would crash. Neither is the SIM card, whose icon tells which card is in use
    private static final String[][] PANEL = {
            {"wifi_on", "ic_qs_signal_wifi_4_bar_on", "qs_signal_wifi_4_no_bar", "signal_wifi_4_bar", "ic_qs_signal_wifi_4_bar_on_from_off_animation", "signal_wifi_lock_4_bar"},
            {"bluetooth_on", "bluetooth", "bluetooth_connected", "bluetooth_searching"}, {"cellular_on", "data", "data_animation"},
            {"airplane_on", "ic_qs_air_plane_mode_icon", "ic_qs_air_plane_mode_turn_on_animation"}, {"hotspot_on", "ic_qs_hotspot_on", "wifitethering_animation"},
            {"location_on", "place", "place_animation"}, {"nfc_on", "nfc", "nfc_animation"}, {"screen_shot_on", "capture_screen"}, {"power_save_on", "smart_power_save"},
            {"quiet_on", "do_not_disturb_2", "donotdisturb_on"}, {"paper_mode_on", "brightness_eyes", "brightnesseyes_animation", "read_mode"}, {"screen_lock_off", "screen_lock_portrait"},
            {"mute_off", "ic_volume_ringer_mfv", "notificationsoff_on"}, {"mute_on", "ic_volume_ringer_mute_mfv", "vibration_notificationsoff"}, {"vibrate_on", "ic_volume_ringer_vibrate_mfv", "notifications_vibration"}};

    private static int signs(File dir) { int n = 0; String[] l = dir.list(); if (l != null) for (String s : l) if (s.startsWith("qs_") && !(s.endsWith("_off.png") && new File(dir, s.replace("_off.png", "_on.png")).exists())) n++; return n; }

    static boolean hasPanel(File dir) { String[] l = dir.list(); if (l != null) for (String n : l) if (n.startsWith("qs_") && load(dir, n.replace(".png", "")) != null) return true; return false; }

    static Map<String, ThemeBuilder.Picture> panel(File dir) {
        Map<String, ThemeBuilder.Picture> m = new LinkedHashMap<>();
        for (String[] r : PANEL) {
            Bitmap b = load(dir, "qs_" + r[0]);
            if (b == null) b = load(dir, "qs_" + (r[0].endsWith("_on") ? r[0].replaceAll("_on$", "_off") : r[0].replaceAll("_off$", "_on")));
            // no Wi-Fi sign or an invisible one: that of the status bar goes with the theme
            if (b == null && r[0].equals("wifi_on") && (new File(dir, "qs_wifi_on.png").exists() || signs(dir) >= 4)) { b = load(dir, "stat_sys_wifi_signal_4"); if (b != null && own(b)) b = null; }
            if (b == null) continue;
            ThemeBuilder.Picture p = glyph(b, box(b));
            for (int i = 1; i < r.length; i++) m.put(r[i], p); // the volume panel, which shares the bells, tints them as well
        }
        // the strength of a connected network, from the status bar of the same theme
        Bitmap full = load(dir, "stat_sys_wifi_signal_4");
        if (full != null && !own(full) && m.containsKey("signal_wifi_4_bar")) for (int i = 0; i <= 4; i++) {
            Bitmap b = load(dir, "stat_sys_wifi_signal_" + i);
            if (b == null || b.getWidth() != full.getWidth() || b.getHeight() != full.getHeight()) continue;
            ThemeBuilder.Picture p = glyph(b, box(full));
            if (i < 4) for (String n : new String[]{"signal_wifi_" + i + "_bar", "signal_wifi_lock_" + i + "_bar"}) m.put(n, p);
            for (int g = 4; g <= 6; g++) m.put("ic_qs_wifi_" + g + "_" + i, p);
        }
        return m;
    }

    // 24 dp with the sign in the middle; white, the panel tints it
    private static ThemeBuilder.Picture glyph(Bitmap b, Rect from) { return new ThemeBuilder.Picture(Icons.png(place(b, from, 96, 96, new RectF(9, 9, 87, 87), false, 255)), false); }

    // full-colour icons for the rows of Settings, 34 dp; one that is only a rim gets a dark plate, else ZTE's gradient shows through
    static final int ROW = 0xff17191d;

    // most of the theme's rows are bare signs or rims: they stand on dark plates, and so should the rows it has no icon for
    static boolean darkRows(File dir) {
        int bare = 0, all = 0;
        String[] l = dir.list();
        if (l != null) for (String n : l) {
            Bitmap b = n.startsWith("set_") && n.endsWith(".png") ? load(dir, n.substring(0, n.length() - 4)) : null;
            if (b == null) continue;
            all++;
            if (Tone.cover(pixels(b)) < .6f) bare++;
        }
        return all > 0 && (bare > all * .6f || !plated(dir));
    }

    // Whether the theme's Settings icons have plates or rims of their own. Decided for the whole set, so that a full square among bare
    // signs gets the same size as its neighbours: a plate or a rim is met from every side, a sign is not
    static boolean plated(File dir) {
        String[] l = dir.list();
        int whole = 0, all = 0;
        if (l != null) for (String n : l) {
            if (!n.startsWith("set_") || !n.endsWith(".png")) continue;
            Bitmap b = load(dir, n.substring(0, n.length() - 4));
            if (b == null) continue;
            all++;
            if (outline(pixels(b), b.getWidth(), b.getHeight()) > .95f) whole++;
        }
        return whole > all * .5f;
    }

    // the share of directions from the middle in which something stands at the edge
    private static float outline(int[] p, int w, int h) {
        int l = w, t = h, r = 0, b = 0;
        for (int i = 0; i < p.length; i++) if (p[i] >>> 24 > 60) { int x = i % w, y = i / w; l = Math.min(l, x); r = Math.max(r, x + 1); t = Math.min(t, y); b = Math.max(b, y + 1); }
        if (r <= l) return 0;
        float cx = (l + r) / 2f, cy = (t + b) / 2f, half = Math.max(r - l, b - t) / 2f;
        int met = 0;
        for (int k = 0; k < 72; k++) {
            double a = k * Math.PI / 36;
            for (float q = 1.4f; q > .84f; q -= .015f) {
                int x = (int) (cx + Math.cos(a) * half * q), y = (int) (cy + Math.sin(a) * half * q);
                if (x >= 0 && y >= 0 && x < w && y < h && p[y * w + x] >>> 24 > 60) { met++; break; }
            }
        }
        return met / 72f;
    }

    // The colour of the theme's bare signs when they share one: ZTE's signs for rows the theme has nothing for get it too. 0: none
    static int signColour(File dir) {
        if (!darkRows(dir) || plated(dir)) return 0;
        java.util.List<Integer> l = new java.util.ArrayList<>();
        int all = 0;
        for (String n : dir.list()) {
            Bitmap b = n.startsWith("set_") && n.endsWith(".png") ? load(dir, n.substring(0, n.length() - 4)) : null;
            if (b == null) continue;
            all++;
            if (coloured(b) && Tone.cover(pixels(b)) < .6f) l.add(Tone.main(pixels(b), null));
        }
        for (int c : l) {
            int same = 0;
            for (int o : l) if (Tone.dist(c, o) < .15f) same++;
            if (same > all * .6f) return c | 0xff000000;
        }
        return 0;
    }

    static Map<String, ThemeBuilder.Picture> settings(File dir) {
        Map<String, ThemeBuilder.Picture> m = new LinkedHashMap<>();
        boolean plates = darkRows(dir), signs = !plated(dir);
        String[] l = dir.list();
        if (l == null) return m;
        java.util.Arrays.sort(l);
        for (String n : l) {
            if (!n.startsWith("set_") || !n.endsWith(".png")) continue;
            String name = n.substring(4, n.length() - 4);
            Bitmap b = load(dir, "set_" + name);
            if (b == null) continue;
            int ink = 0;
            int[] p = pixels(b);
            for (int x : p) if (x >>> 24 > 200) ink++;
            if (ink < p.length * .6f && !coloured(b) && Tone.light(Tone.main(p, null)) < .4f) { // a black sign made for a white page
                for (int i = 0; i < p.length; i++) { int g = 255 - Math.round(Tone.light(p[i]) * 255); p[i] = p[i] & 0xff000000 | g << 16 | g << 8 | g; }
                b = Bitmap.createBitmap(b.getWidth(), b.getHeight(), Bitmap.Config.ARGB_8888);
                b.setPixels(p, 0, b.getWidth(), 0, 0, b.getWidth(), b.getHeight());
            }
            int dark = 0;
            for (int x : p) if (x >>> 24 > 200 && Tone.light(x) < .5f) dark++;
            if (plates && ink >= p.length * .6f && !coloured(b) && dark > ink * .5f && dark < ink * .97f) { // a white sign on a black field of its own: the common plate instead
                for (int i = 0; i < p.length; i++) p[i] = Math.round((p[i] >>> 24) * Tone.light(p[i])) << 24 | 0xffffff;
                b = Bitmap.createBitmap(b.getWidth(), b.getHeight(), Bitmap.Config.ARGB_8888);
                b.setPixels(p, 0, b.getWidth(), 0, 0, b.getWidth(), b.getHeight());
                ink = dark = 0;
                for (int x : p) if (x >>> 24 > 200) ink++;
            }
            boolean white = ink < p.length * .6f && !coloured(b) && dark < ink * .1f;
            float in = white || signs ? 28 : 0; // a sign needs room on its plate, as the phone's own ones have
            if (plates && white) { // the row itself has the dark plate, and ZTE paints the sign white
                m.put(name, new ThemeBuilder.Picture(Icons.png(place(b, box(b), 136, 136, new RectF(in, in, 136 - in, 136 - in), false, 255)), false));
                continue;
            }
            Bitmap o = Bitmap.createBitmap(136, 136, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(o);
            Paint q = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            if (plates || ink < p.length * .6f) { q.setColor(ROW); c.drawRoundRect(new RectF(0, 0, 136, 136), 38, 38, q); }
            Bitmap i = place(b, box(b), 136, 136, new RectF(in, in, 136 - in, 136 - in), false, 255);
            c.drawBitmap(i, null, new Rect(0, 0, 136, 136), q);
            m.put(name, new ThemeBuilder.Picture(Icons.png(o), true));
        }
        return m;
    }
}
