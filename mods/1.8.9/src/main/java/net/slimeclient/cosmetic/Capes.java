package net.slimeclient.cosmetic;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import net.slimeclient.SlimeClient;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Slime capes on 1.8.9: your own (picked in the launcher, config/slimeclient-cosmetics.json) and other Slime Client
 * players' (asked from the Slime server, like on the newer versions). Animated capes swap their frames.
 */
public final class Capes {
    private Capes() {}

    private static final Gson GSON = new Gson();
    private static final String API = System.getProperty("slimeclient.api", "");
    private static final String TOKEN = System.getProperty("slimeclient.token", "");

    /** Catalogue: cape id -> {frames, frameMs}. */
    private static final Map<String, int[]> CATALOGUE = new HashMap<String, int[]>();
    private static final Map<UUID, String> REMOTE = new ConcurrentHashMap<UUID, String>();
    private static final Map<UUID, Long> ASKED = new ConcurrentHashMap<UUID, Long>();
    private static String own = "none";
    private static long lastScan;

    public static void load() {
        InputStream in = Capes.class.getResourceAsStream("/assets/slimeclient/cosmetics.json");
        if (in != null) {
            try {
                JsonObject root = GSON.fromJson(new InputStreamReader(in, StandardCharsets.UTF_8), JsonObject.class);
                for (JsonElement el : root.getAsJsonArray("capes")) {
                    JsonObject o = el.getAsJsonObject();
                    int frames = o.has("frames") ? o.get("frames").getAsInt() : 0;
                    int ms = o.has("frameMs") ? o.get("frameMs").getAsInt() : 100;
                    CATALOGUE.put(o.get("id").getAsString(), new int[]{frames, ms});
                }
                in.close();
            } catch (Exception e) {
                SlimeClient.LOG.warn("Could not read the cape catalogue", e);
            }
        }
        File f = new File(new File(MinecraftClient.getInstance().runDirectory, "config"), "slimeclient-cosmetics.json");
        if (f.exists()) {
            try {
                InputStreamReader r = new InputStreamReader(new java.io.FileInputStream(f), StandardCharsets.UTF_8);
                JsonObject o = GSON.fromJson(r, JsonObject.class);
                r.close();
                if (o.has("cape") && !o.get("cape").isJsonNull()) own = o.get("cape").getAsString();
            } catch (Exception e) {
                SlimeClient.LOG.warn("Could not read the cosmetic selection", e);
            }
        }
        SlimeClient.LOG.info("Slime capes: {} in the catalogue, wearing {}", CATALOGUE.size(), own);
    }

    /** For tests: wear this cape yourself. */
    public static void wear(String id) {
        own = id;
    }

    private static String capeOf(PlayerEntity p) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player != null && p.getUuid().equals(mc.player.getUuid())) return own;
        return REMOTE.get(p.getUuid());
    }

    /** The cape texture to draw for a player, the current frame for animated capes, or null. */
    public static Identifier texture(PlayerEntity p) {
        String id = capeOf(p);
        if (id == null || id.equals("none")) return null;
        int[] info = CATALOGUE.get(id);
        if (info == null) return null;
        if (info[0] <= 0) return new Identifier(SlimeClient.MOD_ID, "textures/cosmetic/cape/" + id + ".png");
        int frame = (int) ((System.currentTimeMillis() / Math.max(1, info[1])) % info[0]);
        return new Identifier(SlimeClient.MOD_ID, "textures/cosmetic/cape/" + id + "/" + frame + ".png");
    }

    /** Every tick: ask the Slime server what the players around you wear (every few seconds, in the background). */
    public static void tick() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (API.isEmpty() || TOKEN.isEmpty() || mc.world == null) return;
        long now = System.currentTimeMillis();
        if (now - lastScan < 4000) return;
        lastScan = now;
        final JsonArray ask = new JsonArray();
        final Set<UUID> asked = new HashSet<UUID>();
        for (Object o : mc.world.playerEntities) {
            PlayerEntity p = (PlayerEntity) o;
            if (mc.player != null && p == mc.player) continue;
            Long at = ASKED.get(p.getUuid());
            if (at != null && now - at < 60000) continue;
            ASKED.put(p.getUuid(), now);
            ask.add(new com.google.gson.JsonPrimitive(p.getUuid().toString().replace("-", "")));
            asked.add(p.getUuid());
            if (ask.size() >= 100) break;
        }
        if (ask.size() == 0) return;
        Thread t = new Thread(new Runnable() {
            public void run() {
                try {
                    JsonObject body = new JsonObject();
                    body.add("uuids", ask);
                    HttpURLConnection c = (HttpURLConnection) new URL(API + "/api/players").openConnection();
                    c.setRequestMethod("POST");
                    c.setDoOutput(true);
                    c.setConnectTimeout(5000);
                    c.setReadTimeout(8000);
                    c.setRequestProperty("Content-Type", "application/json");
                    c.setRequestProperty("Authorization", "Bearer " + TOKEN);
                    OutputStream out = c.getOutputStream();
                    out.write(GSON.toJson(body).getBytes(StandardCharsets.UTF_8));
                    out.close();
                    if (c.getResponseCode() != 200) return;
                    JsonObject map = GSON.fromJson(new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8), JsonObject.class);
                    for (UUID id : asked) {
                        JsonElement e = map.get(id.toString().replace("-", ""));
                        String cape = e != null && e.isJsonObject() && e.getAsJsonObject().has("cape") && !e.getAsJsonObject().get("cape").isJsonNull()
                                ? e.getAsJsonObject().get("cape").getAsString() : null;
                        if (cape == null) REMOTE.remove(id);
                        else REMOTE.put(id, cape);
                    }
                } catch (Exception ignored) {
                    // the server is unreachable: try again on the next scan
                }
            }
        }, "Slime capes");
        t.setDaemon(true);
        t.start();
    }
}
