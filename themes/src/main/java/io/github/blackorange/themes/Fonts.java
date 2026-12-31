package io.github.blackorange.themes;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PushbackInputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

// Font files (ttf, otf, ttc). The phone takes one file for the whole system. From a single face it makes the bold one itself, but a
// collection of four it reads as weights 300, 400, 500 and 700, so the files of one family are put together into such a collection
final class Fonts {
    private Fonts() {}

    static final int[] SLOTS = {300, 400, 500, 700};
    static final String[] MUST = {"Aa1", "Жщ", "ґєії"};

    static final class Face {
        final byte[] data;
        String name = "";
        int weight = 400;
        boolean italic;
        Face(byte[] d) { data = d; }
    }

    static boolean is(byte[] b) { return b != null && b.length > 100 && kind(b) != 0; }

    private static int kind(byte[] b) { // 1: one face, 2: a collection
        int m = ByteBuffer.wrap(b).getInt(0);
        return m == 0x00010000 || m == 0x74727565 || m == 0x4f54544f ? 1 : m == 0x74746366 ? 2 : 0;
    }

    static boolean collection(byte[] b) { return kind(b) == 2; }

    private static int u16(ByteBuffer b, int at) { return b.getShort(at) & 0xffff; }

    // start of the face's table directory
    private static int start(ByteBuffer b) { return b.getInt(0) == 0x74746366 ? b.getInt(u16(b, 10) > 1 ? 16 : 12) : 0; }

    private static int table(ByteBuffer b, String tag) {
        int at = start(b), want = ByteBuffer.wrap(tag.getBytes(StandardCharsets.US_ASCII)).getInt();
        for (int i = 0, n = u16(b, at + 4); i < n; i++) if (b.getInt(at + 12 + i * 16) == want) return b.getInt(at + 12 + i * 16 + 8);
        return -1;
    }

    static Face face(byte[] d) throws IOException {
        if (!is(d)) throw new IOException("not a ttf, otf or ttc font");
        try {
            ByteBuffer b = ByteBuffer.wrap(d);
            Face f = new Face(d);
            int os = table(b, "OS/2"), head = table(b, "head"), name = table(b, "name");
            if (head < 0 || table(b, "cmap") < 0) throw new IOException("the font has no letters");
            if (os >= 0) f.weight = u16(b, os + 4);
            f.italic = (u16(b, head + 44) & 2) != 0;
            if (name >= 0) for (int i = 0, n = u16(b, name + 2), text = name + u16(b, name + 4); i < n; i++) {
                int r = name + 6 + i * 12;
                if (u16(b, r) != 3 || u16(b, r + 6) != 1 && u16(b, r + 6) != 16) continue;
                if (!f.name.isEmpty() && u16(b, r + 4) != 0x409) continue;
                f.name = new String(d, text + u16(b, r + 10), u16(b, r + 8), StandardCharsets.UTF_16BE).trim();
            }
            // some have their name only in the old table for the Mac
            if (f.name.isEmpty() && name >= 0) for (int i = 0, n = u16(b, name + 2), text = name + u16(b, name + 4); i < n && f.name.isEmpty(); i++) {
                int r = name + 6 + i * 12;
                if (u16(b, r) == 1 && u16(b, r + 6) == 1) f.name = new String(d, text + u16(b, r + 10), u16(b, r + 8), StandardCharsets.ISO_8859_1).trim();
            }
            return f;
        } catch (RuntimeException e) { throw new IOException("a damaged font"); }
    }

    // whether the font itself has all these letters; the phone draws missing ones with its own font
    static boolean has(byte[] d, String s) {
        try {
            ByteBuffer b = ByteBuffer.wrap(d);
            int cmap = table(b, "cmap");
            for (int i = 0; i < s.length(); i++) {
                boolean found = false;
                for (int k = 0, n = u16(b, cmap + 2); k < n && !found; k++) {
                    int p = u16(b, cmap + 4 + k * 8);
                    if (p == 0 || p == 3) found = maps(b, cmap + b.getInt(cmap + 8 + k * 8), s.charAt(i));
                }
                if (!found) return false;
            }
            return true;
        } catch (RuntimeException e) { return false; }
    }

    private static boolean maps(ByteBuffer b, int t, int c) {
        int format = u16(b, t);
        if (format == 12) {
            for (int i = 0, n = b.getInt(t + 12); i < n; i++) if (c >= b.getInt(t + 16 + i * 12) && c <= b.getInt(t + 20 + i * 12)) return true;
        } else if (format == 4) {
            int two = u16(b, t + 6);
            for (int i = 0; i < two; i += 2) {
                if (c > u16(b, t + 14 + i)) continue;
                int from = u16(b, t + 16 + two + i), delta = u16(b, t + 16 + two * 2 + i), at = t + 16 + two * 3 + i, off = u16(b, at);
                if (c < from) return false;
                int g = off == 0 ? c : u16(b, at + off + (c - from) * 2);
                return g != 0 && (g + delta & 0xffff) != 0;
            }
        }
        return false;
    }

    // the fonts of a file the user has chosen: the font itself or everything in an archive. A Xiaomi theme with a font (.mtz) is an
    // archive too; its part "fonts" can be another one inside
    static void read(InputStream in, List<Face> to) throws IOException {
        PushbackInputStream p = new PushbackInputStream(in, 2);
        if (!zip(p)) { to.add(face(all(p))); return; }
        walk(p, to, 0);
        if (to.isEmpty()) throw new IOException("no fonts in the archive");
    }

    private static boolean zip(PushbackInputStream p) throws IOException {
        byte[] h = new byte[2];
        int n = p.read(h);
        if (n == 1) n += Math.max(0, p.read(h, 1, 1));
        if (n > 0) p.unread(h, 0, n);
        return n == 2 && h[0] == 'P' && h[1] == 'K';
    }

    private static void walk(InputStream in, List<Face> to, int depth) throws IOException {
        Zips.each(in, 900L << 20, (e, z) -> {
            String n = e.getName().toLowerCase(Locale.ROOT);
            if (n.contains("__macosx")) return;
            if (n.endsWith(".zip") || n.endsWith(".mtz") || n.endsWith("fonts")) {
                PushbackInputStream p = new PushbackInputStream(z, 2);
                if (depth < 3 && zip(p)) walk(p, to, depth + 1);
                return;
            }
            if (!n.endsWith(".ttf") && !n.endsWith(".otf") && !n.endsWith(".ttc")) return;
            byte[] b = all(z);
            long total = b.length;
            for (Face f : to) total += f.data.length;
            if (total > 120 << 20) throw new IOException("too many fonts in the archive");
            try { to.add(face(b)); } catch (IOException ignored) {}
        });
    }

    static byte[] all(InputStream in) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] b = new byte[65536];
        for (int n; (n = in.read(b)) > 0; ) { o.write(b, 0, n); if (o.size() > 60 << 20) throw new IOException("the file is too large"); }
        return o.toByteArray();
    }

    // one file for the phone; upright faces of the family of the plainest one
    static byte[] pack(List<Face> all, StringBuilder name) {
        Face main = null;
        for (Face f : all) if (main == null || score(f) < score(main)) main = f;
        name.append(main.name);
        List<Face> family = new ArrayList<>();
        for (Face f : all) if (!f.italic && kind(f.data) == 1 && f.name.split(" ")[0].equals(main.name.split(" ")[0])) family.add(f);
        if (family.size() < 2 || kind(main.data) == 2) return main.data;
        List<Face> used = new ArrayList<>();
        int[] pick = new int[SLOTS.length];
        for (int i = 0; i < SLOTS.length; i++) {
            Face best = null;
            for (Face f : family) if (best == null || Math.abs(f.weight - SLOTS[i]) < Math.abs(best.weight - SLOTS[i])) best = f;
            if (!used.contains(best)) used.add(best);
            pick[i] = used.indexOf(best);
        }
        if (used.size() < 2) return main.data;
        int head = 12 + 4 * SLOTS.length, at = head;
        int[] dir = new int[used.size()], body = new int[used.size()];
        for (int i = 0; i < used.size(); i++) { dir[i] = at; at += 12 + 16 * u16(ByteBuffer.wrap(used.get(i).data), 4); }
        for (int i = 0; i < used.size(); i++) { body[i] = at; at += used.get(i).data.length + 3 & ~3; }
        ByteBuffer o = ByteBuffer.allocate(at);
        o.putInt(0x74746366).putInt(0x00010000).putInt(SLOTS.length);
        for (int p : pick) o.putInt(dir[p]);
        for (int i = 0; i < used.size(); i++) {
            ByteBuffer in = ByteBuffer.wrap(used.get(i).data);
            int n = u16(in, 4);
            o.position(dir[i]);
            o.put(used.get(i).data, 0, 12 + 16 * n);
            for (int k = 0; k < n; k++) o.putInt(dir[i] + 12 + 16 * k + 8, in.getInt(12 + 16 * k + 8) + body[i]);
            o.position(body[i]);
            o.put(used.get(i).data);
        }
        return o.array();
    }

    private static int score(Face f) { return Math.abs(f.weight - 400) + (f.italic ? 2000 : 0) + (has(f.data, "A") ? 0 : 10000) + f.name.length(); }
}
