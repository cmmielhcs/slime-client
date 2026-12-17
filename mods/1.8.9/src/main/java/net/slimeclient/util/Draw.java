package net.slimeclient.util;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawableHelper;
import org.lwjgl.opengl.GL11;

/** Drawing helpers for the 1.8.9 GUI: rectangles, rounded panels, scaled text and the Slime colours. */
public final class Draw {
    private Draw() {}

    public static int ACCENT = 0xFF7CFF6B, ACCENT_DARK = 0xFF3FA83A, TEXT = 0xFFF2F5F3, SUBTEXT = 0xFF8FA096;
    public static int PANEL = 0xF20C100E, SIDEBAR = 0xFF080B09, CARD = 0xFF141A16, CARD_HOVER = 0xFF1A221D, LINE = 0xFF222B25;

    public static int alpha(int argb, float a) {
        int al = Math.round(((argb >>> 24) & 0xFF) * Math.max(0, Math.min(1, a)));
        return (al << 24) | (argb & 0xFFFFFF);
    }

    public static int lerp(int a, int b, float t) {
        t = Math.max(0, Math.min(1, t));
        int r = 0;
        for (int s = 0; s < 32; s += 8) {
            int ca = (a >>> s) & 0xFF, cb = (b >>> s) & 0xFF;
            r |= Math.round(ca + (cb - ca) * t) << s;
        }
        return r;
    }

    public static void rect(float x, float y, float w, float h, int color) {
        if (w <= 0 || h <= 0 || (color >>> 24) == 0) return;
        DrawableHelper.fill(Math.round(x), Math.round(y), Math.round(x + w), Math.round(y + h), color);
    }

    /** A rectangle with rounded corners (stepped rows, crisp at any GUI scale). */
    public static void round(float x, float y, float w, float h, float r, int color) {
        if (w <= 0 || h <= 0 || (color >>> 24) == 0) return;
        int X = Math.round(x), Y = Math.round(y), W = Math.round(w), H = Math.round(h);
        int R = Math.max(0, Math.min(Math.round(r), Math.min(W, H) / 2));
        if (R == 0) {
            DrawableHelper.fill(X, Y, X + W, Y + H, color);
            return;
        }
        DrawableHelper.fill(X, Y + R, X + W, Y + H - R, color);
        for (int i = 0; i < R; i++) {
            float dy = R - i - 0.5f;
            int inset = (int) Math.ceil(R - Math.sqrt(Math.max(0, R * R - dy * dy)) - 0.35f);
            DrawableHelper.fill(X + inset, Y + i, X + W - inset, Y + i + 1, color);
            DrawableHelper.fill(X + inset, Y + H - 1 - i, X + W - inset, Y + H - i, color);
        }
    }

    public static void outline(float x, float y, float w, float h, int color) {
        rect(x, y, w, 1, color);
        rect(x, y + h - 1, w, 1, color);
        rect(x, y + 1, 1, h - 2, color);
        rect(x + w - 1, y + 1, 1, h - 2, color);
    }

    public static void text(String s, float x, float y, int color, float scale, boolean shadow) {
        if ((color >>> 24) < 5) color = (5 << 24) | (color & 0xFFFFFF);
        GL11.glPushMatrix();
        GL11.glTranslatef(x, y, 0);
        GL11.glScalef(scale, scale, 1);
        MinecraftClient.getInstance().textRenderer.draw(s, 0, 0, color, shadow);
        GL11.glPopMatrix();
    }

    public static void centered(String s, float cx, float y, int color, float scale, boolean shadow) {
        text(s, cx - width(s) * scale / 2f, y, color, scale, shadow);
    }

    public static int width(String s) {
        return MinecraftClient.getInstance().textRenderer.getStringWidth(s);
    }

    public static boolean hovered(int mx, int my, float x, float y, float w, float h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    /** Animated toggle switch; {@code t} 0 (off) … 1 (on). */
    public static void toggle(float x, float y, float t) {
        round(x, y, 20, 10, 5, lerp(0xFF2A332D, ACCENT_DARK, t));
        round(x + 1 + 10 * t, y + 1, 8, 8, 4, lerp(0xFF9AA59D, 0xFFFFFFFF, t));
    }

    public static int chroma(float offset) {
        float hue = ((System.currentTimeMillis() % 4000L) / 4000f + offset) % 1f;
        return 0xFF000000 | java.awt.Color.HSBtoRGB(hue, 0.55f, 1f);
    }
}
