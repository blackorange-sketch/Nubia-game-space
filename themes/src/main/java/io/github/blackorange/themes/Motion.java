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

    interface Scenes { void scene(int s); void reload(); }

    static File dir(Context c) { return new File(c.getFilesDir(), "motion"); }
    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("motion", Context.MODE_PRIVATE); }
    static void changed(Context c) { prefs(c).edit().putLong("ver", System.currentTimeMillis()).apply(); }

    private final Context c;
    private final Scenes to;
    private int now = -1;
    private final BroadcastReceiver life = new BroadcastReceiver() {
        @Override public void onReceive(Context x, Intent i) {
            String a = i.getAction();
            if (Intent.ACTION_SCREEN_OFF.equals(a)) go(AOD);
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
        try { c.unregisterReceiver(life); } catch (IllegalArgumentException ignored) {}
        prefs(c).unregisterOnSharedPreferenceChangeListener(files);
    }

    // the scene the phone is in at this moment
    int real() {
        if (!((PowerManager) c.getSystemService(Context.POWER_SERVICE)).isInteractive()) return AOD;
        return ((KeyguardManager) c.getSystemService(Context.KEYGUARD_SERVICE)).isKeyguardLocked() ? LOCK : HOME;
    }

    // the screen is on, or the wallpaper has become visible, whichever is noticed first
    void woke() { int r = real(); if (r != AOD) go(r); }

    private void go(int s) {
        if (s == now || s == LOCK && now == HOME) return; // the keyguard is reported locked for a moment after unlocking
        now = s;
        to.scene(s);
    }
}
