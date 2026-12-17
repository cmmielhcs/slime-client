package net.slimeclient;

import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.MinecraftClient;
import net.slimeclient.config.ConfigManager;
import net.slimeclient.cosmetic.Capes;
import net.slimeclient.gui.ClickGuiScreen;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.util.ClickTracker;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.input.Keyboard;

/** Slime Client for Minecraft 1.8.9 (Legacy Fabric): the HUD and PvP modules, the Slime menu and Slime capes. */
public class SlimeClient implements ClientModInitializer {
    public static final String MOD_ID = "slimeclient";
    public static final String NAME = "Slime Client";
    /** The Slime Client version – passed in by the launcher; the mod's own version when started without it. */
    public static final String VERSION = System.getProperty("slimeclient.version", "1.6.0");
    public static final Logger LOG = LogManager.getLogger(NAME);

    private static boolean menuKeyDown;
    private static boolean loaded;

    @Override
    public void onInitializeClient() {
        ModuleManager.init();
        LOG.info("{} {} loaded (Minecraft 1.8.9) – press Right Shift in-game to open the menu.", NAME, VERSION);
    }

    /** First tick: the client exists now, so the config and capes (which need its folder) can load. */
    private static void lateLoad() {
        if (loaded) return;
        loaded = true;
        ConfigManager.load();
        Capes.load();
        ModuleManager.THEME.apply();
    }

    public static void tick() {
        lateLoad();
        ModuleManager.tick();
        Capes.tick();
    }

    /** Every frame in game, before the HUD: clicks, the menu key and the modules' frame hooks. */
    public static void frame() {
        lateLoad();
        MinecraftClient mc = MinecraftClient.getInstance();
        ClickTracker.frame();
        boolean down = Keyboard.isKeyDown(Keyboard.KEY_RSHIFT);
        if (down && !menuKeyDown && mc.currentScreen == null) mc.setScreen(new ClickGuiScreen());
        menuKeyDown = down;
        ModuleManager.frame();
    }
}
