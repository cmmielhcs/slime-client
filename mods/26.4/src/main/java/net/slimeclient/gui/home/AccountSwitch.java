package net.slimeclient.gui.home;

import net.minecraft.client.gui.screens.Screen;

/** 2.38: switching the Minecraft account from the main menu. For now it shows where to do it. */
public final class AccountSwitch {
    private AccountSwitch() {}

    public static void open(Screen parent) {
        if (parent instanceof SlimeHomeScreen home) home.tell("Switch accounts in the launcher (top right) – in-game switching is coming");
    }
}
