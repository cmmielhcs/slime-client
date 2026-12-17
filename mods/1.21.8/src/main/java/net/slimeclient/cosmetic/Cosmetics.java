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
        COMPANION("companion", "companions", "Pets"), DEATH("death", "deaths", "Death"), AURA("aura", "auras", "Auras"),
        ARMOR("armor", "armors", "Armor");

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

        /** What the wardrobe lists: versions of an item are chosen on the item itself. */
        public List<Entry> shown() {
            List<Entry> out = new ArrayList<>();
            for (Entry e : entries) if (e.variantOf() == null) out.add(e);
            return out;
        }
    }

    /**
     * Mythic cosmetics are animated: {@code frames} textures played at {@code frameMs} per frame. Companions
     * also carry their model {@code kind} (slime, dragon, phoenix, wisp, blackhole). {@code set} names the pack a
     * 3D cosmetic belongs to (fallen, phoenix, chosen); {@code icon} means the wardrobe shows a rendered icon.
     */
    public record Entry(Type type, String id, String name, String rarity, int accent, Integer price, boolean glow, int frames,
                        ResourceLocation[] textures, float scale, String kind, Anim hover, boolean sheer, String set, boolean icon, int frameMs,
                        String variantOf, String version, String ownedWith) {
        public boolean owned() {
            if (variantOf != null) return type.find(variantOf).owned();
            if (SlimeNet.owns(type.key, id, rarity, price)) return true;
            if (ownedWith == null) return false;
            String[] with = ownedWith.split(":");
            for (Type t : Type.values()) {
                Entry e = t.key.equals(with[0]) ? t.find(with[1]) : null;
                if (e != null) return e.owned();
            }
            return false;
        }

        /** The item this one is a version of, or itself. */
        public Entry family() {
            return variantOf == null ? this : type.find(variantOf);
        }

        /** Every version of this item, the first being the one you buy; empty if it has only one. */
        public List<Entry> versions() {
            Entry base = family();
            List<Entry> all = new ArrayList<>();
            for (Entry e : type.entries) if (e == base || base.id.equals(e.variantOf)) all.add(e);
            return all.size() > 1 ? all : List.of();
        }

        /** Dragon pack: ice, fire, emerald or void. */
        public String flavor() {
            return variantOf == null ? "ice" : id.substring(id.lastIndexOf('_') + 1);
        }

        public boolean exclusive() {
            return "exclusive".equals(rarity);
        }

        /** A LIMITED holiday cosmetic: only in the shop while its holiday runs (catalogue "limited"). */
        public boolean limited() {
            return LIMITED.contains(type.key + ":" + id);
        }

        public boolean mythic() {
            return frames > 0;
        }

        /** Rendered wardrobe icon (textures/cosmetic/icon/<type>/<id>.png). */
        public ResourceLocation iconTexture() {
            return ResourceLocation.fromNamespaceAndPath(SlimeClient.MOD_ID, "textures/cosmetic/icon/" + type.key + "/" + id + ".png");
        }

        /** Current texture – the frame for "now" on animated cosmetics. */
        public ResourceLocation texture() {
            if (frames == 0) return textures[0];
            return textures[(int) ((System.currentTimeMillis() / frameMs) % frames)];
        }
    }

    public static final long FRAME_MS = 110;
    /** "type:id" of the LIMITED (holiday) cosmetics. */
    static final java.util.Set<String> LIMITED = new java.util.HashSet<>();

    /** What one player wears; {@code plus} marks Slime+ players (golden nametag logo). */
    public record Look(Entry cape, Entry shield, Entry wings, Entry bandana, Entry companion, Entry death, Entry aura, boolean capeOnElytra,
                       boolean companionLeft, boolean plus) {}

    public static String cape = "slime", shield = "none", wings = "none", bandana = "none", companion = "none", death = "none", aura = "none";
    public static boolean capeOnElytra = true;
    /** The companion sits/flies on the player's left instead of the right. Everyone sees the same side. */
    public static boolean companionLeft = false;
    /** Draw the shield's front design on its back too (the side you see in first person). Only affects your own view. */
    public static boolean shieldBothSides = false;
    /** Capri (the ULTRA pet) talks: her voice, speech bubble and chat lines. A switch on the pet card. */
    public static boolean capriTalks = true;
    /** The armour slot (the second anime page's armours, drawn by Anime2Fx on the six body parts). */
    public static String armor = "none";
    private static final java.util.Map<java.util.UUID, String> REMOTE_ARMOR = new java.util.concurrent.ConcurrentHashMap<>();

    public static void remoteArmor(java.util.UUID id, String armorId) {
        if (armorId == null || "none".equals(armorId)) REMOTE_ARMOR.remove(id);
        else REMOTE_ARMOR.put(id, armorId);
    }

    /** The armour a player wears: yours from the selection (if owned), everyone else's from the server; null for none. */
    public static Entry armorFor(java.util.UUID id) {
        if (id == null) return null;
        if (isLocalPlayer(id)) return localEntry(Type.ARMOR);
        String a = REMOTE_ARMOR.get(id);
        return a == null ? null : Type.ARMOR.find(a);
    }
    /** Small wings (the holiday page's size switch: 0.6 of the big ones). Everyone sees the same size. */
    public static boolean wingsSmall = false;
    public static final float WINGS_SMALL = 0.6f;
    private static final java.util.Set<java.util.UUID> SMALL_WINGS = java.util.concurrent.ConcurrentHashMap.newKeySet();

    public static void remoteWingsSmall(java.util.UUID id, boolean small) {
        if (small) SMALL_WINGS.add(id);
        else SMALL_WINGS.remove(id);
    }

    /** Wing scale of a player: yours from the setting, everyone else's from the server. */
    public static float wingScale(java.util.UUID id) {
        boolean me = net.minecraft.client.Minecraft.getInstance().player != null && net.minecraft.client.Minecraft.getInstance().player.getUUID().equals(id);
        return (me ? wingsSmall : SMALL_WINGS.contains(id)) ? WINGS_SMALL : 1f;
    }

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
                if (o.has("armor")) armor = o.get("armor").getAsString();
                if (o.has("capeOnElytra")) capeOnElytra = o.get("capeOnElytra").getAsBoolean();
                if (o.has("companionLeft")) companionLeft = o.get("companionLeft").getAsBoolean();
                if (o.has("shieldBothSides")) shieldBothSides = o.get("shieldBothSides").getAsBoolean();
                if (o.has("capriTalks")) capriTalks = o.get("capriTalks").getAsBoolean();
                if (o.has("wingsSmall")) wingsSmall = o.get("wingsSmall").getAsBoolean();
            } catch (Exception e) {
                SlimeClient.LOG.warn("Could not read cosmetic selection", e);
            }
        }
    }

    private static String text(JsonObject o, String key) {
        return o.has(key) ? o.get(key).getAsString() : null;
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
            if (o.has("limited") && o.get("limited").getAsBoolean()) LIMITED.add(type.key + ":" + id);
            int frames = o.has("frames") ? o.get("frames").getAsInt() : 0;
            // variants such as mini wings reuse the textures of their base item
            String texId = o.has("base") ? o.get("base").getAsString() : id;
            float scale = o.has("scale") ? o.get("scale").getAsFloat() : 1f;
            String base = "textures/cosmetic/" + (o.has("tex") ? o.get("tex").getAsString() : type.key + "/" + texId);
            ResourceLocation[] tex = new ResourceLocation[Math.max(1, frames)];
            if (frames == 0) tex[0] = ResourceLocation.fromNamespaceAndPath(SlimeClient.MOD_ID, base + ".png");
            else for (int k = 0; k < frames; k++) tex[k] = ResourceLocation.fromNamespaceAndPath(SlimeClient.MOD_ID, base + "/" + k + ".png");
            type.entries.add(new Entry(type, id, o.get("name").getAsString(), o.get("rarity").getAsString(), accent, price,
                    o.has("glow") && o.get("glow").getAsBoolean(), frames, tex, scale,
                    o.has("kind") ? o.get("kind").getAsString() : null, new Anim(0, 18),
                    o.has("sheer") && o.get("sheer").getAsBoolean(), o.has("set") ? o.get("set").getAsString() : null,
                    o.has("icon") && o.get("icon").getAsBoolean(), o.has("frameMs") ? o.get("frameMs").getAsInt() : (int) FRAME_MS,
                    text(o, "variantOf"), text(o, "version"), text(o, "ownedWith")));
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
        o.addProperty("armor", armor);
        o.addProperty("capeOnElytra", capeOnElytra);
        o.addProperty("companionLeft", companionLeft);
        o.addProperty("wingsSmall", wingsSmall);
        o.addProperty("shieldBothSides", shieldBothSides);
        o.addProperty("capriTalks", capriTalks);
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
            case ARMOR -> armor;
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
            case ARMOR -> armor = id;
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
            return CosmeticTint.own(localLook);
        }
        SlimeNet.Remote r = SlimeNet.remote(uuid);
        if (r == null || r.rank() == null) return null;
        return CosmeticTint.remote(uuid, new Look(Type.CAPE.find(r.cape()), Type.SHIELD.find(r.shield()), Type.WINGS.find(r.wings()),
                Type.BANDANA.find(r.bandana()), Type.COMPANION.find(r.companion()), Type.DEATH.find(r.death()), Type.AURA.find(r.aura()), r.capeOnElytra(), r.companionLeft(), r.plus()), SlimeNet.colors(uuid));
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
        tex = CosmeticTint.original(tex);
        for (Entry e : Type.SHIELD.entries) {
            if (!"shaped".equals(e.kind())) continue;
            for (ResourceLocation t : e.textures()) if (t.equals(tex)) return STYLES.get(e.id());
        }
        return null;
    }

    /** The outline of a shaped mythic shield with this texture (ShapedShield), or null for every other shield. */
    public static float[] shieldShape(ResourceLocation tex) {
        tex = CosmeticTint.original(tex);
        for (Entry e : Type.SHIELD.entries) {
            if (!"shaped".equals(e.kind())) continue;
            for (ResourceLocation t : e.textures()) if (t.equals(tex)) return OUTLINES.get(e.id());
        }
        return null;
    }

    /** True if the shield with this texture is of the given kind ("wheel", ...). */
    public static boolean shieldKind(ResourceLocation tex, String kind) {
        tex = CosmeticTint.original(tex);
        for (Entry e : Type.SHIELD.entries) {
            if (!kind.equals(e.kind())) continue;
            for (ResourceLocation t : e.textures()) if (t.equals(tex)) return true;
        }
        return false;
    }

    /** The shield cosmetic with this texture, or null. */
    public static Entry shieldByTexture(ResourceLocation tex) {
        tex = CosmeticTint.original(tex);
        for (Entry e : Type.SHIELD.entries) for (ResourceLocation t : e.textures()) if (t.equals(tex)) return e;
        return null;
    }

    /** The ULTRA shield is round: drawn with its own 3D model (BlackHoleShield) instead of the vanilla plate. */
    public static boolean roundShield(ResourceLocation tex) {
        tex = CosmeticTint.original(tex);
        for (Entry e : Type.SHIELD.entries) {
            if (!"blackhole".equals(e.kind())) continue;
            for (ResourceLocation t : e.textures()) if (t.equals(tex)) return true;
        }
        return false;
    }

    /** Owning every ULTRA item (pet, cape, shield, wings, bandana) unlocks the Chromatic nametag. */
    public static boolean ownsAllUltra() {
        for (Type t : Type.values()) for (Entry e : t.entries) if ("ultra".equals(e.rarity()) && !e.owned()) return false;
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
