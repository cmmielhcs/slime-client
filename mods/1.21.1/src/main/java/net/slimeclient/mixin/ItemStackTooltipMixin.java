package net.slimeclient.mixin;

import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import net.slimeclient.module.ModuleManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

/** Shulker Preview: the grid in the tooltip. */
@Mixin(ItemStack.class)
abstract class ItemStackTooltipMixin {
    @Inject(method = "getTooltipImage", at = @At("HEAD"), cancellable = true)
    private void slime$preview(CallbackInfoReturnable<Optional<TooltipComponent>> cir) {
        if (ModuleManager.SHULKER_PREVIEW == null) return;
        Optional<TooltipComponent> image = ModuleManager.SHULKER_PREVIEW.image((ItemStack) (Object) this);
        if (image != null) cir.setReturnValue(image);
    }
}