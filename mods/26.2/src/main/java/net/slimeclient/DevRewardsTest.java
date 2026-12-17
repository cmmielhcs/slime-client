package net.slimeclient;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.slimeclient.gui.PartyScreen;
import net.slimeclient.gui.RewardsScreen;
import net.slimeclient.gui.WaypointsScreen;
import net.slimeclient.module.Module;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.net.Party;
import net.slimeclient.world.Waypoints;

/**
 * Dev-only (-Prewardstest with a SLIME_DEV server, see build.gradle): the 2.18 screens against a real account – Battle
 * Pass, a claim, a milestone, Apex unlock, streak, a crate, outfits, party, waypoints on the HUD, the Shop Timer and a
 * saved clip. Screenshots of each, then quits.
 */
final class DevRewardsTest {
    static final boolean ON = Boolean.getBoolean("slimeclient.rewardstest");
    private static RewardsScreen screen;

    private DevRewardsTest() {}

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name, mc.gameRenderer.mainRenderTarget(), 1, msg -> SlimeClient.LOG.info("Rewards test: {}", msg.getString()));
    }

    private static void enable(String name) {
        Module m = ModuleManager.byName(name);
        if (m != null) m.setEnabled(true);
    }

    static void tick(Minecraft mc, int w) {
        switch (w) {
            case 20 -> {
                mc.player.connection.sendCommand("time set noon");
                mc.gui.toastManager().clear();
                if (net.slimeclient.net.SlimeNet.configured()) {
                    net.slimeclient.net.SlimeNet.get("/api/me").whenComplete((r, e) -> {
                        Throwable t = e;
                        while (t != null && t.getCause() != null && t.getCause() != t) t = t.getCause();
                        SlimeClient.LOG.info("Rewards test: server {} {}", System.getProperty("slimeclient.api"), t == null ? "ok" : t.toString());
                    });
                    net.slimeclient.net.SlimeNet.refresh();
                }
                enable("Clips");
                enable("Shop Timer");
                enable("Party HUD");
            }
            case 40 -> {
                screen = new RewardsScreen(null, 0);
                mc.gui.setScreen(screen);
            }
            case 80 -> shot(mc, "rewards_01_pass.png");
            case 82 -> screen.devClaim(1, "lite");
            case 88 -> shot(mc, "rewards_02_claim.png");
            case 110 -> screen.devClaim(25, "lite");
            case 135 -> shot(mc, "rewards_03_milestone.png");
            case 160 -> shot(mc, "rewards_04_milestone_late.png");
            case 170 -> screen.devBuy();
            case 200 -> shot(mc, "rewards_05_unlock.png");
            case 240 -> shot(mc, "rewards_06_unlock_late.png");
            case 250 -> screen.devTab(0);
            case 270 -> shot(mc, "rewards_07_apex_on.png");
            case 272 -> screen.devTab(1);
            case 290 -> shot(mc, "rewards_08_streak.png");
            case 292 -> screen.devTab(2);
            case 310 -> shot(mc, "rewards_09_crates.png");
            case 312 -> screen.devOpenCrate();
            case 345 -> shot(mc, "rewards_10_crate_open.png");
            case 360 -> screen.devTab(3);
            case 380 -> shot(mc, "rewards_11_outfits.png");
            case 382 -> {
                Party.invite("Bobby", err -> SlimeClient.LOG.info("Rewards test: party invite -> {}", err == null ? "ok" : err));
                mc.gui.setScreen(new PartyScreen(null));
            }
            case 420 -> shot(mc, "rewards_12_party.png");
            case 422 -> {
                // two waypoints in front of you and one to the side
                double yaw = Math.toRadians(mc.player.getYRot());
                int px = (int) mc.player.getX(), py = (int) mc.player.getY(), pz = (int) mc.player.getZ();
                Waypoints.Point a = Waypoints.here("Base");
                a.x = px + (int) (-Math.sin(yaw) * 30);
                a.y = py + 4;
                a.z = pz + (int) (Math.cos(yaw) * 30);
                // a gold block on the same spot: in every camera view the mark must sit on it
                var srv = mc.getSingleplayerServer();
                if (srv != null) {
                    var pos = new net.minecraft.core.BlockPos(a.x, a.y, a.z);
                    srv.execute(() -> srv.overworld().setBlockAndUpdate(pos, net.minecraft.world.level.block.Blocks.GOLD_BLOCK.defaultBlockState()));
                }
                Waypoints.Point b = Waypoints.here("Diamonds");
                b.x = px + (int) (-Math.sin(yaw + 0.5) * 80);
                b.y = py - 20;
                b.z = pz + (int) (Math.cos(yaw + 0.5) * 80);
                b.color = 0xFF4DB8FF;
                Waypoints.add(a);
                Waypoints.add(b);
                mc.gui.setScreen(new WaypointsScreen(null, false));
            }
            case 450 -> shot(mc, "rewards_13_waypoints.png");
            case 452 -> mc.gui.setScreen(null);
            case 480 -> shot(mc, "rewards_14_hud_waypoints.png");
            case 482 -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
            case 500 -> shot(mc, "rewards_14b_waypoints_f5_back.png");
            case 502 -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
            case 520 -> shot(mc, "rewards_14c_waypoints_f5_front.png");
            case 522 -> {
                mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
                net.slimeclient.util.ClipRecorder.save(mc);
            }
            case 540 -> shot(mc, "rewards_15_clip_saved.png");
            case 560 -> mc.stop();
            default -> {}
        }
    }
}
