package net.slimeclient.cosmetic;

import net.minecraft.resources.ResourceLocation;
import net.slimeclient.SlimeClient;

/**
 * The Slime+ badge's shine: textures/badge/plus_shine.png holds 16 frames of 32x32 (frame 0 plain, 1-15 a white band
 * sweeping across). Every CYCLE ms the band runs over the badge once, in SWEEP ms. Made by tools/patch-badge-shine.py.
 */
public final class BadgeShine {
    public static final ResourceLocation TEX = ResourceLocation.fromNamespaceAndPath(SlimeClient.MOD_ID, "textures/badge/plus_shine.png");
    public static final int FRAMES = 16;
    private static final long CYCLE = 4600, SWEEP = 750;

    private BadgeShine() {
    }

    /** The frame to show now (0 = no shine). */
    public static int frame() {
        long t = System.currentTimeMillis() % CYCLE;
        if (t >= SWEEP) return 0;
        return Math.min(FRAMES - 1, 1 + (int) (t * (FRAMES - 1) / SWEEP));
    }

    /** The frame's v range in the strip, {v0, v1}. */
    public static float[] v() {
        int f = frame();
        return new float[] {f / (float) FRAMES, (f + 1) / (float) FRAMES};
    }
}
