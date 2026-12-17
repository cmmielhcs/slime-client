package net.slimeclient.net;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.slimeclient.games.GameInfo;
import net.slimeclient.games.GameSound;
import net.slimeclient.module.ModuleManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/** The minigames' side of the Slime server: leaderboard, scores, invites and the moves of games against friends. */
public final class GameNet {
    private GameNet() {}

    public record Entry(String name, long score, boolean plus) {}

    public record Board(List<Entry> top, int rank, long myScore, int players, int wins, int losses, int draws, Long best) {}

    public record Invite(String id, String game, String from) {}

    public static final class Match {
        public String id, game, opponent, state, overReason;
        public int you, total, overBy;
        public final List<String> moves = new ArrayList<>();
        public final List<Integer> by = new ArrayList<>();
    }

    private static volatile Map<String, Board> boards = Map.of();
    private static volatile boolean boardLoaded;
    private static volatile List<Invite> invites = List.of();
    private static final Set<String> announced = new HashSet<>();
    private static long lastInbox, lastBoard;
    private static boolean inboxBusy;
    /** The Minigames screen is open (polls more often). */
    public static boolean screenOpen;

    public static boolean connected() {
        return SlimeNet.configured();
    }

    public static Board board(String game) {
        return boards.get(game);
    }

    public static boolean boardLoaded() {
        return boardLoaded;
    }

    public static List<Invite> invites() {
        return invites;
    }

    public static void refreshBoard() {
        if (!connected()) return;
        lastBoard = System.currentTimeMillis();
        SlimeNet.get("/api/games/board").thenAccept(GameNet::readBoard);
    }

    private static void readBoard(JsonElement el) {
        if (el == null || !el.isJsonObject() || !el.getAsJsonObject().has("games")) return;
        Map<String, Board> out = new HashMap<>();
        JsonObject games = el.getAsJsonObject().getAsJsonObject("games");
        for (String g : games.keySet()) {
            JsonObject o = games.getAsJsonObject(g);
            List<Entry> top = new ArrayList<>();
            for (JsonElement t : o.getAsJsonArray("top")) {
                JsonObject e = t.getAsJsonObject();
                top.add(new Entry(e.get("name").getAsString(), e.get("score").getAsLong(), e.has("plus") && e.get("plus").getAsBoolean()));
            }
            JsonObject me = o.has("me") && o.get("me").isJsonObject() ? o.getAsJsonObject("me") : null;
            out.put(g, new Board(top, me == null ? 0 : me.get("rank").getAsInt(), me == null ? 0 : me.get("score").getAsLong(),
                    o.has("players") ? o.get("players").getAsInt() : 0, num(o, "wins"), num(o, "losses"), num(o, "draws"),
                    o.has("best") && !o.get("best").isJsonNull() ? o.get("best").getAsLong() : null));
        }
        boards = out;
        boardLoaded = true;
    }

    private static int num(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsInt() : 0;
    }

    /** An arcade score; {@code done} gets whether it is a new best (on the render thread). */
    public static void score(String game, int score, Consumer<Boolean> done) {
        if (!connected()) return;
        JsonObject body = new JsonObject();
        body.addProperty("game", game);
        body.addProperty("score", score);
        SlimeNet.post("/api/games/score", body).thenAccept(o -> {
            JsonObject r = o.getAsJsonObject();
            readBoard(r);
            boolean record = r.has("record") && r.get("record").getAsBoolean();
            Minecraft.getInstance().execute(() -> done.accept(record));
        });
    }

    public static void result(String game, String result, boolean friend, String level, String match) {
        if (!connected()) return;
        JsonObject body = new JsonObject();
        body.addProperty("game", game);
        body.addProperty("result", result);
        body.addProperty("vs", friend ? "friend" : "cpu");
        body.addProperty("level", level);
        if (match != null) body.addProperty("match", match);
        SlimeNet.post("/api/games/result", body).thenAccept(GameNet::readBoard);
    }

    // ------------------------------------------------------------------ games against friends
    public static void invite(String to, String game, Consumer<Match> ok, Consumer<String> fail) {
        JsonObject body = new JsonObject();
        body.addProperty("to", to);
        body.addProperty("game", game);
        call(SlimeNet.post("/api/games/invite", body), ok, fail);
    }

    public static void answer(String id, boolean accept, Consumer<Match> ok, Consumer<String> fail) {
        JsonObject body = new JsonObject();
        body.addProperty("id", id);
        body.addProperty("accept", accept);
        List<Invite> left = new ArrayList<>(invites);
        left.removeIf(i -> i.id().equals(id));
        invites = left;
        call(SlimeNet.post("/api/games/answer", body), ok, fail);
    }

    public static void poll(String id, int since, Consumer<Match> ok, Consumer<String> fail) {
        call(SlimeNet.get("/api/games/match?id=" + id + "&since=" + since), ok, fail);
    }

    public static void move(String id, int n, String move, Consumer<Match> ok, Consumer<String> fail) {
        JsonObject body = new JsonObject();
        body.addProperty("id", id);
        body.addProperty("n", n);
        body.addProperty("move", move);
        call(SlimeNet.post("/api/games/move", body), ok, fail);
    }

    public static void leave(String id, String reason) {
        if (id == null || !connected()) return;
        JsonObject body = new JsonObject();
        body.addProperty("id", id);
        body.addProperty("reason", reason);
        SlimeNet.post("/api/games/leave", body);
    }

    /** Sends the last moves of a finished game one after the other, then closes the match. */
    public static void flushAndLeave(String id, int n, List<String> moves) {
        if (id == null) return;
        if (moves.isEmpty()) {
            leave(id, "finished");
            return;
        }
        String mv = moves.remove(0);
        move(id, n, mv, m -> flushAndLeave(id, m.total, moves), err -> leave(id, "finished"));
    }

    private static void call(java.util.concurrent.CompletableFuture<JsonElement> f, Consumer<Match> ok, Consumer<String> fail) {
        f.whenComplete((el, err) -> Minecraft.getInstance().execute(() -> {
            if (err != null) {
                fail.accept(SlimeNet.errorText(err));
                return;
            }
            Match m;
            try {
                m = match(el.getAsJsonObject());
            } catch (RuntimeException e) {
                fail.accept("Bad answer from the Slime server");
                return;
            }
            ok.accept(m);
        }));
    }

    private static Match match(JsonObject o) {
        Match m = new Match();
        m.id = o.get("id").getAsString();
        m.game = o.get("game").getAsString();
        m.opponent = o.get("opponent").getAsString();
        m.state = o.get("state").getAsString();
        m.you = o.get("you").getAsInt();
        m.total = o.get("total").getAsInt();
        for (JsonElement e : o.getAsJsonArray("moves")) {
            JsonObject mv = e.getAsJsonObject();
            m.moves.add(mv.get("m").getAsString());
            m.by.add(mv.get("by").getAsInt());
        }
        if (o.has("over") && o.get("over").isJsonObject()) {
            m.overReason = o.getAsJsonObject("over").get("reason").getAsString();
            m.overBy = o.getAsJsonObject("over").get("by").getAsInt();
        }
        return m;
    }

    // ------------------------------------------------------------------ inbox
    /** Every tick: looks for new invites (every 3 s with the Minigames open, otherwise every 12 s) and tells you in chat. */
    public static void tick(Minecraft mc) {
        if (!connected() || inboxBusy) return;
        long now = System.currentTimeMillis();
        if (screenOpen && now - lastBoard > 30_000) refreshBoard();
        boolean notify = ModuleManager.MINIGAMES == null || ModuleManager.MINIGAMES.invites.on();
        if (!screenOpen && !notify) return;
        if (now - lastInbox < (screenOpen ? 3_000 : 12_000)) return;
        lastInbox = now;
        inboxBusy = true;
        SlimeNet.get("/api/games/inbox").whenComplete((el, err) -> {
            inboxBusy = false;
            if (err != null || el == null || !el.isJsonObject()) return;
            List<Invite> list = new ArrayList<>();
            for (JsonElement e : el.getAsJsonObject().getAsJsonArray("invites")) {
                JsonObject o = e.getAsJsonObject();
                list.add(new Invite(o.get("id").getAsString(), o.get("game").getAsString(), o.get("from").getAsString()));
            }
            invites = list;
            mc.execute(() -> {
                for (Invite i : list) {
                    if (!announced.add(i.id())) continue;
                    GameSound.play(GameSound.S.INVITE);
                    if (!screenOpen && mc.player != null) {
                        GameInfo g = GameInfo.byId(i.game());
                        Component msg = Component.literal("§a✦ §f" + i.from() + " §7invites you to §a" + (g == null ? i.game() : g.name())
                                + "§7 – open §fMinigames§7 in the Slime menu (Right Shift) to play");
                        mc.player.displayClientMessage(msg, false);
                    }
                }
            });
        });
    }
}
