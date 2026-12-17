package net.slimeclient.render;

import net.minecraft.client.Minecraft;
import net.slimeclient.SlimeClient;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * 2.38 Better Grass: a tiny resource pack the client writes itself (resourcepacks/Slime Better Grass) whose grass block
 * model uses the green top texture on every side. Switching the module on puts the pack on top and reloads.
 */
public final class BetterGrassPack {
    private BetterGrassPack() {}

    public static final String FOLDER = "Slime Better Grass", ID = "file/" + FOLDER;

    private static final String MODEL = """
            {
              "parent": "block/block",
              "textures": { "particle": "block/dirt", "bottom": "block/dirt", "top": "block/grass_block_top" },
              "elements": [
                { "from": [0, 0, 0], "to": [16, 16, 16],
                  "faces": {
                    "down":  { "uv": [0, 0, 16, 16], "texture": "#bottom", "cullface": "down" },
                    "up":    { "uv": [0, 0, 16, 16], "texture": "#top", "cullface": "up", "tintindex": 0 },
                    "north": { "uv": [0, 0, 16, 16], "texture": "#top", "cullface": "north", "tintindex": 0 },
                    "south": { "uv": [0, 0, 16, 16], "texture": "#top", "cullface": "south", "tintindex": 0 },
                    "west":  { "uv": [0, 0, 16, 16], "texture": "#top", "cullface": "west", "tintindex": 0 },
                    "east":  { "uv": [0, 0, 16, 16], "texture": "#top", "cullface": "east", "tintindex": 0 }
                  }
                }
              ]
            }
            """;

    /** Writes the pack's files (every start, so a deleted folder comes back). */
    public static void write() {
        try {
            Path dir = Minecraft.getInstance().getResourcePackDirectory().resolve(FOLDER);
            Files.createDirectories(dir.resolve("assets/minecraft/models/block"));
            Files.writeString(dir.resolve("pack.mcmeta"), """
                    {
                      "pack": {
                        "description": "Green grass block sides (Slime Client)",
                        "pack_format": 46,
                        "supported_formats": [46, 1000],
                        "min_format": 46,
                        "max_format": 1000
                      }
                    }
                    """, StandardCharsets.UTF_8);
            Files.writeString(dir.resolve("assets/minecraft/models/block/grass_block.json"), MODEL, StandardCharsets.UTF_8);
        } catch (Exception e) {
            SlimeClient.LOG.warn("Better Grass pack could not be written: {}", e.toString());
        }
    }

    /** Puts the pack on top (or takes it off) and reloads the block models. */
    public static void apply(boolean on) {
        Minecraft mc = Minecraft.getInstance();
        if (on) write();
        mc.execute(() -> {
            var repo = mc.getResourcePackRepository();
            repo.reload();
            List<String> sel = new ArrayList<>(repo.getSelectedIds());
            boolean had = sel.remove(ID);
            if (on && repo.getAvailableIds().contains(ID)) sel.add(ID);
            if (on == had) return;
            repo.setSelected(sel);
            mc.options.updateResourcePacks(repo);
        });
    }
}
