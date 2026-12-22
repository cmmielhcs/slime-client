package net.slimeclient.hideout;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.slimeclient.SlimeClient;
import net.slimeclient.net.SlimeNet;
import net.slimeclient.util.McCompat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.zip.Inflater;

/**
 * 2.43 Slime Hideouts: a small world of your own, and one for your clan. The only real copy is on the Slime server. The game
 * gets it over a live connection and builds it into an empty throw-away world; what an editor changes there is sent as a
 * wish, the server decides (server/hideout.js). A visitor's game does not send changes at all, and the server would refuse them.
 */
public final class Hideout {
    private Hideout() {}

    public enum Phase { OUT, CONNECTING, STARTING, INSIDE }

    /** The grid every hideout is stored in: x and z -48..47, y 0..63. */
    static final int W = 96, H = 64, HALF = 48;
    private static final String FOLDER = "Slime Hideout", MARKER = "slime-hideout.txt";
    private static final int FLAGS = 2 | 16; // tell the client, leave the neighbours alone
    private static final int BATCH = 2000;

    public static volatile Phase phase = Phase.OUT;
    public static String key = "", title = "";
    public static boolean clan;
    /** May you change this hideout? Only for what the game offers: the server asks its own rules for every change. */
    public static volatile boolean edit;
    public static int size = 48, maxDeco = 150;
    static String time = "day", music = "none";
    private static double[] spawn = {0.5, 21, 0.5, 0};
    /** Why you are outside again, or why you could not get in. */
    public static volatile String message;

    public record Guest(int id, UUID uuid, String name, boolean edit) {}

    public static final Map<Integer, Guest> GUESTS = new LinkedHashMap<>();
    private static final Map<Integer, HideoutGuest> BODIES = new HashMap<>();

    private static HideoutLink link;
    private static JsonObject first;
    private static String world;
    private static boolean cleaned, leaving;
    private static long startedAt, musicUntil, lostAt;
    private static int tries, ticks;
    private static double[] sent = new double[6];
    private static long sentAt;
    private static boolean swung;

    // ------------------------------------------------------------------ getting in and out
    public static boolean inside() {
        return phase == Phase.INSIDE;
    }

    public static boolean busy() {
        return phase == Phase.CONNECTING || phase == Phase.STARTING;
    }

    /** Someone else's hideout: nothing in it can be changed. */
    public static boolean visiting() {
        return phase == Phase.INSIDE && !edit;
    }

    public static void enter(String k) {
        if (busy()) return;
        if (!SlimeNet.configured()) {
            message = "Start Minecraft from the Slime launcher to use hideouts.";
            return;
        }
        boolean switching = inside();
        if (switching) leave(null);
        key = k;
        message = null;
        phase = Phase.CONNECTING;
        startedAt = System.currentTimeMillis();
        connect();
    }

    private static void connect() {
        Minecraft mc = Minecraft.getInstance();
        HideoutLink[] me = new HideoutLink[1];
        me[0] = link = new HideoutLink("/ws/hideout?key=" + key.replace(":", "%3A"), o -> {
            Object ready = "init".equals(s(o, "t")) ? unpack(o) : null;
            mc.execute(() -> {
                if (link != me[0]) return;
                try {
                    on(mc, o, ready);
                } catch (RuntimeException e) {
                    SlimeClient.LOG.warn("hideout message {}", s(o, "t"), e);
                }
            });
        }, why -> mc.execute(() -> {
            if (link == me[0]) lost(why);
        }));
    }

    private static void lost(String why) {
        link = null;
        if (phase == Phase.INSIDE && tries < 4) {
            // a short break in the connection: nothing can be changed until the hideout is back
            tries++;
            lostAt = System.currentTimeMillis();
            setEdit(false);
            return;
        }
        if (phase == Phase.INSIDE) leave(why);
        else {
            phase = Phase.OUT;
            message = why;
        }
    }

    /** Leaves the hideout; {@code why} is shown in the Hideout screen. */
    public static void leave(String why) {
        Minecraft mc = Minecraft.getInstance();
        boolean was = inside();
        end();
        message = why;
        if (was && mc.level != null) {
            HideoutCompat.leaveWorld();
            if (why != null) McCompat.setScreen(new net.slimeclient.gui.HideoutScreen(McCompat.screen()));
        }
    }

    /** The world was left (however that happened). */
    private static void end() {
        if (link != null) link.close();
        link = null;
        first = null;
        phase = Phase.OUT;
        edit = false;
        GUESTS.clear();
        BODIES.clear();
        HideoutDecos.clear();
        tries = 0;
        lostAt = 0;
        cleaned = false;
        blocks = null;
        LATER.clear();
    }

    public static void disconnected() {
        if (inside()) end();
    }

    // ------------------------------------------------------------------ messages
    private record Unpacked(short[] cells, BlockState[] pal) {}

    private static String s(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : "";
    }

    static void send(JsonObject o) {
        if (link != null) link.send(o);
    }

    static JsonObject msg(String t) {
        JsonObject o = new JsonObject();
        o.addProperty("t", t);
        return o;
    }

    private static Unpacked unpack(JsonObject o) {
        try {
            Inflater inf = new Inflater();
            inf.setInput(Base64.getDecoder().decode(s(o, "blocks")));
            byte[] raw = new byte[W * W * H * 2];
            int n = 0;
            while (n < raw.length && !inf.finished()) {
                int k = inf.inflate(raw, n, raw.length - n);
                if (k == 0 && inf.needsInput()) break;
                n += k;
            }
            inf.end();
            short[] cells = new short[W * W * H];
            for (int i = 0; i < cells.length; i++) cells[i] = (short) (raw[i * 2] & 255 | (raw[i * 2 + 1] & 255) << 8);
            JsonArray p = o.getAsJsonArray("pal");
            BlockState[] pal = new BlockState[p.size()];
            for (int i = 0; i < pal.length; i++) pal[i] = parse(p.get(i).getAsString());
            return new Unpacked(cells, pal);
        } catch (Exception e) {
            throw new IllegalStateException("The hideout could not be read", e);
        }
    }

    private static void on(Minecraft mc, JsonObject o, Object ready) {
        switch (s(o, "t")) {
            case "init" -> {
                tries = 0;
                lostAt = 0;
                title = s(o, "title");
                clan = o.get("clan").getAsBoolean();
                size = o.get("size").getAsInt();
                maxDeco = o.get("maxDeco").getAsInt();
                JsonArray sp = o.getAsJsonArray("spawn");
                spawn = new double[]{sp.get(0).getAsDouble(), sp.get(1).getAsDouble(), sp.get(2).getAsDouble(), sp.size() > 3 ? sp.get(3).getAsDouble() : 0};
                first = o;
                unpacked = (Unpacked) ready;
                if (phase == Phase.INSIDE) fill(mc);
                else begin(mc);
            }
            case "set" -> {
                JsonArray p = o.getAsJsonArray("p"), b = o.getAsJsonArray("b");
                int[] cells = new int[b.size() / 4];
                BlockState[] states = new BlockState[cells.length], pal = new BlockState[p.size()];
                for (int i = 0; i < pal.length; i++) pal[i] = parse(p.get(i).getAsString());
                for (int i = 0; i < cells.length; i++) {
                    cells[i] = cell(b.get(i * 4).getAsInt(), b.get(i * 4 + 1).getAsInt(), b.get(i * 4 + 2).getAsInt());
                    states[i] = pal[b.get(i * 4 + 3).getAsInt()];
                }
                onServer(l -> put(l, cells, states));
            }
            case "deco" -> HideoutDecos.set(o.getAsJsonObject("d"), o.has("by") && o.get("by").getAsInt() == me);
            case "gone" -> HideoutDecos.remove(o.get("i").getAsInt(), true);
            case "sign" -> {
                String[] at = s(o, "k").split(",");
                String[] l = lines(o.getAsJsonArray("l"));
                onServer(w -> sign(w, new BlockPos(Integer.parseInt(at[0]), Integer.parseInt(at[1]), Integer.parseInt(at[2])), l));
            }
            case "join" -> {
                join(o);
                McCompat.chat("§a+ §f" + s(o, "name") + " §7is here");
            }
            case "leave" -> {
                int n = o.get("n").getAsInt();
                if (GUESTS.remove(n) != null) McCompat.chat("§8- §7" + s(o, "name") + " left");
                body(mc, n, true);
            }
            case "role" -> {
                Guest g = GUESTS.get(o.get("n").getAsInt());
                if (g != null) GUESTS.put(g.id, new Guest(g.id, g.uuid, g.name, o.get("e").getAsBoolean()));
            }
            case "perm" -> {
                setEdit(o.get("e").getAsBoolean());
                McCompat.toast(2, edit ? "§aYou can build here now" : "§eYou are visiting now", edit ? "Creative mode, press G for decorations" : "Only the owner can change things here");
            }
            case "p" -> {
                HideoutGuest g = body(mc, o.get("n").getAsInt(), false);
                JsonArray p = o.getAsJsonArray("p");
                if (g != null) walk(g, p);
            }
            case "chat" -> McCompat.chat("§7<§f" + s(o, "name") + "§7> §f" + s(o, "m"));
            case "env" -> {
                time = s(o, "time");
                music = s(o, "music");
                env();
            }
            case "tv" -> HideoutDecos.tv(o.get("tv"));
            case "no" -> {
                message = s(o, "m");
                HideoutDecos.note(s(o, "m"));
            }
            case "bye" -> {
                if (o.has("again") && o.get("again").getAsBoolean() && inside()) {
                    // rebuilt from a template: come back in and get the new one
                    link.close();
                    link = null;
                    lostAt = System.currentTimeMillis() - 2000;
                    tries = 1;
                    setEdit(false);
                    again = true;
                } else leave(s(o, "m"));
            }
            default -> { }
        }
    }

    private static int me;
    private static boolean again;
    private static Unpacked unpacked;

    private static String[] lines(JsonArray a) {
        String[] l = {"", "", "", ""};
        for (int i = 0; i < 4 && i < a.size(); i++) l[i] = a.get(i).getAsString();
        return l;
    }

    // ------------------------------------------------------------------ the throw-away world
    private static Path saves(Minecraft mc) {
        return mc.gameDirectory.toPath().resolve("saves");
    }

    /** Deletes the world of the last visit – only a folder this class made (it carries our marker). */
    private static void clean(Minecraft mc) {
        for (int i = 1; i < 6; i++) {
            Path dir = saves(mc).resolve(folder(i));
            if (!Files.isRegularFile(dir.resolve(MARKER))) continue;
            try (var walk = Files.walk(dir)) {
                walk.sorted(Comparator.comparing((Path p) -> p.getFileName().toString().equals(MARKER)).thenComparing(Comparator.reverseOrder()))
                        .forEach(p -> { try { Files.deleteIfExists(p); } catch (IOException ignored) { /* tried again next time */ } });
            } catch (IOException ignored) {
                // tried again next time
            }
            try {
                Files.deleteIfExists(dir);
            } catch (IOException ignored) {
                // tried again next time
            }
        }
    }

    private static String folder(int i) {
        return i == 1 ? FOLDER : FOLDER + " " + i;
    }

    private static void begin(Minecraft mc) {
        phase = Phase.STARTING;
        startedAt = System.currentTimeMillis();
        leaving = true;
        if (mc.level != null) HideoutCompat.leaveWorld();
        leaving = false;
        clean(mc);
        world = null;
        for (int i = 1; i < 40 && world == null; i++) if (!Files.exists(saves(mc).resolve(folder(i)))) world = folder(i);
        try {
            HideoutCompat.createWorld(world);
        } catch (Throwable t) {
            SlimeClient.LOG.error("The hideout world could not be made", t);
            lost("The hideout could not be opened.");
        }
    }

    private interface Work { void on(ServerLevel level); }

    /** Runs on the world's own server thread. */
    private static void onServer(Work w) {
        var server = Minecraft.getInstance().getSingleplayerServer();
        if (server != null && inside()) server.execute(() -> {
            if (inside()) w.on(server.overworld());
        });
    }

    private static void run(String... commands) {
        Minecraft mc = Minecraft.getInstance();
        var server = mc.getSingleplayerServer();
        if (server == null || mc.player == null) return;
        UUID id = mc.player.getUUID();
        server.execute(() -> {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p == null) return;
            var src = server.createCommandSourceStack().withEntity(p).withPosition(p.position()).withSuppressedOutput();
            for (String c : commands) server.getCommands().performPrefixedCommand(src, c);
        });
    }

    private static void toSpawn() {
        run(String.format(java.util.Locale.ROOT, "tp @s %.2f %.2f %.2f %.1f 0", spawn[0], spawn[1], spawn[2], spawn[3]));
    }

    private static void setEdit(boolean on) {
        edit = on;
        HideoutDecos.stopPlacing();
        if (inside()) run(on ? "gamemode creative @s" : "gamemode adventure @s", "clear @s");
    }

    /** What the server sent when you came in: blocks, signs, decorations, players. */
    private static void fill(Minecraft mc) {
        JsonObject o = first;
        Unpacked u = unpacked;
        first = null;
        unpacked = null;
        me = o.get("me").getAsInt();
        boolean fresh = blocks == null || again;
        if (blocks == null) {
            blocks = new BlockState[W * W * H];
            Arrays.fill(blocks, Blocks.AIR.defaultBlockState());
            CHANGED.clear();
            LIGHTS.clear();
            SIGNS.clear();
            // rules by their old and their new names (1.21.11 renamed them): the unknown ones just fail
            run("time set noon", "weather clear 1000000", "gamerule doDaylightCycle false", "gamerule doWeatherCycle false", "gamerule doMobSpawning false", "gamerule randomTickSpeed 0",
                    "gamerule doTileDrops false", "gamerule fallDamage false", "gamerule fireDamage false", "gamerule drowningDamage false", "gamerule freezeDamage false", "gamerule announceAdvancements false",
                    "gamerule sendCommandFeedback false", "gamerule doFireTick false", "gamerule doVinesSpread false", "gamerule doEntityDrops false", "gamerule keepInventory true",
                    "gamerule minecraft:advance_time false", "gamerule minecraft:advance_weather false", "gamerule minecraft:spawn_mobs false", "gamerule minecraft:random_tick_speed 0",
                    "gamerule minecraft:block_drops false", "gamerule minecraft:fall_damage false", "gamerule minecraft:fire_damage false", "gamerule minecraft:drowning_damage false",
                    "gamerule minecraft:freeze_damage false", "gamerule minecraft:show_advancement_messages false", "gamerule minecraft:send_command_feedback false",
                    "gamerule minecraft:fire_spread_radius_around_player 0", "gamerule minecraft:spread_vines false", "gamerule minecraft:entity_drops false", "gamerule minecraft:keep_inventory true");
        }
        again = false;
        int[] cells = new int[u.cells.length];
        BlockState[] states = new BlockState[cells.length];
        for (int i = 0; i < cells.length; i++) {
            cells[i] = i;
            states[i] = u.pal[u.cells[i] & 0xFFFF];
        }
        List<Object[]> signs = new ArrayList<>();
        for (JsonElement e : o.getAsJsonArray("signs")) {
            String[] at = e.getAsJsonArray().get(0).getAsString().split(",");
            signs.add(new Object[]{new BlockPos(Integer.parseInt(at[0]), Integer.parseInt(at[1]), Integer.parseInt(at[2])), lines(e.getAsJsonArray().get(1).getAsJsonArray())});
        }
        onServer(l -> {
            CHANGED.clear();
            put(l, cells, states);
            for (Object[] s : signs) sign(l, (BlockPos) s[0], (String[]) s[1]);
        });
        setEdit(o.get("edit").getAsBoolean());
        if (fresh) toSpawn();
        time = s(o, "time");
        music = s(o, "music");
        env();
        HideoutDecos.all(o.getAsJsonArray("decos"));
        HideoutDecos.tv(o.get("tv"));
        for (Integer n : new ArrayList<>(GUESTS.keySet())) body(mc, n, true);
        GUESTS.clear();
        for (JsonElement e : o.getAsJsonArray("players")) join(e.getAsJsonObject());
    }

    private static final String[] TIMES = {"day", "sunset", "night", "dawn"};
    private static final int[] CLOCK = {5000, 12700, 18000, 23300};
    private static final String[] DISCS = {"cat", "blocks", "chirp", "far", "mall", "mellohi", "stal", "strad", "wait", "otherside", "pigstep", "relic", "creator", "precipice"};
    private static final int[] SECONDS = {185, 345, 185, 174, 197, 96, 150, 188, 238, 195, 149, 218, 176, 299};

    private static void env() {
        for (int i = 0; i < TIMES.length; i++) if (TIMES[i].equals(time)) run("time set " + CLOCK[i]);
        musicUntil = 0;
        run("stopsound @s record");
    }

    private static void playMusic() {
        long now = System.currentTimeMillis();
        if (now < musicUntil) return;
        for (int i = 0; i < DISCS.length; i++) if (DISCS[i].equals(music)) {
            musicUntil = now + SECONDS[i] * 1000L + 3000;
            run("playsound minecraft:music_disc." + music + " record @s ~ ~ ~ 0.6 1 0.6");
            return;
        }
        musicUntil = now + 60_000;
    }

    // ------------------------------------------------------------------ blocks (all of this on the server thread)
    private static volatile BlockState[] blocks;
    private static final Set<Integer> CHANGED = new LinkedHashSet<>();
    private static final Map<Integer, Integer> LIGHTS = new HashMap<>();
    private static final Map<BlockPos, String[]> SIGNS = new HashMap<>();
    private static final Deque<Work> LATER = new java.util.concurrent.ConcurrentLinkedDeque<>();
    private static final Map<BlockState, String> NAMES = new IdentityHashMap<>();
    private static boolean applying;

    static int cell(int x, int y, int z) {
        return (y * W + z + HALF) * W + x + HALF;
    }

    static boolean grid(int x, int y, int z) {
        return x >= -HALF && x < HALF && z >= -HALF && z < HALF && y >= 0 && y < H;
    }

    static BlockPos pos(int cell) {
        return new BlockPos(cell % W - HALF, cell / (W * W), cell / W % W - HALF);
    }

    /** Is this place inside of what can be built on? */
    static boolean buildable(int x, int y, int z) {
        return x >= -size / 2 && x < size / 2 && z >= -size / 2 && z < size / 2 && y >= 0 && y < H;
    }

    private static final Map<String, BlockState> PARSED = new java.util.concurrent.ConcurrentHashMap<>();

    /** A block by its written form; one this version does not have becomes the closest thing, or plain stone (it is never sent back). */
    private static BlockState parse(String s) {
        return PARSED.computeIfAbsent(s, k -> {
            String name = k.contains("[") ? k.substring(0, k.indexOf('[')) : k, rest = k.substring(name.length());
            for (String t : new String[]{k, name.endsWith(":chain") ? "minecraft:iron_chain" + rest : name.endsWith(":iron_chain") ? "minecraft:chain" + rest : k, name}) {
                try {
                    return BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK, t, false).blockState();
                } catch (Exception ignored) {
                    // the next form
                }
            }
            return name.endsWith("air") ? Blocks.AIR.defaultBlockState() : Blocks.STONE.defaultBlockState();
        });
    }

    private static boolean nothing(BlockState s) {
        return s.isAir() || s.is(Blocks.LIGHT) || s.is(Blocks.BARRIER);
    }

    private static void put(ServerLevel l, int[] cells, BlockState[] states) {
        BlockState[] b = blocks;
        if (b == null) return;
        applying = true;
        try {
            for (int i = 0; i < cells.length; i++) {
                int c = cells[i];
                if (c < 0 || c >= b.length) continue;
                CHANGED.remove(c);
                if (b[c] == states[i] && cells.length > 50_000) continue; // nothing new here (coming in)
                b[c] = states[i];
                show(l, c);
            }
        } finally {
            applying = false;
        }
    }

    /** Puts what belongs into a cell: its block, or the light of a decoration. */
    private static void show(ServerLevel l, int c) {
        BlockState want = blocks[c];
        Integer light = want.isAir() ? LIGHTS.get(c) : null;
        if (light != null) want = Blocks.LIGHT.defaultBlockState().setValue(BlockStateProperties.LEVEL, light);
        BlockPos p = pos(c);
        if (l.getBlockState(p) != want) l.setBlock(p, want, FLAGS);
        if (blocks[c].getBlock() instanceof net.minecraft.world.level.block.SignBlock) SIGNS.putIfAbsent(p, new String[]{"", "", "", ""});
        else SIGNS.remove(p);
    }

    /** The light of the decorations: cell to level. */
    static void lights(Map<Integer, Integer> now) {
        onServer(l -> {
            if (blocks == null) return;
            Set<Integer> touched = new java.util.HashSet<>(LIGHTS.keySet());
            touched.addAll(now.keySet());
            Map<Integer, Integer> before = new HashMap<>(LIGHTS);
            LIGHTS.clear();
            LIGHTS.putAll(now);
            applying = true;
            try {
                for (int c : touched) if (!java.util.Objects.equals(before.get(c), now.get(c)) && blocks[c].isAir()) show(l, c);
            } finally {
                applying = false;
            }
        });
    }

    /** From the Level mixin, on the server thread: something in the world changed. */
    public static void onBlock(ServerLevel l, BlockPos p) {
        BlockState[] b = blocks;
        if (b == null || applying || phase != Phase.INSIDE || l != l.getServer().overworld()) return;
        int x = p.getX(), y = p.getY(), z = p.getZ();
        BlockState now = l.getBlockState(p);
        if (!grid(x, y, z)) {
            BlockPos q = p.immutable();
            if (!now.isAir()) LATER.add(w -> w.setBlock(q, Blocks.AIR.defaultBlockState(), FLAGS));
            return;
        }
        int c = cell(x, y, z);
        BlockState clean = nothing(now) ? Blocks.AIR.defaultBlockState() : now;
        if (clean.isAir() && LIGHTS.containsKey(c) && !now.is(Blocks.LIGHT)) LATER.add(w -> {
            applying = true;
            show(w, c);
            applying = false;
        });
        if (b[c] == clean) return;
        b[c] = clean;
        if (clean.getBlock() instanceof net.minecraft.world.level.block.SignBlock) SIGNS.putIfAbsent(p.immutable(), new String[]{"", "", "", ""});
        else SIGNS.remove(p);
        if (edit) CHANGED.add(c); // a visitor's game keeps an opened door to itself
    }

    private static void sign(ServerLevel l, BlockPos p, String[] text) {
        SIGNS.put(p, text);
        if (l.getBlockEntity(p) instanceof SignBlockEntity s) HideoutCompat.sign(s, text);
    }

    private static String name(BlockState s) {
        return NAMES.computeIfAbsent(s, BlockStateParser::serialize);
    }

    /** Every other tick on the server thread: what was built goes out. */
    private static void flush(ServerLevel l) {
        for (Work w; (w = LATER.poll()) != null; ) w.on(l); // never on the world it was made for: that one may be closed by now
        if (!edit || CHANGED.isEmpty() || blocks == null) return;
        JsonArray p = new JsonArray(), b = new JsonArray();
        Map<BlockState, Integer> ix = new IdentityHashMap<>();
        var it = CHANGED.iterator();
        for (int n = 0; it.hasNext() && n < BATCH; n++) {
            int c = it.next();
            it.remove();
            BlockState s = blocks[c];
            Integer k = ix.get(s);
            if (k == null) {
                ix.put(s, k = p.size());
                p.add(name(s));
            }
            BlockPos at = pos(c);
            b.add(at.getX());
            b.add(at.getY());
            b.add(at.getZ());
            b.add(k);
        }
        JsonObject o = msg("set");
        o.add("p", p);
        o.add("b", b);
        send(o);
    }

    /** Once a second on the server thread: texts on signs, and nothing that lives stays in a hideout. */
    private static void tidy(ServerLevel l) {
        if (edit) for (var e : new ArrayList<>(SIGNS.entrySet())) {
            if (!(l.getBlockEntity(e.getKey()) instanceof SignBlockEntity s)) continue;
            String[] now = HideoutCompat.sign(s);
            if (Arrays.equals(now, e.getValue()) || CHANGED.contains(cell(e.getKey().getX(), e.getKey().getY(), e.getKey().getZ()))) continue;
            e.setValue(now);
            JsonObject o = msg("sign");
            o.addProperty("x", e.getKey().getX());
            o.addProperty("y", e.getKey().getY());
            o.addProperty("z", e.getKey().getZ());
            JsonArray a = new JsonArray();
            for (String t : now) a.add(t);
            o.add("l", a);
            send(o);
        }
        List<Entity> away = new ArrayList<>();
        for (Entity e : l.getAllEntities()) if (!(e instanceof Player) && !(e instanceof FallingBlockEntity)) away.add(e);
        for (Entity e : away) {
            e.discard();
            if (edit && !(e instanceof ItemEntity)) Minecraft.getInstance().execute(() -> HideoutDecos.note("Mobs, stands and frames don't stay in a hideout – press G for decorations."));
        }
    }

    // ------------------------------------------------------------------ other players
    private static void join(JsonObject o) {
        int n = o.get("n").getAsInt();
        String u = s(o, "u");
        UUID id = u.contains("-") ? UUID.fromString(u) : new UUID(Long.parseUnsignedLong(u.substring(0, 16), 16), Long.parseUnsignedLong(u.substring(16), 16));
        GUESTS.put(n, new Guest(n, id, s(o, "name"), o.get("e").getAsBoolean()));
        if (o.has("p") && o.get("p").isJsonArray()) {
            HideoutGuest g = body(Minecraft.getInstance(), n, false);
            if (g != null) walk(g, o.getAsJsonArray("p"));
        }
    }

    private static void walk(HideoutGuest g, JsonArray p) {
        g.go(p.get(0).getAsDouble(), p.get(1).getAsDouble(), p.get(2).getAsDouble(), p.get(3).getAsFloat(), p.get(4).getAsFloat(), p.get(5).getAsInt());
    }

    /** The figure of a visitor in this world, made when it is first needed. */
    private static HideoutGuest body(Minecraft mc, int n, boolean remove) {
        HideoutGuest g = BODIES.get(n);
        if (remove) {
            BODIES.remove(n);
            if (g != null && mc.level != null) mc.level.removeEntity(g.getId(), Entity.RemovalReason.DISCARDED);
            return null;
        }
        Guest who = GUESTS.get(n);
        if (g != null || who == null || mc.level == null) return g;
        g = new HideoutGuest(mc.level, who.uuid, who.name, who.uuid, false);
        mc.level.addEntity(g);
        BODIES.put(n, g);
        return g;
    }

    // ------------------------------------------------------------------ every tick
    public static void tick(Minecraft mc) {
        if (!cleaned && phase == Phase.OUT && mc.level == null && !mc.hasSingleplayerServer()) {
            cleaned = true;
            clean(mc);
        }
        start(mc);
        if (phase == Phase.STARTING) {
            if (mc.player != null && mc.level != null && mc.hasSingleplayerServer()) {
                try {
                    Files.writeString(saves(mc).resolve(world).resolve(MARKER), "Slime Client made this world to show a hideout and deletes it again. Nothing is saved here.");
                } catch (IOException e) {
                    SlimeClient.LOG.warn("hideout marker", e);
                }
                phase = Phase.INSIDE;
                blocks = null;
                fill(mc);
            } else if (System.currentTimeMillis() - startedAt > 90_000) lost("The hideout could not be opened.");
            return;
        }
        if (phase != Phase.INSIDE) return;
        if (mc.player == null || mc.level == null || mc.getSingleplayerServer() == null) {
            end();
            return;
        }
        long now = System.currentTimeMillis();
        if (link == null && lostAt > 0 && now - lostAt > 2500) {
            lostAt = 0;
            connect();
        }
        ticks++;
        if (ticks % 2 == 0) {
            onServer(Hideout::flush);
            report(mc, now);
        }
        if (ticks % 20 == 0) onServer(Hideout::tidy);
        if (mc.player.getY() < -12) toSpawn();
        playMusic();
        HideoutDecos.tick(mc);
    }

    private static void report(Minecraft mc, long now) {
        var p = mc.player;
        boolean swing = p.isSwinging();
        int f = (p.isShiftKeyDown() ? 1 : 0) | (p.isSprinting() ? 2 : 0) | (swing && !swung ? 4 : 0) | (p.getAbilities().flying ? 8 : 0);
        swung = swing;
        double[] v = {p.getX(), p.getY(), p.getZ(), p.getYRot(), p.getXRot(), f};
        if (Arrays.equals(v, sent) && now - sentAt < 4000) return;
        sent = v;
        sentAt = now;
        JsonObject o = msg("p");
        String[] k = {"x", "y", "z", "a", "b", "f"};
        for (int i = 0; i < 5; i++) o.addProperty(k[i], Math.round(v[i] * 1000) / 1000.0);
        o.addProperty("f", f);
        send(o);
    }

    private static boolean asked;

    /** The launcher's Hideout page starts the game right into one (-Dslimeclient.hideout=key). */
    private static void start(Minecraft mc) {
        if (asked || mc.level != null || McCompat.screen() == null || HideoutCompat.loading(mc)) return;
        asked = true;
        String k = System.getProperty("slimeclient.hideout", "");
        if (!k.matches("[uc]:[A-Za-z0-9-]{1,40}")) return;
        enter(k);
        McCompat.setScreen(new net.slimeclient.gui.HideoutScreen(McCompat.screen()));
    }

    // ------------------------------------------------------------------ chat and commands
    private static final Set<String> COMMANDS = Set.of("fill", "setblock", "clone", "tp", "teleport");

    /** What you type while in a hideout goes to the people in it. True = handled. */
    public static boolean chat(String text) {
        if (!inside()) return false;
        String t = text.trim();
        if (t.isEmpty()) return true;
        if (!t.startsWith("/")) {
            JsonObject o = msg("chat");
            o.addProperty("m", t);
            send(o);
            return true;
        }
        String c = t.substring(1).split(" ")[0].replace("minecraft:", "");
        if (edit && COMMANDS.contains(c)) run(t.substring(1));
        else McCompat.chat(edit ? "§7Commands in a hideout: §f/fill, /setblock, /clone, /tp" : "§7You are visiting – commands are off here.");
        return true;
    }
}
