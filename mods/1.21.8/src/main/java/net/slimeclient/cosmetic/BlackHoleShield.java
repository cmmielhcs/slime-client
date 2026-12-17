package net.slimeclient.cosmetic;

import java.util.ArrayList;
import java.util.List;

/**
 * The ULTRA shield "Event Horizon": a round black hole instead of a shield plate, independent of
 * Minecraft's render API (identical in every mod project). Built in the vanilla shield model's space
 * (pixels, the front faces -z):
 *   - the front is a funnel: the accretion disk sinks toward a black centre, and its texture twists
 *     faster the deeper it goes, so matter visibly spirals in
 *   - a rim around the edge and a flat back (the side you see in first person) with its own vortex
 *   - a tilted accretion ring spinning around the plate and sparks falling into the hole
 * Texture layout: see makeRoundShield in tools/gen-cosmetics.js.
 */
public final class BlackHoleShield {
    private BlackHoleShield() {}

    private static final float PX = 1f / 16f, TAU = (float) (Math.PI * 2);
    private static final float R = 9f, CORE = 1.7f, FRONT = -2.6f, DEPTH = 2.9f, BACK = 0.4f;
    private static final int SEG = 36, RINGS = 8;
    // texture regions (fractions of the 64x64 layout)
    private static final float DISK_U = 16 / 64f, DISK_V = 32 / 64f, DISK_HALF = 16 / 64f * 0.985f;
    private static final float RING_U0 = 32 / 64f, RING_U1 = 1f, RING_V0 = 16 / 64f, RING_V1 = 24 / 64f;
    private static final float RIM_U0 = 32 / 64f, RIM_U1 = 1f, RIM_V0 = 24 / 64f, RIM_V1 = 28 / 64f;
    private static final float SPARK_U0 = 16 / 64f, SPARK_U1 = 24 / 64f, SPARK_V0 = 0, SPARK_V1 = 8 / 64f;

    private static float depthAt(float r) {
        float k = 1 - r / R;
        return FRONT + DEPTH * k * k;
    }

    /**
     * Rotation of the texture at radius r. The disk turns as a whole (an angle that grows with time but is the
     * same for every ring – different speeds per ring would wind the spiral up tighter forever until it turns
     * into rings) plus a fixed spiral twist that is stronger toward the centre; the texture's own frames make
     * the matter flow inward.
     */
    private static float twist(float r, float time) {
        float k = 1 - r / R;
        return -(time * 0.7f) % TAU - 2.4f * k * k;
    }

    /** All quads for the given time (seconds). {@code bright} quads glow at full brightness. */
    public static List<CompanionModel.Quad> build(float time) {
        List<CompanionModel.Quad> out = new ArrayList<>(SEG * (RINGS + 6) + 64);
        // front funnel
        for (int i = 0; i < RINGS; i++) {
            float r0 = R - (R - CORE) * i / RINGS, r1 = R - (R - CORE) * (i + 1) / RINGS;
            for (int s = 0; s < SEG; s++) {
                float a0 = TAU * s / SEG, a1 = TAU * (s + 1) / SEG;
                CompanionModel.Quad q = quad(true);
                funnelVertex(q, 0, r0, a0, time);
                funnelVertex(q, 1, r0, a1, time);
                funnelVertex(q, 2, r1, a1, time);
                funnelVertex(q, 3, r1, a0, time);
                // one normal for the whole funnel: per-ring normals light each ring differently and the disk
                // turns into a target; the depth shows through the geometry and the texture's own shading
                q.nz = -1;
                out.add(q);
            }
        }
        // the black centre at the bottom of the funnel
        for (int s = 0; s < SEG; s++) {
            float a0 = TAU * s / SEG, a1 = TAU * (s + 1) / SEG;
            CompanionModel.Quad q = quad(true);
            float z = depthAt(CORE);
            set(q, 0, 0, 0, z, DISK_U, DISK_V);
            set(q, 1, 0, 0, z, DISK_U, DISK_V);
            set(q, 2, CORE * cos(a1), CORE * sin(a1), z, DISK_U, DISK_V);
            set(q, 3, CORE * cos(a0), CORE * sin(a0), z, DISK_U, DISK_V);
            q.nz = -1;
            out.add(q);
        }
        // rim
        for (int s = 0; s < SEG; s++) {
            float a0 = TAU * s / SEG, a1 = TAU * (s + 1) / SEG;
            float u0 = RIM_U0 + (RIM_U1 - RIM_U0) * s / SEG, u1 = RIM_U0 + (RIM_U1 - RIM_U0) * (s + 1) / SEG;
            CompanionModel.Quad q = quad(false);
            set(q, 0, R * cos(a0), R * sin(a0), FRONT, u0, RIM_V0);
            set(q, 1, R * cos(a1), R * sin(a1), FRONT, u1, RIM_V0);
            set(q, 2, R * cos(a1), R * sin(a1), BACK, u1, RIM_V1);
            set(q, 3, R * cos(a0), R * sin(a0), BACK, u0, RIM_V1);
            q.nx = cos((a0 + a1) / 2);
            q.ny = sin((a0 + a1) / 2);
            q.nz = 0;
            out.add(q);
        }
        // flat back with the vortex turning the other way
        for (int s = 0; s < SEG; s++) {
            float a0 = TAU * s / SEG, a1 = TAU * (s + 1) / SEG;
            for (int i = 0; i < 3; i++) {
                float r0 = R * (3 - i) / 3f, r1 = R * (2 - i) / 3f;
                CompanionModel.Quad q = quad(true);
                backVertex(q, 0, r0, a0, time);
                backVertex(q, 1, r0, a1, time);
                backVertex(q, 2, r1, a1, time);
                backVertex(q, 3, r1, a0, time);
                q.nz = 1;
                out.add(q);
            }
        }
        // tilted accretion ring spinning around the plate (both faces, so it shows from every side)
        float tilt = (float) Math.toRadians(70), ct = cos(tilt), st = sin(tilt), spin = time * 2.2f;
        float rIn = R + 0.3f, rOut = R + 2.9f, zc = FRONT - 0.4f;
        for (int s = 0; s < SEG; s++) {
            // the ring itself turns (its streaks move with it)
            float a0 = TAU * s / SEG + spin, a1 = TAU * (s + 1) / SEG + spin;
            float u0 = RING_U0 + (RING_U1 - RING_U0) * s / SEG, u1 = RING_U0 + (RING_U1 - RING_U0) * (s + 1) / SEG;
            for (int face = 0; face < 2; face++) {
                CompanionModel.Quad q = quad(true);
                float[][] p = {{rIn, a0, u0, RING_V0}, {rIn, a1, u1, RING_V0}, {rOut, a1, u1, RING_V1}, {rOut, a0, u0, RING_V1}};
                for (int k = 0; k < 4; k++) {
                    int idx = face == 0 ? k : 3 - k;
                    float r = p[idx][0], a = p[idx][1];
                    // the ring lies in a plane tilted around x, nearly edge-on to the viewer
                    float x = r * cos(a), y = r * sin(a) * ct, z = zc + r * sin(a) * st;
                    set(q, k, x, y, z, p[idx][2], p[idx][3]);
                }
                q.nx = 0;
                q.ny = face == 0 ? -st : st;
                q.nz = face == 0 ? ct : -ct;
                q.color = 0xF0FFFFFF;
                out.add(q);
            }
        }
        // sparks spiralling in over the front
        for (int i = 0; i < 16; i++) {
            float f = frac(time * 0.32f + i * 0.618f), r = R * 1.35f * (1 - f) + CORE;
            float a = i * 2.39996f + 2.2f / (r / R + 0.15f) + time * 0.9f;
            float x = r * cos(a), y = r * sin(a), z = (r < R ? depthAt(r) : FRONT) - 0.35f, s = 0.55f + 0.35f * (1 - f);
            CompanionModel.Quad q = quad(true);
            set(q, 0, x - s, y - s, z, SPARK_U0, SPARK_V0);
            set(q, 1, x + s, y - s, z, SPARK_U1, SPARK_V0);
            set(q, 2, x + s, y + s, z, SPARK_U1, SPARK_V1);
            set(q, 3, x - s, y + s, z, SPARK_U0, SPARK_V1);
            int alpha = (int) (255 * Math.min(1, f * 6) * Math.min(1, (1 - f) * 4));
            q.color = (alpha << 24) | (i % 3 == 0 ? 0xD8A8FF : 0xFFD9A0);
            q.nz = -1;
            out.add(q);
        }
        return out;
    }

    private static void funnelVertex(CompanionModel.Quad q, int k, float r, float a, float time) {
        float ta = a + twist(r, time), rr = r / R * DISK_HALF;
        set(q, k, r * cos(a), r * sin(a), depthAt(r), DISK_U + rr * cos(ta), DISK_V + rr * sin(ta));
    }

    private static void backVertex(CompanionModel.Quad q, int k, float r, float a, float time) {
        float ta = -a - twist(r, time), rr = r / R * DISK_HALF;
        set(q, k, r * cos(a), r * sin(a), BACK, DISK_U + rr * cos(ta), DISK_V + rr * sin(ta));
    }

    private static CompanionModel.Quad quad(boolean bright) {
        CompanionModel.Quad q = new CompanionModel.Quad();
        q.bright = bright;
        return q;
    }

    private static void set(CompanionModel.Quad q, int k, float x, float y, float z, float u, float v) {
        q.pos[k * 3] = x * PX;
        q.pos[k * 3 + 1] = y * PX;
        q.pos[k * 3 + 2] = z * PX;
        q.uv[k * 2] = u;
        q.uv[k * 2 + 1] = v;
    }

    private static float frac(float v) {
        return v - (float) Math.floor(v);
    }

    private static float cos(float a) {
        return (float) Math.cos(a);
    }

    private static float sin(float a) {
        return (float) Math.sin(a);
    }
}
