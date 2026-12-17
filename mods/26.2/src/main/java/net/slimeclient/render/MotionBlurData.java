package net.slimeclient.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.slimeclient.SlimeClient;
import net.slimeclient.util.McCompat;

/**
 * Clean Motion Blur: how far the picture moved on screen during a short "shutter" – from the camera turning, and in the
 * Speed type also from flying fast – written every frame into a tiny 3×1 texture that the post shader reads
 * (post effects have no uniforms that change per frame). The shader then smears only the current frame along that
 * line: no ghost images, and a perfectly sharp picture as soon as you stop turning.
 */
public final class MotionBlurData {
    private MotionBlurData() {}

    public static final Identifier ID = Identifier.fromNamespaceAndPath(SlimeClient.MOD_ID, "textures/effect/motion_data.png");
    // ^ the post chain looks a texture input "slimeclient:motion_data" up as textures/effect/<name>.png
    /** the encoded range: ±0.25 of the screen */
    private static final double RANGE = 0.25;

    private static DynamicTexture tex;
    private static double lastYaw, lastPitch, vx, vy, radial;
    private static long lastNs;
    private static boolean have;

    /** Registers the texture (before the post chain is first loaded, so the chain finds it). */
    public static void ensure() {
        if (tex != null) return;
        tex = new DynamicTexture(() -> "Slime motion blur", 3, 1, false);
        write(0, 0, 0);
        Minecraft.getInstance().getTextureManager().register(ID, tex);
    }

    /**
     * @param strength 1–10: how long the shutter stays open (5 ≈ 20 ms)
     * @param speed    also blur outward from the middle when moving fast (sprinting, elytra)
     */
    public static void update(double strength, boolean speed) {
        ensure();
        Minecraft mc = Minecraft.getInstance();
        if (net.slimeclient.DevBlurTest.ON) net.slimeclient.DevBlurTest.frame(mc);
        double[] c = McCompat.camera();
        long now = System.nanoTime();
        double tx = 0, ty = 0, tr = 0;
        double dt = have ? (now - lastNs) / 1e9 : 0;
        if (c != null && have && dt > 1e-4 && dt < 0.25) {
            double dyaw = wrap(c[3] - lastYaw), dpitch = c[4] - lastPitch;
            // a jump of the view (teleport, respawn, F5) is no motion
            if (Math.abs(dyaw) < 120 && Math.abs(dpitch) < 90) {
                double shutter = 0.004 * strength;
                double w = mc.getWindow().getWidth(), h = Math.max(1, mc.getWindow().getHeight());
                double tanY = Math.tan(Math.toRadians(McCompat.fov()) / 2), tanX = tanY * (w / h);
                double ax = clamp(Math.toRadians(dyaw / dt * shutter), 1.2), ap = clamp(Math.toRadians(dpitch / dt * shutter), 1.2);
                // turning right moves the picture left; looking down moves it up (texture y points up)
                tx = -Math.tan(ax) / (2 * tanX);
                ty = Math.tan(ap) / (2 * tanY);
            }
            if (speed && mc.player != null) {
                double bps = mc.player.getDeltaMovement().length() * 20; // blocks a second
                tr = Math.max(0, Math.min(1, (bps - 7) / 38)) * 0.05 * strength / 5;
            }
        }
        if (c != null) { lastYaw = c[3]; lastPitch = c[4]; have = true; } else have = false;
        lastNs = now;
        // a little smoothing so single uneven frames do not flicker
        double k = Math.min(1, Math.max(dt, 0.001) * 40);
        vx += (tx - vx) * k;
        vy += (ty - vy) * k;
        radial += (tr - radial) * Math.min(1, Math.max(dt, 0.001) * 6);
        double len = Math.hypot(vx, vy);
        if (len > 0.15) { vx *= 0.15 / len; vy *= 0.15 / len; }
        write(vx, vy, radial);
    }

    private static double wrap(double d) {
        d %= 360;
        if (d >= 180) d -= 360;
        if (d < -180) d += 360;
        return d;
    }

    private static double clamp(double v, double m) {
        return Math.max(-m, Math.min(m, v));
    }

    private static int u16(double v) {
        return (int) Math.round((Math.max(-1, Math.min(1, v / RANGE)) * 0.5 + 0.5) * 65535);
    }

    /** one value per pixel as (high, low, high, opaque): the same whichever way round the red and blue channels end up */
    private static void write(double x, double y, double r) {
        px(0, u16(x));
        px(1, u16(y));
        px(2, u16(r));
        tex.upload();
    }

    private static void px(int x, int v) {
        int hi = v >> 8, lo = v & 255;
        tex.getPixels().setPixel(x, 0, (255 << 24) | (hi << 16) | (lo << 8) | hi);
    }
}
