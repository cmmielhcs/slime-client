package net.slimeclient.net;

import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.slimeclient.gui.TournamentShow;

import java.util.Locale;
import java.util.function.Consumer;

/** 2.42: the one tournament the owner pushed to everybody's start screen (launcher: tournament.js, server: community.js). */
public final class TournamentFeed {
    private TournamentFeed() {}

    public record Tournament(String id, String title, String server, String mc, String prize, long startsAt, boolean live, boolean ended,
                             int players, int maxPlayers, boolean joined, boolean canJoin, String discord, double boost) {
        public boolean started() {
            return !ended && (live || startsAt > 0 && now() >= startsAt);
        }

        /** "02:14:09", or "2d 04h 10m" when it is further away. */
        public String countdown() {
            long s = Math.max(0, (startsAt - now() + 999) / 1000), d = s / 86400, h = s % 86400 / 3600, m = s % 3600 / 60;
            return d > 0 ? String.format(Locale.ROOT, "%dd %02dh %02dm", d, h, m) : String.format(Locale.ROOT, "%02d:%02d:%02d", h, m, s % 60);
        }

        /** "2x SP", or empty without a boost. */
        public String boostText() {
            return boost <= 1 ? "" : (boost == Math.rint(boost) ? String.valueOf((int) boost) : String.valueOf(boost)) + "x SP";
        }
    }

    /** Null: nothing to show. */
    public static volatile Tournament current;
    private static volatile long skew;
    private static volatile boolean busy;
    private static long last;
    private static String shown = "";
    private static boolean dev;

    /** The server's clock, so the countdown is right on a PC whose clock is wrong. */
    private static long now() {
        return System.currentTimeMillis() + skew;
    }

    /** Every client tick. The menu asks every 45 s, a player on the tournament's server every 20 s, everybody else rarely. */
    public static void tick() {
        long t = System.currentTimeMillis();
        if (dev || busy || !SlimeNet.configured()) return;
        Minecraft mc = Minecraft.getInstance();
        Tournament c = current;
        long every = mc.level == null ? 45_000 : c != null && !c.ended() && onServer(mc, c) ? 20_000 : 180_000;
        if (t - last < every) return;
        last = t;
        busy = true;
        SlimeNet.get("/api/tournaments/featured").whenComplete((el, err) -> {
            busy = false;
            if (err != null) return; // offline or an older server: keep what is there
            try {
                JsonObject o = el.getAsJsonObject();
                skew = o.get("now").getAsLong() - System.currentTimeMillis();
                JsonObject to = o.get("tournament").isJsonNull() ? null : o.getAsJsonObject("tournament");
                current = to == null ? null : parse(to);
                if (to != null && to.has("show") && !shown.equals(str(to, "id"))) {
                    shown = str(to, "id");
                    JsonObject s = to.getAsJsonObject("show");
                    int place = s.get("place").getAsInt();
                    String title = str(to, "title"), prize = str(s, "prize"), id = shown;
                    mc.execute(() -> TournamentShow.start(place, title, prize, () -> {
                        JsonObject b = new JsonObject();
                        b.addProperty("id", id);
                        SlimeNet.post("/api/tournaments/shown", b);
                    }));
                }
            } catch (RuntimeException ignored) {
                // an answer this version does not know
            }
        });
    }

    private static boolean onServer(Minecraft mc, Tournament t) {
        var s = mc.getCurrentServer();
        return s != null && s.ip != null && host(s.ip).equals(host(t.server()));
    }

    private static String host(String a) {
        String h = a.trim().toLowerCase(Locale.ROOT);
        return h.endsWith(":25565") ? h.substring(0, h.length() - 6) : h;
    }

    public static void signUp(Tournament t, Consumer<String> done) {
        JsonObject b = new JsonObject();
        b.addProperty("id", t.id());
        SlimeNet.post("/api/tournaments/join", b).whenComplete((el, err) -> {
            last = 0;
            done.accept(err == null ? "You are signed up!" : SlimeNet.errorText(err));
        });
    }

    /** The tournament's Discord server in the browser – invite links only. */
    public static boolean openDiscord(Tournament t) {
        String url = t.discord();
        if (!url.matches("https://discord\\.gg/[\\w-]{2,40}")) return false;
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        try {
            if (os.contains("win")) new ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", url).start();
            else if (os.contains("mac")) new ProcessBuilder("open", url).start();
            else new ProcessBuilder("xdg-open", url).start();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static Tournament parse(JsonObject o) {
        return new Tournament(str(o, "id"), str(o, "title"), str(o, "server"), str(o, "mc"), str(o, "prize"),
                o.get("startsAt").isJsonNull() ? 0 : o.get("startsAt").getAsLong(), bool(o, "live"), bool(o, "ended"),
                o.get("players").getAsInt(), o.get("maxPlayers").getAsInt(), bool(o, "joined"), bool(o, "canJoin"), str(o, "discord"),
                o.has("boost") ? o.get("boost").getAsDouble() : 1);
    }

    private static boolean bool(JsonObject o, String k) {
        return o.has(k) && o.get(k).getAsBoolean();
    }

    private static String str(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : "";
    }

    /** dev (-Phometest) */
    public static void dev(boolean live, boolean ended) {
        dev = true;
        current = new Tournament("dev", "Slime Cup #1", System.getProperty("slimeclient.tourserver", "127.0.0.1:25599"), "", "2,000 SP",
                System.currentTimeMillis() + 8_049_000, live, ended, 12, 16, false, true, "https://discord.gg/slimecup", 2);
    }
}
