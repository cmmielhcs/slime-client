package net.slimeclient.util;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/**
 * 2.30.1: Minecraft 26.3 reads keyboard input through SDL3, which only sends typed characters while text input is
 * switched on. Vanilla only does that for a focused EditBox, so the Slime screens that draw their own text fields
 * (Friends "Add", Party, Waypoints, Click GUI search …) never got a letter. While a Slime screen is open text input
 * stays on; it is switched off again when the player leaves it.
 */
public final class TextInput {
    private TextInput() {}

    private static Screen owner;

    public static void tick(Minecraft mc) {
        try {
            Screen s = mc.gui.screen();
            boolean ours = s != null && s.getClass().getName().startsWith("net.slimeclient.");
            if (ours) {
                // every tick: a vanilla EditBox in the screen that loses focus switches it off again
                mc.textInputManager().startTextInput(s);
                owner = s;
            } else if (owner != null) {
                mc.textInputManager().stopTextInput(owner);
                owner = null;
            }
        } catch (Throwable ignored) {
            // never break the tick over this
        }
    }
}
