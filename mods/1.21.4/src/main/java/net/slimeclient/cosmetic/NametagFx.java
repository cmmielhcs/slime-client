package net.slimeclient.cosmetic;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.LinearGradientPaint;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * The nametag effects sold in the Item Shop: Hazard, Outline, Scanner, Melt, Pop, Lava and Echo. They need more than one
 * colour per letter (stripes inside the letters, dashed outlines, blur), so a name is drawn once with Java2D on a worker
 * thread into a sheet of animation frames, and the nametag shows the frame for the current time.
 * <p>
 * Pure Java, the same file in every version: NametagRenderer uploads the sheet as a texture and EntityRendererMixin draws
 * it where the name would be. The launcher draws the same effects for its previews (nametagfx.js). Effects that use a
 * colour take the wearer's Client Theme accent ({@code c1} of the style, filled in by the server).
 */
public final class NametagFx {
    private NametagFx() {}

    public static final String[] IDS = {"hazard", "outline", "scanner", "melt", "popshade", "lava", "echo"};
    /** Their names in the Item Shop, for the colour chips of the nametag editor. */
    public static final String[] NAMES = {"Hazard", "Outline", "Scanner", "Melt", "Pop", "Lava", "Echo"};
    /** Lava and Hazard have their own colours; the others are drawn in the nametag's first colour. */
    public static boolean colored(String fx) {
        return !"lava".equals(fx) && !"hazard".equals(fx);
    }
    /** Sheet pixels per nametag unit (one pixel of Minecraft's font). */
    public static final int S = 4;
    /** Room around the name, in units, for the glow, the drips and the jumps. */
    public static final int PAD = 5;
    private static final float FPS = 20;
    private static final int MAX_SIDE = 4096, CACHE = 24;

    public static boolean handles(String color) {
        if (color == null) return false;
        for (String s : IDS) if (s.equals(color)) return true;
        return false;
    }

    /** Seconds until the effect repeats. */
    public static float loop(String fx) {
        return switch (fx) {
            case "hazard" -> 1.2f;
            case "outline" -> 3.2f;
            case "scanner" -> 3.6f;
            case "melt" -> 3.6f;
            case "popshade" -> 2.6f;
            case "lava" -> 4f;
            default -> 2.4f; // echo
        };
    }

    /** The second colour of a theme: the accent turned a little further round the colour wheel. */
    public static int alt(int argb) {
        float[] hsb = Color.RGBtoHSB(argb >> 16 & 255, argb >> 8 & 255, argb & 255, null);
        return 0xFF000000 | Color.HSBtoRGB((hsb[0] + 0.3f) % 1f, Math.max(0.45f, hsb[1]), Math.max(0.75f, hsb[2]));
    }

    // ------------------------------------------------------------------ sheets, textures and the cache

    /** Frames of one name, laid out column by column. {@code textW} is the name's width in nametag units. */
    public record Sheet(int[] pixels, int width, int height, int frameW, int frameH, int rows, int frames, float loop, float textW) {}

    /** An uploaded sheet: its texture (an ResourceLocation or ResourceLocation, whatever the version uses) and where its frames are. */
    public static final class Tex {
        public final Object id;
        public final Sheet sheet;
        /** Where the letters meet, in nametag units from the frame's left edge: 0, …, frame width (one slice per letter). */
        public final float[] cuts;

        Tex(Object id, Sheet sheet, float[] cuts) {
            this.id = id;
            this.sheet = sheet;
            this.cuts = cuts;
        }

        public float halfWidth() {
            return sheet.textW / 2f;
        }

        /** {x0, y0, x1, y1} of the quad in nametag units, for a name whose text starts at height {@code y}. */
        public float[] rect(int y) {
            float x0 = -sheet.textW / 2f - PAD, y0 = y - PAD;
            return new float[]{x0, y0, x0 + sheet.frameW / (float) S, y0 + sheet.frameH / (float) S};
        }

        /** {u0, v0, u1, v1} of the frame for {@code time} seconds. */
        public float[] uv(float time) {
            Sheet s = sheet;
            float k = ((time % s.loop) + s.loop) % s.loop / s.loop;
            int f = Math.min(s.frames - 1, (int) (k * s.frames));
            int col = f / s.rows, row = f % s.rows;
            float u0 = col * s.frameW, v0 = row * s.frameH;
            return new float[]{u0 / s.width, v0 / s.height, (u0 + s.frameW) / s.width, (v0 + s.frameH) / s.height};
        }
    }

    /** Set by NametagRenderer: turns a sheet into a texture, and frees one. */
    public static Function<Sheet, Object> upload;
    public static Consumer<Object> release;

    private static final Map<String, Tex> READY = new LinkedHashMap<>(16, 0.75f, true);
    private static final Map<String, CompletableFuture<Sheet>> PENDING = new HashMap<>();
    private static boolean broken;

    /** The drawn effect for this name, or null while it is being drawn (the nametag then shows plain letters). Render thread. */
    public static Tex get(String name, NametagStyle style) {
        if (style == null || !handles(style.color()) || upload == null || broken || name.isEmpty()) return null;
        int c1 = style.c1();
        String key = style.color() + '\u0000' + Integer.toHexString(c1 & 0xFFFFFF) + '\u0000' + name;
        Tex ready = READY.get(key);
        if (ready != null) return ready;
        CompletableFuture<Sheet> job = PENDING.get(key);
        if (job == null) {
            PENDING.put(key, CompletableFuture.supplyAsync(() -> raster(name, style.color(), c1)));
            return null;
        }
        if (!job.isDone()) return null;
        PENDING.remove(key);
        try {
            Tex tex = new Tex(upload.apply(job.join()), job.join(), cuts(name, job.join()));
            READY.put(key, tex);
            while (READY.size() > CACHE) {
                var it = READY.entrySet().iterator();
                Object old = it.next().getValue().id;
                it.remove();
                if (release != null) release.accept(old);
            }
            return tex;
        } catch (Throwable e) {
            broken = true;
            net.slimeclient.SlimeClient.LOG.error("Nametag effect could not be drawn", e);
            return null;
        }
    }

    /** The letter boundaries of {@code name} in a drawn sheet (see {@link Tex#cuts}). */
    private static float[] cuts(String name, Sheet s) {
        FontRenderContext frc = new FontRenderContext(null, true, true);
        Font f = font();
        float capAt100 = (float) f.deriveFont(100f).createGlyphVector(frc, "H").getVisualBounds().getHeight();
        GlyphVector gv = f.deriveFont(100f * 7 * S / Math.max(1, capAt100)).createGlyphVector(frc, name);
        int n = Math.max(1, gv.getNumGlyphs());
        float[] c = new float[n + 1];
        c[0] = 0;
        for (int i = 1; i < n; i++) c[i] = PAD + (float) gv.getGlyphPosition(i).getX() / S;
        c[n] = s.frameW() / (float) S;
        return c;
    }

    /**
     * The quads of a drawn nametag at {@code time}, one per letter, each moved, raised and scaled by the style's motion
     * (the Item Shop effects work with every motion). Each is {x0, y0, x1, y1, u0, v0, u1, v1}, in nametag units around
     * the name's centre for a name whose text starts at height {@code y}, like {@link Tex#rect}.
     */
    public static java.util.List<float[]> slices(Tex tex, NametagStyle style, float time, int y) {
        Sheet s = tex.sheet;
        float[] uv = tex.uv(time * style.speed());
        float fw = s.frameW() / (float) S, fh = s.frameH() / (float) S, bx = -s.textW() / 2f - PAD, by = y - PAD;
        java.util.List<float[]> out = new java.util.ArrayList<>();
        float[] c = tex.cuts;
        int n = c.length - 1;
        if ("none".equals(style.motion()) || n < 1) {
            out.add(new float[]{bx, by, bx + fw, by + fh, uv[0], uv[1], uv[2], uv[3]});
            return out;
        }
        float du = uv[2] - uv[0], midY = PAD + 3.5f;
        for (int i = 0; i < n; i++) {
            float[] mo = style.motionAt(i, n, time);
            float k = mo[2];
            if (k <= 0.001f) continue; // typewriter: not typed yet
            float a = c[i], b = c[i + 1], mid = (a + b) / 2;
            out.add(new float[]{
                    bx + mid + (a - mid) * k + mo[0], by + midY - midY * k + mo[1],
                    bx + mid + (b - mid) * k + mo[0], by + midY + (fh - midY) * k + mo[1],
                    uv[0] + du * a / fw, uv[1], uv[0] + du * b / fw, uv[3]});
        }
        return out;
    }

    // ------------------------------------------------------------------ drawing

    private static Font base;

    private static synchronized Font font() {
        if (base == null) {
            try (java.io.InputStream in = NametagFx.class.getResourceAsStream("/assets/slimeclient/fonts/lyrics/kanit.ttf")) {
                base = Font.createFont(Font.TRUETYPE_FONT, in);
            } catch (Exception e) {
                base = new Font(Font.SANS_SERIF, Font.BOLD, 12);
            }
        }
        return base;
    }

    /** Everything an effect needs about the name, in pixels of one frame. */
    private static final class Name {
        Shape text;
        Shape[] glyphs;
        Rectangle2D[] glyphBox;
        float ox, oy, w, fw, fh;
        int[] mask; // the text's coverage (0..255) per pixel of a frame
    }

    /** Draws every frame of {@code fx} for {@code name}; heavy, runs on a worker thread. */
    public static Sheet raster(String name, String fx, int c1) {
        FontRenderContext frc = new FontRenderContext(null, true, true);
        Font f = font();
        // sized so capitals stand 7 units tall, like Minecraft's font
        float capAt100 = (float) f.deriveFont(100f).createGlyphVector(frc, "H").getVisualBounds().getHeight();
        f = f.deriveFont(100f * 7 * S / Math.max(1, capAt100));
        GlyphVector gv = f.createGlyphVector(frc, name);
        Name n = new Name();
        n.ox = PAD * S;
        n.oy = PAD * S;
        float baseline = n.oy + 7 * S;
        float adv = (float) gv.getLogicalBounds().getWidth();
        n.w = adv;
        n.text = gv.getOutline(n.ox, baseline);
        n.glyphs = new Shape[gv.getNumGlyphs()];
        n.glyphBox = new Rectangle2D[n.glyphs.length];
        for (int i = 0; i < n.glyphs.length; i++) {
            n.glyphs[i] = gv.getGlyphOutline(i, n.ox, baseline);
            n.glyphBox[i] = n.glyphs[i].getBounds2D();
        }
        int fw = (int) Math.ceil(adv) + 2 * PAD * S, fh = (8 + 2 * PAD) * S;
        n.fw = fw;
        n.fh = fh;
        n.mask = coverage(n.text, fw, fh);

        float loop = loop(fx);
        int frames = Math.max(2, Math.round(loop * FPS));
        int rows = Math.max(1, Math.min(frames, MAX_SIDE / fh));
        int maxCols = Math.max(1, MAX_SIDE / fw);
        frames = Math.min(frames, rows * maxCols);
        int cols = (frames + rows - 1) / rows;
        BufferedImage sheet = new BufferedImage(cols * fw, Math.min(frames, rows) * fh, BufferedImage.TYPE_INT_ARGB);
        rows = Math.min(frames, rows);
        Effect e = effect(fx, n, c1, name);
        for (int k = 0; k < frames; k++) {
            int cx = (k / rows) * fw, cy = (k % rows) * fh;
            Graphics2D g = sheet.createGraphics();
            hints(g);
            g.translate(cx, cy);
            g.setClip(0, 0, fw, fh);
            // Minecraft's dark box behind a name
            g.setColor(new Color(0, 0, 0, 0x40));
            g.fill(new Rectangle2D.Float(n.ox - S, n.oy - S, n.w + 2 * S, 10 * S));
            e.draw(g, k / (float) frames * loop, loop, sheet, cx, cy);
            g.dispose();
        }
        int[] px = ((DataBufferInt) sheet.getRaster().getDataBuffer()).getData().clone();
        return new Sheet(px, sheet.getWidth(), sheet.getHeight(), fw, fh, rows, frames, loop, adv / S);
    }

    private interface Effect {
        void draw(Graphics2D g, float t, float loop, BufferedImage sheet, int cx, int cy);
    }

    private static void hints(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    }

    private static Color col(int rgb, float a) {
        return new Color(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, Math.max(0, Math.min(255, Math.round(a * 255))));
    }

    private static int mix(int a, int b, float t) {
        t = Math.max(0, Math.min(1, t));
        int r = Math.round((a >> 16 & 255) + ((b >> 16 & 255) - (a >> 16 & 255)) * t);
        int gg = Math.round((a >> 8 & 255) + ((b >> 8 & 255) - (a >> 8 & 255)) * t);
        int bl = Math.round((a & 255) + ((b & 255) - (a & 255)) * t);
        return 0xFF000000 | r << 16 | gg << 8 | bl;
    }

    private static float hash(int a, int b) {
        int h = a * 374761393 + b * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0x7FFFFFFF) / (float) 0x7FFFFFFF;
    }

    private static float smooth(float x) {
        x = Math.max(0, Math.min(1, x));
        return x * x * (3 - 2 * x);
    }

    private static int[] coverage(Shape s, int w, int h) {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        hints(g);
        g.setColor(Color.WHITE);
        g.fill(s);
        g.dispose();
        int[] px = ((DataBufferInt) img.getRaster().getDataBuffer()).getData();
        int[] a = new int[px.length];
        for (int i = 0; i < px.length; i++) a[i] = px[i] >>> 24;
        return a;
    }

    /** {@code s} filled in {@code rgb}, blurred by about {@code radius} pixels. */
    private static BufferedImage blurred(Shape s, int w, int h, int rgb, float radius, float alpha) {
        int[] a = coverage(s, w, h);
        float[] f = new float[a.length], t = new float[a.length];
        for (int i = 0; i < a.length; i++) f[i] = a[i] / 255f;
        int r = Math.max(1, Math.round(radius / 1.7f));
        for (int pass = 0; pass < 3; pass++) {
            box(f, t, w, h, r, true);
            box(t, f, w, h, r, false);
        }
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        int[] px = ((DataBufferInt) img.getRaster().getDataBuffer()).getData();
        for (int i = 0; i < px.length; i++) px[i] = Math.min(255, Math.round(f[i] * alpha * 255)) << 24 | (rgb & 0xFFFFFF);
        return img;
    }

    private static void box(float[] in, float[] out, int w, int h, int r, boolean horizontal) {
        int len = horizontal ? w : h, lines = horizontal ? h : w;
        for (int l = 0; l < lines; l++) {
            float sum = 0;
            for (int k = -r; k <= r; k++) sum += at(in, w, horizontal, l, k, len);
            for (int i = 0; i < len; i++) {
                out[horizontal ? l * w + i : i * w + l] = sum / (2 * r + 1);
                sum += at(in, w, horizontal, l, i + r + 1, len) - at(in, w, horizontal, l, i - r, len);
            }
        }
    }

    private static float at(float[] a, int w, boolean horizontal, int line, int i, int len) {
        if (i < 0 || i >= len) return 0;
        return horizontal ? a[line * w + i] : a[i * w + line];
    }

    /** Draws {@code shape} through {@code clip} only. */
    private static Graphics2D clipped(Graphics2D g, Shape clip) {
        Graphics2D c = (Graphics2D) g.create();
        c.clip(clip);
        return c;
    }

    private static Effect effect(String fx, Name n, int c1, String name) {
        int fw = (int) n.fw, fh = (int) n.fh;
        switch (fx) {
            case "hazard" -> {
                // yellow and black warning stripes sliding through chunky letters, a dark rim and a drop shadow
                BufferedImage shadow = blurred(AffineTransform.getTranslateInstance(1.1 * S, 1.4 * S).createTransformedShape(n.text), fw, fh, 0x000000, 1.6f * S, 0.75f);
                BufferedImage grunge = new BufferedImage(fw, fh, BufferedImage.TYPE_INT_ARGB);
                Graphics2D gg = grunge.createGraphics();
                hints(gg);
                Random r = new Random(name.hashCode() * 31L + 7);
                for (int i = 0; i < n.w * 1.6f; i++) {
                    float x = n.ox + r.nextFloat() * n.w, y = n.oy - S + r.nextFloat() * 10 * S, s = (0.25f + r.nextFloat() * 0.9f) * S;
                    gg.setColor(r.nextFloat() < 0.6f ? col(0x2A2418, 0.25f + r.nextFloat() * 0.35f) : col(0xFFF4C0, 0.18f + r.nextFloat() * 0.2f));
                    gg.fill(new java.awt.geom.Ellipse2D.Float(x, y, s * (0.6f + r.nextFloat()), s * (0.4f + r.nextFloat() * 0.6f)));
                }
                gg.dispose();
                return (g, t, loop, sheet, cx, cy) -> {
                    g.drawImage(shadow, 0, 0, null);
                    g.setColor(col(0x141414, 1));
                    g.setStroke(new BasicStroke(1.3f * S, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                    g.draw(n.text);
                    Graphics2D c = clipped(g, n.text);
                    c.setColor(col(0xFFD21F, 1));
                    c.fill(new Rectangle2D.Float(0, 0, fw, fh));
                    float period = 3.4f * S, band = period * 0.5f, phase = t / loop * period, hgt = fh;
                    c.setColor(col(0x1B1B1B, 1));
                    for (float x = -hgt - period + phase; x < fw + period; x += period) {
                        Path2D p = new Path2D.Float();
                        p.moveTo(x, 0);
                        p.lineTo(x + band, 0);
                        p.lineTo(x + band + hgt, hgt);
                        p.lineTo(x + hgt, hgt);
                        p.closePath();
                        c.fill(p);
                    }
                    c.drawImage(grunge, 0, 0, null);
                    // a thin light edge along the top of the letters
                    c.setColor(col(0xFFFFFF, 0.22f));
                    c.setStroke(new BasicStroke(0.5f * S));
                    c.draw(AffineTransform.getTranslateInstance(0, 0.6 * S).createTransformedShape(n.text));
                    c.dispose();
                };
            }
            case "outline" -> {
                // dim letters, their outline drawn in the accent colour as dashes that run along the strokes
                int dim = mix(c1, 0x2B2536, 0.82f), line = mix(c1, 0xFFFFFF, 0.18f);
                BufferedImage glow = blurred(new BasicStroke(0.6f * S).createStrokedShape(n.text), fw, fh, c1, 1.4f * S, 0.32f);
                return (g, t, loop, sheet, cx, cy) -> {
                    g.setColor(col(dim, 0.6f));
                    g.fill(n.text);
                    g.drawImage(glow, 0, 0, null);
                    float period = 10f * S;
                    g.setColor(col(line, 1));
                    g.setStroke(new BasicStroke(0.45f * S, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 10,
                            new float[]{7f * S, 3f * S}, period * 2 * (1 - t / loop)));
                    g.draw(n.text);
                };
            }
            case "scanner" -> {
                // a glowing bar sweeps back and forth; letters light up white as it passes and fade again
                return (g, t, loop, sheet, cx, cy) -> {
                    float u = t / loop, p = 0.5f - 0.5f * (float) Math.cos(u * Math.PI * 2);
                    int dir = Math.sin(u * Math.PI * 2) >= 0 ? 1 : -1;
                    float bar = n.ox - 1.5f * S + p * (n.w + 3 * S);
                    g.setColor(col(mix(0xFFFFFF, c1, 0.12f), 0.34f));
                    g.fill(n.text);
                    Graphics2D c = clipped(g, n.text);
                    float trail = 16 * S;
                    float x0 = bar, x1 = bar - dir * trail;
                    if (Math.abs(x1 - x0) > 1) {
                        c.setPaint(new LinearGradientPaint(x0, 0, x1, 0, new float[]{0, 0.12f, 1},
                                new Color[]{col(mix(0xFFFFFF, c1, 0.45f), 1), col(0xFFFFFF, 0.95f), col(0xFFFFFF, 0)}));
                        c.fill(new Rectangle2D.Float(Math.min(x0, x1), 0, Math.abs(x1 - x0), fh));
                    }
                    c.dispose();
                    float top = n.oy - 2 * S, h = 12 * S;
                    for (float[] layer : new float[][]{{3.4f, 0.08f}, {2.2f, 0.16f}, {1.4f, 0.3f}}) {
                        float w = layer[0] * S;
                        g.setColor(col(c1, layer[1]));
                        g.fill(new RoundRectangle2D.Float(bar - w / 2, top - w / 3, w, h + w / 1.5f, w, w));
                    }
                    g.setColor(col(mix(c1, 0xFFFFFF, 0.25f), 1));
                    g.fill(new RoundRectangle2D.Float(bar - 0.45f * S, top, 0.9f * S, h, 0.9f * S, 0.9f * S));
                };
            }
            case "melt" -> {
                // letters in the accent colour sag down one at a time, smeared like wet paint, and snap back
                int body = mix(c1, 0xFFFFFF, 0.08f);
                return (g, t, loop, sheet, cx, cy) -> {
                    for (int i = 0; i < n.glyphs.length; i++) {
                        float start = hash(i, 11) * 0.72f * loop, dur = 1.15f;
                        float u = (((t - start) % loop) + loop) % loop / dur;
                        float bump = u < 1 ? (float) Math.pow(Math.sin(Math.PI * u), 1.4) : 0;
                        Rectangle2D b = n.glyphBox[i];
                        if (bump <= 0.001f) {
                            g.setColor(col(body, 1));
                            g.fill(n.glyphs[i]);
                            continue;
                        }
                        float dy = bump * 2.6f * S, stretch = 1 + 0.32f * bump;
                        for (int k = 0; k <= 6; k++) {
                            float kk = k / 6f;
                            AffineTransform at = new AffineTransform();
                            at.translate(0, b.getY() + dy * kk);
                            at.scale(1, 1 + (stretch - 1) * kk);
                            at.translate(0, -b.getY());
                            g.setColor(col(body, k == 6 ? 0.85f : 0.16f));
                            g.fill(at.createTransformedShape(n.glyphs[i]));
                        }
                    }
                };
            }
            case "popshade" -> {
                // white letters hop up one after another, leaving their shadow in the accent colour behind
                int white = 0xF5F0FF;
                return (g, t, loop, sheet, cx, cy) -> {
                    for (int i = 0; i < n.glyphs.length; i++) {
                        float k = (((t / loop - i * 0.085f) % 1f) + 1f) % 1f;
                        float jump = k < 0.24f ? (float) Math.sin(Math.PI * k / 0.24f) : 0;
                        g.setColor(col(c1, 1));
                        g.fill(AffineTransform.getTranslateInstance(0, 0.7 * S).createTransformedShape(n.glyphs[i]));
                        g.setColor(col(white, 1));
                        g.fill(AffineTransform.getTranslateInstance(-0.2 * S * jump, -2.6 * S * jump).createTransformedShape(n.glyphs[i]));
                    }
                };
            }
            case "lava" -> {
                // molten blobs of yellow, orange, red and pink flowing through glowing letters
                Shape bold = new BasicStroke(0.55f * S, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND).createStrokedShape(n.text);
                java.awt.geom.Area fat = new java.awt.geom.Area(n.text);
                fat.add(new java.awt.geom.Area(bold));
                int[] mask = coverage(fat, fw, fh);
                BufferedImage glow = blurred(fat, fw, fh, 0xFF5A14, 2.4f * S, 0.9f);
                int[] stops = {0xD0103C, 0xFF2D5A, 0xFF5A1F, 0xFF9A14, 0xFFD43B, 0xFFF4B8};
                return (g, t, loop, sheet, cx, cy) -> {
                    float w = (float) (t / loop * Math.PI * 2);
                    g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.7f + 0.15f * (float) Math.sin(w * 2)));
                    g.drawImage(glow, 0, 0, null);
                    g.setComposite(AlphaComposite.SrcOver);
                    int[] dst = ((DataBufferInt) sheet.getRaster().getDataBuffer()).getData();
                    int sw = sheet.getWidth();
                    for (int y = 0; y < fh; y++) {
                        for (int x = 0; x < fw; x++) {
                            int a = mask[y * fw + x];
                            if (a == 0) continue;
                            float v = 0.5f + 0.3f * (float) Math.sin(x * 0.07f + y * 0.05f - w)
                                    + 0.22f * (float) Math.sin(x * 0.033f - y * 0.11f + 2 * w + 1.7f)
                                    + 0.16f * (float) Math.sin((x - y) * 0.09f + w + 4.1f);
                            v = smooth((v - 0.12f) / 0.86f) * (stops.length - 1);
                            int s0 = Math.min(stops.length - 2, (int) v);
                            int rgb = mix(stops[s0], stops[s0 + 1], v - s0) & 0xFFFFFF;
                            over(dst, (cy + y) * sw + cx + x, a, rgb);
                        }
                    }
                };
            }
            default -> {
                // echo: white letters with blurred copies in the accent and its partner colour swinging out to each side
                int c2 = alt(c1);
                BufferedImage g1 = blurred(n.text, fw, fh, c1, 1.1f * S, 1.4f);
                BufferedImage g2 = blurred(n.text, fw, fh, c2, 1.1f * S, 1.4f);
                return (g, t, loop, sheet, cx, cy) -> {
                    float a = 0.5f + 0.5f * (float) Math.sin(t / loop * Math.PI * 2);
                    g.drawImage(g1, Math.round(-(1.2f + 3.6f * a) * S), 0, null);
                    g.drawImage(g2, Math.round((1.2f + 3.6f * (1 - a)) * S), 0, null);
                    g.setColor(col(c1, 0.9f * a));
                    g.fill(AffineTransform.getTranslateInstance(-0.6 * S * a, 0).createTransformedShape(n.text));
                    g.setColor(col(c2, 0.9f * (1 - a)));
                    g.fill(AffineTransform.getTranslateInstance(0.6 * S * (1 - a), 0).createTransformedShape(n.text));
                    g.setColor(col(0xF7F4FF, 1));
                    g.fill(n.text);
                };
            }
        }
    }

    /** Puts {@code rgb} at coverage {@code a} over the pixel. */
    private static void over(int[] dst, int i, int a, int rgb) {
        int d = dst[i], da = d >>> 24;
        float sa = a / 255f, ra = sa + da / 255f * (1 - sa);
        if (ra <= 0) return;
        int r = Math.round(((rgb >> 16 & 255) * sa + (d >> 16 & 255) * (da / 255f) * (1 - sa)) / ra);
        int g = Math.round(((rgb >> 8 & 255) * sa + (d >> 8 & 255) * (da / 255f) * (1 - sa)) / ra);
        int b = Math.round(((rgb & 255) * sa + (d & 255) * (da / 255f) * (1 - sa)) / ra);
        dst[i] = Math.round(ra * 255) << 24 | r << 16 | g << 8 | b;
    }
}
