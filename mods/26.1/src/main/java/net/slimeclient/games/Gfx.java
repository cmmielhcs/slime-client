package net.slimeclient.games;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.slimeclient.util.Render2D;

/** Drawing helpers for the minigames: everything is rectangles, circles, sprites and text, so it runs on every version. */
public final class Gfx {
    private Gfx() {}

    public static void rect(GuiGraphicsExtractor ctx, float x, float y, float w, float h, int c) {
        Render2D.roundRect(ctx, x, y, w, h, 0, c);
    }

    public static void round(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float r, int c) {
        Render2D.roundRect(ctx, x, y, w, h, r, c);
    }

    public static void outline(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float r, float t, int c) {
        Render2D.roundOutline(ctx, x, y, w, h, r, t, c);
    }

    public static void circle(GuiGraphicsExtractor ctx, float cx, float cy, float r, int c) {
        if (r <= 0) return;
        Render2D.roundRect(ctx, cx - r, cy - r, r * 2, r * 2, r, c);
    }

    public static void ring(GuiGraphicsExtractor ctx, float cx, float cy, float r, float t, int c) {
        if (r <= 0) return;
        Render2D.roundOutline(ctx, cx - r, cy - r, r * 2, r * 2, r, t, c);
    }

    public static void glow(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float r, int c, float size) {
        Render2D.glow(ctx, x, y, w, h, r, c, size);
    }

    public static void text(GuiGraphicsExtractor ctx, String s, float x, float y, int c, float scale) {
        Render2D.text(ctx, s, x, y, c, scale, false);
    }

    public static void shadowText(GuiGraphicsExtractor ctx, String s, float x, float y, int c, float scale) {
        Render2D.text(ctx, s, x, y, c, scale, true);
    }

    public static void center(GuiGraphicsExtractor ctx, String s, float cx, float y, int c, float scale) {
        Render2D.centeredText(ctx, s, cx, y, c, scale, false);
    }

    public static void centerShadow(GuiGraphicsExtractor ctx, String s, float cx, float y, int c, float scale) {
        Render2D.centeredText(ctx, s, cx, y, c, scale, true);
    }

    public static float width(String s, float scale) {
        return Render2D.width(s) * scale;
    }

    public static int alpha(int c, float a) {
        return Render2D.alpha(c, a);
    }

    public static int mix(int a, int b, float t) {
        return Render2D.lerpColor(a, b, t);
    }

    /** Brightness times {@code f} (above 1 goes towards white). */
    public static int shade(int c, float f) {
        if (f > 1) return mix(c, 0xFFFFFFFF | (c & 0xFF000000), Math.min(1, f - 1));
        int r = (int) (((c >> 16) & 255) * f), g = (int) (((c >> 8) & 255) * f), b = (int) ((c & 255) * f);
        return (c & 0xFF000000) | r << 16 | g << 8 | b;
    }

    public static int hsv(float h, float s, float v) {
        return 0xFF000000 | java.awt.Color.HSBtoRGB(h, s, v);
    }

    /** A glossy jelly block: base colour, a lighter top, a darker bottom and a little shine. */
    public static void block(GuiGraphicsExtractor ctx, float x, float y, float s, int c, float a) {
        float r = Math.max(1, s * 0.18f);
        round(ctx, x, y, s, s, r, alpha(shade(c, 0.62f), a));
        round(ctx, x, y, s, s - Math.max(1, s * 0.12f), r, alpha(c, a));
        round(ctx, x + s * 0.12f, y + s * 0.1f, s * 0.76f, s * 0.36f, r * 0.8f, alpha(shade(c, 1.28f), a * 0.8f));
        round(ctx, x + s * 0.18f, y + s * 0.16f, Math.max(1, s * 0.16f), Math.max(1, s * 0.12f), s * 0.06f, alpha(0xFFFFFFFF, a * 0.85f));
    }

    /**
     * A pixel sprite: rows of characters, '#' = fill, 'o' = outline colour, 'w' = white, 'k' = black, '.' = empty.
     * Drawn with a 1-pixel outline all around when {@code outline} is not 0.
     */
    public static void sprite(GuiGraphicsExtractor ctx, String[] rows, float x, float y, float px, int fill, int outline, float a) {
        if (outline != 0) {
            for (int r = 0; r < rows.length; r++) for (int c = 0; c < rows[r].length(); c++) {
                if (rows[r].charAt(c) == '.') continue;
                rect(ctx, x + (c - 1) * px, y + r * px, px * 3, px, alpha(outline, a));
                rect(ctx, x + c * px, y + (r - 1) * px, px, px * 3, alpha(outline, a));
            }
        }
        for (int r = 0; r < rows.length; r++) {
            String row = rows[r];
            int c = 0;
            while (c < row.length()) {
                char ch = row.charAt(c);
                int run = 1;
                while (c + run < row.length() && row.charAt(c + run) == ch) run++;
                int col = switch (ch) {
                    case '#' -> fill;
                    case 'o' -> outline;
                    case 'w' -> 0xFFFFFFFF;
                    case 'k' -> 0xFF101010;
                    case 'l' -> shade(fill, 1.35f);
                    case 'd' -> shade(fill, 0.7f);
                    default -> 0;
                };
                if (col != 0) rect(ctx, x + c * px, y + r * px, px * run, px, alpha(col, a));
                c += run;
            }
        }
    }

    /** A soft vertical gradient made of bands. */
    public static void gradient(GuiGraphicsExtractor ctx, float x, float y, float w, float h, int top, int bottom, int bands) {
        for (int i = 0; i < bands; i++) {
            float y0 = y + h * i / bands, y1 = y + h * (i + 1) / bands;
            rect(ctx, x, y0, w, y1 - y0 + 0.5f, mix(top, bottom, (i + 0.5f) / bands));
        }
    }

    /** A button; returns true when the pointer is over it. */
    public static boolean button(GuiGraphicsExtractor ctx, String label, float x, float y, float w, float h, float mx, float my, int color, boolean primary) {
        boolean hv = mx >= x && mx < x + w && my >= y && my < y + h;
        int base = primary ? (hv ? shade(color, 1.15f) : color) : (hv ? 0xFF26302A : 0xFF1A211D);
        if (primary && hv) glow(ctx, x, y, w, h, h / 2.6f, alpha(color, 0.5f), 6);
        round(ctx, x, y, w, h, Math.min(7, h / 2.6f), base);
        if (!primary) outline(ctx, x, y, w, h, Math.min(7, h / 2.6f), 1, hv ? alpha(color, 0.8f) : 0x30FFFFFF);
        float sc = Math.min(1, (h - 4) / 10f);
        center(ctx, label, x + w / 2, y + h / 2 - 4 * sc, primary ? 0xFF0B140E : (hv ? 0xFFFFFFFF : 0xFFD8E0DA), sc);
        return hv;
    }

    public static boolean in(float mx, float my, float x, float y, float w, float h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }
}
