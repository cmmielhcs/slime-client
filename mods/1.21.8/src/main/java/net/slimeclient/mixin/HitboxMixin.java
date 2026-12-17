package net.slimeclient.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.ShapeRenderer;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.slimeclient.module.impl.HitboxModule;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/**
 * The Hitboxes module (1.21.5 – 1.21.8, hitboxes drawn by EntityRenderDispatcher): the box (white) and the eye line
 * (red) recoloured or hidden, the look arrow's colour and length.
 */
@Mixin(EntityRenderDispatcher.class)
public abstract class HitboxMixin {
    @com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method = "renderHitbox", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ShapeRenderer;renderLineBox(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;DDDDDDFFFF)V"))
    private static void slime$box(PoseStack pose, VertexConsumer vc, double x0, double y0, double z0, double x1, double y1, double z1, float r, float g, float b, float a, com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> slime$original) {
        int c;
        if (r == 1 && g == 1 && b == 1) c = HitboxModule.box(0xFFFFFFFF);
        else if (r == 1 && g == 0 && b == 0) c = HitboxModule.eye(0xFFFF0000);
        else {
            ShapeRenderer.renderLineBox(pose, vc, x0, y0, z0, x1, y1, z1, r, g, b, a);
            return;
        }
        if ((c >>> 24) == 0) return;
        ShapeRenderer.renderLineBox(pose, vc, x0, y0, z0, x1, y1, z1, HitboxModule.ch(c, 0), HitboxModule.ch(c, 1), HitboxModule.ch(c, 2), HitboxModule.ch(c, 3));
    }

    @ModifyArg(method = "renderHitboxesAndViewVector", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ShapeRenderer;renderVector(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;Lorg/joml/Vector3f;Lnet/minecraft/world/phys/Vec3;I)V"), index = 4)
    private static int slime$arrow(int color) {
        return HitboxModule.arrow(color);
    }

    @ModifyConstant(method = "renderHitboxesAndViewVector", constant = @Constant(doubleValue = 2.0))
    private static double slime$arrowLength(double length) {
        return HitboxModule.arrowLength(length);
    }
}
