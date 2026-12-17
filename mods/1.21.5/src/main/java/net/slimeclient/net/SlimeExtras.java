package net.slimeclient.net;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.slimeclient.SlimeClient;
import net.slimeclient.cosmetic.Cosmetics;
import net.slimeclient.cosmetic.NametagStyle;
import net.slimeclient.module.ModuleManager;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * 2.17 account extras from the Slime server: your badge (and the badges of others), the song you listen to on Spotify
 * (Slime+: shown above or below your nametag) and news about the capes you sent in.
 */
public final class SlimeExtras {
    private SlimeExtras() {}

    /** Your chosen badge (null: Slime / Slime+) and every badge you have. */
    public static volatile String badge;
    public static volatile List<String> badges = List.of("slime");
    /** Other players' badges. */
    public static final Map<UUID, String> BADGE = new ConcurrentHashMap<>();
    // ------------------------------------------------------------------ partner bio (2.30.1)
    /** A partner's bio: the text, above (true) or below the name, and how it looks (Slime+ partners pick that). */
    public record Bio(String text, boolean above, SongStyle style) {}

    /** How a bio looks without Slime+: soft lavender letters, a little smaller than the name. */
    public static final SongStyle BIO_DEFAULT = new SongStyle(new NametagStyle("solid", "none", 0xFFD9C8FF, 0xFFB98CFF, false, 1f),
            "Minecraft", "None", false, 0.8f);
    /** Other players' bios. */
    public static final Map<UUID, Bio> BIO = new ConcurrentHashMap<>();
    private static volatile Bio myBio;

    private static Bio bio(JsonObject o, String k, boolean styled) {
        if (!o.has(k) || !o.get(k).isJsonObject()) return null;
        JsonObject b = o.getAsJsonObject(k);
        String text = str(b, "text"), pos = str(b, "pos");
        if (text == null || text.isBlank() || !("above".equals(pos) || "below".equals(pos))) return null;
        SongStyle st = styled && b.has("style") && b.get("style").isJsonObject() ? SongStyle.parse(b.getAsJsonObject("style")) : null;
        int n = text.codePointCount(0, text.length());
        if (n > 32) text = text.substring(0, text.offsetByCodePoints(0, 32));
        return new Bio(text, "above".equals(pos), st == null ? BIO_DEFAULT : st);
    }

    /** A player's bio (yours from your account, others' from the server), or null. */
    public static Bio bioOf(Player player) {
        if (player == null) return null;
        return Cosmetics.isLocalPlayer(player.getUUID()) ? myBio : BIO.get(player.getUUID());
    }

    /** The bio as drawn: in the chosen letters, with the icon in front. */
    public static String bioLine(Bio b) {
        String text = letters(b.text(), b.style().font());
        String icon = b.style().icon();
        return icon == null || icon.isEmpty() || "None".equals(icon) ? text : icon + " " + text;
    }

    /** Other players' songs: {title, artist, "above" | "below"}. */
    public static final Map<UUID, String[]> SONG = new ConcurrentHashMap<>();
    /** News about capes you sent in that you have not seen yet: {status, name, reason}. */
    public static final List<String[]> CAPE_NEWS = new ArrayList<>();
    private static final java.util.Set<String> shownNews = ConcurrentHashMap.newKeySet();

    // ------------------------------------------------------------------ from SlimeNet
    static void onAccount(JsonObject o) {
        try {
            if (o.has("badge") && !o.get("badge").isJsonNull()) badge = o.get("badge").getAsString();
            if (o.has("clanTag")) myClan = clan(o, "clanTag");
            if (o.has("bio")) {
                boolean partner = o.has("partner") && o.get("partner").getAsBoolean();
                boolean plus = "plus".equals(str(o, "rank"));
                myBio = partner ? bio(o, "bio", plus) : null;
            }
            if (o.has("badges") && o.get("badges").isJsonArray()) {
                List<String> l = new ArrayList<>();
                for (JsonElement e : o.getAsJsonArray("badges")) l.add(e.getAsString());
                badges = l;
            }
            if (o.has("capeNotices") && o.get("capeNotices").isJsonArray()) {
                for (JsonElement e : o.getAsJsonArray("capeNotices")) {
                    JsonObject n = e.getAsJsonObject();
                    String key = str(n, "id") + ":" + str(n, "status");
                    if (!shownNews.add(key)) continue;
                    synchronized (CAPE_NEWS) {
                        CAPE_NEWS.add(new String[] {str(n, "status"), str(n, "name"), str(n, "reason")});
                    }
                }
            }
        } catch (Exception e) {
            SlimeClient.LOG.debug("Bad account extras", e);
        }
    }

    /** 2.28 clans: [TAG] and colour (yours, and other players'); null / missing: no clan or the tag is hidden. */
    public record Clan(String tag, int color, NametagStyle style) {
        public Clan(String tag, int color) {
            this(tag, color, null);
        }

        /** Slime+ (the leader's): the tag styled like a nametag; otherwise bold in the clan colour. */
        public NametagStyle look() {
            return style != null ? style : new NametagStyle("solid", "none", color, color, true, 1f);
        }
    }
    public static volatile Clan myClan;
    public static final Map<UUID, Clan> CLAN = new ConcurrentHashMap<>();

    private static Clan clan(JsonObject o, String k) {
        if (!o.has(k) || !o.get(k).isJsonObject()) return null;
        JsonObject c = o.getAsJsonObject(k);
        String tag = str(c, "tag"), col = str(c, "color");
        if (tag == null || tag.isBlank()) return null;
        int rgb = 0x7CFF6B;
        try {
            if (col != null && col.matches("#[0-9a-fA-F]{6}")) rgb = Integer.parseInt(col.substring(1), 16);
        } catch (NumberFormatException ignored) {
        }
        NametagStyle st = c.has("style") && c.get("style").isJsonObject() ? NametagStyle.parse(c.getAsJsonObject("style")) : null;
        // only the Slime+ colours (the Item Shop effects draw differently and are not offered for tags)
        if (st != null && st.isFx()) st = null;
        return new Clan(tag.length() > 5 ? tag.substring(0, 5) : tag, 0xFF000000 | rgb, st);
    }

    /** The clan tag to draw before a player's name, or null. */
    public static Clan clanOf(Player player) {
        var mod = ModuleManager.NAMETAG_LOGO;
        if (player == null || mod == null || !mod.clanTags.on()) return null;
        return Cosmetics.isLocalPlayer(player.getUUID()) ? myClan : CLAN.get(player.getUUID());
    }

    static void onRemote(UUID id, JsonObject p) {
        String b = str(p, "badge");
        if (b != null) BADGE.put(id, b);
        else BADGE.remove(id);
        Bio bi = bio(p, "bio", true);
        if (bi != null) BIO.put(id, bi);
        else BIO.remove(id);
        Clan cl = clan(p, "clan");
        if (cl != null) CLAN.put(id, cl);
        else CLAN.remove(id);
        if (p.has("song") && p.get("song").isJsonObject()) {
            JsonObject s = p.getAsJsonObject("song");
            SONG.put(id, new String[] {str(s, "title"), str(s, "artist"), str(s, "pos")});
            SongStyle st = s.has("style") && s.get("style").isJsonObject() ? SongStyle.parse(s.getAsJsonObject("style")) : null;
            if (st != null) STYLE.put(id, st);
            else STYLE.remove(id);
        } else {
            SONG.remove(id);
            STYLE.remove(id);
        }
    }

    static void clear() {
        BADGE.clear();
        CLAN.clear();
        SONG.clear();
        BIO.clear();
        STYLE.clear();
    }

    private static String str(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : null;
    }

    // ------------------------------------------------------------------ badge
    /** Shows {@code id} next to your name; {@code done} gets null or an error. */
    public static void setBadge(String id, Consumer<String> done) {
        String before = badge;
        badge = id;
        if (!SlimeNet.configured()) {
            if (done != null) done.accept(null);
            return;
        }
        JsonObject body = new JsonObject();
        body.addProperty("badge", id);
        SlimeNet.post("/api/badge", body).whenComplete((o, err) -> {
            if (err != null) badge = before;
            else if (o != null && o.isJsonObject()) onAccount(o.getAsJsonObject());
            if (done != null) Minecraft.getInstance().execute(() -> done.accept(err == null ? null : "Could not change your badge"));
        });
    }

    // ------------------------------------------------------------------ song
    /**
     * How a player's song line looks: a nametag colour effect + animation, the letters (Minecraft, Small Caps, Wide,
     * Bubble, Upside Down), the icon in front, whether the artist shows, and the size (0.5 .. 1.2 of the name).
     */
    public record SongStyle(NametagStyle tag, String font, String icon, boolean artist, float size) {
        public static final SongStyle DEFAULT = new SongStyle(new NametagStyle("solid", "none", 0xFF1ED760, 0xFF3FA2FF, false, 1f),
                "Minecraft", "♫", true, 0.75f);

        public JsonObject toJson() {
            JsonObject o = tag.toJson();
            o.addProperty("font", font);
            o.addProperty("icon", icon);
            o.addProperty("artist", artist);
            o.addProperty("size", size);
            return o;
        }

        static SongStyle parse(JsonObject o) {
            NametagStyle t = NametagStyle.parse(o);
            if (t == null) return null;
            String f = str(o, "font"), i = str(o, "icon");
            float s = 0.75f;
            try {
                if (o.has("size")) s = Math.max(0.5f, Math.min(1.2f, o.get("size").getAsFloat()));
            } catch (Exception ignored) {
            }
            return new SongStyle(t, f == null ? "Minecraft" : f, i == null ? "♫" : i, !o.has("artist") || o.get("artist").getAsBoolean(), s);
        }
    }

    /** Other players' song styles. */
    public static final Map<UUID, SongStyle> STYLE = new ConcurrentHashMap<>();
    private static volatile String[] mySong;
    private static volatile boolean polling;
    private static long lastPoll, lastSent, styleChanged;
    private static String sentKey = "", sentPos = "", sentStyle = "", pendingStyle = "";

    /** Your own style, from the Song On Nametag module. */
    public static SongStyle myStyle() {
        var m = ModuleManager.SONG_TAG;
        if (m == null) return SongStyle.DEFAULT;
        return new SongStyle(new NametagStyle(m.effectId(), m.motionId(), m.color1.argb() | 0xFF000000, m.color2.argb() | 0xFF000000,
                m.bold.on(), m.speed.get().floatValue()), m.font.get(), m.icon.get(), m.artist.on(), m.size.get().floatValue() / 100f);
    }

    /** Called every client tick: reads the song now and then and tells the server (with your style). */
    public static void tick(Minecraft mc) {
        capeNews(mc);
        var mod = ModuleManager.SONG_TAG;
        boolean on = mod != null && mod.isEnabled() && SlimeNet.account.plus();
        String pos = on ? mod.position() : "off";
        long now = System.currentTimeMillis();
        if (SlimeNet.configured() && !pos.equals(sentPos) && now - lastSent > 2000) {
            sentPos = pos;
            lastSent = now;
            JsonObject b = new JsonObject();
            b.addProperty("pos", pos);
            SlimeNet.post("/api/song", b);
        }
        if (!on) {
            mySong = null;
            return;
        }
        // the style goes to the server once it has stayed the same for a second (not on every step of a slider)
        String style = myStyle().toJson().toString();
        if (!style.equals(pendingStyle)) {
            pendingStyle = style;
            styleChanged = now;
        }
        if (SlimeNet.configured() && !style.equals(sentStyle) && now - styleChanged > 1000) {
            sentStyle = style;
            JsonObject b = new JsonObject();
            b.add("style", myStyle().toJson());
            SlimeNet.post("/api/song", b);
        }
        if (!polling && now - lastPoll > 5000) {
            lastPoll = now;
            polling = true;
            CompletableFuture.runAsync(() -> {
                try {
                    mySong = spotify();
                } finally {
                    polling = false;
                }
            });
        }
        String[] s = mySong;
        String key = s == null ? "" : s[0] + "\u0000" + s[1];
        // the server forgets a song after 90 s: send it again every minute while it plays
        if (SlimeNet.configured() && (!key.equals(sentKey) || (s != null && now - lastSent > 60_000)) && now - lastSent > 3000) {
            sentKey = key;
            lastSent = now;
            JsonObject b = new JsonObject();
            if (s == null) b.add("title", com.google.gson.JsonNull.INSTANCE);
            else {
                b.addProperty("title", s[0]);
                b.addProperty("artist", s[1]);
            }
            SlimeNet.post("/api/song", b);
        }
    }

    /**
     * The song Spotify plays, or null. Read from Windows' media controls (the same helper as the lyrics: titles in any
     * language arrive intact); Spotify's window title is the fallback. Windows only.
     */
    private static String[] spotify() {
        if (!System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("win")) return null;
        net.slimeclient.lyrics.MediaSession.start();
        var t = net.slimeclient.lyrics.MediaSession.track();
        if (t != null && t.app() != null && t.app().toLowerCase(java.util.Locale.ROOT).contains("spotify"))
            return net.slimeclient.lyrics.MediaSession.playing() && !t.title().isBlank() ? new String[] {t.title(), t.artist()} : null;
        try {
            Process p = new ProcessBuilder("tasklist", "/v", "/fo", "csv", "/nh", "/fi", "imagename eq Spotify.exe").redirectErrorStream(true).start();
            String found = null;
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = r.readLine()) != null) {
                    // "Spotify.exe","1234","Console","1","123.456 K","Running","PC\\user","0:01:02","Artist - Title"
                    int q = line.lastIndexOf("\",\"");
                    if (q < 0 || !line.endsWith("\"")) continue;
                    String title = line.substring(q + 3, line.length() - 1);
                    if (title.contains(" - ")) found = title;
                }
            }
            p.waitFor(3, java.util.concurrent.TimeUnit.SECONDS);
            if (found == null) return null;
            int i = found.indexOf(" - ");
            return new String[] {found.substring(i + 3).trim(), found.substring(0, i).trim()};
        } catch (Exception e) {
            return null;
        }
    }

    /** The line under / over a player's name ("♫ Title – Artist", in their letters and icon), or null. */
    public static String songLine(Player player) {
        if (player == null) return null;
        String[] s = song(player);
        if (s == null || s[0] == null || s[0].isEmpty()) return null;
        SongStyle st = songStyle(player);
        String text = s[0] + (!st.artist() || s[1] == null || s[1].isEmpty() ? "" : " – " + s[1]);
        if (text.codePointCount(0, text.length()) > 44) text = text.substring(0, text.offsetByCodePoints(0, 43)) + "…";
        text = letters(text, st.font());
        return "None".equals(st.icon()) || st.icon().isEmpty() ? text : st.icon() + " " + text;
    }

    /** A player's song style (yours from the module, others' from the server). */
    public static SongStyle songStyle(Player player) {
        if (player != null && Cosmetics.isLocalPlayer(player.getUUID())) return myStyle();
        SongStyle st = player == null ? null : STYLE.get(player.getUUID());
        return st == null ? SongStyle.DEFAULT : st;
    }

    private static final String SMALL_CAPS = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀꜱᴛᴜᴠᴡxʏᴢ";
    private static final String UPSIDE = "ɐqɔpǝɟƃɥᴉɾʞlɯuodbɹsʇnʌʍxʎz";

    /** The text in other letters, made from Unicode characters every Minecraft font can draw. */
    static String letters(String text, String font) {
        if (font == null || font.equals("Minecraft")) return text;
        StringBuilder b = new StringBuilder();
        text.codePoints().forEach(cp -> {
            int lower = cp >= 'A' && cp <= 'Z' ? cp + 32 : cp;
            switch (font) {
                case "Small Caps" -> b.appendCodePoint(lower >= 'a' && lower <= 'z' ? SMALL_CAPS.charAt(lower - 'a') : cp);
                case "Wide" -> b.appendCodePoint(cp == ' ' ? 0x3000 : cp > 0x20 && cp < 0x7F ? cp + 0xFEE0 : cp);
                case "Bubble" -> b.appendCodePoint(cp >= 'A' && cp <= 'Z' ? 0x24B6 + cp - 'A' : cp >= 'a' && cp <= 'z' ? 0x24D0 + cp - 'a'
                        : cp >= '1' && cp <= '9' ? 0x2460 + cp - '1' : cp == '0' ? 0x24EA : cp);
                case "Upside Down" -> b.appendCodePoint(lower >= 'a' && lower <= 'z' ? UPSIDE.charAt(lower - 'a') : cp == '!' ? '¡' : cp == '?' ? '¿' : cp);
                default -> b.appendCodePoint(cp);
            }
        });
        return font.equals("Upside Down") ? new StringBuilder(b.toString()).reverse().toString() : b.toString();
    }

    private static String[] song(Player player) {
        if (Cosmetics.isLocalPlayer(player.getUUID())) {
            var mod = ModuleManager.SONG_TAG;
            String[] s = mySong;
            return mod == null || !mod.isEnabled() || s == null ? null : new String[] {s[0], s[1], mod.position()};
        }
        return SONG.get(player.getUUID());
    }

    /** Above the name: true; below: false. */
    public static boolean songAbove(Player player) {
        String[] s = song(player);
        return s != null && "above".equals(s[2]);
    }

    /** News about your capes, shown in chat once you are in a world; then marked as seen on the server. */
    private static void capeNews(Minecraft mc) {
        if (mc.player == null) return;
        String[] n;
        synchronized (CAPE_NEWS) {
            if (CAPE_NEWS.isEmpty()) return;
            n = CAPE_NEWS.remove(0);
        }
        boolean ok = "approved".equals(n[0]);
        net.minecraft.network.chat.Component msg = net.minecraft.network.chat.Component.literal("[Slime] ").withStyle(net.minecraft.ChatFormatting.GREEN)
                .append(net.minecraft.network.chat.Component.literal(ok
                        ? "Your cape \"" + n[1] + "\" was approved! It is yours for free – find it in your wardrobe."
                        : "Your cape \"" + n[1] + "\" was rejected. Reason: " + (n[2] == null ? "-" : n[2]))
                        .withStyle(ok ? net.minecraft.ChatFormatting.WHITE : net.minecraft.ChatFormatting.RED));
        mc.player.displayClientMessage(msg, false);
        if (SlimeNet.configured()) SlimeNet.post("/api/capes/seen", new JsonObject());
    }
}
