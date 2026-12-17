package net.slimeclient.net;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Your Slime friends, for the Friends screen in the Slime menu, game invites and "show cosmetics of friends only". What a
 * friend is doing only shows once you have added each other.
 */
public final class Friends {
    private Friends() {}

    public record Friend(String name, String uuid, boolean mutual, boolean plus, String state, String server, String version,
                         long lastSeen, String world) {
        public boolean online() {
            return mutual && state != null && !state.equals("offline");
        }

        /** Can you join them from the game? */
        public boolean joinable() {
            return world != null || ("server".equals(state) && server != null && !server.isBlank());
        }

        public String where() {
            if (!mutual) return "Waiting for them to add you back";
            if (world != null) return "Hosting " + world;
            if (state == null || state.equals("offline")) return lastSeen > 0 ? "Offline · " + ago(lastSeen) : "Offline";
            return switch (state) {
                case "server" -> "Playing on " + (server == null ? "a server" : server);
                case "singleplayer" -> "In singleplayer";
                case "menu" -> "In the menus";
                case "game" -> "Playing Minecraft" + (version != null ? " " + version : "");
                default -> "In the Slime launcher";
            };
        }

        public UUID id() {
            try {
                return UUID.fromString(uuid.replaceFirst("(\\w{8})(\\w{4})(\\w{4})(\\w{4})(\\w{12})", "$1-$2-$3-$4-$5"));
            } catch (Exception e) {
                return null;
            }
        }
    }

    private static String ago(long at) {
        long m = Math.max(0, (System.currentTimeMillis() - at) / 60000);
        if (m < 1) return "just now";
        if (m < 60) return m + " min ago";
        if (m < 60 * 24) return m / 60 + " h ago";
        return m / 1440 + " d ago";
    }

    private static volatile List<Friend> list = List.of();
    private static volatile List<String> requests = List.of();
    private static volatile Set<UUID> ids = Set.of();
    private static volatile boolean loaded;
    private static long lastFetch;
    private static boolean fetching;

    public static List<Friend> list() {
        return list;
    }

    public static List<String> requests() {
        return requests;
    }

    public static boolean loaded() {
        return loaded;
    }

    public static boolean connected() {
        return SlimeNet.configured();
    }

    /** Someone on your friends list (added by you). */
    public static boolean isFriend(UUID id) {
        return id != null && ids.contains(id);
    }

    public static void refresh() {
        if (!connected() || fetching) return;
        fetching = true;
        lastFetch = System.currentTimeMillis();
        SlimeNet.get("/api/friends").whenComplete((el, err) -> {
            fetching = false;
            if (err == null) read(el);
            loaded = true;
        });
    }

    /** Keeps the list fresh while something needs it (every {@code everyMs}). */
    public static void keepFresh(long everyMs) {
        if (System.currentTimeMillis() - lastFetch > everyMs) refresh();
    }

    private static void read(JsonElement el) {
        if (el == null || !el.isJsonObject()) return;
        JsonObject o = el.getAsJsonObject();
        List<Friend> out = new ArrayList<>();
        Set<UUID> set = new HashSet<>();
        if (o.has("friends")) for (JsonElement f : o.getAsJsonArray("friends")) {
            JsonObject j = f.getAsJsonObject();
            JsonObject act = j.has("activity") && j.get("activity").isJsonObject() ? j.getAsJsonObject("activity") : null;
            String world = null;
            if (j.has("hosting") && j.get("hosting").isJsonObject()) {
                JsonElement w = j.getAsJsonObject("hosting").get("world");
                world = w == null || w.isJsonNull() ? "a world" : w.getAsString();
            }
            Friend fr = new Friend(j.get("name").getAsString(), j.get("uuid").getAsString(), j.has("mutual") && j.get("mutual").getAsBoolean(),
                    j.has("rank") && "plus".equals(j.get("rank").getAsString()), str(act, "state"), str(act, "server"), str(act, "version"),
                    act != null && act.has("lastSeen") ? act.get("lastSeen").getAsLong() : 0, world);
            out.add(fr);
            UUID id = fr.id();
            if (id != null) set.add(id);
        }
        // online first, then by name
        out.sort((a, b) -> a.online() != b.online() ? (a.online() ? -1 : 1) : a.name().compareToIgnoreCase(b.name()));
        List<String> req = new ArrayList<>();
        if (o.has("requests")) for (JsonElement r : o.getAsJsonArray("requests")) req.add(r.getAsString());
        list = out;
        requests = req;
        ids = set;
    }

    private static String str(JsonObject o, String k) {
        return o != null && o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : null;
    }

    public static void add(String name, Consumer<String> done) {
        JsonObject body = new JsonObject();
        body.addProperty("name", name);
        SlimeNet.post("/api/friends/add", body).whenComplete((o, err) -> {
            refresh();
            Minecraft.getInstance().execute(() -> done.accept(err == null ? null : SlimeNet.errorText(err)));
        });
    }

    public static void remove(String name, Consumer<String> done) {
        JsonObject body = new JsonObject();
        body.addProperty("name", name);
        SlimeNet.post("/api/friends/remove", body).whenComplete((o, err) -> {
            refresh();
            Minecraft.getInstance().execute(() -> done.accept(err == null ? null : SlimeNet.errorText(err)));
        });
    }

    /** Joins a friend: their hosted world through the launcher's tunnel, or the server they play on. */
    public static void join(Minecraft mc, Friend f) {
        if (f.world() != null) FriendWorlds.join(mc, new FriendWorlds.Entry(f.name(), f.uuid(), f.world()));
        else if (f.server() != null) FriendWorlds.connectTo(mc, f.server(), f.server());
    }
}
