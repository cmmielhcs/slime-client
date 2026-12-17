package net.slimeclient.cosmetic;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;

/**
 * Solid, flat-shaded three.js shapes for the second cosmetics preview page (raven, war horse, knight helm and sword,
 * ice dragon bones, claws, horns, tail and crystals): boxes, cylinders, cones, spheres, octahedra, discs and polygons
 * as {@link CompanionModel.Quad}s (triangles repeat their last corner). Each shape takes the colour as vertex colour
 * on a white texel ({@code uv}: a rectangle of the bound texture in 1/256 units, see {@link #WHITE}). Independent of
 * Minecraft's render API (identical in every mod project); keep in sync with launcher/src/renderer/shapes.js.
 */
public final class Shapes {
    private Shapes() {}

    /** Where every texture of these sets keeps a white block (its last 1/16 corner). */
    public static final float[] WHITE = {241, 241, 14, 14};

    /** Collects quads: colour, glow and the white texel for all shapes until changed. */
    public static final class Out {
        public final List<CompanionModel.Quad> quads;
        public int color = 0xFFFFFFFF;
        public boolean bright;
        float u = (WHITE[0] + WHITE[2] / 2) / 256f, v = (WHITE[1] + WHITE[3] / 2) / 256f;

        public Out(List<CompanionModel.Quad> quads) {
            this.quads = quads;
        }

        public Out col(int argb) {
            color = argb;
            return this;
        }

        public Out col(int argb, boolean glow) {
            color = argb;
            bright = glow;
            return this;
        }
    }

    // ------------------------------------------------------------------ emitting
    /** One face; {@code p} in local space, {@code uv} per corner or null for the white texel. */
    static void face(Out o, Matrix4f m, float[][] p, float[][] uv) {
        face(o, m, p, uv, null);
    }

    /** {@code ctr}: a point inside the solid (local space); the normal is turned to point away from it. */
    static void face(Out o, Matrix4f m, float[][] p, float[][] uv, float[] ctr) {
        Vector3f a = m.transformPosition(new Vector3f(p[0][0], p[0][1], p[0][2]));
        Vector3f b = m.transformPosition(new Vector3f(p[1][0], p[1][1], p[1][2]));
        Vector3f c = m.transformPosition(new Vector3f(p[2][0], p[2][1], p[2][2]));
        Vector3f d = p.length > 3 ? m.transformPosition(new Vector3f(p[3][0], p[3][1], p[3][2])) : new Vector3f(c);
        Vector3f n = new Vector3f(b).sub(a).cross(new Vector3f(c).sub(a));
        if (n.lengthSquared() < 1e-12f && p.length > 3) n = new Vector3f(c).sub(a).cross(new Vector3f(d).sub(a));
        if (n.lengthSquared() > 0) n.normalize();
        // the corners run counter-clockwise seen from the side the normal points to (back faces are culled);
        // a solid's faces are turned to face away from its inside
        Vector3f[] vs = {a, b, c, d};
        int[] ord = {0, 1, 2, 3};
        if (ctr != null) {
            Vector3f cw = m.transformPosition(new Vector3f(ctr[0], ctr[1], ctr[2]));
            Vector3f fc = new Vector3f(a).add(b).add(c).add(d).div(4).sub(cw);
            if (fc.dot(n) < 0) {
                n.negate();
                ord = p.length > 3 ? new int[]{3, 2, 1, 0} : new int[]{2, 1, 0, 0};
            }
        }
        CompanionModel.Quad q = new CompanionModel.Quad();
        for (int k = 0; k < 4; k++) {
            int i = Math.min(ord[k], p.length - 1);
            q.pos[k * 3] = vs[ord[k]].x;
            q.pos[k * 3 + 1] = vs[ord[k]].y;
            q.pos[k * 3 + 2] = vs[ord[k]].z;
            q.uv[k * 2] = uv == null ? o.u : uv[i][0];
            q.uv[k * 2 + 1] = uv == null ? o.v : uv[i][1];
        }
        q.nx = n.x;
        q.ny = n.y;
        q.nz = n.z;
        q.color = o.color;
        q.bright = o.bright;
        o.quads.add(q);
    }

    /** Both sides of a face (flat planes like the page's DoubleSide materials). */
    static void face2(Out o, Matrix4f m, float[][] p, float[][] uv) {
        face(o, m, p, uv);
        float[][] r = new float[p.length][];
        float[][] ru = uv == null ? null : new float[p.length][];
        for (int i = 0; i < p.length; i++) {
            r[i] = p[p.length - 1 - i];
            if (ru != null) ru[i] = uv[p.length - 1 - i];
        }
        face(o, m, r, ru);
    }

    private static final float[] ZERO = {0, 0, 0};

    // ------------------------------------------------------------------ shapes (three.js geometry, same sizes)
    /** BoxGeometry(w, h, d) centred on the origin. */
    public static void box(Out o, Matrix4f m, float w, float h, float d) {
        float x = w / 2, y = h / 2, z = d / 2;
        float[] C0 = {0, 0, 0};
        face(o, m, new float[][]{{x, y, z}, {x, y, -z}, {x, -y, -z}, {x, -y, z}}, null, C0);
        face(o, m, new float[][]{{-x, y, -z}, {-x, y, z}, {-x, -y, z}, {-x, -y, -z}}, null, C0);
        face(o, m, new float[][]{{-x, y, -z}, {x, y, -z}, {x, y, z}, {-x, y, z}}, null, C0);
        face(o, m, new float[][]{{-x, -y, z}, {x, -y, z}, {x, -y, -z}, {-x, -y, -z}}, null, C0);
        face(o, m, new float[][]{{-x, y, z}, {x, y, z}, {x, -y, z}, {-x, -y, z}}, null, C0);
        face(o, m, new float[][]{{x, y, -z}, {-x, y, -z}, {-x, -y, -z}, {x, -y, -z}}, null, C0);
    }

    /** knPart(): a unit box scaled to (sx, sy, sz) at (x, y, z), turned by Euler XYZ (rx, ry, rz) in {@code parent}. */
    public static void part(Out o, Matrix4f parent, float sx, float sy, float sz, float x, float y, float z, float rx, float ry, float rz) {
        box(o, new Matrix4f(parent).translate(x, y, z).rotateXYZ(rx, ry, rz), sx, sy, sz);
    }

    public static void part(Out o, Matrix4f parent, float sx, float sy, float sz, float x, float y, float z) {
        part(o, parent, sx, sy, sz, x, y, z, 0, 0, 0);
    }

    /** A cylinder (or cone when {@code rTop} is 0) from y = 0 to y = 1 with {@code seg} sides, capped. */
    public static void cylinder(Out o, Matrix4f m, float rTop, float rBot, int seg) {
        float[] CC = {0, 0.5f, 0};
        for (int i = 0; i < seg; i++) {
            double a0 = i * Math.PI * 2 / seg, a1 = (i + 1) * Math.PI * 2 / seg;
            // three.js puts angle 0 on +z and turns toward +x
            float s0 = (float) Math.sin(a0), c0 = (float) Math.cos(a0), s1 = (float) Math.sin(a1), c1 = (float) Math.cos(a1);
            if (rTop > 0) {
                face(o, m, new float[][]{{s0 * rTop, 1, c0 * rTop}, {s0 * rBot, 0, c0 * rBot}, {s1 * rBot, 0, c1 * rBot}, {s1 * rTop, 1, c1 * rTop}}, null, CC);
                face(o, m, new float[][]{{0, 1, 0}, {s0 * rTop, 1, c0 * rTop}, {s1 * rTop, 1, c1 * rTop}}, null, CC);
            } else {
                face(o, m, new float[][]{{0, 1, 0}, {s0 * rBot, 0, c0 * rBot}, {s1 * rBot, 0, c1 * rBot}}, null, CC);
            }
            face(o, m, new float[][]{{0, 0, 0}, {s1 * rBot, 0, c1 * rBot}, {s0 * rBot, 0, c0 * rBot}}, null, CC);
        }
    }

    /** The page's bone (CylinderGeometry(0.62, 1, 1, 6), base at y = 0). */
    public static void bone(Out o, Matrix4f m) {
        cylinder(o, m, 0.62f, 1, 6);
    }

    /** The page's spike (ConeGeometry(1, 1, 5), base at y = 0). */
    public static void spike(Out o, Matrix4f m) {
        cylinder(o, m, 0, 1, 5);
    }

    /** SphereGeometry(1, ws, hs). */
    public static void sphere(Out o, Matrix4f m, int ws, int hs) {
        for (int j = 0; j < hs; j++) {
            double t0 = j * Math.PI / hs, t1 = (j + 1) * Math.PI / hs;
            for (int i = 0; i < ws; i++) {
                double p0 = i * Math.PI * 2 / ws, p1 = (i + 1) * Math.PI * 2 / ws;
                float[] a = sp(p0, t0), b = sp(p0, t1), c = sp(p1, t1), d = sp(p1, t0);
                if (j == 0) face(o, m, new float[][]{a, b, c}, null, ZERO);
                else if (j == hs - 1) face(o, m, new float[][]{a, b, d}, null, ZERO);
                else face(o, m, new float[][]{a, b, c, d}, null, ZERO);
            }
        }
    }

    private static float[] sp(double phi, double theta) {
        return new float[]{(float) (-Math.cos(phi) * Math.sin(theta)), (float) Math.cos(theta), (float) (Math.sin(phi) * Math.sin(theta))};
    }

    /** The page's knot (SphereGeometry(1, 8, 6)). */
    public static void knot(Out o, Matrix4f m) {
        sphere(o, m, 8, 6);
    }

    /** OctahedronGeometry(1). */
    public static void octa(Out o, Matrix4f m) {
        float[][] v = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
        int[][] f = {{0, 2, 4}, {0, 4, 3}, {0, 3, 5}, {0, 5, 2}, {1, 2, 5}, {1, 5, 3}, {1, 3, 4}, {1, 4, 2}};
        for (int[] t : f) face(o, m, new float[][]{v[t[0]], v[t[1]], v[t[2]]}, null, ZERO);
    }

    /** RingGeometry(r0, r1, seg) in the XY plane, both sides (r0 = 0: CircleGeometry). */
    public static void ring(Out o, Matrix4f m, float r0, float r1, int seg) {
        for (int i = 0; i < seg; i++) {
            double a0 = i * Math.PI * 2 / seg, a1 = (i + 1) * Math.PI * 2 / seg;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0), c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            if (r0 <= 0) face2(o, m, new float[][]{{0, 0, 0}, {c0 * r1, s0 * r1, 0}, {c1 * r1, s1 * r1, 0}}, null);
            else face2(o, m, new float[][]{{c0 * r0, s0 * r0, 0}, {c0 * r1, s0 * r1, 0}, {c1 * r1, s1 * r1, 0}, {c1 * r0, s1 * r0, 0}}, null);
        }
    }

    /** A flat fan from the first corner (the page's panel geometry), with UVs in 0..1 of the texture, both sides. */
    public static void fan(Out o, Matrix4f m, float[][] pts, float[][] uv) {
        for (int k = 1; k < pts.length - 1; k++) {
            face2(o, m, new float[][]{pts[0], pts[k], pts[k + 1]}, uv == null ? null : new float[][]{uv[0], uv[k], uv[k + 1]});
        }
    }

    /** A textured rectangle (w × h, centred) with a region of the texture in 0..1, both sides. */
    public static void plane(Out o, Matrix4f m, float w, float h, float u0, float v0, float u1, float v1) {
        float x = w / 2, y = h / 2;
        face2(o, m, new float[][]{{-x, y, 0}, {x, y, 0}, {x, -y, 0}, {-x, -y, 0}}, new float[][]{{u0, v0}, {u1, v0}, {u1, v1}, {u0, v1}});
    }

    // ------------------------------------------------------------------ helpers
    /** iceAim(): a mesh at {@code a} whose +y points to {@code b}, scaled (rad, length, rad). */
    public static Matrix4f aim(Matrix4f parent, float[] a, float[] b, float rad) {
        Vector3f d = new Vector3f(b[0] - a[0], b[1] - a[1], b[2] - a[2]);
        float len = d.length();
        if (len < 1e-4f) len = 1e-4f;
        d.div(len);
        Quaternionf q = new Quaternionf().rotationTo(0, 1, 0, d.x, d.y, d.z);
        return new Matrix4f(parent).translate(a[0], a[1], a[2]).rotate(q).scale(rad, len, rad);
    }

    /** Splits quads into opaque ones (drawn with back faces culled) and see-through ones (alpha below 255). */
    public static List<CompanionModel.Quad> seeThrough(List<CompanionModel.Quad> all, List<CompanionModel.Quad> opaque) {
        List<CompanionModel.Quad> out = new java.util.ArrayList<>();
        for (CompanionModel.Quad q : all) {
            if ((q.color >>> 24) < 255) out.add(q);
            else opaque.add(q);
        }
        return out;
    }

    public static int rgb(int rgb) {
        return 0xFF000000 | rgb;
    }

    public static int alpha(int rgb, float a) {
        return ((int) (Math.max(0, Math.min(1, a)) * 255) << 24) | (rgb & 0xFFFFFF);
    }

    /** A colour scaled toward black ({@code k} < 1) or white. */
    public static int shade(int rgb, float k) {
        int r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
        if (k <= 1) {
            r = (int) (r * k);
            g = (int) (g * k);
            b = (int) (b * k);
        } else {
            float f = k - 1;
            r = (int) (r + (255 - r) * f);
            g = (int) (g + (255 - g) * f);
            b = (int) (b + (255 - b) * f);
        }
        return (rgb & 0xFF000000) | (Math.min(255, r) << 16) | (Math.min(255, g) << 8) | Math.min(255, b);
    }
}
