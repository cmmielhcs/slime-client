package net.slimeclient.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.slimeclient.module.ModuleManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ScreenEffectRenderer.class)
public class InGameOverlayRendererMixin {
    @Inject(method = "renderFire", at = @At("HEAD"))
    private static void slime$lowFirePush(PoseStack matrices, MultiBufferSource vcp, TextureAtlasSprite sprite, CallbackInfo ci) {
        matrices.pushPose();
        if (ModuleManager.LOW_FIRE.isEnabled()) matrices.translate(0, -ModuleManager.LOW_FIRE.height.get(), 0);
    }

    @Inject(method = "renderFire", at = @At("RETURN"))
    private static void slime$lowFirePop(PoseStack matrices, MultiBufferSource vcp, TextureAtlasSprite sprite, CallbackInfo ci) {
        matrices.popPose();
    }

    /** 2.38: how see-through the fire on your screen is (Low Fire → Opacity; Minecraft draws it at 90 %). */
    @org.spongepowered.asm.mixin.injection.ModifyConstant(method = "renderFire", constant = @org.spongepowered.asm.mixin.injection.Constant(floatValue = 0.9F))
    private static float slime$fireAlpha(float vanilla) {
        if (!ModuleManager.LOW_FIRE.isEnabled()) return vanilla;
        return Math.max(0.04f, Math.min(1f, (float) ModuleManager.LOW_FIRE.opacity.get().doubleValue()));
    }
}
