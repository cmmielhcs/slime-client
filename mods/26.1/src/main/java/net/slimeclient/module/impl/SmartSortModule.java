package net.slimeclient.module.impl;

import net.slimeclient.module.Module;
import net.slimeclient.module.setting.Setting;
import net.slimeclient.sort.SmartSort;

/**
 * Smart Sort (2.26): a sort button on chests, shulker boxes and the inventory (and the Sort key, R) – valuables
 * first, the same items side by side. In the inventory a saved layout comes first: save it once and every sort puts
 * the sword back on 1, the blocks on 2 … The sorting itself is in {@link SmartSort}; the buttons in SmartSortMixin.
 */
public final class SmartSortModule extends Module {
    public final Setting.Choice order = add(new Setting.Choice("Order", "Smart", "Smart", "A-Z", "Amount"));
    public final Setting.Bool valuables = add(new Setting.Bool("Valuables First", true));
    public final Setting.Bool similar = add(new Setting.Bool("Match Similar Items", true));
    public final Setting.Bool hotbar = add(new Setting.Bool("Sort Hotbar Too", false));
    public final Setting.Choice speed = add(new Setting.Choice("Speed", "Instant", "Instant", "Fast", "Gentle"));
    public final Setting.Bool buttons = add(new Setting.Bool("Show Buttons", true));
    public final Setting.Bool sound = add(new Setting.Bool("Sound", true));
    public final Setting.Bool message = add(new Setting.Bool("Show A Message", true));

    public SmartSortModule() {
        super("Smart Sort", "Sorts chests and your inventory with one click (or R) – valuables first, same items together, your hotbar layout kept.", Category.PLAYER, true);
    }

    @Override
    public void onTick() {
        SmartSort.tick();
    }
}
