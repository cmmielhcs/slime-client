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
        LevelSettings info = new LevelSettings(name, GameType.ADVENTURE, new LevelSettings.DifficultySettings(Difficulty.PEACEFUL, false, false), false, WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(name, info, new WorldOptions(1, false, false), reg -> {
            HolderGetter<Biome> biomes = reg.lookupOrThrow(Registries.BIOME);
            FlatLevelGeneratorSettings flat = FlatLevelGeneratorSettings.getDefault(biomes, reg.lookupOrThrow(Registries.STRUCTURE_SET), reg.lookupOrThrow(Registries.PLACED_FEATURE))
                    .withBiomeAndLayers(layers, Optional.empty(), biomes.getOrThrow(Biomes.PLAINS));
            return WorldPresets.createNormalWorldDimensions(reg).replaceOverworldGenerator(reg, new FlatLevelSource(flat));
        }, McCompat.screen());
    }

    static void leaveWorld() {
        Minecraft.getInstance().disconnectFromWorld(Component.literal("Leaving"));
    }

    /** A player's profile with their skin (asks Mojang: not on the render thread). */
    static GameProfile profile(UUID id) {
        var r = Minecraft.getInstance().services().sessionService().fetchProfile(id, true);
        return r == null ? null : r.profile();
    }

    static String[] sign(SignBlockEntity s) {
        String[] out = new String[4];
        var lines = s.getText(net.minecraft.world.level.block.entity.SignTextSlot.FRONT).getMessages(false);
        for (int i = 0; i < 4; i++) out[i] = i < lines.size() ? lines.get(i).getString() : "";
        return out;
    }

    static void sign(SignBlockEntity s, String[] text) {
        List<Component> lines = new java.util.ArrayList<>();
        for (int i = 0; i < 4; i++) lines.add(Component.literal(text[i]));
        s.updateText(t -> new net.minecraft.world.level.block.entity.SignText(lines, lines, t.getColor(), t.hasGlowingText()), net.minecraft.world.level.block.entity.SignTextSlot.FRONT);
    }

    static void swing(LivingEntity e) {
        e.swing(net.minecraft.world.InteractionHand.MAIN_HAND, e.getMainHandItem().getAttackAnimation(), false);
    }

    /** The game is still loading (the splash is up). */
    static boolean loading(net.minecraft.client.Minecraft mc) {
        return mc.gui.overlay() != null;
    }
}
