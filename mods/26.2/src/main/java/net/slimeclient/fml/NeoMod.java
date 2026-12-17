package net.slimeclient.fml;

/** NeoForge needs a @Mod class for the id; the real start is FmlEntry (2.27). */
@net.neoforged.fml.common.Mod("slimeclient")
public final class NeoMod {
    public NeoMod() {
        // mods are made on worker threads – the start happens on the render thread (FmlMinecraftMixin)
    }
}
