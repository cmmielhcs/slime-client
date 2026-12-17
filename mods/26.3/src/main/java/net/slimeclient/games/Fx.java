package net.slimeclient.games;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/** Juice for the minigames: particles, floating texts, flashes and screen shake. Positions are in the game's own space. */
public final class Fx {
    private static final class P {
        float x, y, vx, vy, life, max, size, gravity, drag;
        int color;
        boolean square;
    }

    private static final class Txt {
        float x, y, life, max, scale;
        String text;
        int color;
    }

    public final Random rnd = new Random();
    private final List<P> ps = new ArrayList<>();
    private final List<Txt> texts = new ArrayList<>();
    private float shake, flash;
    private int flashColor;

    public void burst(float x, float y, int n, int color, float speed, float size, float life, float gravity) {
        for (int i = 0; i < n && ps.size() < 900; i++) {
            P p = new P();
            double ang = rnd.nextDouble() * Math.PI * 2;
            float sp = speed * (0.35f + rnd.nextFloat() * 0.65f);
            p.x = x;
            p.y = y;
            p.vx = (float) Math.cos(ang) * sp;
            p.vy = (float) Math.sin(ang) * sp;
            p.max = p.life = life * (0.6f + rnd.nextFloat() * 0.6f);
            p.size = size * (0.6f + rnd.nextFloat() * 0.7f);
            p.gravity = gravity;
            p.drag = 2.2f;
            p.color = color;
            p.square = rnd.nextBoolean();
            ps.add(p);
        }
    }

    /** Particles shooting upwards in a fountain (confetti for wins). */
    public void confetti(float x, float y, int n, float spread) {
        for (int i = 0; i < n && ps.size() < 900; i++) {
            P p = new P();
            p.x = x + (rnd.nextFloat() - 0.5f) * spread;
            p.y = y;
            p.vx = (rnd.nextFloat() - 0.5f) * 140;
            p.vy = -90 - rnd.nextFloat() * 160;
            p.max = p.life = 1.6f + rnd.nextFloat();
            p.size = 2 + rnd.nextFloat() * 2;
            p.gravity = 160;
            p.drag = 0.8f;
            p.color = Gfx.hsv(rnd.nextFloat(), 0.65f, 1);
            p.square = true;
            ps.add(p);
        }
    }

    /** A piece that breaks off and falls (cut stack layers, cleared rows). */
    public void debris(float x, float y, float vx, float vy, int color, float size) {
        P p = new P();
        p.x = x;
        p.y = y;
        p.vx = vx;
        p.vy = vy;
        p.max = p.life = 1.2f;
        p.size = size;
        p.gravity = 380;
        p.drag = 0.3f;
        p.color = color;
        p.square = true;
        ps.add(p);
    }

    public void text(float x, float y, String s, int color, float scale) {
        Txt t = new Txt();
        t.x = x;
        t.y = y;
        t.text = s;
        t.color = color;
        t.scale = scale;
        t.max = t.life = 1.1f;
        texts.add(t);
    }

    public void shake(float amount) {
        shake = Math.max(shake, amount);
    }

    public void flash(int color, float amount) {
        flashColor = color;
        flash = Math.max(flash, amount);
    }

    public void clear() {
        ps.clear();
        texts.clear();
        shake = flash = 0;
    }

    public boolean busy() {
        return !ps.isEmpty() || !texts.isEmpty();
    }

    public void update(float dt) {
        for (Iterator<P> it = ps.iterator(); it.hasNext(); ) {
            P p = it.next();
            p.life -= dt;
            if (p.life <= 0) {
                it.remove();
                continue;
            }
            float d = (float) Math.exp(-p.drag * dt);
            p.vx *= d;
            p.vy = p.vy * d + p.gravity * dt;
            p.x += p.vx * dt;
            p.y += p.vy * dt;
        }
        for (Iterator<Txt> it = texts.iterator(); it.hasNext(); ) {
            Txt t = it.next();
            t.life -= dt;
            t.y -= 22 * dt;
            if (t.life <= 0) it.remove();
        }
        shake = Math.max(0, shake - dt * 18);
        flash = Math.max(0, flash - dt * 3);
    }

    public float shakeX() {
        return shake <= 0 ? 0 : (rnd.nextFloat() - 0.5f) * shake;
    }

    public float shakeY() {
        return shake <= 0 ? 0 : (rnd.nextFloat() - 0.5f) * shake;
    }

    /** Draws particles and texts with the game's origin at (ox, oy). */
    public void draw(GuiGraphicsExtractor ctx, float ox, float oy) {
        draw(ctx, ox, oy, 1);
    }

    /** The same, for a game whose own units are scaled by {@code k} on screen. */
    public void draw(GuiGraphicsExtractor ctx, float ox, float oy, float k) {
        for (P p : ps) {
            float a = Math.min(1, p.life / p.max * 1.6f), s = p.size * (0.5f + 0.5f * p.life / p.max);
            if (p.square) Gfx.rect(ctx, ox + p.x * k - s / 2, oy + p.y * k - s / 2, s, s, Gfx.alpha(p.color, a));
            else Gfx.circle(ctx, ox + p.x * k, oy + p.y * k, s / 2, Gfx.alpha(p.color, a));
        }
        for (Txt t : texts) {
            float a = Math.min(1, t.life / t.max * 2), pop = 1 + Math.max(0, (t.life - t.max + 0.15f)) * 3;
            Gfx.centerShadow(ctx, t.text, ox + t.x * k, oy + t.y * k, Gfx.alpha(t.color, a), t.scale * pop);
        }
    }

    public void drawFlash(GuiGraphicsExtractor ctx, float x, float y, float w, float h) {
        if (flash > 0.01f) Gfx.rect(ctx, x, y, w, h, Gfx.alpha(flashColor, Math.min(0.6f, flash)));
    }
}
