package net.slimeclient.bench;

import net.minecraft.client.Minecraft;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.slimeclient.SlimeClient;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Locale;

/**
 * The launcher's FPS test (2.25), on when the launcher starts the game with -Dslimeclient.benchmark=&lt;result file&gt;.
 * Makes a creative world with a fixed seed, waits for its chunks, then flies the camera the same circle for 30 seconds
 * (by time, not frames, so every run sees the same thing) and writes the frame times to the result file, then quits.
 * The world is deleted again when the game closes. Identical in every mod project apart from the version calls.
 */
public final class Benchmark {
    private Benchmark() {}

    public static final String FILE = System.getProperty("slimeclient.benchmark");
    public static final boolean ON = FILE != null && !FILE.isBlank();

    private static final String WORLD = "SlimeFpsTest";
    private static final long SEED = 7_355_608L;
    private static final double RADIUS = 48, HEIGHT = 28, LAP_SECONDS = 30, MEASURE_SECONDS = 30;
    private static final int WARMUP_TICKS = 20 * 15;

    private enum Phase { TITLE, LOADING, WARMUP, MEASURE, DONE }

    private static Phase phase = Phase.TITLE;
    private static int ticks;
    private static boolean pauseBefore;
    private static int limitBefore;
    private static net.minecraft.client.CameraType cameraBefore;
    private static double cx, cy, cz;

    /** The camera while the test runs (read by CameraMixin). */
    public static boolean flying;
    public static double x, y, z;
    public static float yaw, pitch;

    private static long startNanos, lastNanos;
    private static float[] frameMs = new float[1 << 14];
    private static int frames;

    public static void register() {
        if (!ON) return;
        SlimeClient.LOG.info("FPS test: on, result goes to {}", FILE);
        net.slimeclient.platform.Hooks.END_TICK.add(Benchmark::tick);
        // the test world is only for the test: remove it once the game (and its world) is closed
        Runtime.getRuntime().addShutdownHook(new Thread(() -> deleteWorld(Minecraft.getInstance())));
    }

    private static void tick(Minecraft mc) {
        switch (phase) {
            case TITLE -> {
                pauseBefore = mc.options.pauseOnLostFocus;
                mc.options.pauseOnLostFocus = false; // the test must not stop at the pause menu when you click away
                if (mc.gui.screen() instanceof net.minecraft.client.gui.screens.AccessibilityOnboardingScreen) {
                    mc.options.onboardAccessibility = false;
                    mc.gui.setScreen(new net.minecraft.client.gui.screens.TitleScreen());
                }
                if (mc.gui.overlay() != null || mc.level != null || mc.gui.screen() == null) { ticks = 0; return; }
                if (++ticks < 30) return;
                deleteWorld(mc);
                LevelSettings info = new LevelSettings("Slime FPS Test", GameType.CREATIVE, new LevelSettings.DifficultySettings(Difficulty.PEACEFUL, false, false), true, WorldDataConfiguration.DEFAULT);
                mc.createWorldOpenFlows().createFreshLevel(WORLD, info, new WorldOptions(SEED, true, false), WorldPresets::createNormalWorldDimensions, mc.gui.screen());
                phase = Phase.LOADING;
                ticks = 0;
            }
            case LOADING -> {
                if (mc.player == null || mc.level == null || mc.gui.screen() != null) return;
                setup(mc);
                phase = Phase.WARMUP;
                ticks = 0;
            }
            case WARMUP -> {
                keepClear(mc);
                if (++ticks < WARMUP_TICKS) return;
                frames = 0;
                ticks = 0;
                startNanos = lastNanos = 0;
                phase = Phase.MEASURE;
            }
            case MEASURE -> {
                keepClear(mc);
                // dev (-Pbenchtest): a picture of the route
                if (++ticks % 200 == 0 && Boolean.getBoolean("slimeclient.benchshot"))
                    net.minecraft.client.Screenshot.grab(mc.gameDirectory, "bench_" + ticks + ".png", mc.gameRenderer.mainRenderTarget(), 1, m -> {});
                if (startNanos != 0 && System.nanoTime() - startNanos >= MEASURE_SECONDS * 1e9) finish(mc);
            }
            case DONE -> {}
        }
    }

    /** Daytime, clear weather, nothing changing, then the camera starts its circle above the spawn. */
    private static void setup(Minecraft mc) {
        cx = mc.player.getX();
        cy = mc.player.getY() + HEIGHT;
        cz = mc.player.getZ();
        flying = true;
        // measure what the PC can do: no FPS limit while it runs (put back before the game closes)
        limitBefore = mc.options.framerateLimit().get();
        mc.options.framerateLimit().set(260);
        // no first-person hand hanging in the picture while the camera flies
        cameraBefore = mc.options.getCameraType();
        mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
        place(0);
        var server = mc.getSingleplayerServer();
        if (server == null) return;
        java.util.UUID id = mc.player.getUUID();
        server.execute(() -> {
            var p = server.getPlayerList().getPlayer(id);
            if (p == null) return;
            var src = p.createCommandSourceStack().withSuppressedOutput();
            for (String c : new String[]{"time set noon", "weather clear 1000000", "gamerule doDaylightCycle false", "gamerule doWeatherCycle false",
                    "gamerule minecraft:advance_time false", "gamerule minecraft:advance_weather false", "gamerule doMobSpawning false", "gamerule minecraft:spawn_mobs false"})
                server.getCommands().performPrefixedCommand(src, c);
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
        });
    }

    /** No menus, chat or toasts in the way while it measures. */
    private static void keepClear(Minecraft mc) {
        if (mc.player == null) return;
        mc.player.getAbilities().flying = true;
        mc.player.setDeltaMovement(0, 0, 0);
        if (mc.gui.screen() != null && !(mc.gui.screen() instanceof net.minecraft.client.gui.screens.ChatScreen)) mc.gui.setScreen(null);
    }

    /** Where the camera is after {@code seconds}: a circle, looking along it and a little down. */
    private static void place(double seconds) {
        double a = seconds / LAP_SECONDS * Math.PI * 2;
        x = cx + Math.cos(a) * RADIUS;
        z = cz + Math.sin(a) * RADIUS;
        y = cy + Math.sin(a * 2) * 4;
        // the direction of travel: the tangent of the circle
        double dx = -Math.sin(a), dz = Math.cos(a);
        yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        pitch = 18;
    }

    /** Every frame, from CameraMixin: moves the camera and times the frame. */
    /** 2.38 dev scene capture: the camera stays where x/y/z/yaw/pitch put it. */
    public static boolean manual;

    public static void frame() {
        if (!flying || manual) return;
        long now = System.nanoTime();
        if (phase == Phase.MEASURE) {
            if (startNanos == 0) startNanos = now;
            else {
                if (frames == frameMs.length) frameMs = Arrays.copyOf(frameMs, frames * 2);
                frameMs[frames++] = (now - lastNanos) / 1e6f;
            }
            lastNanos = now;
            place((now - startNanos) / 1e9);
        } else {
            place(0);
        }
    }

    private static void finish(Minecraft mc) {
        phase = Phase.DONE;
        flying = false;
        mc.options.pauseOnLostFocus = pauseBefore;
        if (limitBefore > 0) mc.options.framerateLimit().set(limitBefore);
        if (cameraBefore != null) mc.options.setCameraType(cameraBefore);
        if (frames < 10) { SlimeClient.LOG.warn("FPS test: only {} frames measured", frames); mc.stop(); return; }
        float[] ms = Arrays.copyOf(frameMs, frames);
        double total = 0;
        for (float f : ms) total += f;
        Arrays.sort(ms); // fastest first
        double seconds = total / 1000;
        double avg = frames / seconds;
        double low1 = lowFps(ms, 0.01), low01 = lowFps(ms, 0.001);
        double min = 1000 / ms[ms.length - 1], max = 1000 / Math.max(0.05f, ms[0]);
        String json = String.format(Locale.ROOT,
                "{\"avg\":%.1f,\"low1\":%.1f,\"low01\":%.1f,\"min\":%.1f,\"max\":%.1f,\"frames\":%d,\"seconds\":%.2f,\"renderDistance\":%d,\"maxFps\":%d}",
                avg, low1, low01, min, max, frames, seconds, mc.options.renderDistance().get(), limitBefore);
        try {
            Files.writeString(Path.of(FILE), json, StandardCharsets.UTF_8);
            SlimeClient.LOG.info("FPS test: {}", json);
        } catch (IOException e) {
            SlimeClient.LOG.error("FPS test: could not write the result", e);
        }
        mc.stop();
    }

    /** The FPS of the slowest {@code share} of the frames (the frame times are sorted fastest first). */
    private static double lowFps(float[] sorted, double share) {
        int n = Math.max(1, (int) Math.round(sorted.length * share));
        double sum = 0;
        for (int i = sorted.length - n; i < sorted.length; i++) sum += sorted[i];
        return 1000 / (sum / n);
    }

    private static void deleteWorld(Minecraft mc) {
        if (mc == null || mc.gameDirectory == null) return;
        Path dir = mc.gameDirectory.toPath().resolve("saves").resolve(WORLD);
        if (!Files.isDirectory(dir)) return;
        try (var walk = Files.walk(dir)) {
            walk.sorted(Comparator.reverseOrder()).forEach(p -> { try { Files.deleteIfExists(p); } catch (IOException ignored) {} });
        } catch (IOException ignored) {}
    }
}
