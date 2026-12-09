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
        boolean was = false;
        try { was = on(c); } catch (Exception ignored) {}
        boolean ok;
        try { ok = Settings.Global.putInt(c.getContentResolver(), KEY, on ? 1 : 0); }
        catch (SecurityException e) { return false; }
        // On this phone turning charging back on leaves the charger at normal speed (the fast-charge handshake is gone
        // until the cable is plugged in again); no app can redo that handshake, so say so.
        if (ok && was && !on && plugged(c)) replugNote(c);
        else if (ok && on) clearNote(c);
        return ok;
    }

    // charging back on for sure: the ROM writes the driver only when the switch changes, so 1 then 0 makes it write
    // battery_charging_enabled = 1 even if the switch already reads 0
    static boolean restore(Context c) {
        try {
            ContentResolver cr = c.getContentResolver();
            Settings.Global.putInt(cr, KEY, 1);
            try { Thread.sleep(700); } catch (InterruptedException ignored) {}
            Settings.Global.putInt(cr, KEY, 0);
            clearNote(c);
            return true;
        } catch (SecurityException e) { return false; }
    }

    static final String CH = "bypass";
    static final int NOTE = 71;

    static void replugNote(Context c) {
        try {
            android.app.NotificationManager nm = c.getSystemService(android.app.NotificationManager.class);
            nm.createNotificationChannel(new android.app.NotificationChannel(CH, "Bypass charging", android.app.NotificationManager.IMPORTANCE_DEFAULT));
            nm.notify(NOTE, new android.app.Notification.Builder(c, CH)
                    .setSmallIcon(R.drawable.ic_stat)
                    .setContentTitle("Bypass charging is off")
                    .setContentText("Unplug the cable and plug it in again for fast charging")
                    .setTimeoutAfter(10 * 60 * 1000)
                    .setAutoCancel(true).build());
        } catch (Exception ignored) {}
    }

    static void clearNote(Context c) {
        try { c.getSystemService(android.app.NotificationManager.class).cancel(NOTE); } catch (Exception ignored) {}
    }

    static boolean on(Context c) { return Settings.Global.getInt(c.getContentResolver(), KEY, 0) == 1; }

    // never with the battery below this: while bypassing it does not charge (ZTE's own tile uses 20 %)
    static final int MIN_LEVEL = 20;

    static int level(Context c) {
        Intent b = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (b == null) return -1;
        int l = b.getIntExtra(BatteryManager.EXTRA_LEVEL, -1), sc = b.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        return l < 0 ? -1 : l * 100 / Math.max(1, sc);
    }

    // may it go on now: plugged in and enough battery
    static String blocked(Context c) {
        if (!plugged(c)) return "plug the charger in";
        int l = level(c);
        if (l >= 0 && l < MIN_LEVEL) return "battery below " + MIN_LEVEL + " %: let it charge first";
        return null;
    }

    // per game: on while the game is in front (and the phone is plugged in)
    static boolean forGame(Context c, String pkg) { return Games.prefs(c).getBoolean("bypass_" + pkg, false); }

    static void setForGame(Context c, String pkg, boolean on) { Games.prefs(c).edit().putBoolean("bypass_" + pkg, on).apply(); }

    static boolean anyGame(Context c) {
        for (String pkg : Games.picked(c)) if (forGame(c, pkg)) return true;
        return false;
    }

    static String status(Context c) {
        Intent b = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        int st = b == null ? -1 : b.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        switch (st) {
            case BatteryManager.BATTERY_STATUS_CHARGING: return "charging";
            case BatteryManager.BATTERY_STATUS_NOT_CHARGING: return "not charging";
            case BatteryManager.BATTERY_STATUS_DISCHARGING: return "discharging";
            case BatteryManager.BATTERY_STATUS_FULL: return "full";
            default: return "unknown";
        }
    }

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

    // µAh in the battery (fuel gauge's charge counter); Long.MIN_VALUE when not given
    static long counter(Context c) {
        BatteryManager bm = (BatteryManager) c.getSystemService(Context.BATTERY_SERVICE);
        return bm.getLongProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER);
    }

    // mA from the change of the charge counter over `ms` (what really went in or out of the battery); NaN without it
    static float counterRate(Context c, long ms) {
        long a = counter(c), t0 = System.currentTimeMillis();
        try { Thread.sleep(ms); } catch (InterruptedException ignored) {}
        long b = counter(c), t1 = System.currentTimeMillis();
        if (a == Long.MIN_VALUE || b == Long.MIN_VALUE || a <= 0 || b <= 0) return Float.NaN;
        return (b - a) / 1000f * 3600000f / (t1 - t0);   // µAh -> mAh, per hour -> mA
    }

    // 34 s plugged as usual, 39 s with the switch on, then off again
    static String test(Context c) {
        if (!PerfModes.canWrite(c)) return "Grant the permission first (main screen).";
        if (!plugged(c)) return "Plug the charger in first: the test watches whether the battery stops charging.";
        if (level(c) >= 0 && level(c) < MIN_LEVEL) return "Battery below " + MIN_LEVEL + " %: let it charge first.";
        StringBuilder r = new StringBuilder();
        String nodes = Grant.shizukuRunning() && Grant.shizukuAllowed()
                ? Grant.sh("ls /sys/class/qcom-battery/ 2>&1 | grep -iE 'charging_enabled|charge_mode|denied'").trim() : "";
        if (!nodes.isEmpty()) r.append("Driver: ").append(nodes.replace('\n', ' ')).append('\n');
        // what the battery gauge says (current) and what really changes in the battery (charge counter, 30 s each)
        float before = current(c, 4000);
        float beforeQ = counterRate(c, 30000);
        String stBefore = status(c);
        set(c, true);
        try { Thread.sleep(5000); } catch (InterruptedException ignored) {}
        float during = current(c, 4000);
        float duringQ = counterRate(c, 30000);
        String stDuring = status(c);
        set(c, false);
        r.append(String.format(Locale.ROOT, "Normal: gauge %+.0f mA, charge counter %+.0f mA (%s)\n", before, beforeQ, stBefore));
        r.append(String.format(Locale.ROOT, "Bypass: gauge %+.0f mA, charge counter %+.0f mA (%s)\n\n", during, duringQ, stDuring));
        if (Float.isNaN(duringQ) || Float.isNaN(beforeQ)) r.append("The battery gives no charge counter: watch the battery % with the tile on instead.");
        else if (beforeQ > 150 && Math.abs(duringQ) < Math.max(150, beforeQ * 0.15f)) r.append("Bypass works: the battery neither charges nor drains, the phone runs on the charger.");
        else if (beforeQ > 150 && duringQ < -150) r.append("Charging stops, but the phone then runs on the battery: this is not bypass, it would drain the battery while plugged in.");
        else if (beforeQ > 150 && duringQ < beforeQ * 0.5f) r.append("The battery charges slower with it on; not a clear bypass.");
        else r.append("No clear change: plug a charger that charges fast, then try again.");
        if (Grant.shizukuRunning() && Grant.shizukuAllowed()) {
            String log = Grant.sh("logcat -d -t 2000 2>/dev/null | grep -iE 'charge separation|battery_charging_enabled|File is not exist|Write node success' | tail -6").trim();
            if (!log.isEmpty()) r.append("\n\nSystem log:\n").append(log);
        }
        return r.toString();
    }
}
