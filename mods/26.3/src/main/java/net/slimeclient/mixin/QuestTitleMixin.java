package net.slimeclient.mixin;

import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.slimeclient.net.Quests;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Quests: many servers announce a win as a title on screen, not in the chat. */
@Mixin(ClientPacketListener.class)
public class QuestTitleMixin {
    @Inject(method = "setTitleText", at = @At("TAIL"))
    private void slime$title(ClientboundSetTitleTextPacket packet, CallbackInfo ci) {
        Quests.onTitle(packet.text().getString());
    }

    @Inject(method = "setSubtitleText", at = @At("TAIL"))
    private void slime$subtitle(ClientboundSetSubtitleTextPacket packet, CallbackInfo ci) {
        Quests.onTitle(packet.text().getString());
    }
}