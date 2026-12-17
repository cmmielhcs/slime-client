package net.slimeclient.sort;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AbstractFurnaceMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.DispenserMenu;
import net.minecraft.world.inventory.HopperMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.slimeclient.SlimeClient;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.module.impl.SmartSortModule;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Smart Sort (2.26): sorts a chest / shulker box / the player's inventory with normal inventory clicks, so it works on
 * every server. First stacks of the same item are merged, then every stack is moved to its place – valuables first,
 * the same items side by side – and, in the inventory, the saved layout (sword on 1, blocks on 2 …) comes first.
 * Each step is worked out from what is in the slots right now, so a slow server can't mix anything up.
 */
public final class SmartSort {
    public enum Region { CONTAINER, INVENTORY }

    private static final Minecraft mc = Minecraft.getInstance();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = net.slimeclient.platform.Platform.configDir().resolve("slimeclient-sortlayout.json");

    /** The saved layout: player inventory slot (0–8 hotbar, 9–35 the rest) → "kind|item id". */
    private static final Map<Integer, String> LAYOUT = new TreeMap<>();
    /** The offhand's slot in the player's inventory (the layout keeps it too). */
    private static final int OFFHAND = 40;
    /** The offhand's menu slot while the inventory screen is sorted, else -1. */
    private static int offhand = -1;
    /** Slots that just got an item, for a short glow: menu slot index → time. */
    public static final Map<Integer, Long> FLASH = new HashMap<>();

    private static AbstractContainerMenu menu;
    private static Region region;
    private static List<Integer> positions;
    private static ItemStack[] plan;
    private static boolean merging;
    private static int moved, replans;

    static {
        load();
    }

    private SmartSort() {}

    private static SmartSortModule mod() {
        return ModuleManager.SMART_SORT;
    }

    // ---------------------------------------------------------------- which screens

    /** Chests, barrels, shulker boxes, dispensers, hoppers: the container part can be sorted. */
    public static boolean isStorage(AbstractContainerMenu m) {
        return m instanceof ChestMenu || m instanceof ShulkerBoxMenu || m instanceof DispenserMenu || m instanceof HopperMenu;
    }

    /** Screens with a sort button for the player's inventory (not the creative one, not anvils with a text field …). */
    public static boolean hasInventory(AbstractContainerMenu m) {
        return m instanceof InventoryMenu || isStorage(m) || m instanceof CraftingMenu || m instanceof AbstractFurnaceMenu;
    }

    public static boolean running() {
        return menu != null;
    }

    public static boolean hasLayout() {
        return !LAYOUT.isEmpty();
    }

    // ---------------------------------------------------------------- the layout

    /** Saves the inventory as it is now as the layout: each item keeps its slot from now on. */
    public static void saveLayout() {
        if (mc.player == null) return;
        Inventory inv = mc.player.getInventory();
        LAYOUT.clear();
        for (int i = 0; i <= OFFHAND; i++) {
            if (i >= 36 && i != OFFHAND) continue;
            ItemStack s = inv.getItem(i);
            if (!s.isEmpty()) LAYOUT.put(i, kind(s) + "|" + id(s));
        }
        save();
        tell(LAYOUT.isEmpty() ? "Layout cleared – your inventory is empty" : "✔ Layout saved – Sort puts every item back into its slot", 0x7CFF6B);
    }

    public static void clearLayout() {
        LAYOUT.clear();
        save();
        tell("Layout cleared", 0xFFC94D);
    }

    private static void load() {
        try {
            if (!Files.exists(FILE)) return;
            JsonObject o = GSON.fromJson(Files.readString(FILE, StandardCharsets.UTF_8), JsonObject.class);
            if (o == null || !o.has("slots")) return;
            for (var e : o.getAsJsonObject("slots").entrySet()) {
                int i = Integer.parseInt(e.getKey());
                if (i >= 0 && i < 36 || i == OFFHAND) LAYOUT.put(i, e.getValue().getAsString());
            }
        } catch (Exception e) {
            SlimeClient.LOG.warn("Couldn't read the sort layout: {}", e.toString());
        }
    }

    private static void save() {
        try {
            JsonObject slots = new JsonObject();
            LAYOUT.forEach((k, v) -> slots.addProperty(String.valueOf(k), v));
            JsonObject o = new JsonObject();
            o.add("slots", slots);
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, GSON.toJson(o), StandardCharsets.UTF_8);
        } catch (Exception e) {
            SlimeClient.LOG.warn("Couldn't save the sort layout: {}", e.toString());
        }
    }

    // ---------------------------------------------------------------- starting

    public static void start(Region r) {
        if (mc.player == null || mc.gameMode == null || menu != null) return;
        AbstractContainerMenu m = mc.player.containerMenu;
        if (r == Region.CONTAINER && !isStorage(m)) return;
        if (!m.getCarried().isEmpty()) {
            tell("Put down the item on your cursor first", 0xFFC94D);
            return;
        }
        List<Integer> pos = slotsOf(m, r);
        if (pos.isEmpty()) return;
        menu = m;
        region = r;
        positions = pos;
        offhand = -1;
        for (int p : pos) if (m.getSlot(p).container == mc.player.getInventory() && m.getSlot(p).getContainerSlot() == OFFHAND) offhand = p;
        plan = null;
        merging = true;
        moved = 0;
        replans = 0;
        FLASH.clear();
        tick();
    }

    /** The menu slots to sort, in the order they get filled (inventory: the big part first, then the hotbar). */
    private static List<Integer> slotsOf(AbstractContainerMenu m, Region r) {
        List<Integer> out = new ArrayList<>(), hotbar = new ArrayList<>();
        Inventory inv = mc.player.getInventory();
        boolean wholeHotbar = mod().hotbar.on() || hasLayout();
        int off = -1;
        for (Slot s : m.slots) {
            boolean mine = s.container == inv;
            if (r == Region.CONTAINER) {
                if (!mine) out.add(s.index);
                continue;
            }
            if (!mine) continue;
            int c = s.getContainerSlot();
            if (c == OFFHAND && m instanceof InventoryMenu) off = s.index;
            if (c >= 9 && c < 36) out.add(s.index);
            else if (c >= 0 && c < 9 && wholeHotbar) hotbar.add(s.index);
        }
        out.addAll(hotbar);
        if (off >= 0 && !out.isEmpty()) out.add(0, off);
        return out;
    }

    private static void cancel(String why) {
        menu = null;
        plan = null;
        if (why != null) tell(why, 0xFF6B6B);
    }

    // ---------------------------------------------------------------- every tick

    public static void tick() {
        if (menu == null) return;
        if (mc.player == null || mc.gameMode == null || mc.player.containerMenu != menu) {
            cancel(null);
            return;
        }
        int budget = switch (mod().speed.get()) {
            case "Gentle" -> 6;
            case "Fast" -> 24;
            default -> 600;
        };
        int guard = 0;
        while (budget > 0 && menu != null && guard++ < 400) {
            ItemStack carried = menu.getCarried();
            if (!carried.isEmpty()) {
                // a click didn't go as planned (lag): put what's on the cursor into a free slot and work it out again
                int free = firstEmpty();
                if (free < 0) {
                    cancel("Sorting stopped – no free slot for the item on your cursor");
                    return;
                }
                click(free);
                budget--;
                plan = null;
                continue;
            }
            if (merging) {
                int[] m = nextMerge();
                if (m != null) {
                    click(m[0]);
                    click(m[1]);
                    if (!menu.getCarried().isEmpty()) click(m[0]);
                    budget -= 3;
                    continue;
                }
                merging = false;
            }
            if (plan == null) plan = makePlan();
            int r = nextPlace();
            if (r == 1) {
                budget -= 3;
                continue;
            }
            if (r == 0) {
                finish();
                return;
            }
            // something changed under us: start over once or twice, then give up
            if (++replans > 3) {
                cancel("Sorting stopped – the items changed while sorting");
                return;
            }
            merging = true;
            plan = null;
        }
    }

    private static void finish() {
        menu = null;
        plan = null;
        if (mod().sound.on()) net.slimeclient.util.UiSound.play(net.slimeclient.util.UiSound.Kind.ON);
        if (mod().message.on()) tell(moved == 0 ? "Already sorted ✔" : "Sorted ✔  " + moved + (moved == 1 ? " stack moved" : " stacks moved"), 0x7CFF6B);
    }

    private static ItemStack at(int slot) {
        return menu.getSlot(slot).getItem();
    }

    private static void click(int slot) {
        mc.gameMode.handleInventoryMouseClick(menu.containerId, slot, 0, ClickType.PICKUP, mc.player);
    }

    private static int firstEmpty() {
        for (int p : positions) if (p != offhand && at(p).isEmpty()) return p;
        return -1;
    }

    /** Two part stacks of the same item: {from, into}. */
    private static int[] nextMerge() {
        for (int a = 0; a < positions.size(); a++) {
            ItemStack x = at(positions.get(a));
            if (x.isEmpty() || x.getCount() >= x.getMaxStackSize()) continue;
            for (int b = a + 1; b < positions.size(); b++) {
                ItemStack y = at(positions.get(b));
                if (!y.isEmpty() && ItemStack.isSameItemSameComponents(x, y)) return new int[]{positions.get(b), positions.get(a)};
            }
        }
        return null;
    }

    private static boolean same(ItemStack a, ItemStack b) {
        if (a.isEmpty() || b.isEmpty()) return a.isEmpty() && b.isEmpty();
        return a.getCount() == b.getCount() && ItemStack.isSameItemSameComponents(a, b);
    }

    /** 1 = moved a stack, 0 = all in place, -1 = the plan doesn't fit what's there any more. */
    private static int nextPlace() {
        for (int k = 0; k < positions.size(); k++) {
            ItemStack want = plan[k];
            int slot = positions.get(k);
            if (want.isEmpty() || same(at(slot), want)) continue;
            // from any slot that isn't finished yet (a slot that should end up empty can sit before this one)
            int from = -1;
            for (int j = 0; j < positions.size(); j++) {
                if (j == k || same(at(positions.get(j)), plan[j])) continue;
                if (same(at(positions.get(j)), want)) {
                    from = positions.get(j);
                    break;
                }
            }
            if (from < 0) return -1;
            click(from);
            click(slot);
            if (!menu.getCarried().isEmpty()) click(from);
            FLASH.put(slot, System.currentTimeMillis());
            moved++;
            return 1;
        }
        return 0;
    }

    // ---------------------------------------------------------------- the plan

    private static ItemStack[] makePlan() {
        int n = positions.size();
        ItemStack[] target = new ItemStack[n];
        java.util.Arrays.fill(target, ItemStack.EMPTY);
        List<ItemStack> pool = new ArrayList<>();
        for (int p : positions) if (!at(p).isEmpty()) pool.add(at(p).copy());
        boolean[] locked = new boolean[n];
        if (offhand >= 0) {
            int k = positions.indexOf(offhand);
            locked[k] = true;
            String key = LAYOUT.get(OFFHAND);
            ItemStack keep = key != null ? bestFor(key, pool) : null;
            if (keep == null) for (ItemStack s : pool) if (same(s, at(offhand))) { keep = s; break; }
            if (keep != null) {
                target[k] = keep;
                pool.remove(keep);
            }
        }
        if (region == Region.INVENTORY && hasLayout()) {
            Inventory inv = mc.player.getInventory();
            // the hotbar's layout first, so the sword / blocks land on 1, 2 … before the rest takes them
            List<Integer> order = new ArrayList<>();
            for (int k = 0; k < n; k++) order.add(k);
            order.sort(Comparator.comparingInt(k -> menu.getSlot(positions.get(k)).getContainerSlot()));
            for (int k : order) {
                Slot s = menu.getSlot(positions.get(k));
                if (s.container != inv || positions.get(k) == offhand) continue;
                String key = LAYOUT.get(s.getContainerSlot());
                if (key == null) continue;
                locked[k] = true;
                ItemStack best = bestFor(key, pool);
                if (best != null) {
                    target[k] = best;
                    pool.remove(best);
                }
            }
        }
        Map<String, Integer> totals = new HashMap<>();
        for (ItemStack s : pool) totals.merge(id(s), s.getCount(), Integer::sum);
        pool.sort(order(totals));
        int i = 0;
        for (int k = 0; k < n && i < pool.size(); k++) if (!locked[k]) target[k] = pool.get(i++);
        // more items than free slots: the layout's empty slots take the rest
        for (int k = 0; k < n && i < pool.size(); k++) if (locked[k] && target[k].isEmpty()) target[k] = pool.get(i++);
        return target;
    }

    private static ItemStack bestFor(String key, List<ItemStack> pool) {
        int bar = key.indexOf('|');
        String kind = bar < 0 ? key : key.substring(0, bar), id = bar < 0 ? key : key.substring(bar + 1);
        boolean similar = mod().similar.on();
        ItemStack best = null;
        for (ItemStack s : pool) {
            if (!(id(s).equals(id) || similar && kind(s).equals(kind))) continue;
            if (best == null || better(s, best, id)) best = s;
        }
        return best;
    }

    /** The exact item wins, then the more valuable one, the one with more durability left, the bigger stack. */
    private static boolean better(ItemStack a, ItemStack b, String id) {
        boolean ea = id(a).equals(id), eb = id(b).equals(id);
        if (ea != eb) return ea;
        int va = value(a), vb = value(b);
        if (va != vb) return va > vb;
        int da = a.isDamageableItem() ? a.getMaxDamage() - a.getDamageValue() : 0, db = b.isDamageableItem() ? b.getMaxDamage() - b.getDamageValue() : 0;
        if (da != db) return da > db;
        return a.getCount() > b.getCount();
    }

    private static Comparator<ItemStack> order(Map<String, Integer> totals) {
        boolean valuables = mod().valuables.on();
        Comparator<ItemStack> c = (a, b) -> 0;
        if (valuables) c = c.thenComparingInt(s -> value(s) >= 40 ? -value(s) : 0);
        c = switch (mod().order.get()) {
            case "A-Z" -> c.thenComparing(s -> s.getHoverName().getString().toLowerCase(java.util.Locale.ROOT));
            case "Amount" -> c.thenComparingInt(s -> -totals.getOrDefault(id(s), 0));
            default -> c.thenComparingInt(SmartSort::group);
        };
        return c.thenComparing(SmartSort::id)
                .thenComparingInt(s -> -s.getCount())
                .thenComparing(s -> s.getComponentsPatch().toString());
    }

    // ---------------------------------------------------------------- what an item is

    public static String id(ItemStack s) {
        return BuiltInRegistries.ITEM.getKey(s.getItem()).getPath();
    }

    /** What sort of item it is, for the layout ("any sword") and for grouping. */
    public static String kind(ItemStack s) {
        String p = id(s);
        if (p.endsWith("_sword")) return "sword";
        if (p.endsWith("_pickaxe")) return "pickaxe";
        if (p.endsWith("_axe")) return "axe";
        if (p.endsWith("_shovel")) return "shovel";
        if (p.endsWith("_hoe")) return "hoe";
        if (p.endsWith("_helmet")) return "helmet";
        if (p.endsWith("_chestplate")) return "chestplate";
        if (p.endsWith("_leggings")) return "leggings";
        if (p.endsWith("_boots")) return "boots";
        if (p.equals("golden_apple") || p.equals("enchanted_golden_apple")) return "gapple";
        if (p.equals("potion") || p.equals("splash_potion") || p.equals("lingering_potion")) return "potion";
        if (p.endsWith("arrow")) return "arrow";
        if (p.endsWith("shulker_box")) return "shulker";
        if (s.has(DataComponents.FOOD)) return "food";
        if (s.getItem() instanceof BlockItem) return "blocks";
        return p;
    }

    /** Weapons and tools, armor, fight helpers, food, blocks, the rest. */
    private static int group(ItemStack s) {
        String k = kind(s);
        return switch (k) {
            case "sword", "axe", "pickaxe", "shovel", "hoe", "bow", "crossbow", "trident", "mace", "shield", "fishing_rod" -> 0;
            case "helmet", "chestplate", "leggings", "boots", "elytra" -> 1;
            case "totem_of_undying", "gapple", "ender_pearl", "potion", "arrow", "firework_rocket", "end_crystal", "wind_charge" -> 2;
            case "food" -> 3;
            case "blocks", "shulker" -> 5;
            default -> 4;
        };
    }

    /** How valuable an item is (40 and up counts as a valuable and goes first). */
    public static int value(ItemStack s) {
        String p = id(s);
        int v;
        if (p.startsWith("netherite") || p.equals("nether_star") || p.equals("beacon") || p.equals("elytra") || p.equals("totem_of_undying")
                || p.equals("enchanted_golden_apple") || p.equals("dragon_egg") || p.equals("mace") || p.equals("heavy_core") || p.equals("trident")
                || p.equals("ancient_debris")) v = 100;
        else if (p.startsWith("diamond") || p.endsWith("shulker_box") || p.equals("enchanted_book") || p.equals("golden_apple")
                || p.equals("end_crystal") || p.equals("emerald_block") || p.equals("respawn_anchor") || p.equals("conduit")) v = 80;
        else if (p.startsWith("emerald") || p.startsWith("gold_") || p.equals("gold_ingot") || p.equals("ender_pearl") || p.equals("experience_bottle")
                || p.equals("iron_block") || p.equals("lapis_block") || p.equals("trial_key") || p.equals("ominous_trial_key")) v = 50;
        else v = 0;
        switch (s.getRarity()) {
            case EPIC -> v += 40;
            case RARE -> v += 25;
            case UNCOMMON -> v += 10;
            default -> {}
        }
        if (s.isEnchanted()) v += 15;
        return v;
    }

    private static void tell(String msg, int color) {
        if (mc.player != null) mc.player.displayClientMessage(Component.literal(msg).withColor(color), true);
    }
}
