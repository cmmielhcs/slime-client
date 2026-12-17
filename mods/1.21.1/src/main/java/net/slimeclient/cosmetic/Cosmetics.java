package net.slimeclient.cosmetic;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.slimeclient.SlimeClient;
import net.slimeclient.net.SlimeNet;
import net.slimeclient.util.Anim;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Cosmetic catalogue, the player's selection and what other Slime Client players wear. The selection
 * file (config/slimeclient-cosmetics.json) is shared with the launcher so choices stay in sync.
 */
public final class Cosmetics {
    public enum Type {
        CAPE("cape", "capes", "Capes"), SHIELD("shield", "shields", "Shields"),
        WINGS("wings", "wings", "Wings"), BANDANA("bandana", "bandanas", "Bandanas"),
        COMPANION("companion", "companions", "Pets"), DEATH("death", "deaths", "Death"),
        AURA("aura", "auras", "Aura");

        public final String key, plural, label;
        public final List<Entry> entries = new ArrayList<>();

        Type(String key, String plural, String label) {
            this.key = key;
            this.plural = plural;
            this.label = label;
        }

        public Entry find(String id) {
            for (Entry e : entries) if (e.id().equals(id)) return e;
            return null;
        }
    }

    /**
     * Mythic cosmetics are animated: {@code frames} textures played at FRAME_MS per frame. Companions
     * also carry their model {@code kind} (slime, dragon, phoenix, wisp, blackhole).
     */
    public record Entry(Type type, String id, String name, String rarity, int accent, Integer price, boolean glow, int frames,
                        ResourceLocation[] textures, float scale, String kind, Anim hover, boolean sheer, String set) {
        public boolean owned() {
            return SlimeNet.owns(type.key, id, rarity, price);
        }

        public boolean exclusive() {
            return "exclusive".equals(rarity);
        }

        public boolean mythic() {
            return frames > 0;
        }

        /** Current texture – the frame for "now" on animated cosmetics. */
        public ResourceLocation texture() {
            if (frames == 0) return textures[0];
            return textures[(int) ((System.currentTimeMillis() / FRAME_MS) % frames)];
        }
    }

    public static final long FRAME_MS = 110;

    /** What one player wears; {@code plus} marks Slime+ players (golden nametag logo). */
    public record Look(Entry cape, Entry shield, Entry wings, Entry bandana, Entry companion, Entry death, Entry aura, boolean capeOnElytra,
                       boolean companionLeft, boolean plus) {}

    public static String cape = "slime", shield = "none", wings = "none", bandana = "none", companion = "none", death = "none", aura = "none";
    public static boolean capeOnElytra = true;
    /** The companion sits/flies on the player's left instead of the right. Everyone sees the same side. */
    public static boolean companionLeft = false;
    /** Draw the shield's front design on its back too (the side you see in first person). Only affects your own view. */
    public static boolean shieldBothSides = false;

    /** Entity whose item is currently being rendered (set by ItemRendererMixin). */
    public static LivingEntity renderingHolder;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = net.slimeclient.platform.Platform.configDir().resolve("slimeclient-cosmetics.json");
    public static final ResourceLocation BADGE = ResourceLocation.fromNamespaceAndPath(SlimeClient.MOD_ID, "textures/badge/slime.png");
    public static final ResourceLocation BADGE_PLUS = ResourceLocation.fromNamespaceAndPath(SlimeClient.MOD_ID, "textures/badge/plus.png");

    private Cosmetics() {}

    public static void load() {
        try (InputStream in = Cosmetics.class.getResourceAsStream("/assets/slimeclient/cosmetics.json")) {
            JsonObject root = GSON.fromJson(new InputStreamReader(in, StandardCharsets.UTF_8), JsonObject.class);
            for (Type t : Type.values()) read(root, t);
        } catch (Exception e) {
            SlimeClient.LOG.error("Could not load cosmetics catalogue", e);
        }
        if (Files.exists(FILE)) {
            try {
                JsonObject o = GSON.fromJson(Files.readString(FILE, StandardCharsets.UTF_8), JsonObject.class);
                if (o.has("cape")) cape = o.get("cape").getAsString();
                if (o.has("shield")) shield = o.get("shield").getAsString();
                if (o.has("wings")) wings = o.get("wings").getAsString();
                if (o.has("bandana")) bandana = o.get("bandana").getAsString();
                if (o.has("companion")) companion = o.get("companion").getAsString();
                if (o.has("death")) death = o.get("death").getAsString();
                if (o.has("aura")) aura = o.get("aura").getAsString();
                if (o.has("capeOnElytra")) capeOnElytra = o.get("capeOnElytra").getAsBoolean();
                if (o.has("companionLeft")) companionLeft = o.get("companionLeft").getAsBoolean();
                if (o.has("shieldBothSides")) shieldBothSides = o.get("shieldBothSides").getAsBoolean();
            } catch (Exception e) {
                SlimeClient.LOG.warn("Could not read cosmetic selection", e);
            }
        }
    }

    private static void read(JsonObject root, Type type) {
        if (!root.has(type.plural)) return;
        for (JsonElement el : root.getAsJsonArray(type.plural)) {
            JsonObject o = el.getAsJsonObject();
            int accent = 0xFF000000 | Integer.parseInt(o.get("accent").getAsString().substring(1), 16);
            Integer price = o.has("price") && !o.get("price").isJsonNull() ? o.get("price").getAsInt() : null;
            String id = o.get("id").getAsString();
            if (o.has("outline")) {
                var pts = o.getAsJsonArray("outline");
                float[] outline = new float[pts.size() * 2];
                for (int i = 0; i < pts.size(); i++) {
                    outline[i * 2] = pts.get(i).getAsJsonArray().get(0).getAsFloat();
                    outline[i * 2 + 1] = pts.get(i).getAsJsonArray().get(1).getAsFloat();
                }
                OUTLINES.put(id, outline);
                if (o.has("style")) STYLES.put(id, o.get("style").getAsString());
            }
            int frames = o.has("frames") ? o.get("frames").getAsInt() : 0;
            // variants such as mini wings reuse the textures of their base item
            String texId = o.has("base") ? o.get("base").getAsString() : id;
            float scale = o.has("scale") ? o.get("scale").getAsFloat() : 1f;
            String base = "textures/cosmetic/" + type.key + "/" + texId;
            ResourceLocation[] tex = new ResourceLocation[Math.max(1, frames)];
            if (frames == 0) tex[0] = ResourceLocation.fromNamespaceAndPath(SlimeClient.MOD_ID, base + ".png");
            else for (int k = 0; k < frames; k++) tex[k] = ResourceLocation.fromNamespaceAndPath(SlimeClient.MOD_ID, base + "/" + k + ".png");
            type.entries.add(new Entry(type, id, o.get("name").getAsString(), o.get("rarity").getAsString(), accent, price,
                    o.has("glow") && o.get("glow").getAsBoolean(), frames, tex, scale,
                    o.has("kind") ? o.get("kind").getAsString() : null, new Anim(0, 18),
                    o.has("sheer") && o.get("sheer").getAsBoolean(), o.has("set") ? o.get("set").getAsString() : null));
        }
    }

    public static void save() {
        JsonObject o = new JsonObject();
        o.addProperty("cape", cape);
        o.addProperty("shield", shield);
        o.addProperty("wings", wings);
        o.addProperty("bandana", bandana);
        o.addProperty("companion", companion);
        o.addProperty("death", death);
        o.addProperty("aura", aura);
        o.addProperty("capeOnElytra", capeOnElytra);
        o.addProperty("companionLeft", companionLeft);
        o.addProperty("shieldBothSides", shieldBothSides);
        try {
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, GSON.toJson(o), StandardCharsets.UTF_8);
        } catch (Exception e) {
            SlimeClient.LOG.warn("Could not save cosmetic selection", e);
        }
    }

    /** Saves locally and tells the Slime server, so other players see the change. */
    public static void commit() {
        invalidate();
        save();
        SlimeNet.equip(cape, shield, wings, bandana, companion, death, aura, capeOnElytra, companionLeft);
    }

    public static String selected(Type t) {
        return switch (t) {
            case CAPE -> cape;
            case SHIELD -> shield;
            case WINGS -> wings;
            case BANDANA -> bandana;
            case COMPANION -> companion;
            case DEATH -> death;
            case AURA -> aura;
        };
    }

    public static void select(Type t, String id) {
        switch (t) {
            case CAPE -> cape = id;
            case SHIELD -> shield = id;
            case WINGS -> wings = id;
            case BANDANA -> bandana = id;
            case COMPANION -> companion = id;
            case DEATH -> death = id;
            case AURA -> aura = id;
        }
        commit();
    }

    /** The local selection, ignoring anything the account does not own. */
    private static Entry localEntry(Type t) {
        Entry e = t.find(selected(t));
        return e != null && e.owned() ? e : null;
    }

    private static Look localLook;
    private static long localLookAt;

    public static Look lookFor(UUID uuid) {
        if (uuid == null) return null;
        if (isLocalPlayer(uuid)) {
            long now = System.currentTimeMillis();
            if (localLook == null || now - localLookAt > 250) {
                localLook = new Look(localEntry(Type.CAPE), localEntry(Type.SHIELD), localEntry(Type.WINGS),
                        localEntry(Type.BANDANA), localEntry(Type.COMPANION), localEntry(Type.DEATH), localEntry(Type.AURA), capeOnElytra, companionLeft, SlimeNet.account.plus());
                localLookAt = now;
            }
            return localLook;
        }
        SlimeNet.Remote r = SlimeNet.remote(uuid);
        if (r == null || r.rank() == null) return null;
        return new Look(Type.CAPE.find(r.cape()), Type.SHIELD.find(r.shield()), Type.WINGS.find(r.wings()),
                Type.BANDANA.find(r.bandana()), Type.COMPANION.find(r.companion()), Type.DEATH.find(r.death()), Type.AURA.find(r.aura()), r.capeOnElytra(), r.companionLeft(), r.plus());
    }

    /** Selection changed in this session: drop the cached local look. */
    public static void invalidate() {
        localLook = null;
    }

    /** Custom shield texture for the given holder, or null to use vanilla rendering. */
    public static ResourceLocation shieldFor(LivingEntity holder) {
        Minecraft mc = Minecraft.getInstance();
        UUID id = holder instanceof Player p ? p.getUUID() : holder == null && mc.player != null ? mc.player.getUUID() : null;
        Look look = lookFor(id);
        return look == null || look.shield() == null ? null : look.shield().texture();
    }

    /** Outlines of the shaped shields (catalogue field "outline"), by cosmetic id. */
    private static final java.util.Map<String, float[]> OUTLINES = new java.util.HashMap<>();

    /** Style of a shaped shield ("thunder", "bones": which 3D parts ShapedShield adds), by cosmetic id. */
    private static final java.util.Map<String, String> STYLES = new java.util.HashMap<>();

    public static String shieldStyle(ResourceLocation tex) {
        for (Entry e : Type.SHIELD.entries) {
            if (!"shaped".equals(e.kind())) continue;
            for (ResourceLocation t : e.textures()) if (t.equals(tex)) return STYLES.get(e.id());
        }
        return null;
    }

    /** The outline of a shaped mythic shield with this texture (ShapedShield), or null for every other shield. */
    public static float[] shieldShape(ResourceLocation tex) {
        for (Entry e : Type.SHIELD.entries) {
            if (!"shaped".equals(e.kind())) continue;
            for (ResourceLocation t : e.textures()) if (t.equals(tex)) return OUTLINES.get(e.id());
        }
        return null;
    }

    /** The shield cosmetic drawn with this texture (any frame), or null. */
    public static Entry shieldEntry(ResourceLocation tex) {
        for (Entry e : Type.SHIELD.entries) for (ResourceLocation t : e.textures()) if (t.equals(tex)) return e;
        return null;
    }

    /** True if the shield with this texture is of the given kind ("wheel", ...). */
    public static boolean shieldKind(ResourceLocation tex, String kind) {
        for (Entry e : Type.SHIELD.entries) {
            if (!kind.equals(e.kind())) continue;
            for (ResourceLocation t : e.textures()) if (t.equals(tex)) return true;
        }
        return false;
    }

    /** The ULTRA shield is round: drawn with its own 3D model (BlackHoleShield) instead of the vanilla plate. */
    public static boolean roundShield(ResourceLocation tex) {
        for (Entry e : Type.SHIELD.entries) {
            if (!"blackhole".equals(e.kind())) continue;
            for (ResourceLocation t : e.textures()) if (t.equals(tex)) return true;
        }
        return false;
    }

    /** The five original ULTRA items; owning them all unlocks the Chromatic nametag (later ULTRA items do not count). */
    private static final String[][] CHROMATIC = {{"cape", "singularity"}, {"shield", "eventhorizon"}, {"wings", "devil"},
            {"bandana", "horizon"}, {"companion", "blackhole"}};

    public static boolean ownsAllUltra() {
        for (String[] k : CHROMATIC) {
            for (Type t : Type.values()) {
                if (!t.key.equals(k[0])) continue;
                Entry e = t.find(k[1]);
                if (e != null && !e.owned()) return false;
            }
        }
        return true;
    }

    public static boolean isLocalPlayer(UUID uuid) {
        Minecraft mc = Minecraft.getInstance();
        return uuid != null && uuid.equals(mc.getGameProfile().getId());
    }

    public static int rarityColor(String rarity) {
        return switch (rarity) {
            case "ultra" -> 0xFFFF3B5C;
            case "mythic" -> 0xFFFF4DD8;
            case "exclusive" -> 0xFFFFC94D;
            case "legendary" -> 0xFFFF9F43;
            case "epic" -> 0xFFC77DFF;
            case "rare" -> 0xFF4DB8FF;
            default -> 0xFFB0B8B3;
        };
    }
}
