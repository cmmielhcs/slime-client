package net.slimeclient.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.module.impl.ItemPhysicsRenderer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemEntityRenderer.class)
public class ItemEntityRendererMixin {
    @Shadow @Final private ItemRenderer itemRenderer;
    @Shadow @Final private RandomSource random;

    @Inject(method = "render(Lnet/minecraft/world/entity/item/ItemEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"), cancellable = true)
    private void slime$itemPhysics(ItemEntity entity, float yaw, float tickDelta, PoseStack matrices,
                                   MultiBufferSource vcp, int light, CallbackInfo ci) {
        if (!ModuleManager.ITEM_PHYSICS.isEnabled()) return;
        ItemPhysicsRenderer.render(entity, tickDelta, matrices, vcp, light, itemRenderer, random);
        ci.cancel();
    }
}