package net.slimeclient.mixin;

import net.minecraft.client.Camera;
import net.slimeclient.module.ModuleManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Freelook: the camera uses its own yaw/pitch while the player keeps facing forward. */
@Mixin(Camera.class)
public class CameraMixin {
    @ModifyArg(method = "setup", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;setRotation(FF)V", ordinal = 0), index = 0)
    private float slime$yaw(float yaw) {
        return ModuleManager.FREELOOK.active() ? ModuleManager.FREELOOK.yaw : yaw;
    }

    @ModifyArg(method = "setup", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;setRotation(FF)V", ordinal = 0), index = 1)
    private float slime$pitch(float pitch) {
        return ModuleManager.FREELOOK.active() ? ModuleManager.FREELOOK.pitch : pitch;
    }
}
