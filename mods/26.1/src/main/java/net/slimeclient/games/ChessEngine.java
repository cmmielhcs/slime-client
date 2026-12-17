package net.slimeclient.games;

import java.util.ArrayList;
import java.util.List;

/**
 * A small chess engine: legal move generation (castling, en passant, promotion), draw rules and an alpha-beta search with
 * a quiescence search on captures. Squares are 0..63 with a1 = 0, h8 = 63. Pieces: 1 pawn, 2 knight, 3 bishop, 4 rook,
 * 5 queen, 6 king; white positive, black negative.
 */
public final class ChessEngine {
    public static final int P = 1, N = 2, B = 3, R = 4, Q = 5, K = 6;
    private static final int[] VALUE = {0, 100, 320, 330, 500, 900, 0};
    private static final int[][] KNIGHT = {{1, 2}, {2, 1}, {2, -1}, {1, -2}, {-1, -2}, {-2, -1}, {-2, 1}, {-1, 2}};
    private static final int[][] DIAG = {{1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
    private static final int[][] ORTHO = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    private static final int[][] ALL = {{1, 1}, {1, -1}, {-1, 1}, {-1, -1}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    public final int[] board = new int[64];
    /** 1 = white to move, -1 = black. */
    public int side = 1;
    /** Castling rights: 1 white king side, 2 white queen side, 4 black king side, 8 black queen side. */
    public int castle = 15;
    public int ep = -1, halfmove;
    private final List<long[]> undo = new ArrayList<>();
    public final List<String> history = new ArrayList<>();

    // move = from | to << 6 | promo << 12 | flags << 16 (1 en passant, 2 castle, 4 double push)
    public static int from(int m) {
        return m & 63;
    }

    public static int to(int m) {
        return (m >> 6) & 63;
    }

    public static int promo(int m) {
        return (m >> 12) & 7;
    }

    public static int flags(int m) {
        return m >> 16;
    }

    public void reset() {
        int[] back = {R, N, B, Q, K, B, N, R};
        java.util.Arrays.fill(board, 0);
        for (int f = 0; f < 8; f++) {
            board[f] = back[f];
            board[8 + f] = P;
            board[48 + f] = -P;
            board[56 + f] = -back[f];
        }
        side = 1;
        castle = 15;
        ep = -1;
        halfmove = 0;
        undo.clear();
        history.clear();
        history.add(key());
    }

    public ChessEngine copy() {
        ChessEngine e = new ChessEngine();
        System.arraycopy(board, 0, e.board, 0, 64);
        e.side = side;
        e.castle = castle;
        e.ep = ep;
        e.halfmove = halfmove;
        e.history.addAll(history);
        return e;
    }

    private String key() {
        StringBuilder sb = new StringBuilder(70);
        for (int v : board) sb.append((char) ('g' + v));
        return sb.append(side).append(castle).append(ep).toString();
    }

    // ------------------------------------------------------------------ attacks and moves
    public boolean attacked(int sq, int by) {
        int f = sq & 7, r = sq >> 3;
        // pawns
        int pr = r - by;
        if (pr >= 0 && pr < 8) {
            if (f > 0 && board[pr * 8 + f - 1] == P * by) return true;
            if (f < 7 && board[pr * 8 + f + 1] == P * by) return true;
        }
        for (int[] d : KNIGHT) {
            int nf = f + d[0], nr = r + d[1];
            if (nf >= 0 && nf < 8 && nr >= 0 && nr < 8 && board[nr * 8 + nf] == N * by) return true;
        }
        for (int[] d : ALL) {
            int nf = f + d[0], nr = r + d[1];
            if (nf >= 0 && nf < 8 && nr >= 0 && nr < 8 && board[nr * 8 + nf] == K * by) return true;
        }
        for (int[] d : DIAG) if (slides(f, r, d, by, B)) return true;
        for (int[] d : ORTHO) if (slides(f, r, d, by, R)) return true;
        return false;
    }

    private boolean slides(int f, int r, int[] d, int by, int piece) {
        int nf = f + d[0], nr = r + d[1];
        while (nf >= 0 && nf < 8 && nr >= 0 && nr < 8) {
            int v = board[nr * 8 + nf];
            if (v != 0) return v == piece * by || v == Q * by;
            nf += d[0];
            nr += d[1];
        }
        return false;
    }

    public int king(int s) {
        for (int i = 0; i < 64; i++) if (board[i] == K * s) return i;
        return -1;
    }

    public boolean inCheck(int s) {
        int k = king(s);
        return k >= 0 && attacked(k, -s);
    }

    private void pseudo(List<Integer> out, boolean capturesOnly) {
        int s = side;
        for (int sq = 0; sq < 64; sq++) {
            int v = board[sq] * s;
            if (v <= 0) continue;
            int f = sq & 7, r = sq >> 3;
            switch (v) {
                case P -> {
                    int fwd = sq + 8 * s, last = s == 1 ? 7 : 0, start = s == 1 ? 1 : 6;
                    if (!capturesOnly && fwd >= 0 && fwd < 64 && board[fwd] == 0) {
                        addPawn(out, sq, fwd, last, 0);
                        int two = sq + 16 * s;
                        if (r == start && board[two] == 0) out.add(sq | two << 6 | 4 << 16);
                    }
                    for (int df = -1; df <= 1; df += 2) {
                        int nf = f + df;
                        if (nf < 0 || nf > 7) continue;
                        int t = fwd + df;
                        if (t < 0 || t >= 64) continue;
                        if (board[t] * s < 0) addPawn(out, sq, t, last, 0);
                        else if (t == ep) out.add(sq | t << 6 | 1 << 16);
                    }
                }
                case N -> {
                    for (int[] d : KNIGHT) step(out, sq, f + d[0], r + d[1], capturesOnly);
                }
                case B -> slideMoves(out, sq, DIAG, capturesOnly);
                case R -> slideMoves(out, sq, ORTHO, capturesOnly);
                case Q -> slideMoves(out, sq, ALL, capturesOnly);
                case K -> {
                    for (int[] d : ALL) step(out, sq, f + d[0], r + d[1], capturesOnly);
                    if (capturesOnly) break;
                    int home = s == 1 ? 4 : 60;
                    if (sq == home && !attacked(home, -s)) {
                        int ks = s == 1 ? 1 : 4, qs = s == 1 ? 2 : 8;
                        if ((castle & ks) != 0 && board[home + 1] == 0 && board[home + 2] == 0 && board[home + 3] == R * s
                                && !attacked(home + 1, -s) && !attacked(home + 2, -s)) out.add(home | (home + 2) << 6 | 2 << 16);
                        if ((castle & qs) != 0 && board[home - 1] == 0 && board[home - 2] == 0 && board[home - 3] == 0 && board[home - 4] == R * s
                                && !attacked(home - 1, -s) && !attacked(home - 2, -s)) out.add(home | (home - 2) << 6 | 2 << 16);
                    }
                }
                default -> {}
            }
        }
    }

    private void addPawn(List<Integer> out, int from, int to, int last, int flags) {
        if (to >> 3 == last) {
            for (int p = Q; p >= N; p--) out.add(from | to << 6 | p << 12 | flags << 16);
        } else out.add(from | to << 6 | flags << 16);
    }

    private void step(List<Integer> out, int from, int nf, int nr, boolean capturesOnly) {
        if (nf < 0 || nf > 7 || nr < 0 || nr > 7) return;
        int t = nr * 8 + nf, v = board[t] * side;
        if (v > 0 || (capturesOnly && v == 0)) return;
        out.add(from | t << 6);
    }

    private void slideMoves(List<Integer> out, int from, int[][] dirs, boolean capturesOnly) {
        int f = from & 7, r = from >> 3;
        for (int[] d : dirs) {
            int nf = f + d[0], nr = r + d[1];
            while (nf >= 0 && nf < 8 && nr >= 0 && nr < 8) {
                int t = nr * 8 + nf, v = board[t] * side;
                if (v > 0) break;
                if (!capturesOnly || v < 0) out.add(from | t << 6);
                if (v < 0) break;
                nf += d[0];
                nr += d[1];
            }
        }
    }

    public List<Integer> legal() {
        return legal(false);
    }

    private List<Integer> legal(boolean capturesOnly) {
        List<Integer> ps = new ArrayList<>(48), out = new ArrayList<>(48);
        pseudo(ps, capturesOnly);
        int s = side;
        for (int m : ps) {
            make(m);
            if (!inCheck(s)) out.add(m);
            unmake();
        }
        return out;
    }

    public void make(int m) {
        int from = from(m), to = to(m), fl = flags(m), piece = board[from];
        int captured = board[to];
        int capSq = to;
        if ((fl & 1) != 0) {
            capSq = to - 8 * side;
            captured = board[capSq];
            board[capSq] = 0;
        }
        undo.add(new long[]{m, captured, capSq, castle, ep, halfmove});
        board[to] = promo(m) != 0 ? promo(m) * side : piece;
        board[from] = 0;
        if ((fl & 2) != 0) {
            // the rook jumps over the king
            if (to > from) {
                board[to - 1] = board[to + 1];
                board[to + 1] = 0;
            } else {
                board[to + 1] = board[to - 2];
                board[to - 2] = 0;
            }
        }
        ep = (fl & 4) != 0 ? (from + to) / 2 : -1;
        if (Math.abs(piece) == K) castle &= side == 1 ? ~3 : ~12;
        if (from == 0 || to == 0) castle &= ~2;
        if (from == 7 || to == 7) castle &= ~1;
        if (from == 56 || to == 56) castle &= ~8;
        if (from == 63 || to == 63) castle &= ~4;
        halfmove = Math.abs(piece) == P || captured != 0 ? 0 : halfmove + 1;
        side = -side;
    }

    public void unmake() {
        long[] u = undo.remove(undo.size() - 1);
        int m = (int) u[0], from = from(m), to = to(m), fl = flags(m);
        side = -side;
        int piece = promo(m) != 0 ? P * side : board[to];
        board[from] = piece;
        board[to] = 0;
        board[(int) u[2]] = (int) u[1];
        if ((fl & 2) != 0) {
            if (to > from) {
                board[to + 1] = board[to - 1];
                board[to - 1] = 0;
            } else {
                board[to - 2] = board[to + 1];
                board[to + 1] = 0;
            }
        }
        castle = (int) u[3];
        ep = (int) u[4];
        halfmove = (int) u[5];
    }

    /** Makes a move for real (records the position for repetition). */
    public void play(int m) {
        make(m);
        undo.clear();
        history.add(key());
    }

    /** "e2e4", "e7e8q" */
    public static String uci(int m) {
        String s = sq(from(m)) + sq(to(m));
        return promo(m) != 0 ? s + "nbrq".charAt(promo(m) - 2) : s;
    }

    public static String sq(int i) {
        return "" + (char) ('a' + (i & 7)) + (char) ('1' + (i >> 3));
    }

    public Integer parse(String uci) {
        for (int m : legal()) if (uci(m).equals(uci) || (promo(m) == Q && uci(m).equals(uci + "q"))) return m;
        return null;
    }

    /** null while the game goes on, else "checkmate", "stalemate", "repetition", "fifty" or "material". */
    public String ending() {
        if (legal().isEmpty()) return inCheck(side) ? "checkmate" : "stalemate";
        if (halfmove >= 100) return "fifty";
        String k = history.get(history.size() - 1);
        int same = 0;
        for (String h : history) if (h.equals(k)) same++;
        if (same >= 3) return "repetition";
        int minors = 0;
        for (int v : board) {
            int a = Math.abs(v);
            if (a == P || a == R || a == Q) return null;
            if (a == N || a == B) minors++;
        }
        return minors <= 1 ? "material" : null;
    }

    // ------------------------------------------------------------------ evaluation and search
    private int evaluate() {
        int score = 0, material = 0;
        for (int v : board) if (v != 0 && Math.abs(v) != K) material += VALUE[Math.abs(v)];
        boolean endgame = material < 2600;
        for (int sq = 0; sq < 64; sq++) {
            int v = board[sq];
            if (v == 0) continue;
            int s = v > 0 ? 1 : -1, p = Math.abs(v), f = sq & 7, r = s == 1 ? sq >> 3 : 7 - (sq >> 3);
            float centre = Math.max(Math.abs(f - 3.5f), Math.abs((sq >> 3) - 3.5f));
            int val = VALUE[p];
            switch (p) {
                case P -> {
                    val += r * (endgame ? 14 : 6);
                    if ((f == 3 || f == 4) && r >= 3) val += 12;
                    if (r == 1 && (f == 3 || f == 4)) val -= 10;
                }
                case N -> val += (int) (20 - centre * 9);
                case B -> val += (int) (12 - centre * 5);
                case R -> {
                    if (r == 6) val += 18;
                }
                case Q -> val += (int) (6 - centre * 3);
                case K -> {
                    if (endgame) val += (int) (24 - centre * 10);
                    else {
                        val += r == 0 ? 10 : -r * 14;
                        if (r == 0 && (f == 6 || f == 2 || f == 1)) val += 22;
                    }
                }
                default -> {}
            }
            score += s * val;
        }
        return score * side;
    }

    private long deadline;
    private int nodes;
    private boolean stopped;

    private int order(int m) {
        int cap = board[to(m)];
        if (cap != 0) return 1000 + VALUE[Math.abs(cap)] * 10 - VALUE[Math.abs(board[from(m)])] / 10;
        if (promo(m) != 0) return 900;
        return 0;
    }

    private void sort(List<Integer> ms) {
        ms.sort((a, b) -> Integer.compare(order(b), order(a)));
    }

    private int quiesce(int alpha, int beta, int depth) {
        int stand = evaluate();
        if (stand >= beta || depth > 6) return stand;
        if (stand > alpha) alpha = stand;
        List<Integer> ms = legal(true);
        sort(ms);
        for (int m : ms) {
            make(m);
            int s = -quiesce(-beta, -alpha, depth + 1);
            unmake();
            if (s >= beta) return s;
            if (s > alpha) alpha = s;
        }
        return alpha;
    }

    private int negamax(int depth, int alpha, int beta, int ply) {
        if ((++nodes & 1023) == 0 && System.currentTimeMillis() > deadline) stopped = true;
        if (stopped) return 0;
        if (depth <= 0) return quiesce(alpha, beta, 0);
        List<Integer> ms = legal();
        if (ms.isEmpty()) return inCheck(side) ? -100000 + ply : 0;
        if (halfmove >= 100) return 0;
        sort(ms);
        int best = -1_000_000;
        for (int m : ms) {
            make(m);
            int s = -negamax(depth - 1, -beta, -alpha, ply + 1);
            unmake();
            if (s > best) best = s;
            if (s > alpha) alpha = s;
            if (alpha >= beta) break;
        }
        return best;
    }

    /** The computer's move: easy looks 1 move ahead and is sloppy, normal 3, hard up to 5 (with a time limit). */
    public int best(String level) {
        java.util.Random rnd = new java.util.Random();
        int maxDepth = level.equals("easy") ? 1 : level.equals("normal") ? 3 : 5;
        int noise = level.equals("easy") ? 90 : level.equals("normal") ? 18 : 0;
        deadline = System.currentTimeMillis() + (level.equals("hard") ? 2500 : 1500);
        List<Integer> root = legal();
        if (root.isEmpty()) return -1;
        sort(root);
        int bestMove = root.get(0);
        for (int depth = 1; depth <= maxDepth; depth++) {
            stopped = false;
            nodes = 0;
            int bestScore = -1_000_000, found = bestMove;
            // search the previous best first
            root.remove((Integer) bestMove);
            root.add(0, bestMove);
            for (int m : root) {
                make(m);
                int s = -negamax(depth - 1, -1_000_000, 1_000_000, 1) + (noise > 0 ? rnd.nextInt(noise * 2 + 1) - noise : 0);
                // a draw by repetition is no good if you are ahead
                unmake();
                if (stopped) break;
                if (s > bestScore) {
                    bestScore = s;
                    found = m;
                }
            }
            if (stopped) break;
            bestMove = found;
            if (bestScore > 90000) break; // found a mate
        }
        return bestMove;
    }

    public static int value(int piece) {
        return VALUE[Math.abs(piece)];
    }
}
