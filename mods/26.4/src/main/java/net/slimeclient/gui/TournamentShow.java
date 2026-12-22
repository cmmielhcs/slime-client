package net.slimeclient.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

import java.util.Random;

import static net.slimeclient.util.Render2D.*;

/**
 * 2.42: the end of a tournament, over the game or the main menu. Places 1-3 get a show of their own (a trophy slams down in
 * gold, silver or bronze, with confetti and, for the winner, light beams and fireworks), everybody else a small banner that it is over.
 * It never takes the mouse or the keys. Shapes that move keep their size: Render2D keeps a texture per rounded shape and size.
 */
public final class TournamentShow {
    private TournamentShow() {}

    private static final float HIT = 0.5f;
    private static final float[] LENGTH = {5.5f, 9.5f, 7.5f, 6.5f};
    private static final int[][] COLORS = {
            {0xFFA6B2AA, 0xFFE8EEEA, 0xFF6F7D74}, {0xFFFFC93A, 0xFFFFF2B8, 0xFFD88A12}, {0xFFC9D4E2, 0xFFFFFFFF, 0xFF8796AB}, {0xFFDB8E4E, 0xFFFFD2A6, 0xFF97552A}};
    private static final int[] CONFETTI = {0xFFFF5A6E, 0xFF5AC8FF, 0xFF7CFF6B, 0xFFC77DFF};
    /** H light, A metal, D shade, B handles. */
    private static final String[] TROPHY = {
            "..AAAAAAAAA..", "BBAHAAAAADABB", "B.AHAAAAADA.B", "B.AHAAAAADA.B", "BBAHAAAAADABB", "..AAHAAADAA..", "...AAAAADA...", "....AAADA....",
            "......A......", "......A......", "....DDDDD....", "...DDDDDDD..."};

    private static int place = -1;
    private static String title = "", prize = "";
    private static Runnable onShown;
    /** Nano time of the first frame; 0: waiting to be drawn. */
    private static long startedAt;
    private static int sounds;

    /** {@code p}: 1-3, or 0 for "the tournament is over". */
    public static void start(int p, String name, String won, Runnable shown) {
        place = Math.max(0, Math.min(3, p));
        title = name;
        prize = won;
        onShown = shown;
        startedAt = 0;
        sounds = 0;
    }

    public static void draw(GuiGraphicsExtractor ctx, int w, int h) {
        if (place < 0) return;
        if (startedAt == 0) {
            startedAt = System.nanoTime();
            if (onShown != null) onShown.run();
        }
        float t = (System.nanoTime() - startedAt) / 1e9f, end = LENGTH[place];
        if (t >= end) {
            place = -1;
            return;
        }
        if (place == 0) banner(ctx, w, t, end);
        else winner(ctx, w, h, t, end);
    }

    private static void banner(GuiGraphicsExtractor ctx, int w, float t, float end) {
        play(1, t, 0, SoundEvents.UI_TOAST_IN, 1);
        float e = out(t / 0.5f) * Math.min(1, (end - t) / 0.4f);
        String head = "TOURNAMENT ENDED", name = TournamentCard.clip(title, 190, 1.1f), sub = prize.isEmpty() ? "Thanks for playing!" : "You won " + prize;
        float bw = Math.max(width(head) * 0.75f, Math.max(width(name) * 1.1f, width(sub) * 0.8f)) + 28, x = (w - bw) / 2, y = 8 - (1 - e) * 50;
        glow(ctx, x, y, bw, 42, 8, alpha(COLORS[0][0], 0.35f * e), 7);
        roundRect(ctx, x, y, bw, 42, 8, alpha(0xF00D110F, e));
        roundOutline(ctx, x, y, bw, 42, 8, 1, alpha(COLORS[0][0], 0.6f * e));
        centeredText(ctx, head, w / 2f, y + 7, textAlpha(COLORS[0][0], e), 0.75f, false);
        centeredText(ctx, name, w / 2f, y + 16, textAlpha(0xFFFFFFFF, e), 1.1f, true);
        centeredText(ctx, sub, w / 2f, y + 30, textAlpha(COLORS[0][0], e), 0.8f, false);
    }

    private static void winner(GuiGraphicsExtractor ctx, int w, int h, float t, float end) {
        int[] c = COLORS[place];
        float fade = Math.min(1, t / 0.3f) * Math.min(1, (end - t) / 0.7f), cx = w / 2f, cy = h * 0.34f, after = t - HIT;
        boolean first = place == 1;
        play(1, t, HIT, net.minecraft.core.Holder.direct(SoundEvents.FIREWORK_ROCKET_LARGE_BLAST), 0.8f);
        play(2, t, HIT + 0.1f, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, first ? 1 : place == 2 ? 1.1f : 1.2f);
        ctx.fill(0, 0, w, h, alpha(0xFF000000, (first ? 0.62f : place == 2 ? 0.5f : 0.42f) * fade));

        if (after > 0) {
            float in = Math.min(1, after / 0.5f) * fade;
            // beams of light behind the trophy (the winner: five, swaying)
            int beams = first ? 5 : 1;
            for (int i = 0; i < beams; i++) {
                float bx = cx + (i - (beams - 1) / 2f) * w * 0.13f + (float) Math.sin(t * 0.9 + i * 1.7) * 14, bw = i == beams / 2 ? 130 : 70;
                soft(ctx, bx, h * 0.3f, bw, h * 1.5f, alpha(c[0], (i == beams / 2 ? 0.42f : 0.24f) * in));
            }
            float breathe = 1 + 0.06f * (float) Math.sin(t * 3);
            soft(ctx, cx, cy, 250 * breathe, 210 * breathe, alpha(c[0], 0.55f * in));
            // the shock wave: two soft lights running outwards
            for (int k = 0; k < 2; k++) {
                float q = (after - k * 0.12f) / 0.7f;
                if (q > 0 && q < 1) soft(ctx, cx, cy, 60 + 900 * out(q), 40 + 520 * out(q), alpha(k == 0 ? 0xFFFFFFFF : c[1], (1 - q) * 0.6f * fade));
            }
            confetti(ctx, w, h, after, c, fade);
            if (first) for (int i = 0; i < 9; i++) firework(ctx, i, w, h, after - 0.7f - i * 0.75f, fade);
        }

        // the trophy falls, lands and shakes
        float q = Math.min(1, t / HIT), size = Math.min(6.4f, h / 42f) * (q < 1 ? 5 - 4 * q * q : 1 + 0.22f * (float) (Math.exp(-after * 7) * Math.cos(after * 26)));
        float shake = after > 0 ? (float) Math.exp(-after * 6) * (first ? 7 : 4) : 0;
        trophy(ctx, cx + (float) Math.sin(t * 95) * shake, cy + (float) Math.cos(t * 83) * shake, size, c, Math.min(1, q * 1.4f) * fade, t);

        if (after > 0.15f) {
            float ty = cy + Math.min(6.4f, h / 42f) * 6 + 12, e1 = out((after - 0.15f) / 0.4f) * fade;
            centeredText(ctx, TournamentCard.clip(title, w - 40, 1.1f), cx, ty + (1 - e1) * 8, textAlpha(c[0], e1), 1.1f, true);
            String big = first ? "CHAMPION" : place == 2 ? "2ND PLACE" : "3RD PLACE";
            float sc = Math.min(first ? 4 : 3, (w - 30) / (float) Math.max(1, width(big))), x = cx - width(big) * sc / 2;
            for (int i = 0; i < big.length(); i++) {
                String ch = big.substring(i, i + 1);
                float p = (after - 0.3f - i * 0.055f) / 0.28f, cw = width(ch) * sc;
                if (p > 0) {
                    float pop = p < 1 ? 2.2f - 1.2f * out(p) : 1, shine = (float) Math.pow(Math.max(0, Math.cos(t * 2.6 - i * 0.55)), 8);
                    centeredText(ctx, ch, x + cw / 2, ty + 14 + 4 * sc - 4 * sc * pop, textAlpha(lerpColor(c[0], 0xFFFFFFFF, 0.15f + 0.85f * shine), Math.min(1, p) * fade), sc * pop, true);
                }
                x += cw;
            }
            float e2 = out((after - 0.95f) / 0.4f) * fade, py = ty + 22 + 9 * sc;
            if (e2 > 0.01f && !prize.isEmpty()) {
                String s = "+ " + prize;
                float pw = width(s) * 1.1f + 24;
                roundRect(ctx, cx - pw / 2, py + (1 - e2) * 8, pw, 19, 7, alpha(0xD0100D06, e2));
                roundOutline(ctx, cx - pw / 2, py + (1 - e2) * 8, pw, 19, 7, 1, alpha(c[0], 0.7f * e2));
                centeredText(ctx, s, cx, py + 5.2f + (1 - e2) * 8, textAlpha(c[1], e2), 1.1f, true);
            }
        }
        if (after > 0 && after < 0.45f) ctx.fill(0, 0, w, h, alpha(c[1], (1 - after / 0.45f) * (first ? 0.85f : 0.5f)));
    }

    /** A soft round light centred on x, y. */
    private static void soft(GuiGraphicsExtractor ctx, float x, float y, float w, float h, int color) {
        tinted(ctx, GLOW, x - w / 2, y - h / 2, w, h, 0, 0, 64, 64, 64, 64, color);
    }

    private static void trophy(GuiGraphicsExtractor ctx, float cx, float cy, float s, int[] c, float a, float t) {
        float x0 = cx - 6.5f * s, y0 = cy - 6 * s, shine = (t * 0.55f % 1.6f) * 26 - 4;
        for (int row = 0; row < TROPHY.length; row++) {
            String line = TROPHY[row];
            for (int i = 0; i < line.length(); ) {
                char k = line.charAt(i);
                int j = i + 1;
                boolean lit = Math.abs(i + row - shine) < 1.5f;
                while (j < line.length() && line.charAt(j) == k && Math.abs(j + row - shine) < 1.5f == lit) j++;
                if (k != '.') {
                    int col = k == 'H' ? c[1] : k == 'D' ? c[2] : k == 'B' ? lerpColor(c[0], c[2], 0.55f) : c[0];
                    ctx.fill(Math.round(x0 + i * s), Math.round(y0 + row * s), Math.round(x0 + j * s), Math.round(y0 + (row + 1) * s), alpha(lit ? lerpColor(col, 0xFFFFFFFF, 0.65f) : col, a));
                }
                i = j;
            }
        }
        centeredText(ctx, String.valueOf(place), cx, y0 + 2 * s, textAlpha(lerpColor(c[2], 0xFF000000, 0.35f), a), s * 0.42f, false);
    }

    /** Two cannons from the lower corners, then flakes that rain down. */
    private static void confetti(GuiGraphicsExtractor ctx, int w, int h, float t, int[] c, float fade) {
        int n = place == 1 ? 110 : place == 2 ? 64 : 40;
        Random r = new Random(11);
        for (int i = 0; i < n; i++) {
            float a = r.nextFloat(), b = r.nextFloat(), d = r.nextFloat(), x, y;
            if (i % 2 == 0) { // cannon
                int side = i % 4 == 0 ? 1 : -1;
                float drag = 1 - (float) Math.exp(-t * 1.5);
                x = (side > 0 ? 0 : w) + side * w * (0.1f + 0.62f * a) * drag;
                y = h - h * (0.75f + 0.75f * b) * drag + 42 * t * t * (0.6f + d * 0.5f);
            } else { // rain
                x = a * w + (float) Math.sin(t * (1 + b) + d * 9) * 12;
                y = -20 - b * h * 0.9f + t * (70 + 70 * d);
            }
            if (y < -8 || y > h + 8) continue;
            float flip = (float) Math.abs(Math.cos(t * (3 + 4 * d) + a * 9)), fw = 1 + 3 * flip;
            int col = i % 3 == 0 && place == 1 ? CONFETTI[i % CONFETTI.length] : c[i % 3];
            ctx.fill(Math.round(x - fw / 2), Math.round(y - 1.5f), Math.round(x + fw / 2) + 1, Math.round(y + 1.5f), alpha(col, fade));
        }
    }

    private static void firework(GuiGraphicsExtractor ctx, int seed, int w, int h, float t, float fade) {
        if (t < 0 || t > 1.3f) return;
        Random r = new Random(seed * 77L + 5);
        float x = w * (seed % 2 == 0 ? 0.08f + 0.24f * r.nextFloat() : 0.68f + 0.24f * r.nextFloat()), y = h * (0.12f + 0.38f * r.nextFloat()), a = (1 - t / 1.3f) * fade;
        int col = seed % 3 == 0 ? COLORS[1][0] : CONFETTI[seed % CONFETTI.length];
        play(3 + seed, t, 0, net.minecraft.core.Holder.direct(SoundEvents.FIREWORK_ROCKET_BLAST), 0.9f + r.nextFloat() * 0.3f);
        soft(ctx, x, y, 90, 90, alpha(col, 0.6f * a * a));
        for (int i = 0; i < 22; i++) {
            float an = (float) (i / 22f * Math.PI * 2) + r.nextFloat() * 0.2f, sp = (26 + 26 * r.nextFloat()) * (1 - (float) Math.exp(-t * 4));
            int px = Math.round(x + (float) Math.cos(an) * sp), py = Math.round(y + (float) Math.sin(an) * sp + 16 * t * t);
            ctx.fill(px, py, px + 2, py + 2, alpha(i % 4 == 0 ? 0xFFFFFFFF : col, a));
        }
    }

    /** A sound once, when the show reaches {@code at}. */
    private static void play(int id, float t, float at, net.minecraft.core.Holder<SoundEvent> s, float pitch) {
        if (t < at || (sounds & 1 << id) != 0) return;
        sounds |= 1 << id;
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(s, pitch, id > 2 ? 0.35f : 0.7f));
    }

    private static float out(float q) {
        q = Math.max(0, Math.min(1, q));
        return 1 - (1 - q) * (1 - q) * (1 - q);
    }
}
