package dev.guardians.healthbarheaven.core;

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

    // Precomputed sprite bitmasks and row bounds: index 0..3 = ICONS, 4 = HEART.
    private static final int HEART_SPRITE = 4;
    private static final int[][] SPRITE_MASK = new int[5][6];
    private static final int[][] SPRITE_FIRST = new int[5][6];
    private static final int[][] SPRITE_LAST = new int[5][6];

    // Precomputed 30x30 ring geometry: 0 = outside, 1 = border, 2 = arc.
    private static final byte[] RING_BASE = new byte[900];
    private static final float[] RING_TURN = new float[900];
    private static final int[] RING_LEFT = new int[30];
    private static final int[] RING_RIGHT = new int[30];

    static {
        for (int s = 0; s < 5; s++) {
            String[] map = s == HEART_SPRITE ? HEART : ICONS[s];
            for (int r = 0; r < 6; r++) {
                String row = map[r];
                int mask = 0;
                for (int col = 0; col < 7; col++) {
                    if (row.charAt(col) == '1') mask |= 1 << col;
                }
                SPRITE_MASK[s][r] = mask;
                SPRITE_FIRST[s][r] = row.indexOf('1');
                SPRITE_LAST[s][r] = row.lastIndexOf('1');
            }
        }
        for (int row = 0; row < 30; row++) {
            int y = row - 15;
            double cy = y + 0.5;
            int left = 30, right = 0;
            for (int col = 0; col < 30; col++) {
                int x = col - 15;
                double cx = x + 0.5;
                double r = Math.sqrt(cx * cx + cy * cy);
                int idx = row * 30 + col;
                if (r > 15.2) continue;
                if (col < left) left = col;
                right = col + 1;
                if (r > 13.6 || r < 9.4) {
                    RING_BASE[idx] = 1;
                } else {
                    RING_BASE[idx] = 2;
                    double turn = Math.atan2(cx, -cy) / (Math.PI * 2);
                    RING_TURN[idx] = (float) (turn < 0 ? turn + 1 : turn);
                }
            }
            RING_LEFT[row] = left;
            RING_RIGHT[row] = right;
        }
    }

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

        String safeName = name == null ? "" : name;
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
                symbols(c, HEART_SPRITE, look.width, f, t, col, a, back);
                break;
            case ICONS:
                symbols(c, look.group.ordinal(), look.width, f, t, col, a, back);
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
                frame(c, look.width, safeName, health, max, absorb, f, t, g, col, a, back);
                break;
        }
        if (label) centered(c, safeName, 0, -s.top - 9, 0.8f, WHITE, a);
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
        int cCol = argb(col, a), cWhite = argb(WHITE, a), cEmpty = argb(EMPTY, back), cShine = argb(WHITE, a * 0.35f);
        begin(c);
        c.fill(-half - 20, -60, half + 20, 60, argb(DARK, back));
        int lit = cells(f), trailCells = cells(t);
        for (int i = 0; i < 10; i++) {
            int x1 = -half + (half * 2 + gap) * i / 10;
            int x2 = -half + (half * 2 + gap) * (i + 1) / 10 - gap;
            boolean on = i < lit;
            boolean lost = !on && i < trailCells;
            c.fill(x1, -40, x2, 40, on ? cCol : lost ? cWhite : cEmpty);
            if (on) c.fill(x1, -40, x2, -20, cShine);
        }
        if (g > 0) c.fill(-half, 20, -half + Math.round(half * 2 * g), 40, argb(GOLD, a));
        end(c);
    }

    /** Lit cells out of ten. Any health at all keeps the last one lit. */
    static int cells(float fraction) {
        return (int) Math.ceil(fraction * 10 - 0.001f);
    }

    private static void symbols(Canvas c, int sprite, float w, float f, float t, int col, float a, float back) {
        final int px = 24;
        int size = 7 * px;
        int pitch = Math.round(200 * w);
        int left = -(pitch * 4 + size) / 2;
        int top = -6 * px / 2;
        int[] masks = SPRITE_MASK[sprite];
        int[] firsts = SPRITE_FIRST[sprite];
        int[] lasts = SPRITE_LAST[sprite];
        int cDark = argb(DARK, back), cCol = argb(col, a), cWhite = argb(WHITE, a), cEmpty = argb(EMPTY, back);
        int cShine = sprite == HEART_SPRITE ? argb(WHITE, a * 0.5f) : 0;
        begin(c);
        for (int i = 0; i < 5; i++) {
            int x = left + i * pitch;
            int lit = columns(f, i);
            int lost = columns(t, i);
            for (int r = 0; r < 6; r++) {
                int y = top + r * px;
                c.fill(x + firsts[r] * px - 10, y - 10, x + (lasts[r] + 1) * px + 10, y + px + 10, cDark);
            }
            boolean uniform = lit >= 7 || lost <= 0;
            int uniformColor = lit >= 7 ? cCol : cEmpty;
            for (int r = 0; r < 6; r++) {
                int mask = masks[r];
                int y = top + r * px;
                int run = 0;
                while (run < 7) {
                    if ((mask & (1 << run)) == 0) {
                        run++;
                        continue;
                    }
                    if (uniform) {
                        int stop = run + 1;
                        while (stop < 7 && (mask & (1 << stop)) != 0) stop++;
                        c.fill(x + run * px, y, x + stop * px, y + px, uniformColor);
                        run = stop;
                    } else {
                        int kind = run < lit ? 2 : run < lost ? 1 : 0;
                        int stop = run + 1;
                        while (stop < 7 && (mask & (1 << stop)) != 0 && (stop < lit ? 2 : stop < lost ? 1 : 0) == kind) stop++;
                        int color = kind == 2 ? cCol : kind == 1 ? cWhite : cEmpty;
                        c.fill(x + run * px, y, x + stop * px, y + px, color);
                        run = stop;
                    }
                }
            }
            if (lit >= 2 && sprite == HEART_SPRITE) {
                c.fill(x + px, top + px, x + 2 * px, top + 2 * px, cShine);
            }
        }
        end(c);
    }

    /** Lit pixel columns (0 to 7) of symbol {@code i} out of five. */
    private static int columns(float fraction, int i) {
        return Math.max(0, Math.min(7, (int) Math.ceil((fraction * 5 - i) * 7 - 0.001f)));
    }

    private static void ring(Canvas c, float health, float f, float t, int col, float a, float back) {
        int cCol = argb(col, a), cWhite = argb(WHITE, a), cEmpty = argb(EMPTY, back), cDark = argb(DARK, back);
        begin(c);
        // Rows of one unit; equal neighbours are joined so a ring stays cheap to draw.
        for (int row = 0; row < 30; row++) {
            int end = RING_RIGHT[row];
            if (end == 0) continue;
            int base = row * 30;
            int y = (row - 15) * 10;
            int x = RING_LEFT[row];
            int kind = ringKind(base + x, f, t);
            while (x < end) {
                int stop = x + 1;
                int nextKind = 0;
                while (stop < end) {
                    nextKind = ringKind(base + stop, f, t);
                    if (nextKind != kind) break;
                    stop++;
                }
                if (kind > 0) {
                    int color = kind == 4 ? cCol : kind == 3 ? cWhite : kind == 2 ? cEmpty : cDark;
                    c.fill((x - 15) * 10, y, (stop - 15) * 10, y + 10, color);
                }
                x = stop;
                kind = nextKind;
            }
        }
        end(c);
        String text = whole(health);
        centered(c, text, 0, -4, text.length() > 2 ? 0.7f : 1f, WHITE, a);
    }

    private static int ringKind(int idx, float f, float t) {
        byte base = RING_BASE[idx];
        if (base != 2) return base;
        float turn = RING_TURN[idx];
        return turn < f ? 4 : turn < t ? 3 : 2;
    }

    private static void number(Canvas c, float health, float max, float absorb, int col, float a) {
        String now = amount(health);
        String rest = " / " + amount(max) + (absorb > 0 ? " +" + amount(absorb) : "");
        float small = 0.75f;
        float nowW = c.textWidth(now) * 1.2f;
        float total = nowW + c.textWidth(rest) * small;
        textAt(c, now, -total / 2, -5, 1.2f, col, a);
        textAt(c, rest, -total / 2 + nowW, -2, small, 0xC9CED8, a);
    }

    private static void dots(Canvas c, float w, float f, float t, int col, float a, float back) {
        int pitch = Math.round(90 * w);
        int cDark = argb(DARK, back), cCol = argb(col, a), cWhite = argb(WHITE, a), cEmpty = argb(EMPTY, back);
        begin(c);
        int lit = cells(f), lost = cells(t);
        for (int i = 0; i < 10; i++) {
            int x = Math.round((i - 4.5f) * pitch);
            disc(c, x, 45, cDark);
            disc(c, x, 33, i < lit ? cCol : i < lost ? cWhite : cEmpty);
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
        if (text.isEmpty() || width <= 0) return "";
        if (c.textWidth(text) <= width) return text;
        if (c.textWidth("..") > width) return "";
        int lo = 0, hi = text.length() - 1;
        while (lo < hi) {
            int mid = (lo + hi + 1) >>> 1;
            if (c.textWidth(text.substring(0, mid) + "..") <= width) lo = mid;
            else hi = mid - 1;
        }
        if (lo == 0) return "";
        String trimmed = text.substring(0, lo).trim();
        return trimmed.isEmpty() ? "" : trimmed + "..";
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
        if (!Float.isFinite(v) || Math.abs(v) > 1e15f) return Float.toString(v);
        long tenths = Math.round(v * 10.0);
        long whole = tenths / 10;
        long frac = Math.abs(tenths % 10);
        if (frac == 0) return Long.toString(whole);
        return (tenths < 0 && whole == 0 ? "-0." : whole + ".") + frac;
    }

    static float clamp(float v) {
        return v < 0 || Float.isNaN(v) ? 0 : v > 1 ? 1 : v;
    }

    static int argb(int rgb, float a) {
        return Math.round(clamp(a) * 255) << 24 | rgb & 0xFFFFFF;
    }
}
