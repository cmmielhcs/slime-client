package net.slimeclient.mixin;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.resource.CrossFrameResourcePool;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.Identifier;
import net.slimeclient.module.ModuleManager;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public class GameRendererMixin {
    @Shadow @Final private Minecraft minecraft;
    @Shadow @Final private CrossFrameResourcePool resourcePool;
    @Shadow @Final private RenderTarget mainRenderTarget;

    @Inject(method = "bobHurt", at = @At("HEAD"), cancellable = true)
    private void slime$noHurtCam(net.minecraft.client.renderer.state.level.CameraRenderState camera, PoseStack matrices, CallbackInfo ci) {
        if (ModuleManager.NO_HURT_CAM.isEnabled()) ci.cancel();
    }

    /** Saturation and Motion Blur: our post effects run over the world, right before vanilla's own (spectator views). */
    @Inject(method = "render", at = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/GameRenderer;postEffectId:Lnet/minecraft/resources/Identifier;",
            opcode = Opcodes.GETFIELD, ordinal = 0))
    private void slime$postEffects(DeltaTracker delta, boolean renderLevel, CallbackInfo ci) {
        if (minecraft.level == null) return;
        if (ModuleManager.SATURATION.isEnabled()) slime$run(ModuleManager.SATURATION.effect());
        if (ModuleManager.MOTION_BLUR.isEnabled()) slime$run(ModuleManager.MOTION_BLUR.effect());
    }

    private void slime$run(Identifier id) {
        PostChain chain = minecraft.getShaderManager().getPostChain(id, LevelTargetBundle.MAIN_TARGETS);
        if (chain != null) chain.process(mainRenderTarget, resourcePool);
    }
}