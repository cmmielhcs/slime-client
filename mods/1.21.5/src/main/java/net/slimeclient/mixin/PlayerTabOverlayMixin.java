package net.slimeclient.mixin;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.network.chat.Component;
import net.slimeclient.cosmetic.ChatNames;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Slime+ nametags in the tab list, drawn exactly like above the head (see GuiTextMixin). */
@Mixin(PlayerTabOverlay.class)
public class PlayerTabOverlayMixin {
    @com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphics;drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)I"))
    private int slime$styledNames(GuiGraphics g, Font font, Component text, int x, int y, int color, com.llamalad7.mixinextras.injector.wrapoperation.Operation<Integer> slime$original) {
        return g.drawString(font, ChatNames.line(text), x, y, color, true);
    }
}