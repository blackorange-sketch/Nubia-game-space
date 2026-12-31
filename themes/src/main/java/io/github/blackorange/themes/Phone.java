package io.github.blackorange.themes;

import android.app.AlertDialog;
import android.content.ContentValues;
import android.content.Intent;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.Uri;
import android.provider.MediaStore;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

// What the phone's own Themes app does besides building: the stock theme, the themes that come with the phone, ready ZTE files, sounds
final class Phone {
    static final String RES = "com.zte.mifavor.theme.resource"; // ZTE keeps the stock theme and the built-in ones here
    static final int ADD = 19, FILE = 20, TONE = 30;            // request codes; the last two + type of the sound
    static final int[] TYPES = {RingtoneManager.TYPE_RINGTONE, RingtoneManager.TYPE_NOTIFICATION, RingtoneManager.TYPE_ALARM};

    private final MainActivity m;
    Phone(MainActivity m) { this.m = m; }

    static final class Pack {
        String key, title;
        int raw;      // in the resources of RES
        File file;    // or a file added by hand
    }

    private String t(String en, String uk) { return m.t(en, uk); }
    private File dir() { File d = new File(m.getFilesDir(), "ready"); d.mkdirs(); return d; }

    private Resources res() { try { return m.getPackageManager().getResourcesForApplication(RES); } catch (Exception e) { return null; } }

    private InputStream open(Pack p) throws IOException {
        if (p.file != null) return new FileInputStream(p.file);
        Resources r = res();
        if (r == null) throw new IOException(RES);
        return r.openRawResource(p.raw);
    }

    Pack stock() {
        Resources r = res();
        int id = r == null ? 0 : r.getIdentifier("default_theme", "raw", RES);
        if (id == 0) return null;
        Pack p = new Pack();
        p.key = "default_theme"; p.raw = id; p.title = t("Stock theme", "Заводська тема");
        return p;
    }

    List<Pack> builtIn() {
        List<Pack> l = new ArrayList<>();
        Resources r = res();
        if (r == null) return l;
        for (String kind : new String[]{"theme", "shape", "color"}) for (int i = 0; i <= 40; i++) {
            String n = String.format(java.util.Locale.ROOT, "default_%s_%02d", kind, i);
            int id = r.getIdentifier(n, "raw", RES), s = r.getIdentifier(n + "_title", "string", RES);
            if (id == 0) continue;
            Pack p = new Pack();
            p.key = n; p.raw = id;
            String name = s != 0 ? r.getString(s) : "";
            p.title = !name.isEmpty() ? name : (kind.equals("color") ? t("Colours ", "Кольори ") : kind.equals("shape") ? t("Icon shape ", "Форма значків ") : t("Theme ", "Тема ")) + i;
            l.add(p);
        }
        return l;
    }

    List<Pack> added() {
        List<Pack> l = new ArrayList<>();
        File[] f = dir().listFiles();
        if (f != null) for (File x : f) {
            if (!x.getName().endsWith(".zip")) continue;
            Pack p = new Pack();
            p.key = x.getName().substring(0, x.getName().length() - 4); p.file = x;
            p.title = m.prefs().getString("ready_" + p.key, p.key);
            l.add(p);
        }
        return l;
    }

    // ---- the page of themes

    void themes() {
        m.head(t("STOCK", "ЗАВОДСЬКА"));
        m.tool(t("Bring back the stock theme", "Повернути заводську тему"), t("Colours, icons, panel and volume as they were", "Кольори, значки, шторка й гучність, як були"), x -> askStock());
        m.head(t("ZTE THEME FILES", "ФАЙЛИ ТЕМ ZTE"));
        for (Pack p : added()) card(p);
        m.tool(t("Add a file", "Додати файл"), t("A ready ZTE/Nubia theme (.zip): it is applied as it is. To change it first, use Import a theme", "Готова тема ZTE/Nubia (.zip), застосовується як є. Щоб змінити її, вибери «Імпорт теми»"), x -> m.pick("*/*", ADD));
        List<Pack> l = builtIn();
        if (!l.isEmpty()) m.head(t("BUILT INTO THE PHONE", "ВБУДОВАНІ В ТЕЛЕФОН"));
        for (Pack p : l) card(p);
        m.note(t("These themes are applied unchanged. Your own ones are in My themes.", "Ці теми застосовуються без змін. Твої лежать у «Моїх темах»."));
    }

    private void card(Pack p) {
        LinearLayout r = m.row();
        r.setPadding(m.dp(10), m.dp(8), m.dp(6), m.dp(8));
        r.setBackground(m.box(MainActivity.CARD, MainActivity.LINE));
        ImageView v = new ImageView(m);
        v.setScaleType(ImageView.ScaleType.CENTER_CROP);
        v.setVisibility(View.GONE);
        r.addView(v, new LinearLayout.LayoutParams(m.dp(44), m.dp(88)));
        TextView n = m.text(p.title, 16, MainActivity.TEXT, false);
        n.setPadding(m.dp(8), m.dp(8), m.dp(8), m.dp(8));
        r.addView(n, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        if (p.file != null) {
            TextView x = m.text("✕", 16, MainActivity.DIM, false);
            x.setPadding(m.dp(14), m.dp(8), m.dp(14), m.dp(8));
            x.setContentDescription(t("Delete", "Видалити"));
            x.setOnClickListener(a -> new AlertDialog.Builder(m).setTitle(p.title).setMessage(t("Delete this file from the list?", "Видалити цей файл зі списку?"))
                    .setPositiveButton(t("Delete", "Видалити"), (d, w) -> { p.file.delete(); m.prefs().edit().remove("ready_" + p.key).apply(); m.build(); })
                    .setNegativeButton(t("Cancel", "Скасувати"), null).show());
            r.addView(x);
        }
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setOnClickListener(a -> new AlertDialog.Builder(m).setTitle(p.title).setMessage(t("Apply this theme?", "Застосувати цю тему?"))
                .setPositiveButton(t("Apply", "Застосувати"), (d, w) -> apply(p, null)).setNegativeButton(t("Cancel", "Скасувати"), null).show());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = m.dp(8);
        m.col.addView(r, lp);
        thumbs.execute(() -> {
            Bitmap b = thumb(p);
            if (b != null) m.ui(() -> { v.setImageBitmap(b); v.setVisibility(View.VISIBLE); });
        });
    }

    private final java.util.concurrent.ExecutorService thumbs = java.util.concurrent.Executors.newSingleThreadExecutor();

    // its cover, kept small in the cache; an empty file means it has none
    private Bitmap thumb(Pack p) {
        File f = new File(m.getCacheDir(), "cover_" + p.key + ".jpg");
        try {
            if (!f.exists()) {
                byte[] best = null;
                int rank = 0;
                try (ZipInputStream z = new ZipInputStream(open(p))) {
                    for (ZipEntry e; rank < 3 && (e = z.getNextEntry()) != null; ) {
                        String n = e.getName();
                        int k = n.matches("preview/preview0?2\\.(jpg|png|webp)") ? 3 : n.matches("preview/[^/]+\\.(jpg|png|webp)") ? 2 : 0;
                        if (k > rank) { rank = k; best = all(z); }
                    }
                }
                try (OutputStream o = new FileOutputStream(f)) {
                    Bitmap b = best == null ? null : BitmapFactory.decodeByteArray(best, 0, best.length);
                    if (b != null) Bitmap.createScaledBitmap(b, 180, Math.max(1, 180 * b.getHeight() / b.getWidth()), true).compress(Bitmap.CompressFormat.JPEG, 88, o);
                }
            }
            return f.length() == 0 ? null : BitmapFactory.decodeFile(f.getPath());
        } catch (Throwable e) { return null; }
    }

    private static byte[] all(InputStream in) throws IOException { ByteArrayOutputStream o = new ByteArrayOutputStream(); MainActivity.pump(in, o); return o.toByteArray(); }

    // a file picked in the system's window
    void add(Uri u, String name) {
        m.work(() -> {
            String err = null;
            File f = new File(dir(), "t" + Long.toString(System.currentTimeMillis(), 36) + ".zip");
            try {
                try (InputStream in = m.getContentResolver().openInputStream(u); OutputStream o = new FileOutputStream(f)) { MainActivity.pump(in, o); }
                String title = null;
                boolean ok = false;
                try (ZipInputStream z = new ZipInputStream(new FileInputStream(f))) {
                    for (ZipEntry e; (e = z.getNextEntry()) != null; ) {
                        if (e.getName().equals("description.xml")) { ok = true; Map<String, String> i = items(new String(all(z), "UTF-8")); title = i.get("label-en"); }
                    }
                }
                if (!ok) throw new IOException(t("this is not a ZTE theme. For themes of other phones use Import a theme", "це не тема ZTE. Для тем з інших телефонів є «Імпорт теми»"));
                if (title == null || title.isEmpty()) title = name.replaceAll("\\.[A-Za-z0-9]+$", "");
                m.prefs().edit().putString("ready_" + f.getName().replace(".zip", ""), title).apply();
            } catch (Throwable e) { f.delete(); err = e.getMessage(); }
            String bad = err;
            m.ui(() -> { if (bad != null) m.toast(t("Not added: ", "Не додано: ") + bad); else if (m.section.equals("phone")) m.build(); });
        });
    }

    // ---- applying

    private static final Pattern ITEM = Pattern.compile("<item\\s+key=\"([^\"]*)\"\\s+value=\"([^\"]*)\"\\s*/?>");

    // values stay escaped as they are in the file
    static Map<String, String> items(String xml) {
        Map<String, String> i = new LinkedHashMap<>();
        Matcher x = ITEM.matcher(xml.replaceAll("(?s)<!--.*?-->", ""));
        while (x.find()) i.put(x.group(1), x.group(2));
        return i;
    }

    // The theme as the service takes it. Its description gets a fresh id and the two lines without which nothing is applied. Overlays made
    // for old systems (not "recompiled") are left out, as ZTE's own app does. home, lock: where its wallpapers go
    static void prepare(InputStream from, OutputStream to, String id, File home, File lock) throws IOException {
        Map<String, byte[]> files = new LinkedHashMap<>();
        Map<String, String> d = new LinkedHashMap<>();
        home.delete(); lock.delete();
        try (ZipInputStream z = new ZipInputStream(from)) {
            for (ZipEntry e; (e = z.getNextEntry()) != null; ) {
                String n = e.getName();
                if (e.isDirectory() || n.contains("..")) continue;
                byte[] b = all(z);
                if (n.equals("description.xml")) { d = items(new String(b, "UTF-8")); continue; }
                files.put(n, b);
                File w = n.matches("wallpaper/wallpaper1\\.(jpg|jpeg|png|webp)") ? home : n.matches("lockscreen/wallpaper1\\.(jpg|jpeg|png|webp)") ? lock : null;
                if (w != null) try (OutputStream o = new FileOutputStream(w)) { o.write(b); }
            }
        }
        boolean old = !"true".equals(d.get("recompiled"));
        d.put("id", id);
        d.put("LockScreenWallpaperType", "1");
        d.put("recompiled", "true");
        if (!d.containsKey("Theme Version")) d.put("Theme Version", "13.0.1");
        StringBuilder s = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<root>\n");
        for (Map.Entry<String, String> i : d.entrySet()) s.append("  <item key=\"").append(i.getKey()).append("\" value=\"").append(i.getValue()).append("\"/>\n");
        try (ZipOutputStream z = new ZipOutputStream(to)) {
            z.setLevel(1);
            z.putNextEntry(new ZipEntry("description.xml"));
            z.write(s.append("</root>\n").toString().getBytes("UTF-8"));
            z.closeEntry();
            for (Map.Entry<String, byte[]> f : files.entrySet()) {
                String n = f.getKey();
                if (old && n.startsWith("overlays/") && !n.startsWith("overlays/androidzte/") && !n.startsWith("overlays/com.zte.mifavor.launcher.resource/")) continue;
                z.putNextEntry(new ZipEntry(n));
                z.write(f.getValue());
                z.closeEntry();
            }
        }
    }

    void apply(Pack p, Runnable after) {
        if (m.busy) return;
        m.busy = true;
        AlertDialog wait = new AlertDialog.Builder(m).setTitle(p.title).setMessage(t("Applying…", "Застосовую…")).setCancelable(false).show();
        m.work(() -> {
            String err;
            File home = new File(m.getFilesDir(), "ready_home.jpg"), lock = new File(m.getFilesDir(), "ready_lock.jpg");
            try {
                String id = "NT_" + p.key + "_" + Long.toString(System.currentTimeMillis() / 1000, 36);
                try (InputStream in = open(p); OutputStream o = new java.io.BufferedOutputStream(new FileOutputStream(ThemeProvider.file(m)), 1 << 16)) { prepare(in, o, id, home, lock); }
                err = m.applyDirect(id);
                if (err.isEmpty()) m.prefs().edit().remove("lastTheme").remove("wallSet").remove("clockBlank").apply();
                if (err.isEmpty()) ScriptWallpaper.noClock(m);
                if (err.isEmpty()) ShareProvider.clear(m); // the launcher goes back to its own look
                m.prefs().edit().putString("applyLog", err.isEmpty() ? "applied " + id : err).apply();
            } catch (Throwable e) { err = e.getClass().getSimpleName() + ": " + e.getMessage(); }
            String bad = err;
            boolean pictures = home.exists() || lock.exists();
            m.ui(() -> {
                m.busy = false;
                try { wait.dismiss(); } catch (Exception ignored) {}
                m.refresh(false);
                if (!bad.isEmpty()) { new AlertDialog.Builder(m).setTitle(t("Not applied", "Не застосовано")).setMessage(bad).setPositiveButton("OK", null).show(); return; }
                m.toast(t("Applied", "Застосовано"));
                if (after != null) after.run();
                if (pictures) new AlertDialog.Builder(m).setTitle(t("Wallpaper of the theme", "Шпалери з теми")).setMessage(t("Set them too?", "Поставити і їх?"))
                        .setPositiveButton(t("Set", "Поставити"), (a, w) -> m.work(() -> { m.prefs().edit().remove("wallSet").apply(); m.setPictures(home, lock); }))
                        .setNegativeButton(t("Keep mine", "Лишити мої"), null).show();
            });
        });
    }

    void askStock() {
        Pack p = stock();
        if (p == null) {
            new AlertDialog.Builder(m).setTitle(t("Stock theme", "Заводська тема")).setMessage(t("The phone's file with it was not found. It can be brought back in the ZTE Themes app.", "Файлу з нею в телефоні не знайдено. Її можна повернути в програмі тем ZTE."))
                    .setPositiveButton(t("Open ZTE Themes", "Відкрити програму ZTE"), (a, w) -> m.stock()).setNegativeButton(t("Cancel", "Скасувати"), null).show();
            return;
        }
        boolean font = m.prefs().contains("fontOld"), clock = m.prefs().contains("clockOld"), aod = m.prefs().contains("aodOld");
        List<String> l = new ArrayList<>();
        if (font) l.add(t("font", "шрифт"));
        if (clock) l.add(t("lock screen clock", "годинник блокування"));
        if (aod) l.add("AOD");
        AlertDialog.Builder b = new AlertDialog.Builder(m).setTitle(p.title)
                .setMessage(t("Colours, app icons, panel, notifications and volume go back to stock. Your themes here stay.", "Кольори, значки, шторка, сповіщення й гучність стануть заводськими. Твої теми тут лишаться.")
                        + (l.isEmpty() ? "" : t("\n\nAlso changed by this app: ", "\n\nЩе цей додаток міняв: ") + android.text.TextUtils.join(", ", l) + "."))
                .setNegativeButton(t("Cancel", "Скасувати"), null);
        if (l.isEmpty()) b.setPositiveButton(t("Bring back", "Повернути"), (a, w) -> apply(p, null));
        else {
            b.setPositiveButton(t("Everything", "Повернути все"), (a, w) -> apply(p, () -> {
                Runnable rest = () -> m.work(() -> {
                    if (font) m.setFont(true);
                    if (clock && Shell.ready()) m.setClock(false);
                    if (aod && Shell.ready()) m.oldAod();
                });
                if (clock || aod) m.shizuku(rest); else rest.run();
            }));
            b.setNeutralButton(t("The theme only", "Лише тему"), (a, w) -> apply(p, null));
        }
        b.show();
    }

    // ---- sounds

    private String kind(int type) { return type == RingtoneManager.TYPE_RINGTONE ? t("Ringtone", "Дзвінок") : type == RingtoneManager.TYPE_NOTIFICATION ? t("Notifications", "Сповіщення") : t("Alarm", "Будильник"); }

    File own(int type) {
        File[] f = m.partsDir(m.cur).listFiles((d, n) -> n.startsWith("sound_" + type + "."));
        return f == null || f.length == 0 ? null : f[0];
    }

    void sounds() {
        m.head(t("SOUNDS", "ЗВУКИ"));
        boolean theme = false;
        for (int type : TYPES) {
            theme |= own(type) != null;
            LinearLayout r = new LinearLayout(m);
            r.setOrientation(LinearLayout.VERTICAL);
            r.setPadding(m.dp(14), m.dp(12), m.dp(14), m.dp(12));
            r.setBackground(m.box(MainActivity.CARD, MainActivity.LINE));
            r.addView(m.text(kind(type), 16, MainActivity.TEXT, false));
            TextView now = m.text("…", 13, MainActivity.DIM, false);
            r.addView(now);
            r.setOnClickListener(x -> choose(type));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = m.dp(8);
            m.col.addView(r, lp);
            m.work(() -> {
                String s;
                try {
                    Uri u = RingtoneManager.getActualDefaultRingtoneUri(m, type);
                    Ringtone g = u == null ? null : RingtoneManager.getRingtone(m, u);
                    s = u == null ? t("Silent", "Без звуку") : g == null ? "—" : g.getTitle(m);
                } catch (Throwable e) { s = "—"; }
                String name = s;
                m.ui(() -> now.setText(name));
            });
        }
        m.note(theme ? t("This theme brings sounds of its own: tap a row and choose From the theme.", "У цієї теми є свої звуки: натисни рядок і вибери «З теми».")
                : t("Tap a row to choose a sound from the phone or your own file.", "Натисни рядок, щоб вибрати звук із телефона або свій файл."));
    }

    private void choose(int type) {
        List<String> n = new ArrayList<>();
        List<Runnable> r = new ArrayList<>();
        File own = own(type);
        if (own != null) { n.add(t("From the theme", "З теми")); r.add(() -> allowed(() -> m.work(() -> file(type, null, own)))); }
        n.add(t("From the phone", "З телефона"));
        r.add(() -> allowed(() -> {
            Intent i = new Intent(RingtoneManager.ACTION_RINGTONE_PICKER).putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, type).putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, false)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true).putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, RingtoneManager.getActualDefaultRingtoneUri(m, type));
            try { m.startActivityForResult(i, TONE + type); } catch (Exception e) { m.toast(e.getClass().getSimpleName()); }
        }));
        n.add(t("My file", "Свій файл"));
        r.add(() -> allowed(() -> m.pick("audio/*", FILE + type)));
        new AlertDialog.Builder(m).setTitle(kind(type)).setItems(n.toArray(new String[0]), (a, i) -> r.get(i).run()).show();
    }

    // the system lets an app change sounds after the user allows it once; Shizuku can do that for them
    void allowed(Runnable r) {
        if (Settings.System.canWrite(m)) { r.run(); return; }
        m.work(() -> {
            if (Shell.ready()) Shell.run("appops set " + m.getPackageName() + " WRITE_SETTINGS allow");
            m.ui(() -> {
                if (Settings.System.canWrite(m)) { r.run(); return; }
                new AlertDialog.Builder(m).setTitle(t("Permission", "Дозвіл")).setMessage(t("Allow this app to change system settings, then try again.", "Дозволь додатку змінювати налаштування системи і повтори."))
                        .setPositiveButton(t("Allow", "Дозволити"), (a, w) -> { try { m.startActivity(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + m.getPackageName()))); } catch (Exception e) { m.toast(e.getClass().getSimpleName()); } })
                        .setNegativeButton(t("Cancel", "Скасувати"), null).show();
            });
        });
    }

    // true: the answer was ours
    boolean result(int req, boolean ok, Intent data) {
        if (req == ADD) { if (ok && data != null && data.getData() != null) add(data.getData(), nameOf(data.getData())); return true; }
        for (int type : TYPES) {
            if (req == TONE + type) { if (ok && data != null) { Uri u = data.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI); m.work(() -> put(type, u)); } return true; }
            if (req == FILE + type) { if (ok && data != null && data.getData() != null) { Uri u = data.getData(); m.work(() -> file(type, u, null)); } return true; }
        }
        return false;
    }

    private String nameOf(Uri u) {
        try (android.database.Cursor c = m.getContentResolver().query(u, new String[]{android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null)) { if (c != null && c.moveToFirst() && c.getString(0) != null) return c.getString(0); } catch (Exception ignored) {}
        return "sound";
    }

    private void put(int type, Uri u) {
        String s;
        try { RingtoneManager.setActualDefaultRingtoneUri(m, type, u); s = t("Set", "Поставлено"); }
        catch (Throwable e) { s = t("Not set: ", "Не поставлено: ") + e.getClass().getSimpleName() + " " + e.getMessage(); }
        String r = s;
        m.ui(() -> { m.toast(r); if (m.section.equals("sounds")) m.build(); });
    }

    // a copy among the phone's sounds: the system plays it from there even when the original or this app is gone
    private void file(int type, Uri from, File theme) {
        try {
            String name = theme == null ? nameOf(from) : (m.cur.name.isEmpty() ? "Theme" : m.cur.name) + " " + kind(type) + theme.getName().substring(theme.getName().lastIndexOf('.'));
            String mime = theme == null ? m.getContentResolver().getType(from) : null, ext = name.contains(".") ? name.substring(name.lastIndexOf('.') + 1).toLowerCase(java.util.Locale.ROOT) : "";
            if (mime == null || !mime.startsWith("audio/")) mime = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
            if (mime == null || !mime.startsWith("audio/")) mime = ext.equals("ogg") ? "audio/ogg" : "audio/mpeg";
            ContentValues v = new ContentValues();
            v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
            v.put(MediaStore.MediaColumns.MIME_TYPE, mime);
            v.put(MediaStore.MediaColumns.RELATIVE_PATH, type == RingtoneManager.TYPE_RINGTONE ? "Ringtones/" : type == RingtoneManager.TYPE_NOTIFICATION ? "Notifications/" : "Alarms/");
            v.put(MediaStore.MediaColumns.IS_PENDING, 1);
            Uri u = m.getContentResolver().insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, v);
            if (u == null) throw new IOException("MediaStore");
            try (InputStream in = theme != null ? new FileInputStream(theme) : m.getContentResolver().openInputStream(from); OutputStream o = m.getContentResolver().openOutputStream(u)) { MainActivity.pump(in, o); }
            v.clear();
            v.put(MediaStore.MediaColumns.IS_PENDING, 0);
            m.getContentResolver().update(u, v, null, null);
            put(type, u);
        } catch (Throwable e) { m.ui(() -> m.toast(t("Not set: ", "Не поставлено: ") + e.getClass().getSimpleName() + " " + e.getMessage())); }
    }
}
