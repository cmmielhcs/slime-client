package net.slimeclient.cosmetic;

import java.util.List;

/**
 * The auras: real effects around the player instead of pixel planes – soft glowing sparks (camera-facing, bright in
 * the middle and fading out) and glowing ribbons, drawn additively so they light up the air. Everything is a pure
 * function of time and a per-player seed (no simulation state), so the launcher (renderer/aurafx.js) draws exactly
 * the same thing. Independent of Minecraft's render API (identical in every mod project).
 *
 * <p>Coordinates are blocks relative to the player's feet, +y up, world-aligned (the aura doesn't turn with the body).
 */
public final class AuraFx {
    private AuraFx() {}

    /** Receives the primitives of one frame. Colours are ARGB; alpha is the brightness of the additive light. */
    public interface Out {
        /** A soft round spark of light at (x, y, z) with radius r. */
        void glow(float x, float y, float z, float r, int argb);

        /** A glowing ribbon segment from a to b, w wide, colour fading from c1 to c2 along it. */
        void streak(float ax, float ay, float az, float bx, float by, float bz, float w, int c1, int c2);
    }

    private static final float TAU = (float) (Math.PI * 2);

    static float frac(float v) {
        return v - (float) Math.floor(v);
    }

    /** Stable pseudo-random 0..1 (the same integer hash as aurafx.js). */
    static float hash(int k, int salt) {
        int h = k * 374761393 + salt * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0xFFFFFF) / (float) 0xFFFFFF;
    }

    static int rgba(int r, int g, int b, float a) {
        return (Math.round(Math.max(0, Math.min(1, a)) * 255) << 24) | (r << 16) | (g << 8) | b;
    }

    private static int mix(int c1, int c2, float t) {
        t = Math.max(0, Math.min(1, t));
        int r = 0;
        for (int s = 0; s < 32; s += 8) {
            int a = (c1 >>> s) & 255, b = (c2 >>> s) & 255;
            r |= Math.round(a + (b - a) * t) << s;
        }
        return r;
    }

    private static float sin(double a) {
        return (float) Math.sin(a);
    }

    private static float cos(double a) {
        return (float) Math.cos(a);
    }

    /** A horizontal ring of ribbon segments at height y. */
    private static void ring(Out o, float y, float r, int segs, float w, int c, float phase, float tilt) {
        for (int i = 0; i < segs; i++) {
            float a0 = i * TAU / segs + phase, a1 = (i + 1) * TAU / segs + phase;
            o.streak(cos(a0) * r, y + sin(a0) * tilt, sin(a0) * r, cos(a1) * r, y + sin(a1) * tilt, sin(a1) * r, w, c, c);
        }
    }

    /**
     * One frame of an aura. {@code t} seconds, {@code seed} per player so two players' auras don't move in sync.
     * Modes: fallen, phoenix, matrix, void, gambler, chosen.
     */
    public static void build(String mode, float t, int seed, Out o) {
        int sd = seed & 1023;
        t += sd * 0.37f;
        // colour versions: "mode|lo|hi" plays the same aura recoloured from dark (lo) to bright (hi)
        if (mode.indexOf('|') > 0) {
            String[] p = mode.split("\\|");
            mode = p[0];
            if (p.length >= 3) {
                try {
                    o = tint(o, Integer.parseInt(p[1], 16), Integer.parseInt(p[2], 16));
                } catch (NumberFormatException ignored) {
                }
            }
        }
        switch (mode) {
            case "fallen" -> fallen(o, t, sd);
            case "phoenix" -> phoenix(o, t, sd);
            case "matrix" -> matrix(o, t, sd);
            case "void" -> voidAura(o, t, sd);
            case "gambler" -> gambler(o, t, sd);
            case "chosen" -> chosen(o, t, sd);
            case "ice" -> ice(o, t, sd);
            case "knight" -> knight(o, t, sd);
            // <drop239-cases>
            case "atom" -> atom(o, t, sd);
            case "aurora" -> aurora(o, t, sd);
            case "fireflies" -> fireflies(o, t, sd);
            case "lightning" -> lightning(o, t, sd);
            case "heartbeat" -> heartbeat(o, t, sd);
            case "galaxy" -> galaxy(o, t, sd);
            case "bubbles" -> bubbles(o, t, sd);
            case "runes" -> runes(o, t, sd);
            // </drop239-cases>
            case "firedragon" -> phoenix(o, t, sd);
            case "emdragon" -> knight(tint(o, 0x0B5A2A, 0xC8FFD8), t, sd);
            case "voiddragon" -> ice(tint(o, 0x2A2A2E, 0xF4F4F6), t, sd);
            default -> {}
        }
    }

    // <drop239-auras>
    // ------------------------------------------------------------------ 2.39f auras (tools/drop239/auras.src.js → aurafx.js + AuraFx.java)
    // Each one moves in its own way (no recolours of older auras). Colour locals are named c / c1 / col…, whole numbers nName.

    /** Atomic Orbit: a glowing nucleus at the chest, three tilted electron orbits turning, electrons racing round with tails. */
    private static void atom(Out o, float t, int sd) {
      float cy = 1.05f;
      o.glow(0, cy, 0, 0.42f + 0.06f * sin(t * 6), rgba(120, 220, 255, 0.4f));
      o.glow(0, cy, 0, 0.13f, rgba(255, 255, 255, 0.9f));
      for (int k = 0; k < 3; k++) {
        float tilt = 1.15f, yaw = k * TAU / 3.0f + t * 0.18f, R = 0.88f;
        float px = 0, py = 0, pz = 0;
        for (int i = 0; i <= 40; i++) {
          float a = i * TAU / 40.0f, lx = cos(a) * R, lz = sin(a) * R, ly = lz * sin(tilt), lz2 = lz * cos(tilt);
          float x = lx * cos(yaw) - lz2 * sin(yaw), z = lx * sin(yaw) + lz2 * cos(yaw), y = cy + ly;
          if (i > 0) o.streak(px, py, pz, x, y, z, 0.022f, rgba(110, 190, 255, 0.32f), rgba(110, 190, 255, 0.32f));
          px = x; py = y; pz = z;
        }
        for (int j = 0; j < 9; j++) {
          float a = t * (3.0f + k * 0.4f) + k * 2.1f - j * 0.085f, lx = cos(a) * R, lz = sin(a) * R, ly = lz * sin(tilt), lz2 = lz * cos(tilt);
          float x = lx * cos(yaw) - lz2 * sin(yaw), z = lx * sin(yaw) + lz2 * cos(yaw), y = cy + ly, f = 1 - j / 9.0f;
          int c = k == 0 ? rgba(120, 240, 255, 0.95f * f) : k == 1 ? rgba(255, 120, 230, 0.95f * f) : rgba(255, 230, 120, 0.95f * f);
          o.glow(x, y, z, 0.035f + 0.06f * f, c);
        }
      }
      // a faint shell of sparks blinking around the atom
      for (int i = 0; i < 10; i++) {
        float f = frac(t * 0.7f + hash(i, sd + 4)), a = hash(i, 5) * TAU, u = hash(i, 6) * 2 - 1, rr = 1.05f;
        if (f < 0.3f) o.glow(cos(a) * rr * 0.9f, cy + u * rr, sin(a) * rr * 0.9f, 0.04f, rgba(200, 240, 255, (0.3f - f) * 3));
      }
    }

    /** Aurora Curtain: a ring of hanging light curtains, green fading to violet, waves of brightness running round them. */
    private static void aurora(Out o, float t, int sd) {
      o.glow(0, 0.05f, 0, 1.0f, rgba(60, 255, 170, 0.14f));
      for (int i = 0; i < 40; i++) {
        float a = i * TAU / 40.0f + sin(t * 0.3f + i * 0.4f) * 0.05f, r = 0.78f + 0.09f * sin(i * 0.9f + t * 1.3f);
        float w1 = 0.5f + 0.5f * sin(i * 0.55f - t * 2.4f), w2 = 0.5f + 0.5f * sin(i * 0.23f + t * 1.1f);
        float h = 1.1f + 1.1f * w2, b = 0.2f + 0.8f * w1 * w1;
        float x = cos(a) * r, z = sin(a) * r, y0 = 0.25f + 0.22f * sin(i * 0.7f + t);
        o.streak(x, y0, z, x, y0 + h * 0.5f, z, 0.1f, rgba(40, 255, 150, 0.5f * b), rgba(110, 255, 220, 0.42f * b));
        o.streak(x, y0 + h * 0.5f, z, x, y0 + h, z, 0.1f, rgba(110, 255, 220, 0.42f * b), rgba(180, 90, 255, 0));
      }
      for (int i = 0; i < 12; i++) {
        float f = frac(t * 0.5f + hash(i, sd + 7)), a = hash(i, 8) * TAU;
        if (f < 0.35f) o.glow(cos(a) * 0.95f, 1.6f + hash(i, 9) * 0.9f, sin(a) * 0.95f, 0.04f, rgba(240, 255, 250, (0.35f - f) * 2.5f));
      }
    }

    /** Firefly Swarm: a cloud of fireflies wandering round the player on their own paths, each blinking in its own time. */
    private static void fireflies(Out o, float t, int sd) {
      for (int i = 0; i < 24; i++) {
        float s1 = 0.3f + hash(i, sd + 1) * 0.5f, s2 = 0.3f + hash(i, 2) * 0.6f, p = hash(i, 3) * TAU;
        float x = sin(t * s1 + p) * (0.55f + 0.4f * hash(i, 4)) + sin(t * s2 * 1.7f + p * 2) * 0.15f;
        float z = cos(t * s2 + p * 1.3f) * (0.55f + 0.4f * hash(i, 5));
        float y = 0.25f + hash(i, 6) * 1.9f + sin(t * (0.6f + s1) + p) * 0.25f;
        float bl = Math.max(0, sin(t * (1.2f + hash(i, 7)) + p * 3)), b = bl * bl;
        o.glow(x, y, z, 0.17f, rgba(200, 255, 90, 0.32f * b));
        o.glow(x, y, z, 0.035f, rgba(255, 255, 200, 0.35f + 0.65f * b));
      }
    }

    /** Lightning Cage: six charged posts round the player, arcs of lightning jumping between them, new ones ten times a second. */
    private static void lightning(Out o, float t, int sd) {
      o.glow(0, 1.0f, 0, 1.1f, rgba(90, 140, 255, 0.08f));
      for (int k = 0; k < 6; k++) {
        float a = k * TAU / 6.0f + t * 0.4f;
        o.glow(cos(a) * 0.78f, 0.1f, sin(a) * 0.78f, 0.1f, rgba(170, 210, 255, 0.85f));
        o.glow(cos(a) * 0.78f, 2.05f, sin(a) * 0.78f, 0.1f, rgba(170, 210, 255, 0.85f));
      }
      int nStep = ifloor(t * 10);
      for (int b = 0; b < 5; b++) {
        int nS = nStep * 7 + b * 31 + sd;
        if (hash(nS, 1) < 0.3f) continue;
        int nK = ifloor(hash(nS, 2) * 6), nK2 = nK + 1 + ifloor(hash(nS, 3) * 2);
        float a0 = nK * TAU / 6.0f + t * 0.4f, a1 = nK2 * TAU / 6.0f + t * 0.4f;
        float y0 = hash(nS, 4) < 0.5f ? 0.1f : 2.05f, y1 = hash(nS, 5) < 0.5f ? 0.1f : 2.05f;
        float px = cos(a0) * 0.78f, py = y0, pz = sin(a0) * 0.78f;
        for (int j = 1; j <= 7; j++) {
          float u = j / 7.0f, a = a0 + (a1 - a0) * u, r = 0.78f + (j < 7 ? (hash(nS, 10 + j) - 0.5f) * 0.3f : 0);
          float x = cos(a) * r, z = sin(a) * r, y = y0 + (y1 - y0) * u + (j < 7 ? (hash(nS, 20 + j) - 0.5f) * 0.35f : 0);
          o.streak(px, py, pz, x, y, z, 0.13f, rgba(90, 150, 255, 0.3f), rgba(90, 150, 255, 0.3f));
          o.streak(px, py, pz, x, y, z, 0.035f, rgba(230, 240, 255, 0.95f), rgba(230, 240, 255, 0.95f));
          px = x; py = y; pz = z;
        }
      }
    }

    /** Heartbeat: a heart-monitor line running round the chest, the chest light pulsing with the beat, rings rolling out on the ground. */
    private static void heartbeat(Out o, float t, int sd) {
      float ph = frac(t / 1.1f);
      float beat = (float) Math.exp(-ph * 14) + 0.6f * (float) Math.exp(-Math.max(0, ph - 0.18f) * 16) * (ph > 0.18f ? 1 : 0);
      o.glow(0, 1.15f, 0, 0.3f + 0.3f * beat, rgba(255, 40, 70, 0.22f + 0.5f * beat));
      float px = 0, py = 0, pz = 0;
      for (int i = 0; i <= 72; i++) {
        float u = i / 72.0f, a = u * TAU + t * 0.8f, q = frac(u * 3 - t * 0.9f);
        float spike = q < 0.04f ? q / 0.04f : q < 0.08f ? 1 - (q - 0.04f) / 0.04f * 1.7f : q < 0.11f ? -0.7f + (q - 0.08f) / 0.03f * 0.7f : 0;
        float bump = q > 0.2f && q < 0.32f ? sin((q - 0.2f) / 0.12f * 3.1416f) * 0.07f : 0;
        float x = cos(a) * 0.72f, z = sin(a) * 0.72f, y = 1.1f + spike * 0.3f + bump;
        float f = 0.35f + 0.65f * (1 - q);
        if (i > 0) o.streak(px, py, pz, x, y, z, 0.045f, rgba(255, 70, 95, 0.9f * f), rgba(255, 70, 95, 0.9f * f));
        px = x; py = y; pz = z;
      }
      ring(o, 0.05f, 0.3f + ph * 1.5f, 36, 0.05f, rgba(255, 60, 90, 0.7f * (1 - ph)), 0, 0);
      ring(o, 0.05f, 0.3f + frac(ph + 0.5f) * 1.5f, 36, 0.035f, rgba(255, 60, 90, 0.35f * (1 - frac(ph + 0.5f))), 0, 0);
    }

    /** Galaxy Disc: a spiral galaxy turning flat under the player's feet, a bright core and three arms of stars. */
    private static void galaxy(Out o, float t, int sd) {
      o.glow(0, 0.06f, 0, 0.32f, rgba(255, 230, 200, 0.6f));
      o.glow(0, 0.05f, 0, 1.25f, rgba(120, 80, 255, 0.16f));
      for (int arm = 0; arm < 3; arm++) {
        for (int i = 0; i < 28; i++) {
          float u = i / 28.0f, r = 0.12f + u * 1.1f, a = arm * TAU / 3.0f + u * 3.4f - t * 0.5f + (hash(i + arm * 40, sd) - 0.5f) * 0.35f;
          float x = cos(a) * r, z = sin(a) * r, y = 0.04f + (hash(i, arm + 9) - 0.5f) * 0.05f;
          float tw = 0.55f + 0.45f * sin(t * 4 + i * 1.7f + arm);
          int c = mix(rgba(255, 240, 220, 0.95f), rgba(140, 110, 255, 0.55f), u);
          o.glow(x, y, z, 0.03f + 0.03f * (1 - u), mix(c, rgba(60, 40, 160, 0), 1 - tw));
          if (i % 3 == 0) o.glow(x, y, z, 0.14f, rgba(170, 120, 255, 0.08f * tw));
        }
      }
      // dust rising a little off the disc
      for (int i = 0; i < 10; i++) {
        float q = frac(t * 0.3f + hash(i, sd + 3)), a = hash(i, 4) * TAU + t * 0.5f, r = 0.3f + hash(i, 5) * 0.8f;
        o.glow(cos(a) * r, 0.05f + q * 0.6f, sin(a) * r, 0.03f, rgba(220, 200, 255, 0.6f * (1 - q)));
      }
    }

    /** Bubble Column: soap bubbles drifting up round the player, wobbling, catching the light, popping at the top. */
    private static void bubbles(Out o, float t, int sd) {
      for (int i = 0; i < 16; i++) {
        float q = frac(t * (0.22f + hash(i, 1) * 0.18f) + hash(i, sd + 2)), a = hash(i, 3) * TAU, r = 0.5f + hash(i, 4) * 0.4f;
        float x = cos(a) * r + sin(t * 3 + i) * 0.06f, z = sin(a) * r + cos(t * 2.6f + i) * 0.06f, y = q * 2.5f;
        float s = 0.06f + hash(i, 5) * 0.07f + q * 0.03f, fade = q < 0.88f ? Math.min(1, q * 8) : 0;
        if (fade > 0) {
          o.glow(x, y, z, s * 1.5f, rgba(120, 220, 255, 0.12f * fade));
          // two light circles across each other: the bubble's outline from any side
          float px = x + s, py = y, qz = z + s;
          for (int j = 1; j <= 8; j++) {
            float b = j * TAU / 8.0f;
            int c1 = j % 2 == 0 ? rgba(170, 240, 255, 0.55f * fade) : rgba(255, 190, 240, 0.55f * fade);
            float nx = x + cos(b) * s, ny = y + sin(b) * s, nz = z + cos(b) * s;
            o.streak(px, py, z, nx, ny, z, 0.016f, c1, c1);
            o.streak(x, py, qz, x, ny, nz, 0.016f, c1, c1);
            px = nx; py = ny; qz = nz;
          }
          o.glow(x - s * 0.35f, y + s * 0.4f, z, s * 0.35f, rgba(255, 255, 255, 0.7f * fade));
        } else {
          // pop: a quick ring of sparkles
          float k = (q - 0.88f) / 0.12f;
          for (int j = 0; j < 6; j++) {
            float b = j * TAU / 6.0f;
            o.glow(x + cos(b) * s * (1 + k * 3), y + sin(b) * s * (1 + k * 3), z, 0.025f, rgba(230, 250, 255, 0.9f * (1 - k)));
          }
        }
      }
    }

    /** Rune Orbit: glowing runes circling the player at three heights, each a little glyph of light, a rune circle at the feet. */
    private static void runes(Out o, float t, int sd) {
      ring(o, 0.05f, 0.85f, 40, 0.03f, rgba(170, 110, 255, 0.45f), t * 0.2f, 0);
      ring(o, 0.05f, 0.7f, 40, 0.02f, rgba(170, 110, 255, 0.3f), -t * 0.3f, 0);
      for (int k = 0; k < 7; k++) {
        float a = k * TAU / 7.0f + t * 0.6f * (k % 2 == 0 ? 1 : -1), cy = 0.45f + (k % 3) * 0.6f + sin(t * 1.5f + k) * 0.08f, r = 0.82f;
        float cx = cos(a) * r, cz = sin(a) * r, tx = -sin(a), tz = cos(a), gl = 0.6f + 0.4f * sin(t * 3 + k);
        o.glow(cx, cy, cz, 0.22f, rgba(150, 80, 255, 0.14f * gl));
        for (int s = 0; s < 4; s++) {
          int nU0 = ifloor(hash(k * 8 + s, 11) * 3) - 1, nV0 = ifloor(hash(k * 8 + s, 12) * 3) - 1;
          int nU1 = ifloor(hash(k * 8 + s, 13) * 3) - 1, nV1 = ifloor(hash(k * 8 + s, 14) * 3) - 1;
          if (nU0 == nU1 && nV0 == nV1) continue;
          o.streak(cx + tx * nU0 * 0.09f, cy + nV0 * 0.12f, cz + tz * nU0 * 0.09f, cx + tx * nU1 * 0.09f, cy + nV1 * 0.12f, cz + tz * nU1 * 0.09f, 0.03f,
            rgba(200, 140, 255, 0.9f * gl), rgba(200, 140, 255, 0.9f * gl));
        }
      }
    }

    private static int ifloor(float v) {
        return (int) Math.floor(v);
    }
    // </drop239-auras>

    /** The same movement in other colours: bright parts go to {@code hi}, dark ones to {@code lo}. */
    private static Out tint(Out o, int lo, int hi) {
        return new Out() {
            private int c(int argb) {
                float l = (0.3f * ((argb >> 16) & 255) + 0.59f * ((argb >> 8) & 255) + 0.11f * (argb & 255)) / 255;
                return (argb & 0xFF000000) | (mix(lo, hi, l) & 0xFFFFFF);
            }

            @Override
            public void glow(float x, float y, float z, float r, int argb) {
                o.glow(x, y, z, r, c(argb));
            }

            @Override
            public void streak(float ax, float ay, float az, float bx, float by, float bz, float w, int c1, int c2) {
                o.streak(ax, ay, az, bx, by, bz, w, c(c1), c(c2));
            }
        };
    }

    /** Fallen Angel: silver wisps spiralling down, ash feathers drifting, a cold mist at the feet. */
    private static void fallen(Out o, float t, int sd) {
        o.glow(0, 0.05f, 0, 0.95f, rgba(120, 130, 160, 0.22f));
        o.glow(0, 1.0f, 0, 1.0f, rgba(150, 158, 185, 0.08f));
        for (int w = 0; w < 3; w++) {
            float px = 0, py = 0, pz = 0;
            for (int k = 0; k <= 16; k++) {
                float u = k / 16f, a = t * 0.7f + w * TAU / 3 + u * 3.6f, r = 0.5f + 0.1f * sin(u * 6 + t + w);
                float x = cos(a) * r, y = 2.15f - u * 2.1f, z = sin(a) * r;
                if (k > 0) o.streak(px, py, pz, x, y, z, 0.07f, rgba(225, 230, 245, 0.55f * (1 - u + 0.1f)), rgba(200, 206, 225, 0.5f * (1 - u)));
                px = x; py = y; pz = z;
            }
        }
        for (int i = 0; i < 18; i++) {
            float q = frac(t * 0.16f + hash(i, sd + 1)), a = hash(i, 2) * TAU + q * 1.6f, r = 0.35f + 0.45f * hash(i, 3);
            float x = cos(a) * r + sin(t * 2 + i) * 0.06f, y = 2.3f - q * 2.35f, z = sin(a) * r, f = sin(Math.PI * q);
            float sway = sin(t * 2.4f + i) * 0.5f;
            o.streak(x - sway * 0.05f, y + 0.06f, z, x + sway * 0.05f, y - 0.06f, z, 0.045f, rgba(235, 238, 250, 0.8f * f), rgba(160, 166, 186, 0.6f * f));
            o.glow(x, y, z, 0.07f, rgba(210, 216, 235, 0.3f * f));
        }
        for (int i = 0; i < 14; i++) {
            float a = i * TAU / 14 + t * 0.2f, p = 0.5f + 0.5f * sin(t * 1.4f + i * 1.3f);
            o.glow(cos(a) * 0.55f, 0.06f, sin(a) * 0.55f, 0.2f, rgba(160, 170, 200, 0.18f * p));
        }
        for (int i = 0; i < 6; i++) {
            float f = frac(t * 0.9f + hash(i, 7)), a = hash(i, 8) * TAU;
            if (f < 0.25f) o.glow(cos(a) * 0.5f, 0.3f + hash(i, 9) * 1.7f, sin(a) * 0.5f, 0.05f, rgba(255, 255, 255, (0.25f - f) * 4));
        }
    }

    /** Phoenix: tongues of fire licking up around the body, embers rising, a ring of heat rolling up. */
    private static void phoenix(Out o, float t, int sd) {
        o.glow(0, 0.05f, 0, 1.0f, rgba(255, 90, 20, 0.3f));
        o.glow(0, 1.0f, 0, 1.15f, rgba(255, 120, 40, 0.12f));
        for (int i = 0; i < 12; i++) {
            float a = i * TAU / 12 + t * 0.25f + hash(i, sd) * 0.4f, r = 0.42f + 0.06f * sin(i * 2.1f);
            float h = (0.7f + 0.55f * (0.5f + 0.5f * sin(t * 3.1f + i * 1.7f))) * (i % 2 == 0 ? 1.5f : 1.1f);
            float px = cos(a) * r, py = 0.02f, pz = sin(a) * r;
            for (int k = 1; k <= 8; k++) {
                float u = k / 8f, sway = sin(t * 6.5f + k * 0.8f + i) * 0.07f * u;
                float rr = r * (1 - 0.35f * u);
                float x = cos(a + sway) * rr, y = 0.02f + u * h, z = sin(a + sway) * rr;
                int c1 = mix(rgba(255, 244, 170, 0.95f), rgba(255, 106, 26, 0.8f), (u - 0.125f) * 1.4f);
                int c2 = mix(rgba(255, 106, 26, 0.8f), rgba(200, 30, 20, 0), u * 1.1f);
                o.streak(px, py, pz, x, y, z, 0.14f * (1 - u * 0.75f), c1, c2);
                px = x; py = y; pz = z;
            }
        }
        for (int i = 0; i < 28; i++) {
            float q = frac(t * 0.55f + hash(i, sd + 3)), a = hash(i, 4) * TAU + q * 1.2f, r = 0.25f + 0.45f * hash(i, 5);
            float x = cos(a) * r + sin(q * 9 + i) * 0.05f, y = q * 2.6f, z = sin(a) * r;
            o.glow(x, y, z, 0.05f * (1 - q) + 0.015f, mix(rgba(255, 240, 160, 1), rgba(255, 90, 20, 0.7f), q));
        }
        ring(o, frac(t * 0.45f) * 2.1f, 0.5f, 18, 0.05f, rgba(255, 150, 50, 0.6f * (1 - frac(t * 0.45f))), t, 0);
    }

    /** Matrix: streams of glowing code falling around the player, a scan ring sweeping up and down. */
    private static void matrix(Out o, float t, int sd) {
        o.glow(0, 0.05f, 0, 0.9f, rgba(30, 220, 100, 0.2f));
        int streams = 16;
        for (int i = 0; i < streams; i++) {
            float a = i * TAU / streams + hash(i, sd) * 0.3f, r = 0.55f + 0.12f * hash(i, 11);
            float sp = 0.35f + 0.4f * hash(i, 12), head = 2.5f - frac(t * sp + hash(i, 13)) * 3.0f;
            float x = cos(a) * r, z = sin(a) * r;
            for (int k = 0; k < 8; k++) {
                float y = head + k * 0.13f;
                if (y < 0.02f || y > 2.4f) continue;
                boolean on = hash(i * 31 + k, (int) Math.floor(t * 9 + i)) > 0.25f;
                if (!on && k > 0) continue;
                float fade = 1 - k / 8f;
                if (k == 0) o.glow(x, y, z, 0.06f, rgba(216, 255, 228, 1));
                else o.glow(x, y, z, 0.042f, rgba(61, 255, 138, 0.85f * fade));
            }
            if (head > -0.9f) o.streak(x, Math.max(0.02f, head), z, x, Math.max(0.02f, Math.min(2.4f, head + 1.05f)), z, 0.03f, rgba(61, 255, 138, 0.35f), rgba(11, 122, 50, 0));
        }
        float sy = (sin(t * 1.15f) * 0.5f + 0.5f) * 1.95f + 0.05f;
        ring(o, sy, 0.62f, 24, 0.04f, rgba(61, 255, 138, 0.7f), 0, 0);
        ring(o, sy, 0.66f, 24, 0.12f, rgba(25, 196, 88, 0.15f), 0, 0);
    }

    /** Void: two dark-violet spirals whirling up around the body, light being pulled in, a deep core glow. */
    private static void voidAura(Out o, float t, int sd) {
        o.glow(0, 0.9f, 0, 1.2f, rgba(70, 20, 140, 0.16f));
        o.glow(0, 0.05f, 0, 0.8f, rgba(140, 60, 255, 0.25f));
        for (int w = 0; w < 2; w++) {
            float px = 0, py = 0, pz = 0;
            for (int k = 0; k <= 24; k++) {
                float u = k / 24f, a = -t * 2.3f + u * 9.5f + w * (float) Math.PI, r = 0.32f + 0.3f * sin(u * Math.PI);
                float x = cos(a) * r, y = u * 2.1f, z = sin(a) * r;
                if (k > 0) o.streak(px, py, pz, x, y, z, 0.09f, mix(rgba(255, 77, 216, 0.7f), rgba(106, 53, 208, 0.8f), u),
                        mix(rgba(165, 116, 255, 0.7f), rgba(60, 20, 140, 0.2f), u));
                px = x; py = y; pz = z;
            }
        }
        for (int i = 0; i < 24; i++) {
            float q = frac(t * 0.5f + hash(i, sd + 5)), r = 1.15f * (1 - q) + 0.12f, a = hash(i, 6) * TAU + q * 4.5f;
            float y = 0.15f + hash(i, 7) * 1.8f + sin(q * 5 + i) * 0.1f;
            o.glow(cos(a) * r, y, sin(a) * r, 0.045f, rgba(205, 184, 255, sin(Math.PI * q)));
        }
        for (int i = 0; i < 8; i++) {
            float f = frac(t * 0.7f + hash(i, 9)), a = hash(i, 10) * TAU, r = 0.6f + hash(i, 12) * 0.5f;
            if (f < 0.3f) o.glow(cos(a) * r, 0.2f + hash(i, 11) * 1.9f, sin(a) * r, 0.04f, rgba(255, 255, 255, (0.3f - f) * 3));
        }
    }

    /** High Roller: gold coins orbiting and raining, a felt-green glow at the feet, card-red sparks. */
    private static void gambler(Out o, float t, int sd) {
        o.glow(0, 0.05f, 0, 0.95f, rgba(22, 150, 70, 0.25f));
        for (int i = 0; i < 7; i++) {
            float a = i * TAU / 7 + t * 0.9f, y = 1.0f + sin(a * 2 + t) * 0.18f;
            float x = cos(a) * 0.72f, z = sin(a) * 0.72f, spin = Math.abs(cos(t * 3 + i));
            o.glow(x, y, z, 0.12f, rgba(255, 201, 77, 0.35f));
            o.streak(x, y - 0.06f, z, x, y + 0.06f, z, 0.03f + 0.09f * spin, rgba(255, 228, 120, 0.95f), rgba(214, 150, 30, 0.95f));
        }
        for (int i = 0; i < 12; i++) {
            float q = frac(t * 0.35f + hash(i, sd + 2)), a = hash(i, 3) * TAU, r = 0.3f + 0.4f * hash(i, 4);
            float x = cos(a) * r, y = 2.4f - q * 2.4f, z = sin(a) * r, spin = Math.abs(cos(t * 5 + i));
            o.streak(x, y - 0.045f, z, x, y + 0.045f, z, 0.02f + 0.07f * spin, rgba(255, 220, 110, 0.9f * sin(Math.PI * q)), rgba(200, 140, 30, 0.9f * sin(Math.PI * q)));
        }
        for (int i = 0; i < 20; i++) {
            float a = i * TAU / 20 + t * 0.15f;
            o.glow(cos(a) * 0.6f, 0.05f, sin(a) * 0.6f, 0.13f, rgba(30, 170, 80, 0.2f + 0.15f * sin(t * 2 + i)));
        }
        for (int i = 0; i < 10; i++) {
            float q = frac(t * 0.5f + hash(i, 15)), a = hash(i, 16) * TAU;
            o.glow(cos(a) * 0.5f, q * 2.2f, sin(a) * 0.5f, 0.035f, i % 2 == 0 ? rgba(240, 50, 60, sin(Math.PI * q)) : rgba(255, 255, 255, sin(Math.PI * q)));
        }
    }

    /** The Chosen One: pillars of light, a halo over the head, golden motes floating up, a holy glow. */
    private static void chosen(Out o, float t, int sd) {
        o.glow(0, 1.0f, 0, 1.15f, rgba(255, 214, 92, 0.13f));
        o.glow(0, 0.05f, 0, 0.9f, rgba(255, 230, 150, 0.28f));
        for (int i = 0; i < 6; i++) {
            float a = i * TAU / 6 + 0.5f + t * 0.08f, p = 0.5f + 0.5f * sin(t * 1.6f + i * 2.1f);
            float x = cos(a) * 0.62f, z = sin(a) * 0.62f;
            o.streak(x, 0.0f, z, x, 2.7f, z, 0.1f, rgba(255, 236, 170, 0.55f * p), rgba(255, 214, 92, 0));
            o.streak(x, 0.0f, z, x, 1.6f, z, 0.03f, rgba(255, 255, 255, 0.7f * p), rgba(255, 240, 200, 0));
        }
        ring(o, 2.12f, 0.27f, 20, 0.045f, rgba(255, 228, 140, 0.95f), t * 0.6f, 0.03f);
        ring(o, 2.12f, 0.27f, 20, 0.13f, rgba(255, 214, 92, 0.25f), t * 0.6f, 0.03f);
        for (int i = 0; i < 26; i++) {
            float q = frac(t * 0.22f + hash(i, sd + 7)), a = hash(i, 8) * TAU + q * 0.8f, r = 0.2f + 0.55f * hash(i, 9);
            float x = cos(a) * r, y = q * 2.5f, z = sin(a) * r, f = sin(Math.PI * q);
            o.glow(x, y, z, 0.04f + 0.03f * f, i % 3 == 0 ? rgba(255, 255, 255, f) : rgba(255, 214, 92, 0.9f * f));
        }
    }

    /** A six-armed snowflake of light in the vertical plane turned by {@code a} around y. */
    private static void flake(Out o, float x, float y, float z, float r, float spin, float a, int c) {
        for (int k = 0; k < 3; k++) {
            float b = spin + k * (float) Math.PI / 3, dx = cos(b) * r, dy = sin(b) * r;
            o.streak(x - dx * cos(a), y - dy, z - dx * sin(a), x + dx * cos(a), y + dy, z + dx * sin(a), r * 0.35f, c, c);
        }
    }

    /** Ice Dragon: frosty mist in three blues around the body, snowflakes falling, flakes circling outside and sinking. */
    private static void ice(Out o, float t, int sd) {
        o.glow(0, 0.05f, 0, 1.0f, rgba(120, 200, 255, 0.24f));
        o.glow(0, 1.0f, 0, 1.15f, rgba(90, 160, 240, 0.1f));
        // mist: slow swirling breaths of frost close around the body
        for (int i = 0; i < 16; i++) {
            float q = frac(t * 0.12f + hash(i, sd + 21)), a = hash(i, 22) * TAU + t * 0.3f, r = 0.42f + 0.18f * hash(i, 23);
            float y = 0.1f + q * 2.0f, f = sin(Math.PI * q);
            int c = i % 3 == 0 ? rgba(214, 242, 255, 0.16f * f) : i % 3 == 1 ? rgba(110, 190, 255, 0.14f * f) : rgba(60, 120, 220, 0.12f * f);
            o.glow(cos(a) * r, y, sin(a) * r, 0.28f, c);
        }
        // snowflakes falling and turning
        for (int i = 0; i < 18; i++) {
            float q = frac(t * 0.2f + hash(i, sd + 24)), a = hash(i, 25) * TAU + q * 1.4f, r = 0.3f + 0.5f * hash(i, 26);
            float x = cos(a) * r + sin(t * 1.7f + i) * 0.08f, y = 2.4f - q * 2.4f, z = sin(a) * r, f = sin(Math.PI * q);
            flake(o, x, y, z, 0.07f, t * 1.3f + i, a, rgba(235, 248, 255, 0.85f * f));
            o.glow(x, y, z, 0.08f, rgba(160, 220, 255, 0.25f * f));
        }
        // flakes circling further out and slowly sinking
        for (int i = 0; i < 10; i++) {
            float q = frac(t * 0.1f + hash(i, sd + 27)), a = i * TAU / 10 + t * 0.6f, r = 0.85f + 0.08f * sin(t + i);
            float y = 2.2f - q * 2.1f, f = sin(Math.PI * q);
            o.glow(cos(a) * r, y, sin(a) * r, 0.05f, rgba(225, 245, 255, 0.95f * f));
        }
        // bright sparkles
        for (int i = 0; i < 8; i++) {
            float f = frac(t * 0.8f + hash(i, 28)), a = hash(i, 29) * TAU, r = 0.35f + hash(i, 30) * 0.45f;
            if (f < 0.25f) {
                float x = cos(a) * r, y = 0.2f + hash(i, 31) * 1.9f, z = sin(a) * r, k = (0.25f - f) * 4;
                o.streak(x - 0.08f, y, z, x + 0.08f, y, z, 0.02f, rgba(255, 255, 255, k), rgba(255, 255, 255, k));
                o.streak(x, y - 0.08f, z, x, y + 0.08f, z, 0.02f, rgba(255, 255, 255, k), rgba(255, 255, 255, k));
            }
        }
    }

    /** Knight: a golden glow from bronze to light gold, small swords rising, golden motes spiralling up, a turning seal on the ground. */
    private static void knight(Out o, float t, int sd) {
        o.glow(0, 0.05f, 0, 1.0f, rgba(232, 184, 74, 0.24f));
        o.glow(0, 1.0f, 0, 1.1f, rgba(168, 116, 42, 0.1f));
        // the seal on the ground: two rings, ticks between them, four swords pointing out
        float rot = t * 0.35f, pulse = 0.55f + 0.2f * sin(t * 2.2f);
        ring(o, 0.04f, 0.88f, 32, 0.07f, rgba(232, 184, 74, 0.8f * pulse), rot, 0);
        ring(o, 0.04f, 0.66f, 28, 0.035f, rgba(168, 116, 42, 0.8f * pulse), rot, 0);
        for (int i = 0; i < 16; i++) {
            float a = i * TAU / 16 + rot;
            o.streak(cos(a) * 0.7f, 0.04f, sin(a) * 0.7f, cos(a) * 0.82f, 0.04f, sin(a) * 0.82f, 0.03f, rgba(255, 233, 168, 0.8f * pulse), rgba(255, 233, 168, 0.8f * pulse));
        }
        for (int i = 0; i < 4; i++) {
            float a = i * TAU / 4 + rot, ca = cos(a), sa = sin(a);
            o.streak(ca * 0.2f, 0.045f, sa * 0.2f, ca * 0.58f, 0.045f, sa * 0.58f, 0.045f, rgba(223, 230, 240, 0.85f * pulse), rgba(223, 230, 240, 0.5f * pulse));
            o.streak(ca * 0.27f - sa * 0.09f, 0.045f, sa * 0.27f + ca * 0.09f, ca * 0.27f + sa * 0.09f, 0.045f, sa * 0.27f - ca * 0.09f, 0.04f,
                    rgba(232, 184, 74, 0.9f * pulse), rgba(232, 184, 74, 0.9f * pulse));
        }
        o.glow(0, 0.05f, 0, 0.12f, rgba(255, 216, 106, 0.9f * pulse));
        // little swords rising
        for (int i = 0; i < 9; i++) {
            float q = frac(t * 0.28f + hash(i, sd + 41)), a = hash(i, 42) * TAU + t * 0.2f, r = 0.55f + 0.35f * hash(i, 43);
            float x = cos(a) * r, y = q * 2.5f, z = sin(a) * r, f = sin(Math.PI * q);
            float gx = 0.06f * cos(a + 1.57f), gz = 0.06f * sin(a + 1.57f);
            o.streak(x, y - 0.12f, z, x, y + 0.14f, z, 0.035f, rgba(223, 230, 240, 0.9f * f), rgba(255, 255, 255, 0.9f * f));
            o.streak(x - gx, y - 0.12f, z - gz, x + gx, y - 0.12f, z + gz, 0.03f, rgba(232, 184, 74, f), rgba(232, 184, 74, f));
            o.streak(x, y - 0.12f, z, x, y - 0.2f, z, 0.03f, rgba(120, 70, 30, f), rgba(120, 70, 30, f));
        }
        // golden motes spiralling up
        for (int i = 0; i < 22; i++) {
            float q = frac(t * 0.3f + hash(i, sd + 44)), a = hash(i, 45) * TAU + q * 4, r = 0.3f + 0.4f * hash(i, 46);
            float f = sin(Math.PI * q);
            int c = i % 4 == 0 ? rgba(255, 244, 204, f) : i % 4 == 1 ? rgba(255, 216, 106, 0.9f * f) : i % 4 == 2 ? rgba(217, 162, 58, 0.85f * f) : rgba(138, 90, 28, 0.8f * f);
            o.glow(cos(a) * r, q * 2.4f, sin(a) * r, 0.045f, c);
        }
    }

    // ------------------------------------------------------------------ cubes (Target crystals, death effects)
    /** A unit cube scaled to (sx, sy, sz), turned (Euler XYZ) and moved to (x, y, z). */
    static void cube(List<CompanionModel.Quad> out, float x, float y, float z, float sx, float sy, float sz, float rx, float ry, float rz, int color) {
        org.joml.Matrix4f m = new org.joml.Matrix4f().translate(x, y, z).rotateXYZ(rx, ry, rz).scale(sx, sy, sz);
        float[][] faces = {
                {0.5f, -0.5f, -0.5f, 0.5f, 0.5f, -0.5f, 0.5f, 0.5f, 0.5f, 0.5f, -0.5f, 0.5f},
                {-0.5f, -0.5f, 0.5f, -0.5f, 0.5f, 0.5f, -0.5f, 0.5f, -0.5f, -0.5f, -0.5f, -0.5f},
                {-0.5f, 0.5f, -0.5f, -0.5f, 0.5f, 0.5f, 0.5f, 0.5f, 0.5f, 0.5f, 0.5f, -0.5f},
                {-0.5f, -0.5f, 0.5f, -0.5f, -0.5f, -0.5f, 0.5f, -0.5f, -0.5f, 0.5f, -0.5f, 0.5f},
                {-0.5f, -0.5f, 0.5f, 0.5f, -0.5f, 0.5f, 0.5f, 0.5f, 0.5f, -0.5f, 0.5f, 0.5f},
                {0.5f, -0.5f, -0.5f, -0.5f, -0.5f, -0.5f, -0.5f, 0.5f, -0.5f, 0.5f, 0.5f, -0.5f},
        };
        org.joml.Vector3f v = new org.joml.Vector3f();
        for (float[] f : faces) {
            CompanionModel.Quad q = new CompanionModel.Quad();
            for (int k = 0; k < 4; k++) {
                m.transformPosition(v.set(f[k * 3], f[k * 3 + 1], f[k * 3 + 2]));
                q.pos[k * 3] = v.x;
                q.pos[k * 3 + 1] = v.y;
                q.pos[k * 3 + 2] = v.z;
                q.uv[k * 2] = 0.5f;
                q.uv[k * 2 + 1] = 0.5f;
            }
            // unlit like the page's basic material: every face lit as if it faced up
            q.nx = 0;
            q.ny = 1;
            q.nz = 0;
            q.color = color;
            q.bright = true;
            out.add(q);
        }
    }
}
