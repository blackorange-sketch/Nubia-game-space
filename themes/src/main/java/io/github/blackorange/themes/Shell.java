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

    // Our live wallpaper without the system's window, which only a privileged app or the shell may do. "" when the system took it.
    // The call has this number in Android 13; elsewhere the window is shown instead
    static String wallpaper(android.content.ComponentName c) {
        if (android.os.Build.VERSION.SDK_INT != 33) return "not Android 13";
        android.os.Parcel in = android.os.Parcel.obtain(), out = android.os.Parcel.obtain();
        try {
            android.os.IBinder b = new rikka.shizuku.ShizukuBinderWrapper(rikka.shizuku.SystemServiceHelper.getSystemService("wallpaper"));
            in.writeInterfaceToken("android.app.IWallpaperManager");
            in.writeInt(1);
            c.writeToParcel(in, 0);
            in.writeString("com.android.shell");
            in.writeInt(android.os.Process.myUid() / 100000);
            b.transact(android.os.IBinder.FIRST_CALL_TRANSACTION + 1, in, out, 0); // setWallpaperComponentChecked
            out.readException();
            return "";
        } catch (Throwable t) { return t.getClass().getSimpleName() + ": " + t.getMessage(); } finally { in.recycle(); out.recycle(); }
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
