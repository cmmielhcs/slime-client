package net.slimeclient.mixin;

import net.minecraft.client.render.item.HeldItemRenderer;
import net.slimeclient.module.ModuleManager;
import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Low Fire: the burning overlay sits lower on the screen. */
@Mixin(HeldItemRenderer.class)
public class HeldItemRendererMixin {
    @Inject(method = "renderFireOverlay", at = @At("HEAD"))
    private void slime$lowFirePush(float tickDelta, CallbackInfo ci) {
        GL11.glPushMatrix();
        if (ModuleManager.LOW_FIRE.isEnabled()) GL11.glTranslatef(0, -ModuleManager.LOW_FIRE.lower.f(), 0);
    }

    @Inject(method = "renderFireOverlay", at = @At("RETURN"))
    private void slime$lowFirePop(float tickDelta, CallbackInfo ci) {
        GL11.glPopMatrix();
    }
}