package net.slimeclient.mixin;

import net.minecraft.client.renderer.CachedOrthoProjectionMatrixBuffer;
import net.minecraft.client.renderer.ShaderManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** What PostChain.load needs to build our chains like the shader manager builds vanilla's. */
@Mixin(ShaderManager.class)
public interface ShaderManagerAccessor {
    @Accessor("postChainProjectionMatrixBuffer")
    CachedOrthoProjectionMatrixBuffer slime$projectionBuffer();
}
