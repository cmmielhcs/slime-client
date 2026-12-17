package net.slimeclient;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.slimeclient.cosmetic.Cosmetics;

/**
 * Dev-only (-Psstest, with ShieldStatus + WalksyLib in run/mods): cosmetic shields take Shield Status' colour â€“
 * green while ready, red while the shield is disabled (item cooldown), for a plate, round, shaped and Knight shield.
 */
final class DevShieldStatusTest {
    static final boolean ON = Boolean.getBoolean("slimeclient.sstest");
    private static final String[] SHIELDS = {"molten", "eventhorizon", "thunderstrike", "knightshield"};

    private DevShieldStatusTest() {}

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name, mc.getMainRenderTarget(), 1, msg -> SlimeClient.LOG.info("Shield status test: {}", msg.getString()));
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
        // two players: each shield shows its own holder's state (not the local player's for everyone)
        int tp = fp + 30;
        if (w == tp) {
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            mc.player.setYRot(0); mc.player.setYHeadRot(0); mc.player.yBodyRot = 0;
            other = new net.minecraft.client.player.RemotePlayer(mc.level, new com.mojang.authlib.GameProfile(OTHER, "Other"));
            other.setPos(mc.player.getX() - 1.3, mc.player.getY(), mc.player.getZ());
            other.setYRot(0); other.setYHeadRot(0); other.yBodyRot = 0; other.yBodyRotO = 0;
            other.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD));
            mc.level.addEntity(other);
            try {
                var f = net.slimeclient.net.SlimeNet.class.getDeclaredField("REMOTE"); f.setAccessible(true);
                @SuppressWarnings("unchecked") var m = (java.util.Map<java.util.UUID, net.slimeclient.net.SlimeNet.Remote>) f.get(null);
                m.put(OTHER, new net.slimeclient.net.SlimeNet.Remote("default", null, "molten", null, null, null, null, null, false, false, null, System.currentTimeMillis()));
            } catch (Throwable t) { SlimeClient.LOG.warn("Shield status test: remote", t); }
            Cosmetics.shield = "thunderstrike";
            Cosmetics.invalidate();
        }
        if (w == tp + 130) { log(mc, "both ready"); shot(mc, "sstest_10_both_ready.png"); }
        if (w == tp + 135) mc.player.getCooldowns().addCooldown(new ItemStack(Items.SHIELD), 80);
        if (w == tp + 150) { log(mc, "mine broken"); shot(mc, "sstest_11_mine_broken.png"); }
        if (w == tp + 240) {
            try {
                Object lib = Class.forName("main.walksy.lib.core.WalksyLib").getMethod("getInstance").invoke(null);
                Object data = lib.getClass().getMethod("getShieldStateData").invoke(lib);
                data.getClass().getMethod("disable", net.minecraft.world.entity.player.Player.class).invoke(data, other);
            } catch (Throwable t) { SlimeClient.LOG.warn("Shield status test: disable other", t); }
        }
        if (w == tp + 250) { log(mc, "other broken"); shot(mc, "sstest_12_other_broken.png"); }
        if (w == tp + 260) mc.stop();
    }

    private static final java.util.UUID OTHER = java.util.UUID.fromString("00000000-0000-4000-8000-00000000beef");
    private static net.minecraft.client.player.RemotePlayer other;

    private static void log(Minecraft mc, String what) {
        Cosmetics.renderingHolder = mc.player;
        String me = Integer.toHexString(net.slimeclient.compat.ShieldStatusCompat.tint());
        Cosmetics.renderingHolder = other;
        String them = Integer.toHexString(net.slimeclient.compat.ShieldStatusCompat.tint());
        Cosmetics.renderingHolder = null;
        SlimeClient.LOG.info("Shield status test: {}: me {} / other {}", what, me, them);
    }
}
