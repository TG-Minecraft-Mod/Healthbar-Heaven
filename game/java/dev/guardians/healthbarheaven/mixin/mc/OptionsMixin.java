package dev.guardians.healthbarheaven.mixin.mc;

import dev.guardians.healthbarheaven.mc.Game;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Options;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Adds the settings key before Minecraft reads the saved keys. */
@Mixin(Options.class)
abstract class OptionsMixin {
    @Mutable
    @Final
    @Shadow
    public KeyMapping[] keyMappings;

    @Inject(method = "load()V", at = @At("HEAD"))
    private void hbh$addKey(CallbackInfo ci) {
        keyMappings = Game.withKey(keyMappings);
    }
}