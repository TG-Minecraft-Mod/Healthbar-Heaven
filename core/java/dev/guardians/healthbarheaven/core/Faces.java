package dev.guardians.healthbarheaven.core;

/** Small hand-drawn stand-ins for the preview: 8 by 8 faces on simple shoulders. */
final class Faces {
    private static final String[][] FACE = {
        {"aaaaaaaa", "aabaaaaa", "aaaaaaba", "wkaaaakw", "aacccca" + "a", "aadccdaa", "aacccc" + "aa", "abaaaaaa"},
        {"kaaaaaak", "abaaaaba", "aaaaaaaa", "akaaaaka", "aaccccaa", "abckkcba", "aaccccaa", "aaaaaaaa"},
        {"aaabaaaa", "abaaaaba", "aaaaaaaa", "aaaaaaaa", "akkaakka", "aaabbaaa", "aakkkkaa", "abaaaaaa"},
        {"bbbbbbbb", "bbbbbbbb", "baaaaaab", "aaaaaaaa", "awkaakwa", "aaaccaaa", "aaddddaa", "aaaaaaaa"},
    };
    // a = skin, b = second tone, c = nose, d = detail, body
    private static final int[][] COLORS = {
        {0xF0A5A2, 0xE08D8C, 0xF7BDBA, 0x9A4A4A, 0xE99B98},
        {0xD9D3CF, 0xBDB5B0, 0xEDE4D8, 0x7A706A, 0xC9C2BD},
        {0x5E9150, 0x4B7A3F, 0x5E9150, 0x2C4526, 0x2F8F92},
        {0xC68E6C, 0x4A2F1D, 0xB07A5A, 0x7A4334, 0x3F6FB5},
    };

    private Faces() {
    }

    static void draw(Canvas c, Group group, int x, int y, int px) {
        int[] col = COLORS[group.ordinal()];
        String[] face = FACE[group.ordinal()];
        c.fill(x - px * 2, y + px * 8, x + px * 10, y + px * 13, 0xFF000000 | col[4]);
        c.fill(x - px * 2, y + px * 8, x + px * 10, y + px * 9, 0xFF000000 | Menu.mix(col[4], 0x000000, 0.25f));
        if (group == Group.NEUTRAL) {
            c.fill(x, y - px * 2, x + px * 2, y, 0xFF000000 | col[1]);
            c.fill(x + px * 6, y - px * 2, x + px * 8, y, 0xFF000000 | col[1]);
        }
        for (int r = 0; r < 8; r++) {
            for (int i = 0; i < 8; i++) {
                char ch = face[r].charAt(i);
                int rgb = ch == 'k' ? 0x1B1B20 : ch == 'w' ? 0xFFFFFF : ch == 'b' ? col[1] : ch == 'c' ? col[2] : ch == 'd' ? col[3] : col[0];
                c.fill(x + i * px, y + r * px, x + (i + 1) * px, y + (r + 1) * px, 0xFF000000 | rgb);
            }
        }
    }
}
