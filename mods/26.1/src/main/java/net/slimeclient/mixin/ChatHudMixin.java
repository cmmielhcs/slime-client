package net.slimeclient.mixin;

import java.util.List;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.util.FormattedCharSequence;
import net.slimeclient.cosmetic.ChatNames;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Slime+ nametags in chat: the wrapped chat lines recolour styled player names while drawing. */
@Mixin(ChatComponent.class)
public class ChatHudMixin {
    @com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method = "addMessageToDisplayQueue", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/chat/GuiMessage;splitLines(Lnet/minecraft/client/gui/Font;I)Ljava/util/List;"))
    private List<FormattedCharSequence> slime$styledNames(GuiMessage message, Font font, int width, com.llamalad7.mixinextras.injector.wrapoperation.Operation<List<FormattedCharSequence>> slime$original) {
        return ChatNames.wrap(message.splitLines(font, width));
    }
}