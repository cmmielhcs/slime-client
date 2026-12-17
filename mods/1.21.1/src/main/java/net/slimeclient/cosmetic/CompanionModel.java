package net.slimeclient.cosmetic;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * The companion models – a slime, dragons, a phoenix, an astral wisp and a black hole – built as
 * textured quads from boxes, planes, spheres and rings, animated by time. Pure maths (JOML only), so
 * the same file works on every Minecraft version and in the preview renderer. Units are pixels, Y up,
 * the companion faces -Z; {@link #build} returns the quads already scaled to blocks and flipped into
 * Minecraft's Y-down model space.
 *
 * <p>Texture atlas (128x128, 32 px cells): 0 main, 1 secondary, 2 accent, 3 eyes, 4 wing membrane,
 * 5 white (tinted particles), 6 alt, 7 dark; the bottom half is a ring strip (u = angle, v = radius).
 */
public final class CompanionModel {
    /** One textured quad: 4 corners (x, y, z), their UVs, an ARGB tint, full-bright flag and normal. */
    public static final class Quad {
        public final float[] pos = new float[12];
        public final float[] uv = new float[8];
        public int color = 0xFFFFFFFF;
        public boolean bright;
        public float nx, ny = 1, nz;
    }

    /** Where the companion goes: on (or hovering just above) the shoulder, or flying beside the head. */
    public static boolean onShoulder(String kind) {
        return "slime".equals(kind) || "gem".equals(kind) || "slots".equals(kind) || "angel".equals(kind);
    }

    /**
     * When the local player's slot machine last hit the jackpot (System.currentTimeMillis), set on every
     * kill; the model pulls the lever, spins the reels and sprays coins for a moment after it.
     */
    public static volatile long slotSpinAt = 0;

    /** Sideways distance from the body centre, in pixels. */
    public static float sideOffset(String kind) {
        return switch (kind) {
            case "slime" -> 6f;
            case "gem", "slots" -> 6.5f;
            case "angel" -> 6f;
            case "triangle" -> 13f;
            case "blackhole" -> 25f;
            default -> 16f;
        };
    }

    private static final float TAU = (float) (Math.PI * 2);
    private final List<Quad> quads = new ArrayList<>();
    private final Deque<Matrix4f> stack = new ArrayDeque<>();
    private Matrix4f m = new Matrix4f();
    private final float t, move;
    private final boolean flying;
    private final int seed;

    private CompanionModel(float t, float move, boolean flying, int seed) {
        this.t = t;
        this.move = move;
        this.flying = flying;
        this.seed = seed;
    }

    /**
     * @param t      seconds (any running clock)
     * @param move   eased walking speed 0..1
     * @param flying the owner is flying or gliding (wings beat faster)
     * @param seed   per-player number so two players' companions don't move in sync
     */
    public static List<Quad> build(String kind, float t, float move, boolean flying, int seed) {
        CompanionModel c = new CompanionModel(t + (seed & 1023) * 0.37f, move, flying, seed);
        c.m.scale(1 / 16f, -1 / 16f, 1 / 16f); // pixels -> blocks, Y up -> Minecraft's Y down
        switch (kind) {
            case "slime" -> c.slime();
            case "dragon" -> c.dragon();
            case "phoenix" -> c.phoenix();
            case "wisp" -> c.wisp();
            case "blackhole" -> c.blackHole();
            case "gem" -> c.gem();
            case "slots" -> c.slots(slotSpinAt == 0 ? 99 : (System.currentTimeMillis() - slotSpinAt) / 1000f);
            case "angel" -> c.angel();
            case "triangle" -> c.trinity();
            default -> {}
        }
        return c.quads;
    }

    /**
     * The Chosen One's Trinity Shield in the vanilla shield model's space (pixels → blocks, front toward −z, after the
     * renderer's scale(1, −1, −1)): a golden triangle with the eye, a sunburst and a turning ring of runes.
     */
    public static List<Quad> trinityShield(float t) {
        CompanionModel c = new CompanionModel(t, 0, false, 7);
        c.m.scale(1 / 16f, -1 / 16f, 1 / 16f);
        c.trinityShield();
        return c.quads;
    }

    // ------------------------------------------------------------------ models
    private void slime() {
        float cycle = (t * 0.85f) % 1f;
        float hop = 0, squash = 1;
        if (cycle < 0.62f) {
            float k = cycle / 0.62f;
            hop = (float) Math.sin(k * Math.PI) * 3.4f;
            squash = 1 + 0.12f * (float) Math.sin(k * Math.PI * 2) * (1 - k);
        } else {
            float k = (cycle - 0.62f) / 0.38f;
            squash = 1 - 0.24f * (float) Math.sin(k * Math.PI);
        }
        float wide = (float) (1 / Math.sqrt(squash));
        push();
        scale(0.9f);
        m.rotateY(rad((float) Math.sin(t * 0.7f) * 18));
        m.translate(0, hop, 0);
        m.scale(wide, squash, wide);
        box(0, 2.2f, 0, 3.4f, 3.4f, 3.4f, 1, 0xFFFFFFFF, false);   // inner core
        box(-1.3f, 3.8f, -3.05f, 1.1f, 1.2f, 0.2f, 3, 0xFFFFFFFF, false);
        box(1.3f, 3.8f, -3.05f, 1.1f, 1.2f, 0.2f, 3, 0xFFFFFFFF, false);
        box(0.7f, 1.9f, -3.05f, 0.9f, 0.5f, 0.2f, 7, 0xFFFFFFFF, false);
        box(0, 3, 0, 6, 6, 6, 0, 0xFFFFFFFF, false);                // translucent outer jelly
        pop();
    }

    private void dragon() {
        float beat = flying ? 9.5f : 5.5f + move * 2;
        float flapAmp = flying ? 42 : 30;
        push();
        scale(0.8f);
        m.translate(0, (float) Math.sin(t * 2.2f) * 1.3f, 0);
        m.rotateX(rad((float) Math.sin(t * 2.2f + 0.8f) * 4));
        box(0, 0, 0, 4.4f, 3.6f, 7, 0, 0xFFFFFFFF, false);              // body
        box(0, -1.9f, 0.2f, 3.2f, 0.6f, 5.6f, 1, 0xFFFFFFFF, false);     // belly
        for (int i = -1; i <= 1; i++) box(0, 2.2f, i * 2.1f, 0.8f, 1.3f, 1, 2, 0xFFFFFFFF, false);
        // neck and head
        push();
        m.translate(0, 1, -3.4f);
        m.rotateX(rad(34 + (float) Math.sin(t * 1.6f) * 5));
        box(0, 0, -1.6f, 2.4f, 2.4f, 3.4f, 0, 0xFFFFFFFF, false);
        m.translate(0, 0.4f, -3.4f);
        m.rotateX(rad(-38 + (float) Math.sin(t * 1.6f + 1) * 6));
        box(0, 0.4f, -1.4f, 3.2f, 2.8f, 3.4f, 0, 0xFFFFFFFF, false);    // skull
        box(0, -0.25f, -3.8f, 2.2f, 1.6f, 2.2f, 6, 0xFFFFFFFF, false);  // snout
        box(-1.63f, 0.9f, -2.3f, 0.25f, 0.75f, 0.9f, 3, 0xFFFFFFFF, true);
        box(1.63f, 0.9f, -2.3f, 0.25f, 0.75f, 0.9f, 3, 0xFFFFFFFF, true);
        for (int s = -1; s <= 1; s += 2) {
            push();
            m.translate(s * 1, 1.7f, -0.4f);
            m.rotateX(rad(-32));
            box(0, 0, 1.1f, 0.6f, 0.6f, 2.4f, 2, 0xFFFFFFFF, false);    // horn
            pop();
        }
        pop();
        // tail
        push();
        m.translate(0, 0.2f, 3.4f);
        for (int i = 0; i < 4; i++) {
            m.rotateY(rad((float) Math.sin(t * 2.6f - i * 0.8f) * (11 + move * 6)));
            m.rotateX(rad(-6 + (float) Math.sin(t * 2.2f - i * 0.7f) * 4));
            float len = 2.4f;
            box(0, 0, len / 2, 2.6f - 0.5f * i, 2.2f - 0.45f * i, len, 0, 0xFFFFFFFF, false);
            m.translate(0, 0, len);
        }
        box(0, 0, 0.8f, 0.6f, 1.6f, 1.6f, 2, 0xFFFFFFFF, false);
        pop();
        // wings
        for (int s = -1; s <= 1; s += 2) {
            float flap = (float) Math.sin(t * beat) * flapAmp;
            push();
            m.translate(s * 2.1f, 1.5f, -0.6f);
            m.rotateZ(rad(s * (flap + 12)));
            box(s * 3, 0, -1.6f, 6, 0.5f, 0.5f, 7, 0xFFFFFFFF, false);   // leading bone
            plane(0, 0, -1.5f, s * 6, 0, -1.9f, s * 6, 0, 2.6f, 0, 0, 3, 4, 0, 0, 0.5f, 1, 0xFFFFFFFF, false);
            m.translate(s * 6, 0, 0);
            m.rotateZ(rad(s * flap * 0.55f));
            box(s * 2.6f, 0, -1.5f, 5.2f, 0.4f, 0.4f, 7, 0xFFFFFFFF, false);
            plane(0, 0, -1.9f, s * 5.4f, 0, -1.2f, s * 4.4f, 0, 1.4f, 0, 0, 2.6f, 4, 0.5f, 0, 1, 1, 0xFFFFFFFF, false);
            pop();
        }
        pop();
    }

    private void phoenix() {
        float beat = flying ? 10 : 6.5f;
        push();
        scale(0.8f);
        m.translate(0, (float) Math.sin(t * 2.5f) * 1.4f, 0);
        box(0, 0, 0, 3.2f, 3.2f, 5, 0, 0xFFFFFFFF, true);                 // body
        box(0, -0.9f, -1.2f, 2.6f, 1.6f, 2.4f, 1, 0xFFFFFFFF, true);      // chest
        push();
        m.translate(0, 1.9f, -2.6f);
        m.rotateX(rad((float) Math.sin(t * 2f) * 6));
        box(0, 0.4f, -0.6f, 2.4f, 2.4f, 2.4f, 0, 0xFFFFFFFF, true);      // head
        box(0, 0.1f, -2.4f, 0.9f, 0.8f, 1.4f, 2, 0xFFFFFFFF, true);      // beak
        box(-1.22f, 0.8f, -1.2f, 0.2f, 0.6f, 0.6f, 3, 0xFFFFFFFF, true);
        box(1.22f, 0.8f, -1.2f, 0.2f, 0.6f, 0.6f, 3, 0xFFFFFFFF, true);
        for (int i = 0; i < 3; i++) {                                     // crest feathers
            push();
            m.translate(0, 1.6f, 0.2f - i * 0.6f);
            m.rotateX(rad(-25 - i * 12 + (float) Math.sin(t * 3 + i) * 6));
            plane(0, 0, 0, 0, 2.6f - i * 0.4f, 0, 0, 2.6f - i * 0.4f, 1.2f, 0, 0, 1.2f, 4, 0, 0, 1, 1, 0xFFFFFFFF, true);
            pop();
        }
        pop();
        // fanned tail feathers
        for (int i = -1; i <= 1; i++) {
            push();
            m.translate(0, 0.3f, 2.4f);
            m.rotateY(rad(i * 22 + (float) Math.sin(t * 2.4f + i) * 8));
            m.rotateX(rad(-12 + (float) Math.sin(t * 2.4f + i * 0.7f) * 6));
            plane(-0.9f, 0, 0, 0.9f, 0, 0, 1.4f, 0, 7, -1.4f, 0, 7, 4, 0, 0, 1, 1, 0xFFFFFFFF, true);
            pop();
        }
        for (int s = -1; s <= 1; s += 2) {
            float flap = (float) Math.sin(t * beat) * 46;
            push();
            m.translate(s * 1.6f, 1.1f, -0.4f);
            m.rotateZ(rad(s * (flap + 8)));
            plane(0, 0, -1.6f, s * 6.5f, 0, -2.4f, s * 6.5f, 0, 2.2f, 0, 0, 2.6f, 4, 0, 0, 0.5f, 1, 0xFFFFFFFF, true);
            m.translate(s * 6.5f, 0, 0);
            m.rotateZ(rad(s * flap * 0.6f));
            plane(0, 0, -2.4f, s * 6, 0, -0.6f, s * 7, 0, 1.6f, 0, 0, 2.2f, 4, 0.5f, 0, 1, 1, 0xFFFFFFFF, true);
            pop();
        }
        // flames trailing off the body
        for (int k = 0; k < 18; k++) {
            float age = frac(t * 0.9f + k / 18f);
            float ox = (hash(k, 1) - 0.5f) * 3, oz = 1.5f + hash(k, 2) * 2;
            float size = 0.9f * (1 - age) + 0.2f;
            int col = lerpColor(lerpColor(0xFFFFF1A8, 0xFFFF7A1A, Math.min(1, age * 1.6f)), 0xFF8A1505, Math.max(0, age * 1.6f - 0.6f));
            col = withAlpha(col, 1 - age);
            cube(ox * (1 - age * 0.5f), -0.5f + age * 4.5f, oz + age * 5, size, col);
        }
        pop();
    }

    private void wisp() {
        push();
        scale(0.85f);
        m.translate(0, (float) Math.sin(t * 1.9f) * 1.6f, 0);
        m.rotateY(rad((float) Math.sin(t * 0.8f) * 14));
        sphere(2.5f, 7, 12, 0, 0xFFFFFFFF, true);                     // nebula orb
        sphere(3.3f, 6, 12, 0, 0x55FFFFFF, true);                     // soft halo
        box(-0.9f, 0.5f, -2.35f, 0.7f, 0.9f, 0.2f, 3, 0xFFFFFFFF, true);
        box(0.9f, 0.5f, -2.35f, 0.7f, 0.9f, 0.2f, 3, 0xFFFFFFFF, true);
        // three ribbon tails flowing behind
        for (int r = 0; r < 3; r++) {
            float a = r * TAU / 3 + t * 0.6f;
            float bx = (float) Math.cos(a) * 1.1f, by = (float) Math.sin(a) * 1.1f;
            float px = bx, py = by, pz = 1.8f, w0 = 1.2f;
            for (int j = 1; j <= 6; j++) {
                float z = 1.8f + j * 1.5f;
                float x = bx * (1 + j * 0.25f) + (float) Math.sin(t * 3 - j * 0.75f + r * 2.1f) * j * 0.38f;
                float y = by * (1 + j * 0.25f) + (float) Math.cos(t * 2.6f - j * 0.7f + r * 1.7f) * j * 0.32f;
                float w1 = 1.2f * (1 - j / 7f);
                float v0 = (j - 1) / 6f, v1 = j / 6f;
                plane(px - w0, py, pz, px + w0, py, pz, x + w1, y, z, x - w1, y, z, 4, 0, v0, 1, v1, withAlpha(0xFFFFFFFF, 1 - j / 7f), true);
                px = x;
                py = y;
                pz = z;
                w0 = w1;
            }
        }
        // stars orbiting on three tilted paths
        for (int k = 0; k < 12; k++) {
            int lane = k % 3;
            float a = t * (1.2f + lane * 0.35f) + k * 2.1f;
            push();
            m.rotateZ(rad(lane * 55 - 30));
            float twinkle = 0.55f + 0.45f * (float) Math.sin(t * 6 + k * 1.7f);
            int col = lane == 0 ? 0xFFFFFFFF : lane == 1 ? 0xFFFF8AE6 : 0xFF9FE9FF;
            cube((float) Math.cos(a) * 5, 0, (float) Math.sin(a) * 5, 0.45f + 0.3f * twinkle, withAlpha(col, twinkle));
            pop();
        }
        pop();
    }

    private void blackHole() {
        push();
        scale(1.05f);
        m.translate(0, (float) Math.sin(t * 1.2f) * 1.1f, 0);
        // a heartbeat: every few seconds the hole "feeds" – everything flares and a shockwave rolls out
        float beatT = frac(t / 2.8f), beat = (float) Math.exp(-beatT * 9);
        sphere(3f, 10, 18, 7, 0xFF000000, true);                      // event horizon
        // glowing photon sphere and a soft violet halo around the darkness
        sphere(3.35f, 8, 16, 5, withAlpha(0xFFB03CFF, 0.06f + 0.2f * beat), true);
        sphere(4.3f, 7, 14, 5, withAlpha(0xFF5A1FA0, 0.035f + 0.07f * beat), true);
        // photon rings: light bent around the hole, three of them so it reads from every side
        float pulse = 0.75f + 0.25f * (float) Math.sin(t * 3) + 0.3f * beat;
        push();
        m.rotateY(t * 0.4f);
        ring(3.05f, 4.1f, 44, 0, withAlpha(0xFFFFE8C2, 0.85f * pulse));
        m.rotateY((float) Math.PI / 2);
        ring(3.05f, 4.1f, 44, 0.5f, withAlpha(0xFFFFE8C2, 0.85f * pulse));
        m.rotateX(rad(45));
        m.rotateZ(t * 0.7f);
        ring(3.1f, 3.7f, 44, 0.25f, withAlpha(0xFFFFFFFF, 0.6f * pulse));
        pop();
        // accretion disk, tilted, precessing slowly; the hot inner part spins much faster than the rim
        push();
        m.rotateX(rad(-90 + 17 + (float) Math.sin(t * 0.37f) * 4));
        m.rotateY(rad((float) Math.sin(t * 0.23f) * 6));
        m.rotateZ(rad((float) Math.sin(t * 0.5f) * 5));
        float spin = t * 0.9f;
        ring(3.4f, 10f, 64, spin / TAU, 0xFFFFFFFF);
        ring(3.3f, 5.6f, 48, spin / TAU * 2.6f, withAlpha(0xFFFFF1D6, 0.75f + 0.25f * beat)); // white-hot inner disk
        ring(3.2f, 13f, 64, -spin / TAU * 0.6f, 0x66FFFFFF);          // wide faint glow
        ring(9f, 16f, 64, spin / TAU * 0.35f, 0x30B03CFF);            // violet outskirts
        // shockwave: a bright ring racing outward after every heartbeat
        float sw = 3.5f + beatT * 15;
        ring(sw, sw + 1.2f + beatT * 2, 64, 0, withAlpha(0xFFFFE8C2, (1 - beatT) * 0.8f));
        // matter spiralling in, speeding up as it falls, each blob dragging a glowing tail
        for (int k = 0; k < 64; k++) {
            float age = frac(t * 0.32f + k / 64f);
            float fade = Math.min(1, age * 6) * Math.min(1, (1 - age) * 8);
            float wobble = (hash(k, 4) - 0.5f) * 0.8f;
            for (int tail = 0; tail < 3; tail++) {
                float ag = Math.max(0, age - tail * 0.018f);
                float r = 3.3f + 10.5f * (float) Math.pow(1 - ag, 1.25);
                float a = hash(k, 3) * TAU + ag * ag * TAU * 3 + spin;
                float heat = 1 - (r - 3.3f) / 10.5f;
                int col = lerpColor(lerpColor(0xFFB03CFF, 0xFFFF8A2A, Math.min(1, heat * 1.7f)), 0xFFFFFFFF, Math.max(0, heat * 2 - 1));
                cube((float) Math.cos(a) * r, (float) Math.sin(a) * r, wobble * (1 - heat),
                        (0.35f + 0.5f * heat) * (1 - tail * 0.28f), withAlpha(col, fade * (1 - tail * 0.35f)));
            }
        }
        pop();
        // debris on tilted orbits, stretched along their path as tides pull them apart
        for (int k = 0; k < 9; k++) {
            float life = frac(t * 0.11f + k / 9f), r = 15 - life * 11;
            push();
            m.rotateZ(rad(hash(k, 7) * 360));
            m.rotateX(rad(60 + hash(k, 8) * 60));
            m.rotateZ(hash(k, 9) * TAU + t * (0.4f + 6 / r));
            m.translate(r, 0, 0);
            m.rotateZ(t * 2 + k);
            float stretch = 1 + 3.5f * life * life;
            int col = withAlpha(lerpColor(0xFF3A2A4A, 0xFFFFB347, life * life), Math.min(1, (1 - life) * 6) * Math.min(1, life * 8 + 0.2f));
            box(0, 0, 0, 0.45f, 0.45f * stretch, 0.45f, 5, col, true);
            pop();
        }
        // stars falling in from every direction, smeared into streaks the closer they get
        for (int k = 0; k < 26; k++) {
            float age = frac(t * 0.42f + k * 0.618f);
            float th = hash(k, 11) * TAU, ph = (float) Math.acos(hash(k, 12) * 2 - 1);
            float dx = (float) (Math.sin(ph) * Math.cos(th)), dy = (float) Math.cos(ph), dz = (float) (Math.sin(ph) * Math.sin(th));
            float r = 3.2f + 13 * (1 - age) * (1 - age);
            int col = withAlpha(lerpColor(0xFFCFE8FF, 0xFFFFD08A, age), Math.min(1, age * 5) * Math.min(1, (1 - age) * 10));
            for (int s = 0; s < 3; s++) {
                float rr = r + s * (0.4f + 1.6f * age);
                cube(dx * rr, dy * rr, dz * rr, 0.28f * (1 - s * 0.25f), withAlpha(col, 1 - s * 0.3f));
            }
        }
        // relativistic jets out of both poles: a twisting helix around a pulsing core beam
        for (int k = 0; k < 34; k++) {
            float age = frac(t * 0.8f + k / 34f);
            float dir = k % 2 == 0 ? 1 : -1;
            float a = k * 2.4f + age * 9 + t * 3;
            float spread = 0.25f + age * 1.6f;
            int col = withAlpha(lerpColor(0xFFE9FBFF, 0xFF8A4DFF, age), 1 - age);
            cube((float) Math.cos(a) * spread, dir * (3.6f + age * 10.5f), (float) Math.sin(a) * spread, 0.7f * (1 - age) + 0.2f, col);
        }
        for (int dir = -1; dir <= 1; dir += 2) {
            float glow = 0.35f + 0.25f * (float) Math.sin(t * 7 + dir) + 0.4f * beat;
            box(0, dir * 8.5f, 0, 0.5f, 10, 0.5f, 5, withAlpha(0xFFDCE8FF, glow), true);
            box(0, dir * 7.5f, 0, 1.3f, 8, 1.3f, 5, withAlpha(0xFF8A4DFF, glow * 0.3f), true);
        }
        pop();
    }

    /**
     * Matrix Emerald: a cut Minecraft emerald – a long octagonal crystal with pointed ends – wearing the
     * Matrix code (animated cell 0), turning slowly about its own axis while it hovers above the shoulder.
     */
    private void gem() {
        push();
        m.translate(0, 7.5f + (float) Math.sin(t * 1.6f) * 0.7f, 0);
        m.rotateY(t * 0.8f);
        m.rotateZ(rad(12));
        int sides = 8;
        float r = 1.9f, half = 1.9f, tip = 3.4f;
        for (int i = 0; i < sides; i++) {
            float a0 = i * TAU / sides, a1 = (i + 1) * TAU / sides;
            float x0 = (float) Math.cos(a0) * r, z0 = (float) Math.sin(a0) * r, x1 = (float) Math.cos(a1) * r, z1 = (float) Math.sin(a1) * r;
            float fu0 = i / (float) sides, fu1 = (i + 1) / (float) sides;
            // the band, then a facet up to the top point and one down to the bottom point
            plane(x0, -half, z0, x1, -half, z1, x1, half, z1, x0, half, z0, 0, fu0, 0.3f, fu1, 0.7f, 0xFFFFFFFF, true);
            plane(x0, half, z0, x1, half, z1, 0, tip, 0, 0, tip, 0, 0, fu0, 0, fu1, 0.3f, 0xFFDFFFE6, true);
            plane(x1, -half, z1, x0, -half, z0, 0, -tip, 0, 0, -tip, 0, 0, fu0, 0.7f, fu1, 1, 0xFFB8F0C4, true);
        }
        pop();
        // green code trickling off it
        for (int k = 0; k < 12; k++) {
            float age = frac(t * 0.55f + k / 12f), a = hash(k, 5) * TAU, rr = 1.2f + hash(k, 6) * 2.2f;
            cube((float) Math.cos(a) * rr, 7.5f + 2 - age * 7, (float) Math.sin(a) * rr, 0.35f * (1 - age) + 0.1f,
                    withAlpha(k % 3 == 0 ? 0xFFD8FFE0 : 0xFF3DFF6E, Math.min(1, age * 6) * (1 - age)));
        }
    }

    /**
     * Slot Machine: a small cabinet hovering above the shoulder – three reels behind glass, a marquee of
     * chasing bulbs and a lever. {@code spin} seconds after a kill: the lever pulls, the reels spin and stop
     * one by one on 7-7-7, and coins spray out.
     */
    private void slots(float spin) {
        push();
        m.translate(0, 6.5f + (float) Math.sin(t * 1.5f) * 0.6f, 0);
        m.rotateY(rad((float) Math.sin(t * 0.6f) * 16));
        scale(0.72f);
        box(0, 0, 0, 6, 6.5f, 4, 0, 0xFFFFFFFF, false);          // red cabinet
        box(0, 3.6f, 0, 6.4f, 0.8f, 4.4f, 1, 0xFFFFFFFF, false);  // gold top
        box(0, -3.6f, 0, 6.6f, 0.8f, 4.6f, 1, 0xFFFFFFFF, false); // gold base
        box(0, 4.6f, -0.4f, 5.6f, 1.2f, 1.2f, 6, 0xFFFFFFFF, true); // marquee bulbs
        box(0, 0.6f, -2.05f, 5.2f, 2.8f, 0.1f, 7, 0xFFFFFFFF, false); // dark window
        // three reels: each shows one symbol of the strip (cell 4); while spinning they race through it
        for (int i = 0; i < 3; i++) {
            float stop = 0.8f + i * 0.35f, o;
            if (spin < stop) o = frac(spin * 7 + i * 0.37f) * 0.75f;      // spinning (a blur of symbols)
            else if (spin < 30) o = 0.25f;                                 // landed on 7
            else o = (i == 0 ? 0 : i == 1 ? 0.5f : 0.75f);                 // idle mix before the first kill
            float x = -1.7f + i * 1.7f;
            plane(x - 0.75f, -0.6f, -2.12f, x + 0.75f, -0.6f, -2.12f, x + 0.75f, 1.8f, -2.12f, x - 0.75f, 1.8f, -2.12f,
                    4, 0, o + 0.25f, 1, o, 0xFFFFFFFF, true);
        }
        box(0, -1.6f, -2.1f, 3.6f, 0.6f, 0.2f, 2, 0xFFFFFFFF, false); // coin tray
        // the lever on the right: pulled down right after a kill
        float pull = spin < 0.45f ? (float) Math.sin(spin / 0.45f * Math.PI) : 0;
        push();
        m.translate(3.3f, 0.8f, 0);
        m.rotateX(rad(-20 + pull * 75));
        box(0, 1.6f, 0, 0.35f, 3.2f, 0.35f, 2, 0xFFFFFFFF, false);
        box(0, 3.4f, 0, 1, 1, 1, 0, 0xFFFFFFFF, true);
        pop();
        pop();
        // jackpot: coins spraying out of the tray and tumbling down
        if (spin > 1.5f && spin < 3.2f) {
            float s = spin - 1.5f;
            for (int k = 0; k < 14; k++) {
                float vx = (hash(k, 21) - 0.5f) * 5, vz = -2 - hash(k, 22) * 3, vy = 4 + hash(k, 23) * 3;
                float x = vx * s, y = 5.4f + vy * s - 9 * s * s, z = vz * s * 0.6f;
                cube(x, y, z, 0.6f, withAlpha(0xFFFFC94D, Math.min(1, (1.7f - s) * 3)));
            }
        }
    }

    /**
     * Fallen Angel: a small hooded angel in a torn robe sitting on the shoulder, legs dangling, ashen skin and
     * cold glowing eyes, a cracked halo tilted over its head and two tattered, half-plucked wings that twitch.
     * Cells: 0 robe, 1 skin, 2 tarnished gold, 3 eye, 4 tattered feather, 5 white, 6 dark cloth, 7 black;
     * the bottom strip is the broken halo.
     */
    private void angel() {
        push();
        scale(0.78f);
        float breathe = (float) Math.sin(t * 1.7f);
        m.translate(0, 0.15f * breathe, 0);
        m.rotateY(rad((float) Math.sin(t * 0.45f) * 10));
        // legs over the front edge of the shoulder, swinging slowly out of step
        for (int s = -1; s <= 1; s += 2) {
            push();
            m.translate(s * 0.8f, 1.1f, -1.3f);
            m.rotateX(rad(-12 + (float) Math.sin(t * 1.3f + (s > 0 ? 0 : 1.9f)) * 16));
            box(0, -1.4f, 0, 0.95f, 2.8f, 0.95f, 6, 0xFFFFFFFF, false);
            box(0, -2.95f, -0.15f, 0.9f, 0.5f, 1.2f, 1, 0xFFFFFFFF, false);    // bare feet
            pop();
        }
        box(0, 1.1f, 0, 3.4f, 1.6f, 3.2f, 0, 0xFFFFFFFF, false);               // robe lap
        push();
        m.translate(0, 1.9f, 0.1f);
        m.rotateX(rad(6 + breathe * 2));
        box(0, 1.7f, 0, 3, 3.4f, 2.1f, 0, 0xFFFFFFFF, false);                  // torso
        box(0, 3.35f, 0, 3.3f, 0.5f, 2.3f, 6, 0xFFFFFFFF, false);              // collar
        // arms resting on the knees
        for (int s = -1; s <= 1; s += 2) {
            push();
            m.translate(s * 1.85f, 3.1f, 0);
            m.rotateX(rad(-38 + (float) Math.sin(t * 0.9f + s) * 3));
            m.rotateZ(rad(s * 6));
            box(0, -1.25f, 0, 0.8f, 2.5f, 0.8f, 0, 0xFFFFFFFF, false);
            box(0, -2.7f, 0, 0.7f, 0.5f, 0.7f, 1, 0xFFFFFFFF, false);         // hands
            pop();
        }
        // head, bowed a little, looking around now and then
        push();
        m.translate(0, 3.6f, 0);
        m.rotateX(rad(10 + (float) Math.sin(t * 0.6f) * 5));
        m.rotateY(rad((float) Math.sin(t * 0.33f) * 22));
        box(0, 1.35f, 0, 2.5f, 2.5f, 2.5f, 1, 0xFFFFFFFF, false);
        box(0, 1.7f, 0.2f, 2.9f, 2.4f, 2.6f, 6, 0xFFFFFFFF, false);            // ragged hood
        float blink = frac(t / 4.7f) > 0.96f ? 0.15f : 1;
        box(-0.55f, 1.35f, -1.27f, 0.5f, 0.45f * blink, 0.1f, 3, 0xFFFFFFFF, true);
        box(0.55f, 1.35f, -1.27f, 0.5f, 0.45f * blink, 0.1f, 3, 0xFFFFFFFF, true);
        // the cracked halo: a tilted ring with two pieces missing, bobbing above the hood
        push();
        m.translate(0.3f, 3.7f + (float) Math.sin(t * 1.9f) * 0.25f, 0.3f);
        m.rotateX(rad(-90 + 14));
        m.rotateY(rad(9));
        m.rotateZ(t * 0.35f);
        ring(1.55f, 2.15f, 22, 0, 0xFFFFFFFF);
        pop();
        // a broken-off shard drifting beside it
        push();
        m.translate(2.4f, 3.2f + (float) Math.sin(t * 1.4f + 1) * 0.35f, -0.2f);
        m.rotateZ(rad(40 + (float) Math.sin(t * 0.8f) * 25));
        box(0, 0, 0, 0.9f, 0.3f, 0.3f, 2, 0xFFFFFFFF, false);
        pop();
        pop();
        // tattered wings: feathers missing, torn edges, folded down along the back and twitching
        for (int s = -1; s <= 1; s += 2) {
            push();
            m.translate(s * 0.9f, 3.1f, 1.1f);
            float twitch = (float) Math.sin(t * 1.1f + s) * 5 + (frac(t / 3.3f + (s > 0 ? 0 : 0.5f)) > 0.93f ? 18 : 0);
            m.rotateY(rad(s * (28 + twitch * 0.6f)));
            m.rotateZ(rad(s * (12 + twitch)));
            m.rotateX(rad(18));
            // the bony arm of the wing
            box(s * 2.2f, 0.4f, 0, 4.4f, 0.55f, 0.55f, 6, 0xFFFFFFFF, false);
            for (int i = 0; i < 7; i++) {
                if (i == 2 || (s > 0 && i == 5)) continue;                     // plucked
                float x = s * (0.4f + i * 0.68f), len = 3.2f + i * 0.55f - (i % 3 == 1 ? 1.1f : 0);
                push();
                m.translate(x, 0.5f, 0.05f * i);
                m.rotateZ(rad(s * (6 + i * 5) + (float) Math.sin(t * 1.6f - i * 0.5f) * 2));
                plane(-0.65f, 0, 0, 0.65f, 0, 0, 0.65f, -len, 0, -0.65f, -len, 0, 4, 0, 0, 1, 1, 0xFFFFFFFF, false);
                pop();
            }
            pop();
        }
        pop();
        // ash and grey down falling off the wings
        for (int k = 0; k < 7; k++) {
            float age = frac(t * 0.28f + k / 7f);
            float x = (hash(k, 31) - 0.5f) * 6, z = 1.5f + hash(k, 32) * 2.5f;
            cube(x + (float) Math.sin(age * 9 + k) * 0.6f, 5.5f - age * 9, z, 0.35f,
                    withAlpha(k % 2 == 0 ? 0xFF9A9FAE : 0xFF4A4C55, Math.min(1, age * 5) * (1 - age)));
        }
        pop();
    }

    /** Equilateral triangle (pointing up) of circumradius r in the XY plane at depth z. */
    private void tri(float r, float z, int cell, int color, boolean bright, boolean front) {
        float[] p = triPoints(r);
        if (front) plane(p[0], p[1], z, p[4], p[5], z, p[2], p[3], z, p[2], p[3], z, cell, 0.5f, 0, 1, 1, color, bright);
        else plane(p[0], p[1], z, p[2], p[3], z, p[4], p[5], z, p[4], p[5], z, cell, 0.5f, 0, 1, 1, color, bright);
    }

    private static float[] triPoints(float r) {
        float[] p = new float[6];
        for (int i = 0; i < 3; i++) {
            float a = (float) Math.PI / 2 + i * TAU / 3;
            p[i * 2] = (float) Math.cos(a) * r;
            p[i * 2 + 1] = (float) Math.sin(a) * r;
        }
        return p;
    }

    /** The three edges of a triangle as bars (gold rims). */
    private void triRim(float r, float z, float bar, float depth, int cell, int color, boolean bright) {
        float[] p = triPoints(r);
        for (int i = 0; i < 3; i++) {
            float ax = p[i * 2], ay = p[i * 2 + 1], bx = p[(i + 1) % 3 * 2], by = p[(i + 1) % 3 * 2 + 1];
            float len = (float) Math.hypot(bx - ax, by - ay);
            push();
            m.translate((ax + bx) / 2, (ay + by) / 2, z);
            m.rotateZ((float) Math.atan2(by - ay, bx - ax));
            box(0, 0, 0, len + bar * 0.9f, bar, depth, cell, color, bright);
            pop();
        }
    }

    /**
     * The Trinity: a golden triangle with the all-seeing eye, hovering above the shoulder and turning slowly;
     * a counter-turning inner triangle, rings of runes, a soft sunburst, motes on three orbits and sparks of light.
     * Cells (chosen_fx): 0 engraved gold, 1 marble, 2 bright gold, 3 eye, 4 ray, 5 white, 6 pale gold, 7 deep gold.
     */
    private void trinity() {
        push();
        m.translate(0, 2.5f + (float) Math.sin(t * 1.4f) * 1.3f, 0);
        float pulse = 0.75f + 0.25f * (float) Math.sin(t * 2.6f);
        // soft glow and the sunburst behind everything (always facing out of the triangle's plane)
        push();
        m.rotateY(t * 0.55f);
        sphere(4.6f, 6, 12, 6, withAlpha(0xFFFFE9A8, 0.07f + 0.05f * pulse), true);
        for (int i = 0; i < 12; i++) {
            push();
            m.rotateZ(i * TAU / 12 + t * 0.25f);
            float len = (i % 2 == 0 ? 7.5f : 5.5f) * (0.85f + 0.15f * (float) Math.sin(t * 3 + i));
            plane(-0.45f, 1.2f, 0.4f, 0.45f, 1.2f, 0.4f, 0.1f, 1.2f + len, 0.4f, -0.1f, 1.2f + len, 0.4f, 4, 0, 0, 1, 1,
                    withAlpha(0xFFFFF3C4, 0.55f * pulse), true);
            plane(0.45f, 1.2f, 0.4f, -0.45f, 1.2f, 0.4f, -0.1f, 1.2f + len, 0.4f, 0.1f, 1.2f + len, 0.4f, 4, 0, 0, 1, 1,
                    withAlpha(0xFFFFF3C4, 0.55f * pulse), true);
            pop();
        }
        // the triangle itself: marble faces, a thick engraved gold rim, the eye on both sides
        float wob = (float) Math.sin(t * 0.9f) * 0.08f;
        m.rotateX(wob);
        tri(3.6f, -0.35f, 1, 0xFFFFFFFF, true, true);
        tri(3.6f, 0.35f, 1, 0xFFFFFFFF, true, false);
        triRim(3.6f, 0, 0.75f, 1.0f, 0, 0xFFFFFFFF, true);
        float open = frac(t / 5.3f) > 0.97f ? 0.2f : 1;
        box(0, -0.25f, -0.42f, 2.4f, 1.4f * open, 0.05f, 3, 0xFFFFFFFF, true);
        push();
        m.rotateY((float) Math.PI);
        box(0, -0.25f, -0.42f, 2.4f, 1.4f * open, 0.05f, 3, 0xFFFFFFFF, true);
        pop();
        // gems on the three corners
        float[] p = triPoints(3.6f);
        for (int i = 0; i < 3; i++) {
            push();
            m.translate(p[i * 2], p[i * 2 + 1], 0);
            m.rotateZ(t * 1.5f + i);
            box(0, 0, 0, 0.9f, 0.9f, 0.9f, 2, 0xFFFFFFFF, true);
            pop();
        }
        // an inner triangle of light turning the other way
        push();
        m.rotateZ(-t * 0.9f);
        triRim(5.2f, 0, 0.3f, 0.3f, 2, withAlpha(0xFFFFFFFF, 0.85f), true);
        pop();
        pop();
        // rune rings on two tilted planes, turning
        push();
        m.rotateX(rad(70));
        m.rotateZ(t * 0.6f);
        ring(5.9f, 7.0f, 40, 0, withAlpha(0xFFFFFFFF, 0.85f));
        pop();
        push();
        m.rotateY(t * 0.3f);
        m.rotateX(rad(-25));
        m.rotateZ(-t * 0.45f);
        ring(7.4f, 8.0f, 44, 0.3f, withAlpha(0xFFFFFFFF, 0.45f + 0.2f * pulse));
        pop();
        // motes on three orbits
        for (int k = 0; k < 15; k++) {
            int lane = k % 3;
            float a = t * (1.0f + lane * 0.3f) + k * 2.2f;
            push();
            m.rotateZ(rad(lane * 60 - 60));
            m.rotateX(rad(lane * 35 + 20));
            float tw = 0.5f + 0.5f * (float) Math.sin(t * 5 + k * 1.9f);
            cube((float) Math.cos(a) * 6.5f, 0, (float) Math.sin(a) * 6.5f, 0.4f + 0.3f * tw, withAlpha(lane == 1 ? 0xFFFFFFFF : 0xFFFFD65C, 0.5f + 0.5f * tw));
            pop();
        }
        // sparks of light drifting up out of it
        for (int k = 0; k < 10; k++) {
            float age = frac(t * 0.5f + k / 10f), a = hash(k, 41) * TAU, rr = hash(k, 42) * 3.5f;
            cube((float) Math.cos(a) * rr, -2 + age * 9, (float) Math.sin(a) * rr, 0.45f * (1 - age) + 0.1f,
                    withAlpha(k % 3 == 0 ? 0xFFFFFFFF : 0xFFFFE08A, Math.min(1, age * 5) * (1 - age)));
        }
        pop();
    }

    /** See {@link #trinityShield(float)}. */
    private void trinityShield() {
        float pulse = 0.75f + 0.25f * (float) Math.sin(t * 2.4f);
        // the grip behind the plate (where the vanilla handle is)
        box(0, 0, 2, 2, 6, 6, 7, 0xFFFFFFFF, false);
        push();
        m.translate(0, 1.2f, 0);
        // sunburst behind the triangle, turning slowly
        push();
        m.translate(0, -1.2f, -0.6f);
        for (int i = 0; i < 16; i++) {
            push();
            m.rotateZ(i * TAU / 16 + t * 0.2f);
            float len = (i % 2 == 0 ? 8.5f : 6f) * (0.85f + 0.15f * (float) Math.sin(t * 2.7f + i * 1.3f));
            plane(0.6f, 6, 0, -0.6f, 6, 0, -0.15f, 6 + len, 0, 0.15f, 6 + len, 0, 4, 0, 0, 1, 1, withAlpha(0xFFFFF3C4, 0.6f * pulse), true);
            pop();
        }
        // ring of runes around it
        m.rotateZ(t * 0.35f);
        ring(10.6f, 12.2f, 56, 0, withAlpha(0xFFFFFFFF, 0.9f));
        m.rotateZ(-t * 0.8f);
        ring(12.8f, 13.3f, 56, 0.5f, withAlpha(0xFFFFFFFF, 0.4f + 0.3f * pulse));
        pop();
        // the plate: marble front, engraved gold back, deep gold sides
        float r = 11.5f;
        m.translate(0, -2.6f, 0);
        tri(r, -2, 1, 0xFFFFFFFF, true, true);
        tri(r, -1, 0, 0xFFFFFFFF, false, false);
        float[] p = triPoints(r);
        for (int i = 0; i < 3; i++) {
            float ax = p[i * 2], ay = p[i * 2 + 1], bx = p[(i + 1) % 3 * 2], by = p[(i + 1) % 3 * 2 + 1];
            plane(ax, ay, -2, bx, by, -2, bx, by, -1, ax, ay, -1, 7, 0, 0, 1, 1, 0xFFFFFFFF, false);
        }
        // thick golden rim and an engraved inner border
        triRim(r, -2.2f, 1.5f, 1.3f, 2, 0xFFFFFFFF, true);
        triRim(r * 0.7f, -2.1f, 0.5f, 0.3f, 0, 0xFFFFFFFF, true);
        // the eye, and rays fanning out of it across the marble
        float open = frac(t / 6.1f) > 0.97f ? 0.15f : 1;
        box(0, -0.6f, -2.35f, 5.4f, 3.2f * open, 0.1f, 3, 0xFFFFFFFF, true);
        for (int i = 0; i < 9; i++) {
            push();
            m.translate(0, -0.6f, -2.3f);
            m.rotateZ(rad(-80 + i * 20));
            float len = 4.2f + 0.8f * (float) Math.sin(t * 3 + i);
            plane(-0.3f, 2.2f, 0, 0.3f, 2.2f, 0, 0.1f, 2.2f + len, 0, -0.1f, 2.2f + len, 0, 4, 0, 0, 1, 1, withAlpha(0xFFFFE7A0, 0.75f * pulse), true);
            pop();
        }
        // gems on the corners
        for (int i = 0; i < 3; i++) {
            push();
            m.translate(p[i * 2], p[i * 2 + 1], -2.4f);
            m.rotateZ(t * 1.2f + i * 2);
            box(0, 0, 0, 1.9f, 1.9f, 1.2f, 2, 0xFFFFFFFF, true);
            pop();
        }
        // a little triangle of light floating over the top corner
        push();
        m.translate(0, r + 2.6f + (float) Math.sin(t * 2) * 0.6f, -2);
        m.rotateY(t * 1.3f);
        tri(1.6f, 0, 2, 0xFFFFFFFF, true, true);
        tri(1.6f, 0, 2, 0xFFFFFFFF, true, false);
        pop();
        // motes circling the shield and sparks rising off it
        for (int k = 0; k < 16; k++) {
            int lane = k % 2;
            float a = t * (0.9f + lane * 0.5f) + k * 1.7f, rr = lane == 0 ? 13.5f : 9.5f;
            float tw = 0.5f + 0.5f * (float) Math.sin(t * 6 + k * 2.3f);
            cube((float) Math.cos(a) * rr, (float) Math.sin(a) * rr, -2.6f + (float) Math.sin(a * 2) * 1.2f, 0.5f + 0.4f * tw,
                    withAlpha(lane == 0 ? 0xFFFFD65C : 0xFFFFFFFF, 0.45f + 0.55f * tw));
        }
        for (int k = 0; k < 14; k++) {
            float age = frac(t * 0.45f + k / 14f), x = (hash(k, 51) - 0.5f) * 18;
            cube(x * (1 - age * 0.3f), -8 + age * 22, -2.8f - hash(k, 52) * 2, 0.55f * (1 - age) + 0.15f,
                    withAlpha(k % 3 == 0 ? 0xFFFFFFFF : 0xFFFFE08A, Math.min(1, age * 4) * (1 - age)));
        }
        pop();
    }

    // ------------------------------------------------------------------ primitives
    private void push() {
        stack.push(new Matrix4f(m));
    }

    private void pop() {
        m = stack.pop();
    }

    private void scale(float s) {
        m.scale(s);
    }

    private static float rad(float deg) {
        return (float) Math.toRadians(deg);
    }

    private static float frac(float v) {
        return v - (float) Math.floor(v);
    }

    /** Stable pseudo-random 0..1 for particle k. */
    private float hash(int k, int salt) {
        int h = k * 374761393 + salt * 668265263 + seed * 1274126177;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0xFFFFFF) / (float) 0xFFFFFF;
    }

    static int withAlpha(int argb, float a) {
        int al = Math.round(((argb >>> 24) & 0xFF) * Math.max(0, Math.min(1, a)));
        return (al << 24) | (argb & 0xFFFFFF);
    }

    static int lerpColor(int a, int b, float f) {
        f = Math.max(0, Math.min(1, f));
        int r = 0;
        for (int s = 0; s < 32; s += 8) {
            int ca = (a >>> s) & 0xFF, cb = (b >>> s) & 0xFF;
            r |= Math.round(ca + (cb - ca) * f) << s;
        }
        return r;
    }

    private static float[] cellUV(int cell) {
        float c = 32 / 128f, in = 0.6f / 128f;
        float u = (cell % 4) * c, v = (cell / 4) * c;
        return new float[]{u + in, v + in, u + c - in, v + c - in};
    }

    private final Vector3f tmp = new Vector3f();

    private void emit(float[] xyz, float[] uv, int color, boolean bright, float nx, float ny, float nz) {
        Quad q = new Quad();
        for (int i = 0; i < 4; i++) {
            m.transformPosition(xyz[i * 3], xyz[i * 3 + 1], xyz[i * 3 + 2], tmp);
            q.pos[i * 3] = tmp.x;
            q.pos[i * 3 + 1] = tmp.y;
            q.pos[i * 3 + 2] = tmp.z;
        }
        System.arraycopy(uv, 0, q.uv, 0, 8);
        Matrix3f n = m.normal(new Matrix3f());
        n.transform(tmp.set(nx, ny, nz));
        if (tmp.lengthSquared() > 0) tmp.normalize();
        q.nx = tmp.x;
        q.ny = tmp.y;
        q.nz = tmp.z;
        q.color = color;
        q.bright = bright;
        quads.add(q);
    }

    /** Axis-aligned box around (x, y, z); every face shows the whole cell. */
    private void box(float x, float y, float z, float w, float h, float d, int cell, int color, boolean bright) {
        float[] c = cellUV(cell);
        float x0 = x - w / 2, x1 = x + w / 2, y0 = y - h / 2, y1 = y + h / 2, z0 = z - d / 2, z1 = z + d / 2;
        float[] uv = {c[0], c[3], c[2], c[3], c[2], c[1], c[0], c[1]};
        emit(new float[]{x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0}, uv, color, bright, 0, 0, -1); // front (-Z)
        emit(new float[]{x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1}, uv, color, bright, 0, 0, 1);  // back
        emit(new float[]{x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0}, uv, color, bright, -1, 0, 0);
        emit(new float[]{x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1}, uv, color, bright, 1, 0, 0);
        emit(new float[]{x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0}, uv, color, bright, 0, 1, 0);  // top
        emit(new float[]{x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1}, uv, color, bright, 0, -1, 0);
    }

    /** Tiny tinted cube for particles (white cell, coloured by vertex colour). */
    private void cube(float x, float y, float z, float size, int color) {
        if ((color >>> 24) < 4) return;
        box(x, y, z, size, size, size, 5, color, true);
    }

    /** Free quad a-b-c-d with the cell sub-rectangle (fu0, fv0)-(fu1, fv1), fractions of the cell. */
    private void plane(float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz,
                       float dx, float dy, float dz, int cell, float fu0, float fv0, float fu1, float fv1, int color, boolean bright) {
        float[] c = cellUV(cell);
        float u0 = c[0] + (c[2] - c[0]) * fu0, u1 = c[0] + (c[2] - c[0]) * fu1;
        float v0 = c[1] + (c[3] - c[1]) * fv0, v1 = c[1] + (c[3] - c[1]) * fv1;
        Vector3f e1 = new Vector3f(bx - ax, by - ay, bz - az), e2 = new Vector3f(dx - ax, dy - ay, dz - az);
        Vector3f n = e1.cross(e2);
        emit(new float[]{ax, ay, az, bx, by, bz, cx, cy, cz, dx, dy, dz}, new float[]{u0, v0, u1, v0, u1, v1, u0, v1}, color, bright, n.x, n.y, n.z);
    }

    /** Flat ring in the XY plane using the bottom-half strip (u = angle + uOffset, v = inner -> outer). */
    private void ring(float rIn, float rOut, int segs, float uOffset, int color) {
        for (int i = 0; i < segs; i++) {
            float a0 = i * TAU / segs, a1 = (i + 1) * TAU / segs;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0), c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            float u0 = frac(i / (float) segs + uOffset), u1 = u0 + 1f / segs;
            emit(new float[]{c0 * rIn, s0 * rIn, 0, c1 * rIn, s1 * rIn, 0, c1 * rOut, s1 * rOut, 0, c0 * rOut, s0 * rOut, 0},
                    new float[]{u0, 0.505f, u1, 0.505f, u1, 0.995f, u0, 0.995f}, color, true, 0, 0, 1);
        }
    }

    /** UV sphere around the origin. */
    private void sphere(float r, int lat, int lon, int cell, int color, boolean bright) {
        float[] c = cellUV(cell);
        for (int i = 0; i < lat; i++) {
            float t0 = (float) Math.PI * i / lat, t1 = (float) Math.PI * (i + 1) / lat;
            for (int j = 0; j < lon; j++) {
                float p0 = TAU * j / lon, p1 = TAU * (j + 1) / lon;
                float[] a = sp(r, t0, p0), b = sp(r, t0, p1), d = sp(r, t1, p1), e = sp(r, t1, p0);
                float u0 = c[0] + (c[2] - c[0]) * j / lon, u1 = c[0] + (c[2] - c[0]) * (j + 1) / lon;
                float v0 = c[1] + (c[3] - c[1]) * i / lat, v1 = c[1] + (c[3] - c[1]) * (i + 1) / lat;
                float mt = (t0 + t1) / 2, mp = (p0 + p1) / 2;
                emit(new float[]{a[0], a[1], a[2], b[0], b[1], b[2], d[0], d[1], d[2], e[0], e[1], e[2]},
                        new float[]{u0, v0, u1, v0, u1, v1, u0, v1}, color, bright,
                        (float) (Math.sin(mt) * Math.cos(mp)), (float) Math.cos(mt), (float) (Math.sin(mt) * Math.sin(mp)));
            }
        }
    }

    private static float[] sp(float r, float theta, float phi) {
        return new float[]{(float) (r * Math.sin(theta) * Math.cos(phi)), (float) (r * Math.cos(theta)), (float) (r * Math.sin(theta) * Math.sin(phi))};
    }
}
