package io.github.blackorange.gamespace;

import android.animation.ArgbEvaluator;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ProviderInfo;
import android.content.pm.ResolveInfo;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import rikka.shizuku.Shizuku;

// One screen over a moving HUD backdrop: the GPU limit and live load, the floating stats window, the permission for
// the performance modes, your games each with ECO / BALANCE / MAX, and the other installed apps to add.
public class MainActivity extends Activity {
    static final int BG = 0xff0a0b0e, CARD = 0xff15181d, CARD2 = 0xff1f232a, LINE = 0xff2c3138, TEXT = 0xffeef1f4, DIM = 0xff8d96a0,
            RED = 0xffe0322b, ORANGE = 0xffff7a2e, GREEN = 0xff3fbf62, BLUE = 0xff3d8bfd, YELLOW = 0xffe8b23a;

    final Handler h = new Handler(Looper.getMainLooper());
    final List<App> apps = new ArrayList<>();
    LinearLayout root, gamesBox, addBox, permBox;
    TextView status, gpuNum, gpuSub, cpuCap, gamesTitle, overlayNote;
    Gauge gauge;
    Tile tGpu, tCpu, tRam, tBat;
    Toggle overlayToggle;
    String filter = "";
    boolean wantOverlay;
    Set<String> shownGames;
    EditText searchBox;
    final android.os.HandlerThread workThread = new android.os.HandlerThread("gs-stats");
    Handler work;
    volatile Stats stats;
    final java.util.concurrent.ExecutorService iconLoader = java.util.concurrent.Executors.newSingleThreadExecutor();
    final java.util.HashMap<String, App> gameCache = new java.util.HashMap<>();
    android.app.Dialog pickerDlg;
    Picker picker;
    boolean imeShown;

    void hideKeyboard(View v) {
        ((android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(v.getWindowToken(), 0);
        v.clearFocus();
        root.requestFocus();
    }

    static class App { String label, pkg; Drawable icon; ResolveInfo ri; }

    static final float S = 0.86f;   // the whole interface a bit smaller than Android's default size

    static String signed(int v) { return v > 0 ? "+" + v : String.valueOf(v); }

    int dp(float v) { return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v * S, getResources().getDisplayMetrics()); }

    TextView text(String s, float size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(size * S); t.setTextColor(color);
        t.setTypeface(Typeface.create(bold ? "sans-serif-condensed" : "sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
        return t;
    }

    LinearLayout card() { return card(RED); }

    LinearLayout card(int edge) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(16), dp(14), dp(16), dp(14));
        l.setBackground(new Hud(getResources().getDisplayMetrics().density * S, edge));
        return l;
    }

    LinearLayout.LayoutParams gap(int top) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.topMargin = dp(top); return p; }

    TextView section(String s) {
        TextView t = text("▌" + s, 12, DIM, true);
        t.setLetterSpacing(0.2f);
        t.setPadding(dp(2), dp(24), 0, dp(8));
        return t;
    }

    TextView label(String s) { TextView t = text(s, 11, DIM, true); t.setLetterSpacing(0.2f); return t; }

    TextView button(String s, int bg, int fg) {
        TextView b = text(s, 13, fg, true);
        b.setLetterSpacing(0.1f);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(14), dp(11), dp(14), dp(11));
        Hud d = new Hud(getResources().getDisplayMetrics().density * S, bg);
        d.fill1 = bg; d.fill2 = bg == RED ? 0xffb3211b : bg; d.cut = 7;
        b.setBackground(d);
        press(b);
        return b;
    }

    void press(View b) {
        b.setOnTouchListener((v, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) v.animate().scaleX(0.95f).scaleY(0.95f).setDuration(80).start();
            else if (e.getActionMasked() != MotionEvent.ACTION_MOVE) v.animate().scaleX(1f).scaleY(1f).setDuration(160).setInterpolator(new OvershootInterpolator(3f)).start();
            return false;
        });
    }

    // cards slide up and fade in one after another
    void animateIn(View v, int i) {
        v.setAlpha(0f);
        v.setTranslationY(dp(28));
        v.animate().alpha(1f).translationY(0).setStartDelay(35L * i).setDuration(260).setInterpolator(new DecelerateInterpolator(2.2f)).start();
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        FrameLayout frame = new FrameLayout(this);
        frame.addView(new Backdrop(this), -1, -1);
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.setVerticalScrollBarEnabled(false);
        frame.addView(sv, -1, -1);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(22), dp(16), dp(28));
        sv.addView(root);

        // header: the title in a red-orange gradient and a pulsing "online" dot
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        TextView title = text("GAME SPACE", 32, TEXT, true);
        title.setLetterSpacing(0.08f);
        title.setShadowLayer(dp(14), 0, 0, 0x99e0322b);
        float tw = title.getPaint().measureText("GAME SPACE") * 1.1f;
        title.getPaint().setShader(new LinearGradient(0, 0, tw, 0, new int[]{0xffffffff, ORANGE, RED}, new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        head.addView(title);
        LinearLayout tagRow = new LinearLayout(this);
        tagRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView tag = text("FOR NUBIA / ZTE GLOBAL ROMS", 11, DIM, true);
        tag.setLetterSpacing(0.22f);
        tagRow.addView(tag);
        TextView dot = text("  ● ONLINE", 11, GREEN, true);
        dot.setLetterSpacing(0.18f);
        tagRow.addView(dot);
        ObjectAnimator pulse = ObjectAnimator.ofFloat(dot, "alpha", 1f, 0.25f);
        pulse.setDuration(900); pulse.setRepeatMode(ValueAnimator.REVERSE); pulse.setRepeatCount(ValueAnimator.INFINITE); pulse.start();
        head.addView(tagRow);
        root.addView(head);

        // live card: the GPU limit as a gauge, then GPU / CPU / RAM tiles
        LinearLayout gc = card();
        gc.addView(label("GPU LIMIT NOW"));
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        gpuNum = text("-", 36, TEXT, true);
        gpuSub = text("", 12, DIM, false);
        cpuCap = text("", 12, DIM, false);
        cpuCap.setPadding(0, dp(6), 0, 0);
        col.addView(gpuNum); col.addView(gpuSub); col.addView(cpuCap);
        row.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
        gauge = new Gauge(this);
        row.addView(gauge, new LinearLayout.LayoutParams(dp(100), dp(100)));
        gc.addView(row);
        LinearLayout tiles = new LinearLayout(this);
        tGpu = new Tile(this, "GPU"); tCpu = new Tile(this, "CPU"); tRam = new Tile(this, "RAM"); tBat = new Tile(this, "BAT");
        // tap the battery tile: the bypass charging test
        tBat.setOnClickListener(v -> {
            toast("Bypass test: about 75 s, keep the charger plugged in and the phone idle");
            new Thread(() -> {
                String r = Bypass.test(this);
                h.post(() -> new android.app.AlertDialog.Builder(this).setTitle("Bypass charging").setMessage(r)
                        .setPositiveButton("OK", null).show());
            }).start();
        });
        Tile[] ts = {tGpu, tCpu, tRam, tBat};
        for (int i = 0; i < ts.length; i++) {
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, dp(74), 1f);
            if (i > 0) tl.leftMargin = dp(6);
            tiles.addView(ts[i], tl);
        }
        gc.addView(tiles, gap(12));
        status = text("", 12, GREEN, false);
        status.setPadding(0, dp(10), 0, 0);
        gc.addView(status);
        root.addView(gc, gap(18));

        // the floating stats window
        LinearLayout oc = card(BLUE);
        LinearLayout orow = new LinearLayout(this);
        orow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout ocol = new LinearLayout(this);
        ocol.setOrientation(LinearLayout.VERTICAL);
        TextView ot = text("FLOATING STATS", 15, TEXT, true);
        ot.setLetterSpacing(0.1f);
        ocol.addView(ot);
        ocol.addView(text("GPU and CPU load, clock and temperature, RAM - over any game. Drag it anywhere, tap it for the compact view.", 12, DIM, false));
        overlayNote = text("", 11, YELLOW, false);
        overlayNote.setPadding(0, dp(4), 0, 0);
        ocol.addView(overlayNote);
        orow.addView(ocol, new LinearLayout.LayoutParams(0, -2, 1f));
        overlayToggle = new Toggle(this);
        LinearLayout.LayoutParams tgl = new LinearLayout.LayoutParams(dp(54), dp(30));
        tgl.leftMargin = dp(12);
        orow.addView(overlayToggle, tgl);
        oc.addView(orow);
        final android.content.SharedPreferences op = getSharedPreferences("overlay", MODE_PRIVATE);
        oc.addView(slider("SIZE", 60, 160, Math.round(op.getFloat("scale", 1f) * 100), v -> op.edit().putFloat("scale", v / 100f).apply()), gap(12));
        oc.addView(slider("OPACITY", 30, 100, Math.round(op.getFloat("alpha", 1f) * 100), v -> op.edit().putFloat("alpha", v / 100f).apply()), gap(4));
        View.OnClickListener ovl = v -> toggleOverlay();
        overlayToggle.setOnClickListener(ovl);
        oc.setOnClickListener(ovl);
        root.addView(oc, gap(12));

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

        TextView addBtn = button("+  ADD GAMES", RED, 0xffffffff);
        addBtn.setOnClickListener(v -> openPicker());
        root.addView(addBtn, gap(16));
        TextView extras = button("EXTRAS  ·  HIDDEN ROM FEATURES", 0xff1a1d22, 0xffeef1f4);
        extras.setOnClickListener(v -> startActivity(new Intent(this, ExtrasActivity.class)));
        root.addView(extras, gap(10));
        TextView clean = button("CLEANUP  ·  SYSTEM APPS YOU DON'T NEED", 0xff1a1d22, 0xffeef1f4);
        clean.setOnClickListener(v -> startActivity(new Intent(this, CleanupActivity.class)));
        root.addView(clean, gap(10));

        TextView foot = text("After the first install restart the phone once; after a change close the game fully and start it again.", 11, DIM, false);
        foot.setPadding(dp(4), dp(18), dp(4), 0);
        root.addView(foot);
        setContentView(frame);
        root.setFocusableInTouchMode(true);
        root.requestFocus();
        getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN | android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        if (Build.VERSION.SDK_INT >= 30) frame.setOnApplyWindowInsetsListener((v, in) -> {
            boolean ime = in.isVisible(android.view.WindowInsets.Type.ime());
            if (imeShown && !ime && searchBox != null && searchBox.hasFocus()) { searchBox.clearFocus(); root.requestFocus(); }
            imeShown = ime;
            return v.onApplyWindowInsets(in);
        });

        for (int i = 0; i < Math.min(root.getChildCount(), 6); i++) animateIn(root.getChildAt(i), i);

        workThread.start();
        work = new Handler(workThread.getLooper());
        work.post(() -> stats = new Stats(this));
        Shizuku.addRequestPermissionResultListener(shizukuResult);
        Games.picked(this);
        Games.notifySystem(this);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        Shizuku.removeRequestPermissionResultListener(shizukuResult);
        if (pickerDlg != null) pickerDlg.dismiss();
        apps.clear();
        gamesBox.removeAllViews();
        workThread.quitSafely();
        iconLoader.shutdownNow();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // a touch test left behind (the app was closed from recents while it ran): this app is no game again
        if (!TouchTestActivity.open) new Thread(() -> {
            if (Games.prefs(this).getBoolean("self_test", false)) Games.selfTest(this, false);
            if (PerfModes.canWrite(this) && TouchRate.get(this, getPackageName()) > 0) TouchRate.set(this, getPackageName(), 0);
        }).start();
        // back from the "draw over other apps" screen: start the window if it was asked for and is now allowed
        if (wantOverlay && OverlayService.allowed(this) && !OverlayService.running) OverlayService.start(this);
        wantOverlay = false;
        refresh();
        GameWatcher.sync(this);
        work.post(() -> stats.startShell());
        work.post(tick);
        h.postDelayed(this::updateOverlay, 400);
    }

    @Override protected void onPause() { super.onPause(); if (searchBox != null && searchBox.hasFocus()) hideKeyboard(searchBox); work.removeCallbacks(tick); work.post(() -> stats.stop()); }

    final Runnable tick = new Runnable() {
        public void run() {
            stats.update();
            h.post(MainActivity.this::updateLive);
            work.postDelayed(this, 1000);
        }
    };

    final Shizuku.OnRequestPermissionResultListener shizukuResult = (code, result) -> {
        if (code == Grant.REQ && result == PackageManager.PERMISSION_GRANTED) h.post(() -> { grantNow(); work.post(() -> stats.startShell()); });
        else if (code == Grant.REQ) toast("Shizuku: not allowed");
    };

    void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    void refresh() { updateStatus(); rebuildPerm(); rebuildGames(); rebuildAdd(); updateOverlay(); }

    // ---- the floating window
    void toggleOverlay() {
        if (OverlayService.running) { OverlayService.stop(this); overlayToggle.set(false); h.postDelayed(this::updateOverlay, 300); return; }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 3);
        if (!OverlayService.allowed(this)) {
            wantOverlay = true;
            toast("Allow \"Display over other apps\" for Game Space");
            try { startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()))); }
            catch (Exception e) { startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)); }
            return;
        }
        OverlayService.start(this);
        overlayToggle.set(true);
        h.postDelayed(this::updateOverlay, 400);
    }

    interface IntSink { void set(int v); }

    // a labelled slider: NAME ───●─── 100%
    View slider(String name, int min, int max, int val, IntSink sink) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        TextView l = label(name);
        r.addView(l, new LinearLayout.LayoutParams(dp(74), -2));
        android.widget.SeekBar sb = new android.widget.SeekBar(this);
        final int step = 5;
        sb.setMax((max - min) / step);
        val = Math.max(min, Math.min(max, Math.round(val / (float) step) * step));
        sb.setProgress((val - min) / step);
        sb.setProgressTintList(android.content.res.ColorStateList.valueOf(BLUE));
        sb.setThumbTintList(android.content.res.ColorStateList.valueOf(0xffffffff));
        sb.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(LINE));
        r.addView(sb, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView v = text(val + "%", 12, TEXT, true);
        v.setGravity(Gravity.END);
        r.addView(v, new LinearLayout.LayoutParams(dp(44), -2));
        sb.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(android.widget.SeekBar s, int p, boolean user) { int x = min + p * step; v.setText(x + "%"); if (user) sink.set(x); }
            public void onStartTrackingTouch(android.widget.SeekBar s) {}
            public void onStopTrackingTouch(android.widget.SeekBar s) {}
        });
        return r;
    }

    void updateOverlay() {
        overlayToggle.set(OverlayService.running);
        if (!OverlayService.allowed(this)) overlayNote.setText("Needs \"Display over other apps\" (asked on the first tap)");
        else if (!Grant.shizukuRunning() || !Grant.shizukuAllowed()) overlayNote.setText("CPU load and some temperatures need Shizuku running");
        else overlayNote.setText("");
        overlayNote.setVisibility(overlayNote.getText().length() == 0 ? View.GONE : View.VISIBLE);
    }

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
                l.add(a);
            }
            Collections.sort(l, (x, y) -> x.label.compareToIgnoreCase(y.label));
            h.post(() -> { if (picker == null) return; apps.clear(); apps.addAll(l); picker.refilter(); });
        }).start();
    }

    // icons at the size they are shown: full-size adaptive icons of a few hundred apps took hundreds of MB
    Drawable small(Drawable d) {
        int px = dp(46);
        try {
            android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(px, px, android.graphics.Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            d.setBounds(0, 0, px, px);
            d.draw(c);
            return new android.graphics.drawable.BitmapDrawable(getResources(), b);
        } catch (Throwable t) { return d; }
    }

    App game(String pkg) {
        App a = gameCache.get(pkg);
        if (a != null) return a;
        try {
            PackageManager pm = getPackageManager();
            android.content.pm.ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            a = new App();
            a.pkg = pkg;
            a.label = String.valueOf(pm.getApplicationLabel(ai));
            a.icon = small(pm.getApplicationIcon(ai));
            gameCache.put(pkg, a);
            return a;
        } catch (Exception e) { return null; }
    }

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
        LinearLayout c = card(YELLOW);
        TextView t = text("⚠ ONE PERMISSION FOR THE MODES", 13, YELLOW, true);
        t.setLetterSpacing(0.1f);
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
        permBox.addView(c, gap(12));
    }

    void grantNow() {
        new Thread(() -> {
            String err = Grant.grantWithShizuku(this);
            h.post(() -> { if (err == null) { toast("Permission granted"); refresh(); } else toast("Could not grant: " + err); });
        }).start();
    }

    void openUrl(String u) { try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(u))); } catch (Exception ignored) {} }
    void openPackage(String p) { try { startActivity(getPackageManager().getLaunchIntentForPackage(p)); } catch (Exception ignored) {} }

    // ---- your games: a card each with the mode switch
    // the games whose settings are unfolded (kept across rebuilds)
    final Set<String> expanded = new HashSet<>();

    // what is set for the game, for the folded card: "MAX · FPS 60 · 120 Hz · TOUCH MAX"
    String summary(String pkg) {
        java.util.List<String> l = new java.util.ArrayList<>();
        int m = PerfModes.get(this, pkg);
        l.add(m == 1 ? "ECO" : m == 3 ? "MAX" : "BALANCE");
        int f = Tweaks.fps(this, pkg), r = Tweaks.res(this, pkg), z = Tweaks.hz(this, pkg);
        if (f > 0) l.add("FPS " + f);
        if (r != 100) l.add("RES " + r + "%");
        if (z > 0) l.add(z + " Hz");
        if (Bypass.forGame(this, pkg)) l.add("BYPASS");
        if (Boost.get(this, pkg) > 0) l.add("BOOST " + Boost.NAMES[Boost.get(this, pkg)]);
        if (TouchRate.barsLocked(this, pkg)) l.add("BARS LOCK");
        if (TouchRate.get(this, pkg) > 0) l.add("TOUCH MAX");
        else if (TouchRate.getStr(this, TouchRate.SEN, pkg) != null || TouchRate.getStr(this, TouchRate.FOLLOW, pkg) != null
                || TouchRate.getStr(this, TouchRate.EDGE, pkg) != null) l.add("TOUCH");
        return String.join("  ·  ", l);
    }

    void rebuildGames() {
        gamesBox.removeAllViews();
        Set<String> picked = Games.picked(this);
        gamesTitle.setText("▌YOUR GAMES  ·  " + picked.size());
        if (picked.isEmpty()) {
            TextView e = text("No games yet: add them below.", 13, DIM, false);
            e.setPadding(dp(4), 0, 0, 0);
            gamesBox.addView(e);
            return;
        }
        boolean can = PerfModes.canWrite(this);
        int i = 0;
        Set<String> before = shownGames;
        shownGames = new HashSet<>(picked);
        for (String pkg : picked) {
            App a = game(pkg);
            LinearLayout c = card();
            LinearLayout top = new LinearLayout(this);
            top.setGravity(Gravity.CENTER_VERTICAL);
            ImageView ic = new ImageView(this);
            if (a != null) ic.setImageDrawable(a.icon);
            top.addView(ic, new LinearLayout.LayoutParams(dp(46), dp(46)));
            LinearLayout nc = new LinearLayout(this);
            nc.setOrientation(LinearLayout.VERTICAL);
            nc.setPadding(dp(12), 0, dp(8), 0);
            nc.addView(text(a != null ? a.label : pkg, 17, TEXT, true));
            // folded: one line with what is set for the game; tap the name for the settings
            TextView sum = text("", 11, DIM, false);
            nc.addView(sum);
            top.addView(nc, new LinearLayout.LayoutParams(0, -2, 1f));
            Runnable summary = () -> sum.setText(Games.installed(this, pkg) ? summary(pkg) : "not installed");
            summary.run();
            if (Games.installed(this, pkg)) {
                TextView play = button("▶ PLAY", RED, 0xffffffff);
                play.setPadding(dp(14), dp(8), dp(14), dp(8));
                play.setOnClickListener(v -> {
                    v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                    Intent li = getPackageManager().getLaunchIntentForPackage(pkg);
                    if (li == null) { toast("This app has no launcher screen"); return; }
                    li.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    Runnable go = () -> { try { startActivity(li); } catch (Exception e) { toast("Could not start it"); } };
                    // the watcher applies the game's settings; if the system stopped it, start it first
                    if (GameWatcher.dead(this)) {
                        toast("Restarting the game watcher…");
                        new Thread(() -> { boolean ok = GameWatcher.heal(this); h.postDelayed(go, ok ? 900 : 0); }).start();
                    } else go.run();
                });
                top.addView(play);
            }
            TextView chev = text("▾", 18, DIM, true);
            chev.setPadding(dp(12), dp(4), dp(4), dp(4));
            top.addView(chev);
            c.addView(top);

            // the settings, folded away until the name is tapped
            LinearLayout more = new LinearLayout(this);
            more.setOrientation(LinearLayout.VERTICAL);
            ModeSwitch ms = new ModeSwitch(this, PerfModes.get(this, pkg) - 1, can);
            ms.onPick = mode -> {
                if (!PerfModes.canWrite(this)) { toast("Grant the permission first (the card above)"); return false; }
                if (!PerfModes.set(this, pkg, mode + 1)) { toast("Could not change the setting"); return false; }
                ms.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                return true;
            };
            LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(-1, dp(44));
            ml.topMargin = dp(12);
            more.addView(ms, ml);
            more.addView(tweakRow(pkg), gap(8));
            LinearLayout foot = new LinearLayout(this);
            foot.setGravity(Gravity.CENTER_VERTICAL);
            foot.setPadding(dp(2), dp(10), 0, 0);
            foot.addView(text(pkg, 11, DIM, false), new LinearLayout.LayoutParams(0, -2, 1f));
            TextView rm = text("REMOVE", 12, DIM, true);
            rm.setLetterSpacing(0.08f);
            rm.setPadding(dp(10), dp(6), dp(4), dp(6));
            rm.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                c.animate().alpha(0f).translationX(dp(60)).setDuration(110).withEndAction(() -> {
                    Games.set(this, pkg, false);
                    if (PerfModes.canWrite(this)) { PerfModes.set(this, pkg, 0); TouchRate.clear(this, pkg); }
                    expanded.remove(pkg);
                    rebuildGames(); rebuildAdd();
                }).start();
            });
            foot.addView(rm);
            more.addView(foot);
            c.addView(more);
            boolean open = expanded.contains(pkg);
            more.setVisibility(open ? View.VISIBLE : View.GONE);
            chev.setRotation(open ? 180 : 0);
            View.OnClickListener fold = v -> {
                v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                boolean show = more.getVisibility() != View.VISIBLE;
                if (show) {
                    expanded.add(pkg);
                    more.setVisibility(View.VISIBLE);
                    more.setAlpha(0f);
                    more.setTranslationY(-dp(8));
                    more.animate().alpha(1f).translationY(0).setDuration(160).setInterpolator(new DecelerateInterpolator()).start();
                } else {
                    expanded.remove(pkg);
                    more.setVisibility(View.GONE);
                    summary.run();
                }
                chev.animate().rotation(show ? 180 : 0).setDuration(160).start();
            };
            top.setOnClickListener(fold);
            press(top);
            gamesBox.addView(c, gap(gamesBox.getChildCount() == 0 ? 0 : 10));
            if (before == null || !before.contains(pkg)) animateIn(c, i++);
        }
    }

    // FPS cap / render scale (Android's game interventions) and the screen rate while the game is in front
    TextView chip() {
        TextView t = text("", 12, TEXT, true);
        t.setLetterSpacing(0.08f);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(9), 0, dp(9));
        Hud d = new Hud(getResources().getDisplayMetrics().density * S, LINE);
        d.cut = 6; d.fill1 = 0xff111317; d.fill2 = 0xff111317;
        t.setBackground(d);
        press(t);
        return t;
    }

    View tweakRow(String pkg) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout row = new LinearLayout(this);
        TextView cf = chip(), cr = chip(), ch = chip();
        TextView[] cs = {cf, cr, ch};
        for (int i = 0; i < 3; i++) {
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, -2, 1f);
            if (i > 0) l.leftMargin = dp(6);
            row.addView(cs[i], l);
        }
        col.addView(row);
        // touch sampling rate: Nubia's own per-game setting, put on the touch driver by the ROM while the game runs
        LinearLayout row2 = new LinearLayout(this);
        row2.setGravity(Gravity.CENTER_VERTICAL);
        TextView ct = chip();
        row2.addView(ct, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView bars = chip();
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(0, -2, 1f);
        bl.leftMargin = dp(6);
        row2.addView(bars, bl);
        Runnable showBars = () -> {
            boolean on = TouchRate.barsLocked(this, pkg);
            bars.setText("BARS  " + (on ? "LOCK" : "AUTO"));
            bars.setTextColor(on ? TEXT : DIM);
        };
        showBars.run();
        bars.setOnClickListener(v -> {
            if (!PerfModes.canWrite(this)) { toast("Grant the permission first (the card above)"); return; }
            boolean on = !TouchRate.barsLocked(this, pkg);
            TouchRate.lockBars(this, pkg, on);
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            showBars.run();
            if (on) toast("In this game a swipe no longer pulls the status / navigation bar");
            String err = GameWatcher.sync(this);
            if (err != null) toast(err);
        });
        TextView boost = chip();
        LinearLayout.LayoutParams bol = new LinearLayout.LayoutParams(0, -2, 1f);
        bol.leftMargin = dp(6);
        row2.addView(boost, bol);
        Runnable showBoost = () -> {
            int b = Boost.get(this, pkg);
            boost.setText("BOOST  " + Boost.NAMES[b]);
            boost.setTextColor(b == 0 ? DIM : 0xffffb74d);
        };
        showBoost.run();
        boost.setOnClickListener(v -> {
            if (!PerfModes.canWrite(this)) { toast("Grant the permission first (the card above)"); return; }
            int b = (Boost.get(this, pkg) + 1) % Boost.NAMES.length;
            Boost.put(this, pkg, b);
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            showBoost.run();
            if (b == 1) toast("Experimental: the ROM's game boost (more heat). RUN / CPU / GPU are its three profiles");
            String err = GameWatcher.sync(this);
            if (err != null) toast(err);
        });
        TextView byp = chip();
        Runnable showByp = () -> {
            boolean on = Bypass.forGame(this, pkg);
            byp.setText("CHARGING  " + (on ? "BYPASS" : "NORMAL"));
            byp.setTextColor(on ? TEXT : DIM);
        };
        showByp.run();
        byp.setOnClickListener(v -> {
            if (!PerfModes.canWrite(this)) { toast("Grant the permission first (the card above)"); return; }
            boolean on = !Bypass.forGame(this, pkg);
            Bypass.setForGame(this, pkg, on);
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            showByp.run();
            if (on) toast("Experimental: charging slows down while this game is in front. Afterwards replug the cable for fast charging");
            String err = GameWatcher.sync(this);
            if (err != null) toast(err);
        });
        TextView test = chip();
        test.setText("TEST");
        test.setTextColor(DIM);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
        tl.leftMargin = dp(6);
        row2.addView(test, tl);
        // the game mode's other touch params: sensitivity, follow-hand speed, edge protection (Nubia's own per-game keys)
        LinearLayout row3 = new LinearLayout(this);
        TextView tSen = chip(), tFol = chip(), tEdge = chip();
        row3.addView(tSen, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout.LayoutParams l3 = new LinearLayout.LayoutParams(0, -2, 1f);
        l3.leftMargin = dp(6);
        row3.addView(tFol, l3);
        LinearLayout.LayoutParams l4 = new LinearLayout.LayoutParams(0, -2, 1f);
        l4.leftMargin = dp(6);
        row3.addView(tEdge, l4);
        Runnable showParams = () -> {
            String sv = TouchRate.getStr(this, TouchRate.SEN, pkg), fv = TouchRate.getStr(this, TouchRate.FOLLOW, pkg);
            int e = TouchRate.edge(this, pkg);
            tSen.setText("SENS  " + (sv == null ? "AUTO" : signed(TouchRate.level(this, TouchRate.SEN, pkg))));
            tSen.setTextColor(sv == null ? DIM : TEXT);
            tFol.setText("FOLLOW  " + (fv == null ? "AUTO" : signed(TouchRate.level(this, TouchRate.FOLLOW, pkg))));
            tFol.setTextColor(fv == null ? DIM : TEXT);
            tEdge.setText("EDGE  " + TouchRate.EDGE_NAMES[e]);
            tEdge.setTextColor(e == 0 ? DIM : TEXT);
        };
        showParams.run();
        // AUTO -> -2 -> -1 -> 0 -> +1 -> +2 -> AUTO
        java.util.function.BiConsumer<View, String> step = (v, key) -> {
            if (!PerfModes.canWrite(this)) { toast("Grant the permission first (the card above)"); return; }
            String cur = TouchRate.getStr(this, key, pkg);
            String next = cur == null ? "-2" : TouchRate.level(this, key, pkg) >= 2 ? null : String.valueOf(TouchRate.level(this, key, pkg) + 1);
            if (!TouchRate.setStr(this, key, pkg, next)) { toast("Could not change the setting"); return; }
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            String err = GameWatcher.sync(this);
            if (err != null) toast(err);
            showParams.run();
        };
        tSen.setOnClickListener(v -> step.accept(v, TouchRate.SEN));
        tFol.setOnClickListener(v -> step.accept(v, TouchRate.FOLLOW));
        tEdge.setOnClickListener(v -> {
            if (!PerfModes.canWrite(this)) { toast("Grant the permission first (the card above)"); return; }
            int e = (TouchRate.edge(this, pkg) + 1) % TouchRate.EDGES.length;
            if (!TouchRate.setStr(this, TouchRate.EDGE, pkg, TouchRate.EDGES[e])) { toast("Could not change the setting"); return; }
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            String err = GameWatcher.sync(this);
            if (err != null) toast(err);
            showParams.run();
        });
        LinearLayout.LayoutParams r2 = new LinearLayout.LayoutParams(-1, -2);
        r2.topMargin = dp(6);
        // three to a row: TOUCH SENS FOLLOW / EDGE BARS BOOST; the touch test as a link below
        row2.removeAllViews(); row3.removeAllViews();
        View[] order = {ct, tSen, tFol, tEdge, bars, boost};
        for (int k = 0; k < order.length; k++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            if (k % 3 != 0) lp.leftMargin = dp(6);
            (k < 3 ? row2 : row3).addView(order[k], lp);
        }
        col.addView(row2, r2);
        LinearLayout.LayoutParams r3 = new LinearLayout.LayoutParams(-1, -2);
        r3.topMargin = dp(6);
        col.addView(row3, r3);
        LinearLayout row4 = new LinearLayout(this);
        row4.addView(byp, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout.LayoutParams r4 = new LinearLayout.LayoutParams(-1, -2);
        r4.topMargin = dp(6);
        col.addView(row4, r4);
        test.setText("TOUCH TEST  ›");
        test.setBackground(null);
        test.setGravity(Gravity.END);
        test.setTextSize(11);
        LinearLayout.LayoutParams tr = new LinearLayout.LayoutParams(-1, -2);
        tr.topMargin = dp(2);
        col.addView(test, tr);
        Runnable showTouch = () -> {
            int t = TouchRate.get(this, pkg);
            ct.setText("TOUCH  " + (t == 0 ? "AUTO" : "MAX"));
            ct.setTextColor(t == 0 ? DIM : TEXT);
        };
        showTouch.run();
        // measures the rate the screen reports touches at; long press: a scan of the touch setup, copied
        test.setOnClickListener(v -> startActivity(new Intent(this, TouchTestActivity.class)));
        test.setOnLongClickListener(v -> {
            toast("Scanning the touch setup…");
            new Thread(() -> {
                String r = TouchRate.scan(this, pkg);
                h.post(() -> {
                    ((ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("touch scan", r));
                    android.widget.ScrollView sv = new android.widget.ScrollView(this);
                    TextView tv = text(r, 11, TEXT, false);
                    tv.setTextIsSelectable(true);
                    tv.setTypeface(android.graphics.Typeface.MONOSPACE);
                    tv.setPadding(dp(16), dp(12), dp(16), dp(12));
                    sv.addView(tv);
                    new android.app.AlertDialog.Builder(this).setTitle("Touch scan (copied)").setView(sv)
                            .setPositiveButton("OK", null).show();
                });
            }).start();
            return true;
        });
        ct.setOnClickListener(v -> {
            if (!PerfModes.canWrite(this)) { toast("Grant the permission first (the card above)"); return; }
            int t = TouchRate.get(this, pkg) > 0 ? 0 : 960;
            if (!TouchRate.set(this, pkg, t)) { toast("Could not change the setting"); return; }
            String err = GameWatcher.sync(this);   // the watcher turns Nubia's game scene on for this game
            if (err != null) toast(err);
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            showTouch.run();
        });
        Runnable show = () -> {
            int f = Tweaks.fps(this, pkg), r = Tweaks.res(this, pkg), z = Tweaks.hz(this, pkg);
            cf.setText("FPS  " + (f == 0 ? "OFF" : f));
            cf.setTextColor(f == 0 ? DIM : TEXT);
            cr.setText("RES  " + r + "%");
            cr.setTextColor(r == 100 ? DIM : TEXT);
            ch.setText("SCREEN  " + (z == 0 ? "AUTO" : z + "Hz"));
            ch.setTextColor(z == 0 ? DIM : TEXT);
        };
        show.run();
        int no = Tweaks.forbidden(this, pkg);
        if ((no & Tweaks.NO_FPS) != 0) { cf.setAlpha(0.4f); cf.setOnClickListener(v -> toast("This game forbids Android to cap its FPS: use the game's own setting")); }
        else cf.setOnClickListener(v -> intervene(pkg, Tweaks.next(Tweaks.FPS, Tweaks.fps(this, pkg)), Tweaks.res(this, pkg), show));
        if ((no & Tweaks.NO_RES) != 0) { cr.setAlpha(0.4f); cr.setOnClickListener(v -> toast("This game forbids Android to lower its resolution: use the game's own setting")); }
        else cr.setOnClickListener(v -> intervene(pkg, Tweaks.fps(this, pkg), Tweaks.next(Tweaks.RES, Tweaks.res(this, pkg)), show));
        ch.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            int z = Tweaks.next(Tweaks.rates(this), Tweaks.hz(this, pkg));
            Tweaks.prefs(this).edit().putInt("hz_" + pkg, z).apply();
            show.run();
            String e = GameWatcher.sync(this);
            if (e != null) toast("Screen rate: " + e);
        });
        if (no != 0) {
            TextView n = text("The game handles " + ((no & Tweaks.NO_FPS) != 0 && (no & Tweaks.NO_RES) != 0 ? "FPS and resolution" : (no & Tweaks.NO_FPS) != 0 ? "FPS" : "resolution") + " itself: use its own settings for that.", 11, DIM, false);
            n.setPadding(dp(2), dp(6), 0, 0);
            col.addView(n);
        } else if (!Tweaks.markedGame(this, pkg)) {
            TextView n = text("Not marked as a game by its maker: Android may ignore FPS and RES for it.", 11, DIM, false);
            n.setPadding(dp(2), dp(6), 0, 0);
            col.addView(n);
        }
        return col;
    }

    void intervene(String pkg, int fps, int res, Runnable show) {
        if (!Grant.shizukuRunning() || !Grant.shizukuAllowed()) { toast("FPS and RES are set through Shizuku: start it and allow Game Space"); return; }
        new Thread(() -> {
            String out = Tweaks.applyInterventions(this, pkg, fps, res);
            h.post(() -> {
                show.run();
                toast(out.isEmpty() ? "Saved: restart the game to apply" : out);
            });
        }).start();
    }

    // ---- other apps, to add: their own screen with a list that only builds the rows on screen
    void rebuildAdd() { if (picker != null) picker.refilter(); }

    void openPicker() {
        if (pickerDlg != null) return;
        android.app.Dialog d = new android.app.Dialog(this, android.R.style.Theme_DeviceDefault_NoActionBar);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setBackgroundColor(BG);
        col.setPadding(dp(16), dp(18), dp(16), 0);
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = text("ADD GAMES", 22, TEXT, true);
        t.setLetterSpacing(0.1f);
        head.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView close = text("✕", 22, DIM, true);
        close.setPadding(dp(12), dp(6), dp(6), dp(6));
        close.setOnClickListener(v -> d.dismiss());
        head.addView(close);
        col.addView(head);
        EditText search = new EditText(this);
        search.setHint("Search installed apps");
        search.setHintTextColor(DIM);
        search.setTextColor(TEXT);
        search.setSingleLine(true);
        search.setTextSize(15 * S);
        Hud sb = new Hud(getResources().getDisplayMetrics().density * S, LINE);
        sb.cut = 8;
        search.setBackground(sb);
        search.setPadding(dp(14), dp(12), dp(14), dp(12));
        search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH | android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        search.setOnEditorActionListener((v, act, ev) -> { hideKeyboard(v); return true; });
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence x, int a, int b2, int c2) {}
            public void onTextChanged(CharSequence x, int a, int b2, int c2) {}
            public void afterTextChanged(Editable e) { filter = e.toString().toLowerCase(Locale.ROOT).trim(); rebuildAdd(); }
        });
        col.addView(search, gap(12));
        android.widget.ListView lv = new android.widget.ListView(this);
        lv.setDivider(null);
        lv.setVerticalScrollBarEnabled(false);
        lv.setSelector(new android.graphics.drawable.ColorDrawable(0));
        picker = new Picker();
        lv.setAdapter(picker);
        LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(-1, 0, 1f);
        ll.topMargin = dp(6);
        col.addView(lv, ll);
        col.setFocusableInTouchMode(true);
        d.setContentView(col);
        android.view.Window w = d.getWindow();
        if (w != null) {
            w.setStatusBarColor(BG);
            w.setNavigationBarColor(BG);
            w.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN | android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        searchBox = search;
        d.setOnDismissListener(x -> { pickerDlg = null; picker = null; searchBox = null; filter = ""; apps.clear(); });
        pickerDlg = d;
        d.show();
        col.requestFocus();
        loadApps();
    }

    class Picker extends android.widget.BaseAdapter {
        final List<App> rows = new ArrayList<>();

        void refilter() {
            rows.clear();
            Set<String> picked = Games.picked(MainActivity.this);
            for (App a : apps) {
                if (picked.contains(a.pkg)) continue;
                if (!filter.isEmpty() && !a.label.toLowerCase(Locale.ROOT).contains(filter) && !a.pkg.contains(filter)) continue;
                rows.add(a);
            }
            notifyDataSetChanged();
        }

        public int getCount() { return Math.max(1, rows.size()); }
        public Object getItem(int i) { return rows.isEmpty() ? null : rows.get(i); }
        public long getItemId(int i) { return i; }
        @Override public int getViewTypeCount() { return 2; }
        @Override public int getItemViewType(int i) { return rows.isEmpty() ? 1 : 0; }

        public View getView(int i, View cv, android.view.ViewGroup parent) {
            if (rows.isEmpty()) {
                TextView e = cv instanceof TextView ? (TextView) cv : text("", 13, DIM, false);
                e.setText(apps.isEmpty() ? "Loading apps…" : "Nothing found");
                e.setPadding(dp(8), dp(12), 0, 0);
                return e;
            }
            Row r = cv != null && cv.getTag() instanceof Row ? (Row) cv.getTag() : new Row();
            r.bind(rows.get(i));
            return r.view;
        }
    }

    // one row of the list; its icon is made when the row first shows (and kept while the list is open)
    class Row {
        final LinearLayout view = new LinearLayout(MainActivity.this);
        final ImageView ic = new ImageView(MainActivity.this);
        final TextView name = text("", 15, TEXT, false), sub = text("", 11, DIM, false);
        final TextView add = button("+ ADD", CARD2, TEXT);
        App app;

        Row() {
            view.setGravity(Gravity.CENTER_VERTICAL);
            view.setPadding(dp(8), dp(8), dp(8), dp(8));
            view.addView(ic, new LinearLayout.LayoutParams(dp(36), dp(36)));
            LinearLayout nc = new LinearLayout(MainActivity.this);
            nc.setOrientation(LinearLayout.VERTICAL);
            nc.setPadding(dp(12), 0, dp(8), 0);
            name.setSingleLine(true);
            sub.setSingleLine(true);
            nc.addView(name);
            nc.addView(sub);
            view.addView(nc, new LinearLayout.LayoutParams(0, -2, 1f));
            add.setPadding(dp(12), dp(6), dp(12), dp(6));
            view.addView(add);
            View.OnClickListener go = v -> {
                if (app == null || picker == null) return;
                v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                Games.set(MainActivity.this, app.pkg, true);
                picker.rows.remove(app);
                picker.notifyDataSetChanged();
                rebuildGames();
            };
            add.setOnClickListener(go);
            view.setOnClickListener(go);
            view.setTag(this);
        }

        void bind(App a) {
            app = a;
            name.setText(a.label);
            sub.setText(a.pkg);
            if (a.icon != null) { ic.setImageDrawable(a.icon); return; }
            ic.setImageDrawable(null);
            iconLoader.execute(() -> {
                if (a.icon == null) a.icon = small(a.ri.loadIcon(getPackageManager()));
                h.post(() -> { if (app == a) ic.setImageDrawable(a.icon); });
            });
        }
    }

    // ---- live numbers: the GPU limit (Adreno: max_pwrlevel into the frequency table), the clocks, load, heat, memory
    void updateLive() {
        Stats s = stats;
        if (s.gpuCapMhz < 0) { gpuNum.setText("n/a"); gpuSub.setText("not readable on this phone"); }
        else {
            int top = s.gpuTopMhz;
            gpuNum.setText(s.gpuCapMhz + " MHz");
            gpuNum.setTextColor(s.gpuCapMhz >= top * 0.7 ? GREEN : s.gpuCapMhz >= top * 0.5 ? YELLOW : RED);
            gpuSub.setText(String.format(Locale.ROOT, "of %d MHz · level %d%s", top, s.gpuLevel,
                    s.gpuWhy.equals("T") ? " · thermal limit" : s.gpuWhy.equals("G") ? " · governor limit" : ""));
            gauge.set(top > 0 ? (float) s.gpuCapMhz / top : 0, top > 0 && s.gpuMhz > 0 ? (float) s.gpuMhz / top : 0);
        }
        if (s.cpuCapMhz > 0) {
            cpuCap.setText(String.format(Locale.ROOT, "CPU limit %.2f of %.2f GHz", s.cpuCapMhz / 1000f, s.cpuTopMhz / 1000f));
            cpuCap.setTextColor(s.cpuTopMhz > 0 && s.cpuCapMhz < s.cpuTopMhz * 0.9 ? YELLOW : DIM);
        } else cpuCap.setText("CPU limit: not readable");
        // bypass charging left on is the one setting that can stop the phone charging: say so where it is seen
        try {
            if (Bypass.on(this)) {
                cpuCap.setText("⚠ Bypass charging is ON: the battery is not charging. Tap BAT tile → or EXTRAS → RESTORE");
                cpuCap.setTextColor(RED);
            }
        } catch (Exception ignored) {}
        tGpu.set(s.gpuBusy >= 0 ? s.gpuBusy + "%" : "--", (s.gpuMhz > 0 ? s.gpuMhz + " MHz" : "--") + deg(s.gpuC), s.gpuBusy / 100f, s.gpuC);
        String cpuClk = s.cpuMhz > 0 ? String.format(Locale.ROOT, "%.2f GHz", s.cpuMhz / 1000f) : "--";
        if (s.cpuLoad >= 0) tCpu.set(s.cpuLoad + "%", cpuClk + deg(s.cpuC), s.cpuLoad / 100f, s.cpuC);
        else tCpu.set(cpuClk, "load: Shizuku" + deg(s.cpuC), s.cpuTopMhz > 0 ? (float) s.cpuMhz / s.cpuTopMhz : -1, s.cpuC);
        if (s.ramTotal > 0) tRam.set(String.format(Locale.ROOT, "%.1f GB", s.ramUsed / 1073741824f),
                String.format(Locale.ROOT, "of %.0f GB", s.ramTotal / 1073741824f), (float) s.ramUsed / s.ramTotal, -1);
        // battery: power now (drawn, or "+" going in while charging), charge, temperature; the bar is the charge
        tBat.set(s.watts > 0 ? String.format(Locale.ROOT, "%s%.1fW", s.charging ? "+" : "", s.watts) : "--",
                (s.batPct >= 0 ? s.batPct + "%" : "") + deg(s.batC), s.batPct >= 0 ? 1f - s.batPct / 100f : -1, s.batC > 0 ? s.batC + 15 : -1);
    }

    static String deg(float t) { return t > 0 ? String.format(Locale.ROOT, " · %.0f°", t) : ""; }

    static int heat(float t) { return t >= 70 ? 0xffff4d3d : t >= 55 ? YELLOW : GREEN; }

    // ======== views

    // a HUD frame: chamfered corners, a dark gradient, a thin neon edge with brighter corner brackets
    static class Hud extends Drawable {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        final float d;
        int edge, fill1 = 0xf0171a20, fill2 = 0xf00f1115;
        float cut = 12;

        Hud(float density, int edge) { d = density; this.edge = edge; }

        Path shape(RectF r, float c) {
            Path pa = new Path();
            pa.moveTo(r.left + c, r.top); pa.lineTo(r.right, r.top); pa.lineTo(r.right, r.bottom - c);
            pa.lineTo(r.right - c, r.bottom); pa.lineTo(r.left, r.bottom); pa.lineTo(r.left, r.top + c); pa.close();
            return pa;
        }

        @Override
        public void draw(Canvas c) {
            Rect b = getBounds();
            float c0 = cut * d, s = d;
            RectF r = new RectF(b.left + s / 2, b.top + s / 2, b.right - s / 2, b.bottom - s / 2);
            Path pa = shape(r, c0);
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(0, b.top, 0, b.bottom, fill1, fill2, Shader.TileMode.CLAMP));
            c.drawPath(pa, p);
            p.setShader(null);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(s);
            p.setColor((edge & 0x00ffffff) | 0x55000000);
            c.drawPath(pa, p);
            // brackets on the cut corners
            p.setStrokeWidth(2 * s);
            p.setColor(edge);
            p.setStrokeCap(Paint.Cap.SQUARE);
            float k = 14 * d;
            c.drawLine(r.left, r.top + c0 + k, r.left, r.top + c0, p);
            c.drawLine(r.left, r.top + c0, r.left + c0, r.top, p);
            c.drawLine(r.left + c0, r.top, r.left + c0 + k, r.top, p);
            c.drawLine(r.right, r.bottom - c0 - k, r.right, r.bottom - c0, p);
            c.drawLine(r.right, r.bottom - c0, r.right - c0, r.bottom, p);
            c.drawLine(r.right - c0, r.bottom, r.right - c0 - k, r.bottom, p);
        }

        @Override public void setAlpha(int a) {}
        @Override public void setColorFilter(ColorFilter f) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    // the backdrop: a grid and two glows (still: no animation, nothing redrawn)
    static class Backdrop extends View {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        final long t0 = SystemClock.uptimeMillis();
        final float d = getResources().getDisplayMetrics().density * S;

        Backdrop(Context c) { super(c); }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), hh = getHeight(), t = 0;
            c.drawColor(BG);
            float gx = w * (0.82f + 0.06f * (float) Math.sin(t * 0.4)), gy = hh * (0.06f + 0.03f * (float) Math.cos(t * 0.3));
            int a = (int) (0x38 + 0x14 * Math.sin(t * 1.1));
            p.setShader(new RadialGradient(gx, gy, w * 0.95f, (a << 24) | 0xe0322b, 0, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, hh, p);
            p.setShader(new RadialGradient(w * 0.1f, hh * (0.85f + 0.04f * (float) Math.sin(t * 0.25)), w * 0.8f, 0x1c3d8bfd, 0, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, hh, p);
            p.setShader(null);
            float step = 30 * d, off = (t * 10 * d) % step;
            p.setStrokeWidth(1);
            p.setColor(0x0cffffff);
            for (float x = 0; x < w; x += step) c.drawLine(x, 0, x, hh, p);
            for (float y = off - step; y < hh; y += step) c.drawLine(0, y, w, y, p);
        }
    }

    // a ring: the allowed share (outer, coloured, glowing) with ticks, and the clock now (inner, white)
    static class Gauge extends View {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        float limit, clock, shownLimit, shownClock;

        Gauge(Context c) { super(c); p.setStrokeCap(Paint.Cap.ROUND); }

        void set(float l, float c) { limit = Math.max(0, Math.min(1, l)); clock = Math.max(0, Math.min(1, c)); invalidate(); }

        @Override
        protected void onDraw(Canvas c) {
            shownLimit += (limit - shownLimit) * 0.15f;
            shownClock += (clock - shownClock) * 0.15f;
            float w = getWidth(), s = w * 0.085f, cx = w / 2, cy = getHeight() / 2;
            RectF r = new RectF(s * 1.4f, s * 1.4f, w - s * 1.4f, getHeight() - s * 1.4f);
            p.setStyle(Paint.Style.STROKE);
            // ticks
            p.setStrokeWidth(s * 0.18f);
            p.setColor(0x44ffffff);
            float ro = w / 2 - s * 0.2f, ri = ro - s * 0.6f;
            for (int i = 0; i <= 18; i++) {
                double an = Math.toRadians(135 + 270 * i / 18.0);
                c.drawLine(cx + (float) Math.cos(an) * ri, cy + (float) Math.sin(an) * ri, cx + (float) Math.cos(an) * ro, cy + (float) Math.sin(an) * ro, p);
            }
            p.setStrokeWidth(s);
            p.setShadowLayer(0, 0, 0, 0);
            p.setColor(LINE);
            c.drawArc(r, 135, 270, false, p);
            int col = shownLimit >= 0.7f ? GREEN : shownLimit >= 0.5f ? YELLOW : RED;
            p.setColor(col);
            p.setShadowLayer(s * 1.2f, 0, 0, col);
            c.drawArc(r, 135, 270 * shownLimit, false, p);
            p.setShadowLayer(0, 0, 0, 0);
            RectF r2 = new RectF(s * 3f, s * 3f, w - s * 3f, getHeight() - s * 3f);
            p.setStrokeWidth(s * 0.45f);
            p.setColor(0x66ffffff);
            c.drawArc(r2, 135, 270 * shownClock, false, p);
            p.setStyle(Paint.Style.FILL);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
            p.setTextSize(w * 0.2f);
            p.setColor(TEXT);
            c.drawText(Math.round(shownLimit * 100) + "%", cx, cy + w * 0.07f, p);
            if (Math.abs(limit - shownLimit) > 0.002f || Math.abs(clock - shownClock) > 0.002f) postInvalidateOnAnimation();
        }
    }

    // a stat tile: name, big value, a small line and an animated bar
    static class Tile extends View {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        final float d = getResources().getDisplayMetrics().density * S;
        final String name;
        String value = "--", sub = "";
        float frac = -1, shown, temp = -1;

        Tile(Context c, String n) {
            super(c);
            name = n;
            Hud bg = new Hud(d, LINE);
            bg.cut = 8; bg.fill1 = 0xc01d2128; bg.fill2 = 0xc0121418;
            setBackground(bg);
            p.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        }

        void set(String v, String s, float f, float t) { value = v; sub = s; frac = f; temp = t; invalidate(); }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), pad = 8 * d;
            p.setTextSize(10 * d); p.setLetterSpacing(0.2f); p.setColor(RED);
            c.drawText(name, pad, 17 * d, p);
            if (temp > 0) {
                p.setTextAlign(Paint.Align.RIGHT); p.setColor(heat(temp));
                c.drawText("●", w - pad, 17 * d, p);
                p.setTextAlign(Paint.Align.LEFT);
            }
            p.setLetterSpacing(0);
            float vs = 20 * d;
            p.setTextSize(vs);
            while (vs > 11 * d && p.measureText(value) > w - 2 * pad) { vs -= d; p.setTextSize(vs); }
            p.setColor(TEXT);
            c.drawText(value, pad, 41 * d, p);
            p.setTextSize(10 * d); p.setColor(DIM);
            String s = sub;
            while (s.length() > 3 && p.measureText(s) > w - 2 * pad) s = s.substring(0, s.length() - 2);
            c.drawText(s, pad, 55 * d, p);
            float by = getHeight() - 10 * d;
            p.setColor(LINE);
            c.drawRect(pad, by, w - pad, by + 3 * d, p);
            if (frac >= 0) {
                shown += (Math.min(1, frac) - shown) * 0.18f;
                int col = shown >= 0.9f ? 0xffff4d3d : shown >= 0.6f ? YELLOW : GREEN;
                p.setColor(col);
                p.setShadowLayer(4 * d, 0, 0, col);
                c.drawRect(pad, by, pad + (w - 2 * pad) * shown, by + 3 * d, p);
                p.setShadowLayer(0, 0, 0, 0);
                if (Math.abs(frac - shown) > 0.003f) postInvalidateOnAnimation();
            }
        }
    }

    // an on / off switch with a sliding knob
    class Toggle extends View {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        boolean on;
        float pos;
        ValueAnimator anim;

        Toggle(Context c) { super(c); }

        void set(boolean v) {
            if (v == on && anim == null && pos == (v ? 1 : 0)) return;
            on = v;
            if (anim != null) anim.cancel();
            anim = ValueAnimator.ofFloat(pos, v ? 1 : 0);
            anim.setDuration(240);
            anim.setInterpolator(new OvershootInterpolator(1.6f));
            anim.addUpdateListener(a -> { pos = (float) a.getAnimatedValue(); invalidate(); });
            anim.start();
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), hh = getHeight(), r = hh / 2, m = 3 * getResources().getDisplayMetrics().density * S;
            int col = (Integer) new ArgbEvaluator().evaluate(Math.max(0, Math.min(1, pos)), LINE, BLUE);
            p.setColor(col);
            c.drawRoundRect(new RectF(m, m, w - m, hh - m), r, r, p);
            p.setShadowLayer(0, 0, 0, 0);
            p.setColor(0xffffffff);
            float kx = m + (r - m) + pos * (w - 2 * r);
            c.drawCircle(kx, hh / 2, r - m * 2, p);
        }
    }

    interface Pick { boolean pick(int mode); }

    // ECO | BALANCE | MAX with a glowing indicator that slides to the picked mode
    class ModeSwitch extends View {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        final String[] names = {"ECO", "BALANCE", "MAX"};
        final int[] colors = {GREEN, BLUE, RED};
        final float d = getResources().getDisplayMetrics().density * S;
        final boolean enabled;
        int sel;
        float pos;
        int col;
        Pick onPick;

        ModeSwitch(Context c, int sel, boolean enabled) {
            super(c);
            this.sel = Math.max(0, Math.min(2, sel));
            this.enabled = enabled;
            pos = this.sel;
            col = colors[this.sel];
            setAlpha(enabled ? 1f : 0.45f);
            p.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), hh = getHeight(), cw = w / 3, m = 3 * d;
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xff111317);
            c.drawRoundRect(new RectF(0, 0, w, hh), 10 * d, 10 * d, p);
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(d); p.setColor(LINE);
            c.drawRoundRect(new RectF(d / 2, d / 2, w - d / 2, hh - d / 2), 10 * d, 10 * d, p);
            p.setStyle(Paint.Style.FILL);
            RectF ind = new RectF(pos * cw + m, m, pos * cw + cw - m, hh - m);
            p.setShader(new LinearGradient(0, ind.top, 0, ind.bottom, lighten(col), col, Shader.TileMode.CLAMP));
            p.setShadowLayer(8 * d, 0, 0, (col & 0x00ffffff) | 0xaa000000);
            c.drawRoundRect(ind, 8 * d, 8 * d, p);
            p.setShader(null);
            p.setShadowLayer(0, 0, 0, 0);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTextSize(13 * d);
            p.setLetterSpacing(0.12f);
            for (int i = 0; i < 3; i++) {
                float near = Math.max(0, 1 - Math.abs(pos - i));
                p.setColor((Integer) new ArgbEvaluator().evaluate(near, DIM, 0xffffffff));
                c.drawText(names[i], cw * i + cw / 2, hh / 2 + 4.5f * d, p);
            }
        }

        int lighten(int c) {
            int r = Math.min(255, ((c >> 16) & 255) + 50), g = Math.min(255, ((c >> 8) & 255) + 50), b = Math.min(255, (c & 255) + 50);
            return 0xff000000 | (r << 16) | (g << 8) | b;
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) return true;
            if (e.getActionMasked() != MotionEvent.ACTION_UP) return true;
            int i = Math.max(0, Math.min(2, (int) (e.getX() / (getWidth() / 3f))));
            if (i == sel) return true;
            if (onPick != null && !onPick.pick(i)) return true;
            final int from = col;
            sel = i;
            ValueAnimator a = ValueAnimator.ofFloat(pos, i);
            a.setDuration(320);
            a.setInterpolator(new OvershootInterpolator(1.3f));
            a.addUpdateListener(v -> {
                pos = (float) v.getAnimatedValue();
                col = (Integer) new ArgbEvaluator().evaluate(v.getAnimatedFraction(), from, colors[sel]);
                invalidate();
            });
            a.start();
            return true;
        }
    }
}
