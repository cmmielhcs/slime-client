package net.slimeclient.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.MinecraftClient;
import net.slimeclient.SlimeClient;
import net.slimeclient.module.HudModule;
import net.slimeclient.module.Module;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.module.Setting;

import java.io.File;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;

/** Saves which modules are on, their settings and HUD positions (config/slimeclient-1.8.9.json). */
public final class ConfigManager {
    private ConfigManager() {}

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static File file() {
        File dir = new File(MinecraftClient.getInstance().runDirectory, "config");
        dir.mkdirs();
        return new File(dir, "slimeclient-1.8.9.json");
    }

    public static void load() {
        File f = file();
        if (!f.exists()) return;
        try {
            Reader r = new InputStreamReader(new java.io.FileInputStream(f), StandardCharsets.UTF_8);
            JsonObject root = GSON.fromJson(r, JsonObject.class);
            r.close();
            for (Module m : ModuleManager.MODULES) {
                if (!root.has(m.name)) continue;
                JsonObject o = root.getAsJsonObject(m.name);
                if (o.has("enabled")) m.setEnabled(o.get("enabled").getAsBoolean());
                if (m instanceof HudModule && o.has("x")) {
                    ((HudModule) m).x = o.get("x").getAsFloat();
                    ((HudModule) m).y = o.get("y").getAsFloat();
                }
                for (Setting<?> s : m.settings) {
                    JsonElement v = o.get(s.name);
                    if (v == null) continue;
                    if (s instanceof Setting.Bool) ((Setting.Bool) s).set(v.getAsBoolean());
                    else if (s instanceof Setting.Num) ((Setting.Num) s).set(v.getAsDouble());
                    else if (s instanceof Setting.Choice) ((Setting.Choice) s).set(v.getAsString());
                    else if (s instanceof Setting.Color) {
                        Setting.Color c = (Setting.Color) s;
                        c.set(v.getAsJsonObject().get("argb").getAsInt());
                        c.rainbow = v.getAsJsonObject().get("rainbow").getAsBoolean();
                    }
                }
            }
        } catch (Exception e) {
            SlimeClient.LOG.warn("Could not read the Slime Client config", e);
        }
    }

    public static void save() {
        JsonObject root = new JsonObject();
        for (Module m : ModuleManager.MODULES) {
            JsonObject o = new JsonObject();
            o.addProperty("enabled", m.isEnabled());
            if (m instanceof HudModule) {
                o.addProperty("x", ((HudModule) m).x);
                o.addProperty("y", ((HudModule) m).y);
            }
            for (Setting<?> s : m.settings) {
                if (s instanceof Setting.Bool) o.addProperty(s.name, (Boolean) s.get());
                else if (s instanceof Setting.Num) o.addProperty(s.name, (Double) s.get());
                else if (s instanceof Setting.Choice) o.addProperty(s.name, (String) s.get());
                else if (s instanceof Setting.Color) {
                    JsonObject c = new JsonObject();
                    c.addProperty("argb", (Integer) s.get());
                    c.addProperty("rainbow", ((Setting.Color) s).rainbow);
                    o.add(s.name, c);
                }
            }
            root.add(m.name, o);
        }
        try {
            Writer w = new OutputStreamWriter(new java.io.FileOutputStream(file()), StandardCharsets.UTF_8);
            GSON.toJson(root, w);
            w.close();
        } catch (Exception e) {
            SlimeClient.LOG.warn("Could not save the Slime Client config", e);
        }
    }
}
