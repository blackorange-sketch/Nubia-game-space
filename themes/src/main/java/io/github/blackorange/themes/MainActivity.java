package io.github.blackorange.themes;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ImageDecoder;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import rikka.shizuku.Shizuku;

// Make a theme (colour, app and status bar icons, icon shape, wallpaper), build it on the phone and hand it to the ZTE Themes app, which applies it
public class MainActivity extends Activity {
    static final int BG = 0xff0b0d10, CARD = 0xff15181c, TEXT = 0xffeef1f4, DIM = 0xff8d96a0, LINE = 0xff2a2f36;
    static final String ZTE = "com.zte.beautify", LAUNCHER = "com.zte.mifavor.launcher";
    static final int PICK_WALL = 1, PICK_ICON = 2;
    static final int[] PRESETS = {0xff00bcd4, 0xff0f87f7, 0xff3f51b5, 0xff7e57c2, 0xffab47bc, 0xffe91e63, 0xffe53935, 0xfff4511e,
            0xfffb8c00, 0xfff9a825, 0xff7cb342, 0xff2e9e55, 0xff00897b, 0xff8d6e63, 0xff78909c};

    static final class Design {
        String key = Long.toString(System.currentTimeMillis(), 36), name = "", shape = "squircle", id = "";
        int accent = PRESETS[0], tiles = 0, n = 0;
        String icons = "shape", pack = "", status = "";
        boolean inApps = true;
        final java.util.Set<String> keep = new java.util.TreeSet<>(); // apps whose own icon stays
    }

    final List<Design> designs = new ArrayList<>();
    Design cur;
    boolean editTiles, busy, updating;
    LinearLayout col;
    Preview[] previews;
    SeekBar[] hsv;
    EditText hex, name;
    TextView tabAccent, tabTiles, install, wallText;
    LinearLayout shapes, list, styles, sets;
    TextView packText, ownText, inApps;
    Icons icons;
    List<Icons.App> all;             // launchable apps, read in the background
    Icons.Style shown;               // what the preview icons were drawn for
    Bitmap[] sample = {};
    String pickFor;
    Bitmap wall;
    boolean uk;

    String t(String en, String ua) { return uk ? ua : en; }
    int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }
    void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        uk = Locale.getDefault().getLanguage().equals("uk");
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        icons = new Icons(getPackageManager());
        load();
        ScrollView s = new ScrollView(this);
        s.setBackgroundColor(BG);
        s.setFillViewport(true);
        col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(16), dp(14), dp(16), dp(32));
        s.addView(col);
        setContentView(s);
        build();
    }

    // ---- saved themes

    SharedPreferences prefs() { return getSharedPreferences("themes", MODE_PRIVATE); }

    void load() {
        try {
            JSONArray a = new JSONArray(prefs().getString("list", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Design d = new Design();
                d.key = o.getString("key"); d.name = o.optString("name"); d.shape = o.optString("shape", "squircle"); d.id = o.optString("id");
                d.accent = o.optInt("accent", PRESETS[0]); d.tiles = o.optInt("tiles"); d.n = o.optInt("n");
                d.icons = o.optString("icons"); d.pack = o.optString("pack"); d.status = o.optString("status"); d.inApps = o.optBoolean("inApps", true);
                JSONArray k = o.optJSONArray("keep");
                for (int j = 0; k != null && j < k.length(); j++) d.keep.add(k.getString(j));
                designs.add(d);
            }
        } catch (Exception ignored) {}
        String k = prefs().getString("current", "");
        for (Design d : designs) if (d.key.equals(k)) cur = d;
        if (cur == null) { if (designs.isEmpty()) add(); else cur = designs.get(0); }
        loadWall();
    }

    void save() {
        JSONArray a = new JSONArray();
        try {
            for (Design d : designs) a.put(new JSONObject().put("key", d.key).put("name", d.name).put("shape", d.shape).put("id", d.id)
                    .put("accent", d.accent).put("tiles", d.tiles).put("n", d.n)
                    .put("icons", d.icons).put("pack", d.pack).put("status", d.status).put("inApps", d.inApps).put("keep", new JSONArray(d.keep)));
        } catch (Exception ignored) {}
        prefs().edit().putString("list", a.toString()).putString("current", cur.key).apply();
    }

    void add() {
        cur = new Design();
        int i = 1;
        boolean taken = true;
        while (taken) {
            cur.name = t("My theme ", "Моя тема ") + i++;
            taken = false;
            for (Design d : designs) if (d.name.equals(cur.name)) taken = true;
        }
        cur.accent = PRESETS[designs.size() % PRESETS.length];
        designs.add(cur);
    }

    File wallFile() { return new File(getFilesDir(), "wall_" + cur.key + ".jpg"); }
    void loadWall() { wall = wallFile().exists() ? BitmapFactory.decodeFile(wallFile().getPath()) : null; }

    @Override protected void onPause() { super.onPause(); save(); }

    // ---- screen

    void build() {
        updating = true;
        col.removeAllViews();
        TextView title = text("Nubia Themes", 24, TEXT, true);
        col.addView(title);
        long v = zteVersion();
        if (v < 140000) {
            TextView w = text(t("ZTE Themes installed: " + v + ". Own themes need the Chinese version, Theme_14.5 (145000), installed over it.",
                    "Встановлено програму тем ZTE: " + v + ". Для своїх тем потрібна китайська версія Theme_14.5 (145000), установлена поверх."), 14, 0xffffc107, false);
            w.setPadding(0, dp(8), 0, 0);
            col.addView(w);
        }

        LinearLayout row = row();
        row.setPadding(0, dp(14), 0, dp(6));
        previews = new Preview[3];
        for (int i = 0; i < 3; i++) {
            previews[i] = new Preview(this, i);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            if (i > 0) lp.leftMargin = dp(8);
            row.addView(previews[i], lp);
        }
        col.addView(row);

        name = new EditText(this);
        name.setText(cur.name);
        name.setTextColor(TEXT);
        name.setTextSize(17);
        name.setSingleLine(true);
        name.setHint(t("Theme name", "Назва теми"));
        name.setHintTextColor(DIM);
        name.addTextChangedListener(new Watch() { @Override void on(String s) { cur.name = s.trim(); } });
        col.addView(name);

        // colour
        head(t("COLOUR", "КОЛІР"));
        LinearLayout tabs = row();
        tabAccent = chip(t("Accent", "Акцент"), x -> { editTiles = false; refresh(true); });
        tabTiles = chip(t("Panel tiles", "Плитки шторки"), x -> { editTiles = true; refresh(true); });
        tabs.addView(tabAccent);
        tabs.addView(tabTiles);
        col.addView(tabs);
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout pr = row();
        pr.setPadding(0, dp(12), 0, dp(4));
        for (int c : PRESETS) {
            View o = new View(this);
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(c);
            o.setBackground(g);
            o.setOnClickListener(x -> { set(c); refresh(true); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(40), dp(40));
            lp.rightMargin = dp(10);
            pr.addView(o, lp);
        }
        hs.addView(pr);
        col.addView(hs);
        hsv = new SeekBar[3];
        String[] names = {t("Hue", "Відтінок"), t("Saturation", "Насиченість"), t("Brightness", "Яскравість")};
        for (int i = 0; i < 3; i++) {
            LinearLayout r = row();
            r.setPadding(0, dp(6), 0, dp(2));
            r.addView(text(names[i], 13, DIM, false), new LinearLayout.LayoutParams(dp(96), ViewGroup.LayoutParams.WRAP_CONTENT));
            hsv[i] = new SeekBar(this);
            hsv[i].setMax(i == 0 ? 359 : 100);
            hsv[i].setMinimumHeight(dp(36));
            hsv[i].setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar b, int p, boolean user) {
                    if (!user) return;
                    set(Color.HSVToColor(new float[]{hsv[0].getProgress(), hsv[1].getProgress() / 100f, hsv[2].getProgress() / 100f}));
                    refresh(false);
                }
                @Override public void onStartTrackingTouch(SeekBar b) {}
                @Override public void onStopTrackingTouch(SeekBar b) {}
            });
            r.addView(hsv[i], new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            col.addView(r);
        }
        LinearLayout hr = row();
        hr.addView(text(t("Code", "Код"), 13, DIM, false), new LinearLayout.LayoutParams(dp(96), ViewGroup.LayoutParams.WRAP_CONTENT));
        hex = new EditText(this);
        hex.setTextColor(TEXT);
        hex.setTextSize(15);
        hex.setSingleLine(true);
        hex.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        hex.addTextChangedListener(new Watch() {
            @Override void on(String s) {
                String h = s.trim().replace("#", "");
                if (updating || !h.matches("[0-9a-fA-F]{6}")) return;
                set(0xff000000 | Integer.parseInt(h, 16));
                sliders();
                refresh(false);
            }
        });
        hr.addView(hex, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        hr.addView(chip(t("Same as accent", "Як акцент"), x -> { cur.tiles = 0; editTiles = false; refresh(true); }));
        col.addView(hr);

        // shape
        head(t("ICON SHAPE", "ФОРМА ІКОНОК"));
        shapes = row();
        col.addView(shapes);

        // app icons
        head(t("APP ICONS", "ЗНАЧКИ ПРОГРАМ"));
        HorizontalScrollView is = new HorizontalScrollView(this);
        is.setHorizontalScrollBarEnabled(false);
        styles = row();
        is.addView(styles);
        col.addView(is);
        packText = text("", 13, DIM, false);
        packText.setPadding(0, dp(8), 0, dp(8));
        col.addView(packText);
        LinearLayout or = row();
        ownText = text("", 14, DIM, false);
        or.addView(ownText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        or.addView(chip(t("Per app", "Окремі програми"), x -> appList()));
        col.addView(or);

        // status bar and system apps
        head(t("STATUS BAR ICONS", "ЗНАЧКИ РЯДКА СТАНУ"));
        sets = row();
        col.addView(sets);
        head(t("INSIDE SYSTEM APPS", "У СИСТЕМНИХ ДОДАТКАХ"));
        inApps = chip("", x -> { cur.inApps = !cur.inApps; refresh(false); });
        col.addView(inApps);

        // wallpaper
        head(t("WALLPAPER", "ШПАЛЕРИ"));
        LinearLayout wr = row();
        wallText = text("", 14, DIM, false);
        wr.addView(wallText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        wr.addView(chip(t("Choose", "Вибрати"), x -> {
            try { startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), PICK_WALL); }
            catch (Exception e) { toast(t("No file picker", "Немає програми для вибору файлу")); }
        }));
        wr.addView(chip(t("None", "Без шпалер"), x -> { wallFile().delete(); wall = null; refresh(false); }));
        col.addView(wr);

        // install
        install = button("", x -> install());
        ((LinearLayout.LayoutParams) install.getLayoutParams()).topMargin = dp(22);
        TextView apply = button(t("APPLY: MY THEMES", "ЗАСТОСУВАТИ: МОЇ ТЕМИ"), x -> { if (needZte()) page(1); });
        apply.setBackground(box(CARD, LINE));
        TextView hint = text(t("1. Install and tap the theme's file on the page that opens. 2. Come back, press Apply, open the theme there and apply it.",
                "1. Встанови й натисни файл теми на сторінці, що відкриється. 2. Повернися, натисни «Застосувати», відкрий там тему й застосуй."), 13, DIM, false);
        hint.setPadding(0, dp(8), 0, 0);
        col.addView(hint);

        // saved
        head(t("SAVED THEMES", "ЗБЕРЕЖЕНІ ТЕМИ"));
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        col.addView(list);
        for (Design d : designs) list.addView(saved(d));
        TextView nw = chip(t("+ New theme", "+ Нова тема"), x -> { add(); shown = null; wall = null; editTiles = false; save(); build(); });
        col.addView(nw);
        ((LinearLayout.LayoutParams) nw.getLayoutParams()).topMargin = dp(8);

        // tools
        head(t("TOOLS", "ІНСТРУМЕНТИ"));
        tool(t("Restart the launcher", "Перезапустити лаунчер"), t("If its colours did not change after applying (Shizuku)", "Якщо після застосування його кольори не змінилися (Shizuku)"),
                x -> shizuku(() -> work(() -> { Shell.run("am force-stop " + LAUNCHER); ui(() -> toast(t("Done", "Готово"))); })));
        tool(t("ZTE Themes", "Програма тем ZTE"), t("Go back to a stock theme here", "Тут можна повернути заводську тему"), x -> stock());
        tool(t("Copy a report", "Скопіювати звіт"), t("What the theme changes and what the system says about it", "Що змінює тема і що про неї каже система"), x -> work(this::report));
        tool(t("Save the launcher's APK", "Зберегти APK лаунчера"), t("To Download, to look into colours that stay blue", "У Download, щоб розібрати кольори, які лишаються синіми"), x -> files(() -> work(this::saveLauncher)));

        updating = false;
        refresh(true);
    }

    int color() { return editTiles ? tiles() : cur.accent; }
    int tiles() { return cur.tiles != 0 ? cur.tiles : cur.accent; }
    void set(int c) { if (editTiles) cur.tiles = c; else cur.accent = c; }

    void sliders() {
        float[] h = new float[3];
        Color.colorToHSV(color(), h);
        hsv[0].setProgress(Math.round(h[0]));
        hsv[1].setProgress(Math.round(h[1] * 100));
        hsv[2].setProgress(Math.round(h[2] * 100));
    }

    void refresh(boolean all) {
        updating = true;
        if (all) sliders();
        String h = String.format(Locale.ROOT, "#%06X", color() & 0xffffff);
        if (!hex.hasFocus() || all) hex.setText(h);
        tabAccent.setBackground(box(CARD, editTiles ? LINE : cur.accent));
        tabTiles.setBackground(box(CARD, editTiles ? tiles() : LINE));
        for (SeekBar b : hsv) { b.getProgressDrawable().setTint(color()); b.getThumb().setTint(color()); }
        for (Preview p : previews) { p.accent = cur.accent; p.tiles = tiles(); p.shape = cur.shape; p.wallpaper = wall; p.status = cur.status; p.icons = sample; p.invalidate(); }
        shapes.removeAllViews();
        for (String k : Shapes.KEYS) {
            View v = new View(this) {
                final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                @Override protected void onDraw(Canvas c) {
                    p.setColor(k.equals(cur.shape) ? cur.accent : 0xff3a4048);
                    float s = Math.min(getWidth(), getHeight()) * .82f;
                    c.drawPath(Shapes.path(k, (getWidth() - s) / 2, (getHeight() - s) / 2, s), p);
                }
            };
            v.setOnClickListener(x -> { cur.shape = k; refresh(false); });
            shapes.addView(v, new LinearLayout.LayoutParams(0, dp(52), 1));
        }
        iconViews();
        samples();
        wallText.setText(wall != null ? t("Home and lock screen", "Головний екран і блокування") : t("Keeps the current one", "Лишаються теперішні"));
        install.setText(busy ? t("BUILDING…", "ЗБИРАЮ…") : t("BUILD AND INSTALL", "ЗІБРАТИ Й УСТАНОВИТИ"));
        boolean light = Color.luminance(cur.accent) > .45f;
        install.setTextColor(light ? 0xff101010 : 0xffffffff);
        install.setBackground(box(cur.accent, cur.accent));
        updating = false;
    }

    // ---- app and status bar icons

    String styleName(String k) {
        switch (k) {
            case "shape": return t("Own shape", "У формі");
            case "accent": return t("Accent", "Акцентні");
            case "dark": return t("Dark", "Темні");
            case "light": return t("Light", "Світлі");
            case "pack": return t("Icon pack", "Пакет значків");
            default: return t("Don't change", "Не змінювати");
        }
    }

    void iconViews() {
        styles.removeAllViews();
        for (String k : Icons.STYLES) {
            TextView c = chip(styleName(k), x -> { if (k.equals("pack")) pickPack(); else { cur.icons = k; refresh(false); } });
            c.setBackground(box(CARD, k.equals(cur.icons) ? cur.accent : LINE));
            styles.addView(c);
        }
        String s;
        switch (cur.icons) {
            case "": s = t("Every app keeps its own icon.", "Усі програми лишаються зі своїми значками."); break;
            case "shape": s = t("Full-colour icons cut to the chosen shape.", "Кольорові значки, обрізані за вибраною формою."); break;
            case "pack": s = t("From: ", "Із пакета: ") + label(cur.pack) + t(". Apps it lacks get the chosen shape.", ". Програми, яких у ньому немає, отримають вибрану форму."); break;
            default: s = t("One-colour signs on a plate of the chosen shape.", "Однотонні знаки на підкладці вибраної форми.");
        }
        packText.setText(s);
        String[] own = ownDir(cur).list();
        int n = own == null ? 0 : own.length;
        ownText.setText(n + cur.keep.size() == 0 ? t("No exceptions", "Без винятків") : t("Own pictures: ", "Свої картинки: ") + n + t(", unchanged: ", ", без змін: ") + cur.keep.size());
        sets.removeAllViews();
        for (int i = -1; i < StatusIcons.KEYS.length; i++) {
            String k = i < 0 ? "" : StatusIcons.KEYS[i];
            View v;
            if (i < 0) {
                TextView x = text(t("Phone's", "Стокові"), 13, TEXT, false);
                x.setGravity(Gravity.CENTER);
                v = x;
            } else v = new View(this) {
                @Override protected void onDraw(Canvas c) {
                    float f = getWidth() / 68f, y = getHeight() / 2f - 7 * f;
                    Icons.draw(c, StatusIcons.signal(k, 3), 0, y, f, TEXT);
                    Icons.draw(c, StatusIcons.wifi(k, 3, 0, false), 24 * f, y, f, TEXT);
                    Icons.draw(c, StatusIcons.shell(k), 42 * f, y, f, TEXT);
                    Icons.draw(c, StatusIcons.charge(k, 7, false), 42 * f, y, f, TEXT);
                }
            };
            v.setBackground(box(CARD, k.equals(cur.status) ? cur.accent : LINE));
            v.setOnClickListener(x -> { cur.status = k; refresh(false); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(46), 1);
            if (i >= 0) lp.leftMargin = dp(8);
            sets.addView(v, lp);
        }
        inApps.setText(cur.inApps ? t("✓ Blue icons and buttons take the accent", "✓ Сині значки й кнопки стають акцентними") : t("Icons and buttons stay as they are", "Значки й кнопки лишаються як є"));
        inApps.setBackground(box(CARD, cur.inApps ? cur.accent : LINE));
    }

    String label(String pkg) {
        try { return String.valueOf(getPackageManager().getApplicationInfo(pkg, 0).loadLabel(getPackageManager())); } catch (Exception e) { return "—"; }
    }

    File ownDir(Design d) { return new File(getFilesDir(), "icons_" + d.key); }

    Icons.Style style(Design d) {
        Icons.Style s = new Icons.Style();
        s.kind = d.icons; s.pack = d.pack; s.shape = d.shape; s.accent = d.accent;
        return s;
    }

    // draws the preview icons again when their style has changed; one drawing at a time
    boolean drawing;
    void samples() {
        Icons.Style s = style(cur);
        if (drawing || s.same(shown)) return;
        drawing = true;
        Design d = cur;
        java.util.Set<String> keep = new java.util.HashSet<>(d.keep);
        work(() -> {
            if (all == null) all = icons.apps();
            List<Icons.App> l = new ArrayList<>();
            for (String p : new String[]{"com.android.settings", "com.android.camera", "com.zte.camera", "com.android.chrome", "com.google.android.youtube", "org.telegram.messenger", "com.google.android.gm", "com.google.android.apps.maps", "com.android.vending", "com.whatsapp", "com.google.android.apps.photos"})
                for (Icons.App a : all) if (a.pkg.equals(p) && l.size() < 8) l.add(a);
            for (Icons.App a : all) if (l.size() < 8 && !l.contains(a)) l.add(a);
            Bitmap[] b = new Bitmap[l.size()];
            for (int i = 0; i < b.length; i++) {
                try {
                    b[i] = icons.icon(l.get(i), s, ownDir(d), keep);
                    if (b[i] == null) { b[i] = Bitmap.createBitmap(Icons.SIZE, Icons.SIZE, Bitmap.Config.ARGB_8888); android.graphics.drawable.Drawable x = l.get(i).info.loadIcon(getPackageManager()); x.setBounds(0, 0, Icons.SIZE, Icons.SIZE); x.draw(new Canvas(b[i])); }
                } catch (Throwable ignored) {}
            }
            ui(() -> {
                drawing = false;
                shown = s;
                sample = b;
                for (Preview p : previews) { p.icons = b; p.invalidate(); }
                samples(); // the design may have changed meanwhile
            });
        });
    }

    void pickPack() {
        Map<String, String> m = icons.packs();
        if (m.isEmpty()) {
            new AlertDialog.Builder(this).setTitle(t("No icon packs", "Немає пакетів значків"))
                    .setMessage(t("Install any icon pack for Nova or ADW from Google Play, then press again.", "Установи з Google Play будь-який пакет значків для Nova чи ADW і натисни ще раз.")).setPositiveButton("OK", null).show();
            return;
        }
        String[] k = m.keySet().toArray(new String[0]);
        new AlertDialog.Builder(this).setTitle(t("Icon pack", "Пакет значків")).setItems(m.values().toArray(new String[0]), (d, i) -> { cur.icons = "pack"; cur.pack = k[i]; refresh(false); }).show();
    }

    void appList() {
        if (all == null) { toast(t("Reading the apps…", "Читаю програми…")); samples(); return; }
        String[] n = new String[all.size()];
        for (int i = 0; i < n.length; i++) {
            String p = all.get(i).pkg;
            n[i] = all.get(i).label + (new File(ownDir(cur), p + ".png").exists() ? t("  · own picture", "  · своя картинка") : cur.keep.contains(p) ? t("  · unchanged", "  · без змін") : "");
        }
        new AlertDialog.Builder(this).setTitle(t("Icon of one app", "Значок окремої програми")).setItems(n, (d, i) -> oneApp(all.get(i))).show();
    }

    void oneApp(Icons.App a) {
        String[] o = {t("Own picture…", "Своя картинка…"), t("Leave its own icon", "Лишити її значок"), t("As in the theme", "Як у темі")};
        new AlertDialog.Builder(this).setTitle(a.label).setItems(o, (d, i) -> {
            File f = new File(ownDir(cur), a.pkg + ".png");
            if (i == 0) {
                pickFor = a.pkg;
                try { startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), PICK_ICON); }
                catch (Exception e) { toast(t("No file picker", "Немає програми для вибору файлу")); }
                return;
            }
            f.delete();
            if (i == 1) cur.keep.add(a.pkg); else cur.keep.remove(a.pkg);
            changed();
        }).show();
    }

    void changed() { shown = null; save(); refresh(false); }

    void ownIcon(Uri u, String pkg) {
        Design c = cur;
        work(() -> {
            try {
                Bitmap b = ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(), u), (dec, info, src) -> {
                    dec.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                    int h = info.getSize().getHeight(), w = info.getSize().getWidth(), m = Math.min(w, h);
                    if (m > 800) dec.setTargetSize(Math.max(1, Math.round(w * 800f / m)), Math.max(1, Math.round(h * 800f / m)));
                });
                boolean photo = !b.hasAlpha();
                b = Icons.square(b);
                if (photo) b = Icons.shape(b, c.shape); // a photo has no outline of its own
                File dir = ownDir(c);
                dir.mkdirs();
                try (OutputStream o = new FileOutputStream(new File(dir, pkg + ".png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
                ui(() -> { c.keep.remove(pkg); changed(); });
            } catch (Throwable e) { ui(() -> toast(t("Could not read the picture", "Не вдалося прочитати картинку"))); }
        });
    }

    View saved(Design d) {
        LinearLayout r = row();
        r.setBackground(box(CARD, d == cur ? d.accent : LINE));
        r.setPadding(dp(12), dp(10), dp(6), dp(10));
        View dot = new View(this);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(d.accent);
        dot.setBackground(g);
        r.addView(dot, new LinearLayout.LayoutParams(dp(26), dp(26)));
        TextView n = text(d.name.isEmpty() ? "—" : d.name, 16, TEXT, false);
        n.setPadding(dp(12), 0, dp(8), 0);
        r.addView(n, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView x = text("✕", 16, DIM, false);
        x.setPadding(dp(14), dp(8), dp(14), dp(8));
        x.setOnClickListener(v -> new AlertDialog.Builder(this).setTitle(d.name)
                .setMessage(t("Delete it here? The copy in ZTE Themes stays.", "Видалити тут? Копія в програмі тем ZTE лишиться."))
                .setPositiveButton(t("Delete", "Видалити"), (a, w) -> {
                    new File(getFilesDir(), "wall_" + d.key + ".jpg").delete();
                    File[] own = ownDir(d).listFiles();
                    if (own != null) for (File f : own) f.delete();
                    ownDir(d).delete();
                    designs.remove(d);
                    shown = null;
                    if (designs.isEmpty()) add(); else if (d == cur) cur = designs.get(0);
                    loadWall();
                    save();
                    build();
                }).setNegativeButton(t("Cancel", "Скасувати"), null).show());
        r.addView(x);
        r.setOnClickListener(v -> { cur = d; shown = null; editTiles = false; loadWall(); save(); build(); });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        r.setLayoutParams(lp);
        return r;
    }

    // ---- building and installing

    void install() {
        if (busy || !needZte()) return;
        save();
        files(() -> {
            busy = true;
            refresh(false);
            Design d = cur;
            Bitmap w = wall;
            work(() -> {
                String err = null, id = null;
                try { id = make(d); } catch (Throwable e) { err = e.getClass().getSimpleName() + ": " + e.getMessage(); }
                String error = err, file = id;
                ui(() -> {
                    busy = false;
                    save();
                    build();
                    AlertDialog.Builder b = new AlertDialog.Builder(this);
                    if (error != null) { b.setTitle(t("Not built", "Не зібрано")).setMessage(error).setPositiveButton("OK", null).show(); return; }
                    b.setTitle(file).setMessage(t("Tap this name on the page that opens. Then come back and press Apply.",
                                    "Натисни цю назву на сторінці, що відкриється. Потім повернися й натисни «Застосувати»."))
                            .setPositiveButton(t("Open the page", "Відкрити сторінку"), (a, x) -> page(96)).show();
                });
            });
        });
    }

    // builds the zip, puts it into /sdcard/Theme, returns its name
    String make(Design c) throws Exception {
        ThemeBuilder.Design d = new ThemeBuilder.Design();
        String old = c.id;
        c.n++;
        // the file name is the theme's id: ASCII, no dots, and the import page skips names that start with ZT
        String slug = latin(c.name);
        if (slug.isEmpty() || slug.toUpperCase(Locale.ROOT).startsWith("ZT")) slug = "Theme" + (slug.isEmpty() ? "" : "_" + slug);
        d.id = slug + "_" + c.n;
        d.name = c.name.isEmpty() ? d.id : c.name;
        d.accent = c.accent;
        d.tiles = c.tiles;
        d.shape = Shapes.text(c.shape);
        d.shortcut = gradient(c.accent);
        d.status = c.status;
        d.inApps = c.inApps;
        d.images = Icons::recolour;
        byte[] zip = new Icons(getPackageManager()).zip(style(c), ownDir(c), new java.util.HashSet<>(c.keep));
        if (zip != null) d.extra.put(Icons.PATH, zip);
        Preview p = new Preview(this, 0);
        p.status = c.status;
        p.icons = sample;
        p.accent = c.accent; p.tiles = c.tiles != 0 ? c.tiles : c.accent; p.shape = c.shape; p.wallpaper = wall;
        int[] order = {1, 0, 2}; // preview02 is the cover
        for (int i = 0; i < 3; i++) d.extra.put("preview/preview0" + (i + 1) + ".jpg", p.jpeg(order[i]));
        File w = new File(getFilesDir(), "wall_" + c.key + ".jpg");
        if (w.exists()) d.extra.put("wallpaper/wallpaper1.jpg", bytes(w));
        File tmp = new File(getExternalFilesDir(null), "theme.zip");
        try (OutputStream o = new java.io.BufferedOutputStream(new FileOutputStream(tmp))) { ThemeBuilder.write(o, d, apps()); }

        String dir = "/sdcard/Theme", dst = dir + "/" + d.id + ".zip";
        if (allFiles()) {
            File f = new File(Environment.getExternalStorageDirectory(), "Theme");
            if (!f.isDirectory() && !f.mkdirs()) throw new java.io.IOException("/sdcard/Theme");
            try (InputStream in = new FileInputStream(tmp); OutputStream o = new FileOutputStream(new File(f, d.id + ".zip"))) {
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
            }
            if (!old.isEmpty() && !old.equals(d.id)) new File(f, old + ".zip").delete();
        } else {
            String r = Shell.run("mkdir -p " + dir + " && cp '" + tmp.getPath() + "' '" + dst + "' && echo copied"
                    + (old.isEmpty() || old.equals(d.id) ? "" : "; rm -f '" + dir + "/" + old + ".zip'"));
            if (!r.contains("copied")) throw new java.io.IOException(r);
        }
        tmp.delete();
        if (Shell.ready()) Shell.run("appops set " + ZTE + " MANAGE_EXTERNAL_STORAGE allow");
        c.id = d.id;
        return d.id;
    }

    // the resources of the installed apps a theme may recolour
    Map<String, Arsc.Table> apps() {
        Map<String, Arsc.Table> m = new LinkedHashMap<>();
        Arsc.Table zte = null;
        for (String f : new String[]{"/system/framework/framework-zte-res.apk", "/system_ext/framework/framework-zte-res.apk", "/product/framework/framework-zte-res.apk"})
            try { if (zte == null && new File(f).exists()) zte = Arsc.read(f); } catch (Throwable ignored) {}
        if (zte == null || zte.colors.isEmpty()) {
            zte = new Arsc.Table();
            for (String n : new String[]{"mfv_common_btn_txt_default", "mfv_common_btn_txt_pressed", "mfv_common_cb_on", "mfv_common_loading", "mfv_common_rb_on", "mfv_common_sel_on", "mfv_common_tf_fc"}) {
                List<Arsc.Variant> l = new ArrayList<>();
                l.add(new Arsc.Variant(Arsc.config(false, 0), new Arsc.Value(Arsc.ARGB8, 0xff0f87f7)));
                zte.colors.put(n, l);
            }
        }
        m.put("androidzte", zte);
        for (String p : ThemeBuilder.APPS) {
            try {
                ApplicationInfo a = getPackageManager().getApplicationInfo(p, 0);
                m.put(p, Arsc.read(a.publicSourceDir != null ? a.publicSourceDir : a.sourceDir));
            } catch (Throwable ignored) {} // not installed here, or unreadable
        }
        return m;
    }

    static byte[] bytes(File f) throws java.io.IOException {
        byte[] b = new byte[(int) f.length()];
        try (java.io.DataInputStream in = new java.io.DataInputStream(new FileInputStream(f))) { in.readFully(b); }
        return b;
    }

    static byte[] gradient(int c) {
        Bitmap b = Bitmap.createBitmap(216, 216, Bitmap.Config.ARGB_8888);
        Paint p = new Paint();
        p.setShader(new android.graphics.LinearGradient(0, 0, 216, 216, Preview.mix(c, 0xffffffff, .12f), Preview.mix(c, 0xff000000, .15f), android.graphics.Shader.TileMode.CLAMP));
        new Canvas(b).drawRect(0, 0, 216, 216, p);
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        b.compress(Bitmap.CompressFormat.PNG, 100, o);
        return o.toByteArray();
    }

    static String latin(String s) {
        String from = "абвгґдеєжзиіїйклмнопрстуфхцчшщьюяыэёъ";
        String[] to = {"a", "b", "v", "h", "g", "d", "e", "ie", "zh", "z", "y", "i", "i", "i", "k", "l", "m", "n", "o", "p", "r", "s", "t", "u", "f", "kh", "ts", "ch", "sh", "shch", "", "iu", "ia", "y", "e", "e", ""};
        StringBuilder b = new StringBuilder();
        for (char c : s.toCharArray()) {
            int i = from.indexOf(Character.toLowerCase(c));
            if (i < 0) { b.append(c); continue; }
            String x = to[i];
            b.append(Character.isUpperCase(c) && !x.isEmpty() ? Character.toUpperCase(x.charAt(0)) + x.substring(1) : x);
        }
        String r = b.toString().replaceAll("[^A-Za-z0-9]+", "_").replaceAll("^_+|_+$", "");
        return r.length() > 40 ? r.substring(0, 40) : r;
    }

    // ---- the ZTE Themes app

    long zteVersion() { try { return getPackageManager().getPackageInfo(ZTE, 0).getLongVersionCode(); } catch (Exception e) { return 0; } }

    boolean needZte() {
        if (zteVersion() >= 140000) return true;
        new AlertDialog.Builder(this).setTitle(t("Chinese ZTE Themes needed", "Потрібна китайська програма тем"))
                .setMessage(t("Install Theme_14.5 (145000) over the phone's own theme app first.", "Спершу встанови Theme_14.5 (145000) поверх заводської програми тем.")).setPositiveButton("OK", null).show();
        return false;
    }

    // its hidden pages: 96 = theme files in /sdcard/Theme (a tap imports one), 1 = imported themes
    void page(int type) {
        Intent i = new Intent("zte.mfv.intent.action.beauty.online").setComponent(new ComponentName(ZTE, ZTE + ".OnlineActivity"))
                .putExtra("Fragment_name", "IndividualFragment").putExtra("Fragment_tag", "BEAUTY_ITEM_LIST").putExtra("bean_type", type)
                .putExtra("bean_title", type == 96 ? t("Theme files", "Файли тем") : t("My themes", "Мої теми")).putExtra("from_type", "inner")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        try { startActivity(i); }
        catch (SecurityException e) { toast(t("No permission yet: install Nubia Themes again over itself", "Дозволу ще немає: установи Nubia Themes ще раз поверх себе")); }
        catch (Exception e) { toast(e.getClass().getSimpleName()); }
    }

    void stock() {
        Intent i = getPackageManager().getLaunchIntentForPackage(ZTE);
        try { if (i != null) startActivity(i); else startActivity(new Intent(Settings.ACTION_DISPLAY_SETTINGS)); } catch (Exception e) { toast(e.getClass().getSimpleName()); }
    }

    // ---- access

    boolean allFiles() { return Build.VERSION.SDK_INT >= 30 && Environment.isExternalStorageManager(); }

    // runs it when the app can write to /sdcard/Theme, otherwise asks for one of the two ways
    void files(Runnable r) {
        if (allFiles() || Shell.ready()) { r.run(); return; }
        AlertDialog.Builder b = new AlertDialog.Builder(this).setTitle(t("File access", "Доступ до файлів"))
                .setMessage(t("The theme has to be saved to the Theme folder. Allow access to files, then press the button again.",
                        "Тему треба зберегти в папку Theme. Дозволь доступ до файлів і натисни кнопку ще раз."))
                .setPositiveButton(t("Allow", "Дозволити"), (d, w) -> {
                    try { startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + getPackageName()))); }
                    catch (Exception e) { try { startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)); } catch (Exception x) { toast(x.getClass().getSimpleName()); } }
                });
        if (Shell.running()) b.setNeutralButton("Shizuku", (d, w) -> ask());
        b.show();
    }

    void shizuku(Runnable r) {
        if (Shell.ready()) r.run();
        else if (Shell.running()) { ask(); toast(t("Allow it and press again", "Дозволь і натисни ще раз")); }
        else toast(t("Start Shizuku first", "Спершу запусти Shizuku"));
    }

    void ask() { try { Shizuku.requestPermission(7); } catch (Throwable e) { toast(e.getClass().getSimpleName()); } }

    // ---- report

    void report() {
        ui(() -> toast(t("Reading…", "Читаю…")));
        StringBuilder s = new StringBuilder("Nubia Themes report\n" + Build.MODEL + " / " + Build.DISPLAY + "\nZTE Themes " + zteVersion() + ", theme " + cur.id + "\n");
        ThemeBuilder.Design d = new ThemeBuilder.Design();
        d.accent = cur.accent;
        Map<String, Arsc.Table> m = apps();
        s.append("\n## colours the theme changes\n");
        for (Map.Entry<String, Arsc.Table> a : m.entrySet()) {
            Arsc.Builder b = ThemeBuilder.colors(a.getValue(), a.getKey(), d);
            s.append(a.getKey()).append(' ').append(b.types.isEmpty() ? 0 : b.types.get("color").size()).append('/').append(a.getValue().colors.size()).append('\n');
        }
        s.append("\n## icons\nstyle ").append(cur.icons).append(' ').append(cur.pack).append(", status bar ").append(cur.status).append(", in apps ").append(cur.inApps).append('\n');
        if (Shell.ready()) s.append(Shell.run("getprop | grep -E 'sys.icon|theme_name|supprot_icon'; getprop ro.build.display.id; D=/data/resource-cache/cache/icon-cache/icon; ls -ldZ $D $D/icon; ls $D/icon | wc -l; ls -l $D/icon | head -12; "
                + "logcat -d 2>/dev/null | grep -iE 'IconPackHelper|multeme|unZip|icons_cur' | tail -30")).append('\n');
        Arsc.Table l = m.get(LAUNCHER);
        s.append("\n## launcher\n");
        if (l == null) s.append("not readable\n");
        else {
            Arsc.Builder b = ThemeBuilder.colors(l, LAUNCHER, d);
            java.util.Set<String> ours = b.types.isEmpty() ? new java.util.HashSet<>() : b.types.get("color").keySet();
            s.append("changed: ").append(ours).append("\nother saturated colours:");
            int n = 0;
            for (Map.Entry<String, List<Arsc.Variant>> e : l.colors.entrySet()) for (Arsc.Variant v : e.getValue()) {
                Integer c = l.resolve(v.value, v.night());
                if (c == null || ours.contains(e.getKey()) || n > 160) continue;
                float[] h = new float[3];
                Color.colorToHSV(c, h);
                if (h[0] < 170 || h[0] > 250 || h[1] < .35f || h[2] < .4f) continue;
                s.append(' ').append(e.getKey()).append(v.night() ? "(night)" : "").append('=').append(Integer.toHexString(c));
                n++;
            }
            s.append('\n');
        }
        if (Shell.ready()) {
            s.append("\n## applied\n").append(Shell.run("grep userID /data/resource-cache/theme/0_idmap.xml; T=$(ls -td /data/resource-cache/theme/*/ | head -1); ls -ldZ $T; ls $T/overlays | wc -l; "
                    + "ls -l $T/overlays/" + LAUNCHER + "; cmd overlay list --user 0 | grep -E '(launcher|systemui|settings)overLayZTE'; echo enabled: $(cmd overlay list --user 0 | grep -c '\\[x\\].*overLayZTE'); "
                    + "cmd overlay dump " + LAUNCHER + "overLayZTE | head -30"));
            String raw = Shell.run("logcat -d 2>/dev/null | grep -iE 'ThemeManagerUtils|ThemeService|idmap|asset path|Failed to open APK|overlay.*launcher' | grep -vE 'TaskThumbnailView|RecentsView|TYPE_SET_DISABLED' | tail -1500");
            Map<String, Integer> seen = new LinkedHashMap<>();
            for (String x : raw.split("\n")) {
                String k = x.length() > 31 ? x.substring(31) : x;
                if (k.length() > 260) k = k.substring(0, 260);
                Integer c = seen.get(k);
                seen.put(k, c == null ? 1 : c + 1);
            }
            List<String> lines = new ArrayList<>();
            for (Map.Entry<String, Integer> e : seen.entrySet()) lines.add((e.getValue() > 1 ? "[x" + e.getValue() + "] " : "") + e.getKey());
            s.append("\n\n## log\n");
            for (int i = Math.max(0, lines.size() - 80); i < lines.size(); i++) s.append(lines.get(i)).append('\n');
        } else s.append("\n(start Shizuku and allow Nubia Themes for the system's part)\n");
        ui(() -> {
            if (!Shell.ready() && Shell.running()) ask();
            ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("report", s));
            toast(t("Report copied", "Звіт скопійовано"));
        });
    }

    void saveLauncher() {
        String msg;
        try {
            String src = getPackageManager().getApplicationInfo(LAUNCHER, 0).publicSourceDir;
            if (allFiles()) {
                File f = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "zte_launcher.apk");
                try (InputStream in = new FileInputStream(src); OutputStream o = new FileOutputStream(f)) {
                    byte[] buf = new byte[65536];
                    int n;
                    while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
                }
                msg = "Download/zte_launcher.apk";
            } else msg = Shell.run("cp '" + src + "' /sdcard/Download/zte_launcher.apk && echo Download/zte_launcher.apk");
        } catch (Exception e) { msg = e.getClass().getSimpleName() + ": " + e.getMessage(); }
        String m = msg;
        ui(() -> toast(m));
    }

    // ---- wallpaper

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == PICK_ICON && res == RESULT_OK && data != null && data.getData() != null && pickFor != null) { ownIcon(data.getData(), pickFor); return; }
        if (req != PICK_WALL || res != RESULT_OK || data == null || data.getData() == null) return;
        Uri u = data.getData();
        File f = wallFile();
        int max = Math.max(getResources().getDisplayMetrics().heightPixels, 2400);
        work(() -> {
            try {
                Bitmap b = ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(), u), (dec, info, src) -> {
                    dec.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                    int h = info.getSize().getHeight(), w = info.getSize().getWidth();
                    if (h > max) dec.setTargetSize(Math.max(1, Math.round(w * (max / (float) h))), max);
                });
                try (OutputStream o = new FileOutputStream(f)) { b.compress(Bitmap.CompressFormat.JPEG, 93, o); }
                ui(() -> { loadWall(); refresh(false); });
            } catch (Throwable e) { ui(() -> toast(t("Could not read the picture", "Не вдалося прочитати картинку"))); }
        });
    }

    // ---- small things

    void work(Runnable r) { new Thread(r).start(); }
    void ui(Runnable r) { runOnUiThread(() -> { if (!isFinishing() && !isDestroyed()) r.run(); }); }

    LinearLayout row() {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        return r;
    }

    TextView text(String s, float size, int color, boolean bold) {
        TextView v = new TextView(this);
        v.setText(s);
        v.setTextSize(size);
        v.setTextColor(color);
        if (bold) v.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        return v;
    }

    void head(String s) {
        TextView v = text(s, 13, DIM, true);
        v.setPadding(0, dp(22), 0, dp(10));
        col.addView(v);
    }

    GradientDrawable box(int fill, int line) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(14));
        g.setStroke(dp(1.5f), line);
        return g;
    }

    TextView chip(String s, View.OnClickListener l) {
        TextView v = text(s, 14, TEXT, false);
        v.setPadding(dp(14), dp(10), dp(14), dp(10));
        v.setBackground(box(CARD, LINE));
        v.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = dp(8);
        v.setLayoutParams(lp);
        return v;
    }

    TextView button(String s, View.OnClickListener l) {
        TextView v = text(s, 16, TEXT, true);
        v.setGravity(Gravity.CENTER);
        v.setPadding(dp(12), dp(16), dp(12), dp(16));
        v.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(10);
        col.addView(v, lp);
        return v;
    }

    void tool(String title, String sub, View.OnClickListener l) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.VERTICAL);
        r.setPadding(dp(14), dp(12), dp(14), dp(12));
        r.setBackground(box(CARD, LINE));
        r.addView(text(title, 16, TEXT, false));
        r.addView(text(sub, 13, DIM, false));
        r.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        col.addView(r, lp);
    }

    abstract static class Watch implements TextWatcher {
        abstract void on(String s);
        @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
        @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
        @Override public void afterTextChanged(Editable e) { on(e.toString()); }
    }
}
