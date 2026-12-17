package net.slimeclient.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.slimeclient.module.ModuleManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public class EntityMixin {
    /** While freelooking, mouse movement turns the camera instead of the player. */
    @Inject(method = "turn", at = @At("HEAD"), cancellable = true)
    private void slime$freelook(double dx, double dy, CallbackInfo ci) {
        if ((Object) this == Minecraft.getInstance().player && ModuleManager.FREELOOK.active()) {
            ModuleManager.FREELOOK.look(dx, dy);
            ci.cancel();
        }
    }

    /** The outline colour for the target and highlighted items. */
    @Inject(method = "getTeamColor", at = @At("HEAD"), cancellable = true)
    private void slime$outlineColor(org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Integer> cir) {
        Object self = this;
        if (ModuleManager.TARGET.outlines((Entity) self)) cir.setReturnValue(ModuleManager.TARGET.outlineColor.argb() & 0xFFFFFF);
        else if (self instanceof net.minecraft.world.entity.item.ItemEntity it && ModuleManager.ITEM_HIGHLIGHT.matches(it.getItem())) {
            cir.setReturnValue(ModuleManager.ITEM_HIGHLIGHT.color.argb() & 0xFFFFFF);
        }
    }
}