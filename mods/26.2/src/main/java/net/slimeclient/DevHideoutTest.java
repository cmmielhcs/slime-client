package net.slimeclient;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.slimeclient.gui.DecoScreen;
import net.slimeclient.gui.HideoutScreen;
import net.slimeclient.hideout.Hideout;
import net.slimeclient.hideout.HideoutDecos;
import net.slimeclient.hideout.HideoutNet;
import net.slimeclient.util.McCompat;

/**
 * Dev-only (-Phideouttest=u:&lt;friend's uuid&gt;, needs tools/hideout-dev-server.js running): your own hideout (enter, build,
 * place and remove decorations), then a friend's as a visitor (every way to change something must fail).
 */
final class DevHideoutTest {
    private static final String FRIEND = System.getProperty("slimeclient.hideouttest", "");
    private static int stage, t, ok, bad, decos;
    private static long frames, framesAt;

    private DevHideoutTest() {}

    static void register() {
        if (!FRIEND.isEmpty()) net.slimeclient.platform.Hooks.END_TICK.add(DevHideoutTest::tick);
    }

    private static void check(String what, boolean good) {
        if (good) ok++;
        else bad++;
        SlimeClient.LOG.info("Hideout test: {} {}", good ? "PASS" : "FAIL", what);
    }

    private static void shot(Minecraft mc, String name) {
        DevShots.grab(mc, name);
    }

    private static void click(KeyMapping k) {
        KeyMapping.click(com.mojang.blaze3d.platform.InputConstants.getKey(k.saveString()));
    }

    private static void look(Minecraft mc, double x, double y, double z, float yaw, float pitch) {
        mc.player.getAbilities().flying = true;
        mc.player.setPos(x, y, z);
        mc.player.setDeltaMovement(0, 0, 0);
        mc.player.setYRot(yaw);
        mc.player.setXRot(pitch);
        mc.player.yRotO = yaw;
        mc.player.xRotO = pitch;
    }

    private static boolean air(Minecraft mc, int x, int y, int z) {
        return mc.level.getBlockState(new BlockPos(x, y, z)).isAir();
    }

    private static void next() {
        stage++;
        t = 0;
    }

    /** -Phideouttest=art:<key>,<key>…: only pictures without the HUD (for the launcher's Hideout page). */
    private static final String[] ART = FRIEND.startsWith("art:") ? FRIEND.substring(4).split(",") : null;
    private static int art;

    private static void art(Minecraft mc) {
        if (stage == 0) {
            if (mc.level != null || McCompat.screen() == null || net.slimeclient.net.SlimeNet.account.name == null || t < 60) return;
            Hideout.enter(ART[art]);
            next();
        } else if (stage == 1) {
            if (Hideout.inside() && Hideout.key.equals(ART[art]) && mc.player != null && t > 80) next();
            if (t > 1200) stop(mc, "did not open: " + ART[art]);
        } else if (stage == 2) {
            double[][] at = {{14, 33, 27, 150, 26}, {23, 27, 23, 135, 10}, {0.5, 22.5, 14, 180, 4}, {-20, 32, 25, -142, 24}};
            int i = t / 50, k = t % 50;
            if (i >= at.length) {
                if (++art >= ART.length) stop(mc, null);
                else { stage = 1; t = 0; Hideout.enter(ART[art]); }
                return;
            }
            look(mc, at[i][0], at[i][1], at[i][2], (float) at[i][3], (float) at[i][4]);
            if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle();
            if (k == 40) DevShots.grab(mc, "art_" + art + "_" + i + ".png");
        }
    }

    private static void tick(Minecraft mc) {
        t++;
        if (ART != null) {
            art(mc);
            return;
        }
        switch (stage) {
            case 0 -> {
                if (mc.level != null || McCompat.screen() == null || net.slimeclient.net.SlimeNet.account.name == null || t < 60) return;
                McCompat.setScreen(new HideoutScreen(null));
                next();
            }
            case 1 -> {
                if (t == 40) shot(mc, "hideout_menu.png");
                if (t == 45 && McCompat.screen() instanceof HideoutScreen s) s.tab(2);
                if (t == 50) shot(mc, "hideout_settings.png");
                if (t == 52 && McCompat.screen() instanceof HideoutScreen s) s.tab(3);
                if (t == 57) shot(mc, "hideout_builders.png");
                if (t == 60) {
                    Hideout.enter(HideoutNet.data.getAsJsonObject("me").get("key").getAsString());
                    next();
                }
            }
            case 2 -> {
                if (Hideout.inside() && mc.player != null && t > 60) next();
                if (t > 1200) stop(mc, "own hideout did not open: " + Hideout.message);
            }
            case 3 -> own(mc);
            case 4 -> {
                if (Hideout.inside() && Hideout.key.equals(FRIEND) && mc.player != null && t > 60) next();
                if (t > 1200) stop(mc, "friend's hideout did not open: " + Hideout.message);
            }
            case 5 -> visit(mc);
            case 6 -> {
                if (Hideout.inside() && Hideout.clan && mc.player != null && t > 60) next();
                if (t > 1200) stop(mc, "clan hideout did not open: " + Hideout.message);
            }
            case 7 -> clan(mc);
            default -> { }
        }
    }

    private static void own(Minecraft mc) {
        switch (t) {
            case 1 -> check("owner may edit", Hideout.edit);
            case 60 -> shot(mc, "own_1_spawn.png");
            case 62 -> look(mc, 14, 32, 22, 145, 28);
            case 80 -> shot(mc, "own_2_above.png");
            // a block, the normal way
            case 82 -> {
                Hideout.chat("/setblock 10 21 14 minecraft:gold_block");
                look(mc, 10.5, 21, 16.5, 180, 20);
            }
            case 100 -> check("block is there", !air(mc, 10, 21, 14));
            case 102 -> click(mc.options.keyAttack);
            case 112 -> check("owner breaks a block", air(mc, 10, 21, 14));
            // a decoration
            case 114 -> {
                decos = HideoutDecos.count();
                look(mc, 10.5, 21, 16.5, 180, 40);
                HideoutDecos.start(HideoutNet.info("arcade"));
            }
            case 122 -> shot(mc, "own_3_ghost.png");
            case 124 -> click(mc.options.keyUse);
            case 140 -> check("decoration placed", HideoutDecos.count() == decos + 1);
            case 142 -> HideoutDecos.attack(); // empties the hand
            case 146 -> look(mc, 10.5, 21, 16.5, 180, 8);
            case 156 -> shot(mc, "own_4_looking.png");
            case 158 -> {
                mc.player.getAbilities().flying = false;
                mc.player.setYRot(180);
                mc.player.zza = 1;
                var box = mc.player.getBoundingBox().move(0, 0, -2.2);
                check("decoration is solid", mc.level.getEntityCollisions(mc.player, box).size() > 0);
            }
            case 160 -> click(mc.options.keyAttack);
            case 176 -> check("decoration removed", HideoutDecos.count() == decos);
            case 180 -> McCompat.setScreen(new DecoScreen());
            case 200 -> {
                shot(mc, "own_5_decos.png");
                if (McCompat.screen() instanceof DecoScreen d) d.shop(true);
            }
            case 206 -> shot(mc, "own_6_shop.png");
            case 210 -> McCompat.setScreen(null);
            // the trophies in the house
            case 212 -> HideoutDecos.testLook(mc, 0);
            case 228 -> shot(mc, "own_7_trophy0.png");
            case 229 -> HideoutDecos.testLook(mc, 1);
            case 238 -> shot(mc, "own_7_trophy1.png");
            case 239 -> HideoutDecos.testLook(mc, 2);
            case 248 -> shot(mc, "own_7_trophy2.png");
            case 250 -> {
                Hideout.enter(FRIEND);
                next();
            }
            default -> { }
        }
    }

    /** The friend's hideout is a gallery: every decoration in rows of eight, looking to the south. */
    private static void visit(Minecraft mc) {
        int first = 60, shots = 21;
        if (t == 1) check("visitor may not edit", !Hideout.edit);
        if (t == 5) {
            decos = HideoutDecos.count();
            check("gallery is complete (" + decos + ")", decos >= 50);
            look(mc, 0.5, 21, 22.5, 180, 25);
        }
        if (t == 15) click(mc.options.keyAttack);
        if (t == 20) shot(mc, "visit_refused.png");
        if (t == 25) check("visitor breaks nothing", !air(mc, 0, 20, 17) && !air(mc, 0, 20, 18) && !air(mc, 0, 20, 19) && !air(mc, 0, 20, 20) && !air(mc, 0, 20, 21));
        if (t == 27) {
            HideoutDecos.start(HideoutNet.info("arcade"));
            check("visitor cannot hold a decoration", !HideoutDecos.placing());
            Hideout.chat("/setblock 0 25 0 minecraft:tnt");
            Hideout.chat("Hello from the visitor");
            check("visitor is no creative player", !mc.player.getAbilities().instabuild);
        }
        if (t == 45) check("visitor's command did nothing", air(mc, 0, 25, 0));
        int k = t - first, n = k / 9;
        if (k >= 0 && n < shots) {
            if (k % 9 == 0) look(mc, new double[]{-12.5, 2.5, 15}[n % 3], 22, -21.5 + n / 3 * 6 + 5.2, 180, 12);
            if (k % 9 == 7) shot(mc, String.format(java.util.Locale.ROOT, "visit_%02d.png", n));
            return;
        }
        k -= shots * 9;
        if (k == 0) {
            look(mc, 0.5, 33, 26, 180, 32);
            frames = McCompatFrames.count();
            framesAt = System.currentTimeMillis();
        }
        if (k == 60) {
            SlimeClient.LOG.info("Hideout test: {} fps with all decorations in view", (McCompatFrames.count() - frames) * 1000 / Math.max(1, System.currentTimeMillis() - framesAt));
            shot(mc, "visit_all.png");
        }
        if (k == 66) {
            check("still " + decos + " decorations", HideoutDecos.count() == decos);
            Hideout.enter(HideoutNet.data.getAsJsonObject("clan").get("key").getAsString());
            next();
        }
    }

    private static void clan(Minecraft mc) {
        if (t == 1) {
            check("clan leader may edit", Hideout.edit);
            check("clan builders are in creative", mc.player.getAbilities().instabuild);
        }
        if (t == 30) shot(mc, "clan_1_spawn.png");
        if (t == 32) look(mc, 20, 34, 26, 145, 30);
        if (t == 50) shot(mc, "clan_2_above.png");
        if (t == 52) look(mc, 0.5, 22, -6, 180, -12);
        if (t == 70) shot(mc, "clan_3_hall.png");
        if (t == 72) look(mc, -10, 22, -6, 90, 5);
        if (t == 85) shot(mc, "clan_4_cups.png");
        if (t == 90) Hideout.leave(null);
        if (t == 125) check("back in the menu", mc.level == null && !Hideout.inside());
        if (t == 126) stop(mc, null);
    }

    private static void stop(Minecraft mc, String why) {
        if (why != null) check(why, false);
        SlimeClient.LOG.info("Hideout test: done, {} ok, {} failed", ok, bad);
        stage = 99;
        mc.stop();
    }

    /** Frames drawn so far. */
    private static final class McCompatFrames {
        private static long n;

        static {
            net.slimeclient.platform.Hooks.HUD.add((ctx, d) -> n++);
        }

        static long count() {
            return n;
        }
    }
}
