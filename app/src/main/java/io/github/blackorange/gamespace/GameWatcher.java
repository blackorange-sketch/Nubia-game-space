package io.github.blackorange.gamespace;

import android.accessibilityservice.AccessibilityService;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.provider.Settings;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;
import android.view.inputmethod.InputMethodManager;

import java.util.HashSet;
import java.util.Set;

// Switches the screen refresh rate the moment a game with its own rate comes to the front, and puts the previous
// value back when it leaves. The system tells it which app's window opened (an accessibility event, nothing else is
// read), so there is no polling. Turned on only while some game has a rate; the app enables it itself (it holds
// WRITE_SECURE_SETTINGS), no trip to the accessibility settings.
public class GameWatcher extends AccessibilityService {
    static volatile boolean running;
    String applied;          // the game whose rate is set now (null: the user's own setting)
    boolean scene;           // nubia_game_scene is on (a game with its own touch rate is in front)
    boolean bars;            // the system bars are locked (a game with BARS LOCK is in front)
    int boost;               // the ROM's game boost now (0: off)
    boolean bypass;          // this watcher turned bypass charging on for the game in front
    // bypass charging never stays on without a charger: the battery would not charge next time it is plugged in
    final android.content.BroadcastReceiver power = new android.content.BroadcastReceiver() {
        @Override public void onReceive(android.content.Context c, android.content.Intent i) {
            if (android.content.Intent.ACTION_POWER_DISCONNECTED.equals(i.getAction())) { bypass = false; new Thread(() -> { Bypass.set(c, false); Bypass.clearNote(c); }).start(); }
            else if (android.content.Intent.ACTION_BATTERY_LOW.equals(i.getAction())) { bypass = false; new Thread(() -> Bypass.set(c, false)).start(); }
        }
    };
    final Set<String> ignore = new HashSet<>();

    static ComponentName me(Context c) { return new ComponentName(c, GameWatcher.class); }

    static boolean wanted(Context c) {
        return Tweaks.anyHz(c) || TouchRate.any(c) || Boost.any(c) || Bypass.anyGame(c) || Bypass.on(c);
    }

    // The system lists the watcher as enabled but does not necessarily run it: when its process is killed (memory, the
    // ROM's cleaner) Android marks the service "not working" and never binds it again, while the setting still names
    // it. So "listed" is not enough: ask the system which accessibility services are really bound.
    static boolean bound(Context c) {
        try {
            android.view.accessibility.AccessibilityManager am =
                    (android.view.accessibility.AccessibilityManager) c.getSystemService(Context.ACCESSIBILITY_SERVICE);
            for (android.accessibilityservice.AccessibilityServiceInfo i
                    : am.getEnabledAccessibilityServiceList(android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_ALL_MASK)) {
                android.content.pm.ServiceInfo si = i.getResolveInfo().serviceInfo;
                if (si.packageName.equals(c.getPackageName()) && si.name.equals(GameWatcher.class.getName())) return true;
            }
        } catch (Exception ignored) { return true; }   // cannot ask: do not shake the setting for nothing
        return false;
    }

    static long lastHeal, lastChange;   // (this process: the app's, where sync / heal run)

    static SharedPreferences stats(Context c) { return c.getSharedPreferences("watch_stats", Context.MODE_PRIVATE | Context.MODE_MULTI_PROCESS); }

    // the watcher is wanted, listed and not running: take it out of the list and put it back, which clears the
    // "not working" mark and makes the system start it again. Blocks ~1 s: not on the UI thread.
    static synchronized boolean heal(Context c) {
        long now = android.os.SystemClock.elapsedRealtime();
        if (now < 120000 || now - lastHeal < 20000 || now - lastChange < 20000) return false;   // booting / just changed / just tried
        if (!wanted(c) || !PerfModes.canWrite(c) || bound(c)) return false;
        lastHeal = now;
        try {
            if (!setListed(c, false)) return false;
            try { Thread.sleep(700); } catch (InterruptedException ignored) {}
            setListed(c, true);
            stats(c).edit().putLong("healed_at", System.currentTimeMillis()).putInt("healed_n", stats(c).getInt("healed_n", 0) + 1).apply();
            Log.i("GameSpace", "watcher was not running: restarted");
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    static boolean setListed(Context c, boolean add) {
        try {
            String cur = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            String id = me(c).flattenToString();
            Set<String> s = new java.util.LinkedHashSet<>();
            if (cur != null && !cur.isEmpty()) for (String x : cur.split(":")) if (!x.isEmpty()) s.add(x);
            s.remove(me(c).flattenToShortString());
            s.remove(id);
            if (add) s.add(id);
            Settings.Secure.putString(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, String.join(":", s));
            if (add) Settings.Secure.putString(c.getContentResolver(), Settings.Secure.ACCESSIBILITY_ENABLED, "1");
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    // wanted but not running (and nothing is starting it right now)
    static boolean dead(Context c) {
        long now = android.os.SystemClock.elapsedRealtime();
        return wanted(c) && PerfModes.canWrite(c) && now - lastChange > 20000 && !bound(c);
    }

    // from places that may not wait (the provider the system asks, the tile): look and heal in the background
    static long lastAsync;

    static void syncAsync(Context c) {
        long now = android.os.SystemClock.elapsedRealtime();
        if (now - lastAsync < 5000) return;
        lastAsync = now;
        final Context a = c.getApplicationContext();
        new Thread(() -> { try { sync(a); heal(a); } catch (Exception ignored) {} }).start();
    }

    // on when a game has a rate, off otherwise (the rate the user had comes back)
    static String sync(Context c) {
        boolean want = wanted(c);
        try {
            String cur = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            String id = me(c).flattenToString();
            Set<String> s = new java.util.LinkedHashSet<>();
            if (cur != null && !cur.isEmpty()) for (String x : cur.split(":")) if (!x.isEmpty()) s.add(x);
            boolean has = s.contains(id) || s.contains(me(c).flattenToShortString());
            if (want) WatchJob.schedule(c); else WatchJob.cancel(c);
            if (want == has) {
                // listed, but is it running? (checked off the UI thread; heal() is rate-limited)
                if (want && dead(c)) { final Context a = c.getApplicationContext(); new Thread(() -> heal(a)).start(); }
                return null;
            }
            lastChange = android.os.SystemClock.elapsedRealtime();
            s.remove(me(c).flattenToShortString());
            if (want) s.add(id); else s.remove(id);
            Settings.Secure.putString(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, String.join(":", s));
            if (want) Settings.Secure.putString(c.getContentResolver(), Settings.Secure.ACCESSIBILITY_ENABLED, "1");
            if (!want) { Screen.restore(c); TouchRate.bars(c, false); TouchRate.scene(c, false); Boost.apply(c, 0); Bypass.set(c, false); }
            return null;
        } catch (SecurityException e) {
            return "grant the permission first (the card above)";
        } catch (Exception e) {
            return e.getMessage();
        }
    }

    @Override
    protected void onServiceConnected() {
        running = true;
        stats(this).edit().putLong("connected_at", System.currentTimeMillis()).apply();
        // a watcher that was killed left its game settings on (nothing ran the "leaving the game" part): start clean;
        // they come back with the next window event of a game
        new Thread(() -> { Screen.restore(this); TouchRate.bars(this, false); TouchRate.scene(this, false); Boost.apply(this, 0); }).start();
        android.content.IntentFilter pf = new android.content.IntentFilter(android.content.Intent.ACTION_POWER_DISCONNECTED);
        pf.addAction(android.content.Intent.ACTION_BATTERY_LOW);
        registerReceiver(power, pf);
        ignore.add(getPackageName());
        ignore.add("com.android.systemui");
        ignore.add("android");
        try {
            String ime = Settings.Secure.getString(getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD);
            if (ime != null) ignore.add(ime.split("/")[0]);
            for (android.view.inputmethod.InputMethodInfo i : ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).getEnabledInputMethodList())
                ignore.add(i.getPackageName());
        } catch (Exception ignored) {}
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent e) {
        if (e.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || e.getPackageName() == null) return;
        String pkg = e.getPackageName().toString();
        if (ignore.contains(pkg)) return;   // the shade, the keyboard, our own window: not a change of app
        boolean picked = Games.picked(this).contains(pkg);
        // Nubia's game scene for a game with its own touch rate: the ROM then puts the game's touch params on the driver
        boolean sc = picked && TouchRate.active(this, pkg);
        boolean bl = picked && TouchRate.barsLocked(this, pkg);
        if (sc != scene || bl != bars) {
            scene = sc; bars = bl;
            new Thread(() -> { TouchRate.bars(this, bl); TouchRate.scene(this, sc); }).start();
        }
        boolean by = picked && Bypass.forGame(this, pkg);
        if (by != bypass) {
            bypass = by;
            new Thread(() -> {
                if (!by) Bypass.set(this, false);
                else if (Bypass.blocked(this) == null) Bypass.set(this, true);
            }).start();
        }
        int bo = picked ? Boost.get(this, pkg) : 0;
        if (bo != boost) { boost = bo; new Thread(() -> Boost.apply(this, bo)).start(); }
        int hz = picked ? Tweaks.hz(this, pkg) : 0;
        String want = hz > 0 ? pkg : null;
        if (want == null ? applied == null : want.equals(applied)) return;
        applied = want;
        new Thread(() -> { if (hz > 0) Screen.set(this, hz); else Screen.restore(this); }).start();
    }

    @Override public void onInterrupt() {}

    @Override
    public void onDestroy() {
        running = false;
        try { unregisterReceiver(power); } catch (Exception ignored) {}
        new Thread(() -> { Screen.restore(this); TouchRate.bars(this, false); TouchRate.scene(this, false); Boost.apply(this, 0); Bypass.set(this, false); }).start();
        super.onDestroy();
    }

    // the screen rate: Nubia's refresh_rate_mode (index in all_refresh_rate: "auto,60,90,120,144"), stock Android's
    // peak / min rate on other ROMs; the user's values are kept and written back
    static final class Screen {
        static SharedPreferences saved(Context c) { return c.getSharedPreferences("watch", Context.MODE_PRIVATE | Context.MODE_MULTI_PROCESS); }

        static int nubiaIndex(Context c, int hz) {
            String all = Settings.System.getString(c.getContentResolver(), "all_refresh_rate");
            if (all == null) return -1;
            String[] p = all.split(",");
            for (int i = 0; i < p.length; i++) if (p[i].trim().equals(String.valueOf(hz))) return i;
            return -1;
        }

        static synchronized void set(Context c, int hz) {
            SharedPreferences s = saved(c);
            if (!s.getBoolean("held", false))
                s.edit().putBoolean("held", true)
                        .putString("mode", Settings.System.getString(c.getContentResolver(), "refresh_rate_mode"))
                        .putString("peak", Settings.System.getString(c.getContentResolver(), "peak_refresh_rate"))
                        .putString("min", Settings.System.getString(c.getContentResolver(), "min_refresh_rate")).commit();
            int idx = nubiaIndex(c, hz);
            if (idx >= 0) put(c, "refresh_rate_mode", String.valueOf(idx));
            else { put(c, "peak_refresh_rate", hz + ".0"); put(c, "min_refresh_rate", hz + ".0"); }
        }

        static synchronized void restore(Context c) {
            SharedPreferences s = saved(c);
            if (!s.getBoolean("held", false)) return;
            if (s.contains("mode")) put(c, "refresh_rate_mode", s.getString("mode", null));
            put(c, "peak_refresh_rate", s.getString("peak", null));
            put(c, "min_refresh_rate", s.getString("min", null));
            s.edit().putBoolean("held", false).commit();
        }

        // straight through the settings API when the ROM lets this app (it holds WRITE_SECURE_SETTINGS), else the
        // shell through Shizuku
        static void put(Context c, String key, String v) {
            try {
                String now = Settings.System.getString(c.getContentResolver(), key);
                if (v == null ? now == null : v.equals(now)) return;
                Settings.System.putString(c.getContentResolver(), key, v);
                return;
            } catch (Exception e) {
                Log.i("GameSpace", "settings " + key + " via shell: " + e.getMessage());
            }
            Grant.sh(v == null ? "settings delete system " + key : "settings put system " + key + " " + v);
        }
    }
}
