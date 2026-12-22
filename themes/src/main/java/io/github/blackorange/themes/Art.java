package io.github.blackorange.themes;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;

import java.util.Random;

// Pictures drawn by the app itself: wallpapers of the ready themes and the always-on display
final class Art {
    private Art() {}

    static final String[] AOD = {"rings", "wave", "peaks", "orbit"};

    // black stays black: on an OLED panel only the lines are lit. a, b: line colours
    static void aod(Canvas c, String kind, float w, float h, int a, int b) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(h * .007f);
        p.setShader(new LinearGradient(w * .2f, 0, w * .8f, h, a, b, Shader.TileMode.CLAMP));
        float x = w / 2, y = h / 2;
        switch (kind) {
            case "rings":
                for (int i = 0; i < 5; i++) {
                    float r = h * (.12f + .075f * i);
                    p.setAlpha(255 - 38 * i);
                    c.drawArc(new RectF(x - r, y - r, x + r, y + r), 40 * i - 90, 300 - 34 * i, false, p);
                }
                break;
            case "wave":
                for (int k = 0; k < 6; k++) {
                    Path q = new Path();
                    for (int i = 0; i <= 90; i++) {
                        double t = i / 90.0, e = Math.sin(Math.PI * t);
                        float px = w * (.12f + .76f * (float) t), py = y + (float) (Math.sin(t * 9 + k * .5) * e * e * h * (.32 - .045 * k));
                        if (i == 0) q.moveTo(px, py); else q.lineTo(px, py);
                    }
                    p.setAlpha(255 - 36 * k);
                    c.drawPath(q, p);
                }
                break;
            case "peaks": {
                float[][] m = {{.14f, .8f, .36f, .3f, .5f, .58f, .62f, .4f, .86f, .8f}, {.24f, .8f, .44f, .52f, .56f, .7f, .7f, .56f, .8f, .8f}};
                for (int k = 0; k < 2; k++) {
                    Path q = new Path();
                    for (int i = 0; i < m[k].length; i += 2) if (i == 0) q.moveTo(w * m[k][0], h * m[k][1]); else q.lineTo(w * m[k][i], h * m[k][i + 1]);
                    p.setAlpha(k == 0 ? 255 : 130);
                    p.setStrokeJoin(Paint.Join.ROUND);
                    c.drawPath(q, p);
                }
                p.setAlpha(255);
                c.drawCircle(w * .68f, h * .24f, h * .075f, p);
                break;
            }
            default: { // orbit
                c.drawCircle(x, y, h * .17f, p);
                c.save();
                c.rotate(-22, x, y);
                p.setAlpha(170);
                c.drawOval(new RectF(x - h * .42f, y - h * .12f, x + h * .42f, y + h * .12f), p);
                p.setAlpha(255);
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(x + h * .42f, y, h * .026f, p);
                c.restore();
                Random r = new Random(5);
                for (int i = 0; i < 26; i++) {
                    p.setAlpha(60 + r.nextInt(150));
                    c.drawCircle(w * (.12f + .76f * r.nextFloat()), h * (.06f + .88f * r.nextFloat()), h * .005f, p);
                }
            }
        }
    }

    // a wallpaper from two colours; seed picks nothing random at run time, so a theme looks the same every time
    static Bitmap wallpaper(String kind, int w, int h, int top, int bottom, int accent) {
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        p.setShader(new LinearGradient(0, 0, w * .3f, h, top, bottom, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);
        switch (kind) {
            case "hills":
                p.setColor(Preview.mix(accent, 0xffffffff, .55f));
                c.drawCircle(w * .68f, h * .34f, w * .13f, p);
                for (int k = 0; k < 5; k++) {
                    Path q = new Path();
                    q.moveTo(0, h);
                    for (int i = 0; i <= 60; i++) {
                        double t = i / 60.0;
                        q.lineTo((float) (w * t), (float) (h * (.5 + .1 * k) - h * .035 * Math.sin(t * (4.2 + k) + k * 1.7) - h * .018 * Math.sin(t * (9 + 2 * k) + k)));
                    }
                    q.lineTo(w, h);
                    q.close();
                    p.setColor(Preview.mix(Preview.mix(accent, top, .55f), bottom, .16f + .2f * k));
                    c.drawPath(q, p);
                }
                break;
            case "glow":
                float[][] g = {{.15f, .2f, .75f}, {.9f, .42f, .7f}, {.25f, .8f, .85f}};
                for (int i = 0; i < 3; i++) {
                    float[] hsv = new float[3];
                    Color.colorToHSV(accent, hsv);
                    hsv[0] = (hsv[0] + 34 * (i - 1) + 360) % 360;
                    int k = Color.HSVToColor(hsv);
                    p.setShader(new RadialGradient(w * g[i][0], h * g[i][1], w * g[i][2], k & 0xffffff | 0xb0000000, k & 0xffffff, Shader.TileMode.CLAMP));
                    c.drawRect(0, 0, w, h, p);
                }
                p.setShader(null);
                break;
            case "sheets":
                for (int i = 0; i < 6; i++) {
                    c.save();
                    c.rotate(-32, w / 2f, h / 2f);
                    float y = h * (.12f + .17f * i);
                    p.setShadowLayer(w * .05f, 0, -w * .012f, 0x50000000);
                    p.setColor(Preview.mix(Preview.mix(top, accent, .18f * i), bottom, .12f * i));
                    c.drawRect(-w, y, 2 * w, y + h * 1.5f, p);
                    c.restore();
                }
                p.clearShadowLayer();
                break;
            default: // lines
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(w * .0035f);
                for (int i = 0; i < 26; i++) {
                    p.setColor(accent);
                    p.setAlpha(200 - 7 * i);
                    c.drawCircle(w * .82f, h * .72f, w * (.1f + .062f * i), p);
                }
                p.setStyle(Paint.Style.FILL);
        }
        return b;
    }
}
