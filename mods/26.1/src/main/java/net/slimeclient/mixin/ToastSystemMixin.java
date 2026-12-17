package net.slimeclient.mixin;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.slimeclient.util.Render2D;
import net.slimeclient.util.SlimeToast;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/**
 * System messages (the client's own: Battle Pass level, new Item Shop, waypoints, … and Minecraft's: low disk space,
 * …) in the Slime look: the Slime logo, "SLIME CLIENT" or "NOTICE" as the label, then the title and the message.
 */
@Mixin(SystemToast.class)
public abstract class ToastSystemMixin {
    @Shadow private List<FormattedCharSequence> messageLines;
    @Unique private Component slime$title = Component.empty();

    @Inject(method = "<init>", at = @At("RETURN"))
    private void slime$init(SystemToast.SystemToastId id, Component title, Component message, CallbackInfo ci) {
        slime$title = title == null ? Component.empty() : title;
    }

    @Inject(method = "reset", at = @At("HEAD"))
    private void slime$reset(Component title, Component message, CallbackInfo ci) {
        slime$title = title == null ? Component.empty() : title;
    }

    /** the icon on the left */
    @Inject(method = "width", at = @At("RETURN"), cancellable = true)
    private void slime$width(CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(Math.max(160, cir.getReturnValueI() + 16));
    }

    /** the label on top, one title line */
    @Inject(method = "height", at = @At("RETURN"), cancellable = true)
    private void slime$height(CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(29 + Math.max(1, messageLines.size()) * 11);
    }

    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void slime$draw(GuiGraphicsExtractor ctx, Font font, long time, CallbackInfo ci) {
        ci.cancel();
        Toast t = (Toast) this;
        int w = t.width(), h = t.height(), accent = Render2D.ACCENT;
        boolean ours = SlimeToast.ours(t.getToken());
        SlimeToast.card(ctx, w, h, accent);
        SlimeToast.logo(ctx, 8, 7, accent);
        SlimeToast.label(ctx, ours ? "Slime Client" : "Notice", 34, 6, accent);
        Render2D.text(ctx, SlimeToast.line(font, slime$title, w - 44), 34, 15, Render2D.TEXT, 1, false);
        for (int i = 0; i < messageLines.size(); i++)
            Render2D.text(ctx, messageLines.get(i), 34, 27 + i * 11, 0xFFB4C2B9, 1, false);
    }
}
