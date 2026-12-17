package net.slimeclient.mixin;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.InteractionHand;
import net.slimeclient.module.ModuleManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Low Shield: the first-person shield shrinks about where it is held, and sits a little lower. */
@Mixin(FirstPersonHandsAndItemsRenderer.class)
public class ItemInHandRendererMixin {
    @Unique
    private boolean slime$lowShield;

    @Inject(method = "submitArmWithItem", at = @At("HEAD"))
    private void slime$lowShieldStart(PlayerRenderState player, FirstPersonHandsAndItemsRenderState hands, float tickDelta, float pitch, InteractionHand hand, float swing, ItemStack item,
                                      float equip, PoseStack m, SubmitNodeCollector vcp, int light, CallbackInfo ci) {
        slime$lowShield = ModuleManager.LOW_SHIELD.isEnabled() && item.is(Items.SHIELD);
        if (!slime$lowShield) return;
        // where vanilla holds an item in that hand – scaling about the eye would change nothing on screen
        float side = (hand == InteractionHand.MAIN_HAND) == (player.avatarRenderState.mainArm == HumanoidArm.RIGHT) ? 1 : -1;
        float s = ModuleManager.LOW_SHIELD.size.get().floatValue(), x = side * 0.56f, y = -0.52f, z = -0.72f;
        m.pushPose();
        m.translate(x, y - ModuleManager.LOW_SHIELD.lower.get().floatValue(), z);
        m.scale(s, s, s);
        m.translate(-x, -y, -z);
    }

    @Inject(method = "submitArmWithItem", at = @At("RETURN"))
    private void slime$lowShieldEnd(PlayerRenderState player, FirstPersonHandsAndItemsRenderState hands, float tickDelta, float pitch, InteractionHand hand, float swing, ItemStack item,
                                    float equip, PoseStack m, SubmitNodeCollector vcp, int light, CallbackInfo ci) {
        if (!slime$lowShield) return;
        slime$lowShield = false;
        m.popPose();
    }

    @Unique
    private boolean slime$viewModel;

    /** View Model: move, turn and resize each hand about where vanilla holds its item. */
    @Inject(method = "submitArmWithItem", at = @At("HEAD"))
    private void slime$viewModelStart(PlayerRenderState player, FirstPersonHandsAndItemsRenderState hands, float tickDelta, float pitch, InteractionHand hand, float swing, ItemStack item,
                                      float equip, PoseStack m, SubmitNodeCollector vcp, int light, CallbackInfo ci) {
        var vm = ModuleManager.VIEW_MODEL;
        slime$viewModel = vm.isEnabled();
        if (!slime$viewModel) return;
        boolean main = hand == InteractionHand.MAIN_HAND;
        float side = main == (player.avatarRenderState.mainArm == HumanoidArm.RIGHT) ? 1 : -1;
        float x = (main ? vm.mainX : vm.offX).get().floatValue(), y = (main ? vm.mainY : vm.offY).get().floatValue(), z = (main ? vm.mainZ : vm.offZ).get().floatValue();
        float rx = (main ? vm.mainRotX : vm.offRotX).get().floatValue(), ry = (main ? vm.mainRotY : vm.offRotY).get().floatValue(),
                rz = (main ? vm.mainRotZ : vm.offRotZ).get().floatValue(), s = (main ? vm.mainScale : vm.offScale).get().floatValue();
        float px = side * 0.56f, py = -0.52f, pz = -0.72f;
        m.pushPose();
        m.translate(px + side * x, py + y, pz + z);
        m.rotate(com.mojang.math.Axis.YP.rotationDegrees(side * ry));
        m.rotate(com.mojang.math.Axis.XP.rotationDegrees(rx));
        m.rotate(com.mojang.math.Axis.ZP.rotationDegrees(side * rz));
        m.scale(s, s, s);
        m.translate(-px, -py, -pz);
    }

    @Inject(method = "submitArmWithItem", at = @At("RETURN"))
    private void slime$viewModelEnd(PlayerRenderState player, FirstPersonHandsAndItemsRenderState hands, float tickDelta, float pitch, InteractionHand hand, float swing, ItemStack item,
                                    float equip, PoseStack m, SubmitNodeCollector vcp, int light, CallbackInfo ci) {
        if (!slime$viewModel) return;
        slime$viewModel = false;
        m.popPose();
    }
}