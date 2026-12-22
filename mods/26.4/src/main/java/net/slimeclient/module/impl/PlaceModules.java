package net.slimeclient.module.impl;

import net.slimeclient.module.Module;
import net.slimeclient.module.setting.Setting;

/** 2.43: the two modules about places – Party Pings (net.PartyPings) and Chest Search (world.ChestSearch). */
public final class PlaceModules {
    private PlaceModules() {}

    public static final class PartyPingModule extends Module {
        public final Setting.Number seconds = add(new Setting.Number("Seconds Visible", 9, 3, 20, 1, "s"));
        public final Setting.Number size = add(new Setting.Number("Size", 1, 0.6, 1.6, 0.1, "x"));
        public final Setting.Bool sound = add(new Setting.Bool("Sound", true));

        public PartyPingModule() {
            super("Party Pings", "Look at a place and press G: everyone in your party sees a mark there. Hold G to choose danger, loot or help. Off on servers that don't allow it.", Category.PLAYER, true);
        }
    }

    public static final class ChestSearchModule extends Module {
        public final Setting.Number seconds = add(new Setting.Number("Seconds Marked", 30, 10, 120, 5, "s"));

        public ChestSearchModule() {
            super("Chest Search", "Remembers what is in the chests you opened. Press O and type an item to see where it is. Only in your own worlds and friends' worlds.", Category.PLAYER, true);
        }
    }
}
