package net.slimeclient.fml.mixin;

import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.DisconnectionDetails;
import net.slimeclient.platform.Hooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Forge / NeoForge: you left a world or server (Fabric: ClientPlayConnectionEvents.DISCONNECT). */
@Mixin(ClientCommonPacketListenerImpl.class)
public class FmlNetworkMixin {
    @Inject(method = "onDisconnect", at = @At("HEAD"))
    private void slime$disconnect(DisconnectionDetails details, CallbackInfo ci) {
        if ((Object) this instanceof ClientPacketListener) Hooks.disconnect();
    }
}
