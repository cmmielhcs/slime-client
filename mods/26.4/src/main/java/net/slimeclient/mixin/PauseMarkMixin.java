package net.slimeclient.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.slimeclient.gui.PauseMark;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 2.20: the Slime Client mark in the bottom left corner of the pause menu. */
@Mixin(Screen.class)
public class PauseMarkMixin {
    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void slime$pauseMark(GuiGraphicsExtractor ctx, CallbackInfo ci) { int mouseX = ctx.mouseX(); int mouseY = ctx.mouseY(); float delta = ctx.partialTicks();
        Screen self = (Screen) (Object) this;
        if (self instanceof PauseScreen) PauseMark.draw(ctx, self.height);
    }
}
