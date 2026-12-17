package net.slimeclient.games;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Dots and Boxes (2.19): take turns drawing a line between two dots. Close a box and it is yours – and you go again.
 * Most boxes wins. 5x5 boxes. The computer takes every box it can and (on Normal / Hard) never hands you a third side
 * while it has a choice; on Hard it gives away the smallest chain when it must.
 */
public class DotsGame extends VersusGame {
    private static final int B = 5, D = B + 1; // boxes per side, dots per side
    private static final int H = D * B; // horizontal lines: row r (0..B), col c (0..B-1) -> r * B + c
    private static final int LINES = H + B * D; // vertical lines: row r (0..B-1), col c (0..B) -> H + r * D + c
    private static final int[] COLORS = {0xFF7CFF6B, 0xFFFF4DD8};
    private final int[] line = new int[LINES]; // -1 or who drew it
    private final float[] drawnAt = new float[LINES];
    private final int[] box = new int[B * B];
    private final float[] boxAt = new float[B * B];
    private int cur, last = -1, hover = -1;

    @Override
    public GameInfo info() {
        return GameInfo.byId("dots");
    }

    @Override
    public void reset() {
        java.util.Arrays.fill(line, -1);
        java.util.Arrays.fill(box, -1);
        cur = 0;
        last = -1;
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

    /** The boxes a line belongs to (one or two). */
    private static int[] boxesOf(int l) {
        if (l < H) {
            int r = l / B, c = l % B;
            java.util.List<Integer> b = new java.util.ArrayList<>();
            if (r > 0) b.add((r - 1) * B + c);
            if (r < B) b.add(r * B + c);
            return b.stream().mapToInt(Integer::intValue).toArray();
        }
        int k = l - H, r = k / D, c = k % D;
        java.util.List<Integer> b = new java.util.ArrayList<>();
        if (c > 0) b.add(r * B + c - 1);
        if (c < B) b.add(r * B + c);
        return b.stream().mapToInt(Integer::intValue).toArray();
    }

    private static int[] sides(int bx) {
        int r = bx / B, c = bx % B;
        return new int[]{r * B + c, (r + 1) * B + c, H + r * D + c, H + r * D + c + 1};
    }

    private static int drawn(int[] lines, int bx) {
        int n = 0;
        for (int s : sides(bx)) if (lines[s] >= 0) n++;
        return n;
    }

    private void play(int l, int who) {
        if (line[l] >= 0) return;
        line[l] = who;
        drawnAt[l] = time;
        last = l;
        int closed = 0;
        for (int b : boxesOf(l)) {
            if (drawn(line, b) == 4) {
                box[b] = who;
                boxAt[b] = time;
                closed++;
                float bx = (b % B + 0.5f) * cell, by = (b / B + 0.5f) * cell;
                fx.burst(bx, by, 10, COLORS[who], 60, 2, 0.4f, 0);
            }
        }
        if (closed > 0) GameSound.play(GameSound.S.POINT, 1 + closed * 0.15f);
        else {
            GameSound.play(who == 0 ? GameSound.S.PLACE : GameSound.S.PLACE2, 1.4f, 0.8f);
            cur = 1 - who;
        }
        int left = 0;
        for (int v : line) if (v < 0) left++;
        if (left == 0) {
            int a = count(me), b = count(them());
            subtitle = a + " : " + b;
            finish(Integer.compare(a, b));
        }
    }

    private int count(int who) {
        int n = 0;
        for (int b : box) if (b == who) n++;
        return n;
    }

    @Override
    public void remote(String move) {
        if (!move.startsWith("l")) return;
        int l = Integer.parseInt(move.substring(1));
        if (l >= 0 && l < LINES && turn() == them()) play(l, them());
    }

    @Override
    public void update(float dt) {
        time += dt;
        fx.update(dt);
        pollThinking(dt, 0.4f);
        if (over || online() || turn() == me || thinking()) return;
        int[] copy = line.clone();
        String lv = level;
        think(() -> choose(copy, lv), l -> {
            if (l != null && (Integer) l >= 0) play((Integer) l, them());
        });
    }

    // ------------------------------------------------------------------ the computer
    private static int choose(int[] lines, String level) {
        java.util.Random r = new java.util.Random();
        java.util.List<Integer> free = new java.util.ArrayList<>(), safe = new java.util.ArrayList<>();
        for (int l = 0; l < LINES; l++) if (lines[l] < 0) free.add(l);
        if (free.isEmpty()) return -1;
        // take a box
        if (!level.equals("easy") || r.nextFloat() < 0.6f) {
            for (int l : free) for (int b : boxesOf(l)) if (drawn(lines, b) == 3) return l;
        }
        // a line that gives nobody a third side
        for (int l : free) {
            boolean ok = true;
            for (int b : boxesOf(l)) if (drawn(lines, b) == 2) ok = false;
            if (ok) safe.add(l);
        }
        if (!safe.isEmpty() && (!level.equals("easy") || r.nextFloat() < 0.5f)) return safe.get(r.nextInt(safe.size()));
        if (level.equals("hard")) {
            // hand over as few boxes as possible
            int best = free.get(0), bestN = Integer.MAX_VALUE;
            for (int l : free) {
                int[] c = lines.clone();
                c[l] = 1;
                int n = chainAfter(c);
                if (n < bestN) {
                    bestN = n;
                    best = l;
                }
            }
            return best;
        }
        return free.get(r.nextInt(free.size()));
    }

    /** How many boxes the other player could take in a row after this. */
    private static int chainAfter(int[] lines) {
        int[] c = lines.clone();
        int n = 0;
        boolean took = true;
        while (took) {
            took = false;
            for (int b = 0; b < B * B; b++) {
                if (drawn(c, b) == 3) {
                    for (int s : sides(b)) if (c[s] < 0) c[s] = 0;
                    n++;
                    took = true;
                }
            }
        }
        return n;
    }

    // ------------------------------------------------------------------ input and drawing
    private float bx, by, cell = 20;

    private int lineAt(float mx, float my) {
        float gx = (mx - bx) / cell, gy = (my - by) / cell;
        if (gx < -0.3f || gy < -0.3f || gx > B + 0.3f || gy > B + 0.3f) return -1;
        int best = -1;
        float bestD = 0.32f;
        for (int l = 0; l < LINES; l++) {
            float cx, cy;
            if (l < H) { cx = l % B + 0.5f; cy = l / B; } else { int k = l - H; cx = k % D; cy = k / D + 0.5f; }
            float d = (float) Math.hypot(gx - cx, gy - cy);
            if (d < bestD) {
                bestD = d;
                best = l;
            }
        }
        return best;
    }

    @Override
    public boolean mouseDown(float mx, float my, int button) {
        if (button != 0 || !myTurn() || thinking()) return false;
        int l = lineAt(mx, my);
        if (l < 0 || line[l] >= 0) return l >= 0;
        play(l, me);
        send("l" + l);
        return true;
    }

    @Override
    public void draw(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float mx, float my) {
        cell = (float) Math.floor(Math.min((w - 110) / B, (h - 30) / B));
        float size = cell * B;
        bx = (w - size) / 2;
        by = 6;
        float X = x + bx + fx.shakeX(), Y = y + by + fx.shakeY();
        hover = myTurn() && !thinking() ? lineAt(mx, my) : -1;
        Gfx.round(ctx, X - 10, Y - 10, size + 20, size + 20, 10, 0xFF101512);
        // the boxes that are taken
        for (int b = 0; b < B * B; b++) {
            if (box[b] < 0) continue;
            float t = Math.min(1, (time - boxAt[b]) * 5), pad = cell * 0.12f + (1 - t) * cell * 0.3f;
            float x0 = X + (b % B) * cell + pad, y0 = Y + (b / B) * cell + pad, s = cell - pad * 2;
            Gfx.round(ctx, x0, y0, s, s, 4, Gfx.alpha(COLORS[box[b]], 0.28f));
            Gfx.circle(ctx, x0 + s / 2, y0 + s / 2, s * 0.18f * t, Gfx.alpha(COLORS[box[b]], 0.9f));
        }
        // the lines
        float th = Math.max(2, cell * 0.11f);
        for (int l = 0; l < LINES; l++) {
            float x0, y0, lw, lh;
            if (l < H) { x0 = X + (l % B) * cell; y0 = Y + (l / B) * cell - th / 2; lw = cell; lh = th; }
            else { int k = l - H; x0 = X + (k % D) * cell - th / 2; y0 = Y + (k / D) * cell; lw = th; lh = cell; }
            if (line[l] >= 0) {
                float t = Math.min(1, (time - drawnAt[l]) * 7);
                int col = COLORS[line[l]];
                if (l == last) Gfx.glow(ctx, x0, y0, lw, lh, th / 2, Gfx.alpha(col, 0.6f), 5);
                if (l < H) Gfx.round(ctx, x0 + lw * (1 - t) / 2, y0, lw * t, lh, th / 2, col);
                else Gfx.round(ctx, x0, y0 + lh * (1 - t) / 2, lw, lh * t, th / 2, col);
            } else if (l == hover) Gfx.round(ctx, x0, y0, lw, lh, th / 2, Gfx.alpha(COLORS[me], 0.5f));
            else Gfx.round(ctx, x0, y0, lw, lh, th / 2, 0x14FFFFFF);
        }
        // the dots
        for (int r = 0; r <= B; r++) for (int c = 0; c <= B; c++) Gfx.circle(ctx, X + c * cell, Y + r * cell, th * 0.95f, 0xFFE6EEE8);
        // score
        for (int p = 0; p < 2; p++) {
            float sx = p == 0 ? x + bx / 2 - 4 : x + w - bx / 2 + 4;
            Gfx.round(ctx, sx - 16, y + 12, 32, 22, 6, Gfx.alpha(COLORS[p], cur == p && !over ? 0.3f : 0.12f));
            Gfx.center(ctx, String.valueOf(count(p)), sx, y + 18, COLORS[p], 1.2f);
            Gfx.center(ctx, p == me ? "You" : opponent, sx, y + 40, 0xFFB0B8B3, 0.65f);
        }
        Gfx.center(ctx, status(), x + w / 2, Y + size + 10, myTurn() ? COLORS[me] : 0xFFB0B8B3, 1);
        fx.draw(ctx, X, Y);
    }

    @Override
    public String help() {
        return "Click between two dots · close a box to keep it and go again";
    }
}
