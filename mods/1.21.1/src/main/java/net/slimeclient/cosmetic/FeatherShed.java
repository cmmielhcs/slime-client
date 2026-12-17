package net.slimeclient.cosmetic;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.joml.Matrix4f;

/**
 * Feathers coming loose from the AngelKit wings – the preview's spawn() / updateParticles(): Fallen Angel feathers
 * sink and drift backwards, Phoenix sparks rise, The Chosen One's golden feathers fall while sprinting. Simulated in
 * world space (blocks), so they stay behind; identical in every mod project.
 */
public final class FeatherShed {
    private static final int MAX = 80;

    private static final class P {
        double x, y, z, ground;
        float vx, vy, vz, rx, ry, rz, sx, sy, sz, age, life, size, ph, lx, lz;
    }

    private final List<P> list = new ArrayList<>();
    private final Random rnd = new Random();
    private float acc;

    public boolean isEmpty() {
        return list.isEmpty();
    }

    /**
     * @param fx, fy, fz the player's feet (blocks), {@code yaw} body yaw in degrees (Minecraft convention)
     * @param rate       feathers per second now (0 = none)
     */
    public void update(float dt, String set, AngelKit.WingState st, float t, float walk, double fx, double fy, double fz, float yaw, float rate) {
        acc += rate * dt;
        double r = Math.toRadians(yaw);
        // the preview's axes in the world: +x the player's left, +z forward
        float lx = (float) Math.cos(r), lz = (float) Math.sin(r), fwx = (float) -Math.sin(r), fwz = (float) Math.cos(r);
        float[] pt = new float[4];
        boolean rises = AngelKit.phoenixStyle(set);
        while (acc >= 1) {
            acc -= 1;
            if (list.size() >= MAX) continue;
            AngelKit.sheddingPoint(set, st, t, walk, rnd, pt);
            P p = new P();
            p.x = fx + (lx * pt[0] + fwx * pt[2]) / 16;
            p.y = fy + pt[1] / 16;
            p.z = fz + (lz * pt[0] + fwz * pt[2]) / 16;
            p.ground = fy;
            p.life = 2.4f + rnd.nextFloat() * 2.2f;
            p.size = 1.1f + rnd.nextFloat() * 1.1f;
            p.ph = rnd.nextFloat() * 6.28f;
            float vxl = pt[3] * (0.2f + rnd.nextFloat()), vy = rises ? 0.9f + rnd.nextFloat() * 1.8f : -(1.1f + rnd.nextFloat() * 2.0f);
            float vzf = -(0.5f + rnd.nextFloat() * 1.4f) - walk * (5 + rnd.nextFloat() * 5);
            p.vx = (lx * vxl + fwx * vzf) / 16;
            p.vy = vy / 16;
            p.vz = (lz * vxl + fwz * vzf) / 16;
            p.lx = lx;
            p.lz = lz;
            p.sx = (rnd.nextFloat() - 0.5f) * 3;
            p.sy = (rnd.nextFloat() - 0.5f) * 3;
            p.sz = (rnd.nextFloat() - 0.5f) * 3;
            p.rx = rnd.nextFloat() * 6.28f;
            p.ry = rnd.nextFloat() * 6.28f;
            p.rz = rnd.nextFloat() * 6.28f;
            list.add(p);
        }
        for (int i = list.size() - 1; i >= 0; i--) {
            P p = list.get(i);
            p.age += dt;
            float k = p.age / p.life;
            if (k >= 1 || p.y < p.ground + 0.15 / 16 || p.y > p.ground + 70 / 16.0) {
                list.remove(i);
                continue;
            }
            // a sideways sway, as in the preview
            float sway = (float) Math.sin(p.age * 2.2f + p.ph) * 0.9f / 16;
            p.x += (p.vx + p.lx * sway) * dt;
            p.y += p.vy * dt;
            p.z += (p.vz + p.lz * sway) * dt;
            p.rx += p.sx * dt;
            p.ry += p.sy * dt;
            p.rz += p.sz * dt;
        }
    }

    /** The feathers as quads relative to (ox, oy, oz), world-aligned (+y up), from the set's atlas particle region. */
    public List<CompanionModel.Quad> quads(double ox, double oy, double oz, boolean bright) {
        List<CompanionModel.Quad> out = new ArrayList<>(list.size());
        for (P p : list) {
            float k = p.age / p.life;
            float s = p.size * Math.min(1, Math.min(k * 6, (1 - k) * 3)) / 16;
            if (s <= 0) continue;
            Matrix4f m = new Matrix4f().translate((float) (p.x - ox), (float) (p.y - oy), (float) (p.z - oz)).rotateX(p.rx).rotateY(p.ry).rotateZ(p.rz).scale(s);
            AngelKit.plane(out, m, AngelKit.PARTICLE, 1, 2, bright, false);
        }
        return out;
    }

}
