package net.slimeclient;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.slimeclient.gui.ClickGuiScreen;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.util.UiSound;

/** SLIME_SKYTEST=1 with -Puitest: skies over real terrain, lyrics in the sky, Liquid Glass and the menu sounds. */
final class DevSkyTest {
    static final boolean ON = System.getenv("SLIME_SKYTEST") != null;

    private DevSkyTest() {}

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name, mc.getMainRenderTarget(), 1, msg -> SlimeClient.LOG.info("Sky test: {}", msg.getString()));
    }

    private static final String[] DRAGON = {"", "_fire", "_emerald", "_void"};

    private static void owner() {
        var acc = new net.slimeclient.net.SlimeNet.Account();
        acc.name = "Dev";
        acc.rank = "plus";
        acc.owner = true;
        net.slimeclient.net.SlimeNet.account = acc;
    }

    private static void wear(String wings, String bandana, String shield, String cape, String aura, String death) {
        owner();
        net.slimeclient.cosmetic.Cosmetics.wings = wings;
        net.slimeclient.cosmetic.Cosmetics.bandana = bandana;
        net.slimeclient.cosmetic.Cosmetics.shield = shield;
        net.slimeclient.cosmetic.Cosmetics.cape = cape;
        net.slimeclient.cosmetic.Cosmetics.aura = aura;
        net.slimeclient.cosmetic.Cosmetics.death = death;
        net.slimeclient.cosmetic.Cosmetics.companion = "none";
        net.slimeclient.cosmetic.Cosmetics.invalidate();
    }

    private static void turn(Minecraft mc, int k, String tag) {
        if (k == 0) {
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
            mc.player.setYRot(180);
            mc.player.setXRot(8);
        }
        if (k == 26) shot(mc, "sky_d" + tag + "_back.png");
        if (k == 28) mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
        if (k == 54) shot(mc, "sky_d" + tag + "_front.png");
    }

    /** SLIME_DRAGONTEST=1 as well: the four dragon versions, the Knight's shield and plates, the new deaths, Chill and the version chips. */
    private static void dragonTest(Minecraft mc, int w) {
        var cmd = mc.player.connection;
        if (w == 20) {
            cmd.sendCommand("time set noon");
            cmd.sendCommand("fill ~-12 ~-1 ~-12 ~12 ~-1 ~12 smooth_stone");
            cmd.sendCommand("fill ~-12 ~ ~-12 ~12 ~10 ~12 air");
            cmd.sendCommand("item replace entity @s weapon.offhand with minecraft:shield");
            cmd.sendCommand("item replace entity @s weapon.mainhand with minecraft:air");
            ModuleManager.SKY.setEnabled(false);
        }
        for (int i = 0; i < 4; i++) {
            int k = w - 40 - i * 60;
            String s = DRAGON[i];
            if (k == 0) wear("icedragon" + s, "icehorns" + s, "dragonscale" + s, "frostcape" + s, "ice" + s, "frostgrave" + s);
            if (k >= 0 && k < 60) turn(mc, k, i + "_dragon");
        }
        if (w == 280) wear("knightsword", "knighthelm_full", "knightshield", "knightcape", "none", "none");
        if (w >= 280 && w < 340) turn(mc, w - 280, "4_knight");
        if (w == 340) wear("none", "knighthelm_pads", "knightshield", "none", "none", "none");
        if (w >= 340 && w < 400) turn(mc, w - 340, "5_plates");
        if (w == 400) {
            wear("none", "none", "none", "none", "none", "none");
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            mc.player.setXRot(16);
        }
        String[] deaths = {"frostgrave_fire", "frostgrave_emerald", "frostgrave_void"};
        for (int i = 0; i < 3; i++) {
            int k = w - 410 - i * 110;
            if (k == 0) DevPackTest.ahead(mc, deaths[i]);
            if (k == 30 || k == 56 || k == 76) shot(mc, "sky_d6_" + deaths[i] + "_" + k + ".png");
        }
        if (w == 750) {
            ModuleManager.EMOTES.camera.set("Front");
            net.slimeclient.emote.Emotes.play(net.slimeclient.emote.Emote.CHILL);
        }
        if (w == 790) shot(mc, "sky_d7_chill.png");
        if (w == 800) {
            ModuleManager.EMOTES.camera.set("Behind");
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
            mc.player.setYRot(120);
        }
        if (w == 815) shot(mc, "sky_d7_chill_side.png");
        if (w == 820) net.slimeclient.emote.Emotes.stop();
        if (w == 825) {
            wear("icedragon_fire", "none", "none", "none", "none", "none");
            mc.setScreen(new ClickGuiScreen());
        }
        if (w == 826 && mc.screen instanceof ClickGuiScreen g) {
            g.selectSide(4);
            g.selectTab(net.slimeclient.cosmetic.Cosmetics.Type.WINGS);
        }
        if (w == 850) shot(mc, "sky_d8_menu.png");
        if (w == 856) mc.stop();
    }

    /** SLIME_EMOTETEST=1 as well: every emote from the front, then the menu page. */
    private static void emotes(Minecraft mc, int w) {
        var all = net.slimeclient.emote.Emote.values();
        if (w == 20) {
            mc.player.connection.sendCommand("time set noon");
            mc.player.connection.sendCommand("fill ~-8 ~ ~-8 ~8 ~12 ~8 air");
            mc.player.connection.sendCommand("fill ~-8 ~-1 ~-8 ~8 ~-1 ~8 smooth_stone");
            ModuleManager.SKY.setEnabled(false);
            mc.player.setXRot(14);
            net.slimeclient.cosmetic.Cosmetics.wings = "none";
            net.slimeclient.cosmetic.Cosmetics.cape = "none";
            net.slimeclient.cosmetic.Cosmetics.aura = "none";
            net.slimeclient.cosmetic.Cosmetics.companion = "none";
            ModuleManager.EMOTES.camera.set("Front");
            SlimeClient.LOG.info("Emote test: {} samples of sound written", net.slimeclient.emote.EmoteSound.writeAll());
        }
        int i = (w - 40) / 40, at = (w - 40) % 40;
        if (w >= 40 && i < all.length) {
            owner();
            if (at == 0) {
                ModuleManager.EMOTES.camera.set(i == 0 ? "Behind" : "Front");
                net.slimeclient.emote.Emotes.play(all[i]);
            }
            if (at == 34) shot(mc, "sky_e" + i + "_" + all[i].key + ".png");
            if (i < 3 && (at == 14 || at == 18 || at == 22 || at == 26)) shot(mc, "sky_e" + i + "_" + all[i].key + "_" + at + ".png");
            if (at == 38) net.slimeclient.emote.Emotes.stop();
        }
        int end = 40 + all.length * 40;
        if (w == end) mc.setScreen(new ClickGuiScreen());
        if (w == end + 1 && mc.screen instanceof ClickGuiScreen g) g.selectSide(9);
        if (w == end + 24) shot(mc, "sky_e_menu.png");
        if (w == end + 26) {
            // an account that bought one emote
            var acc = new net.slimeclient.net.SlimeNet.Account();
            acc.name = "Dev";
            acc.points = 900;
            acc.owned.put("emote", java.util.Set.of("dab"));
            net.slimeclient.net.SlimeNet.account = acc;
            net.slimeclient.emote.Emotes.play(net.slimeclient.emote.Emote.TWERK);
            boolean locked = net.slimeclient.emote.Emotes.current() != null;
            net.slimeclient.emote.Emotes.play(net.slimeclient.emote.Emote.DAB);
            SlimeClient.LOG.info("Emote test: locked plays={} bought plays={}", locked, net.slimeclient.emote.Emotes.current() != null);
            net.slimeclient.emote.Emotes.stop();
        }
        if (w == end + 40) shot(mc, "sky_e_locked.png");
        if (w == end + 42 && mc.screen instanceof ClickGuiScreen g) g.openBuy(net.slimeclient.emote.Emote.CHILL);
        if (w == end + 64) shot(mc, "sky_e_buy.png");
        if (w == end + 70) mc.stop();
    }

    /** SLIME_LYRICTEST=1 as well: the lyrics preview in every place, the colour fix, the direction lock and Stay In Place. */
    private static void lyricTest(Minecraft mc, int w) {
        var l = ModuleManager.LYRICS;
        var cmd = mc.player.connection;
        switch (w) {
            case 20 -> {
                mc.player.getAbilities().flying = true;
                mc.player.onUpdateAbilities();
                cmd.sendCommand("time set midnight");
                var t = new net.slimeclient.lyrics.MediaSession.Track("Slime Time", "Slime Client", 60000, "Spotify.exe");
                net.slimeclient.lyrics.Lyrics.put(t, "[00:00.00] Hate me\n[00:04.00] Hate me now\n[00:08.00] Every block is glowing bright\n[00:12.00] Hate me\n[00:16.00] Slime on top\n[00:20.00] Hate me now\n[00:24.00] Glowing bright");
                net.slimeclient.lyrics.MediaSession.fake(t, 200);
                ModuleManager.SKY.setEnabled(true);
                ModuleManager.SKY.sky.set("Sunset");
                l.setEnabled(true);
                l.position.set("Sky");
                mc.setScreen(new ClickGuiScreen());
            }
            case 22 -> { if (mc.screen instanceof ClickGuiScreen g) g.showSettings(l); }
            case 50 -> shot(mc, "sky_y1_preview_sky.png");
            case 52 -> l.textColor.set(0xFFFF3030);
            case 90 -> {
                SlimeClient.LOG.info("Lyric test: after colour look={} matchSky={}", l.look.get(), l.matchSky.on());
                shot(mc, "sky_y2_preview_red.png");
                l.position.set("Scattered Words");
            }
            case 130 -> { shot(mc, "sky_y3_preview_scatter.png"); l.position.set("Floating"); }
            case 170 -> { shot(mc, "sky_y4_preview_floating.png"); l.position.set("Above Head"); }
            case 210 -> { shot(mc, "sky_y5_preview_head.png"); l.position.set("HUD"); }
            case 250 -> {
                shot(mc, "sky_y6_preview_hud.png");
                l.position.set("Sky");
                try {
                    var f = ClickGuiScreen.class.getDeclaredField("settingsTarget");
                    f.setAccessible(true);
                    f.setFloat(mc.screen, 520f);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
                l.skyLock.set("North");
            }
            case 300 -> {
                SlimeClient.LOG.info("Lyric test: after lock follow={}", l.follow.on());
                shot(mc, "sky_y7_fonts.png");
                mc.setScreen(null);
                mc.player.setYRot(180);
                mc.player.setXRot(-25);
                net.slimeclient.lyrics.MediaSession.fake(net.slimeclient.lyrics.MediaSession.track(), 8200);
            }
            case 340 -> { shot(mc, "sky_y8_north.png"); mc.player.setYRot(0); }
            case 400 -> shot(mc, "sky_y9_south_empty.png");
            case 402 -> mc.player.setYRot(180);
            case 420 -> {
                shot(mc, "sky_ya_north_again.png");
                l.position.set("Scattered Words");
                l.stay.set(true);
                mc.player.setXRot(0);
                net.slimeclient.lyrics.MediaSession.fake(net.slimeclient.lyrics.MediaSession.track(), 200);
            }
            case 445 -> shot(mc, "sky_yb_stay_before.png");
            case 446 -> { mc.player.getAbilities().flying = true; mc.player.onUpdateAbilities(); mc.player.setXRot(-18); cmd.sendCommand("tp @s ~ ~ ~-3"); }
            case 456 -> shot(mc, "sky_yc_stay_closer.png");
            case 457 -> cmd.sendCommand("tp @s ~ ~ ~-30");
            case 467 -> shot(mc, "sky_yd_stay_passed.png");
            case 475 -> mc.stop();
            default -> {}
        }
    }

    /** SLIME_BOTTEST=1 as well: the server commands in a hosted world, then the PvP Bot through totem, death and respawn. */
    private static net.minecraft.world.phys.Vec3 kbFrom;

    private static void botTest(Minecraft mc, int w) {
        var b = ModuleManager.PVP_BOT;
        var cmd = mc.player.connection;
        var server = mc.getSingleplayerServer();
        var bot = b.bot();
        switch (w) {
            case 20 -> {
                cmd.sendCommand("time set noon");
                cmd.sendCommand("fill ~-12 ~-1 ~-12 ~12 ~-1 ~12 smooth_stone");
                cmd.sendCommand("fill ~-12 ~ ~-12 ~12 ~8 ~12 air");
                cmd.sendCommand("item replace entity @s weapon.mainhand with minecraft:netherite_sword");
                mc.player.setXRot(8);
                ModuleManager.SKY.setEnabled(false);
                var root = server.getCommands().getDispatcher().getRoot();
                SlimeClient.LOG.info("Bot test: commands op={} deop={} ban={} whitelist={}", root.getChild("op") != null, root.getChild("deop") != null, root.getChild("ban") != null, root.getChild("whitelist") != null);
                net.slimeclient.world.WorldHost.toggle(mc);
            }
            case 30 -> {
                SlimeClient.LOG.info("Bot test: host permissions {}", server.getProfilePermissions(new net.minecraft.server.players.NameAndId(mc.player.getGameProfile())));
                b.armor.set("Diamond");
                b.held.set("Netherite Sword");
                b.totems.set(true);
                b.totemCount.set(1.0);
                b.knockback.set(1.0);
                b.raiseShield.set(false);
                b.setEnabled(true);
            }
            case 50 -> {
                SlimeClient.LOG.info("Bot test: spawned={} skin same={} health={} totems={}", bot != null, bot != null && bot.getSkin().equals(mc.player.getSkin()), bot == null ? 0 : bot.getHealth(), bot == null ? 0 : bot.totems());
                shot(mc, "sky_b1_spawn.png");
            }
            case 100 -> {
                b.knockback.set(0.0);
                b.moveHere.set(true);
            }
            case 600 -> {
                b.armor.set("Netherite");
                b.held.set("Netherite Axe");
                b.totems.set(false);
            }
            case 610 -> shot(mc, "sky_b5_netherite.png");
            case 620 -> {
                b.armor.set("Diamond");
                b.knockback.set(1.0);
                b.movement.set("Stands Still");
                b.raiseShield.set(true);
                b.moveHere.set(true);
            }
            case 650 -> {
                shot(mc, "sky_b6_shield.png");
                float before = bot.getHealth();
                mc.gameMode.attack(mc.player, bot);
                SlimeClient.LOG.info("Bot test: shield up={} sword damage={}", bot.shieldUp(), before - bot.getHealth());
                cmd.sendCommand("item replace entity @s weapon.mainhand with minecraft:netherite_axe");
            }
            case 670 -> {
                mc.gameMode.attack(mc.player, bot);
                SlimeClient.LOG.info("Bot test: axe, shield up after hit={}", bot.shieldUp());
            }
            case 675 -> {
                SlimeClient.LOG.info("Bot test: shield lowered={}", !bot.isUsingItem());
                shot(mc, "sky_b7_broken.png");
            }
            case 680 -> {
                b.raiseShield.set(false);
                b.moveHere.set(true);
            }
            case 690 -> {
                kbFrom = bot.position();
                mc.gameMode.attack(mc.player, bot);
            }
            case 720 -> {
                SlimeClient.LOG.info("Bot test: knockback plain hit moved {} blocks", kbFrom.distanceTo(bot.position()));
                b.moveHere.set(true);
            }
            case 730 -> {
                kbFrom = bot.position();
                mc.player.setSprinting(true);
                mc.gameMode.attack(mc.player, bot);
            }
            case 760 -> {
                SlimeClient.LOG.info("Bot test: knockback sprint hit moved {} blocks", kbFrom.distanceTo(bot.position()));
                b.movement.set("Walks To You");
                bot.place(mc.player.position().add(0, 0, 9), 0);
            }
            case 764 -> SlimeClient.LOG.info("Bot test: distance before walking {}", bot.distanceTo(mc.player));
            case 776 -> shot(mc, "sky_b8_walking.png");
            case 810 -> {
                SlimeClient.LOG.info("Bot test: distance after walking {}", bot.distanceTo(mc.player));
                shot(mc, "sky_b9_arrived.png");
                b.movement.set("Back To Its Spot");
                b.setEnabled(false);
                mc.stop();
            }
            default -> {}
        }
        if (bot == null || w < 60 || w >= 590) return;
        if (w % 14 == 4) {
            int before = bot.totems();
            boolean alive = !bot.isDeadOrDying();
            mc.gameMode.attack(mc.player, bot);
            SlimeClient.LOG.info("Bot test: tick {} health {} shield {} totems {} hurt {} pos {}", w, bot.getHealth(), bot.getAbsorptionAmount(), bot.totems(), bot.hurtTime, bot.position());
            if (before > bot.totems()) popAt = w;
            if (alive && bot.isDeadOrDying()) deadAt = w;
            if (hitShot == 0) hitShot = w;
        }
        if (hitShot > 0 && w == hitShot + 3) shot(mc, "sky_b2_hit.png");
        if (popAt > 0 && w == popAt + 6) shot(mc, "sky_b3_totem.png");
        if (deadAt > 0 && w == deadAt + 12) shot(mc, "sky_b4_dead.png");
        if (deadAt > 0 && w == deadAt + 60) SlimeClient.LOG.info("Bot test: respawned health {} totems {}", bot.getHealth(), bot.totems());
    }

    private static int hitShot, popAt, deadAt;

    /** SLIME_GUIPERF=1 as well: frames per second of the menu, Solid against Liquid Glass. */
    private static void perf(Minecraft mc, int w) {
        var theme = ModuleManager.THEME;
        if (w == 20) {
            mc.options.framerateLimit().set(260);
            mc.options.enableVsync().set(false);
            mc.setScreen(new ClickGuiScreen());
        }
        String[] steps = {"Solid", "Liquid Glass", "Solid", "Liquid Glass"};
        int i = (w - 30) / 100, at = (w - 30) % 100;
        if (w >= 30 && i < steps.length && at == 0) {
            theme.style.set(steps[i]);
            theme.apply();
            if (i == 2 && mc.screen instanceof ClickGuiScreen g) g.showSettings(ModuleManager.SKY);
        }
        if (w >= 30 && i < steps.length && at == 90) SlimeClient.LOG.info("Gui perf: {} {} {} fps", i < 2 ? "modules" : "settings", steps[i], mc.getFps());
        if (w == 30 + steps.length * 100) mc.stop();
    }

    /** SLIME_HUDTEST=1 as well: Minecraft's hearts and armor bar next to the coloured ones. */
    private static void hud(Minecraft mc, int w) {
        var cmd = mc.player.connection;
        switch (w) {
            case 20 -> {
                ModuleManager.SKY.setEnabled(false);
                ModuleManager.BETTER_HEARTS.setEnabled(false);
                ModuleManager.BETTER_ARMOR.setEnabled(false);
                mc.options.chatVisibility().set(net.minecraft.world.entity.player.ChatVisiblity.HIDDEN);
                cmd.sendCommand("gamemode survival");
                cmd.sendCommand("item replace entity @s armor.head with minecraft:diamond_helmet");
                cmd.sendCommand("item replace entity @s armor.chest with minecraft:golden_chestplate");
                cmd.sendCommand("item replace entity @s armor.legs with minecraft:iron_leggings");
                cmd.sendCommand("item replace entity @s armor.feet with minecraft:netherite_boots");
            }
            case 40 -> {
                SlimeClient.LOG.info("Hud test: armor {} head {}", mc.player.getArmorValue(), mc.player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD));
                shot(mc, "sky_h1_vanilla.png");
            }
            case 42 -> {
                ModuleManager.BETTER_HEARTS.setEnabled(true);
                ModuleManager.BETTER_ARMOR.setEnabled(true);
            }
            case 50 -> shot(mc, "sky_h2_row1.png");
            case 52 -> {
                cmd.sendCommand("attribute @s minecraft:max_health base set 33");
                cmd.sendCommand("effect give @s minecraft:instant_health 1 20 true");
            }
            case 70 -> shot(mc, "sky_h3_row2.png");
            case 72 -> {
                cmd.sendCommand("attribute @s minecraft:max_health base set 47");
                cmd.sendCommand("effect give @s minecraft:instant_health 1 20 true");
                cmd.sendCommand("effect give @s minecraft:absorption 60 1 true");
            }
            case 90 -> shot(mc, "sky_h4_row3.png");
            case 92 -> cmd.sendCommand("effect give @s minecraft:poison 30 0 true");
            case 106 -> shot(mc, "sky_h5_poison.png");
            case 112 -> mc.stop();
            default -> {}
        }
    }

    /** SLIME_AURATEST=1 as well: auras and a death effect in front of water, which has to stay water behind them. */
    private static void auraTest(Minecraft mc, int w) {
        var cmd = mc.player.connection;
        if (w == 20) {
            cmd.sendCommand("time set noon");
            cmd.sendCommand("fill ~-16 ~ ~-16 ~16 ~8 ~16 air");
            cmd.sendCommand("fill ~-16 ~-4 ~-16 ~16 ~-1 ~16 water");
            cmd.sendCommand("fill ~-1 ~-1 ~-1 ~1 ~-1 ~1 smooth_stone");
            ModuleManager.SKY.setEnabled(false);
        }
        String[] auras = {"ice", "ice_fire", "ice_emerald", "ice_void"};
        for (int i = 0; i < auras.length; i++) {
            int k = w - 40 - i * 60;
            if (k == 0) wear("none", "none", "none", "none", auras[i], "none");
            if (k >= 0 && k < 60) turn(mc, k, "a" + i);
        }
        if (w == 280) {
            wear("none", "none", "none", "none", "none", "none");
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            mc.player.setXRot(16);
            DevPackTest.ahead(mc, "frostgrave_fire");
        }
        if (w == 306) shot(mc, "sky_da_death.png");
        if (w == 310) cmd.sendCommand("item replace entity @s weapon.offhand with minecraft:shield");
        String[] shields = {"dragonscale", "dragonscale_fire", "dragonscale_emerald", "dragonscale_void"};
        for (int i = 0; i < shields.length; i++) {
            int k = w - 320 - i * 30;
            if (k == 0) {
                wear("none", "none", shields[i], "none", "none", "none");
                mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
                mc.player.setYRot(145);
                mc.player.setXRot(4);
            }
            if (k == 24) shot(mc, "sky_ds_" + shields[i] + ".png");
        }
        if (w == 445) mc.stop();
    }

    /** SLIME_WORDTEST=1 as well: Word by Word in every place, 3D Text on and off, and the preview. */
    private static void wordTest(Minecraft mc, int w) {
        var l = ModuleManager.LYRICS;
        var cmd = mc.player.connection;
        var media = net.slimeclient.lyrics.MediaSession.track();
        switch (w) {
            case 20 -> {
                mc.player.getAbilities().flying = true;
                mc.player.onUpdateAbilities();
                mc.player.setXRot(-25);
                cmd.sendCommand("time set midnight");
                var t = new net.slimeclient.lyrics.MediaSession.Track("Slime Time", "Slime Client", 60000, "Spotify.exe");
                net.slimeclient.lyrics.Lyrics.put(t, "[00:00.00] Every block is glowing bright tonight\n[00:06.00] Slime on top of everything\n[00:12.00] Hate me now\n[00:18.00] Glowing bright");
                net.slimeclient.lyrics.MediaSession.fake(t, 7000);
                ModuleManager.SKY.setEnabled(true);
                ModuleManager.SKY.sky.set("Sunset");
                l.setEnabled(true);
                l.position.set("Sky");
                l.show.set("Word by Word");
                l.songInfo.set(false);
                l.follow.set(true);
                l.skyLock.set("Off");
            }
            case 34, 40, 46, 52 -> shot(mc, "sky_w1_sky_" + w + ".png");
            case 54 -> { l.position.set("Scattered Words"); l.spread.set(1.0); net.slimeclient.lyrics.MediaSession.fake(media, 200); }
            case 62, 70 -> shot(mc, "sky_w2_scatter_" + w + ".png");
            case 72 -> { l.depth.set(false); net.slimeclient.lyrics.MediaSession.fake(media, 200); }
            case 80, 88 -> shot(mc, "sky_w3_flat_" + w + ".png");
            case 90 -> { l.depth.set(true); l.position.set("Floating"); net.slimeclient.lyrics.MediaSession.fake(media, 200); }
            case 100 -> shot(mc, "sky_w4_floating.png");
            case 102 -> { l.position.set("HUD"); net.slimeclient.lyrics.MediaSession.fake(media, 200); }
            case 112 -> shot(mc, "sky_w5_hud.png");
            case 114 -> { l.position.set("Sky"); l.show.set("Whole Line"); net.slimeclient.lyrics.MediaSession.fake(media, 200); }
            case 130 -> shot(mc, "sky_w6_whole.png");
            case 132 -> { l.show.set("Word by Word"); mc.setScreen(new ClickGuiScreen()); }
            case 134 -> { if (mc.screen instanceof ClickGuiScreen g) g.showSettings(l); }
            case 160 -> { shot(mc, "sky_w7_preview_sky.png"); l.position.set("Scattered Words"); }
            case 190 -> { shot(mc, "sky_w8_preview_scatter.png"); l.depth.set(false); }
            case 220 -> { shot(mc, "sky_w9_preview_flat.png"); l.depth.set(true); l.position.set("Floating"); }
            case 250 -> shot(mc, "sky_wa_preview_floating.png");
            case 256 -> mc.stop();
            default -> {}
        }
    }

    private static long window(Minecraft mc) {
        for (String name : new String[]{"handle", "getWindow"}) {
            try {
                return (long) mc.getWindow().getClass().getMethod(name).invoke(mc.getWindow());
            } catch (ReflectiveOperationException e) {
                // the other name
            }
        }
        throw new IllegalStateException("no window handle");
    }

    /** SLIME_SKYPERF=1 as well: frames per second at 1440p, sky off against the three qualities in turn, then a picture of every sky. */
    private static void skyPerf(Minecraft mc, int w) {
        var s = ModuleManager.SKY;
        String[] names = s.sky.options, picked = {"Moonlight", "Aurora", "Cotton Clouds", "Moonlight", "Aurora", "Cotton Clouds", "Moonlight", "Aurora", "Cotton Clouds"};
        String[] levels = s.quality.options;
        if (w == 20) {
            mc.options.framerateLimit().set(260);
            mc.options.enableVsync().set(false);
            mc.player.getAbilities().flying = true;
            mc.player.onUpdateAbilities();
            mc.player.connection.sendCommand("time set noon");
            mc.player.setYRot(0);
            mc.player.setXRot(-30);
            org.lwjgl.glfw.GLFW.glfwSetWindowSize(window(mc), 2560, 1440);
            ModuleManager.LYRICS.setEnabled(false);
            mc.player.connection.sendCommand("tp @s ~ ~30 ~");
            s.setEnabled(false);
            mc.setScreen(null);
        }
        int steps = picked.length * (levels.length + 1), i = (w - 200) / 50, at = (w - 200) % 50;
        if (w >= 200 && i < steps) {
            int sky = i / (levels.length + 1), level = i % (levels.length + 1) - 1;
            if (at == 0) {
                s.setEnabled(level >= 0);
                s.sky.set(picked[sky]);
                if (level >= 0) s.quality.set(levels[level]);
            }
            if (at == 46) SlimeClient.LOG.info("Sky perf: {} {} {} fps", picked[sky], level < 0 ? "(off)" : levels[level], mc.getFps());
            if (at == 40 && level >= 0 && sky == 0) shot(mc, "sky_q" + level + "_" + levels[level] + ".png");
        }
        int k = w - 200 - steps * 50, one = k / 24;
        if (k == 0) {
            s.setEnabled(true);
            s.quality.set("Balanced");
        }
        if (k >= 0 && one < names.length) {
            if (k % 24 == 0) s.sky.set(names[one]);
            if (k % 24 == 20) shot(mc, "sky_s" + (char) ('a' + one / 26) + (char) ('a' + one % 26) + "_" + names[one].replace(' ', '_') + ".png");
        }
        if (k >= names.length * 24 + 6) mc.stop();
    }

    static void tick(Minecraft mc, int w) {
        if (System.getenv("SLIME_SKYPERF") != null) {
            skyPerf(mc, w);
            return;
        }
        if (System.getenv("SLIME_AURATEST") != null) {
            auraTest(mc, w);
            return;
        }
        if (System.getenv("SLIME_WORDTEST") != null) {
            wordTest(mc, w);
            return;
        }
        if (System.getenv("SLIME_BOTTEST") != null) {
            botTest(mc, w);
            return;
        }
        if (System.getenv("SLIME_LYRICTEST") != null) {
            lyricTest(mc, w);
            return;
        }
        if (System.getenv("SLIME_HUDTEST") != null) {
            hud(mc, w);
            return;
        }
        if (System.getenv("SLIME_GUIPERF") != null) {
            perf(mc, w);
            return;
        }
        if (System.getenv("SLIME_DRAGONTEST") != null) {
            dragonTest(mc, w);
            return;
        }
        if (System.getenv("SLIME_EMOTETEST") != null) {
            emotes(mc, w);
            return;
        }
        var s = ModuleManager.SKY;
        var l = ModuleManager.LYRICS;
        if (System.getenv("SLIME_WETTEST") != null && w > 20) {
            wet(mc, s, l, w);
            return;
        }
        if (System.getenv("SLIME_STORMTEST") != null && w > 44) {
            // first the storm, a picture every few ticks to catch its lightning, then every other sky once
            int storm = 60;
            if (w == 45) {
                l.setEnabled(false);
                mc.player.setXRot(-22);
                s.sky.set("Storm");
            }
            int n = (w - 46) / 4;
            if ((w - 46) % 4 == 0 && n < storm) shot(mc, "sky_t" + n + ".png");
            int k = w - 46 - storm * 4;
            if (k >= 0) {
                var all = net.slimeclient.module.impl.SkyModule.SKIES;
                if (k / 8 >= all.length) mc.stop();
                else if (k % 8 == 0) s.sky.set(all[k / 8].name());
                else if (k % 8 == 6) shot(mc, "sky_k" + k / 8 + ".png");
            }
            return;
        }
        if (System.getenv("SLIME_FONTTEST") != null && w > 44) {
            String[] fonts = {"Poppins", "Montserrat", "Kanit", "Fredoka", "Unbounded", "Bebas Neue", "Pacifico", "Caveat"};
            int i = (w - 45) / 14, at = (w - 45) % 14;
            if (i >= fonts.length) mc.stop();
            else if (at == 0) {
                l.show.set("Whole Line");
                l.skyFont.set(fonts[i]);
            } else if (at == 12) shot(mc, "sky_f" + i + ".png");
            return;
        }
        var theme = ModuleManager.THEME;
        switch (w) {
            case 20 -> {
                mc.player.getAbilities().flying = true;
                mc.player.onUpdateAbilities();
                if (System.getenv("SLIME_SCATTER") != null) {
                    // on the ground, a wall in the way
                    mc.player.connection.sendCommand("tp @s ~ ~1 ~");
                    mc.player.connection.sendCommand("fill ~-9 ~-1 ~5 ~9 ~9 ~5 minecraft:stone_bricks");
                } else if (System.getenv("SLIME_SCATTER") != null) {
                    // on the ground, a wall in the way
                    mc.player.connection.sendCommand("tp @s ~ ~1 ~");
                    mc.player.connection.sendCommand("fill ~-9 ~-1 ~5 ~9 ~9 ~5 minecraft:stone_bricks");
                } else if (System.getenv("SLIME_SCATTER") != null) {
                    // on the ground, a wall in the way
                    mc.player.connection.sendCommand("tp @s ~ ~1 ~");
                    mc.player.connection.sendCommand("fill ~-9 ~-1 ~5 ~9 ~9 ~5 minecraft:stone_bricks");
                } else if (System.getenv("SLIME_SCATTER") != null) {
                    // on the ground, a wall in the way
                    mc.player.connection.sendCommand("tp @s ~ ~1 ~");
                    mc.player.connection.sendCommand("fill ~-9 ~-1 ~5 ~9 ~9 ~5 minecraft:stone_bricks");
                } else if (System.getenv("SLIME_SCATTER") != null) {
                    // on the ground, a wall in the way
                    mc.player.connection.sendCommand("tp @s ~ ~1 ~");
                    mc.player.connection.sendCommand("fill ~-9 ~-1 ~5 ~9 ~9 ~5 minecraft:stone_bricks");
                } else if (System.getenv("SLIME_SCATTER") != null) {
                    // on the ground, a wall in the way
                    mc.player.connection.sendCommand("tp @s ~ ~1 ~");
                    mc.player.connection.sendCommand("fill ~-9 ~-1 ~5 ~9 ~9 ~5 minecraft:stone_bricks");
                } else mc.player.connection.sendCommand("tp @s ~ ~70 ~");
                mc.player.setXRot(-14);
                s.setEnabled(true);
                s.sky.set("Nebula");
                var t = new net.slimeclient.lyrics.MediaSession.Track("Slime Time", "Slime Client", 60000, "Spotify.exe");
                net.slimeclient.lyrics.Lyrics.put(t, "[00:00.00] Jumping through the emerald night\n[00:04.00] Every block is glowing bright\n[00:08.00] Slime on top and wings in sight while the whole world starts to turn\n[00:13.00] This is how we play tonight\n[00:17.00] Hate me\n[00:21.00] Hate me now");
                net.slimeclient.lyrics.MediaSession.fake(t, 200);
                l.setEnabled(true);
                l.position.set(System.getenv("SLIME_SCATTER") != null ? "Scattered Words" : "Sky");
                if (System.getenv("SLIME_SCATTER") != null) s.sky.set("Sunset");
            }
            case 45 -> shot(mc, "sky_l1_title.png");
            case 62 -> shot(mc, "sky_l2_word.png");
            case 80 -> {
                s.sky.set("Sunset");
                l.skyFont.set("Segoe Script");
            }
            case 110 -> shot(mc, "sky_l3_sunset.png");
            case 112 -> {
                s.sky.set("Saturn");
                l.skyFont.set("Bahnschrift");
                l.matchSky.set(false);
                l.look.set("Ice");
                l.position.set("Scattered Words");
                net.slimeclient.lyrics.MediaSession.fake(net.slimeclient.lyrics.MediaSession.track(), 8000);
            }
            case 150 -> shot(mc, "sky_l4_band.png");
            case 151 -> net.slimeclient.lyrics.MediaSession.fake(net.slimeclient.lyrics.MediaSession.track(), 17000);
            case 170 -> shot(mc, "sky_l4_rows.png");
            case 172 -> {
                s.sky.set("Aurora");
                l.show.set("Whole Line");
            }
            case 190 -> shot(mc, "sky_5_aurora.png");
            case 192 -> {
                s.sky.set("Black Hole");
                theme.style.set("Liquid Glass");
                theme.glassColor.set(0xFF8A2BE2);
                theme.apply();
                mc.setScreen(new ClickGuiScreen());
            }
            case 215 -> shot(mc, "sky_g1_modules.png");
            case 216 -> { if (mc.screen instanceof ClickGuiScreen g) g.selectSide(8); }
            case 240 -> shot(mc, "sky_g2_skies.png");
            case 241 -> { if (mc.screen instanceof ClickGuiScreen g) { g.selectSide(2); g.showSettings(s); } }
            case 265 -> shot(mc, "sky_g3_settings.png");
            case 266 -> { if (mc.screen instanceof ClickGuiScreen g) { g.selectSide(4); } }
            case 290 -> shot(mc, "sky_g4_wardrobe.png");
            case 292 -> {
                theme.style.set("Solid");
                theme.apply();
                mc.setScreen(new ClickGuiScreen());
                if (mc.screen instanceof ClickGuiScreen g) g.selectSide(8);
            }
            case 320 -> shot(mc, "sky_s1_skies.png");
            case 322 -> {
                mc.setScreen(null);
                theme.style.set("Liquid Glass");
                theme.apply();
                for (String n : new String[]{"FPS", "Coordinates", "Keystrokes"}) { var m = ModuleManager.byName(n); if (m != null) m.setEnabled(true); }
            }
            case 345 -> shot(mc, "sky_g5_hud.png");
            case 347 -> {
                for (String style : theme.uiStyle.options) {
                    theme.uiStyle.set(style);
                    for (UiSound.Kind k : UiSound.Kind.values()) UiSound.play(k);
                }
                SlimeClient.LOG.info("Sky test: sounds played, AL error {}", org.lwjgl.openal.AL10.alGetError());
            }
            case 355 -> mc.stop();
            default -> {}
        }
    }

    /** World Changer and hit feedback, on a floor with something standing on it. */
    private static void wet(Minecraft mc, net.slimeclient.module.impl.SkyModule s, net.slimeclient.module.impl.LyricsModule l, int w) {
        var world = ModuleManager.WORLD_CHANGER;
        var cross = ModuleManager.CROSSHAIR;
        switch (w) {
            case 21 -> {
                l.setEnabled(false);
                s.setEnabled(false);
                mc.player.getAbilities().flying = false;
                mc.player.onUpdateAbilities();
                mc.player.setXRot(24);
                for (String c : new String[]{"time set 6000", "weather clear", "fill ~-16 ~ ~-6 ~16 ~14 ~24 minecraft:air", "fill ~-16 ~-1 ~-6 ~16 ~-1 ~24 minecraft:stone",
                        "fill ~-14 ~ ~20 ~14 ~7 ~20 minecraft:bricks", "fill ~-5 ~ ~8 ~-5 ~8 ~8 minecraft:birch_log", "fill ~4 ~ ~6 ~4 ~10 ~6 minecraft:oak_log",
                        "fill ~2 ~8 ~4 ~6 ~10 ~8 minecraft:oak_leaves", "fill ~-9 ~ ~12 ~-7 ~2 ~14 minecraft:gold_block", "summon minecraft:pig ~ ~ ~2.2 {NoAI:1b}"})
                    mc.player.connection.sendCommand(c);
            }
            case 30 -> {
                mc.player.setXRot(24);
                mc.gui.getChat().clearMessages(false);
            }
            case 34 -> shot(mc, "sky_w0_dry.png");
            case 35 -> world.setEnabled(true);
            case 45 -> shot(mc, "sky_w1_wet.png");
            case 46 -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
            case 56 -> shot(mc, "sky_w2_third.png");
            case 57 -> {
                mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
                world.coverage.set(0.6);
            }
            case 67 -> shot(mc, "sky_w3_puddles.png");
            case 68 -> {
                world.coverage.set(1.0);
                mc.player.connection.sendCommand("weather rain");
            }
            case 110 -> shot(mc, "sky_w4_rain.png");
            case 111 -> {
                mc.player.connection.sendCommand("weather clear");
                cross.setEnabled(true);
                for (var e : mc.level.entitiesForRendering())
                    if (e instanceof net.minecraft.world.entity.animal.Animal && e.distanceTo(mc.player) < 4) mc.gameMode.attack(mc.player, e);
            }
            case 112 -> mc.gui.getChat().clearMessages(false);
            case 113, 114, 115, 116, 117 -> shot(mc, "sky_w5_hit" + w + ".png");
            case 120 -> mc.stop();
            default -> {}
        }
    }
}
