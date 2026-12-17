package net.slimeclient;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.slimeclient.gui.ClickGuiScreen;
import net.slimeclient.module.Module;
import net.slimeclient.module.ModuleManager;

/**
 * Dev-only (-Dslimeclient.modtest=true, run with -Pmodtest): in the UI test world, turns on the 2.1 modules one by one
 * and screenshots them – hearts and armor bar, target, item highlight, afterimages, totem particles, view model,
 * aspect ratio, saturation, motion blur, and the click GUI's colour picker with a changed theme.
 */
final class DevModuleTest {
    static final boolean ON = Boolean.getBoolean("slimeclient.modtest");

    private DevModuleTest() {}

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name, mc.gameRenderer.mainRenderTarget(), 1, msg -> SlimeClient.LOG.info("Module test: {}", msg.getString()));
    }

    private static void cmd(Minecraft mc, String c) {
        mc.player.connection.sendCommand(c);
    }

    private static void on(Module m, boolean v) {
        m.setEnabled(v);
    }

    /** -Ppreviewtest: only the live previews in the settings of the modules that have one. */
    static final boolean PREVIEWS = Boolean.getBoolean("slimeclient.previewtest");

    private static void previews(Minecraft mc, int w) {
        Module[] mods = {ModuleManager.TOTEM, ModuleManager.TARGET, ModuleManager.ITEM_HIGHLIGHT, ModuleManager.AFTERIMAGES, ModuleManager.MOTION_BLUR,
                ModuleManager.SATURATION, ModuleManager.ASPECT_RATIO, ModuleManager.WORLD_CHANGER, ModuleManager.BETTER_ARMOR, ModuleManager.THEME, ModuleManager.LYRICS};
        if (w == 20) mc.gui.setScreen(new ClickGuiScreen());
        int i = (w - 30) / 16, k = (w - 30) % 16;
        if (w >= 30 && i < mods.length) {
            if (k == 0 && mc.gui.screen() instanceof ClickGuiScreen g) g.showSettings(mods[i]);
            if (k == 12) shot(mc, "preview_" + (i + 1) + "_" + mods[i].name.toLowerCase(java.util.Locale.ROOT).replace(' ', '_') + ".png");
        }
        if (w == 30 + mods.length * 16 + 4) mc.stop();
    }

    static void tick(Minecraft mc, int w) {
        if (mc.player == null) return;
        if (PREVIEWS) {
            previews(mc, w);
            return;
        }
        // keep chat and toasts out of the screenshots
        if (w % 5 == 0 && w < 470) {
            mc.gui.hud.getChat().clearMessages(false);
            mc.gui.toastManager().clear();
        }
        switch (w) {
            case 10 -> {
                cmd(mc, "gamemode survival");
                cmd(mc, "time set noon");
                cmd(mc, "tp @s ~ 180 ~");
                cmd(mc, "fill ~-12 179 ~-12 ~12 179 ~12 minecraft:grass_block");
                cmd(mc, "gamerule doDaylightCycle false");
                cmd(mc, "gamerule doMobSpawning false");
                cmd(mc, "difficulty easy");
                cmd(mc, "gamerule sendCommandFeedback false");
                cmd(mc, "gamerule announceAdvancements false");
            }
            case 20 -> {
                cmd(mc, "effect give @s minecraft:health_boost 600 6");
                cmd(mc, "effect give @s minecraft:absorption 600 2");
                cmd(mc, "item replace entity @s armor.head with minecraft:diamond_helmet[minecraft:enchantments={\"minecraft:protection\":4}]");
                cmd(mc, "item replace entity @s armor.chest with minecraft:iron_chestplate");
                cmd(mc, "item replace entity @s armor.legs with minecraft:leather_leggings[minecraft:dyed_color=11141290]");
                cmd(mc, "item replace entity @s armor.feet with minecraft:netherite_boots[minecraft:enchantments={\"minecraft:feather_falling\":4}]");
                cmd(mc, "item replace entity @s weapon.mainhand with minecraft:diamond_sword");
                cmd(mc, "item replace entity @s weapon.offhand with minecraft:totem_of_undying");
                on(ModuleManager.BETTER_HEARTS, true);
                on(ModuleManager.BETTER_ARMOR, true);
                ModuleManager.BETTER_HEARTS.healthText.set(true);
            }
            case 60 -> {
                cmd(mc, "effect give @s minecraft:instant_health 1 10");
                mc.player.setXRot(10);
                mc.gui.hud.getChat().clearMessages(false);
            }
            case 80 -> shot(mc, "mod_1_hearts_armor.png");
            case 82 -> {
                // a zombie to aim at, diamonds and food on the ground
                double yaw = Math.toRadians(mc.player.getYRot());
                double zx = mc.player.getX() - Math.sin(yaw) * 5.5, zz = mc.player.getZ() + Math.cos(yaw) * 5.5;
                cmd(mc, String.format(java.util.Locale.ROOT, "summon minecraft:husk %.2f %.2f %.2f {NoAI:1b,PersistenceRequired:1b}", zx, mc.player.getY(), zz));
                double ix = mc.player.getX() - Math.sin(yaw + 0.35) * 4.5, iz = mc.player.getZ() + Math.cos(yaw + 0.35) * 4.5;
                cmd(mc, String.format(java.util.Locale.ROOT, "summon minecraft:item %.2f %.2f %.2f {Item:{id:\"minecraft:diamond\",count:3},PickupDelay:32767}", ix, mc.player.getY() + 0.5, iz));
                double jx = mc.player.getX() - Math.sin(yaw - 0.6) * 3, jz = mc.player.getZ() + Math.cos(yaw - 0.6) * 3;
                cmd(mc, String.format(java.util.Locale.ROOT, "summon minecraft:item %.2f %.2f %.2f {Item:{id:\"minecraft:dirt\",count:1},PickupDelay:32767}", jx, mc.player.getY() + 0.5, jz));
                on(ModuleManager.TARGET, true);
                on(ModuleManager.ITEM_HIGHLIGHT, true);
            }
            case 90 -> mc.player.setXRot(8);
            case 120 -> shot(mc, "mod_2_target_items.png");
            case 122 -> {
                on(ModuleManager.AFTERIMAGES, true);
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                mc.player.setYRot(mc.player.getYRot() + 90);
                mc.options.keyUp.setDown(true);
                mc.options.keySprint.setDown(true);
            }
            case 140 -> shot(mc, "mod_3_afterimages.png");
            case 142 -> {
                mc.options.keyUp.setDown(false);
                mc.options.keySprint.setDown(false);
                on(ModuleManager.TOTEM, true);
                ModuleManager.TOTEM.color.rainbow = true;
                cmd(mc, "effect clear @s minecraft:health_boost");
                cmd(mc, "effect clear @s minecraft:absorption");
                cmd(mc, "damage @s 40 minecraft:generic");
            }
            case 146 -> shot(mc, "mod_4_totem.png");
            case 160 -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                on(ModuleManager.VIEW_MODEL, true);
                ModuleManager.VIEW_MODEL.mainX.set(0.2);
                ModuleManager.VIEW_MODEL.mainY.set(0.1);
                ModuleManager.VIEW_MODEL.mainRotY.set(30.0);
                ModuleManager.VIEW_MODEL.mainScale.set(0.7);
                cmd(mc, "item replace entity @s weapon.offhand with minecraft:shield");
            }
            case 175 -> shot(mc, "mod_5_view_model.png");
            case 177 -> {
                on(ModuleManager.ASPECT_RATIO, true);
                on(ModuleManager.SATURATION, true);
                ModuleManager.SATURATION.amount.set(190.0);
            }
            case 190 -> shot(mc, "mod_6_aspect_saturation.png");
            case 192 -> {
                on(ModuleManager.ASPECT_RATIO, false);
                on(ModuleManager.SATURATION, false);
                on(ModuleManager.MOTION_BLUR, true);
                ModuleManager.MOTION_BLUR.strength.set(9.0);
            }
            case 193, 194, 195, 196, 197, 198, 199, 200 -> mc.player.setYRot(mc.player.getYRot() + 9);
            case 201 -> shot(mc, "mod_7_motion_blur.png");
            case 205 -> {
                on(ModuleManager.MOTION_BLUR, false);
                ModuleManager.THEME.accent.set(0xFFFF4DD8);
                ModuleManager.THEME.background.set(0xFF140A1A);
                mc.gui.setScreen(new ClickGuiScreen());
            }
            case 215 -> {
                if (mc.gui.screen() instanceof ClickGuiScreen g) {
                    g.selectSide(2);
                    g.showSettings(ModuleManager.TARGET);
                    ModuleManager.TARGET.outlineColor.expanded = true;
                }
            }
            case 240 -> shot(mc, "mod_8_gui_colors.png");
            case 242 -> { if (mc.gui.screen() instanceof ClickGuiScreen g) g.showSettings(ModuleManager.ASPECT_RATIO); }
            case 262 -> shot(mc, "mod_9_gui_choice.png");
            case 270 -> {
                mc.gui.setScreen(null);
                ModuleManager.THEME.accent.set(0xFF7CFF6B);
                ModuleManager.THEME.background.set(0xFF0C100E);
                cmd(mc, "effect clear @s");
                cmd(mc, "fill ~-12 179 ~-7 ~-3 179 ~7 minecraft:water");
                cmd(mc, "fill ~-9 180 ~-6 ~-9 184 ~-5 minecraft:stone_bricks");
                cmd(mc, "fill ~-9 180 ~5 ~-9 184 ~6 minecraft:stone_bricks");
                cmd(mc, "setblock ~-9 185 ~-6 minecraft:glowstone");
                cmd(mc, "setblock ~-9 185 ~6 minecraft:glowstone");
                cmd(mc, "time set 12300");
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                mc.player.setYRot(90);
                mc.player.setXRot(6);
                on(ModuleManager.VIEW_MODEL, false);
            }
            case 290 -> shot(mc, "shader_0_off.png");
            case 292 -> on(ModuleManager.WORLD_CHANGER, true);
            case 310 -> shot(mc, "shader_1_sunset.png");
            case 312 -> {
                cmd(mc, "time set 6000");
                mc.player.setXRot(28);
            }
            case 330 -> shot(mc, "shader_2_noon_reflections.png");
            case 332 -> on(ModuleManager.WORLD_CHANGER, false);
            case 350 -> shot(mc, "shader_3_noon_off.png");
            case 352 -> {
                // made-up song for the test (no real lyrics)
                var t = new net.slimeclient.lyrics.MediaSession.Track("Slime Time", "Slime Client", 30000, "Spotify.exe");
                net.slimeclient.lyrics.Lyrics.put(t, "[00:00.00] Jumping through the emerald night\n[00:02.40] Every block is glowing bright\n[00:05.00] Slime on top and wings in sight\n[00:08.00] This is how we play tonight");
                on(ModuleManager.LYRICS, true);
                net.slimeclient.lyrics.MediaSession.fake(t, 3200);
                ModuleManager.LYRICS.position.set("Scattered Words");
                cmd(mc, "time set 13500");
                mc.player.setXRot(-4);
            }
            case 359 -> shot(mc, "lyrics_0_words_a.png");
            case 364 -> shot(mc, "lyrics_0_words_b.png");
            case 365 -> ModuleManager.LYRICS.position.set("Floating");
            case 366 -> shot(mc, "lyrics_1_floating.png");
            case 368 -> {
                ModuleManager.LYRICS.position.set("Above Head");
                ModuleManager.LYRICS.font.set("Uniform");
                ModuleManager.LYRICS.highlight.rainbow = true;
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            }
            case 384 -> shot(mc, "lyrics_2_above_head.png");
            case 386 -> {
                ModuleManager.LYRICS.position.set("HUD");
                mc.options.setCameraType(CameraType.FIRST_PERSON);
            }
            case 400 -> shot(mc, "lyrics_3_hud.png");
            case 402 -> {
                // afterimages as snapshots: copies left behind that stay put and fade
                on(ModuleManager.LYRICS, false);
                cmd(mc, "time set noon");
                on(ModuleManager.AFTERIMAGES, true);
                ModuleManager.AFTERIMAGES.mode.set("Snapshots");
                ModuleManager.AFTERIMAGES.every.set(0.3);
                ModuleManager.AFTERIMAGES.stay.set(1.2);
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                mc.player.setYRot(mc.player.getYRot() + 90);
                mc.player.setXRot(10);
                mc.options.keyUp.setDown(true);
                mc.options.keySprint.setDown(true);
            }
            case 430 -> shot(mc, "mod_10_afterimage_snapshots.png");
            case 432 -> {
                mc.options.keyUp.setDown(false);
                mc.options.keySprint.setDown(false);
                on(ModuleManager.AFTERIMAGES, false);
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                mc.gui.setScreen(new ClickGuiScreen());
            }
            case 440 -> { if (mc.gui.screen() instanceof ClickGuiScreen g) g.showSettings(ModuleManager.ITEM_HIGHLIGHT); }
            case 456 -> shot(mc, "mod_11_item_highlight_settings.png");
            case 458 -> mc.gui.setScreen(new net.slimeclient.gui.ItemPickerScreen(mc.gui.screen(), ModuleManager.ITEM_HIGHLIGHT.items));
            case 474 -> shot(mc, "mod_12_item_picker.png");
            case 476 -> {
                mc.gui.setScreen(null);
                net.slimeclient.net.Quests.completed(mc, "Win 5 Sword duels on Minemen", 600);
            }
            case 486 -> shot(mc, "mod_13_quest_toast.png");
            case 488 -> {
                mc.gui.setScreen(new ClickGuiScreen());
            }
            case 492 -> mc.gui.setScreen(new net.slimeclient.gui.SkinScreen(mc.gui.screen()));
            case 506 -> shot(mc, "mod_14_skins.png");
            case 508 -> {
                // what Apply does after the upload (the dev game has no real account to upload to)
                mc.gui.setScreen(null);
                var lib = net.slimeclient.cosmetic.SkinChanger.library();
                if (!lib.isEmpty()) {
                    net.slimeclient.cosmetic.SkinChanger.texture = net.slimeclient.cosmetic.SkinChanger.preview(lib.get(0));
                    net.slimeclient.cosmetic.SkinChanger.slim = lib.get(0).slim();
                }
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            }
            case 520 -> shot(mc, "mod_15_skin_applied.png");
            case 524 -> mc.stop();
            default -> {}
        }
    }
}
