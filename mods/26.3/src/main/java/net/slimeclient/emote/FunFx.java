package net.slimeclient.emote;

import net.slimeclient.cosmetic.ApexData;
import net.slimeclient.cosmetic.ApexOut;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * The props and squashes of the funny emotes (2.18.2): the wooden chair you turn into, the anvil that flattens you, the
 * stars around your head. Boxes in page space (pixels, feet at 0, +y up, the player faces +z), drawn through ApexOut
 * with the plain white texture. Independent of Minecraft's render API (identical in every mod project).
 */
public final class FunFx {
    private FunFx() {}

    private static final float PI = (float) Math.PI;

    static float ease(float x) {
        x = Math.max(0, Math.min(1, x));
        return x * x * (3 - 2 * x);
    }

    static float back(float x) {
        x = Math.max(0, Math.min(1, x));
        float c1 = 1.70158f, c3 = c1 + 1;
        return 1 + c3 * (float) Math.pow(x - 1, 3) + c1 * (float) Math.pow(x - 1, 2);
    }

    /** A damped spring from {@code from} to 1 starting at 0. */
    static float spring(float t, float from) {
        if (t <= 0) return from;
        return 1 + (from - 1) * (float) Math.exp(-t * 5.5f) * (float) Math.cos(t * 17);
    }

    // ------------------------------------------------------------------ chair
    /** 0 the player, 1 the chair. */
    static float chair(float t) {
        return ease((t - 0.12f) / 0.28f);
    }

    // ------------------------------------------------------------------ pancake: the anvil falls, lands at 0.55 s, goes at 2.4 s
    static final float HIT = 0.55f, LIFT = 2.4f;

    /** How flat the player is: y scale. */
    static float flat(float t) {
        if (t < HIT) return 1;
        if (t < LIFT) return 1 + (0.16f - 1) * ease((t - HIT) / 0.05f);
        return spring(t - LIFT, 0.16f);
    }

    /**
     * How the whole player is scaled at {@code t} (x y z, around the feet), blended in by {@code k}. Emote.body applies
     * it, props() draws as if it was not there.
     */
    public static float[] scale(Emote e, float t, float k) {
        switch (e) {
            case CHAIR -> {
                float s = 1 - 0.995f * chair(t) * k;
                return new float[]{s, s, s};
            }
            case PANCAKE -> {
                float y = 1 + (flat(t) - 1) * k, xz = 1 + (1 / (float) Math.sqrt(Math.max(0.05f, y)) - 1) * 0.75f;
                return new float[]{xz, y, xz};
            }
            default -> {
                return null;
            }
        }
    }

    /** The props of a funny emote in the player's model space. */
    public static void props(ApexOut out, Emote e, float t, float k) {
        if (k <= 0.01f) return;
        // page pixels (feet at 0, +y up, front +z) → model space, with the emote's own scale taken out again
        Matrix4f base = new Matrix4f().scale(1 / 16f, -1 / 16f, -1 / 16f).translate(0, -24, 0);
        float[] s = scale(e, t, k);
        if (s != null) base.scale(1 / s[0], 1 / s[1], 1 / s[2]);
        switch (e) {
            case CHAIR -> chairProps(out, base, t, k);
            case PANCAKE -> anvilProps(out, base, t, k);
            case HEAD_POP -> {
                if (t > 1.75f) stars(out, base, t, 34, Math.min(1, (t - 1.75f) / 0.2f) * (1 - ease((t - 3.0f) / 0.3f)) * k);
            }
            default -> {}
        }
    }

    private static final int OAK = 0xFFB8945F, OAK_LIGHT = 0xFFC9A46B, OAK_DARK = 0xFF8F6E3F, OAK_LEG = 0xFF6B5133;

    private static void chairProps(ApexOut out, Matrix4f base, float t, float k) {
        float g = back(chair(t)) * k;
        if (g <= 0.01f) return;
        // the chair grows out of the poof, sways a little and blinks
        Matrix4f m = new Matrix4f(base).rotateZ((float) Math.sin(t * 2.6f) * 0.035f * g).scale(g, g * (1 + 0.025f * (float) Math.sin(t * 4.1f)), g);
        for (int i = 0; i < 3; i++) box(out, m, -4 + i * 4, 9, 0, 4, 2, 12, i % 2 == 0 ? OAK : OAK_LIGHT);
        for (int sx = -1; sx <= 1; sx += 2)
            for (int sz = -1; sz <= 1; sz += 2) box(out, m, sx * 5, 4, sz * 5, 2, 8, 2, OAK_LEG);
        // the backrest at the back (-z): two posts and three slats
        for (int sx = -1; sx <= 1; sx += 2) box(out, m, sx * 5, 17.5f, -5, 2, 15, 2, OAK_DARK);
        for (int i = 0; i < 3; i++) box(out, m, 0, 14.5f + i * 4, -5, 8, 2.4f, 1.4f, i % 2 == 0 ? OAK : OAK_LIGHT);
        // eyes on the top slat, looking ahead, blinking now and then
        float blink = (t % 3.4f) > 3.25f ? 0.15f : 1;
        for (int sx = -1; sx <= 1; sx += 2) {
            box(out, m, sx * 2.2f, 22.5f, -4.15f, 1.6f, 2.2f * blink, 0.3f, 0xFF15110E);
            if (blink > 0.5f) box(out, m, sx * 2.2f + 0.35f, 23.1f, -3.98f, 0.5f, 0.6f, 0.1f, 0xFFFFFFFF);
        }
        // a little red cushion
        box(out, m, 0, 10.4f, 0.5f, 10, 0.8f, 9, 0xFFB8323A);
    }

    private static final int IRON = 0xFF4A4A50, IRON_DARK = 0xFF2E2E33, IRON_LIGHT = 0xFF5E5E66;

    private static void anvilProps(ApexOut out, Matrix4f base, float t, float k) {
        float bottom;
        float size = k;
        if (t < HIT) {
            float f = t / HIT;
            bottom = 96 - (96 - 32) * f * f;
        } else {
            float flat = flat(Math.min(t, LIFT - 0.001f));
            bottom = 32 * flat;
            if (t >= LIFT) {
                // gone in a puff, up and away
                float g = (t - LIFT) / 0.18f;
                if (g >= 1) return;
                size *= 1 - g;
                bottom += g * 6;
            }
        }
        if (size <= 0.01f) return;
        Matrix4f m = new Matrix4f(base).translate(0, bottom, 0).rotateY(0.35f).scale(size);
        box(out, m, 0, 1.5f, 0, 12, 3, 8, IRON_DARK);
        box(out, m, 0, 5, 0, 6, 4, 5, IRON);
        box(out, m, 0, 9, 0, 13, 4, 8, IRON_LIGHT);
        box(out, m, 8, 9.5f, 0, 3, 3, 5, IRON);
        box(out, m, 10.5f, 10, 0, 2, 2, 3, IRON_LIGHT);
    }

    /** Dizzy stars circling at {@code y}. */
    private static void stars(ApexOut out, Matrix4f base, float t, float y, float a) {
        if (a <= 0.01f) return;
        for (int i = 0; i < 4; i++) {
            float ang = t * 4.2f + i * PI / 2;
            Matrix4f m = new Matrix4f(base).translate((float) Math.cos(ang) * 6.5f, y + (float) Math.sin(t * 6 + i) * 0.8f, (float) Math.sin(ang) * 6.5f)
                    .rotateY(t * 5 + i).scale(a);
            box(out, m, 0, 0, 0, 1.6f, 1.6f, 1.6f, 0xFFFFD84A);
            box(out, m, 0, 0, 0, 2.6f, 0.6f, 0.6f, 0xFFFFE98A);
            box(out, m, 0, 0, 0, 0.6f, 2.6f, 0.6f, 0xFFFFE98A);
        }
    }

    // ------------------------------------------------------------------ boxes
    private static final Vector3f P = new Vector3f();

    /** A box centred at x y z (page pixels) through {@code m}, lit, one colour. */
    static void box(ApexOut out, Matrix4f m, float x, float y, float z, float w, float h, float d, int col) {
        float a = w / 2, b = h / 2, c = d / 2;
        float[][] faces = {
                {a, -b, -c, a, b, -c, a, b, c, a, -b, c, 1, 0, 0},
                {-a, -b, c, -a, b, c, -a, b, -c, -a, -b, -c, -1, 0, 0},
                {-a, b, -c, -a, b, c, a, b, c, a, b, -c, 0, 1, 0},
                {-a, -b, c, -a, -b, -c, a, -b, -c, a, -b, c, 0, -1, 0},
                {a, -b, c, a, b, c, -a, b, c, -a, -b, c, 0, 0, 1},
                {-a, -b, -c, -a, b, -c, a, b, -c, a, -b, -c, 0, 0, -1}};
        float[] uv = {0, 0, 0, 1, 1, 1, 1, 0};
        for (float[] f : faces) {
            float[] xyz = new float[12];
            for (int i = 0; i < 4; i++) {
                m.transformPosition(P.set(x + f[i * 3], y + f[i * 3 + 1], z + f[i * 3 + 2]));
                xyz[i * 3] = P.x;
                xyz[i * 3 + 1] = P.y;
                xyz[i * 3 + 2] = P.z;
            }
            Vector3f n = m.transformDirection(new Vector3f(f[12], f[13], f[14]));
            if (n.lengthSquared() > 0) n.normalize();
            out.quad(ApexData.SOLID, -1, xyz, uv, col, n.x, n.y, n.z);
        }
    }
}
