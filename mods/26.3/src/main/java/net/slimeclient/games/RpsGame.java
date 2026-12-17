package net.slimeclient.games;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Rock Paper Scissors (2.19): both pick at the same time, first to 3 round wins (draws are replayed). Online each
 * side sends "r&lt;round&gt;:&lt;pick&gt;" and the round opens once both picks are in. The computer picks before it sees
 * yours: Easy at random, Normal / Hard learn which pick you like (Hard also what you play after a win or a loss).
 */
public class RpsGame extends VersusGame {
    private static final int TARGET = 3;
    private static final String[] NAMES = {"Rock", "Paper", "Scissors"};
    private static final int[] COLORS = {0xFF7CFF6B, 0xFFFF4DD8};
    private static final String[][] ICONS = {
            {"..####..", ".######.", "########", "########", "########", "########", ".######.", "..####.."},
            {"######..", "#....##.", "#.....##", "#.####.#", "#......#", "#.####.#", "#......#", "########"},
            {"##....##", "##...##.", ".##.##..", "..###...", "..###...", ".##.##..", "#..#..#.", "##...##."}};
    private final java.util.Map<Integer, Integer> theirs = new java.util.HashMap<>();
    private final int[] seen = new int[3];
    private final int[][] after = new int[3][3]; // [last result + 1][their pick]
    private int round, mine = -1, wins, losses, lastResult = 0, cpuPick = -1;
    private float revealAt = -1, roundAt;
    private int shownMine = -1, shownTheirs = -1, shownResult;
    private final java.util.List<int[]> history = new java.util.ArrayList<>();

    @Override
    public GameInfo info() {
        return GameInfo.byId("rps");
    }

    @Override
    public void reset() {
        theirs.clear();
        history.clear();
        round = 0;
        mine = -1;
        wins = losses = 0;
        lastResult = 0;
        revealAt = -1;
        over = false;
        opponentLeft = false;
        subtitle = "";
        fx.clear();
        newRound();
    }

    private void newRound() {
        mine = -1;
        roundAt = time;
        if (!online()) {
            cpuPick = cpuChoose();
            theirs.put(round, cpuPick);
        }
    }

    @Override
    public int turn() {
        return -1;
    }

    @Override
    public boolean myTurn() {
        return !over && mine < 0 && revealAt < 0;
    }

    private static int beats(int a, int b) {
        return a == b ? 0 : (a - b + 3) % 3 == 1 ? 1 : -1;
    }

    @Override
    public void remote(String move) {
        if (!move.startsWith("r")) return;
        String[] p = move.substring(1).split(":");
        if (p.length != 2) return;
        try {
            int r = Integer.parseInt(p[0]), x = Integer.parseInt(p[1]);
            if (r >= round && x >= 0 && x < 3) theirs.putIfAbsent(r, x);
        } catch (NumberFormatException ignored) {
        }
    }

    private void pick(int x) {
        if (!myTurn()) return;
        mine = x;
        GameSound.play(GameSound.S.SELECT, 1.1f);
        send("r" + round + ":" + x);
    }

    @Override
    public void update(float dt) {
        time += dt;
        fx.update(dt);
        if (over) return;
        Integer t = theirs.get(round);
        if (revealAt < 0 && mine >= 0 && t != null) {
            // both are in: show them
            revealAt = time;
            shownMine = mine;
            shownTheirs = t;
            shownResult = beats(mine, t);
            GameSound.play(GameSound.S.REVEAL);
        }
        if (revealAt >= 0 && time - revealAt > 0.55f && shownResult != 2) {
            // score the round once, after the hands came out
            if (shownResult > 0) {
                wins++;
                GameSound.play(GameSound.S.POINT, 1.2f);
            } else if (shownResult < 0) {
                losses++;
                GameSound.play(GameSound.S.HIT, 0.9f);
                fx.shake(4);
            } else GameSound.play(GameSound.S.DRAW, 1.3f, 0.6f);
            seen[shownTheirs]++;
            after[lastResult + 1][shownMine]++;
            history.add(new int[]{shownMine, shownTheirs, shownResult});
            lastResult = shownResult;
            shownResult = 2; // scored
            if (wins >= TARGET || losses >= TARGET) {
                subtitle = wins + " : " + losses;
                finish(wins >= TARGET ? 1 : -1);
            }
        }
        if (!over && revealAt >= 0 && time - revealAt > 1.7f) {
            theirs.remove(round);
            round++;
            revealAt = -1;
            newRound();
        }
    }

    /** The computer's pick for this round – made before it knows yours. */
    private int cpuChoose() {
        java.util.Random r = new java.util.Random();
        if (level.equals("easy") || history.size() < 2 || r.nextFloat() < (level.equals("hard") ? 0.2f : 0.45f)) return r.nextInt(3);
        int[] guess = level.equals("hard") ? after[lastResult + 1] : null;
        int likely = 0;
        int[] counts = new int[3];
        for (int[] h : history) counts[h[0]]++;
        if (guess != null && guess[0] + guess[1] + guess[2] >= 2) counts = guess;
        for (int k = 1; k < 3; k++) if (counts[k] > counts[likely]) likely = k;
        return (likely + 1) % 3; // what beats your favourite
    }

    // ------------------------------------------------------------------ input and drawing
    private final float[][] buttons = new float[3][4];

    @Override
    public boolean mouseDown(float mx, float my, int button) {
        if (button != 0 || !myTurn()) return false;
        for (int k = 0; k < 3; k++) {
            float[] b = buttons[k];
            if (Gfx.in(mx, my, b[0], b[1], b[2], b[3])) {
                pick(k);
                return true;
            }
        }
        return false;
    }

    private void hand(GuiGraphicsExtractor ctx, int k, float cx, float cy, float size, int col, float a) {
        float px = size / 8;
        Gfx.sprite(ctx, ICONS[k], cx - size / 2, cy - size / 2, px, Gfx.alpha(col, a), Gfx.alpha(0xFF0B0F0D, a), 1);
    }

    @Override
    public void draw(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float mx, float my) {
        float X = x + fx.shakeX(), Y = y + fx.shakeY();
        float midY = Y + h * 0.36f, size = Math.min(56, h * 0.26f);
        // the score: pips for each side
        for (int p = 0; p < 2; p++) {
            boolean you = p == 0;
            float cx = X + (you ? w * 0.27f : w * 0.73f);
            int col = COLORS[you ? me : them()];
            Gfx.center(ctx, you ? "You" : opponent, cx, Y + 4, 0xFFB0B8B3, 0.8f);
            int got = you ? wins : losses;
            for (int i = 0; i < TARGET; i++) {
                float px = cx + (i - (TARGET - 1) / 2f) * 14;
                Gfx.circle(ctx, px, Y + 20, 4.5f, i < got ? col : 0x30FFFFFF);
            }
            // the hand / card
            float cardW = size + 26, cardH = size + 26;
            float bx = cx - cardW / 2, by = midY - cardH / 2;
            boolean showing = revealAt >= 0;
            float t = showing ? Math.min(1, (time - revealAt) * 4) : 0;
            int result = showing ? (you ? beats(shownMine, shownTheirs) : beats(shownTheirs, shownMine)) : 0;
            int frame = showing && t >= 1 ? (result > 0 ? col : result < 0 ? 0xFF3A2A2E : 0xFF2A332E) : 0xFF1A211D;
            if (showing && result > 0 && t >= 1) Gfx.glow(ctx, bx, by, cardW, cardH, 12, Gfx.alpha(col, 0.55f), 10);
            Gfx.round(ctx, bx, by, cardW, cardH, 12, frame);
            Gfx.round(ctx, bx + 3, by + 3, cardW - 6, cardH - 6, 10, 0xFF101512);
            if (showing) {
                int k = you ? shownMine : shownTheirs;
                float sx = Math.abs(1 - 2 * t); // flip open
                if (t < 0.5f) Gfx.center(ctx, "?", cx, midY - 6, Gfx.alpha(col, 0.6f), 2 * Math.max(0.05f, sx));
                else {
                    hand(ctx, k, cx, midY - 4, size * sx, col, 1);
                    Gfx.center(ctx, NAMES[k], cx, by + cardH - 14, 0xFFE6EEE8, 0.7f);
                }
            } else {
                boolean picked = you ? mine >= 0 : theirs.containsKey(round) && online();
                if (you && mine >= 0) hand(ctx, mine, cx, midY - 4, size * 0.8f, col, 0.45f);
                // a bob while waiting
                float bob = (float) Math.sin((time - roundAt) * 6 + p) * 3;
                if (!you || mine < 0) Gfx.center(ctx, picked ? "Ready" : "...", cx, midY - 4 + bob, Gfx.alpha(col, picked ? 1 : 0.5f), 1.2f);
            }
        }
        Gfx.center(ctx, "VS", X + w / 2, midY - 6, 0xFF8C9A90, 1.3f);
        // the three picks
        float bw = Math.min(92, (w - 40) / 3), bh = 30, gap = 10, total = bw * 3 + gap * 2;
        float by = Y + h - bh - 26;
        for (int k = 0; k < 3; k++) {
            float bx = X + (w - total) / 2 + k * (bw + gap);
            buttons[k] = new float[]{bx - x, by - y, bw, bh};
            boolean hv = myTurn() && Gfx.in(mx, my, bx - x, by - y, bw, bh);
            boolean sel = mine == k;
            int col = COLORS[me];
            if (hv || sel) Gfx.glow(ctx, bx, by, bw, bh, 8, Gfx.alpha(col, sel ? 0.6f : 0.35f), 6);
            Gfx.round(ctx, bx, by, bw, bh, 8, sel ? Gfx.alpha(col, 0.35f) : hv ? 0xFF26302A : 0xFF1A211D);
            float a = myTurn() || sel ? 1 : 0.4f;
            hand(ctx, k, bx + 16, by + bh / 2, 16, col, a);
            Gfx.text(ctx, NAMES[k], bx + 30, by + bh / 2 - 4, Gfx.alpha(0xFFE6EEE8, a), 0.85f);
        }
        String st;
        if (over) st = title;
        else if (revealAt >= 0) st = shownResult == 2 ? (lastResult > 0 ? "You take the round!" : lastResult < 0 ? "Round to " + opponent : "Draw – again!") : "";
        else if (mine < 0) st = "Round " + (round + 1) + " · pick one";
        else st = online() ? "Waiting for " + opponent + "…" : "";
        Gfx.center(ctx, st, X + w / 2, Y + h - 16, 0xFFB0B8B3, 1);
        fx.draw(ctx, X, Y);
    }

    @Override
    public String help() {
        return "Pick at the same time · rock beats scissors, scissors beat paper, paper beats rock · first to 3";
    }
}
