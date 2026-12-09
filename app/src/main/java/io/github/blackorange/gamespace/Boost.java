package io.github.blackorange.gamespace;

import android.content.ContentResolver;
import android.content.Context;
import android.content.SharedPreferences;
import android.provider.Settings;

// Experimental: the ROM's own game boost, separate from the per-game ECO / BALANCE / MAX (NubiaperformanceMode).
// cpuperf.SettingsPerf watches Settings.Global nubia_performance_mode (1 / 2 / 3) and nubia_db_game_keys: while bit 0
// of the latter is set (Red Magic's game key) it holds a Qualcomm perf lock through BSPApplicationManager -
// "com.superGamePerf.running" (profile 9), ".cpumode" (18) or ".gpumode" (19). Both keys are global, so Game Space sets
// them only while a game with BOOST is in front and puts the old values back afterwards. Log: "SettingsPerf".
final class Boost {
    static final String MODE = "nubia_performance_mode", KEYS = "nubia_db_game_keys";
    static final String[] NAMES = {"OFF", "RUN", "CPU", "GPU"};

    private Boost() {}

    static int get(Context c, String pkg) { return Games.prefs(c).getInt("boost_" + pkg, 0); }

    static void put(Context c, String pkg, int v) { Games.prefs(c).edit().putInt("boost_" + pkg, v).apply(); }

    static boolean any(Context c) {
        for (String pkg : Games.picked(c)) if (get(c, pkg) > 0) return true;
        return false;
    }

    // mode 0: back to what was there before
    static synchronized void apply(Context c, int mode) {
        ContentResolver cr = c.getContentResolver();
        SharedPreferences p = Games.prefs(c);
        try {
            if (mode > 0) {
                if (!p.contains("boost_saved_keys")) {
                    p.edit().putString("boost_saved_mode", String.valueOf(Settings.Global.getString(cr, MODE)))
                            .putString("boost_saved_keys", String.valueOf(Settings.Global.getString(cr, KEYS))).commit();
                }
                Settings.Global.putInt(cr, MODE, mode);
                int keys = Settings.Global.getInt(cr, KEYS, 0);
                Settings.Global.putInt(cr, KEYS, keys | 1);
            } else if (p.contains("boost_saved_keys")) {
                String k = p.getString("boost_saved_keys", "null"), m = p.getString("boost_saved_mode", "null");
                Settings.Global.putString(cr, KEYS, "null".equals(k) ? "0" : k);
                Settings.Global.putString(cr, MODE, "null".equals(m) ? "0" : m);
                p.edit().remove("boost_saved_keys").remove("boost_saved_mode").commit();
            }
        } catch (SecurityException ignored) {}
    }
}
