package net.slimeclient.mixin;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.network.chat.Component;
import net.slimeclient.cosmetic.ChatNames;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Slime+ nametags in the tab list, drawn exactly like above the head (see GuiTextMixin). */
@Mixin(PlayerTabOverlay.class)
public class PlayerTabOverlayMixin {
    @com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)V"))
    private void slime$styledNames(GuiGraphicsExtractor g, Font font, Component text, int x, int y, int color, com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> slime$original) {
        g.text(font, ChatNames.line(text), x, y, color, true);
    }
}