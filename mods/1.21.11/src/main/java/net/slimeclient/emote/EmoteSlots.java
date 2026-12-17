package net.slimeclient.emote;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The emote wheel's slots (2.18.2): empty at first, you put the emotes you own on them yourself (the + on a slot, a
 * right-click to change one). Saved in config/slimeclient-emotewheel.json.
 */
public final class EmoteSlots {
    private EmoteSlots() {}

    public static final int COUNT = 8;
    private static final Path FILE = net.slimeclient.platform.Platform.configDir().resolve("slimeclient-emotewheel.json");
    private static Emote[] slots;

    private static void load() {
        slots = new Emote[COUNT];
        try {
            if (!Files.exists(FILE)) return;
            JsonObject o = JsonParser.parseString(Files.readString(FILE, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonArray a = o.getAsJsonArray("slots");
            for (int i = 0; i < Math.min(COUNT, a.size()); i++) {
                JsonElement e = a.get(i);
                slots[i] = e == null || e.isJsonNull() ? null : Emote.byKey(e.getAsString());
            }
        } catch (Exception e) {
            net.slimeclient.SlimeClient.LOG.warn("Could not read the emote wheel", e);
        }
    }

    /** The emote on slot {@code i}, or null for an empty one. */
    public static Emote get(int i) {
        if (slots == null) load();
        return i < 0 || i >= COUNT ? null : slots[i];
    }

    /** Puts an emote on a slot (null empties it); an emote is only on one slot, so it leaves the one it was on. */
    public static void set(int i, Emote e) {
        if (slots == null) load();
        if (i < 0 || i >= COUNT) return;
        if (e != null) for (int k = 0; k < COUNT; k++) if (slots[k] == e) slots[k] = null;
        slots[i] = e;
        save();
    }

    private static void save() {
        JsonObject o = new JsonObject();
        JsonArray a = new JsonArray();
        for (Emote e : slots) a.add(e == null ? null : e.key);
        o.add("slots", a);
        try {
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, o.toString(), StandardCharsets.UTF_8);
        } catch (Exception e) {
            net.slimeclient.SlimeClient.LOG.warn("Could not save the emote wheel", e);
        }
    }
}
