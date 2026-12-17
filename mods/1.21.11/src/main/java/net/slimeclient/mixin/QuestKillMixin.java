package net.slimeclient.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.slimeclient.SlimeClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Quests: servers that hide players' health still send the death event. */
@Mixin(LivingEntity.class)
public class QuestKillMixin {
    @Inject(method = "handleEntityEvent", at = @At("HEAD"))
    private void slime$death(byte id, CallbackInfo ci) {
        if (id == 3) SlimeClient.onDeathEvent((Entity) (Object) this);
    }
}