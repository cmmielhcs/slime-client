package net.slimeclient.games;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;

/**
 * Sea Battle: place five ships, then take turns firing at the other fleet. A hit means you fire again.
 *
 * <p>2.19 abilities, each tied to a ship – it only works while that ship still floats, not before your first normal
 * shot, and it always ends your turn:
 * <ul>
 * <li>Airstrike (Carrier, once): three cells in a line (R turns it).</li>
 * <li>Torpedo (Battleship, once): runs along a row from the left and hits the first ship part in its way; the water it
 * passed shows up as misses.</li>
 * <li>Sonar (Submarine, twice): tells how many ship parts are still hidden in a 3x3 area.</li>
 * <li>Sea mines (always): two mines hide in each sea. Shoot one and your turn ends – and it fires back at the same
 * cell of your own sea.</li>
 * </ul>
 *
 * <p>Online each game keeps its fleet and mines secret and answers the other's moves:
 * "s:x,y" → "r:x,y,res" (res: m, h, s,x,y,len,v[,w] or x = a mine) · mine fire back "k:x,y,res" ·
 * airstrike "a:x,y/x,y/x,y" → "A:x,y,res/…" · torpedo "t:row" → "T:row,x,res" (x = -1: nothing) · sonar "o:x,y" → "O:x,y,n".
 */
public class SeaBattleGame extends VersusGame {
    private static final int N = 10;
    private static final int[] FLEET = {5, 4, 3, 3, 2};
    private static final int MINES = 2;
    private static final int AIR = 0, TORP = 1, SONAR = 2;
    private static final String[] AB_NAME = {"Airstrike", "Torpedo", "Sonar"};
    private static final String[] AB_SHIP = {"Carrier", "Battleship", "Submarine"};
    private static final int[] AB_USES = {1, 1, 2};
    private static final int[] AB_COLOR = {0xFFFF9F43, 0xFF4DFFE0, 0xFF7CFF6B};

    private static final class Ship {
        int x, y, len;
        boolean vertical;
        int hits;

        boolean covers(int cx, int cy) {
            return vertical ? cx == x && cy >= y && cy < y + len : cy == y && cx >= x && cx < x + len;
        }

        boolean sunk() {
            return hits >= len;
        }
    }

    private final List<Ship> mine = new ArrayList<>();
    /** Your shots at the enemy: 0 unknown, 1 miss, 2 hit, 3 sunk, 4 a mine went off. Their shots at you likewise. */
    private final int[][] shots = new int[N][N], incoming = new int[N][N];
    private final float[][] shotAt = new float[N][N], incomingAt = new float[N][N];
    private final boolean[][] myMines = new boolean[N][N], cpuMines = new boolean[N][N];
    private final List<int[]> sunkEnemy = new ArrayList<>(); // x, y, len, vertical
    // the computer's fleet (only against the computer)
    private final List<Ship> cpuFleet = new ArrayList<>();
    private boolean placing, readyMe, readyThem, waitingAnswer, strikeVertical;
    private int shooter, enemySunk, mySunk, armed = -1, fired, cpuFired;
    private final int[] uses = new int[3], cpuUses = new int[3];
    /** Sonar results on the enemy sea (x, y, count, time*1000) and scans of your sea (x, y, time*1000). */
    private final List<int[]> scans = new ArrayList<>(), scannedMe = new ArrayList<>();
    private Ship holding;
    private float aiDelay;

    @Override
    public GameInfo info() {
        return GameInfo.byId("battleship");
    }

    @Override
    public void reset() {
        mine.clear();
        cpuFleet.clear();
        sunkEnemy.clear();
        scans.clear();
        scannedMe.clear();
        for (int x = 0; x < N; x++) {
            java.util.Arrays.fill(shots[x], 0);
            java.util.Arrays.fill(incoming[x], 0);
            java.util.Arrays.fill(myMines[x], false);
            java.util.Arrays.fill(cpuMines[x], false);
        }
        randomFleet(mine);
        placing = true;
        readyMe = readyThem = waitingAnswer = false;
        shooter = 0;
        enemySunk = mySunk = 0;
        armed = -1;
        fired = cpuFired = 0;
        for (int i = 0; i < 3; i++) uses[i] = cpuUses[i] = AB_USES[i];
        holding = null;
        over = false;
        opponentLeft = false;
        subtitle = "";
        fx.clear();
        if (mode == Mode.CPU) {
            me = cpuStarts ? 1 : 0;
            randomFleet(cpuFleet);
            layMines(cpuFleet, cpuMines);
            readyThem = true;
        }
    }

    private void randomFleet(List<Ship> fleet) {
        java.util.Random r = fx.rnd;
        while (true) {
            fleet.clear();
            boolean ok = true;
            for (int len : FLEET) {
                Ship s = new Ship();
                s.len = len;
                int tries = 0;
                do {
                    s.vertical = r.nextBoolean();
                    s.x = r.nextInt(s.vertical ? N : N - len + 1);
                    s.y = r.nextInt(s.vertical ? N - len + 1 : N);
                } while (!fits(fleet, s, null) && ++tries < 200);
                if (tries >= 200) {
                    ok = false;
                    break;
                }
                fleet.add(s);
            }
            if (ok) return;
        }
    }

    /** Hides the sea mines in open water, not right next to a ship. */
    private void layMines(List<Ship> fleet, boolean[][] mines) {
        int n = 0, tries = 0;
        while (n < MINES && tries++ < 500) {
            int x = fx.rnd.nextInt(N), y = fx.rnd.nextInt(N);
            boolean free = !mines[x][y];
            for (Ship s : fleet) for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) if (s.covers(x + dx, y + dy)) free = false;
            if (free) {
                mines[x][y] = true;
                n++;
            }
        }
    }

    /** Inside the sea and not touching another ship (not even diagonally). */
    private static boolean fits(List<Ship> fleet, Ship s, Ship ignore) {
        if (s.x < 0 || s.y < 0 || (s.vertical ? s.y + s.len > N || s.x >= N : s.x + s.len > N || s.y >= N)) return false;
        for (Ship o : fleet) {
            if (o == ignore || o == s) continue;
            for (int k = 0; k < s.len; k++) {
                int cx = s.x + (s.vertical ? 0 : k), cy = s.y + (s.vertical ? k : 0);
                for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) if (o.covers(cx + dx, cy + dy)) return false;
            }
        }
        return true;
    }

    @Override
    public int turn() {
        return placing || !readyThem || !readyMe ? -1 : shooter;
    }

    private void ready() {
        if (!placing || holding != null) return;
        placing = false;
        readyMe = true;
        layMines(mine, myMines);
        GameSound.play(GameSound.S.START);
        send("ready");
    }

    // ------------------------------------------------------------------ the rules, for either side
    /** The defender: what a shot at (x, y) did. "m", "h", "x" (a mine), or "s,x,y,len,v" when it sank a ship (",w" if it was the last). */
    private static String answer(List<Ship> fleet, boolean[][] mines, int x, int y) {
        if (mines != null && mines[x][y]) {
            mines[x][y] = false;
            return "x";
        }
        for (Ship s : fleet) {
            if (!s.covers(x, y)) continue;
            s.hits++;
            if (!s.sunk()) return "h";
            boolean all = true;
            for (Ship o : fleet) all &= o.sunk();
            return "s," + s.x + "," + s.y + "," + s.len + "," + (s.vertical ? 1 : 0) + (all ? ",w" : "");
        }
        return "m";
    }

    private static boolean hitThere(int[][] map, int x, int y) {
        return map[x][y] == 2 || map[x][y] == 3;
    }

    /** Torpedo along row y: the first ship part not hit yet. Returns {x, …} or x = -1 and the answer. */
    private static Object[] torpedo(List<Ship> fleet, int[][] seenHits, int y) {
        for (int x = 0; x < N; x++) {
            if (hitThere(seenHits, x, y)) continue;
            for (Ship s : fleet) if (s.covers(x, y)) return new Object[]{x, answer(fleet, null, x, y)};
        }
        return new Object[]{-1, "m"};
    }

    private static int sonar(List<Ship> fleet, int[][] seenHits, int cx, int cy) {
        int n = 0;
        for (int x = cx - 1; x <= cx + 1; x++) for (int y = cy - 1; y <= cy + 1; y++) {
            if (x < 0 || y < 0 || x >= N || y >= N || hitThere(seenHits, x, y)) continue;
            for (Ship s : fleet) if (s.covers(x, y)) n++;
        }
        return n;
    }

    /** The three cells of an airstrike around (x, y) that have not been shot yet. */
    private List<int[]> strikeCells(int x, int y, boolean vertical, int[][] known) {
        List<int[]> out = new ArrayList<>();
        for (int k = -1; k <= 1; k++) {
            int cx = x + (vertical ? 0 : k), cy = y + (vertical ? k : 0);
            if (cx >= 0 && cy >= 0 && cx < N && cy < N && known[cx][cy] == 0) out.add(new int[]{cx, cy});
        }
        return out;
    }

    // ------------------------------------------------------------------ your view of the enemy sea
    /** Marks what your shot at (x, y) did. */
    private void mark(int x, int y, String r) {
        if (r.equals("-")) return;
        shotAt[x][y] = time;
        float cx = (x + 0.5f) * bigCell + enemyX, cy = (y + 0.5f) * bigCell + gridY;
        switch (r.charAt(0)) {
            case 'm' -> {
                if (shots[x][y] == 0) shots[x][y] = 1;
                GameSound.play(GameSound.S.SPLASH);
                fx.burst(cx, cy, 14, 0xFF9AD8FF, 60, 2, 0.5f, 120);
            }
            case 'x' -> {
                shots[x][y] = 4;
                GameSound.play(GameSound.S.BOOM);
                fx.burst(cx, cy, 30, 0xFFFFE08A, 140, 3, 0.7f, 0);
                fx.text(cx, cy - 8, "MINE!", 0xFFFFE08A, 1.3f);
                fx.shake(8);
            }
            default -> {
                shots[x][y] = 2;
                fx.burst(cx, cy, 24, 0xFFFF9F43, 110, 3, 0.7f, -40);
                fx.shake(5);
                if (r.startsWith("s")) {
                    String[] p = r.split(",");
                    int[] ship = {Integer.parseInt(p[1]), Integer.parseInt(p[2]), Integer.parseInt(p[3]), Integer.parseInt(p[4])};
                    sunkEnemy.add(ship);
                    for (int k = 0; k < ship[2]; k++) shots[ship[0] + (ship[3] == 1 ? 0 : k)][ship[1] + (ship[3] == 1 ? k : 0)] = 3;
                    enemySunk++;
                    GameSound.play(GameSound.S.SUNK);
                    fx.text(cx, cy - 8, "SUNK!", 0xFFFF9F43, 1.3f);
                    fx.shake(10);
                    if (r.endsWith(",w") || enemySunk >= FLEET.length) finish(1);
                } else GameSound.play(GameSound.S.HIT);
            }
        }
    }

    // ------------------------------------------------------------------ your own sea
    /** A shot at your fleet. Returns the answer. */
    private String hitMe(int x, int y) {
        String r = answer(mine, myMines, x, y);
        incomingAt[x][y] = time;
        float cx = (x + 0.5f) * smallCell + myX, cy = (y + 0.5f) * smallCell + gridY;
        if (r.equals("m")) {
            incoming[x][y] = 1;
            GameSound.play(GameSound.S.SPLASH, 0.9f, 0.7f);
            fx.burst(cx, cy, 8, 0xFF9AD8FF, 40, 1.5f, 0.4f, 100);
        } else if (r.equals("x")) {
            incoming[x][y] = 4;
            GameSound.play(GameSound.S.BOOM, 1.1f);
            fx.burst(cx, cy, 20, 0xFFFFE08A, 100, 2.5f, 0.6f, 0);
            fx.shake(6);
        } else {
            incoming[x][y] = r.startsWith("s") ? 3 : 2;
            fx.burst(cx, cy, 16, 0xFFFF5D5D, 80, 2.5f, 0.6f, -30);
            fx.shake(r.startsWith("s") ? 8 : 4);
            GameSound.play(r.startsWith("s") ? GameSound.S.SUNK : GameSound.S.HIT, 0.85f);
            if (r.startsWith("s")) {
                mySunk++;
                for (Ship s : mine) if (s.sunk()) for (int k = 0; k < s.len; k++) incoming[s.x + (s.vertical ? 0 : k)][s.y + (s.vertical ? k : 0)] = 3;
                if (r.endsWith(",w")) finish(-1);
            }
        }
        return r;
    }

    /** A mine you shot fires back at the same cell of your own sea ("-": that cell was already hit). */
    private String mineFiresBack(int x, int y) {
        if (incoming[x][y] != 0) return "-";
        return hitMe(x, y);
    }

    /** The computer's mine fired back at it: the computer's fleet takes the shot (you see it on the enemy sea). */
    private void cpuMineBlast(int x, int y) {
        if (shots[x][y] >= 2) return;
        mark(x, y, answer(cpuFleet, null, x, y));
    }

    // ------------------------------------------------------------------ your moves
    private boolean usable(int a) {
        return !mine.get(a).sunk() && uses[a] > 0 && fired >= 1;
    }

    private void fire(int x, int y) {
        if (shots[x][y] != 0 || waitingAnswer) return;
        GameSound.play(GameSound.S.TICK, 0.7f);
        fired++;
        if (online()) {
            waitingAnswer = true;
            send("s:" + x + "," + y);
        } else shotDone(x, y, answer(cpuFleet, cpuMines, x, y));
    }

    /** Your normal shot came back. */
    private void shotDone(int x, int y, String r) {
        waitingAnswer = false;
        mark(x, y, r);
        if (r.equals("m")) pass();
        else if (r.equals("x")) {
            String back = mineFiresBack(x, y);
            if (online()) send("k:" + x + "," + y + "," + back);
            if (!over) pass();
        }
    }

    private void pass() {
        shooter = them();
        aiDelay = 0.9f;
    }

    private void useAbility(int a, int x, int y) {
        if (!usable(a) || waitingAnswer) return;
        if (a == AIR) {
            List<int[]> cells = strikeCells(x, y, strikeVertical, shots);
            if (cells.isEmpty()) return;
            StringBuilder sb = new StringBuilder();
            for (int[] c : cells) sb.append(sb.length() > 0 ? "/" : "").append(c[0]).append(",").append(c[1]);
            announce(a);
            if (online()) {
                waitingAnswer = true;
                send("a:" + sb);
            } else {
                StringBuilder res = new StringBuilder();
                for (int[] c : cells) res.append(res.length() > 0 ? "/" : "").append(c[0]).append(",").append(c[1]).append(",").append(answer(cpuFleet, cpuMines, c[0], c[1]));
                strikeDone(res.toString());
            }
        } else if (a == TORP) {
            announce(a);
            if (online()) {
                waitingAnswer = true;
                send("t:" + y);
            } else {
                Object[] t = torpedo(cpuFleet, shots, y);
                torpedoDone(y, (Integer) t[0], (String) t[1]);
            }
        } else {
            announce(a);
            if (online()) {
                waitingAnswer = true;
                send("o:" + x + "," + y);
            } else sonarDone(x, y, sonar(cpuFleet, shots, x, y));
        }
        uses[a]--;
        armed = -1;
    }

    private void announce(int a) {
        GameSound.play(a == SONAR ? GameSound.S.REVEAL : GameSound.S.START, a == TORP ? 0.8f : 1.1f);
        fx.flash(AB_COLOR[a], 0.15f);
    }

    private void strikeDone(String res) {
        waitingAnswer = false;
        for (String part : res.split("/")) {
            String[] p = part.split(",", 3);
            int x = Integer.parseInt(p[0]), y = Integer.parseInt(p[1]);
            mark(x, y, p[2]);
            if (p[2].equals("x")) {
                String back = mineFiresBack(x, y);
                if (online()) send("k:" + x + "," + y + "," + back);
            }
            if (over) return;
        }
        fx.text(enemyX + bigCell * N / 2, gridY + bigCell * N / 2, "AIRSTRIKE", AB_COLOR[AIR], 1.2f);
        pass();
    }

    private void torpedoDone(int y, int hitX, String r) {
        waitingAnswer = false;
        int end = hitX < 0 ? N : hitX;
        for (int x = 0; x < end; x++) {
            if (shots[x][y] != 0) continue;
            shots[x][y] = 1;
            shotAt[x][y] = time + x * 0.05f;
        }
        if (hitX >= 0) mark(hitX, y, r);
        else GameSound.play(GameSound.S.SPLASH, 0.7f);
        fx.text(enemyX + bigCell * N / 2, gridY + bigCell * N / 2, hitX >= 0 ? "TORPEDO HIT!" : "TORPEDO MISSED", AB_COLOR[TORP], 1.1f);
        if (!over) pass();
    }

    private void sonarDone(int x, int y, int n) {
        waitingAnswer = false;
        scans.add(new int[]{x, y, n, (int) (time * 1000)});
        GameSound.play(GameSound.S.REVEAL, n > 0 ? 1.3f : 0.8f);
        fx.text(enemyX + bigCell * N / 2, gridY + bigCell * N / 2, n == 0 ? "SONAR: NOTHING" : "SONAR: " + n + (n == 1 ? " PART" : " PARTS"), AB_COLOR[SONAR], 1.1f);
        pass();
    }

    /** Dev test only (DevGamesTest): skip placing, then shots and every ability against the computer, for a screenshot. */
    public void devDemo() {
        if (!placing || online()) return;
        ready();
        shooter = me;
        int[][] tries = {{4, 4}, {5, 5}, {6, 4}};
        for (int[] t : tries) {
            fire(t[0], t[1]);
            shooter = me;
        }
        useAbility(SONAR, 2, 2);
        shooter = me;
        useAbility(AIR, 7, 7);
        shooter = me;
        useAbility(TORP, 0, 1);
        for (int i = 0; i < 8 && !over; i++) {
            shooter = them();
            cpuTurn();
        }
        shooter = me;
        armed = SONAR;
    }

    // ------------------------------------------------------------------ the other side's moves (online)
    @Override
    public void remote(String move) {
        if (move.equals("ready")) {
            readyThem = true;
            GameSound.play(GameSound.S.SELECT);
            return;
        }
        String body = move.substring(2);
        switch (move.substring(0, 2)) {
            case "s:" -> {
                String[] p = body.split(",");
                int x = Integer.parseInt(p[0]), y = Integer.parseInt(p[1]);
                String r = hitMe(x, y);
                if (r.equals("m") || r.equals("x")) shooter = me;
                send("r:" + x + "," + y + "," + r);
            }
            case "r:" -> {
                String[] p = body.split(",", 3);
                shotDone(Integer.parseInt(p[0]), Integer.parseInt(p[1]), p[2]);
            }
            case "k:" -> {
                // your mine fired back at them
                String[] p = body.split(",", 3);
                int x = Integer.parseInt(p[0]), y = Integer.parseInt(p[1]);
                if (!p[2].equals("-")) {
                    mark(x, y, p[2]);
                    fx.text(enemyX + (x + 0.5f) * bigCell, gridY + (y + 0.5f) * bigCell - 16, "YOUR MINE!", 0xFFFFE08A, 1f);
                }
            }
            case "a:" -> {
                StringBuilder res = new StringBuilder();
                for (String c : body.split("/")) {
                    String[] p = c.split(",");
                    int x = Integer.parseInt(p[0]), y = Integer.parseInt(p[1]);
                    res.append(res.length() > 0 ? "/" : "").append(x).append(",").append(y).append(",").append(incoming[x][y] != 0 ? "m" : hitMe(x, y));
                }
                fx.text(myX + smallCell * N / 2, gridY + smallCell * N / 2, "AIRSTRIKE!", AB_COLOR[AIR], 1f);
                if (!over) shooter = me;
                send("A:" + res);
            }
            case "A:" -> strikeDone(body);
            case "t:" -> {
                int y = Integer.parseInt(body);
                Object[] t = torpedo(mine, incoming, y);
                int hx = (Integer) t[0];
                for (int x = 0; x < (hx < 0 ? N : hx); x++) if (incoming[x][y] == 0) {
                    incoming[x][y] = 1;
                    incomingAt[x][y] = time + x * 0.05f;
                }
                String r = (String) t[1];
                if (hx >= 0) markTorpedoHit(hx, y, r);
                fx.text(myX + smallCell * N / 2, gridY + smallCell * N / 2, "TORPEDO!", AB_COLOR[TORP], 1f);
                if (!over) shooter = me;
                send("T:" + y + "," + hx + "," + r);
            }
            case "T:" -> {
                String[] p = body.split(",", 3);
                torpedoDone(Integer.parseInt(p[0]), Integer.parseInt(p[1]), p[2]);
            }
            case "o:" -> {
                String[] p = body.split(",");
                int x = Integer.parseInt(p[0]), y = Integer.parseInt(p[1]);
                scannedMe.add(new int[]{x, y, (int) (time * 1000)});
                GameSound.play(GameSound.S.REVEAL, 0.7f);
                shooter = me;
                send("O:" + x + "," + y + "," + sonar(mine, incoming, x, y));
            }
            case "O:" -> {
                String[] p = body.split(",");
                sonarDone(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2]));
            }
            default -> {}
        }
    }

    /** A torpedo hit on your fleet (the answer was worked out already). */
    private void markTorpedoHit(int x, int y, String r) {
        incomingAt[x][y] = time + x * 0.05f;
        incoming[x][y] = r.startsWith("s") ? 3 : 2;
        fx.shake(6);
        GameSound.play(r.startsWith("s") ? GameSound.S.SUNK : GameSound.S.HIT, 0.85f);
        if (r.startsWith("s")) {
            mySunk++;
            for (Ship s : mine) if (s.sunk()) for (int k = 0; k < s.len; k++) incoming[s.x + (s.vertical ? 0 : k)][s.y + (s.vertical ? k : 0)] = 3;
            if (r.endsWith(",w")) finish(-1);
        }
    }

    // ------------------------------------------------------------------ the computer
    private int[] aiShot() {
        java.util.Random r = fx.rnd;
        // finish off a ship that has been hit
        if (!level.equals("easy")) {
            for (int x = 0; x < N; x++) for (int y = 0; y < N; y++) {
                if (incoming[x][y] != 2) continue;
                int[][] around = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
                for (int[] d : around) {
                    int nx = x + d[0], ny = y + d[1];
                    if (nx >= 0 && ny >= 0 && nx < N && ny < N && incoming[nx][ny] == 2) {
                        for (int s = 1; s < N; s++) {
                            int fx2 = x - d[0] * s, fy2 = y - d[1] * s;
                            if (fx2 < 0 || fy2 < 0 || fx2 >= N || fy2 >= N || incoming[fx2][fy2] == 1 || incoming[fx2][fy2] == 3 || incoming[fx2][fy2] == 4) break;
                            if (incoming[fx2][fy2] == 0) return new int[]{fx2, fy2};
                        }
                    }
                }
                for (int[] d : around) {
                    int nx = x + d[0], ny = y + d[1];
                    if (nx >= 0 && ny >= 0 && nx < N && ny < N && incoming[nx][ny] == 0 && !nextToSunk(nx, ny)) return new int[]{nx, ny};
                }
            }
        }
        if (level.equals("hard")) {
            int[][] heat = heat();
            int best = -1;
            List<int[]> bests = new ArrayList<>();
            for (int x = 0; x < N; x++) for (int y = 0; y < N; y++) {
                if (incoming[x][y] != 0) continue;
                if (heat[x][y] > best) {
                    best = heat[x][y];
                    bests.clear();
                }
                if (heat[x][y] == best) bests.add(new int[]{x, y});
            }
            if (!bests.isEmpty()) return bests.get(r.nextInt(bests.size()));
        }
        List<int[]> free = new ArrayList<>();
        for (int x = 0; x < N; x++) for (int y = 0; y < N; y++) {
            if (incoming[x][y] == 0 && !nextToSunk(x, y) && (level.equals("easy") || (x + y) % 2 == 0)) free.add(new int[]{x, y});
        }
        if (free.isEmpty()) for (int x = 0; x < N; x++) for (int y = 0; y < N; y++) if (incoming[x][y] == 0) free.add(new int[]{x, y});
        return free.get(r.nextInt(free.size()));
    }

    /** Where the ships still afloat could be: how many placements cover each cell. */
    private int[][] heat() {
        int[][] heat = new int[N][N];
        for (Ship s : mine) {
            if (s.sunk()) continue;
            for (int x = 0; x < N; x++) for (int y = 0; y < N; y++) for (int v = 0; v < 2; v++) {
                boolean ok = true;
                for (int k = 0; k < s.len && ok; k++) {
                    int cx = x + (v == 1 ? 0 : k), cy = y + (v == 1 ? k : 0);
                    ok = cx < N && cy < N && (incoming[cx][cy] == 0 || incoming[cx][cy] == 2) && !nextToSunk(cx, cy);
                }
                if (ok) for (int k = 0; k < s.len; k++) heat[x + (v == 1 ? 0 : k)][y + (v == 1 ? k : 0)]++;
            }
        }
        return heat;
    }

    private boolean nextToSunk(int x, int y) {
        for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) {
            int nx = x + dx, ny = y + dy;
            if (nx >= 0 && ny >= 0 && nx < N && ny < N && incoming[nx][ny] == 3) return true;
        }
        return false;
    }

    private boolean cpuCan(int a) {
        return !level.equals("easy") && !cpuFleet.get(a).sunk() && cpuUses[a] > 0 && cpuFired >= 3;
    }

    /** One turn of the computer: maybe an ability (Normal and Hard), else a shot. */
    private void cpuTurn() {
        java.util.Random r = fx.rnd;
        boolean hunting = false;
        for (int x = 0; x < N; x++) for (int y = 0; y < N; y++) hunting |= incoming[x][y] == 2;
        if (!hunting && cpuCan(AIR) && r.nextFloat() < 0.3f) {
            int[] c = aiShot();
            boolean vert = r.nextBoolean();
            cpuUses[AIR]--;
            fx.text(myX + smallCell * N / 2, gridY + smallCell * N / 2, "AIRSTRIKE!", AB_COLOR[AIR], 1f);
            GameSound.play(GameSound.S.START, 1.1f);
            for (int[] cell : strikeCells(c[0], c[1], vert, incoming)) {
                if (hitMe(cell[0], cell[1]).equals("x")) cpuMineBlast(cell[0], cell[1]);
                if (over) return;
            }
            shooter = me;
            return;
        }
        if (!hunting && level.equals("hard") && cpuCan(TORP) && r.nextFloat() < 0.25f) {
            // the row with the most room for ships
            int[][] heat = heat();
            int best = 0, bestRow = 0;
            for (int y = 0; y < N; y++) {
                int sum = 0;
                for (int x = 0; x < N; x++) if (incoming[x][y] == 0) sum += heat[x][y];
                if (sum > best) {
                    best = sum;
                    bestRow = y;
                }
            }
            cpuUses[TORP]--;
            Object[] t = torpedo(mine, incoming, bestRow);
            int hx = (Integer) t[0];
            for (int x = 0; x < (hx < 0 ? N : hx); x++) if (incoming[x][bestRow] == 0) {
                incoming[x][bestRow] = 1;
                incomingAt[x][bestRow] = time + x * 0.05f;
            }
            if (hx >= 0) markTorpedoHit(hx, bestRow, (String) t[1]);
            fx.text(myX + smallCell * N / 2, gridY + smallCell * N / 2, "TORPEDO!", AB_COLOR[TORP], 1f);
            if (!over) shooter = me;
            return;
        }
        int[] s = aiShot();
        cpuFired++;
        String res = hitMe(s[0], s[1]);
        if (res.equals("m")) shooter = me;
        else if (res.equals("x")) {
            cpuMineBlast(s[0], s[1]);
            if (!over) shooter = me;
        } else aiDelay = 0.7f;
    }

    @Override
    public void update(float dt) {
        time += dt;
        fx.update(dt);
        if (over || online() || turn() != them()) return;
        aiDelay -= dt;
        if (aiDelay > 0) return;
        aiDelay = 0.55f;
        cpuTurn();
        if (shooter == me) aiDelay = 0.9f;
    }

    // ------------------------------------------------------------------ input
    private float bigCell = 20, smallCell = 12, enemyX, myX, gridY, abY, abW, abH = 15;
    private float mxLast, myLast;

    private int[] cellAt(float mx, float my, float gx, float gy, float c) {
        int x = (int) Math.floor((mx - gx) / c), y = (int) Math.floor((my - gy) / c);
        return x >= 0 && y >= 0 && x < N && y < N ? new int[]{x, y} : null;
    }

    @Override
    public boolean mouseDown(float mx, float my, int button) {
        if (over) return false;
        if (placing) {
            if (Gfx.in(mx, my, btnX, btnY, 90, 16)) {
                holding = null;
                randomFleet(mine);
                GameSound.play(GameSound.S.SELECT);
                return true;
            }
            if (Gfx.in(mx, my, btnX, btnY + 22, 90, 16)) {
                ready();
                return true;
            }
            if (button == 1 && holding != null) {
                rotateHeld();
                return true;
            }
            int[] c = cellAt(mx, my, myX, gridY, bigCell);
            if (holding != null) {
                if (c != null) {
                    int ox = holding.x, oy = holding.y;
                    holding.x = c[0] - (holding.vertical ? 0 : grabOffset);
                    holding.y = c[1] - (holding.vertical ? grabOffset : 0);
                    if (fits(mine, holding, holding)) {
                        holding = null;
                        GameSound.play(GameSound.S.PLACE);
                    } else {
                        holding.x = ox;
                        holding.y = oy;
                        GameSound.play(GameSound.S.WALL, 0.7f);
                    }
                }
                return true;
            }
            if (c != null) for (Ship s : mine) if (s.covers(c[0], c[1])) {
                holding = s;
                grabOffset = s.vertical ? c[1] - s.y : c[0] - s.x;
                GameSound.play(GameSound.S.HOLD);
                return true;
            }
            return false;
        }
        if (turn() != me || waitingAnswer) return false;
        // the ability buttons
        for (int a = 0; a < 3; a++) {
            if (!Gfx.in(mx, my, myX, abY + a * (abH + 3), abW, abH)) continue;
            if (usable(a)) {
                armed = armed == a ? -1 : a;
                GameSound.play(GameSound.S.SELECT, armed >= 0 ? 1.2f : 0.9f);
            } else GameSound.play(GameSound.S.WALL, 0.7f, 0.5f);
            return true;
        }
        if (button == 1 && armed >= 0) {
            armed = -1;
            return true;
        }
        if (button != 0) return false;
        int[] c = cellAt(mx, my, enemyX, gridY, bigCell);
        if (c == null) return false;
        if (armed >= 0) useAbility(armed, c[0], c[1]);
        else fire(c[0], c[1]);
        return true;
    }

    private int grabOffset;

    private void rotateHeld() {
        holding.vertical = !holding.vertical;
        grabOffset = Math.min(grabOffset, holding.len - 1);
        GameSound.play(GameSound.S.ROTATE);
    }

    @Override
    public boolean keyDown(int key) {
        if (placing && key == R && holding != null) {
            rotateHeld();
            return true;
        }
        if (placing && key == ENTER) {
            ready();
            return true;
        }
        if (!placing && key == R && armed == AIR) {
            strikeVertical = !strikeVertical;
            GameSound.play(GameSound.S.ROTATE);
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ drawing
    private float btnX, btnY;

    @Override
    public void draw(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float mx, float my) {
        mxLast = mx;
        myLast = my;
        float sx = fx.shakeX(), sy = fx.shakeY();
        if (placing || !readyThem) {
            bigCell = (float) Math.floor(Math.min((h - 24) / N, (w - 130) / N));
            myX = (w - bigCell * N - 110) / 2;
            gridY = 14;
            sea(ctx, x + myX + sx, y + gridY + sy, bigCell, true, mx, my);
            Gfx.text(ctx, "YOUR FLEET", x + myX, y + 2, 0xFF8C9A90, 0.7f);
            btnX = myX + bigCell * N + 18;
            btnY = gridY + 40;
            float tx = x + btnX;
            if (placing) {
                Gfx.text(ctx, "Click a ship to move it", tx, y + gridY, 0xFFD8E0DA, 0.7f);
                Gfx.text(ctx, "R or right click: turn", tx, y + gridY + 10, 0xFFD8E0DA, 0.7f);
                Gfx.text(ctx, "Ships may not touch", tx, y + gridY + 20, 0xFF8C9A90, 0.7f);
                Gfx.button(ctx, "Shuffle", tx, y + btnY, 90, 16, mx + x, my + y, 0xFF3FA2FF, false);
                Gfx.button(ctx, "Ready!", tx, y + btnY + 22, 90, 16, mx + x, my + y, 0xFF3FA2FF, holding == null);
                float ly = y + btnY + 50;
                Gfx.text(ctx, "ABILITIES", tx, ly, 0xFF8C9A90, 0.65f);
                for (int a = 0; a < 3; a++) {
                    Gfx.circle(ctx, tx + 3, ly + 13 + a * 10, 2.5f, AB_COLOR[a]);
                    Gfx.text(ctx, AB_NAME[a] + " · " + AB_SHIP[a], tx + 9, ly + 10 + a * 10, 0xFFD8E0DA, 0.6f);
                }
                Gfx.circle(ctx, tx + 3, ly + 43, 2.5f, 0xFFFFE08A);
                Gfx.text(ctx, MINES + " sea mines hide in your sea", tx + 9, ly + 40, 0xFFD8E0DA, 0.6f);
            } else {
                float dots = (time * 2) % 3;
                Gfx.text(ctx, "Waiting for " + opponent + ".".repeat(1 + (int) dots), tx, y + gridY + 4, 0xFFD8E0DA, 0.75f);
                Gfx.text(ctx, "to place their fleet", tx, y + gridY + 14, 0xFF8C9A90, 0.7f);
            }
            fx.draw(ctx, x + sx, y + sy);
            return;
        }
        bigCell = (float) Math.floor(Math.min((h - 30) / N, (w - 30) * 0.6f / N));
        smallCell = (float) Math.floor(Math.min(Math.min(bigCell * 0.62f, (w - 30 - bigCell * N) / N), (h - 90) / N));
        myX = (w - bigCell * N - smallCell * N - 24) / 2;
        enemyX = myX + smallCell * N + 24;
        gridY = 14;
        sea(ctx, x + myX + sx, y + gridY + sy, smallCell, true, -1, -1);
        sea(ctx, x + enemyX + sx, y + gridY + sy, bigCell, false, mx, my);
        Gfx.text(ctx, "YOU  " + (FLEET.length - mySunk) + "/5", x + myX, y + 2, 0xFF8C9A90, 0.7f);
        Gfx.text(ctx, opponent.toUpperCase() + "  " + (FLEET.length - enemySunk) + "/5", x + enemyX, y + 2, 0xFF8C9A90, 0.7f);
        String st = waitingAnswer ? "Firing…" : armed >= 0 && turn() == me ? AB_NAME[armed] + ": pick a target" : status();
        Gfx.center(ctx, st, x + myX + smallCell * N / 2, y + gridY + smallCell * N + 6, turn() == me ? 0xFF7CFF6B : 0xFFB0B8B3, 0.8f);
        abW = smallCell * N;
        abY = gridY + smallCell * N + 18;
        for (int a = 0; a < 3; a++) ability(ctx, a, x + myX, y + abY + a * (abH + 3), mx + x, my + y);
        fx.draw(ctx, x + sx, y + sy);
    }

    private void ability(GuiGraphicsExtractor ctx, int a, float bx, float by, float mx, float my) {
        boolean ok = usable(a) && turn() == me && !waitingAnswer, on = armed == a, hv = Gfx.in(mx, my, bx, by, abW, abH);
        int col = AB_COLOR[a];
        if (on) Gfx.glow(ctx, bx, by, abW, abH, 5, Gfx.alpha(col, 0.6f), 6);
        Gfx.round(ctx, bx, by, abW, abH, 5, on ? Gfx.alpha(col, 0.35f) : hv && ok ? 0xFF26302A : 0xFF161D19);
        Gfx.outline(ctx, bx, by, abW, abH, 5, 1, Gfx.alpha(col, ok || on ? 0.7f : 0.15f));
        Gfx.circle(ctx, bx + 7, by + abH / 2, 3, Gfx.alpha(col, ok || on ? 1 : 0.3f));
        Gfx.text(ctx, AB_NAME[a], bx + 13, by + abH / 2 - 3.5f, ok || on ? 0xFFE6EEE8 : 0xFF5E6A63, 0.65f);
        String right = mine.get(a).sunk() ? AB_SHIP[a] + " sunk" : uses[a] == 0 ? "used" : fired < 1 ? "after 1st shot" : "x" + uses[a];
        float rw = Gfx.width(right, 0.55f);
        Gfx.text(ctx, right, bx + abW - rw - 5, by + abH / 2 - 3, on ? 0xFFFFFFFF : ok ? Gfx.alpha(col, 0.9f) : 0xFF5E6A63, 0.55f);
    }

    private void sea(GuiGraphicsExtractor ctx, float X, float Y, float c, boolean own, float mx, float my) {
        float size = c * N;
        Gfx.round(ctx, X - 2, Y - 2, size + 4, size + 4, 4, 0xFF0A2238);
        for (int gy = 0; gy < N; gy++) for (int gx = 0; gx < N; gx++) {
            float wv = (float) Math.sin(time * 1.6f + gx * 0.7f + gy * 0.45f);
            Gfx.rect(ctx, X + gx * c, Y + gy * c, c, c, Gfx.mix(0xFF0F3A5E, 0xFF15507E, 0.5f + wv * 0.5f));
        }
        for (int i = 0; i <= N; i++) {
            Gfx.rect(ctx, X + i * c, Y, 0.5f, size, 0x22FFFFFF);
            Gfx.rect(ctx, X, Y + i * c, size, 0.5f, 0x22FFFFFF);
        }
        if (own) {
            for (Ship s : mine) {
                float alpha = s == holding ? 0.35f : 1;
                ship(ctx, X + s.x * c, Y + s.y * c, c, s.len, s.vertical, s.sunk() ? 0xFF5A3030 : 0xFF8A99A6, alpha);
            }
            for (int gx = 0; gx < N; gx++) for (int gy = 0; gy < N; gy++) if (myMines[gx][gy]) seaMine(ctx, X + gx * c, Y + gy * c, c);
            if (holding != null && placing) {
                int[] cell = cellAt(mxLast, myLast, myX, gridY, c);
                if (cell != null) {
                    Ship ghost = new Ship();
                    ghost.len = holding.len;
                    ghost.vertical = holding.vertical;
                    ghost.x = cell[0] - (holding.vertical ? 0 : grabOffset);
                    ghost.y = cell[1] - (holding.vertical ? grabOffset : 0);
                    boolean ok = fits(mine, ghost, holding);
                    ship(ctx, X + ghost.x * c, Y + ghost.y * c, c, ghost.len, ghost.vertical, ok ? 0xFF7CFF6B : 0xFFFF5D5D, 0.8f);
                }
            }
            for (int gx = 0; gx < N; gx++) for (int gy = 0; gy < N; gy++) marker(ctx, X + gx * c, Y + gy * c, c, incoming[gx][gy], incomingAt[gx][gy]);
            for (int[] s : scannedMe) {
                float t = time - s[2] / 1000f;
                if (t > 2.5f) continue;
                Gfx.outline(ctx, X + (s[0] - 1) * c, Y + (s[1] - 1) * c, c * 3, c * 3, 3, 1, Gfx.alpha(AB_COLOR[SONAR], 1 - t / 2.5f));
            }
        } else {
            for (int[] s : sunkEnemy) ship(ctx, X + s[0] * c, Y + s[1] * c, c, s[2], s[3] == 1, 0xFF5A3030, 1);
            for (int gx = 0; gx < N; gx++) for (int gy = 0; gy < N; gy++) marker(ctx, X + gx * c, Y + gy * c, c, shots[gx][gy], shotAt[gx][gy]);
            for (int[] s : scans) {
                float t = time - s[3] / 1000f, ping = Math.min(1, t * 2);
                float x0 = X + Math.max(0, s[0] - 1) * c, y0 = Y + Math.max(0, s[1] - 1) * c;
                float x1 = X + Math.min(N, s[0] + 2) * c, y1 = Y + Math.min(N, s[1] + 2) * c;
                int col = s[2] > 0 ? AB_COLOR[SONAR] : 0xFF6E8C9A;
                Gfx.round(ctx, x0, y0, x1 - x0, y1 - y0, 3, Gfx.alpha(col, 0.08f));
                Gfx.outline(ctx, x0, y0, x1 - x0, y1 - y0, 3, 1, Gfx.alpha(col, 0.35f + 0.5f * (1 - ping)));
                if (t < 0.5f) Gfx.ring(ctx, X + (s[0] + 0.5f) * c, Y + (s[1] + 0.5f) * c, c * 2 * ping, 1, Gfx.alpha(col, 1 - ping));
                Gfx.round(ctx, X + (s[0] + 0.5f) * c - 6, Y + (s[1] + 0.5f) * c - 6, 12, 12, 4, 0xDD0A1620);
                Gfx.center(ctx, String.valueOf(s[2]), X + (s[0] + 0.5f) * c, Y + (s[1] + 0.5f) * c - 3.5f, col, 0.8f);
            }
            int[] hv = cellAt(mx, my, enemyX, gridY, c);
            if (hv != null && turn() == me && !waitingAnswer) preview(ctx, X, Y, c, hv);
        }
    }

    /** What your click would do at the hovered cell. */
    private void preview(GuiGraphicsExtractor ctx, float X, float Y, float c, int[] hv) {
        if (armed == AIR) {
            for (int k = -1; k <= 1; k++) {
                int cx = hv[0] + (strikeVertical ? 0 : k), cy = hv[1] + (strikeVertical ? k : 0);
                if (cx < 0 || cy < 0 || cx >= N || cy >= N) continue;
                Gfx.round(ctx, X + cx * c + 1, Y + cy * c + 1, c - 2, c - 2, 2, Gfx.alpha(AB_COLOR[AIR], shots[cx][cy] == 0 ? 0.4f : 0.12f));
            }
            return;
        }
        if (armed == TORP) {
            Gfx.round(ctx, X, Y + hv[1] * c + c * 0.35f, c * N, c * 0.3f, c * 0.15f, Gfx.alpha(AB_COLOR[TORP], 0.35f));
            float run = (time * 3) % 1;
            Gfx.circle(ctx, X + run * c * N, Y + (hv[1] + 0.5f) * c, c * 0.2f, AB_COLOR[TORP]);
            return;
        }
        if (armed == SONAR) {
            float x0 = X + Math.max(0, hv[0] - 1) * c, y0 = Y + Math.max(0, hv[1] - 1) * c;
            float x1 = X + Math.min(N, hv[0] + 2) * c, y1 = Y + Math.min(N, hv[1] + 2) * c;
            Gfx.round(ctx, x0, y0, x1 - x0, y1 - y0, 3, Gfx.alpha(AB_COLOR[SONAR], 0.18f));
            Gfx.outline(ctx, x0, y0, x1 - x0, y1 - y0, 3, 1, AB_COLOR[SONAR]);
            return;
        }
        if (shots[hv[0]][hv[1]] != 0) return;
        float hx = X + hv[0] * c, hy = Y + hv[1] * c;
        Gfx.outline(ctx, hx, hy, c, c, 2, 1.5f, 0xFFFF9F43);
        Gfx.rect(ctx, hx + c / 2 - 0.5f, hy + 2, 1, c - 4, 0xAAFF9F43);
        Gfx.rect(ctx, hx + 2, hy + c / 2 - 0.5f, c - 4, 1, 0xAAFF9F43);
    }

    private void seaMine(GuiGraphicsExtractor ctx, float x, float y, float c) {
        float cx = x + c / 2, cy = y + c / 2, r = c * 0.22f;
        Gfx.rect(ctx, cx - r * 1.5f, cy - 0.5f, r * 3, 1, 0xFF20262B);
        Gfx.rect(ctx, cx - 0.5f, cy - r * 1.5f, 1, r * 3, 0xFF20262B);
        Gfx.circle(ctx, cx, cy, r, 0xFF2E363D);
        Gfx.circle(ctx, cx - r * 0.3f, cy - r * 0.3f, r * 0.3f, 0x66FFFFFF);
    }

    private void ship(GuiGraphicsExtractor ctx, float x, float y, float c, int len, boolean vertical, int color, float a) {
        float w = vertical ? c : c * len, h = vertical ? c * len : c, pad = c * 0.14f;
        Gfx.round(ctx, x + pad, y + pad, w - pad * 2, h - pad * 2, c * 0.38f, Gfx.alpha(Gfx.shade(color, 0.7f), a));
        Gfx.round(ctx, x + pad, y + pad, w - pad * 2, h - pad * 2 - c * 0.08f, c * 0.38f, Gfx.alpha(color, a));
        for (int k = 0; k < len; k++) {
            float cx = x + (vertical ? c / 2 : c * k + c / 2), cy = y + (vertical ? c * k + c / 2 : c / 2);
            Gfx.circle(ctx, cx, cy, c * 0.12f, Gfx.alpha(Gfx.shade(color, 0.6f), a));
        }
    }

    private void marker(GuiGraphicsExtractor ctx, float x, float y, float c, int v, float at) {
        if (v == 0 || time < at) return;
        float t = Math.min(1, (time - at) * 4);
        if (v == 1) {
            Gfx.ring(ctx, x + c / 2, y + c / 2, c * 0.22f + (1 - t) * c * 0.3f, 1, Gfx.alpha(0xFFBFE6FF, 0.5f + 0.5f * t));
            Gfx.circle(ctx, x + c / 2, y + c / 2, c * 0.1f, 0xAABFE6FF);
        } else if (v == 4) {
            // a mine that went off
            Gfx.circle(ctx, x + c / 2, y + c / 2, c * 0.34f * (0.6f + 0.4f * t), Gfx.alpha(0xFFFFE08A, 0.25f));
            Gfx.ring(ctx, x + c / 2, y + c / 2, c * 0.3f, 1, 0xFFFFE08A);
            Gfx.circle(ctx, x + c / 2, y + c / 2, c * 0.12f, 0xFF2E363D);
        } else {
            float flicker = 0.8f + 0.2f * (float) Math.sin(time * 18 + x);
            Gfx.glow(ctx, x + c * 0.2f, y + c * 0.2f, c * 0.6f, c * 0.6f, c * 0.3f, Gfx.alpha(0xFFFF7A2E, 0.6f * flicker), 5);
            Gfx.circle(ctx, x + c / 2, y + c / 2, c * 0.26f * flicker, v == 3 ? 0xFFB33A2E : 0xFFFF7A2E);
            Gfx.circle(ctx, x + c / 2, y + c * 0.45f, c * 0.12f * flicker, 0xFFFFE08A);
        }
    }

    @Override
    public String help() {
        return placing ? "Place your ships, then Ready · R turns the ship you hold"
                : armed == AIR ? "Airstrike: click the enemy sea · R turns it · right click cancels"
                : "Click the enemy sea to fire · a hit means you fire again · abilities end your turn · watch out for mines";
    }
}
