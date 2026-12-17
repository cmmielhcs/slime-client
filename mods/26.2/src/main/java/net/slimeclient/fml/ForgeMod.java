package net.slimeclient.fml;

/** Forge needs a @Mod class for the id; the real start is FmlEntry (2.27). */
@net.minecraftforge.fml.common.Mod("slimeclient")
public final class ForgeMod {
    public ForgeMod() {
        // the start happens on the render thread (FmlMinecraftMixin)
    }
}
