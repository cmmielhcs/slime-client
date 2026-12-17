package net.slimeclient.mixin;

import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.slimeclient.SlimeClient;
import net.slimeclient.gui.SlimeTitleScreen;
import net.slimeclient.module.ModuleManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public class MinecraftClientMixin {
    @Inject(method = "createTitle", at = @At("RETURN"), cancellable = true)
    private void slime$title(CallbackInfoReturnable<String> cir) {
        cir.setReturnValue(SlimeClient.NAME + " " + SlimeClient.VERSION + "  |  Minecraft " + SharedConstants.getCurrentVersion().getName());
    }

    /** Every time the game opens the vanilla title screen, show the Slime menu instead. */
    @Inject(method = "setScreen", at = @At("HEAD"), cancellable = true)
    private void slime$menu(Screen screen, CallbackInfo ci) {
        if (screen instanceof TitleScreen && ModuleManager.SLIME_MENU != null && ModuleManager.SLIME_MENU.isEnabled()) {
            ((Minecraft) (Object) this).setScreen(new SlimeTitleScreen());
            ci.cancel();
        }
    }
}
