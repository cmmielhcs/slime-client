package net.slimeclient.net;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.slimeclient.util.McCompat;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Parties in game: up to 8 friends who play together. Invites, members and where they are, the leader's "warp" (everyone
 * gets asked to join the leader's server) and the party chat. Polls the Slime server every few seconds while you are in
 * a party or have an invite; the same code on every Minecraft version.
 */
public final class Party {
    private Party() {}

    public record Member(String name, String uuid, boolean leader, String where) {}

    public record Invite(String id, String from, int size) {}

    public record Line(String from, String text, boolean system, long at) {}

    public record Warp(String id, String server, String by, long at) {}

    public static volatile boolean inParty, isLeader;
    public static volatile String leader = "";
    public static volatile List<Member> members = List.of();
    public static volatile List<String> pending = List.of();
    public static volatile List<Invite> invites = List.of();
    public static volatile List<Line> chat = List.of();
    public static volatile Warp warp;
    /** A warp that has not been answered yet (the HUD and the Party screen offer to join). */
    public static volatile Warp offer;

    private static long lastPoll, lastChatAt = -1, emoteUntil;
    private static int seenEmote = -1;
    private static boolean polling;
    private static final Set<String> seenInvites = new HashSet<>();
    private static String seenWarp;

    public static void tick(Minecraft mc) {
        if (!SlimeNet.configured()) return;
        long now = System.currentTimeMillis();
        // fast while something is going on, slow otherwise (an invite still shows within half a minute)
        long every = inParty || !invites.isEmpty() || McCompat.screen() instanceof net.slimeclient.gui.PartyScreen ? 6000 : 25000;
        if (inParty && mc.player != null) every = 3000; // in a world: quick enough to join a party emote in step
        if (polling || now - lastPoll < every) return;
        poll();
    }

    public static void poll() {
        if (!SlimeNet.configured() || polling) return;
        polling = true;
        lastPoll = System.currentTimeMillis();
        SlimeNet.get("/api/party").whenComplete((el, err) -> {
            polling = false;
            if (err == null) read(el);
        });
    }

    static void read(JsonElement el) {
        if (el == null || !el.isJsonObject()) return;
        JsonObject o = el.getAsJsonObject();
        List<Invite> inv = new ArrayList<>();
        if (o.has("invites")) for (JsonElement e : o.getAsJsonArray("invites")) {
            JsonObject j = e.getAsJsonObject();
            Invite i = new Invite(Rewards.s(j, "id"), Rewards.s(j, "from"), Rewards.i(j, "size"));
            inv.add(i);
            if (seenInvites.add(i.id())) {
                McCompat.toast(3, "§a✉ Party invite from " + i.from(), "Slime menu → Party to join");
                McCompat.chat("§a[Party] §f" + i.from() + " §7invited you to their party – open the Slime menu (Right Shift) → §aParty§7 to join.");
            }
        }
        invites = inv;
        JsonObject p = o.has("party") && o.get("party").isJsonObject() ? o.getAsJsonObject("party") : null;
        if (p == null) {
            inParty = false;
            isLeader = false;
            members = List.of();
            pending = List.of();
            chat = List.of();
            warp = null;
            offer = null;
            return;
        }
        boolean was = inParty;
        inParty = true;
        isLeader = p.has("isLeader") && p.get("isLeader").getAsBoolean();
        leader = Rewards.s(p, "leader");
        List<Member> ms = new ArrayList<>();
        for (JsonElement e : p.getAsJsonArray("members")) {
            JsonObject m = e.getAsJsonObject();
            JsonObject act = m.has("activity") && m.get("activity").isJsonObject() ? m.getAsJsonObject("activity") : null;
            String state = Rewards.s(act, "state"), server = Rewards.s(act, "server");
            String where = state == null || "offline".equals(state) ? "Offline" : "server".equals(state) ? (server == null ? "On a server" : server)
                    : "singleplayer".equals(state) ? "Singleplayer" : "game".equals(state) || "menu".equals(state) ? "In the menus" : "In the launcher";
            ms.add(new Member(Rewards.s(m, "name"), Rewards.s(m, "uuid"), m.has("leader") && m.get("leader").getAsBoolean(), where));
        }
        members = ms;
        List<String> pend = new ArrayList<>();
        if (p.has("pending")) for (JsonElement e : p.getAsJsonArray("pending")) pend.add(e.getAsString());
        pending = pend;
        List<Line> lines = new ArrayList<>();
        long newest = lastChatAt;
        if (p.has("chat")) for (JsonElement e : p.getAsJsonArray("chat")) {
            JsonObject c = e.getAsJsonObject();
            Line l = new Line(Rewards.s(c, "from"), Rewards.s(c, "text"), c.has("system") && c.get("system").getAsBoolean(), c.has("at") ? c.get("at").getAsLong() : 0);
            lines.add(l);
            // new lines go to your chat too (not your own, not the first load)
            if (lastChatAt >= 0 && l.at() > lastChatAt && !McCompat.playerName().equalsIgnoreCase(l.from() == null ? "" : l.from())) {
                McCompat.chat(l.system() ? "§a[Party] §7" + l.text() : "§a[Party] §f" + l.from() + "§7: §f" + l.text());
            }
            newest = Math.max(newest, l.at());
        }
        lastChatAt = Math.max(newest, 0);
        chat = lines;
        // 2.19: a party emote – the server only sends it to members who own that emote
        JsonObject em = p.has("emote") && p.get("emote").isJsonObject() ? p.getAsJsonObject("emote") : null;
        if (em != null) {
            int seq = Rewards.i(em, "seq");
            boolean first = seenEmote < 0 && !was;
            if (seq != seenEmote) {
                seenEmote = seq;
                net.slimeclient.emote.Emote e = net.slimeclient.emote.Emote.byKey(Rewards.s(em, "id"));
                long age = em.has("age") ? em.get("age").getAsLong() : 0;
                String from = Rewards.s(em, "from");
                long got = System.currentTimeMillis();
                if (!first && e != null) Rewards.back(() -> {
                    if (!e.owned()) return;
                    net.slimeclient.emote.Emotes.partyPlay(e, age + (System.currentTimeMillis() - got));
                    McCompat.chat("§a[Party] §f" + from + " §7started §a" + e.title + "§7 – you join in!");
                });
            }
        } else if (seenEmote < 0) seenEmote = 0;
        JsonObject w =p.has("warp") && p.get("warp").isJsonObject() ? p.getAsJsonObject("warp") : null;
        warp = w == null ? null : new Warp(Rewards.s(w, "id"), Rewards.s(w, "server"), Rewards.s(w, "by"), w.has("at") ? w.get("at").getAsLong() : 0);
        if (warp != null && !warp.id().equals(seenWarp)) {
            boolean first = seenWarp == null && !was;
            seenWarp = warp.id();
            // a warp from the last few minutes, not your own and not on the server you are already on
            if (!first && !isLeader && System.currentTimeMillis() - warp.at() < 180_000 && !onServer(warp.server())) {
                offer = warp;
                McCompat.toast(3, "§a➜ " + warp.by() + " warps the party", "to " + warp.server() + " · Slime menu → Party → Join");
                McCompat.chat("§a[Party] §f" + warp.by() + " §7is taking the party to §a" + warp.server() + "§7 – open the Slime menu → Party → §aJoin§7.");
            }
        }
    }

    private static boolean onServer(String host) {
        Minecraft mc = Minecraft.getInstance();
        var s = mc.getCurrentServer();
        return s != null && host != null && s.ip.equalsIgnoreCase(host);
    }

    /** Follow the leader's warp: connect to that server. */
    public static void acceptWarp(Minecraft mc) {
        Warp w = offer != null ? offer : warp;
        offer = null;
        if (w != null) FriendWorlds.connectTo(mc, w.server(), w.server());
    }

    // ------------------------------------------------------------------ actions
    private static void act(String path, JsonObject body, Consumer<String> done) {
        SlimeNet.post(path, body).whenComplete((el, err) -> {
            if (err == null) read(el);
            Rewards.back(() -> done.accept(err == null ? null : SlimeNet.errorText(err)));
        });
    }

    private static JsonObject one(String k, String v) {
        JsonObject b = new JsonObject();
        b.addProperty(k, v);
        return b;
    }

    public static void invite(String name, Consumer<String> done) {
        act("/api/party/invite", one("name", name), done);
    }

    public static void accept(Invite i, Consumer<String> done) {
        act("/api/party/accept", one("id", i.id()), done);
    }

    public static void decline(Invite i, Consumer<String> done) {
        act("/api/party/decline", one("id", i.id()), done);
    }

    public static void leave(Consumer<String> done) {
        act("/api/party/leave", new JsonObject(), done);
    }

    public static void kick(String name, Consumer<String> done) {
        act("/api/party/kick", one("name", name), done);
    }

    public static void promote(String name, Consumer<String> done) {
        act("/api/party/promote", one("name", name), done);
    }

    /** Leader: take everyone to the server you are on. */
    public static void warpHere(Consumer<String> done) {
        var s = Minecraft.getInstance().getCurrentServer();
        if (s == null || Minecraft.getInstance().hasSingleplayerServer()) {
            done.accept("Join a server first – then warp the party there.");
            return;
        }
        act("/api/party/warp", one("server", s.ip), done);
    }

    /** 2.19: you started an emote – party members who own it do it with you. */
    public static void emote(String key) {
        if (!inParty || !SlimeNet.configured() || System.currentTimeMillis() < emoteUntil) return;
        emoteUntil = System.currentTimeMillis() + 1500;
        SlimeNet.post("/api/party/emote", one("id", key)).whenComplete((el, err) -> {
            if (err != null || el == null || !el.isJsonObject()) return;
            JsonObject o = el.getAsJsonObject();
            if (o.has("party") && o.get("party").isJsonObject() && o.getAsJsonObject("party").has("emote")) {
                // remember our own emote's number so it is not played back to us
                JsonElement pe = o.getAsJsonObject("party").get("emote");
                if (pe.isJsonObject()) seenEmote = Rewards.i(pe.getAsJsonObject(), "seq");
            }
            java.util.List<String> names = new ArrayList<>();
            if (o.has("synced")) for (JsonElement e : o.getAsJsonArray("synced")) names.add(e.getAsString());
            if (!names.isEmpty()) Rewards.back(() -> McCompat.chat("§a[Party] §7" + String.join(", ", names) + (names.size() == 1 ? " joins" : " join") + " your emote!"));
        });
    }

    public static void say(String text, Consumer<String> done) {
        act("/api/party/chat", one("text", text), done);
    }
}
