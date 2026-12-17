package net.slimeclient.mixin;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.slimeclient.module.ModuleManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Drop Protection (2.25) in inventories: Q on a protected item's slot, or clicking it out of the window, does nothing. */
@Mixin(MultiPlayerGameMode.class)
public class ContainerDropMixin {
    @Inject(method = "handleInventoryMouseClick", at = @At("HEAD"), cancellable = true)
    private void slime$protect(int containerId, int slotId, int button, ClickType input, Player player, CallbackInfo ci) {
        AbstractContainerMenu menu = player.containerMenu;
        // 2.37 Hotbar Lock: locked hotbar slots can't be clicked, shift-clicked, thrown or number-key swapped
        if (ModuleManager.HOTBAR_LOCK != null && ModuleManager.HOTBAR_LOCK.blockClick(menu, slotId, button, input == ClickType.SWAP,
                input == ClickType.CLONE || input == ClickType.QUICK_CRAFT)) {
            ci.cancel();
            return;
        }
        if (ModuleManager.DROP_PROTECT == null || !ModuleManager.DROP_PROTECT.isEnabled()) return;
        ItemStack s = ItemStack.EMPTY;
        if (input == ClickType.THROW && slotId >= 0 && slotId < menu.slots.size()) s = menu.getSlot(slotId).getItem();
        else if (slotId == AbstractContainerMenu.SLOT_CLICKED_OUTSIDE && (input == ClickType.PICKUP || input == ClickType.THROW)) s = menu.getCarried();
        if (!s.isEmpty() && ModuleManager.DROP_PROTECT.blockInventoryDrop(s)) ci.cancel();
    }
}
