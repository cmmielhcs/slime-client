package net.slimeclient.mixin;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.TutorialToast;
import net.minecraft.util.FormattedCharSequence;
import net.slimeclient.util.Render2D;
import net.slimeclient.util.SlimeToast;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/** Tutorial tips ("Move with W, A, S and D") in the Slime look, with a "TIP" label on top. */
@Mixin(TutorialToast.class)
public abstract class ToastTutorialMixin {
    @Shadow @Final private TutorialToast.Icons icon;
    @Shadow @Final private List<FormattedCharSequence> lines;
    @Shadow private float progress;
    @Shadow @Final private boolean progressable;

    /** room for the label */
    @Inject(method = "height", at = @At("RETURN"), cancellable = true)
    private void slime$height(CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(cir.getReturnValueI() + 8);
    }

    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void slime$draw(GuiGraphicsExtractor ctx, Font font, long time, CallbackInfo ci) {
        ci.cancel();
        Toast t = (Toast) this;
        int w = t.width(), h = t.height(), accent = SlimeToast.TIP;
        SlimeToast.card(ctx, w, h, accent);
        SlimeToast.iconBox(ctx, 7, 7, accent);
        icon.extractRenderState(ctx, 7, 7);
        SlimeToast.label(ctx, "Tip", 33, 6, accent);
        for (int i = 0; i < lines.size(); i++)
            Render2D.text(ctx, SlimeToast.plain(lines.get(i)), 33, 15 + i * 11, i == 0 ? Render2D.TEXT : 0xFFB4C2B9, 1, false);
        if (progressable) SlimeToast.bar(ctx, w, h, progress, accent);
        SlimeToast.badge(ctx, w);
    }
}
