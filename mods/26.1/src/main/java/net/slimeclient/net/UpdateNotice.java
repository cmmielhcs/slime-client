package net.slimeclient.net;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.slimeclient.util.McCompat;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * A new Slime Client version while you play: the launcher writes what its updater found to
 * {@code ~/.slimeclient/update.json} (launcher/src/main/updater.js); this reads it every 20 s and shows a Slime
 * notification once per version, so nobody has to restart to find out an update is there.
 */
public final class UpdateNotice {
    private UpdateNotice() {}

    private static final Path FILE = Path.of(System.getProperty("user.home"), ".slimeclient", "update.json");
    private static long nextCheck, lastModified;
    private static String told;

    public static void tick() {
        long now = System.currentTimeMillis();
        if (now < nextCheck) return;
        nextCheck = now + 20_000;
        try {
            if (!Files.isRegularFile(FILE)) return;
            long m = Files.getLastModifiedTime(FILE).toMillis();
            if (m == lastModified) return;
            lastModified = m;
            JsonObject o = JsonParser.parseString(Files.readString(FILE)).getAsJsonObject();
            String state = o.has("state") ? o.get("state").getAsString() : "";
            String version = o.has("version") && !o.get("version").isJsonNull() ? o.get("version").getAsString() : null;
            if (version == null || version.equals(told)) return;
            if (!state.equals("available") && !state.equals("downloading") && !state.equals("ready")) return;
            told = version;
            McCompat.toast(3, "§a⬆ Update " + version + " is out!",
                    state.equals("ready") ? "Close the game and restart the launcher to install it" : "Open the Slime launcher to update");
        } catch (Exception ignored) {
            // a half-written file: read again next time
            lastModified = 0;
        }
    }
}
