package net.slimeclient.mixin;

import net.minecraft.client.CloudStatus;
import net.minecraft.client.Options;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.render.SlimeSky;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Custom Skies: vanilla's blocky clouds would float in front of a galaxy, so they can be left out. */
@Mixin(Options.class)
public class SkyCloudsMixin {
    @Inject(method = "getCloudsType", at = @At("RETURN"), cancellable = true)
    private void slime$clouds(CallbackInfoReturnable<CloudStatus> cir) {
        if (SlimeSky.active() && ModuleManager.SKY.hideClouds.on()) cir.setReturnValue(CloudStatus.OFF);
    }
}