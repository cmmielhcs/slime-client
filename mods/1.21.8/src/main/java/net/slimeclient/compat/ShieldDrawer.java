package net.slimeclient.compat;

/** Implemented by ShieldSpecialRenderer (BuiltinModelItemRendererMixin): draws a cosmetic shield for Shield Status. */
public interface ShieldDrawer {
    boolean slimeDrawCosmetic(net.minecraft.core.component.DataComponentMap arg, net.minecraft.world.item.ItemDisplayContext mode,
                              com.mojang.blaze3d.vertex.PoseStack matrices, net.minecraft.client.renderer.MultiBufferSource buffers,
                              int light, int overlay, boolean foil);
}
