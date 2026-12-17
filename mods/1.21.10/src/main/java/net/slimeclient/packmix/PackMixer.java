package net.slimeclient.packmix;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.slimeclient.cosmetic.NametagFx;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * The Pack Mixer: every item's look picked from any resource pack in the resourcepacks folder. The picks are built into
 * one folder pack, "Slime Mix", which sits on top of the other packs – so the packs themselves don't even need to be on.
 * For an item it takes the pack's item textures (diamond_sword.png, bow_pulling_0.png …), its item models and item
 * definition, and everything those point to inside that pack (3D models, custom textures).
 * Pure Java plus a few Minecraft calls that are the same in every version; PackMixerScreen is the screen.
 */
public final class PackMixer {
    public static final String FOLDER = "Slime Mix", ID = "file/" + FOLDER;
    private static final String TEX = "assets/minecraft/textures/item/", MODELS = "assets/minecraft/models/item/", ITEMS = "assets/minecraft/items/";
    private static final Path FILE = net.slimeclient.platform.Platform.configDir().resolve("slimeclient-packmix.json");
    private static final Pattern REF = Pattern.compile("\"(?:([a-z0-9_.-]+):)?([a-z0-9_./-]+)\"");
    private static final Gson GSON = new Gson();

    static final String MC = "assets/minecraft/";

    /**
     * Not an item: particles, the enchant glint, HUD parts, sounds … – a group of files that is picked from one pack just
     * like an item. Match paths are below assets/minecraft/; one ending in "*" takes everything that starts with it.
     */
    public record Effect(String key, String name, String icon, String... match) {
        public String id() {
            return "fx:" + key;
        }

        boolean has(String entry) {
            if (!entry.startsWith(MC)) return false;
            String p = entry.substring(MC.length());
            for (String m : match) if (glob(p, m)) return true;
            return false;
        }
    }

    /** A path below assets/minecraft/ against a pattern: "dir/*" or "name*" = starts with, else the file (or its .mcmeta). */
    static boolean glob(String p, String m) {
        return m.endsWith("*") ? p.startsWith(m.substring(0, m.length() - 1)) : p.equals(m) || p.equals(m + ".mcmeta");
    }

    private static final Pattern ARMOR = Pattern.compile("(leather|chainmail|iron|golden|diamond|netherite|copper)_(helmet|chestplate|leggings|boots|horse_armor)");

    /**
     * What an item looks like out in the world besides its item texture – entity textures (a placed End Crystal, a bed,
     * a chest, a boat, worn armor …). Placed blocks are found by name (textures/block, models/block, blockstates).
     */
    static List<String> world(String id) {
        List<String> p = new ArrayList<>();
        switch (id) {
            case "end_crystal" -> p.add("textures/entity/end_crystal/*");
            case "armor_stand" -> p.add("textures/entity/armorstand/*");
            case "trident" -> p.add("textures/entity/trident*");
            case "shield" -> {
                p.add("textures/entity/shield/*");
                p.add("textures/entity/shield_base*");
            }
            case "arrow" -> p.add("textures/entity/projectiles/arrow.png");
            case "spectral_arrow" -> {
                p.add("textures/entity/projectiles/spectral_arrow.png");
                p.add("textures/entity/projectiles/arrow_spectral.png");
            }
            case "tipped_arrow" -> {
                p.add("textures/entity/projectiles/tipped_arrow.png");
                p.add("textures/entity/projectiles/arrow_tipped.png");
            }
            case "fishing_rod" -> {
                p.add("textures/entity/fishing_hook.png");
                p.add("textures/entity/fishing/*");
            }
            case "minecart", "chest_minecart", "furnace_minecart", "hopper_minecart", "tnt_minecart", "command_block_minecart" -> {
                p.add("textures/entity/minecart.png");
                p.add("textures/entity/minecart/*");
            }
            case "item_frame" -> p.add("textures/block/item_frame.png");
            case "glow_item_frame" -> p.add("textures/block/glow_item_frame.png");
            case "painting" -> p.add("textures/painting/*");
            case "chest" -> p.add("textures/entity/chest/normal*");
            case "trapped_chest" -> p.add("textures/entity/chest/trapped*");
            case "ender_chest" -> p.add("textures/entity/chest/ender.png");
            case "elytra" -> {
                p.add("textures/entity/equipment/wings/elytra.png");
                p.add("textures/entity/elytra.png");
            }
            case "conduit" -> p.add("textures/entity/conduit/*");
            case "bell" -> p.add("textures/entity/bell/*");
            case "enchanting_table" -> {
                p.add("textures/entity/enchanting_table_book.png");
                p.add("textures/entity/enchantment/enchanting_table_book.png");
            }
            case "shulker_box" -> p.add("textures/entity/shulker/shulker.png");
            case "turtle_helmet" -> p.add("textures/entity/equipment/humanoid/turtle_scute.png");
            default -> {
            }
        }
        if (id.endsWith("_chest_boat") || id.endsWith("_chest_raft")) p.add("textures/entity/chest_boat/" + id.substring(0, id.length() - 11) + ".png");
        else if (id.endsWith("_boat") || id.endsWith("_raft")) p.add("textures/entity/boat/" + id.substring(0, id.length() - 5) + ".png");
        if (id.endsWith("_bed")) p.add("textures/entity/bed/" + id.substring(0, id.length() - 4) + ".png");
        if (id.endsWith("_shulker_box")) p.add("textures/entity/shulker/shulker_" + id.substring(0, id.length() - 12) + ".png");
        if (id.endsWith("_hanging_sign")) p.add("textures/entity/signs/hanging/" + id.substring(0, id.length() - 13) + ".png");
        else if (id.endsWith("_sign")) p.add("textures/entity/signs/" + id.substring(0, id.length() - 5) + ".png");
        Matcher a = ARMOR.matcher(id);
        if (a.matches()) {
            String mat = a.group(1).equals("golden") ? "gold" : a.group(1);
            String layer = switch (a.group(2)) {
                case "leggings" -> "humanoid_leggings/";
                case "horse_armor" -> "horse_body/";
                default -> "humanoid/";
            };
            p.add("textures/entity/equipment/" + layer + mat + (mat.equals("leather") ? "*" : ".png"));
        }
        return p;
    }

    private static List<String[]> worldIndex;

    /** Every item's world patterns at once: {pattern, item}. */
    private static List<String[]> worldIndex() {
        if (worldIndex == null) {
            List<String[]> out = new ArrayList<>();
            for (String id : itemIds()) for (String m : world(id)) out.add(new String[] {m, id});
            worldIndex = out;
        }
        return worldIndex;
    }

    /** "textures/block/stone.png" in dir "textures/block/" → "stone" (only files right in the folder, the right kinds). */
    private static String stem(String p, String dir) {
        if (!p.startsWith(dir) || p.indexOf('/', dir.length()) >= 0) return null;
        String n = p.substring(dir.length());
        for (String ext : new String[] {".png.mcmeta", ".png", ".json"}) if (n.endsWith(ext)) return n.substring(0, n.length() - ext.length());
        return null;
    }

    /** The items a pack changes anything of: item textures and models, placed blocks, entities. */
    static Set<String> touched(Source s) {
        Set<String> out = new HashSet<>(), ids = itemIds();
        for (String e : s.entries) {
            if (!e.startsWith(MC)) continue;
            String p = e.substring(MC.length()), st, o = null;
            if ((st = stem(p, "textures/item/")) != null || (st = stem(p, "models/item/")) != null
                    || (st = stem(p, "textures/block/")) != null || (st = stem(p, "models/block/")) != null) o = owner(st);
            else if ((st = stem(p, "items/")) != null || (st = stem(p, "blockstates/")) != null) o = ids.contains(st) ? st : null;
            if (o != null) out.add(o);
            if (p.startsWith("textures/entity/") || p.startsWith("textures/painting/") || p.startsWith("textures/block/item_frame") || p.startsWith("textures/block/glow_item_frame")) {
                for (String[] w : worldIndex()) if (glob(p, w[0])) out.add(w[1]);
            }
        }
        return out;
    }

    public static final List<Effect> EFFECTS = List.of(
            new Effect("crit", "Crit Particles", "textures/particle/critical_hit.png",
                    "textures/particle/critical_hit.png", "textures/particle/enchanted_hit.png", "particles/crit.json", "particles/enchanted_hit.json"),
            new Effect("glint", "Enchant Glint", "textures/misc/enchanted_glint_item.png",
                    "textures/misc/enchanted_glint_item.png", "textures/misc/enchanted_glint_entity.png"),
            new Effect("sweep", "Sweep Attack", "textures/particle/sweep_0.png", "textures/particle/sweep_*", "particles/sweep_attack.json"),
            new Effect("explosion", "Explosions", "textures/particle/explosion_0.png", "textures/particle/explosion_*", "particles/explosion.json"),
            new Effect("totem", "Totem Particles", "textures/particle/glitter_7.png", "textures/particle/glitter_*", "particles/totem_of_undying.json"),
            new Effect("crosshair", "Crosshair", "textures/gui/sprites/hud/crosshair.png",
                    "textures/gui/sprites/hud/crosshair.png", "textures/gui/sprites/hud/crosshair_*"),
            new Effect("hotbar", "Hotbar", "textures/gui/sprites/hud/hotbar_selection.png", "textures/gui/sprites/hud/hotbar*"),
            new Effect("hearts", "Hearts", "textures/gui/sprites/hud/heart/full.png", "textures/gui/sprites/hud/heart/*"),
            new Effect("hunger", "Hunger Bar", "textures/gui/sprites/hud/food_full.png", "textures/gui/sprites/hud/food_*"),
            new Effect("xp", "XP Bar", "textures/gui/sprites/hud/experience_bar_progress.png", "textures/gui/sprites/hud/experience_bar*"),
            new Effect("inventory", "Inventory & Chests", "textures/gui/container/inventory.png", "textures/gui/container/*", "textures/gui/sprites/container/*"),
            new Effect("armor", "Armor (worn)", "textures/entity/equipment/humanoid/diamond.png", "textures/entity/equipment/*"),
            new Effect("arrows", "Arrows", "textures/entity/projectiles/arrow.png", "textures/entity/projectiles/*"),
            new Effect("fire", "Fire", "textures/block/fire_0.png", "textures/block/fire_*", "textures/block/soul_fire_*"),
            new Effect("water", "Water", "textures/block/water_still.png", "textures/block/water_*"),
            new Effect("sky", "Sky (Sun, Moon, Clouds)", "textures/environment/sun.png", "textures/environment/*"),
            new Effect("pumpkin", "Pumpkin Overlay", "textures/misc/pumpkinblur.png", "textures/misc/pumpkinblur.png"),
            new Effect("font", "Font", "textures/font/ascii.png", "font/*", "textures/font/*"),
            new Effect("panorama", "Menu Background", "textures/gui/title/background/panorama_0.png", "textures/gui/title/background/*"),
            new Effect("sounds", "Sounds", null, "sounds/*", "sounds.json"));

    public static Effect effect(String id) {
        for (Effect e : EFFECTS) if (e.id().equals(id)) return e;
        return null;
    }

    public static boolean isEffect(String id) {
        return id.startsWith("fx:");
    }

    /** The texture the game itself shows for an item / effect (for its "Default" look), or null. */
    public static String defaultTexture(String id) {
        if (!isEffect(id)) return "textures/item/" + id + ".png";
        Effect e = effect(id);
        return e == null ? null : e.icon();
    }

    /** Old (1.8-style) names in a pack → today's names, so classic PvP packs mix too. */
    private static final Map<String, String> OLD_ITEMS = Map.ofEntries(
            Map.entry("apple_golden", "golden_apple"), Map.entry("bow_standby", "bow"), Map.entry("fishing_rod_uncast", "fishing_rod"),
            Map.entry("potion_bottle_splash", "splash_potion"), Map.entry("potion_bottle_drinkable", "potion"), Map.entry("bucket_empty", "bucket"),
            Map.entry("bucket_water", "water_bucket"), Map.entry("bucket_lava", "lava_bucket"), Map.entry("beef_cooked", "cooked_beef"),
            Map.entry("porkchop_cooked", "cooked_porkchop"), Map.entry("chicken_cooked", "cooked_chicken"));

    private static String newItemName(String stem) {
        String base = stem, tail = "";
        Matcher m = Pattern.compile("^(.*?)(_pulling_\\d|_cast)$").matcher(stem);
        if (m.matches()) {
            base = m.group(1);
            tail = m.group(2);
        }
        Set<String> ids = itemIds();
        String n = OLD_ITEMS.getOrDefault(base, base);
        if (!ids.contains(n) && n.startsWith("gold_") && ids.contains("golden_" + n.substring(5))) n = "golden_" + n.substring(5);
        if (!ids.contains(n) && n.startsWith("wood_") && ids.contains("wooden_" + n.substring(5))) n = "wooden_" + n.substring(5);
        return n + tail;
    }

    /** Adds today's names for a pack's old-style files (textures/items/, the old glint, old armor layers). */
    static void addAliases(Source s) {
        for (String e : new ArrayList<>(s.entries)) {
            String p = e.startsWith(MC) ? e.substring(MC.length()) : null;
            if (p == null) continue;
            if (p.startsWith("textures/items/") && p.indexOf('/', 15) < 0 && (p.endsWith(".png") || p.endsWith(".png.mcmeta"))) {
                String stem = p.substring(15).replaceAll("\\.png(\\.mcmeta)?$", ""), ext = p.substring(15 + stem.length());
                s.alias(MC + "textures/item/" + newItemName(stem) + ext, e);
            } else if (p.startsWith("textures/blocks/") && p.indexOf('/', 16) < 0) {
                s.alias(MC + "textures/block/" + p.substring(16), e);
            } else if (p.startsWith("textures/entity/endercrystal/endercrystal")) {
                s.alias(MC + "textures/entity/end_crystal/end_crystal" + p.substring(41), e);
            } else if (p.equals("textures/misc/enchanted_item_glint.png")) {
                s.alias(MC + "textures/misc/enchanted_glint_item.png", e);
                s.alias(MC + "textures/misc/enchanted_glint_entity.png", e);
            } else if (p.startsWith("textures/models/armor/") && p.endsWith(".png")) {
                Matcher m = Pattern.compile("([a-z]+)_layer_([12])\\.png").matcher(p.substring(22));
                if (m.matches()) s.alias(MC + "textures/entity/equipment/" + (m.group(2).equals("1") ? "humanoid/" : "humanoid_leggings/") + m.group(1) + ".png", e);
            }
        }
    }

    /** A resource pack in the resourcepacks folder (a zip or a folder) and the files in it. */
    public static final class Source {
        public final String name;
        final Path path;
        final boolean zip;
        final Set<String> entries = new HashSet<>();
        /** Today's file name → the old name the pack really has it under. */
        final Map<String, String> alias = new java.util.HashMap<>();

        /** An online pack (Custom Pick): its files come straight from Modrinth's / CurseForge's CDN. */
        final RemoteZip remote;
        final String title;

        Source(String name, Path path, boolean zip) {
            this.name = name;
            this.path = path;
            this.zip = zip;
            this.remote = null;
            this.title = null;
        }

        Source(String key, RemoteZip remote, String title) {
            this.name = key;
            this.path = null;
            this.zip = false;
            this.remote = remote;
            this.title = title;
            entries.addAll(remote.names());
        }

        void alias(String now, String real) {
            if (entries.add(now)) alias.put(now, real);
        }

        byte[] read(String entry) throws IOException {
            entry = alias.getOrDefault(entry, entry);
            if (remote != null) return remote.read(entry);
            if (!zip) return Files.readAllBytes(path.resolve(entry));
            try (ZipFile z = new ZipFile(path.toFile())) {
                ZipEntry e = z.getEntry(entry);
                if (e == null) throw new IOException("missing " + entry);
                try (InputStream in = z.getInputStream(e)) {
                    return in.readAllBytes();
                }
            }
        }

        /** The pack's name without ".zip" and Minecraft's colour codes. */
        public String label() {
            return title != null ? title : name.replaceAll("(?i)\\.zip$", "").replaceAll("§.", "");
        }
    }

    /** An online pack something was picked from (Custom Pick): where its file is, and what to call it. */
    public record Online(String title, String author, String url, long size, String site) {}

    /** "online:mr:<id>" / "online:cf:<id>" → the online pack. Saved with the picks. */
    public static final Map<String, Online> online = new LinkedHashMap<>();
    private static volatile Map<String, Source> remotes = Map.of();
    /** Set when Custom Pick changed picks: the editor then offers to build. */
    public static volatile boolean changed;

    public static boolean isOnline(String pack) {
        return pack != null && pack.startsWith("online:");
    }

    /** A pack's name to show: the online pack's title (and site), or the file name without ".zip" and colour codes. */
    public static String label(String pack) {
        Online o = online.get(pack);
        if (o != null) return o.title() + " · " + o.site();
        return pack.replaceAll("(?i)\\.zip$", "").replaceAll("§.", "");
    }

    /** Opens an online pack (its directory comes from the disk cache once it was looked at). Blocking. */
    static Source openRemote(String key, Online o) throws IOException {
        Source s = new Source(key, RemoteZip.open(o.url(), o.size()), o.title());
        addAliases(s);
        return s;
    }

    /** One pack's look of one item. The preview (first frame of its texture) loads in the background. */
    public static final class Variant {
        public final Source source;
        public final String item;
        volatile int[] px;
        volatile int w, h;
        volatile boolean loading, failed;
        /** The uploaded preview texture (an Identifier / ResourceLocation), made on the render thread. */
        public Object tex;
        public int texW, texH;

        Variant(Source source, String item) {
            this.source = source;
            this.item = item;
        }

        /** The preview texture, or null while it loads (or when the pack only has a model without a texture). */
        public Object preview() {
            if (tex != null) return tex;
            ensureUpload();
            if (px != null) {
                if (NametagFx.upload == null) return null;
                tex = NametagFx.upload.apply(new NametagFx.Sheet(px, w, h, w, h, 1, 1, 1, w));
                texW = w;
                texH = h;
                PREVIEWS.add(this);
                px = null;
                return tex;
            }
            if (!loading && !failed) {
                loading = true;
                CompletableFuture.runAsync(this::load);
            }
            return null;
        }

        private void load() {
            try {
                String file = previewFile();
                if (file == null) {
                    failed = true;
                    return;
                }
                BufferedImage img = ImageIO.read(new ByteArrayInputStream(source.read(file)));
                if (img == null) {
                    failed = true;
                    return;
                }
                int fw = img.getWidth(), fh = Math.min(img.getHeight(), fw); // animated: the first frame
                w = fw;
                h = fh;
                px = img.getRGB(0, 0, fw, fh, null, 0, fw);
            } catch (Throwable t) {
                failed = true;
            } finally {
                loading = false;
            }
        }

        private String previewFile() throws IOException {
            return PackMixer.previewFile(source, item);
        }
    }

    /** The item's own texture in a pack, or else the first texture its model points to. */
    static String previewFile(Source source, String item) throws IOException {
        {
            if (isEffect(item)) {
                Effect e = effect(item);
                if (e == null) return null;
                if (e.icon() != null && source.entries.contains(MC + e.icon())) return MC + e.icon();
                return source.entries.stream().filter(x -> x.endsWith(".png") && e.has(x)).sorted().findFirst().orElse(null);
            }
            if (source.entries.contains(TEX + item + ".png")) return TEX + item + ".png";
            for (String json : new String[] {MODELS + item + ".json", ITEMS + item + ".json"}) {
                if (!source.entries.contains(json)) continue;
                Matcher m = REF.matcher(new String(source.read(json), StandardCharsets.UTF_8));
                while (m.find()) {
                    String t = "assets/" + (m.group(1) == null ? "minecraft" : m.group(1)) + "/textures/" + m.group(2) + ".png";
                    if (source.entries.contains(t)) return t;
                }
            }
            // only the placed block / the entity changes: its texture
            String block = MC + "textures/block/" + item + ".png";
            if (source.entries.contains(block)) return block;
            return filesFor(source, item).stream().filter(x -> x.endsWith(".png")).findFirst().orElse(null);
        }
    }

    private static final List<Variant> PREVIEWS = new ArrayList<>();
    private static volatile List<Source> sources = List.of();
    private static volatile Map<String, List<Variant>> byItem = Map.of();
    /** Item (its id path, e.g. "diamond_sword") → the pack it comes from. */
    public static final Map<String, String> choice = new LinkedHashMap<>();
    private static Set<String> itemIds;
    public static volatile boolean scanning;
    private static boolean loaded;

    private PackMixer() {
    }

    /** Texture uploads come from NametagRenderer's static setup, which runs once that class is first used. */
    public static void ensureUpload() {
        if (NametagFx.upload == null) net.slimeclient.cosmetic.NametagRenderer.time();
    }

    public static Path packsDir() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("resourcepacks");
    }

    /** Opens the resourcepacks folder in the system's file browser. */
    public static void openFolder() {
        try {
            Path dir = packsDir();
            Files.createDirectories(dir);
            String os = System.getProperty("os.name", "").toLowerCase();
            String[] cmd = os.contains("win") ? new String[] {"explorer", dir.toString()} : os.contains("mac") ? new String[] {"open", dir.toString()} : new String[] {"xdg-open", dir.toString()};
            new ProcessBuilder(cmd).start();
        } catch (Throwable ignored) {
        }
    }

    public static List<Source> sources() {
        return sources;
    }

    /** Items that at least one pack changes, in the game's item order. */
    public static Map<String, List<Variant>> items() {
        return byItem;
    }

    static Set<String> itemIdSet() {
        return itemIds();
    }

    private static Set<String> itemIds() {
        if (itemIds == null) {
            Set<String> ids = new LinkedHashSet<>();
            for (var item : BuiltInRegistries.ITEM) {
                var key = BuiltInRegistries.ITEM.getKey(item);
                if (key != null && "minecraft".equals(key.getNamespace())) ids.add(key.getPath());
            }
            ids.remove("air");
            itemIds = ids;
        }
        return itemIds;
    }

    /** The item a texture / model file belongs to: "bow_pulling_0" → bow, "diamond_sword" → diamond_sword. */
    static String owner(String name) {
        Set<String> ids = itemIds();
        String n = name;
        while (true) {
            if (ids.contains(n)) return n;
            int i = n.lastIndexOf('_');
            if (i <= 0) return null;
            n = n.substring(0, i);
        }
    }

    // ---------------------------------------------------------------- scanning
    /** Reads the resourcepacks folder again (in the background). */
    public static CompletableFuture<Void> scan() {
        load();
        scanning = true;
        return CompletableFuture.runAsync(() -> {
            List<Source> found = new ArrayList<>();
            Path dir = packsDir();
            try (Stream<Path> list = Files.exists(dir) ? Files.list(dir) : Stream.empty()) {
                for (Path p : list.sorted(Comparator.comparing(x -> x.getFileName().toString().toLowerCase())).toList()) {
                    String name = p.getFileName().toString();
                    if (name.equals(FOLDER)) continue;
                    try {
                        if (Files.isDirectory(p) && Files.exists(p.resolve("pack.mcmeta"))) {
                            Source s = new Source(name, p, false);
                            try (Stream<Path> walk = Files.walk(p.resolve("assets"))) {
                                walk.filter(Files::isRegularFile).forEach(f -> s.entries.add(p.relativize(f).toString().replace('\\', '/')));
                            } catch (IOException ignored) {
                            }
                            found.add(s);
                        } else if (name.toLowerCase().endsWith(".zip")) {
                            Source s = new Source(name, p, true);
                            try (ZipFile z = new ZipFile(p.toFile())) {
                                z.stream().filter(e -> !e.isDirectory()).forEach(e -> s.entries.add(e.getName()));
                            }
                            found.add(s);
                        }
                    } catch (Throwable ignored) {
                        // a broken pack: left out
                    }
                }
            } catch (IOException ignored) {
            }
            for (Source s : found) addAliases(s);
            // the online packs something is picked from (Custom Pick)
            Map<String, Source> rem = new LinkedHashMap<>();
            for (String key : new LinkedHashSet<>(choice.values())) {
                Online o = online.get(key);
                if (o == null) continue;
                Source old = remotes.get(key);
                try {
                    rem.put(key, old != null ? old : openRemote(key, o));
                } catch (Throwable ignored) {
                    // offline: the pick stays, it is built once the pack can be read again
                }
            }
            Map<String, List<Variant>> map = new LinkedHashMap<>();
            // effects first: few, and easy to miss below hundreds of items
            for (Effect e : EFFECTS) {
                for (Source s : found) {
                    if (s.entries.stream().anyMatch(e::has)) map.computeIfAbsent(e.id(), k -> new ArrayList<>()).add(new Variant(s, e.id()));
                }
            }
            List<Set<String>> touched = new ArrayList<>();
            for (Source s : found) touched.add(touched(s));
            for (String id : itemIds()) {
                for (int i = 0; i < found.size(); i++) {
                    if (touched.get(i).contains(id)) map.computeIfAbsent(id, k -> new ArrayList<>()).add(new Variant(found.get(i), id));
                }
            }
            // an online pick shows up with the item, as one more look to choose from
            for (var c : choice.entrySet()) {
                Source s = rem.get(c.getValue());
                if (s != null) map.computeIfAbsent(c.getKey(), k -> new ArrayList<>()).add(0, new Variant(s, c.getKey()));
            }
            remotes = rem;
            sources = found;
            byItem = map;
        }).whenComplete((v, t) -> scanning = false);
    }

    /** Frees the preview textures (when the screen closes). */
    public static void releasePreviews() {
        for (Variant v : PREVIEWS) {
            if (v.tex != null && NametagFx.release != null) NametagFx.release.accept(v.tex);
            v.tex = null;
        }
        PREVIEWS.clear();
    }

    // ---------------------------------------------------------------- picks
    public static void load() {
        if (loaded) return;
        loaded = true;
        try {
            if (!Files.exists(FILE)) return;
            JsonObject o = GSON.fromJson(Files.readString(FILE, StandardCharsets.UTF_8), JsonObject.class);
            if (o != null && o.has("choices")) for (var e : o.getAsJsonObject("choices").entrySet()) choice.put(e.getKey(), e.getValue().getAsString());
            if (o != null && o.has("online")) {
                for (var e : o.getAsJsonObject("online").entrySet()) {
                    JsonObject p = e.getValue().getAsJsonObject();
                    online.put(e.getKey(), new Online(p.get("title").getAsString(), p.has("author") ? p.get("author").getAsString() : "",
                            p.get("url").getAsString(), p.get("size").getAsLong(), p.has("site") ? p.get("site").getAsString() : ""));
                }
            }
        } catch (Throwable ignored) {
        }
    }

    public static void save() {
        try {
            JsonObject o = new JsonObject(), c = new JsonObject(), on = new JsonObject();
            choice.forEach(c::addProperty);
            o.add("choices", c);
            // online packs nothing is picked from any more are dropped
            online.keySet().retainAll(new HashSet<>(choice.values()));
            online.forEach((k, v) -> {
                JsonObject p = new JsonObject();
                p.addProperty("title", v.title());
                p.addProperty("author", v.author());
                p.addProperty("url", v.url());
                p.addProperty("size", v.size());
                p.addProperty("site", v.site());
                on.add(k, p);
            });
            o.add("online", on);
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, GSON.toJson(o), StandardCharsets.UTF_8);
        } catch (IOException ignored) {
        }
    }

    /** Takes every item a pack changes from that pack. */
    public static int useForAll(Source s) {
        int n = 0;
        for (var e : byItem.entrySet()) {
            for (Variant v : e.getValue()) {
                if (v.source == s) {
                    choice.put(e.getKey(), s.name);
                    n++;
                }
            }
        }
        save();
        return n;
    }

    // ---------------------------------------------------------------- building
    /** Writes the "Slime Mix" pack from the picks (packs that are gone are skipped). Returns how many items it holds. */
    public static int build() throws IOException {
        Path out = packsDir().resolve(FOLDER);
        deleteTree(out);
        Files.createDirectories(out);
        return write("§aSlime Client §7· Pack Mixer", (f, bytes) -> {
            Path dest = out.resolve(f);
            if (!dest.normalize().startsWith(out)) return;
            Files.createDirectories(dest.getParent());
            Files.write(dest, bytes);
        });
    }

    private interface Sink {
        void put(String file, byte[] bytes) throws IOException;
    }

    /**
     * Saves the mix as a normal resource pack zip ("Slime Mix - <name>.zip") in the Downloads folder (or the
     * resourcepacks folder when there is none): to keep, share or use without Slime Client. Returns the file.
     */
    public static Path export(String name) throws IOException {
        String clean = (name == null || name.isBlank() ? "Mix" : name.trim()).replaceAll("[\\\\/:*?\"<>|]", "_");
        Path downloads = Path.of(System.getProperty("user.home"), "Downloads");
        Path dir = Files.isDirectory(downloads) ? downloads : packsDir();
        Files.createDirectories(dir);
        Path file = dir.resolve("Slime Mix - " + clean + ".zip");
        for (int i = 2; Files.exists(file); i++) file = dir.resolve("Slime Mix - " + clean + " (" + i + ").zip");
        Path part = file.resolveSibling(file.getFileName() + ".part");
        Set<String> seen = new HashSet<>();
        try (java.util.zip.ZipOutputStream z = new java.util.zip.ZipOutputStream(Files.newOutputStream(part))) {
            write("§a" + clean + " §7· made with Slime Client's Pack Mixer", (f, bytes) -> {
                if (f.contains("..") || !seen.add(f)) return;
                z.putNextEntry(new ZipEntry(f));
                z.write(bytes);
                z.closeEntry();
            });
        }
        Files.move(part, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        return file;
    }

    /** Shows a file in the system's file browser (selected). */
    public static void reveal(Path file) {
        try {
            String os = System.getProperty("os.name", "").toLowerCase();
            String[] cmd = os.contains("win") ? new String[] {"explorer", "/select," + file} : os.contains("mac") ? new String[] {"open", "-R", file.toString()} : new String[] {"xdg-open", file.getParent().toString()};
            new ProcessBuilder(cmd).start();
        } catch (Throwable ignored) {
        }
    }

    /** The mix's files (pack.mcmeta, icon, every pick's files) to a sink. Returns how many picks it holds. */
    private static int write(String description, Sink out) throws IOException {
        out.put("pack.mcmeta", ("""
                {
                  "pack": {
                    "description": "%s",
                    "pack_format": 46,
                    "supported_formats": [46, 1000],
                    "min_format": 46,
                    "max_format": 1000
                  }
                }
                """.formatted(description.replace("\\", "").replace("\"", "'"))).getBytes(StandardCharsets.UTF_8));
        try (InputStream icon = PackMixer.class.getResourceAsStream("/assets/slimeclient/icon.png")) {
            if (icon != null) out.put("pack.png", icon.readAllBytes());
        } catch (Throwable ignored) {
        }
        int items = 0;
        for (var e : choice.entrySet()) {
            Source s = sources.stream().filter(x -> x.name.equals(e.getValue())).findFirst().orElse(null);
            if (s == null) s = remotes.get(e.getValue());
            if (s == null && online.containsKey(e.getValue())) {
                try {
                    s = openRemote(e.getValue(), online.get(e.getValue()));
                } catch (IOException x) {
                    continue; // offline: built next time
                }
            }
            if (s == null) continue;
            Set<String> files = filesFor(s, e.getKey());
            if (files.isEmpty()) continue;
            items++;
            for (String f : files) out.put(f, s.read(f));
        }
        return items;
    }

    // ---------------------------------------------------------------- presets
    private static final Path PRESETS = net.slimeclient.platform.Platform.configDir().resolve("slimeclient-packmix-presets");

    /** The saved presets' names, A–Z. */
    public static List<String> presets() {
        List<String> out = new ArrayList<>();
        try (Stream<Path> list = Files.exists(PRESETS) ? Files.list(PRESETS) : Stream.empty()) {
            list.map(p -> p.getFileName().toString()).filter(n -> n.endsWith(".json")).map(n -> n.substring(0, n.length() - 5))
                    .sorted(String.CASE_INSENSITIVE_ORDER).forEach(out::add);
        } catch (IOException ignored) {
        }
        return out;
    }

    private static Path presetFile(String name) {
        return PRESETS.resolve(name.trim().replaceAll("[\\\\/:*?\"<>|]", "_") + ".json");
    }

    /** Saves the current picks (and the online packs they come from) under a name. */
    public static void savePreset(String name) throws IOException {
        JsonObject o = new JsonObject(), c = new JsonObject(), on = new JsonObject();
        choice.forEach(c::addProperty);
        o.add("choices", c);
        for (String key : new HashSet<>(choice.values())) {
            Online v = online.get(key);
            if (v == null) continue;
            JsonObject p = new JsonObject();
            p.addProperty("title", v.title());
            p.addProperty("author", v.author());
            p.addProperty("url", v.url());
            p.addProperty("size", v.size());
            p.addProperty("site", v.site());
            on.add(key, p);
        }
        o.add("online", on);
        Files.createDirectories(PRESETS);
        Files.writeString(presetFile(name), GSON.toJson(o), StandardCharsets.UTF_8);
    }

    /** Puts a preset's picks in place of the current ones. Returns how many picks it has. */
    public static int loadPreset(String name) throws IOException {
        JsonObject o = GSON.fromJson(Files.readString(presetFile(name), StandardCharsets.UTF_8), JsonObject.class);
        choice.clear();
        if (o.has("online")) for (var e : o.getAsJsonObject("online").entrySet()) {
            JsonObject p = e.getValue().getAsJsonObject();
            online.put(e.getKey(), new Online(p.get("title").getAsString(), p.has("author") ? p.get("author").getAsString() : "",
                    p.get("url").getAsString(), p.get("size").getAsLong(), p.has("site") ? p.get("site").getAsString() : ""));
        }
        if (o.has("choices")) for (var e : o.getAsJsonObject("choices").entrySet()) choice.put(e.getKey(), e.getValue().getAsString());
        save();
        return choice.size();
    }

    public static void deletePreset(String name) {
        try {
            Files.deleteIfExists(presetFile(name));
        } catch (IOException ignored) {
        }
    }

    /** An item's files in a pack: its textures, models and definition, and what those point to inside the pack. */
    static Set<String> filesFor(Source s, String item) throws IOException {
        Set<String> files = new LinkedHashSet<>();
        if (isEffect(item)) {
            Effect e = effect(item);
            if (e != null) s.entries.stream().filter(e::has).sorted().forEach(files::add);
            return files;
        }
        // the item, the block it places, the entity it is out in the world
        List<String> world = world(item);
        for (String f : s.entries) {
            if (!f.startsWith(MC)) continue;
            String p = f.substring(MC.length()), st;
            if ((st = stem(p, "textures/item/")) != null || (st = stem(p, "textures/block/")) != null) {
                if (!p.endsWith(".json") && item.equals(owner(st))) files.add(f);
            } else if ((st = stem(p, "models/item/")) != null || (st = stem(p, "models/block/")) != null) {
                if (p.endsWith(".json") && item.equals(owner(st))) files.add(f);
            } else if ((st = stem(p, "items/")) != null || (st = stem(p, "blockstates/")) != null) {
                if (p.endsWith(".json") && item.equals(st)) files.add(f);
            }
            for (String w : world) if (glob(p, w)) files.add(f);
        }
        // follow the JSON files: models they use, textures they paint with
        Deque<String> todo = new ArrayDeque<>();
        for (String f : files) if (f.endsWith(".json")) todo.add(f);
        while (!todo.isEmpty()) {
            Matcher m = REF.matcher(new String(s.read(todo.poll()), StandardCharsets.UTF_8));
            while (m.find()) {
                String ns = m.group(1) == null ? "minecraft" : m.group(1), p = m.group(2);
                String tex = "assets/" + ns + "/textures/" + p + ".png", model = "assets/" + ns + "/models/" + p + ".json";
                if (s.entries.contains(tex) && files.add(tex) && s.entries.contains(tex + ".mcmeta")) files.add(tex + ".mcmeta");
                if (s.entries.contains(model) && files.add(model)) todo.add(model);
            }
        }
        return files;
    }

    private static void deleteTree(Path p) throws IOException {
        if (!Files.exists(p)) return;
        try (Stream<Path> walk = Files.walk(p)) {
            for (Path f : walk.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(f);
        }
    }

    /** Puts "Slime Mix" on top of the packs (or takes it off) and reloads the textures. */
    public static void activate(boolean on) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            var repo = mc.getResourcePackRepository();
            repo.reload();
            List<String> sel = new ArrayList<>(repo.getSelectedIds());
            boolean had = sel.remove(ID);
            if (on && repo.getAvailableIds().contains(ID)) sel.add(ID);
            if (!on && !had) return;
            repo.setSelected(sel);
            mc.options.updateResourcePacks(repo);
            // the same selection as before: the pack's files changed, so reload anyway
            if (on && had) mc.reloadResourcePacks();
        });
    }

    public static boolean active() {
        return Minecraft.getInstance().options.resourcePacks.contains(ID);
    }
}
