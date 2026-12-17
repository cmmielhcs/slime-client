package net.slimeclient.net;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.level.GameType;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Weekly quests in game: notices what the Slime server can't see for itself – a duel won (the server's chat or a title
 * announcing you as the winner), a player killed, the Ender Dragon killed in a survival singleplayer world with
 * cheats off, metres walked – and reports it. When that finishes a quest: a "Quest completed!" toast at the top
 * right and the challenge fanfare. Claiming the Slimepoints happens in the launcher. Identical in every mod project
 * apart from the toast manager.
 */
public final class Quests {
    private Quests() {}

    /** Kinds of the quests running this week ("win", "kill", "dragon", "walk"), so nothing else gets reported. */
    private static final Set<String> ACTIVE = new HashSet<>();
    private static long lastFetch, lastWalkPost;
    private static double walked, lastX = Double.NaN, lastZ;
    private static boolean dragonSent;
    private static long lastWinAt, lastKillAt;
    private static final long WIN_GAP = 8000;
    private static String killName;
    private static Pattern[] killLines;
    private static final String RANKS = "(?:\\[[^\\]]*\\]\\s*)*", LINE_START = "^[^A-Za-z0-9_\\[]*" + RANKS;
    private static final String KILL_WORDS = "killed|slain|slayed|shot|knocked|thrown|pushed|blown|eliminated|finished|defeated|destroyed|pummeled|fireballed|slaughtered|murdered|bested|sniped|obliterated";    private static final SystemToast.SystemToastId TOAST = net.slimeclient.util.SlimeToast.mark(new SystemToast.SystemToastId(6000L));

    // "Winner: [VIP] Name", "Name won the duel!", "You won the match", "VICTORY! Name …"
    private static final Pattern WINNER = Pattern.compile("\\bwinners?\\s*[:\\-»]\\s*(?:\\[[^\\]]*\\]\\s*)?([A-Za-z0-9_]{3,16})", Pattern.CASE_INSENSITIVE);
    private static final Pattern WON = Pattern.compile("([A-Za-z0-9_]{3,16}) (?:has )?(?:won|wins) (?:the )?(?:duel|match|game|fight|round)", Pattern.CASE_INSENSITIVE);
    private static final Pattern YOU_WON = Pattern.compile("\\byou (?:won|win|have won)\\b.*\\b(?:duel|match|game|fight)\\b|^\\s*victory!?\\s*$", Pattern.CASE_INSENSITIVE);

    // "Name WINNER!"
    private static final Pattern WINNER_AFTER = Pattern.compile("^\\S+\\s+winner!?\\s*$", Pattern.CASE_INSENSITIVE);
    // a title with nothing but the win: "VICTORY!", "YOU WON!"
    private static final Pattern TITLE_WIN = Pattern.compile("^[^A-Za-z]*(?:victory|you win|you won|you have won|you are the winner)[^A-Za-z]*$", Pattern.CASE_INSENSITIVE);
    // 2.19.1: a bare "WINNER" title says nothing about who – many duel servers show it to both players, with the
    // winner's name as the subtitle. It only counts once the name turns out to be yours.
    private static final Pattern BARE_WINNER = Pattern.compile("^[^A-Za-z]*winners?[^A-Za-z]*$", Pattern.CASE_INSENSITIVE);
    private static final Pattern NAME_ONLY = Pattern.compile("^[^A-Za-z0-9_]*(?:\\[[^\\]]*\\]\\s*)*([A-Za-z0-9_]{3,16})[^A-Za-z0-9_]*$");
    // you lost: then nothing in the next seconds counts as a win or a kill
    private static final Pattern LOST = Pattern.compile("\\byou (?:lost|lose|died)\\b|\\byou (?:have been|were|got) (?:defeated|eliminated|killed|slain)\\b"
            + "|^[^A-Za-z]*(?:defeat|defeated|game over|you lost|you died|eliminated)[^A-Za-z]*$|\\bbetter luck next time\\b", Pattern.CASE_INSENSITIVE);
    private static long lastLossAt, bareWinnerAt, lastTitleAt;
    private static String lastTitle = "";

    public static void init() {
        net.slimeclient.platform.Hooks.GAME_MESSAGE.add((message, overlay) -> onServerMessage(message.getString()));
    }

    /** Server messages (never other players' chat, which anyone could type): did it say you won? */
    private static void onServerMessage(String text) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        String me = mc.player.getGameProfile().getName(), clean = text.replaceAll("§.", "").trim();
        boolean win = false, lost = LOST.matcher(clean).find();
        Matcher m = WINNER.matcher(clean);
        if (m.find()) {
            if (isMe(m.group(1), me)) win = true;
            else lost = true; // "Winner: someone else"
        }
        m = WON.matcher(clean);
        if (!win && m.find()) {
            if (isMe(m.group(1), me)) win = true;
            else if (clean.toLowerCase(Locale.ROOT).contains(me.toLowerCase(Locale.ROOT)) || clean.toLowerCase(Locale.ROOT).contains("against you")) lost = true; // "Bob won the duel against You"
        }
        if (!win && YOU_WON.matcher(clean).find()) win = true;
        if (!win && WINNER_AFTER.matcher(clean).find()) {
            if (clean.toLowerCase(Locale.ROOT).startsWith(me.toLowerCase(Locale.ROOT))) win = true;
            else lost = true;
        }
        if (lost) lost();
        else if (win) won(mc);
        else if (killedBy(clean, me)) kill();
    }

    private static boolean isMe(String name, String me) {
        return name.equalsIgnoreCase(me) || name.equalsIgnoreCase("you");
    }

    /** You lost the match: nothing right now is a win, and the player you were fighting was not your kill. */
    private static void lost() {
        lastLossAt = System.currentTimeMillis();
        bareWinnerAt = 0;
        net.slimeclient.SlimeClient.cancelKill();
    }

    /** Lost in the last few seconds (SlimeClient waits for this before counting a player who vanished as a kill). */
    public static boolean lostRecently() {
        return System.currentTimeMillis() - lastLossAt < WIN_GAP;
    }

    /** A title or subtitle on screen. */
    public static void onTitle(String text) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        String clean = text.replaceAll("§.", "").trim(), me = mc.player.getGameProfile().getName();
        long now = System.currentTimeMillis();
        if (BARE_WINNER.matcher(clean).find()) {
            // whose win? the subtitle tells – it may have come just before the title, or comes right after (see tick)
            Matcher n = NAME_ONLY.matcher(lastTitle);
            if (now - lastTitleAt < 1500 && n.find()) {
                if (isMe(n.group(1), me)) won(mc);
                else lost();
            } else bareWinnerAt = now;
            return;
        }
        lastTitle = clean;
        lastTitleAt = now;
        if (now - bareWinnerAt < 2500) {
            Matcher n = NAME_ONLY.matcher(clean);
            if (n.find()) {
                bareWinnerAt = 0;
                if (isMe(n.group(1), me)) won(mc);
                else lost();
                return;
            }
        }
        if (TITLE_WIN.matcher(clean).find()) won(mc);
        else onServerMessage(text);
    }

    private static void won(Minecraft mc) {
        long now = System.currentTimeMillis();
        // one match can print its result more than once, in the chat and as a title; and never right after a loss
        if (now - lastWinAt < WIN_GAP || now - lastLossAt < WIN_GAP) return;
        lastWinAt = now;
        net.slimeclient.SlimeClient.confirmKill();
        if (ACTIVE.contains("win") && !mc.hasSingleplayerServer()) event("win", null);
    }

    /** "Name was killed by You", "You killed Name": the line has to start with a name, so what players type never counts. */
    private static boolean killedBy(String clean, String me) {
        if (!me.equals(killName)) {
            killName = me;
            String name = Pattern.quote(me);
            killLines = new Pattern[]{
                    Pattern.compile(LINE_START + "(?!" + name + "\\b)[A-Za-z0-9_]{3,16}\\s+(?:was|has been|got)\\s+(?:\\w+\\s+){0,3}?(?:" + KILL_WORDS + ")\\b[^:]*\\bby\\s+" + RANKS + name + "\\b", Pattern.CASE_INSENSITIVE),
                    Pattern.compile(LINE_START + "(?:" + name + "|you)\\s+(?:have\\s+|has\\s+)?(?:" + KILL_WORDS + "|slew)\\s+" + RANKS + "[A-Za-z0-9_]{3,16}\\b", Pattern.CASE_INSENSITIVE)};
        }
        for (Pattern p : killLines) if (p.matcher(clean).find()) return true;
        return false;
    }

    /** A player you hit died (SlimeClient.checkKill). */
    public static void onKill(Entity victim) {
        if (victim instanceof net.minecraft.world.entity.player.Player) kill();
    }

    private static void kill() {
        long now = System.currentTimeMillis();
        // the same kill can show up more than one way
        if (!ACTIVE.contains("kill") || now - lastKillAt < 2000) return;
        lastKillAt = now;
        event("kill", null);
    }

    public static void tick(Minecraft mc) {
        if (!SlimeNet.configured() || mc.player == null || mc.level == null) {
            lastX = Double.NaN;
            dragonSent = false;
            return;
        }
        long now = System.currentTimeMillis();
        // a bare "WINNER" title that no name followed, and no loss either: shown to the winner only
        if (bareWinnerAt > 0 && now - bareWinnerAt > 2500) {
            bareWinnerAt = 0;
            if (now - lastLossAt > 3000 && mc.player.isAlive() && !mc.player.isSpectator()) won(mc);
        }
        if (now - lastFetch > 120_000) {
            lastFetch = now;
            SlimeNet.get("/api/quests").thenAccept(Quests::readActive);
        }
        // walking: on foot, on the ground, not flying, gliding or riding
        double x = mc.player.getX(), z = mc.player.getZ();
        if (!Double.isNaN(lastX) && mc.player.onGround() && !mc.player.isPassenger() && !mc.player.getAbilities().flying && !mc.player.isFallFlying()) {
            double d = Math.hypot(x - lastX, z - lastZ);
            if (d < 1.2) walked += d; // a teleport is no walk
        }
        lastX = x;
        lastZ = z;
        if (ACTIVE.contains("walk") && walked >= 50 && now - lastWalkPost > 60_000) {
            lastWalkPost = now;
            JsonObject b = new JsonObject();
            b.addProperty("amount", Math.round(walked));
            walked = 0;
            event("walk", b);
        }
        // beating the game: the dragon dies in your survival singleplayer world, cheats off
        if (!dragonSent && ACTIVE.contains("dragon") && mc.hasSingleplayerServer()) {
            for (Entity e : mc.level.entitiesForRendering()) {
                if (!(e instanceof EnderDragon dragon) || !(dragon.isDeadOrDying() || dragon.getHealth() <= 0)) continue;
                dragonSent = true;
                var server = mc.getSingleplayerServer();
                boolean cheats = server == null || server.getWorldData().isAllowCommands();
                GameType mode = mc.gameMode == null ? null : mc.gameMode.getPlayerMode();
                JsonObject b = new JsonObject();
                b.addProperty("cheats", cheats);
                b.addProperty("survival", mode == GameType.SURVIVAL || mode == GameType.ADVENTURE);
                event("dragon", b);
                break;
            }
        }
    }

    private static void readActive(JsonElement el) {
        if (el == null || !el.isJsonObject()) return;
        ACTIVE.clear();
        // weekly ("quests"), daily and monthly ("daily.quests", "monthly.quests")
        JsonObject all = el.getAsJsonObject();
        java.util.List<com.google.gson.JsonArray> lists = new java.util.ArrayList<>();
        if (all.has("quests")) lists.add(all.getAsJsonArray("quests"));
        for (String k : new String[]{"daily", "monthly"}) {
            if (all.has(k) && all.get(k).isJsonObject() && all.getAsJsonObject(k).has("quests")) lists.add(all.getAsJsonObject(k).getAsJsonArray("quests"));
        }
        for (com.google.gson.JsonArray list : lists) for (JsonElement q : list) {
            JsonObject o = q.getAsJsonObject();
            if (!o.get("done").getAsBoolean()) ACTIVE.add(o.get("kind").getAsString().toLowerCase(Locale.ROOT));
        }
    }

    private static void event(String kind, JsonObject body) {
        JsonObject b = body == null ? new JsonObject() : body;
        b.addProperty("kind", kind);
        SlimeNet.post("/api/quests/event", b).thenAccept(r -> {
            if (r == null || !r.isJsonObject()) return;
            JsonObject o = r.getAsJsonObject();
            if (o.has("quests")) readActive(o.get("quests"));
            if (!o.has("finished")) return;
            for (JsonElement f : o.getAsJsonArray("finished")) {
                JsonObject q = f.getAsJsonObject();
                Minecraft mc = Minecraft.getInstance();
                mc.execute(() -> completed(mc, q.get("title").getAsString(), q.get("reward").getAsInt()));
            }
        });
    }

    /** "Quest completed!" at the top right, with the challenge fanfare. */
    public static void completed(Minecraft mc, String title, int reward) {
        SystemToast.addOrUpdate(mc.getToastManager(), TOAST, Component.literal("§a✔ Quest completed!"),
                Component.literal("+" + reward + " SP · claim in launcher"));
        if (mc.player != null) mc.player.displayClientMessage(Component.literal("§a✔ Quest completed: §f" + title + " §7– claim §a+" + reward + " SP§7 in the Slime launcher"), false);
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 0.9f));
    }
}
