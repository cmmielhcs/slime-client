package net.slimeclient.world;

import net.minecraft.client.Minecraft;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.flat.FlatLayerInfo;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Slime Worlds: singleplayer worlds made for a purpose – a void world, a flat world of the block you pick, or a
 * texture pack test world: a showroom of everything you see in PvP (armour on stands, chests full of weapons, pearls,
 * gapples, crystals, anchors, potions…, the blocks you fight on, dummies to hit) and a full kit in your inventory.
 * The world is generated flat; the showroom is built with commands right after you join (cheats are on in these
 * worlds). Identical in every mod project apart from the creation call.
 */
public final class SlimeWorlds {
    private SlimeWorlds() {}

    public enum Kind { VOID, FLAT, PACK_TEST }

    /** Blocks to choose for a flat world's surface: label and block. */
    public static final String[] SURFACE_NAMES = {"Grass", "Sand", "Snow", "Stone", "Smooth Quartz", "White Concrete", "Black Concrete", "Glass", "Obsidian"};
    public static final String[] SURFACES = {"grass_block", "sand", "snow_block", "stone", "smooth_quartz", "white_concrete", "black_concrete", "glass", "obsidian"};

    /** A block by its id (by name, so it works the same in every version). */
    private static Block block(String id) {
        return net.minecraft.core.registries.BuiltInRegistries.BLOCK.getOptional(net.minecraft.resources.ResourceLocation.withDefaultNamespace(id)).orElse(Blocks.STONE);
    }

    /** Commands to run once the player is in the new world, and how long to wait for its chunks first. */
    private static List<String> pending;
    private static int wait;

    public static void create(Kind kind, int surface, boolean creative, String name) {
        Minecraft mc = Minecraft.getInstance();
        List<FlatLayerInfo> layers = new ArrayList<>();
        Block top = kind == Kind.PACK_TEST ? Blocks.GRASS_BLOCK : block(SURFACES[Math.max(0, Math.min(SURFACES.length - 1, surface))]);
        if (kind != Kind.VOID) {
            layers.add(new FlatLayerInfo(1, Blocks.BEDROCK));
            layers.add(new FlatLayerInfo(2, top == Blocks.GRASS_BLOCK ? Blocks.DIRT : top));
            layers.add(new FlatLayerInfo(1, top));
        } else {
            layers.add(new FlatLayerInfo(1, Blocks.AIR));
        }
        int surfaceY = -64 + (kind == Kind.VOID ? 64 : 4); // void: a small platform at y 0
        pending = commands(kind, surfaceY);
        wait = 40;
        GameType mode = creative ? GameType.CREATIVE : GameType.SURVIVAL;
        LevelSettings info = new LevelSettings(name, mode, false, Difficulty.EASY, true, new net.minecraft.world.level.GameRules(WorldDataConfiguration.DEFAULT.enabledFeatures()), WorldDataConfiguration.DEFAULT);
        WorldOptions options = new WorldOptions(new java.util.Random().nextLong(), false, false);
        mc.createWorldOpenFlows().createFreshLevel(name, info, options, reg -> {
            HolderGetter<Biome> biomes = reg.lookupOrThrow(Registries.BIOME);
            FlatLevelGeneratorSettings flat = FlatLevelGeneratorSettings.getDefault(biomes, reg.lookupOrThrow(Registries.STRUCTURE_SET), reg.lookupOrThrow(Registries.PLACED_FEATURE))
                    .withBiomeAndLayers(layers, Optional.empty(), biomes.getOrThrow(kind == Kind.VOID ? Biomes.THE_VOID : Biomes.PLAINS));
            return WorldPresets.createNormalWorldDimensions(reg).replaceOverworldGenerator(reg, new FlatLevelSource(flat));
        }, mc.screen);
    }

    /** Every client tick: once in the new world (and its chunks are there), build it. */
    public static void tick(Minecraft mc) {
        if (pending == null || mc.player == null || mc.level == null || !mc.hasSingleplayerServer()) return;
        if (--wait > 0) return;
        // run on the world's own server, quietly (no chat lines for every block and item)
        List<String> cmds = pending;
        pending = null;
        var server = mc.getSingleplayerServer();
        java.util.UUID id = mc.player.getUUID();
        server.execute(() -> {
            var p = server.getPlayerList().getPlayer(id);
            if (p == null) return;
            var src = p.createCommandSourceStack().withSuppressedOutput();
            for (String c : cmds) server.getCommands().performPrefixedCommand(src, c);
        });
    }

    /** Enchantments as an item component (1.21.5+: a plain map). */
    private static String ench(String map) {
        return "[minecraft:enchantments={levels:{" + map + "}}]";
    }

    private static String potion(String item, String effect) {
        return item + "[minecraft:potion_contents={potion:\"minecraft:" + effect + "\"}]";
    }

    private static List<String> commands(Kind kind, int s) {
        List<String> c = new ArrayList<>();
        c.add("time set noon");
        c.add("weather clear 1000000");
        // the rule names changed in 1.21.11: both forms, the one this version doesn't know just fails
        c.add("gamerule doDaylightCycle false");
        c.add("gamerule doWeatherCycle false");
        c.add("gamerule minecraft:advance_time false");
        c.add("gamerule minecraft:advance_weather false");
        if (kind == Kind.VOID) {
            c.add("fill -2 " + (s - 1) + " -2 2 " + (s - 1) + " 2 minecraft:glass");
            c.add("setworldspawn 0 " + s + " 0");
            c.add("tp @s 0.5 " + s + " 0.5");
            return c;
        }
        c.add("setworldspawn 0 " + s + " 0");
        c.add("tp @s 0.5 " + s + " 0.5 0 0");
        if (kind == Kind.FLAT) {
            return c;
        }
        // ---------------------------------------------------------------- texture pack test
        c.add("gamerule doMobSpawning false");
        c.add("gamerule keepInventory true");
        c.add("gamerule minecraft:spawn_mobs false");
        c.add("gamerule minecraft:keep_inventory true");
        c.add("gamerule announceAdvancements false");
        c.add("gamerule minecraft:show_advancement_messages false");
        c.add("kill @e[type=!player]");
        int f = s - 1;
        c.add("fill -10 " + f + " -7 10 " + f + " 15 minecraft:smooth_quartz");
        // armour stands: diamond, netherite (enchanted, so the glint shows), iron, gold, chain, leather, elytra
        String[][] stands = {
                {"diamond_helmet", "diamond_chestplate", "diamond_leggings", "diamond_boots", "diamond_sword"},
                {"netherite_helmet" + ench("protection:4"), "netherite_chestplate" + ench("protection:4"), "netherite_leggings" + ench("protection:4"),
                        "netherite_boots" + ench("protection:4"), "netherite_sword" + ench("sharpness:5")},
                {"iron_helmet", "iron_chestplate", "iron_leggings", "iron_boots", "iron_sword"},
                {"golden_helmet", "golden_chestplate", "golden_leggings", "golden_boots", "golden_sword"},
                {"chainmail_helmet", "chainmail_chestplate", "chainmail_leggings", "chainmail_boots", "shield"},
                {"leather_helmet", "elytra", "leather_leggings", "leather_boots", "mace"},
        };
        for (int i = 0; i < stands.length; i++) {
            int x = -7 + i * 3;
            String tag = "slime_stand" + i;
            c.add("summon minecraft:armor_stand " + x + ".5 " + s + " 8.5 {Tags:[\"" + tag + "\"],ShowArms:1b,NoGravity:1b,Rotation:[180f,0f]}");
            String[] slots = {"armor.head", "armor.chest", "armor.legs", "armor.feet", "weapon.mainhand"};
            for (int k = 0; k < 5; k++) c.add("item replace entity @e[tag=" + tag + ",limit=1] " + slots[k] + " with minecraft:" + stands[i][k]);
        }
        // the blocks you fight on and with
        String[] blocks = {"obsidian", "crying_obsidian", "respawn_anchor[charges=4]", "glowstone", "cobweb", "tnt", "ender_chest[facing=north]", "red_bed[facing=north]",
                "anvil", "enchanting_table", "netherite_block", "diamond_block", "gold_block", "oak_planks", "cobblestone", "white_wool", "lava_cauldron", "water_cauldron[level=3]"};
        for (int i = 0; i < blocks.length; i++) c.add("setblock " + (-9 + i) + " " + s + " 4 minecraft:" + blocks[i]);
        c.add("summon minecraft:end_crystal -8.5 " + (s + 1) + " 4.5 {ShowBottom:0b}");
        // chests: everything for PvP, sorted
        String[][] chests = {
                {"diamond_sword", "netherite_sword" + ench("sharpness:5"), "diamond_axe", "netherite_axe", "mace", "trident", "bow" + ench("power:5"), "crossbow",
                        "arrow 64", "spectral_arrow 64", "shield", "diamond_spear", "netherite_spear", "fishing_rod", "flint_and_steel"},
                {"ender_pearl 16", "golden_apple 64", "enchanted_golden_apple 64", "totem_of_undying", "end_crystal 64", "respawn_anchor 64", "glowstone 64",
                        "obsidian 64", "cobweb 64", "wind_charge 64", "experience_bottle 64", "firework_rocket 64", "tnt 64", "snowball 16", "egg 16"},
                {potion("splash_potion", "strong_healing"), potion("splash_potion", "strong_strength"), potion("splash_potion", "strong_swiftness"),
                        potion("potion", "long_fire_resistance"), potion("splash_potion", "strong_poison"), potion("lingering_potion", "strong_harming"),
                        potion("potion", "strong_regeneration"), potion("splash_potion", "long_slowness"), potion("potion", "long_invisibility"),
                        "water_bucket", "lava_bucket", "milk_bucket", "golden_carrot 64", "cooked_beef 64", "bread 64"},
                {"diamond_helmet", "diamond_chestplate", "diamond_leggings", "diamond_boots", "netherite_helmet", "netherite_chestplate", "netherite_leggings",
                        "netherite_boots", "elytra", "turtle_helmet", "diamond_pickaxe", "netherite_pickaxe", "diamond_shovel", "shears", "ender_chest"},
        };
        for (int i = 0; i < chests.length; i++) {
            int x = -4 + i * 3;
            c.add("setblock " + x + " " + s + " 12 minecraft:chest[facing=north]");
            for (int k = 0; k < chests[i].length; k++) c.add("item replace block " + x + " " + s + " 12 container." + k + " with minecraft:" + chests[i][k]);
        }
        // dummies to hit (no AI, they stay put), one in diamond so the armour shows on a mob too
        c.add("summon minecraft:zombie -3.5 " + s + " -3.5 {NoAI:1b,PersistenceRequired:1b,Silent:1b,Tags:[\"slime_dummy\"]}");
        for (String[] e : new String[][]{{"armor.head", "diamond_helmet"}, {"armor.chest", "diamond_chestplate"}, {"armor.legs", "diamond_leggings"}, {"armor.feet", "diamond_boots"}})
            c.add("item replace entity @e[tag=slime_dummy,limit=1] " + e[0] + " with minecraft:" + e[1]);
        c.add("summon minecraft:villager 0.5 " + s + " -3.5 {NoAI:1b,PersistenceRequired:1b,Silent:1b}");
        c.add("summon minecraft:skeleton 3.5 " + s + " -3.5 {NoAI:1b,PersistenceRequired:1b,Silent:1b}");
        // nothing you test on can die
        c.add("effect give @e[type=!minecraft:player] minecraft:resistance infinite 255 true");
        // your kit: full netherite, the usual hotbar, a totem in the off hand
        c.add("clear @s");
        String[][] kit = {{"armor.head", "netherite_helmet" + ench("protection:4")}, {"armor.chest", "netherite_chestplate" + ench("protection:4")},
                {"armor.legs", "netherite_leggings" + ench("protection:4")}, {"armor.feet", "netherite_boots" + ench("protection:4")},
                {"weapon.offhand", "totem_of_undying"}, {"hotbar.0", "netherite_sword" + ench("sharpness:5")}, {"hotbar.1", "ender_pearl 16"},
                {"hotbar.2", "golden_apple 64"}, {"hotbar.3", "end_crystal 64"}, {"hotbar.4", "obsidian 64"}, {"hotbar.5", "respawn_anchor 64"},
                {"hotbar.6", "glowstone 64"}, {"hotbar.7", "cobweb 64"}, {"hotbar.8", "water_bucket"}, {"inventory.0", "mace"},
                {"inventory.1", "bow" + ench("power:5")}, {"inventory.2", "arrow 64"}, {"inventory.3", potion("splash_potion", "strong_healing")},
                {"inventory.4", potion("splash_potion", "strong_strength")}, {"inventory.5", "enchanted_golden_apple 64"}, {"inventory.6", "wind_charge 64"},
                {"inventory.7", "experience_bottle 64"}, {"inventory.8", "diamond_spear"}, {"inventory.9", "trident"}, {"inventory.10", "shield"},
                {"inventory.11", "golden_carrot 64"}, {"inventory.12", "flint_and_steel"}, {"inventory.13", "tnt 64"}, {"inventory.14", "firework_rocket 64"},
                {"inventory.15", "elytra"}, {"inventory.16", "lava_bucket"}, {"inventory.17", "crossbow"}};
        for (String[] k : kit) c.add("item replace entity @s " + k[0] + " with minecraft:" + k[1]);
        c.add("tp @s 0.5 " + s + " -1.5 0 10");
        return c;
    }
}
