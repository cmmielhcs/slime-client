package net.slimeclient.mixin;

import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.slimeclient.module.ModuleManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Reach Display and Combo Counter: every hit you land. */
@Mixin(ClientPlayerInteractionManager.class)
public class InteractionManagerMixin {
    @Inject(method = "attackEntity", at = @At("HEAD"))
    private void slime$hit(PlayerEntity player, Entity target, CallbackInfo ci) {
        if (ModuleManager.REACH.isEnabled()) ModuleManager.REACH.onAttack(target);
        if (ModuleManager.COMBO.isEnabled()) ModuleManager.COMBO.onAttack(target);
    }
}