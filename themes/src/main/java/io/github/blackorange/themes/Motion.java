package io.github.blackorange.themes;

import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.PowerManager;

import java.io.File;

// What both live wallpapers share: their files and the moments of the phone's life. The scenes are the always-on display (black),
// the lock screen and the home screen; the wallpaper moves from one to the next. The system shows a wallpaper of an ordinary app on
// the always-on display to nobody, so that scene is only the black start of the way
final class Motion {
    static final int AOD = 0, LOCK = 1, HOME = 2;

    interface Scenes { void scene(int s); void sleeping(); void reload(); }

    static File dir(Context c) { return new File(c.getFilesDir(), "motion"); }
    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("motion", Context.MODE_PRIVATE); }
    static void changed(Context c) { prefs(c).edit().putLong("ver", System.currentTimeMillis()).apply(); }

    private final Context c;
    private final Scenes to;
    private int now = -1, unlocked;
    private long woken;
    private final android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());
    // "The user is present" comes when the lock screen has already gone. The keyguard stops being reported as locked at the very start
    // of its way out, so it is asked every 20 ms, only while the lock screen is lit
    private final Runnable guard = new Runnable() {
        @Override public void run() {
            if (now != LOCK) return;
            int r = real();
            // right after waking the keyguard may not be reported for a moment; and one odd answer is not enough
            unlocked = r == HOME ? unlocked + 1 : 0;
            if (unlocked >= 2 && android.os.SystemClock.uptimeMillis() - woken > 250) { go(HOME); return; }
            if (r != AOD) main.postDelayed(this, 20);
        }
    };
    private final BroadcastReceiver life = new BroadcastReceiver() {
        @Override public void onReceive(Context x, Intent i) {
            String a = i.getAction();
            if (Intent.ACTION_SCREEN_OFF.equals(a)) { now = AOD; main.removeCallbacks(guard); to.scene(AOD); }
            else if (Intent.ACTION_USER_PRESENT.equals(a)) go(HOME);
            else woke();
        }
    };
    private final SharedPreferences.OnSharedPreferenceChangeListener files = (p, k) -> { if ("ver".equals(k)) onFiles(); }; // held here: the system keeps only a weak reference

    Motion(Context c, Scenes to) {
        this.c = c;
        this.to = to;
        IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_SCREEN_ON);
        f.addAction(Intent.ACTION_USER_PRESENT);
        if (Build.VERSION.SDK_INT >= 33) c.registerReceiver(life, f, Context.RECEIVER_NOT_EXPORTED); else c.registerReceiver(life, f);
        prefs(c).registerOnSharedPreferenceChangeListener(files);
    }

    private void onFiles() { to.reload(); }

    void stop() {
        main.removeCallbacks(guard);
        try { c.unregisterReceiver(life); } catch (IllegalArgumentException ignored) {}
        prefs(c).unregisterOnSharedPreferenceChangeListener(files);
    }

    // the scene the phone is in at this moment
    int real() {
        if (!((PowerManager) c.getSystemService(Context.POWER_SERVICE)).isInteractive()) return AOD;
        return ((KeyguardManager) c.getSystemService(Context.KEYGUARD_SERVICE)).isKeyguardLocked() ? LOCK : HOME;
    }

    // the screen is on, or the wallpaper has become visible, whichever is noticed first
    void woke() { int r = real(); if (r != AOD) go(now == AOD ? LOCK : r); }

    // SystemUI tells live wallpapers about both at once, before the broadcasts
    void command(String a) {
        if ("android.wallpaper.wakingup".equals(a)) { if (now == AOD || now == -1) go(LOCK); } // the guard goes on home at once if nothing is locked
        else if ("android.wallpaper.goingtosleep".equals(a)) { now = AOD; main.removeCallbacks(guard); to.sleeping(); }
    }

    private void go(int s) {
        if (s == now) { if (s == LOCK) watch(); return; }
        if (s == LOCK && now == HOME) return; // the keyguard is reported locked for a moment after unlocking
        now = s;
        to.scene(s);
        if (s == LOCK) watch();
    }

    private void watch() { unlocked = 0; woken = android.os.SystemClock.uptimeMillis(); main.removeCallbacks(guard); main.postDelayed(guard, 20); }
}
