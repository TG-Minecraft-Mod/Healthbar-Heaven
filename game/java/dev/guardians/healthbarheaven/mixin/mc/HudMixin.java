package dev.guardians.healthbarheaven.mixin.mc;

import dev.guardians.healthbarheaven.mc.Game;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//#if MC<26.2
import net.minecraft.client.gui.Gui;
//#endif
//#if MC>=26.2
import net.minecraft.client.gui.Hud;
//#endif
//#if MC>=1.16 && MC<1.20
import com.mojang.blaze3d.vertex.PoseStack;
//#endif
//#if MC>=1.20 && MC<26.1
import net.minecraft.client.gui.GuiGraphics;
//#endif
//#if MC>=26.1
import net.minecraft.client.gui.GuiGraphicsExtractor;
//#endif
//#if MC>=1.21 && MC<26.4
import net.minecraft.client.DeltaTracker;
//#endif

/** Draws the health bars first, so the hotbar and chat stay on top. */
//#if MC<26.2
@Mixin(Gui.class)
//#endif
//#if MC>=26.2
@Mixin(Hud.class)
//#endif
abstract class HudMixin {
    //#if MC<1.16
    @Inject(method = "render", at = @At("HEAD"))
    private void hbh$draw(float partial, CallbackInfo ci) {
        Game.hud(partial);
    }
    //#endif
    //#if MC>=1.16 && MC<1.20
    @Inject(method = "render", at = @At("HEAD"))
    private void hbh$draw(PoseStack pose, float partial, CallbackInfo ci) {
        Game.hud(pose, partial);
    }
    //#endif
    //#if MC>=1.20 && MC<1.21
    @Inject(method = "render", at = @At("HEAD"))
    private void hbh$draw(GuiGraphics g, float partial, CallbackInfo ci) {
        Game.hud(g, partial);
    }
    //#endif
    //#if MC>=1.21 && MC<26.1
    @Inject(method = "render", at = @At("HEAD"))
    private void hbh$draw(GuiGraphics g, DeltaTracker time, CallbackInfo ci) {
        Game.hud(g, time.getGameTimeDeltaPartialTick(true));
    }
    //#endif
    //#if MC>=26.1 && MC<26.4
    @Inject(method = "extractRenderState", at = @At("HEAD"))
    private void hbh$draw(GuiGraphicsExtractor g, DeltaTracker time, CallbackInfo ci) {
        Game.hud(g, time.getGameTimeDeltaPartialTick(true));
    }
    //#endif
    //#if MC>=26.4
    @Inject(method = "extractRenderState", at = @At("HEAD"))
    private void hbh$draw(GuiGraphicsExtractor g, CallbackInfo ci) {
        Game.hud(g, g.deltaTracker().getGameTimeDeltaPartialTick(true));
    }
    //#endif
}