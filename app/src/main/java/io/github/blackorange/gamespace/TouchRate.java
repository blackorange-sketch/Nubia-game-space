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

    // The game mode's other touch params, same "pkg+value," lists. LcdTouchController maps the values to driver levels
    // (TpParmInfor; a value outside its map would throw in system_server, so only these are written):
    //   NubiaperformanceTouchSen / ...TouchFollow: -2..2 -> sensibility / follow_hand_level 0..4 (unlisted: 0 -> 2)
    //   PerformanceTouchProtectLev: "switch&level", switch 1 = on; level -1/0/1 -> rotation_limit_level 1/2/3;
    //   switch 0 -> level 0 (off). Unlisted: on, level 1.
    static final String SEN = "NubiaperformanceTouchSen", FOLLOW = "NubiaperformanceTouchFollow", EDGE = "PerformanceTouchProtectLev";
    static final String[] EDGES = {null, "0&0", "1&-1", "1&0", "1&1"};
    static final String[] EDGE_NAMES = {"AUTO", "OFF", "LOW", "MID", "HIGH"};

    static Map<String, String> parseStr(String v) {
        Map<String, String> m = new java.util.LinkedHashMap<>();
        if (v == null) return m;
        for (String e : v.split(",")) {
            int plus = e.indexOf('+');
            if (plus > 0) m.put(e.substring(0, plus).trim(), e.substring(plus + 1).trim());
        }
        return m;
    }

    static String getStr(Context c, String key, String pkg) {
        return parseStr(Settings.Global.getString(c.getContentResolver(), key)).get(pkg);
    }

    // null removes the game's entry (the ROM's default)
    static boolean setStr(Context c, String key, String pkg, String v) {
        ContentResolver cr = c.getContentResolver();
        Map<String, String> m = parseStr(Settings.Global.getString(cr, key));
        if (v == null) m.remove(pkg); else m.put(pkg, v);
        StringBuilder b = new StringBuilder();
        for (Map.Entry<String, String> e : m.entrySet()) b.append(e.getKey()).append('+').append(e.getValue()).append(',');
        try { return Settings.Global.putString(cr, key, b.toString()); } catch (SecurityException e) { return false; }
    }

    // -2..2, 0 when the game has none
    static int level(Context c, String key, String pkg) {
        try { String v = getStr(c, key, pkg); return v == null ? 0 : Integer.parseInt(v); } catch (NumberFormatException e) { return 0; }
    }

    static int edge(Context c, String pkg) {
        String v = getStr(c, EDGE, pkg);
        for (int i = 1; i < EDGES.length; i++) if (EDGES[i].equals(v)) return i;
        return 0;
    }

    // System bars locked in the game: DisplayPolicy.requestTransientBars ignores a swipe for the status bar
    // (nubia_game_ban_statusbar) or the navigation bar (nubia_game_ban_naviges) while the game scene is on and
    // cc_game_mis_operate is 1 (ZTE_FEATURE_ANTI_MISOPERATE_NUBIA). Global keys: on only while such a game is in front.
    static boolean barsLocked(Context c, String pkg) { return Games.prefs(c).getBoolean("bars_" + pkg, false); }

    static void lockBars(Context c, String pkg, boolean on) {
        Games.prefs(c).edit().putBoolean("bars_" + pkg, on).apply();
    }

    static void bars(Context c, boolean on) {
        ContentResolver cr = c.getContentResolver();
        try {
            if (on) Settings.Global.putInt(cr, "cc_game_mis_operate", 1);
            Settings.Global.putInt(cr, "nubia_game_ban_statusbar", on ? 1 : 0);
            Settings.Global.putInt(cr, "nubia_game_ban_naviges", on ? 1 : 0);
        } catch (SecurityException ignored) {}
    }

    // any touch param of its own: the game scene goes on for it, so the ROM applies them
    static boolean active(Context c, String pkg) {
        return get(c, pkg) > 0 || barsLocked(c, pkg) || getStr(c, SEN, pkg) != null || getStr(c, FOLLOW, pkg) != null || getStr(c, EDGE, pkg) != null;
    }

    static void clear(Context c, String pkg) {
        set(c, pkg, 0);
        lockBars(c, pkg, false);
        setStr(c, SEN, pkg, null);
        setStr(c, FOLLOW, pkg, null);
        setStr(c, EDGE, pkg, null);
    }

    static boolean any(Context c) {
        for (String pkg : Games.picked(c)) if (active(c, pkg)) return true;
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
