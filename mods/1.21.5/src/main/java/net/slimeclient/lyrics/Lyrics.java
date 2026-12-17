package net.slimeclient.lyrics;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.slimeclient.SlimeClient;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Synced lyrics from LRCLIB (free, no key), parsed from LRC and cached per song. */
public final class Lyrics {
    private Lyrics() {}

    public record Line(long timeMs, String text) {}

    /** A song's lines in order; empty when none were found, null while loading. */
    private static final Map<String, List<Line>> CACHE = new ConcurrentHashMap<>();
    private static final List<Line> NONE = List.of();
    /** Marks a song whose lyrics are being downloaded (compared by identity). */
    private static final List<Line> LOADING = new ArrayList<>(0);
    private static final Pattern TAG = Pattern.compile("\\[(\\d+):(\\d+(?:\\.\\d+)?)\\]");

    private static String key(MediaSession.Track t) {
        return t.artist() + "\u0000" + t.title();
    }

    /** The song's lines, or null while they are still loading (the download starts on the first call). */
    public static List<Line> get(MediaSession.Track t) {
        String k = key(t);
        if (CACHE.putIfAbsent(k, LOADING) == null) {
            Thread th = new Thread(() -> CACHE.put(k, fetch(t)), "Slime lyrics");
            th.setDaemon(true);
            th.start();
        }
        List<Line> l = CACHE.get(k);
        return l == LOADING ? null : l;
    }

    /** For tests and previews. */
    public static void put(MediaSession.Track t, String lrc) {
        CACHE.put(key(t), parse(lrc));
    }

    private static List<Line> fetch(MediaSession.Track t) {
        try {
            String q = "artist_name=" + enc(t.artist()) + "&track_name=" + enc(t.title());
            JsonElement got = http("https://lrclib.net/api/get?" + q + (t.durationMs() > 0 ? "&duration=" + Math.round(t.durationMs() / 1000.0) : ""));
            String lrc = got != null && got.isJsonObject() ? str(got.getAsJsonObject(), "syncedLyrics") : null;
            if (lrc == null) {
                // not an exact match: the first search result that has synced lyrics
                JsonElement found = http("https://lrclib.net/api/search?" + q);
                if (found != null && found.isJsonArray()) {
                    for (JsonElement e : (JsonArray) found) {
                        lrc = str(e.getAsJsonObject(), "syncedLyrics");
                        if (lrc != null) break;
                    }
                }
            }
            List<Line> lines = lrc == null ? NONE : parse(lrc);
            return lines.isEmpty() ? NONE : lines;
        } catch (Exception e) {
            SlimeClient.LOG.warn("Could not load lyrics for {} - {}", t.artist(), t.title(), e);
            return NONE;
        }
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    private static String str(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() && !o.get(k).getAsString().isBlank() ? o.get(k).getAsString() : null;
    }

    private static JsonElement http(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) URI.create(url).toURL().openConnection();
        c.setRequestProperty("User-Agent", "SlimeClient/" + SlimeClient.VERSION + " (Minecraft client lyrics)");
        c.setConnectTimeout(6000);
        c.setReadTimeout(8000);
        if (c.getResponseCode() != 200) return null;
        try (InputStream in = c.getInputStream()) {
            return JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    /** "[01:23.45] text" lines; a line may carry several time tags. */
    public static List<Line> parse(String lrc) {
        List<Line> out = new ArrayList<>();
        for (String raw : lrc.split("\n")) {
            Matcher m = TAG.matcher(raw);
            List<Long> times = new ArrayList<>();
            int end = 0;
            while (m.find()) {
                times.add(Long.parseLong(m.group(1)) * 60000 + Math.round(Double.parseDouble(m.group(2)) * 1000));
                end = m.end();
            }
            String text = raw.substring(end).trim();
            for (long t : times) out.add(new Line(t, text));
        }
        out.sort((a, b) -> Long.compare(a.timeMs(), b.timeMs()));
        return out;
    }
}
