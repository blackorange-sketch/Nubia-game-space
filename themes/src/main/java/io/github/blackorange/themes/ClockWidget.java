package io.github.blackorange.themes;

import io.github.blackorange.themekit.Maml;
import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Bundle;
import android.provider.AlarmClock;
import android.view.View;
import android.widget.RemoteViews;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

// The clock of a theme on the home screen, drawn by its script once a minute. The alarm for that does not wake a sleeping phone:
// it comes when the screen is on again
public final class ClockWidget extends AppWidgetProvider {
    static File folder(Context c) { return new File(c.getFilesDir(), "widget"); }
    private static final String TICK = "io.github.blackorange.themes.TICK";

    static void again(Context c) { c.sendBroadcast(new Intent(TICK).setClass(c, ClockWidget.class)); }

    @Override public void onReceive(Context c, Intent i) {
        String a = i.getAction();
        if (TICK.equals(a) || Intent.ACTION_TIME_CHANGED.equals(a) || Intent.ACTION_TIMEZONE_CHANGED.equals(a) || Intent.ACTION_BOOT_COMPLETED.equals(a) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(a)) all(c); else super.onReceive(c, i);
    }

    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) { all(c); }
    @Override public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle o) { all(c); }
    @Override public void onDisabled(Context c) { ((AlarmManager) c.getSystemService(Context.ALARM_SERVICE)).cancel(tick(c)); }

    private static PendingIntent tick(Context c) { return PendingIntent.getBroadcast(c, 0, new Intent(TICK).setClass(c, ClockWidget.class), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT); }

    private void all(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] ids = m.getAppWidgetIds(new ComponentName(c, ClockWidget.class));
        if (ids.length == 0) return;
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        long next = (System.currentTimeMillis() / 60000 + 1) * 60000;
        try { am.setExact(AlarmManager.RTC, next, tick(c)); } catch (SecurityException e) { am.set(AlarmManager.RTC, next, tick(c)); }
        Weather.renew(c.getApplicationContext(), () -> again(c.getApplicationContext()));
        PendingResult r = goAsync();
        new Thread(() -> { try { for (int id : ids) one(c, m, id); } catch (Throwable ignored) {} finally { r.finish(); } }).start();
    }

    private static void one(Context c, AppWidgetManager m, int id) {
        float d = c.getResources().getDisplayMetrics().density;
        Bundle o = m.getAppWidgetOptions(id);
        int w = Math.round(o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 340) * d), h = Math.round(o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 170) * d);
        w = Math.max(200, Math.min(1440, w)); h = Math.max(100, Math.min(1000, h));
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget);
        List<float[]> l = new ArrayList<>();
        Bitmap b = shot(c, folder(c), w, h, l);
        if (b != null) v.setImageViewBitmap(R.id.clock, b);
        v.setOnClickPendingIntent(R.id.clock, PendingIntent.getActivity(c, 1, new Intent(AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE));
        for (int i = 0; i < ZONES.length; i++) {
            v.setViewVisibility(ZONES[i], i < l.size() ? View.VISIBLE : View.GONE);
            if (i >= l.size() || android.os.Build.VERSION.SDK_INT < 31) { v.setViewVisibility(ZONES[i], View.GONE); continue; }
            float[] r = l.get(i);
            float more = r[4] == Maml.CLOCK ? 0 : 8 * d;
            int px = android.util.TypedValue.COMPLEX_UNIT_PX;
            v.setViewLayoutMargin(ZONES[i], RemoteViews.MARGIN_LEFT, Math.max(0, r[0] - more), px);
            v.setViewLayoutMargin(ZONES[i], RemoteViews.MARGIN_TOP, Math.max(0, r[1] - more), px);
            v.setViewLayoutWidth(ZONES[i], r[2] - r[0] + 2 * more, px);
            v.setViewLayoutHeight(ZONES[i], r[3] - r[1] + 2 * more, px);
            boolean sky = r[4] == Maml.WEATHER;
            Intent to = r[4] == Maml.CLOCK ? new Intent(AlarmClock.ACTION_SHOW_ALARMS) : Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, sky ? "android.intent.category.APP_WEATHER" : Intent.CATEGORY_APP_CALENDAR);
            to.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            v.setOnClickPendingIntent(ZONES[i], PendingIntent.getActivity(c, 1 + (int) r[4], to, PendingIntent.FLAG_IMMUTABLE));
        }
        m.updateAppWidget(id, v);
    }
    private static final int[] ZONES = {R.id.zone0, R.id.zone1, R.id.zone2, R.id.zone3, R.id.zone4, R.id.zone5, R.id.zone6, R.id.zone7}; // date and weather, over the picture

    // null: the script cannot be read or shows no time
    static Bitmap shot(Context c, File dir, int w, int h) { return shot(c, dir, w, h, null); }
    static Bitmap shot(Context c, File dir, int w, int h, List<float[]> zones) {
        try {
            Maml s = new Maml(dir, Locale.getDefault());
            s.still = true;
            s.hours24 = android.text.format.DateFormat.is24HourFormat(c);
            s.size(w, h);
            android.util.DisplayMetrics q = c.getResources().getDisplayMetrics();
            s.whole = Math.max(q.widthPixels, q.heightPixels) / s.k;
            s.weather(Weather.rows(c));
            s.settle(6000, System.currentTimeMillis());
            if (!s.told) return null;
            Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            s.draw(new Canvas(b));
            if (zones != null) zones.addAll(s.areas());
            return b;
        } catch (Exception | OutOfMemoryError e) { return null; }
    }
}
