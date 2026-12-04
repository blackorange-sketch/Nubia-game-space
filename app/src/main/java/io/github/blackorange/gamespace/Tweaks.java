package io.github.blackorange.gamespace;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.view.Display;

import java.util.Locale;
import java.util.TreeSet;

// Per-game extras beyond Nubia's modes:
//  - FPS cap and render scale: Android 13's own game interventions (device_config "game_overlay" + "cmd game mode"),
//    set through Shizuku; they take effect when the game starts again;
//  - screen refresh rate while the game is in front: WatchService switches it and puts the old value back.
final class Tweaks {
    static final int[] FPS = {0, 30, 45, 60, 90, 120};      // 0: no cap
    static final int[] RES = {100, 85, 70, 50};              // percent

    private Tweaks() {}

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("tweaks", Context.MODE_PRIVATE); }

    static int fps(Context c, String pkg) { return prefs(c).getInt("fps_" + pkg, 0); }
    static int res(Context c, String pkg) { return prefs(c).getInt("res_" + pkg, 100); }
    static int hz(Context c, String pkg) { return prefs(c).getInt("hz_" + pkg, 0); }

    static int next(int[] list, int cur) {
        for (int i = 0; i < list.length; i++) if (list[i] == cur) return list[(i + 1) % list.length];
        return list[0];
    }

    // refresh rates the screen has (0 first: the system's own choice)
    static int[] rates(Context c) {
        TreeSet<Integer> s = new TreeSet<>();
        try {
            Display d = ((android.hardware.display.DisplayManager) c.getSystemService(Context.DISPLAY_SERVICE)).getDisplay(Display.DEFAULT_DISPLAY);
            for (Display.Mode m : d.getSupportedModes()) s.add(Math.round(m.getRefreshRate()));
        } catch (Exception ignored) {}
        if (s.isEmpty()) { s.add(60); s.add(120); }
        int[] r = new int[s.size() + 1];
        int i = 1;
        for (int v : s) r[i++] = v;
        return r;
    }

    static boolean anyHz(Context c) {
        for (String pkg : Games.picked(c)) if (hz(c, pkg) > 0) return true;
        return false;
    }

    // Android applies the interventions to apps marked as games; others may be ignored
    static boolean markedGame(Context c, String pkg) {
        try {
            ApplicationInfo ai = c.getPackageManager().getApplicationInfo(pkg, 0);
            return ai.category == ApplicationInfo.CATEGORY_GAME || (ai.flags & ApplicationInfo.FLAG_IS_GAME) != 0;
        } catch (Exception e) { return false; }
    }

    // writes the game's FPS cap / scale to the system; returns the shell's output (empty when all went fine)
    static String applyInterventions(Context c, String pkg, int fps, int res) {
        prefs(c).edit().putInt("fps_" + pkg, fps).putInt("res_" + pkg, res).apply();
        String cmd;
        if (fps == 0 && res == 100) cmd = "device_config delete game_overlay " + pkg + "; cmd game mode standard " + pkg;
        else {
            StringBuilder v = new StringBuilder("mode=2");
            if (res < 100) v.append(String.format(Locale.ROOT, ",downscaleFactor=%.2f", res / 100f));
            if (fps > 0) v.append(",fps=").append(fps);
            String cfg = v + ":" + v.toString().replace("mode=2", "mode=3");
            cmd = "device_config put game_overlay " + pkg + " '" + cfg + "' && cmd game mode performance " + pkg;
        }
        return Grant.sh(cmd);
    }
}
