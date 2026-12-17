package net.slimeclient.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.ShapeRenderer;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.slimeclient.module.impl.HitboxModule;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The Hitboxes module (1.21.4): players only, the box and eye line recoloured or hidden, the look arrow's colour and length. */
@Mixin(EntityRenderDispatcher.class)
public abstract class HitboxMixin {
    @Inject(method = "renderHitbox", at = @At("HEAD"), cancellable = true)
    private static void slime$players(PoseStack pose, VertexConsumer vc, Entity entity, float partial, float r, float g, float b, CallbackInfo ci) {
        if (!HitboxModule.shows(entity)) ci.cancel();
    }

    // the box: white for the client's entity (green for the integrated server's copy, left as is)
    @com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method = "renderHitbox", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ShapeRenderer;renderLineBox(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;Lnet/minecraft/world/phys/AABB;FFFF)V", ordinal = 0))
    private static void slime$box(PoseStack pose, VertexConsumer vc, AABB box, float r, float g, float b, float a, com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> slime$original) {
        if (!(r == 1 && g == 1 && b == 1)) {
            ShapeRenderer.renderLineBox(pose, vc, box, r, g, b, a);
            return;
        }
        int c = HitboxModule.box(0xFFFFFFFF);
        if ((c >>> 24) != 0) ShapeRenderer.renderLineBox(pose, vc, box, HitboxModule.ch(c, 0), HitboxModule.ch(c, 1), HitboxModule.ch(c, 2), HitboxModule.ch(c, 3));
    }

    @com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method = "renderHitbox", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ShapeRenderer;renderLineBox(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;DDDDDDFFFF)V", ordinal = 0))
    private static void slime$eye(PoseStack pose, VertexConsumer vc, double x0, double y0, double z0, double x1, double y1, double z1, float r, float g, float b, float a, com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> slime$original) {
        int c = HitboxModule.eye(0xFFFF0000);
        if ((c >>> 24) != 0) ShapeRenderer.renderLineBox(pose, vc, x0, y0, z0, x1, y1, z1, HitboxModule.ch(c, 0), HitboxModule.ch(c, 1), HitboxModule.ch(c, 2), HitboxModule.ch(c, 3));
    }

    @ModifyArg(method = "renderHitbox", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ShapeRenderer;renderVector(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;Lorg/joml/Vector3f;Lnet/minecraft/world/phys/Vec3;I)V", ordinal = 0), index = 4)
    private static int slime$arrow(int color) {
        return HitboxModule.arrow(color);
    }

    @ModifyConstant(method = "renderHitbox", constant = @Constant(doubleValue = 2.0))
    private static double slime$arrowLength(double length) {
        return HitboxModule.arrowLength(length);
    }
}
