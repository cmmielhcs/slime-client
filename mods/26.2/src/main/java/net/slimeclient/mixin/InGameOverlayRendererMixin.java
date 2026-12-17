package net.slimeclient.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.slimeclient.module.ModuleManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ScreenEffectRenderer.class)
public class InGameOverlayRendererMixin {
    @Inject(method = "submitFire", at = @At("HEAD"))
    private static void slime$lowFirePush(PoseStack matrices, SubmitNodeCollector vcp, TextureAtlasSprite sprite, CallbackInfo ci) {
        matrices.pushPose();
        if (ModuleManager.LOW_FIRE.isEnabled()) matrices.translate(0, -ModuleManager.LOW_FIRE.height.get(), 0);
    }

    @Inject(method = "submitFire", at = @At("RETURN"))
    private static void slime$lowFirePop(PoseStack matrices, SubmitNodeCollector vcp, TextureAtlasSprite sprite, CallbackInfo ci) {
        matrices.popPose();
    }

    /** 2.38: how see-through the fire on your screen is (Low Fire → Opacity; Minecraft draws it at 90 %). */
    @ModifyArg(method = "buildFireQuad", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/ScreenEffectRenderer;buildSpriteQuad(Lcom/mojang/blaze3d/vertex/VertexConsumer;Lorg/joml/Matrix4f;Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;FFFFFI)V"),
            index = 8)
    private static int slime$fireAlpha(int color) {
        if (!ModuleManager.LOW_FIRE.isEnabled()) return color;
        int a = Math.round((float) ModuleManager.LOW_FIRE.opacity.get().doubleValue() * 255);
        return (Math.max(10, Math.min(255, a)) << 24) | (color & 0xFFFFFF);
    }
}
