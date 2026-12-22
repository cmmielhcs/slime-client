package net.slimeclient;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.slimeclient.gui.ChestSearchScreen;
import net.slimeclient.gui.PingWheelScreen;
import net.slimeclient.net.PartyPings;
import net.slimeclient.util.McCompat;
import net.slimeclient.world.ChestSearch;

/** Dev-only (-Pplacetest, with tools/hideout-dev-server.js running): Chest Search and Party Pings (the server's bot pings back). */
final class DevPlaceTest {
    static final boolean ON = Boolean.getBoolean("slimeclient.placetest");

    private DevPlaceTest() {}

    private static void check(String what, boolean good) {
        SlimeClient.LOG.info("Hideout test: {} {}", good ? "PASS" : "FAIL", what);
    }

    private static void click(KeyMapping k) {
        KeyMapping.click(com.mojang.blaze3d.platform.InputConstants.getKey(k.saveString()));
    }

    static void tick(Minecraft mc, int w) {
        var cmd = mc.player.connection;
        switch (w) {
            case 5 -> {
                cmd.sendCommand("time set 6000");
                cmd.sendCommand("tp @s 0.5 150 0.5 180 35");
                cmd.sendCommand("fill -12 149 -12 12 149 12 grass_block");
                cmd.sendCommand("setblock 0 150 -2 chest[facing=south,type=left]{Items:[{Slot:0b,id:\"minecraft:diamond\",count:12},{Slot:3b,id:\"minecraft:bread\",count:7}]}");
                cmd.sendCommand("setblock -1 150 -2 chest[facing=south,type=right]{Items:[{Slot:1b,id:\"minecraft:diamond_pickaxe\",count:1}]}");
                cmd.sendCommand("setblock 5 150 -6 barrel{Items:[{Slot:0b,id:\"minecraft:diamond\",count:30}]}");
            }
            case 40 -> {
                check("chest in view", mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult);
                mc.options.keyUse.setDown(true);
                click(mc.options.keyUse);
            }
            case 42 -> mc.options.keyUse.setDown(false);
            case 60 -> {
                check("chest opened", McCompat.screen() != null);
                mc.player.closeContainer();
            }
            case 70 -> {
                var f = ChestSearch.find("diam");
                check("diamonds remembered", f.size() == 2 && f.get(0).count == 12 && f.get(0).boxes.size() == 1);
                check("other words", ChestSearch.find("gold").isEmpty() && ChestSearch.find("diamond pick").size() == 1);
                ChestSearchScreen s = new ChestSearchScreen();
                McCompat.setScreen(s);
                s.text("dia");
            }
            case 85 -> {
                DevShots.grab(mc, "place_1_search.png");
                ChestSearch.mark(ChestSearch.find("diamond").get(0));
                McCompat.setScreen(null);
            }
            case 105 -> DevShots.grab(mc, "place_2_marked.png");
            case 110 -> {
                SlimeClient.LOG.info("Hideout test: ping refused in an own world: {}", PartyPings.refused());
                check("no pings where nobody can be", PartyPings.refused() != null);
                net.slimeclient.world.WorldHost.toggle(mc);
            }
            case 150 -> {
                check("pings work while hosting: " + PartyPings.refused(), PartyPings.refused() == null);
                PartyPings.ping(0);
            }
            case 180 -> DevShots.grab(mc, "place_3_pings.png");
            case 182 -> {
                mc.player.setYRot(60);
                McCompat.setScreen(new PingWheelScreen(0));
            }
            case 195 -> DevShots.grab(mc, "place_4_wheel.png");
            case 198 -> McCompat.setScreen(null);
            case 200 -> cmd.sendCommand("fill -1 150 -2 0 150 -2 air");
            case 320 -> check("gone chest forgotten", ChestSearch.find("diamond").isEmpty());
            case 325 -> mc.stop();
            default -> { }
        }
    }
}
