package net.slimeclient.mixin;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.slimeclient.module.impl.HitColorModule;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hit Color: paints the module's rows of the overlay texture (4..7; mobs read the red at row 3). */
@Mixin(OverlayTexture.class)
public class OverlayTextureMixin {
    @Shadow @Final private DynamicTexture texture;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void slime$hitColor(CallbackInfo ci) {
        HitColorModule.paint = (argb) -> {
            NativeImage image = texture.getPixels();
            if (image == null) return;
            // this version's images hold ABGR
            int abgr = (argb & 0xFF00FF00) | (argb & 0xFF) << 16 | (argb >> 16 & 0xFF);
            for (int y = 4; y < 8; y++) {
                for (int x = 0; x < 16; x++) image.setPixelRGBA(x, y, abgr);
            }
            texture.upload();
        };
    }
}