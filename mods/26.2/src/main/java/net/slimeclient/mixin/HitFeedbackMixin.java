package net.slimeclient.mixin;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.slimeclient.module.ModuleManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Custom Crosshair: remembers what you swung at, for its hit feedback. Hits on the PvP Bot stay in your game. */
@Mixin(MultiPlayerGameMode.class)
public class HitFeedbackMixin {
    @Inject(method = "attack", at = @At("HEAD"), cancellable = true)
    private void slime$attack(Player player, Entity target, CallbackInfo ci) {
        ModuleManager.CROSSHAIR.attacked(target);
        // the bot only exists here, the server must not hear of it
        if (target instanceof net.slimeclient.bot.PracticeBot bot) {
            bot.hit(player);
            ci.cancel();
        }
    }
}
