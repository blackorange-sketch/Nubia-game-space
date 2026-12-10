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

// System apps the phone runs fine without, in three groups, for the Z50S Pro's global ROM (MyOS 13.5). Turned off with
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
            {"com.google.android.apps.safetyhub", "Personal safety", "Google's crash detection / safety checks"},
            {"com.google.android.gms.location.history", "Location history", "Google Timeline"},
            {"com.google.android.federatedcompute com.google.android.ondevicepersonalization.services", "Federated learning", "Data for training Google's models"},
            {"com.google.android.apps.wellbeing", "Digital wellbeing", "Screen time tracking, always in the background"},
            {"com.google.android.printservice.recommendation com.android.bips", "Printer discovery", "Finding printers (\"save as PDF\" still works)"},
            {"com.android.bookmarkprovider com.android.providers.partnerbookmarks", "Partner bookmarks", "Preset browser bookmarks"},
            {"com.android.hotspot2.osulogin", "Hotspot 2.0 sign-up", "Passpoint Wi-Fi sign-up pages"},
            {"com.google.android.apps.restore", "Restore from old phone", "Only used at first setup"},
            {"com.zte.zbackup.platservice", "ZTE backup", "ZTE's own backup service"},
            {"com.zte.livewallpaper", "ZTE live wallpapers", "ZTE's animated wallpapers"},
    };
    static final String[][] OPTIONAL = {
            {"com.google.android.as com.google.android.as.oss", "Android System Intelligence", "App suggestions, live captions, text in screenshots (~110 MB)"},
            {"com.google.android.googlequicksearchbox com.zte.googlequicksearchbox.overlay", "Google app / Assistant", "Google search, Assistant, Discover"},
            {"com.quicinc.voice.activation", "Voice wake-up", "\"Hey Google\" with the screen off"},
            {"com.android.mipop", "Floating assistant", "ZTE's floating button"},
            {"com.zte.privacyzone", "Privacy zone", "ZTE's private space"},
            {"com.zte.beautify com.zte.beautifyadapter", "Beauty filters", "Face beauty in selfies and video calls"},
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
            String all = Grant.sh("pm list packages"), off = Grant.sh("pm list packages -d");
            Set<String> a = new HashSet<>(), d = new HashSet<>();
            for (String l : all.split("\n")) if (l.startsWith("package:")) a.add(l.substring(8).trim());
            for (String l : off.split("\n")) if (l.startsWith("package:")) d.add(l.substring(8).trim());
            runOnUiThread(() -> { installed.clear(); installed.addAll(a); disabled.clear(); disabled.addAll(d); build(); });
        }).start();
    }

    void build() {
        col.removeAllViews();
        col.addView(text("▌CLEANUP", 20, TEXT, true));
        status = text("System apps the phone runs fine without. Nothing is removed: ENABLE brings each one back. "
                + "Turned-off apps stay off after a restart.", 12, DIM, false);
        status.setPadding(0, dp(6), 0, dp(10));
        col.addView(status);

        TextView all = text("TURN OFF ALL GREEN", 14, 0xffffffff, true);
        all.setGravity(Gravity.CENTER);
        all.setPadding(dp(12), dp(12), dp(12), dp(12));
        all.setBackgroundColor(0xff1f5a2c);
        all.setOnClickListener(v -> new AlertDialog.Builder(this).setTitle("Turn off all green apps?")
                .setMessage("They can each be turned back on here.").setNegativeButton("Cancel", null)
                .setPositiveButton("Turn off", (dd, w) -> {
                    StringBuilder pk = new StringBuilder();
                    for (String[] e : SAFE) pk.append(e[0]).append(' ');
                    run(pk.toString().trim(), false);
                }).show());
        col.addView(all);

        section("SAFE TO TURN OFF", GREEN, SAFE, true);
        section("YOUR CHOICE", YELLOW, OPTIONAL, true);
        section("KEEP", RED, KEEP, false);
    }

    void section(String title, int color, String[][] list, boolean switchable) {
        TextView h = text(title, 13, color, true);
        h.setPadding(0, dp(18), 0, 0);
        col.addView(h);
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
