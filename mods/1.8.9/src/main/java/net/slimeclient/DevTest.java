package net.slimeclient;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.ScreenshotUtils;
import net.minecraft.world.level.LevelGeneratorType;
import net.minecraft.world.level.LevelInfo;
import net.slimeclient.cosmetic.Capes;
import net.slimeclient.gui.ClickGuiScreen;
import net.slimeclient.gui.HudEditorScreen;
import net.slimeclient.module.Module;
import net.slimeclient.module.ModuleManager;

/**
 * Dev-only (-Dslimeclient.uitest=true, run with -Puitest): creates a flat test world, turns the HUD on, wears a
 * cape and screenshots the HUD, the cape, the Slime menu, a module's settings and the HUD editor.
 */
public final class DevTest {
    public static final boolean ON = Boolean.getBoolean("slimeclient.uitest");

    private DevTest() {}

    private static int ticks, inWorld;

    private static void shot(MinecraftClient mc, String name) {
        ScreenshotUtils.saveScreenshot(mc.runDirectory, name, mc.width, mc.height, mc.getFramebuffer());
        SlimeClient.LOG.info("UI test: screenshot {}", name);
    }

    public static void tick(MinecraftClient mc) {
        ticks++;
        if (mc.world == null) {
            if (ticks == 40) {
                LevelInfo info = new LevelInfo(1L, LevelInfo.GameMode.CREATIVE, false, false, LevelGeneratorType.FLAT);
                info.enableCommands();
                mc.startIntegratedServer("SlimeTest2", "SlimeTest2", info);
            }
            return;
        }
        inWorld++;
        int w = inWorld;
        if (w == 20) {
            for (Module m : ModuleManager.MODULES) if (m.category == Module.Category.HUD) m.setEnabled(true);
            ModuleManager.CROSSHAIR.setEnabled(true);
            Capes.wear("slime");
            mc.player.sendChatMessage("/time set 6000");
            mc.player.sendChatMessage("/effect @p 1 600 1");
            mc.player.sendChatMessage("/effect @p 5 600 0");
            mc.player.sendChatMessage("/give @p diamond_sword");
            mc.player.sendChatMessage("/replaceitem entity @p slot.armor.chest diamond_chestplate");
        }
        if (w == 60) shot(mc, "uitest_1_hud.png");
        if (w == 62) {
            mc.options.perspective = 1;
            mc.player.yaw = 180;
            mc.player.pitch = 20;
            mc.options.hudHidden = true;
        }
        if (w == 80) shot(mc, "uitest_2_cape.png");
        if (w == 81) mc.player.yaw = 150;
        if (w == 96) shot(mc, "uitest_2b_cape_side.png");
        if (w == 98) {
            mc.options.perspective = 0;
            mc.options.hudHidden = false;
            mc.setScreen(new ClickGuiScreen());
        }
        if (w == 116) shot(mc, "uitest_3_menu.png");
        if (w == 118) mc.setScreen(new HudEditorScreen(null));
        if (w == 136) shot(mc, "uitest_4_hud_editor.png");
        if (w == 140) mc.scheduleStop();
    }
}