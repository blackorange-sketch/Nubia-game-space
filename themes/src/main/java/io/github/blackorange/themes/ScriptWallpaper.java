package io.github.blackorange.themes;

import io.github.blackorange.themekit.Maml;
import android.app.WallpaperColors;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ImageDecoder;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.service.wallpaper.WallpaperService;
import android.view.Choreographer;
import android.view.SurfaceHolder;

import java.io.File;
import java.util.Locale;

// The lock screen of a Xiaomi theme as its script draws it, and on the home screen the theme's moving wallpaper or picture. The
// script runs on a thread of its own. Each time it is first asked what it would draw: when that is the same as on the screen,
// nothing is drawn, and it is asked less often
public final class ScriptWallpaper extends WallpaperService {
    @Override public Engine onCreateEngine() { return new Scene(); }

    static boolean on(Context c) {
        android.app.WallpaperInfo i = android.app.WallpaperManager.getInstance(c).getWallpaperInfo();
        return i != null && i.getComponent().equals(new android.content.ComponentName(c, ScriptWallpaper.class));
    }

    static void clockBack(Context c, boolean always) {
        android.content.SharedPreferences p = c.getSharedPreferences("themes", MODE_PRIVATE);
        if (!always && !p.getBoolean("clockHidden", false) || !Shell.ready()) return;
        String old = p.getString("clockOld", "null");
        if (p.getBoolean("clockBlank", false)) { // in this theme only the clock in a row is seen; the one from before comes back with another theme
            if (!p.contains("clockOld")) p.edit().putString("clockOld", Shell.run("settings get system clock_style_index")).apply();
            Shell.run("settings put system clock_style_index 0");
            p.edit().remove("clockHidden").apply();
            return;
        }
        Shell.run(old.equals("null") || old.equals("" + Digits.LOCK_STYLE) ? "settings put system clock_style_index 0" : "settings put system clock_style_index " + old);
        p.edit().remove("clockOld").remove("clockHidden").apply();
    }

    // A theme without a lock screen of its own shows ZTE's clock again: of the theme before only the pictures stay
    static void noClock(Context c) {
        File d = folder(c, "lock");
        if (!d.exists()) return;
        MainActivity.delete(d);
        Motion.changed(c);
    }

    static File folder(Context c, String what) { return new File(Motion.dir(c), "script_" + what); }

    final class Scene extends Engine implements Motion.Scenes, Choreographer.FrameCallback {
        private Motion motion;
        private HandlerThread thread;
        private Handler work;
        // everything below belongs to that thread
        private Maml lock, home;
        private Bitmap lockPicture, homePicture;
        private int w, h, scene = Motion.HOME, battery = 80;
        private boolean charging, visible, asked, gone, ready, h24 = true;
        private long last, changed, fade = -1, drawn;
        private final Paint pic = new Paint(Paint.FILTER_BITMAP_FLAG), layer = new Paint();
        private final Runnable again = this::ask;
        private final BroadcastReceiver power = new BroadcastReceiver() { @Override public void onReceive(Context c, Intent i) { work.post(() -> { battery(i); ask(); }); } };

        @Override public void onCreate(SurfaceHolder holder) {
            super.onCreate(holder);
            thread = new HandlerThread("script");
            thread.start();
            work = new Handler(thread.getLooper());
            Intent now = registerReceiver(power, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            work.post(() -> { if (now != null) battery(now); });
            if (isPreview()) { work.post(() -> scene = Motion.LOCK); return; }
            motion = new Motion(ScriptWallpaper.this, this);
            int r = motion.real();
            work.post(() -> scene = r);
        }

        @Override public void onDestroy() {
            super.onDestroy();
            if (motion != null) motion.stop();
            unregisterReceiver(power);
            work.post(() -> { gone = true; visible = false; lock = home = null; });
            thread.quitSafely();
            // ZTE's clock is hidden while this wallpaper draws one. When another wallpaper has been chosen, it must come back
            if (!isPreview()) new Handler(android.os.Looper.getMainLooper()).postDelayed(() -> { if (!on(ScriptWallpaper.this)) new Thread(() -> clockBack(ScriptWallpaper.this, false)).start(); }, 5000);
        }

        private void battery(Intent i) {
            battery = Math.round(100f * i.getIntExtra(BatteryManager.EXTRA_LEVEL, 80) / Math.max(1, i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)));
            charging = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
        }

        private Bitmap picture(String n) {
            File f = new File(Motion.dir(ScriptWallpaper.this), n);
            try { return f.exists() ? ImageDecoder.decodeBitmap(ImageDecoder.createSource(f), (d, i, s) -> {
                d.setAllocator(ImageDecoder.ALLOCATOR_HARDWARE); // one copy, in the graphics memory
                float k = Math.max(w / (float) i.getSize().getWidth(), h / (float) i.getSize().getHeight()); // no larger than the screen needs
                if (k < .95f) d.setTargetSize(Math.round(i.getSize().getWidth() * k), Math.round(i.getSize().getHeight() * k));
            }) : null; } catch (Exception | OutOfMemoryError e) { return null; }
        }

        // The lock screen is not needed until the screen goes dark: its pictures leave the memory meanwhile, and come back then
        private boolean freed, cold;
        private final Runnable rest = () -> {
            if (gone || scene != Motion.HOME || freed || !ready) return;
            freed = true;
            if (lock != null) { lock.free(); if (lockPicture != homePicture) lock.wallpaper = null; }
            if (lockPicture != homePicture) lockPicture = null;
            System.gc();
        };
        private void back() {
            work.removeCallbacks(rest);
            if (!freed) return;
            freed = false;
            cold = true;
            if (lockPicture == null) { lockPicture = picture("lock.jpg"); if (lockPicture == null) lockPicture = homePicture; if (lock != null) lock.wallpaper = lockPicture; }
        }

        private Maml script(String n, Bitmap under) {
            File d = folder(ScriptWallpaper.this, n);
            if (!d.exists()) return null;
            try { Maml m = new Maml(d, Locale.getDefault()); m.wallpaper = under; m.hardware = true; if (w > 0) m.size(w, h); m.weather(Weather.rows(ScriptWallpaper.this)); return m; } catch (Exception e) { return null; }
        }

        private void read() {
            if (w == 0) return;           // the script asks for the size of the screen at once
            ready = true;
            freed = false;
            lockPicture = picture("lock.jpg");
            homePicture = picture("home.jpg");
            if (lockPicture == null) lockPicture = homePicture;
            if (homePicture == null) homePicture = lockPicture;
            lock = script("lock", lockPicture);
            home = script("home", homePicture);
            h24 = android.text.format.DateFormat.is24HourFormat(ScriptWallpaper.this);
            for (Maml m : new Maml[]{lock, home}) if (m != null) { state(m); m.event("init"); m.draw(null); m.event("resume"); }
            last = 0;
            if (scene == Motion.HOME) { work.removeCallbacks(rest); work.postDelayed(rest, 15000); }
            sky = Weather.at(ScriptWallpaper.this);
        }
        private long sky;
        private void weather() { // new, or gone out of date
            long at = Weather.at(ScriptWallpaper.this);
            if (at == sky && System.currentTimeMillis() - at < 8 * 3600_000L) return;
            sky = at;
            for (Maml m : new Maml[]{lock, home}) if (m != null) m.weather(Weather.rows(ScriptWallpaper.this));
            last = 0;
        }

        private void state(Maml m) { m.battery = battery; m.charging = charging; m.hours24 = h24; m.time(SystemClock.uptimeMillis(), System.currentTimeMillis()); }

        @Override public void reload() { work.post(() -> { read(); last = 0; draw(true); ask(); }); notifyColorsChanged(); }

        @Override public WallpaperColors onComputeColors() {
            try {
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inSampleSize = 8;
                Bitmap b = BitmapFactory.decodeFile(new File(Motion.dir(ScriptWallpaper.this), "home.jpg").getPath(), o);
                return b == null ? null : WallpaperColors.fromBitmap(b);
            } catch (Exception e) { return null; }
        }

        @Override public void onSurfaceChanged(SurfaceHolder holder, int f, int pw, int ph) {
            super.onSurfaceChanged(holder, f, pw, ph);
            work.post(() -> { w = pw; h = ph; if (!ready) read(); else for (Maml m : new Maml[]{lock, home}) if (m != null) m.size(w, h); draw(true); ask(); });
        }
        @Override public void onSurfaceRedrawNeeded(SurfaceHolder holder) { // it waits for the picture, but not for ever
            java.util.concurrent.CountDownLatch done = new java.util.concurrent.CountDownLatch(1);
            work.post(() -> { draw(true); done.countDown(); });
            try { done.await(400, java.util.concurrent.TimeUnit.MILLISECONDS); } catch (InterruptedException ignored) {}
        }

        @Override public void onVisibilityChanged(boolean v) {
            work.post(() -> { visible = v; if (v) { h24 = android.text.format.DateFormat.is24HourFormat(ScriptWallpaper.this); if (ready) weather(); draw(true); ask(); } });
            if (v && !isPreview()) Weather.renew(ScriptWallpaper.this, () -> work.post(() -> { if (gone || !ready) return; weather(); ask(); }));
            if (v && motion != null) motion.woke();
        }

        @Override public void scene(int to) {
            work.post(() -> {
                int was = scene;
                scene = to;
                if (to == Motion.HOME) { work.removeCallbacks(rest); work.postDelayed(rest, 15000); } else back();
                if (to == Motion.AOD) { if (lock != null) { state(lock); if (cold) { cold = false; lock.draw(null); } lock.event("pause"); } fade = -1; draw(true); return; } // the next look starts from here
                if (to == Motion.LOCK && was != Motion.LOCK && lock != null) { state(lock); lock.event("resume"); }
                if (to == Motion.HOME && was != Motion.HOME) { if (home != null) { state(home); home.event("resume"); } fade = SystemClock.uptimeMillis(); }
                last = 0;
                changed = SystemClock.uptimeMillis();
                ask();
            });
        }

        @Override public void sleeping() {}

        @Override public android.os.Bundle onCommand(String action, int x, int y, int z, android.os.Bundle extras, boolean wants) {
            if (motion != null) motion.command(action);
            return super.onCommand(action, x, y, z, extras, wants);
        }

        private void ask() { if (!asked && visible && !gone) { asked = true; work.removeCallbacks(again); Choreographer.getInstance().postFrameCallback(this); } }

        @Override public void doFrame(long nanos) {
            asked = false;
            if (!visible || gone) return;
            long t = SystemClock.uptimeMillis();
            if (t - drawn >= (scene == Motion.HOME && fade < 0 ? 38 : 14)) draw(false); // 26 frames a second under the icons are enough
            if (fade >= 0 || t - changed < 700) ask();
            else if (scene != Motion.HOME && lock != null || scene == Motion.HOME && home != null) work.postDelayed(again, t - changed < 15000 ? 120 : 400);
        }

        private void draw(boolean must) {
            SurfaceHolder hd = getSurfaceHolder();
            if (w == 0 || gone || !hd.getSurface().isValid()) return;
            long t = SystemClock.uptimeMillis();
            float over = fade < 0 ? 1 : Math.min(1, (t - fade) / 380f); // the home screen comes through the lock screen
            Maml m = scene == Motion.HOME ? home : lock;
            long sign = scene == Motion.HOME ? 1 : 2;
            if (m != null) { state(m); sign += m.draw(null) * 3; }
            if (!must && over >= 1 && fade < 0 && sign == last) return;
            if (sign != last || fade >= 0) changed = t;
            last = sign;
            drawn = t;
            Canvas c = null;
            try {
                c = hd.lockHardwareCanvas();
                if (c == null) return;
                c.drawColor(Color.BLACK);
                if (scene != Motion.HOME || over < 1) one(c, lock, lockPicture);
                if (scene == Motion.HOME) {
                    int keep = c.save();
                    if (over < 1) { layer.setAlpha(Math.round(255 * over)); c.saveLayer(null, layer); }
                    one(c, home, homePicture);
                    c.restoreToCount(keep);
                }
            } catch (RuntimeException ignored) { // the surface went away in between
            } finally { if (c != null) try { hd.unlockCanvasAndPost(c); } catch (RuntimeException ignored) {} }
            if (over >= 1) fade = -1;
        }

        private void one(Canvas c, Maml m, Bitmap b) {
            if (b != null) { // many scripts draw it themselves, others count on it lying there
                float k = Math.max(w / (float) b.getWidth(), h / (float) b.getHeight()), x = b.getWidth() * k / 2, y = b.getHeight() * k / 2;
                c.drawBitmap(b, null, new RectF(w / 2f - x, h / 2f - y, w / 2f + x, h / 2f + y), pic);
            }
            if (m != null) m.draw(c);
        }
    }
}
