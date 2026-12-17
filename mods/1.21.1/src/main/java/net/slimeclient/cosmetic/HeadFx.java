package net.slimeclient.cosmetic;

import java.util.ArrayList;
import java.util.List;

/**
 * The two mythic "bandanas" that are 3D pieces instead: a glowing Halo hovering above the head and the
 * Inferno Crown, a ring of flickering flames around it. Independent of Minecraft's render API (identical
 * in every mod project); quads are in head model space (pixels / 16, -y is up). Every quad glows.
 * Texture regions: see makeFxBandana in tools/gen-cosmetics.js.
 */
public final class HeadFx {
    private HeadFx() {}

    private static final float PX = 1f / 16f, TAU = (float) (Math.PI * 2);
    private static final float STRIP_V0 = 0, STRIP_V1 = 8 / 32f;
    private static final float[] SPARK = {0, 8 / 32f, 8 / 64f, 16 / 32f}, EMBER = {8 / 64f, 8 / 32f, 16 / 64f, 16 / 32f};
    private static final float[] FLAME = {16 / 64f, 8 / 32f, 32 / 64f, 1};

    /** {@code helmet}: the head is drawn bigger with a helmet, so everything sits a little further out. */
    public static List<CompanionModel.Quad> build(String kind, float time, boolean helmet) {
        List<CompanionModel.Quad> out = new ArrayList<>(96);
        float grow = helmet ? 1.15f : 1;
        if ("halo".equals(kind)) halo(out, time, grow);
        else if ("firering".equals(kind)) fire(out, time, grow);
        else if ("chip".equals(kind)) chip(out, time, grow);
        return out;
    }

    /** The Poker Chip: a thick coin floating above the head like the halo, turning and tilting slowly. */
    private static void chip(List<CompanionModel.Quad> out, float time, float grow) {
        float cy = -12.4f * grow + (float) Math.sin(time * 1.8f) * 0.45f, r = 3.4f, half = 0.55f;
        float spin = time * 1.4f, tilt = 0.5f + 0.12f * (float) Math.sin(time * 0.9f);
        float ct = (float) Math.cos(tilt), st = (float) Math.sin(tilt), cs = (float) Math.cos(spin), ss = (float) Math.sin(spin);
        int seg = 28;
        for (int s = 0; s < seg; s++) {
            float a0 = TAU * s / seg, a1 = TAU * (s + 1) / seg;
            for (int face = 0; face < 2; face++) {
                float z = face == 0 ? -half : half;
                CompanionModel.Quad q = new CompanionModel.Quad();
                chipPoint(q, 0, 0, 0, z, cy, ct, st, cs, ss, 8 / 64f, 16 / 32f);
                chipPoint(q, 1, 0, 0, z, cy, ct, st, cs, ss, 8 / 64f, 16 / 32f);
                float b0 = face == 0 ? a1 : a0, b1 = face == 0 ? a0 : a1;
                chipPoint(q, 2, r * (float) Math.cos(b0), r * (float) Math.sin(b0), z, cy, ct, st, cs, ss,
                        8 / 64f + 8 / 64f * 0.98f * (float) Math.cos(b0), 16 / 32f + 8 / 32f * 0.98f * (float) Math.sin(b0));
                chipPoint(q, 3, r * (float) Math.cos(b1), r * (float) Math.sin(b1), z, cy, ct, st, cs, ss,
                        8 / 64f + 8 / 64f * 0.98f * (float) Math.cos(b1), 16 / 32f + 8 / 32f * 0.98f * (float) Math.sin(b1));
                q.ny = -1;
                out.add(q);
            }
            // the edge, striped red and white
            float u0 = (float) s / seg, u1 = (float) (s + 1) / seg;
            CompanionModel.Quad e = new CompanionModel.Quad();
            chipPoint(e, 0, r * (float) Math.cos(a0), r * (float) Math.sin(a0), -half, cy, ct, st, cs, ss, u0, 0);
            chipPoint(e, 1, r * (float) Math.cos(a1), r * (float) Math.sin(a1), -half, cy, ct, st, cs, ss, u1, 0);
            chipPoint(e, 2, r * (float) Math.cos(a1), r * (float) Math.sin(a1), half, cy, ct, st, cs, ss, u1, 4 / 32f);
            chipPoint(e, 3, r * (float) Math.cos(a0), r * (float) Math.sin(a0), half, cy, ct, st, cs, ss, u0, 4 / 32f);
            e.nx = (float) Math.cos((a0 + a1) / 2);
            e.nz = (float) Math.sin((a0 + a1) / 2);
            out.add(e);
        }
        // a few glints drifting around it
        for (int k = 0; k < 5; k++) {
            float f = frac(time * 0.4f + k * 0.618f), a = k * 2.39996f + time * 0.7f;
            cross(out, 4.6f * (float) Math.cos(a), cy - 0.5f - f * 2.5f, 4.6f * (float) Math.sin(a), 0.45f, SPARK_CHIP, (float) Math.sin(Math.PI * f));
        }
    }

    private static final float[] SPARK_CHIP = {16 / 64f, 8 / 32f, 24 / 64f, 16 / 32f};

    /** A point on the chip (its own x, y in the disc, z across its thickness), tilted, spun and lifted to cy. */
    private static void chipPoint(CompanionModel.Quad q, int k, float x, float y, float z, float cy, float ct, float st,
                                  float cs, float ss, float u, float v) {
        // the disc stands upright (its face toward -z), tilted back by `tilt` and turned about the vertical axis
        float y1 = y * ct - z * st, z1 = y * st + z * ct;
        float x2 = x * cs + z1 * ss, z2 = -x * ss + z1 * cs;
        set(q, k, x2, cy + y1, z2, u, v);
    }

    private static void halo(List<CompanionModel.Quad> out, float time, float grow) {
        float y = -11.2f * grow + (float) Math.sin(time * 1.8f) * 0.45f, tiltX = 0.12f * (float) Math.sin(time * 0.9f), tiltZ = 0.1f * (float) Math.cos(time * 0.7f);
        float rIn = 3.3f * grow, rOut = 4.7f * grow, half = 0.45f;
        int seg = 40;
        for (int s = 0; s < seg; s++) {
            float a0 = TAU * s / seg + time * 0.5f, a1 = TAU * (s + 1) / seg + time * 0.5f;
            float u0 = (float) s / seg, u1 = (float) (s + 1) / seg;
            // top and bottom of the band, plus its outer rim, so it has thickness from any angle
            for (float face : new float[]{-half, half}) {
                CompanionModel.Quad q = new CompanionModel.Quad();
                ring(q, 0, rIn, a0, y + face, tiltX, tiltZ, u0, STRIP_V0);
                ring(q, 1, rIn, a1, y + face, tiltX, tiltZ, u1, STRIP_V0);
                ring(q, 2, rOut, a1, y + face, tiltX, tiltZ, u1, STRIP_V1);
                ring(q, 3, rOut, a0, y + face, tiltX, tiltZ, u0, STRIP_V1);
                q.ny = face < 0 ? -1 : 1;
                out.add(q);
            }
            CompanionModel.Quad rim = new CompanionModel.Quad();
            ring(rim, 0, rOut, a0, y - half, tiltX, tiltZ, u0, STRIP_V0 + 0.06f);
            ring(rim, 1, rOut, a1, y - half, tiltX, tiltZ, u1, STRIP_V0 + 0.06f);
            ring(rim, 2, rOut, a1, y + half, tiltX, tiltZ, u1, STRIP_V1 - 0.06f);
            ring(rim, 3, rOut, a0, y + half, tiltX, tiltZ, u0, STRIP_V1 - 0.06f);
            rim.nx = (float) Math.cos((a0 + a1) / 2);
            rim.nz = (float) Math.sin((a0 + a1) / 2);
            out.add(rim);
        }
        // sparks drifting around and above it
        for (int k = 0; k < 8; k++) {
            float f = frac(time * 0.35f + k * 0.618f), a = k * 2.39996f + time * 0.8f, r = (4 + (float) Math.sin(k * 3.1f) * 0.8f) * grow;
            float alpha = (float) Math.sin(Math.PI * f);
            cross(out, r * (float) Math.cos(a), y - 0.5f - f * 3.5f, r * (float) Math.sin(a), 0.5f + 0.4f * alpha, SPARK, alpha);
        }
    }

    private static void fire(List<CompanionModel.Quad> out, float time, float grow) {
        int n = 11;
        float r = 5.3f * grow, base = -7.4f * grow;
        for (int k = 0; k < n; k++) {
            float a = TAU * k / n + time * 0.25f;
            // each flame licks up and down on its own rhythm
            float flick = 0.75f + 0.25f * (float) Math.sin(time * 9 + k * 2.3f) + 0.12f * (float) Math.sin(time * 23 + k);
            float h = (4.2f + (k % 3) * 0.9f) * flick * grow, w = 1.7f * grow;
            float x = r * (float) Math.cos(a), z = r * (float) Math.sin(a);
            for (int c = 0; c < 2; c++) {
                // two crossed quads per flame, one along the ring and one across it
                float ang = a + (c == 0 ? (float) Math.PI / 2 : 0), dx = (float) Math.cos(ang) * w / 2, dz = (float) Math.sin(ang) * w / 2;
                CompanionModel.Quad q = new CompanionModel.Quad();
                set(q, 0, x - dx, base, z - dz, FLAME[0], FLAME[3]);
                set(q, 1, x + dx, base, z + dz, FLAME[2], FLAME[3]);
                set(q, 2, x + dx * 0.8f, base - h, z + dz * 0.8f, FLAME[2], FLAME[1]);
                set(q, 3, x - dx * 0.8f, base - h, z - dz * 0.8f, FLAME[0], FLAME[1]);
                q.nx = (float) Math.cos(ang - Math.PI / 2);
                q.nz = (float) Math.sin(ang - Math.PI / 2);
                q.ny = 0;
                out.add(q);
            }
        }
        // embers rising out of the ring
        for (int k = 0; k < 10; k++) {
            float f = frac(time * 0.7f + k * 0.618f), a = k * 2.1f + time * 0.4f, rr = r + (float) Math.sin(k * 1.7f + time) * 0.8f;
            cross(out, rr * (float) Math.cos(a), base - 2 - f * 7, rr * (float) Math.sin(a), 0.6f * (1 - f) + 0.2f, EMBER, 1 - f);
        }
    }

    /** A point on a tilted ring at radius r and angle a, height y. */
    private static void ring(CompanionModel.Quad q, int k, float r, float a, float y, float tiltX, float tiltZ, float u, float v) {
        float x = r * (float) Math.cos(a), z = r * (float) Math.sin(a);
        set(q, k, x, y + z * tiltX + x * tiltZ, z, u, v);
    }

    /** A sprite as two crossed quads, so it shows from every side. */
    private static void cross(List<CompanionModel.Quad> out, float x, float y, float z, float s, float[] uv, float alpha) {
        for (int c = 0; c < 2; c++) {
            CompanionModel.Quad q = new CompanionModel.Quad();
            float dx = c == 0 ? s : 0, dz = c == 0 ? 0 : s;
            set(q, 0, x - dx, y + s, z - dz, uv[0], uv[3]);
            set(q, 1, x + dx, y + s, z + dz, uv[2], uv[3]);
            set(q, 2, x + dx, y - s, z + dz, uv[2], uv[1]);
            set(q, 3, x - dx, y - s, z - dz, uv[0], uv[1]);
            q.color = (Math.round(Math.max(0, Math.min(1, alpha)) * 255) << 24) | 0xFFFFFF;
            q.nz = c == 0 ? 1 : 0;
            q.nx = c == 0 ? 0 : 1;
            out.add(q);
        }
    }

    private static float frac(float v) {
        return v - (float) Math.floor(v);
    }

    private static void set(CompanionModel.Quad q, int k, float x, float y, float z, float u, float v) {
        q.pos[k * 3] = x * PX;
        q.pos[k * 3 + 1] = y * PX;
        q.pos[k * 3 + 2] = z * PX;
        q.uv[k * 2] = u;
        q.uv[k * 2 + 1] = v;
    }
}
