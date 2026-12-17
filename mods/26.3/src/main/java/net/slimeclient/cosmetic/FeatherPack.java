package net.slimeclient.cosmetic;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Fallen Angel and Phoenix pack (wings, halo / ring of fire, feather shield), ported 1:1 from the cosmetics preview
 * page (buildWing, buildHalo, buildShieldSet and their animation in frame()). Independent of Minecraft's render API
 * (identical in every mod project): the page's scene graph is rebuilt here with the same numbers, Euler XYZ rotations
 * and random seeds, and flattened into quads.
 *
 * <p>Page units are Minecraft pixels, +y up, the player faces +z and stands at the origin; quads come out in the
 * model space of the bone they hang on (blocks, +y down, +z behind the player).
 */
public final class FeatherPack {
    private FeatherPack() {}

    /** The Chosen One: divine white-gold wings (the fallen angel's shape, bigger and raised) and the triangle shield. */
    public static final int FALLEN = 0, PHOENIX = 1, CHOSEN = 2;

    /** Which pack a cosmetic belongs to (catalogue field "set"), or -1 for every other cosmetic. */
    public static int setIndex(Cosmetics.Entry e) {
        if (e == null || e.set() == null) return -1;
        return switch (e.set()) {
            case "fallen" -> FALLEN;
            case "phoenix" -> PHOENIX;
            case "chosen" -> CHOSEN;
            default -> -1;
        };
    }

    /** Glowing sets ignore darkness (the phoenix's fire, the chosen one's holy light). */
    static boolean bright(int set) {
        return set != FALLEN;
    }

    // ------------------------------------------------------------------ atlas (256 x 256, same layout in both sets)
    private static final float AT = 256;
    static final float[] BLADE_A = {0, 0, 40, 160}, BLADE_B = {40, 0, 40, 160}, BLADE_C = {80, 0, 40, 160}, BLADE_D = {120, 0, 48, 160},
            SCALE_A = {168, 0, 40, 48}, SCALE_B = {208, 0, 40, 48}, SPIKE = {168, 52, 32, 64}, PARTICLE = {200, 120, 32, 64},
            PLATE = {0, 168, 96, 88}, RING = {100, 168, 16, 16},
            // only in the Chosen One atlas (copied in from its FX sheet by tools/angel/sets.js): the eye and a strip of runes
            EYE = {120, 168, 32, 32}, RUNES = {120, 210, 128, 40};
    private static final float[][] BLADES = {BLADE_A, BLADE_B, BLADE_C, BLADE_D};

    /** The page's seeded random generator (mulberry32), bit for bit. */
    static final class Rnd {
        private int a;

        Rnd(int seed) {
            a = seed;
        }

        float next() {
            a += 0x6D2B79F5;
            int t = (a ^ (a >>> 15)) * (1 | a);
            t = (t + ((t ^ (t >>> 7)) * (61 | t))) ^ t;
            return (float) (((t ^ (t >>> 14)) & 0xFFFFFFFFL) / 4294967296.0);
        }
    }

    // ------------------------------------------------------------------ scene graph
    /** A three.js Object3D: position, Euler XYZ rotation, scale, children and at most one mesh. */
    static final class Node {
        float x, y, z, rx, ry, rz, sx = 1, sy = 1, sz = 1;
        final List<Node> kids = new ArrayList<>();
        /** 0 none, 1 plane hanging from its top edge (geometry translated by -h/2), 2 centred plane, 3 box. */
        int mesh;
        float w, h, d;
        float[] rect;

        Node at(float x, float y, float z) {
            this.x = x;
            this.y = y;
            this.z = z;
            return this;
        }

        Node rot(float rx, float ry, float rz) {
            this.rx = rx;
            this.ry = ry;
            this.rz = rz;
            return this;
        }

        Node add(Node n) {
            kids.add(n);
            return n;
        }

        static Node mesh(int kind, float w, float h, float d, float[] rect) {
            Node n = new Node();
            n.mesh = kind;
            n.w = w;
            n.h = h;
            n.d = d;
            n.rect = rect;
            return n;
        }
    }

    /** mkFeather / add(): a pivot at {@code pos} turned by {@code rot}, with a plane hanging down from it. */
    static Node feather(float[] tex, float w, float h, float px, float py, float pz, float rx, float ry, float rz) {
        Node piv = Node.mesh(1, w, h, 0, tex);
        return piv.at(px, py, pz).rot(rx, ry, rz);
    }

    static void emit(Node n, Matrix4f parent, List<CompanionModel.Quad> out, int color, boolean bright) {
        Matrix4f m = new Matrix4f(parent).translate(n.x, n.y, n.z).rotateXYZ(n.rx, n.ry, n.rz).scale(n.sx, n.sy, n.sz);
        if (n.mesh == 1 || n.mesh == 2) {
            float top = n.mesh == 1 ? 0 : n.h / 2, bot = top - n.h, hw = n.w / 2;
            face(m, out, -hw, top, hw, bot, 0, n.rect, color, bright, 0);
        } else if (n.mesh == 3) {
            box(m, out, n.w, n.h, n.d, n.rect, color, bright);
        }
        for (Node k : n.kids) emit(k, m, out, color, bright);
    }

    /** Both sides of a plane in the node's XY plane (z = {@code z}), like the page's double-sided materials. */
    private static void face(Matrix4f m, List<CompanionModel.Quad> out, float x0, float y0, float x1, float y1, float z,
                             float[] r, int color, boolean bright, int axis) {
        float u0 = r[0] / AT, v0 = r[1] / AT, u1 = (r[0] + r[2]) / AT, v1 = (r[1] + r[3]) / AT;
        float[][] p = {{x0, y0, z}, {x1, y0, z}, {x1, y1, z}, {x0, y1, z}};
        float[][] uv = {{u0, v0}, {u1, v0}, {u1, v1}, {u0, v1}};
        Vector3f nrm = new Matrix3f(m).invert().transpose().transform(new Vector3f(0, 0, 1));
        if (nrm.lengthSquared() > 0) nrm.normalize();
        for (int side = 0; side < 2; side++) {
            CompanionModel.Quad q = new CompanionModel.Quad();
            for (int k = 0; k < 4; k++) {
                int i = side == 0 ? k : 3 - k;
                Vector3f v = m.transformPosition(new Vector3f(p[i][0], p[i][1], p[i][2]));
                q.pos[k * 3] = v.x;
                q.pos[k * 3 + 1] = v.y;
                q.pos[k * 3 + 2] = v.z;
                q.uv[k * 2] = uv[i][0];
                q.uv[k * 2 + 1] = uv[i][1];
            }
            float s = side == 0 ? 1 : -1;
            q.nx = nrm.x * s;
            q.ny = nrm.y * s;
            q.nz = nrm.z * s;
            q.color = color;
            q.bright = bright;
            out.add(q);
        }
    }

    /** BoxGeometry with the same atlas rectangle on every face (setBoxRect). */
    private static void box(Matrix4f m, List<CompanionModel.Quad> out, float w, float h, float d, float[] r, int color, boolean bright) {
        float hw = w / 2, hh = h / 2, hd = d / 2;
        face(m, out, -hw, hh, hw, -hh, hd, r, color, bright, 0);
        face(new Matrix4f(m).rotateY((float) Math.PI), out, -hw, hh, hw, -hh, hd, r, color, bright, 0);
        face(new Matrix4f(m).rotateY((float) (Math.PI / 2)), out, -hd, hh, hd, -hh, hw, r, color, bright, 0);
        face(new Matrix4f(m).rotateY((float) (-Math.PI / 2)), out, -hd, hh, hd, -hh, hw, r, color, bright, 0);
        face(new Matrix4f(m).rotateX((float) (-Math.PI / 2)), out, -hw, hd, hw, -hd, hh, r, color, bright, 0);
        face(new Matrix4f(m).rotateX((float) (Math.PI / 2)), out, -hw, hd, hw, -hd, hh, r, color, bright, 0);
    }

    /** Page space (pixels, +y up, front +z) relative to a bone pivot at height {@code pivotY} → model space (blocks). */
    static Matrix4f bone(float pivotX, float pivotY, float pivotZ) {
        return new Matrix4f().scale(1 / 16f, -1 / 16f, -1 / 16f).translate(-pivotX, -pivotY, -pivotZ);
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    private static float sin(double a) {
        return (float) Math.sin(a);
    }

    private static float cos(double a) {
        return (float) Math.cos(a);
    }

    // ------------------------------------------------------------------ wings
    static final class Feather {
        Node piv;
        float t, baseZ, baseX, rx, ry, z, len, th;
    }

    static final class Wing {
        final Node outer = new Node(), inner = new Node(), root = new Node();
        final List<Feather> prim = new ArrayList<>(), under = new ArrayList<>(), outerL = new ArrayList<>();
        final List<Node> fringe = new ArrayList<>(), crest = new ArrayList<>();
        final List<Float> crestBase = new ArrayList<>();
        int side;
    }

    private static final Wing[][] WINGS = {{wing(FALLEN, 1), wing(FALLEN, -1)}, {wing(PHOENIX, 1), wing(PHOENIX, -1)},
            {wing(CHOSEN, 1), wing(CHOSEN, -1)}};

    private static float wingSize(int set) {
        return set == PHOENIX ? 0.9f : set == CHOSEN ? 1.5f : 1.3f;
    }

    private static Wing wing(int set, int side) {
        boolean P = set == PHOENIX;
        int irregular = P ? (side == 1 ? 1 : -1) : 0;
        Wing w = new Wing();
        w.side = side;
        w.outer.at(side * 1.3f, 19.2f, -2.3f);
        w.inner.sx = side;
        w.outer.add(w.inner);
        w.inner.add(w.root);
        float size = wingSize(set);
        w.outer.sx = w.outer.sy = w.outer.sz = size;
        Node arm = w.root.add(new Node().at(3.4f, 5.5f, 0).rot(-0.16f + irregular * 0.025f, 0, P ? -0.16f + irregular * 0.035f : -0.5f));
        // support plate
        arm.add(Node.mesh(2, P ? 10.8f : 10.6f, 14.2f, 0, PLATE).at(0, 0, -1.5f));
        // primaries
        int n = 22;
        for (int i = 0; i < n; i++) {
            float t = i / (n - 1f);
            float rx = P ? 2.8f + 2.2f * t : 3.2f + 7 * t, ry = P ? 5.0f + 1.5f * t : 12.6f - 6.2f * (float) Math.pow(t, 0.8);
            if (P) {
                rx += irregular * (0.22f * sin(i * 1.7) + 0.10f);
                ry += irregular * 0.38f * sin(i * 1.31);
            }
            float th = P ? 0.1f + 1.5f * (float) Math.pow(t, 0.9) : 0.0f + 0.26f * t + 0.22f * (float) Math.pow(t, 3);
            if (P) th += irregular * 0.045f * sin(i * 1.11);
            float len = P ? 11 + 11 * (float) Math.pow(t, 0.9) : 11.5f + 10.5f * (float) Math.pow(t, 0.85);
            if (P) {
                len *= 1 + irregular * 0.035f * sin(i * 2.17);
                if (side == -1 && (i == 15 || i == 20)) len *= i == 15 ? 0.72f : 0.84f;
                if (side == 1 && i == 18) len *= 1.16f;
            }
            float fw = (2.5f + 0.7f * (0.5f + 0.5f * sin(i * 1.7))) * (P ? 1.15f : 1.3f);
            float pitch = 0.06f + 0.30f * t;
            float z = -0.2f - i * 0.012f - 0.013f * rx * rx + (P ? irregular * 0.07f * sin(i * 1.3) : 0);
            Feather f = new Feather();
            f.piv = w.root.add(feather(BLADES[i % 4], fw, len, rx, ry, z, pitch, 0, th));
            f.t = t;
            f.baseZ = th;
            f.baseX = pitch;
            f.rx = rx;
            f.ry = ry;
            f.z = z;
            f.len = len;
            f.th = th;
            w.prim.add(f);
        }
        // under feathers: a second, darker layer close to the body for depth
        for (int u = 0; u < 14; u++) {
            float ut = u / 13f;
            float urx = P ? lerp(2.6f, 5.0f, ut) : lerp(2.8f, 9.6f, ut), ury = P ? lerp(4.6f, 6.2f, ut) : lerp(11.6f, 6.2f, (float) Math.pow(ut, 0.85));
            if (P) {
                urx += irregular * 0.16f * sin(u * 1.4);
                ury += irregular * 0.24f * cos(u * 1.15);
            }
            float uth = P ? 0.2f + 1.35f * (float) Math.pow(ut, 0.9) : 0.06f + 0.26f * ut + 0.22f * (float) Math.pow(ut, 3);
            float uL = P ? 10 + 8 * (float) Math.pow(ut, 0.9) : (10.5f + 9 * (float) Math.pow(ut, 0.85)) * 0.95f;
            if (P) uL *= 1 + irregular * 0.025f * sin(u * 2.2);
            float upitch = 0.10f + 0.30f * ut, uz = 0.45f - u * 0.01f - 0.011f * urx * urx;
            Feather f = new Feather();
            f.piv = w.root.add(feather(BLADE_C, P ? 3.3f : 2.8f, uL, urx, ury, uz, upitch, 0, uth));
            f.t = ut;
            f.baseZ = uth;
            f.baseX = upitch;
            w.under.add(f);
        }
        // fringe below the coverts
        for (int i = 0; i < 12; i++) {
            float ft = i / 11f;
            w.fringe.add(w.root.add(feather(i % 2 == 1 ? BLADE_B : BLADE_C, (P ? 1.9f : 2.5f) + 0.25f * sin(i * 2.1),
                    P ? lerp(3.6f, 6.2f, 0.5f + 0.5f * sin(ft * 3.1)) : lerp(5.2f, 9.8f, 0.5f + 0.5f * sin(ft * 3.1)),
                    lerp(0.8f, 7.6f, ft), lerp(-0.2f, 2.8f, ft), -1.2f - i * 0.01f, 0.08f, 0, P ? 0.50f + 0.50f * ft : lerp(0.05f, 0.35f, ft))));
        }
        // coverts
        float[][] rows = {{3, 3.2f, 5.4f}, {4, 4.3f, 3.0f}, {4, 4.5f, 0.6f}, {4, 4.1f, -1.8f}, {3, 3.1f, -4.2f}};
        for (int k = 0; k < rows.length; k++) {
            int cnt = (int) rows[k][0];
            float span = rows[k][1], v = rows[k][2];
            for (int j = 0; j < cnt; j++) {
                float s = cnt == 1 ? 0 : (j / (cnt - 1f) - 0.5f) * 2;
                float u = s * span * 0.5f * (P ? 1.55f : 1) + (P ? 2.2f : 0) + sin(k * 3 + j * 5) * 0.15f + (P ? irregular * 0.16f * sin(k * 4 + j * 2) : 0);
                float vv = v + cos(k * 2 + j * 3) * 0.15f + (P ? irregular * 0.15f * cos(k * 2 + j * 3) : 0);
                float cw = (3.0f + 0.25f * sin(k + j * 2)) * (P ? 1.0f : 1.3f), ch = (5.0f + 0.4f * cos(k * 2 + j)) * 1.2f;
                arm.add(feather((k + j) % 2 == 1 ? SCALE_B : SCALE_A, cw, ch, u, vv, -1.7f - (rows.length - 1 - k) * 0.18f - j * 0.02f,
                        0.08f + k * 0.05f, 0, 0.5f + s * 0.24f + 0.06f));
            }
        }
        // crest
        int cn = P ? 7 : 10;
        for (int c = 0; c < cn; c++) {
            float ct = c / (cn - 1f);
            float cu = P ? lerp(-2.0f, 2.2f, ct) : lerp(-2.4f, 2.6f, ct), cv = 5.0f - Math.abs(ct - 0.5f) * 1.4f;
            float phi = P ? lerp(0.3f, -0.6f, ct) : lerp(0.5f, -0.4f, ct) + 0.08f * sin(c * 1.9);
            float chh = P ? 2.2f + 1.6f * sin(Math.PI * (0.15 + 0.7 * ct)) : (3.0f + 3.4f * sin(Math.PI * (0.1 + 0.8 * ct))) * (0.85f + 0.15f * sin(c * 2.3));
            float base = (float) Math.PI + phi;
            w.crest.add(arm.add(feather(SPIKE, P ? 1.7f : 2.3f, chh, cu, cv, -1.55f - c * 0.01f, 0, 0, base)));
            w.crestBase.add(base);
        }
        if (P) {
            // back: a second, longer row behind the primaries, seen from behind and at the tips
            for (int o = 0; o < 16; o++) {
                float ot = o / 15f;
                float orx = 3.4f + 2.4f * ot + irregular * 0.22f * sin(o * 1.7), ory = 4.6f + 1.6f * ot + irregular * 0.22f * cos(o * 1.25);
                float oth = 0.3f + 1.4f * (float) Math.pow(ot, 0.9) + irregular * 0.035f * sin(o * 1.13);
                float oL = (12 + 12 * (float) Math.pow(ot, 0.9)) * (1 + irregular * 0.04f * sin(o * 1.9));
                if (side == -1 && o == 13) oL *= 0.74f;
                float oz = -1.42f - o * 0.01f - 0.006f * orx * orx;
                Feather f = new Feather();
                f.piv = w.root.add(feather(BLADES[(o + 2) % 4], 3.6f, oL, orx, ory, oz, 0.04f + 0.2f * ot, 0, oth));
                f.t = ot;
                f.baseZ = oth;
                f.baseX = 0.04f + 0.2f * ot;
                w.outerL.add(f);
            }
        }
        return w;
    }

    /** Extra spread used by the death animations (obsFx.flare / obsFx.beat). */
    public static float flare, beat;
    /** The idle action playing on the wings being built (set around a {@link #wings} call). */
    public static WingIdle.Out idle = WingIdle.NONE;

    /**
     * Both wings of a set in the body bone's model space. {@code phase}: the walk cycle (radians, +7.2/s at full
     * speed), {@code walk}: eased movement 0..1, {@code t}: seconds.
     */
    public static List<CompanionModel.Quad> wings(int set, float t, float phase, float walk, float scale) {
        return wings(set, t, phase, walk, scale, bone(0, 24, 0));
    }

    /** Same, with the page's player space mapped by {@code base} (death effects draw a whole posed player). */
    public static List<CompanionModel.Quad> wings(int set, float t, float phase, float walk, float scale, Matrix4f base) {
        boolean P = set == PHOENIX, C = set == CHOSEN;
        float idle = 1 - walk, breathe = sin(t * 1.3);
        // the chosen one's wings stand wide open and raised, like an angel landing
        WingIdle.Out wio = FeatherPack.idle;
        float open = Math.max(-0.06f, (P ? 0.02f : C ? 0.26f : 0.42f) + flare * 0.55f + wio.open), spread = (P ? 0.12f : C ? 0.24f : 0.10f) + flare * 0.30f + wio.spread;
        float flap = (P ? 0.15f : 0.10f) * sin(2 * phase - 0.5) * walk + 0.025f * breathe * idle + beat * sin(t * 8.5) + wio.flap;
        float roll = (P ? 0.07f : 0.05f) * sin(2 * phase - 1.0) * walk + 0.01f * breathe * idle;
        float pitch = -0.08f + 0.04f * sin(2 * phase - 0.9) * walk;
        float waveK = P ? 2.6f : 1;
        List<CompanionModel.Quad> out = new ArrayList<>(900);
        for (Wing w : WINGS[set]) {
            w.outer.ry = w.side * (open + flap);
            w.outer.rz = w.side * (spread + roll);
            w.outer.rx = pitch;
            float size = wingSize(set) * scale;
            w.outer.sx = w.outer.sy = w.outer.sz = size;
            for (Feather f : w.prim) {
                float wave = (walk * 0.07f * sin(2 * phase - 1.2 - f.t * 1.6) + idle * 0.02f * sin(t * 1.3 - f.t * 1.8)) * waveK;
                f.piv.rz = f.baseZ + wave * (0.6f + f.t * 0.8f) + wio.fan * (0.3f + f.t * 0.9f) + wio.shiver * 0.07f * sin(t * 44 + f.t * 9 + w.side);
                f.piv.rx = f.baseX + walk * 0.05f * sin(2 * phase - 1.0 - f.t * 2.2);
            }
            for (int i = 0; i < w.fringe.size(); i++) {
                w.fringe.get(i).rz = (0.05f + 0.3f * i / 11f) + (walk * 0.06f * sin(2 * phase - 1.4 - i * 0.3) + idle * 0.02f * sin(t * 1.3 - i * 0.3));
            }
            for (Feather f : w.under) {
                float wave = walk * 0.06f * sin(2 * phase - 1.7 - f.t * 1.6) + idle * 0.018f * sin(t * 1.3 - 0.7 - f.t * 1.8);
                f.piv.rz = f.baseZ + wave * (0.6f + f.t * 0.8f);
                f.piv.rx = f.baseX + walk * 0.05f * sin(2 * phase - 1.5 - f.t * 2.2);
            }
            for (int i = 0; i < w.crest.size(); i++) {
                w.crest.get(i).rz = w.crestBase.get(i) + walk * 0.03f * sin(2 * phase - 0.6 - i * 0.4) + idle * 0.012f * sin(t * 1.3 + i * 0.5);
            }
            for (Feather f : w.outerL) {
                float wave = walk * 0.06f * sin(2 * phase - 1.0 - f.t * 1.8) + idle * 0.022f * sin(t * 1.3 - 0.4 - f.t * 1.8);
                f.piv.rz = f.baseZ + wave * (0.6f + f.t * 0.8f);
                f.piv.rx = f.baseX + walk * 0.05f * sin(2 * phase - 0.8 - f.t * 2.2);
            }
            emit(w.outer, base, out, 0xFFFFFFFF, bright(set));
        }
        return out;
    }

    /**
     * A point on a random primary feather in page space (used for shed feathers): {@code s} along the feather (0 root, 1 tip).
     * Only valid right after {@link #wings} posed the set.
     */
    public static float[] featherPoint(int set, int wing, int feather, float s, float dz) {
        Wing w = WINGS[set][wing];
        Feather f = w.prim.get(feather % w.prim.size());
        Matrix4f m = new Matrix4f().translate(w.outer.x, w.outer.y, w.outer.z).rotateXYZ(w.outer.rx, w.outer.ry, w.outer.rz)
                .scale(w.outer.sx, w.outer.sy, w.outer.sz).scale(w.inner.sx, 1, 1);
        Vector3f v = m.transformPosition(new Vector3f(f.rx + sin(f.th) * s * f.len, f.ry - cos(f.th) * s * f.len, f.z + dz));
        return new float[]{v.x, v.y, v.z, w.side};
    }

    // ------------------------------------------------------------------ shed feathers / sparks
    /**
     * Feathers that come loose from the primaries (spawn / updateParticles): black feathers sink and drift back, phoenix
     * sparks rise; more and faster while walking. Simulated in world blocks; spawn points come from the posed wings.
     */
    public static final class Shed {
        private static final class P {
            double x, y, z;
            float vx, vy, vz, sx, sy, sz, rx, ry, rz, age, life, size, ph;
        }

        private final List<P> live = new ArrayList<>();
        private final java.util.Random rnd = new java.util.Random();
        private float acc;

        public boolean isEmpty() {
            return live.isEmpty();
        }

        /**
         * {@code active}: the wings are on and posed by {@link #wings} this frame. {@code bodyYaw} in degrees,
         * {@code px, py, pz} the feet.
         */
        public void update(int set, boolean active, float dt, float walk, double px, double py, double pz, float bodyYaw, float scale) {
            update(set, active, dt, walk, px, py, pz, bodyYaw, scale, 0);
        }

        /** {@code boost}: the wings' idle action (WingIdle burst) sheds extra feathers. */
        public void update(int set, boolean active, float dt, float walk, double px, double py, double pz, float bodyYaw, float scale, float boost) {
            double yaw = Math.toRadians(bodyYaw);
            double lx = Math.cos(yaw), lz = Math.sin(yaw), fx = -Math.sin(yaw), fz = Math.cos(yaw);
            boolean chosen = set == CHOSEN;
            // the chosen one only sheds while sprinting (the renderer passes active), but then a whole trail
            acc += (active ? chosen ? lerp(26, 42, walk) : lerp(7, 16, walk) + boost * 24 : 0) * dt;
            while (acc >= 1) {
                acc -= 1;
                if (live.size() >= (chosen ? 140 : 80)) continue;
                int wing = rnd.nextBoolean() ? 0 : 1;
                float[] at = featherPoint(set, wing, rnd.nextInt(22), 0.25f + rnd.nextFloat() * 0.75f, -0.3f - rnd.nextFloat() * 0.8f);
                P p = new P();
                float s = 1 / 16f; // featherPoint already includes the wing scale
                p.x = px + (lx * at[0] + fx * at[2]) * s;
                p.y = py + at[1] * s;
                p.z = pz + (lz * at[0] + fz * at[2]) * s;
                p.age = 0;
                p.life = chosen ? 3.2f + rnd.nextFloat() * 2.4f : 2.4f + rnd.nextFloat() * 2.2f;
                p.size = chosen ? 2.6f + rnd.nextFloat() * 1.6f : 1.1f + rnd.nextFloat() * 1.1f;
                p.ph = rnd.nextFloat() * 6.28f;
                // divine feathers sail down slowly and stay behind like a trail of light
                float vy = set == PHOENIX ? 0.9f + rnd.nextFloat() * 1.8f : chosen ? -(0.5f + rnd.nextFloat() * 0.9f) : -(1.1f + rnd.nextFloat() * 2.0f);
                float vx = at[3] * (0.2f + rnd.nextFloat()), vz = -(0.5f + rnd.nextFloat() * 1.4f) - walk * (chosen ? 2 + rnd.nextFloat() * 2 : 5 + rnd.nextFloat() * 5);
                p.vx = (float) (lx * vx + fx * vz);
                p.vz = (float) (lz * vx + fz * vz);
                p.vy = vy;
                p.sx = (rnd.nextFloat() - 0.5f) * 3;
                p.sy = (rnd.nextFloat() - 0.5f) * 3;
                p.sz = (rnd.nextFloat() - 0.5f) * 3;
                p.rx = rnd.nextFloat() * 6.28f;
                p.ry = rnd.nextFloat() * 6.28f;
                p.rz = rnd.nextFloat() * 6.28f;
                live.add(p);
            }
            for (int i = live.size() - 1; i >= 0; i--) {
                P p = live.get(i);
                p.age += dt;
                float k = p.age / p.life;
                if (k >= 1 || p.y < py - 4 || p.y > py + 70 / 16.0) {
                    live.remove(i);
                    continue;
                }
                double wob = Math.sin(p.age * 2.2 + p.ph) * 0.9;
                p.x += (p.vx + wob * lx) * dt / 16;
                p.y += p.vy * dt / 16;
                p.z += (p.vz + wob * lz) * dt / 16;
                p.rx += p.sx * dt;
                p.ry += p.sy * dt;
                p.rz += p.sz * dt;
            }
        }

        /** The feathers as quads relative to {@code (ox, oy, oz)} (world blocks, +y up), atlas UVs. */
        public List<CompanionModel.Quad> quads(int set, double ox, double oy, double oz) {
            List<CompanionModel.Quad> out = new ArrayList<>(live.size() * 2);
            for (P p : live) {
                float k = p.age / p.life, sc = p.size * Math.min(1, Math.min(k * 6, (1 - k) * 3));
                Node n = Node.mesh(2, 1, 2, 0, PARTICLE);
                n.at((float) (p.x - ox) * 16, (float) (p.y - oy) * 16, (float) (p.z - oz) * 16).rot(p.rx, p.ry, p.rz);
                n.sx = n.sy = n.sz = sc;
                emit(n, new Matrix4f().scale(1 / 16f), out, 0xFFFFFFFF, bright(set));
            }
            return out;
        }
    }

    // ------------------------------------------------------------------ halo / ring of fire
    private static final float HALO_R = 5.6f, HALO_Y = 11.6f;
    private static final int HALO_SEG = 16;
    private static final Node[] HALO = new Node[2];
    private static final List<Node> HALO_FLAMES = new ArrayList<>();

    static {
        // the fallen angel's halo is the broken one
        HALO[FALLEN] = halo(true, 24, 1.9f, 3.4f, 16, 1.6f, 2.8f, null);
        HALO[PHOENIX] = halo(false, 20, 2.0f, 3.6f, 20, 1.8f, 4.6f, HALO_FLAMES);
    }

    private static Node halo(boolean broken, int outN, float outW, float outH, int upN, float upW, float upH, List<Node> flames) {
        Node spin = new Node();
        Rnd rb = new Rnd(77);
        float segLen = (float) (2 * Math.PI * HALO_R / HALO_SEG * 1.06);
        for (int i = 0; i < HALO_SEG; i++) {
            float a = (float) (i / (double) HALO_SEG * Math.PI * 2);
            boolean gap = i == 3 || i == 4 || i == 9 || i == 10 || i == 11;
            if (broken && gap) {
                // a gap in the ring: only a broken shard hangs crookedly below it
                if (i == 4 || i == 10) {
                    Node sm = Node.mesh(3, segLen * 0.4f, 0.8f, 0.9f, RING);
                    float py = -1.8f - rb.next() * 1.4f;
                    sm.at(cos(a) * HALO_R * 1.05f, py, sin(a) * HALO_R * 1.05f);
                    float r1 = 0.6f + rb.next() * 0.8f, r2 = -(a + (float) Math.PI / 2) + (rb.next() - 0.5f), r3 = rb.next() * 1.3f;
                    sm.rot(r1, r2, r3);
                    spin.add(sm);
                }
                continue;
            }
            Node m = Node.mesh(3, segLen, 0.8f, 0.9f, RING).at(cos(a) * HALO_R, 0, sin(a) * HALO_R).rot(0, -(a + (float) Math.PI / 2), 0);
            if (broken) {
                if (i == 2 || i == 5 || i == 8 || i == 12) m.sx = 0.55f + 0.2f * rb.next();
                m.y = (rb.next() - 0.5f) * 0.6f;
                m.rz = (rb.next() - 0.5f) * 0.4f;
                m.rx = (rb.next() - 0.5f) * 0.3f;
            }
            spin.add(m);
        }
        for (int i = 0; i < outN; i++) {
            if (broken && ((i >= 4 && i <= 6) || (i >= 13 && i <= 17))) continue;
            float a = (float) (i / (double) outN * Math.PI * 2);
            Node dir = spin.add(new Node().at(cos(a) * (HALO_R + 0.3f), 0.15f, sin(a) * (HALO_R + 0.3f)).rot(0, -a, 0));
            Node tl = dir.add(new Node().rot(i % 2 == 1 ? 0.65f : -0.65f, 0, 0));
            float h = outH * (broken ? 0.55f + 0.55f * rb.next() : 1);
            float rz = (float) Math.PI / 2 - 0.28f + (broken ? (rb.next() - 0.5f) * 0.5f : 0);
            tl.add(feather(BLADE_B, outW, h, 0, 0, 0, 0, 0, rz));
        }
        for (int i = 0; i < upN; i++) {
            if (broken && ((i >= 3 && i <= 4) || (i >= 9 && i <= 11))) continue;
            float a = (float) ((i + 0.5) / upN * Math.PI * 2);
            Node dir = spin.add(new Node().at(cos(a) * HALO_R, 0.3f, sin(a) * HALO_R).rot(0, -a, 0));
            float h = upH * (broken ? 0.4f + 0.75f * rb.next() : 1);
            float rz = (float) Math.PI - 0.3f + (broken ? (rb.next() - 0.5f) * 0.6f : 0);
            dir.add(feather(SPIKE, upW, h, 0, 0, 0, 0, 0, rz));
            if (flames != null) flames.add(dir);
        }
        return spin;
    }

    /** Halo (fallen) or ring of fire (phoenix) in the head bone's model space. */
    public static List<CompanionModel.Quad> halo(int set, float t, float scale) {
        return halo(set, t, scale, bone(0, 0, 0));
    }

    /** Same, with the page's head-group space mapped by {@code base}. */
    public static List<CompanionModel.Quad> halo(int set, float t, float scale, Matrix4f base) {
        Node spin = HALO[set];
        spin.ry = t * 0.5f;
        if (set == PHOENIX) {
            for (int i = 0; i < HALO_FLAMES.size(); i++) {
                Node d = HALO_FLAMES.get(i);
                d.sy = 1 + 0.3f * sin(t * 7 + i * 1.7) + 0.12f * sin(t * 13 + i * 0.9);
                d.sx = 1 + 0.12f * sin(t * 9 + i * 2.3);
            }
        }
        Node halo = new Node().at(0, HALO_Y + sin(t * 1.8) * 0.35f, 0).rot(0.10f, 0, sin(t * 1.1) * 0.04f);
        halo.sx = halo.sy = halo.sz = scale;
        halo.add(spin);
        List<CompanionModel.Quad> out = new ArrayList<>(500);
        emit(halo, base, out, 0xFFFFFFFF, set == PHOENIX);
        return out;
    }

    // ------------------------------------------------------------------ shield
    private static final float SH_RX = 7.4f, SH_RY = 11.6f;
    private static final Node[] SHIELD = new Node[2];
    private static final List<Node[]> SHIELD_FEATHERS = new ArrayList<>();
    private static final List<float[]> SHIELD_FEATHER_BASE = new ArrayList<>();
    private static final List<Node> SHIELD_FLAMES = new ArrayList<>();

    static {
        SHIELD[FALLEN] = shieldSet(false);
        SHIELD[PHOENIX] = shieldSet(true);
        SHIELD[PHOENIX].sx = SHIELD[PHOENIX].sy = SHIELD[PHOENIX].sz = 0.76f;
    }

    private static float rimLen(float ps, boolean flames) {
        float lr = (float) (1 / Math.sqrt(Math.pow(Math.sin(ps) / SH_RX, 2) + Math.pow(Math.cos(ps) / SH_RY, 2)));
        if (Math.cos(ps) < 0) lr *= 0.86f;
        // phoenix shield: broader shoulders and a clearly tapering tip
        if (flames) {
            float cy = cos(ps);
            lr *= cy >= 0 ? 1 + cy * 0.10f : 1 + cy * 0.34f;
        }
        return lr;
    }

    private static void fan(Node parent, boolean flames, int n, float off, float scale, float[][] tex, float w, float hf, float z, float tilt) {
        for (int i = 0; i < n; i++) {
            float psi = (float) ((i + off) / n * Math.PI * 2);
            float len = rimLen(psi, flames) * scale;
            Node dir = parent.add(new Node().at(0, 0, z + i * 0.012f).rot(0, 0, (float) Math.PI - psi));
            Node tl = dir.add(new Node().rot(tilt, 0, 0));
            tl.add(feather(tex[i % tex.length], w, len * hf, 0, 0, 0, 0, 0, 0));
            SHIELD_FEATHERS.add(new Node[]{dir});
            SHIELD_FEATHER_BASE.add(new float[]{dir.rz, i + n});
        }
    }

    private static Node shieldSet(boolean flames) {
        Node p = new Node();
        fan(p, flames, 20, 0, 1, new float[][]{BLADE_D}, 4.4f, 1, 0, 0.35f);
        fan(p, flames, 14, 0.5f, 0.74f, new float[][]{SCALE_A, SCALE_B}, 4.6f, 0.95f, 0.6f, 0.28f);
        fan(p, flames, 8, 0.5f, 0.36f, new float[][]{SCALE_A}, 3.0f, 1, 1.2f, 0.15f);
        if (flames) {
            // flat golden core and three phoenix feathers pointing up
            p.add(Node.mesh(3, 3.4f, 3.4f, 0.35f, RING).at(0, 0, 1.55f).rot(0, 0, (float) Math.PI / 4));
            p.add(feather(SPIKE, 2.0f, 4.6f, 0, 1.9f, 1.8f, 0, 0, (float) Math.PI));
            p.add(feather(BLADE_D, 2.0f, 3.5f, -0.95f, 0.45f, 1.85f, 0, 0, (float) Math.PI + 0.40f));
            p.add(feather(BLADE_D, 2.0f, 3.5f, 0.95f, 0.45f, 1.85f, 0, 0, (float) Math.PI - 0.40f));
            // no closed rim: only small flames along the top arc
            int fn = 11;
            for (int q = 0; q < fn; q++) {
                float fps = (float) ((q / (fn - 1f) - 0.5f) * Math.PI);
                float fl = rimLen(fps, true), frad = fl * 0.88f;
                Node fd = p.add(new Node().at(frad * sin(fps), frad * cos(fps), -fl * 0.12f + 0.25f).rot(0, 0, (float) Math.PI - fps));
                Node ftl = fd.add(new Node().rot(0.18f, 0, 0));
                ftl.add(feather(SPIKE, 1.55f, 3.2f, 0, 0, 0, 0, 0, 0));
                SHIELD_FLAMES.add(ftl);
            }
        } else {
            for (int b = 0; b < 2; b++) p.add(Node.mesh(3, 3.4f, 3.4f, 0.9f, RING).at(0, 0, 1.7f).rot(0, 0, b == 1 ? (float) Math.PI / 4 : 0));
        }
        return p;
    }

    /**
     * The feather shield centred on its own origin (page pixels, front +z), for the shield item renderer to place.
     * {@code toModel} maps page space to the item's model space.
     */
    public static List<CompanionModel.Quad> shield(int set, float t, Matrix4f toModel) {
        if (set == CHOSEN) return trinity(t, toModel);
        for (int i = 0; i < SHIELD_FEATHERS.size(); i++) {
            float[] b = SHIELD_FEATHER_BASE.get(i);
            SHIELD_FEATHERS.get(i)[0].rz = b[0] + sin(t * 1.6 + b[1] * 0.6) * 0.012f;
        }
        for (int i = 0; i < SHIELD_FLAMES.size(); i++) SHIELD_FLAMES.get(i).sy = 1 + 0.3f * sin(t * 7 + i * 1.3) + 0.12f * sin(t * 12 + i * 0.7);
        List<CompanionModel.Quad> out = new ArrayList<>(400);
        emit(SHIELD[set], toModel, out, 0xFFFFFFFF, set == PHOENIX);
        return out;
    }

    // ------------------------------------------------------------------ the Trinity shield (The Chosen One)
    private static final float TAU = (float) (Math.PI * 2);

    /**
     * A triangle, point down: marble inside a gold frame, the all-seeing eye (blinking now and then), a smaller
     * triangle turning against it, tufts of divine feathers at the corners, light rays pulsing out of it, a ring of
     * runes turning behind and golden motes rising. Page space like the feather shields; everything glows.
     */
    private static List<CompanionModel.Quad> trinity(float t, Matrix4f toModel) {
        List<CompanionModel.Quad> out = new ArrayList<>(420);
        Matrix4f base = new Matrix4f(toModel).scale(0.74f);
        float R = 9.2f;
        float[][] c = new float[3][];
        for (int k = 0; k < 3; k++) {
            float a = (float) (-Math.PI / 2 + k * TAU / 3);
            c[k] = new float[]{cos(a) * R, sin(a) * R};
        }
        Node root = new Node();
        // rays of light between the corners, breathing in and out
        for (int i = 0; i < 12; i++) {
            float a = i * TAU / 12 + t * 0.12f, len = 4 + 2.6f * (0.5f + 0.5f * sin(t * 3 + i * 1.7));
            root.add(feather(SPIKE, 1.3f, len, cos(a) * 6, sin(a) * 6, -0.55f - i * 0.004f, 0, 0, a + (float) Math.PI / 2));
        }
        // tufts of feathers at the corners, swaying
        for (int k = 0; k < 3; k++) {
            float th = (float) Math.atan2(c[k][1], c[k][0]);
            for (int j = 0; j < 5; j++) {
                float phi = th + (j - 2) * 0.3f + 0.05f * sin(t * 1.6 + j * 0.9 + k * 2.1);
                float len = 8.6f - Math.abs(j - 2) * 1.5f;
                root.add(feather(BLADES[(j + k) % 4], 2.7f, len, c[k][0] * 0.9f, c[k][1] * 0.9f, -0.3f - j * 0.02f, 0.08f, 0, phi + (float) Math.PI / 2));
            }
        }
        // the gold frame
        frame(root, c, 1.5f, 1.3f, 0.25f);
        // a smaller triangle turning the other way in front
        float[][] inner = new float[3][];
        for (int k = 0; k < 3; k++) {
            float a = (float) (Math.PI / 2 + k * TAU / 3) - t * 0.7f;
            inner[k] = new float[]{cos(a) * 4.9f, sin(a) * 4.9f};
        }
        frame(root, inner, 0.7f, 0.5f, 0.9f);
        // the eye, blinking every few seconds
        float k = (t / 3.7f) % 1;
        float open = k < 0.06f ? 0.12f + 0.88f * Math.abs(cos(k / 0.06f * Math.PI)) : 1;
        Node eye = Node.mesh(2, 5.2f, 5.2f, 0, EYE).at(0, 0.4f, 1.3f);
        eye.sy = open;
        root.add(eye);
        // golden motes rising around it
        for (int i = 0; i < 12; i++) {
            float q = (t * 0.3f + i / 12f) % 1, s = sin(Math.PI * q);
            Node mote = Node.mesh(3, 0.7f, 0.7f, 0.7f, RING).at(sin(i * 2.39) * (4 + i % 3 * 2.5f), -10 + q * 21, 1.6f + (i % 2) * 0.4f);
            mote.sx = mote.sy = mote.sz = s;
            mote.rz = t * 2 + i;
            if (s > 0.05f) root.add(mote);
        }
        emit(root, base, out, 0xFFFFFFFF, true);
        // the marble inside the frame
        float[][] uv = new float[3][];
        for (int i = 0; i < 3; i++) uv[i] = new float[]{PLATE[0] + 8 + (c[i][0] / R * 0.5f + 0.5f) * (PLATE[2] - 16), PLATE[1] + 6 + (0.5f - c[i][1] / R * 0.5f) * (PLATE[3] - 12)};
        poly(base, out, new float[][]{{c[0][0], c[0][1], 0}, {c[1][0], c[1][1], 0}, {c[2][0], c[2][1], 0}}, uv);
        // the ring of runes behind, turning slowly
        int n = 30;
        float rIn = 10.4f, rOut = 12.6f, off = t * 0.35f;
        for (int i = 0; i < n; i++) {
            float a0 = i * TAU / n + off, a1 = (i + 1) * TAU / n + off;
            float u0 = RUNES[0] + RUNES[2] * ((i % 15) / 15f), u1 = u0 + RUNES[2] / 15f, vi = RUNES[1] + RUNES[3] - 4, vo = RUNES[1] + 4;
            poly(base, out, new float[][]{{cos(a0) * rIn, sin(a0) * rIn, -0.9f}, {cos(a1) * rIn, sin(a1) * rIn, -0.9f},
                    {cos(a1) * rOut, sin(a1) * rOut, -0.9f}, {cos(a0) * rOut, sin(a0) * rOut, -0.9f}}, new float[][]{{u0, vi}, {u1, vi}, {u1, vo}, {u0, vo}});
        }
        return out;
    }

    /** Gold bars along the edges of a triangle. */
    private static void frame(Node parent, float[][] c, float w, float d, float z) {
        for (int k = 0; k < 3; k++) {
            float[] a = c[k], b = c[(k + 1) % 3];
            float len = (float) Math.hypot(b[0] - a[0], b[1] - a[1]) + w;
            parent.add(Node.mesh(3, len, w, d, RING).at((a[0] + b[0]) / 2, (a[1] + b[1]) / 2, z).rot(0, 0, (float) Math.atan2(b[1] - a[1], b[0] - a[0])));
        }
    }

    /** A flat polygon (3 or 4 corners in page pixels, UVs in atlas pixels), both sides, glowing. */
    private static void poly(Matrix4f m, List<CompanionModel.Quad> out, float[][] p, float[][] uvPx) {
        float[][] pp = p.length == 3 ? new float[][]{p[0], p[1], p[2], p[2]} : p;
        float[][] uu = uvPx.length == 3 ? new float[][]{uvPx[0], uvPx[1], uvPx[2], uvPx[2]} : uvPx;
        Vector3f e1 = new Vector3f(pp[1][0] - pp[0][0], pp[1][1] - pp[0][1], pp[1][2] - pp[0][2]);
        Vector3f nrm = e1.cross(new Vector3f(pp[2][0] - pp[0][0], pp[2][1] - pp[0][1], pp[2][2] - pp[0][2]), new Vector3f());
        new Matrix3f(m).invert().transpose().transform(nrm);
        if (nrm.lengthSquared() > 0) nrm.normalize();
        for (int side = 0; side < 2; side++) {
            CompanionModel.Quad q = new CompanionModel.Quad();
            for (int k = 0; k < 4; k++) {
                int i = side == 0 ? k : 3 - k;
                Vector3f v = m.transformPosition(new Vector3f(pp[i][0], pp[i][1], pp[i][2]));
                q.pos[k * 3] = v.x;
                q.pos[k * 3 + 1] = v.y;
                q.pos[k * 3 + 2] = v.z;
                q.uv[k * 2] = uu[i][0] / AT;
                q.uv[k * 2 + 1] = uu[i][1] / AT;
            }
            float s = side == 0 ? 1 : -1;
            q.nx = nrm.x * s;
            q.ny = nrm.y * s;
            q.nz = nrm.z * s;
            q.bright = true;
            out.add(q);
        }
    }
}
