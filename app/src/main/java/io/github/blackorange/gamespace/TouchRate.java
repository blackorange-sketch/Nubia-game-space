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

    // why the driver level is not shown, for the card
    static String whyNot() {
        if (!Grant.shizukuRunning()) return "start Shizuku to read the driver";
        if (!Grant.shizukuAllowed()) return "allow Game Space in Shizuku";
        return "no /proc/touchscreen: tap for a scan";
    }

    // everything on this phone that looks like the touch driver's controls and Nubia's touch settings, for a report
    static String scan(Context c, String pkg) {
        StringBuilder b = new StringBuilder();
        b.append("model ").append(android.os.Build.MODEL).append(" / ").append(android.os.Build.DISPLAY).append('\n');
        b.append("setting ").append(KEY).append(" = ").append(Settings.Global.getString(c.getContentResolver(), KEY)).append('\n');
        b.append("game ").append(pkg).append('\n');
        if (!Grant.shizukuRunning() || !Grant.shizukuAllowed()) return b.append("(Shizuku off: no shell scan)").toString();
        String script =
                "echo '## proc/sys touch nodes'; "
              + "for d in /proc/touchscreen /proc/touchpanel /proc/tp /proc/nubia_tp /sys/class/touchscreen /sys/class/touch /sys/touchscreen "
              + "/sys/kernel/touchscreen /sys/devices/virtual/touch /sys/devices/virtual/touchscreen /sys/class/sec/tsp; do "
              + "[ -e $d ] && { echo \"$d:\"; ls -la $d 2>&1 | head -40; }; done; "
              + "echo '## search'; ls -d /proc/*touch* /proc/*tp* /sys/class/*touch* /sys/devices/platform/*touch* /sys/devices/platform/*ts* "
              + "/sys/bus/i2c/devices/*/*rate* /sys/bus/spi/devices/*/*rate* 2>/dev/null | head -30; "
              + "find /sys/devices -maxdepth 6 \\( -iname '*report_rate*' -o -iname '*sample_rate*' -o -iname '*play_game*' -o -iname '*game_mode*' \\) 2>/dev/null | grep -iv 'sound\\|audio\\|iio' | head -30; "
              + "echo '## settings'; for n in global system secure; do settings list $n 2>/dev/null | grep -i 'touch\\|tp_\\|sample\\|report_rate\\|Nubiaperformance' | sed \"s/^/$n: /\"; done; "
              + "echo '## props'; getprop | grep -i 'touch\\|tp\\.\\|_tp\\|tpd\\|report' | head -30; "
              + "echo '## input'; getevent -pl 2>/dev/null | grep -i 'name' | head -10; "
              + "echo '## services'; service list 2>/dev/null | grep -i 'touch\\|nubia\\|zte\\|scene\\|perf' | head -30";
        return b.append(Grant.sh(script)).toString();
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
