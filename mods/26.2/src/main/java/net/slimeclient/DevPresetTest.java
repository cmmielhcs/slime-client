package net.slimeclient;

import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.slimeclient.config.ModulePresets;
import net.slimeclient.gui.ModulePresetsScreen;
import net.slimeclient.gui.PackPickScreen;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.packmix.PackBrowser;

/**
 * Dev-only (gradlew runClient -Ppresettest): Module Presets – the list, apply PvP, codes with and without settings,
 * My Presets, a pasted code; then Custom Pick: World → Sounds, Worn armor, GUI → Font and Swords. Screenshots, then quits.
 */
final class DevPresetTest {
    private static int ticks = -1;
    private static JsonObject before;

    private DevPresetTest() {
    }

    static void register() {
        net.slimeclient.platform.Hooks.END_TICK.add(DevPresetTest::tick);
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name, mc.gameRenderer.mainRenderTarget(), 1, msg -> SlimeClient.LOG.info("Preset test: {}", msg.getString()));
    }

    private static Object field(Object o, Class<?> c, String name) throws Exception {
        var f = c.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(o);
    }

    private static void set(Object o, Class<?> c, String name, Object v) throws Exception {
        var f = c.getDeclaredField(name);
        f.setAccessible(true);
        f.set(o, v);
    }

    private static void call(Object o, String name) throws Exception {
        var m = o.getClass().getDeclaredMethod(name);
        m.setAccessible(true);
        m.invoke(o);
    }

    private static boolean on(String n) {
        return ModuleManager.byName(n) != null && ModuleManager.byName(n).isEnabled();
    }

    private static void tick(Minecraft mc) {
        if (ticks < 0) {
            mc.options.pauseOnLostFocus = false;
            if (mc.gui.screen() instanceof net.minecraft.client.gui.screens.AccessibilityOnboardingScreen) {
                mc.options.onboardAccessibility = false;
                mc.gui.setScreen(new net.minecraft.client.gui.screens.TitleScreen());
            }
            if ((mc.gui.screen() instanceof net.slimeclient.gui.SlimeTitleScreen || mc.gui.screen() instanceof net.minecraft.client.gui.screens.TitleScreen || mc.gui.screen() instanceof net.slimeclient.gui.home.SlimeHomeScreen) && mc.gui.overlay() == null) ticks = 0;
            return;
        }
        ticks++;
        try {
            switch (ticks) {
                case 10 -> {
                    before = ModulePresets.snapshot(true);
                    set(null, ModulePresetsScreen.class, "mineTab", false);
                    ModulePresetsScreen.open(mc.gui.screen());
                }
                case 60 -> shot(mc, "presettest_0_list.png");
                case 62 -> {
                    ModulePresets.Preset pvp = ModulePresets.official().stream().filter(p -> p.name.equals("PvP")).findFirst().orElseThrow();
                    var m = ModulePresetsScreen.class.getDeclaredMethod("apply", ModulePresets.Preset.class, JsonObject.class);
                    m.setAccessible(true);
                    m.invoke(mc.gui.screen(), pvp, pvp.data);
                    SlimeClient.LOG.info("Preset test: PvP applied: Keystrokes {} CPS {} ItemPhysics {} active {}", on("Keystrokes"), on("CPS"), on("Item Physics"), ModulePresets.active(pvp.data));
                }
                case 80 -> shot(mc, "presettest_1_pvp.png");
                case 82 -> {
                    String all = ModulePresets.encode("Mine", ModulePresets.snapshot(true));
                    String mods = ModulePresets.encode("Mine", ModulePresets.modulesOnly(ModulePresets.snapshot(false)));
                    ModulePresets.Preset a = ModulePresets.decode(all), b = ModulePresets.decode(mods);
                    SlimeClient.LOG.info("Preset test: code with settings {} chars, settings {} count {}; modules only {} chars, settings {} count {}; now on {}",
                            all.length(), a.hasSettings(), a.count(), mods.length(), b.hasSettings(), b.count(), ModulePresets.countOn(ModulePresets.snapshot(false)));
                    SlimeClient.LOG.info("Preset test: junk code -> {}", ModulePresets.decode("hello SLIME-!!!"));
                    ModulePresets.addMine("Test PvP", ModulePresets.snapshot(true));
                    set(null, ModulePresetsScreen.class, "mineTab", true);
                    mc.keyboardHandler.setClipboard(mods);
                    call(mc.gui.screen(), "pasteCode");
                }
                case 120 -> shot(mc, "presettest_2_paste.png");
                case 122 -> {
                    set(mc.gui.screen(), ModulePresetsScreen.class, "pasted", null);
                    set(mc.gui.screen(), ModulePresetsScreen.class, "codeFor", ModulePresets.mine().get(0).id);
                }
                case 150 -> shot(mc, "presettest_3_mine.png");
                case 152 -> {
                    ModulePresets.mine().removeIf(p -> p.name.equals("Test PvP"));
                    ModulePresets.saveMine();
                    ModulePresets.apply(before, false);
                    SlimeClient.LOG.info("Preset test: back to before: Keystrokes {} Item Physics {}", on("Keystrokes"), on("Item Physics"));
                    PackPickScreen.open(mc.gui.screen());
                }
                case 154 -> {
                    set(mc.gui.screen(), PackPickScreen.class, "cat", 6);
                    set(mc.gui.screen(), PackPickScreen.class, "group", 9);
                }
                case 700 -> {
                    int withSounds = 0;
                    for (PackBrowser.Pack p : PackBrowser.packs()) {
                        PackBrowser.Thumb t = PackBrowser.thumb(p, "fx:sounds");
                        if (t != null && t.sounds != null && !t.sounds.isEmpty()) withSounds++;
                    }
                    SlimeClient.LOG.info("Preset test: {} packs listed, {} with sounds", PackBrowser.packs().size(), withSounds);
                    shot(mc, "presettest_4_sounds.png");
                }
                case 702 -> set(mc.gui.screen(), PackPickScreen.class, "group", 8);
                case 900 -> shot(mc, "presettest_5_armor.png");
                case 902 -> {
                    set(mc.gui.screen(), PackPickScreen.class, "cat", 5);
                    set(mc.gui.screen(), PackPickScreen.class, "group", 1);
                }
                case 1100 -> shot(mc, "presettest_6_font.png");
                case 1102 -> {
                    set(mc.gui.screen(), PackPickScreen.class, "cat", 0);
                    set(mc.gui.screen(), PackPickScreen.class, "group", 0);
                }
                case 1300 -> shot(mc, "presettest_7_swords.png");
                case 1310 -> mc.stop();
                default -> {
                }
            }
        } catch (Throwable t) {
            SlimeClient.LOG.error("Preset test failed at tick {}", ticks, t);
            mc.stop();
        }
    }
}
