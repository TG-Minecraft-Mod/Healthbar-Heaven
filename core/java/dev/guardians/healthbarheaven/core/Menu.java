package dev.guardians.healthbarheaven.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The whole settings screen. It draws and handles itself, so it looks the same in every Minecraft version. */
public final class Menu {
    /** What the menu needs from the game. */
    public interface Host {
        void close();

        void clickSound();
    }

    public enum Key {
        BACKSPACE, ENTER, OTHER
    }

    private static final int PANEL = 0xF2181A20, CARD = 0xFF23262F, CARD_HOVER = 0xFF30343F, LINE = 0xFF343945;
    private static final int TEXT = 0xFFF2F4F8, SOFT = 0xFFA7ADB8, TRACK = 0xFF3A3F4B, ON = 0xFF4FC95A;
    private static final int[] SWATCHES = {0xE8433F, 0xF2B632, 0x4FC95A, 0x45A6F5, 0xB06CF0, 0xF27AB8};
    private static final int GENERAL = Group.values().length;

    // Where the last chosen tab stays while the game runs.
    private static int lastTab;

    private final Config cfg;
    private final Host host;
    private final Overlay.Memory preview = new Overlay.Memory();
    private final float[] hsb = new float[3];
    private final Look[] miniLooks = new Look[GENERAL];

    private int tab = lastTab;
    private Group group = Group.values()[Math.min(lastTab, GENERAL - 1)];
    private float previewHealth;
    private boolean picker;
    private String hex;
    private long lastNanos;

    private int scroll;
    private int maxScroll;
    private boolean canScrollDown;
    private List<Row> rows = new ArrayList<Row>();
    private Slider dragging;
    private final List<Hit> hits = new ArrayList<Hit>();
    private int mx, my;

    public Menu(Config cfg, Host host) {
        this.cfg = cfg;
        this.host = host;
        previewHealth = group.sampleHealth;
        rebuild();
    }

    // ---------------------------------------------------------------- input

    private static final class Hit {
        final int x1, y1, x2, y2;
        final Runnable action;

        Hit(int x1, int y1, int x2, int y2, Runnable action) {
            this.x1 = x1;
            this.y1 = y1;
            this.x2 = x2;
            this.y2 = y2;
            this.action = action;
        }

        boolean at(double x, double y) {
            return x >= x1 && x < x2 && y >= y1 && y < y2;
        }
    }

    public boolean mouseDown(double x, double y, int button) {
        if (button != 0) return false;
        mx = (int) x;
        my = (int) y;
        // The last drawn thing is on top.
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (h.at(x, y)) {
                hex = null;
                h.action.run();
                return true;
            }
        }
        hex = null;
        return false;
    }

    public void mouseUp() {
        if (dragging != null) {
            dragging = null;
            cfg.save();
        }
    }

    public boolean scroll(double amount) {
        if (amount == 0 || dragging != null) return false;
        int next = Math.max(0, Math.min(maxScroll, scroll + (amount < 0 ? 1 : -1)));
        if (next == scroll) return false;
        scroll = next;
        return true;
    }

    /** True when the key was used here. */
    public boolean key(Key key) {
        if (hex == null) return false;
        if (key == Key.BACKSPACE && !hex.isEmpty()) hex = hex.substring(0, hex.length() - 1);
        if (key == Key.ENTER) hex = null;
        return true;
    }

    public boolean typed(char c) {
        if (hex == null) return false;
        if (Character.digit(c, 16) >= 0 && c < 128 && hex.length() < 6) {
            hex += Character.toUpperCase(c);
            if (hex.length() == 6) {
                setColor(Integer.parseInt(hex, 16));
                hex = null;
                cfg.save();
            }
        }
        return true;
    }

    /** Called when the screen goes away for any reason. */
    public void closed() {
        cfg.save();
    }

    // ---------------------------------------------------------------- content

    private Look look() {
        return cfg.look(group);
    }

    private void setColor(int rgb) {
        look().color = rgb & 0xFFFFFF;
        look().colorByHealth = false;
        readHsb();
    }

    private void readHsb() {
        toHsb(look().color, hsb);
    }

    private void choose(int newTab) {
        tab = lastTab = newTab;
        scroll = 0;
        picker = false;
        if (newTab < GENERAL && group.ordinal() != newTab) {
            group = Group.values()[newTab];
            previewHealth = group.sampleHealth;
            preview.health = Float.NaN;
            preview.pops.clear();
        }
        rebuild();
    }

    private void rebuild() {
        readHsb();
        List<Row> r = new ArrayList<Row>();
        if (tab == GENERAL) general(r);
        else look(r);
        rows = r;
        dragging = null;
    }

    private void look(List<Row> r) {
        final Look l = look();
        r.add(new Toggle("Show on " + (group == Group.PLAYER ? "players" : group.label.toLowerCase(Locale.ROOT) + " mobs")) {
            boolean get() {
                return l.shown;
            }

            void set(boolean v) {
                l.shown = v;
            }
        });
        r.add(new StyleRow(0));
        r.add(new StyleRow(4));
        r.add(new ColorRow());
        if (picker) {
            r.add(new HsbSlider("Colour", 0));
            r.add(new HsbSlider("Strength", 1));
            r.add(new HsbSlider("Brightness", 2));
        }
        if (cfg.advanced) r.add(new HexRow());
        r.add(new Slider("Height above head", Look.MIN_HEIGHT, Look.MAX_HEIGHT, 0.05f) {
            float get() {
                return l.height;
            }

            void set(float v) {
                l.height = v;
            }

            String show() {
                return String.format(Locale.ROOT, "%.2f", l.height);
            }
        });
        r.add(new Slider("Size", Look.MIN_SIZE, Look.MAX_SIZE, 0.05f) {
            float get() {
                return l.size;
            }

            void set(float v) {
                l.size = v;
            }
        });
        r.add(new Toggle("Change colour as health drops") {
            boolean get() {
                return l.colorByHealth;
            }

            void set(boolean v) {
                l.colorByHealth = v;
            }
        });
        if (cfg.advanced) {
            r.add(new Slider("Width", Look.MIN_WIDTH, Look.MAX_WIDTH, 0.05f) {
                float get() {
                    return l.width;
                }

                void set(float v) {
                    l.width = v;
                }
            });
            r.add(new Slider("Opacity", Look.MIN_OPACITY, 1f, 0.05f) {
                float get() {
                    return l.opacity;
                }

                void set(float v) {
                    l.opacity = v;
                }
            });
            r.add(new Slider("Background opacity", 0f, 1f, 0.05f) {
                float get() {
                    return l.backOpacity;
                }

                void set(float v) {
                    l.backOpacity = v;
                }
            });
            r.add(new Toggle("Show the name") {
                boolean get() {
                    return l.showName;
                }

                void set(boolean v) {
                    l.showName = v;
                }
            });
            r.add(new Toggle("Show the numbers") {
                boolean get() {
                    return l.showNumber;
                }

                void set(boolean v) {
                    l.showNumber = v;
                }
            });
        }
        r.add(new Button("Use this look for everyone") {
            void run() {
                for (Look other : cfg.looks.values()) {
                    if (other != l) other.copyShapeFrom(l);
                }
            }
        });
        r.add(new Button("Reset this look") {
            void run() {
                l.reset();
                rebuild();
            }
        });
    }

    private void general(List<Row> r) {
        r.add(new Toggle("Show health bars") {
            boolean get() {
                return cfg.enabled;
            }

            void set(boolean v) {
                cfg.enabled = v;
            }
        });
        r.add(new Choice());
        r.add(new Slider("How far away", Config.MIN_DISTANCE, Config.MAX_DISTANCE, 4) {
            float get() {
                return cfg.distance;
            }

            void set(float v) {
                cfg.distance = Math.round(v);
            }

            String show() {
                return cfg.distance + " blocks";
            }
        });
        r.add(new Toggle("Floating damage numbers") {
            boolean get() {
                return cfg.damageNumbers;
            }

            void set(boolean v) {
                cfg.damageNumbers = v;
            }
        });
        r.add(new Toggle("Show on bosses") {
            boolean get() {
                return cfg.showBosses;
            }

            void set(boolean v) {
                cfg.showBosses = v;
            }
        });
        if (cfg.advanced) {
            r.add(new Toggle("White trail after a hit") {
                boolean get() {
                    return cfg.damageTrail;
                }

                void set(boolean v) {
                    cfg.damageTrail = v;
                }
            });
            r.add(new Toggle("Angry mobs count as hostile") {
                boolean get() {
                    return cfg.angryIsHostile;
                }

                void set(boolean v) {
                    cfg.angryIsHostile = v;
                }
            });
            r.add(new Toggle("Show my own (third person)") {
                boolean get() {
                    return cfg.showSelf;
                }

                void set(boolean v) {
                    cfg.showSelf = v;
                }
            });
            r.add(new Toggle("Fade bars far away") {
                boolean get() {
                    return cfg.fadeFar;
                }

                void set(boolean v) {
                    cfg.fadeFar = v;
                }
            });
            r.add(new Toggle("Keep far bars readable") {
                boolean get() {
                    return cfg.keepSizeFar;
                }

                void set(boolean v) {
                    cfg.keepSizeFar = v;
                }
            });
            r.add(new Slider("Most bars at once", Config.MIN_BARS, Config.MAX_BARS, 5) {
                float get() {
                    return cfg.maxBars;
                }

                void set(float v) {
                    cfg.maxBars = Math.round(v);
                }

                String show() {
                    return String.valueOf(cfg.maxBars);
                }
            });
        }
        r.add(new Button("Reset everything") {
            void run() {
                cfg.resetGeneral();
                for (Look l : cfg.looks.values()) l.reset();
                rebuild();
            }
        });
    }

    // ---------------------------------------------------------------- drawing

    public void render(Canvas c, int width, int height, int mouseX, int mouseY, long nanos) {
        float dt = lastNanos == 0 ? 0 : Math.max(0, Math.min(0.25f, (nanos - lastNanos) / 1e9f));
        lastNanos = nanos;
        mx = mouseX;
        my = mouseY;
        if (dragging != null) dragging.dragTo(mouseX);
        preview.update(previewHealth, group.sampleHealth, dt);
        hits.clear();

        int w = Math.min(width - 8, 430), h = Math.min(height - 8, 256);
        int x = (width - w) / 2, y = (height - h) / 2;
        c.fill(x, y, x + w, y + h, PANEL);
        c.fill(x, y, x + w, y + 2, 0xFF000000 | accent());

        header(c, x + 8, y + 7, w - 16);
        tabs(c, x + 8, y + 24, w - 16);
        int top = y + 46, bottom = y + h - 26;
        int left = Math.max(104, Math.min(158, w * 36 / 100));
        previewBox(c, x + 8, top, left, bottom - top);
        list(c, x + 8 + left + 8, top, w - 16 - left - 8, bottom - top);

        int fy = y + h - 21;
        if (w > 340) c.text("Changes save by themselves.", x + 8, fy + 4, SOFT, false);
        button(c, x + w - 8 - 70, fy, 70, 15, "Done", 0xFF000000 | mix(accent(), 0x000000, 0.45f), new Runnable() {
            public void run() {
                host.close();
            }
        });
    }

    private int accent() {
        return tab == GENERAL ? 0xB06CF0 : look().color;
    }

    private void header(Canvas c, int x, int y, int w) {
        c.text("Healthbar Heaven", x, y + 1, TEXT, true);
        int half = 54;
        segment(c, x + w - half * 2, y - 2, half, "Simple", !cfg.advanced, false);
        segment(c, x + w - half, y - 2, half, "Advanced", cfg.advanced, true);
    }

    private void segment(Canvas c, int x, int y, int w, String text, boolean on, final boolean value) {
        boolean over = over(x, y, w, 14);
        c.fill(x, y, x + w, y + 14, on ? 0xFFE9ECF2 : over ? CARD_HOVER : CARD);
        c.text(text, x + (w - c.textWidth(text)) / 2, y + 3, on ? 0xFF181A20 : SOFT, false);
        hit(x, y, w, 14, new Runnable() {
            public void run() {
                if (cfg.advanced == value) return;
                cfg.advanced = value;
                scroll = 0;
                rebuild();
                changed();
            }
        });
    }

    private void tabs(Canvas c, int x, int y, int w) {
        int n = GENERAL + 1;
        for (int i = 0; i < n; i++) {
            final int index = i;
            int x1 = x + w * i / n, x2 = x + w * (i + 1) / n - 2;
            if (i == n - 1) x2 = x + w;
            boolean on = tab == i;
            boolean over = over(x1, y, x2 - x1, 16);
            c.fill(x1, y, x2, y + 16, on ? CARD_HOVER : over ? 0xFF2A2E38 : CARD);
            String label = i == GENERAL ? "General" : Group.values()[i].label;
            int col = i == GENERAL ? 0xB06CF0 : cfg.look(Group.values()[i]).color;
            c.fill(x1, y + (on ? 14 : 15), x2, y + 16, 0xFF000000 | (on ? col : mix(col, 0x000000, 0.45f)));
            c.text(label, x1 + (x2 - x1 - c.textWidth(label)) / 2, y + 4, on ? TEXT : SOFT, false);
            hit(x1, y, x2 - x1, 16, new Runnable() {
                public void run() {
                    choose(index);
                    host.clickSound();
                }
            });
        }
    }

    private void previewBox(Canvas c, int x, int y, int w, int h) {
        int stage = h - 38;
        c.fill(x, y, x + w, y + stage, 0xFF3B4A63);
        c.fill(x, y + stage * 45 / 100, x + w, y + stage, 0xFF465875);
        c.fill(x, y + stage - 12, x + w, y + stage, 0xFF4C6B3C);
        c.fill(x, y + stage - 12, x + w, y + stage - 9, 0xFF6A9450);

        Look l = look();
        // The same proportions as in the world, scaled so that the highest setting still fits.
        float zoom = Math.min(0.62f, stage / 205f);
        float block = zoom / 0.014f;
        int px = Math.max(2, Math.round(block * 0.5f / 8));
        int head = px * 8;
        int cx = x + w / 2;
        int feet = y + stage - 9;
        int headTop = feet - head - px * 5;
        Faces.draw(c, group, cx - head / 2, headTop, px);

        if (l.shown && cfg.enabled) {
            float room = (w - 8) / 2f;
            float wide = (Overlay.halfWidth(l) + 2) * l.size * zoom;
            c.push();
            c.translate(cx, headTop - l.height * block);
            c.scale(zoom * l.size * Math.min(1, room / wide));
            Bars.draw(c, l, group.sampleName, previewHealth, group.sampleHealth, 0,
                cfg.damageTrail ? preview.trail : previewHealth, 1);
            if (cfg.damageNumbers) preview.drawPops(c, Math.min(30, Overlay.halfWidth(l)) - 14, -Bars.heightOf(l) - 10, 1);
            c.pop();
        } else {
            Bars.centered(c, "Hidden", cx, y + 8, 1, 0xFFFFFF, 0.7f);
        }

        int by = y + stage + 4;
        int half = (w - 4) / 2;
        button(c, x, by, half, 15, "Hit", 0xFF7A2E2E, new Runnable() {
            public void run() {
                previewHealth = Math.max(0, previewHealth - group.sampleHealth / 5f);
            }
        });
        button(c, x + half + 4, by, w - half - 4, 15, "Heal", 0xFF2F6B38, new Runnable() {
            public void run() {
                previewHealth = Math.min(group.sampleHealth, previewHealth + group.sampleHealth / 5f);
            }
        });
        String hp = "Health " + Bars.amount(previewHealth) + " / " + group.sampleHealth;
        c.text(hp, x + (w - c.textWidth(hp)) / 2, by + 21, SOFT, false);
    }

    private void list(Canvas c, int x, int y, int w, int h) {
        // Whole rows only, so nothing ever needs clipping.
        int inner = w - 6;
        int total = 0;
        for (Row r : rows) total += r.height() + 2;
        maxScroll = 0;
        if (total > h) {
            int fit = 0, i = rows.size();
            while (i > 0 && fit + rows.get(i - 1).height() + 2 <= h) fit += rows.get(--i).height() + 2;
            maxScroll = i;
        }
        scroll = Math.min(scroll, maxScroll);
        int at = y;
        int i = scroll;
        for (; i < rows.size(); i++) {
            Row r = rows.get(i);
            if (at + r.height() > y + h) break;
            r.x = x;
            r.y = at;
            r.w = inner;
            r.draw(c);
            at += r.height() + 2;
        }
        canScrollDown = i < rows.size();
        if (maxScroll > 0) {
            int bar = Math.max(12, h * h / total);
            int by = y + (h - bar) * scroll / maxScroll;
            c.fill(x + w - 3, y, x + w, y + h, CARD);
            c.fill(x + w - 3, by, x + w, by + bar, 0xFF6B7282);
            if (canScrollDown && y + h - at >= 8) {
                String more = "Scroll for more";
                c.text(more, x + (inner - c.textWidth(more)) / 2, y + h - 8, 0xFF7C8494, false);
            }
        }
    }

    private void button(Canvas c, int x, int y, int w, int h, String text, int color, final Runnable action) {
        boolean over = over(x, y, w, h);
        c.fill(x, y, x + w, y + h, over ? 0xFF000000 | mix(color, 0xFFFFFF, 0.18f) : color);
        c.fill(x, y + h - 1, x + w, y + h, 0x50000000);
        String s = Bars.fit(c, text, w - 4);
        c.text(s, x + (w - c.textWidth(s)) / 2, y + (h - 8) / 2 + 1, TEXT, true);
        hit(x, y, w, h, new Runnable() {
            public void run() {
                host.clickSound();
                action.run();
            }
        });
    }

    private boolean over(int x, int y, int w, int h) {
        return dragging == null && mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private void hit(int x, int y, int w, int h, Runnable action) {
        hits.add(new Hit(x, y, x + w, y + h, action));
    }

    private void changed() {
        host.clickSound();
        cfg.save();
    }

    // ---------------------------------------------------------------- rows

    private abstract static class Row {
        int x, y, w;

        abstract int height();

        abstract void draw(Canvas c);
    }

    private abstract class Toggle extends Row {
        final String label;

        Toggle(String label) {
            this.label = label;
        }

        abstract boolean get();

        abstract void set(boolean v);

        int height() {
            return 15;
        }

        void draw(Canvas c) {
            c.fill(x, y, x + w, y + 15, over(x, y, w, 15) ? CARD_HOVER : CARD);
            c.text(Bars.fit(c, label, w - 34), x + 5, y + 4, TEXT, false);
            boolean on = get();
            int sx = x + w - 25;
            c.fill(sx, y + 3, sx + 20, y + 12, on ? ON : TRACK);
            c.fill(on ? sx + 11 : sx + 1, y + 4, on ? sx + 19 : sx + 9, y + 11, 0xFFFFFFFF);
            hit(x, y, w, 15, new Runnable() {
                public void run() {
                    set(!get());
                    changed();
                }
            });
        }
    }

    private abstract class Slider extends Row {
        final String label;
        final float min, max, step;

        Slider(String label, float min, float max, float step) {
            this.label = label;
            this.min = min;
            this.max = max;
            this.step = step;
        }

        abstract float get();

        abstract void set(float v);

        String show() {
            return Math.round(get() * 100) + "%";
        }

        int height() {
            return 22;
        }

        void dragTo(double mouse) {
            float f = Bars.clamp((float) ((mouse - (x + 7)) / (w - 14)));
            float v = min + f * (max - min);
            if (step > 0) v = min + Math.round((v - min) / step) * step;
            set(Math.max(min, Math.min(max, v)));
        }

        void draw(Canvas c) {
            boolean active = dragging == this || over(x, y, w, 22);
            c.fill(x, y, x + w, y + 22, active ? CARD_HOVER : CARD);
            String value = show();
            c.text(Bars.fit(c, label, w - 16 - c.textWidth(value)), x + 5, y + 3, TEXT, false);
            c.text(value, x + w - 5 - c.textWidth(value), y + 3, SOFT, false);
            float f = Bars.clamp((get() - min) / (max - min));
            int x1 = x + 5, x2 = x + w - 5;
            track(c, x1, x2, x1 + 2 + Math.round((x2 - x1 - 4) * f));
            int knob = x1 + 2 + Math.round((x2 - x1 - 4) * f);
            c.fill(knob - 3, y + 12, knob + 3, y + 20, 0xFF15171C);
            c.fill(knob - 2, y + 13, knob + 2, y + 19, 0xFFFFFFFF);
            hit(x, y, w, 22, new Runnable() {
                public void run() {
                    dragging = Slider.this;
                    dragTo(mx);
                }
            });
        }

        void track(Canvas c, int x1, int x2, int knob) {
            c.fill(x1, y + 15, x2, y + 17, TRACK);
            c.fill(x1, y + 15, knob, y + 17, 0xFF000000 | accent());
        }
    }

    private final class HsbSlider extends Slider {
        final int part;

        HsbSlider(String label, int part) {
            super(label, 0, 1, 0);
            this.part = part;
        }

        float get() {
            return hsb[part];
        }

        void set(float v) {
            hsb[part] = v;
            look().color = fromHsb(hsb[0], hsb[1], hsb[2]);
            look().colorByHealth = false;
        }

        String show() {
            return part == 0 ? "" : super.show();
        }

        void track(Canvas c, int x1, int x2, int knob) {
            int n = part == 0 ? 36 : 18;
            for (int i = 0; i < n; i++) {
                float f = (i + 0.5f) / n;
                int rgb = part == 0 ? fromHsb(f, 1, 1) : part == 1 ? fromHsb(hsb[0], f, hsb[2]) : fromHsb(hsb[0], hsb[1], f);
                c.fill(x1 + (x2 - x1) * i / n, y + 13, x1 + (x2 - x1) * (i + 1) / n, y + 19, 0xFF000000 | rgb);
            }
        }
    }

    private final class StyleRow extends Row {
        final int from;

        StyleRow(int from) {
            this.from = from;
        }

        int height() {
            return 27;
        }

        void draw(Canvas c) {
            final Look l = look();
            for (int i = 0; i < 4; i++) {
                final Style s = Style.values()[from + i];
                int x1 = x + (w + 2) * i / 4, x2 = x + (w + 2) * (i + 1) / 4 - 2;
                boolean on = l.style == s;
                c.fill(x1, y, x2, y + 27, on ? 0xFF000000 | l.color : over(x1, y, x2 - x1, 27) ? 0xFF4A5060 : LINE);
                c.fill(x1 + 1, y + 1, x2 - 1, y + 26, on ? 0xFF2C303A : CARD);
                Look mini = miniLooks[group.ordinal()];
                if (mini == null) mini = miniLooks[group.ordinal()] = new Look(group);
                mini.copyShapeFrom(l);
                mini.color = l.color;
                mini.style = s;
                mini.width = 1;
                mini.opacity = 1;
                mini.showName = false;
                mini.showNumber = false;
                float max = group.sampleHealth;
                float scale = Math.min((x2 - x1 - 6) / 104f, s == Style.RING ? 0.52f : 0.6f);
                if (s == Style.NUMBER) scale = Math.min((x2 - x1 - 6) / 62f, 0.8f);
                if (s == Style.FRAME) scale = Math.min(scale, 0.58f);
                c.push();
                c.translate((x1 + x2) / 2f, y + 9 + s.bottom * scale + (s.top - s.bottom) * scale / 2);
                c.scale(scale);
                Bars.draw(c, mini, group.sampleName, max * 0.7f, max, 0, max * 0.7f, 1);
                c.pop();
                float ts = Math.min(1, (x2 - x1 - 4f) / Math.max(1, c.textWidth(s.label)));
                ts = Math.min(0.8f, ts);
                Bars.centered(c, s.label, (x1 + x2) / 2f, y + 18.5f, ts, on ? 0xFFFFFF : 0xA7ADB8, 1);
                hit(x1, y, x2 - x1, 27, new Runnable() {
                    public void run() {
                        l.style = s;
                        changed();
                    }
                });
            }
        }
    }

    private final class ColorRow extends Row {
        int height() {
            return 17;
        }

        void draw(Canvas c) {
            c.fill(x, y, x + w, y + 17, CARD);
            boolean known = false;
            int size = 11;
            int pitch = Math.min(17, (w - 10 - 38) / SWATCHES.length);
            int sx = x + w - 5 - 34 - pitch * SWATCHES.length;
            if (sx - x > 40) c.text("Colour", x + 5, y + 5, TEXT, false);
            for (final int rgb : SWATCHES) {
                boolean on = look().color == rgb;
                known |= on;
                if (on) c.fill(sx - 2, y + 1, sx + size + 2, y + 16, 0xFFFFFFFF);
                c.fill(sx - 1, y + 2, sx + size + 1, y + 15, 0xFF15171C);
                c.fill(sx, y + 3, sx + size, y + 14, 0xFF000000 | (over(sx - 1, y, pitch, 17) ? mix(rgb, 0xFFFFFF, 0.25f) : rgb));
                hit(sx - 1, y, pitch, 17, new Runnable() {
                    public void run() {
                        setColor(rgb);
                        changed();
                    }
                });
                sx += pitch;
            }
            // Rainbow tile: any colour.
            int px = x + w - 5 - 32;
            c.fill(px - 1, y + 2, px + 33, y + 15, picker || !known ? 0xFFFFFFFF : 0xFF15171C);
            for (int i = 0; i < 16; i++) {
                c.fill(px + i * 2, y + 3, px + i * 2 + 2, y + 14, 0xFF000000 | fromHsb((i + 0.5f) / 16, over(px, y, 32, 17) ? 0.6f : 0.85f, 1));
            }
            c.fill(px + 8, y + 3, px + 24, y + 14, 0xFF000000 | look().color);
            hit(px, y, 32, 17, new Runnable() {
                public void run() {
                    picker = !picker;
                    rebuild();
                    host.clickSound();
                }
            });
        }
    }

    private final class HexRow extends Row {
        int height() {
            return 15;
        }

        void draw(Canvas c) {
            c.fill(x, y, x + w, y + 15, over(x, y, w, 15) ? CARD_HOVER : CARD);
            c.text("Colour code", x + 5, y + 4, TEXT, false);
            int bx = x + w - 57;
            c.fill(bx, y + 1, bx + 52, y + 14, hex != null ? 0xFFFFFFFF : LINE);
            c.fill(bx + 1, y + 2, bx + 51, y + 13, 0xFF15171C);
            String s = hex != null ? "#" + hex + "_" : String.format("#%06X", look().color);
            c.text(s, bx + 4, y + 4, hex != null ? TEXT : SOFT, false);
            hit(x, y, w, 15, new Runnable() {
                public void run() {
                    hex = "";
                    host.clickSound();
                }
            });
        }
    }

    /** When to show the bars, as two rows of two buttons. */
    private final class Choice extends Row {
        int height() {
            return 44;
        }

        void draw(Canvas c) {
            c.fill(x, y, x + w, y + 44, CARD);
            c.text("Show them", x + 5, y + 4, TEXT, false);
            Config.When[] all = Config.When.values();
            for (int i = 0; i < all.length; i++) {
                final Config.When when = all[i];
                int cw = (w - 12) / 2;
                int bx = x + 5 + (i % 2) * (cw + 2), by = y + 14 + (i / 2) * 14;
                boolean on = cfg.when == when;
                c.fill(bx, by, bx + cw, by + 13, on ? 0xFFE9ECF2 : over(bx, by, cw, 13) ? 0xFF4A5060 : LINE);
                String s = Bars.fit(c, when.label, cw - 2);
                c.text(s, bx + (cw - c.textWidth(s)) / 2, by + 3, on ? 0xFF181A20 : TEXT, false);
                hit(bx, by, cw, 13, new Runnable() {
                    public void run() {
                        cfg.when = when;
                        changed();
                    }
                });
            }
        }
    }

    private abstract class Button extends Row {
        final String label;

        Button(String label) {
            this.label = label;
        }

        abstract void run();

        int height() {
            return 15;
        }

        void draw(Canvas c) {
            button(c, x, y, w, 15, label, LINE, new Runnable() {
                public void run() {
                    Button.this.run();
                    cfg.save();
                }
            });
        }
    }

    // ---------------------------------------------------------------- colours

    static int mix(int a, int b, float t) {
        int r = Math.round((a >> 16 & 255) * (1 - t) + (b >> 16 & 255) * t);
        int g = Math.round((a >> 8 & 255) * (1 - t) + (b >> 8 & 255) * t);
        int bl = Math.round((a & 255) * (1 - t) + (b & 255) * t);
        return r << 16 | g << 8 | bl;
    }

    static int fromHsb(float h, float s, float b) {
        float v = b * 255;
        float k = (h - (float) Math.floor(h)) * 6;
        int i = (int) k;
        float f = k - i;
        int p = Math.round(v * (1 - s)), q = Math.round(v * (1 - s * f)), t = Math.round(v * (1 - s * (1 - f)));
        int n = Math.round(v);
        switch (i) {
            case 0:
                return n << 16 | t << 8 | p;
            case 1:
                return q << 16 | n << 8 | p;
            case 2:
                return p << 16 | n << 8 | t;
            case 3:
                return p << 16 | q << 8 | n;
            case 4:
                return t << 16 | p << 8 | n;
            default:
                return n << 16 | p << 8 | q;
        }
    }

    static void toHsb(int rgb, float[] out) {
        int r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255;
        int max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
        out[2] = max / 255f;
        out[1] = max == 0 ? 0 : (max - min) / (float) max;
        if (max == min) {
            out[0] = 0;
            return;
        }
        float d = max - min, h;
        if (r == max) h = (g - b) / d;
        else if (g == max) h = 2 + (b - r) / d;
        else h = 4 + (r - g) / d;
        h /= 6;
        out[0] = h < 0 ? h + 1 : h;
    }
}
