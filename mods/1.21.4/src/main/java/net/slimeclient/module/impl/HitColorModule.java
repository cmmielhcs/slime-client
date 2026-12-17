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
    public final Setting.Color color = add(new Setting.Color("Color", 0x4D7CFF6B, true));
    public final Setting.Bool mobs = add(new Setting.Bool("Mobs Too", false));
    public final Setting.Bool armor = add(new Setting.Bool("Armor Too", true));
    /** The overlay for the armor being drawn right now (a hit player's), or -1: set by HitArmorMixin. */
    public static int armorOverlay = -1;

    /** A hit player's armor flashes too ("Armor Too"): the overlay its armor should use, or -1 for none. */
    public static int armorOverlay(net.minecraft.client.renderer.entity.state.LivingEntityRenderState s) {
        HitColorModule m = net.slimeclient.module.ModuleManager.HIT_COLOR;
        if (m == null || !m.isEnabled() || !m.armor.on() || m.off.on() || !s.hasRedOverlay) return -1;
        if (!(s instanceof net.minecraft.client.renderer.entity.state.PlayerRenderState) && !m.mobs.on()) return -1;
        return net.minecraft.client.renderer.texture.OverlayTexture.pack(0, ROW);
    }

    /** An armor colour (ARGB, -1 = undyed) under the flash: mixed toward the module's colour by its opacity. */
    public static int tint(int color) {
        HitColorModule m = net.slimeclient.module.ModuleManager.HIT_COLOR;
        int c = m.color.argb();
        float k = (c >>> 24) / 255f;
        int r = Math.round(255 * (1 - k) + (c >> 16 & 255) * k), g = Math.round(255 * (1 - k) + (c >> 8 & 255) * k), b = Math.round(255 * (1 - k) + (c & 255) * k);
        return (color & 0xFF000000) | ((color >> 16 & 255) * r / 255) << 16 | ((color >> 8 & 255) * g / 255) << 8 | (color & 255) * b / 255;
    }
    private int painted;

    public HitColorModule() {
        super("Hit Color", "Changes the red flash on hit players to any colour, or turns it off.", Category.RENDER, false);
    }

    @Override
    public void onTick() {
        int c = color.argb();
        if (paint == null || c == painted) return;
        painted = c;
        // the texture's alpha is how much of the skin stays, the picker's opacity how strong the flash is
        paint.accept((255 - (c >>> 24)) << 24 | (c & 0xFFFFFF));
    }
}