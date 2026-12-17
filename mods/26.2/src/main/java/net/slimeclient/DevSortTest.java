package net.slimeclient;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.sort.SmartSort;

/** Dev-only (-Psorttest): Smart Sort (inventory, layout, chest) and the Resource Tracker HUD. */
final class DevSortTest {
    static final boolean ON = Boolean.getBoolean("slimeclient.sorttest");
    private static BlockPos chest;

    private DevSortTest() {}

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name, mc.gameRenderer.mainRenderTarget(), 1, msg -> SlimeClient.LOG.info("Sort test: {}", msg.getString()));
    }

    private static void cmd(Minecraft mc, String c) {
        mc.player.connection.sendCommand(c);
    }

    private static String inv(Minecraft mc) {
        StringBuilder b = new StringBuilder();
        var inv = mc.player.getInventory();
        for (int i = 0; i < 36; i++) {
            var s = inv.getItem(i);
            if (!s.isEmpty()) b.append(i).append('=').append(s.getCount()).append(SmartSort.id(s)).append(' ');
        }
        var o = inv.getItem(40);
        if (!o.isEmpty()) b.append("offhand=").append(o.getCount()).append(SmartSort.id(o));
        return b.toString();
    }

    static void tick(Minecraft mc, int w) {
        try {
            run(mc, w);
        } catch (Exception e) {
            SlimeClient.LOG.error("Sort test failed", e);
            mc.stop();
        }
    }

    private static void run(Minecraft mc, int w) {
        if (w == 20) {
            cmd(mc, "gamemode survival");
            cmd(mc, "clear @s");
            String[] mess = {"hotbar.0 cobblestone 20", "hotbar.2 bread 7", "hotbar.4 diamond_sword", "hotbar.7 cobblestone 30",
                    "inventory.0 dirt 12", "inventory.3 diamond 5", "inventory.5 oak_planks 64", "inventory.8 cobblestone 40",
                    "inventory.11 totem_of_undying", "inventory.14 dirt 33", "inventory.17 iron_ingot 9", "inventory.20 golden_apple 3",
                    "inventory.22 netherite_pickaxe", "inventory.25 bread 20", "inventory.26 arrow 16", "inventory.4 enchanted_golden_apple 2",
                    "weapon.offhand cobblestone 10"};
            for (String m : mess) {
                String[] p = m.split(" ");
                cmd(mc, "item replace entity @s " + p[0] + " with minecraft:" + p[1] + (p.length > 2 ? " " + p[2] : ""));
            }
            ModuleManager.SMART_SORT.setEnabled(true);
            ModuleManager.RESOURCE_TRACKER.setEnabled(true);
            ModuleManager.RESOURCE_TRACKER.items.get().add("minecraft:iron_ingot");
            ModuleManager.RESOURCE_TRACKER.goal.set("16");
            chest = mc.player.blockPosition().relative(mc.player.getDirection(), 2);
            cmd(mc, "setblock " + chest.getX() + " " + chest.getY() + " " + chest.getZ() + " minecraft:chest");
        }
        if (w == 30) {
            String[] items = {"0 stone 10", "4 diamond 3", "6 stone 50", "9 rotten_flesh 12", "13 elytra 1", "15 stone 30", "20 ender_pearl 4",
                    "21 rotten_flesh 20", "26 netherite_ingot 2", "2 oak_log 17", "18 oak_log 30"};
            for (String it : items) {
                String[] p = it.split(" ");
                cmd(mc, "item replace block " + chest.getX() + " " + chest.getY() + " " + chest.getZ() + " container." + p[0] + " with minecraft:" + p[1] + " " + p[2]);
            }
        }
        if (w == 40) mc.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
        if (w == 45) {
            SlimeClient.LOG.info("Sort test: before {}", inv(mc));
            shot(mc, "sorttest_1_before.png");
        }
        if (w == 50) SmartSort.start(SmartSort.Region.INVENTORY);
        if (w == 51) shot(mc, "sorttest_2_flash.png");
        if (w == 65) {
            SlimeClient.LOG.info("Sort test: sorted {}", inv(mc));
            shot(mc, "sorttest_3_sorted.png");
        }
        // the layout: sword on 1, cobblestone on 2 – save it, mix things up, sort again
        if (w == 70) {
            mc.gui.setScreen(null);
            cmd(mc, "clear @s");
            cmd(mc, "item replace entity @s hotbar.0 with minecraft:iron_sword");
            cmd(mc, "item replace entity @s hotbar.1 with minecraft:cobblestone 64");
            cmd(mc, "item replace entity @s hotbar.2 with minecraft:bread 16");
            cmd(mc, "item replace entity @s weapon.offhand with minecraft:totem_of_undying");
        }
        if (w == 80) SmartSort.saveLayout();
        if (w == 85) {
            cmd(mc, "clear @s");
            cmd(mc, "item replace entity @s hotbar.3 with minecraft:dirt 64");
            cmd(mc, "item replace entity @s hotbar.0 with minecraft:sand 64");
            cmd(mc, "item replace entity @s inventory.10 with minecraft:diamond_sword");
            cmd(mc, "item replace entity @s inventory.12 with minecraft:cobblestone 20");
            cmd(mc, "item replace entity @s inventory.19 with minecraft:stone 64");
            cmd(mc, "item replace entity @s inventory.24 with minecraft:cooked_beef 8");
            cmd(mc, "item replace entity @s inventory.2 with minecraft:wooden_sword");
            cmd(mc, "item replace entity @s weapon.offhand with minecraft:shield");
            cmd(mc, "item replace entity @s inventory.15 with minecraft:totem_of_undying");
        }
        if (w == 95) mc.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
        if (w == 100) SlimeClient.LOG.info("Sort test: layout before {}", inv(mc));
        if (w == 102) SmartSort.start(SmartSort.Region.INVENTORY);
        if (w == 115) {
            SlimeClient.LOG.info("Sort test: layout sorted {}", inv(mc));
            shot(mc, "sorttest_4_layout.png");
        }
        if (w == 118) {
            mc.gui.setScreen(null);
            SmartSort.clearLayout();
        }
        if (w == 125) {
            mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(chest));
            mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(chest), Direction.UP, chest, false));
        }
        if (w == 135) shot(mc, "sorttest_5_chest_before.png");
        if (w == 138) SmartSort.start(SmartSort.Region.CONTAINER);
        if (w == 150) {
            StringBuilder b = new StringBuilder();
            var m = mc.player.containerMenu;
            for (int i = 0; i < 27; i++) {
                var s = m.getSlot(i).getItem();
                if (!s.isEmpty()) b.append(i).append('=').append(s.getCount()).append(SmartSort.id(s)).append(' ');
            }
            SlimeClient.LOG.info("Sort test: chest sorted {} ({})", b, m.getClass().getSimpleName());
            shot(mc, "sorttest_6_chest_sorted.png");
        }
        if (w == 155) {
            mc.gui.setScreen(null);
            cmd(mc, "give @s minecraft:iron_ingot 5");
        }
        if (w == 175) cmd(mc, "give @s minecraft:iron_ingot 3");
        if (w == 190) {
            cmd(mc, "give @s minecraft:diamond 9");
            cmd(mc, "give @s minecraft:iron_ingot 10");
        }
        if (w == 200) shot(mc, "sorttest_7_tracker.png");
        if (w == 215) mc.stop();
    }
}
