package io.github.blackorange.gamespace;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// Measures the touch panel's real report rate from the kernel's own events: the shell may read /dev/input (getevent),
// so with Shizuku this works while any game is in front - the number the ROM's touch rate setting should change.
// On this ROM ScreenRefreshRateController.setTpReportRate writes /proc/touchscreen/tp_report_rate when an app comes to
// the front: "3" when NubiaperformanceTouchSampleRate gives it 480, "4" for any other value listed.
final class TouchProbe {
    private TouchProbe() {}

    // "/dev/input/eventN" of the touch panel (goodix_ts on the Z50S Pro), null when not found
    static String device() {
        String out = Grant.sh("getevent -pl 2>/dev/null | grep -E '^add device|name:'");
        String dev = null;
        for (String l : out.split("\n")) {
            l = l.trim();
            if (l.startsWith("add device")) { int i = l.indexOf("/dev/"); dev = i >= 0 ? l.substring(i).trim() : null; }
            else if (dev != null && l.startsWith("name:")) {
                String n = l.toLowerCase(Locale.ROOT);
                if (n.contains("_ts") || n.contains("touch") || n.contains("goodix\"") || n.contains("fts")) return dev;
            }
        }
        return null;
    }

    static final Pattern LINE = Pattern.compile("\\[\\s*(\\d+)\\.(\\d+)\\]\\s+(\\S+)\\s+(\\S+)\\s+(\\S+)");

    // records for `secs` seconds; returns a report: the rate while a finger moved, and the ROM's own log about it
    static String measure(int secs) {
        if (!Grant.shizukuRunning() || !Grant.shizukuAllowed()) return "Start Shizuku and allow Game Space: the measurement reads the panel through the shell.";
        String dev = device();
        if (dev == null) return "Touch panel not found (getevent).";
        // the log from 5 s before the start: the game's switch to the front comes just after the tap
        String since = new java.text.SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.ROOT).format(new java.util.Date(System.currentTimeMillis() - 5000));
        String out = Grant.sh("timeout " + secs + " getevent -t " + dev);
        // one report = one SYN_REPORT; only while a finger is down and moving (gaps over 40 ms end a stroke)
        List<Double> syn = new ArrayList<>();
        for (String l : out.split("\n")) {
            Matcher m = LINE.matcher(l);
            if (!m.find()) continue;
            if (m.group(3).equals("0000") && m.group(4).equals("0000"))
                syn.add(Long.parseLong(m.group(1)) + Long.parseLong(m.group(2)) / 1e6);
        }
        List<Double> gaps = new ArrayList<>();
        for (int i = 1; i < syn.size(); i++) {
            double g = syn.get(i) - syn.get(i - 1);
            if (g > 0 && g < 0.040) gaps.add(g);
        }
        StringBuilder r = new StringBuilder();
        if (gaps.size() < 30) r.append("Too few touch reports (").append(syn.size()).append("): keep a finger moving on the screen during the measurement.\n");
        else {
            Collections.sort(gaps);
            double med = gaps.get(gaps.size() / 2), fast = gaps.get(gaps.size() / 10);
            r.append(String.format(Locale.ROOT, "Touch reports: %.0f Hz (typical), %.0f Hz (fastest 10%%), %d reports\n", 1 / med, 1 / fast, syn.size()));
        }
        String log = Grant.sh("logcat -d -b main,system -T '" + since + "' 2>/dev/null | grep -E 'skip to set tp|writeReportRate|LcdTouchController|tp_report_rate|Nubia Game Scene|initTPParam|setTPParmNode|TpParmInfor|setTP|SettingsPerf|acquirePerformance' | grep -v 'avc: denied' | tail -30");
        r.append("\nSystem log:\n").append(log.isEmpty() ? "(nothing about the touch rate)" : log);
        return r.toString();
    }

    // what the overlay's FPS counter sees, 8 s from now (switch to the game meanwhile): the app in front, its layers,
    // the start of their frame times
    static String fpsCheck() {
        if (!Grant.shizukuRunning() || !Grant.shizukuAllowed()) return "Start Shizuku and allow Game Space.";
        return Grant.sh("sleep 8; "
                + "echo '## front'; dumpsys activity activities 2>/dev/null | grep -m2 -E 'topResumedActivity|mResumedActivity'; "
                + "P=$(dumpsys activity activities 2>/dev/null | grep -m1 -E 'topResumedActivity|mResumedActivity' | sed -E 's/.* ([a-zA-Z0-9_.]+)\\/.*/\\1/'); echo \"P=$P\"; "
                + "echo '## layers'; dumpsys SurfaceFlinger --list 2>/dev/null | grep -F \"$P\" | head -8; "
                + "L=$(dumpsys SurfaceFlinger --list 2>/dev/null | grep -F \"$P\" | grep -m1 SurfaceView); echo \"L=$L\"; "
                + "echo '## latency'; dumpsys SurfaceFlinger --latency \"$L\" 2>&1 | head -5; "
                + "echo '## awk'; which awk; echo '## 1013'; service call SurfaceFlinger 1013 2>&1 | head -2");
    }
}
