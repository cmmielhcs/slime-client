package net.slimeclient.games;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Four in a Row: drop discs into a 7x6 grid; four in a line wins. The computer searches 2 / 5 / 8 moves ahead. */
public class FourGame extends VersusGame {
    private static final int COLS = 7, ROWS = 6;
    private static final int[] COLORS = {0xFF7CFF6B, 0xFFFF4DD8};
    private final int[][] grid = new int[COLS][ROWS]; // -1 empty; row 0 is the bottom
    private final float[][] dropY = new float[COLS][ROWS], dropV = new float[COLS][ROWS];
    private int moves;
    private int[][] winCells;
    private float winAt, hoverCol = 3;

    @Override
    public GameInfo info() {
        return GameInfo.byId("connect4");
    }

    @Override
    public void reset() {
        for (int[] c : grid) java.util.Arrays.fill(c, -1);
        moves = 0;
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

    private int height(int col) {
        for (int r = 0; r < ROWS; r++) if (grid[col][r] < 0) return r;
        return ROWS;
    }

    private void drop(int col, int who) {
        int r = height(col);
        if (r >= ROWS) return;
        grid[col][r] = who;
        dropY[col][r] = ROWS + 0.8f; // falls in from above the board
        dropV[col][r] = 0;
        moves++;
        GameSound.play(GameSound.S.SOFT, 1.3f);
        int[][] line = line(grid, col, r);
        if (line != null) {
            winCells = line;
            winAt = time;
            finish(who == me ? 1 : -1);
        } else if (moves == COLS * ROWS) finish(0);
    }

    private static int[][] line(int[][] g, int c, int r) {
        int who = g[c][r];
        int[][] dirs = {{1, 0}, {0, 1}, {1, 1}, {1, -1}};
        for (int[] d : dirs) {
            java.util.List<int[]> cells = new java.util.ArrayList<>();
            cells.add(new int[]{c, r});
            for (int s = -1; s <= 1; s += 2) {
                int x = c + d[0] * s, y = r + d[1] * s;
                while (x >= 0 && y >= 0 && x < COLS && y < ROWS && g[x][y] == who) {
                    cells.add(new int[]{x, y});
                    x += d[0] * s;
                    y += d[1] * s;
                }
            }
            if (cells.size() >= 4) return cells.toArray(new int[0][]);
        }
        return null;
    }

    @Override
    public void remote(String move) {
        if (!move.startsWith("d")) return;
        int c = Integer.parseInt(move.substring(1));
        if (c >= 0 && c < COLS && turn() == them()) drop(c, them());
    }

    @Override
    public void update(float dt) {
        time += dt;
        fx.update(dt);
        // falling discs, with a little bounce
        for (int c = 0; c < COLS; c++) for (int r = 0; r < ROWS; r++) {
            if (grid[c][r] < 0 || dropY[c][r] <= r) continue;
            dropV[c][r] += 40 * dt;
            dropY[c][r] -= dropV[c][r] * dt;
            if (dropY[c][r] <= r) {
                if (dropV[c][r] > 6) {
                    dropY[c][r] = r + 0.001f;
                    dropV[c][r] = -dropV[c][r] * 0.25f;
                    GameSound.play(GameSound.S.PLACE, 1.3f + fx.rnd.nextFloat() * 0.1f, 0.7f);
                    fx.burst((c + 0.5f) * cell, (ROWS - r - 0.1f) * cell, 5, COLORS[grid[c][r]], 50, 2, 0.3f, 0);
                } else dropY[c][r] = r;
            }
        }
        pollThinking(dt, 0.5f);
        if (over || online() || turn() == me || thinking()) return;
        int[][] copy = new int[COLS][];
        for (int c = 0; c < COLS; c++) copy[c] = grid[c].clone();
        int cpu = them();
        int depth = level.equals("easy") ? 2 : level.equals("normal") ? 5 : 8;
        boolean sloppy = level.equals("easy");
        think(() -> search(copy, cpu, depth, sloppy), c -> {
            if (c != null && height(c) < ROWS) drop(c, cpu);
        });
    }

    // ------------------------------------------------------------------ the computer
    private static final int[] ORDER = {3, 2, 4, 1, 5, 0, 6};

    private static int search(int[][] g, int who, int depth, boolean sloppy) {
        java.util.Random rnd = new java.util.Random();
        if (sloppy && rnd.nextFloat() < 0.35f) {
            java.util.List<Integer> ok = new java.util.ArrayList<>();
            for (int c = 0; c < COLS; c++) if (g[c][ROWS - 1] < 0) ok.add(c);
            return ok.get(rnd.nextInt(ok.size()));
        }
        int best = -1, bestScore = Integer.MIN_VALUE;
        for (int c : ORDER) {
            int r = top(g, c);
            if (r < 0) continue;
            g[c][r] = who;
            int s = line(g, c, r) != null ? 100000 : -negamax(g, 1 - who, depth - 1, -1_000_000, 1_000_000);
            g[c][r] = -1;
            if (s > bestScore || (s == bestScore && rnd.nextBoolean())) {
                bestScore = s;
                best = c;
            }
        }
        return best;
    }

    private static int top(int[][] g, int c) {
        for (int r = 0; r < ROWS; r++) if (g[c][r] < 0) return r;
        return -1;
    }

    private static int negamax(int[][] g, int who, int depth, int alpha, int beta) {
        boolean any = false;
        for (int c : ORDER) {
            int r = top(g, c);
            if (r < 0) continue;
            any = true;
            g[c][r] = who;
            boolean win = line(g, c, r) != null;
            g[c][r] = -1;
            if (win) return 100000 + depth;
        }
        if (!any) return 0;
        if (depth <= 0) return evaluate(g, who);
        int best = -1_000_000;
        for (int c : ORDER) {
            int r = top(g, c);
            if (r < 0) continue;
            g[c][r] = who;
            int s = -negamax(g, 1 - who, depth - 1, -beta, -alpha);
            g[c][r] = -1;
            if (s > best) best = s;
            if (best > alpha) alpha = best;
            if (alpha >= beta) break;
        }
        return best;
    }

    /** Every window of four: open threes and twos count, the centre column is worth a bit. */
    private static int evaluate(int[][] g, int who) {
        int score = 0;
        for (int r = 0; r < ROWS; r++) {
            if (g[3][r] == who) score += 3;
            else if (g[3][r] == 1 - who) score -= 3;
        }
        int[][] dirs = {{1, 0}, {0, 1}, {1, 1}, {1, -1}};
        for (int c = 0; c < COLS; c++) for (int r = 0; r < ROWS; r++) for (int[] d : dirs) {
            int ec = c + d[0] * 3, er = r + d[1] * 3;
            if (ec < 0 || ec >= COLS || er < 0 || er >= ROWS) continue;
            int mine = 0, theirs = 0;
            for (int k = 0; k < 4; k++) {
                int v = g[c + d[0] * k][r + d[1] * k];
                if (v == who) mine++;
                else if (v == 1 - who) theirs++;
            }
            if (theirs == 0) score += mine == 3 ? 12 : mine == 2 ? 3 : 0;
            if (mine == 0) score -= theirs == 3 ? 14 : theirs == 2 ? 3 : 0;
        }
        return score;
    }

    // ------------------------------------------------------------------ input and drawing
    private float cell = 20, bx, by;

    @Override
    public boolean mouseDown(float mx, float my, int button) {
        if (button != 0 || !myTurn() || thinking()) return false;
        int c = (int) Math.floor((mx - bx) / cell);
        if (c < 0 || c >= COLS || height(c) >= ROWS) return c >= 0 && c < COLS;
        drop(c, me);
        send("d" + c);
        return true;
    }

    @Override
    public boolean keyDown(int key) {
        if (!myTurn()) return false;
        if (key == LEFT || key == A) hoverCol = Math.max(0, Math.round(hoverCol) - 1);
        else if (key == RIGHT || key == D) hoverCol = Math.min(COLS - 1, Math.round(hoverCol) + 1);
        else if ((key == SPACE || key == ENTER || key == DOWN) && height(Math.round(hoverCol)) < ROWS) {
            int c = Math.round(hoverCol);
            drop(c, me);
            send("d" + c);
        } else return false;
        GameSound.play(GameSound.S.TURN);
        return true;
    }

    private float lastMx = -1;

    @Override
    public void draw(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float mx, float my) {
        cell = (float) Math.floor(Math.min((w - 20) / COLS, (h - 38) / (ROWS + 1)));
        float bw = cell * COLS, bh = cell * ROWS;
        bx = (w - bw) / 2;
        by = cell + 4;
        float X = x + bx + fx.shakeX(), Y = y + by + fx.shakeY();
        if (Math.abs(mx - lastMx) > 0.5f && mx >= bx && mx < bx + bw) hoverCol = Math.max(0, Math.min(COLS - 1, (int) ((mx - bx) / cell)));
        lastMx = mx;
        // the disc you are about to drop
        if (myTurn() && !thinking()) {
            float hx = X + (hoverCol + 0.5f) * cell;
            Gfx.circle(ctx, hx, Y - cell / 2 - 2, cell * 0.38f, Gfx.alpha(COLORS[me], 0.85f));
            Gfx.rect(ctx, X + Math.round(hoverCol) * cell, Y, cell, bh, 0x10FFFFFF);
        }
        // discs behind the board
        for (int c = 0; c < COLS; c++) for (int r = 0; r < ROWS; r++) {
            if (grid[c][r] < 0) continue;
            float dy = Math.min(dropY[c][r], ROWS + 0.8f);
            float cx = X + (c + 0.5f) * cell, cy = Y + (ROWS - dy - 0.5f) * cell;
            boolean win = false;
            if (winCells != null) for (int[] wc : winCells) win |= wc[0] == c && wc[1] == r;
            float pulse = win ? 1 + 0.1f * (float) Math.sin((time - winAt) * 9) : 1;
            int col = COLORS[grid[c][r]];
            if (win) Gfx.glow(ctx, cx - cell * 0.4f, cy - cell * 0.4f, cell * 0.8f, cell * 0.8f, cell * 0.4f, Gfx.alpha(col, 0.8f), 8);
            Gfx.circle(ctx, cx, cy, cell * 0.4f * pulse, Gfx.shade(col, 0.7f));
            Gfx.circle(ctx, cx, cy - cell * 0.03f, cell * 0.36f * pulse, col);
            Gfx.ring(ctx, cx, cy - cell * 0.03f, cell * 0.24f * pulse, 1, Gfx.shade(col, 0.8f));
            Gfx.circle(ctx, cx - cell * 0.13f, cy - cell * 0.16f, cell * 0.07f, 0xAAFFFFFF);
        }
        // the board: a frame with round holes, drawn as rings over the discs
        Gfx.outline(ctx, X - 4, Y - 4, bw + 8, bh + 8, 8, 4, 0xFF2C3DA8);
        for (int c = 0; c < COLS; c++) for (int r = 0; r < ROWS; r++) {
            float cx = X + (c + 0.5f) * cell, cy = Y + (r + 0.5f) * cell;
            Gfx.ring(ctx, cx, cy, cell * 0.5f + 1, cell * 0.12f + 1, 0xFF2C3DA8);
            Gfx.ring(ctx, cx, cy, cell * 0.42f, 1, 0xFF4458D8);
        }
        Gfx.round(ctx, X - 6, Y + bh + 2, bw + 12, 6, 3, 0xFF1F2C80);
        Gfx.center(ctx, status(), x + w / 2, Y + bh + 13, myTurn() ? COLORS[me] : 0xFFB0B8B3, 1);
        fx.draw(ctx, X, Y);
    }

    @Override
    public String help() {
        return "Click a column (or ← → and Space) · four in a row wins";
    }
}
