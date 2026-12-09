package io.github.blackorange.gamespace;

import android.content.ContentResolver;
import android.content.Context;
import android.provider.Settings;

import java.util.Map;

// Nubia's per-game touch sampling rate: Settings.Global "NubiaperformanceTouchSampleRate" = "pkg+960,pkg2+480,", the
// same "pkg+value" list as NubiaperformanceMode. Game Space writes it; the ROM's performance service puts the rate on
// the touch driver (/proc/touchscreen/tp_report_rate, with play_game) while that game is in front. Not listed: the
// system's own rate. Seen on Red Magic ROMs; whether a given phone's ROM reads it shows in the live driver value.
final class TouchRate {
    static final String KEY = "NubiaperformanceTouchSampleRate";
    static final int[] RATES = {0, 240, 480, 960};     // 0: the system's own choice
    static final String TP = "/proc/touchscreen/";

    private TouchRate() {}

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

    // what the touch driver runs at now: "level N" (+ " game" when its game mode is on); null when not readable
    static String driverNow() {
        long lvl = Stats.readLong(TP + "tp_report_rate");
        if (lvl < 0) {
            // the node may be closed to apps: the shell can usually read it
            String out = Grant.sh("cat " + TP + "tp_report_rate " + TP + "play_game 2>/dev/null");
            String[] p = out.trim().split("\\s+");
            try {
                lvl = Long.parseLong(p[0]);
                return "level " + lvl + (p.length > 1 && "1".equals(p[1]) ? " · game" : "");
            } catch (Exception e) { return null; }
        }
        return "level " + lvl + (Stats.readLong(TP + "play_game") == 1 ? " · game" : "");
    }
}
