package net.slimeclient.mixin;

import net.minecraft.client.player.LocalPlayer;
import net.slimeclient.module.ModuleManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Drop Protection (2.25): Q on a protected item in the hotbar does nothing. */
@Mixin(LocalPlayer.class)
public class DropProtectMixin {
    @Inject(method = "drop", at = @At("HEAD"), cancellable = true)
    private void slime$protect(boolean fullStack, CallbackInfoReturnable<Boolean> cir) {
        if (ModuleManager.HOTBAR_LOCK != null && ModuleManager.HOTBAR_LOCK.blockDrop()) {
            cir.setReturnValue(false);
            return;
        }
        if (ModuleManager.DROP_PROTECT != null && ModuleManager.DROP_PROTECT.blockHotbarDrop()) cir.setReturnValue(false);
    }
}
