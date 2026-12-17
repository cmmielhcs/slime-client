package net.slimeclient;

import com.mojang.authlib.GameProfile;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.player.RemotePlayer;
import net.slimeclient.emote.Emote;
import net.slimeclient.emote.Emotes;
import net.slimeclient.module.ModuleManager;

import java.util.UUID;

/**
 * Dev-only (-Pdueltest): the Kurumi duel. Two other players start Blade Duel and Pistol Duel 4 blocks apart while you
 * watch; then you fight one of them yourself (Blade Duel against their Pistol Duel). Screenshots, then quits.
 */
final class DevDuelTest {
    static final boolean ON = Boolean.getBoolean("slimeclient.dueltest");
    private static final UUID A = UUID.fromString("00000000-0000-4000-8000-00000000d0e1"), B = UUID.fromString("00000000-0000-4000-8000-00000000d0e2");
    private static final float[] SHOTS = {0.5f, 1.6f, 2.3f, 3.4f, 4.3f, 5.3f, 6.5f, 7.15f, 8.5f};
    private static RemotePlayer a, b;

    private DevDuelTest() {}

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name, mc.gameRenderer.mainRenderTarget(), 1, msg -> SlimeClient.LOG.info("Duel test: {}", msg.getString()));
    }

    private static RemotePlayer spawn(Minecraft mc, UUID id, String name, double x, double z, float yaw) {
        RemotePlayer p = new RemotePlayer(mc.level, new GameProfile(id, name));
        p.setId(-424200 - (int) (id.getLeastSignificantBits() & 0xFF));
        p.snapTo(x, 180, z, yaw, 0);
        p.setYBodyRot(yaw);
        p.setYHeadRot(yaw);
        mc.level.addEntity(p);
        return p;
    }

    static void tick(Minecraft mc, int w) {
        try {
            run(mc, w);
        } catch (Exception e) {
            SlimeClient.LOG.error("Duel test failed", e);
            mc.stop();
        }
    }

    private static void hold(RemotePlayer p, double x, double z, float yaw) {
        if (p == null) return;
        p.snapTo(x, 180, z, yaw, 0);
        p.setYBodyRot(yaw);
        p.setYHeadRot(yaw);
    }

    private static void run(Minecraft mc, int w) {
        if (mc.player != null && w % 4 == 0) mc.gui.hud.getChat().clearMessages(false);
        // the others stand still: blade on the left looking east, pistol on the right looking west
        hold(a, -2, 6, -90);
        hold(b, 2, 6, 90);
        if (w > 300) hold(a, -100, 6, -90);
        if (w == 20) {
            var acc = new net.slimeclient.net.SlimeNet.Account();
            acc.name = "Dev";
            acc.rank = "plus";
            acc.owner = true;
            net.slimeclient.net.SlimeNet.account = acc;
            mc.player.connection.sendCommand("time set noon");
            mc.player.getAbilities().flying = false;
            mc.player.onUpdateAbilities();
            mc.player.connection.sendCommand("tp @s 0 180 2.6 0 18");
            mc.player.connection.sendCommand("fill -30 179 -30 30 179 30 minecraft:stone");
            mc.player.connection.sendCommand("fill -30 180 -30 30 190 30 minecraft:air");
            ModuleManager.AFTERIMAGES.setEnabled(false);
            ModuleManager.MOTION_BLUR.setEnabled(false);
            ModuleManager.EMOTES.setEnabled(true);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle();
        }
        if (w == 40) {
            a = spawn(mc, A, "Blade", -2, 6, -90);
            b = spawn(mc, B, "Pistol", 2, 6, 90);
            // the pistol fighter wears a gold helmet, so the two can be told apart
            b.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GOLDEN_HELMET));
        }
        if (w == 50) {
            mc.player.setYRot(0);
            mc.player.setXRot(10);
        }
        // pass 1: the two others duel
        if (w == 60) {
            Emotes.remote(A, Emote.KURUMI_BLADE, 0);
            Emotes.remote(B, Emote.KURUMI_PISTOL, 0);
        }
        for (int i = 0; i < SHOTS.length; i++) if (w == 61 + Math.round(SHOTS[i] * 20)) shot(mc, "duel_1_" + i + "_" + SHOTS[i] + "s.png");
        if (w == 270) {
            Emotes.remoteStop(A);
            Emotes.remoteStop(B);
        }
        // pass 2: you (blade) against the pistol player
        if (w == 300) {
            mc.player.connection.sendCommand("tp @s -2 180 6 -90 15");
        }
        if (w == 320) {
            mc.player.setYRot(-90);
            mc.player.setYBodyRot(-90);
            mc.player.setXRot(15);
            Emotes.remote(B, Emote.KURUMI_PISTOL, 0);
            Emotes.play(Emote.KURUMI_BLADE);
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            SlimeClient.LOG.info("Duel test: you play {}", Emotes.current());
        }
        for (int i = 0; i < SHOTS.length; i++) if (w == 321 + Math.round(SHOTS[i] * 20)) shot(mc, "duel_2_" + i + "_" + SHOTS[i] + "s.png");
        if (w == 321 + 20 * 5) SlimeClient.LOG.info("Duel test: at 5 s you still play {}", Emotes.current());
        if (w == 321 + 20 * 10) {
            SlimeClient.LOG.info("Duel test: at 10 s you play {}", Emotes.current());
            Emotes.remoteStop(B);
        }
        if (w == 560) mc.stop();
    }
}
