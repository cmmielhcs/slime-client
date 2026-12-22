package net.slimeclient.world;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.slimeclient.SlimeClient;
import net.slimeclient.hideout.Hideout;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.net.FriendWorlds;
import net.slimeclient.util.McCompat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 2.43: Chest Search. Only what you have seen yourself: when you close a chest, barrel, shulker box… the client remembers
 * what was in it. Only in your own worlds and in friends' worlds joined through Slime Client – never on servers.
 */
public final class ChestSearch {
    private ChestSearch() {}

    private static final int MOST = 3000;
    private static final Path FILE = net.slimeclient.platform.Platform.configDir().resolve("slimeclient-chests.json");

    /** One kind of item in a container: id, how it is called, how many. */
    public record Entry(String id, String name, int count) {}

    public static final class Box {
        public final String dim, name;
        public final int x, y, z;
        public final List<Entry> items = new ArrayList<>();
        long seen;

        Box(String dim, int x, int y, int z, String name) {
            this.dim = dim;
            this.x = x;
            this.y = y;
            this.z = z;
            this.name = name;
        }

        String key() {
            return dim + "|" + x + "," + y + "," + z;
        }

        public double distance() {
            Minecraft mc = Minecraft.getInstance();
            return mc.player == null || !dim.equals(Waypoints.dimension()) ? 1e9 : Math.sqrt(mc.player.distanceToSqr(x + 0.5, y + 0.5, z + 0.5));
        }
    }

    /** One item in the results: every container that has it. */
    public static final class Found {
        public final String id, name;
        public int count;
        public final List<Box> boxes = new ArrayList<>();

        Found(String id, String name) {
            this.id = id;
            this.name = name;
        }
    }

    private static final Map<String, Map<String, Box>> WORLDS = new HashMap<>();
    private static boolean loaded, dirty;
    private static BlockPos clicked;
    private static Box opened;
    private static Object screen;
    private static List<Entry> last;
    private static int ticks;
    private static final List<Box> MARKED = new ArrayList<>();
    private static String markedItem = "";
    private static long markedAt;

    /** This world's name in the memory, or null where Chest Search is off (every server). */
    public static String world() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || Hideout.inside() || net.slimeclient.replay.ReplayPlayer.busy()) return null;
        if (mc.hasSingleplayerServer()) return Waypoints.worldKey();
        String f = FriendWorlds.host();
        return f == null ? null : "friend:" + f;
    }

    private static void load() {
        if (loaded) return;
        loaded = true;
        if (!Files.exists(FILE)) return;
        try {
            JsonObject o = JsonParser.parseString(Files.readString(FILE)).getAsJsonObject();
            for (String w : o.keySet()) {
                Map<String, Box> m = new LinkedHashMap<>();
                for (JsonElement e : o.getAsJsonArray(w)) {
                    JsonObject j = e.getAsJsonObject();
                    JsonArray p = j.getAsJsonArray("p");
                    Box b = new Box(j.get("d").getAsString(), p.get(0).getAsInt(), p.get(1).getAsInt(), p.get(2).getAsInt(), j.get("n").getAsString());
                    b.seen = j.get("t").getAsLong();
                    for (JsonElement i : j.getAsJsonArray("i")) {
                        JsonArray a = i.getAsJsonArray();
                        b.items.add(new Entry(a.get(0).getAsString(), a.get(1).getAsString(), a.get(2).getAsInt()));
                    }
                    m.put(b.key(), b);
                }
                WORLDS.put(w, m);
            }
        } catch (Exception e) {
            SlimeClient.LOG.warn("Chest Search memory", e);
        }
    }

    private static void save() {
        if (!dirty) return;
        dirty = false;
        JsonObject o = new JsonObject();
        for (var w : WORLDS.entrySet()) {
            JsonArray l = new JsonArray();
            for (Box b : w.getValue().values()) {
                JsonObject j = new JsonObject();
                j.addProperty("d", b.dim);
                j.addProperty("n", b.name);
                j.addProperty("t", b.seen);
                JsonArray p = new JsonArray(), i = new JsonArray();
                p.add(b.x);
                p.add(b.y);
                p.add(b.z);
                for (Entry e : b.items) {
                    JsonArray a = new JsonArray();
                    a.add(e.id);
                    a.add(e.name);
                    a.add(e.count);
                    i.add(a);
                }
                j.add("p", p);
                j.add("i", i);
                l.add(j);
            }
            o.add(w.getKey(), l);
        }
        try {
            Path tmp = FILE.resolveSibling("slimeclient-chests.tmp");
            Files.writeString(tmp, o.toString());
            Files.move(tmp, FILE, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            SlimeClient.LOG.warn("Chest Search memory", e);
        }
    }

    private static Map<String, Box> here() {
        load();
        String w = world();
        return w == null ? null : WORLDS.computeIfAbsent(w, k -> new LinkedHashMap<>());
    }

    /** Both halves of a double chest are one container: the half with the smaller position stands for it. */
    private static BlockPos whole(BlockPos p, BlockState s) {
        if (!s.hasProperty(BlockStateProperties.CHEST_TYPE) || s.getValue(BlockStateProperties.CHEST_TYPE) == ChestType.SINGLE) return p;
        Direction f = s.getValue(BlockStateProperties.HORIZONTAL_FACING);
        BlockPos q = p.relative(s.getValue(BlockStateProperties.CHEST_TYPE) == ChestType.LEFT ? f.getClockWise() : f.getCounterClockWise());
        return q.getX() + q.getZ() < p.getX() + p.getZ() ? q : p;
    }

    private static boolean holds(Minecraft mc, BlockPos p) {
        return mc.level.getBlockEntity(p) instanceof Container || mc.level.getBlockState(p).is(Blocks.ENDER_CHEST);
    }

    public static void tick(Minecraft mc) {
        if (ModuleManager.CHEST_SEARCH == null || !ModuleManager.CHEST_SEARCH.isEnabled() || mc.player == null || mc.level == null) {
            opened = null;
            screen = null;
            return;
        }
        var now = McCompat.screen();
        if (now == null) {
            if (opened != null) keep();
            opened = null;
            screen = null;
            if (mc.options.keyUse.isDown() && mc.hitResult instanceof BlockHitResult h && h.getType() == HitResult.Type.BLOCK) clicked = h.getBlockPos();
        } else if (now != screen) {
            screen = now;
            opened = null;
            if (now instanceof AbstractContainerScreen<?> s && clicked != null && world() != null && holds(mc, clicked) && mc.player.distanceToSqr(clicked.getX() + 0.5, clicked.getY() + 0.5, clicked.getZ() + 0.5) < 80) {
                BlockState b = mc.level.getBlockState(clicked);
                BlockPos p = whole(clicked, b);
                opened = new Box(Waypoints.dimension(), p.getX(), p.getY(), p.getZ(), s.getTitle().getString());
                clicked = null;
                last = null;
            }
        }
        if (opened != null && now instanceof AbstractContainerScreen<?> s) last = contents(mc, s);
        if (++ticks % 100 == 0) {
            forget(mc);
            save();
        }
    }

    private static List<Entry> contents(Minecraft mc, AbstractContainerScreen<?> s) {
        Map<String, Entry> out = new LinkedHashMap<>();
        for (Slot slot : s.getMenu().slots) {
            if (slot.container instanceof Inventory || !slot.hasItem()) continue;
            ItemStack i = slot.getItem();
            count(out, i, i.getCount());
            ItemContainerContents c = i.get(DataComponents.CONTAINER); // a shulker box in the chest
            if (c != null) c.nonEmptyItemCopyStream().forEach(x -> count(out, x, x.getCount()));
        }
        return new ArrayList<>(out.values());
    }

    private static void count(Map<String, Entry> out, ItemStack s, int n) {
        String id = BuiltInRegistries.ITEM.getKey(s.getItem()).toString(), name = s.getHoverName().getString();
        out.merge(id + "|" + name, new Entry(id, name, n), (a, b) -> new Entry(id, name, a.count + b.count));
    }

    private static void keep() {
        Map<String, Box> m = here();
        if (m == null || last == null) return;
        opened.items.addAll(last);
        opened.seen = System.currentTimeMillis();
        m.remove(opened.key());
        if (!opened.items.isEmpty()) m.put(opened.key(), opened);
        if (m.size() > MOST) m.values().stream().min(Comparator.comparingLong(b -> b.seen)).ifPresent(b -> m.remove(b.key()));
        dirty = true;
        last = null;
    }

    /** Containers near you that are gone now. */
    private static void forget(Minecraft mc) {
        Map<String, Box> m = here();
        if (m == null) return;
        String dim = Waypoints.dimension();
        dirty |= m.values().removeIf(b -> b.dim.equals(dim) && b.distance() < 24 && mc.level.isLoaded(new BlockPos(b.x, b.y, b.z)) && !holds(mc, new BlockPos(b.x, b.y, b.z)));
    }

    public static int known() {
        Map<String, Box> m = here();
        return m == null ? 0 : m.size();
    }

    /** Every item whose name (in your language) or id has all the words, most of it first. */
    public static List<Found> find(String text) {
        Map<String, Box> m = here();
        List<Found> out = new ArrayList<>();
        if (m == null) return out;
        String[] words = text.toLowerCase(Locale.ROOT).trim().split("\\s+");
        Map<String, Found> by = new LinkedHashMap<>();
        for (Box b : m.values()) for (Entry e : b.items) {
            String hay = (e.name + " " + e.id.substring(e.id.indexOf(':') + 1).replace('_', ' ')).toLowerCase(Locale.ROOT);
            boolean all = true;
            for (String w : words) all &= hay.contains(w);
            if (!all) continue;
            Found f = by.computeIfAbsent(e.id + "|" + e.name, k -> new Found(e.id, e.name));
            f.count += e.count;
            if (!f.boxes.contains(b)) f.boxes.add(b);
        }
        out.addAll(by.values());
        for (Found f : out) f.boxes.sort(Comparator.comparingDouble(Box::distance));
        out.sort((a, b) -> b.count - a.count);
        return out;
    }

    /** Marks the containers with this item in the world for a while. */
    public static void mark(Found f) {
        MARKED.clear();
        MARKED.addAll(f.boxes.subList(0, Math.min(12, f.boxes.size())));
        markedItem = f.name;
        markedAt = System.currentTimeMillis();
    }

    public static void renderHud(GuiGraphicsExtractor ctx) {
        if (MARKED.isEmpty()) return;
        long age = System.currentTimeMillis() - markedAt, life = Math.round(ModuleManager.CHEST_SEARCH.seconds.get() * 1000);
        if (age > life || world() == null) {
            MARKED.clear();
            return;
        }
        String dim = Waypoints.dimension();
        for (int i = 0; i < MARKED.size(); i++) {
            Box b = MARKED.get(i);
            if (b.dim.equals(dim)) Marks.draw(ctx, b.x + 0.5, b.y + 0.7, b.z + 0.5, "" + (i + 1), i == 0 ? markedItem : "", 0xFFFFC24D, age / 1000f, Math.min(1, (life - age) / 800f), i == 0 ? 1 : 0.8f);
        }
    }

    public static void left() {
        save();
        MARKED.clear();
        opened = null;
        clicked = null;
    }
}
