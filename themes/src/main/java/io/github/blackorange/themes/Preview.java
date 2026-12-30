package io.github.blackorange.themes;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.View;

import java.io.ByteArrayOutputStream;

// Draws what the theme changes: 0 = home screen, 1 = panel, 2 = Settings. The theme's own preview pictures come from here too.
final class Preview extends View {
    int accent, tiles, page;
    String shape = "squircle";
    int from, span; // the part shown, in hundredths of the width; span 0: all of it
    java.util.Map<String, Integer> knobs = java.util.Collections.emptyMap();
    Bitmap shot;      // the whole lock screen as the theme's script draws it
    Bitmap[] digits;  // of the lock screen clock, null: the phone's own
    int clockSize = 100;
    String note = ""; // plate of notifications
    int noteOpacity;
    int[] noteTheme, skin;
    int opacity, dim = -1;
    String volume = "", clear = ""; // see VolumeLook
    int volumeOpacity, slider;
    int[] clearTheme;
    boolean volumeIcons, nav, small;
    Bitmap[] extra = {}, extraRow = {}; // signs of an imported theme, see Extras
    String look = ""; // of the panel tiles
    String status = "", switches = "";
    Bitmap wallpaper;
    Bitmap[] bar = {}; // status bar icons of an imported theme
    Bitmap[] icons = {}; // real apps in the theme's style
    private static final int[] ICONS = {0xffef5350, 0xffffb300, 0xff66bb6a, 0xff42a5f5, 0xffab47bc, 0xff8d6e63, 0xff26a69a, 0xffec407a};

    Preview(Context c, int page) { super(c); this.page = page; }

    @Override protected void onMeasure(int w, int h) {
        int ww = MeasureSpec.getSize(w);
        setMeasuredDimension(ww, Math.round(ww * (span > 0 ? span / 100f : 2.1f)));
    }

    @Override protected void onDraw(Canvas c) {
        Path clip = new Path();
        float r = Math.min(getWidth() * .09f, 18 * getResources().getDisplayMetrics().density);
        clip.addRoundRect(new RectF(0, 0, getWidth(), getHeight()), r, r, Path.Direction.CW);
        c.save();
        c.clipPath(clip);
        if (page == 0 && span > 0) c.translate(0, -(getWidth() * 2.1f - getHeight())); // the lower end, where the icons are
        else c.translate(0, -from * getWidth() / 100f);
        draw(c, page, getWidth(), getWidth() * 2.1f);
        c.restore();
    }

    void draw(Canvas c, int page, float w, float h) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        c.drawColor(0xff000000);
        float u = w / 100;
        float round = Knobs.get(knobs, "round") / 100f, label = Knobs.get(knobs, "label") / 100f;
        if (page < 2 || page >= 3) {
            if (wallpaper != null) {
                float k = Math.max(w / wallpaper.getWidth(), h / wallpaper.getHeight());
                int sw = Math.round(w / k), sh = Math.round(h / k), sx = (wallpaper.getWidth() - sw) / 2, sy = (wallpaper.getHeight() - sh) / 2;
                c.drawBitmap(wallpaper, new Rect(sx, sy, sx + sw, sy + sh), new RectF(0, 0, w, h), p);
            } else {
                p.setShader(new android.graphics.LinearGradient(0, 0, w, h, mix(accent, 0xff000000, .55f), 0xff0a0c10, android.graphics.Shader.TileMode.CLAMP));
                c.drawRect(0, 0, w, h, p);
                p.setShader(null);
            }
        }
        if (page == 0) {
            p.setColor(0xffffffff);
            p.setTextSize(17 * u);
            p.setTextAlign(Paint.Align.CENTER);
            c.drawText("10:00", 50 * u, 42 * u, p);
            for (int i = 0; i < 8; i++) {
                float x = (8 + 22.5f * (i % 4)) * u, y = h - (62 - 27 * (i / 4)) * u;
                if (i < icons.length && icons[i] != null) {
                    c.drawBitmap(icons[i], null, new RectF(x, y, x + 16.5f * u, y + 16.5f * u), p);
                    continue;
                }
                p.setColor(i == 5 ? accent : ICONS[i]);
                c.drawPath(Shapes.path(shape, x, y, 16.5f * u), p);
                p.setColor(0xccffffff);
                c.drawCircle(x + 8.25f * u, y + 8.25f * u, 3.4f * u, p);
            }
        } else if (page == 1) {
            int on = PanelLook.plate(look, tiles, opacity, skin, false), sign = look.isEmpty() ? 0xffffffff : PanelLook.sign(look, tiles, skin);
            boolean themed = PanelLook.themed(look, skin);
            int end = PanelLook.plate(look, tiles, opacity, skin, true);
            if (end != on) on = on & 0xff000000 | Tone.mix(on, end, .5f) & 0xffffff; // a gradient: its middle
            c.drawColor(Math.round(255 * (.42f + .0077f * (dim < 0 ? PanelLook.DIM : dim))) << 24);
            p.setColor(0xffffffff);
            p.setTextSize(13 * u * Knobs.get(knobs, "clock") / 100f);
            c.drawText("10:00", 7 * u, 26 * u, p);
            for (int i = 0; i < 4; i++) {
                float x = (6 + 45 * (i % 2)) * u, y = (36 + 20 * (i / 2)) * u;
                p.setColor(i == 0 ? on : 0x40ffffff);
                c.drawRoundRect(new RectF(x, y, x + 42 * u, y + 16 * u), 8 * u * round, 8 * u * round, p);
                p.setColor(i == 0 ? sign : 0xffffffff);
                c.drawCircle(x + 8 * u, y + 8 * u, 2.6f * u, p);
                p.setColor(i == 0 && look.equals(PanelLook.WHITE) ? 0xff9a9ca2 : 0xffffffff);
                c.drawRoundRect(new RectF(x + 15 * u, y + (7.9f - 1.3f * label) * u, x + (15 + 18 * label) * u, y + (7.9f + 1.3f * label) * u), u, u, p);
            }
            p.setColor(on);
            c.drawRoundRect(new RectF(6.2f * u, 79.2f * u, 17.8f * u, 90.8f * u), 5.8f * u * round, 5.8f * u * round, p);
            p.setColor(themed && skin[Skin.TRACK] != 0 ? skin[Skin.TRACK] : 0x60ffffff);
            c.drawRoundRect(new RectF(22 * u, 79.5f * u, 93 * u, 90.5f * u), 5.5f * u * round, 5.5f * u * round, p);
            p.setColor(themed && skin[Skin.LEVEL_A] != 0 ? skin[Skin.LEVEL_A] : 0xffe6e6e6);
            c.drawRoundRect(new RectF(22 * u, 79.5f * u, 50 * u, 90.5f * u), 5.5f * u * round, 5.5f * u * round, p);
            for (int i = 0; i < 12; i++) {
                float x = (14.5f + 23.7f * (i % 4)) * u, y = (106 + 28 * (i / 4)) * u;
                p.setColor(lit(i) ? on : 0xff3a3a3c);
                c.drawRoundRect(new RectF(x - 8.3f * u, y - 8.3f * u, x + 8.3f * u, y + 8.3f * u), 8.3f * u * round, 8.3f * u * round, p);
                p.setColor(lit(i) ? sign : 0xffffffff);
                c.drawCircle(x, y, 2.8f * u, p);
                p.setColor(0x90ffffff);
                c.drawRoundRect(new RectF(x - 5 * u * label, y + 11 * u, x + 5 * u * label, y + (11 + 1.8f * label) * u), u, u, p);
            }
        } else if (page == 4 && shot != null) {
            c.drawBitmap(shot, null, new RectF(0, 0, w, w * shot.getHeight() / shot.getWidth()), p);
        } else if (page == 4) {
            c.drawColor(0x30000000);
            float y = 16 * u, tall = 0;
            if (digits != null) {
                tall = Digits.tall(digits, clockSize) / 3.6f * u; // a screen is about 360 dp wide
                Digits.draw(c, digits, 50 * u, y, tall, true);
                y += tall * 2.13f;
            } else {
                p.setColor(0xffffffff);
                p.setTextSize(18 * u);
                p.setTextAlign(Paint.Align.CENTER);
                c.drawText("10:28", 50 * u, y + 16 * u, p);
                y += 20 * u;
            }
            p.setColor(0xd0ffffff);
            c.drawRoundRect(new RectF(38 * u, y + 4 * u, 62 * u, y + 6 * u), u, u, p);
        } else if (page == 5) {
            c.drawColor(0x66000000);
            boolean light = volume.isEmpty();
            // the panel of the volume with two sliders
            p.setColor(VolumeLook.veil(volume, volumeOpacity));
            c.drawRoundRect(new RectF(58 * u, 12 * u, 94 * u, 58 * u), 7 * u, 7 * u, p);
            for (int i = 0; i < 2; i++) {
                float x = (67.5f + 17 * i) * u, half = 3.4f * u * Knobs.get(knobs, "vwide") / 100f;
                p.setColor(light ? 0x2e7d7d7d : 0x40a0a0a0);
                c.drawRoundRect(new RectF(x - half, 17 * u, x + half, 43 * u), half, half, p);
                p.setColor(slider);
                c.drawRoundRect(new RectF(x - half, (26 + 4 * i) * u, x + half, 43 * u), half, half, p);
                int sign = i == 0 ? slider : light ? 0xff666666 : 0xccffffff;
                if (volumeIcons && extra.length > 2 && extra[2 * i] != null) sign(c, extra[2 * i], x, 50 * u, 8.4f * u, sign);
                else if (i == 0) Icons.draw(c, java.util.Collections.singletonList(new Arsc.Line("M12,3C8,3,6.5,6,6.5,9L6.5,14L4.5,17L19.5,17L17.5,14L17.5,9C17.5,6,16,3,12,3ZM9.8,18.6L14.2,18.6L12,21Z", 0, 1)), x - 4.2f * u, 45.8f * u, .35f * u, sign);
                else Icons.draw(c, java.util.Arrays.asList(new Arsc.Line("M12,6L12,6.1C16,6.1,19,9,19,13C19,17,16,20,12,20C8,20,5,17,5,13C5,9,8,6.1,12,6.1Z", 2, 1), new Arsc.Line("M12,9.6L12,13L14.4,14.6", 2, 1), new Arsc.Line("M4.6,6.4L7,4.4", 2, 1), new Arsc.Line("M19.4,6.4L17,4.4", 2, 1)), x - 4.2f * u, 45.8f * u, .35f * u, sign);
            }
            // buttons of the panel, the one that clears notifications, the navigation bar
            for (int i = 0; i < 2; i++) {
                Bitmap b = small && extra.length > 8 ? extra[7 + i] : null;
                if (b != null) sign(c, b, (13 + 13 * i) * u, 19 * u, 15 * u, 0xffffffff);
                else { p.setColor(0xffffffff); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(.8f * u); if (i == 0) c.drawRoundRect(new RectF(10 * u, 16 * u, 16 * u, 22 * u), 1.4f * u, 1.4f * u, p); else c.drawCircle(26 * u, 19 * u, 3 * u, p); p.setStyle(Paint.Style.FILL); }
            }
            p.setColor(clear.isEmpty() ? 0x26000000 : VolumeLook.fill(clear, accent, clearTheme));
            c.drawCircle(24 * u, 34.5f * u, 6.2f * u, p);
            int ring = clear.isEmpty() ? 0xffffffff : VolumeLook.edge(clear, clearTheme);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(.4f * u);
            p.setColor(ring);
            if (ring != 0) c.drawCircle(24 * u, 34.5f * u, 6 * u, p);
            p.setColor(0xffffffff);
            p.setStrokeWidth(.8f * u);
            c.drawLine(22.2f * u, 32.7f * u, 25.8f * u, 36.3f * u, p);
            c.drawLine(25.8f * u, 32.7f * u, 22.2f * u, 36.3f * u, p);
            p.setStyle(Paint.Style.FILL);
            for (int i = 0; i < 3; i++) {
                float x = (12 + 12 * i) * u, y = 50 * u;
                Bitmap b = nav && extra.length > 5 ? extra[3 + i] : null;
                if (b != null) { sign(c, b, x, y, 6.6f * u, 0xffffffff); continue; }
                Path q = new Path();
                if (i == 0) { q.moveTo(x + 1.8f * u, y - 2.4f * u); q.lineTo(x - 2.2f * u, y); q.lineTo(x + 1.8f * u, y + 2.4f * u); q.close(); c.drawPath(q, p); }
                else if (i == 1) c.drawCircle(x, y, 2.4f * u, p);
                else c.drawRoundRect(new RectF(x - 2.2f * u, y - 2.2f * u, x + 2.2f * u, y + 2.2f * u), .6f * u, .6f * u, p);
            }
        } else if (page == 3) {
            c.drawColor(0x90000000);
            float k = 7.8f * u * Knobs.get(knobs, "notes") / 100f;
            for (int i = 0; i < 2; i++) {
                float y = (12 + 24 * i) * u;
                p.setColor(note.isEmpty() ? NoteLook.fill(note, noteOpacity, accent, true, noteTheme) & 0xff000000 | 0x26282d : NoteLook.fill(note, noteOpacity, accent, true, noteTheme));
                RectF card = new RectF(5 * u, y, 95 * u, y + 21 * u);
                c.drawRoundRect(card, k, k, p);
                if (NoteLook.edge(note, true, noteTheme) != 0) {
                    p.setColor(NoteLook.edge(note, true, noteTheme));
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(.35f * u);
                    c.drawRoundRect(card, k, k, p);
                    p.setStyle(Paint.Style.FILL);
                }
                p.setColor(i == 0 ? accent : 0xff6c7280);
                c.drawCircle(15 * u, y + 10.5f * u, 4 * u, p);
                p.setColor(0xffe4e6ea);
                c.drawRoundRect(new RectF(24 * u, y + 6 * u, 56 * u, y + 8.6f * u), u, u, p);
                p.setColor(0xff8a909b);
                c.drawRoundRect(new RectF(24 * u, y + 12 * u, 78 * u, y + 14.2f * u), u, u, p);
            }
        } else {
            p.setColor(0xffe0e0e0);
            c.drawRoundRect(new RectF(8 * u, 15 * u, 42 * u, 19 * u), 2 * u, 2 * u, p);
            for (int i = 0; i < 2; i++) {
                float x = (6 + 46 * i) * u;
                p.setColor(i == 0 ? accent : 0xff1b1b1d);
                c.drawRoundRect(new RectF(x, 28 * u, x + 42 * u, 60 * u), 5 * u, 5 * u, p);
                p.setColor(0xffffffff);
                c.drawCircle(x + 9 * u, 37 * u, 3.6f * u, p);
                c.drawRoundRect(new RectF(x + 5 * u, 49 * u, x + 28 * u, 52 * u), u, u, p);
            }
            p.setColor(0xff1b1b1d);
            c.drawRoundRect(new RectF(7 * u, 72 * u, 93 * u, 77.5f * u), 2.8f * u, 2.8f * u, p);
            p.setColor(accent);
            c.drawRoundRect(new RectF(7 * u, 72 * u, 45 * u, 77.5f * u), 2.8f * u, 2.8f * u, p);
            for (int i = 0; i < 5; i++) {
                float y = (90 + 21 * i) * u;
                p.setColor(0xffd6d6d6);
                c.drawRoundRect(new RectF(7 * u, y, (42 + 7 * (i % 3)) * u, y + 3.2f * u), u, u, p);
                p.setColor(0xff6c6c70);
                c.drawRoundRect(new RectF(7 * u, y + 6 * u, (54 + 5 * (i % 2)) * u, y + 8.4f * u), u, u, p);
                boolean on = i % 2 == 0;
                Switches.draw(c, switches, 81 * u, y, 7 * u, on, accent);
            }
        }
        if (page != 1) {
            p.setColor(0xffffffff);
            p.setTextAlign(Paint.Align.LEFT);
            p.setTextSize(4.6f * u * Knobs.get(knobs, "sclock") / 100f);
            c.drawText("10:00", 7 * u, 8.6f * u, p);
        }
        c.save();
        float z = Knobs.get(knobs, "sicon") / 100f;
        c.scale(z, z, 93 * u, 7 * u);
        bar(c, u);
        c.restore();
    }

    private static void sign(Canvas c, Bitmap b, float x, float y, float size, int colour) {
        Paint q = new Paint(Paint.FILTER_BITMAP_FLAG);
        q.setColorFilter(new android.graphics.PorterDuffColorFilter(colour, android.graphics.PorterDuff.Mode.SRC_IN));
        c.drawBitmap(b, null, new RectF(x - size / 2, y - size / 2, x + size / 2, y + size / 2), q);
    }

    private static boolean lit(int i) { return i == 1 || i == 3 || i == 4 || i == 7 || i == 10; }

    // signal, Wi-Fi and battery of the chosen set in the top right corner; the phone's own look like "thin"
    private void bar(Canvas c, float u) {
        float k = .52f * u, y = 3.5f * u;
        if (status.equals("import") && bar.length == 3) {
            float[] at = {62, 71.5f, 81};
            Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
            for (int i = 0; i < 3; i++) if (bar[i] != null) c.drawBitmap(bar[i], null, new RectF(at[i] * u, y, at[i] * u + bar[i].getWidth() / 4f * k, y + 14 * k), p);
            if (page != 1) for (int i = 0; i < extraRow.length; i++) { float x = (54.5f - 8 * i) * u; c.drawBitmap(extraRow[i], null, new RectF(x, y, x + 14 * k, y + 14 * k), p); }
            return;
        }
        String set = status.isEmpty() || status.equals("import") ? "thin" : status;
        Icons.draw(c, StatusIcons.signal(set, 3), 59 * u, y, k, 0xffffffff);
        Icons.draw(c, StatusIcons.wifi(set, 3, 0, false), 71.5f * u, y, k, 0xffffffff);
        Icons.draw(c, StatusIcons.shell(set), 81 * u, y, k, 0xffffffff);
        Icons.draw(c, StatusIcons.charge(set, 7, false), 81 * u, y, k, 0xffffffff);
    }

    byte[] jpeg(int page) {
        Bitmap b = Bitmap.createBitmap(720, 1560, Bitmap.Config.ARGB_8888);
        draw(new Canvas(b), page, 720, 1560);
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        b.compress(Bitmap.CompressFormat.JPEG, 90, o);
        b.recycle();
        return o.toByteArray();
    }

    static int mix(int a, int b, float t) {
        int r = 0xff;
        for (int s = 16; s >= 0; s -= 8) r = r << 8 | Math.round((a >> s & 255) * (1 - t) + (b >> s & 255) * t);
        return r;
    }
}
