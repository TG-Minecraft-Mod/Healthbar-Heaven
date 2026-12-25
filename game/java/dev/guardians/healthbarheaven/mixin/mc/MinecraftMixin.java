package dev.guardians.healthbarheaven.mixin.mc;

import dev.guardians.healthbarheaven.mc.Game;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class MinecraftMixin {
    @Inject(method = "tick", at = @At("TAIL"))
    private void hbh$tick(CallbackInfo ci) {
        Game.tick();
    }
}