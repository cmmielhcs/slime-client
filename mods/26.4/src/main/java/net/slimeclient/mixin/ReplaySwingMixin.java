package net.slimeclient.mixin;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.component.SwingAnimation;
import net.slimeclient.replay.ReplayRecorder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Replay (2.32): your own swings go into the recording (the server only tells the others). */
@Mixin(LivingEntity.class)
public class ReplaySwingMixin {
    @Inject(method = "swing(Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/item/component/SwingAnimation;Z)Z", at = @At("RETURN"))
    private void slime$swing(InteractionHand hand, SwingAnimation animation, boolean toSelf, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValue() && ReplayRecorder.recording()) ReplayRecorder.onSwing((LivingEntity) (Object) this, hand, animation);
    }
}
