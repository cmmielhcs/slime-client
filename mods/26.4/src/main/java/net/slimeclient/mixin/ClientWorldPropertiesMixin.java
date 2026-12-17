package net.slimeclient.mixin;

import net.minecraft.client.ClientClockManager;
import net.minecraft.core.Holder;
import net.minecraft.world.clock.WorldClock;
import net.slimeclient.module.ModuleManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Time Changer: the client sees its chosen time of day; the server is unaffected. Since 26.1 the sky
 * follows world clocks, so the clock reads the chosen time (keeping the day count for moon phases).
 */
@Mixin(targets = "net.minecraft.client.ClientClockManager$ClientClockInstance")
public class ClientWorldPropertiesMixin {
    @Inject(method = "totalTicks", at = @At("RETURN"), cancellable = true)
    private void slime$time(CallbackInfoReturnable<Long> cir) {
        if (ModuleManager.TIME_CHANGER == null || !ModuleManager.TIME_CHANGER.isEnabled()) return;
        long total = cir.getReturnValue();
        cir.setReturnValue(total - Math.floorMod(total, 24000L) + ModuleManager.TIME_CHANGER.ticks());
    }
}