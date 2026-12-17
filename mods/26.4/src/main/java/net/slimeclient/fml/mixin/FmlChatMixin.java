package net.slimeclient.fml.mixin;

import net.minecraft.client.multiplayer.chat.ChatListener;
import net.minecraft.network.chat.Component;
import net.slimeclient.platform.Hooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Forge / NeoForge: a game message from the server (Fabric: ClientReceiveMessageEvents.GAME). */
@Mixin(ChatListener.class)
public class FmlChatMixin {
    @Inject(method = "handleSystemMessage", at = @At("HEAD"))
    private void slime$game(Component message, boolean overlay, CallbackInfo ci) {
        Hooks.gameMessage(message, overlay);
    }
}
