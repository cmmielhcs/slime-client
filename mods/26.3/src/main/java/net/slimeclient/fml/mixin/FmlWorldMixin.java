package net.slimeclient.fml.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.slimeclient.platform.Hooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Forge / NeoForge: right before the world's entities are submitted (Fabric: WorldRenderEvents.BEFORE_ENTITIES). */
@Mixin(LevelRenderer.class)
public class FmlWorldMixin {
    @Inject(method = "submitEntities", at = @At("HEAD"))
    private void slime$beforeEntities(PoseStack matrices, LevelRenderState state, SubmitNodeCollector queue, CallbackInfo ci) {
        Hooks.beforeEntities(matrices, queue);
    }
}
