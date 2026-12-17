package net.slimeclient;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.slimeclient.gui.ClickGuiScreen;
import net.slimeclient.gui.PackMixerScreen;
import net.slimeclient.net.SlimeNet;
import net.slimeclient.packmix.PackMixer;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Dev-only (-Dslimeclient.mixtest=true, gradlew runClient -Pmixtest): two made-up resource packs, the Pack Mixer screen,
 * a few picks built into "Slime Mix", the Slime menu's sidebar – screenshots of each, then quits.
 */
final class DevMixTest {
    private static int ticks = -1;
    private static int[] oldTheme;

    private DevMixTest() {
    }

    static void register() {
        net.slimeclient.platform.Hooks.END_TICK.add(DevMixTest::tick);
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name, mc.gameRenderer.mainRenderTarget(), 1, msg -> SlimeClient.LOG.info("Mix test: {}", msg.getString()));
    }

    private static byte[] png(int rgb, boolean stripe) throws Exception {
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            boolean inside = Math.abs(x - y) < 4 || stripe && (x + y) % 5 == 0;
            img.setRGB(x, y, inside ? 0xFF000000 | rgb : 0);
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }

    private static void makePacks(Minecraft mc) throws Exception {
        Path dir = mc.gameDirectory.toPath().resolve("resourcepacks");
        Files.createDirectories(dir);
        String meta = "{\"pack\":{\"pack_format\":46,\"supported_formats\":[46,1000],\"min_format\":46,\"max_format\":1000,\"description\":\"test\"}}";
        // a zip: red sword, apple, bow (with its pulling frames)
        try (ZipOutputStream z = new ZipOutputStream(Files.newOutputStream(dir.resolve("Test Red.zip")))) {
            z.putNextEntry(new ZipEntry("pack.mcmeta"));
            z.write(meta.getBytes(StandardCharsets.UTF_8));
            for (String item : new String[] {"diamond_sword", "apple", "bow", "bow_pulling_0", "bow_pulling_1"}) {
                z.putNextEntry(new ZipEntry("assets/minecraft/textures/item/" + item + ".png"));
                z.write(png(0xE83030, item.startsWith("bow")));
            }
            // effects, partly under old 1.8 names (enchanted_item_glint, textures/items/apple_golden)
            for (String f : new String[] {"textures/particle/critical_hit.png", "textures/misc/enchanted_item_glint.png", "textures/items/apple_golden.png", "textures/gui/sprites/hud/hotbar.png"}) {
                z.putNextEntry(new ZipEntry("assets/minecraft/" + f));
                z.write(png(0xF0C020, true));
            }
        }
        // a folder: blue sword, a stick whose model points to a texture of its own
        Path blue = dir.resolve("Test Blue");
        Files.createDirectories(blue.resolve("assets/minecraft/textures/item/custom"));
        Files.createDirectories(blue.resolve("assets/minecraft/models/item"));
        Files.writeString(blue.resolve("pack.mcmeta"), meta);
        Files.write(blue.resolve("assets/minecraft/textures/item/diamond_sword.png"), png(0x3070F0, false));
        Files.write(blue.resolve("assets/minecraft/textures/item/custom/stick_glow.png"), png(0x30F0E0, true));
        Files.writeString(blue.resolve("assets/minecraft/models/item/stick.json"), "{\"parent\":\"minecraft:item/handheld\",\"textures\":{\"layer0\":\"minecraft:item/custom/stick_glow\"}}");
        // only out-in-the-world looks: the placed End Crystal (1.8 path) and obsidian (1.8 "blocks" folder)
        Files.createDirectories(blue.resolve("assets/minecraft/textures/entity/endercrystal"));
        Files.createDirectories(blue.resolve("assets/minecraft/textures/blocks"));
        Files.write(blue.resolve("assets/minecraft/textures/entity/endercrystal/endercrystal.png"), png(0x3070F0, true));
        Files.write(blue.resolve("assets/minecraft/textures/blocks/obsidian.png"), png(0x9030F0, true));
    }

    private static void tick(Minecraft mc) {
        if (ticks < 0) {
            mc.options.pauseOnLostFocus = false;
            if (mc.gui.screen() instanceof net.minecraft.client.gui.screens.AccessibilityOnboardingScreen) {
                mc.options.onboardAccessibility = false;
                mc.gui.setScreen(new net.minecraft.client.gui.screens.TitleScreen());
            }
            if (mc.gui.screen() instanceof net.slimeclient.gui.SlimeTitleScreen && mc.gui.overlay() == null) ticks = 0;
            return;
        }
        ticks++;
        try {
            switch (ticks) {
                case 10 -> {
                    SlimeNet.Account acc = new SlimeNet.Account();
                    acc.name = "Dev";
                    acc.rank = "plus";
                    acc.points = 900;
                    SlimeNet.account = acc;
                    makePacks(mc);
                    PackMixer.choice.clear();
                }
                case 12 -> {
                    // a purple theme on a dark blue background: the title screen must show these, no green
                    var th = net.slimeclient.module.ModuleManager.THEME;
                    oldTheme = new int[] {th.accent.argb(), th.background.argb(), th.isEnabled() ? 1 : 0};
                    th.setEnabledSilently(true);
                    th.accent.set(0xFFB06CFF);
                    th.background.set(0xFF0E0A1C);
                    th.apply();
                }
                case 16 -> shot(mc, "mixtest_0_title.png");
                case 18 -> {
                    var th = net.slimeclient.module.ModuleManager.THEME;
                    th.accent.set(oldTheme[0]);
                    th.background.set(oldTheme[1]);
                    th.setEnabledSilently(oldTheme[2] == 1);
                    th.apply();
                }
                case 20 -> PackMixerScreen.open(mc.gui.screen());
                case 60 -> {
                    SlimeClient.LOG.info("Mix test: {} packs, {} items: {}", PackMixer.sources().size(), PackMixer.items().size(), PackMixer.items().keySet());
                    shot(mc, "mixtest_1_screen.png");
                }
                case 61 -> {
                    PackMixer.choice.put("diamond_sword", "Test Blue");
                    PackMixer.choice.put("apple", "Test Red.zip");
                    PackMixer.choice.put("bow", "Test Red.zip");
                    PackMixer.choice.put("stick", "Test Blue");
                    PackMixer.choice.put("fx:crit", "Test Red.zip");
                    PackMixer.choice.put("fx:glint", "Test Red.zip");
                    PackMixer.choice.put("golden_apple", "Test Red.zip");
                    PackMixer.choice.put("end_crystal", "Test Blue");
                    PackMixer.choice.put("obsidian", "Test Blue");
                    PackMixer.save();
                    int n = PackMixer.build();
                    Path out = PackMixer.packsDir().resolve(PackMixer.FOLDER);
                    try (Stream<Path> w = Files.walk(out)) {
                        SlimeClient.LOG.info("Mix test: built {} items: {}", n, w.filter(Files::isRegularFile).map(p -> out.relativize(p).toString().replace('\\', '/')).sorted().toList());
                    }
                    PackMixer.activate(true);
                }
                case 160 -> {
                    SlimeClient.LOG.info("Mix test: active = {}, packs = {}", PackMixer.active(), mc.options.resourcePacks);
                    for (String t : new String[] {"textures/entity/end_crystal/end_crystal.png", "textures/block/obsidian.png", "textures/misc/enchanted_glint_item.png", "textures/item/diamond_sword.png"}) {
                        var r = mc.getResourceManager().getResource(net.minecraft.resources.Identifier.withDefaultNamespace(t));
                        SlimeClient.LOG.info("Mix test: game loads {} from {}", t, r.map(x -> x.sourcePackId()).orElse("nowhere"));
                    }
                    mc.gui.setScreen(new ClickGuiScreen());
                }
                case 185 -> shot(mc, "mixtest_2_menu.png");
                case 186 -> PackMixerScreen.open(mc.gui.screen());
                case 220 -> shot(mc, "mixtest_3_mixed.png");
                case 230 -> {
                    PackMixer.activate(false);
                    PackMixer.choice.clear();
                    PackMixer.save();
                }
                case 300 -> {
                    SlimeClient.LOG.info("Mix test: after off, packs = {}", mc.options.resourcePacks);
                    mc.stop();
                }
                default -> {
                }
            }
        } catch (Throwable t) {
            SlimeClient.LOG.error("Mix test failed at tick {}", ticks, t);
            mc.stop();
        }
    }
}
