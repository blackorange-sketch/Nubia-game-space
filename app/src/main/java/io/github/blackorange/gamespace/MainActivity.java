package io.github.blackorange.gamespace;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.content.pm.ProviderInfo;
import android.content.pm.ResolveInfo;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.FileReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import rikka.shizuku.Shizuku;

// One screen: the GPU limit right now, the permission for the performance modes, your games each with ECO / BALANCE /
// MAX, and the other installed apps to add.
public class MainActivity extends Activity {
    static final int BG = 0xff0e1013, CARD = 0xff191c21, CARD2 = 0xff22262c, LINE = 0xff2c3138, TEXT = 0xffeef1f4, DIM = 0xff8d96a0,
            RED = 0xffe0322b, GREEN = 0xff3fbf62, BLUE = 0xff3d8bfd, YELLOW = 0xffe8b23a;

    final Handler h = new Handler(Looper.getMainLooper());
    final List<App> apps = new ArrayList<>();
    LinearLayout gamesBox, addBox, permBox;
    TextView status, gpuNum, gpuSub, gamesTitle;
    Gauge gauge;
    String filter = "";

    static class App { String label, pkg; Drawable icon; ResolveInfo ri; }

    int dp(float v) { return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()); }

    TextView text(String s, float size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(size); t.setTextColor(color);
        t.setTypeface(Typeface.create(bold ? "sans-serif-condensed" : "sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
        return t;
    }

    GradientDrawable round(int color, float r) { GradientDrawable g = new GradientDrawable(); g.setColor(color); g.setCornerRadius(dp(r)); return g; }

    LinearLayout card() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(16), dp(14), dp(16), dp(14));
        l.setBackground(round(CARD, 14));
        return l;
    }

    LinearLayout.LayoutParams gap(int top) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.topMargin = dp(top); return p; }

    TextView section(String s) {
        TextView t = text(s, 12, DIM, true);
        t.setLetterSpacing(0.18f);
        t.setPadding(dp(4), dp(22), 0, dp(8));
        return t;
    }

    TextView button(String s, int bg, int fg) {
        TextView b = text(s, 13, fg, true);
        b.setLetterSpacing(0.08f);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(14), dp(10), dp(14), dp(10));
        b.setBackground(round(bg, 10));
        b.setOnTouchListener((v, e) -> {
            if (e.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) v.animate().scaleX(0.96f).scaleY(0.96f).setDuration(80).start();
            else if (e.getActionMasked() != android.view.MotionEvent.ACTION_MOVE) v.animate().scaleX(1f).scaleY(1f).setDuration(120).start();
            return false;
        });
        return b;
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(BG);
        sv.setFillViewport(true);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(22), dp(16), dp(28));
        sv.addView(root);

        TextView title = text("GAME SPACE", 30, TEXT, true);
        title.setLetterSpacing(0.06f);
        root.addView(title);
        TextView tag = text("for Nubia / ZTE global ROMs", 13, RED, true);
        tag.setLetterSpacing(0.04f);
        root.addView(tag);

        // GPU card: the limit the system allows now, as a gauge, and the clock
        LinearLayout gc = card();
        TextView gl = text("GPU LIMIT NOW", 11, DIM, true);
        gl.setLetterSpacing(0.18f);
        gc.addView(gl);
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        gpuNum = text("-", 34, TEXT, true);
        gpuSub = text("", 12, DIM, false);
        col.addView(gpuNum); col.addView(gpuSub);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
        gauge = new Gauge(this);
        row.addView(gauge, new LinearLayout.LayoutParams(dp(92), dp(92)));
        gc.addView(row);
        status = text("", 12, GREEN, false);
        status.setPadding(0, dp(8), 0, 0);
        gc.addView(status);
        root.addView(gc, gap(18));

        permBox = new LinearLayout(this);
        permBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(permBox);

        gamesTitle = section("YOUR GAMES");
        root.addView(gamesTitle);
        gamesBox = new LinearLayout(this);
        gamesBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(gamesBox);
        TextView modesHint = text("ECO saves battery and heat, BALANCE is the ROM's default, MAX lets the CPU and GPU run at full speed. Applies the next time the game is in front.", 12, DIM, false);
        modesHint.setPadding(dp(4), dp(8), dp(4), 0);
        root.addView(modesHint);

        root.addView(section("ADD GAMES"));
        EditText search = new EditText(this);
        search.setHint("Search installed apps");
        search.setHintTextColor(DIM);
        search.setTextColor(TEXT);
        search.setSingleLine(true);
        search.setTextSize(15);
        search.setBackground(round(CARD, 12));
        search.setPadding(dp(14), dp(12), dp(14), dp(12));
        root.addView(search);
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b2, int c2) {}
            public void onTextChanged(CharSequence s, int a, int b2, int c2) {}
            public void afterTextChanged(Editable e) { filter = e.toString().toLowerCase(Locale.ROOT).trim(); rebuildAdd(); }
        });
        addBox = new LinearLayout(this);
        addBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(addBox, gap(6));

        TextView foot = text("After the first install restart the phone once; after a change close the game fully and start it again.", 11, DIM, false);
        foot.setPadding(dp(4), dp(18), dp(4), 0);
        root.addView(foot);
        setContentView(sv);

        Shizuku.addRequestPermissionResultListener(shizukuResult);
        Games.picked(this);
        Games.notifySystem(this);
        loadApps();
    }

    @Override protected void onDestroy() { super.onDestroy(); Shizuku.removeRequestPermissionResultListener(shizukuResult); }
    @Override protected void onResume() { super.onResume(); refresh(); h.post(tick); }
    @Override protected void onPause() { super.onPause(); h.removeCallbacks(tick); }

    final Runnable tick = new Runnable() { public void run() { updateGpu(); h.postDelayed(this, 1000); } };

    final Shizuku.OnRequestPermissionResultListener shizukuResult = (code, result) -> {
        if (code == Grant.REQ && result == PackageManager.PERMISSION_GRANTED) h.post(this::grantNow);
        else if (code == Grant.REQ) toast("Shizuku: not allowed");
    };

    void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    void refresh() { updateStatus(); rebuildPerm(); rebuildGames(); rebuildAdd(); }

    void loadApps() {
        new Thread(() -> {
            PackageManager pm = getPackageManager();
            List<App> l = new ArrayList<>();
            Set<String> seen = new HashSet<>();
            for (ResolveInfo ri : Games.launchable(this)) {
                String pkg = ri.activityInfo.packageName;
                if (pkg.equals(getPackageName()) || !seen.add(pkg)) continue;
                App a = new App();
                a.pkg = pkg; a.ri = ri;
                a.label = String.valueOf(ri.loadLabel(pm));
                a.icon = ri.loadIcon(pm);
                l.add(a);
            }
            Collections.sort(l, (x, y) -> x.label.compareToIgnoreCase(y.label));
            h.post(() -> { apps.clear(); apps.addAll(l); rebuildGames(); rebuildAdd(); });
        }).start();
    }

    App find(String pkg) { for (App a : apps) if (a.pkg.equals(pkg)) return a; return null; }

    void updateStatus() {
        ProviderInfo pi = getPackageManager().resolveContentProvider(Games.AUTHORITY, 0);
        String owner = pi != null ? pi.packageName : null;
        if (getPackageName().equals(owner)) { status.setText("● The system reads your game list from this app"); status.setTextColor(GREEN); }
        else if (owner != null) { status.setText("● Nubia's own Game Space (" + owner + ") is installed: this app is not needed"); status.setTextColor(YELLOW); }
        else { status.setText("● Nobody answers at the Game Space address"); status.setTextColor(YELLOW); }
    }

    // ---- the permission card (only while it is missing)
    void rebuildPerm() {
        permBox.removeAllViews();
        if (PerfModes.canWrite(this)) return;
        LinearLayout c = card();
        c.setBackground(round(CARD2, 14));
        TextView t = text("ONE PERMISSION FOR THE MODES", 13, YELLOW, true);
        t.setLetterSpacing(0.08f);
        c.addView(t);
        TextView d = text("ECO / BALANCE / MAX are a system setting of Nubia. Android lets only the shell grant an app the right to change it - once, with Shizuku or a computer (adb).", 13, TEXT, false);
        d.setPadding(0, dp(6), 0, dp(10));
        c.addView(d);
        LinearLayout btns = new LinearLayout(this);
        boolean shInst = Grant.shizukuInstalled(this);
        TextView sh = button(shInst ? "GRANT WITH SHIZUKU" : "GET SHIZUKU", RED, 0xffffffff);
        sh.setOnClickListener(v -> {
            if (!shInst) { openUrl("https://shizuku.rikka.app/download/"); return; }
            if (!Grant.shizukuRunning()) { toast("Start Shizuku first (open the Shizuku app)"); openPackage("moe.shizuku.privileged.api"); return; }
            if (Grant.shizukuAllowed()) grantNow(); else Shizuku.requestPermission(Grant.REQ);
        });
        btns.addView(sh, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView adb = button("COPY ADB COMMAND", LINE, TEXT);
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(0, -2, 1f);
        al.leftMargin = dp(8);
        btns.addView(adb, al);
        adb.setOnClickListener(v -> {
            ((ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("adb", Grant.adbCommand(this)));
            toast("Copied: " + Grant.adbCommand(this));
        });
        c.addView(btns);
        TextView cmd = text(Grant.adbCommand(this), 11, DIM, false);
        cmd.setTypeface(Typeface.MONOSPACE);
        cmd.setPadding(0, dp(10), 0, 0);
        cmd.setTextIsSelectable(true);
        c.addView(cmd);
        permBox.addView(c, gap(14));
    }

    void grantNow() {
        new Thread(() -> {
            String err = Grant.grantWithShizuku(this);
            h.post(() -> { if (err == null) { toast("Permission granted"); refresh(); } else toast("Could not grant: " + err); });
        }).start();
    }

    void openUrl(String u) { try { startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(u))); } catch (Exception ignored) {} }
    void openPackage(String p) { try { startActivity(getPackageManager().getLaunchIntentForPackage(p)); } catch (Exception ignored) {} }

    // ---- your games: a card each with the mode switch
    void rebuildGames() {
        gamesBox.removeAllViews();
        Set<String> picked = Games.picked(this);
        gamesTitle.setText("YOUR GAMES  ·  " + picked.size());
        if (picked.isEmpty()) {
            TextView e = text("No games yet: add them below.", 13, DIM, false);
            e.setPadding(dp(4), 0, 0, 0);
            gamesBox.addView(e);
            return;
        }
        boolean can = PerfModes.canWrite(this);
        for (String pkg : picked) {
            App a = find(pkg);
            LinearLayout c = card();
            LinearLayout top = new LinearLayout(this);
            top.setGravity(Gravity.CENTER_VERTICAL);
            ImageView ic = new ImageView(this);
            if (a != null) ic.setImageDrawable(a.icon);
            top.addView(ic, new LinearLayout.LayoutParams(dp(44), dp(44)));
            LinearLayout nc = new LinearLayout(this);
            nc.setOrientation(LinearLayout.VERTICAL);
            nc.setPadding(dp(12), 0, dp(8), 0);
            nc.addView(text(a != null ? a.label : pkg, 16, TEXT, true));
            nc.addView(text(Games.installed(this, pkg) ? pkg : pkg + "  (not installed)", 11, DIM, false));
            top.addView(nc, new LinearLayout.LayoutParams(0, -2, 1f));
            TextView rm = text("✕", 18, DIM, true);
            rm.setPadding(dp(10), dp(4), dp(4), dp(4));
            rm.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                Games.set(this, pkg, false);
                if (PerfModes.canWrite(this)) PerfModes.set(this, pkg, 0);
                rebuildGames(); rebuildAdd();
            });
            top.addView(rm);
            c.addView(top);
            c.addView(modeSwitch(pkg, can), gap(12));
            gamesBox.addView(c, gap(gamesBox.getChildCount() == 0 ? 0 : 10));
        }
    }

    // ECO | BALANCE | MAX as one segmented control
    View modeSwitch(final String pkg, boolean can) {
        final int cur = PerfModes.get(this, pkg);
        LinearLayout seg = new LinearLayout(this);
        seg.setBackground(round(CARD2, 10));
        seg.setPadding(dp(3), dp(3), dp(3), dp(3));
        String[] names = {"ECO", "BALANCE", "MAX"};
        int[] colors = {GREEN, BLUE, RED};
        for (int i = 0; i < 3; i++) {
            final int mode = i + 1;
            boolean on = mode == cur;
            TextView s = text(names[i], 13, on ? 0xffffffff : DIM, true);
            s.setLetterSpacing(0.1f);
            s.setGravity(Gravity.CENTER);
            s.setPadding(0, dp(9), 0, dp(9));
            if (on) s.setBackground(round(colors[i], 8));
            s.setOnClickListener(v -> {
                if (!PerfModes.canWrite(this)) { toast("Grant the permission first (the card above)"); return; }
                v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                if (PerfModes.set(this, pkg, mode)) rebuildGames(); else toast("Could not change the setting");
            });
            seg.addView(s, new LinearLayout.LayoutParams(0, -2, 1f));
        }
        seg.setAlpha(can ? 1f : 0.45f);
        return seg;
    }

    // ---- other apps, to add
    void rebuildAdd() {
        addBox.removeAllViews();
        Set<String> picked = Games.picked(this);
        int shown = 0;
        for (App a : apps) {
            if (picked.contains(a.pkg)) continue;
            if (!filter.isEmpty() && !a.label.toLowerCase(Locale.ROOT).contains(filter) && !a.pkg.contains(filter)) continue;
            if (++shown > 150) break;
            LinearLayout r = new LinearLayout(this);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(dp(8), dp(8), dp(8), dp(8));
            ImageView ic = new ImageView(this);
            ic.setImageDrawable(a.icon);
            r.addView(ic, new LinearLayout.LayoutParams(dp(36), dp(36)));
            LinearLayout nc = new LinearLayout(this);
            nc.setOrientation(LinearLayout.VERTICAL);
            nc.setPadding(dp(12), 0, dp(8), 0);
            nc.addView(text(a.label, 15, TEXT, false));
            nc.addView(text(a.pkg, 11, DIM, false));
            r.addView(nc, new LinearLayout.LayoutParams(0, -2, 1f));
            TextView add = button("+ ADD", CARD2, TEXT);
            add.setPadding(dp(12), dp(6), dp(12), dp(6));
            r.addView(add);
            final String pkg = a.pkg;
            View.OnClickListener go = v -> {
                v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                Games.set(this, pkg, true);
                rebuildGames(); rebuildAdd();
            };
            add.setOnClickListener(go);
            r.setOnClickListener(go);
            addBox.addView(r);
        }
        if (shown == 0) {
            TextView e = text(apps.isEmpty() ? "Loading apps…" : "Nothing found", 13, DIM, false);
            e.setPadding(dp(8), dp(8), 0, 0);
            addBox.addView(e);
        }
    }

    // ---- the GPU limit now (Adreno: max_pwrlevel into the frequency table) and the clock
    void updateGpu() {
        String base = "/sys/class/kgsl/kgsl-3d0/";
        long lvl = readLong(base + "max_pwrlevel"), cur = readLong(base + "devfreq/cur_freq");
        String freqs = readLine(base + "devfreq/available_frequencies");
        if (lvl < 0 || freqs == null) { gpuNum.setText("n/a"); gpuSub.setText("not readable on this phone"); return; }
        List<Long> t = new ArrayList<>();
        for (String s : freqs.trim().split("\\s+")) try { t.add(Long.parseLong(s)); } catch (NumberFormatException ignored) {}
        Collections.sort(t, Collections.reverseOrder());
        long cap = lvl < t.size() ? t.get((int) lvl) / 1000000 : -1, top = t.isEmpty() ? -1 : t.get(0) / 1000000;
        gpuNum.setText(cap + " MHz");
        gpuNum.setTextColor(cap >= top * 0.7 ? GREEN : cap >= top * 0.5 ? YELLOW : RED);
        gpuSub.setText(String.format(Locale.ROOT, "of %d MHz · level %d%s", top, lvl, cur > 0 ? String.format(Locale.ROOT, " · clock %d MHz", cur / 1000000) : ""));
        gauge.set(top > 0 ? (float) cap / top : 0, top > 0 && cur > 0 ? (float) (cur / 1000000) / top : 0);
    }

    static long readLong(String p) {
        String s = readLine(p);
        try { return s == null ? -1 : Long.parseLong(s.trim().split("\\s+")[0]); } catch (NumberFormatException e) { return -1; }
    }

    static String readLine(String p) {
        try (BufferedReader r = new BufferedReader(new FileReader(p))) { return r.readLine(); } catch (Exception e) { return null; }
    }

    // a ring: the allowed share (outer, coloured) and the clock now (inner, white)
    static class Gauge extends View {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        float limit, clock, shownLimit, shownClock;

        Gauge(Context c) { super(c); p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND); }

        void set(float l, float c) { limit = Math.max(0, Math.min(1, l)); clock = Math.max(0, Math.min(1, c)); invalidate(); }

        @Override
        protected void onDraw(Canvas c) {
            shownLimit += (limit - shownLimit) * 0.25f;
            shownClock += (clock - shownClock) * 0.25f;
            float w = getWidth(), s = w * 0.1f;
            RectF r = new RectF(s, s, w - s, getHeight() - s);
            p.setStrokeWidth(s);
            p.setColor(LINE);
            c.drawArc(r, 135, 270, false, p);
            p.setColor(shownLimit >= 0.7f ? GREEN : shownLimit >= 0.5f ? YELLOW : RED);
            c.drawArc(r, 135, 270 * shownLimit, false, p);
            RectF r2 = new RectF(s * 2.6f, s * 2.6f, w - s * 2.6f, getHeight() - s * 2.6f);
            p.setStrokeWidth(s * 0.5f);
            p.setColor(0x55ffffff);
            c.drawArc(r2, 135, 270 * shownClock, false, p);
            if (Math.abs(limit - shownLimit) > 0.002f || Math.abs(clock - shownClock) > 0.002f) postInvalidateOnAnimation();
        }
    }
}
