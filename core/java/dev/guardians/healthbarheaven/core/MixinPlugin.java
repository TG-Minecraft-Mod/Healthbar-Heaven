package dev.guardians.healthbarheaven.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Turns on only the mixins that were built for the running Minecraft version. */
public final class MixinPlugin implements IMixinConfigPlugin {
    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String target, String mixin) {
        return true;
    }

    @Override
    public void acceptTargets(Set<String> mine, Set<String> others) {
    }

    @Override
    public List<String> getMixins() {
        if (MixinEnvironment.getCurrentEnvironment().getSide() == MixinEnvironment.Side.SERVER) return Collections.emptyList();
        String part = HealthbarHeaven.part();
        List<String> list = new ArrayList<String>();
        for (String name : new String[]{"HudMixin", "LoaderHudMixin", "MinecraftMixin", "OptionsMixin", "GameRendererMixin"}) {
            String path = "/dev/guardians/healthbarheaven/mixin/" + part + "/" + name + ".class";
            if (MixinPlugin.class.getResource(path) != null) list.add(part + "." + name);
        }
        return list;
    }

    @Override
    public void preApply(String target, ClassNode node, String mixin, IMixinInfo info) {
    }

    @Override
    public void postApply(String target, ClassNode node, String mixin, IMixinInfo info) {
    }
}