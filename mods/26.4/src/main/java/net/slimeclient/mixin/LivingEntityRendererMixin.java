package net.slimeclient.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.LivingEntity;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.module.impl.HitColorModule;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Show Own Nametag: vanilla hides the camera entity's label; show it in third person. */
@Mixin(LivingEntityRenderer.class)
public class LivingEntityRendererMixin {
    @Inject(method = "shouldShowName(Lnet/minecraft/world/entity/LivingEntity;D)Z", at = @At("RETURN"), cancellable = true)
    private void slime$ownTag(LivingEntity entity, double distSq, CallbackInfoReturnable<Boolean> cir) {
        Minecraft mc = Minecraft.getInstance();
        if (cir.getReturnValue() || !ModuleManager.OWN_NAMETAG.isEnabled()) return;
        if (entity == mc.player && entity == mc.getCameraEntity() && !mc.options.getCameraType().isFirstPerson()
                && !Minecraft.getInstance().gui.hud.isHidden() && !entity.isInvisibleTo(mc.player) && !entity.isVehicle()) {
            cir.setReturnValue(true);
        }
    }

    /** Hit Color: hit players read the module's row of the overlay texture instead of the red one. */
    @Inject(method = "getOverlayCoords", at = @At("RETURN"), cancellable = true)
    private static void slime$hitColor(LivingEntityRenderState state, float progress, CallbackInfoReturnable<Integer> cir) {
        HitColorModule m = ModuleManager.HIT_COLOR;
        if (m == null || !m.isEnabled() || !state.hasRedOverlay) return;
        if (!(state instanceof AvatarRenderState) && !m.mobs.on()) return;
        cir.setReturnValue(OverlayTexture.pack(OverlayTexture.u(progress), m.off.on() ? HitColorModule.CLEAR_ROW : HitColorModule.ROW));
    }

    /** Apex emotes: the skin takes the page's colour (green after the acid, dark as a demon). */
    @org.spongepowered.asm.mixin.injection.Inject(method = "getModelTint", at = @At("RETURN"), cancellable = true)
    private void slime$apexSkin(LivingEntityRenderState state, org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Integer> cir) {
        if (!(state instanceof net.slimeclient.emote.EmoteState s)) return;
        net.slimeclient.emote.Emote e = s.slime$current();
        if (e == null || !e.apex()) return;
        float[] sk = net.slimeclient.cosmetic.ApexFx.emoteSkin(e.key, s.slime$time());
        if (sk == null) return;
        float k = s.slime$weight();
        int c = cir.getReturnValue();
        int r = Math.round(((c >> 16) & 255) * (1 + (Math.min(1, sk[0]) - 1) * k));
        int g = Math.round(((c >> 8) & 255) * (1 + (Math.min(1, sk[1]) - 1) * k));
        int b = Math.round((c & 255) * (1 + (Math.min(1, sk[2]) - 1) * k));
        cir.setReturnValue((c & 0xFF000000) | (r << 16) | (g << 8) | b);
    }

    /** Emotes: whatever moves the whole player, like a flip or hanging upside down. */
    @org.spongepowered.asm.mixin.injection.Inject(method = "setupRotations", at = @At("TAIL"))
    private void slime$emoteBody(LivingEntityRenderState state, com.mojang.blaze3d.vertex.PoseStack m, float yaw, float scale, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if (!(state instanceof net.slimeclient.emote.EmoteState s)) return;
        net.slimeclient.emote.Emote e = s.slime$current();
        if (net.slimeclient.emote.KurumiDuel.body(m, s, yaw)) return;
        if (e != null) e.body(m, s.slime$time(), s.slime$rise(), s.slime$weight());
    }
}