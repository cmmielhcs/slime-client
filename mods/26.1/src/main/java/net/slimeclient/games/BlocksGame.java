package net.slimeclient.games;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Slime Blocks: falling jelly blocks, 7-bag, hold, ghost piece, wall kicks, lock delay and line-clear fireworks. */
public class BlocksGame extends Game {
    private static final int COLS = 10, ROWS = 20;
    private static final int[] COLORS = {0xFF5EF2C8, 0xFFFFD84D, 0xFFC77DFF, 0xFF7CFF6B, 0xFFFF5D7A, 0xFF4D8BFF, 0xFFFF9F43};
    // shapes in their spawn rotation, inside a size x size box (I, O, T, S, Z, J, L)
    private static final int[][][] SHAPES = {
            {{0, 1}, {1, 1}, {2, 1}, {3, 1}},
            {{0, 0}, {1, 0}, {0, 1}, {1, 1}},
            {{1, 0}, {0, 1}, {1, 1}, {2, 1}},
            {{1, 0}, {2, 0}, {0, 1}, {1, 1}},
            {{0, 0}, {1, 0}, {1, 1}, {2, 1}},
            {{0, 0}, {0, 1}, {1, 1}, {2, 1}},
            {{2, 0}, {0, 1}, {1, 1}, {2, 1}},
    };
    private static final int[] SIZE = {4, 2, 3, 3, 3, 3, 3};

    private final int[][] board = new int[ROWS][COLS]; // 0 = empty, else colour index + 1
    private final List<Integer> bag = new ArrayList<>(), queue = new ArrayList<>();
    private int piece, rot, px, py, hold = -1, level, lines, combo = -1, lockMoves;
    private boolean held;
    private float fall, lockTimer, clearAnim, dasTimer, softTimer;
    private int dasDir;
    private boolean leftDown, rightDown, downDown;
    private final List<Integer> clearing = new ArrayList<>();
    private float landBounce;

    @Override
    public GameInfo info() {
        return GameInfo.byId("tetris");
    }

    @Override
    public void reset() {
        for (int[] row : board) java.util.Arrays.fill(row, 0);
        bag.clear();
        queue.clear();
        score = lines = 0;
        level = 1;
        hold = -1;
        combo = -1;
        over = false;
        clearing.clear();
        fx.clear();
        spawn();
    }

    private void fill() {
        while (queue.size() < 5) {
            if (bag.isEmpty()) {
                for (int i = 0; i < 7; i++) bag.add(i);
                Collections.shuffle(bag, fx.rnd);
            }
            queue.add(bag.remove(0));
        }
    }

    private void spawn() {
        fill();
        int p = queue.remove(0);
        fill();
        spawn(p);
        held = false;
    }

    private void spawn(int p) {
        piece = p;
        rot = 0;
        px = (COLS - SIZE[p]) / 2;
        py = p == 0 ? -1 : 0;
        fall = 0;
        lockTimer = 0;
        lockMoves = 0;
        if (collides(px, py, rot)) {
            GameSound.play(GameSound.S.OVER);
            fx.shake(8);
            title = "Game Over";
            subtitle = lines + " lines · level " + level;
            gameOver();
        }
    }

    private int[][] cells(int p, int r) {
        int[][] out = new int[4][2];
        int n = SIZE[p];
        for (int i = 0; i < 4; i++) {
            int x = SHAPES[p][i][0], y = SHAPES[p][i][1];
            for (int k = 0; k < (r & 3); k++) {
                int t = x;
                x = n - 1 - y;
                y = t;
            }
            out[i][0] = x;
            out[i][1] = y;
        }
        return out;
    }

    private boolean collides(int x, int y, int r) {
        for (int[] c : cells(piece, r)) {
            int cx = x + c[0], cy = y + c[1];
            if (cx < 0 || cx >= COLS || cy >= ROWS) return true;
            if (cy >= 0 && board[cy][cx] != 0) return true;
        }
        return false;
    }

    private boolean move(int dx, int dy) {
        if (collides(px + dx, py + dy, rot)) return false;
        px += dx;
        py += dy;
        if (onGround() && lockMoves < 15) {
            lockTimer = 0;
            lockMoves++;
        }
        return true;
    }

    private boolean onGround() {
        return collides(px, py + 1, rot);
    }

    private void rotate(int dir) {
        int nr = (rot + dir + 4) & 3;
        int[][] kicks = piece == 0 ? new int[][]{{0, 0}, {-1, 0}, {1, 0}, {-2, 0}, {2, 0}, {0, -1}, {0, -2}}
                : new int[][]{{0, 0}, {-1, 0}, {1, 0}, {0, -1}, {-1, -1}, {1, -1}, {0, 1}};
        if (piece == 1) return;
        for (int[] k : kicks) {
            if (!collides(px + k[0], py + k[1], nr)) {
                px += k[0];
                py += k[1];
                rot = nr;
                if (onGround() && lockMoves < 15) {
                    lockTimer = 0;
                    lockMoves++;
                }
                GameSound.play(GameSound.S.ROTATE, 0.95f + fx.rnd.nextFloat() * 0.1f);
                return;
            }
        }
    }

    private int ghostY() {
        int y = py;
        while (!collides(px, y + 1, rot)) y++;
        return y;
    }

    private void hardDrop() {
        int g = ghostY();
        score += (g - py) * 2;
        float cs = cell;
        for (int[] c : cells(piece, rot)) {
            for (int k = 0; k < 3; k++) fx.burst(bx + (px + c[0] + 0.5f) * cs, by + (g + c[1] + 1) * cs, 1, COLORS[piece], 60, 2, 0.4f, 120);
        }
        py = g;
        lock();
        fx.shake(3);
        GameSound.play(GameSound.S.DROP);
    }

    private void lock() {
        for (int[] c : cells(piece, rot)) {
            int cx = px + c[0], cy = py + c[1];
            if (cy < 0) {
                GameSound.play(GameSound.S.OVER);
                title = "Game Over";
                subtitle = lines + " lines · level " + level;
                gameOver();
                return;
            }
            board[cy][cx] = piece + 1;
        }
        landBounce = 1;
        clearing.clear();
        for (int y = 0; y < ROWS; y++) {
            boolean full = true;
            for (int x = 0; x < COLS; x++) full &= board[y][x] != 0;
            if (full) clearing.add(y);
        }
        if (clearing.isEmpty()) {
            combo = -1;
            GameSound.play(GameSound.S.PLACE, 1.1f);
            spawn();
            return;
        }
        combo++;
        int n = clearing.size();
        int gained = new int[]{0, 100, 300, 500, 800}[n] * level + Math.max(0, combo) * 50 * level;
        score += gained;
        clearAnim = 0.28f;
        for (int y : clearing) {
            for (int x = 0; x < COLS; x++) fx.burst(bx + (x + 0.5f) * cell, by + (y + 0.5f) * cell, 3, COLORS[board[y][x] - 1], 120, 2.5f, 0.7f, 60);
        }
        float cy = by + clearing.get(0) * cell;
        String label = n == 4 ? "SLIMETASTIC!" : n == 3 ? "TRIPLE" : n == 2 ? "DOUBLE" : "+" + gained;
        fx.text(bx + COLS * cell / 2, cy, label, n == 4 ? 0xFFFFD84D : 0xFFFFFFFF, n == 4 ? 1.4f : 1.0f);
        if (combo > 0) fx.text(bx + COLS * cell / 2, cy + 12, combo + " COMBO", 0xFF7CFF6B, 0.8f);
        if (n == 4) {
            GameSound.play(GameSound.S.CLEAR_BIG);
            fx.shake(10);
            fx.flash(0xFFFFFFFF, 0.35f);
        } else GameSound.play(GameSound.S.CLEAR, 1f + Math.max(0, combo) * 0.06f);
    }

    private void finishClear() {
        for (int y : clearing) {
            for (int r = y; r > 0; r--) board[r] = board[r - 1].clone();
            board[0] = new int[COLS];
        }
        int before = lines / 10;
        lines += clearing.size();
        clearing.clear();
        if (lines / 10 > before) {
            level++;
            GameSound.play(GameSound.S.LEVEL);
            fx.text(bx + COLS * cell / 2, by + ROWS * cell / 2, "LEVEL " + level, 0xFF5EF2C8, 1.3f);
        }
        spawn();
    }

    private void doHold() {
        if (held) return;
        int cur = piece;
        if (hold < 0) {
            hold = cur;
            spawn();
        } else {
            int h = hold;
            hold = cur;
            spawn(h);
        }
        held = true;
        GameSound.play(GameSound.S.HOLD);
    }

    private float gravity() {
        return (float) Math.max(0.035, 0.8 * Math.pow(0.82, level - 1));
    }

    @Override
    public void update(float dt) {
        time += dt;
        fx.update(dt);
        landBounce = Math.max(0, landBounce - dt * 6);
        if (over) return;
        if (clearAnim > 0) {
            clearAnim -= dt;
            if (clearAnim <= 0) finishClear();
            return;
        }
        // auto-shift while an arrow is held
        int dir = leftDown == rightDown ? 0 : leftDown ? -1 : 1;
        if (dir != 0) {
            if (dir != dasDir) {
                dasDir = dir;
                dasTimer = -0.15f;
            }
            dasTimer += dt;
            while (dasTimer > 0.045f) {
                dasTimer -= 0.045f;
                if (move(dir, 0)) GameSound.play(GameSound.S.MOVE, 1f, 0.6f);
            }
        } else dasDir = 0;
        if (downDown) {
            softTimer += dt;
            while (softTimer > 0.035f) {
                softTimer -= 0.035f;
                if (move(0, 1)) {
                    score++;
                    fall = 0;
                }
            }
        }
        if (onGround()) {
            lockTimer += dt;
            if (lockTimer > 0.5f) {
                lock();
                GameSound.play(GameSound.S.SOFT);
            }
        } else {
            fall += dt;
            while (fall > gravity()) {
                fall -= gravity();
                move(0, 1);
            }
        }
    }

    @Override
    public boolean keyDown(int key) {
        if (over) return false;
        switch (key) {
            case LEFT, A -> {
                leftDown = true;
                if (clearAnim <= 0 && move(-1, 0)) GameSound.play(GameSound.S.MOVE);
                dasDir = -1;
                dasTimer = -0.15f;
            }
            case RIGHT, D -> {
                rightDown = true;
                if (clearAnim <= 0 && move(1, 0)) GameSound.play(GameSound.S.MOVE);
                dasDir = 1;
                dasTimer = -0.15f;
            }
            case DOWN, S -> {
                downDown = true;
                softTimer = 0.035f;
            }
            case UP, X, W -> {
                if (clearAnim <= 0) rotate(1);
            }
            case Z -> {
                if (clearAnim <= 0) rotate(-1);
            }
            case SPACE -> {
                if (clearAnim <= 0) hardDrop();
            }
            case C, SHIFT, RSHIFT -> {
                if (clearAnim <= 0) doHold();
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    @Override
    public void keyUp(int key) {
        switch (key) {
            case LEFT, A -> leftDown = false;
            case RIGHT, D -> rightDown = false;
            case DOWN, S -> downDown = false;
            default -> {}
        }
    }

    private float bx, by, cell = 10;

    private void mini(GuiGraphicsExtractor ctx, int p, float cx, float cy, float s, float a) {
        int[][] cs = cells(p, 0);
        float minX = 9, maxX = -9, minY = 9, maxY = -9;
        for (int[] c : cs) {
            minX = Math.min(minX, c[0]);
            maxX = Math.max(maxX, c[0]);
            minY = Math.min(minY, c[1]);
            maxY = Math.max(maxY, c[1]);
        }
        float ox = cx - (maxX - minX + 1) * s / 2 - minX * s, oy = cy - (maxY - minY + 1) * s / 2 - minY * s;
        for (int[] c : cs) Gfx.block(ctx, ox + c[0] * s, oy + c[1] * s, s, COLORS[p], a);
    }

    @Override
    public void draw(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float mx, float my) {
        cell = (float) Math.floor(Math.min((h - 6) / ROWS, (w - 170) / COLS));
        float bw = cell * COLS, bh = cell * ROWS;
        float sx = fx.shakeX(), sy = fx.shakeY() + landBounce * 1.5f;
        bx = (w - bw) / 2;
        by = (h - bh) / 2;
        float X = x + bx + sx, Y = y + by + sy;
        // well
        Gfx.glow(ctx, X - 3, Y - 3, bw + 6, bh + 6, 6, 0x407CFF6B, 10);
        Gfx.round(ctx, X - 3, Y - 3, bw + 6, bh + 6, 6, 0xFF0A100C);
        for (int i = 0; i <= COLS; i++) Gfx.rect(ctx, X + i * cell, Y, 0.5f, bh, 0x14FFFFFF);
        for (int i = 0; i <= ROWS; i++) Gfx.rect(ctx, X, Y + i * cell, bw, 0.5f, 0x14FFFFFF);
        // settled blocks
        float flash = clearAnim > 0 ? (float) Math.abs(Math.sin(clearAnim * 30)) : 0;
        for (int r = 0; r < ROWS; r++) {
            boolean cl = clearing.contains(r);
            for (int c = 0; c < COLS; c++) {
                int v = board[r][c];
                if (v == 0) continue;
                int col = cl ? Gfx.mix(COLORS[v - 1], 0xFFFFFFFF, 0.5f + flash * 0.5f) : COLORS[v - 1];
                float shrink = cl ? (1 - clearAnim / 0.28f) * cell * 0.5f : 0;
                Gfx.block(ctx, X + c * cell + shrink / 2, Y + r * cell + shrink / 2, cell - shrink, col, 1);
            }
        }
        if (!over && clearAnim <= 0) {
            // ghost and piece
            int g = ghostY();
            for (int[] c : cells(piece, rot)) {
                int cy = g + c[1];
                if (cy < 0) continue;
                Gfx.outline(ctx, X + (px + c[0]) * cell + 0.5f, Y + cy * cell + 0.5f, cell - 1, cell - 1, cell * 0.18f, 1, Gfx.alpha(COLORS[piece], 0.55f));
            }
            float lockGlow = onGround() ? lockTimer / 0.5f : 0;
            for (int[] c : cells(piece, rot)) {
                int cy = py + c[1];
                if (cy < 0) continue;
                Gfx.block(ctx, X + (px + c[0]) * cell, Y + cy * cell, cell, Gfx.mix(COLORS[piece], 0xFFFFFFFF, lockGlow * 0.35f), 1);
            }
        }
        fx.drawFlash(ctx, X, Y, bw, bh);

        // side panels
        float lx = X - 70, rx = X + bw + 12, pw = 58;
        panel(ctx, lx, Y, pw, 52, "HOLD");
        if (hold >= 0) mini(ctx, hold, lx + pw / 2, Y + 30, Math.min(10, cell * 0.8f), held ? 0.35f : 1);
        panel(ctx, rx, Y, pw, 118, "NEXT");
        for (int i = 0; i < 3 && i < queue.size(); i++) mini(ctx, queue.get(i), rx + pw / 2, Y + 32 + i * 30, i == 0 ? Math.min(10, cell * 0.8f) : Math.min(8, cell * 0.65f), i == 0 ? 1 : 0.7f);
        panel(ctx, lx, Y + 60, pw, 92, "LEVEL");
        Gfx.center(ctx, String.valueOf(level), lx + pw / 2, Y + 76, 0xFFFFFFFF, 1.4f);
        Gfx.text(ctx, "LINES", lx + 6, Y + 96, 0xFF8C9A90, 0.6f);
        Gfx.center(ctx, String.valueOf(lines), lx + pw / 2, Y + 106, 0xFFFFFFFF, 1.1f);
        if (combo > 0) Gfx.center(ctx, combo + "x combo", lx + pw / 2, Y + 128, 0xFF7CFF6B, 0.7f);
        fx.draw(ctx, x + sx, y + sy);
    }

    private void panel(GuiGraphicsExtractor ctx, float x, float y, float w, float h, String label) {
        Gfx.round(ctx, x, y, w, h, 6, 0xFF101713);
        Gfx.outline(ctx, x, y, w, h, 6, 1, 0x22FFFFFF);
        Gfx.text(ctx, label, x + 6, y + 5, 0xFF8C9A90, 0.6f);
    }

    @Override
    public String help() {
        return "← → move · ↑ rotate · ↓ soft drop · Space drop · C hold";
    }
}
