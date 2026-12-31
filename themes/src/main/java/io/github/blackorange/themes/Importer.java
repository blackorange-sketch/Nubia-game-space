package io.github.blackorange.themes;

import io.github.blackorange.themekit.Maml;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// Takes what can live on this phone out of a theme made for another one: app icons, wallpapers, the accent, a picture for the
// always-on display. Xiaomi .mtz, Huawei/Honor .hwt, Oppo/Realme .theme and ZTE/Nubia themes are all zips with zips inside, so
// one reader looks for the same things in each. Nothing is written under a name taken from the archive except checked package names.
final class Importer {
    static final int MAX_FILE = 48 << 20;
    static final long MAX_ALL = 900L << 20;

    String title = "";
    int icons, accent, switchOn; // colours: 0 = the theme names none
    int tileSign;               // colour of the signs on its white panel tiles, 0: the tiles are not white
    int[] note;                 // plate of its notifications, see NoteLook
    int[] clear;                // fill and edge of its button that clears notifications
    int noteCorner, sun;        // corners in tenths of a dp; colour of the signs on the brightness slider
    int tileOpacity;            // of those tiles, percent
    private boolean whiteTiles;
    int[] skin;                 // how its panel is painted, null: it does not say
    private final int[] drawn = new int[Skin.PARTS], from = new int[Skin.PARTS]; // from: which source each part came from, the higher the better
    private int trackColour, levelColour, veilColour, volumeAccent, anySign, plain;
    boolean mono;               // a black-and-white theme: its accent is grey on purpose
    private boolean named, grey, clearNight;
    private int sign;
    int panel;                  // icons of the panel
    int status, settings;       // status bar pictures and icons of Settings found
    private final File parts;   // pictures for the status bar and Settings
    private final Map<String, java.util.TreeMap<Integer, byte[]>> films = new HashMap<>(); // numbered pictures of the always-on display
    private final Map<String, java.util.TreeMap<Integer, byte[]>> locks = new HashMap<>(); // the same of the lock screen
    private final Map<String, Map<String, byte[]>> digits = new java.util.TreeMap<>(); // of its lock screen clock, by folder
    boolean clock;              // digits found
    private long lockBytes;
    int film;                   // frames for the wallpaper that moves from the lock screen to the home screen
    boolean home, lock, aod, aodGif;
    String font = "";           // name of the font found
    private int fontRank;
    private long total;
    private final File dir;     // of the imported icons
    private final Map<String, File> spots;
    private final Set<String> installed;
    private final Map<Integer, Double> colours = new HashMap<>();
    private final Map<String, Integer> size = new HashMap<>(); // icon name -> side of the picture kept so far
    private int homeRank, lockRank, aodArea;

    // the same app under the names other makers give it
    private static final String[][] SAME = {
            {"com.android.settings"},
            {"com.android.camera", "com.zte.camera", "com.huawei.camera", "com.hihonor.camera", "com.oppo.camera", "com.oplus.camera", "com.android.camera2", "com.google.android.GoogleCamera"},
            {"com.android.gallery3d", "com.miui.gallery", "com.coloros.gallery3d", "com.hihonor.photos", "com.huawei.photos", "com.vivo.gallery", "com.google.android.apps.photos"},
            {"zte.com.cn.alarmclock", "com.android.deskclock", "com.google.android.deskclock", "com.coloros.alarmclock", "com.huawei.deskclock"},
            {"com.zte.mifavor.weather", "com.miui.weather2", "com.huawei.android.totemweather", "com.coloros.weather2", "com.coloros.weather", "com.vivo.weather"},
            {"zte.com.cn.filer", "cn.nubia.filebrowser", "com.android.fileexplorer", "com.mi.android.globalFileexplorer", "com.huawei.filemanager", "com.huawei.hidisk", "com.coloros.filemanager", "com.google.android.documentsui", "com.android.documentsui", "com.google.android.apps.nbu.files"},
            {"cn.zte.recorder", "com.android.soundrecorder", "com.coloros.soundrecorder"},
            {"com.android.calculator2", "com.miui.calculator", "com.google.android.calculator", "com.coloros.calculator", "com.huawei.calculator"},
            {"cn.nubia.notepad.preset", "com.miui.notes", "com.example.android.notepad", "com.huawei.notepad", "com.coloros.note", "com.nearme.note", "com.google.android.keep"},
            {"cn.zte.music", "com.miui.player", "com.android.mediacenter", "com.huawei.music", "com.heytap.music", "com.oppo.music"},
            {"com.zte.videoplayer", "com.miui.video", "com.miui.videoplayer", "com.huawei.himovie", "com.heytap.yoli"},
            {"com.zte.heartyservice", "com.miui.securitycenter", "com.huawei.systemmanager", "com.coloros.phonemanager"},
            {"com.zte.beautify", "com.android.thememanager", "com.huawei.android.thememanager", "com.heytap.themestore", "com.nearme.themespace"},
            {"com.zte.cn.compass", "com.miui.compass", "com.huawei.compass", "com.coloros.compass2"},
            {"com.android.messaging", "com.android.mms", "com.google.android.apps.messaging"},
            {"com.android.calendar", "com.google.android.calendar", "com.coloros.calendar"},
            {"com.android.dialer", "com.google.android.dialer", "com.android.phone", "com.android.contacts.activities.TwelveKeyDialer", "com.android.contacts.activities.DialtactsActivity"},
            {"com.android.contacts", "com.google.android.contacts", "com.android.contacts.activities.PeopleActivity"},
            {"com.android.chrome", "com.android.browser", "com.huawei.browser", "com.heytap.browser", "com.ume.browser"},
            {"com.android.vending", "com.xiaomi.market", "com.xiaomi.mipicks", "com.huawei.appmarket", "com.heytap.market", "zte.com.market"},
            {"com.google.android.gm", "com.android.email", "com.huawei.email"},
            {"com.zte.cn.zteshare", "com.xiaomi.midrop"},
            {"com.quicinc.fmradio", "com.miui.fm", "com.android.fmradio"},
            {"cn.nubia.gamelauncher", "com.xiaomi.gamecenter", "com.coloros.gamespaceui", "com.miui.securityadd"},
            {"io.github.blackorange.gamespace"}
    };

    // package of a changed build -> the app it is made of
    private static final String[][] BUILDS = {
            {"(?i).*youtube\\.?music.*|.*\\.ytmusic.*", "com.google.android.apps.youtube.music"},
            {"(?i).*youtube.*", "com.google.android.youtube"},
            {"(?i).*(instagram|instander|instapro).*|com\\.insta(gold|flow|ultra)?\\..*", "com.instagram.android"},
            {"(?i).*(telegram|nekogram|nekox|plusmessenger).*", "org.telegram.messenger"},
            {"(?i).*(whatsapp|fmwhats|gbwhats).*", "com.whatsapp"},
            {"(?i).*tiktok.*|com\\.zhiliaoapp\\..*", "com.zhiliaoapp.musically", "com.ss.android.ugc.trill"},
            {"(?i).*spotify.*", "com.spotify.music"},
            {"(?i)(app|com)\\.(revanced|rvx|morphe)\\..*reddit.*", "com.reddit.frontpage"}
    };

    private final Grounds.Finder grounds = new Grounds.Finder();
    private final Windows.Finder windows = new Windows.Finder();

    // spots: "home", "lock", "aod", "aodgif" -> where to put the found picture
    Importer(File dir, File parts, Map<String, File> spots, Set<String> installed) { this.dir = dir; this.parts = parts; this.spots = spots; this.installed = installed; }

    void read(InputStream in) throws IOException {
        byte[] head = new byte[2];
        java.io.PushbackInputStream p = new java.io.PushbackInputStream(in, 2);
        int n = p.read(head);
        if (n > 0) p.unread(head, 0, n);
        if (n < 2 || head[0] != 'P' || head[1] != 'K') throw new IOException("not a theme archive");
        walk(p, "", 0);
        aliases();
        film();
        clock();
        mono = grey && !named;
        accent = mono ? ThemeBuilder.MONO : strongest(); // stray reds of warnings are not its accent
        if (mono) switchOn = 0;
        skin();
        grounds.write(parts);
        windows.write(parts);
        if (whiteTiles) tileSign = sign;
        borrowed();
    }

    // Many themes leave the blue Xiaomi's own system has in the lists of colours and paint only the pictures: then those tell the accent
    private static final int[] XIAOMI = {0xff0d84ff, 0xff3482ff, 0xff277af7, 0xff3482fe, 0xff0099ff, 0xff2196f3};
    private void borrowed() {
        boolean stock = accent == 0;
        for (int c : XIAOMI) stock |= Tone.dist(accent, c) < .07f;
        if (!stock || mono) return;
        for (int c : new int[]{drawn[Skin.LEFT], drawn[Skin.LEVEL_EDGE], drawn[Skin.LEVEL_A], volumeAccent}) {
            if (c >>> 24 < 0x50 || Tone.vivid(c) < .4f || Tone.dist(c, 0xff0d84ff) < .3f) continue;
            float[] v = new float[3];
            Color.colorToHSV(c, v);
            accent = Color.HSVToColor(new float[]{v[0], v[1], Math.max(.78f, v[2])});
            if (Tone.dist(switchOn, 0xff0d84ff) < .07f) switchOn = 0;
            return;
        }
    }

    // The scripts that draw the lock screen, the moving wallpaper and the clock are kept whole, each file under a name of our own
    private static final Pattern SCRIPT = Pattern.compile("(?:.*/)?(?:(lockscreen|lockstyle)/advance|(miwallpaper)|(clock_2x4))/(.+\\.(?:png|jpe?g|webp|xml|ttf|otf|ttc))");
    private long scripts;

    private byte[] script(String name, InputStream z) throws IOException {
        Matcher m = SCRIPT.matcher(name);
        String to = !m.matches() ? null : m.group(1) != null ? "scriptlock" : m.group(2) != null ? "scripthome" : "scriptclock";
        if (to == null || !spots.containsKey(to) || name.matches("(?i).*[./]bak$|.*/(music|notice)/.*")) return null;
        byte[] b = bytes(z);
        if (b == null || (scripts += b.length) > 220L << 20) return b == null ? new byte[0] : b;
        File d = spots.get(to);
        d.mkdirs();
        write(new File(d, Maml.name(m.group(4))), b);
        return b;
    }

    private void walk(InputStream in, String at, int depth) throws IOException {
        Zips.each(in, MAX_ALL, (e, z0) -> {
            String name = at + e.getName(), low = name.toLowerCase(Locale.ROOT);
            byte[] kept = script(name, z0);
            if (kept != null && kept.length == 0) return;
            if (kept != null) total -= kept.length; // it is read once more below
            InputStream z = kept == null ? z0 : new java.io.ByteArrayInputStream(kept);
            boolean image = low.endsWith(".png") || low.endsWith(".jpg") || low.endsWith(".jpeg") || low.endsWith(".webp") || low.endsWith(".gif");
            boolean xml = low.endsWith(".xml");
            if (low.endsWith(".ttf") || low.endsWith(".otf") || low.endsWith(".ttc")) {
                byte[] b = bytes(z);
                if (low.matches("(.*/)?(aod|lockscreen|lockstyle)/.*")) { if (b != null && faces.size() < 12) faces.put(low.substring(low.lastIndexOf('/') + 1), b); } // of a clock, not of the whole phone
                else font(low, b);
                return;
            }
            java.util.regex.Matcher s = SOUND.matcher(low);
            if (s.matches()) { // for the page of sounds: 1, 2, 4 are the system's numbers of the three kinds
                byte[] b = bytes(z);
                if (b != null) write(new File(parts, "sound_" + (s.group(2).equals("ringtone") ? 1 : s.group(2).equals("notification") ? 2 : 4) + "." + s.group(3)), b);
                return;
            }
            if (!image && !xml && low.lastIndexOf('.') > low.lastIndexOf('/') && !low.endsWith(".zip") && !inner(low)) return;
            if (!image && !xml) { // a zip inside goes through a file: icon packs of 100 MB do not fit into memory
                byte[] h = new byte[2];
                java.io.PushbackInputStream p = new java.io.PushbackInputStream(z, 2);
                int n = p.read(h);
                if (n == 1) n += Math.max(0, p.read(h, 1, 1));
                if (n > 0) p.unread(h, 0, n);
                if (depth < 3 && n == 2 && h[0] == 'P' && h[1] == 'K') walk(p, name + "/", depth + 1);
                return;
            }
            byte[] b = bytes(z);
            if (b == null) return;
            if (xml) text(name, low, b);
            else image(name, low, b);
        });
    }

    // Xiaomi keeps the main font under the name of the one it replaces, Roboto-Regular.ttf
    private void font(String low, byte[] b) throws IOException {
        if (b == null || !spots.containsKey("font")) return;
        try {
            Fonts.Face f = Fonts.face(b);
            int rank = (low.contains("roboto-regular") || low.contains("misans") || low.contains("milan") ? 4 : low.contains("regular") ? 3 : low.contains("clock") || low.contains("number") ? 1 : 2) * (Fonts.has(b, "Aa") ? 1 : 0);
            if (f.italic || rank <= fontRank) return;
            fontRank = rank;
            font = f.name.isEmpty() ? "font" : f.name;
            write(spots.get("font"), b);
        } catch (IOException ignored) {} // not a font after all
    }

    // parts are named after packages: "com.android.systemui" is a zip without an extension
    private static boolean inner(String low) { return low.matches("(.*/)?(com|cn|org|zte|net|miui)\\.[a-z0-9._]+"); }

    private byte[] bytes(InputStream in) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] buf = new byte[65536];
        for (int n; (n = in.read(buf)) > 0; ) {
            total += n;
            if (total > MAX_ALL) throw new IOException("the theme is too large");
            if (o.size() + n <= MAX_FILE) o.write(buf, 0, n); else return null; // the next entry skips the rest
        }
        return o.toByteArray();
    }

    // ---- pictures

    private static final Pattern SOUND = Pattern.compile("(.*/)?ringtones?/(ringtone|notification|alarm)\\.(mp3|ogg|wav|m4a|aac|flac)");
    private static final Pattern PKG = Pattern.compile("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+");

    private void image(String name, String low, byte[] b) throws IOException {
        if (low.contains("preview") || low.contains("thumbnail")) return;
        if (low.matches("(.*/)?(miwallpaper|clock_2x4)/.*")) return; // parts of a script
        String file = name.substring(name.lastIndexOf('/') + 1), base = file.substring(0, file.lastIndexOf('.')), lb = base.toLowerCase(Locale.ROOT);
        if (low.matches("(.*/)?icons?(_cur\\.zip)?/.*")) {
            if (low.contains("fancy_icons/") || low.contains("animating_icons/")) return; // pieces of moving icons
            if (lb.matches("(icon|theme)_?(mask|bg|background|border|pattern|mask_icon|bg_icon.*)\\w*")) {
                String k = lb.contains("mask") ? "-mask" : lb.contains("bg") || lb.contains("background") ? "-plate" : lb.contains("border") ? "-border" : null;
                if (k != null && !new File(dir, k + ".png").exists()) keep(b, new File(dir, k + ".png"), 1024);
                return;
            }
            String pkg = PKG.matcher(base).matches() ? base : fromUnderscores(base);
            if (pkg != null) icon(pkg, b);
            return;
        }
        if (low.endsWith(".png") && !low.contains("systemui")) { grounds.picture(low, lb.replace(".9", ""), b); windows.picture(low, lb.replace(".9", ""), b); }
        if (low.contains("com.android.systemui/") && lb.equals("notification_item_bg.9")) { plate(low, b); return; }
        if (low.contains("systemui") && low.endsWith(".png") && lb.equals("btn_clear_all") && low.contains("nightmode/")) { button(low, b); return; }
        if (low.contains("systemui") && low.endsWith(".png")) panel(low, lb.replace(".9", ""), b);
        if (low.contains("com.miui.home/") && low.endsWith(".png") && desk(low, lb.replace(".9", ""), b)) return;
        if (low.contains("nightmode/")) return;
        boolean ui = low.contains("systemui");
        if (ui && low.endsWith(".png") && lb.matches("stat_sys_signal_[0-5]|stat_sys_wifi_signal_[0-4]|stat_sys_battery")) { write(new File(parts, lb + ".png"), b); status++; return; }
        String extra = ui && low.endsWith(".png") ? Extras.file(lb) : null;
        if (extra != null) { // the same picture may come several times; the largest one stays
            File f = new File(parts, extra + ".png");
            if (!f.exists() || size(MainActivity.bytes(f))[0] < size(b)[0]) write(f, b);
            return;
        }
        if (ui && low.endsWith(".png") && lb.equals("btn_clear_all")) { button(low, b); return; }
        if (ui && low.endsWith(".png") && lb.matches("ic_cc_qs_[a-z_]+_(on|off)")) {
            File f = new File(parts, "qs_" + lb.substring(9) + ".png");
            if (!f.exists() && size(b)[0] >= 24) { write(f, b); panel++; }
            return;
        }
        if (ui && low.endsWith(".png") && !low.endsWith(".9.png") && lb.equals("qs_background_enabled")) {
            write(new File(parts, "tile.png"), b); return; }
        if (low.contains("com.android.settings/") && low.endsWith(".png")) {
            for (int i = 0; i < SETTINGS.length; i++) for (int k = 1; k < SETTINGS[i].length; k++) {
                if (!lb.equals(SETTINGS[i][k])) continue;
                Integer had = settingRank.get(i);
                if (had != null && had <= k) continue;
                if (had == null) settings++;
                settingRank.put(i, k);
                keep(b, new File(parts, "set_" + SETTINGS[i][0] + ".png"), 272);
            }
            return;
        }
        if (low.contains("com.miui.aod/")) return; // the settings of the always-on display, not its picture
        if (low.contains("aod/") || low.contains("/aod")) {
            Matcher f = FILM.matcher(lb);
            if (f.matches() && !low.endsWith(".gif")) {
                String k = at(name) + f.group(1);
                java.util.TreeMap<Integer, byte[]> t = films.get(k);
                if (t == null) films.put(k, t = new java.util.TreeMap<>());
                if (t.size() < 200) t.put(Integer.parseInt(f.group(2)), b);
                return;
            }
            int[] s = size(b);
            if (s[0] >= 300 && s[1] >= 200 && s[0] * s[1] > aodArea && (low.endsWith(".gif") || !flat(b))) {
                aodArea = s[0] * s[1];
                aodGif = low.endsWith(".gif");
                if (aodGif) write(spots.get("aodgif"), b); else keep(b, spots.get("aod"), 1440);
                aod = true;
            }
            return;
        }
        if ((low.contains("lockstyle/") || low.contains("lockscreen/")) && low.contains("advance/") && lb.matches("time_([0-9]|dot)")) {
            Map<String, byte[]> t = digits.get(at(low));
            if (t == null) digits.put(at(low), t = new HashMap<>());
            t.put(lb.substring(5), b);
            return;
        }
        if ((low.contains("lockstyle/") || low.contains("lockscreen/")) && low.contains("advance/")) {
            Matcher f = FILM.matcher(lb);
            if (!f.matches() || low.endsWith(".gif") || lockBytes + b.length > 80 << 20) return;
            int[] s = size(b);
            if (s[0] < 360 || s[1] < 360) return;
            String k = at(name) + f.group(1);
            java.util.TreeMap<Integer, byte[]> t = locks.get(k);
            if (t == null) locks.put(k, t = new java.util.TreeMap<>());
            if (t.size() < 240) { t.put(Integer.parseInt(f.group(2)), b); lockBytes += b.length; }
            return;
        }
        if (!low.contains("wallpaper") || low.endsWith(".gif")) return;
        int[] s = size(b);
        if (s[0] < 540 || s[1] < 900) return;
        boolean l = low.contains("lock") || low.contains("keyguard");
        int rank = (lb.contains("default") || lb.endsWith("_0") || lb.equals("wallpaper1") ? 2 : 1) + (low.contains("com.") ? 0 : 1);
        if (l && rank > lockRank) { lockRank = rank; lock = jpeg(b, spots.get("lock")); }
        else if (!l && rank > homeRank) { homeRank = rank; home = jpeg(b, spots.get("home")); }
    }

    // what Xiaomi's launcher draws itself: for a launcher that asks for it, see ShareProvider. The home screen lies on a picture, so
    // the night variant, made for light text, wins
    private static final String[][] DESK = {{"folder_background", "folder"}, {"folder_content_bg", "folder_open"}, {"folder_content_bg_dark", "folder_open"}, {"hotseat_background", "dock"}, {"hotseat_bg", "dock"},
            {"workspace_seekpoint_highlight", "dot_on"}, {"workspace_seekpoint_normal", "dot_off"}, {"icon_search_light", "search"}};
    private final Set<String> deskNight = new HashSet<>();
    private boolean desk(String low, String n, byte[] b) throws IOException {
        for (String[] k : DESK) if (k[0].equals(n)) {
            int[] s = size(b);
            boolean night = low.contains("nightmode/");
            if (s[0] < 8 || s[1] < 8 || !night && deskNight.contains(k[1])) return true;
            Bitmap m = decode(b, 4000);
            if (m == null || Pictures.blank(m)) return true;
            if (night) deskNight.add(k[1]);
            write(new File(parts, "home_" + k[1] + ".png"), b);
            return true;
        }
        return false;
    }

    // an even plate laid under the text of a clock: nothing to show by itself
    private static boolean flat(byte[] b) {
        Bitmap m = decode(b, 200);
        if (m == null) return true;
        int w = m.getWidth(), h = m.getHeight(), first = m.getPixel(w / 2, h / 2), odd = 0, all = 0;
        for (int y = h / 10; y < h - h / 10; y += 3) for (int x = w / 10; x < w - w / 10; x += 3) { all++; int c = m.getPixel(x, y); if (Math.abs((c >>> 24) - (first >>> 24)) > 40 || Tone.dist(c, first) > .06f) odd++; }
        m.recycle();
        return odd < all * .02f;
    }

    // HyperOS draws the panel from the plugin, and the panel is always dark: such pictures win
    private void panel(String low, String n, byte[] b) {
        int part = n.equals("qs_background_enabled") ? Skin.LEFT : n.equals("toggle_slider_background") ? Skin.TRACK : n.equals("toggle_slider_progress_background") ? Skin.LEVEL_A
                : n.equals("media_player_background") ? Skin.PLAYER : n.matches("miui_volume_expand_background(_cc)?") ? Skin.VEIL : -1, old = 0;
        if (part < 0) { // the names of MIUI 11 and 12
            old = 10;
            part = n.matches("ic_cc_qs_bg_active(_normal)?|ic_qs_bg_enabled") ? Skin.LEFT : n.matches("(qs_control_)?brightness_toggle_bg") ? Skin.TRACK : n.matches("(qs_control_)?brightness_toggle_progress_bg") ? Skin.LEVEL_A
                    : n.equals("miui_volume_dialog_background") ? Skin.VEIL : -1;
        }
        if (part < 0) return;
        if (part == Skin.LEFT && old > 0 && !low.contains("nightmode/") && !new File(parts, "tile.png").exists()) try { write(new File(parts, "tile.png"), b); } catch (IOException ignored) {}
        int rank = 11 - old + (low.contains("systemui.plugin/") ? 2 : 0) + (low.contains("nightmode/") ? 1 : 0);
        if (rank < from[part]) return;
        int[] c = null;
        Bitmap m = decode(b, 4000);
        if (m != null) {
            int w = m.getWidth(), h = m.getHeight();
            int[] p = new int[w * h];
            m.getPixels(p, 0, w, 0, 0, w, h);
            m.recycle();
            c = Skin.paint(p, w, h, scale(low));
        }
        if (c == null) return;
        from[part] = rank;
        boolean ring = c[Skin.RING] != 0;
        if (part == Skin.LEFT) {
            float k = ring ? .55f : 1; // a ring cannot be drawn there: its colours fill the tile, lighter
            drawn[Skin.LEFT] = Skin.fade(c[0], k); drawn[Skin.RIGHT] = Skin.fade(c[1], k); drawn[Skin.ROUND] = c[5];
        } else if (part == Skin.TRACK) { drawn[Skin.TRACK] = ring ? 0x01000000 : c[0]; drawn[Skin.TRACK_EDGE] = c[2]; drawn[Skin.TRACK_WIDTH] = c[3]; }
        else if (part == Skin.LEVEL_A) {
            drawn[Skin.LEVEL_A] = ring ? 0 : c[0]; drawn[Skin.LEVEL_B] = ring ? 0 : c[1];
            drawn[Skin.LEVEL_EDGE] = ring ? c[0] : c[2]; drawn[Skin.LEVEL_WIDTH] = ring ? 40 : c[3];
        } else drawn[part] = ring ? 0 : c[0];
    }

    private void skin() {
        if (drawn[Skin.TRACK] == 0) drawn[Skin.TRACK] = trackColour;
        if (drawn[Skin.LEVEL_A] == 0 && drawn[Skin.LEVEL_EDGE] == 0) drawn[Skin.LEVEL_A] = levelColour;
        if (drawn[Skin.LEFT] == 0 && plain >>> 24 > 0x20) drawn[Skin.LEFT] = drawn[Skin.RIGHT] = plain;
        if (drawn[Skin.VEIL] == 0) drawn[Skin.VEIL] = veilColour;
        drawn[Skin.SLIDER] = volumeAccent;
        int l = drawn[Skin.LEFT];
        if (l != 0) {
            drawn[Skin.SIGN] = Skin.seen(anySign, drawn[Skin.RIGHT]) ? Skin.readable(anySign, l) : Skin.readable(0, l);
            whiteTiles = l >>> 24 > 0x70 && Tone.light(l) > .85f && Tone.light(drawn[Skin.RIGHT]) > .85f; // pictures win over the names of colours
            if (whiteTiles && sign == 0) sign = accent != 0 ? accent : 0xff303136;
            if (whiteTiles) tileOpacity = Math.round((l >>> 24) / 2.55f);
        }
        for (int x : drawn) if (x != 0) skin = drawn;
    }

    private static float scale(String low) { return low.contains("xxxhdpi") ? 4 : low.contains("xxhdpi") ? 3 : low.contains("nxhdpi") || low.contains("440dpi") ? 2.75f : low.contains("xhdpi") ? 2 : 3; }

    private static int[] card(String low, byte[] b) {
        Bitmap m = decode(b, 4000);
        if (m == null) return null;
        int w = m.getWidth(), h = m.getHeight();
        int[] p = new int[w * h];
        m.getPixels(p, 0, w, 0, 0, w, h);
        m.recycle();
        return NoteLook.card(p, w, h, scale(low));
    }

    // its text is white here, so the field stays dark or see-through
    private void button(String low, byte[] b) {
        boolean night = low.contains("nightmode/"); // the panel is dark, so the night one suits it better
        int[] c = clear != null && (clearNight || !night) ? null : card(low, b);
        if (c == null) return;
        clearNight = night;
        clear = new int[]{c[0] >>> 24 < 20 ? 0x1fffffff : NoteLook.usable(c[0], true), c[1]};
    }

    private void plate(String low, byte[] b) throws IOException {
        int[] c = card(low, b);
        if (c == null) return;
        boolean night = low.contains("nightmode/");
        int fill = NoteLook.usable(c[0], night);
        if (fill == 0) return;
        if (note == null) note = new int[NoteLook.PARTS];
        if (c[1] == 0 && note[night ? 3 : 1] != 0) return; // the same plate for another density, without its edge
        note[night ? 2 : 0] = fill;
        note[night ? 3 : 1] = c[1] == 0 ? 0 : Math.min(255, Math.round((c[1] >>> 24) * 255 / 216f)) << 24 | c[1] & 0xffffff;
        if (c[2] > 0) note[4] = c[2];
        noteCorner = c[3];
    }

    private static final Pattern FILM = Pattern.compile("(.*?)_?(\\d{1,4})");
    private static String at(String name) { return name.substring(0, name.lastIndexOf('/') + 1); }

    // rows of ZTE's Settings and what Xiaomi calls the same icons, best first
    private static final String[][] SETTINGS = {
            {"settings_signal_wifi_4_bar", "ic_wifi_settings"}, {"settings_bluetooth", "ic_bluetooth_settings"}, {"settings_data", "ic_settings_dualsim", "ic_portable_wlan_hotspot_settings"},
            {"settings_phonelink", "ic_device_connection", "ic_interconnection"}, {"settings_change_skin", "ic_wallpaper_settings", "ic_miui_home_settings"}, {"settings_brightness_medium", "ic_display_settings"},
            {"settings_sms", "ic_notification_center"}, {"settings_volume_up", "ic_sound_settings"}, {"settings_lock", "ic_unlock_set_settings", "ic_security_settings_settings"},
            {"settings_app_manager", "ic_system_app_settings"}, {"settings_perm_device_info", "ic_my_device"}, {"settings_info", "ic_other_advanced_settings"},
            {"settings_privacy_lock", "ic_privacy_protection", "ic_privacy_settings", "ic_set_privacy"}, {"settings_perm_identity", "ic_account_settings", "xiaomi_account"},
            {"settings_place", "ic_location_settings", "ic_location_info_settings"},
            {"settings_battery", "ic_battery_settings", "ic_battery"}, {"settings_change_image", "ic_miui_home_settings", "ic_launcher_settings"}, {"settings_google", "ic_google_settings"},
            {"settings_sos_sms", "ic_settings_safety_emergency"}, {"settings_ai", "ic_hyper_ai", "ic_ai_services"}, {"settings_hourglass_in", "ic_app_timer", "ic_google_wellbeing"}, {"settings_well_being", "ic_google_wellbeing", "ic_app_timer"}};
    private final Map<Integer, Integer> settingRank = new HashMap<>();

    // the longest series of numbered pictures becomes a gif: ZTE's always-on display plays those, Xiaomi's scripts it cannot
    private void film() throws IOException {
        java.util.TreeMap<Integer, byte[]> best = null, most = null;
        for (java.util.TreeMap<Integer, byte[]> t : locks.values()) if (t.size() >= 40 && (most == null || t.size() > most.size())) most = t;
        locks.clear();
        for (java.util.TreeMap<Integer, byte[]> t : films.values()) {
            int[] s = size(t.lastEntry().getValue());
            if (s[0] < 150 || s[1] < 150) continue; // digits of a clock
            if (best == null || t.size() > best.size()) best = t;
        }
        films.clear();
        if (most == null && best != null && best.size() >= 12) most = best;
        if (most != null && spots.containsKey("film")) {
            File d = spots.get("film");
            d.mkdirs();
            for (byte[] b : most.values()) write(new File(d, String.format(Locale.ROOT, "%03d", film++)), b);
        }
        int[] full = most == null ? null : size(most.lastEntry().getValue());
        if (best == null && !aod && full != null && full[1] < full[0] * 1.6f) best = most; // full-screen ones are effects of the fingerprint sensor; no always-on display of its own: the lock screen's animation suits it too
        if (best == null) return;
        if (best.size() < 8) {
            if (!aod && digits.isEmpty()) { keep(best.lastEntry().getValue(), spots.get("aod"), 1440); aod = true; }
            return;
        }
        java.util.List<byte[]> l = new java.util.ArrayList<>(best.values());
        int[] s = size(l.get(0));
        float k = Math.min(1, Math.min(720f / s[0], 400f / s[1]));
        int w = Math.max(1, Math.round(s[0] * k)), h = Math.max(1, Math.round(s[1] * k)), n = Math.min(40, l.size());
        int[][] px = new int[n][];
        int[] hist = new int[32768];
        for (int i = 0; i < n; i++) {
            Bitmap f = decode(l.get(n == 1 ? 0 : Math.round(i * (l.size() - 1f) / (n - 1))), 4000), m = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(m);
            c.drawColor(0xff000000);
            if (f != null) { c.drawBitmap(f, null, new Rect(0, 0, w, h), new Paint(Paint.FILTER_BITMAP_FLAG)); f.recycle(); }
            px[i] = new int[w * h];
            m.getPixels(px[i], 0, w, 0, 0, w, h);
            m.recycle();
            for (int c1 : px[i]) hist[Gif.key(c1)]++;
        }
        try (OutputStream o = new java.io.BufferedOutputStream(new FileOutputStream(spots.get("aodgif")))) {
            Gif g = new Gif(o, w, h, hist);
            int step = Math.max(3, Math.min(10, Math.round(l.size() * 100f / 30 / n))); // the originals run at about 30 frames a second
            for (int[] f : px) g.frame(f, step);
            g.end();
        }
        aod = aodGif = true;
    }

    // a theme may have several sets; the one for dark wallpapers and, if it is there, the one for light ones
    private void clock() throws IOException {
        pictures();
        if (!clock) written();
        faces.clear();
    }

    // no pictures of digits, but the clock names its font: they are written with it
    private void written() throws IOException {
        byte[] b = null;
        for (String n : clockFonts) if (b == null) b = faces.get(n);
        if (b == null) return;
        File f = new File(parts, "clock.font");
        write(f, b);
        try {
            if (!Fonts.has(b, "0189")) return;
            android.graphics.Typeface t = Digits.face(f);
            for (int i = 0; i <= Digits.DOT; i++) {
                ByteArrayOutputStream o = new ByteArrayOutputStream();
                Digits.write(i == Digits.DOT ? ":" : String.valueOf(i), t, 0xffffffff).compress(Bitmap.CompressFormat.PNG, 100, o);
                write(new File(parts, "digit_" + (i == Digits.DOT ? "dot" : i) + ".png"), o.toByteArray());
            }
            clock = true;
        } catch (IOException ignored) {} // not a font after all
        finally { f.delete(); }
    }

    private final Map<String, byte[]> faces = new HashMap<>();
    private final java.util.LinkedHashSet<String> clockFonts = new java.util.LinkedHashSet<>();
    boolean aodTurns; // its always-on display is a dial turned by a script: a still picture of it would be a stopped clock
    private static final Pattern TIME = Pattern.compile("<DateTime\\b[^>]*>"), FONT = Pattern.compile("\\bfontPath=\"([^\"]+)\""), TURN = Pattern.compile("<Image\\b[^>]*\\brotation=\"[^\"]*#(minute|hour|second|time)");

    private void script(String low, String s) {
        if (TURN.matcher(s).find() && low.matches("(.*/)?aod/.*")) aodTurns = true;
        for (Matcher m = TIME.matcher(s); m.find(); ) {
            if (!m.group().matches("(?s).*\\bformat=\"[^\"]*[Hhkm].*")) continue;
            Matcher f = FONT.matcher(m.group());
            if (f.find()) clockFonts.add(f.group(1).substring(f.group(1).lastIndexOf('/') + 1).toLowerCase(Locale.ROOT));
        }
    }

    private void pictures() throws IOException {
        Map<String, byte[]> light = null, dark = null;
        int best = -1;
        for (Map.Entry<String, Map<String, byte[]>> e : digits.entrySet()) {
            Map<String, byte[]> m = e.getValue();
            boolean all = true;
            for (int i = 0; i < 10; i++) all &= m.containsKey(String.valueOf(i));
            if (!all) continue;
            boolean d = e.getKey().endsWith("/dark/");
            if (d && dark == null) dark = m;
            int rank = e.getKey().endsWith("/light/") ? 2 : d ? 0 : 1;
            if (rank > best) { best = rank; light = m; }
        }
        digits.clear();
        if (light == null) return;
        for (Map.Entry<String, byte[]> e : light.entrySet()) keep(e.getValue(), new File(parts, "digit_" + e.getKey() + ".png"), 1024);
        if (dark != null && dark != light) for (Map.Entry<String, byte[]> e : dark.entrySet()) keep(e.getValue(), new File(parts, "digit_d" + e.getKey() + ".png"), 1024);
        clock = true;
    }

    // ZTE writes com_android_settings-com_android_settings_Settings
    private String fromUnderscores(String base) {
        String p = base.contains("-") ? base.substring(0, base.indexOf('-')) : base;
        for (String i : installed) if (i.replace('.', '_').equals(p)) return i;
        return null;
    }

    private final Set<String> wanted = new HashSet<>();
    private void icon(String pkg, byte[] b) throws IOException {
        if (wanted.isEmpty()) { wanted.addAll(installed); for (String[] g : SAME) wanted.addAll(java.util.Arrays.asList(g)); }
        if (!wanted.contains(pkg)) return; // icon packs have thousands
        int[] s = size(b);
        if (s[0] < 40 || s[1] < 40) return;
        Integer had = size.get(pkg);
        if (had != null && had >= s[0]) return; // the same icon in several densities: the largest
        if (keep(b, new File(dir, pkg + ".png"), Icons.SIZE * 2)) size.put(pkg, s[0]);
    }

    private static int[] size(byte[] b) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(b, 0, b.length, o);
        return new int[]{o.outWidth, o.outHeight};
    }

    private static Bitmap decode(byte[] b, int max) {
        int[] s = size(b);
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inScaled = false;
        for (o.inSampleSize = 1; Math.min(s[0], s[1]) / (o.inSampleSize * 2) >= max; ) o.inSampleSize *= 2;
        return BitmapFactory.decodeByteArray(b, 0, b.length, o);
    }

    private static boolean keep(byte[] b, File to, int max) throws IOException {
        Bitmap m = decode(b, max);
        if (m == null) return false;
        try (OutputStream o = new FileOutputStream(to)) { m.compress(Bitmap.CompressFormat.PNG, 100, o); }
        m.recycle();
        return true;
    }

    private static boolean jpeg(byte[] b, File to) throws IOException {
        Bitmap m = decode(b, 1440);
        if (m == null) return false;
        try (OutputStream o = new FileOutputStream(to)) { m.compress(Bitmap.CompressFormat.JPEG, 94, o); }
        m.recycle();
        return true;
    }

    private static void write(File f, byte[] b) throws IOException { try (OutputStream o = new FileOutputStream(f)) { o.write(b); } }

    // an app of this phone without a picture takes the one of its counterpart
    private void aliases() throws IOException {
        Map<String, String> from = new LinkedHashMap<>();
        for (String[] g : SAME) {
            String have = null;
            for (String p : g) if (have == null && new File(dir, p + ".png").exists()) have = p;
            if (have != null) for (String p : g) if (installed.contains(p) && !new File(dir, p + ".png").exists()) from.put(p, have);
        }
        // changed builds of well-known apps live under names of their own
        for (String p : installed) if (!new File(dir, p + ".png").exists() && !from.containsKey(p)) for (String[] g : BUILDS)
            if (p.matches(g[0])) { for (int i = 1; i < g.length; i++) if (!from.containsKey(p) && new File(dir, g[i] + ".png").exists()) from.put(p, g[i]); break; }
        for (Map.Entry<String, String> e : from.entrySet()) write(new File(dir, e.getKey() + ".png"), MainActivity.bytes(new File(dir, e.getValue() + ".png")));
        File[] l = dir.listFiles();
        if (l == null) return;
        for (File f : l) {
            String n = f.getName().replace(".png", "");
            if (n.startsWith("-")) continue;
            if (installed.contains(n)) icons++; else f.delete(); // icons of apps that are not here
        }
    }

    // ---- colours and the name

    private static final Pattern COLOUR = Pattern.compile("<color\\s+name=\"([^\"]+)\"\\s*>\\s*#([0-9a-fA-F]{6}|[0-9a-fA-F]{8})\\s*</color>");
    private static final Pattern TITLE = Pattern.compile("<(title|name|title-en|name-en)(?:\\s[^>]*)?>\\s*(?:<!\\[CDATA\\[)?([^<]{1,60}?)\\s*(?:\\]\\]>)?\\s*</");
    private static final Pattern FIT = Pattern.compile("fromX=\"0(?:\\.0+)?\"\\s+fromY=\"0(?:\\.0+)?\"\\s+toX=\"(-?[0-9.]+)\"");
    private static final Pattern ITEM = Pattern.compile("key=\"label-en\"\\s+value=\"([^\"]{1,60})\"");

    private void text(String name, String low, byte[] b) throws IOException {
        if (b.length > 4 << 20) return;
        String s = new String(b, "UTF-8");
        if (low.endsWith("description.xml") && title.isEmpty()) {
            Matcher m = TITLE.matcher(s), i = ITEM.matcher(s);
            if (i.find()) title = i.group(1).trim(); else if (m.find()) title = m.group(2).trim();
        }
        if (low.matches("(.*/)?(aod|lockscreen|lockstyle)/.*manifest\\.xml")) script(low, s);
        windows.text(low, s);
        if (low.endsWith("theme_fallback.xml")) { grounds.lent(low, s); return; }
        if (low.endsWith("icons/transform_config.xml")) {
            Matcher m = FIT.matcher(s);
            if (m.find()) write(new File(dir, "-fit"), m.group(1).getBytes("UTF-8"));
            return;
        }
        if (!low.contains("systemui") && !low.contains("settings") && !low.contains("framework") && !low.contains("theme_values") && !low.endsWith("theme.xml")) return;
        for (Matcher m = COLOUR.matcher(s); m.find(); ) {
            String n = m.group(1).toLowerCase(Locale.ROOT), h = m.group(2);
            int c = (int) Long.parseLong(h, 16);
            if (h.length() == 6) c |= 0xff000000;
            if (n.equals("toggle_slider_icon_color") && sun == 0 && !low.contains("nightmode/")) sun = c | 0xff000000;
            if (low.contains("systemui")) switch (n) { // the plugin and the night mode come last and win
                case "toggle_slider_progress_background_color": trackColour = c; break;
                case "toggle_slider_progress_color": levelColour = c; break;
                case "miui_volume_bg_color": veilColour = c; break;
                case "miui_volume_color_accent": volumeAccent = c | 0xff000000; break;
                case "qs_icon_enabled_color": anySign = c | 0xff000000; break;
                case "qs_enabled_color": plain = c; break;
            }
            if (n.equals("qs_enabled_color") && tileOpacity == 0) tileOpacity = Math.round((c >>> 24) / 2.55f);
            if (n.equals("qs_enabled_color") || n.equals("qs_card_enabled_color")) whiteTiles |= c >>> 24 > 0xa0 && Tone.light(c) > .85f;
            if (n.equals("qs_icon_enabled_color") && sign == 0 && Tone.light(c) < .75f) sign = c | 0xff000000;
            if (c >>> 24 < 0x60) continue;
            if (n.equals("miuix_color_blue_light_primary_default")) { if (Tone.vivid(c) < .08f) grey = true; else named = true; }
            float[] v = new float[3];
            Color.colorToHSV(c, v);
            if (v[1] < .28f || v[2] < .35f) continue;
            if (n.matches("miuix_appcompat_sliding_button_bar_on(_light)?") && switchOn == 0) { switchOn = c | 0xff000000; continue; }
            double w = n.equals("miuix_color_blue_light_primary_default") ? 200 : 1; // the accent of new MIUI and HyperOS
            if (w < 100 && n.matches(".*(accent|primary|highlight|checked|enabled|active|_on(_|$)|slid|progress|theme_color|selected).*")) w = 6;
            if (n.matches(".*(warn|error|delete|red|battery_low|danger|call_end|disabled|_off).*")) w = .2;
            c |= 0xff000000;
            Double had = colours.get(c);
            colours.put(c, (had == null ? 0 : had) + w);
        }
    }

    // colours close to each other count together
    private int strongest() {
        int best = 0;
        double top = 0;
        for (int c : colours.keySet()) {
            double w = 0;
            for (Map.Entry<Integer, Double> e : colours.entrySet()) if (Icons.dist(c, e.getKey()) < .1f) w += e.getValue();
            w += colours.get(c) * .5;
            if (w > top) { top = w; best = c; }
        }
        return best;
    }

    // the most frequent lively colour of a picture, for themes that name none; 0: a grey picture
    static int accentOf(Bitmap b) {
        double[] sum = new double[36];
        float[][] at = new float[36][3];
        float[] v = new float[3];
        for (int y = 0; y < 60; y++) for (int x = 0; x < 30; x++) {
            Color.colorToHSV(b.getPixel(x * b.getWidth() / 30, y * b.getHeight() / 60), v);
            if (v[1] < .25f || v[2] < .25f) continue;
            int i = Math.min(35, (int) (v[0] / 10));
            double w = v[1] * v[2];
            sum[i] += w;
            at[i][0] += w * v[0]; at[i][1] += w * v[1]; at[i][2] += w * v[2];
        }
        int k = 0;
        for (int i = 1; i < 36; i++) if (sum[i] > sum[k]) k = i;
        if (sum[k] < 20) return 0;
        for (int j = 0; j < 3; j++) at[k][j] /= sum[k];
        return Color.HSVToColor(new float[]{at[k][0], Math.max(.55f, at[k][1]), Math.max(.7f, at[k][2])});
    }

    // the lively colours of a picture, the most frequent first, no two alike
    static int[] palette(Bitmap b) {
        double[] sum = new double[24];
        float[][] at = new float[24][3];
        float[] v = new float[3];
        for (int y = 0; y < 96; y++) for (int x = 0; x < 48; x++) {
            Color.colorToHSV(b.getPixel(x * b.getWidth() / 48, y * b.getHeight() / 96), v);
            if (v[1] < .22f || v[2] < .22f) continue;
            int i = Math.min(23, (int) (v[0] / 15));
            double w = v[1] * v[2];
            sum[i] += w;
            at[i][0] += w * v[0]; at[i][1] += w * v[1]; at[i][2] += w * v[2];
        }
        java.util.List<Integer> l = new java.util.ArrayList<>();
        while (l.size() < 6) {
            int k = 0;
            for (int i = 1; i < 24; i++) if (sum[i] > sum[k]) k = i;
            if (sum[k] < 12) break;
            int c = Color.HSVToColor(new float[]{(float) (at[k][0] / sum[k]), Math.max(.5f, (float) (at[k][1] / sum[k])), Math.max(.72f, (float) (at[k][2] / sum[k]))});
            sum[k] = 0;
            boolean near = false;
            for (int o : l) if (Icons.dist(o, c) < .13f) near = true;
            if (!near) l.add(c);
        }
        int[] r = new int[l.size()];
        for (int i = 0; i < r.length; i++) r[i] = l.get(i);
        return r;
    }

    // an app the theme has no icon for: its own icon on the theme's plate, cut by the theme's mask. null: the theme has no plate
    static Bitmap onPlate(File dir, Bitmap icon) {
        File plate = new File(dir, "-plate.png"), mask = new File(dir, "-mask.png"), border = new File(dir, "-border.png");
        if (!plate.exists() && !mask.exists()) return null;
        int s = Icons.SIZE;
        Bitmap b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888), top = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b), t = new Canvas(top);
        Paint p = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
        Rect all = new Rect(0, 0, s, s);
        Bitmap bg = plate.exists() ? BitmapFactory.decodeFile(plate.getPath()) : null;
        if (bg != null && Pictures.blank(bg)) bg = null; // some themes hide the plate this way
        if (bg != null) c.drawBitmap(bg, null, all, p);
        Bitmap cut = mask.exists() ? BitmapFactory.decodeFile(mask.getPath()) : null;
        // transform_config.xml tells where the icon goes on a field of 90; the mask cuts the icon, not the plate
        float fit = bg != null ? 13 : cut != null ? edge(cut) * 90 : 0; // without a plate the icon fills the mask
        try { fit = Float.parseFloat(new String(MainActivity.bytes(new File(dir, "-fit")), "UTF-8")); } catch (Exception ignored) {}
        int m = Math.round(s * Math.max(-8, Math.min(30, fit)) / 90);
        t.drawBitmap(icon, null, new Rect(m, m, s - m, s - m), p);
        if (cut != null) {
            p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
            t.drawBitmap(cut, null, all, p);
            p.setXfermode(null);
        }
        c.drawBitmap(top, null, all, p);
        Bitmap rim = border.exists() ? BitmapFactory.decodeFile(border.getPath()) : null;
        if (rim != null) c.drawBitmap(rim, null, all, p);
        return b;
    }

    // the empty edge of a picture, as a share of its side
    private static float edge(Bitmap b) {
        int w = b.getWidth(), h = b.getHeight(), e = w / 4;
        for (int y = 0; y < h; y += 2) for (int x = 0; x < e; x++) if (b.getPixel(x, y) >>> 24 > 128) e = x;
        return e / (float) w;
    }

    // a theme without a plate that shrinks other icons into a small spot expects Xiaomi to draw the rest
    static boolean poorPlate(File dir) {
        if (new File(dir, "-plate.png").exists()) return false;
        Bitmap rim = BitmapFactory.decodeFile(new File(dir, "-border.png").getPath()); // a real frame is as good as a plate, a faint glow is not
        if (rim != null) {
            int n = 0, w = rim.getWidth(), h = rim.getHeight();
            int[] p = new int[w * h];
            rim.getPixels(p, 0, w, 0, 0, w, h);
            for (int x : p) if (x >>> 24 > 200) n++;
            if (n > p.length * .12f) return false;
        }
        try { return Float.parseFloat(new String(MainActivity.bytes(new File(dir, "-fit")), "UTF-8")) >= 12; } catch (Exception e) { return false; }
    }

    // the colour most of the theme's icons draw their signs in; 0: they are of many colours
    static int signColour(File dir) {
        File[] l = dir.listFiles();
        java.util.List<Integer> found = new java.util.ArrayList<>();
        int all = 0;
        if (l != null) for (int i = 0, step = Math.max(1, l.length / 40); i < l.length; i += step) {
            if (l[i].getName().startsWith("-") || !l[i].getName().endsWith(".png")) continue;
            Bitmap b = BitmapFactory.decodeFile(l[i].getPath());
            if (b == null) continue;
            all++;
            int w = b.getWidth(), h = b.getHeight(), plate = most(b, w / 6, w * 5 / 6, h / 6, h * 5 / 6, 0), sign = plate == 0 ? 0 : most(b, w / 6, w * 5 / 6, h / 6, h * 5 / 6, plate);
            if (sign != 0 && Tone.light(plate) < .35f) found.add(sign);
        }
        if (all < 4) return 0;
        for (int c : found) {
            int same = 0;
            for (int o : found) if (Tone.dist(c, o) < .1f) same++;
            if (same > all * .7f) return c;
        }
        return 0;
    }

    // the most frequent colour there, far from another one
    private static int most(Bitmap b, int l, int r, int t, int d, int not) {
        Map<Integer, Integer> n = new HashMap<>();
        int best = 0, top = 0;
        for (int y = t; y < d; y++) for (int x = l; x < r; x++) {
            int c = b.getPixel(x, y), k = c & 0xf0f0f0;
            if (c >>> 24 < 200 || not != 0 && Tone.dist(c, not) < .35f) continue;
            int q = n.merge(k, 1, Integer::sum);
            if (q > top) { top = q; best = c | 0xff000000; }
        }
        return top == 0 ? 0 : best;
    }

    static Set<String> names(java.util.List<Icons.App> l) { Set<String> s = new HashSet<>(); for (Icons.App a : l) s.add(a.pkg); return s; }
}
