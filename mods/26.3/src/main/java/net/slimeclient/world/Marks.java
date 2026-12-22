package net.slimeclient.world;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.slimeclient.games.Gfx;
import net.slimeclient.util.McCompat;

import java.util.Locale;

/** 2.43: a place in the world shown on the screen (party pings, found chests) – with an arrow at the edge when it is not in view. */
public final class Marks {
    private Marks() {}

    /** {x, y, 1 = in view / 0 = at the edge, angle of the arrow} for a point in the world. */
    public static float[] at(double x, double y, double z, int sw, int sh) {
        double[] cam = McCompat.camera();
        if (cam == null) return null;
        double yaw = Math.toRadians(cam[3]), pitch = Math.toRadians(cam[4]), dx = x - cam[0], dy = y - cam[1], dz = z - cam[2];
        double fx = -Math.sin(yaw) * Math.cos(pitch), fy = -Math.sin(pitch), fz = Math.cos(yaw) * Math.cos(pitch);
        double rx = -Math.cos(yaw), rz = -Math.sin(yaw), ux = -Math.sin(yaw) * Math.sin(pitch), uy = Math.cos(pitch), uz = Math.cos(yaw) * Math.sin(pitch);
        double front = dx * fx + dy * fy + dz * fz, side = dx * rx + dz * rz, up = dx * ux + dy * uy + dz * uz, tan = Math.tan(Math.toRadians(McCompat.fov()) / 2), aspect = sw / (double) sh;
        double nx = side / Math.max(0.05, Math.abs(front)) / (tan * aspect), ny = up / Math.max(0.05, Math.abs(front)) / tan;
        if (front > 0.1 && Math.abs(nx) < 0.94 && Math.abs(ny) < 0.9) return new float[]{(float) (sw / 2.0 * (1 + nx)), (float) (sh / 2.0 * (1 - ny)), 1, 0};
        double a = Math.atan2(-up, side), ex = Math.cos(a), ey = Math.sin(a), k = Math.min((sw / 2.0 - 26) / Math.max(1e-6, Math.abs(ex)), (sh / 2.0 - 30) / Math.max(1e-6, Math.abs(ey)));
        return new float[]{(float) (sw / 2.0 + ex * k), (float) (sh / 2.0 + ey * k), 0, (float) a};
    }

    /** A round mark with a sign in it, a label and the distance. {@code age} in seconds (it pops in), {@code a} = how visible. */
    public static void draw(GuiGraphicsExtractor ctx, double x, double y, double z, String sign, String label, int col, float age, float a, float size) {
        Minecraft mc = Minecraft.getInstance();
        int sw = ctx.guiWidth(), sh = ctx.guiHeight();
        float[] s = mc.player == null ? null : at(x, y, z, sw, sh);
        if (s == null || a <= 0.01f) return;
        float pop = age < 0.25f ? age / 0.25f * (1 + 0.5f * (1 - age / 0.25f)) : 1, r = 8.5f * size * pop, sx = s[0], sy = s[1];
        if (s[2] > 0) for (int i = 0; i < 2; i++) {
            float w = (age * 0.9f + i * 0.5f) % 1;
            if (age < 3) Gfx.ring(ctx, sx, sy, r + w * 16 * size, 1.2f, Gfx.alpha(col, (1 - w) * 0.7f * a));
        } else {
            // the arrow towards it
            for (int i = 0; i < 5; i++) Gfx.circle(ctx, sx + (float) Math.cos(s[3]) * (r + 2 + i * 1.6f), sy + (float) Math.sin(s[3]) * (r + 2 + i * 1.6f), (5 - i) * 0.7f, Gfx.alpha(col, a));
        }
        Gfx.glow(ctx, sx - r, sy - r, r * 2, r * 2, r, Gfx.alpha(col, 0.5f * a), 7);
        Gfx.circle(ctx, sx, sy, r, Gfx.alpha(col, a));
        Gfx.circle(ctx, sx, sy, r - 1.4f, Gfx.alpha(0xFF10160F, 0.9f * a));
        Gfx.center(ctx, sign, sx, sy - 4 * size * pop, Gfx.alpha(col, a), size * pop);
        double dist = Math.sqrt(mc.player.distanceToSqr(x, y, z));
        String d = dist < 1000 ? Math.round(dist) + "m" : String.format(Locale.ROOT, "%.1fkm", dist / 1000), t = label.isEmpty() ? d : label + "  " + d;
        float w = Gfx.width(t, 0.68f) + 9;
        Gfx.round(ctx, sx - w / 2, sy + r + 3, w, 10, 4, Gfx.alpha(0xB0101512, a));
        Gfx.center(ctx, t, sx, sy + r + 5.5f, Gfx.alpha(0xFFFFFFFF, a), 0.68f);
    }
}
