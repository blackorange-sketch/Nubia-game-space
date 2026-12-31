package io.github.blackorange.themes;

import java.io.IOException;
import java.io.OutputStream;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

// A ZTE theme (.zip): description.xml, overlays/<app>/resources.apk, preview/, wallpaper/. What each part must look like was
// found out on MyOS 13.5; the comments say what breaks without it.
final class ThemeBuilder {
    private ThemeBuilder() {}

    // the apps ZTE's own themes recolour: the theme service knows an overlay for these only
    static final String[] APPS = ("cn.nubia.cloud cn.nubia.colorfullight cn.nubia.fan cn.nubia.gif cn.nubia.gifmaker cn.nubia.inspiredwallpaper "
            + "cn.nubia.mifavor.miboard cn.nubia.notepad.preset cn.nubia.touping cn.nubia.videoeditor cn.zte.chargeseparation "
            + "cn.zte.music cn.zte.recorder com.android.bluetooth com.android.calculator2 com.android.calendar "
            + "com.android.camera com.android.cellbroadcastreceiver com.android.contacts com.android.dialer "
            + "com.android.emergency com.android.gallery3d com.android.incallui com.android.messaging com.android.mipop "
            + "com.android.mms com.android.packageinstaller com.android.permissioncontroller com.android.phone "
            + "com.android.providers.downloads.ui com.android.server.telecom com.android.settings "
            + "com.android.settings.intelligence com.android.systemui com.android.ztescreenshot com.dts.dtsxultra "
            + "com.mifavor.callsetting com.quicinc.fmradio com.zte.aigc com.zte.aigeneration com.zte.aliveupdate "
            + "com.zte.beautify com.zte.camera com.zte.cloud com.zte.cn.compass com.zte.cn.doubleapp com.zte.cn.zteshare "
            + "com.zte.convert3d com.zte.faceverify com.zte.fastpair com.zte.fingerprints com.zte.floatassist com.zte.halo.app "
            + "com.zte.heartrate com.zte.heartyservice com.zte.intellitext com.zte.karaokesettings com.zte.kidszone "
            + "com.zte.manual com.zte.mfvkeyguard com.zte.mifavor.launcher com.zte.mifavor.miboard "
            + "com.zte.mifavor.outerscreen.home com.zte.mifavor.suggest com.zte.mifavor.variablewidget com.zte.mifavor.weather "
            + "com.zte.mifavor.zsearch com.zte.mifavorpad.weather com.zte.miracast com.zte.multscr com.zte.powersavemode "
            + "com.zte.presstouch com.zte.retrieve com.zte.screeneffect com.zte.settingseyecare com.zte.skyeye "
            + "com.zte.smartcast com.zte.sports com.zte.storagecleanup com.zte.timestories com.zte.userguide "
            + "com.zte.videoeditor com.zte.videoplayer com.zte.wallet com.zte.wallet.support com.zte.zdm com.zte.zgesture "
            + "com.zte.zsound cuuca.sendfiles.Activity org.zx.AuthComp zte.com.cn.alarmclock zte.com.cn.filer "
            + "zte.com.cn.photoeditor").split(" ");

    // colours that carry the accent in every app, whatever their value there
    private static final Set<String> KNOWN = new HashSet<>(Arrays.asList(("climber_button_end_color climber_button_start_color climber_widget_main_color contacts_index_letter_fc "
            + "contacts_tf_medium_icon docked_divider_background_zte floating_btn_bg_shadow_clock message_bubble_ic "
            + "message_bubble_txt_link message_card_ic message_ic_send_normal message_reminder_txt message_search_ic "
            + "message_textfield_fc message_tf_txt mfv11_zte_blue_color mfv_common_acb_sw_bg_on mfv_common_acb_tf_fc "
            + "mfv_common_actb_ab mfv_common_actb_txt_fc mfv_common_bottom_tab_icons_fc mfv_common_bottom_tab_txt_fc "
            + "mfv_common_btn_txt_default mfv_common_btn_txt_disabled mfv_common_btn_txt_pressed mfv_common_calculator_eq_bg "
            + "mfv_common_cb_on mfv_common_date_time_txt_fc mfv_common_edittxt_bg mfv_common_fab_bg mfv_common_fab_bg_bottom "
            + "mfv_common_fab_bg_shadow mfv_common_fab_bg_top mfv_common_index_letter_fc mfv_common_loading mfv_common_pb "
            + "mfv_common_pb_11_left mfv_common_pb_11_right mfv_common_pb_level_slider_11 mfv_common_pb_tick "
            + "mfv_common_pb_tick_11 mfv_common_rb_on mfv_common_scroll_bar_letter mfv_common_search_matched_txt "
            + "mfv_common_sel_on mfv_common_sel_on_dark mfv_common_spinner mfv_common_spinner_pressed mfv_common_sub_fab_ic "
            + "mfv_common_sw_bg_on mfv_common_text_sel_on mfv_common_tf_fc mfv_edit_backicon_color "
            + "mfv_notification_action_button_color mfv_notification_guts_content_color_selected_blue mfv_pageindicator_current "
            + "mfv_qs_cb_on mfv_qs_cb_on_left mfv_qs_cb_on_right mfv_qs_progressbar_color mfv_qs_tile_bg_circle_on "
            + "mfv_qs_tile_bg_circle_on_left mfv_qs_tile_bg_circle_on_right mfv_settings_mainlist_icon_bg02_bottom_dark "
            + "mfv_settings_mainlist_icon_bg02_top_dark mfv_settings_progressbar_large_light mfv_settings_volume_alarm_left "
            + "mfv_settings_volume_alarm_right mfv_settings_volume_media_left mfv_settings_volume_media_right "
            + "mfv_settings_volume_notification_left mfv_settings_volume_notification_right mfv_settings_volume_ringtone_left "
            + "mfv_settings_volume_ringtone_right mfv_settings_wifi_connected_icon mfv_zte_blue settings_about_card1_bg_color "
            + "settings_about_card1_color settings_display_card1_color settings_dts_card2_color settings_ps_card1_color "
            + "settings_sound_card1_color settings_sound_text_color").split(" ")));
    private static final String[] NOT_OURS = {"google", "material", "mtrl", "m3_", "palette_", "sim_", "abc_", "design_", "browser_actions",
            "gm3", "gm_", "exo_", "facebook", "wechat", "weibo", "qq", "folder_color", "card2", "card3", "card4"};

    // The accent of a black-and-white theme. One grey cannot serve both modes: by day it turns nearly black, at night it stays
    // light enough for a black ground and dark enough for the white text on buttons
    static final int MONO = 0xff8f8f8f;
    static int accent(int a, String name, boolean night) { return a != MONO || night || name.contains("_dark") || name.startsWith("mfv_qs_") ? a : 0xff2b2b2b; }

    static final class Design {
        String id = "", name = "", author = "Nubia Themes";
        int accent = 0xff00bcd4, tiles = 0; // tiles 0: the accent
        String shape = "";
        final Map<String, byte[]> extra = new LinkedHashMap<>(); // previews, wallpaper
        int opacity = 0, dim = -1; // of the panel tiles and of the screen behind them, percent; 0 and -1: as usual
        final Map<String, Integer> sizes = new LinkedHashMap<>(); // see Knobs
        final Map<String, Float> dimens = new LinkedHashMap<>(); // of SystemUI, dp
        String note = "";         // plate of notifications, see NoteLook
        int noteOpacity = 0;
        int[] noteTheme;          // colours of an imported one
        int[] skin;               // how the panel of an imported theme is painted, see Skin
        String volume = "";       // veil of the volume panel, see VolumeLook
        boolean volumeClear;      // no blur under the panel: the screen is seen through it
        int volumeOpacity = 0, slider = 0; // percent; colour of its slider, 0 = the accent
        String clear = "";        // button that clears notifications
        int[] clearTheme;
        int sun = 0;              // the signs on the brightness slider, 0 = as usual
        String panel = "", labelFont = "sans-serif-medium"; // look of the panel tiles, see PanelLook
        String status = "";       // set of status bar icons, "" = the phone's own
        String switches = "";     // look of the on/off switches, "" = the phone's own
        boolean inApps = true;    // icons and buttons inside the system apps too
        Images images;            // recolours pictures; null: xml only
        int rowPlate = 0;         // colour of those plates, 0: each its own
        float plate = -1;         // corner radius of the plates in Settings, dp; -1: leave them round
        int switchOn = 0;         // colour of a switch that is on, 0 = accent
        final Map<String, Map<String, Picture>> pictures = new LinkedHashMap<>(); // app -> drawable -> its new picture
        boolean knobs;            // switch knobs take the accent (on) and grey (off)
        boolean noFace;           // the words of face unlock at the top of the lock screen are invisible
        int rowSign;              // colour of the signs in the list of Settings; 0: white
        boolean windows;          // dialogs, menus, buttons and short messages in the colours of the theme, see Windows
        int[] windowsTheme;
        java.io.File grounds;     // where the pictures lie that go under the screens of apps, see Grounds; null: none
        byte[] shortcut; // png behind the shortcut icons in the panel and Settings
    }

    interface Images { // null: nothing to change
        byte[] recolour(byte[] png, Arsc.Tint t);
        byte[] toggle(String key, String name, byte[] png);
    }

    // the accent in the shade the original blue had: gradients stay gradients
    static int shade(int c, int accent) {
        double[] h = hsv(c), a = hsv(accent);
        double s = Math.min(1, a[1] * Math.min(1.1, h[1] / 0.94)), v = Math.min(1, a[2] * Math.min(1.15, h[2] / 0.97));
        double x = a[0] / 60, k = v * s, m = v - k, y = k * (1 - Math.abs(x % 2 - 1)), r = 0, g = 0, b = 0;
        if (x < 1) { r = k; g = y; } else if (x < 2) { r = y; g = k; } else if (x < 3) { g = k; b = y; } else if (x < 4) { g = y; b = k; } else if (x < 5) { r = y; b = k; } else { r = k; b = y; }
        return c & 0xff000000 | (int) Math.round((r + m) * 255) << 16 | (int) Math.round((g + m) * 255) << 8 | (int) Math.round((b + m) * 255);
    }

    private static double[] hsv(int c) {
        double r = (c >> 16 & 255) / 255.0, g = (c >> 8 & 255) / 255.0, b = (c & 255) / 255.0, max = Math.max(r, Math.max(g, b)), d = max - Math.min(r, Math.min(g, b)), h = 0;
        if (d > 0) h = max == r ? (g - b) / d * 60 : max == g ? 120 + (b - r) / d * 60 : 240 + (r - g) / d * 60;
        return new double[]{h < 0 ? h + 360 : h, max == 0 ? 0 : d / max, max};
    }

    // blues next to ZTE's own: the other ends of its gradients
    private static boolean near(int c) {
        double[] h = hsv(c);
        return c >>> 24 >= 0x18 && h[0] >= 180 && h[0] <= 238 && h[1] > .22 && h[2] > .5;
    }

    private static int mix(int c, int to, double k) {
        int r = 0;
        for (int i = 16; i >= 0; i -= 8) r = r << 8 | (int) Math.round((c >> i & 255) * (1 - k) + to * k);
        return r;
    }

    // ZTE's blue drawn right into the icons, switches and buttons of an app
    static int drawables(Arsc.Table t, Arsc.Builder b, Map<String, byte[]> files, Design d) {
        if (!d.inApps && d.switches.isEmpty() || t.apk.isEmpty()) return 0;
        Arsc.Tint exact = c -> blue(c) ? shade(c, d.accent) : c, wide = c -> near(c) ? shade(c, d.accent) : c;
        Map<String, byte[]> done = new java.util.HashMap<>();
        int n = 0;
        try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(t.apk)) {
            for (Arsc.FileRes f : t.files) {
                boolean xml = f.path.endsWith(".xml"), png = f.path.endsWith(".png");
                boolean toggle = png && !d.switches.isEmpty() && (f.name.equals("btn_switch") || f.name.equals("switch_track_off_bg"));
                if (!toggle && !d.inApps) continue;
                if (!xml && !(png && d.images != null) || !picture(f.name)) continue;
                byte[] r = done.get(f.path);
                if (r == null && !done.containsKey(f.path)) {
                    ZipEntry e = z.getEntry(f.path);
                    if (e != null && e.getSize() > 0 && e.getSize() < (xml ? 200000 : 16000)) try {
                        byte[] in = new byte[(int) e.getSize()];
                        try (java.io.DataInputStream s = new java.io.DataInputStream(z.getInputStream(e))) { s.readFully(in); }
                        if (toggle) r = d.images.toggle(d.switches, f.name, in);
                        else if (png) r = d.images.recolour(in, exact);
                        else if (Arsc.recolour(in, exact) != null) r = Arsc.recolour(in, wide);
                    } catch (IOException | RuntimeException ignored) {} // one odd file must not stop the theme
                    done.put(f.path, r);
                }
                if (r == null) continue;
                files.put(f.path, r);
                b.add(f.type, f.name, f.config, f.path);
                n++;
            }
        } catch (IOException ignored) {}
        return n;
    }

    private static boolean picture(String name) {
        String n = name.toLowerCase(java.util.Locale.ROOT);
        for (String x : NOT_OURS) if (n.contains(x)) return false;
        for (String x : new String[]{"wallpaper", "light_color", "_help", "sud_", "charge_0", "charge_1"}) if (n.contains(x)) return false;
        return true;
    }

    // a png at 640 dpi: 4 pixels per dp
    static final class Picture {
        final byte[] png;
        boolean night;         // for the dark mode only
        int layers = 1;
        final boolean colours; // keep them although the app tints the icon
        Picture(byte[] png, boolean colours) { this.png = png; this.colours = colours; }
    }

    // A file of an overlay can point only to resources of the overlay: any 0x7f… in it is redirected there. The picture itself
    // stands in the place of one never shown on this phone (icons of Vertu, SoftBank, a tablet's pencil), so its name exists
    // in the app as well and the reference holds whichever way the system resolves it
    static final String SPARE = "vertu_.*|signal_cellular_[0-4]_bar_sb.*|pencil_battery_.*|air_clean.*|air_condition.*|airflow_.*|blizzard.*|camerahdr.*"; // the last ones: signs of household devices and of a camera, never referred to

    private static void pictures(Map<String, Picture> m, Arsc.Table t, Arsc.Builder b, Map<String, byte[]> files, Map<String, String> links) {
        Map<String, Integer> variants = new java.util.TreeMap<>();
        for (Arsc.FileRes f : t.files) {
            if (!f.type.equals("drawable")) continue;
            boolean plain = f.config[14] == 0 && f.config[15] == 0 && (f.config[29] & 0x30) == 0;
            Integer n = variants.get(f.name);
            variants.put(f.name, (n == null ? 0 : n) + (plain ? 1 : 100));
        }
        java.util.Iterator<String> spare = variants.keySet().iterator();
        Map<Picture, String> put = new java.util.HashMap<>(); // one picture may serve several icons
        for (Map.Entry<String, Picture> e : m.entrySet()) {
            String n = e.getKey();
            if (!variants.containsKey(n)) continue;
            Picture p = e.getValue();
            if (!p.colours) { b.remove("drawable", n); b.add("drawable", n, Arsc.config(p.night, 640), png(files, n, p)); continue; }
            String id = put.get(p);
            while (id == null && spare.hasNext()) {
                String s = spare.next();
                if (!s.matches(SPARE) || variants.get(s) != 1 || b.has("drawable", s)) continue;
                b.remove("drawable", s);
                b.add("drawable", s, Arsc.config(false, 640), png(files, s, p));
                put.put(p, id = s);
            }
            if (id == null) continue; // no place left: the phone's own icon stays
            String f = "res/drawable/" + n + ".xml";
            links.put(f, p.layers + ":" + id);
            b.remove("drawable", n);
            b.add("drawable", n, Arsc.config(false, 0), f);
        }
    }

    private static String png(Map<String, byte[]> files, String name, Picture p) {
        String f = "res/drawable-xxxhdpi-v4/" + name + ".png";
        files.put(f, p.png);
        return f;
    }

    static boolean ours(String name) {
        String n = name.toLowerCase(java.util.Locale.ROOT);
        if (n.contains("_off")) return false;
        for (String x : NOT_OURS) if (n.contains(x)) return false;
        return true;
    }

    // ZTE's blue and its shades
    static boolean blue(int c) {
        int a = c >>> 24, r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255, max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
        if (a < 0x18 || b != max || max < 0xb0 || (max - min) < 0.55 * max) return false;
        double hue = 240 + 60.0 * (r - g) / (max - min);
        return hue >= 199 && hue <= 217;
    }

    // the overlay's colours for one app: name -> variants to replace. Every variant needs its own: the app's night colour
    // wins over an overlay that has only the day one
    static Arsc.Builder colors(Arsc.Table t, String pkg, Design d) {
        Arsc.Builder b = new Arsc.Builder();
        for (Map.Entry<String, List<Arsc.Variant>> e : t.colors.entrySet()) {
            String n = e.getKey();
            boolean known = KNOWN.contains(n) || n.startsWith("mfvc_primary_main_color");
            for (Arsc.Variant v : e.getValue()) {
                if (d.knobs && (n.equals("mfv_common_sw_on") || n.equals("mfv_common_sw_off"))) {
                    b.add("color", n, v.config, Arsc.ARGB8, n.endsWith("on") ? (d.switchOn != 0 ? d.switchOn : d.accent) | 0xff000000 : 0xff8a9099);
                    continue;
                }
                if (d.switchOn != 0 && (n.equals("mfv_common_sw_bg_on") || n.equals("mfv_common_sw_bg_on_dark"))) { b.add("color", n, v.config, Arsc.ARGB8, d.switchOn); continue; }
                Integer c = t.resolve(v.value, v.night());
                // the second and third tile of a row in Settings (orange, violet): a lighter and a darker accent
                if (c != null && n.matches("settings_[a-z]+_card[23]_(color|bg_color|disable)")) {
                    b.add("color", n, v.config, Arsc.ARGB8, c & 0xff000000 | mix(d.accent, n.contains("card2") ? 255 : 0, n.contains("card2") ? .28 : .24));
                    continue;
                }
                if (c == null || !(known || blue(c) && ours(n))) continue;
                int to = d.tiles != 0 && n.startsWith("mfv_qs_") ? d.tiles : accent(d.accent, n, v.night());
                b.add("color", n, v.config, Arsc.ARGB8, c & 0xff000000 | to & 0xffffff);
                if (to != d.accent && d.accent == MONO && e.getValue().size() == 1) b.add("color", n, Arsc.config(true, 0), Arsc.ARGB8, c & 0xff000000 | MONO & 0xffffff); // the app has one colour for both modes
            }
        }
        return b;
    }

    // null when the theme has nothing for this app
    static byte[] overlay(String pkg, Arsc.Table t, Design d) throws IOException {
        Arsc.Builder b = colors(t, pkg, d);
        Map<String, byte[]> files = new LinkedHashMap<>();
        Map<String, String> links = new LinkedHashMap<>(); // file -> layers:name of the picture it shows
        drawables(t, b, files, d);
        if (pkg.equals("com.android.systemui")) StatusIcons.add(d.status, t, b, files);
        if (pkg.equals("com.android.systemui")) PanelLook.add(d.panel, d.tiles != 0 ? d.tiles : d.accent, d.opacity, d.dim, Knobs.get(d.sizes, "round"), d.sun, d.skin, d.labelFont, t, b, files);
        if (pkg.equals("com.android.systemui")) Knobs.add(d.sizes, b);
        if (pkg.equals("com.android.systemui")) for (Map.Entry<String, Float> e : d.dimens.entrySet()) { b.remove("dimen", e.getKey()); b.add("dimen", e.getKey(), Arsc.config(false, 0), 5, Arsc.dp(e.getValue())); }
        if (pkg.equals("com.android.systemui")) {
            if (d.noFace) b.add("integer", "face_textview_size", Arsc.config(false, 0), 0x10, 0);
            NoteLook.add(d.note, d.noteOpacity, d.accent, d.noteTheme, t, b, files);
            List<Arsc.Variant> player = t.colors.get("media_notification_bg_color_zte"); // by day its text is dark, and themes draw it for the dark panel
            if (d.note.equals(NoteLook.THEME) && Skin.has(d.skin, Skin.PLAYER) && player != null) {
                b.remove("color", "media_notification_bg_color_zte");
                for (Arsc.Variant v : player) b.add("color", "media_notification_bg_color_zte", v.config, Arsc.ARGB8, v.night() ? NoteLook.usable(d.skin[Skin.PLAYER], true) : NoteLook.fill(d.note, d.noteOpacity, d.accent, false, d.noteTheme));
            }
        }
        if (pkg.equals("com.android.systemui")) {
            VolumeLook.add(d.volume, d.volumeOpacity, d.slider, t, b, files);
            if (d.volumeClear) VolumeLook.clear(t, b);
            VolumeLook.button(d.clear, d.accent, d.clearTheme, t, b, files);
        }
        if (d.windows && !pkg.equals("androidzte")) Windows.add(d.windowsTheme, d.accent, t, b, files);
        Grounds.add(d.grounds, pkg, t, b, files, links);
        if (d.pictures.containsKey(pkg)) pictures(d.pictures.get(pkg), t, b, files, links);
        if (pkg.equals("com.android.settings") && d.rowPlate != 0) for (Map.Entry<String, List<Arsc.Variant>> e : t.colors.entrySet()) {
            if (!e.getKey().startsWith("mfv_settings_mainlist_icon_bg")) continue;
            b.remove("color", e.getKey());
            for (Arsc.Variant v : e.getValue()) b.add("color", e.getKey(), v.config, Arsc.ARGB8, d.rowPlate);
        }
        if (pkg.equals("com.android.settings") && d.rowSign != 0 && t.colors.containsKey("mfv_settings_mainlist_icon")) {
            b.remove("color", "mfv_settings_mainlist_icon");
            for (Arsc.Variant v : t.colors.get("mfv_settings_mainlist_icon")) b.add("color", "mfv_settings_mainlist_icon", v.config, Arsc.ARGB8, d.rowSign);
        }
        // the plates of the icons in the list of Settings: 34 dp, round unless told otherwise
        if (pkg.equals("com.android.settings") && d.plate >= 0) for (String c : new String[]{"top_left", "top_right", "bottom_left", "bottom_right"})
            b.add("dimen", "mfv_mainlist_icon_" + c, Arsc.config(false, 0), 5, Math.round(d.plate * 128) << 8 | 0x10 | 1);
        if (b.types.isEmpty() && !pkg.equals("androidzte")) return null;
        files.put("AndroidManifest.xml", Arsc.manifest(pkg));
        if (d.shortcut != null && (pkg.equals("com.android.systemui") || pkg.equals("com.android.settings"))) {
            String p = "res/drawable-xxxhdpi-v4/theme_shortcut_bg_settings.png";
            for (int density : new int[]{320, 480, 640}) b.add("drawable", "theme_shortcut_bg_settings", Arsc.config(false, density), p);
            files.put(p, d.shortcut);
        }
        // the widgets shared by all ZTE apps, and the icon shape
        if (pkg.equals("androidzte")) b.add("string", "config_icon_zte", Arsc.config(false, 0), d.shape);
        for (Map.Entry<String, String> l : links.entrySet()) {
            if (l.getValue().startsWith("rows:")) { files.put(l.getKey(), Grounds.rows(b, l.getValue().substring(5).split(","))); continue; }
            int c = l.getValue().indexOf(':'), n = Integer.parseInt(l.getValue().substring(0, c)), id = b.id("drawable", l.getValue().substring(c + 1));
            files.put(l.getKey(), n == 1 ? Arsc.bitmap(id) : Arsc.layers(id, n));
        }
        files.put("resources.arsc", b.build(pkg + "overLayZTE"));
        java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(o)) {
            for (Map.Entry<String, byte[]> f : files.entrySet()) stored(z, f.getKey(), f.getValue());
        }
        return o.toByteArray();
    }

    // apps: package -> its resources. "androidzte" is a must: only with it does the service open the theme's folder to the apps
    static void write(OutputStream out, Design d, Map<String, Arsc.Table> apps) throws IOException {
        try (ZipOutputStream z = new ZipOutputStream(out)) {
            z.setLevel(1); // most of it is pictures, and the file lives for one apply
            put(z, "description.xml", description(d).getBytes("UTF-8"));
            Arsc.Table zte = apps.get("androidzte");
            put(z, "overlays/androidzte/resources.apk", overlay("androidzte", zte == null ? new Arsc.Table() : zte, d));
            java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(4);
            try {
                Map<String, java.util.concurrent.Future<byte[]>> l = new LinkedHashMap<>();
                for (Map.Entry<String, Arsc.Table> a : apps.entrySet()) if (!a.getKey().equals("androidzte")) l.put(a.getKey(), pool.submit(() -> overlay(a.getKey(), a.getValue(), d)));
                for (Map.Entry<String, java.util.concurrent.Future<byte[]>> a : l.entrySet()) {
                    byte[] o = a.getValue().get();
                    if (o != null) put(z, "overlays/" + a.getKey() + "/resources.apk", o);
                }
            } catch (InterruptedException | java.util.concurrent.ExecutionException e) { throw new IOException(e.getCause() != null ? e.getCause() : e); }
            finally { pool.shutdownNow(); }
            for (Map.Entry<String, byte[]> e : d.extra.entrySet()) put(z, e.getKey(), e.getValue());
        }
    }

    // recompiled: without it the theme app strips the overlays; LockScreenWallpaperType: without it it refuses to apply
    static String description(Design d) {
        String[][] items = {{"id", d.id}, {"LockScreenWallpaperType", "1"}, {"label-en", d.name}, {"label-zh-rCN", d.name},
                {"intro-en", d.author}, {"intro-zh-rCN", d.author}, {"author", d.author}, {"Theme Version", "13.0.1"}, {"recompiled", "true"}};
        StringBuilder s = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<root>\n");
        for (String[] i : items) s.append("  <item key=\"").append(i[0]).append("\" value=\"").append(esc(i[1])).append("\"/>\n");
        return s.append("</root>\n").toString();
    }

    private static String esc(String s) { return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;"); }

    private static void put(ZipOutputStream z, String name, byte[] b) throws IOException {
        z.putNextEntry(new ZipEntry(name));
        z.write(b);
        z.closeEntry();
    }

    private static void stored(ZipOutputStream z, String name, byte[] b) throws IOException {
        ZipEntry e = new ZipEntry(name);
        CRC32 c = new CRC32();
        c.update(b);
        e.setMethod(ZipEntry.STORED);
        e.setSize(b.length);
        e.setCompressedSize(b.length);
        e.setCrc(c.getValue());
        z.putNextEntry(e);
        z.write(b);
        z.closeEntry();
    }
}
