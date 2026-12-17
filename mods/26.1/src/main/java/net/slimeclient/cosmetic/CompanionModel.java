package net.slimeclient.cosmetic;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * The companion models – a slime, dragons, a phoenix, an astral wisp and a black hole – built as
 * textured quads from boxes, planes, spheres and rings, animated by time. Pure maths (JOML only), so
 * the same file works on every Minecraft version and in the preview renderer. Units are pixels, Y up,
 * the companion faces -Z; {@link #build} returns the quads already scaled to blocks and flipped into
 * Minecraft's Y-down model space.
 *
 * <p>Texture atlas (128x128, 32 px cells): 0 main, 1 secondary, 2 accent, 3 eyes, 4 wing membrane,
 * 5 white (tinted particles), 6 alt, 7 dark; the bottom half is a ring strip (u = angle, v = radius).
 */
public final class CompanionModel {
    /** One textured quad: 4 corners (x, y, z), their UVs, an ARGB tint, full-bright flag and normal. */
    public static final class Quad {
        public final float[] pos = new float[12];
        public final float[] uv = new float[8];
        public int color = 0xFFFFFFFF;
        public boolean bright;
        public float nx, ny = 1, nz;
    }

    /** Where the companion goes: on (or hovering just above) the shoulder, or flying beside the head. */
    public static boolean onShoulder(String kind) {
        return "slime".equals(kind) || "gem".equals(kind) || "slots".equals(kind) || "lollipop".equals(kind)
                || "penguin".equals(kind) || "mushroom".equals(kind) || "duck".equals(kind) || "cactus".equals(kind);
    }

    /** Pets that move around in the world on their own (RavenPet, KnightPack.horse) instead of riding on the body. */
    public static boolean inWorld(String kind) {
        return "raven".equals(kind) || "horse".equals(kind) || "capri".equals(kind);
    }

    /**
     * When each player's slot machine (or raven) last reacted to a kill (System.currentTimeMillis, keyed by the player's companion
     * seed), set on every kill; the model pulls the lever, spins the reels and sprays coins for a moment after it.
     */
    private static final java.util.Map<Integer, Long> SPINS = new java.util.concurrent.ConcurrentHashMap<>();

    public static void jackpot(java.util.UUID player) {
        SPINS.put(player.hashCode(), System.currentTimeMillis());
    }

    /** System.currentTimeMillis() of the player's last kill (0 = none). */
    public static long lastKill(int seed) {
        return SPINS.getOrDefault(seed, 0L);
    }

    /** Sideways distance from the body centre, in pixels. */
    public static float sideOffset(String kind) {
        return switch (kind) {
            case "slime" -> 6f;
            case "gem", "slots", "lollipop", "penguin", "mushroom", "duck", "cactus" -> 6.5f;
            case "blackhole" -> 25f;
            default -> 16f;
        };
    }

    private static final float TAU = (float) (Math.PI * 2);
    private final List<Quad> quads = new ArrayList<>();
    private final Deque<Matrix4f> stack = new ArrayDeque<>();
    private Matrix4f m = new Matrix4f();
    private final float t, move;
    private final boolean flying;
    private final int seed;

    private CompanionModel(float t, float move, boolean flying, int seed) {
        this.t = t;
        this.move = move;
        this.flying = flying;
        this.seed = seed;
    }

    /**
     * @param t      seconds (any running clock)
     * @param move   eased walking speed 0..1
     * @param flying the owner is flying or gliding (wings beat faster)
     * @param seed   per-player number so two players' companions don't move in sync
     */
    public static List<Quad> build(String kind, float t, float move, boolean flying, int seed) {
        CompanionModel c = new CompanionModel(t + (seed & 1023) * 0.37f, move, flying, seed);
        c.m.scale(1 / 16f, -1 / 16f, 1 / 16f); // pixels -> blocks, Y up -> Minecraft's Y down
        switch (kind) {
            case "slime" -> c.slime();
            case "dragon" -> c.dragon();
            case "phoenix" -> c.phoenix();
            case "wisp" -> c.wisp();
            case "blackhole" -> c.blackHole();
            case "gem" -> c.gem();
            case "lollipop" -> c.lollipop();
            case "slots" -> {
                long at = SPINS.getOrDefault(seed, 0L);
                c.slots(at == 0 ? 99 : (System.currentTimeMillis() - at) / 1000f);
            }
            case "triangle" -> c.trinity();
            case "robot" -> c.robot();
            case "barrel" -> c.barrel();
            case "imp" -> c.imp();
            case "jelly" -> c.jelly();
            case "ufo" -> c.ufo();
            case "fox" -> c.fox();
            case "owl" -> c.owl();
            case "penguin" -> c.penguin();
            case "mushroom" -> c.mushroom();
            case "duck" -> c.duck();
            case "cactus" -> c.cactus();
            // the world pets on the spot (wardrobe icons); in game they move around on their own (inWorld)
            case "raven" -> RavenPet.preview(c.t, new Matrix4f(c.m).scale(1, 1, -1).translate(0, -2, 0), c.quads);
            case "capri" -> CapriPet.preview(c.t, new Matrix4f(c.m).scale(1, 1, -1), c.quads);
            case "horse" -> KnightPack.horsePreview(c.t, new Matrix4f(c.m).scale(1, 1, -1).translate(0, -7, 0), c.quads);
            default -> {}
        }
        return c.quads;
    }

    // ------------------------------------------------------------------ models
    // Apex Pass pets (2.18): the Mini-Bot (Tech), the Acid Barrel and the Demon Spirit. Same code in companion.js.
    // Atlas cells: 0 main, 1 secondary, 2 accent, 3 eyes, 4 glow, 5 white, 6 alt, 7 dark.

    /** Mini-Bot: a little robot hovering on a jet of light, looking around, waving now and then, antenna blinking. */
    private void robot() {
        float bob = (float) Math.sin(t * 2.4f) * 1.1f, wave = (float) Math.max(0, Math.sin(t * 0.55f)), waving = wave > 0.93f ? 1 : 0;
        push();
        scale(0.8f);
        m.translate(0, bob, 0);
        m.rotateY(rad((float) Math.sin(t * 0.6f) * 20));
        // jet under the feet
        float jet = 0.8f + 0.2f * (float) Math.sin(t * 30);
        box(0, -3.6f - jet, 0, 1.6f, 1.6f * jet, 1.6f, 4, 0xC0FFFFFF, true);
        // legs and feet
        for (int s = -1; s <= 1; s += 2) {
            push();
            m.translate(s * 1.1f, -0.6f, 0);
            m.rotateX(rad((float) Math.sin(t * 2.4f + s) * 8));
            box(0, -1.2f, 0, 1.0f, 2.4f, 1.0f, 7, 0xFFFFFFFF, false);
            box(0, -2.6f, -0.3f, 1.4f, 0.6f, 1.8f, 1, 0xFFFFFFFF, false);
            pop();
        }
        // body with a glowing chest light
        box(0, 1.6f, 0, 4.4f, 4.0f, 3.2f, 0, 0xFFFFFFFF, false);
        box(0, 1.8f, -1.65f, 1.6f, 1.4f, 0.2f, 4, 0xFFFFFFFF, true);
        box(0, 3.8f, 0, 4.8f, 0.5f, 3.6f, 7, 0xFFFFFFFF, false);
        // arms; the right one waves
        for (int s = -1; s <= 1; s += 2) {
            push();
            m.translate(s * 2.7f, 3.0f, 0);
            float up = s > 0 ? waving * (150 + (float) Math.sin(t * 14) * 20) : 0;
            m.rotateZ(rad(s * (8 + up)));
            m.rotateX(rad((float) Math.sin(t * 2.4f - s) * 10));
            box(0, -1.4f, 0, 0.9f, 2.8f, 0.9f, 1, 0xFFFFFFFF, false);
            box(0, -3.0f, 0, 1.2f, 0.8f, 1.2f, 7, 0xFFFFFFFF, false);
            pop();
        }
        // head: a screen face with two glowing eyes, looking around
        push();
        m.translate(0, 4.2f, 0);
        m.rotateY(rad((float) Math.sin(t * 0.9f) * 30));
        box(0, 1.9f, 0, 4.6f, 3.6f, 3.6f, 0, 0xFFFFFFFF, false);
        box(0, 1.9f, -1.85f, 3.8f, 2.6f, 0.2f, 7, 0xFFFFFFFF, false);
        float blink = (t % 3.7f) < 0.12f ? 0.2f : 1;
        box(-0.9f, 2.0f, -1.98f, 0.9f, 0.9f * blink, 0.1f, 3, 0xFFFFFFFF, true);
        box(0.9f, 2.0f, -1.98f, 0.9f, 0.9f * blink, 0.1f, 3, 0xFFFFFFFF, true);
        // ear bolts and the antenna with a blinking tip
        box(-2.45f, 1.9f, 0, 0.4f, 1.2f, 1.2f, 2, 0xFFFFFFFF, true);
        box(2.45f, 1.9f, 0, 0.4f, 1.2f, 1.2f, 2, 0xFFFFFFFF, true);
        box(0.8f, 4.3f, 0.6f, 0.3f, 1.6f, 0.3f, 7, 0xFFFFFFFF, false);
        boolean on = (t * 1.6f) % 1 < 0.5f;
        box(0.8f, 5.3f, 0.6f, 0.7f, 0.7f, 0.7f, on ? 6 : 7, 0xFFFFFFFF, on);
        pop();
        pop();
    }

    /** Acid Barrel: a little hazard barrel on stubby legs, hopping along, acid sloshing on top with two eyes in it. */
    private void barrel() {
        float cycle = (t * 0.9f) % 1f, hop = cycle < 0.5f ? (float) Math.sin(cycle / 0.5f * Math.PI) * 2.6f : 0;
        float squash = cycle >= 0.5f ? 1 - 0.12f * (float) Math.sin((cycle - 0.5f) / 0.5f * Math.PI) : 1;
        push();
        scale(0.8f);
        m.rotateY(rad((float) Math.sin(t * 0.7f) * 16));
        m.translate(0, hop - 1.5f, 0);
        for (int s = -1; s <= 1; s += 2) box(s * 1.3f, -0.6f, 0, 1.0f, 1.4f, 1.2f, 7, 0xFFFFFFFF, false);
        m.scale(1 / (float) Math.sqrt(squash), squash, 1 / (float) Math.sqrt(squash));
        // the barrel: body, hazard band and rims, as an octagon of boxes so it reads round
        for (int i = 0; i < 4; i++) {
            push();
            m.rotateY(rad(i * 45));
            box(0, 3.4f, 0, 5.2f, 6.4f, 2.2f, 0, 0xFFFFFFFF, false);
            box(0, 3.4f, 0, 5.4f, 1.6f, 2.3f, 6, 0xFFFFFFFF, false);
            box(0, 0.4f, 0, 5.5f, 0.5f, 2.3f, 1, 0xFFFFFFFF, false);
            box(0, 6.4f, 0, 5.5f, 0.5f, 2.3f, 1, 0xFFFFFFFF, false);
            pop();
        }
        // acid surface, sloshing, with eyes peeking out of it
        float slosh = (float) Math.sin(t * 3) * 0.25f;
        box(0, 6.6f + slosh, 0, 4.6f, 0.4f, 4.6f, 4, 0xFFFFFFFF, true);
        box(-0.9f, 7.2f + slosh, -0.6f, 1.0f, 1.0f, 1.0f, 3, 0xFFFFFFFF, true);
        box(0.9f, 7.2f + slosh, -0.6f, 1.0f, 1.0f, 1.0f, 3, 0xFFFFFFFF, true);
        // bubbles popping up
        for (int k = 0; k < 4; k++) {
            float f = (t * 0.8f + k * 0.27f) % 1f, a = k * 2.3f;
            float sz = 0.5f * (1 - f) + 0.2f;
            box((float) Math.cos(a) * 1.4f, 7.0f + f * 3.5f, (float) Math.sin(a) * 1.4f, sz, sz, sz, 4, 0xFFFFFFFF, true);
        }
        pop();
    }

    /** Demon Spirit: a small horned spirit floating beside you, its wispy tail flowing behind, eyes and embers glowing. */
    private void imp() {
        push();
        scale(0.85f);
        m.translate(0, (float) Math.sin(t * 2.0f) * 1.3f, 0);
        m.rotateY(rad((float) Math.sin(t * 0.5f) * 18));
        // body tapering into a tail
        box(0, 1.8f, 0, 3.6f, 3.4f, 3.0f, 0, 0xFFFFFFFF, false);
        push();
        m.translate(0, 0.2f, 0.6f);
        for (int i = 0; i < 5; i++) {
            m.rotateX(rad(18 + (float) Math.sin(t * 3 - i * 0.8f) * 10));
            m.rotateY(rad((float) Math.sin(t * 2.2f - i * 0.7f) * 12));
            float w = 2.8f - i * 0.5f;
            box(0, -0.8f, 0, w, 1.6f, w * 0.85f, i < 3 ? 0 : 1, 0xFFFFFFFF, false);
            m.translate(0, -1.5f, 0);
        }
        box(0, -0.4f, 0, 1.2f, 1.2f, 0.3f, 2, 0xFFFFFFFF, true); // the spade tip
        pop();
        // little arms with claws
        for (int s = -1; s <= 1; s += 2) {
            push();
            m.translate(s * 2.0f, 2.4f, 0);
            m.rotateZ(rad(s * (25 + (float) Math.sin(t * 2.6f + s) * 12)));
            box(0, -1.0f, 0, 0.8f, 2.0f, 0.8f, 6, 0xFFFFFFFF, false);
            box(0, -2.2f, -0.2f, 1.0f, 0.5f, 1.0f, 7, 0xFFFFFFFF, false);
            pop();
        }
        // head, eyes, horns
        push();
        m.translate(0, 3.6f, 0);
        m.rotateX(rad((float) Math.sin(t * 1.3f) * 6));
        box(0, 1.8f, 0, 3.8f, 3.4f, 3.4f, 6, 0xFFFFFFFF, false);
        box(-0.85f, 2.1f, -1.75f, 0.9f, 0.6f, 0.1f, 3, 0xFFFFFFFF, true);
        box(0.85f, 2.1f, -1.75f, 0.9f, 0.6f, 0.1f, 3, 0xFFFFFFFF, true);
        box(0, 0.8f, -1.75f, 1.6f, 0.3f, 0.1f, 2, 0xFFFFFFFF, true);
        for (int s = -1; s <= 1; s += 2) {
            push();
            m.translate(s * 1.3f, 3.4f, 0);
            m.rotateZ(rad(s * -25));
            box(0, 0.6f, 0, 0.8f, 1.4f, 0.8f, 7, 0xFFFFFFFF, false);
            m.translate(0, 1.3f, 0.2f);
            m.rotateZ(rad(s * 30));
            box(0, 0.5f, 0, 0.5f, 1.1f, 0.5f, 2, 0xFFFFFFFF, true);
            pop();
        }
        pop();
        // embers rising around it
        for (int k = 0; k < 5; k++) {
            float f = (t * 0.5f + k * 0.2f) % 1f, a = k * 2.4f + t;
            float sz = 0.45f * (1 - f) + 0.15f;
            box((float) Math.cos(a) * 3.2f, f * 7, (float) Math.sin(a) * 3.2f, sz, sz, sz, 4, 0xFFFFFFFF, true);
        }
        pop();
    }

    private void slime() {
        float cycle = (t * 0.85f) % 1f;
        float hop = 0, squash = 1;
        if (cycle < 0.62f) {
            float k = cycle / 0.62f;
            hop = (float) Math.sin(k * Math.PI) * 3.4f;
            squash = 1 + 0.12f * (float) Math.sin(k * Math.PI * 2) * (1 - k);
        } else {
            float k = (cycle - 0.62f) / 0.38f;
            squash = 1 - 0.24f * (float) Math.sin(k * Math.PI);
        }
        float wide = (float) (1 / Math.sqrt(squash));
        push();
        scale(0.9f);
        m.rotateY(rad((float) Math.sin(t * 0.7f) * 18));
        m.translate(0, hop, 0);
        m.scale(wide, squash, wide);
        box(0, 2.2f, 0, 3.4f, 3.4f, 3.4f, 1, 0xFFFFFFFF, false);   // inner core
        box(-1.3f, 3.8f, -3.05f, 1.1f, 1.2f, 0.2f, 3, 0xFFFFFFFF, false);
        box(1.3f, 3.8f, -3.05f, 1.1f, 1.2f, 0.2f, 3, 0xFFFFFFFF, false);
        box(0.7f, 1.9f, -3.05f, 0.9f, 0.5f, 0.2f, 7, 0xFFFFFFFF, false);
        box(0, 3, 0, 6, 6, 6, 0, 0xFFFFFFFF, false);                // translucent outer jelly
        pop();
    }

    private void dragon() {
      float beat = flying ? 9.5f : 5.5f + move * 2, flapAmp = flying ? 44 : 30;
      push(); scale(0.78f);
      m.translate(0, (float) Math.sin(t * 2.2f) * 1.3f, 0);
      m.rotateX(rad((float) Math.sin(t * 2.2f + 0.8f) * 4));
      // torso: chest, body and haunches, narrower toward the tail
      box(0, 0.2f, -1.6f, 4.6f, 3.8f, 3.6f, 0, 0xffffffff, false);
      box(0, 0, 1.2f, 4.2f, 3.4f, 3.4f, 0, 0xffffffff, false);
      box(0, -0.1f, 3.4f, 3.4f, 2.9f, 2.2f, 0, 0xffffffff, false);
      // belly plates
      for (int i = 0; i < 4; i++) box(0, -1.8f, -2.4f + i * 1.6f, 3.2f - i * 0.3f, 0.5f, 1.3f, 1, 0xffffffff, false);
      // back ridge, smaller toward the tail
      for (int i = 0; i < 5; i++) {
        push(); m.translate(0, 2.0f - i * 0.12f, -2.6f + i * 1.45f); m.rotateX(rad(-28));
        box(0, 0.5f, 0, 0.5f, 1.4f - i * 0.15f, 0.9f, 2, 0xffffffff, false);
        pop();
      }
      // legs tucked under the body, claws forward
      for (int s = -1; s <= 1; s += 2) {
        push(); m.translate(s * 2.0f, -1.3f, -1.8f); m.rotateX(rad(35 + (float) Math.sin(t * 2.2f) * 4));
        box(0, -0.9f, 0, 1.0f, 2.0f, 1.0f, 0, 0xffffffff, false);
        box(0, -2.0f, -0.4f, 1.1f, 0.5f, 1.3f, 2, 0xffffffff, false);
        pop();
        push(); m.translate(s * 1.8f, -1.0f, 3.2f); m.rotateX(rad(-30));
        box(0, -0.6f, 0.4f, 1.3f, 1.8f, 1.6f, 0, 0xffffffff, false);
        box(0, -1.6f, 0.2f, 1.1f, 0.5f, 1.4f, 2, 0xffffffff, false);
        pop();
      }
      // the neck in two bends, then the head
      push();
      m.translate(0, 1.2f, -3.3f);
      m.rotateX(rad(38 + (float) Math.sin(t * 1.6f) * 5));
      box(0, 0, -1.3f, 2.4f, 2.3f, 2.8f, 0, 0xffffffff, false);
      box(0, 1.25f, -1.3f, 0.4f, 0.8f, 0.8f, 2, 0xffffffff, false);
      m.translate(0, 0, -2.6f);
      m.rotateX(rad(-20 + (float) Math.sin(t * 1.6f + 0.5f) * 4));
      box(0, 0, -1.1f, 2.1f, 2.0f, 2.4f, 0, 0xffffffff, false);
      box(0, 1.1f, -1.1f, 0.4f, 0.7f, 0.7f, 2, 0xffffffff, false);
      m.translate(0, 0.3f, -2.2f);
      m.rotateX(rad(-24 + (float) Math.sin(t * 1.6f + 1) * 6));
      // skull, brow ridge, snout with nostrils
      box(0, 0.5f, -1.2f, 3.2f, 2.6f, 2.8f, 0, 0xffffffff, false);
      box(0, 1.7f, -1.9f, 3.4f, 0.6f, 1.4f, 0, 0xffffffff, false);
      box(0, 0.3f, -3.6f, 2.2f, 1.3f, 2.4f, 6, 0xffffffff, false);
      box(-0.55f, 0.98f, -4.5f, 0.35f, 0.2f, 0.35f, 3, 0xffffffff, true);
      box(0.55f, 0.98f, -4.5f, 0.35f, 0.2f, 0.35f, 3, 0xffffffff, true);
      // the jaw, opening a little now and then
      push();
      m.translate(0, -0.45f, -2.0f);
      m.rotateX(rad((float) Math.pow(Math.max(0, (float) Math.sin(t * 0.9f)), 8) * 22));
      box(0, -0.35f, -1.5f, 2.0f, 0.7f, 2.8f, 6, 0xffffffff, false);
      pop();
      // glowing eyes
      box(-1.63f, 0.95f, -2.0f, 0.25f, 0.7f, 0.9f, 3, 0xffffffff, true);
      box(1.63f, 0.95f, -2.0f, 0.25f, 0.7f, 0.9f, 3, 0xffffffff, true);
      for (int s = -1; s <= 1; s += 2) {
        // curved horns in two pieces
        push();
        m.translate(s * 1.0f, 1.9f, -0.6f);
        m.rotateX(rad(-35));
        m.rotateZ(rad(s * -12));
        box(0, 0, 1.0f, 0.7f, 0.7f, 2.0f, 2, 0xffffffff, false);
        m.translate(0, 0, 2.0f);
        m.rotateX(rad(28));
        box(0, 0, 0.8f, 0.45f, 0.45f, 1.6f, 2, 0xffffffff, false);
        pop();
        // a frill behind each cheek
        push();
        m.translate(s * 1.6f, 0.6f, -0.4f);
        m.rotateY(rad(s * 35));
        plane(0, -0.6f, 0, 0, 1.2f, 0, 0, 0.4f, 1.8f, 0, -0.4f, 1.4f, 4, 0, 0, 0.5f, 0.5f, 0xffffffff, false);
        pop();
      }
      pop();
      // the tail: six segments swinging in a wave, a spade at the tip
      push();
      m.translate(0, 0, 4.4f);
      for (int i = 0; i < 6; i++) {
        m.rotateY(rad((float) Math.sin(t * 2.6f - i * 0.7f) * (9 + move * 5)));
        m.rotateX(rad(-5 + (float) Math.sin(t * 2.2f - i * 0.6f) * 4));
        float len = 2.0f, w = 2.4f - 0.32f * i, h = 2.0f - 0.27f * i;
        box(0, 0, len / 2, w, h, len, 0, 0xffffffff, false);
        if (i % 2 == 0) box(0, h / 2 + 0.25f, len / 2, 0.35f, 0.6f, 0.6f, 2, 0xffffffff, false);
        m.translate(0, 0, len);
      }
      plane(0, 0, -0.2f, 1.4f, 0, 1.0f, 0, 0, 2.8f, -1.4f, 0, 1.0f, 4, 0, 0, 1, 1, 0xffffffff, false);
      pop();
      // wings: arm, forearm and three finger bones, the membrane stretched between them
      for (int s = -1; s <= 1; s += 2) {
        float flap = (float) Math.sin(t * beat) * flapAmp;
        push();
        m.translate(s * 2.2f, 1.7f, -1.2f);
        m.rotateZ(rad(s * (flap + 14)));
        m.rotateY(rad(s * -8));
        box(s * 2.2f, 0, 0, 4.4f, 0.6f, 0.6f, 7, 0xffffffff, false);
        plane(0, 0, 0.2f, s * 4.4f, 0, 0, s * 4.0f, 0, 3.4f, 0, 0, 4.2f, 4, 0, 0, 0.35f, 1, 0xffffffff, false);
        m.translate(s * 4.4f, 0, 0);
        m.rotateZ(rad(s * flap * 0.5f));
        m.rotateY(rad(s * -12));
        box(s * 2.0f, 0, 0, 4.0f, 0.5f, 0.5f, 7, 0xffffffff, false);
        m.translate(s * 4.0f, 0, 0);
        // the fingers fan backwards from the wrist; the skin spans wrist, elbow and finger tips
        float px = s * -4.0f, pz = 3.6f;
        for (int f = 0; f < 3; f++) {
          float a = rad(-10 + f * 34 + (float) Math.sin(t * beat - 0.6f) * 4), len = 5.0f + (f == 1 ? 0.6f : 0) - f * 0.3f;
          float tx = s * (float) Math.cos(a) * len, tz = (float) Math.sin(a) * len;
          push();
          m.rotateY(-s * a);
          box(s * len / 2, 0, 0, len, 0.35f, 0.35f, 7, 0xffffffff, false);
          pop();
          plane(0, 0, 0, tx, 0, tz, px, 0, pz, px * 0.5f, 0, pz * 0.5f, 4, 0.35f + f * 0.2f, 0, 0.55f + f * 0.15f, 1, 0xffffffff, false);
          px = tx;
          pz = tz;
        }
        pop();
      }
      pop();
    }
    private void phoenix() {
      float beat = flying ? 10 : 6.5f;
      push(); scale(0.8f);
      m.translate(0, (float) Math.sin(t * 2.5f) * 1.4f, 0);
      m.rotateX(rad((float) Math.sin(t * 2.5f + 0.6f) * 5));
      // breast, back and a tapering rump
      box(0, -0.2f, -1.4f, 3.0f, 3.2f, 2.8f, 1, 0xffffffff, true);
      box(0, 0.3f, 0.6f, 3.2f, 2.8f, 3.0f, 0, 0xffffffff, true);
      box(0, 0.4f, 2.4f, 2.4f, 2.0f, 1.6f, 0, 0xffffffff, true);
      // layered feathers on the back
      for (int i = 0; i < 3; i++) {
        push(); m.translate(0, 1.75f - i * 0.2f, -0.8f + i * 1.2f); m.rotateX(rad(-18 + (float) Math.sin(t * 2.5f + i) * 4));
        plane(-1.6f, 0, 0, 1.6f, 0, 0, 1.2f, 0, 1.9f, -1.2f, 0, 1.9f, 4, 0, 0, 1, 1, 0xffffffff, true);
        pop();
      }
      // talons tucked under
      for (int s = -1; s <= 1; s += 2) {
        box(s * 0.8f, -1.9f, -0.4f, 0.4f, 0.9f, 0.4f, 2, 0xffffffff, true);
        box(s * 0.8f, -2.4f, -0.7f, 0.6f, 0.3f, 0.9f, 2, 0xffffffff, true);
      }
      // neck and head, looking around
      push();
      m.translate(0, 1.4f, -2.6f);
      m.rotateX(rad(-15 + (float) Math.sin(t * 2) * 6));
      box(0, 0.6f, -0.4f, 1.8f, 2.0f, 1.6f, 1, 0xffffffff, true);
      m.translate(0, 1.6f, -0.6f);
      m.rotateX(rad((float) Math.sin(t * 2 + 0.6f) * 6));
      m.rotateY(rad((float) Math.sin(t * 0.7f) * 12));
      box(0, 0.4f, -0.6f, 2.3f, 2.2f, 2.4f, 0, 0xffffffff, true);
      // a hooked beak
      box(0, 0.2f, -2.2f, 0.9f, 0.8f, 1.2f, 2, 0xffffffff, true);
      push();
      m.translate(0, 0.25f, -2.8f);
      m.rotateX(rad(30));
      box(0, -0.3f, -0.2f, 0.7f, 0.8f, 0.5f, 2, 0xffffffff, true);
      pop();
      box(-1.17f, 0.8f, -1.2f, 0.2f, 0.6f, 0.6f, 3, 0xffffffff, true);
      box(1.17f, 0.8f, -1.2f, 0.2f, 0.6f, 0.6f, 3, 0xffffffff, true);
      // a crest of five flame feathers
      for (int i = 0; i < 5; i++) {
        float L = 3.0f - Math.abs(i - 2) * 0.45f;
        push();
        m.translate(0, 1.4f, 0.3f - i * 0.25f);
        m.rotateZ(rad((i - 2) * 14));
        m.rotateX(rad(-30 - i * 6 + (float) Math.sin(t * 3 + i) * 8));
        plane(-0.5f, 0, 0, 0.5f, 0, 0, 0.25f, L, 0.3f, -0.25f, L, 0.3f, 4, 0, 0, 1, 1, 0xffffffff, true);
        pop();
      }
      pop();
      // five long tail streamers that curl at the ends
      for (int i = -2; i <= 2; i++) {
        push();
        m.translate(0, 0.6f, 3.0f);
        m.rotateY(rad(i * 16 + (float) Math.sin(t * 2.4f + i) * 7));
        m.rotateX(rad(-14 + (float) Math.sin(t * 2.4f + i * 0.7f) * 6));
        for (int j = 0; j < 3; j++) {
          float w0 = 0.75f * (1 - j * 0.22f), w1 = 0.75f * (1 - (j + 1) * 0.22f);
          plane(-w0, 0, 0, w0, 0, 0, w1, 0, 3.0f, -w1, 0, 3.0f, 4, 0, j / 3, 1, (j + 1) / 3, 0xffffffff, true);
          m.translate(0, 0, 3.0f);
          m.rotateX(rad(12 + (float) Math.sin(t * 3 - j + i) * 8));
        }
        pop();
      }
      // wings: the inner wing, then five primaries fanned out
      for (int s = -1; s <= 1; s += 2) {
        float flap = (float) Math.sin(t * beat) * 46;
        push();
        m.translate(s * 1.6f, 1.2f, -0.6f);
        m.rotateZ(rad(s * (flap + 8)));
        plane(0, 0, -1.6f, s * 5.5f, 0, -2.0f, s * 5.5f, 0, 2.2f, 0, 0, 2.6f, 4, 0, 0, 0.5f, 1, 0xffffffff, true);
        m.translate(s * 5.5f, 0, 0);
        m.rotateZ(rad(s * flap * 0.6f));
        for (int k = 0; k < 5; k++) {
          push();
          m.rotateY(rad(-s * (-8 + k * 17)));
          plane(0, 0, -0.55f, s * (6.8f - k * 0.6f), 0, -0.25f, s * (6.5f - k * 0.6f), 0, 0.75f, 0, 0, 0.85f, 4, 0.5f, 0, 1, 1, 0xffffffff, true);
          pop();
        }
        pop();
      }
      // flames trailing off the body
      for (int k = 0; k < 18; k++) {
        float age = frac(t * 0.9f + k / 18), ox = (hash(k, 1) - 0.5f) * 3, oz = 1.5f + hash(k, 2) * 2, size = 0.9f * (1 - age) + 0.2f;
        cube(ox * (1 - age * 0.5f), -0.5f + age * 4.5f, oz + age * 5, size,
          withAlpha(lerpColor(lerpColor(0xfffff1a8, 0xffff7a1a, Math.min(1, age * 1.6f)), 0xff8a1505, Math.max(0, age * 1.6f - 0.6f)), 1 - age));
      }
      pop();
    }
    private void wisp() {
      push(); scale(0.85f);
      m.translate(0, (float) Math.sin(t * 1.9f) * 1.6f, 0);
      m.rotateY(rad((float) Math.sin(t * 0.8f) * 14));
      // a breathing core in three glowing shells
      push();
      scale(1 + 0.06f * (float) Math.sin(t * 3));
      sphere(2.3f, 8, 14, 0, 0xffffffff, true);
      pop();
      sphere(3.0f, 7, 14, 0, 0x66ffffff, true);
      sphere(3.8f, 6, 14, 0, 0x26ffffff, true);
      // the face: two eyes that blink now and then
      float blink = frac(t / 4.3f) < 0.04f ? 0.15f : 1;
      box(-0.85f, 0.5f, -2.2f, 0.6f, 0.9f * blink, 0.2f, 3, 0xffffffff, true);
      box(0.85f, 0.5f, -2.2f, 0.6f, 0.9f * blink, 0.2f, 3, 0xffffffff, true);
      // three ribbon tails flowing behind
      for (int r = 0; r < 3; r++) {
        float a = (r * TAU) / 3 + t * 0.6f, bx = (float) Math.cos(a) * 1.1f, by = (float) Math.sin(a) * 1.1f;
        float px = bx, py = by, pz = 1.8f, w0 = 1.2f;
        for (int j = 1; j <= 6; j++) {
          float z = 1.8f + j * 1.5f;
          float x = bx * (1 + j * 0.25f) + (float) Math.sin(t * 3 - j * 0.75f + r * 2.1f) * j * 0.38f;
          float y = by * (1 + j * 0.25f) + (float) Math.cos(t * 2.6f - j * 0.7f + r * 1.7f) * j * 0.32f;
          float w1 = 1.2f * (1 - j / 7);
          plane(px - w0, py, pz, px + w0, py, pz, x + w1, y, z, x - w1, y, z, 4, 0, (j - 1) / 6, 1, j / 6, withAlpha(0xffffffff, 1 - j / 7), true);
          px = x; py = y; pz = z; w0 = w1;
        }
      }
      // a tilted ring of stardust turning around it
      push();
      m.rotateX(rad(68));
      m.rotateZ(rad(14));
      for (int k = 0; k < 28; k++) {
        float a = (k * TAU) / 28 + t * 0.5f, rr = 5.0f + 0.5f * (float) Math.sin(k * 2.3f), tw = 0.5f + 0.5f * (float) Math.sin(t * 5 + k * 1.3f);
        cube((float) Math.cos(a) * rr, (float) Math.sin(a) * rr, 0, 0.3f + 0.2f * tw, withAlpha(k % 3 == 0 ? 0xffff8ae6 : 0xff9fe9ff, 0.45f + 0.55f * tw));
      }
      pop();
      // two little moons on their own orbits
      for (int k = 0; k < 2; k++) {
        float a = t * (1.6f + k * 0.7f) + k * 3;
        push();
        m.rotateZ(rad(k == 0 ? 25 : -35));
        m.translate((float) Math.cos(a) * 6.4f, 0, (float) Math.sin(a) * 6.4f);
        sphere(0.75f - k * 0.15f, 4, 8, 0, k == 0 ? 0xff9fe9ff : 0xffff8ae6, true);
        pop();
      }
      // stars on three tilted paths
      for (int k = 0; k < 12; k++) {
        float lane = k % 3, a = t * (1.2f + lane * 0.35f) + k * 2.1f;
        push();
        m.rotateZ(rad(lane * 55 - 30));
        float twinkle = 0.55f + 0.45f * (float) Math.sin(t * 6 + k * 1.7f);
        cube((float) Math.cos(a) * 5, 0, (float) Math.sin(a) * 5, 0.45f + 0.3f * twinkle, withAlpha(lane == 0 ? 0xffffffff : lane == 1 ? 0xffff8ae6 : 0xff9fe9ff, twinkle));
        pop();
      }
      pop();
    }

    private void blackHole() {
        push();
        scale(1.05f);
        m.translate(0, (float) Math.sin(t * 1.2f) * 1.1f, 0);
        // a heartbeat: every few seconds the hole "feeds" – everything flares and a shockwave rolls out
        float beatT = frac(t / 2.8f), beat = (float) Math.exp(-beatT * 9);
        sphere(3f, 10, 18, 7, 0xFF000000, true);                      // event horizon
        // glowing photon sphere and a soft violet halo around the darkness
        sphere(3.35f, 8, 16, 5, withAlpha(0xFFB03CFF, 0.06f + 0.2f * beat), true);
        sphere(4.3f, 7, 14, 5, withAlpha(0xFF5A1FA0, 0.035f + 0.07f * beat), true);
        // photon rings: light bent around the hole, three of them so it reads from every side
        float pulse = 0.75f + 0.25f * (float) Math.sin(t * 3) + 0.3f * beat;
        push();
        m.rotateY(t * 0.4f);
        ring(3.05f, 4.1f, 44, 0, withAlpha(0xFFFFE8C2, 0.85f * pulse));
        m.rotateY((float) Math.PI / 2);
        ring(3.05f, 4.1f, 44, 0.5f, withAlpha(0xFFFFE8C2, 0.85f * pulse));
        m.rotateX(rad(45));
        m.rotateZ(t * 0.7f);
        ring(3.1f, 3.7f, 44, 0.25f, withAlpha(0xFFFFFFFF, 0.6f * pulse));
        pop();
        // accretion disk, tilted, precessing slowly; the hot inner part spins much faster than the rim
        push();
        m.rotateX(rad(-90 + 17 + (float) Math.sin(t * 0.37f) * 4));
        m.rotateY(rad((float) Math.sin(t * 0.23f) * 6));
        m.rotateZ(rad((float) Math.sin(t * 0.5f) * 5));
        float spin = t * 0.9f;
        ring(3.4f, 10f, 64, spin / TAU, 0xFFFFFFFF);
        ring(3.3f, 5.6f, 48, spin / TAU * 2.6f, withAlpha(0xFFFFF1D6, 0.75f + 0.25f * beat)); // white-hot inner disk
        ring(3.2f, 13f, 64, -spin / TAU * 0.6f, 0x66FFFFFF);          // wide faint glow
        ring(9f, 16f, 64, spin / TAU * 0.35f, 0x30B03CFF);            // violet outskirts
        // shockwave: a bright ring racing outward after every heartbeat
        float sw = 3.5f + beatT * 15;
        ring(sw, sw + 1.2f + beatT * 2, 64, 0, withAlpha(0xFFFFE8C2, (1 - beatT) * 0.8f));
        // matter spiralling in, speeding up as it falls, each blob dragging a glowing tail
        for (int k = 0; k < 64; k++) {
            float age = frac(t * 0.32f + k / 64f);
            float fade = Math.min(1, age * 6) * Math.min(1, (1 - age) * 8);
            float wobble = (hash(k, 4) - 0.5f) * 0.8f;
            for (int tail = 0; tail < 3; tail++) {
                float ag = Math.max(0, age - tail * 0.018f);
                float r = 3.3f + 10.5f * (float) Math.pow(1 - ag, 1.25);
                float a = hash(k, 3) * TAU + ag * ag * TAU * 3 + spin;
                float heat = 1 - (r - 3.3f) / 10.5f;
                int col = lerpColor(lerpColor(0xFFB03CFF, 0xFFFF8A2A, Math.min(1, heat * 1.7f)), 0xFFFFFFFF, Math.max(0, heat * 2 - 1));
                cube((float) Math.cos(a) * r, (float) Math.sin(a) * r, wobble * (1 - heat),
                        (0.35f + 0.5f * heat) * (1 - tail * 0.28f), withAlpha(col, fade * (1 - tail * 0.35f)));
            }
        }
        pop();
        // debris on tilted orbits, stretched along their path as tides pull them apart
        for (int k = 0; k < 9; k++) {
            float life = frac(t * 0.11f + k / 9f), r = 15 - life * 11;
            push();
            m.rotateZ(rad(hash(k, 7) * 360));
            m.rotateX(rad(60 + hash(k, 8) * 60));
            m.rotateZ(hash(k, 9) * TAU + t * (0.4f + 6 / r));
            m.translate(r, 0, 0);
            m.rotateZ(t * 2 + k);
            float stretch = 1 + 3.5f * life * life;
            int col = withAlpha(lerpColor(0xFF3A2A4A, 0xFFFFB347, life * life), Math.min(1, (1 - life) * 6) * Math.min(1, life * 8 + 0.2f));
            box(0, 0, 0, 0.45f, 0.45f * stretch, 0.45f, 5, col, true);
            pop();
        }
        // stars falling in from every direction, smeared into streaks the closer they get
        for (int k = 0; k < 26; k++) {
            float age = frac(t * 0.42f + k * 0.618f);
            float th = hash(k, 11) * TAU, ph = (float) Math.acos(hash(k, 12) * 2 - 1);
            float dx = (float) (Math.sin(ph) * Math.cos(th)), dy = (float) Math.cos(ph), dz = (float) (Math.sin(ph) * Math.sin(th));
            float r = 3.2f + 13 * (1 - age) * (1 - age);
            int col = withAlpha(lerpColor(0xFFCFE8FF, 0xFFFFD08A, age), Math.min(1, age * 5) * Math.min(1, (1 - age) * 10));
            for (int s = 0; s < 3; s++) {
                float rr = r + s * (0.4f + 1.6f * age);
                cube(dx * rr, dy * rr, dz * rr, 0.28f * (1 - s * 0.25f), withAlpha(col, 1 - s * 0.3f));
            }
        }
        // relativistic jets out of both poles: a twisting helix around a pulsing core beam
        for (int k = 0; k < 34; k++) {
            float age = frac(t * 0.8f + k / 34f);
            float dir = k % 2 == 0 ? 1 : -1;
            float a = k * 2.4f + age * 9 + t * 3;
            float spread = 0.25f + age * 1.6f;
            int col = withAlpha(lerpColor(0xFFE9FBFF, 0xFF8A4DFF, age), 1 - age);
            cube((float) Math.cos(a) * spread, dir * (3.6f + age * 10.5f), (float) Math.sin(a) * spread, 0.7f * (1 - age) + 0.2f, col);
        }
        for (int dir = -1; dir <= 1; dir += 2) {
            float glow = 0.35f + 0.25f * (float) Math.sin(t * 7 + dir) + 0.4f * beat;
            box(0, dir * 8.5f, 0, 0.5f, 10, 0.5f, 5, withAlpha(0xFFDCE8FF, glow), true);
            box(0, dir * 7.5f, 0, 1.3f, 8, 1.3f, 5, withAlpha(0xFF8A4DFF, glow * 0.3f), true);
        }
        pop();
    }

    /**
     * Matrix Emerald: a cut Minecraft emerald – a long octagonal crystal with pointed ends – wearing the
     * Matrix code (animated cell 0), turning slowly about its own axis while it hovers above the shoulder.
     */
    private void lollipop() {
      push();
      // hovering above the shoulder: a soft bob, a gentle sway and tilt
      m.translate(0, 7.6f + (float) Math.sin(t * 1.8f) * 0.7f, 0);
      m.rotateY(rad((float) Math.sin(t * 0.7f) * 28));
      m.rotateZ(rad((float) Math.sin(t * 1.3f) * 7));
      // the stick, with a ribbon bow where it meets the candy
      box(0, -3.6f, 0, 0.55f, 5.6f, 0.55f, 5, 0xffffffff, false);
      for (int s = -1; s <= 1; s += 2) {
        push();
        m.translate(0, -1.55f, 0);
        m.rotateZ(rad(s * (28 + (float) Math.sin(t * 3 + s) * 6)));
        plane(0, 0, -0.32f, s * 1.6f, 0.55f, -0.32f, s * 1.6f, -0.55f, -0.32f, 0, 0, -0.32f, 4, 0, 0, 1, 1, 0xffffffff, false);
        plane(0, 0, 0.32f, s * 1.6f, -0.55f, 0.32f, s * 1.6f, 0.55f, 0.32f, 0, 0, 0.32f, 4, 0, 0, 1, 1, 0xffffffff, false);
        pop();
      }
      box(0, -1.55f, 0, 0.75f, 0.6f, 0.75f, 1, 0xffffffff, false);
      // the candy: a round disc, the swirl turning on both faces, the rim striped pink and blue
      push();
      m.translate(0, 1.4f, 0);
      m.rotateZ(t * 0.9f);
      float R = 3.1f, D = 0.55f, N = 24;
      float[] uv = cellUV(0);
      float cu = (uv[0] + uv[2]) / 2, cv = (uv[1] + uv[3]) / 2, ru = (uv[2] - uv[0]) / 2, rv = (uv[3] - uv[1]) / 2;
      for (int i = 0; i < N; i++) {
        float a0 = (i * TAU) / N, a1 = ((i + 1) * TAU) / N;
        float x0 = (float) Math.cos(a0) * R, y0 = (float) Math.sin(a0) * R, x1 = (float) Math.cos(a1) * R, y1 = (float) Math.sin(a1) * R;
        float u0 = cu + (float) Math.cos(a0) * ru, v0 = cv - (float) Math.sin(a0) * rv, u1 = cu + (float) Math.cos(a1) * ru, v1 = cv - (float) Math.sin(a1) * rv;
        emit(new float[]{0, 0, -D, x1, y1, -D, x0, y0, -D, 0, 0, -D}, new float[]{cu, cv, u1, v1, u0, v0, cu, cv}, 0xffffffff, true, 0, 0, -1);
        emit(new float[]{0, 0, D, x0, y0, D, x1, y1, D, 0, 0, D}, new float[]{cu, cv, u0, v0, u1, v1, cu, cv}, 0xffffffff, true, 0, 0, 1);
        // rim: alternate pink (cell 1) and light blue (cell 2) bands
        float[] rc = cellUV(i % 2 == 0 ? 1 : 2);
        emit(new float[]{x0, y0, -D, x1, y1, -D, x1, y1, D, x0, y0, D}, new float[]{rc[0], rc[1], rc[2], rc[1], rc[2], rc[3], rc[0], rc[3]}, 0xffffffff, true,
          (float) Math.cos((a0 + a1) / 2), (float) Math.sin((a0 + a1) / 2), 0);
      }
      pop();
      // a glossy shine sweeping over the candy now and then
      float sweep = frac(t * 0.22f);
      if (sweep < 0.3f) {
        float k = sweep / 0.3f, sx = -3 + k * 6;
        plane(sx - 0.35f, 3.8f, -0.7f, sx + 0.35f, 3.8f, -0.7f, sx - 0.15f, -1.0f, -0.7f, sx - 0.85f, -1.0f, -0.7f, 5, 0, 0, 1, 1, withAlpha(0xffffffff, 0.55f * (float) Math.sin(k * Math.PI)), true);
      }
      // sugar sparkles, pink and blue, twinkling around it
      for (int k = 0; k < 10; k++) {
        float a = t * (0.8f + (k % 3) * 0.25f) + k * 2.2f, rr = 4.6f + (float) Math.sin(k * 1.7f + t) * 0.6f, tw = 0.5f + 0.5f * (float) Math.sin(t * 5 + k * 1.9f);
        cube((float) Math.cos(a) * rr, 1.4f + (float) Math.sin(a * 1.3f + k) * 2.2f, (float) Math.sin(a) * rr, 0.28f + 0.22f * tw, withAlpha(k % 2 == 0 ? 0xffff8fd0 : 0xff8fdcff, 0.4f + 0.6f * tw));
      }
      pop();
    }

    private void gem() {
        push();
        m.translate(0, 7.5f + (float) Math.sin(t * 1.6f) * 0.7f, 0);
        m.rotateY(t * 0.8f);
        m.rotateZ(rad(12));
        int sides = 8;
        float r = 1.9f, half = 1.9f, tip = 3.4f;
        for (int i = 0; i < sides; i++) {
            float a0 = i * TAU / sides, a1 = (i + 1) * TAU / sides;
            float x0 = (float) Math.cos(a0) * r, z0 = (float) Math.sin(a0) * r, x1 = (float) Math.cos(a1) * r, z1 = (float) Math.sin(a1) * r;
            float fu0 = i / (float) sides, fu1 = (i + 1) / (float) sides;
            // the band, then a facet up to the top point and one down to the bottom point
            plane(x0, -half, z0, x1, -half, z1, x1, half, z1, x0, half, z0, 0, fu0, 0.3f, fu1, 0.7f, 0xFFFFFFFF, true);
            plane(x0, half, z0, x1, half, z1, 0, tip, 0, 0, tip, 0, 0, fu0, 0, fu1, 0.3f, 0xFFDFFFE6, true);
            plane(x1, -half, z1, x0, -half, z0, 0, -tip, 0, 0, -tip, 0, 0, fu0, 0.7f, fu1, 1, 0xFFB8F0C4, true);
        }
        pop();
        // green code trickling off it
        for (int k = 0; k < 12; k++) {
            float age = frac(t * 0.55f + k / 12f), a = hash(k, 5) * TAU, rr = 1.2f + hash(k, 6) * 2.2f;
            cube((float) Math.cos(a) * rr, 7.5f + 2 - age * 7, (float) Math.sin(a) * rr, 0.35f * (1 - age) + 0.1f,
                    withAlpha(k % 3 == 0 ? 0xFFD8FFE0 : 0xFF3DFF6E, Math.min(1, age * 6) * (1 - age)));
        }
    }

    /**
     * Slot Machine: a small cabinet hovering above the shoulder – three reels behind glass, a marquee of
     * chasing bulbs and a lever. {@code spin} seconds after a kill: the lever pulls, the reels spin and stop
     * one by one on 7-7-7, and coins spray out.
     */
    private void slots(float spin) {
        push();
        m.translate(0, 6.5f + (float) Math.sin(t * 1.5f) * 0.6f, 0);
        m.rotateY(rad((float) Math.sin(t * 0.6f) * 16));
        scale(0.72f);
        box(0, 0, 0, 6, 6.5f, 4, 0, 0xFFFFFFFF, false);          // red cabinet
        box(0, 3.6f, 0, 6.4f, 0.8f, 4.4f, 1, 0xFFFFFFFF, false);  // gold top
        box(0, -3.6f, 0, 6.6f, 0.8f, 4.6f, 1, 0xFFFFFFFF, false); // gold base
        box(0, 4.6f, -0.4f, 5.6f, 1.2f, 1.2f, 6, 0xFFFFFFFF, true); // marquee bulbs
        box(0, 0.6f, -2.05f, 5.2f, 2.8f, 0.1f, 7, 0xFFFFFFFF, false); // dark window
        // three reels: each shows one symbol of the strip (cell 4); while spinning they race through it
        for (int i = 0; i < 3; i++) {
            float stop = 0.8f + i * 0.35f, o;
            if (spin < stop) o = frac(spin * 7 + i * 0.37f) * 0.75f;      // spinning (a blur of symbols)
            else if (spin < 30) o = 0.25f;                                 // landed on 7
            else o = (i == 0 ? 0 : i == 1 ? 0.5f : 0.75f);                 // idle mix before the first kill
            float x = -1.7f + i * 1.7f;
            plane(x - 0.75f, -0.6f, -2.12f, x + 0.75f, -0.6f, -2.12f, x + 0.75f, 1.8f, -2.12f, x - 0.75f, 1.8f, -2.12f,
                    4, 0, o + 0.25f, 1, o, 0xFFFFFFFF, true);
        }
        box(0, -1.6f, -2.1f, 3.6f, 0.6f, 0.2f, 2, 0xFFFFFFFF, false); // coin tray
        // the lever on the right: pulled down right after a kill
        float pull = spin < 0.45f ? (float) Math.sin(spin / 0.45f * Math.PI) : 0;
        push();
        m.translate(3.3f, 0.8f, 0);
        m.rotateX(rad(-20 + pull * 75));
        box(0, 1.6f, 0, 0.35f, 3.2f, 0.35f, 2, 0xFFFFFFFF, false);
        box(0, 3.4f, 0, 1, 1, 1, 0, 0xFFFFFFFF, true);
        pop();
        pop();
        // jackpot: coins spraying out of the tray and tumbling down
        if (spin > 1.5f && spin < 3.2f) {
            float s = spin - 1.5f;
            for (int k = 0; k < 14; k++) {
                float vx = (hash(k, 21) - 0.5f) * 5, vz = -2 - hash(k, 22) * 3, vy = 4 + hash(k, 23) * 3;
                float x = vx * s, y = 5.4f + vy * s - 9 * s * s, z = vz * s * 0.6f;
                cube(x, y, z, 0.6f, withAlpha(0xFFFFC94D, Math.min(1, (1.7f - s) * 3)));
            }
        }
    }

    /**
     * The Trinity (The Chosen One): a golden triangle with the all-seeing eye, hovering and turning, a second triangle
     * spinning the other way through it, a ring of runes circling below, light rays pulsing behind and motes rising.
     */
    private void trinity() {
        push();
        m.translate(0, (float) Math.sin(t * 1.7f) * 1.2f, 0);
        // rune ring lying under it, turning
        push();
        m.translate(0, -5.5f, 0);
        m.rotateX(rad(90));
        m.rotateZ(t * 0.6f);
        ring(4.2f, 6.2f, 24, 0, withAlpha(0xFFFFFFFF, 0.85f + 0.15f * (float) Math.sin(t * 3)));
        pop();
        push();
        m.rotateY(t * 0.9f);
        m.rotateZ(rad((float) Math.sin(t * 0.8f) * 8));
        // rays of light fanning out behind the eye
        for (int i = 0; i < 8; i++) {
            float a = i * TAU / 8 + t * 0.3f, len = 4.5f + 2.5f * (0.5f + 0.5f * (float) Math.sin(t * 3.2f + i * 1.9f));
            float ca = (float) Math.cos(a), sa = (float) Math.sin(a), cb = (float) Math.cos(a + 0.12f), sb = (float) Math.sin(a + 0.12f);
            float r0 = 2.4f, r1 = r0 + len;
            plane(ca * r0, sa * r0, 0.2f, cb * r0, sb * r0, 0.2f, cb * r1, sb * r1, 0.2f, ca * r1, sa * r1, 0.2f, 4, 0, 0, 1, 1,
                    withAlpha(0xFFFFFFFF, 0.75f), true);
        }
        // the triangle: three gold bars and a marble face on each side
        float R = 4.6f;
        float[][] c = new float[3][];
        for (int k = 0; k < 3; k++) {
            float a = (float) (Math.PI / 2 + k * TAU / 3);
            c[k] = new float[]{(float) Math.cos(a) * R, (float) Math.sin(a) * R};
        }
        bars(c, 1.1f, 1.4f, 0xFFFFFFFF);
        for (int s = -1; s <= 1; s += 2) {
            float z = s * 0.45f;
            plane(c[0][0], c[0][1], z, c[s > 0 ? 2 : 1][0], c[s > 0 ? 2 : 1][1], z, c[s > 0 ? 1 : 2][0], c[s > 0 ? 1 : 2][1], z, c[s > 0 ? 1 : 2][0],
                    c[s > 0 ? 1 : 2][1], z, 1, 0.5f, 0, 1, 1, 0xFFFFFFFF, true);
        }
        // the eye on both faces, blinking every few seconds
        float k = frac(t / 3.7f), open = k < 0.06f ? 0.12f + 0.88f * Math.abs((float) Math.cos(k / 0.06f * Math.PI)) : 1;
        for (int s = -1; s <= 1; s += 2) {
            float z = s * 0.5f, h = 1.1f * open;
            plane(-1.6f, -0.6f - h, z, 1.6f, -0.6f - h, z, 1.6f, -0.6f + h, z, -1.6f, -0.6f + h, z, 3, s > 0 ? 1 : 0, 1, s > 0 ? 0 : 1, 0, 0xFFFFFFFF, true);
        }
        // a second triangle, upside down, spinning through the first
        push();
        m.rotateZ(-t * 1.4f);
        m.rotateX(rad(90));
        float[][] d = new float[3][];
        for (int i = 0; i < 3; i++) {
            float a = (float) (-Math.PI / 2 + i * TAU / 3);
            d[i] = new float[]{(float) Math.cos(a) * 6.2f, (float) Math.sin(a) * 6.2f};
        }
        bars(d, 0.45f, 0.45f, 0xFFFFF4C8);
        pop();
        pop();
        // golden motes rising around it
        for (int i = 0; i < 14; i++) {
            float age = frac(t * 0.45f + i / 14f), a = hash(i, 9) * TAU + t * 0.5f, rr = 3.5f + hash(i, 10) * 3;
            cube((float) Math.cos(a) * rr, -4 + age * 10, (float) Math.sin(a) * rr, 0.4f * (1 - age) + 0.15f,
                    withAlpha(i % 3 == 0 ? 0xFFFFFFFF : 0xFFFFD65C, Math.min(1, age * 5) * (1 - age)));
        }
        pop();
    }

    /** Gold bars (cell 0) along the edges of a triangle in the XY plane. */
    private void bars(float[][] c, float w, float d, int color) {
        for (int k = 0; k < 3; k++) {
            float[] a = c[k], b = c[(k + 1) % 3];
            float len = (float) Math.hypot(b[0] - a[0], b[1] - a[1]) + w;
            push();
            m.translate((a[0] + b[0]) / 2, (a[1] + b[1]) / 2, 0);
            m.rotateZ((float) Math.atan2(b[1] - a[1], b[0] - a[0]));
            box(0, 0, 0, len, w, d, 0, color, true);
            pop();
        }
    }

    // <drop239-pets>
    // ------------------------------------------------------------------ 2.39f pets (tools/drop239/pets.src.js → companion.js + CompanionModel.java)
    // Atlas cells: 0 main, 1 secondary, 2 accent, 3 eyes, 4 glow, 5 white, 6 alt, 7 dark.

    /** Jellyfish: a glowing bell breathing in and out, six tentacles waving behind it, plankton sparks around it. */
    private void jelly() {
      float t = this.t, pulse = (float) Math.sin(t * 3.2f);
      push(); scale(0.85f);
      translate(0, (float) Math.sin(t * 1.6f) * 1.4f + pulse * 0.5f, 0);
      rotateY(rad(t * 25));
      push(); translate(0, 2.4f, 0);
      scale3(1 + pulse * 0.1f, 0.72f - pulse * 0.1f, 1 + pulse * 0.1f);
      sphere(3.4f, 6, 12, 0, 0xffffffff, true);
      sphere(1.9f, 4, 8, 4, 0xffffffff, true);
      pop();
      // a frilly rim under the bell
      for (int i = 0; i < 12; i++) {
        push(); rotateY(rad(i * 30)); translate(3.0f, 1.0f - pulse * 0.25f, 0); rotateZ(rad(-20 + pulse * 15));
        box(0, -0.4f, 0, 0.5f, 0.9f, 1.2f, 6, 0xffffffff, true);
        pop();
      }
      for (int i = 0; i < 6; i++) {
        push(); rotateY(rad(i * 60 + 30)); translate(1.8f, 0.8f, 0);
        for (int k = 0; k < 6; k++) {
          rotateZ(rad((float) Math.sin(t * 3.2f - k * 0.9f + i) * 13 + 4));
          rotateX(rad((float) Math.sin(t * 2.1f - k * 0.7f + i * 2) * 8));
          box(0, -0.65f, 0, 0.42f - k * 0.04f, 1.3f, 0.42f - k * 0.04f, k < 2 ? 2 : 4, 0xffffffff, true);
          translate(0, -1.25f, 0);
        }
        pop();
      }
      // the four oral arms in the middle, longer and ribbon-like
      for (int i = 0; i < 4; i++) {
        push(); rotateY(rad(i * 90)); translate(0.5f, 0.9f, 0);
        for (int k = 0; k < 5; k++) {
          rotateZ(rad((float) Math.sin(t * 2.4f - k * 0.8f + i * 1.7f) * 10));
          box(0, -0.7f, 0, 0.9f, 1.4f, 0.2f, 6, 0xffffffff, true);
          translate(0, -1.35f, 0);
        }
        pop();
      }
      for (int k = 0; k < 10; k++) {
        float age = frac(t * 0.35f + k * 0.1f), a = hash(k, 3) * TAU, rr = 3.5f + hash(k, 4) * 3.0f;
        cube((float) Math.cos(a) * rr, -6 + age * 12, (float) Math.sin(a) * rr, 0.25f + 0.2f * (float) Math.sin(t * 4 + k), withAlpha(k % 2 == 0 ? 0xff8ffcff : 0xffff8fe0, (float) Math.sin(age * 3.1416f)));
      }
      pop();
    }

    /** Mini UFO: a spinning saucer with blinking rim lights, a little alien in the glass dome and a tractor beam pulsing below. */
    private void ufo() {
      float t = this.t;
      push(); scale(0.8f);
      translate(0, (float) Math.sin(t * 2) * 1.0f, 0);
      rotateZ(rad((float) Math.sin(t * 1.3f) * 9)); rotateX(rad((float) Math.sin(t * 1.1f) * 6));
      push(); rotateY(rad(t * 110));
      for (int i = 0; i < 4; i++) {
        push(); rotateY(rad(i * 45));
        box(0, 0, 0, 10, 1.1f, 4.2f, 1, 0xffffffff, false);
        box(0, 0.85f, 0, 7.2f, 0.7f, 3.0f, 0, 0xffffffff, false);
        box(0, -0.8f, 0, 6.0f, 0.6f, 2.5f, 7, 0xffffffff, false);
        pop();
      }
      for (int i = 0; i < 8; i++) {
        float on = ((float) Math.floor(t * 6) + i) % 2;
        push(); rotateY(rad(i * 45 + 22.5f));
        box(5.05f, 0, 0, 0.7f, 0.7f, 0.7f, on > 0 ? 2 : 6, 0xffffffff, on > 0);
        pop();
      }
      pop();
      // the dome with its pilot
      push(); translate(0, 1.4f, 0);
      rotateY(rad((float) Math.sin(t * 0.8f) * 50));
      box(0, 1.0f, 0, 1.6f, 1.8f, 1.4f, 6, 0xffffffff, false);
      box(-0.45f, 1.5f, -0.72f, 0.5f, 0.6f, 0.1f, 3, 0xffffffff, true); box(0.45f, 1.5f, -0.72f, 0.5f, 0.6f, 0.1f, 3, 0xffffffff, true);
      box(0, 2.3f, 0, 0.2f, 0.9f, 0.2f, 7, 0xffffffff, false); box(0, 2.85f, 0, 0.45f, 0.45f, 0.45f, 2, 0xffffffff, true);
      sphere(2.4f, 4, 10, 4, 0x70ffffff, true);
      pop();
      // tractor beam: four glowing panels widening downwards, fading in and out
      float beam = 0.35f + 0.25f * (float) Math.sin(t * 4);
      for (int i = 0; i < 4; i++) {
        push(); rotateY(rad(i * 90 + t * 40));
        plane(-1.2f, -1.1f, -1.2f, 1.2f, -1.1f, -1.2f, 2.6f, -7.5f, -2.6f, -2.6f, -7.5f, -2.6f, 4, 0, 0, 1, 1, withAlpha(0xffffffff, beam), true);
        pop();
      }
      for (int k = 0; k < 6; k++) {
        float age = frac(t * 0.6f + k / 6.0f), a = k * 1.9f + t;
        cube((float) Math.cos(a) * 1.4f * (1 - age), -7 + age * 6, (float) Math.sin(a) * 1.4f * (1 - age), 0.35f, withAlpha(0xffb8ffd0, 1 - age));
      }
      pop();
    }

    /** Spirit Fox: a fox floating curled up in the air, three glowing tails flowing behind it, ears twitching. */
    private void fox() {
      float t = this.t;
      push(); scale(0.8f);
      translate(0, (float) Math.sin(t * 1.8f) * 1.2f, 0);
      rotateY(rad((float) Math.sin(t * 0.6f) * 22));
      rotateX(rad((float) Math.sin(t * 1.8f + 1) * 5));
      // body, white chest, little legs tucked under
      box(0, 0, 0.6f, 3.6f, 3.0f, 5.4f, 0, 0xffffffff, false);
      box(0, -0.4f, -1.9f, 2.6f, 2.4f, 0.8f, 1, 0xffffffff, false);
      for (int s = -1; s <= 1; s += 2) {
        box(s * 1.2f, -1.8f, -1.4f, 0.9f, 1.0f, 1.2f, 7, 0xffffffff, false);
        box(s * 1.2f, -1.8f, 2.4f, 0.9f, 1.0f, 1.2f, 7, 0xffffffff, false);
      }
      // head with a pointed snout, eyes and two big ears
      push(); translate(0, 1.7f, -2.4f); rotateY(rad((float) Math.sin(t * 0.9f) * 18)); rotateZ(rad((float) Math.sin(t * 0.7f) * 6));
      box(0, 0.6f, -0.6f, 3.6f, 3.0f, 3.0f, 0, 0xffffffff, false);
      box(0, -0.1f, -2.6f, 1.6f, 1.2f, 1.4f, 1, 0xffffffff, false);
      box(0, 0.25f, -3.35f, 0.5f, 0.45f, 0.2f, 7, 0xffffffff, false);
      float blink = frac(t / 3.9f) < 0.04f ? 0.15f : 1;
      box(-0.85f, 1.0f, -2.12f, 0.7f, 0.7f * blink, 0.1f, 3, 0xffffffff, true); box(0.85f, 1.0f, -2.12f, 0.7f, 0.7f * blink, 0.1f, 3, 0xffffffff, true);
      for (int s = -1; s <= 1; s += 2) {
        float tw = Math.max(0, (float) Math.sin(t * 5 + s * 2)) > 0.97f ? 14 : 0;
        push(); translate(s * 1.1f, 2.1f, -0.4f); rotateZ(rad(s * (-12 - tw)));
        box(0, 1.0f, 0, 1.2f, 2.0f, 0.6f, 0, 0xffffffff, false);
        box(0, 1.0f, -0.32f, 0.6f, 1.4f, 0.1f, 7, 0xffffffff, false);
        box(0, 2.15f, 0, 0.6f, 0.5f, 0.5f, 2, 0xffffffff, true);
        pop();
      }
      pop();
      // three tails fanning out, each a chain swaying, the tips glowing
      for (int i = -1; i <= 1; i++) {
        push(); translate(i * 0.8f, 0.6f, 3.2f); rotateY(rad(i * 28)); rotateX(rad(-30));
        for (int k = 0; k < 6; k++) {
          rotateX(rad(-8 + (float) Math.sin(t * 2.6f - k * 0.7f + i) * 9));
          rotateY(rad((float) Math.sin(t * 1.9f - k * 0.6f + i * 2) * 10));
          float w = 1.3f + (float) Math.sin(k * 0.55f) * 0.7f;
          box(0, 0, 0.7f, w, w, 1.5f, k < 4 ? 0 : k < 5 ? 1 : 2, 0xffffffff, k >= 4);
          translate(0, 0, 1.35f);
        }
        pop();
      }
      // spirit flames drifting off the tails
      for (int k = 0; k < 8; k++) {
        float age = frac(t * 0.5f + k / 8.0f), a = hash(k, 7) * TAU;
        cube((float) Math.cos(a) * 2.2f, 1 + age * 5, 8 + (float) Math.sin(a) * 1.6f - age * 2, 0.5f * (1 - age) + 0.15f, withAlpha(0xff8fe8ff, 1 - age));
      }
      pop();
    }

    /** Owl: flapping beside the head, big round eyes blinking, the head turning right round now and then. */
    private void owl() {
      float t = this.t, flap = (float) Math.sin(t * 7);
      push(); scale(0.85f);
      translate(0, (float) Math.sin(t * 7 + 1) * 0.5f + (float) Math.sin(t * 1.2f), 0);
      rotateY(rad((float) Math.sin(t * 0.5f) * 15));
      // body: round with a lighter belly and a few dark bars
      box(0, 0, 0, 4.0f, 4.6f, 3.6f, 0, 0xffffffff, false);
      box(0, -0.3f, -1.85f, 2.8f, 3.4f, 0.2f, 1, 0xffffffff, false);
      for (int k = 0; k < 3; k++) box(0, -1.2f + k * 1.0f, -1.97f, 1.8f - k * 0.3f, 0.25f, 0.1f, 6, 0xffffffff, false);
      // feet holding nothing, tail feathers
      for (int s = -1; s <= 1; s += 2) box(s * 0.9f, -2.6f, -0.6f, 0.9f, 0.5f, 1.4f, 2, 0xffffffff, false);
      box(0, -2.2f, 1.9f, 2.0f, 1.4f, 0.4f, 7, 0xffffffff, false);
      // wings
      for (int s = -1; s <= 1; s += 2) {
        push(); translate(s * 2.0f, 1.4f, 0.2f); rotateZ(rad(s * (20 + flap * 55))); rotateY(rad(s * -10));
        box(s * 2.0f, -0.4f, 0, 4.0f, 0.4f, 3.0f, 6, 0xffffffff, false);
        box(s * 3.8f, -0.4f, 0.6f, 1.2f, 0.35f, 2.0f, 7, 0xffffffff, false);
        pop();
      }
      // head: turns round every few seconds
      float look = frac(t / 7.0f), turn = look < 0.12f ? (float) Math.sin(look / 0.12f * 3.1416f) * 120 : (float) Math.sin(t * 0.8f) * 15;
      push(); translate(0, 2.3f, 0); rotateY(rad(turn));
      box(0, 1.6f, 0, 4.4f, 3.2f, 3.8f, 0, 0xffffffff, false);
      box(0, 1.5f, -1.95f, 3.8f, 2.4f, 0.2f, 1, 0xffffffff, false);
      float blink = frac(t / 3.1f) < 0.05f ? 0.15f : 1;
      for (int s = -1; s <= 1; s += 2) {
        box(s * 1.0f, 1.7f, -2.07f, 1.5f, 1.5f, 0.1f, 5, 0xffffffff, false);
        box(s * 1.0f, 1.7f, -2.14f, 0.9f, 0.9f * blink, 0.1f, 3, 0xffffffff, true);
        box(s * 1.6f, 3.5f, 0.2f, 0.7f, 1.0f, 0.7f, 7, 0xffffffff, false);
      }
      box(0, 1.0f, -2.2f, 0.5f, 0.8f, 0.4f, 2, 0xffffffff, false);
      pop();
      pop();
    }

    /** Penguin: waddling on the shoulder, flippers flapping, now and then a little hop. */
    private void penguin() {
      float t = this.t, w = (float) Math.sin(t * 5), cycle = frac(t / 4.0f), hop = cycle < 0.12f ? (float) Math.sin(cycle / 0.12f * 3.1416f) * 1.6f : 0;
      push(); scale(0.85f);
      translate(0, hop, 0);
      rotateY(rad((float) Math.sin(t * 0.6f) * 25));
      rotateZ(rad(w * 7));
      for (int s = -1; s <= 1; s += 2) box(s * 0.9f, 0.25f, -0.7f, 1.1f, 0.5f, 1.8f, 2, 0xffffffff, false);
      box(0, 3.0f, 0, 3.8f, 5.0f, 3.2f, 0, 0xffffffff, false);
      box(0, 2.8f, -1.62f, 2.8f, 4.2f, 0.1f, 1, 0xffffffff, false);
      for (int s = -1; s <= 1; s += 2) {
        push(); translate(s * 1.95f, 4.3f, 0); rotateZ(rad(s * (12 + Math.max(0, w * s) * 30)));
        box(0, -1.4f, 0, 0.4f, 2.8f, 1.6f, 7, 0xffffffff, false);
        pop();
      }
      push(); translate(0, 5.5f, 0); rotateX(rad((float) Math.sin(t * 1.4f) * 8));
      box(0, 1.3f, 0, 3.4f, 2.6f, 3.0f, 0, 0xffffffff, false);
      for (int s = -1; s <= 1; s += 2) {
        box(s * 0.85f, 1.6f, -1.52f, 1.0f, 1.0f, 0.1f, 5, 0xffffffff, false);
        box(s * 0.75f, 1.6f, -1.58f, 0.5f, 0.6f, 0.1f, 3, 0xffffffff, true);
      }
      box(0, 0.9f, -1.9f, 0.9f, 0.5f, 0.9f, 2, 0xffffffff, false);
      box(1.1f, 0.9f, -1.4f, 0.7f, 0.35f, 0.2f, 6, 0xffffffff, false);
      pop();
      pop();
    }

    /** Mushroom buddy: a spotted toadstool hopping and squashing, spores puffing out when it lands. */
    private void mushroom() {
      float t = this.t, cycle = (t * 0.8f) % 1;
      float hop = cycle < 0.55f ? (float) Math.sin(cycle / 0.55f * 3.1416f) * 2.4f : 0, squash = cycle >= 0.55f ? 1 - 0.18f * (float) Math.sin((cycle - 0.55f) / 0.45f * 3.1416f) : 1;
      push(); scale(0.9f);
      rotateY(rad((float) Math.sin(t * 0.7f) * 20));
      translate(0, hop, 0);
      scale3(1 / (float) Math.sqrt(squash), squash, 1 / (float) Math.sqrt(squash));
      for (int s = -1; s <= 1; s += 2) box(s * 0.8f, 0.3f, -0.2f, 0.9f, 0.6f, 1.2f, 6, 0xffffffff, false);
      box(0, 2.0f, 0, 2.8f, 3.2f, 2.6f, 1, 0xffffffff, false);
      box(-0.6f, 2.6f, -1.32f, 0.5f, 0.7f, 0.1f, 3, 0xffffffff, false); box(0.6f, 2.6f, -1.32f, 0.5f, 0.7f, 0.1f, 3, 0xffffffff, false);
      box(0, 1.8f, -1.32f, 0.7f, 0.25f, 0.1f, 7, 0xffffffff, false);
      for (int s = -1; s <= 1; s += 2) box(s * 1.05f, 2.1f, -1.31f, 0.5f, 0.3f, 0.1f, 2, 0xffffffff, false);
      // the cap: two layers, a darker gill ring under it and white spots on top
      box(0, 3.95f, 0, 5.6f, 0.7f, 5.6f, 7, 0xffffffff, false);
      box(0, 4.7f, 0, 5.8f, 1.4f, 5.8f, 0, 0xffffffff, false);
      box(0, 5.7f, 0, 4.2f, 1.0f, 4.2f, 0, 0xffffffff, false);
      box(0, 6.35f, 0, 2.4f, 0.5f, 2.4f, 0, 0xffffffff, false);
      box(-1.6f, 5.45f, -2.92f, 1.0f, 0.8f, 0.1f, 5, 0xffffffff, false); box(1.4f, 4.6f, -2.92f, 0.8f, 0.6f, 0.1f, 5, 0xffffffff, false);
      box(1.3f, 6.25f, 0.6f, 0.9f, 0.1f, 0.9f, 5, 0xffffffff, false); box(-0.9f, 6.62f, -0.5f, 0.7f, 0.1f, 0.7f, 5, 0xffffffff, false);
      box(2.92f, 4.8f, 0.8f, 0.1f, 0.8f, 0.9f, 5, 0xffffffff, false); box(-2.92f, 4.6f, 1.2f, 0.1f, 0.7f, 0.7f, 5, 0xffffffff, false);
      pop();
      for (int k = 0; k < 6; k++) {
        float age = frac(cycle - 0.55f + k * 0.03f);
        if (cycle > 0.55f) cube((float) Math.cos(k * 1.05f) * (1.5f + age * 3), 0.5f + age * 2.5f, (float) Math.sin(k * 1.05f) * (1.5f + age * 3), 0.3f, withAlpha(0xfffff2b8, 0.8f * (1 - age * 2)));
      }
    }

    /** Rubber duck: bobbing on an invisible pond on the shoulder, turning to look around, a squeak bubble now and then. */
    private void duck() {
      float t = this.t, bob = (float) Math.sin(t * 2.2f) * 0.35f;
      push(); scale(0.9f);
      translate(0, bob, 0);
      rotateY(rad((float) Math.sin(t * 0.45f) * 35));
      rotateX(rad((float) Math.sin(t * 2.2f + 0.8f) * 6));
      box(0, 1.5f, 0.3f, 4.0f, 3.0f, 5.0f, 0, 0xffffffff, false);
      box(0, 2.6f, 2.7f, 2.4f, 1.4f, 1.2f, 0, 0xffffffff, false);
      box(0, 3.4f, 3.1f, 1.2f, 1.0f, 0.8f, 0, 0xffffffff, false);
      for (int s = -1; s <= 1; s += 2) {
        push(); translate(s * 2.05f, 1.9f, 0.6f); rotateZ(rad(s * (6 + Math.max(0, (float) Math.sin(t * 9)) * (frac(t / 5.0f) < 0.15f ? 25 : 0))));
        box(0, 0, 0, 0.3f, 1.8f, 3.0f, 6, 0xffffffff, false);
        pop();
      }
      push(); translate(0, 3.2f, -1.2f); rotateY(rad((float) Math.sin(t * 1.1f) * 15));
      box(0, 1.5f, 0, 3.0f, 2.8f, 2.8f, 0, 0xffffffff, false);
      box(0, 1.0f, -1.9f, 1.8f, 0.6f, 1.2f, 2, 0xffffffff, false);
      box(0, 0.65f, -1.7f, 1.4f, 0.3f, 0.8f, 6, 0xffffffff, false);
      float blink = frac(t / 3.3f) < 0.05f ? 0.15f : 1;
      for (int s = -1; s <= 1; s += 2) {
        box(s * 0.75f, 2.0f, -1.42f, 0.6f, 0.7f * blink, 0.1f, 3, 0xffffffff, false);
        box(s * 0.75f + 0.12f, 2.15f, -1.48f, 0.2f, 0.2f * blink, 0.05f, 5, 0xffffffff, true);
      }
      pop();
      // the squeak: a bubble rising from the beak every few seconds
      float sq = frac(t / 5.0f);
      if (sq < 0.3f) cube(0, 5.2f + sq * 8, -3.4f - sq * 2, 0.5f + sq, withAlpha(0xffd8f4ff, 1 - sq / 0.3f));
      pop();
    }

    /** Cactus: a potted cactus swaying, its arms waving hello and a pink flower on its head opening and closing. */
    private void cactus() {
      float t = this.t;
      push(); scale(0.85f);
      rotateY(rad((float) Math.sin(t * 0.5f) * 20));
      // the pot with a rim
      box(0, 1.1f, 0, 3.4f, 2.2f, 3.4f, 2, 0xffffffff, false);
      box(0, 2.4f, 0, 4.0f, 0.6f, 4.0f, 6, 0xffffffff, false);
      box(0, 2.68f, 0, 3.4f, 0.1f, 3.4f, 7, 0xffffffff, false);
      push(); translate(0, 2.7f, 0); rotateZ(rad((float) Math.sin(t * 1.3f) * 6)); rotateX(rad((float) Math.sin(t * 1.1f) * 4));
      box(0, 2.6f, 0, 2.4f, 5.2f, 2.4f, 0, 0xffffffff, false);
      for (int k = 0; k < 4; k++) box(0, 0.8f + k * 1.2f, -1.22f, 0.15f, 0.15f, 0.3f, 5, 0xffffffff, false);
      box(-0.55f, 3.8f, -1.22f, 0.45f, 0.55f, 0.1f, 3, 0xffffffff, false); box(0.55f, 3.8f, -1.22f, 0.45f, 0.55f, 0.1f, 3, 0xffffffff, false);
      box(0, 3.1f, -1.22f, 0.6f, 0.2f, 0.1f, 7, 0xffffffff, false);
      for (int s = -1; s <= 1; s += 2) {
        float wave = s > 0 ? Math.max(0, (float) Math.sin(t * 0.9f)) * ((float) Math.sin(t * 10) * 18 + 10) : 0;
        push(); translate(s * 1.2f, 2.2f + (s > 0 ? 0.6f : 0), 0); rotateZ(rad(s * wave));
        box(s * 0.8f, 0, 0, 1.6f, 0.9f, 0.9f, 0, 0xffffffff, false);
        box(s * 1.35f, 1.0f, 0, 0.9f, 2.0f, 0.9f, 0, 0xffffffff, false);
        pop();
      }
      // the flower on top: five petals opening and closing
      float open = 0.5f + 0.5f * (float) Math.sin(t * 0.8f);
      push(); translate(0, 5.3f, 0);
      box(0, 0.2f, 0, 0.7f, 0.5f, 0.7f, 2, 0xffffffff, true);
      for (int i = 0; i < 5; i++) {
        push(); rotateY(rad(i * 72)); rotateZ(rad(-20 - open * 50));
        box(0.8f, 0.3f, 0, 1.4f, 0.25f, 0.8f, 4, 0xffffffff, false);
        pop();
      }
      pop();
      pop();
      pop();
    }

    private void translate(float x, float y, float z) {
        m.translate(x, y, z);
    }

    private void rotateX(float a) {
        m.rotateX(a);
    }

    private void rotateY(float a) {
        m.rotateY(a);
    }

    private void rotateZ(float a) {
        m.rotateZ(a);
    }

    private void scale3(float x, float y, float z) {
        m.scale(x, y, z);
    }
    // </drop239-pets>

    // ------------------------------------------------------------------ primitives
    private void push() {
        stack.push(new Matrix4f(m));
    }

    private void pop() {
        m = stack.pop();
    }

    private void scale(float s) {
        m.scale(s);
    }

    private static float rad(float deg) {
        return (float) Math.toRadians(deg);
    }

    private static float frac(float v) {
        return v - (float) Math.floor(v);
    }

    /** Stable pseudo-random 0..1 for particle k. */
    private float hash(int k, int salt) {
        int h = k * 374761393 + salt * 668265263 + seed * 1274126177;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0xFFFFFF) / (float) 0xFFFFFF;
    }

    static int withAlpha(int argb, float a) {
        int al = Math.round(((argb >>> 24) & 0xFF) * Math.max(0, Math.min(1, a)));
        return (al << 24) | (argb & 0xFFFFFF);
    }

    static int lerpColor(int a, int b, float f) {
        f = Math.max(0, Math.min(1, f));
        int r = 0;
        for (int s = 0; s < 32; s += 8) {
            int ca = (a >>> s) & 0xFF, cb = (b >>> s) & 0xFF;
            r |= Math.round(ca + (cb - ca) * f) << s;
        }
        return r;
    }

    private static float[] cellUV(int cell) {
        float c = 32 / 128f, in = 0.6f / 128f;
        float u = (cell % 4) * c, v = (cell / 4) * c;
        return new float[]{u + in, v + in, u + c - in, v + c - in};
    }

    private final Vector3f tmp = new Vector3f();

    private void emit(float[] xyz, float[] uv, int color, boolean bright, float nx, float ny, float nz) {
        Quad q = new Quad();
        for (int i = 0; i < 4; i++) {
            m.transformPosition(xyz[i * 3], xyz[i * 3 + 1], xyz[i * 3 + 2], tmp);
            q.pos[i * 3] = tmp.x;
            q.pos[i * 3 + 1] = tmp.y;
            q.pos[i * 3 + 2] = tmp.z;
        }
        System.arraycopy(uv, 0, q.uv, 0, 8);
        Matrix3f n = m.normal(new Matrix3f());
        n.transform(tmp.set(nx, ny, nz));
        if (tmp.lengthSquared() > 0) tmp.normalize();
        q.nx = tmp.x;
        q.ny = tmp.y;
        q.nz = tmp.z;
        q.color = color;
        q.bright = bright;
        quads.add(q);
    }

    /** Axis-aligned box around (x, y, z); every face shows the whole cell. */
    private void box(float x, float y, float z, float w, float h, float d, int cell, int color, boolean bright) {
        float[] c = cellUV(cell);
        float x0 = x - w / 2, x1 = x + w / 2, y0 = y - h / 2, y1 = y + h / 2, z0 = z - d / 2, z1 = z + d / 2;
        float[] uv = {c[0], c[3], c[2], c[3], c[2], c[1], c[0], c[1]};
        emit(new float[]{x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0}, uv, color, bright, 0, 0, -1); // front (-Z)
        emit(new float[]{x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1}, uv, color, bright, 0, 0, 1);  // back
        emit(new float[]{x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0}, uv, color, bright, -1, 0, 0);
        emit(new float[]{x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1}, uv, color, bright, 1, 0, 0);
        emit(new float[]{x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0}, uv, color, bright, 0, 1, 0);  // top
        emit(new float[]{x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1}, uv, color, bright, 0, -1, 0);
    }

    /** Tiny tinted cube for particles (white cell, coloured by vertex colour). */
    private void cube(float x, float y, float z, float size, int color) {
        if ((color >>> 24) < 4) return;
        box(x, y, z, size, size, size, 5, color, true);
    }

    /** Free quad a-b-c-d with the cell sub-rectangle (fu0, fv0)-(fu1, fv1), fractions of the cell. */
    private void plane(float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz,
                       float dx, float dy, float dz, int cell, float fu0, float fv0, float fu1, float fv1, int color, boolean bright) {
        float[] c = cellUV(cell);
        float u0 = c[0] + (c[2] - c[0]) * fu0, u1 = c[0] + (c[2] - c[0]) * fu1;
        float v0 = c[1] + (c[3] - c[1]) * fv0, v1 = c[1] + (c[3] - c[1]) * fv1;
        Vector3f e1 = new Vector3f(bx - ax, by - ay, bz - az), e2 = new Vector3f(dx - ax, dy - ay, dz - az);
        Vector3f n = e1.cross(e2);
        emit(new float[]{ax, ay, az, bx, by, bz, cx, cy, cz, dx, dy, dz}, new float[]{u0, v0, u1, v0, u1, v1, u0, v1}, color, bright, n.x, n.y, n.z);
    }

    /** Flat ring in the XY plane using the bottom-half strip (u = angle + uOffset, v = inner -> outer). */
    private void ring(float rIn, float rOut, int segs, float uOffset, int color) {
        for (int i = 0; i < segs; i++) {
            float a0 = i * TAU / segs, a1 = (i + 1) * TAU / segs;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0), c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            float u0 = frac(i / (float) segs + uOffset), u1 = u0 + 1f / segs;
            emit(new float[]{c0 * rIn, s0 * rIn, 0, c1 * rIn, s1 * rIn, 0, c1 * rOut, s1 * rOut, 0, c0 * rOut, s0 * rOut, 0},
                    new float[]{u0, 0.505f, u1, 0.505f, u1, 0.995f, u0, 0.995f}, color, true, 0, 0, 1);
        }
    }

    /** UV sphere around the origin. */
    private void sphere(float r, int lat, int lon, int cell, int color, boolean bright) {
        float[] c = cellUV(cell);
        for (int i = 0; i < lat; i++) {
            float t0 = (float) Math.PI * i / lat, t1 = (float) Math.PI * (i + 1) / lat;
            for (int j = 0; j < lon; j++) {
                float p0 = TAU * j / lon, p1 = TAU * (j + 1) / lon;
                float[] a = sp(r, t0, p0), b = sp(r, t0, p1), d = sp(r, t1, p1), e = sp(r, t1, p0);
                float u0 = c[0] + (c[2] - c[0]) * j / lon, u1 = c[0] + (c[2] - c[0]) * (j + 1) / lon;
                float v0 = c[1] + (c[3] - c[1]) * i / lat, v1 = c[1] + (c[3] - c[1]) * (i + 1) / lat;
                float mt = (t0 + t1) / 2, mp = (p0 + p1) / 2;
                emit(new float[]{a[0], a[1], a[2], b[0], b[1], b[2], d[0], d[1], d[2], e[0], e[1], e[2]},
                        new float[]{u0, v0, u1, v0, u1, v1, u0, v1}, color, bright,
                        (float) (Math.sin(mt) * Math.cos(mp)), (float) Math.cos(mt), (float) (Math.sin(mt) * Math.sin(mp)));
            }
        }
    }

    private static float[] sp(float r, float theta, float phi) {
        return new float[]{(float) (r * Math.sin(theta) * Math.cos(phi)), (float) (r * Math.cos(theta)), (float) (r * Math.sin(theta) * Math.sin(phi))};
    }
}
