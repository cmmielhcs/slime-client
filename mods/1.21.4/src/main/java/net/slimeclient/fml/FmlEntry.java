package net.slimeclient.fml;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.slimeclient.SlimeClient;
import net.slimeclient.platform.Platform;

import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Forge / NeoForge entry (2.27). Started from FmlMinecraftMixin inside Minecraft's constructor (right before the options
 * are made, like Fabric's client entrypoint) on the render thread – the @Mod classes only exist so the loader accepts the jar.
 * Talks to the loader by reflection, so the jar needs no Forge or NeoForge classes to build.
 */
public final class FmlEntry {
    private FmlEntry() {}

    private static boolean booted;
    /** keys registered by the mod; Options.load adds them (FmlOptionsMixin) */
    static final List<KeyMapping> KEYS = new ArrayList<>();

    public static void boot() {
        if (booted) return;
        booted = true;
        Platform.set(new FmlPlatform());
        try {
            SlimeClient.init();
        } catch (Throwable t) {
            SlimeClient.LOG.error("Slime Client could not start on {}", Platform.loader(), t);
        }
        // options already loaded (late start): add the keys now and read their saved bindings
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.options != null && !KEYS.isEmpty()) {
            try {
                mc.options.load();
                KeyMapping.resetMapping();
            } catch (Throwable t) {
                SlimeClient.LOG.warn("Slime Client: could not load key bindings", t);
            }
        }
    }

    public static KeyMapping[] withKeys(KeyMapping[] all) {
        List<KeyMapping> out = new ArrayList<>(List.of(all));
        for (KeyMapping k : KEYS) if (!out.contains(k)) out.add(k);
        return out.size() == all.length ? all : out.toArray(new KeyMapping[0]);
    }

    static final class FmlPlatform implements Platform.Impl {
        private final boolean neo = has("net.neoforged.fml.ModList");
        private final String pkg = neo ? "net.neoforged.fml." : "net.minecraftforge.fml.";

        private static boolean has(String cls) {
            try {
                Class.forName(cls, false, FmlEntry.class.getClassLoader());
                return true;
            } catch (Throwable t) {
                return false;
            }
        }

        @Override
        public String loader() {
            return neo ? "neoforge" : "forge";
        }

        @Override
        public Path gameDir() {
            try {
                Object gameDir = Class.forName(pkg + "loading.FMLPaths").getField("GAMEDIR").get(null);
                return (Path) gameDir.getClass().getMethod("get").invoke(gameDir);
            } catch (Throwable t) {
                Minecraft mc = Minecraft.getInstance();
                return mc != null ? mc.gameDirectory.toPath() : Path.of("").toAbsolutePath();
            }
        }

        private Object modList() throws Exception {
            return Class.forName(pkg + "ModList").getMethod("get").invoke(null);
        }

        @Override
        public boolean isModLoaded(String id) {
            try {
                Object list = modList();
                if (list != null) return (Boolean) list.getClass().getMethod("isLoaded", String.class).invoke(list, id);
                Object loading = Class.forName(pkg + "loading.LoadingModList").getMethod("get").invoke(null);
                return loading.getClass().getMethod("getModFileById", String.class).invoke(loading, id) != null;
            } catch (Throwable t) {
                return false;
            }
        }

        @Override
        public List<String[]> mods() {
            List<String[]> out = new ArrayList<>();
            try {
                Object list = modList();
                for (Object info : (List<?>) list.getClass().getMethod("getMods").invoke(list)) {
                    Method id = info.getClass().getMethod("getModId"), name = info.getClass().getMethod("getDisplayName");
                    out.add(new String[]{(String) id.invoke(info), (String) name.invoke(info)});
                }
            } catch (Throwable ignored) {
            }
            return out;
        }

        @Override
        public String minecraftVersion() {
            return net.minecraft.SharedConstants.getCurrentVersion().getName();
        }

        @Override
        public void registerKey(KeyMapping key) {
            KEYS.add(key);
        }
    }
}
