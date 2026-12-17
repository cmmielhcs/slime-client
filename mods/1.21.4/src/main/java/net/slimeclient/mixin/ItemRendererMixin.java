package net.slimeclient.mixin;

import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.slimeclient.cosmetic.Cosmetics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Remembers who is holding the item so shield cosmetics only apply to your own shield. */
@Mixin(ItemModelResolver.class)
public class ItemRendererMixin {
    @Inject(method = "updateForLiving", at = @At("HEAD"))
    private void slime$holderStart(ItemStackRenderState state, ItemStack stack, ItemDisplayContext mode, boolean leftHand, LivingEntity entity, CallbackInfo ci) {
        Cosmetics.renderingHolder = entity;
    }

    @Inject(method = "updateForLiving", at = @At("RETURN"))
    private void slime$holderEnd(ItemStackRenderState state, ItemStack stack, ItemDisplayContext mode, boolean leftHand, LivingEntity entity, CallbackInfo ci) {
        Cosmetics.renderingHolder = null;
    }
}
