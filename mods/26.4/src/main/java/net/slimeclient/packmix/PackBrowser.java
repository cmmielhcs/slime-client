package net.slimeclient.packmix;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.slimeclient.cosmetic.NametagFx;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Custom Pick's engine: every resource pack on Modrinth and CurseForge, without installing any. The catalogue comes from
 * their search APIs; each pack's zip is looked into over HTTP range requests (RemoteZip) – what it changes (items,
 * blocks, HUD, particles …) and single textures for the previews, their colour and resolution. Everything read is cached
 * on disk. PackPickScreen is the screen; a pick lands in PackMixer.choice like any local pack's.
 */
public final class PackBrowser {
    private static final String MR = "https://api.modrinth.com/v2", CF = "https://api.curse.tools/v1";
    private static final int MR_PAGE = 100, CF_PAGE = 50, CF_CAP = 10000;

    public enum Site {
        MODRINTH("Modrinth", "mr"), CURSEFORGE("CurseForge", "cf");
        public final String label, code;

        Site(String label, String code) {
            this.label = label;
            this.code = code;
        }
    }

    public enum Sort {
        TRENDING("Trending", "follows", 2), DOWNLOADS("Downloads", "downloads", 6), NEW("New", "newest", 11);
        public final String label, mr;
        public final int cf;

        Sort(String label, String mr, int cf) {
            this.label = label;
            this.mr = mr;
            this.cf = cf;
        }
    }

    /** The colour filter's buckets. */
    public static final String[] COLOURS = {"red", "orange", "yellow", "green", "cyan", "blue", "purple", "pink", "white", "gray", "black"};
    public static final int[] SWATCH = {0xFFE5484D, 0xFFF5883A, 0xFFF3D23B, 0xFF5BC75B, 0xFF3CC8D8, 0xFF3D7BE6, 0xFF9B5DE5, 0xFFF06BB5, 0xFFF1F1F1, 0xFF8A8F8C, 0xFF262626};

    /** One pack on Modrinth / CurseForge. */
    public static final class Pack {
        public final Site site;
        public final String id, title, author, url;
        public final long size, downloads;
        /** 0 not looked at, 1 waiting, 2 looking, 3 done, 4 could not be read */
        public volatile int state;
        /** What it changes: item ids and effect ids ("fx:crosshair"). */
        public volatile Set<String> has = Set.of();

        Pack(Site site, String id, String title, String author, String url, long size, long downloads) {
            this.site = site;
            this.id = id;
            this.title = title;
            this.author = author;
            this.url = url;
            this.size = size;
            this.downloads = downloads;
        }

        public String key() {
            return "online:" + site.code + ":" + id;
        }

        public PackMixer.Online online() {
            return new PackMixer.Online(title, author, url, size, site.label);
        }
    }

    /**
     * A filter chip: a group of item / effect ids. "@_sword" = every material's sword (wooden_sword … netherite_sword),
     * "*_wool" = every item ending in _wool, "fx:…" = an effect.
     */
    public record Group(String name, String... ids) {
        public boolean materials() {
            for (String i : ids) if (i.startsWith("@")) return true;
            return false;
        }
    }

    public record Category(String name, List<Group> groups) {}

    public static final String[] MATERIALS = {"diamond", "netherite", "iron", "golden", "stone", "wooden", "copper", "leather", "chainmail"};

    public static final List<Category> CATEGORIES = List.of(
            new Category("Combat", List.of(new Group("Swords", "@_sword"), new Group("Axes", "@_axe"), new Group("Bows", "bow"),
                    new Group("Crossbows", "crossbow"), new Group("Tridents", "trident"), new Group("Maces", "mace"), new Group("Shields", "shield"),
                    new Group("Arrows", "arrow", "spectral_arrow", "tipped_arrow"), new Group("End crystals", "end_crystal"),
                    new Group("Armor", "@_helmet", "@_chestplate", "@_leggings", "@_boots"), new Group("Elytra", "elytra"))),
            new Category("Tools", List.of(new Group("Pickaxes", "@_pickaxe"), new Group("Shovels", "@_shovel"), new Group("Hoes", "@_hoe"),
                    new Group("Shears", "shears"), new Group("Compass & clock", "compass", "recovery_compass", "clock"))),
            new Category("Items", List.of(new Group("Gapples", "golden_apple", "enchanted_golden_apple"), new Group("Pearls", "ender_pearl"),
                    new Group("Wind charges", "wind_charge"), new Group("Totem", "totem_of_undying"), new Group("Rockets", "firework_rocket"),
                    new Group("Potions", "potion", "splash_potion", "lingering_potion"),
                    new Group("Food", "cooked_beef", "cooked_porkchop", "golden_carrot", "bread", "steak"), new Group("Rods", "fishing_rod"),
                    new Group("Snowballs and eggs", "snowball", "egg"), new Group("Buckets", "bucket", "water_bucket", "lava_bucket"),
                    new Group("Flint and steel", "flint_and_steel"), new Group("XP bottles", "experience_bottle"), new Group("Eyes of ender", "ender_eye"))),
            new Category("Blocks", List.of(new Group("Wool", "*_wool"), new Group("Glass", "glass", "*_stained_glass"), new Group("Ores", "*_ore"),
                    new Group("Planks", "*_planks"), new Group("Stone", "stone", "cobblestone", "deepslate", "andesite"),
                    new Group("Obsidian", "obsidian", "crying_obsidian"), new Group("TNT", "tnt"), new Group("Beds", "*_bed"),
                    new Group("Concrete", "*_concrete"), new Group("Terracotta", "*_terracotta"), new Group("Logs", "*_log"))),
            new Category("HUD", List.of(new Group("Crosshair", "fx:crosshair"), new Group("Hotbar", "fx:hotbar"), new Group("Hearts", "fx:hearts"),
                    new Group("Hunger", "fx:hunger"), new Group("XP bar", "fx:xp"))),
            new Category("GUI", List.of(new Group("Inventory", "fx:inventory"), new Group("Font", "fx:font"), new Group("Menu background", "fx:panorama"),
                    new Group("Pumpkin", "fx:pumpkin"))),
            new Category("World", List.of(new Group("Sky", "fx:sky"), new Group("Fire", "fx:fire"), new Group("Water", "fx:water"),
                    new Group("Glint", "fx:glint"), new Group("Crits", "fx:crit"), new Group("Sweep", "fx:sweep"), new Group("Explosions", "fx:explosion"),
                    new Group("Totem pop", "fx:totem"), new Group("Worn armor", "fx:armor"), new Group("Sounds", "fx:sounds"))));

    private static final Map<String, List<String>> EXPANDED = new ConcurrentHashMap<>();

    /** A group's real ids (every material, or only one; patterns filled in from the item list). */
    public static List<String> ids(Group g, String material) {
        return EXPANDED.computeIfAbsent(g.name() + "|" + material, k -> {
            Set<String> items = PackMixer.itemIdSet();
            List<String> out = new ArrayList<>();
            for (String i : g.ids()) {
                if (i.startsWith("@")) {
                    for (String m : MATERIALS) if ((material == null || material.equals(m)) && items.contains(m + i.substring(1))) out.add(m + i.substring(1));
                } else if (i.startsWith("*")) {
                    for (String id : items) if (id.endsWith(i.substring(1))) out.add(id);
                } else if (i.startsWith("fx:") || items.contains(i)) out.add(i);
            }
            return out;
        });
    }

    /** Materials there are for a group (for its material chips). */
    public static List<String> materials(Group g) {
        List<String> out = new ArrayList<>();
        for (String m : MATERIALS) if (!ids(g, m).isEmpty()) out.add(m);
        return out;
    }

    // ---------------------------------------------------------------- the catalogue
    private static final Map<String, Pack> KNOWN = new ConcurrentHashMap<>();
    private static final List<Pack> list = Collections.synchronizedList(new ArrayList<>());
    private static final Set<String> titles = Collections.synchronizedSet(new HashSet<>());
    private static volatile int generation;
    private static volatile boolean loading;
    private static int mrOffset, cfIndex;
    public static volatile int mrTotal = -1, cfTotal = -1;
    public static volatile String error;
    private static Sort sort = Sort.TRENDING;
    private static String query = "";
    private static Site only;

    private static ThreadPoolExecutor pool(int n, String name) {
        AtomicInteger c = new AtomicInteger();
        ThreadPoolExecutor p = new ThreadPoolExecutor(n, n, 30, TimeUnit.SECONDS, new LinkedBlockingQueue<>(), r -> {
            Thread t = new Thread(r, name + "-" + c.incrementAndGet());
            t.setDaemon(true);
            t.setPriority(Thread.NORM_PRIORITY - 1);
            return t;
        });
        p.allowCoreThreadTimeOut(true);
        return p;
    }

    private static final ThreadPoolExecutor SCAN = pool(12, "SlimePackScan"), THUMBS = pool(8, "SlimePackThumb"), CATALOG = pool(1, "SlimePackList");

    private PackBrowser() {
    }

    /** The packs found so far, in the catalogue's order. */
    public static List<Pack> packs() {
        synchronized (list) {
            return new ArrayList<>(list);
        }
    }

    public static boolean loading() {
        return loading;
    }

    /** Packs still waiting to be looked into. */
    public static int pending() {
        return SCAN.getQueue().size() + SCAN.getActiveCount();
    }

    /** Is there more to load? */
    public static boolean more() {
        return (only != Site.CURSEFORGE && (mrTotal < 0 || mrOffset < mrTotal)) || (only != Site.MODRINTH && (cfTotal < 0 || cfIndex < Math.min(cfTotal, CF_CAP)));
    }

    /** Starts over with another order / search / site (packs looked into before stay known). */
    public static void reset(Sort s, String q, Site site) {
        generation++;
        sort = s;
        query = q == null ? "" : q.trim();
        only = site;
        mrOffset = 0;
        cfIndex = 0;
        mrTotal = -1;
        cfTotal = -1;
        error = null;
        list.clear();
        titles.clear();
        List<Runnable> dropped = new ArrayList<>();
        SCAN.getQueue().drainTo(dropped);
        for (Runnable r : dropped) if (r instanceof ScanTask t && t.pack.state == 1) t.pack.state = 0;
        loading = false;
        loadMore();
    }

    /** The next page from each site (in the background). */
    public static void loadMore() {
        if (loading || !more()) return;
        loading = true;
        int gen = generation;
        Sort s = sort;
        String q = query;
        Site o = only;
        int mo = mrOffset, ci = cfIndex;
        CATALOG.execute(() -> {
            List<Pack> mr = List.of(), cf = List.of();
            try {
                if (o != Site.CURSEFORGE && (mrTotal < 0 || mo < mrTotal)) mr = modrinth(s, q, mo, gen);
            } catch (Throwable t) {
                if (gen == generation) error = "Modrinth can't be reached";
                if (gen == generation) mrTotal = 0;
            }
            try {
                if (o != Site.MODRINTH && (cfTotal < 0 || ci < Math.min(cfTotal, CF_CAP))) cf = curseforge(s, q, ci, gen);
            } catch (Throwable t) {
                if (gen == generation) error = error == null ? "CurseForge can't be reached" : "No connection";
                if (gen == generation) cfTotal = 0;
            }
            if (gen != generation) return;
            mrOffset = mo + MR_PAGE;
            cfIndex = ci + CF_PAGE;
            // both sites mixed: 2 from Modrinth, 1 from CurseForge (a page of each is 100 / 50)
            List<Pack> merged = new ArrayList<>();
            for (int i = 0, j = 0; i < mr.size() || j < cf.size(); ) {
                if (i < mr.size()) merged.add(mr.get(i++));
                if (i < mr.size()) merged.add(mr.get(i++));
                if (j < cf.size()) merged.add(cf.get(j++));
            }
            for (Pack p : merged) {
                String t = p.title.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
                if (!titles.add(t.isEmpty() ? p.key() : t)) continue;
                list.add(p);
                if (p.state == 0) {
                    p.state = 1;
                    SCAN.execute(new ScanTask(p));
                }
            }
            loading = false;
        });
    }

    private static List<Pack> modrinth(Sort s, String q, int offset, int gen) throws IOException {
        String facets = URLEncoder.encode("[[\"project_type:resourcepack\"]]", StandardCharsets.UTF_8);
        JsonObject r = json(MR + "/search?limit=" + MR_PAGE + "&offset=" + offset + "&index=" + s.mr + "&facets=" + facets
                + (q.isEmpty() ? "" : "&query=" + URLEncoder.encode(q, StandardCharsets.UTF_8))).getAsJsonObject();
        if (gen == generation) mrTotal = r.get("total_hits").getAsInt();
        JsonArray hits = r.getAsJsonArray("hits");
        List<String> versions = new ArrayList<>();
        for (JsonElement e : hits) {
            JsonObject h = e.getAsJsonObject();
            if (h.has("latest_version") && !h.get("latest_version").isJsonNull()) versions.add(h.get("latest_version").getAsString());
        }
        Map<String, JsonObject> file = new HashMap<>();
        if (!versions.isEmpty()) {
            JsonArray ids = new JsonArray();
            versions.forEach(ids::add);
            for (JsonElement e : json(MR + "/versions?ids=" + URLEncoder.encode(ids.toString(), StandardCharsets.UTF_8)).getAsJsonArray()) {
                JsonObject v = e.getAsJsonObject();
                JsonObject best = null;
                for (JsonElement f : v.getAsJsonArray("files")) {
                    JsonObject fo = f.getAsJsonObject();
                    if (best == null || fo.has("primary") && fo.get("primary").getAsBoolean()) best = fo;
                }
                if (best != null) file.put(v.get("project_id").getAsString(), best);
            }
        }
        List<Pack> out = new ArrayList<>();
        for (JsonElement e : hits) {
            JsonObject h = e.getAsJsonObject();
            String id = h.get("project_id").getAsString();
            JsonObject f = file.get(id);
            if (f == null || !f.get("filename").getAsString().toLowerCase(Locale.ROOT).endsWith(".zip")) continue;
            Pack p = new Pack(Site.MODRINTH, id, h.get("title").getAsString(), str(h, "author"), f.get("url").getAsString(), f.get("size").getAsLong(),
                    h.has("downloads") ? h.get("downloads").getAsLong() : 0);
            out.add(KNOWN.computeIfAbsent(p.key(), k -> p));
        }
        return out;
    }

    private static List<Pack> curseforge(Sort s, String q, int index, int gen) throws IOException {
        JsonObject r = json(CF + "/mods/search?gameId=432&classId=12&sortOrder=desc&sortField=" + s.cf + "&pageSize=" + CF_PAGE + "&index=" + index
                + (q.isEmpty() ? "" : "&searchFilter=" + URLEncoder.encode(q, StandardCharsets.UTF_8))).getAsJsonObject();
        if (gen == generation && r.has("pagination")) cfTotal = r.getAsJsonObject("pagination").get("totalCount").getAsInt();
        List<Pack> out = new ArrayList<>();
        for (JsonElement e : r.getAsJsonArray("data")) {
            JsonObject m = e.getAsJsonObject();
            JsonObject best = null;
            if (m.has("latestFiles")) for (JsonElement f : m.getAsJsonArray("latestFiles")) {
                JsonObject fo = f.getAsJsonObject();
                if (fo.has("isAvailable") && !fo.get("isAvailable").getAsBoolean()) continue;
                if (!str(fo, "fileName").toLowerCase(Locale.ROOT).endsWith(".zip")) continue;
                if (best == null || str(fo, "fileDate").compareTo(str(best, "fileDate")) > 0) best = fo;
            }
            if (best == null) continue;
            long fid = best.get("id").getAsLong();
            String url = "https://mediafilez.forgecdn.net/files/" + fid / 1000 + "/" + fid % 1000 + "/"
                    + URLEncoder.encode(best.get("fileName").getAsString(), StandardCharsets.UTF_8).replace("+", "%20");
            String author = m.has("authors") && !m.getAsJsonArray("authors").isEmpty() ? str(m.getAsJsonArray("authors").get(0).getAsJsonObject(), "name") : "";
            Pack p = new Pack(Site.CURSEFORGE, m.get("id").getAsString(), str(m, "name"), author, url, best.get("fileLength").getAsLong(),
                    m.has("downloadCount") ? m.get("downloadCount").getAsLong() : 0);
            out.add(KNOWN.computeIfAbsent(p.key(), k -> p));
        }
        return out;
    }

    private static String str(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : "";
    }

    private static JsonElement json(String url) throws IOException {
        String u = url;
        for (int hop = 0; hop < 5; hop++) {
            HttpURLConnection c = RemoteZip.connect(u);
            c.setRequestProperty("Accept", "application/json");
            int code = c.getResponseCode();
            if (code / 100 == 3 && c.getHeaderField("Location") != null) {
                u = URI.create(u).resolve(c.getHeaderField("Location")).toString();
                c.disconnect();
                continue;
            }
            if (code != 200) throw new IOException("HTTP " + code);
            try (InputStream in = c.getInputStream()) {
                return JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            }
        }
        throw new IOException("too many redirects");
    }

    // ---------------------------------------------------------------- looking into a pack
    private record ScanTask(Pack pack) implements Runnable {
        @Override
        public void run() {
            pack.state = 2;
            try {
                PackMixer.Source s = source(pack);
                Set<String> has = new HashSet<>(PackMixer.touched(s));
                for (PackMixer.Effect e : PackMixer.EFFECTS) for (String x : s.entries) if (e.has(x)) {
                    has.add(e.id());
                    break;
                }
                pack.has = has;
                pack.state = 3;
            } catch (Throwable t) {
                pack.state = 4;
            }
        }
    }

    /** The last packs opened (their file lists), so previews don't open them again. */
    private static final Map<String, PackMixer.Source> SOURCES = Collections.synchronizedMap(new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, PackMixer.Source> e) {
            return size() > 48;
        }
    });

    static PackMixer.Source source(Pack p) throws IOException {
        PackMixer.Source s = SOURCES.get(p.key());
        if (s != null) return s;
        s = PackMixer.openRemote(p.key(), p.online());
        SOURCES.put(p.key(), s);
        return s;
    }

    // ---------------------------------------------------------------- previews
    /** One pack's look of one item: the first frame (at most 64 px), its colour, resolution, whether it moves. */
    public static final class Thumb {
        /** The frames' pixels (one for a still texture), until they are uploaded. */
        volatile int[][] px;
        volatile int w, h;
        /** Animated: which frame shows, and for how many ticks, in order (from the .mcmeta). */
        volatile int[] order, ticks;
        /** The texture's real width (16, 32, 64 …). */
        public volatile int size;
        /** Index into COLOURS, -1 while unknown. */
        public volatile int colour = -1;
        public volatile boolean animated, model, done, failed;
        /** Sounds: the pack's sound files (the card plays them), else null. */
        public volatile List<String> sounds;
        volatile boolean queued;
        Object[] texs;
        public Object tex;
        public int texW, texH;

        /** The uploaded texture (an animated one's current frame), or null (still loading, or nothing to show). Render thread only. */
        public Object texture() {
            if (texs == null && px != null && NametagFx.upload != null) {
                int[][] f = px;
                Object[] t = new Object[f.length];
                for (int i = 0; i < f.length; i++) t[i] = NametagFx.upload.apply(new NametagFx.Sheet(f[i], w, h, w, h, 1, 1, 1, w));
                texs = t;
                texW = w;
                texH = h;
                px = null;
                UPLOADED.add(this);
            }
            if (texs == null) return null;
            tex = texs[frame()];
            return tex;
        }

        /** The frame to show now: plays like in game (20 ticks a second). */
        private int frame() {
            int[] o = order, k = ticks;
            if (texs.length < 2 || o == null || o.length == 0) return 0;
            int total = 0;
            for (int x : k) total += x;
            long tick = System.currentTimeMillis() / 50 % Math.max(1, total);
            for (int i = 0; i < o.length; i++) {
                tick -= k[i];
                if (tick < 0) return Math.min(texs.length - 1, o[i]);
            }
            return 0;
        }
    }

    private static final Map<String, Thumb> THUMBS_BY = new HashMap<>();
    private static final List<Thumb> UPLOADED = new ArrayList<>();

    /** The preview of an item in a pack (starts loading it). Render thread only. */
    public static Thumb thumb(Pack p, String item) {
        Thumb t = THUMBS_BY.computeIfAbsent(p.key() + "|" + item, k -> new Thumb());
        if (!t.done && !t.queued) {
            t.queued = true;
            THUMBS.execute(() -> loadThumb(t, p, item));
        }
        return t;
    }

    /** Previews waiting to load (the ones not wanted any more are dropped when the filter changes). */
    public static void dropQueuedThumbs() {
        List<Runnable> dropped = new ArrayList<>();
        THUMBS.getQueue().drainTo(dropped);
        for (Thumb t : THUMBS_BY.values()) if (!t.done) t.queued = false;
    }

    public static int thumbsPending() {
        return THUMBS.getQueue().size() + THUMBS.getActiveCount();
    }

    private static void loadThumb(Thumb t, Pack p, String item) {
        try {
            PackMixer.Source s = source(p);
            // sounds have no picture: a speaker card that plays them (before 2.34 such packs vanished from the list)
            if ("fx:sounds".equals(item)) {
                soundThumb(t, s);
                return;
            }
            String file = PackMixer.previewFile(s, item);
            // fonts: always the letters (ascii.png) when the pack has them, not some other glyph sheet
            if ("fx:font".equals(item) && file != null && !file.endsWith("/ascii.png") && s.entries.contains("assets/minecraft/textures/font/ascii.png"))
                file = "assets/minecraft/textures/font/ascii.png";
            // a real 3D model: its item model has elements of its own (not just a flat "handheld" texture)
            String model = "assets/minecraft/models/item/" + item + ".json";
            t.model = !PackMixer.isEffect(item) && s.entries.contains(model) && new String(s.read(model), StandardCharsets.UTF_8).contains("\"elements\"");
            if (file == null) {
                t.failed = true;
                return;
            }
            t.animated = s.entries.contains(file + ".mcmeta");
            BufferedImage img = ImageIO.read(new ByteArrayInputStream(s.read(file)));
            if (img == null) {
                t.failed = true;
                return;
            }
            int realSize = img.getWidth();
            boolean whole = false; // a made-up picture (letters, armor on a player): not a strip of square frames
            if ("fx:font".equals(item)) {
                // only packs that change the letters themselves show up, each with "ABCDEFG abcdefg" in its font
                if (!file.endsWith("/ascii.png") || img.getWidth() < 128 || img.getHeight() < 128) {
                    t.failed = true;
                    return;
                }
                img = fontSample(img);
                whole = true;
            } else if ("fx:armor".equals(item)) {
                BufferedImage worn = armorOnPlayer(s, file);
                if (worn == null) { // not armor a player wears (e.g. other entity textures): no card
                    t.failed = true;
                    return;
                }
                img = worn;
                whole = true;
            }
            if (whole) t.animated = false;
            int fw = img.getWidth(), fh = whole ? img.getHeight() : Math.min(img.getHeight(), fw);
            t.size = realSize;
            // an animated texture is a strip of square frames, top to bottom (at most 64 of them)
            int count = t.animated && img.getHeight() > fw ? Math.min(64, img.getHeight() / fw) : 1;
            // at most 128 px: HD textures were cut down to 64 px by dropping pixels before 2.34, which made them look
            // pixelated in the preview while they were sharp in game – now whole pixel blocks are averaged
            int k = Math.max(1, (int) Math.ceil(Math.max(fw, fh) / 128.0)), w = Math.max(1, fw / k), h = Math.max(1, fh / k);
            int[][] frames = new int[count][];
            for (int f = 0; f < count; f++) {
                int[] px = img.getRGB(0, f * fh, fw, fh, null, 0, fw);
                if (f == 0) t.colour = colour(px);
                if (k > 1) px = shrink(px, fw, fh, k, w, h);
                frames[f] = px;
            }
            if (count > 1) animation(t, s.read(file + ".mcmeta"), count);
            t.w = w;
            t.h = h;
            t.px = frames;
        } catch (Throwable x) {
            t.failed = true;
        } finally {
            t.done = true;
        }
    }

    /** Averages k×k pixel blocks (with their alpha), so big textures keep their look when made small. */
    static int[] shrink(int[] px, int fw, int fh, int k, int w, int h) {
        int[] out = new int[w * h];
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            long a = 0, r = 0, g = 0, b = 0;
            int n = 0;
            for (int dy = 0; dy < k; dy++) for (int dx = 0; dx < k; dx++) {
                int sx = x * k + dx, sy = y * k + dy;
                if (sx >= fw || sy >= fh) continue;
                int c = px[sy * fw + sx], ca = c >>> 24;
                a += ca;
                r += (long) (c >> 16 & 255) * ca;
                g += (long) (c >> 8 & 255) * ca;
                b += (long) (c & 255) * ca;
                n++;
            }
            if (a == 0 || n == 0) continue;
            out[y * w + x] = (int) (a / n) << 24 | (int) (r / a) << 16 | (int) (g / a) << 8 | (int) (b / a);
        }
        return out;
    }

    // ---------------------------------------------------------------- 2.34: font, worn armor and sound previews
    /** The font's letters "ABCDEFG" over "abcdefg", cut from its ascii.png (16×16 characters). */
    static BufferedImage fontSample(BufferedImage sheet) {
        int cw = sheet.getWidth() / 16, ch = sheet.getHeight() / 16;
        String[] rows = {"ABCDEFG", "abcdefg"};
        BufferedImage out = new BufferedImage(rows[0].length() * cw, rows.length * ch, BufferedImage.TYPE_INT_ARGB);
        for (int r = 0; r < rows.length; r++) for (int i = 0; i < rows[r].length(); i++) {
            char c = rows[r].charAt(i);
            int sx = (c % 16) * cw, sy = (c / 16) * ch;
            for (int y = 0; y < ch; y++) for (int x = 0; x < cw; x++) out.setRGB(i * cw + x, r * ch + y, sheet.getRGB(sx + x, sy + y));
        }
        return out;
    }

    private static volatile BufferedImage skin;
    private static volatile boolean skinAsked;

    /** Your own skin (from Mojang, by your name), or Steve until it has loaded / if it can't be loaded. */
    static BufferedImage skin() {
        if (!skinAsked) {
            skinAsked = true;
            THUMBS.execute(() -> {
                try {
                    String name = net.minecraft.client.Minecraft.getInstance().getUser().getName();
                    JsonObject id = json("https://api.mojang.com/users/profiles/minecraft/" + URLEncoder.encode(name, StandardCharsets.UTF_8)).getAsJsonObject();
                    JsonObject prof = json("https://sessionserver.mojang.com/session/minecraft/profile/" + id.get("id").getAsString()).getAsJsonObject();
                    for (JsonElement e : prof.getAsJsonArray("properties")) {
                        JsonObject o = e.getAsJsonObject();
                        if (!"textures".equals(o.get("name").getAsString())) continue;
                        JsonObject tex = JsonParser.parseString(new String(java.util.Base64.getDecoder().decode(o.get("value").getAsString()), StandardCharsets.UTF_8))
                                .getAsJsonObject().getAsJsonObject("textures");
                        if (tex == null || !tex.has("SKIN")) break;
                        HttpURLConnection c = (HttpURLConnection) URI.create(tex.getAsJsonObject("SKIN").get("url").getAsString().replace("http://", "https://")).toURL().openConnection();
                        c.setConnectTimeout(8000);
                        c.setReadTimeout(8000);
                        try (InputStream in = c.getInputStream()) {
                            BufferedImage img = ImageIO.read(in);
                            if (img != null && img.getWidth() == img.getHeight()) skin = img;
                        }
                    }
                } catch (Throwable ignored) {
                    // offline or no Mojang account: Steve
                }
            });
        }
        BufferedImage s = skin;
        if (s != null) return s;
        for (String path : new String[] {"assets/minecraft/textures/entity/player/wide/steve.png", "assets/minecraft/textures/entity/steve.png"}) {
            try (InputStream in = PackBrowser.class.getClassLoader().getResourceAsStream(path)) {
                if (in != null) {
                    BufferedImage img = ImageIO.read(in);
                    if (img != null) return img;
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    /** One face of a box: (u, v, w, h) in 64-wide units of `img`, drawn at (x, y) of `out` in units of `unit`, mirrored or not. */
    private static void face(BufferedImage out, int unit, BufferedImage img, int u, int v, int w, int h, int x, int y, boolean mirror) {
        if (img == null) return;
        float s = img.getWidth() / 64f;
        for (int oy = 0; oy < h * unit; oy++) for (int ox = 0; ox < w * unit; ox++) {
            int fx = mirror ? w * unit - 1 - ox : ox;
            int sx = (int) ((u + fx / (float) unit) * s), sy = (int) ((v + oy / (float) unit) * s);
            if (sx >= img.getWidth() || sy >= img.getHeight()) continue;
            int c = img.getRGB(sx, sy);
            int a = c >>> 24;
            if (a == 0) continue;
            int tx = x * unit + ox, ty = y * unit + oy;
            if (a == 255) out.setRGB(tx, ty, c);
            else {
                int d = out.getRGB(tx, ty), da = d >>> 24, na = a + da * (255 - a) / 255;
                if (na == 0) continue;
                int r = ((c >> 16 & 255) * a + (d >> 16 & 255) * da * (255 - a) / 255) / na;
                int g = ((c >> 8 & 255) * a + (d >> 8 & 255) * da * (255 - a) / 255) / na;
                int b = ((c & 255) * a + (d & 255) * da * (255 - a) / 255) / na;
                out.setRGB(tx, ty, na << 24 | r << 16 | g << 8 | b);
            }
        }
    }

    /**
     * Worn armor: your skin (or Steve) from the front, wearing the pack's armor – both layers (helmet, chestplate and
     * boots; leggings), in the new (entity/equipment) and the old (models/armor) layout.
     */
    static BufferedImage armorOnPlayer(PackMixer.Source s, String file) {
        try {
            String outer = null, inner = null;
            java.util.regex.Matcher m;
            if ((m = java.util.regex.Pattern.compile("^(.*/entity/equipment/)humanoid(?:_leggings)?/([^/]+)\\.png$").matcher(file)).matches()) {
                outer = m.group(1) + "humanoid/" + m.group(2) + ".png";
                inner = m.group(1) + "humanoid_leggings/" + m.group(2) + ".png";
            } else if ((m = java.util.regex.Pattern.compile("^(.*/models/armor/[^/]+)_layer_[12]\\.png$").matcher(file)).matches()) {
                outer = m.group(1) + "_layer_1.png";
                inner = m.group(1) + "_layer_2.png";
            } else return null;
            BufferedImage a1 = s.entries.contains(outer) ? ImageIO.read(new ByteArrayInputStream(s.read(outer))) : null;
            BufferedImage a2 = s.entries.contains(inner) ? ImageIO.read(new ByteArrayInputStream(s.read(inner))) : null;
            if (a1 == null && a2 == null) return null;
            BufferedImage body = skin();
            int unit = Math.max(1, Math.max(body == null ? 1 : body.getWidth() / 64, Math.max(a1 == null ? 1 : a1.getWidth() / 64, a2 == null ? 1 : a2.getWidth() / 64)));
            unit = Math.min(unit, 4);
            BufferedImage out = new BufferedImage(16 * unit, 32 * unit, BufferedImage.TYPE_INT_ARGB);
            if (body != null) {
                boolean modern = body.getHeight() >= body.getWidth();
                face(out, unit, body, 8, 8, 8, 8, 4, 0, false); // head
                face(out, unit, body, 20, 20, 8, 12, 4, 8, false); // body
                face(out, unit, body, 44, 20, 4, 12, 0, 8, false); // right arm
                face(out, unit, body, 4, 20, 4, 12, 4, 20, false); // right leg
                if (modern) {
                    face(out, unit, body, 36, 52, 4, 12, 12, 8, false); // left arm
                    face(out, unit, body, 20, 52, 4, 12, 8, 20, false); // left leg
                    face(out, unit, body, 40, 8, 8, 8, 4, 0, false); // hat
                    face(out, unit, body, 20, 36, 8, 12, 4, 8, false); // jacket
                    face(out, unit, body, 44, 36, 4, 12, 0, 8, false);
                    face(out, unit, body, 52, 52, 4, 12, 12, 8, false);
                    face(out, unit, body, 4, 36, 4, 12, 4, 20, false);
                    face(out, unit, body, 4, 52, 4, 12, 8, 20, false);
                } else {
                    face(out, unit, body, 44, 20, 4, 12, 12, 8, true);
                    face(out, unit, body, 4, 20, 4, 12, 8, 20, true);
                    face(out, unit, body, 40, 8, 8, 8, 4, 0, false);
                }
            }
            // leggings under the chestplate and boots
            face(out, unit, a2, 20, 20, 8, 12, 4, 8, false);
            face(out, unit, a2, 4, 20, 4, 12, 4, 20, false);
            face(out, unit, a2, 4, 20, 4, 12, 8, 20, true);
            face(out, unit, a1, 4, 20, 4, 12, 4, 20, false); // boots
            face(out, unit, a1, 4, 20, 4, 12, 8, 20, true);
            face(out, unit, a1, 20, 20, 8, 12, 4, 8, false); // chestplate
            face(out, unit, a1, 44, 20, 4, 12, 0, 8, false);
            face(out, unit, a1, 44, 20, 4, 12, 12, 8, true);
            face(out, unit, a1, 8, 8, 8, 8, 4, 0, false); // helmet
            return out;
        } catch (Throwable x) {
            return null;
        }
    }

    /** Sounds: which sound files the pack has (most familiar ones first) and a speaker picture for its card. */
    private static void soundThumb(Thumb t, PackMixer.Source s) {
        List<String> found = new ArrayList<>();
        for (String e : s.entries) if (e.endsWith(".ogg") && e.contains("/sounds/")) found.add(e);
        if (found.isEmpty()) {
            t.failed = true;
            return;
        }
        String[] first = {"/damage/hit", "/entity/player/hurt", "/random/orb", "/random/bow", "/random/click", "/ui/button/click", "/random/levelup", "/random/break",
                "/entity/generic/explode", "/random/explode", "/dig/", "/step/"};
        found.sort((a, b) -> {
            int ia = rank(a, first), ib = rank(b, first);
            return ia != ib ? Integer.compare(ia, ib) : a.compareTo(b);
        });
        t.sounds = found;
        int S = 64;
        BufferedImage img = new BufferedImage(S, S, BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics2D g = img.createGraphics();
        g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new java.awt.Color(0x7CFF6B));
        g.fillPolygon(new int[] {10, 22, 36, 36, 22, 10}, new int[] {24, 24, 12, 52, 40, 40}, 6);
        g.setStroke(new java.awt.BasicStroke(4.5f, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND));
        g.drawArc(30, 20, 16, 24, -50, 100);
        g.drawArc(28, 11, 28, 42, -50, 100);
        g.dispose();
        t.size = 0;
        t.w = S;
        t.h = S;
        t.px = new int[][] {img.getRGB(0, 0, S, S, null, 0, S)};
    }

    private static int rank(String s, String[] first) {
        for (int i = 0; i < first.length; i++) if (s.contains(first[i])) return i;
        return first.length;
    }

    private static final Map<String, Integer> NEXT_SOUND = new ConcurrentHashMap<>();
    private static volatile javax.sound.sampled.Clip playing;

    /** Plays the pack's next sound (each click the next one); returns its short name, or null. */
    public static String playNext(Pack p, Thumb t) {
        List<String> list = t.sounds;
        if (list == null || list.isEmpty()) return null;
        int i = NEXT_SOUND.merge(p.key(), 1, Integer::sum) - 1;
        String file = list.get(Math.floorMod(i, list.size()));
        THUMBS.execute(() -> {
            try {
                play(source(p).read(file));
            } catch (Throwable ignored) {
            }
        });
        String n = file.substring(file.indexOf("/sounds/") + 8);
        return n.endsWith(".ogg") ? n.substring(0, n.length() - 4) : n;
    }

    /** An .ogg (Vorbis) through stb_vorbis (LWJGL, in every Minecraft) and Java's own audio output. */
    private static void play(byte[] ogg) throws Exception {
        java.nio.ByteBuffer in = org.lwjgl.system.MemoryUtil.memAlloc(ogg.length);
        short[] pcm;
        int channels, rate;
        try {
            in.put(ogg).flip();
            try (org.lwjgl.system.MemoryStack st = org.lwjgl.system.MemoryStack.stackPush()) {
                java.nio.IntBuffer ch = st.mallocInt(1), sr = st.mallocInt(1);
                java.nio.ShortBuffer out = org.lwjgl.stb.STBVorbis.stb_vorbis_decode_memory(in, ch, sr);
                if (out == null) return;
                channels = ch.get(0);
                rate = sr.get(0);
                pcm = new short[out.remaining()];
                out.get(pcm);
                org.lwjgl.system.MemoryUtil.memFree(out);
            }
        } finally {
            org.lwjgl.system.MemoryUtil.memFree(in);
        }
        byte[] bytes = new byte[pcm.length * 2];
        for (int i = 0; i < pcm.length; i++) {
            bytes[i * 2] = (byte) pcm[i];
            bytes[i * 2 + 1] = (byte) (pcm[i] >> 8);
        }
        javax.sound.sampled.AudioFormat fmt = new javax.sound.sampled.AudioFormat(rate, 16, channels, true, false);
        javax.sound.sampled.Clip old = playing;
        if (old != null) old.close();
        javax.sound.sampled.Clip clip = javax.sound.sampled.AudioSystem.getClip();
        clip.open(fmt, bytes, 0, bytes.length);
        clip.addLineListener(e -> {
            if (e.getType() == javax.sound.sampled.LineEvent.Type.STOP) clip.close();
        });
        playing = clip;
        clip.start();
    }

    /** The .mcmeta's animation: "frametime" (ticks per frame, default 1) and an optional "frames" order. */
    private static void animation(Thumb t, byte[] meta, int count) {
        int time = 1;
        List<int[]> seq = new ArrayList<>();
        try {
            JsonObject a = JsonParser.parseString(new String(meta, StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonObject("animation");
            if (a != null && a.has("frametime")) time = Math.max(1, a.get("frametime").getAsInt());
            if (a != null && a.has("frames")) for (JsonElement e : a.getAsJsonArray("frames")) {
                if (e.isJsonObject()) {
                    JsonObject o = e.getAsJsonObject();
                    seq.add(new int[] {o.get("index").getAsInt(), o.has("time") ? Math.max(1, o.get("time").getAsInt()) : time});
                } else seq.add(new int[] {e.getAsInt(), time});
            }
        } catch (Throwable ignored) {
            // a broken .mcmeta: every frame in order
        }
        if (seq.isEmpty()) for (int i = 0; i < count; i++) seq.add(new int[] {i, time});
        int[] o = new int[seq.size()], k = new int[seq.size()];
        for (int i = 0; i < o.length; i++) {
            o[i] = Math.max(0, Math.min(count - 1, seq.get(i)[0]));
            k[i] = seq.get(i)[1];
        }
        t.ticks = k;
        t.order = o;
    }

    /** The main colour of a texture: saturated pixels count more than grey handles; the dark outline doesn't count. */
    static int colour(int[] px) {
        float[] score = new float[COLOURS.length];
        float[] hsv = new float[3];
        for (int c : px) {
            if ((c >>> 24) < 128) continue;
            java.awt.Color.RGBtoHSB(c >> 16 & 255, c >> 8 & 255, c & 255, hsv);
            float h = hsv[0] * 360, s = hsv[1], v = hsv[2];
            int b;
            if (v < 0.14f) continue;
            if (s < 0.25f || v < 0.32f || s < 0.4f && v < 0.45f) b = v > 0.78f ? 8 : v < 0.3f ? 10 : 9;
            else if (h < 14 || h >= 345) b = 0;
            else if (h < 40) b = 1;
            else if (h < 68) b = 2;
            else if (h < 160) b = 3;
            else if (h < 195) b = 4;
            else if (h < 255) b = 5;
            else if (h < 290) b = 6;
            else b = 7;
            score[b] += b >= 8 ? 0.45f : 0.4f + s * v;
        }
        int best = 9;
        for (int i = 0; i < score.length; i++) if (score[i] > score[best]) best = i;
        return best;
    }

    /** Frees the preview textures (when the screen closes). */
    public static void release() {
        dropQueuedThumbs();
        for (Thumb t : UPLOADED) {
            if (t.texs != null && NametagFx.release != null) for (Object x : t.texs) NametagFx.release.accept(x);
            t.texs = null;
            t.tex = null;
        }
        UPLOADED.clear();
        // loads again (from the disk cache) next time
        THUMBS_BY.clear();
    }
}
