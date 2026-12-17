package net.slimeclient.module.impl;

import net.slimeclient.module.Module;
import net.slimeclient.module.setting.Setting;

/** Emotes: dances and tricks, picked in the Emotes page of the menu (B opens it). */
public final class EmoteModule extends Module {
    public final Setting.Bool music = add(new Setting.Bool("Music", true));
    public final Setting.Number musicVolume = add(new Setting.Number("Music Volume", 0.6, 0, 1, 0.05, "x"));
    public final Setting.Bool sounds = add(new Setting.Bool("Sounds", true));
    public final Setting.Number soundVolume = add(new Setting.Number("Sound Volume", 0.8, 0, 1, 0.05, "x"));
    /** Music and sounds of other players' emotes; off = you only hear your own. */
    public final Setting.Bool othersSounds = add(new Setting.Bool("Other Players' Sounds", true));
    public final Setting.Choice camera = add(new Setting.Choice("Camera", "Behind", "Behind", "Front", "Keep"));

    public EmoteModule() {
        super("Emotes", "Dance and show off. Press B, pick an emote, and walk to stop. Other Slime Client players see it too.", Category.PLAYER, true);
    }
}
