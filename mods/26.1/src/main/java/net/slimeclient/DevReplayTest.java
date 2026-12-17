package net.slimeclient;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.replay.ReplayFile;
import net.slimeclient.replay.ReplayListScreen;
import net.slimeclient.replay.ReplayPlayer;
import net.slimeclient.replay.ReplayRecorder;
import net.slimeclient.replay.ReplayScreen;

import java.io.File;
import java.util.Arrays;
import java.util.Comparator;

/**
 * Dev-only (-Preplaytest): records a short replay mid-game (armour with trims and dye, an elytra, enchanted items,
 * mobs, a dropped item, block changes, swings, sneaking), opens it, tries every camera, jumps back and forth, leaves.
 */
final class DevReplayTest {
    static final boolean ON = Boolean.getBoolean("slimeclient.replaytest");
    private static double cx, cy, cz;
    private static int activeAt = -1, step;

    private DevReplayTest() {}

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name, mc.getMainRenderTarget(), 1, msg -> SlimeClient.LOG.info("Replay test: {}", msg.getString()));
    }

    private static void cmd(Minecraft mc, String c) {
        if (mc.player != null) mc.player.connection.sendCommand(c);
    }

    static void tick(Minecraft mc, int w) {
        try {
            run(mc, w);
        } catch (Exception e) {
            SlimeClient.LOG.error("Replay test failed", e);
            mc.stop();
        }
    }

    private static File newest() {
        File[] f = ReplayListScreen.dir().listFiles((d, n) -> n.endsWith(ReplayFile.EXT));
        if (f == null || f.length == 0) return null;
        Arrays.sort(f, Comparator.comparingLong(File::lastModified).reversed());
        return f[0];
    }

    private static void run(Minecraft mc, int w) {
        if (w == 14) {
            // up into open air, away from trees and walls
            cmd(mc, "gamemode creative");
            cmd(mc, "tp @s ~ ~40 ~");
        }
        if (w == 18) {
            mc.player.getAbilities().flying = true;
            cmd(mc, "fill ~-5 ~-1 ~-5 ~5 ~-1 ~5 minecraft:smooth_quartz");
        }
        if (w == 20) {
            ModuleManager.REPLAY.setEnabled(true);
            cmd(mc, "difficulty easy");
            cmd(mc, "time set 6000");
            cmd(mc, "weather clear");
            cmd(mc, "item replace entity @s weapon.mainhand with minecraft:diamond_sword[enchantments={sharpness:5}]");
            cmd(mc, "item replace entity @s weapon.offhand with minecraft:shield");
            cmd(mc, "item replace entity @s armor.chest with minecraft:netherite_chestplate[trim={material:\"minecraft:gold\",pattern:\"minecraft:sentry\"}]");
            cmd(mc, "item replace entity @s armor.head with minecraft:leather_helmet[dyed_color=16711680]");
            cmd(mc, "item replace entity @s armor.feet with minecraft:diamond_boots[trim={material:\"minecraft:emerald\",pattern:\"minecraft:coast\"}]");
            cmd(mc, "summon minecraft:zombie ~3 ~ ~ {NoAI:1b,PersistenceRequired:1b}");
            cmd(mc, "item replace entity @e[type=zombie,limit=1,sort=nearest] armor.chest with minecraft:elytra");
            cmd(mc, "item replace entity @e[type=zombie,limit=1,sort=nearest] armor.head with minecraft:golden_helmet");
            cmd(mc, "item replace entity @e[type=zombie,limit=1,sort=nearest] weapon.mainhand with minecraft:trident");
            cmd(mc, "summon minecraft:pig ~-3 ~ ~2 {NoAI:1b}");
            cmd(mc, "summon minecraft:armor_stand ~-2 ~ ~-3 {ShowArms:1b}");
            cmd(mc, "summon minecraft:item ~1 ~1 ~-2 {Item:{id:\"minecraft:diamond\",count:1},PickupDelay:32767,Age:-32768}");
            cx = mc.player.getX();
            cy = mc.player.getY();
            cz = mc.player.getZ();
        }
        if (w == 24) cmd(mc, "item replace entity @e[type=armor_stand,limit=1,sort=nearest] armor.chest with minecraft:golden_chestplate[trim={material:\"minecraft:amethyst\",pattern:\"minecraft:wild\"}]");
        if (w == 40) ReplayRecorder.start(mc);
        if (w > 40 && w < 170 && mc.player != null) {
            double a = (w - 40) / 20.0;
            mc.player.setPos(cx + Math.cos(a) * 2.5, cy, cz + Math.sin(a) * 2.5);
            mc.player.setYRot((float) Math.toDegrees(a) + 180);
            mc.player.setYHeadRot((float) Math.toDegrees(a) + 180);
            if (w % 9 == 0) mc.player.swing(InteractionHand.MAIN_HAND, true);
            mc.player.setShiftKeyDown(w >= 120 && w < 140);
            if (w == 80) cmd(mc, "setblock ~0 ~2 ~4 minecraft:gold_block");
            if (w == 90) cmd(mc, "particle minecraft:heart ~ ~2 ~ 1 1 1 0 20");
            if (w == 100) ReplayRecorder.marker();
            if (w == 110) cmd(mc, "setblock ~1 ~2 ~4 minecraft:diamond_block");
            if (w == 140) cmd(mc, "setblock ~0 ~2 ~4 minecraft:air");
            if (w == 150) cmd(mc, "summon minecraft:cow ~2 ~ ~-3 {NoAI:1b}");
        }
        if (w == 100) shot(mc, "replaytest_0_recording.png");
        if (w == 170) {
            mc.player.setShiftKeyDown(false);
            ReplayRecorder.stop(mc);
        }
        if (w == 220) {
            File f = newest();
            SlimeClient.LOG.info("Replay test: newest {} ({} bytes)", f == null ? "none" : f.getName(), f == null ? 0 : f.length());
            net.slimeclient.util.McCompat.setScreen(new ReplayListScreen(null));
        }
        if (w == 230) shot(mc, "replaytest_1_list.png");
        if (w == 235) {
            ReplayPlayer.devTicks = true;
            ReplayPlayer.open(newest());
        }
        if (w > 235 && activeAt < 0 && ReplayPlayer.active() && net.slimeclient.util.McCompat.screen() instanceof ReplayScreen) {
            activeAt = w;
            int n = 0;
            StringBuilder types = new StringBuilder();
            for (Entity e : mc.level.entitiesForRendering()) {
                n++;
                types.append(e.getType().toShortString()).append(e.getId() == ReplayPlayer.CAMERA_ID ? "(camera)" : "").append(' ');
            }
            SlimeClient.LOG.info("Replay test: watching after {} ticks, {} ms long, {} entities: {}", w - 235, ReplayPlayer.duration(), n, types);
        }
        if (w > 235 && activeAt < 0 && w % 40 == 0) {
            SlimeClient.LOG.info("Replay test: waiting – {} screen={}", ReplayPlayer.status(), net.slimeclient.util.McCompat.screen() == null ? "none" : net.slimeclient.util.McCompat.screen().getClass().getSimpleName());
            if (w > 2400) mc.stop();
        }
        if (activeAt < 0) return;
        int t = w - activeAt;
        if (t == 28) ReplayPlayer.setCam(ReplayPlayer.Cam.FOLLOW);
        if (t == 30) shot(mc, "replaytest_2_follow.png");
        if (t == 32) ReplayPlayer.setCam(ReplayPlayer.Cam.TOP);
        if (t == 50) shot(mc, "replaytest_3_top.png");
        if (t == 52) ReplayPlayer.setCam(ReplayPlayer.Cam.POV);
        if (t == 70) shot(mc, "replaytest_4_pov.png");
        if (t == 72) {
            // the camera in front, looking at the player and the zombie
            ReplayPlayer.setCam(ReplayPlayer.Cam.FREE);
            ReplayPlayer.fx = cx + 1;
            ReplayPlayer.fy = cy + 2.2;
            ReplayPlayer.fz = cz - 5.5;
            ReplayPlayer.fyaw = 8;
            ReplayPlayer.fpitch = 14;
            ReplayPlayer.playing = false;
            ReplayPlayer.seek(3000);
        }
        if (t == 80) shot(mc, "replaytest_5_free.png");
        if (t == 82) {
            // back in time: before the gold block and the cow
            long before = ReplayPlayer.time;
            ReplayPlayer.seek(500);
            int cows = 0;
            for (Entity e : mc.level.entitiesForRendering()) if (e.getType() == net.minecraft.world.entity.EntityType.COW && e.distanceToSqr(cx, cy, cz) < 64) cows++;
            SlimeClient.LOG.info("Replay test: jumped back {} -> {} ms, cows={} (want 0), gold={} (want false)", before, ReplayPlayer.time, cows,
                    mc.level.getBlockState(net.minecraft.core.BlockPos.containing(cx, cy + 2, cz + 4)).is(net.minecraft.world.level.block.Blocks.GOLD_BLOCK));
        }
        if (t == 90) shot(mc, "replaytest_6_back.png");
        if (t == 92) {
            ReplayPlayer.seek(6300);
            int cows = 0;
            for (Entity e : mc.level.entitiesForRendering()) if (e.getType() == net.minecraft.world.entity.EntityType.COW && e.distanceToSqr(cx, cy, cz) < 64) cows++;
            SlimeClient.LOG.info("Replay test: jumped forward to {} ms, cows={} (want 1)", ReplayPlayer.time, cows);
            if (net.slimeclient.util.McCompat.screen() instanceof ReplayScreen rs) rs.devPlayers(true);
        }
        if (t == 104) shot(mc, "replaytest_7_players.png");
        if (t == 106) {
            if (net.slimeclient.util.McCompat.screen() instanceof ReplayScreen rs) rs.devPlayers(false);
            ReplayPlayer.fx = cx + 6;
            ReplayPlayer.fy = cy + 4;
            ReplayPlayer.fz = cz - 6;
            ReplayPlayer.fyaw = 45;
            ReplayPlayer.fpitch = 25;
            ReplayPlayer.seek(1000);
        }
        if (t == 108) ReplayPlayer.addKey();
        if (t == 110) {
            ReplayPlayer.fx = cx - 6;
            ReplayPlayer.fz = cz - 6;
            ReplayPlayer.fyaw = -45;
            ReplayPlayer.seek(4500);
        }
        if (t == 112) ReplayPlayer.addKey();
        if (t == 114) {
            ReplayPlayer.setCam(ReplayPlayer.Cam.PATH);
            ReplayPlayer.seek(2700);
        }
        if (t == 124) shot(mc, "replaytest_8_path.png");
        if (t == 126 && net.slimeclient.util.McCompat.screen() instanceof ReplayScreen rs) {
            rs.devHide(true);
            ReplayPlayer.setCam(ReplayPlayer.Cam.FOLLOW);
            ReplayPlayer.seek(2000);
            ReplayPlayer.playing = true;
        }
        if (t == 150) shot(mc, "replaytest_9_clean.png");
        if (t == 152) {
            ReplayPlayer.clearKeys();
            ReplayPlayer.exit();
        }
        if (t > 152 && step == 0 && net.slimeclient.util.McCompat.screen() instanceof ReplayListScreen) {
            step = w;
            SlimeClient.LOG.info("Replay test: back at the list after {} ticks", t - 152);
        }
        if (step > 0 && w == step + 10) shot(mc, "replaytest_10_back.png");
        if (step > 0 && w == step + 20) mc.stop();
        if (t > 1400) mc.stop();
    }
}
