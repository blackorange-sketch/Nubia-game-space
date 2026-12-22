package io.github.blackorange.themes;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

// Reads the colours of an apk's resources.arsc and writes the small tables of theme overlays (no Android classes here,
// so it can be tested on a computer).
final class Arsc {
    static final int REF = 1, STRING = 3, ARGB8 = 0x1c, RGB8 = 0x1d, ARGB4 = 0x1e, RGB4 = 0x1f;
    static final int CONFIG = 64; // bytes of a ResTable_config as written here

    private Arsc() {}

    static final class Value {
        final int type, data;
        Value(int type, int data) { this.type = type; this.data = data; }
        boolean isColor() { return type >= ARGB8 && type <= RGB4; }
    }

    // one variant of a colour: the raw configuration (night, version…) and its value
    static final class Variant {
        final byte[] config;
        final Value value;
        Variant(byte[] config, Value value) { this.config = config; this.value = value; }
        boolean night() { return config.length > 29 && (config[29] & 0x30) == 0x20; }
    }

    static final class Table {
        String pkg = "";
        final Map<String, List<Variant>> colors = new TreeMap<>();
        final Map<Integer, String> idToName = new LinkedHashMap<>();

        // the colour a variant ends up as, following references inside the package; null when it is not a plain colour
        Integer resolve(Value v, boolean night) {
            for (int depth = 0; depth < 12 && v != null; depth++) {
                if (v.isColor()) return v.type == RGB8 || v.type == RGB4 ? v.data | 0xff000000 : v.data;
                if (v.type != REF) return null;
                List<Variant> l = colors.get(String.valueOf(idToName.get(v.data)));
                if (l == null) return null;
                Value plain = null, dark = null;
                for (Variant x : l) if (x.night()) { if (dark == null) dark = x.value; } else if (plain == null) plain = x.value;
                v = night && dark != null ? dark : plain != null ? plain : dark;
            }
            return null;
        }
    }

    static Table read(String apk) throws IOException {
        byte[] b;
        try (ZipFile z = new ZipFile(apk)) {
            ZipEntry e = z.getEntry("resources.arsc");
            if (e == null) return new Table();
            b = new byte[(int) e.getSize()];
            try (InputStream in = z.getInputStream(e)) {
                int off = 0, n;
                while (off < b.length && (n = in.read(b, off, b.length - off)) > 0) off += n;
            }
        }
        return parse(ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN));
    }

    static Table parse(ByteBuffer b) {
        Table t = new Table();
        int end = Math.min(b.limit(), b.getInt(4));
        for (int o = u16(b, 2); o + 8 <= end; o += b.getInt(o + 4)) {
            if (b.getInt(o + 4) < 8) break;
            if (u16(b, o) == 0x200) { readPackage(b, o, t); break; }
        }
        return t;
    }

    private static void readPackage(ByteBuffer b, int p, Table t) {
        int id = b.getInt(p + 8), size = b.getInt(p + 4);
        StringBuilder n = new StringBuilder();
        for (int i = 0; i < 128; i++) { char c = b.getChar(p + 12 + i * 2); if (c == 0) break; n.append(c); }
        t.pkg = n.toString();
        int typePool = p + b.getInt(p + 268), keyPool = p + b.getInt(p + 276);
        int types = b.getInt(typePool + 8);
        int color = 0;
        for (int i = 0; i < types; i++) if (string(b, typePool, i).equals("color")) color = i + 1;
        if (color == 0) return;
        for (int o = p + u16(b, p + 2); o + 8 <= p + size; o += b.getInt(o + 4)) {
            if (b.getInt(o + 4) < 8) break;
            if (u16(b, o) != 0x201 || (b.get(o + 8) & 0xff) != color) continue;
            int flags = b.get(o + 9) & 0xff, count = b.getInt(o + 12), start = o + b.getInt(o + 16), head = o + u16(b, o + 2);
            int cs = b.getInt(o + 20);
            byte[] config = new byte[CONFIG];
            for (int i = 4; i < Math.min(cs, CONFIG); i++) config[i] = b.get(o + 20 + i);
            config[0] = CONFIG;
            for (int i = 0; i < count; i++) {
                int entry = i, off;
                if ((flags & 1) != 0) { entry = u16(b, head + i * 4); off = u16(b, head + i * 4 + 2) * 4; }
                else if ((flags & 2) != 0) { off = u16(b, head + i * 2); if (off == 0xffff) continue; off *= 4; }
                else { off = b.getInt(head + i * 4); if (off == -1) continue; }
                int e = start + off, ef = u16(b, e + 2);
                String key;
                Value v;
                if ((ef & 8) != 0) { key = string(b, keyPool, u16(b, e)); v = new Value(ef >> 8, b.getInt(e + 4)); } // compact entry
                else {
                    if ((ef & 1) != 0) continue;
                    key = string(b, keyPool, b.getInt(e + 4));
                    int val = e + u16(b, e);
                    v = new Value(b.get(val + 3) & 0xff, b.getInt(val + 4));
                }
                t.idToName.put(id << 24 | color << 16 | entry, key);
                List<Variant> l = t.colors.get(key);
                if (l == null) t.colors.put(key, l = new ArrayList<>());
                l.add(new Variant(config, v));
            }
        }
    }

    private static int u16(ByteBuffer b, int o) { return b.getShort(o) & 0xffff; }

    private static String string(ByteBuffer b, int pool, int i) {
        boolean utf8 = (b.getInt(pool + 16) & 0x100) != 0;
        int o = pool + b.getInt(pool + 20) + b.getInt(pool + u16(b, pool + 2) + i * 4);
        if (utf8) {
            if ((b.get(o) & 0x80) != 0) o += 2; else o++;
            int len = b.get(o++) & 0xff;
            if ((len & 0x80) != 0) len = (len & 0x7f) << 8 | b.get(o++) & 0xff;
            byte[] s = new byte[len];
            for (int k = 0; k < len; k++) s[k] = b.get(o + k);
            return new String(s, StandardCharsets.UTF_8);
        }
        int len = u16(b, o); o += 2;
        if ((len & 0x8000) != 0) { len = (len & 0x7fff) << 16 | u16(b, o); o += 2; }
        char[] c = new char[len];
        for (int k = 0; k < len; k++) c[k] = b.getChar(o + k * 2);
        return new String(c);
    }

    // ---- writing

    static byte[] config(boolean night, int density) {
        byte[] c = new byte[CONFIG];
        c[0] = CONFIG;
        c[14] = (byte) density; c[15] = (byte) (density >> 8);
        if (night) c[29] = 0x20;
        if (density > 0) c[24] = 4;
        return c;
    }

    // the resources of an overlay, by type and name; strings go to the global pool
    static final class Builder {
        final Map<String, Map<String, List<Variant>>> types = new TreeMap<>();
        final List<String> strings = new ArrayList<>();

        void add(String type, String name, byte[] config, int valueType, int data) {
            Map<String, List<Variant>> t = types.get(type);
            if (t == null) types.put(type, t = new TreeMap<>());
            List<Variant> l = t.get(name);
            if (l == null) t.put(name, l = new ArrayList<>());
            l.add(new Variant(config, new Value(valueType, data)));
        }

        void add(String type, String name, byte[] config, String value) {
            int i = strings.indexOf(value);
            if (i < 0) { i = strings.size(); strings.add(value); }
            add(type, name, config, STRING, i);
        }

        byte[] build(String pkg) {
            List<String> typeNames = new ArrayList<>(types.keySet()), keys = new ArrayList<>();
            for (Map<String, List<Variant>> t : types.values()) keys.addAll(t.keySet());
            byte[] typePool = pool(typeNames), keyPool = pool(keys);
            Out body = new Out();
            int typeId = 0, key = 0;
            for (Map<String, List<Variant>> t : types.values()) {
                typeId++;
                List<List<Variant>> entries = new ArrayList<>(t.values());
                // which kinds of configuration each entry varies by
                body.u16(0x202).u16(16).i32(16 + 4 * entries.size()).i8(typeId).i8(0).u16(0).i32(entries.size());
                for (List<Variant> e : entries) {
                    int mask = 0;
                    for (Variant v : e) {
                        if ((v.config[29] & 0x30) != 0) mask |= 0x1000;  // UI mode
                        if (v.config[24] != 0) mask |= 0x0400;           // version
                        if (v.config[14] != 0 || v.config[15] != 0) mask |= 0x0100; // density
                        for (int i = 4; i < CONFIG; i++) if (v.config[i] != 0 && i != 29 && i != 24 && i != 14 && i != 15) mask |= 0xffff;
                    }
                    body.i32(mask);
                }
                Map<String, byte[]> configs = new LinkedHashMap<>();
                for (List<Variant> e : entries) for (Variant v : e) configs.put(new String(v.config, StandardCharsets.ISO_8859_1), v.config);
                for (byte[] c : configs.values()) {
                    Out offs = new Out(), vals = new Out();
                    for (int i = 0; i < entries.size(); i++) {
                        Value v = null;
                        for (Variant x : entries.get(i)) if (java.util.Arrays.equals(x.config, c)) v = x.value;
                        if (v == null) { offs.i32(-1); continue; }
                        offs.i32(vals.size());
                        vals.u16(8).u16(0).i32(key + i).u16(8).i8(0).i8(v.type).i32(v.data);
                    }
                    int start = 20 + CONFIG + offs.size();
                    body.u16(0x201).u16(20 + CONFIG).i32(start + vals.size()).i8(typeId).i8(0).u16(0).i32(entries.size()).i32(start)
                            .raw(c).raw(offs.bytes()).raw(vals.bytes());
                }
                key += entries.size();
            }
            int size = 288 + typePool.length + keyPool.length + body.size();
            Out p = new Out().u16(0x200).u16(288).i32(size).i32(0x7f);
            for (int i = 0; i < 128; i++) p.u16(i < pkg.length() ? pkg.charAt(i) : 0);
            p.i32(288).i32(typeNames.size()).i32(288 + typePool.length).i32(keys.size()).i32(0).raw(typePool).raw(keyPool).raw(body.bytes());
            byte[] global = pool(strings.isEmpty() ? java.util.Collections.singletonList(pkg) : strings);
            return new Out().u16(2).u16(12).i32(12 + global.length + p.size()).i32(1).raw(global).raw(p.bytes()).bytes();
        }
    }

    // a UTF-8 string pool
    static byte[] pool(List<String> l) {
        Out offs = new Out(), data = new Out();
        for (String s : l) {
            offs.i32(data.size());
            byte[] u = s.getBytes(StandardCharsets.UTF_8);
            len(data, s.length());
            len(data, u.length);
            data.raw(u).i8(0);
        }
        while (data.size() % 4 != 0) data.i8(0);
        int start = 28 + offs.size();
        return new Out().u16(1).u16(28).i32(start + data.size()).i32(l.size()).i32(0).i32(0x100).i32(start).i32(0)
                .raw(offs.bytes()).raw(data.bytes()).bytes();
    }

    private static void len(Out o, int n) { if (n > 0x7f) o.i8(0x80 | n >> 8); o.i8(n & 0xff); }

    // the binary AndroidManifest.xml of an overlay for the given app
    static byte[] manifest(String target) {
        // attribute names first, in the order of their resource ids below
        String[] s = {"minSdkVersion", "targetSdkVersion", "hasCode", "priority", "targetPackage", "android",
                "http://schemas.android.com/apk/res/android", "package", "manifest", "uses-sdk", "application", "overlay", target + "overLayZTE", target};
        byte[] pool = pool(java.util.Arrays.asList(s));
        Out x = new Out().u16(0x180).u16(8).i32(8 + 20).i32(0x0101020c).i32(0x01010270).i32(0x0101000c).i32(0x0101001c).i32(0x01010021);
        ns(x, 0x100);
        start(x, 8, new int[][]{{-1, 7, 12, STRING, 12}});
        start(x, 9, new int[][]{{6, 0, -1, 0x10, 21}, {6, 1, -1, 0x10, 30}});
        end(x, 9);
        start(x, 10, new int[][]{{6, 2, -1, 0x12, 0}});
        end(x, 10);
        start(x, 11, new int[][]{{6, 3, -1, 0x10, 1}, {6, 4, 13, STRING, 13}});
        end(x, 11);
        end(x, 8);
        ns(x, 0x101);
        return new Out().u16(3).u16(8).i32(8 + pool.length + x.size()).raw(pool).raw(x.bytes()).bytes();
    }

    private static void ns(Out x, int type) { x.u16(type).u16(16).i32(24).i32(1).i32(-1).i32(5).i32(6); }

    private static void start(Out x, int name, int[][] attrs) {
        x.u16(0x102).u16(16).i32(36 + 20 * attrs.length).i32(1).i32(-1).i32(-1).i32(name).u16(20).u16(20).u16(attrs.length).u16(0).u16(0).u16(0);
        for (int[] a : attrs) x.i32(a[0]).i32(a[1]).i32(a[2]).u16(8).i8(0).i8(a[3]).i32(a[4]);
    }

    private static void end(Out x, int name) { x.u16(0x103).u16(16).i32(24).i32(1).i32(-1).i32(-1).i32(name); }

    // little-endian output
    static final class Out {
        private final ByteArrayOutputStream o = new ByteArrayOutputStream();
        Out i8(int v) { o.write(v); return this; }
        Out u16(int v) { o.write(v); o.write(v >> 8); return this; }
        Out i32(int v) { return u16(v).u16(v >>> 16); }
        Out raw(byte[] b) { o.write(b, 0, b.length); return this; }
        int size() { return o.size(); }
        byte[] bytes() { return o.toByteArray(); }
    }
}
