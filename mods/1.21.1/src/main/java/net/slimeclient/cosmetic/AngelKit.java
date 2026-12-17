package net.slimeclient.cosmetic;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * The feathered sets – Fallen Angel, Phoenix (both 1:1 from the cosmetics preview, cosmatics.html) and The Chosen
 * One – built exactly like the preview builds them: the wings (buildWing), the broken halo / flame ring (buildHalo),
 * the feather / flame shield (buildShieldSet) and their animation (frame()). Pure maths with JOML, identical in
 * every mod project; launcher/src/renderer/angelkit.js is the same in JavaScript.
 *
 * <p>Everything is laid out in the preview's space (pixels, y up, the player's back toward −z, +x the player's
 * left) and turned into Minecraft's model space by the {@code base} matrix the caller passes (see the BASE_*
 * helpers). Textures: one 256² atlas per set ({@code textures/cosmetic/wings/<set>_atlas.png}) with the regions
 * of {@link #UVR}.
 */
public final class AngelKit {
    private AngelKit() {}

    private static final float AT = 256, PI = (float) Math.PI;

    // atlas regions [x, y, w, h] – the preview's UVR
    static final float[] BLADE_A = {0, 0, 40, 160}, BLADE_B = {40, 0, 40, 160}, BLADE_C = {80, 0, 40, 160}, BLADE_D = {120, 0, 48, 160},
            SCALE_A = {168, 0, 40, 48}, SCALE_B = {208, 0, 40, 48}, SPIKE = {168, 52, 32, 64}, PARTICLE = {200, 120, 32, 64},
            PLATE = {0, 168, 96, 88}, RING = {100, 168, 16, 16};
    private static final float[][] BLADES = {BLADE_A, BLADE_B, BLADE_C, BLADE_D};

    /** Which build the set uses: Phoenix has its own irregular, flame-like shape; the others the angel wing. */
    public static boolean phoenixStyle(String set) {
        return "phoenix".equals(set);
    }

    /** Size of the wings: the preview draws Fallen Angel 1.3×, Phoenix 0.9×. */
    public static float wingScale(String set) {
        return phoenixStyle(set) ? 0.9f : 1.3f;
    }

    /** Self-lit (the preview's emissive sets): Phoenix and The Chosen One glow. */
    public static boolean glows(String set) {
        return !"fallen".equals(set);
    }

    // ------------------------------------------------------------------ mulberry32 (the preview's random numbers)
    static final class Mulberry {
        private int a;

        Mulberry(int seed) {
            a = seed;
        }

        float next() {
            a = a + 0x6D2B79F5;
            int t = a;
            t = (t ^ (t >>> 15)) * (1 | t);
            t = (t + ((t ^ (t >>> 7)) * (61 | t))) ^ t;
            return ((t ^ (t >>> 14)) & 0xFFFFFFFFL) / 4294967296f;
        }
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    private static float sin(double v) {
        return (float) Math.sin(v);
    }

    private static float cos(double v) {
        return (float) Math.cos(v);
    }

    // ------------------------------------------------------------------ layout
    /** A feather plane: hangs down from its pivot (w × h), turned by rx, ry, rz (Euler XYZ). */
    static final class Feather {
        final float[] tex;
        final float w, h, px, py, pz, rx, ry, rz;
        final int group, idx;
        final float t, rxR, ryR, zR, lenR, thR; // primaries: where the preview spawns particles
        final boolean onArm;

        Feather(int group, int idx, float t, float[] tex, float w, float h, float px, float py, float pz, float rx, float ry, float rz, boolean onArm) {
            this.group = group;
            this.idx = idx;
            this.t = t;
            this.tex = tex;
            this.w = w;
            this.h = h;
            this.px = px;
            this.py = py;
            this.pz = pz;
            this.rx = rx;
            this.ry = ry;
            this.rz = rz;
            this.onArm = onArm;
            this.rxR = px;
            this.ryR = py;
            this.zR = pz;
            this.lenR = h;
            this.thR = rz;
        }
    }

    static final int PRIM = 0, UNDER = 1, FRINGE = 2, COVERT = 3, CREST = 4, OUTER = 5;

    static final class Wing {
        final List<Feather> feathers = new ArrayList<>();
        float armRx, armRz, plateW;
    }

    private static final Map<String, Wing> WINGS = new HashMap<>();

    /** buildWing(record, mat, side) of the preview. */
    static Wing wing(String set, int side) {
        return WINGS.computeIfAbsent(set + side, k -> buildWing(phoenixStyle(set), side));
    }

    private static Wing buildWing(boolean phx, int side) {
        Wing w = new Wing();
        float irr = phx ? (side == 1 ? 1 : -1) : 0;
        w.armRx = -0.16f + irr * 0.025f;
        w.armRz = phx ? -0.16f + irr * 0.035f : -0.5f;
        w.plateW = phx ? 10.8f : 10.6f;
        // primaries
        int n = 22;
        for (int i = 0; i < n; i++) {
            float t = i / (float) (n - 1);
            float rx = phx ? 2.8f + 2.2f * t : 3.2f + 7 * t, ry = phx ? 5.0f + 1.5f * t : 12.6f - 6.2f * (float) Math.pow(t, 0.8);
            if (phx) {
                rx += irr * (0.22f * sin(i * 1.7) + 0.10f);
                ry += irr * 0.38f * sin(i * 1.31);
            }
            float th = phx ? 0.1f + 1.5f * (float) Math.pow(t, 0.9) : 0.0f + 0.26f * t + 0.22f * (float) Math.pow(t, 3);
            if (phx) th += irr * 0.045f * sin(i * 1.11);
            float L = phx ? 11 + 11 * (float) Math.pow(t, 0.9) : 11.5f + 10.5f * (float) Math.pow(t, 0.85);
            if (phx) {
                L *= 1 + irr * 0.035f * sin(i * 2.17);
                if (side == -1 && (i == 15 || i == 20)) L *= i == 15 ? 0.72f : 0.84f;
                if (side == 1 && i == 18) L *= 1.16f;
            }
            float wd = (2.5f + 0.7f * (0.5f + 0.5f * sin(i * 1.7))) * (phx ? 1.15f : 1.3f);
            float pitch = 0.06f + 0.30f * t;
            float z = -0.2f - i * 0.012f - 0.013f * rx * rx + (phx ? irr * 0.07f * sin(i * 1.3) : 0);
            w.feathers.add(new Feather(PRIM, i, t, BLADES[i % 4], wd, L, rx, ry, z, pitch, 0, th, false));
        }
        // under feathers
        for (int u = 0; u < 14; u++) {
            float ut = u / 13f;
            float urx = phx ? lerp(2.6f, 5.0f, ut) : lerp(2.8f, 9.6f, ut), ury = phx ? lerp(4.6f, 6.2f, ut) : lerp(11.6f, 6.2f, (float) Math.pow(ut, 0.85));
            if (phx) {
                urx += irr * 0.16f * sin(u * 1.4);
                ury += irr * 0.24f * cos(u * 1.15);
            }
            float uth = phx ? 0.2f + 1.35f * (float) Math.pow(ut, 0.9) : 0.06f + 0.26f * ut + 0.22f * (float) Math.pow(ut, 3);
            float uL = phx ? 10 + 8 * (float) Math.pow(ut, 0.9) : (10.5f + 9 * (float) Math.pow(ut, 0.85)) * 0.95f;
            if (phx) uL *= 1 + irr * 0.025f * sin(u * 2.2);
            float upitch = 0.10f + 0.30f * ut;
            float uz = 0.45f - u * 0.01f - 0.011f * urx * urx;
            w.feathers.add(new Feather(UNDER, u, ut, BLADE_C, phx ? 3.3f : 2.8f, uL, urx, ury, uz, upitch, 0, uth, false));
        }
        // fringe under the coverts
        for (int f = 0; f < 12; f++) {
            float ft = f / 11f;
            float fw = (phx ? 1.9f : 2.5f) + 0.25f * sin(f * 2.1);
            float fh = phx ? lerp(3.6f, 6.2f, 0.5f + 0.5f * sin(ft * 3.1)) : lerp(5.2f, 9.8f, 0.5f + 0.5f * sin(ft * 3.1));
            w.feathers.add(new Feather(FRINGE, f, ft, f % 2 == 1 ? BLADE_B : BLADE_C, fw, fh, lerp(0.8f, 7.6f, ft), lerp(-0.2f, 2.8f, ft), -1.2f - f * 0.01f,
                    0.08f, 0, phx ? 0.50f + 0.50f * ft : lerp(0.05f, 0.35f, ft), false));
        }
        // coverts (on the arm)
        float[][] rows = {{3, 3.2f, 5.4f}, {4, 4.3f, 3.0f}, {4, 4.5f, 0.6f}, {4, 4.1f, -1.8f}, {3, 3.1f, -4.2f}};
        int ci = 0;
        for (int k = 0; k < rows.length; k++) {
            int cn = (int) rows[k][0];
            float span = rows[k][1], v = rows[k][2];
            for (int j = 0; j < cn; j++) {
                float s = cn == 1 ? 0 : (j / (float) (cn - 1) - 0.5f) * 2;
                float u = s * span * 0.5f * (phx ? 1.55f : 1) + (phx ? 2.2f : 0) + sin(k * 3 + j * 5) * 0.15f + (phx ? irr * 0.16f * sin(k * 4 + j * 2) : 0);
                float vv = v + cos(k * 2 + j * 3) * 0.15f + (phx ? irr * 0.15f * cos(k * 2 + j * 3) : 0);
                float cw = (3.0f + 0.25f * sin(k + j * 2)) * (phx ? 1.0f : 1.3f), ch = (5.0f + 0.4f * cos(k * 2 + j)) * 1.2f;
                w.feathers.add(new Feather(COVERT, ci++, 0, (k + j) % 2 == 1 ? SCALE_B : SCALE_A, cw, ch, u, vv, -1.7f - (rows.length - 1 - k) * 0.18f - j * 0.02f,
                        0.08f + k * 0.05f, 0, 0.5f + s * 0.24f + 0.06f, true));
            }
        }
        // crest (on the arm)
        int cn = phx ? 7 : 10;
        for (int c = 0; c < cn; c++) {
            float ct = c / (float) (cn - 1);
            float cu = phx ? lerp(-2.0f, 2.2f, ct) : lerp(-2.4f, 2.6f, ct), cv = 5.0f - Math.abs(ct - 0.5f) * 1.4f;
            float phi = phx ? lerp(0.3f, -0.6f, ct) : lerp(0.5f, -0.4f, ct) + 0.08f * sin(c * 1.9);
            float chh = phx ? 2.2f + 1.6f * sin(PI * (0.15f + 0.7f * ct)) : (3.0f + 3.4f * sin(PI * (0.1f + 0.8f * ct))) * (0.85f + 0.15f * sin(c * 2.3));
            w.feathers.add(new Feather(CREST, c, ct, SPIKE, phx ? 1.7f : 2.3f, chh, cu, cv, -1.55f - c * 0.01f, 0, 0, PI + phi, true));
        }
        // Phoenix: a second, longer row behind the primaries
        if (phx) {
            for (int o = 0; o < 16; o++) {
                float ot = o / 15f;
                float orx = 3.4f + 2.4f * ot + irr * 0.22f * sin(o * 1.7), ory = 4.6f + 1.6f * ot + irr * 0.22f * cos(o * 1.25);
                float oth = 0.3f + 1.4f * (float) Math.pow(ot, 0.9) + irr * 0.035f * sin(o * 1.13);
                float oL = (12 + 12 * (float) Math.pow(ot, 0.9)) * (1 + irr * 0.04f * sin(o * 1.9));
                if (side == -1 && o == 13) oL *= 0.74f;
                float oz = -1.42f - o * 0.01f - 0.006f * orx * orx;
                w.feathers.add(new Feather(OUTER, o, ot, BLADES[(o + 2) % 4], 3.6f, oL, orx, ory, oz, 0.04f + 0.2f * ot, 0, oth, false));
            }
        }
        return w;
    }

    // ------------------------------------------------------------------ per-player animation state
    /** One player's wing state: walk phase, the per-wing spring and every feather's own spring. */
    public static final class WingState {
        float phase, prevY, prevVy, prevYaw;
        final float[] phX = new float[2], phV = new float[2];
        final Map<Integer, float[]> springs = new HashMap<>();
        boolean started;
        public FeatherShed shed;
    }

    private static float spring(WingState st, int key, float phx, float ft, float mul, float dt) {
        float[] s = st.springs.computeIfAbsent(key, k -> new float[2]);
        float kf = 130 - 80 * ft, cf = 8.5f, tg = phx * (0.5f + ft * 1.1f) * mul;
        s[1] += ((tg - s[0]) * kf - s[1] * cf) * dt;
        s[0] += s[1] * dt;
        return Math.max(-0.6f, Math.min(0.6f, s[0]));
    }

    /**
     * Steps the animation (frame() of the preview). {@code walk} 0..1, {@code y} the player's height in pixels and
     * {@code yaw} its body yaw in radians (their accelerations drive the wing springs), {@code dt} seconds.
     */
    public static void step(WingState st, String set, float walk, float y, float yaw, float dt) {
        boolean phx = phoenixStyle(set);
        st.phase += dt * 7.2f * walk;
        float pdt = Math.max(dt, 0.001f);
        float pvy = st.started ? (y - st.prevY) / pdt : 0, pay = st.started ? (pvy - st.prevVy) / pdt : 0, pyaw = st.started ? (yaw - st.prevYaw) / pdt : 0;
        st.prevY = y;
        st.prevVy = pvy;
        st.prevYaw = yaw;
        st.started = true;
        float pdrive = Math.max(-0.9f, Math.min(0.9f, pay * 0.0012f + Math.abs(pyaw) * 0.02f));
        float pstep = Math.min(dt, 0.033f);
        for (int s = 0; s < 2; s++) {
            st.phV[s] += (-110 * st.phX[s] - 7 * st.phV[s] + 60 * pdrive) * pstep;
            st.phX[s] = Math.max(-0.6f, Math.min(0.6f, st.phX[s] + st.phV[s] * pstep));
        }
        // the feather springs move once per step, while the quads are built every frame
        for (int s = 0; s < 2; s++) {
            Wing w = wing(set, s == 0 ? 1 : -1);
            for (Feather f : w.feathers) {
                if (f.group == PRIM) spring(st, key(s, f), st.phX[s], f.t, phx ? 1.7f : 1, pstep);
                else if (f.group == UNDER) spring(st, key(s, f), st.phX[s], f.t, phx ? 1.7f : 1, pstep);
                else if (f.group == OUTER) spring(st, key(s, f), st.phX[s], f.t, phx ? 1.7f : 1, pstep);
            }
        }
    }

    private static int key(int side, Feather f) {
        return side * 10000 + f.group * 1000 + f.idx;
    }

    private static float springNow(WingState st, int key) {
        float[] s = st.springs.get(key);
        return s == null ? 0 : Math.max(-0.6f, Math.min(0.6f, s[0]));
    }

    /** The outer transform of one wing (relative to the player), as the preview poses it each frame. */
    private static Matrix4f outerMatrix(Matrix4f base, String set, WingState st, int side, float t, float walk, float flare, float beat) {
        boolean phx = phoenixStyle(set);
        float idle = 1 - walk, breathe = sin(t * 1.3), ph = st.phase;
        float wingOpen = (phx ? 0.02f : 0.42f) + flare * 0.55f;
        float wingSpread = (phx ? 0.12f : 0.10f) + flare * 0.30f;
        float flap = (phx ? 0.15f : 0.10f) * sin(2 * ph - 0.5f) * walk + 0.025f * breathe * idle + beat * sin(t * 8.5f);
        float roll = (phx ? 0.07f : 0.05f) * sin(2 * ph - 1.0f) * walk + 0.01f * breathe * idle;
        float pitchW = -0.08f + 0.04f * sin(2 * ph - 0.9f) * walk;
        int s = side == 1 ? 0 : 1;
        float sc = wingScale(set);
        return new Matrix4f(base).translate(side * 1.3f, 19.2f, -2.3f)
                .rotateX(pitchW).rotateY(side * (wingOpen + flap + st.phX[s] * 0.6f)).rotateZ(side * (wingSpread + roll))
                .scale(sc).scale(side, 1, 1);
    }

    /**
     * Both wings of a set as quads. {@code base} maps the preview's player space to the caller's space;
     * {@code flare}/{@code beat} are the angel-ascension death's wing spread and beat (0 otherwise).
     */
    public static void wings(List<CompanionModel.Quad> out, Matrix4f base, String set, WingState st, float t, float walk, float flare, float beat) {
        boolean phx = phoenixStyle(set), bright = glows(set);
        float idle = 1 - walk, ph = st.phase;
        for (int side : new int[]{1, -1}) {
            int s = side == 1 ? 0 : 1;
            Wing w = wing(set, side);
            Matrix4f root = outerMatrix(base, set, st, side, t, walk, flare, beat);
            Matrix4f arm = new Matrix4f(root).translate(3.4f, 5.5f, 0).rotateX(w.armRx).rotateZ(w.armRz);
            // the support plate (centred, behind the coverts)
            plane(out, new Matrix4f(arm).translate(0, 0, -1.5f), PLATE, w.plateW, 14.2f, bright, false);
            for (Feather f : w.feathers) {
                float rx = f.rx, rz = f.rz;
                switch (f.group) {
                    case PRIM -> {
                        float wave = (walk * 0.07f * sin(2 * ph - 1.2f - f.t * 1.6f) + idle * 0.02f * sin(t * 1.3f - f.t * 1.8f)) * (phx ? 2.6f : 1);
                        rz = f.rz + wave * (0.6f + f.t * 0.8f) + springNow(st, key(s, f));
                        rx = f.rx + walk * 0.05f * sin(2 * ph - 1.0f - f.t * 2.2f);
                    }
                    case FRINGE -> rz = (0.05f + 0.3f * f.idx / 11f) + (walk * 0.06f * sin(2 * ph - 1.4f - f.idx * 0.3f) + idle * 0.02f * sin(t * 1.3f - f.idx * 0.3f));
                    case UNDER -> {
                        float wave = walk * 0.06f * sin(2 * ph - 1.7f - f.t * 1.6f) + idle * 0.018f * sin(t * 1.3f - 0.7f - f.t * 1.8f);
                        rz = f.rz + wave * (0.6f + f.t * 0.8f) + springNow(st, key(s, f)) * 0.8f;
                        rx = f.rx + walk * 0.05f * sin(2 * ph - 1.5f - f.t * 2.2f);
                    }
                    case CREST -> rz = f.rz + walk * 0.03f * sin(2 * ph - 0.6f - f.idx * 0.4f) + idle * 0.012f * sin(t * 1.3f + f.idx * 0.5f);
                    case OUTER -> {
                        float wave = walk * 0.06f * sin(2 * ph - 1.0f - f.t * 1.8f) + idle * 0.022f * sin(t * 1.3f - 0.4f - f.t * 1.8f);
                        rz = f.rz + wave * (0.6f + f.t * 0.8f) + springNow(st, key(s, f)) * 1.2f;
                        rx = f.rx + walk * 0.05f * sin(2 * ph - 0.8f - f.t * 2.2f);
                    }
                    default -> {}
                }
                Matrix4f m = new Matrix4f(f.onArm ? arm : root).translate(f.px, f.py, f.pz).rotateX(rx).rotateY(f.ry).rotateZ(rz);
                plane(out, m, f.tex, f.w, f.h, bright, true);
            }
        }
    }

    /**
     * Where a feather comes loose this moment (the preview's spawn()): a point on a random primary, in the
     * preview's player space (pixels; feet at 0, back toward −z). {@code out[3]} gets the wing's side.
     */
    public static void sheddingPoint(String set, WingState st, float t, float walk, Random rnd, float[] out) {
        int side = rnd.nextBoolean() ? 1 : -1;
        Wing w = wing(set, side);
        Feather f = w.feathers.get(rnd.nextInt(22));
        float s = 0.25f + rnd.nextFloat() * 0.75f;
        Vector3f p = new Vector3f(f.px + sin(f.rz) * s * f.h, f.py - cos(f.rz) * s * f.h, f.pz - 0.3f - rnd.nextFloat() * 0.8f);
        outerMatrix(new Matrix4f(), set, st, side, t, walk, 0, 0).transformPosition(p);
        out[0] = p.x;
        out[1] = p.y;
        out[2] = p.z;
        out[3] = side;
    }

    // ------------------------------------------------------------------ halo / flame ring (bandana slot)
    static final float HALO_R = 5.6f, HALO_Y = 11.6f;

    private static final class HaloPart {
        final boolean box;
        final float[] tex;
        final float w, h, d, px, py, pz, rx, ry, rz, sx, tilt, dirY;
        final int flame;

        HaloPart(boolean box, float[] tex, float w, float h, float d, float px, float py, float pz, float rx, float ry, float rz, float sx, float tilt, float dirY, int flame) {
            this.box = box;
            this.tex = tex;
            this.w = w;
            this.h = h;
            this.d = d;
            this.px = px;
            this.py = py;
            this.pz = pz;
            this.rx = rx;
            this.ry = ry;
            this.rz = rz;
            this.sx = sx;
            this.tilt = tilt;
            this.dirY = dirY;
            this.flame = flame;
        }
    }

    private static final Map<String, List<HaloPart>> HALOS = new HashMap<>();

    /** buildHalo(): broken (Fallen Angel) or the flame ring (Phoenix). */
    private static List<HaloPart> halo(String set) {
        return HALOS.computeIfAbsent(set, k -> {
            boolean brk = "fallen".equals(set);
            int outN = brk ? 24 : 20, upN = brk ? 16 : 20;
            float outW = brk ? 1.9f : 2.0f, outH = brk ? 3.4f : 3.6f, upW = brk ? 1.6f : 1.8f, upH = brk ? 2.8f : 4.6f;
            List<HaloPart> parts = new ArrayList<>();
            int seg = 16;
            float segLen = 2 * PI * HALO_R / seg * 1.06f;
            Mulberry rb = new Mulberry(77);
            for (int i = 0; i < seg; i++) {
                float a = i / (float) seg * PI * 2;
                boolean gap = i == 3 || i == 4 || i == 9 || i == 10 || i == 11;
                if (brk && gap) {
                    if (i == 4 || i == 10) {
                        // a broken-off splinter hangs crooked below the gap
                        float py = -1.8f - rb.next() * 1.4f;
                        float rx = 0.6f + rb.next() * 0.8f, ry = -(a + PI / 2) + (rb.next() - 0.5f), rz = rb.next() * 1.3f;
                        parts.add(new HaloPart(true, RING, segLen * 0.4f, 0.8f, 0.9f, cos(a) * HALO_R * 1.05f, py, sin(a) * HALO_R * 1.05f, rx, ry, rz, 1, 0, 0, -1));
                    }
                    continue;
                }
                float sx = 1, py = 0, rz = 0, rx = 0;
                if (brk) {
                    if (i == 2 || i == 5 || i == 8 || i == 12) sx = 0.55f + 0.2f * rb.next();
                    py = (rb.next() - 0.5f) * 0.6f;
                    rz = (rb.next() - 0.5f) * 0.4f;
                    rx = (rb.next() - 0.5f) * 0.3f;
                }
                parts.add(new HaloPart(true, RING, segLen, 0.8f, 0.9f, cos(a) * HALO_R, py, sin(a) * HALO_R, rx, -(a + PI / 2), rz, sx, 0, 0, -1));
            }
            for (int i = 0; i < outN; i++) {
                if (brk && ((i >= 4 && i <= 6) || (i >= 13 && i <= 17))) continue;
                float a = i / (float) outN * PI * 2;
                float h = outH * (brk ? 0.55f + 0.55f * rb.next() : 1);
                float rz = PI / 2 - 0.28f + (brk ? (rb.next() - 0.5f) * 0.5f : 0);
                parts.add(new HaloPart(false, BLADE_B, outW, h, 0, cos(a) * (HALO_R + 0.3f), 0.15f, sin(a) * (HALO_R + 0.3f), 0, 0, rz, 1, i % 2 == 1 ? 0.65f : -0.65f, -a, -1));
            }
            int fi = 0;
            for (int i = 0; i < upN; i++) {
                if (brk && ((i >= 3 && i <= 4) || (i >= 9 && i <= 11))) continue;
                float a = (i + 0.5f) / upN * PI * 2;
                float h = upH * (brk ? 0.4f + 0.75f * rb.next() : 1);
                float rz = PI - 0.3f + (brk ? (rb.next() - 0.5f) * 0.6f : 0);
                parts.add(new HaloPart(false, SPIKE, upW, h, 0, cos(a) * HALO_R, 0.3f, sin(a) * HALO_R, 0, 0, rz, 1, 0, -a, brk ? -1 : fi++));
            }
            return parts;
        });
    }

    /**
     * The halo / flame ring above the head: floats, bobs and turns slowly. {@code base} maps the preview's head
     * group (origin at the neck, y up, face toward +z) to the caller's space.
     */
    public static void halo(List<CompanionModel.Quad> out, Matrix4f base, String set, float t) {
        boolean bright = glows(set);
        Matrix4f spin = new Matrix4f(base).translate(0, HALO_Y + sin(t * 1.8f) * 0.35f, 0).rotateX(0.10f).rotateZ(sin(t * 1.1f) * 0.04f).rotateY(t * 0.5f);
        for (HaloPart p : halo(set)) {
            if (p.box) {
                Matrix4f m = new Matrix4f(spin).translate(p.px, p.py, p.pz).rotateX(p.rx).rotateY(p.ry).rotateZ(p.rz).scale(p.sx, 1, 1);
                box(out, m, p.tex, p.w, p.h, p.d, bright);
                continue;
            }
            Matrix4f dir = new Matrix4f(spin).translate(p.px, p.py, p.pz).rotateY(p.dirY);
            if (p.flame >= 0) {
                // the ring's flames flicker (scaled on their own group, like the preview)
                int i = p.flame;
                dir.scale(1 + 0.12f * sin(t * 9 + i * 2.3f), 1 + 0.3f * sin(t * 7 + i * 1.7f) + 0.12f * sin(t * 13 + i * 0.9f), 1);
            }
            if (p.tilt != 0) dir.rotateX(p.tilt);
            plane(out, dir.rotateZ(p.rz), p.tex, p.w, p.h, bright, true);
        }
    }

    // ------------------------------------------------------------------ feather / flame shield
    static final float SH_RX = 7.4f, SH_RY = 11.6f;

    private static float rimLen(float ps, boolean flames) {
        float lr = 1 / (float) Math.sqrt(Math.pow(sin(ps) / SH_RX, 2) + Math.pow(cos(ps) / SH_RY, 2));
        if (cos(ps) < 0) lr *= 0.86f;
        if (flames) {
            float cy = cos(ps);
            lr *= cy >= 0 ? 1 + cy * 0.10f : 1 + cy * 0.34f;
        }
        return lr;
    }

    /**
     * The feather (Fallen Angel) or flame shield (Phoenix): fans of feathers without a rim, a core and – on the
     * Phoenix one – small flames along the top. {@code base} maps the preview's shield group (y up, front +z).
     */
    public static void shield(List<CompanionModel.Quad> out, Matrix4f base, String set, float t, float walk) {
        boolean flames = phoenixStyle(set), bright = glows(set);
        Matrix4f s = new Matrix4f(base);
        if (flames) s.scale(0.76f);
        int[] counter = {0};
        fan(out, s, 20, 0, 1, i -> BLADE_D, 4.4f, 1, 0, 0.35f, flames, bright, t, walk, counter);
        fan(out, s, 14, 0.5f, 0.74f, i -> i % 2 == 1 ? SCALE_B : SCALE_A, 4.6f, 0.95f, 0.6f, 0.28f, flames, bright, t, walk, counter);
        fan(out, s, 8, 0.5f, 0.36f, i -> SCALE_A, 3.0f, 1, 1.2f, 0.15f, flames, bright, t, walk, counter);
        if (flames) {
            box(out, new Matrix4f(s).translate(0, 0, 1.55f).rotateZ(PI / 4), RING, 3.4f, 3.4f, 0.35f, bright);
            plane(out, new Matrix4f(s).translate(0, 1.9f, 1.8f).rotateZ(PI), SPIKE, 2.0f, 4.6f, bright, true);
            plane(out, new Matrix4f(s).translate(-0.95f, 0.45f, 1.85f).rotateZ(PI + 0.40f), BLADE_D, 2.0f, 3.5f, bright, true);
            plane(out, new Matrix4f(s).translate(0.95f, 0.45f, 1.85f).rotateZ(PI - 0.40f), BLADE_D, 2.0f, 3.5f, bright, true);
            int fn = 11;
            for (int q = 0; q < fn; q++) {
                float fps = (q / (float) (fn - 1) - 0.5f) * PI;
                float fL = rimLen(fps, true), frad = fL * 0.88f;
                Matrix4f fd = new Matrix4f(s).translate(frad * sin(fps), frad * cos(fps), -fL * 0.12f + 0.25f).rotateZ(PI - fps).rotateX(0.18f)
                        .scale(1, 1 + 0.3f * sin(t * 7 + q * 1.3f) + 0.12f * sin(t * 12 + q * 0.7f), 1);
                plane(out, fd, SPIKE, 1.55f, 3.2f, bright, true);
            }
        } else {
            for (int b = 0; b < 2; b++) box(out, new Matrix4f(s).translate(0, 0, 1.7f).rotateZ(b == 1 ? PI / 4 : 0), RING, 3.4f, 3.4f, 0.9f, bright);
        }
    }

    private interface TexFn {
        float[] tex(int i);
    }

    private static void fan(List<CompanionModel.Quad> out, Matrix4f s, int n, float off, float scale, TexFn texFn, float w, float hf, float z, float tilt,
                            boolean flames, boolean bright, float t, float walk, int[] counter) {
        for (int i = 0; i < n; i++) {
            float psi = (i + off) / n * PI * 2;
            float L = rimLen(psi, flames) * scale;
            int fi = i + n; // the preview's shieldFeathers index (i + n)
            float rz = PI - psi + sin(t * 1.6f + fi * 0.6f) * 0.012f + walk * 0.025f * sin(2 * 0 + fi * 0.4f);
            Matrix4f m = new Matrix4f(s).translate(0, 0, z + i * 0.012f).rotateZ(rz).rotateX(tilt);
            plane(out, m, texFn.tex(i), w, L * hf, bright, true);
            counter[0]++;
        }
    }

    /** The grip behind a feather shield (where the vanilla handle is), in the shield group's space. */
    public static void shieldHandle(List<CompanionModel.Quad> out, Matrix4f base, String set) {
        box(out, new Matrix4f(base).translate(0, 0, -4), RING, 2, 6, 6, false);
    }

    // ------------------------------------------------------------------ quads
    /** A feather plane hanging down from the pivot (the preview's PlaneGeometry(w, h) moved down by h/2). */
    static void plane(List<CompanionModel.Quad> out, Matrix4f m, float[] r, float w, float h, boolean bright, boolean hanging) {
        float y0 = hanging ? 0 : h / 2, y1 = hanging ? -h : -h / 2;
        CompanionModel.Quad q = new CompanionModel.Quad();
        float u0 = r[0] / AT, u1 = (r[0] + r[2]) / AT, v0 = r[1] / AT, v1 = (r[1] + r[3]) / AT;
        corner(q, 0, m, -w / 2, y0, 0, u0, v0);
        corner(q, 1, m, -w / 2, y1, 0, u0, v1);
        corner(q, 2, m, w / 2, y1, 0, u1, v1);
        corner(q, 3, m, w / 2, y0, 0, u1, v0);
        normal(q, m, 0, 0, 1);
        q.bright = bright;
        out.add(q);
    }

    /** A box with the same atlas region on every face (the preview's setBoxRect). */
    static void box(List<CompanionModel.Quad> out, Matrix4f m, float[] r, float w, float h, float d, boolean bright) {
        float x = w / 2, y = h / 2, z = d / 2;
        float[][][] faces = {
                {{x, y, z}, {x, -y, z}, {x, -y, -z}, {x, y, -z}, {1, 0, 0}},
                {{-x, y, -z}, {-x, -y, -z}, {-x, -y, z}, {-x, y, z}, {-1, 0, 0}},
                {{-x, y, -z}, {-x, y, z}, {x, y, z}, {x, y, -z}, {0, 1, 0}},
                {{-x, -y, z}, {-x, -y, -z}, {x, -y, -z}, {x, -y, z}, {0, -1, 0}},
                {{-x, y, z}, {-x, -y, z}, {x, -y, z}, {x, y, z}, {0, 0, 1}},
                {{x, y, -z}, {x, -y, -z}, {-x, -y, -z}, {-x, y, -z}, {0, 0, -1}}};
        float u0 = r[0] / AT, u1 = (r[0] + r[2]) / AT, v0 = r[1] / AT, v1 = (r[1] + r[3]) / AT;
        float[][] uv = {{u0, v0}, {u0, v1}, {u1, v1}, {u1, v0}};
        for (float[][] f : faces) {
            CompanionModel.Quad q = new CompanionModel.Quad();
            for (int k = 0; k < 4; k++) corner(q, k, m, f[k][0], f[k][1], f[k][2], uv[k][0], uv[k][1]);
            normal(q, m, f[4][0], f[4][1], f[4][2]);
            q.bright = bright;
            out.add(q);
        }
    }

    private static void corner(CompanionModel.Quad q, int k, Matrix4f m, float x, float y, float z, float u, float v) {
        Vector3f p = m.transformPosition(x, y, z, new Vector3f());
        q.pos[k * 3] = p.x;
        q.pos[k * 3 + 1] = p.y;
        q.pos[k * 3 + 2] = p.z;
        q.uv[k * 2] = u;
        q.uv[k * 2 + 1] = v;
    }

    private static void normal(CompanionModel.Quad q, Matrix4f m, float x, float y, float z) {
        Vector3f n = m.transformDirection(x, y, z, new Vector3f());
        if (n.lengthSquared() > 1e-8f) n.normalize();
        q.nx = n.x;
        q.ny = n.y;
        q.nz = n.z;
    }

    // ------------------------------------------------------------------ the spaces callers need
    /** The preview's player space (pixels, feet at 0, y up, front +z) → Minecraft's body model space (blocks). */
    public static Matrix4f bodyBase() {
        return new Matrix4f().scale(1 / 16f).translate(0, 24, 0).scale(1, -1, -1);
    }

    /** The preview's head group (origin at the neck, y up, front +z) → Minecraft's head model space (blocks). */
    public static Matrix4f headBase() {
        return new Matrix4f().scale(1 / 16f).scale(1, -1, -1);
    }

    /** The preview's shield group (y up, front +z) → the vanilla shield model's space (front toward −z). */
    public static Matrix4f shieldBase() {
        return new Matrix4f().scale(1 / 16f).translate(0, 0, -2).scale(1, -1, -1);
    }
}
