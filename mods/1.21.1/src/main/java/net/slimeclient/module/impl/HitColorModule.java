package net.slimeclient.module.impl;

import net.slimeclient.module.Module;
import net.slimeclient.module.setting.Setting;

import java.util.function.IntConsumer;

/**
 * Hit Color: the flash on a hit player in any colour, or none at all. Minecraft reads the flash from a small overlay
 * texture, so this paints spare rows of that texture and points the hit players at them; the rows mobs read stay red.
 */
public final class HitColorModule extends Module {
    /** A row of the overlay texture only this module uses (vanilla's red is read at row 3). */
    public static final int ROW = 5;
    /** The row without any tint. */
    public static final int CLEAR_ROW = 10;
    /** Paints the row with an ARGB colour; set by OverlayTextureMixin once the texture exists. */
    public static IntConsumer paint;

    public final Setting.Bool off = add(new Setting.Bool("Turn Off Flash", false));
    // this version's menu has no colour picker: the colour is mixed from sliders
    public final Setting.Number red = add(new Setting.Number("Red", 124, 0, 255, 1, ""));
    public final Setting.Number green = add(new Setting.Number("Green", 255, 0, 255, 1, ""));
    public final Setting.Number blue = add(new Setting.Number("Blue", 107, 0, 255, 1, ""));
    public final Setting.Number strength = add(new Setting.Number("Strength", 30, 5, 100, 5, "%"));
    public final Setting.Bool mobs = add(new Setting.Bool("Mobs Too", false));
    private int painted = 1;

    public HitColorModule() {
        super("Hit Color", "Changes the red flash on hit players to any colour, or turns it off.", Category.RENDER, false);
    }

    @Override
    public void onTick() {
        int c = (int) (strength.get() * 2.55) << 24 | red.get().intValue() << 16 | green.get().intValue() << 8 | blue.get().intValue();
        if (paint == null || c == painted) return;
        painted = c;
        // the texture's alpha is how much of the skin stays, the picker's opacity how strong the flash is
        paint.accept((255 - (c >>> 24)) << 24 | (c & 0xFFFFFF));
    }
}