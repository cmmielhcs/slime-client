package net.slimeclient.fml.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.Entity;
import net.slimeclient.platform.Hooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** Forge / NeoForge: right before the world's entities are drawn (Fabric: WorldRenderEvents.BEFORE_ENTITIES). */
@Mixin(LevelRenderer.class)
public class FmlWorldMixin {
    @Inject(method = "renderEntities", at = @At("HEAD"))
    private void slime$beforeEntities(PoseStack matrices, MultiBufferSource.BufferSource buffers, Camera camera, DeltaTracker delta, List<Entity> entities, CallbackInfo ci) {
        Hooks.beforeEntities(matrices, buffers);
    }
}