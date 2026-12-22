package net.slimeclient.cosmetic;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 2.43: the decorations of the Slime Hideouts. Reads assets/slimeclient/deco/deco.bin (made by tools/deco) and turns a
 * placed model into quads: parts that never move are worked out once per placed piece, moving parts and sparks every
 * frame. The launcher shows the same models with renderer/decofx.js, op for op. Same code on every Minecraft version.
 */
public final class DecoModels {
    private DecoModels() {}

    /** Texture indices for ApexRender: the deco atlas (its first cell is plain white), the TV clip, then the badges. */
    public static final int ATLAS = -10, TV = -11, BADGES = -100;
    private static final int LIGHT_KIND = 3, ADD_KIND = 4, STRIDE = 20;
    private static final float TAU = (float) (Math.PI * 2);

    private static final class Op {
        char kind, axis;
        float v, hz, ph, amp, r, lo, hi, fps;
        int n, i, to;
    }

    private static final class Part {
        int kind, off, n, tex;
        float x, y, z;
        Op[] ops;
        /** x y z nx ny nz u v per corner */
        float[] f;
        int[] col;
    }

    private static final class Fx {
        int n, tex, kind;
        float life, g, swirl, size0, size1, spin;
        float[] at, box, v, rv, c0, c1;
        boolean flat, steady;
    }

    public static final class Model {
        public String mount;
        public float[] view;
        public float[][] solid;
        public int[][] lights;
        /** Quads in all. */
        public int quads;
        Part[] parts;
        Fx[] fx;
        boolean moving;
    }

    private static Map<String, Model> models;
    private static byte[] data;
    private static int base;

    public static Model get(String id) {
        load();
        return models.get(id);
    }

    /** The coarse copy for far away, or the model itself. */
    public static Model far(String id) {
        Model m = get(id + "~");
        return m == null ? get(id) : m;
    }

    /** Frees the model data (left the hideout). */
    public static synchronized void unload() {
        models = null;
        data = null;
    }

    private static synchronized void load() {
        if (models != null) return;
        Map<String, Model> out = new HashMap<>();
        try (InputStream in = DecoModels.class.getResourceAsStream("/assets/slimeclient/deco/deco.bin")) {
            if (in == null) throw new IOException("deco.bin is missing");
            data = in.readAllBytes();
            int len = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN).getInt(4);
            base = 8 + len;
            JsonObject root = JsonParser.parseString(new String(data, 8, len, StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonObject("models");
            for (String id : root.keySet()) out.put(id, model(root.getAsJsonObject(id)));
        } catch (Exception e) {
            net.slimeclient.SlimeClient.LOG.error("The hideout decorations could not be read", e);
        }
        models = out;
    }

    private static float num(JsonObject o, String k, float def) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsFloat() : def;
    }

    private static float[] arr(JsonElement e) {
        JsonArray a = e.getAsJsonArray();
        float[] f = new float[a.size()];
        for (int i = 0; i < f.length; i++) f[i] = a.get(i).getAsFloat();
        return f;
    }

    private static Model model(JsonObject o) {
        Model m = new Model();
        m.mount = o.get("mount").getAsString();
        m.view = arr(o.get("view"));
        m.quads = o.get("n").getAsInt();
        JsonArray s = o.getAsJsonArray("solid"), l = o.getAsJsonArray("lights"), p = o.getAsJsonArray("parts"), x = o.getAsJsonArray("fx");
        m.solid = new float[s.size()][];
        for (int i = 0; i < m.solid.length; i++) m.solid[i] = arr(s.get(i));
        m.lights = new int[l.size()][4];
        for (int i = 0; i < m.lights.length; i++) for (int k = 0; k < 4; k++) m.lights[i][k] = l.get(i).getAsJsonArray().get(k).getAsInt();
        int off = o.get("off").getAsInt();
        m.parts = new Part[p.size()];
        for (int i = 0; i < m.parts.length; i++) {
            JsonObject j = p.get(i).getAsJsonObject();
            Part t = m.parts[i] = new Part();
            t.kind = j.get("kind").getAsInt();
            t.off = off + j.get("off").getAsInt() * 4 * STRIDE;
            t.n = j.get("n").getAsInt();
            t.tex = (int) num(j, "tex", 0);
            float[] at = arr(j.get("at"));
            t.x = at[0];
            t.y = at[1];
            t.z = at[2];
            JsonArray ops = j.getAsJsonArray("ops");
            t.ops = new Op[ops.size()];
            for (int k = 0; k < t.ops.length; k++) t.ops[k] = op(ops.get(k).getAsJsonObject());
            if (t.ops.length > 0) m.moving = true;
        }
        m.fx = new Fx[x.size()];
        for (int i = 0; i < m.fx.length; i++) {
            JsonObject j = x.get(i).getAsJsonObject();
            Fx f = m.fx[i] = new Fx();
            f.n = j.get("n").getAsInt();
            f.tex = j.get("tex").getAsInt();
            f.kind = j.get("kind").getAsInt();
            f.life = num(j, "life", 1);
            f.g = num(j, "g", 0);
            f.swirl = num(j, "swirl", 0);
            f.spin = num(j, "spin", 0);
            f.at = arr(j.get("at"));
            f.box = arr(j.get("box"));
            f.v = arr(j.get("v"));
            f.rv = arr(j.get("rv"));
            float[] size = arr(j.get("size"));
            f.size0 = size[0];
            f.size1 = size[1];
            f.c0 = arr(j.getAsJsonArray("c").get(0));
            f.c1 = arr(j.getAsJsonArray("c").get(1));
            f.flat = num(j, "flat", 0) > 0;
            f.steady = num(j, "steady", 0) > 0;
        }
        return m;
    }

    private static Op op(JsonObject j) {
        Op o = new Op();
        // spin, sway, bob, pulse, orbit, blink, hue, frame: 'w' for sway and 'l' for blink, the others by their first letter
        o.kind = switch (j.get("op").getAsString()) {
            case "sway" -> 'w';
            case "blink" -> 'l';
            default -> j.get("op").getAsString().charAt(0);
        };
        o.axis = j.has("ax") ? j.get("ax").getAsString().charAt(0) : 'y';
        o.v = num(j, "v", 0);
        o.hz = num(j, "hz", 0);
        o.ph = num(j, "ph", 0);
        o.amp = num(j, "amp", 0);
        o.r = num(j, "r", 0);
        o.lo = num(j, "lo", 1);
        o.hi = num(j, "hi", 1);
        o.fps = num(j, "fps", 1);
        o.n = (int) num(j, "n", 1);
        o.i = (int) num(j, "i", 0);
        o.to = (int) num(j, "to", o.i);
        return o;
    }

    private static void decode(Part p) {
        if (p.f != null) return;
        int n = p.n * 4;
        float[] f = new float[n * 8];
        int[] c = new int[n];
        ByteBuffer b = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        for (int i = 0, at = base + p.off; i < n; i++, at += STRIDE) {
            int o = i * 8;
            for (int k = 0; k < 3; k++) f[o + k] = b.getShort(at + k * 2) / 4096f;
            for (int k = 0; k < 3; k++) f[o + 3 + k] = b.get(at + 8 + k) / 127f;
            c[i] = (b.get(at + 15) & 255) << 24 | (b.get(at + 12) & 255) << 16 | (b.get(at + 13) & 255) << 8 | b.get(at + 14) & 255;
            // the uv of an atlas picture; everything else takes the white cell
            float u = (b.getShort(at + 16) & 0xFFFF) / 65535f, v = (b.getShort(at + 18) & 0xFFFF) / 65535f;
            f[o + 6] = p.tex > 0 ? (p.tex + Math.max(0.01f, Math.min(0.99f, u))) / 8 : 0.0625f;
            f[o + 7] = p.tex > 0 ? v : 0.5f;
        }
        if (p.kind == ADD_KIND) for (int q = 0; q < p.n; q++) light(c, q * 4);
        p.f = f;
        p.col = c;
    }

    /** Light that fades to black in the model fades to see-through here: the brightest channel becomes the strength. */
    private static void light(int[] c, int at) {
        int best = 0, top = -1;
        for (int k = 0; k < 4; k++) {
            int m = Math.max(c[at + k] >> 16 & 255, Math.max(c[at + k] >> 8 & 255, c[at + k] & 255));
            if (m > top) {
                top = m;
                best = c[at + k];
            }
        }
        for (int k = 0; k < 4; k++) {
            int v = c[at + k], m = Math.max(v >> 16 & 255, Math.max(v >> 8 & 255, v & 255)), from = m < 8 ? best : v, big = m < 8 ? Math.max(1, top) : m;
            c[at + k] = (v >>> 24) * m / 255 << 24 | (from >> 16 & 255) * 255 / big << 16 | (from >> 8 & 255) * 255 / big << 8 | (from & 255) * 255 / big;
        }
    }

    // ------------------------------------------------------------------ one placed piece
    /** What of a placed piece never moves, worked out once: a flat list per way of drawing. */
    public static final class Still {
        final Model model;
        final ApexOut lit = new ApexOut(), bright = new ApexOut();

        public Still(Model model, Matrix4f at) {
            this.model = model;
            Matrix4f m = new Matrix4f();
            for (Part p : model.parts) if (p.ops.length == 0) emit(p, m.set(at).translate(p.x, p.y, p.z), 1, null, lit, bright);
        }
    }

    private static final Vector3f P = new Vector3f(), N = new Vector3f();
    private static final Matrix3f NM = new Matrix3f();

    private static void emit(Part p, Matrix4f m, float bright, float[] hue, ApexOut lit, ApexOut full) {
        decode(p);
        boolean shaded = p.kind == 0 || p.kind == 2;
        ApexOut.Batch b = (shaded ? lit : full).batch(p.kind == ADD_KIND ? ApexData.ADD : p.kind >= 2 ? ApexData.CLEAR : shaded ? ApexData.SOLID : ApexData.GLOW, ATLAS);
        m.normal(NM);
        for (int q = 0; q < p.n; q++) for (int k = 0; k < 4; k++) {
            int i = q * 4 + k, o = i * 8;
            m.transformPosition(P.set(p.f[o], p.f[o + 1], p.f[o + 2]));
            if (shaded) {
                NM.transform(N.set(p.f[o + 3], p.f[o + 4], p.f[o + 5]));
                if (N.lengthSquared() > 1e-12f) N.normalize();
            } else N.set(0, 1, 0);
            b.add(P.x, P.y, P.z, p.f[o + 6], p.f[o + 7], color(p.col[i], bright, hue), N.x, N.y, N.z);
        }
    }

    private static int byteOf(float v) {
        return v <= 0 ? 0 : v >= 255 ? 255 : (int) v;
    }

    private static int color(int c, float bright, float[] hue) {
        if (bright == 1 && hue == null) return c;
        float r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
        int a = c >>> 24;
        if (hue != null) {
            float x = hue[0] * r + hue[2] * g + hue[1] * b, y = hue[1] * r + hue[0] * g + hue[2] * b, z = hue[2] * r + hue[1] * g + hue[0] * b;
            r = Math.max(0, Math.min(255, x));
            g = Math.max(0, Math.min(255, y));
            b = Math.max(0, Math.min(255, z));
        }
        return a << 24 | byteOf(r * bright) << 16 | byteOf(g * bright) << 8 | byteOf(b * bright);
    }

    private static float wave(Op o, double t) {
        return (float) Math.sin(TAU * ((o.hz * t + o.ph) % 1));
    }

    private static void turn(Matrix4f m, char axis, float a) {
        if (axis == 'x') m.rotateX(a);
        else if (axis == 'y') m.rotateY(a);
        else m.rotateZ(a);
    }

    /** The whole piece at time {@code t} (seconds): still parts copied, moving parts and sparks worked out. */
    public static void draw(Still s, Matrix4f at, double t, boolean sparks, float[] right, float[] up, ApexOut lit, ApexOut full) {
        copy(s.lit, lit);
        copy(s.bright, full);
        Matrix4f m = new Matrix4f();
        if (s.model.moving) for (Part p : s.model.parts) if (p.ops.length > 0) moving(p, m.set(at).translate(p.x, p.y, p.z), t, lit, full);
        if (sparks) for (Fx f : s.model.fx) sparks(f, at, t, right, up, full);
    }

    private static void copy(ApexOut from, ApexOut to) {
        for (ApexOut.Batch b : from.batches) {
            if (b.n == 0) continue;
            ApexOut.Batch o = to.batch(b.kind, b.tex);
            int need = o.n + b.n;
            if (need > o.col.length) {
                int size = Math.max(need, o.col.length * 2);
                o.col = java.util.Arrays.copyOf(o.col, size);
                o.f = java.util.Arrays.copyOf(o.f, size * 8);
            }
            System.arraycopy(b.f, 0, o.f, o.n * 8, b.n * 8);
            System.arraycopy(b.col, 0, o.col, o.n, b.n);
            o.n = need;
        }
    }

    private static void moving(Part p, Matrix4f m, double t, ApexOut lit, ApexOut full) {
        float bright = 1;
        float[] hue = null;
        for (Op o : p.ops) switch (o.kind) {
            case 's' -> turn(m, o.axis, (float) Math.toRadians(o.v * t % 360));
            case 'w' -> turn(m, o.axis, (float) Math.toRadians(wave(o, t) * o.amp));
            case 'b' -> {
                float d = wave(o, t) * o.amp;
                m.translate(o.axis == 'x' ? d : 0, o.axis == 'y' ? d : 0, o.axis == 'z' ? d : 0);
            }
            case 'p' -> m.scale(1 + wave(o, t) * o.amp);
            case 'o' -> {
                double a = TAU * ((o.hz * t + o.ph) % 1);
                m.translate((float) Math.cos(a) * o.r, 0, (float) Math.sin(a) * o.r).rotateY((float) (Math.PI / 2 - a));
            }
            case 'l' -> bright *= o.lo + (o.hi - o.lo) * (0.5f + 0.5f * wave(o, t) * (float) Math.sin(TAU * (o.hz * 0.37 * t % 1)));
            case 'h' -> {
                double a = TAU * ((o.hz * t + o.ph) % 1);
                float c = (float) Math.cos(a), k = (1 - c) / 3, q = (float) (Math.sqrt(1 / 3.0) * Math.sin(a));
                hue = new float[]{c + k, k + q, k - q};
            }
            case 'f' -> {
                int k = (int) Math.floorMod((long) Math.floor(t * o.fps), (long) o.n);
                if (k < o.i || k > o.to) return;
            }
            default -> { }
        }
        emit(p, m, bright, hue, lit, full);
    }

    private static float rnd(int i, int c, int k) {
        int h = (i + 1) * 374761393 + c * 668265263 + (k + 7) * 1274126177;
        h = (h ^ h >>> 13) * 1274126177;
        h ^= h >>> 16;
        return (h & 0xFFFFFFFFL) / 4294967296f;
    }

    private static float mix(float a, float b, float t) {
        return a + (b - a) * t;
    }

    private static void sparks(Fx e, Matrix4f m, double t, float[] right, float[] up, ApexOut out) {
        boolean add = e.kind == ADD_KIND;
        ApexOut.Batch b = out.batch(add ? ApexData.ADD : ApexData.CLEAR, ATLAS);
        float scale = m.getScale(P).x;
        float rx = right[0], ry = right[1], rz = right[2], ux = up[0], uy = up[1], uz = up[2];
        if (e.flat) {
            m.transformDirection(P.set(1, 0, 0)).normalize();
            rx = P.x;
            ry = P.y;
            rz = P.z;
            m.transformDirection(P.set(0, 0, -1)).normalize();
            ux = P.x;
            uy = P.y;
            uz = P.z;
        }
        for (int i = 0; i < e.n; i++) {
            double at = t / e.life + (e.steady ? 0.5 : rnd(i, 0, 0));
            long whole = (long) Math.floor(at);
            int c = (int) (whole & 0xFFFF);
            float f = (float) (at - whole), age = f * e.life;
            float x = e.box[0] * q(i, c, 1) + (e.v[0] + e.rv[0] * q(i, c, 4)) * age, z = e.box[2] * q(i, c, 3) + (e.v[2] + e.rv[2] * q(i, c, 6)) * age;
            float y = e.box[1] * q(i, c, 2) + (e.v[1] + e.rv[1] * q(i, c, 5)) * age - e.g * age * age / 2;
            if (e.swirl != 0) {
                float a = e.swirl * TAU * f, s = (float) Math.sin(a), k = (float) Math.cos(a), nx = x * k + z * s;
                z = z * k - x * s;
                x = nx;
            }
            float fade = e.steady ? 1 : Math.min(1, f * 6) * Math.min(1, (1 - f) * 3);
            float size = mix(e.size0, e.size1, e.steady ? 0 : f) * scale / 2, turn = e.spin * age;
            float alpha = mix(e.c0[3], e.c1[3], f) * fade;
            if (alpha < 2 || size <= 0) continue;
            int col = byteOf(alpha) << 24 | byteOf(mix(e.c0[0], e.c1[0], f)) << 16 | byteOf(mix(e.c0[1], e.c1[1], f)) << 8 | byteOf(mix(e.c0[2], e.c1[2], f));
            m.transformPosition(P.set(e.at[0] + x, e.at[1] + y, e.at[2] + z));
            float co = (float) Math.cos(turn) * size, si = (float) Math.sin(turn) * size;
            for (int w = 0; w < 4; w++) {
                float cx = w == 0 || w == 3 ? -1 : 1, cy = w < 2 ? -1 : 1, u = cx * co - cy * si, v = cx * si + cy * co;
                b.add(P.x + rx * u + ux * v, P.y + ry * u + uy * v, P.z + rz * u + uz * v, (e.tex + (cx > 0 ? 0.99f : 0.01f)) / 8, cy > 0 ? 0 : 1, col, 0, 1, 0);
            }
        }
    }

    private static float q(int i, int c, int k) {
        return rnd(i, c, k) * 2 - 1;
    }

    // ------------------------------------------------------------------ pictures and letters on trophies
    /** A flat picture (corner a at the bottom left, going right and up in the piece's own space). */
    public static void picture(ApexOut out, int kind, int tex, Matrix4f m, float x0, float y0, float x1, float y1, float z, float u0, float v0, float u1, float v1, int c) {
        ApexOut.Batch b = out.batch(kind, tex);
        NM.set(m).transform(N.set(0, 0, 1)).normalize();
        for (int j = 0; j < 4; j++) {
            boolean r = j == 1 || j == 2, t = j > 1;
            m.transformPosition(P.set(r ? x1 : x0, t ? y1 : y0, z));
            b.add(P.x, P.y, P.z, r ? u1 : u0, t ? v0 : v1, c, N.x, N.y, N.z);
        }
    }

    /** A plain coloured four-cornered face (x y z per corner). */
    public static void face(ApexOut out, int kind, Matrix4f m, float[] xyz, int c) {
        ApexOut.Batch b = out.batch(kind, ATLAS);
        NM.set(m).transform(N.set(0, 0, 1)).normalize();
        for (int j = 0; j < 4; j++) {
            m.transformPosition(P.set(xyz[j * 3], xyz[j * 3 + 1], xyz[j * 3 + 2]));
            b.add(P.x, P.y, P.z, 0.0625f, 0.5f, c, N.x, N.y, N.z);
        }
    }

    /** 5x7 letters, one byte per column, the lowest bit on top. */
    private static final String FONT = "0:3E5149453E 1:00427F4000 2:4261514946 3:2141454B31 4:1814127F10 5:2745454539 6:3C4A494930 7:0171090503 8:3649494936 9:064949291E "
            + "A:7E1111117E B:7F49494936 C:3E41414122 D:7F4141221C E:7F49494941 F:7F09090901 G:3E4149497A H:7F0808087F I:00417F4100 J:2040413F01 K:7F08142241 L:7F40404040 "
            + "M:7F020C027F N:7F0408107F O:3E4141413E P:7F09090906 Q:3E4151215E R:7F09192946 S:4649494931 T:01017F0101 U:3F4040403F V:1F2040201F W:3F4038403F X:6314081463 "
            + "Y:0708700807 Z:6151494543 _:4040404040 a:2054545478 b:7F48444438 c:3844444420 d:384444487F e:3854545418 f:087E090102 g:0C5252523E h:7F08040478 i:00447D4000 "
            + "j:2040443D00 k:7F10284400 l:00417F4000 m:7C04180478 n:7C08040478 o:3844444438 p:7C14141408 q:081414187C r:7C08040408 s:4854545420 t:043F444020 u:3C4040207C "
            + "v:1C2040201C w:3C4030403C x:4428102844 y:0C5050503C z:4464544C44 -:0808080808 !:00005F0000 +:08083E0808 .:0060600000 ?:0201510906 ':0007050700";
    private static final Map<Character, int[]> GLYPHS = new HashMap<>();

    static {
        for (String g : FONT.split(" ")) {
            int[] cols = new int[5];
            for (int i = 0; i < 5; i++) cols[i] = Integer.parseInt(g.substring(2 + i * 2, 4 + i * 2), 16);
            GLYPHS.put(g.charAt(0), cols);
        }
    }

    /** How the depth of a text changes over x (the cloth of the banner). */
    public interface Depth { float at(float x); }

    /** Letters made of small faces, centred on x = {@code cx}, {@code px} = the size of one pixel. */
    public static void text(ApexOut out, int kind, Matrix4f m, String s, float cx, float bottom, float px, int c, Depth z) {
        float x = cx - (s.length() * 6 - 1) * px / 2;
        for (int i = 0; i < s.length(); i++, x += 6 * px) {
            int[] g = GLYPHS.get(s.charAt(i));
            if (g == null) continue;
            for (int k = 0; k < 5; k++) for (int row = 0; row < 7; row++) {
                if ((g[k] >> row & 1) == 0) continue;
                int end = row;
                while (end < 6 && (g[k] >> end + 1 & 1) == 1) end++;
                float a = x + k * px, b = a + px, y0 = bottom + (6 - end) * px, y1 = bottom + (7 - row) * px, za = z.at(a), zb = z.at(b);
                face(out, kind, m, new float[]{a, y0, za, b, y0, zb, b, y1, zb, a, y1, za}, c);
                row = end;
            }
        }
    }

    // ------------------------------------------------------------------ the catalogue
    public record Info(String id, String name, String rarity, String kind, String desc, int price, int icon, String mount, boolean clan, boolean trophy, int accent) {}

    /** What the server sells and what everything is called (GET /api/decos), kept by HideoutNet. */
    public static List<Info> read(JsonArray list) {
        List<Info> out = new ArrayList<>();
        for (JsonElement e : list) {
            JsonObject o = e.getAsJsonObject();
            String a = o.has("accent") ? o.get("accent").getAsString() : "#6BFF8A";
            out.add(new Info(o.get("id").getAsString(), o.get("name").getAsString(), o.get("rarity").getAsString(), o.get("kind").getAsString(),
                    o.has("desc") ? o.get("desc").getAsString() : "", o.get("price").getAsInt(), o.get("icon").getAsInt(),
                    o.has("mount") ? o.get("mount").getAsString() : "floor", o.has("clan") && o.get("clan").getAsBoolean(),
                    o.has("trophy") && o.get("trophy").getAsBoolean(), 0xFF000000 | Integer.parseInt(a.substring(1), 16)));
        }
        return out;
    }
}
