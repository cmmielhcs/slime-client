package net.slimeclient.mixin;

import net.minecraft.client.renderer.entity.layers.EquipmentLayerRenderer;
import net.slimeclient.module.impl.HitColorModule;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Hit Color "Armor Too": armor never gets the hurt overlay (its render type ignores it), so a hit player's armor is
 * tinted with the module's colour through the colour it is drawn with – a dyed piece keeps its dye under the flash.
 */
@Mixin(EquipmentLayerRenderer.class)
public class EquipmentArmorMixin {
    @ModifyArg(method = "renderLayers*", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/Model;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V"), index = 4, require = 0)
    private int slime$hitArmor(int color) {
        return HitColorModule.armorOverlay < 0 ? color : HitColorModule.tint(color);
    }
}
