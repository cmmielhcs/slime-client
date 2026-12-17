package net.slimeclient.mixin;

import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.client.renderer.texture.TextureManager;
import net.slimeclient.render.SlimeLoading;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.IntSupplier;

/** 2.38: SLIME CLIENT on the loading screen, with a green progress bar on dark green (see {@link SlimeLoading}). */
@Mixin(LoadingOverlay.class)
public class LoadingOverlayMixin {
    @Inject(method = "registerTextures", at = @At("TAIL"))
    private static void slime$logo(TextureManager tm, CallbackInfo ci) {
        SlimeLoading.register(tm);
    }

    // @WrapOperation, not @Redirect: the Fabric Mixin build stores @Redirect's "at" as a list, which MixinExtras on Forge 26.4 can't read
    @com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE", target = "Ljava/util/function/IntSupplier;getAsInt()I"))
    private int slime$background(IntSupplier vanilla, com.llamalad7.mixinextras.injector.wrapoperation.Operation<Integer> slime$original) {
        return SlimeLoading.BG;
    }

    @ModifyArg(method = "extractProgressBar", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V"), index = 4)
    private int slime$bar(int vanilla) {
        return SlimeLoading.bar(vanilla);
    }
}
