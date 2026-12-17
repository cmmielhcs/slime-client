package net.slimeclient.mixin;

import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.slimeclient.replay.ReplayRecorder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Replay (2.32): every packet from the server goes past the recorder (it keeps the join setup, and records while on). */
@Mixin(Connection.class)
public abstract class ReplayNetMixin {
    @Inject(method = "channelRead0(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/protocol/Packet;)V", at = @At("HEAD"))
    private void slime$record(ChannelHandlerContext ctx, Packet<?> packet, CallbackInfo ci) {
        Connection self = (Connection) (Object) this;
        if (self.getReceiving() == PacketFlow.CLIENTBOUND) ReplayRecorder.onReceive(self, packet);
    }
}
