package net.slimeclient.mixin;

import net.minecraft.client.renderer.ShaderManager;
import net.slimeclient.render.SlimeSky;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Custom Skies: a resource reload closes every compiled shader, ours included. */
@Mixin(ShaderManager.class)
public class SkyReloadMixin {
    @Inject(method = "apply(Lnet/minecraft/client/renderer/ShaderManager$Configs;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V", at = @At("RETURN"))
    private void slime$reload(CallbackInfo ci) {
        SlimeSky.reset();
        net.slimeclient.render.WetGround.reset();
    }
}