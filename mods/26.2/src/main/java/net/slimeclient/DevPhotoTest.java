package net.slimeclient;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.slimeclient.photo.PhotoMode;
import net.slimeclient.photo.PhotoScreen;
import net.slimeclient.util.McCompat;

import java.io.File;

/** Dev-only (-Pphototest): photo mode in the UI test world – panel, free camera, tilt, grid, a saved photo, freeze. */
final class DevPhotoTest {
    static final boolean ON = Boolean.getBoolean("slimeclient.phototest");

    private DevPhotoTest() {}

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name, mc.gameRenderer.mainRenderTarget(), 1, msg -> SlimeClient.LOG.info("Photo test: {}", msg.getString()));
    }

    private static int photosBefore = -1;

    private static int photos(Minecraft mc) {
        File[] f = new File(mc.gameDirectory, "screenshots").listFiles((d, n) -> n.startsWith("photo_"));
        return f == null ? 0 : f.length;
    }

    static void tick(Minecraft mc, int w) {
        try {
            run(mc, w);
        } catch (Exception e) {
            SlimeClient.LOG.error("Photo test failed", e);
            mc.stop();
        }
    }

    private static void run(Minecraft mc, int w) {
        if (mc.player != null && w % 4 == 0) mc.gui.hud.getChat().clearMessages(false);
        if (w == 20) {
            mc.player.connection.sendCommand("time set noon");
            mc.player.getAbilities().flying = false;
            mc.player.onUpdateAbilities();
            mc.player.connection.sendCommand("tp @s 0 180 0 0 0");
            mc.player.connection.sendCommand("fill -20 179 -20 20 179 20 minecraft:grass_block");
            mc.player.connection.sendCommand("fill -20 180 -20 20 190 20 minecraft:air");
            mc.player.connection.sendCommand("summon minecraft:pig 2 180 3");
        }
        if (w == 50) {
            photosBefore = photos(mc);
            PhotoMode.start(mc);
            SlimeClient.LOG.info("Photo test: allowed={} active={} screen={}", PhotoMode.allowed(mc), PhotoMode.active, McCompat.screen());
        }
        if (w == 60) {
            // the camera in front of the player, looking back at them
            PhotoMode.x = 0; PhotoMode.y = 181.6; PhotoMode.z = 3.5;
            PhotoMode.yaw = 180; PhotoMode.pitch = 8;
        }
        if (w == 70) shot(mc, "phototest_1_panel.png");
        if (w == 72) {
            var s = mc.getSingleplayerServer();
            SlimeClient.LOG.info("Photo test: world frozen = {}", s.tickRateManager().isFrozen());
        }
        if (w == 80) {
            PhotoMode.roll = 12;
            PhotoMode.fov = 45;
            if (McCompat.screen() instanceof PhotoScreen ps) ps.devGrid();
        }
        if (w == 90) shot(mc, "phototest_2_tilt_grid.png");
        if (w == 100 && McCompat.screen() instanceof PhotoScreen ps) ps.takePhoto();
        if (w == 130) SlimeClient.LOG.info("Photo test: photos saved {} -> {}", photosBefore, photos(mc));
        if (w == 140) shot(mc, "phototest_3_after_flash.png");
        if (w == 150) PhotoMode.stop(mc);
        if (w == 160) {
            var s = mc.getSingleplayerServer();
            SlimeClient.LOG.info("Photo test: after stop active={} frozen={} screen={}", PhotoMode.active, s.tickRateManager().isFrozen(), McCompat.screen());
            shot(mc, "phototest_4_back.png");
        }
        if (w == 180) mc.stop();
    }
}
