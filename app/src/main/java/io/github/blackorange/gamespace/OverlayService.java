package io.github.blackorange.gamespace;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;

import java.util.Locale;

// The floating stats window over games: GPU and CPU load / clock / temperature, memory, battery. Drag it anywhere, tap
// to switch between the full and the compact view; the notification stops it.
public class OverlayService extends Service {
    static final String CH = "overlay", STOP = "stop";
    static volatile boolean running;

    WindowManager wm;
    Panel panel;
    WindowManager.LayoutParams lp;
    Stats stats;
    final Handler h = new Handler(Looper.getMainLooper());
    android.os.HandlerThread workThread;
    Handler work;

    static boolean allowed(Context c) { return Settings.canDrawOverlays(c); }

    static void start(Context c) {
        Intent i = new Intent(c, OverlayService.class);
        if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
    }

    static void stop(Context c) { c.stopService(new Intent(c, OverlayService.class)); }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override
    public int onStartCommand(Intent intent, int flags, int id) {
        if (intent != null && STOP.equals(intent.getAction())) { stopSelf(); return START_NOT_STICKY; }
        if (panel == null) show();
        return START_STICKY;
    }

    void show() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        nm.createNotificationChannel(new NotificationChannel(CH, "Stats overlay", NotificationManager.IMPORTANCE_LOW));
        PendingIntent stop = PendingIntent.getService(this, 1, new Intent(this, OverlayService.class).setAction(STOP), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent open = PendingIntent.getActivity(this, 2, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(this, CH)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle("Stats overlay is on")
                .setContentText("Tap to open Game Space")
                .setContentIntent(open)
                .addAction(new Notification.Action.Builder(null, "STOP", stop).build())
                .setOngoing(true)
                .build();
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else startForeground(1, n);
        if (!allowed(this)) { stopSelf(); return; }

        stats = new Stats(this);
        stats.startShell();
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        panel = new Panel(this);
        SharedPreferences p = getSharedPreferences("overlay", MODE_PRIVATE);
        panel.compact = p.getBoolean("compact", false);
        lp = new WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        loadPos();
        if (Build.VERSION.SDK_INT >= 28) lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        panel.applyPrefs(p);
        p.registerOnSharedPreferenceChangeListener(prefs);
        wm.addView(panel, lp);
        running = true;
        workThread = new android.os.HandlerThread("gs-overlay");
        workThread.start();
        work = new Handler(workThread.getLooper());
        work.post(tick);
    }

    // a position of its own for portrait and for landscape, always kept on the screen
    String orient() { return getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE ? "l" : "p"; }

    void loadPos() {
        SharedPreferences p = getSharedPreferences("overlay", MODE_PRIVATE);
        String o = orient();
        lp.x = p.getInt("x_" + o, p.getInt("x", 40));
        lp.y = p.getInt("y_" + o, p.getInt("y", 120));
        clamp();
    }

    void savePos() {
        String o = orient();
        getSharedPreferences("overlay", MODE_PRIVATE).edit().putInt("x_" + o, lp.x).putInt("y_" + o, lp.y).apply();
    }

    void clamp() {
        if (panel == null) return;
        int sw, sh;
        if (Build.VERSION.SDK_INT >= 30) { android.graphics.Rect b = wm.getCurrentWindowMetrics().getBounds(); sw = b.width(); sh = b.height(); }
        else { android.util.DisplayMetrics dm = getResources().getDisplayMetrics(); sw = dm.widthPixels; sh = dm.heightPixels; }
        lp.x = Math.max(0, Math.min(lp.x, sw - panel.pw()));
        lp.y = Math.max(0, Math.min(lp.y, sh - panel.ph()));
    }

    void relayout() {
        if (panel == null) return;
        clamp();
        try { wm.updateViewLayout(panel, lp); } catch (Exception ignored) {}
    }

    @Override
    public void onConfigurationChanged(android.content.res.Configuration c) {
        super.onConfigurationChanged(c);
        if (panel == null) return;
        // after the turn the window size is known a moment later
        h.postDelayed(() -> { if (panel != null) { loadPos(); relayout(); } }, 250);
    }

    // size / opacity changed in the app: applied at once
    final SharedPreferences.OnSharedPreferenceChangeListener prefs = (sp, key) -> {
        if (panel != null && ("scale".equals(key) || "alpha".equals(key))) { panel.applyPrefs(sp); relayout(); }
    };

    final Runnable tick = new Runnable() {
        public void run() {
            boolean was = panel != null && panel.touchLine();
            stats.update();
            boolean now = panel != null && panel.touchLine();
            h.post(() -> { if (panel != null) { if (was != now) { panel.requestLayout(); relayout(); } panel.invalidate(); } });
            work.postDelayed(this, 1000);
        }
    };

    @Override
    public void onDestroy() {
        running = false;
        if (work != null) { work.removeCallbacks(tick); workThread.quitSafely(); }
        if (panel != null) { try { wm.removeView(panel); } catch (Exception ignored) {} panel = null; }
        if (stats != null) stats.stop();
        getSharedPreferences("overlay", MODE_PRIVATE).unregisterOnSharedPreferenceChangeListener(prefs);
        super.onDestroy();
    }

    // the panel: three lines (GPU, CPU, RAM / battery) with small load bars, or one compact line
    class Panel extends View {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        final float density = getResources().getDisplayMetrics().density;
        float d = density;
        boolean compact;
        LinearGradient bg;
        float bgH;
        final RectF rc = new RectF();
        float downX, downY; int startX, startY; boolean moved;

        Panel(Context c) {
            super(c);
            p.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        }

        void applyPrefs(SharedPreferences sp) {
            d = density * Math.max(0.5f, Math.min(2f, sp.getFloat("scale", 1f)));
            setAlpha(Math.max(0.2f, Math.min(1f, sp.getFloat("alpha", 1f))));
            requestLayout();
            invalidate();
        }

        int pw() { return (int) ((compact ? 230 : 214) * d); }
        int ph() { return (int) ((compact ? 26 : touchLine() ? 84 : 70) * d); }
        boolean touchLine() { return stats != null && stats.tpLevel >= 0; }

        @Override
        protected void onMeasure(int w, int h) {
            setMeasuredDimension(pw(), ph());
        }

        int heat(float t) { return t >= 70 ? 0xffff4d3d : t >= 55 ? 0xffffc23a : 0xff7ee08f; }
        String deg(float t) { return t > 0 ? String.format(Locale.ROOT, "%.0f°", t) : "--"; }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), hh = getHeight(), r = 8 * d;
            if (bg == null || bgH != hh) { bg = new LinearGradient(0, 0, 0, hh, 0xe0181b20, 0xe00c0e11, Shader.TileMode.CLAMP); bgH = hh; }
            p.setShader(bg);
            p.setStyle(Paint.Style.FILL);
            rc.set(0, 0, w, hh);
            c.drawRoundRect(rc, r, r, p);
            p.setShader(null);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1 * d);
            p.setColor(0x88e0322b);
            rc.set(0.5f * d, 0.5f * d, w - 0.5f * d, hh - 0.5f * d);
            c.drawRoundRect(rc, r, r, p);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xffe0322b);
            c.drawRect(0, r, 2.5f * d, hh - r, p);
            Stats s = stats;
            p.setTextSize(11.5f * d);
            if (compact) {
                text(c, String.format(Locale.ROOT, "GPU %s %s  CPU %s %s  RAM %s",
                        s.gpuBusy >= 0 ? s.gpuBusy + "%" : "--", deg(s.gpuC), s.cpuLoad >= 0 ? s.cpuLoad + "%" : mhz(s.cpuMhz), deg(s.cpuC), ram(s)), 9 * d, 17.5f * d, 0xffeef1f4);
                return;
            }
            line(c, 0, "GPU", s.gpuBusy, s.gpuMhz >= 0 ? s.gpuMhz + (s.gpuCapMhz > 0 ? "/" + s.gpuCapMhz + s.gpuWhy : "") + " MHz" : "--", s.gpuC);
            line(c, 1, "CPU", s.cpuLoad, s.cpuMhz > 0 && s.cpuCapMhz > 0 ? String.format(Locale.ROOT, "%.2f/%.2f GHz", s.cpuMhz / 1000f, s.cpuCapMhz / 1000f) : mhz(s.cpuMhz), s.cpuC);
            float y = 61 * d;
            p.setTextSize(11 * d);
            text(c, "RAM", 9 * d, y, 0xffe0322b);
            text(c, ram(s), 38 * d, y, 0xffeef1f4);
            String pw = s.watts > 0 ? String.format(Locale.ROOT, "%s%.1fW ", s.charging ? "+" : "", s.watts) : "";
            text(c, "BAT " + pw + deg(s.batC), 116 * d, y, s.batC > 0 ? heat(s.batC + 15) : 0xff8d96a0);
            if (touchLine()) {
                y = 76 * d;
                text(c, "TCH", 9 * d, y, 0xffe0322b);
                text(c, "level " + s.tpLevel + (s.tpGame == 1 ? "  · game mode" : ""), 38 * d, y, s.tpGame == 1 ? 0xff7ee08f : 0xffeef1f4);
            }
        }

        String mhz(int m) { return m > 0 ? (m >= 1000 ? String.format(Locale.ROOT, "%.2f GHz", m / 1000f) : m + " MHz") : "--"; }
        String ram(Stats s) { return s.ramTotal > 0 ? String.format(Locale.ROOT, "%.1f/%.0f GB", s.ramUsed / 1073741824f, s.ramTotal / 1073741824f) : "--"; }

        void line(Canvas c, int i, String name, int load, String clk, float temp) {
            float y = (17 + i * 21) * d;
            p.setTextSize(11 * d);
            text(c, name, 9 * d, y, 0xffe0322b);
            // load bar
            float bx = 38 * d, bw = 34 * d, by = y - 7 * d;
            p.setColor(0xff2c3138);
            rc.set(bx, by, bx + bw, by + 6 * d);
            c.drawRoundRect(rc, 3 * d, 3 * d, p);
            if (load >= 0) {
                p.setColor(load >= 90 ? 0xffff4d3d : load >= 60 ? 0xffffc23a : 0xff7ee08f);
                rc.set(bx, by, bx + bw * Math.min(100, load) / 100f, by + 6 * d);
                c.drawRoundRect(rc, 3 * d, 3 * d, p);
            }
            text(c, load >= 0 ? load + "%" : (name.equals("CPU") && stats.cpuLoadNeedsShizuku() ? "·" : "--"), 76 * d, y, 0xffeef1f4);
            text(c, clk, 104 * d, y, 0xffb8c0c8);
            p.setTextAlign(Paint.Align.RIGHT);
            text(c, deg(temp), getWidth() - 8 * d, y, temp > 0 ? heat(temp) : 0xff8d96a0);
            p.setTextAlign(Paint.Align.LEFT);
        }

        void text(Canvas c, String s, float x, float y, int color) { p.setColor(color); c.drawText(s, x, y, p); }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: downX = e.getRawX(); downY = e.getRawY(); startX = lp.x; startY = lp.y; moved = false; return true;
                case MotionEvent.ACTION_MOVE:
                    float dx = e.getRawX() - downX, dy = e.getRawY() - downY;
                    if (Math.abs(dx) + Math.abs(dy) > 8 * d) moved = true;
                    if (moved) { lp.x = startX + (int) dx; lp.y = startY + (int) dy; relayout(); }
                    return true;
                case MotionEvent.ACTION_UP:
                    SharedPreferences.Editor ed = getSharedPreferences("overlay", MODE_PRIVATE).edit();
                    if (!moved) { compact = !compact; ed.putBoolean("compact", compact); requestLayout(); relayout(); }
                    ed.apply();
                    savePos();
                    return true;
            }
            return false;
        }
    }
}
