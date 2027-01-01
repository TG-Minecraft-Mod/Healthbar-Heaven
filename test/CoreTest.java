package dev.guardians.healthbarheaven.core;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import javax.imageio.ImageIO;

/** Checks the shared code without Minecraft and draws the menu and every style to pictures. */
public final class CoreTest {
    static int failed, passed;

    static void check(String what, boolean ok) {
        if (ok) passed++;
        else {
            failed++;
            System.out.println("FAIL " + what);
        }
    }

    static final class Picture implements Canvas {
        final BufferedImage image;
        final Graphics2D g;
        final Deque<AffineTransform> stack = new ArrayDeque<AffineTransform>();
        final int w, h;
        int fills;
        boolean outside;

        Picture(int w, int h, int zoom) {
            this.w = w;
            this.h = h;
            image = new BufferedImage(w * zoom, h * zoom, BufferedImage.TYPE_INT_RGB);
            g = image.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setColor(new Color(0x5B7A4A));
            g.fillRect(0, 0, w * zoom, h * zoom);
            g.scale(zoom, zoom);
            // About as wide as Minecraft's own letters.
            g.setFont(new Font("Consolas", Font.BOLD, 10));
        }

        public void fill(int x1, int y1, int x2, int y2, int argb) {
            fills++;
            if (x2 < x1 || y2 < y1) throw new IllegalStateException("inverted fill");
            g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (argb >>> 24) / 255f));
            g.setColor(new Color(argb & 0xFFFFFF));
            g.fillRect(x1, y1, x2 - x1, y2 - y1);
        }

        public void text(String t, int x, int y, int argb, boolean shadow) {
            double[] p = {x, y, x + textWidth(t), y + 8};
            g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (argb >>> 24) / 255f));
            if (shadow) {
                g.setColor(new Color(0x202020));
                g.drawString(t, x + 1, y + 9);
            }
            g.setColor(new Color(argb & 0xFFFFFF));
            g.drawString(t, x, y + 8);
        }

        public int textWidth(String t) {
            FontMetrics m = g.getFontMetrics();
            return m.stringWidth(t);
        }

        public void push() {
            stack.push(g.getTransform());
        }

        public void pop() {
            g.setTransform(stack.pop());
        }

        public void translate(float x, float y) {
            g.translate(x, y);
        }

        public void scale(float f) {
            g.scale(f, f);
        }

        void save(File f) throws Exception {
            if (!stack.isEmpty()) throw new IllegalStateException("push without pop");
            ImageIO.write(image, "png", f);
        }
    }

    static final Menu.Host HOST = new Menu.Host() {
        public void close() {
        }

        public void clickSound() {
        }
    };

    public static void main(String[] args) throws Exception {
        File out = new File(args[0]);
        out.mkdirs();
        config(out);
        numbers();
        projection();
        memory();
        styles(out);
        menus(out);
        System.out.println(passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }

    static void config(File out) throws Exception {
        File f = new File(out, "test.properties");
        f.delete();
        Config c = Config.load(f);
        c.distance = 48;
        c.when = Config.When.FIGHT;
        c.look(Group.HOSTILE).style = Style.RING;
        c.look(Group.HOSTILE).color = 0x0000AB;
        c.look(Group.PLAYER).height = 1.25f;
        c.save();
        Config d = Config.load(f);
        check("config round trip", d.distance == 48 && d.when == Config.When.FIGHT && d.look(Group.HOSTILE).style == Style.RING
            && d.look(Group.HOSTILE).color == 0xAB && d.look(Group.PLAYER).height == 1.25f && d.look(Group.PASSIVE).style == Style.HEARTS);
        java.nio.file.Files.write(f.toPath(), "distance=9999\nwhen=nope\nhostile.color=zz\nhostile.size=NaN\nhostile.height=-4\n".getBytes("UTF-8"));
        d = Config.load(f);
        check("broken config", d.distance == Config.MAX_DISTANCE && d.when == Config.When.ALWAYS && d.look(Group.HOSTILE).color == 0xE8433F
            && d.look(Group.HOSTILE).size == 1f && d.look(Group.HOSTILE).height == 0f);
        java.nio.file.Files.write(f.toPath(), "a=\\uZZZZ".getBytes("UTF-8"));
        check("unreadable config", Config.load(f).distance == 32);
        f.delete();
    }

    static void numbers() {
        check("amount 20", Bars.amount(20).equals("20"));
        check("amount 17.5", Bars.amount(17.5f).equals("17.5"));
        check("amount .02", Bars.amount(0.02f).equals("0.1"));
        check("amount 0", Bars.amount(0).equals("0"));
        check("amount 99.96", Bars.amount(99.96f).equals("100"));
        check("amount 12345", Bars.amount(12345).equals("12.3k"));
        check("amount 4.5M", Bars.amount(4500000).equals("4.5M"));
        check("fit zero width", Bars.fit(new Picture(10, 10, 1), "LongName", 0).equals(""));
        check("cells full", Bars.cells(1) == 10);
        check("cells tiny", Bars.cells(0.001f) == 0 || Bars.cells(0.001f) == 1);
        check("cells tiny lit", Bars.cells(0.01f) == 1);
        check("cells none", Bars.cells(0) == 0);
        float[] hsb = new float[3];
        for (int rgb : new int[]{0x4FC95A, 0xF2B632, 0xE8433F, 0x45A6F5, 0, 0xFFFFFF, 0x123456}) {
            Menu.toHsb(rgb, hsb);
            int back = Menu.fromHsb(hsb[0], hsb[1], hsb[2]);
            int d = Math.max(Math.abs((rgb >> 16) - (back >> 16)), Math.max(Math.abs((rgb >> 8 & 255) - (back >> 8 & 255)), Math.abs((rgb & 255) - (back & 255))));
            check("hsb " + Integer.toHexString(rgb), d <= 1);
        }
        check("neutral ids", Group.isNeutralId("minecraft:wolf") && Group.isNeutralId("entity.minecraft.bee") && !Group.isNeutralId("minecraft:cow"));
    }

    static void projection() {
        Projection p = new Projection();
        // Looking along +Z (yaw 0) from the origin.
        p.set(90, 0, 0, null, 400, 200);
        check("centre", p.project(0, 0, 10) && near(p.x, 200) && near(p.y, 100) && near(p.depth, 10));
        // Facing south, west (-X) is on the right... and east (+X) on the left.
        check("east is left", p.project(5, 0, 10) && p.x < 200);
        check("up is up", p.project(0, 5, 10) && near(p.y, 50));
        check("behind", !p.project(0, 0, -5));
        p.project(0, 0, 10);
        check("block size", near(p.unitsPerBlock(), 10));
        // Yaw -90 faces +X, pitch 45 looks down.
        p.set(90, -90, 0, null, 400, 200);
        check("east view", p.project(10, 0, 0) && near(p.x, 200) && near(p.y, 100));
        check("south is right", p.project(10, 0, 3) && p.x > 200);
        p.set(90, 0, 45, null, 400, 200);
        check("down view", p.project(0, -10, 10) && near(p.x, 200) && near(p.y, 100));
        float[] same = {1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1};
        p.set(90, 0, 45, same, 400, 200);
        check("identity bob", p.project(0, -10, 10) && near(p.y, 100));
    }

    static boolean near(float a, float b) {
        return Math.abs(a - b) < 0.05f;
    }

    static void memory() {
        Overlay.Memory m = new Overlay.Memory();
        m.update(20, 20, 0.02f);
        check("no pop at start", m.pops.isEmpty());
        m.update(14, 20, 0.02f);
        check("pop on hit", m.pops.size() == 1 && m.pops.get(0).amount == -6 && m.trail > 19);
        for (int i = 0; i < 10; i++) m.update(14 - (i % 2), 20, 0.02f);
        boolean alternates = true;
        for (int i = 1; i < m.pops.size(); i++) alternates &= (m.pops.get(i).lane % 2) != (m.pops.get(i - 1).lane % 2);
        check("pop lanes alternate past cap", m.pops.size() == 6 && alternates);
        for (int i = 0; i < 100; i++) m.update(14, 20, 0.02f);
        check("pop ends, trail lands", m.pops.isEmpty() && m.trail == 14);

        Overlay o = new Overlay();
        Config c = new Config();
        List<Target> list = new ArrayList<Target>();
        for (int i = 0; i < 100; i++) {
            Target t = new Target();
            t.id = i;
            t.group = Group.values()[i % 4];
            t.name = "Mob " + i;
            t.health = i % 21;
            t.max = 20;
            t.inSight = true;
            t.z = 3 + i;
            t.y = 1.5;
            t.x = i % 7 - 3;
            list.add(t);
        }
        Projection p = new Projection();
        p.set(70, 0, 0, null, 480, 270);
        Picture pic = new Picture(480, 270, 1);
        long t0 = System.nanoTime();
        for (int i = 0; i < 20; i++) o.render(pic, c, list, p, i * 16000000L);
        int all = pic.fills / 20;
        System.out.println("fills with 30 bars: " + all);
        list.clear();
        o.render(pic, c, list, p, 400000000L);
        Target wall = new Target();
        wall.group = Group.HOSTILE;
        wall.name = "x";
        wall.max = wall.health = 20;
        wall.z = 5;
        list.add(wall);
        pic.fills = 0;
        o.render(pic, c, list, p, 420000000L);
        check("hidden behind walls", pic.fills == 0);

        // Off-screen mobs to the sides must not steal maxBars slots from an on-screen mob ahead.
        list.clear();
        for (int i = 0; i < c.maxBars + 5; i++) {
            Target side = new Target();
            side.id = 200 + i;
            side.group = Group.HOSTILE;
            side.name = "Side";
            side.max = side.health = 20;
            side.inSight = true;
            side.x = (i % 2 == 0 ? 50 : -50);
            side.y = 0;
            side.z = 2;
            list.add(side);
        }
        Target ahead = new Target();
        ahead.id = 999;
        ahead.group = Group.HOSTILE;
        ahead.name = "Ahead";
        ahead.max = ahead.health = 20;
        ahead.inSight = true;
        ahead.x = 0;
        ahead.y = 0;
        ahead.z = 10;
        list.add(ahead);
        pic.fills = 0;
        o.render(pic, c, list, p, 440000000L);
        check("off-screen mobs culled, ahead shown", pic.fills > 0 && pic.fills < 20);

        c.when = Config.When.FIGHT;
        o.clear();
        ahead.hurt = true;
        o.render(pic, c, list, p, 500000000L);
        ahead.hurt = false;
        pic.fills = 0;
        o.render(pic, c, list, p, 750000000L);
        check("first seen mid-hit stays visible in combat", pic.fills > 0);
        for (int i = 1; i <= 24; i++) {
            pic.fills = 0;
            o.render(pic, c, list, p, 750000000L + i * 250000000L);
        }
        check("combat bar expires without more hits", pic.fills == 0);

        // Primitive IntFlags & IntMap stress test (key 0, negative keys, resize, backward-shift removeIf)
        IntFlags flags = new IntFlags();
        check("intflags empty", flags.get(0) == IntFlags.ABSENT && flags.get(42) == IntFlags.ABSENT);
        flags.put(0, true);
        flags.put(-7, false);
        for (int i = 1; i <= 200; i++) flags.put(i * 13, (i & 1) == 0);
        boolean flagsOk = flags.get(0) == IntFlags.TRUE && flags.get(-7) == IntFlags.FALSE;
        for (int i = 1; i <= 200; i++) flagsOk &= flags.get(i * 13) == ((i & 1) == 0 ? IntFlags.TRUE : IntFlags.FALSE);
        flags.clear();
        flagsOk &= flags.get(0) == IntFlags.ABSENT && flags.get(13) == IntFlags.ABSENT;
        check("intflags roundtrip & clear", flagsOk);

        IntMap<Integer> imap = new IntMap<Integer>();
        java.util.HashMap<Integer, Integer> ref = new java.util.HashMap<Integer, Integer>();
        java.util.Random rng = new java.util.Random(42);
        for (int i = 0; i < 400; i++) {
            int k = i == 0 ? 0 : (rng.nextInt(1000) - 500);
            imap.put(k, i);
            ref.put(k, i);
        }
        imap.removeIf(new IntMap.Check<Integer>() {
            @Override
            public boolean remove(Integer v) {
                return (v & 1) == 0;
            }
        });
        ref.values().removeIf(v -> (v & 1) == 0);
        boolean mapOk = imap.size() == ref.size();
        for (java.util.Map.Entry<Integer, Integer> e : ref.entrySet()) {
            mapOk &= e.getValue().equals(imap.get(e.getKey()));
        }
        check("intmap removeIf matches HashMap", mapOk);
        java.util.Properties inf = new java.util.Properties();
        inf.setProperty("x", "Infinity");
        check("config rejects infinity", Config.num(inf, "x", 5f, 0f, 10f) == 5f);
    }

    static void styles(File out) throws Exception {
        Picture p = new Picture(480, 300, 3);
        float[] f = {1f, 0.7f, 0.35f, 0.05f};
        for (int s = 0; s < 8; s++) {
            for (int i = 0; i < 4; i++) {
                Look l = new Look(Group.values()[i]);
                l.style = Style.values()[s];
                l.showName = s % 3 == 2;
                l.showNumber = s % 3 == 2;
                p.push();
                p.translate(60 + i * 120, 34 + s * 35);
                Bars.draw(p, l, l.group.sampleName, 20 * f[i], 20, i == 1 ? 4 : 0, Math.min(20, 20 * f[i] + 4), 1);
                p.pop();
            }
        }
        p.save(new File(out, "styles.png"));
    }

    static void menus(File out) throws Exception {
        int[][] sizes = {{320, 240}, {427, 240}, {480, 270}, {640, 360}};
        for (int[] s : sizes) {
            for (int adv = 0; adv < 2; adv++) {
                for (int tab = 0; tab < 5; tab += 2) {
                    Config c = new Config();
                    c.advanced = adv == 1;
                    Menu m = new Menu(c, HOST);
                    Picture p = new Picture(s[0], s[1], 2);
                    m.render(p, s[0], s[1], -1, -1, 1);
                    int w = Math.min(s[0] - 8, 430), h = Math.min(s[1] - 8, 256);
                    int x = (s[0] - w) / 2, y = (s[1] - h) / 2;
                    m.mouseDown(x + 8 + (w - 16) * (tab + 0.5) / 5, y + 30, 0);
                    m.mouseUp();
                    m.render(p, s[0], s[1], -1, -1, 2);
                    p = new Picture(s[0], s[1], 2);
                    m.render(p, s[0], s[1], -1, -1, 3);
                    p.save(new File(out, "menu-" + s[0] + "-" + (adv == 1 ? "advanced" : "simple") + "-" + tab + ".png"));
                }
            }
        }
        // Click and drag everywhere: nothing may throw, and settings must stay in range.
        java.util.Random r = new java.util.Random(7);
        Config c = new Config();
        Menu m = new Menu(c, HOST);
        Picture p = new Picture(427, 240, 1);
        for (int i = 0; i < 20000; i++) {
            int x = r.nextInt(427), y = r.nextInt(240);
            m.render(p, 427, 240, x, y, i * 16000000L);
            int k = r.nextInt(6);
            if (k < 3) m.mouseDown(x, y, 0);
            else if (k == 3) m.mouseUp();
            else if (k == 4) m.scroll(r.nextBoolean() ? 1 : -1);
            else m.typed("0123456789abcdefxyz".charAt(r.nextInt(19)));
        }
        boolean ok = c.distance >= Config.MIN_DISTANCE && c.distance <= Config.MAX_DISTANCE;
        for (Look l : c.looks.values()) ok &= l.height >= 0 && l.height <= 1.5f && l.size >= 0.5f && l.size <= 1.7f && l.color >>> 24 == 0;
        check("random clicking", ok);
    }
}
