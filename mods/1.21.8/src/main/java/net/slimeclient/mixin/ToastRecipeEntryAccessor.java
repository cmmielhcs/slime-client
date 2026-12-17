package net.slimeclient.mixin;

import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** RecipeToast.Entry is package-private: its items, for ToastRecipeMixin. */
@Mixin(targets = "net.minecraft.client.gui.components.toasts.RecipeToast$Entry")
public interface ToastRecipeEntryAccessor {
    @Accessor("unlockedItem")
    ItemStack slime$unlocked();
}
