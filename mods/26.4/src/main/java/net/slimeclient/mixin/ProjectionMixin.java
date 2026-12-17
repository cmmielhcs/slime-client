package net.slimeclient.mixin;

import net.minecraft.client.renderer.Projection;
import net.slimeclient.module.ModuleManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Aspect Ratio: perspective projections (the world and your hand) use the chosen ratio, stretched to the window. */
@Mixin(Projection.class)
public class ProjectionMixin {
    @ModifyVariable(method = "setupPerspective", at = @At("HEAD"), argsOnly = true, ordinal = 3)
    private float slime$aspect(float width, float near, float far, float fov, float w, float height) {
        if (!ModuleManager.ASPECT_RATIO.isEnabled() || height <= 0) return width;
        return height * ModuleManager.ASPECT_RATIO.ratio();
    }
}