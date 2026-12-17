package net.slimeclient.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.slimeclient.compat.ItemStateData;
import net.slimeclient.compat.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.module.impl.ItemPhysicsRenderer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemEntityRenderer.class)
public class ItemEntityRendererMixin {
    @Shadow @Final private RandomSource random;
    /** Set while the highlighted item is drawn again through vanilla's own submit. */
    @Unique
    private static boolean slime$inner;

    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/item/ItemEntity;Lnet/minecraft/client/renderer/entity/state/ItemEntityRenderState;F)V",
            at = @At("TAIL"))
    private void slime$extract(ItemEntity entity, ItemEntityRenderState st, float tickDelta, CallbackInfo ci) {
        ((ItemStateData) st).slime$set(entity.onGround(), entity.getId(), ModuleManager.ITEM_HIGHLIGHT.matches(entity.getItem()));
    }

    @Inject(method = "render(Lnet/minecraft/client/renderer/entity/state/ItemEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"), cancellable = true)
    private void slime$itemPhysics(ItemEntityRenderState st, PoseStack matrices, net.minecraft.client.renderer.MultiBufferSource c, int light, CallbackInfo ci) {
        if (slime$inner) return;
        float s = ((ItemStateData) st).slime$highlight() ? ModuleManager.ITEM_HIGHLIGHT.scale.get().floatValue() : 1;
        boolean physics = ModuleManager.ITEM_PHYSICS.isEnabled() && !st.item.isEmpty();
        if (!physics && s == 1) return;
        matrices.pushPose();
        if (s != 1) matrices.scale(s, s, s);
        if (physics) {
            ItemPhysicsRenderer.submit(st, matrices, new SubmitNodeCollector(c), light, random);
        } else {
            slime$inner = true;
            try {
                ((ItemEntityRenderer) (Object) this).render(st, matrices, c, light);
            } finally {
                slime$inner = false;
            }
        }
        matrices.popPose();
        ci.cancel();
    }
}