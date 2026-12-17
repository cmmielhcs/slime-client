package net.slimeclient.cosmetic;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

/**
 * Gives a cape texture the vanilla elytra silhouette (2.22.10). The elytra is drawn from the cape texture's region
 * u 22-46, v 0-22 (box 10x20x2 at uv 22,0, cutout): a fully opaque region makes a fat block. Like the built-in capes
 * (tools/gen-cosmetics.js ELYTRA_SHAPE) only the back face (u 36-46) is filled, in the wing shape, painted from the
 * picture on the back of the cape, with thin darker edge pixels. Textures whose elytra already has a proper shape
 * are left alone.
 */
public final class ElytraShape {
    private ElytraShape() {}

    /** Opaque texels (x = u - 20, y = v) of the vanilla elytra layout. */
    private static final String[] SHAPE = {
            "...........#########.......", "............##.............", "..............########.....", "..............#########....",
            "...............#########...", "...............#########...", "...............#########...", "...............##########..",
            "...............##########..", "...............##########..", "...............##########..", "..#.............##########.",
            "..#.............##########.", "..#.............##########.", "..#.............##########.", "..#.............##########.",
            "..#..............#########.", "..#..............#########.", "..#..............#########.", "..#...............########.",
            "..#...............########.", "..#................#######.",
    };

    private static boolean inShape(int u, int v) {
        int x = u - 20;
        return v >= 0 && v < SHAPE.length && x >= 0 && x < SHAPE[v].length() && SHAPE[v].charAt(x) == '#';
    }

    /** The texture with a proper elytra, or the same bytes when it already has one (or is no cape texture). */
    public static byte[] apply(byte[] png) {
        try {
            BufferedImage src = ImageIO.read(new ByteArrayInputStream(png));
            if (src == null || src.getWidth() < 64 || src.getWidth() % 64 != 0 || src.getHeight() * 2 != src.getWidth()) return png;
            BufferedImage img = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_ARGB);
            img.getGraphics().drawImage(src, 0, 0, null);
            if (!fix(img)) return png;
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(img, "png", out);
            return out.toByteArray();
        } catch (Throwable t) {
            return png;
        }
    }

    /** Repaints the elytra region if it is empty or a filled block; true if it changed anything. */
    public static boolean fix(BufferedImage img) {
        int s = img.getWidth() / 64;
        int inside = 0, insideOpaque = 0, outside = 0, outsideOpaque = 0;
        for (int v = 0; v < 22; v++) for (int u = 22; u < 46; u++) {
            boolean in = inShape(u, v);
            for (int yy = 0; yy < s; yy++) for (int xx = 0; xx < s; xx++) {
                boolean op = (img.getRGB(u * s + xx, v * s + yy) >>> 24) > 16;
                if (in) { inside++; if (op) insideOpaque++; } else { outside++; if (op) outsideOpaque++; }
            }
        }
        boolean empty = insideOpaque < inside * 0.25;
        boolean fat = outsideOpaque > outside * 0.12;
        if (!empty && !fat) return false;

        // average colour of the back of the cape: the edge pixels and the fallback for see-through spots
        long R = 0, G = 0, B = 0, n = 0;
        for (int y = s; y < 17 * s; y++) for (int x = s; x < 11 * s; x++) {
            int c = img.getRGB(x, y);
            if ((c >>> 24) > 100) { R += (c >> 16) & 255; G += (c >> 8) & 255; B += c & 255; n++; }
        }
        int ar = n > 0 ? (int) (R / n) : 60, ag = n > 0 ? (int) (G / n) : 60, ab = n > 0 ? (int) (B / n) : 60;

        for (int v = 0; v < 22; v++) for (int u = 22; u < 46; u++) {
            boolean in = inShape(u, v);
            for (int yy = 0; yy < s; yy++) for (int xx = 0; xx < s; xx++) {
                int px = u * s + xx, py = v * s + yy;
                if (!in) { img.setRGB(px, py, 0); continue; }
                int r, g, b;
                if (u < 36 || v < 2) { // thin edge of the wing
                    float f = u < 36 && v >= 2 ? 0.55f : 0.75f;
                    r = (int) (ar * f); g = (int) (ag * f); b = (int) (ab * f);
                } else {
                    int fx = (u - 36) * s + xx, fy = (v - 2) * s + yy; // 10x20 face, painted from the 10x16 back of the cape
                    int sx = s + Math.min(10 * s - 1, fx), sy = s + Math.min(16 * s - 1, fy * 16 / 20);
                    int c = img.getRGB(sx, sy);
                    if ((c >>> 24) > 100) { r = (c >> 16) & 255; g = (c >> 8) & 255; b = c & 255; } else { r = ar; g = ag; b = ab; }
                    if (fy % (2 * s) == 0) { r = r * 9 / 10; g = g * 9 / 10; b = b * 9 / 10; } // soft feather rows
                    if (fy < s * 0.75f) { r += (int) ((255 - r) * 0.18f); g += (int) ((255 - g) * 0.18f); b += (int) ((255 - b) * 0.18f); }
                }
                img.setRGB(px, py, 0xFF000000 | (r << 16) | (g << 8) | b);
            }
        }
        return true;
    }
}
