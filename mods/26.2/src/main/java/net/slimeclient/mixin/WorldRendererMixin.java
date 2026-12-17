package net.slimeclient.mixin;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.util.ARGB;
import net.slimeclient.module.ModuleManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.Unique;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.BlockOutlineRenderState;

/** Block Outline: recolours the selection box. */
@Mixin(LevelRenderer.class)
public class WorldRendererMixin {
    // ordinal 0 is the dark backing line of the high-contrast outline; ordinal 1 is the outline itself
    @ModifyArg(method = "submitBlockOutline", at = @At(value = "INVOKE", ordinal = 1,
            target = "Lnet/minecraft/client/renderer/LevelRenderer;submitHitOutline(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/rendertype/RenderType;Lnet/minecraft/client/renderer/state/level/BlockOutlineRenderState;IFZ)V"),
            index = 4)
    private int slime$color(int vanilla) {
        if (!ModuleManager.BLOCK_OUTLINE.isEnabled()) return vanilla;
        float[] c = ModuleManager.BLOCK_OUTLINE.rgba();
        return ARGB.colorFromFloat(c[3], c[0], c[1], c[2]);
    }

    @Unique
    private static boolean slime$filled;

    @Inject(method = "submitBlockOutline", at = @At("HEAD"))
    private void slime$newOutline(PoseStack pose, SubmitNodeCollector queue, net.minecraft.client.renderer.state.level.LevelRenderState level, CallbackInfo ci) {
        slime$filled = false;
    }

    /**
     * 2.38: the filled block and the outline seen through walls. submitHitOutline runs once or twice per frame (twice
     * with high contrast); the extra shapes are added once. The pose is already at the block.
     */
    @Inject(method = "submitHitOutline", at = @At("HEAD"), cancellable = true)
    private void slime$fill(PoseStack pose, SubmitNodeCollector queue, RenderType type, BlockOutlineRenderState st, int color, float width, boolean translucent, CallbackInfo ci) {
        var m = ModuleManager.BLOCK_OUTLINE;
        if (!m.isEnabled()) return;
        boolean anim = m.animated.on();
        if (!anim && !m.fill.on() && !m.throughWalls.on()) return;
        // 2.38 Animated: Minecraft's outline would jump, so all edges are drawn here
        if (anim) ci.cancel();
        if (slime$filled) return;
        slime$filled = true;
        net.minecraft.world.phys.AABB box = st.shape().isEmpty() ? null : st.shape().bounds();
        if (box == null) return;
        if (anim) {
            var p = st.pos();
            box = net.slimeclient.render.OutlineShapes.animate(box, p.getX(), p.getY(), p.getZ());
        }
        net.slimeclient.render.OutlineShapes.submit(pose, queue, box, m.fill.on() ? m.fillColor.argb() : 0, m.throughWalls.on() ? m.outlineColor.argb() : 0);
        if (anim && !m.throughWalls.on()) net.slimeclient.render.OutlineShapes.submitEdges(pose, queue, box, m.outlineColor.argb(), false);
    }
}
