package net.slimeclient.util;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * The colours you pick most, shown under every colour picker. One file in your user folder
 * ({@code ~/.slimeclient/recent-colors.json}) is shared by every game version and the launcher, so the same colours
 * are one click away everywhere.
 */
public final class RecentColors {
    private RecentColors() {}

    private record Entry(int rgb, int n, long t) {}

    private static final Path FILE = Path.of(System.getProperty("user.home"), ".slimeclient", "recent-colors.json");
    private static final Gson GSON = new Gson();
    private static List<Entry> entries = new ArrayList<>();
    private static int[] top = new int[0];
    private static long checked, modified = -1;

    /** Up to five colours (0xFFRRGGBB), most used first. */
    public static synchronized int[] top() {
        long now = System.currentTimeMillis();
        if (now - checked > 2000) {
            checked = now;
            try {
                long m = Files.exists(FILE) ? Files.getLastModifiedTime(FILE).toMillis() : 0;
                if (m != modified) {
                    modified = m;
                    entries = read();
                    top = compute();
                }
            } catch (Exception ignored) {
            }
        }
        return top;
    }

    /** You picked {@code argb}. */
    public static synchronized void use(int argb) {
        top();
        int rgb = argb & 0xFFFFFF;
        List<Entry> next = new ArrayList<>();
        boolean found = false;
        for (Entry e : entries) {
            if (e.rgb == rgb) {
                next.add(new Entry(rgb, e.n + 1, System.currentTimeMillis()));
                found = true;
            } else next.add(e);
        }
        if (!found) next.add(new Entry(rgb, 1, System.currentTimeMillis()));
        next.sort(ORDER);
        entries = next.size() > 40 ? new ArrayList<>(next.subList(0, 40)) : next;
        top = compute();
        JsonArray arr = new JsonArray();
        for (Entry e : entries) {
            JsonObject o = new JsonObject();
            o.addProperty("c", String.format(Locale.ROOT, "#%06X", e.rgb));
            o.addProperty("n", e.n);
            o.addProperty("t", e.t);
            arr.add(o);
        }
        JsonObject root = new JsonObject();
        root.add("colors", arr);
        String json = GSON.toJson(root);
        Thread th = new Thread(() -> {
            try {
                Files.createDirectories(FILE.getParent());
                Files.writeString(FILE, json, StandardCharsets.UTF_8);
                synchronized (RecentColors.class) {
                    modified = Files.getLastModifiedTime(FILE).toMillis();
                }
            } catch (Exception ignored) {
            }
        }, "Slime recent colours");
        th.setDaemon(true);
        th.start();
    }

    private static final Comparator<Entry> ORDER = Comparator.comparingInt((Entry e) -> -e.n).thenComparingLong(e -> -e.t);

    private static int[] compute() {
        List<Entry> sorted = new ArrayList<>(entries);
        sorted.sort(ORDER);
        int n = Math.min(5, sorted.size());
        int[] out = new int[n];
        for (int i = 0; i < n; i++) out[i] = 0xFF000000 | sorted.get(i).rgb;
        return out;
    }

    private static List<Entry> read() {
        List<Entry> out = new ArrayList<>();
        try {
            if (!Files.exists(FILE)) return out;
            JsonObject root = GSON.fromJson(Files.readString(FILE, StandardCharsets.UTF_8), JsonObject.class);
            if (root == null || !root.has("colors")) return out;
            for (JsonElement el : root.getAsJsonArray("colors")) {
                JsonObject o = el.getAsJsonObject();
                String c = o.get("c").getAsString();
                if (c.length() != 7 || c.charAt(0) != '#') continue;
                out.add(new Entry(Integer.parseInt(c.substring(1), 16), o.has("n") ? o.get("n").getAsInt() : 1, o.has("t") ? o.get("t").getAsLong() : 0));
            }
        } catch (Exception ignored) {
        }
        return out;
    }
}
