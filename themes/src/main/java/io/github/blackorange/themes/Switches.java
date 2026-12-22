package io.github.blackorange.themes;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;

// The on/off switch of ZTE apps is two pictures: btn_switch (the knob) and switch_track_off_bg (the track, stretched in the
// middle). The apps tint them, one picture serves both states.
final class Switches {
    private Switches() {}

    static final String KNOB = "btn_switch", TRACK = "switch_track_off_bg";
    static final String[] KEYS = {"square", "line", "outline"};
    static final int GREY = 0xff8a9099;

    // with a thin or empty track a white knob would vanish on a white page: these two get a coloured one
    static boolean colouredKnob(String key) { return key.equals("line") || key.equals("outline"); }

    // box: the track, 40 x 24 in the original
    static void track(Canvas c, String key, RectF box, Paint p) {
        float h = box.height();
        if (key.equals("line")) {
            float a = h * .33f;
            p.setAlpha(p.getAlpha() * 45 / 100);
            c.drawRoundRect(new RectF(box.left + h * .12f, box.top + a, box.right - h * .12f, box.bottom - a), h * .17f, h * .17f, p);
        } else if (key.equals("outline")) {
            float w = h * .085f, i = w / 2;
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(w);
            c.drawRoundRect(new RectF(box.left + i, box.top + i, box.right - i, box.bottom - i), h / 2 - i, h / 2 - i, p);
            p.setStyle(Paint.Style.FILL);
        } else {
            float r = key.equals("square") ? h * .28f : h / 2;
            c.drawRoundRect(box, r, r, p);
        }
    }

    // s: the side of the knob's square field, equal to the height of the track
    static void knob(Canvas c, String key, float x, float y, float s, Paint p) {
        float r = s * (key.equals("line") ? .42f : key.equals("outline") ? .29f : .375f);
        if (key.equals("square")) c.drawRoundRect(new RectF(x + s / 2 - r, y + s / 2 - r, x + s / 2 + r, y + s / 2 + r), s * .17f, s * .17f, p);
        else c.drawCircle(x + s / 2, y + s / 2, r, p);
    }

    static byte[] png(String key, String name, int w, int h) {
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        if (name.equals(KNOB)) { p.setColor(0xffffffff); knob(new Canvas(b), key, 0, 0, w, p); }
        else { p.setColor(0xff000000); track(new Canvas(b), key, new RectF(0, 0, w, h), p); }
        byte[] r = Icons.png(b);
        b.recycle();
        return r;
    }

    static void draw(Canvas c, String key, float x, float y, float h, boolean on, int accent) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        float w = h * 40 / 24;
        p.setColor(on ? accent : 0xff55595f);
        track(c, key, new RectF(x, y, x + w, y + h), p);
        p.setColor(!colouredKnob(key) ? 0xffffffff : on ? accent : GREY);
        knob(c, key, on ? x + w - h : x, y, h, p);
    }
}
