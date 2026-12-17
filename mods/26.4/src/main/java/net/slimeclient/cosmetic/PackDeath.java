package net.slimeclient.cosmetic;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * The four death animations of the cosmetics preview page, 1:1: angel ascension (Fallen Angel), phoenix rebirth,
 * void collapse (Black Hole) and emerald burst (Matrix). They move the player, so each effect draws a "ghost" of the
 * player (the skin on the page's 64×64 box model) where they died while the real body is hidden. Independent of
 * Minecraft's render API (identical in every mod project): everything is built in the page's player space and mapped
 * to world blocks around the death spot, turned with the player's body.
 */
public final class PackDeath {
    private PackDeath() {}

    /** What a quad is drawn with. */
    public enum Layer {
        /** The player's skin (cutout, lit). */
        SKIN,
        /** Additive copy of the skin: the page's emissive glow. */
        SKIN_GLOW,
        /** Fallen feather atlas, cutout. */
        FEATHERS,
        /** Phoenix feather atlas, cutout, glowing. */
        FLAMES,
        /** Phoenix atlas, additive (sparks). */
        FLAMES_ADD,
        /** Fallen atlas, translucent (falling feathers). */
        FEATHERS_SOFT,
        /** Vertex colour only, additive (light column, discs, rings, glows). */
        ADD,
        /** Vertex colour on a white texel, translucent (cubes, black core, shock ring). */
        COLOR,
        /** The emerald item texture, cutout. */
        EMERALD,
        /** The phoenix sprite sheet (3 frames side by side), translucent. */
        PHOENIX
    }

    /** Like CompanionModel.Quad, plus a colour per corner. */
    public static final class Quad {
        public final float[] pos = new float[12];
        public final float[] uv = new float[8];
        public final int[] colors = {-1, -1, -1, -1};
        public int color = 0xFFFFFFFF;
        public boolean bright;
        public float nx, ny = 1, nz;
    }

    public static boolean handles(String kind) {
        return "ascension".equals(kind) || "rebirth".equals(kind) || "void".equals(kind) || "emerald".equals(kind)
                || "frostgrave".equals(kind) || "lastoath".equals(kind) || (kind != null && kind.startsWith("frostgrave_"));
    }

    private static float clamp(float v, float a, float b) {
        return Math.max(a, Math.min(b, v));
    }

    private static float vsm(float x) {
        x = clamp(x, 0, 1);
        return x * x * (3 - 2 * x);
    }

    private static float easeBack(float u) {
        float c1 = 1.7f, c3 = c1 + 1;
        return 1 + c3 * (float) Math.pow(u - 1, 3) + c1 * (float) Math.pow(u - 1, 2);
    }

    private static float sin(double a) {
        return (float) Math.sin(a);
    }

    private static float cos(double a) {
        return (float) Math.cos(a);
    }

    // ------------------------------------------------------------------ particles
    private static final class Burst {
        Vector3f p = new Vector3f(), v = new Vector3f(), spin = new Vector3f(), rot = new Vector3f();
        float age, life, size;
    }

    private static final class Gem {
        Vector3f p = new Vector3f(), v = new Vector3f();
        int state;
        float delay, size, ph, spin, rotY, pick, homeAge;
        boolean live = true, visible, scaled;
        float scale;
    }

    private static final class Shard {
        Vector3f p = new Vector3f(), v = new Vector3f(), spin = new Vector3f(), rot = new Vector3f();
        float size, age, life, grav, drag;
        int color;
        boolean rest;
    }

    private static final class Bit {
        Vector3f start = new Vector3f(), p = new Vector3f(), spin = new Vector3f(), rot = new Vector3f();
        float a0, r0, h, size, life, age;
        int color;
    }

    /** One running effect. Page space: pixels, feet at the origin, +y up, the player faces +z. */
    public static final class Effect {
        public final String kind;
        /** Dragon pack: which version of the frost grave (ice, emerald, void). */
        public final String flavor;
        public final double x, y, z;
        public final float yaw;
        public final Object skin;
        /** The player who died (their body is hidden while the effect runs), or null for a preview. */
        public java.util.UUID owner;
        final Random rnd = new Random();
        float t;
        boolean burst;
        float shed, shockT = -1, vSpawn;
        final List<Burst> bursts = new ArrayList<>();
        final List<Gem> gems = new ArrayList<>();
        final List<Bit> bits = new ArrayList<>();
        /** Knight: the player wears the sword (it flies off the back) and the helm (the ghost keeps it on). */
        public boolean sword, helm;
        final List<Shard> shards = new ArrayList<>();
        float sparkAcc;
        boolean burst2;
        Matrix4f swordStart;
        /** Capri: her hand (world blocks, updated while she is drawn), where the laser comes from. */
        public double[] src;
        /** Capri: the hand in page space, and the flat direction from the victim toward it. */
        final Vector3f sp = new Vector3f(24, 40, 24);
        float dirX = 0.6f, dirZ = 0.6f;

        Effect(String kind, double x, double y, double z, float yaw, Object skin) {
            // the fire version has a death of its own, emerald and void are the frost grave in their colours
            String version = kind.startsWith("frostgrave_") ? kind.substring(11) : "ice";
            this.kind = "fire".equals(version) ? "firegrave" : kind.startsWith("frostgrave_") ? "frostgrave" : kind;
            this.flavor = version;
            this.x = x;
            this.y = y;
            this.z = z;
            this.yaw = yaw;
            this.skin = skin;
        }

        public float duration() {
            return switch (kind) {
                case "ascension" -> 4.8f;
                case "rebirth" -> 5.6f;
                case "void" -> 4.9f;
                case "frostgrave", "firegrave" -> 4.7f;
                case "lastoath" -> 4.5f;
                case "capri" -> C_END;
                default -> 5.7f;
            };
        }

        public boolean done() {
            return t >= duration();
        }
    }

    private static final List<Effect> ACTIVE = new ArrayList<>();

    /** Starts an effect; {@code skin} is whatever the renderer needs to draw the player's skin (its texture id). */
    public static Effect start(String kind, double x, double y, double z, float bodyYaw, Object skin) {
        Effect e = new Effect(kind, x, y, z, bodyYaw, skin);
        ACTIVE.add(e);
        if (ACTIVE.size() > 16) ACTIVE.remove(0);
        return e;
    }

    /** True while an effect stands in for this player's body. */
    public static boolean hides(java.util.UUID player) {
        for (Effect e : ACTIVE) if (player.equals(e.owner)) return true;
        return false;
    }

    public static List<Effect> active() {
        return ACTIVE;
    }

    public static void tick(float dt) {
        for (int i = ACTIVE.size() - 1; i >= 0; i--) {
            Effect e = ACTIVE.get(i);
            update(e, Math.min(dt, 0.05f));
            if (e.done()) ACTIVE.remove(i);
        }
    }

    // ------------------------------------------------------------------ pose
    /** The page's player rig for one frame. */
    static final class Pose {
        float px, py, pz, rx, ry, rz, sx = 1, sy = 1, sz = 1;
        float headX, headY, armRX, armRZ = 0.05f, armLX, armLZ = -0.05f, legRX, legLX;
        /** Cosmetics scale (wings, halo) and the extra wing spread. */
        float cs = 1, flare, beat;
        float er, eg, eb;
        /** How charred the skin is, 0..1. */
        float dark;
        /** Body parts not drawn (broken off): 1 head, 2 torso, 4 right arm, 8 left arm, 16 right leg, 32 left leg. */
        int hide;
        boolean bodyVisible = true;
    }

    private static final float O_RISE = 0.5f, O_BURST = 3.1f, O_LIFT = 30;
    private static final float T_BURST = 0.35f, T_RISE = 3.8f, T_ASH = 4.1f;
    private static final float V_OPEN = 1.0f, V_PULL = 3.7f, V_COLL = 4.5f;
    private static final Vector3f VH = new Vector3f(-17, 17, 0);
    private static final Vector3f VN = new Vector3f(0.3f, 0.85f, 0.4f).normalize();
    private static final Vector3f VU = new Vector3f(VN).cross(0, 1, 0).normalize();
    private static final Vector3f VV = new Vector3f(VN).cross(VU).normalize();
    private static final float E_BURST = 0.95f, E_PICK = 4.0f, E_GRAV = 78;

    static Pose pose(Effect e) {
        Pose p = new Pose();
        float t = e.t;
        p.headY = sin(t * 0.7) * 0.06f;
        switch (e.kind) {
            case "ascension" -> {
                boolean rising = t < O_BURST;
                float u = rising && t >= O_RISE ? clamp((t - O_RISE) / (O_BURST - O_RISE), 0, 1) : 0, ue = u * u * (3 - 2 * u);
                float pre = vsm(t / O_RISE);
                p.flare = rising ? Math.max(pre * 0.6f, ue) : 0;
                p.beat = rising ? 0.30f * vsm((t - 0.3f) / 0.5f) * (0.6f + 0.4f * sin(t * 3)) : 0;
                p.py = rising ? O_LIFT * ue : 0;
                p.rx = rising ? -0.22f * ue : 0;
                p.ry = rising ? ue * 2.4f + sin(t * 2.2) * 0.06f * ue : 0;
                float open = rising ? Math.max(pre * 0.4f, ue) : 0;
                p.armRZ = 0.05f - 1.45f * open;
                p.armLZ = -0.05f + 1.45f * open;
                p.armRX = rising ? -0.25f * ue + sin(t * 9) * 0.04f * ue : 0;
                p.armLX = rising ? -0.25f * ue - sin(t * 9) * 0.04f * ue : 0;
                p.legRX = rising ? 0.18f * ue + sin(t * 5) * 0.05f * ue : 0;
                p.legLX = rising ? -0.12f * ue - sin(t * 5) * 0.05f * ue : 0;
                p.headX = rising ? -0.5f * ue : 0;
                float glow = rising ? ue : 0;
                p.er = 0.5f * glow;
                p.eg = 0.55f * glow;
                p.eb = 0.7f * glow;
                // the body bursts into feathers at the top and stays gone (the player is dead)
                p.bodyVisible = rising;
                p.cs = t < O_BURST ? 1 : Math.max(0, 1 - (t - O_BURST) / 0.15f);
            }
            case "rebirth" -> {
                // falls onto the back and stays down; the phoenix flies off, then the body burns away to embers
                float half = (float) Math.PI / 2, a = -half;
                if (t < 0.7f) {
                    float u = t / 0.7f;
                    a = -half * u * u;
                } else if (t < 1.1f) {
                    a += sin((t - 0.7f) / 0.4f * Math.PI) * 0.12f;
                }
                p.rx = a;
                p.py = 2.2f * sin(Math.min(Math.abs(a), half));
                p.armLX = -0.31f;
                p.cs = t < T_BURST ? 1 : Math.max(0, 1 - (t - T_BURST) / 0.15f);
                p.bodyVisible = t < T_ASH;
                float em = Math.max(Math.max(0, 1 - t / 0.6f) * 0.55f, vsm((t - (T_ASH - 0.8f)) / 0.8f) * 0.9f);
                p.er = em;
                p.eg = em * 0.42f;
                p.eb = em * 0.04f;
            }
            case "void" -> {
                float k = clamp((t - V_OPEN) / (V_PULL - V_OPEN), 0, 1), ek = (float) Math.pow(k, 2.2);
                if (t < V_COLL) {
                    float shake = t < V_OPEN ? 0.22f * sin(t * 70) * vsm(t / V_OPEN) : 0;
                    float ang = k * 7 + k * k * 14;
                    float swirl = 15 * sin(Math.PI * Math.pow(k, 0.8)) * (1 - 0.55f * k);
                    float sw1 = cos(ang) * swirl, sw2 = sin(ang) * swirl;
                    float lift = vsm(Math.min(1, k * 1.6f)) * 5;
                    p.px = VH.x * ek + VU.x * sw1 + VV.x * sw2 + shake;
                    p.py = (VH.y - 12) * ek + lift * (1 - ek) + VU.y * sw1 + VV.y * sw2;
                    p.pz = VH.z * ek + VU.z * sw1 + VV.z * sw2;
                    p.rz = 1.1f * vsm(k * 1.4f) + sin(ang * 0.5) * 0.35f * k;
                    p.rx = sin(ang * 0.8) * 0.9f * k + k * k * 9;
                    p.ry = k * 4 + k * k * 30;
                    float shr = 1 - vsm((k - 0.72f) / 0.28f), stretch = 1 + 0.55f * k * k, squeeze = 1 - 0.28f * (float) Math.pow(k, 1.2);
                    p.sx = squeeze * shr;
                    p.sy = stretch * shr;
                    p.sz = squeeze * shr;
                    p.armRX = -2.7f * vsm(k * 1.5f) + sin(t * 18) * 0.5f * k;
                    p.armLX = -2.3f * vsm(k * 1.5f) + sin(t * 16 + 1) * 0.5f * k;
                    p.armRZ = 0.05f - 1.2f * vsm(k * 1.3f);
                    p.armLZ = -0.05f + 1.2f * vsm(k * 1.3f);
                    p.legRX = sin(t * 14) * 0.9f * k;
                    p.legLX = -sin(t * 14) * 0.9f * k;
                    p.headX = -0.5f * k;
                } else {
                    // swallowed by the hole: nothing comes back out
                    p.bodyVisible = false;
                }
                float em = t < V_COLL ? 0.5f * vsm(k * 1.2f) : 0;
                p.er = em * 0.55f;
                p.eg = em * 0.2f;
                p.eb = em;
                p.armLX += t < V_COLL ? 0 : -0.31f;
            }
            case "frostgrave" -> {
                poseIce(p, t);
                float glow = p.eb / 0.8f;
                if ("emerald".equals(e.flavor)) {
                    p.er = 0.1f * glow;
                    p.eg = 0.8f * glow;
                    p.eb = 0.4f * glow;
                } else if ("void".equals(e.flavor)) {
                    p.er = p.eg = p.eb = 0.45f * glow;
                }
            }
            case "firegrave" -> poseFire(p, t);
            case "lastoath" -> poseKnight(p, t);
            case "capri" -> poseCapri(e, p, t);
            default -> { // emerald
                p.armLX = -0.31f;
                if (t < E_BURST) {
                    float k = t / E_BURST, gk = vsm((k - 0.2f) / 0.8f);
                    p.px = sin(t * 90) * 0.28f * vsm(k * 2);
                    p.pz = cos(t * 77) * 0.2f * vsm(k * 2);
                    p.py = 3 * vsm(k);
                    float sc = 1 + 0.06f * sin(t * 34) * k;
                    p.sx = p.sy = p.sz = sc;
                    p.er = 0.7f * (1 - vsm((k - 0.2f) / 0.6f)) * vsm(k * 4);
                    p.eg = 0.95f * gk;
                    p.eb = 0.4f * gk;
                } else {
                    p.bodyVisible = false;
                }
            }
        }
        return p;
    }

    /** The player group: position, Euler ZXY rotation (the page sets player.rotation.order = 'ZXY'), scale. */
    static Matrix4f playerMatrix(Pose p) {
        return new Matrix4f().translate(p.px, p.py, p.pz).rotateZ(p.rz).rotateX(p.rx).rotateY(p.ry).scale(p.sx, p.sy, p.sz);
    }

    // ------------------------------------------------------------------ simulation
    private static void update(Effect e, float dt) {
        e.t += dt;
        float t = e.t;
        Pose p = pose(e);
        if (e.shockT >= 0) e.shockT += dt;
        switch (e.kind) {
            case "ascension" -> {
                boolean rising = t < O_BURST;
                float u = rising && t >= O_RISE ? clamp((t - O_RISE) / (O_BURST - O_RISE), 0, 1) : 0, ue = u * u * (3 - 2 * u);
                if (rising && u > 0) {
                    e.shed += dt * (12 + 14 * ue);
                    while (e.shed >= 1) {
                        e.shed -= 1;
                        emit(e, wingPoint(e, p, 0.2f + e.rnd.nextFloat() * 0.8f), new Vector3f(0, 16 + p.py, 0), 5);
                    }
                }
                if (!e.burst && t >= O_BURST) {
                    e.burst = true;
                    burst(e, p, new Vector3f(0, 16 + O_LIFT, 0));
                    e.shockT = 0;
                    DeathFx.sounds.play("chime", e.x, e.y + 2, e.z, 1f, 1.2f);
                }
                if (t - dt <= 0) DeathFx.sounds.play("beacon", e.x, e.y, e.z, 1f, 1.4f);
            }
            case "rebirth" -> {
                if (!e.burst && t >= T_BURST) {
                    e.burst = true;
                    burst(e, p, new Vector3f(0, 16, 0));
                    e.shockT = 0;
                    DeathFx.sounds.play("fire", e.x, e.y, e.z, 1f, 0.8f);
                }
                if (e.burst && t - dt < T_BURST + 0.4f && t >= T_BURST + 0.4f) DeathFx.sounds.play("flap", e.x, e.y + 1, e.z, 1f, 1.1f);
                // the body crumbles into embers where it lay
                if (t - dt < T_ASH && t >= T_ASH) {
                    Matrix4f pm = playerMatrix(p);
                    for (int i = 0; i < 60; i++) {
                        Vector3f at = pm.transformPosition(new Vector3f((e.rnd.nextFloat() - 0.5f) * 8, 2 + e.rnd.nextFloat() * 28, (e.rnd.nextFloat() - 0.5f) * 4));
                        emit(e, at, new Vector3f(at.x, 0, at.z), 9);
                    }
                    DeathFx.sounds.play("fire", e.x, e.y, e.z, 0.8f, 1.3f);
                }
            }
            case "void" -> {
                float k = clamp((t - V_OPEN) / (V_PULL - V_OPEN), 0, 1);
                if (t > V_OPEN * 0.8f && t < V_PULL - 0.35f) {
                    e.vSpawn += dt * (30 + 60 * k);
                    while (e.vSpawn >= 1) {
                        e.vSpawn -= 1;
                        if (e.bits.size() < 130) e.bits.add(voidBit(e, p));
                    }
                }
                for (int i = e.bits.size() - 1; i >= 0; i--) {
                    Bit b = e.bits.get(i);
                    b.age += dt;
                    float kk = b.age / b.life;
                    if (kk >= 1) {
                        e.bits.remove(i);
                        continue;
                    }
                    float r = b.r0 * (float) Math.pow(1 - kk, 1.5), a = b.a0 + kk * 5.5f + kk * kk * 9;
                    Vector3f to = new Vector3f(VU).mul(cos(a) * r).add(new Vector3f(VV).mul(sin(a) * r)).add(new Vector3f(VN).mul(b.h * (1 - kk))).add(VH);
                    b.p.set(b.start).lerp(to, vsm(b.age / 0.6f));
                    b.rot.add(b.spin.x * dt, b.spin.y * dt, b.spin.z * dt);
                }
                if (t - dt <= 0) DeathFx.sounds.play("portal", e.x, e.y + 1, e.z, 1f, 0.7f);
                if (t - dt < V_PULL && t >= V_PULL) DeathFx.sounds.play("explode", e.x, e.y + 1, e.z, 0.6f, 1.6f);
            }
            case "frostgrave" -> updateIce(e, dt, t);
            case "firegrave" -> updateFire(e, dt, t);
            case "lastoath" -> updateKnight(e, dt, t, p);
            case "capri" -> updateCapri(e, dt, t, p);
            default -> {
                if (t >= E_BURST) {
                    if (!e.burst) {
                        e.burst = true;
                        for (int i = 0; i < 90; i++) {
                            Gem g = new Gem();
                            g.delay = e.rnd.nextFloat() * 0.75f;
                            g.size = 0.85f + e.rnd.nextFloat() * 0.5f;
                            g.ph = e.rnd.nextFloat() * 6.28f;
                            g.spin = 3 + e.rnd.nextFloat() * 6;
                            float ang = e.rnd.nextFloat() * 6.283f, hs = 3 + (float) Math.pow(e.rnd.nextFloat(), 0.7) * 17;
                            g.v.set(cos(ang) * hs, 26 + e.rnd.nextFloat() * 34, sin(ang) * hs);
                            g.p.set((e.rnd.nextFloat() - 0.5f) * 8, 5 + e.rnd.nextFloat() * 26, (e.rnd.nextFloat() - 0.5f) * 4);
                            g.rotY = e.rnd.nextFloat() * 6.28f;
                            e.gems.add(g);
                        }
                        e.shockT = 0;
                        DeathFx.sounds.play("glass", e.x, e.y + 1, e.z, 1f, 1.3f);
                        DeathFx.sounds.play("orb", e.x, e.y + 1, e.z, 0.8f, 0.7f);
                    }
                    updateGems(e, dt, t);
                }
            }
        }
        // falling feathers / sparks
        float drag = (float) Math.exp(-0.9 * dt), grav = "rebirth".equals(e.kind) ? 16 : 26;
        for (int i = e.bursts.size() - 1; i >= 0; i--) {
            Burst b = e.bursts.get(i);
            b.age += dt;
            if (b.age >= b.life) {
                e.bursts.remove(i);
                continue;
            }
            if (b.p.y > 0.12f) {
                b.v.mul(drag);
                b.v.y -= grav * dt;
                b.p.fma(dt, b.v);
                b.rot.add(b.spin.x * dt, b.spin.y * dt, b.spin.z * dt);
                if (b.p.y <= 0.12f) {
                    b.p.y = 0.12f;
                    b.v.zero();
                    b.rot.set((float) -Math.PI / 2, 0, e.rnd.nextFloat() * 6.28f);
                }
            }
        }
    }

    /** A point on a random primary feather of the posed wings, in page space. */
    private static Vector3f wingPoint(Effect e, Pose p, float s) {
        int set = "rebirth".equals(e.kind) ? FeatherPack.PHOENIX : FeatherPack.FALLEN;
        FeatherPack.wings(set, e.t, 0, 0, p.cs, new Matrix4f()); // poses the wings
        float[] at = FeatherPack.featherPoint(set, e.rnd.nextBoolean() ? 0 : 1, e.rnd.nextInt(22), s, 0);
        return playerMatrix(p).transformPosition(new Vector3f(at[0], at[1], at[2]));
    }

    /** emit(): a feather flying away from {@code center} with the given power. */
    private static void emit(Effect e, Vector3f pos, Vector3f center, float power) {
        if (e.bursts.size() >= 220) return;
        Burst b = new Burst();
        b.p.set(pos);
        Vector3f d = new Vector3f(pos).sub(center);
        if (d.lengthSquared() < 0.01f) d.set(e.rnd.nextFloat() - 0.5f, 0.5f, e.rnd.nextFloat() - 0.5f);
        d.normalize();
        b.v.set(d.x + (e.rnd.nextFloat() - 0.5f) * 0.7f, d.y + 0.35f + (e.rnd.nextFloat() - 0.5f) * 0.7f, d.z + (e.rnd.nextFloat() - 0.5f) * 0.7f)
                .mul(power * (0.5f + e.rnd.nextFloat()));
        b.spin.set((e.rnd.nextFloat() - 0.5f) * 16, (e.rnd.nextFloat() - 0.5f) * 16, (e.rnd.nextFloat() - 0.5f) * 16);
        b.life = 2.6f + e.rnd.nextFloat() * 1.6f;
        b.size = 1.3f + e.rnd.nextFloat() * 1.5f;
        b.rot.set(e.rnd.nextFloat() * 6.28f, e.rnd.nextFloat() * 6.28f, e.rnd.nextFloat() * 6.28f);
        e.bursts.add(b);
    }

    /** doBurst(): feathers burst from the wings, the halo, the cape and the body. */
    private static void burst(Effect e, Pose p, Vector3f center) {
        Matrix4f pm = playerMatrix(p);
        for (int w = 0; w < 2; w++) for (int n = 0; n < 36; n++) emit(e, wingPoint(e, p, 0.1f + e.rnd.nextFloat() * 0.9f), center, 36);
        for (int i = 0; i < 22; i++) {
            float a = e.rnd.nextFloat() * 6.283f;
            emit(e, pm.transformPosition(new Vector3f(cos(a) * 5.6f, 24 + 11.6f, sin(a) * 5.6f)), center, 30);
        }
        for (int i = 0; i < 26; i++) {
            emit(e, pm.transformPosition(new Vector3f((e.rnd.nextFloat() - 0.5f) * 9, 16 + (e.rnd.nextFloat() - 0.5f) * 15, -2.5f)), center, 28);
        }
        for (int i = 0; i < 34; i++) {
            emit(e, pm.transformPosition(new Vector3f((e.rnd.nextFloat() - 0.5f) * 7, 4 + e.rnd.nextFloat() * 24, (e.rnd.nextFloat() - 0.5f) * 3)), center, 34);
        }
    }

    private static Bit voidBit(Effect e, Pose p) {
        Bit b = new Bit();
        b.start.set(p.px + (e.rnd.nextFloat() - 0.5f) * 5, p.py + 3 + e.rnd.nextFloat() * 24 * Math.min(1.2f, p.sy), p.pz + (e.rnd.nextFloat() - 0.5f) * 3);
        b.p.set(b.start);
        b.a0 = e.rnd.nextFloat() * 6.283f;
        b.r0 = 7 + e.rnd.nextFloat() * 7;
        b.h = (e.rnd.nextFloat() - 0.5f) * 4;
        b.size = 0.7f + e.rnd.nextFloat() * 1.3f;
        b.life = 1.3f + e.rnd.nextFloat() * 0.8f;
        b.spin.set((e.rnd.nextFloat() - 0.5f) * 10, (e.rnd.nextFloat() - 0.5f) * 10, (e.rnd.nextFloat() - 0.5f) * 10);
        b.rot.set(e.rnd.nextFloat() * 6.28f, e.rnd.nextFloat() * 6.28f, e.rnd.nextFloat() * 6.28f);
        int[] cols = {0x7a5640, 0x4a3a8f, 0xb48cff, 0x241640, 0x5a3d2c};
        b.color = 0xFF000000 | cols[e.bits.size() % cols.length];
        return b;
    }

    private static void updateGems(Effect e, float dt, float t) {
        float tb = t - E_BURST;
        Vector3f home = new Vector3f(0, 14, 0);
        for (Gem g : e.gems) {
            if (!g.live) continue;
            if (g.state == 0) {
                if (tb < g.delay) continue;
                g.state = 1;
                g.visible = true;
                g.pick = E_PICK + e.rnd.nextFloat() * 0.6f;
            }
            if ((g.state == 1 || g.state == 2) && t >= g.pick) {
                g.state = 3;
                g.homeAge = 0;
            }
            if (g.state == 1) {
                g.v.y -= E_GRAV * dt;
                g.p.fma(dt, g.v);
                g.rotY += g.spin * dt;
                if (g.p.y <= 1.6f && g.v.y < 0) {
                    g.p.y = 1.6f;
                    if (Math.abs(g.v.y) > 7) {
                        g.v.y = -g.v.y * 0.42f;
                        g.v.x *= 0.68f;
                        g.v.z *= 0.68f;
                    } else {
                        g.v.zero();
                        g.state = 2;
                        g.spin = 1.7f;
                    }
                }
                g.scale = g.size * Math.min(1, (tb - g.delay) * 10);
            } else if (g.state == 2) {
                g.p.y = 2.4f + 0.5f * sin(t * 2.6 + g.ph);
                g.rotY += 1.7f * dt;
            } else if (g.state == 3) {
                g.homeAge += dt;
                Vector3f d = new Vector3f(home).sub(g.p);
                float len = d.length(), sp = 40 + 260 * g.homeAge * g.homeAge;
                if (len < 1.6f) {
                    g.live = false;
                    continue;
                }
                g.p.fma(Math.min(len, sp * dt) / len, d);
                g.rotY += 9 * dt;
                g.scale = g.size * Math.min(1, len / 9);
            }
        }
    }

    // ------------------------------------------------------------------ frame
    /**
     * One frame of an effect as quads per layer, in world blocks relative to the effect's spot (+y up). {@code camX/Y/Z}:
     * the camera relative to the spot (blocks), for the parts that always face it. {@code slim}: thin arms.
     */
    public static Map<Layer, List<Quad>> frame(Effect e, float camX, float camY, float camZ) {
        Map<Layer, List<Quad>> out = new EnumMap<>(Layer.class);
        for (Layer l : Layer.values()) out.put(l, new ArrayList<>());
        Pose p = pose(e);
        float t = e.t;
        // page space → world blocks: pixels to blocks, turned with the body (the page's player faces +z)
        Matrix4f world = new Matrix4f().rotateY((float) Math.toRadians(-e.yaw)).scale(1 / 16f);
        Vector3f camPage = new Matrix4f(world).invert().transformPosition(new Vector3f(camX, camY, camZ));
        Matrix4f pm = new Matrix4f(world).mul(playerMatrix(p));
        if (p.bodyVisible && e.skin != null) body(out, pm, p);
        boolean pack = "ascension".equals(e.kind) || "rebirth".equals(e.kind);
        if (pack && p.cs > 0.001f) {
            int set = "rebirth".equals(e.kind) ? FeatherPack.PHOENIX : FeatherPack.FALLEN;
            float oldFlare = FeatherPack.flare, oldBeat = FeatherPack.beat;
            FeatherPack.flare = p.flare;
            FeatherPack.beat = p.beat;
            Layer feathers = set == FeatherPack.PHOENIX ? Layer.FLAMES : Layer.FEATHERS;
            copy(out.get(feathers), FeatherPack.wings(set, t, 0, 0, p.cs, pm));
            FeatherPack.flare = oldFlare;
            FeatherPack.beat = oldBeat;
            Matrix4f head = new Matrix4f(pm).translate(0, 24, 0).rotateXYZ(p.headX, p.headY, 0);
            copy(out.get(feathers), FeatherPack.halo(set, t, p.cs, head));
        }
        // falling feathers / sparks
        Layer bl = "rebirth".equals(e.kind) ? Layer.FLAMES_ADD : Layer.FEATHERS_SOFT;
        for (Burst b : e.bursts) {
            float k = b.age / b.life, sc = b.size * Math.min(1, Math.min(b.age * 8, (1 - k) * 4));
            FeatherPack.Node n = FeatherPack.Node.mesh(2, 1, 2, 0, FeatherPack.PARTICLE);
            n.at(b.p.x, b.p.y, b.p.z).rot(b.rot.x, b.rot.y, b.rot.z);
            n.sx = n.sy = n.sz = sc;
            List<CompanionModel.Quad> qs = new ArrayList<>();
            FeatherPack.emit(n, world, qs, 0xFFFFFFFF, "rebirth".equals(e.kind));
            copy(out.get(bl), qs);
        }
        switch (e.kind) {
            case "ascension" -> ascensionFx(out, e, world, t);
            case "rebirth" -> rebirthFx(out, e, world, camPage, t);
            case "void" -> voidFx(out, e, world, camPage, t);
            case "frostgrave" -> iceFx(out, e, world, t);
            case "firegrave" -> fireFx(out, e, world, t);
            case "lastoath" -> knightFx(out, e, world, pm, p, t);
            case "capri" -> capriFx(out, e, world, camPage, p, t);
            default -> emeraldFx(out, e, world, t);
        }
        return out;
    }

    private static void copy(List<Quad> to, List<CompanionModel.Quad> from) {
        for (CompanionModel.Quad q : from) {
            Quad n = new Quad();
            System.arraycopy(q.pos, 0, n.pos, 0, 12);
            System.arraycopy(q.uv, 0, n.uv, 0, 8);
            n.color = q.color;
            n.bright = q.bright;
            n.nx = q.nx;
            n.ny = q.ny;
            n.nz = q.nz;
            for (int i = 0; i < 4; i++) n.colors[i] = q.color;
            to.add(n);
        }
    }

    // ------------------------------------------------------------------ the ghost body
    /** Six skin boxes (the page's rig) plus their additive glow when the skin emits light. */
    private static void body(Map<Layer, List<Quad>> out, Matrix4f pm, Pose p) {
        List<Quad> skin = out.get(Layer.SKIN);
        if ((p.hide & 1) == 0) box(skin, new Matrix4f(pm).translate(0, 24, 0).rotateXYZ(p.headX, p.headY, 0).translate(0, 4, 0), 8, 8, 8, 0, 0);
        if ((p.hide & 2) == 0) box(skin, new Matrix4f(pm).translate(0, 18, 0), 8, 12, 4, 16, 16);
        if ((p.hide & 4) == 0) box(skin, new Matrix4f(pm).translate(-6, 22, 0).rotateXYZ(p.armRX, 0, p.armRZ).translate(0, -4, 0), 4, 12, 4, 40, 16);
        if ((p.hide & 8) == 0) box(skin, new Matrix4f(pm).translate(6, 22, 0).rotateXYZ(p.armLX, 0, p.armLZ).translate(0, -4, 0), 4, 12, 4, 32, 48);
        if ((p.hide & 16) == 0) box(skin, new Matrix4f(pm).translate(-2, 12, 0).rotateXYZ(p.legRX, 0, 0).translate(0, -6, 0), 4, 12, 4, 0, 16);
        if ((p.hide & 32) == 0) box(skin, new Matrix4f(pm).translate(2, 12, 0).rotateXYZ(p.legLX, 0, 0).translate(0, -6, 0), 4, 12, 4, 16, 48);
        if (p.dark > 0) {
            int shade = argb(1, 1 - p.dark, 1 - p.dark, 1 - p.dark);
            for (Quad q : skin) {
                q.color = shade;
                java.util.Arrays.fill(q.colors, shade);
            }
        }
        if (p.er + p.eg + p.eb > 0.01f) {
            int c = argb(1, p.er, p.eg, p.eb);
            for (Quad q : skin) {
                Quad g = new Quad();
                System.arraycopy(q.pos, 0, g.pos, 0, 12);
                System.arraycopy(q.uv, 0, g.uv, 0, 8);
                for (int i = 0; i < 4; i++) g.colors[i] = c;
                g.color = c;
                g.bright = true;
                out.get(Layer.SKIN_GLOW).add(g);
            }
        }
    }

    /** A skin box in the 64×64 layout (setBoxUV): faces as seen from outside, texture u/v from (u, v). */
    private static void box(List<Quad> out, Matrix4f m, float w, float h, float d, int u, int v) {
        float x = w / 2, y = h / 2, z = d / 2;
        // +x (player's left side), -x (right side), top, bottom, front (+z), back
        face(out, m, new float[]{x, y, z, x, y, -z, x, -y, -z, x, -y, z}, u + d + w, v + d, d, h, 1, 0, 0);
        face(out, m, new float[]{-x, y, -z, -x, y, z, -x, -y, z, -x, -y, -z}, u, v + d, d, h, -1, 0, 0);
        face(out, m, new float[]{-x, y, -z, x, y, -z, x, y, z, -x, y, z}, u + d, v, w, d, 0, 1, 0);
        face(out, m, new float[]{-x, -y, z, x, -y, z, x, -y, -z, -x, -y, -z}, u + d + w, v, w, d, 0, -1, 0);
        face(out, m, new float[]{-x, y, z, x, y, z, x, -y, z, -x, -y, z}, u + d, v + d, w, h, 0, 0, 1);
        face(out, m, new float[]{x, y, -z, -x, y, -z, -x, -y, -z, x, -y, -z}, u + 2 * d + w, v + d, w, h, 0, 0, -1);
    }

    private static void face(List<Quad> out, Matrix4f m, float[] c, float u, float v, float w, float h, float nx, float ny, float nz) {
        Quad q = new Quad();
        float u0 = u / 64f, v0 = v / 64f, u1 = (u + w) / 64f, v1 = (v + h) / 64f;
        float[] uv = {u0, v0, u1, v0, u1, v1, u0, v1};
        Vector3f p = new Vector3f();
        for (int k = 0; k < 4; k++) {
            m.transformPosition(p.set(c[k * 3], c[k * 3 + 1], c[k * 3 + 2]));
            q.pos[k * 3] = p.x;
            q.pos[k * 3 + 1] = p.y;
            q.pos[k * 3 + 2] = p.z;
        }
        System.arraycopy(uv, 0, q.uv, 0, 8);
        Vector3f n = m.transformDirection(new Vector3f(nx, ny, nz));
        if (n.lengthSquared() > 0) n.normalize();
        q.nx = n.x;
        q.ny = n.y;
        q.nz = n.z;
        out.add(q);
    }

    // ------------------------------------------------------------------ effect parts
    private static int argb(float a, float r, float g, float b) {
        return ((int) (clamp(a, 0, 1) * 255) << 24) | ((int) (clamp(r, 0, 1) * 255) << 16) | ((int) (clamp(g, 0, 1) * 255) << 8) | (int) (clamp(b, 0, 1) * 255);
    }

    /** A coloured quad (page space, mapped by {@code m}), one colour per corner. */
    private static void colorQuad(List<Quad> out, Matrix4f m, float[] c, int c0, int c1, int c2, int c3) {
        Quad q = new Quad();
        Vector3f p = new Vector3f();
        for (int k = 0; k < 4; k++) {
            m.transformPosition(p.set(c[k * 3], c[k * 3 + 1], c[k * 3 + 2]));
            q.pos[k * 3] = p.x;
            q.pos[k * 3 + 1] = p.y;
            q.pos[k * 3 + 2] = p.z;
        }
        q.colors[0] = c0;
        q.colors[1] = c1;
        q.colors[2] = c2;
        q.colors[3] = c3;
        q.color = c0;
        q.bright = true;
        out.add(q);
    }

    /** A flat ring (RingGeometry) in the XY plane of {@code m}, with a colour per radius and angle. */
    private interface RingColor {
        int at(float r, float a);
    }

    private static void ring(List<Quad> out, Matrix4f m, float r0, float r1, int seg, int rings, RingColor col) {
        for (int j = 0; j < rings; j++) {
            float ra = r0 + (r1 - r0) * j / rings, rb = r0 + (r1 - r0) * (j + 1) / rings;
            for (int i = 0; i < seg; i++) {
                float a = (float) (i * Math.PI * 2 / seg), b = (float) ((i + 1) * Math.PI * 2 / seg);
                colorQuad(out, m, new float[]{cos(a) * ra, sin(a) * ra, 0, cos(b) * ra, sin(b) * ra, 0, cos(b) * rb, sin(b) * rb, 0, cos(a) * rb, sin(a) * rb, 0},
                        col.at(ra, a), col.at(ra, b), col.at(rb, b), col.at(rb, a));
            }
        }
    }

    /** Matrix of a mesh lying on the floor (rotation.x = -PI/2) at height y, scaled by s. */
    private static Matrix4f floor(Matrix4f world, float x, float y, float z, float s) {
        return new Matrix4f(world).translate(x, y, z).rotateX((float) -Math.PI / 2).scale(s);
    }

    /** Matrix that turns a mesh at {@code at} to face the camera (page space). */
    private static Matrix4f facing(Matrix4f world, Vector3f at, Vector3f cam, float s) {
        Vector3f d = new Vector3f(cam).sub(at);
        float yaw = (float) Math.atan2(d.x, d.z), pitch = (float) -Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z));
        return new Matrix4f(world).translate(at).rotateY(yaw).rotateX(pitch).scale(s);
    }

    private static void shock(Map<Layer, List<Quad>> out, Effect e, Matrix4f world, float dur, float grow, float alpha, int rgb, boolean add) {
        if (e.shockT < 0 || e.shockT >= dur) return;
        float kk = e.shockT / dur, a = alpha * (1 - kk) * (1 - kk);
        int c = ((int) (a * 255) << 24) | rgb;
        ring(out.get(add ? Layer.ADD : Layer.COLOR), floor(world, 0, 0.07f, 0, 1 + kk * grow), 0.85f, 1, 64, 1, (r, ang) -> c);
    }

    private static void ascensionFx(Map<Layer, List<Quad>> out, Effect e, Matrix4f world, float t) {
        boolean rising = t < O_BURST;
        float beamA = rising ? vsm(t / 0.9f) : 1 - vsm((t - O_BURST) / 0.9f);
        if (beamA > 0.01f) {
            float uA = beamA * (1 + (t > O_BURST - 0.15f && t < O_BURST + 0.15f ? 1.2f : 0));
            // light column: open cylinder r 9.5 → 6.5, 110 high; streaks around it, brighter toward the top
            int seg = 40, rows = 10;
            List<Quad> add = out.get(Layer.ADD);
            for (int j = 0; j < rows; j++) {
                float va = j / (float) rows, vb = (j + 1) / (float) rows;
                float ra = 9.5f + (6.5f - 9.5f) * va, rb = 9.5f + (6.5f - 9.5f) * vb;
                for (int i = 0; i < seg; i++) {
                    float ua = i / (float) seg, ub = (i + 1) / (float) seg;
                    float aa = (float) (ua * Math.PI * 2), ab = (float) (ub * Math.PI * 2);
                    colorQuad(add, world, new float[]{sin(aa) * ra, va * 110, cos(aa) * ra, sin(ab) * ra, va * 110, cos(ab) * ra,
                                    sin(ab) * rb, vb * 110, cos(ab) * rb, sin(aa) * rb, vb * 110, cos(aa) * rb},
                            beam(ua, va, t, uA), beam(ub, va, t, uA), beam(ub, vb, t, uA), beam(ua, vb, t, uA));
                }
            }
            float ga = beamA * 0.35f * (0.85f + 0.15f * sin(t * 9));
            int gc = argb(ga, 0xb9 / 255f, 0xc2 / 255f, 1);
            ring(add, floor(world, 0, 0.09f, 0, 0.8f + 0.5f * beamA), 0, 12, 48, 1, (r, a) -> gc);
        }
        shock(out, e, world, 1.0f, 38, 0.55f, 0xdadae0, false);
    }

    private static int beam(float u, float v, float t, float uA) {
        float streak = 0.55f + 0.45f * sin(u * 60 + t * 2) * sin(u * 23 - t * 3.1f);
        float a = (0.10f + 0.55f * (float) Math.pow(v, 1.6)) * (1 - smooth(0.85f, 1, v)) * streak;
        return argb(a * uA, 0.78f, 0.82f, 1);
    }

    private static float smooth(float a, float b, float x) {
        float k = clamp((x - a) / (b - a), 0, 1);
        return k * k * (3 - 2 * k);
    }

    private static void rebirthFx(Map<Layer, List<Quad>> out, Effect e, Matrix4f world, Vector3f cam, float t) {
        shock(out, e, world, 0.9f, 30, 0.6f, 0xffa23a, true);
        if (!e.burst || t >= T_RISE) return;
        float flightT = Math.max(0, t - T_BURST), rise = clamp(flightT / 0.58f, 0, 1), travel = clamp(flightT / 2.55f, 0, 1);
        float fade = 1 - clamp((t - (T_RISE - 0.5f)) / 0.5f, 0, 1);
        float y = 0.25f + 30 * (1 - (float) Math.pow(1 - travel, 1.8));
        int[] frames = {0, 1, 2, 1};
        int frame = frames[(int) (flightT * 6) % 4];
        float s = 1.32f * (0.12f + 0.88f * rise) * fade;
        if (s < 0.001f) return;
        // the sprite: 30 × 30, bottom edge on the bird's position, always facing the camera
        Matrix4f m = facing(world, new Vector3f(0, y, 0), cam, s);
        Quad q = new Quad();
        float[] c = {-15, 30, 0, 15, 30, 0, 15, 0, 0, -15, 0, 0};
        Vector3f p = new Vector3f();
        for (int k = 0; k < 4; k++) {
            m.transformPosition(p.set(c[k * 3], c[k * 3 + 1], c[k * 3 + 2]));
            q.pos[k * 3] = p.x;
            q.pos[k * 3 + 1] = p.y;
            q.pos[k * 3 + 2] = p.z;
        }
        float u0 = frame / 3f, u1 = (frame + 1) / 3f;
        float[] uv = {u0, 0, u1, 0, u1, 1, u0, 1};
        System.arraycopy(uv, 0, q.uv, 0, 8);
        q.bright = true;
        out.get(Layer.PHOENIX).add(q);
    }

    private static void voidFx(Map<Layer, List<Quad>> out, Effect e, Matrix4f world, Vector3f cam, float t) {
        float hs = t < V_OPEN ? easeBack(t / V_OPEN) : 1, flash = 0;
        if (t > V_PULL) {
            float c = vsm((t - V_PULL) / 0.7f);
            hs = 1 - c;
            flash = sin(clamp((t - V_PULL) / 0.7f, 0, 1) * Math.PI);
        }
        hs = Math.max(0.0001f, hs * (1 + flash * 0.35f + 0.18f * clamp((t - V_OPEN) / (V_PULL - V_OPEN), 0, 1)));
        float uA = 1 + flash * 0.6f;
        // accretion disc: RingGeometry 3.9 → 11.5 facing VN, the page's swirl shader evaluated per vertex
        Matrix4f disc = new Matrix4f(world).translate(VH).scale(hs).rotate(new org.joml.Quaternionf().rotationTo(0, 0, 1, VN.x, VN.y, VN.z));
        ring(out.get(Layer.ADD), disc, 3.9f, 11.5f, 72, 10, (r, a) -> {
            float rn = clamp((r - 3.9f) / 7.6f, 0, 1);
            float s1 = sin(a * 4 - t * 3.2f + rn * 13) * 0.5f + 0.5f, s2 = sin(a * 9 + t * 2.1f - rn * 24) * 0.5f + 0.5f;
            float band = smooth(0, 0.07f, rn) * (1 - smooth(0.45f, 1, rn)), k = band * (0.3f + 0.7f * (s1 * 0.6f + s2 * 0.4f));
            float m1 = smooth(0, 0.3f, rn), m2 = smooth(0.3f, 1, rn);
            float cr = (1 + (0.66f - 1) * m1), cg = (0.93f + (0.3f - 0.93f) * m1), cb = 1;
            cr += (0.2f - cr) * m2;
            cg += (0.06f - cg) * m2;
            cb += (0.5f - cb) * m2;
            return argb(k * uA, cr * 1.5f, cg * 1.5f, cb * 1.5f);
        });
        Vector3f at = new Vector3f(VH);
        // soft violet glow (44 × 44, facing the camera)
        Matrix4f face = facing(world, at, cam, hs);
        List<Quad> add = out.get(Layer.ADD);
        ring(add, face, 0, 22, 48, 8, (r, a) -> {
            float g = (float) Math.pow(Math.max(0, 1 - r / 22), 2.2);
            return argb(g * 0.65f, 0.55f, 0.28f, 1);
        });
        // thin bright ring just around the core
        int rc = argb(Math.min(1, 0.7f + flash * 0.5f), 0xe9 / 255f, 0xdc / 255f, 1);
        ring(add, face, 3.35f, 3.95f, 64, 1, (r, a) -> rc);
        // the black core: a camera-facing disc stands in for the sphere
        ring(out.get(Layer.COLOR), new Matrix4f(face).translate(0, 0, 0.05f), 0, 3.3f, 40, 1, (r, a) -> 0xFF000000);
        for (Bit b : e.bits) {
            float k = b.age / b.life, sc = b.size * Math.min(1, b.age * 8) * Math.min(1, (1 - k) * 3.5f);
            Vector3f wp = world.transformPosition(new Vector3f(b.p));
            List<CompanionModel.Quad> cube = new ArrayList<>();
            AuraFx.cube(cube, wp.x, wp.y, wp.z, sc / 16, sc / 16, sc / 16, b.rot.x, b.rot.y, b.rot.z, b.color);
            copy(out.get(Layer.COLOR), cube);
        }
    }

    private static void emeraldFx(Map<Layer, List<Quad>> out, Effect e, Matrix4f world, float t) {
        shock(out, e, world, 1.0f, 38, 0.6f, 0x3dff8a, true);
        if (t >= E_BURST) {
            float tb = t - E_BURST;
            float uA = vsm(tb / 1.0f) * (t < E_PICK ? 1 : Math.max(0, 1 - (t - E_PICK) / 1.4f));
            if (uA > 0.01f) ring(out.get(Layer.ADD), floor(world, 0, 0.08f, 0, 1), 0, 42, 48, 8, (r, a) -> {
                float g = (float) Math.pow(Math.max(0, 1 - r / 42), 1.8);
                return argb(g * 0.5f * uA, 0.25f, 1, 0.55f);
            });
        }
        for (Gem g : e.gems) {
            if (!g.live || !g.visible || g.scale < 0.001f) continue;
            FeatherPack.Node n = FeatherPack.Node.mesh(2, 5.2f, 5.2f, 0, new float[]{0, 0, 256, 256});
            n.at(g.p.x, g.p.y, g.p.z).rot(0, g.rotY, 0);
            n.sx = n.sy = n.sz = g.scale;
            List<CompanionModel.Quad> qs = new ArrayList<>();
            FeatherPack.emit(n, world, qs, 0xFFFFFFFF, true);
            copy(out.get(Layer.EMERALD), qs);
        }
    }

    // ------------------------------------------------------------------ Ice Dragon: "Frost Grave"
    // Frost creeps over the player, ice crystals grow from the ground, they freeze in a block of ice, the block cracks
    // and shatters into shards that skid across the ground and melt. The player stays gone (they are dead).
    private static final float I_FREEZE = 0.9f, I_SOLID = 1.8f, I_SHATTER = 2.4f, I_MELT = 3.9f;

    private static void poseIce(Pose p, float t) {
        p.armLX = -0.31f;
        float f = vsm(t / I_FREEZE);
        if (t < I_SHATTER) {
            p.er = 0.22f * f;
            p.eg = 0.48f * f;
            p.eb = 0.8f * f;
            p.armRZ = 0.05f - 0.55f * f;
            p.armLZ = -0.05f + 0.55f * f;
            p.armRX = -0.6f * f;
            p.armLX = -0.6f * f;
            p.headX = -0.3f * f;
            float shiver = t < I_SOLID ? (1 - vsm((t - I_FREEZE) / 0.6f)) * f : 0;
            p.px = sin(t * 70) * 0.18f * shiver;
        } else {
            p.bodyVisible = false;
        }
    }

    private static void updateIce(Effect e, float dt, float t) {
        if (t - dt <= 0) DeathFx.sounds.play("glass", e.x, e.y + 1, e.z, 0.5f, 0.6f);
        if (!e.burst && t >= I_SHATTER) {
            e.burst = true;
            e.shockT = 0;
            for (int i = 0; i < 80; i++) {
                Shard s = new Shard();
                float bx = (e.rnd.nextFloat() - 0.5f) * 14, by = e.rnd.nextFloat() * 33, bz = (e.rnd.nextFloat() - 0.5f) * 10;
                s.p.set(bx, by + 0.5f, bz);
                s.v.set(bx * (1.2f + e.rnd.nextFloat() * 1.4f), 3 + e.rnd.nextFloat() * 12, bz * (1.2f + e.rnd.nextFloat() * 1.4f));
                s.spin.set((e.rnd.nextFloat() - 0.5f) * 12, (e.rnd.nextFloat() - 0.5f) * 12, (e.rnd.nextFloat() - 0.5f) * 12);
                s.size = 0.5f + e.rnd.nextFloat() * 1.3f;
                e.shards.add(s);
            }
            DeathFx.sounds.play("glass", e.x, e.y + 1, e.z, 1f, 0.9f);
            DeathFx.sounds.play("glass", e.x, e.y + 1, e.z, 0.8f, 1.4f);
        }
        for (Shard s : e.shards) {
            if (!s.rest) {
                s.v.y -= dt * 42;
                s.p.fma(dt, s.v);
                s.rot.add(s.spin.x * dt, s.spin.y * dt, s.spin.z * dt);
                if (s.p.y < s.size * 0.5f) {
                    s.p.y = s.size * 0.5f;
                    s.v.y *= -0.32f;
                    s.v.x *= 0.6f;
                    s.v.z *= 0.6f;
                    s.spin.mul(0.5f);
                    if (Math.abs(s.v.y) < 2) s.rest = true;
                }
            } else {
                s.p.x += s.v.x * dt;
                s.p.z += s.v.z * dt;
                s.v.mul(1 - dt * 2.5f);
            }
        }
    }

    /** Bakes the page's flat shading into a solid quad's colour (the COLOR layer is drawn full bright). */
    private static void lit(List<CompanionModel.Quad> qs, List<Quad> to) {
        for (CompanionModel.Quad q : qs) {
            float l = q.bright ? 1 : 0.55f + 0.45f * Math.max(0, q.nx * 0.35f + q.ny * 0.85f + q.nz * 0.4f);
            int c = q.color, r = (int) (((c >> 16) & 255) * l), g = (int) (((c >> 8) & 255) * l), b = (int) ((c & 255) * l);
            q.color = (c & 0xFF000000) | (r << 16) | (g << 8) | b;
        }
        copy(to, qs);
    }

    private static void iceFx(Map<Layer, List<Quad>> out, Effect e, Matrix4f world, float t) {
        boolean green = "emerald".equals(e.flavor), black = "void".equals(e.flavor);
        int frost = green ? 0x5AFFA0 : black ? 0xD8D8DE : 0x9FDCFF, spikes = green ? 0xFFB8FFD6 : black ? 0xFFF4F4F6 : 0xFFE3F4FF;
        int block = green ? 0x8AFFB8 : black ? 0x2A2A2E : 0xA9DCFF, shard = green ? 0xB8FFD6 : black ? 0x141416 : 0xD6F1FF;
        shock(out, e, world, 1.0f, 36, 0.7f, green ? 0x5AFFA0 : black ? 0xF4F4F6 : 0xbfe6ff, true);
        // ground frost and ice crystals growing out of it
        float gk = t < I_MELT ? vsm(t / 0.8f) : 1 - vsm((t - I_MELT) / 0.7f);
        if (gk > 0.01f) {
            int fc = argb(0.35f * gk, (frost >> 16 & 255) / 255f, (frost >> 8 & 255) / 255f, (frost & 255) / 255f);
            ring(out.get(Layer.ADD), floor(world, 0, 0.06f, 0, 0.3f + 0.7f * gk), 0, 16, 48, 1, (r, a) -> fc);
        }
        List<CompanionModel.Quad> solid = new ArrayList<>();
        Shapes.Out o = new Shapes.Out(solid);
        for (int i = 0; i < 11; i++) {
            float a = (float) (i / 11.0 * Math.PI * 2) + 0.3f * (i % 2), r = 7.5f + (i % 3) * 1.6f, h = 4 + (i * 7 % 5) * 1.4f;
            float w = 0.9f + (i % 2) * 0.5f, tilt = 0.35f + (i % 3) * 0.12f, d = (i % 4) * 0.12f;
            float g = t < I_MELT ? vsm((t - d) / 0.7f) : 1 - vsm((t - I_MELT - d * 0.5f) / 0.6f);
            if (g <= 0.01f) continue;
            o.col(spikes);
            Shapes.spike(o, new Matrix4f(world).translate(cos(a) * r, 0, sin(a) * r).rotateXYZ(sin(a) * tilt, 0, -cos(a) * tilt).scale(w * g, h * g, w * g));
        }
        // the block of ice grows from the bottom up, cracks, trembles
        if (t < I_SHATTER) {
            float bk = vsm((t - I_FREEZE) / 0.6f);
            if (bk > 0.01f) {
                float crack = t > I_SOLID ? (t - I_SOLID) / (I_SHATTER - I_SOLID) : 0;
                float glow = 0.6f + crack * 1.2f * (0.5f + 0.5f * sin(t * 40));
                o.col(Shapes.alpha(Shapes.shade(block, 0.85f + 0.12f * glow), black ? 0.7f : 0.42f), true);
                Shapes.box(o, new Matrix4f(world).translate(sin(t * 90) * 0.25f * crack, 0, 0)
                        .scale(1 + sin(t * 80) * 0.02f * crack, Math.max(0.001f, bk), 1 + cos(t * 73) * 0.02f * crack).translate(0, 17.5f, 0), 15, 35, 11);
            }
        }
        float melt = t < I_MELT ? 1 : Math.max(0, 1 - (t - I_MELT) / 0.7f);
        for (Shard s : e.shards) {
            if (melt <= 0) break;
            o.col(Shapes.alpha(shard, 0.9f), false);
            Shapes.octa(o, new Matrix4f(world).translate(s.p).rotateXYZ(s.rot.x, s.rot.y, s.rot.z).scale(s.size * 0.7f * melt, s.size * 1.3f * melt, s.size * 0.7f * melt));
        }
        lit(solid, out.get(Layer.COLOR));
    }

    // ------------------------------------------------------------------ Fire Dragon (updateFireDeath)
    // The player heats up and chars while a ring of lava opens and glowing spikes rise out of it; a column of fire
    // erupts and they fall apart into ash and embers.
    private static final float F_HEAT = 1.0f, F_ERUPT = 1.0f, F_BURN = 2.3f, F_MELT = 3.9f, F_END = 4.7f;
    private static final int[] FLAME = {0xFFFFE08A, 0xFFFFB52E, 0xFFFF6A1A, 0xFFE0301A};

    private static void poseFire(Pose p, float t) {
        float h = vsm(t / F_HEAT), ch = vsm((t - 1.4f) / 0.8f);
        if (t < F_BURN) {
            p.er = 0.95f * h * (1 - 0.6f * ch);
            p.eg = 0.38f * h * (1 - 0.8f * ch);
            p.eb = 0.05f * h;
            p.dark = 0.78f * ch;
            p.armRZ = 0.05f - 0.45f * h;
            p.armLZ = -0.05f + 0.45f * h;
            p.armRX = -0.5f * h;
            p.armLX = -0.5f * h;
            p.headX = -0.35f * h;
            p.px = sin(t * 60) * 0.16f * h;
        } else if (t < F_BURN + 0.15f) {
            p.sx = p.sy = p.sz = Math.max(0.0001f, 1 - (t - F_BURN) / 0.15f);
            p.dark = 0.78f;
        } else {
            p.bodyVisible = false;
        }
    }

    private static void spark(Effect e, float x, float y, float z, float vx, float vy, float vz, float life, float size, int color, float grav, float drag) {
        if (e.shards.size() >= 400) return;
        Shard s = new Shard();
        s.p.set(x, y, z);
        s.v.set(vx, vy, vz);
        s.spin.set(3, 2, 0);
        s.rot.set(e.rnd.nextFloat() * 3, e.rnd.nextFloat() * 3, 0);
        s.life = life;
        s.size = size;
        s.color = color;
        s.grav = grav;
        s.drag = drag;
        e.shards.add(s);
    }

    private static void updateFire(Effect e, float dt, float t) {
        if (t - dt <= 0) DeathFx.sounds.play("fire", e.x, e.y + 1, e.z, 0.7f, 0.7f);
        if (t - dt < F_ERUPT && t >= F_ERUPT) DeathFx.sounds.play("explode", e.x, e.y, e.z, 0.5f, 0.7f);
        float er = t >= F_ERUPT && t < F_BURN + 0.5f ? Math.min(vsm((t - F_ERUPT) / 0.4f), 1 - vsm((t - F_BURN - 0.1f) / 0.4f)) : 0;
        e.sparkAcc += dt * 130 * er;
        while (e.sparkAcc >= 1) {
            e.sparkAcc -= 1;
            float a = e.rnd.nextFloat() * 6.28f, r = e.rnd.nextFloat() * 6;
            spark(e, cos(a) * r, e.rnd.nextFloat() * 4, sin(a) * r, (e.rnd.nextFloat() - 0.5f) * 3, 18 + e.rnd.nextFloat() * 14, (e.rnd.nextFloat() - 0.5f) * 3,
                    0.7f + e.rnd.nextFloat() * 0.4f, 0.8f + e.rnd.nextFloat() * 0.8f, FLAME[e.rnd.nextInt(4)], -4, 0.6f);
        }
        if (!e.burst && t >= F_BURN) {
            e.burst = true;
            e.shockT = 0;
            for (int i = 0; i < 70; i++) {
                float bx = (e.rnd.nextFloat() - 0.5f) * 8, by = e.rnd.nextFloat() * 30, bz = (e.rnd.nextFloat() - 0.5f) * 5;
                spark(e, bx, by + 1, bz, bx * 0.9f, 2 + e.rnd.nextFloat() * 6, bz * 0.9f, 1.6f + e.rnd.nextFloat(), 0.5f + e.rnd.nextFloat() * 0.6f,
                        e.rnd.nextBoolean() ? 0xFF2A2A2A : 0xFF4A4440, 18, 0.6f);
            }
            for (int i = 0; i < 55; i++) {
                float ex = (e.rnd.nextFloat() - 0.5f) * 8, ey = e.rnd.nextFloat() * 30, ez = (e.rnd.nextFloat() - 0.5f) * 5;
                spark(e, ex, ey + 1, ez, ex * 1.4f, 8 + e.rnd.nextFloat() * 10, ez * 1.4f, 1.4f + e.rnd.nextFloat() * 0.8f, 0.4f + e.rnd.nextFloat() * 0.4f,
                        e.rnd.nextBoolean() ? 0xFFFF8A2A : 0xFFFFD36A, -2, 1);
            }
            DeathFx.sounds.play("explode", e.x, e.y + 1, e.z, 0.8f, 0.9f);
            DeathFx.sounds.play("fire", e.x, e.y + 1, e.z, 1f, 1.2f);
        }
        for (int i = e.shards.size() - 1; i >= 0; i--) {
            Shard s = e.shards.get(i);
            s.age += dt;
            if (s.age >= s.life) {
                e.shards.remove(i);
                continue;
            }
            s.v.mul(1 - dt * s.drag);
            s.v.y -= dt * s.grav;
            s.p.fma(dt, s.v);
            s.rot.add(s.spin.x * dt, s.spin.y * dt, 0);
        }
    }

    private static void fireFx(Map<Layer, List<Quad>> out, Effect e, Matrix4f world, float t) {
        shock(out, e, world, 1.0f, 38, 0.75f, 0xff7a2a, true);
        float gk = t < F_MELT ? vsm(t / 0.8f) : 1 - vsm((t - F_MELT) / 0.7f);
        if (gk > 0.01f) {
            int fc = argb(0.45f * gk * (0.8f + 0.2f * sin(t * 9)), 1, 0.35f, 0.05f);
            ring(out.get(Layer.ADD), floor(world, 0, 0.06f, 0, 0.3f + 0.7f * gk), 0, 16, 48, 1, (r, a) -> fc);
        }
        List<CompanionModel.Quad> solid = new ArrayList<>();
        Shapes.Out o = new Shapes.Out(solid);
        for (int i = 0; i < 11; i++) {
            float a = (float) (i / 11.0 * Math.PI * 2) + 0.3f * (i % 2), r = 7.5f + (i % 3) * 1.6f, h = 4 + (i * 7 % 5) * 1.4f;
            float w = 0.9f + (i % 2) * 0.5f, tilt = 0.35f + (i % 3) * 0.12f, d = (i % 4) * 0.12f;
            float g = t < F_MELT ? vsm((t - 0.3f - d) / 0.6f) : 1 - vsm((t - F_MELT - d * 0.5f) / 0.6f);
            if (g <= 0.01f) continue;
            o.col(0xFFFFB347, true);
            Shapes.spike(o, new Matrix4f(world).translate(cos(a) * r, 0, sin(a) * r).rotateXYZ(sin(a) * tilt, 0, -cos(a) * tilt).scale(w * g, h * g, w * g));
        }
        lit(solid, out.get(Layer.COLOR));
        List<CompanionModel.Quad> cubes = new ArrayList<>();
        for (Shard s : e.shards) {
            float k = s.age / s.life, sc = s.size * Math.min(1, Math.min(k * 8, (1 - k) * 2.5f));
            Vector3f wp = world.transformPosition(new Vector3f(s.p));
            AuraFx.cube(cubes, wp.x, wp.y, wp.z, sc / 16, sc / 16, sc / 16, s.rot.x, s.rot.y, 0, s.color);
        }
        copy(out.get(Layer.COLOR), cubes);
    }

    // ------------------------------------------------------------------ Knight: "Last Oath"
    // The knight is struck and staggers, the sword flies off the back and rams into the ground in front of them, they
    // sink to their knees and rest their hands on it; a golden beam of light falls on them, they glow golden, then
    // crumble into golden cubes that rise. The sword stays in the ground, glowing, and fades.
    private static final float K_HIT = 0.5f, K_KNEEL = 1.3f, K_BURST = 3.2f, K_END = 4.5f;

    private static void poseKnight(Pose p, float t) {
        p.armLX = -0.31f;
        if (t < K_HIT) {
            float k = t / K_HIT;
            p.rx = -0.28f * sin(Math.PI * k);
            p.pz = -1.6f * sin(Math.PI * k * 0.5f);
            p.armRX = p.armLX = -0.5f * sin(Math.PI * k);
            p.er = 0.8f * (1 - k);
            p.eg = p.eb = 0.05f * (1 - k);
        } else {
            float k = vsm((t - K_HIT) / (K_KNEEL - K_HIT)), grab = vsm((t - 1.0f) / 0.4f);
            p.pz = -1.6f * (1 - k);
            p.py = -9.5f * k;
            p.legRX = p.legLX = 1.4f * k;
            p.rx = 0.1f * k;
            p.headX = 0.45f * k;
            p.armRX = p.armLX = -1.15f * grab;
            p.armRZ = 0.05f + 0.12f * grab;
            p.armLZ = -0.05f - 0.12f * grab;
            float g = vsm((t - 1.4f) / 1.6f);
            if (t < K_BURST) {
                p.er = 0.85f * g;
                p.eg = 0.62f * g;
                p.eb = 0.2f * g;
                p.px = sin(t * 60) * 0.12f * g;
            }
        }
        if (t >= K_BURST) {
            float s = t < K_BURST + 0.15f ? 1 - (t - K_BURST) / 0.15f : 0;
            p.sx = p.sy = p.sz = Math.max(0.0001f, s);
            p.bodyVisible = s > 0.001f;
        }
    }

    private static final int[] GOLD = {0xFF8A5A1C, 0xFFD9A23A, 0xFFFFD86A, 0xFFFFF4CC};

    private static void gold(Effect e, float x, float y, float z, float vx, float vy, float vz, float life, float size) {
        if (e.shards.size() >= 200) return;
        Shard s = new Shard();
        s.p.set(x, y, z);
        s.v.set(vx, vy, vz);
        s.spin.set((e.rnd.nextFloat() - 0.5f) * 6, (e.rnd.nextFloat() - 0.5f) * 6, (e.rnd.nextFloat() - 0.5f) * 6);
        s.life = life;
        s.size = size;
        s.color = GOLD[e.shards.size() % 4];
        e.shards.add(s);
    }

    /** The sword on the back of the posed player (knSword's world matrix in page space). */
    private static Matrix4f swordOnBack(Pose p) {
        return playerMatrix(p).translate(0, 24, -2).rotateX(0.06f).translate(-5.0f, -1.8f, -1.6f).rotateZ(0.6f);
    }

    private static void updateKnight(Effect e, float dt, float t, Pose p) {
        if (t - dt <= 0) DeathFx.sounds.play("explode", e.x, e.y + 1, e.z, 0.4f, 1.8f);
        if (e.sword && t < 0.35f) e.swordStart = swordOnBack(p);
        if (e.sword && !e.burst2 && t >= 1.1f) {
            e.burst2 = true;
            for (int i = 0; i < 14; i++) {
                float a = e.rnd.nextFloat() * 6.28f;
                gold(e, 0, 0.5f, 9, cos(a) * 8, 3 + e.rnd.nextFloat() * 4, sin(a) * 8, 0.9f + e.rnd.nextFloat() * 0.5f, 0.7f);
            }
            DeathFx.sounds.play("chime", e.x, e.y, e.z, 0.8f, 0.6f);
        }
        if (t >= K_HIT && t < K_BURST) {
            float g = vsm((t - 1.4f) / 1.6f);
            e.sparkAcc += dt * (6 + 30 * g);
            while (e.sparkAcc >= 1) {
                e.sparkAcc -= 1;
                float a = e.rnd.nextFloat() * 6.28f, r = 3 + e.rnd.nextFloat() * 6;
                gold(e, cos(a) * r, 1 + e.rnd.nextFloat() * 12, sin(a) * r, 0, 4 + e.rnd.nextFloat() * 5, 0, 1.2f + e.rnd.nextFloat() * 0.8f, 0.5f + e.rnd.nextFloat() * 0.4f);
            }
        }
        if (t - dt < 1.2f && t >= 1.2f) DeathFx.sounds.play("beacon", e.x, e.y, e.z, 1f, 1.6f);
        if (!e.burst && t >= K_BURST) {
            e.burst = true;
            e.shockT = 0;
            for (int i = 0; i < 60; i++) {
                float bx = (e.rnd.nextFloat() - 0.5f) * 8, by = e.rnd.nextFloat() * 22, bz = (e.rnd.nextFloat() - 0.5f) * 6;
                gold(e, bx, by + 1, bz, bx * 1.8f, 4 + e.rnd.nextFloat() * 9, bz * 1.8f, 1.6f + e.rnd.nextFloat() * 1.2f, 0.8f + e.rnd.nextFloat() * 0.8f);
            }
            DeathFx.sounds.play("chime", e.x, e.y + 2, e.z, 1f, 1.0f);
            DeathFx.sounds.play("explode", e.x, e.y + 1, e.z, 0.5f, 1.4f);
        }
        for (int i = e.shards.size() - 1; i >= 0; i--) {
            Shard s = e.shards.get(i);
            s.age += dt;
            if (s.age >= s.life) {
                e.shards.remove(i);
                continue;
            }
            s.v.mul(1 - dt * 1.6f);
            s.v.y += dt * 5;
            s.p.fma(dt, s.v);
            s.rot.add(s.spin.x * dt, s.spin.y * dt, 0);
        }
    }

    private static int beamColor(float u, float v, float t, float uA) {
        float streak = 0.55f + 0.45f * sin(u * 50 + t * 1.5f) * sin(u * 19 - t * 2.3f);
        float a = (0.12f + 0.5f * (float) Math.pow(v, 1.4)) * (1 - smooth(0.85f, 1, v)) * streak;
        return argb(a * uA, 1, 0.82f, 0.42f);
    }

    private static void knightFx(Map<Layer, List<Quad>> out, Effect e, Matrix4f world, Matrix4f pm, Pose p, float t) {
        shock(out, e, world, 1.0f, 34, 0.65f, 0xffe2a0, true);
        // the golden beam: an open cylinder r 8 → 5.5, 100 high
        if (t >= K_HIT) {
            float ba = t < K_BURST ? vsm((t - 1.2f) / 1.0f) : 1 - vsm((t - K_BURST) / 1.0f);
            if (ba > 0.01f) {
                float uA = ba * (1 + (Math.abs(t - K_BURST) < 0.15f ? 1.4f : 0));
                int seg = 36, rows = 8;
                List<Quad> add = out.get(Layer.ADD);
                for (int j = 0; j < rows; j++) {
                    float va = j / (float) rows, vb = (j + 1) / (float) rows, ra = 8 + (5.5f - 8) * va, rb = 8 + (5.5f - 8) * vb;
                    for (int i = 0; i < seg; i++) {
                        float ua = i / (float) seg, ub = (i + 1) / (float) seg, aa = (float) (ua * Math.PI * 2), ab = (float) (ub * Math.PI * 2);
                        colorQuad(add, world, new float[]{sin(aa) * ra, va * 100, cos(aa) * ra, sin(ab) * ra, va * 100, cos(ab) * ra,
                                        sin(ab) * rb, vb * 100, cos(ab) * rb, sin(aa) * rb, vb * 100, cos(aa) * rb},
                                beamColor(ua, va, t, uA), beamColor(ub, va, t, uA), beamColor(ub, vb, t, uA), beamColor(ua, vb, t, uA));
                    }
                }
            }
        }
        List<CompanionModel.Quad> solid = new ArrayList<>();
        Shapes.Out o = new Shapes.Out(solid);
        // the helm stays on the ghost
        if (e.helm && p.bodyVisible) KnightPack.helm(o, new Matrix4f(pm).translate(0, 24, 0).rotateXYZ(p.headX, p.headY, 0), t, 0, 0);
        // the sword: on the back, flying in a spinning arc, then stuck in the ground in front, glowing, fading at the end
        if (e.sword) {
            Matrix4f sm;
            float glow = 0;
            if (t < 0.35f || e.swordStart == null) sm = swordOnBack(p);
            else {
                float su = clamp((t - 0.35f) / 0.75f, 0, 1), se = su * su, eu = vsm(su);
                Vector3f p0 = e.swordStart.getTranslation(new Vector3f()), p1 = new Vector3f(0, 8, 9);
                org.joml.Quaternionf q0 = e.swordStart.getNormalizedRotation(new org.joml.Quaternionf()), q1 = new org.joml.Quaternionf().rotationXYZ(0, 0, 0.08f);
                Vector3f pos = new Vector3f(p0).lerp(p1, se);
                pos.y += sin(Math.PI * su) * 12;
                sm = new Matrix4f().translate(pos).rotate(new org.joml.Quaternionf(q0).slerp(q1, eu)).rotateX(eu * (float) Math.PI * 4);
                glow = su >= 1 ? 0.5f + 0.5f * sin(t * 4) : 0;
            }
            float fade = t > K_END - 0.5f ? Math.max(0, (K_END - t) / 0.5f) : 1;
            if (fade > 0.01f) {
                List<CompanionModel.Quad> sq = new ArrayList<>();
                KnightPack.swordModel(new Shapes.Out(sq), new Matrix4f(world).mul(sm).scale(fade));
                if (glow > 0) for (CompanionModel.Quad q : sq) q.color = Shapes.shade(q.color, 1 + 0.25f * glow);
                solid.addAll(sq);
            }
        }
        lit(solid, out.get(Layer.COLOR));
        // golden cubes
        List<CompanionModel.Quad> cubes = new ArrayList<>();
        for (Shard s : e.shards) {
            float k = s.age / s.life, sc = s.size * Math.min(1, Math.min(k * 8, (1 - k) * 2.5f));
            Vector3f wp = world.transformPosition(new Vector3f(s.p));
            AuraFx.cube(cubes, wp.x, wp.y, wp.z, sc / 16, sc / 16, sc / 16, s.rot.x, s.rot.y, 0, s.color);
        }
        copy(out.get(Layer.COLOR), cubes);
    }

    // ------------------------------------------------------------------ Capri: "Pulverize"
    // Capri calls her laser down from the sky on a kill: red lightning forks down around the victim while a target
    // ring closes in on them, a thin red beam stabs down, then a blinding white column of light swallows them. They
    // stand in it as a black silhouette, red lightning crawling around the beam, flakes of them blowing away in the
    // wind; an arm, the other arm and the head break off. Then what is left crumbles into black dust and red embers,
    // the column flares and fades, a shock ring and a dark smoke ring roll out and a scorch mark glows on the ground.
    private static final float C_FIRE = 0.6f, C_POP = 2.3f, C_END = 5.2f, C_SKY = 640;
    /** When (0..1 through the beam) the left arm, the right arm and the head break off. */
    private static final float[] C_BREAK = {0.35f, 0.55f, 0.75f};
    private static final int[] DUST = {0xFF0A0708, 0xFF140C0E, 0xFF1C1214, 0xFF050304, 0xFF2A1A1E, 0xFF0F0A0B, 0xFFFF2A3D, 0xFFFF7A60};

    /**
     * Starts Capri's laser on a victim at x/y/z. {@code skin}: their skin texture (null for no body), {@code owner}:
     * the victim (their body is hidden while it runs, and their own death effect is replaced). {@code src} (her hand)
     * is no longer used: the laser comes straight down from the sky.
     */
    public static Effect capri(double x, double y, double z, float yaw, Object skin, java.util.UUID owner, double[] src) {
        if (owner != null) ACTIVE.removeIf(a -> owner.equals(a.owner));
        Effect e = start("capri", x, y, z, yaw, skin);
        e.owner = owner;
        e.src = src;
        // the wind that blows them away
        float a = e.rnd.nextFloat() * 6.2832f;
        e.dirX = cos(a);
        e.dirZ = sin(a);
        return e;
    }

    /** True while Capri's laser is pulverizing this player. */
    public static boolean capriOn(java.util.UUID player) {
        for (Effect e : ACTIVE) if ("capri".equals(e.kind) && player.equals(e.owner)) return true;
        return false;
    }

    private static void poseCapri(Effect e, Pose p, float t) {
        if (t >= C_POP) {
            p.bodyVisible = false;
            return;
        }
        float k = t < C_FIRE ? 0 : (t - C_FIRE) / (C_POP - C_FIRE), pre = vsm(t / C_FIRE);
        float shake = t >= C_FIRE ? 0.12f + 0.5f * k : 0.1f * pre;
        // pinned in the light: lifted a little, swaying with the wind, arms thrown out, looking up into it
        p.px = sin(t * 83) * shake + e.dirX * 1.2f * vsm(k);
        p.pz = cos(t * 71) * shake + e.dirZ * 1.2f * vsm(k);
        p.py = pre + 2.5f * vsm(k);
        float lean = 0.12f * vsm(k * 2);
        p.rx = e.dirZ * lean;
        p.rz = -e.dirX * lean;
        p.armRX = -0.3f * k + sin(t * 31) * 0.2f * k;
        p.armLX = -0.3f * k + sin(t * 29 + 1) * 0.2f * k;
        p.armRZ = 0.05f + 1.2f * vsm(k * 2);
        p.armLZ = -0.05f - 1.2f * vsm(k * 2);
        p.headX = -0.6f * vsm(k * 2);
        p.legRX = sin(t * 23) * 0.15f * k;
        p.legLX = -p.legRX;
        // a red flicker from the lightning, then burnt black in the light
        p.er = t < C_FIRE ? 0.5f * pre * (0.6f + 0.4f * sin(t * 90)) : 0;
        p.dark = t < C_FIRE ? 0.25f * pre : Math.min(1, 0.25f + vsm((t - C_FIRE) / 0.25f));
        // pieces break off
        if (k >= C_BREAK[0]) p.hide |= 8;
        if (k >= C_BREAK[1]) p.hide |= 4;
        if (k >= C_BREAK[2]) p.hide |= 1;
    }

    /** Where the beam hits: the chest of the (moving) ghost. */
    private static Vector3f impact(Pose p) {
        return playerMatrix(p).transformPosition(new Vector3f(0, 19, 0));
    }

    /** A bit of dust or a spark (page space). */
    private static void dust(Effect e, Vector3f at, float vx, float vy, float vz, float life, float size, int color, float grav, float drag) {
        if (e.shards.size() >= 900) return;
        Shard s = new Shard();
        s.p.set(at);
        s.v.set(vx, vy, vz);
        s.spin.set((e.rnd.nextFloat() - 0.5f) * 14, (e.rnd.nextFloat() - 0.5f) * 14, 0);
        s.rot.set(e.rnd.nextFloat() * 6.28f, e.rnd.nextFloat() * 6.28f, 0);
        s.life = life;
        s.size = size;
        s.color = color;
        s.grav = grav;
        s.drag = drag;
        e.shards.add(s);
    }

    private static Vector3f rndUnit(Effect e) {
        Vector3f v = new Vector3f();
        do v.set(e.rnd.nextFloat() * 2 - 1, e.rnd.nextFloat() * 2 - 1, e.rnd.nextFloat() * 2 - 1);
        while (v.lengthSquared() > 1 || v.lengthSquared() < 0.01f);
        return v.normalize();
    }

    private static float rs(Effect e) {
        return e.rnd.nextFloat() - 0.5f;
    }

    private static void updateCapri(Effect e, float dt, float t, Pose p) {
        float t0 = t - dt;
        if (t0 <= 0) DeathFx.sounds.play("beacon", e.x, e.y + 1, e.z, 0.5f, 2f);
        for (int b = 0; b < 4; b++) {
            float at = 0.04f + b * 0.15f;
            if (t0 < at && t >= at) DeathFx.sounds.play("thunder", e.x, e.y + 1, e.z, b == 3 ? 0.9f : 0.45f, 1.3f + b * 0.15f);
        }
        if (t0 < C_FIRE && t >= C_FIRE) DeathFx.sounds.play("fire", e.x, e.y + 1, e.z, 0.9f, 0.5f);
        Matrix4f pm = playerMatrix(p);
        float kPrev = (t0 - C_FIRE) / (C_POP - C_FIRE), k = (t - C_FIRE) / (C_POP - C_FIRE);
        float wx = e.dirX, wz = e.dirZ;
        if (t >= C_FIRE && t < C_POP) {
            Vector3f hit = impact(p);
            // sparks splash where the light burns into them
            e.sparkAcc += dt * 120;
            while (e.sparkAcc >= 1) {
                e.sparkAcc -= 1;
                Vector3f r = rndUnit(e);
                float sp = 10 + e.rnd.nextFloat() * 30;
                int c = e.rnd.nextInt(3) == 0 ? 0xFFFFF0E8 : e.rnd.nextBoolean() ? 0xFFFF4458 : 0xFFFF2236;
                dust(e, hit, r.x * sp, Math.abs(r.y) * sp + 4, r.z * sp, 0.2f + e.rnd.nextFloat() * 0.35f,
                        0.3f + e.rnd.nextFloat() * 0.4f, c, 45, 2.5f);
            }
            if (e.skin != null) {
                // black flakes blow off them in the wind, more and more
                e.vSpawn += dt * (30 + 160 * k * k);
                while (e.vSpawn >= 1) {
                    e.vSpawn -= 1;
                    Vector3f at = pm.transformPosition(new Vector3f(rs(e) * 8, 1 + e.rnd.nextFloat() * 30, rs(e) * 4));
                    float s = 8 + e.rnd.nextFloat() * 20;
                    dust(e, at, wx * s + rs(e) * 10, 1 + e.rnd.nextFloat() * 6, wz * s + rs(e) * 10,
                            1.2f + e.rnd.nextFloat() * 0.9f, 0.4f + e.rnd.nextFloat() * 0.9f, DUST[e.rnd.nextInt(DUST.length)], -2, 1.0f);
                }
                // an arm, the other arm, the head break off in a puff of black
                float[][] parts = {{6, 18, 0}, {-6, 18, 0}, {0, 28, 0}};
                for (int i = 0; i < 3; i++) {
                    if (kPrev >= C_BREAK[i] || k < C_BREAK[i]) continue;
                    Vector3f c = pm.transformPosition(new Vector3f(parts[i][0], parts[i][1], parts[i][2]));
                    for (int j = 0; j < 50; j++) {
                        Vector3f at = new Vector3f(c).add(rs(e) * 5, rs(e) * 10, rs(e) * 5);
                        float s = 10 + e.rnd.nextFloat() * 26;
                        dust(e, at, wx * s + rs(e) * 16, 2 + e.rnd.nextFloat() * 10, wz * s + rs(e) * 16,
                                1.3f + e.rnd.nextFloat() * 1.2f, 0.6f + e.rnd.nextFloat() * 1.1f, DUST[e.rnd.nextInt(DUST.length)], -1.5f, 1.1f);
                    }
                    DeathFx.sounds.play("glass", e.x, e.y + 1, e.z, 0.5f, 0.6f + i * 0.1f);
                }
            }
        }
        if (!e.burst && t >= C_POP) {
            // what is left crumbles and blows away
            e.burst = true;
            e.shockT = 0;
            Vector3f center = pm.transformPosition(new Vector3f(0, 14, 0));
            for (int i = 0; i < 340; i++) {
                Vector3f at = pm.transformPosition(new Vector3f(rs(e) * 8, e.rnd.nextFloat() * 24, rs(e) * 4));
                Vector3f r = new Vector3f(at).sub(center);
                if (r.lengthSquared() > 0.01f) r.normalize();
                float push = 10 + e.rnd.nextFloat() * 34, out = 3 + e.rnd.nextFloat() * 12;
                boolean ash = e.rnd.nextFloat() < 0.6f;
                dust(e, at, wx * push + r.x * out, r.y * out + 2 + e.rnd.nextFloat() * 10, wz * push + r.z * out,
                        ash ? 2.2f + e.rnd.nextFloat() * 1.6f : 1.2f + e.rnd.nextFloat(), 0.5f + e.rnd.nextFloat() * 1.3f,
                        DUST[e.rnd.nextInt(DUST.length)], ash ? -2f : 14, 1.3f);
            }
            for (int i = 0; i < 90; i++) {
                Vector3f r = rndUnit(e);
                Vector3f at = new Vector3f(center).add(r.x * 4, r.y * 10, r.z * 3);
                dust(e, at, r.x * (3 + e.rnd.nextFloat() * 9) + wx * 8, 8 + e.rnd.nextFloat() * 16, r.z * (3 + e.rnd.nextFloat() * 9) + wz * 8,
                        1.5f + e.rnd.nextFloat() * 1.4f, 0.3f + e.rnd.nextFloat() * 0.3f, e.rnd.nextBoolean() ? 0xFFFF3A2A : 0xFFFFB090, -5, 1.2f);
            }
            DeathFx.sounds.play("explode", e.x, e.y + 1, e.z, 0.7f, 1.6f);
            DeathFx.sounds.play("glass", e.x, e.y + 1, e.z, 1f, 0.5f);
        }
        for (int i = e.shards.size() - 1; i >= 0; i--) {
            Shard s = e.shards.get(i);
            s.age += dt;
            if (s.age >= s.life) {
                e.shards.remove(i);
                continue;
            }
            s.v.mul(Math.max(0, 1 - dt * s.drag));
            s.v.y -= dt * s.grav;
            s.p.fma(dt, s.v);
            if (s.p.y < 0.25f) {
                s.p.y = 0.25f;
                s.v.set(s.v.x * 0.6f, 0, s.v.z * 0.6f);
            }
            s.rot.add(s.spin.x * dt, s.spin.y * dt, 0);
        }
    }

    private static int alpha(int c, float a) {
        return ((int) (clamp(a, 0, 1) * ((c >>> 24) & 255)) << 24) | (c & 0xFFFFFF);
    }

    /** A round glow facing the camera: {@code c} in the middle, fading out to the rim. */
    private static void disc(List<Quad> out, Matrix4f world, Vector3f at, Vector3f cam, float r, int c) {
        if (r <= 0.01f || (c >>> 24) == 0) return;
        ring(out, facing(world, at, cam, 1), 0, r, 20, 3, (rr, a) -> alpha(c, (float) Math.pow(1 - Math.min(1, rr / r), 1.6)));
    }

    /** A strip from a to b turned to the camera, {@code w} wide, bright along the middle and soft at the edges. */
    private static void ribbon(List<Quad> out, Matrix4f world, Vector3f a, Vector3f b, Vector3f cam, float w, int c) {
        Vector3f d = new Vector3f(b).sub(a), mid = new Vector3f(a).add(b).mul(0.5f), toCam = new Vector3f(cam).sub(mid);
        Vector3f side = d.cross(toCam, new Vector3f());
        if (side.lengthSquared() < 1e-8f) return;
        side.normalize(w / 2);
        int e = c & 0xFFFFFF;
        colorQuad(out, world, new float[]{a.x + side.x, a.y + side.y, a.z + side.z, b.x + side.x, b.y + side.y, b.z + side.z, b.x, b.y, b.z, a.x, a.y, a.z}, e, e, c, c);
        colorQuad(out, world, new float[]{a.x, a.y, a.z, b.x, b.y, b.z, b.x - side.x, b.y - side.y, b.z - side.z, a.x - side.x, a.y - side.y, a.z - side.z}, c, c, e, e);
    }

    /**
     * A jagged bolt of lightning from a to b (page space): a random walk off the straight line, pinned at both ends,
     * a wide glow and a thin hot core, with forks branching off. The same {@code seed} gives the same bolt.
     */
    private static void bolt(List<Quad> out, Matrix4f world, Vector3f cam, Vector3f a, Vector3f b, long seed, float jag, float w, int glow, int core, int forks) {
        Random r = new Random(seed);
        Vector3f d = new Vector3f(b).sub(a);
        float len = d.length();
        if (len < 0.01f) return;
        Vector3f dir = new Vector3f(d).div(len);
        Vector3f n1 = new Vector3f(dir).cross(0, 0, 1);
        if (n1.lengthSquared() < 1e-4f) n1.set(1, 0, 0);
        n1.normalize();
        Vector3f n2 = new Vector3f(dir).cross(n1).normalize();
        int n = 16;
        float ox = 0, oy = 0;
        Vector3f prev = new Vector3f(a);
        for (int i = 1; i <= n; i++) {
            float s = i / (float) n, pin = sin(Math.PI * s);
            ox += (r.nextFloat() * 2 - 1) * jag;
            oy += (r.nextFloat() * 2 - 1) * jag;
            Vector3f cur = i == n ? new Vector3f(b) : new Vector3f(a).lerp(b, s).add(new Vector3f(n1).mul(ox * pin)).add(new Vector3f(n2).mul(oy * pin));
            ribbon(out, world, prev, cur, cam, w * 5, glow);
            ribbon(out, world, prev, cur, cam, w, core);
            if (forks > 0 && i < n - 2 && r.nextFloat() < 0.22f) {
                Vector3f fd = new Vector3f(dir).mul(len * (0.08f + r.nextFloat() * 0.15f))
                        .add(new Vector3f(n1).mul((r.nextFloat() * 2 - 1) * len * 0.12f))
                        .add(new Vector3f(n2).mul((r.nextFloat() * 2 - 1) * len * 0.12f));
                bolt(out, world, cam, cur, new Vector3f(cur).add(fd), r.nextLong(), jag * 0.6f, w * 0.6f, glow, core, forks - 1);
            }
            prev = cur;
        }
    }

    private static void capriFx(Map<Layer, List<Quad>> out, Effect e, Matrix4f world, Vector3f cam, Pose p, float t) {
        List<Quad> add = out.get(Layer.ADD);
        Vector3f hit = t < C_POP ? impact(p) : new Vector3f(e.dirX * 1.2f, 19, e.dirZ * 1.2f);
        Vector3f sky = new Vector3f(hit.x, C_SKY, hit.z), ground = new Vector3f(hit.x, 0.5f, hit.z);
        long seed = System.identityHashCode(e) * 31L;
        int flick = (int) (t * 22);
        float glowOn = t < C_FIRE ? vsm(t / C_FIRE) : t < C_POP ? 1 : 1 - clamp((t - C_POP) / 0.6f, 0, 1);
        // the sky above them opens: a red glow, white once the column comes down
        if (glowOn > 0.01f) {
            float wk = t < C_FIRE ? 0 : 1;
            disc(add, world, sky, cam, 160 + 120 * wk, argb(0.45f * glowOn, 1, 0.08f, 0.2f));
            disc(add, world, sky, cam, 60 + 80 * wk, argb(0.7f * glowOn, 1, 0.5f + 0.45f * wk, 0.55f + 0.4f * wk));
        }
        // the lock-on: lightning forks down around them while a red ring closes in
        if (t < C_FIRE + 0.25f) {
            float k = clamp(t / C_FIRE, 0, 1), fade = 1 - clamp((t - C_FIRE) / 0.25f, 0, 1);
            float rr = 34 - 22 * vsm(k), rot = t * 4;
            ring(add, floor(world, hit.x, 0.1f, hit.z, 1), rr - 1.4f, rr, 48, 1,
                    (r, a) -> argb(0.9f * fade * vsm(k * 3) * (sin(a * 4 + rot) > 0 ? 1 : 0.25f), 1, 0.1f, 0.2f));
            ring(add, floor(world, hit.x, 0.12f, hit.z, 1), 0, rr * 0.5f, 24, 2, (r, a) -> argb(0.3f * fade * k * (1 - r / (rr * 0.5f)), 1, 0.1f, 0.2f));
            for (int b = 0; b < 4; b++) {
                float age = t - (0.04f + b * 0.15f);
                if (age < 0 || age > 0.14f) continue;
                Random r = new Random(seed + b);
                Vector3f land = b == 3 ? new Vector3f(hit) : new Vector3f(hit.x + (r.nextFloat() * 2 - 1) * 40, 0.5f, hit.z + (r.nextFloat() * 2 - 1) * 40);
                Vector3f top = new Vector3f(land.x + (r.nextFloat() * 2 - 1) * 140, C_SKY * 0.7f, land.z + (r.nextFloat() * 2 - 1) * 140);
                float a = 1 - age / 0.14f;
                bolt(add, world, cam, top, land, seed * 7 + b * 101 + flick, 28, 1.8f, argb(0.8f * a, 1, 0.04f, 0.15f), argb(a, 1, 0.62f, 0.66f), 2);
                disc(add, world, land, cam, 6 + 16 * a, argb(0.85f * a, 1, 0.2f, 0.3f));
            }
            // a thin red beam stabs down just before the light comes
            float stab = clamp((t - (C_FIRE - 0.18f)) / 0.18f, 0, 1) * fade;
            if (stab > 0.01f) {
                ribbon(add, world, sky, ground, cam, 10, argb(0.5f * stab, 1, 0.05f, 0.18f));
                ribbon(add, world, sky, ground, cam, 3.2f, argb(stab, 1, 0.55f, 0.6f));
            }
        }
        // the column of light
        float on = t < C_FIRE ? 0 : t < C_POP ? Math.min(1, (t - C_FIRE) / 0.08f) : 1 - clamp((t - C_POP) / 0.6f, 0, 1);
        if (on > 0.01f) {
            float flare = t >= C_POP ? 1 + 1.5f * (1 - clamp((t - C_POP) / 0.25f, 0, 1)) : 1;
            float w = (1 + 0.1f * sin(t * 61) + 0.06f * sin(t * 23)) * flare;
            ribbon(add, world, sky, ground, cam, 150 * w, argb(0.12f * on, 1, 0.06f, 0.18f));
            ribbon(add, world, sky, ground, cam, 90 * w, argb(0.16f * on, 1, 0.9f, 0.82f));
            ribbon(add, world, sky, ground, cam, 44 * w, argb(0.35f * on, 1, 0.95f, 0.9f));
            ribbon(add, world, sky, ground, cam, 20 * w, argb(0.7f * on, 1, 0.98f, 0.96f));
            ribbon(add, world, sky, ground, cam, 8 * w, argb(on, 1, 1, 1));
            // red lightning crawling down along the column
            int glow = argb(0.7f * on, 1, 0.04f, 0.15f), core = argb(on, 1, 0.62f, 0.66f);
            for (int b = 0; b < 3; b++) {
                Random r = new Random(seed + 500 + b * 13 + flick * 7L);
                if (r.nextFloat() < 0.3f) continue;
                float a0 = r.nextFloat() * 6.2832f, a1 = a0 + (r.nextFloat() - 0.5f) * 3;
                Vector3f top = new Vector3f(hit.x + cos(a0) * 18, C_SKY * (0.4f + 0.6f * r.nextFloat()), hit.z + sin(a0) * 18);
                Vector3f bot = new Vector3f(hit.x + cos(a1) * 22, 0.5f, hit.z + sin(a1) * 22);
                bolt(add, world, cam, top, bot, r.nextLong(), 9, 1.3f * w, glow, core, 1);
            }
            // arcs leaping from the column to the ground around them
            for (int b = 0; b < 4; b++) {
                Random r = new Random(seed + 900 + b * 17 + flick * 5L);
                if (r.nextFloat() < 0.45f) continue;
                float a0 = r.nextFloat() * 6.2832f, a1 = a0 + (r.nextFloat() - 0.5f) * 1.5f, d1 = 26 + r.nextFloat() * 40;
                Vector3f from = new Vector3f(hit.x + cos(a0) * 9, 6 + r.nextFloat() * 34, hit.z + sin(a0) * 9);
                Vector3f to = new Vector3f(hit.x + cos(a1) * d1, 0.5f, hit.z + sin(a1) * d1);
                bolt(add, world, cam, from, to, r.nextLong(), 5, 1.0f, glow, core, 1);
                disc(add, world, to, cam, 5, argb(0.8f * on, 1, 0.3f, 0.35f));
            }
            // where it hits: a white-hot glow around them and a pool of light on the ground
            if (t < C_POP) disc(add, world, hit, cam, 30 * w, argb(0.45f * on, 1, 0.95f, 0.92f));
            float pr = 42 * w;
            ring(add, floor(world, hit.x, 0.1f, hit.z, 1), 0, pr, 40, 3,
                    (r, a) -> argb(0.6f * on * (float) Math.pow(1 - Math.min(1, r / pr), 1.5), 1, 0.92f, 0.86f));
            ring(add, floor(world, hit.x, 0.08f, hit.z, 1), pr * 0.6f, pr * 1.6f, 40, 2,
                    (r, a) -> argb(0.35f * on * (1 - (r - pr * 0.6f) / pr), 1, 0.08f, 0.2f));
        }
        if (e.burst) {
            float k = t - C_POP;
            if (k < 0.35f) {
                float fk = k / 0.35f;
                Vector3f c = new Vector3f(hit.x, 18, hit.z);
                disc(add, world, c, cam, 8 + 70 * vsm(fk), argb(1 - fk, 1, 0.95f, 0.92f));
                disc(add, world, c, cam, 12 + 50 * vsm(fk), argb((1 - fk) * 0.8f, 1, 0.15f, 0.25f));
            }
            shock(out, e, world, 0.9f, 44, 0.9f, 0xff2448, true);
            if (e.shockT > 0.12f && e.shockT < 1.3f) {
                float kk = (e.shockT - 0.12f) / 1.18f, a = 0.5f * (1 - kk) * (1 - kk);
                int sc = argb(a, 0.1f, 0.02f, 0.03f);
                ring(out.get(Layer.COLOR), floor(world, 0, 0.06f, 0, 1 + kk * 26), 0.7f, 1, 64, 1, (r, ang) -> sc);
            }
            // the scorch mark, with embers glowing in it
            float sa = 0.65f * (1 - clamp((t - (C_END - 1.3f)) / 1.3f, 0, 1));
            if (sa > 0.01f) {
                ring(out.get(Layer.COLOR), floor(world, 0, 0.045f, 0, 1), 0, 12, 40, 4,
                        (r, a) -> argb(sa * (1 - (float) Math.pow(r / 12, 2)) * (0.75f + 0.25f * sin(a * 7 + r)), 0.06f, 0.02f, 0.03f));
                ring(add, floor(world, 0, 0.07f, 0, 1), 0, 8, 32, 2, (r, a) -> argb(sa * 0.6f * (1 - r / 8) * (0.6f + 0.4f * sin(a * 5 + t * 3)), 1, 0.2f, 0.1f));
            }
        }
        // the dust
        List<CompanionModel.Quad> cubes = new ArrayList<>();
        for (Shard s : e.shards) {
            float k = s.age / s.life, sc = s.size * Math.min(1, Math.min(k * 10, (1 - k) * 2.5f));
            Vector3f wp = world.transformPosition(new Vector3f(s.p));
            AuraFx.cube(cubes, wp.x, wp.y, wp.z, sc / 16, sc / 16, sc / 16, s.rot.x, s.rot.y, 0, s.color);
        }
        copy(out.get(Layer.COLOR), cubes);
    }
}
