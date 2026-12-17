package net.slimeclient;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.slimeclient.cosmetic.Cosmetics;

/**
 * Dev-only (-Psstest, with ShieldStatus + WalksyLib in run/mods): cosmetic shields take Shield Status' colour –
 * green while ready, red while the shield is disabled (item cooldown), for a plate, round, shaped and Knight shield.
 */
final class DevShieldStatusTest {
    static final boolean ON = Boolean.getBoolean("slimeclient.sstest");
    private static final String[] SHIELDS = {"molten", "eventhorizon", "thunderstrike", "knightshield"};

    private DevShieldStatusTest() {}

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name, mc.gameRenderer.mainRenderTarget(), 1, msg -> SlimeClient.LOG.info("Shield status test: {}", msg.getString()));
    }

    static void tick(Minecraft mc, int w) {
        if (w == 10) {
            mc.player.connection.sendCommand("time set 1000");
            mc.player.connection.sendCommand("item replace entity @s weapon.offhand with minecraft:shield");
            mc.player.connection.sendCommand("item replace entity @s weapon.mainhand with minecraft:air");
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            mc.player.setXRot(10);
            SlimeClient.LOG.info("Shield status test: Shield Status loaded = {}", net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("shieldstatus"));
        }
        for (int i = 0; i < SHIELDS.length; i++) {
            int at = 30 + i * 80;
            int k = w - at;
            if (k == 0) {
                Cosmetics.shield = SHIELDS[i];
                Cosmetics.invalidate();
            }
            if (k == 25) {
                SlimeClient.LOG.info("Shield status test: {} ready tint {}", SHIELDS[i], Integer.toHexString(net.slimeclient.compat.ShieldStatusCompat.tint()));
                shot(mc, "sstest_" + i + "_" + SHIELDS[i] + "_ready.png");
            }
            if (k == 30) mc.player.getCooldowns().addCooldown(new ItemStack(Items.SHIELD), 40);
            if (k == 55) {
                SlimeClient.LOG.info("Shield status test: {} disabled tint {}", SHIELDS[i], Integer.toHexString(net.slimeclient.compat.ShieldStatusCompat.tint()));
                shot(mc, "sstest_" + i + "_" + SHIELDS[i] + "_disabled.png");
            }
        }
        int fp = 30 + SHIELDS.length * 80;
        if (w == fp) {
            Cosmetics.shield = "molten";
            Cosmetics.invalidate();
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.player.getCooldowns().addCooldown(new ItemStack(Items.SHIELD), 100);
        }
        if (w == fp + 20) shot(mc, "sstest_9_first_person_disabled.png");
        if (w == fp + 30) mc.stop();
    }
}
