package net.slimeclient.cosmetic;

import java.util.ArrayList;
import java.util.List;

/**
 * The mythic shield "Lucky Wheel": a round prize wheel instead of a plate, independent of Minecraft's
 * render API (identical in every mod project). Built in the vanilla shield model's space (pixels, the
 * front faces -z): the wheel face (its texture frames turn it), a gold rim with a ring of bulbs blinking
 * in a chase, a red pointer at the top and a flat back. Texture regions: see makeWheelShield in
 * tools/gen-cosmetics.js.
 */
public final class WheelShield {
    private WheelShield() {}

    private static final float PX = 1f / 16f, TAU = (float) (Math.PI * 2);
    private static final float R = 9.5f, FRONT = -2.4f, BACK = -0.6f;
    private static final int SEG = 40, BULBS = 16;
    private static final float FACE_U = 16 / 64f, FACE_V = 32 / 64f, FACE_HALF = 16 / 64f * 0.985f;
    private static final float[] WHITE = {42 / 64f, 28 / 64f, 44 / 64f, 30 / 64f};

    public static List<CompanionModel.Quad> build(float time) {
        List<CompanionModel.Quad> out = new ArrayList<>(SEG * 3 + BULBS * 6 + 12);
        for (int s = 0; s < SEG; s++) {
            float a0 = TAU * s / SEG, a1 = TAU * (s + 1) / SEG;
            // front and back: fans of the face texture (the back mirrored, so it reads the right way round)
            for (int side = 0; side < 2; side++) {
                boolean front = side == 0;
                float z = front ? FRONT : BACK, m = front ? 1 : -1;
                CompanionModel.Quad q = new CompanionModel.Quad();
                set(q, 0, 0, 0, z, FACE_U, FACE_V);
                set(q, 1, 0, 0, z, FACE_U, FACE_V);
                set(q, 2, R * cos(front ? a1 : a0), R * sin(front ? a1 : a0), z, FACE_U + m * FACE_HALF * cos(front ? a1 : a0), FACE_V + FACE_HALF * sin(front ? a1 : a0));
                set(q, 3, R * cos(front ? a0 : a1), R * sin(front ? a0 : a1), z, FACE_U + m * FACE_HALF * cos(front ? a0 : a1), FACE_V + FACE_HALF * sin(front ? a0 : a1));
                q.nz = front ? -1 : 1;
                out.add(q);
            }
            // gold rim
            float u0 = 32 / 64f + 32 / 64f * s / SEG, u1 = 32 / 64f + 32 / 64f * (s + 1) / SEG;
            CompanionModel.Quad rim = new CompanionModel.Quad();
            set(rim, 0, R * cos(a0), R * sin(a0), FRONT, u0, 24 / 64f);
            set(rim, 1, R * cos(a1), R * sin(a1), FRONT, u1, 24 / 64f);
            set(rim, 2, R * cos(a1), R * sin(a1), BACK, u1, 28 / 64f);
            set(rim, 3, R * cos(a0), R * sin(a0), BACK, u0, 28 / 64f);
            rim.nx = cos((a0 + a1) / 2);
            rim.ny = sin((a0 + a1) / 2);
            rim.nz = 0;
            out.add(rim);
        }
        // bulbs around the rim, chasing: every other one lit, the pattern stepping round
        int step = (int) (time * 8);
        for (int b = 0; b < BULBS; b++) {
            float a = TAU * b / BULBS + TAU / BULBS / 2;
            boolean lit = (b + step) % 2 == 0;
            box(out, (R - 0.6f) * cos(a), (R - 0.6f) * sin(a), FRONT - 0.3f, 0.8f, lit ? 0xFFFFF2A0 : 0xFF8A5A10, lit);
        }
        // the pointer at the top (y is down in this space), a red wedge standing off the face
        float py = -R - 0.4f;
        CompanionModel.Quad p = new CompanionModel.Quad();
        set(p, 0, -1.4f, py - 1.2f, FRONT - 0.6f, WHITE[0], WHITE[1]);
        set(p, 1, 1.4f, py - 1.2f, FRONT - 0.6f, WHITE[2], WHITE[1]);
        set(p, 2, 0, py + 2.4f, FRONT - 0.6f, WHITE[2], WHITE[3]);
        set(p, 3, 0, py + 2.4f, FRONT - 0.6f, WHITE[0], WHITE[3]);
        p.color = 0xFFE0262F;
        p.nz = -1;
        out.add(p);
        box(out, 0, py - 0.6f, FRONT - 0.3f, 1.2f, 0xFFFFC94D, false);
        // the hub's cap
        box(out, 0, 0, FRONT - 0.4f, 1.6f, 0xFFFFE08A, true);
        return out;
    }

    private static void box(List<CompanionModel.Quad> out, float x, float y, float z, float s, int color, boolean bright) {
        float h = s / 2;
        float[][] f = {
                {x + h, y - h, z - h, x - h, y - h, z - h, x - h, y + h, z - h, x + h, y + h, z - h, 0, 0, -1},
                {x - h, y - h, z + h, x + h, y - h, z + h, x + h, y + h, z + h, x - h, y + h, z + h, 0, 0, 1},
                {x - h, y - h, z - h, x - h, y - h, z + h, x - h, y + h, z + h, x - h, y + h, z - h, -1, 0, 0},
                {x + h, y - h, z + h, x + h, y - h, z - h, x + h, y + h, z - h, x + h, y + h, z + h, 1, 0, 0},
                {x - h, y - h, z + h, x - h, y - h, z - h, x + h, y - h, z - h, x + h, y - h, z + h, 0, -1, 0},
                {x - h, y + h, z - h, x - h, y + h, z + h, x + h, y + h, z + h, x + h, y + h, z - h, 0, 1, 0}};
        for (float[] v : f) {
            CompanionModel.Quad q = new CompanionModel.Quad();
            set(q, 0, v[0], v[1], v[2], WHITE[0], WHITE[1]);
            set(q, 1, v[3], v[4], v[5], WHITE[2], WHITE[1]);
            set(q, 2, v[6], v[7], v[8], WHITE[2], WHITE[3]);
            set(q, 3, v[9], v[10], v[11], WHITE[0], WHITE[3]);
            q.nx = v[12];
            q.ny = v[13];
            q.nz = v[14];
            q.color = color;
            q.bright = bright;
            out.add(q);
        }
    }

    private static float cos(float a) {
        return (float) Math.cos(a);
    }

    private static float sin(float a) {
        return (float) Math.sin(a);
    }

    private static void set(CompanionModel.Quad q, int k, float x, float y, float z, float u, float v) {
        q.pos[k * 3] = x * PX;
        q.pos[k * 3 + 1] = y * PX;
        q.pos[k * 3 + 2] = z * PX;
        q.uv[k * 2] = u;
        q.uv[k * 2 + 1] = v;
    }
}
