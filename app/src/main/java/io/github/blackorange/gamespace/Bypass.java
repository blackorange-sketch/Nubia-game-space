package io.github.blackorange.gamespace;

import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.provider.Settings;

import java.util.Locale;

// Charging that feeds the phone, not the battery, while it is plugged in. ZteBatteryService (not the Red Magic code)
// watches Settings.Global charge_separation_switch: with the feature ZTE_FEATURE_CHARGER_ADSP it writes "0" to
// /sys/class/qcom-battery/battery_charging_enabled when the switch is 1 (and "1" back at 0), if that node exists. The
// node is closed to apps, so the test measures the battery current: charging stops -> it falls to about zero.
final class Bypass {
    static final String KEY = "charge_separation_switch";

    private Bypass() {}

    static boolean set(Context c, boolean on) {
        try { return Settings.Global.putInt(c.getContentResolver(), KEY, on ? 1 : 0); }
        catch (SecurityException e) { return false; }
    }

    static boolean on(Context c) { return Settings.Global.getInt(c.getContentResolver(), KEY, 0) == 1; }

    static boolean plugged(Context c) {
        Intent b = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        return b != null && b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
    }

    // mA into the battery (+ charging, - draining), averaged over `ms`
    static float current(Context c, long ms) {
        BatteryManager bm = (BatteryManager) c.getSystemService(Context.BATTERY_SERVICE);
        long sum = 0; int n = 0;
        long end = System.currentTimeMillis() + ms;
        while (System.currentTimeMillis() < end) {
            long ua = bm.getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
            if (ua != Long.MIN_VALUE && ua != 0) { sum += ua; n++; }
            try { Thread.sleep(250); } catch (InterruptedException e) { break; }
        }
        if (n == 0) return Float.NaN;
        float ma = sum / (float) n;
        if (Math.abs(ma) > 20000) ma /= 1000f;   // most ROMs give µA, some mA
        return ma;
    }

    // 8 s plugged as usual, 12 s with the switch on, then off again; the report shows whether charging stopped
    static String test(Context c) {
        if (!PerfModes.canWrite(c)) return "Grant the permission first (main screen).";
        if (!plugged(c)) return "Plug the charger in first: the test watches whether the battery stops charging.";
        StringBuilder r = new StringBuilder();
        String nodes = Grant.shizukuRunning() && Grant.shizukuAllowed()
                ? Grant.sh("ls /sys/class/qcom-battery/ 2>&1 | grep -iE 'charging_enabled|charge_mode|denied'").trim() : "";
        if (!nodes.isEmpty()) r.append("Driver: ").append(nodes.replace('\n', ' ')).append('\n');
        float before = current(c, 8000);
        set(c, true);
        try { Thread.sleep(2000); } catch (InterruptedException ignored) {}
        float during = current(c, 10000);
        set(c, false);
        r.append(String.format(Locale.ROOT, "Battery current: %+.0f mA normally, %+.0f mA with bypass\n", before, during));
        boolean worked = !Float.isNaN(before) && !Float.isNaN(during) && before > 150 && during < before * 0.3f;
        r.append(worked ? "Bypass works: the battery stopped charging while plugged in."
                : "No change: this phone's ROM does not stop charging this way.");
        if (Grant.shizukuRunning() && Grant.shizukuAllowed()) {
            String log = Grant.sh("logcat -d -t 2000 2>/dev/null | grep -iE 'charge separation|battery_charging_enabled|File is not exist|Write node success' | tail -6").trim();
            if (!log.isEmpty()) r.append("\n\nSystem log:\n").append(log);
        }
        return r.toString();
    }
}
