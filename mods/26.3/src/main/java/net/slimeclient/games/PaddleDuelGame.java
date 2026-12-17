package net.slimeclient.games;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayDeque;
import java.util.Locale;

/**
 * Paddle Duel (2.19): Paddle Clash against the computer or a friend, first to 5 goals. Both see themselves on the left.
 * Online, each game only judges its own paddle: when the ball comes to you, your game decides hit or goal and tells the
 * other one where the ball goes next, so the time the moves take to travel never costs anyone a point.
 * Moves (always from the sender's side, the other game mirrors them): "v:vy" serve, "h:y,vy,speed,paddleY" a return,
 * "g:vy" a goal against the sender, who then serves.
 */
public class PaddleDuelGame extends VersusGame {
    private static final float FW = 320, FH = 200, PW = 5, PH = 34, BALL = 5, LX = 12, RX = FW - 12;
    private static final int TARGET = 5;
    private float py, oy, oyShown, bx, by, vx, vy, serve, hitFlashL, hitFlashR, squashL, squashR, aimNoise;
    private int mine, theirs, rally;
    private boolean up, down, mouse, served, waiting;
    private float lastMy = -1;
    private final ArrayDeque<float[]> trail = new ArrayDeque<>();

    @Override
    public GameInfo info() {
        return GameInfo.byId("pongvs");
    }

    @Override
    public void reset() {
        mine = theirs = 0;
        over = false;
        opponentLeft = false;
        subtitle = "";
        py = oy = oyShown = FH / 2;
        fx.clear();
        served = false;
        waiting = true;
        bx = FW / 2;
        by = FH / 2;
        vx = vy = 0;
        if (mode == Mode.CPU) {
            me = cpuStarts ? 1 : 0;
            serveBall(me == 0 ? 1 : -1, randomVy());
            served = true;
        }
    }

    @Override
    public int turn() {
        return -1;
    }

    private float randomVy() {
        return (float) Math.sin((fx.rnd.nextFloat() - 0.5f) * 0.9f) * 150;
    }

    /** Ball to the middle, flying to the right (dir 1, at the other player) or to you (dir -1). */
    private void serveBall(int dir, float svy) {
        bx = FW / 2;
        by = FH / 2;
        vy = svy;
        vx = (float) Math.sqrt(Math.max(1, 150 * 150 - svy * svy)) * dir;
        serve = 0.9f;
        rally = 0;
        waiting = false;
        trail.clear();
        aimNoise = (fx.rnd.nextFloat() - 0.5f) * 20;
    }

    private static String f(float v) {
        return String.format(Locale.ROOT, "%.2f", v);
    }

    private float skill() {
        return level.equals("easy") ? 0.32f : level.equals("hard") ? 0.92f : 0.6f;
    }

    @Override
    public void remote(String move) {
        String[] p = move.substring(2).split(",");
        switch (move.charAt(0)) {
            case 'v' -> serveBall(-1, Float.parseFloat(p[0]));
            case 'h' -> {
                // they hit it back: it leaves their paddle (on the right here) towards you
                float ny = Float.parseFloat(p[0]), nvy = Float.parseFloat(p[1]), sp = Float.parseFloat(p[2]);
                oy = oyShown = Float.parseFloat(p[3]);
                by = ny;
                bx = RX - PW / 2 - BALL / 2 - 0.5f;
                vy = nvy;
                vx = -(float) Math.sqrt(Math.max(1, sp * sp - nvy * nvy));
                waiting = false;
                rally++;
                hitFlashR = 1;
                squashR = 1;
                GameSound.play(GameSound.S.PADDLE, 0.9f + Math.min(0.6f, rally * 0.03f));
                fx.burst(bx, by, 10, 0xFFFF5D7A, 90, 2.5f, 0.4f, 0);
            }
            case 'g' -> {
                // the ball got past them: your goal, and they serve
                scored(true);
                if (!over) serveBall(-1, Float.parseFloat(p[0]));
            }
            default -> {}
        }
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
        if (online() && !served) {
            served = true;
            if (me == 0) {
                float s = randomVy();
                serveBall(1, s);
                send("v:" + f(s));
            }
        }
        if (up || down) {
            mouse = false;
            py += (down ? 1 : -1) * 230 * dt;
        }
        py = Math.max(PH / 2, Math.min(FH - PH / 2, py));
        // the other paddle: the computer, or (online) a smooth guess between their moves
        float sk = online() ? 0.85f : skill();
        float target = vx > 0 && !waiting ? by + aimNoise * (1.2f - sk) : FH / 2;
        float speed = 90 + 170 * sk, d = target - oy;
        oy += Math.max(-speed * dt, Math.min(speed * dt, d * Math.min(1, dt * (4 + 8 * sk))));
        oy = Math.max(PH / 2, Math.min(FH - PH / 2, oy));
        oyShown = oy;
        if (waiting) return;
        if (serve > 0) {
            float before = serve;
            serve -= dt;
            if ((int) (before * 3) != (int) (serve * 3) && serve > 0) GameSound.play(GameSound.S.TICK, 1.2f, 0.5f);
            return;
        }
        for (int i = 0; i < 4 && !waiting && !over; i++) step(dt / 4);
        trail.addFirst(new float[]{bx, by});
        while (trail.size() > 10) trail.removeLast();
    }

    private void step(float dt) {
        bx += vx * dt;
        by += vy * dt;
        if (by < BALL / 2 || by > FH - BALL / 2) {
            by = Math.max(BALL / 2, Math.min(FH - BALL / 2, by));
            vy = by < FH / 2 ? Math.abs(vy) : -Math.abs(vy);
            GameSound.play(GameSound.S.WALL);
            fx.burst(bx, by, 5, 0xFF4DB8FF, 50, 2, 0.3f, 0);
        }
        // your paddle: only your game decides
        if (vx < 0 && bx - BALL / 2 <= LX + PW / 2 && bx > LX - 6 && Math.abs(by - py) < PH / 2 + BALL / 2) {
            float off = (by - py) / (PH / 2);
            float sp = (float) Math.min(380, Math.hypot(vx, vy) * 1.06f + 4);
            vx = (float) Math.cos(off) * sp;
            vy = (float) Math.sin(off) * sp;
            bx = LX + PW / 2 + BALL / 2 + 0.5f;
            rally++;
            hitFlashL = 1;
            squashL = 1;
            GameSound.play(GameSound.S.PADDLE, 0.9f + Math.min(0.6f, rally * 0.03f));
            fx.burst(bx, by, 10, 0xFF7CFF6B, 90, 2.5f, 0.4f, 0);
            fx.shake(2);
            send("h:" + f(by) + "," + f(vy) + "," + f(sp) + "," + f(py));
            aimNoise = (fx.rnd.nextFloat() - 0.5f) * 40;
            return;
        }
        if (bx < -10) {
            // past you
            scored(false);
            if (!over) {
                float s = randomVy();
                serveBall(1, s);
                send("g:" + f(s));
            } else send("g:0");
            return;
        }
        if (vx > 0 && online() && bx + BALL / 2 >= RX - PW / 2) {
            // it is at their paddle now: wait for their game to say what happened
            bx = RX - PW / 2 - BALL / 2;
            waiting = true;
            return;
        }
        if (vx > 0 && !online()) {
            if (bx + BALL / 2 >= RX - PW / 2 && bx < RX + 6 && Math.abs(by - oy) < PH / 2 + BALL / 2) {
                float off = (by - oy) / (PH / 2);
                float sp = (float) Math.min(380, Math.hypot(vx, vy) * 1.06f + 4);
                vx = -(float) Math.cos(off) * sp;
                vy = (float) Math.sin(off) * sp;
                bx = RX - PW / 2 - BALL / 2 - 0.5f;
                rally++;
                hitFlashR = 1;
                squashR = 1;
                aimNoise = (fx.rnd.nextFloat() - 0.5f) * 40;
                GameSound.play(GameSound.S.PADDLE, 0.9f + Math.min(0.6f, rally * 0.03f));
                fx.burst(bx, by, 10, 0xFFFF5D7A, 90, 2.5f, 0.4f, 0);
            } else if (bx > FW + 10) {
                scored(true);
                if (!over) serveBall(-1, randomVy());
            }
        }
    }

    private void scored(boolean you) {
        fx.shake(9);
        if (you) {
            mine++;
            GameSound.play(GameSound.S.POINT);
            fx.text(FW * 0.75f, FH / 2 - 10, "GOAL!", 0xFF7CFF6B, 1.6f);
            fx.burst(FW, by, 40, 0xFF7CFF6B, 160, 3, 0.8f, 0);
            fx.flash(0xFF7CFF6B, 0.25f);
        } else {
            theirs++;
            GameSound.play(GameSound.S.GOAL);
            fx.burst(0, by, 40, 0xFFFF5D7A, 160, 3, 0.8f, 0);
            fx.flash(0xFFFF5D7A, 0.25f);
        }
        if (mine >= TARGET || theirs >= TARGET) {
            subtitle = mine + " : " + theirs;
            finish(mine >= TARGET ? 1 : -1);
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
        float s = Math.min((w - 10) / FW, (h - 22) / FH);
        float ox = x + (w - FW * s) / 2 + fx.shakeX(), oyy = y + 2 + fx.shakeY();
        if (lastMy >= 0 && Math.abs(my - lastMy) > 0.5f) mouse = true;
        lastMy = my;
        if (mouse && !over) py = Math.max(PH / 2, Math.min(FH - PH / 2, (y + my - oyy) / s));

        Gfx.glow(ctx, ox, oyy, FW * s, FH * s, 6, 0x40FF4DD8, 10);
        Gfx.gradient(ctx, ox, oyy, FW * s, FH * s, 0xFF140B1C, 0xFF09060F, 8);
        Gfx.outline(ctx, ox, oyy, FW * s, FH * s, 4, 1, 0x55FF4DD8);
        for (float d = 4; d < FH; d += 12) Gfx.rect(ctx, ox + FW * s / 2 - 1, oyy + d * s, 2, 6 * s, 0x33FF4DD8);
        Gfx.ring(ctx, ox + FW * s / 2, oyy + FH * s / 2, 26 * s, 1, 0x22FF4DD8);
        Gfx.center(ctx, String.valueOf(mine), ox + FW * s * 0.25f, oyy + 10 * s, 0x667CFF6B, 2.6f * s);
        Gfx.center(ctx, String.valueOf(theirs), ox + FW * s * 0.75f, oyy + 10 * s, 0x66FF5D7A, 2.6f * s);
        for (int i = 0; i < TARGET; i++) {
            Gfx.circle(ctx, ox + FW * s * 0.25f - 16 * s + i * 8 * s, oyy + 38 * s, 2.2f * s, i < mine ? 0xFF7CFF6B : 0x337CFF6B);
            Gfx.circle(ctx, ox + FW * s * 0.75f - 16 * s + i * 8 * s, oyy + 38 * s, 2.2f * s, i < theirs ? 0xFFFF5D7A : 0x33FF5D7A);
        }
        paddle(ctx, ox, oyy, s, LX, py, 0xFF7CFF6B, hitFlashL, squashL);
        paddle(ctx, ox, oyy, s, RX, oyShown, 0xFFFF5D7A, hitFlashR, squashR);
        int i = 0;
        for (float[] t : trail) {
            float a = 0.35f * (1 - i / 10f);
            Gfx.circle(ctx, ox + t[0] * s, oyy + t[1] * s, BALL / 2 * s * (1 - i / 14f), Gfx.alpha(0xFFFFFFFF, a));
            i++;
        }
        if (!over && (served || !online())) {
            float pulse = serve > 0 || waiting ? 0.5f + 0.5f * (float) Math.sin(time * 20) : 1;
            Gfx.glow(ctx, ox + bx * s - 3, oyy + by * s - 3, 6, 6, 3, Gfx.alpha(0xFFFFFFFF, 0.5f * pulse), 6);
            Gfx.circle(ctx, ox + bx * s, oyy + by * s, BALL / 2 * s + 0.5f, Gfx.alpha(0xFFFFFFFF, pulse));
        }
        String st = over ? title : online() && waiting && !served ? "Waiting for " + opponent + "…" : "You  vs  " + opponent + "   ·   first to " + TARGET;
        Gfx.center(ctx, st, x + w / 2, oyy + FH * s + 6, 0xFFB0B8B3, 0.8f);
        fx.drawFlash(ctx, ox, oyy, FW * s, FH * s);
        fx.draw(ctx, ox, oyy, s);
    }

    private void paddle(GuiGraphicsExtractor ctx, float ox, float oy, float s, float cx, float cyy, int color, float flash, float squash) {
        float pw = (PW + squash * 2) * s, ph = (PH - squash * 4) * s;
        Gfx.glow(ctx, ox + cx * s - pw / 2, oy + cyy * s - ph / 2, pw, ph, pw / 2, Gfx.alpha(color, 0.45f + flash * 0.4f), 8);
        Gfx.round(ctx, ox + cx * s - pw / 2, oy + cyy * s - ph / 2, pw, ph, pw / 2, Gfx.mix(color, 0xFFFFFFFF, flash * 0.6f));
    }

    @Override
    public String help() {
        return "Mouse or ↑ ↓ / W S to move · first to " + TARGET + " goals wins";
    }
}
