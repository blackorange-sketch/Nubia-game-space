package io.github.blackorange.gamespace;

import android.Manifest;
import android.content.ContentResolver;
import android.content.Context;
import android.content.pm.PackageManager;
import android.provider.Settings;

import java.util.LinkedHashMap;
import java.util.Map;

// Nubia's per-game performance mode: Settings.Global "NubiaperformanceMode" = "pkg+300,pkg2+100," read by the ROM's
// ZPerfGameModeObserver for the app in front: the number's first digit (or the number 1-3 itself) picks the ZPerf
// profile - 1 Eco (1025), 2 Balance (1026, also when the app is not listed), 3 Rise (1027, the most performance).
final class PerfModes {
    static final String KEY = "NubiaperformanceMode";
    static final int ECO = 1, BALANCE = 2, MAX = 3;

    private PerfModes() {}

    static boolean canWrite(Context c) {
        return c.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED;
    }

    static Map<String, Integer> parse(String v) {
        Map<String, Integer> m = new LinkedHashMap<>();
        if (v == null) return m;
        for (String e : v.split(",")) {
            int plus = e.lastIndexOf('+');
            if (plus <= 0) continue;
            try { m.put(e.substring(0, plus).trim(), Integer.parseInt(e.substring(plus + 1).trim())); } catch (NumberFormatException ignored) {}
        }
        return m;
    }

    static int modeOf(int raw) { return raw >= 1 && raw <= 3 ? raw : raw / 100 >= 1 && raw / 100 <= 3 ? raw / 100 : BALANCE; }

    static int get(Context c, String pkg) {
        Integer raw = parse(Settings.Global.getString(c.getContentResolver(), KEY)).get(pkg);
        return raw == null ? BALANCE : modeOf(raw);
    }

    // keeps the other apps' entries as they are; false: no permission
    static boolean set(Context c, String pkg, int mode) {
        ContentResolver cr = c.getContentResolver();
        Map<String, Integer> m = parse(Settings.Global.getString(cr, KEY));
        if (mode <= 0) m.remove(pkg); else m.put(pkg, mode * 100);
        StringBuilder b = new StringBuilder();
        for (Map.Entry<String, Integer> e : m.entrySet()) b.append(e.getKey()).append('+').append(e.getValue()).append(',');
        try { return Settings.Global.putString(cr, KEY, b.toString()); } catch (SecurityException e) { return false; }
    }
}
