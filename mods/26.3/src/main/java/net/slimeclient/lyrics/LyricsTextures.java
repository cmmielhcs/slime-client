package net.slimeclient.lyrics;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.slimeclient.SlimeClient;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.font.FontRenderContext;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * Smooth text for the lyrics in the sky: Minecraft's pixel font falls apart at that size, so each line is drawn once
 * with a font installed on the PC into a texture of its own, with a soft glow beside it. Drawing happens on a worker
 * thread; a line shows up as soon as it is ready, usually before it is sung, because the next one is asked for early.
 */
public final class LyricsTextures {
    private LyricsTextures() {}

    public static final int FONT_PX = 96;
    private static final int PAD = 28, GLOW_SCALE = 4, CACHE = 72;

    /** A drawn line: its two textures, its size in pixels and where each word starts and ends. */
    public record Line(Identifier text, Identifier glow, int width, int height, float[] starts, float[] ends) {}

    private record Raster(int width, int height, int[] pixels, int glowWidth, int glowHeight, int[] glow, float[] starts, float[] ends) {}

    private static final Map<String, Line> READY = new LinkedHashMap<>(16, 0.75f, true);
    private static final Map<String, CompletableFuture<Raster>> PENDING = new LinkedHashMap<>();
    private static int next;
    private static boolean broken;

    /** The line, or null while it is being drawn. */
    public static Line get(String text, String font) {
        String key = font + "\u0000" + text;
        Line ready = READY.get(key);
        if (ready != null) return ready;
        if (broken) return null;
        CompletableFuture<Raster> job = PENDING.get(key);
        if (job == null) {
            PENDING.put(key, CompletableFuture.supplyAsync(() -> raster(text, font)));
            return null;
        }
        if (!job.isDone()) return null;
        PENDING.remove(key);
        try {
            Raster r = job.join();
            Line line = upload(r);
            READY.put(key, line);
            trim();
            return line;
        } catch (Throwable e) {
            broken = true;
            SlimeClient.LOG.error("Lyrics could not be drawn", e);
            return null;
        }
    }

    private static void trim() {
        while (READY.size() > CACHE) {
            var it = READY.entrySet().iterator();
            Line old = it.next().getValue();
            it.remove();
            var textures = Minecraft.getInstance().getTextureManager();
            textures.release(old.text());
            textures.release(old.glow());
        }
    }

    /** Smooth when scaled, unlike the default of a new texture. */
    private static final class Smooth extends DynamicTexture {
        Smooth(NativeImage image) {
            super(() -> "Slime lyrics", image);
            sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        }
    }

    public static Identifier texture(int width, int height, int[] argb) {
        NativeImage image = new NativeImage(width, height, false);
        for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) image.setPixel(x, y, argb[y * width + x]);
        Identifier id = Identifier.fromNamespaceAndPath(SlimeClient.MOD_ID, "lyrics/" + next++);
        Minecraft.getInstance().getTextureManager().register(id, new Smooth(image));
        return id;
    }

    private static Line upload(Raster r) {
        return new Line(texture(r.width, r.height, r.pixels), texture(r.glowWidth, r.glowHeight, r.glow), r.width, r.height, r.starts, r.ends);
    }

    /** A font that comes with the client: its file, and how much a thin one is thickened, in parts of its size. */
    private record Bundled(String file, float bold) {}

    private static final Map<String, Bundled> BUNDLED = Map.of("Poppins", new Bundled("poppins", 0), "Montserrat", new Bundled("montserrat", 0.055f),
            "Kanit", new Bundled("kanit", 0), "Fredoka", new Bundled("fredoka", 0.025f), "Unbounded", new Bundled("unbounded", 0.012f),
            "Bebas Neue", new Bundled("bebasneue", 0), "Pacifico", new Bundled("pacifico", 0), "Caveat", new Bundled("caveat", 0.015f));
    private static final Map<String, Font> LOADED = new java.util.concurrent.ConcurrentHashMap<>();

    private static Font font(String name) {
        Bundled b = BUNDLED.get(name);
        if (b == null) return new Font(name, Font.PLAIN, FONT_PX);
        return LOADED.computeIfAbsent(name, k -> {
            try (java.io.InputStream in = LyricsTextures.class.getResourceAsStream("/assets/slimeclient/fonts/lyrics/" + b.file() + ".ttf")) {
                return Font.createFont(Font.TRUETYPE_FONT, in).deriveFont(Font.PLAIN, (float) FONT_PX);
            } catch (Exception e) {
                SlimeClient.LOG.error("Lyrics font {} could not be read", name, e);
                return new Font(Font.SANS_SERIF, Font.PLAIN, FONT_PX);
            }
        });
    }

    private static Raster raster(String text, String fontName) {
        // letters the font lacks (Japanese, Korean, Thai …) come from a font of the PC that has them (TextRaster)
        Bundled bundled = BUNDLED.get(fontName);
        TextRaster.Result r = TextRaster.draw(text, font(fontName), bundled == null ? 0 : bundled.bold(), FONT_PX, PAD);
        int gw = r.width() / GLOW_SCALE + 1, gh = r.height() / GLOW_SCALE + 1;
        return new Raster(r.width(), r.height(), r.alpha(), gw, gh, glow(r.alpha(), r.width(), r.height(), gw, gh), r.starts(), r.ends());
    }

    /** The text small and blurred. */
    private static int[] glow(int[] argb, int width, int height, int gw, int gh) {
        float[] a = new float[gw * gh];
        for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) a[y / GLOW_SCALE * gw + x / GLOW_SCALE] += (argb[y * width + x] >>> 24) / 255f / (GLOW_SCALE * GLOW_SCALE);
        float[] b = new float[a.length];
        for (int pass = 0; pass < 3; pass++) {
            blur(a, b, gw, gh, 1, gw, 3);
            blur(b, a, gh, gw, gw, 1, 3);
        }
        int[] out = new int[a.length];
        for (int i = 0; i < a.length; i++) out[i] = Math.min(255, Math.round(a[i] * 2.4f * 255)) << 24 | 0xFFFFFF;
        return out;
    }

    /** A box blur along lines of {@code length} steps of {@code step}, with {@code lines} such lines {@code stride} apart. */
    private static void blur(float[] in, float[] out, int length, int lines, int step, int stride, int radius) {
        for (int l = 0; l < lines; l++) {
            int base = l * stride;
            for (int i = 0; i < length; i++) {
                float sum = 0;
                for (int k = -radius; k <= radius; k++) {
                    int j = i + k;
                    if (j >= 0 && j < length) sum += in[base + j * step];
                }
                out[base + i * step] = sum / (radius * 2 + 1);
            }
        }
    }

    // ------------------------------------------------------------------ album cover
    private static volatile int[] coverPixels;
    private static volatile int coverSize;
    private static Identifier cover;
    private static final int COVER = 96;

    /** The player wrote a new cover to this file. */
    public static void loadCover(Path file) {
        CompletableFuture.runAsync(() -> {
            try {
                BufferedImage src = javax.imageio.ImageIO.read(file.toFile());
                if (src == null) return;
                BufferedImage small = new BufferedImage(COVER, COVER, BufferedImage.TYPE_INT_ARGB);
                Graphics2D g = small.createGraphics();
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                g.drawImage(src, 0, 0, COVER, COVER, null);
                g.dispose();
                coverSize = COVER;
                coverPixels = small.getRGB(0, 0, COVER, COVER, null, 0, COVER);
                // 2.37: the main menu's Cover Art shows it big – keep it at its own size (up to 640 px), not 96
                int hs = Math.max(COVER, Math.min(HI_MAX, Math.max(src.getWidth(), src.getHeight())));
                BufferedImage hi = new BufferedImage(hs, hs, BufferedImage.TYPE_INT_ARGB);
                Graphics2D gh = hi.createGraphics();
                gh.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                gh.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
                gh.drawImage(src, 0, 0, hs, hs, null);
                gh.dispose();
                hiSize = hs;
                hiPixels = hi.getRGB(0, 0, hs, hs, null, 0, hs);
            } catch (Throwable ignored) {
                // no cover then
            }
        });
    }

    /** The current song's cover, or null when the player has none. */
    public static Identifier cover() {
        int[] px = coverPixels;
        if (px != null) {
            coverPixels = null;
            if (cover != null) Minecraft.getInstance().getTextureManager().release(cover);
            cover = texture(coverSize, coverSize, px);
        }
        return cover;
    }

    public static int coverSize() {
        return COVER;
    }

    // ------------------------------------------------------------------ 2.37: the big cover, with the one before it for a cross-fade
    private static final int HI_MAX = 640;
    private static volatile int[] hiPixels;
    private static volatile int hiSize;
    private static Identifier hi, hiPrev;
    private static long hiChangedAt;
    /** How long a new cover takes to fade in over the old one, in seconds. */
    public static final float COVER_FADE = 1.1f;

    /** The current song's cover at full size (up to 640 px), or null. */
    public static Identifier coverHi() {
        int[] px = hiPixels;
        if (px != null) {
            hiPixels = null;
            if (hiPrev != null) Minecraft.getInstance().getTextureManager().release(hiPrev);
            hiPrev = hi;
            hi = texture(hiSize, hiSize, px);
            hiChangedAt = System.currentTimeMillis();
        }
        if (hiPrev != null && coverHiFade() >= 1 && System.currentTimeMillis() - hiChangedAt > (long) (COVER_FADE * 1000) + 500) {
            Minecraft.getInstance().getTextureManager().release(hiPrev);
            hiPrev = null;
        }
        return hi;
    }

    /** The cover before the current one while it fades out (null when there is none). */
    public static Identifier coverHiPrevious() {
        return hiPrev;
    }

    /** 0 right after the cover changed … 1 once the new one has fully faded in. */
    public static float coverHiFade() {
        return Math.min(1, (System.currentTimeMillis() - hiChangedAt) / 1000f / COVER_FADE);
    }
}
