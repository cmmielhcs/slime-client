package net.slimeclient.lyrics;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.module.impl.LyricsModule;
import net.slimeclient.module.impl.SkyModule;
import net.slimeclient.render.SlimeSky;
import net.slimeclient.util.Render2D;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Lyrics written big into the sky: the line bends along an arc on a huge sphere around you, each word fading in as it
 * is sung. It really hangs far away in the world, so near hills and trees stand in front of it.
 */
final class SkyLyrics {
    private SkyLyrics() {}

    private static final float LINE_DEG = 6.6f, MAX_WIDTH_DEG = 104, GLOW_PUSH = 1.004f;
    private static final int ROW_CHARS = 24, LIGHT = 0xF000F0, COLUMN_PX = 44;

    private static double yaw = Double.NaN;
    private static int anchoredLine = Integer.MIN_VALUE;
    private static long last;

    /** One sung line: its words' fade state by index. */
    private static final class Shown {
        String text;
        final Map<Integer, LyricsModule.Word> words = new HashMap<>();
        float out = -1;
    }

    /** The line cut into rows of about even length. */
    static List<String> rows(String text) {
        // cut at word ends (Words: also inside Japanese / Chinese / Thai lines), keeping the line's own spacing
        List<int[]> spans = net.slimeclient.lyrics.Words.spans(text);
        if (spans.isEmpty()) return new ArrayList<>(List.of(text.trim()));
        int len = spans.get(spans.size() - 1)[1] - spans.get(0)[0];
        int count = Math.max(1, (len + ROW_CHARS - 1) / ROW_CHARS), per = len / count + 1;
        // a row of wide letters (kanji, kana) holds about half as many
        if (net.slimeclient.lyrics.Words.dense(text)) {
            count = Math.max(1, (len * 2 + ROW_CHARS - 1) / ROW_CHARS);
            per = len / count + 1;
        }
        List<String> rows = new ArrayList<>();
        int start = spans.get(0)[0], end = start;
        for (int[] w : spans) {
            if (end > start && (end - start) + (w[1] - w[0]) / 2 >= per && rows.size() < count - 1) {
                rows.add(text.substring(start, end));
                start = w[0];
            }
            end = w[1];
        }
        rows.add(text.substring(start, end));
        return rows;
    }

    private static double shortest(double from, double to) {
        double d = (to - from) % 360;
        if (d > 180) d -= 360;
        if (d < -180) d += 360;
        return d;
    }

    private static float distance(Minecraft mc) {
        return Math.min(78, Math.max(24, mc.options.getEffectiveRenderDistance() * 16 * 0.72f));
    }

    /** Text colour and glow colour. */
    static int[] colors(LyricsModule l) {
        if (l.matchSky.on() && SlimeSky.active()) {
            SkyModule.Sky s = ModuleManager.SKY.current();
            int sky = 0xFF000000 | s.horizon();
            float lum = s.r() * 0.3f + s.g() * 0.55f + s.b() * 0.15f;
            // a dark sky gets its colour lifted, a bright one its colour deepened, so the words stand out from it
            int glow = lum < 0.4f ? Render2D.lerpColor(sky, 0xFFC8B8FF, 0.55f) : Render2D.lerpColor(sky, 0xFF5A2A10, 0.28f);
            return new int[]{Render2D.lerpColor(0xFFFFFFFF, sky, 0.06f), glow};
        }
        return switch (l.look.get()) {
            case "Lavender" -> new int[]{0xFFE9DEFF, 0xFF9B6BFF};
            case "Dreamy" -> new int[]{0xFFFFE3F1, 0xFFFF7AC6};
            case "Ice" -> new int[]{0xFFE4F8FF, 0xFF5CC8FF};
            case "Royal" -> new int[]{0xFFFFEFBE, 0xFFD9A441};
            case "Sunset" -> new int[]{0xFFFFE8D2, 0xFFFF8A4C};
            case "Mint" -> new int[]{0xFFDFFFEE, 0xFF3DFFA2};
            case "Slime" -> new int[]{0xFFE2FFDC, 0xFF7CFF6B};
            default -> new int[]{l.textColor.argb(), l.highlight.argb()};
        };
    }

    static void render(PoseStack m, OrderedSubmitNodeCollector c, LyricsModule l, Minecraft mc) {
        long now = System.currentTimeMillis();
        float dt = last == 0 ? 0 : Math.min(0.2f, (now - last) / 1000f);
        last = now;
        double look = mc.player.getYRot();
        if (Double.isNaN(yaw)) yaw = look;
        Map<Integer, Shown> lines = new HashMap<>();
        for (LyricsModule.Word w : l.words()) {
            Shown s = lines.computeIfAbsent(w.line(), k -> new Shown());
            s.text = w.full();
            s.out = w.out();
            s.words.put(w.index(), w);
        }
        int newest = lines.keySet().stream().mapToInt(i -> i).max().orElse(Integer.MIN_VALUE);
        // the words of a line all go to the same spot
        if (!l.show.is("Whole Line")) newest = Math.floorDiv(newest, LyricsModule.WORD_STEP);
        if (l.follow.on()) yaw += shortest(yaw, look) * (1 - Math.exp(-dt * 2.6));
        else if (!l.skyLock.is("Off")) yaw += shortest(yaw, l.lockYaw()) * (1 - Math.exp(-dt * 6));
        else if (newest != anchoredLine) {
            // a line stays where it was written; the next one is written where you are looking then
            yaw = look;
            anchoredLine = newest;
        }
        int[] colors = colors(l);
        float scale = l.skySize.get().floatValue(), elevation = l.skyHeight.get().floatValue();
        float dist = distance(mc), glow = l.glow.get().floatValue();
        String font = l.skyFont.get();
        for (var e : lines.entrySet()) line(m, c, l, e.getValue(), font, colors, scale, elevation, dist, glow);

        LyricsModule.View v = l.view();
        if (v == null) return;
        // ask for the next line now, so it is ready when it is sung
        if (!l.show.is("Whole Line")) for (String word : l.coming(v)) LyricsTextures.get(word, font);
        else if (!v.next().isBlank()) for (String row : rows(v.next())) LyricsTextures.get(row, font);
        MediaSession.Track t = MediaSession.track();
        if (v.songAlpha() > 0.01f && t != null) {
            // above the rows of whatever line is showing
            int rows = lines.values().stream().filter(s -> s.text != null).mapToInt(s -> rows(s.text).size()).max().orElse(1);
            float title = elevation + LINE_DEG * scale * (rows * 0.58f + 1.6f);
            flat(m, c, t.title(), font, colors, scale * 1.2f, title, dist, glow, v.songAlpha(), l.curve.get().floatValue());
            if (!t.artist().isBlank()) flat(m, c, t.artist(), font, colors, scale * 0.62f, title - LINE_DEG * scale * 1.05f, dist, glow, v.songAlpha() * 0.82f, l.curve.get().floatValue());
        }
    }

    private static void line(PoseStack m, OrderedSubmitNodeCollector c, LyricsModule l, Shown s, String font, int[] colors, float scale, float elevation, float dist, float glow) {
        if (s.text == null) return;
        List<String> rows = rows(s.text);
        float deg = LINE_DEG * scale, curve = l.curve.get().floatValue();
        float fadeOut = s.out < 0 ? 0 : Math.min(1, s.out / 0.8f), rise = fadeOut * fadeOut * deg * 1.1f;
        boolean whole = l.show.is("Whole Line");
        LyricsModule.Word first = s.words.get(0);
        int wordBase = 0;
        for (int r = 0; r < rows.size(); r++) {
            String row = rows.get(r);
            LyricsTextures.Line tex = LyricsTextures.get(row, font);
            int count = net.slimeclient.lyrics.Words.split(row).size();
            if (tex != null) {
                float[] alpha = new float[count], lift = new float[count];
                int[] tint = new int[count];
                for (int i = 0; i < count; i++) {
                    LyricsModule.Word w = whole ? first : s.words.get(wordBase + i);
                    if (w == null) continue;
                    float in = Math.min(1, w.age() / 0.42f), ease = 1 - (float) Math.pow(1 - in, 3);
                    alpha[i] = ease * (1 - fadeOut);
                    lift[i] = (1 - ease) * -deg * 0.22f;
                    // a just-sung word starts in the glow colour and settles
                    tint[i] = Render2D.lerpColor(Render2D.lerpColor(colors[0], colors[1], 0.55f), colors[0], Math.min(1, w.age() / 0.8f));
                }
                float offset = ((rows.size() - 1) / 2f - r) * deg * 1.16f;
                draw(m, c, tex, deg, elevation + offset + rise, dist, curve, alpha, lift, tint, colors[1], glow);
            }
            wordBase += count;
        }
    }

    /** A whole row in one go, for the song's name. */
    private static void flat(PoseStack m, OrderedSubmitNodeCollector c, String text, String font, int[] colors, float scale, float elevation, float dist, float glow, float a, float curve) {
        LyricsTextures.Line tex = LyricsTextures.get(text, font);
        if (tex == null) return;
        int n = tex.starts().length;
        float[] alpha = new float[n], lift = new float[n];
        int[] tint = new int[n];
        java.util.Arrays.fill(alpha, a);
        java.util.Arrays.fill(tint, colors[0]);
        draw(m, c, tex, LINE_DEG * scale, elevation, dist, curve, alpha, lift, tint, colors[1], glow);
    }

    private static void draw(PoseStack m, OrderedSubmitNodeCollector c, LyricsTextures.Line t, float deg, float elevation, float dist, float curve,
                             float[] alpha, float[] lift, int[] tint, int glowColor, float glow) {
        // degrees per pixel of the texture; long lines shrink to fit the view
        float k = Math.min(deg / LyricsTextures.FONT_PX, MAX_WIDTH_DEG / t.width());
        if (glow > 0.01f) c.submitCustomGeometry(m, RenderTypes.beaconBeam(t.glow(), true), (e, vc) -> mesh(vc, e, t, k, elevation, dist * GLOW_PUSH, curve, alpha, lift, null, glowColor, glow * 0.8f));
        c.submitCustomGeometry(m, RenderTypes.beaconBeam(t.text(), true), (e, vc) -> mesh(vc, e, t, k, elevation, dist, curve, alpha, lift, tint, 0, 1));
    }

    private static void mesh(VertexConsumer vc, PoseStack.Pose e, LyricsTextures.Line t, float k, float elevation, float dist, float curve,
                             float[] alpha, float[] lift, int[] tint, int flat, float strength) {
        float half = t.width() / 2f, h = t.height();
        for (int i = 0; i < t.starts().length && i < alpha.length; i++) {
            float a = alpha[i] * strength;
            if (a < 0.01f) continue;
            int color = Render2D.alpha(tint == null ? flat : tint[i], a);
            float x0 = t.starts()[i], x1 = t.ends()[i];
            int columns = Math.max(1, (int) Math.ceil((x1 - x0) / COLUMN_PX));
            for (int q = 0; q < columns; q++) {
                float a0 = x0 + (x1 - x0) * q / columns, a1 = x0 + (x1 - x0) * (q + 1) / columns;
                vertex(vc, e, a0, 0, half, h, t, k, elevation + lift[i], dist, curve, color);
                vertex(vc, e, a0, h, half, h, t, k, elevation + lift[i], dist, curve, color);
                vertex(vc, e, a1, h, half, h, t, k, elevation + lift[i], dist, curve, color);
                vertex(vc, e, a1, 0, half, h, t, k, elevation + lift[i], dist, curve, color);
            }
        }
    }

    /** A point of the line: along the arc by {@code px}, across it by {@code py}. */
    private static void vertex(VertexConsumer vc, PoseStack.Pose e, float px, float py, float half, float h, LyricsTextures.Line t, float k, float elevation, float dist, float curve, int color) {
        float along = (px - half) * k, across = (h / 2 - py) * k;
        float bend = 0.0042f * curve;
        // the arc falls away to both sides, and the letters lean with it
        float slope = -2 * bend * along, norm = (float) Math.sqrt(1 + slope * slope);
        float pitch = elevation - bend * along * along + across / norm;
        float turn = along - across * slope / norm;
        double cos = Math.cos(Math.toRadians(elevation));
        double th = Math.toRadians(yaw + turn / Math.max(0.35, cos)), ph = Math.toRadians(pitch);
        float x = (float) (-Math.sin(th) * Math.cos(ph) * dist), y = (float) (Math.sin(ph) * dist), z = (float) (Math.cos(th) * Math.cos(ph) * dist);
        vc.addVertex(e, x, y, z).setColor(color).setUv(px / t.width(), py / h).setLight(LIGHT).setNormal(e, 0, 1, 0);
    }
}
