package dev.guardians.healthbarheaven.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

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
        int nextLane;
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
                pops.add(new Pop(diff, nextLane++));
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
            if (!pops.isEmpty()) {
                for (int i = pops.size() - 1; i >= 0; i--) {
                    Pop p = pops.get(i);
                    p.age += dt;
                    if (p.age > Pop.LIFE) pops.remove(i);
                }
            }
        }

        /** Floating "-4" and "+2" texts beside a bar whose top is at {@code top}. */
        void drawPops(Canvas c, float half, float top, float alpha) {
            if (pops.isEmpty()) return;
            for (int i = 0, n = pops.size(); i < n; i++) {
                Pop p = pops.get(i);
                float k = p.age / Pop.LIFE;
                float a = alpha * (k < 0.6f ? 1 : (1 - k) / 0.4f);
                float side = p.lane % 2 == 0 ? half + 2 : -half - 2 - c.textWidth(p.text);
                Bars.textAt(c, p.text, side, top - 14 * k, 1f, p.amount < 0 ? 0xFFD84D : 0x7DF08A, a);
            }
        }
    }

    static final class Pop {
        static final float LIFE = 0.9f;
        final float amount;
        final int lane;
        final String text;
        float age;

        Pop(float amount, int lane) {
            this.amount = amount;
            this.lane = lane;
            this.text = (amount < 0 ? "-" : "+") + Bars.amount(Math.abs(amount));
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

    private final IntMap<Memory> memories = new IntMap<Memory>();
    private final List<Shown> shown = new ArrayList<Shown>();
    private final List<Shown> pool = new ArrayList<Shown>();
    private long lastNanos;
    private long frame;
    private final IntMap.Check<Memory> pruneUnseen = new IntMap.Check<Memory>() {
        @Override
        public boolean remove(Memory m) {
            return m.seen != frame;
        }
    };

    public boolean hasMemories() {
        return !memories.isEmpty();
    }

    public void clear() {
        memories.clear();
        shown.clear();
        pool.clear();
        lastNanos = 0;
    }

    public void render(Canvas c, Config cfg, List<Target> targets, Projection view, long nanos) {
        float dt = lastNanos == 0 ? 0 : Math.max(0, Math.min(0.25f, (nanos - lastNanos) / 1e9f));
        lastNanos = nanos;
        frame++;

        shown.clear();
        int pooled = 0;
        int touched = 0;
        float minScale = cfg.keepSizeFar ? 0.6f : 0.12f;
        float fadeFrom = cfg.distance * 0.75f;
        float fadeSpan = cfg.distance - fadeFrom;
        float screenW = view.width(), screenH = view.height();
        for (int idx = 0, n = targets.size(); idx < n; idx++) {
            Target t = targets.get(idx);
            Memory mem = memories.get(t.id);
            if (mem == null) memories.put(t.id, mem = new Memory());
            if (mem.seen != frame) {
                mem.seen = frame;
                touched++;
            }
            mem.update(t.health, t.max, dt);
            // A target may already be hurt when first seen, or absorb the entire hit.
            if (t.hurt) mem.sinceChange = 0;
            Look look = cfg.look(t.group);
            if (!look.shown || !allowed(cfg, t, mem)) continue;
            double above = look.height + (t.hasNameTag ? NAME_TAG_BLOCKS : 0);
            if (!view.project(t.x, t.y + above, t.z)) continue;
            float scale = Math.max(minScale, Math.min(1.6f, view.unitsPerBlock() * BLOCKS_PER_UNIT)) * look.size;
            float halfW = (halfWidth(look) + (cfg.damageNumbers ? 40 : 8)) * scale;
            float topH = (Bars.heightOf(look) + (cfg.damageNumbers ? 28 : 8)) * scale;
            float bottomH = 12 * scale;
            if (view.x + halfW < 0 || view.x - halfW > screenW || view.y + bottomH < 0 || view.y - topH > screenH) continue;
            Shown s;
            if (pooled < pool.size()) {
                s = pool.get(pooled++);
            } else {
                s = new Shown();
                pool.add(s);
                pooled++;
            }
            s.target = t;
            s.memory = mem;
            s.x = view.x;
            s.y = view.y;
            s.depth = view.depth;
            s.scale = scale;
            s.alpha = cfg.fadeFar && s.depth > fadeFrom
                ? Math.max(0.25f, 1 - (s.depth - fadeFrom) / fadeSpan * 0.75f) : 1;
            shown.add(s);
        }
        if (touched < memories.size()) {
            memories.removeIf(pruneUnseen);
        }

        if (shown.size() > 1) Collections.sort(shown, NEAR_FIRST);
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
                return mem.sinceChange < FIGHT_SECONDS;
            default:
                return true;
        }
    }
}
