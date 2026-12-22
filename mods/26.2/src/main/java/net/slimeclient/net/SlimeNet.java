package net.slimeclient.net;

import net.slimeclient.cosmetic.CustomCapes;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.slimeclient.SlimeClient;
import net.slimeclient.cosmetic.NametagStyle;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Talks to the Slime server: your account (rank, Slimepoints, owned cosmetics), purchases, and which
 * other players in the world use Slime Client and what they wear. The launcher passes the server URL and
 * a session token via -Dslimeclient.api / -Dslimeclient.token and a cached copy of the account in
 * config/slimeclient-account.json, so the game still knows what you own while the server is unreachable.
 */
public final class SlimeNet {
    public record Remote(String rank, String cape, String shield, String wings, String bandana, String companion, String death,
                         String aura, boolean capeOnElytra, boolean companionLeft, NametagStyle nametag, long fetched) {
        public boolean plus() {
            return "plus".equals(rank);
        }
    }

    public static final class Account {
        public String name = "";
        public int points;
        public String rank = "default";
        public boolean owner;
        public int plusPrice = 5000;
        /** Custom Slime+ nametag, or null. */
        public NametagStyle nametag;
        /** The nametag effect from the Item Shop you wear (it beats the Slime+ one), or null. */
        public NametagStyle nametagFx;
        /** The Client Theme accent the server has from this game (0 when it has none). */
        public int themeGame;
        public final Map<String, Set<String>> owned = new HashMap<>();
        /** Servers (host names) where the Slime team allows Mob Health; singleplayer always is. */
        public final Set<String> mobHealthServers = new HashSet<>();
        /** Today's Item Shop by type (it changes daily); null when the server has no daily shop. */
        public Map<String, Set<String>> shop;
        /** When the Item Shop changes next (ms since 1970), 0 if unknown. */
        public long shopResetsAt;

        /** Can this item be bought right now? */
        public boolean inShop(String type, String id) {
            if (shop == null) return true;
            Set<String> s = shop.get(type);
            return s != null && s.contains(id);
        }

        public boolean plus() {
            return "plus".equals(rank);
        }
    }

    private static final Gson GSON = new Gson();
    private static final Path CACHE = net.slimeclient.platform.Platform.configDir().resolve("slimeclient-account.json");
    private static final String API = System.getProperty("slimeclient.api", "");
    private static final String TOKEN = System.getProperty("slimeclient.token", "");
    private static final boolean DEV_UNLOCK = Boolean.getBoolean("slimeclient.devunlock");
    private static final long LOOKUP_TTL = 60_000, HEARTBEAT_EVERY = 60_000, SCAN_EVERY = 4_000;

    /** Created lazily: on some Windows setups (spaces in the temp path) the JDK cannot build one at all. */
    private static HttpClient http;
    private static boolean httpBroken;
    private static final Map<UUID, Remote> REMOTE = new ConcurrentHashMap<>();
    /** 2.43: the figures on Hideout statues, by their made-up id. */
    public static final Map<UUID, Remote> STATUES = new ConcurrentHashMap<>();
    private static final Set<UUID> PENDING = ConcurrentHashMap.newKeySet();
    /** The cosmetic colours of other players (Cosmetic Colors). */
    private static final Map<UUID, java.util.Map<String, Integer>> COLORS = new ConcurrentHashMap<>();

    public static volatile Account account = new Account();
    public static volatile boolean online;
    private static long lastBeat, lastScan, lastTheme;

    private SlimeNet() {}

    public static boolean configured() {
        return !API.isEmpty() && !TOKEN.isEmpty();
    }

    public static void init() {
        if (Files.exists(CACHE)) {
            try {
                account = parseAccount(GSON.fromJson(Files.readString(CACHE, StandardCharsets.UTF_8), JsonObject.class));
            } catch (Exception e) {
                SlimeClient.LOG.warn("Could not read cached Slime account", e);
            }
        }
        if (configured()) refresh();
    }

    // ------------------------------------------------------------------ account
    public static boolean owns(String type, String id, String rarity, Integer price) {
        if ("none".equals(id) || DEV_UNLOCK) return true;
        Account a = account;
        if (a.owner) return true;
        if ("exclusive".equals(rarity)) return "discord".equals(id) ? a.owned.get(type) != null && a.owned.get(type).contains(id) : a.plus();
        Set<String> s = a.owned.get(type);
        return (price != null && price == 0) || (s != null && s.contains(id));
    }

    public static void refresh() {
        if (!configured()) return; // no Slime server (a dev run, or the jar started without the launcher)
        get("/api/me").thenAccept(o -> setAccount(o, true));
    }

    public static void buy(String type, String id, Consumer<String> done) {
        JsonObject body = new JsonObject();
        body.addProperty("type", type);
        if (id != null) body.addProperty("id", id);
        post("/api/buy", body).whenComplete((o, err) -> {
            if (err == null) setAccount(o.getAsJsonObject(), true);
            Minecraft.getInstance().execute(() -> done.accept(err == null ? null : message(err)));
        });
    }

    public static void equip(String cape, String shield, String wings, String bandana, String companion, String death, String aura,
                             boolean capeOnElytra, boolean companionLeft) {
        if (!configured()) return;
        JsonObject body = new JsonObject();
        body.addProperty("cape", cape);
        body.addProperty("shield", shield);
        body.addProperty("wings", wings);
        body.addProperty("bandana", bandana);
        body.addProperty("companion", companion);
        body.addProperty("death", death);
        body.addProperty("aura", aura);
        body.addProperty("capeOnElytra", capeOnElytra);
        body.addProperty("companionLeft", companionLeft);
        body.addProperty("armor", net.slimeclient.cosmetic.Cosmetics.armor);
        body.addProperty("wingsSmall", net.slimeclient.cosmetic.Cosmetics.wingsSmall);
        body.add("colors", net.slimeclient.cosmetic.CosmeticTint.myColorsJson());
        post("/api/equip", body).thenAccept(o -> setAccount(o.getAsJsonObject(), true));
    }

    /** Saves the Slime+ nametag (null removes it). {@code done} gets null or an error message. */
    public static void setNametag(NametagStyle style, Consumer<String> done) {
        JsonObject body = new JsonObject();
        body.add("nametag", style == null ? com.google.gson.JsonNull.INSTANCE : style.toJson());
        post("/api/nametag", body).whenComplete((o, err) -> {
            if (err == null) setAccount(o.getAsJsonObject(), true);
            Minecraft.getInstance().execute(() -> done.accept(err == null ? null : message(err)));
        });
    }

    /** An account that came back from another request (Rewards). */
    public static void update(JsonElement el) {
        setAccount(el, true);
    }

    private static void setAccount(JsonElement el, boolean persist) {
        if (el == null || !el.isJsonObject()) return;
        account = parseAccount(el.getAsJsonObject());
        online = true;
        if (persist) {
            try {
                Files.createDirectories(CACHE.getParent());
                Files.writeString(CACHE, GSON.toJson(el), StandardCharsets.UTF_8);
            } catch (Exception ignored) {
            }
        }
    }

    private static Account parseAccount(JsonObject o) {
        Account a = new Account();
        if (o.has("name")) a.name = o.get("name").getAsString();
        if (o.has("points")) a.points = o.get("points").getAsInt();
        if (o.has("rank")) a.rank = o.get("rank").getAsString();
        if (o.has("owner")) a.owner = o.get("owner").getAsBoolean();
        if (o.has("plusPrice")) a.plusPrice = o.get("plusPrice").getAsInt();
        if (o.has("nametag") && o.get("nametag").isJsonObject()) a.nametag = NametagStyle.parse(o.getAsJsonObject("nametag"));
        if (o.has("nametagFx") && o.get("nametagFx").isJsonObject()) a.nametagFx = NametagStyle.parse(o.getAsJsonObject("nametagFx"));
        if (o.has("theme") && o.get("theme").isJsonObject()) {
            JsonObject th = o.getAsJsonObject("theme");
            try {
                if (th.has("game") && !th.get("game").isJsonNull()) a.themeGame = 0xFF000000 | Integer.parseInt(th.get("game").getAsString().substring(1), 16);
            } catch (Exception ignored) {
            }
        }
        if (o.has("shopResetsAt") && o.get("shopResetsAt").isJsonPrimitive()) a.shopResetsAt = o.get("shopResetsAt").getAsLong();
        if (o.has("mobHealthServers") && o.get("mobHealthServers").isJsonArray()) {
            for (JsonElement e : o.getAsJsonArray("mobHealthServers")) a.mobHealthServers.add(e.getAsString().toLowerCase(java.util.Locale.ROOT));
        }
        if (o.has("shop") && o.get("shop").isJsonObject()) {
            a.shop = new HashMap<>();
            JsonObject shop = o.getAsJsonObject("shop");
            for (String type : shop.keySet()) {
                Set<String> s = new HashSet<>();
                for (JsonElement e : shop.getAsJsonArray(type)) s.add(e.getAsString());
                a.shop.put(type, s);
            }
        }
        JsonObject owned = o.has("owned") ? o.getAsJsonObject("owned") : new JsonObject();
        for (String type : owned.keySet()) {
            Set<String> s = new HashSet<>();
            for (JsonElement e : owned.getAsJsonArray(type)) s.add(e.getAsString());
            a.owned.put(type, s);
        }
        SlimeExtras.onAccount(o);
        Rewards.onAccount(o);
        CustomCapes.onCatalog(o);
        return a;
    }

    // ------------------------------------------------------------------ other players
    /** 2.38: players shown in the main menu (party members) whose cosmetics we want without being in a world. */
    public static final Set<UUID> MENU_LOOKUPS = java.util.concurrent.ConcurrentHashMap.newKeySet();

    public static Remote remote(UUID uuid) {
        Remote slimeStatue = STATUES.isEmpty() ? null : STATUES.get(uuid);
        return slimeStatue != null ? slimeStatue : REMOTE.get(uuid);
    }

    /** Dev tests: a fake Slime Client player (rank "plus" or "slime"), with their extras (badge, clan, …) as the server sends them. */
    public static void devRemote(UUID id, String rank, JsonObject extras) {
        REMOTE.put(id, new Remote(rank, null, null, null, null, null, null, null, false, false, null, Long.MAX_VALUE / 2));
        SlimeExtras.onRemote(id, extras);
    }

    /** Called every client tick: heartbeat and lookups for players we have not asked about yet. */
    public static void tick(Minecraft mc) {
        if (!configured()) return;
        long now = System.currentTimeMillis();
        if (now - lastBeat > HEARTBEAT_EVERY && mc.player != null) {
            lastBeat = now;
            post("/api/heartbeat", new JsonObject()).thenAccept(o -> setAccount(o, false));
        }
        // the nametag effects take your Client Theme colour: tell the server when it changes
        int accent = net.slimeclient.util.Render2D.ACCENT | 0xFF000000;
        if (online && accent != account.themeGame && now - lastTheme > 15_000) {
            lastTheme = now;
            JsonObject theme = new JsonObject();
            theme.addProperty("game", String.format(java.util.Locale.ROOT, "#%06X", accent & 0xFFFFFF));
            post("/api/theme", theme).thenAccept(o -> setAccount(o, true));
        }
        if ((mc.level == null && MENU_LOOKUPS.isEmpty()) || now - lastScan < SCAN_EVERY) return;
        lastScan = now;
        JsonArray ask = new JsonArray();
        Set<UUID> asked = new HashSet<>();
        // players in the world plus everyone in the tab list (their Slime+ nametags also show in chat)
        Set<UUID> ids = new java.util.LinkedHashSet<>();
        if (mc.level != null) for (AbstractClientPlayer p : mc.level.players()) ids.add(p.getUUID());
        ids.addAll(MENU_LOOKUPS); // 2.38: party members standing in the main menu
        if (mc.getConnection() != null) for (var e : mc.getConnection().getOnlinePlayers()) ids.add(e.getProfile().id());
        for (UUID id : ids) {
            if (mc.player != null && id.equals(mc.player.getUUID()) || STATUES.containsKey(id)) continue;
            Remote r = REMOTE.get(id);
            if ((r == null || now - r.fetched() > LOOKUP_TTL) && !PENDING.contains(id)) {
                ask.add(id.toString().replace("-", ""));
                asked.add(id);
                if (ask.size() >= 100) break;
            }
        }
        if (ask.isEmpty()) return;
        PENDING.addAll(asked);
        JsonObject body = new JsonObject();
        body.add("uuids", ask);
        post("/api/players", body).whenComplete((o, err) -> {
            PENDING.removeAll(asked);
            if (err != null || o == null) return;
            JsonObject map = o.getAsJsonObject();
            long t = System.currentTimeMillis();
            for (UUID id : asked) {
                JsonObject p = map.getAsJsonObject(id.toString().replace("-", ""));
                if (p == null) {
                    REMOTE.put(id, new Remote(null, null, null, null, null, null, null, null, false, false, null, t));
                } else {
                    REMOTE.put(id, new Remote(str(p, "rank"), str(p, "cape"), str(p, "shield"), str(p, "wings"),
                            str(p, "bandana"), str(p, "companion"), str(p, "death"), str(p, "aura"), !p.has("capeOnElytra") || p.get("capeOnElytra").getAsBoolean(),
                            p.has("companionLeft") && p.get("companionLeft").getAsBoolean(),
                            p.has("nametag") && p.get("nametag").isJsonObject() ? NametagStyle.parse(p.getAsJsonObject("nametag")) : null, t));
                    COLORS.put(id, net.slimeclient.cosmetic.CosmeticTint.parse(p));
                    net.slimeclient.cosmetic.Cosmetics.remoteArmor(id, str(p, "armor"));
                    net.slimeclient.cosmetic.Cosmetics.remoteWingsSmall(id, p.has("wingsSmall") && p.get("wingsSmall").getAsBoolean());
                    SlimeExtras.onRemote(id, p);
                }
            }
        });
    }

    public static java.util.Map<String, Integer> colors(UUID uuid) {
        return COLORS.get(uuid);
    }

    /** What a statue wears: {cape, shield, wings …} as the server stored it. */
    public static void statue(UUID id, JsonObject p) {
        STATUES.put(id, new Remote(null, str(p, "cape"), str(p, "shield"), str(p, "wings"), str(p, "bandana"), str(p, "companion"), str(p, "death"), str(p, "aura"), true, false, null, System.currentTimeMillis()));
        net.slimeclient.cosmetic.Cosmetics.remoteArmor(id, str(p, "armor"));
    }

    public static void clearWorld() {
        REMOTE.clear();
        COLORS.clear();
        SlimeExtras.clear();
    }

    private static String str(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : null;
    }

    // ------------------------------------------------------------------ http
    public static CompletableFuture<JsonElement> get(String path) {
        if (!configured()) return offline();
        return send(HttpRequest.newBuilder(URI.create(API + path)).GET());
    }

    /** No Slime server set (a dev run, or the jar started without the launcher): fail like an unreachable server instead of crashing. */
    private static CompletableFuture<JsonElement> offline() {
        return CompletableFuture.failedFuture(new java.io.IOException("Not connected to the Slime server"));
    }

    public static CompletableFuture<JsonElement> post(String path, JsonObject body) {
        if (!configured()) return offline();
        return send(HttpRequest.newBuilder(URI.create(API + path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(GSON.toJson(body))));
    }

    private static synchronized HttpClient client() {
        if (http == null && !httpBroken) {
            try {
                http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).connectTimeout(Duration.ofSeconds(5)).build();
            } catch (Throwable t) {
                httpBroken = true;
                SlimeClient.LOG.warn("Slime server features disabled: could not create an HTTP client", t);
            }
        }
        return http;
    }

    private static CompletableFuture<JsonElement> send(HttpRequest.Builder b) {
        if (!configured()) return CompletableFuture.failedFuture(new IllegalStateException("Slime server not connected"));
        HttpClient c = client();
        if (c == null) {
            online = false;
            return CompletableFuture.failedFuture(new java.io.IOException("No HTTP client"));
        }
        HttpRequest req = b.header("Authorization", "Bearer " + TOKEN).timeout(Duration.ofSeconds(8)).build();
        return c.sendAsync(req, HttpResponse.BodyHandlers.ofString()).thenApply(res -> {
            JsonElement el = GSON.fromJson(res.body(), JsonElement.class);
            if (res.statusCode() >= 400) {
                String msg = el != null && el.isJsonObject() && el.getAsJsonObject().has("error")
                        ? el.getAsJsonObject().get("error").getAsString() : "Slime server error " + res.statusCode();
                // an unknown route means the server process is older than this client
                if (res.statusCode() == 404 && msg.equals("Not found")) msg = "Slime server is out of date - restart it";
                throw new IllegalStateException(msg);
            }
            return el;
        }).whenComplete((r, err) -> {
            if (err != null && !(rootCause(err) instanceof IllegalStateException)) online = false;
        });
    }

    private static Throwable rootCause(Throwable t) {
        while (t.getCause() != null && t.getCause() != t) t = t.getCause();
        return t;
    }

    public static String errorText(Throwable t) {
        return message(t);
    }

    private static String message(Throwable t) {
        Throwable r = rootCause(t);
        return r instanceof IllegalStateException ? r.getMessage() : "Slime server unreachable";
    }
}
