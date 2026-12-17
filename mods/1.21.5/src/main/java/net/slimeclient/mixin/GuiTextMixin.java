package net.slimeclient.mixin;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.FormattedCharSequence;
import net.slimeclient.cosmetic.ChatNames;
import com.mojang.blaze3d.vertex.PoseStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tab list entries (and other wrapped lines) with a Slime+ name: the name is drawn letter by letter like the nametag. */
@Mixin(GuiGraphics.class)
public abstract class GuiTextMixin {
    @Inject(method = "drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;IIIZ)I", at = @At("HEAD"), cancellable = true)
    private void slime$styledNames(Font font, FormattedCharSequence text, int x, int y, int color, boolean shadow, org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Integer> ci) {
        if (!ChatNames.styled(text)) return;
        ci.setReturnValue(x + font.width(text));
        GuiGraphics g = (GuiGraphics) (Object) this;
        ChatNames.draw(text, x, y, new ChatNames.Pieces() {
            @Override
            public float width(FormattedCharSequence piece) {
                return font.width(piece);
            }

            @Override
            public void draw(FormattedCharSequence piece, float px, float py, float scale) {
                PoseStack m = g.pose();
                m.pushPose();
                m.translate(px, py, 0);
                if (scale != 1) {
                    float w = font.width(piece);
                    m.translate(w / 2f, 4, 0);
                    m.scale(scale, scale, 1);
                    m.translate(-w / 2f, -4, 0);
                }
                g.drawString(font, piece, 0, 0, color, shadow); // a plain piece: not styled, so no recursion
                m.popPose();
            }
        });
    }
}