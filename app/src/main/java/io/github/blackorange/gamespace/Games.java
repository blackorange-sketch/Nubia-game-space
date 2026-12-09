package io.github.blackorange.gamespace;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

// The games picked in the app, kept in preferences; the provider hands them to the system.
final class Games {
    static final String AUTHORITY = "cn.nubia.gamelauncher.db.AppAddProvider";
    static final Uri ROOT = Uri.parse("content://" + AUTHORITY);
    static final Uri APPADD = Uri.parse("content://" + AUTHORITY + "/appadd");
    // picked on first start when installed
    static final String[] DEFAULTS = {"org.ra3native", "org.ra3native.steam"};

    private Games() {}

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("games", Context.MODE_PRIVATE | Context.MODE_MULTI_PROCESS); }

    static Set<String> picked(Context c) {
        SharedPreferences p = prefs(c);
        if (!p.contains("picked")) {
            Set<String> d = new TreeSet<>();
            for (String pkg : DEFAULTS) if (installed(c, pkg)) d.add(pkg);
            p.edit().putStringSet("picked", d).apply();
            return d;
        }
        return new TreeSet<>(p.getStringSet("picked", new HashSet<String>()));
    }

    static void set(Context c, String pkg, boolean on) {
        Set<String> s = picked(c);
        if (on) s.add(pkg); else s.remove(pkg);
        prefs(c).edit().putStringSet("picked", s).apply();
        notifySystem(c);
    }

    static boolean installed(Context c, String pkg) {
        try { c.getPackageManager().getPackageInfo(pkg, 0); return true; } catch (PackageManager.NameNotFoundException e) { return false; }
    }

    // "package,LaunchActivity", the form Nubia's list uses (the system compares the part before the comma)
    static String component(Context c, String pkg) {
        Intent i = c.getPackageManager().getLaunchIntentForPackage(pkg);
        ComponentName cn = i != null ? i.getComponent() : null;
        return pkg + "," + (cn != null ? cn.getClassName() : "");
    }

    static List<String> components(Context c) {
        List<String> l = new ArrayList<>();
        for (String pkg : picked(c)) if (installed(c, pkg)) l.add(component(c, pkg));
        // the touch test: this app counts as a game while it runs, so the ROM puts its touch rate on the driver
        if (prefs(c).getBoolean("self_test", false)) l.add(component(c, c.getPackageName()));
        return l;
    }

    static void selfTest(Context c, boolean on) {
        prefs(c).edit().putBoolean("self_test", on).commit();
        notifySystem(c);
    }

    // the system's services watch the list's address: a change makes them read it again
    static void notifySystem(Context c) {
        try {
            c.getContentResolver().notifyChange(APPADD, null);
            c.getContentResolver().notifyChange(ROOT, null);
        } catch (Exception ignored) {}
    }

    // launchable apps (label, package), for the picker
    static List<ResolveInfo> launchable(Context c) {
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        return c.getPackageManager().queryIntentActivities(i, 0);
    }
}
