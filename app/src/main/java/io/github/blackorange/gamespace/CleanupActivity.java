package io.github.blackorange.gamespace;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.HashSet;
import java.util.Set;

// Apps the phone runs fine without, in three groups, for the Z50S Pro's global ROM (MyOS 13.5): SAFE are Android's /
// Qualcomm's own technical parts with no screen of their own, OPTIONAL are Google and ZTE apps and services (your call),
// KEEP are shown only so you know what to leave. Turned off with
// "pm disable-user --user 0" through Shizuku: nothing is removed, ENABLE (or "pm enable") brings each one back.
public class CleanupActivity extends Activity {
    static final int BG = 0xff0b0c0f, TEXT = 0xffeef1f4, DIM = 0xff8d96a0, RED = 0xffe0322b, CARD = 0xff15171b,
            GREEN = 0xff7ee08f, YELLOW = 0xffffcf5c;

    // package(s, space separated, switched together), name, what it is
    static final String[][] SAFE = {
            {"com.android.egg", "Android easter egg", "The version easter egg"},
            {"com.android.dreams.basic com.android.dreams.phototable", "Screen savers", "Daydream screen savers"},
            {"com.android.dynsystem", "Dynamic system updates", "Test system images (developers)"},
            {"com.westalgo.aftersalecamera", "After-sale camera test", "Camera test for repair shops"},
            {"com.qualcomm.qti.ridemodeaudio", "Ride mode audio", "Qualcomm driving mode"},
            {"com.qualcomm.qti.xrcb com.qualcomm.qti.xrvd.service", "XR services", "Qualcomm VR / AR"},
            {"com.android.bookmarkprovider com.android.providers.partnerbookmarks", "Partner bookmarks", "Preset browser bookmarks"},
            {"com.android.hotspot2.osulogin", "Hotspot 2.0 sign-up", "Passpoint Wi-Fi sign-up pages"},
    };
    static final String[][] OPTIONAL = {
            {"com.google.android.apps.safetyhub", "Personal safety", "Google's crash detection / safety checks"},
            {"com.google.android.gms.location.history", "Location history", "Google Timeline"},
            {"com.google.android.federatedcompute com.google.android.ondevicepersonalization.services", "Federated learning", "Data for training Google's models"},
            {"com.google.android.apps.wellbeing", "Digital wellbeing", "Screen time tracking, always in the background"},
            {"com.google.android.printservice.recommendation com.android.bips", "Printer discovery", "Finding printers (\"save as PDF\" still works)"},
            {"com.google.android.apps.restore", "Restore from old phone", "Only used at first setup"},
            {"com.zte.zbackup.platservice", "ZTE backup", "ZTE's own backup service"},
            {"com.zte.livewallpaper", "ZTE live wallpapers", "ZTE's animated wallpapers"},
            {"com.google.android.as com.google.android.as.oss", "Android System Intelligence", "App suggestions, live captions, text in screenshots (~110 MB)"},
            {"com.google.android.googlequicksearchbox com.zte.googlequicksearchbox.overlay", "Google app / Assistant", "Google search, Assistant, Discover"},
            {"com.quicinc.voice.activation", "Voice wake-up", "\"Hey Google\" with the screen off"},
            {"com.android.mipop", "Floating assistant", "ZTE's floating button"},
            {"com.zte.privacyzone", "Privacy zone", "ZTE's private space"},
            {"com.zte.beautify com.zte.beautifyadapter", "ZTE Themes", "The theme, wallpaper, font and AOD store: keep it on if you use themes"},
            {"com.google.android.projection.gearhead", "Android Auto", "Keep it if you connect the phone to a car"},
            {"com.google.android.apps.tachyon", "Google Meet", "Video calls"},
            {"com.google.android.marvin.talkback", "TalkBack", "Screen reader"},
            {"com.android.chrome", "Chrome", "The browser (WebView is separate)"},
            {"com.google.android.apps.maps", "Google Maps", "Maps"},
            {"com.google.android.apps.photos", "Google Photos", "Photos (~100 MB in the background)"},
            {"com.zte.zdm com.zte.zdm.omacp com.zte.zdmdaemon com.zte.zdmdaemon.install", "ZTE device management", "System updates may stop coming"},
    };
    static final String[][] KEEP = {
            {"com.zte.thermalbridge", "Thermal bridge", "Temperature control"},
            {"com.zte.aiengine com.zte.powersavemode", "ZTE AI engine / battery", "Performance and battery management"},
            {"com.qualcomm.qti.performancemode com.qualcomm.qti.workloadclassifier", "Qualcomm performance", "Game modes and the touch rate work through these"},
            {"com.zte.mifavor.launcher", "ZTE launcher", "Gestures and recent apps, even with another home screen"},
            {"com.zte.zgesture", "ZTE gestures", "Navigation gestures"},
            {"com.qti.phone com.qualcomm.qti.ims org.codeaurora.ims", "Phone / IMS", "Calls, VoLTE, mobile data"},
    };

    final Set<String> disabled = new HashSet<>(), installed = new HashSet<>();
    LinearLayout col;
    TextView status;

    int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    TextView text(String s, float sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        return t;
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(BG);
        col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(16), dp(28), dp(16), dp(24));
        sv.addView(col);
        setContentView(sv);
        load();
    }

    // which packages exist and which are off, from the shell (apps may not see every package)
    void load() {
        col.removeAllViews();
        col.addView(text("▌CLEANUP", 20, TEXT, true));
        status = text("Reading the package list…", 12, DIM, false);
        status.setPadding(0, dp(6), 0, dp(10));
        col.addView(status);
        if (!Grant.shizukuRunning() || !Grant.shizukuAllowed()) { status.setText("Start Shizuku and allow Game Space: apps are turned off through the shell."); return; }
        new Thread(() -> {
            String all = Grant.sh("pm list packages"), off = Grant.sh("pm list packages -d"), sys = Grant.sh("pm list packages -s");
            String fz = Grant.sh("settings get global cached_apps_freezer").trim();
            String fzNow = Grant.sh("dumpsys activity settings 2>/dev/null | grep -m1 -iE 'use_freezer'").trim();
            String lg = Grant.sh("logcat -g 2>/dev/null | head -1").trim();
            Set<String> a = new HashSet<>(), d = new HashSet<>();
            for (String l : all.split("\n")) if (l.startsWith("package:")) a.add(l.substring(8).trim());
            for (String l : off.split("\n")) if (l.startsWith("package:")) d.add(l.substring(8).trim());
            Set<String> sy = new HashSet<>();
            for (String l : sys.split("\n")) if (l.startsWith("package:")) sy.add(l.substring(8).trim());
            runOnUiThread(() -> {
                installed.clear(); installed.addAll(a); disabled.clear(); disabled.addAll(d); systemPkgs = sy;
                freezer = "null".equals(fz) ? "" : fz;
                freezerNow = fzNow.contains("true") ? "on" : fzNow.contains("false") ? "off" : "";
                // "main: ring buffer is 4 MiB (… consumed), max entry is …"
                java.util.regex.Matcher mm = java.util.regex.Pattern.compile("ring buffer is ([0-9.]+ ?[KMG]?i?B?)").matcher(lg);
                logSize = mm.find() ? mm.group(1).trim() : lg;
                build();
            });
        }).start();
    }

    void build() {
        col.removeAllViews();
        col.addView(text("▌CLEANUP", 20, TEXT, true));
        status = text("Apps the phone runs fine without. Nothing is removed: ENABLE brings each one back. "
                + "Turned-off apps stay off after a restart.", 12, DIM, false);
        status.setPadding(0, dp(6), 0, dp(10));
        col.addView(status);

        TextView all = text("TURN OFF ALL GREEN", 14, 0xffffffff, true);
        all.setGravity(Gravity.CENTER);
        all.setPadding(dp(12), dp(12), dp(12), dp(12));
        all.setBackgroundColor(0xff1f5a2c);
        all.setOnClickListener(v -> new AlertDialog.Builder(this).setTitle("Turn off all green apps?")
                .setMessage("Only the system parts under SAFE TO TURN OFF (Google and ZTE apps stay as they are). Each can be turned back on here.").setNegativeButton("Cancel", null)
                .setPositiveButton("Turn off", (dd, w) -> {
                    StringBuilder pk = new StringBuilder();
                    for (String[] e : SAFE) pk.append(e[0]).append(' ');
                    run(pk.toString().trim(), false);
                }).show());
        col.addView(all);

        tweaks();
        optimize();
        section("SAFE TO TURN OFF", GREEN, "System parts (Android, Qualcomm) with no screen of their own", SAFE, true);
        section("YOUR CHOICE", YELLOW, "Google and ZTE apps and services: turn off only what you do not use", OPTIONAL, true);
        section("KEEP", RED, "The phone needs these", KEEP, false);
        others();
    }

    String freezer = "", logSize = "", freezerNow = "";

    // system-wide switches: the cached-apps freezer and the log buffer
    void tweaks() {
        TextView h = text("SYSTEM TWEAKS", 13, 0xff8ab4ff, true);
        h.setPadding(0, dp(18), 0, 0);
        col.addView(h);
        // the value may be written in the phone's language by the ROM's own settings ("увимкнений"); what counts is "now"
        boolean fOn = "on".equals(freezerNow) || "enabled".equals(freezer);
        col.addView(action("Freeze background apps", "Apps waiting in the background are frozen: no CPU, less heat; they open as fast. "
                + "Takes effect after a restart.\nSetting: " + (freezer.isEmpty() ? "device default" : freezer) + (freezerNow.isEmpty() ? "" : "  ·  now: " + freezerNow),
                fOn ? "ON ✓" : "ENABLE", v -> {
                    if (fOn) { new AlertDialog.Builder(this).setTitle("Freezer is on").setMessage("Background apps are already frozen. Turn it back to the device default?")
                            .setNegativeButton("Keep on", null).setPositiveButton("Default", (d, w) -> shellThen("settings put global cached_apps_freezer device_default", "Back to the default after a restart")).show(); return; }
                    shellThen("settings put global cached_apps_freezer enabled", "On after a restart");
                }));
        col.addView(action("Log buffer", "Smaller system log: a little less memory and writing. 256K keeps enough for Game Space's checks.\nNow: "
                + (logSize.isEmpty() ? "?" : logSize),
                "CHANGE", v -> new AlertDialog.Builder(this).setTitle("Log buffer per log")
                        .setItems(new String[]{"64K (smallest)", "256K (recommended)", "1M (larger)", "Default"}, (d, w) -> {
                            String sz = w == 0 ? "64K" : w == 1 ? "256K" : w == 2 ? "1M" : "";
                            // persist for the next start, and apply to the running log now
                            String c = sz.isEmpty() ? "setprop persist.logd.size ''; logcat -G 256K"
                                    : "setprop persist.logd.size " + sz + "; logcat -G " + sz;
                            shellThen(c + "; logcat -g | head -3", "Log buffer: " + (sz.isEmpty() ? "default" : sz));
                        }).show()));
    }

    void shellThen(String cmd, String msg) {
        if (!Grant.shizukuRunning() || !Grant.shizukuAllowed()) { Toast.makeText(this, "Start Shizuku and allow Game Space", Toast.LENGTH_SHORT).show(); return; }
        new Thread(() -> {
            String out = Grant.sh(cmd);
            runOnUiThread(() -> {
                boolean bad = out.toLowerCase().contains("denied") || out.toLowerCase().contains("failed") || out.toLowerCase().contains("exception");
                if (bad) new AlertDialog.Builder(this).setTitle("Not fully applied").setMessage(out).setPositiveButton("OK", null).show();
                else Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
                load();
            });
        }).start();
    }

    // ART compilation: apps run from compiled code instead of interpreted / JIT-compiled bytecode
    void optimize() {
        TextView h = text("OPTIMIZE APPS", 13, 0xff8ab4ff, true);
        h.setPadding(0, dp(18), 0, 0);
        col.addView(h);
        col.addView(action("All apps (recommended)", "The system's own optimization run (speed-profile from how you use each app). A few minutes",
                "RUN", v -> compile("cmd package bg-dexopt-job", "All apps optimized")));
        col.addView(action("Your games: full compile", "speed: all of each game's Java code compiled ahead of time. Helps launchers and Java-heavy games; "
                + "games in native code (most 3D games) gain little. Takes more storage",
                "RUN", v -> {
            StringBuilder c = new StringBuilder();
            for (String g : Games.picked(this)) c.append("cmd package compile -m speed -f ").append(g).append("; ");
            if (c.length() == 0) { Toast.makeText(this, "No games in your list", Toast.LENGTH_SHORT).show(); return; }
            compile(c.toString(), "Games compiled");
        }));
        col.addView(action("Undo full compile", "Back to the normal profile for your games (frees the storage)",
                "RESET", v -> {
            StringBuilder c = new StringBuilder();
            for (String g : Games.picked(this)) c.append("cmd package compile -m speed-profile -f ").append(g).append("; ");
            if (c.length() > 0) compile(c.toString(), "Games back to the normal profile");
        }));
    }

    void compile(String cmd, String done) {
        if (!Grant.shizukuRunning() || !Grant.shizukuAllowed()) { Toast.makeText(this, "Start Shizuku and allow Game Space", Toast.LENGTH_SHORT).show(); return; }
        AlertDialog d = new AlertDialog.Builder(this).setTitle("Optimizing…").setMessage("This can take a few minutes. Keep Game Space open.")
                .setCancelable(false).show();
        long t0 = System.currentTimeMillis();
        new Thread(() -> {
            String out = Grant.sh(cmd);
            long s2 = (System.currentTimeMillis() - t0) / 1000;
            runOnUiThread(() -> {
                d.dismiss();
                boolean bad = out.toLowerCase().contains("failure") || out.toLowerCase().contains("exception");
                new AlertDialog.Builder(this).setTitle(bad ? "Finished with errors" : done + " (" + s2 + " s)")
                        .setMessage(out.isEmpty() ? "Done." : out.length() > 1500 ? out.substring(0, 1500) + "…" : out)
                        .setPositiveButton("OK", null).show();
            });
        }).start();
    }

    View action(String title, String sub, String btn, View.OnClickListener go) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setBackgroundColor(CARD);
        r.setPadding(dp(12), dp(10), dp(10), dp(10));
        LinearLayout tc = new LinearLayout(this);
        tc.setOrientation(LinearLayout.VERTICAL);
        tc.addView(text(title, 15, TEXT, true));
        tc.addView(text(sub, 11, DIM, false));
        r.addView(tc, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView a = text(btn, 13, 0xffffffff, true);
        a.setPadding(dp(12), dp(8), dp(12), dp(8));
        a.setBackgroundColor(0xff2a4a8a);
        a.setOnClickListener(go);
        r.addView(a);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(6);
        r.setLayoutParams(lp);
        return r;
    }

    boolean showOthers;
    Set<String> systemPkgs = new HashSet<>();

    // every other system app on the phone: not checked by anyone, so folded away and marked as such
    void others() {
        Set<String> known = new HashSet<>();
        for (String[][] l : new String[][][]{SAFE, OPTIONAL, KEEP}) for (String[] e : l) for (String p : e[0].split(" ")) known.add(p);
        java.util.List<String> rest = new java.util.ArrayList<>();
        for (String p : systemPkgs) if (!known.contains(p) && !p.startsWith("android") && !p.contains("overlay") && !p.endsWith(".res")
                && !p.equals("com.android.systemui") && !p.equals("com.android.settings") && !p.equals("com.android.phone")
                && !p.equals("com.android.providers.settings") && !p.equals("com.google.android.gms") && !p.equals("com.google.android.gsf")) rest.add(p);
        java.util.Collections.sort(rest);
        TextView h = text((showOthers ? "▾ " : "▸ ") + "OTHER SYSTEM APPS · " + rest.size() + " (not checked: careful)", 13, DIM, true);
        h.setPadding(0, dp(18), 0, dp(4));
        h.setOnClickListener(v -> { showOthers = !showOthers; build(); });
        col.addView(h);
        if (!showOthers) return;
        TextView w = text("Nobody checked these for this phone. Turn off only what you know; if something breaks, come back and ENABLE it.", 11, YELLOW, false);
        col.addView(w);
        String[][] list = new String[rest.size()][];
        for (int i = 0; i < rest.size(); i++) list[i] = new String[]{rest.get(i), rest.get(i), ""};
        section("", DIM, list, true);
    }

    void section(String title, int color, String[][] list, boolean switchable) { section(title, color, null, list, switchable); }

    void section(String title, int color, String sub, String[][] list, boolean switchable) {
        TextView h = text(title, 13, color, true);
        h.setPadding(0, dp(18), 0, sub == null ? 0 : dp(2));
        col.addView(h);
        if (sub != null) col.addView(text(sub, 11, DIM, false));
        for (String[] e : list) {
            String[] pk = e[0].split(" ");
            boolean any = false, off = true;
            for (String p : pk) if (installed.contains(p)) { any = true; if (!disabled.contains(p)) off = false; }
            if (!any) continue;   // not on this phone
            LinearLayout r = new LinearLayout(this);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setBackgroundColor(CARD);
            r.setPadding(dp(12), dp(10), dp(10), dp(10));
            LinearLayout tc = new LinearLayout(this);
            tc.setOrientation(LinearLayout.VERTICAL);
            tc.addView(text(e[1] + (off ? "  · off" : ""), 15, off ? DIM : TEXT, true));
            tc.addView(text(e[2], 11, DIM, false));
            r.addView(tc, new LinearLayout.LayoutParams(0, -2, 1f));
            if (switchable) {
                boolean isOff = off;
                TextView a = text(isOff ? "ENABLE" : "TURN OFF", 13, isOff ? DIM : 0xffffffff, true);
                a.setPadding(dp(12), dp(8), dp(12), dp(8));
                a.setBackgroundColor(isOff ? 0xff22252b : RED);
                a.setOnClickListener(v -> run(e[0], isOff));
                r.addView(a);
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = dp(6);
            col.addView(r, lp);
        }
    }

    void run(String pkgs, boolean enable) {
        Toast.makeText(this, enable ? "Turning on…" : "Turning off…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            StringBuilder c = new StringBuilder();
            for (String p : pkgs.split(" ")) {
                if (p.isEmpty() || !installed.contains(p)) continue;
                c.append(enable ? "pm enable " : "pm disable-user --user 0 ").append(p).append("; ");
            }
            String out = c.length() == 0 ? "" : Grant.sh(c.toString());
            runOnUiThread(() -> {
                if (out.toLowerCase().contains("exception") || out.toLowerCase().contains("error"))
                    new AlertDialog.Builder(this).setTitle("Some did not change").setMessage(out).setPositiveButton("OK", null).show();
                load();
            });
        }).start();
    }
}
