package net.slimeclient.cosmetic;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

/**
 * Idle actions of the pack wings (Fallen Angel, Phoenix, Ice Dragon), 1:1 from the preview page (updateWingIdle): while
 * the player stands still, every few seconds the wings play a short action. Stretch: spread wide, hold, fold again.
 * Flaps: three strong beats. Shake: a quick shiver of the feathers or skin. Sigh: the wings sink slowly and rise
 * again. Walking breaks the action off softly. Independent of Minecraft's render API (identical in every mod project);
 * keep in sync with launcher/src/renderer/packfx.js.
 */
public final class WingIdle {
    /** What the action adds this frame. */
    public static final class Out {
        public float open, spread, flap, shiver, fan, burst, glow;
    }

    /** Nothing playing. */
    public static final Out NONE = new Out();

    private static final String[] ACTS = {"stretch", "flaps", "shake", "sigh"};
    private static final float[] DUR = {2.8f, 1.8f, 1.1f, 3.0f};

    private int act = -1, last = -1;
    private float u, cd = 2.5f;
    private long lastNanos;
    private final Random rnd;
    public final Out out = new Out();

    public WingIdle(long seed) {
        rnd = new Random(seed);
    }

    private static final Map<Integer, WingIdle> PLAYERS = new HashMap<>();

    public static WingIdle of(int seed) {
        if (PLAYERS.size() > 128) PLAYERS.clear();
        return PLAYERS.computeIfAbsent(seed, k -> new WingIdle(k));
    }

    private static float ease(float u) {
        u = Math.max(0, Math.min(1, u));
        return u * u * (3 - 2 * u);
    }

    private static float env(float u, float a, float b) {
        return ease(u / a) * ease((1 - u) / b);
    }

    /** Starts a given action now (the launcher's buttons; 0 stretch, 1 flaps, 2 shake, 3 sigh). */
    public void play(int i) {
        act = i;
        last = i;
        u = 0;
    }

    /** Advances by real time; {@code walk} 0..1, {@code allowed}: the wings are on and nothing else owns them. */
    public Out update(float t, float walk, boolean allowed) {
        long now = System.nanoTime();
        float dt = lastNanos == 0 ? 0 : Math.min(0.1f, (now - lastNanos) / 1e9f);
        lastNanos = now;
        return step(t, dt, walk, allowed);
    }

    public Out step(float t, float dt, float walk, boolean allowed) {
        Out o = out;
        o.open = o.spread = o.flap = o.shiver = o.fan = o.burst = o.glow = 0;
        float idle = 1 - walk;
        boolean ok = idle > 0.85f && allowed;
        if (act < 0) {
            if (ok) {
                cd -= dt;
                if (cd <= 0) {
                    int k = rnd.nextInt(ACTS.length);
                    if (k == last) k = (k + 1) % ACTS.length;
                    act = k;
                    last = k;
                    u = 0;
                }
            }
            return o;
        }
        u += dt / DUR[act] * (ok ? 1 : 3);
        if (u >= 1) {
            act = -1;
            cd = 3 + rnd.nextFloat() * 3.5f;
            return o;
        }
        float e;
        switch (act) {
            case 0 -> {
                e = env(u, 0.3f, 0.35f);
                o.open = -0.38f * e;
                o.spread = 0.32f * e;
                o.fan = 0.2f * e;
                o.flap = 0.025f * (float) Math.sin(u * 22) * e;
                o.burst = e > 0.85f ? 0.6f : 0;
                o.glow = e;
            }
            case 1 -> {
                e = env(u, 0.1f, 0.3f);
                float s = (float) Math.sin(u * Math.PI * 6);
                o.flap = 0.38f * s * e;
                o.open = -0.12f * e;
                o.fan = 0.08f * e;
                o.burst = e;
                o.glow = e * (0.5f + 0.5f * s);
            }
            case 2 -> {
                e = env(u, 0.15f, 0.3f);
                o.shiver = e;
                o.flap = 0.05f * (float) Math.sin(t * 38) * e;
                o.spread = 0.05f * e;
                o.burst = e * 0.7f;
                o.glow = e * 0.4f;
            }
            default -> {
                e = env(u, 0.4f, 0.4f);
                o.open = 0.14f * e;
                o.spread = -0.14f * e;
                o.fan = -0.08f * e;
            }
        }
        float k2 = Math.max(0, Math.min(1, (idle - 0.5f) * 2));
        o.open *= k2;
        o.spread *= k2;
        o.flap *= k2;
        o.shiver *= k2;
        o.fan *= k2;
        o.burst *= k2;
        o.glow *= k2;
        return o;
    }
}
