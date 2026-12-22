package io.github.blackorange.themes;

import android.app.WallpaperColors;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ImageDecoder;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Handler;
import android.os.HandlerThread;
import android.service.wallpaper.WallpaperService;
import android.view.Choreographer;
import android.view.SurfaceHolder;

import java.io.File;
import java.util.Arrays;

// The two wallpapers of a theme as one scene. Out of the black of the always-on display the lock screen's picture opens like an
// iris, the theme's animation plays over it, and unlocking flies on into the home screen's picture. At rest nothing is drawn
public final class MotionWallpaper extends WallpaperService {
    @Override public Engine onCreateEngine() { return new Scene(); }

    final class Scene extends Engine implements Motion.Scenes, Choreographer.FrameCallback {
        private Motion motion;
        private Bitmap lock, home;
        private File[] film = {};
        private boolean light;            // frames without transparency: their black is dropped
        private int accent = 0xff4488ff, w, h;
        private float s, from;
        private int target;
        private long start, filmStart;    // ms; filmStart 0: not playing
        private long length = 1;
        private boolean visible, asked, hidden; // hidden: the way home has begun out of sight
        private long night;               // when the screen began to go out, 0: it is on
        private final Paint pic = new Paint(Paint.FILTER_BITMAP_FLAG), glow = new Paint(Paint.ANTI_ALIAS_FLAG), over = new Paint(Paint.FILTER_BITMAP_FLAG);
        private final Path iris = new Path();
        private final RectF at = new RectF();
        private HandlerThread thread;
        private Handler loader;
        private Bitmap frame, spare;      // shown now / free for the next one
        private int frameNo = -1, wanted = -1;

        @Override public void onCreate(SurfaceHolder holder) {
            super.onCreate(holder);
            thread = new HandlerThread("film");
            thread.start();
            loader = new Handler(thread.getLooper());
            read();
            motion = new Motion(MotionWallpaper.this, this);
            if (isPreview()) { s = 0; target = Motion.AOD; } else { target = motion.real(); s = target; }
        }

        @Override public void onDestroy() {
            super.onDestroy();
            visible = false;
            if (motion != null) motion.stop();
            Choreographer.getInstance().removeFrameCallback(this);
            thread.quitSafely();
        }

        private void read() {
            File d = Motion.dir(MotionWallpaper.this);
            lock = picture(new File(d, "lock.jpg"));
            home = picture(new File(d, "home.jpg"));
            if (lock == null) lock = home;
            if (home == null) home = lock;
            accent = Motion.prefs(MotionWallpaper.this).getInt("accent", accent);
            File[] l = new File(d, "film").listFiles();
            if (l == null) l = new File[0];
            Arrays.sort(l);
            film = l;
            light = Motion.prefs(MotionWallpaper.this).getBoolean("light", false);
            over.setXfermode(light ? new PorterDuffXfermode(PorterDuff.Mode.SCREEN) : null);
        }

        private Bitmap picture(File f) {
            try { return f.exists() ? ImageDecoder.decodeBitmap(ImageDecoder.createSource(f)) : null; } catch (Exception | OutOfMemoryError e) { return null; }
        }

        @Override public void reload() { read(); notifyColorsChanged(); draw(); }

        @Override public WallpaperColors onComputeColors() {
            try {
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inSampleSize = 8;
                Bitmap b = BitmapFactory.decodeFile(new File(Motion.dir(MotionWallpaper.this), "home.jpg").getPath(), o);
                return b == null ? null : WallpaperColors.fromBitmap(b);
            } catch (Exception e) { return null; }
        }

        @Override public void onSurfaceChanged(SurfaceHolder holder, int f, int w, int h) { super.onSurfaceChanged(holder, f, w, h); this.w = w; this.h = h; draw(); }
        @Override public void onSurfaceRedrawNeeded(SurfaceHolder holder) { draw(); }

        @Override public void onVisibilityChanged(boolean v) {
            visible = v;
            if (!v) return;               // time goes on by the clock: a wallpaper hidden for a moment continues where it should be
            if (hidden && target == Motion.HOME && s < target && now() - start < 1500) { start = now(); from = s; }
            hidden = false;
            if (isPreview()) { s = 0; scene(Motion.LOCK); return; }
            motion.woke();
            draw();
            next();
        }

        @Override public void scene(int to) {
            if (isPreview() && !visible) return;
            target = to;
            night = 0;
            hidden = !visible;
            if (to == Motion.AOD) { s = 0; filmStart = 0; frame = null; frameNo = -1; draw(); return; } // the screen is off: the next look starts in the black
            from = s;
            start = now();
            length = Math.max(1, Math.round((to == Motion.LOCK ? 1100 : 1300) * Math.max(.6f, to - s)));
            if (to == Motion.LOCK && film.length > 0) { filmStart = start + 250; wanted = -1; }
            next();
        }

        @Override public void sleeping() { if (visible) { night = now(); filmStart = 0; frame = null; next(); } }

        @Override public android.os.Bundle onCommand(String action, int x, int y, int z, android.os.Bundle extras, boolean wants) {
            if (motion != null && !isPreview()) motion.command(action);
            return super.onCommand(action, x, y, z, extras, wants);
        }

        private long now() { return android.os.SystemClock.uptimeMillis(); }
        private void next() { if (!asked && visible) { asked = true; Choreographer.getInstance().postFrameCallback(this); } }

        @Override public void doFrame(long nanos) {
            asked = false;
            if (!visible) return;
            float p = Math.min(1, (now() - start) / (float) length), e = 1 - (1 - p) * (1 - p) * (1 - p);
            if (s != target) s = p >= 1 ? target : from + (target - from) * e;
            if (filmStart > 0) {
                int n = (int) ((now() - filmStart) * 50 / 1000); // 50 frames a second, those not ready in time are left out
                if (n >= film.length || s >= 1.6f) { filmStart = 0; frame = null; frameNo = -1; } else if (n >= 0) ask(n);
            }
            draw();
            if (s != target || filmStart > 0 || night > 0 && now() - night < 400) next();
            else if (night > 0) return;
            else if (isPreview()) loader.postDelayed(() -> new Handler(getMainLooper()).post(() -> { if (visible) { if (target == Motion.HOME) { s = 0; scene(Motion.LOCK); } else scene(Motion.HOME); } }), 1300);
        }

        // one frame at a time is read on the other thread
        private void ask(int n) {
            if (wanted >= 0 || n == frameNo) return;
            wanted = n;
            Bitmap reuse = spare;
            spare = null;
            File f = film[n];
            loader.post(() -> {
                Bitmap b = null;
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inMutable = true;
                o.inBitmap = reuse;
                try { b = BitmapFactory.decodeFile(f.getPath(), o); } catch (IllegalArgumentException x) { o.inBitmap = null; try { b = BitmapFactory.decodeFile(f.getPath(), o); } catch (Throwable ignored) {} } catch (Throwable ignored) {}
                Bitmap got = b;
                new Handler(getMainLooper()).post(() -> {
                    wanted = -1;
                    if (got == null || filmStart == 0) return;
                    spare = frame;
                    frame = got;
                    frameNo = n;
                });
            });
        }

        private void image(Canvas c, Bitmap b, float zoom, int alpha) {
            if (b == null || alpha <= 0) return;
            float k = Math.max(w / (float) b.getWidth(), h / (float) b.getHeight()) * zoom, x = b.getWidth() * k / 2, y = b.getHeight() * k / 2;
            at.set(w / 2f - x, h / 2f - y, w / 2f + x, h / 2f + y);
            pic.setAlpha(alpha);
            c.drawBitmap(b, null, at, pic);
        }

        private void draw() {
            SurfaceHolder hd = getSurfaceHolder();
            if (w == 0 || !hd.getSurface().isValid()) return;
            Canvas c = null;
            try {
                c = hd.lockHardwareCanvas();
                if (c == null) return;
                paint(c);
            } catch (RuntimeException ignored) { // the surface went away in between
            } finally { if (c != null) try { hd.unlockCanvasAndPost(c); } catch (RuntimeException ignored) {} }
        }

        private void paint(Canvas c) {
            c.drawColor(Color.BLACK);
            float a = Math.max(0, Math.min(1, s)), b = Math.max(0, Math.min(1, s - 1)), full = (float) Math.hypot(w, h) / 2 * 1.05f;
            boolean one = lock == home;   // a single picture: the camera only moves back from it
            if (a > 0 && (b < 1 || one)) {
                int keep = c.save();
                float r = full * a * a;
                if (a < 1) { iris.rewind(); iris.addCircle(w / 2f, h / 2f, r, Path.Direction.CW); c.clipPath(iris); }
                image(c, lock, (1.2f - .2f * a) * (one ? 1.45f - .45f * b : 1 + 1.1f * b), 255);
                if (a < 1) c.drawColor(Math.round(150 * (1 - a)) << 24);
                c.restoreToCount(keep);
                if (a < 1) {              // the glowing edge of the iris
                    float wide = Math.max(8, r * .35f), out = r + wide;
                    int col = accent & 0xffffff;
                    glow.setShader(new RadialGradient(w / 2f, h / 2f, out, new int[]{col, col, Math.round(230 * (1 - a)) << 24 | col, col}, new float[]{0, Math.max(0, (r - wide * .5f) / out), r / out, 1}, Shader.TileMode.CLAMP));
                    c.drawCircle(w / 2f, h / 2f, out, glow);
                }
            }
            // the camera flies through the first picture into the second and settles slowly, already under the icons
            if (b > 0 && !one) { float in = Math.max(0, Math.min(1, (b - .12f) / .5f)); image(c, home, 1.6f - .6f * b, Math.round(255 * in * in * (3 - 2 * in))); }
            if (frame != null) {
                float left = film.length - frameNo, k = w * Math.min(1, frame.getWidth() / 1080f) / frame.getWidth(), x = frame.getWidth() * k / 2 * (1 + b), y = frame.getHeight() * k / 2 * (1 + b);
                over.setAlpha(Math.round(255 * Math.min(1, left / 15) * Math.max(0, 1 - b * 1.8f)));
                at.set(w / 2f - x, h / 2f - y, w / 2f + x, h / 2f + y);
                c.drawBitmap(frame, null, at, over);
            }
            if (night > 0) c.drawColor(Math.round(255 * Math.min(1, (now() - night) / 350f)) << 24); // the screen goes out
        }
    }
}
