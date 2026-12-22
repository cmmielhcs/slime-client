package net.slimeclient;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;

/** Dev-only: a full size screenshot into run/screenshots. */
final class DevShots {
    private DevShots() {}

    static void grab(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name, mc.gameRenderer.mainRenderTarget(), 1, msg -> SlimeClient.LOG.info("Shot: {}", msg.getString()));
    }
}
