package io.github.blackorange.gamespace;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import rikka.shizuku.Shizuku;

// What the phone is doing, from sysfs (GPU: Adreno kgsl; CPU clocks; thermal zones; memory). Android keeps /proc/stat
// and some thermal zones from apps: with Shizuku running a shell loop reads them (one process, a line a second).
final class Stats {
    static final String KGSL = "/sys/class/kgsl/kgsl-3d0/";

    // latest values (-1: unknown)
    int gpuBusy = -1, gpuMhz = -1, gpuCapMhz = -1, gpuTopMhz = -1, gpuLevel = -1;
    String gpuWhy = "";   // what sets the limit when it is below the profile's: "T" thermal, "G" the governor's max
    int cpuLoad = -1, cpuMhz = -1, cpuTopMhz = -1, cpuCapMhz = -1;
    float cpuC = -1, gpuC = -1, batC = -1, watts = -1;
    boolean charging;
    int batPct = -1;
    long ramUsed = -1, ramTotal = -1;

    private final Context ctx;
    private final List<Long> gpuTable = new ArrayList<>();
    private final int ncpu = Runtime.getRuntime().availableProcessors();
    private String[] zoneTypes;              // thermal zone types (direct read or from the shell)
    private volatile float[] shellTemps;     // from the shell loop
    private volatile int shellLoad = -1;
    // the app in front's own frames a second: SurfaceFlinger's present times for its layer (dumpsys --latency, shell)
    volatile float fps = -1;
    private Process shell;
    private long lastIdle = -1, lastTotal = -1;

    Stats(Context c) {
        ctx = c.getApplicationContext();
        String f = readLine(KGSL + "devfreq/available_frequencies");
        if (f != null) for (String s : f.trim().split("\\s+")) try { gpuTable.add(Long.parseLong(s)); } catch (NumberFormatException ignored) {}
        Collections.sort(gpuTable, Collections.reverseOrder());
        if (!gpuTable.isEmpty()) gpuTopMhz = (int) (gpuTable.get(0) / 1000000);
        for (int i = 0; i < ncpu; i++) cpuTopMhz = Math.max(cpuTopMhz, (int) (readLong("/sys/devices/system/cpu/cpu" + i + "/cpufreq/cpuinfo_max_freq") / 1000));
        List<String> types = new ArrayList<>();
        for (int i = 0; ; i++) {
            File z = new File("/sys/class/thermal/thermal_zone" + i);
            if (!z.exists()) break;
            String t = readLine(z + "/type");
            types.add(t == null ? "" : t.trim());
        }
        zoneTypes = types.toArray(new String[0]);
    }

    void update() {
        // GPU
        gpuBusy = (int) readLong(KGSL + "gpu_busy_percentage");
        long cur = readLong(KGSL + "devfreq/cur_freq");
        if (cur <= 0) cur = readLong(KGSL + "gpuclk");
        gpuMhz = cur > 0 ? (int) (cur / 1000000) : -1;
        gpuLevel = (int) readLong(KGSL + "max_pwrlevel");
        gpuCapMhz = gpuLevel >= 0 && gpuLevel < gpuTable.size() ? (int) (gpuTable.get(gpuLevel) / 1000000) : -1;
        // two more ceilings besides the profile's level: the thermal level and the governor's max_freq
        gpuWhy = "";
        long th = readLong(KGSL + "thermal_pwrlevel");
        if (th > 0 && th < gpuTable.size()) {
            int t = (int) (gpuTable.get((int) th) / 1000000);
            if (gpuCapMhz < 0 || t < gpuCapMhz) { gpuCapMhz = t; gpuWhy = "T"; }
        }
        long gm = readLong(KGSL + "devfreq/max_freq");
        if (gm > 0) {
            int g = (int) (gm / 1000000);
            if (gpuCapMhz < 0 || g < gpuCapMhz) { gpuCapMhz = g; gpuWhy = "G"; }
        }
        // CPU: the fastest core's clock now; the load from /proc/stat (directly, or the shell loop)
        int mx = -1;
        for (int i = 0; i < ncpu; i++) mx = Math.max(mx, (int) (readLong("/sys/devices/system/cpu/cpu" + i + "/cpufreq/scaling_cur_freq") / 1000));
        cpuMhz = mx;
        int cap = -1;
        for (int i = 0; i < ncpu; i++) cap = Math.max(cap, (int) (readLong("/sys/devices/system/cpu/cpu" + i + "/cpufreq/scaling_max_freq") / 1000));
        cpuCapMhz = cap;
        String stat = readLine("/proc/stat");
        if (stat != null) cpuLoad = loadFrom(stat); else cpuLoad = shellLoad;
        // temperatures: hottest CPU zone, hottest GPU zone (or kgsl's own), battery
        float[] temps = new float[zoneTypes.length];
        boolean direct = false;
        for (int i = 0; i < zoneTypes.length; i++) {
            long t = readLong("/sys/class/thermal/thermal_zone" + i + "/temp");
            temps[i] = t;
            if (t != -1) direct = true;
        }
        if (!direct && shellTemps != null && shellTemps.length == zoneTypes.length) temps = shellTemps;
        float c = -1, g = -1;
        for (int i = 0; i < zoneTypes.length; i++) {
            String ty = zoneTypes[i].toLowerCase();
            float v = norm(temps[i]);
            if (v <= 0 || v > 150) continue;
            if (ty.startsWith("cpu") || ty.contains("cpuss") || ty.startsWith("apc")) c = Math.max(c, v);
            else if (ty.startsWith("gpu") || ty.contains("gpuss")) g = Math.max(g, v);
        }
        if (g < 0) { long k = readLong(KGSL + "temp"); if (k > 0) g = norm(k); }
        cpuC = c; gpuC = g;
        Intent b = ctx.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        batC = b != null ? b.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -10) / 10f : -1;
        // power: current (microamps on most phones, milliamps on some) times voltage
        try {
            long ua = ((BatteryManager) ctx.getSystemService(Context.BATTERY_SERVICE)).getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
            int mv = b != null ? b.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1) : -1;
            charging = b != null && b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
            if (b != null) { int lv = b.getIntExtra(BatteryManager.EXTRA_LEVEL, -1), sc = b.getIntExtra(BatteryManager.EXTRA_SCALE, 100); batPct = lv >= 0 && sc > 0 ? lv * 100 / sc : -1; }
            if (ua != Long.MIN_VALUE && ua != 0 && mv > 0) {
                double a = Math.abs(ua) > 20000 ? Math.abs(ua) / 1e6 : Math.abs(ua) / 1e3;
                watts = (float) (a * mv / 1000.0);
            } else watts = -1;
        } catch (Exception e) { watts = -1; }
        // memory
        ActivityManager am = (ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(mi);
        ramTotal = mi.totalMem; ramUsed = mi.totalMem - mi.availMem;
    }

    boolean cpuLoadNeedsShizuku() { return cpuLoad < 0 && shell == null; }

    // degrees from millidegrees / tenths / degrees
    static float norm(float t) { return t > 1000 ? t / 1000f : t > 150 ? t / 10f : t; }

    private int loadFrom(String line) {
        String[] p = line.trim().split("\\s+");
        if (p.length < 5 || !p[0].equals("cpu")) return -1;
        long total = 0, idle = 0;
        for (int i = 1; i < p.length; i++) { long v = Long.parseLong(p[i]); total += v; if (i == 4 || i == 5) idle += v; }
        int r = -1;
        if (lastTotal >= 0 && total > lastTotal) r = (int) (100 * (1 - (double) (idle - lastIdle) / (total - lastTotal)));
        lastTotal = total; lastIdle = idle;
        return r;
    }

    // a shell loop through Shizuku for what apps may not read: /proc/stat each second, the thermal zones every two
    void startShell() {
        if (shell != null) return;
        try {
            if (!Shizuku.pingBinder() || Shizuku.checkSelfPermission() != android.content.pm.PackageManager.PERMISSION_GRANTED) return;
            Method m = Shizuku.class.getDeclaredMethod("newProcess", String[].class, String[].class, String.class);
            m.setAccessible(true);
            String script = "# thermal zone names once; then twice a second: CPU load and the game's frames, every 2 s the temperatures\n" 
                    + "echo Y $(cat /sys/class/thermal/thermal_zone*/type)\n" 
                    + "n=0; L=; P=\n" 
                    + "# frames a layer showed in the last second and its newest present time (ns)\n" 
                    + "fr() { dumpsys SurfaceFlinger --latency \"$1\" 2>/dev/null | awk 'NR>1 && $2>0 && $2<9e18 {t[k++]=$2} END {if (k<2) {print -1, 0; exit} x=t[k-1]; c=0; for (i=0;i<k;i++) if (t[i]>x-1e9) c++; printf \"%d %.0f\\n\", c, x}'; }\n" 
                    + "# the app in front and, of its layers, the one that shows the most frames (a game's SurfaceView, not its\n" 
                    + "# \"Background for ...\" layer; else the app's own window). The costly part: only every 5 s, or when the layer is gone\n" 
                    + "scan() {\n" 
                    + "  P=$(dumpsys activity activities 2>/dev/null | grep -m1 -E 'topResumedActivity|mResumedActivity' | sed -E 's/.* ([a-zA-Z0-9_.]+)\\/.*/\\1/')\n" 
                    + "  L=; best=0\n" 
                    + "  [ -z \"$P\" ] && return\n" 
                    + "  dumpsys SurfaceFlinger --list 2>/dev/null | grep -F \"$P\" | grep -v -E 'Background for|ActivityRecord|InputSink|Splash|Task=' > /data/local/tmp/gs_layers 2>/dev/null\n" 
                    + "  while IFS= read -r c; do\n" 
                    + "    set -- $(fr \"$c\"); [ \"${1:--1}\" -gt \"$best\" ] && { best=$1; L=$c; }\n" 
                    + "  done < /data/local/tmp/gs_layers\n" 
                    + "}\n" 
                    + "while true; do\n" 
                    + "  echo S $(head -1 /proc/stat)\n" 
                    + "  [ $((n % 10)) -eq 0 ] && scan\n" 
                    + "  if [ -n \"$L\" ]; then\n" 
                    + "    g=$(fr \"$L\"); [ \"${g%% *}\" = \"-1\" ] && { scan; [ -n \"$L\" ] && g=$(fr \"$L\"); }\n" 
                    + "    echo G ${g:--1 0} \"$P\"\n" 
                    + "  else echo G -1 0 \"$P\"; fi\n" 
                    + "  [ $((n % 4)) -eq 0 ] && echo T $(cat /sys/class/thermal/thermal_zone*/temp 2>/dev/null)\n" 
                    + "  n=$((n+1)); sleep 0.5\n" 
                    + "done\n";
            shell = (Process) m.invoke(null, new String[]{"sh", "-c", script}, null, null);
            final Process p = shell;
            Thread t = new Thread(() -> {
                try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                    String l;
                    while ((l = r.readLine()) != null) {
                        if (l.startsWith("S ")) shellLoad = loadFrom(l.substring(2));
                        else if (l.startsWith("G ")) frames(l);
                        else if (l.startsWith("Y ")) zoneTypes = l.substring(2).trim().split("\\s+");
                        else if (l.startsWith("T ")) {
                            String[] v = l.substring(2).trim().split("\\s+");
                            float[] f = new float[v.length];
                            for (int i = 0; i < v.length; i++) try { f[i] = Float.parseFloat(v[i]); } catch (NumberFormatException e) { f[i] = -1; }
                            shellTemps = f;
                        }
                    }
                } catch (Exception ignored) {}
            }, "stats-shell");
            t.setDaemon(true);
            t.start();
        } catch (Throwable t) { shell = null; }
    }

    volatile String fpsApp;     // the app the frames are counted for
    private double lastPresent;
    private int still;

    // "G <frames in the last second> <newest present time, ns> <package>"; no new frame since the last line: 0
    private void frames(String l) {
        try {
            String[] v = l.trim().split("\\s+");
            int c = Integer.parseInt(v[1]);
            double x = Double.parseDouble(v[2]);
            fpsApp = v.length > 3 ? v[3] : null;
            if (c < 0) { fps = -1; return; }
            // no new frame for a whole second (two lines): the game is paused
            if (x == lastPresent) { if (++still >= 2) fps = 0; }
            else { still = 0; fps = c; }
            lastPresent = x;
        } catch (Exception e) { fps = -1; }
    }

    boolean shellRunning() { return shell != null; }

    void stop() { if (shell != null) { shell.destroy(); shell = null; } }

    static long readLong(String p) {
        String s = readLine(p);
        try { return s == null ? -1 : Long.parseLong(s.trim().split("\\s+")[0]); } catch (NumberFormatException e) { return -1; }
    }

    static String readLine(String p) {
        try (BufferedReader r = new BufferedReader(new FileReader(p))) { return r.readLine(); } catch (Exception e) { return null; }
    }
}
