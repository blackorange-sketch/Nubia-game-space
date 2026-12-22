package io.github.blackorange.themes;

import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;

import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserFactory;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

// App icons of a theme: icons_cur.zip with icon/<package_with_underscores>.png. The system unpacks it when the theme is applied
// and shows these pictures instead of the apps' own icons.
final class Icons {
    static final int SIZE = 204; // what the system scales theme icons to
    static final String PATH = "overlays/com.zte.mifavor.launcher.resource/raw/icons_cur.zip";
    static final String[] STYLES = {"", "shape", "accent", "dark", "light", "pack", "import"};

    static final class App {
        final String pkg, label;
        final ActivityInfo info;
        App(String pkg, String label, ActivityInfo info) { this.pkg = pkg; this.label = label; this.info = info; }
    }

    static final class Style {
        String kind = "", pack = "", shape = "squircle", rest = ""; // rest: style of apps the pack or the imported theme lacks
        int accent;
        File imported; // icons taken from another phone's theme
        boolean same(Style o) { return o != null && kind.equals(o.kind) && pack.equals(o.pack) && rest.equals(o.rest) && shape.equals(o.shape) && accent == o.accent; }
    }

    private final PackageManager pm;
    private String packName;                 // the icon pack read last
    private Map<String, String> packMap;
    private Resources packRes;

    Icons(PackageManager pm) { this.pm = pm; }

    // one entry per package: the system keeps one theme icon for each
    List<App> apps() {
        Map<String, App> m = new TreeMap<>();
        for (ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)) {
            String p = r.activityInfo.packageName;
            if (m.containsKey(p)) continue;
            ActivityInfo a = r.activityInfo;
            Intent main = pm.getLaunchIntentForPackage(p);
            if (main != null && main.getComponent() != null) try { a = pm.getActivityInfo(main.getComponent(), 0); } catch (Exception ignored) {}
            m.put(p, new App(p, String.valueOf(a.loadLabel(pm)), a));
        }
        List<App> l = new ArrayList<>(m.values());
        Collections.sort(l, (a, b) -> a.label.compareToIgnoreCase(b.label));
        return l;
    }

    // installed icon packs: package -> name
    Map<String, String> packs() {
        Map<String, String> m = new LinkedHashMap<>();
        for (String a : new String[]{"org.adw.launcher.THEMES", "com.gau.go.launcherex.theme", "com.novalauncher.THEME"})
            for (ResolveInfo r : pm.queryIntentActivities(new Intent(a), 0)) m.put(r.activityInfo.packageName, String.valueOf(r.activityInfo.applicationInfo.loadLabel(pm)));
        return m;
    }

    // own: pictures chosen by hand; keep: apps to leave alone
    byte[] zip(Style s, File own, Set<String> keep) throws Exception {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        int n = 0;
        try (ZipOutputStream z = new ZipOutputStream(o)) {
            z.putNextEntry(new ZipEntry("icon/"));
            z.closeEntry();
            for (App a : apps()) {
                Bitmap b = null;
                try { b = icon(a, s, own, keep); } catch (Throwable ignored) {} // an app with a broken icon keeps it
                if (b == null) continue;
                String name = a.pkg.replace('.', '_');
                byte[] png = png(b);
                put(z, "icon/" + name + ".png", png);
                n++;
            }
            // Contacts holds two apps; the phone keeps a separate picture for its dialer under this very name only
            for (ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage("com.android.contacts"), 0)) {
                if (!r.activityInfo.name.equals("com.android.contacts.activities.DialtactsActivity")) continue;
                Bitmap b = null;
                try { b = icon(new App(r.activityInfo.packageName, "", r.activityInfo), s, new File(own, "-"), keep); } catch (Throwable ignored) {}
                if (b != null) put(z, "icon/com_android_contacts-com_android_contacts_activities_DialtactsActivity.png", png(b));
            }
        }
        return n == 0 ? null : o.toByteArray();
    }

    // null: the app's own icon stays
    Bitmap icon(App a, Style s, File own, Set<String> keep) {
        if (keep.contains(a.pkg)) return null;
        File f = new File(own, a.pkg + ".png");
        if (f.exists()) {
            Bitmap b = BitmapFactory.decodeFile(f.getPath());
            if (b != null) return b;
        }
        if (s.kind.isEmpty()) return null;
        if (s.kind.equals("pack")) {
            Bitmap b = fromPack(a, s.pack);
            if (b != null) return b;
        }
        boolean ready = s.kind.equals("import") && s.imported != null;
        if (ready) {
            Bitmap b = BitmapFactory.decodeFile(new File(s.imported, a.pkg + ".png").getPath());
            if (b != null && !Pictures.blank(b)) return zoom(square(b), room(s.imported));
        }
        Drawable d = original(a);
        if (d == null) return null;
        if (ready && s.rest.isEmpty()) {
            Bitmap b = Importer.onPlate(s.imported, shaped(d, s.shape));
            if (b != null) return zoom(b, room(s.imported));
        }
        String kind = !s.kind.equals("pack") && !s.kind.equals("import") ? s.kind : s.rest.isEmpty() ? "shape" : s.rest;
        if (kind.equals("shape")) return shaped(d, s.shape);
        int plate, glyph;
        if (kind.equals("accent")) { plate = s.accent; glyph = Color.luminance(s.accent) > .5f ? 0xff16181c : 0xffffffff; }
        else if (kind.equals("dark")) { plate = 0xff17191d; glyph = Preview.mix(s.accent, 0xffffffff, Color.luminance(s.accent) < .12f ? .35f : .08f); }
        else { plate = 0xfff3f4f6; glyph = Preview.mix(s.accent, 0xff000000, Color.luminance(s.accent) > .5f ? .35f : .05f); }
        return glyph(d, s.shape, plate, glyph);
    }

    private String roomOf = "";
    private float room = 1;

    // Xiaomi's icons often have empty edges, this phone's fill their square, so beside them imported ones look small.
    // How much to enlarge all icons of the theme alike: by the usual size of its icons, so their proportions stay
    private synchronized float room(File dir) {
        String key = dir.getPath() + dir.lastModified();
        if (key.equals(roomOf)) return room;
        List<Float> l = new ArrayList<>();
        File[] all = dir.listFiles();
        if (all != null) for (int i = 0, step = Math.max(1, all.length / 40); i < all.length; i += step) {
            if (all[i].getName().startsWith("-") || !all[i].getName().endsWith(".png")) continue;
            Bitmap b = BitmapFactory.decodeFile(all[i].getPath());
            if (b == null) continue;
            int[] p = pixels(square(b));
            int a = SIZE, z = -1; // the widest reach from the middle, both ways
            for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) if (p[y * SIZE + x] >>> 24 > 100) { a = Math.min(a, Math.min(x, y)); z = Math.max(z, Math.max(x, y)); }
            if (z > a) l.add(Math.max(z + 1 - SIZE / 2f, SIZE / 2f - a) * 2 / SIZE);
        }
        Collections.sort(l);
        roomOf = key;
        return room = l.isEmpty() ? 1 : Math.max(1, Math.min(1.3f, .99f / l.get(l.size() / 2)));
    }

    private static Bitmap zoom(Bitmap in, float k) {
        if (k < 1.02f) return in;
        Bitmap b = blank();
        float m = SIZE * (1 - k) / 2;
        new Canvas(b).drawBitmap(in, new Rect(0, 0, SIZE, SIZE), new RectF(m, m, SIZE - m, SIZE - m), new Paint(Paint.FILTER_BITMAP_FLAG));
        return b;
    }

    // straight from the apk: the usual call would give the icon of the theme applied now
    private Drawable original(App a) {
        int id = a.info.icon != 0 ? a.info.icon : a.info.applicationInfo.icon;
        try { if (id != 0) return pm.getResourcesForApplication(a.info.applicationInfo).getDrawableForDensity(id, 640, null); } catch (Throwable ignored) {}
        return null;
    }

    private static Bitmap blank() { return Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888); }

    // an adaptive layer is half as big again as the visible part
    private static void layer(Canvas c, Drawable d, float box) {
        if (d == null) return;
        int full = Math.round(box * 1.5f), at = (SIZE - full) / 2;
        d.setBounds(at, at, at + full, at + full);
        d.draw(c);
    }

    private static Bitmap plain(Drawable d, float box) {
        Bitmap b = blank();
        int s = Math.round(box), at = (SIZE - s) / 2;
        d.setBounds(at, at, at + s, at + s);
        d.draw(new Canvas(b));
        return b;
    }

    private static int[] pixels(Bitmap b) { int[] p = new int[SIZE * SIZE]; b.getPixels(p, 0, SIZE, 0, 0, SIZE, SIZE); return p; }

    private static float cover(int[] p) { int n = 0; for (int x : p) if (x >>> 24 > 200) n++; return n / (float) p.length; }

    // the full-colour icon in the theme's shape
    private static Bitmap shaped(Drawable d, String shape) {
        Bitmap in = blank();
        Canvas c = new Canvas(in);
        if (d instanceof AdaptiveIconDrawable) {
            layer(c, ((AdaptiveIconDrawable) d).getBackground(), SIZE);
            layer(c, ((AdaptiveIconDrawable) d).getForeground(), SIZE);
        } else {
            Bitmap b = plain(d, SIZE);
            int[] p = pixels(b);
            c.drawColor(plate(p));
            float k = cover(p) > .72f ? 1.04f : .74f; // a picture that has a plate of its own fills the shape
            Rect r = new Rect(Math.round(SIZE * (1 - k) / 2), Math.round(SIZE * (1 - k) / 2), Math.round(SIZE * (1 + k) / 2), Math.round(SIZE * (1 + k) / 2));
            c.drawBitmap(b, null, r, new Paint(Paint.FILTER_BITMAP_FLAG));
        }
        return clip(in, shape);
    }

    // what to put under an icon that is not adaptive: its own edge colour when it has a plate, white otherwise
    private static int plate(int[] p) {
        if (cover(p) <= .72f) return 0xfff3f4f6;
        Map<Integer, Integer> n = new HashMap<>();
        int best = 0xfff3f4f6, top = 0;
        for (int i = 0; i < SIZE; i++) for (int at : new int[]{SIZE * (SIZE / 14) + i, SIZE * (SIZE - SIZE / 14) + i, SIZE * i + SIZE / 14, SIZE * i + SIZE - SIZE / 14}) {
            if (p[at] >>> 24 < 250) continue;
            int k = p[at] & 0xf8f8f8, v = (n.containsKey(k) ? n.get(k) : 0) + 1;
            n.put(k, v);
            if (v > top) { top = v; best = p[at]; }
        }
        return best;
    }

    private static Bitmap clip(Bitmap in, String shape) {
        Bitmap out = blank();
        Canvas c = new Canvas(out);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        c.drawPath(Shapes.path(shape, 0, 0, SIZE), p);
        p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_IN));
        c.drawBitmap(in, 0, 0, p);
        return out;
    }

    // a one-colour sign on a plate: the app's own monochrome layer, or a sign made from its picture
    private static Bitmap glyph(Drawable d, String shape, int plate, int color) {
        Bitmap sign = blank();
        int[] p;
        Drawable mono = null;
        AdaptiveIconDrawable ad = d instanceof AdaptiveIconDrawable ? (AdaptiveIconDrawable) d : null;
        if (ad != null && Build.VERSION.SDK_INT >= 33) mono = ad.getMonochrome();
        if (mono != null) {
            layer(new Canvas(sign), mono, SIZE);
            p = pixels(sign);
            if (cover(p) > .9f) mono = null; // a filled square instead of a sign
            else for (int i = 0; i < p.length; i++) p[i] = p[i] & 0xff000000 | color & 0xffffff;
        } else p = null;
        if (mono == null) {
            Bitmap fg = blank();
            if (ad != null) layer(new Canvas(fg), ad.getForeground(), SIZE); else fg = plain(d, SIZE);
            p = pixels(fg);
            boolean full = cover(p) > .5f;
            int back = full ? plateOf(p) : 0, main = main(p, full, back);
            for (int i = 0; i < p.length; i++) {
                int x = p[i];
                float a = (x >>> 24) / 255f;
                if (full) a *= step(.10f, .34f, dist(x, back));                 // everything that differs from the plate
                a *= 1 - .6f * step(.15f, .8f, dist(x, main));                  // details stay visible as a lighter tone
                p[i] = Math.round(255 * a) << 24 | color & 0xffffff;
            }
        }
        sign.setPixels(p, 0, SIZE, 0, 0, SIZE, SIZE);
        Bitmap in = blank();
        Canvas c = new Canvas(in);
        c.drawColor(plate);
        // bring every sign to the same size
        int l = SIZE, t = SIZE, r = -1, b = -1;
        for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) if (p[y * SIZE + x] >>> 24 > 60) { l = Math.min(l, x); r = Math.max(r, x); t = Math.min(t, y); b = Math.max(b, y); }
        if (r < l) return null;
        float w = r - l + 1, h = b - t + 1, k = Math.min(SIZE * .56f / Math.max(w, h), 2.2f);
        RectF to = new RectF(SIZE / 2f - w * k / 2, SIZE / 2f - h * k / 2, SIZE / 2f + w * k / 2, SIZE / 2f + h * k / 2);
        c.drawBitmap(sign, new Rect(l, t, r + 1, b + 1), to, new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG));
        return clip(in, shape);
    }

    private static float step(float a, float b, float x) { float t = Math.max(0, Math.min(1, (x - a) / (b - a))); return t * t * (3 - 2 * t); }

    static float dist(int a, int b) {
        int r = (a >> 16 & 255) - (b >> 16 & 255), g = (a >> 8 & 255) - (b >> 8 & 255), k = (a & 255) - (b & 255);
        return (float) Math.sqrt(.3 * r * r + .5 * g * g + .2 * k * k) / 255f;
    }

    // the colour found most often on the rim of the opaque part
    private static int plateOf(int[] p) {
        Map<Integer, Integer> n = new HashMap<>();
        for (int i = 6; i < SIZE - 6; i += 2) {
            int[] at = new int[4];
            int a = 0, b = SIZE - 1;
            while (a < SIZE / 2 && p[i * SIZE + a] >>> 24 < 250) a++;
            while (b > SIZE / 2 && p[i * SIZE + b] >>> 24 < 250) b--;
            at[0] = p[i * SIZE + Math.min(a + 5, SIZE - 1)]; at[1] = p[i * SIZE + Math.max(b - 5, 0)];
            a = 0; b = SIZE - 1;
            while (a < SIZE / 2 && p[a * SIZE + i] >>> 24 < 250) a++;
            while (b > SIZE / 2 && p[b * SIZE + i] >>> 24 < 250) b--;
            at[2] = p[Math.min(a + 5, SIZE - 1) * SIZE + i]; at[3] = p[Math.max(b - 5, 0) * SIZE + i];
            for (int x : at) if (x >>> 24 > 200) count(n, x);
        }
        return top(n);
    }

    private static int main(int[] p, boolean full, int back) {
        Map<Integer, Integer> n = new HashMap<>();
        for (int i = 0; i < p.length; i += 3) if (p[i] >>> 24 > 200 && (!full || dist(p[i], back) > .25f)) count(n, p[i]);
        return top(n);
    }

    private static void count(Map<Integer, Integer> n, int c) { int k = c & 0xf0f0f0; Integer v = n.get(k); n.put(k, v == null ? 1 : v + 1); }
    private static int top(Map<Integer, Integer> n) {
        int best = 0xffffff, t = 0;
        for (Map.Entry<Integer, Integer> e : n.entrySet()) if (e.getValue() > t) { t = e.getValue(); best = e.getKey() | 0x080808; }
        return 0xff000000 | best;
    }

    // ---- icon packs (the common "appfilter" format)

    private Bitmap fromPack(App a, String pack) {
        try {
            if (!pack.equals(packName)) readPack(pack);
            String n = packMap.get(a.pkg + "/" + a.info.name);
            if (n == null && a.info.targetActivity != null) n = packMap.get(a.pkg + "/" + a.info.targetActivity);
            if (n == null) n = packMap.get(a.pkg);
            if (n == null) return null;
            int id = packRes.getIdentifier(n, "drawable", pack);
            if (id == 0) id = packRes.getIdentifier(n, "mipmap", pack);
            if (id == 0) return null;
            Drawable d = packRes.getDrawableForDensity(id, 640, null);
            return d == null ? null : plain(d, SIZE);
        } catch (Throwable e) { return null; }
    }

    private void readPack(String pack) throws Exception {
        Map<String, String> m = new HashMap<>();
        packRes = pm.getResourcesForApplication(pack);
        int id = packRes.getIdentifier("appfilter", "xml", pack);
        XmlPullParser x;
        if (id != 0) x = packRes.getXml(id);
        else {
            x = XmlPullParserFactory.newInstance().newPullParser();
            x.setInput(packRes.getAssets().open("appfilter.xml"), null);
        }
        for (int e = x.getEventType(); e != XmlPullParser.END_DOCUMENT; e = x.next()) {
            if (e != XmlPullParser.START_TAG || !"item".equals(x.getName())) continue;
            String c = x.getAttributeValue(null, "component"), d = x.getAttributeValue(null, "drawable");
            if (c == null || d == null || !c.startsWith("ComponentInfo{") || !c.endsWith("}")) continue;
            ComponentName n = ComponentName.unflattenFromString(c.substring(14, c.length() - 1));
            if (n == null) continue;
            m.put(n.getPackageName() + "/" + n.getClassName(), d);
            if (!m.containsKey(n.getPackageName())) m.put(n.getPackageName(), d);
        }
        packMap = m;
        packName = pack;
    }

    // ---- pictures inside system apps

    // the blue of a small png in the theme's accent; a stretchable picture keeps its marks
    static byte[] recolour(byte[] in, Arsc.Tint t) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inScaled = false;
        o.inPreferredConfig = Bitmap.Config.ARGB_8888;
        Bitmap b = BitmapFactory.decodeByteArray(in, 0, in.length, o);
        if (b == null) return null;
        int w = b.getWidth(), h = b.getHeight(), n = 0, all = 0;
        int[] p = new int[w * h];
        b.getPixels(p, 0, w, 0, 0, w, h);
        for (int i = 0; i < p.length; i++) {
            if (p[i] >>> 24 > 24) all++;
            int k = t.to(p[i]);
            if (k != p[i]) { p[i] = k; n++; }
        }
        b.recycle();
        if (n == 0 || n < all * .15f) return null;
        Bitmap r = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        r.setPixels(p, 0, w, 0, 0, w, h);
        byte[] png = png(r);
        r.recycle();
        return marks(in, png);
    }

    // a switch part drawn anew in the size of the original
    static byte[] toggle(String key, String name, byte[] in) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(in, 0, in.length, o);
        return o.outWidth < 8 || o.outHeight < 8 ? null : marks(in, Switches.png(key, name, o.outWidth, o.outHeight));
    }

    // puts the stretch marks of one compiled png into another of the same size
    private static byte[] marks(byte[] in, byte[] png) {
        ByteArrayOutputStream marks = new ByteArrayOutputStream();
        for (int at = 8; at + 12 <= in.length; ) {
            int len = (in[at] & 255) << 24 | (in[at + 1] & 255) << 16 | (in[at + 2] & 255) << 8 | in[at + 3] & 255;
            if (len < 0 || at + 12 + len > in.length) break;
            if (in[at + 4] == 'n' && in[at + 5] == 'p') marks.write(in, at, 12 + len); // npTc, npOl, npLb
            at += 12 + len;
        }
        if (marks.size() == 0) return png;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(png, 0, 33); // signature and IHDR
        out.write(marks.toByteArray(), 0, marks.size());
        out.write(png, 33, png.length - 33);
        return out.toByteArray();
    }

    static byte[] png(Bitmap b) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        b.compress(Bitmap.CompressFormat.PNG, 100, o);
        return o.toByteArray();
    }

    // a chosen picture as an icon: cut to a square, transparent corners stay
    static Bitmap square(Bitmap in) {
        Bitmap b = blank();
        int s = Math.min(in.getWidth(), in.getHeight()), x = (in.getWidth() - s) / 2, y = (in.getHeight() - s) / 2;
        new Canvas(b).drawBitmap(in, new Rect(x, y, x + s, y + s), new Rect(0, 0, SIZE, SIZE), new Paint(Paint.FILTER_BITMAP_FLAG));
        return b;
    }

    static Bitmap shape(Bitmap in, String shape) { return clip(in, shape); }

    private static void put(ZipOutputStream z, String name, byte[] b) throws java.io.IOException {
        z.putNextEntry(new ZipEntry(name));
        z.write(b);
        z.closeEntry();
    }

    // M, L, C, Z with absolute numbers, as StatusIcons writes them
    static Path path(String d, float x, float y, float k) {
        Path p = new Path();
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("([MLCZ])([^MLCZ]*)").matcher(d);
        while (m.find()) {
            char c = m.group(1).charAt(0);
            if (c == 'Z') { p.close(); continue; }
            String[] s = m.group(2).split(",");
            float[] v = new float[s.length];
            for (int i = 0; i < v.length; i++) v[i] = (i % 2 == 0 ? x : y) + Float.parseFloat(s[i]) * k;
            if (c == 'M') p.moveTo(v[0], v[1]); else if (c == 'L') p.lineTo(v[0], v[1]); else p.cubicTo(v[0], v[1], v[2], v[3], v[4], v[5]);
        }
        return p;
    }

    static void draw(Canvas c, List<Arsc.Line> lines, float x, float y, float k, int color) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        for (Arsc.Line l : lines) {
            p.setColor(color);
            p.setAlpha(Math.round(255 * l.alpha));
            p.setStyle(l.stroke == 0 ? Paint.Style.FILL : Paint.Style.STROKE);
            p.setStrokeWidth(l.stroke * k);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
            c.drawPath(path(l.d, x, y, k), p);
        }
    }
}
