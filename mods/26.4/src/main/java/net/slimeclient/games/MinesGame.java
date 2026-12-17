package net.slimeclient.games;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Minefield: reveal the field without touching a mine. The first click is always safe; numbers say how many mines touch
 * a cell; right click flags; clicking a number whose mines are all flagged opens its neighbours. The leaderboard counts
 * your fastest Medium field.
 */
public class MinesGame extends Game {
    private static final String[] NAMES = {"Easy", "Medium", "Hard"};
    private static final int[][] SIZES = {{9, 9, 10}, {16, 16, 40}, {26, 14, 70}};
    private static final int[] NUM = {0, 0xFF4DB8FF, 0xFF7CFF6B, 0xFFFF5D7A, 0xFFC77DFF, 0xFFFF9F43, 0xFF4DFFE0, 0xFFFFFFFF, 0xFFB0B8B3};
    private static int difficulty = 1;
    private int gw, gh, mines, flags, opened;
    private boolean[][] mine, open, flag;
    private float[][] openAt; // when each cell opened (for the cascade)
    private int[][] count;
    private boolean placed, lost, won;
    private float clock, boomTimer;
    private int boomIndex;
    private int[][] boomOrder;
    private float cell = 12, ox, oy;
    private int hoverX = -1, hoverY = -1;

    @Override
    public GameInfo info() {
        return GameInfo.byId("minesweeper");
    }

    @Override
    public void reset() {
        gw = SIZES[difficulty][0];
        gh = SIZES[difficulty][1];
        mines = SIZES[difficulty][2];
        mine = new boolean[gw][gh];
        open = new boolean[gw][gh];
        flag = new boolean[gw][gh];
        openAt = new float[gw][gh];
        count = new int[gw][gh];
        flags = opened = 0;
        placed = lost = won = over = false;
        clock = 0;
        score = 0;
        boomOrder = null;
        fx.clear();
    }

    private void place(int sx, int sy) {
        int n = 0;
        while (n < mines) {
            int x = fx.rnd.nextInt(gw), y = fx.rnd.nextInt(gh);
            if (mine[x][y] || (Math.abs(x - sx) <= 1 && Math.abs(y - sy) <= 1)) continue;
            mine[x][y] = true;
            n++;
        }
        for (int x = 0; x < gw; x++) for (int y = 0; y < gh; y++) {
            int c = 0;
            for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) {
                int nx = x + dx, ny = y + dy;
                if (nx >= 0 && ny >= 0 && nx < gw && ny < gh && mine[nx][ny]) c++;
            }
            count[x][y] = c;
        }
        placed = true;
    }

    private void reveal(int sx, int sy) {
        if (open[sx][sy] || flag[sx][sy]) return;
        if (!placed) place(sx, sy);
        if (mine[sx][sy]) {
            explode(sx, sy);
            return;
        }
        // flood fill outwards, each ring opening a moment later
        java.util.ArrayDeque<int[]> q = new java.util.ArrayDeque<>();
        q.add(new int[]{sx, sy, 0});
        int newly = 0;
        while (!q.isEmpty()) {
            int[] c = q.poll();
            int x = c[0], y = c[1];
            if (open[x][y] || flag[x][y]) continue;
            open[x][y] = true;
            openAt[x][y] = time + c[2] * 0.018f;
            opened++;
            newly++;
            if (count[x][y] != 0) continue;
            for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) {
                int nx = x + dx, ny = y + dy;
                if (nx >= 0 && ny >= 0 && nx < gw && ny < gh && !open[nx][ny]) q.add(new int[]{nx, ny, c[2] + 1});
            }
        }
        if (newly > 8) GameSound.play(GameSound.S.CLEAR, 1.3f, 0.5f);
        else GameSound.play(GameSound.S.REVEAL, 0.9f + fx.rnd.nextFloat() * 0.3f);
        if (opened == gw * gh - mines) win();
    }

    private void chord(int x, int y) {
        int f = 0;
        for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) {
            int nx = x + dx, ny = y + dy;
            if (nx >= 0 && ny >= 0 && nx < gw && ny < gh && flag[nx][ny]) f++;
        }
        if (f != count[x][y]) return;
        for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) {
            int nx = x + dx, ny = y + dy;
            if (nx >= 0 && ny >= 0 && nx < gw && ny < gh && !open[nx][ny] && !flag[nx][ny] && !lost) reveal(nx, ny);
        }
    }

    private void explode(int sx, int sy) {
        lost = true;
        open[sx][sy] = true;
        openAt[sx][sy] = time;
        fx.shake(12);
        fx.flash(0xFFFF5D5D, 0.5f);
        fx.burst((sx + 0.5f) * cell, (sy + 0.5f) * cell, 40, 0xFFFF9F43, 160, 3, 0.8f, 60);
        GameSound.play(GameSound.S.BOOM);
        // the other mines go off one after another, nearest first
        java.util.List<int[]> rest = new java.util.ArrayList<>();
        for (int x = 0; x < gw; x++) for (int y = 0; y < gh; y++) if (mine[x][y] && !(x == sx && y == sy) && !flag[x][y]) rest.add(new int[]{x, y});
        rest.sort((a, b) -> Integer.compare(Math.abs(a[0] - sx) + Math.abs(a[1] - sy), Math.abs(b[0] - sx) + Math.abs(b[1] - sy)));
        boomOrder = rest.toArray(new int[0][]);
        boomIndex = 0;
        boomTimer = 0.25f;
    }

    private void win() {
        won = true;
        score = (int) Math.ceil(clock);
        for (int x = 0; x < gw; x++) for (int y = 0; y < gh; y++) if (mine[x][y]) flag[x][y] = true;
        fx.confetti(gw * cell / 2, gh * cell, 140, gw * cell);
        GameSound.play(GameSound.S.WIN);
        title = "Field cleared!";
        subtitle = NAMES[difficulty] + " in " + info().format(score);
        if (difficulty == 1) gameOver();
        else over = true;
    }

    @Override
    public void update(float dt) {
        time += dt;
        fx.update(dt);
        if (over) return;
        if (placed && !lost && !won) clock += dt;
        if (lost && boomOrder != null) {
            boomTimer -= dt;
            while (boomTimer <= 0 && boomIndex < boomOrder.length) {
                int[] m = boomOrder[boomIndex++];
                open[m[0]][m[1]] = true;
                openAt[m[0]][m[1]] = time;
                fx.burst((m[0] + 0.5f) * cell, (m[1] + 0.5f) * cell, 10, 0xFFFF9F43, 90, 2.5f, 0.5f, 60);
                if (boomIndex % 3 == 1) GameSound.play(GameSound.S.HIT, 0.9f + fx.rnd.nextFloat() * 0.4f, 0.5f);
                fx.shake(3);
                boomTimer += Math.max(0.03f, 0.12f - boomIndex * 0.006f);
            }
            if (boomIndex >= boomOrder.length && boomTimer < -0.6f) {
                over = true;
                title = "Boom!";
                subtitle = "You hit a mine";
                GameSound.play(GameSound.S.LOSE, 1f, 0.7f);
            }
        }
    }

    @Override
    public boolean keyDown(int key) {
        if (key >= 49 && key <= 51 && !placed) { // 1 2 3 choose the field before the first click
            difficulty = key - 49;
            reset();
            GameSound.play(GameSound.S.SELECT);
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDown(float mx, float my, int button) {
        // the difficulty chips (only before the first click)
        if (!placed) {
            for (int i = 0; i < 3; i++) {
                if (Gfx.in(mx, my, chipX + i * 52, 2, 48, 13)) {
                    difficulty = i;
                    reset();
                    GameSound.play(GameSound.S.SELECT);
                    return true;
                }
            }
        }
        if (lost || won || over) return false;
        int x = (int) Math.floor((mx - ox) / cell), y = (int) Math.floor((my - oy) / cell);
        if (x < 0 || y < 0 || x >= gw || y >= gh) return false;
        if (button == 1) {
            if (open[x][y]) return true;
            flag[x][y] = !flag[x][y];
            flags += flag[x][y] ? 1 : -1;
            GameSound.play(GameSound.S.FLAG, flag[x][y] ? 1f : 0.7f);
            if (flag[x][y]) fx.burst((x + 0.5f) * cell, (y + 0.5f) * cell, 6, 0xFFFF5D7A, 40, 2, 0.3f, 0);
            return true;
        }
        if (open[x][y]) chord(x, y);
        else reveal(x, y);
        return true;
    }

    private float chipX;

    @Override
    public void draw(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float mx, float my) {
        float top = 20;
        cell = (float) Math.floor(Math.min((w - 10) / gw, (h - top - 4) / gh));
        float bw = gw * cell, bh = gh * cell;
        ox = (w - bw) / 2;
        oy = top + (h - top - bh) / 2;
        float sx = fx.shakeX(), sy = fx.shakeY();
        float X = x + ox + sx, Y = y + oy + sy;
        // bar: difficulty, mines left, time
        chipX = 4;
        for (int i = 0; i < 3; i++) {
            boolean sel = i == difficulty, hv = !placed && Gfx.in(mx, my, chipX + i * 52, 2, 48, 13);
            Gfx.round(ctx, x + chipX + i * 52, y + 2, 48, 13, 5, sel ? 0xFFFF5D5D : hv ? 0xFF26302A : 0xFF1A211D);
            Gfx.center(ctx, NAMES[i], x + chipX + i * 52 + 24, y + 5.5f, sel ? 0xFF1A0505 : placed ? 0xFF56625A : 0xFFD8E0DA, 0.7f);
        }
        String info = "Mines " + (mines - flags) + "   Time " + info().format((long) clock);
        Gfx.text(ctx, info, x + w - 6 - Gfx.width(info, 0.85f), y + 4, 0xFFFFFFFF, 0.85f);

        hoverX = (int) Math.floor((mx - ox) / cell);
        hoverY = (int) Math.floor((my - oy) / cell);
        Gfx.glow(ctx, X - 3, Y - 3, bw + 6, bh + 6, 5, 0x30FF5D5D, 10);
        Gfx.round(ctx, X - 3, Y - 3, bw + 6, bh + 6, 5, 0xFF0D0F0E);
        for (int gx = 0; gx < gw; gx++) for (int gy = 0; gy < gh; gy++) {
            float cx = X + gx * cell, cy = Y + gy * cell;
            boolean shown = open[gx][gy] && time >= openAt[gx][gy];
            if (!shown) {
                boolean hv = gx == hoverX && gy == hoverY && !lost && !won;
                int base = ((gx + gy) & 1) == 0 ? 0xFF3A4A40 : 0xFF34433A;
                Gfx.round(ctx, cx + 0.5f, cy + 0.5f, cell - 1, cell - 1, cell * 0.15f, hv ? Gfx.shade(base, 1.3f) : base);
                Gfx.rect(ctx, cx + 1, cy + 1, cell - 2, 1, 0x30FFFFFF);
                if (flag[gx][gy]) {
                    float fx0 = cx + cell * 0.35f, fy0 = cy + cell * 0.2f;
                    Gfx.rect(ctx, fx0, fy0, Math.max(1, cell * 0.08f), cell * 0.6f, 0xFFE0E0E0);
                    Gfx.rect(ctx, fx0, fy0, cell * 0.36f, cell * 0.26f, 0xFFFF5D7A);
                    if (lost && !mine[gx][gy]) Gfx.center(ctx, "x", cx + cell / 2, cy + cell / 2 - 4, 0xFFFFFFFF, 1);
                }
            } else {
                float age = Math.min(1, (time - openAt[gx][gy]) * 8);
                int base = ((gx + gy) & 1) == 0 ? 0xFF161B18 : 0xFF131815;
                Gfx.rect(ctx, cx, cy, cell, cell, base);
                if (mine[gx][gy]) {
                    Gfx.rect(ctx, cx, cy, cell, cell, 0xFF4A1414);
                    Gfx.circle(ctx, cx + cell / 2, cy + cell / 2, cell * 0.28f * (0.6f + 0.4f * age), 0xFF101010);
                    Gfx.rect(ctx, cx + cell * 0.15f, cy + cell / 2 - 0.5f, cell * 0.7f, 1, 0xFF101010);
                    Gfx.rect(ctx, cx + cell / 2 - 0.5f, cy + cell * 0.15f, 1, cell * 0.7f, 0xFF101010);
                    Gfx.circle(ctx, cx + cell * 0.42f, cy + cell * 0.42f, cell * 0.07f, 0xCCFFFFFF);
                } else if (count[gx][gy] > 0) {
                    float sc = Math.min(1.2f, cell / 11f) * (0.7f + 0.3f * age);
                    Gfx.center(ctx, String.valueOf(count[gx][gy]), cx + cell / 2 + 0.5f, cy + cell / 2 - 3.5f * sc, NUM[count[gx][gy]], sc);
                }
                if (age < 1) Gfx.rect(ctx, cx, cy, cell, cell, Gfx.alpha(0xFFFFFFFF, (1 - age) * 0.5f));
            }
        }
        fx.drawFlash(ctx, X, Y, bw, bh);
        fx.draw(ctx, X, Y);
        if (!placed) Gfx.centerShadow(ctx, "Click any cell to start", X + bw / 2, Y + bh + 2 > y + h ? Y + bh - 12 : Y + bh / 2 - 4, 0xAAFFFFFF, 0.9f);
    }

    @Override
    public String scoreText() {
        return info().format((long) clock);
    }

    @Override
    public String help() {
        return "Left click open · right click flag · click a number to open around it · Medium is ranked";
    }
}
