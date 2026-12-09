package io.github.blackorange.gamespace;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayDeque;
import java.util.Locale;

// Measures how often the screen reports a moving finger. The touch driver's own nodes are closed to apps, so this is
// the way to see whether the ROM applied a touch rate: while the test runs this app counts as a game (Games.selfTest)
// and gets the rate picked here (NubiaperformanceTouchSampleRate), like any listed game. Unbuffered dispatch hands
// over every report; the batched ones come as the event's history.
public class TouchTestActivity extends Activity {
    static final int BG = 0xff0b0c0f, TEXT = 0xffeef1f4, DIM = 0xff8d96a0, RED = 0xffe0322b, GREEN = 0xff7ee08f;
    TextView hint, rateBtn;
    Pad pad;
    int rate;
    static volatile boolean open;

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
        open = true;
        Games.selfTest(this, true);
        rate = TouchRate.get(this, getPackageName());
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setBackgroundColor(BG);
        col.setPadding(dp(16), dp(28), dp(16), dp(16));
        col.addView(text("▌TOUCH TEST", 18, TEXT, true));
        hint = text("", 12, DIM, false);
        hint.setPadding(0, dp(6), 0, dp(10));
        col.addView(hint);
        LinearLayout row = new LinearLayout(this);
        rateBtn = text("", 14, TEXT, true);
        rateBtn.setGravity(Gravity.CENTER);
        rateBtn.setPadding(dp(14), dp(10), dp(14), dp(10));
        rateBtn.setBackgroundColor(0xff1a1d22);
        rateBtn.setOnClickListener(v -> {
            if (!PerfModes.canWrite(this)) { hint.setText("Grant the permission first (main screen)"); return; }
            rate = rate > 0 ? 0 : 960;
            TouchRate.set(this, getPackageName(), rate);
            showRate();
            hint.setText("Saved. Now press Home and open Game Space again (the ROM sets the rate when a game comes to the front), then move a finger on the pad.");
            pad.reset();
        });
        row.addView(rateBtn);
        TextView clear = text("RESET", 14, DIM, true);
        clear.setGravity(Gravity.CENTER);
        clear.setPadding(dp(14), dp(10), dp(14), dp(10));
        clear.setOnClickListener(v -> pad.reset());
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, -2);
        cl.leftMargin = dp(8);
        row.addView(clear, cl);
        col.addView(row);
        TextView game = text("MEASURE IN A GAME (20 s)", 14, TEXT, true);
        game.setGravity(Gravity.CENTER);
        game.setPadding(dp(14), dp(10), dp(14), dp(10));
        game.setBackgroundColor(0xff3a1412);
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(-1, -2);
        gl.topMargin = dp(8);
        col.addView(game, gl);
        game.setOnClickListener(v -> {
            game.setEnabled(false);
            game.setText("MEASURING… open your game and swipe");
            hint.setText("Switch to the game now and keep a finger moving for a few seconds; come back here after 20 s.");
            new Thread(() -> {
                String r = TouchProbe.measure(20);
                runOnUiThread(() -> {
                    game.setEnabled(true);
                    game.setText("MEASURE IN A GAME (20 s)");
                    hint.setText(r);
                    hint.setTextIsSelectable(true);
                    ((android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(android.content.ClipData.newPlainText("touch", r));
                });
            }).start();
        });
        TextView fc = text("FPS CHECK (switch to the game within 8 s)", 13, TEXT, true);
        fc.setGravity(Gravity.CENTER);
        fc.setPadding(dp(14), dp(10), dp(14), dp(10));
        fc.setBackgroundColor(0xff1a1d22);
        LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(-1, -2);
        fl.topMargin = dp(8);
        col.addView(fc, fl);
        fc.setOnClickListener(v -> new Thread(() -> {
            String r = TouchProbe.fpsCheck();
            runOnUiThread(() -> {
                hint.setText(r);
                hint.setTextIsSelectable(true);
                ((android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(android.content.ClipData.newPlainText("fps", r));
            });
        }).start());
        pad = new Pad(this);
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(-1, 0, 1f);
        pl.topMargin = dp(12);
        col.addView(pad, pl);
        setContentView(col);
        showRate();
        hint.setText("Pick a rate, press Home, open Game Space again, then keep a finger moving on the pad: it shows how many reports a second arrive. Compare AUTO with the others.");
    }

    void showRate() { rateBtn.setText("RATE  " + (rate == 0 ? "AUTO" : "MAX") + "  ▸"); }

    @Override
    protected void onDestroy() {
        open = false;
        if (isFinishing()) {
            // leave nothing behind: this app is no game and has no rate of its own
            if (PerfModes.canWrite(this)) TouchRate.set(this, getPackageName(), 0);
            Games.selfTest(this, false);
        }
        super.onDestroy();
    }

    static final class Pad extends View {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        final ArrayDeque<Long> times = new ArrayDeque<>();   // report times (ms) in the last second
        float hz = -1, best = -1;
        long total;
        float x = -1, y = -1;

        Pad(Context c) {
            super(c);
            p.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        }

        void reset() { times.clear(); hz = -1; best = -1; total = 0; invalidate(); }

        void add(long t) {
            times.addLast(t);
            total++;
            while (!times.isEmpty() && times.peekFirst() < t - 1000) times.pollFirst();
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) { requestUnbufferedDispatch(e); times.clear(); }
            if (a == MotionEvent.ACTION_MOVE) {
                for (int i = 0; i < e.getHistorySize(); i++) add(e.getHistoricalEventTime(i));
                add(e.getEventTime());
                // a full second of movement before the number counts
                if (times.size() > 1 && times.peekLast() - times.peekFirst() >= 900) {
                    hz = (times.size() - 1) * 1000f / (times.peekLast() - times.peekFirst());
                    best = Math.max(best, hz);
                }
            }
            if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) times.clear();
            x = e.getX(); y = e.getY();
            invalidate();
            return true;
        }

        @Override
        protected void onDraw(Canvas c) {
            float d = getResources().getDisplayMetrics().density;
            c.drawColor(0xff111317);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(d);
            p.setColor(0x55e0322b);
            c.drawRect(d, d, getWidth() - d, getHeight() - d, p);
            p.setStyle(Paint.Style.FILL);
            p.setTextAlign(Paint.Align.CENTER);
            p.setColor(hz > 0 ? (hz >= 200 ? GREEN : TEXT) : DIM);
            p.setTextSize(64 * d);
            c.drawText(hz > 0 ? String.format(Locale.ROOT, "%.0f Hz", hz) : "-- Hz", getWidth() / 2f, getHeight() / 2f, p);
            p.setTextSize(15 * d);
            p.setColor(DIM);
            c.drawText(best > 0 ? String.format(Locale.ROOT, "best %.0f Hz · %d reports", best, total) : "keep a finger moving here",
                    getWidth() / 2f, getHeight() / 2f + 36 * d, p);
            if (x >= 0) { p.setColor(RED); c.drawCircle(x, y, 10 * d, p); }
            p.setTextAlign(Paint.Align.LEFT);
            p.setColor(Color.TRANSPARENT);
        }
    }
}
