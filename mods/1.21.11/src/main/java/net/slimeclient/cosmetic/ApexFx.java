package net.slimeclient.cosmetic;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * The Apex Pass cosmetics 1:1 as the preview page ("Apex Pass-cosmetics.html") shows them: the page's own models
 * (ApexData) moved exactly like the page's frame() moves them – wings breathing and flapping, bandana tails, the
 * shield's ticking parts and barrier, the three pets' AI, the particles – plus the recorded emotes and deaths.
 * Independent of Minecraft's render API (identical in every mod project); ApexRender draws what lands in an ApexOut.
 *
 * <p>Page space: pixels, +y up, the player faces +z. The "rig" frame of a player: Minecraft's world axes in page
 * pixels around an anchor (the page's world with the player turned by {@code yaw = -bodyRot}).
 */
public final class ApexFx {
    private ApexFx() {}

    /** Page pixels in blocks: the player model is drawn at 0.9375. */
    public static final float PXW = 0.9375f / 16f;
    private static final float PI = (float) Math.PI, TAU = PI * 2;

    // ------------------------------------------------------------------ routing
    /** The bundle an Apex item belongs to ("nature", "tech", "acid", "demon"), or null for every other item. */
    public static String bundle(String id) {
        if (id == null) return null;
        // the Shinigami pet's second version: the same bundle, another model ("pet_shiro")
        if ("shinigamipet_shiro".equals(id)) return "shinigami#shiro";
        // a version of an item ("blossomwings_eiche") is the bundle in that style ("nature.eiche")
        int us = id.lastIndexOf('_');
        if (us > 0) {
            String b = bundle(id.substring(0, us)), styled = b == null ? null : b + "." + id.substring(us + 1);
            return styled != null && ApexData.exists(styled) ? styled : b;
        }
        return switch (id) {
            case "blossomwings", "blossomband", "cherrywood", "blossomwhirl", "blossomrain", "lastblossom", "blossomswing" -> "nature";
            case "thrusterwings", "techvisor", "hexguard", "minibot", "hologrid", "datastream", "datatower", "armrepair" -> "tech";
            case "acidtank", "acidbarrel", "toxicwaste", "intothebarrel", "aciddrink" -> "acid";
            case "demonwings", "demonhorns", "hellshield", "demonspirit", "shadowfire", "hellfire", "hellride", "demonform" -> "demon";
            case "lifenumbers", "fallingapple", "appleshield", "shinigamipet", "shadowsmoke", "shinigaminote" -> "shinigami";
            // Time Control Bundle / Miku-Bakano-Bundle (anime-cosmetics.html)
            case "kurumiheaddress", "kurumiclock", "kurumidress", "kurumitime", "kurumishadow", "kurumicat" -> "kurumi";
            case "bakanophones", "bakanocardigan", "bakanoheat", "bakanosound", "bakanocan" -> "bakano";
            // the holiday bundles (limited: only in the Item Shop while their holiday lasts)
            case "xmashat", "xmaswings", "xmascape", "xmasshield", "xmasdeath", "xmasaura", "xmaspet" -> "xmas";
            case "hallohat", "hallowings", "hallocape", "halloshield", "hallodeath", "halloaura", "hallopet" -> "halloween";
            case "easterears", "easterwings", "eastercape", "eastershield", "easterdeath", "easteraura", "easterpet" -> "easter";
            case "oktohat", "oktocape", "oktoshield", "oktodeath", "oktoaura", "oktopet", "oktoprost" -> "oktoberfest";
            case "nyhat", "nywings", "nycape", "nyshield", "nydeath", "nyaura", "nypet", "nyfirework" -> "newyear";
            // the second anime page (Elemental Realm / Sword Realm)
            default -> Anime2Fx.bundle(id);
        };
    }

    /** The five holiday bundles of the holiday page. */
    static boolean holiday(String family) {
        return "xmas".equals(family) || "halloween".equals(family) || "easter".equals(family) || "oktoberfest".equals(family) || "newyear".equals(family);
    }

    /** The page's {@code new THREE.Color(hex).multiplyScalar(mul)} as it ends up on screen (HDR through the tone mapping). */
    static int hdr(int rgb, float mul) {
        return aces(lin(((rgb >> 16) & 255) / 255f) * mul, lin(((rgb >> 8) & 255) / 255f) * mul, lin((rgb & 255) / 255f) * mul);
    }

    private static float lin(float c) {
        return c <= 0.04045f ? c / 12.92f : (float) Math.pow((c + 0.055f) / 1.055f, 2.4f);
    }

    private static float srgb(float v) {
        return v <= 0.0031308f ? 12.92f * v : 1.055f * (float) Math.pow(v, 1 / 2.4f) - 0.055f;
    }

    /** The page's ACES tone mapping + sRGB output (tools/apex/export-page.js __aces) of a linear HDR colour. */
    static int aces(float r, float g, float b) {
        r /= 0.6f;
        g /= 0.6f;
        b /= 0.6f;
        float ir = 0.59719f * r + 0.35458f * g + 0.04823f * b, ig = 0.076f * r + 0.90834f * g + 0.01566f * b, ib = 0.0284f * r + 0.13383f * g + 0.83777f * b;
        float fr = acesF(ir), fg = acesF(ig), fb = acesF(ib);
        return argb(srgb(clamp(1.60475f * fr - 0.53108f * fg - 0.07367f * fb)), srgb(clamp(-0.10208f * fr + 1.10813f * fg - 0.00605f * fb)),
                srgb(clamp(-0.00327f * fr - 0.07276f * fg + 1.07602f * fb)));
    }

    private static float acesF(float v) {
        return (v * (v + 0.0245786f) - 0.000090537f) / (v * (0.983729f * v + 0.432951f) + 0.238081f);
    }

    public static String bundle(Cosmetics.Entry e) {
        if (e == null) return null;
        String b = bundle(e.id());
        return b != null || e.variantOf() == null ? b : bundle(e.variantOf());
    }

    /** "nature.eiche" → "nature". */
    public static String family(String bundle) {
        if (bundle == null) return null;
        int d = bundle.indexOf('.');
        if (d < 0) d = bundle.indexOf('#');
        return d < 0 ? bundle : bundle.substring(0, d);
    }

    /** "shinigami#shiro" → "shinigami": the data of a bundle (after '#' comes which model of it, like a pet version). */
    static String data(String bundle) {
        if (bundle == null) return null;
        int h = bundle.indexOf('#');
        return h < 0 ? bundle : bundle.substring(0, h);
    }

    private static final Map<String, Integer> TEX_IDS = new HashMap<>();

    /** The index of an exported texture by name, -1 if there is none. */
    static int texId(String name) {
        if (TEX_IDS.isEmpty()) {
            ApexData.exists("");
            String[] t = ApexData.textures;
            for (int i = 0; i < t.length; i++) TEX_IDS.put(t[i], i);
        }
        Integer i = TEX_IDS.get(name);
        return i == null ? -1 : i;
    }

    /**
     * The style a player's Apex emote of {@code family} is drawn in: the version of an item of that bundle they wear
     * (wings, bandana, shield, cape, pet, aura, death – the first found), or the bundle's first style.
     */
    public static String styled(String family, Cosmetics.Look look) {
        if (family == null || look == null) return family;
        for (Cosmetics.Entry e : new Cosmetics.Entry[]{look.wings(), look.bandana(), look.shield(), look.cape(), look.companion(), look.aura(), look.death()}) {
            String b = bundle(e);
            if (b != null && family.equals(family(b))) return b;
        }
        return family;
    }

    /** True if the bundle's model exists (the export may leave some out, like the acid bundle's wings). */
    public static boolean has(String bundle, String model) {
        ApexData.Bundle b = bundle == null ? null : ApexData.get(data(bundle));
        return b != null && b.models.containsKey(model);
    }

    // ------------------------------------------------------------------ math (the page's helpers)
    static float clamp(float x) {
        return Math.max(0, Math.min(1, x));
    }

    static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    static float smooth(float a, float b, float x) {
        float t = clamp((x - a) / (b - a));
        return t * t * (3 - 2 * t);
    }

    static float easeOutBack(float t) {
        float c1 = 1.70158f, c3 = c1 + 1;
        return 1 + c3 * (float) Math.pow(t - 1, 3) + c1 * (float) Math.pow(t - 1, 2);
    }

    static float sin(float a) {
        return (float) Math.sin(a);
    }

    static float cos(float a) {
        return (float) Math.cos(a);
    }

    static float frac(float a) {
        return a - (float) Math.floor(a);
    }

    static float wrap(float a) {
        return (float) Math.atan2(Math.sin(a), Math.cos(a));
    }

    static float rnd(Random r, float a, float b) {
        return a + (b - a) * r.nextFloat();
    }

    // ------------------------------------------------------------------ style
    private static final Map<String, int[]> PCOL = new HashMap<>();

    /** The bundle's particle colours as they look on the page (ARGB). */
    static int[] pcol(String bundle) {
        return PCOL.computeIfAbsent(data(bundle), k -> {
            ApexData.Bundle b = ApexData.get(k);
            try {
                var a = com.google.gson.JsonParser.parseString(b.style).getAsJsonObject().getAsJsonArray("pcol");
                int[] r = new int[a.size()];
                for (int i = 0; i < r.length; i++) r[i] = a.get(i).getAsInt() | 0xFF000000;
                if (r.length > 0) return r;
            } catch (Exception ignored) {
            }
            return new int[]{0xFFFFFFFF};
        });
    }

    // ------------------------------------------------------------------ a posable copy of a model
    /** One model's node tree with its own local transforms (reset to the page's rest pose on every use). */
    public static final class Inst {
        final ApexData.Model mo;
        final int n;
        final float[] pos, scl, op;
        final Quaternionf[] q;
        final boolean[] vis, shown;
        final Matrix4f[] w;

        Inst(ApexData.Model mo) {
            this.mo = mo;
            n = mo.nodes.length;
            pos = new float[n * 3];
            scl = new float[n * 3];
            op = new float[n];
            q = new Quaternionf[n];
            vis = new boolean[n];
            shown = new boolean[n];
            w = new Matrix4f[n];
            for (int i = 0; i < n; i++) {
                q[i] = new Quaternionf();
                w[i] = new Matrix4f();
            }
            reset();
        }

        Inst reset() {
            for (int i = 0; i < n; i++) {
                ApexData.Node nd = mo.nodes[i];
                System.arraycopy(nd.pos, 0, pos, i * 3, 3);
                System.arraycopy(nd.scale, 0, scl, i * 3, 3);
                q[i].set(nd.quat[0], nd.quat[1], nd.quat[2], nd.quat[3]);
                vis[i] = nd.visible;
                op[i] = -1;
            }
            return this;
        }

        int tag(String t) {
            return mo.tag(t);
        }

        float ud(int i, String k, float def) {
            return i < 0 ? def : mo.nodes[i].ud(k, def);
        }

        /** three.js rotation.set(x, y, z) (order XYZ). */
        void rot(int i, float x, float y, float z) {
            if (i >= 0) q[i].rotationXYZ(x, y, z);
        }

        void at(int i, float x, float y, float z) {
            if (i < 0) return;
            pos[i * 3] = x;
            pos[i * 3 + 1] = y;
            pos[i * 3 + 2] = z;
        }

        void size(int i, float x, float y, float z) {
            if (i < 0) return;
            scl[i * 3] = x;
            scl[i * 3 + 1] = y;
            scl[i * 3 + 2] = z;
        }

        /** World matrices of every node, the tree's root placed by {@code base}. */
        Inst solve(Matrix4f base) {
            for (int i = 0; i < n; i++) {
                int p = mo.nodes[i].parent;
                w[i].set(p < 0 ? base : w[p]).translate(pos[i * 3], pos[i * 3 + 1], pos[i * 3 + 2]).rotate(q[i])
                        .scale(scl[i * 3], scl[i * 3 + 1], scl[i * 3 + 2]);
                shown[i] = vis[i] && (p < 0 || shown[p]);
            }
            return this;
        }

        /** Every visible mesh into {@code out}, through {@code pre} × the solved matrices. */
        void emit(ApexOut out, Matrix4f pre, int tint) {
            emit(out, pre, tint, -2, -1);
        }

        /** {@link #emit(ApexOut, Matrix4f, int)}, the meshes with texture {@code tex} tinted with {@code texTint}. */
        void emit(ApexOut out, Matrix4f pre, int tint, int tex, int texTint) {
            Matrix4f m = new Matrix4f();
            for (int i = 0; i < n; i++) {
                int[] ms = mo.nodes[i].meshes;
                if (!shown[i] || ms.length == 0) continue;
                if (pre != null) m.set(pre).mul(w[i]);
                else m.set(w[i]);
                for (int mi : ms) {
                    ApexData.Mesh me = mo.meshes[mi];
                    out.mesh(me, m, op[i] >= 0 ? op[i] : me.opacity, me.tex == tex ? texTint : tint);
                }
            }
        }

        Vector3f point(int i, float x, float y, float z) {
            return w[i].transformPosition(new Vector3f(x, y, z));
        }
    }

    private static final Map<String, Inst> INST = new HashMap<>();

    static Inst inst(String bundle, String model) {
        ApexData.Bundle b = bundle == null ? null : ApexData.get(data(bundle));
        if (b == null) return null;
        ApexData.Model mo = b.models.get(model);
        if (mo == null) return null;
        return INST.computeIfAbsent(data(bundle) + ":" + model, k -> new Inst(mo)).reset();
    }

    /** A number from the bundle's style (the page's settings the export put there), or {@code def}. */
    static float styleNum(String bundle, String key, float def) {
        try {
            ApexData.Bundle b = ApexData.get(data(bundle));
            var o = com.google.gson.JsonParser.parseString(b.style).getAsJsonObject();
            return o.has(key) ? o.get(key).getAsFloat() : def;
        } catch (Exception e) {
            return def;
        }
    }

    private static float[][] NUMS;

    /** The life numbers of the Shinigami bandana: per number x, y, z (head space), width and phase. */
    static float[][] nums() {
        if (NUMS != null) return NUMS;
        try {
            ApexData.Bundle b = ApexData.get("shinigami");
            var a = com.google.gson.JsonParser.parseString(b.style).getAsJsonObject().getAsJsonArray("nums");
            float[][] r = new float[a.size()][];
            for (int i = 0; i < r.length; i++) {
                var e = a.get(i).getAsJsonArray();
                r[i] = new float[]{e.get(0).getAsFloat(), e.get(1).getAsFloat(), e.get(2).getAsFloat(), e.get(3).getAsFloat(), e.get(4).getAsFloat()};
            }
            NUMS = r;
        } catch (Exception e) {
            NUMS = new float[0][];
        }
        return NUMS;
    }

    private static final Matrix4f ID = new Matrix4f();

    // ------------------------------------------------------------------ wings (page frame(): breathing + flap)
    /** {@code flapT}: seconds into a wing beat (2.1 s), or below 0. Solved in page root space. */
    static Inst wings(String bundle, float t, boolean moving, float flapT) {
        Inst in = inst(bundle, "wings");
        if (in == null) return null;
        float boost = flapT >= 0 ? sin(PI * clamp(flapT / 2.1f)) : 0;
        for (int wi = 0; wi < 2; wi++) {
            int w = in.tag("wings." + wi);
            if (w < 0) continue;
            float s = in.ud(w, "side", wi == 0 ? 1 : -1);
            float br = sin(t * (moving ? 2.2f : 1.5f));
            float fold = .5f + .07f * br, lift = .06f * sin(t * 1.5f + .8f), tilt = -.12f;
            if (flapT >= 0) {
                fold = lerp(fold, .02f, boost);
                lift += boost * .5f * sin(flapT * 9);
                tilt -= boost * .15f;
            }
            in.rot(w, tilt, s * fold, s * lift);
            for (int k = 0; ; k++) {
                int g = in.tag("wings." + wi + ".branches." + k);
                if (g < 0) break;
                float ph = in.ud(g, "phase", k * .45f);
                in.rot(g, .04f * sin(t * 1.3f - ph), 0, s * .06f * sin(t * 1.8f - ph) + (flapT >= 0 ? s * .12f * sin(flapT * 9 - ph) : 0));
            }
            // tech: the thruster flames
            for (int k = 0; ; k++) {
                int f = in.tag("wings." + wi + ".flames." + k);
                if (f < 0) break;
                float sc = .45f + .1f * sin(t * 37 + k * 2 + wi) + boost * 1.5f;
                in.size(f, 1 + boost * .5f, sc, 1 + boost * .5f);
            }
        }
        String fa = family(bundle);
        if ("xmas".equals(fa)) {
            // xmasWings' tick: the fairy lights chase (a wing beat makes them all flicker)
            int i = 0;
            for (int wi = 0; wi < 2; wi++) {
                for (int k = 0; ; k++, i++) {
                    int l = in.tag("wings." + wi + ".lights." + k);
                    if (l < 0) break;
                    in.vis[l] = boost > .05f ? (((int) Math.floor(t * 12) + i) % 2 == 0) : (((int) Math.floor(t * 2.2f) + i) % 3 != 0);
                }
            }
        } else if ("newyear".equals(fa)) {
            // nyWings' tick: the rays shoot out further on a wing beat, the stars at their tips sparkle and turn
            int i = 0;
            for (int wi = 0; wi < 2; wi++) {
                for (int k = 0; ; k++, i++) {
                    int ray = in.tag("wings." + wi + ".branches." + k + ".ray");
                    if (ray < 0) break;
                    float rs = 1 + boost * .35f + .04f * sin(t * 3 + i);
                    in.size(ray, rs, rs, rs);
                    int star = in.tag("wings." + wi + ".branches." + k + ".star");
                    float ss = .8f + .45f * Math.max(0, sin(t * 4 + i * 1.7f)) + boost * .6f;
                    in.size(star, ss, ss, ss);
                    in.rot(star, 0, 0, t * 2 + i);
                }
            }
        } else if (Anime2Fx.is(fa)) Anime2Fx.wingsTick(in, bundle, t, boost);
        return in.solve(ID);
    }

    // ------------------------------------------------------------------ bandana (head-local)
    static Inst bandana(String bundle, float t, boolean moving) {
        Inst in = inst(bundle, "bandana");
        if (in == null) return null;
        for (int i = 0; i < 2; i++) {
            int tg = in.tag("tails." + i);
            in.rot(tg, .25f + (moving ? .5f : 0) + .12f * sin(t * 2.2f + i), 0, (i == 1 ? 1 : -1) * (.12f + .08f * sin(t * 1.7f + i * 2)));
        }
        if ("tech".equals(family(bundle))) {
            // scanner light sweeping across the visor, blinking antenna tip
            int scan = in.tag("k0"), tip = in.tag("k1");
            if (scan >= 0) in.pos[scan * 3] = sin(t * 2.2f) * 3.2f;
            if (tip >= 0) in.vis[tip] = frac(t * 1.6f) < .55f;
        } else if ("demon".equals(family(bundle))) {
            // the glowing horn tips pulse
            for (int i = 0; i < 2; i++) {
                float s = 1 + .22f * sin(t * 4 + i * 2);
                in.size(in.tag("k" + i), s, s, s);
            }
        } else if ("kurumi".equals(family(bundle))) {
            // the clock eye: the big hand jumps an hour every second, the small one runs; the twin tails wave down
            in.rot(in.tag("eye.0"), 0, 0, -(float) Math.floor(t) * TAU / 12);
            in.rot(in.tag("eye.1"), 0, 0, -t * .15f);
            for (int i = 0; i < 2; i++) {
                float s = i == 0 ? -1 : 1;
                for (int d = 1; ; d++) {
                    int sg = in.tag("tail." + i + "." + d);
                    if (sg < 0) break;
                    in.rot(sg, .06f * sin(t * 1.9f - d * .7f), 0, s * (.04f + .05f * sin(t * 1.4f - d * .6f)));
                }
            }
        } else if ("bakano".equals(family(bundle))) {
            // the LEDs on the ear cups pulse at 112 BPM
            float b = beat(t);
            for (int i = 0; i < 2; i++) in.size(in.tag("led." + i), 1 + .4f * b, 1 + .4f * b, 1);
        } else if ("halloween".equals(family(bundle))) {
            // the spider on the brim goes up and down its thread
            int sp = in.tag("tails.1");
            if (sp >= 0) in.pos[sp * 3 + 1] = 8.2f + sin(t * 1.3f) * .8f;
        } else if ("easter".equals(family(bundle))) {
            // the flower on the headband sways
            in.rot(in.tag("k0"), 0, 0, sin(t * 1.4f) * .1f);
        } else if ("newyear".equals(family(bundle))) {
            // the glowing "2027" pulses
            float s = 1 + .04f * sin(t * 4);
            in.size(in.tag("k0"), s, s, s);
        } else if (Anime2Fx.is(family(bundle))) Anime2Fx.bandanaTick(in, bundle, t, moving);
        return in.solve(ID);
    }

    /** The page's beatOf(): a 112 BPM pulse. */
    static float beat(float t) {
        return (float) Math.pow(Math.max(0, cos(t * TAU * 1.87f)), 5);
    }

    /** True for a bandana the page hangs on the body (Bakano's neck headphones: origin = the neck, doesn't turn with the head). */
    public static boolean neck(String bundle) {
        return "bakano".equals(family(bundle)) || Anime2Fx.neck(family(bundle));
    }

    // ------------------------------------------------------------------ shield
    /** {@code blockU}: seconds since the block started (the barrier runs 1.7 s), or below 0. */
    static Inst shield(String bundle, float t, float blockU) {
        Inst in = inst(bundle, "shield");
        if (in == null) return null;
        switch (family(bundle)) {
            case "tech" -> in.rot(in.tag("k0"), 0, 0, t * 1.8f);
            case "acid" -> {
                // bubbles rising in the glass tank
                for (int k = 0; ; k++) {
                    int b = in.tag("k" + k);
                    if (b < 0) break;
                    float x = in.ud(b, "x", 0), o = in.ud(b, "o", 0), sp = in.ud(b, "sp", .45f), u = frac(t * sp + o);
                    in.at(b, x + sin(t * 3 + o * 9) * .3f, -4.3f + u * 7.6f, 1.5f);
                    float s = .5f + u * .7f;
                    in.size(b, s, s, s);
                }
            }
            case "demon" -> {
                // the demon face's eyes flicker
                float f = .8f + .2f * sin(t * 9) + (sin(t * 1.3f) > .97f ? .6f : 0);
                in.size(in.tag("k0"), 1, f, 1);
            }
            case "xmas" -> {
                // the 3D bow breathes
                float s = 1 + .04f * sin(t * 3);
                in.size(in.tag("k0"), s, s, s);
            }
            case "easter" -> {
                // the bunny ears on top wiggle
                in.rot(in.tag("k0"), 0, 0, .2f + sin(t * 2) * .08f);
                in.rot(in.tag("k1"), 0, 0, -.2f - sin(t * 2.3f + 1) * .08f);
            }
            case "oktoberfest" -> {
                // a drop of beer falls from the tap
                int d = in.tag("k0");
                float q = frac(t * .8f);
                if (d >= 0) {
                    in.pos[d * 3 + 1] = -q * 3;
                    in.vis[d] = q < .85f;
                }
            }
            case "newyear" -> {
                // the clock's hands run up to midnight every 8 s, the minute hand trembles at twelve
                float c = (t % 8) / 8, left = 1 - smooth(0, .85f, c);
                in.rot(in.tag("k1"), 0, 0, -(left * TAU * .25f) + (c > .9f ? sin(t * 30) * .05f : 0));
                in.rot(in.tag("k0"), 0, 0, -(left * TAU * .25f) / 12);
            }
            default -> {}
        }
        int bar = in.tag("barrier");
        if (bar >= 0) {
            float k = blockU >= 0 ? smooth(0, .18f, blockU) * (1 - smooth(1.4f, 1.7f, blockU)) : 0;
            in.vis[bar] = k > .02f;
            if (k > .02f) {
                in.op[bar] = (.42f + .12f * sin(t * 40)) * k;
                float s = Math.max(.01f, .4f + .6f * easeOutBack(clamp((blockU - .1f) / .3f)));
                in.size(bar, s, s, s);
                in.rot(bar, 0, 0, PI / 6 + blockU * .6f);
            }
        }
        return in.solve(ID);
    }

    /** The shield in the shield item's model space (pixels → the vanilla plate: board centre at z = -1.5 px). */
    public static void shield(ApexOut out, String bundle, float t, float blockU) {
        Inst in = shield(bundle, t, blockU);
        if (in == null) return;
        if ("shinigami".equals(family(bundle))) {
            // the page redraws the shield face all the time (the apple falls through it): 40 frames over 4 s
            int f = (int) Math.floor(frac(t / 4) * 40) % 40;
            int face = texId("shield_shinigami"), glow = texId("shieldglow_shinigami"), ff = texId("shield_shinigami_f" + f), gf = texId("shieldglow_shinigami_f" + f);
            out.texMap = i -> i == face && ff >= 0 ? ff : i == glow && gf >= 0 ? gf : i;
        }
        Matrix4f pre = new Matrix4f().translate(0, 0, -1.5f / 16f).scale(1 / 16f, -1 / 16f, -1 / 16f);
        if ("halloween".equals(family(bundle))) {
            // halloShield's tick: the carved face flickers like a candle (the board's emissive intensity, exported at full glow)
            float ei = Math.min(1, (1.2f + .5f * sin(t * 9) * sin(t * 5.3f + 1) + .2f * sin(t * 23)) * .62f);
            int g = Math.round(clamp(ei) * 255);
            in.emit(out, pre, -1, texId("shieldglow_halloween"), 0xFF000000 | (g << 16) | (g << 8) | g);
        } else in.emit(out, pre, -1);
        out.texMap = null;
    }

    // ------------------------------------------------------------------ Shinigami: life numbers, cape collar, smoke aura
    /** Camera right / up in the space the bandana is built in (set before ApexFx.bandana), and in the world. */
    private static final Vector3f VR = new Vector3f(1, 0, 0), VU = new Vector3f(0, 1, 0), CR = new Vector3f(1, 0, 0), CU = new Vector3f(0, 1, 0);
    private static boolean viewGui = true;

    /** Where the camera looks from, for the parts that face it: {@code pose} is the head part's pose (world-aligned). */
    public static void view(Matrix4f pose, Quaternionf cam, boolean gui) {
        camera(cam);
        viewGui = gui;
        Matrix3f inv = pose.get3x3(new Matrix3f()).invert();
        inv.transform(VR.set(CR));
        inv.transform(VU.set(CU));
        if (VR.lengthSquared() > 1e-12f) VR.normalize();
        if (VU.lengthSquared() > 1e-12f) VU.normalize();
    }

    /** The camera's right and up in the world (the world render's quads are world-aligned). */
    public static void camera(Quaternionf cam) {
        cam.transform(CR.set(1, 0, 0));
        cam.transform(CU.set(0, 1, 0));
    }

    /** Per player: the life numbers' digits (they change now and then) and the smoke's red eyes. */
    static final class Shin {
        final String[] digits = new String[16];
        final float[] next = new float[16], flash = new float[16];
        final float[] eyeNext = {1, 2.5f, 4}, eyeT0 = {-9, -9, -9}, eyeX = new float[3], eyeY = new float[3], eyeZ = new float[3];
        final Random rnd = new Random();
    }

    private static String roll(Random r) {
        int n = 2 + r.nextInt(5);
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < n; i++) s.append((char) ('0' + r.nextInt(10)));
        return s.toString();
    }

    /** A camera-facing quad: centre {@code c}, half sizes along {@code r} and {@code u} (already scaled), uv rect. */
    static void card(ApexOut out, int kind, int tex, Vector3f c, Vector3f r, Vector3f u, float u0, float v0, float u1, float v1, int col, boolean both) {
        float[] xyz = {c.x - r.x + u.x, c.y - r.y + u.y, c.z - r.z + u.z, c.x + r.x + u.x, c.y + r.y + u.y, c.z + r.z + u.z,
                c.x + r.x - u.x, c.y + r.y - u.y, c.z + r.z - u.z, c.x - r.x - u.x, c.y - r.y - u.y, c.z - r.z - u.z};
        float[] uv = {u0, v0, u1, v0, u1, v1, u0, v1};
        Vector3f n = new Vector3f(u).cross(r);
        if (n.lengthSquared() > 1e-12f) n.normalize();
        out.quad(kind, tex, xyz, uv, col, n.x, n.y, n.z);
        if (both) {
            float[] x2 = {xyz[9], xyz[10], xyz[11], xyz[6], xyz[7], xyz[8], xyz[3], xyz[4], xyz[5], xyz[0], xyz[1], xyz[2]};
            float[] uv2 = {u0, v1, u1, v1, u1, v0, u0, v0};
            out.quad(kind, tex, x2, uv2, col, -n.x, -n.y, -n.z);
        }
    }

    /** The red life numbers circling the head (head space of the page, through {@code base}), facing the camera. */
    static void lifeNumbers(ApexOut out, Rig rig, String bundle, Matrix4f base, float t) {
        int tex = texId("shin_digits");
        if (tex < 0) return;
        Shin st = rig.shin == null ? rig.shin = new Shin() : rig.shin;
        float[][] nums = nums();
        float adv = styleNum(bundle, "digitAdv", 26) / 64f, ga = t * .22f, bs = base.getScale(new Vector3f()).x;
        float c = cos(ga), s = sin(ga);
        for (int i = 0; i < nums.length && i < 16; i++) {
            float[] nu = nums[i];
            if (st.digits[i] == null || t > st.next[i] || t < st.next[i] - 30) {
                boolean first = st.digits[i] == null;
                st.digits[i] = roll(st.rnd);
                st.next[i] = t + (first ? rnd(st.rnd, 1.5f, 6) : rnd(st.rnd, 2.5f, 7));
                st.flash[i] = first ? -9 : t;
            }
            // the group turns 0.22 rad/s, every number bobs on its own
            float px = nu[0] * c + nu[2] * s, pz = -nu[0] * s + nu[2] * c, py = nu[1] + sin(t * 1.3f + nu[4]) * .5f;
            Vector3f ctr = base.transformPosition(new Vector3f(px, py, pz));
            Vector3f r, u;
            if (viewGui) {
                // no camera in a menu: the numbers face outwards, like the page's before they turn to the camera
                float l = (float) Math.sqrt(px * px + pz * pz);
                r = base.transformDirection(new Vector3f(pz / l, 0, -px / l)).normalize();
                u = base.transformDirection(new Vector3f(0, 1, 0)).normalize();
            } else {
                r = new Vector3f(VR);
                u = new Vector3f(VU);
            }
            float h = nu[3] / 4, cw = h * .75f;
            float fl = .75f + .25f * sin(t * 7 + nu[4]) + (sin(t * 23 + nu[4] * 3) > .96f ? .5f : 0), f = clamp(1 - (t - st.flash[i]) / .35f);
            // the page's material colour (1.5, .5, .42) × flicker, white for a moment when the number changes
            int col = argb(Math.min(1, 1.5f * fl + 1.5f * f), Math.min(1, .5f * fl + f), Math.min(1, .42f * fl + f));
            String d = st.digits[i];
            int n = d.length();
            for (int k = 0; k < n; k++) {
                int dg = d.charAt(k) - '0';
                float xo = (k - (n - 1) / 2f) * adv * h;
                Vector3f cc = new Vector3f(ctr).add(new Vector3f(r).mul(xo * bs));
                card(out, ApexData.ADD, tex, cc, new Vector3f(r).mul(cw / 2 * bs), new Vector3f(u).mul(h / 2 * bs), dg / 10f, 0, (dg + 1) / 10f, 1, col, true);
            }
        }
    }

    /** The cape's fur collar and skull clasps (page root space through {@code base}, the body part's frame). */
    public static void cape(ApexOut out, String bundle, Matrix4f base) {
        String fa = family(bundle);
        // the second anime page's capes: CosmeticFeatureRenderer draws them with the cape's swing (Anime2Fx.cape)
        if (Anime2Fx.is(fa)) return;
        if (!"shinigami".equals(fa) && !"kurumi".equals(fa) && !"bakano".equals(fa)) return;
        Inst in = inst(bundle, "cape");
        if (in == null) return;
        in.rot(0, .1f, 0, 0);
        in.solve(ID).emit(out, base, -1);
    }

    /** Which aura a player wears (the bundle of an Apex aura the mod draws itself), null for none. */
    public static void aura(Rig r, String bundle) {
        r.aura = ownAura(bundle) ? bundle : null;
    }

    /** True for the Apex auras ApexFx draws (they replace the item's AuraFx look). */
    public static boolean ownAura(String bundle) {
        String f = family(bundle);
        return "shinigami".equals(f) || ("kurumi".equals(f) || "bakano".equals(f) || holiday(f) || Anime2Fx.is(f)) && has(bundle, "aura");
    }

    /** The aura sparks' colour of a style (the page's STY.spark), or its first particle colour. */
    static int sparkCol(String bundle) {
        try {
            var o = com.google.gson.JsonParser.parseString(ApexData.get(data(bundle)).style).getAsJsonObject();
            if (o.has("spark") && !o.get("spark").isJsonNull()) {
                var s = o.get("spark");
                if (s.isJsonPrimitive() && s.getAsJsonPrimitive().isNumber()) return s.getAsInt() | 0xFF000000;
                // a THREE.Color (linear, may be above 1): through the tone mapping
                if (s.isJsonArray()) return aces(s.getAsJsonArray().get(0).getAsFloat(), s.getAsJsonArray().get(1).getAsFloat(), s.getAsJsonArray().get(2).getAsFloat());
                String h = s.getAsString().replace("#", "");
                return Integer.parseInt(h.substring(0, 6), 16) | 0xFF000000;
            }
        } catch (Exception ignored) {
        }
        return pcol(bundle)[0];
    }

    /** The page's aura sparks circling up and the bundle's particle shapes spiralling around you (every FX aura has them). */
    static void auraBits(ApexOut out, Matrix4f m, float cx, float cy, float cz, float t, String bundle, int dot) {
        float bs = m.getScale(new Vector3f()).x;
        Vector3f R0 = new Vector3f(CR).mul(bs), U0 = new Vector3f(CU).mul(bs);
        int sc0 = sparkCol(bundle);
        if (dot >= 0) for (int i = 0; i < 70; i++) {
            float f = i / 70f, a = t * (1.2f + f) + f * 40, hh = frac(t * .35f + f * 7.3f), rr = 7 + 3 * sin(f * 20 + t);
            Vector3f c = m.transformPosition(new Vector3f(cx + cos(a) * rr, cy + hh * 34, cz + sin(a) * rr));
            card(out, ApexData.ADD, dot, c, new Vector3f(R0).mul(.8f), new Vector3f(U0).mul(.8f), 0, 0, 1, 1, sc0, false);
        }
        String fa = family(bundle);
        int idx = -1;
        for (int b = 0; b < BUNDLES.length; b++) if (BUNDLES[b].equals(fa)) idx = b;
        ApexData.Model shape = idx < 0 ? null : particleShape(idx);
        if (shape == null) return;
        int[] cols = pcol(bundle);
        Matrix4f pm = new Matrix4f();
        Quaternionf pq = new Quaternionf();
        for (int i = 0; i < 110; i++) {
            float life = 2.5f + 1.5f * h01(i, 11), off = h01(i, 12) * 40, age0 = t + off;
            int cyc = (int) Math.floor(age0 / life);
            float age = age0 - cyc * life;
            float oa = h01(i, cyc) * TAU, or = 6 + 3 * h01(i, cyc + 7), oh = 3 * h01(i, cyc + 13), ow = 1.4f + h01(i, cyc + 17), orise = 5 + 3 * h01(i, cyc + 19);
            float size = .8f + .5f * h01(i, cyc + 23), sc = size * Math.min(1, age / .25f) * Math.min(1, (life - age) / .7f);
            if (sc <= .01f) continue;
            float aa = oa + ow * age, rr = or + .6f * age;
            pm.set(m).translate(cx + cos(aa) * rr, cy + oh + orise * age, cz + sin(aa) * rr).rotate(pq.rotationXYZ(h01(i, cyc + 29) * 6.3f + age * 2, h01(i, cyc + 31) * 6.3f + age * 1.5f, 0)).scale(sc);
            int col = cols[(int) (h01(i, cyc + 37) * cols.length) % cols.length];
            for (ApexData.Mesh me : shape.meshes) out.mesh(me, pm, me.opacity, col);
        }
    }

    /** Kurumi's shadow clock aura (kurumiAuraUpd): shadow, floor clock, ring, roman numerals, smoke puffs. */
    static void kurumiAura(ApexOut out, Rig r, Matrix4f base, float t) {
        Inst in = inst(r.aura, "aura");
        if (in == null) return;
        int clock = in.tag("clock"), ring = in.tag("ring");
        in.rot(in.tag("clock.min"), 0, 0, -t * .9f);
        in.rot(in.tag("clock.hr"), 0, 0, -t * .08f);
        in.rot(clock, -PI / 2, 0, t * .08f);
        if (ring >= 0) {
            in.pos[ring * 3 + 1] = 1.5f + sin(t * 1.4f) * 1.2f;
            in.op[ring] = .55f + .3f * sin(t * 3);
        }
        for (int i = 0; ; i++) {
            int n = in.tag("num." + i);
            if (n < 0) break;
            float a = in.ud(n, "a", 0) - t * .5f;
            in.at(n, cos(a) * 11, in.ud(n, "h", 6) + sin(t * 1.6f + i) * 1.2f, sin(a) * 11);
            in.rot(n, 0, -a + PI / 2, 0);
        }
        for (int i = 0; ; i++) {
            int s = in.tag("smoke." + i);
            if (s < 0) break;
            float q = frac(t * in.ud(s, "sp", .2f) + in.ud(s, "o", 0)), a = in.ud(s, "a", 0) + q * 1.5f, rr = in.ud(s, "r", 10);
            in.at(s, cos(a) * rr, q * 22, sin(a) * rr);
            float sc = 1 + q * 3.5f;
            in.size(s, sc, sc, sc);
            in.op[s] = .45f * sin(q * PI);
        }
        in.solve(new Matrix4f().translate(r.fx, r.fy, r.fz)).emit(out, base, -1);
        auraBits(out, base, r.fx, r.fy, r.fz, t, r.aura, texId("dot"));
    }

    /** Bakano's sound aura (bakanoAuraUpd): equalizer ring, glowing disc, sound waves, circling notes. */
    static void bakanoAura(ApexOut out, Rig r, Matrix4f base, float t) {
        Inst in = inst(r.aura, "aura");
        if (in == null) return;
        float b = beat(t);
        for (int i = 0; ; i++) {
            int bar = in.tag("bar." + i);
            if (bar < 0) break;
            in.scl[bar * 3 + 1] = Math.max(.2f, 1 + .8f * (2.2f + 2.2f * sin(t * 6.1f + i * 1.9f) + 1.6f * sin(t * 9.7f - i * .7f) + 4 * b * (.5f + .5f * sin(i * 2.3f))));
        }
        int disc = in.tag("disc");
        in.rot(disc, -PI / 2, 0, t * .25f);
        if (disc >= 0) in.op[disc] = .38f + .15f * b;
        for (int i = 0; ; i++) {
            int w = in.tag("wave." + i);
            if (w < 0) break;
            float q = frac(t * .45f + in.ud(w, "o", 0)), s = 1 + q * 2.4f;
            in.size(w, s, s, s);
            in.pos[w * 3 + 1] = 1 + q * 3;
            in.op[w] = .75f * (1 - q);
        }
        for (int i = 0; ; i++) {
            int n = in.tag("note." + i);
            if (n < 0) break;
            float a = in.ud(n, "a", 0) + t * .7f;
            in.at(n, cos(a) * 9, in.ud(n, "h", 10) + sin(t * 2 + i) * 1.5f, sin(a) * 9);
            in.rot(n, 0, -a, sin(t * 3 + i) * .25f);
        }
        in.solve(new Matrix4f().translate(r.fx, r.fy, r.fz)).emit(out, base, -1);
        auraBits(out, base, r.fx, r.fy, r.fz, t, r.aura, texId("dot"));
    }

    // ------------------------------------------------------------------ the holiday auras (the holiday page's *AuraUpd)
    /** The page's burst(): {@code n} bits flying out of a point, every one with the same colour and size. */
    static void pburst(Rig r, float x, float y, float z, int n, float spd, float spread, float life, float grav, int col, float size) {
        Random q = r.rnd;
        for (int k = 0; k < n; k++) {
            Vector3f d = new Vector3f(q.nextFloat() - .5f, q.nextFloat() * .8f + .1f, q.nextFloat() - .5f).normalize().mul(spd * (.4f + q.nextFloat() * .6f));
            r.parts.spawn(x + (q.nextFloat() - .5f) * spread, y + (q.nextFloat() - .5f) * spread, z + (q.nextFloat() - .5f) * spread, d.x, d.y, d.z, life, size, grav, 3, col, r.ground());
        }
    }

    private static final int[] NYCOL = {0xB455FF, 0xFFD34D, 0xFF5AE0, 0x7AD8FF, 0xFFFFFF};

    /** nyFireworkBurst(): a burst in one of the New Year colours and a smaller white one inside it. */
    static void nyBurst(Rig r, float x, float y, float z, int n, float spd) {
        int c = NYCOL[r.rnd.nextInt(NYCOL.length)];
        pburst(r, x, y, z, n, spd, 2, 2.2f, 3, hdr(c, 2.4f), 1.1f);
        pburst(r, x, y, z, n / 3, spd * .55f, 1, 1.8f, 2, hdr(0xFFFFFF, 2.4f), .8f);
    }

    /** Snowstorm (xmasAuraUpd): turning ice crystals on the ground, a fir garland with blinking lights above you, snow. */
    static void xmasAura(ApexOut out, Rig r, Matrix4f base, float t, float dt) {
        Inst in = inst(r.aura, "aura");
        if (in == null) return;
        int fl = in.tag("flake"), gar = in.tag("gar");
        in.rot(fl, -PI / 2, 0, t * .25f);
        in.rot(in.tag("flake2"), -PI / 2, 0, -t * .5f);
        if (fl >= 0) in.op[fl] = .6f + .2f * sin(t * 2);
        in.rot(gar, 0, t * .3f, 0);
        if (gar >= 0) in.pos[gar * 3 + 1] = 37 + sin(t * 1.2f) * .8f;
        for (int i = 0; ; i++) {
            int g = in.tag("gl." + i);
            if (g < 0) break;
            in.vis[g] = ((int) Math.floor(t * 2.5f) + i) % 3 != 0;
        }
        in.solve(new Matrix4f().translate(r.fx, r.fy, r.fz)).emit(out, base, -1);
        auraBits(out, base, r.fx, r.fy, r.fz, t, r.aura, texId("dot"));
        r.parts.use(r.aura);
        if (r.rnd.nextFloat() < dt * 24) {
            float a = r.rnd.nextFloat() * TAU, d = r.rnd.nextFloat() * 12;
            r.parts.spawn(r.fx + cos(a) * d, r.fy + 38, r.fz + sin(a) * d, 0, -1, 0, rnd(r.rnd, 4, 6), rnd(r.rnd, .6f, 1), .4f, 2.2f, aces(2, 2, 2.2f), r.ground());
        }
    }

    /** Witch circle (halloAuraUpd): green rune circle, purple swirl and fog, mini pumpkins circling you, sparks rising. */
    static void halloAura(ApexOut out, Rig r, Matrix4f base, float t, float dt) {
        Inst in = inst(r.aura, "aura");
        if (in == null) return;
        int rune = in.tag("rune");
        in.rot(rune, -PI / 2, 0, t * .3f);
        in.rot(in.tag("rune2"), -PI / 2, 0, -t * .6f);
        if (rune >= 0) in.op[rune] = .7f + .2f * sin(t * 3);
        for (int i = 0; ; i++) {
            int p = in.tag("pk." + i);
            if (p < 0) break;
            float a = in.ud(p, "a", 0) + t * .6f;
            in.at(p, cos(a) * 11, 6 + sin(t * 2 + i) * 1.5f, sin(a) * 11);
            in.rot(p, 0, -a - PI / 2 + PI, 0);
        }
        for (int i = 0; ; i++) {
            int f = in.tag("fog." + i);
            if (f < 0) break;
            float a = in.ud(f, "a", 0) + t * .25f;
            in.pos[f * 3] = cos(a) * 7;
            in.pos[f * 3 + 2] = sin(a) * 7;
            in.op[f] = .16f + .08f * sin(t * 1.5f + i);
        }
        in.solve(new Matrix4f().translate(r.fx, r.fy, r.fz)).emit(out, base, -1);
        auraBits(out, base, r.fx, r.fy, r.fz, t, r.aura, texId("dot"));
        r.parts.use(r.aura);
        if (r.rnd.nextFloat() < dt * 10) {
            float a = r.rnd.nextFloat() * TAU, d = rnd(r.rnd, 4, 10);
            int c = new int[]{0x7DFF4A, 0xB04AFF, 0xFF8A1A}[r.rnd.nextInt(3)];
            r.parts.spawn(r.fx + cos(a) * d, r.fy + .6f, r.fz + sin(a) * d, 0, rnd(r.rnd, 3, 6), 0, rnd(r.rnd, 2, 3.5f), rnd(r.rnd, .7f, 1.2f), -.5f, 1.2f, hdr(c, 2), r.ground());
        }
    }

    /** Spring circle (easterAuraUpd): flower circles on the ground, a ring of tulips, butterflies, petals rising. */
    static void easterAura(ApexOut out, Rig r, Matrix4f base, float t, float dt) {
        Inst in = inst(r.aura, "aura");
        if (in == null) return;
        in.rot(in.tag("disc"), -PI / 2, 0, t * .2f);
        in.rot(in.tag("disc2"), -PI / 2, 0, -t * .35f);
        in.rot(in.tag("ring"), 0, t * .15f, 0);
        for (int i = 0; ; i++) {
            int m = in.tag("ring.m." + i);
            if (m < 0) break;
            in.scl[m * 3 + 1] = 1 + .04f * sin(t * 2);
        }
        for (int i = 0; ; i++) {
            int f = in.tag("fly." + i);
            if (f < 0) break;
            float a = in.ud(f, "a", 0) + t * .7f, rr = 8 + 2 * sin(t + i);
            in.at(f, cos(a) * rr, 10 + 5 * sin(t * 1.3f + i * 2), sin(a) * rr);
            in.rot(f, -.5f, -a, 0);
            float w = sin(t * 18 + i) * 1.1f;
            in.rot(in.tag("fly." + i + ".L"), 0, w, 0);
            in.rot(in.tag("fly." + i + ".R"), 0, -w, 0);
        }
        in.solve(new Matrix4f().translate(r.fx, r.fy, r.fz)).emit(out, base, -1);
        auraBits(out, base, r.fx, r.fy, r.fz, t, r.aura, texId("dot"));
        r.parts.use(r.aura);
        if (r.rnd.nextFloat() < dt * 14) {
            int[] cols = pcol(r.aura);
            float a = r.rnd.nextFloat() * TAU, d = rnd(r.rnd, 3, 11);
            r.parts.spawn(r.fx + cos(a) * d, r.fy + rnd(r.rnd, 1, 4), r.fz + sin(a) * d, 0, rnd(r.rnd, 1.5f, 3.5f), 0, rnd(r.rnd, 2.5f, 4), rnd(r.rnd, .8f, 1.3f), -.3f, 2,
                    cols[r.rnd.nextInt(cols.length)], r.ground());
        }
    }

    /** Beer tent (oktoAuraUpd): rhombus circle on the ground, a bunting garland and gingerbread hearts above you, bubbles. */
    static void oktoAura(ApexOut out, Rig r, Matrix4f base, float t, float dt) {
        Inst in = inst(r.aura, "aura");
        if (in == null) return;
        in.rot(in.tag("disc"), -PI / 2, 0, t * .12f);
        in.rot(in.tag("disc2"), -PI / 2, 0, -t * .4f);
        int ring = in.tag("ring");
        float ry = 37 + sin(t * 1.1f) * .6f;
        in.rot(ring, 0, -t * .25f, 0);
        if (ring >= 0) in.pos[ring * 3 + 1] = ry;
        for (int i = 0; ; i++) {
            int h = in.tag("heart." + i);
            if (h < 0) break;
            float a = in.ud(h, "a", 0) - t * .25f;
            in.at(h, cos(a) * 11, ry - 1.5f, sin(a) * 11);
            in.rot(h, 0, -a + PI / 2, sin(t * 2 + i) * .15f);
        }
        in.solve(new Matrix4f().translate(r.fx, r.fy, r.fz)).emit(out, base, -1);
        auraBits(out, base, r.fx, r.fy, r.fz, t, r.aura, texId("dot"));
        r.parts.use(r.aura);
        if (r.rnd.nextFloat() < dt * 22) {
            float a = r.rnd.nextFloat() * TAU, d = rnd(r.rnd, 2, 10);
            r.parts.spawn(r.fx + cos(a) * d, r.fy + .5f, r.fz + sin(a) * d, 0, rnd(r.rnd, 3, 7), 0, rnd(r.rnd, 2, 4), rnd(r.rnd, .4f, .9f), -.6f, .6f,
                    hdr(r.rnd.nextFloat() < .6f ? 0xFFF4D6 : 0xFFBC2A, 1.8f), r.ground());
        }
    }

    /** Midnight (nyAuraUpd): star bursts on the ground, a pulsing gold ring, the digits 2-0-2-7 circling you, confetti, mini fireworks. */
    static void nyAura(ApexOut out, Rig r, Matrix4f base, float t, float dt) {
        Inst in = inst(r.aura, "aura");
        if (in == null) return;
        in.rot(in.tag("disc"), -PI / 2, 0, t * .3f);
        in.rot(in.tag("disc2"), -PI / 2, 0, -t * .6f);
        int ring = in.tag("ring");
        float rs = 1 + .05f * sin(t * 3);
        in.size(ring, rs, rs, rs);
        if (ring >= 0) in.op[ring] = .6f + .3f * sin(t * 3);
        for (int i = 0; ; i++) {
            int g = in.tag("digit." + i);
            if (g < 0) break;
            float a = in.ud(g, "a", 0) + t * .5f;
            in.at(g, cos(a) * 11, 12 + sin(t * 2 + i) * 1.5f, sin(a) * 11);
            in.rot(g, 0, -a + PI / 2 + PI, 0);
        }
        in.solve(new Matrix4f().translate(r.fx, r.fy, r.fz)).emit(out, base, -1);
        auraBits(out, base, r.fx, r.fy, r.fz, t, r.aura, texId("dot"));
        r.parts.use(r.aura);
        if (r.rnd.nextFloat() < dt * 20) {
            float a = r.rnd.nextFloat() * TAU, d = rnd(r.rnd, 0, 12);
            r.parts.spawn(r.fx + cos(a) * d, r.fy + rnd(r.rnd, 28, 36), r.fz + sin(a) * d, rnd(r.rnd, -1, 1), -1, rnd(r.rnd, -1, 1), rnd(r.rnd, 3, 5), rnd(r.rnd, .7f, 1.1f), 1.2f, 3,
                    hdr(NYCOL[r.rnd.nextInt(NYCOL.length)], 2), r.ground());
        }
        if (r.rnd.nextFloat() < dt * .5f) {
            float a = r.rnd.nextFloat() * TAU;
            nyBurst(r, r.fx + cos(a) * 14, r.fy + rnd(r.rnd, 36, 46), r.fz + sin(a) * 14, 40, 12);
        }
    }

    private static final long SEED = 0x5EED5A1L;

    private static float h01(int a, int b) {
        long x = (a * 0x9E3779B97F4A7C15L) ^ (b * 0xC2B2AE3D27D4EB4FL) ^ SEED;
        x ^= x >>> 31;
        x *= 0xBF58476D1CE4E5B9L;
        x ^= x >>> 29;
        return (x >>> 40) / (float) (1L << 24);
    }

    /** The black smoke aura around the feet (rig frame, page pixels, through {@code base} = pixels to blocks). */
    static void smokeAura(ApexOut out, Rig r, Matrix4f base, float t) {
        int smoke = texId("shin_smoke"), shadow = texId("shadow"), dot = texId("dot");
        if (smoke < 0) return;
        Shin st = r.shin == null ? r.shin = new Shin() : r.shin;
        float cx = r.fx, cy = r.fy, cz = r.fz;
        Matrix4f m = base;
        float bs = m.getScale(new Vector3f()).x;
        Vector3f R0 = new Vector3f(CR).mul(bs), U0 = new Vector3f(CU).mul(bs);
        // the dark shadow on the ground
        {
            float s = 20 * (1 + .06f * sin(t * 1.3f));
            Vector3f c = m.transformPosition(new Vector3f(cx, cy + .21f, cz));
            card(out, ApexData.CLEAR, shadow, c, new Vector3f(s * bs, 0, 0), new Vector3f(0, 0, s * bs), 0, 0, 1, 1, 0xE6000000, true);
        }
        // the dark red glow inside the smoke
        for (int k = 0; k < 10; k++) {
            float o = h01(k, 1), a = k / 10f * TAU + t * .3f, q = frac(t * .08f + o);
            float sc = (10 + q * 6) / 2, op = .3f * sin(q * PI) * (.8f + .2f * sin(t * 2 + o * 9));
            Vector3f c = m.transformPosition(new Vector3f(cx + cos(a) * 7, cy + 2 + q * 14, cz + sin(a) * 7));
            card(out, ApexData.ADD, smoke, c, new Vector3f(R0).mul(sc), new Vector3f(U0).mul(sc), 0, 0, 1, 1, argb(.62f * op, .05f * op, .07f * op), false);
        }
        // fog crawling over the ground
        for (int k = 0; k < 16; k++) {
            float a0 = k / 16f * TAU, rr = 8 + 6 * h01(k, 2), sp = .4f + .3f * h01(k, 3), hh = .6f + 2 * h01(k, 4), o = h01(k, 5);
            float a = a0 + t * sp, sc = 7 + 2 * sin(t * .9f + o * 5), op = .55f + .15f * sin(t * 1.3f + o * 4);
            Vector3f c = m.transformPosition(new Vector3f(cx + cos(a) * rr, cy + hh + sin(t * 1.1f + o * 7) * .6f, cz + sin(a) * rr));
            card(out, ApexData.CLEAR, smoke, c, new Vector3f(R0).mul(sc * .7f), new Vector3f(U0).mul(sc * .35f), 0, 0, 1, 1, ((int) (op * 255) << 24) | 0x2A2228, false);
        }
        // smoke rising in a spiral, growing as it goes up
        for (int k = 0; k < 44; k++) {
            float a0 = h01(k, 6) * TAU, o = h01(k, 7), sp = .07f + .06f * h01(k, 8), rad = 6 + 5 * h01(k, 9), sw = .5f + .6f * h01(k, 10);
            float q = frac(t * sp + o), a = a0 + t * sw + q * 2.2f, rr = rad * (1 - q * .35f) + sin(t * 1.7f + o * 9) * .8f;
            float sc = (3.5f + q * 10) / 2, op = .85f * sin(q * PI), rot = a0 + t * .25f;
            Vector3f c = m.transformPosition(new Vector3f(cx + cos(a) * rr, cy + q * 36 - 1, cz + sin(a) * rr));
            float cs = cos(rot), sn = sin(rot);
            Vector3f rr2 = new Vector3f(R0).mul(cs).add(new Vector3f(U0).mul(sn)).mul(sc), uu2 = new Vector3f(U0).mul(cs).sub(new Vector3f(R0).mul(sn)).mul(sc);
            card(out, ApexData.CLEAR, smoke, c, rr2, uu2, 0, 0, 1, 1, ((int) (op * 255) << 24) | 0x2A2228, false);
        }
        // red sparks circling up (the page's aura sparks)
        for (int i = 0; i < 70; i++) {
            float f = i / 70f, a = t * (1.2f + f) + f * 40, hh = frac(t * .35f + f * 7.3f), rr = 7 + 3 * sin(f * 20 + t);
            Vector3f c = m.transformPosition(new Vector3f(cx + cos(a) * rr, cy + hh * 34, cz + sin(a) * rr));
            card(out, ApexData.ADD, dot, c, new Vector3f(R0).mul(.8f), new Vector3f(U0).mul(.8f), 0, 0, 1, 1, 0xFFE8262A, false);
        }
        // dark bits spiralling up around you
        ApexData.Model shape = particleShape(4);
        int[] cols = pcol("shinigami");
        if (shape != null) {
            Matrix4f pm = new Matrix4f();
            Quaternionf pq = new Quaternionf();
            for (int i = 0; i < 110; i++) {
                float life = 2.5f + 1.5f * h01(i, 11), off = h01(i, 12) * 40, age0 = t + off;
                int cyc = (int) Math.floor(age0 / life);
                float age = age0 - cyc * life;
                float oa = h01(i, cyc) * TAU, or = 6 + 3 * h01(i, cyc + 7), oh = 3 * h01(i, cyc + 13), ow = 1.4f + h01(i, cyc + 17), orise = 5 + 3 * h01(i, cyc + 19);
                float size = .8f + .5f * h01(i, cyc + 23), sc = size * Math.min(1, age / .25f) * Math.min(1, (life - age) / .7f);
                if (sc <= .01f) continue;
                float aa = oa + ow * age, rr = or + .6f * age;
                pm.set(m).translate(cx + cos(aa) * rr, cy + oh + orise * age, cz + sin(aa) * rr).rotate(pq.rotationXYZ(h01(i, cyc + 29) * 6.3f + age * 2, h01(i, cyc + 31) * 6.3f + age * 1.5f, 0)).scale(sc);
                int col = cols[(int) (h01(i, cyc + 37) * cols.length) % cols.length];
                for (ApexData.Mesh me : shape.meshes) out.mesh(me, pm, me.opacity, col);
            }
        }
        // now and then red eyes open in the smoke
        for (int k = 0; k < 3; k++) {
            if (t > st.eyeNext[k] || t < st.eyeT0[k] - 1) {
                st.eyeT0[k] = t;
                st.eyeNext[k] = t + rnd(st.rnd, 3, 7);
                float a = st.rnd.nextFloat() * TAU, rr = rnd(st.rnd, 9, 12);
                st.eyeX[k] = cos(a) * rr;
                st.eyeY[k] = rnd(st.rnd, 8, 22);
                st.eyeZ[k] = sin(a) * rr;
            }
            float kk = t - st.eyeT0[k];
            float op = kk < 0 || kk > 2.6f ? 0 : smooth(0, .5f, kk) * (1 - smooth(2, 2.6f, kk));
            if (kk > 1.1f && kk < 1.25f) op *= .1f;
            if (op <= .01f) continue;
            Vector3f c = m.transformPosition(new Vector3f(cx + st.eyeX[k], cy + st.eyeY[k], cz + st.eyeZ[k]));
            int col = argb(op, .2f * op, .15f * op);
            for (int e = -1; e <= 1; e += 2) {
                Vector3f ce = new Vector3f(c).add(new Vector3f(R0).mul(.9f * e));
                card(out, ApexData.ADD, dot, ce, new Vector3f(R0).mul(.65f), new Vector3f(U0).mul(.375f), 0, 0, 1, 1, col, false);
            }
        }
    }

    private static final Map<Integer, Long> BLOCKING = new HashMap<>();
    private static final java.util.IdentityHashMap<Object, Float> BLOCK_OF = new java.util.IdentityHashMap<>();

    /** While the item state is built: when the holder started blocking (the barrier plays once per block). */
    public static void blockState(Object arg, int entityId, boolean blocking) {
        long now = System.nanoTime();
        float u = -1;
        if (blocking) u = (now - BLOCKING.computeIfAbsent(entityId, k -> now)) / 1e9f;
        else BLOCKING.remove(entityId);
        if (BLOCK_OF.size() > 512) BLOCK_OF.clear();
        BLOCK_OF.put(arg, u);
        if (BLOCKING.size() > 256) BLOCKING.clear();
    }

    /** Seconds into the block for this item state, or -1. */
    public static float blockU(Object arg) {
        Float u = BLOCK_OF.get(arg);
        return u == null ? -1 : u;
    }

    // ------------------------------------------------------------------ particles (the page's spawn / updateParticles)
    public static final class Particles {
        static final int MAX = 1400;
        int n;
        final float[] px = new float[MAX], py = new float[MAX], pz = new float[MAX], vx = new float[MAX], vy = new float[MAX], vz = new float[MAX],
                rx = new float[MAX], ry = new float[MAX], rz = new float[MAX], sx = new float[MAX], sy = new float[MAX], sz = new float[MAX],
                life = new float[MAX], max = new float[MAX], size = new float[MAX], grav = new float[MAX], flut = new float[MAX],
                ph = new float[MAX], drag = new float[MAX], ground = new float[MAX];
        final int[] col = new int[MAX];
        final boolean[] land = new boolean[MAX];
        final byte[] shp = new byte[MAX];
        byte cur;
        final Random r = new Random();

        void spawn(float x, float y, float z, float vx, float vy, float vz, float life, float size, float grav, float flut, float drag, int color, float ground) {
            int i;
            if (n < MAX) i = n++;
            else i = r.nextInt(MAX);
            px[i] = x;
            py[i] = y;
            pz[i] = z;
            this.vx[i] = vx;
            this.vy[i] = vy;
            this.vz[i] = vz;
            rx[i] = r.nextFloat() * 6.3f;
            ry[i] = r.nextFloat() * 6.3f;
            rz[i] = r.nextFloat() * 6.3f;
            sx[i] = (r.nextFloat() - .5f) * 5;
            sy[i] = (r.nextFloat() - .5f) * 5;
            sz[i] = (r.nextFloat() - .5f) * 3;
            this.life[i] = max[i] = life;
            this.size[i] = size;
            this.grav[i] = grav;
            this.flut[i] = flut;
            this.drag[i] = drag;
            ph[i] = r.nextFloat() * 10;
            col[i] = color;
            land[i] = false;
            shp[i] = cur;
            this.ground[i] = ground;
        }

        /** spawn() with the page's defaults (life 4, size 1, grav 5, flut 3, drag .8). */
        void spawn(float x, float y, float z, float vx, float vy, float vz, float life, float size, float grav, float flut, int color, float ground) {
            spawn(x, y, z, vx, vy, vz, life, size, grav, flut, .8f, color, ground);
        }

        /** The page's burst(): n bits flying out of a point. */
        void burst(float x, float y, float z, int count, float spd, float spread, float life, float grav, int[] cols, float ground) {
            for (int k = 0; k < count; k++) {
                Vector3f d = new Vector3f(r.nextFloat() - .5f, r.nextFloat() * .8f + .1f, r.nextFloat() - .5f).normalize().mul(spd * (.4f + r.nextFloat() * .6f));
                spawn(x + (r.nextFloat() - .5f) * spread, y + (r.nextFloat() - .5f) * spread, z + (r.nextFloat() - .5f) * spread, d.x, d.y, d.z,
                        life > 0 ? life : rnd(r, 3, 5), rnd(r, .9f, 1.5f), grav, 3, .8f, cols[r.nextInt(cols.length)], ground);
            }
        }

        void update(float dt, float t) {
            for (int i = 0; i < n; i++) {
                life[i] -= dt;
                if (life[i] <= 0) {
                    remove(i--);
                    continue;
                }
                if (land[i]) continue;
                vy[i] -= grav[i] * dt;
                float dr = Math.max(0, 1 - drag[i] * dt);
                vx[i] *= dr;
                vy[i] *= dr;
                vz[i] *= dr;
                if (vy[i] < -7) vy[i] = -7;
                float f = flut[i];
                px[i] += (vx[i] + sin(t * 2.1f + ph[i]) * f) * dt;
                py[i] += vy[i] * dt;
                pz[i] += (vz[i] + cos(t * 1.7f + ph[i] * 1.3f) * f) * dt;
                rx[i] += sx[i] * dt;
                ry[i] += sy[i] * dt;
                rz[i] += sz[i] * dt;
                float g = ground[i];
                if (!Float.isNaN(g) && py[i] < g + .12f && py[i] > g - 3) {
                    py[i] = g + .12f;
                    land[i] = true;
                    rx[i] = -PI / 2;
                    ry[i] = 0;
                }
                if (py[i] < (Float.isNaN(g) ? py[i] - 1 : g - 120)) life[i] = 0;
            }
        }

        private void remove(int i) {
            int j = --n;
            if (i == j) return;
            px[i] = px[j];
            py[i] = py[j];
            pz[i] = pz[j];
            vx[i] = vx[j];
            vy[i] = vy[j];
            vz[i] = vz[j];
            rx[i] = rx[j];
            ry[i] = ry[j];
            rz[i] = rz[j];
            sx[i] = sx[j];
            sy[i] = sy[j];
            sz[i] = sz[j];
            life[i] = life[j];
            max[i] = max[j];
            size[i] = size[j];
            grav[i] = grav[j];
            flut[i] = flut[j];
            ph[i] = ph[j];
            drag[i] = drag[j];
            ground[i] = ground[j];
            col[i] = col[j];
            land[i] = land[j];
            shp[i] = shp[j];
        }

        /** Which bundle's particle shape (petal, data cube, drop, ember) the next spawns get. */
        Particles use(String bundle) {
            String family = family(bundle);
            for (byte b = 0; b < BUNDLES.length; b++) if (BUNDLES[b].equals(family)) cur = b;
            return this;
        }

        void emit(ApexOut out, Matrix4f base) {
            if (n == 0) return;
            Matrix4f m = new Matrix4f();
            Quaternionf q = new Quaternionf();
            ApexData.Model[] shapes = new ApexData.Model[BUNDLES.length];
            for (int i = 0; i < n; i++) {
                float age = max[i] - life[i], sc = size[i] * Math.min(1, age / .25f) * Math.min(1, life[i] / .7f);
                if (sc <= 0.01f) continue;
                ApexData.Model shape = shapes[shp[i]];
                if (shape == null) shape = shapes[shp[i]] = particleShape(shp[i]);
                if (shape == null) continue;
                m.set(base).translate(px[i], py[i], pz[i]).rotate(q.rotationXYZ(rx[i], ry[i], rz[i])).scale(sc);
                for (ApexData.Mesh me : shape.meshes) out.mesh(me, m, me.opacity, col[i]);
            }
        }

        boolean isEmpty() {
            return n == 0;
        }
    }

    // ------------------------------------------------------------------ per player
    /** A player's Apex state between frames: where they are (rig frame), their pet and their particles. */
    public static final class Rig {
        double ax, ay, az;
        boolean anchored;
        /** Feet in the rig frame (page pixels around the anchor), the page yaw (radians). */
        float fx, fy, fz, yaw;
        boolean onGround = true, flying;
        long seen;
        int light = 0xF000F0;
        /** Bundle of the worn Apex pet, null for none. */
        String pet;
        /** Bundle of an Apex aura ApexFx draws (the Shinigami smoke), null for none. */
        String aura;
        Shin shin;
        final Pet petState = new Pet();
        final Particles parts = new Particles();
        float flapT = -1;
        /** Kurumi's back clock: where its hands are (they run, and race backwards during a wing beat). */
        float clockMin, clockHr;
        String emoteKey;
        float emoteT;
        int emoteIdx;
        final Random rnd = new Random();

        float ground() {
            return onGround ? fy : Float.NaN;
        }

        /** A point of the page's player root (pixels, faces +z) in the rig frame. */
        Vector3f fromRoot(float x, float y, float z) {
            float c = cos(yaw), s = sin(yaw);
            return new Vector3f(fx + x * c + z * s, fy + y, fz - x * s + z * c);
        }

        Vector3f dirFromRoot(float x, float y, float z) {
            float c = cos(yaw), s = sin(yaw);
            return new Vector3f(x * c + z * s, y, -x * s + z * c);
        }
    }

    static final class Pet {
        boolean init;
        String bundle;
        float a, timer = 6, yaw, nextEat;
        String mode = "walk";
        final Vector3f center = new Vector3f(), pos = new Vector3f();
        float y;
    }

    private static final Map<UUID, Rig> RIGS = new HashMap<>();

    public static Rig rig(UUID id) {
        return RIGS.computeIfAbsent(id, k -> new Rig());
    }

    /** Where the player is now (render position, body yaw in degrees); keeps the anchor near them. */
    public static void track(Rig r, double x, double y, double z, float bodyRot, boolean onGround, boolean flying, int light) {
        if (!r.anchored || Math.abs(x - r.ax) > 160 || Math.abs(y - r.ay) > 160 || Math.abs(z - r.az) > 160) {
            r.ax = x;
            r.ay = y;
            r.az = z;
            r.anchored = true;
            r.parts.n = 0;
            r.petState.init = false;
        }
        r.fx = (float) ((x - r.ax) / PXW);
        r.fy = (float) ((y - r.ay) / PXW);
        r.fz = (float) ((z - r.az) / PXW);
        r.yaw = (float) Math.toRadians(-bodyRot);
        r.onGround = onGround;
        r.flying = flying;
        r.light = light;
        r.seen = System.nanoTime();
    }

    /** Advances the wing beat: it starts with a jump or take-off and keeps going while flying. */
    public static float flap(Rig r, float dt, boolean jumped) {
        if (r.flapT >= 0) {
            r.flapT += dt;
            if (r.flapT > 2.1f) r.flapT = r.flying ? 0 : -1;
        } else if (jumped || r.flying) r.flapT = 0;
        return r.flapT;
    }

    // ------------------------------------------------------------------ worn items
    /** Wings on the body bone: {@code base} maps page root space into the body part's frame (FeatherPack.bone(0, 24, 0)). */
    public static void wings(ApexOut out, Rig r, String bundle, Matrix4f base, float t, float dt, boolean moving, boolean spawn) {
        Inst in = wings(bundle, t, moving, r.flapT);
        if (in == null) return;
        if ("kurumi".equals(family(bundle))) {
            // kurumiBackClock's tick: "Zeit zurückdrehen" – the hands race backwards during a wing beat
            float boost = r.flapT >= 0 ? sin(PI * clamp(r.flapT / 2.1f)) : 0, d = Math.min(Math.max(dt, 0), .1f);
            r.clockMin = (r.clockMin + d * (.35f - boost * 9)) % (TAU * 1000);
            r.clockHr = (r.clockHr + d * (.03f - boost * 1.2f)) % (TAU * 1000);
            in.rot(in.tag("clock.min"), 0, 0, -r.clockMin);
            in.rot(in.tag("clock.hr"), 0, 0, -r.clockHr);
            in.rot(in.tag("clock"), 0, 0, sin(t * .6f) * .03f);
            in.solve(ID);
        }
        in.emit(out, base, -1);
        if (!spawn) return;
        if (Anime2Fx.is(family(bundle))) Anime2Fx.wingsFx(r, in, bundle, dt, r.flapT >= 0 ? sin(PI * clamp(r.flapT / 2.1f)) : 0);
        // petals / sparks falling off the branch tips, more during a wing beat; tech: the thrusters fire
        int[] cols = pcol(bundle);
        r.parts.use(bundle);
        if (r.rnd.nextFloat() < dt * 3) {
            Vector3f p = tip(in, r.rnd);
            if (p != null) {
                Vector3f w = r.fromRoot(p.x, p.y, p.z);
                r.parts.spawn(w.x, w.y, w.z, 0, -.5f, 0, rnd(r.rnd, 3, 5), 1, 2, 3, cols[r.rnd.nextInt(cols.length)], r.ground());
            }
        }
        if (r.flapT >= 0 && r.rnd.nextFloat() < dt * 40) {
            Vector3f p = tip(in, r.rnd);
            if (p != null) {
                Vector3f w = r.fromRoot(p.x, p.y, p.z), v = r.dirFromRoot(rnd(r.rnd, -6, 6), rnd(r.rnd, 0, 6), rnd(r.rnd, -8, -2));
                r.parts.spawn(w.x, w.y, w.z, v.x, v.y, v.z, rnd(r.rnd, 3, 5), 1, 3, 3, cols[r.rnd.nextInt(cols.length)], r.ground());
            }
        }
        float boost = r.flapT >= 0 ? sin(PI * clamp(r.flapT / 2.1f)) : 0;
        if ("tech".equals(family(bundle)) && boost > .05f && r.rnd.nextFloat() < dt * 60 * boost) {
            int f = in.tag("wings." + r.rnd.nextInt(2) + ".flames." + r.rnd.nextInt(2));
            if (f >= 0) {
                Vector3f p = in.point(f, 0, 0, 0), w = r.fromRoot(p.x, p.y, p.z), v = r.dirFromRoot(rnd(r.rnd, -2, 2), rnd(r.rnd, -9, -4), rnd(r.rnd, -6, -2));
                r.parts.spawn(w.x, w.y, w.z, v.x, v.y, v.z, rnd(r.rnd, 1.5f, 2.5f), rnd(r.rnd, .6f, 1), 4, .5f, cols[r.rnd.nextInt(cols.length)], r.ground());
            }
        }
    }

    private static Vector3f tip(Inst in, Random rnd) {
        int wi = rnd.nextInt(2), nb = 0;
        while (in.tag("wings." + wi + ".branches." + nb) >= 0) nb++;
        if (nb == 0) return null;
        int t = in.tag("wings." + wi + ".branches." + rnd.nextInt(nb) + ".tip");
        return t < 0 ? null : in.point(t, 0, 0, 0);
    }

    /** The bandana / horns on the head bone: {@code base} maps the page's head frame (neck pivot) into the head part. */
    public static void bandana(ApexOut out, Rig r, String bundle, Matrix4f base, float t, float dt, boolean moving, boolean spawn) {
        Inst in = bandana(bundle, t, moving);
        if (in == null) return;
        in.emit(out, base, -1);
        if ("shinigami".equals(family(bundle))) lifeNumbers(out, r, bundle, base, t);
        if (spawn && r.rnd.nextFloat() < dt * .9f) {
            int[] cols = pcol(bundle);
            Vector3f w = r.fromRoot(rnd(r.rnd, -4, 4), 30, rnd(r.rnd, -4, 4));
            r.parts.use(bundle).spawn(w.x, w.y, w.z, 0, 0, 0, 4, .8f, 2, 2.5f, cols[r.rnd.nextInt(cols.length)], r.ground());
        }
    }

    /** The page's cape drops its particles from the cape's hem. */
    public static void capeParticles(Rig r, String bundle, float dt, boolean moving) {
        if (r.rnd.nextFloat() >= dt * (moving ? 4 : 1.2f)) return;
        int[] cols = pcol(bundle);
        Vector3f w = r.fromRoot(rnd(r.rnd, -4, 4), 8.4f, -4.4f);
        r.parts.use(bundle).spawn(w.x, w.y, w.z, 0, 0, 0, 4, .9f, 2, 2.5f, cols[r.rnd.nextInt(cols.length)], r.ground());
    }

    // ------------------------------------------------------------------ pets (world, in the rig frame)
    public static void pet(Rig r, String bundle) {
        r.pet = bundle;
        if (bundle != null && !bundle.equals(r.petState.bundle)) {
            r.petState.bundle = bundle;
            r.petState.init = false;
            r.petState.mode = "walk";
            r.petState.timer = 6;
        }
    }

    private static Inst updatePet(Rig r, float dt, float t) {
        Pet pe = r.petState;
        Inst in = inst(r.pet, r.pet.endsWith("#shiro") ? "pet_shiro" : "pet");
        if (in == null) return null;
        // the Blossom Fairy (Twilight Blades): flies along at your shoulder, loopings now and then
        if ("blade".equals(family(r.pet))) return Anime2Fx.fairy(r, in, dt, t);
        float sx = r.fx, sz = r.fz;
        if (pe.init && (Math.abs(pe.center.x - sx) > 600 || Math.abs(pe.center.z - sz) > 600 || Math.abs(pe.y - r.fy) > 600)) pe.init = false;
        pe.y = r.fy;
        int[] cols = pcol(r.pet);
        r.parts.use(r.pet);
        float hop = 0, px, pz, py;
        Matrix4f root = new Matrix4f();
        switch (family(r.pet)) {
            case "tech" -> {
                // Mini-Bot: walks around you in a circle, stops now and then to look at you and wave
                if (!pe.init) {
                    pe.center.set(sx, 0, sz);
                    pe.init = true;
                }
                pe.center.lerp(new Vector3f(sx, 0, sz), 1 - (float) Math.exp(-dt * 2.5f));
                pe.timer -= dt;
                float R0 = 13;
                boolean walk = false;
                if ("walk".equals(pe.mode)) {
                    pe.a += dt * .6f;
                    walk = true;
                    if (pe.timer < 0) {
                        pe.mode = "look";
                        pe.timer = 2.2f;
                    }
                } else if (pe.timer < 0) {
                    pe.mode = "walk";
                    pe.timer = rnd(r.rnd, 5, 9);
                }
                float k = 2.2f - pe.timer;
                if ("look".equals(pe.mode)) hop = k < .4f ? sin(k * PI / .4f) * 1.2f : 0;
                px = pe.center.x + cos(pe.a) * R0;
                pz = pe.center.z + sin(pe.a) * R0;
                float ty = walk ? (float) Math.atan2(-Math.sin(pe.a), Math.cos(pe.a)) : (float) Math.atan2(pe.center.x - px, pe.center.z - pz);
                pe.yaw += wrap(ty - pe.yaw) * (1 - (float) Math.exp(-dt * 8));
                py = r.fy + hop;
                in.at(0, px, py, pz);
                in.rot(0, 0, pe.yaw, 0);
                float ph = t * 9, sw = walk ? sin(ph) * .6f : 0;
                in.rot(in.tag("legs.0"), sw, 0, 0);
                in.rot(in.tag("legs.1"), -sw, 0, 0);
                int body = in.tag("body");
                if (body >= 0) in.pos[body * 3 + 1] = walk ? Math.abs(cos(ph)) * .35f : 0;
                int a0 = in.tag("arms.0"), a1 = in.tag("arms.1"), head = in.tag("head");
                if ("look".equals(pe.mode)) {
                    in.rot(a0, 0, 0, 0);
                    in.rot(a1, 0, 0, 2.3f + .35f * sin(t * 12));
                    in.rot(head, -.3f, 0, sin(t * 3) * .15f);
                } else {
                    in.rot(a0, -sw * .7f, 0, 0);
                    in.rot(a1, sw * .7f, 0, 0);
                    in.rot(head, 0, sin(t * 1.3f) * .3f, 0);
                }
                int eyes = in.tag("eyes"), tip = in.tag("tip");
                in.size(eyes, 1, frac(t * .7f) < .06f ? .15f : 1, 1);
                if (tip >= 0) in.vis[tip] = frac(t * 2) < .6f;
                in.solve(root);
                if (walk && r.rnd.nextFloat() < dt * 3) {
                    Vector3f b = in.point(0, 0, 5, -2.4f);
                    r.parts.spawn(b.x, b.y, b.z, 0, rnd(r.rnd, .5f, 2), 0, rnd(r.rnd, 1, 2), rnd(r.rnd, .35f, .55f), -.5f, .8f, cols[r.rnd.nextInt(cols.length)], Float.NaN);
                }
            }
            case "acid" -> {
                // Acid Barrel: waddles after you, 13 px behind and 7 px to the side; its eyes look around and blink
                Vector3f back = r.dirFromRoot(0, 0, -1), side = r.dirFromRoot(1, 0, 0);
                Vector3f target = new Vector3f(sx, 0, sz).add(back.mul(13)).add(side.mul(7));
                if (!pe.init) {
                    pe.pos.set(target);
                    pe.init = true;
                    pe.yaw = r.yaw;
                }
                Vector3f to = new Vector3f(target).sub(pe.pos);
                to.y = 0;
                float dist = to.length();
                float spd = dist > 1.5f ? Math.min(26, dist * 2.4f) : 0;
                if (spd > 0) pe.pos.add(new Vector3f(to).normalize().mul(Math.min(dist, spd * dt)));
                boolean moving = spd > 2;
                float look = moving ? (float) Math.atan2(to.x, to.z) : (float) Math.atan2(sx - pe.pos.x, sz - pe.pos.z);
                pe.yaw += wrap(look - pe.yaw) * (1 - (float) Math.exp(-dt * 7));
                float ph = t * (moving ? 11 : 3);
                in.at(0, pe.pos.x, r.fy, pe.pos.z);
                in.rot(0, 0, pe.yaw, 0);
                int body = in.tag("body");
                in.rot(body, 0, 0, moving ? sin(ph) * .14f : sin(t * 2) * .03f);
                if (body >= 0) in.pos[body * 3 + 1] = moving ? Math.abs(sin(ph)) * .7f : 0;
                in.rot(in.tag("feet.0"), moving ? sin(ph) * .7f : 0, 0, 0);
                in.rot(in.tag("feet.1"), moving ? -sin(ph) * .7f : 0, 0, 0);
                int surf = in.tag("barrel.surf");
                if (surf < 0) surf = in.tag("surf");
                float surfY = in.ud(0, "surfY", 8.4f);
                if (surf >= 0) in.pos[surf * 3 + 1] = surfY + sin(t * 4) * .12f + (moving ? sin(ph * 2) * .12f : 0);
                int eyes = in.tag("barrel.eyes");
                if (eyes < 0) eyes = in.tag("eyes");
                in.size(eyes, 1, frac(t * .6f) < .05f ? .15f : 1, 1);
                in.rot(eyes, 0, sin(t * .9f) * .4f, 0);
                if (eyes >= 0) in.pos[eyes * 3 + 1] = .4f + sin(t * 2.3f) * .15f;
                in.solve(root);
                if (r.rnd.nextFloat() < dt * (moving ? 6 : 2.5f)) {
                    Vector3f b = in.point(0, rnd(r.rnd, -2, 2), 12, rnd(r.rnd, -2, 2));
                    r.parts.spawn(b.x, b.y, b.z, 0, rnd(r.rnd, 1, 3), 0, rnd(r.rnd, 1, 2), rnd(r.rnd, .35f, .6f), -.5f, .6f, cols[r.rnd.nextInt(cols.length)], Float.NaN);
                }
            }
            case "demon" -> {
                // Demon Spirit: floats around you at head height, its tail trailing behind
                if (!pe.init) {
                    pe.center.set(sx, 0, sz);
                    pe.init = true;
                }
                pe.center.lerp(new Vector3f(sx, 0, sz), 1 - (float) Math.exp(-dt * 3));
                float speed = .9f, rad = 13 + 2 * sin(t * .7f), h = 23 + 2.2f * sin(t * 1.6f);
                pe.a += dt * speed;
                float x = pe.center.x + cos(pe.a) * rad, z = pe.center.z + sin(pe.a) * rad;
                in.at(0, x, r.fy + h, z);
                float tang = (float) Math.atan2(-Math.sin(pe.a), Math.cos(pe.a)), toP = (float) Math.atan2(pe.center.x - x, pe.center.z - z);
                in.rot(0, 0, tang + wrap(toP - tang) * .45f, 0);
                in.rot(in.tag("body"), .15f, 0, sin(t * 2.1f) * .12f);
                for (int i = 0; ; i++) {
                    int s = in.tag("tail." + i);
                    if (s < 0) break;
                    in.rot(s, .25f + sin(t * 3.2f - i * .7f) * .25f, 0, sin(t * 2.4f - i * .8f) * .2f);
                }
                for (int i = 0; i < 2; i++) in.rot(in.tag("arms." + i), 0, 0, (i == 1 ? 1 : -1) * (.35f + .3f * sin(t * 3 + i)));
                float es = frac(t * .45f) < .04f ? .3f : 1 + .1f * sin(t * 6);
                in.size(in.tag("eyes"), es, es, es);
                in.solve(root);
                if (r.rnd.nextFloat() < dt * 12) {
                    Vector3f b = in.point(0, rnd(r.rnd, -1.2f, 1.2f), -9, rnd(r.rnd, -1, 1));
                    r.parts.spawn(b.x, b.y, b.z, 0, rnd(r.rnd, .5f, 2), 0, rnd(r.rnd, .8f, 1.6f), rnd(r.rnd, .4f, .8f), -1, 1, cols[r.rnd.nextInt(cols.length)], Float.NaN);
                }
            }
            case "shinigami" -> {
                // Kuro / Shiro: float around you, hunched, the cloak strips swaying; Kuro eats an apple every 8–14 s
                boolean shiro = r.pet.endsWith("#shiro");
                if (!pe.init) {
                    pe.center.set(sx, 0, sz);
                    pe.init = true;
                    pe.nextEat = t + rnd(r.rnd, 4, 8);
                    pe.mode = "walk";
                }
                if (pe.nextEat > t + 60) pe.nextEat = t + rnd(r.rnd, 4, 8);
                pe.center.lerp(new Vector3f(sx, 0, sz), 1 - (float) Math.exp(-dt * 2.5f));
                float speed = shiro ? .32f : .45f, rad = shiro ? 15 : 14, h = (shiro ? 9 : 8) + 1.2f * sin(t * 1.4f), spin = 0, face = .45f, k = -1, D = shiro ? 2.2f : 3.2f;
                if (!"trick".equals(pe.mode) && !shiro && t > pe.nextEat) {
                    pe.mode = "trick";
                    pe.timer = D;
                }
                if ("trick".equals(pe.mode)) {
                    pe.timer -= dt;
                    k = D - pe.timer;
                    if (shiro) {
                        spin = smooth(0, D, k) * TAU;
                        h += sin(clamp(k / D) * PI) * 4;
                    } else {
                        speed = .06f;
                        face = .95f;
                    }
                    if (pe.timer < 0) {
                        pe.mode = "walk";
                        k = -1;
                        pe.nextEat = t + rnd(r.rnd, 8, 14);
                    }
                }
                pe.a += dt * speed;
                float x = pe.center.x + cos(pe.a) * rad, z = pe.center.z + sin(pe.a) * rad;
                in.at(0, x, r.fy + h, z);
                float tang = (float) Math.atan2(-Math.sin(pe.a), Math.cos(pe.a)), toP = (float) Math.atan2(pe.center.x - x, pe.center.z - z);
                float df = wrap(toP - tang), dy = wrap(tang + df * face - pe.yaw);
                pe.yaw += dy * (1 - (float) Math.exp(-dt * 5));
                in.rot(0, 0, pe.yaw + spin, 0);
                int body = in.tag("body"), head = in.tag("head"), a0 = in.tag("arms.0");
                float bz = sin(t * .9f) * .05f;
                in.rot(in.tag("legs.0"), .2f + .12f * sin(t * 1.6f), 0, -.05f);
                in.rot(in.tag("legs.1"), .2f + .12f * sin(t * 1.6f + 1.3f), 0, .05f);
                in.rot(a0, .12f * sin(t * 1.3f) - .05f, 0, -(shiro ? .12f : .08f));
                in.rot(in.tag("arms.1"), .12f * sin(t * 1.3f + .9f) - .05f, 0, shiro ? .12f : .08f);
                float hx = shiro ? .05f : .1f;
                in.size(in.tag("eyes"), 1, frac(t * .37f) < .03f ? .15f : 1, 1);
                float pulse = 0, as = .001f;
                int nb = 0;
                if (!shiro) {
                    if (k >= 0) {
                        // the apple: up to the mouth, three bites (crumbs), arm down, a happy wobble
                        float lift = smooth(0, .5f, k) * (1 - smooth(2.6f, 3.1f, k));
                        in.rot(a0, -2.2f * lift, 0, .5f * lift);
                        for (float b : new float[]{.95f, 1.6f, 2.25f}) {
                            pulse += (float) Math.exp(-Math.pow((k - b) / .09f, 2));
                            if (k >= b) nb++;
                        }
                        as = Math.max(.001f, smooth(.1f, .4f, k) * new float[]{1, .72f, .45f, 0}[nb]);
                        if (k > 2.6f) bz = sin(k * 18) * .08f * (1 - smooth(2.9f, 3.2f, k));
                    }
                    int ap = in.tag("apple"), bite = in.tag("apple.bite"), mouth = in.tag("mouth");
                    if (ap >= 0) {
                        in.vis[ap] = as > .002f;
                        in.size(ap, as, as, as);
                    }
                    if (bite >= 0) in.vis[bite] = nb > 0;
                    in.size(mouth, 1, 1 + 1.4f * pulse, 1);
                } else if (k >= 0) {
                    float w = sin(clamp(k / D) * PI);
                    in.rot(a0, -1.7f * w, 0, .2f * w);
                }
                in.rot(body, (shiro ? .06f : .3f) + .04f * sin(t * 1.4f), 0, bz);
                in.rot(head, hx + .35f * pulse, pulse > 0 || k >= 0 && !shiro ? 0 : sin(t * .7f) * .35f, 0);
                in.solve(root);
                if (!shiro && k >= 0) {
                    for (float b : new float[]{.95f, 1.6f, 2.25f}) {
                        if (k >= b && k - dt < b) {
                            int ap = in.tag("apple");
                            Vector3f w = ap >= 0 ? in.point(ap, 0, 0, 0) : in.point(0, 0, 10, 2);
                            int col = b > 2 ? 0xFFF1E2BD : 0xFFC8101E;
                            for (int q = 0; q < 10; q++) {
                                Vector3f d = new Vector3f(r.rnd.nextFloat() - .5f, r.rnd.nextFloat() * .8f + .1f, r.rnd.nextFloat() - .5f).normalize().mul(4 * (.4f + r.rnd.nextFloat() * .6f));
                                r.parts.spawn(w.x + (r.rnd.nextFloat() - .5f) * 1.2f, w.y + (r.rnd.nextFloat() - .5f) * 1.2f, w.z + (r.rnd.nextFloat() - .5f) * 1.2f,
                                        d.x, d.y, d.z, .9f, .5f, 9, 3, col, r.ground());
                            }
                        }
                    }
                }
                if (r.rnd.nextFloat() < dt * (shiro ? .8f : 1.5f)) {
                    Vector3f b = in.point(0, rnd(r.rnd, -2, 2), 14, rnd(r.rnd, -1, 1));
                    r.parts.spawn(b.x, b.y, b.z, 0, rnd(r.rnd, -.5f, .5f), 0, rnd(r.rnd, 2, 3), rnd(r.rnd, .5f, .8f), 1.2f, 2, shiro ? 0xFFBDB8AD : 0xFF0D0D10, Float.NaN);
                }
            }
            case "kurumi", "bakano" -> {
                // Uhr-Katze (kurumiPetUpd) / Matcha-Dose (bakanoPetUpd): follow you, the page's trick (P) every 8–14 s
                boolean cat = "kurumi".equals(family(r.pet));
                Vector3f back = r.dirFromRoot(0, 0, -1), side = r.dirFromRoot(1, 0, 0);
                Vector3f target = new Vector3f(sx, 0, sz).add(back.mul(cat ? 11 : 12)).add(side.mul(cat ? 9 : -8));
                if (!pe.init) {
                    pe.pos.set(target);
                    pe.init = true;
                    pe.yaw = r.yaw;
                    pe.mode = "walk";
                    pe.nextEat = t + rnd(r.rnd, 5, 9);
                }
                if (pe.nextEat > t + 60) pe.nextEat = t + rnd(r.rnd, 5, 9);
                if (!"trick".equals(pe.mode) && t > pe.nextEat) {
                    pe.mode = "trick";
                    pe.timer = 2.0f;
                }
                boolean trick = "trick".equals(pe.mode);
                Vector3f to = new Vector3f(target).sub(pe.pos);
                to.y = 0;
                float dist = to.length();
                float spd = dist > 1.5f ? Math.min(cat ? 28 : 26, dist * (cat ? 2.6f : 2.4f)) : 0;
                if (!trick && spd > 0) pe.pos.add(new Vector3f(to).normalize().mul(Math.min(dist, spd * dt)));
                boolean moving = !trick && spd > 2;
                float look = moving ? (float) Math.atan2(to.x, to.z) : (float) Math.atan2(sx - pe.pos.x, sz - pe.pos.z);
                pe.yaw += wrap(look - pe.yaw) * (1 - (float) Math.exp(-dt * 7));
                float spin = 0, k = -1;
                if (trick) {
                    pe.timer -= dt;
                    k = 2.0f - pe.timer;
                    if (pe.timer < 0) {
                        pe.mode = "walk";
                        pe.nextEat = t + rnd(r.rnd, 8, 14);
                    }
                }
                int body = in.tag("body");
                if (cat) {
                    float ck = 0, sit = 0;
                    if (k >= 0) {
                        sit = smooth(0, .25f, k) * (1 - smooth(1.0f, 1.15f, k));
                        ck = easeOutBack(smooth(.1f, .5f, k)) * (1 - smooth(1.6f, 1.9f, k));
                        if (k > 1.1f && k < 1.75f) {
                            hop = sin((k - 1.1f) / .65f * PI) * 5;
                            spin = smooth(1.1f, 1.75f, k) * TAU;
                        }
                    }
                    int clock = in.tag("clock");
                    if (clock >= 0) {
                        in.vis[clock] = ck > .01f;
                        float cs = Math.max(.001f, ck);
                        in.size(clock, cs, cs, cs);
                    }
                    in.rot(in.tag("clock.min"), 0, 0, -t * 6);
                    in.rot(in.tag("clock.hr"), 0, 0, -t * .8f);
                    float ph = t * (moving ? 12 : 3);
                    in.at(0, pe.pos.x, r.fy + hop, pe.pos.z);
                    in.rot(0, 0, pe.yaw + spin, 0);
                    in.rot(body, -.45f * sit, 0, 0);
                    in.at(body, 0, moving ? Math.abs(sin(ph)) * .4f : 0, -1.2f * sit);
                    for (int i = 0; i < 4; i++) {
                        float diag = i == 0 || i == 3 ? 1 : -1;
                        in.rot(in.tag("legs." + i), moving ? diag * sin(ph) * .7f : (i > 1 ? -.9f * sit : 0), 0, 0);
                    }
                    in.rot(in.tag("head"), sit * .45f + (moving ? 0 : .08f * sin(t * .9f)), moving ? 0 : .35f * sin(t * .6f), moving ? 0 : .1f * sin(t * 1.3f));
                    for (int i = 0; ; i++) {
                        int s = in.tag("tail." + i);
                        if (s < 0) break;
                        in.rot(s, i == 0 ? -.7f : -.12f, 0, sin(t * (moving ? 6 : 2.4f) - i * .6f) * .22f);
                    }
                    in.size(in.tag("eyes"), 1, frac(t * .4f) < .04f ? .15f : 1, 1);
                    in.rot(in.tag("eh"), 0, 0, -t * 2);
                    in.solve(root);
                } else {
                    float shake = 0, armUp = 0, tab = 0;
                    boolean fountain = false;
                    if (k >= 0) {
                        shake = k < .9f ? sin(k * 45) * .22f * smooth(0, .2f, k) : 0;
                        armUp = smooth(.85f, 1.0f, k) * (1 - smooth(1.7f, 2.0f, k));
                        tab = -1.3f * smooth(.85f, .95f, k) * (1 - smooth(1.7f, 2.0f, k));
                        if (k > .9f && k < 1.7f) {
                            hop = sin((k - .9f) / .8f * PI) * 6;
                            spin = smooth(.9f, 1.7f, k) * TAU;
                            fountain = true;
                        }
                    }
                    in.rot(in.tag("tab"), tab, 0, 0);
                    float ph = t * (moving ? 11 : 3);
                    in.at(0, pe.pos.x, r.fy + hop, pe.pos.z);
                    in.rot(0, 0, pe.yaw + spin, 0);
                    in.rot(body, 0, 0, (moving ? sin(ph) * .12f : sin(t * 2) * .03f) + shake);
                    if (body >= 0) in.pos[body * 3 + 1] = moving ? Math.abs(sin(ph)) * .6f : 0;
                    in.rot(in.tag("feet.0"), moving ? sin(ph) * .7f : 0, 0, 0);
                    in.rot(in.tag("feet.1"), moving ? -sin(ph) * .7f : 0, 0, 0);
                    for (int i = 0; i < 2; i++) {
                        float s = i == 1 ? 1 : -1;
                        in.rot(in.tag("arms." + i), moving ? s * sin(ph) * .6f : 0, 0, s * (.18f + .1f * sin(t * 3 + i) + 2.4f * armUp));
                    }
                    in.size(in.tag("eyes"), 1, frac(t * .55f) < .05f ? .15f : 1, 1);
                    in.rot(in.tag("hp"), 0, 0, sin(t * TAU * .935f) * .05f);
                    float b = beat(t);
                    for (int i = 0; i < 2; i++) in.size(in.tag("hp.led." + i), 1, 1 + .4f * b, 1 + .4f * b);
                    in.solve(root);
                    if (fountain) {
                        if (r.rnd.nextFloat() < dt * 90) {
                            Vector3f c = in.point(0, 0, 11.4f, 0);
                            r.parts.spawn(c.x, c.y, c.z, rnd(r.rnd, -3, 3), rnd(r.rnd, 10, 18), rnd(r.rnd, -3, 3), rnd(r.rnd, .9f, 1.5f), rnd(r.rnd, .5f, .9f), 16, .4f,
                                    r.rnd.nextBoolean() ? 0xFFF4FFE6 : 0xFFFFFFFF, Float.NaN);
                        }
                    }
                    if (r.rnd.nextFloat() < dt * (moving ? 3 : 1.5f)) {
                        Vector3f c = in.point(0, rnd(r.rnd, -1, 1), 11.6f, rnd(r.rnd, -1, 1));
                        r.parts.spawn(c.x, c.y, c.z, 0, rnd(r.rnd, 1, 2.5f), 0, rnd(r.rnd, 1, 2), rnd(r.rnd, .5f, .8f), -.6f, .8f, cols[r.rnd.nextInt(cols.length)], Float.NaN);
                    }
                }
            }
            case "xmas", "halloween", "easter", "oktoberfest", "newyear" -> {
                // the holiday pets (petFloat / petWalk + *PetUpd), the page's trick (P) every 8–14 s
                String f = family(r.pet);
                boolean fly = f.equals("xmas") || f.equals("halloween");
                float D = switch (f) {
                    case "xmas" -> 2.2f;
                    case "oktoberfest" -> 2.6f;
                    case "newyear" -> 2.4f;
                    default -> 2.0f;
                };
                if (!pe.init) {
                    pe.center.set(sx, 0, sz);
                    pe.init = true;
                    pe.mode = "walk";
                    pe.nextEat = t + rnd(r.rnd, 5, 9);
                }
                if (pe.nextEat > t + 60) pe.nextEat = t + rnd(r.rnd, 5, 9);
                if (!"trick".equals(pe.mode) && t > pe.nextEat) {
                    pe.mode = "trick";
                    pe.timer = D;
                }
                pe.center.lerp(new Vector3f(sx, 0, sz), 1 - (float) Math.exp(-dt * (fly ? 3 : 2.5f)));
                boolean trick = "trick".equals(pe.mode);
                float k = 0;
                if (trick) {
                    pe.timer -= dt;
                    k = clamp(1 - pe.timer / D);
                    if (pe.timer < 0) {
                        pe.mode = "walk";
                        pe.nextEat = t + rnd(r.rnd, 8, 14);
                    }
                }
                if (fly) {
                    float rad = 13, h = f.equals("xmas") ? 22 : 19;
                    pe.a += dt * (trick ? 1.5f : .7f);
                    float x = pe.center.x + cos(pe.a) * rad, z = pe.center.z + sin(pe.a) * rad;
                    in.at(0, x, r.fy + h + 1.4f * sin(t * 1.9f) + (trick ? sin(k * PI) * 7 : 0), z);
                    in.rot(0, 0, (float) Math.atan2(-Math.sin(pe.a), Math.cos(pe.a)), 0);
                } else {
                    float rad = f.equals("easter") ? 13 : 12, speed = switch (f) {
                        case "easter" -> .55f;
                        case "oktoberfest" -> .6f;
                        default -> .5f;
                    };
                    pe.a += dt * (trick ? 0 : speed);
                    float x = pe.center.x + cos(pe.a) * rad, z = pe.center.z + sin(pe.a) * rad;
                    float ty = trick ? (float) Math.atan2(pe.center.x - x, pe.center.z - z) : (float) Math.atan2(-Math.sin(pe.a), Math.cos(pe.a));
                    pe.yaw += wrap(ty - pe.yaw) * (1 - (float) Math.exp(-dt * 8));
                    in.at(0, x, r.fy, z);
                    in.rot(0, 0, pe.yaw, 0);
                }
                int body = in.tag("body");
                switch (f) {
                    case "xmas" -> {
                        float gal = sin(t * (trick ? 16 : 9));
                        for (int i = 0; i < 4; i++) in.rot(in.tag("legs." + i), (i < 2 ? 1 : -1) * gal * .7f, 0, 0);
                        in.rot(in.tag("head"), sin(t * 9) * .08f, 0, 0);
                        in.rot(body, trick ? -k * TAU : .08f * sin(t * 2), 0, sin(t * 1.4f) * .08f);
                        float ns = 1 + .25f * Math.max(0, sin(t * 4));
                        in.size(in.tag("nose"), ns, ns, ns);
                        in.solve(root);
                        if (r.rnd.nextFloat() < dt * (trick ? 60 : 10)) {
                            Vector3f b = in.point(0, rnd(r.rnd, -1, 1), -1, -3.4f);
                            r.parts.spawn(b.x, b.y, b.z, 0, rnd(r.rnd, -1, 1), 0, rnd(r.rnd, .8f, 1.6f), rnd(r.rnd, .4f, .8f), .5f, 1, hdr(trick ? 0xE8C04A : 0xFFFFFF, 2), r.ground());
                        }
                    }
                    case "halloween" -> {
                        for (int i = 0; i < 4; i++) in.rot(in.tag("tails." + i), sin(t * 5 + i) * .35f, 0, 0);
                        in.rot(in.tag("arm"), 0, 0, sin(t * 2) * .15f);
                        in.rot(body, sin(t * 1.7f) * .1f, trick ? k * TAU * 2 : 0, sin(t * 1.3f) * .12f);
                        float bs = trick ? 1 + .3f * sin(k * PI) : 1;
                        in.size(body, bs, bs, bs);
                        in.solve(root);
                        if (trick && r.rnd.nextFloat() < dt * 40) {
                            Vector3f b = in.point(0, 0, 1, 0);
                            int c = new int[]{0xFF5A8A, 0x7DFF4A, 0xFFD040}[r.rnd.nextInt(3)];
                            r.parts.spawn(b.x, b.y, b.z, rnd(r.rnd, -5, 5), rnd(r.rnd, 2, 7), rnd(r.rnd, -5, 5), 1.4f, .6f, 6, .5f, hdr(c, 2), r.ground());
                        }
                        if (r.rnd.nextFloat() < dt * 5) {
                            Vector3f b = in.point(0, rnd(r.rnd, -2, 2), -3, 0);
                            r.parts.spawn(b.x, b.y, b.z, 0, -.5f, 0, 1.2f, .5f, -.4f, 1, hdr(0xD8D0FF, 1.4f), r.ground());
                        }
                    }
                    case "easter" -> {
                        float hp = trick ? Math.abs(sin(k * PI * 3)) * 7 : Math.abs(sin(t * 5.5f)) * 2.4f;
                        if (body >= 0) in.pos[body * 3 + 1] = hp;
                        in.rot(body, trick ? 0 : -cos(t * 5.5f) * .15f, trick ? k * TAU * 2 : 0, 0);
                        for (int i = 0; i < 2; i++) in.rot(in.tag("ears." + i), -.2f + sin(t * 5.5f + i) * .2f, 0, i == 0 ? .15f : -.15f);
                        in.rot(in.tag("head"), 0, 0, sin(t * 1.5f) * .08f);
                        in.solve(root);
                        if (trick && r.rnd.nextFloat() < dt * 30) {
                            Vector3f b = in.point(0, 0, 3, 0);
                            r.parts.spawn(b.x, b.y, b.z, rnd(r.rnd, -5, 5), rnd(r.rnd, 3, 7), rnd(r.rnd, -5, 5), 1.6f, .8f, 5, 1.5f, cols[r.rnd.nextInt(cols.length)], r.ground());
                        }
                    }
                    case "oktoberfest" -> {
                        float w = sin(t * 10);
                        float beg = trick ? sin(clamp(k * 1.6f) * PI * .5f) * (1 - smooth(.7f, .85f, k)) : 0;
                        float l0 = trick ? -beg * 1.2f + sin(t * 14) * .3f * beg : w * .6f;
                        for (int i = 0; i < 4; i++) in.rot(in.tag("legs." + i), i < 2 ? l0 : trick ? 0 : (i % 3 == 0 ? w : -w) * .6f, 0, 0);
                        in.rot(in.tag("tail"), 0, sin(t * (trick ? 22 : 12)) * .6f, 0);
                        for (int i = 0; i < 2; i++) in.rot(in.tag("ears." + i), 0, 0, (i == 1 ? -1 : 1) * (.1f + .08f * sin(t * 10)));
                        in.rot(body, -beg * 1.1f, trick && k > .75f ? (k - .75f) / .25f * TAU : 0, 0);
                        if (body >= 0) in.pos[body * 3 + 1] = beg * 3.5f + (trick && k > .75f ? sin((k - .75f) / .25f * PI) * 4 : 0);
                        in.rot(in.tag("head"), beg * .9f - (trick ? 0 : .05f), 0, 0);
                        in.solve(root);
                    }
                    default -> { // newyear: the champagne bottle, its trick pops the cork
                        float w = sin(t * 9);
                        for (int i = 0; i < 2; i++) {
                            in.rot(in.tag("legs." + i), trick ? 0 : (i == 1 ? w : -w) * .6f, 0, 0);
                            in.rot(in.tag("arms." + i), trick ? -2.6f : (i == 1 ? -w : w) * .4f, 0, 0);
                        }
                        in.rot(body, 0, 0, trick ? sin(t * 40) * .12f * (k < .4f ? 1 : 0) : sin(t * 9) * .08f);
                        if (body >= 0) in.pos[body * 3 + 1] = trick ? 0 : Math.abs(w) * .4f;
                        float pop = k > .4f ? clamp((k - .4f) / .5f) : 0;
                        int cork = in.tag("cork");
                        if (cork >= 0) {
                            in.pos[cork * 3 + 1] = trick ? 9.6f + pop * 18 : 9.6f;
                            in.rot(cork, pop * 8, 0, 0);
                            in.vis[cork] = !trick || pop < 1;
                        }
                        in.solve(root);
                        if (trick && k > .4f && k < .9f && r.rnd.nextFloat() < dt * 70) {
                            Vector3f b = in.point(0, 0, 10, 0);
                            r.parts.spawn(b.x, b.y, b.z, rnd(r.rnd, -3, 3), rnd(r.rnd, 8, 14), rnd(r.rnd, -3, 3), 1.4f, rnd(r.rnd, .5f, .9f), 14, .5f,
                                    hdr(r.rnd.nextFloat() < .5f ? 0xFFF6D0 : 0xFFD34D, 2), r.ground());
                        }
                    }
                }
            }
            default -> {
                return null;
            }
        }
        return in;
    }

    // ------------------------------------------------------------------ emotes (recorded from the page at 30 fps)
    public static String emoteBundle(String emoteKey) {
        if (emoteKey == null) return null;
        return switch (emoteKey) {
            case "blossomswing" -> "nature";
            case "armrepair" -> "tech";
            case "aciddrink" -> "acid";
            case "demonform" -> "demon";
            case "shinigaminote" -> "shinigami";
            // Kurumi's emotes belong to one style each (the page's Frostkönigin plays the throne and the blade)
            case "kurumiqueen", "kurumipistol" -> "kurumi";
            case "kurumithrone", "kurumiblade" -> "kurumi.eis";
            case "bakanolove" -> "bakano";
            case "oktoprost" -> "oktoberfest";
            case "nyfirework" -> "newyear";
            default -> Anime2Fx.emoteBundle(emoteKey);
        };
    }

    public static ApexData.Clip emote(String emoteKey) {
        return emote(emoteKey, null);
    }

    /** The emote's recording in a style of its bundle ("nature.eiche"; null or another bundle: the first style). */
    public static ApexData.Clip emote(String emoteKey, String style) {
        String b = emoteBundle(emoteKey);
        if (b != null && style != null && !b.startsWith("kurumi") && b.indexOf('.') < 0 && !style.endsWith(".himmel") && b.equals(family(style))) b = style;
        ApexData.Bundle bu = b == null ? null : ApexData.get(data(b));
        if (bu == null) return null;
        // the page's second emote (G): Kurumi's duel stance
        return "kurumipistol".equals(emoteKey) || "kurumiblade".equals(emoteKey) ? bu.emote2 : bu.emote;
    }

    /** How long the page's emote runs (seconds), or {@code def} if the data is missing. */
    public static float emoteSeconds(String emoteKey, float def) {
        ApexData.Clip c = emote(emoteKey);
        return c == null ? def : c.duration();
    }

    // Throne of the Frost Queen: the throne rises once (0-4.4 s), then she hovers on it for as long as the emote runs –
    // the page's hover (4.4-7.9 s) over and over, one bob of the throne (2pi / 1.8 s) per round so it loops seamlessly
    private static final float THRONE_A = 4.4f, THRONE_LOOP = TAU / 1.8f;

    /** The time in the recording for {@code t} seconds of the emote (the endless throne loops its hover). */
    static float loopT(String emoteKey, float t) {
        if ("kurumithrone".equals(emoteKey) && t > THRONE_A + THRONE_LOOP) return THRONE_A + (t - THRONE_A) % THRONE_LOOP;
        return t;
    }

    private static int frameAt(ApexData.Clip c, float t) {
        return Math.max(0, Math.min(c.n - 1, (int) Math.floor(t * c.fps)));
    }

    /**
     * The six Minecraft parts of the recorded rig at {@code t}: per part x y z (pivot) and xRot yRot zRot – head, body,
     * right arm, left arm, right leg, left leg. Null when the emote has no recording.
     */
    public static float[] emoteBones(String emoteKey, float t) {
        t = loopT(emoteKey, t);
        ApexData.Clip c = emote(emoteKey);
        if (c == null || c.n == 0) return null;
        float f = Math.max(0, Math.min(c.n - 1, t * c.fps));
        int i0 = (int) Math.floor(f), i1 = Math.min(c.n - 1, i0 + 1);
        float a = f - i0;
        float[] out = new float[36];
        for (int k = 0; k < 36; k++) {
            float v0 = c.bones[i0 * 36 + k], v1 = c.bones[i1 * 36 + k];
            if (k % 6 >= 3) {
                float d = wrap(v1 - v0);
                // an euler flip between two frames: take the nearer frame instead of turning through it
                out[k] = Math.abs(d) > 1.5f ? (a < .5f ? v0 : v1) : v0 + d * a;
            } else out[k] = v0 + (v1 - v0) * a;
        }
        return out;
    }

    /**
     * The recorded root of the player at {@code t}, for the frame right after the body is turned (feet at 0, blocks,
     * +y up, front -z): translation (3), rotation (quaternion x y z w) and scale (3), blended in by {@code k}.
     */
    public static float[] emoteRoot(String emoteKey, float t, float k) {
        t = loopT(emoteKey, t);
        ApexData.Clip c = emote(emoteKey);
        if (c == null || c.n == 0) return null;
        float f = Math.max(0, Math.min(c.n - 1, t * c.fps));
        int i0 = (int) Math.floor(f), i1 = Math.min(c.n - 1, i0 + 1);
        float a = f - i0;
        float[] r0 = root(c, i0), r1 = root(c, i1);
        Quaternionf q0 = new Quaternionf(r0[3], r0[4], r0[5], r0[6]), q1 = new Quaternionf(r1[3], r1[4], r1[5], r1[6]);
        Quaternionf q = q0.slerp(q1, a, new Quaternionf());
        q = new Quaternionf().slerp(q, k);
        float[] o = new float[10];
        for (int i = 0; i < 3; i++) o[i] = (r0[i] + (r1[i] - r0[i]) * a) * k;
        o[3] = q.x;
        o[4] = q.y;
        o[5] = q.z;
        o[6] = q.w;
        for (int i = 7; i < 10; i++) o[i] = 1 + (r0[i] + (r1[i] - r0[i]) * a - 1) * k;
        return o;
    }

    /** One recorded root, converted: page → body frame is a half turn about y (x and z flip) and pixels → blocks. */
    private static float[] root(ApexData.Clip c, int i) {
        float[] m = c.root;
        int o = i * 12;
        Vector3f cx = new Vector3f(m[o], m[o + 1], m[o + 2]), cy = new Vector3f(m[o + 3], m[o + 4], m[o + 5]), cz = new Vector3f(m[o + 6], m[o + 7], m[o + 8]);
        float sx = cx.length(), sy = cy.length(), sz = cz.length();
        Matrix3f rot = new Matrix3f(cx.div(sx == 0 ? 1 : sx), cy.div(sy == 0 ? 1 : sy), cz.div(sz == 0 ? 1 : sz));
        Quaternionf q = rot.getNormalizedRotation(new Quaternionf());
        return new float[]{-m[o + 9] * PXW, m[o + 10] * PXW, -m[o + 11] * PXW, -q.x, q.y, -q.z, q.w, sx, sy, sz};
    }

    /** The skin's colour (rgb multiplier) and glow (emissive rgb) at {@code t}: 6 floats, or null. */
    public static float[] emoteSkin(String emoteKey, float t) {
        t = loopT(emoteKey, t);
        ApexData.Clip c = emote(emoteKey);
        if (c == null || c.n == 0) return null;
        int i = frameAt(c, t);
        float[] o = new float[6];
        System.arraycopy(c.skin, i * 6, o, 0, 6);
        return o;
    }

    /** The emote's props (tree and swing, screwdriver, flask and burp cloud, demon parts) in the player's model space. */
    public static void emoteProps(ApexOut out, String emoteKey, float t, String style) {
        t = loopT(emoteKey, t);
        ApexData.Clip c = emote(emoteKey, style);
        if (c == null) return;
        if ("shinigaminote".equals(emoteKey)) {
            // the notebook page fills with writing (2.0 s – 5.7 s): 24 stages of the page's canvas
            int page = texId("shin_page"), k = texId("shin_page_" + Math.min(23, (int) Math.floor(clamp((t - 2.0f) / 3.7f) * 23)));
            out.texMap = i -> i == page && k >= 0 ? k : i;
        }
        props(out, c, t, FeatherPack.bone(0, 24, 0), -1, viewGui ? -2 : texId("oktoprost".equals(emoteKey) ? "okto_prost" : "bk_bubble"));
        out.texMap = null;
    }

    private static void props(ApexOut out, ApexData.Clip c, float t, Matrix4f base, int tint) {
        props(out, c, t, base, tint, -2);
    }

    /** {@code bill}: the texture of props that face the camera like the page's sprites (Bakano's speech bubble), or -2. */
    private static void props(ApexOut out, ApexData.Clip c, float t, Matrix4f base, int tint, int bill) {
        float f = Math.max(0, Math.min(c.n - 1, t * c.fps));
        int i0 = (int) Math.floor(f), i1 = Math.min(c.n - 1, i0 + 1);
        float a = f - i0;
        Matrix4f m = new Matrix4f(), pm = new Matrix4f();
        float[] v = new float[13];
        for (ApexData.Track tr : c.tracks) {
            float[] f0 = tr.frames[i0], f1 = tr.frames[i1];
            if (f0 == null && f1 == null) continue;
            if (f0 == null) {
                if (a < .5f) continue;
                f0 = f1;
            }
            if (f1 == null) {
                if (a >= .5f) continue;
                f1 = f0;
            }
            for (int k = 0; k < 13; k++) v[k] = f0[k] + (f1[k] - f0[k]) * a;
            pm.set(v[0], v[1], v[2], 0, v[3], v[4], v[5], 0, v[6], v[7], v[8], 0, v[9], v[10], v[11], 1);
            m.set(base).mul(pm);
            for (ApexData.Mesh me : tr.meshes) {
                if (bill >= 0 && me.tex == bill) {
                    float bs = base.getScale(new Vector3f()).x;
                    float sx = new Vector3f(v[0], v[1], v[2]).length() * bs / 2, sy = new Vector3f(v[3], v[4], v[5]).length() * bs / 2;
                    card(out, me.kind, me.tex, m.transformPosition(new Vector3f()), new Vector3f(VR).mul(sx), new Vector3f(VU).mul(sy), 0, 0, 1, 1,
                            ((int) (clamp(v[12]) * 255) << 24) | 0xE6E6E6, true);
                    continue;
                }
                out.mesh(me, m, v[12], tint);
            }
        }
    }

    /** Spawns the emote's recorded particles up to {@code t} (they live on in the rig, in the world). */
    public static void emoteParticles(Rig r, String emoteKey, float t, String style) {
        t = loopT(emoteKey, t);
        ApexData.Clip c = emote(emoteKey, style);
        if (c == null) return;
        if (!emoteKey.equals(r.emoteKey) || t < r.emoteT - .05f) {
            r.emoteKey = emoteKey;
            r.emoteIdx = 0;
            while (r.emoteIdx < c.spawns.length && c.spawns[r.emoteIdx][0] < t - .05f) r.emoteIdx++;
        }
        r.emoteT = t;
        r.parts.use(emoteBundle(emoteKey));
        while (r.emoteIdx < c.spawns.length && c.spawns[r.emoteIdx][0] <= t) {
            float[] s = c.spawns[r.emoteIdx++];
            if (s[1] != 0) continue;
            Vector3f p = r.fromRoot(s[2], s[3], s[4]), v = r.dirFromRoot(s[5], s[6], s[7]);
            r.parts.spawn(p.x, p.y, p.z, v.x, v.y, v.z, s[8], s[9], s[10], s[11], s[12], argb(s[13], s[14], s[15]), r.ground());
        }
    }

    public static void emoteEnded(Rig r) {
        r.emoteKey = null;
    }

    static int argb(float r, float g, float b) {
        return 0xFF000000 | (Math.round(clamp(r) * 255) << 16) | (Math.round(clamp(g) * 255) << 8) | Math.round(clamp(b) * 255);
    }

    // ------------------------------------------------------------------ deaths (recorded from the page)
    public static String deathBundle(String deathId) {
        if (deathId == null) return null;
        int us = deathId.lastIndexOf('_');
        if (us > 0) {
            String b = deathBundle(deathId.substring(0, us)), styled = b == null ? null : b + "." + deathId.substring(us + 1);
            return styled != null && ApexData.exists(styled) ? styled : b;
        }
        return switch (deathId) {
            case "lastblossom" -> "nature";
            case "datatower" -> "tech";
            case "intothebarrel" -> "acid";
            case "hellride" -> "demon";
            case "kurumitime" -> "kurumi";
            case "bakanoheat" -> "bakano";
            case "xmasdeath" -> "xmas";
            case "hallodeath" -> "halloween";
            case "easterdeath" -> "easter";
            case "oktodeath" -> "oktoberfest";
            case "nydeath" -> "newyear";
            default -> Anime2Fx.deathBundle(deathId);
        };
    }

    public static final class Death {
        public final String bundle;
        public final double x, y, z;
        final float yaw;
        public final Object skin;
        public UUID owner;
        /** Packed light where it happens (the player's last light). */
        public int light = 0xF000F0;
        float t;
        int idx;
        final Particles parts = new Particles();
        final ApexData.Clip clip;

        Death(String bundle, ApexData.Clip clip, double x, double y, double z, float bodyYaw, Object skin) {
            this.bundle = bundle;
            this.clip = clip;
            this.x = x;
            this.y = y;
            this.z = z;
            this.yaw = (float) Math.toRadians(-bodyYaw);
            this.skin = skin;
            parts.use(bundle);
        }

        public boolean done() {
            return t >= clip.duration() && parts.isEmpty() || t > clip.duration() + 6;
        }
    }

    private static final List<Death> DEATHS = new ArrayList<>();

    /** Starts an Apex death at the spot (feet), the page's player facing like the body; null if it has no recording. */
    public static Death startDeath(String deathId, double x, double y, double z, float bodyYaw, Object skin) {
        String b = deathBundle(deathId);
        ApexData.Bundle bu = b == null ? null : ApexData.get(b);
        if (bu == null || bu.death == null) return null;
        Death d = new Death(b, bu.death, x, y, z, bodyYaw, skin);
        DEATHS.add(d);
        if (DEATHS.size() > 12) DEATHS.remove(0);
        return d;
    }

    public static List<Death> deaths() {
        return DEATHS;
    }

    /**
     * Plays a recording's effects (props and particles, no body) in the world like a death: its page frame at the spot,
     * its +z along {@code yaw} radians (0 = south), already {@code t} seconds in. The Kurumi duel uses it.
     */
    public static Death startClip(String parts, ApexData.Clip clip, double x, double y, double z, float yaw, float t) {
        Death d = new Death(parts, clip, x, y, z, (float) -Math.toDegrees(yaw), null);
        d.t = Math.max(0, t);
        while (d.idx < clip.spawns.length && clip.spawns[d.idx][0] < d.t - .05f) d.idx++;
        DEATHS.add(d);
        return d;
    }

    public static void stopDeath(Death d) {
        DEATHS.remove(d);
    }

    /** A recording's rig at {@code t}: per part x y z (pivot) and xRot yRot zRot – head, body, arms, legs. */
    public static float[] clipBones(ApexData.Clip c, float t) {
        float f = Math.max(0, Math.min(c.n - 1, t * c.fps));
        int i0 = (int) Math.floor(f), i1 = Math.min(c.n - 1, i0 + 1);
        float a = f - i0;
        float[] out = new float[36];
        for (int k = 0; k < 36; k++) {
            float v0 = c.bones[i0 * 36 + k], v1 = c.bones[i1 * 36 + k];
            if (k % 6 >= 3) {
                float d = wrap(v1 - v0);
                out[k] = Math.abs(d) > 1.5f ? (a < .5f ? v0 : v1) : v0 + d * a;
            } else out[k] = v0 + (v1 - v0) * a;
        }
        return out;
    }

    /**
     * A recording's root at {@code t} in its page frame, unconverted: x y z (pixels) and the rotation (quaternion x y z w).
     * Blinks (a jump of more than 3 px between two frames) are not smeared.
     */
    public static float[] clipRoot(ApexData.Clip c, float t) {
        float f = Math.max(0, Math.min(c.n - 1, t * c.fps));
        int i0 = (int) Math.floor(f), i1 = Math.min(c.n - 1, i0 + 1);
        float a = f - i0;
        float[] m = c.root;
        int o0 = i0 * 12, o1 = i1 * 12;
        float dx = m[o1 + 9] - m[o0 + 9], dy = m[o1 + 10] - m[o0 + 10], dz = m[o1 + 11] - m[o0 + 11];
        if (dx * dx + dy * dy + dz * dz > 9) a = a < .5f ? 0 : 1;
        Quaternionf q0 = rootQuat(m, o0), q1 = rootQuat(m, o1);
        Quaternionf q = q0.slerp(q1, a, new Quaternionf());
        return new float[]{m[o0 + 9] + dx * a, m[o0 + 10] + dy * a, m[o0 + 11] + dz * a, q.x, q.y, q.z, q.w};
    }

    private static Quaternionf rootQuat(float[] m, int o) {
        Vector3f cx = new Vector3f(m[o], m[o + 1], m[o + 2]), cy = new Vector3f(m[o + 3], m[o + 4], m[o + 5]), cz = new Vector3f(m[o + 6], m[o + 7], m[o + 8]);
        float sx = cx.length(), sy = cy.length(), sz = cz.length();
        return new Matrix3f(cx.div(sx == 0 ? 1 : sx), cy.div(sy == 0 ? 1 : sy), cz.div(sz == 0 ? 1 : sz)).getNormalizedRotation(new Quaternionf());
    }

    public static boolean hides(UUID player) {
        for (Death d : DEATHS) if (player.equals(d.owner) && d.t < d.clip.duration()) return true;
        return false;
    }

    /** The death's frame (page world, relative to the spot) → world blocks around the spot. */
    public static Matrix4f deathWorld(Death d) {
        return new Matrix4f().rotateY(d.yaw).scale(PXW);
    }

    private static final int[][] SKIN_BOXES = {
            // w h d, u v, overlay u v, inflate
            {8, 8, 8, 0, 0, 32, 0, 2}, {8, 12, 4, 16, 16, 16, 32, 1}, {4, 12, 4, 40, 16, 40, 32, 1},
            {4, 12, 4, 32, 48, 48, 48, 1}, {4, 12, 4, 0, 16, 0, 32, 1}, {4, 12, 4, 16, 48, 0, 48, 1}};

    /** Everything of the death at its current time: the ghost body (skin), the props, the particles. */
    public static void death(ApexOut out, Death d) {
        ApexData.Clip c = d.clip;
        Matrix4f world = deathWorld(d);
        if (d.t < c.duration()) {
            int i = frameAt(c, d.t);
            if (c.vis[i] != 0 && d.skin != null) {
                float[] sk = new float[6];
                System.arraycopy(c.skin, i * 6, sk, 0, 6);
                int tint = argb(sk[0], sk[1], sk[2]);
                boolean glow = sk[3] + sk[4] + sk[5] > .02f;
                int glowTint = argb(sk[3], sk[4], sk[5]);
                Matrix4f m = new Matrix4f();
                for (int b = 0; b < 6; b++) {
                    int o = (i * 6 + b) * 12;
                    float[] v = c.boxes;
                    m.set(world).mul(new Matrix4f(v[o], v[o + 1], v[o + 2], 0, v[o + 3], v[o + 4], v[o + 5], 0, v[o + 6], v[o + 7], v[o + 8], 0, v[o + 9], v[o + 10], v[o + 11], 1));
                    int[] bx = SKIN_BOXES[b];
                    skinBox(out, ApexData.SOLID, m, bx[0], bx[1], bx[2], bx[0], bx[1], bx[2], bx[3], bx[4], tint);
                    float inf = bx[7] * .5f;
                    skinBox(out, ApexData.SOLID, m, bx[0] + inf, bx[1] + inf, bx[2] + inf, bx[0], bx[1], bx[2], bx[5], bx[6], tint);
                    if (glow) skinBox(out, ApexData.ADD, m, bx[0], bx[1], bx[2], bx[0], bx[1], bx[2], bx[3], bx[4], glowTint);
                }
            }
            props(out, c, d.t, world, -1);
        }
        d.parts.emit(out, world);
    }

    private static final String[] BUNDLES = {"nature", "tech", "acid", "demon", "shinigami", "kurumi", "bakano", "xmas", "halloween", "easter", "oktoberfest", "newyear",
            "abyss", "tide", "gale", "blade", "lightning", "sniper", "knight", "frost"};

    private static ApexData.Model particleShape(int bundle) {
        ApexData.Bundle b = ApexData.get(BUNDLES[bundle]);
        return b == null ? null : b.models.get("particle");
    }

    /** A skin box (Minecraft's 64×64 layout) centred on {@code m}: geometry w × h × d, texture from u, v with tw × th × td. */
    private static void skinBox(ApexOut out, int kind, Matrix4f m, float w, float h, float d, int tw, int th, int td, int u, int v, int tint) {
        float x = w / 2, y = h / 2, z = d / 2;
        face(out, kind, m, new float[]{x, y, z, x, y, -z, x, -y, -z, x, -y, z}, u + td + tw, v + td, td, th, 1, 0, 0, tint);
        face(out, kind, m, new float[]{-x, y, -z, -x, y, z, -x, -y, z, -x, -y, -z}, u, v + td, td, th, -1, 0, 0, tint);
        face(out, kind, m, new float[]{-x, y, -z, x, y, -z, x, y, z, -x, y, z}, u + td, v, tw, td, 0, 1, 0, tint);
        face(out, kind, m, new float[]{-x, -y, z, x, -y, z, x, -y, -z, -x, -y, -z}, u + td + tw, v, tw, td, 0, -1, 0, tint);
        face(out, kind, m, new float[]{-x, y, z, x, y, z, x, -y, z, -x, -y, z}, u + td, v + td, tw, th, 0, 0, 1, tint);
        face(out, kind, m, new float[]{x, y, -z, -x, y, -z, -x, -y, -z, x, -y, -z}, u + 2 * td + tw, v + td, tw, th, 0, 0, -1, tint);
    }

    private static void face(ApexOut out, int kind, Matrix4f m, float[] c, float u, float v, float w, float h, float nx, float ny, float nz, int tint) {
        float u0 = u / 64f, v0 = v / 64f, u1 = (u + w) / 64f, v1 = (v + h) / 64f;
        float[] uv = {u0, v0, u1, v0, u1, v1, u0, v1};
        float[] xyz = new float[12];
        Vector3f p = new Vector3f();
        // the faces are listed clockwise seen from outside: emit them the other way round for front-facing quads
        for (int k = 0; k < 4; k++) {
            int s = 3 - k;
            m.transformPosition(p.set(c[s * 3], c[s * 3 + 1], c[s * 3 + 2]));
            xyz[k * 3] = p.x;
            xyz[k * 3 + 1] = p.y;
            xyz[k * 3 + 2] = p.z;
        }
        float[] uvr = {uv[6], uv[7], uv[4], uv[5], uv[2], uv[3], uv[0], uv[1]};
        Vector3f n = m.transformDirection(new Vector3f(nx, ny, nz));
        if (n.lengthSquared() > 0) n.normalize();
        out.quad(kind, ApexOut.SKIN, xyz, uvr, tint, n.x, n.y, n.z);
    }

    // ------------------------------------------------------------------ the world frame: pets, particles, deaths
    /** Runs every frame from the world render: moves pets and particles, plays the deaths. */
    public static void tick(float dt, float t) {
        dt = Math.min(dt, .05f);
        long now = System.nanoTime();
        for (Iterator<Map.Entry<UUID, Rig>> it = RIGS.entrySet().iterator(); it.hasNext(); ) {
            Rig r = it.next().getValue();
            if (now - r.seen > 30_000_000_000L) {
                it.remove();
                continue;
            }
            r.parts.update(dt, t);
        }
        for (int i = DEATHS.size() - 1; i >= 0; i--) {
            Death d = DEATHS.get(i);
            float t0 = d.t;
            d.t += dt;
            ApexData.Clip c = d.clip;
            while (d.idx < c.spawns.length && c.spawns[d.idx][0] <= d.t) {
                float[] s = c.spawns[d.idx++];
                if (s[0] < t0 - .5f || s[1] != 0) continue;
                d.parts.spawn(s[2], s[3], s[4], s[5], s[6], s[7], s[8], s[9], s[10], s[11], s[12], argb(s[13], s[14], s[15]), 0);
            }
            d.parts.update(dt, t);
            if (d.done()) DEATHS.remove(i);
        }
    }

    public static Iterable<Map.Entry<UUID, Rig>> rigs() {
        return RIGS.entrySet();
    }

    /** A player's pet (moved here, once per frame) and particles, in their rig frame scaled to blocks around the anchor. */
    public static void world(ApexOut out, Rig r, float dt, float t) {
        Matrix4f base = new Matrix4f().scale(PXW);
        boolean fresh = System.nanoTime() - r.seen < 1_500_000_000L;
        if (fresh && r.pet != null) {
            Inst in = updatePet(r, Math.min(dt, .05f), t);
            if (in != null) in.emit(out, base, -1);
        }
        if (fresh && r.aura != null) {
            float d = Math.min(Math.max(dt, 0), .05f);
            switch (family(r.aura)) {
                case "kurumi" -> kurumiAura(out, r, base, t);
                case "bakano" -> bakanoAura(out, r, base, t);
                case "xmas" -> xmasAura(out, r, base, t, d);
                case "halloween" -> halloAura(out, r, base, t, d);
                case "easter" -> easterAura(out, r, base, t, d);
                case "oktoberfest" -> oktoAura(out, r, base, t, d);
                case "newyear" -> nyAura(out, r, base, t, d);
                case "abyss", "tide", "gale", "blade", "lightning", "sniper", "knight", "frost" -> Anime2Fx.aura(out, r, base, t, d);
                default -> smokeAura(out, r, base, t);
            }
        }
        r.parts.emit(out, base);
    }
}
