package net.slimeclient;

import net.minecraft.client.Minecraft;
import net.minecraft.client.CameraType;
import net.minecraft.client.Screenshot;
import net.slimeclient.cosmetic.Cosmetics;
import net.slimeclient.cosmetic.DeathFx;
import net.slimeclient.net.SlimeNet;

import java.util.Set;

/** Dev-only (-Dslimeclient.deathtest=true, with the UI test's world): every death effect, then a real death. */
final class DevDeathTest {
    static final boolean ON = Boolean.getBoolean("slimeclient.deathtest");

    private DevDeathTest() {}

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name, mc.gameRenderer.mainRenderTarget(), 1, msg -> SlimeClient.LOG.info("Death test: {}", msg.getString()));
    }

    /** An effect on the ground a few blocks in front of the player. */
    private static void ahead(Minecraft mc, String kind) {
        double yaw = Math.toRadians(mc.player.getYRot());
        DeathFx.start(kind, mc.player.getX() - Math.sin(yaw) * 4.5, mc.player.getY(), mc.player.getZ() + Math.cos(yaw) * 4.5);
    }

    static void tick(Minecraft mc, int t) {
        if (mc.player == null) return;
        switch (t) {
            case 10 -> {
                mc.player.connection.sendCommand("time set 12600");
                mc.player.connection.sendCommand("tp @s ~ 180 ~");
                mc.player.connection.sendCommand("fill ~-9 179 ~-9 ~9 179 ~9 minecraft:grass_block");
                mc.player.connection.sendCommand("gamerule doImmediateRespawn false");
                mc.player.connection.sendCommand("gamerule doDaylightCycle false");
            }
            case 20 -> {
                mc.player.getAbilities().flying = false;
                mc.player.onUpdateAbilities();
                mc.player.setXRot(8);
                mc.gui.hud.getChat().clearMessages(false);
            }
            case 40 -> ahead(mc, "slime");
            case 47 -> shot(mc, "death_1_slime.png");
            case 60 -> ahead(mc, "soul");
            case 80 -> shot(mc, "death_2_soul.png");
            case 100 -> ahead(mc, "thunder");
            case 102 -> shot(mc, "death_3_thunder.png");
            case 130 -> ahead(mc, "firework");
            case 149 -> shot(mc, "death_4_firework.png");
            case 190 -> ahead(mc, "dragon");
            case 230 -> shot(mc, "death_5_dragon_2s.png");
            case 270 -> shot(mc, "death_6_dragon_4s.png");
            case 288 -> shot(mc, "death_7_dragon_end.png");
            case 297 -> shot(mc, "death_8_dragon_orbs.png");
            case 300 -> ahead(mc, "chips");
            case 318 -> shot(mc, "death_11_chips_flying.png");
            case 345 -> shot(mc, "death_12_chips_landed.png");
            case 360 -> {
                SlimeNet.account.owned.put("death", Set.of("slime", "soul", "thunder", "firework", "dragon"));
                Cosmetics.death = "dragon";
                Cosmetics.invalidate();
                mc.gui.setScreen(new net.slimeclient.gui.ClickGuiScreen());
            }
            case 362 -> { if (mc.gui.screen() instanceof net.slimeclient.gui.ClickGuiScreen g) { g.selectSide(4); g.selectTab(Cosmetics.Type.DEATH); } }
            case 376 -> shot(mc, "death_10_wardrobe.png");
            case 378 -> mc.gui.setScreen(null);
            case 380 -> {
                // a real death with the dragon equipped: it must start by itself and show behind the death screen
                SlimeNet.account.owned.put("death", Set.of("slime", "soul", "thunder", "firework", "dragon"));
                Cosmetics.death = "dragon";
                Cosmetics.invalidate();
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                mc.player.connection.sendCommand("kill @s");
            }
            case 425 -> shot(mc, "death_9_real_death.png");
            case 440 -> mc.stop();
            default -> {}
        }
    }
}