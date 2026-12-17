package net.slimeclient.mixin;

import net.minecraft.client.renderer.debug.EntityHitboxDebugRenderer;
import net.minecraft.world.entity.Entity;
import net.slimeclient.module.impl.HitboxModule;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The Hitboxes module (gizmo hitboxes, 1.21.11+): colours of the box, eye line and look arrow, the arrow's length. */
@Mixin(EntityHitboxDebugRenderer.class)
public abstract class HitboxMixin {
    @Inject(method = "showHitboxes", at = @At("HEAD"), cancellable = true)
    private void slime$players(Entity entity, float partial, boolean server, CallbackInfo ci) {
        if (!HitboxModule.shows(entity)) ci.cancel();
    }

    // the box: white for the client's entity (green for the integrated server's copy, left as is)
    @ModifyArg(method = "showHitboxes", at = @At(value = "INVOKE", target = "Lnet/minecraft/gizmos/GizmoStyle;stroke(I)Lnet/minecraft/gizmos/GizmoStyle;", ordinal = 0))
    private int slime$box(int color) {
        return color == -1 ? HitboxModule.box(color) : color;
    }

    @ModifyArg(method = "showHitboxes", at = @At(value = "INVOKE", target = "Lnet/minecraft/gizmos/GizmoStyle;stroke(I)Lnet/minecraft/gizmos/GizmoStyle;", ordinal = 2))
    private int slime$eye(int color) {
        return HitboxModule.eye(color);
    }

    @ModifyArg(method = "showHitboxes", at = @At(value = "INVOKE", target = "Lnet/minecraft/gizmos/Gizmos;arrow(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;I)Lnet/minecraft/gizmos/GizmoProperties;", ordinal = 0), index = 2)
    private int slime$arrow(int color) {
        return HitboxModule.arrow(color);
    }

    @ModifyConstant(method = "showHitboxes", constant = @Constant(doubleValue = 2.0))
    private double slime$arrowLength(double length) {
        return HitboxModule.arrowLength(length);
    }
}
