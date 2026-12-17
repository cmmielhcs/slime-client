package net.slimeclient.cosmetic;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * The Fallen Angel's raven (ULTRA), 1:1 from the cosmetics preview page (ravenUpdate / rvKillStep): a black raven with
 * a blue sheen, pale glowing eyes and a small broken halo. It circles the player in wide arcs, flapping and gliding,
 * banks into its turns and leaves a trail of silver sparks and loose feathers; after a while it lands on the right
 * shoulder, folds its wings, looks around in jerks, tilts its head, caws and stretches, then takes off again.
 * On every kill it plays the "Soul Harvest": a ghostly enemy appears beside the player on a circle of light, the raven
 * caws, dives, circles it twice, closer and lower, strikes through it – the ghost shatters into shards, feathers and
 * sparks with a shock ring on the ground – and carries the soul orb that is left to the shoulder, where it swallows it:
 * its eyes and halo flare up.
 *
 * <p>Simulated per player in world space (page pixels: blocks × 16, +y up; the page's world axes are Minecraft's).
 * Independent of Minecraft's render API (identical in every mod project); keep in sync with renderer/worldpets.js.
 */
public final class RavenPet {
    private RavenPet() {}

    /** The player model is drawn at 15/16 of the page's size. */
    private static final float S = 0.9375f;
    private static final int FEATHER = 0xFF16171C, DARK = 0xFF2B2E38, BEAK = 0xFF34363D, GHOST = 0x9FB2FF, MARK = 0xB9C2FF;

    private static float clamp(float v, float a, float b) {
        return Math.max(a, Math.min(b, v));
    }

    private static float ease(float u) {
        u = clamp(u, 0, 1);
        return u * u * (3 - 2 * u);
    }

    private static float sin(double a) {
        return (float) Math.sin(a);
    }

    private static float cos(double a) {
        return (float) Math.cos(a);
    }

    private static final class Mote {
        double x, y, z;
        float vx, vy, vz, age, life;
        boolean light;
    }

    private static final class Feather {
        double x, y, z;
        float vx, vy, vz, sx, sy, sz, rx, ry, rz, age, life, size;
    }

    private static final class GhostPart {
        final float w, h, d, bx, by, bz;
        float x, y, z, vx, vy, vz, rx, ry, rz, spx, spy, spz, scale = 1;
        final boolean eye;

        GhostPart(float w, float h, float d, float x, float y, float z, boolean eye) {
            this.w = w;
            this.h = h;
            this.d = d;
            bx = x;
            by = y;
            bz = z;
            this.eye = eye;
        }
    }

    /** One player's raven. */
    public static final class State {
        String st = "fly";
        float tm = 9, u, orb, yaw, pitch, roll, fold, flap, look, lookGoal, lookT, tilt, caw, cawT = 2.5f, stretch, stretchT = 4;
        float moteAcc, featAcc, haloSpin, flapAmp, glow;
        double x, y, z, fx, fy, fz;
        boolean placed;
        long seenKill;
        // the kill
        float kt;
        boolean hit, flash;
        double kx, ky, kz, vx, vy, vz;
        float ghostYaw, ghostA, markA, markRot, shockT = -1;
        boolean ghost, orbOn;
        double ox, oy, oz;
        float orbSize, orbGlow, eyeA;
        final List<GhostPart> parts = new ArrayList<>();
        final List<Mote> motes = new ArrayList<>();
        final List<Feather> feathers = new ArrayList<>();
        final Random rnd = new Random();
        long last;
    }

    private static final Map<Integer, State> STATES = new HashMap<>();

    /** The raven of the player with this seed, created on first use. */
    public static State state(int seed) {
        if (STATES.size() > 64) STATES.clear();
        return STATES.computeIfAbsent(seed, k -> new State());
    }

    // ------------------------------------------------------------------ the player's frame
    private static double px, py, pz, ry;

    /** player.localToWorld for a point on the (15/16 scaled) player. */
    private static double[] local(double lx, double ly, double lz) {
        lx *= S;
        ly *= S;
        lz *= S;
        double c = Math.cos(ry), s = Math.sin(ry);
        return new double[]{px + lx * c + lz * s, py + ly, pz - lx * s + lz * c};
    }

    private static void flyTarget(double[] out, float a, float t) {
        out[0] = px + Math.sin(a) * 26;
        out[1] = py + 29 + Math.sin(a * 2) * 3.5 + Math.sin(t * 1.3) * 0.6;
        out[2] = pz + Math.cos(a) * 15 - 2;
    }

    private static double[] perch() {
        return local(-6.1, 26.3, 0.4);
    }

    // ------------------------------------------------------------------ simulation
    /**
     * Advances the raven. {@code feet}: the player's feet in world blocks, {@code bodyYaw} in degrees, {@code lastKill}:
     * System.currentTimeMillis() of the player's last kill (0 = none yet), {@code hidden}: the pet is off (it then
     * starts over from the sky next time).
     */
    public static void update(State s, float t, double fx, double fy, double fz, float bodyYaw, long lastKill, boolean hidden) {
        long now = System.nanoTime();
        float dt = s.last == 0 ? 0 : Math.min(0.05f, (now - s.last) / 1e9f);
        s.last = now;
        px = fx * 16;
        py = fy * 16;
        pz = fz * 16;
        ry = -Math.toRadians(bodyYaw);
        if (hidden) {
            s.placed = false;
            s.st = "fly";
            s.tm = 6;
            s.ghost = false;
            s.orbOn = false;
            s.motes.clear();
            s.feathers.clear();
            return;
        }
        if (!s.placed) {
            double[] p = new double[3];
            flyTarget(p, s.orb, t);
            s.x = p[0];
            s.y = p[1];
            s.z = p[2];
            s.placed = true;
            s.seenKill = lastKill;
        }
        // a new kill: the soul harvest (not while one is still running)
        if (lastKill != s.seenKill) {
            s.seenKill = lastKill;
            if (!"kill".equals(s.st) && System.currentTimeMillis() - lastKill < 3000) startKill(s);
        }
        double ox = s.x, oy = s.y, oz = s.z;
        float flapRate = 0, flapAmp = 0, foldGoal = 0;
        boolean perchLike = false;
        s.glow = 0;
        s.tm -= dt;
        if ("kill".equals(s.st)) {
            double[] to = new double[3];
            float[] kr = killStep(s, t, dt, to);
            if (kr == null) {
                killReset(s);
                s.st = "perch";
                s.tm = 4 + s.rnd.nextFloat() * 3;
                double[] p = perch();
                s.x = p[0];
                s.y = p[1];
                s.z = p[2];
            } else {
                s.x = to[0];
                s.y = to[1];
                s.z = to[2];
                flapRate = kr[0];
                flapAmp = kr[1];
                foldGoal = kr[2];
                perchLike = kr[3] > 0;
                s.glow = kr[4];
                s.lookGoal = 0;
                s.tilt = 0;
            }
        }
        if ("kill".equals(s.st)) {
            // handled above
        } else if ("fly".equals(s.st)) {
            s.orb += dt * 0.42f;
            double[] p = new double[3];
            flyTarget(p, s.orb, t);
            float k = Math.min(1, dt * 4);
            s.x += (p[0] - s.x) * k;
            s.y += (p[1] - s.y) * k;
            s.z += (p[2] - s.z) * k;
            // between flapping and gliding
            float glide = ease((sin(t * 0.7) + 0.3f) * 1.5f);
            flapRate = 11;
            flapAmp = 0.25f + 0.75f * glide;
            if (s.tm <= 0) {
                s.st = "land";
                s.u = 0;
                s.fx = s.x;
                s.fy = s.y;
                s.fz = s.z;
            }
        } else if ("land".equals(s.st)) {
            s.u += dt / 2.2f;
            double[] p = perch();
            float e = ease(s.u);
            s.x = s.fx + (p[0] - s.fx) * e;
            s.y = s.fy + (p[1] - s.fy) * e + sin(Math.PI * clamp(s.u, 0, 1)) * 5;
            s.z = s.fz + (p[2] - s.fz) * e;
            flapRate = s.u > 0.7f ? 16 : 10;
            flapAmp = s.u > 0.7f ? 1.0f : 0.6f;
            foldGoal = s.u > 0.92f ? 1 : 0;
            if (s.u >= 1) {
                s.st = "perch";
                s.tm = 7 + s.rnd.nextFloat() * 4;
                for (int i = 0; i < 5; i++) spawnFeather(s, true);
            }
        } else if ("perch".equals(s.st)) {
            double[] p = perch();
            s.x = p[0];
            s.y = p[1];
            s.z = p[2];
            foldGoal = 1 - s.stretch * 0.75f;
            // jerky looking around, head tilted
            s.lookT -= dt;
            if (s.lookT <= 0) {
                s.lookT = 0.5f + s.rnd.nextFloat() * 1.4f;
                s.lookGoal = (s.rnd.nextFloat() - 0.5f) * 2.0f;
                s.tilt = (s.rnd.nextFloat() - 0.5f) * 0.7f;
            }
            // caw
            s.cawT -= dt;
            if (s.cawT <= 0) {
                s.cawT = 2.6f + s.rnd.nextFloat() * 2.5f;
                s.caw = 0.55f;
                for (int i = 0; i < 3; i++) spawnMote(s);
            }
            // stretch the wings
            s.stretchT -= dt;
            if (s.stretchT <= 0) {
                s.stretchT = 5 + s.rnd.nextFloat() * 3;
                s.stretch = 1;
            }
            s.stretch = Math.max(0, s.stretch - dt * 0.9f);
            flapRate = s.stretch > 0 ? 6 : 0;
            flapAmp = s.stretch * 0.7f;
            if (s.tm <= 0) {
                s.st = "takeoff";
                s.u = 0;
                s.fx = s.x;
                s.fy = s.y;
                s.fz = s.z;
                s.orb = (float) -Math.PI / 2;
                for (int i = 0; i < 4; i++) spawnFeather(s, true);
            }
        } else {
            s.u += dt / 1.5f;
            double[] p = new double[3];
            flyTarget(p, s.orb, t);
            float e = ease(s.u);
            s.x = s.fx + (p[0] - s.fx) * e;
            s.y = s.fy + (p[1] - s.fy) * e + sin(Math.PI * clamp(s.u, 0, 1)) * 6;
            s.z = s.fz + (p[2] - s.fz) * e;
            flapRate = 17;
            flapAmp = 1.0f;
            foldGoal = 0;
            if (s.u >= 1) {
                s.st = "fly";
                s.tm = 11 + s.rnd.nextFloat() * 6;
            }
        }
        if ("perch".equals(s.st)) perchLike = true;
        s.fold += (foldGoal - s.fold) * Math.min(1, dt * 7);
        s.flap += dt * flapRate;
        s.flapAmp = flapAmp;
        // facing: along the flight while flying, like the player on the shoulder
        float idt = 1 / Math.max(dt, 0.001f);
        float vx = (float) (s.x - ox) * idt, vy = (float) (s.y - oy) * idt, vz = (float) (s.z - oz) * idt;
        float hs = (float) Math.sqrt(vx * vx + vz * vz), yawGoal, pitchGoal = 0, rollGoal = 0;
        if (perchLike || hs < 0.6f) yawGoal = perchLike ? (float) ry + 0.15f : s.yaw;
        else {
            yawGoal = (float) Math.atan2(vx, vz);
            pitchGoal = -(float) Math.atan2(vy, hs) * 0.6f;
        }
        float dy = (float) Math.atan2(Math.sin(yawGoal - s.yaw), Math.cos(yawGoal - s.yaw));
        s.yaw += dy * Math.min(1, dt * 5);
        if (!"perch".equals(s.st)) rollGoal = clamp(-dy * 1.6f, -0.7f, 0.7f);
        s.pitch += (pitchGoal - s.pitch) * Math.min(1, dt * 5);
        s.roll += (rollGoal - s.roll) * Math.min(1, dt * 4);
        s.look += (s.lookGoal * ("perch".equals(s.st) ? 1 : 0.2f) - s.look) * Math.min(1, dt * 14);
        s.caw = Math.max(0, s.caw - dt);
        s.haloSpin += dt * (1.4f + s.glow * 9);
        // the trail
        boolean flying = !perchLike;
        s.moteAcc += dt * (flying ? ("kill".equals(s.st) ? 40 : 22) : 0);
        while (s.moteAcc >= 1) {
            s.moteAcc -= 1;
            spawnMote(s);
        }
        s.featAcc += dt * (flying ? 1.4f : 0.15f);
        while (s.featAcc >= 1) {
            s.featAcc -= 1;
            spawnFeather(s, false);
        }
        for (int i = s.motes.size() - 1; i >= 0; i--) {
            Mote m = s.motes.get(i);
            m.age += dt;
            if (m.age >= m.life) {
                s.motes.remove(i);
                continue;
            }
            m.x += m.vx * dt;
            m.y += m.vy * dt;
            m.z += m.vz * dt;
        }
        for (int i = s.feathers.size() - 1; i >= 0; i--) {
            Feather f = s.feathers.get(i);
            f.age += dt;
            if (f.age >= f.life || f.y < py + 0.15) {
                s.feathers.remove(i);
                continue;
            }
            f.vy -= dt * 1.6f;
            float k = 1 - dt * 1.2f;
            f.vx *= k;
            f.vy *= k;
            f.vz *= k;
            f.x += (f.vx + sin(f.age * 2.6) * 0.7f) * dt;
            f.y += f.vy * dt;
            f.z += f.vz * dt;
            f.rx += f.sx * dt;
            f.ry += f.sy * dt;
            f.rz += f.sz * dt;
        }
    }

    /** The raven's own frame (page world): position, then Euler YXZ (pitch, yaw, roll). */
    private static Matrix4f body(State s, double bob) {
        return new Matrix4f().translate((float) (s.x - px), (float) (s.y + bob - py), (float) (s.z - pz)).rotateY(s.yaw).rotateX(s.pitch).rotateZ(s.roll);
    }

    private static void spawnMote(State s) {
        if (s.motes.size() >= 30) return;
        Vector3f p = body(s, 0).transformPosition(new Vector3f((s.rnd.nextFloat() - 0.5f) * 1.2f, (s.rnd.nextFloat() - 0.5f), -2.6f - s.rnd.nextFloat()));
        Mote m = new Mote();
        m.x = p.x + px;
        m.y = p.y + py;
        m.z = p.z + pz;
        m.vx = (s.rnd.nextFloat() - 0.5f) * 0.8f;
        m.vy = -0.4f - s.rnd.nextFloat() * 0.8f;
        m.vz = (s.rnd.nextFloat() - 0.5f) * 0.8f;
        m.life = 0.7f + s.rnd.nextFloat() * 0.6f;
        m.light = s.motes.size() % 3 == 0;
        s.motes.add(m);
    }

    private static void spawnFeather(State s, boolean burst) {
        if (s.feathers.size() >= 14) return;
        Vector3f p = body(s, 0).transformPosition(new Vector3f((s.rnd.nextFloat() - 0.5f) * (burst ? 6 : 2), (s.rnd.nextFloat() - 0.5f) * 1.2f, (s.rnd.nextFloat() - 0.5f) * 2));
        Feather f = new Feather();
        f.x = p.x + px;
        f.y = p.y + py;
        f.z = p.z + pz;
        f.vx = (s.rnd.nextFloat() - 0.5f) * (burst ? 5 : 1.2f);
        f.vy = burst ? 1 + s.rnd.nextFloat() * 2.5f : -(0.8f + s.rnd.nextFloat() * 1.2f);
        f.vz = (s.rnd.nextFloat() - 0.5f) * (burst ? 5 : 1.2f);
        f.sx = (s.rnd.nextFloat() - 0.5f) * 4;
        f.sy = (s.rnd.nextFloat() - 0.5f) * 4;
        f.sz = (s.rnd.nextFloat() - 0.5f) * 4;
        f.rx = s.rnd.nextFloat() * 6.28f;
        f.ry = s.rnd.nextFloat() * 6.28f;
        f.rz = s.rnd.nextFloat() * 6.28f;
        f.life = 1.8f + s.rnd.nextFloat() * 1.4f;
        f.size = 0.6f + s.rnd.nextFloat() * 0.5f;
        s.feathers.add(f);
    }

    // ------------------------------------------------------------------ the soul harvest
    private static void startKill(State s) {
        s.st = "kill";
        s.kt = 0;
        s.hit = false;
        s.flash = false;
        s.kx = s.x;
        s.ky = s.y;
        s.kz = s.z;
        double[] v = local(15, 0, 7);
        s.vx = v[0];
        s.vy = py;
        s.vz = v[2];
        s.ghostYaw = (float) (ry - Math.PI / 2 - 0.4);
        s.ghost = true;
        s.parts.clear();
        float[][] d = {{8, 8, 8, 0, 28, 0}, {8, 12, 4, 0, 18, 0}, {4, 12, 4, -6, 18, 0}, {4, 12, 4, 6, 18, 0}, {4, 12, 4, -2, 6, 0}, {4, 12, 4, 2, 6, 0}};
        for (float[] p : d) s.parts.add(new GhostPart(p[0], p[1], p[2], p[3], p[4], p[5], false));
        for (int sg = -1; sg <= 1; sg += 2) s.parts.add(new GhostPart(1.4f, 0.9f, 0.3f, sg * 2, 28.5f, 4.1f, true));
        for (GhostPart p : s.parts) {
            p.x = p.bx;
            p.y = p.by;
            p.z = p.bz;
        }
        s.caw = 0.55f;
        s.shockT = -1;
        s.orbOn = false;
    }

    private static void killReset(State s) {
        s.ghost = false;
        s.orbOn = false;
        s.shockT = -1;
        s.glow = 0;
    }

    /** {flapRate, flapAmp, fold, perch, glow} and the target in {@code out}, or null when the kill is over. */
    private static float[] killStep(State s, float t, float dt, double[] out) {
        float k = s.kt += dt, u;
        float[] res = {12, 0.9f, 0, 0, 0};
        double Vx = s.vx, Vy = s.vy, Vz = s.vz;
        float gA = clamp(k / 0.5f, 0, 1) * (s.hit ? 0 : 1);
        if (k < 0.45f) {
            out[0] = s.kx;
            out[1] = s.ky + k * 4;
            out[2] = s.kz;
        } else if (k < 1.2f) {
            u = ease((k - 0.45f) / 0.75f);
            double ax = Vx + 5.5, ay = Vy + 22, az = Vz, bx = s.kx, by = s.ky + 1.8, bz = s.kz;
            out[0] = ax + (bx - ax) * (1 - u);
            out[1] = ay + (by - ay) * (1 - u);
            out[2] = az + (bz - az) * (1 - u);
            res[0] = 8;
            res[1] = 0.4f;
        } else if (k < 2.6f) {
            u = (k - 1.2f) / 1.4f;
            float a = u * (float) Math.PI * 4, r = 5.5f - 1.5f * u;
            out[0] = Vx + cos(a) * r;
            out[1] = Vy + 22 - 8 * u;
            out[2] = Vz + sin(a) * r;
            res[0] = 16;
            res[1] = 1;
        } else if (k < 3.3f) {
            u = ease((k - 2.6f) / 0.25f);
            out[0] = Vx + 4 * (1 - u);
            out[1] = Vy + 14 - 1.5f * u + (k > 2.85f ? sin((k - 2.85f) * 9) * 0.4f : 0);
            out[2] = Vz;
            res[0] = 15;
            res[1] = 0.9f;
            if (!s.hit && k >= 2.75f) {
                s.hit = true;
                for (int i = 0; i < 10; i++) spawnFeather(s, true);
                for (int i = 0; i < 12; i++) spawnMote(s);
                s.shockT = 0;
                for (GhostPart p : s.parts) {
                    p.vx = p.bx * 0.9f + (s.rnd.nextFloat() - 0.5f) * 6;
                    p.vy = 4 + s.rnd.nextFloat() * 7;
                    p.vz = (s.rnd.nextFloat() - 0.5f) * 8;
                    p.spx = (s.rnd.nextFloat() - 0.5f) * 8;
                    p.spy = (s.rnd.nextFloat() - 0.5f) * 8;
                    p.spz = (s.rnd.nextFloat() - 0.5f) * 8;
                }
                s.orbOn = true;
                s.ox = Vx;
                s.oy = Vy + 12;
                s.oz = Vz;
                s.caw = 0.55f;
            }
        } else if (k < 4.6f) {
            u = ease((k - 3.3f) / 1.3f);
            double[] p = perch();
            double ax = Vx, ay = Vy + 12.5, az = Vz;
            out[0] = ax + (p[0] - ax) * u;
            out[1] = ay + (p[1] - ay) * u + sin(Math.PI * clamp((k - 3.3f) / 1.3f, 0, 1)) * 5;
            out[2] = az + (p[2] - az) * u;
            res[0] = u > 0.75f ? 16 : 11;
            res[2] = u > 0.95f ? 1 : 0;
        } else if (k < 5.6f) {
            double[] p = perch();
            out[0] = p[0];
            out[1] = p[1];
            out[2] = p[2];
            res[2] = 1;
            res[3] = 1;
            res[0] = 0;
            res[1] = 0;
        } else {
            return null;
        }
        // the ghost: fades in, trembles while circled, shatters on the hit
        if (!s.hit) {
            s.ghostA = 0.42f * gA * (0.85f + 0.15f * sin(t * 9));
            float shake = k > 1.2f ? (k - 1.2f) * 0.25f : 0;
            for (GhostPart p : s.parts) {
                p.x = p.bx + (s.rnd.nextFloat() - 0.5f) * shake;
                p.y = p.by + (s.rnd.nextFloat() - 0.5f) * shake;
                p.z = p.bz;
            }
            s.markA = 0.5f * gA;
            s.markRot = t * 1.5f;
            s.eyeA = gA;
        } else {
            float f = clamp(1 - (k - 2.75f) / 1.1f, 0, 1);
            s.ghostA = 0.42f * f;
            for (GhostPart p : s.parts) {
                p.vy -= dt * 14;
                p.x += p.vx * dt;
                p.y += p.vy * dt;
                p.z += p.vz * dt;
                p.rx += p.spx * dt;
                p.ry += p.spy * dt;
                p.rz += p.spz * dt;
                p.scale *= 1 - dt * 0.9f;
            }
            s.markA = 0.5f * f;
            s.eyeA = f;
            if (f <= 0) s.ghost = false;
        }
        if (s.shockT >= 0) {
            s.shockT += dt;
            if (s.shockT > 0.9f) s.shockT = -1;
        }
        // the soul orb: rises, is grabbed, carried to the shoulder and swallowed
        if (s.orbOn) {
            // its beak: rvHead.localToWorld(0, 0.1, 3.6)
            Matrix4f head = headMatrix(s, 0, out);
            Vector3f beak = head.transformPosition(new Vector3f(0, 0.1f, 3.6f));
            double bx = beak.x + px, by = beak.y + py, bz = beak.z + pz;
            float grab = clamp((k - 2.85f) / 0.3f, 0, 1);
            if (k < 2.85f) s.oy += dt * 3;
            else {
                float f = grab < 1 ? grab * 0.5f : 1;
                s.ox += (bx - s.ox) * f;
                s.oy += (by - s.oy) * f;
                s.oz += (bz - s.oz) * f;
            }
            s.orbSize = k < 4.6f ? 0.8f + 0.15f * sin(t * 12) : Math.max(0, 0.8f * (1 - (k - 4.6f) / 0.35f));
            s.orbGlow = 0.25f + 0.15f * sin(t * 9);
            if (k > 4.95f) s.orbOn = false;
        }
        // swallowed: eyes and halo flare up
        float fl = k > 4.6f ? sin(clamp((k - 4.6f) / 1.0f, 0, 1) * Math.PI) : 0;
        if (fl > 0.9f && !s.flash) {
            s.flash = true;
            for (int i = 0; i < 10; i++) spawnMote(s);
            s.caw = 0.55f;
        }
        if (k < 4.6f) s.flash = false;
        res[4] = fl;
        return res;
    }

    // ------------------------------------------------------------------ the model
    /** rvHead's matrix (page world relative to the player's feet) for a raven at {@code at}. */
    private static Matrix4f headMatrix(State s, double bob, double[] at) {
        boolean perch = "perch".equals(s.st);
        Matrix4f m = new Matrix4f().translate((float) (at[0] - px), (float) (at[1] + bob - py), (float) (at[2] - pz))
                .rotateY(s.yaw).rotateX(s.pitch).rotateZ(s.roll);
        float cawOpen = s.caw > 0 ? sin(s.caw / 0.55f * Math.PI) : 0;
        m.translate(0, perch ? Math.max(0, sin(System.nanoTime() / 1e9 * 1.8)) * 0.08f : 0, 0).rotateX(perch ? -0.12f + 0.1f * cawOpen : 0);
        return m.translate(0, 1.0f, 2.6f).rotateXYZ(-0.3f * cawOpen + (perch ? 0 : 0.15f), s.look, perch ? s.tilt : 0);
    }

    /**
     * The raven, its trail and the kill effects as quads relative to {@code (ox, oy, oz)} (the player's feet, world
     * blocks, +y up). {@code tex}: the texture holds the Fallen Angel atlas (halo ring, feather particle) with the white block.
     */
    public static void quads(State s, float t, double ox, double oy, double oz, List<CompanionModel.Quad> solid, List<CompanionModel.Quad> glow) {
        if (!s.placed) return;
        Matrix4f world = new Matrix4f().scale(1 / 16f).translate((float) (px - ox * 16), (float) (py - oy * 16), (float) (pz - oz * 16));
        double bob = "fly".equals(s.st) ? -sin(s.flap) * 0.35f * s.flapAmp : 0;
        Matrix4f raven = new Matrix4f(world).translate((float) (s.x - px), (float) (s.y + bob - py), (float) (s.z - pz))
                .rotateY(s.yaw).rotateX(s.pitch).rotateZ(s.roll);
        model(s, t, raven, solid, glow);
        effects(s, t, world, solid, glow);
    }

    /** A raven flying on the spot (wardrobe icons, launcher cards): {@code m} maps its pixel space (+y up, facing +z). */
    public static void preview(float t, Matrix4f m, List<CompanionModel.Quad> out) {
        State s = new State();
        s.flap = t * 11;
        s.flapAmp = 0.25f + 0.75f * ease((sin(t * 0.7) + 0.3f) * 1.5f);
        s.haloSpin = t * 1.4f;
        s.look = 0;
        model(s, t, new Matrix4f(m).translate(0, -sin(s.flap) * 0.35f * s.flapAmp, 0), out, out);
    }

    /** The bird itself in its own frame {@code raven} (page pixels, +y up, facing +z). */
    private static void model(State s, float t, Matrix4f raven, List<CompanionModel.Quad> solid, List<CompanionModel.Quad> glow) {
        Shapes.Out o = new Shapes.Out(solid);
        boolean perch = "perch".equals(s.st);
        float cawOpen = s.caw > 0 ? sin(s.caw / 0.55f * Math.PI) : 0;
        Matrix4f body = new Matrix4f(raven).translate(0, perch ? Math.max(0, sin(t * 1.8)) * 0.08f : 0, 0).rotateX(perch ? -0.12f + 0.1f * cawOpen : 0);
        o.col(FEATHER);
        Shapes.part(o, body, 2.4f, 2.4f, 4.0f, 0, 0, 0);
        o.col(DARK);
        Shapes.part(o, body, 2.0f, 1.4f, 1.6f, 0, -0.6f, 1.5f);
        o.col(FEATHER);
        Shapes.part(o, body, 2.1f, 2.1f, 1.2f, 0, 0.5f, 2.0f);
        o.col(BEAK);
        for (int sg = -1; sg <= 1; sg += 2) {
            Shapes.part(o, body, 0.3f, 1.2f, 0.3f, sg * 0.6f, -1.7f, 0.3f);
            Shapes.part(o, body, 0.45f, 0.2f, 1.0f, sg * 0.6f, -2.3f, 0.6f);
        }
        // head, beak, jaw, eyes, halo
        Matrix4f head = new Matrix4f(body).translate(0, 1.0f, 2.6f).rotateXYZ(-0.3f * cawOpen + (perch ? 0 : 0.15f), s.look, perch ? s.tilt : 0);
        o.col(FEATHER);
        Shapes.part(o, head, 2.0f, 2.0f, 2.0f, 0, 0.2f, 0.4f);
        Shapes.part(o, head, 1.2f, 0.5f, 1.0f, 0, 1.3f, 0.0f);
        o.col(BEAK);
        Shapes.part(o, head, 0.7f, 0.55f, 1.6f, 0, 0.25f, 2.1f);
        Shapes.part(o, head, 0.5f, 0.4f, 0.5f, 0, 0.05f, 2.95f);
        Shapes.part(o, new Matrix4f(head).translate(0, -0.05f, 1.4f).rotateX(0.55f * cawOpen), 0.6f, 0.3f, 1.3f, 0, -0.1f, 0.65f);
        float eye = 1 + s.glow * 1.2f;
        int eyeCol = s.glow > 0 ? Shapes.rgb(((int) ((0.7f + 0.3f * s.glow) * 255) << 16) | ((int) ((0.85f + 0.15f * s.glow) * 255) << 8) | 255)
                : Shapes.rgb(Shapes.shade(0xFFDFE8FF, 0.82f + 0.18f * sin(t * 3.1)) & 0xFFFFFF);
        Shapes.Out g = new Shapes.Out(glow);
        g.col(eyeCol, true);
        for (int sg = -1; sg <= 1; sg += 2) Shapes.part(g, head, 0.12f, 0.42f * eye, 0.42f * eye, sg * 1.01f, 0.55f, 0.9f);
        Matrix4f halo = new Matrix4f(head).translate(0, 2.3f + sin(t * 2.2) * 0.15f, 0.3f).rotateX(0.25f).rotateY(s.haloSpin).scale(1 + s.glow * 0.6f);
        List<CompanionModel.Quad> ringQ = new ArrayList<>();
        FeatherPack.Node ring = new FeatherPack.Node();
        int n = 10;
        float R = 1.3f;
        for (int i = 0; i < n; i++) {
            if (i == 2 || i == 6) continue;
            float a = (float) (i / (double) n * Math.PI * 2);
            ring.add(FeatherPack.Node.mesh(3, (float) (2 * Math.PI * R / n) * (i == 3 ? 0.55f : 1), 0.28f, 0.3f, FeatherPack.RING)
                    .at(cos(a) * R, (i % 3 - 1) * 0.06f, sin(a) * R).rot(0, -(a + (float) Math.PI / 2), 0));
        }
        FeatherPack.emit(ring, halo, ringQ, 0xFFFFFFFF, s.glow > 0.2f);
        solid.addAll(ringQ);
        // tail
        Matrix4f tail = new Matrix4f(body).translate(0, 0.2f, -2.0f).rotateX((perch ? 0.35f : 0.05f) + sin(s.flap - 1.0f) * 0.12f * s.flapAmp + 0.05f * cawOpen);
        for (int k = -1; k <= 1; k++) {
            o.col(k != 0 ? FEATHER : DARK);
            Shapes.part(o, new Matrix4f(tail).rotateY(k * 0.28f), 0.9f, 0.2f, 3.0f, 0, 0, -1.4f);
        }
        // wings: beat (z), folded back (y)
        for (int sg = -1; sg <= 1; sg += 2) {
            float f = s.fold, flapA = sin(s.flap) * 0.95f * s.flapAmp;
            Matrix4f w = new Matrix4f(body).translate(sg * 1.2f, 0.7f, 0.3f)
                    .rotateXYZ(0, sg * (float) Math.PI / 2 * f * 0.92f, sg * (flapA * (1 - f * 0.6f) + 0.08f * (1 - f)) - sg * 0.22f * f);
            o.col(FEATHER);
            Shapes.part(o, w, 2.4f, 0.3f, 2.6f, sg * 1.2f, 0, -0.3f);
            o.col(DARK);
            Shapes.part(o, w, 2.2f, 0.34f, 0.9f, sg * 1.1f, 0.02f, 0.75f);
            Matrix4f ow = new Matrix4f(w).translate(sg * 2.4f, 0.18f * f, 0).rotateXYZ(0, -sg * 2.7f * f, sg * sin(s.flap - 0.7f) * 0.55f * s.flapAmp * (1 - f));
            o.col(FEATHER);
            Shapes.part(o, ow, 2.0f, 0.25f, 2.2f, sg * 1.0f, 0, -0.5f);
            for (int j = 0; j < 4; j++) {
                o.col(j % 2 == 1 ? DARK : FEATHER);
                Shapes.part(o, new Matrix4f(ow).translate(sg * (1.2f + j * 0.3f), 0, -0.9f).rotateY(-sg * (0.1f + j * 0.22f)), 0.5f, 0.18f, 2.6f, 0, 0, -1.2f);
            }
        }
    }

    /** The trail and the kill: sparks, feathers, ghost, circle of light, shock ring, soul orb ({@code world}: page world). */
    private static void effects(State s, float t, Matrix4f world, List<CompanionModel.Quad> solid, List<CompanionModel.Quad> glow) {
        Shapes.Out g = new Shapes.Out(glow);
        // trail: silver sparks and loose feathers
        for (Mote m : s.motes) {
            float k = m.age / m.life, sc = Math.min(1, Math.min(k * 8, (1 - k) * 2.2f));
            g.col(m.light ? 0xFFEEF1FF : 0xFFC9CDD9, true);
            Shapes.box(g, new Matrix4f(world).translate((float) (m.x - px), (float) (m.y - py), (float) (m.z - pz)).rotateXYZ(t * 3, t * 2, 0).scale(sc), 0.4f, 0.4f, 0.4f);
        }
        List<CompanionModel.Quad> fq = new ArrayList<>();
        for (Feather f : s.feathers) {
            float k = f.age / f.life, sc = f.size * Math.min(1, Math.min(k * 6, (1 - k) * 3));
            FeatherPack.Node nd = FeatherPack.Node.mesh(2, 1, 2, 0, FeatherPack.PARTICLE).at((float) (f.x - px), (float) (f.y - py), (float) (f.z - pz)).rot(f.rx, f.ry, f.rz);
            nd.sx = nd.sy = nd.sz = sc;
            FeatherPack.emit(nd, world, fq, 0xFFFFFFFF, false);
        }
        solid.addAll(fq);
        // the kill: ghost, circle of light, shock ring, soul orb
        if (s.ghost) {
            Matrix4f gm = new Matrix4f(world).translate((float) (s.vx - px), (float) (s.vy - py), (float) (s.vz - pz)).rotateY(s.ghostYaw).scale(S);
            for (GhostPart p : s.parts) {
                if (p.eye) g.col(Shapes.alpha(0xE8F0FF, s.eyeA), true);
                else g.col(Shapes.alpha(GHOST, s.ghostA), true);
                Shapes.box(g, new Matrix4f(gm).translate(p.x, p.y, p.z).rotateXYZ(p.rx, p.ry, p.rz).scale(p.scale), p.w, p.h, p.d);
            }
            g.col(Shapes.alpha(MARK, s.markA), true);
            Shapes.ring(g, new Matrix4f(world).translate((float) (s.vx - px), 0.07f, (float) (s.vz - pz)).rotateX((float) -Math.PI / 2).rotateZ(s.markRot), 5.5f, 6.5f, 48);
        }
        if (s.shockT >= 0) {
            g.col(Shapes.alpha(0xDFE6FF, Math.max(0, 0.8f * (1 - s.shockT / 0.9f))), true);
            Shapes.ring(g, new Matrix4f(world).translate((float) (s.vx - px), 0.08f, (float) (s.vz - pz)).rotateX((float) -Math.PI / 2).scale(2 + s.shockT * 26), 0.85f, 1, 64);
        }
        if (s.orbOn && s.orbSize > 0.001f) {
            Matrix4f om = new Matrix4f(world).translate((float) (s.ox - px), (float) (s.oy - py), (float) (s.oz - pz)).scale(s.orbSize);
            g.col(0xFFEAF2FF, true);
            Shapes.sphere(g, om, 12, 8);
            g.col(Shapes.alpha(0x7FA8FF, s.orbGlow), true);
            Shapes.sphere(g, new Matrix4f(om).scale(2.2f), 12, 8);
        }
    }
}
