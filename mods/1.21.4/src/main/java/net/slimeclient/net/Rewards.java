package net.slimeclient.net;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.slimeclient.cosmetic.Cosmetics;
import net.slimeclient.util.McCompat;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * 2.18 in game: the Battle Pass (Lite and Apex), the login streak, crates, the wishlist, outfits and server stats.
 * Reads what the Slime server adds to your account, toasts what is new (a pass level, the shop changing with an item
 * from your wishlist) and runs the actions of the Rewards screen. The same code on every Minecraft version.
 */
public final class Rewards {
    private Rewards() {}

    public record Crate(String id, String tier, String name, String src, String choice) {}

    public record Outfit(String id, String name, JsonObject equipped) {}

    /** The pass as your account shows it (the full list of levels comes from {@link #fetchPass}). */
    public static volatile int level, xpInLevel, xpLevel = 2000, price = 1500, fullPrice = 1500, claimLite, claimApex;
    public static volatile boolean apex, loaded;
    public static volatile String seasonName = "", seasonColor = "#7CFF6B";
    public static volatile int seasonNumber;
    public static volatile long seasonEnds;
    public static volatile int streak, streakBest;
    public static volatile boolean streakToday;
    public static volatile JsonArray streakDays = new JsonArray(), streakMilestones = new JsonArray();
    public static volatile List<Crate> crates = List.of();
    public static volatile List<Outfit> outfits = List.of();
    public static volatile List<String> wishToday = List.of();

    private static int seenLevelUp = -1;
    private static long shopResetSeen, refreshAt;
    private static boolean wasDead, wishNoticeDue;

    /** Called by SlimeNet whenever your account arrives. */
    public static void onAccount(JsonObject o) {
        if (o.has("pass") && o.get("pass").isJsonObject()) {
            JsonObject p = o.getAsJsonObject("pass");
            level = i(p, "level");
            xpInLevel = i(p, "xpInLevel");
            xpLevel = Math.max(1, i(p, "xpLevel"));
            apex = p.has("apex") && p.get("apex").getAsBoolean();
            price = i(p, "price");
            fullPrice = i(p, "fullPrice");
            if (p.has("claimable") && p.get("claimable").isJsonObject()) {
                claimLite = i(p.getAsJsonObject("claimable"), "lite");
                claimApex = i(p.getAsJsonObject("claimable"), "apex");
            }
            if (p.has("season") && p.get("season").isJsonObject()) {
                JsonObject s = p.getAsJsonObject("season");
                seasonName = s.has("name") ? s.get("name").getAsString() : "";
                seasonColor = s.has("color") ? s.get("color").getAsString() : "#7CFF6B";
                seasonNumber = i(s, "number");
                seasonEnds = s.has("endsAt") ? s.get("endsAt").getAsLong() : 0;
            }
            // a new level while playing: a toast, once
            if (p.has("levelUp") && p.get("levelUp").isJsonObject()) {
                int to = i(p.getAsJsonObject("levelUp"), "to");
                if (to != seenLevelUp && loaded) {
                    McCompat.toast(1, "§b★ Battle Pass level " + to + "!", (claimLite + claimApex) + " reward(s) to claim · Slime menu → Rewards");
                    SlimeNet.post("/api/pass/seen", new JsonObject());
                }
                seenLevelUp = to;
            }
        }
        if (o.has("streak") && o.get("streak").isJsonObject()) {
            JsonObject s = o.getAsJsonObject("streak");
            streak = i(s, "count");
            streakBest = i(s, "best");
            streakToday = s.has("claimedToday") && s.get("claimedToday").getAsBoolean();
            streakDays = s.has("days") ? s.getAsJsonArray("days") : new JsonArray();
            streakMilestones = s.has("milestones") ? s.getAsJsonArray("milestones") : new JsonArray();
        }
        if (o.has("crates") && o.get("crates").isJsonArray()) {
            List<Crate> out = new ArrayList<>();
            for (JsonElement e : o.getAsJsonArray("crates")) {
                JsonObject c = e.getAsJsonObject();
                out.add(new Crate(s(c, "id"), s(c, "tier"), s(c, "name"), s(c, "src"), s(c, "choice")));
            }
            crates = out;
        }
        if (o.has("outfits") && o.get("outfits").isJsonArray()) {
            List<Outfit> out = new ArrayList<>();
            for (JsonElement e : o.getAsJsonArray("outfits")) {
                JsonObject c = e.getAsJsonObject();
                out.add(new Outfit(s(c, "id"), s(c, "name"), c.has("equipped") && c.get("equipped").isJsonObject() ? c.getAsJsonObject("equipped") : new JsonObject()));
            }
            outfits = out;
        }
        if (o.has("wishToday") && o.get("wishToday").isJsonArray()) {
            List<String> out = new ArrayList<>();
            for (JsonElement e : o.getAsJsonArray("wishToday")) out.add(e.getAsString());
            wishToday = out;
            if (wishNoticeDue && !out.isEmpty()) {
                wishNoticeDue = false;
                McCompat.toast(2, "§d♥ On your wishlist!", out.size() == 1 ? itemName(out.get(0)) + " is in the Item Shop today" : out.size() + " wishlist items are in the shop today");
            }
        }
        loaded = true;
    }

    /** Every tick: the shop countdown hitting zero, deaths on a server (Server Stats). */
    public static void tick(Minecraft mc) {
        if (!SlimeNet.configured()) return;
        long now = System.currentTimeMillis(), resets = SlimeNet.account.shopResetsAt;
        if (resets > 0 && now >= resets && shopResetSeen != resets) {
            shopResetSeen = resets;
            refreshAt = now + 4000; // give the server a moment to roll the new shop
            McCompat.toast(0, "§a⟳ New Item Shop!", "Today's items are in · Slime menu → Item Shop");
        }
        if (refreshAt > 0 && now >= refreshAt) {
            refreshAt = 0;
            wishNoticeDue = true;
            SlimeNet.refresh();
        }
        boolean dead = mc.player != null && (mc.player.isDeadOrDying() || mc.player.getHealth() <= 0);
        if (dead && !wasDead && mc.level != null && !mc.hasSingleplayerServer()) {
            JsonObject b = new JsonObject();
            b.addProperty("kind", "death");
            SlimeNet.post("/api/stats/event", b);
        }
        wasDead = dead;
    }

    /** "12:34:56" until the shop changes, or "" when unknown. */
    public static String shopCountdown() {
        long left = SlimeNet.account.shopResetsAt - System.currentTimeMillis();
        if (SlimeNet.account.shopResetsAt <= 0) return "";
        if (left <= 0) return "now";
        long s = left / 1000;
        return String.format(Locale.ROOT, "%d:%02d:%02d", s / 3600, (s / 60) % 60, s % 60);
    }

    public static String seasonLeft() {
        long left = seasonEnds - System.currentTimeMillis();
        if (seasonEnds <= 0 || left <= 0) return "";
        long h = left / 3600000;
        return h >= 48 ? (h / 24) + " days left" : h + " h left";
    }

    // ------------------------------------------------------------------ actions (results come back on the game thread)
    public static void fetchPass(Consumer<JsonObject> done) {
        SlimeNet.get("/api/pass").whenComplete((el, err) -> back(() -> done.accept(err == null && el != null && el.isJsonObject() ? el.getAsJsonObject() : null)));
    }

    public static void claim(int lvl, String track, Consumer<JsonObject> done, Consumer<String> fail) {
        JsonObject b = new JsonObject();
        if (lvl <= 0) b.addProperty("all", true);
        else {
            b.addProperty("level", lvl);
            b.addProperty("track", track);
        }
        call("/api/pass/claim", b, done, fail);
    }

    public static void buyApex(Consumer<JsonObject> done, Consumer<String> fail) {
        call("/api/pass/buy", new JsonObject(), done, fail);
    }

    /** Opens a crate; for a Choice crate without {@code pick} the answer lists the options. */
    public static void openCrate(String id, String pickType, String pickId, Consumer<JsonObject> done, Consumer<String> fail) {
        JsonObject b = new JsonObject();
        b.addProperty("id", id);
        if (pickType != null) {
            JsonObject p = new JsonObject();
            p.addProperty("type", pickType);
            p.addProperty("id", pickId);
            b.add("pick", p);
        }
        call("/api/crates/open", b, done, fail);
    }

    public static void saveOutfit(String name, Consumer<JsonObject> done, Consumer<String> fail) {
        JsonObject b = new JsonObject();
        b.addProperty("name", name);
        call("/api/outfits/save", b, done, fail);
    }

    public static void deleteOutfit(String id, Consumer<JsonObject> done, Consumer<String> fail) {
        JsonObject b = new JsonObject();
        b.addProperty("id", id);
        call("/api/outfits/delete", b, done, fail);
    }

    /** Wears a saved outfit: the server switches it, and the game takes the same pieces right away. */
    public static void applyOutfit(Outfit o, Consumer<JsonObject> done, Consumer<String> fail) {
        JsonObject b = new JsonObject();
        b.addProperty("id", o.id());
        call("/api/outfits/apply", b, r -> {
            JsonObject eq = r.has("equipped") && r.get("equipped").isJsonObject() ? r.getAsJsonObject("equipped") : o.equipped();
            for (Cosmetics.Type t : Cosmetics.Type.values()) {
                if (!eq.has(t.key) || eq.get(t.key).isJsonNull()) continue;
                String id = eq.get(t.key).getAsString();
                switch (t) {
                    case CAPE -> Cosmetics.cape = id;
                    case SHIELD -> Cosmetics.shield = id;
                    case WINGS -> Cosmetics.wings = id;
                    case BANDANA -> Cosmetics.bandana = id;
                    case COMPANION -> Cosmetics.companion = id;
                    case DEATH -> Cosmetics.death = id;
                    case AURA -> Cosmetics.aura = id;
                    case ARMOR -> Cosmetics.armor = id;
                }
            }
            if (eq.has("capeOnElytra")) Cosmetics.capeOnElytra = eq.get("capeOnElytra").getAsBoolean();
            if (eq.has("companionLeft")) Cosmetics.companionLeft = eq.get("companionLeft").getAsBoolean();
            if (eq.has("wingsSmall")) Cosmetics.wingsSmall = eq.get("wingsSmall").getAsBoolean();
            Cosmetics.invalidate();
            Cosmetics.save();
            done.accept(r);
        }, fail);
    }

    /** POST, take the account from the answer (".user" or the answer itself), then {@code done} on the game thread. */
    static void call(String path, JsonObject body, Consumer<JsonObject> done, Consumer<String> fail) {
        SlimeNet.post(path, body).whenComplete((el, err) -> {
            if (err != null) {
                back(() -> fail.accept(SlimeNet.errorText(err)));
                return;
            }
            JsonObject o = el != null && el.isJsonObject() ? el.getAsJsonObject() : new JsonObject();
            if (o.has("user") && o.get("user").isJsonObject()) SlimeNet.update(o.get("user"));
            else if (o.has("points") && o.has("owned")) SlimeNet.update(o);
            back(() -> done.accept(o));
        });
    }

    static void back(Runnable r) {
        Minecraft.getInstance().execute(r);
    }

    // ------------------------------------------------------------------ names and colours
    public static String itemName(String key) {
        String[] k = key.split(":", 2);
        if (k.length < 2) return key;
        for (Cosmetics.Type t : Cosmetics.Type.values()) {
            if (!t.key.equals(k[0])) continue;
            Cosmetics.Entry e = t.find(k[1]);
            if (e != null) return e.name();
        }
        return k[1].replace('_', ' ');
    }

    public static int tierColor(String tier) {
        if (tier == null) return 0xFF7CFF6B;
        return switch (tier) {
            case "rare" -> 0xFF4DB8FF;
            case "epic" -> 0xFFB04DFF;
            case "legendary" -> 0xFFFF9F43;
            case "mythic" -> 0xFFFF4DD8;
            case "ultra" -> 0xFFFF3B5C;
            default -> 0xFF7CFF6B;
        };
    }

    public static int seasonArgb() {
        try {
            return 0xFF000000 | Integer.parseInt(seasonColor.substring(1), 16);
        } catch (Exception e) {
            return 0xFF5CF2FF;
        }
    }

    static int i(JsonObject o, String k) {
        return o != null && o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsInt() : 0;
    }

    static String s(JsonObject o, String k) {
        return o != null && o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : null;
    }
}
