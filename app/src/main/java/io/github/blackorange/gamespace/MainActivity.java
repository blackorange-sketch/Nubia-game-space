package io.github.blackorange.gamespace;

import android.app.Activity;
import android.content.pm.PackageManager;
import android.content.pm.ProviderInfo;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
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
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.io.BufferedReader;
import java.io.FileReader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

// One screen: what the system sees (who answers at Nubia's Game Space address, the GPU clock limit right now) and the
// installed apps with a tick for each game.
public class MainActivity extends Activity {
    static final int BG = 0xff111316, CARD = 0xff1c1f24, TEXT = 0xffeceff3, DIM = 0xff9aa3ad, ACCENT = 0xffe0322b, OK = 0xff4cc46a, WARN = 0xffe8b23a;

    final Handler h = new Handler(Looper.getMainLooper());
    TextView status, gpu;
    final List<App> apps = new ArrayList<>();
    final List<App> shown = new ArrayList<>();
    Adapter adapter;
    String filter = "";

    static class App { String label, pkg; Drawable icon; ResolveInfo ri; }

    int dp(float v) { return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()); }

    TextView text(String s, float size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(size); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        return t;
    }

    View card(View... children) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(14), dp(12), dp(14), dp(12));
        GradientDrawable g = new GradientDrawable();
        g.setColor(CARD); g.setCornerRadius(dp(10));
        l.setBackground(g);
        for (View v : children) l.addView(v);
        return l;
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setPadding(dp(16), dp(18), dp(16), 0);

        TextView title = text("GAME SPACE", 26, ACCENT, true);
        title.setLetterSpacing(0.08f);
        root.addView(title);
        TextView sub = text("Tick your games: Nubia's game detection then treats them as games (game performance profile, game features).", 13, DIM, false);
        sub.setPadding(0, dp(2), 0, dp(12));
        root.addView(sub);

        status = text("", 13, TEXT, false);
        gpu = text("", 13, TEXT, false);
        gpu.setPadding(0, dp(6), 0, 0);
        TextView hint = text("After the first install or a change, close the game fully (or restart the phone once) so the system reads the list again.", 12, DIM, false);
        hint.setPadding(0, dp(6), 0, 0);
        View c = card(status, gpu, hint);
        root.addView(c);

        EditText search = new EditText(this);
        search.setHint("Search apps");
        search.setHintTextColor(DIM);
        search.setTextColor(TEXT);
        search.setSingleLine(true);
        search.setTextSize(15);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, -2);
        sl.topMargin = dp(10);
        root.addView(search, sl);
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b2, int c2) {}
            public void onTextChanged(CharSequence s, int a, int b2, int c2) {}
            public void afterTextChanged(Editable e) { filter = e.toString().toLowerCase(Locale.ROOT).trim(); refilter(); }
        });

        ListView list = new ListView(this);
        list.setDivider(null);
        adapter = new Adapter();
        list.setAdapter(adapter);
        root.addView(list, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(root);

        Games.picked(this);   // (defaults on first start)
        Games.notifySystem(this);
        loadApps();
        updateStatus();
    }

    @Override protected void onResume() { super.onResume(); h.post(tick); }
    @Override protected void onPause() { super.onPause(); h.removeCallbacks(tick); }

    final Runnable tick = new Runnable() { public void run() { updateGpu(); h.postDelayed(this, 1000); } };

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
            final Set<String> picked = Games.picked(this);
            Collections.sort(l, (x, y) -> {
                boolean px = picked.contains(x.pkg), py = picked.contains(y.pkg);
                if (px != py) return px ? -1 : 1;
                return x.label.compareToIgnoreCase(y.label);
            });
            h.post(() -> { apps.clear(); apps.addAll(l); refilter(); });
        }).start();
    }

    void refilter() {
        shown.clear();
        for (App a : apps) if (filter.isEmpty() || a.label.toLowerCase(Locale.ROOT).contains(filter) || a.pkg.contains(filter)) shown.add(a);
        adapter.notifyDataSetChanged();
    }

    void updateStatus() {
        ProviderInfo pi = getPackageManager().resolveContentProvider(Games.AUTHORITY, 0);
        String owner = pi != null ? pi.packageName : null;
        int n = Games.components(this).size();
        if (getPackageName().equals(owner)) {
            status.setText("● The game list is served by this app: " + n + " game(s).");
            status.setTextColor(OK);
        } else if (owner != null) {
            status.setText("● Nubia's own Game Space (" + owner + ") answers at this address: this app is not needed on this phone.");
            status.setTextColor(WARN);
        } else {
            status.setText("● Nobody answers at the Game Space address.");
            status.setTextColor(WARN);
        }
    }

    // the GPU's clock limit now (Adreno: max_pwrlevel into the frequency table) and the clock
    void updateGpu() {
        String base = "/sys/class/kgsl/kgsl-3d0/";
        long lvl = readLong(base + "max_pwrlevel"), cur = readLong(base + "devfreq/cur_freq");
        String freqs = readLine(base + "devfreq/available_frequencies");
        if (lvl < 0 || freqs == null) { gpu.setText("GPU clock: not readable on this phone"); gpu.setTextColor(DIM); return; }
        List<Long> t = new ArrayList<>();
        for (String s : freqs.trim().split("\\s+")) try { t.add(Long.parseLong(s)); } catch (NumberFormatException ignored) {}
        Collections.sort(t, Collections.reverseOrder());
        long cap = lvl < t.size() ? t.get((int) lvl) / 1000000 : -1, top = t.isEmpty() ? -1 : t.get(0) / 1000000;
        gpu.setText(String.format(Locale.ROOT, "GPU limit now: %d of %d MHz (level %d)%s", cap, top, lvl, cur > 0 ? String.format(Locale.ROOT, ", clock %d MHz", cur / 1000000) : ""));
        gpu.setTextColor(cap >= top * 0.7 ? OK : TEXT);
    }

    static long readLong(String p) {
        String s = readLine(p);
        try { return s == null ? -1 : Long.parseLong(s.trim().split("\\s+")[0]); } catch (NumberFormatException e) { return -1; }
    }

    static String readLine(String p) {
        try (BufferedReader r = new BufferedReader(new FileReader(p))) { return r.readLine(); } catch (Exception e) { return null; }
    }

    class Adapter extends BaseAdapter {
        public int getCount() { return shown.size(); }
        public Object getItem(int i) { return shown.get(i); }
        public long getItemId(int i) { return i; }

        public View getView(int i, View v, ViewGroup parent) {
            Row r;
            if (v == null) { r = new Row(); v = r.root; v.setTag(r); } else r = (Row) v.getTag();
            final App a = shown.get(i);
            r.label.setText(a.label);
            r.pkg.setText(a.pkg);
            if (a.icon == null) a.icon = a.ri.loadIcon(getPackageManager());
            r.icon.setImageDrawable(a.icon);
            r.check.setOnCheckedChangeListener(null);
            r.check.setChecked(Games.picked(MainActivity.this).contains(a.pkg));
            r.check.setOnCheckedChangeListener((cb, on) -> { Games.set(MainActivity.this, a.pkg, on); updateStatus(); });
            v.setOnClickListener(x -> r.check.toggle());
            return v;
        }
    }

    class Row {
        final LinearLayout root = new LinearLayout(MainActivity.this);
        final ImageView icon = new ImageView(MainActivity.this);
        final TextView label = text("", 15, TEXT, true), pkg = text("", 11, DIM, false);
        final CheckBox check = new CheckBox(MainActivity.this);

        Row() {
            root.setOrientation(LinearLayout.HORIZONTAL);
            root.setGravity(Gravity.CENTER_VERTICAL);
            root.setPadding(0, dp(6), 0, dp(6));
            root.addView(icon, new LinearLayout.LayoutParams(dp(40), dp(40)));
            LinearLayout col = new LinearLayout(MainActivity.this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setPadding(dp(12), 0, dp(8), 0);
            col.addView(label); col.addView(pkg);
            root.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
            check.setFocusable(false);
            root.addView(check);
        }
    }
}
