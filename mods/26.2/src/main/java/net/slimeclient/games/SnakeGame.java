package net.slimeclient.games;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/** Slime Snake: a glowing snake eats slimeballs (10) and the odd golden one (50, for a few seconds) and speeds up. */
public class SnakeGame extends Game {
    private static final int GW = 24, GH = 16;
    private final List<int[]> body = new ArrayList<>(); // head first
    private final ArrayDeque<int[]> turns = new ArrayDeque<>();
    private int dx = 1, dy = 0, grow, eaten;
    private int[] food, gold;
    private float step, goldLife, eatPulse, deadTime;
    private boolean dead, started;

    @Override
    public GameInfo info() {
        return GameInfo.byId("snake");
    }

    @Override
    public void reset() {
        body.clear();
        for (int i = 0; i < 4; i++) body.add(new int[]{8 - i, GH / 2});
        dx = 1;
        dy = 0;
        grow = eaten = 0;
        score = 0;
        turns.clear();
        over = dead = started = false;
        gold = null;
        deadTime = 0;
        fx.clear();
        food = freeCell();
    }

    private int[] freeCell() {
        for (int tries = 0; tries < 500; tries++) {
            int x = fx.rnd.nextInt(GW), y = fx.rnd.nextInt(GH);
            boolean taken = false;
            for (int[] b : body) taken |= b[0] == x && b[1] == y;
            if (food != null) taken |= food[0] == x && food[1] == y;
            if (!taken) return new int[]{x, y};
        }
        return new int[]{0, 0};
    }

    private float interval() {
        return Math.max(0.055f, 0.125f - eaten * 0.0025f);
    }

    @Override
    public void update(float dt) {
        time += dt;
        fx.update(dt);
        eatPulse = Math.max(0, eatPulse - dt * 4);
        if (over) return;
        if (dead) {
            deadTime += dt;
            if (deadTime > 0.8f) {
                title = "Game Over";
                subtitle = "Length " + body.size();
                gameOver();
            }
            return;
        }
        if (!started) return;
        if (gold != null) {
            goldLife -= dt;
            if (goldLife <= 0) gold = null;
        }
        step += dt;
        while (step >= interval() && !dead) {
            step -= interval();
            advance();
        }
    }

    private void advance() {
        if (!turns.isEmpty()) {
            int[] t = turns.poll();
            dx = t[0];
            dy = t[1];
        }
        int[] head = body.get(0);
        int nx = head[0] + dx, ny = head[1] + dy;
        boolean hitSelf = false;
        for (int i = 0; i < body.size() - (grow > 0 ? 0 : 1); i++) hitSelf |= body.get(i)[0] == nx && body.get(i)[1] == ny;
        if (nx < 0 || ny < 0 || nx >= GW || ny >= GH || hitSelf) {
            dead = true;
            fx.shake(10);
            fx.flash(0xFFFF5D5D, 0.4f);
            for (int[] b : body) fx.burst((b[0] + 0.5f) * cell, (b[1] + 0.5f) * cell, 3, 0xFF4DFFE0, 80, 2.5f, 0.7f, 80);
            GameSound.play(GameSound.S.HIT);
            GameSound.play(GameSound.S.OVER, 1f, 0.6f);
            return;
        }
        body.add(0, new int[]{nx, ny});
        if (grow > 0) grow--;
        else body.remove(body.size() - 1);
        if (nx == food[0] && ny == food[1]) {
            eat(10, 0xFF7CFF6B);
            food = freeCell();
            if (gold == null && fx.rnd.nextInt(6) == 0) {
                gold = freeCell();
                goldLife = 5;
            }
        } else if (gold != null && nx == gold[0] && ny == gold[1]) {
            eat(50, 0xFFFFC94D);
            gold = null;
            grow += 2;
        } else GameSound.play(GameSound.S.TURN, 0.8f, 0.25f);
    }

    private void eat(int points, int color) {
        score += points;
        eaten++;
        grow += 2;
        eatPulse = 1;
        int[] h = body.get(0);
        fx.burst((h[0] + 0.5f) * cell, (h[1] + 0.5f) * cell, 16, color, 90, 2.5f, 0.5f, 0);
        fx.text((h[0] + 0.5f) * cell, h[1] * cell - 4, "+" + points, color, 0.9f);
        GameSound.play(points > 10 ? GameSound.S.COIN : GameSound.S.EAT, 1f + Math.min(0.5f, eaten * 0.01f));
    }

    @Override
    public boolean keyDown(int key) {
        int[] d = switch (key) {
            case LEFT, A -> new int[]{-1, 0};
            case RIGHT, D -> new int[]{1, 0};
            case UP, W -> new int[]{0, -1};
            case DOWN, S -> new int[]{0, 1};
            default -> null;
        };
        if (d == null || over || dead) return false;
        int[] last = turns.isEmpty() ? new int[]{dx, dy} : turns.peekLast();
        if (d[0] == -last[0] && d[1] == -last[1]) return true; // no turning back into yourself
        if (d[0] == last[0] && d[1] == last[1]) return true;
        if (turns.size() < 3) turns.add(d);
        started = true;
        return true;
    }

    private float cell = 10;

    @Override
    public void draw(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float mx, float my) {
        cell = (float) Math.floor(Math.min((w - 10) / GW, (h - 6) / GH));
        float bw = GW * cell, bh = GH * cell;
        float ox = x + (w - bw) / 2 + fx.shakeX(), oy = y + (h - bh) / 2 + fx.shakeY();
        Gfx.glow(ctx, ox - 3, oy - 3, bw + 6, bh + 6, 6, 0x404DFFE0, 10);
        Gfx.round(ctx, ox - 3, oy - 3, bw + 6, bh + 6, 6, 0xFF07110F);
        for (int gy = 0; gy < GH; gy++) for (int gx = 0; gx < GW; gx++) {
            if (((gx + gy) & 1) == 0) Gfx.rect(ctx, ox + gx * cell, oy + gy * cell, cell, cell, 0x0CFFFFFF);
        }
        // food
        float bob = (float) Math.sin(time * 5) * 0.08f;
        Gfx.glow(ctx, ox + food[0] * cell + 1, oy + food[1] * cell + 1, cell - 2, cell - 2, cell / 2, 0x707CFF6B, 6);
        Gfx.circle(ctx, ox + (food[0] + 0.5f) * cell, oy + (food[1] + 0.5f) * cell, cell * (0.36f + bob), 0xFF7CFF6B);
        Gfx.circle(ctx, ox + (food[0] + 0.38f) * cell, oy + (food[1] + 0.38f) * cell, cell * 0.1f, 0xCCFFFFFF);
        if (gold != null) {
            float blink = goldLife < 1.5f && (int) (time * 8) % 2 == 0 ? 0.4f : 1;
            Gfx.glow(ctx, ox + gold[0] * cell, oy + gold[1] * cell, cell, cell, cell / 2, Gfx.alpha(0x90FFC94D, blink), 8);
            Gfx.circle(ctx, ox + (gold[0] + 0.5f) * cell, oy + (gold[1] + 0.5f) * cell, cell * 0.42f, Gfx.alpha(0xFFFFC94D, blink));
            Gfx.circle(ctx, ox + (gold[0] + 0.36f) * cell, oy + (gold[1] + 0.36f) * cell, cell * 0.12f, Gfx.alpha(0xFFFFFFFF, blink));
        }
        // body: tail to head, colour running from mint to teal
        int n = body.size();
        for (int i = n - 1; i >= 0; i--) {
            int[] b = body.get(i);
            float bx = b[0], by = b[1];
            float k = n <= 1 ? 0 : i / (float) (n - 1);
            int col = Gfx.mix(0xFF7CFF6B, 0xFF1FA8A0, k);
            if (dead) col = Gfx.mix(col, 0xFF555555, Math.min(1, deadTime * 2));
            float pad = i == 0 ? cell * 0.04f : cell * (0.1f + 0.06f * k);
            float pulse = i == 0 ? eatPulse * cell * 0.1f : 0;
            Gfx.round(ctx, ox + bx * cell + pad - pulse, oy + by * cell + pad - pulse, cell - pad * 2 + pulse * 2, cell - pad * 2 + pulse * 2, cell * 0.3f, col);
            // fill the joints so the body reads as one
            if (i < n - 1) {
                int[] nb = body.get(i + 1);
                float jx = (b[0] + nb[0]) / 2f, jy = (b[1] + nb[1]) / 2f;
                Gfx.rect(ctx, ox + jx * cell + pad, oy + jy * cell + pad, cell - pad * 2, cell - pad * 2, col);
            }
        }
        // eyes
        int[] head = body.get(0);
        float hx = ox + (head[0] + 0.5f) * cell, hy = oy + (head[1] + 0.5f) * cell;
        float ex = -dy * cell * 0.2f, ey = dx * cell * 0.2f, fwdX = dx * cell * 0.12f, fwdY = dy * cell * 0.12f;
        for (int sgn = -1; sgn <= 1; sgn += 2) {
            Gfx.circle(ctx, hx + ex * sgn + fwdX, hy + ey * sgn + fwdY, cell * 0.14f, 0xFFFFFFFF);
            Gfx.circle(ctx, hx + ex * sgn + fwdX * 1.5f, hy + ey * sgn + fwdY * 1.5f, cell * 0.07f, dead ? 0xFFFF5D5D : 0xFF0B140E);
        }
        if (!started && !over) Gfx.centerShadow(ctx, "Press an arrow key to start", ox + bw / 2, oy + bh * 0.7f, 0xFFFFFFFF, 1);
        fx.drawFlash(ctx, ox, oy, bw, bh);
        fx.draw(ctx, ox, oy);
    }

    @Override
    public String help() {
        return "Arrow keys or W A S D · golden slimeballs are worth 50";
    }
}
