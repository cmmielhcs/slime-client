package net.slimeclient;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.player.RemotePlayer;
import net.slimeclient.emote.CustomEmote;
import net.slimeclient.emote.Emotes;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.net.SlimeExtras;
import net.slimeclient.net.SlimeNet;

import java.util.UUID;

/**
 * Dev-only (-Pemotetest): 2.28 Emote Builder emotes and clan tags. Another player (with clan tag [SLM]) holds two still
 * poses – the same as the launcher preview shows for them – then plays an animated one; then you play one (F5 front).
 * Screenshots, then quits.
 */
final class DevEmoteTest {
    static final boolean ON = Boolean.getBoolean("slimeclient.emotetest");
    private static final UUID A = UUID.fromString("00000000-0000-4000-8000-00000000e0e1");
    private static RemotePlayer a;
    private static CustomEmote.Def dab, mix, wave;

    private DevEmoteTest() {}

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name, mc.gameRenderer.mainRenderTarget(), 1, msg -> SlimeClient.LOG.info("Emote test: {}", msg.getString()));
    }

    // the same poses as the launcher's pose library (degrees)
    private static final String DAB = "{\"h\":[30,30,0],\"ra\":[0,0,130],\"la\":[-110,0,60]}";
    private static final String MIX = "{\"h\":[20,30,0],\"b\":[20,0,10],\"ra\":[-90,0,0],\"la\":[0,0,-60],\"rl\":[-45,0,0],\"ll\":[0,0,-20]}";
    private static final String WAVE_A = "{\"ra\":[0,0,125]}", WAVE_B = "{\"ra\":[0,0,165]}";

    private static CustomEmote.Def def(String id, boolean loop, String... frames) {
        StringBuilder b = new StringBuilder("{\"name\":\"" + id + "\",\"loop\":" + loop + ",\"frames\":[");
        for (int i = 0; i < frames.length; i++) b.append(i > 0 ? "," : "").append("{\"d\":400,\"p\":").append(frames[i]).append('}');
        return CustomEmote.parse(id, JsonParser.parseString(b.append("]}").toString()).getAsJsonObject());
    }

    private static void hold(double x, double z, float yaw) {
        if (a == null) return;
        a.snapTo(x, 180, z, yaw, 0);
        a.setYBodyRot(yaw);
        a.setYHeadRot(yaw);
    }

    static void tick(Minecraft mc, int w) {
        try {
            run(mc, w);
        } catch (Exception e) {
            SlimeClient.LOG.error("Emote test failed", e);
            mc.stop();
        }
    }

    private static void run(Minecraft mc, int w) {
        if (mc.player != null && w % 4 == 0) mc.gui.hud.getChat().clearMessages(false);
        hold(0, 6, 180);
        if (w == 20) {
            var acc = new SlimeNet.Account();
            acc.name = "Dev";
            acc.rank = "plus";
            SlimeNet.account = acc;
            mc.player.connection.sendCommand("time set noon");
            mc.player.getAbilities().flying = false;
            mc.player.onUpdateAbilities();
            mc.player.connection.sendCommand("tp @s 0 180 1.2 0 6");
            mc.player.connection.sendCommand("fill -30 179 -30 30 179 30 minecraft:stone");
            mc.player.connection.sendCommand("fill -30 180 -30 30 190 30 minecraft:air");
            // only what the test needs: no HUDs, overlays or world effects in the way
            for (var mod : ModuleManager.MODULES) if (mod.isEnabled()) mod.setEnabled(false);
            ModuleManager.EMOTES.setEnabled(true);
            ModuleManager.NAMETAG_LOGO.setEnabled(true);
            ModuleManager.NAMETAG_LOGO.clanTags.set(true);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            dab = def("aaaaaaaaaa01", true, DAB, DAB);
            mix = def("aaaaaaaaaa02", true, MIX, MIX);
            wave = def("aaaaaaaaaa03", true, WAVE_A, WAVE_B);
        }
        if (w == 40) {
            a = new RemotePlayer(mc.level, new GameProfile(A, "ClanMate"));
            a.setId(-424300);
            mc.level.addEntity(a);
            JsonObject ex = JsonParser.parseString("{\"clan\":{\"tag\":\"SLM\",\"color\":\"#7cff6b\",\"style\":{\"color\":\"rainbow\",\"motion\":\"wave\",\"c1\":\"#7CFF6B\",\"c2\":\"#3FA2FF\",\"bold\":true,\"speed\":1}}}").getAsJsonObject();
            SlimeNet.devRemote(A, "plus", ex);
        }
        if (w == 50) { mc.player.setYRot(0); mc.player.setXRot(6); mc.gui.hud.getChat().clearMessages(false); }
        if (w >= 50 && w < 170 && mc.player != null) mc.player.getInventory().setSelectedSlot(8); // empty hand
        if (w == 60) Emotes.remoteCustom(A, dab, 0);
        if (w == 80) shot(mc, "emotetest_1_dab.png");
        if (w == 90) Emotes.remoteCustom(A, mix, 0);
        if (w == 110) shot(mc, "emotetest_2_mix.png");
        if (w == 120) Emotes.remoteCustom(A, wave, 0);
        if (w == 126) shot(mc, "emotetest_3_wave_a.png");
        if (w == 134) shot(mc, "emotetest_4_wave_b.png");
        if (w == 140) { Emotes.remoteStop(A); ModuleManager.NAMETAG_LOGO.clanTags.set(false); }
        if (w == 160) shot(mc, "emotetest_5_no_clantag.png");
        if (w == 170) {
            ModuleManager.NAMETAG_LOGO.clanTags.set(true);
            ModuleManager.OWN_NAMETAG.setEnabled(true);
            SlimeExtras.myClan = new SlimeExtras.Clan("SLM", 0xFFFF4D8D, new net.slimeclient.cosmetic.NametagStyle("fire", "bounce", 0xFFFF4D8D, 0xFFFF4D8D, true, 1f));
            hold(-100, 6, 180);
            ModuleManager.EMOTES.camera.set("Front");
            Emotes.playCustom(mix);
            SlimeClient.LOG.info("Emote test: playing yourself: {}", Emotes.of(mc.player.getUUID()) != null);
        }
        if (w == 195) shot(mc, "emotetest_6_self_mix.png");
        if (w == 200) Emotes.stop();
        if (w == 230) mc.stop();
    }
}
