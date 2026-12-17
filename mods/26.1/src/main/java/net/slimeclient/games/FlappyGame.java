package net.slimeclient.games;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;

/** Flappy Slime: a bouncy slime flaps through gaps between crystal pillars. Each gap passed is a point. */
public class FlappyGame extends Game {
    private static final float FW = 320, FH = 200, GROUND = 182, R = 7, SPEED = 78, GAP_EVERY = 92;
    private float sy, vy, rotation, squash, scroll, nextPillar, deadTime;
    private boolean started, dead;
    private final List<float[]> pillars = new ArrayList<>(); // x, gap centre, gap size, passed
    private final float[] clouds = new float[12];

    @Override
    public GameInfo info() {
        return GameInfo.byId("flappy");
    }

    @Override
    public void reset() {
        score = 0;
        over = dead = started = false;
        sy = FH / 2 - 10;
        vy = 0;
        pillars.clear();
        nextPillar = 60;
        deadTime = 0;
        fx.clear();
        for (int i = 0; i < clouds.length; i += 2) {
            clouds[i] = fx.rnd.nextFloat() * FW;
            clouds[i + 1] = 15 + fx.rnd.nextFloat() * 70;
        }
    }

    private void flap() {
        if (dead) return;
        started = true;
        vy = -170;
        squash = 1;
        GameSound.play(GameSound.S.FLAP, 0.95f + fx.rnd.nextFloat() * 0.12f);
        fx.burst(70 - R, sy + R, 4, 0xAA7CFF6B, 40, 2, 0.35f, 60);
    }

    @Override
    public void update(float dt) {
        time += dt;
        fx.update(dt);
        squash = Math.max(0, squash - dt * 5);
        if (over) return;
        if (!started) {
            sy = FH / 2 - 10 + (float) Math.sin(time * 4) * 4;
            scroll += SPEED * dt * 0.5f;
            return;
        }
        if (dead) {
            vy += 600 * dt;
            sy = Math.min(GROUND - R, sy + vy * dt);
            rotation = Math.min(1.6f, rotation + dt * 6);
            deadTime += dt;
            if (deadTime > 0.9f) {
                title = "Game Over";
                subtitle = score + (score == 1 ? " gap" : " gaps");
                gameOver();
            }
            return;
        }
        float speed = SPEED + Math.min(40, score * 1.2f);
        scroll += speed * dt;
        vy = Math.min(320, vy + 560 * dt);
        sy += vy * dt;
        rotation = Math.max(-0.45f, Math.min(1.3f, vy / 260f));
        if (sy < R) {
            sy = R;
            vy = 0;
        }
        nextPillar -= speed * dt;
        if (nextPillar <= 0) {
            nextPillar += GAP_EVERY;
            float gap = Math.max(46, 64 - score * 0.6f);
            float centre = 34 + gap / 2 + fx.rnd.nextFloat() * (GROUND - 68 - gap);
            pillars.add(new float[]{FW + 20, centre, gap, 0});
        }
        for (int i = pillars.size() - 1; i >= 0; i--) {
            float[] p = pillars.get(i);
            p[0] -= speed * dt;
            if (p[0] < -30) {
                pillars.remove(i);
                continue;
            }
            if (p[3] == 0 && p[0] + 13 < 70) {
                p[3] = 1;
                score++;
                GameSound.play(GameSound.S.COIN, 1f + Math.min(0.5f, (score % 10) * 0.04f));
                fx.burst(p[0] + 13, p[1], 8, 0xFFFFC94D, 70, 2.5f, 0.5f, 0);
                if (score % 10 == 0) {
                    fx.text(FW / 2, 40, score + "!", 0xFFFFC94D, 1.5f);
                    GameSound.play(GameSound.S.LEVEL);
                }
            }
            // hit test: the slime is a circle, pillars are boxes 26 wide
            if (70 + R - 2 > p[0] && 70 - R + 2 < p[0] + 26) {
                if (sy - R + 2 < p[1] - p[2] / 2 || sy + R - 2 > p[1] + p[2] / 2) die();
            }
        }
        if (sy + R >= GROUND) {
            sy = GROUND - R;
            die();
        }
    }

    private void die() {
        if (dead) return;
        dead = true;
        vy = -120;
        fx.shake(10);
        fx.flash(0xFFFFFFFF, 0.5f);
        fx.burst(70, sy, 30, 0xFF7CFF6B, 140, 3, 0.8f, 200);
        GameSound.play(GameSound.S.HIT);
        GameSound.play(GameSound.S.OVER, 1f, 0.6f);
    }

    @Override
    public boolean keyDown(int key) {
        if (key == SPACE || key == UP || key == W) {
            if (!over) flap();
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDown(float mx, float my, int button) {
        if (button == 0 && !over) {
            flap();
            return true;
        }
        return false;
    }

    private static final String[] SLIME = {
            ".############.",
            "##############",
            "#l############",
            "#ll##ww##ww###",
            "#l###wk##wk###",
            "#####kk##kk###",
            "##############",
            "#####dddd#####",
            "##############",
            "d############d",
            ".dddddddddddd.",
    };

    @Override
    public void draw(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float mx, float my) {
        float s = Math.min((w - 10) / FW, (h - 6) / FH);
        float ox = x + (w - FW * s) / 2 + fx.shakeX(), oy = y + (h - FH * s) / 2 + fx.shakeY();
        float W = FW * s, H = FH * s;
        ctxScissor(ctx, ox, oy, W, H, true);
        // sky, sun, clouds, hills (parallax)
        Gfx.gradient(ctx, ox, oy, W, H, 0xFF2B1E4F, 0xFFFF8F6B, 14);
        Gfx.glow(ctx, ox + W * 0.72f - 14 * s, oy + 60 * s, 28 * s, 28 * s, 14 * s, 0x60FFE08A, 16);
        Gfx.circle(ctx, ox + W * 0.72f, oy + 74 * s, 14 * s, 0xFFFFE6A0);
        for (int i = 0; i < clouds.length; i += 2) {
            float cx = ((clouds[i] - scroll * 0.15f) % (FW + 60) + FW + 60) % (FW + 60) - 30;
            float cy = clouds[i + 1];
            Gfx.round(ctx, ox + cx * s, oy + cy * s, 34 * s, 9 * s, 4.5f * s, 0x40FFFFFF);
            Gfx.round(ctx, ox + (cx + 8) * s, oy + (cy - 5) * s, 18 * s, 9 * s, 4.5f * s, 0x40FFFFFF);
        }
        for (int i = -1; i < 8; i++) {
            float hx = (i * 60 - (scroll * 0.35f) % 60);
            Gfx.round(ctx, ox + hx * s, oy + (GROUND - 30 - (i * 37 % 3) * 8) * s, 70 * s, 60 * s, 30 * s, 0xFF3A2C5E);
        }
        // pillars: purple crystal
        for (float[] p : pillars) {
            float px = ox + p[0] * s, top = p[1] - p[2] / 2, bot = p[1] + p[2] / 2;
            pillar(ctx, px, oy, 26 * s, top * s, s, true);
            pillar(ctx, px, oy + bot * s, 26 * s, (GROUND - bot) * s, s, false);
        }
        // ground
        Gfx.rect(ctx, ox, oy + GROUND * s, W, (FH - GROUND) * s, 0xFF2E7D32);
        Gfx.rect(ctx, ox, oy + GROUND * s, W, 3 * s, 0xFF7CFF6B);
        for (int i = -1; i < 20; i++) {
            float gx = i * 20 - scroll % 20;
            Gfx.rect(ctx, ox + gx * s, oy + (GROUND + 6) * s, 10 * s, 3 * s, 0xFF256B29);
        }
        // the slime
        float px = 2.0f * s, bob = squash * 0.25f;
        float sw = 14 * px * (1 + bob * 0.3f), sh = 11 * px * (1 - bob * 0.3f);
        float cx = ox + 70 * s, cy = oy + sy * s;
        float lean = rotation * 3 * s;
        Gfx.glow(ctx, cx - sw / 2, cy - sh / 2, sw, sh, 4 * s, 0x407CFF6B, 6);
        Gfx.sprite(ctx, SLIME, cx - sw / 2, cy - sh / 2 + lean * 0.3f, Math.min(sw / 14, px * 1.1f), 0xFF5EDB57, 0xFF1F5C22, 1);
        if (!started && !over) {
            Gfx.centerShadow(ctx, "Press Space to flap", ox + W / 2, oy + H * 0.68f, 0xFFFFFFFF, 1);
        }
        Gfx.centerShadow(ctx, String.valueOf(score), ox + W / 2, oy + 8 * s, 0xFFFFFFFF, 2.2f);
        fx.drawFlash(ctx, ox, oy, W, H);
        fx.draw(ctx, ox, oy, s);
        ctxScissor(ctx, 0, 0, 0, 0, false);
    }

    private void pillar(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float s, boolean top) {
        if (h <= 0) return;
        Gfx.rect(ctx, x, y, w, h, 0xFF6A3FB5);
        Gfx.rect(ctx, x + w * 0.12f, y, w * 0.18f, h, 0xFF9A6BEA);
        Gfx.rect(ctx, x + w * 0.75f, y, w * 0.12f, h, 0xFF4E2C8A);
        float capH = 8 * s, capY = top ? y + h - capH : y;
        Gfx.round(ctx, x - 3 * s, capY, w + 6 * s, capH, 2 * s, 0xFF8650D6);
        Gfx.rect(ctx, x - 1 * s, capY + 1.5f * s, (w + 2 * s) * 0.4f, 2 * s, 0xFFC7A6FF);
    }

    private static void ctxScissor(GuiGraphicsExtractor ctx, float x, float y, float w, float h, boolean on) {
        if (on) ctx.enableScissor((int) x, (int) y, (int) Math.ceil(x + w), (int) Math.ceil(y + h));
        else ctx.disableScissor();
    }

    @Override
    public String help() {
        return "Space, ↑ or click to flap";
    }
}
