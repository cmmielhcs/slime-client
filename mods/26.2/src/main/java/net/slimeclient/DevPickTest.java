package net.slimeclient;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.slimeclient.gui.PackMixerScreen;
import net.slimeclient.gui.PackPickScreen;
import net.slimeclient.packmix.PackBrowser;
import net.slimeclient.packmix.PackMixer;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

/**
 * Dev-only (gradlew runClient -Ppicktest): Custom Pick against the real Modrinth / CurseForge – Gapples, the yellow
 * colour filter, Swords; then a real online pick built into "Slime Mix" and the editor showing it. Screenshots, then quits.
 */
final class DevPickTest {
    private static int ticks = -1;

    private DevPickTest() {
    }

    static void register() {
        net.slimeclient.platform.Hooks.END_TICK.add(DevPickTest::tick);
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name, mc.gameRenderer.mainRenderTarget(), 1, msg -> SlimeClient.LOG.info("Pick test: {}", msg.getString()));
    }

    private static void set(Object o, String field, Object v) throws Exception {
        var f = o.getClass().getDeclaredField(field);
        f.setAccessible(true);
        f.set(o, v);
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
                    PackMixer.load();
                    PackMixer.choice.clear();
                    PackMixer.save();
                    PackMixerScreen.open(mc.gui.screen());
                }
                case 40 -> shot(mc, "picktest_0_mixer.png");
                case 45 -> PackPickScreen.open(mc.gui.screen());
                case 700 -> {
                    SlimeClient.LOG.info("Pick test: {} packs listed, {} still to check, {} Modrinth / {} CurseForge online", PackBrowser.packs().size(), PackBrowser.pending(), PackBrowser.mrTotal, PackBrowser.cfTotal);
                    shot(mc, "picktest_1_gapples.png");
                }
                case 702 -> set(mc.gui.screen(), "colour", 2);
                case 760 -> shot(mc, "picktest_2_yellow.png");
                case 762 -> {
                    set(mc.gui.screen(), "colour", -1);
                    set(mc.gui.screen(), "cat", 0);
                    set(mc.gui.screen(), "group", 0);
                }
                case 900 -> shot(mc, "picktest_3_swords.png");
                case 902 -> {
                    set(mc.gui.screen(), "cat", 4);
                    set(mc.gui.screen(), "group", 0);
                }
                case 1000 -> shot(mc, "picktest_4_crosshair.png");
                case 1002 -> {
                    set(mc.gui.screen(), "cat", 2);
                    set(mc.gui.screen(), "group", 0);
                    set(mc.gui.screen(), "animatedOnly", true);
                }
                case 1080 -> shot(mc, "picktest_6_animated_a.png");
                case 1084 -> {
                    shot(mc, "picktest_7_animated_b.png");
                    for (PackBrowser.Pack p : PackBrowser.packs()) {
                        if (!p.has.contains("golden_apple")) continue;
                        PackBrowser.Thumb t = PackBrowser.thumb(p, "golden_apple");
                        if (!t.animated) continue;
                        var tx = PackBrowser.Thumb.class.getDeclaredField("texs");
                        var tk = PackBrowser.Thumb.class.getDeclaredField("ticks");
                        tx.setAccessible(true);
                        tk.setAccessible(true);
                        Object[] texs = (Object[]) tx.get(t);
                        int[] ticks = (int[]) tk.get(t);
                        SlimeClient.LOG.info("Pick test: animated {}: {} frames, ticks {}", p.title, texs == null ? -1 : texs.length, ticks == null ? "-" : java.util.Arrays.toString(ticks));
                    }
                }
                case 1086 -> {
                    PackBrowser.Pack p = PackBrowser.packs().stream().filter(x -> x.has.contains("golden_apple")).findFirst().orElse(null);
                    SlimeClient.LOG.info("Pick test: picking gapples from {}", p == null ? "nothing" : p.title + " " + p.url);
                    if (p != null) {
                        PackMixer.online.put(p.key(), p.online());
                        PackMixer.choice.put("golden_apple", p.key());
                        PackMixer.choice.put("enchanted_golden_apple", p.key());
                        PackMixer.save();
                        PackMixer.changed = true;
                    }
                    mc.gui.screen().onClose();
                }
                case 1180 -> {
                    shot(mc, "picktest_5_mixer_picked.png");
                    int n = PackMixer.build();
                    Path out = PackMixer.packsDir().resolve(PackMixer.FOLDER);
                    try (Stream<Path> w = Files.walk(out)) {
                        SlimeClient.LOG.info("Pick test: built {} items: {}", n, w.filter(Files::isRegularFile).map(x -> out.relativize(x).toString().replace('\\', '/')).sorted().toList());
                    }
                }
                case 1182 -> {
                    PackMixer.savePreset("Test Gapples");
                    set(mc.gui.screen(), "presetsOpen", true);
                    set(mc.gui.screen(), "presetList", PackMixer.presets());
                    set(mc.gui.screen(), "current", "Test Gapples");
                }
                case 1200 -> {
                    shot(mc, "picktest_8_presets.png");
                    Path zip = PackMixer.export("Test Gapples");
                    try (var z = new java.util.zip.ZipFile(zip.toFile())) {
                        SlimeClient.LOG.info("Pick test: exported {} with {}", zip, z.stream().map(java.util.zip.ZipEntry::getName).sorted().toList());
                    }
                    Files.delete(zip);
                    PackMixer.choice.clear();
                    int n = PackMixer.loadPreset("Test Gapples");
                    SlimeClient.LOG.info("Pick test: preset loaded back: {} picks {}", n, PackMixer.choice);
                    PackMixer.deletePreset("Test Gapples");
                }
                case 1210 -> {
                    PackMixer.choice.clear();
                    PackMixer.save();
                    mc.stop();
                }
                default -> {
                }
            }
        } catch (Throwable t) {
            SlimeClient.LOG.error("Pick test failed at tick {}", ticks, t);
            mc.stop();
        }
    }
}
