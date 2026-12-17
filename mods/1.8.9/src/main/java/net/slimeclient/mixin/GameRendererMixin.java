package net.slimeclient.mixin;

import net.minecraft.client.render.GameRenderer;
import net.slimeclient.module.ModuleManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
public class GameRendererMixin {
    /** Zoom: a narrower field of view while C is held. */
    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
    private void slime$zoom(float tickDelta, boolean changingFov, CallbackInfoReturnable<Float> cir) {
        if (ModuleManager.ZOOM.isEnabled()) cir.setReturnValue(ModuleManager.ZOOM.apply(cir.getReturnValue()));
    }

    /** No Hurt Cam: no camera shake when you take damage. */
    @Inject(method = "bobViewWhenHurt", at = @At("HEAD"), cancellable = true)
    private void slime$noHurtCam(float tickDelta, CallbackInfo ci) {
        if (ModuleManager.NO_HURT_CAM.isEnabled()) ci.cancel();
    }
}