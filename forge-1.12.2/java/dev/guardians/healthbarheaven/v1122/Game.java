package dev.guardians.healthbarheaven.v1122;

import dev.guardians.healthbarheaven.core.Bridge;
import dev.guardians.healthbarheaven.core.Config;
import dev.guardians.healthbarheaven.core.Group;
import dev.guardians.healthbarheaven.core.HealthbarHeaven;
import dev.guardians.healthbarheaven.core.IntFlags;
import dev.guardians.healthbarheaven.core.Look;
import dev.guardians.healthbarheaven.core.Projection;
import dev.guardians.healthbarheaven.core.Style;
import dev.guardians.healthbarheaven.core.Target;
import java.io.File;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.ActiveRenderInfo;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityArmorStand;
import net.minecraft.entity.monster.EntityEnderman;
import net.minecraft.entity.monster.EntityPigZombie;
import net.minecraft.entity.monster.IMob;
import net.minecraft.entity.passive.EntityWolf;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.input.Keyboard;

/** Reads the world and draws the health bars in Minecraft 1.12.2. */
public final class Game implements Bridge {
    private static final int SIGHT_TICKS = 3;
    private static final int PROJECTION_MATRIX = 2983, MODELVIEW_MATRIX = 2982;
    private static final int FLAG_BOSS = 1, FLAG_NEUTRAL = 2;

    public static final KeyBinding KEY = new KeyBinding(HealthbarHeaven.KEY_NAME, Keyboard.KEY_SEMICOLON, "key.categories.misc");
    private static final Projection VIEW = new Projection();
    private static final float[] PROJ_BUF = new float[16];
    private static final float[] VIEW_BUF = new float[16];
    private static final Map<Class<?>, Integer> TYPE_FLAGS = new IdentityHashMap<Class<?>, Integer>();
    private static final List<Target> TARGETS = new ArrayList<Target>();
    private static final List<Target> TARGET_POOL = new ArrayList<Target>();
    private static IntFlags sight = new IntFlags();
    private static IntFlags nextSight = new IntFlags();
    private static final FloatBuffer BUFFER = ByteBuffer.allocateDirect(64).order(ByteOrder.nativeOrder()).asFloatBuffer();
    private static Vec3d eye = Vec3d.ZERO;
    private static boolean ready;
    private static Object lastWorld;
    private static int ticks;
    private static boolean broken;

    @Override
    public File gameDir() {
        return Minecraft.getMinecraft().gameDir;
    }

    @Override
    public Object settings(Object parent) {
        return new MenuScreen((GuiScreen) parent);
    }

    static void click() {
        Minecraft.getMinecraft().getSoundHandler().playSound(PositionedSoundRecord.getMasterRecord(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    public static void tick() {
        Minecraft mc = Minecraft.getMinecraft();
        ticks++;
        boolean pressed = false;
        while (KEY.isPressed()) pressed = true;
        if (pressed && mc.currentScreen == null) mc.displayGuiScreen(new MenuScreen(null));
        if (mc.world != lastWorld) {
            lastWorld = mc.world;
            ready = false;
            sight.clear();
            nextSight.clear();
            TARGETS.clear();
            TARGET_POOL.clear();
            HealthbarHeaven.OVERLAY.clear();
        }
        if (!ready || mc.world == null || mc.player == null || !HealthbarHeaven.config().enabled) return;
        updateSight(mc);
    }

    /** Called when the world has just been drawn, so its own matrices are still set, with all walking and hurt movement. */
    public static void worldDrawn(float partial) {
        Minecraft mc = Minecraft.getMinecraft();
        Entity camera = mc.getRenderViewEntity();
        if (camera == null) return;
        ScaledResolution size = new ScaledResolution(mc);
        VIEW.camX = camera.lastTickPosX + (camera.posX - camera.lastTickPosX) * partial;
        VIEW.camY = camera.lastTickPosY + (camera.posY - camera.lastTickPosY) * partial;
        VIEW.camZ = camera.lastTickPosZ + (camera.posZ - camera.lastTickPosZ) * partial;
        VIEW.set(matrix(PROJECTION_MATRIX, PROJ_BUF), null, matrix(MODELVIEW_MATRIX, VIEW_BUF),
            (float) size.getScaledWidth_double(), (float) size.getScaledHeight_double());
        eye = ActiveRenderInfo.projectViewFromEntity(camera, partial);
        ready = true;
    }

    private static float[] matrix(int which, float[] m) {
        BUFFER.clear();
        GlStateManager.getFloat(which, BUFFER);
        BUFFER.rewind();
        BUFFER.get(m);
        return m;
    }

    public static void hud(float partial) {
        if (broken || !ready) return;
        Minecraft mc = Minecraft.getMinecraft();
        Config cfg = HealthbarHeaven.config();
        if (!cfg.enabled || mc.world == null || mc.player == null || mc.gameSettings.hideGUI) return;
        // The settings show their own preview; bars behind it would only distract.
        if (mc.currentScreen instanceof MenuScreen) return;
        try {
            List<Target> targets = targets(mc, cfg, partial);
            if (targets.isEmpty() && !HealthbarHeaven.OVERLAY.hasMemories()) return;
            GuiCanvas c = new GuiCanvas(mc.fontRenderer);
            c.behind();
            try {
                HealthbarHeaven.OVERLAY.render(c, cfg, targets, VIEW, System.nanoTime());
            } finally {
                c.done();
            }
        } catch (RuntimeException e) {
            // A health bar is never worth a crash.
            broken = true;
            System.err.println("[Healthbar Heaven] Stopped drawing after an error:");
            e.printStackTrace();
        }
    }

    private static List<Target> targets(Minecraft mc, Config cfg, float partial) {
        TARGETS.clear();
        int pooled = 0;
        boolean checkLooking = cfg.when == Config.When.LOOKING;
        double nearest = Double.MAX_VALUE;
        Target lookingTarget = null;
        Vec3d to = null;
        if (checkLooking) {
            Vec3d dir = mc.player.getLook(partial);
            to = eye.add(dir.x * cfg.distance, dir.y * cfg.distance, dir.z * cfg.distance);
        }
        double maxDist2 = (double) cfg.distance * cfg.distance;
        for (Entity e : mc.world.loadedEntityList) {
            if (!wanted(mc, cfg, e, maxDist2)) continue;
            EntityLivingBase l = (EntityLivingBase) e;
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
            t.id = e.getEntityId();
            t.group = g;
            t.name = (look.showName || look.style == Style.FRAME) ? e.getName() : "";
            t.health = l.getHealth();
            t.max = l.getMaxHealth();
            t.absorb = l.getAbsorptionAmount();
            t.x = e.lastTickPosX + (e.posX - e.lastTickPosX) * partial;
            t.y = e.lastTickPosY + (e.posY - e.lastTickPosY) * partial + e.height;
            t.z = e.lastTickPosZ + (e.posZ - e.lastTickPosZ) * partial;
            t.hurt = l.hurtTime > 0;
            t.hasNameTag = e instanceof EntityPlayer ? e != mc.player
                : e.hasCustomName() && (e.getAlwaysRenderNameTag() || e == mc.pointedEntity);
            t.looking = false;
            boolean seen;
            if (cfg.when == Config.When.HURT && t.health >= t.max - 0.01f) {
                seen = false;
            } else {
                byte cachedSight = sight.get(t.id);
                if (cachedSight == IntFlags.ABSENT) {
                    seen = sees(mc, l);
                    sight.put(t.id, seen);
                } else {
                    seen = cachedSight == IntFlags.TRUE;
                }
            }
            t.inSight = seen;
            if (checkLooking && seen && e.getEntityBoundingBox().grow(0.2).calculateIntercept(eye, to) != null) {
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
        double dx = e.posX - eye.x, dy = e.posY - eye.y, dz = e.posZ - eye.z;
        return dx * dx + dy * dy + dz * dz;
    }

    private static int typeFlags(Entity e) {
        Class<?> cls = e.getClass();
        Integer cached = TYPE_FLAGS.get(cls);
        if (cached != null) return cached;
        ResourceLocation key = EntityList.getKey(e);
        String id = key == null ? "" : key.getPath();
        int flags = 0;
        if (id.equals("ender_dragon") || id.equals("wither")) flags |= FLAG_BOSS;
        if (Group.isNeutralId(id)) flags |= FLAG_NEUTRAL;
        TYPE_FLAGS.put(cls, flags);
        return flags;
    }

    private static boolean wanted(Minecraft mc, Config cfg, Entity e, double maxDist2) {
        if (!(e instanceof EntityLivingBase) || e instanceof EntityArmorStand || !e.isEntityAlive()) return false;
        if (distance2(e) > maxDist2) return false;
        if (e instanceof EntityPlayer && ((EntityPlayer) e).isSpectator()) return false;
        EntityLivingBase l = (EntityLivingBase) e;
        if (l.getMaxHealth() <= 0 || l.getHealth() <= 0) return false;
        if (e == mc.player || e == mc.getRenderViewEntity()) {
            if (!cfg.showSelf || mc.gameSettings.thirdPersonView == 0) return false;
        } else if (e == mc.player.getRidingEntity() || e.isInvisibleToPlayer(mc.player) || e.isInvisible()) {
            return false;
        }
        if (!cfg.showBosses && (typeFlags(e) & FLAG_BOSS) != 0) return false;
        return true;
    }

    private static Group group(EntityLivingBase e, Config cfg) {
        if (e instanceof EntityPlayer) return Group.PLAYER;
        if (cfg.angryIsHostile && angry(e)) return Group.HOSTILE;
        if ((typeFlags(e) & FLAG_NEUTRAL) != 0) return Group.NEUTRAL;
        return e instanceof IMob ? Group.HOSTILE : Group.PASSIVE;
    }

    private static boolean angry(EntityLivingBase e) {
        if (e instanceof EntityWolf) return ((EntityWolf) e).isAngry();
        if (e instanceof EntityPigZombie) return ((EntityPigZombie) e).isAngry();
        return e instanceof EntityEnderman && ((EntityEnderman) e).isScreaming();
    }

    /** Checks a third of the mobs every tick, which is plenty and keeps crowds cheap. */
    private static void updateSight(Minecraft mc) {
        Config cfg = HealthbarHeaven.config();
        double maxDist2 = (double) cfg.distance * cfg.distance;
        boolean hurtOnly = cfg.when == Config.When.HURT;
        nextSight.clear();
        for (Entity e : mc.world.loadedEntityList) {
            if (!wanted(mc, cfg, e, maxDist2)) continue;
            EntityLivingBase l = (EntityLivingBase) e;
            if (hurtOnly && l.getHealth() >= l.getMaxHealth() - 0.01f) continue;
            if (!cfg.look(group(l, cfg)).shown) continue;
            int id = e.getEntityId();
            byte old = sight.get(id);
            boolean due = (id + ticks) % SIGHT_TICKS == 0;
            nextSight.put(id, old == IntFlags.ABSENT || due ? sees(mc, e) : old == IntFlags.TRUE);
        }
        IntFlags swap = sight;
        sight = nextSight;
        nextSight = swap;
    }

    private static boolean sees(Minecraft mc, Entity e) {
        return free(mc, e, 0.9) || free(mc, e, 0.4);
    }

    private static boolean free(Minecraft mc, Entity e, double part) {
        return mc.world.rayTraceBlocks(eye, new Vec3d(e.posX, e.posY + e.height * part, e.posZ), false, true, false) == null;
    }
}