package net.slimeclient.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.world.item.ItemDisplayContext;
import net.slimeclient.compat.ShieldDrawer;
import net.slimeclient.compat.ShieldStatusCompat;
import net.slimeclient.cosmetic.ShieldArg;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Shield Status (Walksy) draws every shield itself: a Slime cosmetic shield goes back to Slime, tinted with its colour. */
@Pseudo
@Mixin(targets = "walksy.shieldstatus.render.ShieldSpecialSubmitter", remap = false)
public class ShieldStatusSubmitterMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void slime$cosmetic(net.minecraft.client.model.ShieldModel model, ItemDisplayContext mode, DataComponentMap arg, PoseStack matrices,
                                net.minecraft.client.renderer.MultiBufferSource buffers, int light, int overlay, boolean foil, CallbackInfo ci) {
        if (arg instanceof ShieldArg && ShieldStatusCompat.drawer instanceof ShieldDrawer d
                && d.slimeDrawCosmetic(arg, mode, matrices, buffers, light, overlay, foil)) ci.cancel();
    }
}
