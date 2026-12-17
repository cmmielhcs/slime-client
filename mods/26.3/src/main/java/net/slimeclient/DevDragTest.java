package net.slimeclient;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.slimeclient.gui.home.SlimeHomeScreen;

/** 2.38 dev (-Pdragtest): the menu skin – hover zoom, picked up and swung, dropped far away, the Play rush and the way back. */
public final class DevDragTest {
    private DevDragTest() {}

    public static final boolean ON = Boolean.getBoolean("slimeclient.dragtest");
    private static int t = -1;
    private static float sx, foot, size;

    public static void register() {
        if (!ON) return;
        net.slimeclient.platform.Hooks.END_TICK.add(DevDragTest::tick);
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name, mc.gameRenderer.mainRenderTarget(), 1, m -> {});
    }

    private static void tick(Minecraft mc) {
        if (t < 0) {
            if (mc.gui.screen() instanceof net.minecraft.client.gui.screens.AccessibilityOnboardingScreen) {
                mc.options.onboardAccessibility = false;
                mc.gui.setScreen(new net.minecraft.client.gui.screens.TitleScreen());
            }
            if (mc.gui.overlay() != null || !(mc.gui.screen() instanceof SlimeHomeScreen)) return;
            t = 0;
        }
        t++;
        if (!(mc.gui.screen() instanceof SlimeHomeScreen h)) return;
        if (t == 1) {
            net.slimeclient.cosmetic.Cosmetics.wings = "abyssalwings";
            net.slimeclient.cosmetic.Cosmetics.invalidate();
        }
        if (t == 60) {
            sx = h.devSkinX();
            foot = h.devSkinFoot();
            size = h.devSkinSize();
            h.devMx = sx + 200; // away from the skin first
            h.devMy = foot - size;
        }
        if (t == 64) shot(mc, "drag_0_rest.png");
        if (t == 66) { h.devMx = sx; h.devMy = foot - size * 1.1f; }
        if (t == 80) shot(mc, "drag_1_hover.png");
        if (t == 84) h.devGrab(sx, foot - size * 1.25f);
        // swing right fast, then left fast, then lift up
        if (t > 84 && t <= 94) h.devDrag(sx + (t - 84) * size * 0.16f, foot - size * 1.25f - (t - 84) * size * 0.05f);
        if (t == 93) shot(mc, "drag_2_right.png");
        if (t > 94 && t <= 108) h.devDrag(sx + size * 1.6f - (t - 94) * size * 0.2f, foot - size * 1.75f);
        if (t == 105) shot(mc, "drag_3_left.png");
        if (t == 118) shot(mc, "drag_4_hold.png");
        // far to the right, high, and let go
        if (t > 120 && t <= 132) h.devDrag(sx + (t - 120) * size * 0.22f, foot - size * 2.3f);
        if (t == 136) h.devRelease();
        if (t >= 136 && t <= 190 && t % 2 == 0) shot(mc, "drag_seq_" + t + ".png");
        if (t == 200) { h.devMx = sx + 200; h.devMy = foot - size; h.devPlay(); }
        if (t >= 200 && t <= 232 && t % 2 == 1) shot(mc, "drag_play_" + t + ".png");
        if (t == 300) mc.stop();
    }
}
