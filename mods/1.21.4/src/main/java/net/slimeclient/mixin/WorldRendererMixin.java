package net.slimeclient.mixin;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.util.ARGB;
import net.slimeclient.module.ModuleManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Block Outline: recolours the selection box. */
@Mixin(LevelRenderer.class)
public class WorldRendererMixin {
    // ordinal 0 is the dark backing line of the high-contrast outline; ordinal 1 is the outline itself
    @ModifyArg(method = "renderBlockOutline", at = @At(value = "INVOKE", ordinal = 1,
            target = "Lnet/minecraft/client/renderer/LevelRenderer;renderHitOutline(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;Lnet/minecraft/world/entity/Entity;DDDLnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)V"),
            index = 8)
    private int slime$color(int vanilla) {
        if (!ModuleManager.BLOCK_OUTLINE.isEnabled()) return vanilla;
        float[] c = ModuleManager.BLOCK_OUTLINE.rgba();
        return ARGB.colorFromFloat(c[3], c[0], c[1], c[2]);
    }

    @org.spongepowered.asm.mixin.Unique
    private static boolean slime$filled;
    @org.spongepowered.asm.mixin.Unique
    private static net.minecraft.world.phys.AABB slime$box;
    @org.spongepowered.asm.mixin.Unique
    private static double slime$x, slime$y, slime$z;
    @org.spongepowered.asm.mixin.Unique
    private static int slime$px, slime$py, slime$pz;

    /**
     * 2.38: the filled block and the outline seen through walls. Minecraft's outline is still being written while
     * renderHitOutline runs (asking the buffers for another type would end it), so the block is only noted there and
     * drawn when renderBlockOutline is done.
     */
    @org.spongepowered.asm.mixin.injection.Inject(method = "renderBlockOutline", at = @At("RETURN"))
    private void slime$drawFill(net.minecraft.client.Camera camera, net.minecraft.client.renderer.MultiBufferSource.BufferSource src, com.mojang.blaze3d.vertex.PoseStack pose, boolean translucent, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        net.minecraft.world.phys.AABB box = slime$box;
        slime$box = null;
        slime$filled = false;
        var m = ModuleManager.BLOCK_OUTLINE;
        if (box == null || !m.isEnabled()) return;
        boolean anim = m.animated.on(), through = m.throughWalls.on();
        // 2.38 Animated: the box slides from the last block to this one (Minecraft's own outline was left out)
        if (anim) box = net.slimeclient.render.OutlineShapes.animate(box, slime$px, slime$py, slime$pz);
        net.slimeclient.render.OutlineShapes.draw(pose, src, slime$x, slime$y, slime$z, box,
                m.fill.on() ? m.fillColor.argb() : 0, anim || through ? m.outlineColor.argb() : 0, through);
    }

    @org.spongepowered.asm.mixin.injection.Inject(method = "renderHitOutline", at = @At("HEAD"), cancellable = true)
    private void slime$noteFill(com.mojang.blaze3d.vertex.PoseStack pose, com.mojang.blaze3d.vertex.VertexConsumer vc, net.minecraft.world.entity.Entity entity,
                                double camX, double camY, double camZ, net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState state, int color,
                                org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        var m = ModuleManager.BLOCK_OUTLINE;
        if (!m.isEnabled() || (!m.animated.on() && !m.fill.on() && !m.throughWalls.on())) return;
        if (m.animated.on()) ci.cancel(); // 2.38: drawn sliding after renderBlockOutline
        if (slime$filled) return;
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.level == null) return;
        var shape = state.getShape(mc.level, pos, net.minecraft.world.phys.shapes.CollisionContext.of(entity));
        if (shape.isEmpty()) return;
        slime$filled = true;
        slime$box = shape.bounds();
        slime$px = pos.getX();
        slime$py = pos.getY();
        slime$pz = pos.getZ();
        slime$x = pos.getX() - camX;
        slime$y = pos.getY() - camY;
        slime$z = pos.getZ() - camZ;
    }
}
