package net.slimeclient.mixin;

import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;
import java.util.Set;

/** Custom Skies: reach the pass of our own post chain to update its settings every frame. */
@Mixin(PostChain.class)
public interface PostChainAccessor {
    @Accessor("passes")
    List<PostPass> slime$passes();

    /** Only targets read as inputs count as external here, and the sky reads none. */
    @Mutable @Accessor("externalTargets")
    void slime$external(Set<ResourceLocation> targets);
}