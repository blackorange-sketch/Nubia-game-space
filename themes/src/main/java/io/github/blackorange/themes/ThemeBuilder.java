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

    static final class Design {
        String id = "", name = "", author = "Nubia Themes";
        int accent = 0xff00bcd4, tiles = 0; // tiles 0: the accent
        String shape = "";
        final Map<String, byte[]> extra = new LinkedHashMap<>(); // previews, wallpaper
        byte[] shortcut; // png behind the shortcut icons in the panel and Settings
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
                Integer c = t.resolve(v.value, v.night());
                if (c == null || !(known || blue(c) && ours(n))) continue;
                int to = d.tiles != 0 && n.startsWith("mfv_qs_") ? d.tiles : d.accent;
                b.add("color", n, v.config, Arsc.ARGB8, c & 0xff000000 | to & 0xffffff);
            }
        }
        return b;
    }

    static byte[] overlay(String pkg, Arsc.Builder b, Design d) throws IOException {
        Map<String, byte[]> files = new LinkedHashMap<>();
        files.put("AndroidManifest.xml", Arsc.manifest(pkg));
        if (d.shortcut != null && (pkg.equals("com.android.systemui") || pkg.equals("com.android.settings"))) {
            String p = "res/drawable-xxxhdpi-v4/theme_shortcut_bg_settings.png";
            for (int density : new int[]{320, 480, 640}) b.add("drawable", "theme_shortcut_bg_settings", Arsc.config(false, density), p);
            files.put(p, d.shortcut);
        }
        // the widgets shared by all ZTE apps, and the icon shape
        if (pkg.equals("androidzte")) b.add("string", "config_icon_zte", Arsc.config(false, 0), d.shape);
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
            put(z, "description.xml", description(d).getBytes("UTF-8"));
            Arsc.Table zte = apps.get("androidzte");
            put(z, "overlays/androidzte/resources.apk", overlay("androidzte", colors(zte == null ? new Arsc.Table() : zte, "androidzte", d), d));
            for (Map.Entry<String, Arsc.Table> a : apps.entrySet()) {
                if (a.getKey().equals("androidzte")) continue;
                Arsc.Builder b = colors(a.getValue(), a.getKey(), d);
                if (!b.types.isEmpty()) put(z, "overlays/" + a.getKey() + "/resources.apk", overlay(a.getKey(), b, d));
            }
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
