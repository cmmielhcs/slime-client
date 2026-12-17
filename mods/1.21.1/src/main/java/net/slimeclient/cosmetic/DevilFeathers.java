package net.slimeclient.cosmetic;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Black feathers shed by the ULTRA "Abyssal Devil" wings while sprinting. Pure simulation, independent of
 * Minecraft's render API (identical in every mod project): feathers live in world space, so they stay
 * behind as the player runs, and tumble down like falling leaves while they fade out.
 */
public final class DevilFeathers {
    private static final float TAU = (float) (Math.PI * 2);
    private static final int MAX = 90;

    private static final class Feather {
        double x, y, z;
        float vx, vy, vz, age, life, size, yaw, spin, phase, sway;
    }

    /** Dev UI test only: shed feathers without sprinting, so a screenshot of a hovering player shows them. */
    public static boolean forceEmit;

    private final List<Feather> list = new ArrayList<>();
    private final Random rnd = new Random();
    private float spawn;

    public boolean isEmpty() {
        return list.isEmpty();
    }

    /**
     * @param px player feet position, {@code bodyYaw} in degrees (Minecraft convention), {@code emit} while sprinting
     * @param scale wing scale (mini wings shed smaller feathers closer to the body)
     * @param rate feathers per second while emitting
     * @param mvx the player's speed in blocks per second – new feathers keep part of it, so they trail behind instead of vanishing
     */
    public void update(float dt, double px, double py, double pz, float bodyYaw, boolean emit, float scale, float mvx, float mvz, float rate) {
        if (emit) {
            spawn += dt * rate;
            float yaw = (float) Math.toRadians(bodyYaw);
            float fx = (float) -Math.sin(yaw), fz = (float) Math.cos(yaw); // forward
            float rx = -fz, rz = fx;                                      // the player's right
            while (spawn >= 1 && list.size() < MAX) {
                spawn -= 1;
                Feather f = new Feather();
                // from the outer half of the wings, so they don't vanish inside them
                float side = rnd.nextBoolean() ? 1 : -1, out = (0.55f + rnd.nextFloat() * 0.85f) * scale;
                boolean lower = rnd.nextFloat() < 0.4f;
                float up = lower ? 0.75f + rnd.nextFloat() * 0.35f : 1.15f + rnd.nextFloat() * 0.55f * scale;
                f.x = px + rx * side * out - fx * 0.5f;
                f.y = py + up;
                f.z = pz + rz * side * out - fz * 0.5f;
                // thrown back out of the wing and a little outward and up, then the air takes them
                float back = 0.8f + rnd.nextFloat() * 0.9f;
                f.vx = mvx * 0.7f - fx * back + rx * side * (0.3f + rnd.nextFloat() * 0.5f) + (rnd.nextFloat() - 0.5f) * 0.4f;
                f.vy = 0.15f + rnd.nextFloat() * 0.45f;
                f.vz = mvz * 0.7f - fz * back + rz * side * (0.3f + rnd.nextFloat() * 0.5f) + (rnd.nextFloat() - 0.5f) * 0.4f;
                f.life = 1.6f + rnd.nextFloat() * 1.1f;
                f.size = (0.22f + rnd.nextFloat() * 0.15f) * (0.6f + 0.4f * scale);
                f.yaw = rnd.nextFloat() * TAU;
                f.spin = (rnd.nextFloat() - 0.5f) * 5f;
                f.phase = rnd.nextFloat() * TAU;
                f.sway = 2.2f + rnd.nextFloat() * 1.8f;
                list.add(f);
            }
        } else {
            spawn = 0;
        }
        float drag = (float) Math.exp(-dt * 2.2f);
        for (int i = list.size() - 1; i >= 0; i--) {
            Feather f = list.get(i);
            f.age += dt;
            if (f.age >= f.life) {
                list.remove(i);
                continue;
            }
            f.vx *= drag;
            f.vz *= drag;
            // falls slowly, swinging from side to side like a leaf
            f.vy = f.vy * drag - 0.55f * dt;
            f.vy = Math.max(f.vy, -0.45f);
            f.phase += dt * f.sway;
            float swing = (float) Math.cos(f.phase) * 0.35f;
            f.x += (f.vx + swing * (float) Math.cos(f.yaw)) * dt;
            f.y += f.vy * dt;
            f.z += (f.vz + swing * (float) Math.sin(f.yaw)) * dt;
            f.yaw += f.spin * dt;
        }
    }

    /** Quads relative to the given render origin, in a world-aligned frame (+y up). */
    public List<CompanionModel.Quad> quads(double ox, double oy, double oz) {
        List<CompanionModel.Quad> out = new ArrayList<>(list.size());
        for (Feather f : list) {
            float cx = (float) (f.x - ox), cy = (float) (f.y - oy), cz = (float) (f.z - oz);
            // orientation: tilted by the leaf swing around its own width axis, turned by yaw
            float tilt = 0.25f + (float) Math.sin(f.phase) * 0.9f;
            float cyaw = (float) Math.cos(f.yaw), syaw = (float) Math.sin(f.yaw);
            float wx = cyaw * f.size * 0.42f, wz = syaw * f.size * 0.42f;                 // width (along yaw)
            float ly = (float) Math.cos(tilt) * f.size, lh = (float) Math.sin(tilt) * f.size; // length
            float lx = -syaw * lh, lz = cyaw * lh;
            float a = Math.min(1, f.age * 8) * Math.min(1, (f.life - f.age) / 0.6f);
            CompanionModel.Quad q = new CompanionModel.Quad();
            put(q, 0, cx - wx - lx / 2, cy - ly / 2, cz - wz - lz / 2, 0, 1);
            put(q, 1, cx + wx - lx / 2, cy - ly / 2, cz + wz - lz / 2, 1, 1);
            put(q, 2, cx + wx + lx / 2, cy + ly / 2, cz + wz + lz / 2, 1, 0);
            put(q, 3, cx - wx + lx / 2, cy + ly / 2, cz - wz + lz / 2, 0, 0);
            q.color = ((int) (a * 255) << 24) | 0xFFFFFF;
            q.nx = 0;
            q.ny = 1;
            q.nz = 0;
            out.add(q);
        }
        return out;
    }

    private static void put(CompanionModel.Quad q, int k, float x, float y, float z, float u, float v) {
        q.pos[k * 3] = x;
        q.pos[k * 3 + 1] = y;
        q.pos[k * 3 + 2] = z;
        q.uv[k * 2] = u;
        q.uv[k * 2 + 1] = v;
    }
}
