package net.slimeclient.games;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayDeque;

/**
 * Paddle Clash: you (left) against the computer (right). Every return speeds the ball up and every goal you score makes
 * the computer sharper. The round ends when the computer has 5 goals; your goals are your score.
 */
public class PaddleGame extends Game {
    private static final float FW = 320, FH = 200, PW = 5, PH = 34, BALL = 5, CPU_WINS = 5;
    private float py, cy, bx, by, vx, vy, serve, hitFlashL, hitFlashR, squashL, squashR;
    private int cpuScore, rally;
    private boolean up, down, mouse;
    private float lastMy = -1, aimNoise;
    private final ArrayDeque<float[]> trail = new ArrayDeque<>();

    @Override
    public GameInfo info() {
        return GameInfo.byId("pong");
    }

    @Override
    public void reset() {
        score = cpuScore = 0;
        over = false;
        py = cy = FH / 2;
        fx.clear();
        serve(1);
    }

    private void serve(int dir) {
        bx = FW / 2;
        by = FH / 2;
        float sp = 150;
        double ang = (fx.rnd.nextFloat() - 0.5f) * 0.9f;
        vx = (float) Math.cos(ang) * sp * dir;
        vy = (float) Math.sin(ang) * sp;
        serve = 0.9f;
        rally = 0;
        trail.clear();
        aimNoise = (fx.rnd.nextFloat() - 0.5f) * 20;
    }

    private float cpuSkill() {
        return Math.min(1, 0.45f + score * 0.07f);
    }

    @Override
    public void update(float dt) {
        time += dt;
        fx.update(dt);
        hitFlashL = Math.max(0, hitFlashL - dt * 4);
        hitFlashR = Math.max(0, hitFlashR - dt * 4);
        squashL = Math.max(0, squashL - dt * 6);
        squashR = Math.max(0, squashR - dt * 6);
        if (over) return;
        // you
        if (up || down) {
            mouse = false;
            py += (down ? 1 : -1) * 230 * dt;
        }
        py = Math.max(PH / 2, Math.min(FH - PH / 2, py));
        // the computer follows the ball (with a bit of lag and error that shrink as you score)
        float skill = cpuSkill();
        float target = vx > 0 ? by + aimNoise * (1.2f - skill) : FH / 2;
        float speed = 90 + 170 * skill;
        float d = target - cy;
        cy += Math.max(-speed * dt, Math.min(speed * dt, d * Math.min(1, dt * (4 + 8 * skill))));
        cy = Math.max(PH / 2, Math.min(FH - PH / 2, cy));

        if (serve > 0) {
            float before = serve;
            serve -= dt;
            if ((int) (before * 3) != (int) (serve * 3) && serve > 0) GameSound.play(GameSound.S.TICK, 1.2f, 0.5f);
            return;
        }
        int steps = 4;
        for (int i = 0; i < steps; i++) step(dt / steps);
        trail.addFirst(new float[]{bx, by});
        while (trail.size() > 10) trail.removeLast();
    }

    private void step(float dt) {
        bx += vx * dt;
        by += vy * dt;
        if (by < BALL / 2) {
            by = BALL / 2;
            vy = Math.abs(vy);
            GameSound.play(GameSound.S.WALL);
            fx.burst(bx, by, 5, 0xFF4DB8FF, 50, 2, 0.3f, 0);
        } else if (by > FH - BALL / 2) {
            by = FH - BALL / 2;
            vy = -Math.abs(vy);
            GameSound.play(GameSound.S.WALL);
            fx.burst(bx, by, 5, 0xFF4DB8FF, 50, 2, 0.3f, 0);
        }
        // paddles
        float lx = 12, rx = FW - 12;
        if (vx < 0 && bx - BALL / 2 <= lx + PW / 2 && bx > lx - 6 && Math.abs(by - py) < PH / 2 + BALL / 2) {
            bounce(py, 1);
            hitFlashL = 1;
            squashL = 1;
        } else if (vx > 0 && bx + BALL / 2 >= rx - PW / 2 && bx < rx + 6 && Math.abs(by - cy) < PH / 2 + BALL / 2) {
            bounce(cy, -1);
            hitFlashR = 1;
            squashR = 1;
            aimNoise = (fx.rnd.nextFloat() - 0.5f) * 40;
        }
        if (bx < -10) goal(false);
        else if (bx > FW + 10) goal(true);
    }

    private void bounce(float paddle, int dir) {
        float off = (by - paddle) / (PH / 2); // -1..1
        float sp = (float) Math.min(420, Math.hypot(vx, vy) * 1.06f + 4);
        double ang = off * 1.0;
        vx = (float) Math.cos(ang) * sp * dir;
        vy = (float) Math.sin(ang) * sp;
        rally++;
        bx = dir > 0 ? 12 + PW / 2 + BALL / 2 + 0.5f : FW - 12 - PW / 2 - BALL / 2 - 0.5f;
        GameSound.play(GameSound.S.PADDLE, 0.9f + Math.min(0.6f, rally * 0.03f));
        fx.burst(bx, by, 10, dir > 0 ? 0xFF7CFF6B : 0xFFFF5D7A, 90, 2.5f, 0.4f, 0);
        fx.shake(2);
    }

    private void goal(boolean you) {
        fx.shake(9);
        if (you) {
            score++;
            GameSound.play(GameSound.S.POINT);
            fx.text(FW * 0.75f, FH / 2 - 10, "GOAL!", 0xFF7CFF6B, 1.6f);
            fx.burst(FW, by, 40, 0xFF7CFF6B, 160, 3, 0.8f, 0);
            fx.flash(0xFF7CFF6B, 0.25f);
            serve(-1);
        } else {
            cpuScore++;
            GameSound.play(GameSound.S.GOAL);
            fx.burst(0, by, 40, 0xFFFF5D7A, 160, 3, 0.8f, 0);
            fx.flash(0xFFFF5D7A, 0.25f);
            if (cpuScore >= CPU_WINS) {
                GameSound.play(GameSound.S.OVER);
                title = "Game Over";
                subtitle = "You scored " + score + (score == 1 ? " goal" : " goals");
                gameOver();
            } else serve(1);
        }
    }

    @Override
    public boolean keyDown(int key) {
        if (key == UP || key == W) up = true;
        else if (key == DOWN || key == S) down = true;
        else return false;
        return true;
    }

    @Override
    public void keyUp(int key) {
        if (key == UP || key == W) up = false;
        else if (key == DOWN || key == S) down = false;
    }

    @Override
    public void draw(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float mx, float my) {
        float s = Math.min((w - 10) / FW, (h - 10) / FH);
        float ox = x + (w - FW * s) / 2 + fx.shakeX(), oy = y + (h - FH * s) / 2 + fx.shakeY();
        // the mouse moves your paddle once it moves
        if (lastMy >= 0 && Math.abs(my - lastMy) > 0.5f) mouse = true;
        lastMy = my;
        if (mouse && !over) py = Math.max(PH / 2, Math.min(FH - PH / 2, (y + my - oy) / s));

        Gfx.glow(ctx, ox, oy, FW * s, FH * s, 6, 0x404DB8FF, 10);
        Gfx.gradient(ctx, ox, oy, FW * s, FH * s, 0xFF0B1220, 0xFF060A12, 8);
        Gfx.outline(ctx, ox, oy, FW * s, FH * s, 4, 1, 0x554DB8FF);
        for (float d = 4; d < FH; d += 12) Gfx.rect(ctx, ox + FW * s / 2 - 1, oy + d * s, 2, 6 * s, 0x334DB8FF);
        Gfx.ring(ctx, ox + FW * s / 2, oy + FH * s / 2, 26 * s, 1, 0x224DB8FF);
        // scores
        Gfx.center(ctx, String.valueOf(score), ox + FW * s * 0.25f, oy + 10 * s, 0x667CFF6B, 2.6f * s);
        Gfx.center(ctx, String.valueOf(cpuScore), ox + FW * s * 0.75f, oy + 10 * s, 0x66FF5D7A, 2.6f * s);
        for (int i = 0; i < CPU_WINS; i++) Gfx.circle(ctx, ox + FW * s * 0.75f - 16 * s + i * 8 * s, oy + 38 * s, 2.2f * s, i < cpuScore ? 0xFFFF5D7A : 0x33FF5D7A);
        // paddles
        paddle(ctx, ox, oy, s, 12, py, 0xFF7CFF6B, hitFlashL, squashL);
        paddle(ctx, ox, oy, s, FW - 12, cy, 0xFFFF5D7A, hitFlashR, squashR);
        // ball and its trail
        int i = 0;
        for (float[] t : trail) {
            float a = 0.35f * (1 - i / 10f);
            Gfx.circle(ctx, ox + t[0] * s, oy + t[1] * s, BALL / 2 * s * (1 - i / 14f), Gfx.alpha(0xFFFFFFFF, a));
            i++;
        }
        if (!over) {
            float pulse = serve > 0 ? 0.5f + 0.5f * (float) Math.sin(time * 20) : 1;
            Gfx.glow(ctx, ox + bx * s - 3, oy + by * s - 3, 6, 6, 3, Gfx.alpha(0xFFFFFFFF, 0.5f * pulse), 6);
            Gfx.circle(ctx, ox + bx * s, oy + by * s, BALL / 2 * s + 0.5f, Gfx.alpha(0xFFFFFFFF, pulse));
        }
        fx.drawFlash(ctx, ox, oy, FW * s, FH * s);
        fx.draw(ctx, ox, oy, s);
    }

    private void paddle(GuiGraphicsExtractor ctx, float ox, float oy, float s, float cx, float cyy, int color, float flash, float squash) {
        float pw = (PW + squash * 2) * s, ph = (PH - squash * 4) * s;
        Gfx.glow(ctx, ox + cx * s - pw / 2, oy + cyy * s - ph / 2, pw, ph, pw / 2, Gfx.alpha(color, 0.45f + flash * 0.4f), 8);
        Gfx.round(ctx, ox + cx * s - pw / 2, oy + cyy * s - ph / 2, pw, ph, pw / 2, Gfx.mix(color, 0xFFFFFFFF, flash * 0.6f));
    }

    @Override
    public String help() {
        return "Mouse or ↑ ↓ / W S to move · the computer wins at 5 goals";
    }
}
