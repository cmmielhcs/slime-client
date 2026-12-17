package net.slimeclient.mixin;

import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.slimeclient.render.SlimeSky;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Custom Skies: far terrain fades into the sky's horizon instead of vanilla's sky colour. */
@Mixin(FogRenderer.class)
public class SkyFogMixin {
    @Inject(method = "computeFogColor", at = @At("RETURN"))
    private void slime$fog(Camera camera, float partialTick, ClientLevel level, int renderDistance, float darken, boolean bossFog, CallbackInfoReturnable<Vector4f> cir) {
        SlimeSky.fog(camera, cir.getReturnValue());
    }
}