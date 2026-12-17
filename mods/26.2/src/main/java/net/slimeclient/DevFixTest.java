package net.slimeclient;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.slimeclient.cosmetic.Cosmetics;
import net.slimeclient.gui.FriendWorldsScreen;
import net.slimeclient.gui.HudEditorScreen;
import net.slimeclient.module.HudModule;
import net.slimeclient.module.Module;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.net.FriendWorlds;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** -Pfixtest: the Ice Dragon wings and shield, Hit Color, resizing in the HUD editor, joining a friend's world in game. */
final class DevFixTest {
    static final boolean ON = Boolean.getBoolean("slimeclient.fixtest");
    private static HudModule hud;

    private DevFixTest() {}

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name, mc.gameRenderer.mainRenderTarget(), 1, msg -> SlimeClient.LOG.info("Fix test: {}", msg.getString()));
    }

    private static MouseButtonEvent at(double x, double y) {
        return new MouseButtonEvent(x, y, new MouseButtonInfo(0, 0));
    }

    private static void answer(Minecraft mc, String json) throws Exception {
        Path f = mc.gameDirectory.toPath().resolve("config/slimeclient-join.json");
        Files.createDirectories(f.getParent());
        Files.writeString(f, json);
    }

    private static long requestId() throws Exception {
        var f = FriendWorlds.class.getDeclaredField("requestId");
        f.setAccessible(true);
        return f.getLong(null);
    }

    static void tick(Minecraft mc, int w) {
        try {
            run(mc, w);
        } catch (Exception e) {
            SlimeClient.LOG.error("Fix test failed", e);
            mc.stop();
        }
    }

    /** SLIME_ARMORTEST=1: every aura and the Ice Dragon snow in front of a full iron armor set, seen from the front. */
    private static void armor(Minecraft mc, int w) {
        if (mc.player != null && w > 30) mc.player.setYBodyRot(mc.player.getYRot());
        if (mc.player != null && w % 4 == 0) mc.gui.hud.getChat().clearMessages(false);
        String[] auras = {"ice", "fallen", "phoenix", "matrix", "void", "gambler", "chosen", "knight"};
        if (w == 20) {
            var acc = new net.slimeclient.net.SlimeNet.Account();
            acc.name = "Dev";
            acc.rank = "plus";
            acc.owner = true;
            net.slimeclient.net.SlimeNet.account = acc;
            mc.options.fov().set(30);
            mc.player.connection.sendCommand("time set noon");
            for (String s : new String[]{"head helmet", "chest chestplate", "legs leggings", "feet boots"}) {
                mc.player.connection.sendCommand("item replace entity @s armor." + s.split(" ")[0] + " with minecraft:iron_" + s.split(" ")[1]);
            }
            mc.player.getAbilities().flying = false;
            mc.player.onUpdateAbilities();
            mc.player.connection.sendCommand("tp @s 0 180 0");
            mc.player.connection.sendCommand("fill -30 179 -30 30 179 30 minecraft:stone");
            ModuleManager.AFTERIMAGES.setEnabled(false);
            ModuleManager.MOTION_BLUR.setEnabled(false);
        }
        if (w >= 40 && (w - 40) % 40 == 0 && (w - 40) / 40 < auras.length) {
            Cosmetics.wings = "icedragon";
            Cosmetics.shield = "none";
            Cosmetics.bandana = "none";
            Cosmetics.cape = "none";
            Cosmetics.companion = "none";
            Cosmetics.aura = auras[(w - 40) / 40];
            Cosmetics.invalidate();
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            mc.player.setYRot(180);
            mc.player.setXRot(5);
        }
        if (w >= 40 && (w - 40) % 40 == 35 && (w - 40) / 40 < auras.length) shot(mc, "armor_" + auras[(w - 40) / 40] + ".png");
        if (w == 40 + 40 * auras.length + 10) mc.stop();
    }

    private static void run(Minecraft mc, int w) throws Exception {
        if (System.getenv("SLIME_ARMORTEST") != null) {
            armor(mc, w);
            return;
        }
        if (mc.player != null && w > 30 && w < 262) mc.player.setYBodyRot(mc.player.getYRot());
        if (mc.player != null && w >= 225 && w < 262) mc.player.hurtTime = 8;
        if (mc.player != null && w % 4 == 0) mc.gui.hud.getChat().clearMessages(false);
        switch (w) {
            case 20 -> {
                var acc = new net.slimeclient.net.SlimeNet.Account();
                acc.name = "Dev";
                acc.rank = "plus";
                acc.owner = true;
                net.slimeclient.net.SlimeNet.account = acc;
                mc.options.fov().set(30);
                mc.player.connection.sendCommand("time set noon");
                mc.player.connection.sendCommand("item replace entity @s weapon.mainhand with minecraft:shield");
                mc.player.getAbilities().flying = false;
                mc.player.onUpdateAbilities();
                mc.player.connection.sendCommand("tp @s 0 180 0");
                mc.player.connection.sendCommand("fill -30 179 -30 30 179 30 minecraft:grass_block");
                ModuleManager.AFTERIMAGES.setEnabled(false);
                ModuleManager.MOTION_BLUR.setEnabled(false);
            }
            case 40 -> {
                Cosmetics.wings = "icedragon";
                Cosmetics.shield = "dragonscale";
                Cosmetics.bandana = "none";
                Cosmetics.cape = "none";
                Cosmetics.aura = "none";
                Cosmetics.companion = "none";
                Cosmetics.invalidate();
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                mc.player.setYRot(180);
                mc.player.setXRot(5);
            }
            case 70 -> shot(mc, "fix_1_wings_back.png");
            case 72 -> {
                mc.player.setYRot(215);
                mc.options.keyUp.setDown(true);
            }
            case 100 -> shot(mc, "fix_2_wings_walking.png");
            case 102 -> {
                mc.options.keyUp.setDown(false);
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                mc.player.setYRot(180 - 50);
            }
            case 125 -> shot(mc, "fix_3_shield_held.png");
            case 127 -> mc.options.keyUse.setDown(true);
            case 150 -> shot(mc, "fix_4_shield_blocking.png");
            case 152 -> {
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                mc.player.setYRot(180 + 60);
            }
            case 175 -> shot(mc, "fix_5_shield_back_of_it.png");
            case 177 -> mc.options.setCameraType(CameraType.FIRST_PERSON);
            case 200 -> shot(mc, "fix_6_shield_first_person.png");
            case 202 -> {
                mc.options.keyUse.setDown(false);
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                mc.player.setYRot(180);
                Cosmetics.wings = "none";
                Cosmetics.shield = "none";
                Cosmetics.invalidate();
                mc.options.fov().set(70);
                ModuleManager.HIT_COLOR.setEnabled(true);
                ModuleManager.HIT_COLOR.color.set(0xB02060FF);
                ModuleManager.HIT_COLOR.off.set(false);
                ModuleManager.HIT_COLOR.armor.set(true);
                // armor on: "Armor Too" flashes it with the player
                mc.player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_HELMET));
                mc.player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_CHESTPLATE));
                mc.player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.LEGS, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_LEGGINGS));
            }
            case 230 -> shot(mc, "fix_7a_hit_armor.png");
            case 231 -> ModuleManager.HIT_COLOR.armor.set(false);
            case 233 -> shot(mc, "fix_7b_hit_armor_off.png");
            case 234 -> ModuleManager.HIT_COLOR.armor.set(true);
            case 235 -> shot(mc, "fix_7_hit_blue.png");
            case 237 -> ModuleManager.HIT_COLOR.off.set(true);
            case 245 -> shot(mc, "fix_8_hit_off.png");
            case 247 -> ModuleManager.HIT_COLOR.setEnabled(false);
            case 255 -> shot(mc, "fix_9_hit_red.png");
            case 262 -> {
                for (Module m : ModuleManager.MODULES) {
                    if (m instanceof HudModule h && (hud == null || h.isEnabled())) hud = h;
                }
                hud.setEnabled(true);
                hud.rx = 0.3f;
                hud.ry = 0.3f;
                hud.scale.set(1.0);
                mc.gui.setScreen(new HudEditorScreen());
            }
            case 280 -> shot(mc, "fix_10_hud_editor.png");
            case 282 -> {
                var s = mc.gui.screen();
                float x = hud.screenX(s.width), y = hud.screenY(s.height), bw = hud.width(), bh = hud.height();
                SlimeClient.LOG.info("Fix test: {} before drag: scale {} at {} {}", hud.name, hud.scale.get(), x, y);
                s.mouseClicked(at(x + bw + 2, y + bh + 2), false);
                s.mouseDragged(at(x + bw * 1.6 + 2, y + bh * 1.6 + 2), 0, 0);
                s.mouseReleased(at(x + bw * 1.6 + 2, y + bh * 1.6 + 2));
                SlimeClient.LOG.info("Fix test: bottom right corner: scale {} at {} {} (expected 1.6, same place)", hud.scale.get(), hud.screenX(s.width), hud.screenY(s.height));
                float right = hud.screenX(s.width) + hud.width() * hud.scale.f();
                s.mouseClicked(at(hud.screenX(s.width) - 2, hud.screenY(s.height) - 2), false);
                s.mouseDragged(at(right - hud.width() * 0.8, hud.screenY(s.height) + hud.height() * 0.8 * 0), 0, 0);
                s.mouseReleased(at(0, 0));
                SlimeClient.LOG.info("Fix test: top left corner: scale {}, right edge {} (expected {})", hud.scale.get(), hud.screenX(s.width) + hud.width() * hud.scale.f(), right);
            }
            case 295 -> shot(mc, "fix_11_hud_resized.png");
            case 297 -> {
                var f = FriendWorlds.class.getDeclaredField("worlds");
                f.setAccessible(true);
                f.set(null, List.of(new FriendWorlds.Entry("cmmielhcs", "0f6c1a2b-3d4e-4f5a-8b9c-0d1e2f3a4b5c", "Survival mit Freunden"),
                        new FriendWorlds.Entry("Steve", "1f6c1a2b-3d4e-4f5a-8b9c-0d1e2f3a4b5c", "Slime Flat Stone")));
                mc.gui.setScreen(new FriendWorldsScreen(null));
            }
            case 315 -> shot(mc, "fix_12_friends.png");
            case 317 -> FriendWorlds.join(mc, FriendWorlds.worlds().get(0));
            case 319 -> shot(mc, "fix_13_friends_joining.png");
            case 321 -> answer(mc, "{\"id\":" + requestId() + ",\"error\":\"That world is closed now.\"}");
            case 335 -> shot(mc, "fix_14_friends_error.png");
            case 337 -> FriendWorlds.join(mc, FriendWorlds.worlds().get(1));
            case 339 -> answer(mc, "{\"id\":1,\"port\":1}");
            case 345 -> SlimeClient.LOG.info("Fix test: an answer with another id is skipped: joining = {}", FriendWorlds.joining());
            case 347 -> answer(mc, "{\"id\":" + requestId() + ",\"port\":1}");
            case 400 -> {
                SlimeClient.LOG.info("Fix test: after connecting: level {}, screen {}", mc.level, mc.gui.screen());
                shot(mc, "fix_15_connected.png");
            }
            case 410 -> mc.stop();
            default -> {}
        }
    }
}