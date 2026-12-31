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

// Reads the colours and drawable files of an apk's resources.arsc and writes the small tables of theme overlays (no Android classes here,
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
        int[][] bag; // of a style: attribute, type and data of each item, ordered by attribute
        int parent;
        Variant(byte[] config, Value value) { this.config = config; this.value = value; }
        boolean night() { return config.length > 29 && (config[29] & 0x30) == 0x20; }
    }

    // a drawable or colour list kept as a file inside the apk
    static final class FileRes {
        final String type, name, path;
        final byte[] config;
        FileRes(String type, String name, byte[] config, String path) { this.type = type; this.name = name; this.config = config; this.path = path; }
    }

    static final class Table {
        String pkg = "", apk = "";
        final List<FileRes> files = new ArrayList<>();
        final Map<String, List<Variant>> colors = new TreeMap<>();
        final java.util.Set<String> drawables = new java.util.HashSet<>(); // names of all of them, files or not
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
        Table t = parse(ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN));
        t.apk = apk;
        return t;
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
        int color = 0, drawable = 0, global = u16(b, 2);
        for (int i = 0; i < types; i++) {
            String n1 = string(b, typePool, i);
            if (n1.equals("color")) color = i + 1; else if (n1.equals("drawable")) drawable = i + 1;
        }
        for (int o = p + u16(b, p + 2); o + 8 <= p + size; o += b.getInt(o + 4)) {
            if (b.getInt(o + 4) < 8) break;
            int type = b.get(o + 8) & 0xff;
            if (u16(b, o) != 0x201 || type == 0 || type != color && type != drawable) continue;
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
                if (type == drawable) t.drawables.add(key);
                if (v.type == STRING) t.files.add(new FileRes(type == color ? "color" : "drawable", key, config, string(b, global, v.data)));
                if (type != color) continue;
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

        int string(String s) {
            int i = strings.indexOf(s);
            if (i < 0) { i = strings.size(); strings.add(s); }
            return i;
        }

        void bag(String type, String name, byte[] config, int parent, int[][] items) {
            add(type, name, config, 0, 0);
            List<Variant> l = types.get(type).get(name);
            Variant v = l.get(l.size() - 1);
            v.bag = items;
            v.parent = parent;
        }

        boolean has(String type, String name) { Map<String, List<Variant>> t = types.get(type); return t != null && t.containsKey(name); }

        void remove(String type, String name) {
            Map<String, List<Variant>> t = types.get(type);
            if (t == null) return;
            t.remove(name);
            if (t.isEmpty()) types.remove(type);
        }

        void add(String type, String name, byte[] config, String value) {
            int i = strings.indexOf(value);
            if (i < 0) { i = strings.size(); strings.add(value); }
            add(type, name, config, STRING, i);
        }

        // the id a resource gets in build(); final once nothing more is added
        int id(String type, String name) {
            int t = 1;
            for (Map.Entry<String, Map<String, List<Variant>>> e : types.entrySet()) {
                if (e.getKey().equals(type)) return 0x7f000000 | t << 16 | new ArrayList<>(e.getValue().keySet()).indexOf(name);
                t++;
            }
            throw new IllegalStateException(name);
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
                        Variant v = null;
                        for (Variant x : entries.get(i)) if (java.util.Arrays.equals(x.config, c)) v = x;
                        if (v == null) { offs.i32(-1); continue; }
                        offs.i32(vals.size());
                        if (v.bag == null) { vals.u16(8).u16(0).i32(key + i).u16(8).i8(0).i8(v.value.type).i32(v.value.data); continue; }
                        vals.u16(16).u16(1).i32(key + i).i32(v.parent).i32(v.bag.length);
                        for (int[] m : v.bag) vals.i32(m[0]).u16(8).i8(0).i8(m[1]).i32(m[2]);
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

    // attributes of a vector drawable, by resource id: Android looks them up in this order
    private static final String[] VEC = {"height", "width", "viewportWidth", "viewportHeight", "fillColor", "pathData", "strokeColor", "strokeWidth", "strokeLineCap", "strokeLineJoin", "strokeAlpha", "fillAlpha"};
    private static final int[] VEC_ID = {0x01010155, 0x01010159, 0x01010402, 0x01010403, 0x01010404, 0x01010405, 0x01010406, 0x01010407, 0x0101040b, 0x0101040c, 0x010104cb, 0x010104cc};

    // one path of a vector: filled when stroke is 0, otherwise a line of that width with round ends
    static final class Line {
        final String d;
        final float stroke, alpha;
        final int color; // 0: the one of the whole drawing
        Line(String d, float stroke, float alpha) { this.d = d; this.stroke = stroke; this.alpha = alpha; color = 0; }
        Line(String d, int color) { this.d = d; this.color = color; stroke = 0; alpha = 1; }
    }

    // a compiled vector drawable; width and height are both its size in dp and its coordinate field
    static byte[] vector(int color, float w, float h, List<Line> lines) {
        List<String> s = new ArrayList<>(java.util.Arrays.asList(VEC));
        int n = s.size();
        s.addAll(java.util.Arrays.asList("android", "http://schemas.android.com/apk/res/android", "vector", "path"));
        for (Line l : lines) if (!s.contains(l.d)) s.add(l.d);
        byte[] pool = pool(s);
        Out x = new Out().u16(0x180).u16(8).i32(8 + 4 * n);
        for (int i : VEC_ID) x.i32(i);
        ns(x, 0x100, n);
        start(x, n + 2, new int[][]{{n + 1, 0, -1, 5, dp(h)}, {n + 1, 1, -1, 5, dp(w)}, {n + 1, 2, -1, 4, Float.floatToIntBits(w)}, {n + 1, 3, -1, 4, Float.floatToIntBits(h)}});
        for (Line l : lines) {
            int d = s.indexOf(l.d), a = Float.floatToIntBits(l.alpha);
            start(x, n + 3, l.stroke == 0 ? new int[][]{{n + 1, 4, -1, ARGB8, l.color != 0 ? l.color : color}, {n + 1, 5, d, STRING, d}, {n + 1, 11, -1, 4, a}}
                    : new int[][]{{n + 1, 5, d, STRING, d}, {n + 1, 6, -1, ARGB8, color}, {n + 1, 7, -1, 4, Float.floatToIntBits(l.stroke)}, {n + 1, 8, -1, 0x10, 1}, {n + 1, 9, -1, 0x10, 1}, {n + 1, 10, -1, 4, a}});
            end(x, n + 3);
        }
        end(x, n + 2);
        ns(x, 0x101, n);
        return new Out().u16(3).u16(8).i32(8 + pool.length + x.size()).raw(pool).raw(x.bytes()).bytes();
    }

    static int dp(float v) { return Math.round(v * 128) << 8 | 0x10 | 1; } // fixed point 16.7, unit dp
    static int sp(float v) { return Math.round(v * 128) << 8 | 0x10 | 2; }

    // an element of a compiled xml; attributes by name, resource id, type and value
    static final class Node {
        final String name;
        final TreeMap<Integer, int[]> attrs = new TreeMap<>(); // Android wants them ordered by id
        final Map<Integer, String> names = new TreeMap<>();
        final List<Node> in = new ArrayList<>();
        Node(String name) { this.name = name; }
        Node set(String n, int id, int type, int data) { attrs.put(id, new int[]{type, data}); names.put(id, n); return this; }
        final Map<Integer, String> texts = new TreeMap<>();
        Node set(String n, int id, String text) { attrs.put(id, new int[]{STRING, 0}); names.put(id, n); texts.put(id, text); return this; }
        Node add(Node n) { in.add(n); return this; }
        private void texts(List<String> l) { for (String t : texts.values()) if (!l.contains(t)) l.add(t); for (Node n : in) n.texts(l); }
        private void collect(Map<Integer, String> a, List<String> tags) { a.putAll(names); if (!tags.contains(name)) tags.add(name); for (Node n : in) n.collect(a, tags); }
        private void write(Out x, List<Integer> ids, List<String> tags, List<String> texts) {
            int[][] l = new int[attrs.size()][];
            int i = 0, tag = ids.size() + 2 + tags.indexOf(name);
            for (Map.Entry<Integer, int[]> e : attrs.entrySet()) if (this.texts.containsKey(e.getKey())) {
                int t = ids.size() + 2 + tags.size() + texts.indexOf(this.texts.get(e.getKey()));
                l[i++] = new int[]{ids.size() + 1, ids.indexOf(e.getKey()), t, STRING, t};
            } else l[i++] = new int[]{ids.size() + 1, ids.indexOf(e.getKey()), -1, e.getValue()[0], e.getValue()[1]};
            start(x, tag, l);
            for (Node n : in) n.write(x, ids, tags, texts);
            end(x, tag);
        }
    }

    static byte[] xml(Node root) {
        Map<Integer, String> a = new TreeMap<>();
        List<String> tags = new ArrayList<>();
        root.collect(a, tags);
        List<Integer> ids = new ArrayList<>(a.keySet());
        List<String> s = new ArrayList<>(a.values());
        s.add("android");
        s.add("http://schemas.android.com/apk/res/android");
        s.addAll(tags);
        List<String> texts = new ArrayList<>();
        root.texts(texts);
        s.addAll(texts);
        byte[] pool = pool(s);
        Out x = new Out().u16(0x180).u16(8).i32(8 + 4 * ids.size());
        for (int i : ids) x.i32(i);
        ns(x, 0x100, ids.size());
        root.write(x, ids, tags, texts);
        ns(x, 0x101, ids.size());
        return new Out().u16(3).u16(8).i32(8 + pool.length + x.size()).raw(pool).raw(x.bytes()).bytes();
    }

    // <bitmap src tintMode="multiply">: the apps tint their icons white; multiplied by white a picture keeps its colours
    // src: a resource of the overlay itself
    static byte[] bitmap(int src) {
        byte[] pool = pool(java.util.Arrays.asList("src", "tintMode", "android", "http://schemas.android.com/apk/res/android", "bitmap"));
        Out x = new Out().u16(0x180).u16(8).i32(16).i32(0x01010119).i32(0x010103fb);
        ns(x, 0x100, 2);
        start(x, 4, new int[][]{{3, 0, -1, REF, src}, {3, 1, -1, 0x10, 14}});
        end(x, 4);
        ns(x, 0x101, 2);
        return new Out().u16(3).u16(8).i32(8 + pool.length + x.size()).raw(pool).raw(x.bytes()).bytes();
    }

    // the same several times over: SystemUI draws the charge behind the percentage with alpha 68, and three such layers give 155
    static byte[] layers(int src, int count) {
        byte[] pool = pool(java.util.Arrays.asList("src", "tintMode", "android", "http://schemas.android.com/apk/res/android", "bitmap", "layer-list", "item"));
        Out x = new Out().u16(0x180).u16(8).i32(16).i32(0x01010119).i32(0x010103fb);
        ns(x, 0x100, 2);
        start(x, 5, new int[0][]);
        for (int i = 0; i < count; i++) {
            start(x, 6, new int[0][]);
            start(x, 4, new int[][]{{3, 0, -1, REF, src}, {3, 1, -1, 0x10, 14}});
            end(x, 4);
            end(x, 6);
        }
        end(x, 5);
        ns(x, 0x101, 2);
        return new Out().u16(3).u16(8).i32(8 + pool.length + x.size()).raw(pool).raw(x.bytes()).bytes();
    }

    interface Tint { int to(int color); } // the same colour when it is to stay

    // changes the literal colours of a compiled xml in place; null when there is nothing to change or when the file cannot be
    // moved into an overlay: there the system turns every reference 0x7f… into one to the overlay itself, and the app crashes
    static byte[] recolour(byte[] in, Tint tint) {
        if (in.length < 8 || in[0] != 3 || in[1] != 0) return null;
        byte[] out = in.clone();
        ByteBuffer b = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN);
        boolean changed = false;
        for (int o = 8; o + 8 <= out.length; ) {
            int type = u16(b, o), size = b.getInt(o + 4);
            if (size < 8) return null;
            if (type == 0x180) { for (int i = o + 8; i + 4 <= o + size; i += 4) if (b.getInt(i) >>> 24 == 0x7f) return null; }
            else if (type == 0x102) {
                int base = o + 16 + u16(b, o + 24), step = u16(b, o + 26), n = u16(b, o + 28);
                for (int i = 0; i < n; i++) {
                    int a = base + i * step, t = out[a + 15] & 0xff, v = b.getInt(a + 16);
                    if (t == 1 || t == 2) { if (v >>> 24 == 0x7f) return null; }
                    else if (t >= ARGB8 && t <= RGB4) {
                        int c = t == RGB8 || t == RGB4 ? v | 0xff000000 : v, k = tint.to(c);
                        if (k != c) { b.putInt(a + 16, k); out[a + 15] = ARGB8; changed = true; }
                    }
                }
            }
            o += size;
        }
        return changed ? out : null;
    }

    // the binary AndroidManifest.xml of an overlay for the given app
    static byte[] manifest(String target) {
        // attribute names first, in the order of their resource ids below
        String[] s = {"minSdkVersion", "targetSdkVersion", "hasCode", "priority", "targetPackage", "android",
                "http://schemas.android.com/apk/res/android", "package", "manifest", "uses-sdk", "application", "overlay", target + "overLayZTE", target};
        byte[] pool = pool(java.util.Arrays.asList(s));
        Out x = new Out().u16(0x180).u16(8).i32(8 + 20).i32(0x0101020c).i32(0x01010270).i32(0x0101000c).i32(0x0101001c).i32(0x01010021);
        ns(x, 0x100, 5);
        start(x, 8, new int[][]{{-1, 7, 12, STRING, 12}});
        start(x, 9, new int[][]{{6, 0, -1, 0x10, 21}, {6, 1, -1, 0x10, 30}});
        end(x, 9);
        start(x, 10, new int[][]{{6, 2, -1, 0x12, 0}});
        end(x, 10);
        start(x, 11, new int[][]{{6, 3, -1, 0x10, 1}, {6, 4, 13, STRING, 13}});
        end(x, 11);
        end(x, 8);
        ns(x, 0x101, 5);
        return new Out().u16(3).u16(8).i32(8 + pool.length + x.size()).raw(pool).raw(x.bytes()).bytes();
    }

    private static void ns(Out x, int type, int prefix) { x.u16(type).u16(16).i32(24).i32(1).i32(-1).i32(prefix).i32(prefix + 1); }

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
