package net.slimeclient.mixin;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.ARGB;
import net.slimeclient.module.impl.HitColorModule;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Hit Color: paints the module's rows of the overlay texture (4..7; mobs read the red at row 3).
 * 26.4 keeps no CPU image of it any more: the vanilla image is built again here and written to the GPU texture.
 */
@Mixin(OverlayTexture.class)
public class OverlayTextureMixin {
    @Shadow @Final private GpuTextureView textureView;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void slime$hitColor(CallbackInfo ci) {
        HitColorModule.paint = (argb) -> {
            if (textureView == null || textureView.texture().isClosed()) return;
            try (NativeImage image = new NativeImage(16, 16, false)) {
                for (int y = 0; y < 16; y++) {
                    for (int x = 0; x < 16; x++) {
                        image.setPixel(x, y, y < 8 ? 0xB2FF0000 : ARGB.white((int) ((1.0f - x / 15.0f * 0.75f) * 255.0f)));
                    }
                }
                for (int y = 4; y < 8; y++) {
                    for (int x = 0; x < 16; x++) image.setPixel(x, y, argb);
                }
                image.writeToGpuTexture(RenderSystem.getDevice().createCommandEncoder(), textureView.texture());
            }
        };
    }
}
