package net.slimeclient;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.slimeclient.cosmetic.NametagStyle;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.net.SlimeExtras;

/** Dev-only (-Pbiotest): the 2.30.1 partner bio under and over your own nametag (Show Own Nametag, third person). */
final class DevBioTest {
    static final boolean ON = Boolean.getBoolean("slimeclient.biotest");

    private DevBioTest() {}

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name, mc.gameRenderer.mainRenderTarget(), 1, msg -> SlimeClient.LOG.info("Bio test: {}", msg.getString()));
    }

    private static void bio(SlimeExtras.Bio b) {
        try {
            var f = SlimeExtras.class.getDeclaredField("myBio");
            f.setAccessible(true);
            f.set(null, b);
        } catch (Exception e) {
            SlimeClient.LOG.error("Bio test: could not set the bio", e);
        }
    }

    static void tick(Minecraft mc, int w) {
        if (w == 10) {
            mc.player.connection.sendCommand("time set 1000");
            var m = ModuleManager.byName("Show Own Nametag");
            if (m != null) m.setEnabled(true);
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            mc.player.setXRot(15);
            bio(new SlimeExtras.Bio("twitch.tv/slime", false, SlimeExtras.BIO_DEFAULT));
        }
        if (w == 40) shot(mc, "biotest_1_below_plain.png");
        if (w == 42) bio(new SlimeExtras.Bio("twitch.tv/slimeclientofficial!", true, new SlimeExtras.SongStyle(
                new NametagStyle("rainbow", "wave", 0xFF9146FF, 0xFF3FA2FF, true, 1f), "Minecraft", "★", false, 0.85f)));
        if (w == 60) shot(mc, "biotest_2_above_rainbow.png");
        if (w == 62) bio(new SlimeExtras.Bio("SlimeLive", false, new SlimeExtras.SongStyle(
                new NametagStyle("gradient", "bounce", 0xFF9146FF, 0xFFFF4FD8, false, 1f), "Small Caps", "♥", false, 0.8f)));
        if (w == 80) shot(mc, "biotest_3_below_gradient.png");
        if (w == 90) mc.stop();
    }
}
