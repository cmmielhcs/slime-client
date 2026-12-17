package net.slimeclient.mixin;

import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.module.impl.Mods;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hit Color: the first four values put into the tint buffer are the red flash (1, 0, 0, 0.3). */
@Mixin(LivingEntityRenderer.class)
public class LivingEntityRendererMixin {
    private static final String PUT = "Ljava/nio/FloatBuffer;put(F)Ljava/nio/FloatBuffer;";
    @Unique private static boolean slime$tint;

    @Inject(method = "method_10252", at = @At("HEAD"))
    private void slime$target(LivingEntity entity, float delta, boolean combine, CallbackInfoReturnable<Boolean> cir) {
        Mods.HitColor m = ModuleManager.HIT_COLOR;
        slime$tint = m != null && m.isEnabled() && (entity instanceof PlayerEntity || m.mobs.on());
    }

    @ModifyArg(method = "method_10252", at = @At(value = "INVOKE", target = PUT, ordinal = 0))
    private float slime$red(float v) {
        return slime$tint ? (ModuleManager.HIT_COLOR.color.argb() >> 16 & 0xFF) / 255f : v;
    }

    @ModifyArg(method = "method_10252", at = @At(value = "INVOKE", target = PUT, ordinal = 1))
    private float slime$green(float v) {
        return slime$tint ? (ModuleManager.HIT_COLOR.color.argb() >> 8 & 0xFF) / 255f : v;
    }

    @ModifyArg(method = "method_10252", at = @At(value = "INVOKE", target = PUT, ordinal = 2))
    private float slime$blue(float v) {
        return slime$tint ? (ModuleManager.HIT_COLOR.color.argb() & 0xFF) / 255f : v;
    }

    @ModifyArg(method = "method_10252", at = @At(value = "INVOKE", target = PUT, ordinal = 3))
    private float slime$strength(float v) {
        if (!slime$tint) return v;
        return ModuleManager.HIT_COLOR.off.on() ? 0 : ModuleManager.HIT_COLOR.strength.f() / 100;
    }
}