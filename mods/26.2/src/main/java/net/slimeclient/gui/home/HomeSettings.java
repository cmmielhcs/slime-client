package net.slimeclient.gui.home;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import net.slimeclient.platform.Platform;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 2.38: the main menu choices – which style (Slime Client, Legacy or Vanilla), the background scene, and whether the
 * "Prefer Vanilla Minecraft?" card was answered. Kept in config/slimeclient-home.json.
 */
public final class HomeSettings {
    private HomeSettings() {}

    public static final String SLIME = "Slime Client", LEGACY = "Legacy", VANILLA = "Vanilla";
    private static final Path FILE = Platform.configDir().resolve("slimeclient-home.json");
    private static final Gson GSON = new Gson();
    private static JsonObject data;

    private static JsonObject data() {
        if (data == null) {
            try {
                data = Files.isRegularFile(FILE) ? GSON.fromJson(Files.readString(FILE, StandardCharsets.UTF_8), JsonObject.class) : null;
            } catch (Exception e) {
                data = null;
            }
            if (data == null) data = new JsonObject();
        }
        return data;
    }

    private static String str(String k, String def) {
        var e = data().get(k);
        return e == null || !e.isJsonPrimitive() ? def : e.getAsString();
    }

    private static void set(String k, Object v) {
        if (v instanceof Boolean b) data().addProperty(k, b);
        else data().addProperty(k, String.valueOf(v));
        try {
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, GSON.toJson(data()), StandardCharsets.UTF_8);
        } catch (Exception ignored) {
        }
    }

    public static String style() {
        String s = str("style", SLIME);
        return s.equals(LEGACY) || s.equals(VANILLA) ? s : SLIME;
    }

    public static void useStyle(String s) {
        set("style", s);
    }

    public static boolean askedVanilla() {
        var e = data().get("askedVanilla");
        return e != null && e.getAsBoolean();
    }

    public static void setAskedVanilla() {
        set("askedVanilla", true);
    }

    /** The first-start setup (2.38) was finished, skipped or swapped for Minecraft's own startup – once for all versions. */
    private static final Path SETUP_DONE = Path.of(System.getProperty("user.home"), ".slimeclient", "setup-done");
    private static boolean devReset;

    public static boolean setupDone() {
        return !devReset && Files.exists(SETUP_DONE);
    }

    /** dev: the setup shows again (the file is left alone). */
    public static void devResetSetup() {
        devReset = true;
    }

    public static void setSetupDone() {
        if (devReset) return;
        try {
            Files.createDirectories(SETUP_DONE.getParent());
            Files.writeString(SETUP_DONE, java.time.Instant.now().toString(), StandardCharsets.UTF_8);
        } catch (Exception ignored) {
        }
    }

    public static String scene() {
        return str("scene", HomeScenes.RANDOM);
    }

    public static void useScene(String id) {
        set("scene", id);
        HomeScenes.reroll();
    }
}
