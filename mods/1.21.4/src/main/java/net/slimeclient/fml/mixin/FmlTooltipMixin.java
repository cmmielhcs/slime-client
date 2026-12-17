package net.slimeclient.fml.mixin;

import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.slimeclient.platform.Hooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Forge / NeoForge: the mod's own tooltip parts, e.g. the shulker preview (Fabric: TooltipComponentCallback). */
@Mixin(ClientTooltipComponent.class)
public interface FmlTooltipMixin {
    @Inject(method = "create(Lnet/minecraft/world/inventory/tooltip/TooltipComponent;)Lnet/minecraft/client/gui/screens/inventory/tooltip/ClientTooltipComponent;",
            at = @At("HEAD"), cancellable = true)
    private static void slime$create(TooltipComponent data, CallbackInfoReturnable<ClientTooltipComponent> cir) {
        ClientTooltipComponent c = Hooks.tooltip(data);
        if (c != null) cir.setReturnValue(c);
    }
}
