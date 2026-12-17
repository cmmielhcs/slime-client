package net.slimeclient;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.slimeclient.cosmetic.Cosmetics;
import net.slimeclient.module.ModuleManager;

/** SLIME_ARMORTEST=1 with -Puitest: every aura and the Ice Dragon snow in front of a full iron armor set, seen from the front. */
final class DevArmorTest {
    static final boolean ON = System.getenv("SLIME_ARMORTEST") != null;
    private static final String[] AURAS = {"ice", "fallen", "phoenix", "matrix", "void", "gambler", "chosen", "knight"};

    private DevArmorTest() {}

    static void tick(Minecraft mc, int w) {
        if (mc.player == null) return;
        if (w > 30) mc.player.setYBodyRot(mc.player.getYRot());
        if (w % 4 == 0) mc.gui.getChat().clearMessages(false);
        if (w == 20) {
            var acc = new net.slimeclient.net.SlimeNet.Account();
            acc.name = "Dev";
            acc.rank = "plus";
            acc.owner = true;
            net.slimeclient.net.SlimeNet.account = acc;
            mc.options.fov().set(45);
            mc.player.connection.sendCommand("time set noon");
            for (String s : new String[]{"head helmet", "chest chestplate", "legs leggings", "feet boots"}) {
                mc.player.connection.sendCommand("item replace entity @s armor." + s.split(" ")[0] + " with minecraft:iron_" + s.split(" ")[1]);
            }
            mc.player.getAbilities().flying = false;
            mc.player.onUpdateAbilities();
            mc.player.connection.sendCommand("tp @s 0 180 0");
            mc.player.connection.sendCommand("fill -30 179 -30 30 179 30 minecraft:stone");
            ModuleManager.AFTERIMAGES.setEnabled(false);
            ModuleManager.MOTION_BLUR.setEnabled(false);
        }
        int k = (w - 40) / 40, r = (w - 40) % 40;
        if (w >= 40 && k < AURAS.length && r == 0) {
            Cosmetics.wings = "icedragon";
            Cosmetics.shield = "none";
            Cosmetics.bandana = "none";
            Cosmetics.cape = "none";
            Cosmetics.companion = "none";
            Cosmetics.aura = AURAS[k];
            Cosmetics.invalidate();
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            mc.player.setYRot(180);
            mc.player.setXRot(5);
        }
        if (w >= 40 && k < AURAS.length && r == 35) {
            Screenshot.grab(mc.gameDirectory, "armor_" + AURAS[k] + ".png", mc.getMainRenderTarget(), 1, msg -> SlimeClient.LOG.info("Armor test: {}", msg.getString()));
        }
        if (w == 40 + 40 * AURAS.length + 10) mc.stop();
    }
}
