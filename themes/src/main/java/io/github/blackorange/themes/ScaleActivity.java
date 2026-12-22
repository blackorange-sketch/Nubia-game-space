package io.github.blackorange.themes;

import android.app.Activity;
import android.app.WallpaperManager;
import android.os.Bundle;
import android.view.View;

// An empty window over the wallpaper. The system passes commands to a live wallpaper only from the window that shows it.
// Xiaomi's super wallpapers understand action_res_scale: the share of the screen's resolution the scene is drawn in
public final class ScaleActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        View v = new View(this);
        setContentView(v);
        float scale = getIntent().getFloatExtra("scale", .75f);
        v.postDelayed(() -> { // by then the wallpaper is visible and its engine runs
            Bundle x = new Bundle();
            x.putFloat("scale", scale);
            try { WallpaperManager.getInstance(this).sendWallpaperCommand(v.getWindowToken(), "action_res_scale", 0, 0, 0, x); } catch (RuntimeException ignored) {}
        }, 700);
        v.postDelayed(this::finish, 1600);
    }
}
