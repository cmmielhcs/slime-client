package net.slimeclient.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.FormattedCharSequence;
import net.slimeclient.cosmetic.ChatNames;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Chat lines and tab list entries with a Slime+ name: the name is drawn letter by letter like the nametag. */
@Mixin(GuiGraphics.class)
public abstract class DrawContextMixin {
    @Inject(method = "drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;IIIZ)I", at = @At("HEAD"), cancellable = true)
    private void slime$styledNames(Font tr, FormattedCharSequence text, int x, int y, int color, boolean shadow, CallbackInfoReturnable<Integer> cir) {
        if (!ChatNames.styled(text)) return;
        GuiGraphics ctx = (GuiGraphics) (Object) this;
        float end = ChatNames.draw(text, x, y, new ChatNames.Pieces() {
            @Override
            public float width(FormattedCharSequence piece) {
                return tr.width(piece);
            }

            @Override
            public void draw(FormattedCharSequence piece, float px, float py, float scale) {
                PoseStack m = ctx.pose();
                m.pushPose();
                m.translate(px, py, 0);
                if (scale != 1) {
                    float w = tr.width(piece);
                    m.translate(w / 2f, 4, 0);
                    m.scale(scale, scale, 1);
                    m.translate(-w / 2f, -4, 0);
                }
                ctx.drawString(tr, piece, 0, 0, color, shadow); // a plain piece: not styled, so no recursion
                m.popPose();
            }
        });
        cir.setReturnValue((int) Math.ceil(end));
    }
}