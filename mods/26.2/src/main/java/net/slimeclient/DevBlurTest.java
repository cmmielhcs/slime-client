package net.slimeclient;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.slimeclient.module.ModuleManager;

/**
 * Dev-only (-Pblurtest): the Motion Blur types – Clean while turning (with a sword in hand, which must stay sharp),
 * Clean turning diagonally, Clean standing still (sharp), Speed while flying fast, and Classic for comparison.
 */
public final class DevBlurTest {
    public static final boolean ON = Boolean.getBoolean("slimeclient.blurtest");

    private DevBlurTest() {}

    /** degrees a second, turned every frame like a mouse does (ticks alone would turn in jumps) */
    private static volatile float yawSpeed, pitchSpeed;
    private static long last;

    public static void frame(Minecraft mc) {
        long now = System.nanoTime();
        float dt = last == 0 ? 0 : Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        if (mc.player != null && (yawSpeed != 0 || pitchSpeed != 0)) mc.player.turn(yawSpeed * dt / 0.15f, pitchSpeed * dt / 0.15f);
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name, mc.gameRenderer.mainRenderTarget(), 1, msg -> SlimeClient.LOG.info("Blur test: {}", msg.getString()));
    }

    private static void cmd(Minecraft mc, String c) {
        mc.player.connection.sendCommand(c);
    }

    private static void type(String t) {
        ModuleManager.MOTION_BLUR.type.set(t);
    }

    static void tick(Minecraft mc, int w) {
        if (mc.player == null) return;
        if (w % 5 == 0) {
            mc.gui.hud.getChat().clearMessages(false);
            mc.gui.toastManager().clear();
        }
        var p = mc.player;
        switch (w) {
            case 10 -> {
                cmd(mc, "gamemode creative");
                cmd(mc, "time set noon");
                cmd(mc, "gamerule doDaylightCycle false");
                cmd(mc, "gamerule sendCommandFeedback false");
                cmd(mc, "tp @s 0 120 0 0 10");
                cmd(mc, "fill -30 118 -30 30 118 30 minecraft:grass_block");
                // something to look at: coloured pillars all around
                String[] wool = {"red", "yellow", "lime", "light_blue", "magenta", "orange", "white", "blue"};
                for (int i = 0; i < 16; i++) {
                    double a = i / 16.0 * Math.PI * 2;
                    int x = (int) Math.round(Math.sin(a) * 12), z = (int) Math.round(Math.cos(a) * 12);
                    cmd(mc, "fill " + x + " 119 " + z + " " + x + " 126 " + z + " minecraft:" + wool[i % wool.length] + "_wool");
                }
                cmd(mc, "item replace entity @s weapon.mainhand with minecraft:diamond_sword");
            }
            case 36 -> shot(mc, "blur_0_off.png");
            case 40 -> {
                ModuleManager.MOTION_BLUR.setEnabled(true);
                ModuleManager.MOTION_BLUR.strength.set(6.0);
                type("Clean");
            }
            default -> {}
        }
        // 1: Clean, turning right fast
        if (w == 60) yawSpeed = 260;
        if (w == 72) yawSpeed = 0;
        if (w == 71) shot(mc, "blur_1_clean_turn.png");
        // 2: Clean, turning diagonally
        if (w == 80) { yawSpeed = -200; pitchSpeed = 80; }
        if (w == 86) { yawSpeed = 0; pitchSpeed = 0; }
        if (w == 85) shot(mc, "blur_2_clean_diagonal.png");
        // 3: Clean, standing still – sharp
        if (w == 100) cmd(mc, "tp @s 0 120 0 30 5");
        if (w == 110) shot(mc, "blur_3_clean_still.png");
        // 4: Speed, flying fast straight ahead
        if (w == 120) { type("Speed"); p.setXRot(5); }
        if (w >= 125 && w < 150) {
            p.getAbilities().flying = true;
            var look = p.getLookAngle();
            p.setDeltaMovement(look.x * 2.2, 0, look.z * 2.2);
        }
        if (w == 148) shot(mc, "blur_4_speed.png");
        // 5: Classic, turning right
        if (w == 160) { type("Classic"); p.setDeltaMovement(0, 0, 0); cmd(mc, "tp @s 0 120 0 0 10"); }
        if (w == 175) yawSpeed = 260;
        if (w == 187) yawSpeed = 0;
        if (w == 186) shot(mc, "blur_5_classic_turn.png");
        if (w == 200) mc.stop();
    }
}
