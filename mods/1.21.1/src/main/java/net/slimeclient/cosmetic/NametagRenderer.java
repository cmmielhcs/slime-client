package net.slimeclient.cosmetic;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import org.joml.Matrix4f;

/** Draws a name letter by letter with a {@link NametagStyle} – in the world and in GUI previews. */
public final class NametagRenderer {
    private NametagRenderer() {}

    public static float time() {
        return (System.nanoTime() % 1_000_000_000_000L) / 1e9f;
    }

    private static Component letter(String s, boolean bold) {
        Component t = Component.literal(s);
        return bold ? t.copy().withStyle(st -> st.withBold(true)) : t;
    }

    public static int width(Font tr, String name, boolean bold) {
        return tr.width(letter(name, bold));
    }

    /**
     * World nametag, already positioned/rotated/scaled like vanilla. Draws the background box with a
     * faint see-through copy (so the tag still shows through walls), then every letter on top.
     */
    public static void renderWorld(PoseStack m, MultiBufferSource vcp, Font tr, String name, NametagStyle style,
                                   int y, boolean sneaky, int light) {
        Matrix4f mat = m.last().pose();
        float bgOpacity = Minecraft.getInstance().options.getBackgroundOpacity(0.25f);
        int bg = (int) (bgOpacity * 255f) << 24;
        Component full = letter(name, style.bold());
        float x0 = -tr.width(full) / 2f;
        // only the background box: a visible copy of the whole name showed up as a ghost/shadow behind the moving letters
        tr.drawInBatch(full, x0, y, sneaky ? 0x20FFFFFF : 0x04FFFFFF, false, mat, vcp, sneaky ? Font.DisplayMode.NORMAL : Font.DisplayMode.SEE_THROUGH, bg, light);
        if (sneaky) return;
        drawLetters(name, style, x0, y, (s, x, ly, color, scale) -> {
            m.pushPose();
            m.translate(x, ly, -0.01f);
            if (scale != 1) {
                float w = tr.width(letter(s, style.bold()));
                m.translate(w / 2f, 4, 0);
                m.scale(scale, scale, 1);
                m.translate(-w / 2f, -4, 0);
            }
            tr.drawInBatch(letter(s, style.bold()), 0, 0, color, false, m.last().pose(), vcp, Font.DisplayMode.NORMAL, 0, light);
            m.popPose();
        });
    }

    /** GUI preview at (x, y) – top-left of the name. */
    public static void renderGui(GuiGraphics ctx, String name, NametagStyle style, float x, float y, float alpha) {
        Font tr = Minecraft.getInstance().font;
        drawLetters(name, style, x, y, (s, lx, ly, color, scale) -> {
            var m = ctx.pose();
            m.pushPose();
            m.translate(lx, ly, 0);
            if (scale != 1) {
                float w = tr.width(letter(s, style.bold()));
                m.translate(w / 2f, 4, 0);
                m.scale(scale, scale, 1);
                m.translate(-w / 2f, -4, 0);
            }
            int a = Math.max(5, Math.round(alpha * 255));
            ctx.drawString(tr, letter(s, style.bold()), 0, 0, (a << 24) | (color & 0xFFFFFF), true);
            m.popPose();
        });
    }

    private interface LetterSink {
        void draw(String letter, float x, float y, int color, float scale);
    }

    private static void drawLetters(String name, NametagStyle style, float x0, float y0, LetterSink sink) {
        Font tr = Minecraft.getInstance().font;
        float t = time(), x = x0;
        int[] cps = name.codePoints().toArray();
        for (int i = 0; i < cps.length; i++) {
            String s = new String(Character.toChars(cps[i]));
            float[] off = style.offsetAt(i, t);
            float lx = x + off[0] + style.glitchShift(i, t), ly = y0 + off[1], split = style.chromaticSplit(i, t);
            if (split > 0) {
                // chromatic aberration: a red copy to the left, a cyan one to the right, the letter on top
                sink.draw(s, lx - split, ly, NametagStyle.CHROMA_RED, off[2]);
                sink.draw(s, lx + split, ly + split * 0.25f, NametagStyle.CHROMA_CYAN, off[2]);
            }
            sink.draw(s, lx, ly, style.colorAt(i, cps.length, t), off[2]);
            x += tr.width(letter(s, style.bold()));
        }
    }
}
