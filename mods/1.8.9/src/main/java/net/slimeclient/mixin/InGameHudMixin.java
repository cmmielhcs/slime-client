package net.slimeclient.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.util.Window;
import net.slimeclient.SlimeClient;
import net.slimeclient.gui.HudEditorScreen;
import net.slimeclient.module.HudModule;
import net.slimeclient.module.ModuleManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The Slime HUD on top of vanilla's, and the custom crosshair in place of the vanilla one. */
@Mixin(InGameHud.class)
public class InGameHudMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void slime$frame(float tickDelta, CallbackInfo ci) {
        SlimeClient.frame();
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void slime$hud(float tickDelta, CallbackInfo ci) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.options.hudHidden || mc.currentScreen instanceof HudEditorScreen) return;
        Window w = new Window(mc);
        int sw = (int) w.getScaledWidth(), sh = (int) w.getScaledHeight();
        if (ModuleManager.CROSSHAIR.isEnabled() && mc.options.perspective == 0 && !mc.options.debugEnabled) ModuleManager.CROSSHAIR.draw(sw / 2, sh / 2);
        if (mc.options.debugEnabled) return;
        for (HudModule m : ModuleManager.huds()) if (m.isEnabled()) m.render(sw, sh, false);
        org.lwjgl.opengl.GL11.glColor4f(1, 1, 1, 1);
    }

    @Inject(method = "showCrosshair", at = @At("HEAD"), cancellable = true)
    private void slime$noVanillaCrosshair(CallbackInfoReturnable<Boolean> cir) {
        if (ModuleManager.CROSSHAIR.isEnabled()) cir.setReturnValue(false);
    }
}