package net.slimeclient.net;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.slimeclient.emote.Emote;
import net.slimeclient.emote.Emotes;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Shows your emotes to other Slime Client players through the Slime server, and theirs to you. */
public final class EmoteSync {
    private EmoteSync() {}

    private static final long ASK_EVERY = 2000, ASK_AFTER_FAILURE = 60_000;

    private static long nextAsk;
    private static boolean asking;
    private static final Set<UUID> SHOWN = new HashSet<>();

    /** Tells the server what you are doing: an emote's key, or null when you stopped. */
    public static void send(String key) {
        if (!SlimeNet.configured()) return;
        JsonObject b = new JsonObject();
        if (key != null) b.addProperty("id", key);
        SlimeNet.post("/api/emote", b);
    }

    public static void tick(Minecraft mc) {
        long now = System.currentTimeMillis();
        if (!SlimeNet.configured() || asking || now < nextAsk) return;
        nextAsk = now + ASK_EVERY;
        JsonArray ids = new JsonArray();
        Map<String, UUID> byId = new HashMap<>();
        for (Player p : mc.level.players()) {
            if (p == mc.player || SlimeNet.STATUES.containsKey(p.getUUID())) continue;
            String id = p.getUUID().toString().replace("-", "");
            ids.add(id);
            byId.put(id, p.getUUID());
            if (ids.size() >= 100) break;
        }
        if (byId.isEmpty()) return;
        JsonObject body = new JsonObject();
        body.add("uuids", ids);
        asking = true;
        SlimeNet.post("/api/emotes", body).whenComplete((o, err) -> {
            asking = false;
            if (err != null || o == null || !o.isJsonObject()) {
                nextAsk = System.currentTimeMillis() + ASK_AFTER_FAILURE;
                return;
            }
            JsonObject map = o.getAsJsonObject();
            mc.execute(() -> {
                Set<UUID> seen = new HashSet<>();
                for (String id : map.keySet()) {
                    UUID uuid = byId.get(id);
                    JsonObject e = map.getAsJsonObject(id);
                    String key = e.get("id").getAsString();
                    if (uuid != null && key.startsWith("custom:")) {
                        // 2.28: a player-built emote – loaded once, then played like the others
                        net.slimeclient.emote.CustomEmote.Def d = net.slimeclient.emote.CustomEmote.get(key.substring(7));
                        seen.add(uuid);
                        if (d != null) Emotes.remoteCustom(uuid, d, e.get("age").getAsLong());
                        continue;
                    }
                    Emote emote = Emote.byKey(key);
                    if (uuid == null || emote == null) continue;
                    seen.add(uuid);
                    Emotes.remote(uuid, emote, e.get("age").getAsLong());
                }
                for (UUID gone : SHOWN) if (!seen.contains(gone)) Emotes.remoteStop(gone);
                SHOWN.clear();
                SHOWN.addAll(seen);
            });
        });
    }
}
