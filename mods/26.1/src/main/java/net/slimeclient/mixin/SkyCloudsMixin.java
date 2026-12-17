package net.slimeclient.mixin;

import com.mojang.blaze3d.framegraph.FrameGraphBuilder;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.world.phys.Vec3;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.render.SlimeSky;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Custom Skies: vanilla's blocky clouds would float in front of a galaxy, so they can be left out. */
@Mixin(LevelRenderer.class)
public class SkyCloudsMixin {
    @Inject(method = "addCloudsPass", at = @At("HEAD"), cancellable = true)
    private void slime$clouds(FrameGraphBuilder frame, CloudStatus status, Vec3 camera, long gameTime, float partialTick, int color, float height, int range, CallbackInfo ci) {
        if (SlimeSky.active() && ModuleManager.SKY.hideClouds.on()) ci.cancel();
    }
}