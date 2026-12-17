package net.slimeclient.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.slimeclient.SlimeClient;

import static net.slimeclient.util.Render2D.*;

/** 2.20: the pause menu shows in its bottom left corner that the game runs Slime Client. */
public final class PauseMark {
    private static final ResourceLocation ICON = ResourceLocation.fromNamespaceAndPath(SlimeClient.MOD_ID, "icon.png");

    private PauseMark() {}

    public static void draw(GuiGraphics ctx, int screenH) {
        String title = "SLIME CLIENT", ver = "v" + SlimeClient.VERSION;
        float ts = 0.9f, vs = 0.62f;
        float tw = width(title) * ts, vw = width(ver) * vs;
        float w = 6 + 18 + 6 + Math.max(tw, vw) + 9, h = 26;
        float x = 6, y = screenH - h - 6;
        // a slow breath of the accent around the card
        float pulse = 0.5f + 0.5f * (float) Math.sin((System.currentTimeMillis() % 3000L) / 3000.0 * Math.PI * 2);
        glow(ctx, x, y, w, h, 8, alpha(ACCENT, 0.25f + 0.2f * pulse), 6);
        roundRect(ctx, x, y, w, h, 8, alpha(BG, 0.86f));
        roundOutline(ctx, x, y, w, h, 8, 1, alpha(ACCENT, 0.35f + 0.15f * pulse));
        texture(ctx, ICON, x + 5, y + 4, 18, 18, 0, 0, 128, 128, 128, 128, 1);
        text(ctx, title, x + 29, y + 5, ACCENT, ts, true);
        text(ctx, ver, x + 29, y + 15.5f, SUBTEXT, vs, false);
    }

    private static float width(String s) {
        return net.minecraft.client.Minecraft.getInstance().font.width(s);
    }
}
