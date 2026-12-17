package net.slimeclient.util;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import org.joml.Matrix3x2fStack;
import net.minecraft.resources.Identifier;

/** Anti-aliased rounded shapes drawn in physical pixels so corners stay crisp at any GUI scale. */
public final class Render2D {
    // the theme colours: the Client Theme module may change them (see RenderModules.Theme)
    public static int ACCENT = 0xFF7CFF6B;
    public static int ACCENT_DARK = 0xFF2FB24A;
    /** The Client Theme's background colour. */
    public static int BG = 0xFF0C100E;
    public static int TEXT = 0xFFF2F5F3;
    public static int SUBTEXT = 0xFF8C9A90;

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

    public static void roundRect(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float r, int color) {
        if (w <= 0 || h <= 0 || (color >>> 24) == 0) return;
        double s = Minecraft.getInstance().getWindow().getGuiScale();
        Matrix3x2fStack m = ctx.pose();
        m.pushMatrix();
        m.scale((float) (1 / s), (float) (1 / s));
        int X = (int) Math.round(x * s), Y = (int) Math.round(y * s);
        int W = (int) Math.round(w * s), H = (int) Math.round(h * s);
        float R = Math.round(Math.min(r * s, Math.min(W, H) / 2.0) * 2) / 2f;
        int ri = (int) Math.ceil(R);
        Identifier whole = ri == 0 ? null : whole(W, H, R, 0);
        if (ri == 0) {
            ctx.fill(X, Y, X + W, Y + H, color);
        } else if (whole != null) {
            tinted(ctx, whole, X, Y, W, H, 0, 0, W, H, W, H, color); // 2.38: one quad instead of seven
        } else {
            int top = Math.min(ri, (H + 1) / 2), bottom = Math.min(ri, H / 2), left = Math.min(ri, (W + 1) / 2), right = Math.min(ri, W / 2);
            ctx.fill(X + left, Y, X + W - right, Y + top, color);
            if (H - top - bottom > 0) ctx.fill(X, Y + top, X + W, Y + H - bottom, color);
            ctx.fill(X + left, Y + H - bottom, X + W - right, Y + H, color);
            corners(ctx, disc(R, ri), ri, X, Y, W, H, top, bottom, left, right, color);
        }
        m.popMatrix();
    }

    // ------------------------------------------------------------------ 2.38: whole shapes as one quad
    // Minecraft 1.21.6+ checks every GUI element against the others it may overlap, so the cost grows with the square of
    // the element count. A rounded rectangle used to be 7 elements (3 fills, 4 corners) and an outline 8; the HUD drew
    // hundreds per frame. Now each shape size is drawn once into a small white mask and then tinted: one element.
    private static final java.util.LinkedHashMap<Long, Identifier> WHOLE = new java.util.LinkedHashMap<>(256, 0.75f, true);
    private static long wholeWindow;
    private static int wholeMade;

    private static Identifier whole(int W, int H, float R, int T) {
        if (W <= 0 || H <= 0 || W > 1024 || H > 1024 || (long) W * H > 300_000) return null;
        long key = ((long) W << 42) | ((long) H << 22) | ((long) Math.round(R * 2) << 8) | (T & 0xFF);
        Identifier id = WHOLE.get(key);
        if (id != null) return id;
        // a shape that keeps changing size (an animation) would make a texture every frame: only a few new ones per
        // 16 ms, the rest are drawn the old way until they settle
        long win = System.nanoTime() / 16_000_000L;
        if (win != wholeWindow) {
            wholeWindow = win;
            wholeMade = 0;
        }
        if (wholeMade >= 3) return null;
        wholeMade++;
        id = net.slimeclient.lyrics.LyricsTextures.texture(W, H, mask(W, H, R, T));
        WHOLE.put(key, id);
        if (WHOLE.size() > 400) {
            var it = WHOLE.entrySet().iterator();
            Identifier old = it.next().getValue();
            it.remove();
            Minecraft.getInstance().getTextureManager().release(old);
        }
        return id;
    }

    /** Coverage of a rounded box (or, with T > 0, its T pixels thick ring) as white pixels with alpha. */
    private static int[] mask(int W, int H, float R, int T) {
        int[] px = new int[W * H];
        float hw = W / 2f, hh = H / 2f;
        float r2 = Math.max(0, R - T), ihw = hw - T, ihh = hh - T;
        for (int y = 0; y < H; y++) {
            float py = Math.abs(y + 0.5f - hh);
            for (int x = 0; x < W; x++) {
                float pxx = Math.abs(x + 0.5f - hw);
                float c = cover(pxx, py, hw, hh, R);
                if (T > 0 && c > 0) c = Math.max(0, c - (ihw > 0 && ihh > 0 ? cover(pxx, py, ihw, ihh, r2) : 0));
                px[y * W + x] = Math.round(c * 255) << 24 | 0xFFFFFF;
            }
        }
        return px;
    }

    private static float cover(float px, float py, float hw, float hh, float r) {
        float qx = px - (hw - r), qy = py - (hh - r);
        float ox = Math.max(qx, 0), oy = Math.max(qy, 0);
        float d = (float) Math.sqrt(ox * ox + oy * oy) + Math.min(Math.max(qx, qy), 0) - r;
        return Math.max(0, Math.min(1, 0.5f - d));
    }

    private static final java.util.Map<Integer, Identifier> SHAPES = new java.util.HashMap<>();
    private static Identifier specular;

    /** The corners of a rectangle, cut from a texture that holds a shape's four quarters, {@code ri} pixels each. */
    private static void corners(GuiGraphicsExtractor ctx, Identifier id, int ri, int X, int Y, int W, int H, int top, int bottom, int left, int right, int color) {
        int size = ri * 2;
        tinted(ctx, id, X, Y, left, top, 0, 0, left, top, size, size, color);
        if (right > 0) tinted(ctx, id, X + W - right, Y, right, top, size - right, 0, right, top, size, size, color);
        if (bottom > 0) tinted(ctx, id, X, Y + H - bottom, left, bottom, 0, size - bottom, left, bottom, size, size, color);
        if (right > 0 && bottom > 0) tinted(ctx, id, X + W - right, Y + H - bottom, right, bottom, size - right, size - bottom, right, bottom, size, size, color);
    }

    private static int[] mirrored(float[] quarter, int ri) {
        int size = ri * 2;
        int[] px = new int[size * size];
        for (int y = 0; y < ri; y++) for (int x = 0; x < ri; x++) {
            int c = Math.round(quarter[y * ri + x] * 255) << 24 | 0xFFFFFF;
            px[y * size + x] = px[y * size + size - 1 - x] = px[(size - 1 - y) * size + x] = px[(size - 1 - y) * size + size - 1 - x] = c;
        }
        return px;
    }

    /** A filled circle, its edge smoothed. */
    private static Identifier disc(float R, int ri) {
        return SHAPES.computeIfAbsent(Math.round(R * 2), k -> {
            float[] q = new float[ri * ri];
            for (int i = 0; i < ri; i++) {
                float dy = R - i - 0.5f, dx = R - (float) Math.sqrt(Math.max(0, R * R - dy * dy));
                int inset = (int) Math.floor(dx);
                for (int j = 0; j < ri; j++) q[i * ri + j] = j < inset ? 0 : j == inset ? 1f - (dx - inset) : 1;
            }
            return net.slimeclient.lyrics.LyricsTextures.texture(ri * 2, ri * 2, mirrored(q, ri));
        });
    }

    /** A ring {@code T} pixels thick, its outer edge smoothed. */
    private static Identifier ring(float R, int T, int rows) {
        return SHAPES.computeIfAbsent(100000 + Math.round(R * 2) * 64 + T, k -> {
            float Ri = Math.max(0, R - T);
            float[] q = new float[rows * rows];
            for (int i = 0; i < rows; i++) {
                float dy = R - i - 0.5f, out = dy > 0 ? R - (float) Math.sqrt(Math.max(0, R * R - dy * dy)) : 0;
                int o = (int) Math.floor(out);
                float edge = dy > 0 ? 1f - (out - o) : 1;
                int inner = i < T ? rows : Math.min(rows, (int) Math.ceil(R - Math.sqrt(Math.max(0, Ri * Ri - dy * dy))));
                for (int j = o; j < rows; j++) q[i * rows + j] = j == o ? edge : j < inner ? 1 : 0;
            }
            return net.slimeclient.lyrics.LyricsTextures.texture(rows * 2, rows * 2, mirrored(q, rows));
        });
    }

    /** A ring that follows the same rounded corners as roundRect, row by row in real pixels, each pixel drawn once. */
    public static void roundOutline(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float r, float t, int color) {
        if (w <= 0 || h <= 0 || (color >>> 24) == 0) return;
        double s = Minecraft.getInstance().getWindow().getGuiScale();
        Matrix3x2fStack m = ctx.pose();
        m.pushMatrix();
        m.scale((float) (1 / s), (float) (1 / s));
        int X = (int) Math.round(x * s), Y = (int) Math.round(y * s), W = (int) Math.round(w * s), H = (int) Math.round(h * s);
        int T = Math.max(1, (int) Math.round(t * s));
        float R = Math.round(Math.min(r * s, Math.min(W, H) / 2.0) * 2) / 2f;
        int rows = Math.max((int) Math.ceil(R), T);
        Identifier whole = whole(W, H, R, T);
        if (whole != null) {
            tinted(ctx, whole, X, Y, W, H, 0, 0, W, H, W, H, color); // 2.38: one quad instead of eight
            m.popMatrix();
            return;
        }
        int top = Math.min(rows, (H + 1) / 2), bottom = Math.min(rows, H / 2), left = Math.min(rows, (W + 1) / 2), right = Math.min(rows, W / 2);
        ctx.fill(X + left, Y, X + W - right, Y + T, color);
        ctx.fill(X + left, Y + H - T, X + W - right, Y + H, color);
        if (H - top - bottom > 0) {
            ctx.fill(X, Y + top, X + T, Y + H - bottom, color);
            ctx.fill(X + W - T, Y + top, X + W, Y + H - bottom, color);
        }
        corners(ctx, ring(R, T, rows), rows, X, Y, W, H, top, bottom, left, right, color);
        m.popMatrix();
    }

    public static final Identifier GLOW = Identifier.fromNamespaceAndPath("slimeclient", "textures/gui/glow.png");

    /** Liquid Glass: set by the Client Theme. Panes let the blurred world through and catch light along their edges. */
    public static boolean GLASS = false;
    public static int GLASS_TINT = 0x700C100E, CHIP = 0xFF1A211D, TRACK = 0xFF26302A;

    /** The bright thin line light leaves along the top of a pane, strongest a little left of the middle. */
    private static void specular(GuiGraphicsExtractor ctx, float x, float y, float w, float r, float a) {
        if (specular == null) {
            int[] line = new int[64];
            for (int i = 0; i < 64; i++) {
                float k = (float) Math.exp(-Math.pow(((i + 0.5f) / 64 - 0.38f) * 3.0f, 2));
                line[i] = Math.round((0.14f + 0.62f * k) * 255) << 24 | 0xFFFFFF;
            }
            specular = net.slimeclient.lyrics.LyricsTextures.texture(64, 1, line);
        }
        tinted(ctx, specular, x + r * 0.7f, y + 0.5f, w - r * 1.4f, 0.75f, 0, 0, 64, 1, 64, 1, alpha(0xFFFFFFFF, a));
    }

    /** The edge of a pane of glass. */
    public static void rim(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float r, float a) {
        roundOutline(ctx, x, y, w, h, r, 1, alpha(0x30FFFFFF, a));
        specular(ctx, x, y, w, r, a);
    }

    /** A large pane: in Liquid Glass see-through with a lit edge, otherwise a dark panel. */
    public static void glass(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float r, float a, boolean island) {
        if (!GLASS) {
            roundRect(ctx, x, y, w, h, r, alpha(island ? 0xD80C100E : 0x90101512, a));
            edge(ctx, x, y, w, h, r, a * 0.8f);
            return;
        }
        roundRect(ctx, x, y, w, h, r, alpha(GLASS_TINT, a));
        rim(ctx, x, y, w, h, r, a);
    }

    /** A card inside a panel; {@code color} carries the fade of the card. */
    public static void pane(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float r, int color) {
        roundRect(ctx, x, y, w, h, r, color);
        // small chips are too many and too small to show an edge of light
        if (GLASS && h >= 20) rim(ctx, x, y, w, h, r, Math.min(1, (color >>> 24) / 22f) * 0.8f);

        // 2.20 Solid: a faint line of light along the top gives the flat cards some depth
        else if (!GLASS && h >= 20) specular(ctx, x, y, w, r, ((color >>> 24) / 255f) * 0.16f);
    }

    /** 2.20 Solid: the quiet edge of a solid panel – a hairline outline and a soft light along the top. */
    public static void edge(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float r, float a) {
        roundOutline(ctx, x, y, w, h, r, 0.5f, alpha(0x22FFFFFF, a));
        specular(ctx, x, y, w, r, a * 0.3f);
    }

    /**
     * Soft glow around a rectangle, drawn as a 9-slice of a pre-blurred radial texture (9 quads), so it
     * costs next to nothing compared to layering anti-aliased shapes.
     */
    public static void glow(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float r, int color, float size) {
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
    public static void tinted(GuiGraphicsExtractor ctx, Identifier id, float x, float y, float w, float h,
                              int u, int v, int rw, int rh, int tw, int th, int argb) {
        Matrix3x2fStack m = ctx.pose();
        m.pushMatrix();
        m.translate(x, y);
        m.scale(w / rw, h / rh);
        ctx.blit(net.minecraft.client.gui.GuiPipeline.TEXTURED, id, 0, 0, u, v, rw, rh, rw, rh, tw, th, argb);
        m.popMatrix();
    }

    public static void text(GuiGraphicsExtractor ctx, String s, float x, float y, int color, float scale, boolean shadow) {
        Font tr = Minecraft.getInstance().font;
        Matrix3x2fStack m = ctx.pose();
        m.pushMatrix();
        m.translate(x, y);
        m.scale(scale, scale);
        ctx.text(tr, s, 0, 0, color, shadow);
        m.popMatrix();
    }

    public static void text(GuiGraphicsExtractor ctx, net.minecraft.network.chat.Component s, float x, float y, int color, float scale, boolean shadow) {
        Font tr = Minecraft.getInstance().font;
        Matrix3x2fStack m = ctx.pose();
        m.pushMatrix();
        m.translate(x, y);
        m.scale(scale, scale);
        ctx.text(tr, s, 0, 0, color, shadow);
        m.popMatrix();
    }

    public static void text(GuiGraphicsExtractor ctx, net.minecraft.util.FormattedCharSequence s, float x, float y, int color, float scale, boolean shadow) {
        Font tr = Minecraft.getInstance().font;
        Matrix3x2fStack m = ctx.pose();
        m.pushMatrix();
        m.translate(x, y);
        m.scale(scale, scale);
        ctx.text(tr, s, 0, 0, color, shadow);
        m.popMatrix();
    }

    public static void centeredText(GuiGraphicsExtractor ctx, String s, float cx, float y, int color, float scale, boolean shadow) {
        text(ctx, s, cx - width(s) * scale / 2f, y, color, scale, shadow);
    }

    public static int width(String s) {
        return Minecraft.getInstance().font.width(s);
    }

    private static final java.util.Map<String, List<String>> WRAPPED = new java.util.HashMap<>();

    public static List<String> wrap(String text, float maxWidth, float scale) {
        if (WRAPPED.size() > 800) WRAPPED.clear();
        return WRAPPED.computeIfAbsent(maxWidth + ":" + scale + ":" + text, k -> wrapped(text, maxWidth, scale));
    }

    private static List<String> wrapped(String text, float maxWidth, float scale) {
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

    public static void texture(GuiGraphicsExtractor ctx, Identifier id, float x, float y, float w, float h,
                               int u, int v, int rw, int rh, int tw, int th, float alpha) {
        tinted(ctx, id, x, y, w, h, u, v, rw, rh, tw, th, alpha(0xFFFFFFFF, alpha));
    }

    /** Animated toggle switch. {@code t} is 0 (off) to 1 (on). */
    public static void toggle(GuiGraphicsExtractor ctx, float x, float y, float t, float alpha) {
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
