package net.slimeclient.hideout;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.slimeclient.SlimeClient;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.net.http.WebSocketHandshakeException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;
import java.util.function.Consumer;

/** One live connection to the Slime server (a hideout, or the quiet one for party pings). Messages are JSON objects. */
public final class HideoutLink implements WebSocket.Listener {
    private static HttpClient http;

    private final Consumer<JsonObject> onMessage;
    private final Consumer<String> onEnd;
    private final StringBuilder text = new StringBuilder();
    private CompletableFuture<WebSocket> last;
    private volatile WebSocket socket;
    private volatile boolean ended;

    /** {@code onEnd} gets why it ended (once), never after {@link #close}. Both are called on a network thread. */
    public HideoutLink(String path, Consumer<JsonObject> onMessage, Consumer<String> onEnd) {
        this.onMessage = onMessage;
        this.onEnd = onEnd;
        String api = System.getProperty("slimeclient.api", ""), token = System.getProperty("slimeclient.token", "");
        try {
            synchronized (HideoutLink.class) {
                if (http == null) http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).connectTimeout(Duration.ofSeconds(8)).build();
            }
            URI uri = URI.create(api.replaceFirst("^http", "ws") + path + (path.contains("?") ? "&" : "?") + "token=" + URLEncoder.encode(token, StandardCharsets.UTF_8));
            last = http.newWebSocketBuilder().connectTimeout(Duration.ofSeconds(10)).buildAsync(uri, this);
            last.whenComplete((ws, err) -> {
                if (err != null) end(why(err));
                else {
                    socket = ws;
                    if (ended) ws.abort();
                }
            });
        } catch (Throwable t) {
            SlimeClient.LOG.warn("Slime live connection", t);
            end("Could not reach the Slime server.");
        }
    }

    private static String why(Throwable t) {
        Throwable c = t instanceof CompletionException && t.getCause() != null ? t.getCause() : t;
        if (c instanceof WebSocketHandshakeException h) return switch (h.getResponse().statusCode()) {
            case 401 -> "Start Minecraft from the Slime launcher to use hideouts.";
            case 403 -> "This hideout is not open for you.";
            case 404 -> "That hideout does not exist.";
            case 409 -> "This hideout is full right now.";
            default -> "The hideout could not be loaded. Try again in a moment.";
        };
        return "Could not reach the Slime server.";
    }

    private synchronized void end(String why) {
        if (ended) return;
        ended = true;
        onEnd.accept(why);
    }

    public synchronized void send(JsonObject o) {
        if (ended || last == null) return;
        String s = o.toString();
        // one after the other: the next message may only start when the one before is out
        last = last.thenCompose(ws -> ws.sendText(s, true));
        last.exceptionally(e -> {
            end("The connection to the hideout was lost.");
            return null;
        });
    }

    public void close() {
        ended = true;
        WebSocket ws = socket;
        if (ws != null) {
            synchronized (this) {
                last = last.thenCompose(w -> w.sendClose(WebSocket.NORMAL_CLOSURE, "")).whenComplete((w, e) -> ws.abort());
            }
        }
    }

    @Override
    public CompletionStage<?> onText(WebSocket ws, CharSequence part, boolean lastPart) {
        text.append(part);
        if (lastPart) {
            String s = text.toString();
            text.setLength(0);
            try {
                if (!ended) onMessage.accept(JsonParser.parseString(s).getAsJsonObject());
            } catch (Throwable t) {
                SlimeClient.LOG.warn("Slime live message", t);
            }
        }
        ws.request(1);
        return null;
    }

    @Override
    public CompletionStage<?> onClose(WebSocket ws, int code, String reason) {
        end("The connection to the hideout was closed.");
        return null;
    }

    @Override
    public void onError(WebSocket ws, Throwable error) {
        end("The connection to the hideout was lost.");
    }
}
