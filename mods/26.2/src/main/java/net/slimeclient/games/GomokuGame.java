package net.slimeclient.games;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Five in a Row (2.19): place stones on a 13x13 board, five in a line (any direction) wins. The computer weighs every
 * free point by the lines it would make for itself and block for you; Easy misses things, Hard also looks one reply ahead.
 */
public class GomokuGame extends VersusGame {
    private static final int N = 13;
    private static final int[] COLORS = {0xFF7CFF6B, 0xFFFF4DD8};
    private static final int[][] DIRS = {{1, 0}, {0, 1}, {1, 1}, {1, -1}};
    private final int[] cells = new int[N * N];
    private final float[] placedAt = new float[N * N];
    private int moves, last = -1;
    private int[] winCells;
    private float winAt;

    @Override
    public GameInfo info() {
        return GameInfo.byId("gomoku");
    }

    @Override
    public void reset() {
        java.util.Arrays.fill(cells, -1);
        moves = 0;
        last = -1;
        winCells = null;
        over = false;
        opponentLeft = false;
        subtitle = "";
        fx.clear();
        if (mode == Mode.CPU) me = cpuStarts ? 1 : 0;
    }

    @Override
    public int turn() {
        return moves % 2;
    }

    private static int[] five(int[] b, int i) {
        int who = b[i], x0 = i % N, y0 = i / N;
        for (int[] d : DIRS) {
            java.util.List<Integer> run = new java.util.ArrayList<>();
            run.add(i);
            for (int s = -1; s <= 1; s += 2) {
                int x = x0 + d[0] * s, y = y0 + d[1] * s;
                while (x >= 0 && y >= 0 && x < N && y < N && b[y * N + x] == who) {
                    run.add(y * N + x);
                    x += d[0] * s;
                    y += d[1] * s;
                }
            }
            if (run.size() >= 5) return run.stream().mapToInt(Integer::intValue).toArray();
        }
        return null;
    }

    private void play(int i, int who) {
        if (cells[i] >= 0) return;
        cells[i] = who;
        placedAt[i] = time;
        last = i;
        moves++;
        GameSound.play(who == 0 ? GameSound.S.PLACE : GameSound.S.PLACE2, 1.25f);
        int[] w = five(cells, i);
        if (w != null) {
            winCells = w;
            winAt = time;
            fx.shake(5);
            finish(who == me ? 1 : -1);
        } else if (moves == N * N) finish(0);
    }

    @Override
    public void remote(String move) {
        if (!move.startsWith("s")) return;
        int i = Integer.parseInt(move.substring(1));
        if (i >= 0 && i < N * N && turn() == them()) play(i, them());
    }

    @Override
    public void update(float dt) {
        time += dt;
        fx.update(dt);
        pollThinking(dt, 0.45f);
        if (over || online() || turn() == me || thinking()) return;
        int[] b = cells.clone();
        int cpu = them();
        String lv = level;
        think(() -> choose(b, cpu, lv), i -> {
            if (i != null && (Integer) i >= 0) play((Integer) i, cpu);
        });
    }

    // ------------------------------------------------------------------ the computer
    private static int choose(int[] b, int who, String level) {
        java.util.Random r = new java.util.Random();
        boolean empty = true;
        for (int c : b) if (c >= 0) empty = false;
        if (empty) return (N / 2) * N + N / 2;
        int best = -1;
        long bestS = Long.MIN_VALUE;
        for (int i = 0; i < N * N; i++) {
            if (b[i] >= 0 || !near(b, i)) continue;
            long s = score(b, i, who) * 11 / 10 + score(b, i, 1 - who); // attacking counts a little more
            if (level.equals("easy")) s = s / 3 + r.nextInt(4000);
            else if (level.equals("normal")) s += r.nextInt(60);
            if (level.equals("hard") && s < 1_000_000) {
                // the best answer the player would have after this
                b[i] = who;
                long reply = 0;
                for (int j = 0; j < N * N; j++) if (b[j] < 0 && near(b, j)) reply = Math.max(reply, score(b, j, 1 - who));
                b[i] = -1;
                s -= reply / 3;
            }
            if (s > bestS) {
                bestS = s;
                best = i;
            }
        }
        return best;
    }

    private static boolean near(int[] b, int i) {
        int x0 = i % N, y0 = i / N;
        for (int dy = -2; dy <= 2; dy++) for (int dx = -2; dx <= 2; dx++) {
            int x = x0 + dx, y = y0 + dy;
            if (x >= 0 && y >= 0 && x < N && y < N && b[y * N + x] >= 0) return true;
        }
        return false;
    }

    /** How good a stone of `who` at i would be: open fours, fours, open threes … */
    private static long score(int[] b, int i, int who) {
        long total = 0;
        int x0 = i % N, y0 = i / N;
        for (int[] d : DIRS) {
            int count = 1, open = 0;
            for (int s = -1; s <= 1; s += 2) {
                int x = x0 + d[0] * s, y = y0 + d[1] * s;
                while (x >= 0 && y >= 0 && x < N && y < N && b[y * N + x] == who) {
                    count++;
                    x += d[0] * s;
                    y += d[1] * s;
                }
                if (x >= 0 && y >= 0 && x < N && y < N && b[y * N + x] < 0) open++;
            }
            if (count >= 5) total += 10_000_000;
            else if (count == 4) total += open == 2 ? 1_000_000 : open == 1 ? 100_000 : 0;
            else if (count == 3) total += open == 2 ? 50_000 : open == 1 ? 1_000 : 0;
            else if (count == 2) total += open == 2 ? 500 : open == 1 ? 50 : 0;
            else total += open * 5;
        }
        return total;
    }

    // ------------------------------------------------------------------ input and drawing
    private float bx, by, cell = 14;

    @Override
    public boolean mouseDown(float mx, float my, int button) {
        if (button != 0 || !myTurn() || thinking()) return false;
        int cx = Math.round((mx - bx) / cell - 0.5f), cy = Math.round((my - by) / cell - 0.5f);
        if (cx < 0 || cy < 0 || cx >= N || cy >= N) return false;
        int i = cy * N + cx;
        if (cells[i] >= 0) return true;
        play(i, me);
        send("s" + i);
        return true;
    }

    @Override
    public void draw(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float mx, float my) {
        cell = (float) Math.floor(Math.min((w - 90) / N, (h - 24) / N));
        float size = cell * N;
        bx = (w - size) / 2;
        by = 2;
        float X = x + bx + fx.shakeX(), Y = y + by + fx.shakeY();
        Gfx.glow(ctx, X, Y, size, size, 6, 0x30FFC94D, 10);
        Gfx.round(ctx, X - 2, Y - 2, size + 4, size + 4, 6, 0xFF3A2C18);
        Gfx.round(ctx, X, Y, size, size, 5, 0xFF5C4526);
        for (int k = 0; k < N; k++) {
            float p = (k + 0.5f) * cell;
            Gfx.rect(ctx, X + cell / 2, Y + p - 0.5f, size - cell, 1, 0x70241A0C);
            Gfx.rect(ctx, X + p - 0.5f, Y + cell / 2, 1, size - cell, 0x70241A0C);
        }
        for (int s : new int[]{3, 9}) for (int t : new int[]{3, 9}) Gfx.circle(ctx, X + (s + 0.5f) * cell, Y + (t + 0.5f) * cell, 1.5f, 0x90241A0C);
        Gfx.circle(ctx, X + 6.5f * cell, Y + 6.5f * cell, 1.5f, 0x90241A0C);
        int hx = Math.round((mx - bx) / cell - 0.5f), hy = Math.round((my - by) / cell - 0.5f);
        for (int i = 0; i < N * N; i++) {
            float cx = X + (i % N + 0.5f) * cell, cy = Y + (i / N + 0.5f) * cell;
            if (cells[i] < 0) {
                if (myTurn() && !thinking() && hx == i % N && hy == i / N) Gfx.circle(ctx, cx, cy, cell * 0.38f, Gfx.alpha(COLORS[me], 0.4f));
                continue;
            }
            float t = Math.min(1, (time - placedAt[i]) * 7);
            boolean win = false;
            if (winCells != null) for (int wc : winCells) win |= wc == i;
            float pulse = win ? 1 + 0.12f * (float) Math.sin((time - winAt) * 9) : 1;
            float r = cell * 0.42f * (0.5f + 0.5f * t) * pulse;
            int col = COLORS[cells[i]];
            if (win) Gfx.glow(ctx, cx - r, cy - r, 2 * r, 2 * r, r, Gfx.alpha(col, 0.8f), 6);
            Gfx.circle(ctx, cx, cy + 1, r, Gfx.shade(col, 0.5f));
            Gfx.circle(ctx, cx, cy, r, col);
            Gfx.circle(ctx, cx - r * 0.35f, cy - r * 0.35f, r * 0.25f, 0x88FFFFFF);
            if (i == last && !win) Gfx.ring(ctx, cx, cy, r + 1.5f, 1, 0xCCFFFFFF);
        }
        for (int p = 0; p < 2; p++) {
            float sx = p == 0 ? x + bx / 2 : x + w - bx / 2;
            Gfx.circle(ctx, sx, y + 22, 9, COLORS[p]);
            Gfx.center(ctx, p == me ? "You" : opponent, sx, y + 36, turn() == p && !over ? COLORS[p] : 0xFF8C9A90, 0.65f);
        }
        Gfx.center(ctx, status(), x + w / 2, Y + size + 6, myTurn() ? COLORS[me] : 0xFFB0B8B3, 1);
        fx.draw(ctx, X, Y);
    }

    @Override
    public String help() {
        return "Click a point · five in a row (any direction) wins";
    }
}
