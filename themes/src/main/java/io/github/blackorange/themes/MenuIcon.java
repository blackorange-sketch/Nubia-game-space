package io.github.blackorange.themes;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

// The sign of a menu item: white lines on a coloured plate
final class MenuIcon extends View {
    private final String key;
    private final int colour;

    MenuIcon(Context c, String key, int colour) { super(c); this.key = key; this.colour = colour; }

    @Override protected void onDraw(Canvas c) {
        float s = getWidth() / 24f;
        c.scale(s, s);
        Paint f = new Paint(Paint.ANTI_ALIAS_FLAG), p = new Paint(Paint.ANTI_ALIAS_FLAG);
        f.setColor(colour);
        c.drawRoundRect(new RectF(0, 0, 24, 24), 7.5f, 7.5f, f);
        f.setColor(0xffffffff);
        p.setColor(0xffffffff);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.5f);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        switch (key) {
            case "colour": {
                Path d = new Path();
                d.moveTo(12, 5.5f);
                d.cubicTo(15, 9, 17, 11.4f, 17, 13.8f);
                d.cubicTo(17, 16.6f, 14.8f, 18.6f, 12, 18.6f);
                d.cubicTo(9.2f, 18.6f, 7, 16.6f, 7, 13.8f);
                d.cubicTo(7, 11.4f, 9, 9, 12, 5.5f);
                c.drawPath(d, p);
                break;
            }
            case "icons": for (int i = 0; i < 4; i++) { float x = 5.6f + 7.2f * (i % 2), y = 5.6f + 7.2f * (i / 2); c.drawRoundRect(new RectF(x, y, x + 5.4f, y + 5.4f), 1.7f, 1.7f, i == 3 ? f : p); } break;
            case "panel":
                c.drawRoundRect(new RectF(5.5f, 6, 18.5f, 10.4f), 2.2f, 2.2f, f);
                c.drawCircle(8, 15.4f, 2.3f, p);
                c.drawCircle(16, 15.4f, 2.3f, p);
                break;
            case "notes":
                c.drawRoundRect(new RectF(5.5f, 6.5f, 18.5f, 15.5f), 2.6f, 2.6f, p);
                c.drawLine(8.5f, 9.8f, 15.5f, 9.8f, p);
                c.drawLine(8.5f, 12.4f, 13, 12.4f, p);
                c.drawLine(8, 18.4f, 16, 18.4f, p);
                break;
            case "volume": {
                Path d = new Path();
                d.moveTo(6, 10.4f); d.lineTo(8.4f, 10.4f); d.lineTo(11.6f, 7.4f); d.lineTo(11.6f, 16.6f); d.lineTo(8.4f, 13.6f); d.lineTo(6, 13.6f); d.close();
                c.drawPath(d, f);
                c.drawPath(d, p);
                c.drawArc(new RectF(10.6f, 9.2f, 16.2f, 14.8f), -50, 100, false, p);
                c.drawArc(new RectF(9, 6.4f, 19, 17.6f), -48, 96, false, p);
                break;
            }
            case "status":
                for (int i = 0; i < 3; i++) c.drawLine(6 + 2.4f * i, 15, 6 + 2.4f * i, 12.8f - 2 * i, p);
                c.drawRoundRect(new RectF(13, 9, 18, 15), 1.4f, 1.4f, p);
                c.drawRect(14.4f, 11.6f, 16.6f, 13.6f, f);
                break;
            case "settings":
                c.drawRoundRect(new RectF(5.5f, 6.4f, 18.5f, 11), 2.3f, 2.3f, p);
                c.drawCircle(16, 8.7f, 1.1f, f);
                c.drawRoundRect(new RectF(5.5f, 13.4f, 18.5f, 18), 2.3f, 2.3f, p);
                c.drawCircle(8, 15.7f, 1.1f, f);
                break;
            case "wall": {
                c.drawRoundRect(new RectF(5.5f, 6, 18.5f, 18), 2.4f, 2.4f, p);
                Path d = new Path();
                d.moveTo(6.5f, 16); d.lineTo(10, 12); d.lineTo(12.6f, 14.8f); d.lineTo(14.6f, 13); d.lineTo(17.6f, 16);
                c.drawPath(d, p);
                c.drawCircle(15, 9.4f, 1.1f, f);
                break;
            }
            case "lock":
                c.drawRoundRect(new RectF(6.6f, 11, 17.4f, 18.6f), 2, 2, p);
                c.drawArc(new RectF(8.6f, 5.4f, 15.4f, 12.8f), 180, 180, false, p);
                c.drawCircle(12, 14.8f, 1.2f, f);
                break;
            case "aod":
                c.drawRoundRect(new RectF(7.5f, 5, 16.5f, 19), 2, 2, p);
                c.drawLine(12, 9.5f, 12, 12, p);
                c.drawLine(12, 12, 13.8f, 13, p);
                break;
            case "motion": {
                c.drawCircle(7.6f, 12, 1.6f, f);
                Path d = new Path();
                d.moveTo(11, 12); d.lineTo(18, 12); d.moveTo(15, 8.8f); d.lineTo(18.2f, 12); d.lineTo(15, 15.2f);
                c.drawPath(d, p);
                break;
            }
            case "font": {
                Path d = new Path();
                d.moveTo(6.8f, 17.4f); d.lineTo(12, 6.4f); d.lineTo(17.2f, 17.4f); d.moveTo(8.8f, 13.6f); d.lineTo(15.2f, 13.6f);
                c.drawPath(d, p);
                break;
            }
            case "sounds":
                c.drawCircle(8.4f, 16.2f, 2.1f, f);
                c.drawCircle(15.6f, 14.6f, 2.1f, f);
                c.drawLine(10.4f, 16.2f, 10.4f, 7.6f, p);
                c.drawLine(17.6f, 14.6f, 17.6f, 6, p);
                c.drawLine(10.4f, 7.6f, 17.6f, 6, p);
                break;
            case "phone":
                c.drawRoundRect(new RectF(7.2f, 4.8f, 16.8f, 19.2f), 2.2f, 2.2f, p);
                c.drawRoundRect(new RectF(9.4f, 7.4f, 14.6f, 12.6f), 1.2f, 1.2f, f);
                c.drawLine(10.8f, 16.4f, 13.2f, 16.4f, p);
                break;
            case "saved":
                c.drawRoundRect(new RectF(8, 5.5f, 18.5f, 15), 2.2f, 2.2f, p);
                c.drawLine(5.5f, 9, 5.5f, 16.4f, p);
                c.drawLine(7, 18.2f, 15, 18.2f, p);
                break;
            default:
                for (int i = 0; i < 3; i++) { float y = 7.5f + 4.5f * i, x = i == 1 ? 9 : 15; c.drawLine(6, y, 18, y, p); c.drawCircle(x, y, 1.8f, f); }
        }
    }
}
