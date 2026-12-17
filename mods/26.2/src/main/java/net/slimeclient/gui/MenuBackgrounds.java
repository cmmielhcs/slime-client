package net.slimeclient.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.slimeclient.SlimeClient;
import net.slimeclient.lyrics.AudioLoop;
import net.slimeclient.lyrics.LyricsTextures;
import net.slimeclient.lyrics.MediaSession;
import net.slimeclient.net.SlimeNet;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;
import java.util.concurrent.CompletableFuture;

import static net.slimeclient.util.Render2D.*;

/**
 * 2.37: the main menu backgrounds. Eight free animated ones, four Interactive ones that move to the music your PC plays
 * (Slime+, the same audio helper as the launcher's Interactive backgrounds; Cover Art shows the Spotify cover) and
 * My Photo (Slime+): a picture of your own. Everything is drawn from quads, so they also work as small live previews.
 */
public final class MenuBackgrounds {
    private MenuBackgrounds() {}

    public record Bg(String id, String name, boolean interactive, boolean plus, int tint) {}

    public static final Bg[] ALL = {
            new Bg("Panorama", "Panorama", false, false, 0xFF7CFF6B),
            new Bg("Slime Night", "Slime Night", false, false, 0xFF7CFF6B),
            new Bg("Aurora", "Aurora", false, false, 0xFF5CF0C8),
            new Bg("Starfield", "Starfield", false, false, 0xFF9CB8FF),
            new Bg("Sunset", "Sunset", false, false, 0xFFFF8A4D),
            new Bg("Neon Grid", "Neon Grid", false, false, 0xFFFF4DD8),
            new Bg("Ocean", "Ocean", false, false, 0xFF4DB8FF),
            new Bg("Sakura", "Sakura", false, false, 0xFFFF9EC8),
            new Bg("Pulse Bars", "Pulse Bars", true, true, 0xFF7CFF6B),
            new Bg("Bass Rings", "Bass Rings", true, true, 0xFFB46BFF),
            new Bg("Cover Art", "Cover Art", true, true, 0xFF1ED760),
            new Bg("Sound Wave", "Sound Wave", true, true, 0xFF4DE3FF),
            new Bg("My Photo", "My Photo", false, true, 0xFFFFC94D)};

    public static Bg byId(String id) {
        for (Bg b : ALL) if (b.id().equals(id)) return b;
        return ALL[0];
    }

    public static boolean plus() {
        return SlimeNet.account != null && SlimeNet.account.plus();
    }

    /** the background really shown: a Slime+ one falls back to Slime Night without Slime+ */
    public static Bg shown(String id) {
        Bg b = byId(id);
        return b.plus() && !plus() ? byId("Slime Night") : b;
    }

    // ------------------------------------------------------------------ audio (live, or a gentle fake for previews)
    private static int seenBeats = -1;
    private static float beat, smoothBass, smoothLevel;
    private static long lastNs;
    private static final float[] BANDS = new float[48];

    /** Fills BANDS / beat / bass for this frame. {@code demo}: fake music (previews and without sound). */
    private static void audio(boolean demo, float t) {
        long now = System.nanoTime();
        float dt = lastNs == 0 ? 0.016f : Math.min(0.1f, (now - lastNs) / 1e9f);
        if (now - lastNs < 2_000_000) return; // already done this frame (previews draw several)
        lastNs = now;
        boolean live = !demo && AudioLoop.live() && AudioLoop.sound;
        if (live) {
            int b = AudioLoop.beats;
            if (seenBeats >= 0 && b > seenBeats) beat = 1;
            seenBeats = b;
            // 256 linear bins → 48 bands, more of them for the low end
            for (int i = 0; i < BANDS.length; i++) {
                int a = (int) (Math.pow(i / (float) BANDS.length, 1.8) * 200), z = Math.max(a + 1, (int) (Math.pow((i + 1) / (float) BANDS.length, 1.8) * 200));
                float m = 0;
                for (int k = a; k < z && k < 256; k++) m = Math.max(m, AudioLoop.FREQ[k]);
                BANDS[i] += (m - BANDS[i]) * Math.min(1, dt * (m > BANDS[i] ? 30 : 8));
            }
            smoothBass += (AudioLoop.bass - smoothBass) * Math.min(1, dt * 18);
            smoothLevel += (AudioLoop.level - smoothLevel) * Math.min(1, dt * 10);
        } else {
            // a calm made-up beat at 110 bpm, so the background still moves
            float bt = t * 110 / 60f;
            float ph = bt % 1;
            if (ph < 0.08f && beat < 0.5f) beat = 1;
            float kick = (float) Math.exp(-ph * 6) * (demo ? 1 : 0.35f);
            smoothBass = kick;
            smoothLevel = 0.3f + 0.2f * kick;
            for (int i = 0; i < BANDS.length; i++) {
                float f = i / (float) BANDS.length;
                float v = (1 - f) * 0.55f * kick + 0.18f * (0.5f + 0.5f * (float) Math.sin(t * 3 + i * 0.7f)) * (1 - f * 0.6f) + 0.06f;
                BANDS[i] += (v * (demo ? 1 : 0.55f) - BANDS[i]) * Math.min(1, dt * 12);
            }
        }
        beat = Math.max(0, beat - dt * 3.2f);
    }

    // ------------------------------------------------------------------ my photo
    private static final Path PHOTO = net.slimeclient.platform.Platform.configDir().resolve("slimeclient-menu-photo.png");
    private static volatile int[] photoPixels;
    private static volatile int photoW, photoH;
    private static Identifier photo;
    private static int pw, ph;
    private static boolean photoLoading;
    public static volatile String photoError;

    public static boolean hasPhoto() {
        return Files.exists(PHOTO);
    }

    /** Copies the picked picture into the config folder (as PNG, at most 2560 wide) and shows it. */
    public static CompletableFuture<Boolean> setPhoto(Path file) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                BufferedImage src = javax.imageio.ImageIO.read(file.toFile());
                if (src == null) {
                    photoError = "That file is no picture I can read (PNG, JPG, BMP or GIF)";
                    return false;
                }
                BufferedImage img = scaled(src, 2560);
                Files.createDirectories(PHOTO.getParent());
                javax.imageio.ImageIO.write(img, "png", PHOTO.toFile());
                photoError = null;
                load(img);
                return true;
            } catch (Throwable e) {
                photoError = "Could not use that picture";
                SlimeClient.LOG.warn("Menu photo", e);
                return false;
            }
        });
    }

    public static void removePhoto() {
        try {
            Files.deleteIfExists(PHOTO);
        } catch (Exception ignored) {
        }
        if (photo != null) Minecraft.getInstance().getTextureManager().release(photo);
        photo = null;
    }

    private static BufferedImage scaled(BufferedImage src, int max) {
        int w = src.getWidth(), h = src.getHeight();
        float s = Math.min(1, max / (float) Math.max(w, h));
        int nw = Math.max(1, Math.round(w * s)), nh = Math.max(1, Math.round(h * s));
        BufferedImage out = new BufferedImage(nw, nh, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.drawImage(src, 0, 0, nw, nh, null);
        g.dispose();
        return out;
    }

    private static void load(BufferedImage img) {
        photoW = img.getWidth();
        photoH = img.getHeight();
        photoPixels = img.getRGB(0, 0, photoW, photoH, null, 0, photoW);
    }

    private static Identifier photo() {
        int[] px = photoPixels;
        if (px != null) {
            photoPixels = null;
            if (photo != null) Minecraft.getInstance().getTextureManager().release(photo);
            photo = LyricsTextures.texture(photoW, photoH, px);
            pw = photoW;
            ph = photoH;
        }
        if (photo == null && !photoLoading && hasPhoto()) {
            photoLoading = true;
            CompletableFuture.runAsync(() -> {
                try {
                    BufferedImage img = javax.imageio.ImageIO.read(PHOTO.toFile());
                    if (img != null) load(img);
                } catch (Throwable ignored) {
                }
                photoLoading = false;
            });
        }
        return photo;
    }

    // ------------------------------------------------------------------ drawing
    private static final Random R = new Random();

    private static float hash(int i, int salt) {
        R.setSeed(i * 7919L + salt * 104729L);
        return R.nextFloat();
    }

    /**
     * Draws background {@code id} into x, y, w, h. {@code demo}: a preview (fake music, no helper started).
     * Returns false for Panorama (the caller draws Minecraft's panorama itself).
     */
    public static boolean draw(GuiGraphicsExtractor ctx, String id, float x, float y, float w, float h, float t, boolean demo) {
        Bg b = demo ? byId(id) : shown(id);
        if (b.interactive()) {
            if (!demo) {
                AudioLoop.want();
                if (b.id().equals("Cover Art")) MediaSession.start();
            }
            audio(demo, t);
        }
        float s = h / 240f; // sizes are made for a 240 high screen
        switch (b.id()) {
            case "Panorama" -> {
                if (!demo) return false;
                grad(ctx, x, y, w, h, 0xFF6FA8DC, 0xFF9FD0F0);
                ctx.fill((int) x, (int) (y + h * 0.62f), (int) (x + w), (int) (y + h), 0xFF5A8F3C);
                ctx.fill((int) x, (int) (y + h * 0.7f), (int) (x + w), (int) (y + h), 0xFF7A5634);
            }
            case "Slime Night" -> slimeNight(ctx, x, y, w, h, t, s);
            case "Aurora" -> aurora(ctx, x, y, w, h, t, s);
            case "Starfield" -> starfield(ctx, x, y, w, h, t, s);
            case "Sunset" -> sunset(ctx, x, y, w, h, t, s);
            case "Neon Grid" -> neonGrid(ctx, x, y, w, h, t, s);
            case "Ocean" -> ocean(ctx, x, y, w, h, t, s);
            case "Sakura" -> sakura(ctx, x, y, w, h, t, s);
            case "Pulse Bars" -> pulseBars(ctx, x, y, w, h, t, s);
            case "Bass Rings" -> bassRings(ctx, x, y, w, h, t, s);
            case "Cover Art" -> coverArt(ctx, x, y, w, h, t, s, demo);
            case "Sound Wave" -> soundWave(ctx, x, y, w, h, t, s);
            case "My Photo" -> myPhoto(ctx, x, y, w, h, t, s);
            default -> slimeNight(ctx, x, y, w, h, t, s);
        }
        return true;
    }

    private static void grad(GuiGraphicsExtractor ctx, float x, float y, float w, float h, int top, int bottom) {
        ctx.fillGradient((int) Math.floor(x), (int) Math.floor(y), (int) Math.ceil(x + w), (int) Math.ceil(y + h), top, bottom);
    }

    private static void orb(GuiGraphicsExtractor ctx, float cx, float cy, float r, int color) {
        tinted(ctx, GLOW, cx - r, cy - r, r * 2, r * 2, 0, 0, 64, 64, 64, 64, color);
    }

    /** a straight line as a rotated thin rectangle */
    private static void line(GuiGraphicsExtractor ctx, float x1, float y1, float x2, float y2, float th, int color) {
        float dx = x2 - x1, dy = y2 - y1, len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len < 0.5f) return;
        var m = ctx.pose();
        m.pushMatrix();
        m.translate(x1, y1);
        m.rotate((float) Math.atan2(dy, dx));
        roundRect(ctx, 0, -th / 2, len, th, Math.min(th / 2, 1), color);
        m.popMatrix();
    }

    private static void slimeNight(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float t, float s) {
        grad(ctx, x, y, w, h, 0xFF06140A, 0xFF0B2412);
        for (int i = 0; i < 7; i++) {
            float px = x + w * (0.1f + 0.8f * hash(i, 1)) + (float) Math.sin(t * 0.2f + i) * w * 0.06f;
            float py = y + h * (0.15f + 0.7f * hash(i, 2)) + (float) Math.cos(t * 0.17f + i * 2) * h * 0.06f;
            orb(ctx, px, py, (50 + 60 * hash(i, 3)) * s, alpha(i % 2 == 0 ? 0xFF3CC85A : 0xFF7CFF6B, 0.16f + 0.08f * (float) Math.sin(t + i)));
        }
        for (int i = 0; i < 40; i++) {
            float sp = 0.02f + 0.04f * hash(i, 4);
            float py = y + h * (1.1f - ((hash(i, 5) + t * sp) % 1.2f));
            float px = x + w * hash(i, 6) + (float) Math.sin(t * 0.6f + i) * 6 * s;
            float r = (1 + 2.5f * hash(i, 7)) * s;
            roundRect(ctx, px - r, py - r, r * 2, r * 2, r * 0.4f, alpha(0xFF7CFF6B, 0.25f + 0.3f * hash(i, 8)));
        }
    }

    private static void stars(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float t, float s, int n, float maxY) {
        for (int i = 0; i < n; i++) {
            float px = x + w * hash(i, 11), py = y + h * maxY * hash(i, 12);
            float tw = 0.35f + 0.65f * (0.5f + 0.5f * (float) Math.sin(t * (1 + 2 * hash(i, 13)) + i));
            float r = (0.5f + hash(i, 14)) * s;
            roundRect(ctx, px - r / 2, py - r / 2, r, r, r / 2, alpha(0xFFFFFFFF, tw * 0.8f));
        }
    }

    private static void aurora(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float t, float s) {
        grad(ctx, x, y, w, h, 0xFF030814, 0xFF0A1A2A);
        stars(ctx, x, y, w, h, t, s, 70, 0.8f);
        int cols = Math.max(24, (int) (w / (6 * s)));
        int[] colors = {0xFF3CFFB0, 0xFF4DC8FF, 0xFFB46BFF};
        for (int band = 0; band < 3; band++) {
            for (int c = 0; c < cols; c++) {
                float f = c / (float) cols;
                float wave = (float) (Math.sin(f * 6 + t * 0.5f + band * 2) * 0.5 + Math.sin(f * 13 - t * 0.8f + band) * 0.25);
                float cy = y + h * (0.28f + band * 0.09f + wave * 0.07f);
                float bh = h * (0.18f + 0.1f * (float) Math.sin(f * 9 + t * 0.7f + band));
                float a = 0.12f + 0.1f * (float) Math.sin(f * 5 + t * 0.9f + band * 1.7f);
                float cw = w / cols + 1;
                tinted(ctx, GLOW, x + c * w / cols - cw * 0.5f, cy - bh / 2, cw * 2, bh, 16, 0, 32, 64, 64, 64, alpha(colors[band], Math.max(0, a)));
            }
        }
        // snowy ground
        ctx.fillGradient((int) x, (int) (y + h * 0.86f), (int) (x + w), (int) (y + h), 0xFF0E1C26, 0xFF05090F);
    }

    private static void starfield(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float t, float s) {
        grad(ctx, x, y, w, h, 0xFF02030A, 0xFF070A1C);
        float cx = x + w / 2, cy = y + h / 2;
        orb(ctx, cx, cy, 110 * s, alpha(0xFF6B7BFF, 0.12f));
        for (int i = 0; i < 160; i++) {
            float ang = hash(i, 21) * 6.2832f, sp = 0.08f + 0.25f * hash(i, 22);
            float d = (hash(i, 23) + t * sp) % 1;
            float dd = d * d;
            float r = dd * Math.max(w, h) * 0.75f;
            float px = cx + (float) Math.cos(ang) * r, py = cy + (float) Math.sin(ang) * r;
            float len = (2 + dd * 18) * s, th = (0.4f + dd * 1.6f) * s;
            line(ctx, px - (float) Math.cos(ang) * len, py - (float) Math.sin(ang) * len, px, py, th, alpha(i % 5 == 0 ? 0xFFB8C8FF : 0xFFFFFFFF, Math.min(1, d * 1.6f)));
        }
    }

    private static void sunset(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float t, float s) {
        grad(ctx, x, y, w, h * 0.6f, 0xFF2A1240, 0xFFFF7A45);
        grad(ctx, x, y + h * 0.6f, w, h * 0.4f, 0xFFFF9A5A, 0xFF3A1838);
        float sx = x + w / 2, sy = y + h * 0.58f, r = 46 * s;
        orb(ctx, sx, sy, r * 2.6f, alpha(0xFFFFB45A, 0.45f));
        roundRect(ctx, sx - r, sy - r, r * 2, r * 2, r, 0xFFFFD27A);
        for (int i = 0; i < 5; i++) {
            float ly = sy + r * (0.15f + i * 0.17f) + (t * 4 * s) % (r * 0.17f);
            roundRect(ctx, sx - r, ly, r * 2, (1.2f + i * 0.9f) * s, 0, 0xFFFF9A5A);
        }
        // hills, back to front
        int[] hc = {0xFF5A2448, 0xFF3E1A3C, 0xFF24102A};
        for (int layer = 0; layer < 3; layer++) {
            int cols = 60;
            float speed = 4 + layer * 6;
            for (int c = 0; c <= cols; c++) {
                float f = c / (float) cols, wx = f * w;
                float k = f * (3 + layer * 2) + (t * speed * s) / w * 3 + layer * 3;
                float hy = y + h * (0.6f + layer * 0.1f) - (float) (Math.sin(k) * 0.5 + Math.sin(k * 2.3) * 0.25 + 0.5) * h * (0.09f + 0.03f * layer);
                ctx.fill((int) (x + wx), (int) hy, (int) (x + wx + w / cols + 1), (int) (y + h), hc[layer]);
            }
        }
    }

    private static void neonGrid(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float t, float s) {
        float hz = y + h * 0.55f;
        grad(ctx, x, y, w, hz - y, 0xFF0A0420, 0xFF3A0A4A);
        grad(ctx, x, hz, w, y + h - hz, 0xFF12031E, 0xFF05010A);
        stars(ctx, x, y, w, h, t, s, 40, 0.45f);
        float sx = x + w / 2, r = 50 * s;
        orb(ctx, sx, hz - r * 0.3f, r * 2.4f, alpha(0xFFFF4DD8, 0.35f));
        ctx.fillGradient((int) (sx - r), (int) (hz - r * 1.3f), (int) (sx + r), (int) hz, 0xFFFFE04D, 0xFFFF3D8A);
        for (int i = 0; i < 6; i++) {
            float ly = hz - r * 0.15f - i * r * 0.16f;
            ctx.fill((int) (sx - r), (int) ly, (int) (sx + r), (int) (ly + Math.max(1, (6 - i) * 0.6f * s)), 0xFF3A0A4A);
        }
        int col = 0xFFFF4DD8;
        // horizontal lines rushing towards you
        for (int i = 0; i < 14; i++) {
            float d = ((i + (t * 0.8f) % 1) / 14f);
            float ly = hz + (y + h - hz) * d * d;
            ctx.fill((int) x, (int) ly, (int) (x + w), (int) (ly + Math.max(1, d * 2 * s)), alpha(col, 0.25f + 0.6f * d));
        }
        for (int i = -12; i <= 12; i++) {
            float bx = sx + i * w * 0.09f;
            line(ctx, sx + i * w * 0.012f, hz, sx + (bx - sx) * 3.2f, y + h, Math.max(1, 1.1f * s), alpha(col, 0.55f));
        }
        orb(ctx, sx, hz, w * 0.4f, alpha(col, 0.12f));
    }

    private static void ocean(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float t, float s) {
        grad(ctx, x, y, w, h, 0xFF0A3A66, 0xFF020C1E);
        for (int i = 0; i < 6; i++) {
            float lx = x + w * (0.1f + 0.15f * i) + (float) Math.sin(t * 0.3f + i) * 20 * s;
            tinted(ctx, GLOW, lx, y - 10, 30 * s, h * 0.8f, 16, 0, 32, 64, 64, 64, alpha(0xFF8FD8FF, 0.08f + 0.04f * (float) Math.sin(t + i)));
        }
        int cols = 70;
        for (int band = 0; band < 3; band++) {
            for (int c = 0; c <= cols; c++) {
                float f = c / (float) cols;
                float wy = y + h * (0.55f + band * 0.14f) + (float) Math.sin(f * 10 + t * (0.8f + band * 0.3f) + band) * 6 * s;
                ctx.fill((int) (x + f * w), (int) wy, (int) (x + f * w + w / cols + 1), (int) (y + h), alpha(0xFF041A33, 0.35f + band * 0.15f));
            }
        }
        for (int i = 0; i < 30; i++) {
            float sp = 0.04f + 0.06f * hash(i, 31);
            float py = y + h * (1.05f - ((hash(i, 32) + t * sp) % 1.1f));
            float px = x + w * hash(i, 33) + (float) Math.sin(t * 2 + i) * 4 * s;
            float r = (1.5f + 3 * hash(i, 34)) * s;
            roundOutline(ctx, px - r, py - r, r * 2, r * 2, r, Math.max(0.6f, 0.5f * s), alpha(0xFFBFEFFF, 0.45f));
        }
    }

    private static void sakura(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float t, float s) {
        grad(ctx, x, y, w, h, 0xFFFFD6E6, 0xFF9A5A8A);
        orb(ctx, x + w * 0.75f, y + h * 0.25f, 90 * s, alpha(0xFFFFFFFF, 0.35f));
        // branches
        for (int i = 0; i < 3; i++) {
            float by = y + h * (0.1f + i * 0.12f);
            line(ctx, x - 5, by, x + w * (0.35f - i * 0.06f), by + h * 0.08f, (3 - i * 0.7f) * s, 0xFF3A2030);
            for (int k = 0; k < 7; k++) {
                float f = k / 7f;
                float px = x + w * (0.35f - i * 0.06f) * f, py = by + h * 0.08f * f;
                orb(ctx, px, py - 2 * s, 14 * s, alpha(0xFFFF7EB8, 0.9f));
                roundRect(ctx, px - 2.5f * s, py - 4.5f * s, 5 * s, 5 * s, 2.5f * s, 0xFFFFD0E4);
            }
        }
        var m = ctx.pose();
        for (int i = 0; i < 55; i++) {
            float sp = 0.05f + 0.06f * hash(i, 41);
            float d = (hash(i, 42) + t * sp) % 1.15f;
            float py = y + h * (d - 0.1f);
            float px = x + w * hash(i, 43) + (float) Math.sin(t * 1.2f + i) * 18 * s + d * 40 * s;
            float r = (2 + 2.5f * hash(i, 44)) * s;
            m.pushMatrix();
            m.translate(px, py);
            m.rotate(t * (1 + hash(i, 45)) + i);
            roundRect(ctx, -r, -r * 0.6f, r * 2, r * 1.2f, r * 0.6f, alpha(i % 3 == 0 ? 0xFFFFFFFF : 0xFFFFB8D8, 0.85f));
            m.popMatrix();
        }
    }

    // ---------------------------------------------------------------- interactive
    private static void pulseBars(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float t, float s) {
        grad(ctx, x, y, w, h, 0xFF040A06, 0xFF0A1C10);
        int c = ACCENT;
        orb(ctx, x + w / 2, y + h * 0.75f, w * (0.35f + 0.15f * smoothBass), alpha(c, 0.12f + 0.25f * beat));
        int n = BANDS.length;
        float bw = w / (n * 2f), base = y + h * 0.82f;
        for (int i = 0; i < n; i++) {
            float v = Math.min(1, BANDS[i]);
            float bh = (4 + v * h * 0.55f);
            int col = lerpColor(c, 0xFFFFFFFF, v * 0.4f);
            for (int side = -1; side <= 1; side += 2) {
                float bx = x + w / 2 + side * (i + 0.5f) * bw - bw * 0.35f;
                roundRect(ctx, bx, base - bh, bw * 0.7f, bh, bw * 0.3f, alpha(col, 0.85f));
                roundRect(ctx, bx, base + 2 * s, bw * 0.7f, bh * 0.35f, bw * 0.3f, alpha(col, 0.18f));
            }
        }
        ctx.fill((int) x, (int) base, (int) (x + w), (int) (base + Math.max(1, s)), alpha(c, 0.5f));
    }

    private static void bassRings(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float t, float s) {
        int c = 0xFFB46BFF, c2 = 0xFF4DE3FF;
        grad(ctx, x, y, w, h, lerpColor(0xFF080412, 0xFF1C0A30, smoothBass), 0xFF04020A);
        float cx = x + w / 2, cy = y + h / 2;
        orb(ctx, cx, cy, (60 + 120 * smoothBass) * s, alpha(c, 0.2f + 0.35f * beat));
        for (int i = 0; i < 6; i++) {
            float ph = ((t * 0.35f + i / 6f) % 1);
            float r = (20 + ph * Math.max(w, h) * 0.55f / s) * s * (1 + 0.15f * smoothBass);
            roundOutline(ctx, cx - r, cy - r, r * 2, r * 2, r, (1 + 3 * (1 - ph) * (0.4f + smoothBass)) * s, alpha(i % 2 == 0 ? c : c2, (1 - ph) * 0.6f));
        }
        int n = BANDS.length;
        float rr = (34 + 10 * smoothBass) * s;
        for (int i = 0; i < n * 2; i++) {
            float v = BANDS[i % n];
            float ang = (float) (i / (n * 2.0) * Math.PI * 2 - Math.PI / 2);
            float l = (3 + v * 40) * s;
            line(ctx, cx + (float) Math.cos(ang) * rr, cy + (float) Math.sin(ang) * rr, cx + (float) Math.cos(ang) * (rr + l), cy + (float) Math.sin(ang) * (rr + l),
                    Math.max(1, 1.6f * s), alpha(lerpColor(c, c2, v), 0.9f));
        }
        roundRect(ctx, cx - rr * 0.8f, cy - rr * 0.8f, rr * 1.6f, rr * 1.6f, rr * 0.8f, alpha(0xFF100620, 0.9f));
        roundOutline(ctx, cx - rr * 0.8f, cy - rr * 0.8f, rr * 1.6f, rr * 1.6f, rr * 0.8f, 1.5f * s, alpha(c, 0.6f + 0.4f * beat));
    }

    private static void coverArt(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float t, float s, boolean demo) {
        // 2.37: the full-size cover (not the 96 px one of the lyrics), cross-faded when the song changes
        Identifier cov = demo ? null : LyricsTextures.coverHi();
        Identifier old = demo ? null : LyricsTextures.coverHiPrevious();
        float fade = old == null ? 1 : easeInOut(LyricsTextures.coverHiFade());
        MediaSession.Track tr = demo ? null : MediaSession.track();
        // the lines and glow follow the colour picked in Client Theme
        int g = ACCENT | 0xFF000000;
        grad(ctx, x, y, w, h, lerpColor(0xFF0A120D, g, 0.06f), 0xFF050806);
        if (cov != null) {
            // the cover huge and soft behind everything: drawn a few times, a little shifted, very transparent
            float big = Math.max(w, h) * 1.3f;
            for (int k = 0; k < 5; k++) {
                float ox = (float) Math.sin(t * 0.2f + k * 1.3f) * 20 * s, oy = (float) Math.cos(t * 0.17f + k) * 20 * s;
                if (old != null && fade < 1) texture(ctx, old, x + w / 2 - big / 2 + ox, y + h / 2 - big / 2 + oy, big, big, 0, 0, 1, 1, 1, 1, 0.16f * (1 - fade));
                texture(ctx, cov, x + w / 2 - big / 2 + ox, y + h / 2 - big / 2 + oy, big, big, 0, 0, 1, 1, 1, 1, 0.16f * fade);
            }
            ctx.fill((int) x, (int) y, (int) (x + w), (int) (y + h), 0x88000000);
        } else {
            orb(ctx, x + w * 0.3f, y + h * 0.4f, 120 * s, alpha(g, 0.15f));
            orb(ctx, x + w * 0.7f, y + h * 0.6f, 120 * s, alpha(lerpColor(g, 0xFF1E90D7, 0.6f), 0.13f));
        }
        // the cover goes beside the menu buttons, not behind them: right of them (Buttons: Left), or on the right side
        // when the screen is wide enough; on narrow screens it stays in the middle
        var sm = net.slimeclient.module.ModuleManager.SLIME_MENU;
        boolean left = sm != null && sm.layout.is("Left");
        float half = Math.min(105, (w - 40) / 2);                          // the title screen's buttons: 210 wide
        float freeFrom = left ? x + 36 + half * 2 : x + w / 2 + half;      // where the free space right of them starts
        float avail = x + w - freeFrom - 16;
        // the ring around it reaches 0.72 x size plus its lines (32 px at full size, shrinking with the cover):
        // all of it fits the free space, so a small screen gets a smaller cover beside the buttons
        float want = (82 + 10 * smoothBass) * s, size, cx;
        float fit = avail / (1.44f + 64 * s / want);
        if (fit >= 34) {
            size = Math.min(want, fit);
            cx = freeFrom + avail / 2 + 8;
        } else {
            size = want;
            cx = x + w * 0.5f;
        }
        float lk = size / want; // how much the ring's lines shrink with it
        textMax = cx == x + w * 0.5f ? w : (avail + 16) * 0.95f;
        float cy = y + h * 0.5f;
        // while a new cover comes in, the ring flares up once
        float flare = old != null && fade < 1 ? (float) Math.sin(fade * Math.PI) : 0;
        // spectrum ring around the cover
        int n = BANDS.length;
        float rr = size * 0.72f;
        for (int i = 0; i < n * 2; i++) {
            float v = BANDS[i % n];
            float ang = (float) (i / (n * 2.0) * Math.PI * 2 - Math.PI / 2 + t * 0.15f);
            float l = (2 + v * 30 + flare * 10) * s * lk;
            // a soft shade from the theme colour to a lighter one along each line's length
            int lc = lerpColor(g, 0xFFFFFFFF, 0.15f + 0.35f * v);
            line(ctx, cx + (float) Math.cos(ang) * rr, cy + (float) Math.sin(ang) * rr, cx + (float) Math.cos(ang) * (rr + l), cy + (float) Math.sin(ang) * (rr + l),
                    Math.max(1, 1.4f * s), alpha(lc, 0.75f + 0.2f * flare));
        }
        glow(ctx, cx - size / 2, cy - size / 2, size, size, 8 * s, alpha(g, 0.25f + 0.4f * beat + 0.3f * flare), (10 + 8 * flare) * s);
        if (cov != null) {
            // the old cover shrinks away and fades, the new one settles in from a little bigger
            if (old != null && fade < 1) {
                float so = size * (1 - 0.12f * fade);
                texture(ctx, old, cx - so / 2, cy - so / 2, so, so, 0, 0, 1, 1, 1, 1, 1 - fade);
            }
            float sn = size * (1.1f - 0.1f * fade);
            texture(ctx, cov, cx - sn / 2, cy - sn / 2, sn, sn, 0, 0, 1, 1, 1, 1, fade);
            roundOutline(ctx, cx - size / 2 - 1, cy - size / 2 - 1, size + 2, size + 2, 2 * s, Math.max(1, s), alpha(g, 0.35f + 0.3f * beat));
        } else {
            roundRect(ctx, cx - size / 2, cy - size / 2, size, size, 8 * s, 0xFF16241B);
            // a note symbol
            roundRect(ctx, cx - 10 * s, cy + 6 * s, 10 * s, 8 * s, 4 * s, g);
            roundRect(ctx, cx - 2 * s, cy - 16 * s, 2.5f * s, 26 * s, 1 * s, g);
            roundRect(ctx, cx - 2 * s, cy - 16 * s, 14 * s, 4 * s, 1.5f * s, g);
        }
        if (tr != null) {
            // title and artist: the old ones float up and fade, the new ones rise in from below
            String key = tr.title() + "\n" + tr.artist();
            long now = System.currentTimeMillis();
            if (!key.equals(textNow)) {
                textOld = textNow;
                textNow = key;
                textAt = now;
            }
            float k = textOld == null ? 1 : easeInOut(Math.min(1, (now - textAt) / 700f));
            float sc = Math.max(0.8f, 1.1f * s), ty = cy + size / 2 + rr * 0.4f + 6 * s;
            if (textOld != null && k < 1) songText(ctx, textOld, cx, ty - 8 * s * k, sc, 1 - k);
            songText(ctx, textNow, cx, ty + 8 * s * (1 - k), sc, k);
        } else if (!demo) {
            centeredText(ctx, "Play a song on Spotify", cx, cy + size / 2 + rr * 0.4f + 6 * s, 0xFFB0C8B8, Math.max(0.7f, 0.9f * s), false);
        }
    }

    private static String textNow, textOld;
    private static long textAt;
    /** How wide the song's title may be (the free space beside the buttons). */
    private static float textMax = 1000;

    private static void songText(GuiGraphicsExtractor ctx, String key, float cx, float y, float sc, float a) {
        if (a <= 0.02f) return;
        int nl = key.indexOf('\n');
        // smaller beside the buttons, so it fits the space
        float ts = Math.min(sc, Math.max(0.6f, textMax / 140f));
        centeredText(ctx, fit(key.substring(0, nl), textMax / ts), cx, y, alpha(0xFFFFFFFF, a), ts, true);
        centeredText(ctx, fit(key.substring(nl + 1), textMax / (ts * 0.8f)), cx, y + 11 * ts, alpha(lerpColor(0xFFB0C8B8, ACCENT, 0.25f), a), ts * 0.8f, false);
    }

    /** The text, cut with "…" so it is at most max wide (unscaled pixels). */
    private static String fit(String s, float max) {
        if (width(s) <= max) return s;
        while (s.length() > 1 && width(s + "…") > max) s = s.substring(0, s.length() - 1);
        return s.trim() + "…";
    }

    private static float easeInOut(float f) {
        return f < 0.5f ? 4 * f * f * f : 1 - (float) Math.pow(-2 * f + 2, 3) / 2;
    }

    private static void soundWave(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float t, float s) {
        int c = 0xFF4DE3FF, c2 = 0xFF7CFF6B;
        grad(ctx, x, y, w, h, 0xFF03101A, 0xFF020608);
        orb(ctx, x + w / 2, y + h / 2, w * 0.3f * (1 + smoothBass * 0.5f), alpha(c, 0.08f + 0.2f * beat));
        int n = BANDS.length, pts = 90;
        for (int layer = 0; layer < 3; layer++) {
            float px = x, py = y + h / 2;
            for (int i = 0; i <= pts; i++) {
                float f = i / (float) pts;
                float band = BANDS[Math.min(n - 1, (int) (Math.abs(f - 0.5f) * 2 * (n - 1)))];
                float env = (float) Math.sin(f * Math.PI);
                float yy = y + h / 2 + (float) Math.sin(f * (8 + layer * 3) + t * (2 + layer) + layer) * env * (10 + band * h * 0.3f) * s / Math.max(0.5f, s) * (layer == 0 ? 1 : 0.6f);
                float xx = x + f * w;
                if (i > 0) line(ctx, px, py, xx, yy, (layer == 0 ? 2.2f : 1.2f) * Math.max(0.6f, s), alpha(layer == 1 ? c2 : c, layer == 0 ? 0.95f : 0.45f));
                px = xx;
                py = yy;
            }
        }
    }

    private static void myPhoto(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float t, float s) {
        Identifier p = photo();
        if (p == null || pw == 0) {
            slimeNight(ctx, x, y, w, h, t, s);
            centeredText(ctx, hasPhoto() ? "Loading your photo…" : "Pick a photo in Customize", x + w / 2, y + h * 0.88f, 0xFFB0C8B8, Math.max(0.6f, 0.8f * s), false);
            return;
        }
        // cover the area, slowly drifting and zooming (Ken Burns)
        float zoom = 1.06f + 0.04f * (float) Math.sin(t * 0.05f);
        float sc = Math.max(w / pw, h / ph) * zoom;
        float dw = pw * sc, dh = ph * sc;
        float ox = (float) Math.sin(t * 0.04f) * (dw - w) * 0.45f, oy = (float) Math.cos(t * 0.033f) * (dh - h) * 0.45f;
        ctx.enableScissor((int) x, (int) y, (int) Math.ceil(x + w), (int) Math.ceil(y + h));
        texture(ctx, p, x + w / 2 - dw / 2 + ox, y + h / 2 - dh / 2 + oy, dw, dh, 0, 0, 1, 1, 1, 1, 1);
        ctx.disableScissor();
    }
}
