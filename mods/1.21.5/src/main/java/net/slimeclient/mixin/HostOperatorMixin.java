package net.slimeclient.mixin;

import net.minecraft.client.server.IntegratedServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** An operator of a hosted world is a full operator, as on a real server, so /op works for them too. */
@Mixin(IntegratedServer.class)
public class HostOperatorMixin {
    @Inject(method = "getOperatorUserPermissionLevel", at = @At("HEAD"), cancellable = true)
    private void slime$level(CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(4);
    }
}
