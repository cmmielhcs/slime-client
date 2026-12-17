package net.slimeclient.mixin;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.slimeclient.module.ModuleManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** Shulker Preview: a short line instead of vanilla's list of the first items. */
@Mixin(ShulkerBoxBlock.class)
abstract class ContainerTooltipMixin {
    @Inject(method = "appendHoverText", at = @At("HEAD"), cancellable = true)
    private void slime$lines(ItemStack stack, Item.TooltipContext context, List<Component> lines, TooltipFlag flag, CallbackInfo ci) {
        ItemContainerContents contents = stack.get(DataComponents.CONTAINER);
        if (contents == null || ModuleManager.SHULKER_PREVIEW == null) return;
        if (ModuleManager.SHULKER_PREVIEW.lines(contents.nonEmptyStream().count(), lines::add)) ci.cancel();
    }
}
