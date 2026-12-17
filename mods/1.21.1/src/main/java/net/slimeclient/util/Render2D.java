package net.slimeclient.util;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/** Anti-aliased rounded shapes drawn in physical pixels so corners stay crisp at any GUI scale. */
public final class Render2D {
    public static final int ACCENT = 0xFF7CFF6B;
    public static final int ACCENT_DARK = 0xFF2FB24A;
    public static final int TEXT = 0xFFF2F5F3;
    public static final int SUBTEXT = 0xFF8C9A90;

    private Render2D() {}

    public static int alpha(int argb, float a) {
        int al = Math.round(((argb >>> 24) & 0xFF) * Math.max(0, Math.min(1, a)));
        return (al << 24) | (argb & 0xFFFFFF);
    }

    /** Text colours below alpha 4 are treated as opaque by Minecraft; keep them visible-but-faint instead. */
    public static int textAlpha(int argb, float a) {
        int c = alpha(argb, a);
        return ((c >>> 24) < 5) ? (5 << 24) | (argb & 0xFFFFFF) : c;
    }

    public static int lerpColor(int a, int b, float t) {
        t = Math.max(0, Math.min(1, t));
        int aa = a >>> 24, ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255;
        int ba = b >>> 24, br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
        return ((int) (aa + (ba - aa) * t) << 24) | ((int) (ar + (br - ar) * t) << 16)
                | ((int) (ag + (bg - ag) * t) << 8) | (int) (ab + (bb - ab) * t);
    }

    public static int chroma(float offset) {
        float hue = ((System.currentTimeMillis() % 4000L) / 4000f + offset) % 1f;
        return 0xFF000000 | java.awt.Color.HSBtoRGB(hue, 0.55f, 1f);
    }

    public static void roundRect(GuiGraphics ctx, float x, float y, float w, float h, float r, int color) {
        if (w <= 0 || h <= 0 || (color >>> 24) == 0) return;
        double s = Minecraft.getInstance().getWindow().getGuiScale();
        PoseStack m = ctx.pose();
        m.pushPose();
        m.scale((float) (1 / s), (float) (1 / s), 1);
        int X = (int) Math.round(x * s), Y = (int) Math.round(y * s);
        int W = (int) Math.round(w * s), H = (int) Math.round(h * s);
        float R = (float) Math.min(r * s, Math.min(W, H) / 2.0);
        int ri = (int) Math.ceil(R);
        float baseA = ((color >>> 24) & 0xFF) / 255f;
        // one batched draw call for the whole shape instead of one per pixel row
        ctx.drawManaged(() -> {
            if (H - 2 * ri > 0) ctx.fill(X, Y + ri, X + W, Y + H - ri, color);
            for (int i = 0; i < ri; i++) {
                float dy = R - i - 0.5f;
                float dx = R - (float) Math.sqrt(Math.max(0, R * R - dy * dy));
                int inset = (int) Math.floor(dx);
                float cover = 1f - (dx - inset);
                int top = Y + i, bot = Y + H - 1 - i;
                ctx.fill(X + inset + 1, top, X + W - inset - 1, top + 1, color);
                if (bot != top) ctx.fill(X + inset + 1, bot, X + W - inset - 1, bot + 1, color);
                int aa = alpha(color | 0xFF000000, baseA * cover);
                ctx.fill(X + inset, top, X + inset + 1, top + 1, aa);
                ctx.fill(X + W - inset - 1, top, X + W - inset, top + 1, aa);
                if (bot != top) {
                    ctx.fill(X + inset, bot, X + inset + 1, bot + 1, aa);
                    ctx.fill(X + W - inset - 1, bot, X + W - inset, bot + 1, aa);
                }
            }
        });
        m.popPose();
    }

    /** Outline drawn as a ring of four strips plus rounded corners. */
    public static void roundOutline(GuiGraphics ctx, float x, float y, float w, float h, float r, float t, int color) {
        roundRect(ctx, x, y, w, t, Math.min(r, t), color);
        roundRect(ctx, x, y + h - t, w, t, Math.min(r, t), color);
        roundRect(ctx, x, y + t, t, h - 2 * t, 0, color);
        roundRect(ctx, x + w - t, y + t, t, h - 2 * t, 0, color);
    }

    public static final ResourceLocation GLOW = ResourceLocation.fromNamespaceAndPath("slimeclient", "textures/gui/glow.png");

    /**
     * Soft glow around a rectangle, drawn as a 9-slice of a pre-blurred radial texture (9 quads), so it
     * costs next to nothing compared to layering anti-aliased shapes.
     */
    public static void glow(GuiGraphics ctx, float x, float y, float w, float h, float r, int color, float size) {
        float a = ((color >>> 24) & 0xFF) / 255f;
        if (a <= 0.003f || size <= 0) return;
        int c = (Math.round(a * 0.42f * 255) << 24) | (color & 0xFFFFFF);
        float e = size + r, x0 = x - size, y0 = y - size, x1 = x + w + size, y1 = y + h + size;
        float mw = Math.max(0, x1 - x0 - 2 * e), mh = Math.max(0, y1 - y0 - 2 * e);
        tinted(ctx, GLOW, x0, y0, e, e, 0, 0, 32, 32, 64, 64, c);
        tinted(ctx, GLOW, x1 - e, y0, e, e, 32, 0, 32, 32, 64, 64, c);
        tinted(ctx, GLOW, x0, y1 - e, e, e, 0, 32, 32, 32, 64, 64, c);
        tinted(ctx, GLOW, x1 - e, y1 - e, e, e, 32, 32, 32, 32, 64, 64, c);
        if (mw > 0) {
            tinted(ctx, GLOW, x0 + e, y0, mw, e, 31, 0, 2, 32, 64, 64, c);
            tinted(ctx, GLOW, x0 + e, y1 - e, mw, e, 31, 32, 2, 32, 64, 64, c);
        }
        if (mh > 0) {
            tinted(ctx, GLOW, x0, y0 + e, e, mh, 0, 31, 32, 2, 64, 64, c);
            tinted(ctx, GLOW, x1 - e, y0 + e, e, mh, 32, 31, 32, 2, 64, 64, c);
        }
        if (mw > 0 && mh > 0) tinted(ctx, GLOW, x0 + e, y0 + e, mw, mh, 31, 31, 2, 2, 64, 64, c);
    }

    /** Texture region tinted with an ARGB colour. */
    public static void tinted(GuiGraphics ctx, ResourceLocation id, float x, float y, float w, float h,
                              int u, int v, int rw, int rh, int tw, int th, int argb) {
        RenderSystem.enableBlend();
        RenderSystem.setShaderColor(((argb >> 16) & 255) / 255f, ((argb >> 8) & 255) / 255f, (argb & 255) / 255f, (argb >>> 24) / 255f);
        PoseStack m = ctx.pose();
        m.pushPose();
        m.translate(x, y, 0);
        m.scale(w / rw, h / rh, 1);
        ctx.blit(id, 0, 0, rw, rh, u, v, rw, rh, tw, th);
        m.popPose();
        RenderSystem.setShaderColor(1, 1, 1, 1);
    }

    public static void text(GuiGraphics ctx, String s, float x, float y, int color, float scale, boolean shadow) {
        Font tr = Minecraft.getInstance().font;
        PoseStack m = ctx.pose();
        m.pushPose();
        m.translate(x, y, 0);
        m.scale(scale, scale, 1);
        ctx.drawString(tr, s, 0, 0, color, shadow);
        m.popPose();
    }

    public static void centeredText(GuiGraphics ctx, String s, float cx, float y, int color, float scale, boolean shadow) {
        text(ctx, s, cx - width(s) * scale / 2f, y, color, scale, shadow);
    }

    public static int width(String s) {
        return Minecraft.getInstance().font.width(s);
    }

    public static List<String> wrap(String text, float maxWidth, float scale) {
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            String probe = line.isEmpty() ? word : line + " " + word;
            if (width(probe) * scale > maxWidth && !line.isEmpty()) {
                lines.add(line.toString());
                line = new StringBuilder(word);
            } else {
                line = new StringBuilder(probe);
            }
        }
        if (!line.isEmpty()) lines.add(line.toString());
        return lines;
    }

    public static void texture(GuiGraphics ctx, ResourceLocation id, float x, float y, float w, float h,
                               int u, int v, int rw, int rh, int tw, int th, float alpha) {
        RenderSystem.enableBlend();
        RenderSystem.setShaderColor(1, 1, 1, alpha);
        PoseStack m = ctx.pose();
        m.pushPose();
        m.translate(x, y, 0);
        m.scale(w / rw, h / rh, 1);
        ctx.blit(id, 0, 0, rw, rh, u, v, rw, rh, tw, th);
        m.popPose();
        RenderSystem.setShaderColor(1, 1, 1, 1);
    }

    /** Animated toggle switch. {@code t} is 0 (off) to 1 (on). */
    public static void toggle(GuiGraphics ctx, float x, float y, float t, float alpha) {
        float w = 20, h = 11;
        roundRect(ctx, x, y, w, h, h / 2, alpha(lerpColor(0xFF2A332D, ACCENT_DARK, t), alpha));
        float k = h - 3;
        float kx = x + 1.5f + (w - k - 3) * t;
        roundRect(ctx, kx, y + 1.5f, k, k, k / 2, alpha(lerpColor(0xFF9AA59D, 0xFFFFFFFF, t), alpha));
    }

    public static boolean hovered(double mx, double my, float x, float y, float w, float h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }
}
