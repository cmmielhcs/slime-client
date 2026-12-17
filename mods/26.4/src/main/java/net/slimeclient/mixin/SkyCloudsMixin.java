package net.slimeclient.mixin;

import net.minecraft.client.CloudStatus;
import net.minecraft.client.renderer.CloudRenderer;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.render.SlimeSky;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Custom Skies: vanilla's blocky clouds would float in front of a galaxy, so they can be left out. */
@Mixin(CloudRenderer.class)
public class SkyCloudsMixin {
    @Inject(method = {
            "render(Lnet/minecraft/client/CloudStatus;Lcom/mojang/renderpearl/api/commands/RenderPass;)V",
            "renderOit(Lnet/minecraft/client/CloudStatus;Lnet/minecraft/client/renderer/oit/OitStage;Lcom/mojang/renderpearl/api/textures/GpuTextureView;Lnet/minecraft/client/renderer/oit/OitRenderPassProvider$Parameters;)V"
    }, at = @At("HEAD"), cancellable = true)
    private void slime$clouds(CallbackInfo ci) {
        if (SlimeSky.active() && ModuleManager.SKY.hideClouds.on()) ci.cancel();
    }
}