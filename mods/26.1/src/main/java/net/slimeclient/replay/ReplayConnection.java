package net.slimeclient.replay;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.util.ReferenceCountUtil;
import net.minecraft.network.Connection;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.slimeclient.SlimeClient;

/**
 * The "server" while watching a replay (2.32): a connection that goes nowhere. The game talks to it as to any
 * server – what it sends is dropped – and the replay hands it the recorded packets.
 */
public final class ReplayConnection extends Connection {
    private final boolean local;
    private boolean closing;
    private final EmbeddedChannel channel;

    public ReplayConnection(boolean local) {
        super(PacketFlow.CLIENTBOUND);
        this.local = local;
        // writes from the game end here
        ChannelOutboundHandlerAdapter drop = new ChannelOutboundHandlerAdapter() {
            @Override
            public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) {
                ReferenceCountUtil.release(msg);
                promise.trySuccess();
            }
        };
        this.channel = new EmbeddedChannel(drop, this);
    }

    /** Like the world it was recorded in (singleplayer is a "memory" connection – registries are handled a bit differently). */
    @Override
    public boolean isMemoryConnection() {
        return local;
    }

    @Override
    public String getLoggableAddress(boolean logIPs) {
        return "replay";
    }

    /** Errors in a replayed packet are logged, never a "Disconnected" screen. */
    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        SlimeClient.LOG.warn("Replay: {}", cause.toString());
    }

    @Override
    public void disconnect(DisconnectionDetails details) {
        if (closing) super.disconnect(details);
        else SlimeClient.LOG.info("Replay: ignored a disconnect ({})", details.reason().getString());
    }

    /** Really closes it (leaving the replay). */
    public void close() {
        closing = true;
        super.disconnect(new DisconnectionDetails(Component.literal("Replay closed")));
        channel.close();
    }
}
