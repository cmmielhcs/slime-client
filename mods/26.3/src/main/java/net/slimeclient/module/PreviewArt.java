package net.slimeclient.module;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.slimeclient.util.Render2D;

/**
 * Little pixel figures and effects for the module previews in the settings (a player, a zombie, particles, a small
 * colourful scene). Only filled rectangles, so it looks the same on every Minecraft version.
 */
public final class PreviewArt {
    private PreviewArt() {}

    public static void rect(GuiGraphicsExtractor ctx, float x, float y, float w, float h, int argb) {
        if ((argb >>> 24) == 0 || w <= 0 || h <= 0) return;
        ctx.fill(Math.round(x), Math.round(y), Math.round(x + w), Math.round(y + h), argb);
    }

    /** Seconds on a clock for the preview animations. */
    public static float time() {
        return (System.currentTimeMillis() % 3_600_000L) / 1000f;
    }

    /** Stable pseudo-random 0..1. */
    public static float hash(int k, int salt) {
        int h = k * 374761393 + salt * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0xFFFFFF) / (float) 0xFFFFFF;
    }

    public static int saturate(int argb, float s) {
        int r = (argb >> 16) & 255, g = (argb >> 8) & 255, b = argb & 255;
        float l = r * 0.299f + g * 0.587f + b * 0.114f;
        int nr = clamp(l + (r - l) * s), ng = clamp(l + (g - l) * s), nb = clamp(l + (b - l) * s);
        return (argb & 0xFF000000) | (nr << 16) | (ng << 8) | nb;
    }

    private static int clamp(float v) {
        return Math.max(0, Math.min(255, Math.round(v)));
    }

    /**
     * A blocky humanoid, feet at (cx, feet), {@code u} screen pixels per Minecraft pixel. {@code zombie}: green skin;
     * {@code tint} != 0 draws it in one colour (outlines, afterimages). {@code sx} stretches it sideways.
     */
    public static void figure(GuiGraphicsExtractor ctx, float cx, float feet, float u, boolean zombie, int tint, float a, float sx) {
        int skin = zombie ? 0xFF5E9E4A : 0xFFC48E6A, hair = zombie ? 0xFF3F7432 : 0xFF4A2F1B, shirt = zombie ? 0xFF2FA7A0 : 0xFF2FA7A0,
                legs = zombie ? 0xFF4B3C8F : 0xFF3A3E9E, eye = zombie ? 0xFF1A1A1A : 0xFF3B4AA8;
        float ux = u * sx;
        java.util.function.IntUnaryOperator c = col -> Render2D.alpha(tint != 0 ? tint : col, a);
        float x0 = cx - 4 * ux;
        // legs, body, arms, head (Minecraft pixel boxes)
        rect(ctx, x0, feet - 12 * u, 4 * ux, 12 * u, c.applyAsInt(legs));
        rect(ctx, x0 + 4 * ux, feet - 12 * u, 4 * ux, 12 * u, c.applyAsInt(shade(legs, 0.85f)));
        rect(ctx, x0, feet - 24 * u, 8 * ux, 12 * u, c.applyAsInt(shirt));
        rect(ctx, x0 - 4 * ux, feet - 24 * u, 4 * ux, 12 * u, c.applyAsInt(zombie ? shirt : skin));
        rect(ctx, x0 + 8 * ux, feet - 24 * u, 4 * ux, 12 * u, c.applyAsInt(zombie ? shirt : skin));
        rect(ctx, x0 - 4 * ux, feet - 16 * u, 4 * ux, 4 * u, c.applyAsInt(skin));
        rect(ctx, x0 + 8 * ux, feet - 16 * u, 4 * ux, 4 * u, c.applyAsInt(skin));
        rect(ctx, x0, feet - 32 * u, 8 * ux, 8 * u, c.applyAsInt(skin));
        rect(ctx, x0, feet - 32 * u, 8 * ux, 2 * u, c.applyAsInt(hair));
        if (tint == 0) {
            rect(ctx, x0 + 1 * ux, feet - 28 * u, 2 * ux, 1 * u, Render2D.alpha(0xFFFFFFFF, a));
            rect(ctx, x0 + 5 * ux, feet - 28 * u, 2 * ux, 1 * u, Render2D.alpha(0xFFFFFFFF, a));
            rect(ctx, x0 + 2 * ux, feet - 28 * u, 1 * ux, 1 * u, Render2D.alpha(eye, a));
            rect(ctx, x0 + 6 * ux, feet - 28 * u, 1 * ux, 1 * u, Render2D.alpha(eye, a));
        }
    }

    /** The figure with a 1-pixel glowing outline around it (like the vanilla glow effect). */
    public static void outlined(GuiGraphicsExtractor ctx, float cx, float feet, float u, boolean zombie, int outline, float a) {
        float o = Math.max(1, u * 0.7f);
        for (int[] d : new int[][]{{-1, 0}, {1, 0}, {0, -1}, {0, 1}}) figure(ctx, cx + d[0] * o, feet + d[1] * o, u, zombie, outline | 0xFF000000, a, 1);
        figure(ctx, cx, feet, u, zombie, 0, a, 1);
    }

    public static int shade(int argb, float f) {
        int r = Math.min(255, Math.round(((argb >> 16) & 255) * f)), g = Math.min(255, Math.round(((argb >> 8) & 255) * f)),
                b = Math.min(255, Math.round((argb & 255) * f));
        return (argb & 0xFF000000) | (r << 16) | (g << 8) | b;
    }

    /** A small heart (5 × 4 pixels of size p) for heart particles. */
    public static void heart(GuiGraphicsExtractor ctx, float x, float y, float p, int col) {
        rect(ctx, x, y, p * 2, p, col);
        rect(ctx, x + p * 3, y, p * 2, p, col);
        rect(ctx, x, y + p, p * 5, p, col);
        rect(ctx, x + p, y + p * 2, p * 3, p, col);
        rect(ctx, x + p * 2, y + p * 3, p, p, col);
    }

    /** A cut gem (diamond item look), centred, {@code s} its size. */
    public static void gem(GuiGraphicsExtractor ctx, float cx, float cy, float s, int base, float a) {
        float p = s / 8;
        int light = Render2D.lerpColor(base, 0xFFFFFFFF, 0.55f), dark = shade(base, 0.55f);
        int[][] rows = {{2, 4}, {1, 6}, {0, 8}, {1, 6}, {2, 4}, {3, 2}};
        for (int r = 0; r < rows.length; r++) {
            float x = cx - s / 2 + rows[r][0] * p, y = cy - s / 2 + (r + 1) * p;
            rect(ctx, x, y, rows[r][1] * p, p, Render2D.alpha(r < 2 ? light : r > 3 ? dark : base, a));
        }
    }

    /** A colourful scene (sky, sun, hills, flowers, a tree, water) with every colour run through {@code sat}. */
    public static void scene(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float a, float sat) {
        java.util.function.IntUnaryOperator c = col -> Render2D.alpha(saturate(col, sat), a);
        float ground = y + h * 0.62f;
        ctx.fillGradient((int) x, (int) y, (int) (x + w), (int) ground, c.applyAsInt(0xFF3F7FE0), c.applyAsInt(0xFFA6D2FF));
        rect(ctx, x + w * 0.72f, y + h * 0.14f, 10, 10, c.applyAsInt(0xFFFFE15A));
        rect(ctx, x, ground, w, h * 0.12f, c.applyAsInt(0xFF4FB33A));
        rect(ctx, x, ground + h * 0.12f, w * 0.55f, y + h - ground - h * 0.12f, c.applyAsInt(0xFF7A5536));
        rect(ctx, x + w * 0.55f, ground + h * 0.12f, w * 0.45f, y + h - ground - h * 0.12f, c.applyAsInt(0xFF2E6FD8));
        // a tree
        float tx = x + w * 0.18f;
        rect(ctx, tx, ground - 18, 5, 18, c.applyAsInt(0xFF6B4A2A));
        rect(ctx, tx - 8, ground - 32, 21, 15, c.applyAsInt(0xFF2F8F2A));
        // flowers
        int[] cols = {0xFFE8313A, 0xFFFFD21F, 0xFFB04DFF, 0xFFFF7AC8, 0xFF3FA9FF};
        for (int i = 0; i < 7; i++) {
            float fx = x + w * (0.34f + i * 0.045f), fy = ground + 2 + (i % 2) * 3;
            rect(ctx, fx + 1, fy + 2, 1, 4, c.applyAsInt(0xFF2C7A22));
            rect(ctx, fx, fy, 3, 3, c.applyAsInt(cols[i % cols.length]));
        }
    }
}
