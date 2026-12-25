package dev.guardians.healthbarheaven.core;

import java.util.Locale;

/** Draws one health display around the point 0,0. Shapes use tenths of a unit so they stay smooth when scaled. */
public final class Bars {
    private static final int DARK = 0x15171C;
    private static final int EMPTY = 0x2B2F38;
    private static final int GOLD = 0xFFD84D;
    private static final int WHITE = 0xFFFFFF;

    private static final String[] HEART = {
        "0110110", "1111111", "1111111", "0111110", "0011100", "0001000"
    };
    private static final String[][] ICONS = {
        {"0001100", "0011110", "0111110", "1111100", "1111000", "1010000"},
        {"0100010", "1110111", "0111110", "1111111", "1111111", "0111110"},
        {"0111110", "1111111", "1001001", "1111111", "0111110", "0101010"},
        {"0011100", "0011100", "1111111", "1011101", "0011100", "0010100"},
    };

    private Bars() {
    }

    /**
     * @param health   health right now
     * @param trail    health a moment ago; the part above {@code health} is drawn white
     * @param absorb   extra golden health
     * @param alpha    0 to 1, on top of the look's own opacity
     */
    public static void draw(Canvas c, Look look, String name, float health, float max, float absorb, float trail, float alpha) {
        Style s = look.style;
        float a = clamp(alpha * look.opacity);
        if (a < 0.04f) return;
        float m = Math.max(max, 0.01f);
        float f = clamp(health / m);
        float t = Math.max(f, clamp(trail / m));
        float g = clamp(absorb / m);
        int col = look.colorAt(f);
        float back = a * look.backOpacity;

        boolean label = look.showName && !s.hasName();
        boolean number = look.showNumber && !s.hasNumber();
        // The point 0,0 is the bottom middle, so a taller style grows upwards and never covers the head.
        c.push();
        c.translate(0, -s.bottom - (number ? 9 : 0));
        switch (s) {
            case BAR:
                bar(c, look.width, f, t, g, col, a, back);
                break;
            case SEGMENTS:
                segments(c, look.width, f, t, g, col, a, back);
                break;
            case HEARTS:
                symbols(c, HEART, look.width, f, t, col, a, back);
                break;
            case ICONS:
                symbols(c, ICONS[look.group.ordinal()], look.width, f, t, col, a, back);
                break;
            case RING:
                ring(c, health, f, t, col, a, back);
                break;
            case NUMBER:
                number(c, health, max, absorb, col, a);
                break;
            case DOTS:
                dots(c, look.width, f, t, col, a, back);
                break;
            default:
                frame(c, look.width, name, health, max, absorb, f, t, g, col, a, back);
                break;
        }
        if (label) centered(c, name, 0, -s.top - 9, 0.8f, WHITE, a);
        if (number) centered(c, amounts(health, max, absorb), 0, s.bottom + 2, 0.8f, WHITE, a);
        c.pop();
    }

    /** Units above 0,0 that a look needs, so other things can be placed on top of it. */
    public static int heightOf(Look look) {
        return look.style.top + look.style.bottom
            + (look.showNumber && !look.style.hasNumber() ? 9 : 0)
            + (look.showName && !look.style.hasName() ? 9 : 0);
    }

    private static void bar(Canvas c, float w, float f, float t, float g, int col, float a, float back) {
        int half = Math.round(440 * w);
        begin(c);
        c.fill(-half - 20, -60, half + 20, 60, argb(DARK, back));
        c.fill(-half, -40, half, 40, argb(EMPTY, back));
        fillBar(c, -half, -40, half * 2, 80, f, t, g, col, a);
        end(c);
    }

    private static void fillBar(Canvas c, int x, int y, int w, int h, float f, float t, float g, int col, float a) {
        int fx = x + Math.round(w * f);
        int tx = x + Math.round(w * t);
        if (tx > fx) c.fill(fx, y, tx, y + h, argb(WHITE, a));
        if (fx > x) {
            c.fill(x, y, fx, y + h, argb(col, a));
            c.fill(x, y, fx, y + h / 4, argb(WHITE, a * 0.35f));
        }
        if (g > 0) c.fill(x, y + h - h / 4, x + Math.round(w * g), y + h, argb(GOLD, a));
    }

    private static void segments(Canvas c, float w, float f, float t, float g, int col, float a, float back) {
        int half = Math.round(440 * w);
        int gap = 13;
        begin(c);
        c.fill(-half - 20, -60, half + 20, 60, argb(DARK, back));
        int lit = cells(f);
        for (int i = 0; i < 10; i++) {
            int x1 = -half + (half * 2 + gap) * i / 10;
            int x2 = -half + (half * 2 + gap) * (i + 1) / 10 - gap;
            boolean on = i < lit;
            boolean lost = !on && i < cells(t);
            c.fill(x1, -40, x2, 40, on ? argb(col, a) : lost ? argb(WHITE, a) : argb(EMPTY, back));
            if (on) c.fill(x1, -40, x2, -20, argb(WHITE, a * 0.35f));
        }
        if (g > 0) c.fill(-half, 20, -half + Math.round(half * 2 * g), 40, argb(GOLD, a));
        end(c);
    }

    /** Lit cells out of ten. Any health at all keeps the last one lit. */
    static int cells(float fraction) {
        return (int) Math.ceil(fraction * 10 - 0.001f);
    }

    private static void symbols(Canvas c, String[] map, float w, float f, float t, int col, float a, float back) {
        final int px = 24;
        int size = 7 * px;
        int pitch = Math.round(200 * w);
        int left = -(pitch * 4 + size) / 2;
        int top = -map.length * px / 2;
        begin(c);
        for (int i = 0; i < 5; i++) {
            int x = left + i * pitch;
            int lit = columns(f, i);
            int lost = columns(t, i);
            for (int r = 0; r < map.length; r++) {
                int first = map[r].indexOf('1');
                int last = map[r].lastIndexOf('1');
                c.fill(x + first * px - 10, top + r * px - 10, x + (last + 1) * px + 10, top + (r + 1) * px + 10, argb(DARK, back));
            }
            for (int r = 0; r < map.length; r++) {
                int run = 0;
                while (run < 7) {
                    if (map[r].charAt(run) == '0') {
                        run++;
                        continue;
                    }
                    int kind = run < lit ? 2 : run < lost ? 1 : 0;
                    int stop = run + 1;
                    while (stop < 7 && map[r].charAt(stop) == '1' && (stop < lit ? 2 : stop < lost ? 1 : 0) == kind) stop++;
                    int color = kind == 2 ? argb(col, a) : kind == 1 ? argb(WHITE, a) : argb(EMPTY, back);
                    c.fill(x + run * px, top + r * px, x + stop * px, top + (r + 1) * px, color);
                    run = stop;
                }
            }
            if (lit >= 2 && map == HEART) {
                c.fill(x + px, top + px, x + 2 * px, top + 2 * px, argb(WHITE, a * 0.5f));
            }
        }
        end(c);
    }

    /** Lit pixel columns (0 to 7) of symbol {@code i} out of five. */
    private static int columns(float fraction, int i) {
        return Math.max(0, Math.min(7, (int) Math.ceil((fraction * 5 - i) * 7 - 0.001f)));
    }

    private static void ring(Canvas c, float health, float f, float t, int col, float a, float back) {
        begin(c);
        // Rows of one unit; equal neighbours are joined so a ring stays cheap to draw.
        for (int y = -15; y < 15; y++) {
            int x = -15;
            while (x < 15) {
                int kind = ringKind(x, y, f, t);
                int stop = x + 1;
                while (stop < 15 && ringKind(stop, y, f, t) == kind) stop++;
                if (kind > 0) {
                    int color = kind == 4 ? argb(col, a) : kind == 3 ? argb(WHITE, a) : kind == 2 ? argb(EMPTY, back) : argb(DARK, back);
                    c.fill(x * 10, y * 10, stop * 10, y * 10 + 10, color);
                }
                x = stop;
            }
        }
        end(c);
        String text = whole(health);
        centered(c, text, 0, -4, text.length() > 2 ? 0.7f : 1f, WHITE, a);
    }

    private static int ringKind(int x, int y, float f, float t) {
        double cx = x + 0.5, cy = y + 0.5;
        double r = Math.sqrt(cx * cx + cy * cy);
        if (r > 15.2) return 0;
        if (r > 13.6 || r < 9.4) return 1;
        double turn = Math.atan2(cx, -cy) / (Math.PI * 2);
        if (turn < 0) turn += 1;
        return turn < f ? 4 : turn < t ? 3 : 2;
    }

    private static void number(Canvas c, float health, float max, float absorb, int col, float a) {
        String now = amount(health);
        String rest = " / " + amount(max) + (absorb > 0 ? " +" + amount(absorb) : "");
        float small = 0.75f;
        float total = c.textWidth(now) * 1.2f + c.textWidth(rest) * small;
        textAt(c, now, -total / 2, -5, 1.2f, col, a);
        textAt(c, rest, -total / 2 + c.textWidth(now) * 1.2f, -2, small, 0xC9CED8, a);
    }

    private static void dots(Canvas c, float w, float f, float t, int col, float a, float back) {
        int pitch = Math.round(90 * w);
        begin(c);
        int lit = cells(f), lost = cells(t);
        for (int i = 0; i < 10; i++) {
            int x = Math.round((i - 4.5f) * pitch);
            disc(c, x, 45, argb(DARK, back));
            disc(c, x, 33, i < lit ? argb(col, a) : i < lost ? argb(WHITE, a) : argb(EMPTY, back));
        }
        end(c);
    }

    /** A small round shape from rows that never overlap, so see-through dots stay even. */
    private static void disc(Canvas c, int x, int r, int color) {
        int half = r * 45 / 100, mid = r * 78 / 100;
        c.fill(x - half, -r, x + half, -mid, color);
        c.fill(x - mid, -mid, x + mid, -half, color);
        c.fill(x - r, -half, x + r, half, color);
        c.fill(x - mid, half, x + mid, mid, color);
        c.fill(x - half, mid, x + half, r, color);
    }

    private static void frame(Canvas c, float w, String name, float health, float max, float absorb,
                              float f, float t, float g, int col, float a, float back) {
        String hp = amounts(health, max, absorb);
        float small = 0.75f;
        int half = Math.max(Math.round(50 * w), 24);
        begin(c);
        c.fill(-half * 10, -150, half * 10, 120, argb(DARK, back * 0.9f));
        c.fill(-half * 10, -150, -half * 10 + 15, 120, argb(col, a));
        c.fill((-half + 5) * 10, 30, (half - 5) * 10, 80, argb(EMPTY, back));
        fillBar(c, (-half + 5) * 10, 30, (half - 5) * 20, 50, f, t, g, col, a);
        end(c);
        float hpWidth = c.textWidth(hp) * small;
        float room = (half - 5) * 2 - hpWidth - 4;
        textAt(c, fit(c, name, room / small), -half + 5, -9, small, WHITE, a);
        textAt(c, hp, half - 5 - hpWidth, -9, small, 0xC9CED8, a);
    }

    /** Shortens a text until it fits. */
    static String fit(Canvas c, String text, float width) {
        if (c.textWidth(text) <= width) return text;
        String s = text;
        while (s.length() > 0 && c.textWidth(s + "..") > width) s = s.substring(0, s.length() - 1);
        return s.isEmpty() ? "" : s.trim() + "..";
    }

    static void centered(Canvas c, String text, float x, float y, float scale, int rgb, float a) {
        textAt(c, text, x - c.textWidth(text) * scale / 2, y, scale, rgb, a);
    }

    static void textAt(Canvas c, String text, float x, float y, float scale, int rgb, float a) {
        // Old versions draw nearly invisible text fully solid, so it is skipped instead.
        if (a < 0.06f || text.isEmpty()) return;
        c.push();
        c.translate(x, y);
        c.scale(scale);
        c.text(text, 0, 0, argb(rgb, a), true);
        c.pop();
    }

    private static void begin(Canvas c) {
        c.push();
        c.scale(0.1f);
    }

    private static void end(Canvas c) {
        c.pop();
    }

    static String amounts(float health, float max, float absorb) {
        return amount(health) + "/" + amount(max) + (absorb > 0 ? " +" + amount(absorb) : "");
    }

    static String whole(float v) {
        return v < 1000 ? String.valueOf((int) Math.ceil(v)) : amount(v);
    }

    /** 7, 17.5, 230, 12.3k, 4.5M. Living things never show 0. */
    static String amount(float v) {
        if (v >= 999950f) return trim(v / 1000000f) + "M";
        if (v >= 10000f) return trim(v / 1000f) + "k";
        if (v >= 100f) return String.valueOf(Math.round(v));
        if (v > 0 && v < 0.1f) return "0.1";
        return trim(v);
    }

    private static String trim(float v) {
        String s = String.format(Locale.ROOT, "%.1f", v);
        return s.endsWith(".0") ? s.substring(0, s.length() - 2) : s;
    }

    static float clamp(float v) {
        return v < 0 || Float.isNaN(v) ? 0 : v > 1 ? 1 : v;
    }

    static int argb(int rgb, float a) {
        return Math.round(clamp(a) * 255) << 24 | rgb & 0xFFFFFF;
    }
}
