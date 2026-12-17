package net.slimeclient;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.slimeclient.cosmetic.Cosmetics;
import net.slimeclient.gui.ClickGuiScreen;
import net.slimeclient.gui.HudEditorScreen;
import net.slimeclient.module.Module;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.net.SlimeNet;

import java.util.Set;

/**
 * Dev-only (-Dslimeclient.uitest=true): screenshots the title screen, creates a test world, shows the
 * cosmetics from behind / in front, the HUD and the wardrobe shop, then quits.
 */
final class DevUiTest {
    private static int ticks = -1, world = -1;

    private DevUiTest() {}

    static void register() {
        net.slimeclient.platform.Hooks.END_TICK.add(DevUiTest::tick);
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name, mc.getMainRenderTarget(), msg -> SlimeClient.LOG.info("UI test: {}", msg.getString()));
    }

    private static void enable(String name) {
        Module m = ModuleManager.byName(name);
        if (m != null) m.setEnabled(true);
    }

    private static void tick(Minecraft mc) {
        if (ticks < 0) {
            // skip past the first-launch accessibility screen to the Slime menu
            if (mc.screen instanceof net.minecraft.client.gui.screens.AccessibilityOnboardingScreen) {
                mc.options.onboardAccessibility = false;
                mc.setScreen(new net.minecraft.client.gui.screens.TitleScreen());
            }
            if (mc.screen instanceof net.slimeclient.gui.SlimeTitleScreen && mc.getOverlay() == null) ticks = 0;
            return;
        }
        ticks++;
        if (world < 0) {
            switch (ticks) {
                case 15 -> {
                    net.slimeclient.gui.SlimeTitleScreen.renderNanos = 0;
                    net.slimeclient.gui.SlimeTitleScreen.renderFrames = 0;
                }
                case 55 -> SlimeClient.LOG.info("UI test: title screen FPS = {}, CPU time per frame = {} ms", mc.getFps(),
                        String.format(java.util.Locale.ROOT, "%.2f", net.slimeclient.gui.SlimeTitleScreen.renderNanos / 1e6 / Math.max(1, net.slimeclient.gui.SlimeTitleScreen.renderFrames)));
                case 60 -> shot(mc, "uitest_0_title.png");
                case 62 -> {
                    SlimeNet.Account acc = new SlimeNet.Account();
                    acc.name = "Dev";
                    acc.rank = "plus";
                    acc.points = 900;
                    acc.owned.put("wings", Set.of("black", "cosmic", "black_mini", "chained", "seraph", "jagged", "devil", "nightshade", "matrixwings", "aces"));
                    acc.owned.put("bandana", Set.of("molten", "horizon", "inferno", "halo", "pokerchip"));
                    acc.owned.put("cape", Set.of("cosmic", "voidstorm", "singularity", "starfall", "roulette"));
                    acc.owned.put("shield", Set.of("molten", "eventhorizon", "bonewarden", "thunderstrike", "luckywheel"));
                    acc.owned.put("companion", Set.of("blackhole", "slime", "ember", "slots", "matrixgem"));
                    acc.nametag = new net.slimeclient.cosmetic.NametagStyle("chromatic", "none", 0xFF7CFF6B, 0xFF3FA2FF, true, 1f);
                    SlimeNet.account = acc;
                    Cosmetics.cape = "singularity";
                    Cosmetics.wings = "devil";
                    Cosmetics.bandana = "horizon";
                    Cosmetics.shield = "eventhorizon";
                    Cosmetics.shieldBothSides = true;
                    Cosmetics.companion = "blackhole";
                    Cosmetics.invalidate();
                    LevelSettings info = new LevelSettings("SlimeTest", GameType.CREATIVE, false, Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT);
                    mc.createWorldOpenFlows().createFreshLevel("SlimeTest", info, WorldOptions.DEMO_OPTIONS, WorldPresets::createNormalWorldDimensions, mc.screen);
                }
                default -> {
                    if (ticks > 62 && mc.player != null && mc.level != null && mc.screen == null) world = 0;
                }
            }
            return;
        }
        world++;
        if (DevShulkerTest.ON) {
            DevShulkerTest.tick(mc, world);
            return;
        }
        if (DevDeathTest.ON) {
            DevDeathTest.tick(mc, world);
            return;
        }
        switch (world) {
            case 30 -> {
                mc.player.connection.sendCommand("time set noon");
                mc.player.connection.sendCommand("effect give @s minecraft:speed 120 1");
                mc.player.connection.sendCommand("effect give @s minecraft:strength 45 0");
                mc.player.connection.sendCommand("effect give @s minecraft:regeneration 30 2");
                mc.player.connection.sendCommand("effect give @s minecraft:slowness 8 0");
                for (String n : new String[]{"Potion Effects", "Direction", "Speed", "Show Own Nametag", "Custom Crosshair", "Memory", "Armor Status"}) enable(n);
                mc.player.connection.sendCommand("item replace entity @s armor.chest with minecraft:diamond_chestplate");
                mc.player.connection.sendCommand("item replace entity @s armor.head with minecraft:iron_helmet");
                mc.player.connection.sendCommand("item replace entity @s armor.feet with minecraft:golden_boots");
                mc.player.connection.sendCommand("item replace entity @s weapon.offhand with minecraft:shield");
                mc.player.setXRot(15);
            }
            case 50 -> {
                mc.player.getAbilities().flying = true;
                mc.player.onUpdateAbilities();
                mc.player.connection.sendCommand("tp @s 0 140 0");
            }
            case 74 -> net.slimeclient.cosmetic.DevilFeathers.forceEmit = true; // shed feathers while hovering, so the back shots show them
            case 75 -> {
                mc.gui.getChat().clearMessages(false);
                mc.getToasts().clear();
            }
            case 80 -> {
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                mc.player.setYRot(mc.player.getYRot() + 35);
            }
            case 90 -> mc.player.connection.sendChat("Slime+ nametags in chat, gg");
            case 105 -> shot(mc, "uitest_18_chat.png");
            case 110 -> shot(mc, "uitest_5_back.png");
            case 112 -> {
                // hover in place (flying forward ends up inside terrain): forceEmit makes the wings shed feathers anyway
                mc.player.setSprinting(true);
            }
            case 113, 120, 128, 136 -> mc.player.setSprinting(true);
            case 140 -> shot(mc, "uitest_6_walking.png");
            case 116 -> shot(mc, "uitest_5b_back_chains.png"); // chains swing: compare with uitest_5_back
            case 141 -> net.slimeclient.cosmetic.DevilFeathers.forceEmit = false;
            case 142 -> {
                mc.options.keyUp.setDown(false);
                mc.player.setYRot(mc.player.getYRot() + 70); // from the side the wings show their thickness and curve
            }
            case 160 -> shot(mc, "uitest_20_wings_side.png");
            case 162 -> mc.player.setYRot(mc.player.getYRot() - 70);
            case 163 -> {
                // high up against the bright sky: the black feathers the ULTRA wings shed
                mc.player.connection.sendCommand("tp @s 0 220 0");
                net.slimeclient.cosmetic.DevilFeathers.forceEmit = true;
            }
            case 168 -> shot(mc, "uitest_21_feathers.png");
            case 169 -> net.slimeclient.cosmetic.DevilFeathers.forceEmit = false;
            case 170 -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            case 200 -> shot(mc, "uitest_7_front.png");
            case 202 -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                Cosmetics.wings = "aces";
                Cosmetics.bandana = "pokerchip";
                Cosmetics.shield = "luckywheel";
                Cosmetics.cape = "roulette";
                Cosmetics.companion = "slots";
                Cosmetics.invalidate();
                Cosmetics.invalidate();
            }
            case 215 -> { // a simulated kill: the slot machine hits the jackpot (reels, lever, coins) and goes ka-ching
                net.slimeclient.cosmetic.CompanionModel.slotSpinAt = System.currentTimeMillis();
                net.slimeclient.cosmetic.KachingSound.play(0.4f);
            }
            case 230 -> shot(mc, "uitest_8_hud.png");
            // both shaped mythic shields raised in first person: the edges must stay smooth up close
            case 232 -> mc.options.keyUse.setDown(true);
            case 236 -> shot(mc, "uitest_22_shield_bones.png");
            case 237 -> { Cosmetics.shield = "thunderstrike"; Cosmetics.invalidate(); }
            case 240 -> shot(mc, "uitest_23_shield_thunder.png");
            case 241 -> mc.options.keyUse.setDown(false);
            case 242 -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            case 245 -> shot(mc, "uitest_12_mini_wings.png");
            case 246 -> {
                Cosmetics.capeOnElytra = true; // the elytra shows the (animated) cape in the vanilla elytra shape
                Cosmetics.cape = "starfall";
                Cosmetics.companion = "ember";
                Cosmetics.invalidate();
                mc.player.connection.sendCommand("item replace entity @s armor.chest with minecraft:elytra");
                mc.player.setYRot(mc.player.getYRot() + 50);
            }
            case 262 -> shot(mc, "uitest_11_elytra.png");
            case 263 -> {
                mc.player.connection.sendCommand("item replace entity @s armor.chest with minecraft:diamond_chestplate");
                // Hide Armor: helmet + chestplate hidden on yourself, boots stay
                ModuleManager.HIDE_ARMOR.chestplate.set(true);
                ModuleManager.HIDE_ARMOR.setEnabled(true);
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            }
            case 270 -> shot(mc, "uitest_16_hide_armor.png");
            case 271 -> {
                ModuleManager.HIDE_ARMOR.setEnabled(false);
                mc.options.setCameraType(CameraType.FIRST_PERSON);
            }
            case 272 -> mc.setScreen(new ClickGuiScreen());
            case 300 -> shot(mc, "uitest_1_modules.png");
            case 302 -> { if (mc.screen instanceof ClickGuiScreen g) g.selectSide(4); }
            case 330 -> shot(mc, "uitest_2_wardrobe.png");
            case 332 -> { if (mc.screen instanceof ClickGuiScreen g) g.selectTab(Cosmetics.Type.WINGS); }
            case 360 -> shot(mc, "uitest_9_wings.png");
            case 362 -> { if (mc.screen instanceof ClickGuiScreen g) g.previewBuy(Cosmetics.Type.WINGS.find("molten")); }
            case 390 -> shot(mc, "uitest_10_buy.png");
            case 392 -> { if (mc.screen instanceof ClickGuiScreen g) { g.previewBuy(null); g.selectSide(5); } }
            case 420 -> shot(mc, "uitest_13_nametag.png");
            case 422 -> { if (mc.screen instanceof ClickGuiScreen g) { g.selectSide(2); g.showSettings(ModuleManager.CROSSHAIR); } }
            case 450 -> shot(mc, "uitest_14_crosshair_settings.png");
            case 452 -> { if (mc.screen instanceof ClickGuiScreen g) g.showSettings(ModuleManager.POTIONS); }
            case 480 -> shot(mc, "uitest_15_potion_settings.png");
            case 482 -> mc.setScreen(new HudEditorScreen());
            case 510 -> shot(mc, "uitest_4_hud_editor.png");
            case 512 -> {
                mc.setScreen(new ClickGuiScreen());
                if (mc.screen instanceof ClickGuiScreen g) { g.selectSide(2); g.showSettings(ModuleManager.HIDE_ARMOR); }
            }
            case 540 -> shot(mc, "uitest_17_hide_armor_settings.png");
            case 542 -> {
                mc.setScreen(new ClickGuiScreen());
                if (mc.screen instanceof ClickGuiScreen g) { g.selectSide(4); g.selectTab(Cosmetics.Type.COMPANION); }
            }
            case 570 -> shot(mc, "uitest_19_pets.png");
            case 580 -> mc.stop();
            default -> {}
        }
    }
}
