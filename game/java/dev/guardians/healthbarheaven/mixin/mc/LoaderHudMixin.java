//#if MC>=1.16 && MC<1.21
package dev.guardians.healthbarheaven.mixin.mc;

import dev.guardians.healthbarheaven.mc.Game;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//#if MC<1.20
import com.mojang.blaze3d.vertex.PoseStack;
//#endif
//#if MC>=1.20
import net.minecraft.client.gui.GuiGraphics;
//#endif

/** Forge and early NeoForge draw their own HUD instead of calling Minecraft's. Left out of the Fabric jar. */
@Pseudo
@Mixin(targets = {"net.minecraftforge.client.gui.ForgeIngameGui", "net.minecraftforge.client.gui.overlay.ForgeGui",
    "net.neoforged.neoforge.client.gui.overlay.ExtendedGui"}, remap = false)
abstract class LoaderHudMixin {
    //#if MC<1.20
    @Inject(method = {"render", "func_238445_a_", "m_93030_", "m_280421_"}, at = @At("HEAD"), remap = false, require = 0)
    private void hbh$draw(PoseStack pose, float partial, CallbackInfo ci) {
        Game.hud(pose, partial);
    }
    //#endif
    //#if MC>=1.20
    @Inject(method = {"render", "m_280421_"}, at = @At("HEAD"), remap = false, require = 0)
    private void hbh$draw(GuiGraphics g, float partial, CallbackInfo ci) {
        Game.hud(g, partial);
    }
    //#endif
}
//#endif