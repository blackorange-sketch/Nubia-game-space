package io.github.blackorange.gamespace;

import android.content.Context;
import android.content.pm.PackageManager;

import java.io.InputStream;
import java.lang.reflect.Method;

import rikka.shizuku.Shizuku;

// The one permission the performance modes need (WRITE_SECURE_SETTINGS) can only be granted by the shell: with Shizuku
// running the app asks for it itself, otherwise through adb.
final class Grant {
    static final int REQ = 7;

    private Grant() {}

    static String adbCommand(Context c) { return "adb shell pm grant " + c.getPackageName() + " android.permission.WRITE_SECURE_SETTINGS"; }

    static boolean shizukuInstalled(Context c) {
        try { c.getPackageManager().getPackageInfo("moe.shizuku.privileged.api", 0); return true; } catch (PackageManager.NameNotFoundException e) { return false; }
    }

    static boolean shizukuRunning() {
        try { return Shizuku.pingBinder(); } catch (Throwable t) { return false; }
    }

    static boolean shizukuAllowed() {
        try { return !Shizuku.isPreV11() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED; } catch (Throwable t) { return false; }
    }

    // runs a shell command as the shell user through Shizuku; returns stdout+stderr ("" when silent), or why it failed
    static String sh(String cmd) {
        try {
            if (!shizukuRunning()) return "Shizuku is not running";
            if (!shizukuAllowed()) return "Shizuku permission not granted";
            Method m = Shizuku.class.getDeclaredMethod("newProcess", String[].class, String[].class, String.class);
            m.setAccessible(true);
            Process p = (Process) m.invoke(null, new String[]{"sh", "-c", cmd + " 2>&1"}, null, null);
            StringBuilder out = new StringBuilder();
            try (InputStream is = p.getInputStream()) { byte[] buf = new byte[1024]; int n; while ((n = is.read(buf)) > 0) out.append(new String(buf, 0, n)); }
            p.waitFor();
            return out.toString().trim();
        } catch (Throwable t) {
            Throwable r = t.getCause() != null ? t.getCause() : t;
            return r.getClass().getSimpleName() + ": " + r.getMessage();
        }
    }

    // usage access (to see which app is in front), granted by the shell
    static String grantUsage(Context c) { return sh("appops set " + c.getPackageName() + " GET_USAGE_STATS allow"); }

    // runs "pm grant" as the shell user through Shizuku; null: done, otherwise what went wrong
    static String grantWithShizuku(Context c) {
        try {
            // (Shizuku 13 keeps newProcess private; it still works and needs no service of our own)
            Method m = Shizuku.class.getDeclaredMethod("newProcess", String[].class, String[].class, String.class);
            m.setAccessible(true);
            Process p = (Process) m.invoke(null, new String[]{"pm", "grant", c.getPackageName(), "android.permission.WRITE_SECURE_SETTINGS"}, null, null);
            StringBuilder err = new StringBuilder();
            try (InputStream es = p.getErrorStream()) { byte[] buf = new byte[512]; int n; while ((n = es.read(buf)) > 0) err.append(new String(buf, 0, n)); }
            int code = p.waitFor();
            if (code != 0) return "pm grant: exit " + code + " " + err.toString().trim();
            return PerfModes.canWrite(c) ? null : "the permission did not stick";
        } catch (Throwable t) {
            Throwable r = t.getCause() != null ? t.getCause() : t;
            return r.getClass().getSimpleName() + ": " + r.getMessage();
        }
    }
}
