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
        Screenshot.grab(mc.gameDirectory, name, mc.getMainRenderTarget(), 1, msg -> SlimeClient.LOG.info("Pack test: {}", msg.getString()));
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
                mc.player.getYRot() + 180, mc.player.getSkin().texture());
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
        if (w % 4 == 0) mc.gui.getChat().clearMessages(false);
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

    /** -Papextest: the four Apex bundles (back, side, front, blocking), their emotes and deaths. */
    static final boolean APEX = Boolean.getBoolean("slimeclient.apextest");

    private static void apex(Minecraft mc, int w) {
        String[][] sets = {
                {"nature", "blossomwings", "blossomband", "cherrywood", "blossomrain", "none", "lastblossom", "blossomswing"},
                {"tech", "thrusterwings", "techvisor", "hexguard", "datastream", "minibot", "datatower", "armrepair"},
                {"acid", "none", "none", "acidtank", "toxicwaste", "acidbarrel", "intothebarrel", "aciddrink"},
                {"demon", "demonwings", "demonhorns", "hellshield", "hellfire", "demonspirit", "hellride", "demonform"}};
        if (w % 4 == 0) mc.gui.getChat().clearMessages(false);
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
            mc.options.hideGui = true;
        }
        int L = 640, i = (w - 40) / L, k = (w - 40) % L;
        if (w < 40 || i >= sets.length) {
            if (w == 40 + sets.length * L + 10) mc.stop();
            return;
        }
        String[] s = sets[i];
        String tag = "apex_" + s[0];
        if (k < 140) mc.player.setYBodyRot(mc.player.getYRot());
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
            case 140 -> {
                wear(s[0], "none", "none", "none", "none", "none");
                Cosmetics.companion = "none";
                Cosmetics.invalidate();
                mc.player.setYRot(180 + 20);
                mc.player.setXRot(8);
                net.slimeclient.module.ModuleManager.EMOTES.setEnabled(true);
                net.slimeclient.emote.Emotes.play(net.slimeclient.emote.Emote.byKey(s[7]));
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            }
            case 170, 200, 230, 260, 290, 320, 350, 380, 410 -> shot(mc, tag + "_6_emote_" + (k - 140) / 30 + ".png");
            case 430 -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                mc.player.setXRot(10);
                double yaw = Math.toRadians(mc.player.getYRot());
                net.slimeclient.cosmetic.ApexFx.startDeath(s[6], mc.player.getX() - Math.sin(yaw) * 5, mc.player.getY(), mc.player.getZ() + Math.cos(yaw) * 5,
                        mc.player.getYRot() + 180, mc.player.getSkin().texture());
            }
            case 450, 480, 510, 540, 580, 620 -> shot(mc, tag + "_7_death_" + (k - 430) + ".png");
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
        if (w % 4 == 0) mc.gui.getChat().clearMessages(false);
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
            mc.options.hideGui = true;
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
                mc.options.hideGui = false;
                for (int s = 0; s < net.slimeclient.emote.EmoteSlots.COUNT; s++) net.slimeclient.emote.EmoteSlots.set(s, null);
                mc.setScreen(new net.slimeclient.gui.EmoteWheelScreen(66));
            }
            case 30 -> shot(mc, "fun_w_1_empty.png");
            case 32 -> {
                net.slimeclient.emote.EmoteSlots.set(0, net.slimeclient.emote.Emote.BIG_HEAD);
                net.slimeclient.emote.EmoteSlots.set(2, net.slimeclient.emote.Emote.CHAIR);
                net.slimeclient.emote.EmoteSlots.set(5, net.slimeclient.emote.Emote.BLOSSOM_SWING);
            }
            case 45 -> shot(mc, "fun_w_2_filled.png");
            case 47 -> { if (mc.screen instanceof net.slimeclient.gui.EmoteWheelScreen ws) ws.edit(3); }
            case 65 -> shot(mc, "fun_w_3_picker.png");
            case 67 -> { if (mc.screen instanceof net.slimeclient.gui.EmoteWheelScreen ws) ws.edit(0); }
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
        }
        net.slimeclient.gui.ClickGuiScreen g = mc.screen instanceof net.slimeclient.gui.ClickGuiScreen c ? c : null;
        switch (w) {
            case 40 -> { mc.setScreen(new net.slimeclient.gui.ClickGuiScreen()); }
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
            case 230 -> mc.stop();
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
                mc.getToastManager().clear();
                net.slimeclient.util.McCompat.toast(1, "§b★ Battle Pass level 5!", "2 reward(s) to claim · Slime menu → Rewards");
                net.slimeclient.util.McCompat.toast(0, "§a⟳ New Item Shop!", "Today's items are in · Slime menu → Item Shop");
                net.minecraft.client.gui.components.toasts.SystemToast.onLowDiskSpace(mc);
            }
            case 280 -> shot(mc, "toast_2_system.png");
            case 282 -> {
                mc.getToastManager().clear();
                mc.player.connection.sendCommand("recipe give @s minecraft:golden_apple");
                mc.player.connection.sendCommand("recipe give @s minecraft:anvil");
            }
            case 320 -> shot(mc, "toast_3_recipes.png");
            case 322 -> {
                mc.getToastManager().clear();
                var tip = new net.minecraft.client.gui.components.toasts.TutorialToast(mc.font, net.minecraft.client.gui.components.toasts.TutorialToast.Icons.MOVEMENT_KEYS,
                        net.minecraft.network.chat.Component.translatable("tutorial.move.title", "W", "A", "S", "D"), net.minecraft.network.chat.Component.translatable("tutorial.move.description", "Space"), true);
                tip.updateProgress(0.4f);
                mc.getToastManager().addToast(tip);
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
                mc.gui.getChat().clearMessages(false);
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
