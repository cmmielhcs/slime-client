package net.slimeclient.module.impl;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.slimeclient.module.Module;
import net.slimeclient.module.setting.Setting;

/**
 * Hitboxes: Minecraft's hitboxes (F3 + B) your way – the box, the red line at eye height and the blue arrow showing
 * where the entity looks, each in any colour (or hidden), the arrow as long as you like, players only if you want.
 * The per-version HitboxMixin reads these values.
 */
public final class HitboxModule extends Module {
    public final Setting.Bool box = add(new Setting.Bool("Box", true));
    public final Setting.Color boxColor = add(new Setting.Color("Box Color", 0xFFFFFFFF, true));
    public final Setting.Bool eye = add(new Setting.Bool("Eye Line", true));
    public final Setting.Color eyeColor = add(new Setting.Color("Eye Line Color", 0xFFFF0000, true));
    public final Setting.Bool arrow = add(new Setting.Bool("Look Arrow", true));
    public final Setting.Color arrowColor = add(new Setting.Color("Arrow Color", 0xFF0000FF, true));
    public final Setting.Number arrowLength = add(new Setting.Number("Arrow Length", 2.0, 0.5, 6.0, 0.25, " blocks"));
    public final Setting.Bool playersOnly = add(new Setting.Bool("Players Only", false));

    public HitboxModule() {
        super("Hitboxes", "Customize the hitboxes (F3 + B): box colour, the eye-height line and the look arrow.", Category.RENDER, false);
    }

    /** The module, or null while it is off (the mixins then leave Minecraft's hitboxes alone). */
    public static HitboxModule active() {
        HitboxModule m = net.slimeclient.module.ModuleManager.HITBOXES;
        return m != null && m.isEnabled() ? m : null;
    }

    /** Whether this entity's hitbox is drawn at all. */
    public static boolean shows(Entity e) {
        HitboxModule m = active();
        return m == null || !m.playersOnly.on() || e instanceof Player;
    }

    /** The box colour (ARGB) instead of {@code vanilla}; fully transparent when the box is off. */
    public static int box(int vanilla) {
        HitboxModule m = active();
        return m == null ? vanilla : m.box.on() ? m.boxColor.argb() : 0;
    }

    public static int eye(int vanilla) {
        HitboxModule m = active();
        return m == null ? vanilla : m.eye.on() ? m.eyeColor.argb() : 0;
    }

    public static int arrow(int vanilla) {
        HitboxModule m = active();
        return m == null ? vanilla : m.arrow.on() ? m.arrowColor.argb() : 0;
    }

    public static double arrowLength(double vanilla) {
        HitboxModule m = active();
        return m == null ? vanilla : m.arrowLength.get();
    }

    /** One channel (0 red … 3 alpha, 0–1) of an ARGB colour. */
    public static float ch(int argb, int i) {
        int shift = i == 3 ? 24 : 16 - i * 8;
        return ((argb >>> shift) & 255) / 255f;
    }
}
