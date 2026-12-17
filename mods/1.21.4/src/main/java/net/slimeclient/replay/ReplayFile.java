package net.slimeclient.replay;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.GZIPInputStream;

/**
 * A Slime replay (2.32): everything the server sent while it was recorded, packet by packet, so watching it rebuilds
 * the world exactly – skins, armour with trims and dyes, elytras, items in hand, particles, sounds, chat. Plain Java,
 * no Minecraft classes.
 *
 * <pre>
 * replays/&lt;name&gt;.slr
 *   int "SLR2", int version
 *   int + bytes   meta (JSON: name, server, Minecraft version, length, markers …)
 *   int + bytes   thumbnail (PNG, may be empty)
 *   gzip          records: int time (ms), byte kind (0 configuration, 1 game), int length, bytes (packet id + data)
 * </pre>
 *
 * While recording, the records go to replays/.recording/&lt;name&gt;.rec (gzip) with a .json next to it; if the game
 * crashes, they are turned into a replay on the next start ({@link #recover}).
 */
public final class ReplayFile {
    public static final int MAGIC = 0x534C5232; // "SLR2"
    public static final int VERSION = 1;
    public static final String EXT = ".slr";
    public static final byte CONFIG = 0, GAME = 1;

    private ReplayFile() {}

    /** What's known about a replay without reading its packets. */
    public static final class Meta {
        public String name = "", server = "", mc = "", camera = "";
        public long date, duration;
        public int protocol, selfId;
        public String selfUuid = "", selfName = "";
        public boolean local;
        /** Markers: {time ms, label}. */
        public final List<Marker> markers = new ArrayList<>();
        /** Players seen in the replay (names, for the list). */
        public final List<String> players = new ArrayList<>();

        public JsonObject json() {
            JsonObject o = new JsonObject();
            o.addProperty("name", name);
            o.addProperty("server", server);
            o.addProperty("mc", mc);
            o.addProperty("protocol", protocol);
            o.addProperty("date", date);
            o.addProperty("duration", duration);
            o.addProperty("selfId", selfId);
            o.addProperty("selfUuid", selfUuid);
            o.addProperty("selfName", selfName);
            o.addProperty("local", local);
            JsonArray m = new JsonArray();
            for (Marker k : markers) {
                JsonObject e = new JsonObject();
                e.addProperty("t", k.time);
                e.addProperty("label", k.label);
                m.add(e);
            }
            o.add("markers", m);
            JsonArray p = new JsonArray();
            for (String s : players) p.add(s);
            o.add("players", p);
            return o;
        }

        public static Meta parse(String s) {
            JsonObject o = new Gson().fromJson(s, JsonObject.class);
            Meta m = new Meta();
            m.name = str(o, "name");
            m.server = str(o, "server");
            m.mc = str(o, "mc");
            m.protocol = o.has("protocol") ? o.get("protocol").getAsInt() : 0;
            m.date = o.has("date") ? o.get("date").getAsLong() : 0;
            m.duration = o.has("duration") ? o.get("duration").getAsLong() : 0;
            m.selfId = o.has("selfId") ? o.get("selfId").getAsInt() : 0;
            m.selfUuid = str(o, "selfUuid");
            m.selfName = str(o, "selfName");
            m.local = o.has("local") && o.get("local").getAsBoolean();
            if (o.has("markers")) for (var e : o.getAsJsonArray("markers")) {
                JsonObject k = e.getAsJsonObject();
                m.markers.add(new Marker(k.get("t").getAsLong(), str(k, "label")));
            }
            if (o.has("players")) for (var e : o.getAsJsonArray("players")) m.players.add(e.getAsString());
            return m;
        }

        private static String str(JsonObject o, String k) {
            return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : "";
        }
    }

    public record Marker(long time, String label) {}

    /** One packet: when, which phase, the bytes. */
    public record Record(int time, byte kind, byte[] data) {}

    // ---------------------------------------------------------------- reading

    public static final class Header {
        public Meta meta;
        public byte[] thumb;
        /** Where the gzip records start. */
        public long dataStart;
    }

    public static Header header(File f) throws IOException {
        try (RandomAccessFile in = new RandomAccessFile(f, "r")) {
            if (in.readInt() != MAGIC) throw new IOException("not a Slime replay");
            int version = in.readInt();
            if (version > VERSION) throw new IOException("made by a newer Slime Client");
            Header h = new Header();
            byte[] meta = new byte[in.readInt()];
            in.readFully(meta);
            h.meta = Meta.parse(new String(meta, StandardCharsets.UTF_8));
            int tl = in.readInt();
            h.thumb = new byte[Math.max(0, tl)];
            in.readFully(h.thumb);
            h.dataStart = in.getFilePointer();
            return h;
        }
    }

    /** The records, unpacked to a plain file for quick jumping around (deleted again when the replay closes). */
    public static final class Packets implements AutoCloseable {
        private final File raw;
        private final RandomAccessFile in;
        /** Per record: its offset in the raw file and its time. */
        public long[] offsets = new long[0];
        public int[] times = new int[0];
        public int count;

        private Packets(File raw) throws IOException {
            this.raw = raw;
            this.in = new RandomAccessFile(raw, "r");
        }

        public Record read(int i) throws IOException {
            in.seek(offsets[i]);
            int t = in.readInt();
            byte kind = in.readByte();
            byte[] b = new byte[in.readInt()];
            in.readFully(b);
            return new Record(t, kind, b);
        }

        /** The first record at or after this time. */
        public int indexAt(long ms) {
            int lo = 0, hi = count;
            while (lo < hi) {
                int mid = (lo + hi) >>> 1;
                if (times[mid] < ms) lo = mid + 1;
                else hi = mid;
            }
            return lo;
        }

        public int duration() {
            return count == 0 ? 0 : times[count - 1];
        }

        @Override
        public void close() {
            try {
                in.close();
            } catch (IOException ignored) {
            }
            raw.delete();
        }
    }

    /** Unpacks the records of a replay (progress 0..1 to the callback). */
    public static Packets unpack(File f, File tmpDir, java.util.function.DoubleConsumer progress) throws IOException {
        Header h = header(f);
        tmpDir.mkdirs();
        File raw = new File(tmpDir, "open-" + System.nanoTime() + ".raw");
        long total = Math.max(1, f.length() - h.dataStart);
        List<long[]> idx = new ArrayList<>();
        try (FileInputStream fin = new FileInputStream(f)) {
            fin.getChannel().position(h.dataStart);
            CountingStream counted = new CountingStream(new BufferedInputStream(fin, 1 << 16));
            try (DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(counted, 1 << 16), 1 << 16));
                 DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(raw), 1 << 16))) {
                long pos = 0;
                byte[] buf = new byte[1 << 16];
                int n = 0;
                while (true) {
                    int t;
                    byte kind;
                    int len;
                    try {
                        t = in.readInt();
                        kind = in.readByte();
                        len = in.readInt();
                    } catch (EOFException eof) {
                        break;
                    }
                    if (len < 0 || len > 64 << 20) throw new IOException("broken record");
                    if (buf.length < len) buf = new byte[len];
                    try {
                        in.readFully(buf, 0, len);
                    } catch (EOFException eof) {
                        break; // a recording cut off by a crash: keep what's whole
                    }
                    out.writeInt(t);
                    out.writeByte(kind);
                    out.writeInt(len);
                    out.write(buf, 0, len);
                    idx.add(new long[]{pos, t});
                    pos += 9 + len;
                    if ((++n & 1023) == 0 && progress != null) progress.accept(Math.min(1, counted.count / (double) total));
                }
            }
        } catch (IOException e) {
            raw.delete();
            throw e;
        }
        Packets p = new Packets(raw);
        p.count = idx.size();
        p.offsets = new long[p.count];
        p.times = new int[p.count];
        int last = 0;
        for (int i = 0; i < p.count; i++) {
            p.offsets[i] = idx.get(i)[0];
            last = Math.max(last, (int) idx.get(i)[1]); // never back in time
            p.times[i] = last;
        }
        return p;
    }

    private static final class CountingStream extends java.io.FilterInputStream {
        long count;

        CountingStream(InputStream in) {
            super(in);
        }

        @Override
        public int read() throws IOException {
            int b = super.read();
            if (b >= 0) count++;
            return b;
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            int n = super.read(b, off, len);
            if (n > 0) count += n;
            return n;
        }
    }

    // ---------------------------------------------------------------- writing

    /** Puts header + thumbnail in front of the recorded (already gzipped) records. */
    public static void assemble(File records, Meta meta, byte[] thumb, File out) throws IOException {
        out.getParentFile().mkdirs();
        File tmp = new File(out.getPath() + ".part");
        try (DataOutputStream o = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(tmp), 1 << 16));
             InputStream in = new BufferedInputStream(new FileInputStream(records), 1 << 16)) {
            o.writeInt(MAGIC);
            o.writeInt(VERSION);
            byte[] m = meta.json().toString().getBytes(StandardCharsets.UTF_8);
            o.writeInt(m.length);
            o.write(m);
            byte[] t = thumb == null ? new byte[0] : thumb;
            o.writeInt(t.length);
            o.write(t);
            in.transferTo(o);
        }
        if (out.exists()) out.delete();
        if (!tmp.renameTo(out)) throw new IOException("couldn't rename " + tmp);
    }

    /** Rewrites a replay's meta (name, markers) – the records are copied as they are. */
    public static void rewriteMeta(File f, Meta meta) throws IOException {
        Header h = header(f);
        File tmp = new File(f.getPath() + ".part");
        try (DataOutputStream o = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(tmp), 1 << 16));
             FileInputStream fin = new FileInputStream(f)) {
            o.writeInt(MAGIC);
            o.writeInt(VERSION);
            byte[] m = meta.json().toString().getBytes(StandardCharsets.UTF_8);
            o.writeInt(m.length);
            o.write(m);
            o.writeInt(h.thumb.length);
            o.write(h.thumb);
            fin.getChannel().position(h.dataStart);
            fin.transferTo(o);
        }
        f.delete();
        if (!tmp.renameTo(f)) throw new IOException("couldn't rename " + tmp);
    }

    /**
     * Trims a replay to [from, to] ms: everything before "from" stays (it builds the world) but is moved to time 0,
     * everything after "to" goes. The markers move along.
     */
    public static void trim(File src, File dst, long from, long to) throws IOException {
        Header h = header(src);
        File recs = new File(dst.getPath() + ".rec");
        try (FileInputStream fin = new FileInputStream(src)) {
            fin.getChannel().position(h.dataStart);
            try (DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(new BufferedInputStream(fin, 1 << 16), 1 << 16), 1 << 16));
                 DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new java.util.zip.GZIPOutputStream(new FileOutputStream(recs), 1 << 16), 1 << 16))) {
                byte[] buf = new byte[1 << 16];
                while (true) {
                    int t, len;
                    byte kind;
                    try {
                        t = in.readInt();
                        kind = in.readByte();
                        len = in.readInt();
                    } catch (EOFException eof) {
                        break;
                    }
                    if (buf.length < len) buf = new byte[len];
                    try {
                        in.readFully(buf, 0, len);
                    } catch (EOFException eof) {
                        break;
                    }
                    if (t > to) break;
                    out.writeInt((int) Math.max(0, t - from));
                    out.writeByte(kind);
                    out.writeInt(len);
                    out.write(buf, 0, len);
                }
            }
        }
        Meta m = h.meta;
        Meta n = Meta.parse(m.json().toString());
        n.duration = Math.max(0, Math.min(to, m.duration) - from);
        n.markers.clear();
        for (Marker k : m.markers) if (k.time >= from && k.time <= to) n.markers.add(new Marker(k.time - from, k.label));
        try {
            assemble(recs, n, h.thumb, dst);
        } finally {
            recs.delete();
        }
    }

    /** Recordings the game couldn't finish (a crash): made into replays. Returns how many. */
    public static int recover(File dir) {
        File rec = new File(dir, ".recording");
        File[] left = rec.listFiles((d, n) -> n.endsWith(".rec"));
        if (left == null) return 0;
        int n = 0;
        for (File r : left) {
            File json = new File(rec, r.getName().replace(".rec", ".json"));
            try {
                Meta m = json.exists() ? Meta.parse(java.nio.file.Files.readString(json.toPath())) : new Meta();
                if (m.name.isEmpty()) m.name = r.getName().replace(".rec", "");
                // the length: the time of the last whole record
                long last = 0;
                try (DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(new FileInputStream(r), 1 << 16), 1 << 16))) {
                    while (true) {
                        int t = in.readInt();
                        in.readByte();
                        int len = in.readInt();
                        in.readNBytes(len);
                        last = Math.max(last, t);
                    }
                } catch (IOException ignored) {
                }
                m.duration = last;
                if (last > 1000) {
                    assemble(r, m, new byte[0], new File(dir, m.name + " (recovered)" + EXT));
                    n++;
                }
            } catch (Exception e) {
                net.slimeclient.SlimeClient.LOG.warn("Replay: couldn't recover {}: {}", r.getName(), e.toString());
            }
            r.delete();
            json.delete();
        }
        return n;
    }

    public static void writeMeta(File json, Meta m) {
        try (OutputStream o = new FileOutputStream(json)) {
            o.write(m.json().toString().getBytes(StandardCharsets.UTF_8));
        } catch (IOException ignored) {
        }
    }

    public static String time(long ms) {
        long s = Math.max(0, ms) / 1000;
        return s >= 3600 ? String.format("%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60) : String.format("%d:%02d", s / 60, s % 60);
    }
}
