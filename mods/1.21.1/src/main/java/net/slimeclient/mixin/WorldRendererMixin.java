package net.slimeclient.mixin;

import net.minecraft.client.renderer.LevelRenderer;
import net.slimeclient.module.ModuleManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Block Outline: recolours the selection box. */
@Mixin(LevelRenderer.class)
public class WorldRendererMixin {
    private static final String DRAW = "Lnet/minecraft/client/renderer/LevelRenderer;renderShape(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;Lnet/minecraft/world/phys/shapes/VoxelShape;DDDFFFF)V";

    private static float slime$c(float vanilla, int i) {
        return ModuleManager.BLOCK_OUTLINE.isEnabled() ? ModuleManager.BLOCK_OUTLINE.rgba()[i] : vanilla;
    }

    @ModifyArg(method = "renderHitOutline", at = @At(value = "INVOKE", target = DRAW), index = 6)
    private float slime$r(float v) {
        return slime$c(v, 0);
    }

    @ModifyArg(method = "renderHitOutline", at = @At(value = "INVOKE", target = DRAW), index = 7)
    private float slime$g(float v) {
        return slime$c(v, 1);
    }

    @ModifyArg(method = "renderHitOutline", at = @At(value = "INVOKE", target = DRAW), index = 8)
    private float slime$b(float v) {
        return slime$c(v, 2);
    }

    @ModifyArg(method = "renderHitOutline", at = @At(value = "INVOKE", target = DRAW), index = 9)
    private float slime$a(float v) {
        return slime$c(v, 3);
    }
}
