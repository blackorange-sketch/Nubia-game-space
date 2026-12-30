package io.github.blackorange.themes;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

// Gives the applied theme to the user's own launcher: colours in theme.json, pictures beside it. Read only, and only for the launchers
// named here: wallpapers may be private photos. See themekit.ThemeClient for the other side
public final class ShareProvider extends ContentProvider {
    static final String AUTHORITY = "io.github.blackorange.themes.share";
    private static final String[] FRIENDS = {"com.dynamicai.launcher"};
    private static final Object LOCK = new Object();

    static File dir(Context c) { return new File(c.getFilesDir(), "share"); }

    @Override public boolean onCreate() { return true; }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        String who = getCallingPackage(), n = uri.getLastPathSegment();
        boolean ok = getContext().getPackageName().equals(who);
        for (String f : FRIENDS) ok |= who != null && (who.equals(f) || who.startsWith(f + "."));
        if (!ok) throw new SecurityException("not for " + who);
        if (!"r".equals(mode) || n == null || !n.matches("[A-Za-z0-9_]+\\.?[a-z0-9]*")) throw new FileNotFoundException();
        synchronized (LOCK) { return ParcelFileDescriptor.open(new File(dir(getContext()), n), ParcelFileDescriptor.MODE_READ_ONLY); }
    }

    // Icons are not here: the phone itself gives the theme's ones to every launcher
    static void put(Context c, MainActivity.Design d, File parts, File home, File lock, File font, File clock) throws Exception {
        File to = new File(c.getFilesDir(), "share_new");
        MainActivity.delete(to);
        to.mkdirs();
        JSONArray l = new JSONArray();
        for (Object[] f : new Object[][]{{home, "home.jpg"}, {lock, "lock.jpg"}, {font, "font"}}) if (f[0] != null && ((File) f[0]).exists()) { MainActivity.copy((File) f[0], new File(to, (String) f[1])); l.put(f[1]); }
        File[] p = d.parts ? parts.listFiles() : null, s = clock == null ? null : clock.listFiles();
        if (p != null) for (File f : p) if (f.getName().startsWith("home_")) { MainActivity.copy(f, new File(to, f.getName())); l.put(f.getName()); }
        if (s != null && s.length > 0) {
            try (ZipOutputStream z = new ZipOutputStream(new FileOutputStream(new File(to, "clock.zip")))) {
                z.setLevel(1);
                for (File f : s) { z.putNextEntry(new ZipEntry(f.getName())); z.write(MainActivity.bytes(f)); z.closeEntry(); }
            }
            l.put("clock.zip");
        }
        JSONObject o = new JSONObject().put("format", 1).put("version", System.currentTimeMillis()).put("name", d.name).put("accent", d.accent).put("iconShape", Shapes.text(d.shape)).put("files", l);
        o.put("tile", Skin.has(d.skin, Skin.LEFT) ? d.skin[Skin.LEFT] : d.tiles != 0 ? d.tiles : d.accent);
        if (Skin.has(d.skin, Skin.SIGN)) o.put("tileSign", d.skin[Skin.SIGN]);
        if (d.noteTheme != null) o.put("cardDay", d.noteTheme[0]).put("cardDayEdge", d.noteTheme[1]).put("cardNight", d.noteTheme[2]).put("cardNightEdge", d.noteTheme[3]).put("cardEdge", d.noteTheme[4] / 10.0).put("cardCorner", Knobs.get(d.knobs, "notes") * .28);
        write(new File(to, "theme.json"), o.toString().getBytes("UTF-8"));
        synchronized (LOCK) { MainActivity.delete(dir(c)); if (!to.renameTo(dir(c))) throw new IOException("share"); }
        told(c);
    }

    // the stock theme or one that is not ours is on
    static void clear(Context c) { synchronized (LOCK) { MainActivity.delete(dir(c)); } told(c); }

    private static void told(Context c) { c.getContentResolver().notifyChange(Uri.parse("content://" + AUTHORITY + "/"), null); }
    private static void write(File f, byte[] b) throws IOException { try (OutputStream o = new FileOutputStream(f)) { o.write(b); } }

    @Override public String getType(Uri uri) { return "application/octet-stream"; }
    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) { return null; }
    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}
