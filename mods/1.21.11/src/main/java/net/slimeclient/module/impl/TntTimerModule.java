package net.slimeclient.module.impl;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.slimeclient.module.Module;
import net.slimeclient.module.setting.Setting;

import java.util.Locale;

/**
 * TnT Timer: a countdown above every lit TNT – how long until it explodes, green when there is time, turning red at the
 * end. Shown through the TNT's own (client-side) name, so it is drawn like any nametag.
 */
public final class TntTimerModule extends Module {
    public final Setting.Bool decimals = add(new Setting.Bool("Decimals", true));
    public final Setting.Bool colored = add(new Setting.Bool("Color By Time", true));
    public final Setting.Color color = add(new Setting.Color("Text Color", 0xFFFFFFFF));
    /** Vanilla TNT burns 80 ticks; longer fuses (command TNT) just stay green longer. */
    private static final float FULL = 4f;

    public TntTimerModule() {
        super("TnT Timer", "Shows above every lit TNT how many seconds are left until it explodes.", Category.RENDER, false);
    }

    @Override
    public void onTick() {
        if (mc.level == null) return;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof PrimedTnt tnt)) continue;
            float sec = Math.max(0, tnt.getFuse()) / 20f;
            String txt = decimals.on() ? String.format(Locale.ROOT, "%.2fs", sec) : (int) Math.ceil(sec) + "s";
            tnt.setCustomName(Component.literal(txt).withColor(colored.on() ? timeColor(sec / FULL) : color.argb() & 0xFFFFFF));
            tnt.setCustomNameVisible(true);
        }
    }

    @Override
    public void onDisable() {
        if (mc.level == null) return;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof PrimedTnt tnt && tnt.hasCustomName()) {
                tnt.setCustomName(null);
                tnt.setCustomNameVisible(false);
            }
        }
    }

    /** Green (lots of time) → yellow → red (about to blow). */
    static int timeColor(float k) {
        k = Math.max(0, Math.min(1, k));
        int r, g;
        if (k > 0.5f) {
            float q = (k - 0.5f) / 0.5f;
            r = (int) (255 * (1 - q) + 85 * q);
            g = 255;
        } else {
            float q = k / 0.5f;
            r = 255;
            g = (int) (70 + 185 * q);
        }
        return r << 16 | g << 8 | (k > 0.5f ? 85 : 60);
    }
}
