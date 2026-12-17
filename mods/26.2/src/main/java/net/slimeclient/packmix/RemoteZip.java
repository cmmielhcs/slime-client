package net.slimeclient.packmix;


import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import java.util.zip.Inflater;

/**
 * A resource pack zip on Modrinth's / CurseForge's CDN, read without downloading it: the central directory and single
 * files come with HTTP range requests (both CDNs answer them with 206). The directory and every file read are cached on
 * disk (config/slimeclient-packbrowser), so a pack looked at once opens instantly the next time. Blocking.
 */
public final class RemoteZip {
    static final Path CACHE = net.slimeclient.platform.Platform.configDir().resolve("slimeclient-packbrowser");
    private static final int MAX_DIR = 16 << 20, MAX_FILE = 8 << 20;

    /** method, compressed size, size, local header offset */
    private record Entry(int method, long csize, long size, long offset) {}

    public final String url;
    public final long length;
    private final Map<String, Entry> entries = new HashMap<>();

    private RemoteZip(String url, long length) {
        this.url = url;
        this.length = length;
    }

    /** The pack's file names (the pack's root folder taken off: "assets/minecraft/…", "pack.mcmeta"). */
    public java.util.Set<String> names() {
        return entries.keySet();
    }

    public boolean has(String name) {
        return entries.containsKey(name);
    }

    /** Opens a remote pack: its directory from the disk cache, or read from the CDN (and cached). */
    public static RemoteZip open(String url, long length) throws IOException {
        RemoteZip z = new RemoteZip(url, length);
        Path f = CACHE.resolve("dir").resolve(hash(url) + ".bin");
        if (Files.exists(f)) {
            try (DataInputStream in = new DataInputStream(new GZIPInputStream(Files.newInputStream(f)))) {
                if (in.readInt() == 0x534C5A31) {
                    for (int i = 0, n = in.readInt(); i < n; i++) z.entries.put(in.readUTF(), new Entry(in.readByte(), in.readLong(), in.readLong(), in.readLong()));
                    return z;
                }
            } catch (IOException ignored) {
                z.entries.clear();
            }
        }
        z.readDirectory();
        Files.createDirectories(f.getParent());
        Path part = f.resolveSibling(f.getFileName() + ".part");
        try (DataOutputStream out = new DataOutputStream(new GZIPOutputStream(Files.newOutputStream(part)))) {
            out.writeInt(0x534C5A31);
            out.writeInt(z.entries.size());
            for (var e : z.entries.entrySet()) {
                out.writeUTF(e.getKey());
                Entry v = e.getValue();
                out.writeByte(v.method);
                out.writeLong(v.csize);
                out.writeLong(v.size);
                out.writeLong(v.offset);
            }
        }
        Files.move(part, f, StandardCopyOption.REPLACE_EXISTING);
        return z;
    }

    /** True when the pack's directory is cached on disk already (opening it needs no network). */
    public static boolean cached(String url) {
        return Files.exists(CACHE.resolve("dir").resolve(hash(url) + ".bin"));
    }

    private void readDirectory() throws IOException {
        if (length < 22) throw new IOException("not a zip");
        long tailFrom = Math.max(0, length - (65536 + 22));
        byte[] tail = range(tailFrom, length - 1);
        int eocd = -1;
        for (int i = tail.length - 22; i >= 0; i--) if (u32(tail, i) == 0x06054b50L) { eocd = i; break; }
        if (eocd < 0) throw new IOException("no zip directory");
        long cdSize = u32(tail, eocd + 12), cdOff = u32(tail, eocd + 16);
        if ((cdOff == 0xFFFFFFFFL || cdSize == 0xFFFFFFFFL) && eocd >= 20 && u32(tail, eocd - 20) == 0x07064b50L) {
            // zip64: the locator points to the zip64 end record
            long z64 = u64(tail, eocd - 20 + 8);
            byte[] rec = z64 >= tailFrom ? java.util.Arrays.copyOfRange(tail, (int) (z64 - tailFrom), (int) (z64 - tailFrom) + 56) : range(z64, z64 + 55);
            cdSize = u64(rec, 40);
            cdOff = u64(rec, 48);
        }
        if (cdSize <= 0 || cdSize > MAX_DIR || cdOff + cdSize > length) throw new IOException("bad zip directory");
        byte[] cd = cdOff >= tailFrom ? java.util.Arrays.copyOfRange(tail, (int) (cdOff - tailFrom), (int) (cdOff - tailFrom + cdSize)) : range(cdOff, cdOff + cdSize - 1);
        Map<String, Entry> all = new HashMap<>();
        for (int p = 0; p + 46 <= cd.length && u32(cd, p) == 0x02014b50L; ) {
            int flags = u16(cd, p + 8), method = u16(cd, p + 10), nl = u16(cd, p + 28), xl = u16(cd, p + 30), cl = u16(cd, p + 32);
            long cs = u32(cd, p + 20), us = u32(cd, p + 24), off = u32(cd, p + 42);
            String name = new String(cd, p + 46, nl, (flags & 0x800) != 0 ? StandardCharsets.UTF_8 : StandardCharsets.ISO_8859_1).replace('\\', '/');
            // zip64 sizes / offset in the extra field
            for (int x = p + 46 + nl, end = x + xl; x + 4 <= end; ) {
                int id = u16(cd, x), sz = u16(cd, x + 2), q = x + 4;
                if (id == 1) {
                    if (us == 0xFFFFFFFFL && q + 8 <= x + 4 + sz) { us = u64(cd, q); q += 8; }
                    if (cs == 0xFFFFFFFFL && q + 8 <= x + 4 + sz) { cs = u64(cd, q); q += 8; }
                    if (off == 0xFFFFFFFFL && q + 8 <= x + 4 + sz) off = u64(cd, q);
                }
                x += 4 + sz;
            }
            if (!name.endsWith("/")) all.put(name, new Entry(method, cs, us, off));
            p += 46 + nl + xl + cl;
        }
        // packs zipped with their folder: the folder that holds pack.mcmeta (or assets/) is the root
        String root = null;
        for (String n : all.keySet()) {
            String r = n.endsWith("pack.mcmeta") && (n.length() == 11 || n.charAt(n.length() - 12) == '/') ? n.substring(0, n.length() - 11)
                    : n.contains("assets/minecraft/") ? n.substring(0, n.indexOf("assets/minecraft/")) : null;
            if (r != null && (root == null || r.length() < root.length())) root = r;
        }
        if (root == null) root = "";
        for (var e : all.entrySet()) {
            String n = e.getKey();
            if (!n.startsWith(root)) continue;
            n = n.substring(root.length());
            // only what the mixer can use: textures, models, item definitions, particles, fonts, sounds' list
            if (n.equals("pack.mcmeta") || n.equals("pack.png") || n.startsWith("assets/") && (n.endsWith(".png") || n.endsWith(".json") || n.endsWith(".mcmeta") || n.endsWith(".ogg")))
                entries.put(n, e.getValue());
        }
    }

    /** One file of the pack (cached on disk after the first read). */
    public byte[] read(String name) throws IOException {
        Entry e = entries.get(name);
        if (e == null) throw new IOException("missing " + name);
        if (e.size > MAX_FILE || e.csize > MAX_FILE) throw new IOException("too big: " + name);
        Path f = CACHE.resolve("files").resolve(hash(url + "|" + name));
        if (Files.exists(f)) return Files.readAllBytes(f);
        // the local header has its own (unknown) extra field: guess it, read again if the guess was short
        int nameLen = name.getBytes(StandardCharsets.UTF_8).length + 64;
        byte[] b = range(e.offset, Math.min(length - 1, e.offset + 30 + nameLen + 256 + e.csize));
        if (u32(b, 0) != 0x04034b50L) throw new IOException("bad entry " + name);
        int start = 30 + u16(b, 26) + u16(b, 28);
        if (start + e.csize > b.length) b = range(e.offset, e.offset + start + e.csize - 1);
        byte[] data;
        if (e.method == 0) data = java.util.Arrays.copyOfRange(b, start, (int) (start + e.csize));
        else if (e.method == 8) {
            Inflater inf = new Inflater(true);
            try {
                inf.setInput(b, start, (int) e.csize);
                data = new byte[(int) e.size];
                int n = 0;
                while (n < data.length && !inf.finished()) {
                    int k = inf.inflate(data, n, data.length - n);
                    if (k == 0 && (inf.needsInput() || inf.needsDictionary())) break;
                    n += k;
                }
                if (n != data.length) throw new IOException("short entry " + name);
            } catch (java.util.zip.DataFormatException x) {
                throw new IOException(x);
            } finally {
                inf.end();
            }
        } else throw new IOException("unsupported compression " + e.method);
        Files.createDirectories(f.getParent());
        Path part = f.resolveSibling(f.getFileName() + "." + Thread.currentThread().getId() + ".part");
        Files.write(part, data);
        Files.move(part, f, StandardCopyOption.REPLACE_EXISTING);
        return data;
    }

    // ---------------------------------------------------------------- http
    static HttpURLConnection connect(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) URI.create(url).toURL().openConnection();
        c.setRequestProperty("User-Agent", "SlimeClient/" + net.slimeclient.SlimeClient.VERSION + " (Pack Mixer)");
        c.setConnectTimeout(8000);
        c.setReadTimeout(20000);
        c.setInstanceFollowRedirects(false);
        return c;
    }

    /** Bytes from..to (inclusive) of the file, following redirects (to other hosts too). */
    private byte[] range(long from, long to) throws IOException {
        String u = url;
        for (int hop = 0; hop < 6; hop++) {
            HttpURLConnection c = connect(u);
            c.setRequestProperty("Range", "bytes=" + from + "-" + to);
            int code = c.getResponseCode();
            if (code / 100 == 3 && c.getHeaderField("Location") != null) {
                u = URI.create(u).resolve(c.getHeaderField("Location").replace(" ", "%20")).toString();
                c.disconnect();
                continue;
            }
            try (InputStream in = c.getInputStream()) {
                if (code == 206) return readAll(in, (int) (to - from + 1));
                if (code == 200 && length <= MAX_DIR) {
                    // no range support here: the whole (small) file, then the part
                    byte[] all = readAll(in, (int) length);
                    return java.util.Arrays.copyOfRange(all, (int) from, (int) Math.min(all.length, to + 1));
                }
                throw new IOException("HTTP " + code);
            }
        }
        throw new IOException("too many redirects");
    }

    private static byte[] readAll(InputStream in, int expect) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(Math.max(64, Math.min(expect, 1 << 20)));
        in.transferTo(out);
        return out.toByteArray();
    }

    static String hash(String s) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            return Integer.toHexString(s.hashCode());
        }
    }

    private static int u16(byte[] b, int i) {
        return (b[i] & 255) | (b[i + 1] & 255) << 8;
    }

    private static long u32(byte[] b, int i) {
        return (b[i] & 255L) | (b[i + 1] & 255L) << 8 | (b[i + 2] & 255L) << 16 | (b[i + 3] & 255L) << 24;
    }

    private static long u64(byte[] b, int i) {
        return u32(b, i) | u32(b, i + 4) << 32;
    }
}
