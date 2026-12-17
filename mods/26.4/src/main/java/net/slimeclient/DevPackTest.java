package net.slimeclient;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.slimeclient.cosmetic.Cosmetics;
import net.slimeclient.net.SlimeNet;

/**
 * Dev-only (-Dslimeclient.packtest=true, run with -Puitest -Ppacktest): in the UI test world, wears the Fallen Angel
 * and Phoenix packs and every aura and screenshots them from behind, the side, the front, walking and in first person.
 */
final class DevPackTest {
    static final boolean ON = Boolean.getBoolean("slimeclient.packtest");

    private DevPackTest() {}

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name, mc.gameRenderer.mainRenderTarget(), 1, msg -> SlimeClient.LOG.info("Pack test: {}", msg.getString()));
    }

    private static void wear(String set, String wings, String halo, String shield, String cape, String aura) {
        Cosmetics.wings = wings;
        Cosmetics.bandana = halo;
        Cosmetics.shield = shield;
        Cosmetics.cape = cape;
        Cosmetics.aura = aura;
        Cosmetics.companion = "none";
        Cosmetics.invalidate();
        SlimeClient.LOG.info("Pack test: wearing {}", set);
    }

    /** One pass per pack: back, side, front, walking, first person. {@code at} is the first tick of the pass. */
    private static void pass(Minecraft mc, int w, int at, String tag) {
        int k = w - at;
        switch (k) {
            case 0 -> {
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                mc.player.setYRot(180);
                mc.player.setXRot(10);
            }
            case 30 -> shot(mc, "pack_" + tag + "_1_back.png");
            case 32 -> mc.player.setYRot(180 + 90);
            case 60 -> shot(mc, "pack_" + tag + "_2_side.png");
            case 62 -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            case 90 -> shot(mc, "pack_" + tag + "_3_front.png");
            case 92 -> {
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                mc.player.setYRot(180 + 35);
                mc.options.keyUp.setDown(true);
            }
            case 118 -> shot(mc, "pack_" + tag + "_4_walking.png");
            case 120 -> {
                mc.options.keyUp.setDown(false);
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                mc.options.keyUse.setDown(true);
            }
            case 145 -> shot(mc, "pack_" + tag + "_5_first_person.png");
            case 147 -> mc.options.keyUse.setDown(false);
            default -> {}
        }
    }

    /** A pack death effect a few blocks in front, facing the player. */
    static void ahead(Minecraft mc, String kind) {
        double yaw = Math.toRadians(mc.player.getYRot());
        net.slimeclient.cosmetic.PackDeath.start(kind, mc.player.getX() - Math.sin(yaw) * 5, mc.player.getY(), mc.player.getZ() + Math.cos(yaw) * 5,
                mc.player.getYRot() + 180, mc.player.getSkin().body().texturePath());
    }

    /** -Pchosentest: only The Chosen One bundle – the usual pass, then sprinting on the ground to shed feathers. */
    static final boolean CHOSEN = Boolean.getBoolean("slimeclient.chosentest");

    private static void chosen(Minecraft mc, int w) {
        if (w > 30 && w < 200) mc.player.setYBodyRot(mc.player.getYRot());
        if (w > 40 && w < 200) {
            mc.player.getAbilities().flying = true;
            mc.player.setDeltaMovement(mc.player.getDeltaMovement().multiply(1, 0, 1));
        }
        switch (w) {
            case 20 -> {
                SlimeNet.Account acc = new SlimeNet.Account();
                acc.name = "Dev";
                acc.rank = "plus";
                acc.owner = true;
                SlimeNet.account = acc;
                mc.player.connection.sendCommand("time set 13000");
                mc.player.connection.sendCommand("item replace entity @s weapon.offhand with minecraft:shield");
                mc.player.connection.sendCommand("item replace entity @s weapon.mainhand with minecraft:air");
                mc.player.getAbilities().flying = true;
                mc.player.onUpdateAbilities();
                mc.player.connection.sendCommand("tp @s 0 140 0");
            }
            case 40 -> {
                wear("chosen", "chosen", "none", "trinity", "chosen", "chosen");
                Cosmetics.companion = "chosen";
                Cosmetics.invalidate();
            }
            case 200 -> {
                mc.player.connection.sendCommand("tp @s ~ 180 ~");
                mc.player.connection.sendCommand("fill ~-30 179 ~-30 ~30 179 ~30 minecraft:grass_block");
                mc.player.getAbilities().flying = false;
                mc.player.onUpdateAbilities();
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                mc.player.setYRot(180 + 35);
                mc.player.setXRot(15);
            }
            case 215 -> {
                mc.options.keyUp.setDown(true);
                mc.options.keySprint.setDown(true);
            }
            // a sharp turn while sprinting: the trail of feathers is left beside the new path
            case 236 -> mc.player.setYRot(mc.player.getYRot() - 80);
            case 245 -> shot(mc, "pack_chosen_6_sprint.png");
            case 255 -> {
                mc.options.keyUp.setDown(false);
                mc.options.keySprint.setDown(false);
                // look back at the trail: the camera in front of the player, the feathers behind
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                mc.player.setXRot(20);
            }
            case 262 -> shot(mc, "pack_chosen_7_trail.png");
            case 270 -> mc.stop();
            default -> {}
        }
        if (w >= 50 && w < 200) pass(mc, w, 50, "chosen");
    }

    /** -Pcapetest: the pack capes next to an ordinary one, from behind and from the side, standing and walking. */
    static final boolean CAPES = Boolean.getBoolean("slimeclient.capetest");

    private static void capes(Minecraft mc, int w) {
        // -Dslimeclient.wingtest: the same passes with wings instead (back, side, flying past)
        boolean wingsTest = Boolean.getBoolean("slimeclient.wingtest"), auraTest = Boolean.getBoolean("slimeclient.auratest");
        String[] ids = auraTest ? new String[]{"fallen", "phoenix", "matrix", "void", "gambler", "chosen"} : wingsTest ? new String[]{"crimson", "frost", "devil", "black"} : new String[]{"slime", "fallenangel", "phoenixfire", "chosen"};
        if (w == 20) {
            SlimeNet.Account acc = new SlimeNet.Account();
            acc.name = "Dev";
            acc.rank = "plus";
            acc.owner = true;
            SlimeNet.account = acc;
            mc.player.connection.sendCommand(Boolean.getBoolean("slimeclient.auratest") ? "time set 14000" : "time set noon");
            mc.player.connection.sendCommand("tp @s ~ 180 ~");
            mc.player.connection.sendCommand("fill ~-30 179 ~-30 ~30 179 ~30 minecraft:grass_block");
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        int i = (w - 30) / 60, k = (w - 30) % 60;
        if (w % 4 == 0) mc.gui.hud.getChat().clearMessages(false);
        if (w == 22) { net.slimeclient.module.ModuleManager.AFTERIMAGES.setEnabled(false); net.slimeclient.module.ModuleManager.MOTION_BLUR.setEnabled(false); }
        if (auraTest && k == 2) mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        if (w >= 30 && i < ids.length) {
            if (k == 0) {
                if (auraTest) wear(ids[i], "none", "none", "none", "none", ids[i]);
                else if (wingsTest) wear(ids[i], ids[i], "none", "none", "none", "none");
                else wear(ids[i], "none", "none", "none", ids[i], "none");
                mc.player.setYRot(180);
                mc.player.setXRot(15);
            }
            if (k == 14) shot(mc, "cape_" + ids[i] + "_1_back.png");
            if (k == 16) mc.player.setYRot(180 + 70);
            if (k == 26) shot(mc, "cape_" + ids[i] + "_2_side.png");
            if (k == 28) mc.options.keyUp.setDown(true);
            if (k == 38) { shot(mc, "cape_" + ids[i] + "_3_walk.png"); mc.options.keyUp.setDown(false); }
            // the cape on an elytra
            if (k == 40) {
                mc.player.connection.sendCommand("item replace entity @s armor.chest with minecraft:elytra");
                Cosmetics.capeOnElytra = true;
                Cosmetics.invalidate();
                mc.player.setYRot(180 + 35);
            }
            if (k == 54) {
                shot(mc, "cape_" + ids[i] + "_4_elytra.png");
                mc.player.connection.sendCommand("item replace entity @s armor.chest with minecraft:air");
            }
        }
        if (w == 30 + ids.length * 60 + 4) mc.stop();
    }

    static void tick(Minecraft mc, int w) {
        if (mc.player == null) return;
        if (CAPES) {
            capes(mc, w);
            return;
        }
        if (CHOSEN) {
            chosen(mc, w);
            return;
        }
        if (w > 30 && w < 620) mc.player.setYBodyRot(mc.player.getYRot());
        if (w > 40 && w < 620) {
            mc.player.getAbilities().flying = true;
            mc.player.setDeltaMovement(mc.player.getDeltaMovement().multiply(1, 0, 1));
        }
        switch (w) {
            case 20 -> {
                SlimeNet.Account acc = new SlimeNet.Account();
                acc.name = "Dev";
                acc.rank = "plus";
                acc.owner = true;
                SlimeNet.account = acc;
                mc.player.connection.sendCommand("time set noon");
                mc.player.connection.sendCommand("item replace entity @s weapon.offhand with minecraft:shield");
                mc.player.connection.sendCommand("item replace entity @s weapon.mainhand with minecraft:air");
                mc.player.getAbilities().flying = true;
                mc.player.onUpdateAbilities();
                mc.player.connection.sendCommand("tp @s 0 140 0");
            }
            case 40 -> wear("fallen", "fallenangel", "brokenhalo", "featherward", "fallenangel", "fallen");
            case 245 -> wear("phoenix", "phoenixplume", "flamering", "phoenixguard", "phoenixfire", "phoenix");
            case 450 -> wear("matrix aura", "none", "none", "none", "slime", "matrix");
            case 500 -> wear("void aura", "none", "none", "none", "slime", "void");
            case 550 -> wear("gambler aura", "none", "none", "none", "slime", "gambler");
            case 620 -> {
                Cosmetics.aura = "none";
                Cosmetics.invalidate();
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                mc.player.connection.sendCommand("tp @s ~ 180 ~");
                mc.player.connection.sendCommand("fill ~-9 179 ~-9 ~9 179 ~9 minecraft:grass_block");
                mc.player.connection.sendCommand("gamerule doImmediateRespawn false");
            }
            case 630 -> {
                mc.player.getAbilities().flying = false;
                mc.player.onUpdateAbilities();
                mc.player.setXRot(-12);
                mc.gui.hud.getChat().clearMessages(false);
            }
            case 640 -> ahead(mc, "ascension");
            case 660 -> shot(mc, "pack_death_ascension_1s.png");
            case 690 -> shot(mc, "pack_death_ascension_2_5s.png");
            case 704 -> shot(mc, "pack_death_ascension_3_2s.png");
            case 740 -> ahead(mc, "rebirth");
            case 752 -> shot(mc, "pack_death_rebirth_0_6s.png");
            case 770 -> shot(mc, "pack_death_rebirth_1_5s.png");
            case 800 -> { mc.player.setXRot(-5); ahead(mc, "void"); }
            case 840 -> shot(mc, "pack_death_void_2s.png");
            case 860 -> shot(mc, "pack_death_void_3s.png");
            case 920 -> { mc.player.setXRot(20); ahead(mc, "emerald"); }
            case 930 -> shot(mc, "pack_death_emerald_0_5s.png");
            case 950 -> shot(mc, "pack_death_emerald_1_5s.png");
            case 980 -> shot(mc, "pack_death_emerald_3s.png");
            case 1010 -> shot(mc, "pack_death_emerald_4_5s.png");
            case 1050 -> {
                // a real death with the angel ascension equipped
                Cosmetics.death = "ascension";
                Cosmetics.invalidate();
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                mc.player.connection.sendCommand("kill @s");
            }
            case 1080 -> shot(mc, "pack_death_real_1_5s.png");
            case 1106 -> shot(mc, "pack_death_real_2_8s.png");
            case 1140 -> mc.stop();
            default -> {}
        }
        if (w >= 50 && w < 245) pass(mc, w, 50, "fallen");
        if (w >= 255 && w < 450) pass(mc, w, 255, "phoenix");
        if (w == 452) { mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT); mc.player.setYRot(180); }
        if (w == 490) shot(mc, "pack_aura_matrix.png");
        if (w == 540) shot(mc, "pack_aura_void.png");
        if (w == 590) shot(mc, "pack_aura_gambler.png");
    }
}
