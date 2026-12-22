package io.github.blackorange.themes;

import android.content.pm.PackageManager;

import java.io.InputStream;
import java.lang.reflect.Method;

import rikka.shizuku.Shizuku;

// shell commands through Shizuku, when it is there
final class Shell {
    private Shell() {}

    static boolean running() { try { return Shizuku.pingBinder(); } catch (Throwable t) { return false; } }

    static boolean ready() {
        try { return running() && !Shizuku.isPreV11() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED; } catch (Throwable t) { return false; }
    }

    static String run(String cmd) {
        try {
            Method m = Shizuku.class.getDeclaredMethod("newProcess", String[].class, String[].class, String.class);
            m.setAccessible(true);
            Process p = (Process) m.invoke(null, new String[]{"sh", "-c", "(" + cmd + "\n) 2>&1"}, null, null);
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            try (InputStream is = p.getInputStream()) { byte[] buf = new byte[8192]; int n; while ((n = is.read(buf)) > 0) out.write(buf, 0, n); }
            p.waitFor();
            return out.toString("UTF-8").trim();
        } catch (Throwable t) {
            Throwable r = t.getCause() != null ? t.getCause() : t;
            return r.getClass().getSimpleName() + ": " + r.getMessage();
        }
    }
}
