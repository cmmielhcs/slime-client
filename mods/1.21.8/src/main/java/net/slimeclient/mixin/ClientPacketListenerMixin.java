package net.slimeclient.mixin;

import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.Entity;
import net.slimeclient.module.ModuleManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Totem Particles: the burst when a totem of undying saves someone, in the chosen particles and colour. */
@Mixin(ClientPacketListener.class)
public class ClientPacketListenerMixin {
    @com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method = "handleEntityEvent", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/particle/ParticleEngine;createTrackingEmitter(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/core/particles/ParticleOptions;I)V"))
    private void slime$totem(ParticleEngine engine, Entity entity, ParticleOptions options, int lifetime, com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> slime$original) {
        var t = ModuleManager.TOTEM;
        if (!t.isEnabled() || options != ParticleTypes.TOTEM_OF_UNDYING) {
            engine.createTrackingEmitter(entity, options, lifetime);
            return;
        }
        int life = Math.max(1, Math.round(lifetime * t.amount.get().floatValue()));
        switch (t.style.get()) {
            case "Totem" -> engine.createTrackingEmitter(entity, options, life);
            case "Hearts" -> engine.createTrackingEmitter(entity, ParticleTypes.HEART, life);
            case "Flames" -> engine.createTrackingEmitter(entity, ParticleTypes.FLAME, life);
            case "Soul" -> engine.createTrackingEmitter(entity, ParticleTypes.SOUL_FIRE_FLAME, life);
            case "End Rod" -> engine.createTrackingEmitter(entity, ParticleTypes.END_ROD, life);
            case "Glow" -> engine.createTrackingEmitter(entity, ParticleTypes.GLOW, life);
            default -> {
                // coloured dust; with rainbow on, a ring of hues at once
                if (t.color.rainbow) {
                    for (int k = 0; k < 6; k++) engine.createTrackingEmitter(entity, new DustParticleOptions(t.color.argb(k / 6f) & 0xFFFFFF, 0.9f), Math.max(1, life / 3));
                } else {
                    int c = t.color.argb() & 0xFFFFFF;
                    engine.createTrackingEmitter(entity, new DustParticleOptions(c, 0.9f), life);
                    engine.createTrackingEmitter(entity, new DustParticleOptions(net.slimeclient.util.Render2D.lerpColor(0xFF000000 | c, 0xFFFFFFFF, 0.5f) & 0xFFFFFF, 0.6f), Math.max(1, life / 2));
                }
            }
        }
    }
}