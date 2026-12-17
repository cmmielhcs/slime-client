package net.slimeclient.module.impl;

import com.mojang.blaze3d.vertex.PoseStack;
import net.slimeclient.compat.SubmitNodeCollector;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.slimeclient.cosmetic.AuraTextures;
import net.slimeclient.module.Module;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.module.setting.Setting;

import java.util.ArrayList;
import java.util.List;

/**
 * 2.28 world helpers: Chunk Borders (glowing lines around the chunk you stand in) and Light Level (marks every block
 * where monsters can spawn). Both are drawn as thin glowing quads right before the entities.
 */
public final class WorldTools {
    private WorldTools() {}

    public static void register() {
        net.slimeclient.platform.Hooks.BEFORE_ENTITIES.add((slimeM, slimeQ) -> render(slimeM != null ? slimeM : new PoseStack(),
                new SubmitNodeCollector(slimeQ != null ? slimeQ : net.minecraft.client.Minecraft.getInstance().renderBuffers().bufferSource())));
    }

    // ------------------------------------------------------------------ Chunk Borders
    public static final class ChunkBorders extends Module {
        public final Setting.Color color = add(new Setting.Color("Line Color", 0xFFFFD84D));
        public final Setting.Color sectionColor = add(new Setting.Color("Section Color", 0xFF4DA6FF));
        public final Setting.Bool neighbours = add(new Setting.Bool("Neighbour Chunks", true));
        public final Setting.Bool grid = add(new Setting.Bool("Height Lines", true));
        public final Setting.Number height = add(new Setting.Number("Height", 32, 8, 96, 8, " blocks"));

        public ChunkBorders() {
            super("Chunk Borders", "Glowing lines around the chunk you are standing in, with the chunks around it.", Category.RENDER, false);
        }
    }

    // ------------------------------------------------------------------ Light Level
    public static final class LightLevel extends Module {
        public final Setting.Number radius = add(new Setting.Number("Radius", 16, 6, 32, 2, " blocks"));
        public final Setting.Bool safeToo = add(new Setting.Bool("Show Safe Blocks", false));
        public final Setting.Color danger = add(new Setting.Color("Spawn Color", 0xFFFF3B3B));
        public final Setting.Color safe = add(new Setting.Color("Safe Color", 0xFF4DFF6A));

        /** Blocks to mark: x, y, z, block light. Rebuilt a few times a second. */
        final List<int[]> marks = new ArrayList<>();
        private int timer;

        public LightLevel() {
            super("Light Level", "Marks every block where monsters can spawn (block light 0), so you know where to put torches.", Category.RENDER, false);
        }

        @Override
        public void onDisable() {
            marks.clear();
        }

        public List<int[]> marks() {
            return marks;
        }

        @Override
        public void onTick() {
            if (mc.player == null || mc.level == null || ++timer % 8 != 0) return;
            marks.clear();
            BlockPos p = mc.player.blockPosition();
            int r = (int) Math.round(radius.get());
            BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos(), below = new BlockPos.MutableBlockPos();
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (dx * dx + dz * dz > r * r) continue;
                    for (int dy = -8; dy <= 4; dy++) {
                        at.set(p.getX() + dx, p.getY() + dy, p.getZ() + dz);
                        BlockState s = mc.level.getBlockState(at);
                        if (!s.getCollisionShape(mc.level, at).isEmpty() || !s.getFluidState().isEmpty()) continue;
                        below.set(at.getX(), at.getY() - 1, at.getZ());
                        BlockState b = mc.level.getBlockState(below);
                        if (!b.isFaceSturdy(mc.level, below, Direction.UP) || !b.getFluidState().isEmpty()) continue;
                        int light = mc.level.getBrightness(LightLayer.BLOCK, at);
                        if (light > 0 && !safeToo.on()) continue;
                        marks.add(new int[]{at.getX(), at.getY(), at.getZ(), light});
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ drawing
    private static final List<float[]> QUADS = new ArrayList<>();
    private static final List<int[]> COLORS = new ArrayList<>();

    private static int argb(int rgb, float a) {
        return ((int) (Math.max(0, Math.min(1, a)) * 255) << 24) | (rgb & 0xFFFFFF);
    }

    private static void quad(float[] p, int c) {
        QUADS.add(p);
        COLORS.add(new int[]{c, c, c, c});
    }

    /** A vertical line: two crossed thin quads. */
    private static void vline(float x, float z, float y0, float y1, float t, int c) {
        quad(new float[]{x - t, y0, z, x + t, y0, z, x + t, y1, z, x - t, y1, z}, c);
        quad(new float[]{x, y0, z - t, x, y0, z + t, x, y1, z + t, x, y1, z - t}, c);
    }

    /** A horizontal line along x (alongX) or z. */
    private static void hline(float a0, float a1, float y, float b, boolean alongX, float t, int c) {
        if (alongX) {
            quad(new float[]{a0, y - t, b, a1, y - t, b, a1, y + t, b, a0, y + t, b}, c);
            quad(new float[]{a0, y, b - t, a1, y, b - t, a1, y, b + t, a0, y, b + t}, c);
        } else {
            quad(new float[]{b, y - t, a0, b, y - t, a1, b, y + t, a1, b, y + t, a0}, c);
            quad(new float[]{b - t, y, a0, b - t, y, a1, b + t, y, a1, b + t, y, a0}, c);
        }
    }

    private static void render(PoseStack m, SubmitNodeCollector c) {
        ChunkBorders cb = ModuleManager.CHUNK_BORDERS;
        LightLevel ll = ModuleManager.LIGHT_LEVEL;
        boolean borders = cb != null && cb.isEnabled(), light = ll != null && ll.isEnabled() && !ll.marks.isEmpty();
        if (m == null || c == null || mc().player == null || mc().level == null || (!borders && !light)) return;
        Vec3 cam = mc().gameRenderer.getMainCamera().getPosition();
        QUADS.clear();
        COLORS.clear();
        if (borders) chunkLines(cb, cam);
        if (light) lightMarks(ll, cam);
        if (QUADS.isEmpty()) return;
        List<float[]> quads = new ArrayList<>(QUADS);
        List<int[]> colors = new ArrayList<>(COLORS);
        c.submitCustomGeometry(m, RenderType.dragonRays(), (pose, vc) -> {
            for (int i = 0; i < quads.size(); i++) AuraTextures.light(vc, pose, quads.get(i), 0, colors.get(i), 0);
        });
    }

    private static net.minecraft.client.Minecraft mc() {
        return net.minecraft.client.Minecraft.getInstance();
    }

    private static void chunkLines(ChunkBorders cb, Vec3 cam) {
        BlockPos p = mc().player.blockPosition();
        int cx = Math.floorDiv(p.getX(), 16) * 16, cz = Math.floorDiv(p.getZ(), 16) * 16;
        int half = (int) Math.round(cb.height.get()) / 2;
        int yMin = Math.max(mc().level.getMinY(), p.getY() - half), yMax = Math.min(mc().level.getMaxY() + 1, p.getY() + half);
        float ox = (float) (cx - cam.x), oz = (float) (cz - cam.z), y0 = (float) (yMin - cam.y), y1 = (float) (yMax - cam.y);
        int line = cb.color.argb(), sec = cb.sectionColor.argb();
        float t = 0.02f;
        // the chunk's edges: a line every 2 blocks, the corners brighter
        for (int i = 0; i <= 16; i += 2) {
            float a = i == 0 || i == 16 ? 0.95f : 0.45f;
            vline(ox + i, oz, y0, y1, t, argb(line, a));
            vline(ox + i, oz + 16, y0, y1, t, argb(line, a));
            if (i > 0 && i < 16) {
                vline(ox, oz + i, y0, y1, t, argb(line, a));
                vline(ox + 16, oz + i, y0, y1, t, argb(line, a));
            }
        }
        // height lines every 2 blocks, section borders (every 16) in their own colour
        for (int y = yMin; y <= yMax; y++) {
            boolean section = Math.floorMod(y, 16) == 0;
            if (!section && (!cb.grid.on() || Math.floorMod(y, 2) != 0)) continue;
            float yy = (float) (y - cam.y);
            int col = section ? argb(sec, 0.9f) : argb(line, 0.4f);
            hline(ox, ox + 16, yy, oz, true, t, col);
            hline(ox, ox + 16, yy, oz + 16, true, t, col);
            hline(oz, oz + 16, yy, ox, false, t, col);
            hline(oz, oz + 16, yy, ox + 16, false, t, col);
        }
        // the corners of the chunks around it
        if (cb.neighbours.on()) {
            int red = argb(0xFFFF4D4D, 0.7f);
            for (int i = -1; i <= 2; i++) {
                for (int k = -1; k <= 2; k++) {
                    if (i >= 0 && i <= 1 && k >= 0 && k <= 1) continue;
                    vline(ox + i * 16, oz + k * 16, y0, y1, t * 1.4f, red);
                }
            }
        }
    }

    private static void lightMarks(LightLevel ll, Vec3 cam) {
        int danger = ll.danger.argb(), safe = ll.safe.argb();
        for (int[] b : ll.marks) {
            float x = (float) (b[0] - cam.x), y = (float) (b[1] - cam.y) + 0.02f, z = (float) (b[2] - cam.z);
            boolean bad = b[3] == 0;
            int col = bad ? argb(danger, 0.55f) : argb(safe, 0.18f);
            float in = bad ? 0.12f : 0.3f;
            quad(new float[]{x + in, y, z + in, x + 1 - in, y, z + in, x + 1 - in, y, z + 1 - in, x + in, y, z + 1 - in}, col);
            if (bad) {
                // a cross on top so it reads as "no"
                float t = 0.06f;
                quad(new float[]{x + 0.2f, y + 0.001f, z + 0.2f + t, x + 0.2f + t, y + 0.001f, z + 0.2f, x + 0.8f, y + 0.001f, z + 0.8f - t, x + 0.8f - t, y + 0.001f, z + 0.8f}, argb(danger, 0.9f));
                quad(new float[]{x + 0.8f - t, y + 0.001f, z + 0.2f, x + 0.8f, y + 0.001f, z + 0.2f + t, x + 0.2f + t, y + 0.001f, z + 0.8f, x + 0.2f, y + 0.001f, z + 0.8f - t}, argb(danger, 0.9f));
            }
        }
    }
}
