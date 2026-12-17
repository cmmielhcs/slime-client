package net.slimeclient.fml.mixin;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.slimeclient.cosmetic.CosmeticFeatureRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Forge / NeoForge: capes, wings, pets … as a layer on every player renderer (Fabric: LivingEntityFeatureRendererRegistrationCallback). */
@Mixin(AvatarRenderer.class)
public class FmlPlayerLayerMixin {
    @Inject(method = "<init>", at = @At("RETURN"))
    private void slime$layer(EntityRendererProvider.Context ctx, boolean slim, CallbackInfo ci) {
        ((FmlLayersAccessor) this).slime$addLayer(new CosmeticFeatureRenderer((AvatarRenderer<?>) (Object) this));
    }
}
