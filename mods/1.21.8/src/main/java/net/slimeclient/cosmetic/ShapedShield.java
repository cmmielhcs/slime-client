package net.slimeclient.cosmetic;

import java.util.ArrayList;
import java.util.List;

/**
 * Mythic shields in their own shape (kite, gothic, ...), independent of Minecraft's render API (identical
 * in every mod project). Built in the vanilla shield model's space (pixels, the front faces -z):
 *   - the plate: its front and back are triangulated from the catalogue outline, so the edge is smooth
 *     geometry (cutting the shape out with texture alpha left stair steps up close), plus a rim around it
 *   - 3D parts per style: "thunder" – a glowing lightning bolt standing off the plate that re-forks several
 *     times a second, gems and sparks crackling along the edge; "bones" – a raised skull with horns whose
 *     eyes pulse red
 * Texture regions: see makeShapedShield in tools/gen-cosmetics.js. {@code bright} quads glow.
 */
public final class ShapedShield {
    private ShapedShield() {}

    private static final float PX = 1f / 16f, FRONT = -2.25f, BACK = -0.75f;
    private static final float[] WHITE = {42 / 64f, 28 / 64f, 44 / 64f, 30 / 64f}, BONE = {40 / 64f, 28 / 64f, 42 / 64f, 30 / 64f};
    private static final float[] SKULL = {32 / 64f, 28 / 64f, 40 / 64f, 36 / 64f};

    public static List<CompanionModel.Quad> build(float[] outline, String style, float time) {
        List<CompanionModel.Quad> out = new ArrayList<>(96);
        plate(out, outline);
        if ("thunder".equals(style)) thunder(out, outline, time);
        else if ("bones".equals(style)) bones(out, time);
        return out;
    }

    // ------------------------------------------------------------------ plate
    private static void plate(List<CompanionModel.Quad> out, float[] o) {
        int n = o.length / 2;
        for (int[] tri : triangulate(o)) {
            for (int side = 0; side < 2; side++) {
                boolean front = side == 0;
                CompanionModel.Quad q = new CompanionModel.Quad();
                int[] order = front ? new int[]{tri[0], tri[1], tri[2], tri[2]} : new int[]{tri[2], tri[1], tri[0], tri[0]};
                for (int k = 0; k < 4; k++) {
                    float x = o[order[k] * 2], y = o[order[k] * 2 + 1];
                    // front: u 0-16, back: u 16-32 mirrored so it reads the right way round from behind
                    float u = front ? (x + 8) / 64f : (16 + (8 - x)) / 64f;
                    set(q, k, x, y, front ? FRONT : BACK, u, (24 + y + 12) / 64f);
                }
                q.nz = front ? -1 : 1;
                out.add(q);
            }
        }
        // the edge: one quad per outline segment, the rim strip running along the perimeter
        float total = 0;
        for (int i = 0; i < n; i++) total += len(o, i, (i + 1) % n);
        float run = 0;
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            float x0 = o[i * 2], y0 = o[i * 2 + 1], x1 = o[j * 2], y1 = o[j * 2 + 1], l = len(o, i, j);
            float u0 = 32 / 64f + 32 / 64f * run / total, u1 = 32 / 64f + 32 / 64f * (run + l) / total;
            run += l;
            CompanionModel.Quad q = new CompanionModel.Quad();
            set(q, 0, x0, y0, FRONT, u0, 24 / 64f);
            set(q, 1, x1, y1, FRONT, u1, 24 / 64f);
            set(q, 2, x1, y1, BACK, u1, 26 / 64f);
            set(q, 3, x0, y0, BACK, u0, 26 / 64f);
            q.nx = (y1 - y0) / l;
            q.ny = -(x1 - x0) / l;
            q.nz = 0;
            out.add(q);
        }
    }

    /** Ear clipping: the outline (simple polygon, any winding) into triangles of vertex indices. */
    private static List<int[]> triangulate(float[] o) {
        int n = o.length / 2;
        List<Integer> idx = new ArrayList<>();
        for (int i = 0; i < n; i++) idx.add(i);
        float area = 0;
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            area += o[i * 2] * o[j * 2 + 1] - o[j * 2] * o[i * 2 + 1];
        }
        float sign = Math.signum(area);
        List<int[]> tris = new ArrayList<>();
        int guard = 0;
        while (idx.size() > 3 && guard++ < 500) {
            boolean clipped = false;
            for (int k = 0; k < idx.size(); k++) {
                int a = idx.get((k + idx.size() - 1) % idx.size()), b = idx.get(k), c = idx.get((k + 1) % idx.size());
                if (cross(o, a, b, c) * sign <= 0) continue; // reflex corner
                boolean inside = false;
                for (int p : idx) {
                    if (p == a || p == b || p == c) continue;
                    if (inTri(o, p, a, b, c, sign)) { inside = true; break; }
                }
                if (inside) continue;
                tris.add(new int[]{a, b, c});
                idx.remove(k);
                clipped = true;
                break;
            }
            if (!clipped) break;
        }
        if (idx.size() == 3) tris.add(new int[]{idx.get(0), idx.get(1), idx.get(2)});
        return tris;
    }

    private static float cross(float[] o, int a, int b, int c) {
        return (o[b * 2] - o[a * 2]) * (o[c * 2 + 1] - o[a * 2 + 1]) - (o[b * 2 + 1] - o[a * 2 + 1]) * (o[c * 2] - o[a * 2]);
    }

    private static boolean inTri(float[] o, int p, int a, int b, int c, float sign) {
        return cross(o, a, b, p) * sign >= 0 && cross(o, b, c, p) * sign >= 0 && cross(o, c, a, p) * sign >= 0;
    }

    // ------------------------------------------------------------------ Thunderstrike
    private static void thunder(List<CompanionModel.Quad> out, float[] o, float time) {
        int flick = (int) (time * 7); // the bolt re-forks seven times a second
        float flash = 0.75f + 0.25f * (float) Math.sin(time * 31) * (hash(flick, 9) > 0.5f ? 1 : 0.4f);
        float[] xs = new float[10], ys = new float[10];
        for (int i = 0; i < 10; i++) {
            ys[i] = -9.6f + i * 2.2f;
            xs[i] = i == 0 || i == 9 ? 0 : (hash(i, flick) - 0.5f) * 3.6f;
        }
        for (int i = 0; i < 9; i++) {
            // a wide soft glow behind, the white-hot core in front
            ribbon(out, xs[i], ys[i], xs[i + 1], ys[i + 1], 2.8f, FRONT - 0.35f, 0x66A070FF);
            ribbon(out, xs[i], ys[i], xs[i + 1], ys[i + 1], 0.75f, FRONT - 0.5f, alpha(0xFFFFFFFF, flash));
            if (i % 2 == 1 && i < 8) {
                float side = hash(i, flick + 77) > 0.5f ? 1 : -1, bx = xs[i] + side * 3.2f, by = ys[i] + 1.8f;
                ribbon(out, xs[i], ys[i], bx, by, 1.8f, FRONT - 0.35f, 0x55A070FF);
                ribbon(out, xs[i], ys[i], bx, by, 0.5f, FRONT - 0.5f, alpha(0xFFEBDCFF, flash));
            }
        }
        // violet gems at the top and at the tip, standing out of the plate
        int gem = alpha(0xFFC98CFF, 0.85f + 0.15f * (float) Math.sin(time * 4));
        box(out, 0, -10.2f, FRONT - 0.7f, 1.7f, 1.7f, 0.9f, WHITE, gem, true);
        box(out, 0, 10.1f, FRONT - 0.7f, 1.4f, 1.4f, 0.9f, WHITE, gem, true);
        // sparks crackling along the rim
        int n = o.length / 2;
        for (int k = 0; k < 7; k++) {
            if (hash(k, flick + 300) < 0.35f) continue;
            int i = (int) (hash(k, flick + 400) * n) % n, j = (i + 1) % n;
            float f = hash(k, flick + 500), x = o[i * 2] + (o[j * 2] - o[i * 2]) * f, y = o[i * 2 + 1] + (o[j * 2 + 1] - o[i * 2 + 1]) * f;
            box(out, x, y, FRONT - 0.2f, 0.6f, 0.6f, 0.6f, WHITE, 0xFFE6D2FF, true);
        }
    }

    /** A flat glowing strip from (x0, y0) to (x1, y1), facing the front. */
    private static void ribbon(List<CompanionModel.Quad> out, float x0, float y0, float x1, float y1, float w, float z, int color) {
        float dx = x1 - x0, dy = y1 - y0, l = (float) Math.sqrt(dx * dx + dy * dy), nx = -dy / l * w / 2, ny = dx / l * w / 2;
        // extend a little past both ends so the joints of the zigzag close
        float ex = dx / l * w * 0.3f, ey = dy / l * w * 0.3f;
        CompanionModel.Quad q = new CompanionModel.Quad();
        set(q, 0, x0 - ex + nx, y0 - ey + ny, z, WHITE[0], WHITE[1]);
        set(q, 1, x1 + ex + nx, y1 + ey + ny, z, WHITE[2], WHITE[1]);
        set(q, 2, x1 + ex - nx, y1 + ey - ny, z, WHITE[2], WHITE[3]);
        set(q, 3, x0 - ex - nx, y0 - ey - ny, z, WHITE[0], WHITE[3]);
        q.color = color;
        q.bright = true;
        q.nz = -1;
        out.add(q);
    }

    // ------------------------------------------------------------------ Bone Warden
    private static void bones(List<CompanionModel.Quad> out, float time) {
        float cy = -0.4f, zf = FRONT - 1.4f;
        // the skull's front, cut to its shape by the texture, standing 1.4 px off the plate
        CompanionModel.Quad face = new CompanionModel.Quad();
        set(face, 0, -4, cy - 4, zf, SKULL[0], SKULL[1]);
        set(face, 1, 4, cy - 4, zf, SKULL[2], SKULL[1]);
        set(face, 2, 4, cy + 4, zf, SKULL[2], SKULL[3]);
        set(face, 3, -4, cy + 4, zf, SKULL[0], SKULL[3]);
        face.nz = -1;
        out.add(face);
        // the cranium's body: small enough to hide inside the skull's silhouette (no square corners) and its
        // front set 0.2 px behind the skull face, so the two never flicker
        float zb = (zf + 0.2f + FRONT) / 2, db = FRONT - zf - 0.2f;
        box(out, 0, cy - 0.6f, zb, 5, 4.4f, db, BONE, 0xFFFFFFFF, false);
        box(out, 0, cy + 2.6f, zb, 3.6f, 1.6f, db, BONE, 0xFFD8D8D8, false);
        // horns, curving up and outward in three shrinking steps
        for (int s = -1; s <= 1; s += 2) {
            for (int k = 0; k < 3; k++) {
                float sz = 1.2f - k * 0.3f;
                box(out, s * (3.2f + k * 0.55f), cy - 3.6f - k * 0.9f, zf + 0.4f, sz, 1.1f, sz, BONE, 0xFFE8E2D4, false);
            }
        }
        // eyes: red glow pulsing in the sockets, just in front of the skull
        float pulse = 0.65f + 0.35f * (float) Math.sin(time * 3.2f);
        for (int s = -1; s <= 1; s += 2) {
            CompanionModel.Quad eye = new CompanionModel.Quad();
            float ex = s * 1.35f, ey = cy - 0.4f, r = 0.75f + 0.15f * pulse;
            set(eye, 0, ex - r, ey - r, zf - 0.05f, WHITE[0], WHITE[1]);
            set(eye, 1, ex + r, ey - r, zf - 0.05f, WHITE[2], WHITE[1]);
            set(eye, 2, ex + r, ey + r, zf - 0.05f, WHITE[2], WHITE[3]);
            set(eye, 3, ex - r, ey + r, zf - 0.05f, WHITE[0], WHITE[3]);
            eye.color = alpha(0xFFFF2A2A, pulse);
            eye.bright = true;
            eye.nz = -1;
            out.add(eye);
        }
    }

    /** Axis-aligned box centred on (x, y, z), every face showing the given texture region. */
    private static void box(List<CompanionModel.Quad> out, float x, float y, float z, float w, float h, float d, float[] uv, int color, boolean bright) {
        float x0 = x - w / 2, x1 = x + w / 2, y0 = y - h / 2, y1 = y + h / 2, z0 = z - d / 2, z1 = z + d / 2;
        float[][] faces = {
                {x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, 0, 0, -1}, {x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0, 0, 1},
                {x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, -1, 0, 0}, {x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, 1, 0, 0},
                {x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1, 0, -1, 0}, {x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, 0, 1, 0}};
        for (float[] f : faces) {
            CompanionModel.Quad q = new CompanionModel.Quad();
            set(q, 0, f[0], f[1], f[2], uv[0], uv[1]);
            set(q, 1, f[3], f[4], f[5], uv[2], uv[1]);
            set(q, 2, f[6], f[7], f[8], uv[2], uv[3]);
            set(q, 3, f[9], f[10], f[11], uv[0], uv[3]);
            q.nx = f[12];
            q.ny = f[13];
            q.nz = f[14];
            q.color = color;
            q.bright = bright;
            out.add(q);
        }
    }

    private static int alpha(int argb, float a) {
        return (Math.round(((argb >>> 24) & 0xFF) * Math.max(0, Math.min(1, a))) << 24) | (argb & 0xFFFFFF);
    }

    private static float hash(int a, int b) {
        int h = a * 374761393 + b * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0xFFFFFF) / (float) 0xFFFFFF;
    }

    private static float len(float[] o, int i, int j) {
        float dx = o[j * 2] - o[i * 2], dy = o[j * 2 + 1] - o[i * 2 + 1];
        return (float) Math.sqrt(dx * dx + dy * dy);
    }

    private static void set(CompanionModel.Quad q, int k, float x, float y, float z, float u, float v) {
        q.pos[k * 3] = x * PX;
        q.pos[k * 3 + 1] = y * PX;
        q.pos[k * 3 + 2] = z * PX;
        q.uv[k * 2] = u;
        q.uv[k * 2 + 1] = v;
    }
}
