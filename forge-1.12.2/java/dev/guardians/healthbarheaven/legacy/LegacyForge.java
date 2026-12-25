package dev.guardians.healthbarheaven.legacy;

import dev.guardians.healthbarheaven.core.HealthbarHeaven;
import dev.guardians.healthbarheaven.v1122.Game;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/** Start for Forge on Minecraft 1.12.2. Only runs on the player's own computer. */
@Mod(modid = HealthbarHeaven.ID, name = "Healthbar Heaven", version = "@VERSION@", clientSideOnly = true,
    acceptedMinecraftVersions = "[1.12.2]", acceptableRemoteVersions = "*",
    guiFactory = "dev.guardians.healthbarheaven.legacy.GuiFactory")
public final class LegacyForge {
    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        HealthbarHeaven.bridge();
        ClientRegistry.registerKeyBinding(Game.KEY);
        MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END) Game.tick();
    }

    @SubscribeEvent
    public void world(RenderWorldLastEvent event) {
        Game.worldDrawn(event.getPartialTicks());
    }

    @SubscribeEvent
    public void hud(RenderGameOverlayEvent.Pre event) {
        if (event.getType() == RenderGameOverlayEvent.ElementType.ALL) Game.hud(event.getPartialTicks());
    }
}