package dev.guardians.healthbarheaven.mc;

import dev.guardians.healthbarheaven.core.Bridge;
import dev.guardians.healthbarheaven.core.Config;
import dev.guardians.healthbarheaven.core.Group;
import dev.guardians.healthbarheaven.core.HealthbarHeaven;
import dev.guardians.healthbarheaven.core.IntFlags;
import dev.guardians.healthbarheaven.core.Look;
import dev.guardians.healthbarheaven.core.Projection;
import dev.guardians.healthbarheaven.core.Style;
import dev.guardians.healthbarheaven.core.Target;
import dev.guardians.healthbarheaven.mixin.mc.GameRendererMixin;
import java.io.File;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Camera;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
//#if MC>=1.16
import net.minecraft.world.entity.NeutralMob;
//#endif
//#if MC<1.15
import org.lwjgl.opengl.GL11;
//#endif
//#if MC>=1.15
import com.mojang.blaze3d.vertex.PoseStack;
//#endif
//#if MC<1.19.3
import java.nio.FloatBuffer;
import org.lwjgl.BufferUtils;
//#endif
//#if MC>=1.20 && MC<26.1
import net.minecraft.client.gui.GuiGraphics;
//#endif
//#if MC>=26.1
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.state.level.CameraRenderState;
//#endif

/** Reads the world and draws the health bars. */
public final class Game implements Bridge {
    private static final int SIGHT_TICKS = 3;
    private static final int FLAG_BOSS = 1, FLAG_NEUTRAL = 2;

    private static KeyMapping key;
    private static final Projection VIEW = new Projection();
    private static final float[] PROJ_BUF = new float[16];
    private static final float[] BOB_BUF = new float[16];
    private static final float[] VIEW_BUF = new float[16];
    //#if MC>=1.15
    private static final PoseStack BOB_POSE = new PoseStack();
    //#endif
    //#if MC<1.19.3
    private static final FloatBuffer BOB_BUFFER = BufferUtils.createFloatBuffer(16);
    //#endif
    private static final Map<EntityType<?>, Integer> TYPE_FLAGS = new IdentityHashMap<EntityType<?>, Integer>();
    private static final List<Target> TARGETS = new ArrayList<Target>();
    private static final List<Target> TARGET_POOL = new ArrayList<Target>();
    private static IntFlags sight = new IntFlags();
    private static IntFlags nextSight = new IntFlags();
    private static Object lastLevel;
    private static int ticks;
    private static boolean broken;

    @Override
    public File gameDir() {
        return Minecraft.getInstance().gameDirectory;
    }

    @Override
    public Object settings(Object parent) {
        return new MenuScreen((Screen) parent);
    }

    // ---------------------------------------------------------------- key

    public static KeyMapping[] withKey(KeyMapping[] all) {
        for (KeyMapping k : all) {
            if (k == key && k != null) return all;
        }
        if (key == null) {
            //#if MC<1.17
            key = new KeyMapping(HealthbarHeaven.KEY_NAME, 59, "key.categories.misc");
            //#endif
            //#if MC>=1.17 && MC<1.21.9
            key = new KeyMapping(HealthbarHeaven.KEY_NAME, com.mojang.blaze3d.platform.InputConstants.KEY_SEMICOLON, "key.categories.misc");
            //#endif
            //#if MC>=1.21.9
            key = new KeyMapping(HealthbarHeaven.KEY_NAME, com.mojang.blaze3d.platform.InputConstants.KEY_SEMICOLON, KeyMapping.Category.MISC);
            //#endif
        }
        KeyMapping[] more = java.util.Arrays.copyOf(all, all.length + 1);
        more[all.length] = key;
        return more;
    }

    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        ticks++;
        if (key != null) {
            boolean pressed = false;
            while (key.consumeClick()) pressed = true;
            if (pressed && screen(mc) == null) show(new MenuScreen(null));
        }
        if (mc.level != lastLevel) {
            lastLevel = mc.level;
            sight.clear();
            nextSight.clear();
            TARGETS.clear();
            TARGET_POOL.clear();
            HealthbarHeaven.OVERLAY.clear();
        }
        if (mc.level == null || mc.player == null || !HealthbarHeaven.config().enabled) return;
        updateSight(mc);
    }

    static Screen screen(Minecraft mc) {
        //#if MC<26.2
        return mc.screen;
        //#endif
        //#if MC>=26.2
        return mc.gui.screen();
        //#endif
    }

    static void show(Screen s) {
        //#if MC<26.2
        Minecraft.getInstance().setScreen(s);
        //#endif
        //#if MC>=26.2
        Minecraft.getInstance().gui.setScreen(s);
        //#endif
    }

    static void click() {
        //#if MC<26.4
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        //#endif
        //#if MC>=26.4
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK));
        //#endif
    }

    // ---------------------------------------------------------------- drawing

    private static boolean canDraw(Minecraft mc, Config cfg) {
        // The settings show their own preview; bars behind it would only distract.
        return !broken && cfg.enabled && mc.level != null && mc.player != null
            && !hudHidden(mc) && !(screen(mc) instanceof MenuScreen);
    }

    //#if MC<1.16
    public static void hud(float partial) {
        Minecraft mc = Minecraft.getInstance();
        Config cfg = HealthbarHeaven.config();
        if (!canDraw(mc, cfg)) return;
        draw(mc, cfg, null, partial);
    }
    //#endif
    //#if MC>=1.16 && MC<1.20
    public static void hud(PoseStack pose, float partial) {
        Minecraft mc = Minecraft.getInstance();
        Config cfg = HealthbarHeaven.config();
        if (!canDraw(mc, cfg)) return;
        draw(mc, cfg, pose, partial);
    }
    //#endif
    //#if MC>=1.20 && MC<26.1
    public static void hud(GuiGraphics g, float partial) {
        Minecraft mc = Minecraft.getInstance();
        Config cfg = HealthbarHeaven.config();
        if (!canDraw(mc, cfg)) return;
        draw(mc, cfg, g, partial);
    }
    //#endif
    //#if MC>=26.1
    public static void hud(GuiGraphicsExtractor g, float partial) {
        Minecraft mc = Minecraft.getInstance();
        Config cfg = HealthbarHeaven.config();
        if (!canDraw(mc, cfg)) return;
        draw(mc, cfg, g, partial);
    }
    //#endif

    //#if MC<1.16
    private static void draw(Minecraft mc, Config cfg, Object unused, float partial) {
    //#endif
    //#if MC>=1.16 && MC<1.20
    private static void draw(Minecraft mc, Config cfg, PoseStack pose, float partial) {
    //#endif
    //#if MC>=1.20 && MC<26.1
    private static void draw(Minecraft mc, Config cfg, GuiGraphics g, float partial) {
    //#endif
    //#if MC>=26.1
    private static void draw(Minecraft mc, Config cfg, GuiGraphicsExtractor g, float partial) {
    //#endif
        try {
            if (!camera(mc, partial)) return;
            List<Target> targets = targets(mc, cfg, partial);
            if (targets.isEmpty() && !HealthbarHeaven.OVERLAY.hasMemories()) return;
            //#if MC<1.16
            GuiCanvas c = new GuiCanvas(mc.font);
            //#endif
            //#if MC>=1.16 && MC<1.20
            GuiCanvas c = new GuiCanvas(mc.font, pose);
            //#endif
            //#if MC>=1.20 && MC<26.1
            GuiCanvas c = new GuiCanvas(mc.font, g);
            //#endif
            //#if MC>=26.1
            GuiCanvas c = new GuiCanvas(mc.font, g);
            //#endif
            //#if MC<1.20
            renderOverlay(c, cfg, targets);
            //#endif
            //#if MC>=1.20 && MC<1.21.2
            g.drawManaged(() -> renderOverlay(c, cfg, targets));
            //#endif
            //#if MC>=1.21.2
            renderOverlay(c, cfg, targets);
            //#endif
        } catch (RuntimeException e) {
            // A health bar is never worth a crash.
            broken = true;
            System.err.println("[Healthbar Heaven] Stopped drawing after an error:");
            e.printStackTrace();
        }
    }

    private static void renderOverlay(GuiCanvas c, Config cfg, List<Target> targets) {
        c.behind();
        try {
            HealthbarHeaven.OVERLAY.render(c, cfg, targets, VIEW, System.nanoTime());
        } finally {
            c.done();
        }
    }

    private static boolean hudHidden(Minecraft mc) {
        //#if MC<26.2
        return mc.options.hideGui;
        //#endif
        //#if MC>=26.2
        return mc.gui.hud.isHidden();
        //#endif
    }

    private static Camera camera(Minecraft mc) {
        //#if MC<26.2
        return mc.gameRenderer.getMainCamera();
        //#endif
        //#if MC>=26.2
        return mc.gameRenderer.mainCamera();
        //#endif
    }

    private static Vec3 cameraPos(Minecraft mc) {
        //#if MC<1.21.11
        return camera(mc).getPosition();
        //#endif
        //#if MC>=1.21.11
        return camera(mc).position();
        //#endif
    }

    /** Sets up {@link #VIEW} exactly like the world was drawn, including walking and hurt movement. */
    private static boolean camera(Minecraft mc, float partial) {
        Camera cam = camera(mc);
        if (!cam.isInitialized()) return false;
        GameRendererMixin r = (GameRendererMixin) mc.gameRenderer;
        //#if MC<1.15
        float width = mc.window.getGuiScaledWidth(), height = mc.window.getGuiScaledHeight();
        //#endif
        //#if MC>=1.15
        float width = mc.getWindow().getGuiScaledWidth(), height = mc.getWindow().getGuiScaledHeight();
        //#endif
        //#if MC>=26.1
        CameraRenderState s = r.hbh$state().levelRenderState.cameraRenderState;
        if (!s.initialized || s.pos == null) return false;
        BOB_POSE.pushPose();
        try {
            r.hbh$bobHurt(s, BOB_POSE);
            if (mc.options.bobView().get()) r.hbh$bobView(s, BOB_POSE);
            BOB_POSE.last().pose().get(BOB_BUF);
        } finally {
            BOB_POSE.popPose();
        }
        VIEW.camX = s.pos.x;
        VIEW.camY = s.pos.y;
        VIEW.camZ = s.pos.z;
        VIEW.set(s.projectionMatrix.get(PROJ_BUF), BOB_BUF, s.viewRotationMatrix.get(VIEW_BUF), width, height);
        //#endif
        //#if MC<26.1
        Vec3 at = cameraPos(mc);
        VIEW.camX = at.x;
        VIEW.camY = at.y;
        VIEW.camZ = at.z;
        double fov = r.hbh$fov(cam, partial, true);
        //#if MC<1.15
        BOB_BUFFER.clear();
        GL11.glPushMatrix();
        GL11.glLoadIdentity();
        r.hbh$bobHurt(partial);
        if (mc.options.bobView) r.hbh$bobView(partial);
        GL11.glGetFloatv(GL11.GL_MODELVIEW_MATRIX, BOB_BUFFER);
        GL11.glPopMatrix();
        BOB_BUFFER.rewind();
        BOB_BUFFER.get(BOB_BUF);
        //#endif
        //#if MC>=1.15
        BOB_POSE.pushPose();
        try {
            r.hbh$bobHurt(BOB_POSE, partial);
            //#if MC<1.19
            if (mc.options.bobView) r.hbh$bobView(BOB_POSE, partial);
            //#endif
            //#if MC>=1.19
            if (mc.options.bobView().get()) r.hbh$bobView(BOB_POSE, partial);
            //#endif
            //#if MC<1.19.3
            BOB_BUFFER.clear();
            BOB_POSE.last().pose().store(BOB_BUFFER);
            BOB_BUFFER.rewind();
            BOB_BUFFER.get(BOB_BUF);
            //#endif
            //#if MC>=1.19.3
            BOB_POSE.last().pose().get(BOB_BUF);
            //#endif
        } finally {
            BOB_POSE.popPose();
        }
        //#endif
        //#if MC<1.21.11
        VIEW.set(fov, cam.getYRot(), cam.getXRot(), BOB_BUF, width, height);
        //#endif
        //#if MC>=1.21.11
        VIEW.set(fov, cam.yRot(), cam.xRot(), BOB_BUF, width, height);
        //#endif
        //#endif
        return true;
    }

    // ---------------------------------------------------------------- mobs and players

    private static List<Target> targets(Minecraft mc, Config cfg, float partial) {
        TARGETS.clear();
        int pooled = 0;
        boolean checkLooking = cfg.when == Config.When.LOOKING;
        double nearest = Double.MAX_VALUE;
        Target lookingTarget = null;
        Vec3 from = null, to = null;
        if (checkLooking) {
            from = new Vec3(VIEW.camX, VIEW.camY, VIEW.camZ);
            Vec3 dir = mc.player.getViewVector(partial);
            to = from.add(dir.x * cfg.distance, dir.y * cfg.distance, dir.z * cfg.distance);
        }
        double maxDist2 = (double) cfg.distance * cfg.distance;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!wanted(mc, cfg, e, maxDist2)) continue;
            LivingEntity l = (LivingEntity) e;
            Group g = group(l, cfg);
            Look look = cfg.look(g);
            if (!look.shown) continue;
            Target t;
            if (pooled < TARGET_POOL.size()) {
                t = TARGET_POOL.get(pooled++);
            } else {
                t = new Target();
                TARGET_POOL.add(t);
                pooled++;
            }
            t.id = e.getId();
            t.group = g;
            t.name = (look.showName || look.style == Style.FRAME) ? e.getName().getString() : "";
            t.health = l.getHealth();
            t.max = l.getMaxHealth();
            t.absorb = l.getAbsorptionAmount();
            t.x = e.xOld + (x(e) - e.xOld) * partial;
            t.y = e.yOld + (y(e) - e.yOld) * partial + e.getBbHeight();
            t.z = e.zOld + (z(e) - e.zOld) * partial;
            t.hurt = l.hurtTime > 0;
            t.hasNameTag = nameTag(mc, e);
            t.looking = false;
            boolean seen;
            if (cfg.when == Config.When.HURT && t.health >= t.max - 0.01f) {
                seen = false;
            } else {
                byte cachedSight = sight.get(t.id);
                if (cachedSight == IntFlags.ABSENT) {
                    if (from == null) from = new Vec3(VIEW.camX, VIEW.camY, VIEW.camZ);
                    seen = sees(mc, from, l);
                    sight.put(t.id, seen);
                } else {
                    seen = cachedSight == IntFlags.TRUE;
                }
            }
            t.inSight = seen;
            if (checkLooking && seen && e.getBoundingBox().inflate(0.2).clip(from, to).isPresent()) {
                double d = distance2(e);
                if (d < nearest) {
                    nearest = d;
                    if (lookingTarget != null) lookingTarget.looking = false;
                    lookingTarget = t;
                    t.looking = true;
                }
            }
            TARGETS.add(t);
        }
        return TARGETS;
    }

    private static double distance2(Entity e) {
        double dx = x(e) - VIEW.camX, dy = y(e) - VIEW.camY, dz = z(e) - VIEW.camZ;
        return dx * dx + dy * dy + dz * dz;
    }

    private static int typeFlags(EntityType<?> type) {
        Integer cached = TYPE_FLAGS.get(type);
        if (cached != null) return cached;
        String id = type.getDescriptionId();
        int flags = 0;
        if (id.endsWith(".ender_dragon") || id.endsWith(".wither")) flags |= FLAG_BOSS;
        if (Group.isNeutralId(id)) flags |= FLAG_NEUTRAL;
        TYPE_FLAGS.put(type, flags);
        return flags;
    }

    private static boolean wanted(Minecraft mc, Config cfg, Entity e, double maxDist2) {
        if (!(e instanceof LivingEntity) || e instanceof ArmorStand || !e.isAlive() || e.isSpectator()) return false;
        if (distance2(e) > maxDist2) return false;
        LivingEntity l = (LivingEntity) e;
        if (l.getMaxHealth() <= 0 || l.getHealth() <= 0) return false;
        LocalPlayer me = mc.player;
        if (e == me || e == mc.getCameraEntity()) {
            if (!cfg.showSelf || !camera(mc).isDetached()) return false;
        } else if (e == me.getVehicle() || e.isInvisibleTo(me) || e.isInvisible()) {
            return false;
        }
        if (!cfg.showBosses && (typeFlags(e.getType()) & FLAG_BOSS) != 0) return false;
        return true;
    }

    private static Group group(LivingEntity e, Config cfg) {
        if (e instanceof Player) return Group.PLAYER;
        if (cfg.angryIsHostile && e instanceof Mob && angry((Mob) e)) return Group.HOSTILE;
        if ((typeFlags(e.getType()) & FLAG_NEUTRAL) != 0) return Group.NEUTRAL;
        return e instanceof Enemy ? Group.HOSTILE : Group.PASSIVE;
    }

    private static boolean angry(Mob m) {
        //#if MC>=1.16
        if (m instanceof NeutralMob && ((NeutralMob) m).isAngry()) return true;
        //#endif
        return m.isAggressive();
    }

    private static boolean nameTag(Minecraft mc, Entity e) {
        if (e instanceof Player) return e != mc.player;
        return e.hasCustomName() && (e.isCustomNameVisible() || e == mc.crosshairPickEntity);
    }

    /** Checks a third of the mobs every tick, which is plenty and keeps crowds cheap. */
    private static void updateSight(Minecraft mc) {
        if (!camera(mc).isInitialized()) return;
        Config cfg = HealthbarHeaven.config();
        Vec3 at = cameraPos(mc);
        VIEW.camX = at.x;
        VIEW.camY = at.y;
        VIEW.camZ = at.z;
        double maxDist2 = (double) cfg.distance * cfg.distance;
        boolean hurtOnly = cfg.when == Config.When.HURT;
        nextSight.clear();
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!wanted(mc, cfg, e, maxDist2)) continue;
            LivingEntity l = (LivingEntity) e;
            if (hurtOnly && l.getHealth() >= l.getMaxHealth() - 0.01f) continue;
            if (!cfg.look(group(l, cfg)).shown) continue;
            int id = e.getId();
            byte old = sight.get(id);
            boolean due = (id + ticks) % SIGHT_TICKS == 0;
            nextSight.put(id, old == IntFlags.ABSENT || due ? sees(mc, at, l) : old == IntFlags.TRUE);
        }
        IntFlags swap = sight;
        sight = nextSight;
        nextSight = swap;
    }

    private static boolean sees(Minecraft mc, Vec3 from, LivingEntity e) {
        double h = e.getBbHeight();
        return free(mc, from, x(e), y(e) + h * 0.9, z(e)) || free(mc, from, x(e), y(e) + h * 0.4, z(e));
    }

    private static boolean free(Minecraft mc, Vec3 from, double x, double y, double z) {
        //#if MC<1.16
        ClipContext.Block shape = ClipContext.Block.COLLIDER;
        //#endif
        //#if MC>=1.16
        ClipContext.Block shape = ClipContext.Block.VISUAL;
        //#endif
        return mc.level.clip(new ClipContext(from, new Vec3(x, y, z), shape, ClipContext.Fluid.NONE, mc.player))
            .getType() == HitResult.Type.MISS;
    }

    private static double x(Entity e) {
        //#if MC<1.15
        return e.x;
        //#endif
        //#if MC>=1.15
        return e.getX();
        //#endif
    }

    private static double y(Entity e) {
        //#if MC<1.15
        return e.y;
        //#endif
        //#if MC>=1.15
        return e.getY();
        //#endif
    }

    private static double z(Entity e) {
        //#if MC<1.15
        return e.z;
        //#endif
        //#if MC>=1.15
        return e.getZ();
        //#endif
    }
}