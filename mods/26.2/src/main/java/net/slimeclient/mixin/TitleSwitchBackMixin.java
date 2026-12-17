package net.slimeclient.mixin;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.slimeclient.gui.home.HomeSettings;
import net.slimeclient.module.ModuleManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 2.38: Minecraft's own title screen (menu style Vanilla) gets a small button at the top right that switches back to
 * the Slime Client menu – before, Vanilla could only be left from the Slime menu's gear, which is not there any more.
 */
@Mixin(TitleScreen.class)
public abstract class TitleSwitchBackMixin extends Screen {
    protected TitleSwitchBackMixin(Component title) {
        super(title);
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void slime$switchBack(CallbackInfo ci) {
        if (ModuleManager.SLIME_MENU == null || !ModuleManager.SLIME_MENU.isEnabled()) return;
        addRenderableWidget(Button.builder(Component.literal("Slime Client menu"), b -> {
            HomeSettings.useStyle(HomeSettings.SLIME);
            minecraft.gui.setScreen(new net.slimeclient.gui.home.SlimeHomeScreen());
        }).bounds(width - 106, 6, 100, 20).build());
    }
}
