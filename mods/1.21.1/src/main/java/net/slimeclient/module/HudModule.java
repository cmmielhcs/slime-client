package net.slimeclient.module;

import net.minecraft.client.gui.GuiGraphics;
import net.slimeclient.module.setting.Setting;
import net.slimeclient.util.Render2D;

/** A module that draws a movable element on the HUD. Positions are stored as screen fractions. */
public abstract class HudModule extends Module {
    public float rx, ry;
    public final Setting.Number scale = add(new Setting.Number("Scale", 1.0, 0.5, 2.0, 0.1, "x"));
    public final Setting.Bool background = add(new Setting.Bool("Background", true));
    public final Setting.Bool chroma = add(new Setting.Bool("Chroma Text", false));

    protected HudModule(String name, String description, boolean enabledByDefault, float rx, float ry) {
        super(name, description, Category.HUD, enabledByDefault);
        this.rx = rx;
        this.ry = ry;
    }

    public abstract float width();

    public abstract float height();

    /** Draw at local origin (0,0). {@code editing} is true inside the HUD editor. */
    public abstract void draw(GuiGraphics ctx, boolean editing);

    public float screenX(int sw) {
        return Math.max(2, Math.min(sw - 2 - width() * scale.f(), rx * sw));
    }

    public float screenY(int sh) {
        return Math.max(2, Math.min(sh - 2 - height() * scale.f(), ry * sh));
    }

    public void render(GuiGraphics ctx, int sw, int sh, boolean editing) {
        var m = ctx.pose();
        m.pushPose();
        m.translate(screenX(sw), screenY(sh), 0);
        m.scale(scale.f(), scale.f(), 1);
        draw(ctx, editing);
        m.popPose();
    }

    @Override
    public boolean hasPreview() {
        return true;
    }

    /** The element itself, centred over a dimmed in-game backdrop, at its current scale. */
    @Override
    public void drawPreview(GuiGraphics ctx, float x, float y, float w, float h, float alpha) {
        PreviewScene.backdrop(ctx, x, y, w, h, alpha, 6000);
        float ew = width(), eh = height();
        if (ew <= 0 || eh <= 0) return;
        float s = Math.min(scale.f(), Math.min((w - 16) / ew, (h - 24) / eh));
        var m = ctx.pose();
        m.pushPose();
        m.translate(x + (w - ew * s) / 2, y + 12 + (h - 12 - eh * s) / 2, 0);
        m.scale(s, s, 1);
        draw(ctx, true);
        m.popPose();
    }

    protected void panel(GuiGraphics ctx, float w, float h) {
        if (background.on()) Render2D.roundRect(ctx, 0, 0, w, h, 4, 0x90101512);
    }

    protected int valueColor(float offset) {
        return chroma.on() ? Render2D.chroma(offset) : Render2D.TEXT;
    }

    protected int labelColor() {
        return chroma.on() ? Render2D.chroma(0.5f) : Render2D.ACCENT;
    }
}
