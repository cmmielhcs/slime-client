package net.slimeclient.gui.home;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.slimeclient.SlimeClient;
import net.slimeclient.lyrics.LyricsTextures;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

import static net.slimeclient.util.Render2D.*;

/**
 * 2.38: the backgrounds of the "Slime Client" main menu – pictures of real Minecraft places (a plains river, villages,
 * a cherry grove, a beach at sunset …). The launcher puts them in ~/.slimeclient/scenes; the picture is drawn a bit
 * larger than the screen, slides against the mouse and slowly drifts like a camera. Without the files: the panorama.
 */
public final class HomeScenes {
    private HomeScenes() {}

    public record Scene(String id, String name) {}

    public static final Scene[] ALL = {
            new Scene("plains", "Plains"), new Scene("village", "Village"), new Scene("cherry", "Cherry Grove"),
            new Scene("taiga_village", "Taiga Village"), new Scene("desert_village", "Desert Village"),
            new Scene("savanna_village", "Savanna Sunset"), new Scene("snowy_village", "Snowy Village"),
            new Scene("beach", "Beach Sunset"), new Scene("birch", "Birch Forest"), new Scene("jungle", "Jungle River")};

    public static final String RANDOM = "random";
    private static final Path DIR = Path.of(System.getProperty("user.home"), ".slimeclient", "scenes");

    /** A loaded picture: the texture and its size (0 while it loads, -1 when it could not be read). */
    private record Tex(Identifier id, int w, int h) {}

    private static final Tex LOADING = new Tex(null, 0, 0), MISSING = new Tex(null, -1, -1);
    private static final Map<String, Tex> FULL = new ConcurrentHashMap<>(), THUMB = new ConcurrentHashMap<>();
    private static String randomPick;
    private static String shownFull;
    private static long readyAt;

    private static Boolean available;

    /** True when the launcher put the pictures there (checked once per game start). */
    public static boolean available() {
        if (available == null) {
            boolean any = false;
            for (Scene s : ALL) if (Files.isRegularFile(DIR.resolve(s.id() + ".jpg"))) any = true;
            available = any;
        }
        return available;
    }

    /** The scene behind the menu now: the chosen one, or for Random one picked per game start. */
    public static String current() {
        String c = HomeSettings.scene();
        if (!RANDOM.equals(c) && byId(c) != null) return c;
        if (randomPick == null) {
            java.util.List<String> have = new java.util.ArrayList<>();
            for (Scene s : ALL) if (Files.isRegularFile(DIR.resolve(s.id() + ".jpg"))) have.add(s.id());
            randomPick = have.isEmpty() ? ALL[0].id() : have.get(new java.util.Random().nextInt(have.size()));
        }
        return randomPick;
    }

    /** Random again: a new pick next time the menu opens. */
    public static void reroll() {
        randomPick = null;
    }

    public static Scene byId(String id) {
        for (Scene s : ALL) if (s.id().equals(id)) return s;
        return null;
    }

    /** 2.38: when the camera fly-in started (0: none); it waits for the picture to be there. */
    public static long introAt;
    /** dev: the fly-in value of the last frame. */
    public static float lastIntro = -1;
    private static final float INTRO_MS = 3200;

    /** 0 = far away (start of the fly-in) … 1 = resting. */
    private static float intro() {
        if (introAt == 0) return 1;
        // the loading screen is still over the menu: the fly-in waits for it
        Minecraft mc = Minecraft.getInstance();
        if (mc.gui.overlay() != null) {
            introAt = System.currentTimeMillis();
            return 0;
        }
        float p = Math.min(1, (System.currentTimeMillis() - Math.max(introAt, readyAt)) / INTRO_MS);
        if (p >= 1) {
            introAt = 0;
            return 1;
        }
        p = Math.max(0, p);
        return p < 0.5f ? 4 * p * p * p : 1 - (float) Math.pow(-2 * p + 2, 3) / 2;
    }

    /**
     * The menu background: {@code x/y/w/h} is the area (already larger than the screen, shifted by the parallax).
     * Returns false when the picture is not there (yet); the caller then draws the panorama.
     */
    public static boolean draw(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float seconds) {
        String id = current();
        Tex t = get(FULL, id, 0);
        if (t.id() == null) return false;
        if (!id.equals(shownFull)) {
            // the old picture is not needed any more
            if (shownFull != null) {
                Tex old = FULL.remove(shownFull);
                if (old != null && old.id() != null) Minecraft.getInstance().getTextureManager().release(old.id());
            }
            shownFull = id;
            readyAt = System.currentTimeMillis();
        }
        // cover the area, then a slow camera drift: a little zoom in and out and a sideways glide
        float s = Math.max(w / t.w(), h / t.h());
        // 2.38: on start and when you come back from a world the camera starts further away and a little higher,
        // then glides in to where it rests
        float in = intro();
        lastIntro = in;
        // 2.38: the pictures are taken from standing height now, so only a small zoom (sharp, and the ground stays under the skin)
        float zoom = 1.0f + (0.06f + 0.02f * (float) Math.sin(seconds / 23.0)) * in;
        float dw = t.w() * s * zoom, dh = t.h() * s * zoom;
        float dx = x + (w - dw) / 2 + (float) Math.sin(seconds / 31.0) * (dw - w) * 0.35f;
        float dy = y + (h - dh) / 2 + (float) Math.cos(seconds / 37.0) * (dh - h) * 0.25f * in + (dh - h) * 0.45f * (1 - in);
        float fade = Math.min(1, (System.currentTimeMillis() - readyAt) / 600f);
        tinted(ctx, t.id(), dx, dy, dw, dh, 0, 0, t.w(), t.h(), t.w(), t.h(), alpha(0xFFFFFFFF, fade));
        return fade >= 1;
    }

    /** A small picture of a scene for the chooser (false while it loads). */
    public static boolean thumb(GuiGraphicsExtractor ctx, String id, float x, float y, float w, float h, float a) {
        Tex t = get(THUMB, id, 240);
        if (t.id() == null) return false;
        float s = Math.max(w / t.w(), h / t.h());
        int rw = Math.round(w / s), rh = Math.round(h / s);
        tinted(ctx, t.id(), x, y, w, h, (t.w() - rw) / 2, (t.h() - rh) / 2, rw, rh, t.w(), t.h(), alpha(0xFFFFFFFF, a));
        return true;
    }

    /** The texture of a scene, read in the background the first time ({@code width} > 0: made smaller). */
    private static Tex get(Map<String, Tex> cache, String id, int width) {
        Tex t = cache.get(id);
        if (t != null) return t;
        cache.put(id, LOADING);
        CompletableFuture.runAsync(() -> {
            try {
                BufferedImage img = ImageIO.read(DIR.resolve(id + ".jpg").toFile());
                if (img == null) throw new java.io.IOException("not a picture");
                if (width > 0 && img.getWidth() > width) {
                    int hh = Math.round(img.getHeight() * (float) width / img.getWidth());
                    BufferedImage small = new BufferedImage(width, hh, BufferedImage.TYPE_INT_RGB);
                    var g = small.createGraphics();
                    g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                    g.drawImage(img, 0, 0, width, hh, null);
                    g.dispose();
                    img = small;
                }
                int w = img.getWidth(), h = img.getHeight();
                int[] px = img.getRGB(0, 0, w, h, null, 0, w);
                for (int i = 0; i < px.length; i++) px[i] |= 0xFF000000;
                Minecraft.getInstance().execute(() -> cache.put(id, new Tex(LyricsTextures.texture(w, h, px), w, h)));
            } catch (Exception e) {
                SlimeClient.LOG.debug("Menu scene {} not there: {}", id, e.toString());
                cache.put(id, MISSING);
            }
        });
        return LOADING;
    }
}
