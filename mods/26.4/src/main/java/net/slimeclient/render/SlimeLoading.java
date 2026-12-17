package net.slimeclient.render;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.slimeclient.util.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.slimeclient.SlimeClient;

import java.io.InputStream;

/**
 * 2.38: the loading screen when Minecraft starts says SLIME CLIENT instead of Mojang Studios. The picture has the same
 * layout as Minecraft's (left half of the word on top, right half below), so the game draws it like its own logo, with
 * the progress bar underneath in Slime green on a dark green background.
 */
public final class SlimeLoading {
    private SlimeLoading() {}

    /** Background behind the logo. */
    public static final int BG = 0xFF10241A;
    /** Progress bar colour (the game keeps its own fade). */
    public static final int BAR = 0x7CFF6B;

    public static void register(TextureManager tm) {
        try (InputStream in = SlimeLoading.class.getResourceAsStream("/assets/slimeclient/textures/gui/loading_logo.png")) {
            if (in == null) return;
            NativeImage img = NativeImage.read(in);
            net.slimeclient.util.DynamicTexture.register(LoadingOverlay.MOJANG_STUDIOS_LOGO_LOCATION, new DynamicTexture(() -> "Slime Client logo", img));
        } catch (Exception e) {
            SlimeClient.LOG.warn("Slime loading logo: {}", e.toString());
        }
    }

    public static int bar(int vanilla) {
        return (vanilla & 0xFF000000) | BAR;
    }
}
