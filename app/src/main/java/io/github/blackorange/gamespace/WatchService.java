package io.github.blackorange.gamespace;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;

// Watches which app is in front (usage stats, every two seconds) and while a game with its own refresh rate is there
// switches the screen to it; the previous values come back when the game leaves. Runs only while some game has a rate.
public class WatchService extends Service {
    static final String CH = "watch";
    static volatile boolean running;
    final Handler h = new Handler(Looper.getMainLooper());
    String front, applied;

    static void sync(Context c) {
        Intent i = new Intent(c, WatchService.class);
        if (Tweaks.anyHz(c) && usageAllowed(c)) { if (!running) c.startForegroundService(i); }
        else if (running) c.stopService(i);
    }

    static boolean usageAllowed(Context c) {
        android.app.AppOpsManager ao = (android.app.AppOpsManager) c.getSystemService(APP_OPS_SERVICE);
        return ao.unsafeCheckOpNoThrow(android.app.AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), c.getPackageName()) == android.app.AppOpsManager.MODE_ALLOWED;
    }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override
    public int onStartCommand(Intent intent, int flags, int id) {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        nm.createNotificationChannel(new NotificationChannel(CH, "Refresh rate per game", NotificationManager.IMPORTANCE_MIN));
        PendingIntent open = PendingIntent.getActivity(this, 3, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(this, CH).setSmallIcon(R.drawable.ic_stat)
                .setContentTitle("Refresh rate per game is on").setContentIntent(open).setOngoing(true).build();
        if (Build.VERSION.SDK_INT >= 34) startForeground(2, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else startForeground(2, n);
        if (!running) { running = true; h.post(tick); }
        return START_STICKY;
    }

    final Runnable tick = new Runnable() {
        public void run() {
            new Thread(WatchService.this::check).start();
            h.postDelayed(this, 2000);
        }
    };

    void check() {
        UsageStatsManager um = (UsageStatsManager) getSystemService(USAGE_STATS_SERVICE);
        long now = System.currentTimeMillis();
        UsageEvents ev = um.queryEvents(now - 15000, now);
        UsageEvents.Event e = new UsageEvents.Event();
        String last = null;
        while (ev.hasNextEvent()) { ev.getNextEvent(e); if (e.getEventType() == UsageEvents.Event.ACTIVITY_RESUMED) last = e.getPackageName(); }
        if (last != null) front = last;
        if (front == null) return;
        int hz = Games.picked(this).contains(front) ? Tweaks.hz(this, front) : 0;
        String want = hz > 0 ? front : null;
        if (want == null ? applied == null : want.equals(applied)) return;
        if (want != null) setRate(hz); else restore();
        applied = want;
    }

    SharedPreferences saved() { return getSharedPreferences("watch", MODE_PRIVATE); }

    // Nubia keeps the screen rate in its own setting: refresh_rate_mode = the index in all_refresh_rate
    // ("auto,60,90,120,144": 0 auto, 1 = 60 Hz, ...); stock Android's peak/min rate is set too, for other ROMs
    static int nubiaIndex(Context c, int hz) {
        String all = Settings.System.getString(c.getContentResolver(), "all_refresh_rate");
        if (all == null) return -1;
        String[] p = all.split(",");
        for (int i = 0; i < p.length; i++) if (p[i].trim().equals(String.valueOf(hz))) return i;
        return -1;
    }

    void setRate(int hz) {
        SharedPreferences s = saved();
        if (!s.getBoolean("held", false))
            s.edit().putBoolean("held", true)
                    .putString("mode", Settings.System.getString(getContentResolver(), "refresh_rate_mode"))
                    .putString("peak", Settings.System.getString(getContentResolver(), "peak_refresh_rate"))
                    .putString("min", Settings.System.getString(getContentResolver(), "min_refresh_rate")).apply();
        int idx = nubiaIndex(this, hz);
        String out = idx >= 0 ? put("refresh_rate_mode", String.valueOf(idx)) : put("peak_refresh_rate", hz + ".0") + put("min_refresh_rate", hz + ".0");
        Log.i("GameSpace", "screen " + hz + " Hz (index " + idx + ") " + out);
    }

    void restore() {
        SharedPreferences s = saved();
        if (!s.getBoolean("held", false)) return;
        put("refresh_rate_mode", s.getString("mode", null));
        put("peak_refresh_rate", s.getString("peak", null));
        put("min_refresh_rate", s.getString("min", null));
        s.edit().putBoolean("held", false).apply();
    }

    // the shell (Shizuku) writes any system setting; apps may not write ROM-private keys
    String put(String key, String v) {
        return Grant.sh(v == null ? "settings delete system " + key : "settings put system " + key + " " + v);
    }

    @Override
    public void onDestroy() {
        running = false;
        h.removeCallbacks(tick);
        new Thread(this::restore).start();
        super.onDestroy();
    }
}
