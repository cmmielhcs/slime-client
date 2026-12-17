package net.slimeclient.wire;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * SlimeWire's mod list (2.23): Fabric mods for this Minecraft version from Modrinth and CurseForge – search, and the
 * newest fitting file plus every mod it needs, downloaded and handed to {@link SlimeWire}. Same requests as the
 * launcher's pack search (CurseForge through the curse.tools mirror, its own API needs a key). Blocking – call it off
 * the render thread.
 */
public final class ModBrowser {
    private ModBrowser() {}

    public enum Source { MODRINTH, CURSEFORGE }

    public record Hit(Source source, String id, String slug, String title, String author, String description, long downloads) {
        /** Already in the game: a loaded mod with this slug as its id, or with this name. */
        public boolean installed() {
            for (var m : FabricLoader.getInstance().getAllMods()) {
                var md = m.getMetadata();
                if (md.getId().equalsIgnoreCase(slug) || md.getId().equalsIgnoreCase(slug.replace("-", "_")) || md.getName().equalsIgnoreCase(title)) return true;
            }
            return false;
        }
    }

    private static final String MODRINTH = "https://api.modrinth.com/v2";
    // curse.tools answers /v1/cf/... with a redirect to plain http – the https address of the same API is /v1/...
    private static final String CF = "https://api.curse.tools/v1";
    private static final String FABRIC_API_MR = "P7dR8mSH";
    private static final int FABRIC_API_CF = 306612, CF_FABRIC = 4, CF_MC = 432, CF_MODS = 6;
    public static final int PAGE = 20;

    public static String minecraft() {
        return FabricLoader.getInstance().getModContainer("minecraft").map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("");
    }

    // ---------------------------------------------------------------- search

    public static List<Hit> search(Source source, String query, int offset) throws Exception {
        String mc = minecraft(), q = enc(query.trim());
        List<Hit> out = new ArrayList<>();
        if (source == Source.MODRINTH) {
            String facets = enc("[[\"categories:fabric\"],[\"versions:" + mc + "\"],[\"project_type:mod\"]]");
            JsonObject r = get(MODRINTH + "/search?query=" + q + "&facets=" + facets + "&limit=" + PAGE + "&offset=" + offset
                    + "&index=" + (query.isBlank() ? "downloads" : "relevance")).getAsJsonObject();
            for (JsonElement e : r.getAsJsonArray("hits")) {
                JsonObject h = e.getAsJsonObject();
                out.add(new Hit(source, str(h, "project_id"), str(h, "slug"), str(h, "title"), str(h, "author"), str(h, "description"), h.has("downloads") ? h.get("downloads").getAsLong() : 0));
            }
        } else {
            JsonObject r = get(CF + "/mods/search?gameId=" + CF_MC + "&classId=" + CF_MODS + "&gameVersion=" + enc(mc) + "&modLoaderType=" + CF_FABRIC
                    + "&searchFilter=" + q + "&pageSize=" + PAGE + "&index=" + offset + "&sortField=" + (query.isBlank() ? 2 : 1) + "&sortOrder=desc").getAsJsonObject();
            for (JsonElement e : r.getAsJsonArray("data")) {
                JsonObject m = e.getAsJsonObject();
                JsonArray authors = m.getAsJsonArray("authors");
                String author = authors != null && !authors.isEmpty() ? str(authors.get(0).getAsJsonObject(), "name") : "";
                out.add(new Hit(source, m.get("id").getAsString(), str(m, "slug"), str(m, "name"), author, str(m, "summary"), m.has("downloadCount") ? m.get("downloadCount").getAsLong() : 0));
            }
        }
        return out;
    }

    // ---------------------------------------------------------------- download + install

    /** Downloads the mod and the mods it needs (not the ones already in the game), then puts them in with SlimeWire. */
    public static List<SlimeWire.Result> add(Hit hit, java.util.function.Consumer<String> stage) throws Exception {
        Path dir = FabricLoader.getInstance().getGameDir().resolve(".slimewire").resolve("downloads");
        Files.createDirectories(dir);
        List<Path> jars = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        fetch(hit.source(), hit.id(), hit.title(), dir, jars, seen, stage, 0);
        if (jars.isEmpty()) throw new IllegalStateException("No file of " + hit.title() + " for Fabric " + minecraft());
        stage.accept("Starting " + hit.title());
        List<List<SlimeWire.Result>> out = new ArrayList<>();
        // SlimeWire runs on the render thread (entrypoints, keys, resource reload)
        var mc = net.minecraft.client.Minecraft.getInstance();
        mc.submit(() -> {
            out.add(SlimeWire.install(jars, null));
        }).get();
        for (Path p : jars) try { Files.deleteIfExists(p); } catch (Exception ignored) {}
        return out.get(0);
    }

    /** The newest fitting file of a mod: where it is, its name and size, and the mods it needs ({source, id}). */
    private record FileInfo(String url, String name, long size, List<String[]> deps) {}

    /** null when the mod has no Fabric file for this Minecraft version. */
    private static FileInfo resolve(Source src, String id) throws Exception {
        String mc = minecraft();
        List<String[]> deps = new ArrayList<>(); // {source, id}
        if (src == Source.MODRINTH) {
            JsonArray versions = get(MODRINTH + "/project/" + id + "/version?loaders=" + enc("[\"fabric\"]") + "&game_versions=" + enc("[\"" + mc + "\"]")).getAsJsonArray();
            JsonObject v = pick(versions, "version_type", "release");
            if (v == null) return null;
            JsonObject file = null;
            for (JsonElement f : v.getAsJsonArray("files")) if (file == null || f.getAsJsonObject().get("primary").getAsBoolean()) file = f.getAsJsonObject();
            if (file == null) return null;
            for (JsonElement d : v.getAsJsonArray("dependencies")) {
                JsonObject o = d.getAsJsonObject();
                if (!"required".equals(str(o, "dependency_type")) || o.get("project_id").isJsonNull()) continue;
                String pid = str(o, "project_id");
                if (pid.equals(FABRIC_API_MR) && FabricLoader.getInstance().isModLoaded("fabric-api")) continue;
                deps.add(new String[]{"MODRINTH", pid});
            }
            return new FileInfo(str(file, "url"), str(file, "filename"), file.has("size") ? file.get("size").getAsLong() : -1, deps);
        }
        JsonArray files = get(CF + "/mods/" + id + "/files?gameVersion=" + enc(mc) + "&modLoaderType=" + CF_FABRIC + "&pageSize=20").getAsJsonObject().getAsJsonArray("data");
        JsonObject f = null;
        for (JsonElement e : files) {
            JsonObject o = e.getAsJsonObject();
            if (o.has("isAvailable") && !o.get("isAvailable").getAsBoolean()) continue;
            if (f == null || (o.get("releaseType").getAsInt() == 1 && f.get("releaseType").getAsInt() != 1)) f = o;
        }
        if (f == null) return null;
        String url = "https://www.curseforge.com/api/v1/mods/" + id + "/files/" + f.get("id").getAsString() + "/download";
        String direct = str(f, "downloadUrl");
        if (!direct.isEmpty()) url = direct;
        JsonArray ds = f.getAsJsonArray("dependencies");
        if (ds != null) for (JsonElement d : ds) {
            JsonObject o = d.getAsJsonObject();
            if (o.get("relationType").getAsInt() != 3) continue; // 3 = required
            int mid = o.get("modId").getAsInt();
            if (mid == FABRIC_API_CF && FabricLoader.getInstance().isModLoaded("fabric-api")) continue;
            deps.add(new String[]{"CURSEFORGE", String.valueOf(mid)});
        }
        return new FileInfo(url, str(f, "fileName"), f.has("fileLength") ? f.get("fileLength").getAsLong() : -1, deps);
    }

    private static void fetch(Source src, String id, String title, Path dir, List<Path> jars, Set<String> seen, java.util.function.Consumer<String> stage, int depth) throws Exception {
        if (!seen.add(src + ":" + id) || depth > 6) return;
        FileInfo fi = resolve(src, id);
        if (fi == null) {
            if (depth == 0) return;
            throw new IllegalStateException("Needs a mod that has no version for " + minecraft());
        }
        String url = fi.url(), name = fi.name();
        List<String[]> deps = fi.deps();
        stage.accept("Downloading " + (depth == 0 ? title : name));
        Path out = dir.resolve(name.replaceAll("[\\\\/:*?\"<>|]", "_"));
        download(url, out);
        // a library the game already has: not needed
        if (depth > 0 && alreadyLoaded(out)) {
            Files.deleteIfExists(out);
            return;
        }
        jars.add(out);
        for (String[] d : deps) fetch(Source.valueOf(d[0]), d[1], d[1], dir, jars, seen, stage, depth + 1);
    }

    private static boolean alreadyLoaded(Path jar) {
        try (FileSystem fs = FileSystems.newFileSystem(jar)) {
            Path fmj = fs.getPath("fabric.mod.json");
            if (!Files.exists(fmj)) return false;
            JsonObject o = JsonParser.parseString(Files.readString(fmj)).getAsJsonObject();
            return FabricLoader.getInstance().isModLoaded(str(o, "id"));
        } catch (Exception e) {
            return false;
        }
    }

    private static JsonObject pick(JsonArray list, String typeKey, String want) {
        JsonObject first = null;
        for (JsonElement e : list) {
            JsonObject o = e.getAsJsonObject();
            if (first == null) first = o;
            if (want.equals(str(o, typeKey))) return o;
        }
        return first;
    }

    // ---------------------------------------------------------------- restart check (2.34.1)

    public enum Restart { CHECKING, NO, NEEDED, UNKNOWN }

    /** Whether a mod in the list goes in live or needs a restart, and why. */
    public record Check(Restart state, String why) {}

    private static final Map<String, Check> CHECKS = new ConcurrentHashMap<>();
    private static final ExecutorService CHECKER = Executors.newFixedThreadPool(4, r -> {
        Thread t = new Thread(r, "SlimeWire check");
        t.setDaemon(true);
        return t;
    });
    private static final Check CHECKING = new Check(Restart.CHECKING, "Checking the mod…");

    /**
     * Without downloading the mod: reads only its fabric.mod.json (and those of its jar-in-jar libraries) out of the
     * jar on Modrinth / CurseForge with HTTP range requests, plus the same for the mods it needs that the game hasn't
     * got. The same rules SlimeWire uses when it adds the mod. Starts the check and answers CHECKING until it's done.
     */
    public static Check check(Hit h) {
        String k = h.source() + ":" + h.id();
        Check c = CHECKS.get(k);
        if (c != null) return c;
        CHECKS.put(k, CHECKING);
        CHECKER.execute(() -> {
            Check r;
            try {
                r = checkMod(h.source(), h.id(), new HashSet<>(), 0);
                if (r == null) r = new Check(Restart.UNKNOWN, "No file for Fabric " + minecraft());
            } catch (Throwable t) {
                r = new Check(Restart.UNKNOWN, "Couldn't check it");
            }
            CHECKS.put(k, r);
        });
        return CHECKING;
    }

    private static Check checkMod(Source src, String id, Set<String> seen, int depth) throws Exception {
        if (!seen.add(src + ":" + id) || depth > 3) return new Check(Restart.NO, "");
        FileInfo fi = resolve(src, id);
        if (fi == null) return depth == 0 ? null : new Check(Restart.UNKNOWN, "Needs a mod that has no version for " + minecraft());
        String url = fi.url().replace("://edge.forgecdn.net/", "://mediafilez.forgecdn.net/");
        RemoteZip zip = new RemoteZip(url, fi.size());
        byte[] fmj = zip.read("fabric.mod.json", 1 << 20);
        if (fmj == null) return new Check(Restart.UNKNOWN, "Not a Fabric mod");
        SlimeWire.Peek p = SlimeWire.peek(fmj);
        if (depth > 0 && FabricLoader.getInstance().isModLoaded(p.id())) return new Check(Restart.NO, ""); // a library the game has
        if (p.reason() != null) return new Check(Restart.NEEDED, depth == 0 ? p.reason() : p.reason() + " – " + p.id() + ", which it needs");
        for (String n : p.nested()) {
            byte[] inner = zip.read(n, 8 << 20);
            if (inner == null) continue;
            byte[] innerFmj = entry(inner, "fabric.mod.json");
            if (innerFmj == null) continue;
            SlimeWire.Peek q = SlimeWire.peek(innerFmj);
            if (FabricLoader.getInstance().isModLoaded(q.id())) continue;
            if (q.reason() != null) return new Check(Restart.NEEDED, q.reason() + " (" + q.id() + ")");
        }
        for (String[] d : fi.deps()) {
            Check c = checkMod(Source.valueOf(d[0]), d[1], seen, depth + 1);
            if (c.state() != Restart.NO) return c;
        }
        return new Check(Restart.NO, depth == 0 ? "Runs right away – no restart" : "");
    }

    /** One file out of a jar that is already in memory (a jar-in-jar library). */
    private static byte[] entry(byte[] jar, String name) throws Exception {
        try (java.util.zip.ZipInputStream in = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(jar))) {
            for (java.util.zip.ZipEntry e; (e = in.getNextEntry()) != null; ) if (e.getName().equals(name)) return in.readAllBytes();
        }
        return null;
    }

    /** A zip file on a web server, read in pieces (HTTP Range): the central directory, then only the entries asked for. */
    private static final class RemoteZip {
        private final String url;
        private long size;
        private byte[] whole; // when the server sends the whole file anyway
        private final Map<String, long[]> entries = new HashMap<>(); // name -> {method, compressed, size, local header offset}

        RemoteZip(String url, long size) throws Exception {
            this.url = url;
            this.size = size;
            if (size <= 0) throw new IllegalStateException("unknown size");
            long tailFrom = Math.max(0, this.size - 66_000);
            byte[] tail = range(tailFrom, this.size - 1);
            int eocd = -1;
            for (int i = tail.length - 22; i >= 0; i--) if (u32(tail, i) == 0x06054b50L) { eocd = i; break; }
            if (eocd < 0) throw new IllegalStateException("not a zip");
            long cdSize = u32(tail, eocd + 12), cdOff = u32(tail, eocd + 16);
            byte[] cd = cdOff >= tailFrom ? java.util.Arrays.copyOfRange(tail, (int) (cdOff - tailFrom), (int) (cdOff - tailFrom + cdSize)) : range(cdOff, cdOff + cdSize - 1);
            for (int p = 0; p + 46 <= cd.length && u32(cd, p) == 0x02014b50L; ) {
                int method = u16(cd, p + 10), nameLen = u16(cd, p + 28), extra = u16(cd, p + 30), comment = u16(cd, p + 32);
                String name = new String(cd, p + 46, nameLen, StandardCharsets.UTF_8);
                entries.put(name, new long[]{method, u32(cd, p + 20), u32(cd, p + 24), u32(cd, p + 42)});
                p += 46 + nameLen + extra + comment;
            }
        }

        /** The entry's bytes, or null when the jar hasn't got it (or it's bigger than max). */
        byte[] read(String name, int max) throws Exception {
            long[] e = entries.get(name);
            if (e == null || e[2] > max || e[1] > max) return null;
            byte[] head = range(e[3], e[3] + 29);
            long from = e[3] + 30 + u16(head, 26) + u16(head, 28);
            byte[] data = e[1] == 0 ? new byte[0] : range(from, from + e[1] - 1);
            if (e[0] == 0) return data;
            if (e[0] != 8) return null;
            java.util.zip.Inflater inf = new java.util.zip.Inflater(true);
            try {
                inf.setInput(data);
                byte[] out = new byte[(int) e[2]];
                int n = 0;
                while (n < out.length && !inf.finished()) {
                    int got = inf.inflate(out, n, out.length - n);
                    if (got == 0 && (inf.needsInput() || inf.needsDictionary())) break;
                    n += got;
                }
                return n == out.length ? out : java.util.Arrays.copyOf(out, n);
            } finally {
                inf.end();
            }
        }

        private byte[] range(long from, long to) throws Exception {
            if (whole != null) return java.util.Arrays.copyOfRange(whole, (int) from, (int) to + 1);
            HttpURLConnection c = open(url);
            c.setRequestProperty("Range", "bytes=" + from + "-" + to);
            for (int i = 0; i < 5 && c.getResponseCode() / 100 == 3 && c.getHeaderField("Location") != null; i++) {
                String next = URI.create(c.getURL().toString()).resolve(c.getHeaderField("Location")).toString();
                c = open(next);
                c.setRequestProperty("Range", "bytes=" + from + "-" + to);
            }
            int code = c.getResponseCode();
            try (InputStream in = c.getInputStream()) {
                if (code == 206) return in.readNBytes((int) (to - from + 1));
                if (code == 200 && size <= 24L << 20) { // no ranges here: the whole jar, kept for the next pieces
                    whole = in.readAllBytes();
                    return java.util.Arrays.copyOfRange(whole, (int) from, (int) to + 1);
                }
            }
            throw new IllegalStateException("range " + code);
        }

        private static int u16(byte[] b, int i) {
            return (b[i] & 0xFF) | (b[i + 1] & 0xFF) << 8;
        }

        private static long u32(byte[] b, int i) {
            return ((long) u16(b, i)) | ((long) u16(b, i + 2)) << 16;
        }
    }

    // ---------------------------------------------------------------- http

    private static HttpURLConnection open(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) URI.create(url).toURL().openConnection();
        c.setRequestProperty("User-Agent", "SlimeClient/" + net.slimeclient.SlimeClient.VERSION + " (SlimeWire)");
        c.setConnectTimeout(8000);
        c.setReadTimeout(20000);
        c.setInstanceFollowRedirects(true);
        return c;
    }

    /** Opens the URL and follows redirects, also to other hosts (curse.tools and CurseForge's CDN do that). */
    private static HttpURLConnection follow(String url, boolean json) throws Exception {
        HttpURLConnection c = open(url);
        if (json) c.setRequestProperty("Accept", "application/json");
        for (int i = 0; i < 5 && c.getResponseCode() / 100 == 3 && c.getHeaderField("Location") != null; i++) {
            String next = URI.create(c.getURL().toString()).resolve(c.getHeaderField("Location")).toString();
            c = open(next);
            if (json) c.setRequestProperty("Accept", "application/json");
        }
        return c;
    }

    private static JsonElement get(String url) throws Exception {
        HttpURLConnection c = follow(url, true);
        int code = c.getResponseCode();
        if (code != 200) throw new IllegalStateException((url.contains("curse") ? "CurseForge" : "Modrinth") + " answered " + code);
        try (InputStream in = c.getInputStream()) {
            return JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    private static void download(String url, Path to) throws Exception {
        HttpURLConnection c = follow(url, false);
        if (c.getResponseCode() != 200) throw new IllegalStateException("Download failed (" + c.getResponseCode() + ")");
        Path part = to.resolveSibling(to.getFileName() + ".part");
        try (InputStream in = c.getInputStream()) {
            Files.copy(in, part, StandardCopyOption.REPLACE_EXISTING);
        }
        Files.move(part, to, StandardCopyOption.REPLACE_EXISTING);
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    private static String str(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : "";
    }
}
