package net.slimeclient.fml.mixin;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/** Skips the mid-constructor boot mixin on plain Mixin (Forge), which only allows RETURN injections in constructors. */
public class FmlMixinPlugin implements IMixinConfigPlugin {
    private static final boolean FABRIC_MIXIN = has("org.spongepowered.asm.mixin.FabricUtil");

    private static boolean has(String cls) {
        try {
            Class.forName(cls, false, FmlMixinPlugin.class.getClassLoader());
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    @Override public void onLoad(String mixinPackage) {}
    @Override public String getRefMapperConfig() { return null; }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        return !mixinClassName.endsWith(".FmlMinecraftEarlyMixin") || FABRIC_MIXIN;
    }

    @Override public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}
    @Override public List<String> getMixins() { return null; }
    @Override public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
    @Override public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
}
