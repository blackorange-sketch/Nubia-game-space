package io.github.blackorange.themes;

import io.github.blackorange.themekit.Maml;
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
    static final int PICK_WALL = 1, PICK_ICON = 2, PICK_LOCK = 3, PICK_AOD = 4, PICK_THEME = 5, PICK_FONT = 6, PICK_VIDEO = 7, SET_LIVE = 8;
    static final int[] PRESETS = {0xff00bcd4, 0xff0f87f7, 0xff3f51b5, 0xff7e57c2, 0xffab47bc, 0xffe91e63, 0xffe53935, 0xfff4511e,
            0xfffb8c00, 0xfff9a825, 0xff7cb342, 0xff2e9e55, 0xff00897b, 0xff8d6e63, 0xff78909c, 0xfff2f3f5};

    static final class Design {
        String key = Long.toString(System.currentTimeMillis(), 36), name = "", shape = "squircle", id = "";
        int size = 100; // of app icons, percent
        final Map<String, Integer> knobs = new java.util.TreeMap<>(); // see Knobs; missing: 100
        int accent = PRESETS[0], tiles = 0, glyphs = 0, n = 0; // tiles, glyphs (one-colour app icons): 0 = as accent
        int opacity = 0, dim = -1; // panel tiles and the darkness behind them, percent; 0 and -1: as usual
        String clock = "";      // digits of the lock screen and AOD, see Digits
        boolean clockTint;      // they take the accent
        int clockSize = 100;
        String note = ""; // plate of notifications, see NoteLook
        int noteOpacity = 0;
        int[] noteTheme; // colours of the imported one
        int[] skin;      // how its panel is painted, see Skin
        String volume = "", clear = ""; // volume panel and the button that clears notifications, see VolumeLook
        int volumeOpacity = 0, slider = 0;
        boolean volumeClear; // no blur under the volume panel
        int[] clearTheme;
        boolean volumeIcons = true, bar = true; // signs of the imported theme there and in the navigation bar
        int sun = 0;     // signs on the brightness slider, from the imported theme
        String panel = ""; // look of the panel tiles
        String icons = "shape", pack = "", status = "", switches = "", aod = "", rest = "", tone = "", font = ""; // font: its name, the file is font_<key>
        boolean inApps = true, aodClock = true, parts = true; // parts: Settings icons and panel tiles of the imported theme
        int switchOn = 0;
        int read;               // by which reader it was imported: older ones knew less
        float lockBottom;       // lower edge of the clock its script draws, in shares of the screen
        boolean windows = true; // dialogs, menus and buttons of system apps in the colours of the theme
        boolean grounds = true; // the theme's pictures under the screens of system apps
        final java.util.Set<String> keep = new java.util.TreeSet<>(); // apps whose own icon stays
    }

    final List<Design> designs = new ArrayList<>();
    Design cur;
    int edit; // whose colour the sliders change: 0 accent, 1 panel tiles, 2 app icons
    boolean busy, updating;
    LinearLayout col;
    Preview[] previews;
    SeekBar[] hsv;
    EditText hex, name;
    TextView install, wallText;
    boolean applying; // the second half of the work behind the button
    LinearLayout rests, tones, looks, plates, clocks;
    SeekBar clockBar;
    TextView clockText;
    Bitmap[] digits;                 // of the clock chosen in this theme
    String digitsOf = "";
    SeekBar noteBar;
    TextView noteText;
    LinearLayout volumes, clears, barRow;
    TextView volumeText, volumeIcons, volumeBlur;
    SeekBar volumeBar;
    Bitmap[] extra = {}, extraRow = {}; // signs of the imported theme for the preview
    SeekBar opacity, dim;
    TextView opacityText, dimText;
    View restBox;
    LinearLayout shapes, list, styles, sets, toggles, aods;
    TextView aodText, aodClock;
    TextView fontText, fontView;
    TextView packText, ownText, inApps, parts;
    Bitmap[] bar = {};               // status bar of the imported theme
    String barOf = "";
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
        front = this;
        uk = Locale.getDefault().getLanguage().equals("uk");
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        icons = new Icons(getPackageManager());
        load();
        if (b != null) section = b.getString("section", "");
        LinearLayout all = new LinearLayout(this);
        all.setOrientation(LinearLayout.VERTICAL);
        all.setBackgroundColor(BG);
        head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setPadding(dp(16), dp(8), dp(16), 0);
        foot = row();
        ScrollView s = scroll = new ScrollView(this);
        s.setFillViewport(true);
        col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(16), dp(6), dp(16), dp(24));
        s.addView(col);
        all.addView(head);
        all.addView(s, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        all.addView(foot);
        footer();
        setContentView(all);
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
                d.accent = o.optInt("accent", PRESETS[0]); d.tiles = o.optInt("tiles"); d.size = o.optInt("size", 100);
                JSONObject q = o.optJSONObject("knobs");
                if (q != null) for (java.util.Iterator<String> i2 = q.keys(); i2.hasNext(); ) { String z = i2.next(); d.knobs.put(z, q.optInt(z, 100)); }
                d.panel = o.optString("panel"); d.note = o.optString("note"); d.clock = o.optString("clock"); d.clockTint = o.optBoolean("clockTint"); d.clockSize = o.optInt("clockSize", 100); d.noteOpacity = o.optInt("noteOpacity"); d.sun = o.optInt("sun");
                d.volume = o.optString("volume"); d.volumeOpacity = o.optInt("volumeOpacity"); d.volumeClear = o.optBoolean("volumeClear", d.volumeOpacity > 0 && d.volumeOpacity <= 20); d.slider = o.optInt("slider"); d.clear = o.optString("clear"); d.volumeIcons = o.optBoolean("volumeIcons", true); d.bar = o.optBoolean("bar", true);
                JSONArray ct = o.optJSONArray("clearTheme");
                if (ct != null && ct.length() == 2) d.clearTheme = new int[]{ct.optInt(0), ct.optInt(1)};
                JSONArray sk = o.optJSONArray("skin");
                if (sk != null && sk.length() == Skin.PARTS) { d.skin = new int[Skin.PARTS]; for (int j = 0; j < Skin.PARTS; j++) d.skin[j] = sk.optInt(j); }
                JSONArray nt = o.optJSONArray("noteTheme");
                if (nt != null && nt.length() == NoteLook.PARTS) { d.noteTheme = new int[NoteLook.PARTS]; for (int j = 0; j < NoteLook.PARTS; j++) d.noteTheme[j] = nt.optInt(j); } d.opacity = o.optInt("opacity"); d.dim = o.optInt("dim", -1); d.glyphs = o.optInt("glyphs"); d.tone = o.optString("tone"); d.n = o.optInt("n");
                d.icons = o.optString("icons"); d.pack = o.optString("pack"); d.status = o.optString("status"); d.inApps = o.optBoolean("inApps", true);
                d.switches = o.optString("switches"); d.rest = o.optString("rest"); d.aod = o.optString("aod"); d.aodClock = o.optBoolean("aodClock", true); d.parts = o.optBoolean("parts", true); d.switchOn = o.optInt("switchOn"); d.font = o.optString("font"); d.lockBottom = (float) o.optDouble("lockBottom", 0); d.grounds = o.optBoolean("grounds", true); d.windows = o.optBoolean("windows", true); d.read = o.optInt("read");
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
                    .put("accent", d.accent).put("tiles", d.tiles).put("size", d.size).put("knobs", new JSONObject(d.knobs)).put("panel", d.panel).put("note", d.note).put("clock", d.clock).put("clockTint", d.clockTint).put("clockSize", d.clockSize).put("noteOpacity", d.noteOpacity).put("sun", d.sun).put("skin", d.skin == null ? JSONObject.NULL : new JSONArray(d.skin)).put("noteTheme", d.noteTheme == null ? JSONObject.NULL : new JSONArray(d.noteTheme)).put("opacity", d.opacity).put("dim", d.dim).put("glyphs", d.glyphs).put("tone", d.tone).put("n", d.n)
                    .put("volume", d.volume).put("volumeOpacity", d.volumeOpacity).put("volumeClear", d.volumeClear).put("slider", d.slider).put("clear", d.clear).put("volumeIcons", d.volumeIcons).put("bar", d.bar).put("clearTheme", d.clearTheme == null ? JSONObject.NULL : new JSONArray(d.clearTheme))
                    .put("icons", d.icons).put("pack", d.pack).put("status", d.status).put("inApps", d.inApps).put("switches", d.switches).put("rest", d.rest).put("aod", d.aod).put("aodClock", d.aodClock).put("parts", d.parts).put("switchOn", d.switchOn).put("font", d.font).put("lockBottom", d.lockBottom).put("grounds", d.grounds).put("windows", d.windows).put("read", d.read).put("keep", new JSONArray(d.keep)));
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

    File file(Design d, String kind) { return new File(getFilesDir(), kind + "_" + d.key); } // wall_, lock_, aod_, aodgif_
    File lockFile() { return new File(getFilesDir(), "lock_" + cur.key + ".jpg"); }
    File wallFile() { return new File(getFilesDir(), "wall_" + cur.key + ".jpg"); }
    void loadWall() { // for the previews and the colours: half of a large one will do
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(wallFile().getPath(), o);
        o.inJustDecodeBounds = false;
        for (o.inSampleSize = 1; o.outWidth / (o.inSampleSize * 2) >= 600; ) o.inSampleSize *= 2;
        wall = wallFile().exists() ? BitmapFactory.decodeFile(wallFile().getPath(), o) : null;
    }

    @Override protected void onPause() { super.onPause(); save(); }

    // The process goes on while the moving wallpaper of a theme is up. What only this window needs is dropped soon after it is left,
    // and read again when it is back
    private final android.os.Handler later = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable light = this::lighten;
    private boolean asleep;
    static void giveBack() { new Thread(() -> { Runtime.getRuntime().gc(); Runtime.getRuntime().runFinalization(); Runtime.getRuntime().gc(); }).start(); }
    private void lighten() {
        if (busy || drawing) { later.postDelayed(light, 15000); return; }
        asleep = true;
        TABLES.clear();
        all = null;
        shown = null;
        sample = new Bitmap[0];
        wall = shot = null;
        shotOf = "";
        for (Preview p : previews) { p.wallpaper = p.shot = null; p.icons = sample; }
        new Thread(() -> { Runtime.getRuntime().gc(); Runtime.getRuntime().runFinalization(); Runtime.getRuntime().gc();
            android.os.Debug.MemoryInfo m = new android.os.Debug.MemoryInfo();
            android.os.Debug.getMemoryInfo(m);
            prefs().edit().putString("rest", m.getTotalPss() / 1024 + " (graphics " + m.getMemoryStat("summary.graphics") + " KB)").apply();
        }).start(); // pictures are given back with their objects
    }
    @Override protected void onStop() { super.onStop(); later.postDelayed(light, 15000); }
    @Override protected void onStart() {
        super.onStart();
        later.removeCallbacks(light);
        if (asleep) { asleep = false; loadWall(); refresh(false); }
    }
    @Override protected void onDestroy() {
        super.onDestroy();
        later.removeCallbacks(light);
        if (front == this) front = null;
        if (isFinishing() && !busy) TABLES.clear();
    }

    // ---- screen: a menu, and a page for each of its items

    String section = "";             // the page shown, "" = the menu
    final Phone phone = new Phone(this);
    final FontShop shop = new FontShop(this);
    LinearLayout head, foot;         // above and below what scrolls
    ScrollView scroll;
    int menuAt;                      // where the menu was scrolled to
    View pickBox;
    final Map<String, SeekBar> knobs = new java.util.HashMap<>();
    final Map<String, TextView> knobTexts = new java.util.HashMap<>();
    SeekBar sizeBar;
    TextView sizeText;

    void go(String s) {
        if (section.isEmpty()) menuAt = scroll.getScrollY();
        section = s;
        save();
        build();
        int y = s.isEmpty() ? menuAt : 0;
        scroll.post(() -> scroll.scrollTo(0, y));
    }

    @Override public void onBackPressed() { if (section.isEmpty()) super.onBackPressed(); else go(section.equals("fonts") ? "font" : ""); }

    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); b.putString("section", section); }

    void build() {
        updating = true;
        head.removeAllViews();
        col.removeAllViews();
        hsv = null; hex = null; pickBox = null; shapes = styles = tones = rests = looks = plates = clocks = sets = toggles = aods = list = volumes = clears = barRow = null;
        opacity = dim = sizeBar = noteBar = clockBar = volumeBar = null; volumeIcons = volumeText = volumeBlur = null; wallText = fontText = null; fontView = null; inApps = parts = null;
        knobs.clear();
        knobTexts.clear();
        previews = new Preview[0];
        edit = 0;
        switch (section) {
            case "colour": top(t("Colours", "Кольори")); show(0, 0, 0, 1, 2); colourPage(); break;
            case "icons": top(t("App icons", "Значки програм")); show(.9f, 0, 68, 0); edit = 2; iconPage(); break;
            case "panel": top(t("Panel", "Шторка")); show(.62f, 14, 102, 1); edit = 1; panelPage(); break;
            case "notes": top(t("Notifications", "Сповіщення")); show(1, 0, 62, 3); notesPage(); break;
            case "volume": top(t("Volume and buttons", "Гучність і кнопки")); show(1, 0, 62, 5); edit = 3; volumePage(); break;
            case "status": top(t("Status bar", "Рядок стану")); show(1, 0, 22, 2); statusPage(); break;
            case "settings": top(t("Settings and switches", "Налаштування й перемикачі")); show(.72f, 24, 90, 2); settingsPage(); break;
            case "wall": top(t("Wallpaper", "Шпалери")); show(.34f, 0, 0, 0); wallPage(); break;
            case "motion": top(t("Transition from AOD", "Перехід з AOD")); motionPage(); break;
            case "aod": top("Always-on display"); aodPage(); break;
            case "lock": top(t("Lock screen", "Екран блокування")); show(.6f, 0, 100, 4); lockPage(); break;
            case "font": top(t("Font", "Шрифт")); fontPage(); break;
            case "fonts": top(t("Font catalogue", "Каталог шрифтів")); shop.page(); break;
            case "saved": top(t("My themes", "Мої теми")); savedPage(); break;
            case "phone": top(t("Themes of the phone", "Теми телефону")); phone.themes(); break;
            case "sounds": top(t("Sounds", "Звуки")); phone.sounds(); break;
            case "tools": top(t("Tools", "Інструменти")); toolsPage(); break;
            default: section = ""; menu();
        }
        updating = false;
        foot.setVisibility(section.equals("phone") || section.equals("sounds") || section.equals("fonts") ? View.GONE : View.VISIBLE); // nothing of the open theme there
        refresh(true);
    }

    void top(String s) {
        LinearLayout r = row();
        TextView back = text("‹", 34, TEXT, false);
        back.setPadding(0, 0, dp(16), dp(6));
        back.setContentDescription(t("Back", "Назад"));
        back.setOnClickListener(x -> onBackPressed());
        r.addView(back);
        r.addView(text(s, 21, TEXT, true), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        if (java.util.Arrays.asList("colour", "icons", "panel", "notes", "volume", "status", "settings", "lock").contains(section)) {
            TextView z = text(t("Reset", "Скинути"), 14, DIM, false);
            z.setPadding(dp(12), dp(10), 0, dp(10));
            z.setOnClickListener(x -> new AlertDialog.Builder(this).setTitle(s).setMessage(t("Put this page back to the usual values?", "Повернути цю сторінку до звичайних значень?"))
                    .setPositiveButton(t("Reset", "Скинути"), (a, w) -> { reset(); save(); build(); }).setNegativeButton(t("Cancel", "Скасувати"), null).show());
            r.addView(z);
        }
        head.addView(r);
    }

    void reset() {
        Design n = new Design();
        switch (section) {
            case "colour": cur.accent = n.accent; break;
            case "icons": cur.icons = n.icons; cur.pack = ""; cur.shape = n.shape; cur.tone = ""; cur.rest = ""; cur.glyphs = 0; cur.size = 100; break;
            case "panel": cur.panel = ""; cur.opacity = 0; cur.dim = -1; cur.tiles = 0; for (String k : new String[]{"round", "label", "clock", "blur"}) cur.knobs.remove(k); break;
            case "notes": cur.knobs.remove("notes"); cur.note = ""; cur.noteOpacity = 0; break;
            case "volume": cur.knobs.remove("vwide"); cur.volume = cur.clear = ""; cur.volumeOpacity = cur.slider = 0; cur.volumeClear = false; cur.volumeIcons = cur.bar = true; break;
            case "status": cur.status = ""; cur.knobs.remove("sclock"); cur.knobs.remove("sicon"); break;
            case "lock": cur.clock = ""; if (cur.aod.equals("digits")) cur.aod = ""; cur.clockTint = false; cur.clockSize = 100; break;
            case "settings": cur.switches = ""; cur.switchOn = 0; cur.inApps = cur.parts = cur.grounds = cur.windows = true; break;
        }
    }

    // the preview stays in sight above the settings. width: its share of the screen; from, span: the part shown, in hundredths of the width
    void show(float width, int from, int span, int... pages) {
        LinearLayout r = row();
        r.setGravity(Gravity.CENTER);
        r.setPadding(0, dp(8), 0, dp(10));
        previews = new Preview[pages.length];
        int w = getResources().getDisplayMetrics().widthPixels - dp(32), one = width > 0 ? Math.round(w * width) : Math.min(dp(96), (w - dp(24)) / 3);
        for (int i = 0; i < pages.length; i++) {
            previews[i] = new Preview(this, pages[i]);
            previews[i].from = from;
            previews[i].span = span;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(one, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) lp.leftMargin = dp(12);
            r.addView(previews[i], lp);
        }
        head.addView(r);
    }

    void note(String s) {
        TextView v = text(s, 13, DIM, false);
        v.setPadding(0, dp(8), 0, 0);
        col.addView(v);
    }

    void menu() {
        col.addView(text("Nubia Themes", 28, TEXT, true));
        long v = 0;
        try { v = getPackageManager().getPackageInfo(ADAPTER, 0).getLongVersionCode(); } catch (Exception ignored) {}
        if (v != ADAPTER_VERSION) {
            TextView w = text(t("This phone has another version of ZTE's theme service (" + v + "), so themes cannot be applied from here, only built.",
                    "У цьому телефоні інша версія служби тем ZTE (" + v + "), тому застосувати тему звідси не вийде, лише зібрати файл."), 14, 0xffffc107, false);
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
            String to = i == 0 ? "icons" : i == 1 ? "panel" : "settings";
            previews[i].setOnClickListener(x -> go(to));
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
        LinearLayout top = row();
        top.setPadding(0, dp(8), 0, 0);
        top.addView(chip(t("Import a theme", "Імпорт теми"), x -> importHelp()));
        top.addView(chip(t("Ready themes", "Готові теми"), x -> readyList()));
        col.addView(top);

        if (cur.read < READER && partsDir(cur).isDirectory()) note(t("This theme was imported by an older version. Import its file once more: the lock screen, moving wallpaper and backgrounds are read now too.", "Цю тему імпортовано старішою версією. Імпортуй її файл ще раз: тепер читаються ще й екран блокування, рухомі шпалери й тло."));
        head(t("LOOK", "ВИГЛЯД"));
        item("colour", 0xffef5da8, t("Colours", "Кольори"), String.format(Locale.ROOT, "#%06X", cur.accent & 0xffffff) + (wall != null ? t(", or from the wallpaper", ", або зі шпалер") : ""));
        item("icons", 0xff5b8def, t("App icons", "Значки програм"), styleName(cur.icons) + (cur.size != 100 ? ", " + cur.size + " %" : ""));
        item("panel", 0xff36b37e, t("Panel", "Шторка"), lookName(cur.panel) + t(" tiles, size, blur", " плитки, розміри, розмиття"));
        item("notes", 0xffff8a4c, t("Notifications", "Сповіщення"), noteName(cur.note) + t(" plate, corners ", " підкладка, кути ") + Knobs.get(cur.knobs, "notes") + " %");
        item("volume", 0xffe0607a, t("Volume and buttons", "Гучність і кнопки"), t("Volume panel, navigation, clearing", "Гучність, навігація, очищення сповіщень"));
        item("status", 0xff8f7cf7, t("Status bar", "Рядок стану"), t("Icons, sizes, hiding, seconds", "Значки, розміри, приховати зайве, секунди"));
        item("settings", 0xff8792a2, t("Settings and switches", "Налаштування й перемикачі"), t("Inside system apps", "У системних додатках"));
        head(t("SCREENS AND FONT", "ЕКРАНИ Й ШРИФТ"));
        item("wall", 0xff2bb3c0, t("Wallpaper", "Шпалери"), wall == null && !lockFile().exists() ? t("The current ones stay", "Лишаються теперішні") : t("Chosen", "Вибрано"));
        item("lock", 0xff6a7cf0, t("Lock screen", "Екран блокування"), t("Clock: ", "Годинник: ") + clockName(cur.clock).toLowerCase(Locale.getDefault()));
        item("aod", 0xff515c6b, "Always-on display", cur.aod.isEmpty() ? t("Not chosen", "Не вибрано") : t("Chosen", "Вибрано"));
        item("motion", 0xffc75bd6, t("Transition from AOD", "Перехід з AOD"), t("Live and super wallpapers", "Живі та супершпалери"));
        item("font", 0xffd9a441, t("Font", "Шрифт"), cur.font.isEmpty() ? t("The phone's own", "Стоковий") : cur.font);
        item("sounds", 0xffd0654f, t("Sounds", "Звуки"), t("Ringtone, notifications, alarm", "Дзвінок, сповіщення, будильник"));
        if (!rest().isEmpty()) tool(t("Set the rest of the theme", "Поставити решту з теми"), t("After applying it: ", "Після застосування: ") + android.text.TextUtils.join(", ", rest()), x -> setRest());
        head(t("MANAGE", "КЕРУВАННЯ"));
        item("saved", 0xff4c9be8, t("My themes", "Мої теми"), t("Saved: ", "Збережено: ") + designs.size());
        item("phone", 0xff3f9d8a, t("Themes of the phone", "Теми телефону"), t("Stock, built in, ZTE files", "Заводська, вбудовані, файли ZTE"));
        item("tools", 0xff7a8450, t("Tools", "Інструменти"), t("Launcher, file, report", "Лаунчер, файл, звіт"));
        note(t("Apply builds the theme and sets it at once. Without the button: Tools, Only build the file.",
                "«Застосувати» збирає тему й одразу ставить її. Лише файл, без встановлення: Інструменти."));
    }

    void item(String key, int colour, String title, String sub) {
        LinearLayout r = row();
        r.setPadding(dp(12), dp(11), dp(14), dp(11));
        GradientDrawable g = box(CARD, CARD);
        g.setCornerRadius(dp(18));
        r.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x22ffffff), g, null));
        r.addView(new MenuIcon(this, key, colour), new LinearLayout.LayoutParams(dp(42), dp(42)));
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(14), 0, dp(8), 0);
        c.addView(text(title, 16, TEXT, false));
        TextView s = text(sub, 13, DIM, false);
        s.setSingleLine(true);
        s.setEllipsize(android.text.TextUtils.TruncateAt.END);
        c.addView(s);
        r.addView(c, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        r.addView(text("›", 22, DIM, false));
        r.setOnClickListener(x -> go(key));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        col.addView(r, lp);
    }

    // ---- pages

    HorizontalScrollView strip(LinearLayout in) {
        HorizontalScrollView h = new HorizontalScrollView(this);
        h.setHorizontalScrollBarEnabled(false);
        h.addView(in);
        return h;
    }

    void dots(LinearLayout to, int[] colours) {
        for (int c : colours) {
            View o = new View(this);
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(c);
            o.setBackground(g);
            o.setOnClickListener(x -> { set(c); refresh(true); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(40), dp(40));
            lp.rightMargin = dp(10);
            to.addView(o, lp);
        }
    }

    // the colour named by "edit": ready ones in sight, sliders and the code behind a button
    View picker(LinearLayout into) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        LinearLayout pr = row();
        dots(pr, PRESETS);
        box.addView(strip(pr));
        LinearLayout more = new LinearLayout(this);
        more.setOrientation(LinearLayout.VERTICAL);
        more.setVisibility(prefs().getBoolean("exact", false) ? View.VISIBLE : View.GONE);
        LinearLayout bar = row();
        bar.setPadding(0, dp(12), 0, 0);
        TextView toggle = chip("", null);
        Runnable name = () -> toggle.setText(t("Exact colour ", "Точний колір ") + (more.getVisibility() == View.VISIBLE ? "▴" : "▾"));
        name.run();
        toggle.setOnClickListener(x -> {
            boolean open = more.getVisibility() != View.VISIBLE;
            more.setVisibility(open ? View.VISIBLE : View.GONE);
            prefs().edit().putBoolean("exact", open).apply();
            name.run();
        });
        bar.addView(toggle);
        if (edit > 0) bar.addView(chip(t("Same as accent", "Як акцент"), x -> { if (edit == 3) cur.slider = 0; else if (edit == 2) cur.glyphs = 0; else cur.tiles = 0; refresh(true); }));
        box.addView(bar);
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
            more.addView(r);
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
        more.addView(hr);
        box.addView(more);
        into.addView(box);
        return box;
    }

    void colourPage() {
        head(t("ACCENT", "АКЦЕНТ"));
        picker(col);
        head(t("FROM THE WALLPAPER", "ЗІ ШПАЛЕР"));
        int[] p = wall == null ? new int[0] : Importer.palette(wall);
        if (p.length == 0) note(wall == null ? t("Choose a wallpaper in this theme, and its colours will be here.", "Вибери шпалери в цій темі, і тут будуть їхні кольори.") : t("The wallpaper has no lively colours.", "У шпалерах немає яскравих кольорів."));
        else { LinearLayout r = row(); dots(r, p); col.addView(strip(r)); }
        note(t("The colour of the panel tiles and of one-colour icons is set on their own pages; until then it follows the accent.", "Колір плиток шторки й однотонних значків вибирається на їхніх сторінках, а доти він як акцент."));
    }

    void iconPage() {
        head(t("STYLE", "СТИЛЬ"));
        styles = row();
        col.addView(strip(styles));
        tones = row();
        tones.setPadding(0, dp(8), 0, 0);
        col.addView(strip(tones));
        packText = text("", 13, DIM, false);
        packText.setPadding(0, dp(8), 0, 0);
        col.addView(packText);
        LinearLayout pb = new LinearLayout(this);
        pb.setOrientation(LinearLayout.VERTICAL);
        TextView pt = text(t("Colour of the icons", "Колір значків"), 14, TEXT, false);
        pt.setPadding(0, dp(14), 0, dp(10));
        pb.addView(pt);
        picker(pb);
        pickBox = pb;
        col.addView(pb);
        head(t("SHAPE", "ФОРМА"));
        shapes = row();
        col.addView(shapes);
        sizeText = text("", 13, DIM, false);
        sizeBar = percent(sizeText, 70, 110, q -> cur.size = q);
        LinearLayout rb = new LinearLayout(this);
        rb.setOrientation(LinearLayout.VERTICAL);
        TextView rt = text(t("Apps it has no icon for:", "Програми, яких там немає:"), 14, TEXT, false);
        rt.setPadding(0, dp(14), 0, dp(8));
        rb.addView(rt);
        rests = row();
        rb.addView(strip(rests));
        restBox = rb;
        col.addView(rb);
        head(t("SINGLE APPS", "ОКРЕМІ ПРОГРАМИ"));
        LinearLayout or = row();
        ownText = text("", 14, DIM, false);
        or.addView(ownText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        or.addView(chip(t("Choose", "Вибрати"), x -> appList()));
        col.addView(or);
    }

    void panelPage() {
        head(t("TILES", "ПЛИТКИ"));
        looks = row();
        col.addView(strip(looks));
        TextView pt = text(t("Their colour; on white tiles, that of the signs", "Їхній колір, а на білих плитках колір знаків"), 13, DIM, false);
        pt.setPadding(0, dp(14), 0, dp(10));
        col.addView(pt);
        picker(col);
        opacityText = text("", 13, DIM, false);
        opacity = percent(opacityText, 20, 100, q -> cur.opacity = q);
        knob("round");
        head(t("TEXT", "ТЕКСТ"));
        knob("label");
        knob("clock");
        head(t("BEHIND THE PANEL", "ФОН ЗА ШТОРКОЮ"));
        dimText = text("", 13, DIM, false);
        dim = percent(dimText, 0, 80, q -> cur.dim = q);
        knob("blur");
        note(t("The background is shared with notifications and changes after a reboot.", "Фон спільний зі сповіщеннями й міняється після перезавантаження."));
    }

    void notesPage() {
        head(t("PLATE", "ПІДКЛАДКА"));
        plates = row();
        col.addView(strip(plates));
        noteText = text("", 13, DIM, false);
        noteBar = percent(noteText, 5, 100, q -> cur.noteOpacity = q);
        knob("notes");
        note(t("Takes effect when the theme is applied; restart the phone if the old look stays. Notifications that pop up over apps keep the phone's own plate.",
                "Діє після застосування теми; якщо лишився старий вигляд, перезавантаж телефон. Спливні сповіщення поверх програм лишаються зі стоковою підкладкою."));
    }

    String volumeName(String k) { return k.isEmpty() ? t("Light", "Світла") : k.equals(VolumeLook.DARK) ? t("Dark", "Темна") : t("Glass", "Скляна"); }

    void volumePage() {
        head(t("VOLUME PANEL", "ПАНЕЛЬ ГУЧНОСТІ"));
        volumes = row();
        col.addView(strip(volumes));
        volumeText = text("", 13, DIM, false);
        volumeBar = percent(volumeText, 5, 100, q -> cur.volumeOpacity = q);
        volumeBlur = chip("", x -> { cur.volumeClear = !cur.volumeClear; refresh(false); });
        knob("vwide");
        volumeIcons = chip("", x -> { cur.volumeIcons = !cur.volumeIcons; refresh(false); });
        LinearLayout vr = row();
        vr.setPadding(0, dp(10), 0, 0);
        vr.addView(volumeBlur);
        vr.addView(volumeIcons);
        col.addView(vr);
        TextView pt = text(t("Colour of the slider", "Колір повзунка"), 14, TEXT, false);
        pt.setPadding(0, dp(14), 0, dp(10));
        col.addView(pt);
        picker(col);
        head(t("CLEAR NOTIFICATIONS", "ОЧИЩЕННЯ СПОВІЩЕНЬ"));
        clears = row();
        col.addView(strip(clears));
        head(t("NAVIGATION BUTTONS", "КНОПКИ НАВІГАЦІЇ"));
        barRow = row();
        col.addView(barRow);
        note(t("Seen only when the phone is set to buttons, not gestures. Themes imported before this update must be imported again to bring their signs.",
                "Видно, лише якщо в телефоні ввімкнено кнопки, а не жести. Теми, імпортовані до цього оновлення, треба імпортувати ще раз, щоб узяти з них ці значки."));
    }

    void volumeViews() {
        volumes.removeAllViews();
        for (String k : new String[]{"", VolumeLook.DARK, VolumeLook.GLASS}) {
            TextView c = chip(volumeName(k), x -> { cur.volume = k; cur.volumeOpacity = 0; refresh(false); });
            c.setBackground(box(CARD, k.equals(cur.volume) ? cur.accent : LINE));
            volumes.addView(c);
        }
        int v = cur.volumeOpacity > 0 ? cur.volumeOpacity : VolumeLook.solid(cur.volume);
        volumeBar.setMax(VolumeLook.most(cur.volume) - 5);
        volumeBar.setProgress(v - 5);
        volumeText.setText(t("Opacity: ", "Непрозорість: ") + v + " %");
        volumeBlur.setText((cur.volumeClear ? "" : "✓ ") + t("Blur under the panel", "Розмиття під панеллю"));
        volumeBlur.setBackground(box(CARD, cur.volumeClear ? LINE : cur.accent));
        volumeIcons.setVisibility(Extras.hasVolume(partsDir(cur)) ? View.VISIBLE : View.GONE);
        volumeIcons.setText((cur.volumeIcons ? "✓ " : "") + t("Signs of the theme", "Значки з теми"));
        volumeIcons.setBackground(box(CARD, cur.volumeIcons ? cur.accent : LINE));
        clears.removeAllViews();
        for (String k : new String[]{"", VolumeLook.THEME, VolumeLook.GLASS, VolumeLook.TINT}) {
            if (k.equals(VolumeLook.THEME) && cur.clearTheme == null) continue;
            TextView c = chip(k.isEmpty() ? t("Phone's own", "Стокова") : k.equals(VolumeLook.THEME) ? t("From the theme", "З теми") : k.equals(VolumeLook.GLASS) ? t("Glass", "Скляна") : t("In the accent", "В акценті"), x -> { cur.clear = k; refresh(false); });
            c.setBackground(box(CARD, k.equals(cur.clear) ? cur.accent : LINE));
            clears.addView(c);
        }
        barRow.removeAllViews();
        if (Extras.has(partsDir(cur), "nav_")) for (boolean own : new boolean[]{false, true}) {
            TextView c = chip(own ? t("From the theme", "З теми") : t("Phone's own", "Стокові"), x -> { cur.bar = own; refresh(false); });
            c.setBackground(box(CARD, own == cur.bar ? cur.accent : LINE));
            barRow.addView(c);
        } else barRow.addView(text(t("This theme has none of its own.", "У цій темі своїх немає."), 13, DIM, false));
    }

    void statusPage() {
        head(t("ICONS", "ЗНАЧКИ"));
        sets = row();
        col.addView(sets);
        knob("sicon");
        knob("sclock");
        head(t("SHOW", "ПОКАЗУВАТИ"));
        note(t("At once, without building the theme. Needs Shizuku.", "Діє одразу, без збирання теми. Потрібен Shizuku."));
        LinearLayout at = new LinearLayout(this);
        at.setOrientation(LinearLayout.VERTICAL);
        at.setPadding(0, dp(10), 0, 0);
        col.addView(at);
        if (!Shell.ready()) { LinearLayout r = row(); r.addView(chip(t("Connect Shizuku", "Підключити Shizuku"), x -> shizuku(this::build))); at.addView(r); return; }
        work(() -> { // the phone's own state, not the theme's
            String hidden = Shell.run("settings get secure " + HIDDEN), sec = Shell.run("settings get secure clock_seconds");
            ui(() -> { if (section.equals("status")) hiding(at, hidden, sec.equals("1")); });
        });
    }

    static final String HIDDEN = "status_bar_keys_close"; // ZTE's name for the list Android calls icon_blacklist

    void hiding(LinearLayout at, String hidden, boolean seconds) {
        at.removeAllViews();
        java.util.Set<String> off = new java.util.LinkedHashSet<>();
        if (hidden.isEmpty() || hidden.equals("null")) off.add("rotate"); else for (String s : hidden.split(";")) if (!s.trim().isEmpty()) off.add(s.trim());
        String[][] all = {{"clock_seconds", t("Seconds in the clock", "Секунди в годиннику")}, {"alarm_clock", t("Alarm", "Будильник")}, {"bluetooth", "Bluetooth"}, {"location", t("Location", "Геодані")}, {"nfc", "NFC"},
                {"headset", t("Headphones", "Навушники")}, {"vpn", "VPN"}, {"hotspot", t("Hotspot", "Точка доступу")}, {"volume,mute", t("Silent, vibration", "Тихий, вібрація")}, {"zen", t("Do not disturb", "Не турбувати")}, {"rotate", t("Rotation", "Автоповорот")}};
        LinearLayout r = null;
        for (int i = 0; i < all.length; i++) {
            String key = all[i][0];
            boolean sec = i == 0, on = sec ? seconds : !off.contains(key.split(",")[0]);
            if (i % 2 == 0) { r = row(); r.setPadding(0, 0, 0, dp(8)); at.addView(r); }
            TextView c = chip((on ? "✓ " : "") + all[i][1], x -> work(() -> {
                String out;
                if (sec) out = Shell.run("settings put secure clock_seconds " + (on ? 0 : 1));
                else {
                    java.util.Set<String> n = new java.util.LinkedHashSet<>(off);
                    for (String k : key.split(",")) if (on) n.add(k); else n.remove(k);
                    out = Shell.run("settings put secure " + HIDDEN + " '" + (n.isEmpty() ? ";" : android.text.TextUtils.join(";", n)) + "'");
                }
                String h = Shell.run("settings get secure " + HIDDEN), z = Shell.run("settings get secure clock_seconds");
                ui(() -> { if (!out.isEmpty()) toast(out); if (section.equals("status") && at.isAttachedToWindow()) hiding(at, h, z.equals("1")); });
            }));
            c.setBackground(box(CARD, on ? cur.accent : LINE));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            if (i % 2 == 0) lp.rightMargin = dp(8);
            r.addView(c, lp);
        }
        if (all.length % 2 == 1) r.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        LinearLayout z = row();
        z.addView(chip(t("As from the factory", "Як із заводу"), x -> work(() -> { Shell.run("settings delete secure " + HIDDEN + "; settings delete secure clock_seconds"); ui(() -> { if (section.equals("status") && at.isAttachedToWindow()) hiding(at, "", false); }); })));
        at.addView(z);
    }

    void settingsPage() {
        head(t("SWITCHES", "ПЕРЕМИКАЧІ"));
        toggles = row();
        col.addView(toggles);
        head(t("INSIDE SYSTEM APPS", "У СИСТЕМНИХ ДОДАТКАХ"));
        inApps = chip("", x -> { cur.inApps = !cur.inApps; refresh(false); });
        col.addView(inApps);
        parts = chip("", x -> { cur.parts = !cur.parts; refresh(false); });
        col.addView(parts);
        ((LinearLayout.LayoutParams) parts.getLayoutParams()).topMargin = dp(8);
        TextView win = chip((cur.windows ? "✓ " : "") + t("Dialogs, menus and buttons in the colours of the theme", "Вікна, меню й кнопки в кольорах теми"), null);
        win.setBackground(box(CARD, cur.windows ? cur.accent : LINE));
        win.setOnClickListener(x -> { cur.windows = !cur.windows; save(); build(); });
        col.addView(win);
        ((LinearLayout.LayoutParams) win.getLayoutParams()).topMargin = dp(8);
        if (Grounds.has(partsDir(cur))) {
            TextView g = chip((cur.grounds ? "✓ " : "") + t("Backgrounds of the theme under the screens", "Тло з теми під екранами"), null);
            g.setBackground(box(CARD, cur.grounds ? cur.accent : LINE));
            g.setOnClickListener(x -> { cur.grounds = !cur.grounds; save(); build(); });
            col.addView(g);
            ((LinearLayout.LayoutParams) g.getLayoutParams()).topMargin = dp(8);
            if (!Grounds.file(partsDir(cur), Grounds.BG, false).exists()) note(t("The pictures of this theme are dark: they are seen in the dark mode.", "Картинки цієї теми темні: їх видно в темному режимі."));
        }
    }

    String clockName(String k) { return k.equals(Digits.SCRIPT) ? t("As in the theme", "Як у темі") : k.isEmpty() ? t("Phone's own", "Стоковий") : k.equals(Digits.THEME) ? t("Digits of the theme", "Цифри теми") : t("In the chosen font", "Вибраним шрифтом"); }

    void lockPage() {
        head(t("CLOCK", "ГОДИННИК"));
        clocks = row();
        col.addView(strip(clocks));
        clockText = text("", 13, DIM, false);
        clockBar = percent(clockText, 60, 130, q -> cur.clockSize = q);
        LinearLayout r = row();
        r.setPadding(0, dp(12), 0, 0);
        r.addView(chip(t("Set now", "Поставити"), x -> { if (cur.clock.isEmpty()) toast(t("Choose the digits first", "Спершу вибери цифри")); else shizuku(() -> { clockAfter = true; apply(); }); }));
        r.addView(chip(t("Previous", "Повернути"), x -> shizuku(() -> work(() -> { String m = setClock(false); ui(() -> toast(m)); }))));
        col.addView(r);
        if (scripted(cur) || file(cur, SCRIPTS[2]).exists()) {
            head(t("DRAWN BY THE THEME", "МАЛЮЄ САМА ТЕМА"));
            LinearLayout sr = row();
            if (scripted(cur)) sr.addView(chip(t("Live wallpaper", "Живі шпалери"), x -> { Design d = cur; work(() -> { if (toScripts(d)) ui(() -> live(ScriptWallpaper.class)); }); }));
            if (file(cur, SCRIPTS[2]).exists()) sr.addView(chip(t("Clock widget", "Віджет годинника"), x -> widget()));
            sr.addView(chip(t("Weather: ", "Погода: ") + (Weather.town(this).isEmpty() ? t("choose a town", "вибрати місто") : Weather.town(this)), x -> town()));
            col.addView(strip(sr));
            note(t("First apply the theme with the clock As in the theme, otherwise two clocks will be seen.", "Спершу застосуй тему з годинником «Як у темі», інакше буде видно два годинники."));
        }
        head(t("CLOCKS OF THE PHONE", "ГОДИННИКИ ТЕЛЕФОНУ"));
        LinearLayout pc = row();
        String[] names = {t("In a row", "У рядок"), t("Cut out", "Вирізаний"), null, t("Vertical", "Вертикальний"), t("Usual", "Звичайний"), t("Hands 1", "Стрілки 1"), t("Hands 2", "Стрілки 2"), t("Hands 3", "Стрілки 3"), t("Hands 4", "Стрілки 4"), t("Hands 5", "Стрілки 5")};
        for (int i = 0; i < names.length; i++) {
            int k = i;
            if (names[i] != null) pc.addView(chip(names[i], x -> shizuku(() -> work(() -> {
                Shell.run("settings put system clock_style_index " + k);
                boolean ok = Shell.run("settings get system clock_style_index").equals("" + k);
                if (ok) prefs().edit().remove("clockOld").apply(); // chosen by hand: there is nothing older to go back to
                ui(() -> toast(ok ? t("Set", "Поставлено") : t("The system did not take it", "Система не прийняла")));
            }))));
        }
        col.addView(strip(pc));
        note(t("The digits are part of the theme. Set now applies the theme and puts up this clock; a new size is seen some seconds later. Hours and minutes stand in two rows, as in ZTE's own clock made of pictures. The place, weather and widgets of Xiaomi's lock screen cannot be moved over.",
                "Цифри входять у тему. «Поставити» застосовує тему й ставить цей годинник; новий розмір видно за кілька секунд. Години й хвилини стоять у два рядки, бо так влаштований картинковий годинник ZTE. Розташування, погоду й віджети з блокування Xiaomi перенести не можна."));
    }

    volatile boolean clockAfter; // the apply under way must also put up the clock
    String clockLog = "";

    // the clock of pictures instead of the one chosen in the phone's settings, and back
    String setClock(boolean on) {
        String key = "clock_style_index", was = Shell.run("settings get system " + key);
        if (!was.matches("null|-?\\d+")) return was;
        prefs().edit().putBoolean("clockHidden", on && cur.clock.equals(Digits.SCRIPT)).apply();
        if (on) {
            if (!prefs().contains("clockOld")) prefs().edit().putString("clockOld", was).apply();
            // SystemUI measures the clock when it puts it up, so one that stands already is taken down first: a new size shows at once
            // After a theme it is busy for seconds and would see only the last value, so wait until it says it took the first one
            clockLog = Shell.run(!was.equals("" + Digits.LOCK_STYLE) ? "settings put system " + key + " " + Digits.LOCK_STYLE + "; echo first time" :
                    "T=$(date +'%m-%d %H:%M:%S.000'); settings put system " + key + " 0; for i in 1 2 3 4 5 6 7 8 9 10 11 12; do sleep 0.5; "
                    + "if logcat -d -T \"$T\" 2>/dev/null | grep -q 'style_index = 0'; then echo seen $i; break; fi; done; settings put system " + key + " " + Digits.LOCK_STYLE + "; echo done");
            prefs().edit().putString("clockLog", clockLog).apply();
            return Shell.run("settings get system " + key).equals("" + Digits.LOCK_STYLE) ? t("Lock screen clock: set", "Годинник блокування: поставлено") : t("The system did not take it", "Система не прийняла");
        }
        String old = prefs().getString("clockOld", null);
        if (old == null) return t("Nothing was changed here", "Тут ще нічого не змінювали");
        Shell.run(old.equals("null") ? "settings delete system " + key : "settings put system " + key + " " + old);
        prefs().edit().remove("clockOld").apply();
        return t("The previous one is back", "Попередній повернуто");
    }

    // what a theme file cannot carry and is set by itself
    List<String> rest() {
        List<String> l = new ArrayList<>();
        boolean on = scripted(cur) && ScriptWallpaper.on(this); // Apply has put up the wallpaper and the clock that belongs to it
        if (!cur.font.isEmpty()) l.add(t("font", "шрифт"));
        if (!cur.clock.isEmpty() && !(on && cur.clock.equals(Digits.SCRIPT))) l.add(t("lock screen clock", "годинник блокування"));
        if (!cur.aod.isEmpty()) l.add("AOD");
        if (scripted(cur) && !on) l.add(t("live wallpaper", "живі шпалери"));
        return l;
    }

    void setRest() {
        new AlertDialog.Builder(this).setTitle(t("Set the rest of the theme", "Поставити решту з теми"))
                .setMessage(t("Now: ", "Зараз поставлю: ") + android.text.TextUtils.join(", ", rest()) + t(".\n\nThe theme itself must already be applied. Each of these can be put back on its own page.", ".\n\nСама тема вже має бути застосована. Кожну частину можна повернути на її сторінці."))
                .setPositiveButton(t("Set", "Поставити"), (a, w) -> {
                    Runnable all = () -> work(() -> {
                        if (!cur.font.isEmpty()) setFont(false);
                        if (Shell.ready()) {
                            boolean had = scripted(cur) && ScriptWallpaper.on(this), shown = !scripted(cur) || scriptNow(cur);
                            if (!cur.clock.isEmpty() && !(had && cur.clock.equals(Digits.SCRIPT)) && (shown || !cur.clock.equals(Digits.SCRIPT))) { String m = setClock(true); ui(() -> toast(m)); }
                            if (!shown) ui(() -> live(ScriptWallpaper.class)); // the clock follows when it is chosen there
                            if (!cur.aod.isEmpty()) setAod();
                        }
                    });
                    if (cur.clock.isEmpty() && cur.aod.isEmpty() && !scripted(cur)) all.run(); else shizuku(all);
                }).setNegativeButton(t("Cancel", "Скасувати"), null).show();
    }

    // the lock screen of the theme, drawn aside
    Bitmap shot;
    String shotOf = "";
    Bitmap shot() {
        Design d = cur;
        if (shotOf.equals(d.key)) return shot;
        shotOf = d.key;
        shot = null;
        work(() -> {
            Bitmap b = null;
            try {
                Maml m = new Maml(file(d, SCRIPTS[0]), Locale.getDefault());
                File l = file(d, "lock", ".jpg"), o = l.exists() ? l : file(d, "wall", ".jpg");
                if (o.exists()) m.wallpaper = BitmapFactory.decodeFile(o.getPath());
                m.hours24 = android.text.format.DateFormat.is24HourFormat(this);
                m.size(720, 1600);
                m.settle(6000, System.currentTimeMillis());
                b = Bitmap.createBitmap(720, 1600, Bitmap.Config.ARGB_8888);
                Canvas c = new Canvas(b);
                c.drawColor(0xff000000);
                if (m.wallpaper != null) c.drawBitmap(m.wallpaper, null, new android.graphics.RectF(0, 0, 720, 1600), new Paint(Paint.FILTER_BITMAP_FLAG));
                m.draw(c);
            } catch (Exception | OutOfMemoryError ignored) {}
            Bitmap r = b;
            ui(() -> { if (cur == d && r != null) { shot = r; for (Preview p : previews) if (p.page == 4 && cur.clock.equals(Digits.SCRIPT)) { p.shot = r; p.invalidate(); } } });
        });
        return shot;
    }

    // the digits as they will be, kept until the choice changes
    Bitmap[] digits() {
        String k = cur.key + cur.clock + cur.clockTint + cur.font + (cur.clockTint ? cur.accent : 0) + file(cur, "font").lastModified();
        if (!k.equals(digitsOf)) { digitsOf = k; digits = Digits.load(cur.clock, partsDir(cur), file(cur, "font"), false, cur.clockTint ? cur.accent : 0); }
        return digits;
    }

    void clockViews() {
        clocks.removeAllViews();
        for (String k : new String[]{"", Digits.SCRIPT, Digits.THEME, Digits.FONT}) {
            if (k.equals(Digits.SCRIPT) && !file(cur, SCRIPTS[0]).exists() || k.equals(Digits.THEME) && !Digits.has(partsDir(cur)) || k.equals(Digits.FONT) && cur.font.isEmpty()) continue;
            TextView c = chip(clockName(k), x -> { cur.clock = k; if (k.isEmpty() && cur.aod.equals("digits")) cur.aod = ""; refresh(false); });
            c.setBackground(box(CARD, k.equals(cur.clock) ? cur.accent : LINE));
            clocks.addView(c);
        }
        TextView c = chip((cur.clockTint ? "✓ " : "") + t("In the accent", "У колір акценту"), x -> { cur.clockTint = !cur.clockTint; refresh(false); });
        c.setBackground(box(CARD, cur.clockTint ? cur.accent : LINE));
        boolean drawn = cur.clock.equals(Digits.SCRIPT);
        if (!cur.clock.isEmpty() && !drawn) clocks.addView(c);
        clockBar.setProgress(cur.clockSize - 60);
        clockBar.setVisibility(cur.clock.isEmpty() || drawn ? View.GONE : View.VISIBLE);
        clockText.setText(drawn ? t("The whole screen is drawn by the theme's own script, as a live wallpaper. ZTE's clock and date are hidden. Notifications, the fingerprint and unlocking stay ZTE's; buttons and music of the theme do not work.", "Увесь екран малює скрипт самої теми, як живі шпалери. Годинник і дату ZTE сховано. Сповіщення, відбиток і розблокування лишаються від ZTE; кнопки й музика з теми не працюють.") : cur.clock.isEmpty() && !Digits.has(partsDir(cur)) && cur.font.isEmpty() ? t("This theme has no digits of its own. Choose a font on its page, and the clock can be written in it.", "У цій темі немає своїх цифр. Вибери шрифт на його сторінці, і годинник можна буде зробити ним.")
                : cur.clock.isEmpty() ? t("Choose the digits, and their size can be set.", "Вибери цифри, і тоді можна буде змінити їхній розмір.") : t("Size: ", "Розмір: ") + cur.clockSize + " %");
    }

    void aodPage() {
        head(t("PICTURE", "МАЛЮНОК"));
        aods = row();
        col.addView(aods);
        aodText = text("", 13, DIM, false);
        aodText.setPadding(0, dp(8), 0, dp(8));
        col.addView(aodText);
        LinearLayout ar = row();
        aodClock = chip("", x -> { cur.aodClock = !cur.aodClock; refresh(false); });
        ar.addView(aodClock);
        ar.addView(chip(t("Set now", "Поставити"), x -> shizuku(() -> work(this::setAod))));
        ar.addView(chip(t("Previous", "Повернути"), x -> shizuku(() -> work(this::oldAod))));
        col.addView(ar);
    }

    void fontPage() {
        head(t("ON THE PHONE NOW", "ЗАРАЗ НА ТЕЛЕФОНІ"));
        TextView now = text("…", 16, TEXT, false);
        col.addView(now);
        String own = cur.font;
        work(() -> {
            String f = phoneFont();
            ui(() -> now.setText((f.isEmpty() ? t("The phone's own font", "Стоковий шрифт") : f) + (f.equals(own) ? "" : own.isEmpty() ? t("\nThis theme has no font: the one on the phone was set earlier.", "\nУ цій темі шрифту немає: той, що на телефоні, поставлено раніше.") : t("\nThe theme has another one: ", "\nУ темі інший: ") + own)));
        });
        tool(t("Font catalogue", "Каталог шрифтів"), t("More than 200 free ones with Ukrainian letters", "Понад 200 безкоштовних з українськими літерами"), x -> go("fonts"));
        head(t("SAMPLE", "ЗРАЗОК"));
        fontView = text("", 20, TEXT, false);
        fontView.setPadding(dp(14), dp(12), dp(14), dp(12));
        fontView.setBackground(box(CARD, LINE));
        col.addView(fontView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        fontText = text("", 13, DIM, false);
        fontText.setPadding(0, dp(8), 0, dp(8));
        col.addView(fontText);
        LinearLayout fr = row();
        fr.addView(chip(t("Choose", "Вибрати"), x -> {
            try { startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true), PICK_FONT); }
            catch (Exception e) { toast(t("No file picker", "Немає програми для вибору файлу")); }
        }));
        fr.addView(chip(t("Set now", "Поставити"), x -> { if (cur.font.isEmpty()) toast(t("Choose a font first", "Спершу вибери шрифт")); else work(() -> setFont(false)); }));
        fr.addView(chip(t("Phone's own", "Стоковий"), x -> work(() -> setFont(true))));
        fr.addView(chip(t("Restart the apps", "Перезапустити програми"), x -> afterFont()));
        col.addView(strip(fr));
        head(t("TEXT SIZE", "РОЗМІР ТЕКСТУ"));
        TextView size = text("", 14, TEXT, false), try1 = text(t("How the text will look", "Так виглядатиме текст"), 16, TEXT, false);
        int is = Math.round(getResources().getConfiguration().fontScale * 100);
        int[] want = {is};
        Runnable show = () -> {
            size.setText(want[0] + " %" + (want[0] == 100 ? t(", usual", ", звичайний") : "") + (want[0] == is ? t(" · now", " · зараз") : ""));
            try1.setTextSize(16f * want[0] / is);
        };
        SeekBar sb = percent(size, 80, 140, q -> { want[0] = q; show.run(); });
        sb.setProgress(is - 80);
        if (file(cur, "font").exists() && !cur.font.isEmpty()) try { try1.setTypeface(new android.graphics.Typeface.Builder(file(cur, "font")).setTtcIndex(1).build()); } catch (Exception ignored) {} // no second face: the usual one
        try1.setPadding(0, dp(4), 0, dp(10));
        col.addView(try1);
        LinearLayout sr = row();
        sr.addView(chip(t("Set the size", "Поставити розмір"), x -> textSize(want[0])));
        sr.addView(chip(t("Usual, 100 %", "Звичайний, 100 %"), x -> textSize(100)));
        col.addView(sr);
        note(t("The size is for the whole phone and is not a part of the theme. The phone's own settings go up to 130 %: above that some lines may be cut.", "Розмір діє на весь телефон і в тему не входить. У стокових налаштуваннях найбільше 130 %: вище деякі рядки можуть обрізатися."));
        show.run();
        showFont();
    }

    // the same setting as in the phone's own Settings; the system then draws the open apps anew, this one too
    void textSize(int percent) {
        phone.allowed(() -> {
            boolean ok;
            try { ok = Settings.System.putFloat(getContentResolver(), Settings.System.FONT_SCALE, percent / 100f); } catch (Exception e) { ok = false; }
            toast(ok ? t("Text size: ", "Розмір тексту: ") + percent + " %" : t("The system did not take it", "Система не прийняла"));
        });
    }

    void wallPage() {
        head(t("PICTURES", "КАРТИНКИ"));
        wallText = text("", 14, DIM, false);
        col.addView(wallText);
        LinearLayout wc = row();
        wc.setPadding(0, dp(10), 0, 0);
        wc.addView(chip(t("Home", "Головний"), x -> pick("image/*", PICK_WALL)));
        wc.addView(chip(t("Lock screen", "Блокування"), x -> pick("image/*", PICK_LOCK)));
        wc.addView(chip(t("None", "Без шпалер"), x -> { wallFile().delete(); lockFile().delete(); wall = null; refresh(false); }));
        wc.addView(chip(t("Set now", "Поставити"), x -> { if (!wallFile().exists() && !lockFile().exists()) toast(t("Choose a picture first", "Спершу вибери картинку")); else { Design d = cur; work(() -> { setWallpapers(d); if (wallState(d).equals(prefs().getString("wallSet", ""))) ui(() -> toast(t("Set", "Поставлено"))); }); } }));
        col.addView(strip(wc));
        head(t("OTHER WALLPAPERS", "ІНШІ ШПАЛЕРИ"));
        LinearLayout wo = row();
        wo.addView(chip(t("Live", "Живі"), x -> { try { startActivity(new Intent(android.app.WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)); } catch (Exception e) { toast(e.getClass().getSimpleName()); } }));
        wo.addView(chip(t("Stock", "Заводські"), x -> new AlertDialog.Builder(this).setTitle(t("Stock wallpaper", "Заводські шпалери")).setMessage(t("Replace both wallpapers with the phone's own?", "Замінити обидві картинки на заводські?"))
                .setPositiveButton(t("Replace", "Замінити"), (a, w) -> work(() -> {
                    String r;
                    try { android.app.WallpaperManager m = android.app.WallpaperManager.getInstance(this); m.clear(android.app.WallpaperManager.FLAG_LOCK); m.clear(android.app.WallpaperManager.FLAG_SYSTEM); r = t("Done", "Готово"); }
                    catch (Throwable e) { r = e.getClass().getSimpleName() + " " + e.getMessage(); }
                    String s = r;
                    ui(() -> toast(s));
                })).setNegativeButton(t("Cancel", "Скасувати"), null).show()));
        col.addView(wo);
        note(t("Applying a theme sets its pictures once. If you put up another wallpaper later, applying the same theme again leaves it.", "Застосування ставить картинки теми один раз. Якщо потім поставиш інші шпалери, повторне застосування тієї ж теми їх не змінить."));
    }

    // the way from the always-on display to the home screen
    void motionPage() {
        head(t("AOD → LOCK → HOME", "AOD → БЛОКУВАННЯ → СТІЛ"));
        TextView mt = text(t("A live wallpaper: when the screen wakes, the lock screen's picture opens out of the black, and unlocking flies on into the home screen. Set it after applying the theme: a theme brings its own wallpaper back.",
                "Живі шпалери: коли екран прокидається, картинка блокування відкривається з темряви, а після розблокування камера летить далі, на робочий стіл. Став їх після застосування теми, бо тема повертає свої шпалери."), 13, DIM, false);
        mt.setPadding(0, 0, 0, dp(8));
        col.addView(mt);
        LinearLayout mr = row();
        mr.addView(chip(t("From this theme", "Зі шпалер теми"), x -> work(this::motion)));
        mr.addView(chip(t("From a video", "З відео"), x -> pick("video/*", PICK_VIDEO)));
        col.addView(mr);
        head(t("XIAOMI SUPER WALLPAPERS", "СУПЕРШПАЛЕРИ XIAOMI"));
        LinearLayout ms = row();
        ms.addView(chip(t("Set", "Поставити"), x -> planets()));
        ms.addView(chip(t("Smoother", "Плавніше"), x -> smoother()));
        col.addView(ms);
    }

    void savedPage() {
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, dp(12), 0, 0);
        col.addView(list);
        for (Design d : designs) list.addView(saved(d));
        TextView nw = chip(t("+ New theme", "+ Нова тема"), x -> { add(); shown = null; wall = null; save(); go(""); });
        col.addView(nw);
        ((LinearLayout.LayoutParams) nw.getLayoutParams()).topMargin = dp(8);
    }

    void toolsPage() {
        col.addView(new View(this), new LinearLayout.LayoutParams(1, dp(12)));
        tool(t("Only build the file", "Лише зібрати файл"), t("To Theme on the phone, without applying: to share it or set it by hand", "У папку Theme, без застосування: щоб поділитися або поставити вручну"), x -> install());
        tool(t("Restart the launcher", "Перезапустити лаунчер"), t("If its colours did not change after applying (Shizuku)", "Якщо після застосування його кольори не змінилися (Shizuku)"),
                x -> shizuku(() -> work(() -> { Shell.run("am force-stop " + LAUNCHER); ui(() -> toast(t("Done", "Готово"))); })));
        tool(t("ZTE Themes", "Програма тем ZTE"), t("The phone's own app, as a spare way", "Стокова програма, як запасний шлях"), x -> stock());
        tool(t("Copy a report", "Скопіювати звіт"), t("What the theme changes and what the system says about it", "Що змінює тема і що про неї каже система"), x -> work(this::report));
        tool(t("Save the launcher's APK", "Зберегти APK лаунчера"), t("To Download, to look into colours that stay blue", "У Download, щоб розібрати кольори, які лишаються синіми"), x -> files(() -> work(this::saveLauncher)));
    }

    void knob(String key) {
        Knobs.Knob k = Knobs.of(key);
        TextView v = text("", 13, DIM, false);
        knobTexts.put(key, v);
        knobs.put(key, percent(v, k.from, k.to, q -> { if (q == 100) cur.knobs.remove(key); else cur.knobs.put(key, q); }));
    }

    String noteName(String k) { return k.equals(NoteLook.THEME) ? t("From the theme", "З теми") : k.isEmpty() ? t("Phone's own", "Стокова") : k.equals(NoteLook.GLASS) ? t("Glass", "Скляна") : t("Accent", "У колір акценту"); }

    String lookName(String k) { return k.isEmpty() ? t("Coloured", "Кольорові") : k.equals(PanelLook.WHITE) ? t("White", "Білі") : k.equals(PanelLook.DARK) ? t("Black", "Чорні") : k.equals(PanelLook.THEME) ? t("From the theme:", "З теми:") : t("Glass", "Скляні"); }

    // one button, always at the bottom: builds the theme and applies it
    void footer() {
        foot.setPadding(dp(16), dp(10), dp(16), dp(12));
        install = text("", 15, TEXT, true);
        install.setOnClickListener(x -> apply());
        install.setGravity(Gravity.CENTER);
        foot.addView(install, new LinearLayout.LayoutParams(0, dp(50), 1));
    }

    interface Number { void to(int v); }

    SeekBar percent(TextView label, int from, int to, Number set) {
        label.setPadding(0, dp(10), 0, 0);
        col.addView(label);
        SeekBar b = new SeekBar(this);
        b.setMax(to - from);
        b.setMinimumHeight(dp(36));
        b.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar x, int p, boolean user) { if (user) { set.to(p + from); refresh(false); } }
            @Override public void onStartTrackingTouch(SeekBar x) {}
            @Override public void onStopTrackingTouch(SeekBar x) {}
        });
        col.addView(b);
        return b;
    }

    int color() { return edit == 3 ? cur.slider != 0 ? cur.slider : cur.accent : edit == 1 ? tiles() : edit == 2 ? glyphs(cur) : cur.accent; }
    static int glyphs(Design d) { return d.glyphs != 0 ? d.glyphs : d.accent; }
    boolean oneColour() { return Icons.toned(cur.icons) ? cur.tone.equals("tint") : !cur.icons.isEmpty() && !cur.icons.equals("night"); }
    int tiles() { return cur.tiles != 0 ? cur.tiles : cur.accent; }
    void set(int c) { if (edit == 3) cur.slider = c; else if (edit == 1) cur.tiles = c; else if (edit == 2) cur.glyphs = c; else cur.accent = c; }

    void sliders() {
        if (hsv == null) return;
        float[] h = new float[3];
        Color.colorToHSV(color(), h);
        hsv[0].setProgress(Math.round(h[0]));
        hsv[1].setProgress(Math.round(h[1] * 100));
        hsv[2].setProgress(Math.round(h[2] * 100));
    }

    void refresh(boolean all) {
        updating = true;
        if (all) sliders();
        if (hex != null) {
            if (!hex.hasFocus() || all) hex.setText(String.format(Locale.ROOT, "#%06X", color() & 0xffffff));
            for (SeekBar b : hsv) { b.getProgressDrawable().setTint(color()); b.getThumb().setTint(color()); }
        }
        if (!barOf.equals(cur.key)) {
            barOf = cur.key;
            extra = Extras.sample(partsDir(cur));
            extraRow = Extras.row(partsDir(cur));
            bar = Pictures.hasStatus(partsDir(cur)) ? Pictures.sample(partsDir(cur)) : new Bitmap[0];
        }
        for (Preview p : previews) { p.bar = bar; p.accent = cur.accent; p.tiles = tiles(); p.look = cur.panel; p.skin = cur.skin; p.opacity = cur.opacity; p.dim = cur.dim; p.knobs = cur.knobs; p.note = cur.note; p.noteOpacity = cur.noteOpacity; p.noteTheme = cur.noteTheme; p.volume = cur.volume; p.volumeOpacity = cur.volumeOpacity; p.slider = cur.slider != 0 ? cur.slider : cur.accent; p.clear = cur.clear; p.clearTheme = cur.clearTheme; p.volumeIcons = cur.volumeIcons; p.nav = cur.bar; p.small = cur.parts; p.extra = extra; p.extraRow = extraRow; p.clockSize = cur.clockSize; p.shot = p.page == 4 && cur.clock.equals(Digits.SCRIPT) ? shot() : null; p.digits = p.page == 4 ? digits() : null; p.shape = cur.shape; p.wallpaper = wall; p.status = cur.status; p.switches = cur.switches; p.icons = sample; p.invalidate(); }
        if (shapes != null) shapes.removeAllViews();
        if (shapes != null) for (String k : Shapes.KEYS) {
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
        if (looks != null) looks.removeAllViews();
        if (looks != null) for (String k : new String[]{"", PanelLook.THEME, PanelLook.WHITE, PanelLook.DARK, PanelLook.GLASS}) {
            if (k.equals(PanelLook.THEME) && !Skin.has(cur.skin, Skin.LEFT)) continue;
            TextView c = chip(k.isEmpty() ? t("Coloured", "Кольорові") : k.equals(PanelLook.WHITE) ? t("White, as in MIUI", "Білі як у MIUI") : k.equals(PanelLook.DARK) ? t("Black", "Чорні") : k.equals(PanelLook.THEME) ? t("From the theme", "З теми") : t("Glass", "Скляні"), x -> { cur.panel = k; cur.opacity = 0; refresh(false); });
            c.setBackground(box(CARD, k.equals(cur.panel) ? cur.accent : LINE));
            looks.addView(c);
        }
        if (plates != null) {
            plates.removeAllViews();
            for (String k : new String[]{"", NoteLook.THEME, NoteLook.GLASS, NoteLook.TINT}) {
                if (k.equals(NoteLook.THEME) && cur.noteTheme == null) continue;
                TextView c = chip(noteName(k), x -> { cur.note = k; cur.noteOpacity = 0; refresh(false); });
                c.setBackground(box(CARD, k.equals(cur.note) ? cur.accent : LINE));
                plates.addView(c);
            }
            int p = cur.noteOpacity > 0 ? cur.noteOpacity : NoteLook.solid(cur.note);
            noteBar.setMax(NoteLook.most(cur.note) - 5);
            noteBar.setProgress(p - 5);
            noteText.setText(t("Opacity: ", "Непрозорість: ") + p + " %");
        }
        if (volumes != null) volumeViews();
        int now = cur.opacity > 0 ? cur.opacity : PanelLook.solid(cur.panel), dark = cur.dim >= 0 ? cur.dim : PanelLook.DIM;
        if (opacity != null) {
        opacity.setProgress(now - 20);
        dim.setProgress(dark);
        opacityText.setText(t("Tiles: opacity ", "Непрозорість плиток: ") + now + " %");
        dimText.setText(t("Darkness behind the panel: ", "Затемнення за шторкою: ") + dark + " %");
        }
        for (Map.Entry<String, SeekBar> e : knobs.entrySet()) {
            Knobs.Knob k = Knobs.of(e.getKey());
            int v = Knobs.get(cur.knobs, k.key);
            e.getValue().setProgress(v - k.from);
            knobTexts.get(k.key).setText(t(k.en, k.ua) + ": " + v + " %");
        }
        if (sizeBar != null) { sizeBar.setProgress(cur.size - 70); sizeText.setText(t("Size: ", "Розмір: ") + cur.size + " %"); }
        iconViews();
        samples();
        if (wallText != null) wallText.setText(lockFile().exists() ? wall != null ? t("Own for home and lock screen", "Окремі для головного екрана й блокування") : t("Only the lock screen", "Лише екран блокування")
                : wall != null ? t("Home and lock screen", "Головний екран і блокування") : t("Keeps the current one", "Лишаються теперішні"));
        install.setText(busy ? applying ? t("Applying…", "Застосовую…") : t("Building…", "Збираю…") : t("Apply", "Застосувати"));
        boolean light = Color.luminance(cur.accent) > .45f;
        install.setTextColor(light ? 0xff101010 : 0xffffffff);
        install.setBackground(box(cur.accent, cur.accent));
        updating = false;
    }

    // ---- app and status bar icons

    String styleName(String k) {
        switch (k) {
            case "shape": return t("Own shape", "У формі");
            case "accent": return t("Colour plate", "Кольорова підкладка");
            case "night": return t("Dark", "Темні");
            case "dark": return t("Tinted", "Тоновані");
            case "glass": return t("Glass", "Скляні");
            case "light": return t("Light", "Світлі");
            case "pack": return t("Icon pack", "Пакет значків");
            case "import": return t("Imported", "Імпортовані");
            default: return t("Don't change", "Не змінювати");
        }
    }

    void iconViews() {
        if (styles != null) appViews();
        if (sets != null) statusViews();
        if (toggles != null) switchViews();
        if (aods != null) aodViews();
        if (clocks != null) clockViews();
    }

    void appViews() {
        if (pickBox != null) pickBox.setVisibility(oneColour() ? View.VISIBLE : View.GONE);
        styles.removeAllViews();
        for (String k : Icons.STYLES) {
            if (k.equals("import") && !packDir(cur).isDirectory()) continue;
            TextView c = chip(styleName(k), x -> { if (k.equals("pack")) pickPack(); else { cur.icons = k; refresh(false); } });
            c.setBackground(box(CARD, k.equals(cur.icons) ? cur.accent : LINE));
            styles.addView(c);
        }
        tones.removeAllViews();
        if (Icons.toned(cur.icons)) for (String k : new String[]{"", "mono", "tint"}) {
            TextView c = chip(k.isEmpty() ? t("Own colours", "Свої кольори") : k.equals("mono") ? t("Black and white", "Чорно-білі") : t("In one colour", "В один колір"), x -> { cur.tone = k; if (k.equals("tint")) edit = 2; refresh(k.equals("tint")); });
            c.setBackground(box(CARD, k.equals(cur.tone) ? k.equals("tint") ? glyphs(cur) : cur.accent : LINE));
            tones.addView(c);
        }
        boolean partial = cur.icons.equals("import") || cur.icons.equals("pack");
        restBox.setVisibility(partial ? View.VISIBLE : View.GONE);
        rests.removeAllViews();
        for (String k : new String[]{"", "shape", "night", "dark", "glass", "accent", "light"}) {
            if (k.isEmpty() && !cur.icons.equals("import")) continue;
            String now = cur.rest.isEmpty() && cur.icons.equals("pack") ? "shape" : cur.rest;
            TextView c = chip(k.isEmpty() ? t("Theme's plate", "Підкладка теми") : styleName(k), x -> { cur.rest = k; refresh(false); });
            c.setBackground(box(CARD, k.equals(now) ? cur.accent : LINE));
            rests.addView(c);
        }
        String s;
        switch (cur.icons) {
            case "": s = t("Every app keeps its own icon.", "Усі програми лишаються зі своїми значками."); break;
            case "shape": s = t("Full-colour icons cut to the chosen shape.", "Кольорові значки, обрізані за вибраною формою."); break;
            case "import": s = t("From the imported theme.", "З імпортованої теми."); break;
            case "pack": s = t("From: ", "Із пакета: ") + label(cur.pack) + "."; break;
            case "night": s = t("Signs in their own colours on a dark plate.", "Знаки у своїх кольорах на темній підкладці."); break;
            case "dark": s = t("One-colour signs on a dark plate.", "Знаки одного кольору на темній підкладці."); break;
            case "glass": s = t("White signs on a see-through plate; a colour chosen below tints it.", "Білі знаки на напівпрозорій підкладці. Колір, вибраний нижче, підфарбує скло."); break;
            default: s = t("One-colour signs.", "Однотонні знаки.");
        }
        packText.setText(s);
        String[] own = ownDir(cur).list();
        int n = own == null ? 0 : own.length;
        ownText.setText(n + cur.keep.size() == 0 ? t("No exceptions", "Без винятків") : t("Own pictures: ", "Свої картинки: ") + n + t(", unchanged: ", ", без змін: ") + cur.keep.size());
    }

    void statusViews() {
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
        if (Pictures.hasStatus(partsDir(cur))) option(sets, 0, dp(46), cur.status.equals("import"), (c, w, h) -> {
            float f = w / 68f, y = h / 2f - 7 * f;
            float[] at = {7, 24, 42};
            Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
            for (int i = 0; i < bar.length; i++) if (bar[i] != null) c.drawBitmap(bar[i], null, new android.graphics.RectF(at[i] * f, y, at[i] * f + bar[i].getWidth() / 4f * f, y + 14 * f), p);
        }, x -> { cur.status = "import"; refresh(false); });
    }

    void switchViews() {
        boolean tile = new File(partsDir(cur), "tile.png").exists() || Pictures.hasPanel(partsDir(cur)), rows = Pictures.hasSettings(partsDir(cur));
        parts.setVisibility(tile || rows ? View.VISIBLE : View.GONE);
        parts.setText((cur.parts ? "✓ " : "") + (rows ? tile ? t("Settings and panel icons of the theme", "Значки Налаштувань і шторки з теми") : t("Settings icons of the theme", "Значки Налаштувань із теми") : t("Panel icons and tiles of the theme", "Значки й плитки шторки з теми")));
        parts.setBackground(box(CARD, cur.parts ? cur.accent : LINE));
        toggles.removeAllViews();
        for (int i = -1; i < Switches.KEYS.length; i++) {
            String k = i < 0 ? "" : Switches.KEYS[i];
            option(toggles, i, dp(46), k.equals(cur.switches), (c, w, h) -> {
                float z = dp(17), x = w / 2f - z * 1.85f, y = (h - z) / 2;
                Switches.draw(c, k, x, y, z, false, cur.accent);
                Switches.draw(c, k, x + z * 2.03f, y, z, true, cur.accent);
            }, x -> { cur.switches = k; refresh(false); });
        }
        inApps.setText(cur.inApps ? t("✓ Blue icons and buttons take the accent", "✓ Сині значки й кнопки стають акцентними") : t("Icons and buttons stay as they are", "Значки й кнопки лишаються як є"));
        inApps.setBackground(box(CARD, cur.inApps ? cur.accent : LINE));
    }

    void aodViews() {
        aods.removeAllViews();
        for (int i = 0; i < Art.AOD.length; i++) {
            String k = Art.AOD[i];
            option(aods, i, dp(58), k.equals(cur.aod), (c, w, h) -> Art.aod(c, k, w, h, cur.accent, Preview.mix(cur.accent, 0xffffffff, .55f)), x -> { cur.aod = k.equals(cur.aod) ? "" : k; refresh(false); });
        }
        if (digits() != null) option(aods, 0, dp(58), cur.aod.equals("digits"), (c, w, h) -> { if (digits != null) Digits.draw(c, digits, w / 2f, h * .36f, Math.min(h * .3f, w * .17f * digits[0].getHeight() / Digits.widest(digits)), false); }, x -> { cur.aod = cur.aod.equals("digits") ? "" : "digits"; refresh(false); });
        TextView pic = text(t("Own…", "Своє…"), 13, TEXT, false);
        pic.setGravity(Gravity.CENTER);
        pic.setBackground(box(CARD, cur.aod.startsWith("own") ? cur.accent : LINE));
        pic.setOnClickListener(x -> pick("image/*", PICK_AOD));
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(0, dp(58), 1);
        pl.leftMargin = dp(8);
        aods.addView(pic, pl);
        aodText.setText(cur.aod.isEmpty() ? t("Not chosen: the display stays as it is. Set separately from the theme, through Shizuku.", "Не вибрано: екран лишиться як є. Ставиться окремо від теми, через Shizuku.")
                : cur.aod.equals("owngif") ? t("Own GIF.", "Своя GIF-анімація.")
                : cur.aod.equals("digits") ? t("The clock of the lock screen. Its digits come with the theme: apply it first.", "Годинник, як на блокуванні. Його цифри входять у тему: спершу застосуй її.")
                : cur.aod.equals("own") ? t("Own picture.", "Своя картинка.")
                : t("Drawn in the accent.", "Малюнок у кольорі акценту."));
        aodClock.setText(cur.aodClock ? t("✓ Clock", "✓ Годинник") : t("No clock", "Без годинника"));
        aodClock.setBackground(box(CARD, cur.aodClock ? cur.accent : LINE));
    }

    interface Painter { void draw(Canvas c, int w, int h); }

    // one cell of a row of choices with a picture
    void option(LinearLayout row, int i, int height, boolean on, Painter p, View.OnClickListener l) {
        View v = new View(this) { @Override protected void onDraw(Canvas c) { p.draw(c, getWidth(), getHeight()); } };
        v.setBackground(box(row == aods ? 0xff000000 : CARD, on ? cur.accent : LINE));
        v.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, height, 1);
        if (row.getChildCount() > 0) lp.leftMargin = dp(8);
        row.addView(v, lp);
    }

    void pick(String type, int what) {
        try { startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(type), what); }
        catch (Exception e) { toast(t("No file picker", "Немає програми для вибору файлу")); }
    }

    // ---- always-on display: SystemUI keeps the chosen style in the setting AOD_CLOCK_STYLE and reads it at once. Type 8 is
    // "own picture" (2 a picture, 3 a gif); this SystemUI has it, only its editor is missing on the global ROM

    static final String AOD_DIR = "/sdcard/Pictures/NubiaThemes";

    void setAod() {
        Design d = cur;
        String msg;
        try {
            if (d.aod.isEmpty()) { ui(() -> toast(t("Choose a picture first", "Спершу вибери малюнок"))); return; }
            boolean gif = d.aod.equals("owngif"), clock = d.aod.equals("digits");
            File tmp = new File(getExternalFilesDir(null), gif ? "aod.gif" : "aod.png");
            if (gif) copy(file(d, "aodgif"), tmp);
            else if (!clock) {
                float px = getResources().getDisplayMetrics().density;
                int w = getResources().getDisplayMetrics().widthPixels, h = Math.round(266 * px); // SystemUI gives it 270 dp
                Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                Canvas c = new Canvas(b);
                c.drawColor(0xff000000);
                if (d.aod.equals("own")) {
                    Bitmap in = BitmapFactory.decodeFile(file(d, "aod").getPath());
                    if (in == null) throw new java.io.IOException("picture");
                    float k = Math.min(w / (float) in.getWidth(), h / (float) in.getHeight()), iw = in.getWidth() * k, ih = in.getHeight() * k;
                    c.drawBitmap(in, null, new android.graphics.RectF((w - iw) / 2, (h - ih) / 2, (w + iw) / 2, (h + ih) / 2), new Paint(Paint.FILTER_BITMAP_FLAG));
                } else Art.aod(c, d.aod, w, h, d.accent, Preview.mix(d.accent, 0xffffffff, .55f));
                try (OutputStream o = new FileOutputStream(tmp)) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
            }
            String dst = AOD_DIR + "/aod_" + Long.toString(System.currentTimeMillis(), 36) + (gif ? ".gif" : ".png");
            String was = Shell.run("settings get system AOD_CLOCK_STYLE");
            if (!was.startsWith("{") && !was.equals("null") && !was.isEmpty()) throw new java.io.IOException(was);
            if (!was.contains("NubiaThemes") && !prefs().contains("aodOld")) prefs().edit().putString("aodOld", was).apply();
            String json = "{\"type\":8,\"index\":" + (gif ? 3 : 2) + ",\"nubiaOnlineOrCustomPath\":\"" + dst + "\",\"showDateTime\":" + d.aodClock
                    + ",\"showDateTimeUp\":true,\"showBattery\":true,\"showNotificaition\":true,\"version\":4}";
            if (clock) { dst = "NubiaThemes"; json = "{\"type\":" + Digits.AOD_TYPE + ",\"index\":" + Digits.AOD_INDEX + ",\"text\":\"" + dst + "\",\"showDateTime\":true,\"showBattery\":true,\"showNotificaition\":true,\"version\":4}"; }
            String r = Shell.run(clock ? "settings put system AOD_CLOCK_STYLE '" + json + "' && settings get system AOD_CLOCK_STYLE" : "mkdir -p " + AOD_DIR + " && rm -f " + AOD_DIR + "/aod_* && cp '" + tmp.getPath() + "' '" + dst + "' && settings put system AOD_CLOCK_STYLE '" + json + "' && settings get system AOD_CLOCK_STYLE");
            tmp.delete();
            // on this ROM the always-on display is off until it is switched on; a random style would hide ours
            String ctl = Shell.run("settings get secure mfv_close_display_ctl");
            if (!ctl.equals("1")) { if (!prefs().contains("aodCtl")) prefs().edit().putString("aodCtl", ctl).apply(); Shell.run("settings put secure mfv_close_display_ctl 1"); }
            if (!Shell.run("settings get secure aod_repeat_mode").matches("null|1")) Shell.run("settings put secure aod_repeat_mode 1");
            boolean saver = Shell.run("settings get global low_power").equals("1");
            msg = !r.contains(dst) ? r : saver ? t("Set, but battery saver hides the always-on display", "Поставлено, але режим енергозбереження ховає AOD")
                    : ctl.equals("1") ? t("Set. Lock the phone to see it", "Поставлено. Заблокуй телефон, щоб побачити") : t("Set, and the always-on display is switched on. Lock the phone to see it", "Поставлено, і сам AOD увімкнено: він був вимкнений. Заблокуй телефон, щоб побачити");
        } catch (Exception e) { msg = e.getClass().getSimpleName() + ": " + e.getMessage(); }
        String m = msg;
        ui(() -> toast(m));
    }

    void oldAod() {
        String was = prefs().getString("aodOld", null);
        String m;
        if (was == null) m = t("Nothing was changed here", "Тут ще нічого не змінювали");
        else {
            // the old value goes back as it was; quotes inside are closed for the shell
            String r = Shell.run(was.isEmpty() || was.equals("null") ? "settings delete system AOD_CLOCK_STYLE" : "settings put system AOD_CLOCK_STYLE '" + was.replace("'", "'\\''") + "'");
            String now = Shell.run("settings get system AOD_CLOCK_STYLE");
            if (now.contains("NubiaThemes")) m = r;
            else {
                String ctl = prefs().getString("aodCtl", null);
                if (ctl != null) Shell.run(ctl.matches("\\d+") ? "settings put secure mfv_close_display_ctl " + ctl : "settings delete secure mfv_close_display_ctl");
                prefs().edit().remove("aodOld").remove("aodCtl").apply(); Shell.run("rm -f " + AOD_DIR + "/aod_*"); m = t("The previous one is back", "Попередній повернуто"); }
        }
        ui(() -> toast(m));
    }

    // ---- what the scripts of a theme draw, see Maml

    static final int READER = 2;
    static final String[] SCRIPTS = {"scriptlock", "scripthome", "scriptclock"};

    // keeps only the scripts that run here and show what they should
    void scripts(Design d) {
        android.graphics.Point s = new android.graphics.Point();
        getWindowManager().getDefaultDisplay().getRealSize(s);
        int w = Math.min(s.x, s.y), h = Math.max(s.x, s.y);
        for (int i = 0; i < 3; i++) {
            File f = file(d, SCRIPTS[i]);
            if (!f.exists()) continue;
            boolean ok = false;
            if (i == 2) ok = ClockWidget.shot(this, f, 1000, 480) != null;
            else try {
                Maml m = new Maml(f, Locale.getDefault());
                m.size(w, h);
                m.settle(6000, System.currentTimeMillis());
                ok = i == 1 ? m.draw(null) != m.nothing() : m.told;
                if (i == 0) d.lockBottom = Math.max(.12f, Math.min(.62f, m.bottom / h));
            } catch (Exception | OutOfMemoryError ignored) {}
            if (!ok) delete(f);
        }
    }

    boolean scripted(Design d) { return d.clock.equals(Digits.SCRIPT) && file(d, SCRIPTS[0]).exists() || file(d, SCRIPTS[1]).exists(); }

    // files of the open theme for the live wallpaper; false: it could not be done
    boolean toScripts(Design d) {
        try {
            File dir = Motion.dir(this);
            dir.mkdirs();
            for (String n : new String[]{"wall", "lock"}) {
                File from = file(d, n, ".jpg"), to = new File(dir, n.equals("wall") ? "home.jpg" : "lock.jpg");
                if (from.exists()) copy(from, to); else to.delete();
            }
            for (int i = 0; i < 2; i++) {
                File from = file(d, SCRIPTS[i]), to = ScriptWallpaper.folder(this, i == 0 ? "lock" : "home");
                delete(to);
                File[] l = i == 0 && !d.clock.equals(Digits.SCRIPT) ? null : from.listFiles();
                if (l == null) continue;
                to.mkdirs();
                for (File f : l) copy(f, new File(to, f.getName()));
            }
            return true;
        } catch (Exception e) { ui(() -> toast(e.getClass().getSimpleName() + ": " + e.getMessage())); return false; }
    }

    // the script of the theme as the wallpaper, without asking; false: the system wants its own window for that
    boolean scriptNow(Design d) {
        if (!toScripts(d)) return false;
        if (!ScriptWallpaper.on(this)) {
            String r = Shell.ready() ? Shell.wallpaper(new ComponentName(this, ScriptWallpaper.class)) : "no Shizuku";
            for (int i = 0; i < 20 && r.isEmpty() && !ScriptWallpaper.on(this); i++) android.os.SystemClock.sleep(150);
            prefs().edit().putString("liveLog", r.isEmpty() ? "taken, on " + ScriptWallpaper.on(this) : r).apply();
            if (!ScriptWallpaper.on(this)) return false;
        }
        Motion.changed(this);
        freeLock();
        return true;
    }

    // after applying a theme: our wallpaper, if it is on, and the widget take the new files
    void theirs(Design d) {
        try { ShareProvider.put(this, d, partsDir(d), file(d, "wall", ".jpg"), file(d, "lock", ".jpg"), d.font.isEmpty() ? null : file(d, "font"), file(d, SCRIPTS[2])); } catch (Exception e) { prefs().edit().putString("shareLog", e.toString()).apply(); }
        android.app.WallpaperInfo now = android.app.WallpaperManager.getInstance(this).getWallpaperInfo();
        if (scripted(d) && now != null && now.getComponent().equals(new ComponentName(this, ScriptWallpaper.class)) && toScripts(d)) { Motion.changed(this); freeLock(); }
        if (!scripted(d)) ScriptWallpaper.noClock(this);
        if (file(d, SCRIPTS[2]).exists() && android.appwidget.AppWidgetManager.getInstance(this).getAppWidgetIds(new ComponentName(this, ClockWidget.class)).length > 0) toWidget(d);
    }

    void toWidget(Design d) {
        File[] l = file(d, SCRIPTS[2]).listFiles();
        if (l == null) return;
        File to = ClockWidget.folder(this);
        try { delete(to); to.mkdirs(); for (File f : l) copy(f, new File(to, f.getName())); } catch (Exception e) { ui(() -> toast(e.getClass().getSimpleName() + ": " + e.getMessage())); }
        ClockWidget.again(this);
    }

    void widget() {
        Design d = cur;
        work(() -> {
            toWidget(d);
            ui(() -> {
                android.appwidget.AppWidgetManager m = android.appwidget.AppWidgetManager.getInstance(this);
                ComponentName c = new ComponentName(this, ClockWidget.class);
                if (m.getAppWidgetIds(c).length > 0) toast(t("The widget on the home screen is updated", "Віджет на столі оновлено"));
                else if (!m.isRequestPinAppWidgetSupported() || !m.requestPinAppWidget(c, null, null)) toast(t("Add it by hand: hold the home screen, Widgets, Nubia Themes", "Додай вручну: утримуй стіл, Віджети, Nubia Themes"));
            });
        });
    }

    // ---- live wallpapers with a transition

    void motion() {
        Design d = cur;
        try {
            File home = file(d, "wall", ".jpg"), lock = file(d, "lock", ".jpg"), dir = Motion.dir(this), film = new File(dir, "film");
            if (!home.exists() && !lock.exists()) { ui(() -> toast(t("Choose wallpapers for the theme first", "Спершу вибери шпалери для теми"))); return; }
            dir.mkdirs();
            for (Object[] f : new Object[][]{{home, "home.jpg"}, {lock, "lock.jpg"}}) {
                File to = new File(dir, (String) f[1]);
                if (((File) f[0]).exists()) copy((File) f[0], to); else to.delete();
            }
            delete(film);
            File[] l = file(d, "film").listFiles();
            boolean light = false;
            if (l != null && l.length > 0) {
                film.mkdirs();
                for (File f : l) copy(f, new File(film, f.getName()));
                // a frame that is opaque in its corners is a picture on black
                Bitmap b = BitmapFactory.decodeFile(l[l.length / 2].getPath());
                light = b != null && b.getPixel(2, 2) >>> 24 > 250 && b.getPixel(b.getWidth() - 3, b.getHeight() - 3) >>> 24 > 250;
            }
            Motion.prefs(this).edit().putInt("accent", d.accent).putBoolean("light", light).apply();
            ui(() -> live(MotionWallpaper.class));
        } catch (Exception e) { ui(() -> toast(e.getClass().getSimpleName() + ": " + e.getMessage())); }
    }

    // Xiaomi's super wallpapers rebuilt for other phones (by linuxct) are ordinary live wallpapers. They fly from the always-on
    // display to the lock screen only when Xiaomi's setting aod_using_super_wallpaper is on, otherwise they start at the lock screen
    void planets() {
        List<android.content.pm.ServiceInfo> l = new ArrayList<>();
        for (android.content.pm.ResolveInfo r : getPackageManager().queryIntentServices(new Intent("android.service.wallpaper.WallpaperService"), android.content.pm.PackageManager.GET_META_DATA))
            if (r.serviceInfo.packageName.startsWith("com.miui.miwallpaper") && !r.serviceInfo.name.contains("Preview")) l.add(r.serviceInfo);
        if (l.isEmpty()) {
            boolean old = Build.SUPPORTED_32_BIT_ABIS.length > 0;
            new AlertDialog.Builder(this).setTitle(t("Xiaomi super wallpaper", "Супершпалери Xiaomi"))
                    .setMessage(t("None installed. Install the APK of Mars, Earth or Saturn made for other phones (by linuxct), then press this button again.", "Жодних не встановлено. Установи APK Марса, Землі чи Сатурна, зроблений для інших телефонів (автор linuxct), і натисни цю кнопку ще раз.")
                            + (old ? "" : t("\n\nThis phone runs only 64-bit apps, and some of these are 32-bit: they will not install.", "\n\nЦей телефон запускає лише 64-бітні програми, а частина цих шпалер 32-бітна: такі не встановляться.")))
                    .setPositiveButton("OK", null).show();
            return;
        }
        String[] n = new String[l.size()];
        for (int i = 0; i < n.length; i++) n[i] = label(l.get(i).packageName);
        android.content.DialogInterface.OnClickListener go = (x, i) -> shizuku(() -> new AlertDialog.Builder(this).setTitle(n[i])
                .setMessage(t("From the lock screen: the big planet is there at once when the screen wakes, then the landing. The reliable way.\n\nFrom the always-on display: the flight begins at the small planet. This ROM hides wallpapers while the screen sleeps, so the surface may show on the lock screen instead.",
                        "З блокування: велика планета є одразу після пробудження, далі посадка. Це надійний варіант.\n\nЗ AOD: політ починається від маленької планети. Ця прошивка ховає шпалери, поки екран спить, тому на блокуванні може з'явитися поверхня."))
                .setPositiveButton(t("From the lock screen", "З блокування"), (y, w) -> work(() -> planet(l.get(i), false)))
                .setNegativeButton(t("From the AOD", "З AOD"), (y, w) -> work(() -> planet(l.get(i), true))).show());
        if (n.length == 1) go.onClick(null, 0); else new AlertDialog.Builder(this).setTitle(t("Xiaomi super wallpaper", "Супершпалери Xiaomi")).setItems(n, go).show();
    }

    // a lighter scene for the super wallpaper in use. It forgets this when its process starts anew, so the choice is a button, not a setting
    void smoother() {
        android.app.WallpaperInfo now = android.app.WallpaperManager.getInstance(this).getWallpaperInfo();
        if (now == null || !now.getPackageName().startsWith("com.miui.miwallpaper")) { toast(t("Set a Xiaomi super wallpaper first", "Спершу постав супершпалери Xiaomi")); return; }
        float[] v = {.75f, .6f, .5f, .4f};
        String[] n = {t("75 %: as it was", "75 %: як було"), t("60 %: a little softer", "60 %: трохи м'якша картинка"), "50 %", t("40 %: the lightest", "40 %: найлегше")};
        new AlertDialog.Builder(this).setTitle(t("Resolution of the scene", "Роздільність сцени")).setItems(n, (x, i) -> {
            startActivity(new Intent(this, ScaleActivity.class).putExtra("scale", v[i]));
            if (Shell.ready()) work(() -> Shell.run("cmd package compile -m speed " + now.getPackageName())); // its Java part ahead of time
        }).show();
    }

    void planet(android.content.pm.ServiceInfo s, boolean fromAod) {
        Shell.run("settings put secure aod_using_super_wallpaper " + (fromAod ? 1 : 0));
        Design d = cur;
        try { // its picture of the always-on display: the planet without the empty space
            int id = s.metaData == null ? 0 : s.metaData.getInt("aod_small_preview");
            Bitmap b = id == 0 ? null : BitmapFactory.decodeResource(getPackageManager().getResourcesForApplication(s.applicationInfo), id);
            if (b != null) {
                int w = b.getWidth(), h = b.getHeight(), top = h, end = 0;
                int[] p = new int[w * h];
                b.getPixels(p, 0, w, 0, 0, w, h);
                for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) if (Color.red(p[y * w + x]) + Color.green(p[y * w + x]) + Color.blue(p[y * w + x]) > 60) { top = Math.min(top, y); end = Math.max(end, y + 1); }
                if (end > top) {
                    top = Math.max(0, top - h / 60);
                    end = Math.min(h, end + h / 60);
                    Bitmap m = Bitmap.createScaledBitmap(Bitmap.createBitmap(b, 0, top, w, end - top), 1080, Math.round(1080f * (end - top) / w), true);
                    try (OutputStream o = new FileOutputStream(file(d, "aod"))) { m.compress(Bitmap.CompressFormat.PNG, 100, o); }
                    d.aod = "own";
                    save();
                    setAod();
                }
            }
        } catch (Throwable e) { ui(() -> toast("AOD: " + e.getClass().getSimpleName())); }
        ui(() -> { if (cur == d) refresh(false); live(new ComponentName(s.packageName, s.name)); });
    }

    File file(Design d, String kind, String ext) { return new File(getFilesDir(), kind + "_" + d.key + ext); }

    void live(Class<?> k) { live(new ComponentName(this, k)); }

    void live(ComponentName c) {
        Motion.changed(this);
        android.app.WallpaperInfo now = android.app.WallpaperManager.getInstance(this).getWallpaperInfo();
        if (now != null && now.getComponent().equals(c)) { freeLock(); toast(t("Updated", "Оновлено")); return; }
        Intent i = new Intent(android.app.WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).putExtra(android.app.WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, c);
        try { startActivityForResult(i, SET_LIVE); }
        catch (Exception e) {
            try { startActivityForResult(new Intent(android.app.WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER), SET_LIVE); toast(t("Choose Nubia Themes in the list", "Вибери Nubia Themes у списку")); }
            catch (Exception x) { toast(t("The phone has no screen for live wallpapers", "У телефоні немає вікна живих шпалер")); }
        }
    }

    // a picture set for the lock screen alone would cover the live wallpaper there
    void freeLock() {
        android.app.WallpaperManager m = android.app.WallpaperManager.getInstance(this);
        android.app.WallpaperInfo now = m.getWallpaperInfo();
        if (now == null || !now.getPackageName().equals(getPackageName()) && !now.getPackageName().startsWith("com.miui.miwallpaper")) return;
        work(() -> { try { m.clear(android.app.WallpaperManager.FLAG_LOCK); } catch (Exception ignored) {} });
    }

    void ownVideo(Uri u) {
        toast(t("Copying the video…", "Копіюю відео…"));
        Design d = cur;
        work(() -> {
            android.media.MediaMetadataRetriever r = new android.media.MediaMetadataRetriever();
            try {
                File dir = Motion.dir(this), tmp = new File(dir, "video_new");
                dir.mkdirs();
                try (InputStream in = getContentResolver().openInputStream(u); OutputStream o = new FileOutputStream(tmp)) { pump(in, o); }
                r.setDataSource(tmp.getPath());
                int ms = Integer.parseInt(r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION));
                if (ms < 500) throw new java.io.IOException(t("the video is too short", "відео закоротке"));
                Bitmap first = r.getScaledFrameAtTime(0, android.media.MediaMetadataRetriever.OPTION_CLOSEST, 1080, 1080);
                ui(() -> videoPoint(d, r, tmp, ms, first));
            } catch (Throwable e) {
                try { r.release(); } catch (Exception ignored) {}
                ui(() -> toast(t("Could not read the video: ", "Не вдалося прочитати відео: ") + e.getMessage()));
            }
        });
    }

    // where the video waits on the lock screen
    void videoPoint(Design d, android.media.MediaMetadataRetriever r, File tmp, int ms, Bitmap first) {
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setPadding(dp(20), dp(8), dp(20), 0);
        android.widget.ImageView pic = new android.widget.ImageView(this);
        v.addView(pic, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(320)));
        TextView at = text("", 14, TEXT, false);
        v.addView(at);
        SeekBar b = new SeekBar(this);
        b.setMax(100);
        v.addView(b);
        Runnable show = () -> {
            int p = b.getProgress();
            work(() -> {
                Bitmap m = null;
                synchronized (r) { try { m = r.getScaledFrameAtTime(ms * 10L * p, android.media.MediaMetadataRetriever.OPTION_CLOSEST, 720, 720); } catch (Throwable ignored) {} }
                Bitmap f = m;
                ui(() -> { if (f != null && b.getProgress() == p) pic.setImageBitmap(f); });
            });
        };
        b.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar x, int p, boolean user) { at.setText(String.format(Locale.ROOT, t("Lock screen at %.1f s of %.1f", "Блокування на %.1f с із %.1f"), ms * p / 100000f, ms / 1000f)); }
            @Override public void onStartTrackingTouch(SeekBar x) {}
            @Override public void onStopTrackingTouch(SeekBar x) { show.run(); }
        });
        b.setProgress(50);
        show.run();
        new AlertDialog.Builder(this).setTitle(t("Where to stop on the lock screen?", "Де зупинитися на блокуванні?")).setView(v).setCancelable(false)
                .setPositiveButton(t("Set", "Поставити"), (x, w) -> {
                    int stop = ms * b.getProgress() / 100;
                    work(() -> { synchronized (r) { try { r.release(); } catch (Exception ignored) {} } });
                    if (!tmp.renameTo(new File(Motion.dir(this), "video"))) { toast("rename"); return; }
                    Motion.prefs(this).edit().putInt("stop", stop).apply();
                    // the first frame suits the always-on display when the theme has nothing else for it
                    if (d.aod.isEmpty() && first != null) try (OutputStream o = new FileOutputStream(file(d, "aod"))) { first.compress(Bitmap.CompressFormat.PNG, 100, o); d.aod = "own"; save(); if (cur == d) refresh(false); } catch (Exception ignored) {}
                    live(VideoWallpaper.class);
                })
                .setNegativeButton(t("Cancel", "Скасувати"), (x, w) -> work(() -> { synchronized (r) { try { r.release(); } catch (Exception ignored) {} } tmp.delete(); })).show();
    }

    // ---- font. The system's theme service copies it to /data/resource-cache/font and writes the path into the setting custom_font;
    // every app then draws its text with it. ZTE Themes asks the same service in the same way

    void showFont() {
        if (fontView == null) return;
        File f = file(cur, "font");
        fontView.setTypeface(android.graphics.Typeface.DEFAULT);
        fontView.setText(t("Not chosen", "Не вибрано"));
        fontText.setText(t("A .ttf, .otf, .ttc or .mtz file; several files or a .zip of one family give real light and bold weights. Set separately from the theme, no Shizuku needed.",
                "Файл .ttf, .otf, .ttc або .mtz зі шрифтом; кілька файлів або .zip однієї родини дадуть справжні тонкі й жирні накреслення. Ставиться окремо від теми, Shizuku не потрібен."));
        if (cur.font.isEmpty() || !f.exists()) return;
        android.graphics.Typeface tf = null;
        for (int i = 1; i >= 0 && tf == null; i--) try { tf = new android.graphics.Typeface.Builder(f).setTtcIndex(i).build(); } catch (Exception ignored) {}
        if (tf == null) { fontText.setText(t("The phone cannot read this font", "Телефон не може прочитати цей шрифт")); return; }
        fontView.setTypeface(tf);
        fontView.setText(cur.font + "\n" + t("The quick brown fox 0123456789", "Ґава їсть щось, єнот мружиться 0123456789"));
        Design d = cur;
        work(() -> {
            try {
                byte[] b = bytes(f);
                String no = !Fonts.has(b, Fonts.MUST[0]) ? t("Latin letters or digits", "латинських літер чи цифр") : !Fonts.has(b, Fonts.MUST[1]) ? t("Cyrillic letters", "кирилиці") : !Fonts.has(b, Fonts.MUST[2]) ? t("the letters ґ є і ї", "літер ґ є і ї") : null;
                String m = no != null ? t("The font has no " + no + ": the phone will draw them with its own.", "У шрифті немає " + no + ": їх телефон малюватиме своїм шрифтом.")
                        : Fonts.collection(b) ? t("Several weights in one file.", "Кілька накреслень в одному файлі.") : t("One weight: the phone makes the bold one itself.", "Одне накреслення: жирне телефон зробить сам.");
                ui(() -> { if (cur == d && fontText != null) fontText.setText(m); });
            } catch (Exception ignored) {}
        });
    }

    void ownFont(Intent data) {
        List<Uri> l = new ArrayList<>();
        if (data.getClipData() != null) for (int i = 0; i < data.getClipData().getItemCount(); i++) l.add(data.getClipData().getItemAt(i).getUri());
        else if (data.getData() != null) l.add(data.getData());
        Design d = cur;
        work(() -> {
            try {
                List<Fonts.Face> faces = new ArrayList<>();
                for (Uri u : l) try (InputStream in = getContentResolver().openInputStream(u)) { Fonts.read(in, faces); }
                StringBuilder n = new StringBuilder();
                byte[] b = Fonts.pack(faces, n);
                File tmp = new File(getFilesDir(), "font_tmp"); // the old file may be mapped by the sample on screen: replaced, not overwritten
                try (OutputStream o = new FileOutputStream(tmp)) { o.write(b); }
                if (!tmp.renameTo(file(d, "font"))) throw new java.io.IOException("rename");
                ui(() -> { d.font = n.length() == 0 ? t("Own font", "Свій шрифт") : n.toString(); save(); if (cur == d) showFont(); });
            } catch (Throwable e) { ui(() -> toast(t("Not a font: ", "Це не шрифт: ") + e.getMessage())); }
        });
    }

    // the path of the font in use; null: none or not readable
    String fontNow() {
        try { return Settings.System.getString(getContentResolver(), "custom_font"); } catch (Throwable ignored) {} // hidden from apps on some versions
        if (Shell.ready()) { String s = Shell.run("settings get system custom_font"); return s.equals("null") ? null : s; }
        try { return (String) android.content.res.Configuration.class.getField("customFont").get(getApplicationContext().getResources().getConfiguration()); } catch (Throwable e) { return null; }
    }

    // The system swaps the font inside running apps for plain text only: bold and named typefaces are objects an app makes once and keeps,
    // the keyboard among them. A restarted app makes them anew
    void afterFont() {
        if (isFinishing()) return;
        new AlertDialog.Builder(this).setTitle(t("Restart the apps?", "Перезапустити програми?"))
                .setMessage(t("Bold text and the keyboard keep the old font until they are restarted. I will close the apps in the background and restart the keyboard; what is playing or working stays.\n\nApps that bring a font of their own will not change.",
                        "Жирний текст і клавіатура тримають старий шрифт, доки їх не перезапустити. Закрию програми, що у фоні, і перезапущу клавіатуру; те, що грає чи працює, не чіпатиму.\n\nПрограми зі своїм вбудованим шрифтом не зміняться."))
                .setPositiveButton(t("Restart", "Перезапустити"), (a, w) -> shizuku(() -> work(() -> { String m = restartApps(); ui(() -> toast(m)); })))
                .setNegativeButton(t("Later", "Пізніше"), null).show();
    }

    String restartApps() {
        Shell.run("am kill-all");
        String ime = Shell.run("settings get secure default_input_method");
        if (!ime.matches("[\\w.]+/[\\w.$]+")) return t("The apps are closed; the keyboard was not found", "Програми закрито; клавіатуру не знайдено");
        // a stopped keyboard is no longer the chosen one, so it is chosen again; tried twice, the user must not be left without it
        String now = Shell.run("am force-stop " + ime.substring(0, ime.indexOf('/')) + "; for i in 1 2; do sleep 1; ime enable '" + ime + "' >/dev/null; ime set '" + ime + "' >/dev/null; done; settings get secure default_input_method");
        prefs().edit().putString("fontLog", prefs().getString("fontLog", "") + "\nkeyboard " + ime + " -> " + now).apply();
        return now.equals(ime) ? t("Restarted. For the notifications restart the phone", "Перезапущено. Щоб оновились і старі сповіщення, перезавантаж телефон")
                : t("The keyboard changed: choose yours in the system's settings", "Клавіатура змінилась: вибери свою в налаштуваннях системи");
    }

    // the name of the font in use; "": the phone's own
    String phoneFont() {
        String now = fontNow(), log = prefs().getString("fontLog", "").split("\n")[0];
        if (now == null || now.isEmpty() || now.contains("default")) return "";
        if (now.equals(prefs().getString("fontPath", ""))) return prefs().getString("fontName", "?");
        if (log.endsWith("now " + now) && log.contains(", answered")) return log.substring(0, log.indexOf(", answered")); // set by an older version of this app
        try { String n = Fonts.face(bytes(new File(now))).name; if (!n.isEmpty()) return n; } catch (Throwable ignored) {} // usually closed to apps
        return t("set by another app", "поставлений іншою програмою");
    }

    // A theme has no say in the font: the one of the theme before stays, and the new theme does not look as it should. Asked, not done:
    // the user may have chosen it for all of them
    void checkFont(Design d) {
        work(() -> {
            String f = phoneFont(), pair = f + "|" + d.key + "|" + d.font;
            if (f.equals(d.font) || prefs().getStringSet("fontKept", new java.util.HashSet<>()).contains(pair)) return;
            ui(() -> {
                if (d != cur || isFinishing()) return;
                boolean stock = d.font.isEmpty();
                new AlertDialog.Builder(this).setTitle(t("Font", "Шрифт"))
                        .setMessage(stock ? t("The phone still has the font «" + f + "», set earlier. This theme has none of its own.", "На телефоні лишився шрифт «" + f + "», поставлений раніше. У цій темі свого шрифту немає.")
                                : t("This theme has the font «" + d.font + "», and the phone has " + (f.isEmpty() ? "its own." : "«" + f + "»."), "У цій темі шрифт «" + d.font + "», а на телефоні " + (f.isEmpty() ? "стоковий." : "«" + f + "».")))
                        .setPositiveButton(stock ? t("Back to stock", "Повернути стоковий") : t("Set the theme's", "Поставити з теми"), (a, w) -> work(() -> setFont(stock)))
                        .setNegativeButton(t("Leave", "Залишити"), (a, w) -> {
                            java.util.Set<String> k = new java.util.HashSet<>(prefs().getStringSet("fontKept", new java.util.HashSet<>()));
                            k.add(pair);
                            prefs().edit().putStringSet("fontKept", k).apply();
                        }).show();
            });
        });
    }

    void setFont(boolean stock) {
        String msg;
        try {
            android.os.IBinder s = (android.os.IBinder) Class.forName("android.os.ServiceManager").getMethod("getService", String.class).invoke(null, "themes");
            if (s == null) throw new java.io.IOException(t("the theme service does not answer apps", "служба тем не відповідає додаткам"));
            String was = fontNow(), name = "nt_" + Long.toString(System.currentTimeMillis(), 36), path = "content://" + FontProvider.AUTHORITY + "/" + name;
            if (!prefs().contains("fontOld")) prefs().edit().putString("fontOld", was != null && was.contains("default") ? was : "").apply(); // other files are deleted by the system when replaced
            if (stock) { path = prefs().getString("fontOld", ""); name = "default_font_id"; }
            else copy(file(cur, "font"), FontProvider.file(this));
            java.util.concurrent.CountDownLatch done = new java.util.concurrent.CountDownLatch(1);
            boolean[] ok = {false};
            android.content.BroadcastReceiver r = new android.content.BroadcastReceiver() {
                @Override public void onReceive(android.content.Context c, Intent i) { ok[0] = i.getBooleanExtra("change_result", false); done.countDown(); }
            };
            android.content.IntentFilter f = new android.content.IntentFilter("com.zte.fontManager.FONT_APPLY_FINISH");
            if (Build.VERSION.SDK_INT >= 33) getApplicationContext().registerReceiver(r, f, android.content.Context.RECEIVER_EXPORTED); else getApplicationContext().registerReceiver(r, f);
            boolean answered;
            android.os.Parcel a = android.os.Parcel.obtain(), b = android.os.Parcel.obtain();
            try {
                a.writeInterfaceToken("android.mifavor.IThemeService");
                a.writeString(path);
                a.writeString(name);
                a.writeFloat(0); // the text size stays
                a.writeInt(stock ? 1 : 0);
                if (!s.transact(2, a, b, 0)) throw new java.io.IOException("transact");
                b.readException();
                answered = done.await(12, java.util.concurrent.TimeUnit.SECONDS);
            } finally { a.recycle(); b.recycle(); getApplicationContext().unregisterReceiver(r); }
            String now = fontNow();
            if (stock && answered && ok[0]) prefs().edit().remove("fontOld").remove("fontPath").remove("fontName").apply();
            else if (!stock && now != null) prefs().edit().putString("fontPath", now).putString("fontName", cur.font).apply();
            prefs().edit().putString("fontLog", (stock ? "stock" : cur.font) + ", answered " + answered + " " + ok[0] + ", was " + was + ", now " + now).apply();
            boolean done1 = answered && ok[0] || now != null && now.endsWith(name);
            if (done1) ui(this::afterFont);
            msg = done1 ? stock ? t("The phone's font is back", "Стоковий шрифт повернуто") : t("The font is set", "Шрифт поставлено")
                    : t("The system did not change the font. Send me the report", "Система не змінила шрифт. Скопіюй звіт і надішли");
        } catch (Throwable e) {
            Throwable c = e.getCause() != null ? e.getCause() : e;
            msg = t("Not set: ", "Не вийшло: ") + c.getClass().getSimpleName() + ": " + c.getMessage();
            prefs().edit().putString("fontLog", msg).apply();
        }
        String m = msg;
        ui(() -> toast(m));
    }

    static void copy(File a, File b) throws java.io.IOException {
        try (InputStream in = new FileInputStream(a); OutputStream o = new FileOutputStream(b)) { pump(in, o); }
    }
    static void pump(InputStream in, OutputStream o) throws java.io.IOException { byte[] b = new byte[65536]; for (int n; (n = in.read(b)) > 0; ) o.write(b, 0, n); }

    // ---- themes of other phones

    File packDir(Design d) { return new File(getFilesDir(), "import_" + d.key); }

    File partsDir(Design d) { return new File(getFilesDir(), "parts_" + d.key); }

    void importHelp() {
        new AlertDialog.Builder(this).setTitle(t("Theme from another phone", "Тема з іншого телефона"))
                .setMessage(t("Xiaomi/Redmi/Poco (.mtz), Huawei/Honor (.hwt), Oppo/Realme (.theme), ZTE/Nubia (.zip).\n\nA file with icons or a font only will do too: it can be added to the open theme.\n\nTaken: app icons, wallpapers, colours, status bar icons, panel tiles, Settings icons, the font, the AOD picture or animation. The layout of the other system (its panel, lock screen, widgets) does not exist here and is left out.",
                        "Xiaomi/Redmi/Poco (.mtz), Huawei/Honor (.hwt), Oppo/Realme (.theme), ZTE/Nubia (.zip).\n\nПідійде й файл лише зі значками чи шрифтом: його можна додати до відкритої теми.\n\nБереться: значки програм, шпалери, кольори, значки рядка стану, плитки шторки, значки Налаштувань, шрифт, картинка або анімація AOD. Розмітки іншої системи (її шторки, екрана блокування, віджетів) тут немає, тому вона пропускається."))
                .setPositiveButton(t("Choose a file", "Вибрати файл"), (d, w) -> pick("*/*", PICK_THEME)).setNegativeButton(t("Cancel", "Скасувати"), null).show();
    }

    void importTheme(Uri u) {
        if (busy) return;
        busy = true;
        toast(t("Reading the theme…", "Читаю тему…"));
        Design d = new Design();
        d.accent = cur.accent;
        String file = "";
        try (android.database.Cursor c = getContentResolver().query(u, new String[]{android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null)) { if (c != null && c.moveToFirst()) file = String.valueOf(c.getString(0)); } catch (Exception ignored) {}
        String fallback = file.replaceAll("\\.[A-Za-z0-9]+$", "");
        work(() -> {
            File dir = packDir(d), pts = partsDir(d);
            Importer im = null;
            String err = null;
            try {
                dir.mkdirs();
                pts.mkdirs();
                List<Icons.App> had = this.all, all = had != null ? had : icons.apps();
                this.all = all;
                Map<String, File> to = new java.util.HashMap<>();
                to.put("home", new File(getFilesDir(), "wall_" + d.key + ".jpg"));
                to.put("lock", new File(getFilesDir(), "lock_" + d.key + ".jpg"));
                to.put("aod", file(d, "aod"));
                to.put("aodgif", file(d, "aodgif"));
                to.put("font", file(d, "font"));
                to.put("film", file(d, "film"));
                for (String s : SCRIPTS) to.put(s, file(d, s));
                im = new Importer(dir, pts, to, Importer.names(all));
                try (InputStream in = new java.io.BufferedInputStream(getContentResolver().openInputStream(u))) { im.read(in); }
                if (im.icons == 0 && !im.home && !im.lock && im.accent == 0 && im.font.isEmpty() && !im.clock && !im.aod) err = t("Nothing usable found: no icons, wallpapers or colours. The file may be encrypted or of another kind.", "Нічого придатного не знайдено: ні значків, ні шпалер, ні кольорів. Можливо, файл зашифрований або іншого типу.");
            } catch (Throwable e) { err = e.getClass().getSimpleName() + ": " + e.getMessage(); }
            if (err == null) {
                d.name = !im.title.isEmpty() ? im.title : fallback.isEmpty() ? t("Imported", "Імпортована") : fallback;
                int a = im.accent;
                if (a == 0 && im.home) { Bitmap b = BitmapFactory.decodeFile(new File(getFilesDir(), "wall_" + d.key + ".jpg").getPath()); if (b != null) a = Importer.accentOf(b); }
                if (a != 0) d.accent = a;
                if (Importer.poorPlate(dir)) { d.rest = "dark"; d.glyphs = Importer.signColour(dir); } // apps the theme lacks get signs like its own
                if (im.icons > 0) d.icons = "import"; else { delete(dir); d.icons = ""; }
                d.switchOn = im.switchOn;
                if (im.note != null) { d.note = NoteLook.THEME; d.noteTheme = im.note; d.knobs.put("notes", Math.max(20, Math.min(115, Math.round(im.noteCorner * 10 / 28f)))); }
                d.sun = im.sun;
                if (im.clear != null) { d.clear = VolumeLook.THEME; d.clearTheme = im.clear; }
                d.skin = im.skin;
                if (Skin.has(im.skin, Skin.VEIL)) { // its volume panel: glass in most themes, and white signs need it darkened
                    int v = im.skin[Skin.VEIL];
                    boolean glass = v >>> 24 < 0x80;
                    if (glass || Tone.light(v) < .4f) { d.volume = VolumeLook.DARK; d.volumeOpacity = glass ? 50 : 85; if (Skin.has(im.skin, Skin.SLIDER)) d.slider = im.skin[Skin.SLIDER]; }
                }
                if (im.skin != null) d.knobs.put("vwide", 180); // its volume sliders are broad
                if (Skin.has(im.skin, Skin.ROUND) && im.skin[Skin.ROUND] < 92) d.knobs.put("round", Math.max(20, im.skin[Skin.ROUND]));
                if (im.tileSign == 0 && Skin.has(im.skin, Skin.LEFT)) d.panel = PanelLook.THEME;
                else if (im.tileSign != 0) { d.panel = PanelLook.WHITE; d.tiles = im.tileSign; d.opacity = Math.min(78, im.tileOpacity); }
                d.font = im.font;
                scripts(d);
                d.read = READER;
                d.inApps = true;
                if (Pictures.hasStatus(pts)) d.status = "import";
                if (file(d, SCRIPTS[0]).exists()) d.clock = Digits.SCRIPT; else if (im.clock) d.clock = Digits.THEME;
                if (im.aod && !(im.aodTurns && im.clock && !im.aodGif)) d.aod = im.aodGif ? "owngif" : "own"; else if (im.clock) d.aod = "digits";
            } else remove(d);
            boolean[] has = {file(d, SCRIPTS[0]).exists(), file(d, SCRIPTS[1]).exists(), file(d, SCRIPTS[2]).exists(), Grounds.has(pts)};
            String error = err;
            Importer r = im;
            int apps = all == null ? 0 : all.size();
            ui(() -> {
                busy = false;
                if (error != null) { new AlertDialog.Builder(this).setTitle(t("Not imported", "Не імпортовано")).setMessage(error).setPositiveButton("OK", null).show(); return; }
                String yes = t("yes", "є"), no = t("none", "немає");
                new AlertDialog.Builder(this).setTitle(d.name).setMessage(found(t("Icons for your apps: ", "Значки для твоїх програм: ") + r.icons + " / " + apps
                        + t("\nHome wallpaper: ", "\nШпалери: ") + (r.home ? yes : no) + t("\nLock screen wallpaper: ", "\nШпалери блокування: ") + (r.lock ? yes : no)
                        + t("\nAccent: ", "\nАкцент: ") + (r.mono ? t("black and white", "чорно-білий") : r.accent != 0 ? t("from the theme", "з теми") : r.home ? t("from the wallpaper", "зі шпалер") : no) + "\nAOD: " + (r.aod ? r.aodGif ? t("animation", "анімація") : yes : no)
                        + t("\nFont: ", "\nШрифт: ") + (r.font.isEmpty() ? no : r.font)
                        + t("\nStatus bar: ", "\nРядок стану: ") + (Pictures.hasStatus(partsDir(d)) ? yes : no) + t("\nPanel icons: ", "\nЗначки шторки: ") + (Pictures.hasPanel(partsDir(d)) ? yes : no) + t("\nVolume, buttons: ", "\nГучність, кнопки: ") + (Extras.hasVolume(partsDir(d)) || Extras.has(partsDir(d), "nav_") || Extras.has(partsDir(d), "btn_") ? yes : no) + t("\nClock digits: ", "\nЦифри годинника: ") + (r.clock ? yes : no) + t("\nNotifications: ", "\nСповіщення: ") + (r.note != null ? yes : no) + t("\nSettings icons: ", "\nЗначки Налаштувань: ") + (r.settings > 0 ? String.valueOf(r.settings) : no)
                        + t("\nLock screen as in the theme: ", "\nБлокування як у темі: ") + (has[0] ? yes : no) + t("\nMoving wallpaper: ", "\nРухомі шпалери: ") + (has[1] ? yes : no) + t("\nClock widget: ", "\nВіджет годинника: ") + (has[2] ? yes : no) + t("\nBackgrounds of apps: ", "\nТло системних додатків: ") + (has[3] ? yes : no)
                        , no)).setCancelable(false)
                        .setPositiveButton(t("New theme", "Нова тема"), (x, w) -> { designs.add(d); open(d); })
                        .setNegativeButton(t("Add to the open one", "Додати до відкритої"), (x, w) -> mix(d, r))
                        .setNeutralButton(t("Cancel", "Скасувати"), (x, w) -> work(() -> remove(d))).show();
            });
        });
    }

    // what the file has comes first, what it lacks in one line below
    String found(String all, String no) {
        List<String> is = new ArrayList<>(), not = new ArrayList<>();
        for (String x : all.split("\n")) if (x.endsWith(": " + no)) not.add(x.substring(0, x.length() - no.length() - 2).toLowerCase(Locale.getDefault()).replace("aod", "AOD")); else is.add(x);
        return android.text.TextUtils.join("\n", is) + (not.isEmpty() ? "" : t("\n\nNot in the file: ", "\n\nУ файлі немає: ") + android.text.TextUtils.join(", ", not) + ".")
                + (is.size() == 1 ? t("\n\nOnly icons are here. Add them to the open theme to keep the rest of its look.", "\n\nТут лише значки. Щоб решта вигляду лишилася, додай їх до відкритої теми.") : "");
    }

    // parts of a theme just read go into the open one: icons from one file, a font from another
    void mix(Design from, Importer im) {
        Design to = cur;
        List<String> names = new ArrayList<>(), keys = new ArrayList<>();
        File p = partsDir(from);
        if (im.icons > 0) { names.add(t("App icons", "Значки програм") + " (" + im.icons + ")"); keys.add("icons"); }
        if (!im.font.isEmpty()) { names.add(t("Font ", "Шрифт ") + im.font); keys.add("font"); }
        if (im.home) { names.add(t("Wallpaper", "Шпалери")); keys.add("wall"); }
        if (im.lock) { names.add(t("Lock screen wallpaper", "Шпалери блокування")); keys.add("lock"); }
        if (im.accent != 0 || im.home) { names.add(t("Accent colour", "Колір акценту")); keys.add("accent"); }
        if (Pictures.hasStatus(p)) { names.add(t("Status bar icons", "Значки рядка стану")); keys.add("stat_"); }
        if (Pictures.hasPanel(p) || new File(p, "tile.png").exists()) { names.add(t("Panel icons", "Значки шторки")); keys.add("qs_"); }
        if (Extras.hasVolume(p) || Extras.has(p, "nav_") || Extras.has(p, "btn_") || from.clearTheme != null) { names.add(t("Volume, navigation and buttons", "Гучність, навігація, кнопки")); keys.add("extra"); }
        if (im.clock) { names.add(t("Clock digits", "Цифри годинника")); keys.add("digit_"); }
        if (from.noteTheme != null) { names.add(t("Plate of notifications", "Підкладка сповіщень")); keys.add("note"); }
        if (!from.panel.isEmpty()) { names.add(t("Look of the panel and volume", "Вигляд шторки й гучності")); keys.add("panel"); }
        if (Pictures.hasSettings(p)) { names.add(t("Settings icons", "Значки Налаштувань")); keys.add("set_"); }
        if (im.aod) { names.add("AOD"); keys.add("aod"); }
        if (im.film > 0) { names.add(t("Animation for the transition", "Анімація для переходу")); keys.add("film"); }
        for (int i = 0; i < 3; i++) if (file(from, SCRIPTS[i]).exists()) { names.add(i == 0 ? t("Lock screen drawn as in the theme", "Екран блокування як у темі") : i == 1 ? t("Moving wallpaper", "Рухомі шпалери") : t("Clock widget", "Віджет годинника")); keys.add(SCRIPTS[i]); }
        if (Extras.has(p, "home_")) { names.add(t("Folders and dots for the launcher", "Теки й крапки для лаунчера")); keys.add("home_"); }
        if (Grounds.has(p)) { names.add(t("Backgrounds of system apps", "Тло системних додатків")); keys.add("ground_"); }
        boolean[] on = new boolean[keys.size()];
        for (int i = 0; i < on.length; i++) on[i] = keys.size() <= 3 || !keys.get(i).equals("accent"); // from a whole theme the colour is rarely what is wanted
        new AlertDialog.Builder(this).setTitle(t("Add to ", "Додати до «") + to.name + (uk ? "»" : "")).setCancelable(false)
                .setMultiChoiceItems(names.toArray(new String[0]), on, (x, i, v) -> on[i] = v)
                .setPositiveButton(t("Add", "Додати"), (x, w) -> {
                    for (int i = 0; i < on.length; i++) if (on[i]) {
                        String k = keys.get(i);
                        if (k.equals("icons")) { delete(packDir(to)); if (packDir(from).renameTo(packDir(to))) { to.icons = "import"; to.rest = from.rest; } }
                        else if (k.equals("font")) { if (file(from, "font").renameTo(file(to, "font"))) to.font = from.font; }
                        else if (k.equals("wall") || k.equals("lock")) new File(getFilesDir(), k + "_" + from.key + ".jpg").renameTo(new File(getFilesDir(), k + "_" + to.key + ".jpg"));
                        else if (k.startsWith("script")) { delete(file(to, k)); file(from, k).renameTo(file(to, k)); if (k.equals(SCRIPTS[0])) { to.clock = Digits.SCRIPT; to.lockBottom = from.lockBottom; } }
                        else if (k.equals("film")) { delete(file(to, "film")); file(from, "film").renameTo(file(to, "film")); }
                        else if (k.equals("accent")) { to.accent = from.accent; to.tiles = 0; to.switchOn = from.switchOn; }
                        else if (k.equals("note")) { to.note = from.note; to.noteOpacity = 0; to.noteTheme = from.noteTheme; Integer q = from.knobs.get("notes"); if (q != null) to.knobs.put("notes", q); }
                        else if (k.equals("extra")) {
                            for (String q : new String[]{"vol_", "nav_", "btn_"}) if (Extras.has(p, q)) move(p, partsDir(to), q);
                            to.volumeIcons = to.bar = true;
                            if (from.clearTheme != null) { to.clear = from.clear; to.clearTheme = from.clearTheme; }
                        }
                        else if (k.equals("panel")) { to.sun = from.sun; to.panel = from.panel; to.opacity = from.opacity; to.tiles = from.tiles; to.skin = from.skin; to.volume = from.volume; to.volumeOpacity = from.volumeOpacity; to.volumeClear = from.volumeClear; to.slider = from.slider; Integer q = from.knobs.get("round"); if (q != null) to.knobs.put("round", q); q = from.knobs.get("vwide"); if (q != null) to.knobs.put("vwide", q); }
                        else if (k.equals("aod") && from.aod.equals("digits")) { if (Digits.has(partsDir(to)) || Digits.has(p)) { to.aod = "digits"; if (to.clock.isEmpty()) to.clock = Digits.THEME; } }
                        else if (k.equals("aod")) { String n = from.aod.equals("owngif") ? "aodgif" : "aod"; if (file(from, n).renameTo(file(to, n))) to.aod = from.aod; }
                        else {
                            move(p, partsDir(to), k);
                            if (k.equals("stat_")) to.status = "import"; else if (k.equals("digit_")) { to.clock = Digits.THEME; digitsOf = ""; } else if (k.equals("ground_")) to.grounds = true; else to.parts = true;
                        }
                    }
                    remove(from);
                    barOf = "";
                    open(to);
                    toast(t("Added. Press Apply; the font is set separately", "Додано. Натисни «Застосувати»; шрифт ставиться окремо"));
                })
                .setNegativeButton(t("Cancel", "Скасувати"), (x, w) -> work(() -> remove(from))).show();
    }

    private static void move(File from, File to, String k) {
        to.mkdirs();
        File[] old = to.listFiles(), l = from.listFiles();
        if (old != null) for (File f : old) if (part(f, k)) f.delete();
        if (l != null) for (File f : l) if (part(f, k)) f.renameTo(new File(to, f.getName()));
    }

    private static boolean part(File f, String k) { return f.getName().startsWith(k) || k.equals("qs_") && f.getName().equals("tile.png"); }

    static void delete(File dir) { File[] l = dir.listFiles(); if (l != null) for (File f : l) f.delete(); dir.delete(); }

    // every file of a theme
    void remove(Design d) {
        for (String n : new String[]{"wall_" + d.key + ".jpg", "lock_" + d.key + ".jpg", "aod_" + d.key, "aodgif_" + d.key, "font_" + d.key}) new File(getFilesDir(), n).delete();
        delete(ownDir(d));
        delete(packDir(d));
        delete(partsDir(d));
        delete(file(d, "film"));
        for (String s : SCRIPTS) delete(file(d, s));
    }

    void open(Design d) { cur = d; shown = null; section = ""; menuAt = 0; loadWall(); save(); build(); }

    // ---- ready themes: name, accent, tiles, icons, shape, status bar, switches, aod, wallpaper, its two colours

    static final Object[][] READY = {
            {"Neon", "Неон", 0xffff2d95, 0xff7c4dff, "dark", "circle", "thin", "line", "wave", "glow", 0xff0b0616, 0xff1a0b2e},
            {"Forest", "Ліс", 0xff4caf6e, 0, "light", "squircle", "solid", "", "peaks", "hills", 0xffcfe8d5, 0xff123524},
            {"Sunset", "Захід", 0xffff7043, 0, "accent", "rounded", "thin", "", "peaks", "hills", 0xffffb27a, 0xff3b1630},
            {"Mono", "Моно", 0xff9aa4b0, 0, "dark", "square", "dots", "square", "rings", "lines", 0xff000000, 0xff14161a},
            {"Ocean", "Океан", 0xff29b6f6, 0xff0288d1, "shape", "circle", "solid", "outline", "orbit", "sheets", 0xff0a2a43, 0xff041019},
            {"Gold", "Золото", 0xffd9a441, 0, "dark", "octagon", "thin", "square", "orbit", "lines", 0xff0c0a07, 0xff1f180c},
            {"Lavender", "Лаванда", 0xff9575cd, 0, "light", "drop", "dots", "line", "wave", "glow", 0xffe9e2f7, 0xffb9a7e0}};

    void readyList() {
        String[] n = new String[READY.length];
        for (int i = 0; i < n.length; i++) n[i] = t((String) READY[i][0], (String) READY[i][1]);
        new AlertDialog.Builder(this).setTitle(t("Ready themes", "Готові теми")).setItems(n, (x, i) -> {
            Object[] r = READY[i];
            Design d = new Design();
            d.name = n[i]; d.accent = (Integer) r[2]; d.tiles = (Integer) r[3]; d.icons = (String) r[4]; d.shape = (String) r[5];
            d.status = (String) r[6]; d.switches = (String) r[7]; d.aod = (String) r[8];
            android.util.DisplayMetrics m = new android.util.DisplayMetrics();
            getWindowManager().getDefaultDisplay().getRealMetrics(m);
            work(() -> {
                try (OutputStream o = new FileOutputStream(new File(getFilesDir(), "wall_" + d.key + ".jpg"))) {
                    Bitmap b = Art.wallpaper((String) r[9], m.widthPixels, m.heightPixels, (Integer) r[10], (Integer) r[11], d.accent);
                    b.compress(Bitmap.CompressFormat.JPEG, 94, o);
                    b.recycle();
                } catch (Throwable ignored) {}
                ui(() -> { designs.add(d); open(d); });
            });
        }).show();
    }

    String label(String pkg) {
        try { return String.valueOf(getPackageManager().getApplicationInfo(pkg, 0).loadLabel(getPackageManager())); } catch (Exception e) { return "—"; }
    }

    File ownDir(Design d) { return new File(getFilesDir(), "icons_" + d.key); }

    Icons.Style style(Design d) {
        Icons.Style s = new Icons.Style();
        s.kind = d.icons; s.pack = d.pack; s.shape = d.shape; s.accent = glyphs(d); s.own = d.glyphs != 0; s.size = d.size; s.tone = d.tone; s.imported = packDir(d); s.rest = d.rest;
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
            List<Icons.App> had = this.all, all = had != null ? had : icons.apps();
            this.all = all;
            List<Icons.App> l = new ArrayList<>();
            for (String p : new String[]{"com.android.settings", "com.android.camera", "com.zte.camera", "com.android.chrome", "com.google.android.youtube", "org.telegram.messenger", "com.google.android.gm", "com.google.android.apps.maps", "com.android.vending", "com.whatsapp", "com.google.android.apps.photos"})
                for (Icons.App a : all) if (a.pkg.equals(p) && l.size() < 8) l.add(a);
            // the last ones show apps an imported theme has no icon for
            if (s.kind.equals("import")) {
                while (l.size() > 5) l.remove(l.size() - 1);
                for (Icons.App a : all) if (l.size() < 8 && !l.contains(a) && !new File(s.imported, a.pkg + ".png").exists()) l.add(a);
            }
            for (Icons.App a : all) if (l.size() < 8 && !l.contains(a)) l.add(a);
            Bitmap[] b = new Bitmap[l.size()];
            for (int i = 0; i < b.length; i++) {
                try {
                    b[i] = icons.icon(l.get(i), s, ownDir(d), keep);
                    if (b[i] == null) { b[i] = Bitmap.createBitmap(Icons.SIZE, Icons.SIZE, Bitmap.Config.ARGB_8888); android.graphics.drawable.Drawable x = l.get(i).info.loadIcon(getPackageManager()); x.setBounds(0, 0, Icons.SIZE, Icons.SIZE); x.draw(new Canvas(b[i])); }
                } catch (Throwable ignored) {}
            }
            if (had == null) giveBack(); // the names of all apps were read from their files, which stay open until then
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
                    remove(d);
                    designs.remove(d);
                    shown = null;
                    if (designs.isEmpty()) add(); else if (d == cur) cur = designs.get(0);
                    loadWall();
                    save();
                    build();
                }).setNegativeButton(t("Cancel", "Скасувати"), null).show());
        r.addView(x);
        r.setOnClickListener(v -> open(d));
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
                try { id = make(d); toCard(d); } catch (Throwable e) { err = e.getClass().getSimpleName() + ": " + e.getMessage(); }
                String error = err, file = id;
                ui(() -> {
                    busy = false;
                    save();
                    build();
                    AlertDialog.Builder b = new AlertDialog.Builder(this);
                    if (error != null) { b.setTitle(t("Not built", "Не зібрано")).setMessage(error).setPositiveButton("OK", null).show(); return; }
                    b.setTitle(t("Built", "Зібрано")).setMessage("Theme/" + file + ".zip")
                            .setPositiveButton("OK", null)
                            .setNeutralButton(t("Open the page", "Відкрити сторінку"), (a, x) -> page(96)).show();
                });
            });
        });
    }

    // builds the zip where the theme service takes it from, returns its name
    String make(Design c) throws Exception {
        ThemeBuilder.Design d = new ThemeBuilder.Design();
        String old = c.id;
        long t0 = android.os.SystemClock.elapsedRealtime();
        times.setLength(0);
        java.util.concurrent.FutureTask<byte[]> drawn = new java.util.concurrent.FutureTask<>(() -> iconZip(c));
        java.util.concurrent.FutureTask<Map<String, Arsc.Table>> read = new java.util.concurrent.FutureTask<>(this::apps);
        work(drawn);
        work(read);
        c.n++;
        // the file name is the theme's id: ASCII, no dots, and the import page skips names that start with ZT
        String slug = latin(c.name);
        if (slug.isEmpty() || slug.toUpperCase(Locale.ROOT).startsWith("ZT")) slug = "Theme" + (slug.isEmpty() ? "" : "_" + slug);
        d.id = slug + "_" + c.n;
        d.name = c.name.isEmpty() ? d.id : c.name;
        d.accent = c.accent;
        d.tiles = c.tiles;
        d.panel = c.panel;
        d.note = c.note;
        d.noteOpacity = c.noteOpacity;
        d.noteTheme = c.noteTheme;
        d.skin = c.skin;
        d.volume = c.volume;
        d.volumeOpacity = c.volumeOpacity;
        d.volumeClear = c.volumeClear;
        d.slider = c.slider;
        d.clear = c.clear;
        d.clearTheme = c.clearTheme;
        d.sun = c.sun;
        d.opacity = c.opacity;
        d.dim = c.dim;
        d.sizes.putAll(c.knobs);
        try { // the labels keep the font the phone gives them
            android.content.res.Resources r = getPackageManager().getResourcesForApplication("com.android.systemui");
            String f = r.getString(r.getIdentifier("intl_config_bodyFontFamilyMedium", "string", "com.android.systemui"));
            if (!f.isEmpty()) d.labelFont = f;
        } catch (Exception ignored) {}
        d.shape = Shapes.text(c.shape);
        d.shortcut = gradient(c.accent);
        d.status = c.status;
        d.inApps = c.inApps;
        d.switchOn = c.switchOn;
        Map<String, ThemeBuilder.Picture> ui = new LinkedHashMap<>();
        if (c.status.equals("import")) { ui.putAll(Pictures.status(partsDir(c))); Extras.status(partsDir(c), ui); }
        if (c.parts) {
            ThemeBuilder.Picture tile = Pictures.tile(partsDir(c));
            if (tile != null) ui.put("mfv_qs_tile_bg_circle", tile);
            ui.putAll(Pictures.panel(partsDir(c)));
            Extras.buttons(partsDir(c), ui);
            Extras.corners(c.accent, ui);
            d.pictures.put("com.android.settings", Pictures.settings(partsDir(c)));
        }
        if (c.volumeIcons) Extras.volume(partsDir(c), ui);
        if (c.bar) Extras.bar(partsDir(c), ui);
        if (!c.clock.isEmpty()) {
            int tint = c.clockTint ? c.accent : 0;
            Bitmap[] light = Digits.load(c.clock, partsDir(c), file(c, "font"), false, tint), dark = Digits.load(c.clock, partsDir(c), file(c, "font"), true, tint);
            if (light != null && dark != null) Digits.add(light, dark, c.clockSize, ui, d.dimens);
        }
        if (c.clock.equals(Digits.SCRIPT)) {
            Bitmap[] l = c.aod.equals("digits") ? Digits.load(Digits.THEME, partsDir(c), file(c, "font"), false, 0) : null; // the always-on display keeps its digits
            if (l != null) Digits.add(l, l, 100, ui, d.dimens);
            android.graphics.Point s = new android.graphics.Point();
            getWindowManager().getDefaultDisplay().getRealSize(s);
            Digits.hide(c.lockBottom * Math.max(s.x, s.y) / getResources().getDisplayMetrics().density, ui, d.dimens);
            d.noFace = true;
        }
        if (c.grounds) d.grounds = partsDir(c);
        d.windows = c.windows;
        d.windowsTheme = Windows.read(partsDir(c));
        d.pictures.put("com.android.systemui", ui);
        boolean rows = c.parts && Pictures.hasSettings(partsDir(c));
        if (rows && Pictures.darkRows(partsDir(c))) { d.rowPlate = Pictures.ROW; d.rowSign = Pictures.signColour(partsDir(c)); }
        d.plate = rows ? 9 : c.shape.equals("circle") ? -1 : c.shape.equals("square") ? 4 : c.shape.equals("octagon") ? 6 : 10;
        d.switches = c.switches;
        d.knobs = Switches.colouredKnob(c.switches);
        d.images = new ThemeBuilder.Images() {
            @Override public byte[] recolour(byte[] png, Arsc.Tint t) { return Icons.recolour(png, t); }
            @Override public byte[] toggle(String key, String name, byte[] png) { return Icons.toggle(key, name, png); }
        };
        times.append("pictures ").append(android.os.SystemClock.elapsedRealtime() - t0);
        Preview p = new Preview(this, 0);
        p.status = c.status;
        p.bar = c.status.equals("import") ? Pictures.sample(partsDir(c)) : new Bitmap[0];
        p.switches = c.switches;
        p.icons = sample;
        p.accent = c.accent; p.tiles = c.tiles != 0 ? c.tiles : c.accent; p.look = c.panel; p.skin = c.skin; p.opacity = c.opacity; p.dim = c.dim; p.knobs = c.knobs; p.shape = c.shape; p.wallpaper = wall;
        int[] order = {1, 0, 2}; // preview02 is the cover
        for (int i = 0; i < 3; i++) d.extra.put("preview/preview0" + (i + 1) + ".jpg", p.jpeg(order[i]));
        File w = new File(getFilesDir(), "wall_" + c.key + ".jpg");
        if (w.exists()) d.extra.put("wallpaper/wallpaper1.jpg", bytes(w));
        File lk = new File(getFilesDir(), "lock_" + c.key + ".jpg");
        if (lk.exists()) d.extra.put("lockscreen/wallpaper1.jpg", bytes(lk));
        byte[] zip = drawn.get();
        if (zip != null) d.extra.put(Icons.PATH, zip);
        times.append(", icons ").append(android.os.SystemClock.elapsedRealtime() - t0);
        Map<String, Arsc.Table> apps = read.get();
        times.append(", apps ").append(android.os.SystemClock.elapsedRealtime() - t0);
        // the direct apply reads it from here
        try (OutputStream o = new java.io.BufferedOutputStream(new FileOutputStream(ThemeProvider.file(this)), 1 << 16)) { ThemeBuilder.write(o, d, apps); }
        if (!prefs().contains("sd_" + c.key)) prefs().edit().putString("sd_" + c.key, old).apply(); // its file in /sdcard/Theme
        c.id = d.id;
        times.append(", file ").append(android.os.SystemClock.elapsedRealtime() - t0);
        return d.id;
    }

    // the built theme as a file in /sdcard/Theme, in place of its previous one
    void toCard(Design c) throws java.io.IOException {
        String dir = "/sdcard/Theme", old = prefs().getString("sd_" + c.key, "");
        File from = ThemeProvider.file(this);
        if (allFiles()) {
            File f = new File(Environment.getExternalStorageDirectory(), "Theme");
            if (!f.isDirectory() && !f.mkdirs()) throw new java.io.IOException(dir);
            copy(from, new File(f, c.id + ".zip"));
            if (!old.isEmpty() && !old.equals(c.id)) new File(f, old + ".zip").delete();
        } else {
            File tmp = new File(getExternalFilesDir(null), "theme.zip"); // the shell cannot read our own folder
            copy(from, tmp);
            String r = Shell.run("mkdir -p " + dir + " && cp '" + tmp.getPath() + "' '" + dir + "/" + c.id + ".zip' && echo copied"
                    + (old.isEmpty() || old.equals(c.id) ? "" : "; rm -f '" + dir + "/" + old + ".zip'"));
            tmp.delete();
            if (!r.contains("copied")) throw new java.io.IOException(r);
        }
        prefs().edit().putString("sd_" + c.key, c.id).apply();
        if (Shell.ready()) Shell.run("appops set " + ZTE + " MANAGE_EXTERNAL_STORAGE allow");
    }

    // the icons are the longest part, and most changes do not touch them
    byte[] iconZip(Design c) throws Exception {
        Icons i = new Icons(getPackageManager());
        Icons.Style s = style(c);
        java.util.Set<String> keep = new java.util.HashSet<>(c.keep);
        String state = i.state(s, ownDir(c), keep, ver());
        File f = new File(getCacheDir(), "icons_" + c.key + ".zip"), mark = new File(getCacheDir(), "icons_" + c.key + ".txt");
        try { if (f.exists() && mark.exists() && new String(bytes(mark), "UTF-8").equals(state)) return bytes(f); } catch (java.io.IOException ignored) {}
        byte[] zip = i.zip(s, ownDir(c), keep);
        mark.delete();
        if (zip != null) try (OutputStream o = new FileOutputStream(f); OutputStream m = new FileOutputStream(mark)) { o.write(zip); m.write(state.getBytes("UTF-8")); }
        catch (java.io.IOException e) { mark.delete(); }
        return zip;
    }

    final StringBuilder times = new StringBuilder(); // of the last apply, ms from its start: for the report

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
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(4);
        Map<String, java.util.concurrent.Future<Arsc.Table>> l = new LinkedHashMap<>();
        for (String p : ThemeBuilder.APPS) l.put(p, pool.submit(() -> {
            ApplicationInfo a = getPackageManager().getApplicationInfo(p, 0);
            String apk = a.publicSourceDir != null ? a.publicSourceDir : a.sourceDir, k = apk + new File(apk).lastModified();
            Arsc.Table t = TABLES.get(k);
            if (t == null) TABLES.put(k, t = Arsc.read(apk));
            return t;
        }));
        for (Map.Entry<String, java.util.concurrent.Future<Arsc.Table>> e : l.entrySet())
            try { m.put(e.getKey(), e.getValue().get()); } catch (Throwable ignored) {} // not installed here, or unreadable
        pool.shutdown();
        return m;
    }
    private static final Map<String, Arsc.Table> TABLES = new java.util.concurrent.ConcurrentHashMap<>(); // they change only with the apps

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

    String ver() { try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception e) { return "?"; } }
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

    static final String ADAPTER = "com.zte.beautifyadapter";
    // The adapter this was read from (13.0.010.001). Its transaction numbers come from the switch table of onTransact:
    // 15 = applyThemeFromExport(String themeId, String contentUri). The other numbers do real things (8 turns the streamer
    // mode on, 6/7 start and stop trials, 16/17 wallpapers), so never try numbers on a version that was not read
    static final int ADAPTER_VERSION = 13001, APPLY_FROM_EXPORT = 15;

    // Applies the built theme through the ZTE theme adapter: a normal permission is enough to bind, it reads our content://
    // and sends the theme on with its own privileges, so no root. "" only when the system itself reports success, else a log
    String applyDirect(String id) {
        StringBuilder log = new StringBuilder();
        int[] res = {-1};
        android.content.Context app = getApplicationContext();
        java.util.concurrent.CountDownLatch done = new java.util.concurrent.CountDownLatch(1), bound = new java.util.concurrent.CountDownLatch(1);
        android.content.BroadcastReceiver br = new android.content.BroadcastReceiver() {
            @Override public void onReceive(android.content.Context c, Intent i) {
                res[0] = i.getBooleanExtra("change_result", false) ? 1 : 0;
                log.append("THEME_CHANGED ").append(res[0]).append(", reason ").append(i.getIntExtra("change_reason", -1)).append('\n');
                done.countDown();
            }
        };
        android.os.IBinder[] svc = {null};
        android.content.ServiceConnection conn = new android.content.ServiceConnection() {
            @Override public void onServiceConnected(ComponentName n, android.os.IBinder b) { svc[0] = b; bound.countDown(); }
            @Override public void onServiceDisconnected(ComponentName n) {}
        };
        boolean asked = false;
        try {
            long v;
            try { v = getPackageManager().getPackageInfo(ADAPTER, 0).getLongVersionCode(); } catch (Exception e) { return "adapter not installed"; }
            log.append("adapter ").append(v).append('\n');
            if (v != ADAPTER_VERSION) return log.append("unknown adapter version, not calling it").toString();
            android.content.IntentFilter rf = new android.content.IntentFilter("com.mifavor.intent.action.THEME_CHANGED");
            if (Build.VERSION.SDK_INT >= 33) app.registerReceiver(br, rf, android.content.Context.RECEIVER_EXPORTED); else app.registerReceiver(br, rf);
            asked = true;
            if (!app.bindService(new Intent("com.zte.beautifyadapter.intent.action.THEME_APPLY_SERVICE").setPackage(ADAPTER), conn, android.content.Context.BIND_AUTO_CREATE)) return log.append("bind refused").toString();
            if (!bound.await(6, java.util.concurrent.TimeUnit.SECONDS) || svc[0] == null) return log.append("service did not connect").toString();
            Uri uri = Uri.parse("content://" + ThemeProvider.AUTHORITY + "/" + id);
            grantUriPermission(ADAPTER, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            String since = new java.text.SimpleDateFormat("MM-dd HH:mm:ss.SSS", java.util.Locale.US).format(new java.util.Date());
            android.os.Parcel a = android.os.Parcel.obtain(), b = android.os.Parcel.obtain();
            try {
                a.writeInterfaceToken("com.zte.beautifyadapter.IThemeApplyService");
                a.writeString(id); a.writeString(uri.toString()); // the id first: seen in the phone's log
                boolean known = svc[0].transact(APPLY_FROM_EXPORT, a, b, 0);
                b.readException();
                log.append("applyThemeFromExport known=").append(known).append(" rc=").append(known ? b.readInt() : -1).append('\n');
            } catch (Throwable e) { log.append("transact: ").append(e.getClass().getSimpleName()).append(' ').append(e.getMessage()).append('\n'); }
            finally { a.recycle(); b.recycle(); }
            if (done.await(40, java.util.concurrent.TimeUnit.SECONDS) && res[0] == 1) return "";
            if (res[0] == -1) log.append("no THEME_CHANGED in 40 s\n");
            if (Shell.ready()) log.append(Shell.run("logcat -d -v brief -T '" + since + "' | grep -aE 'ThemeApplyService|ThemeManagerUtils|ThemeService|ThemeUtils|OverlayManager|AndroidRuntime|multheme' | head -45 | cut -c1-230"));
            return log.toString();
        } catch (Throwable e) { return log.append("error: ").append(e.getClass().getSimpleName()).append(' ').append(e.getMessage()).toString(); }
        finally {
            if (asked) {
                try { app.unregisterReceiver(br); } catch (Throwable ignore) {}
                try { app.unbindService(conn); } catch (Throwable ignore) {}
            }
        }
    }

    // The theme service and the adapter leave the wallpapers alone: ZTE's own app sets them itself, so here it is our work
    String wallState(Design d) { return d.key + new File(getFilesDir(), "wall_" + d.key + ".jpg").lastModified() + "/" + new File(getFilesDir(), "lock_" + d.key + ".jpg").lastModified(); }

    // digits of another size or look: the clock on the lock screen reads them only when it is put up
    void clockAgain(Design d, boolean put) {
        if (d.clock.isEmpty()) return;
        work(() -> {
            if (!Shell.ready()) { if (put) ui(() -> toast(t("Start Shizuku to put up the clock", "Щоб поставити годинник, запусти Shizuku"))); return; }
            // The broadcast comes before SystemUI has the new resources, and how much before nobody says: a clock put up too early keeps
            // the old size. So it is put up three times. The phone must not fall asleep in between when the screen is locked at once
            android.os.PowerManager.WakeLock awake = ((android.os.PowerManager) getSystemService(POWER_SERVICE)).newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "nubiathemes:clock");
            awake.acquire(60000);
            try {
                StringBuilder l = new StringBuilder();
                String s = "";
                for (int i = 0; i < 3; i++) {
                    android.os.SystemClock.sleep(i == 0 ? 2000 : 4000);
                    if (i == 0 && !put && !Shell.run("settings get system clock_style_index").equals("" + Digits.LOCK_STYLE)) return;
                    s = setClock(true);
                    l.append(clockLog.replace('\n', ' ')).append(" | ");
                }
                l.append("want ").append(d.clockSize).append(" %, ").append(Shell.run("cmd overlay lookup com.android.systemui com.android.systemui:dimen/artword_clock_style_image_height; logcat -d -v time 2>/dev/null | grep -aE 'mClockStyleChangedObserver|KeyguardStatusViewAdapt' | tail -12 | cut -c1-200"));
                prefs().edit().putString("clockLog", l.toString()).apply();
                String r = s;
                ui(() -> toast(r));
            } finally { if (awake.isHeld()) awake.release(); }
        });
    }

    void setWallpapers(Design d) {
        prefs().edit().remove("wallSet").apply();
        if (setPictures(new File(getFilesDir(), "wall_" + d.key + ".jpg"), new File(getFilesDir(), "lock_" + d.key + ".jpg")))
            prefs().edit().putString("wallSet", wallState(d)).apply(); // the next apply leaves them, and what the user puts up instead
    }

    boolean setPictures(File home, File lock) {
        try {
            android.app.WallpaperManager m = android.app.WallpaperManager.getInstance(this);
            int system = android.app.WallpaperManager.FLAG_SYSTEM, locked = android.app.WallpaperManager.FLAG_LOCK;
            if (home.exists()) m.setStream(jpeg(screen(home)), null, true, lock.exists() ? system : system | locked);
            if (lock.exists()) m.setStream(jpeg(screen(lock)), null, true, locked);
            return true;
        } catch (Throwable e) { ui(() -> toast(t("Wallpaper not set: ", "Шпалери не поставлено: ") + e.getClass().getSimpleName() + " " + e.getMessage())); return false; }
    }

    // setBitmap would pack it as PNG, which takes seconds
    static InputStream jpeg(Bitmap b) {
        ByteArrayOutputStream o = new ByteArrayOutputStream(1 << 20);
        b.compress(Bitmap.CompressFormat.JPEG, 97, o);
        return new java.io.ByteArrayInputStream(o.toByteArray());
    }

    // the middle of a picture in the proportions of the screen, not enlarged: a wider one would slide or show its side
    Bitmap screen(File f) throws java.io.IOException {
        Bitmap b = BitmapFactory.decodeFile(f.getPath());
        if (b == null) throw new java.io.IOException(f.getName());
        android.graphics.Point p = new android.graphics.Point();
        getWindowManager().getDefaultDisplay().getRealSize(p);
        int sw = Math.min(p.x, p.y), sh = Math.max(p.x, p.y), w = b.getWidth(), h = b.getHeight(), cw = Math.min(w, Math.round((float) h * sw / sh)), ch = Math.min(h, Math.round((float) w * sh / sw));
        return Bitmap.createBitmap(b, (w - cw) / 2, (h - ch) / 2, cw, ch);
    }

    // asked about once, after the first theme that has a place for it
    boolean wantsWeather(Design d) {
        if (!Weather.town(this).isEmpty() || prefs().getString("townAskedFor", "").equals(d.id)) return false; // once for a theme
        for (int i = 0; i < 3; i++) try {
            File f = new File(file(d, SCRIPTS[i]), "manifest.xml");
            if (f.exists() && new String(bytes(f), java.nio.charset.StandardCharsets.UTF_8).contains("content://weather/")) return true;
        } catch (Exception ignored) {}
        return false;
    }

    void town() {
        EditText e = new EditText(this);
        e.setSingleLine(true);
        e.setHint(t("Town", "Місто"));
        e.setText(Weather.town(this));
        android.widget.FrameLayout f = new android.widget.FrameLayout(this);
        f.setPadding(dp(22), dp(4), dp(22), 0);
        f.addView(e);
        AlertDialog.Builder b = new AlertDialog.Builder(this).setTitle(t("Weather in the theme", "Погода в темі"))
                .setMessage(t("The theme can show the weather on the lock screen and in its clock. Name your town. Its coordinates go to Open-Meteo, a free service; your location is not read.", "Тема вміє показувати погоду на екрані блокування й у своєму годиннику. Напиши своє місто. Його координати йдуть до безкоштовного сервісу Open-Meteo, твоє місцеперебування не зчитується."))
                .setView(f).setPositiveButton(t("Find", "Знайти"), (x, w) -> findTown(e.getText().toString().trim())).setNegativeButton(t("Cancel", "Скасувати"), null);
        if (!Weather.town(this).isEmpty()) b.setNeutralButton(t("Turn off", "Вимкнути"), (x, w) -> { Weather.set(this, null); weatherChanged(); });
        b.show();
    }

    void findTown(String name) {
        if (name.isEmpty()) return;
        work(() -> {
            try {
                List<Weather.Town> l = Weather.find(name);
                String[] n = new String[l.size()];
                for (int i = 0; i < n.length; i++) n[i] = l.get(i).name + "\n" + l.get(i).more;
                ui(() -> {
                    if (n.length == 0) { toast(t("No such town found", "Такого міста не знайдено")); return; }
                    new AlertDialog.Builder(this).setTitle(t("Which one?", "Яке саме?")).setItems(n, (x, i) -> work(() -> {
                        try {
                            Weather.set(this, l.get(i));
                            Weather.load(this);
                            Map<String, Object> now = Weather.rows(this).get(0);
                            ui(() -> toast(now.get("city_name") + ": " + now.get("temperature") + "°, " + now.get("description")));
                        } catch (Exception e) { ui(() -> toast(t("No weather: ", "Погоди немає: ") + e.getMessage())); }
                        weatherChanged();
                    })).show();
                });
            } catch (Exception e) { ui(() -> toast(t("The search did not work: ", "Пошук не вдався: ") + e.getMessage())); }
        });
    }

    void weatherChanged() {
        Motion.changed(this);
        ClockWidget.again(this);
        ui(() -> { if (section.equals("lock")) build(); });
    }

    static volatile MainActivity front; // the window that is there now

    // what is asked after a theme has been applied
    void applied(Design d, boolean drawn, boolean same, boolean pictures) {
        java.util.Set<String> asked = new java.util.HashSet<>(prefs().getStringSet("restAsked", new java.util.HashSet<>()));
        boolean more = !d.font.isEmpty() || !d.aod.isEmpty() || !d.clock.isEmpty() && !(drawn && d.clock.equals(Digits.SCRIPT)) || scripted(d) && !drawn;
        if (more && (asked.add(d.key) || !same || scripted(d) && !drawn)) { prefs().edit().putStringSet("restAsked", asked).apply(); setRest(); } // once for each theme, and when it comes after another
        else if (!wantsWeather(d)) checkFont(d);
        if (wantsWeather(d)) { prefs().edit().putString("townAskedFor", d.id).apply(); town(); }
        if (pictures) new AlertDialog.Builder(this).setTitle(t("Wallpaper of the theme", "Шпалери з теми"))
                .setMessage(t("A live wallpaper is on now. Replace it with the pictures of the theme?", "Зараз увімкнено живі шпалери. Замінити їх картинками з теми?"))
                .setPositiveButton(t("Replace", "Замінити"), (a, w) -> work(() -> setWallpapers(d))).setNegativeButton(t("Keep", "Залишити"), null).show();
    }

    void apply() {
        if (busy) return;
        save();
        {
            long start = android.os.SystemClock.elapsedRealtime();
            busy = true;
            applying = false;
            prefs().edit().putString("applyAt", new java.text.SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US).format(new java.util.Date())).apply();
            refresh(false);
            Design d = cur;
            work(() -> {
                String err = null, out = "";
                try {
                    String id = make(d);
                    ui(() -> { applying = true; refresh(false); });
                    String font = fontNow();
                    out = applyDirect(id);
                    times.append(", font ").append(font).append(" -> ").append(fontNow());
                    prefs().edit().putString("applyLog", out.isEmpty() ? "applied " + id : out).apply();
                } catch (Throwable e) { err = e.getClass().getSimpleName() + ": " + e.getMessage(); }
                String error = err, log = out;
                if (err == null && out.isEmpty()) theirs(d);
                // The same theme once more leaves the wallpaper alone, since another one may have been put up meanwhile. A theme that comes
                // after another brings its own
                boolean good = err == null && out.isEmpty(), same = d.key.equals(prefs().getString("lastTheme", "")), ours = ScriptWallpaper.on(this);
                boolean foreign = android.app.WallpaperManager.getInstance(this).getWallpaperInfo() != null && !ours; // chosen on purpose
                if (good && scripted(d) && !ours && !same && !foreign) ours = scriptNow(d);
                boolean drawn = scripted(d) && ours;
                if (good && d.clock.isEmpty() && prefs().getBoolean("clockBlank", false) && prefs().contains("clockOld") && Shell.ready()) setClock(false); // the theme before had hidden it
                if (good) prefs().edit().putString("lastTheme", d.key).putBoolean("clockBlank", d.clock.equals(Digits.SCRIPT)).apply();
                boolean pictures = !drawn && (new File(getFilesDir(), "wall_" + d.key + ".jpg").exists() || new File(getFilesDir(), "lock_" + d.key + ".jpg").exists());
                boolean living = foreign; // ask first
                times.append(", applied ").append(android.os.SystemClock.elapsedRealtime() - start);
                if (err == null && out.isEmpty() && pictures && !living && (!same || !wallState(d).equals(prefs().getString("wallSet", "")))) setWallpapers(d);
                long took = android.os.SystemClock.elapsedRealtime() - start;
                times.append(", wallpaper ").append(took);
                prefs().edit().putString("times", times.toString()).apply();
                boolean put = clockAfter;
                clockAfter = false;
                // Not in the window: Android makes a new one when the wallpaper or the resources change, and what waits for the old one is lost
                if (good) {
                    if (d.clock.equals(Digits.SCRIPT) && !drawn) { if (Shell.ready() && !Shell.run("settings get system clock_style_index").equals("0")) ScriptWallpaper.clockBack(this, true); } // the others are invisible now
                    else clockAgain(d, put || drawn && d.clock.equals(Digits.SCRIPT));
                    new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> { MainActivity a = front; if (a != null && !a.isFinishing() && !a.isDestroyed() && a.cur.key.equals(d.key)) a.applied(a.cur, drawn, same, pictures && living); }, 1500);
                }
                ui(() -> {
                    busy = applying = false;
                    giveBack(); // the pictures and files the theme was made of
                    save();
                    build();
                    if (error != null) { new AlertDialog.Builder(this).setTitle(t("Not built", "Не зібрано")).setMessage(error).setPositiveButton("OK", null).show(); return; }
                    if (log.isEmpty()) {
                        toast(String.format(Locale.getDefault(), t("Applied in %.1f s", "Застосовано за %.1f с"), took / 1000f));
                        return;
                    }
                    new AlertDialog.Builder(this).setTitle(t("Direct apply did not work", "Пряме застосування не вийшло"))
                            .setMessage(t("The theme is built. By hand: tap its file on the page that opens, then apply it in My themes. The log will help to find the cause.\n\n", "Тему зібрано. Вручну: натисни її файл на сторінці, що відкриється, і застосуй у «Моїх темах». Лог допоможе знайти причину.\n\n") + log)
                            .setPositiveButton(t("Open the page", "Відкрити сторінку"), (a, w) -> files(() -> work(() -> {
                                String bad = null;
                                try { toCard(d); } catch (Throwable e) { bad = e.getClass().getSimpleName() + ": " + e.getMessage(); }
                                String m = bad;
                                ui(() -> { if (m != null) toast(m); else if (needZte()) page(96); });
                            })))
                            .setNeutralButton(t("Copy the log", "Скопіювати лог"), (a, w) -> { ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("log", log)); toast(t("Copied", "Скопійовано")); })
                            .setNegativeButton(t("Cancel", "Скасувати"), null).show();
                });
            });
        }
    }

    // ---- report

    // The system's part is read by several commands at once, and the log only one time and from the last apply on
    void report() {
        ui(() -> toast(t("Reading…", "Читаю…")));
        long start = android.os.SystemClock.elapsedRealtime();
        StringBuilder s = new StringBuilder("Nubia Themes report\n" + Build.MODEL + " / " + Build.DISPLAY + "\nNubia Themes " + ver() + ", ZTE Themes " + zteVersion() + ", theme " + cur.id + "\n");
        s.append("last apply, ms: ").append(prefs().getString("times", "-")).append('\n');
        s.append("wallpaper: ").append(prefs().getString("liveLog", "-")).append(", script ").append(scripted(cur)).append(", on ").append(ScriptWallpaper.on(this)).append(", read ").append(cur.read).append('\n');
        android.os.Debug.MemoryInfo m = new android.os.Debug.MemoryInfo();
        android.os.Debug.getMemoryInfo(m);
        s.append("memory, MB:");
        for (String k : new String[]{"total-pss", "java-heap", "native-heap", "graphics", "code", "private-other", "system", "total-swap"}) try { s.append(' ').append(k).append(' ').append(Integer.parseInt(m.getMemoryStat("summary." + k)) / 1024); } catch (Exception ignored) {}
        s.append(", after leaving ").append(prefs().getString("rest", "-")).append('\n');
        s.append("lock clock: ").append(prefs().getString("clockLog", "-")).append('\n');
        s.append("style ").append(cur.icons).append(' ').append(cur.pack).append(", status bar ").append(cur.status).append(", in apps ").append(cur.inApps).append(", switches ").append(cur.switches).append(", aod ").append(cur.aod).append(", clock ").append(cur.clock).append('\n');
        s.append("font: ").append(prefs().getString("fontLog", "not set yet")).append('\n');
        String[] pd = partsDir(cur).list();
        s.append("backgrounds ").append(cur.grounds).append(", windows ").append(cur.windows).append(", read").append(cur.read);
        if (pd != null) for (String n : pd) if (n.startsWith("ground_")) s.append(' ').append(n).append(' ').append(new File(partsDir(cur), n).length());
        s.append('\n');
        if (Shell.ready()) {
            String since = prefs().getString("applyAt", "");
            // hours after an apply its lines are gone from the log or buried in it: the newest part is enough then, and quick to read
            try {
                java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US);
                long ago = System.currentTimeMillis() - f.parse(java.util.Calendar.getInstance().get(java.util.Calendar.YEAR) + "-" + since).getTime();
                if (ago < 0 || ago > 600_000) since = "";
            } catch (Exception e) { since = ""; }
            String[] names = {"lock style", "settings", "icons", "applied", "crashes", "log"}, ask = {
                    "settings get system clock_style_index; for k in default_clock_style_clock_textsize clock_style_data_view_text_size keyguard_clock_default_height; do echo $k $(cmd overlay lookup com.android.systemui com.android.systemui:dimen/$k); done",
                    "for k in mfv_close_display_ctl mfv_close_display_mode mfv_close_display_low_battery aod_repeat_mode doze_always_on doze_enabled aod_using_super_wallpaper; do echo $k $(settings get secure $k); done; echo in_time $(settings get system doze_in_display_time) saver $(settings get global low_power); settings get system AOD_CLOCK_STYLE; settings get system custom_font; ls -lZ /data/resource-cache/font; ls -l " + AOD_DIR,
                    "getprop | grep -E 'sys.icon|theme_name|supprot_icon'; dumpsys wallpaper | grep -E 'mWallpaperComponent|User' | head -8; D=/data/resource-cache/cache/icon-cache/icon; ls -ldZ $D $D/icon; ls $D/icon | wc -l",
                    "grep userID /data/resource-cache/theme/0_idmap.xml; T=$(ls -td /data/resource-cache/theme/*/ | head -1); ls -ldZ $T; ls $T/overlays | wc -l; L=$(cmd overlay list --user 0); for k in drawable/bg drawable/item_background_material drawable/acb_bg color/mfvc_popup_bg_color; do echo $k $(cmd overlay lookup --verbose com.android.settings com.android.settings:$k 2>&1 | tail -3 | cut -c1-200); done; echo \"$L\" | grep -E '(systemui|settings)overLayZTE$'; echo enabled: $(echo \"$L\" | grep -c '\\[x\\].*overLayZTE')",
                    "logcat -b crash -d -v time -t 1500 2>/dev/null | grep -v '^-----' | cut -c1-300",
                    "logcat -d " + (since.isEmpty() ? "-t 20000" : "-T '" + since + "'") + " 2>/dev/null | grep -aiE 'ThemeManagerUtils|ThemeService|ThemeApplyService|idmap2d|Failed to open APK|IconPackHelper|unZip|icons_cur|doApplyFont|debug_font|3rdParty|themes.*denied|LINUXCT|DozeFeature: [^u]|NubiaAodStyle|AodContentView|NubiaOnlineCustom|mClockStyleChanged' | grep -v 'customFont=' | tail -1500 | cut -c1-320"};
            StringBuffer took = new StringBuffer();
            List<java.util.concurrent.FutureTask<String>> l = new ArrayList<>();
            for (String q : ask) { java.util.concurrent.FutureTask<String> k = new java.util.concurrent.FutureTask<>(() -> { String x = Shell.run(q); took.append(' ').append(android.os.SystemClock.elapsedRealtime() - start); return x; }); l.add(k); work(k); }
            for (int i = 0; i < l.size(); i++) {
                String r;
                try { r = l.get(i).get(25, java.util.concurrent.TimeUnit.SECONDS); } catch (Exception e) { r = "no answer: " + e.getClass().getSimpleName(); }
                s.append("\n## ").append(names[i]).append('\n').append(names[i].equals("crashes") ? ourCrashes(r) : names[i].equals("log") ? once(r) : r).append('\n');
            }
            s.append("\nparts, ms:").append(took);
        } else s.append("\n(start Shizuku and allow Nubia Themes for the system's part)\n");
        s.append("\nread in ").append(android.os.SystemClock.elapsedRealtime() - start).append(" ms\n");
        ui(() -> {
            if (!Shell.ready() && Shell.running()) ask();
            ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("report", s));
            toast(t("Report copied", "Звіт скопійовано"));
        });
    }

    // only of the programs a theme has to do with: others fall for reasons of their own
    static String ourCrashes(String raw) {
        java.util.regex.Pattern pid = java.util.regex.Pattern.compile("\\(\\s*(\\d+)\\):");
        java.util.Set<String> ours = new java.util.HashSet<>();
        List<String> l = new ArrayList<>();
        for (int pass = 0; pass < 2; pass++) for (String x : raw.split("\n")) {
            java.util.regex.Matcher m = pid.matcher(x);
            if (!m.find()) continue;
            if (pass == 1) { if (ours.contains(m.group(1))) l.add(x); }
            else if (x.matches("(?s).*(Process: |>>> |pid: ).*") && x.matches("(?s).*(blackorange\\.themes|systemui|com\\.zte\\.|com\\.android\\.settings|dynamicai|system_server|android\\.phone).*")) ours.add(m.group(1));
        }
        return l.isEmpty() ? "none" : android.text.TextUtils.join("\n", l.subList(Math.max(0, l.size() - 80), l.size()));
    }

    // the same line many times becomes one with a number
    static String once(String raw) {
        Map<String, Integer> seen = new LinkedHashMap<>();
        for (String x : raw.split("\n")) {
            String k = x.length() > 31 ? x.substring(31) : x;
            Integer c = seen.get(k);
            seen.put(k, c == null ? 1 : c + 1);
        }
        List<String> l = new ArrayList<>();
        for (Map.Entry<String, Integer> e : seen.entrySet()) l.add((e.getValue() > 1 ? "[x" + e.getValue() + "] " : "") + e.getKey());
        return android.text.TextUtils.join("\n", l.subList(Math.max(0, l.size() - 70), l.size()));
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
        if (phone.result(req, res == RESULT_OK, data)) return;
        if (req == PICK_ICON && res == RESULT_OK && data != null && data.getData() != null && pickFor != null) { ownIcon(data.getData(), pickFor); return; }
        if (req == SET_LIVE) {
            freeLock();
            if (scripted(cur) && cur.clock.equals(Digits.SCRIPT)) { Design d = cur; work(() -> { android.os.SystemClock.sleep(600); if (ScriptWallpaper.on(this)) clockAgain(d, true); }); }
            return;
        }
        if (req == PICK_FONT) { if (res == RESULT_OK && data != null) ownFont(data); return; }
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        Uri u = data.getData();
        if (req == PICK_THEME) { importTheme(u); return; }
        if (req == PICK_VIDEO) { ownVideo(u); return; }
        if (req == PICK_AOD) { ownAod(u); return; }
        if (req != PICK_WALL && req != PICK_LOCK) return;
        File f = req == PICK_LOCK ? lockFile() : wallFile();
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

    void ownAod(Uri u) {
        Design d = cur;
        work(() -> {
            try {
                byte[] b;
                ByteArrayOutputStream o = new ByteArrayOutputStream();
                try (InputStream in = getContentResolver().openInputStream(u)) { pump(in, o); }
                b = o.toByteArray();
                boolean gif = b.length > 4 && b[0] == 'G' && b[1] == 'I' && b[2] == 'F';
                if (gif) try (OutputStream f = new FileOutputStream(file(d, "aodgif"))) { f.write(b); }
                else {
                    BitmapFactory.Options s = new BitmapFactory.Options();
                    s.inJustDecodeBounds = true;
                    BitmapFactory.decodeByteArray(b, 0, b.length, s);
                    int k = 1;
                    while (Math.max(s.outWidth, s.outHeight) / (k * 2) >= 1080) k *= 2;
                    s.inJustDecodeBounds = false;
                    s.inSampleSize = k;
                    Bitmap m = BitmapFactory.decodeByteArray(b, 0, b.length, s);
                    if (m == null) throw new java.io.IOException();
                    try (OutputStream f = new FileOutputStream(file(d, "aod"))) { m.compress(Bitmap.CompressFormat.PNG, 100, f); }
                }
                ui(() -> { d.aod = gif ? "owngif" : "own"; save(); refresh(false); });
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
