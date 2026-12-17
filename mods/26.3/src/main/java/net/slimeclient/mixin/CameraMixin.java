package net.slimeclient.mixin;

import net.minecraft.client.Camera;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.photo.PhotoMode;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Freelook: the camera uses its own yaw/pitch while the player keeps facing forward. Photo mode: a camera of its own. */
@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow private boolean detached;
    @Shadow @Final private Quaternionf rotation;

    @Shadow protected abstract void setRotation(float yRot, float xRot);

    @Shadow protected abstract void setPosition(double x, double y, double z);

    // ordinal 0: riding a minecart, ordinal 1: everything else (ordinal 2 is the front-view flip, left alone)
    @ModifyArg(method = "alignWithEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;setRotation(FF)V", ordinal = 0), index = 0)
    private float slime$yaw(float yaw) {
        return ModuleManager.FREELOOK.active() ? ModuleManager.FREELOOK.yaw : yaw;
    }

    @ModifyArg(method = "alignWithEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;setRotation(FF)V", ordinal = 1), index = 0)
    private float slime$yaw2(float yaw) {
        return ModuleManager.FREELOOK.active() ? ModuleManager.FREELOOK.yaw : yaw;
    }


    @ModifyArg(method = "alignWithEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;setRotation(FF)V", ordinal = 0), index = 1)
    private float slime$pitch(float pitch) {
        return ModuleManager.FREELOOK.active() ? ModuleManager.FREELOOK.pitch : pitch;
    }

    @ModifyArg(method = "alignWithEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;setRotation(FF)V", ordinal = 1), index = 1)
    private float slime$pitch2(float pitch) {
        return ModuleManager.FREELOOK.active() ? ModuleManager.FREELOOK.pitch : pitch;
    }


    /** Photo mode (2.25): the camera flies on its own – your player shows (or not), tilted as set. */
    @Inject(method = "alignWithEntity", at = @At("TAIL"))
    private void slime$photo(float partialTicks, CallbackInfo ci) {
        // the launcher's FPS test (2.25): the same route every run
        if (net.slimeclient.bench.Benchmark.flying) {
            net.slimeclient.bench.Benchmark.frame();
            detached = true;
            setRotation(net.slimeclient.bench.Benchmark.yaw, net.slimeclient.bench.Benchmark.pitch);
            setPosition(net.slimeclient.bench.Benchmark.x, net.slimeclient.bench.Benchmark.y, net.slimeclient.bench.Benchmark.z);
            return;
        }
        // a replay (2.26): the replay's own camera
        if (net.slimeclient.replay.ReplayPlayer.active()) {
            double[] c = net.slimeclient.replay.ReplayPlayer.camera(partialTicks);
            detached = true;
            setRotation((float) c[3], (float) c[4]);
            if (c.length > 5 && c[5] != 0) rotation.rotateZ((float) Math.toRadians(c[5]));
            setPosition(c[0], c[1], c[2]);
            return;
        }
        if (!PhotoMode.active) return;
        PhotoMode.frame();
        if (!PhotoMode.active) return;
        detached = PhotoMode.showPlayer;
        setRotation(PhotoMode.yaw, PhotoMode.pitch);
        if (PhotoMode.roll != 0) rotation.rotateZ((float) Math.toRadians(PhotoMode.roll));
        setPosition(PhotoMode.x, PhotoMode.y, PhotoMode.z);
    }

    /** Zoom: the world FOV (the hand keeps its own, which vanilla computes separately). Photo mode: its own. */
    @Inject(method = "calculateFov", at = @At("RETURN"), cancellable = true)
    private void slime$zoom(float partialTicks, org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Float> cir) {
        if (PhotoMode.active) cir.setReturnValue(PhotoMode.fov);
        else cir.setReturnValue((float) ModuleManager.ZOOM.applyFov(cir.getReturnValue()));
        net.slimeclient.render.SlimeSky.fov = cir.getReturnValue();
    }
}
