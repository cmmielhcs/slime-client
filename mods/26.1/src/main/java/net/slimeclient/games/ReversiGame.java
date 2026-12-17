package net.slimeclient.games;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Reversi (2.19): place a disc so it traps a line of the other colour between yours – they all flip. No move? Your
 * turn is skipped (both games see it the same way, so nothing is sent). Most discs at the end wins. The computer
 * looks 1 / 3 / 5 moves ahead and likes corners.
 */
public class ReversiGame extends VersusGame {
    private static final int N = 8;
    private static final int[] COLORS = {0xFF7CFF6B, 0xFFFF4DD8};
    private static final int[][] DIRS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
    private static final int[] WEIGHT = {
            100, -20, 10, 5, 5, 10, -20, 100, -20, -50, -2, -2, -2, -2, -50, -20, 10, -2, 1, 1, 1, 1, -2, 10, 5, -2, 1, 0, 0, 1, -2, 5,
            5, -2, 1, 0, 0, 1, -2, 5, 10, -2, 1, 1, 1, 1, -2, 10, -20, -50, -2, -2, -2, -2, -50, -20, 100, -20, 10, 5, 5, 10, -20, 100};
    private final int[] cells = new int[N * N];
    private final float[] flipAt = new float[N * N];
    private int cur, last = -1;
    private String skipped = "";
    private float skippedAt = -9;

    @Override
    public GameInfo info() {
        return GameInfo.byId("reversi");
    }

    @Override
    public void reset() {
        java.util.Arrays.fill(cells, -1);
        java.util.Arrays.fill(flipAt, -9);
        cells[27] = 1; cells[28] = 0; cells[35] = 0; cells[36] = 1;
        cur = 0;
        last = -1;
        skipped = "";
        over = false;
        opponentLeft = false;
        subtitle = "";
        fx.clear();
        if (mode == Mode.CPU) me = cpuStarts ? 1 : 0;
    }

    @Override
    public int turn() {
        return cur;
    }

    private static java.util.List<Integer> flips(int[] b, int i, int who) {
        java.util.List<Integer> out = new java.util.ArrayList<>();
        if (b[i] >= 0) return out;
        int x0 = i % N, y0 = i / N;
        for (int[] d : DIRS) {
            java.util.List<Integer> line = new java.util.ArrayList<>();
            int x = x0 + d[0], y = y0 + d[1];
            while (x >= 0 && y >= 0 && x < N && y < N && b[y * N + x] == 1 - who) {
                line.add(y * N + x);
                x += d[0];
                y += d[1];
            }
            if (!line.isEmpty() && x >= 0 && y >= 0 && x < N && y < N && b[y * N + x] == who) out.addAll(line);
        }
        return out;
    }

    private static boolean canMove(int[] b, int who) {
        for (int i = 0; i < N * N; i++) if (!flips(b, i, who).isEmpty()) return true;
        return false;
    }

    private int count(int who) {
        int n = 0;
        for (int c : cells) if (c == who) n++;
        return n;
    }

    private void play(int i, int who) {
        java.util.List<Integer> f = flips(cells, i, who);
        if (f.isEmpty()) return;
        cells[i] = who;
        flipAt[i] = time;
        last = i;
        for (int k = 0; k < f.size(); k++) {
            cells[f.get(k)] = who;
            flipAt[f.get(k)] = time + k * 0.05f;
        }
        GameSound.play(who == 0 ? GameSound.S.PLACE : GameSound.S.PLACE2, 1.1f);
        if (f.size() >= 4) {
            GameSound.play(GameSound.S.CAPTURE, 1.2f);
            fx.shake(2 + f.size() * 0.4f);
        }
        // whose turn next: the other one, unless they cannot move
        int next = 1 - who;
        if (canMove(cells, next)) cur = next;
        else if (canMove(cells, who)) {
            cur = who;
            skipped = (next == me ? "You have" : (online() ? opponent : "Computer") + " has") + " no move – skipped";
            skippedAt = time;
            GameSound.play(GameSound.S.TICK);
        } else end();
    }

    private void end() {
        int a = count(me), b = count(them());
        subtitle = a + " : " + b;
        finish(Integer.compare(a, b));
    }

    @Override
    public void remote(String move) {
        if (!move.startsWith("m")) return;
        int i = Integer.parseInt(move.substring(1));
        if (i >= 0 && i < N * N && turn() == them()) play(i, them());
    }

    @Override
    public void update(float dt) {
        time += dt;
        fx.update(dt);
        pollThinking(dt, 0.55f);
        if (over || online() || turn() == me || thinking()) return;
        int[] b = cells.clone();
        int cpu = them();
        int depth = level.equals("easy") ? 1 : level.equals("normal") ? 3 : 5;
        boolean sloppy = level.equals("easy");
        think(() -> best(b, cpu, depth, sloppy), i -> {
            if (i != null && (Integer) i >= 0) play((Integer) i, cpu);
        });
    }

    // ------------------------------------------------------------------ the computer
    private static int best(int[] b, int who, int depth, boolean sloppy) {
        java.util.Random r = new java.util.Random();
        java.util.List<Integer> moves = new java.util.ArrayList<>();
        for (int i = 0; i < N * N; i++) if (!flips(b, i, who).isEmpty()) moves.add(i);
        if (moves.isEmpty()) return -1;
        if (sloppy && r.nextFloat() < 0.45f) return moves.get(r.nextInt(moves.size()));
        int bestI = moves.get(0), bestS = Integer.MIN_VALUE;
        for (int i : moves) {
            int[] c = apply(b, i, who);
            int s = -negamax(c, 1 - who, depth - 1, -1_000_000, 1_000_000);
            if (s > bestS || (s == bestS && r.nextBoolean())) {
                bestS = s;
                bestI = i;
            }
        }
        return bestI;
    }

    private static int[] apply(int[] b, int i, int who) {
        int[] c = b.clone();
        for (int f : flips(b, i, who)) c[f] = who;
        c[i] = who;
        return c;
    }

    private static int negamax(int[] b, int who, int depth, int alpha, int beta) {
        boolean mine = canMove(b, who);
        if (depth <= 0 || (!mine && !canMove(b, 1 - who))) return eval(b, who);
        if (!mine) return -negamax(b, 1 - who, depth - 1, -beta, -alpha);
        int best = -1_000_000;
        for (int i = 0; i < N * N; i++) {
            if (flips(b, i, who).isEmpty()) continue;
            int s = -negamax(apply(b, i, who), 1 - who, depth - 1, -beta, -alpha);
            if (s > best) best = s;
            if (best > alpha) alpha = best;
            if (alpha >= beta) break;
        }
        return best;
    }

    private static int eval(int[] b, int who) {
        int s = 0, empty = 0;
        for (int i = 0; i < N * N; i++) {
            if (b[i] == who) s += WEIGHT[i];
            else if (b[i] == 1 - who) s -= WEIGHT[i];
            else empty++;
        }
        if (empty == 0) {
            int d = 0;
            for (int c : b) d += c == who ? 1 : c == 1 - who ? -1 : 0;
            return d * 1000;
        }
        int mob = 0;
        for (int i = 0; i < N * N; i++) {
            if (b[i] >= 0) continue;
            if (!flips(b, i, who).isEmpty()) mob += 3;
            if (!flips(b, i, 1 - who).isEmpty()) mob -= 3;
        }
        return s + mob;
    }

    // ------------------------------------------------------------------ input and drawing
    private float bx, by, cell = 20;

    @Override
    public boolean mouseDown(float mx, float my, int button) {
        if (button != 0 || !myTurn() || thinking()) return false;
        int cx = (int) Math.floor((mx - bx) / cell), cy = (int) Math.floor((my - by) / cell);
        if (cx < 0 || cy < 0 || cx >= N || cy >= N) return false;
        int i = cy * N + cx;
        if (flips(cells, i, me).isEmpty()) {
            GameSound.play(GameSound.S.WALL, 0.8f, 0.5f);
            return true;
        }
        play(i, me);
        send("m" + i);
        return true;
    }

    @Override
    public void draw(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float mx, float my) {
        cell = (float) Math.floor(Math.min((w - 90) / N, (h - 26) / N));
        float size = cell * N;
        bx = (w - size) / 2;
        by = 2;
        float X = x + bx + fx.shakeX(), Y = y + by + fx.shakeY();
        Gfx.glow(ctx, X, Y, size, size, 8, 0x3034C46B, 10);
        Gfx.round(ctx, X - 3, Y - 3, size + 6, size + 6, 8, 0xFF0F2A1A);
        for (int i = 0; i < N * N; i++) {
            float cx = X + (i % N) * cell, cy = Y + (i / N) * cell;
            Gfx.round(ctx, cx + 0.5f, cy + 0.5f, cell - 1, cell - 1, 2, ((i % N + i / N) & 1) == 0 ? 0xFF1C4A2C : 0xFF1A4429);
        }
        int hx = (int) Math.floor((mx - bx) / cell), hy = (int) Math.floor((my - by) / cell);
        boolean showMoves = myTurn() && !thinking();
        for (int i = 0; i < N * N; i++) {
            float cx = X + (i % N + 0.5f) * cell, cy = Y + (i / N + 0.5f) * cell;
            if (cells[i] < 0) {
                if (showMoves && !flips(cells, i, me).isEmpty()) {
                    boolean hover = hx == i % N && hy == i / N;
                    Gfx.circle(ctx, cx, cy, cell * (hover ? 0.36f : 0.1f), Gfx.alpha(COLORS[me], hover ? 0.45f : 0.55f));
                }
                continue;
            }
            // a flip: the disc squashes to a line and opens in the new colour
            float t = Math.min(1, Math.max(0, (time - flipAt[i]) * 5));
            float sx = Math.abs(1 - 2 * t);
            int col = t < 0.5f ? COLORS[1 - cells[i]] : COLORS[cells[i]];
            if (t >= 1) sx = 1;
            float r = cell * 0.4f;
            Gfx.round(ctx, cx - r * sx, cy - r + 1.5f, 2 * r * sx, 2 * r, r * sx, Gfx.shade(col, 0.55f));
            Gfx.round(ctx, cx - r * sx, cy - r, 2 * r * sx, 2 * r, r * sx, col);
            if (sx > 0.5f) Gfx.circle(ctx, cx - r * 0.35f, cy - r * 0.4f, r * 0.18f, 0x99FFFFFF);
            if (i == last) Gfx.ring(ctx, cx, cy, r + 2, 1, 0xCCFFFFFF);
        }
        // the score on both sides
        for (int p = 0; p < 2; p++) {
            float sx = p == 0 ? x + bx / 2 : x + w - bx / 2;
            boolean you = p == me;
            Gfx.circle(ctx, sx, y + 22, 9, COLORS[p]);
            Gfx.center(ctx, String.valueOf(count(p)), sx, y + 36, 0xFFFFFFFF, 1.2f);
            Gfx.center(ctx, you ? "You" : opponent, sx, y + 52, cur == p && !over ? COLORS[p] : 0xFF8C9A90, 0.65f);
        }
        String st = time - skippedAt < 2.2f ? skipped : status();
        Gfx.center(ctx, st, x + w / 2, Y + size + 7, myTurn() ? COLORS[me] : 0xFFB0B8B3, 1);
        fx.draw(ctx, X, Y);
    }

    @Override
    public String help() {
        return "Click a dot · trap their discs between yours to flip them · most discs wins";
    }
}
