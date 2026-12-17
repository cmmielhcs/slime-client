package net.slimeclient.mixin;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.slimeclient.gui.SlimeTitleScreen;
import net.slimeclient.module.ModuleManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Every time the game opens the vanilla title screen, show the Slime menu instead (26.2: screens live in Gui). */
@Mixin(Gui.class)
public class GuiScreenMixin {
    @Inject(method = "setScreen", at = @At("HEAD"), cancellable = true)
    private void slime$menu(Screen screen, CallbackInfo ci) {
        // 2.38: a world was open – the Slime Client menu fades in and the skin walks in when you are back
        if (net.minecraft.client.Minecraft.getInstance().level != null) net.slimeclient.gui.home.SlimeHomeScreen.wasInWorld = true;
        // 2.38: the very first start shows the Slime setup instead of Minecraft's accessibility page and title screen
        if ((screen instanceof TitleScreen || screen instanceof net.minecraft.client.gui.screens.AccessibilityOnboardingScreen)
                && !net.slimeclient.gui.home.HomeSettings.setupDone() && net.slimeclient.gui.home.SetupScreen.wanted()) {
            ((Gui) (Object) this).setScreen(new net.slimeclient.gui.home.SetupScreen());
            ci.cancel();
            return;
        }
        // 2.38: a menu closed with "no screen" and no world open – Minecraft makes a title screen inside setScreen, past
        // this hook, and the Slime menu was lost (back from the Marketplace, the modules, Minecraft options …)
        if (screen == null && net.minecraft.client.Minecraft.getInstance().level == null) screen = new TitleScreen();
        if (!(screen instanceof TitleScreen) || ModuleManager.SLIME_MENU == null || !ModuleManager.SLIME_MENU.isEnabled()) return;
        // 2.38: the menu style from the gear (Slime Client, Legacy or Minecraft's own)
        String style = net.slimeclient.gui.home.HomeSettings.style();
        if (style.equals(net.slimeclient.gui.home.HomeSettings.VANILLA)) return;
        ((Gui) (Object) this).setScreen(style.equals(net.slimeclient.gui.home.HomeSettings.LEGACY) ? new SlimeTitleScreen() : new net.slimeclient.gui.home.SlimeHomeScreen());
        ci.cancel();
    }
}