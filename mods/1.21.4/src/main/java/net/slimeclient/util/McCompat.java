package net.slimeclient.util;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;

/**
 * The few Minecraft calls the 2.18 features need that are named differently from version to version (tools/patch-220.py
 * writes this file for each one). Everything else in those features is the same code everywhere.
 */
public final class McCompat {
    private McCompat() {}

    private static final SystemToast.SystemToastId[] TOASTS = {
            net.slimeclient.util.SlimeToast.mark(new SystemToast.SystemToastId(6100L)), net.slimeclient.util.SlimeToast.mark(new SystemToast.SystemToastId(6101L)), net.slimeclient.util.SlimeToast.mark(new SystemToast.SystemToastId(6102L)),
            net.slimeclient.util.SlimeToast.mark(new SystemToast.SystemToastId(6103L))};

    public static Screen screen() {
        Minecraft mc = Minecraft.getInstance();
        return mc.screen;
    }

    public static void setScreen(Screen s) {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(s);
    }

    /** A toast at the top right; {@code slot} 0–3 keeps different kinds from replacing each other. */
    public static void toast(int slot, String title, String body) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> SystemToast.addOrUpdate(mc.getToastManager(), TOASTS[Math.floorMod(slot, TOASTS.length)],
                Component.literal(title), Component.literal(body)));
    }

    /** A line in your chat (only you see it). */
    public static void chat(String text) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            if (mc.player == null) return;
            Component msg = Component.literal(text);
            mc.player.displayClientMessage(msg, false);
        });
    }

    public static String playerName() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player == null ? "" : mc.player.getGameProfile().getName();
    }

    /** The last rendered frame (the consumer owns the image and must close it). */
    public static void grabFrame(Consumer<NativeImage> out) {
        Minecraft mc = Minecraft.getInstance();
        out.accept(Screenshot.takeScreenshot(mc.getMainRenderTarget()));
    }

    /** The field of view setting in degrees. */
    /** The camera this frame: x, y, z, yaw, pitch (in third person it is behind / in front of the player), or null before the first frame. */
    public static double[] camera() {
        Minecraft mc = Minecraft.getInstance();
        try {
            var cam = mc.gameRenderer.getMainCamera();
            var p = cam.getPosition();
            if (p == null || (p.x == 0 && p.y == 0 && p.z == 0)) return null;
            return new double[]{p.x, p.y, p.z, cam.getYRot(), cam.getXRot()};
        } catch (Throwable t) {
            return null;
        }
    }

    public static double fov() {
        Minecraft mc = Minecraft.getInstance();
        return mc.options.fov().get();
    }
}
