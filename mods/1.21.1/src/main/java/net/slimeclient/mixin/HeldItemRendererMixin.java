package net.slimeclient.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.slimeclient.module.ModuleManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Low Shield: the first-person shield shrinks about where it is held, and sits a little lower. */
@Mixin(ItemInHandRenderer.class)
public class HeldItemRendererMixin {
    @Unique
    private boolean slime$lowShield;

    @Inject(method = "renderArmWithItem", at = @At("HEAD"))
    private void slime$lowShieldStart(AbstractClientPlayer player, float tickDelta, float pitch, InteractionHand hand, float swing, ItemStack item,
                                      float equip, PoseStack m, MultiBufferSource vcp, int light, CallbackInfo ci) {
        slime$lowShield = ModuleManager.LOW_SHIELD.isEnabled() && item.is(Items.SHIELD);
        if (!slime$lowShield) return;
        // where vanilla holds an item in that hand – scaling about the eye would change nothing on screen
        float side = (hand == InteractionHand.MAIN_HAND) == (player.getMainArm() == HumanoidArm.RIGHT) ? 1 : -1;
        float s = ModuleManager.LOW_SHIELD.size.get().floatValue(), x = side * 0.56f, y = -0.52f, z = -0.72f;
        m.pushPose();
        m.translate(x, y - ModuleManager.LOW_SHIELD.lower.get().floatValue(), z);
        m.scale(s, s, s);
        m.translate(-x, -y, -z);
    }

    @Inject(method = "renderArmWithItem", at = @At("RETURN"))
    private void slime$lowShieldEnd(AbstractClientPlayer player, float tickDelta, float pitch, InteractionHand hand, float swing, ItemStack item,
                                    float equip, PoseStack m, MultiBufferSource vcp, int light, CallbackInfo ci) {
        if (!slime$lowShield) return;
        slime$lowShield = false;
        m.popPose();
    }
}