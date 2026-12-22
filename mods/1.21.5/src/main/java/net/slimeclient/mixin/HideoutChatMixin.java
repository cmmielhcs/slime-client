package net.slimeclient.mixin;

import net.minecraft.client.gui.screens.ChatScreen;
import net.slimeclient.hideout.Hideout;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Slime Hideouts: what you type goes to the people in the hideout. */
@Mixin(ChatScreen.class)
public class HideoutChatMixin {
    @Inject(method = "handleChatInput", at = @At("HEAD"), cancellable = true)
    private void slime$hideoutChat(String text, boolean remember, CallbackInfo ci) {
        if (Hideout.chat(text)) ci.cancel();
    }
}
