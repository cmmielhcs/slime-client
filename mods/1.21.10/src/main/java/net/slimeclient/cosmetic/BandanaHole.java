package net.slimeclient.cosmetic;

import java.util.ArrayList;
import java.util.List;

/**
 * The tiny black hole on the ULTRA bandana's knot: a black core with a photon ring and an accretion disk
 * that spins around it, tilted and wobbling. Independent of Minecraft's render API (identical in every
 * mod project). Texture regions: see makeUltraBandana in tools/gen-cosmetics.js.
 */
public final class BandanaHole {
    private BandanaHole() {}

    private static final float PX = 1f / 16f, TAU = (float) (Math.PI * 2);
    private static final int SEG = 24;
    private static final float RING_U0 = 32 / 64f, RING_U1 = 1f, RING_V0 = 8 / 32f, RING_V1 = 16 / 32f;
    private static final float CORE_U0 = 32 / 64f, CORE_U1 = 40 / 64f, CORE_V0 = 16 / 32f, CORE_V1 = 24 / 32f;

    /** Quads around the centre (cx, cy, cz) in head model space; {@code time} in seconds. */
    public static List<CompanionModel.Quad> build(float cx, float cy, float cz, float time) {
        List<CompanionModel.Quad> out = new ArrayList<>(SEG * 2 + 2);
        // core disc facing backwards (+z), slightly bigger than the knot, so it reads as a sphere from behind
        float cr = 1.25f * PX;
        CompanionModel.Quad core = new CompanionModel.Quad();
        set(core, 0, cx - cr, cy - cr, cz, CORE_U0, CORE_V0);
        set(core, 1, cx + cr, cy - cr, cz, CORE_U1, CORE_V0);
        set(core, 2, cx + cr, cy + cr, cz, CORE_U1, CORE_V1);
        set(core, 3, cx - cr, cy + cr, cz, CORE_U0, CORE_V1);
        core.nz = 1;
        out.add(core);
        // the disk: tilted, slowly precessing, the ring itself spinning fast
        float tilt = 1.15f + 0.12f * (float) Math.sin(time * 1.3f), spin = time * 3.2f, yaw = 0.35f * (float) Math.sin(time * 0.7f);
        float ct = (float) Math.cos(tilt), st = (float) Math.sin(tilt), cyw = (float) Math.cos(yaw), syw = (float) Math.sin(yaw);
        float rIn = 1.5f * PX, rOut = 3.6f * PX;
        for (int s = 0; s < SEG; s++) {
            float a0 = TAU * s / SEG + spin, a1 = TAU * (s + 1) / SEG + spin;
            float u0 = RING_U0 + (RING_U1 - RING_U0) * s / SEG, u1 = RING_U0 + (RING_U1 - RING_U0) * (s + 1) / SEG;
            CompanionModel.Quad q = new CompanionModel.Quad();
            float[][] p = {{rIn, a0, u0, RING_V0}, {rIn, a1, u1, RING_V0}, {rOut, a1, u1, RING_V1}, {rOut, a0, u0, RING_V1}};
            for (int k = 0; k < 4; k++) {
                float r = p[k][0], a = p[k][1];
                float x = r * (float) Math.cos(a), y = r * (float) Math.sin(a) * ct, z = r * (float) Math.sin(a) * st;
                set(q, k, cx + x * cyw + z * syw, cy + y, cz - x * syw + z * cyw, p[k][2], p[k][3]);
            }
            q.ny = -st;
            q.nz = ct;
            out.add(q);
        }
        return out;
    }

    private static void set(CompanionModel.Quad q, int k, float x, float y, float z, float u, float v) {
        q.pos[k * 3] = x;
        q.pos[k * 3 + 1] = y;
        q.pos[k * 3 + 2] = z;
        q.uv[k * 2] = u;
        q.uv[k * 2 + 1] = v;
    }
}
