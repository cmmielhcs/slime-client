package net.slimeclient.lyrics;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.phys.Vec3;
import net.slimeclient.module.impl.LyricsModule;
import net.slimeclient.util.Render2D;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Lyrics as solid 3D text standing in the world around you. Short lines fall apart into words spread over the view, long
 * ones hang as one band turned away at one end. Each piece stays where it was put, and with Stay In Place you can walk past it. It shows
 * through walls. Thickness comes from dark copies of the text behind it, unless 3D Text is off. A new song starts with a card of its name.
 */
final class ScatterLyrics {
    private ScatterLyrics() {}

    private static final int LIGHT = 0xF000F0, LAYERS = 9, COLUMN_PX = 44, SHORT_LINE = 3;
    private static final float MAX_WIDTH = 17, FADE = 0.8f, REACH = 6;

    /** A text hanging in the world: its middle, the directions of its width, height and depth, and its size. */
    private static final class Piece {
        String text;
        int firstWord;
        Vec3 at, across, up, depth;
        float size, bow, stretch = 1;
    }

    private static final Map<Integer, List<Piece>> LINES = new HashMap<>();
    private static final Map<Integer, Vec3> ORIGINS = new HashMap<>();
    private static String song = "";
    private static Vec3 cardAt, cardFrom, cardRight, cardForward;
    private static boolean stay, solid;

    private static float hash(int k, int salt) {
        int h = k * 374761393 + salt * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0xFFFFFF) / (float) 0xFFFFFF;
    }

    /** How far something has to come along so that you never get further than REACH from where it was put, and never walk past it. */
    private static Vec3 pull(Vec3 from, Vec3 eye) {
        if (stay) return Vec3.ZERO;
        Vec3 gap = eye.subtract(from);
        double d = gap.length();
        return d <= REACH ? Vec3.ZERO : gap.scale(1 - REACH / d);
    }

    /** The texts a line is cut into. */
    private static List<String> parts(String line) {
        List<String> words = Words.split(line);
        return words.size() <= SHORT_LINE ? words : SkyLyrics.rows(line);
    }

    /** Turns the piece {@code turn} radians around the vertical, so one end comes closer, and tilts it by {@code roll}. */
    private static void face(Piece p, Vec3 right, Vec3 forward, float turn, float roll) {
        Vec3 flat = right.scale(Math.cos(turn)).subtract(forward.scale(Math.sin(turn)));
        Vec3 up = new Vec3(0, 1, 0);
        p.across = flat.scale(Math.cos(roll)).add(up.scale(Math.sin(roll)));
        p.up = up.scale(Math.cos(roll)).subtract(flat.scale(Math.sin(roll)));
        p.depth = forward.scale(Math.cos(turn)).add(right.scale(Math.sin(turn)));
    }

    /** Where the pieces of a line go, seen from where you stand as it starts. */
    private static List<Piece> place(int line, String text, LyricsModule l, Vec3 eye, double yawDegrees, float drop) {
        double yaw = Math.toRadians(yawDegrees);
        Vec3 right = new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw)), forward = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
        float spread = l.spread.get().floatValue(), far = l.distance.get().floatValue() + 5, lift = l.height.get().floatValue() - drop;
        float size = l.size.get().floatValue() / 1.4f, curve = l.curve.get().floatValue();
        List<String> parts = parts(text);
        List<Piece> out = new ArrayList<>();
        boolean words = Words.split(text).size() <= SHORT_LINE;
        float side = hash(line, 1) > 0.5f ? 1 : -1;
        int word = 0;
        for (int i = 0; i < parts.size(); i++) {
            Piece p = new Piece();
            p.text = parts.get(i);
            p.firstWord = word;
            word += Words.split(p.text).size();
            int seed = line * 31 + i;
            if (words) {
                // spread out in reading order, each word facing a little towards you
                float x = ((i + 0.5f) / parts.size() - 0.5f) * 7.5f * spread + (hash(seed, 2) - 0.5f) * 1.6f * spread + (parts.size() == 1 ? side * 2 * spread : 0);
                float y = lift + 1 + (hash(seed, 3) - 0.5f) * 2.8f * spread, z = far + (hash(seed, 4) - 0.5f) * 3.4f * spread;
                p.at = eye.add(right.scale(x)).add(forward.scale(z)).add(0, y, 0);
                p.size = size * (0.85f + hash(seed, 5) * 0.75f);
                p.bow = 0;
                face(p, right, forward, (float) Math.toRadians(-Math.signum(x) * (14 + hash(seed, 6) * 30)), (float) Math.toRadians((hash(seed, 7) - 0.5f) * 26));
            } else {
                // one band, the near end big and the far end small, rows stacked along its tilt
                float turn = (float) Math.toRadians(side * (24 + hash(line, 2) * 16)), roll = (float) Math.toRadians(side * (5 + hash(line, 3) * 11));
                float x = -side * 0.8f * spread, y = lift + 1.6f + hash(line, 4) * 1.8f * spread;
                Vec3 middle = eye.add(right.scale(x)).add(forward.scale(far * 1.2f)).add(0, y, 0);
                p.size = size * (1 + hash(line, 5) * 0.3f);
                face(p, right, forward, turn, roll);
                p.at = middle.add(p.up.scale(((parts.size() - 1) / 2f - i) * p.size * 1.15f));
                p.bow = (0.004f + hash(line, 6) * 0.008f) * curve;
            }
            out.add(p);
        }
        return out;
    }

    static void render(PoseStack m, OrderedSubmitNodeCollector c, LyricsModule l, Minecraft mc) {
        MediaSession.Track track = MediaSession.track();
        String now = track == null ? "" : track.artist() + "\u0000" + track.title();
        Vec3 eye = mc.player.getEyePosition(mc.getDeltaTracker().getGameTimeDeltaPartialTick(false));
        double look = mc.player.getYRot();
        if (!now.equals(song)) {
            song = now;
            LINES.clear();
            ORIGINS.clear();
            cardAt = null;
        }
        Vec3 cam = mc.gameRenderer.getMainCamera().position();
        stay = l.stay.on();
        solid = l.depth.on();
        int[] colors = SkyLyrics.colors(l);
        String font = l.skyFont.get();
        float glow = l.glow.get().floatValue();
        Map<Integer, Map<Integer, LyricsModule.Word>> sung = new HashMap<>();
        Map<Integer, String> texts = new HashMap<>();
        for (LyricsModule.Word w : l.words()) {
            sung.computeIfAbsent(w.line(), k -> new HashMap<>()).put(w.index(), w);
            texts.put(w.line(), w.full());
        }
        boolean whole = l.show.is("Whole Line");
        LyricsModule.View v = l.view();
        float drop = v != null && v.songAlpha() > 0.01f ? 3 : 0;
        for (var e : sung.entrySet()) {
            List<Piece> pieces = LINES.computeIfAbsent(e.getKey(), k -> place(k, texts.get(k), l, eye, look, drop));
            Vec3 from = ORIGINS.computeIfAbsent(e.getKey(), k -> eye), move = pull(from, eye);
            ORIGINS.put(e.getKey(), from.add(move));
            for (Piece p : pieces) {
                p.at = p.at.add(move);
                draw(m, c, p, font, cam, colors, glow, e.getValue(), whole);
            }
        }
        // a line that is over is forgotten, so it is put in a new place when the song comes back to it
        LINES.keySet().retainAll(sung.keySet());
        ORIGINS.keySet().retainAll(sung.keySet());
        if (v == null) return;
        // ask for the next line now, so it is ready when it is sung
        if (!l.show.is("Whole Line")) for (String word : l.coming(v)) LyricsTextures.get(word, font);
        else if (!v.next().isBlank()) for (String part : parts(v.next())) LyricsTextures.get(part, font);
        if (v.songAlpha() > 0.01f && track != null) card(m, c, track, font, cam, colors, glow, v.songAlpha(), eye, look);
    }

    /** The name of a new song, straight ahead: a small heading, the title, a line and the artist. */
    private static void card(PoseStack m, OrderedSubmitNodeCollector c, MediaSession.Track t, String font, Vec3 cam, int[] colors, float glow, float a, Vec3 eye, double look) {
        if (cardAt == null) {
            double yaw = Math.toRadians(look);
            cardRight = new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw));
            cardForward = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
            cardAt = eye.add(cardForward.scale(15)).add(0, 6.5, 0);
            cardFrom = eye;
        }
        Vec3 move = pull(cardFrom, eye);
        cardFrom = cardFrom.add(move);
        cardAt = cardAt.add(move);
        row(m, c, "NOW PLAYING", font, 0.7f, 1.95f, 1, cam, colors, 0, a * 0.85f);
        row(m, c, t.title(), font, 2.1f, 0.45f, 1, cam, colors, glow, a);
        row(m, c, "—", font, 1, -0.6f, 5, cam, colors, glow, a * 0.7f);
        if (!t.artist().isBlank()) row(m, c, t.artist(), font, 1, -1.4f, 1, cam, colors, 0, a * 0.9f);
    }

    private static void row(PoseStack m, OrderedSubmitNodeCollector c, String text, String font, float size, float y, float stretch, Vec3 cam, int[] colors, float glow, float a) {
        Piece p = new Piece();
        p.text = text;
        p.size = size;
        p.stretch = stretch;
        p.at = cardAt.add(0, y, 0);
        face(p, cardRight, cardForward, 0, 0);
        LyricsTextures.Line t = LyricsTextures.get(text, font);
        if (t == null) return;
        int n = t.starts().length;
        float[] alpha = new float[n], lift = new float[n];
        int[] tint = new int[n];
        java.util.Arrays.fill(alpha, a);
        java.util.Arrays.fill(tint, colors[0]);
        submit(m, c, p, t, cam, alpha, lift, tint, colors, glow);
    }

    private static void draw(PoseStack m, OrderedSubmitNodeCollector c, Piece p, String font, Vec3 cam, int[] colors, float glow, Map<Integer, LyricsModule.Word> words, boolean whole) {
        LyricsTextures.Line t = LyricsTextures.get(p.text, font);
        if (t == null) return;
        int n = t.starts().length;
        float[] alpha = new float[n], lift = new float[n];
        int[] tint = new int[n];
        for (int i = 0; i < n; i++) {
            LyricsModule.Word w = words.get(whole ? 0 : p.firstWord + i);
            if (w == null) continue;
            float in = Math.min(1, w.age() / 0.4f), ease = 1 - (float) Math.pow(1 - in, 3);
            float out = w.out() < 0 ? 0 : Math.min(1, w.out() / FADE);
            alpha[i] = ease * (1 - out);
            lift[i] = (1 - ease) * -0.35f * p.size + out * out * 0.8f;
            // a just-sung word starts in the glow colour and settles
            tint[i] = Render2D.lerpColor(Render2D.lerpColor(colors[0], colors[1], 0.6f), colors[0], Math.min(1, w.age() / 0.8f));
        }
        submit(m, c, p, t, cam, alpha, lift, tint, colors, glow);
    }

    private static void submit(PoseStack m, OrderedSubmitNodeCollector c, Piece p, LyricsTextures.Line t, Vec3 cam, float[] alpha, float[] lift, int[] tint, int[] colors, float glow) {
        float k = Math.min(p.size / LyricsTextures.FONT_PX, MAX_WIDTH / t.width());
        int side = Render2D.lerpColor(colors[1], 0xFF000000, 0.62f) | 0xFF000000;
        if (glow > 0.01f) c.submitCustomGeometry(m, RenderTypes.textSeeThrough(t.glow()), (e, vc) -> mesh(vc, e, p, t, k, cam, alpha, lift, null, colors[1], glow * 0.55f, 0));
        c.submitCustomGeometry(m, RenderTypes.textSeeThrough(t.text()), (e, vc) -> {
            if (solid) for (int layer = LAYERS; layer > 0; layer--) mesh(vc, e, p, t, k, cam, alpha, lift, null, side, 1, layer / (float) LAYERS);
            mesh(vc, e, p, t, k, cam, alpha, lift, tint, 0, 1, 0);
        });
    }

    /** Every word of a piece, in a colour and {@code back} of the way through the thickness of the letters. */
    private static void mesh(VertexConsumer vc, PoseStack.Pose e, Piece p, LyricsTextures.Line t, float k, Vec3 cam, float[] alpha, float[] lift, int[] tint, int flat, float strength, float back) {
        float height = t.height();
        for (int i = 0; i < t.starts().length && i < alpha.length; i++) {
            float a = alpha[i] * strength;
            if (a < 0.01f) continue;
            int color = Render2D.alpha(tint == null ? flat : tint[i], a);
            float x0 = t.starts()[i], x1 = t.ends()[i];
            int columns = Math.max(1, (int) Math.ceil((x1 - x0) / COLUMN_PX));
            for (int q = 0; q < columns; q++) {
                float a0 = x0 + (x1 - x0) * q / columns, a1 = x0 + (x1 - x0) * (q + 1) / columns;
                vertex(vc, e, p, t, a0, 0, k, cam, lift[i], color, back);
                vertex(vc, e, p, t, a0, height, k, cam, lift[i], color, back);
                vertex(vc, e, p, t, a1, height, k, cam, lift[i], color, back);
                vertex(vc, e, p, t, a1, 0, k, cam, lift[i], color, back);
            }
        }
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose e, Piece p, LyricsTextures.Line t, float px, float py, float k, Vec3 cam, float lift, int color, float back) {
        double a = (px - t.width() / 2f) * k * p.stretch, b = (t.height() / 2f - py) * k + lift - p.bow * a * a;
        // the letters' thickness goes back and a little down, so their side shows from straight ahead too
        double deep = back * 0.3 * p.size, low = back * 0.1 * p.size;
        Vec3 v = p.at.subtract(cam).add(p.across.scale(a + low * 0.4)).add(p.up.scale(b - low)).add(p.depth.scale(deep));
        vc.addVertex(e, (float) v.x, (float) v.y, (float) v.z).setColor(color).setUv(px / t.width(), py / t.height()).setLight(LIGHT).setNormal(e, 0, 1, 0);
    }
}
