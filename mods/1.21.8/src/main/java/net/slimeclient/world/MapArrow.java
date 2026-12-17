package net.slimeclient.world;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.slimeclient.SlimeClient;
import net.slimeclient.util.Render2D;

/**
 * The "you are here" arrow of the maps: a navigation arrow (blue, white rim, soft shadow), drawn once into a small
 * texture with smooth edges and then turned to where you look.
 */
public final class MapArrow {
    private MapArrow() {}

    public static final int S = 48;
    private static ResourceLocation id;
    private static final float[][] SHAPE = {{24, 3}, {43, 43}, {24, 34}, {5, 43}};

    public static ResourceLocation id() {
        if (id != null) return id;
        id = ResourceLocation.fromNamespaceAndPath(SlimeClient.MOD_ID, "minimap/arrow");
        DynamicTexture t = new DynamicTexture(() -> "Slime map arrow", S, S, false);
        NativeImage img = t.getPixels();
        for (int y = 0; y < S; y++) for (int x = 0; x < S; x++) img.setPixel(x, y, pixel(x, y));
        t.upload();
        Minecraft.getInstance().getTextureManager().register(id, t);
        return id;
    }

    /** Draws the arrow centred on the current pose origin, {@code size} wide, pointing up (north / ahead). */
    public static void draw(GuiGraphics ctx, float size) {
        Render2D.tinted(ctx, id(), -size / 2, -size / 2, size, size, 0, 0, S, S, S, S, 0xFFFFFFFF);
    }

    private static int pixel(int px, int py) {
        float a = 0, r = 0, g = 0, b = 0;
        int n = 4;
        for (int sy = 0; sy < n; sy++) {
            for (int sx = 0; sx < n; sx++) {
                float x = px + (sx + 0.5f) / n, y = py + (sy + 0.5f) / n;
                float d = dist(x, y);
                boolean in = inside(x, y);
                int c;
                float ca;
                if (in && d > 3.6f) {
                    // the fill: lighter left half, darker right half (a folded look)
                    boolean left = x < 24;
                    float t = Math.min(1, Math.max(0, (y - 3) / 40f));
                    c = left ? lerp(0xFF8CC8FF, 0xFF4AA3FF, t) : lerp(0xFF3A8DF0, 0xFF1F63C9, t);
                    ca = 1;
                } else if (in) {
                    c = 0xFFFFFFFF;
                    ca = 1;
                } else {
                    // shadow outside, a bit lower
                    float ds = dist(x, y - 1.5f);
                    boolean ins = inside(x, y - 1.5f);
                    float sh = ins ? 1 : Math.max(0, 1 - ds / 3.2f);
                    c = 0xFF000000;
                    ca = sh * 0.45f;
                }
                a += ca;
                r += ((c >> 16) & 255) * ca;
                g += ((c >> 8) & 255) * ca;
                b += (c & 255) * ca;
            }
        }
        if (a <= 0) return 0;
        int ia = Math.round(a / (n * n) * 255);
        return ia << 24 | Math.round(r / a) << 16 | Math.round(g / a) << 8 | Math.round(b / a);
    }

    private static int lerp(int c0, int c1, float t) {
        int r = (int) (((c0 >> 16) & 255) + (((c1 >> 16) & 255) - ((c0 >> 16) & 255)) * t);
        int g = (int) (((c0 >> 8) & 255) + (((c1 >> 8) & 255) - ((c0 >> 8) & 255)) * t);
        int b = (int) ((c0 & 255) + ((c1 & 255) - (c0 & 255)) * t);
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    private static boolean inside(float x, float y) {
        boolean in = false;
        for (int i = 0, j = SHAPE.length - 1; i < SHAPE.length; j = i++) {
            float xi = SHAPE[i][0], yi = SHAPE[i][1], xj = SHAPE[j][0], yj = SHAPE[j][1];
            if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) in = !in;
        }
        return in;
    }

    private static float dist(float x, float y) {
        float best = Float.MAX_VALUE;
        for (int i = 0, j = SHAPE.length - 1; i < SHAPE.length; j = i++) {
            float ax = SHAPE[j][0], ay = SHAPE[j][1], bx = SHAPE[i][0], by = SHAPE[i][1];
            float dx = bx - ax, dy = by - ay;
            float t = Math.max(0, Math.min(1, ((x - ax) * dx + (y - ay) * dy) / (dx * dx + dy * dy)));
            float ex = ax + dx * t - x, ey = ay + dy * t - y;
            best = Math.min(best, (float) Math.sqrt(ex * ex + ey * ey));
        }
        return best;
    }
}
