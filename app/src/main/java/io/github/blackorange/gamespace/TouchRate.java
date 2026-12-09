package io.github.blackorange.gamespace;

import android.content.ContentResolver;
import android.content.Context;
import android.provider.Settings;

import java.util.Map;

// Nubia's per-game touch sampling rate: Settings.Global "NubiaperformanceTouchSampleRate" = "pkg+960,pkg2+480,", the
// same "pkg+value" list as NubiaperformanceMode. Game Space writes it; the ROM's performance service puts the rate on
// the touch driver (/proc/touchscreen/tp_report_rate, with play_game) while that game is in front. Not listed: the
// system's own rate. The driver's nodes are closed to apps and the shell (SELinux syna_proc), so the rate is checked by
// measuring the touch reports themselves (TouchTestActivity).
final class TouchRate {
    static final String KEY = "NubiaperformanceTouchSampleRate";
    // 0: the system's own choice. Measured on the Z50S Pro (getevent in a game): 480 and 960 both give ~700 Hz in the
    // game scene (238 Hz without), so one step is enough
    static final int[] RATES = {0, 960};

    private TouchRate() {}

    // Nubia's "game scene": Game Space sets Settings.Global nubia_game_scene = 1 while a game is in front. The ROM's
    // GameModeController watches it and tells LcdTouchController (feature ZTE_FEATURE_ANTI_MISOPERATE_NUBIA, on here)
    // to enter its game mode: it then loads this game's NubiaperformanceTouchSampleRate / TouchSen / TouchFollow /
    // PerformanceTouchProtectLev and writes them to the touch driver from system_server. Without it the driver gets only
    // ScreenRefreshRateController's coarse level (3 or 4).
    static final String SCENE = "nubia_game_scene";

    static void scene(Context c, boolean on) {
        try {
            ContentResolver cr = c.getContentResolver();
            if (Settings.Global.getInt(cr, SCENE, 0) != (on ? 1 : 0)) Settings.Global.putInt(cr, SCENE, on ? 1 : 0);
        } catch (Exception e) { Grant.sh("settings put global " + SCENE + " " + (on ? 1 : 0)); }
    }

    static boolean any(Context c) {
        for (String pkg : Games.picked(c)) if (get(c, pkg) > 0) return true;
        return false;
    }

    static int get(Context c, String pkg) {
        Integer v = PerfModes.parse(Settings.Global.getString(c.getContentResolver(), KEY)).get(pkg);
        return v == null ? 0 : v;
    }

    // keeps the other apps' entries; false: no permission
    static boolean set(Context c, String pkg, int hz) {
        ContentResolver cr = c.getContentResolver();
        Map<String, Integer> m = PerfModes.parse(Settings.Global.getString(cr, KEY));
        if (hz <= 0) m.remove(pkg); else m.put(pkg, hz);
        StringBuilder b = new StringBuilder();
        for (Map.Entry<String, Integer> e : m.entrySet()) b.append(e.getKey()).append('+').append(e.getValue()).append(',');
        try {
            return Settings.Global.putString(cr, KEY, b.toString());
        } catch (SecurityException e) { return false; }
    }

    // everything on this phone that looks like the touch driver's controls and Nubia's touch settings, for a report
    static String scan(Context c, String pkg) {
        StringBuilder b = new StringBuilder();
        b.append("model ").append(android.os.Build.MODEL).append(" / ").append(android.os.Build.DISPLAY).append('\n');
        b.append("setting ").append(KEY).append(" = ").append(Settings.Global.getString(c.getContentResolver(), KEY)).append('\n');
        b.append("game ").append(pkg).append('\n');
        if (!Grant.shizukuRunning() || !Grant.shizukuAllowed()) return b.append("(Shizuku off: no shell scan)").toString();
        String script =
                "echo '## nodes'; ls -d /proc/touchscreen /sys/devices/platform/goodix_ts.0 /sys/devices/platform/zte_touch 2>/dev/null; "
              + "ls /sys/devices/platform/zte_touch /sys/devices/platform/goodix_ts.0 2>&1 | head -60; "
              + "echo '## settings'; for n in global system secure; do settings list $n 2>/dev/null | grep -iE 'touch|tp_|sample|report|Nubiaperformance|game' | sed \"s/^/$n: /\"; done; "
              + "echo '## props'; getprop | grep -iE 'touch|tp\\.|_tp|tpd|report|game' | head -30; "
              + "echo '## services'; service list 2>/dev/null | grep -iE 'touch|nubia|zte|scene|perf|game' | head -30; "
              + "echo '## log'; logcat -d -b main,system,events 2>/dev/null | grep -iE 'touch.?sample|samplerate|report_?rate|play_?game|TouchSampleRate|touchscreen|tp_report' | grep -v 'avc: denied' | tail -60";
        return b.append(Grant.sh(script)).toString();
    }

}
