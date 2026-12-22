package net.slimeclient;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.slimeclient.gui.home.SlimeHomeScreen;

/** 2.38 dev (-Phometest): pictures of the Slime Client main menu, its gear and the Add server card. */
public final class DevHomeTest {
    private DevHomeTest() {}

    public static final boolean ON = Boolean.getBoolean("slimeclient.hometest");
    private static int t = -1;

    public static void register() {
        if (!ON) return;
        net.slimeclient.platform.Hooks.END_TICK.add(DevHomeTest::tick);
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name, mc.gameRenderer.mainRenderTarget(), 1, m -> SlimeClient.LOG.info("Home test: {}", m.getString()));
    }

    private static final String WORLD = System.getProperty("slimeclient.tourworld");
    private static int inWorld;

    private static void show(int place) {
        net.slimeclient.gui.TournamentShow.start(place, "Slime Cup #1", new String[]{"", "2,000 SP + Singularity", "1,000 SP", "500 SP"}[place], null);
    }

    private static void tour(boolean live) {
        net.slimeclient.net.TournamentFeed.dev(live, false);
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
        var screen = mc.gui.screen();
        if (t == 1) { // 2.38: wings on the menu skin show that cosmetics reach it (not saved)
            net.slimeclient.cosmetic.Cosmetics.wings = "abyssalwings";
            net.slimeclient.cosmetic.Cosmetics.invalidate();
        }
        if (t == 14) { // the camera is still flying in
            shot(mc, "home_intro.png");
            SlimeClient.LOG.info("Home test: fly-in {} started {} ms ago", net.slimeclient.gui.home.HomeScenes.lastIntro, net.slimeclient.gui.home.HomeScenes.introAt == 0 ? -1 : System.currentTimeMillis() - net.slimeclient.gui.home.HomeScenes.introAt);
        }
        // 2.42: the tournament card before it starts and while it runs
        if (t == 2) tour(false);
        if (t == 55) shot(mc, "home_tour_soon.png");
        if (t == 57) tour(true);
        if (t == 85) shot(mc, "home_tour_live.png");
        // the end: the show per place, the banner and the quiet card
        if (t == 446) { net.slimeclient.net.TournamentFeed.dev(false, true); show(1); }
        if (t == 459) shot(mc, "home_tour_win1_hit.png");
        if (t == 500) shot(mc, "home_tour_win1.png");
        if (t == 502) show(2);
        if (t == 535) shot(mc, "home_tour_win2.png");
        if (t == 537) show(3);
        if (t == 570) shot(mc, "home_tour_win3.png");
        if (t == 572) show(0);
        if (t == 600) shot(mc, "home_tour_over.png");
        // JOIN NOW from both menus (Legacy first, then the Slime menu)
        if (t == 602) { tour(true); mc.gui.setScreen(new net.slimeclient.gui.SlimeTitleScreen()); }
        if (t == 630) shot(mc, "home_tour_legacy.png");
        if (t == 632 && screen instanceof net.slimeclient.gui.SlimeTitleScreen legacy) legacy.devJoinTournament();
        if (t == 655) {
            SlimeClient.LOG.info("Home test: after JOIN NOW in Legacy: {}", screen == null ? "none" : screen.getClass().getSimpleName());
            mc.gui.setScreen(new net.minecraft.client.gui.screens.TitleScreen());
        }
        if (t == 680 && screen instanceof SlimeHomeScreen home) home.devJoinTournament();
        if (t == 725) SlimeClient.LOG.info("Home test: after JOIN NOW: {}", screen == null ? "none" : screen.getClass().getSimpleName());
        // in a world: the show over the HUD
        if (t == 726 && WORLD != null) mc.createWorldOpenFlows().openWorld(WORLD, () -> {});
        if (t > 726 && mc.player != null && inWorld++ == 60) show(1);
        if (inWorld == 100) shot(mc, "home_tour_ingame.png");
        if (t == 730 && WORLD == null || inWorld == 110 || t > 2500) mc.stop();
        if (t < 250 && screen instanceof SlimeHomeScreen home) {
            if (t == 80) shot(mc, "home_1.png");
            if (t == 90) home.devState(1, "");
            if (t == 110) shot(mc, "home_gear.png");
            if (t == 120) home.devState(0, "");
            if (t == 125) home.devState(2, "eu.minemen.club");
            if (t == 140) home.devState(2, "eu.minemen.club"); // same address twice: the ping starts after 0.6 s
            if (t == 230) shot(mc, "home_add.png");
            if (t == 240) home.devState(0, "");
        }
        // 2.38: the module menu over Singleplayer goes back there; a menu closed with "no screen" keeps the Slime menu
        if (t == 250) mc.gui.setScreen(new net.minecraft.client.gui.screens.worldselection.SelectWorldScreen(new net.minecraft.client.gui.screens.TitleScreen()));
        if (t == 260) mc.gui.setScreen(net.slimeclient.gui.ClickGuiScreen.over(mc.gui.screen()));
        if (t == 275) shot(mc, "home_rshift.png");
        if (t == 280) mc.gui.screen().onClose();
        if (t == 300) {
            shot(mc, "home_back_select.png");
            SlimeClient.LOG.info("Home test: after the module menu: {}", mc.gui.screen() == null ? "none" : mc.gui.screen().getClass().getSimpleName());
        }
        if (t == 305) mc.gui.setScreen(null);
        if (t == 320) SlimeClient.LOG.info("Home test: after closing to no screen: {}", mc.gui.screen() == null ? "none" : mc.gui.screen().getClass().getSimpleName());
        // Vanilla and Legacy styles show a way back to the Slime menu
        if (t == 325) {
            net.slimeclient.gui.home.HomeSettings.useStyle(net.slimeclient.gui.home.HomeSettings.VANILLA);
            mc.gui.setScreen(new net.minecraft.client.gui.screens.TitleScreen());
        }
        if (t == 345) shot(mc, "home_style_vanilla.png");
        if (t == 350) {
            net.slimeclient.gui.home.HomeSettings.useStyle(net.slimeclient.gui.home.HomeSettings.LEGACY);
            mc.gui.setScreen(new net.minecraft.client.gui.screens.TitleScreen());
        }
        if (t == 380) shot(mc, "home_style_legacy.png");
        if (t == 385) {
            net.slimeclient.gui.home.HomeSettings.useStyle(net.slimeclient.gui.home.HomeSettings.SLIME);
            mc.gui.setScreen(new net.minecraft.client.gui.screens.TitleScreen());
        }
        // the loading screen: SLIME CLIENT with the progress bar
        if (t == 395) mc.reloadResourcePacks();
        if (t >= 398 && t <= 440 && t % 6 == 2 && mc.gui.overlay() != null) shot(mc, "home_loading_" + t + ".png");
    }
}
