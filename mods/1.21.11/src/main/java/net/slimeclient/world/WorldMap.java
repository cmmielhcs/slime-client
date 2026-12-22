package net.slimeclient.world;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import net.slimeclient.SlimeClient;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * 2.30.1 world map: remembers every chunk you have seen (colour + height per block column, per world and dimension,
 * a separate cave layer for when you are underground) and paints it in software as a top-down map with a slight 3D tilt
 * – block sides you can see, height shading – and soft white clouds over everything you have not explored yet. Used by
 * the Minimap's "3D" style and the big map (M). Saved gzipped in config/slimeclient-maps.
 */
public final class WorldMap {
    private WorldMap() {}

    static final class Chunk {
        /** ARGB of the map colour; the alpha byte holds 0x10 + water depth. 0 = nothing there (void, solid rock). */
        final int[] col = new int[256];
        final short[] h = new short[256];
    }

    static final class Layer {
        final Path file;
        final ConcurrentHashMap<Long, Chunk> chunks = new ConcurrentHashMap<>();
        volatile boolean dirty;

        Layer(Path file) {
            this.file = file;
        }
    }

    private static final Path DIR = net.slimeclient.platform.Platform.configDir().resolve("slimeclient-maps");
    private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Slime map");
        t.setDaemon(true);
        return t;
    });
    private static final Map<String, Layer> LAYERS = new HashMap<>();
    private static final BlockPos.MutableBlockPos AT = new BlockPos.MutableBlockPos();
    private static final int[][] SPIRAL = spiral(12);
    private static int surfIdx, caveIdx;
    private static long lastSave = System.currentTimeMillis();

    private static long key(int cx, int cz) {
        return ((long) cx << 32) ^ (cz & 0xFFFFFFFFL);
    }

    private static int[][] spiral(int r) {
        List<int[]> l = new ArrayList<>();
        for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) if (x * x + z * z <= r * r + r) l.add(new int[]{x, z});
        l.sort((a, b) -> Integer.compare(a[0] * a[0] + a[1] * a[1], b[0] * b[0] + b[1] * b[1]));
        return l.toArray(new int[0][]);
    }

    private static String safe(String s) {
        return s.replaceAll("[^A-Za-z0-9._-]", "_");
    }

    /** The layer for where you are now (null in the menus). */
    static Layer layer(boolean cave) {
        String w = Waypoints.worldKey();
        if (w == null) return null;
        String dim = Waypoints.dimension();
        String k = w + "|" + dim + "|" + (cave ? "cave" : "surface");
        Layer l = LAYERS.get(k);
        if (l == null) {
            l = new Layer(DIR.resolve(safe(w)).resolve(safe(dim) + (cave ? "-cave" : "") + ".map.gz"));
            LAYERS.put(k, l);
            load(l);
        }
        return l;
    }

    private static void load(Layer l) {
        IO.execute(() -> {
            if (!Files.exists(l.file)) return;
            try (DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(Files.newInputStream(l.file))))) {
                if (in.readInt() != 1) return;
                int n = in.readInt();
                for (int i = 0; i < n; i++) {
                    long k = in.readLong();
                    Chunk c = new Chunk();
                    for (int j = 0; j < 256; j++) c.col[j] = in.readInt();
                    for (int j = 0; j < 256; j++) c.h[j] = in.readShort();
                    l.chunks.putIfAbsent(k, c); // anything scanned since joining is newer
                }
            } catch (Exception e) {
                SlimeClient.LOG.warn("Could not read the world map " + l.file, e);
            }
        });
    }

    private static void save(Layer l) {
        if (!l.dirty) return;
        l.dirty = false;
        IO.execute(() -> {
            try {
                Files.createDirectories(l.file.getParent());
                Path tmp = l.file.resolveSibling(l.file.getFileName() + ".tmp");
                try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new GZIPOutputStream(Files.newOutputStream(tmp))))) {
                    List<Map.Entry<Long, Chunk>> all = new ArrayList<>(l.chunks.entrySet());
                    out.writeInt(1);
                    out.writeInt(all.size());
                    for (Map.Entry<Long, Chunk> e : all) {
                        out.writeLong(e.getKey());
                        for (int v : e.getValue().col) out.writeInt(v);
                        for (short v : e.getValue().h) out.writeShort(v);
                    }
                }
                Files.move(tmp, l.file, StandardCopyOption.REPLACE_EXISTING);
            } catch (Exception e) {
                SlimeClient.LOG.warn("Could not save the world map", e);
            }
        });
    }

    public static void saveAll() {
        for (Layer l : LAYERS.values()) save(l);
    }

    /** Leaving a world: write everything and forget it (memory). */
    public static void disconnect() {
        saveAll();
        LAYERS.clear();
    }

    // ------------------------------------------------------------------ scanning
    /** Underground in a world with a sky: no sky above your head and well below the surface. */
    public static boolean underground(Minecraft mc) {
        if (mc.level == null || mc.player == null || mc.level.dimensionType().hasCeiling()) return false;
        BlockPos head = BlockPos.containing(mc.player.getX(), mc.player.getEyeY(), mc.player.getZ());
        if (mc.level.canSeeSky(head)) return false;
        int top = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, head.getX(), head.getZ());
        return top - mc.player.getBlockY() > 8;
    }

    private static final java.util.HashMap<Long, Long> SCANNED = new java.util.HashMap<>();

    public static void tick(Minecraft mc) {
        if (mc.level == null || mc.player == null || net.slimeclient.hideout.Hideout.inside()) return;
        try {
            int pcx = mc.player.getBlockX() >> 4, pcz = mc.player.getBlockZ() >> 4;
            Layer surf = layer(false);
            if (surf == null) return;
            // 2.38: chunks scanned in the last 15 s are skipped (the ones right around you always count): the map
            // used to rescan 6 chunks every tick forever, even standing still
            long now = System.currentTimeMillis();
            for (int i = 0, tries = 0; i < 4 && tries < 48; tries++) {
                int[] o = SPIRAL[surfIdx++ % SPIRAL.length];
                long key = ((long) (pcx + o[0]) << 32) ^ ((pcz + o[1]) & 0xFFFFFFFFL);
                Long at = SCANNED.get(key);
                if (at != null && now - at < 15_000 && Math.abs(o[0]) + Math.abs(o[1]) > 1) continue;
                SCANNED.put(key, now);
                scan(mc, surf, pcx + o[0], pcz + o[1], false);
                i++;
            }
            if (SCANNED.size() > 20_000) SCANNED.clear();
            if (underground(mc)) {
                Layer cave = layer(true);
                for (int i = 0; i < 3; i++) {
                    int[] o = SPIRAL[caveIdx++ % 81]; // the nearest ~5 chunks around you
                    scan(mc, cave, pcx + o[0], pcz + o[1], true);
                }
            }
            if (System.currentTimeMillis() - lastSave > 60_000) {
                lastSave = System.currentTimeMillis();
                saveAll();
            }
        } catch (Throwable t) {
            // a world being torn down – try again next tick
        }
    }

    /** Opening the big map: the chunks right around you at once, so it is never empty. */
    public static void scanNow(Minecraft mc, boolean cave) {
        if (mc.level == null || mc.player == null) return;
        Layer l = layer(cave);
        if (l == null) return;
        int pcx = mc.player.getBlockX() >> 4, pcz = mc.player.getBlockZ() >> 4;
        for (int i = 0; i < (cave ? 49 : 121) && i < SPIRAL.length; i++) scan(mc, l, pcx + SPIRAL[i][0], pcz + SPIRAL[i][1], cave);
    }

    private static void scan(Minecraft mc, Layer l, int cx, int cz, boolean cave) {
        if (!mc.level.hasChunk(cx, cz)) return;
        boolean ceiling = mc.level.dimensionType().hasCeiling();
        int py = mc.player.getBlockY();
        Chunk c = new Chunk();
        boolean any = false;
        for (int lz = 0; lz < 16; lz++) {
            for (int lx = 0; lx < 16; lx++) {
                int x = (cx << 4) + lx, z = (cz << 4) + lz, i = lz * 16 + lx;
                int y = cave || ceiling ? floor(mc, x, z, py + 2, cave ? 24 : 64) : surface(mc, x, z);
                if (y <= Integer.MIN_VALUE + 1) continue; // solid rock: known, nothing to draw
                c.h[i] = (short) y;
                MapColor mcol = mapColor(mc, x, y, z);
                if (mcol == MapColor.NONE) continue;
                int depth = 0;
                if (mcol == MapColor.WATER) while (depth < 12 && mapColor(mc, x, y - depth - 1, z) == MapColor.WATER) depth++;
                int rgb = mcol == MapColor.WATER ? mix(0xFF56B0F2, 0xFF2459B8, Math.min(depth, 9) / 9f) : mcol.calculateARGBColor(MapColor.Brightness.NORMAL);
                c.col[i] = (rgb & 0xFFFFFF) | (0x10 + depth) << 24;
                any = true;
            }
        }
        if (!any && !cave && !ceiling && !Waypoints.dimension().equals("minecraft:the_end")) return; // a chunk not filled in yet
        l.chunks.put(key(cx, cz), c);
        l.dirty = true;
    }

    private static MapColor mapColor(Minecraft mc, int x, int y, int z) {
        AT.set(x, y, z);
        return mc.level.getBlockState(AT).getMapColor(mc.level, AT);
    }

    private static int surface(Minecraft mc, int x, int z) {
        int y = mc.level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
        for (int k = 0; k < 6 && y > mc.level.getMinY(); k++, y--) {
            if (mapColor(mc, x, y, z) != MapColor.NONE) break;
        }
        return y;
    }

    /** The first floor below {@code top} (air above a block), at most {@code depth} blocks down; MIN_VALUE when solid. */
    private static int floor(Minecraft mc, int x, int z, int top, int depth) {
        int y = Math.min(mc.level.getMaxY(), top), stop = Math.max(mc.level.getMinY(), top - depth);
        boolean air = false;
        for (; y > stop; y--) {
            AT.set(x, y, z);
            boolean empty = mc.level.getBlockState(AT).isAir();
            if (empty) air = true;
            else if (air) return y;
        }
        return Integer.MIN_VALUE + 1; // solid rock (or nothing) – known but empty
    }

    /** Height of the map at x/z, or MIN_VALUE when unknown. */
    public static int heightAt(int x, int z, boolean cave) {
        Layer l = layer(cave);
        if (l == null) return Integer.MIN_VALUE;
        Chunk c = l.chunks.get(key(x >> 4, z >> 4));
        if (c == null) return Integer.MIN_VALUE;
        int i = (z & 15) * 16 + (x & 15);
        return c.col[i] == 0 ? Integer.MIN_VALUE : c.h[i];
    }

    /** The height the map is measured from: the ground under you (so flying does not shift it), your feet in caves. */
    public static int ref(Minecraft mc, boolean cave) {
        int py = mc.player.getBlockY();
        if (cave || mc.level.dimensionType().hasCeiling()) return py;
        int h = heightAt(mc.player.getBlockX(), mc.player.getBlockZ(), false);
        return h == Integer.MIN_VALUE ? py : Math.min(py, h + 1);
    }

    public static int chunksKnown(boolean cave) {
        Layer l = layer(cave);
        return l == null ? 0 : l.chunks.size();
    }

    // ------------------------------------------------------------------ painting
    public static final float TILT = 0.55f;
    private static final int MAX_D = 40, VOID = 0xFF0B0E0D, ROCK = 0xFF161B19, UNKNOWN = 0xFF0B0E0E;

    /** How far up a thing at height y is drawn (texture pixels), for markers on top of the map. */
    public static float lift(int y, int ref, float s) {
        return Math.max(-MAX_D, Math.min(MAX_D, y - ref)) * s * TILT;
    }

    /**
     * Paints the map into {@code px} (tw × th ARGB), centred on camX/camZ, {@code s} texture pixels per block, heights
     * measured from {@code ref}. Clouds over unexplored chunks unless it is the cave layer.
     */
    public static void render(int[] px, int tw, int th, double camX, double camZ, float s, int ref, boolean cave) {
        java.util.Arrays.fill(px, 0, tw * th, cave ? ROCK : UNKNOWN);
        Layer l = layer(cave);
        if (l == null) return;
        float k = s * TILT;
        if (s >= 1) paintTilted(l, px, tw, th, camX, camZ, s, k, ref, cave);
        else paintFlat(l, px, tw, th, camX, camZ, s, ref, cave);
        if (!cave) clouds(l, px, tw, th, camX, camZ, s);
    }

    private static void paintTilted(Layer l, int[] px, int tw, int th, double camX, double camZ, float s, float k, int ref, boolean cave) {
        int extra = (int) Math.ceil(MAX_D * k / s) + 1;
        int x0 = (int) Math.floor(camX - tw / 2f / s) - 1, gw = (int) Math.ceil(tw / s) + 3;
        int z0 = (int) Math.floor(camZ - th / 2f / s) - 1 - extra, gh = (int) Math.ceil(th / s) + 3 + 2 * extra;
        int[] H = new int[gw * gh], C = new int[gw * gh];
        fill(l, H, C, x0, z0, gw, gh);
        for (int gz = 0; gz < gh; gz++) {
            int wz = z0 + gz;
            float rowY = (float) ((wz - camZ) * s + th / 2f);
            for (int gx = 0; gx < gw; gx++) {
                int i = gz * gw + gx, h = H[i], col = C[i];
                if (h == Integer.MIN_VALUE) continue;
                if (col == 0 || cave && Math.abs(h - ref) > 28) {
                    if (!cave) rect(px, tw, th, Math.round((float) ((x0 + gx - camX) * s + tw / 2f)), Math.round(rowY - Math.max(-MAX_D, Math.min(MAX_D, h - ref)) * k), Math.round((float) ((x0 + gx + 1 - camX) * s + tw / 2f)), Math.round(rowY - Math.max(-MAX_D, Math.min(MAX_D, h - ref)) * k + s), VOID);
                    continue;
                }
                int d = Math.max(-MAX_D, Math.min(MAX_D, h - ref));
                float top = rowY - d * k, left = (float) ((x0 + gx - camX) * s + tw / 2f);
                int north = gz > 0 ? H[i - gw] : h, west = gx > 0 ? H[i - 1] : h;
                float f = 1 + Math.max(-30, Math.min(30, d)) * 0.005f;
                if (north != Integer.MIN_VALUE && C[i - (gz > 0 ? gw : 0)] != 0) f *= h > north ? 1.1f : h < north ? 0.84f : 1;
                if (west != Integer.MIN_VALUE && h > west) f *= 1.04f;
                int depth = (col >>> 24) - 0x10;
                if (depth > 0) f *= 1 - Math.min(depth, 10) * 0.012f;
                if (cave) f *= 1 - Math.min(1, Math.abs(h - ref) / 28f) * 0.45f;
                int tc = shade(col, f);
                int ax = Math.round(left), bx = Math.round(left + s), ay = Math.round(top), by = Math.round(top + s);
                rect(px, tw, th, ax, ay, bx, by, tc);
                if (s >= 5) {
                    // a faint block grid when zoomed in
                    int g = shade(tc, 0.9f);
                    rect(px, tw, th, ax, ay, bx, ay + 1, g);
                    rect(px, tw, th, ax, ay, ax + 1, by, g);
                }
                // the south side of the block, when the one in front is lower
                int south = gz + 1 < gh ? H[i + gw] : h;
                if (south == Integer.MIN_VALUE || gz + 1 < gh && C[i + gw] == 0) south = h - 3;
                int ds = Math.max(-MAX_D, Math.min(MAX_D, south - ref));
                int face = Math.round((d - ds) * k);
                // (one pixel more than needed, so rounding never leaves a gap; the next row paints over it)
                rect(px, tw, th, ax, by, bx, by + Math.max(0, face) + 1, shade(col, face > 0 ? f * 0.66f : f));
                if (face > 0) {
                    int sc = shade(col, f * 0.66f);
                    if (face > 2) rect(px, tw, th, ax, by + face - 1, bx, by + face, shade(col, f * 0.5f));
                }
            }
        }
    }

    private static void paintFlat(Layer l, int[] px, int tw, int th, double camX, double camZ, float s, int ref, boolean cave) {
        int x0 = (int) Math.floor(camX - tw / 2f / s) - 1, gw = (int) Math.ceil(tw / s) + 3;
        int z0 = (int) Math.floor(camZ - th / 2f / s) - 1, gh = (int) Math.ceil(th / s) + 3;
        int[] H = new int[gw * gh], C = new int[gw * gh];
        fill(l, H, C, x0, z0, gw, gh);
        for (int y = 0; y < th; y++) {
            int gz = (int) Math.floor(camZ + (y - th / 2f) / s) - z0;
            if (gz < 1 || gz >= gh) continue;
            for (int x = 0; x < tw; x++) {
                int gx = (int) Math.floor(camX + (x - tw / 2f) / s) - x0;
                if (gx < 0 || gx >= gw) continue;
                int i = gz * gw + gx, h = H[i], col = C[i];
                if (h == Integer.MIN_VALUE) continue;
                if (col == 0 || cave && Math.abs(h - ref) > 28) {
                    if (!cave) px[y * tw + x] = VOID;
                    continue;
                }
                int north = H[i - gw];
                float f = 1 + Math.max(-30, Math.min(30, h - ref)) * 0.005f;
                if (north != Integer.MIN_VALUE) f *= h > north ? 1.1f : h < north ? 0.84f : 1;
                int depth = (col >>> 24) - 0x10;
                if (depth > 0) f *= 1 - Math.min(depth, 10) * 0.012f;
                px[y * tw + x] = shade(col, f);
            }
        }
    }

    private static void fill(Layer l, int[] H, int[] C, int x0, int z0, int gw, int gh) {
        java.util.Arrays.fill(H, Integer.MIN_VALUE);
        int cx0 = x0 >> 4, cx1 = (x0 + gw - 1) >> 4, cz0 = z0 >> 4, cz1 = (z0 + gh - 1) >> 4;
        for (int cz = cz0; cz <= cz1; cz++) {
            for (int cx = cx0; cx <= cx1; cx++) {
                Chunk c = l.chunks.get(key(cx, cz));
                if (c == null) continue;
                for (int lz = 0; lz < 16; lz++) {
                    int gz = (cz << 4) + lz - z0;
                    if (gz < 0 || gz >= gh) continue;
                    for (int lx = 0; lx < 16; lx++) {
                        int gx = (cx << 4) + lx - x0;
                        if (gx < 0 || gx >= gw) continue;
                        int j = lz * 16 + lx;
                        H[gz * gw + gx] = c.h[j];
                        C[gz * gw + gx] = c.col[j];
                    }
                }
            }
        }
    }

    private static void rect(int[] px, int tw, int th, int x0, int y0, int x1, int y1, int c) {
        if (x0 < 0) x0 = 0;
        if (y0 < 0) y0 = 0;
        if (x1 > tw) x1 = tw;
        if (y1 > th) y1 = th;
        for (int y = y0; y < y1; y++) {
            int o = y * tw;
            for (int x = x0; x < x1; x++) px[o + x] = c;
        }
    }

    static int shade(int rgb, float f) {
        int r = (int) Math.min(255, ((rgb >> 16) & 255) * f), g = (int) Math.min(255, ((rgb >> 8) & 255) * f), b = (int) Math.min(255, (rgb & 255) * f);
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    private static int mix(int a, int b, float t) {
        int r = (int) (((a >> 16) & 255) + (((b >> 16) & 255) - ((a >> 16) & 255)) * t);
        int g = (int) (((a >> 8) & 255) + (((b >> 8) & 255) - ((a >> 8) & 255)) * t);
        int bl = (int) ((a & 255) + ((b & 255) - (a & 255)) * t);
        return 0xFF000000 | r << 16 | g << 8 | bl;
    }

    // ------------------------------------------------------------------ clouds
    private static final int N = 256;
    private static final float[] NOISE = noise();

    /** A tileable cloudy noise (a few octaves of smooth value noise), 0..1. */
    private static float[] noise() {
        float[] out = new float[N * N];
        Random r = new Random(0x511EL);
        float amp = 1, total = 0;
        for (int cells = 8; cells <= 64; cells *= 2) {
            float[] g = new float[cells * cells];
            for (int i = 0; i < g.length; i++) g[i] = r.nextFloat();
            int step = N / cells;
            for (int y = 0; y < N; y++) {
                for (int x = 0; x < N; x++) {
                    int gx = x / step, gy = y / step;
                    float fx = smooth((x % step) / (float) step), fy = smooth((y % step) / (float) step);
                    float a = g[gy * cells + gx], b = g[gy * cells + (gx + 1) % cells];
                    float c = g[((gy + 1) % cells) * cells + gx], d = g[((gy + 1) % cells) * cells + (gx + 1) % cells];
                    out[y * N + x] += (a + (b - a) * fx + (c - a) * fy + (a - b - c + d) * fx * fy) * amp;
                }
            }
            total += amp;
            amp *= 0.5f;
        }
        for (int i = 0; i < out.length; i++) out[i] /= total;
        return out;
    }

    private static float smooth(float t) {
        return t * t * (3 - 2 * t);
    }

    private static float smoothstep(float a, float b, float x) {
        float t = Math.max(0, Math.min(1, (x - a) / (b - a)));
        return t * t * (3 - 2 * t);
    }

    private static float noise(float x, float y) {
        int ix = (int) Math.floor(x), iy = (int) Math.floor(y);
        float fx = smooth(x - ix), fy = smooth(y - iy);
        int x0 = ix & (N - 1), y0 = iy & (N - 1), x1 = (x0 + 1) & (N - 1), y1 = (y0 + 1) & (N - 1);
        float a = NOISE[y0 * N + x0], b = NOISE[y0 * N + x1], c = NOISE[y1 * N + x0], d = NOISE[y1 * N + x1];
        return a + (b - a) * fx + (c - a) * fy + (a - b - c + d) * fx * fy;
    }

    private static void clouds(Layer l, int[] px, int tw, int th, double camX, double camZ, float s) {
        // a signed distance (in chunks) to the border between explored and unexplored, on a grid of chunk centres:
        // positive inside explored land, negative in the unknown. Blended in between, it gives a smooth border line that
        // the billowy noise then pushes a few blocks into the explored land.
        double wx0 = camX - tw / 2f / s, wz0 = camZ - th / 2f / s;
        int cx0 = (int) Math.floor(wx0 / 16) - 3, cz0 = (int) Math.floor(wz0 / 16) - 3;
        int cw = (int) Math.ceil(tw / s / 16) + 7, ch = (int) Math.ceil(th / s / 16) + 7;
        boolean[] known = new boolean[cw * ch];
        boolean anyFog = false;
        for (int z = 0; z < ch; z++) for (int x = 0; x < cw; x++) {
            known[z * cw + x] = l.chunks.containsKey(key(cx0 + x, cz0 + z));
            anyFog |= !known[z * cw + x];
        }
        if (!anyFog) return;
        // two-pass chamfer distance (round, not square), once from the unknown chunks and once from the known ones
        float[] sdf = new float[cw * ch];
        float[] dk = chamfer(known, cw, ch, false), du = chamfer(known, cw, ch, true);
        for (int i = 0; i < known.length; i++) sdf[i] = known[i] ? Math.min(8, dk[i]) - 0.5f : -(Math.min(8, du[i]) - 0.5f);        float shOff = 6f / s, lo = Math.max(2.4f, 2.5f / s); // the clouds' shadow falls a little down-right; light comes from the top-left
        float edge = Math.max(0.6f, 1.4f / s); // blocks of soft edge: a pixel or two at any zoom
        for (int y = 0; y < th; y++) {
            float wz = (float) (wz0 + y / s);
            for (int x = 0; x < tw; x++) {
                float wx = (float) (wx0 + x / s);
                float in = sdfAt(sdf, cw, ch, cx0, cz0, wx, wz) * 16; // blocks inside explored land
                float inS = sdfAt(sdf, cw, ch, cx0, cz0, wx - shOff, wz - shOff) * 16;
                if (in > 36 && inS > 36) continue;
                int o = y * tw + x, base = px[o];
                boolean unknown = base == UNKNOWN;
                float nz = billow(wx, wz);
                // how deep in the cloud (blocks): the cloud reaches ~8 blocks over the border, give or take the billows
                float d = -in + 9 + (nz - 0.5f) * 70;
                if (unknown) d = Math.max(d, 6);
                float a = smoothstep(-edge, edge, d);
                if (a < 1) {
                    float ds = -inS + 9 + (billow(wx - shOff, wz - shOff) - 0.5f) * 70;
                    if (ds > -4) base = shade(base, 1 - 0.3f * smoothstep(-4, 2, ds));
                }
                if (a <= 0.001f) {
                    px[o] = base;
                    continue;
                }
                // puffy light: the small billows lit from the top-left, a blue-grey rim just inside the edge
                float bump = nz - billow(wx - lo, wz - lo);
                float light = 0.9f + bump * 6f - (1 - smoothstep(0, 9, d)) * 0.3f;
                light = Math.max(0, Math.min(1, light));
                int cloud = mix(0xFF93A7C2, 0xFFFFFFFF, light);
                px[o] = mix(base, cloud, a);
            }
        }
    }

    /** Distance (in chunks) of every cell to the nearest cell whose known flag is {@code from}. */
    private static float[] chamfer(boolean[] known, int cw, int ch, boolean from) {
        float[] d = new float[cw * ch];
        final float D = 1.4142f, INF = 99;
        for (int i = 0; i < d.length; i++) d[i] = known[i] == from ? 0 : INF;
        for (int z = 0; z < ch; z++) for (int x = 0; x < cw; x++) {
            int i = z * cw + x;
            float v = d[i];
            if (x > 0) v = Math.min(v, d[i - 1] + 1);
            if (z > 0) {
                v = Math.min(v, d[i - cw] + 1);
                if (x > 0) v = Math.min(v, d[i - cw - 1] + D);
                if (x + 1 < cw) v = Math.min(v, d[i - cw + 1] + D);
            }
            d[i] = v;
        }
        for (int z = ch - 1; z >= 0; z--) for (int x = cw - 1; x >= 0; x--) {
            int i = z * cw + x;
            float v = d[i];
            if (x + 1 < cw) v = Math.min(v, d[i + 1] + 1);
            if (z + 1 < ch) {
                v = Math.min(v, d[i + cw] + 1);
                if (x + 1 < cw) v = Math.min(v, d[i + cw + 1] + D);
                if (x > 0) v = Math.min(v, d[i + cw - 1] + D);
            }
            d[i] = v;
        }
        return d;
    }
    private static float sdfAt(float[] sdf, int cw, int ch, int cx0, int cz0, float wx, float wz) {
        float u = wx / 16f - 0.5f - cx0, v = wz / 16f - 0.5f - cz0;
        int i = (int) Math.floor(u), j = (int) Math.floor(v);
        if (i < 0 || j < 0 || i + 1 >= cw || j + 1 >= ch) return -8;
        float fu = u - i, fv = v - j;
        float a = sdf[j * cw + i], b = sdf[j * cw + i + 1], c = sdf[(j + 1) * cw + i], d = sdf[(j + 1) * cw + i + 1];
        return a + (b - a) * fu + (c - a) * fv + (a - b - c + d) * fu * fv;
    }

    /** Billowy noise in three sizes, 0..1 (the cloud shapes). */
    private static float billow(float wx, float wz) {
        return noise(wx * 0.045f, wz * 0.045f) * 0.5f + noise(wx * 0.11f + 33, wz * 0.11f + 7) * 0.32f + noise(wx * 0.26f + 71, wz * 0.26f + 19) * 0.18f;
    }

}
