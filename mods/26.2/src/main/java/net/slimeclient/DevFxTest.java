package net.slimeclient;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.slimeclient.module.ModuleManager;

/**
 * 2.38 dev (-Pfxtest): the setup's new effects in a real world, each with the module off and on –
 * Better Grass, Block Outline fill / through walls, Low Fire opacity, Mount Opacity (run/screenshots/fx_*.png).
 */
public final class DevFxTest {
    private DevFxTest() {}

    public static final boolean ON = Boolean.getBoolean("slimeclient.fxtest");
    private static int phase, t;
    private static int gx, gy, gz;

    public static void register() {
        if (!ON) return;
        net.slimeclient.platform.Hooks.END_TICK.add(DevFxTest::tick);
    }

    private static void tick(Minecraft mc) {
        try {
            run(mc);
        } catch (Throwable e) {
            SlimeClient.LOG.error("Fx test", e);
        }
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name, mc.gameRenderer.mainRenderTarget(), 1, m -> SlimeClient.LOG.info("Fx test: {}", name));
    }

    private static void cmd(Minecraft mc, String c) {
        var server = mc.getSingleplayerServer();
        if (server == null || mc.player == null) return;
        java.util.UUID id = mc.player.getUUID();
        server.execute(() -> {
            var p = server.getPlayerList().getPlayer(id);
            if (p != null) server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withSuppressedOutput(), c);
        });
    }

    private static void fire(double height, double opacity) {
        ModuleManager.LOW_FIRE.height.set(height);
        ModuleManager.LOW_FIRE.opacity.set(opacity);
    }

    private static void look(Minecraft mc, float yaw, float pitch) {
        mc.player.setYRot(yaw);
        mc.player.setXRot(pitch);
        mc.player.yRotO = yaw;
        mc.player.xRotO = pitch;
    }

    private static void run(Minecraft mc) {
        t++;
        switch (phase) {
            case 0 -> {
                mc.options.pauseOnLostFocus = false;
                if (mc.gui.screen() instanceof net.minecraft.client.gui.screens.AccessibilityOnboardingScreen) {
                    mc.options.onboardAccessibility = false;
                    mc.gui.setScreen(new net.minecraft.client.gui.screens.TitleScreen());
                }
                if (mc.gui.overlay() != null || mc.level != null || mc.gui.screen() == null || t < 30) return;
                for (var m : new net.slimeclient.module.Module[]{ModuleManager.BETTER_GRASS, ModuleManager.LOW_FIRE, ModuleManager.BLOCK_OUTLINE, ModuleManager.MOUNT_OPACITY})
                    m.setEnabledSilently(false);
                LevelSettings info = new LevelSettings("Slime Fx", GameType.SURVIVAL, new LevelSettings.DifficultySettings(Difficulty.PEACEFUL, false, false), true, WorldDataConfiguration.DEFAULT);
                mc.createWorldOpenFlows().createFreshLevel("SlimeFx" + System.currentTimeMillis(), info, new WorldOptions(424242L, true, false), WorldPresets::createNormalWorldDimensions, mc.gui.screen());
                phase = 1;
            }
            case 1 -> {
                if (mc.player == null || mc.level == null || mc.gui.screen() != null) return;
                for (String c : new String[]{"time set 1500", "weather clear 100000", "gamerule minecraft:advance_time false",
                        "gamerule minecraft:advance_weather false", "gamerule minecraft:spawn_mobs false", "effect give @s minecraft:fire_resistance infinite 0 true"})
                    cmd(mc, c);
                if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle();
                phase = 2;
                t = 0;
            }
            case 2 -> { // land: wait for chunks, then stand on the ground
                if (t < 200) return;
                // a test floor in the air, in plains, with raised grass blocks whose sides face the camera
                gx = (int) mc.player.getX();
                gz = (int) mc.player.getZ();
                gy = 200;
                int x = gx, z = gz;
                cmd(mc, "fillbiome " + (x - 16) + " 190 " + (z - 16) + " " + (x + 16) + " 215 " + (z + 24) + " minecraft:plains");
                cmd(mc, "fill " + (x - 8) + " 199 " + (z - 3) + " " + (x + 8) + " 199 " + (z + 16) + " minecraft:grass_block");
                cmd(mc, "fill " + (x - 3) + " 200 " + (z + 5) + " " + (x + 3) + " 200 " + (z + 6) + " minecraft:grass_block");
                cmd(mc, "fill " + (x - 1) + " 201 " + (z + 6) + " " + (x + 1) + " 201 " + (z + 6) + " minecraft:grass_block");
                cmd(mc, "setblock " + (x + 4) + " 200 " + (z + 3) + " minecraft:grass_block");
                cmd(mc, "tp @s " + x + ".5 203 " + z + ".5");
                phase = 3;
                t = 0;
            }
            case 3 -> { // grass, from a little above
                look(mc, 0, 32);
                if (t == 60) shot(mc, "fx_grass_off.png");
                if (t == 70) ModuleManager.BETTER_GRASS.setEnabled(true);
                if (t == 220) {
                    look(mc, 0, 32);
                    shot(mc, "fx_grass_on.png");
                }
                if (t == 230) {
                    cmd(mc, "tp @s " + gx + ".5 " + gy + " " + gz + ".5");
                    if (mc.gui.hud.isHidden()) mc.gui.hud.toggle(); // Minecraft hides the outline with the HUD
                    phase = 4;
                    t = 0;
                }
            }
            case 4 -> { // outline: a block in the ground two steps ahead, then fill, then through walls
                look(mc, 0, 50);
                var bo = ModuleManager.BLOCK_OUTLINE;
                if (t == 40) {
                    bo.setEnabled(true);
                    bo.outlineColor.set(0xFFFF4DD8);
                    bo.fill.set(false);
                    bo.throughWalls.set(false);
                }
                if (t == 60) shot(mc, "fx_outline.png");
                if (t == 65) {
                    bo.fill.set(true);
                    bo.fillColor.set(0x60FF4DD8);
                }
                if (t == 85) shot(mc, "fx_outline_fill.png");
                if (t == 90) bo.throughWalls.set(true);
                if (t == 110) shot(mc, "fx_outline_walls.png");
                // 2.38 Animated: look one block further and catch the outline on its way there
                if (t == 112) {
                    bo.fill.set(false);
                    bo.throughWalls.set(false);
                    bo.animated.set(true);
                }
                if (t >= 131) look(mc, 0, 38);
                if (t == 132) shot(mc, "fx_outline_slide.png");
                if (t == 145) shot(mc, "fx_outline_slid.png");
                if (t == 150) {
                    bo.animated.set(false);
                    bo.setEnabled(false);
                    if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle();
                    phase = 5;
                    t = 0;
                }
            }
            case 5 -> { // fire on you
                look(mc, 0, 0);
                if (t == 5) cmd(mc, "gamemode survival");
                if (t % 20 == 0 && t < 118) mc.player.setRemainingFireTicks(200);
                var srv = mc.getSingleplayerServer();
                if (t % 20 == 0 && t < 118 && srv != null) {
                    java.util.UUID id = mc.player.getUUID();
                    srv.execute(() -> {
                        var p = srv.getPlayerList().getPlayer(id);
                        if (p != null) p.setRemainingFireTicks(200);
                    });
                }
                if (t == 60) shot(mc, "fx_fire_off.png");
                if (t == 65) {
                    ModuleManager.LOW_FIRE.setEnabled(true);
                    ModuleManager.LOW_FIRE.height.set(0.3);
                    ModuleManager.LOW_FIRE.opacity.set(0.45);
                }
                if (t == 85) shot(mc, "fx_fire_on.png");
                if (t == 88) fire(0.3, 1.0);
                if (t == 96) shot(mc, "fx_fire_low.png");
                if (t == 98) fire(0.0, 0.45);
                if (t == 106) shot(mc, "fx_fire_faint.png");
                if (t == 108) fire(0.0, 1.0);
                if (t == 116) shot(mc, "fx_fire_full.png");
                if (t == 118) {
                    ModuleManager.LOW_FIRE.setEnabled(false);
                    if (srv != null) {
                        java.util.UUID id = mc.player.getUUID();
                        srv.execute(() -> {
                            var p = srv.getPlayerList().getPlayer(id);
                            if (p != null) p.clearFire();
                        });
                    }
                    cmd(mc, "effect clear @s");
                    cmd(mc, "summon minecraft:horse ~ ~ ~2 {Tame:1b,NoAI:1b,Variant:3}");
                    phase = 6;
                    t = 0;
                }
            }
            case 6 -> { // ride the horse
                mc.player.clearFire();
                if (t == 20) cmd(mc, "ride @s mount @e[type=minecraft:horse,limit=1,sort=nearest]");
                look(mc, 0, 40);
                if (t == 70) shot(mc, "fx_mount_off.png");
                if (t == 75) {
                    ModuleManager.MOUNT_OPACITY.setEnabled(true);
                    ModuleManager.MOUNT_OPACITY.opacity.set(0.3);
                }
                if (t == 95) shot(mc, "fx_mount_on.png");
                if (t == 110) {
                    ModuleManager.MOUNT_OPACITY.setEnabled(false);
                    ModuleManager.BETTER_GRASS.setEnabled(false);
                    phase = 7;
                    t = 0;
                }
            }
            case 7 -> {
                if (t == 120) mc.stop();
            }
            default -> {}
        }
    }
}
