package net.slimeclient.cosmetic;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/**
 * The Apex Pass cosmetics exactly as the preview page builds them ("Apex Pass-cosmetics.html", exported by
 * tools/export-apex-models.js into assets/slimeclient/apex/apex.bin): node trees of meshes for the worn items, and
 * the emote and the death of every bundle as 30 fps recordings (player rig, prop meshes, particles). Page space:
 * pixels, feet at 0, +y up, the player faces +z. Independent of Minecraft's render API (identical in every mod).
 */
public final class ApexData {
    private ApexData() {}

    public static final int SOLID = 0, GLOW = 1, CLEAR = 2, ADD = 3;

    /** Quads of one mesh: per quad 4 corners Ã— (x y z u v), 4 ARGB colours and a normal. */
    public static final class Mesh {
        public int kind, tex;
        public boolean twoSided;
        public float opacity;
        public int quads;
        public float[] v;
        public int[] c;
        public float[] n;
    }

    public static final class Node {
        public int parent;
        public String tag;
        public final float[] pos = new float[3], quat = new float[4], scale = new float[3];
        public boolean visible;
        public final Map<String, Float> ud = new HashMap<>();
        public int[] meshes;

        public float ud(String k, float def) {
            Float f = ud.get(k);
            return f == null ? def : f;
        }
    }

    public static final class Model {
        public Node[] nodes;
        public Mesh[] meshes;
        public final Map<String, Integer> tags = new HashMap<>();

        public int tag(String t) {
            Integer i = tags.get(t);
            return i == null ? -1 : i;
        }

        public int count(String prefix) {
            int n = 0;
            while (tags.containsKey(prefix + n)) n++;
            return n;
        }
    }

    /** A prop of a recording: its meshes and per frame null (hidden) or a 3Ã—4 matrix (columns) plus the opacity. */
    public static final class Track {
        public Mesh[] meshes;
        public float[][] frames;
    }

    public static final class Clip {
        public float fps;
        public int n;
        /** Per frame: the player root (page space, 12), visible, Minecraft bones (6 Ã— x y z xRot yRot zRot), skin boxes (6 Ã— 12), skin (rgb, emissive rgb). */
        public float[] root, bones, boxes, skin;
        public byte[] vis;
        public Track[] tracks;
        /** t, mode, x y z, vx vy vz, life, size, grav, flut, drag, r g b. */
        public float[][] spawns;

        public float duration() {
            return n / fps;
        }
    }

    public static final class Bundle {
        public String key;
        public final Map<String, Model> models = new HashMap<>();
        public Clip emote, death, emote2;
        /** The Kurumi duel (kurumiduel.bin): the blade fighter with every effect, and the pistol fighter. */
        public Clip duel, duelg;
        public String style;
    }

    public static String[] textures = new String[0];
    /** The bundles there are ("nature", "nature.eiche", â€¦); each is read from apex/<key>.bin the first time it is used. */
    private static java.util.Set<String> keys;
    private static final Map<String, Bundle> bundles = new HashMap<>();

    public static synchronized Bundle get(String key) {
        if (keys == null) index();
        if (key == null || !keys.contains(key)) return null;
        Bundle b = bundles.get(key);
        if (b == null && !bundles.containsKey(key)) {
            b = load(key);
            bundles.put(key, b);
        }
        return b;
    }

    /** True if the bundle exists (without loading it). */
    public static synchronized boolean exists(String key) {
        if (keys == null) index();
        return key != null && keys.contains(key);
    }

    private static DataInputStream open(String file) throws java.io.IOException {
        InputStream raw = ApexData.class.getResourceAsStream("/assets/slimeclient/apex/" + file);
        if (raw == null) return null;
        return new DataInputStream(new BufferedInputStream(new GZIPInputStream(raw, 1 << 16), 1 << 16));
    }

    private static void index() {
        keys = new java.util.HashSet<>();
        try (DataInputStream in = open("apex.bin")) {
            if (in == null || !"APX3".equals(in.readUTF())) return;
            String[] tex = new String[in.readInt()];
            for (int i = 0; i < tex.length; i++) tex[i] = in.readUTF();
            textures = tex;
            int nb = in.readInt();
            for (int b = 0; b < nb; b++) keys.add(in.readUTF());
        } catch (Exception e) {
            net.slimeclient.SlimeClient.LOG.error("Apex cosmetics failed to load", e);
        }
    }

    private static Bundle load(String key) {
        try (DataInputStream in = open(key + ".bin")) {
            if (in == null || !"APB3".equals(in.readUTF())) return null;
            Bundle bu = new Bundle();
            bu.key = in.readUTF();
            int nm = in.readInt();
            for (int m = 0; m < nm; m++) {
                String name = in.readUTF();
                bu.models.put(name, model(in));
            }
            int nc = in.readInt();
            for (int c = 0; c < nc; c++) {
                String name = in.readUTF();
                Clip clip = clip(in);
                if ("emote".equals(name)) bu.emote = clip;
                else if ("emote2".equals(name)) bu.emote2 = clip;
                else if ("duel".equals(name)) bu.duel = clip;
                else if ("duelg".equals(name)) bu.duelg = clip;
                else bu.death = clip;
            }
            bu.style = in.readUTF();
            return bu;
        } catch (Exception e) {
            net.slimeclient.SlimeClient.LOG.error("Apex bundle " + key + " failed to load", e);
            return null;
        }
    }

    private static float[] floats(DataInputStream in, int n) throws java.io.IOException {
        float[] f = new float[n];
        for (int i = 0; i < n; i++) f[i] = in.readFloat();
        return f;
    }

    private static Mesh mesh(DataInputStream in) throws java.io.IOException {
        Mesh m = new Mesh();
        m.kind = in.readUnsignedByte();
        m.tex = in.readShort();
        m.twoSided = in.readUnsignedByte() != 0;
        m.opacity = in.readFloat();
        int q = in.readInt();
        m.quads = q;
        m.v = new float[q * 20];
        m.c = new int[q * 4];
        m.n = new float[q * 3];
        for (int i = 0; i < q; i++) {
            for (int k = 0; k < 20; k++) m.v[i * 20 + k] = in.readFloat();
            for (int k = 0; k < 4; k++) m.c[i * 4 + k] = in.readInt();
            for (int k = 0; k < 3; k++) m.n[i * 3 + k] = in.readByte() / 127f;
        }
        return m;
    }

    private static Model model(DataInputStream in) throws java.io.IOException {
        Model mo = new Model();
        mo.nodes = new Node[in.readInt()];
        for (int i = 0; i < mo.nodes.length; i++) {
            Node n = new Node();
            n.parent = in.readInt();
            n.tag = in.readUTF();
            for (int k = 0; k < 3; k++) n.pos[k] = in.readFloat();
            for (int k = 0; k < 4; k++) n.quat[k] = in.readFloat();
            for (int k = 0; k < 3; k++) n.scale[k] = in.readFloat();
            n.visible = in.readUnsignedByte() != 0;
            int ud = in.readShort();
            for (int k = 0; k < ud; k++) n.ud.put(in.readUTF(), in.readFloat());
            n.meshes = new int[in.readShort()];
            for (int k = 0; k < n.meshes.length; k++) n.meshes[k] = in.readInt();
            mo.nodes[i] = n;
            if (!n.tag.isEmpty()) mo.tags.put(n.tag, i);
        }
        mo.meshes = new Mesh[in.readInt()];
        for (int i = 0; i < mo.meshes.length; i++) mo.meshes[i] = mesh(in);
        return mo;
    }

    private static Clip clip(DataInputStream in) throws java.io.IOException {
        Clip c = new Clip();
        c.fps = in.readFloat();
        c.n = in.readInt();
        c.root = floats(in, c.n * 12);
        c.vis = new byte[c.n];
        in.readFully(c.vis);
        c.bones = floats(in, c.n * 36);
        c.boxes = floats(in, c.n * 72);
        c.skin = floats(in, c.n * 6);
        c.tracks = new Track[in.readInt()];
        for (int t = 0; t < c.tracks.length; t++) {
            Track tr = new Track();
            tr.meshes = new Mesh[in.readShort()];
            for (int k = 0; k < tr.meshes.length; k++) tr.meshes[k] = mesh(in);
            tr.frames = new float[c.n][];
            float[] prev = null;
            for (int f = 0; f < c.n; f++) {
                int flag = in.readUnsignedByte();
                if (flag == 0) prev = null;
                else if (flag == 2) prev = floats(in, 13);
                tr.frames[f] = prev;
            }
            c.tracks[t] = tr;
        }
        c.spawns = new float[in.readInt()][];
        for (int i = 0; i < c.spawns.length; i++) c.spawns[i] = floats(in, 16);
        return c;
    }
}
