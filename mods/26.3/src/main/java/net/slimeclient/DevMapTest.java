package net.slimeclient;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.slimeclient.gui.WorldMapScreen;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.world.Waypoints;
import net.slimeclient.world.WorldMap;

/**
 * Dev-only (-Pmaptest): the 2.30.1 world map. Builds a small castle, sets four waypoints, flies around so the map fills,
 * then screenshots the 3D and Classic HUD minimap, the big map (normal, zoomed out, zoomed in), a cave and the Nether.
 */
final class DevMapTest {
    static final boolean ON = Boolean.getBoolean("slimeclient.maptest");
    private static int bx, by, bz;

    private DevMapTest() {}

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name, mc.gameRenderer.mainRenderTarget(), 1, msg -> SlimeClient.LOG.info("Map test: {}", msg.getString()));
    }

    private static void cmd(Minecraft mc, String c) {
        mc.player.connection.sendCommand(c);
    }

    static void tick(Minecraft mc, int w) {
        try {
            run(mc, w);
        } catch (Exception e) {
            SlimeClient.LOG.error("Map test failed", e);
            mc.stop();
        }
    }

    private static final int[][] TOUR = {{0, 0}, {170, 0}, {170, 170}, {0, 170}, {-170, 170}, {-170, 0}, {-170, -170}, {0, -170}, {0, 0}};

    private static void run(Minecraft mc, int w) {
        if (w == 10) {
            cmd(mc, "gamemode creative");
            cmd(mc, "time set 1000");
            cmd(mc, "weather clear");
            cmd(mc, "gamerule doDaylightCycle false");
            bx = mc.player.getBlockX() + 26;
            bz = mc.player.getBlockZ();
            by = mc.level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz);
        }
        if (w == 12) {
            // a small castle: walls, four towers with red roofs, a keep, a gate path
            String b = bx + " " + by + " " + bz;
            cmd(mc, "fill " + (bx - 12) + " " + (by - 1) + " " + (bz - 12) + " " + (bx + 12) + " " + (by + 14) + " " + (bz + 12) + " air");
            cmd(mc, "fill " + (bx - 12) + " " + (by - 1) + " " + (bz - 12) + " " + (bx + 12) + " " + (by - 1) + " " + (bz + 12) + " grass_block");
            cmd(mc, "fill " + (bx - 10) + " " + by + " " + (bz - 10) + " " + (bx + 10) + " " + (by + 6) + " " + (bz + 10) + " stone_bricks hollow");
            cmd(mc, "fill " + (bx - 9) + " " + (by + 6) + " " + (bz - 9) + " " + (bx + 9) + " " + (by + 6) + " " + (bz + 9) + " air");
            cmd(mc, "fill " + (bx - 9) + " " + (by - 1) + " " + (bz - 9) + " " + (bx + 9) + " " + (by - 1) + " " + (bz + 9) + " gravel");
            int[][] corners = {{-10, -10}, {10, -10}, {-10, 10}, {10, 10}};
            for (int[] c : corners) {
                int x = bx + c[0], z = bz + c[1];
                cmd(mc, "fill " + (x - 2) + " " + by + " " + (z - 2) + " " + (x + 2) + " " + (by + 10) + " " + (z + 2) + " stone_bricks");
                cmd(mc, "fill " + (x - 2) + " " + (by + 11) + " " + (z - 2) + " " + (x + 2) + " " + (by + 11) + " " + (z + 2) + " red_concrete");
                cmd(mc, "fill " + (x - 1) + " " + (by + 12) + " " + (z - 1) + " " + (x + 1) + " " + (by + 12) + " " + (z + 1) + " red_concrete");
                cmd(mc, "setblock " + x + " " + (by + 13) + " " + z + " red_concrete");
            }
            cmd(mc, "fill " + (bx - 3) + " " + by + " " + (bz - 3) + " " + (bx + 3) + " " + (by + 9) + " " + (bz + 3) + " polished_andesite");
            cmd(mc, "fill " + (bx - 3) + " " + (by + 10) + " " + (bz - 3) + " " + (bx + 3) + " " + (by + 10) + " " + (bz + 3) + " dark_oak_planks");
            cmd(mc, "fill " + (bx - 1) + " " + by + " " + (bz + 10) + " " + (bx + 1) + " " + (by + 3) + " " + (bz + 10) + " air");
            cmd(mc, "fill " + (bx - 1) + " " + (by - 1) + " " + (bz + 10) + " " + (bx + 1) + " " + (by - 1) + " " + (bz + 30) + " dirt_path");
            SlimeClient.LOG.info("Map test: castle at {}", b);
        }
        if (w == 14) {
            java.util.List<Waypoints.Point> l = Waypoints.list();
            l.removeIf(p -> true);
            Waypoints.store(l);
            Waypoints.add(new Waypoints.Point("Castle", bx, by + 11, bz, Waypoints.dimension(), 0xFF4DB8FF));
            Waypoints.add(new Waypoints.Point("Wheat Farm", bx - 60, by, bz + 40, Waypoints.dimension(), 0xFFFFC94D));
            Waypoints.add(new Waypoints.Point("Village", bx + 90, by, bz - 70, Waypoints.dimension(), 0xFF7CFF6B));
            Waypoints.add(new Waypoints.Point("Iron Mine", bx - 40, by - 20, bz - 80, Waypoints.dimension(), 0xFFFF9F43));
            ModuleManager.MINIMAP.setEnabled(true);
            ModuleManager.MINIMAP.style.set("3D");
            ModuleManager.MINIMAP.size.set(150.0);
            ModuleManager.WAYPOINTS.setEnabled(true);
            mc.player.getAbilities().flying = true;
        }
        // fly a loop so the map fills (and the clouds have edges)
        int leg = (w - 20) / 50;
        if (w >= 20 && (w - 20) % 50 == 0 && leg < TOUR.length) {
            cmd(mc, "tp @s " + (bx + TOUR[leg][0]) + " " + (by + 30) + " " + (bz + TOUR[leg][1]) + " 0 45");
        }
        int done = 20 + TOUR.length * 50;
        if (w == done) cmd(mc, "tp @s " + (bx - 2) + " " + (by + 30) + " " + (bz + 34) + " 200 40");
        if (w == done + 30) {
            SlimeClient.LOG.info("Map test: chunks known {}", WorldMap.chunksKnown(false));
            shot(mc, "maptest_1_hud3d.png");
        }
        if (w == done + 32) ModuleManager.MINIMAP.style.set("Classic");
        if (w == done + 45) shot(mc, "maptest_2_classic.png");
        if (w == done + 47) {
            ModuleManager.MINIMAP.style.set("3D");
            mc.gui.setScreen(new WorldMapScreen());
        }
        if (w == done + 60) {
            if (mc.gui.screen() instanceof WorldMapScreen s) SlimeClient.LOG.info("Map test: big map repaint {} ms", s.lastPaintMs);
            shot(mc, "maptest_3_big.png");
        }
        if (w == done + 62 && mc.gui.screen() instanceof WorldMapScreen s) s.devView(bx, bz, 1);
        if (w == done + 75) {
            if (mc.gui.screen() instanceof WorldMapScreen s) SlimeClient.LOG.info("Map test: zoomed-out repaint {} ms", s.lastPaintMs);
            shot(mc, "maptest_4_far.png");
        }
        if (w == done + 77 && mc.gui.screen() instanceof WorldMapScreen s) s.devView(bx, bz, 7);
        if (w == done + 90) {
            if (mc.gui.screen() instanceof WorldMapScreen s) SlimeClient.LOG.info("Map test: zoomed-in repaint {} ms", s.lastPaintMs);
            shot(mc, "maptest_5_castle.png");
        }
        if (w == done + 91 && mc.gui.screen() instanceof WorldMapScreen s) s.devView(bx + 200, bz + 40, 3);
        if (w == done + 94) shot(mc, "maptest_5b_edge.png");
        // a cave: carve some tunnels deep down and stand in them
        int cv = done + 98;
        if (w == cv) {
            mc.gui.setScreen(null);
            mc.player.getAbilities().flying = false;
            int y = -30;
            cmd(mc, "fill " + (bx - 30) + " " + y + " " + (bz - 2) + " " + (bx + 30) + " " + (y + 3) + " " + (bz + 2) + " air");
            cmd(mc, "fill " + (bx - 2) + " " + y + " " + (bz - 30) + " " + (bx + 2) + " " + (y + 3) + " " + (bz + 30) + " air");
            cmd(mc, "fill " + (bx + 8) + " " + y + " " + (bz + 6) + " " + (bx + 18) + " " + (y + 6) + " " + (bz + 16) + " air");
            cmd(mc, "fill " + (bx - 20) + " " + (y - 4) + " " + (bz - 18) + " " + (bx - 8) + " " + (y + 2) + " " + (bz - 8) + " air");
            cmd(mc, "fill " + (bx - 20) + " " + (y - 5) + " " + (bz - 18) + " " + (bx - 8) + " " + (y - 5) + " " + (bz - 8) + " water");
            cmd(mc, "tp @s " + bx + " " + y + " " + bz + " 30 20");
        }
        if (w == cv + 60) {
            SlimeClient.LOG.info("Map test: underground {}", WorldMap.underground(mc));
            shot(mc, "maptest_6_cave_hud.png");
        }
        if (w == cv + 62) mc.gui.setScreen(new WorldMapScreen());
        if (w == cv + 75) shot(mc, "maptest_7_cave_big.png");
        // the Nether
        int nt = cv + 80;
        if (w == nt) {
            mc.gui.setScreen(null);
            cmd(mc, "execute in minecraft:the_nether run tp @s 0 70 0");
        }
        if (w == nt + 40) mc.player.getAbilities().flying = true;
        if (w == nt + 200) shot(mc, "maptest_8_nether_hud.png");
        if (w == nt + 202) mc.gui.setScreen(new WorldMapScreen());
        if (w == nt + 215) shot(mc, "maptest_9_nether_big.png");
        if (w == nt + 225) mc.stop();
    }
}
