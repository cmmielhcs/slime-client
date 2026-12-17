package net.slimeclient.module.impl;

import net.slimeclient.module.Module;
import net.slimeclient.module.setting.Setting;

/** The settings of the Minigames (they are opened from the Slime menu's sidebar). */
public final class MinigamesModule extends Module {
    public final Setting.Number volume = add(new Setting.Number("Game Volume", 70, 0, 100, 5, "%"));
    public final Setting.Bool invites = add(new Setting.Bool("Invite Messages", true));

    public MinigamesModule() {
        super("Minigames", "Ten games to play while you wait, alone, against the computer or with your Slime friends. Open them from the sidebar of this menu.",
                Category.PLAYER, true);
    }
}
