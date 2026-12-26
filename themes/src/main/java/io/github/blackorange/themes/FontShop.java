package io.github.blackorange.themes;

import android.app.AlertDialog;
import android.graphics.Typeface;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// Google Fonts that have the whole Ukrainian alphabet (checked letter by letter when the list was made). The samples are in the app,
// cut down to the letters shown, so the list needs no network; a chosen font is downloaded whole, in up to four weights
final class FontShop {
    static final String SAMPLE = "Ґава їсть щось, єнот Жук 0123456789"; // the samples have these letters and the name only
    private static final List<String> POPULAR = Arrays.asList(("Inter;Roboto;Rubik;Montserrat;Manrope;Nunito;Open Sans;Noto Sans;Golos Text;Onest;Raleway;Comfortaa;Exo 2;Ubuntu;Fira Sans;PT Sans;"
            + "Source Sans 3;IBM Plex Sans;Play;Oswald;Geologica;Unbounded;Mulish;Commissioner;Wix Madefor Text;Roboto Condensed;Sofia Sans;Tektur;Balsamiq Sans;Caveat;Pacifico;Lobster;Playfair Display;Lora;Merriweather;JetBrains Mono").split(";"));

    static final class Item { String id, family, kind; int[] weights; }

    private final MainActivity m;
    private final List<Item> all = new ArrayList<>();
    private String kind = "", find = "";
    private int shown;
    private LinearLayout list;
    FontShop(MainActivity m) { this.m = m; }

    private String t(String en, String uk) { return m.t(en, uk); }

    private void load() {
        if (!all.isEmpty()) return;
        try (InputStream in = m.getAssets().open("fonts/list.txt")) {
            for (String l : new String(Fonts.all(in), "UTF-8").split("\n")) {
                String[] p = l.split("\t");
                Item i = new Item();
                i.id = p[0]; i.family = p[1]; i.kind = p[2];
                String[] w = p[3].trim().split(",");
                i.weights = new int[w.length];
                for (int k = 0; k < w.length; k++) i.weights[k] = Integer.parseInt(w[k]);
                all.add(i);
            }
        } catch (IOException e) { m.toast(e.toString()); }
    }

    private String kindName(String k) {
        switch (k) {
            case "": return t("Popular", "Популярні");
            case "*": return t("All", "Усі");
            case "sans-serif": return t("Sans", "Без засічок");
            case "serif": return t("Serif", "Із засічками");
            case "display": return t("Display", "Декоративні");
            case "handwriting": return t("Handwriting", "Рукописні");
            default: return t("Mono", "Моноширинні");
        }
    }

    void page() {
        load();
        EditText q = new EditText(m);
        q.setText(find);
        q.setTextColor(MainActivity.TEXT);
        q.setTextSize(16);
        q.setSingleLine(true);
        q.setHint(t("Find by name", "Пошук за назвою"));
        q.setHintTextColor(MainActivity.DIM);
        m.col.addView(q);
        LinearLayout c = m.row();
        String[] kinds = {"", "*", "sans-serif", "serif", "display", "handwriting", "monospace"};
        TextView[] chips = new TextView[kinds.length];
        for (int i = 0; i < kinds.length; i++) {
            String k = kinds[i];
            c.addView(chips[i] = m.chip(kindName(k), x -> { kind = k; mark(kinds, chips); fill(); }));
        }
        mark(kinds, chips);
        View s = m.strip(c);
        s.setPadding(0, m.dp(8), 0, m.dp(10));
        m.col.addView(s);
        list = new LinearLayout(m);
        list.setOrientation(LinearLayout.VERTICAL);
        m.col.addView(list);
        m.note(t("Free fonts from Google Fonts, all with Ukrainian letters. Only the chosen font is downloaded.", "Безкоштовні шрифти з Google Fonts, усі з українськими літерами. Завантажується лише вибраний."));
        q.addTextChangedListener(new MainActivity.Watch() { @Override void on(String v) { find = v.trim(); fill(); } });
        fill();
    }

    private void mark(String[] kinds, TextView[] chips) { for (int i = 0; i < kinds.length; i++) chips[i].setBackground(m.box(MainActivity.CARD, kinds[i].equals(kind) ? m.cur.accent : MainActivity.LINE)); }

    private List<Item> matching() {
        List<Item> l = new ArrayList<>();
        String f = find.toLowerCase(Locale.ROOT);
        if (!f.isEmpty()) { for (Item i : all) if (i.family.toLowerCase(Locale.ROOT).contains(f)) l.add(i); return l; } // the search looks through all of them
        if (kind.isEmpty()) { for (String n : POPULAR) for (Item i : all) if (i.family.equals(n)) l.add(i); return l; }
        for (Item i : all) if (kind.equals("*") || i.kind.equals(kind)) l.add(i);
        return l;
    }

    private void fill() {
        list.removeAllViews();
        shown = 0;
        more(matching());
    }

    private void more(List<Item> l) {
        if (l.isEmpty()) { list.addView(m.text(t("Nothing found", "Нічого не знайдено"), 14, MainActivity.DIM, false)); return; }
        for (int end = Math.min(l.size(), shown + 25); shown < end; shown++) {
            Item i = l.get(shown);
            LinearLayout r = new LinearLayout(m);
            r.setOrientation(LinearLayout.VERTICAL);
            r.setPadding(m.dp(14), m.dp(11), m.dp(14), m.dp(11));
            r.setBackground(m.box(MainActivity.CARD, MainActivity.LINE));
            r.addView(m.text(i.family + "  ·  " + (i.weights.length > 1 ? t(i.weights.length + " weights", "накреслень: " + i.weights.length) : t("1 weight", "накреслення: 1")), 12, MainActivity.DIM, false));
            TextView v = m.text(SAMPLE, 19, MainActivity.TEXT, false);
            v.setTypeface(face(i));
            r.addView(v);
            r.setOnClickListener(x -> ask(i));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = m.dp(8);
            list.addView(r, lp);
        }
        if (shown < l.size()) {
            TextView b = m.chip(t("Show more", "Показати ще") + " (" + (l.size() - shown) + ")", null);
            b.setOnClickListener(x -> { list.removeView(b); more(l); });
            list.addView(b);
        }
    }

    private Typeface face(Item i) { try { return Typeface.createFromAsset(m.getAssets(), "fonts/" + i.id + ".ttf"); } catch (RuntimeException e) { return Typeface.DEFAULT; } }

    private void ask(Item i) {
        TextView v = m.text(SAMPLE, 26, MainActivity.TEXT, false);
        v.setTypeface(face(i));
        v.setPadding(m.dp(24), m.dp(14), m.dp(24), m.dp(8));
        new AlertDialog.Builder(m).setTitle(i.family).setView(v)
                .setPositiveButton(t("Set on the phone", "Поставити на телефон"), (a, w) -> get(i, true))
                .setNeutralButton(t("Only into the theme", "Лише в тему"), (a, w) -> get(i, false))
                .setNegativeButton(t("Cancel", "Скасувати"), null).show();
    }

    private void get(Item i, boolean set) {
        if (m.busy) return;
        m.busy = true;
        MainActivity.Design d = m.cur;
        AlertDialog wait = new AlertDialog.Builder(m).setTitle(i.family).setMessage(t("Downloading…", "Завантажую…")).setCancelable(false).show();
        m.work(() -> {
            String err = null;
            try {
                byte[] b = download(i);
                File tmp = new File(m.getFilesDir(), "font_tmp"); // the old file may be mapped by the sample on screen: replaced, not overwritten
                try (OutputStream o = new FileOutputStream(tmp)) { o.write(b); }
                if (!tmp.renameTo(m.file(d, "font"))) throw new IOException("rename");
            } catch (java.net.UnknownHostException | java.net.SocketTimeoutException | java.net.ConnectException e) { err = t("no internet", "немає інтернету");
            } catch (Throwable e) { err = e.getClass().getSimpleName() + ": " + e.getMessage(); }
            String bad = err;
            m.ui(() -> {
                m.busy = false;
                try { wait.dismiss(); } catch (Exception ignored) {}
                if (bad != null) { m.toast(t("Not downloaded: ", "Не завантажено: ") + bad); return; }
                d.font = i.family;
                m.save();
                if (set && d == m.cur) m.work(() -> m.setFont(false)); else m.toast(t("In the theme. Set it on the Font page", "У темі. Поставити можна на сторінці «Шрифт»"));
                if (d == m.cur && m.section.equals("fonts")) m.go("font");
            });
        });
    }

    private static final Pattern LINK = Pattern.compile("url\\((https://fonts\\.gstatic\\.com/[^)]+\\.ttf)\\)");

    // the four weights the phone can use, the nearest the family has
    private byte[] download(Item i) throws IOException {
        TreeSet<Integer> want = new TreeSet<>();
        for (int s : new int[]{300, 400, 500, 700}) {
            int best = i.weights[0];
            for (int w : i.weights) if (Math.abs(w - s) < Math.abs(best - s)) best = w;
            want.add(best);
        }
        StringBuilder u = new StringBuilder("https://fonts.googleapis.com/css?family=").append(URLEncoder.encode(i.family, "UTF-8")).append(':');
        String sep = "";
        for (int w : want) { u.append(sep).append(w); sep = ","; }
        String css = new String(fetch(u.append("&subset=latin,latin-ext,cyrillic,cyrillic-ext").toString()), "UTF-8");
        List<Fonts.Face> faces = new ArrayList<>();
        for (Matcher x = LINK.matcher(css); x.find(); ) Fonts.read(new ByteArrayInputStream(fetch(x.group(1))), faces);
        if (faces.isEmpty()) throw new IOException(t("Google Fonts gave no file", "Google Fonts не віддав файл"));
        byte[] b = Fonts.pack(faces, new StringBuilder());
        if (!Fonts.has(b, "ґєіїЖ")) throw new IOException(t("no Ukrainian letters", "немає українських літер"));
        return b;
    }

    // for a browser the service cuts fonts into pieces; an unknown client gets whole ones
    private static byte[] fetch(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setRequestProperty("User-Agent", "nubia-themes");
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        try {
            if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode());
            try (InputStream in = c.getInputStream()) { return Fonts.all(in); }
        } finally { c.disconnect(); }
    }
}
