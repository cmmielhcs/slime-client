package net.slimeclient;

import net.minecraft.client.Minecraft;
import net.minecraft.commands.CommandSource;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.slimeclient.bench.Benchmark;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 2.38 dev tool (-Pscenetest): pictures of real Minecraft places for the "Slime Client" main menu backgrounds.
 * Makes a world, finds each place with /locate, flies the camera there and takes a picture in four directions
 * (run/screenshots/scene_&lt;id&gt;_&lt;n&gt;.png); the best one of each is picked by hand into launcher/assets/scenes.
 */
public final class DevSceneTest {
    private DevSceneTest() {}

    public static final boolean ON = Boolean.getBoolean("slimeclient.scenetest");

    /** {@code look}: "village" circles a structure and looks at it, "land" stands at eye height. time: day ticks. */
    private record Scene(String id, String locate, String look, int time) {}

    private static final Scene[] SCENES = {
            new Scene("plains", "biome minecraft:plains", "land", 1500),
            new Scene("village", "structure minecraft:village_plains", "village", 2500),
            new Scene("cherry", "biome minecraft:cherry_grove", "land", 3000),
            new Scene("taiga_village", "structure minecraft:village_taiga", "village", 1000),
            new Scene("desert_village", "structure minecraft:village_desert", "village", 11500),
            new Scene("savanna_village", "structure minecraft:village_savanna", "village", 12000),
            new Scene("snowy_village", "structure minecraft:village_snowy", "village", 3000),
            new Scene("meadow", "biome minecraft:meadow", "land", 12000),
            new Scene("birch", "biome minecraft:birch_forest", "land", 2000),
            new Scene("beach", "biome minecraft:beach", "land", 12300),
            new Scene("jungle", "biome minecraft:jungle", "land", 3500)};
    private static final java.util.Set<String> ONLY = new java.util.HashSet<>(java.util.Arrays.asList(System.getProperty("slimeclient.scenes", "").split(",")));
    private static float[] yaws;
    /** 2.38: pictures from standing height with real ground in front, so the menu skin stands on it (-Psceneground). */
    private static final boolean GROUND = Boolean.getBoolean("slimeclient.sceneground");

    private static final long SEED = Long.getLong("slimeclient.sceneseed", 1_234_567L);
    private static final Pattern AT = Pattern.compile("\\[(-?\\d+), ([^,\\]]+), (-?\\d+)\\]");

    private static int phase, ticks, scene, shot;
    private static volatile int[] found;
    private static double[] origin;

    public static void register() {
        if (!ON) return;
        net.slimeclient.platform.Hooks.END_TICK.add(DevSceneTest::tick);
    }

    private static void tick(Minecraft mc) {
        try {
            run(mc);
        } catch (Throwable t) {
            SlimeClient.LOG.error("Scene test", t);
        }
    }

    private static void run(Minecraft mc) {
        ticks++;
        switch (phase) {
            case 0 -> { // the title screen: make the world
                mc.options.pauseOnLostFocus = false;
                if (mc.gui.screen() instanceof net.minecraft.client.gui.screens.AccessibilityOnboardingScreen) {
                    mc.options.onboardAccessibility = false;
                    mc.gui.setScreen(new net.minecraft.client.gui.screens.TitleScreen());
                }
                if (mc.gui.overlay() != null || mc.level != null || mc.gui.screen() == null) { ticks = 0; return; }
                if (ticks < 30) return;
                LevelSettings info = new LevelSettings("Slime Scenes", GameType.SPECTATOR, new LevelSettings.DifficultySettings(Difficulty.PEACEFUL, false, false), true, WorldDataConfiguration.DEFAULT);
                mc.createWorldOpenFlows().createFreshLevel("SlimeScenes" + SEED, info, new WorldOptions(SEED, true, false), WorldPresets::createNormalWorldDimensions, mc.gui.screen());
                phase = 1;
            }
            case 1 -> { // in the world
                if (mc.player == null || mc.level == null || mc.gui.screen() != null) return;
                command(mc, "gamerule minecraft:advance_time false");
                command(mc, "gamerule minecraft:advance_weather false");
                command(mc, "gamerule minecraft:spawn_mobs false");
                command(mc, "weather clear 1000000");
                if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle();
                mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
                phase = 2;
                ticks = 0;
            }
            case 2 -> { // find the next place
                if (scene >= SCENES.length) { SlimeClient.LOG.info("Scene test: done"); mc.stop(); phase = 9; return; }
                Scene s = SCENES[scene];
                if (!ONLY.contains("") && !ONLY.contains(s.id())) { scene++; return; }
                origin = new double[]{mc.player.getX(), mc.player.getZ()};
                found = null;
                locate(mc, s.locate());
                phase = 3;
                ticks = 0;
            }
            case 3 -> { // wait for /locate
                int[] at = found;
                if (at == null) {
                    if (ticks > 600) { SlimeClient.LOG.warn("Scene test: {} not found", SCENES[scene].id()); scene++; phase = 2; }
                    return;
                }
                if (SCENES[scene].look().equals("land")) {
                    // /locate biome gives its nearest edge: go 40 blocks further in
                    double dx = at[0] - origin[0], dz = at[1] - origin[1], l = Math.max(1, Math.hypot(dx, dz));
                    found = at = new int[]{(int) (at[0] + dx / l * 40), (int) (at[1] + dz / l * 40)};
                }
                yaws = null;
                command(mc, "time set " + SCENES[scene].time());
                // the player waits under the ground (spectators fly through it) so the chunks around load
                command(mc, "tp @s " + at[0] + " 40 " + at[1]);
                phase = 4;
                ticks = 0;
            }
            case 4 -> { // chunks
                if (ticks < 260) return;
                int[] at = found;
                if (!mc.level.hasChunk(at[0] >> 4, at[1] >> 4)) { if (ticks < 900) return; }
                shot = 0;
                phase = 5;
                ticks = 0;
                aim(mc);
            }
            case 5 -> { // one picture per direction
                if (ticks == 60) {
                    String name = "scene_" + SCENES[scene].id() + "_" + shot + ".png";
                    net.minecraft.client.Screenshot.grab(mc.gameDirectory, name, mc.gameRenderer.mainRenderTarget(), 1, m -> {});
                    SlimeClient.LOG.info("Scene test: {}", name);
                }
                if (ticks < 75) return;
                ticks = 0;
                if (++shot < (SCENES[scene].look().equals("land") ? 3 : 4)) { aim(mc); return; }
                Benchmark.flying = false;
                scene++;
                phase = 2;
            }
            default -> {}
        }
    }

    /** Camera for shot {@code shot} of this scene. */
    private static void aim(Minecraft mc) {
        int[] at = found;
        Scene s = SCENES[scene];
        double ang = Math.toRadians(45 + shot * 90);
        Benchmark.manual = true;
        Benchmark.flying = true;
        if (GROUND) {
            aimGround(mc, s, at, ang);
        } else if (s.look().equals("village")) {
            double d = 34;
            double cx = at[0] + 0.5, cz = at[1] + 0.5;
            double x = cx + Math.sin(ang) * d, z = cz - Math.cos(ang) * d;
            int g = Math.max(ground(mc, (int) x, (int) z), ground(mc, at[0], at[1]));
            double y = g + 13;
            Benchmark.x = x;
            Benchmark.y = y;
            Benchmark.z = z;
            double dx = cx - x, dz = cz - z;
            Benchmark.yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
            Benchmark.pitch = (float) Math.toDegrees(Math.atan2(y - (ground(mc, at[0], at[1]) + 2), Math.hypot(dx, dz)));
        } else {
            double x = at[0] + 0.5, z = at[1] + 0.5, y = ground(mc, at[0], at[1]) + 7.5;
            if (yaws == null) yaws = openest(mc, x, y, z);
            Benchmark.x = x;
            Benchmark.y = y;
            Benchmark.z = z;
            Benchmark.yaw = yaws[shot];
            Benchmark.pitch = 11;
        }
        // keep the player below, out of the picture
        command(mc, "tp @s " + (int) Benchmark.x + " " + (int) (Benchmark.y - 30) + " " + (int) Benchmark.z);
    }

    /**
     * Standing height: the camera 2.2 blocks over the ground, the menu skin's spot about 5 blocks in front of it at the
     * bottom of the picture. Villages are looked at from 22 blocks away, land in its most open directions.
     */
    private static void aimGround(Minecraft mc, Scene s, int[] at, double ang) {
        double x, z, yaw, pitch;
        if (s.look().equals("village")) {
            double cx = at[0] + 0.5, cz = at[1] + 0.5, d = 22;
            x = cx + Math.sin(ang) * d;
            z = cz - Math.cos(ang) * d;
            double dx = cx - x, dz = cz - z;
            yaw = Math.toDegrees(Math.atan2(-dx, dz));
        } else {
            if (yaws == null) {
                // stand on dry land, facing where the ground 5 blocks ahead is dry too
                int[] dry = dry(mc, at[0], at[1]);
                at[0] = dry[0];
                at[1] = dry[1];
                yaws = openest(mc, at[0] + 0.5, ground(mc, at[0], at[1]) + 2.2, at[1] + 0.5);
                for (int k = 0; k < yaws.length; k++) {
                    for (int tries = 0; tries < 24 && wet(mc, at[0] + 0.5 - Math.sin(Math.toRadians(yaws[k])) * 5, at[1] + 0.5 + Math.cos(Math.toRadians(yaws[k])) * 5); tries++) yaws[k] += 15;
                }
            }
            x = at[0] + 0.5;
            z = at[1] + 0.5;
            yaw = yaws[shot];
        }
        // the ground where the skin will stand: 5 blocks ahead
        double fx = x - Math.sin(Math.toRadians(yaw)) * 5, fz = z + Math.cos(Math.toRadians(yaw)) * 5;
        int g = Math.max(ground(mc, (int) Math.floor(x), (int) Math.floor(z)), ground(mc, (int) Math.floor(fx), (int) Math.floor(fz)));
        double y = g + 2.2;
        pitch = 3;
        Benchmark.x = x;
        Benchmark.y = y;
        Benchmark.z = z;
        Benchmark.yaw = (float) yaw;
        Benchmark.pitch = (float) pitch;
        SlimeClient.LOG.info("Scene test: {} shot {} at {} {} {} yaw {}", s.id(), shot, (int) x, (int) y, (int) z, (int) yaw);
    }

    private static boolean wet(Minecraft mc, double x, double z) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        int h = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz);
        return !mc.level.getFluidState(new net.minecraft.core.BlockPos(bx, h - 1, bz)).isEmpty();
    }

    /** The nearest spot without water (spiralling out up to 48 blocks), or the spot itself. */
    private static int[] dry(Minecraft mc, int x, int z) {
        if (!wet(mc, x, z)) return new int[]{x, z};
        for (int r = 2; r <= 48; r += 2)
            for (int a = 0; a < 360; a += 15) {
                int nx = x + (int) Math.round(Math.cos(Math.toRadians(a)) * r), nz = z + (int) Math.round(Math.sin(Math.toRadians(a)) * r);
                if (!wet(mc, nx, nz) && !wet(mc, nx + 2, nz) && !wet(mc, nx, nz + 2)) return new int[]{nx, nz};
            }
        return new int[]{x, z};
    }

    /** The three most open directions (seeing far over the land, not into a hill), at least 70 degrees apart. */
    private static float[] openest(Minecraft mc, double x, double y, double z) {
        float[] score = new float[24];
        for (int i = 0; i < 24; i++) {
            double a = Math.toRadians(i * 15);
            double dx = -Math.sin(a), dz = Math.cos(a);
            float sc = 0;
            for (int d = 4; d <= 64; d += 3) {
                // the camera looks 11 degrees down: what sits above that line blocks the view
                double line = y - Math.tan(Math.toRadians(11)) * d * 0.35;
                int h = ground(mc, (int) Math.floor(x + dx * d), (int) Math.floor(z + dz * d));
                if (h > line) { sc -= (64 - d) * 0.6f; break; }
                sc += 1 + (h > y - 14 ? 0.4f : 0); // land in view, not only far below
            }
            score[i] = sc;
        }
        float[] out = new float[3];
        boolean[] used = new boolean[24];
        for (int k = 0; k < 3; k++) {
            int best = -1;
            for (int i = 0; i < 24; i++) {
                if (used[i]) continue;
                boolean near = false;
                for (int j = 0; j < k; j++) { float d = Math.abs(i * 15 - out[j]) % 360; if (Math.min(d, 360 - d) < 70) near = true; }
                if (near) continue;
                if (best < 0 || score[i] > score[best]) best = i;
            }
            if (best < 0) best = k * 8;
            used[best] = true;
            out[k] = best * 15;
        }
        return out;
    }

    private static int ground(Minecraft mc, int x, int z) {
        int h = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        return h <= mc.level.getMinY() + 1 ? 70 : h;
    }

    private static void command(Minecraft mc, String c) {
        var server = mc.getSingleplayerServer();
        if (server == null || mc.player == null) return;
        java.util.UUID id = mc.player.getUUID();
        server.execute(() -> {
            var p = server.getPlayerList().getPlayer(id);
            if (p != null) server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withSuppressedOutput(), c);
        });
    }

    /** Runs /locate and keeps the x/z it answers with. */
    private static void locate(Minecraft mc, String what) {
        var server = mc.getSingleplayerServer();
        if (server == null || mc.player == null) return;
        java.util.UUID id = mc.player.getUUID();
        CommandSource listen = new CommandSource() {
            @Override public void sendSystemMessage(Component m) {
                Matcher x = AT.matcher(m.getString());
                if (x.find()) found = new int[]{Integer.parseInt(x.group(1)), Integer.parseInt(x.group(3))};
                SlimeClient.LOG.info("Scene test: {}", m.getString());
            }
            @Override public boolean acceptsSuccess() { return true; }
            @Override public boolean acceptsFailure() { return true; }
            @Override public boolean shouldInformAdmins() { return false; }
        };
        server.execute(() -> {
            var p = server.getPlayerList().getPlayer(id);
            if (p != null) server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withSource(listen), "locate " + what);
        });
    }
}
