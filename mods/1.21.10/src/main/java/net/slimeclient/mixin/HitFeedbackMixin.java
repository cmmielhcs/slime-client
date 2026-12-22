package net.slimeclient.mixin;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.slimeclient.module.ModuleManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Custom Crosshair: remembers what you swung at, for its hit feedback. */
@Mixin(MultiPlayerGameMode.class)
public class HitFeedbackMixin {
    @Inject(method = "attack", at = @At("HEAD"))
    private void slime$attack(Player player, Entity target, CallbackInfo ci) {
        ModuleManager.CROSSHAIR.attacked(target);
    }
}
