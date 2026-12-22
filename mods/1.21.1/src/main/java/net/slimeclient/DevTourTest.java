package net.slimeclient;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.slimeclient.gui.SlimeTitleScreen;
import net.slimeclient.gui.TournamentShow;
import net.slimeclient.net.TournamentFeed;

/** 2.42 dev (-Ptourtest): the tournament in the menu, the winner's show and JOIN NOW. */
final class DevTourTest {
    private static int t = -1;

    static void register() {
        net.slimeclient.platform.Hooks.END_TICK.add(DevTourTest::tick);
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name, mc.getMainRenderTarget(), m -> SlimeClient.LOG.info("Tour test: {}", m.getString()));
    }

    private static void tick(Minecraft mc) {
        if (t < 0) {
            if (mc.getOverlay() != null || mc.screen == null) return;
            mc.options.onboardAccessibility = false;
            mc.setScreen(new SlimeTitleScreen());
        }
        t++;
        if (t == 1) TournamentFeed.dev(false, false);
        if (t == 40) shot(mc, "tour_soon.png");
        if (t == 41) TournamentFeed.dev(true, false);
        if (t == 50) shot(mc, "tour_live.png");
        if (t == 51) TournamentShow.start(1, "Slime Cup #1", "2,000 SP + Singularity", null);
        if (t == 105) shot(mc, "tour_win.png");
        if (t == 110 && mc.screen instanceof SlimeTitleScreen s) s.devJoinTournament();
        if (t == 140) SlimeClient.LOG.info("Tour test: after JOIN NOW: {}", mc.screen == null ? "none" : mc.screen.getClass().getSimpleName());
        if (t == 150) mc.stop();
    }
}
