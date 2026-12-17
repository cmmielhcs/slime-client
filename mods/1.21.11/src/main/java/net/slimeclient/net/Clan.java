package net.slimeclient.net;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.slimeclient.util.McCompat;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * 2.35: your clan in game – the clan chat (new lines also go to the Minecraft chat), the pinned message, the clan
 * level and the Clan Wars running now with their score. Polls the Slime server every few seconds while you are in a
 * clan; the same code on every Minecraft version.
 */
public final class Clan {
    private Clan() {}

    public record Line(String id, String name, String role, String text, boolean system, long at) {}

    public record War(String kind, String cat, long end, String meTag, int meColor, String meScore, double me,
                      String themTag, int themColor, String themScore, double them) {}

    public static volatile boolean known, inClan;
    public static volatile String tag = "", name = "", role = "member", motd = "";
    public static volatile int color = 0xFF7CFF6B, level = 1, online, members, boost;
    public static volatile List<Line> chat = List.of();
    public static volatile List<War> wars = List.of();

    private static long lastPoll, lastAt;
    /** your name as the Slime server knows it (learned from your own chat lines) */
    private static volatile String myName;
    private static boolean polling, first = true;

    public static void tick(Minecraft mc) {
        if (!SlimeNet.configured()) return;
        long now = System.currentTimeMillis();
        long every = !inClan ? 60000 : McCompat.screen() instanceof net.slimeclient.gui.ClanScreen ? 2500 : 6000;
        if (polling || now - lastPoll < every) return;
        poll();
    }

    public static void poll() {
        if (!SlimeNet.configured() || polling) return;
        polling = true;
        lastPoll = System.currentTimeMillis();
        SlimeNet.get("/api/clan/chat").whenComplete((el, err) -> {
            polling = false;
            if (err == null) read(el);
        });
    }

    private static int hex(String s, int def) {
        try {
            return s != null && s.startsWith("#") && s.length() == 7 ? 0xFF000000 | Integer.parseInt(s.substring(1), 16) : def;
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static double num(JsonObject o, String k) {
        return o != null && o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsDouble() : 0;
    }

    static void read(JsonElement el) {
        if (el == null || !el.isJsonObject()) return;
        JsonObject o = el.getAsJsonObject();
        known = true;
        if (o.has("none") || !o.has("tag")) {
            inClan = false;
            chat = List.of();
            wars = List.of();
            return;
        }
        inClan = true;
        tag = Rewards.s(o, "tag");
        name = Rewards.s(o, "name");
        role = Rewards.s(o, "role");
        motd = o.has("motd") ? Rewards.s(o, "motd") : "";
        color = hex(Rewards.s(o, "color"), 0xFF7CFF6B);
        level = Rewards.i(o, "level");
        online = Rewards.i(o, "online");
        members = Rewards.i(o, "members");
        boost = Rewards.i(o, "boost");
        List<Line> lines = new ArrayList<>();
        if (o.has("chat")) for (JsonElement e : o.getAsJsonArray("chat")) {
            JsonObject c = e.getAsJsonObject();
            lines.add(new Line(Rewards.s(c, "id"), Rewards.s(c, "name"), Rewards.s(c, "role"), Rewards.s(c, "text"),
                    c.has("sys") && c.get("sys").getAsBoolean(), c.has("at") ? c.get("at").getAsLong() : 0));
        }
        // new lines go to your chat too (not your own, not the first load)
        if (!first && !lines.isEmpty()) {
            String me = McCompat.playerName();
            for (Line l : lines) {
                if (l.at() <= lastAt) continue;
                String n = l.name() == null ? "" : l.name();
                if (!l.system() && (me.equalsIgnoreCase(n) || n.equalsIgnoreCase(myName))) continue;
                McCompat.chat(l.system() ? "§b[" + tag + "] §7" + l.text()
                        : "§b[" + tag + "] " + ("leader".equals(l.role()) ? "§6" : "mod".equals(l.role()) ? "§9" : "§f") + l.name() + "§7: §f" + l.text());
            }
        }
        first = false;
        for (Line l : lines) lastAt = Math.max(lastAt, l.at());
        chat = lines;
        List<War> ws = new ArrayList<>();
        if (o.has("wars")) for (JsonElement e : o.getAsJsonArray("wars")) {
            JsonObject w = e.getAsJsonObject();
            JsonObject me = w.getAsJsonObject("me"), them = w.getAsJsonObject("them");
            ws.add(new War(Rewards.s(w, "kind"), Rewards.s(w, "catName"), w.has("end") && !w.get("end").isJsonNull() ? w.get("end").getAsLong() : 0,
                    Rewards.s(me, "tag"), hex(Rewards.s(me, "color"), 0xFF7CFF6B), Rewards.s(me, "scoreText"), num(me, "score"),
                    Rewards.s(them, "tag"), hex(Rewards.s(them, "color"), 0xFFFF5D5D), Rewards.s(them, "scoreText"), num(them, "score")));
        }
        wars = ws;
    }

    public static boolean manages() {
        return "leader".equals(role) || "mod".equals(role);
    }

    public static void say(String text, Consumer<String> done) {
        JsonObject b = new JsonObject();
        b.addProperty("text", text);
        SlimeNet.post("/api/clan/chat", b).whenComplete((el, err) -> {
            if (err == null && el != null && el.isJsonObject() && el.getAsJsonObject().has("chat")) {
                // the newest line that is not a system line is the one you just sent
                var arr = el.getAsJsonObject().getAsJsonArray("chat");
                for (int i = arr.size() - 1; i >= 0; i--) {
                    JsonObject c = arr.get(i).getAsJsonObject();
                    if (!(c.has("sys") && c.get("sys").getAsBoolean())) { myName = Rewards.s(c, "name"); break; }
                }
                read(el);
            }
            Rewards.back(() -> done.accept(err == null ? null : SlimeNet.errorText(err)));
        });
    }

    /** "2d 4h", "3h 12m", "9m" */
    public static String left(long end) {
        long s = Math.max(0, (end - System.currentTimeMillis()) / 1000);
        if (s >= 86400) return (s / 86400) + "d " + (s % 86400) / 3600 + "h";
        if (s >= 3600) return (s / 3600) + "h " + (s % 3600) / 60 + "m";
        return Math.max(1, (s + 59) / 60) + "m";
    }
}
