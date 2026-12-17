package net.slimeclient.mixin;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.slimeclient.replay.ReplayRecorder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Replay (2.32): your own swings go into the recording (the server only tells the others). */
@Mixin(LivingEntity.class)
public class ReplaySwingMixin {
    @Inject(method = "swing(Lnet/minecraft/world/InteractionHand;Z)V", at = @At("TAIL"))
    private void slime$swing(InteractionHand hand, boolean toSelf, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        // a swing that just started (swingTime -1), not one still running
        LivingEntity self = (LivingEntity) (Object) this;
        if (self.swingTime == -1 && ReplayRecorder.recording()) ReplayRecorder.onSwing(self, hand);
    }
}
