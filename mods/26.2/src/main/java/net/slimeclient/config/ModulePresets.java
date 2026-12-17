package net.slimeclient.config;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.slimeclient.SlimeClient;
import net.slimeclient.module.HudModule;
import net.slimeclient.module.Module;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.module.setting.Setting;
import net.slimeclient.net.SlimeNet;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Module presets (2.34): a set of modules that are on, and optionally each module's settings and HUD place.
 * The Slime presets come from the server (the owner edits them in game) with built-in ones as a fallback; your own ones
 * live in config/slimeclient-presets.json. A preset travels as a code: "SLIME-" + base64url(gzip(json)).
 * The data is { "modules": { name: { "e": bool, "x": f, "y": f, "s": { setting: value } } } } – x/y/s only with settings.
 */
public final class ModulePresets {
    public static final class Preset {
        public String id, name, desc;
        public JsonObject data;
        public boolean official;

        Preset(String id, String name, String desc, JsonObject data, boolean official) {
            this.id = id;
            this.name = name;
            this.desc = desc == null ? "" : desc;
            this.data = data;
            this.official = official;
        }

        public boolean hasSettings() {
            return ModulePresets.hasSettings(data);
        }

        public int count() {
            return ModulePresets.countOn(data);
        }
    }

    private static final Gson GSON = new Gson();
    private static final String PREFIX = "SLIME-";
    private static final Path FILE = net.slimeclient.platform.Platform.configDir().resolve("slimeclient-presets.json");
    /** Every module's on/off state right after start, before the config is read: the "Default" preset. */
    private static final Map<String, Boolean> DEFAULTS = new LinkedHashMap<>();
    private static List<Preset> mine;
    private static volatile List<Preset> official;
    public static volatile boolean officialFromServer, loading;
    private static long fetchedAt;

    private ModulePresets() {}

    /** Called once all modules exist and before the config is loaded. */
    public static void captureDefaults() {
        DEFAULTS.clear();
        for (Module m : ModuleManager.MODULES) DEFAULTS.put(m.name, m.isEnabled());
    }

    // ------------------------------------------------------------------ snapshot / apply
    public static JsonObject snapshot(boolean withSettings) {
        JsonObject mods = new JsonObject();
        for (Module m : ModuleManager.MODULES) {
            JsonObject o = new JsonObject();
            o.addProperty("e", m.isEnabled());
            if (withSettings) {
                if (m instanceof HudModule h) {
                    o.addProperty("x", h.rx);
                    o.addProperty("y", h.ry);
                }
                JsonObject s = new JsonObject();
                for (Setting<?> st : m.settings) s.add(st.name, st.toJson());
                o.add("s", s);
            }
            mods.add(m.name, o);
        }
        JsonObject root = new JsonObject();
        root.add("modules", mods);
        return root;
    }

    /** The same preset without settings and places. */
    public static JsonObject modulesOnly(JsonObject data) {
        JsonObject mods = new JsonObject(), src = modules(data);
        for (Map.Entry<String, JsonElement> en : src.entrySet()) {
            if (!en.getValue().isJsonObject()) continue;
            JsonObject o = new JsonObject();
            o.addProperty("e", on(en.getValue().getAsJsonObject()));
            mods.add(en.getKey(), o);
        }
        JsonObject root = new JsonObject();
        root.add("modules", mods);
        return root;
    }

    private static JsonObject modules(JsonObject data) {
        JsonObject m = data == null ? null : data.getAsJsonObject("modules");
        return m == null ? new JsonObject() : m;
    }

    private static boolean on(JsonObject o) {
        try {
            return o.has("e") && o.get("e").getAsBoolean();
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean hasSettings(JsonObject data) {
        for (Map.Entry<String, JsonElement> en : modules(data).entrySet())
            if (en.getValue().isJsonObject() && (en.getValue().getAsJsonObject().has("s") || en.getValue().getAsJsonObject().has("x"))) return true;
        return false;
    }

    public static int countOn(JsonObject data) {
        int n = 0;
        for (Map.Entry<String, JsonElement> en : modules(data).entrySet())
            if (en.getValue().isJsonObject() && on(en.getValue().getAsJsonObject()) && ModuleManager.byName(en.getKey()) != null) n++;
        return n;
    }

    /** Names of the modules the preset turns on, sorted. */
    public static List<String> onNames(JsonObject data) {
        List<String> l = new ArrayList<>();
        for (Map.Entry<String, JsonElement> en : modules(data).entrySet())
            if (en.getValue().isJsonObject() && on(en.getValue().getAsJsonObject()) && ModuleManager.byName(en.getKey()) != null) l.add(en.getKey());
        l.sort(String.CASE_INSENSITIVE_ORDER);
        return l;
    }

    /** Turns modules on/off as the preset says (and sets settings and places when it has them). Modules it does not know stay as they are. */
    public static void apply(JsonObject data, boolean inWorld) {
        JsonObject mods = modules(data);
        for (Module m : ModuleManager.MODULES) {
            JsonElement el = mods.get(m.name);
            if (el == null || !el.isJsonObject()) continue;
            JsonObject o = el.getAsJsonObject();
            JsonObject s = o.getAsJsonObject("s");
            if (s != null) for (Setting<?> st : m.settings) {
                if (!s.has(st.name)) continue;
                try {
                    st.fromJson(s.get(st.name));
                } catch (Exception ignored) {
                }
            }
            if (m instanceof HudModule h) {
                try {
                    if (o.has("x")) h.rx = o.get("x").getAsFloat();
                    if (o.has("y")) h.ry = o.get("y").getAsFloat();
                } catch (Exception ignored) {
                }
            }
            boolean want = on(o);
            if (want != m.isEnabled()) {
                if (inWorld) {
                    try {
                        m.setEnabled(want);
                    } catch (Exception e) {
                        SlimeClient.LOG.warn("Preset could not switch " + m.name, e);
                        m.setEnabledSilently(want);
                    }
                } else m.setEnabledSilently(want);
            }
        }
        ConfigManager.save();
    }

    // ------------------------------------------------------------------ codes
    public static String encode(String name, JsonObject data) {
        JsonObject root = new JsonObject();
        root.addProperty("v", 1);
        root.addProperty("n", name == null ? "" : name);
        // short form: only the modules that are on, or that carry settings
        JsonObject small = new JsonObject();
        boolean settings = hasSettings(data);
        for (Map.Entry<String, JsonElement> en : modules(data).entrySet()) {
            if (!en.getValue().isJsonObject()) continue;
            JsonObject o = en.getValue().getAsJsonObject();
            if (!settings && !on(o)) continue;
            small.add(en.getKey(), o);
        }
        root.add("m", small);
        root.addProperty("all", settings);
        try {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            try (GZIPOutputStream gz = new GZIPOutputStream(bo)) {
                gz.write(GSON.toJson(root).getBytes(StandardCharsets.UTF_8));
            }
            return PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(bo.toByteArray());
        } catch (Exception e) {
            return "";
        }
    }

    /** A preset from a code, or null when the text is not one. */
    public static Preset decode(String code) {
        if (code == null) return null;
        String c = code.trim();
        int at = c.indexOf(PREFIX);
        if (at < 0) return null;
        c = c.substring(at + PREFIX.length()).replaceAll("[^A-Za-z0-9_-]", "");
        try {
            byte[] raw = Base64.getUrlDecoder().decode(c);
            if (raw.length > 400_000) return null;
            String json;
            try (GZIPInputStream gz = new GZIPInputStream(new ByteArrayInputStream(raw))) {
                byte[] b = gz.readNBytes(2_000_000);
                json = new String(b, StandardCharsets.UTF_8);
            }
            JsonObject root = GSON.fromJson(json, JsonObject.class);
            JsonObject small = root.getAsJsonObject("m");
            if (small == null) return null;
            boolean all = root.has("all") && root.get("all").getAsBoolean();
            // a code without settings lists only the modules that are on: every other known module goes off
            JsonObject mods = new JsonObject();
            if (!all) for (Module m : ModuleManager.MODULES) {
                JsonObject o = new JsonObject();
                o.addProperty("e", false);
                mods.add(m.name, o);
            }
            for (Map.Entry<String, JsonElement> en : small.entrySet()) mods.add(en.getKey(), en.getValue());
            JsonObject data = new JsonObject();
            data.add("modules", mods);
            String n = root.has("n") ? root.get("n").getAsString() : "";
            return new Preset("code", n.isBlank() ? "Shared preset" : clip(n, 32), "", data, false);
        } catch (Exception e) {
            return null;
        }
    }

    public static String clip(String s, int max) {
        s = s == null ? "" : s.replaceAll("[\\p{Cntrl}]", "").trim();
        return s.length() > max ? s.substring(0, max) : s;
    }

    // ------------------------------------------------------------------ my presets
    public static List<Preset> mine() {
        if (mine == null) {
            mine = new ArrayList<>();
            try {
                if (Files.exists(FILE)) {
                    JsonObject root = GSON.fromJson(Files.readString(FILE, StandardCharsets.UTF_8), JsonObject.class);
                    if (root.has("servers")) for (Map.Entry<String, JsonElement> en : root.getAsJsonObject("servers").entrySet())
                        SERVERS.put(en.getKey(), en.getValue().getAsString());
                    for (JsonElement e : root.getAsJsonArray("presets")) {
                        JsonObject o = e.getAsJsonObject();
                        mine.add(new Preset(o.get("id").getAsString(), o.get("name").getAsString(), "", o.getAsJsonObject("data"), false));
                    }
                }
            } catch (Exception e) {
                SlimeClient.LOG.warn("Could not read module presets", e);
            }
        }
        return mine;
    }

    public static void saveMine() {
        JsonArray arr = new JsonArray();
        for (Preset p : mine()) {
            JsonObject o = new JsonObject();
            o.addProperty("id", p.id);
            o.addProperty("name", p.name);
            o.add("data", p.data);
            arr.add(o);
        }
        JsonObject root = new JsonObject();
        root.add("presets", arr);
        JsonObject sv = new JsonObject();
        SERVERS.forEach(sv::addProperty);
        root.add("servers", sv);
        try {
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, GSON.toJson(root), StandardCharsets.UTF_8);
        } catch (Exception e) {
            SlimeClient.LOG.warn("Could not save module presets", e);
        }
    }

    public static Preset addMine(String name, JsonObject data) {
        Preset p = new Preset(Long.toString(System.currentTimeMillis(), 36), clip(name, 32), "", data, false);
        mine().add(0, p);
        saveMine();
        return p;
    }

    // ------------------------------------------------------------------ per server (2.37)
    /** server address (lower case, no port 25565) → preset id: that preset is put on when you join the server */
    private static final Map<String, String> SERVERS = new LinkedHashMap<>();
    private static String lastServer;

    public static String host(String address) {
        if (address == null) return null;
        String h = address.trim().toLowerCase(java.util.Locale.ROOT);
        if (h.endsWith(":25565")) h = h.substring(0, h.length() - 6);
        if (h.endsWith(".")) h = h.substring(0, h.length() - 1);
        return h.isEmpty() ? null : h;
    }

    /** the server you are on right now (null in single player / menus) */
    public static String currentServer() {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.player == null || mc.hasSingleplayerServer() || mc.getCurrentServer() == null) return null;
        return host(mc.getCurrentServer().ip);
    }

    /** the servers this preset is put on for */
    public static List<String> serversOf(Preset p) {
        mine();
        List<String> l = new ArrayList<>();
        SERVERS.forEach((h, id) -> {
            if (id.equals(key(p))) l.add(h);
        });
        return l;
    }

    private static String key(Preset p) {
        return (p.official ? "slime:" : "") + p.id;
    }

    /** Puts this preset on for the given server – or takes it off again if it already is. Returns true if it is now on. */
    public static boolean toggleServer(Preset p, String host) {
        mine();
        boolean on;
        if (key(p).equals(SERVERS.get(host))) {
            SERVERS.remove(host);
            on = false;
        } else {
            SERVERS.put(host, key(p));
            on = true;
        }
        saveMine();
        return on;
    }

    public static void unbindAll(Preset p) {
        mine();
        if (SERVERS.values().removeIf(id -> id.equals(key(p)))) saveMine();
    }

    /** Every tick: when you join a server that has a preset, that preset is put on. */
    public static void serverTick(net.minecraft.client.Minecraft mc) {
        String now = currentServer();
        if (java.util.Objects.equals(now, lastServer)) return;
        lastServer = now;
        if (now == null) return;
        mine();
        String id = SERVERS.get(now);
        if (id == null) return;
        Preset found = null;
        if (id.startsWith("slime:")) {
            for (Preset p : official()) if (("slime:" + p.id).equals(id)) found = p;
        } else for (Preset p : mine()) if (p.id.equals(id)) found = p;
        if (found == null || active(found.data)) return;
        apply(found.data, true);
        net.slimeclient.util.McCompat.toast(0, "Preset \"" + found.name + "\"", "Put on for " + now);
    }

    // ------------------------------------------------------------------ Slime presets
    public static List<Preset> official() {
        List<Preset> o = official;
        if (o == null) official = o = builtIn();
        if (System.currentTimeMillis() - fetchedAt > 5 * 60_000) fetch();
        return o;
    }

    public static void fetch() {
        if (!SlimeNet.configured() || loading) return;
        loading = true;
        fetchedAt = System.currentTimeMillis();
        SlimeNet.get("/api/module-presets").whenComplete((el, err) -> {
            loading = false;
            if (err != null || el == null || !el.isJsonObject()) return;
            JsonElement arr = el.getAsJsonObject().get("presets");
            if (arr == null || !arr.isJsonArray()) {
                officialFromServer = false;
                official = builtIn();
                return;
            }
            official = parseOfficial(arr.getAsJsonArray());
            officialFromServer = true;
        });
    }

    private static List<Preset> parseOfficial(JsonArray arr) {
        List<Preset> l = new ArrayList<>();
        for (JsonElement e : arr) {
            try {
                JsonObject o = e.getAsJsonObject();
                l.add(new Preset(o.get("id").getAsString(), o.get("name").getAsString(), o.has("desc") ? o.get("desc").getAsString() : "",
                        o.getAsJsonObject("data"), true));
            } catch (Exception ignored) {
            }
        }
        return l;
    }

    /** Owner only: stores the whole list of Slime presets on the server (null = back to the built-in ones). */
    public static void publish(List<Preset> list, Consumer<String> done) {
        JsonObject body = new JsonObject();
        if (list == null) body.addProperty("reset", true);
        else {
            JsonArray arr = new JsonArray();
            for (Preset p : list) {
                JsonObject o = new JsonObject();
                o.addProperty("id", p.id);
                o.addProperty("name", p.name);
                o.addProperty("desc", p.desc);
                o.add("data", p.data);
                arr.add(o);
            }
            body.add("presets", arr);
        }
        SlimeNet.post("/api/admin/module-presets", body).whenComplete((el, err) -> {
            if (err != null) {
                done.accept(SlimeNet.errorText(err));
                return;
            }
            try {
                JsonElement arr = el.getAsJsonObject().get("presets");
                if (arr != null && arr.isJsonArray()) {
                    official = parseOfficial(arr.getAsJsonArray());
                    officialFromServer = true;
                } else {
                    official = builtIn();
                    officialFromServer = false;
                }
            } catch (Exception ignored) {
            }
            done.accept(null);
        });
    }

    /** A copy of the Slime presets the owner can change and send back. */
    public static List<Preset> officialCopy() {
        return new ArrayList<>(official());
    }

    public static Preset newOfficial(String name, String desc, JsonObject data) {
        return new Preset(Long.toString(System.currentTimeMillis(), 36), clip(name, 32), clip(desc, 80), data, true);
    }

    // ------------------------------------------------------------------ built-in Slime presets
    private static List<Preset> builtIn() {
        List<Preset> l = new ArrayList<>();
        l.add(preset("default", "Default", "Slime Client as it comes – the modules of the very first start", new String[0], new String[0]));
        l.add(preset("chill", "Chill Singleplayer", "Minimap, waypoints and comfy helpers for your own worlds",
                new String[]{"Minimap", "Coordinates", "Direction", "Clock", "Waypoints", "Shulker Preview", "Item Physics", "Smart Sort",
                        "Resource Tracker", "Session Timer", "Freelook", "Zoom", "Mob Health"},
                new String[]{"Keystrokes", "CPS", "Reach Display", "Combo Counter", "Hit Sound"}));
        l.add(preset("pvp", "PvP", "Keystrokes, CPS, reach, combo and clean visuals for fights",
                new String[]{"Keystrokes", "CPS", "FPS", "Ping", "Armor Status", "Potion Effects", "Reach Display", "Combo Counter", "Hit Color",
                        "Hit Sound", "Low Fire", "Low Shield", "No Hurt Cam", "Toggle Sprint", "Target", "Totem Particles", "Custom Crosshair",
                        "Better Hearts", "Better Armor Bar"},
                new String[]{"Item Physics", "Motion Blur", "Afterimages", "Minimap", "Spotify Lyrics", "Clock"}));
        l.add(preset("bedwars", "Bedwars", "PvP setup plus inventory, armor and TNT timer",
                new String[]{"Keystrokes", "CPS", "FPS", "Ping", "Armor Status", "Potion Effects", "Inventory HUD", "TnT Timer", "Hit Color",
                        "Low Fire", "No Hurt Cam", "Toggle Sprint", "Target", "Custom Crosshair", "Server Address"},
                new String[]{"Item Physics", "Motion Blur", "Afterimages", "Minimap", "Spotify Lyrics"}));
        l.add(preset("skyblock", "Hypixel Skyblock", "Scoreboard, inventory, item highlight and quality of life",
                new String[]{"Scoreboard", "FPS", "Ping", "Potion Effects", "Inventory HUD", "Item Highlight", "Shulker Preview", "Toggle Sprint",
                        "Freelook", "Zoom", "Session Timer", "Server Address", "Clear Weather"},
                new String[]{"Minimap", "Hit Sound", "Combo Counter", "Reach Display"}));
        l.add(preset("fps", "FPS Boost", "Heavy effects off, only what helps – for slower PCs",
                new String[]{"FPS", "Memory", "Low Fire", "Clear Weather"},
                new String[]{"Motion Blur", "Afterimages", "Item Physics", "Totem Particles", "Far Render", "Minimap", "Custom Skies", "Spotify Lyrics"}));
        l.add(preset("stream", "Streaming", "Streamer Mode hides your info, clips and keystrokes for viewers",
                new String[]{"Streamer Mode", "Clips", "Keystrokes", "CPS", "FPS", "Session Timer", "Song On Nametag"}, new String[0]));
        return l;
    }

    private static Preset preset(String id, String name, String desc, String[] on, String[] off) {
        JsonObject mods = new JsonObject();
        for (Map.Entry<String, Boolean> d : DEFAULTS.entrySet()) {
            JsonObject o = new JsonObject();
            o.addProperty("e", d.getValue());
            mods.add(d.getKey(), o);
        }
        for (String n : on) if (mods.has(n)) mods.getAsJsonObject(n).addProperty("e", true);
        for (String n : off) if (mods.has(n)) mods.getAsJsonObject(n).addProperty("e", false);
        JsonObject data = new JsonObject();
        data.add("modules", mods);
        return new Preset(id, name, desc, data, true);
    }

    /** Whether the modules match the preset right now (on/off only). */
    public static boolean active(JsonObject data) {
        JsonObject mods = modules(data);
        boolean any = false;
        for (Module m : ModuleManager.MODULES) {
            JsonElement el = mods.get(m.name);
            if (el == null || !el.isJsonObject()) continue;
            any = true;
            if (on(el.getAsJsonObject()) != m.isEnabled()) return false;
        }
        return any;
    }
}
