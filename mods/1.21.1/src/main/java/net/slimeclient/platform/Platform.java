package net.slimeclient.platform;

import net.minecraft.client.KeyMapping;

import java.nio.file.Path;

/**
 * The few things the mod needs from its mod loader (2.27): game folder, which mods are loaded and key registration.
 * Fabric/Quilt set {@code fabric.FabricPlatform}, Forge and NeoForge set {@code fml.FmlPlatform} before anything else runs.
 */
public final class Platform {
    private Platform() {}

    public interface Impl {
        /** "fabric", "neoforge" or "forge" */
        String loader();
        Path gameDir();
        boolean isModLoaded(String id);
        /** the loaded mods as {id, name} */
        java.util.List<String[]> mods();
        String minecraftVersion();
        void registerKey(KeyMapping key);
    }

    private static Impl impl;

    public static void set(Impl i) {
        impl = i;
    }

    private static Impl impl() {
        if (impl == null) throw new IllegalStateException("Slime Client: no mod loader platform set");
        return impl;
    }

    public static String loader() {
        return impl == null ? "fabric" : impl.loader();
    }

    /** Fabric or Quilt – only there SlimeWire can put mods into the running game. */
    public static boolean isFabric() {
        return "fabric".equals(loader());
    }

    public static Path gameDir() {
        return impl().gameDir();
    }

    public static Path configDir() {
        return gameDir().resolve("config");
    }

    public static boolean isModLoaded(String id) {
        try {
            return impl().isModLoaded(id);
        } catch (Throwable t) {
            return false;
        }
    }

    public static java.util.List<String[]> mods() {
        try {
            return impl().mods();
        } catch (Throwable t) {
            return java.util.List.of();
        }
    }

    public static String minecraftVersion() {
        try {
            return impl().minecraftVersion();
        } catch (Throwable t) {
            return net.minecraft.SharedConstants.getCurrentVersion().getName();
        }
    }

    public static KeyMapping key(KeyMapping key) {
        impl().registerKey(key);
        return key;
    }
}
