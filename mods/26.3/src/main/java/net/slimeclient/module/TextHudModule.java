package net.slimeclient.module;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.slimeclient.util.Render2D;

/** HUD element made of "label value" lines, e.g. "FPS 240". */
public abstract class TextHudModule extends HudModule {
    private static final float PAD_X = 6, LINE_H = 11, PAD_Y = 4;

    protected TextHudModule(String name, String description, boolean enabledByDefault, float rx, float ry) {
        super(name, description, enabledByDefault, rx, ry);
    }

    /** Each entry is {label, value}. */
    protected abstract String[][] lines();

    @Override
    public float width() {
        float w = 0;
        for (String[] l : lines()) w = Math.max(w, Render2D.width(l[0]) + 4 + Render2D.width(l[1]));
        return w + PAD_X * 2;
    }

    @Override
    public float height() {
        return lines().length * LINE_H + PAD_Y * 2 - 2;
    }

    @Override
    public void draw(GuiGraphicsExtractor ctx, boolean editing) {
        String[][] lines = lines();
        float w = width();
        panel(ctx, w, height());
        float y = PAD_Y + 1;
        for (int i = 0; i < lines.length; i++) {
            String[] l = lines[i];
            float lw = Render2D.width(l[0]);
            Render2D.text(ctx, l[0], PAD_X, y, labelColor(), 1, true);
            Render2D.text(ctx, l[1], PAD_X + lw + 4, y, valueColor(i * 0.1f), 1, true);
            y += LINE_H;
        }
    }
}
