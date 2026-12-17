package net.slimeclient.mixin;

import net.minecraft.client.Minecraft;
import net.slimeclient.replay.ReplayPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Replay (2.32): the replay's speed – faster, slower, or standing still while paused. */
@Mixin(Minecraft.class)
public class ReplayTimerMixin {
    /** The replay's packets for this tick come first, like a server's. */
    @Inject(method = "tick", at = @At("HEAD"))
    private void slime$replayTick(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        ReplayPlayer.tickStart();
    }

    @Inject(method = "getTickTargetMillis", at = @At("RETURN"), cancellable = true)
    private void slime$speed(float normal, CallbackInfoReturnable<Float> cir) {
        if (ReplayPlayer.active()) cir.setReturnValue(ReplayPlayer.tickMillis(cir.getReturnValue()));
    }
}
