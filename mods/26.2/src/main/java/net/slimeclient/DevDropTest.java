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
            boolean dropped = mc.player.drop(false);
            SlimeClient.LOG.info("Drop test: Q on protected sword -> dropped={} slot0={}", dropped, slot0(mc));
        }
        if (w == 47) shot(mc, "droptest_1_blocked.png");
        if (w == 60) {
            boolean a = mc.player.drop(false), b = mc.player.drop(false);
            SlimeClient.LOG.info("Drop test: Q twice -> {} then {} slot0={}", a, b, slot0(mc));
        }
        if (w == 80) {
            mc.player.connection.sendCommand("item replace entity @s hotbar.0 with minecraft:netherite_sword");
            mc.player.getInventory().setSelectedSlot(1);
        }
        if (w == 85) {
            boolean dropped = mc.player.drop(false);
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
        // Armor Stand Protection: a stand 2 blocks ahead, elytra (protected by default) in hand, right-click it
        if (w == 140) {
            mc.gui.setScreen(null);
            mc.player.connection.sendCommand("kill @e[type=armor_stand]");
            mc.player.connection.sendCommand("tp @s ~ ~ ~ 0 0");
            mc.player.connection.sendCommand("summon armor_stand ^ ^ ^2 {Rotation:[180f,0f]}");
            mc.player.connection.sendCommand("item replace entity @s hotbar.3 with minecraft:elytra");
        }
        if (w == 150) {
            mc.player.getInventory().setSelectedSlot(3);
            var stand = mc.level.getEntitiesOfClass(net.minecraft.world.entity.decoration.ArmorStand.class, mc.player.getBoundingBox().inflate(6)).stream().findFirst().orElse(null);
            if (stand != null) mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, stand.position().add(0, 1.2, 0));
        }
        if (w == 155) rightClick(mc);
        if (w == 157) {
            // a clean picture: no command feedback in chat, no toasts
            mc.gui.hud.getChat().clearMessages(false);
            mc.gui.toastManager().clear();
        }
        if (w == 162) shot(mc, "droptest_3_armorstand.png");
        if (w == 170) SlimeClient.LOG.info("Drop test: armor stand with protection -> hand={} stand chest={}", hand(mc), standChest(mc));
        if (w == 175) ModuleManager.DROP_PROTECT.armorStands.set(false);
        if (w == 180) {
            var hr = mc.hitResult;
            SlimeClient.LOG.info("Drop test: aim={} blocks={}", hr == null ? "null" : hr.getType() + (hr instanceof net.minecraft.world.phys.EntityHitResult e ? " " + e.getEntity().getType() : ""),
                    hr instanceof net.minecraft.world.phys.EntityHitResult e2 && ModuleManager.DROP_PROTECT.blockArmorStand(e2.getEntity()));
            rightClick(mc);
        }
        if (w == 197) {
            SlimeClient.LOG.info("Drop test: armor stand without protection -> hand={} stand chest={}", hand(mc), standChest(mc));
            ModuleManager.DROP_PROTECT.armorStands.set(true);
        }
        if (w == 200) mc.stop();
    }

    /** What a right-click runs (Minecraft.startUseItem), with the use key's own timing out of the way. */
    private static void rightClick(Minecraft mc) {
        try {
            var m = Minecraft.class.getDeclaredMethod("startUseItem");
            m.setAccessible(true);
            m.invoke(mc);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }

    private static String hand(Minecraft mc) {
        var s = mc.player.getMainHandItem();
        return s.isEmpty() ? "empty" : s.getItem().toString();
    }

    private static String standChest(Minecraft mc) {
        var stand = mc.level.getEntitiesOfClass(net.minecraft.world.entity.decoration.ArmorStand.class, mc.player.getBoundingBox().inflate(6)).stream().findFirst().orElse(null);
        if (stand == null) return "no stand";
        var s = stand.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST);
        return s.isEmpty() ? "empty" : s.getItem().toString();
    }
}
