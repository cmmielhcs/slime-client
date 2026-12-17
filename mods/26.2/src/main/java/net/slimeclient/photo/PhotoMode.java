package net.slimeclient.photo;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.slimeclient.SlimeClient;
import net.slimeclient.util.McCompat;
import org.lwjgl.glfw.GLFW;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;

/**
 * Photo mode (2.25, key F6): the world stands still and the camera flies free – around your player, through the scene –
 * with its own field of view and tilt, no HUD, and a picture saved without the panel. Only in singleplayer (a world
 * nobody else is in): on a server a free camera would let you look through walls and around corners.
 */
public final class PhotoMode {
    private PhotoMode() {}

    public static boolean active;
    /** The camera: where it is, where it looks, how wide and how tilted. */
    public static double x, y, z;
    public static float yaw, pitch, roll, fov = 70;
    /** Blocks per second. */
    public static float speed = 4;
    public static boolean showPlayer = true, freeze = true;
    private static boolean wasFrozen, hudWasHidden;
    private static long lastFrame;

    /** Singleplayer only, and not while the world is open to LAN. */
    public static boolean allowed(Minecraft mc) {
        if (mc.player == null || mc.level == null || !mc.hasSingleplayerServer()) return false;
        IntegratedServer s = mc.getSingleplayerServer();
        return s != null && !s.isPublished();
    }

    public static void toggle(Minecraft mc) {
        if (active) stop(mc);
        else start(mc);
    }

    public static void start(Minecraft mc) {
        if (active || mc.player == null) return;
        if (!allowed(mc)) {
            McCompat.toast(2, "Photo mode", mc.hasSingleplayerServer() ? "Close your world to LAN first – photo mode is for worlds only you are in" : "Photo mode only works in singleplayer");
            return;
        }
        double[] cam = McCompat.camera();
        if (cam != null) {
            x = cam[0]; y = cam[1]; z = cam[2];
            yaw = (float) cam[3]; pitch = (float) cam[4];
        } else {
            x = mc.player.getX(); y = mc.player.getEyeY(); z = mc.player.getZ();
            yaw = mc.player.getYRot(); pitch = mc.player.getXRot();
        }
        roll = 0;
        fov = (float) McCompat.fov();
        hudWasHidden = hudHidden(mc);
        setHudHidden(mc, true);
        lastFrame = 0;
        active = true;
        setFrozen(mc, freeze, true);
        McCompat.setScreen(new PhotoScreen());
        SlimeClient.LOG.info("Photo mode on");
    }

    public static void stop(Minecraft mc) {
        if (!active) return;
        active = false;
        setHudHidden(mc, hudWasHidden);
        setFrozen(mc, false, false);
        if (McCompat.screen() instanceof PhotoScreen) McCompat.setScreen(null);
        SlimeClient.LOG.info("Photo mode off");
    }

    /** Stops the world (like /tick freeze) – {@code remember}: keep how it was, to give it back when photo mode ends. */
    public static void setFrozen(Minecraft mc, boolean on, boolean remember) {
        IntegratedServer s = mc.getSingleplayerServer();
        if (s == null) return;
        s.execute(() -> {
            if (remember) wasFrozen = s.tickRateManager().isFrozen();
            s.tickRateManager().setFrozen(on || (!active && wasFrozen));
        });
    }

    /** Every frame while photo mode is on: flies the camera with WASD, Space / Shift (Ctrl faster, Alt slower). */
    public static void frame() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            active = false;
            return;
        }
        // leaving the world or opening another screen (Esc menu, chat) ends photo mode
        if (!(McCompat.screen() instanceof PhotoScreen)) {
            stop(mc);
            return;
        }
        long now = System.nanoTime();
        float dt = lastFrame == 0 ? 0 : Math.min(0.1f, (now - lastFrame) / 1e9f);
        lastFrame = now;
        PhotoScreen ps = (PhotoScreen) McCompat.screen();
        if (ps.typing()) return;
        double f = (down(mc, GLFW.GLFW_KEY_W) ? 1 : 0) - (down(mc, GLFW.GLFW_KEY_S) ? 1 : 0);
        double s = (down(mc, GLFW.GLFW_KEY_D) ? 1 : 0) - (down(mc, GLFW.GLFW_KEY_A) ? 1 : 0);
        double u = (down(mc, GLFW.GLFW_KEY_SPACE) ? 1 : 0) - (down(mc, GLFW.GLFW_KEY_LEFT_SHIFT) ? 1 : 0);
        if (f == 0 && s == 0 && u == 0) return;
        float v = speed * dt * (down(mc, GLFW.GLFW_KEY_LEFT_CONTROL) ? 3 : 1) * (down(mc, GLFW.GLFW_KEY_LEFT_ALT) ? 0.25f : 1);
        double ry = Math.toRadians(yaw), rp = Math.toRadians(pitch);
        // forward follows where the camera looks (also up and down), sideways stays level
        double fx = -Math.sin(ry) * Math.cos(rp), fy = -Math.sin(rp), fz = Math.cos(ry) * Math.cos(rp);
        double sx = -Math.cos(ry), sz = -Math.sin(ry);
        double len = Math.sqrt(f * f + s * s + u * u);
        x += (fx * f + sx * s) / len * v;
        y += (fy * f + u) / len * v;
        z += (fz * f + sz * s) / len * v;
        // the camera stays near the player (a world you could not see from here is not loaded anyway)
        double dx = x - mc.player.getX(), dy = y - mc.player.getEyeY(), dz = z - mc.player.getZ(), d = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (d > MAX_DISTANCE) {
            x = mc.player.getX() + dx / d * MAX_DISTANCE;
            y = mc.player.getEyeY() + dy / d * MAX_DISTANCE;
            z = mc.player.getZ() + dz / d * MAX_DISTANCE;
        }
    }

    /** How far the camera may fly from the player, in blocks. */
    public static final double MAX_DISTANCE = 64;

    public static void look(double dx, double dy) {
        yaw += (float) dx * 0.25f;
        pitch = Math.max(-90, Math.min(90, pitch + (float) dy * 0.25f));
    }

    /** F1: the HUD (and your hand) hidden. */
    private static boolean hudHidden(Minecraft mc) {
        return mc.gui.hud.isHidden();
    }

    private static void setHudHidden(Minecraft mc, boolean on) {
        if (mc.gui.hud.isHidden() != on) mc.gui.hud.toggle();
    }

    private static boolean down(Minecraft mc, int key) {
        return InputConstants.isKeyDown(mc.getWindow(), key);
    }

    /** Saves the last frame (the panel was hidden for it) to screenshots/photo_<date>.png. */
    public static void save(Minecraft mc) {
        McCompat.grabFrame(img -> {
            try (img) {
                File dir = new File(mc.gameDirectory, "screenshots");
                dir.mkdirs();
                String name = "photo_" + new SimpleDateFormat("yyyy-MM-dd_HH.mm.ss").format(new Date());
                File out = new File(dir, name + ".png");
                for (int i = 1; out.exists(); i++) out = new File(dir, name + "_" + i + ".png");
                img.writeToFile(out);
                McCompat.toast(2, "Photo saved", out.getName());
            } catch (Exception e) {
                SlimeClient.LOG.warn("Could not save the photo", e);
                McCompat.toast(2, "Photo mode", "Could not save the photo");
            }
        });
    }
}
