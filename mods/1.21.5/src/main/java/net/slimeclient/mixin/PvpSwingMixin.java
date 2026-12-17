package net.slimeclient.mixin;

import net.minecraft.client.Minecraft;
import net.slimeclient.net.PvpStats;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** PvP stats (2.25): every press of the attack key is a swing (for hit accuracy). */
@Mixin(Minecraft.class)
public class PvpSwingMixin {
    @Inject(method = "startAttack", at = @At("HEAD"))
    private void slime$swing(CallbackInfoReturnable<Boolean> cir) {
        PvpStats.onSwing((Minecraft) (Object) this);
    }
}
