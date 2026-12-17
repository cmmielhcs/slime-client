package net.slimeclient.mixin;

import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.components.ComponentRenderUtils;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import net.slimeclient.cosmetic.ChatNames;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Slime+ nametags in chat: the wrapped chat lines recolour styled player names while drawing. */
@Mixin(ChatComponent.class)
public class ChatHudMixin {
    @com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method = "addMessageToDisplayQueue", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/ComponentRenderUtils;wrapComponents(Lnet/minecraft/network/chat/FormattedText;ILnet/minecraft/client/gui/Font;)Ljava/util/List;"))
    private List<FormattedCharSequence> slime$styledNames(FormattedText message, int width, Font font, com.llamalad7.mixinextras.injector.wrapoperation.Operation<List<FormattedCharSequence>> slime$original) {
        return ChatNames.wrap(ComponentRenderUtils.wrapComponents(message, width, font));
    }
}
