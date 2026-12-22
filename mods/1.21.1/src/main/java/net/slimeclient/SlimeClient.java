package net.slimeclient;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.slimeclient.config.ConfigManager;
import net.slimeclient.cosmetic.CosmeticFeatureRenderer;
import net.slimeclient.cosmetic.Cosmetics;
import net.slimeclient.gui.ClickGuiScreen;
import net.slimeclient.gui.HudEditorScreen;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.net.SlimeNet;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class SlimeClient {
    public static final String MOD_ID = "slimeclient";
    public static final String NAME = "Slime Client";
    /** The Slime Client version – passed in by the launcher; the mod's own version when started without it. */
    public static final String VERSION = System.getProperty("slimeclient.version", "1.6.0");
    public static final Logger LOG = LoggerFactory.getLogger(NAME);

    public static KeyMapping menuKey;
    public static KeyMapping zoomKey;
    public static KeyMapping freelookKey;

    /** Called once by the loader entry (fabric.FabricEntry / fml.FmlEntry). */
    public static void init() {
        menuKey = net.slimeclient.platform.Platform.key(new KeyMapping(
                "key.slimeclient.menu", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, "category.slimeclient"));
        zoomKey = net.slimeclient.platform.Platform.key(new KeyMapping(
                "key.slimeclient.zoom", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_C, "category.slimeclient"));
        freelookKey = net.slimeclient.platform.Platform.key(new KeyMapping(
                "key.slimeclient.freelook", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_LEFT_ALT, "category.slimeclient"));

        ModuleManager.init();
        Cosmetics.load();
        ConfigManager.load();
        SlimeNet.init();
        net.slimeclient.cosmetic.DeathFxRenderer.register();


        net.slimeclient.platform.Hooks.ATTACK.add((player, target) -> {
            if (player == Minecraft.getInstance().player) {
                if (ModuleManager.REACH.isEnabled()) ModuleManager.REACH.onAttack(target);
                if (ModuleManager.COMBO.isEnabled()) ModuleManager.COMBO.onAttack(target);
                lastHit = new java.lang.ref.WeakReference<>(target);
                lastHitAt = System.currentTimeMillis();
            }
            });

        net.slimeclient.platform.Hooks.DISCONNECT.add(() -> SlimeNet.clearWorld());

        net.slimeclient.platform.Hooks.END_TICK.add(client -> {
            applyDefaultsOnce(client);
            while (menuKey.consumeClick()) {
                if (client.screen == null) client.setScreen(new ClickGuiScreen());
            }
            ModuleManager.tick(client);
            SlimeNet.tick(client);
            net.slimeclient.cosmetic.ChatNames.refresh(client);
            checkKill(client);
            net.slimeclient.cosmetic.DeathFxRenderer.tick(client);
            net.slimeclient.net.TournamentFeed.tick(); // 2.42
            reportActivity(client);
        });

        net.slimeclient.platform.Hooks.HUD.add((ctx, tickCounter) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.options.hideGui || mc.screen instanceof HudEditorScreen) return;
            ModuleManager.renderHud(ctx, false);
            net.slimeclient.gui.TournamentShow.draw(ctx, mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight()); // 2.42
        });

        net.slimeclient.platform.Hooks.STOPPING.add(client -> {
            ModuleManager.shutdown();
            ConfigManager.save();
            Cosmetics.save();
        });

        if (Boolean.getBoolean("slimeclient.uitest")) DevUiTest.register();
        if (Boolean.getBoolean("slimeclient.tourtest")) DevTourTest.register(); // 2.42 dev: -Ptourtest
        if (Boolean.getBoolean("slimeclient.audit")) {
            org.spongepowered.asm.mixin.MixinEnvironment.getCurrentEnvironment().audit();
        }
        LOG.info("{} {} loaded – press Right Shift in-game to open the menu.", NAME, VERSION);
    }

    private static java.lang.ref.WeakReference<net.minecraft.world.entity.Entity> lastHit = new java.lang.ref.WeakReference<>(null);
    private static long lastHitAt;

    /**
     * A kill = something you hit in the last 5 seconds dies. With the Slot Machine pet equipped it hits the
     * jackpot: the reels spin, coins spray out and it goes ka-ching.
     */
    private static void checkKill(Minecraft client) {
        net.minecraft.world.entity.Entity e = lastHit.get();
        if (e == null || client.player == null) return;
        if (System.currentTimeMillis() - lastHitAt > 5000) { lastHit.clear(); return; }
        if (!(e instanceof net.minecraft.world.entity.LivingEntity le) || !(le.isDeadOrDying() || le.getHealth() <= 0)) return;
        lastHit.clear();
        net.slimeclient.cosmetic.Cosmetics.Look look = Cosmetics.lookFor(client.player.getUUID());
        if (look == null || look.companion() == null || !"slots".equals(look.companion().kind())) return;
        net.slimeclient.cosmetic.CompanionModel.slotSpinAt = System.currentTimeMillis();
        net.slimeclient.cosmetic.KachingSound.play(client.options.getSoundSourceVolume(net.minecraft.sounds.SoundSource.MASTER));
    }

    private static String activity = "";

    /**
     * Tells the launcher what the player is doing (it reads the game log and shows it as the Discord
     * status): "menu", "singleplayer" or "server:<address>".
     */
    private static void reportActivity(Minecraft client) {
        String now;
        if (client.level == null) now = "menu";
        else if (client.isLocalServer()) now = "singleplayer";
        else now = "server:" + (client.getCurrentServer() != null ? client.getCurrentServer().ip : "?");
        if (!now.equals(activity)) {
            activity = now;
            LOG.info("[SlimeRPC] {}", now);
        }
    }

    /** First run with Slime Client: menu music off and view bobbing off. Players can turn them back on. */
    private static void applyDefaultsOnce(Minecraft client) {
        if (ConfigManager.defaultsApplied || client.options == null) return;
        ConfigManager.defaultsApplied = true;
        client.options.getSoundSourceOptionInstance(SoundSource.MUSIC).set(0.0);
        client.options.bobView().set(false);
        client.options.save();
        ConfigManager.save();
    }
}
