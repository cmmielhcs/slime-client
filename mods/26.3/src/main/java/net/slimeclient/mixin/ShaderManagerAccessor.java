package net.slimeclient.mixin;

import net.minecraft.client.renderer.Projection;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.client.renderer.texture.TextureManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** What PostChain.load needs to build our chains like the shader manager builds vanilla's. */
@Mixin(ShaderManager.class)
public interface ShaderManagerAccessor {
    @Accessor("textureManager")
    TextureManager slime$textures();

    @Accessor("postChainProjection")
    Projection slime$projection();

    @Accessor("postChainProjectionMatrixBuffer")
    ProjectionMatrixBuffer slime$projectionBuffer();
}