package dev.guardians.healthbarheaven.mixin.mc;

import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;
//#if MC>=1.15
import com.mojang.blaze3d.vertex.PoseStack;
//#endif
//#if MC>=26.1
import net.minecraft.client.renderer.state.GameRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
//#endif

/** Opens the camera values that the world was drawn with. */
@Mixin(GameRenderer.class)
public interface GameRendererMixin {
    //#if MC<1.21.2
    @Invoker("getFov")
    double hbh$fov(Camera camera, float partial, boolean useSetting);
    //#endif
    //#if MC>=1.21.2 && MC<26.1
    @Invoker("getFov")
    float hbh$fov(Camera camera, float partial, boolean useSetting);
    //#endif
    //#if MC<1.15
    @Invoker("bobHurt")
    void hbh$bobHurt(float partial);

    @Invoker("bobView")
    void hbh$bobView(float partial);
    //#endif
    //#if MC>=1.15 && MC<26.1
    @Invoker("bobHurt")
    void hbh$bobHurt(PoseStack pose, float partial);

    @Invoker("bobView")
    void hbh$bobView(PoseStack pose, float partial);
    //#endif
    //#if MC>=26.1
    @Accessor("gameRenderState")
    GameRenderState hbh$state();

    @Invoker("bobHurt")
    void hbh$bobHurt(CameraRenderState camera, PoseStack pose);

    @Invoker("bobView")
    void hbh$bobView(CameraRenderState camera, PoseStack pose);
    //#endif
}