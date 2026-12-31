package io.github.blackorange.themes;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;

import java.io.File;
import java.util.LinkedHashMap;
import java.util.Map;

// The smaller signs of an imported theme: the rest of the status bar, the volume panel, the navigation bar, the buttons of the
// panel. SystemUI tints all of them but the buttons, so only their outline is taken, in white
final class Extras {
    private Extras() {}

    // Xiaomi's name -> file kept here; for two sources of one file the first in this list wins
    static final String[][] FILES = {
            {"stat_sys_alarm", "stat_x_alarm"}, {"stat_sys_data_bluetooth", "stat_x_bt"}, {"stat_sys_data_bluetooth_connected", "stat_x_btc"}, {"stat_sys_gps_on", "stat_x_gps"},
            {"stat_sys_headset", "stat_x_mic"}, {"stat_sys_headset_without_mic", "stat_x_phones"}, {"stat_sys_nfc", "stat_x_nfc"}, {"stat_sys_quiet_mode", "stat_x_zen"},
            {"stat_sys_ringer_silent", "stat_x_silent"}, {"stat_sys_ringer_vibrate", "stat_x_vibrate"}, {"stat_sys_signal_flightmode", "stat_x_plane"},
            {"stat_sys_vpn_ic", "stat_x_vpn"}, {"stat_sys_vpn", "stat_x_vpn_wide"}, {"stat_sys_wifi_ap_on", "stat_x_ap"},
            {"ic_miui_volume_alarm", "vol_alarm"}, {"ic_miui_volume_alarm_mute", "vol_alarm_off"}, {"ic_miui_volume_ringer", "vol_bell"}, {"ic_miui_volume_ringer_mute", "vol_bell_off"},
            {"ic_miui_volume_media", "vol_media"}, {"ic_miui_volume_media_mute", "vol_media_off"}, {"ic_miui_volume_headset", "vol_wired"},
            {"ic_sysbar_back", "nav_back"}, {"ic_sysbar_home", "nav_home"}, {"ic_sysbar_recent", "nav_recent"}, {"ic_sysbar_back_ime", "nav_ime"},
            {"notifications_clear_all", "btn_x"}, {"qs_control_tiles_edit", "btn_edit"}, {"qs_control_settings", "btn_gear"}, {"ic_cc_qs_settings", "btn_gear2"}};

    static String file(String name) { for (String[] f : FILES) if (f[0].equals(name)) return f[1]; return null; }

    // white, as opaque as it gets; null: nothing there, or a picture in colours that has no outline to speak of
    private static Bitmap load(File dir, String... names) {
        for (String n : names) {
            File f = new File(dir, n + ".png");
            Bitmap b = f.exists() ? BitmapFactory.decodeFile(f.getPath()) : null;
            if (b == null || b.getWidth() < 12 || b.getHeight() < 12 || Pictures.blank(b) || Pictures.coloured(b)) continue;
            int w = b.getWidth(), h = b.getHeight(), top = 1;
            int[] p = new int[w * h];
            b.getPixels(p, 0, w, 0, 0, w, h);
            for (int x : p) top = Math.max(top, x >>> 24);
            for (int i = 0; i < p.length; i++) p[i] = Math.min(255, (p[i] >>> 24) * 255 / top) << 24 | 0xffffff;
            Bitmap o = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            o.setPixels(p, 0, w, 0, 0, w, h);
            return o;
        }
        return null;
    }

    // null: a plain sign
    private static Bitmap full(File dir, String n) {
        File f = new File(dir, n + ".png");
        Bitmap b = f.exists() ? BitmapFactory.decodeFile(f.getPath()) : null;
        return b == null || b.getWidth() < 12 || b.getHeight() < 12 || !Pictures.own(b) ? null : b;
    }

    static boolean has(File dir, String prefix) {
        for (String[] f : FILES) if (f[1].startsWith(prefix) && load(dir, f[1]) != null) return true;
        return false;
    }

    // the sign inside "to" of a field; everything in quarters of a dp
    private static Bitmap fit(Bitmap b, int w, int h, float l, float t, float r, float d, float most) {
        Rect q = Pictures.box(b);
        Bitmap o = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        float bw = q.right - q.left, bh = q.bottom - q.top, k = Math.min(Math.min((r - l) / bw, (d - t) / bh), most);
        float x = (l + r - bw * k) / 2, y = (t + d - bh * k) / 2;
        new Canvas(o).drawBitmap(b, q, new RectF(x, y, x + bw * k, y + bh * k), new Paint(Paint.FILTER_BITMAP_FLAG));
        return o;
    }

    private static Bitmap fit(Bitmap b, int w, int h, float l, float t, float r, float d) { return fit(b, w, h, l, t, r, d, 1000); }

    private static void put(Map<String, ThemeBuilder.Picture> m, Bitmap b, String... names) {
        ThemeBuilder.Picture p = new ThemeBuilder.Picture(Icons.png(b), false);
        for (String n : names) m.put(n, p);
    }

    // ---- the rest of the status bar: a field of 14 dp

    static void status(File dir, Map<String, ThemeBuilder.Picture> m) {
        String[][] all = {{"alarm", "stat_sys_alarm_mfv", "stat_sys_alarm_dim_mfv"}, {"gps", "stat_sys_location_mfv"}, {"nfc", "stat_sys_nfc", "nfc_card"}, {"zen", "stat_sys_dnd_mfv", "do_not_disturb_statusbar"},
                {"silent", "stat_sys_ringer_silent_mfv"}, {"vibrate", "stat_sys_ringer_vibrate_mfv"}, {"plane", "stat_sys_airplane_mode_mfv"}, {"bt", "stat_sys_data_bluetooth_mfv"}, {"btc", "stat_sys_data_bluetooth_connected_mfv"},
                {"mic", "stat_sys_headset_mic_mfv"}, {"phones", "stat_sys_headset_mfv"}, {"vpn", "stat_sys_vpn_ic", "stat_sys_vpn_ic_mfv", "stat_sys_branded_vpn", "stat_sys_branded_vpn_mfv"}, {"ap", "wifi_tethering", "wifi6_tethering", "stat_sys_hotspot_mfv"}};
        for (String[] a : all) {
            Bitmap b = load(dir, "stat_x_" + a[0]);
            if (b == null && a[0].equals("mic")) b = load(dir, "stat_x_phones");
            if (b == null && a[0].equals("phones")) b = load(dir, "stat_x_mic");
            if (b == null && a[0].equals("vpn")) b = load(dir, "stat_x_vpn_wide");
            if (b != null) put(m, fit(b, 56, 56, 2, 5, 54, 51), java.util.Arrays.copyOfRange(a, 1, a.length));
        }
        // headphones that report their charge: the same sign and a column beside it
        Bitmap b = load(dir, "stat_x_btc", "stat_x_bt");
        if (b != null) for (int i = 0; i <= 5; i++) {
            Bitmap o = fit(b, 64, 56, 1, 5, 43, 51);
            Canvas c = new Canvas(o);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(0x59ffffff);
            c.drawRoundRect(new RectF(48, 8, 57, 48), 4, 4, p);
            p.setColor(0xffffffff);
            if (i > 0) c.drawRoundRect(new RectF(48, 48 - 8 * i, 57, 48), 4, 4, p);
            put(m, o, "bluetooth_connected_battery_" + i);
        }
        // the number of guests stands beside the sign of the access point
        b = load(dir, "stat_x_ap");
        if (b != null) for (int i = 1; i <= 10; i++) {
            Bitmap o = fit(b, i > 9 ? 80 : 68, 56, 1, 5, 43, 51);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(0xffffffff);
            p.setTextSize(32);
            p.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            new Canvas(o).drawText(String.valueOf(i), 46, 39, p);
            put(m, o, "wifi_tethering_" + i, "wifi6_tethering_" + i);
        }
    }

    // ---- volume panel: 24 dp

    static boolean hasVolume(File dir) { return load(dir, "vol_bell", "vol_alarm", "vol_media", "qs_mute_off", "stat_x_alarm") != null; }

    // A picture that ends an animation stands for the state it leads to. The torch and the like are not here, see Pictures
    static void volume(File dir, Map<String, ThemeBuilder.Picture> m) {
        Bitmap bell = load(dir, "vol_bell", "qs_mute_off"), mute = load(dir, "vol_bell_off", "qs_mute_on"), shake = load(dir, "qs_vibrate_on"), alarm = load(dir, "vol_alarm", "stat_x_alarm"), quiet = load(dir, "vol_alarm_off"),
                media = load(dir, "vol_media"), still = load(dir, "vol_media_off"), wired = load(dir, "vol_wired", "stat_x_phones");
        if (bell == null && alarm == null) return;
        if (bell == null) bell = own(BELL); // beside solid signs the phone's thin bell looks foreign
        if (bell != null) {
            put(m, big(bell), "ic_volume_ringer_mfv", "ringer_mute_on", "ringer_vibration_on", "notificationsoff_on");
            put(m, mute != null ? big(mute) : struck(big(bell)), "ic_volume_ringer_mute_mfv", "ringer_on_mute", "ringer_vibration_mute", "vibration_notificationsoff");
        }
        put(m, shake != null ? big(shake) : own(SHAKE), "ic_volume_ringer_vibrate_mfv", "ringer_on_vibration", "ringer_mute_vibration", "notifications_vibration");
        if (alarm != null) {
            put(m, big(alarm), "alarm_on_off");
            put(m, quiet != null ? big(quiet) : struck(big(alarm)), "alarm_off_on");
        }
        // Xiaomi draws the note in code and has no slider for notifications: ours are solid like its other signs
        put(m, media != null ? big(media) : own(NOTE), "audiotrack_on_off");
        put(m, still != null ? big(still) : struck(media != null ? big(media) : own(NOTE)), "audiotrack_off_on");
        put(m, own(TALK), "sms_on_off");
        put(m, struck(own(TALK)), "sms_off_on");
        if (wired != null) put(m, big(wired), "volume_wired");
    }

    private static final int NOTE = 0, TALK = 1, SHAKE = 2, BELL = 3;

    private static Bitmap own(int what) {
        Bitmap b = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), l = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xffffffff);
        l.setColor(0xffffffff);
        l.setStyle(Paint.Style.STROKE);
        l.setStrokeWidth(6);
        l.setStrokeCap(Paint.Cap.ROUND);
        l.setStrokeJoin(Paint.Join.ROUND);
        android.graphics.Path a = new android.graphics.Path();
        if (what == NOTE) {
            c.drawCircle(25, 73, 13, p);
            c.drawCircle(69, 65, 13, p);
            a.moveTo(31, 24); a.lineTo(82, 14); a.lineTo(82, 28); a.lineTo(31, 38); a.close();
            c.drawPath(a, p);
            c.drawRoundRect(new RectF(31, 24, 38, 74), 2, 2, p);
            c.drawRoundRect(new RectF(75, 14, 82, 66), 2, 2, p);
        } else if (what == BELL) {
            a.moveTo(48, 10);
            a.cubicTo(66, 10, 74, 24, 74, 40); a.lineTo(74, 56); a.lineTo(84, 68); a.lineTo(84, 73); a.lineTo(12, 73); a.lineTo(12, 68); a.lineTo(22, 56); a.lineTo(22, 40);
            a.cubicTo(22, 24, 30, 10, 48, 10); a.close();
            c.drawPath(a, p);
            c.drawRoundRect(new RectF(38, 78, 58, 87), 4.5f, 4.5f, p);
        } else if (what == TALK) {
            c.drawRoundRect(new RectF(10, 13, 86, 73), 27, 27, p);
            a.moveTo(24, 62); a.lineTo(24, 86); a.lineTo(48, 70); a.close();
            c.drawPath(a, p);
            int[] q = new int[96 * 96];
            b.getPixels(q, 0, 96, 0, 0, 96, 96);
            for (int i = 0; i < q.length; i++) for (int x = 30; x <= 66; x += 18) { // three dots cut out
                float d = (float) Math.hypot(i % 96 + .5f - x, i / 96 + .5f - 43);
                if (d < 6) q[i] = Math.round((q[i] >>> 24) * Math.max(0, d - 5)) << 24 | 0xffffff;
            }
            b.setPixels(q, 0, 96, 0, 0, 96, 96);
        } else {
            c.drawRoundRect(new RectF(31, 14, 65, 82), 9, 9, p);
            for (int s = -1; s <= 1; s += 2) {
                a.moveTo(48 + s * 28, 32); a.lineTo(48 + s * 36, 40); a.lineTo(48 + s * 28, 48); a.lineTo(48 + s * 36, 56); a.lineTo(48 + s * 28, 64);
            }
            c.drawPath(a, l);
        }
        return b;
    }

    private static Bitmap big(Bitmap b) { return fit(b, 96, 96, 9, 9, 87, 87); }

    // crossed out: a gap along the line, so that it shows on a solid sign
    private static Bitmap struck(Bitmap b) {
        int w = b.getWidth(), h = b.getHeight();
        int[] p = new int[w * h];
        b.getPixels(p, 0, w, 0, 0, w, h);
        float ax = 14, ay = 14, len = 68 * 1.4142f;
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            float along = Math.max(0, Math.min(len, (x - ax + y - ay) * .70711f)), dx = x - ax - along * .70711f, dy = y - ay - along * .70711f, d = (float) Math.sqrt(dx * dx + dy * dy);
            float line = Math.max(0, Math.min(1, 4 - d)), gap = x - y > 0 ? Math.max(0, Math.min(1, 10 - d)) : 0;
            float a = Math.max((p[y * w + x] >>> 24) / 255f * (1 - gap), line);
            p[y * w + x] = Math.round(255 * a) << 24 | 0xffffff;
        }
        Bitmap o = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        o.setPixels(p, 0, w, 0, 0, w, h);
        return o;
    }

    // ---- navigation bar: 18 dp, all in one scale as they were drawn

    static void bar(File dir, Map<String, ThemeBuilder.Picture> m) {
        String[] from = {"nav_back", "nav_home", "nav_recent", "nav_ime"}, to = {"mfv_ic_sysbar_back", "mfv_ic_sysbar_home", "mfv_ic_sysbar_recent", "mfv_ic_sysbar_back_ime"};
        Bitmap[] b = new Bitmap[4];
        float most = 1;
        for (int i = 0; i < 4; i++) { b[i] = load(dir, from[i]); if (b[i] != null) { Rect r = Pictures.box(b[i]); most = Math.max(most, Math.max(r.right - r.left, r.bottom - r.top)); } }
        for (int i = 0; i < 4; i++) if (b[i] != null) put(m, fit(b[i], 72, 72, 6, 6, 66, 66, 60 / most), to[i]);
    }

    // ---- buttons of the panel

    static void buttons(File dir, Map<String, ThemeBuilder.Picture> m) {
        Bitmap x = load(dir, "btn_x"), edit = load(dir, "btn_edit"), gear = load(dir, "btn_gear", "btn_gear2");
        if (x != null) put(m, fit(x, 56, 56, 4, 4, 52, 52), "zte_status_bar_notification_section_header_clear_btn"); // shown in 14 dp, not scaled
        // the phone paints these two white; buttons drawn in full must keep their colours
        Bitmap e = full(dir, "btn_edit"), g = full(dir, "btn_gear");
        if (g == null && !new File(dir, "btn_gear.png").exists()) g = full(dir, "btn_gear2");
        if (e != null) m.put("quick_footer_edit", new ThemeBuilder.Picture(Icons.png(fit(e, 120, 120, 24, 24, 96, 96)), true)); else if (edit != null) put(m, fit(edit, 120, 120, 30, 30, 90, 90), "quick_footer_edit");
        if (g != null) m.put("quick_footer_settings", new ThemeBuilder.Picture(Icons.png(fit(g, 120, 120, 24, 24, 96, 96)), true)); else if (gear != null) put(m, fit(gear, 120, 120, 27, 27, 93, 93), "quick_footer_settings");
    }

    // The two round buttons at the bottom of the lock screen (home controls, wallet). The phone paints the circle in the ground colour of
    // its own palette, white here, and the sign on it nearly black: the circle takes the theme's colour, light enough for that sign
    static void corners(int accent, Map<String, ThemeBuilder.Picture> m) {
        int c = accent | 0xff000000;
        for (int i = 0; i < 10 && bright(c) < .19f; i++) c = Tone.mix(c, 0xffffffff, .1f);
        Bitmap b = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(c);
        new Canvas(b).drawCircle(96, 96, 95.5f, p);
        m.put("keyguard_bottom_affordance_bg", new ThemeBuilder.Picture(Icons.png(b), true));
    }

    // relative luminance
    private static float bright(int c) {
        double s = 0;
        double[] k = {.2126, .7152, .0722};
        for (int i = 0; i < 3; i++) { double v = (c >> 16 - 8 * i & 255) / 255.0; s += k[i] * (v <= .04045 ? v / 12.92 : Math.pow((v + .055) / 1.055, 2.4)); }
        return (float) s;
    }

    // for the preview on the page of the app: volume (bell, muted bell, alarm), navigation (back, home, recent), buttons (x, edit, gear)
    static Bitmap[] sample(File dir) {
        Bitmap bell = load(dir, "vol_bell", "qs_mute_off"), alarm = load(dir, "vol_alarm", "stat_x_alarm");
        Bitmap[] r = new Bitmap[9], n = {load(dir, "nav_back"), load(dir, "nav_home"), load(dir, "nav_recent")};
        if (bell == null && alarm != null) bell = own(BELL);
        if (bell != null) r[0] = big(bell);
        if (alarm != null) r[2] = big(alarm);
        float most = 1;
        for (Bitmap b : n) if (b != null) { Rect q = Pictures.box(b); most = Math.max(most, Math.max(q.right - q.left, q.bottom - q.top)); }
        for (int i = 0; i < 3; i++) if (n[i] != null) r[3 + i] = fit(n[i], 72, 72, 6, 6, 66, 66, 60 / most);
        Bitmap x = load(dir, "btn_x"), edit = load(dir, "btn_edit"), gear = load(dir, "btn_gear", "btn_gear2");
        if (x != null) r[6] = fit(x, 56, 56, 4, 4, 52, 52);
        if (edit != null) r[7] = fit(edit, 120, 120, 30, 30, 90, 90);
        if (gear != null) r[8] = fit(gear, 120, 120, 27, 27, 93, 93);
        return r;
    }

    // the rest of the status bar, in a row
    static Bitmap[] row(File dir) {
        java.util.List<Bitmap> l = new java.util.ArrayList<>();
        for (String n : new String[]{"alarm", "btc", "silent", "gps"}) { Bitmap b = load(dir, "stat_x_" + n); if (b != null && l.size() < 3) l.add(fit(b, 56, 56, 2, 5, 54, 51)); }
        return l.toArray(new Bitmap[0]);
    }
}
