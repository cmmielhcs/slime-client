package net.slimeclient.games;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;

/**
 * Chess against the computer or a friend. Player 0 plays white. Click (or drag) a piece, then a square; pawns promote to
 * a queen. Moves are sent as "e2e4".
 */
public class ChessGame extends VersusGame {
    private static final int LIGHT = 0xFFD6E4C8, DARK = 0xFF5F8A5B;
    private static final String[][] SPRITES = {
            {},
            {"............", "............", ".....##.....", "....####....", "....####....", ".....##.....", "....####....", ".....##.....",
                    "....####....", "...######...", "..########..", "............"},
            {"............", ".....##.#...", "....######..", "...#######..", "..####.###..", "..###..###..", "......####..", ".....####...",
                    "....#####...", "...######...", "..########..", "............"},
            {"............", ".....##.....", "....##.#....", "....#.##....", "....####....", ".....##.....", "....####....", "....####....",
                    ".....##.....", "...######...", "..########..", "............"},
            {"............", "..##.##.##..", "..########..", "...######...", "....####....", "....####....", "....####....", "....####....",
                    "...######...", "..########..", "..########..", "............"},
            {".#...##...#.", ".##..##..##.", "..#.####.#..", "..########..", "...######...", "....####....", "....####....", "...######...",
                    "..########..", "..########..", "............", "............"},
            {".....##.....", "....####....", ".....##.....", "...######...", "..##.##.##..", "..########..", "...######...", "....####....",
                    "...######...", "..########..", "..########..", "............"},
    };

    private final ChessEngine e = new ChessEngine();
    private int selected = -1, dragging = -1, lastFrom = -1, lastTo = -1;
    private List<Integer> moves = new ArrayList<>();
    private float animT = 1, dragX, dragY;
    private int animFrom = -1, animTo = -1;
    private final List<Integer> capturedByWhite = new ArrayList<>(), capturedByBlack = new ArrayList<>();
    private String note = "";

    @Override
    public GameInfo info() {
        return GameInfo.byId("chess");
    }

    @Override
    public void reset() {
        e.reset();
        selected = dragging = lastFrom = lastTo = -1;
        animT = 1;
        capturedByWhite.clear();
        capturedByBlack.clear();
        over = false;
        opponentLeft = false;
        subtitle = note = "";
        fx.clear();
        if (mode == Mode.CPU) me = cpuStarts ? 1 : 0;
        moves = e.legal();
    }

    /** White = 0, black = 1. */
    private int colour(int side) {
        return side == 1 ? 0 : 1;
    }

    @Override
    public int turn() {
        return colour(e.side);
    }

    private int mySide() {
        return me == 0 ? 1 : -1;
    }

    private void apply(int m) {
        int captured = e.board[ChessEngine.to(m)];
        if ((ChessEngine.flags(m) & 1) != 0) captured = -e.side * ChessEngine.P;
        int mover = e.side;
        e.play(m);
        lastFrom = ChessEngine.from(m);
        lastTo = ChessEngine.to(m);
        animFrom = lastFrom;
        animTo = lastTo;
        animT = 0;
        selected = -1;
        if (captured != 0) (mover == 1 ? capturedByWhite : capturedByBlack).add(Math.abs(captured));
        moves = e.legal();
        boolean check = e.inCheck(e.side);
        if (check) GameSound.play(GameSound.S.CHECK);
        else if (captured != 0) {
            GameSound.play(GameSound.S.CAPTURE);
            fx.shake(3);
        } else if ((ChessEngine.flags(m) & 2) != 0) {
            GameSound.play(GameSound.S.PLACE);
            GameSound.play(GameSound.S.PLACE2, 1.1f);
        } else GameSound.play(mover == 1 ? GameSound.S.PLACE : GameSound.S.PLACE2);
        if (captured != 0) {
            float[] p = centre(lastTo);
            fx.burst(p[0], p[1], 18, captured > 0 ? 0xFFF4EEDC : 0xFF3A3540, 90, 2.5f, 0.5f, 60);
        }
        String end = e.ending();
        if (end != null) {
            if (end.equals("checkmate")) {
                note = "Checkmate";
                subtitle = "by checkmate";
                finish(colour(mover) == me ? 1 : -1);
            } else {
                note = switch (end) {
                    case "stalemate" -> "Stalemate";
                    case "repetition" -> "Draw by repetition";
                    case "fifty" -> "Draw (50 moves)";
                    default -> "Draw (not enough pieces)";
                };
                subtitle = note;
                finish(0);
            }
        } else note = check ? "Check!" : "";
    }

    @Override
    public void remote(String move) {
        if (turn() != them()) return;
        Integer m = e.parse(move);
        if (m != null) apply(m);
    }

    @Override
    public void update(float dt) {
        time += dt;
        fx.update(dt);
        animT = Math.min(1, animT + dt * 7);
        pollThinking(dt, 0.35f);
        if (over || online() || turn() == me || thinking()) return;
        ChessEngine copy = e.copy();
        String lv = level;
        think(() -> copy.best(lv), m -> {
            if (m != null && m >= 0 && moves.contains(m)) apply(m);
        });
    }

    // ------------------------------------------------------------------ input
    private float bx, by, cell = 24;

    private boolean flipped() {
        return me == 1;
    }

    private int squareAt(float mx, float my) {
        int f = (int) Math.floor((mx - bx) / cell), r = (int) Math.floor((my - by) / cell);
        if (f < 0 || r < 0 || f > 7 || r > 7) return -1;
        return flipped() ? r * 8 + (7 - f) : (7 - r) * 8 + f;
    }

    private float[] corner(int sq) {
        int f = sq & 7, r = sq >> 3;
        return flipped() ? new float[]{bx + (7 - f) * cell, by + r * cell} : new float[]{bx + f * cell, by + (7 - r) * cell};
    }

    private float[] centre(int sq) {
        float[] c = corner(sq);
        return new float[]{c[0] + cell / 2, c[1] + cell / 2};
    }

    private Integer moveTo(int from, int to) {
        Integer found = null;
        for (int m : moves) if (ChessEngine.from(m) == from && ChessEngine.to(m) == to && (ChessEngine.promo(m) == 0 || ChessEngine.promo(m) == ChessEngine.Q)) found = m;
        return found;
    }

    private void tryMove(int to) {
        Integer m = moveTo(selected, to);
        if (m == null) return;
        String u = ChessEngine.uci(m);
        apply(m);
        send(u);
    }

    @Override
    public boolean mouseDown(float mx, float my, int button) {
        if (button != 0 || !myTurn() || thinking()) return false;
        int sq = squareAt(mx, my);
        if (sq < 0) return false;
        if (selected >= 0 && moveTo(selected, sq) != null) {
            tryMove(sq);
            return true;
        }
        if (e.board[sq] * mySide() > 0) {
            selected = sq;
            dragging = sq;
            dragX = mx;
            dragY = my;
            GameSound.play(GameSound.S.TURN);
        } else selected = -1;
        return true;
    }

    @Override
    public void mouseUp(float mx, float my, int button) {
        if (dragging < 0) return;
        int sq = squareAt(mx, my);
        int from = dragging;
        dragging = -1;
        if (sq >= 0 && sq != from && selected == from && moveTo(from, sq) != null) tryMove(sq);
    }

    // ------------------------------------------------------------------ drawing
    @Override
    public void draw(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float mx, float my) {
        cell = (float) Math.floor(Math.min((h - 16) / 8, (w - 140) / 8));
        float size = cell * 8;
        bx = (w - size) / 2;
        by = 2;
        if (dragging >= 0) {
            dragX = mx;
            dragY = my;
        }
        float X = x + fx.shakeX(), Y = y + fx.shakeY();
        Gfx.glow(ctx, X + bx - 3, Y + by - 3, size + 6, size + 6, 6, 0x50000000, 10);
        Gfx.round(ctx, X + bx - 4, Y + by - 4, size + 8, size + 8, 6, 0xFF2C3A2A);
        int king = e.inCheck(e.side) ? e.king(e.side) : -1;
        for (int sq = 0; sq < 64; sq++) {
            float[] c = corner(sq);
            boolean light = ((sq & 7) + (sq >> 3)) % 2 == 1;
            int col = light ? LIGHT : DARK;
            if (sq == lastFrom || sq == lastTo) col = Gfx.mix(col, 0xFFFFE066, 0.45f);
            if (sq == selected) col = Gfx.mix(col, 0xFF7CFF6B, 0.55f);
            Gfx.rect(ctx, X + c[0], Y + c[1], cell, cell, col);
            if (sq == king) {
                float pulse = 0.6f + 0.4f * (float) Math.sin(time * 8);
                Gfx.glow(ctx, X + c[0] + 2, Y + c[1] + 2, cell - 4, cell - 4, cell / 2, Gfx.alpha(0xFFFF3030, pulse), 6);
                Gfx.circle(ctx, X + c[0] + cell / 2, Y + c[1] + cell / 2, cell * 0.45f, Gfx.alpha(0xFFFF4040, 0.55f * pulse));
            }
        }
        // coordinates
        for (int i = 0; i < 8; i++) {
            String file = String.valueOf((char) ('a' + (flipped() ? 7 - i : i))), rank = String.valueOf(flipped() ? i + 1 : 8 - i);
            Gfx.text(ctx, file, X + bx + i * cell + cell - 5, Y + by + size - 6, ((i + (flipped() ? 0 : 1)) % 2 == 0) ? 0x99FFFFFF : 0x99304030, 0.55f);
            Gfx.text(ctx, rank, X + bx + 1.5f, Y + by + i * cell + 1.5f, ((i + (flipped() ? 1 : 0)) % 2 == 0) ? 0x99304030 : 0x99FFFFFF, 0.55f);
        }
        // where the selected piece can go
        if (selected >= 0) {
            for (int m : moves) {
                if (ChessEngine.from(m) != selected || (ChessEngine.promo(m) != 0 && ChessEngine.promo(m) != ChessEngine.Q)) continue;
                float[] c = centre(ChessEngine.to(m));
                if (e.board[ChessEngine.to(m)] != 0) Gfx.ring(ctx, X + c[0], Y + c[1], cell * 0.46f, Math.max(1.5f, cell * 0.08f), 0x88000000);
                else Gfx.circle(ctx, X + c[0], Y + c[1], cell * 0.15f, 0x66000000);
            }
        }
        // pieces
        float a = 1 - (1 - animT) * (1 - animT) * (1 - animT);
        for (int sq = 0; sq < 64; sq++) {
            int v = e.board[sq];
            if (v == 0 || sq == dragging) continue;
            float[] c = corner(sq);
            if (sq == animTo && animT < 1) {
                float[] f0 = corner(animFrom);
                c = new float[]{f0[0] + (c[0] - f0[0]) * a, f0[1] + (c[1] - f0[1]) * a};
            }
            piece(ctx, v, X + c[0], Y + c[1], cell, 1);
        }
        if (dragging >= 0 && e.board[dragging] != 0) piece(ctx, e.board[dragging], x + dragX - cell * 0.55f, y + dragY - cell * 0.6f, cell * 1.1f, 1);

        // the sides: captured pieces and status
        float sideX = X + bx + size + 12, sideW = w - bx - size - 16;
        // your side is always at the bottom
        String top = opponent, bottom = "You";
        Gfx.text(ctx, top, sideX, Y + by + 2, 0xFFD8E0DA, 0.85f);
        captured(ctx, me == 0 ? capturedByBlack : capturedByWhite, me == 0 ? 1 : -1, sideX, Y + by + 14, sideW);
        Gfx.text(ctx, bottom, sideX, Y + by + size - 26, 0xFFD8E0DA, 0.85f);
        captured(ctx, me == 0 ? capturedByWhite : capturedByBlack, me == 0 ? -1 : 1, sideX, Y + by + size - 14, sideW);
        int adv = 0;
        for (int p : capturedByWhite) adv += ChessEngine.value(p);
        for (int p : capturedByBlack) adv -= ChessEngine.value(p);
        if (me == 1) adv = -adv;
        if (adv != 0) Gfx.text(ctx, (adv > 0 ? "+" : "") + adv / 100, sideX, Y + by + size / 2 + (adv > 0 ? 10 : -18), adv > 0 ? 0xFF7CFF6B : 0xFFFF7A7A, 0.9f);
        String st = note.isEmpty() || over ? status() : note;
        Gfx.text(ctx, st, sideX, Y + by + size / 2 - 4, note.equals("Check!") && !over ? 0xFFFF6060 : myTurn() ? 0xFF7CFF6B : 0xFFB0B8B3, 0.9f);
        // left: whose colour
        Gfx.text(ctx, me == 0 ? "You play white" : "You play black", X + 4, Y + by + 2, 0xFF8C9A90, 0.7f);
        fx.draw(ctx, X, Y);
    }

    private void captured(GuiGraphicsExtractor ctx, List<Integer> list, int sign, float x, float y, float w) {
        List<Integer> sorted = new ArrayList<>(list);
        sorted.sort((p, q) -> Integer.compare(ChessEngine.value(q), ChessEngine.value(p)));
        float s = 10, px = x;
        for (int p : sorted) {
            if (px + s > x + w) break;
            piece(ctx, p * sign, px, y, s, 1);
            px += s * 0.7f;
        }
    }

    private void piece(GuiGraphicsExtractor ctx, int v, float x, float y, float size, float a) {
        String[] sp = SPRITES[Math.abs(v)];
        float px = size / 13f;
        boolean white = v > 0;
        Gfx.sprite(ctx, sp, x + px * 0.5f, y + px * 0.6f, px, white ? 0xFFF7F1E1 : 0xFF2B2830, white ? 0xFF2A2620 : 0xFFE9E0CC, a);
    }

    @Override
    public String help() {
        return "Click or drag a piece, then its square · pawns become queens";
    }
}
