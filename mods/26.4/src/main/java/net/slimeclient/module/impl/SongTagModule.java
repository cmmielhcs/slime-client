package net.slimeclient.module.impl;

import net.slimeclient.cosmetic.NametagStyle;
import net.slimeclient.module.Module;
import net.slimeclient.module.setting.Setting;

/**
 * Slime+: the song you are listening to on Spotify, above or below your nametag – every Slime player sees it, in your
 * own style: colour effect, two colours, animation, speed, letters, icon, size. Read from Windows' media controls.
 */
public final class SongTagModule extends Module {
    /** The colour effects that fit a song line (NametagStyle ids / names; Chromatic stays the ULTRA reward). */
    public static final String[] EFFECTS = {"solid", "gradient", "rainbow", "metallic_gold", "metallic_silver", "pulse", "glitch",
            "fire", "ice", "toxic", "ocean", "sunset", "galaxy", "neon", "candy", "white"};
    public static final String[] EFFECT_NAMES = {"Solid", "Gradient", "Rainbow", "Gold", "Silver", "Pulse", "Glitch",
            "Fire", "Ice", "Toxic", "Ocean", "Sunset", "Galaxy", "Neon", "Candy", "White"};
    public static final String[] FONTS = {"Minecraft", "Small Caps", "Wide", "Bubble", "Upside Down"};
    public static final String[] ICONS = {"♫", "♪", "♬", "♥", "★", "✦", "None"};

    public final Setting.Choice place = add(new Setting.Choice("Position", "Below", "Above", "Below"));
    public final Setting.Choice effect = add(new Setting.Choice("Color Effect", "Solid", EFFECT_NAMES));
    public final Setting.Color color1 = add(new Setting.Color("Color 1", 0xFF1ED760));
    public final Setting.Color color2 = add(new Setting.Color("Color 2", 0xFF3FA2FF));
    public final Setting.Choice motion = add(new Setting.Choice("Animation", "None", NametagStyle.MOTION_NAMES));
    public final Setting.Number speed = add(new Setting.Number("Speed", 1, 0.25, 3, 0.05, "x"));
    public final Setting.Bool bold = add(new Setting.Bool("Bold", false));
    public final Setting.Choice font = add(new Setting.Choice("Letters", "Minecraft", FONTS));
    public final Setting.Choice icon = add(new Setting.Choice("Icon", "♫", ICONS));
    public final Setting.Bool artist = add(new Setting.Bool("Show Artist", true));
    public final Setting.Number size = add(new Setting.Number("Size", 75, 50, 120, 5, "%"));

    public SongTagModule() {
        super("Song On Nametag", "Slime+ · shows the song you play on Spotify above or below your nametag, in your own colours, "
                + "animation and letters – for every Slime player.", Category.RENDER, false);
    }

    /** "above" or "below". */
    public String position() {
        return "Above".equals(place.get()) ? "above" : "below";
    }

    private static String id(String[] ids, String[] names, String name, String fallback) {
        for (int i = 0; i < names.length; i++) if (names[i].equals(name)) return ids[i];
        return fallback;
    }

    public String effectId() {
        return id(EFFECTS, EFFECT_NAMES, effect.get(), "solid");
    }

    public String motionId() {
        return id(NametagStyle.MOTIONS, NametagStyle.MOTION_NAMES, motion.get(), "none");
    }
}
