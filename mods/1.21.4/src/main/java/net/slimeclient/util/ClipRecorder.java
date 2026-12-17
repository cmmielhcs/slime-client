package net.slimeclient.util;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.slimeclient.SlimeClient;
import net.slimeclient.module.ModuleManager;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * The Clips module's recorder: while it is on, a small JPEG of the screen goes into a ring buffer of the last N seconds –
 * up to 100 times a second, taken per rendered frame (2.37: no longer once per game tick, which capped clips at 20 FPS).
 * The Save Clip key writes them out as frame0000.jpg … plus clip.json, and clip.wav when Simple Voice Chat was heard
 * ({@link ClipAudio}). Shrinking and encoding run on a few background threads; a frame is skipped when they are all busy.
 */
public final class ClipRecorder {
    private ClipRecorder() {}

    private record Frame(byte[] jpg, int w, int h, long t) {}

    /** Frames by the time they were taken (several encoders can finish out of order). */
    private static final TreeMap<Long, Frame> FRAMES = new TreeMap<>();
    private static long bytes;
    private static final int THREADS = Math.max(2, Math.min(4, Runtime.getRuntime().availableProcessors() / 3));
    private static final ExecutorService WORKER = Executors.newFixedThreadPool(THREADS, r -> {
        Thread t = new Thread(r, "Slime Clips");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY + 1);
        return t;
    });
    /** Writing a clip waits here, away from the encoders. */
    private static final ExecutorService WRITER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Slime Clips Writer");
        t.setDaemon(true);
        return t;
    });
    private static final AtomicInteger IN_FLIGHT = new AtomicInteger();
    private static long nextAt;
    /** for the log line when a clip is saved */
    private static int grabbed, busy;
    private static volatile boolean saving;

    public static Path dir() {
        String p = System.getProperty("slimeclient.clips", "");
        return p.isEmpty() ? net.slimeclient.platform.Platform.gameDir().resolve("clips") : Path.of(p);
    }

    public static void clear() {
        synchronized (FRAMES) {
            FRAMES.clear();
            bytes = 0;
        }
        ClipAudio.clear();
    }

    // 2.26.2: a clip recorded by hand from start to stop (the replay's "● Clip"), whether the Clips module is on or not
    private static volatile boolean manual;
    private static String manualWhere = "";
    private static final int MANUAL_MAX_SECONDS = 60;

    public static boolean recording() {
        return manual;
    }

    /** True while frames (and voice chat audio) are being kept. */
    public static boolean active() {
        var mod = ModuleManager.CLIPS;
        return manual || mod != null && mod.isEnabled();
    }

    /** Whether voice chat should go into clips. */
    public static boolean voice() {
        var mod = ModuleManager.CLIPS;
        return active() && (mod == null || mod.voice.on());
    }

    /** Starts a clip by hand: every frame from now until {@link #stopManual}, at most a minute. */
    public static void startManual(String where) {
        clear();
        manualWhere = where == null ? "" : where;
        manual = true;
    }

    /** Stops the clip started by hand and saves it like the Save Clip key does. */
    public static void stopManual(Minecraft mc) {
        if (!manual) return;
        manual = false;
        // the last frames may still be on their way
        WRITER.execute(() -> {
            waitIdle();
            mc.execute(() -> write(mc, manualWhere));
        });
    }

    private static double fps() {
        var mod = ModuleManager.CLIPS;
        double fps = mod == null ? 30 : mod.fps.get();
        return Math.max(5, Math.min(100, fps));
    }

    private static double seconds() {
        var mod = ModuleManager.CLIPS;
        return manual ? MANUAL_MAX_SECONDS : mod == null ? 20 : mod.seconds.get();
    }

    /** At most this much JPEG data is kept (a long High clip at 100 FPS would not fit otherwise). */
    private static long budget() {
        long max = Runtime.getRuntime().maxMemory();
        if (max <= 0 || max == Long.MAX_VALUE) max = 2L << 30;
        return Math.max(96L << 20, Math.min(768L << 20, max / 5));
    }

    /** Kept for the old tick hook: frames are now taken in {@link #frame}. */
    public static void tick(Minecraft mc) {}

    /** Every rendered frame (start of Minecraft.runTick, the last frame is complete): maybe grab one. */
    public static void frame(Minecraft mc) {
        var mod = ModuleManager.CLIPS;
        if (mod != null && (manual || mod.isEnabled()) && mod.gameSound.on()) GameAudio.want();
        else GameAudio.idle();
        if (mod == null || !(manual || mod.isEnabled()) || mc.level == null || !manual && mc.player == null) {
            nextAt = 0;
            return;
        }
        long now = System.nanoTime();
        long step = (long) (1_000_000_000L / fps());
        if (nextAt != 0 && now < nextAt - step / 8) return;
        // keep the rhythm (a frame a bit late is made up by the next one), but start over after a real hitch
        nextAt = nextAt == 0 || now - nextAt > 2 * step ? now + step : nextAt + step;
        if (IN_FLIGHT.get() >= THREADS + 1) { busy++; return; } // encoders busy: skip this one
        grabbed++;
        int width = switch (mod.quality.get()) {
            case "Low" -> 480;
            case "High" -> 1280;
            default -> 854;
        };
        float q = mod.quality.get().equals("High") ? 0.85f : 0.72f;
        double secs = seconds();
        IN_FLIGHT.incrementAndGet();
        try {
            McCompat.grabFrame(img -> {
                try {
                    WORKER.execute(() -> encode(img, width, q, secs, now));
                } catch (Throwable t) {
                    img.close();
                    IN_FLIGHT.decrementAndGet();
                }
            });
        } catch (Throwable t) {
            IN_FLIGHT.decrementAndGet();
        }
    }

    private static void encode(NativeImage img, int maxW, float quality, double secs, long at) {
        try {
            int sw = img.getWidth(), sh = img.getHeight();
            if (sw <= 0 || sh <= 0) return;
            int w = Math.min(maxW, sw), h = Math.max(1, Math.round(sh * (w / (float) sw)));
            w &= ~1;
            h &= ~1;
            BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
            int[] px = ((DataBufferInt) out.getRaster().getDataBuffer()).getData();
            int[] xs = new int[w];
            for (int x = 0; x < w; x++) xs[x] = Math.min(sw - 1, (int) ((x + 0.5f) * sw / w));
            for (int y = 0, i = 0; y < h; y++) {
                int sy = Math.min(sh - 1, (int) ((y + 0.5f) * sh / h));
                for (int x = 0; x < w; x++) px[i++] = img.getPixel(xs[x], sy) & 0xFFFFFF;
            }
            img.close();
            img = null;
            byte[] jpg = jpeg(out, quality);
            long window = (long) (secs * 1e9);
            long budget = budget();
            synchronized (FRAMES) {
                Long key = at;
                while (FRAMES.containsKey(key)) key++;
                FRAMES.put(key, new Frame(jpg, w, h, key));
                bytes += jpg.length;
                long last = FRAMES.lastKey();
                while (FRAMES.size() > 1 && (FRAMES.firstKey() < last - window || bytes > budget)) bytes -= FRAMES.pollFirstEntry().getValue().jpg().length;
            }
        } catch (Throwable t) {
            SlimeClient.LOG.debug("Clip frame failed", t);
        } finally {
            if (img != null) img.close();
            IN_FLIGHT.decrementAndGet();
        }
    }

    private static void waitIdle() {
        for (int i = 0; i < 100 && IN_FLIGHT.get() > 0; i++) {
            try {
                Thread.sleep(10);
            } catch (InterruptedException e) {
                return;
            }
        }
    }

    private static byte[] jpeg(BufferedImage img, float quality) throws java.io.IOException {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpg").next();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (MemoryCacheImageOutputStream out = new MemoryCacheImageOutputStream(bytes)) {
            writer.setOutput(out);
            ImageWriteParam p = writer.getDefaultWriteParam();
            p.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            p.setCompressionQuality(quality);
            writer.write(null, new IIOImage(img, null, null), p);
        } finally {
            writer.dispose();
        }
        return bytes.toByteArray();
    }

    /** The Save Clip key. */
    public static void save(Minecraft mc) {
        var mod = ModuleManager.CLIPS;
        if (mod == null || !mod.isEnabled()) {
            McCompat.toast(0, "§eClips is off", "Turn on the Clips module in the Slime menu first");
            return;
        }
        if (manual) return; // a clip by hand is running
        var server = mc.getCurrentServer();
        write(mc, mc.hasSingleplayerServer() ? "Singleplayer" : server == null ? "" : server.ip);
    }

    /** Writes the frames in the buffer as a clip (frame0000.jpg …, clip.json, maybe clip.wav) for the launcher's Clips page. */
    private static void write(Minecraft mc, String where) {
        if (saving) return;
        List<Frame> frames;
        synchronized (FRAMES) {
            frames = new ArrayList<>(FRAMES.values());
        }
        if (frames.size() < 5) {
            McCompat.toast(0, "§eNothing to save yet", "Clips keeps the last seconds – try again in a moment");
            return;
        }
        saving = true;
        WRITER.execute(() -> {
            try {
                String id = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
                Path d = dir().resolve(id);
                Files.createDirectories(d);
                for (int i = 0; i < frames.size(); i++) Files.write(d.resolve(String.format("frame%04d.jpg", i)), frames.get(i).jpg());
                long t0 = frames.get(0).t(), t1 = frames.get(frames.size() - 1).t();
                double span = Math.max(1e-3, (t1 - t0) / 1e9);
                double fps = (frames.size() - 1) / span;
                // the clip lasts one frame longer than first → last
                double secs = frames.size() / fps;
                JsonObject meta = new JsonObject();
                meta.addProperty("fps", Math.round(fps * 100) / 100.0);
                meta.addProperty("frames", frames.size());
                meta.addProperty("width", frames.get(0).w());
                meta.addProperty("height", frames.get(0).h());
                meta.addProperty("at", System.currentTimeMillis());
                meta.addProperty("server", where);
                if ("Replay".equals(where)) meta.addProperty("replay", true);
                byte[] wav = ClipAudio.wav(t0, t0 + (long) (secs * 1e9));
                if (wav != null) {
                    Files.write(d.resolve("clip.wav"), wav);
                    meta.addProperty("audio", "clip.wav");
                }
                Files.writeString(d.resolve("clip.json"), meta.toString(), StandardCharsets.UTF_8);
                SlimeClient.LOG.info("Clip saved: {} frames, {} FPS (game {} FPS, {} skipped while busy, {} encoders), sound={}", frames.size(), Math.round(fps), Minecraft.getInstance().getFps(), busy, THREADS, wav != null);
                grabbed = busy = 0;
                McCompat.toast(0, "§a● Clip saved", Math.round(secs) + " s · " + Math.round(fps) + " FPS" + (wav != null ? " · with sound" : "") + " · watch it in the launcher → Clips");
                Minecraft.getInstance().execute(() -> net.slimeclient.games.GameSound.play(net.slimeclient.games.GameSound.S.COIN));
            } catch (Exception e) {
                SlimeClient.LOG.warn("Could not save clip", e);
                McCompat.toast(0, "§cClip not saved", String.valueOf(e.getMessage()));
            } finally {
                saving = false;
            }
        });
    }
}
