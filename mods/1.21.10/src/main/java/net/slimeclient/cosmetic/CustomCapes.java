package net.slimeclient.cosmetic;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.slimeclient.SlimeClient;
import net.slimeclient.util.Anim;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Capes made by players: sent in from the launcher, approved by the owner, then sold in the shop like any other cape
 * (the maker gets theirs free). They come with the Slime account (customCapes) and their pictures are downloaded from
 * the Slime server; until a picture is there the cape shows as the Slime cape.
 */
public final class CustomCapes {
    private CustomCapes() {}

    /** Who made each player cape, by cape id. */
    private static final Map<String, String> BY = new ConcurrentHashMap<>();
    private static final Map<String, Boolean> LOADING = new ConcurrentHashMap<>();
    private static HttpClient http;

    /** The maker of a player-made cape, or null for every other cosmetic. */
    public static String by(String id) {
        return id == null ? null : BY.get(id);
    }

    /** Adds the player capes from an account answer of the Slime server to the cape list. */
    public static void onCatalog(JsonObject o) {
        if (o == null || !o.has("customCapes") || !o.get("customCapes").isJsonArray()) return;
        for (JsonElement el : o.getAsJsonArray("customCapes")) {
            try {
                JsonObject c = el.getAsJsonObject();
                String id = c.get("id").getAsString();
                if (!id.matches("[a-z0-9]{2,40}")) continue;
                if (c.has("by") && !c.get("by").isJsonNull()) BY.put(id, c.get("by").getAsString());
                if (Cosmetics.Type.CAPE.find(id) != null || LOADING.putIfAbsent(id, true) != null) continue;
                int accent = 0xFF7CFF6B;
                try {
                    accent = 0xFF000000 | Integer.parseInt(c.get("accent").getAsString().substring(1), 16);
                } catch (Exception ignored) {
                }
                Integer price = c.has("price") && !c.get("price").isJsonNull() ? c.get("price").getAsInt() : null;
                // a cape from a GIF: its frames are under each other in one picture, played at the GIF's speed
                int frames = c.has("frames") && !c.get("frames").isJsonNull() ? Math.max(0, Math.min(MAX_FRAMES, c.get("frames").getAsInt())) : 0;
                if (frames < 2) frames = 0;
                int frameMs = c.has("frameMs") && !c.get("frameMs").isJsonNull() ? Math.max(20, Math.min(1000, c.get("frameMs").getAsInt())) : (int) Cosmetics.FRAME_MS;
                // the Slime cape until the picture is downloaded, then the player's picture
                ResourceLocation[] tex = new ResourceLocation[Math.max(1, frames)];
                java.util.Arrays.fill(tex, ResourceLocation.fromNamespaceAndPath(SlimeClient.MOD_ID, "textures/cosmetic/cape/slime.png"));
                Cosmetics.Entry e = new Cosmetics.Entry(Cosmetics.Type.CAPE, id, c.get("name").getAsString(), c.get("rarity").getAsString(), accent,
                        price, false, frames, tex, 1f, null, new Anim(0, 18), false, null, false, frameMs, null, null, null);
                String path = c.has("tex") ? c.get("tex").getAsString() : null;
                Minecraft.getInstance().execute(() -> Cosmetics.Type.CAPE.entries.add(e));
                if (path != null && path.startsWith("/capes/")) download(id, path, tex);
            } catch (Exception ex) {
                SlimeClient.LOG.debug("Bad player cape", ex);
            }
        }
    }

    private static void download(String id, String path, ResourceLocation[] tex) {
        String api = System.getProperty("slimeclient.api", "");
        if (api.isEmpty()) return;
        try {
            if (http == null) http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).followRedirects(HttpClient.Redirect.NORMAL).build();
            HttpRequest req = HttpRequest.newBuilder(URI.create(api.replaceAll("/+$", "") + path)).timeout(Duration.ofSeconds(20)).GET().build();
            http.sendAsync(req, HttpResponse.BodyHandlers.ofByteArray()).thenAccept(res -> {
                if (res.statusCode() != 200) return;
                byte[][] pngs = frames(res.body(), tex.length);
                Minecraft.getInstance().execute(() -> {
                    for (int i = 0; i < pngs.length; i++) {
                        ResourceLocation t = SkinChanger.register(pngs.length == 1 ? "playercape_" + id : "playercape_" + id + "_" + i, pngs[i]);
                        if (t != null && pngs.length == 1) java.util.Arrays.fill(tex, t);
                        else if (t != null) tex[i] = t;
                    }
                });
            });
        } catch (Exception ex) {
            SlimeClient.LOG.debug("Could not download a player cape", ex);
        }
    }

    /** Most frames an animated player cape has (like the Slime server). */
    private static final int MAX_FRAMES = 48;

    /**
     * The cape textures in a downloaded picture, each with the vanilla wing shape instead of a filled block: one, or
     * for an animated cape {@code n} frames cut from the picture (frames under each other, each twice as wide as high).
     */
    private static byte[][] frames(byte[] png, int n) {
        if (n <= 1) return new byte[][] {ElytraShape.apply(png)};
        try {
            java.awt.image.BufferedImage src = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(png));
            int w = src == null ? 0 : src.getWidth(), h = w / 2;
            if (src == null || h == 0 || src.getHeight() != h * n) return new byte[][] {ElytraShape.apply(png)};
            byte[][] out = new byte[n][];
            for (int i = 0; i < n; i++) {
                java.awt.image.BufferedImage f = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_ARGB);
                f.getGraphics().drawImage(src, 0, 0, w, h, 0, i * h, w, (i + 1) * h, null);
                java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
                javax.imageio.ImageIO.write(f, "png", b);
                out[i] = ElytraShape.apply(b.toByteArray());
            }
            return out;
        } catch (Throwable t) {
            SlimeClient.LOG.debug("Bad animated player cape", t);
            return new byte[][] {ElytraShape.apply(png)};
        }
    }
}
