package net.slimeclient.mixin;

import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.LivingEntity;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.platform.StateKey;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 2.38 Mount Opacity: the animal you ride is drawn the way Minecraft draws an invisible mob to a spectator (see-through),
 * with the module's opacity instead of Minecraft's 15 %.
 */
@Mixin(LivingEntityRenderer.class)
public class MountOpacityMixin {
    @Unique
    private static final StateKey<Boolean> slime$MOUNT = StateKey.create("slimeclient:mount");
    @Unique
    private static boolean slime$drawing;

    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V", at = @At("TAIL"))
    private void slime$extract(LivingEntity entity, LivingEntityRenderState st, float delta, CallbackInfo ci) {
        StateKey.set(st, slime$MOUNT, ModuleManager.MOUNT_OPACITY != null && ModuleManager.MOUNT_OPACITY.applies(entity.getId()));
    }

    @Inject(method = "isBodyVisible", at = @At("HEAD"), cancellable = true)
    private void slime$visible(LivingEntityRenderState st, CallbackInfoReturnable<Boolean> cir) {
        slime$drawing = StateKey.getOr(st, slime$MOUNT, false);
        if (slime$drawing) cir.setReturnValue(false);
    }

    @ModifyConstant(method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            constant = @Constant(intValue = 654311423))
    private int slime$alpha(int vanilla) {
        if (!slime$drawing) return vanilla;
        int a = Math.round((float) ModuleManager.MOUNT_OPACITY.opacity.get().doubleValue() * 255);
        return Math.max(8, Math.min(255, a)) << 24 | 0xFFFFFF;
    }
}
