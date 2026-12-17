package net.slimeclient.lyrics;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.module.PreviewScene;
import net.slimeclient.module.impl.LyricsModule;
import net.slimeclient.render.SlimeSky;
import net.slimeclient.util.Render2D;

/**
 * The Spotify Lyrics module's live preview: a sample line sung over and over, drawn the way the chosen place draws it,
 * with the real font, colours, size, glow and curve, so every setting shows at once.
 */
public final class LyricsPreview {
    private LyricsPreview() {}

    private static final String LINE = "Dancing under neon lights", NEXT = "Every block is glowing";
    private static final String[] SCATTERED = {"Neon", "lights", "tonight"};
    private static final String[] WORDS = LINE.split(" ");
    private static final float LOOP = 5.5f, FIRST = 0.3f, SOLO = 0.9f, OUT = 0.7f, COLUMN = 32;
    private static final float[][] SPOTS = {{-0.33f, -0.16f, 1.2f}, {0.03f, 0.2f, 0.9f}, {0.32f, -0.05f, 1.05f}};

    /** A font's name written in that font, for the font list. False while it is still being drawn. */
    public static boolean name(GuiGraphicsExtractor ctx, String font, float cx, float cy, float room, int color) {
        LyricsTextures.Line t = LyricsTextures.get(font, font);
        if (t == null) return false;
        float k = Math.min(10.5f / LyricsTextures.FONT_PX, room / Math.max(1, t.width() - 64f));
        float w = t.width() * k, h = t.height() * k;
        Render2D.tinted(ctx, t.text(), cx - w / 2, cy - h * 0.46f, w, h, 0, 0, t.width(), t.height(), t.width(), t.height(), color);
        return true;
    }

    public static void draw(GuiGraphicsExtractor ctx, LyricsModule l, float x, float y, float w, float h, float a) {
        PreviewScene.backdrop(ctx, x, y, w, h, a, 14000);
        int shade = 0x70060818;
        if (SlimeSky.active()) shade = Render2D.alpha(0xFF000000 | ModuleManager.SKY.current().horizon(), 0.6f);
        Render2D.roundRect(ctx, x, y, w, h, 0, Render2D.alpha(shade, a));
        float t = (System.currentTimeMillis() % (long) (LOOP * 1000)) / 1000f;
        float fade = Math.max(0, Math.min(1, (LOOP - t) / OUT));
        if (l.position.is("Sky")) sky(ctx, l, x, y, w, h, a * fade, t);
        else if (l.position.is("Scattered Words")) scattered(ctx, l, x, y, w, h, a * fade, t);
        else plain(ctx, l, x, y, w, h, a, fade, t);
        if (l.island.on() && !l.position.is("HUD")) island(ctx, x + 6, y + h - 19, a);
        String font = l.position.is("Sky") || l.position.is("Scattered Words") ? l.skyFont.get() : l.font.get();
        label(ctx, font, x + w - 6, y + 6, a);
        label(ctx, status(l), x + w - 6, y + h - 13, a);
    }

    /** What the place and movement settings do, in words, because a still picture cannot show them. */
    private static String status(LyricsModule l) {
        return switch (l.position.get()) {
            case "Sky" -> l.follow.on() ? "Turns with your view" : l.skyLock.is("Off") ? "Each line: where you look" : "Locked: " + l.skyLock.get();
            case "Scattered Words", "Floating" -> l.stay.on() ? "Stays where it spawned" : "Comes along as you walk";
            case "Above Head" -> "Above your head";
            default -> "On your HUD";
        };
    }

    private static void label(GuiGraphicsExtractor ctx, String s, float right, float y, float a) {
        float w = Render2D.width(s) * 0.6f;
        Render2D.roundRect(ctx, right - w - 6, y - 2, w + 8, 9.5f, 3, Render2D.alpha(0x90000000, a));
        Render2D.text(ctx, s, right - w - 2, y, Render2D.textAlpha(0xFFD8E0DA, a), 0.6f, false);
    }

    private static void island(GuiGraphicsExtractor ctx, float x, float y, float a) {
        Render2D.roundRect(ctx, x, y, 66, 13, 6.5f, Render2D.alpha(0xC0101512, a));
        Render2D.roundRect(ctx, x + 2.5f, y + 2.5f, 8, 8, 2.5f, Render2D.alpha(Render2D.ACCENT, a));
        Render2D.text(ctx, "Now Playing", x + 14, y + 4, Render2D.textAlpha(Render2D.TEXT, a), 0.6f, false);
    }

    private static float ease(float t) {
        float in = Math.max(0, Math.min(1, t / 0.42f));
        return 1 - (float) Math.pow(1 - in, 3);
    }

    /** When word {@code i} is sung, in seconds of the loop. */
    private static float sungAt(LyricsModule l, int i) {
        return l.show.is("Whole Line") ? FIRST : FIRST + i * SOLO;
    }

    /** Word by Word: which of {@code count} words is being sung, the only one that shows. */
    private static int now(float t, int count) {
        return Math.max(0, Math.min(count - 1, (int) ((t - FIRST) / SOLO)));
    }

    /** A word in the glow colour that settles to the text colour. */
    private static int tint(int[] colors, float age) {
        return Render2D.lerpColor(Render2D.lerpColor(colors[0], colors[1], 0.55f), colors[0], Math.max(0, Math.min(1, age / 0.8f)));
    }

    private static void wait(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float a) {
        Render2D.centeredText(ctx, "Loading font...", x + w / 2, y + h / 2 - 3, Render2D.textAlpha(0xFFD8E0DA, a), 0.75f, false);
    }

    private static void sky(GuiGraphicsExtractor ctx, LyricsModule l, float x, float y, float w, float h, float a, float t) {
        String font = l.skyFont.get();
        boolean one = !l.show.is("Whole Line");
        int at = now(t, WORDS.length);
        LyricsTextures.Line line = LyricsTextures.get(one ? WORDS[at] : LINE, font);
        if (line == null) {
            wait(ctx, x, y, w, h, a);
            return;
        }
        int[] colors = SkyLyrics.colors(l);
        int n = line.starts().length;
        float[] alpha = new float[n];
        int[] tints = new int[n];
        for (int i = 0; i < n; i++) {
            float age = t - sungAt(l, one ? at : i);
            alpha[i] = ease(age) * a;
            tints[i] = tint(colors, age);
        }
        float room = Math.min(1, h / 100f), k = Math.min(0.27f * l.skySize.f() * room, (w - 20) / line.width());
        float up = (l.skyHeight.f() - 8) / 62f, cy = y + h * (0.74f - up * 0.42f), glow = l.glow.f();
        row(ctx, line, x + w / 2, cy, k, 0.0012f * l.curve.f() * room, alpha, tints, colors[1], glow * 0.8f);
        if (!l.songInfo.on()) return;
        LyricsTextures.Line title = LyricsTextures.get("Song Name", font);
        if (title == null) return;
        float[] all = new float[title.starts().length];
        int[] same = new int[all.length];
        java.util.Arrays.fill(all, a);
        java.util.Arrays.fill(same, colors[0]);
        row(ctx, title, x + w / 2, cy - h * 0.25f * Math.min(1.4f, l.skySize.f()), k * 0.75f, 0, all, same, colors[1], glow * 0.8f);
    }

    private static void scattered(GuiGraphicsExtractor ctx, LyricsModule l, float x, float y, float w, float h, float a, float t) {
        String font = l.skyFont.get();
        int[] colors = SkyLyrics.colors(l);
        int side = Render2D.lerpColor(colors[1], 0xFF000000, 0.62f) | 0xFF000000;
        float near = 9f / (l.distance.f() + 5), glow = l.glow.f() * 0.55f;
        boolean ready = false;
        for (int i = 0; i < SCATTERED.length; i++) {
            if (!l.show.is("Whole Line") && i != now(t, SCATTERED.length)) continue;
            LyricsTextures.Line word = LyricsTextures.get(SCATTERED[i], font);
            if (word == null) continue;
            ready = true;
            float age = t - sungAt(l, i), in = ease(age), k = 0.27f * l.size.f() / 1.4f * near * SPOTS[i][2] * Math.min(1, h / 100f);
            float cx = x + w * (0.5f + SPOTS[i][0] * Math.min(1.2f, l.spread.f()));
            float cy = y + h * (0.47f + SPOTS[i][1] * Math.min(1.3f, l.spread.f())) - l.height.f() * 6 + (1 - in) * 5;
            float[] alpha = {in * a};
            // thickness: dark copies going back and a little down, like in the world
            if (l.depth.on()) for (int layer = 7; layer > 0; layer--) row(ctx, word, cx + layer * 0.55f * k * 3, cy + layer * 0.3f * k * 3, k, 0, alpha, new int[]{side}, 0, 0);
            row(ctx, word, cx, cy, k, 0, alpha, new int[]{tint(colors, age)}, colors[1], glow);
        }
        if (!ready) wait(ctx, x, y, w, h, a);
    }

    /** A drawn line around ({@code cx}, {@code cy}), {@code k} pixels per texture pixel, falling away to both sides by {@code bend}. */
    private static void row(GuiGraphicsExtractor ctx, LyricsTextures.Line t, float cx, float cy, float k, float bend, float[] alpha, int[] tints, int glowColor, float glow) {
        int width = t.width(), height = t.height(), gw = width / 4 + 1, gh = height / 4 + 1;
        for (int pass = glow > 0.01f ? 0 : 1; pass < 2; pass++) {
            for (int i = 0; i < t.starts().length && i < alpha.length; i++) {
                float a = pass == 0 ? alpha[i] * glow : alpha[i];
                if (a < 0.01f) continue;
                int color = Render2D.alpha(pass == 0 ? glowColor : tints[i], a);
                int from = (int) t.starts()[i] / 4 * 4, end = Math.min(width, (int) Math.ceil(t.ends()[i] / 4) * 4);
                for (int u = from; u < end; u += COLUMN) {
                    int to = Math.min(end, u + (int) COLUMN);
                    float along = ((u + to) / 2f - width / 2f) * k, px = cx + (u - width / 2f) * k, py = cy - height / 2f * k + bend * along * along;
                    if (pass == 0) Render2D.tinted(ctx, t.glow(), px, py, (to - u) * k, gh * 4 * k, u / 4, 0, Math.max(1, (to - u) / 4), gh, gw, gh, color);
                    else Render2D.tinted(ctx, t.text(), px, py, (to - u) * k, height * k, u, 0, to - u, height, width, height, color);
                }
            }
        }
    }

    /** Floating, Above Head and HUD use Minecraft's font and the plain colours. */
    private static void plain(GuiGraphicsExtractor ctx, LyricsModule l, float x, float y, float w, float h, float a, float fade, float t) {
        var font = Minecraft.getInstance().font;
        boolean head = l.position.is("Above Head"), hud = l.position.is("HUD");
        boolean one = !l.show.is("Whole Line");
        int at = now(t, WORDS.length);
        String text = one ? WORDS[at] : LINE;
        Component line = l.styled(text), next = l.styled(NEXT);
        float s = hud ? 1 : l.size.f() / 1.4f * (head ? 1 : 4f / l.distance.f()) * 1.3f;
        s = Math.min(s, (w - 20) / font.width(line));
        float[] an = l.animate(Math.max(0, Math.min(1, (one ? t - sungAt(l, at) : t) / 0.35f)));
        float sc = s * an[0], tw = font.width(line) * sc, cx = x + w / 2, cy = y + h * 0.42f + an[1] * s;
        if (head) {
            // a player to stand under the text
            float px = cx - 5, py = y + h - 34;
            Render2D.roundRect(ctx, px, py, 10, 10, 1, Render2D.alpha(0xFFC99A6B, a));
            Render2D.roundRect(ctx, px - 2, py + 10, 14, 16, 1, Render2D.alpha(0xFF2E9E8F, a));
            Render2D.roundRect(ctx, px, py + 26, 10, 8, 0, Render2D.alpha(0xFF3A3F8F, a));
            cy = py - 24 * s - l.height.f() * 4;
        } else if (!hud) {
            cy -= l.height.f() * 6;
        }
        boolean shadow = l.shadow.on();
        float alpha = a * an[2] * fade;
        if (hud && l.background.on()) Render2D.roundRect(ctx, cx - tw / 2 - 8, cy - 16, tw + 16, 42, 4, Render2D.alpha(0x90101512, a));
        if (!hud && l.lineBackground.on()) Render2D.roundRect(ctx, cx - tw / 2 - 2, cy - 1.5f, tw + 4, 11 * sc, 1, Render2D.alpha(0x55000000, alpha));
        if (l.songInfo.on()) {
            Component song = l.styled("♪ Song  —  Artist");
            float ss = Math.min(sc, 1) * 0.8f;
            Render2D.text(ctx, song, cx - font.width(song) * ss / 2, cy - 12 * Math.max(1, sc), Render2D.textAlpha(0xFFB8C2BC, a), ss, shadow);
        }
        float x0 = cx - tw / 2;
        Render2D.text(ctx, line, x0, cy, Render2D.textAlpha(l.textColor.argb(), alpha), sc, shadow);
        int sung = one ? text.length() : Math.round(Math.max(0, Math.min(1, t / (LOOP * 0.75f))) * LINE.length());
        if (sung > 0) Render2D.text(ctx, l.styled(text.substring(0, sung)), x0, cy, Render2D.textAlpha(l.highlight.argb(), alpha), sc, shadow);
        if (l.showNext.on() && !one) {
            float ns = sc * 0.75f;
            Render2D.text(ctx, next, cx - font.width(next) * ns / 2, cy + 12 * sc, Render2D.textAlpha(l.textColor.argb(), 0.45f * a * fade), ns, shadow);
        }
    }
}
