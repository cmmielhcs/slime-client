package net.slimeclient;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.slimeclient.cosmetic.Cosmetics;
import net.slimeclient.gui.ClickGuiScreen;
import net.slimeclient.net.SlimeNet;

import java.util.Set;

/** Dev-only (-Dslimeclient.wardtest=true, run with -Pwardtest): wardrobe card previews of hats, back items, deaths and shields. */
final class DevWardTest {
    static final boolean ON = Boolean.getBoolean("slimeclient.wardtest");
    private static final Cosmetics.Type[] TABS = {Cosmetics.Type.BANDANA, Cosmetics.Type.WINGS, Cosmetics.Type.DEATH, Cosmetics.Type.SHIELD};
    private static final int PAGES = 4, STEP = 14;

    private DevWardTest() {}

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name, mc.gameRenderer.mainRenderTarget(), 1, msg -> SlimeClient.LOG.info("Ward test: {}", msg.getString()));
    }

    private static void scroll(Minecraft mc, float to) {
        try {
            java.lang.reflect.Field f = ClickGuiScreen.class.getDeclaredField("scrollTarget");
            f.setAccessible(true);
            f.setFloat(mc.gui.screen(), to);
        } catch (Exception e) { SlimeClient.LOG.warn("Ward test: no scroll", e); }
    }

    static void tick(Minecraft mc, int world) {
        if (world == 20) {
            SlimeNet.Account acc = SlimeNet.account;
            acc.owned.put("bandana", Set.of("blossomband", "techvisor", "demonhorns", "lifenumbers", "kurumiheaddress", "bakanophones",
                    "xmashat", "hallohat", "easterears", "oktohat", "nyhat", "abysscrown", "tidediadem", "galecrown", "twilighthood",
                    "rapierdiadem", "falconscarf", "goldknighttiara", "icerosecollar", "molten", "halo"));
            acc.owned.put("wings", Set.of("blossomwings", "thrusterwings", "demonwings", "kurumiclock", "xmaswings", "hallowings",
                    "easterwings", "nywings", "abysswings", "tidewings", "galewings", "twilightblades", "rapierhip", "falconrifle",
                    "goldknightsword", "icerosesword", "devil", "black"));
            acc.owned.put("death", Set.of("lastblossom", "datatower", "intothebarrel", "hellride", "kurumitime", "bakanoheat",
                    "xmasdeath", "hallodeath", "easterdeath", "oktodeath", "nydeath", "abyssdeath", "tidedeath", "galedeath",
                    "twilightdeath", "rapierdeath", "falcondeath", "goldknightdeath", "icerosedeath"));
            acc.owned.put("shield", Set.of("luckywheel", "eventhorizon", "molten", "thunderstrike", "bonewarden"));
            Cosmetics.invalidate();
            mc.gui.toastManager().clear();
            mc.gui.setScreen(new ClickGuiScreen());
            if (mc.gui.screen() instanceof ClickGuiScreen g) g.selectSide(2);
            return;
        }
        int t = world - 30;
        if (t < 0) return;
        int step = t / STEP, phase = t % STEP;
        if (step >= TABS.length * PAGES) { if (phase == 4) mc.stop(); return; }
        int tab = step / PAGES, page = step % PAGES;
        if (phase == 0 && mc.gui.screen() instanceof ClickGuiScreen g) {
            mc.gui.toastManager().clear();
            if (page == 0) g.selectTab(TABS[tab]);
            scroll(mc, page * 178);
        }
        if (phase == STEP - 1) shot(mc, "ward_" + TABS[tab].key + "_" + page + ".png");
    }
}
