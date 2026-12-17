package net.slimeclient.mixin;

import net.minecraft.client.Minecraft;
import net.slimeclient.util.ClipRecorder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 2.37: Clips takes its pictures once per rendered frame (the last frame is complete here), so clips can go up to 100 FPS. */
@Mixin(Minecraft.class)
public class ClipFrameMixin {
    @Inject(method = "runTick", at = @At("HEAD"))
    private void slime$clipFrame(boolean advance, CallbackInfo ci) {
        try {
            ClipRecorder.frame((Minecraft) (Object) this);
        } catch (Throwable ignored) {
        }
    }
}
