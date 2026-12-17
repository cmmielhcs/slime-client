package net.slimeclient.games;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;

/**
 * Tower Stack: a slab slides back and forth; drop it onto the tower. What hangs over breaks off. A perfect drop keeps the
 * full width and climbs the scale; three perfect drops in a row grow the slab back a little.
 */
public class StackGame extends Game {
    private static final float FW = 220, LAYER = 11, START_W = 100, DEPTH = 7;
    private final List<float[]> layers = new ArrayList<>(); // x, width, hue
    private float cx, cw, dir = 1, speed, cam, camTarget, dropFlash, hue0;
    private int perfects;
    private boolean dead;
    private float deadTime;

    @Override
    public GameInfo info() {
        return GameInfo.byId("stack");
    }

    @Override
    public void reset() {
        layers.clear();
        hue0 = fx.rnd.nextFloat();
        layers.add(new float[]{(FW - START_W) / 2, START_W, hue0});
        score = perfects = 0;
        over = dead = false;
        deadTime = 0;
        cam = camTarget = 0;
        fx.clear();
        next();
    }

    private void next() {
        float[] top = layers.get(layers.size() - 1);
        cw = top[1];
        dir = layers.size() % 2 == 0 ? 1 : -1;
        cx = dir > 0 ? -cw : FW;
        speed = Math.min(190, 85 + layers.size() * 3.2f);
    }

    private float hue(int i) {
        return (hue0 + i * 0.025f) % 1f;
    }

    private void drop() {
        if (dead || over) return;
        float[] top = layers.get(layers.size() - 1);
        float left = Math.max(cx, top[0]), right = Math.min(cx + cw, top[0] + top[1]);
        float overlap = right - left;
        float yLevel = layers.size() * LAYER;
        if (overlap <= 0) {
            // missed completely: the slab falls
            fx.debris(cx + cw / 2, -yLevel, dir * 40, 0, color(layers.size()), Math.min(30, cw));
            dead = true;
            fx.shake(8);
            GameSound.play(GameSound.S.OVER);
            return;
        }
        if (Math.abs(cx - top[0]) < 2.5f) {
            // perfect
            perfects++;
            cx = top[0];
            if (perfects >= 3 && cw < START_W) {
                float grow = Math.min(6, START_W - cw);
                cx -= grow / 2;
                cw += grow;
                fx.text(FW / 2, -yLevel - 20, "GROW!", 0xFFFFFFFF, 1.1f);
            }
            layers.add(new float[]{cx, cw, hue(layers.size())});
            GameSound.play(GameSound.S.PERFECT, (float) Math.pow(2, Math.min(12, perfects - 1) / 12.0));
            fx.burst(cx + cw / 2, -yLevel, 18, 0xFFFFFFFF, 110, 2.5f, 0.5f, 0);
            fx.text(FW / 2, -yLevel - 10, perfects > 1 ? "PERFECT x" + perfects : "PERFECT", 0xFFFFFFFF, 1);
            dropFlash = 1;
        } else {
            perfects = 0;
            // the overhang breaks off and falls
            float cutX = cx < top[0] ? cx : right, cutW = cw - overlap;
            fx.debris(cutX + cutW / 2, -yLevel - LAYER / 2, (cx < top[0] ? -1 : 1) * 30, -20, color(layers.size()), Math.min(40, cutW));
            for (int i = 0; i < 4; i++) fx.burst(cutX + cutW / 2, -yLevel, 1, color(layers.size()), 50, 2, 0.4f, 200);
            layers.add(new float[]{left, overlap, hue(layers.size())});
            GameSound.play(GameSound.S.CUT, 1.1f - Math.min(0.4f, cutW / 100f));
            fx.shake(2);
        }
        score = layers.size() - 1;
        if (score % 10 == 0) {
            GameSound.play(GameSound.S.LEVEL);
            fx.text(FW / 2, -yLevel - 28, score + " layers!", 0xFFFFC94D, 1.2f);
        }
        camTarget = Math.max(0, layers.size() * LAYER - 70);
        next();
    }

    private int color(int i) {
        return Gfx.hsv(hue(i), 0.55f, 0.95f);
    }

    @Override
    public void update(float dt) {
        time += dt;
        fx.update(dt);
        dropFlash = Math.max(0, dropFlash - dt * 3);
        cam += (camTarget - cam) * Math.min(1, dt * 6);
        if (over) return;
        if (dead) {
            deadTime += dt;
            if (deadTime > 1) {
                title = "Tower fell";
                subtitle = score + (score == 1 ? " layer" : " layers");
                gameOver();
            }
            return;
        }
        cx += dir * speed * dt;
        if (cx > FW - cw * 0.15f && dir > 0) dir = -1;
        if (cx < -cw * 0.85f && dir < 0) dir = 1;
    }

    @Override
    public boolean keyDown(int key) {
        if (key == SPACE || key == ENTER || key == DOWN) {
            drop();
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDown(float mx, float my, int button) {
        if (button == 0) {
            drop();
            return true;
        }
        return false;
    }

    @Override
    public void draw(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float mx, float my) {
        float s = Math.min((w - 10) / FW, 1.6f);
        float ox = x + (w - FW * s) / 2 + fx.shakeX(), base = y + h - 24 + fx.shakeY() + cam * s;
        float hueBg = hue(layers.size());
        ctx.enableScissor((int) x, (int) y, (int) (x + w), (int) (y + h));
        Gfx.gradient(ctx, x, y, w, h, Gfx.hsv(hueBg, 0.35f, 0.28f), Gfx.hsv((hueBg + 0.08f) % 1, 0.5f, 0.12f), 12);
        // stars drifting with the camera
        for (int i = 0; i < 30; i++) {
            float sx = (i * 73 % 100) / 100f * w, sy = ((i * 37 % 100) / 100f * h + cam * 0.2f * s) % h;
            Gfx.rect(ctx, x + sx, y + sy, 1, 1, 0x40FFFFFF);
        }
        // the ground slab
        Gfx.rect(ctx, ox - 30 * s, base, FW * s + 60 * s, 30 * s, 0x50000000);
        int first = Math.max(0, (int) ((cam - 40) / LAYER) - 2);
        for (int i = first; i < layers.size(); i++) {
            float[] l = layers.get(i);
            slab(ctx, ox + l[0] * s, base - (i + 1) * LAYER * s, l[1] * s, LAYER * s, Gfx.hsv(l[2], 0.55f, 0.95f), s, i == layers.size() - 1 ? dropFlash : 0);
        }
        if (!dead && !over) {
            float yy = base - (layers.size() + 1) * LAYER * s;
            slab(ctx, ox + cx * s, yy, cw * s, LAYER * s, color(layers.size()), s, 0);
        }
        fx.draw(ctx, ox, base, s);
        Gfx.centerShadow(ctx, String.valueOf(score), x + w / 2, y + 10, 0xFFFFFFFF, 2.4f);
        if (score == 0 && !dead) Gfx.centerShadow(ctx, "Space or click to drop", x + w / 2, y + 36, 0xCCFFFFFF, 0.9f);
        ctx.disableScissor();
    }

    /** A slab with a lighter top face and a darker side, for a bit of depth. */
    private void slab(GuiGraphicsExtractor ctx, float x, float y, float w, float h, int color, float s, float flash) {
        float d = DEPTH * s;
        Gfx.rect(ctx, x + d * 0.5f, y - d * 0.5f, w, d * 0.5f, Gfx.shade(color, 1.25f));
        Gfx.rect(ctx, x + w, y - d * 0.5f + 0.5f, d * 0.5f, h, Gfx.shade(color, 0.55f));
        Gfx.rect(ctx, x, y, w, h, color);
        Gfx.rect(ctx, x, y + h - 2 * s, w, 2 * s, Gfx.shade(color, 0.8f));
        if (flash > 0) Gfx.rect(ctx, x, y - d * 0.5f, w + d * 0.5f, h + d * 0.5f, Gfx.alpha(0xFFFFFFFF, flash * 0.7f));
    }

    @Override
    public String help() {
        return "Space or click to drop the slab";
    }
}
