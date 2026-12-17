package net.slimeclient.cosmetic;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * The Ice Dragon pack, 1:1 from the cosmetics preview page: dragon wings of skin (a small skeleton – arm, elbow, wrist
 * and four finger bones – spans four skin panels that are stretched between the bones anew every frame) with the
 * dragon tail and the snowflakes they shed, the curling goat horns (head slot) and the dragon-scale shield with the
 * glowing dragon eye. Everything uses ice_atlas.png (1024²: skin 0..512, shield face 512..768, iris 768..896, snowflake
 * 768..832 / 128..192, white block in the last corner). Page space: pixels, +y up, the player faces +z.
 * Independent of Minecraft's render API (identical in every mod project); keep in sync with renderer/packs2.js.
 */
public final class IcePack {
    private IcePack() {}

    private static final float AT = 1024;
    // ICE / ICE_BASE: all sizes in Minecraft pixels, per wing: u outward, v up, z depth
    private static final float U0 = -1, V1 = 17.4f, K = 11;
    private static final float[] E0 = {7.6f, 5.8f}, WR0 = {14.2f, 10.6f}, B0 = {1.0f, -9.5f};
    private static final float[][] T0 = {{36, 15.2f}, {38.5f, 3.2f}, {32, -8.6f}, {20.5f, -15.5f}};
    private static final float[] BOW = {1.9f, 1.0f, 0.7f, 0.6f};
    private static final float PULL = 0.42f;
    private static final int SEG = 7;
    private static final float EL, EA, WL, WA;
    private static final float[] FL = new float[4], FA = new float[4];

    static {
        EL = (float) Math.hypot(E0[0], E0[1]);
        EA = (float) Math.atan2(E0[1], E0[0]);
        WL = (float) Math.hypot(WR0[0] - E0[0], WR0[1] - E0[1]);
        WA = (float) Math.atan2(WR0[1] - E0[1], WR0[0] - E0[0]);
        for (int i = 0; i < 4; i++) {
            FL[i] = (float) Math.hypot(T0[i][0] - WR0[0], T0[i][1] - WR0[1]);
            FA[i] = (float) Math.atan2(T0[i][1] - WR0[1], T0[i][0] - WR0[0]);
        }
    }

    static int BONE = 0xFF26367A, SPIKE = 0xFFDDEFFC, TAIL = 0xFF3368BE, HORN = 0xFFD3EAF9, CRYSTAL = 0xFFE3F4FF, GLOW = 0x6CD6FF;

    /** The colours of a dragon version (dragonFlavor), for everything built from here on. The skin comes from that version's atlas. */
    public static void flavor(String f) {
        int[] c = switch (f) {
            case "fire" -> new int[]{0xFF2A0E0A, 0xFFFFB347, 0xFFB7260F, 0xFF67201A, 0xFFFFC060, 0xFF7A2A};
            case "emerald" -> new int[]{0xFF0B2A18, 0xFFB8FFD6, 0xFF159749, 0xFFD6FFE6, 0xFF9DFFC8, 0x5AFFA0};
            case "void" -> new int[]{0xFF141418, 0xFFF4F4F6, 0xFF242428, 0xFFE4E4E8, 0xFFF6F6F8, 0xE6E6EC};
            default -> new int[]{0xFF26367A, 0xFFDDEFFC, 0xFF3368BE, 0xFFD3EAF9, 0xFFE3F4FF, 0x6CD6FF};
        };
        BONE = c[0];
        SPIKE = c[1];
        TAIL = c[2];
        HORN = c[3];
        CRYSTAL = c[4];
        GLOW = c[5];
    }

    private static float sin(double a) {
        return (float) Math.sin(a);
    }

    private static float cos(double a) {
        return (float) Math.cos(a);
    }

    private static float clamp(float v, float a, float b) {
        return Math.max(a, Math.min(b, v));
    }

    // ------------------------------------------------------------------ the skeleton
    static final class Anim {
        float de, dw, zE, zW, zB;
        final float[] df = new float[4], dl = new float[4], zT = new float[4], bulge = new float[4], bend = new float[4];
    }

    static final class Pose {
        final float[] S = {0, 0, 0};
        float[] E, Wr, B;
        final float[][] T = new float[4][], Kn = new float[4][];
        float[] bulge;
    }

    static Pose pose(Anim a) {
        Pose p = new Pose();
        p.bulge = a.bulge;
        float ea = EA + a.de;
        p.E = new float[]{cos(ea) * EL, sin(ea) * EL, a.zE};
        float wa = WA + a.de + a.dw;
        p.Wr = new float[]{p.E[0] + cos(wa) * WL, p.E[1] + sin(wa) * WL, a.zW};
        p.B = new float[]{B0[0], B0[1], a.zB};
        for (int i = 0; i < 4; i++) {
            float fa = FA[i] + a.de + a.dw + a.df[i], L = FL[i] * (1 + a.dl[i]);
            float dx = cos(fa) * L, dy = sin(fa) * L, dl = (float) Math.hypot(dx, dy);
            if (dl == 0) dl = 1;
            p.T[i] = new float[]{p.Wr[0] + dx, p.Wr[1] + dy, a.zT[i]};
            float bw = BOW[i] + a.bend[i];
            p.Kn[i] = new float[]{p.Wr[0] + dx * 0.55f - dy / dl * bw, p.Wr[1] + dy * 0.55f + dx / dl * bw, p.Wr[2] + (a.zT[i] - p.Wr[2]) * 0.55f};
        }
        return p;
    }

    /** The trailing edge between two points, pulled in toward the wrist: the scallops between the finger tips. */
    private static List<float[]> scallop(float[] pa, float[] pb, float[] wr, float bulge) {
        List<float[]> out = new ArrayList<>();
        float mx = (pa[0] + pb[0]) / 2, my = (pa[1] + pb[1]) / 2, mz = (pa[2] + pb[2]) / 2;
        float cx = mx + (wr[0] - mx) * PULL, cy = my + (wr[1] - my) * PULL, cz = mz + bulge;
        for (int k = 0; k <= SEG; k++) {
            float s = k / (float) SEG, a = (1 - s) * (1 - s), b = 2 * s * (1 - s), c = s * s;
            out.add(new float[]{a * pa[0] + b * cx + c * pb[0], a * pa[1] + b * cy + c * pb[1], a * pa[2] + b * cz + c * pb[2]});
        }
        return out;
    }

    /** Four skin panels as a fan around the wrist; entry 0 is the fan's centre. */
    private static List<float[][]> panels(Pose p) {
        List<float[][]> list = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            List<float[]> pn = new ArrayList<>();
            pn.add(p.Wr);
            pn.add(p.Kn[i]);
            pn.addAll(scallop(p.T[i], p.T[i + 1], p.Wr, p.bulge[i]));
            pn.add(p.Kn[i + 1]);
            list.add(pn.toArray(new float[0][]));
        }
        List<float[]> pn = new ArrayList<>();
        pn.add(p.Wr);
        pn.add(p.E);
        pn.add(p.S);
        pn.add(p.B);
        pn.addAll(scallop(p.B, p.T[3], p.Wr, p.bulge[3]));
        pn.add(p.Kn[3]);
        list.add(pn.toArray(new float[0][]));
        return list;
    }

    private static float[] skinUV(float u, float v) {
        return new float[]{(u - U0) * K / AT, (V1 - v) * K / AT};
    }

    /** The skin picture is painted for the wing at rest: the panels keep these coordinates however the bones move, so the skin stretches with them. */
    private static final List<float[][]> REST_UV = restUV();

    private static List<float[][]> restUV() {
        List<float[][]> list = new ArrayList<>();
        for (float[][] pn : panels(pose(new Anim()))) {
            float[][] uv = new float[pn.length][];
            for (int k = 0; k < pn.length; k++) uv[k] = skinUV(pn[k][0], pn[k][1]);
            list.add(uv);
        }
        return list;
    }

    private static float[] key(Pose p, String k) {
        char c = k.charAt(0);
        if (c == 'K') return p.Kn[k.charAt(1) - '0'];
        if (c == 'T') return p.T[k.charAt(1) - '0'];
        return c == 'W' ? p.Wr : c == 'E' ? p.E : c == 'B' ? p.B : p.S;
    }

    private static final Object[][] BONES = {{"S", "E", 0.85f}, {"E", "W", 0.7f}, {"W", "K0", 0.5f}, {"K0", "T0", 0.36f}, {"W", "K1", 0.42f},
            {"K1", "T1", 0.3f}, {"W", "K2", 0.4f}, {"K2", "T2", 0.28f}, {"W", "K3", 0.4f}, {"K3", "T3", 0.28f}};

    // ------------------------------------------------------------------ per player
    /** Springs, the skeleton's animation, the snowflakes. */
    public static final class State {
        final Anim[] anim = {new Anim(), new Anim()};
        final Pose[] poses = new Pose[2];
        final Matrix4f[] inner = new Matrix4f[2];
        final float[] phx = new float[2], phv = new float[2];
        final float[][] fsx = new float[2][4], fsv = new float[2][4];
        float tailX, tailV, pdrive;
        double prevY;
        float prevVy, prevYaw;
        boolean init;
        long last;
        float dt;
        final List<Flake> snow = new ArrayList<>();
        final Random rnd = new Random();
        float snowAcc;
    }

    static final class Flake {
        double x, y, z;
        float vx, vy, vz, age, life, size, ph, rot, spin;
    }

    private static final Map<Integer, State> STATES = new HashMap<>();

    public static State state(int seed) {
        if (STATES.size() > 128) STATES.clear();
        return STATES.computeIfAbsent(seed, k -> new State());
    }

    /**
     * Once per frame: the time step and the physics drive (the player's vertical acceleration and turning make the wings
     * and the tail swing). {@code y} the feet (blocks), {@code bodyYaw} degrees.
     */
    public static void tick(State s, double y, float bodyYaw) {
        long now = System.nanoTime();
        float dt = s.last == 0 ? 0 : Math.min(0.05f, (now - s.last) / 1e9f);
        s.last = now;
        s.dt = dt;
        float yaw = (float) -Math.toRadians(bodyYaw);
        if (!s.init || dt <= 0) {
            s.prevY = y * 16;
            s.prevVy = 0;
            s.prevYaw = yaw;
            s.init = true;
            s.pdrive = 0;
            return;
        }
        float pvy = (float) (y * 16 - s.prevY) / dt, pay = (pvy - s.prevVy) / dt;
        float dyaw = (float) Math.atan2(Math.sin(yaw - s.prevYaw), Math.cos(yaw - s.prevYaw)) / dt;
        s.prevY = y * 16;
        s.prevVy = pvy;
        s.prevYaw = yaw;
        s.pdrive = clamp(pay * 0.0012f + Math.abs(dyaw) * 0.02f, -0.9f, 0.9f);
    }

    // ------------------------------------------------------------------ wings
    /**
     * Both wings in the player group's page space mapped by {@code base}: breathing at rest, beating while walking,
     * swinging with the player's motion. {@code phase}: the walk cycle (radians), {@code walk} 0..1, {@code cs} the size.
     */
    public static void wings(State s, Shapes.Out skin, Shapes.Out solid, Shapes.Out glow, Matrix4f base, float t, float phase, float walk,
                             float cs, WingIdle.Out wo) {
        float idle = 1 - walk, br = sin(t * 1.3), pstep = Math.min(s.dt, 0.033f), pdrive = s.pdrive;
        for (int w = 0; w < 2; w++) {
            int sd = w == 0 ? 1 : -1;
            Anim a = s.anim[w];
            s.phv[w] += (-90 * s.phx[w] - 6 * s.phv[w] + 60 * pdrive) * pstep;
            s.phx[w] = clamp(s.phx[w] + s.phv[w] * pstep, -0.6f, 0.6f);
            float px = s.phx[w];
            float flap = 0.13f * sin(2 * phase - 0.5f) * walk + 0.03f * br * idle + wo.flap * 1.1f + wo.shiver * 0.03f * sin(t * 41 + sd);
            float ry = sd * (0.46f + flap * 0.6f + px * 0.5f + wo.open * 0.9f);
            float rz = sd * (0.20f + flap + 0.012f * br * idle + wo.spread * 0.9f);
            float rx = -0.06f + 0.03f * sin(2 * phase - 0.9f) * walk;
            a.de = 0.045f * br * idle + 0.10f * sin(2 * phase - 0.6f) * walk + px * 0.35f;
            a.dw = -0.05f * sin(t * 1.3f - 0.7f) * idle - 0.12f * sin(2 * phase - 1.1f) * walk + px * 0.4f;
            for (int i = 0; i < 4; i++) {
                a.df[i] = 0.035f * sin(t * 1.3f - 0.5f - i * 0.55f) * idle + 0.05f * sin(2 * phase - 1.3f - i * 0.5f) * walk + px * (0.2f + 0.12f * i);
                a.dl[i] = 0.012f * sin(t * 1.3f - i) * idle;
                a.zT[i] = (0.8f + 0.35f * i) * sin(t * 1.3f - 0.9f - i * 0.7f) * idle + (1.6f + 0.4f * i) * sin(2 * phase - 1.0f - i * 0.8f) * walk + px * (3 + i);
                a.bulge[i] = 0.9f * sin(t * 1.6f + i * 1.3f + sd * 0.5f) * idle + 1.4f * sin(2 * phase - 0.8f - i * 0.7f) * walk;
                // idle action: the fingers spread, the skin flutters when shaking and beating
                a.df[i] += wo.fan * (0.15f + 0.12f * i);
                a.zT[i] += wo.flap * (6 + 2 * i) * sin(-i * 0.5f + 1) + wo.shiver * 1.2f * sin(t * 47 + i * 2.1f + sd);
                a.bulge[i] += wo.shiver * 1.5f * sin(t * 39 + i * 1.7f) + Math.abs(wo.flap) * 3;
            }
            // the bones bend a little: every finger is a spring, driven by walking and the player's motion, tips lagging
            for (int i = 0; i < 4; i++) {
                float tg = 0.9f * walk * sin(2 * phase - 1.0f - i * 0.7f) + 0.35f * idle * sin(t * 1.3f - 0.6f - i * 0.5f) + 2.2f * px * (1 + 0.3f * i);
                s.fsv[w][i] += ((tg - s.fsx[w][i]) * 80 - s.fsv[w][i] * 6) * pstep;
                s.fsx[w][i] = clamp(s.fsx[w][i] + s.fsv[w][i] * pstep, -1.6f, 1.6f);
                a.bend[i] = s.fsx[w][i];
                a.df[i] -= s.fsx[w][i] * 0.04f;
                a.zT[i] += s.fsx[w][i] * 0.9f;
            }
            a.zE = 0.25f * sin(t * 1.3f - 0.2f) * idle;
            a.zW = 0.5f * sin(t * 1.3f - 0.5f) * idle + 0.8f * sin(2 * phase - 0.7f) * walk;
            a.zB = 0.15f * sin(t * 1.3f) * idle;
            Matrix4f inner = new Matrix4f(base).translate(sd * 2.9f, 19.7f, -2.5f).rotateXYZ(rx, ry, rz).scale(0.8f * cs).scale(sd, 1, 1);
            s.inner[w] = inner;
            Pose p = pose(a);
            s.poses[w] = p;
            wing(p, inner, skin, solid, glow);
        }
    }

    /** One wing's skin, bones, knots and claws (iceApply). */
    private static void wing(Pose p, Matrix4f m, Shapes.Out skin, Shapes.Out solid, Shapes.Out glow) {
        List<float[][]> ps = panels(p);
        for (int i = 0; i < ps.size(); i++) Shapes.fan(skin, m, ps.get(i), REST_UV.get(i));
        solid.col(BONE);
        for (Object[] b : BONES) Shapes.bone(solid, Shapes.aim(m, key(p, (String) b[0]), key(p, (String) b[1]), (Float) b[2]));
        Shapes.knot(solid, new Matrix4f(m).translate(p.E[0], p.E[1], p.E[2]).scale(0.95f));
        Shapes.knot(solid, new Matrix4f(m).translate(p.Wr[0], p.Wr[1], p.Wr[2]).scale(0.8f));
        glow.col(SPIKE, true);
        for (int i = 0; i < 4; i++) {
            float[] t = p.T[i], kn = p.Kn[i];
            float dx = t[0] - kn[0], dy = t[1] - kn[1], dz = t[2] - kn[2], dl = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (dl == 0) dl = 1;
            float ln = 2.0f + (i == 0 ? 0.3f : 0);
            Shapes.spike(glow, Shapes.aim(m, t, new float[]{t[0] + dx / dl * ln, t[1] + dy / dl * ln, t[2] + dz / dl * ln}, 0.3f));
            float ex = t[0] - p.Wr[0], ey = t[1] - p.Wr[1], el = (float) Math.hypot(ex, ey);
            if (el == 0) el = 1;
            Shapes.spike(glow, Shapes.aim(m, kn, new float[]{kn[0] - ey / el * 1.5f, kn[1] + ex / el * 1.5f, kn[2]}, 0.34f));
        }
        Shapes.spike(glow, Shapes.aim(m, p.Wr, new float[]{p.Wr[0] + 0.5f, p.Wr[1] + 3.4f, p.Wr[2] - 0.4f}, 0.7f));
        Shapes.spike(glow, Shapes.aim(m, p.E, new float[]{p.E[0] + 0.4f, p.E[1] + 2.4f, p.E[2] - 0.6f}, 0.5f));
    }

    // ------------------------------------------------------------------ tail
    /** The dragon tail: eleven segments, each following the one before with a delay; pale back spikes and a forked tip. */
    public static void tail(State s, Shapes.Out solid, Shapes.Out glow, Matrix4f base, float t, float phase, float walk, float cs) {
        float idle = 1 - walk, pstep = Math.min(s.dt, 0.033f);
        s.tailV += (-55 * s.tailX - 4.5f * s.tailV + 45 * s.pdrive) * pstep;
        s.tailX = clamp(s.tailX + s.tailV * pstep, -0.8f, 0.8f);
        Matrix4f m = new Matrix4f(base).translate(0, 12.6f, -2.1f).scale(cs);
        int n = 11;
        float prevL = 0;
        for (int i = 0; i < n; i++) {
            float k = i / (float) (n - 1), L = 2.3f - 0.9f * k, r = 1.55f - 1.2f * k;
            m.translate(0, 0, i > 0 ? -prevL : 0);
            float ry = 0.10f * sin(t * 1.6f - i * 0.55f) * idle + 0.2f * sin(2 * phase - 0.6f - i * 0.6f) * walk + s.tailX * (0.12f + 0.04f * i);
            float rx = (i < 3 ? -0.15f : 0.09f) + 0.04f * sin(t * 1.4f - i * 0.45f) * idle + 0.07f * sin(4 * phase - i * 0.5f) * walk;
            m.rotateXYZ(rx, ry, 0);
            solid.col(TAIL);
            Shapes.bone(solid, new Matrix4f(m).scale(r, r, L).rotateX((float) -Math.PI / 2));
            if (i < n - 1) {
                Shapes.spike(glow, new Matrix4f(m).translate(0, r * 0.8f, -L * 0.5f).rotateX(-0.35f)
                        .scale(0.38f * (1 - k * 0.5f), 1.5f * (1 - k * 0.6f) + 0.4f, 0.38f * (1 - k * 0.5f)));
            } else {
                Shapes.spike(glow, new Matrix4f(m).translate(0, 0, -L).rotateX((float) -Math.PI / 2).scale(0.5f, 2.4f, 0.5f));
                for (int f = -1; f <= 1; f += 2) Shapes.spike(glow, new Matrix4f(m).translate(0, 0, -L).rotateXYZ((float) -Math.PI / 2, 0, f * 0.9f).scale(0.45f, 1.7f, 0.2f));
            }
            prevL = L;
        }
    }

    // ------------------------------------------------------------------ horns
    private static float[] hornPt(float t, int sg) {
        return new float[]{sg * (2.3f + 2.7f * t - 1.3f * t * t + 0.55f * t * sin(t * 7)), 8.2f + 5.2f * sin(t * 1.7f) - 3.0f * t * t * t,
                -0.5f - 6.6f * (1 - cos(t * 1.6f)) - 0.5f * t * sin(t * 5)};
    }

    /** Two goat horns growing up, curling back in waves and thinning to the tip, ribbed, pale ice. {@code base}: the head group. */
    public static void horns(Shapes.Out o, Matrix4f base) {
        int n = 18;
        for (int sg = -1; sg <= 1; sg += 2) {
            float[] prev = hornPt(0, sg);
            o.col(HORN);
            for (int i = 1; i <= n; i++) {
                float t = i / (float) n;
                float[] cur = hornPt(t, sg);
                float r = (1.15f * (1 - t) + 0.14f) * (i % 2 == 1 ? 0.86f : 1);
                Shapes.bone(o, Shapes.aim(base, prev, cur, r));
                prev = cur;
            }
            o.col(BONE);
            Shapes.knot(o, new Matrix4f(base).translate(sg * 2.3f, 8.1f, -0.5f).scale(1.35f, 0.8f, 1.35f));
        }
    }

    // ------------------------------------------------------------------ shield
    private static float[][] outline;

    /** The shield's outline (the page's path(): a notched top, curved sides meeting in a point), 24 steps per curve. */
    private static float[][] outline() {
        if (outline != null) return outline;
        List<float[]> pts = new ArrayList<>();
        pts.add(new float[]{0, 10.6f});
        pts.add(new float[]{3.4f, 10.0f});
        pts.add(new float[]{7.2f, 11.4f});
        bezier(pts, new float[]{7.2f, 11.4f}, new float[]{7.6f, 3.5f}, new float[]{6.6f, -4.5f}, new float[]{0, -11.6f});
        bezier(pts, new float[]{0, -11.6f}, new float[]{-6.6f, -4.5f}, new float[]{-7.6f, 3.5f}, new float[]{-7.2f, 11.4f});
        pts.add(new float[]{-3.4f, 10.0f});
        return outline = pts.toArray(new float[0][]);
    }

    private static void bezier(List<float[]> out, float[] a, float[] b, float[] c, float[] d) {
        for (int i = 1; i <= 24; i++) {
            float s = i / 24f, u = 1 - s;
            out.add(new float[]{u * u * u * a[0] + 3 * u * u * s * b[0] + 3 * u * s * s * c[0] + s * s * s * d[0],
                    u * u * u * a[1] + 3 * u * u * s * b[1] + 3 * u * s * s * c[1] + s * s * s * d[1]});
        }
    }

    private static float[] faceUV(float x, float y) {
        return new float[]{(512 + (x / 15 + 0.5f) * 256) / AT, (0.5f - y / 23) * 512 / AT};
    }

    private static float hash(int n) {
        int h = n * 374761393 + 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0xffffff) / (float) 0xffffff;
    }

    /**
     * The dragon-scale shield centred on its own origin (page pixels, front +z): a coat-of-arms shape of blue dragon
     * scales with frost cracks and a frost rim, a crown of glowing ice crystals, bone horns with ice tips at the
     * corners, ice thorns along the sides and icicles at the point; in the middle a dragon eye with a slit pupil looks
     * around, widens its pupil and blinks; the crystals pulse and seven ice shards circle the shield.
     */
    public static List<CompanionModel.Quad> shield(float t, Matrix4f toModel) {
        List<CompanionModel.Quad> out = new ArrayList<>(1400);
        Shapes.Out o = new Shapes.Out(out);
        float[][] ol = outline();
        int n = ol.length;
        // the extruded plate: front and back face (the scale picture), the bevelled rim in bone colour
        float[] c = {0, 1};
        float[][] front = new float[n + 2][], fuv = new float[n + 2][], back = new float[n + 2][], buv = new float[n + 2][];
        front[0] = new float[]{c[0], c[1], 1.9f};
        back[0] = new float[]{c[0], c[1], -0.1f};
        fuv[0] = faceUV(c[0], c[1]);
        buv[0] = fuv[0];
        for (int i = 0; i <= n; i++) {
            float[] p = ol[i % n];
            front[i + 1] = new float[]{p[0], p[1], 1.9f};
            back[n + 1 - i] = new float[]{p[0], p[1], -0.1f};
            fuv[i + 1] = faceUV(p[0], p[1]);
            buv[n + 1 - i] = fuv[i + 1];
        }
        Shapes.fan(o, toModel, front, fuv);
        Shapes.fan(o, toModel, back, buv);
        o.col(BONE);
        for (int i = 0; i < n; i++) {
            float[] a = ol[i], b = ol[(i + 1) % n];
            float[] na = normal(ol, i), nb = normal(ol, (i + 1) % n);
            float[] ao = {a[0] + na[0] * 0.5f, a[1] + na[1] * 0.5f, 0.9f}, bo = {b[0] + nb[0] * 0.5f, b[1] + nb[1] * 0.5f, 0.9f};
            Shapes.face2(o, toModel, new float[][]{{a[0], a[1], 1.9f}, {b[0], b[1], 1.9f}, bo, ao}, null);
            Shapes.face2(o, toModel, new float[][]{ao, bo, {b[0], b[1], -0.1f}, {a[0], a[1], -0.1f}}, null);
        }
        // the blue grip on the back: it reaches the hand, like the vanilla shield's handle (page z -7)
        o.col(TAIL);
        for (int sg = -1; sg <= 1; sg += 2) Shapes.bone(o, Shapes.aim(toModel, new float[]{0, sg * 3.2f, -0.1f}, new float[]{0, sg * 3.2f, -6}, 0.9f));
        Shapes.bone(o, Shapes.aim(toModel, new float[]{0, 3.2f, -6}, new float[]{0, -3.2f, -6}, 1.1f));
        o.col(BONE);
        for (int sg = -1; sg <= 1; sg += 2) {
            Shapes.knot(o, new Matrix4f(toModel).translate(0, sg * 3.2f, -6).scale(1.25f));
            Shapes.knot(o, new Matrix4f(toModel).translate(0, sg * 3.2f, -0.3f).scale(1.3f, 1.3f, 0.5f));
        }
        // bone ridge up and down the middle, ball joints
        Shapes.bone(o, Shapes.aim(toModel, new float[]{0, 10.0f, 1.9f}, new float[]{0, 6.4f, 1.9f}, 0.42f));
        Shapes.bone(o, Shapes.aim(toModel, new float[]{0, -1.6f, 1.9f}, new float[]{0, -9.6f, 1.9f}, 0.42f));
        for (float y : new float[]{6.6f, -1.4f, -9.6f}) Shapes.knot(o, new Matrix4f(toModel).translate(0, y, 1.9f).scale(0.6f));
        // the eye socket
        Shapes.knot(o, new Matrix4f(toModel).translate(0, 2, 1.7f).scale(3.4f, 2.3f, 0.9f));
        float pulse = 0.5f + 0.5f * sin(t * 2.1f);
        int crystal = Shapes.shade(CRYSTAL, 0.8f + 0.2f * pulse);
        o.col(crystal, true);
        for (int sg = -1; sg <= 1; sg += 2) Shapes.spike(o, new Matrix4f(toModel).translate(sg * 1.2f, 3.9f, 2.1f).rotateZ(-sg * 1.25f).scale(0.45f, 3.0f, 0.45f));
        // the dragon eye: glowing iris, slit pupil looking around, a blink every few seconds
        float bc = (t % 4.3f) / 4.3f, blink = bc < 0.04f ? sin(bc / 0.04f * Math.PI) : 0;
        int step = (int) Math.floor(t / 2.3f);
        float f = (t / 2.3f) - step, ef = Math.min(1, f * 6);
        float look = ((hash(step - 1) - 0.5f) * 1.5f) * (1 - ef * ef * (3 - 2 * ef)) + ((hash(step) - 0.5f) * 1.5f) * (ef * ef * (3 - 2 * ef));
        Matrix4f eye = new Matrix4f(toModel).translate(0, 2, 2.62f).scale(1, Math.max(0.06f, 1 - blink), 1);
        o.col(0xFFFFFFFF, true);
        int seg = 32;
        float[][] iris = new float[seg + 2][], iuv = new float[seg + 2][];
        iris[0] = new float[]{0, 0, 0};
        iuv[0] = new float[]{832 / AT, 64 / AT};
        for (int i = 0; i <= seg; i++) {
            double a = i * Math.PI * 2 / seg;
            iris[i + 1] = new float[]{(float) Math.cos(a) * 2.5f, (float) Math.sin(a) * 1.6f, 0};
            iuv[i + 1] = new float[]{(832 + (float) Math.cos(a) * 63) / AT, (64 - (float) Math.sin(a) * 63) / AT};
        }
        Shapes.fan(o, eye, iris, iuv);
        o.col(0xFF020610, true);
        Shapes.ring(o, new Matrix4f(eye).translate(look, 0, 0.03f).scale(0.3f + 0.12f * (0.5f + 0.5f * sin(t * 0.9f)), 1.4f, 1), 0, 1, 20);
        o.col(0xFFFFFFFF, true);
        Shapes.ring(o, new Matrix4f(eye).translate(0.7f, 0.55f, 0.05f), 0, 0.28f, 10);
        // ice crystal crown, horns at the corners, icicles at the point, thorns along the sides
        o.col(crystal, true);
        crystalAt(o, toModel, 0, 10.4f, 0, 0.9f, 4.2f);
        crystalAt(o, toModel, -1.1f, 10.2f, 0.35f, 0.6f, 2.8f);
        crystalAt(o, toModel, 1.1f, 10.2f, -0.35f, 0.6f, 2.8f);
        crystalAt(o, toModel, -4.6f, 10.4f, 0.15f, 0.55f, 2.2f);
        crystalAt(o, toModel, 4.6f, 10.4f, -0.15f, 0.55f, 2.2f);
        for (int sg = -1; sg <= 1; sg += 2) {
            float[] hb = {sg * 6.9f, 11.0f, 0.9f}, hm = {sg * 8.6f, 13.6f, 0.6f}, ht = {sg * 8.2f, 16.4f, 0.2f};
            o.col(BONE);
            Shapes.bone(o, Shapes.aim(toModel, hb, hm, 0.75f));
            o.col(SPIKE, true);
            Shapes.spike(o, Shapes.aim(toModel, hm, ht, 0.55f));
            o.col(crystal, true);
            float[][] th = {{6.9f, 6}, {6.6f, 0}, {5.5f, -5.5f}};
            for (int j = 0; j < 3; j++) crystalAt(o, toModel, sg * th[j][0], th[j][1], -sg * ((float) Math.PI / 2 - 0.15f - j * 0.25f), 0.42f, 1.7f);
        }
        crystalAt(o, toModel, 0, -11.2f, (float) Math.PI, 0.7f, 3.6f);
        crystalAt(o, toModel, -0.9f, -10.2f, (float) Math.PI + 0.4f, 0.4f, 2.0f);
        crystalAt(o, toModel, 0.9f, -10.2f, (float) Math.PI - 0.4f, 0.4f, 2.0f);
        // circling ice shards
        for (int i = 0; i < 7; i++) {
            float a = (float) (i / 7.0 * Math.PI * 2) + t * (0.6f + 0.15f * (i % 3));
            Shapes.octa(o, new Matrix4f(toModel).translate(cos(a) * 9.6f, sin(a) * 13.4f + 0.5f, 2.2f + sin(t * 1.7f + i) * 0.8f)
                    .rotateXYZ(t * 1.3f + i, t * 2.1f + i, 0).scale(0.45f, 0.9f, 0.45f));
        }
        return out;
    }

    private static void crystalAt(Shapes.Out o, Matrix4f m, float x, float y, float rz, float sx, float len) {
        Shapes.spike(o, new Matrix4f(m).translate(x, y, 0.9f).rotateZ(rz).scale(sx, len, sx));
    }

    private static float[] normal(float[][] ol, int i) {
        float[] a = ol[(i - 1 + ol.length) % ol.length], b = ol[(i + 1) % ol.length];
        float dx = b[0] - a[0], dy = b[1] - a[1], l = (float) Math.hypot(dx, dy);
        if (l == 0) return new float[]{0, 0};
        // the outline runs clockwise: the outside is to the left of the direction of travel
        return new float[]{dy / l, -dx / l};
    }

    // ------------------------------------------------------------------ snowflakes
    /**
     * Up to 90 small snowflakes come loose from the skin between the wrist and the finger tips, sink slowly, tumble and
     * drift back; more (about 16 a second) and faster back while walking, only a few at rest. World blocks.
     * {@code active}: the wings are on and were posed by {@link #wings} this frame.
     */
    public static void snow(State s, boolean active, float walk, float burst, double px, double py, double pz, float bodyYaw) {
        float dt = s.dt;
        double ry = -Math.toRadians(bodyYaw), c = Math.cos(ry), sn = Math.sin(ry);
        s.snowAcc += (active ? 1.5f + (16 - 1.5f) * walk + burst * 22 : 0) * dt;
        while (s.snowAcc >= 1) {
            s.snowAcc -= 1;
            if (s.snow.size() >= 90 || s.poses[0] == null) continue;
            int w = s.rnd.nextBoolean() ? 0 : 1;
            Pose p = s.poses[w];
            int i = s.rnd.nextInt(4), j = Math.min(3, i + 1);
            float mix = s.rnd.nextFloat() * 0.5f, k = 0.3f + s.rnd.nextFloat() * 0.7f;
            float[] a = p.Wr, b = p.T[i], c2 = p.T[j];
            float tx = b[0] + (c2[0] - b[0]) * mix, ty = b[1] + (c2[1] - b[1]) * mix, tz = b[2] + (c2[2] - b[2]) * mix;
            // inner[] maps to the body bone's model space; the page's player space is what we need here
            Vector3f at = new Matrix4f(FeatherPack.bone(0, 24, 0)).invert().mul(s.inner[w])
                    .transformPosition(new Vector3f(a[0] + (tx - a[0]) * k, a[1] + (ty - a[1]) * k, a[2] + (tz - a[2]) * k - 0.3f));
            Flake f = new Flake();
            f.x = px + (at.x * c + at.z * sn) / 16;
            f.y = py + at.y / 16;
            f.z = pz + (-at.x * sn + at.z * c) / 16;
            f.life = 2.4f + s.rnd.nextFloat() * 2.0f;
            f.size = 1.4f + s.rnd.nextFloat() * 1.4f;
            f.ph = s.rnd.nextFloat() * 6.28f;
            f.rot = s.rnd.nextFloat() * 6.28f;
            f.spin = (s.rnd.nextFloat() - 0.5f) * 3;
            float lx = (w == 0 ? 1 : -1) * (0.2f + s.rnd.nextFloat()), ly = -(0.7f + s.rnd.nextFloat() * 1.3f),
                    lz = -(0.5f + s.rnd.nextFloat() * 1.4f) - walk * (5 + s.rnd.nextFloat() * 5);
            f.vx = (float) (lx * c + lz * sn);
            f.vy = ly;
            f.vz = (float) (-lx * sn + lz * c);
            s.snow.add(f);
        }
        for (int i = s.snow.size() - 1; i >= 0; i--) {
            Flake f = s.snow.get(i);
            f.age += dt;
            float k = f.age / f.life;
            if (k >= 1 || f.y < py - 2 || f.y > py + 5) {
                s.snow.remove(i);
                continue;
            }
            f.x += (f.vx + sin(f.age * 2.2f + f.ph) * 0.9f) * dt / 16;
            f.y += f.vy * dt / 16;
            f.z += (f.vz + cos(f.age * 1.7f + f.ph) * 0.5f) * dt / 16;
            f.rot += f.spin * dt;
        }
    }

    /** The snowflakes facing the camera ({@code right}, {@code up}: the camera's axes in world space), relative to (ox, oy, oz). */
    public static List<CompanionModel.Quad> snowQuads(State s, double ox, double oy, double oz, float[] right, float[] up) {
        List<CompanionModel.Quad> out = new ArrayList<>(s.snow.size() * 2);
        Shapes.Out o = new Shapes.Out(out).col(0xFFFFFFFF, true);
        float u0 = 768 / AT, v0 = 128 / AT, u1 = 832 / AT, v1 = 192 / AT;
        for (Flake f : s.snow) {
            float k = f.age / f.life, h = f.size * Math.min(1, Math.min(k * 6, (1 - k) * 3)) / 16 / 2;
            float cr = cos(f.rot), sr = sin(f.rot);
            float rx = (right[0] * cr + up[0] * sr) * h, ry = (right[1] * cr + up[1] * sr) * h, rz = (right[2] * cr + up[2] * sr) * h;
            float ux = (-right[0] * sr + up[0] * cr) * h, uy = (-right[1] * sr + up[1] * cr) * h, uz = (-right[2] * sr + up[2] * cr) * h;
            float x = (float) (f.x - ox), y = (float) (f.y - oy), z = (float) (f.z - oz);
            Shapes.face2(o, new Matrix4f(), new float[][]{{x - rx + ux, y - ry + uy, z - rz + uz}, {x + rx + ux, y + ry + uy, z + rz + uz},
                    {x + rx - ux, y + ry - uy, z + rz - uz}, {x - rx - ux, y - ry - uy, z - rz - uz}}, new float[][]{{u0, v0}, {u1, v0}, {u1, v1}, {u0, v1}});
        }
        return out;
    }

    public static boolean hasSnow(State s) {
        return !s.snow.isEmpty();
    }
}
