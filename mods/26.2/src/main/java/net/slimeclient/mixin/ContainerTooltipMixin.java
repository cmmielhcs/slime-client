package net.slimeclient.mixin;

import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemContainerContents;
import net.slimeclient.module.ModuleManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.Consumer;

/** Shulker Preview: a short line instead of vanilla's list of the first items. */
@Mixin(ItemContainerContents.class)
abstract class ContainerTooltipMixin {
    @Inject(method = "addToTooltip", at = @At("HEAD"), cancellable = true)
    private void slime$lines(Item.TooltipContext context, Consumer<Component> out, TooltipFlag flag, DataComponentGetter components, CallbackInfo ci) {
        long stacks = ((ItemContainerContents) (Object) this).nonEmptyItemCopyStream().count();
        if (ModuleManager.SHULKER_PREVIEW != null && ModuleManager.SHULKER_PREVIEW.lines(stacks, out)) ci.cancel();
    }
}
