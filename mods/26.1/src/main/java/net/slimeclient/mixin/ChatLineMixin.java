package net.slimeclient.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ActiveTextCollector;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.TextAlignment;
import net.minecraft.util.FormattedCharSequence;
import net.slimeclient.cosmetic.ChatNames;
import org.joml.Matrix3x2f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Chat lines with a Slime+ name: the name is drawn letter by letter like the nametag above the head. */
@Mixin(targets = {"net.minecraft.client.gui.components.ChatComponent$DrawingBackgroundGraphicsAccess",
        "net.minecraft.client.gui.components.ChatComponent$DrawingFocusedGraphicsAccess"})
public class ChatLineMixin {
    @com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method = "handleMessage", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/ActiveTextCollector;accept(Lnet/minecraft/client/gui/TextAlignment;IILnet/minecraft/client/gui/ActiveTextCollector$Parameters;Lnet/minecraft/util/FormattedCharSequence;)V"))
    private void slime$styledNames(ActiveTextCollector c, TextAlignment align, int x, int y, ActiveTextCollector.Parameters p, FormattedCharSequence text, com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> slime$original) {
        if (!ChatNames.styled(text)) {
            c.accept(align, x, y, p, text);
            return;
        }
        Font font = Minecraft.getInstance().font;
        ChatNames.draw(text, x, y, new ChatNames.Pieces() {
            @Override
            public float width(FormattedCharSequence piece) {
                return font.width(piece);
            }

            @Override
            public void draw(FormattedCharSequence piece, float px, float py, float scale) {
                Matrix3x2f m = new Matrix3x2f(p.pose()).translate(px, py);
                if (scale != 1) {
                    float w = font.width(piece);
                    m.translate(w / 2f, 4).scale(scale).translate(-w / 2f, -4);
                }
                c.accept(TextAlignment.LEFT, 0, 0, p.withPose(m), piece);
            }
        });
    }
}