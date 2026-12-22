package io.github.blackorange.gamespace;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

// What the global ROM ships but does not show.
// Quick Settings tiles: SystemUI's QSFactoryImplAdapt makes these ZTE tiles from their specs, the global ROM just leaves
// them out of the panel; Settings.Secure sysui_qs_tiles lists the panel's tiles, so adding a spec there shows the tile
// (if the tile itself says it is available on this phone).
// Settings screens: exported activities of com.android.settings that need no permission (or one any app may hold),
// some of them not linked from the global ROM's menus.
public class ExtrasActivity extends Activity {
    static final int BG = 0xff0b0c0f, TEXT = 0xffeef1f4, DIM = 0xff8d96a0, RED = 0xffe0322b, CARD = 0xff15171b;
    static final String TILES = "sysui_qs_tiles";

    // spec, name, what it does
    // Only specs in SystemUI's allow-list for this ROM (string mifavor_quick_settings_tiles_possible_abroad) are
    // created (QSPanelLayoutFeature.shouldCreateTile); "charge", "refreshRate", "gamespace", "lamp", "coolingFan" are on
    // the China / Red Magic lists only and get dropped. custom(...) tiles of apps are always allowed.
    static final String[][] TILE_LIST = {
            {"readMode", "Reading mode", "Grey / paper-like colours"},
            {"superpower", "Super power saving", "ZTE's extreme battery saver"},
            {"splitscreen", "Split screen", "Start split screen from the panel"},
            {"screenpinning", "Screen pinning", "Pin the app on screen"},
            {"dts", "DTS audio", "DTS audio on / off"},
            {"hifi", "Hi-Fi", "Hi-Fi audio on / off"},
            {"pop", "Pop-up assistant", "ZTE's floating assistant"},
            {"keyGuard", "Lock screen", "Lock the phone from the panel"},
            {"sync", "Sync", "Account sync on / off"},
            {"fgsmanager", "Active apps", "Apps running in the foreground"},
            {"qr_code_scanner", "QR scanner", "Scan a QR code"},
            {"reduce_brightness", "Extra dim", "Dim the screen below the minimum"},
    };

    // class in com.android.settings, name
    static final String[][] SCREEN_LIST = {
            {"com.android.settings.Settings$ScreenRefreshRateSettingsActivity", "Screen refresh rate"},
            {"com.android.settings.Settings$AiEngineDashboardActivity", "AI engine"},
            {"com.android.settings.Settings$RamByRomReplaceSettingsActivity", "RAM expansion (storage as RAM)"},
            {"com.android.settings.Settings$GloveModeActivity", "Glove mode"},
            {"com.android.settings.Settings$OneHandSettingsActivity", "One-hand mode (ZTE)"},
            {"com.android.settings.Settings$ReplyInPopupActivity", "Reply in pop-up"},
            {"com.android.settings.Settings$FullScreenNotificationSettingsActivity", "Full-screen notifications"},
            {"com.android.settings.Settings$SmallScreenActivity", "Small screen"},
            {"com.android.settings.Settings$AnimationSpeedSettingsActivity", "Animation speed"},
            {"com.android.settings.Settings$PureAppInstallActivity", "Pure app install"},
            {"com.android.settings.Settings$PowerMenuSettingsActivity", "Power menu"},
            {"com.android.settings.Settings$SystemControlsActivity", "System controls"},
            {"com.android.settings.Settings$NotificationStationActivity", "Notification log"},
            {"com.android.settings.Settings$RunningServicesActivity", "Running services"},
            {"com.zte.settings.utility.navigation.NavigationSettings", "Navigation (ZTE)"},
            {"com.zte.settings.recoverapps.RecoverUninstalledApplications", "Restore removed system apps"},
            {"com.zte.settings.development.trackeractivity.TrackerActivity", "Tracker"},
    };

    int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    TextView text(String s, float sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        return t;
    }

    LinearLayout col;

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
        build();
    }

    void build() {
        col.removeAllViews();
        col.addView(text("▌EXTRAS", 20, TEXT, true));
        TextView intro = text("Hidden parts of the ROM. Tiles appear in the quick settings panel (pull down twice); "
                + "a tile this phone does not support may not show or may do nothing.", 12, DIM, false);
        intro.setPadding(0, dp(6), 0, dp(14));
        col.addView(intro);

        // the watcher applies each game's settings when the game comes to the front; the system can stop its process
        boolean wantW = GameWatcher.wanted(this), runW = GameWatcher.bound(this);
        android.content.SharedPreferences ws = GameWatcher.stats(this);
        java.text.SimpleDateFormat tf = new java.text.SimpleDateFormat("d MMM HH:mm", java.util.Locale.getDefault());
        long conn = ws.getLong("connected_at", 0), healed = ws.getLong("healed_at", 0);
        int healedN = ws.getInt("healed_n", 0);
        String wsub = !wantW ? "Not needed now: no game has settings of its own"
                : runW ? "Running" + (conn > 0 ? " since " + tf.format(new java.util.Date(conn)) : "")
                : "Stopped by the system: settings are not applied until it restarts";
        if (healedN > 0) wsub += "\nRestarted by Game Space " + healedN + "×, last " + tf.format(new java.util.Date(healed));
        col.addView(row("Game watcher", wsub, "RESTART", wantW && runW, v -> {
            if (!PerfModes.canWrite(this)) { toast("Grant the permission first (main screen)"); return; }
            toast("Restarting…");
            new Thread(() -> {
                GameWatcher.setListed(this, false);
                try { Thread.sleep(700); } catch (InterruptedException ignored) {}
                boolean ok = GameWatcher.setListed(this, true);
                try { Thread.sleep(1200); } catch (InterruptedException ignored) {}
                runOnUiThread(() -> { toast(ok ? (GameWatcher.bound(this) ? "Watcher is running" : "Not running: no game has settings yet") : "Could not change it"); build(); });
            }).start();
        }));
        // so the ROM's battery manager leaves Game Space alone (Shizuku): the doze whitelist and the background permission
        String me = getPackageName();
        col.addView(row("Keep Game Space running", "Battery whitelist and background permission, so the phone stops killing the watcher. Undo in the result window",
                "APPLY", false, v -> {
            if (!Grant.shizukuRunning() || !Grant.shizukuAllowed()) { toast("Start Shizuku and allow Game Space"); return; }
            toast("Applying…");
            new Thread(() -> {
                String out = Grant.sh("dumpsys deviceidle whitelist +" + me + "; cmd appops set " + me + " RUN_IN_BACKGROUND allow; "
                        + "cmd appops set " + me + " RUN_ANY_IN_BACKGROUND allow; am set-standby-bucket " + me + " active; "
                        + "echo; echo 'whitelist:'; dumpsys deviceidle whitelist | grep " + me + "; "
                        + "cmd appops get " + me + " RUN_ANY_IN_BACKGROUND");
                runOnUiThread(() -> new android.app.AlertDialog.Builder(this).setTitle("Keep Game Space running").setMessage(out)
                        .setPositiveButton("OK", null)
                        .setNeutralButton("UNDO", (d, w) -> new Thread(() -> Grant.sh("dumpsys deviceidle whitelist -" + me + "; cmd appops set " + me
                                + " RUN_IN_BACKGROUND default; cmd appops set " + me + " RUN_ANY_IN_BACKGROUND default")).start()).show());
            }).start();
        }));
        boolean byOn = Bypass.on(this);
        col.addView(row("Restore normal charging", byOn ? "Bypass charging is ON now: the battery does not charge" : "If the phone stops charging: turns charging back on in the driver",
                "RESTORE", false, v -> {
            if (!PerfModes.canWrite(this)) { toast("Grant the permission first (main screen)"); return; }
            for (String g : Games.picked(this)) Bypass.setForGame(this, g, false);
            new Thread(() -> {
                boolean ok = Bypass.restore(this);
                runOnUiThread(() -> { toast(ok ? "Charging restored: unplug and plug the cable in again" : "Could not change it"); build(); });
            }).start();
        }));
        // Termux cannot call the package service on this ROM ("Failed transaction"); the shell (Shizuku) can
        col.addView(row("Export app lists", "Enabled / disabled system packages, your apps, memory and services → Download/gs_*.txt",
                "EXPORT", false, v -> {
            if (!Grant.shizukuRunning() || !Grant.shizukuAllowed()) { toast("Start Shizuku and allow Game Space"); return; }
            toast("Exporting…");
            new Thread(() -> {
                String d = "/sdcard/Download/";
                String out = Grant.sh("pm list packages -s -e | sed 's/package://' | sort > " + d + "gs_sys_enabled.txt; "
                        + "pm list packages -d | sed 's/package://' | sort > " + d + "gs_disabled.txt; "
                        + "pm list packages -3 | sed 's/package://' | sort > " + d + "gs_user_apps.txt; "
                        + "dumpsys meminfo | sed -n '/Total PSS by process/,/Total PSS by OOM/p' | head -80 > " + d + "gs_meminfo.txt; "
                        + "dumpsys activity services | grep -E 'ServiceRecord\\{' | sed -E 's/.* ([a-zA-Z0-9_.]+)\\/.*/\\1/' | sort | uniq -c | sort -rn > " + d + "gs_services.txt; "
                        + "wc -l " + d + "gs_*.txt");
                runOnUiThread(() -> new android.app.AlertDialog.Builder(this).setTitle("Exported to Download")
                        .setMessage(out.trim()).setPositiveButton("OK", null).show());
            }).start();
        }));
        // read only: the applied themes are unpacked in /data/resource-cache/theme (readable by the shell); take the
        // SystemUI, launcher, settings and framework overlays of each, to study the format
        col.addView(row("Themes export", "Copies samples of the applied themes → Download/gs_themes.tar.gz (one file). Changes nothing",
                "EXPORT", false, v -> {
            if (!Grant.shizukuRunning() || !Grant.shizukuAllowed()) { toast("Start Shizuku and allow Game Space"); return; }
            toast("Exporting…");
            new Thread(() -> {
                String d = "/sdcard/Download";
                String out = Grant.sh("R=/data/resource-cache/theme; T=/data/local/tmp/gs_themes; rm -rf $T; mkdir -p $T; "
                        + "ls -lR $R > $T/list.txt 2>&1; cp $R/*.xml $T/ 2>/dev/null; "
                        + "for t in $R/*/; do n=$(basename $t); for p in androidzte com.android.systemui com.android.settings com.zte.mifavor.launcher; do "
                        + "if [ -f $t/overlays/$p/resources.apk ]; then mkdir -p $T/$n/$p; cp $t/overlays/$p/resources.apk $T/$n/$p/; fi; done; "
                        + "find $t -maxdepth 2 -name '*.xml' -exec cp {} $T/$n/ \\; 2>/dev/null; done; "
                        + "tar czf " + d + "/gs_themes.tar.gz -C $T . ; rm -rf $T; ls -l " + d + "/gs_themes.tar.gz");
                runOnUiThread(() -> new android.app.AlertDialog.Builder(this).setTitle("Themes export")
                        .setMessage(out.trim()).setPositiveButton("OK", null).show());
            }).start();
        }));
        // needs the Chinese build of the ZTE theme app (14.5, same signature). It has a hidden page that lists the theme
        // files in /sdcard/Theme and adds the tapped one to the downloaded themes, as often as you like
        col.addView(row("Install own theme", "Pick a .zip / .zmtp theme; it goes to the Theme folder and the import page of ZTE Themes opens",
                "PICK", false, v -> {
            if (!themeAppReady()) return;
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
            try { startActivityForResult(i, PICK_THEME); } catch (Exception e) { toast("No file picker"); }
        }));
        col.addView(row("Test theme (turquoise)", "The built-in sample, installed the same way: tap GS_Turquoise_6 on the page that opens", "INSTALL", false, v -> {
            if (!themeAppReady()) return;
            new Thread(() -> {
                try (java.io.InputStream in = getAssets().open("test_theme.zmtp")) { installTheme(in, "GS_Turquoise_6"); }
                catch (Exception e) { runOnUiThread(() -> toast("No theme file in the app")); }
            }).start();
        }));
        col.addView(row("My themes", "Themes already imported: open one there and apply it", "OPEN", false, v -> { if (themeAppReady()) themePage(1, "My themes"); }));
        col.addView(row("Import page", "The list of files in the Theme folder", "OPEN", false, v -> { if (themeAppReady()) themePage(96, "Theme files"); }));
        col.addView(row("ZTE Themes", "The phone's own theme app: go back to a stock theme here", "OPEN", false, v -> openThemes()));
        col.addView(row("Theme log", "Copies what the theme app and service logged; use it right after importing or applying", "COPY", false, v -> {
            if (!Grant.shizukuRunning() || !Grant.shizukuAllowed()) { toast("Start Shizuku and allow Game Space"); return; }
            themeLog();
        }));
        // the stock theme app's apk, to see where it looks for themes (pm path fails on this ROM: use dumpsys)
        col.addView(row("Theme app export", "Copies the ZTE Themes APKs → Download/gs_beautify/. Changes nothing", "EXPORT", false, v -> {
            if (!Grant.shizukuRunning() || !Grant.shizukuAllowed()) { toast("Start Shizuku and allow Game Space"); return; }
            toast("Copying…");
            new Thread(() -> {
                String out = Grant.sh("D=/sdcard/Download/gs_beautify; mkdir -p $D; for p in com.zte.beautify com.zte.beautifyadapter; do "
                        + "c=$(dumpsys package $p | grep -m1 'codePath=' | cut -d= -f2); for a in $c/*.apk; do [ -f \"$a\" ] && cp \"$a\" $D/$p-$(basename \"$a\"); done; done; ls -l $D");
                runOnUiThread(() -> new android.app.AlertDialog.Builder(this).setTitle("Download/gs_beautify")
                        .setMessage(out.trim()).setPositiveButton("OK", null).show());
            }).start();
        }));
        // which graphics drivers the phone has and which apps use which
        col.addView(row("GPU drivers", "The ROM's driver, the updatable Qualcomm driver and which apps are opted in / out",
                "CHECK", false, v -> {
            if (!Grant.shizukuRunning() || !Grant.shizukuAllowed()) { toast("Start Shizuku and allow Game Space"); return; }
            toast("Reading…");
            new Thread(() -> {
                String out = Grant.sh(
                        "echo '## properties'; getprop | grep -iE 'ro.gfx.driver|ro.hardware.(vulkan|egl)|graphics|gpu|adreno' ; "
                      + "echo; echo '## updatable driver packages'; for p in $(pm list packages | sed 's/package://' | grep -iE 'gpudriver|gfxdriver|graphics.driver|turnip|adreno'); do "
                      + "echo \"$p\"; dumpsys package $p | grep -m3 -E 'versionName|versionCode|codePath'; done; "
                      + "echo; echo '## settings'; for k in updatable_driver_all_apps updatable_driver_production_opt_in_apps updatable_driver_prerelease_opt_in_apps "
                      + "updatable_driver_production_opt_out_apps updatable_driver_production_denylist updatable_driver_production_allowlist "
                      + "updatable_driver_sphal_libraries game_driver_all_apps game_driver_opt_in_apps game_driver_opt_out_apps angle_gl_driver_selection_pkgs angle_gl_driver_selection_values; do "
                      + "echo \"$k = $(settings get global $k)\"; done; "
                      + "echo; echo '## in use now'; dumpsys SurfaceFlinger 2>/dev/null | grep -m3 -iE 'GLES:|vulkan'; "
                      + "dumpsys gpu 2>/dev/null | head -20");
                runOnUiThread(() -> {
                    android.widget.ScrollView sv2 = new android.widget.ScrollView(this);
                    TextView tv = text(out, 11, TEXT, false);
                    tv.setTypeface(Typeface.MONOSPACE);
                    tv.setTextIsSelectable(true);
                    tv.setPadding(dp(16), dp(12), dp(16), dp(12));
                    sv2.addView(tv);
                    new android.app.AlertDialog.Builder(this).setTitle("GPU drivers").setView(sv2).setPositiveButton("OK", null)
                            .setNeutralButton("COPY", (d, w) -> ((android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE))
                                    .setPrimaryClip(android.content.ClipData.newPlainText("gpu", out))).show();
                });
            }).start();
        }));
        TextView sp = text("", 4, DIM, false);
        col.addView(sp);
        col.addView(text("QUICK SETTINGS TILES", 13, RED, true));
        boolean can = PerfModes.canWrite(this);
        List<String> tiles = tiles();
        // Game Space's own tile: app tiles (custom(...)) pass SystemUI's allow-list
        String mine = "custom(" + getPackageName() + "/.BypassTile)";
        boolean mineOn = tiles.contains(mine);
        col.addView(row("Bypass charging (Game Space)", "Experimental: slows charging a lot; afterwards replug the cable for fast charging",
                mineOn ? "REMOVE" : "ADD", mineOn, v -> {
            if (!can) { toast("Grant the permission first (main screen)"); return; }
            List<String> l = tiles();
            if (l.contains(mine)) l.remove(mine); else l.add(mine);
            try {
                Settings.Secure.putString(getContentResolver(), TILES, String.join(",", l));
                toast(l.contains(mine) ? "Tile added: pull down the panel" : "Tile removed");
            } catch (SecurityException e) { toast("Could not change the panel"); }
            build();
        }));
        for (String[] t : TILE_LIST) {
            boolean on = tiles.contains(t[0]);
            col.addView(row(t[1], t[2] + "  ·  " + t[0], on ? "REMOVE" : "ADD", on, v -> {
                if (!can) { toast("Grant the permission first (main screen)"); return; }
                List<String> l = tiles();
                boolean add = !l.contains(t[0]);
                if (add) l.add(t[0]); else l.remove(t[0]);
                String v2 = String.join(",", l);
                new Thread(() -> {
                    String err = null;
                    try { Settings.Secure.putString(getContentResolver(), TILES, v2); }
                    catch (Exception e) { err = e.toString(); }
                    // the shell as a second way in
                    if (Grant.shizukuRunning() && Grant.shizukuAllowed()) Grant.sh("settings put secure " + TILES + " '" + v2 + "'");
                    try { Thread.sleep(1500); } catch (InterruptedException ignored) {}
                    String now = tilesRaw();
                    String log = Grant.shizukuRunning() && Grant.shizukuAllowed()
                            ? Grant.sh("logcat -d -t 600 2>/dev/null | grep -iE 'QSTileHost|tile spec|QSFactory|" + t[0] + "Tile|ChargeSeparation' | tail -12").trim() : "(start Shizuku for the log)";
                    String rep = (err != null ? "Write failed: " + err + "\n\n" : "") + "Panel tiles now:\n" + now + "\n\nSystemUI log:\n" + log;
                    boolean ok = add == Arrays.asList(now.split(",")).contains(t[0]);
                    runOnUiThread(() -> {
                        build();
                        if (ok) { toast(add ? t[1] + " added: pull down the panel" : t[1] + " removed"); return; }
                        // only when SystemUI did not take it: the report, copied on request
                        new android.app.AlertDialog.Builder(this).setTitle(t[1] + ": SystemUI did not take it")
                                .setMessage(rep).setPositiveButton("OK", null)
                                .setNeutralButton("COPY", (d, w) -> ((android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE))
                                        .setPrimaryClip(android.content.ClipData.newPlainText("tiles", rep))).show();
                    });
                }).start();
            }));
        }

        TextView h2 = text("SETTINGS SCREENS", 13, RED, true);
        h2.setPadding(0, dp(18), 0, 0);
        col.addView(h2);
        for (String[] s : SCREEN_LIST) {
            col.addView(row(s[1], s[0].replace("com.android.settings.Settings$", "").replace("com.zte.settings.", "zte."), "OPEN", false, v -> {
                Intent i = new Intent().setComponent(new ComponentName("com.android.settings", s[0])).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                try { startActivity(i); } catch (Exception e) { toast("Not available on this phone"); }
            }));
        }
    }

    void openThemes() {
        Intent i = getPackageManager().getLaunchIntentForPackage("com.zte.beautify");
        if (i == null) i = new Intent().setComponent(new ComponentName("com.zte.beautify", "com.zte.beautify.BeautifyActivity")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { startActivity(i); } catch (Exception e) { toast("Open it from Settings → personalisation"); }
    }

    static final int PICK_THEME = 71;

    boolean themeAppReady() {
        if (!Grant.shizukuRunning() || !Grant.shizukuAllowed()) { toast("Start Shizuku and allow Game Space"); return false; }
        long code = 0;
        try { code = getPackageManager().getPackageInfo("com.zte.beautify", 0).getLongVersionCode(); } catch (Exception ignored) {}
        if (code >= 140000) return true;
        new android.app.AlertDialog.Builder(this).setTitle("Chinese version needed")
                .setMessage("ZTE Themes installed: " + code + ". Install Theme_14.5 (145000) over it first.").setPositiveButton("OK", null).show();
        return false;
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != PICK_THEME || res != RESULT_OK || data == null || data.getData() == null) return;
        android.net.Uri u = data.getData();
        new Thread(() -> {
            String name = "theme";
            try (android.database.Cursor c = getContentResolver().query(u, new String[]{android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null)) {
                if (c != null && c.moveToFirst() && c.getString(0) != null) name = c.getString(0);
            } catch (Exception ignored) {}
            try (java.io.InputStream in = getContentResolver().openInputStream(u)) { installTheme(in, name); }
            catch (Exception e) { runOnUiThread(() -> toast("Could not read the file")); }
        }).start();
    }

    // background thread. The file name becomes the theme's id: no dots inside, and the page skips names starting with ZT
    void installTheme(java.io.InputStream in, String name) throws java.io.IOException {
        String id = name.replaceAll("(?i)\\.(zip|zmtp)$", "").replaceAll("[^A-Za-z0-9_-]+", "_");
        if (id.isEmpty() || id.toUpperCase(java.util.Locale.ROOT).startsWith("ZT") || id.startsWith("_") || id.startsWith("-")) id = "my" + id;
        java.io.File src = new java.io.File(getExternalFilesDir(null), "theme.zip");
        try (java.io.OutputStream o = new java.io.FileOutputStream(src)) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
        }
        boolean desc = false, over = false;
        try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(src)) {
            for (java.util.Enumeration<? extends java.util.zip.ZipEntry> e = z.entries(); e.hasMoreElements(); ) {
                String n = e.nextElement().getName();
                if (n.equals("description.xml")) desc = true;
                if (n.startsWith("overlays/") && n.endsWith(".apk")) over = true;
            }
        } catch (Exception ignored) {}
        if (!desc || !over) {
            boolean d = desc;
            runOnUiThread(() -> { if (!isFinishing()) new android.app.AlertDialog.Builder(this).setTitle("Not a ZTE theme")
                    .setMessage("The zip needs " + (d ? "overlays/<app>/resources.apk" : "description.xml at its top level") + ".").setPositiveButton("OK", null).show(); });
            return;
        }
        // without recompiled=true the theme app silently strips every overlay from the zip before applying it
        try { completeTheme(src); } catch (Exception e) { runOnUiThread(() -> toast("Could not rewrite description.xml")); return; }
        String dst = "/sdcard/Theme/" + id + ".zip";
        String out = Grant.sh("appops set com.zte.beautify MANAGE_EXTERNAL_STORAGE allow; mkdir -p /sdcard/Theme && cp '" + src.getAbsolutePath() + "' '" + dst + "' && echo copied");
        String shown = id;
        runOnUiThread(() -> {
            if (isFinishing()) return;
            if (!out.contains("copied")) {
                new android.app.AlertDialog.Builder(this).setTitle("Could not copy").setMessage(out).setPositiveButton("OK", null).show();
                return;
            }
            new android.app.AlertDialog.Builder(this).setTitle(shown)
                    .setMessage("Tap it on the page that opens. Then come back and open My themes to apply it.")
                    .setPositiveButton("OPEN PAGE", (d, w) -> themePage(96, "Theme files")).setNegativeButton("Close", null).show();
        });
    }

    void completeTheme(java.io.File f) throws java.io.IOException {
        java.io.File tmp = new java.io.File(f.getPath() + ".tmp");
        try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(f);
             java.util.zip.ZipOutputStream o = new java.util.zip.ZipOutputStream(new java.io.FileOutputStream(tmp))) {
            byte[] buf = new byte[65536];
            for (java.util.Enumeration<? extends java.util.zip.ZipEntry> e = z.entries(); e.hasMoreElements(); ) {
                java.util.zip.ZipEntry in = e.nextElement();
                o.putNextEntry(new java.util.zip.ZipEntry(in.getName()));
                try (java.io.InputStream is = z.getInputStream(in)) {
                    int n;
                    if (in.getName().equals("description.xml")) {
                        java.io.ByteArrayOutputStream d = new java.io.ByteArrayOutputStream();
                        while ((n = is.read(buf)) > 0) d.write(buf, 0, n);
                        String x = d.toString("UTF-8").replaceAll("<item\\s+key=\"recompiled\"[^>]*/>", "");
                        int end = x.lastIndexOf("</");
                        if (end < 0) throw new java.io.IOException("description.xml");
                        o.write((x.substring(0, end) + "<item key=\"recompiled\" value=\"true\"/>\n"
                                // required too: 1 = static lock wallpaper (none in the zip: the current one stays)
                                + (x.contains("\"LockScreenWallpaperType\"") ? "" : "<item key=\"LockScreenWallpaperType\" value=\"1\"/>\n") + x.substring(end)).getBytes("UTF-8"));
                    } else while ((n = is.read(buf)) > 0) o.write(buf, 0, n);
                }
                o.closeEntry();
            }
            // the theme service opens the unpacked folder to other apps only when the theme has an androidzte part
            // (otherwise it stays drwx------ and every overlay fails with "I/O error"); ours holds the classic icon shape
            if (z.getEntry("overlays/androidzte/resources.apk") == null) {
                o.putNextEntry(new java.util.zip.ZipEntry("overlays/androidzte/resources.apk"));
                try (java.io.InputStream is = getAssets().open("androidzte.apk")) { int n; while ((n = is.read(buf)) > 0) o.write(buf, 0, n); }
                o.closeEntry();
            }
        }
        if (!tmp.renameTo(f)) throw new java.io.IOException("rename");
    }

    // pages of ZTE Themes: 96 = files in the Theme folder, 1 = installed themes
    void themePage(int type, String title) {
        Intent i = new Intent("zte.mfv.intent.action.beauty.online")
                .setComponent(new ComponentName("com.zte.beautify", "com.zte.beautify.OnlineActivity"))
                .putExtra("Fragment_name", "IndividualFragment").putExtra("Fragment_tag", "BEAUTY_ITEM_LIST")
                .putExtra("bean_type", type).putExtra("bean_title", title).putExtra("from_type", "inner")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        try { startActivity(i); }
        catch (SecurityException e) { toast("No permission yet: install this Game Space version again over itself"); }
        catch (Exception e) { toast(e.getClass().getSimpleName()); }
    }

    // the state of the applied theme's files, then the log with repeated lines folded
    void themeLog() {
        toast("Reading…");
        new Thread(() -> {
            String head = Grant.sh("dumpsys package com.zte.beautify | grep -m1 versionName; cat /data/resource-cache/theme/0_idmap.xml | grep userID; "
                    + "T=$(ls -td /data/resource-cache/theme/*/ | head -1); echo \"## newest: $T\"; ls -ldZ $T $T/overlays; "
                    + "for p in com.android.systemui com.android.settings; do ls -ldZ $T/overlays/$p $T/overlays/$p/*; done; "
                    + "echo '## idmaps'; ls -lZ /data/resource-cache/ | grep -E 'overlays@com.android.(systemui|settings)@'; "
                    + "I=$(ls -t /data/resource-cache/*overlays@com.android.systemui@*idmap | head -1); idmap2 dump --idmap-path $I | head -12; "
                    + "echo '## overlay manager'; cmd overlay list --user 0 | grep -E '(systemui|settings)overLayZTE'");
            String raw = Grant.sh("logcat -d 2>/dev/null | grep -iE 'copyFileAndUnzip|DownloadResHelper|ThemeManagerUtils|ThemeApplyService|ThemeService|SetWallPaperManager|ThemeUtils"
                    + "|OverlayManager|idmap|resources.arsc|asset path|avc.*(theme|resource-cache|resourcecache)|AndroidRuntime.*beautify| E .*(apk|zip|overlay|string pool|RES_)' "
                    + "| grep -vE 'TaskThumbnailView|RecentsView|CLOSE_SYSTEM_DIALOGS|TYPE_SET_DISABLED' | tail -1500");
            java.util.LinkedHashMap<String, int[]> seen = new java.util.LinkedHashMap<>();
            for (String l : raw.split("\n")) {
                String k = l.length() > 19 ? l.substring(19) : l;
                if (k.length() > 330) k = k.substring(0, 330);
                int[] c = seen.get(k);
                if (c == null) seen.put(k, new int[]{1}); else c[0]++;
            }
            java.util.List<String> lines = new java.util.ArrayList<>();
            for (java.util.Map.Entry<String, int[]> e : seen.entrySet()) lines.add((e.getValue()[0] > 1 ? "[x" + e.getValue()[0] + "] " : "") + e.getKey());
            if (lines.size() > 120) lines = lines.subList(lines.size() - 120, lines.size());
            String out = head + "\n\n## log\n" + String.join("\n", lines);
            runOnUiThread(() -> {
                if (isFinishing()) return;
                ((android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(android.content.ClipData.newPlainText("theme", out));
                toast("Log copied");
            });
        }).start();
    }

    String tilesRaw() {
        try { String v = Settings.Secure.getString(getContentResolver(), TILES); if (v != null) return v; }
        catch (Exception ignored) {}
        if (Grant.shizukuRunning() && Grant.shizukuAllowed()) return Grant.sh("settings get secure " + TILES).trim();
        return "";
    }

    List<String> tiles() {
        String v = tilesRaw();
        if ("null".equals(v)) v = null;
        List<String> l = new ArrayList<>();
        if (v != null && !v.isEmpty()) l.addAll(Arrays.asList(v.split(",")));
        return l;
    }

    View row(String title, String sub, String action, boolean active, View.OnClickListener go) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setBackgroundColor(CARD);
        r.setPadding(dp(12), dp(10), dp(10), dp(10));
        LinearLayout tc = new LinearLayout(this);
        tc.setOrientation(LinearLayout.VERTICAL);
        tc.addView(text(title, 15, TEXT, true));
        tc.addView(text(sub, 11, DIM, false));
        r.addView(tc, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView a = text(action, 13, active ? DIM : 0xffffffff, true);
        a.setPadding(dp(12), dp(8), dp(12), dp(8));
        a.setBackgroundColor(active ? 0xff22252b : RED);
        a.setOnClickListener(go);
        r.addView(a);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(6);
        r.setLayoutParams(lp);
        return r;
    }

    void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
}
