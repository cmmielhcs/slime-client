package net.slimeclient.cosmetic;

import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The Knight pack, 1:1 from the cosmetics preview page: the great helm (head slot), the longsword across the back
 * (wings slot) and the little war horse (pet). Solid flat-shaded boxes (Shapes) in page space (pixels, +y up, the
 * player faces +z). Independent of Minecraft's render API (identical in every mod project); keep in sync with
 * launcher/src/renderer/knightpack.js.
 */
public final class KnightPack {
    private KnightPack() {}

    static final int STEEL = 0xFFB4BCC8, STEEL_DARK = 0xFF6C7482, GOLD = 0xFFD9A23A, SLIT = 0xFF07080B, PLUME = 0xFFB3172B,
            PLUME_WHITE = 0xFFF2EFE8, GEM = 0xFFC4142A, LEATHER = 0xFF5A3218, LEATHER_DARK = 0xFF3A1E0C,
            COAT = 0xFFE6E1D6, MUZZLE = 0xFFB9B2A6, HAIR = 0xFF3B2C22, CLOTH = 0xFF8E1B26, CLOTH_BLUE = 0xFF1D3C8C;

    private static float sin(double a) {
        return (float) Math.sin(a);
    }

    // ------------------------------------------------------------------ helm
    /**
     * Pot helm of steel with an eye slit, a golden nose guard, breathing holes, gold trim and a red and white plume that
     * bobs while walking. {@code base}: the head group (page space, origin at the neck).
     */
    public static void helm(Shapes.Out o, Matrix4f base, float t, float walk, float phase) {
        o.col(STEEL);
        Shapes.part(o, base, 9.2f, 8.6f, 9.2f, 0, 4.1f, 0);
        o.col(STEEL_DARK);
        Shapes.part(o, base, 8.4f, 0.9f, 8.4f, 0, 8.85f, 0);
        o.col(STEEL);
        Shapes.part(o, base, 6.4f, 0.6f, 6.4f, 0, 9.6f, 0);
        o.col(GOLD);
        Shapes.part(o, base, 0.6f, 0.5f, 6.6f, 0, 10.1f, 0);
        Shapes.part(o, base, 9.5f, 0.7f, 9.5f, 0, 0.15f, 0);
        // face: brow plate, sunken eye slit, visor, golden nose guard
        o.col(SLIT);
        Shapes.part(o, base, 7.6f, 0.75f, 0.2f, 0, 5.0f, 4.62f);
        o.col(STEEL);
        Shapes.part(o, base, 8.8f, 1.6f, 0.3f, 0, 6.3f, 4.72f);
        o.col(GOLD);
        Shapes.part(o, base, 9.0f, 0.3f, 0.2f, 0, 7.15f, 4.8f);
        o.col(STEEL);
        Shapes.part(o, base, 8.8f, 4.0f, 0.3f, 0, 2.4f, 4.72f);
        o.col(GOLD);
        Shapes.part(o, base, 9.0f, 0.3f, 0.2f, 0, 4.45f, 4.8f);
        Shapes.part(o, base, 1.0f, 7.4f, 0.35f, 0, 4.3f, 4.95f);
        // breathing holes as a cross on both sides
        o.col(SLIT);
        for (int sg = -1; sg <= 1; sg += 2) {
            for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) {
                if (i != 0 && j != 0) continue;
                Shapes.part(o, base, 0.4f, 0.4f, 0.2f, sg * 2.6f + i * 0.7f, 2.3f + j * 0.7f, 4.88f);
            }
        }
        // rivets on visor and brow plate
        o.col(GOLD);
        for (int sg = -1; sg <= 1; sg += 2) for (float y : new float[]{0.9f, 3.8f, 5.9f, 6.7f}) Shapes.part(o, base, 0.35f, 0.35f, 0.3f, sg * 4.1f, y, 4.9f);
        for (int sg = -1; sg <= 1; sg += 2) {
            // side seams and the eye slit running round
            o.col(STEEL_DARK);
            Shapes.part(o, base, 0.15f, 8.2f, 0.25f, sg * 4.62f, 4.1f, 1.6f);
            o.col(SLIT);
            Shapes.part(o, base, 0.15f, 0.4f, 2.6f, sg * 4.62f, 5.0f, 3.2f);
            // rosette on the side
            o.col(GOLD);
            Shapes.part(o, base, 0.3f, 1.8f, 1.8f, sg * 4.68f, 4.6f, -0.6f, (float) Math.PI / 4, 0, 0);
            o.col(STEEL);
            Shapes.part(o, base, 0.36f, 0.9f, 0.9f, sg * 4.7f, 4.6f, -0.6f, (float) Math.PI / 4, 0, 0);
            o.col(GOLD);
            Shapes.part(o, base, 0.3f, 0.5f, 0.5f, sg * 4.65f, 2.0f, -3.2f);
            Shapes.part(o, base, 0.3f, 0.5f, 0.5f, sg * 4.65f, 7.2f, -3.2f);
        }
        // back: centre seam and a flared neck guard
        o.col(STEEL_DARK);
        Shapes.part(o, base, 0.5f, 8.0f, 0.2f, 0, 4.4f, -4.65f);
        o.col(STEEL);
        Shapes.part(o, base, 9.4f, 1.4f, 0.5f, 0, 0.2f, -4.9f, 0.35f, 0, 0);
        o.col(GOLD);
        Shapes.part(o, base, 9.5f, 0.3f, 0.55f, 0, -0.45f, -5.15f, 0.35f, 0, 0);
        // the plume in red and white
        Shapes.part(o, base, 1.2f, 0.8f, 1.2f, 0, 10.6f, 2.4f);
        float idle = 1 - walk;
        Matrix4f plume = new Matrix4f(base).translate(0, 10.7f, 2.4f).rotateX(0.06f * sin(2 * phase - 0.6f) * walk + 0.03f * sin(t * 1.5f) * idle - 0.05f * walk);
        for (int i = 0; i < 8; i++) {
            float u = i / 7f, y = 0.9f + sin(u * Math.PI) * 1.4f - u * 2.8f, z = -u * 7.8f;
            o.col(PLUME);
            Shapes.part(o, plume, 1.1f - u * 0.3f, 2.6f - u * 0.9f, 1.4f, 0, y, z, u * 0.7f, 0, 0);
            for (int sg = -1; sg <= 1; sg += 2) {
                o.col(i % 2 == 1 ? PLUME : PLUME_WHITE);
                Shapes.part(o, plume, 0.55f, 1.9f - u * 0.7f, 1.2f, sg * 0.6f, y - 0.35f, z - 0.2f, u * 0.7f, 0, sg * 0.18f);
            }
        }
    }

    // ------------------------------------------------------------------ shoulder plates
    /** A pauldron on one arm (knPads): a steel shell over shoulder and upper arm, two rails below it, gold edges. {@code sg}: -1 right, 1 left; {@code base}: the arm. */
    public static void pads(Shapes.Out o, Matrix4f base, int sg) {
        o.col(STEEL);
        Shapes.part(o, base, 4.9f, 0.9f, 5.2f, sg * 0.35f, 2.45f, 0);
        Shapes.part(o, base, 0.8f, 4.4f, 5.2f, sg * 2.45f, 0.6f, 0);
        Shapes.part(o, base, 1.3f, 1.3f, 5.2f, sg * 2.2f, 2.25f, 0, 0, 0, (float) Math.PI / 4);
        for (int fz = -1; fz <= 1; fz += 2) Shapes.part(o, base, 4.6f, 2.4f, 0.7f, sg * 0.4f, 1.7f, fz * 2.45f);
        o.col(GOLD);
        Shapes.part(o, base, 0.5f, 0.35f, 5.3f, sg * 0.6f, 2.95f, 0);
        Shapes.part(o, base, 0.95f, 0.32f, 5.3f, sg * 2.45f, -1.55f, 0);
        for (int fz = -1; fz <= 1; fz += 2) {
            Shapes.part(o, base, 4.7f, 0.3f, 0.8f, sg * 0.4f, 0.55f, fz * 2.45f);
            Shapes.part(o, base, 0.4f, 0.4f, 0.4f, sg * 2.9f, 1.6f, fz * 1.6f);
        }
        for (int i = 0; i < 2; i++) {
            float y = -2.25f - 1.2f * i, x = 2.35f - 0.12f * i;
            o.col(STEEL_DARK);
            Shapes.part(o, base, 0.7f, 1.1f, 4.9f - 0.4f * i, sg * x, y, 0);
            o.col(GOLD);
            Shapes.part(o, base, 0.8f, 0.22f, 5.0f - 0.4f * i, sg * x, y - 0.55f, 0);
        }
    }

    // ------------------------------------------------------------------ shield
    private static float[][] shieldLine;

    /** The outline of the heater shield (the page's path()): an arched top, straight sides, curving into a point. */
    private static float[][] shieldLine() {
        if (shieldLine != null) return shieldLine;
        List<float[]> p = new ArrayList<>();
        for (int i = 0; i <= 24; i++) {
            float s = i / 24f, u = 1 - s;
            p.add(new float[]{u * u * -6.6f + s * s * 6.6f, u * u * 8 + 2 * u * s * 9.4f + s * s * 8});
        }
        p.add(new float[]{6.6f, 2});
        curve(p, 6.6f, 2, 6.6f, -4.5f, 3.2f, -7.8f, 0, -9.6f);
        curve(p, 0, -9.6f, -3.2f, -7.8f, -6.6f, -4.5f, -6.6f, 2);
        return shieldLine = p.toArray(new float[0][]);
    }

    private static void curve(List<float[]> out, float ax, float ay, float bx, float by, float cx, float cy, float dx, float dy) {
        for (int i = 1; i <= 24; i++) {
            float s = i / 24f, u = 1 - s, a = u * u * u, b = 3 * u * u * s, c = 3 * u * s * s, d = s * s * s;
            out.add(new float[]{a * ax + b * bx + c * cx + d * dx, a * ay + b * by + c * cy + d * dy});
        }
    }

    private static float[] crestUV(float x, float y) {
        return new float[]{(x / 15 + 0.5f) * 256 / 512, (0.5f - y / 20) * 340 / 512};
    }

    /**
     * The knight's heater shield (buildShieldK) centred on its own origin, front +z: the quartered crest with cross,
     * crowns and stars, a steel rim, boss and gold ring, gold rivets, and a leather grip that reaches the hand.
     * Uses knightshield.png (512²: the crest in the corner, 256 × 340, the white block in the last 1/16).
     */
    public static List<CompanionModel.Quad> shield(Matrix4f m) {
        List<CompanionModel.Quad> out = new ArrayList<>(900);
        Shapes.Out o = new Shapes.Out(out);
        float[][] ol = shieldLine();
        int n = ol.length;
        float top = 1.65f, back = -0.05f, mid = 0.8f;
        float[][] front = new float[n + 2][], fuv = new float[n + 2][], rear = new float[n + 2][], ruv = new float[n + 2][];
        front[0] = new float[]{0, 0, top};
        rear[0] = new float[]{0, 0, back};
        fuv[0] = crestUV(0, 0);
        ruv[0] = fuv[0];
        for (int i = 0; i <= n; i++) {
            float[] p = ol[i % n];
            front[i + 1] = new float[]{p[0], p[1], top};
            rear[n + 1 - i] = new float[]{p[0], p[1], back};
            fuv[i + 1] = crestUV(p[0], p[1]);
            ruv[n + 1 - i] = fuv[i + 1];
        }
        o.col(0xFFFFFFFF);
        Shapes.fan(o, m, front, fuv);
        o.col(STEEL_DARK);
        Shapes.fan(o, m, rear, null);
        o.col(STEEL);
        for (int i = 0; i < n; i++) {
            float[] a = ol[i], b = ol[(i + 1) % n], na = outward(ol, i), nb = outward(ol, (i + 1) % n);
            float[] ao = {a[0] + na[0] * 0.55f, a[1] + na[1] * 0.55f, mid}, bo = {b[0] + nb[0] * 0.55f, b[1] + nb[1] * 0.55f, mid};
            Shapes.face2(o, m, new float[][]{{a[0], a[1], top}, {b[0], b[1], top}, bo, ao}, null);
            Shapes.face2(o, m, new float[][]{ao, bo, {b[0], b[1], back}, {a[0], a[1], back}}, null);
        }
        // boss and gold ring where the arms of the cross meet
        Shapes.knot(o, new Matrix4f(m).translate(0, 0.8f, 1.65f).scale(1.6f, 1.6f, 0.88f));
        o.col(GOLD);
        Shapes.ring(o, new Matrix4f(m).translate(0, 0.8f, 1.72f), 1.47f, 2.03f, 28);
        float[][] rivets = {{-5.4f, 7.9f}, {-2.7f, 8.5f}, {0, 8.7f}, {2.7f, 8.5f}, {5.4f, 7.9f}, {-6.4f, 4.5f}, {6.4f, 4.5f}, {-6.4f, 0.5f}, {6.4f, 0.5f},
                {-5.4f, -3.6f}, {5.4f, -3.6f}, {-3.4f, -6.6f}, {3.4f, -6.6f}, {0, -8.9f}};
        for (float[] r : rivets) Shapes.part(o, m, 0.5f, 0.5f, 0.4f, r[0] * 0.94f, r[1] * 0.94f, 1.62f);
        // the grip on the back: it reaches the hand, like the vanilla shield's handle
        o.col(LEATHER);
        for (int sg = -1; sg <= 1; sg += 2) Shapes.bone(o, Shapes.aim(m, new float[]{0, sg * 3.2f, back}, new float[]{0, sg * 3.2f, -6}, 0.9f));
        Shapes.bone(o, Shapes.aim(m, new float[]{0, 3.2f, -6}, new float[]{0, -3.2f, -6}, 1.1f));
        o.col(STEEL_DARK);
        for (int sg = -1; sg <= 1; sg += 2) {
            Shapes.knot(o, new Matrix4f(m).translate(0, sg * 3.2f, -6).scale(1.25f));
            Shapes.knot(o, new Matrix4f(m).translate(0, sg * 3.2f, -0.3f).scale(1.3f, 1.3f, 0.5f));
        }
        return out;
    }

    private static float[] outward(float[][] ol, int i) {
        float[] a = ol[(i - 1 + ol.length) % ol.length], b = ol[(i + 1) % ol.length];
        float dx = b[0] - a[0], dy = b[1] - a[1], l = (float) Math.hypot(dx, dy);
        return l == 0 ? new float[]{0, 0} : new float[]{-dy / l, dx / l};
    }

    // ------------------------------------------------------------------ sword
    /**
     * Longsword across the back, the grip over the right shoulder, the point toward the left hip: steel blade with a
     * dark fuller, golden guard, leather grip, golden pommel with a red stone, two leather straps. It swings with the
     * cape. {@code base}: the player group (page space); {@code cape}: a cape is worn (the sword then lies on it).
     */
    public static void sword(Shapes.Out o, Matrix4f base, float t, float walk, float phase, boolean cape) {
        float idle = 1 - walk;
        float capeRx = 0.06f + walk * (0.16f + 0.05f * sin(2 * phase - 0.8f)) + sin(t * 1.2f) * 0.02f * idle;
        Matrix4f pivot = new Matrix4f(base).translate(0, 24, -2).rotateX(capeRx * (cape ? 1 : 0.25f));
        swordModel(o, new Matrix4f(pivot).translate(-5.0f, -1.8f, cape ? -1.6f : -0.6f).rotateZ(0.6f));
    }

    /** The sword itself (knSword's children), the cross guard at the origin, the blade down -y. */
    public static void swordModel(Shapes.Out o, Matrix4f m) {
        o.col(STEEL);
        Shapes.part(o, m, 1.3f, 12, 0.45f, 0, -6.5f, 0);
        o.col(STEEL_DARK);
        Shapes.part(o, m, 0.4f, 10.5f, 0.5f, 0, -6.0f, 0);
        // the point: a flattened four-sided cone turned upside down
        o.col(STEEL);
        Shapes.cylinder(o, new Matrix4f(m).translate(0, -13.3f, 0).scale(1, 1, 0.35f).rotateX((float) Math.PI).translate(0, -0.8f, 0).scale(0.65f, 1.6f, 0.65f), 0, 1, 4);
        o.col(GOLD);
        Shapes.part(o, m, 4.0f, 0.8f, 1.0f, 0, 0, 0);
        Shapes.part(o, m, 0.9f, 0.9f, 1.1f, 2.1f, 0.25f, 0);
        Shapes.part(o, m, 0.9f, 0.9f, 1.1f, -2.1f, 0.25f, 0);
        o.col(LEATHER);
        Shapes.part(o, m, 0.8f, 3.4f, 0.8f, 0, 2.1f, 0);
        o.col(LEATHER_DARK);
        for (float y : new float[]{1.0f, 2.0f, 3.0f}) Shapes.part(o, m, 0.9f, 0.25f, 0.9f, 0, y, 0);
        o.col(GOLD);
        Shapes.part(o, m, 1.3f, 1.3f, 1.1f, 0, 4.3f, 0, 0, 0, (float) Math.PI / 4);
        o.col(GEM);
        Shapes.part(o, m, 0.55f, 0.55f, 1.25f, 0, 4.3f, 0, 0, 0, (float) Math.PI / 4);
        for (float y : new float[]{-3.2f, -9.6f}) {
            o.col(LEATHER);
            Shapes.part(o, m, 2.4f, 0.9f, 0.7f, 0, y, 0.1f);
            o.col(GOLD);
            Shapes.part(o, m, 0.7f, 0.7f, 0.8f, 0.8f, y, 0.1f);
        }
    }

    // ------------------------------------------------------------------ war horse
    /** One player's horse: where it is (page world, pixels) and its gait. */
    public static final class Horse {
        double x, z, rx, rz;
        float yaw, ph;
        boolean placed;
        long last;
    }

    private static final Map<Integer, Horse> HORSES = new HashMap<>();

    public static Horse horse(int seed) {
        if (HORSES.size() > 64) HORSES.clear();
        return HORSES.computeIfAbsent(seed, k -> new Horse());
    }

    /**
     * A small white war horse with a red caparison, gold trim and coat of arms, saddle, steel chanfron and red plume.
     * It walks behind the player on the left, trots along while you walk, falls back a little and catches up again;
     * standing, it ambles, looks around, swishes its tail and tosses its head now and then. Quads relative to the
     * player's feet (world blocks, +y up). {@code feet}: world blocks, {@code bodyYaw} degrees, {@code walk} 0..1.
     */
    public static List<CompanionModel.Quad> horse(Horse h, float t, double fx, double fy, double fz, float bodyYaw, float walk) {
        long now = System.nanoTime();
        float dt = h.last == 0 ? 0 : Math.min(0.05f, (now - h.last) / 1e9f);
        h.last = now;
        double ry = -Math.toRadians(bodyYaw), px = fx * 16, pz = fz * 16;
        float idle = 1 - walk;
        // follow: falls back a little when you set off, then catches up; ambles while you stand
        double lz = -6 - 4 * walk + sin(t * 0.37f) * 1.4f * idle, lx = 13 + sin(t * 0.23f) * 1.6f * idle;
        double c = Math.cos(ry), s = Math.sin(ry);
        double tx = px + lx * c + lz * s, tz = pz - lx * s + lz * c;
        if (!h.placed) {
            h.x = tx;
            h.z = tz;
            h.yaw = (float) ry;
            h.placed = true;
        }
        // jumping away (teleport, a new world): just be there
        if (Math.abs(h.x - tx) > 160 || Math.abs(h.z - tz) > 160) {
            h.x = tx;
            h.z = tz;
        }
        float k = Math.min(1, dt * 1.5f);
        h.x += (tx - h.x) * k;
        h.z += (tz - h.z) * k;
        // its own gait counts what it moves relative to the player (walking along is the player's walk)
        double nx = h.x - px, nz = h.z - pz;
        float spd = dt > 0 ? Math.min(20, (float) Math.hypot(nx - h.rx, nz - h.rz) / dt) : 0;
        h.rx = nx;
        h.rz = nz;
        float amp = Math.max(0, Math.min(1, walk + spd * 0.35f));
        h.ph += dt * (7.2f * walk + spd * 1.6f);
        float dy = (float) Math.atan2(Math.sin(ry - h.yaw), Math.cos(ry - h.yaw));
        h.yaw += dy * Math.min(1, dt * 3);

        List<CompanionModel.Quad> out = new ArrayList<>(900);
        Shapes.Out o = new Shapes.Out(out);
        Matrix4f pet = new Matrix4f().scale(1 / 16f).translate((float) nx, (float) (0), (float) nz).rotateY(h.yaw + 0.22f * sin(t * 0.23f + 1.0f) * idle);
        horseModel(o, pet, t, h.ph, amp, idle);
        return out;
    }

    /** A horse trotting on the spot (wardrobe icons, launcher cards): {@code m} maps its pixel space (+y up, hooves at 0, facing +z). */
    public static void horsePreview(float t, Matrix4f m, List<CompanionModel.Quad> out) {
        horseModel(new Shapes.Out(out), m, t, t * 7.2f, 0.6f, 0.4f);
    }

    /** The horse in its own frame {@code pet}: {@code ph} the gait phase, {@code amp} how much it trots, {@code idle} 0..1. */
    private static void horseModel(Shapes.Out o, Matrix4f pet, float t, float ph, float amp, float idle) {
        float sw = sin(ph);
        Matrix4f body = new Matrix4f(pet).translate(0, Math.abs(sw) * 0.5f * amp, 0).rotateX(sin(2 * ph) * 0.03f * amp);
        o.col(COAT);
        Shapes.part(o, body, 4.6f, 4.4f, 9.6f, 0, 9.2f, 0);
        o.col(CLOTH);
        Shapes.part(o, body, 5.3f, 4.4f, 10.3f, 0, 7.4f, 0);
        o.col(GOLD);
        Shapes.part(o, body, 5.4f, 0.5f, 10.4f, 0, 5.25f, 0);
        for (int sg = -1; sg <= 1; sg += 2) {
            o.col(CLOTH_BLUE);
            Shapes.part(o, body, 0.12f, 2.4f, 2.0f, sg * 2.7f, 7.8f, -0.6f);
            o.col(GOLD);
            Shapes.part(o, body, 0.14f, 1.9f, 0.35f, sg * 2.72f, 7.8f, -0.6f);
            Shapes.part(o, body, 0.14f, 0.35f, 1.4f, sg * 2.72f, 8.2f, -0.6f);
        }
        o.col(CLOTH_BLUE);
        Shapes.part(o, body, 4.9f, 0.3f, 4.4f, 0, 11.45f, 0.4f);
        o.col(LEATHER);
        Shapes.part(o, body, 4.0f, 0.9f, 3.6f, 0, 11.9f, 0.4f);
        Shapes.part(o, body, 3.4f, 1.0f, 0.6f, 0, 12.6f, -1.2f);
        Shapes.part(o, body, 1.6f, 1.0f, 0.6f, 0, 12.6f, 2.0f);
        float tc = (t % 7) / 7, toss = tc < 0.12f ? sin(tc / 0.12f * Math.PI) : 0;
        Matrix4f neck = new Matrix4f(body).translate(0, 10.6f, 4.0f).rotateX(0.5f + 0.08f * sin(2 * ph) * amp + 0.05f * sin(t * 0.9f) * idle - 0.35f * toss * idle);
        o.col(COAT);
        Shapes.part(o, neck, 2.6f, 6.4f, 3.0f, 0, 2.6f, 0);
        o.col(HAIR);
        Shapes.part(o, neck, 0.9f, 6.6f, 0.9f, 0, 2.9f, -1.7f);
        Matrix4f head = new Matrix4f(neck).translate(0, 5.6f, 0.2f).rotateXYZ(-0.1f + 0.15f * toss * idle, 0.35f * sin(t * 0.5f) * idle, 0);
        o.col(COAT);
        Shapes.part(o, head, 2.5f, 2.4f, 5.0f, 0, 0, 1.8f);
        o.col(MUZZLE);
        Shapes.part(o, head, 2.3f, 2.0f, 1.2f, 0, -0.15f, 4.0f);
        o.col(STEEL);
        Shapes.part(o, head, 2.7f, 0.5f, 4.0f, 0, 1.25f, 1.8f);
        o.col(GOLD);
        Shapes.part(o, head, 0.5f, 0.55f, 4.05f, 0, 1.3f, 1.8f);
        o.col(PLUME);
        Shapes.part(o, head, 0.6f, 2.2f, 0.6f, 0, 2.4f, 0.3f, -0.3f, 0, 0);
        for (int sg = -1; sg <= 1; sg += 2) {
            o.col(COAT);
            Shapes.part(o, head, 0.6f, 1.2f, 0.5f, sg * 0.8f, 1.8f, -0.2f);
            o.col(SLIT);
            Shapes.part(o, head, 0.1f, 0.5f, 0.5f, sg * 1.27f, 0.3f, 1.2f);
            o.col(LEATHER);
            Shapes.part(o, head, 0.1f, 0.35f, 3.6f, sg * 1.27f, -0.5f, 2.4f);
        }
        Matrix4f tail = new Matrix4f(body).translate(0, 10.6f, -4.8f).rotateXYZ(0.35f + 0.2f * amp + 0.05f * sin(t * 1.7f), 0, 0.25f * sin(t * 2.3f) * idle + 0.12f * sw * amp);
        o.col(HAIR);
        Shapes.part(o, tail, 1.1f, 5.5f, 1.0f, 0, -2.6f, -0.3f);
        float[][] legs = {{1.4f, 3.4f, 0}, {-1.4f, 3.4f, 1}, {1.4f, -3.4f, 1}, {-1.4f, -3.4f, 0}};
        for (float[] d : legs) {
            Matrix4f lg = new Matrix4f(pet).translate(d[0], 6.6f, d[1]).rotateX((d[2] > 0 ? -sw : sw) * 0.6f * amp);
            o.col(COAT);
            Shapes.part(o, lg, 1.4f, 6.0f, 1.4f, 0, -3.0f, 0);
            o.col(HAIR);
            Shapes.part(o, lg, 1.6f, 1.0f, 1.6f, 0, -6.1f, 0);
        }
    }
}
