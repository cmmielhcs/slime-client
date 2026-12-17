package net.slimeclient.cosmetic;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Death effects: what plays where a Slime Client player dies. Pure simulation, independent of Minecraft's
 * render API (identical in every mod project, and ported 1:1 to the launcher's deathfx.js for previews).
 * Effects live in world space at the death spot, so they keep playing after the body is gone and are seen
 * from the death screen too. Sprites come from one atlas (textures/cosmetic/death_fx.png, 8x4 cells
 * – see makeDeathAtlas in tools/gen-cosmetics.js).
 *
 * <p>Kinds: slime, soul, thunder, firework and the mythic dragon – the Ender Dragon's death (light rays
 * bursting out, explosions, the slow rise, the orbs at the end) at the size of a player.
 */
public final class DeathFx {
    private DeathFx() {}

    /** RAYS: untextured, additive (dragon rays, lightning). GLOW: atlas, additive. SOLID: atlas, translucent. */
    public static final int RAYS = 0, GLOW = 1, SOLID = 2;

    public static final class Quad {
        /** xyz of 4 corners, relative to the camera. A triangle repeats its last corner. */
        public final float[] pos = new float[12];
        public final float[] uv = new float[8];
        /** ARGB per corner. For the additive layers the colour is already multiplied by its alpha. */
        public final int[] color = new int[4];
        public int layer;
        /** Facing, for the lit (SOLID) layer; sprites face up. */
        public float nx, ny = 1, nz;
    }

    /** Plays a vanilla sound (each mod maps the names to its own SoundEvents). */
    public interface Sounds {
        void play(String sound, double x, double y, double z, float volume, float pitch);
    }

    public static Sounds sounds = (s, x, y, z, v, p) -> {};

    private static final float TAU = (float) (Math.PI * 2);
    // atlas cells
    static final int GLOW_C = 0, STAR = 1, BLOB = 2, SOUL = 3, FLAME = 4, SMOKE = 5, SPARK = 6, WHITE = 7, BOOM = 8, ORB = 9, ENDER = 10, DOT = 11;

    private static final class P {
        double x, y, z;
        float vx, vy, vz, age, life, size0, size1, grav, drag, rot, spin, fadeIn = 0.06f, bounce = -1, twinkle;
        int cell, rgb, layer;
    }

    private static final class Effect {
        String kind;
        double x, y, z;
        float age, life, emit, emit2;
        final List<P> ps = new ArrayList<>();
        Random rnd;
        long seed;
        int stage;
        float[] boltSeed = new float[2];
        final List<Chip> chips = new ArrayList<>();
        float shock = -1;
        /** Colour version ("kind|lo|hi"): every colour is mapped from dark (lo) to bright (hi), or null. */
        int[] tint;
    }

    /** A casino chip (Casino Chips): a small 3D disc, tumbling until it lands flat, value side up. */
    private static final class Chip {
        double x, y, z;
        float vx, vy, vz, rx, ry, rz, sx, sy, sz, age, life;
        int kind;
        boolean rest;
    }

    private static final List<Effect> ACTIVE = new ArrayList<>();
    private static long last;

    /** Starts an effect at a player's feet. */
    public static void start(String kind, double x, double y, double z) {
        if (kind == null) return;
        Effect e = new Effect();
        if (kind.indexOf('|') > 0) {
            String[] p = kind.split("\\|");
            kind = p[0];
            if (p.length >= 3) {
                try {
                    e.tint = new int[] {Integer.parseInt(p[1], 16), Integer.parseInt(p[2], 16)};
                } catch (NumberFormatException ignored) {
                }
            }
        }
        e.kind = kind;
        e.x = x;
        e.y = y;
        e.z = z;
        e.seed = System.nanoTime() ^ (long) (x * 31 + z * 17);
        e.rnd = new Random(e.seed);
        e.life = switch (kind) {
            case "slime" -> 2.4f;
            case "soul" -> 3.2f;
            case "thunder" -> 2.4f;
            case "firework" -> 3.2f;
            case "dragon" -> 6.2f;
            case "chips" -> 6.4f;
            // <drop239-life>
            case "nova" -> 3.4f;
            case "meteor" -> 3.6f;
            case "pixels" -> 3f;
            case "lanterns" -> 4.6f;
            case "confetti" -> 3f;
            case "leaves" -> 3.6f;
            case "bubbles" -> 3.2f;
            case "poof" -> 2.4f;
            // </drop239-life>
            default -> 2f;
        };
        if (ACTIVE.size() >= 12) ACTIVE.remove(0);
        ACTIVE.add(e);
        begin(e);
    }

    public static boolean isEmpty() {
        return ACTIVE.isEmpty();
    }

    /**
     * Advances every effect to now and returns its quads, camera-relative. {@code yaw}/{@code pitch} are the
     * camera's (Minecraft convention, degrees) – sprites are turned to face it.
     */
    public static List<Quad> frame(double cx, double cy, double cz, float yaw, float pitch) {
        long now = System.nanoTime();
        float dt = last == 0 ? 0 : Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        List<Quad> out = new ArrayList<>();
        if (ACTIVE.isEmpty()) return out;
        float ry = (float) Math.toRadians(yaw), rp = (float) Math.toRadians(pitch);
        // camera right and up in world space
        float rx = (float) -Math.cos(ry), rz = (float) -Math.sin(ry);
        float fx = (float) (-Math.sin(ry) * Math.cos(rp)), fy = (float) -Math.sin(rp), fz = (float) (Math.cos(ry) * Math.cos(rp));
        float ux = -rz * fy, uy = rz * fx - rx * fz, uz = rx * fy;
        float[] cam = {rx, 0, rz, ux, uy, uz};
        for (int i = ACTIVE.size() - 1; i >= 0; i--) {
            Effect e = ACTIVE.get(i);
            update(e, dt);
            if (e.age >= e.life) {
                ACTIVE.remove(i);
                continue;
            }
            int from = out.size();
            emit(e, out, (float) (e.x - cx), (float) (e.y - cy), (float) (e.z - cz), cam);
            if (e.tint != null) {
                for (int q = from; q < out.size(); q++) {
                    Quad qd = out.get(q);
                    for (int k = 0; k < 4; k++) qd.color[k] = tint(qd.color[k], e.tint[0], e.tint[1], qd.layer != SOLID);
                }
            }
        }
        return out;
    }

    /**
     * Recolours one ARGB colour by its brightness: dark parts go to {@code lo}, bright ones to {@code hi}. The
     * additive layers carry their alpha in the colour (premultiplied), so there the strength is kept as it was.
     */
    static int tint(int argb, int lo, int hi, boolean premultiplied) {
        int r = (argb >> 16) & 255, g = (argb >> 8) & 255, b = argb & 255;
        int m = Math.max(r, Math.max(g, b));
        if (m == 0) return argb;
        float k = premultiplied ? m / 255f : 1, s = premultiplied ? 255f / m : 1;
        float l = Math.min(1, (0.3f * r + 0.59f * g + 0.11f * b) * s / 255);
        int out = argb & 0xFF000000;
        for (int sh = 0; sh <= 16; sh += 8) {
            float a = (lo >> sh) & 255, z = (hi >> sh) & 255;
            out |= Math.min(255, Math.round((a + (z - a) * l) * k)) << sh;
        }
        return out;
    }

    // ------------------------------------------------------------------ simulation
    private static float rf(Effect e) {
        return e.rnd.nextFloat();
    }

    private static P add(Effect e, int cell, int layer, int rgb, double x, double y, double z, float vx, float vy, float vz, float life, float size) {
        P p = new P();
        p.cell = cell;
        p.layer = layer;
        p.rgb = rgb;
        p.x = x;
        p.y = y;
        p.z = z;
        p.vx = vx;
        p.vy = vy;
        p.vz = vz;
        p.life = life;
        p.size0 = p.size1 = size;
        p.rot = rf(e) * TAU;
        e.ps.add(p);
        return p;
    }

    private static void begin(Effect e) {
        switch (e.kind) {
            case "slime" -> {
                // a burst of slime blobs that splash out, bounce and wobble away
                sounds.play("slime", e.x, e.y, e.z, 1f, 0.75f);
                for (int k = 0; k < 28; k++) {
                    float a = rf(e) * TAU, sp = 1.4f + rf(e) * 2.2f;
                    P p = add(e, BLOB, SOLID, 0xFFFFFF, 0, 0.9 + rf(e) * 0.4, 0, (float) Math.cos(a) * sp, 2.2f + rf(e) * 2.8f, (float) Math.sin(a) * sp,
                            1.5f + rf(e) * 0.8f, 0.14f + rf(e) * 0.16f);
                    p.grav = 11;
                    p.bounce = 0.45f;
                    p.spin = (rf(e) - 0.5f) * 8;
                    p.size1 = p.size0 * 0.5f;
                }
                for (int k = 0; k < 14; k++) {
                    float a = rf(e) * TAU, sp = 0.6f + rf(e) * 1.4f;
                    P p = add(e, GLOW_C, GLOW, 0x7CFF6B, 0, 0.9, 0, (float) Math.cos(a) * sp, 0.5f + rf(e) * 1.5f, (float) Math.sin(a) * sp, 0.6f + rf(e) * 0.4f, 0.35f);
                    p.drag = 2;
                    p.size1 = 0.05f;
                }
            }
            case "soul" -> {
                sounds.play("soul", e.x, e.y, e.z, 1f, 0.8f);
                // a ring of blue light around the body
                for (int k = 0; k < 18; k++) {
                    float a = TAU * k / 18;
                    P p = add(e, GLOW_C, GLOW, 0x4FE3FF, 0, 0.15, 0, (float) Math.cos(a) * 2.2f, 0.1f, (float) Math.sin(a) * 2.2f, 0.7f, 0.4f);
                    p.drag = 3;
                    p.size1 = 0.08f;
                }
                // the soul itself (drawn separately in emit: rises and sways)
            }
            case "thunder" -> {
                sounds.play("thunder", e.x, e.y, e.z, 0.55f, 1.5f);
                e.boltSeed[0] = rf(e) * 1000;
                e.boltSeed[1] = rf(e) * 1000;
                P flash = add(e, GLOW_C, GLOW, 0xCFEFFF, 0, 0.6, 0, 0, 0, 0, 0.45f, 3.2f);
                flash.size1 = 1.2f;
                flash.fadeIn = 0.01f;
                for (int k = 0; k < 34; k++) {
                    float a = rf(e) * TAU, sp = 1.5f + rf(e) * 3f;
                    P p = add(e, STAR, GLOW, k % 3 == 0 ? 0xFFFFFF : 0x9FD8FF, 0, 0.1, 0, (float) Math.cos(a) * sp, 1.5f + rf(e) * 3.5f, (float) Math.sin(a) * sp,
                            0.6f + rf(e) * 0.7f, 0.12f + rf(e) * 0.08f);
                    p.grav = 9;
                    p.bounce = 0.35f;
                    p.size1 = 0.03f;
                }
                // scorched smoke rolling out over the ground
                for (int k = 0; k < 14; k++) {
                    float a = TAU * k / 14 + rf(e) * 0.3f;
                    P p = add(e, SMOKE, SOLID, 0x3A3F48, Math.cos(a) * 0.2, 0.1, Math.sin(a) * 0.2, (float) Math.cos(a) * 1.4f, 0.25f + rf(e) * 0.3f, (float) Math.sin(a) * 1.4f,
                            1.4f + rf(e) * 0.6f, 0.3f);
                    p.drag = 1.8f;
                    p.size1 = 0.9f;
                    p.spin = (rf(e) - 0.5f) * 2;
                    p.fadeIn = 0.15f;
                }
            }
            // <drop239-begin>
            case "nova" -> {
                sounds.play("dragon", e.x, e.y, e.z, 0.35f, 1.9f);
                P core = add(e, GLOW_C, GLOW, 0xFFFFFF, 0, 1.0f, 0, 0, 0, 0, 1.05f, 0.2f);
                core.size1 = 2.4f; core.fadeIn = 0.9f;
                // light pulled in from all round before the blast
                for (int k = 0; k < 36; k++) {
                  float u = rf(e) * 2 - 1, a = rf(e) * TAU, rr = (float) Math.sqrt(1 - u * u), d = 1.8f + rf(e) * 0.6f, dl = 0.6f + rf(e) * 0.4f;
                  P p = add(e, STAR, GLOW, k % 2 == 0 ? 0xFF5AD2 : 0x7FE9FF, (float) Math.cos(a) * rr * d, 1.0f + u * d, (float) Math.sin(a) * rr * d,
                    -(float) Math.cos(a) * rr * d / dl, -u * d / dl, -(float) Math.sin(a) * rr * d / dl, dl, 0.16f);
                  p.size1 = 0.05f; p.fadeIn = 0.2f;
                }
            }
            case "meteor" -> {
                sounds.play("launch", e.x, e.y, e.z, 0.6f, 0.6f);
            }
            case "pixels" -> {
                sounds.play("blast", e.x, e.y, e.z, 0.5f, 1.8f);
                P flash = add(e, GLOW_C, GLOW, 0xFFFFFF, 0, 1.0f, 0, 0, 0, 0, 0.25f, 2.2f);
                flash.size1 = 0.5f; flash.fadeIn = 0.01f;
                // the body falls apart into its pixels, which tumble down and bounce
                for (int k = 0; k < 110; k++) {
                  float y = 0.05f + rf(e) * 1.8f, x = (rf(e) - 0.5f) * 0.55f, z = (rf(e) - 0.5f) * 0.3f;
                  int col = y > 1.45f ? (rf(e) < 0.6f ? 0xC8946A : 0x3A2414) : y > 0.75f ? (rf(e) < 0.7f ? 0x2FA8B8 : 0x1F7A88) : (rf(e) < 0.7f ? 0x3A3AA8 : 0x2A2A70);
                  P p = add(e, WHITE, SOLID, col, x, y, z, x * 4 + (rf(e) - 0.5f) * 1.2f, 1 + rf(e) * 2.5f, z * 4 + (rf(e) - 0.5f) * 1.2f, 2.0f + rf(e) * 0.9f, 0.11f);
                  p.grav = 9; p.bounce = 0.3f; p.fadeIn = 0.01f;
                }
            }
            case "lanterns" -> {
                sounds.play("soul", e.x, e.y, e.z, 0.7f, 1.3f);
                // six paper lanterns lifting off and drifting up, flickering warm light
                for (int k = 0; k < 6; k++) {
                  float a = TAU * k / 6.0f + rf(e) * 0.4f, r = 0.35f + rf(e) * 0.3f, up = 0.5f + rf(e) * 0.25f;
                  P glow = add(e, GLOW_C, GLOW, 0xFF9A3A, (float) Math.cos(a) * r, 0.5f + rf(e) * 0.6f, (float) Math.sin(a) * r, (float) Math.cos(a) * 0.12f, up, (float) Math.sin(a) * 0.12f, 4.4f, 0.9f);
                  glow.fadeIn = 0.5f; glow.twinkle = 5 + rf(e) * 3;
                  P body = add(e, WHITE, SOLID, 0xFFB45A, (float) Math.cos(a) * r, 0.5f + rf(e) * 0.6f, (float) Math.sin(a) * r, (float) Math.cos(a) * 0.12f, up, (float) Math.sin(a) * 0.12f, 4.4f, 0.26f);
                  body.fadeIn = 0.5f;
                }
            }
            case "confetti" -> {
                sounds.play("blast", e.x, e.y, e.z, 0.6f, 1.5f);
                for (int k = 0; k < 2; k++) {
                  P f = add(e, GLOW_C, GLOW, k == 0 ? 0xFF5AD2 : 0x7FE9FF, 0, 1.1f, 0, 0, 0, 0, 0.3f, 2.4f);
                  f.size1 = 0.4f; f.fadeIn = 0.01f;
                }
                // a party popper going off: confetti shooting up and fluttering down
                for (int k = 0; k < 140; k++) {
                  float a = rf(e) * TAU, sp = 0.6f + rf(e) * 2.6f, k5 = k % 5;
                  int col = k5 == 0 ? 0xFF4F7A : k5 == 1 ? 0xFFD23F : k5 == 2 ? 0x3FD6FF : k5 == 3 ? 0x7CFF6B : 0xB57BFF;
                  P p = add(e, WHITE, SOLID, col, 0, 1.2f, 0, (float) Math.cos(a) * sp, 4 + rf(e) * 3.5f, (float) Math.sin(a) * sp, 2.3f + rf(e) * 0.6f, 0.09f);
                  p.grav = 4.5f; p.drag = 1.9f; p.spin = (rf(e) - 0.5f) * 14; p.fadeIn = 0.01f;
                }
                for (int k = 0; k < 18; k++) {
                  float a = rf(e) * TAU, sp = 1 + rf(e) * 2;
                  P p = add(e, STAR, GLOW, 0xFFFFFF, 0, 1.2f, 0, (float) Math.cos(a) * sp, 2 + rf(e) * 3, (float) Math.sin(a) * sp, 0.8f, 0.16f);
                  p.drag = 2; p.size1 = 0.02f;
                }
            }
            case "leaves" -> {
                sounds.play("soul", e.x, e.y, e.z, 0.5f, 1.6f);
                // autumn leaves whirl up around the spot, then sail down
                for (int k = 0; k < 44; k++) {
                  float a = rf(e) * TAU, r = 0.25f + rf(e) * 0.5f, k4 = k % 4;
                  int col = k4 == 0 ? 0xD8341C : k4 == 1 ? 0xF08A1A : k4 == 2 ? 0xF4C030 : 0xA8401E;
                  P p = add(e, ENDER, SOLID, col, (float) Math.cos(a) * r, 0.1f + rf(e) * 1.4f, (float) Math.sin(a) * r, 0, 1.6f + rf(e) * 1.4f, 0, 3.0f + rf(e) * 0.5f, 0.24f + rf(e) * 0.08f);
                  p.grav = 1.4f; p.spin = (rf(e) - 0.5f) * 9; p.fadeIn = 0.1f; p.bounce = 0.1f;
                }
            }
            case "bubbles" -> {
                sounds.play("slime", e.x, e.y, e.z, 0.6f, 1.8f);
                // a stream of soap bubbles floating up, shimmering, then all popping at once
                for (int k = 0; k < 30; k++) {
                  float a = rf(e) * TAU, r = rf(e) * 0.55f;
                  P p = add(e, GLOW_C, GLOW, k % 2 == 0 ? 0xBFF4FF : 0xFFC8F0, (float) Math.cos(a) * r, 0.2f + rf(e) * 1.6f, (float) Math.sin(a) * r, (rf(e) - 0.5f) * 0.3f, 0.5f + rf(e) * 0.7f, (rf(e) - 0.5f) * 0.3f, 3.0f, 0.28f + rf(e) * 0.22f);
                  p.twinkle = 4 + rf(e) * 4; p.fadeIn = 0.3f;
                }
            }
            case "poof" -> {
                sounds.play("soul", e.x, e.y, e.z, 0.6f, 2.0f);
                // a cartoon puff of smoke where the player was, little stars spinning above it
                for (int k = 0; k < 18; k++) {
                  float a = rf(e) * TAU, sp = 0.6f + rf(e) * 1.0f;
                  P p = add(e, SMOKE, SOLID, rf(e) < 0.5f ? 0xF4F4F4 : 0xD8DCE6, (float) Math.cos(a) * 0.2f, 0.3f + rf(e) * 1.4f, (float) Math.sin(a) * 0.2f, (float) Math.cos(a) * sp, 0.3f + rf(e) * 0.5f, (float) Math.sin(a) * sp, 1.0f + rf(e) * 0.5f, 0.5f);
                  p.drag = 2.6f; p.size1 = 1.2f; p.spin = (rf(e) - 0.5f) * 3; p.fadeIn = 0.03f;
                }
                P pop = add(e, GLOW_C, GLOW, 0xFFFFFF, 0, 1.0f, 0, 0, 0, 0, 0.2f, 1.8f);
                pop.size1 = 0.3f; pop.fadeIn = 0.01f;
            }
            // </drop239-begin>
            case "firework" -> sounds.play("launch", e.x, e.y, e.z, 0.8f, 1.2f);
            case "dragon" -> sounds.play("dragon", e.x, e.y, e.z, 0.55f, 1.6f);
            default -> {}
        }
    }

    private static final int[] FIREWORK_COLORS = {0xFF4FD8, 0x46F0FF, 0xFFC94D};

    private static void update(Effect e, float dt) {
        float t0 = e.age;
        e.age += dt;
        float t = e.age;
        switch (e.kind) {
            case "soul" -> {
                // two spirals of soul fire winding up around the rising soul
                if (t < 2.4f) {
                    e.emit += dt * 46;
                    while (e.emit >= 1) {
                        e.emit -= 1;
                        float h = Math.min(1, t / 2.4f), strand = e.rnd.nextBoolean() ? 0 : (float) Math.PI;
                        float a = t * 7 + strand, r = 0.75f * (1 - h * 0.45f);
                        P p = add(e, FLAME, GLOW, 0x4FE3FF, Math.cos(a) * r, 0.2 + h * 2.4, Math.sin(a) * r,
                                (rf(e) - 0.5f) * 0.2f, 0.5f + rf(e) * 0.4f, (rf(e) - 0.5f) * 0.2f, 0.6f + rf(e) * 0.3f, 0.28f + rf(e) * 0.1f);
                        p.size1 = 0.04f;
                    }
                }
            }
            // <drop239-tick>
            case "nova" -> {
                if (t0 < 1.0f && t >= 1.0f) {
                  sounds.play("blast", e.x, e.y, e.z, 0.9f, 0.7f);
                  P flash = add(e, GLOW_C, GLOW, 0xFFFFFF, 0, 1.0f, 0, 0, 0, 0, 0.5f, 4.2f);
                  flash.size1 = 0.6f; flash.fadeIn = 0.01f;
                  // the shock ring racing out flat, magenta and cyan
                  for (int k = 0; k < 56; k++) {
                    float a = TAU * k / 56.0f, sp = 4.6f + rf(e) * 0.6f;
                    P p = add(e, STAR, GLOW, k % 2 == 0 ? 0xFF5AD2 : 0x7FE9FF, 0, 1.0f, 0, (float) Math.cos(a) * sp, (rf(e) - 0.5f) * 0.4f, (float) Math.sin(a) * sp, 1.3f, 0.3f);
                    p.drag = 1.6f; p.size1 = 0.04f;
                  }
                  // solid crystal shards: the blast reads in daylight too (additive light alone fades out against a bright sky)
                  for (int k = 0; k < 42; k++) {
                    float u = rf(e) * 1.6f - 0.5f, a = rf(e) * TAU, rr = (float) Math.sqrt(1 - u * u), sp = 2.4f + rf(e) * 2.8f;
                    P p = add(e, ENDER, SOLID, k % 3 == 0 ? 0xFF5AD2 : k % 3 == 1 ? 0x7FE9FF : 0x9A6BFF, 0, 1.0f, 0, (float) Math.cos(a) * rr * sp, u * sp + 1.0f, (float) Math.sin(a) * rr * sp, 1.6f + rf(e) * 0.8f, 0.2f + rf(e) * 0.12f);
                    p.drag = 0.9f; p.grav = 1.4f; p.size1 = 0.06f;
                  }
                  // a ball of sparks
                  for (int k = 0; k < 44; k++) {
                    float u = rf(e) * 2 - 1, a = rf(e) * TAU, rr = (float) Math.sqrt(1 - u * u), sp = 1.5f + rf(e) * 2.2f;
                    P p = add(e, DOT, GLOW, k % 3 == 0 ? 0xFFFFFF : k % 3 == 1 ? 0xFFB04A : 0xB06BFF, 0, 1.0f, 0, (float) Math.cos(a) * rr * sp, u * sp, (float) Math.sin(a) * rr * sp, 1.2f + rf(e) * 0.8f, 0.14f);
                    p.drag = 1.2f; p.grav = 0.5f; p.size1 = 0.03f; p.twinkle = 8 + rf(e) * 8;
                  }
                }
                if (t0 < 1.18f && t >= 1.18f) {
                  for (int k = 0; k < 24; k++) {
                    float a = TAU * k / 24.0f;
                    P p = add(e, GLOW_C, GLOW, 0x9A6BFF, 0, 1.0f, 0, (float) Math.cos(a) * 2.4f, 0, (float) Math.sin(a) * 2.4f, 1.0f, 0.7f);
                    p.drag = 1.4f; p.size1 = 0.15f;
                  }
                }
                // nebula dust rising from where it blew up
                if (t > 1.0f && t < 2.6f) {
                  e.emit += dt * 34;
                  while (e.emit >= 1) {
                    e.emit -= 1;
                    float a = rf(e) * TAU, r = rf(e) * 0.8f;
                    P p = add(e, GLOW_C, GLOW, rf(e) < 0.5f ? 0xFF5AD2 : 0x5A8CFF, (float) Math.cos(a) * r, 0.6f + rf(e) * 0.8f, (float) Math.sin(a) * r, 0, 0.5f + rf(e) * 0.6f, 0, 1.0f + rf(e) * 0.5f, 0.25f);
                    p.size1 = 0.6f; p.fadeIn = 0.2f;
                  }
                }
            }
            case "meteor" -> {
                if (t < 0.7f) {
                  // the meteor coming down at an angle, a tail of fire and smoke behind it
                  float f = t / 0.7f, mx = -3.2f * (1 - f), my = 0.3f + 9 * (1 - f), mz = -2.0f * (1 - f);
                  P head = add(e, GLOW_C, GLOW, 0xFFE2A8, mx, my, mz, 0, 0, 0, 0.06f, 1.1f);
                  head.fadeIn = 0.01f;
                  add(e, WHITE, SOLID, 0x3A2A24, mx, my, mz, 0, 0, 0, 0.05f, 0.4f);
                  e.emit += dt * 140;
                  while (e.emit >= 1) {
                    e.emit -= 1;
                    P p = add(e, FLAME, GLOW, rf(e) < 0.5f ? 0xFF8A2A : 0xFFC23D, mx + (rf(e) - 0.5f) * 0.3f, my + (rf(e) - 0.5f) * 0.3f, mz + (rf(e) - 0.5f) * 0.3f, (rf(e) - 0.5f) * 0.4f, 0.4f, (rf(e) - 0.5f) * 0.4f, 0.45f, 0.5f);
                    p.size1 = 0.06f;
                    if (rf(e) < 0.3f) {
                      P s = add(e, SMOKE, SOLID, 0x2E2A2A, mx, my + 0.2f, mz, 0, 0.3f, 0, 0.9f, 0.35f);
                      s.size1 = 0.9f; s.fadeIn = 0.1f;
                    }
                  }
                }
                if (t0 < 0.7f && t >= 0.7f) {
                  sounds.play("explode", e.x, e.y, e.z, 0.8f, 0.9f);
                  P flash = add(e, GLOW_C, GLOW, 0xFFD08A, 0, 0.5f, 0, 0, 0, 0, 0.45f, 4.0f);
                  flash.size1 = 0.8f; flash.fadeIn = 0.01f;
                  for (int k = 0; k < 6; k++) {
                    P b = add(e, BOOM, SOLID, 0xFFFFFF, (rf(e) - 0.5f) * 1.0f, 0.3f + rf(e) * 0.6f, (rf(e) - 0.5f) * 1.0f, 0, 0.2f, 0, 0.5f + rf(e) * 0.2f, 0.5f);
                    b.size1 = 0.9f; b.fadeIn = 0.02f;
                  }
                  // rocks flying, embers, a ring of dust over the ground
                  for (int k = 0; k < 30; k++) {
                    float a = rf(e) * TAU, sp = 1.5f + rf(e) * 3.0f;
                    P p = add(e, WHITE, SOLID, rf(e) < 0.5f ? 0x4A3A34 : 0x6A5446, 0, 0.3f, 0, (float) Math.cos(a) * sp, 3 + rf(e) * 4, (float) Math.sin(a) * sp, 1.8f + rf(e) * 0.6f, 0.12f + rf(e) * 0.12f);
                    p.grav = 11; p.bounce = 0.35f; p.spin = (rf(e) - 0.5f) * 10;
                  }
                  for (int k = 0; k < 40; k++) {
                    float a = rf(e) * TAU, sp = 1 + rf(e) * 3.5f;
                    P p = add(e, STAR, GLOW, rf(e) < 0.5f ? 0xFFC23D : 0xFF6A1C, 0, 0.3f, 0, (float) Math.cos(a) * sp, 2 + rf(e) * 4, (float) Math.sin(a) * sp, 1.0f + rf(e) * 0.8f, 0.14f);
                    p.grav = 6; p.bounce = 0.3f; p.size1 = 0.03f;
                  }
                  for (int k = 0; k < 20; k++) {
                    float a = TAU * k / 20.0f;
                    P p = add(e, SMOKE, SOLID, 0x5A504A, 0, 0.15f, 0, (float) Math.cos(a) * 3.2f, 0.2f, (float) Math.sin(a) * 3.2f, 1.6f + rf(e) * 0.4f, 0.4f);
                    p.drag = 2.0f; p.size1 = 1.2f; p.spin = (rf(e) - 0.5f) * 2; p.fadeIn = 0.05f;
                  }
                  // the crater glowing on
                  P lava = add(e, GLOW_C, GLOW, 0xFF5A12, 0, 0.08f, 0, 0, 0, 0, 2.7f, 1.8f);
                  lava.size1 = 0.6f; lava.fadeIn = 0.05f; lava.twinkle = 6;
                }
            }
            case "pixels" -> {
                if (t < 0.5f) {
                  e.emit += dt * 60;
                  while (e.emit >= 1) {
                    e.emit -= 1;
                    P p = add(e, WHITE, GLOW, rf(e) < 0.5f ? 0x7FE9FF : 0xFFFFFF, (rf(e) - 0.5f) * 0.6f, rf(e) * 1.9f, (rf(e) - 0.5f) * 0.4f, 0, 0.8f + rf(e), 0, 0.5f, 0.06f);
                    p.size1 = 0.02f;
                  }
                }
            }
            case "lanterns" -> {
                if (t < 3.6f) {
                  e.emit += dt * 18;
                  while (e.emit >= 1) {
                    e.emit -= 1;
                    float a = rf(e) * TAU, r = 0.3f + rf(e) * 0.5f;
                    P p = add(e, SPARK, GLOW, rf(e) < 0.5f ? 0xFFC46A : 0xFF7A2A, (float) Math.cos(a) * r, 0.4f + t * 0.6f + rf(e) * 0.5f, (float) Math.sin(a) * r, (rf(e) - 0.5f) * 0.2f, 0.3f + rf(e) * 0.3f, (rf(e) - 0.5f) * 0.2f, 0.9f, 0.12f);
                    p.size1 = 0.02f; p.twinkle = 10;
                  }
                }
            }
            case "leaves" -> {
                if (t < 1.7f) {
                  // the whirl: every leaf is pushed round the centre
                  for (P p : e.ps) {
                    p.vx += (-p.z * 7 - p.vx * 1.5f) * dt;
                    p.vz += (p.x * 7 - p.vz * 1.5f) * dt;
                  }
                }
                if (t > 1.7f) {
                  for (P p : e.ps) {
                    p.vx += ((float) Math.sin(t * 3) * 0.8f - p.vx) * dt;
                    p.vz -= p.vz * dt;
                    if (p.vy < -0.5f) p.vy = -0.5f;
                  }
                }
            }
            case "bubbles" -> {
                if (t0 < 2.3f && t >= 2.3f) {
                  sounds.play("orb", e.x, e.y, e.z, 0.5f, 1.9f);
                  for (P p : new ArrayList<>(e.ps)) {
                    if (p.cell != GLOW_C) continue;
                    for (int k = 0; k < 5; k++) {
                      float a = rf(e) * TAU;
                      P s = add(e, STAR, GLOW, 0xFFFFFF, p.x, p.y, p.z, (float) Math.cos(a) * 1.4f, (rf(e) - 0.5f) * 1.4f, (float) Math.sin(a) * 1.4f, 0.35f, 0.1f);
                      s.drag = 3; s.size1 = 0.02f;
                    }
                    p.life = p.age;
                  }
                }
            }
            case "poof" -> {
                if (t > 0.2f && t < 2.0f) {
                  for (int k = 0; k < 3; k++) {
                    float a = t * 6 + TAU * k / 3.0f;
                    P s = add(e, STAR, GLOW, k == 0 ? 0xFFE066 : k == 1 ? 0xFFFFFF : 0x9FE8FF, (float) Math.cos(a) * 0.45f, 2.0f + (float) Math.sin(t * 3 + k) * 0.08f, (float) Math.sin(a) * 0.45f, 0, 0, 0, 0.1f, 0.22f);
                    s.fadeIn = 0.01f;
                  }
                }
            }
            // </drop239-tick>
            case "firework" -> {
                // three rockets, one after another, each bursting into a ball of sparks
                for (int k = 0; k < 3; k++) {
                    float launch = k * 0.28f, burst = launch + 0.62f;
                    double ox = (k - 1) * 0.55, oz = (k == 1 ? 0.3 : -0.2);
                    if (t0 < burst && t >= burst) {
                        double by = 2.2 + k * 0.3;
                        sounds.play("blast", e.x + ox, e.y + by, e.z + oz, 0.7f, 1.1f + k * 0.15f);
                        int col = FIREWORK_COLORS[k];
                        P flash = add(e, GLOW_C, GLOW, col, ox, by, oz, 0, 0, 0, 0.4f, 2.6f);
                        flash.size1 = 0.4f;
                        flash.fadeIn = 0.01f;
                        for (int s = 0; s < 46; s++) {
                            // evenly over a sphere
                            float u = rf(e) * 2 - 1, a = rf(e) * TAU, rr = (float) Math.sqrt(1 - u * u), sp = 2.4f + rf(e) * 0.6f;
                            // drawn solid, not additive: glow alone washes out against a daylight sky
                            P p = add(e, DOT, SOLID, s % 4 == 0 ? 0xFFFFFF : col, ox, by, oz, (float) Math.cos(a) * rr * sp, u * sp, (float) Math.sin(a) * rr * sp,
                                    1.1f + rf(e) * 0.5f, 0.17f);
                            p.grav = 1.6f;
                            p.drag = 1.7f;
                            p.size1 = 0.05f;
                            p.twinkle = rf(e) * 10 + 8;
                        }
                    }
                    if (t >= launch && t < burst) {
                        // the rocket's sparkling trail
                        float f = (t - launch) / (burst - launch);
                        double ry = 0.3 + (2.2 + k * 0.3 - 0.3) * (1 - (1 - f) * (1 - f));
                        P p = add(e, STAR, GLOW, 0xFFE2A8, ox + (rf(e) - 0.5f) * 0.04, ry, oz + (rf(e) - 0.5f) * 0.04,
                                (rf(e) - 0.5f) * 0.3f, -0.4f, (rf(e) - 0.5f) * 0.3f, 0.45f, 0.09f);
                        p.size1 = 0.02f;
                    }
                }
            }
            case "dragon" -> {
                float life = 5.0f; // the death itself; the orbs fall for the rest
                double rise = Math.min(t, life) * 0.12;
                // purple end sparkles drifting off the body all along
                if (t < life) {
                    e.emit += dt * 26;
                    while (e.emit >= 1) {
                        e.emit -= 1;
                        float a = rf(e) * TAU, u = rf(e) * 2 - 1, rr = (float) Math.sqrt(1 - u * u), sp = 0.4f + rf(e) * 0.9f;
                        P p = add(e, ENDER, GLOW, rf(e) < 0.3f ? 0xF2C6FF : 0xC77DFF, 0, 1.0 + rise, 0,
                                (float) Math.cos(a) * rr * sp, u * sp + 0.2f, (float) Math.sin(a) * rr * sp, 0.9f + rf(e) * 0.6f, 0.07f + rf(e) * 0.05f);
                        p.drag = 0.8f;
                        p.size1 = 0.02f;
                    }
                }
                // explosions: now and then at first, then a rapid chain in the last second (like the dragon)
                float every = t < life * 0.8f ? 0.42f : 0.06f;
                if (t > 0.9f && t < life) {
                    e.emit2 += dt;
                    while (e.emit2 >= every) {
                        e.emit2 -= every;
                        boolean big = t >= life * 0.8f;
                        double ox = (rf(e) - 0.5f) * (big ? 1.4f : 0.9f), oy = 1.0 + rise + (rf(e) - 0.5f) * (big ? 0.9f : 0.6f), oz = (rf(e) - 0.5f) * (big ? 1.4f : 0.9f);
                        P p = add(e, BOOM, SOLID, 0xFFFFFF, ox, oy, oz, 0, 0.15f, 0, 0.42f + rf(e) * 0.2f, big ? 0.45f + rf(e) * 0.35f : 0.3f);
                        p.size1 = p.size0 * 1.5f;
                        p.fadeIn = 0.02f;
                        if (big && rf(e) < 0.18f) sounds.play("explode", e.x + ox, e.y + oy, e.z + oz, 0.25f, 1.6f + rf(e) * 0.3f);
                    }
                }
                // the end: a white flash and experience orbs bursting out
                if (t0 < life && t >= life) {
                    P flash = add(e, GLOW_C, GLOW, 0xFFFFFF, 0, 1.0 + rise, 0, 0, 0, 0, 0.5f, 2.8f);
                    flash.size1 = 0.3f;
                    flash.fadeIn = 0.01f;
                    sounds.play("orb", e.x, e.y + 1, e.z, 0.6f, 1.2f);
                    for (int k = 0; k < 18; k++) {
                        float a = rf(e) * TAU, sp = 0.8f + rf(e) * 1.6f;
                        P p = add(e, ORB, GLOW, 0xFFFFFF, 0, 1.0 + rise, 0, (float) Math.cos(a) * sp, 2 + rf(e) * 2.5f, (float) Math.sin(a) * sp, 1.0f + rf(e) * 0.2f, 0.16f);
                        p.grav = 9;
                        p.bounce = 0.5f;
                        p.twinkle = 6 + rf(e) * 6;
                        p.fadeIn = 0.02f;
                    }
                }
            }
            case "chips" -> {
                // the body bursts into 140 chips with a flash and a shockwave over the ground
                if (t0 < CHIP_BURST && t >= CHIP_BURST) {
                    sounds.play("explode", e.x, e.y + 1, e.z, 0.45f, 1.5f);
                    P flash = add(e, GLOW_C, GLOW, 0xFFF1C8, 0, 1.0, 0, 0, 0, 0, 0.35f, 3f);
                    flash.size1 = 0.6f;
                    flash.fadeIn = 0.01f;
                    e.shock = 0;
                    for (int k = 0; k < 140; k++) {
                        Chip c = new Chip();
                        // anywhere in the body, legs to head (model pixels / 16 = blocks)
                        c.x = (rf(e) - 0.5f) * 0.5f;
                        c.y = (1 + rf(e) * 31) / 16f;
                        c.z = (rf(e) - 0.5f) * 0.25f;
                        float a = (float) Math.atan2(c.z, c.x) + (rf(e) - 0.5f) * 2.2f, sp = (10 + rf(e) * 20) / 16f;
                        c.vx = (float) Math.cos(a) * sp;
                        c.vy = (10 + rf(e) * 24) / 16f;
                        c.vz = (float) Math.sin(a) * sp;
                        c.rx = rf(e) * TAU;
                        c.ry = rf(e) * TAU;
                        c.rz = rf(e) * TAU;
                        c.sx = (rf(e) - 0.5f) * 20;
                        c.sy = (rf(e) - 0.5f) * 20;
                        c.sz = (rf(e) - 0.5f) * 20;
                        c.life = 3.5f + rf(e) * 1.8f;
                        c.kind = e.rnd.nextInt(8);
                        e.chips.add(c);
                    }
                }
                if (e.shock >= 0) e.shock += dt;
                if (t0 < CHIP_BURST + 0.5f && t >= CHIP_BURST + 0.5f) sounds.play("orb", e.x, e.y, e.z, 0.4f, 1.9f);
                for (int i = e.chips.size() - 1; i >= 0; i--) {
                    Chip c = e.chips.get(i);
                    c.age += dt;
                    if (c.age >= c.life) {
                        e.chips.remove(i);
                        continue;
                    }
                    if (c.rest) continue;
                    c.vy -= 2.5f * dt; // 40 px/s²
                    c.x += c.vx * dt;
                    c.y += c.vy * dt;
                    c.z += c.vz * dt;
                    c.rx += c.sx * dt;
                    c.ry += c.sy * dt;
                    c.rz += c.sz * dt;
                    if (c.y <= 0.0125 && c.vy < 0) {
                        // bounces back with not quite half the force, slides less, spins slower and tips flatter
                        c.y = 0.0125;
                        c.vy *= -0.45f;
                        c.vx *= 0.7f;
                        c.vz *= 0.7f;
                        c.sx *= 0.6f;
                        c.sy *= 0.6f;
                        c.sz *= 0.6f;
                        c.rx *= 0.5f;
                        c.rz *= 0.5f;
                        if (Math.abs(c.vy) < 3 / 16f) {
                            c.rest = true; // lies flat, value side up
                            c.rx = 0;
                            c.rz = 0;
                        }
                    }
                }
            }
            default -> {}
        }
        for (int i = e.ps.size() - 1; i >= 0; i--) {
            P p = e.ps.get(i);
            p.age += dt;
            if (p.age >= p.life) {
                e.ps.remove(i);
                continue;
            }
            if (p.drag > 0) {
                float d = (float) Math.exp(-dt * p.drag);
                p.vx *= d;
                p.vy *= d;
                p.vz *= d;
            }
            p.vy -= p.grav * dt;
            p.x += p.vx * dt;
            p.y += p.vy * dt;
            p.z += p.vz * dt;
            p.rot += p.spin * dt;
            if (p.bounce >= 0 && p.y < 0.04) {
                p.y = 0.04;
                p.vy = Math.abs(p.vy) * p.bounce;
                p.vx *= 0.7f;
                p.vz *= 0.7f;
                if (p.vy < 0.3f) p.vy = 0;
            }
        }
    }

    // ------------------------------------------------------------------ geometry
    private static void emit(Effect e, List<Quad> out, float ox, float oy, float oz, float[] cam) {
        float t = e.age;
        if ("dragon".equals(e.kind) && t < 5.0f) rays(e, out, ox, oy + 1.0f + Math.min(t, 5) * 0.12f, oz, t / 5.0f);
        if ("thunder".equals(e.kind) && t < 0.42f) bolt(e, out, ox, oy, oz, t);
        if ("chips".equals(e.kind)) {
            if (e.shock >= 0 && e.shock < 0.9f) shockwave(out, ox, oy, oz, e.shock / 0.9f);
            for (Chip c : e.chips) chip(out, ox + (float) c.x, oy + (float) c.y, oz + (float) c.z, c);
        }
        if ("soul".equals(e.kind) && t < 2.8f) {
            // the soul: rises out of the body, swaying, and fades
            float f = t / 2.8f;
            float a = Math.min(1, t * 4) * (1 - f * f);
            float sx = (float) Math.sin(t * 2.3f) * 0.18f, sy = 0.7f + f * 2.6f;
            sprite(out, cam, ox + sx, oy + sy, oz, 0.75f, 0, SOUL, GLOW, 0xDDFBFF, a);
            sprite(out, cam, ox + sx, oy + sy, oz, 1.8f, 0, GLOW_C, GLOW, 0x4FE3FF, a * 0.6f);
        }
        for (P p : e.ps) {
            float f = p.age / p.life;
            float a = Math.min(1, p.age / p.fadeIn) * (1 - f * f);
            if (p.twinkle > 0) a *= 0.6f + 0.4f * (float) Math.sin(p.age * p.twinkle);
            float size = p.size0 + (p.size1 - p.size0) * f;
            sprite(out, cam, ox + (float) p.x, oy + (float) p.y, oz + (float) p.z, size, p.rot, p.cell, p.layer, p.rgb, a);
        }
    }

    /** A camera-facing square, turned by {@code rot}. */
    private static void sprite(List<Quad> out, float[] cam, float x, float y, float z, float size, float rot, int cell, int layer, int rgb, float alpha) {
        if (alpha <= 0.004f) return;
        float c = (float) Math.cos(rot) * size / 2, s = (float) Math.sin(rot) * size / 2;
        // rotated right/up axes
        float ax = cam[0] * c + cam[3] * s, ay = cam[1] * c + cam[4] * s, az = cam[2] * c + cam[5] * s;
        float bx = -cam[0] * s + cam[3] * c, by = -cam[1] * s + cam[4] * c, bz = -cam[2] * s + cam[5] * c;
        Quad q = new Quad();
        q.layer = layer;
        corner(q, 0, x - ax - bx, y - ay - by, z - az - bz);
        corner(q, 1, x + ax - bx, y + ay - by, z + az - bz);
        corner(q, 2, x + ax + bx, y + ay + by, z + az + bz);
        corner(q, 3, x - ax + bx, y - ay + by, z - az + bz);
        float u0 = (cell % 8) / 8f, v0 = (cell / 8) / 4f, u1 = u0 + 1 / 8f, v1 = v0 + 1 / 4f;
        float[] uv = {u0, v1, u1, v1, u1, v0, u0, v0};
        System.arraycopy(uv, 0, q.uv, 0, 8);
        int col = color(rgb, alpha, layer != SOLID);
        for (int k = 0; k < 4; k++) q.color[k] = col;
        out.add(q);
    }

    /** ARGB; additive layers ignore alpha, so their colour is scaled by it instead. */
    private static int color(int rgb, float alpha, boolean additive) {
        alpha = Math.max(0, Math.min(1, alpha));
        if (!additive) return (Math.round(alpha * 255) << 24) | (rgb & 0xFFFFFF);
        int r = Math.round(((rgb >> 16) & 255) * alpha), g = Math.round(((rgb >> 8) & 255) * alpha), b = Math.round((rgb & 255) * alpha);
        return (Math.round(alpha * 255) << 24) | (r << 16) | (g << 8) | b;
    }

    private static void corner(Quad q, int k, float x, float y, float z) {
        q.pos[k * 3] = x;
        q.pos[k * 3 + 1] = y;
        q.pos[k * 3 + 2] = z;
    }

    /**
     * The Ender Dragon's death rays, like EnderDragonRenderer draws them: more and longer as the death goes
     * on, each a thin pyramid fanned out from the centre – white there, fading to magenta at the tips.
     * Lengths are the dragon's scaled down to a player.
     */
    private static void rays(Effect e, List<Quad> out, float cx, float cy, float cz, float f) {
        Random r = new Random(432L);
        float fade = f > 0.8f ? (f - 0.8f) / 0.2f : 0;
        // the rays blend by their alpha: white at the centre, magenta (fully clear) at the tips, so the middle turns pink-purple
        int core = color(0xFFFFFF, 1 - fade, false), tip = 0x00FF00FF;
        int count = (int) ((f + f * f) / 2f * 60f);
        float scale = 0.085f;
        for (int i = 0; i < count; i++) {
            float[] m = rotation(r.nextFloat() * TAU, r.nextFloat() * TAU, r.nextFloat() * TAU, r.nextFloat() * TAU, r.nextFloat() * TAU, r.nextFloat() * TAU + f * (TAU / 4));
            float len = (r.nextFloat() * 20 + 5 + fade * 10) * scale, w = (r.nextFloat() * 2 + 1 + fade * 2) * scale;
            float h = 0.8660254f * w;
            float[] p1 = apply(m, -h, len, -0.5f * w), p2 = apply(m, h, len, -0.5f * w), p3 = apply(m, 0, len, w);
            tri(out, cx, cy, cz, p1, p2, core, tip);
            tri(out, cx, cy, cz, p2, p3, core, tip);
            tri(out, cx, cy, cz, p3, p1, core, tip);
        }
    }

    private static void tri(List<Quad> out, float cx, float cy, float cz, float[] a, float[] b, int core, int tip) {
        Quad q = new Quad();
        q.layer = RAYS;
        corner(q, 0, cx, cy, cz);
        corner(q, 1, cx + a[0], cy + a[1], cz + a[2]);
        corner(q, 2, cx + b[0], cy + b[1], cz + b[2]);
        corner(q, 3, cx + b[0], cy + b[1], cz + b[2]);
        q.color[0] = core;
        // the tips
        q.color[1] = q.color[2] = q.color[3] = tip;
        out.add(q);
    }

    /** Rx(a) Ry(b) Rz(c) Rx(d) Ry(e) Rz(f) as a 3x3 matrix (row-major). */
    private static float[] rotation(float a, float b, float c, float d, float e, float f) {
        float[] m = {1, 0, 0, 0, 1, 0, 0, 0, 1};
        m = mul(m, rx(a));
        m = mul(m, ry(b));
        m = mul(m, rz(c));
        m = mul(m, rx(d));
        m = mul(m, ry(e));
        return mul(m, rz(f));
    }

    private static float[] rx(float a) {
        float c = (float) Math.cos(a), s = (float) Math.sin(a);
        return new float[]{1, 0, 0, 0, c, -s, 0, s, c};
    }

    private static float[] ry(float a) {
        float c = (float) Math.cos(a), s = (float) Math.sin(a);
        return new float[]{c, 0, s, 0, 1, 0, -s, 0, c};
    }

    private static float[] rz(float a) {
        float c = (float) Math.cos(a), s = (float) Math.sin(a);
        return new float[]{c, -s, 0, s, c, 0, 0, 0, 1};
    }

    private static float[] mul(float[] a, float[] b) {
        float[] r = new float[9];
        for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) r[i * 3 + j] = a[i * 3] * b[j] + a[i * 3 + 1] * b[3 + j] + a[i * 3 + 2] * b[6 + j];
        return r;
    }

    private static float[] apply(float[] m, float x, float y, float z) {
        return new float[]{m[0] * x + m[1] * y + m[2] * z, m[3] * x + m[4] * y + m[5] * z, m[6] * x + m[7] * y + m[8] * z};
    }

    /** A jagged lightning bolt from the sky onto the body, flickering, with a couple of branches. */
    private static void bolt(Effect e, List<Quad> out, float ox, float oy, float oz, float t) {
        // it re-strikes once, so the shape changes like real lightning
        float seed = e.boltSeed[t < 0.16f ? 0 : 1];
        float flicker = t < 0.06f ? 1 : t < 0.16f ? 0.55f : 1 - (t - 0.16f) / 0.26f;
        if (flicker <= 0) return;
        Random r = new Random((long) seed);
        float top = 9, x = 0, z = 0;
        int segs = 14;
        float[] px = new float[segs + 1], py = new float[segs + 1], pz = new float[segs + 1];
        for (int i = 0; i <= segs; i++) {
            float h = top * (1 - i / (float) segs);
            px[i] = x;
            py[i] = h;
            pz[i] = z;
            x += (r.nextFloat() - 0.5f) * 0.7f;
            z += (r.nextFloat() - 0.5f) * 0.7f;
            // it always lands on the body
            float pull = i / (float) segs;
            x *= 1 - pull * 0.6f;
            z *= 1 - pull * 0.6f;
        }
        px[segs] = 0;
        pz[segs] = 0;
        py[segs] = 0.4f;
        for (int i = 0; i < segs; i++) {
            ribbon(out, ox + px[i], oy + py[i], oz + pz[i], ox + px[i + 1], oy + py[i + 1], oz + pz[i + 1], 0.16f, color(0x9FD8FF, flicker * 0.7f, false));
            ribbon(out, ox + px[i], oy + py[i], oz + pz[i], ox + px[i + 1], oy + py[i + 1], oz + pz[i + 1], 0.06f, color(0xFFFFFF, flicker, false));
        }
        // two branches forking off
        for (int b = 0; b < 2; b++) {
            int at = 4 + r.nextInt(6);
            float bx = px[at], by = py[at], bz = pz[at];
            float dx = (r.nextFloat() - 0.5f) * 2, dz = (r.nextFloat() - 0.5f) * 2;
            for (int k = 0; k < 4; k++) {
                float nx = bx + dx * 0.35f + (r.nextFloat() - 0.5f) * 0.3f, ny = by - 0.45f, nz = bz + dz * 0.35f + (r.nextFloat() - 0.5f) * 0.3f;
                ribbon(out, ox + bx, oy + by, oz + bz, ox + nx, oy + ny, oz + nz, 0.05f, color(0xBFE6FF, flicker * (1 - k * 0.22f), false));
                bx = nx;
                by = ny;
                bz = nz;
            }
        }
    }

    static final float CHIP_BURST = 0.12f;
    private static final int CHIP_SEG = 14;
    private static final float CHIP_R = 1.7f / 16, CHIP_H = 0.19f / 16;

    /** One chip: two value faces (atlas cells 16-23) and the striped edge (24-31), turned by its tumble. */
    private static void chip(List<Quad> out, float cx, float cy, float cz, Chip c) {
        float s = Math.min(1, (c.life - c.age) * 3); // shrinks away at the end
        if (s <= 0.01f) return;
        float[] m = mul(mul(rx(c.rx), ry(c.ry)), rz(c.rz)); // the chip's axis is its local y, like a cylinder
        float r = CHIP_R * s, h = CHIP_H * s;
        int face = 16 + c.kind, edge = 24 + c.kind;
        float fu = (face % 8) / 8f + 1 / 16f, fv = (face / 8) / 4f + 1 / 8f;
        float eu = (edge % 8) / 8f, ev = (edge / 8) / 4f;
        float[] up = apply(m, 0, 1, 0);
        for (int k = 0; k < CHIP_SEG; k++) {
            float a0 = TAU * k / CHIP_SEG, a1 = TAU * (k + 1) / CHIP_SEG;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0), c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            for (int side = -1; side <= 1; side += 2) {
                // a face as a fan of triangles (each a quad with its last corner repeated)
                float[] p0 = apply(m, 0, side * h, 0), p1 = apply(m, c0 * r, side * h, s0 * r), p2 = apply(m, c1 * r, side * h, s1 * r);
                Quad q = solid(up[0] * side, up[1] * side, up[2] * side);
                corner(q, 0, cx + p0[0], cy + p0[1], cz + p0[2]);
                corner(q, 1, cx + p1[0], cy + p1[1], cz + p1[2]);
                corner(q, 2, cx + p2[0], cy + p2[1], cz + p2[2]);
                corner(q, 3, cx + p2[0], cy + p2[1], cz + p2[2]);
                float ru = 1 / 16f * 0.96f, rv = 1 / 8f * 0.96f;
                uv(q, 0, fu, fv);
                uv(q, 1, fu + c0 * ru, fv + s0 * rv * side);
                uv(q, 2, fu + c1 * ru, fv + s1 * rv * side);
                uv(q, 3, fu + c1 * ru, fv + s1 * rv * side);
                out.add(q);
            }
            float[] t0 = apply(m, c0 * r, h, s0 * r), t1 = apply(m, c1 * r, h, s1 * r), b0 = apply(m, c0 * r, -h, s0 * r), b1 = apply(m, c1 * r, -h, s1 * r);
            float[] n = apply(m, (c0 + c1) / 2, 0, (s0 + s1) / 2);
            Quad q = solid(n[0], n[1], n[2]);
            corner(q, 0, cx + b0[0], cy + b0[1], cz + b0[2]);
            corner(q, 1, cx + b1[0], cy + b1[1], cz + b1[2]);
            corner(q, 2, cx + t1[0], cy + t1[1], cz + t1[2]);
            corner(q, 3, cx + t0[0], cy + t0[1], cz + t0[2]);
            float u0 = eu + (k / (float) CHIP_SEG) / 8f, u1 = eu + ((k + 1) / (float) CHIP_SEG) / 8f;
            uv(q, 0, u0, ev + 1 / 4f);
            uv(q, 1, u1, ev + 1 / 4f);
            uv(q, 2, u1, ev);
            uv(q, 3, u0, ev);
            out.add(q);
        }
    }

    private static Quad solid(float nx, float ny, float nz) {
        Quad q = new Quad();
        q.layer = SOLID;
        q.nx = nx;
        q.ny = ny;
        q.nz = nz;
        for (int k = 0; k < 4; k++) q.color[k] = 0xFFFFFFFF;
        return q;
    }

    private static void uv(Quad q, int k, float u, float v) {
        q.uv[k * 2] = u;
        q.uv[k * 2 + 1] = v;
    }

    /** The shockwave: a pale ring racing out over the ground and fading. */
    private static void shockwave(List<Quad> out, float cx, float cy, float cz, float k) {
        float outer = (1 + k * 30) / 16f, inner = outer * 0.85f;
        int col = color(0xDADAE0, 0.6f * (1 - k) * (1 - k), true);
        float u = (WHITE % 8) / 8f + 1 / 16f, v = (WHITE / 8) / 4f + 1 / 8f;
        int seg = 40;
        for (int i = 0; i < seg; i++) {
            float a0 = TAU * i / seg, a1 = TAU * (i + 1) / seg;
            for (int face = 0; face < 2; face++) {
                // both windings: seen from above and from below
                Quad q = new Quad();
                q.layer = GLOW;
                float[][] p = {
                        {inner * (float) Math.cos(a0), inner * (float) Math.sin(a0)}, {outer * (float) Math.cos(a0), outer * (float) Math.sin(a0)},
                        {outer * (float) Math.cos(a1), outer * (float) Math.sin(a1)}, {inner * (float) Math.cos(a1), inner * (float) Math.sin(a1)}};
                for (int c = 0; c < 4; c++) {
                    float[] pt = p[face == 0 ? c : 3 - c];
                    corner(q, c, cx + pt[0], cy + 0.02f, cz + pt[1]);
                    uv(q, c, u, v);
                    q.color[c] = col;
                }
                out.add(q);
            }
        }
    }

    /** A segment as two crossed flat strips, so it shows from every side. */
    private static void ribbon(List<Quad> out, float x0, float y0, float z0, float x1, float y1, float z1, float w, int col) {
        for (int k = 0; k < 2; k++) {
            float dx = k == 0 ? w / 2 : 0, dz = k == 0 ? 0 : w / 2;
            Quad q = new Quad();
            q.layer = RAYS;
            corner(q, 0, x0 - dx, y0, z0 - dz);
            corner(q, 1, x0 + dx, y0, z0 + dz);
            corner(q, 2, x1 + dx, y1, z1 + dz);
            corner(q, 3, x1 - dx, y1, z1 - dz);
            for (int c = 0; c < 4; c++) q.color[c] = col;
            out.add(q);
        }
    }
}
