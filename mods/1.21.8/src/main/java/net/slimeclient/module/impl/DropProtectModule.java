package net.slimeclient.module.impl;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.slimeclient.module.Module;
import net.slimeclient.module.setting.Setting;

/**
 * Drop Protection (2.25): the items you pick can't be dropped by accident – Q (or Ctrl+Q) on them in the hotbar does
 * nothing, and in inventories neither Q on the slot nor clicking them out of the window throws them. Press Q twice
 * quickly to drop one anyway. Hooked in LocalPlayerDropMixin (the hotbar) and ContainerDropMixin (inventories).
 */
public final class DropProtectModule extends Module {
    public final Setting.Items items = add(new Setting.Items("Protected Items", "minecraft:netherite_sword", "minecraft:diamond_sword",
            "minecraft:totem_of_undying", "minecraft:enchanted_golden_apple", "minecraft:elytra", "minecraft:mace", "minecraft:trident")
            .picker("Drop Protection", "click an item to protect it, click again to stop", PRESETS));
    public final Setting.Bool enchanted = add(new Setting.Bool("Also Every Enchanted Item", false));
    public final Setting.Bool inventories = add(new Setting.Bool("Also In Inventories", true));
    public final Setting.Bool armorStands = add(new Setting.Bool("Armor Stand Protection", true));
    public final Setting.Bool doubleTap = add(new Setting.Bool("Press Q Twice To Drop Anyway", true));
    public final Setting.Bool message = add(new Setting.Bool("Show A Message", true));

    public static final String[][] PRESETS = {
            {"Weapons", "netherite_sword", "diamond_sword", "netherite_axe", "diamond_axe", "mace", "trident", "bow", "crossbow"},
            {"Tools", "netherite_pickaxe", "diamond_pickaxe", "netherite_shovel", "diamond_shovel", "netherite_hoe", "shears", "fishing_rod"},
            {"PvP", "totem_of_undying", "enchanted_golden_apple", "golden_apple", "ender_pearl", "end_crystal", "respawn_anchor", "elytra"}};

    private static final long DOUBLE_TAP_MS = 450;
    private long lastBlockedAt;
    private String lastBlocked = "";

    public DropProtectModule() {
        super("Drop Protection", "The items you pick can't be dropped by accident – pressing Q on them in your hotbar does nothing.", Category.PLAYER, false);
    }

    public boolean protects(ItemStack s) {
        if (!isEnabled() || s == null || s.isEmpty()) return false;
        if (enchanted.on() && s.isEnchanted()) return true;
        return items.has(BuiltInRegistries.ITEM.getKey(s.getItem()).toString());
    }

    /** Q on the held item: true = don't drop it. A second Q right after lets it go (when that option is on). */
    public boolean blockHotbarDrop() {
        return mc.player != null && guard(mc.player.getMainHandItem());
    }

    /** Throwing from an inventory (Q on a slot, or clicking the carried stack out of the window). */
    public boolean blockInventoryDrop(ItemStack s) {
        return inventories.on() && guard(s);
    }

    private boolean guard(ItemStack s) {
        if (!protects(s)) return false;
        String id = BuiltInRegistries.ITEM.getKey(s.getItem()).toString();
        long now = System.currentTimeMillis();
        if (doubleTap.on() && id.equals(lastBlocked) && now - lastBlockedAt < DOUBLE_TAP_MS) {
            lastBlockedAt = 0;
            return false;
        }
        lastBlocked = id;
        lastBlockedAt = now;
        tell(s);
        return true;
    }

    private void tell(ItemStack s) {
        if (!message.on() || mc.player == null) return;
        String hint = doubleTap.on() ? " – press Q twice to drop it" : "";
        mc.player.displayClientMessage(Component.literal("🔒 " + s.getHoverName().getString() + " is drop-protected" + hint).withColor(0xFFC94D), true);
    }

    private long lastStandMsg;

    /**
     * Armor Stand Protection: right-click on an armor stand while either hand holds a protected item – true = don't.
     * (Elytra mace: someone places a stand, your elytra lands on it instead of on you, and they take it.)
     */
    public boolean blockArmorStand(net.minecraft.world.entity.Entity target) {
        if (!isEnabled() || !armorStands.on() || mc.player == null || !(target instanceof net.minecraft.world.entity.decoration.ArmorStand)) return false;
        for (net.minecraft.world.InteractionHand h : net.minecraft.world.InteractionHand.values()) {
            ItemStack s = mc.player.getItemInHand(h);
            if (!protects(s)) continue;
            long now = System.currentTimeMillis();
            if (message.on() && now - lastStandMsg > 1500) {
                lastStandMsg = now;
                mc.player.displayClientMessage(Component.literal("\uD83D\uDD12 " + s.getHoverName().getString() + " can't go on armor stands (Armor Stand Protection)").withColor(0xFFC94D), true);
            }
            return true;
        }
        return false;
    }
}
