package net.slimeclient.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.slimeclient.module.impl.HitColorModule;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hit Color "Armor Too": while a hit player's armor is drawn, EquipmentArmorMixin gives it the flash. */
@Mixin(HumanoidArmorLayer.class)
public class HitArmorMixin {
    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/renderer/entity/state/HumanoidRenderState;FF)V", at = @At("HEAD"))
    private void slime$hitArmor(PoseStack m, MultiBufferSource buffers, int light, HumanoidRenderState state, float yaw, float pitch, CallbackInfo ci) {
        HitColorModule.armorOverlay = HitColorModule.armorOverlay(state);
    }

    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/renderer/entity/state/HumanoidRenderState;FF)V", at = @At("RETURN"))
    private void slime$hitArmorEnd(PoseStack m, MultiBufferSource buffers, int light, HumanoidRenderState state, float yaw, float pitch, CallbackInfo ci) {
        HitColorModule.armorOverlay = -1;
    }
}
