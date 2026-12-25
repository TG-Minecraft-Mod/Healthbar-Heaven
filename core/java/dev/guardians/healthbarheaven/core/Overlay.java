package dev.guardians.healthbarheaven.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/** Draws every health bar in view and remembers recent damage. */
public final class Overlay {
    /** Blocks that one drawing unit covers, so a bar is about 1.3 blocks wide. */
    private static final float BLOCKS_PER_UNIT = 0.014f;
    private static final float NAME_TAG_BLOCKS = 0.3f;
    private static final float FIGHT_SECONDS = 6f;
    private static final int MAX_POPS = 6;

    /** What happened to one mob lately. Also used by the preview in the settings. */
    static final class Memory {
        float health = Float.NaN;
        float trail;
        float holdTrail;
        float sinceChange = 999f;
        long seen;
        final List<Pop> pops = new ArrayList<Pop>();

        void update(float now, float max, float dt) {
            if (Float.isNaN(health)) {
                health = now;
                trail = now;
            }
            sinceChange += dt;
            float diff = now - health;
            if (Math.abs(diff) > 0.05f) {
                if (pops.size() >= MAX_POPS) pops.remove(0);
                pops.add(new Pop(diff, pops.size()));
                if (diff < 0) {
                    if (trail < health) trail = health;
                    holdTrail = 0.35f;
                    sinceChange = 0;
                }
                health = now;
            }
            holdTrail -= dt;
            if (holdTrail <= 0) trail -= Math.max(max, 1) * dt * 1.2f;
            if (trail < now) trail = now;
            for (Iterator<Pop> it = pops.iterator(); it.hasNext(); ) {
                Pop p = it.next();
                p.age += dt;
                if (p.age > Pop.LIFE) it.remove();
            }
        }

        /** Floating "-4" and "+2" texts beside a bar whose top is at {@code top}. */
        void drawPops(Canvas c, float half, float top, float alpha) {
            for (Pop p : pops) {
                float k = p.age / Pop.LIFE;
                float a = alpha * (k < 0.6f ? 1 : (1 - k) / 0.4f);
                String text = (p.amount < 0 ? "-" : "+") + Bars.amount(Math.abs(p.amount));
                float side = p.lane % 2 == 0 ? half + 2 : -half - 2 - c.textWidth(text);
                Bars.textAt(c, text, side, top - 14 * k, 1f, p.amount < 0 ? 0xFFD84D : 0x7DF08A, a);
            }
        }
    }

    static final class Pop {
        static final float LIFE = 0.9f;
        final float amount;
        final int lane;
        float age;

        Pop(float amount, int lane) {
            this.amount = amount;
            this.lane = lane;
        }
    }

    private static final class Shown {
        Target target;
        Memory memory;
        float x, y, scale, alpha, depth;
    }

    private static final Comparator<Shown> NEAR_FIRST = new Comparator<Shown>() {
        @Override
        public int compare(Shown a, Shown b) {
            return Float.compare(a.depth, b.depth);
        }
    };

    private final Map<Integer, Memory> memories = new HashMap<Integer, Memory>();
    private long lastNanos;
    private long frame;

    public void clear() {
        memories.clear();
    }

    public void render(Canvas c, Config cfg, List<Target> targets, Projection view, long nanos) {
        float dt = lastNanos == 0 ? 0 : Math.max(0, Math.min(0.25f, (nanos - lastNanos) / 1e9f));
        lastNanos = nanos;
        frame++;

        List<Shown> shown = new ArrayList<Shown>();
        for (Target t : targets) {
            Memory mem = memories.get(t.id);
            if (mem == null) memories.put(t.id, mem = new Memory());
            mem.seen = frame;
            mem.update(t.health, t.max, dt);
            Look look = cfg.look(t.group);
            if (!look.shown || !allowed(cfg, t, mem)) continue;
            double above = look.height + (t.hasNameTag ? NAME_TAG_BLOCKS : 0);
            if (!view.project(t.x, t.y + above, t.z)) continue;
            Shown s = new Shown();
            s.target = t;
            s.memory = mem;
            s.x = view.x;
            s.y = view.y;
            s.depth = view.depth;
            float scale = view.unitsPerBlock() * BLOCKS_PER_UNIT;
            s.scale = Math.max(cfg.keepSizeFar ? 0.6f : 0.12f, Math.min(1.6f, scale)) * look.size;
            float fadeFrom = cfg.distance * 0.75f;
            s.alpha = cfg.fadeFar && s.depth > fadeFrom
                ? Math.max(0.25f, 1 - (s.depth - fadeFrom) / (cfg.distance - fadeFrom) * 0.75f) : 1;
            shown.add(s);
        }
        for (Iterator<Memory> it = memories.values().iterator(); it.hasNext(); ) {
            if (it.next().seen != frame) it.remove();
        }

        Collections.sort(shown, NEAR_FIRST);
        for (int i = Math.min(shown.size(), cfg.maxBars) - 1; i >= 0; i--) {
            Shown s = shown.get(i);
            Target t = s.target;
            Look look = cfg.look(t.group);
            c.push();
            c.translate(s.x, s.y);
            c.scale(s.scale);
            Bars.draw(c, look, t.name, t.health, t.max, t.absorb, cfg.damageTrail ? s.memory.trail : t.health, s.alpha);
            if (cfg.damageNumbers) s.memory.drawPops(c, halfWidth(look), -Bars.heightOf(look), s.alpha);
            c.pop();
        }
    }

    static float halfWidth(Look look) {
        switch (look.style) {
            case RING:
                return 15;
            case NUMBER:
                return 26;
            default:
                return 48 * look.width;
        }
    }

    private static boolean allowed(Config cfg, Target t, Memory mem) {
        // Never through walls: that would be an unfair advantage on servers.
        if (!t.inSight) return false;
        switch (cfg.when) {
            case HURT:
                return t.health < t.max - 0.01f;
            case LOOKING:
                return t.looking;
            case FIGHT:
                return t.hurt || mem.sinceChange < FIGHT_SECONDS;
            default:
                return true;
        }
    }
}
