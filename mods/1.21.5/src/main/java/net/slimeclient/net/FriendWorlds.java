package net.slimeclient.net;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;
import net.slimeclient.SlimeClient;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Friends' hosted worlds, joined from inside the game. The tunnel to a friend's world runs in the Slime launcher, so
 * the mod asks for it with a "[SlimeHost] join" log line, and the launcher answers with the local port in
 * config/slimeclient-join.json. The mod then connects to that port like to any server.
 */
public final class FriendWorlds {
    private FriendWorlds() {}

    public record Entry(String name, String uuid, String world) {}

    private static final long WAIT_MS = 20000, POLL_MS = 250;
    private static volatile List<Entry> worlds = List.of();
    private static volatile boolean loaded;
    private static String joining, message;
    private static long requestId, deadline, nextPoll;

    public static List<Entry> worlds() {
        return worlds;
    }

    public static boolean loaded() {
        return loaded;
    }

    public static boolean connected() {
        return SlimeNet.configured();
    }

    /** The friend whose world you are in (joined through the launcher's tunnel), by uuid; otherwise null. */
    public static String host() {
        var s = Minecraft.getInstance().getCurrentServer();
        if (s == null || s.ip == null) return null;
        if (hostUuid != null && s.ip.equals(hostAddress)) return hostUuid;
        // started by the launcher straight into a friend's world
        String started = System.getProperty("slimeclient.friendworld", "");
        int cut = started.indexOf('@');
        return cut > 0 && s.ip.equals(started.substring(cut + 1)) ? started.substring(0, cut) : null;
    }

    private static String hostUuid, hostAddress, joiningUuid;

    /** The friend being joined right now, or null. */
    public static String joining() {
        return joining;
    }

    /** Why the last join failed, or null. */
    public static String message() {
        return message;
    }

    public static void refresh() {
        if (!connected()) return;
        SlimeNet.get("/api/friends").thenAccept(FriendWorlds::read).exceptionally(e -> {
            loaded = true;
            return null;
        });
    }

    private static void read(JsonElement el) {
        List<Entry> out = new ArrayList<>();
        if (el != null && el.isJsonObject() && el.getAsJsonObject().has("friends")) {
            for (JsonElement f : el.getAsJsonObject().getAsJsonArray("friends")) {
                JsonObject o = f.getAsJsonObject();
                if (!o.has("hosting") || !o.get("hosting").isJsonObject()) continue;
                JsonElement world = o.getAsJsonObject("hosting").get("world");
                out.add(new Entry(o.get("name").getAsString(), o.get("uuid").getAsString(), world == null || world.isJsonNull() ? "World" : world.getAsString()));
            }
        }
        worlds = out;
        loaded = true;
    }

    private static Path answer(Minecraft mc) {
        return mc.gameDirectory.toPath().resolve("config").resolve("slimeclient-join.json");
    }

    public static void join(Minecraft mc, Entry e) {
        if (joining != null) return;
        try {
            Files.deleteIfExists(answer(mc));
        } catch (IOException ignored) {
            // an old answer has another id and is skipped anyway
        }
        joining = e.name();
        joiningUuid = e.uuid();
        message = null;
        requestId = System.currentTimeMillis();
        deadline = requestId + WAIT_MS;
        SlimeClient.LOG.info("[SlimeHost] join {} {}", e.uuid(), requestId);
    }

    /** Every tick: is the launcher's answer there yet? */
    public static void tick(Minecraft mc) {
        if (joining == null) return;
        long now = System.currentTimeMillis();
        if (now > deadline) {
            joining = null;
            message = "The Slime launcher did not answer. Is it still open?";
            return;
        }
        if (now < nextPoll) return;
        nextPoll = now + POLL_MS;
        Path file = answer(mc);
        if (!Files.exists(file)) return;
        try {
            JsonObject o = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            if (o.get("id").getAsLong() != requestId) return;
            Files.deleteIfExists(file);
            String name = joining;
            joining = null;
            if (o.has("port")) mc.execute(() -> connect(mc, o.get("port").getAsInt(), name));
            else message = o.has("error") ? o.get("error").getAsString() : "Could not join that world.";
        } catch (Exception ignored) {
            // not readable yet: the next poll tries again until the deadline
        }
    }

    private static void connect(Minecraft mc, int port, String name) {
        hostUuid = joiningUuid;
        hostAddress = "127.0.0.1:" + port;
        connectTo(mc, "127.0.0.1:" + port, name + "'s world");
    }

    /** Leaves the world you are in (if any) and joins {@code address}: a friend's world or the server they play on. */
    public static void connectTo(Minecraft mc, String address, String label) {
        if (mc.level != null) {
            boolean local = mc.isLocalServer();
            mc.level.disconnect();
            if (local) mc.disconnect(new net.minecraft.client.gui.screens.GenericMessageScreen(Component.translatable("menu.savingLevel")));
            else mc.disconnect();
        }
        ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(address),
                new ServerData(label, address, ServerData.Type.OTHER), false, null);
    }
}