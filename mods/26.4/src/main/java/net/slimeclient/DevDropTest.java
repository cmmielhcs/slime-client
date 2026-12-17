package net.slimeclient;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.slimeclient.module.ModuleManager;

/** Dev-only (-Pdroptest): Drop Protection (Q on a protected sword, twice, and in the inventory) and Inventory Highlight. */
final class DevDropTest {
    static final boolean ON = Boolean.getBoolean("slimeclient.droptest");

    private DevDropTest() {}

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name, mc.gameRenderer.mainRenderTarget(), 1, msg -> SlimeClient.LOG.info("Drop test: {}", msg.getString()));
    }

    private static String slot0(Minecraft mc) {
        var s = mc.player.getInventory().getItem(0);
        return s.isEmpty() ? "empty" : s.getCount() + "x " + s.getItem();
    }

    private static boolean drop(Minecraft mc) {
        String before = mc.player.getMainHandItem().getCount() + "x " + mc.player.getMainHandItem().getItem();
        mc.gameMode.dropItem(mc.player, false);
        return !before.equals(mc.player.getMainHandItem().getCount() + "x " + mc.player.getMainHandItem().getItem());
    }

    static void tick(Minecraft mc, int w) {
        try {
            run(mc, w);
        } catch (Exception e) {
            SlimeClient.LOG.error("Drop test failed", e);
            mc.stop();
        }
    }

    private static void run(Minecraft mc, int w) {
        if (w == 20) {
            mc.player.connection.sendCommand("gamemode survival");
            mc.player.connection.sendCommand("clear @s");
            mc.player.connection.sendCommand("item replace entity @s hotbar.0 with minecraft:netherite_sword");
            mc.player.connection.sendCommand("item replace entity @s hotbar.1 with minecraft:cobblestone 32");
            mc.player.connection.sendCommand("item replace entity @s hotbar.2 with minecraft:totem_of_undying");
            mc.player.connection.sendCommand("item replace entity @s inventory.0 with minecraft:diamond 12");
            mc.player.connection.sendCommand("item replace entity @s inventory.4 with minecraft:enchanted_golden_apple 3");
            mc.player.connection.sendCommand("item replace entity @s inventory.9 with minecraft:dirt 64");
            mc.player.connection.sendCommand("item replace entity @s inventory.13 with minecraft:emerald 5");
            ModuleManager.DROP_PROTECT.setEnabled(true);
            ModuleManager.DROP_PROTECT.items.get().add("minecraft:netherite_sword");
            ModuleManager.ITEM_HIGHLIGHT.setEnabled(true);
        }
        if (w == 40) {
            mc.player.getInventory().setSelectedSlot(0);
        }
        if (w == 45) {
            boolean dropped = drop(mc);
            SlimeClient.LOG.info("Drop test: Q on protected sword -> dropped={} slot0={}", dropped, slot0(mc));
        }
        if (w == 47) shot(mc, "droptest_1_blocked.png");
        if (w == 60) {
            boolean a = drop(mc), b = drop(mc);
            SlimeClient.LOG.info("Drop test: Q twice -> {} then {} slot0={}", a, b, slot0(mc));
        }
        if (w == 80) {
            mc.player.connection.sendCommand("item replace entity @s hotbar.0 with minecraft:netherite_sword");
            mc.player.getInventory().setSelectedSlot(1);
        }
        if (w == 85) {
            boolean dropped = drop(mc);
            SlimeClient.LOG.info("Drop test: Q on cobblestone (not protected) -> dropped={}", dropped);
        }
        if (w == 100) mc.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
        if (w == 110) {
            // Q on the protected sword's slot in the inventory (hotbar slot 0 = menu slot 36)
            var menu = mc.player.containerMenu;
            mc.gameMode.handleContainerInput(menu.containerId, 36, 0, net.minecraft.world.inventory.ContainerInput.THROW, mc.player);
        }
        if (w == 120) SlimeClient.LOG.info("Drop test: inventory Q on sword -> slot0={}", slot0(mc));
        if (w == 125) shot(mc, "droptest_2_inventory_highlight.png");
        if (w == 140) mc.stop();
    }
}
