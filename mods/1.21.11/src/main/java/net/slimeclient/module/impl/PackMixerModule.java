package net.slimeclient.module.impl;

import net.slimeclient.module.Module;
import net.slimeclient.packmix.PackMixer;

/**
 * Pack Mixer: your own resource pack, item by item, from all your packs (the editor: Slime menu → Pack Mixer).
 * On: the mix ("Slime Mix") is on top of your packs. Off: it is taken off. Switched on with nothing picked yet, it opens
 * the editor.
 */
public final class PackMixerModule extends Module {
    public PackMixerModule() {
        super("Pack Mixer", "Build your own resource pack: pick every item's texture from any of your packs. Opens the editor (also in the Slime menu's sidebar).", Category.RENDER, false);
    }

    @Override
    public void onEnable() {
        PackMixer.load();
        if (PackMixer.choice.isEmpty()) {
            // nothing picked yet: straight to the editor
            net.slimeclient.gui.PackMixerScreen.openFromCurrent();
            return;
        }
        if (java.nio.file.Files.exists(PackMixer.packsDir().resolve(PackMixer.FOLDER))) PackMixer.activate(true);
    }

    @Override
    public void onDisable() {
        PackMixer.activate(false);
    }
}
