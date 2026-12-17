package net.slimeclient.module;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.slimeclient.util.Render2D;

/** Tiny stylised Minecraft scene used behind the live previews in module settings. */
public final class PreviewScene {
    private PreviewScene() {}

    /** Sky for a time of day (0 = 6:00, 6000 = noon, 18000 = midnight) with sun/moon, grass and dirt. */
    public static void backdrop(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float a, long time) {
        double day = Math.cos(((time % 24000) - 6000) / 24000.0 * Math.PI * 2) * 0.5 + 0.5; // 1 = noon, 0 = midnight
        int skyTop = Render2D.lerpColor(0xFF0B1030, 0xFF4F86D6, (float) day);
        int skyBottom = Render2D.lerpColor(0xFF1A1F45, 0xFFA9CCF2, (float) day);
        // sunrise / sunset glow
        double edge = Math.max(0, 1 - Math.abs(day - 0.5) * 4);
        skyBottom = Render2D.lerpColor(skyBottom, 0xFFF29A5B, (float) edge * 0.7f);
        int X0 = (int) x, Y0 = (int) y, X1 = (int) (x + w), Y1 = (int) (y + h);
        float ground = y + h * 0.68f;
        ctx.fillGradient(X0, Y0, X1, (int) ground, Render2D.alpha(skyTop, a), Render2D.alpha(skyBottom, a));

        // sun (day) or moon (night) travelling across the sky
        double ang = ((time % 24000) / 24000.0) * Math.PI * 2;
        float bx = x + w / 2 + (float) Math.cos(ang) * w * 0.38f;
        float by = ground - (float) Math.sin(ang) * h * 0.5f;
        if (by < ground - 4) Render2D.roundRect(ctx, bx - 5, by - 5, 10, 10, 1, Render2D.alpha(0xFFFFE680, a));
        float mxp = x + w / 2 - (float) Math.cos(ang) * w * 0.38f, myp = ground + (float) Math.sin(ang) * h * 0.5f;
        if (myp < ground - 4) Render2D.roundRect(ctx, mxp - 4, myp - 4, 8, 8, 1, Render2D.alpha(0xFFDDE6F0, a));

        // terrain: grass strip with a little height noise, dirt below
        int light = (int) (0.45f * 255 + day * 0.55f * 255);
        for (int i = 0; X0 + i * 8 < X1; i++) {
            int bump = (int) (Math.sin(i * 1.7) * 2 + Math.sin(i * 0.6) * 3);
            int gx = X0 + i * 8, gy = (int) ground + bump;
            ctx.fill(gx, gy, Math.min(X1, gx + 8), gy + 4, Render2D.alpha(shade(0xFF5DA83A, light), a));
            ctx.fill(gx, gy + 4, Math.min(X1, gx + 8), Y1, Render2D.alpha(shade((i % 2 == 0) ? 0xFF7A5536 : 0xFF6E4B30, light), a));
        }
    }

    /** A simple isometric-looking block centred at (cx, cy). */
    public static void block(GuiGraphicsExtractor ctx, float cx, float cy, float s, float a) {
        float x = cx - s / 2, y = cy - s / 2;
        ctx.fill((int) x, (int) (y + s * 0.25f), (int) (x + s), (int) (y + s), Render2D.alpha(0xFF7A5536, a));
        ctx.fill((int) x, (int) y, (int) (x + s), (int) (y + s * 0.3f), Render2D.alpha(0xFF6BBF45, a));
        ctx.fill((int) x, (int) (y + s * 0.3f), (int) (x + s), (int) (y + s * 0.4f), Render2D.alpha(0xFF4F9A33, a));
    }

    private static int shade(int argb, int light) {
        int r = ((argb >> 16) & 255) * light / 255, g = ((argb >> 8) & 255) * light / 255, b = (argb & 255) * light / 255;
        return (argb & 0xFF000000) | (r << 16) | (g << 8) | b;
    }
}
