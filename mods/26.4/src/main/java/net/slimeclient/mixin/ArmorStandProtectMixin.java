package net.slimeclient.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.slimeclient.module.ModuleManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Drop Protection's Armor Stand Protection: right-clicking an armor stand with a protected item does nothing. */
@Mixin(Minecraft.class)
public class ArmorStandProtectMixin {
    @Shadow
    public HitResult hitResult;

    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void slime$standProtect(CallbackInfo ci) {
        if (ModuleManager.DROP_PROTECT != null && hitResult instanceof EntityHitResult e
                && ModuleManager.DROP_PROTECT.blockArmorStand(e.getEntity())) ci.cancel();
    }
}
