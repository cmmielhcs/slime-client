package net.slimeclient.module;

import net.slimeclient.util.Draw;
import org.lwjgl.opengl.GL11;

/** A module that draws a movable element on the HUD. Positions are screen fractions of its centre. */
public abstract class HudModule extends Module {
    public float x, y;
    public final Setting.Num scale = add(new Setting.Num("Scale", 1, 0.5, 2, 0.05, "x"));
    public final Setting.Bool background = add(new Setting.Bool("Background", true));
    public final Setting.Color color = add(new Setting.Color("Text Color", 0xFFF2F5F3));

    protected HudModule(String name, String description, boolean enabled, float x, float y) {
        super(name, description, Category.HUD, enabled);
        this.x = x;
        this.y = y;
    }

    public abstract float width();

    public float height() {
        return 14;
    }

    /** Draws at the local origin; {@code editing} is true in the HUD editor. */
    public abstract void draw(boolean editing);

    public float left(int screenW) {
        float w = width() * scale.f();
        return Math.max(0, Math.min(screenW - w, x * screenW - w / 2));
    }

    public float top(int screenH) {
        float h = height() * scale.f();
        return Math.max(0, Math.min(screenH - h, y * screenH - h / 2));
    }

    public void render(int screenW, int screenH, boolean editing) {
        GL11.glPushMatrix();
        GL11.glTranslatef(left(screenW), top(screenH), 0);
        GL11.glScalef(scale.f(), scale.f(), 1);
        draw(editing);
        GL11.glPopMatrix();
    }

    protected void panel(float w, float h) {
        if (background.on()) Draw.round(0, 0, w, h, 3, 0x9A0C100E);
    }

    /** A single line of text in a small panel. */
    protected void line(String text) {
        float w = width();
        panel(w, height());
        Draw.centered(text, w / 2f, 3, color.argb(), 1, true);
    }

    protected float lineWidth(String text) {
        return Draw.width(text) + 10;
    }
}
