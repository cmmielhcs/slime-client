package net.slimeclient.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.entity.state.PlayerRenderState;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.slimeclient.module.ModuleManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Hide Armor: skips the chosen armor pieces on yourself (or on every player). In 1.21.6 – 1.21.8 the piece is drawn
 * without its render state, so the layer remembers whose armor it is drawing.
 */
@Mixin(HumanoidArmorLayer.class)
public class ArmorFeatureRendererMixin {
    @Unique
    private HumanoidRenderState slime$state;

    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/renderer/entity/state/HumanoidRenderState;FF)V",
            at = @At("HEAD"))
    private void slime$remember(PoseStack matrices, MultiBufferSource buffers, int light, HumanoidRenderState state, float yRot, float xRot, CallbackInfo ci) {
        slime$state = state;
    }

    @Inject(method = "renderArmorPiece", at = @At("HEAD"), cancellable = true)
    // only the slot is read: Forge adds a parameter to this method, so the others are left out
    private void slime$hideArmor(CallbackInfo ci, @com.llamalad7.mixinextras.sugar.Local(argsOnly = true) EquipmentSlot slot) {
        if (!(slime$state instanceof PlayerRenderState avatar) || !ModuleManager.HIDE_ARMOR.isEnabled()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.level.getEntity(avatar.id) instanceof Player p && ModuleManager.HIDE_ARMOR.hides(p, slot)) ci.cancel();
    }
}
