package net.slimeclient.mixin;

import net.minecraft.client.MouseHandler;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.util.ClickTracker;
import com.mojang.blaze3d.platform.InputConstants;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public class MouseMixin {
    @Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
    private void slime$zoomScroll(long window, double horizontal, double vertical, CallbackInfo ci) {
        if (vertical != 0 && net.slimeclient.hideout.HideoutDecos.scroll(vertical)) {
            ci.cancel();
            return;
        }
        if (vertical != 0 && ModuleManager.ZOOM.onScroll(vertical)) ci.cancel();
    }

    @Inject(method = "onButton", at = @At("HEAD"))
    private void slime$countClicks(long window, net.minecraft.client.input.MouseButtonInfo info, int action, CallbackInfo ci) {
        if (action == InputConstants.PRESS) ClickTracker.click(net.slimeclient.util.Mouse.btn(info.button()));
    }
}