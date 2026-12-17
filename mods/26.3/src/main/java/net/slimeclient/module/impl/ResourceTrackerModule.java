package net.slimeclient.module.impl;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.slimeclient.module.HudModule;
import net.slimeclient.module.setting.Setting;
import net.slimeclient.util.Render2D;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Resource Tracker (2.26): pick what you're farming (64 diamonds, 1728 iron …) and the HUD shows how far you are,
 * how fast it's going right now (the last 10 minutes) and about how long it still takes. Reaching a goal plays a
 * little fanfare once.
 */
public final class ResourceTrackerModule extends HudModule {
    public static final String[][] PRESETS = {
            {"Ores", "diamond", "iron_ingot", "gold_ingot", "emerald", "netherite_scrap", "ancient_debris", "coal", "lapis_lazuli", "redstone", "raw_iron", "raw_gold", "copper_ingot"},
            {"Farm", "wheat", "carrot", "potato", "sugar_cane", "melon_slice", "pumpkin", "beetroot", "cactus", "bamboo", "cocoa_beans", "nether_wart"},
            {"Mob drops", "ender_pearl", "blaze_rod", "gunpowder", "string", "bone", "slime_ball", "rotten_flesh", "spider_eye", "leather", "feather", "phantom_membrane"},
            {"Blocks", "oak_log", "spruce_log", "cobblestone", "deepslate", "obsidian", "sand", "glass", "stone", "quartz", "amethyst_shard"}};

    public final Setting.Items items = add(new Setting.Items("Tracked Items", "minecraft:diamond")
            .picker("Resource Tracker", "click an item to track it, click again to stop", PRESETS));
    public final Setting.Choice goal = add(new Setting.Choice("Goal", "64", "8", "16", "32", "64", "128", "256", "576", "1728"));
    public final Setting.Bool shulkers = add(new Setting.Bool("Count Shulker Box Contents", true));
    public final Setting.Bool timeLeft = add(new Setting.Bool("Show Time Left", true));
    public final Setting.Bool perHour = add(new Setting.Bool("Show Per Hour", true));
    public final Setting.Bool celebrate = add(new Setting.Bool("Celebrate Reached Goals", true));
    public final Setting.Bool hideDone = add(new Setting.Bool("Hide Reached Goals", false));

    private static final long WINDOW = 10 * 60_000L;
    private static final float W = 132, ROW = 24;

    private static final class Track {
        int count = -1;
        boolean done;
        long since;
        final ArrayDeque<long[]> gains = new ArrayDeque<>();
    }

    private final Map<String, Track> tracks = new HashMap<>();

    public ResourceTrackerModule() {
        super("Resource Tracker", "Set a goal like 64 diamonds – the HUD shows your progress, the speed and how long it still takes.", false, 0.995f, 0.42f);
    }

    private int goal() {
        try {
            return Integer.parseInt(goal.get());
        } catch (NumberFormatException e) {
            return 64;
        }
    }

    private static Item item(String id) {
        Identifier key = Identifier.tryParse(id);
        return key == null ? null : BuiltInRegistries.ITEM.getOptional(key).orElse(null);
    }

    private int count(Item item) {
        Inventory inv = mc.player.getInventory();
        int n = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.isEmpty()) continue;
            if (s.is(item)) n += s.getCount();
            if (shulkers.on()) {
                ItemContainerContents c = s.get(DataComponents.CONTAINER);
                if (c != null) n += c.nonEmptyItemCopyStream().filter(x -> x.is(item)).mapToInt(ItemStack::getCount).sum();
            }
        }
        return n;
    }

    @Override
    public void onTick() {
        if (mc.player == null) {
            tracks.clear();
            return;
        }
        long now = System.currentTimeMillis();
        int g = goal();
        tracks.keySet().retainAll(items.get());
        for (String id : items.get()) {
            Item it = item(id);
            if (it == null) continue;
            Track t = tracks.computeIfAbsent(id, k -> new Track());
            int c = count(it);
            if (t.count < 0) {
                // the first look: no gain, and a goal reached already isn't news
                t.count = c;
                t.done = c >= g;
                t.since = now;
                continue;
            }
            if (c > t.count) t.gains.add(new long[]{now, c - t.count});
            t.count = c;
            while (!t.gains.isEmpty() && now - t.gains.peekFirst()[0] > WINDOW) t.gains.pollFirst();
            if (c >= g && !t.done) {
                t.done = true;
                if (celebrate.on()) reached(it, g);
            } else if (c < g) t.done = false;
        }
    }

    private void reached(Item it, int g) {
        mc.player.sendOverlayMessage(Component.literal("★ Goal reached: " + g + "× " + new ItemStack(it).getHoverName().getString()).withColor(0x7CFF6B));
        mc.level.playLocalSound(mc.player.getX(), mc.player.getY(), mc.player.getZ(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.7f, 1.3f, false);
    }

    /** Items per hour, from the gains of the last 10 minutes (0 = nothing yet). */
    private static double rate(Track t, long now) {
        if (t.gains.isEmpty()) return 0;
        long sum = 0;
        for (long[] g : t.gains) sum += g[1];
        long from = Math.max(t.since, now - WINDOW);
        double ms = Math.max(60_000, now - from);
        return sum * 3_600_000.0 / ms;
    }

    private static String time(double ms) {
        long s = (long) (ms / 1000);
        if (s < 60) return s + "s";
        if (s < 3600) return (s / 60) + "m " + (s % 60) + "s";
        if (s < 360_000) return (s / 3600) + "h " + (s % 3600 / 60) + "m";
        return "99h+";
    }

    private record Row(ItemStack icon, int count, double rate, boolean done) {}

    private List<Row> rows(boolean editing) {
        List<Row> out = new ArrayList<>();
        long now = System.currentTimeMillis();
        int g = goal();
        if (mc.player != null) {
            for (String id : items.get()) {
                Item it = item(id);
                Track t = tracks.get(id);
                if (it == null || t == null || t.count < 0) continue;
                boolean done = t.count >= g;
                if (done && hideDone.on() && !editing) continue;
                out.add(new Row(new ItemStack(it), t.count, rate(t, now), done));
            }
        }
        if (out.isEmpty() && (editing || mc.player == null)) out.add(new Row(new ItemStack(Items.DIAMOND), Math.min(37, g - 1), 52, false));
        return out;
    }

    @Override
    public float width() {
        return W;
    }

    @Override
    public float height() {
        return Math.max(1, rows(true).size()) * ROW + 4;
    }

    @Override
    public void render(GuiGraphicsExtractor ctx, int sw, int sh, boolean editing) {
        if (!editing && rows(false).isEmpty()) return;
        super.render(ctx, sw, sh, editing);
    }

    @Override
    public void draw(GuiGraphicsExtractor ctx, boolean editing) {
        List<Row> list = rows(editing);
        float h = Math.max(1, list.size()) * ROW + 4;
        panel(ctx, W, h);
        int g = goal();
        float y = 2;
        int i = 0;
        for (Row r : list) {
            ctx.item(r.icon, 4, (int) y + 3);
            String txt = r.count + " / " + g;
            Render2D.text(ctx, txt, 24, y + 3, r.done ? labelColor() : valueColor(i * 0.15f), 1, true);
            float tx = 24 + Render2D.width(txt) + 4;
            if (perHour.on() && r.rate > 0 && !r.done) Render2D.text(ctx, "+" + Math.round(r.rate) + "/h", tx, y + 4.5f, 0xFF9AA59D, 0.75f, true);
            String right = r.done ? "✔" : timeLeft.on() ? (r.rate > 0 ? time((g - r.count) / r.rate * 3_600_000) : "–") : null;
            if (right != null) Render2D.text(ctx, right, W - 5 - Render2D.width(right) * (r.done ? 1 : 0.85f), y + (r.done ? 3 : 4), r.done ? labelColor() : 0xFFD8E0DA, r.done ? 1 : 0.85f, true);
            // the bar
            float bx = 24, bw = W - 29, by = y + 15;
            float p = Math.min(1, r.count / (float) g);
            Render2D.roundRect(ctx, bx, by, bw, 4, 2, 0x50FFFFFF);
            if (p > 0) Render2D.roundRect(ctx, bx, by, Math.max(4, bw * p), 4, 2, r.done ? labelColor() : Render2D.lerpColor(0xFFFFC94D, labelColor(), p));
            y += ROW;
            i++;
        }
    }
}
