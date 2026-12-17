package net.slimeclient;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.slimeclient.gui.home.SetupScreen;

/** 2.38 dev (-Psetuptest): a picture of every page of the first-start setup, all options on. */
public final class DevSetupTest {
    private DevSetupTest() {}

    public static final boolean ON = Boolean.getBoolean("slimeclient.setuptest");
    private static int t = -1;

    public static void register() {
        if (!ON) return;
        net.slimeclient.gui.home.HomeSettings.devResetSetup();
        net.slimeclient.platform.Hooks.END_TICK.add(DevSetupTest::tick);
    }

    private static void tick(Minecraft mc) {
        if (!(mc.gui.screen() instanceof SetupScreen s)) return;
        if (mc.gui.overlay() != null) return;
        t++;
        if (t == 5) s.devAllOn();
        int page = (t - 40) / 25, at = (t - 40) % 25;
        if (t < 40 || page > 10) {
            if (page > 10 && at == 0) mc.stop();
            return;
        }
        if (at == 0) s.devPage(page);
        if (at == 20) Screenshot.grab(mc.gameDirectory, "setup_" + page + ".png", mc.gameRenderer.mainRenderTarget(), 1, m -> {});
    }
}
