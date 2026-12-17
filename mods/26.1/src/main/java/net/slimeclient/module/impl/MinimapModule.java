package net.slimeclient.module.impl;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import net.slimeclient.SlimeClient;
import net.slimeclient.module.HudModule;
import net.slimeclient.module.setting.Setting;
import net.slimeclient.util.Render2D;

/**
 * 2.28 Minimap with two styles: "Classic" (a flat top-down map of the blocks around you) and "3D" (a small isometric
 * block diorama of the land around you). Both are drawn in software into a texture a few times a second, so they cost
 * almost nothing per frame.
 */
public final class MinimapModule extends HudModule {
    private static final int CLASSIC = 128, ISO_W = 160, ISO_H = 160;

    public final Setting.Choice style = add(new Setting.Choice("Style", "Classic", "Classic", "3D"));
    public final Setting.Number size = add(new Setting.Number("Size", 110, 64, 180, 2, " px"));
    public final Setting.Number zoom = add(new Setting.Number("Zoom", 1, 1, 4, 1, "x"));
    public final Setting.Bool rotate = add(new Setting.Bool("Rotate With Me", true));
    public final Setting.Bool players = add(new Setting.Bool("Show Players", true));
    public final Setting.Bool coords = add(new Setting.Bool("Show Coordinates", true));

    private DynamicTexture flat, iso;
    private Identifier flatId, isoId;
    private int timer;

    public MinimapModule() {
        super("Minimap", "A map of the land around you: flat like a classic minimap, or 3D – tilted, with the land you have not explored under clouds. M opens the big map.", false, 0.995f, 0.01f);
    }

    private boolean is3d() {
        return "3D".equals(style.get());
    }

    @Override
    public float width() {
        return size.f();
    }

    @Override
    public float height() {
        return (is3d() ? size.f() * ISO_H / ISO_W : size.f()) + (coords.on() ? 11 : 0);
    }

    private void ensureTextures() {
        if (flat != null) return;
        flatId = Identifier.fromNamespaceAndPath(SlimeClient.MOD_ID, "minimap/flat");
        isoId = Identifier.fromNamespaceAndPath(SlimeClient.MOD_ID, "minimap/iso");
        flat = new DynamicTexture(() -> "Slime minimap", CLASSIC, CLASSIC, false);
        iso = new DynamicTexture(() -> "Slime minimap 3D", ISO_W, ISO_H, false);
        mc.getTextureManager().register(flatId, flat);
        mc.getTextureManager().register(isoId, iso);
    }

    @Override
    public void onTick() {
        if (mc.player == null || mc.level == null || ++timer % 5 != 0) return;
        ensureTextures();
        if (is3d()) drawIso(iso.getPixels());
        else drawFlat(flat.getPixels());
        (is3d() ? iso : flat).upload();
    }

    // ------------------------------------------------------------------ sampling the world
    private final BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();

    /** The surface height at x/z (in the Nether: the first floor below you), or Integer.MIN_VALUE when not loaded. */
    private int surface(int x, int z) {
        if (!mc.level.hasChunk(x >> 4, z >> 4)) return Integer.MIN_VALUE;
        if (mc.level.dimensionType().hasCeiling()) {
            int y = Math.min(mc.level.getMaxY(), mc.player.getBlockY() + 2);
            boolean air = false;
            for (; y > mc.level.getMinY(); y--) {
                at.set(x, y, z);
                boolean empty = mc.level.getBlockState(at).isAir();
                if (empty) air = true;
                else if (air) return y;
            }
            return mc.level.getMinY();
        }
        int y = mc.level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
        for (int k = 0; k < 6 && y > mc.level.getMinY(); k++, y--) {
            at.set(x, y, z);
            if (mc.level.getBlockState(at).getMapColor(mc.level, at) != MapColor.NONE) break;
        }
        return y;
    }

    private int color(int x, int y, int z, MapColor.Brightness b) {
        at.set(x, y, z);
        BlockState s = mc.level.getBlockState(at);
        MapColor c = s.getMapColor(mc.level, at);
        if (c == MapColor.NONE) return 0xFF101512;
        return c.calculateARGBColor(b) | 0xFF000000;
    }

    private static int shade(int argb, float f) {
        int r = (int) Math.min(255, ((argb >> 16) & 255) * f), g = (int) Math.min(255, ((argb >> 8) & 255) * f), b = (int) Math.min(255, (argb & 255) * f);
        return (argb & 0xFF000000) | r << 16 | g << 8 | b;
    }

    // ------------------------------------------------------------------ Classic
    private void drawFlat(NativeImage img) {
        int z0 = (int) Math.round(zoom.get()), half = CLASSIC / 2 / z0;
        int px = mc.player.getBlockX(), pz = mc.player.getBlockZ();
        int n = half * 2 + 1;
        int[] h = new int[n * (n + 1)];
        for (int dz = -half - 1; dz <= half; dz++) for (int dx = -half; dx <= half; dx++) h[(dz + half + 1) * n + dx + half] = surface(px + dx, pz + dz);
        for (int dz = -half; dz <= half; dz++) {
            for (int dx = -half; dx <= half; dx++) {
                int y = h[(dz + half + 1) * n + dx + half], north = h[(dz + half) * n + dx + half];
                int col;
                if (y == Integer.MIN_VALUE) col = 0xFF0B0F0C;
                else {
                    MapColor.Brightness b = north == Integer.MIN_VALUE || north == y ? MapColor.Brightness.NORMAL : y > north ? MapColor.Brightness.HIGH : MapColor.Brightness.LOW;
                    col = color(px + dx, y, pz + dz, b);
                }
                int ix = (dx + half) * z0, iz = (dz + half) * z0;
                for (int a = 0; a < z0; a++) for (int c = 0; c < z0; c++) {
                    int x = ix + a, yy = iz + c;
                    if (x < CLASSIC && yy < CLASSIC) img.setPixel(x, yy, col);
                }
            }
        }
    }

    // ------------------------------------------------------------------ 3D (2.30.1: the world map, tilted, with clouds)
    private int[] isoBuf;

    private void drawIso(NativeImage img) {
        if (isoBuf == null) isoBuf = new int[ISO_W * ISO_H];
        boolean cave = net.slimeclient.world.WorldMap.underground(mc);
        net.slimeclient.world.WorldMap.render(isoBuf, ISO_W, ISO_H, mc.player.getX(), mc.player.getZ(), isoScale(), net.slimeclient.world.WorldMap.ref(mc, cave), cave);
        for (int y = 0; y < ISO_H; y++) for (int x = 0; x < ISO_W; x++) img.setPixel(x, y, isoBuf[y * ISO_W + x]);
    }

    /** Texture pixels per block of the 3D map. */
    private float isoScale() {
        return 1 + (float) Math.round(zoom.get()) * 0.75f;
    }

    /** The 3D map on the HUD: the picture, your waypoints, other players and your arrow. */
    private void drawWorld(GuiGraphicsExtractor ctx, float w) {
        Render2D.tinted(ctx, isoId, 0, 0, w, w, 0, 0, ISO_W, ISO_H, ISO_W, ISO_H, 0xFFFFFFFF);
        float per = w / ISO_W * isoScale();
        int ref = net.slimeclient.world.WorldMap.ref(mc, net.slimeclient.world.WorldMap.underground(mc));
        double cx = mc.player.getX(), cz = mc.player.getZ();
        ctx.enableScissor(1, 1, (int) w - 1, (int) w - 1);
        String dim = net.slimeclient.world.Waypoints.dimension();
        for (net.slimeclient.world.Waypoints.Point p : net.slimeclient.world.Waypoints.list()) {
            if (!p.visible || !dim.equals(p.dim)) continue;
            float x = w / 2 + (float) (p.x + 0.5 - cx) * per, y = w / 2 + (float) (p.z + 0.5 - cz) * per - net.slimeclient.world.WorldMap.lift(p.y, ref, per);
            x = Math.max(6, Math.min(w - 6, x));
            y = Math.max(6, Math.min(w - 6, y));
            net.slimeclient.gui.WorldMapScreen.mark(ctx, p, x, y, 5, 1);
        }
        if (players.on() && mc.level != null) {
            for (Player p : mc.level.players()) {
                if (p == mc.player) continue;
                float x = w / 2 + (float) (p.getX() - cx) * per, y = w / 2 + (float) (p.getZ() - cz) * per - net.slimeclient.world.WorldMap.lift(p.getBlockY(), ref, per);
                if (x < 0 || y < 0 || x > w || y > w) continue;
                Render2D.roundRect(ctx, x - 2, y - 2, 4, 4, 2, 0xFFFFFFFF);
            }
        }
        ctx.disableScissor();
        var m = ctx.pose();
        m.pushMatrix();
        m.translate(w / 2, w / 2);
        m.rotate((float) Math.toRadians(mc.player.getYRot() + 180));
        net.slimeclient.world.MapArrow.draw(ctx, 12);
        m.popMatrix();
        Render2D.centeredText(ctx, "N", w / 2, 3, 0xFFFF6B6B, 0.7f, true);
    }

    // ------------------------------------------------------------------ drawing on the HUD
    @Override
    public void draw(GuiGraphicsExtractor ctx, boolean editing) {
        float w = size.f(), mh = is3d() ? w * ISO_H / ISO_W : w;
        panel(ctx, w, mh);
        if (mc.player == null || flat == null) {
            Render2D.centeredText(ctx, "Minimap", w / 2, mh / 2 - 4, Render2D.SUBTEXT, 1, true);
        } else if (is3d()) {
            drawWorld(ctx, w);
        } else {
            drawClassic(ctx, w);
        }
        if (coords.on() && mc.player != null) {
            boolean hide = net.slimeclient.module.ModuleManager.STREAMER != null && net.slimeclient.module.ModuleManager.STREAMER.hideCoords();
            String c = hide ? "Hidden" : mc.player.getBlockX() + ", " + mc.player.getBlockY() + ", " + mc.player.getBlockZ();
            Render2D.centeredText(ctx, c, w / 2, mh + 2, valueColor(0), 0.75f, true);
        }
    }

    private void drawClassic(GuiGraphicsExtractor ctx, float w) {
        var m = ctx.pose();
        float yaw = mc.player.getYRot();
        ctx.enableScissor(2, 2, (int) w - 2, (int) w - 2);
        m.pushMatrix();
        m.translate(w / 2, w / 2);
        if (rotate.on()) m.rotate((float) Math.toRadians(180 - yaw));
        float s = w * 1.42f; // big enough to fill the square when it turns
        Render2D.tinted(ctx, flatId, -s / 2, -s / 2, s, s, 0, 0, CLASSIC, CLASSIC, CLASSIC, CLASSIC, 0xFFFFFFFF);
        // other players as dots
        if (players.on() && mc.level != null) {
            float per = s / CLASSIC * (float) Math.round(zoom.get());
            for (Player p : mc.level.players()) {
                if (p == mc.player) continue;
                double dx = p.getX() - mc.player.getX(), dz = p.getZ() - mc.player.getZ();
                if (Math.abs(dx) * per > s / 2 || Math.abs(dz) * per > s / 2) continue;
                Render2D.roundRect(ctx, (float) dx * per - 2, (float) dz * per - 2, 4, 4, 2, 0xFFFFFFFF);
            }
        }
        m.popMatrix();
        ctx.disableScissor();
        // you: an arrow in the middle
        m.pushMatrix();
        m.translate(w / 2, w / 2);
        if (!rotate.on()) m.rotate((float) Math.toRadians(yaw + 180));
        net.slimeclient.world.MapArrow.draw(ctx, 12);
        m.popMatrix();
        String n = "N";
        float nx = w / 2, ny = 6;
        if (rotate.on()) {
            double a = Math.toRadians(180 - yaw);
            float rad = w / 2 - 7;
            nx = w / 2 + (float) (Math.sin(a) * rad);
            ny = w / 2 - (float) (Math.cos(a) * rad) - 3;
        }
        Render2D.centeredText(ctx, n, nx, ny, 0xFFFF6B6B, 0.8f, true);
    }
}
