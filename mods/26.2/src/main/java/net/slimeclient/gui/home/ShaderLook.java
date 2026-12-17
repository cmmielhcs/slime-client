package net.slimeclient.gui.home;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import static net.slimeclient.util.Render2D.*;

/**
 * 2.38: light over the menu scene so it looks like a shader is on – a warm colour grade, a soft sun bloom with slow
 * light rays, glowing motes drifting through the air and a vignette. Sunset scenes get orange light, the rest a warm
 * daylight. Everything is a few tinted quads of the pre-blurred glow texture, so it costs next to nothing.
 */
public final class ShaderLook {
    private ShaderLook() {}

    private static final int MOTES = 46;

    private static boolean sunset(String id) {
        return id.equals("beach") || id.equals("savanna_village") || id.equals("desert_village");
    }

    /** {@code px/py}: the mouse parallax (−0.5..0.5), so the light layers slide a little against the scene. */
    public static void draw(GuiGraphicsExtractor ctx, int width, int height, float t, float px, float py) {
        boolean dusk = sunset(HomeScenes.current());
        int sun = dusk ? 0xFFFFA860 : 0xFFFFE6B8;
        int ray = dusk ? 0xFFFFC890 : 0xFFFFF4DC;

        // colour grade: warm light from above, cool deep shadows at the bottom
        ctx.fillGradient(0, 0, width, height / 2, alpha(sun, dusk ? 0.16f : 0.10f), 0x00000000);
        ctx.fillGradient(0, height / 2, width, height, 0x00000000, dusk ? 0x302A1030 : 0x28101A30);

        // the sun: a big soft bloom up in the sky (behind the top edge), breathing slowly
        float sx = width * (dusk ? 0.30f : 0.74f) - px * width * 0.03f, sy = -height * 0.06f - py * height * 0.03f;
        float breathe = 1 + 0.04f * (float) Math.sin(t * 0.7f);
        float big = width * 0.95f * breathe;
        tinted(ctx, GLOW, sx - big / 2, sy - big / 2, big, big, 0, 0, 64, 64, 64, 64, alpha(sun, dusk ? 0.55f : 0.42f));
        float core = width * 0.32f * breathe;
        tinted(ctx, GLOW, sx - core / 2, sy - core / 2, core, core, 0, 0, 64, 64, 64, 64, alpha(0xFFFFFFFF, 0.38f));

        // light rays fanning down from the sun, slowly swaying
        var m = ctx.pose();
        for (int i = 0; i < 6; i++) {
            float ang = (float) Math.toRadians((dusk ? 18 : -18) + (i - 2.5f) * 13 + Math.sin(t * 0.13f + i * 1.7f) * 4);
            float len = height * (1.25f + 0.25f * (float) Math.sin(i * 2.3f));
            float wid = width * (0.05f + 0.03f * (float) Math.abs(Math.sin(i * 1.9f)));
            float a = 0.10f + 0.06f * (float) Math.sin(t * 0.4f + i * 1.3f);
            m.pushMatrix();
            m.translate(sx, sy);
            m.rotate(ang);
            // the glow texture's middle column, stretched long: bright along the centre line, fading to the sides
            tinted(ctx, GLOW, -wid / 2, 0, wid, len, 0, 24, 64, 16, 64, 64, alpha(ray, Math.max(0, a)));
            m.popMatrix();
        }

        // motes: little glowing specks drifting up through the light
        for (int i = 0; i < MOTES; i++) {
            float seed = i * 12.9898f;
            float fx = frac((float) Math.sin(seed) * 43758.545f);
            float fy = frac((float) Math.sin(seed * 1.7f) * 24634.634f);
            float speed = 0.012f + 0.02f * frac(fx * 7.1f);
            float y = 1.05f - frac(fy + t * speed);
            float x = fx + 0.015f * (float) Math.sin(t * 0.6f + i);
            float near = frac(fx * 3.3f + fy); // near ones are bigger and move more with the mouse
            float mx = x * width - px * width * 0.04f * near, my = y * height - py * height * 0.04f * near;
            float r = 1.2f + 3.4f * near * near;
            float tw = 0.5f + 0.5f * (float) Math.sin(t * (1.2f + near) + i * 2.1f);
            float edge = Math.min(1, Math.min(y, 1.05f - y) * 8);
            float a = (0.25f + 0.55f * tw) * edge * (0.4f + 0.6f * near);
            tinted(ctx, GLOW, mx - r * 2, my - r * 2, r * 4, r * 4, 0, 0, 64, 64, 64, 64, alpha(ray, a * 0.6f));
            tinted(ctx, GLOW, mx - r * 0.7f, my - r * 0.7f, r * 1.4f, r * 1.4f, 0, 0, 64, 64, 64, 64, alpha(0xFFFFFFFF, a));
        }

        // vignette: darker sides and corners pull the eye to the middle
        float side = width * 0.16f;
        m.pushMatrix();
        m.translate(0, height);
        m.rotate((float) Math.toRadians(-90));
        ctx.fillGradient(0, 0, height, Math.round(side), 0x55000000, 0x00000000);
        m.popMatrix();
        m.pushMatrix();
        m.translate(width, 0);
        m.rotate((float) Math.toRadians(90));
        ctx.fillGradient(0, 0, height, Math.round(side), 0x55000000, 0x00000000);
        m.popMatrix();
    }

    private static float frac(float v) {
        return v - (float) Math.floor(v);
    }
}
