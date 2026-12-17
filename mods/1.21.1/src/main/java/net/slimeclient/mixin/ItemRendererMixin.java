package net.slimeclient.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.slimeclient.cosmetic.Cosmetics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Remembers who is holding the item so shield cosmetics only apply to your own shield. */
@Mixin(ItemRenderer.class)
public class ItemRendererMixin {
    private static final String RENDER_HELD = "renderStatic(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/level/Level;III)V";

    @Inject(method = RENDER_HELD, at = @At("HEAD"))
    private void slime$holderStart(LivingEntity entity, ItemStack stack, ItemDisplayContext mode, boolean leftHanded,
                                   PoseStack matrices, MultiBufferSource vcp, Level world, int light, int overlay, int seed, CallbackInfo ci) {
        Cosmetics.renderingHolder = entity;
    }

    @Inject(method = RENDER_HELD, at = @At("RETURN"))
    private void slime$holderEnd(LivingEntity entity, ItemStack stack, ItemDisplayContext mode, boolean leftHanded,
                                 PoseStack matrices, MultiBufferSource vcp, Level world, int light, int overlay, int seed, CallbackInfo ci) {
        Cosmetics.renderingHolder = null;
    }
}