package net.slimeclient.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.Level;
import net.slimeclient.module.ModuleManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Clear Weather: rain and thunder gradients read as zero on the client world only. */
@Mixin(Level.class)
public class WorldMixin {
    @Inject(method = {"getRainLevel", "getThunderLevel"}, at = @At("HEAD"), cancellable = true)
    private void slime$clear(float delta, CallbackInfoReturnable<Float> cir) {
        if ((Object) this instanceof ClientLevel && ModuleManager.CLEAR_WEATHER != null && ModuleManager.CLEAR_WEATHER.isEnabled()) {
            cir.setReturnValue(0f);
        }
    }
}
