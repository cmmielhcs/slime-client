package net.slimeclient.mixin;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.FormattedCharSequence;
import net.slimeclient.cosmetic.ChatNames;
import org.joml.Matrix3x2fStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tab list entries (and other wrapped lines) with a Slime+ name: the name is drawn letter by letter like the nametag. */
@Mixin(GuiGraphicsExtractor.class)
public abstract class GuiTextMixin {
    @Inject(method = "text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;IIIZ)V", at = @At("HEAD"), cancellable = true)
    private void slime$styledNames(Font font, FormattedCharSequence text, int x, int y, int color, boolean shadow, CallbackInfo ci) {
        if (!ChatNames.styled(text)) return;
        ci.cancel();
        GuiGraphicsExtractor g = (GuiGraphicsExtractor) (Object) this;
        ChatNames.draw(text, x, y, new ChatNames.Pieces() {
            @Override
            public float width(FormattedCharSequence piece) {
                return font.width(piece);
            }

            @Override
            public void draw(FormattedCharSequence piece, float px, float py, float scale) {
                Matrix3x2fStack m = g.pose();
                m.pushMatrix();
                m.translate(px, py);
                if (scale != 1) {
                    float w = font.width(piece);
                    m.translate(w / 2f, 4);
                    m.scale(scale, scale);
                    m.translate(-w / 2f, -4);
                }
                g.text(font, piece, 0, 0, color, shadow); // a plain piece: not styled, so no recursion
                m.popMatrix();
            }
        });
    }
}