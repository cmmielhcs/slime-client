package net.slimeclient.gui.home;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.FaviconTexture;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.client.multiplayer.ServerStatusPinger;
import net.minecraft.resources.Identifier;
import net.minecraft.server.network.EventLoopGroupHolder;
import net.minecraft.world.level.storage.LevelSummary;
import net.slimeclient.SlimeClient;
import net.slimeclient.cosmetic.Cosmetics;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 2.38: what the Slime Client main menu shows – your worlds (newest first, with their icons), your servers, a list of
 * big public servers with live player counts, and your saved outfits.
 */
public final class HomeData {
    private HomeData() {}

    // ------------------------------------------------------------------ worlds
    public static volatile List<LevelSummary> worlds = List.of();
    public static volatile boolean worldsLoaded;
    private static final Map<String, FaviconTexture> WORLD_ICONS = new HashMap<>();

    /** Minecraft's world and server lists share these texture names and release them on closing: read the icons again. */
    private static void dropIcons() {
        WORLD_ICONS.values().forEach(FaviconTexture::close);
        WORLD_ICONS.clear();
        SERVER_ICONS.values().forEach(FaviconTexture::close);
        SERVER_ICONS.clear();
    }

    public static void loadWorlds() {
        dropIcons();
        Minecraft mc = Minecraft.getInstance();
        try {
            var src = mc.getLevelSource();
            src.loadLevelSummaries(src.findLevelCandidates()).thenAccept(list -> {
                List<LevelSummary> l = new ArrayList<>(list);
                l.removeIf(s -> s.isDisabled());
                l.sort((a, b) -> Long.compare(b.getLastPlayed(), a.getLastPlayed()));
                worlds = l;
                worldsLoaded = true;
            });
        } catch (Exception e) {
            worldsLoaded = true;
        }
    }

    /** The world's icon (its screenshot), or null when it has none. */
    public static Identifier worldIcon(LevelSummary s) {
        Minecraft mc = Minecraft.getInstance();
        FaviconTexture f = WORLD_ICONS.get(s.getLevelId());
        if (f == null) {
            f = FaviconTexture.forWorld(mc.getTextureManager(), s.getLevelId());
            WORLD_ICONS.put(s.getLevelId(), f);
            Path icon = s.getIcon();
            try {
                if (icon != null && Files.isRegularFile(icon)) {
                    try (var in = Files.newInputStream(icon)) {
                        f.upload(NativeImage.read(in));
                    }
                } else return null;
            } catch (Exception e) {
                return null;
            }
        }
        return f.isClosed() ? null : f.textureLocation();
    }

    /** "played today", "played yesterday", "played 3 days ago" */
    public static String played(long at) {
        if (at <= 0) return "never played";
        long days = (System.currentTimeMillis() - at) / 86_400_000L;
        return days <= 0 ? "played today" : days == 1 ? "played yesterday" : "played " + days + " days ago";
    }

    // ------------------------------------------------------------------ servers
    public record Popular(String name, String ip, String tag) {}

    /** Big public servers (no partners, no paid placements): picked for being popular and well known. */
    public static final Popular[] POPULAR = {
            new Popular("Hypixel", "mc.hypixel.net", "Minigames · SkyBlock · Bed Wars"),
            new Popular("CubeCraft", "play.cubecraft.net", "Minigames · EggWars · SkyWars"),
            new Popular("GommeHD", "gommehd.net", "Bed Wars · SkyWars · Deutsch"),
            new Popular("Wynncraft", "play.wynncraft.com", "MMORPG"),
            new Popular("ManaCube", "play.manacube.com", "Parkour · SkyBlock · Prison"),
            new Popular("Minemen Club", "minemen.club", "PvP practice"),
            new Popular("PvP Legacy", "pvplegacy.net", "PvP · duels"),
            new Popular("Complex Gaming", "hub.mc-complex.com", "Pixelmon · Survival"),
    };

    private static ServerStatusPinger pinger;
    private static final Map<String, ServerData> PINGED = new HashMap<>();
    private static final Map<String, FaviconTexture> SERVER_ICONS = new HashMap<>();
    private static long pingedAt;

    /** Starts (or refreshes once a minute) the player-count pings for the public servers and your own. */
    public static void pingAll() {
        Minecraft mc = Minecraft.getInstance();
        if (pinger == null) pinger = new ServerStatusPinger();
        if (System.currentTimeMillis() - pingedAt < 60_000 && !PINGED.isEmpty()) return;
        pingedAt = System.currentTimeMillis();
        List<ServerData> all = new ArrayList<>();
        for (Popular p : POPULAR) all.add(new ServerData(p.name(), p.ip(), ServerData.Type.OTHER));
        all.addAll(saved());
        for (ServerData d : all) {
            ServerData mine = new ServerData(d.name, d.ip, ServerData.Type.OTHER);
            PINGED.put(d.ip, mine);
            net.minecraft.util.Util.ioPool().execute(() -> {
                try {
                    pinger.pingServer(mine, () -> {}, () -> {}, EventLoopGroupHolder.remote(mc.options.useNativeTransport()));
                } catch (Exception ignored) {
                    mine.ping = -1;
                }
            });
        }
    }

    public static void tick() {
        if (pinger != null) pinger.tick();
    }

    public static void stop() {
        if (pinger != null) pinger.removeAll();
    }

    /** The pinged state of a server (players, MOTD, icon), or null before the first answer. */
    public static ServerData pinged(String ip) {
        return PINGED.get(ip);
    }

    public static int online(String ip) {
        ServerData d = PINGED.get(ip);
        return d == null || d.players == null ? -1 : d.players.online();
    }

    public static Identifier serverIcon(ServerData d) {
        if (d == null || d.getIconBytes() == null) return null;
        Minecraft mc = Minecraft.getInstance();
        FaviconTexture f = SERVER_ICONS.get(d.ip);
        if (f == null) {
            f = FaviconTexture.forServer(mc.getTextureManager(), d.ip);
            SERVER_ICONS.put(d.ip, f);
            try {
                f.upload(NativeImage.read(d.getIconBytes()));
            } catch (Exception e) {
                return null;
            }
        }
        return f.isClosed() ? null : f.textureLocation();
    }

    public static List<ServerData> saved() {
        ServerList l = new ServerList(Minecraft.getInstance());
        l.load();
        List<ServerData> out = new ArrayList<>();
        for (int i = 0; i < l.size(); i++) out.add(l.get(i));
        return out;
    }

    /** Puts a public server into your server list (it is not added twice). */
    public static void addServer(String name, String ip) {
        ServerList l = new ServerList(Minecraft.getInstance());
        l.load();
        if (l.get(ip) == null) {
            l.add(new ServerData(name, ip, ServerData.Type.OTHER), false);
            l.save();
        }
    }

    // ------------------------------------------------------------------ 2.38: Add Server preview
    /** What the preview card shows while you type an address. */
    public enum Look { NONE, PINGING, ONLINE, OUTDATED, OFFLINE }

    private static ServerData preview;
    private static String previewIp = "";
    private static long typedAt, pingStart;

    /**
     * The server behind an address that is being typed: pinged once the address has not changed for 0.6 s.
     * Null while there is nothing to show.
     */
    public static ServerData preview(String address) {
        String ip = address.trim();
        long now = System.currentTimeMillis();
        if (!ip.equals(previewIp)) {
            previewIp = ip;
            typedAt = now;
            preview = null;
            return null;
        }
        if (ip.isEmpty() || !ip.matches("[A-Za-z0-9._:\\[\\]-]+")) return null;
        if (preview == null && now - typedAt > 600) {
            Minecraft mc = Minecraft.getInstance();
            if (pinger == null) pinger = new ServerStatusPinger();
            ServerData d = new ServerData("", ip, ServerData.Type.OTHER);
            d.setState(ServerData.State.PINGING);
            d.ping = -1;
            preview = d;
            pingStart = now;
            net.minecraft.util.Util.ioPool().execute(() -> {
                try {
                    pinger.pingServer(d, () -> {}, () -> d.setState(d.protocol == net.minecraft.SharedConstants.getCurrentVersion().protocolVersion()
                            ? ServerData.State.SUCCESSFUL : ServerData.State.INCOMPATIBLE), EventLoopGroupHolder.remote(mc.options.useNativeTransport()));
                } catch (Exception e) {
                    d.setState(ServerData.State.UNREACHABLE);
                }
            });
        }
        return preview;
    }

    public static Look look(ServerData d) {
        if (d == null) return Look.NONE;
        if (d.state() == ServerData.State.SUCCESSFUL) return Look.ONLINE;
        if (d.state() == ServerData.State.INCOMPATIBLE) return Look.OUTDATED;
        if (d.state() == ServerData.State.UNREACHABLE || d.status == net.minecraft.network.chat.CommonComponents.EMPTY) return Look.OFFLINE;
        return System.currentTimeMillis() - pingStart > 9000 ? Look.OFFLINE : Look.PINGING;
    }

    /** Adds a server under your own name for it (the address when the name is empty). */
    public static boolean addOwn(String name, String ip) {
        ip = ip.trim();
        if (ip.isEmpty()) return false;
        ServerList l = new ServerList(Minecraft.getInstance());
        l.load();
        if (l.get(ip) != null) return false;
        ServerData d = new ServerData(name.isBlank() ? ip : name.trim(), ip, ServerData.Type.OTHER);
        if (preview != null && ip.equals(preview.ip) && preview.getIconBytes() != null) d.setIconBytes(preview.getIconBytes());
        l.add(d, false);
        l.save();
        pingedAt = 0; // count its players with the others
        return true;
    }

    // ------------------------------------------------------------------ outfits
    /** A saved look: the chosen item of every cosmetic kind ("" = nothing). */
    public record Outfit(String name, Map<String, String> items) {}

    private static final Path OUTFITS = net.slimeclient.platform.Platform.configDir().resolve("slimeclient-outfits.json");
    private static final Gson GSON = new Gson();
    private static List<Outfit> outfits;
    public static int outfitIndex;

    public static List<Outfit> outfits() {
        if (outfits == null) {
            outfits = new ArrayList<>();
            try {
                if (Files.exists(OUTFITS)) {
                    JsonObject o = GSON.fromJson(Files.readString(OUTFITS, StandardCharsets.UTF_8), JsonObject.class);
                    for (var el : o.getAsJsonArray("outfits")) {
                        JsonObject e = el.getAsJsonObject();
                        Map<String, String> items = new HashMap<>();
                        for (var it : e.getAsJsonObject("items").entrySet()) items.put(it.getKey(), it.getValue().getAsString());
                        outfits.add(new Outfit(e.get("name").getAsString(), items));
                    }
                }
            } catch (Exception e) {
                SlimeClient.LOG.warn("Could not read outfits", e);
            }
        }
        return outfits;
    }

    /** What you wear right now, as an outfit. */
    public static Outfit current(String name) {
        Map<String, String> items = new HashMap<>();
        for (Cosmetics.Type t : Cosmetics.Type.values()) {
            String id = Cosmetics.selected(t);
            items.put(t.key, id == null ? "" : id);
        }
        return new Outfit(name, items);
    }

    public static void saveOutfit() {
        List<Outfit> l = outfits();
        l.add(current("Outfit #" + (l.size() + 1)));
        outfitIndex = l.size() - 1;
        writeOutfits();
    }

    public static void wear(Outfit o) {
        for (Cosmetics.Type t : Cosmetics.Type.values()) {
            String id = o.items().get(t.key);
            if (id == null) continue;
            Cosmetics.Entry e = id.isEmpty() ? null : t.find(id);
            if (id.isEmpty() || (e != null && e.owned())) Cosmetics.select(t, id.isEmpty() ? null : id);
        }
        Cosmetics.save();
    }

    private static void writeOutfits() {
        JsonObject root = new JsonObject();
        JsonArray arr = new JsonArray();
        for (Outfit o : outfits()) {
            JsonObject e = new JsonObject();
            e.addProperty("name", o.name());
            JsonObject items = new JsonObject();
            o.items().forEach(items::addProperty);
            e.add("items", items);
            arr.add(e);
        }
        root.add("outfits", arr);
        try {
            Files.writeString(OUTFITS, GSON.toJson(root), StandardCharsets.UTF_8);
        } catch (Exception e) {
            SlimeClient.LOG.warn("Could not save outfits", e);
        }
    }

    /** Up to {@code n} items that are in today's Item Shop and that you don't own yet. */
    public static List<Cosmetics.Entry> notOwnedInShop(int n) {
        var acc = net.slimeclient.net.SlimeNet.account;
        List<Cosmetics.Entry> out = new ArrayList<>();
        for (Cosmetics.Type t : Cosmetics.Type.values()) {
            for (Cosmetics.Entry e : t.shown()) {
                if (e.price() == null || e.owned() || acc.shop == null || !acc.inShop(t.key, e.id())) continue;
                out.add(e);
            }
        }
        // the priciest first: the eye-catchers
        out.sort((a, b) -> Integer.compare(b.price(), a.price()));
        return out.subList(0, Math.min(n, out.size()));
    }
}
