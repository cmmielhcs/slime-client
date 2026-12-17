package net.slimeclient.cosmetic;

import com.google.gson.JsonObject;

import java.util.Locale;

/**
 * A Slime+ nametag: a colour effect, a letter motion, two colours, bold and speed. The same maths
 * runs in the launcher's preview, so both look identical.
 */
public record NametagStyle(String color, String motion, int c1, int c2, boolean bold, float speed) {
    /** "chromatic" is unlocked by owning every ULTRA item (checked by the server too). */
    public static final String[] COLORS = {"white", "solid", "gradient", "rainbow", "metallic_gold", "metallic_silver", "pulse", "glitch",
            "fire", "ice", "toxic", "ocean", "sunset", "galaxy", "neon", "candy", "chromatic"};
    public static final String[] COLOR_NAMES = {"White", "Solid", "Gradient", "Rainbow", "Gold", "Silver", "Pulse", "Glitch",
            "Fire", "Ice", "Toxic", "Ocean", "Sunset", "Galaxy", "Neon", "Candy", "Chromatic"};
    /** Chromatic aberration: the red and cyan copies drawn left and right of every letter. */
    public static final int CHROMA_RED = 0xFFFF2A55, CHROMA_CYAN = 0xFF2AE8FF;
    public static final String[] MOTIONS = {"none", "wave", "bounce", "shake", "wobble", "pop", "float", "jelly", "spiral", "typewriter", "heartbeat", "drop"};
    public static final String[] MOTION_NAMES = {"None", "Wave", "Bounce", "Shake", "Wobble", "Pop", "Float", "Jelly", "Spiral", "Typewriter", "Heartbeat", "Drop"};

    public static final NametagStyle DEFAULT = new NametagStyle("rainbow", "wave", 0xFF7CFF6B, 0xFF3FA2FF, false, 1f);

    public static NametagStyle parse(JsonObject o) {
        if (o == null) return null;
        try {
            return new NametagStyle(o.get("color").getAsString(), o.get("motion").getAsString(),
                    hex(o.has("c1") ? o.get("c1").getAsString() : "#7CFF6B"), hex(o.has("c2") ? o.get("c2").getAsString() : "#3FA2FF"),
                    o.has("bold") && o.get("bold").getAsBoolean(), o.has("speed") ? o.get("speed").getAsFloat() : 1f);
        } catch (Exception e) {
            return null;
        }
    }

    public JsonObject toJson() {
        JsonObject o = new JsonObject();
        o.addProperty("color", color);
        o.addProperty("motion", motion);
        o.addProperty("c1", String.format(Locale.ROOT, "#%06X", c1 & 0xFFFFFF));
        o.addProperty("c2", String.format(Locale.ROOT, "#%06X", c2 & 0xFFFFFF));
        o.addProperty("bold", bold);
        o.addProperty("speed", speed);
        return o;
    }

    private static int hex(String s) {
        return 0xFF000000 | Integer.parseInt(s.substring(1), 16);
    }

    /** A nametag effect from the Item Shop (NametagFx) rather than a Slime+ colour. */
    public boolean isFx() {
        return NametagFx.handles(color);
    }

    /** Your own nametag as you see it (the Item Shop effects now take the colour picked in the nametag editor). */
    public static NametagStyle local(NametagStyle st) {
        return st;
    }

    public NametagStyle withColor(String v) { return new NametagStyle(v, motion, c1, c2, bold, speed); }
    public NametagStyle withMotion(String v) { return new NametagStyle(color, v, c1, c2, bold, speed); }
    public NametagStyle withC1(int v) { return new NametagStyle(color, motion, v, c2, bold, speed); }
    public NametagStyle withC2(int v) { return new NametagStyle(color, motion, c1, v, bold, speed); }
    public NametagStyle withBold(boolean v) { return new NametagStyle(color, motion, c1, c2, v, speed); }
    public NametagStyle withSpeed(float v) { return new NametagStyle(color, motion, c1, c2, bold, v); }

    // ------------------------------------------------------------------ per-letter effects

    private static float hash(int a, int b) {
        int h = a * 374761393 + b * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0x7FFFFFFF) / (float) 0x7FFFFFFF;
    }

    private static int lerp(int a, int b, float t) {
        t = Math.max(0, Math.min(1, t));
        int r = (int) (((a >> 16) & 255) + (((b >> 16) & 255) - ((a >> 16) & 255)) * t);
        int g = (int) (((a >> 8) & 255) + (((b >> 8) & 255) - ((a >> 8) & 255)) * t);
        int bl = (int) ((a & 255) + ((b & 255) - (a & 255)) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    /** Colour of letter {@code i} of {@code n} at time {@code t} (seconds). */
    public int colorAt(int i, int n, float t) {
        t *= speed;
        float f = n <= 1 ? 0 : i / (float) (n - 1);
        return switch (color) {
            case "solid" -> c1;
            case "gradient" -> lerp(c1, c2, 0.5f + 0.5f * (float) Math.sin(f * Math.PI * 2 - t * 2.2f));
            case "rainbow" -> 0xFF000000 | java.awt.Color.HSBtoRGB(((t * 0.25f + i * 0.06f) % 1f + 1f) % 1f, 0.62f, 1f);
            case "metallic_gold", "metallic_silver" -> {
                boolean gold = color.equals("metallic_gold");
                int dark = gold ? 0xFFB07A18 : 0xFF7E8894, mid = gold ? 0xFFF0C24A : 0xFFC9D1D9, hi = gold ? 0xFFFFF6D2 : 0xFFFFFFFF;
                int base = lerp(mid, dark, 0.5f + 0.5f * (float) Math.sin(i * 1.9f));
                float pos = ((t * 0.7f) % 1.8f - 0.4f) * n; // a shine sweeping across the name
                float band = (float) Math.exp(-((i - pos) * (i - pos)) / 2.5f);
                yield lerp(base, hi, band);
            }
            case "pulse" -> lerp(0xFF101010 | (c1 & 0xFFFFFF), c1, 0.55f + 0.45f * (float) Math.sin(t * 4 - i * 0.25f));
            case "glitch" -> hash(i, (int) (t * 12)) < 0.1f ? c2 : c1;
            // flames licking up the letters: deep red to orange to a yellow-white tip, flickering
            case "fire" -> {
                float k = 0.5f + 0.5f * (float) Math.sin(t * 7 - i * 0.9f) * (0.6f + 0.4f * hash(i, (int) (t * 10)));
                yield k < 0.5f ? lerp(0xFFB0120A, 0xFFFF6A10, k * 2) : lerp(0xFFFF6A10, 0xFFFFF0A0, (k - 0.5f) * 2);
            }
            // pale blue with a frosty glint running across
            case "ice" -> {
                float pos = ((t * 0.6f) % 1.6f - 0.3f) * n, band = (float) Math.exp(-((i - pos) * (i - pos)) / 1.8f);
                yield lerp(lerp(0xFF5FC8FF, 0xFFBFEFFF, 0.5f + 0.5f * (float) Math.sin(i * 1.3f + t)), 0xFFFFFFFF, band);
            }
            // slime green that bubbles: bright spots popping up and fading
            case "toxic" -> {
                float bub = hash(i, (int) (t * 3)) < 0.25f ? (float) Math.sin(((t * 3) % 1f) * Math.PI) : 0;
                yield lerp(lerp(0xFF2E9E1A, 0xFF7CFF4B, 0.5f + 0.5f * (float) Math.sin(t * 2 + i * 0.7f)), 0xFFE6FFB0, bub);
            }
            // deep blue to turquoise rolling through like waves
            case "ocean" -> lerp(0xFF0A4FD8, 0xFF3FF0E0, 0.5f + 0.5f * (float) Math.sin(t * 2.4f - i * 0.5f) * (float) Math.cos(t * 0.9f + i * 0.2f));
            // pink, orange and violet drifting along the name
            case "sunset" -> {
                float k = ((f * 0.8f + t * 0.18f) % 1f + 1f) % 1f * 3;
                yield k < 1 ? lerp(0xFFFF4F9A, 0xFFFF9A3C, k) : k < 2 ? lerp(0xFFFF9A3C, 0xFF8A4CFF, k - 1) : lerp(0xFF8A4CFF, 0xFFFF4F9A, k - 2);
            }
            // deep space purple and blue, with letters twinkling white like stars
            case "galaxy" -> {
                int base = lerp(0xFF3A1A8C, 0xFF2A6BFF, 0.5f + 0.5f * (float) Math.sin(t * 1.4f + i * 0.8f));
                float tw = hash(i * 13, (int) (t * 4)) < 0.12f ? (float) Math.sin(((t * 4) % 1f) * Math.PI) : 0;
                yield lerp(base, 0xFFFFFFFF, tw);
            }
            // a neon tube: your colour, glowing, with now and then a flicker
            case "neon" -> hash(3, (int) (t * 9)) < 0.06f ? lerp(c1, 0xFF101010, 0.6f) : lerp(c1, 0xFFFFFFFF, 0.18f + 0.12f * (float) Math.sin(t * 8));
            // your two colours as stripes sliding along
            case "candy" -> (((int) Math.floor(i * 0.5f + t * 2.5f)) & 1) == 0 ? c1 : c2;
            // nearly white with a faint hue drifting through it; the colour comes from the split copies
            case "chromatic" -> lerp(0xFFFFFFFF, 0xFF000000 | java.awt.Color.HSBtoRGB(((t * 0.12f + i * 0.04f) % 1f + 1f) % 1f, 1f, 1f), 0.18f);
            // the Item Shop effects, one colour per letter: for chat, the tab list, and until the full effect is drawn
            case "hazard" -> (((int) Math.floor(i * 0.5f + t * 2.5f)) & 1) == 0 ? 0xFFFFD21F : 0xFFC08A12;
            case "outline" -> lerp(c1, 0xFFFFFFFF, 0.18f);
            case "scanner" -> {
                float pos = (0.5f - 0.5f * (float) Math.cos(t / 3.6f * Math.PI * 2)) * (n - 1);
                yield lerp(lerp(0xFF8F8A99, c1, 0.15f), 0xFFFFFFFF, (float) Math.exp(-((i - pos) * (i - pos)) / 2f));
            }
            case "melt" -> lerp(c1, 0xFFFFFFFF, 0.08f);
            case "popshade" -> 0xFFF5F0FF;
            case "lava" -> {
                float k = 0.5f + 0.5f * (float) Math.sin(t * 1.6f - i * 0.7f);
                yield k < 0.5f ? lerp(0xFFFF2D5A, 0xFFFF7A1A, k * 2) : lerp(0xFFFF7A1A, 0xFFFFD43B, (k - 0.5f) * 2);
            }
            case "echo" -> {
                float s = (float) Math.sin(t / 2.4f * Math.PI * 2);
                yield lerp(0xFFF7F4FF, s > 0 ? c1 : NametagFx.alt(c1), 0.35f * Math.abs(s));
            }
            default -> 0xFFFFFFFF;
        };
    }

    /** How far (in pixels) the red and cyan copies split from letter {@code i}; 0 for every other effect. */
    public float chromaticSplit(int i, float t) {
        if (!color.equals("chromatic")) return 0;
        t *= speed;
        float base = 0.6f + 0.35f * (float) Math.sin(t * 3 + i * 0.5f);
        // now and then the whole name jolts apart for a moment
        float jolt = hash(7, (int) (t * 6)) < 0.12f ? 0.9f + hash(i, (int) (t * 24)) * 0.8f : 0;
        return base + jolt;
    }

    /** {dx, dy, scale} of letter {@code i} at time {@code t}. */
    public float[] offsetAt(int i, float t) {
        return offsetAt(i, 1, t);
    }

    /** {dx, dy, scale} of letter {@code i} of {@code n} at time {@code t}. */
    public float[] offsetAt(int i, int n, float t) {
        t *= speed;
        // the motion of the Item Shop effects, letter by letter (see NametagFx)
        if (color.equals("melt")) {
            float u = (((t - hash(i, 11) * 0.72f * 3.6f) % 3.6f) + 3.6f) % 3.6f / 1.15f;
            float[] mo = motionAt(i, n, t / speed);
            return new float[]{mo[0], mo[1] + (u < 1 ? (float) Math.pow(Math.sin(Math.PI * u), 1.4) * 2.6f : 0), mo[2]};
        }
        if (color.equals("popshade")) {
            float k = (((t / 2.6f - i * 0.085f) % 1f) + 1f) % 1f;
            float[] mo = motionAt(i, n, t / speed);
            return new float[]{mo[0], mo[1] + (k < 0.24f ? -2.6f * (float) Math.sin(Math.PI * k / 0.24f) : 0), mo[2]};
        }
        return motionAt(i, n, t / speed);
    }

    /** {dx, dy, scale} of letter {@code i} of {@code n} from the motion alone (also used on the Item Shop effects' letters). */
    public float[] motionAt(int i, int n, float t) {
        t *= speed;
        return switch (motion) {
            case "wave" -> new float[]{0, (float) Math.sin(t * 5 - i * 0.55f) * 1.6f, 1};
            case "bounce" -> new float[]{0, -Math.abs((float) Math.sin(t * 4 - i * 0.4f)) * 2.4f, 1};
            case "shake" -> {
                int frame = (int) (t * 20);
                yield new float[]{(hash(i, frame) - 0.5f) * 1.3f, (hash(i + 77, frame) - 0.5f) * 1.3f, 1};
            }
            case "wobble" -> new float[]{(float) Math.sin(t * 6 + i) * 0.8f, (float) Math.cos(t * 5 + i * 1.3f) * 0.8f, 1};
            case "pop" -> new float[]{0, 0, 1 + 0.3f * (float) Math.pow(Math.max(0, Math.sin(t * 3.5f - i * 0.45f)), 6)};
            // the whole name drifting gently up and down, the letters a touch apart
            case "float" -> new float[]{0, (float) Math.sin(t * 1.6f - i * 0.15f) * 1.2f, 1};
            // a squishy wave: letters swell and shrink one after another
            case "jelly" -> new float[]{0, 0, 1 + 0.16f * (float) Math.sin(t * 6 - i * 0.7f)};
            // each letter circling its spot
            case "spiral" -> new float[]{(float) Math.cos(t * 4 - i * 0.6f) * 0.9f, (float) Math.sin(t * 4 - i * 0.6f) * 0.9f, 1};
            // typed in letter by letter, held, then typed again
            case "typewriter" -> {
                float cycle = (t * 0.5f) % 1f * (n + 6);
                yield new float[]{0, 0, cycle >= i ? Math.min(1, (cycle - i) * 3) : 0};
            }
            // two quick beats, then a rest
            case "heartbeat" -> {
                float k = (t * 1.1f) % 1f;
                float beat = (float) (Math.exp(-Math.pow((k - 0.1f) / 0.05f, 2)) + 0.7f * Math.exp(-Math.pow((k - 0.3f) / 0.05f, 2)));
                yield new float[]{0, 0, 1 + 0.22f * beat};
            }
            // letters fall in from above one after another and bounce to rest, then again
            case "drop" -> {
                float k = (t * 0.45f) % 1f * (n * 0.12f + 1.2f) - i * 0.12f;
                float y = k < 0 ? -6 : k < 0.3f ? -6 * (1 - (k / 0.3f) * (k / 0.3f)) : k < 0.5f ? -1.4f * (float) Math.sin((k - 0.3f) / 0.2f * Math.PI) : 0;
                yield new float[]{0, y, k < 0 ? 0 : 1};
            }
            default -> new float[]{0, 0, 1};
        };
    }

    /** Glitch also nudges the flickering letters sideways. */
    public float glitchShift(int i, float t) {
        if (!color.equals("glitch")) return 0;
        t *= speed;
        return hash(i, (int) (t * 12)) < 0.1f ? (hash(i + 5, (int) (t * 12)) - 0.5f) * 3 : 0;
    }
}
