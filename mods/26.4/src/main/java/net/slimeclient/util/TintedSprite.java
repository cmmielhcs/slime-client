package net.slimeclient.util;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.slimeclient.lyrics.LyricsTextures;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/**
 * Minecraft's own HUD icons in any colour. The icon is read from the resources, so a texture pack's hearts stay that
 * pack's hearts: its brightness goes into one texture that takes the colour, and what is pale in it (the shine of a
 * heart) into a second one drawn over that, so the shading stays the same whatever the colour.
 */
public final class TintedSprite {
    private TintedSprite() {}

    /** Scaled up so that the smoothing of these textures does not blur the icon's pixels. */
    private static final int SIZE = 72;

    private record Layers(Identifier base, Identifier shine) {}

    private static final Map<String, Layers> LOADED = new HashMap<>();
    private static int packs;

    private static Layers layers(String sprite) {
        Minecraft mc = Minecraft.getInstance();
        int now = mc.getResourcePackRepository().getSelectedIds().hashCode();
        if (now != packs) {
            packs = now;
            for (Layers l : LOADED.values()) {
                if (l == null) continue;
                mc.getTextureManager().release(l.base);
                if (l.shine != null) mc.getTextureManager().release(l.shine);
            }
            LOADED.clear();
        }
        if (!LOADED.containsKey(sprite)) LOADED.put(sprite, load(mc, sprite));
        return LOADED.get(sprite);
    }

    private static Layers load(Minecraft mc, String sprite) {
        try {
            var resource = mc.getResourceManager().getResource(Identifier.withDefaultNamespace("textures/gui/sprites/" + sprite + ".png"));
            if (resource.isEmpty()) return null;
            BufferedImage image;
            try (InputStream in = resource.get().open()) {
                image = javax.imageio.ImageIO.read(in);
            }
            // an animated icon holds its frames one below the other
            int side = image.getWidth();
            float[] value = new float[side * side], pale = new float[side * side];
            int[] alpha = new int[side * side];
            float brightest = 0.01f, colour = 0;
            int seen = 0;
            for (int y = 0; y < side; y++) for (int x = 0; x < side; x++) {
                int c = image.getRGB(x, y), i = y * side + x;
                float[] hsb = Color.RGBtoHSB(c >> 16 & 255, c >> 8 & 255, c & 255, null);
                alpha[i] = c >>> 24;
                value[i] = hsb[2];
                pale[i] = 1 - hsb[1];
                if (alpha[i] == 0) continue;
                brightest = Math.max(brightest, hsb[2]);
                colour += hsb[1];
                seen++;
            }
            // a grey icon has no pale parts, all of it takes the colour
            boolean shines = seen > 0 && colour / seen > 0.3f;
            int scale = Math.max(1, SIZE / side), full = side * scale;
            int[] base = new int[full * full], shine = new int[full * full];
            for (int y = 0; y < full; y++) for (int x = 0; x < full; x++) {
                int i = y / scale * side + x / scale, v = Math.round(value[i] / brightest * 255);
                int rgb = v << 16 | v << 8 | v;
                base[y * full + x] = alpha[i] << 24 | rgb;
                shine[y * full + x] = Math.round(alpha[i] * pale[i]) << 24 | rgb;
            }
            return new Layers(LyricsTextures.texture(full, full, base), shines ? LyricsTextures.texture(full, full, shine) : null);
        } catch (Exception e) {
            return null;
        }
    }

    /** The icon, or the part of it from {@code from} to {@code to} (0..1 across), in a colour. */
    public static void draw(GuiGraphicsExtractor ctx, String sprite, int x, int y, int size, float from, float to, int color) {
        Layers l = layers(sprite);
        if (l == null) return;
        int full = SIZE, u = Math.round(from * full), w = Math.round(to * full) - u;
        float left = x + size * from, width = size * (to - from);
        Render2D.tinted(ctx, l.base, left, y, width, size, u, 0, w, full, full, full, color);
        if (l.shine != null) Render2D.tinted(ctx, l.shine, left, y, width, size, u, 0, w, full, full, full, color & 0xFF000000 | 0xFFFFFF);
    }

    /** The icon exactly as Minecraft draws it. */
    public static void vanilla(GuiGraphicsExtractor ctx, String sprite, int x, int y) {
        ctx.blitSprite(net.minecraft.client.gui.GuiPipeline.TEXTURED, Identifier.withDefaultNamespace(sprite), x, y, 9, 9);
    }

    public static void draw(GuiGraphicsExtractor ctx, String sprite, int x, int y, int size, int color) {
        draw(ctx, sprite, x, y, size, 0, 1, color);
    }
}
