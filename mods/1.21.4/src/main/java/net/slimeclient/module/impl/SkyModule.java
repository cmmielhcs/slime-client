package net.slimeclient.module.impl;

import net.slimeclient.module.Module;
import net.slimeclient.module.setting.Setting;

/** Custom Skies: replaces the overworld's sky with one of many hand-made shader skies, picked in the Skies page of the menu. */
public final class SkyModule extends Module {
    /** A sky: its name and the colour of its horizon, which the fog takes on. The index is its case in slime_sky.fsh. */
    public record Sky(String name, String group, int horizon) {
        public float r() { return (horizon >> 16 & 255) / 255f; }
        public float g() { return (horizon >> 8 & 255) / 255f; }
        public float b() { return (horizon & 255) / 255f; }
    }

    public static final Sky[] SKIES = {
            new Sky("Saturn", "Space", 0x1C1433), new Sky("Aurora", "Space", 0x0D2A33), new Sky("Galaxy", "Space", 0x151233), new Sky("Nebula", "Space", 0x2C1440),
            new Sky("Meteors", "Space", 0x0F1E3A), new Sky("Star Trails", "Space", 0x142244), new Sky("Comet", "Space", 0x0F2238), new Sky("Hyperspace", "Space", 0x0C1838),
            new Sky("Sunset", "Sunset", 0xF2A25C), new Sky("Golden Sunset", "Sunset", 0xFFC56A), new Sky("Pink Sunset", "Sunset", 0xFF9CA8), new Sky("Crimson Dusk", "Sunset", 0xB03A2A),
            new Sky("Blue Hour", "Sunset", 0x7E8FC4), new Sky("Moonlight", "Night", 0x1C2A4C), new Sky("Cotton Clouds", "Day", 0xBFDDF5), new Sky("Clear Day", "Day", 0xB8DCF8),
            new Sky("Rainbow", "Day", 0xC4E2F6), new Sky("Storm", "Weather", 0x2C3240), new Sky("Eclipse", "Space", 0x241C30), new Sky("Black Hole", "Space", 0x1C0E18),
            new Sky("Twin Moons", "Night", 0x1A2C50), new Sky("Ice Planet", "Space", 0x123448), new Sky("Synthwave", "Dream", 0xFF5A7A), new Sky("Toxic Slime", "Dream", 0x114A1E),
            new Sky("Deep Ocean", "Dream", 0x0C4A6A), new Sky("Cherry Dream", "Dream", 0xFFD2DE), new Sky("Ember Rain", "Weather", 0x4A120C), new Sky("Snowfall", "Weather", 0x4A5A74),
    };

    private static String[] names() {
        String[] out = new String[SKIES.length];
        for (int i = 0; i < out.length; i++) out[i] = SKIES[i].name;
        return out;
    }

    public final Setting.Choice sky = add(new Setting.Choice("Sky", "Galaxy", names()));
    public final Setting.Number brightness = add(new Setting.Number("Brightness", 1, 0.4, 1.6, 0.05, "x"));
    public final Setting.Number stars = add(new Setting.Number("Stars", 1, 0, 2, 0.1, "x"));
    public final Setting.Number clouds = add(new Setting.Number("Sky Clouds", 1, 0, 1, 0.05, "x"));
    public final Setting.Number speed = add(new Setting.Number("Animation Speed", 1, 0, 3, 0.1, "x"));
    public final Setting.Bool hideClouds = add(new Setting.Bool("Hide Vanilla Clouds", true));
    public final Setting.Choice quality = add(new Setting.Choice("Sky Quality", "Balanced", "High", "Balanced", "Performance"));

    public SkyModule() {
        super("Custom Skies", "Replaces the overworld sky with one of " + SKIES.length + " animated skies. No shader pack needed.", Category.RENDER, false);
    }

    /** How many pixels of the screen share one pixel of the sky, in each direction. */
    public int divisor() {
        return quality.is("High") ? 1 : quality.is("Balanced") ? 2 : 3;
    }

    public int index() {
        return Math.max(0, sky.index());
    }

    public Sky current() {
        return SKIES[index()];
    }
}
