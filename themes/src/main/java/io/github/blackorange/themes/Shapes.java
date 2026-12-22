package io.github.blackorange.themes;

import android.graphics.Path;

// icon shapes on a 100 x 100 field: the same numbers give the theme's path string and the preview
final class Shapes {
    private Shapes() {}

    static final String[] KEYS = {"squircle", "circle", "rounded", "square", "drop", "octagon"};

    // M x y, then C (6 numbers) or L (2 numbers)
    private static Object[] ops(String key) {
        switch (key) {
            case "circle": return round(48);
            case "rounded": return round(26);
            case "square": return round(12);
            case "drop": return new Object[]{'M', 50f, 2f, 'C', 76.5f, 2f, 98f, 23.5f, 98f, 50f, 'L', 98f, 86f, 'C', 98f, 92.6f, 92.6f, 98f, 86f, 98f,
                    'L', 50f, 98f, 'C', 23.5f, 98f, 2f, 76.5f, 2f, 50f, 'C', 2f, 23.5f, 23.5f, 2f, 50f, 2f};
            case "octagon": return new Object[]{'M', 32f, 3f, 'L', 68f, 3f, 'L', 97f, 32f, 'L', 97f, 68f, 'L', 68f, 97f, 'L', 32f, 97f, 'L', 3f, 68f, 'L', 3f, 32f, 'L', 32f, 3f};
            default: return new Object[]{'M', 50f, 2f, 'C', 88f, 2f, 98f, 12f, 98f, 50f, 'C', 98f, 88f, 88f, 98f, 50f, 98f, 'C', 12f, 98f, 2f, 88f, 2f, 50f, 'C', 2f, 12f, 12f, 2f, 50f, 2f};
        }
    }

    private static Object[] round(float r) {
        float a = 2, b = 98, k = r * 0.448f; // distance of the control points from the corner
        return new Object[]{'M', a + r, a, 'L', b - r, a, 'C', b - k, a, b, a + k, b, a + r, 'L', b, b - r, 'C', b, b - k, b - k, b, b - r, b,
                'L', a + r, b, 'C', a + k, b, a, b - k, a, b - r, 'L', a, a + r, 'C', a, a + k, a + k, a, a + r, a};
    }

    static String text(String key) {
        StringBuilder s = new StringBuilder();
        boolean first = true;
        for (Object o : ops(key)) {
            if (o instanceof Character) { s.append(o); first = true; continue; }
            if (!first) s.append(',');
            s.append(Math.round((Float) o * 100) / 100f);
            first = false;
        }
        return s.append('z').toString();
    }

    static Path path(String key, float x, float y, float size) {
        Path p = new Path();
        Object[] o = ops(key);
        float k = size / 100;
        for (int i = 0; i < o.length; ) {
            char c = (Character) o[i++];
            int n = c == 'C' ? 6 : 2;
            float[] v = new float[n];
            for (int j = 0; j < n; j++) v[j] = (j % 2 == 0 ? x : y) + (Float) o[i++] * k;
            if (c == 'M') p.moveTo(v[0], v[1]); else if (c == 'L') p.lineTo(v[0], v[1]); else p.cubicTo(v[0], v[1], v[2], v[3], v[4], v[5]);
        }
        p.close();
        return p;
    }
}
