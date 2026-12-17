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

    /** -Pchosentest: only The Chosen One bundle â€“ the usual pass, then sprinting on the ground to shed feathers. */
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

    /** -Pset2test: the second preview page â€“ Ice Dragon, Knight, the raven (with a kill) and the two new deaths. */
    static final boolean SET2 = Boolean.getBoolean("slimeclient.set2test");

    private static void set2(Minecraft mc, int w) {
        if (w > 30 && w < 360) mc.player.setYBodyRot(mc.player.getYRot());
        if (w % 4 == 0) mc.gui.hud.getChat().clearMessages(false);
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
                mc.player.getAbilities().flying = false;
                mc.player.onUpdateAbilities();
                // out in the open sun on a grass platform (at y 140 a floating structure throws a deep shadow)
                mc.player.connection.sendCommand("tp @s 0 180 0");
                mc.player.connection.sendCommand("fill -30 179 -30 30 179 30 minecraft:grass_block");
                net.slimeclient.module.ModuleManager.AFTERIMAGES.setEnabled(false);
                net.slimeclient.module.ModuleManager.MOTION_BLUR.setEnabled(false);
            }
            case 40 -> {
                wear("ice", "icedragon", "icehorns", "dragonscale", "frostcape", "ice");
                Cosmetics.companion = "raven";
                Cosmetics.invalidate();
            }
            case 200 -> {
                wear("knight", "knightsword", "knighthelm", "none", "knightcape", "knight");
                Cosmetics.companion = "warhorse";
                Cosmetics.invalidate();
            }
            case 360 -> {
                wear("fallen", "fallenangel", "brokenhalo", "featherward", "fallenangel", "none");
                Cosmetics.companion = "raven";
                Cosmetics.invalidate();
                mc.player.connection.sendCommand("tp @s 0 180 0");
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                mc.player.setYRot(180 + 30);
                mc.player.setXRot(18);
            }
            case 400 -> shot(mc, "set2_raven_1.png");
            case 440 -> shot(mc, "set2_raven_2.png");
            case 480 -> shot(mc, "set2_raven_3.png");
            case 490 -> {
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                mc.player.setXRot(25);
                Cosmetics.wings = "none";
                Cosmetics.invalidate();
            }
            case 500 -> net.slimeclient.cosmetic.CompanionModel.jackpot(mc.player.getUUID());
            case 520 -> shot(mc, "set2_raven_kill_1s.png");
            case 545 -> shot(mc, "set2_raven_kill_2_2s.png");
            case 558 -> shot(mc, "set2_raven_kill_2_9s.png");
            case 580 -> shot(mc, "set2_raven_kill_4s.png");
            case 600 -> shot(mc, "set2_raven_kill_5s.png");
            case 610 -> {
                wear("none", "none", "none", "none", "none", "none");
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                mc.player.setXRot(-8);
            }
            case 620 -> ahead(mc, "frostgrave");
            case 640 -> shot(mc, "set2_death_frost_1s.png");
            case 660 -> shot(mc, "set2_death_frost_2s.png");
            case 674 -> shot(mc, "set2_death_frost_2_7s.png");
            case 700 -> shot(mc, "set2_death_frost_4s.png");
            case 730 -> {
                double yaw = Math.toRadians(mc.player.getYRot());
                net.slimeclient.cosmetic.PackDeath.Effect e = net.slimeclient.cosmetic.PackDeath.start("lastoath", mc.player.getX() - Math.sin(yaw) * 5,
                        mc.player.getY(), mc.player.getZ() + Math.cos(yaw) * 5, mc.player.getYRot() + 180 + 50, mc.player.getSkin().body().texturePath());
                e.sword = true;
                e.helm = true;
            }
            case 740 -> shot(mc, "set2_death_knight_0_5s.png");
            case 760 -> shot(mc, "set2_death_knight_1_5s.png");
            case 780 -> shot(mc, "set2_death_knight_2_5s.png");
            case 798 -> shot(mc, "set2_death_knight_3_4s.png");
            case 815 -> shot(mc, "set2_death_knight_4_2s.png");
            case 830 -> mc.stop();
            default -> {}
        }
        if (w >= 50 && w < 200) pass(mc, w, 50, "ice");
        if (w >= 205 && w < 355) pass(mc, w, 205, "knight");
    }

    /** -Papextest: the four Apex bundles (back, side, front, blocking), their emotes and deaths. */
    static final boolean APEX = Boolean.getBoolean("slimeclient.apextest");

    private static void apex(Minecraft mc, int w) {
        String[][] sets = {
                {"nature", "blossomwings", "blossomband", "cherrywood", "blossomrain", "none", "lastblossom", "blossomswing"},
                {"tech", "thrusterwings", "techvisor", "hexguard", "datastream", "minibot", "datatower", "armrepair"},
                {"acid", "none", "none", "acidtank", "toxicwaste", "acidbarrel", "intothebarrel", "aciddrink"},
                {"demon", "demonwings", "demonhorns", "hellshield", "hellfire", "demonspirit", "hellride", "demonform"},
                {"shinigami", "none", "lifenumbers", "appleshield", "fallingapple", "shinigamipet", "none", "shinigaminote", "shadowsmoke"},
                {"kurumi", "kurumiclock", "kurumiheaddress", "none", "kurumidress", "kurumicat", "kurumitime", "kurumiqueen", "kurumishadow"},
                {"kurumi.eis", "kurumiclock_eis", "kurumiheaddress_eis", "none", "kurumidress_eis", "kurumicat_eis", "kurumitime_eis", "kurumiblade", "kurumishadow_eis"},
                {"bakano", "none", "bakanophones", "none", "bakanocardigan", "bakanocan", "bakanoheat", "bakanolove", "bakanosound"},
                {"bakano.matcha", "none", "bakanophones_matcha", "none", "bakanocardigan_matcha", "bakanocan_matcha", "bakanoheat_matcha", "bakanolove", "bakanosound_matcha"},
                // the holiday bundles (LIMITED); "_5b_small" = the small wings
                {"xmas", "xmaswings", "xmashat", "xmasshield", "xmascape", "xmaspet", "xmasdeath", "none", "xmasaura"},
                {"halloween", "hallowings", "hallohat", "halloshield", "hallocape", "hallopet", "hallodeath", "none", "halloaura"},
                {"easter", "easterwings", "easterears", "eastershield", "eastercape", "easterpet", "easterdeath", "none", "easteraura"},
                {"oktoberfest", "none", "oktohat", "oktoshield", "oktocape", "oktopet", "oktodeath", "oktoprost", "oktoaura"},
                {"newyear", "nywings", "nyhat", "nyshield", "nycape", "nypet", "nydeath", "nyfirework", "nyaura"},
                // the second anime page (-Papexset=a2); the 10th entry is the armour
                {"a2.abyss", "abysswings", "abysscrown", "abyssshield", "abysscape", "none", "abyssdeath", "abyssstrike", "abyssaura", "abyssarmor"},
                {"a2.tide", "tidewings", "tidediadem", "tideshield", "tidecape", "none", "tidedeath", "tiderise", "tideaura", "tidearmor"},
                {"a2.gale", "galewings", "galecrown", "galeshield", "galecape", "none", "galedeath", "galewhirl", "galeaura", "galearmor"},
                {"a2.blade", "twilightblades", "twilighthood", "none", "twilightcoat", "twilightfairy", "twilightdeath", "twilightstorm", "twilightaura", "twilightarmor"},
                {"a2.lightning", "rapierhip", "rapierdiadem", "none", "rapiercape", "none", "rapierdeath", "rapierflash", "rapieraura", "rapierarmor"},
                {"a2.sniper", "falconrifle", "falconscarf", "none", "falconjacket", "none", "falcondeath", "falconshot", "falconaura", "falconarmor"},
                {"a2.sky", "falconrifle_himmel", "falconscarf_himmel", "none", "falconjacket_himmel", "none", "falcondeath_himmel", "falconarrow", "falconaura_himmel", "falconarmor_himmel"},
                {"a2.knight", "goldknightsword", "goldknighttiara", "none", "goldknightcape", "none", "goldknightdeath", "goldknightstorm", "goldknightaura", "goldknightarmor"},
                {"a2.frost", "icerosesword", "icerosecollar", "none", "icerosecoat", "none", "icerosedeath", "icerosebloom", "iceroseaura", "icerosearmor"},
                // 2.39 drop (-Papexset=d39): the death entry is the DeathFx kind
                {"d39.1", "hypernova", "none", "hypernova", "hypernova", "jellyfish", "nova", "none", "atomicorbit", "hypernovaarmor"},
                {"d39.2", "koipond", "none", "koipond", "koipond", "miniufo", "meteor", "none", "auroracurtain", "koisamurai"},
                {"d39.3", "starchart", "none", "starchart", "starchart", "spiritfox", "pixels", "none", "fireflyswarm", "celestialarmor"},
                {"d39.4", "liquidchrome", "none", "liquidchrome", "liquidchrome", "nightowl", "lanterns", "none", "lightningcage", "chromearmor"},
                {"d39.5", "coralreef", "none", "coralreef", "coralreef", "penguin", "confetti", "none", "heartbeat", "coralarmor"},
                {"d39.6", "goldmarble", "none", "goldmarble", "goldmarble", "toadstool", "leaves", "none", "galaxydisc", "marblearmor"},
                {"d39.7", "autumnleaves", "hypernova", "autumnleaves", "autumnleaves", "rubberduck", "bubbles", "none", "bubblecolumn", "rangerarmor"},
                {"d39.8", "watermelon", "koipond", "watermelon", "watermelon", "cactusbuddy", "poof", "none", "runeorbit", "none"}};
        String only = System.getProperty("slimeclient.apexset");
        if (only != null) {
            java.util.List<String[]> pick = new java.util.ArrayList<>();
            for (String[] s : sets) if (s[0].equals(only) || s[0].startsWith(only + ".")) pick.add(s);
            if (!pick.isEmpty()) sets = pick.toArray(new String[0][]);
        }
        if (w % 4 == 0) mc.gui.hud.getChat().clearMessages(false);
        if (w == 20) {
            SlimeNet.Account acc = new SlimeNet.Account();
            acc.name = "Dev";
            acc.rank = "plus";
            acc.owner = true;
            SlimeNet.account = acc;
            mc.player.connection.sendCommand("time set noon");
            mc.player.connection.sendCommand("item replace entity @s weapon.offhand with minecraft:shield");
            mc.player.connection.sendCommand("item replace entity @s weapon.mainhand with minecraft:air");
            mc.player.connection.sendCommand("tp @s 0 180 0");
            mc.player.connection.sendCommand("fill -30 179 -30 30 179 30 minecraft:grass_block");
            net.slimeclient.module.ModuleManager.AFTERIMAGES.setEnabled(false);
            net.slimeclient.module.ModuleManager.MOTION_BLUR.setEnabled(false);
            if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle();
        }
        int L = 640, i = (w - 40) / L, k = (w - 40) % L;
        if (w < 40 || i >= sets.length) {
            if (w == 40 + sets.length * L + 10) mc.stop();
            return;
        }
        String[] s = sets[i];
        String tag = "apex_" + s[0];
        if (k < 140) mc.player.setYBodyRot(mc.player.getYRot());
        if (s[0].equals("shinigami") && k >= 430) {
            // from F5 back to first person: nothing of your own cosmetics may stay in view
            switch (k) {
                case 430 -> {
                    wear(s[0], s[1], s[2], s[3], s[4], s[8]);
                    Cosmetics.companion = s[5];
                    Cosmetics.invalidate();
                    mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                    mc.player.setXRot(20);
                }
                case 470 -> shot(mc, tag + "_8_f5.png");
                case 472 -> mc.options.setCameraType(CameraType.FIRST_PERSON);
                case 476 -> shot(mc, tag + "_9_fp_0s.png");
                case 500 -> shot(mc, tag + "_9_fp_1s.png");
                case 560 -> shot(mc, tag + "_9_fp_4s.png");
                case 562 -> mc.player.setXRot(60);
                case 580 -> shot(mc, tag + "_9_fp_down.png");
                default -> {}
            }
            return;
        }
        switch (k) {
            case 0 -> {
                wear(s[0], s[1], s[2], s[3], s[4], s.length > 8 ? s[8] : "none");
                Cosmetics.companion = s[5];
                Cosmetics.armor = s.length > 9 ? s[9] : "none";
                Cosmetics.invalidate();
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                mc.player.setYRot(180);
                mc.player.setXRot(12);
            }
            case 30 -> shot(mc, tag + "_1_back.png");
            case 32 -> mc.player.setYRot(180 + 70);
            case 55 -> shot(mc, tag + "_2_side.png");
            case 57 -> { mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT); mc.player.setYRot(180 + 25); }
            case 80 -> shot(mc, tag + "_3_front.png");
            case 82 -> mc.options.keyUse.setDown(true);
            case 100 -> shot(mc, tag + "_4_block.png");
            case 102 -> mc.options.keyUse.setDown(false);
            case 110 -> { mc.options.keyJump.setDown(true); }
            case 112 -> mc.options.keyJump.setDown(false);
            case 120 -> shot(mc, tag + "_5_jump.png");
            case 122 -> {
                if (s[0].equals("shinigami")) {
                    Cosmetics.companion = "shinigamipet_shiro";
                    Cosmetics.invalidate();
                } else if (!s[1].equals("none")) {
                    Cosmetics.wingsSmall = true;
                    mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                    mc.player.setYRot(180 + 30);
                }
            }
            case 138 -> {
                if (s[0].equals("shinigami")) shot(mc, tag + "_5b_shiro.png");
                else if (!s[1].equals("none")) shot(mc, tag + "_5b_small.png");
                Cosmetics.wingsSmall = false;
            }
            case 140 -> {
                wear(s[0], "none", "none", "none", "none", "none");
                Cosmetics.companion = "none";
                Cosmetics.armor = "none";
                Cosmetics.invalidate();
                mc.player.setYRot(180 + 20);
                mc.player.setXRot(8);
                net.slimeclient.module.ModuleManager.EMOTES.setEnabled(true);
                if (net.slimeclient.emote.Emote.byKey(s[7]) != null) net.slimeclient.emote.Emotes.play(net.slimeclient.emote.Emote.byKey(s[7]));
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            }
            case 170, 200, 230, 260, 290, 320, 350, 380, 410 -> shot(mc, tag + "_6_emote_" + (k - 140) / 30 + ".png");
            case 430 -> {
                if (s[6].equals("none")) return;
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                mc.player.setXRot(10);
                double yaw = Math.toRadians(mc.player.getYRot());
                if (s[0].startsWith("d39.")) {
                    net.slimeclient.cosmetic.DeathFx.start(s[6], mc.player.getX() - Math.sin(yaw) * 5, mc.player.getY(), mc.player.getZ() + Math.cos(yaw) * 5);
                    return;
                }
                net.slimeclient.cosmetic.ApexFx.startDeath(s[6], mc.player.getX() - Math.sin(yaw) * 5, mc.player.getY(), mc.player.getZ() + Math.cos(yaw) * 5,
                        mc.player.getYRot() + 180, mc.player.getSkin().body().texturePath());
            }
            case 450, 456, 462, 470, 480, 510, 540, 580, 620 -> shot(mc, tag + "_7_death_" + (k - 430) + ".png");
            default -> {}
        }
    }

    /** -Pfuntest (2.18.2): the Cherry Blossom / Tech versions, the funny emotes and the emote wheel's slots. */
    static final boolean FUN = Boolean.getBoolean("slimeclient.funtest");

    private static void fun(Minecraft mc, int w) {
        String[][] sets = {
                {"eiche", "blossomwings_eiche", "blossomband_eiche", "cherrywood_eiche", "blossomrain_eiche", "none", "blossomswing"},
                {"birke", "blossomwings_birke", "blossomband_birke", "cherrywood_birke", "blossomrain_birke", "none", "blossomswing"},
                {"fichte", "blossomwings_fichte", "blossomband_fichte", "cherrywood_fichte", "blossomrain_fichte", "none", "blossomswing"},
                {"overdrive", "thrusterwings_overdrive", "techvisor_overdrive", "hexguard_overdrive", "datastream_overdrive", "minibot_overdrive", "armrepair"},
                {"gold", "thrusterwings_gold", "techvisor_gold", "hexguard_gold", "datastream_gold", "minibot_gold", "armrepair"},
                {"ultra", "thrusterwings_ultra", "techvisor_ultra", "hexguard_ultra", "datastream_ultra", "minibot_ultra", "armrepair"}};
        String[] funs = {"bighead", "chair", "pancake", "noodle", "headpop", "helicopter"};
        if (w % 4 == 0) mc.gui.hud.getChat().clearMessages(false);
        if (w == 20) {
            SlimeNet.Account acc = new SlimeNet.Account();
            acc.name = "Dev";
            acc.rank = "plus";
            acc.owner = true;
            SlimeNet.account = acc;
            mc.player.connection.sendCommand("time set noon");
            mc.player.connection.sendCommand("item replace entity @s weapon.offhand with minecraft:shield");
            mc.player.connection.sendCommand("item replace entity @s weapon.mainhand with minecraft:air");
            mc.player.connection.sendCommand("tp @s 0 180 0");
            mc.player.connection.sendCommand("fill -30 179 -30 30 179 30 minecraft:grass_block");
            net.slimeclient.module.ModuleManager.AFTERIMAGES.setEnabled(false);
            net.slimeclient.module.ModuleManager.MOTION_BLUR.setEnabled(false);
            net.slimeclient.module.ModuleManager.EMOTES.setEnabled(true);
            if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle();
        }
        if (w < 40) return;
        int L = 200, sEnd = 40 + sets.length * L;
        if (w < sEnd) {
            int i = (w - 40) / L, k = (w - 40) % L;
            String[] s = sets[i];
            String tag = "fun_v_" + s[0];
            if (k < 100) mc.player.setYBodyRot(mc.player.getYRot());
            switch (k) {
                case 0 -> {
                    wear(s[0], s[1], s[2], s[3], s[4], "none");
                    Cosmetics.companion = s[5];
                    Cosmetics.invalidate();
                    mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                    mc.player.setYRot(180);
                    mc.player.setXRot(12);
                }
                case 30 -> shot(mc, tag + "_1_back.png");
                case 32 -> { mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT); mc.player.setYRot(180 + 25); }
                case 55 -> shot(mc, tag + "_2_front.png");
                case 57 -> mc.options.keyUse.setDown(true);
                case 75 -> shot(mc, tag + "_3_block.png");
                case 77 -> mc.options.keyUse.setDown(false);
                case 90 -> {
                    Cosmetics.wings = "none";
                    Cosmetics.cape = "none";
                    Cosmetics.companion = "none";
                    Cosmetics.invalidate();
                    mc.player.setYRot(180 + 20);
                    net.slimeclient.emote.Emotes.play(net.slimeclient.emote.Emote.byKey(s[6]));
                }
                case 150 -> shot(mc, tag + "_4_emote.png");
                case 196 -> net.slimeclient.emote.Emotes.stop();
                default -> {}
            }
            return;
        }
        int FL = 140, fEnd = sEnd + funs.length * FL;
        if (w < fEnd) {
            int i = (w - sEnd) / FL, k = (w - sEnd) % FL;
            String tag = "fun_e_" + funs[i];
            switch (k) {
                case 0 -> {
                    wear("plain", "none", "none", "none", "none", "none");
                    Cosmetics.companion = "none";
                    Cosmetics.invalidate();
                    mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                    mc.player.setYRot(180 + 20);
                    mc.player.setXRot(8);
                    mc.player.setYBodyRot(mc.player.getYRot());
                    net.slimeclient.emote.Emotes.play(net.slimeclient.emote.Emote.byKey(funs[i]));
                }
                case 6, 12, 20, 32, 48, 70, 96, 118 -> shot(mc, tag + "_" + k + ".png");
                case 136 -> net.slimeclient.emote.Emotes.stop();
                default -> {}
            }
            return;
        }
        int k = w - fEnd;
        switch (k) {
            case 10 -> {
                if (mc.gui.hud.isHidden()) mc.gui.hud.toggle();
                for (int s = 0; s < net.slimeclient.emote.EmoteSlots.COUNT; s++) net.slimeclient.emote.EmoteSlots.set(s, null);
                mc.gui.setScreen(new net.slimeclient.gui.EmoteWheelScreen(66));
            }
            case 30 -> shot(mc, "fun_w_1_empty.png");
            case 32 -> {
                net.slimeclient.emote.EmoteSlots.set(0, net.slimeclient.emote.Emote.BIG_HEAD);
                net.slimeclient.emote.EmoteSlots.set(2, net.slimeclient.emote.Emote.CHAIR);
                net.slimeclient.emote.EmoteSlots.set(5, net.slimeclient.emote.Emote.BLOSSOM_SWING);
            }
            case 45 -> shot(mc, "fun_w_2_filled.png");
            case 47 -> { if (mc.gui.screen() instanceof net.slimeclient.gui.EmoteWheelScreen ws) ws.edit(3); }
            case 65 -> shot(mc, "fun_w_3_picker.png");
            case 67 -> { if (mc.gui.screen() instanceof net.slimeclient.gui.EmoteWheelScreen ws) ws.edit(0); }
            case 85 -> shot(mc, "fun_w_4_change.png");
            case 100 -> mc.stop();
            default -> {}
        }
    }

    /** -Pguitest (2.18.3): the cleaned-up Click GUI. */
    static final boolean GUI = Boolean.getBoolean("slimeclient.guitest");

    private static void gui(Minecraft mc, int w) {
        if (w == 20) {
            SlimeNet.Account acc = new SlimeNet.Account();
            acc.name = "Dev";
            acc.rank = "plus";
            acc.owner = true;
            acc.points = 900;
            SlimeNet.account = acc;
            mc.player.connection.sendCommand("time set noon");
            // 2.20: the Solid look with the default colours (SLIME_GUIGLASS=1 for Liquid Glass)
            var th = net.slimeclient.module.ModuleManager.THEME;
            th.style.set("1".equals(System.getenv("SLIME_GUIGLASS")) ? "Liquid Glass" : "Solid");
            th.accent.set(0xFF7CFF6B);
            th.background.set(0xFF0C100E);
            th.text.set(0xFFF2F5F3);
            th.apply();
        }
        net.slimeclient.gui.ClickGuiScreen g = mc.gui.screen() instanceof net.slimeclient.gui.ClickGuiScreen c ? c : null;
        switch (w) {
            case 40 -> { mc.gui.setScreen(new net.slimeclient.gui.ClickGuiScreen()); }
            case 41 -> { if (g != null) { g.selectSide(0); g.selectCategory(0); } }
            case 70 -> shot(mc, "gui_1_modules.png");
            case 72 -> { if (g != null) g.selectCategory(1); }
            case 90 -> shot(mc, "gui_2_hud.png");
            case 92 -> { if (g != null) { g.selectCategory(0); g.selectSide(7); } }
            case 110 -> shot(mc, "gui_3_more.png");
            case 112 -> { if (g != null) g.selectSide(2); }
            case 135 -> shot(mc, "gui_4_wardrobe.png");
            case 137 -> { if (g != null) g.selectSide(1); }
            case 155 -> shot(mc, "gui_5_skies.png");
            case 157 -> { if (g != null) g.selectSide(3); }
            case 175 -> shot(mc, "gui_6_nametag.png");
            case 177 -> { if (g != null) g.selectSide(4); }
            case 195 -> shot(mc, "gui_7_emotes.png");
            case 197 -> { if (g != null) { g.selectSide(0); g.showSettings(net.slimeclient.module.ModuleManager.CROSSHAIR); } }
            case 220 -> shot(mc, "gui_8_settings.png");
            // 2.20: the Slime mark in the pause menu, then the crosshair with an elytra on
            case 222 -> mc.gui.setScreen(new net.minecraft.client.gui.screens.PauseScreen(true));
            case 240 -> shot(mc, "gui_9_pause.png");
            case 242 -> {
                mc.gui.setScreen(null);
                mc.player.connection.sendCommand("item replace entity @s armor.chest with elytra[damage=150]");
                net.slimeclient.module.ModuleManager.CROSSHAIR.shape.set("Circle + Cross");
                if (!net.slimeclient.module.ModuleManager.CROSSHAIR.isEnabled()) net.slimeclient.module.ModuleManager.CROSSHAIR.toggle();
            }
            case 262 -> shot(mc, "gui_10_crosshair.png");
            case 270 -> mc.stop();
            default -> {}
        }
    }

    /** -Pwiretest -Pwirejars=a.jar;b.jar (2.23): SlimeWire from the More page, mods dropped in while the game runs. */
    static final boolean WIRE = Boolean.getBoolean("slimeclient.wiretest");

    private static void wire(Minecraft mc, int w) {
        if (w == 20) gui(mc, 20);
        net.slimeclient.gui.ClickGuiScreen g = mc.gui.screen() instanceof net.slimeclient.gui.ClickGuiScreen c ? c : null;
        switch (w) {
            case 40 -> mc.gui.setScreen(new net.slimeclient.gui.ClickGuiScreen());
            case 42 -> { if (g != null) g.selectSide(7); }
            case 62 -> shot(mc, "wire_1_more.png");
            case 64 -> net.slimeclient.gui.SlimeWireScreen.open(g);
            // the mod list: Modrinth popular, a search + Add, then CurseForge
            // 2.34.1: NO RESTART / NEEDS RESTART before adding – nothing is added, the run folder stays clean
            case 300 -> {
                shot(mc, "wire_2_popular.png");
                if (mc.gui.screen() instanceof net.slimeclient.gui.SlimeWireScreen s) SlimeClient.LOG.info("Wire test: popular checks {}", s.testChecks());
            }
            case 302 -> { if (mc.gui.screen() instanceof net.slimeclient.gui.SlimeWireScreen s) s.testSearch("iris", false); }
            case 500 -> {
                shot(mc, "wire_3_search.png");
                if (mc.gui.screen() instanceof net.slimeclient.gui.SlimeWireScreen s) SlimeClient.LOG.info("Wire test: iris checks {}", s.testChecks());
            }
            case 502 -> { if (mc.gui.screen() instanceof net.slimeclient.gui.SlimeWireScreen s) s.testSearch("", true); }
            case 700 -> {
                shot(mc, "wire_5_cf.png");
                if (mc.gui.screen() instanceof net.slimeclient.gui.SlimeWireScreen s) SlimeClient.LOG.info("Wire test: CurseForge checks {}", s.testChecks());
            }
            case 702 -> mc.stop();
            case 762 -> {
                java.util.List<java.nio.file.Path> jars = new java.util.ArrayList<>();
                for (String p : System.getProperty("slimeclient.wirejars", "").split(";")) if (!p.isBlank()) jars.add(java.nio.file.Path.of(p.trim()));
                mc.gui.screen().onFilesDrop(jars);
            }
            case 820 -> shot(mc, "wire_7_after.png");
            case 822 -> {
                for (var r : net.slimeclient.wire.SlimeWire.HISTORY) SlimeClient.LOG.info("Wire test: {} {} {} – {}", r.state(), r.id(), r.version(), r.note());
                boolean key = false;
                for (var k : mc.options.keyMappings) if (k.getName().equals("key.swtest.hello")) key = true;
                SlimeClient.LOG.info("Wire test: init={} tick={} container={} key={} lang={}", System.getProperty("slimewire.test.init"), System.getProperty("slimewire.test.tick"),
                        net.slimeclient.platform.Platform.isModLoaded("swtest"), key,
                        net.minecraft.locale.Language.getInstance().getOrDefault("key.swtest.hello"));
            }
            case 824 -> mc.gui.setScreen(new net.minecraft.client.gui.screens.options.controls.KeyBindsScreen(null, mc.options));
            case 850 -> shot(mc, "wire_8_controls.png");
            case 860 -> mc.stop();
            default -> {}
        }
    }

    /** -Ptoasttest (2.18.4): every kind of toast in the Slime look. */
    static final boolean TOASTS = Boolean.getBoolean("slimeclient.toasttest");

    private static void toasts(Minecraft mc, int w) {
        switch (w) {
            case 20 -> {
                mc.player.connection.sendCommand("time set noon");
                mc.player.connection.sendCommand("advancement revoke @s everything");
            }
            case 40 -> mc.player.connection.sendCommand("advancement grant @s only minecraft:story/mine_stone");
            case 44 -> mc.player.connection.sendCommand("advancement grant @s only minecraft:end/respawn_dragon");
            case 48 -> mc.player.connection.sendCommand("advancement grant @s only minecraft:adventure/kill_all_mobs");
            case 52 -> mc.player.connection.sendCommand("recipe give @s minecraft:diamond_sword");
            case 100 -> shot(mc, "toast_1_advancements.png");
            case 230 -> {
                mc.gui.toastManager().clear();
                net.slimeclient.util.McCompat.toast(1, "§b★ Battle Pass level 5!", "2 reward(s) to claim · Slime menu → Rewards");
                net.slimeclient.util.McCompat.toast(0, "§a⟳ New Item Shop!", "Today's items are in · Slime menu → Item Shop");
                net.minecraft.client.gui.components.toasts.SystemToast.onLowDiskSpace(mc);
            }
            case 280 -> shot(mc, "toast_2_system.png");
            case 282 -> {
                mc.gui.toastManager().clear();
                mc.player.connection.sendCommand("recipe give @s minecraft:golden_apple");
                mc.player.connection.sendCommand("recipe give @s minecraft:anvil");
            }
            case 320 -> shot(mc, "toast_3_recipes.png");
            case 322 -> {
                mc.gui.toastManager().clear();
                var tip = new net.minecraft.client.gui.components.toasts.TutorialToast(mc.font, net.minecraft.client.gui.components.toasts.TutorialToast.Icons.MOVEMENT_KEYS,
                        net.minecraft.network.chat.Component.translatable("tutorial.move.title", "W", "A", "S", "D"), net.minecraft.network.chat.Component.translatable("tutorial.move.description", "Space"), true);
                tip.updateProgress(0.4f);
                mc.gui.toastManager().addToast(tip);
            }
            case 360 -> shot(mc, "toast_4_tip.png");
            case 370 -> mc.stop();
            default -> {}
        }
    }

    static void tick(Minecraft mc, int w) {
        if (mc.player == null) return;
        if (TOASTS) {
            toasts(mc, w);
            return;
        }
        if (WIRE) {
            wire(mc, w);
            return;
        }
        if (GUI) {
            gui(mc, w);
            return;
        }
        if (FUN) {
            fun(mc, w);
            return;
        }
        if (APEX) {
            apex(mc, w);
            return;
        }
        if (SET2) {
            set2(mc, w);
            return;
        }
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
