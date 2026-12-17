package net.slimeclient.mixin;

import com.mojang.blaze3d.framegraph.FrameGraphBuilder;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.FogParameters;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.slimeclient.render.SlimeSky;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Custom Skies: our sky goes into the frame where vanilla's would have been, before anything of the world is drawn. */
@Mixin(LevelRenderer.class)
public class SkyPassMixin {
    @Shadow @Final private LevelTargetBundle targets;

    @Inject(method = "addSkyPass", at = @At("HEAD"), cancellable = true)
    private void slime$sky(FrameGraphBuilder frame, Camera camera, float partialTick, FogParameters fog, CallbackInfo ci) {
        net.slimeclient.render.WetGround.frame = frame;
        if (SlimeSky.addToFrame(frame, targets)) ci.cancel();
    }

    /** World Changer: the wet ground goes over the finished world. */
    @Inject(method = "addLateDebugPass", at = @At("HEAD"))
    private void slime$wet(CallbackInfo ci) {
        net.slimeclient.render.WetGround.addToFrame(targets);
    }
}