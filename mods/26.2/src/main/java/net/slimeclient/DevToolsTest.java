package net.slimeclient;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.network.chat.Component;
import net.slimeclient.module.HudModule;
import net.slimeclient.module.Module;
import net.slimeclient.module.ModuleManager;

/** Dev-only (-Ptoolstest): the 2.28 modules – Chunk Borders, Light Level, Minimap (both styles), HUDs and Scoreboard. */
final class DevToolsTest {
    static final boolean ON = Boolean.getBoolean("slimeclient.toolstest");

    private DevToolsTest() {}

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name, mc.gameRenderer.mainRenderTarget(), 1, msg -> SlimeClient.LOG.info("Tools test: {}", msg.getString()));
    }

    private static void on(String name) {
        Module m = ModuleManager.byName(name);
        if (m == null) throw new IllegalStateException("no module " + name);
        m.setEnabled(true);
    }

    private static void at(String name, float rx, float ry) {
        if (ModuleManager.byName(name) instanceof HudModule h) {
            h.rx = rx;
            h.ry = ry;
        }
    }

    static void tick(Minecraft mc, int w) {
        try {
            run(mc, w);
        } catch (Exception e) {
            SlimeClient.LOG.error("Tools test failed", e);
            mc.stop();
        }
    }

    private static void run(Minecraft mc, int w) {
        var c = mc.player.connection;
        if (w == 20) {
            c.sendCommand("gamemode creative");
            c.sendCommand("time set midnight");
            c.sendCommand("gamerule doDaylightCycle false");
            c.sendCommand("clear @s");
            c.sendCommand("item replace entity @s inventory.0 with minecraft:diamond 12");
            c.sendCommand("item replace entity @s inventory.5 with minecraft:torch 40");
            c.sendCommand("item replace entity @s inventory.12 with minecraft:oak_log 23");
            c.sendCommand("item replace entity @s inventory.20 with minecraft:golden_apple 3");
            // an open stone floor so the lines and light marks are easy to see
            c.sendCommand("fill ~-12 ~ ~-12 ~12 ~14 ~12 minecraft:air");
            c.sendCommand("fill ~-12 ~-1 ~-12 ~12 ~-1 ~12 minecraft:stone");
            c.sendCommand("fill ~-3 ~ ~3 ~-1 ~2 ~5 minecraft:oak_planks");
            c.sendCommand("setblock ~9 ~ ~9 minecraft:torch"); // lights one corner only
            c.sendCommand("difficulty easy");
            for (String n : new String[]{"Waypoints", "Keystrokes", "Resource Tracker", "Lyrics", "Direction", "Memory", "Speed", "Server Address", "Armor Status"}) {
                Module m = ModuleManager.byName(n);
                if (m != null) m.setEnabled(false);
            }
            c.sendCommand("scoreboard objectives add slime dummy \"Slime Test\"");
            c.sendCommand("scoreboard objectives setdisplay sidebar slime");
            c.sendCommand("scoreboard players set Kills slime 12");
            c.sendCommand("scoreboard players set Coins slime 1250");
            c.sendCommand("scoreboard players set Wins slime 3");
            mc.player.setXRot(20);
            mc.player.setYRot(0);
            for (String n : new String[]{"Chunk Borders", "Light Level", "Minimap", "Inventory HUD", "Mob Health", "Kill Feed", "Session Timer", "Scoreboard", "Streamer Mode", "Coordinates"}) on(n);
            at("Inventory HUD", 0.5f, 0.8f);
            at("Mob Health", 0.5f, 0.05f);
            at("Kill Feed", 0.995f, 0.62f);
            at("Scoreboard", 0.995f, 0.38f);
        }
        if (w == 40) c.sendCommand("summon zombie ~ ~ ~3 {NoAI:1b,PersistenceRequired:1b,Health:13f}");
        if (w == 50) {
            var feed = ModuleManager.KILL_FEED;
            feed.onMessage(Component.translatable("death.attack.player", Component.literal("Zombie"), mc.player.getName()), false);
            feed.onMessage(Component.translatable("death.attack.mob", Component.literal("Alex"), Component.literal("Creeper")), false);
            feed.onMessage(Component.literal("Steve was slain by Notch"), false);
        }
        if (w == 80) {
            SlimeClient.LOG.info("Tools test: light marks={} mobHealthAllowed={}", ModuleManager.LIGHT_LEVEL.marks().size(),
                    net.slimeclient.module.impl.InfoHud.MobHealth.allowed());
            shot(mc, "toolstest_1_classic.png");
        }
        if (w == 85) {
            ModuleManager.MINIMAP.style.set("3D");
            mc.player.setXRot(55);
        }
        if (w == 110) shot(mc, "toolstest_2_3d.png");
        if (w == 115) {
            ModuleManager.SCOREBOARD.numbers.set(true);
            ModuleManager.MINIMAP.rotate.set(false);
            mc.player.setYRot(mc.player.getYRot() + 90);
        }
        if (w == 140) shot(mc, "toolstest_3_turned.png");
        if (w == 150) mc.stop();
    }
}
