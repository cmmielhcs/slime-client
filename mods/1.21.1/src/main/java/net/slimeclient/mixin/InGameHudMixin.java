package net.slimeclient.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.slimeclient.module.ModuleManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
public class InGameHudMixin {
    /** Swaps the vanilla crosshair sprite for the custom one (the attack indicator stays vanilla). */
    @com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method = "renderCrosshair", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lnet/minecraft/resources/ResourceLocation;IIII)V", ordinal = 0))
    private void slime$crosshair(GuiGraphics ctx, ResourceLocation texture, int x, int y, int w, int h, com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> slime$original) {
        if (!ModuleManager.CROSSHAIR.isEnabled()) {
            ctx.blitSprite(texture, x, y, w, h);
            return;
        }
        RenderSystem.defaultBlendFunc();
        ModuleManager.CROSSHAIR.draw(ctx);
        RenderSystem.blendFuncSeparate(com.mojang.blaze3d.platform.GlStateManager.SourceFactor.ONE_MINUS_DST_COLOR,
                com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE_MINUS_SRC_COLOR,
                com.mojang.blaze3d.platform.GlStateManager.SourceFactor.ONE, com.mojang.blaze3d.platform.GlStateManager.DestFactor.ZERO);
    }

    @Inject(method = "renderEffects", at = @At("HEAD"), cancellable = true)
    private void slime$hideEffects(GuiGraphics ctx, DeltaTracker counter, CallbackInfo ci) {
        if (ModuleManager.POTIONS.isEnabled() && ModuleManager.POTIONS.hideVanilla.on()) ci.cancel();
    }
}
