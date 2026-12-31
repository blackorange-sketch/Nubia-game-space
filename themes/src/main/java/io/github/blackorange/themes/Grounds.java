package io.github.blackorange.themes;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.CRC32;

// The pictures a theme lays under the screens of system apps: the ground of the window, the header and the frame of a row.
// All ZTE apps are built with one library, where the window takes its ground from drawable/bg and the header from drawable/acb_bg,
// so the picture of a Xiaomi theme lies in every one of them
final class Grounds {
    private Grounds() {}

    static final int BG = 0, HEAD = 1, ROW = 2;
    private static final String[] NAME = {"bg", "head", "row"};
    private static final Pattern[] WHAT = {
            Pattern.compile("(miuix_appcompat_)?(v[0-9]_)?(settings_)?window_bg(_light|_dark)?"),
            Pattern.compile("(miuix_appcompat_)?(v[0-9]_)?action_bar_bg(_light|_dark)?"),
            Pattern.compile("(miuix_)?preference_(single|middle)_item_bg_(light|dark)_normal|(miuix_appcompat_)?list_item_bg_normal(_light|_dark)?|preference_item_bg(_light|_dark)?")};

    static File file(File parts, int kind, boolean night) { return new File(parts, "ground_" + NAME[kind] + (night ? "_night" : "") + (kind == BG ? ".jpg" : ".png")); }
    static boolean has(File parts) { for (int k = 0; k < 3; k++) for (int n = 0; n < 2; n++) if (file(parts, k, n == 1).exists()) return true; return false; }

    // ---- reading

    static final class Finder {
        private final byte[][][] best = new byte[3][2][];
        private final int[][] rank = new int[3][2];
        private final Map<String, byte[]> store = new HashMap<>(); // pictures of Settings by mode and name: a theme may name one and lend it to the rest
        private final Map<String, String> lent = new HashMap<>();
        private long kept;

        private static int kind(String n) { for (int k = 0; k < WHAT.length; k++) if (WHAT[k].matcher(n).matches()) return k; return -1; }

        void picture(String low, String n, byte[] b) {
            int from = low.contains("com.android.settings/") ? 4 : low.contains("framework-miui-res") ? 3 : low.matches("(.*/)?com\\.(android\\.(contacts|mms|deskclock|calendar)|miui\\.(securitycenter|home))/.*") ? 2 : 0;
            if (from == 0) return;
            int night = low.contains("nightmode/") ? 1 : 0, k = kind(n);
            if (from == 4 && b.length < 400000 && kept < 12 << 20 && store.put(night + n, b) == null) kept += b.length;
            if (k >= 0) take(k, night, from * 2 + (n.contains("settings") || n.contains("preference") ? 1 : 0), b);
        }

        private void take(int k, int night, int r, byte[] b) {
            if (r <= rank[k][night] || !fits(k, b)) return;
            rank[k][night] = r;
            best[k][night] = b;
        }

        private static final Pattern LENT = Pattern.compile("<drawable\\s+name=\"([^\"]+)\"\\s*>\\s*([^<\\s]+)\\s*</drawable>");
        void lent(String low, String s) {
            if (!low.contains("com.android.settings/")) return;
            for (Matcher m = LENT.matcher(s.replaceAll("(?s)<!--.*?-->", "")); m.find(); ) lent.put((low.contains("nightmode/") ? 1 : 0) + bare(m.group(1)), bare(m.group(2)));
        }
        private static String bare(String f) { return f.toLowerCase(java.util.Locale.ROOT).replaceAll("(\\.9)?\\.(png|webp|jpg)$", ""); }

        void write(File parts) throws IOException {
            for (Map.Entry<String, String> e : lent.entrySet()) {
                int night = e.getKey().charAt(0) - '0', k = kind(e.getKey().substring(1));
                byte[] b = k < 0 ? null : store.get(night + e.getValue());
                if (b != null) take(k, night, 8, b);
            }
            store.clear();
            Bitmap[] g = {ground(best[BG][0]), ground(best[BG][1])};
            float[] l = {g[0] == null ? 0 : light(g[0]), g[1] == null ? 0 : light(g[1])};
            // a dark picture under the dark text of the day would hide it; such a theme shows itself in the dark mode
            if (g[0] != null && l[0] < .42f) { if (g[1] == null) { g[1] = g[0]; l[1] = l[0]; } g[0] = null; }
            if (g[1] != null && l[1] > .45f) g[1] = null;
            for (int n = 0; n < 2; n++) if (g[n] != null) {
                if (n == 0 && l[0] < .72f) new Canvas(g[0]).drawColor(Math.round(255 * (.72f - l[0]) / (1 - l[0])) << 24 | 0xffffff);
                try (OutputStream o = new FileOutputStream(file(parts, BG, n == 1))) { g[n].compress(Bitmap.CompressFormat.JPEG, 90, o); }
                for (int k = HEAD; k <= ROW; k++) if (best[k][n] != null && suits(best[k][n], n == 1)) try (OutputStream o = new FileOutputStream(file(parts, k, n == 1))) { o.write(k == ROW || nine(best[k][n]) ? tight(best[k][n]) : best[k][n]); }
            }
        }

        // white text needs a dark plate, black one a light plate
        private static boolean suits(byte[] b, boolean night) { Bitmap m = BitmapFactory.decodeByteArray(b, 0, b.length); return m != null && night == light(m) < .45f; }
    }

    private static boolean fits(int k, byte[] b) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(b, 0, b.length, o);
        int w = o.outWidth, h = o.outHeight;
        if (k == BG) return w >= 300 && h >= 600 && drawn(b); // black and white ones the phone has by itself
        if (k == HEAD) return w >= 600 && h >= 90 && lively(b);
        return w >= 60 && h >= 40 && nine(b) && framed(b);
    }

    private static int[] pixels(Bitmap m) { int[] p = new int[m.getWidth() * m.getHeight()]; m.getPixels(p, 0, m.getWidth(), 0, 0, m.getWidth(), m.getHeight()); return p; }

    // faint lines on an even ground are a picture too; the rim, where marks of nine-patches lie, does not count
    private static boolean drawn(byte[] b) {
        Bitmap m = BitmapFactory.decodeByteArray(b, 0, b.length);
        if (m == null) return false;
        int w = m.getWidth(), h = m.getHeight(), most = 0, odd = 0, all = 0;
        int[] p = pixels(m);
        Map<Integer, Integer> n = new HashMap<>();
        for (int y = 3; y < h - 3; y += 3) for (int x = 3; x < w - 3; x += 3) { int k = p[y * w + x], q = n.merge(k, 1, Integer::sum); if (q > n.getOrDefault(most, 0)) most = k; }
        for (int y = 3; y < h - 3; y++) for (int x = 3; x < w - 3; x++) { int c = p[y * w + x]; all++; if (Math.abs((c >>> 24) - (most >>> 24)) > 40 || Tone.dist(c, most) > .015f) odd++; }
        return odd > all / 50;
    }

    // more than one even colour
    private static boolean lively(byte[] b) {
        Bitmap m = BitmapFactory.decodeByteArray(b, 0, b.length);
        if (m == null) return false;
        int[] p = pixels(m);
        int odd = 0, w = m.getWidth(), first = p[m.getHeight() / 2 * w + w / 2];
        for (int c : p) if (Math.abs((c >>> 24) - (first >>> 24)) > 40 || Tone.dist(c, first) > .04f) odd++;
        return odd > p.length / 20;
    }

    // a plate with a line of another colour around it: even cards of one colour ZTE's rows do not need
    private static boolean framed(byte[] b) {
        Bitmap m = BitmapFactory.decodeByteArray(b, 0, b.length);
        if (m == null) return false;
        int w = m.getWidth(), h = m.getHeight(), mid = m.getPixel(w / 2, h / 2);
        for (int y = 0; y < h / 2; y++) { int c = m.getPixel(w / 2, y); if (c >>> 24 > 90 && Tone.vivid(c) > .3f && Tone.dist(c, mid) > .15f) return true; }
        return false;
    }

    private static float light(Bitmap m) {
        double s = 0, a = 0;
        int w = m.getWidth(), h = m.getHeight();
        for (int y = 0; y < 40; y++) for (int x = 0; x < 20; x++) { int c = m.getPixel(x * w / 20, y * h / 40); s += Tone.light(c) * (c >>> 24); a += c >>> 24; }
        return a == 0 ? .5f : (float) (s / a);
    }

    // the top of the picture in the proportions of a tall screen; only its middle is kept when it is broader
    private static Bitmap ground(byte[] b) {
        Bitmap m = b == null ? null : BitmapFactory.decodeByteArray(b, 0, b.length);
        if (m == null) return null;
        int w = m.getWidth() - 2, h = m.getHeight() - 2, cw = Math.min(w, Math.round(h * .47f)), ch = Math.min(h, Math.round(w / .43f)), to = Math.min(1080, Math.round(cw * 1.15f));
        Bitmap r = Bitmap.createBitmap(to, Math.round(ch * (float) to / cw), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(r);
        c.drawColor(0xff000000);
        int l = 1 + (w - cw) / 2;
        c.drawBitmap(m, new Rect(l, 1, l + cw, 1 + ch), new Rect(0, 0, r.getWidth(), r.getHeight()), new Paint(Paint.FILTER_BITMAP_FLAG));
        m.recycle();
        return r;
    }

    // ---- compiled nine-patches: how they stretch is written in a chunk of the png

    private static int chunk(byte[] b) {
        if (b.length < 40 || (b[0] & 255) != 0x89) return -1;
        ByteBuffer q = ByteBuffer.wrap(b);
        for (int i = 8; i + 12 <= b.length; ) {
            int n = q.getInt(i);
            if (n < 0 || i + 12L + n > b.length) return -1;
            if (b[i + 4] == 'n' && b[i + 5] == 'p' && b[i + 6] == 'T' && b[i + 7] == 'c') return n >= 32 ? i : -1;
            i += 12 + n;
        }
        return -1;
    }

    static boolean nine(byte[] b) { return chunk(b) > 0; }

    // without its padding, which would push the row apart
    private static byte[] tight(byte[] in) {
        int i = chunk(in);
        byte[] b = in.clone();
        ByteBuffer q = ByteBuffer.wrap(b);
        int n = q.getInt(i);
        for (int k = 0; k < 4; k++) q.putInt(i + 8 + 12 + k * 4, 0);
        CRC32 c = new CRC32();
        c.update(b, i + 4, n + 4);
        q.putInt(i + 8 + n, (int) c.getValue());
        return b;
    }

    // ---- the frame of a row

    // The lists draw the same drawable behind their rows (from 52 dp) and behind the dividers between groups (32 dp), where an empty
    // frame looks like a row without text. So the frame is put together of three parts, each of which has no room left when the
    // height is 34 dp: the top, the bottom and what is between them
    private static final int PART = 52; // 17 dp and a third, in pixels of 480 dpi

    private static byte[][] pieces(byte[] in) {
        int i = chunk(in);
        if (i < 0 || in[i + 10] != 2) return null;
        ByteBuffer q = ByteBuffer.wrap(in);
        int nx = in[i + 9], at = i + 8 + 32;
        if (nx < 2 || nx % 2 != 0) return null;
        int[] dx = new int[nx];
        for (int k = 0; k < nx; k++) dx[k] = q.getInt(at + 4 * k);
        int y0 = q.getInt(at + 4 * nx), y1 = q.getInt(at + 4 * nx + 4);
        Bitmap m = BitmapFactory.decodeByteArray(in, 0, in.length);
        if (m == null || y0 > PART || m.getHeight() - y1 > PART || y1 <= y0) return null;
        int w = m.getWidth(), h = m.getHeight(), mid = (y0 + y1) / 2; // the corners have ended there: this line is repeated
        Bitmap[] r = {Bitmap.createBitmap(w, PART + 1, Bitmap.Config.ARGB_8888), Bitmap.createBitmap(w, 2, Bitmap.Config.ARGB_8888), Bitmap.createBitmap(w, PART + 1, Bitmap.Config.ARGB_8888)};
        int[] line = new int[w];
        for (int y = 0; y < PART; y++) {
            m.getPixels(line, 0, w, 0, Math.min(y, mid), w, 1);
            r[0].setPixels(line, 0, w, 0, y, w, 1);
            m.getPixels(line, 0, w, 0, Math.max(h - PART + y, mid), w, 1);
            r[2].setPixels(line, 0, w, 0, y + 1, w, 1);
        }
        m.getPixels(line, 0, w, 0, mid, w, 1);
        for (int y = 0; y < 2; y++) r[1].setPixels(line, 0, w, 0, y, w, 1);
        return new byte[][]{nine(r[0], dx, PART, PART + 1), nine(r[1], dx, 0, 2), nine(r[2], dx, 0, 1)};
    }

    // a compiled nine-patch
    private static byte[] nine(Bitmap m, int[] dx, int y0, int y1) {
        int nx = dx.length, w = m.getWidth(), across = nx + 1 - (dx[0] == 0 ? 1 : 0) - (dx[nx - 1] == w ? 1 : 0), down = 3 - (y0 == 0 ? 1 : 0) - (y1 == m.getHeight() ? 1 : 0), n = 32 + 4 * (nx + 2 + across * down);
        ByteBuffer c = ByteBuffer.allocate(n + 12);
        c.putInt(n).put(new byte[]{'n', 'p', 'T', 'c', 0, (byte) nx, 2, (byte) (across * down)});
        for (int i = 0; i < 7; i++) c.putInt(0); // two offsets, no padding, one offset more
        for (int x : dx) c.putInt(x);
        c.putInt(y0).putInt(y1);
        for (int i = 0; i < across * down; i++) c.putInt(1); // nothing is said about the colours
        CRC32 k = new CRC32();
        k.update(c.array(), 4, n + 4);
        c.putInt((int) k.getValue());
        byte[] png = Icons.png(m), r = new byte[png.length + n + 12];
        System.arraycopy(png, 0, r, 0, 33);
        System.arraycopy(c.array(), 0, r, 33, n + 12);
        System.arraycopy(png, 33, r, 33 + n + 12, png.length - 33);
        return r;
    }

    // names of the top, the middle and the bottom
    static byte[] rows(Arsc.Builder b, String[] n) {
        float[][] in = {{0, 34}, {17, 17.25f}, {34, 0}};
        Arsc.Node l = new Arsc.Node("layer-list");
        for (int i = 0; i < 3; i++) l.add(new Arsc.Node("item").set("drawable", 0x01010199, Arsc.REF, b.id("drawable", n[i])).set("gravity", 0x010100af, 0x11, 0x77)
                .set("height", 0x01010155, 5, Arsc.dp(0)).set("top", 0x010101ae, 5, Arsc.dp(in[i][0])).set("bottom", 0x010101b0, 5, Arsc.dp(in[i][1])));
        return Arsc.xml(l);
    }

    // three pictures of the app that are never shown give their names
    private static String[] names(Arsc.Table t) {
        Map<String, Integer> n = new java.util.TreeMap<>(java.util.Collections.reverseOrder());
        for (Arsc.FileRes f : t.files) if (f.type.equals("drawable") && f.name.matches(ThemeBuilder.SPARE)) n.merge(f.name, 1, Integer::sum);
        String[] r = new String[3];
        int i = 0;
        for (Map.Entry<String, Integer> e : n.entrySet()) if (e.getValue() == 1 && i < 3) r[i++] = e.getKey();
        return i == 3 ? r : null;
    }

    // ---- into the overlay of an app

    private static final java.util.Set<String> LISTS = new java.util.HashSet<>(java.util.Arrays.asList("com.android.settings", "com.zte.zgesture", "com.zte.fingerprints", "com.zte.powersavemode", "com.zte.faceverify", "com.android.settings.intelligence"));

    static void add(File parts, String pkg, Arsc.Table t, Arsc.Builder b, Map<String, byte[]> files, Map<String, String> links) throws IOException {
        if (parts == null || pkg.equals("com.android.systemui") || pkg.equals("androidzte") || !t.drawables.contains("bg") || !t.colors.containsKey("mfvc_bg_color")) return;
        for (int n = 0; n < 2; n++) {
            boolean night = n == 1;
            File f = file(parts, BG, night);
            if (!f.exists()) continue;
            if (n == 0 || !file(parts, BG, false).exists()) for (String c : new String[]{"bg", "acb_bg", "item_background_material"}) b.remove("drawable", c);
            if (n == 0 || !file(parts, BG, false).exists()) for (String c : new String[]{"statusbar_color", "mfv_common_sk_bg"}) b.remove("color", c);
            put(b, files, "bg", night, 640, ".jpg", f);
            boolean head = file(parts, HEAD, night).exists();
            if (t.drawables.contains("acb_bg")) {
                if (head) put(b, files, "acb_bg", night, 480, nine(MainActivity.bytes(file(parts, HEAD, night))) ? ".9.png" : ".png", file(parts, HEAD, night));
                else b.add("drawable", "acb_bg", Arsc.config(night, 0), Arsc.ARGB8, 0);
            }
            // the bars of the system over the same ground
            for (String c : new String[]{"statusbar_color", "mfv_common_sk_bg"}) if (t.colors.containsKey(c)) b.add("color", c, Arsc.config(night, 0), Arsc.ARGB8, 0);
            if (LISTS.contains(pkg) && t.drawables.contains("item_background_material") && file(parts, ROW, night).exists()) {
                String[] to = names(t);
                byte[][] p = to == null ? null : pieces(MainActivity.bytes(file(parts, ROW, night)));
                if (p == null) { put(b, files, "item_background_material", night, 480, ".9.png", file(parts, ROW, night)); continue; }
                for (int i = 0; i < 3; i++) {
                    String f1 = "res/drawable" + (night ? "-night" : "") + "-xxhdpi-v4/" + to[i] + ".9.png";
                    files.put(f1, p[i]);
                    b.add("drawable", to[i], Arsc.config(night, 480), f1);
                }
                String x = "res/drawable/item_background_material.xml";
                links.put(x, "rows:" + to[0] + "," + to[1] + "," + to[2]);
                b.add("drawable", "item_background_material", Arsc.config(night, 0), x);
            }
        }
    }

    private static void put(Arsc.Builder b, Map<String, byte[]> files, String n, boolean night, int density, String end, File f) throws IOException {
        String p = "res/drawable" + (night ? "-night" : "") + (density == 640 ? "-xxxhdpi-v4/" : "-xxhdpi-v4/") + n + end;
        files.put(p, MainActivity.bytes(f));
        b.add("drawable", n, Arsc.config(night, density), p);
    }
}
