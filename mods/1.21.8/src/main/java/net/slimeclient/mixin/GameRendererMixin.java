package net.slimeclient.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import net.slimeclient.module.ModuleManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
public class GameRendererMixin {
    @org.spongepowered.asm.mixin.Shadow @org.spongepowered.asm.mixin.Final private net.minecraft.client.Minecraft minecraft;
    @org.spongepowered.asm.mixin.Shadow @org.spongepowered.asm.mixin.Final private com.mojang.blaze3d.resource.CrossFrameResourcePool resourcePool;

    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
    private void slime$zoom(Camera camera, float tickDelta, boolean changingFov, CallbackInfoReturnable<Float> cir) {
        if (changingFov) {
            // photo mode (2.25): its own field of view
            if (net.slimeclient.photo.PhotoMode.active) cir.setReturnValue(net.slimeclient.photo.PhotoMode.fov);
            else cir.setReturnValue((float) ModuleManager.ZOOM.applyFov(cir.getReturnValue()));
            net.slimeclient.render.SlimeSky.fov = cir.getReturnValue();
        }
    }

    @Inject(method = "bobHurt", at = @At("HEAD"), cancellable = true)
    private void slime$noHurtCam(PoseStack matrices, float tickDelta, CallbackInfo ci) {
        if (ModuleManager.NO_HURT_CAM.isEnabled()) ci.cancel();
    }

    /** Saturation and Motion Blur: our post effects run over the world, right before vanilla's own (spectator views). */
    @Inject(method = "render", at = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/GameRenderer;postEffectId:Lnet/minecraft/resources/ResourceLocation;",
            opcode = org.objectweb.asm.Opcodes.GETFIELD, ordinal = 0))
    private void slime$postEffects(net.minecraft.client.DeltaTracker delta, boolean renderLevel, CallbackInfo ci) {
        if (minecraft.level == null) return;
        if (ModuleManager.SATURATION.isEnabled()) slime$run(ModuleManager.SATURATION.effect());
        if (ModuleManager.MOTION_BLUR.isEnabled()) slime$run(ModuleManager.MOTION_BLUR.effect());
    }

    private void slime$run(net.minecraft.resources.ResourceLocation id) {
        net.minecraft.client.renderer.PostChain chain = minecraft.getShaderManager().getPostChain(id, net.minecraft.client.renderer.LevelTargetBundle.MAIN_TARGETS);
        if (chain != null) chain.process(minecraft.getMainRenderTarget(), resourcePool);
    }

    /** Aspect Ratio: the world's projection uses the chosen ratio, stretched to the window. */
    @org.spongepowered.asm.mixin.injection.ModifyArg(method = "getProjectionMatrix", at = @At(value = "INVOKE", target = "Lorg/joml/Matrix4f;perspective(FFFF)Lorg/joml/Matrix4f;"), index = 1)
    private float slime$aspect(float aspect) {
        return ModuleManager.ASPECT_RATIO.isEnabled() ? ModuleManager.ASPECT_RATIO.ratio() : aspect;
    }
}