package net.slimeclient.cosmetic;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.slimeclient.SlimeClient;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * Changing your skin in game (like Essential): the skins come from the launcher's skin library (or any player's skin,
 * by name), the chosen one is uploaded to your Minecraft account with the game's own sign-in and shows on you at once.
 * Servers hand out skins when you join, so other players see it after you rejoin.
 */
public final class SkinChanger {
    private SkinChanger() {}

    public record Entry(String id, String name, boolean slim, byte[] png) {}

    /** Your skin as shown on you until the game restarts (null: the account's skin as the game loaded it). */
    public static volatile ResourceLocation texture;
    public static volatile boolean slim;

    private static final Gson GSON = new Gson();
    private static final Map<String, ResourceLocation> PREVIEWS = new HashMap<>();
    private static HttpClient http;

    private static HttpClient http() {
        if (http == null) http = HttpClient.newBuilder().connectTimeout(java.time.Duration.ofSeconds(8)).build();
        return http;
    }

    /** The launcher's skin library (passed in as -Dslimeclient.skins), or a folder of the game's own. */
    private static Path dir() {
        String p = System.getProperty("slimeclient.skins", "");
        return p.isEmpty() ? Minecraft.getInstance().gameDirectory.toPath().resolve("slime-skins") : Path.of(p);
    }

    /** The skins in the library, newest first. */
    public static List<Entry> library() {
        List<Entry> out = new ArrayList<>();
        try {
            Path index = dir().resolve("library.json");
            if (!Files.exists(index)) return out;
            JsonArray a = GSON.fromJson(Files.readString(index, StandardCharsets.UTF_8), JsonArray.class);
            for (JsonElement el : a) {
                JsonObject o = el.getAsJsonObject();
                Path f = dir().resolve(o.get("file").getAsString());
                if (!Files.exists(f)) continue;
                out.add(new Entry(o.get("id").getAsString(), o.has("name") ? o.get("name").getAsString() : "Skin",
                        o.has("variant") && "slim".equals(o.get("variant").getAsString()), Files.readAllBytes(f)));
            }
        } catch (Exception e) {
            SlimeClient.LOG.warn("Could not read the skin library", e);
        }
        return out;
    }

    /** A texture of the skin for drawing it in the menu (made once per skin). */
    public static ResourceLocation preview(Entry e) {
        return PREVIEWS.computeIfAbsent(e.id(), k -> register("skin_preview_" + k, e.png()));
    }

    static ResourceLocation register(String name, byte[] png) {
        try {
            NativeImage img = NativeImage.read(new ByteArrayInputStream(png));
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(SlimeClient.MOD_ID, name.toLowerCase(java.util.Locale.ROOT));
            Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(() -> name, img));
            return id;
        } catch (Exception ex) {
            SlimeClient.LOG.warn("Could not load a skin image", ex);
            return null;
        }
    }

    /**
     * Uploads the skin to your account, then shows it on you and puts it at the front of the library. {@code done}
     * gets null on success or the error to show (on the game thread).
     */
    public static void apply(byte[] png, boolean slimModel, String name, java.util.function.Consumer<String> done) {
        Minecraft mc = Minecraft.getInstance();
        String token = mc.getUser().getAccessToken();
        CompletableFuture.supplyAsync(() -> {
            try {
                String boundary = "----slime" + System.nanoTime();
                ByteArrayOutputStream body = new ByteArrayOutputStream();
                String head = "--" + boundary + "\r\nContent-Disposition: form-data; name=\"variant\"\r\n\r\n" + (slimModel ? "slim" : "classic") + "\r\n"
                        + "--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"skin.png\"\r\nContent-Type: image/png\r\n\r\n";
                body.write(head.getBytes(StandardCharsets.UTF_8));
                body.write(png);
                body.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
                HttpResponse<String> r = http().send(HttpRequest.newBuilder(URI.create("https://api.minecraftservices.com/minecraft/profile/skins"))
                        .timeout(java.time.Duration.ofSeconds(20)).header("Authorization", "Bearer " + token)
                        .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                        .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray())).build(), HttpResponse.BodyHandlers.ofString());
                if (r.statusCode() == 429) return "Too many skin changes – wait a minute and try again.";
                if (r.statusCode() == 401) return "Your sign-in expired – restart the game from the Slime launcher.";
                if (r.statusCode() / 100 != 2) return "Mojang refused the skin (error " + r.statusCode() + ").";
                return null;
            } catch (Exception e) {
                return "Could not reach Mojang – are you online?";
            }
        }).thenAccept(err -> mc.execute(() -> {
            if (err == null) {
                texture = register("skin_worn_" + System.currentTimeMillis(), png);
                slim = slimModel;
                remember(png, slimModel, name);
            }
            done.accept(err);
        }));
    }

    /** Puts the skin at the front of the launcher's library (same format the launcher writes). */
    private static void remember(byte[] png, boolean slimModel, String name) {
        try {
            String id = hex(MessageDigest.getInstance("SHA-1").digest(png)).substring(0, 16);
            Path d = dir();
            Files.createDirectories(d);
            Files.write(d.resolve(id + ".png"), png);
            Path index = d.resolve("library.json");
            JsonArray old = Files.exists(index) ? GSON.fromJson(Files.readString(index, StandardCharsets.UTF_8), JsonArray.class) : new JsonArray();
            JsonArray list = new JsonArray();
            JsonObject e = new JsonObject();
            String label = name;
            for (JsonElement el : old) if (el.getAsJsonObject().get("id").getAsString().equals(id) && el.getAsJsonObject().has("name")) label = el.getAsJsonObject().get("name").getAsString();
            e.addProperty("id", id);
            e.addProperty("file", id + ".png");
            e.addProperty("variant", slimModel ? "slim" : "classic");
            e.addProperty("name", label);
            e.addProperty("added", System.currentTimeMillis());
            list.add(e);
            for (JsonElement el : old) if (!el.getAsJsonObject().get("id").getAsString().equals(id) && list.size() < 24) list.add(el);
            Files.writeString(index, GSON.toJson(list), StandardCharsets.UTF_8);
        } catch (Exception ex) {
            SlimeClient.LOG.warn("Could not save the skin to the library", ex);
        }
    }

    private static String hex(byte[] b) {
        StringBuilder s = new StringBuilder();
        for (byte x : b) s.append(String.format("%02x", x));
        return s.toString();
    }

    /** Any player's current skin, by name: an entry to preview and apply (null and a message when it can't be had). */
    public static CompletableFuture<Object> fromPlayer(String name) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                if (!name.matches("[A-Za-z0-9_]{3,16}")) return "Enter a valid Minecraft name.";
                HttpResponse<String> r1 = http().send(HttpRequest.newBuilder(URI.create("https://api.mojang.com/users/profiles/minecraft/" + name)).build(), HttpResponse.BodyHandlers.ofString());
                if (r1.statusCode() != 200) return "There is no player called " + name + ".";
                JsonObject p = GSON.fromJson(r1.body(), JsonObject.class);
                HttpResponse<String> r2 = http().send(HttpRequest.newBuilder(URI.create("https://sessionserver.mojang.com/session/minecraft/profile/" + p.get("id").getAsString())).build(),
                        HttpResponse.BodyHandlers.ofString());
                JsonObject prof = GSON.fromJson(r2.body(), JsonObject.class);
                for (JsonElement el : prof.getAsJsonArray("properties")) {
                    JsonObject prop = el.getAsJsonObject();
                    if (!"textures".equals(prop.get("name").getAsString())) continue;
                    JsonObject tex = GSON.fromJson(new String(Base64.getDecoder().decode(prop.get("value").getAsString()), StandardCharsets.UTF_8), JsonObject.class)
                            .getAsJsonObject("textures");
                    if (tex == null || !tex.has("SKIN")) return p.get("name").getAsString() + " uses a default skin.";
                    JsonObject skin = tex.getAsJsonObject("SKIN");
                    boolean s = skin.has("metadata") && "slim".equals(skin.getAsJsonObject("metadata").get("model").getAsString());
                    byte[] png = http().send(HttpRequest.newBuilder(URI.create(skin.get("url").getAsString().replace("http:", "https:"))).build(),
                            HttpResponse.BodyHandlers.ofByteArray()).body();
                    return new Entry("player_" + name.toLowerCase(java.util.Locale.ROOT), p.get("name").getAsString(), s, png);
                }
                return "Could not load that player's skin.";
            } catch (Exception e) {
                return "Could not reach Mojang – are you online?";
            }
        });
    }
}
