package io.github.blackorange.themes;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;

import java.io.File;
import java.util.Map;

// Digits of the clock on the lock screen and the always-on display. One of ZTE's clocks on each of them is drawn with pictures,
// so a theme can bring its own: those of a Xiaomi theme (time_0.png …) or ones written in the chosen font
final class Digits {
    static final String THEME = "theme", FONT = "font", SCRIPT = "script"; // SCRIPT: the live wallpaper draws the clock, ZTE's own is made invisible
    static final int LOCK_STYLE = 2;                   // Settings.System clock_style_index: the clock made of pictures
    static final int AOD_TYPE = 5, AOD_INDEX = 5;      // the same of the always-on display
    static final int DOT = 10;

    static boolean has(File parts) { for (int i = 0; i < 10; i++) if (!new File(parts, "digit_" + i + ".png").exists()) return false; return true; }

    // 0…9 and the colon, each cut to its own width and all to one height. null: there are none. colour 0: as they are
    static Bitmap[] load(String kind, File parts, File font, boolean dark, int colour) {
        Bitmap[] in = new Bitmap[11];
        if (kind.equals(THEME)) {
            if (!has(parts)) return null;
            boolean own = dark && new File(parts, "digit_d0.png").exists();
            for (int i = 0; i <= DOT; i++) {
                String n = i == DOT ? "dot" : String.valueOf(i);
                File f = new File(parts, "digit_" + (own ? "d" : "") + n + ".png");
                in[i] = f.exists() ? BitmapFactory.decodeFile(f.getPath()) : null;
                if (in[i] == null && i < DOT) return null;
            }
            if (colour == 0 && dark && !own && !Pictures.coloured(in[8])) colour = 0xff1a1b1e; // for light wallpapers
        } else if (kind.equals(FONT)) {
            Typeface t = font.exists() ? face(font) : Typeface.DEFAULT;
            for (int i = 0; i <= DOT; i++) in[i] = write(i == DOT ? ":" : String.valueOf(i), t, colour != 0 ? colour : dark ? 0xff1a1b1e : 0xffffffff);
            colour = 0;
        } else return null;
        int top = 1 << 20, end = 0;
        for (int i = 0; i < 10; i++) { Rect r = Pictures.box(in[i]); top = Math.min(top, r.top); end = Math.max(end, r.bottom); }
        Bitmap[] out = new Bitmap[11];
        for (int i = 0; i <= DOT; i++) {
            if (in[i] == null) { out[i] = null; continue; }
            Rect r = Pictures.box(in[i]);
            boolean alike = in[i].getHeight() == in[0].getHeight(); // the colon stands on the line of the digits
            out[i] = cut(in[i], new Rect(r.left, alike ? top : r.top, r.right, alike ? Math.max(end, r.bottom) : r.bottom), colour);
        }
        return out;
    }

    static Typeface face(File font) {
        for (int i = 1; i >= 0; i--) try { Typeface t = new Typeface.Builder(font).setTtcIndex(i).build(); if (t != null) return t; } catch (Exception ignored) {}
        return Typeface.DEFAULT;
    }

    static Bitmap write(String s, Typeface t, int colour) {
        Bitmap b = Bitmap.createBitmap(320, 420, Bitmap.Config.ARGB_8888);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setTypeface(t);
        p.setTextSize(300);
        p.setTextAlign(Paint.Align.CENTER);
        p.setColor(colour);
        new Canvas(b).drawText(s, 160, 330, p);
        return b;
    }

    private static Bitmap cut(Bitmap in, Rect r, int colour) {
        int w = r.right - r.left, h = r.bottom - r.top;
        int[] p = new int[w * h];
        in.getPixels(p, 0, w, r.left, r.top, w, h);
        if (colour != 0) for (int i = 0; i < p.length; i++) p[i] = p[i] & 0xff000000 | colour & 0xffffff;
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        b.setPixels(p, 0, w, 0, 0, w, h);
        return b;
    }

    static int widest(Bitmap[] d) { int w = 1; for (int i = 0; i < 10; i++) w = Math.max(w, d[i].getWidth()); return w; }

    private static byte[] on(Bitmap in, int w, int h, float k) {
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        float iw = in.getWidth() * k, ih = in.getHeight() * k;
        new Canvas(b).drawBitmap(in, new Rect(0, 0, in.getWidth(), in.getHeight()), new RectF((w - iw) / 2, (h - ih) / 2, (w + iw) / 2, (h + ih) / 2), new Paint(Paint.FILTER_BITMAP_FLAG));
        return Icons.png(b);
    }

    // height of a digit on the lock screen, dp: narrow ones taller, broad ones lower
    static float tall(Bitmap[] d, int size) {
        float a = widest(d) / (float) d[0].getHeight();
        return Math.min((a < .45f ? 96 : a > 1 ? 62 : 76) * size / 100f, 100 / a);
    }

    static void add(Bitmap[] light, Bitmap[] dark, int size, Map<String, ThemeBuilder.Picture> ui, Map<String, Float> dimens) {
        float h = tall(light, size), w = h * widest(light) / light[0].getHeight();
        dimens.put("artword_clock_style_image_width", w);
        dimens.put("artword_clock_style_image_height", h);
        dimens.put("artword_clock_style_row2_top_margin", 10f);
        for (int i = 0; i < 10; i++) for (Bitmap[] d : new Bitmap[][]{light, dark})
            ui.put("lockscreen_clock_" + (d == light ? "light" : "dark") + "_artword_" + i, new ThemeBuilder.Picture(on(d[i], Math.round(4 * w), Math.round(4 * h), 4 * h / d[i].getHeight()), false));
        // the always-on display has fields of its own: 36 x 74 dp for a digit, 30 x 62 for the colon, all in one row
        float k = Math.min(144f / widest(light), 270f / light[0].getHeight());
        for (int i = 0; i < 10; i++) ui.put("screen_off_clock_artword_8_number_" + i, new ThemeBuilder.Picture(on(light[i], 144, 296, k), false));
        Bitmap dot = light[DOT];
        if (dot != null) ui.put("screen_off_clock_artword_8_colon", new ThemeBuilder.Picture(on(dot, 120, 248, Math.min(k, Math.min(110f / dot.getWidth(), 240f / dot.getHeight()))), false));
        ui.put("aod_clock_artword_horizen_background", new ThemeBuilder.Picture(Icons.png(Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)), false)); // ZTE's drawing behind its own digits
    }

    // ZTE's clock without a trace, but as tall as the one in the wallpaper: notifications start below it. bottom: dp
    static void hide(float bottom, Map<String, ThemeBuilder.Picture> ui, Map<String, Float> dimens) {
        dimens.put("artword_clock_style_image_width", 1f);
        dimens.put("artword_clock_style_image_height", Math.max(24, Math.min(230, (bottom - 96) / 2)));
        dimens.put("artword_clock_style_row2_top_margin", 0f);
        // Which of its clocks stands there is a setting that is not always ours to change, so the usual, the upright and the cut out one
        // are written with letters of one pixel as well. The one in a row keeps its size: it is the way back when another wallpaper is put up
        for (String n : new String[]{"default_clock_style_clock_textsize", "default_clock_style_ampm_textsize", "clip_clock_style_clock_textsize", "vertical_clock_style_clock_textsize", "clock_style_data_view_text_size", "clock_style_ampm_text_size"}) dimens.put(n, .2f);
        dimens.put("keyguard_clock_default_height", Math.max(48, Math.min(460, bottom - 60)));
        // the lock and the words under it at the top belong to face unlock
        dimens.put("face_layout_faceicon_size", .2f);
        ThemeBuilder.Picture none = new ThemeBuilder.Picture(Icons.png(Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)), false);
        for (int i = 0; i < 10; i++) for (String d : new String[]{"light", "dark"}) ui.put("lockscreen_clock_" + d + "_artword_" + i, none);
    }

    // "10:28" in one row or two, inside a w x h field
    static void draw(Canvas c, Bitmap[] d, float x, float y, float height, boolean rows) {
        Paint p = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
        float k = height / d[0].getHeight(), cell = widest(d) * k, gap = height * .07f;
        int[] t = {1, 0, DOT, 2, 8};
        float at = x - (rows ? cell + gap / 2 : cell * 2.25f + gap);
        for (int i = 0; i < 5; i++) {
            if (t[i] == DOT && (rows || d[DOT] == null)) { if (rows) { at = x - cell - gap / 2; y += height * 1.13f; } else at += cell * .5f; continue; }
            Bitmap b = d[t[i]];
            float room = t[i] == DOT ? cell * .5f : cell, w = b.getWidth() * k, h = b.getHeight() * k;
            c.drawBitmap(b, new Rect(0, 0, b.getWidth(), b.getHeight()), new RectF(at + (room - w) / 2, y + (height - h) / 2, at + (room + w) / 2, y + (height + h) / 2), p);
            at += room + (t[i] == DOT ? 0 : gap);
        }
    }
}
