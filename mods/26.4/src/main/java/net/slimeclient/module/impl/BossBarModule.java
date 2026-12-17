package net.slimeclient.module.impl;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.slimeclient.config.ConfigManager;
import net.slimeclient.module.HudModule;
import net.slimeclient.module.setting.Setting;
import net.slimeclient.util.Render2D;

import java.util.List;

/**
 * Boss Bar: move the boss bars anywhere (HUD editor), make them bigger or smaller, or hide them. Until it is dragged it
 * stays at the top centre like in vanilla (rx &lt; 0). The bars themselves are drawn by Minecraft, moved by BossBarMixin.
 */
public final class BossBarModule extends HudModule {
    public final Setting.Bool hide = add(new Setting.Bool("Hide Boss Bar", false));
    public final Setting.Bool reset = add(new Setting.Bool("Back To Top Center", false));
    /** How many boss bars there are now (BossBarMixin counts them). */
    public static int bars;

    public BossBarModule() {
        super("Boss Bar", "Move the boss bar anywhere in the HUD editor, change its size, or hide it completely.", false, -1, 0);
        settings.removeAll(List.of(background, chroma, customColors, textColor, labelColor, backgroundColor));
    }

    @Override
    public float width() {
        return 182;
    }

    @Override
    public float height() {
        return Math.max(1, bars) * 19 - 4;
    }

    @Override
    public float screenX(int sw) {
        return rx < 0 ? sw / 2f - 91 * scale.f() : super.screenX(sw);
    }

    @Override
    public float screenY(int sh) {
        return rx < 0 ? 3 : super.screenY(sh);
    }

    @Override
    public void onTick() {
        if (reset.on()) {
            reset.set(false);
            rx = -1;
            ry = 0;
            ConfigManager.save();
        }
    }

    @Override
    public void draw(GuiGraphicsExtractor ctx, boolean editing) {
        // the real bars are Minecraft's; this is only the stand-in for the editor and the preview
        if (!editing || (bars > 0 && !hide.on())) return;
        float a = hide.on() ? 0.4f : 1;
        Render2D.centeredText(ctx, hide.on() ? "Boss Bar (hidden)" : "Ender Dragon", 91, 0, Render2D.alpha(0xFFFFFFFF, a), 1, true);
        Render2D.roundRect(ctx, 0, 9, 182, 5, 2, Render2D.alpha(0xFF3A1236, a));
        Render2D.roundRect(ctx, 0, 9, 182 * 0.66f, 5, 2, Render2D.alpha(0xFFE84DD8, a));
    }
}
