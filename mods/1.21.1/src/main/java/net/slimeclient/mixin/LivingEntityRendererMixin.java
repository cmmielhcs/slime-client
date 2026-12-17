package net.slimeclient.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.module.impl.HitColorModule;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Show Own Nametag: vanilla hides the camera entity's label; show it in third person. */
@Mixin(LivingEntityRenderer.class)
public class LivingEntityRendererMixin {
    @Inject(method = "shouldShowName(Lnet/minecraft/world/entity/LivingEntity;)Z", at = @At("RETURN"), cancellable = true)
    private void slime$ownTag(LivingEntity entity, CallbackInfoReturnable<Boolean> cir) {
        Minecraft mc = Minecraft.getInstance();
        if (cir.getReturnValue() || !ModuleManager.OWN_NAMETAG.isEnabled()) return;
        if (entity == mc.player && entity == mc.getCameraEntity() && !mc.options.getCameraType().isFirstPerson()
                && Minecraft.renderNames() && !entity.isInvisibleTo(mc.player) && !entity.isVehicle()) {
            cir.setReturnValue(true);
        }
    }

    /** Hit Color: hit players read the module's row of the overlay texture instead of the red one. */
    @Inject(method = "getOverlayCoords(Lnet/minecraft/world/entity/LivingEntity;F)I", at = @At("RETURN"), cancellable = true)
    private static void slime$hitColor(LivingEntity entity, float progress, CallbackInfoReturnable<Integer> cir) {
        HitColorModule m = ModuleManager.HIT_COLOR;
        if (m == null || !m.isEnabled() || (entity.hurtTime <= 0 && entity.deathTime <= 0)) return;
        if (!(entity instanceof Player) && !m.mobs.on()) return;
        cir.setReturnValue(OverlayTexture.pack(OverlayTexture.u(progress), m.off.on() ? HitColorModule.CLEAR_ROW : HitColorModule.ROW));
    }
}
