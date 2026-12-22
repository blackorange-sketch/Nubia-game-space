package io.github.blackorange.themes;

import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;
import android.service.wallpaper.WallpaperService;
import android.view.SurfaceHolder;

import java.io.File;

// One video for all three scenes: it starts from its first frame when the screen wakes, waits on the lock screen at the chosen
// moment and plays to the end after unlocking. The last frame stays as the home screen's picture
public final class VideoWallpaper extends WallpaperService {
    @Override public Engine onCreateEngine() { return new Film(); }

    final class Film extends Engine implements Motion.Scenes {
        private final Handler main = new Handler(Looper.getMainLooper());
        private Motion motion;
        private MediaPlayer p;
        private boolean ready, visible;
        private int target, stop;         // where the lock screen waits, ms
        private final Runnable watch = new Runnable() {
            @Override public void run() {
                if (!ready || target != Motion.LOCK) return;
                try {
                    if (p.getCurrentPosition() >= stop) { p.pause(); if (isPreview()) main.postDelayed(() -> { if (visible) scene(Motion.HOME); }, 1200); return; }
                } catch (IllegalStateException e) { return; }
                main.postDelayed(this, 12);
            }
        };

        @Override public void onCreate(SurfaceHolder h) {
            super.onCreate(h);
            motion = new Motion(VideoWallpaper.this, this);
            target = isPreview() ? Motion.LOCK : motion.real();
        }

        @Override public void onDestroy() { super.onDestroy(); motion.stop(); close(); }
        @Override public void onSurfaceCreated(SurfaceHolder h) { super.onSurfaceCreated(h); open(); }
        @Override public void onSurfaceDestroyed(SurfaceHolder h) { close(); super.onSurfaceDestroyed(h); }
        @Override public void reload() { if (getSurfaceHolder().getSurface().isValid()) open(); }

        private void close() {
            ready = false;
            main.removeCallbacksAndMessages(null);
            if (p != null) p.release();
            p = null;
        }

        private void open() {
            close();
            stop = Motion.prefs(VideoWallpaper.this).getInt("stop", 1000);
            try {
                p = new MediaPlayer();
                p.setDataSource(new File(Motion.dir(VideoWallpaper.this), "video").getPath());
                p.setSurface(getSurfaceHolder().getSurface());
                p.setVolume(0, 0);
                p.setOnPreparedListener(m -> {
                    m.setVideoScalingMode(MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING);
                    ready = true;
                    if (isPreview()) { scene(Motion.LOCK); return; }
                    // set or restarted in the middle: straight to the picture of the scene
                    m.seekTo(target == Motion.AOD ? 0 : target == Motion.LOCK ? stop : Math.max(0, m.getDuration() - 40), MediaPlayer.SEEK_CLOSEST);
                });
                p.setOnErrorListener((m, a, b) -> { ready = false; return true; });
                p.prepareAsync();
            } catch (Exception e) { close(); }
        }

        @Override public void scene(int to) {
            target = to;
            if (!ready) return;
            main.removeCallbacks(watch);
            try {
                if (to == Motion.AOD) { if (p.isPlaying()) p.pause(); p.seekTo(0, MediaPlayer.SEEK_CLOSEST); return; }
                if (to == Motion.HOME && p.getCurrentPosition() >= p.getDuration() - 60) return; // already there
                p.start();
                if (to == Motion.LOCK) watch.run();
            } catch (IllegalStateException e) { open(); }
        }

        @Override public void sleeping() {} // the picture stands still while the screen goes out

        @Override public android.os.Bundle onCommand(String action, int x, int y, int z, android.os.Bundle extras, boolean wants) {
            if (motion != null && !isPreview()) motion.command(action);
            return super.onCommand(action, x, y, z, extras, wants);
        }

        @Override public void onVisibilityChanged(boolean v) {
            visible = v;
            if (v && !isPreview()) motion.woke();
        }
    }
}
