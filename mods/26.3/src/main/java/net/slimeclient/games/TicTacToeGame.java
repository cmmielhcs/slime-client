package net.slimeclient.games;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Tic Tac Toe against the computer (Easy plays loosely, Hard never loses) or a friend. Player 0 is X. */
public class TicTacToeGame extends VersusGame {
    private static final int[][] LINES = {{0, 1, 2}, {3, 4, 5}, {6, 7, 8}, {0, 3, 6}, {1, 4, 7}, {2, 5, 8}, {0, 4, 8}, {2, 4, 6}};
    private final int[] cells = new int[9]; // -1 empty, else player
    private final float[] placedAt = new float[9];
    private int moves, winLine = -1;
    private float winAt;

    @Override
    public GameInfo info() {
        return GameInfo.byId("tictactoe");
    }

    @Override
    public void reset() {
        java.util.Arrays.fill(cells, -1);
        moves = 0;
        winLine = -1;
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

    private void play(int i, int who) {
        cells[i] = who;
        placedAt[i] = time;
        moves++;
        GameSound.play(who == 0 ? GameSound.S.PLACE : GameSound.S.PLACE2, 1.2f);
        int w = winner(cells);
        if (w >= 0) {
            for (int l = 0; l < 8; l++) if (cells[LINES[l][0]] == w && cells[LINES[l][1]] == w && cells[LINES[l][2]] == w) winLine = l;
            winAt = time;
            fx.shake(5);
            finish(w == me ? 1 : -1);
        } else if (moves == 9) finish(0);
    }

    private static int winner(int[] c) {
        for (int[] l : LINES) if (c[l[0]] >= 0 && c[l[0]] == c[l[1]] && c[l[1]] == c[l[2]]) return c[l[0]];
        return -1;
    }

    @Override
    public void remote(String move) {
        if (!move.startsWith("c")) return;
        int i = Integer.parseInt(move.substring(1));
        if (i >= 0 && i < 9 && cells[i] < 0 && turn() == them()) play(i, them());
    }

    @Override
    public void update(float dt) {
        time += dt;
        fx.update(dt);
        pollThinking(dt, 0.45f);
        if (over || online() || turn() == me || thinking()) return;
        int[] board = cells.clone();
        int cpu = them();
        think(() -> best(board, cpu), i -> {
            if (i != null && cells[(Integer) i] < 0) play((Integer) i, cpu);
        });
    }

    private int best(int[] board, int cpu) {
        java.util.Random r = new java.util.Random();
        java.util.List<Integer> free = new java.util.ArrayList<>();
        for (int i = 0; i < 9; i++) if (board[i] < 0) free.add(i);
        float sloppy = level.equals("easy") ? 0.6f : level.equals("normal") ? 0.22f : 0;
        if (r.nextFloat() < sloppy) {
            // even a sloppy computer takes a win it can see
            for (int i : free) {
                board[i] = cpu;
                boolean w = winner(board) == cpu;
                board[i] = -1;
                if (w) return i;
            }
            return free.get(r.nextInt(free.size()));
        }
        int bestScore = Integer.MIN_VALUE;
        java.util.List<Integer> bests = new java.util.ArrayList<>();
        for (int i : free) {
            board[i] = cpu;
            int s = -negamax(board, 1 - cpu, 1);
            board[i] = -1;
            if (s > bestScore) {
                bestScore = s;
                bests.clear();
            }
            if (s == bestScore) bests.add(i);
        }
        return bests.get(r.nextInt(bests.size()));
    }

    private static int negamax(int[] b, int who, int depth) {
        int w = winner(b);
        if (w >= 0) return w == who ? 10 - depth : depth - 10;
        boolean full = true;
        int best = Integer.MIN_VALUE;
        for (int i = 0; i < 9; i++) {
            if (b[i] >= 0) continue;
            full = false;
            b[i] = who;
            best = Math.max(best, -negamax(b, 1 - who, depth + 1));
            b[i] = -1;
        }
        return full ? 0 : best;
    }

    private float bx, by, size;

    @Override
    public boolean mouseDown(float mx, float my, int button) {
        if (button != 0 || !myTurn() || thinking()) return false;
        int cx = (int) Math.floor((mx - bx) / (size / 3)), cy = (int) Math.floor((my - by) / (size / 3));
        if (cx < 0 || cy < 0 || cx > 2 || cy > 2) return false;
        int i = cy * 3 + cx;
        if (cells[i] >= 0) return true;
        play(i, me);
        send("c" + i);
        return true;
    }

    @Override
    public void draw(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float mx, float my) {
        size = Math.min(w - 20, h - 30);
        bx = (w - size) / 2;
        by = 4;
        float X = x + bx + fx.shakeX(), Y = y + by + fx.shakeY(), c = size / 3;
        Gfx.glow(ctx, X, Y, size, size, 10, 0x30C77DFF, 12);
        Gfx.round(ctx, X, Y, size, size, 10, 0xFF100D16);
        for (int i = 1; i < 3; i++) {
            Gfx.round(ctx, X + i * c - 1.5f, Y + 8, 3, size - 16, 1.5f, 0xFF2E2540);
            Gfx.round(ctx, X + 8, Y + i * c - 1.5f, size - 16, 3, 1.5f, 0xFF2E2540);
        }
        int hx = (int) Math.floor((mx - bx) / c), hy = (int) Math.floor((my - by) / c);
        for (int i = 0; i < 9; i++) {
            float cx = X + (i % 3) * c + c / 2, cy = Y + (i / 3) * c + c / 2;
            if (cells[i] < 0) {
                if (myTurn() && !thinking() && hx == i % 3 && hy == i / 3) mark(ctx, cx, cy, c, me, 0.25f, 1);
                continue;
            }
            float t = Math.min(1, (time - placedAt[i]) * 6);
            boolean onLine = winLine >= 0 && (LINES[winLine][0] == i || LINES[winLine][1] == i || LINES[winLine][2] == i);
            float pulse = onLine ? 1 + 0.08f * (float) Math.sin((time - winAt) * 10) : 1;
            mark(ctx, cx, cy, c * pulse, cells[i], 1, Anim(t));
        }
        if (winLine >= 0) {
            int[] l = LINES[winLine];
            float t = Math.min(1, (time - winAt) * 4);
            float x0 = X + (l[0] % 3) * c + c / 2, y0 = Y + (l[0] / 3) * c + c / 2, x1 = X + (l[2] % 3) * c + c / 2, y1 = Y + (l[2] / 3) * c + c / 2;
            int col = cells[l[0]] == 0 ? 0xFF7CFF6B : 0xFFFF4DD8;
            int n = 24;
            for (int k = 0; k <= n * t; k++) {
                float f = k / (float) n;
                Gfx.circle(ctx, x0 + (x1 - x0) * f, y0 + (y1 - y0) * f, 3.5f, Gfx.alpha(col, 0.9f));
            }
        }
        Gfx.center(ctx, status(), x + w / 2, Y + size + 8, myTurn() ? 0xFF7CFF6B : 0xFFB0B8B3, 1);
        // who is who
        mark(ctx, x + 22, y + 20, 22, 0, 1, 1);
        Gfx.center(ctx, me == 0 ? "You" : opponent, x + 22, y + 36, 0xFFD8E0DA, 0.7f);
        mark(ctx, x + w - 22, y + 20, 22, 1, 1, 1);
        Gfx.center(ctx, me == 1 ? "You" : opponent, x + w - 22, y + 36, 0xFFD8E0DA, 0.7f);
        fx.draw(ctx, x, y);
    }

    private static float Anim(float t) {
        return 1 - (1 - t) * (1 - t) * (1 - t);
    }

    /** X = two glowing bars, O = a ring; {@code t} grows them in. */
    private void mark(GuiGraphicsExtractor ctx, float cx, float cy, float c, int who, float a, float t) {
        float r = c * 0.3f * t;
        if (who == 0) {
            int col = Gfx.alpha(0xFF7CFF6B, a);
            int n = 14;
            for (int k = -n; k <= n; k++) {
                float f = k / (float) n * r;
                Gfx.round(ctx, cx + f - c * 0.05f, cy + f - c * 0.05f, c * 0.1f, c * 0.1f, c * 0.05f, col);
                Gfx.round(ctx, cx + f - c * 0.05f, cy - f - c * 0.05f, c * 0.1f, c * 0.1f, c * 0.05f, col);
            }
        } else {
            Gfx.ring(ctx, cx, cy, r, Math.max(1.5f, c * 0.09f), Gfx.alpha(0xFFFF4DD8, a));
        }
    }

    @Override
    public String help() {
        return "Click a square · three in a row wins";
    }
}
