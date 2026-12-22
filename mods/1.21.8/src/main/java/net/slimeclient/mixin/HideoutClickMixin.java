package net.slimeclient.mixin;

import net.minecraft.client.Minecraft;
import net.slimeclient.hideout.HideoutDecos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Slime Hideouts: clicks on decorations, and visitors break nothing (the Slime server would refuse it as well). */
@Mixin(Minecraft.class)
public class HideoutClickMixin {
    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void slime$hideoutAttack(CallbackInfoReturnable<Boolean> cir) {
        if (HideoutDecos.attack()) cir.setReturnValue(false);
    }

    @Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
    private void slime$hideoutHold(boolean down, CallbackInfo ci) {
        if (HideoutDecos.holdingAttack()) ci.cancel();
    }

    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void slime$hideoutUse(CallbackInfo ci) {
        if (HideoutDecos.use()) ci.cancel();
    }
}
