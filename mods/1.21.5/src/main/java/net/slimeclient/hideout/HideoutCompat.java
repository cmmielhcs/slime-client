package net.slimeclient.hideout;

import com.mojang.authlib.GameProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.flat.FlatLayerInfo;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.slimeclient.util.McCompat;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** The Minecraft calls the hideouts need that differ from version to version (tools/patch-hideout.py writes this file for each). */
final class HideoutCompat {
    private HideoutCompat() {}

    /** An empty world without cheats: what is built in it comes from the Slime server. */
    static void createWorld(String name) {
        Minecraft mc = Minecraft.getInstance();
        List<FlatLayerInfo> layers = List.of(new FlatLayerInfo(1, Blocks.AIR));
        LevelSettings info = new LevelSettings(name, GameType.ADVENTURE, false, Difficulty.PEACEFUL, false,
                new net.minecraft.world.level.GameRules(WorldDataConfiguration.DEFAULT.enabledFeatures()), WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(name, info, new WorldOptions(1, false, false), reg -> {
            HolderGetter<Biome> biomes = reg.lookupOrThrow(Registries.BIOME);
            FlatLevelGeneratorSettings flat = FlatLevelGeneratorSettings.getDefault(biomes, reg.lookupOrThrow(Registries.STRUCTURE_SET), reg.lookupOrThrow(Registries.PLACED_FEATURE))
                    .withBiomeAndLayers(layers, Optional.empty(), biomes.getOrThrow(Biomes.PLAINS));
            return WorldPresets.createNormalWorldDimensions(reg).replaceOverworldGenerator(reg, new FlatLevelSource(flat));
        }, McCompat.screen());
    }

    static void leaveWorld() {
        Minecraft mc = Minecraft.getInstance();
        mc.level.disconnect();
        mc.disconnect(new net.minecraft.client.gui.screens.GenericMessageScreen(Component.translatable("menu.savingLevel")));
        McCompat.setScreen(new net.minecraft.client.gui.screens.TitleScreen());
    }

    /** A player's profile with their skin (asks Mojang: not on the render thread). */
    static GameProfile profile(UUID id) {
        var r = Minecraft.getInstance().getMinecraftSessionService().fetchProfile(id, true);
        return r == null ? null : r.profile();
    }

    static String[] sign(SignBlockEntity s) {
        String[] out = new String[4];
        for (int i = 0; i < 4; i++) out[i] = s.getFrontText().getMessage(i, false).getString();
        return out;
    }

    static void sign(SignBlockEntity s, String[] text) {
        s.updateText(t -> {
            for (int i = 0; i < 4; i++) t = t.setMessage(i, Component.literal(text[i]));
            return t;
        }, true);
    }

    static void swing(LivingEntity e) {
        e.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
    }

    /** The game is still loading (the splash is up). */
    static boolean loading(net.minecraft.client.Minecraft mc) {
        return mc.getOverlay() != null;
    }
}
