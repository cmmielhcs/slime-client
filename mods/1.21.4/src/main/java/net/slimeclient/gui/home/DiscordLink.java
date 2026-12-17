package net.slimeclient.gui.home;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.slimeclient.net.SlimeNet;

import java.util.Locale;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * 2.39: linking Discord from the main menu, like the shop's "Link your Discord" in the launcher. The Slime server gives a
 * Discord sign-in link, it opens in the browser, and this waits until the server says the account is linked (the server
 * checks it with Discord). Linking gives the Discord cape + bandana and shows the Discord name on the profile card.
 */
public final class DiscordLink {
    private DiscordLink() {}

    private static final long TIMEOUT_MS = 15 * 60 * 1000L;
    private static ScheduledExecutorService timer;
    private static ScheduledFuture<?> poll;
    private static volatile boolean waiting;

    public static void start(Consumer<String> say) {
        Consumer<String> tell = s -> Minecraft.getInstance().execute(() -> say.accept(s));
        if (!SlimeNet.configured()) { tell.accept("Connect to the Slime server first – start the game from the Slime launcher"); return; }
        if (waiting) { tell.accept("Waiting for you to press Authorize in Discord…"); return; }
        SlimeNet.get("/api/discord/status").thenAccept(st -> {
            String name = linkedName(st);
            if (name != null) { tell.accept("Discord is linked as " + name); return; }
            SlimeNet.post("/api/discord/start", new JsonObject()).thenAccept(r -> {
                String url = r.getAsJsonObject().get("url").getAsString();
                if (!url.startsWith("https://discord.com/oauth2/authorize?") || !open(url)) {
                    tell.accept("Could not open your browser – link Discord in the launcher's shop instead");
                    return;
                }
                tell.accept("Discord opened in your browser – press Authorize there");
                waitForLink(tell);
            }).exceptionally(e -> { tell.accept(error(e)); return null; });
        }).exceptionally(e -> { tell.accept(error(e)); return null; });
    }

    private static synchronized void waitForLink(Consumer<String> tell) {
        if (timer == null) timer = Executors.newSingleThreadScheduledExecutor(r -> { Thread t = new Thread(r, "Slime Discord link"); t.setDaemon(true); return t; });
        if (poll != null) poll.cancel(false);
        waiting = true;
        long started = System.currentTimeMillis();
        poll = timer.scheduleAtFixedRate(() -> {
            if (System.currentTimeMillis() - started > TIMEOUT_MS) { stop(); tell.accept("The Discord link timed out – press the Discord button again"); return; }
            try {
                String name = linkedName(SlimeNet.get("/api/discord/status").get(10, TimeUnit.SECONDS));
                if (name != null) {
                    stop();
                    SlimeNet.refresh(); // the account now owns the Discord cape + bandana
                    tell.accept("Discord linked as " + name + " – your Discord cape and bandana are unlocked!");
                }
            } catch (Exception ignored) {
                // offline for a moment: try again on the next tick
            }
        }, 2, 2, TimeUnit.SECONDS);
    }

    private static synchronized void stop() {
        waiting = false;
        if (poll != null) poll.cancel(false);
        poll = null;
    }

    private static String linkedName(JsonElement st) {
        if (st == null || !st.isJsonObject()) return null;
        JsonElement d = st.getAsJsonObject().get("discord");
        if (d == null || !d.isJsonObject()) return null;
        JsonElement n = d.getAsJsonObject().get("name");
        return n != null && !n.isJsonNull() ? n.getAsString() : "your account";
    }

    private static String error(Throwable e) {
        Throwable c = e.getCause() != null ? e.getCause() : e;
        String m = c.getMessage();
        return m == null || m.isBlank() ? "Could not reach the Slime server" : m;
    }

    /** Opens the link in the default browser without Minecraft's version-specific helpers. */
    private static boolean open(String url) {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        try {
            if (os.contains("win")) new ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", url).start();
            else if (os.contains("mac")) new ProcessBuilder("open", url).start();
            else new ProcessBuilder("xdg-open", url).start();
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
