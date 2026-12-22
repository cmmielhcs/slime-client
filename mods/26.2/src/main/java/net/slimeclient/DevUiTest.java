package net.slimeclient;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.gamerules.GameRules;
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

    /** -Pworldtest: the Slime Worlds screen and the texture pack test world. */
    static final boolean WORLDS = Boolean.getBoolean("slimeclient.worldtest");

    private DevUiTest() {}

    private static int waitLog;

    static void register() {
        net.slimeclient.platform.Hooks.END_TICK.add(DevUiTest::tick);
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name, mc.gameRenderer.mainRenderTarget(), 1, msg -> SlimeClient.LOG.info("UI test: {}", msg.getString()));
    }

    private static void enable(String name) {
        Module m = ModuleManager.byName(name);
        if (m != null) m.setEnabled(true);
    }

    private static void tick(Minecraft mc) {
        if (ticks < 0) {
            // a test run must not stop at the pause menu when its window loses focus
            mc.options.pauseOnLostFocus = false;
            // skip past the first-launch accessibility screen to the Slime menu
            if (mc.gui.screen() instanceof net.minecraft.client.gui.screens.AccessibilityOnboardingScreen) {
                mc.options.onboardAccessibility = false;
                mc.gui.setScreen(new net.minecraft.client.gui.screens.TitleScreen());
            }
            if ((mc.gui.screen() instanceof net.slimeclient.gui.SlimeTitleScreen || mc.gui.screen() instanceof net.minecraft.client.gui.screens.TitleScreen || mc.gui.screen() instanceof net.slimeclient.gui.home.SlimeHomeScreen) && mc.gui.overlay() == null) ticks = 0;
            if (++waitLog % 200 == 0) SlimeClient.LOG.info("UI test: waiting for the title – screen={} overlay={}", mc.gui.screen() == null ? "none" : mc.gui.screen().getClass().getName(), mc.gui.overlay());
            return;
        }
        ticks++;
        if (DevMenuTest.ON && !DevMenuTest.titleDone && world < 0) {
            DevMenuTest.title(mc, ticks);
            if (DevMenuTest.titleDone) ticks = 62;
            return;
        }
        if (world < 0) {
            switch (ticks) {
                case 15 -> {
                    net.slimeclient.gui.SlimeTitleScreen.renderNanos = 0;
                    net.slimeclient.gui.SlimeTitleScreen.renderFrames = 0;
                }
                case 55 -> SlimeClient.LOG.info("UI test: title screen FPS = {}, CPU time per frame = {} ms", mc.getFps(),
                        String.format(java.util.Locale.ROOT, "%.2f", net.slimeclient.gui.SlimeTitleScreen.renderNanos / 1e6 / Math.max(1, net.slimeclient.gui.SlimeTitleScreen.renderFrames)));
                case 60 -> shot(mc, "uitest_0_title.png");
                case 61 -> { if (WORLDS) mc.gui.setScreen(new net.slimeclient.gui.SlimeWorldsScreen(mc.gui.screen())); }
                case 61 + 14 -> { if (WORLDS) shot(mc, "worlds_0_screen.png"); }
                case 77 -> {
                    SlimeNet.Account acc = new SlimeNet.Account();
                    acc.name = "Dev";
                    acc.rank = "plus";
                    acc.points = 900;
                    acc.owned.put("wings", Set.of("black", "cosmic", "black_mini", "chained", "seraph", "jagged", "devil", "nightshade"));
                    acc.owned.put("bandana", Set.of("molten", "horizon", "inferno", "halo"));
                    acc.owned.put("cape", Set.of("cosmic", "voidstorm", "singularity", "starfall"));
                    acc.owned.put("shield", Set.of("molten", "eventhorizon", "bonewarden", "thunderstrike"));
                    acc.owned.put("companion", Set.of("blackhole", "slime", "ember"));
                    acc.nametag = new net.slimeclient.cosmetic.NametagStyle("chromatic", "none", 0xFF7CFF6B, 0xFF3FA2FF, true, 1f);
                    SlimeNet.account = acc;
                    Cosmetics.cape = "singularity";
                    Cosmetics.wings = "devil";
                    Cosmetics.bandana = "horizon";
                    Cosmetics.shield = "eventhorizon";
                    Cosmetics.shieldBothSides = true;
                    Cosmetics.companion = "blackhole";
                    Cosmetics.invalidate();
                    if (WORLDS) {
                        net.slimeclient.world.SlimeWorlds.create(net.slimeclient.world.SlimeWorlds.Kind.PACK_TEST, 0, true, "Slime Pack Test (dev)");
                        return;
                    }
                    LevelSettings info = new LevelSettings("SlimeTest", GameType.CREATIVE, new LevelSettings.DifficultySettings(Difficulty.PEACEFUL, false, false), true, WorldDataConfiguration.DEFAULT);
                    mc.createWorldOpenFlows().createFreshLevel("SlimeTest", info, WorldOptions.DEMO_OPTIONS, WorldPresets::createNormalWorldDimensions, mc.gui.screen());
                }
                default -> {
                    if (ticks > 77 && mc.player != null && mc.level != null && mc.gui.screen() == null) world = 0;
                }
            }
            return;
        }
        world++;
        if (WORLDS) {
            switch (world) {
                case 90 -> { mc.player.setYRot(180); mc.player.setXRot(15); }
                case 100 -> shot(mc, "worlds_1_pack_test.png");
                case 102 -> mc.player.setYRot(0);
                case 112 -> shot(mc, "worlds_2_dummies.png");
                case 114 -> mc.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
                case 124 -> shot(mc, "worlds_3_kit.png");
                case 126 -> mc.gui.setScreen(new net.slimeclient.gui.ClickGuiScreen());
                case 140 -> shot(mc, "worlds_4_host_button.png");
                case 142 -> net.slimeclient.world.WorldHost.toggle(mc);
                case 150 -> shot(mc, "worlds_5_hosting.png");
                case 1400 -> mc.stop();
                default -> {}
            }
            return;
        }
        if (DevPlaceTest.ON) {
            DevPlaceTest.tick(mc, world);
            return;
        }
        if (DevBlurTest.ON) {
            DevBlurTest.tick(mc, world);
            return;
        }
        if (DevMenuTest.ON) {
            DevMenuTest.world(mc, world);
            return;
        }
        if (DevModuleTest.ON) {
            DevModuleTest.tick(mc, world);
            return;
        }
        if (DevFixTest.ON) {
            DevFixTest.tick(mc, world);
            return;
        }
        if (DevReplayTest.ON) {
            DevReplayTest.tick(mc, world);
            return;
        }
        if (DevToolsTest.ON) {
            DevToolsTest.tick(mc, world);
            return;
        }
        if (DevSortTest.ON) {
            DevSortTest.tick(mc, world);
            return;
        }
        if (DevDropTest.ON) {
            DevDropTest.tick(mc, world);
            return;
        }
        if (DevPhotoTest.ON) {
            DevPhotoTest.tick(mc, world);
            return;
        }
        if (DevEmoteTest.ON) {
            DevEmoteTest.tick(mc, world);
            return;
        }
        if (DevDuelTest.ON) {
            DevDuelTest.tick(mc, world);
            return;
        }
        if (DevSkyTest.ON) {
            DevSkyTest.tick(mc, world);
            return;
        }
        if (DevShulkerTest.ON) {
            DevShulkerTest.tick(mc, world);
            return;
        }
        if (DevPackTest.ON) {
            DevPackTest.tick(mc, world);
            return;
        }
        if (DevDeathTest.ON) {
            DevDeathTest.tick(mc, world);
            return;
        }
        if (DevGamesTest.ON) {
            DevGamesTest.tick(mc, world);
            return;
        }
        if (DevRewardsTest.ON) {
            DevRewardsTest.tick(mc, world);
            return;
        }
        if (DevClanTest.ON) {
            DevClanTest.tick(mc, world);
            return;
        }
        // keep hovering for the third-person shots (26.1 drops creative flight after the teleport)
        if (world > 52 && world < 272 && mc.player != null) {
            mc.player.getAbilities().flying = true;
            mc.player.setDeltaMovement(mc.player.getDeltaMovement().multiply(1, 0, 1));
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
            case 75 -> {
                mc.gui.hud.getChat().clearMessages(false);
                mc.gui.toastManager().clear();
            }
            case 80 -> {
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                mc.player.setYRot(mc.player.getYRot() + 35);
            }
            case 90 -> mc.player.connection.sendChat("Slime+ nametags in chat, gg");
            case 105 -> shot(mc, "uitest_18_chat.png");
            case 110 -> shot(mc, "uitest_5_back.png");
            case 112 -> mc.options.keyUp.setDown(true);
            case 140 -> shot(mc, "uitest_6_walking.png");
            case 142 -> mc.options.keyUp.setDown(false);
            case 170 -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            case 200 -> shot(mc, "uitest_7_front.png");
            case 202 -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                Cosmetics.wings = "nightshade"; Cosmetics.bandana = "halo"; Cosmetics.shield = "thunderstrike";
                Cosmetics.companion = "slime";
                Cosmetics.invalidate();
            }
            case 230 -> shot(mc, "uitest_8_hud.png");
            case 231 -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            case 245 -> shot(mc, "uitest_12_mini_wings.png");
            case 246 -> {
                Cosmetics.capeOnElytra = false; // elytra must now show the plain elytra texture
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
            case 272 -> mc.gui.setScreen(new ClickGuiScreen());
            case 300 -> shot(mc, "uitest_1_modules.png");
            case 302 -> { if (mc.gui.screen() instanceof ClickGuiScreen g) g.selectSide(4); }
            case 330 -> shot(mc, "uitest_2_wardrobe.png");
            case 332 -> { if (mc.gui.screen() instanceof ClickGuiScreen g) g.selectTab(Cosmetics.Type.WINGS); }
            case 360 -> shot(mc, "uitest_9_wings.png");
            case 362 -> { if (mc.gui.screen() instanceof ClickGuiScreen g) g.previewBuy(Cosmetics.Type.WINGS.find("molten")); }
            case 390 -> shot(mc, "uitest_10_buy.png");
            case 392 -> {
                // a player without Slime+ who bought two Item Shop nametags, wearing Echo with the Wave motion
                var acc = net.slimeclient.net.SlimeNet.account;
                acc.owned.put("tag", new java.util.HashSet<>(java.util.List.of("echo", "lava")));
                acc.owned.put("cape", new java.util.HashSet<>(java.util.List.of("oceanwaves")));
                acc.nametag = acc.nametagFx = new net.slimeclient.cosmetic.NametagStyle("echo", "wave", 0xFFFF4FD8, 0xFF3FA2FF, false, 1f);
                acc.shop = new java.util.HashMap<>();
                acc.shop.put("cape", new java.util.HashSet<>(java.util.List.of("oceanwaves", "matrixcode", "slime")));
                acc.shopResetsAt = System.currentTimeMillis() + 5 * 3600_000L;
                if (mc.gui.screen() instanceof ClickGuiScreen g) { g.previewBuy(null); g.selectSide(5); }
            }
            case 420 -> shot(mc, "uitest_13_nametag.png");
            case 422 -> { if (mc.gui.screen() instanceof ClickGuiScreen g) { g.selectSide(2); g.showSettings(ModuleManager.CROSSHAIR); } }
            case 450 -> shot(mc, "uitest_14_crosshair_settings.png");
            case 452 -> { if (mc.gui.screen() instanceof ClickGuiScreen g) g.showSettings(ModuleManager.POTIONS); }
            case 480 -> shot(mc, "uitest_15_potion_settings.png");
            case 482 -> mc.gui.setScreen(new HudEditorScreen());
            case 510 -> shot(mc, "uitest_4_hud_editor.png");
            case 512 -> {
                mc.gui.setScreen(new ClickGuiScreen());
                if (mc.gui.screen() instanceof ClickGuiScreen g) { g.selectSide(2); g.showSettings(ModuleManager.HIDE_ARMOR); }
            }
            case 540 -> shot(mc, "uitest_17_hide_armor_settings.png");
            case 542 -> {
                mc.gui.setScreen(new ClickGuiScreen());
                if (mc.gui.screen() instanceof ClickGuiScreen g) { g.selectSide(4); g.selectTab(Cosmetics.Type.COMPANION); }
            }
            case 570 -> shot(mc, "uitest_19_pets.png");
            case 572 -> { if (mc.gui.screen() instanceof ClickGuiScreen g) { g.selectSide(5); g.selectTab(Cosmetics.Type.CAPE); } }
            case 600 -> shot(mc, "uitest_20_shop.png");
            case 602 -> { if (mc.gui.screen() instanceof ClickGuiScreen g) { g.selectSide(4); g.selectTab(Cosmetics.Type.CAPE); } }
            case 630 -> shot(mc, "uitest_21_wardrobe_owned.png");
            case 632 -> { if (mc.gui.screen() instanceof ClickGuiScreen g) g.selectTab(Cosmetics.Type.WINGS); }
            case 660 -> shot(mc, "uitest_22_wardrobe_empty.png");
            case 662 -> { mc.gui.setScreen(null); mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT); }
            case 700 -> shot(mc, "uitest_23_nametag_world.png");
            case 710 -> mc.stop();
            default -> {}
        }
    }
}
