package net.slimeclient.fml.mixin;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.slimeclient.platform.Hooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Forge / NeoForge: you hit something (Fabric: AttackEntityCallback). */
@Mixin(MultiPlayerGameMode.class)
public class FmlAttackMixin {
    @Inject(method = "attack", at = @At("HEAD"))
    private void slime$attack(Player player, Entity target, CallbackInfo ci) {
        Hooks.attack(player, target);
    }
}
