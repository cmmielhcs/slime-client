package net.slimeclient.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import net.slimeclient.SlimeClient;
import net.slimeclient.module.HudModule;
import net.slimeclient.module.Module;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.module.setting.Setting;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Persists module state to config/slimeclient.json. */
public final class ConfigManager {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = net.slimeclient.platform.Platform.configDir().resolve("slimeclient.json");

    /** Whether the one-time defaults (music off, view bobbing off) have been applied. */
    public static boolean defaultsApplied;

    private ConfigManager() {}

    public static void load() {
        if (!Files.exists(FILE)) return;
        try {
            JsonObject root = GSON.fromJson(Files.readString(FILE, StandardCharsets.UTF_8), JsonObject.class);
            defaultsApplied = root.has("defaultsApplied") && root.get("defaultsApplied").getAsBoolean();
            JsonObject modules = root.getAsJsonObject("modules");
            if (modules == null) return;
            for (Module m : ModuleManager.MODULES) {
                JsonObject o = modules.getAsJsonObject(m.name);
                if (o == null) continue;
                if (o.has("enabled")) m.setEnabledSilently(o.get("enabled").getAsBoolean());
                // the lyrics are now an island at the top: a place saved before it existed does not fit
                JsonObject saved = o.getAsJsonObject("settings");
                boolean oldLyrics = m == ModuleManager.LYRICS && (saved == null || !saved.has("Where"));
                if (m instanceof HudModule h && !oldLyrics) {
                    if (o.has("x")) h.rx = o.get("x").getAsFloat();
                    if (o.has("y")) h.ry = o.get("y").getAsFloat();
                }
                JsonObject s = o.getAsJsonObject("settings");
                if (s != null) for (Setting<?> st : m.settings) {
                    if (s.has(st.name)) {
                        try {
                            st.fromJson(s.get(st.name));
                        } catch (Exception ignored) {
                        }
                    }
                }
            }
        } catch (Exception e) {
            SlimeClient.LOG.warn("Could not read Slime Client config", e);
        }
    }

    public static void save() {
        JsonObject modules = new JsonObject();
        for (Module m : ModuleManager.MODULES) {
            JsonObject o = new JsonObject();
            o.addProperty("enabled", m.isEnabled());
            if (m instanceof HudModule h) {
                o.addProperty("x", h.rx);
                o.addProperty("y", h.ry);
            }
            JsonObject s = new JsonObject();
            for (Setting<?> st : m.settings) s.add(st.name, st.toJson());
            o.add("settings", s);
            modules.add(m.name, o);
        }
        JsonObject root = new JsonObject();
        root.addProperty("defaultsApplied", defaultsApplied);
        root.add("modules", modules);
        try {
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, GSON.toJson(root), StandardCharsets.UTF_8);
        } catch (Exception e) {
            SlimeClient.LOG.warn("Could not save Slime Client config", e);
        }
    }
}
