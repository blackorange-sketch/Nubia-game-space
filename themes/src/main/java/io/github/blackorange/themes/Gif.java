package io.github.blackorange.themes;

import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

// Writes an animated gif with one palette for all frames: Android can show gifs but not make them. No Android classes here
final class Gif {
    private final OutputStream o;
    private final int w, h;
    private final byte[] map = new byte[32768]; // 5 bits per channel -> palette index

    // hist: how often each 15-bit colour occurs in the frames
    Gif(OutputStream o, int w, int h, int[] hist) throws IOException {
        this.o = o; this.w = w; this.h = h;
        int[] pal = palette(hist);
        o.write("GIF89a".getBytes("US-ASCII"));
        u16(w); u16(h);
        o.write(0xf7); o.write(0); o.write(0); // 256 colours
        for (int c : pal) { o.write(c >> 16); o.write(c >> 8); o.write(c); }
        for (int k = 0; k < 32768; k++) {
            if (hist[k] == 0) continue;
            int r = c8(k >> 10), g = c8(k >> 5 & 31), b = c8(k & 31), best = 0, d = Integer.MAX_VALUE;
            for (int i = 0; i < 256; i++) {
                int x = r - (pal[i] >> 16 & 255), y = g - (pal[i] >> 8 & 255), z = b - (pal[i] & 255), e = 3 * x * x + 5 * y * y + 2 * z * z;
                if (e < d) { d = e; best = i; }
            }
            map[k] = (byte) best;
        }
    }

    static int key(int c) { return (c >> 19 & 31) << 10 | (c >> 11 & 31) << 5 | c >> 3 & 31; }
    private static int c8(int v) { return v << 3 | v >> 2; }
    private void u16(int v) throws IOException { o.write(v); o.write(v >> 8); }

    // median cut
    private static int[] palette(int[] hist) {
        List<int[]> boxes = new ArrayList<>();
        int n = 0;
        for (int x : hist) if (x > 0) n++;
        int[] all = new int[n];
        n = 0;
        for (int i = 0; i < hist.length; i++) if (hist[i] > 0) all[n++] = i;
        boxes.add(all);
        while (boxes.size() < 256) {
            int at = -1, axis = 0;
            double top = 0;
            for (int i = 0; i < boxes.size(); i++) {
                int[] b = boxes.get(i);
                if (b.length < 2) continue;
                long sum = 0;
                for (int k : b) sum += hist[k];
                for (int s = 0; s <= 10; s += 5) {
                    int lo = 31, hi = 0;
                    for (int k : b) { int v = k >> s & 31; lo = Math.min(lo, v); hi = Math.max(hi, v); }
                    double score = (hi - lo) * Math.sqrt(sum);
                    if (score > top) { top = score; at = i; axis = s; }
                }
            }
            if (at < 0) break;
            int[] b = boxes.get(at);
            long[] order = new long[b.length];
            long sum = 0, half = 0;
            for (int i = 0; i < b.length; i++) { order[i] = (long) (b[i] >> axis & 31) << 32 | b[i]; sum += hist[b[i]]; }
            Arrays.sort(order);
            for (int i = 0; i < b.length; i++) b[i] = (int) order[i];
            int cut = 0;
            while (cut < b.length - 1 && half < sum / 2) half += hist[b[cut++]];
            cut = Math.max(1, cut);
            boxes.set(at, Arrays.copyOf(b, cut));
            boxes.add(Arrays.copyOfRange(b, cut, b.length));
        }
        int[] p = new int[256];
        for (int i = 0; i < boxes.size(); i++) {
            long r = 0, g = 0, b = 0, s = 0;
            for (int k : boxes.get(i)) { long c = hist[k]; r += c * c8(k >> 10); g += c * c8(k >> 5 & 31); b += c * c8(k & 31); s += c; }
            if (s > 0) p[i] = (int) (r / s) << 16 | (int) (g / s) << 8 | (int) (b / s);
        }
        return p;
    }

    void frame(int[] px, int hundredths) throws IOException {
        o.write(0x21); o.write(0xf9); o.write(4); o.write(4); u16(hundredths); o.write(0); o.write(0);
        o.write(0x2c); u16(0); u16(0); u16(w); u16(h); o.write(0);
        lzw(px);
    }

    void end() throws IOException { o.write(0x3b); }

    private final byte[] block = new byte[255];
    private int fill, bits, held;

    private void code(int c, int size) throws IOException {
        bits |= c << held;
        held += size;
        while (held >= 8) { put(bits); bits >>>= 8; held -= 8; }
    }
    private void put(int b) throws IOException { block[fill++] = (byte) b; if (fill == 255) flush(); }
    private void flush() throws IOException { if (fill > 0) { o.write(fill); o.write(block, 0, fill); fill = 0; } }

    private void lzw(int[] px) throws IOException {
        o.write(8);
        final int clear = 256, stop = 257, room = 1 << 14;
        int[] keys = new int[room], vals = new int[room];
        Arrays.fill(keys, -1);
        int next = 258, size = 9;
        bits = held = fill = 0;
        code(clear, size);
        int cur = map[key(px[0])] & 255;
        for (int i = 1; i < px.length; i++) {
            int c = map[key(px[i])] & 255, k = cur << 8 | c, s = (k * 0x9E3779B1) >>> 18;
            while (keys[s] != -1 && keys[s] != k) s = s + 1 & room - 1;
            if (keys[s] == k) { cur = vals[s]; continue; }
            code(cur, size);
            if (next < 4096) {
                keys[s] = k; vals[s] = next;
                if (next == 1 << size) size++;
                next++;
            } else {
                code(clear, size);
                Arrays.fill(keys, -1);
                next = 258; size = 9;
            }
            cur = c;
        }
        code(cur, size);
        code(stop, size);
        if (held > 0) put(bits);
        flush();
        o.write(0);
    }
}
