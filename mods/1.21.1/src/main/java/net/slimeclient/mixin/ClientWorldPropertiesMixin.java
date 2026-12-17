package net.slimeclient.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.slimeclient.module.ModuleManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Time Changer: the client sees its chosen time of day; the server is unaffected. */
@Mixin(ClientLevel.ClientLevelData.class)
public class ClientWorldPropertiesMixin {
    @Inject(method = "getDayTime", at = @At("HEAD"), cancellable = true)
    private void slime$time(CallbackInfoReturnable<Long> cir) {
        if (ModuleManager.TIME_CHANGER != null && ModuleManager.TIME_CHANGER.isEnabled()) cir.setReturnValue(ModuleManager.TIME_CHANGER.ticks());
    }
}
