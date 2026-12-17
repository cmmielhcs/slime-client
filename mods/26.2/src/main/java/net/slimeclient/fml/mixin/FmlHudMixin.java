package net.slimeclient.fml.mixin;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.slimeclient.platform.Hooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Forge / NeoForge: the mod's HUD, drawn after vanilla's; RETURN because Forge 1.21.6+ leaves early (Fabric: HudRenderCallback). */
@Mixin(Hud.class)
public class FmlHudMixin {
    @Inject(method = "extractRenderState", at = @At("RETURN"))
    private void slime$hud(GuiGraphicsExtractor ctx, DeltaTracker tick, CallbackInfo ci) {
        Hooks.hud(ctx, tick);
    }
}
