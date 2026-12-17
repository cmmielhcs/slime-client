package net.slimeclient.mixin;

import net.minecraft.client.world.ClientWorld;
import net.minecraft.world.World;
import net.slimeclient.module.ModuleManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Time Changer and Clear Weather: only what this client sees, the server is unaffected. */
@Mixin(World.class)
public class WorldMixin {
    @Inject(method = "getTimeOfDay", at = @At("HEAD"), cancellable = true)
    private void slime$time(CallbackInfoReturnable<Long> cir) {
        if ((Object) this instanceof ClientWorld && ModuleManager.TIME_CHANGER.isEnabled()) cir.setReturnValue(Math.round(ModuleManager.TIME_CHANGER.time.get()));
    }

    @Inject(method = "getRainGradient", at = @At("HEAD"), cancellable = true)
    private void slime$rain(float delta, CallbackInfoReturnable<Float> cir) {
        if ((Object) this instanceof ClientWorld && ModuleManager.CLEAR_WEATHER.isEnabled()) cir.setReturnValue(0f);
    }

    @Inject(method = "getThunderGradient", at = @At("HEAD"), cancellable = true)
    private void slime$thunder(float delta, CallbackInfoReturnable<Float> cir) {
        if ((Object) this instanceof ClientWorld && ModuleManager.CLEAR_WEATHER.isEnabled()) cir.setReturnValue(0f);
    }
}