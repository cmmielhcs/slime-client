package net.slimeclient;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.world.item.Items;
import net.slimeclient.gui.MenuBackgrounds;
import net.slimeclient.gui.MenuStyleScreen;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.net.SlimeNet;

/**
 * Dev-only (-Pmenutest): 2.37 – every main menu background, the Buttons: Left layout and the Customize screen on the
 * title screen; then in a world Durability Alert, Bow Charge (half and full) and Hotbar Lock (Q on a locked slot).
 */
public final class DevMenuTest {
    public static final boolean ON = Boolean.getBoolean("slimeclient.menutest");
    static boolean titleDone;

    private DevMenuTest() {}

    private static final String[] BGS = {"Slime Night", "Aurora", "Starfield", "Sunset", "Neon Grid", "Ocean", "Sakura",
            "Pulse Bars", "Bass Rings", "Cover Art", "Sound Wave", "My Photo"};

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name, mc.gameRenderer.mainRenderTarget(), 1, msg -> SlimeClient.LOG.info("Menu test: {}", msg.getString()));
    }

    static void title(Minecraft mc, int t) {
        var menu = ModuleManager.SLIME_MENU;
        if (t == 2) {
            SlimeNet.Account acc = new SlimeNet.Account();
            acc.name = "Dev";
            acc.rank = "plus";
            acc.points = 900;
            SlimeNet.account = acc;
            menu.setEnabled(true);
            mc.gui.setScreen(new net.slimeclient.gui.SlimeTitleScreen());
            menu.layout.set("Center");
            menu.darkness.set(55.0);
            menu.particles.set(true);
            java.nio.file.Path pic = mc.gameDirectory.toPath().resolve("screenshots").resolve("blur_3_clean_still.png");
            if (java.nio.file.Files.exists(pic)) MenuBackgrounds.setPhoto(pic);
            net.slimeclient.lyrics.MediaSession.fake(new net.slimeclient.lyrics.MediaSession.Track("Midnight Slime", "Slime Client", 200_000, "Spotify"), 30_000);
        }
        int start = 6, step = 22;
        for (int i = 0; i < BGS.length; i++) {
            if (t == start + i * step) menu.background.set(BGS[i]);
            if (t == start + i * step + 18) shot(mc, "menu_" + (i + 1 < 10 ? "0" : "") + (i + 1) + "_" + BGS[i].toLowerCase().replace(' ', '_') + ".png");
        }
        int after = start + BGS.length * step;
        if (t == after) {
            menu.background.set("Aurora");
            menu.layout.set("Left");
        }
        if (t == after + 16) shot(mc, "menu_20_layout_left.png");
        if (t == after + 18) {
            menu.layout.set("Center");
            menu.background.set("Pulse Bars");
            mc.gui.setScreen(new MenuStyleScreen(mc.gui.screen()));
        }
        if (t == after + 40) shot(mc, "menu_21_customize.png");
        if (t == after + 42) {
            menu.background.set("Panorama");
            mc.gui.setScreen(new net.slimeclient.gui.SlimeTitleScreen());
        }
        if (t == after + 60) shot(mc, "menu_22_panorama_customize_button.png");
        // Cover Art: a sharp cover in the theme colour, then a song change with its cross-fade
        int c = after + 62;
        if (t == c) {
            ModuleManager.THEME.accent.set(0xFFFF5AA0);
            ModuleManager.THEME.setEnabled(true);
            ModuleManager.THEME.apply();
            menu.background.set("Cover Art");
            net.slimeclient.lyrics.LyricsTextures.loadCover(testCover(mc, "a", 0xFF7B2CFF, 0xFFFF5AA0));
        }
        if (t == c + 20) shot(mc, "menu_23_cover_art_theme.png");
        if (t == c + 22) {
            net.slimeclient.lyrics.MediaSession.fake(new net.slimeclient.lyrics.MediaSession.Track("Neon Rain", "Gel Cube", 180_000, "Spotify"), 1_000);
            net.slimeclient.lyrics.LyricsTextures.loadCover(testCover(mc, "b", 0xFF00C2FF, 0xFFFFD34D));
        }
        if (t == c + 30) shot(mc, "menu_24_cover_change_mid.png");
        if (t == c + 50) shot(mc, "menu_25_cover_change_done.png");
        if (t == c + 52) {
            ModuleManager.THEME.setEnabled(false);
            ModuleManager.THEME.apply();
            titleDone = true;
        }
    }

    /** A 320 px test cover: a gradient with rings and a big letter, so blur and sharpness show. */
    private static java.nio.file.Path testCover(Minecraft mc, String name, int a, int b) {
        try {
            var img = new java.awt.image.BufferedImage(320, 320, java.awt.image.BufferedImage.TYPE_INT_RGB);
            var g = img.createGraphics();
            g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
            g.setPaint(new java.awt.GradientPaint(0, 0, new java.awt.Color(a), 320, 320, new java.awt.Color(b)));
            g.fillRect(0, 0, 320, 320);
            g.setColor(new java.awt.Color(255, 255, 255, 200));
            for (int r = 30; r < 300; r += 26) g.drawOval(160 - r / 2, 160 - r / 2, r, r);
            g.setFont(new java.awt.Font("SansSerif", java.awt.Font.BOLD, 150));
            g.drawString(name.toUpperCase(), 108, 210);
            g.dispose();
            java.nio.file.Path p = mc.gameDirectory.toPath().resolve("cover_" + name + ".png");
            javax.imageio.ImageIO.write(img, "png", p.toFile());
            return p;
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static void cmd(Minecraft mc, String c) {
        mc.player.connection.sendCommand(c);
    }

    static void world(Minecraft mc, int w) {
        if (mc.player == null) return;
        var p = mc.player;
        if (w % 5 == 0) {
            mc.gui.hud.getChat().clearMessages(false);
            mc.gui.toastManager().clear();
        }
        switch (w) {
            case 10 -> {
                cmd(mc, "gamemode survival");
                cmd(mc, "time set noon");
                cmd(mc, "item replace entity @s armor.chest with minecraft:diamond_chestplate[damage=500]");
                cmd(mc, "item replace entity @s armor.head with minecraft:iron_helmet[damage=150]");
                cmd(mc, "item replace entity @s hotbar.0 with minecraft:netherite_sword[damage=1990]");
                cmd(mc, "item replace entity @s hotbar.1 with minecraft:bow");
                cmd(mc, "item replace entity @s hotbar.2 with minecraft:golden_apple 12");
                cmd(mc, "item replace entity @s hotbar.3 with minecraft:ender_pearl 16");
                cmd(mc, "item replace entity @s hotbar.7 with minecraft:totem_of_undying");
                cmd(mc, "give @s minecraft:arrow 64");
            }
            case 20 -> {
                ModuleManager.DURABILITY_ALERT.setEnabled(true);
                ModuleManager.BOW_CHARGE.setEnabled(true);
                ModuleManager.HOTBAR_LOCK.setEnabled(true);
                ModuleManager.HOTBAR_LOCK.slots[0].set(true);
                ModuleManager.HOTBAR_LOCK.slots[2].set(true);
                ModuleManager.HOTBAR_LOCK.slots[7].set(true);
                p.getInventory().setSelectedSlot(0);
                // 2.37 clips: 60 FPS, and a fake voice chat (two "speakers", 1 s talk / 0.5 s pause) fed like Simple Voice Chat does
                ModuleManager.CLIPS.fps.set(60.0);
                ModuleManager.CLIPS.setEnabled(true);
                Thread voice = new Thread(() -> {
                    java.util.UUID other = java.util.UUID.randomUUID();
                    long t0 = System.nanoTime();
                    int n = 0;
                    while (System.nanoTime() - t0 < 6_000_000_000L) {
                        short[] a = new short[960], b = new short[960];
                        for (int i = 0; i < 960; i++) {
                            double s = (n * 960 + i) / 48000.0;
                            a[i] = (short) (s % 1.5 < 1 ? 7000 * Math.sin(2 * Math.PI * 220 * s) : 0);
                            b[i] = (short) ((s + 0.75) % 1.5 < 1 ? 5000 * Math.sin(2 * Math.PI * 330 * s) : 0);
                        }
                        net.slimeclient.util.ClipAudio.add(other, a, 1f);
                        net.slimeclient.util.ClipAudio.add(net.slimeclient.util.ClipAudio.SELF, b, 0.9f);
                        n++;
                        try {
                            Thread.sleep(20);
                        } catch (InterruptedException e) {
                            return;
                        }
                    }
                }, "fake voice");
                voice.setDaemon(true);
                voice.start();
            }
            case 86 -> net.slimeclient.util.ClipRecorder.save(mc);
            case 89 -> shot(mc, "gear_4b_clip_saved.png");
            case 30, 58, 70 -> cmd(mc, "playsound minecraft:entity.firework_rocket.launch master @s ~ ~ ~ 1 1");
            case 40 -> shot(mc, "gear_1_durability_locks.png");
            case 42 -> {
                boolean dropped = p.drop(false);
                SlimeClient.LOG.info("Menu test: Q on locked slot 1 dropped={} sword still there={}", dropped, p.getInventory().getItem(0).is(Items.NETHERITE_SWORD));
            }
            case 46 -> shot(mc, "gear_2_locked_message.png");
            case 50 -> p.getInventory().setSelectedSlot(1);
            case 54 -> mc.options.keyUse.setDown(true);
            case 62 -> shot(mc, "gear_3_bow_half.png");
            case 80 -> shot(mc, "gear_4_bow_full.png");
            case 84 -> mc.options.keyUse.setDown(false);
            case 90 -> mc.gui.setScreen(new net.slimeclient.gui.ModulePresetsScreen(null));
            case 104 -> shot(mc, "gear_5_presets.png");
            case 110 -> {
                mc.gui.setScreen(null);
                net.slimeclient.util.ClipRecorder.clear();
            }
            case 120, 140, 160, 180, 200 -> cmd(mc, "playsound minecraft:entity.firework_rocket.launch master @s ~ ~ ~ 1 1");
            case 150, 190 -> cmd(mc, "playsound minecraft:entity.generic.explode master @s ~ ~ ~ 0.6 1");
            case 145 -> new Thread(() -> {
                try {
                    var fmt = new javax.sound.sampled.AudioFormat(48000, 16, 1, true, false);
                    var line = javax.sound.sampled.AudioSystem.getSourceDataLine(fmt);
                    line.open(fmt);
                    line.start();
                    byte[] b = new byte[48000];
                    for (int i = 0; i < 24000; i++) { short v = (short) (3000 * Math.sin(2 * Math.PI * 523 * i / 48000.0)); b[i * 2] = (byte) v; b[i * 2 + 1] = (byte) (v >> 8); }
                    line.write(b, 0, b.length);
                    line.drain();
                    line.close();
                    SlimeClient.LOG.info("Menu test: javax tone played");
                } catch (Exception e) { SlimeClient.LOG.info("Menu test: javax tone failed {}", e.toString()); }
            }).start();
            case 130, 170 -> mc.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0F));
            case 215 -> net.slimeclient.util.ClipRecorder.save(mc);
            case 240 -> mc.stop();
            default -> {}
        }
    }
}
