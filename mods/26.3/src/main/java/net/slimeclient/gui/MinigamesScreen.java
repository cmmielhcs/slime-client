package net.slimeclient.gui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.slimeclient.games.Game;
import net.slimeclient.games.GameIcons;
import net.slimeclient.games.GameInfo;
import net.slimeclient.games.GameSound;
import net.slimeclient.games.Gfx;
import net.slimeclient.games.VersusGame;
import net.slimeclient.net.Friends;
import net.slimeclient.net.GameNet;
import net.slimeclient.util.Render2D;

import java.util.ArrayList;
import java.util.List;

/**
 * The Minigames: a menu of ten games with the leaderboard of each (top 3 and your place), invites from friends, and the
 * games themselves. Versus games are played against the computer (Easy / Normal / Hard) or a Slime friend.
 */
public class MinigamesScreen extends SlimeScreen {
    private enum View { MENU, SETUP, WAITING, PLAY }

    private static final int GOLD = 0xFFFFC94D, SILVER = 0xFFC9D3DC, BRONZE = 0xFFD08B4E, ACCENT = 0xFF7CFF6B;
    private final Screen parent;
    private View view = View.MENU;
    private GameInfo focus = GameInfo.ALL[0], setupGame;
    private Game game;
    private boolean paused, newBest, confirmLeave;
    private String message;
    private long messageAt;
    private long lastNanos;
    private float openAnim, endAnim, menuTime;
    private final List<float[]> hitAreas = new ArrayList<>();
    private final List<Runnable> hitActions = new ArrayList<>();
    // games against friends
    private GameNet.Match match;
    private int applied;
    private final List<String> outbox = new ArrayList<>();
    private boolean sending, polling;
    /** The game is over and the match closes once the last move went out. */
    private boolean pendingLeave;
    private long nextPoll;
    private String waitingFor;
    private int friendScroll;

    public MinigamesScreen(Screen parent) {
        super("Minigames");
        this.parent = parent;
        GameNet.screenOpen = true;
        GameNet.refreshBoard();
        Friends.refresh();
        LocalBest.load();
    }

    public static void open(Screen parent) {
        show(new MinigamesScreen(parent));
    }

    @Override
    public boolean isPauseScreen() {
        return true;
    }

    @Override
    public void removed() {
        GameNet.screenOpen = false;
        leaveMatch("cancelled");
    }

    private void close() {
        GameNet.screenOpen = false;
        leaveMatch("cancelled");
        show(parent);
    }

    // ------------------------------------------------------------------ layout
    private float px, py, pw, ph;

    private void layout() {
        pw = Math.min(width - 16, 500);
        ph = Math.min(height - 16, 318);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
    }

    private void hit(float x, float y, float w, float h, Runnable r) {
        hitAreas.add(new float[]{x, y, w, h});
        hitActions.add(r);
    }

    private void say(String text) {
        message = text;
        messageAt = System.currentTimeMillis();
    }

    // ------------------------------------------------------------------ drawing
    @Override
    protected void draw(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        long now = System.nanoTime();
        float dt = lastNanos == 0 ? 0 : Math.min(0.05f, (now - lastNanos) / 1e9f);
        lastNanos = now;
        openAnim = Math.min(1, openAnim + dt * 5);
        menuTime += dt;
        layout();
        hitAreas.clear();
        hitActions.clear();
        float a = openAnim;
        float slide = (1 - (1 - (1 - a) * (1 - a))) * 10;
        float X = px, Y = py + slide;
        Gfx.glow(ctx, X, Y, pw, ph, 12, Gfx.alpha(Render2D.ACCENT, 0.35f * a), 14);
        Gfx.round(ctx, X, Y, pw, ph, 12, Gfx.alpha(0xF60B0F0D, a));
        Gfx.outline(ctx, X, Y, pw, ph, 12, 1, Gfx.alpha(0xFF1E2621, a));
        switch (view) {
            case MENU -> drawMenu(ctx, X, Y, mouseX, mouseY);
            case SETUP -> drawSetup(ctx, X, Y, mouseX, mouseY);
            case WAITING -> drawWaiting(ctx, X, Y, mouseX, mouseY);
            case PLAY -> drawPlay(ctx, X, Y, mouseX, mouseY, dt);
        }
        if (message != null && System.currentTimeMillis() - messageAt < 3500) {
            float mw = Gfx.width(message, 0.8f) + 20;
            Gfx.round(ctx, width / 2f - mw / 2, Y + ph - 26, mw, 16, 6, 0xF0201A1A);
            Gfx.center(ctx, message, width / 2f, Y + ph - 21.5f, 0xFFFFB0B0, 0.8f);
        }
        pumpOnline();
    }

    private void header(GuiGraphicsExtractor ctx, float X, float Y, String title, String sub, int mx, int my, Runnable back) {
        boolean hv = Gfx.in(mx, my, X + 8, Y + 8, 22, 18);
        Gfx.round(ctx, X + 8, Y + 8, 22, 18, 6, hv ? 0xFF26302A : 0xFF161D19);
        Gfx.center(ctx, "<", X + 19, Y + 13, hv ? ACCENT : 0xFFD8E0DA, 1);
        hit(X + 8, Y + 8, 22, 18, back);
        Gfx.shadowText(ctx, title, X + 38, Y + 9, 0xFFFFFFFF, 1.25f);
        if (sub != null) Gfx.text(ctx, sub, X + 38, Y + 22, 0xFF8C9A90, 0.65f);
    }

    // ------------------------------------------------------------------ menu
    private void drawMenu(GuiGraphicsExtractor ctx, float X, float Y, int mx, int my) {
        header(ctx, X, Y, "Minigames", "Fifteen games · play the computer or your Slime friends", mx, my, this::close);
        float side = Math.min(170, pw * 0.34f);
        float gx = X + 10, gy = Y + 36, gw = pw - side - 26, gh = ph - 46;
        int cols = 5, rows = (GameInfo.ALL.length + cols - 1) / cols;
        float cw = (gw - (cols - 1) * 6) / cols, ch = (gh - (rows - 1) * 6) / rows;
        for (int i = 0; i < GameInfo.ALL.length; i++) {
            GameInfo g = GameInfo.ALL[i];
            float cx = gx + (i % cols) * (cw + 6), cy = gy + (i / cols) * (ch + 6);
            boolean hv = Gfx.in(mx, my, cx, cy, cw, ch);
            if (hv && focus != g) {
                focus = g;
                net.slimeclient.util.UiSound.hover();
            }
            card(ctx, g, cx, cy, cw, ch, hv || focus == g, hv);
            hit(cx, cy, cw, ch, () -> pick(g));
        }
        drawBoard(ctx, X + pw - side - 10, Y + 36, side, ph - 46, mx, my);
    }

    private void card(GuiGraphicsExtractor ctx, GameInfo g, float x, float y, float w, float h, boolean focused, boolean hover) {
        float lift = hover ? 1.5f : 0;
        y -= lift;
        if (focused) Gfx.glow(ctx, x, y, w, h, 8, Gfx.alpha(g.color(), hover ? 0.55f : 0.3f), 8);
        Gfx.round(ctx, x, y, w, h, 8, hover ? 0xFF18201B : 0xFF121814);
        Gfx.outline(ctx, x, y, w, h, 8, 1, focused ? Gfx.alpha(g.color(), 0.8f) : 0x22FFFFFF);
        float iconH = h - 34;
        GameIcons.draw(ctx, g.id(), x + 4, y + 4, w - 8, iconH, menuTime, g.color());
        Gfx.center(ctx, g.name(), x + w / 2, y + h - 27, 0xFFFFFFFF, Math.min(0.8f, (w - 6) / Math.max(1, Gfx.width(g.name(), 1))));
        GameNet.Board b = GameNet.board(g.id());
        String line;
        int col = 0xFF8C9A90;
        if (g.versus()) line = b == null || b.wins() + b.losses() + b.draws() == 0 ? "vs CPU · vs friends" : b.wins() + "W " + b.losses() + "L " + b.draws() + "D";
        else {
            Long best = b != null && b.best() != null ? b.best() : LocalBest.get(g.id());
            line = best == null ? "No score yet" : "Best " + g.format(best);
        }
        if (b != null && b.rank() > 0) {
            line = "#" + b.rank() + " · " + line;
            col = b.rank() <= 3 ? new int[]{GOLD, SILVER, BRONZE}[b.rank() - 1] : 0xFFB0B8B3;
        }
        Gfx.center(ctx, line, x + w / 2, y + h - 15, col, Math.min(0.6f, (w - 6) / Math.max(1, Gfx.width(line, 1))));
        if (g.versus()) {
            Gfx.round(ctx, x + w - 22, y + 5, 18, 8, 4, Gfx.alpha(g.color(), 0.85f));
            Gfx.center(ctx, "VS", x + w - 13, y + 6.5f, 0xFF0B0F0D, 0.5f);
        }
    }

    private void drawBoard(GuiGraphicsExtractor ctx, float x, float y, float w, float h, int mx, int my) {
        Gfx.round(ctx, x, y, w, h, 8, 0xFF101512);
        Gfx.outline(ctx, x, y, w, h, 8, 1, 0x22FFFFFF);
        GameInfo g = focus;
        Gfx.text(ctx, "LEADERBOARD", x + 10, y + 8, 0xFF8C9A90, 0.6f);
        Gfx.text(ctx, g.name(), x + 10, y + 17, g.color(), 0.95f);
        GameNet.Board b = GameNet.board(g.id());
        float ry = y + 34;
        if (!GameNet.connected()) {
            Gfx.text(ctx, "Start the game from the", x + 10, ry, 0xFF8C9A90, 0.65f);
            Gfx.text(ctx, "Slime launcher to see it", x + 10, ry + 9, 0xFF8C9A90, 0.65f);
            ry += 26;
        } else if (b == null) {
            Gfx.text(ctx, GameNet.boardLoaded() ? "Nobody has played yet" : "Loading…", x + 10, ry, 0xFF8C9A90, 0.7f);
            ry += 20;
        } else {
            int[] medal = {GOLD, SILVER, BRONZE};
            for (int i = 0; i < 3; i++) {
                float rowY = ry + i * 19;
                Gfx.round(ctx, x + 6, rowY, w - 12, 17, 5, i < b.top().size() ? Gfx.alpha(medal[i], 0.1f) : 0x08FFFFFF);
                Gfx.circle(ctx, x + 15, rowY + 8.5f, 5.5f, i < b.top().size() ? medal[i] : 0x22FFFFFF);
                Gfx.center(ctx, String.valueOf(i + 1), x + 15.5f, rowY + 5.5f, 0xFF201A10, 0.6f);
                if (i < b.top().size()) {
                    GameNet.Entry e = b.top().get(i);
                    String sc = g.format(e.score());
                    float maxName = w - 36 - Gfx.width(sc, 0.65f);
                    String name = fit(e.name(), maxName, 0.75f);
                    Gfx.text(ctx, name, x + 25, rowY + 4.5f, e.plus() ? GOLD : 0xFFFFFFFF, 0.75f);
                    Gfx.text(ctx, sc, x + w - 10 - Gfx.width(sc, 0.65f), rowY + 5, 0xFFB0B8B3, 0.65f);
                } else Gfx.text(ctx, "—", x + 25, rowY + 4.5f, 0x55FFFFFF, 0.75f);
            }
            ry += 62;
            Gfx.rect(ctx, x + 10, ry, w - 20, 1, 0x18FFFFFF);
            ry += 6;
            if (b.rank() > 0) {
                Gfx.text(ctx, "You", x + 10, ry, 0xFF8C9A90, 0.65f);
                Gfx.text(ctx, "#" + b.rank() + " of " + b.players(), x + 10, ry + 9, ACCENT, 1);
                String sc = g.format(b.myScore());
                Gfx.text(ctx, sc, x + w - 10 - Gfx.width(sc, 0.75f), ry + 10, 0xFFFFFFFF, 0.75f);
            } else {
                Gfx.text(ctx, "You are not ranked yet", x + 10, ry, 0xFF8C9A90, 0.65f);
                Gfx.text(ctx, g.versus() ? "Win on Normal or Hard, or vs a friend" : g.id().equals("minesweeper") ? "Clear a Medium field" : "Play a round!",
                        x + 10, ry + 9, 0xFF56625A, 0.6f);
            }
            ry += 26;
        }
        // invites from friends
        List<GameNet.Invite> inv = GameNet.invites();
        float iy = Math.max(ry + 4, y + h - 10 - Math.min(3, Math.max(1, inv.size())) * 30 - 12);
        Gfx.text(ctx, "INVITES", x + 10, iy, 0xFF8C9A90, 0.6f);
        iy += 10;
        if (inv.isEmpty()) {
            Gfx.text(ctx, GameNet.connected() ? "Friends' invites show up here" : "—", x + 10, iy + 2, 0xFF56625A, 0.62f);
        }
        for (int i = 0; i < inv.size() && i < 3; i++) {
            GameNet.Invite in = inv.get(i);
            GameInfo gi = GameInfo.byId(in.game());
            float rowY = iy + i * 30;
            float pulse = 0.5f + 0.5f * (float) Math.sin(menuTime * 4);
            Gfx.round(ctx, x + 6, rowY, w - 12, 27, 6, Gfx.alpha(gi == null ? ACCENT : gi.color(), 0.08f + 0.06f * pulse));
            Gfx.text(ctx, fit(in.from(), w - 70, 0.7f), x + 11, rowY + 4, 0xFFFFFFFF, 0.7f);
            Gfx.text(ctx, gi == null ? in.game() : gi.name(), x + 11, rowY + 15, 0xFF8C9A90, 0.6f);
            float bx = x + w - 58;
            Gfx.button(ctx, "Play", bx, rowY + 6, 28, 14, mx, my, ACCENT, true);
            hit(bx, rowY + 6, 28, 14, () -> accept(in));
            Gfx.button(ctx, "x", bx + 31, rowY + 6, 15, 14, mx, my, 0xFFFF5D5D, false);
            hit(bx + 31, rowY + 6, 15, 14, () -> GameNet.answer(in.id(), false, m -> {}, e -> {}));
        }
    }

    private static String fit(String s, float max, float scale) {
        if (Gfx.width(s, scale) <= max) return s;
        while (s.length() > 1 && Gfx.width(s + "…", scale) > max) s = s.substring(0, s.length() - 1);
        return s + "…";
    }

    private void pick(GameInfo g) {
        GameSound.play(GameSound.S.SELECT);
        if (g.versus()) {
            setupGame = g;
            friendScroll = 0;
            view = View.SETUP;
            Friends.refresh();
        } else start(g.make().get(), null);
    }

    // ------------------------------------------------------------------ versus setup
    private void drawSetup(GuiGraphicsExtractor ctx, float X, float Y, int mx, int my) {
        GameInfo g = setupGame;
        header(ctx, X, Y, g.name(), g.tagline(), mx, my, () -> view = View.MENU);
        float colW = (pw - 30) / 2, cx = X + 10, cy = Y + 40;
        // against the computer
        Gfx.round(ctx, cx, cy, colW, ph - 50, 8, 0xFF101512);
        Gfx.text(ctx, "VS COMPUTER", cx + 10, cy + 8, 0xFF8C9A90, 0.6f);
        GameIcons.draw(ctx, g.id(), cx + 10, cy + 20, colW - 20, 60, menuTime, g.color());
        String[] levels = {"Easy", "Normal", "Hard"};
        String[] notes = {"Relaxed, makes mistakes", "A real game · counts for the leaderboard", "Thinks hard · counts for the leaderboard"};
        for (int i = 0; i < 3; i++) {
            float by = cy + 90 + i * 34;
            String lv = levels[i].toLowerCase();
            boolean hv = Gfx.button(ctx, levels[i], cx + 10, by, colW - 20, 18, mx, my, g.color(), i == 1);
            Gfx.text(ctx, notes[i], cx + 12, by + 21, hv ? 0xFFB0B8B3 : 0xFF56625A, 0.6f);
            hit(cx + 10, by, colW - 20, 18, () -> {
                VersusGame vg = (VersusGame) g.make().get();
                vg.level = lv;
                vg.opponent = "Computer";
                start(vg, null);
            });
        }
        // against a friend
        float fx = cx + colW + 10;
        Gfx.round(ctx, fx, cy, colW, ph - 50, 8, 0xFF101512);
        Gfx.text(ctx, "VS A FRIEND", fx + 10, cy + 8, 0xFF8C9A90, 0.6f);
        if (!Friends.connected()) {
            Gfx.text(ctx, "Start the game from the Slime", fx + 10, cy + 24, 0xFFB0B8B3, 0.7f);
            Gfx.text(ctx, "launcher to play with friends.", fx + 10, cy + 34, 0xFFB0B8B3, 0.7f);
            return;
        }
        List<Friends.Friend> fr = new ArrayList<>();
        for (Friends.Friend f : Friends.list()) if (f.mutual()) fr.add(f);
        if (fr.isEmpty()) {
            Gfx.text(ctx, Friends.loaded() ? "No friends yet." : "Loading friends…", fx + 10, cy + 24, 0xFFB0B8B3, 0.75f);
            Gfx.text(ctx, "Add them under Friends in the", fx + 10, cy + 38, 0xFF8C9A90, 0.65f);
            Gfx.text(ctx, "Slime menu (both of you).", fx + 10, cy + 47, 0xFF8C9A90, 0.65f);
            return;
        }
        int fit = (int) ((ph - 50 - 30) / 26);
        friendScroll = Math.max(0, Math.min(friendScroll, fr.size() - fit));
        for (int i = friendScroll; i < fr.size() && i < friendScroll + fit; i++) {
            Friends.Friend f = fr.get(i);
            float ry = cy + 22 + (i - friendScroll) * 26;
            Gfx.round(ctx, fx + 6, ry, colW - 12, 23, 6, 0xFF151C18);
            Gfx.circle(ctx, fx + 15, ry + 11.5f, 3, f.online() ? ACCENT : 0xFF56625A);
            Gfx.text(ctx, fit(f.name(), colW - 80, 0.8f), fx + 23, ry + 3.5f, f.plus() ? GOLD : 0xFFFFFFFF, 0.8f);
            Gfx.text(ctx, fit(f.where(), colW - 80, 0.55f), fx + 23, ry + 13.5f, 0xFF8C9A90, 0.55f);
            float bx = fx + colW - 54;
            Gfx.button(ctx, "Invite", bx, ry + 4, 42, 15, mx, my, g.color(), f.online());
            hit(bx, ry + 4, 42, 15, () -> invite(f.name(), g));
        }
    }

    private void invite(String name, GameInfo g) {
        GameSound.play(GameSound.S.SELECT);
        GameNet.invite(name, g.id(), m -> {
            match = m;
            waitingFor = name;
            setupGame = g;
            view = View.WAITING;
            nextPoll = System.currentTimeMillis() + 1200;
        }, this::say);
    }

    private void accept(GameNet.Invite in) {
        GameInfo g = GameInfo.byId(in.game());
        if (g == null) return;
        GameNet.answer(in.id(), true, m -> startOnline(g, m), this::say);
    }

    private void drawWaiting(GuiGraphicsExtractor ctx, float X, float Y, int mx, int my) {
        header(ctx, X, Y, setupGame.name(), null, mx, my, () -> {
            leaveMatch("cancelled");
            view = View.SETUP;
        });
        float cx = X + pw / 2, cy = Y + ph / 2 - 20;
        for (int i = 0; i < 8; i++) {
            double ang = menuTime * 3 + i * Math.PI / 4;
            float r = 2 + (i == (int) (menuTime * 8) % 8 ? 1.5f : 0);
            Gfx.circle(ctx, cx + (float) Math.cos(ang) * 14, cy + (float) Math.sin(ang) * 14, r, Gfx.alpha(setupGame.color(), 0.3f + i / 10f));
        }
        Gfx.center(ctx, "Waiting for " + waitingFor + " to accept…", cx, cy + 30, 0xFFFFFFFF, 1);
        Gfx.center(ctx, "They see your invite in chat and in their Minigames", cx, cy + 44, 0xFF8C9A90, 0.7f);
        Gfx.button(ctx, "Cancel", cx - 40, cy + 64, 80, 18, mx, my, 0xFFFF5D5D, false);
        hit(cx - 40, cy + 64, 80, 18, () -> {
            leaveMatch("cancelled");
            view = View.SETUP;
        });
    }

    // ------------------------------------------------------------------ playing
    private void start(Game g, GameNet.Match m) {
        game = g;
        g.host = host;
        if (g instanceof VersusGame vg && m == null && game != null) vg.mode = VersusGame.Mode.CPU;
        g.reset();
        paused = newBest = confirmLeave = false;
        endAnim = 0;
        view = View.PLAY;
        GameSound.play(GameSound.S.START);
    }

    /** For the dev test: starts a game (versus games against the computer). */
    public void devPlay(String id) {
        start(GameInfo.byId(id).make().get(), null);
    }

    private void startOnline(GameInfo g, GameNet.Match m) {
        VersusGame vg = (VersusGame) g.make().get();
        vg.mode = VersusGame.Mode.ONLINE;
        vg.me = m.you;
        vg.opponent = m.opponent;
        vg.matchId = m.id;
        match = m;
        applied = 0;
        outbox.clear();
        pendingLeave = false;
        setupGame = g;
        game = vg;
        vg.host = host;
        vg.reset();
        vg.me = m.you;
        paused = newBest = confirmLeave = false;
        endAnim = 0;
        view = View.PLAY;
        nextPoll = 0;
        GameSound.play(GameSound.S.START);
    }

    private final Game.Host host = new Game.Host() {
        @Override
        public void arcadeOver(Game g, int score) {
            boolean localRecord = LocalBest.offer(g.info().id(), score, g.info().id().equals("minesweeper"));
            newBest = localRecord && score > 0;
            GameNet.score(g.info().id(), score, record -> newBest |= record);
        }

        @Override
        public void versusOver(VersusGame g, String result) {
            GameNet.result(g.info().id(), result, g.online(), g.level, g.matchId);
            // not GameNet.leave yet: the winning move may still be in the outbox (see pumpOnline / leaveMatch)
            if (g.online()) pendingLeave = true;
        }

        @Override
        public void send(VersusGame g, String move) {
            outbox.add(move);
        }
    };

    private void drawPlay(GuiGraphicsExtractor ctx, float X, float Y, int mx, int my, float dt) {
        GameInfo info = game.info();
        String sub = game instanceof VersusGame vg ? (vg.online() ? "vs " + vg.opponent : "vs Computer · " + cap(vg.level)) : null;
        header(ctx, X, Y, info.name(), sub, mx, my, this::backFromGame);
        String sc = game.scoreText();
        if (sc != null) {
            Gfx.text(ctx, sc, X + pw - 12 - Gfx.width(sc, 1.3f), Y + 9, info.color(), 1.3f);
            Long best = bestOf(info.id());
            if (best != null) {
                String b = "Best " + info.format(best);
                Gfx.text(ctx, b, X + pw - 12 - Gfx.width(b, 0.6f), Y + 23, 0xFF8C9A90, 0.6f);
            }
        }
        float gx = X + 10, gy = Y + 34, gw = pw - 20, gh = ph - 34 - 18;
        if (!paused) game.update(dt);
        game.draw(ctx, gx, gy, gw, gh, mx - gx, my - gy);
        Gfx.center(ctx, game.help(), X + pw / 2, Y + ph - 12, 0xFF56625A, 0.62f);
        if (paused && !game.over) drawPause(ctx, gx, gy, gw, gh, mx, my);
        if (game.over) {
            endAnim = Math.min(1, endAnim + dt * 2.5f);
            if (endAnim > 0.2f || !game.fx.busy()) drawEnd(ctx, gx, gy, gw, gh, mx, my);
        }
    }

    private static String cap(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private Long bestOf(String id) {
        GameNet.Board b = GameNet.board(id);
        Long local = LocalBest.get(id);
        if (b != null && b.best() != null) return b.best();
        return local;
    }

    private void backFromGame() {
        if (game instanceof VersusGame vg && vg.online() && !game.over) {
            confirmLeave = true;
            paused = true;
            return;
        }
        view = game instanceof VersusGame ? View.SETUP : View.MENU;
        if (!(game instanceof VersusGame)) view = View.MENU;
        game = null;
        GameNet.refreshBoard();
    }

    private void drawPause(GuiGraphicsExtractor ctx, float x, float y, float w, float h, int mx, int my) {
        Gfx.round(ctx, x, y, w, h, 8, 0xB0050806);
        float cw = 180, ch = confirmLeave ? 96 : 118, cx = x + (w - cw) / 2, cy = y + (h - ch) / 2;
        Gfx.round(ctx, cx, cy, cw, ch, 10, 0xFF121814);
        Gfx.outline(ctx, cx, cy, cw, ch, 10, 1, 0x30FFFFFF);
        if (confirmLeave) {
            Gfx.center(ctx, "Leave the game?", cx + cw / 2, cy + 12, 0xFFFFFFFF, 1.1f);
            Gfx.center(ctx, "It counts as a loss", cx + cw / 2, cy + 27, 0xFF8C9A90, 0.7f);
            Gfx.button(ctx, "Keep playing", cx + 14, cy + 44, cw - 28, 18, mx, my, ACCENT, true);
            hit(cx + 14, cy + 44, cw - 28, 18, () -> {
                confirmLeave = false;
                paused = false;
            });
            Gfx.button(ctx, "Resign", cx + 14, cy + 68, cw - 28, 18, mx, my, 0xFFFF5D5D, false);
            hit(cx + 14, cy + 68, cw - 28, 18, () -> {
                VersusGame vg = (VersusGame) game;
                GameNet.result(vg.info().id(), "loss", true, vg.level, vg.matchId);
                leaveMatch("resigned");
                game = null;
                view = View.MENU;
                GameNet.refreshBoard();
            });
            return;
        }
        Gfx.center(ctx, "Paused", cx + cw / 2, cy + 12, 0xFFFFFFFF, 1.3f);
        String[] labels = {"Resume", "Restart", "Back to games"};
        Runnable[] acts = {() -> paused = false, () -> start(game, null), this::backFromGame};
        for (int i = 0; i < 3; i++) {
            Gfx.button(ctx, labels[i], cx + 14, cy + 34 + i * 26, cw - 28, 20, mx, my, game.info().color(), i == 0);
            hit(cx + 14, cy + 34 + i * 26, cw - 28, 20, acts[i]);
        }
    }

    private void drawEnd(GuiGraphicsExtractor ctx, float x, float y, float w, float h, int mx, int my) {
        float e = 1 - (1 - endAnim) * (1 - endAnim) * (1 - endAnim);
        Gfx.round(ctx, x, y, w, h, 8, Gfx.alpha(0xA0050806, e));
        GameInfo info = game.info();
        boolean versus = game instanceof VersusGame;
        float cw = 220, ch = 150, cx = x + (w - cw) / 2, cy = y + (h - ch) / 2 + (1 - e) * 20;
        Gfx.glow(ctx, cx, cy, cw, ch, 12, Gfx.alpha(info.color(), 0.45f * e), 12);
        Gfx.round(ctx, cx, cy, cw, ch, 12, Gfx.alpha(0xFF121814, e));
        Gfx.outline(ctx, cx, cy, cw, ch, 12, 1, Gfx.alpha(info.color(), 0.6f * e));
        int titleCol = game.title.startsWith("You win") || game.title.startsWith("Field") ? ACCENT : game.title.startsWith("Draw") ? 0xFFFFC94D : 0xFFFF7A7A;
        Gfx.centerShadow(ctx, game.title, cx + cw / 2, cy + 12, Gfx.alpha(titleCol, e), 1.6f);
        if (!game.subtitle.isEmpty()) Gfx.center(ctx, game.subtitle, cx + cw / 2, cy + 32, Gfx.alpha(0xFFB0B8B3, e), 0.75f);
        float ly = cy + 46;
        if (!versus) {
            String sc = game.scoreText();
            Gfx.center(ctx, sc, cx + cw / 2, ly, Gfx.alpha(0xFFFFFFFF, e), 1.6f);
            if (newBest) {
                float pulse = 0.85f + 0.15f * (float) Math.sin(menuTime * 8);
                Gfx.center(ctx, "NEW BEST!", cx + cw / 2, ly + 20, Gfx.alpha(GOLD, e), pulse);
            }
            ly += 32;
        } else ly += 6;
        GameNet.Board b = GameNet.board(info.id());
        if (b != null && b.rank() > 0) {
            String r = "Leaderboard: #" + b.rank() + " of " + b.players();
            Gfx.center(ctx, r, cx + cw / 2, ly, Gfx.alpha(b.rank() <= 3 ? GOLD : 0xFFD8E0DA, e), 0.75f);
        } else if (versus) {
            VersusGame vg = (VersusGame) game;
            Gfx.center(ctx, vg.online() || !vg.level.equals("easy") ? "" : "Easy games don't count for the leaderboard", cx + cw / 2, ly, Gfx.alpha(0xFF8C9A90, e), 0.6f);
        }
        if (e < 0.9f) return;
        float by = cy + ch - 30;
        String again = versus ? "Rematch" : "Play again";
        Gfx.button(ctx, again, cx + 12, by, cw / 2 - 16, 20, mx, my, info.color(), true);
        hit(cx + 12, by, cw / 2 - 16, 20, this::again);
        Gfx.button(ctx, "Games", cx + cw / 2 + 4, by, cw / 2 - 16, 20, mx, my, info.color(), false);
        hit(cx + cw / 2 + 4, by, cw / 2 - 16, 20, () -> {
            leaveMatch("finished");
            game = null;
            view = View.MENU;
            GameNet.refreshBoard();
        });
    }

    private void again() {
        if (game instanceof VersusGame vg) {
            if (vg.online()) {
                String who = vg.opponent;
                leaveMatch("finished");
                invite(who, vg.info());
                return;
            }
            vg.cpuStarts = !vg.cpuStarts;
        }
        start(game, null);
    }

    // ------------------------------------------------------------------ online sync
    private void pumpOnline() {
        if (match == null) return;
        long now = System.currentTimeMillis();
        if (view == View.WAITING) {
            if (polling || now < nextPoll) return;
            polling = true;
            GameNet.poll(match.id, 0, m -> {
                polling = false;
                nextPoll = System.currentTimeMillis() + 1500;
                if (view != View.WAITING) return;
                if (m.state.equals("active")) startOnline(setupGame, m);
                else if (m.state.equals("over")) {
                    say(waitingFor + (("declined".equals(m.overReason)) ? " declined" : " is not coming"));
                    match = null;
                    view = View.SETUP;
                }
            }, err -> {
                polling = false;
                nextPoll = System.currentTimeMillis() + 3000;
                if (view == View.WAITING) {
                    say(waitingFor + " did not answer in time");
                    match = null;
                    view = View.SETUP;
                }
            });
            return;
        }
        if (view != View.PLAY || !(game instanceof VersusGame vg) || !vg.online()) return;
        if (!outbox.isEmpty() && !sending && !polling) {
            sending = true;
            String mv = outbox.get(0);
            GameNet.Match sentFor = match;
            GameNet.move(match.id, applied, mv, m -> {
                sending = false;
                if (match != sentFor) return;
                if (!outbox.isEmpty()) outbox.remove(0);
                applied = m.total;
                if (outbox.isEmpty() && pendingLeave && game != null && game.over) {
                    pendingLeave = false;
                    GameNet.leave(sentFor.id, "finished");
                }
            }, err -> {
                sending = false;
                if (err.contains("sync")) nextPoll = 0; // their move came first: fetch it, then try again
                else if (err.contains("over")) {
                    outbox.clear();
                    vg.opponentGone("left");
                } else nextPoll = System.currentTimeMillis() + 1500;
            });
            return;
        }
        if (polling || sending || now < nextPoll || game.over && outbox.isEmpty() && vg.opponentLeft) return;
        polling = true;
        GameNet.poll(match.id, applied, m -> {
            polling = false;
            nextPoll = System.currentTimeMillis() + 650;
            if (game != vg) return;
            for (int i = 0; i < m.moves.size(); i++) {
                applied++;
                if (m.by.get(i) != vg.me) {
                    try {
                        vg.remote(m.moves.get(i));
                    } catch (Exception ex) {
                        net.slimeclient.SlimeClient.LOG.warn("Bad move from {}: {}", vg.opponent, m.moves.get(i));
                    }
                }
            }
            if (m.state.equals("over") && m.overBy != vg.me && !vg.over) {
                if ("resigned".equals(m.overReason) || "cancelled".equals(m.overReason)) vg.opponentGone(m.overReason);
                // an older client closed the match before its last move arrived: end cleanly instead of waiting forever
                else vg.endedRemotely(vg.opponent + " ended the game");
            }
        }, err -> {
            polling = false;
            nextPoll = System.currentTimeMillis() + 2000;
            if (err.contains("over") && !vg.over) vg.opponentGone("left");
        });
    }

    private void leaveMatch(String reason) {
        if (match != null) {
            if (game == null || !game.over) GameNet.leave(match.id, reason);
            // the game is over but its last move has not gone out yet: send it, then close the match
            else if (pendingLeave) GameNet.flushAndLeave(match.id, applied, new ArrayList<>(outbox));
        }
        pendingLeave = false;
        match = null;
        outbox.clear();
    }

    // ------------------------------------------------------------------ input
    private float gameX() {
        return px + 10;
    }

    private float gameY() {
        return py + 34;
    }

    @Override
    protected boolean click(double mx, double my, int button) {
        for (int i = hitAreas.size() - 1; i >= 0; i--) {
            float[] r = hitAreas.get(i);
            if (Gfx.in((float) mx, (float) my, r[0], r[1], r[2], r[3])) {
                if (view != View.PLAY) GameSound.play(GameSound.S.TICK, 1.4f, 0.5f);
                hitActions.get(i).run();
                return true;
            }
        }
        if (view == View.PLAY && game != null && !paused && !game.over) {
            return game.mouseDown((float) mx - gameX(), (float) my - gameY(), button);
        }
        return false;
    }

    @Override
    protected boolean release(double mx, double my, int button) {
        if (view == View.PLAY && game != null && !paused) game.mouseUp((float) mx - gameX(), (float) my - gameY(), button);
        return false;
    }

    @Override
    protected boolean scroll(double mx, double my, double amount) {
        if (view == View.SETUP) {
            friendScroll += amount > 0 ? -1 : 1;
            return true;
        }
        return false;
    }

    @Override
    protected boolean key(int key, int mods) {
        if (key == Game.ESC) {
            if (view == View.PLAY && game != null) {
                if (game.over) {
                    game = null;
                    view = View.MENU;
                } else if (!game.pausable()) {
                    confirmLeave = !confirmLeave;
                    paused = confirmLeave;
                } else paused = !paused;
                GameSound.play(GameSound.S.TICK);
                return true;
            }
            if (view == View.SETUP || view == View.WAITING) {
                leaveMatch("cancelled");
                view = View.MENU;
                return true;
            }
            close();
            return true;
        }
        if (view == View.PLAY && game != null) {
            if (key == Game.P && game.pausable() && !game.over) {
                paused = !paused;
                return true;
            }
            if (key == Game.R && game.over) {
                again();
                return true;
            }
            if (game.over && (key == Game.SPACE || key == Game.ENTER) && endAnim >= 1) {
                again();
                return true;
            }
            if (!paused && !game.over) return game.keyDown(key) || true;
            return true;
        }
        return false;
    }

    @Override
    protected boolean keyUp(int key, int mods) {
        if (view == View.PLAY && game != null) game.keyUp(key);
        return false;
    }

    /** Best scores kept on this computer too, for playing without the Slime server. */
    static final class LocalBest {
        private static final java.nio.file.Path FILE = net.slimeclient.platform.Platform.configDir().resolve("slimeclient-games.json");
        private static final java.util.Map<String, Long> BEST = new java.util.HashMap<>();
        private static boolean loaded;

        static void load() {
            if (loaded) return;
            loaded = true;
            try {
                if (!java.nio.file.Files.exists(FILE)) return;
                com.google.gson.JsonObject o = com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(FILE)).getAsJsonObject();
                for (String k : o.keySet()) BEST.put(k, o.get(k).getAsLong());
            } catch (Exception ignored) {
            }
        }

        static Long get(String id) {
            return BEST.get(id);
        }

        static boolean offer(String id, long score, boolean lower) {
            Long b = BEST.get(id);
            if (b != null && (lower ? score >= b : score <= b)) return false;
            if (!lower && score <= 0) return false;
            BEST.put(id, score);
            com.google.gson.JsonObject o = new com.google.gson.JsonObject();
            BEST.forEach(o::addProperty);
            try {
                java.nio.file.Files.writeString(FILE, o.toString());
            } catch (Exception ignored) {
            }
            return true;
        }
    }
}
