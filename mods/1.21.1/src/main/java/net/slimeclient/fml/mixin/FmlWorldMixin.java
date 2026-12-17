package net.slimeclient.fml.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.slimeclient.platform.Hooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Forge / NeoForge 1.21.1: right after the world's entities are drawn (Fabric: WorldRenderEvents.AFTER_ENTITIES). */
@Mixin(LevelRenderer.class)
public class FmlWorldMixin {
    @Inject(method = "renderLevel", at = @At(value = "CONSTANT", args = "stringValue=blockentities", ordinal = 0))
    private void slime$afterEntities(CallbackInfo ci, @Local PoseStack matrices) {
        Hooks.beforeEntities(matrices, Minecraft.getInstance().renderBuffers().bufferSource());
    }
}
