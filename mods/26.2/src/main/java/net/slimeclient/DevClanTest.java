package net.slimeclient;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.slimeclient.net.Clan;

/** Dev-only (-Pclantest with a SLIME_DEV server, see build.gradle): the 2.35 clan screen + clan chat. Screenshots, then quits. */
final class DevClanTest {
    static final boolean ON = Boolean.getBoolean("slimeclient.clantest");

    private DevClanTest() {}

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name, mc.gameRenderer.mainRenderTarget(), 1, msg -> SlimeClient.LOG.info("Clan test: {}", msg.getString()));
    }

    static void tick(Minecraft mc, int w) {
        switch (w) {
            case 20 -> {
                mc.player.connection.sendCommand("time set noon");
                mc.gui.toastManager().clear();
                Clan.poll();
            }
            case 60 -> SlimeClient.LOG.info("Clan test: inClan={} tag={} role={} level={} wars={} chat={}", Clan.inClan, Clan.tag, Clan.role, Clan.level, Clan.wars.size(), Clan.chat.size());
            case 62 -> Clan.say("hello from the game", err -> SlimeClient.LOG.info("Clan test: say -> {}", err == null ? "ok" : err));
            case 100 -> mc.gui.setScreen(new net.slimeclient.gui.ClanScreen(null));
            case 160 -> shot(mc, "clan_1_screen.png");
            case 162 -> mc.gui.setScreen(new net.slimeclient.gui.ClickGuiScreen());
            case 180 -> { if (mc.gui.screen() instanceof net.slimeclient.gui.ClickGuiScreen g) g.selectSide(7); }
            case 210 -> shot(mc, "clan_2_more.png");
            // a line from a clanmate (posted by the test runner) shows in the Minecraft chat
            case 212 -> mc.gui.setScreen(null);
            case 400 -> shot(mc, "clan_3_chat.png");
            case 410 -> mc.stop();
            default -> {}
        }
    }
}
