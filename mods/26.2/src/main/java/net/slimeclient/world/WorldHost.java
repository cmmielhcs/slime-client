package net.slimeclient.world;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.HttpUtil;
import net.minecraft.world.level.GameType;
import net.slimeclient.SlimeClient;

/**
 * Host World (like Essential): opens your singleplayer world on a local port and tells the Slime launcher, which runs
 * a tunnel through the Slime server – your friends join from their launcher's Friends page or in game (Right Shift → Friends), no router setup.
 * The launcher reads the "[SlimeHost]" log lines.
 */
public final class WorldHost {
    private WorldHost() {}

    private static boolean hosting;
    private static final SystemToast.SystemToastId TOAST = net.slimeclient.util.SlimeToast.mark(new SystemToast.SystemToastId(6000L));

    public static boolean hosting() {
        return hosting;
    }

    public static boolean canHost(Minecraft mc) {
        // the offline edition has no Slime server to tunnel through
        return mc.hasSingleplayerServer() && !net.slimeclient.hideout.Hideout.inside() && mc.player != null && !Boolean.getBoolean("slimeclient.offline");
    }

    /** Opens the world for friends, or closes it again. */
    public static void toggle(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        if (server == null) return;
        if (hosting) {
            hosting = false;
            SlimeClient.LOG.info("[SlimeHost] close");
            server.unpublishServer();
            toast(mc, "World closed", "Friends can't join any more");
            return;
        }
        int port = server.isPublished() ? server.getPort() : HttpUtil.getAvailablePort();
        GameType mode = mc.gameMode != null ? mc.gameMode.getPlayerMode() : GameType.SURVIVAL;
        if (!server.isPublished() && !server.publishServer(MinecraftServer.MultiplayerScope.LAN, mode, false, port)) {
            toast(mc, "Could not open the world", "Try again in a moment");
            return;
        }
        // the host runs the server, so /op and the other server commands are theirs, even in a world without cheats
        var host = new net.minecraft.server.players.NameAndId(mc.player.getGameProfile());
        server.execute(() -> server.getPlayerList().op(host));
        hosting = true;
        SlimeClient.LOG.info("[SlimeHost] open {} {}", port, server.getWorldData().getLevelName());
        toast(mc, "§a✔ Your world is open", "Friends join from Slime Client");
    }

    /** Leaving the world ends hosting. */
    public static void tick(Minecraft mc) {
        if (hosting && !mc.hasSingleplayerServer()) {
            hosting = false;
            SlimeClient.LOG.info("[SlimeHost] close");
        }
    }

    private static void toast(Minecraft mc, String title, String text) {
        SystemToast.addOrUpdate(mc.gui.toastManager(), TOAST, Component.literal(title), Component.literal(text));
    }
}
