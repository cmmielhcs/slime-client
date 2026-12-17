package net.slimeclient;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/**
 * Dev-only (-Pfriendtest): 26.3 text input. SDL only sends typed characters while text input is on – this checks it is
 * on in a vanilla text field, the Friends screen and the Click GUI (module search), off on a screen without one, and
 * that typed characters reach each screen.
 */
final class DevFriendTest {
    private static int ticks = -1;

    private DevFriendTest() {}

    static void register() {
        net.slimeclient.platform.Hooks.END_TICK.add(DevFriendTest::tick);
    }

    private static boolean sdl(Minecraft mc) {
        return org.lwjgl.sdl.SDLKeyboard.SDL_TextInputActive(mc.getWindow().handle());
    }

    private static boolean type(Screen s, String text) {
        boolean ok = true;
        for (char c : text.toCharArray()) ok &= s.charTyped(new net.minecraft.client.input.CharacterEvent(c));
        return ok;
    }

    private static void tick(Minecraft mc) {
        if (ticks < 0) {
            mc.options.pauseOnLostFocus = false;
            if (mc.gui.screen() instanceof net.minecraft.client.gui.screens.AccessibilityOnboardingScreen) {
                mc.options.onboardAccessibility = false;
                mc.gui.setScreen(new net.minecraft.client.gui.screens.TitleScreen());
            }
            if (mc.gui.screen() instanceof net.slimeclient.gui.SlimeTitleScreen && mc.gui.overlay() == null) ticks = 0;
            return;
        }
        ticks++;
        Screen title = mc.gui.screen();
        switch (ticks) {
            case 20 -> mc.gui.setScreen(new net.minecraft.client.gui.screens.options.OptionsScreen(title, mc.options));
            case 35 -> SlimeClient.LOG.info("Text test: vanilla screen without a text field -> SDL text input {}", sdl(mc));
            case 40 -> mc.gui.setScreen(new net.minecraft.client.gui.screens.DirectJoinServerScreen(title, b -> {},
                    new net.minecraft.client.multiplayer.ServerData("", "", net.minecraft.client.multiplayer.ServerData.Type.OTHER)));
            case 55 -> SlimeClient.LOG.info("Text test: vanilla Direct Connect field -> SDL text input {}, typed {}", sdl(mc), type(mc.gui.screen(), "abc"));
            case 60 -> mc.gui.setScreen(new net.slimeclient.gui.FriendsScreen(title));
            case 75 -> SlimeClient.LOG.info("Text test: Friends screen -> SDL text input {}, typed {}", sdl(mc), type(mc.gui.screen(), "Notch"));
            case 80 -> mc.gui.setScreen(new net.slimeclient.gui.ClickGuiScreen());
            case 95 -> SlimeClient.LOG.info("Text test: Click GUI (module search) -> SDL text input {}, typed {}", sdl(mc), type(mc.gui.screen(), "zoom"));
            case 100 -> mc.gui.setScreen(new net.minecraft.client.gui.screens.options.OptionsScreen(null, mc.options));
            case 115 -> {
                SlimeClient.LOG.info("Text test: back on a vanilla screen -> SDL text input {}", sdl(mc));
                mc.stop();
            }
            default -> {}
        }
    }
}
