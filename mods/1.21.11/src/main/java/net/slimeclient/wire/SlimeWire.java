package net.slimeclient.wire;

import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.LanguageAdapter;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.ModDependency;
import net.fabricmc.loader.impl.FabricLoaderImpl;
import net.fabricmc.loader.impl.metadata.NestedJarEntry;
import net.fabricmc.loader.impl.launch.FabricLauncherBase;
import net.fabricmc.loader.impl.metadata.EntrypointMetadata;
import net.fabricmc.loader.impl.metadata.LoaderModMetadata;
import net.fabricmc.loader.impl.metadata.ModMetadataParser;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * SlimeWire (2.23): puts Fabric mods into the running game, no restart.
 *
 * A mod jar is checked (Fabric mod? made for this Minecraft? everything it needs there?), copied into the mods folder
 * so it stays, then put on Fabric's class path, registered with Fabric Loader like a mod found at start (so its assets,
 * lang files and mod list entry work) and its main + client entrypoints run. Keys it adds land in Controls, its
 * textures and translations come with a resource reload.
 *
 * Mods that change Minecraft's own code (Mixins, access wideners) can't be put in safely while the game runs – those
 * are installed and work after the next start. Our own code, written from Fabric Loader's public sources (Apache 2.0).
 */
public final class SlimeWire {
    private SlimeWire() {}

    public enum State { LIVE, RESTART, FAILED, ALREADY }

    /** One jar that went through SlimeWire this session. */
    public record Result(String file, String id, String name, String version, State state, String note) {}

    public static final List<Result> HISTORY = Collections.synchronizedList(new ArrayList<>());

    /** Puts every jar in, in an order where libraries come first. Runs on the render thread. */
    public static List<Result> install(List<Path> jars, Consumer<Result> each) {
        List<Result> out = new ArrayList<>();
        Map<String, Candidate> batch = new LinkedHashMap<>();
        for (Path jar : jars) {
            String name = jar.getFileName().toString();
            if (!name.toLowerCase().endsWith(".jar")) {
                out.add(done(new Result(name, "", name, "", State.FAILED, "Not a .jar file"), each));
                continue;
            }
            try {
                Candidate c = read(jar, jar);
                if (c == null) out.add(done(new Result(name, "", name, "", State.FAILED, "Not a Fabric mod (Forge or a plain library?)"), each));
                else batch.putIfAbsent(c.meta.getId(), c);
            } catch (Throwable t) {
                out.add(done(new Result(name, "", name, "", State.FAILED, "Can't read it: " + short_(t)), each));
            }
        }
        // libraries first: a mod whose dependency is in the same batch loads after it
        List<Candidate> order = new ArrayList<>(batch.values());
        order.sort((a, b) -> Boolean.compare(dependsOn(a, b), dependsOn(b, a)));
        for (Candidate c : order) out.add(done(load(c, batch), each));
        return out;
    }

    private static Result done(Result r, Consumer<Result> each) {
        HISTORY.add(0, r);
        if (each != null) each.accept(r);
        return r;
    }

    private static boolean dependsOn(Candidate a, Candidate b) {
        for (ModDependency d : a.meta.getDependencies()) if (d.getKind() == ModDependency.Kind.DEPENDS && d.getModId().equals(b.meta.getId())) return true;
        return false;
    }

    // ---------------------------------------------------------------- reading a jar

    private record Candidate(Path jar, Path original, LoaderModMetadata meta, List<Candidate> nested) {}

    private static Candidate read(Path jar, Path original) throws Exception {
        try (FileSystem fs = FileSystems.newFileSystem(jar)) {
            Path fmj = fs.getPath("fabric.mod.json");
            if (!Files.exists(fmj)) return null;
            LoaderModMetadata meta;
            try (InputStream in = Files.newInputStream(fmj)) {
                meta = parse(in, jar.toString());
            }
            // jar-in-jar libraries: taken out into the SlimeWire cache, loaded with the mod when the game hasn't got them
            List<Candidate> nested = new ArrayList<>();
            for (NestedJarEntry e : meta.getJars()) {
                Path inner = fs.getPath(e.getFile());
                if (!Files.exists(inner)) continue;
                Path dir = FabricLoader.getInstance().getGameDir().resolve(".slimewire").resolve(meta.getId());
                Files.createDirectories(dir);
                Path out = dir.resolve(inner.getFileName().toString());
                Files.copy(inner, out, StandardCopyOption.REPLACE_EXISTING);
                Candidate n = read(out, original);
                if (n != null) nested.add(n);
            }
            return new Candidate(jar, original, meta, nested);
        }
    }

    private static LoaderModMetadata parse(InputStream in, String where) throws Exception {
        Object versions = make("net.fabricmc.loader.impl.metadata.VersionOverrides");
        Object deps = make("net.fabricmc.loader.impl.metadata.DependencyOverrides");
        Method m = null;
        for (Method x : ModMetadataParser.class.getMethods()) if (x.getName().equals("parseMetadata") && x.getParameterCount() == 6) m = x;
        if (m == null) throw new IllegalStateException("this Fabric Loader can't be used by SlimeWire");
        return (LoaderModMetadata) m.invoke(null, in, where, List.of(), versions, deps, FabricLoader.getInstance().isDevelopmentEnvironment());
    }

    /** VersionOverrides() / DependencyOverrides(configDir) – whichever constructor this loader has. */
    private static Object make(String cls) throws Exception {
        Class<?> c = Class.forName(cls);
        for (Constructor<?> k : c.getDeclaredConstructors()) {
            k.setAccessible(true);
            if (k.getParameterCount() == 0) return k.newInstance();
            if (k.getParameterCount() == 1 && k.getParameterTypes()[0] == Path.class) return k.newInstance(FabricLoader.getInstance().getConfigDir());
        }
        throw new IllegalStateException("no constructor for " + cls);
    }

    // ---------------------------------------------------------------- loading

    private static Result load(Candidate c, Map<String, Candidate> batch) {
        LoaderModMetadata m = c.meta;
        String file = c.original.getFileName().toString(), id = m.getId(), name = m.getName() == null ? id : m.getName();
        String version = m.getVersion().getFriendlyString();
        FabricLoader fl = FabricLoader.getInstance();

        var have = fl.getModContainer(id);
        if (have.isPresent()) {
            String hv = have.get().getMetadata().getVersion().getFriendlyString();
            return new Result(file, id, name, version, State.ALREADY, hv.equals(version) ? "Already in the game" : "Version " + hv + " is running – update it in the launcher");
        }
        if (m.getEnvironment() != null && !m.getEnvironment().matches(EnvType.CLIENT))
            return new Result(file, id, name, version, State.FAILED, "Server-only mod");

        // everything it needs: here, in the same batch, or one of its own jar-in-jar libraries
        for (ModDependency d : m.getDependencies()) {
            var there = fl.getModContainer(d.getModId());
            if (d.getKind() == ModDependency.Kind.DEPENDS) {
                if (there.isPresent()) {
                    if (!d.matches(there.get().getMetadata().getVersion()) && d.getModId().equals("minecraft"))
                        return new Result(file, id, name, version, State.FAILED, "Made for Minecraft " + String.join(" / ", d.getVersionRequirements().stream().map(v -> v.toString().replaceAll("^[=~^<>]+", "")).toList()) + " – this is " + there.get().getMetadata().getVersion().getFriendlyString());
                    if (!d.matches(there.get().getMetadata().getVersion()))
                        return new Result(file, id, name, version, State.FAILED, needs(d) + " (you have " + there.get().getMetadata().getVersion().getFriendlyString() + ")");
                } else if (!batch.containsKey(d.getModId()) && c.nested.stream().noneMatch(n -> n.meta.getId().equals(d.getModId()) || n.meta.getProvides().contains(d.getModId()))) {
                    return new Result(file, id, name, version, State.FAILED, d.getModId().equals("minecraft") ? "Made for another Minecraft version" : "Needs " + d.getModId() + " – add it too");
                }
            } else if (d.getKind() == ModDependency.Kind.BREAKS && there.isPresent() && d.matches(there.get().getMetadata().getVersion())) {
                return new Result(file, id, name, version, State.FAILED, "Doesn't work together with " + there.get().getMetadata().getName());
            }
        }

        // the copy that stays: into the mods folder (Fabric loads it there on the next start)
        Path mods = fl.getGameDir().resolve("mods");
        Path kept = mods.resolve(file);
        try {
            Files.createDirectories(mods);
            if (!c.original.toAbsolutePath().normalize().startsWith(mods.toAbsolutePath().normalize())) {
                if (Files.exists(kept)) kept = mods.resolve(file.replaceAll("(?i)\\.jar$", "") + "-slimewire.jar");
                Files.copy(c.original, kept, StandardCopyOption.REPLACE_EXISTING);
            } else kept = c.original;
        } catch (Exception e) {
            return new Result(file, id, name, version, State.FAILED, "Can't copy it into the mods folder: " + short_(e));
        }

        String why = needsRestart(c);
        if (why != null) return new Result(file, id, name, version, State.RESTART, why + " – active after a restart");

        try {
            List<Candidate> all = new ArrayList<>();
            for (Candidate n : c.nested) if (fl.getModContainer(n.meta.getId()).isEmpty() && needsRestart(n) == null) all.add(n);
            all.add(new Candidate(kept, c.original, m, c.nested));
            List<ModContainer> made = new ArrayList<>();
            for (Candidate x : all) {
                FabricLauncherBase.getLauncher().addToClassPath(x.jar);
                made.add(register(x));
            }
            for (int i = 0; i < all.size(); i++) run(all.get(i).meta, made.get(i));
            afterLoad();
            return new Result(file, id, name, version, State.LIVE, "Running now");
        } catch (Throwable t) {
            return new Result(file, id, name, version, State.RESTART, "Couldn't start it live (" + short_(t) + ") – active after a restart");
        }
    }

    /** What a fabric.mod.json says before the jar is downloaded (2.34.1): its id, why it would need a restart (null = live), its jar-in-jar files. */
    public record Peek(String id, String reason, List<String> nested) {}

    public static Peek peek(byte[] fabricModJson) throws Exception {
        LoaderModMetadata m;
        try (InputStream in = new java.io.ByteArrayInputStream(fabricModJson)) {
            m = parse(in, "SlimeWire check");
        }
        List<String> nested = new ArrayList<>();
        for (NestedJarEntry e : m.getJars()) nested.add(e.getFile());
        return new Peek(m.getId(), needsRestart(new Candidate(null, null, m, List.of())), nested);
    }

    private static String needs(ModDependency d) {
        return "Needs " + d.getModId() + " " + String.join(" or ", d.getVersionRequirements().stream().map(Object::toString).toList());
    }

    /** null if the mod can go in live; otherwise why not. */
    private static String needsRestart(Candidate c) {
        LoaderModMetadata m = c.meta;
        if (!m.getMixinConfigs(EnvType.CLIENT).isEmpty()) return "Changes Minecraft's code (Mixins)";
        if (widens(m)) return "Changes Minecraft's code (access widener)";
        if (!m.getEntrypoints("preLaunch").isEmpty()) return "Has to start before the game";
        if (!m.getLanguageAdapterDefinitions().isEmpty()) return "Brings its own language support";
        for (Candidate n : c.nested) {
            if (FabricLoader.getInstance().getModContainer(n.meta.getId()).isPresent()) continue;
            String w = needsRestart(n);
            if (w != null) return w + " (" + n.meta.getId() + ")";
        }
        return null;
    }

    /** An access widener / class tweaker (the name depends on the Fabric Loader version). */
    private static boolean widens(LoaderModMetadata m) {
        for (String n : List.of("getClassTweaker", "getAccessWidener")) {
            try {
                return LoaderModMetadata.class.getMethod(n).invoke(m) != null;
            } catch (NoSuchMethodException ignored) {
            } catch (Throwable t) {
                return true;
            }
        }
        return false;
    }

    /** Registers the jar with Fabric Loader exactly like a mod found at start: ModCandidateImpl -> FabricLoaderImpl.addMod. */
    private static ModContainer register(Candidate x) throws Exception {
        Class<?> cand = Class.forName("net.fabricmc.loader.impl.discovery.ModCandidateImpl");
        Method plain = cand.getDeclaredMethod("createPlain", List.class, LoaderModMetadata.class, boolean.class, Collection.class);
        plain.setAccessible(true);
        Object candidate = plain.invoke(null, List.of(x.jar), x.meta, false, List.of());
        Method add = FabricLoaderImpl.class.getDeclaredMethod("addMod", cand);
        add.setAccessible(true);
        add.invoke(FabricLoaderImpl.INSTANCE, candidate);
        return FabricLoader.getInstance().getModContainer(x.meta.getId()).orElseThrow();
    }

    /** main, then client entrypoints – also stored with Fabric, so mods asking for entrypoints (Mod Menu, …) see them. */
    @SuppressWarnings("unchecked")
    private static void run(LoaderModMetadata m, ModContainer mod) throws Exception {
        Field sf = FabricLoaderImpl.class.getDeclaredField("entrypointStorage");
        sf.setAccessible(true);
        Object storage = sf.get(FabricLoaderImpl.INSTANCE);
        Field af = FabricLoaderImpl.class.getDeclaredField("adapterMap");
        af.setAccessible(true);
        Map<String, LanguageAdapter> adapters = (Map<String, LanguageAdapter>) af.get(FabricLoaderImpl.INSTANCE);
        Method add = null;
        for (Method x : storage.getClass().getDeclaredMethods()) if (x.getName().equals("add") && x.getParameterCount() == 4) add = x;
        for (String key : m.getEntrypointKeys()) {
            if (key.equals("preLaunch")) continue;
            for (EntrypointMetadata e : m.getEntrypoints(key)) if (add != null) { add.setAccessible(true); add.invoke(storage, mod, key, e, adapters); }
        }
        Map<String, Class<?>> keys = new HashMap<>();
        keys.put("main", net.fabricmc.api.ModInitializer.class);
        keys.put("client", net.fabricmc.api.ClientModInitializer.class);
        // Fabric API only takes new keys while Minecraft.options is still null (true at start). For the few lines of the
        // mod's start it looks like that again, so its keys are taken – afterLoad() then puts them into Controls.
        Field optionsField = null;
        Object options = Minecraft.getInstance().options;
        if (usesKeys(m)) {
            for (Field f : Minecraft.class.getDeclaredFields()) {
                if (f.getType() != net.minecraft.client.Options.class || java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
                f.setAccessible(true);
                if (f.get(Minecraft.getInstance()) == options) optionsField = f;
            }
        }
        try {
            if (optionsField != null) optionsField.set(Minecraft.getInstance(), null);
            for (String key : List.of("main", "client")) {
                for (var ep : FabricLoader.getInstance().getEntrypointContainers(key, (Class<Object>) keys.get(key))) {
                    if (ep.getProvider() != mod) continue;
                    Object o = ep.getEntrypoint();
                    if (o instanceof net.fabricmc.api.ModInitializer i) i.onInitialize();
                    if (o instanceof net.fabricmc.api.ClientModInitializer i) i.onInitializeClient();
                }
            }
        } finally {
            if (optionsField != null) optionsField.set(Minecraft.getInstance(), options);
        }
    }

    /** Mods that may add keys: they need Fabric API (or its key module). */
    private static boolean usesKeys(LoaderModMetadata m) {
        for (ModDependency d : m.getDependencies()) {
            String id = d.getModId();
            if (id.equals("fabric-api") || id.equals("fabric") || id.startsWith("fabric-key-")) return true;
        }
        return false;
    }

    /** New keys into Controls, new textures / translations in: what the game does once at start, done again. */
    private static void afterLoad() {
        Minecraft mc = Minecraft.getInstance();
        try {
            // Fabric API: KeyMappingRegistryImpl on 26.x, KeyBindingRegistryImpl before
            Class<?> reg;
            try {
                reg = Class.forName("net.fabricmc.fabric.impl.client.keymapping.KeyMappingRegistryImpl");
            } catch (ClassNotFoundException e) {
                reg = Class.forName("net.fabricmc.fabric.impl.client.keybinding.KeyBindingRegistryImpl");
            }
            Method process = null;
            for (Method x : reg.getMethods()) if (x.getName().equals("process") && x.getParameterCount() == 1) process = x;
            KeyMapping[] now = mc.options.keyMappings;
            if (process != null) {
                KeyMapping[] next = (KeyMapping[]) process.invoke(null, (Object) now);
                if (next.length != now.length) {
                    for (Field f : mc.options.getClass().getDeclaredFields()) {
                        if (f.getType() != KeyMapping[].class) continue;
                        f.setAccessible(true);
                        if (f.get(mc.options) == now) {
                            f.set(mc.options, next);
                            break;
                        }
                    }
                    KeyMapping.resetMapping();
                }
            }
        } catch (Throwable ignored) {
            // keys then show up after a restart
        }
        mc.reloadResourcePacks();
    }

    private static String short_(Throwable t) {
        while (t.getCause() != null && t.getCause() != t) t = t.getCause();
        String s = t.getMessage();
        s = s == null || s.isBlank() ? t.getClass().getSimpleName() : s;
        return s.length() > 90 ? s.substring(0, 90) + "…" : s;
    }
}
