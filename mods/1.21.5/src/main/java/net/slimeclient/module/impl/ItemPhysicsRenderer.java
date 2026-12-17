package net.slimeclient.module.impl;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.slimeclient.compat.ItemStateData;
import net.slimeclient.compat.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.AABB;
import net.slimeclient.module.ModuleManager;

/** Renders dropped items lying flat on the ground and tumbling through the air. */
public final class ItemPhysicsRenderer {
    /** Filled in while the item's render state is extracted (the state alone doesn't know these). */

    private ItemPhysicsRenderer() {}

    private static AABB slime$bounds(ItemEntityRenderState st) {
        float[] b = {1e9f, 1e9f, 1e9f, -1e9f, -1e9f, -1e9f};
        st.item.visitExtents(v -> {
            b[0] = Math.min(b[0], v.x()); b[1] = Math.min(b[1], v.y()); b[2] = Math.min(b[2], v.z());
            b[3] = Math.max(b[3], v.x()); b[4] = Math.max(b[4], v.y()); b[5] = Math.max(b[5], v.z());
        });
        return b[0] > b[3] ? new AABB(-0.25, 0, -0.03, 0.25, 0.5, 0.03) : new AABB(b[0], b[1], b[2], b[3], b[4], b[5]);
    }

    public static void submit(ItemEntityRenderState st, PoseStack matrices, SubmitNodeCollector c, int light, RandomSource random) {
        // 1.21.5 has no item model bounds: a cube block or a flat item, from how deep the model is
        AABB box = slime$bounds(st);
        boolean depth = box.getZsize() > 0.0625F;
        float minY = (float) box.minY, cy = (float) (box.minY + box.maxY) / 2f;
        float spin = ModuleManager.ITEM_PHYSICS.spin.f();
        float age = st.ageInTicks;
        int id = ((ItemStateData) st).slime$id();
        float yaw = (id * 47L % 360);
        boolean grounded = ((ItemStateData) st).slime$grounded();

        matrices.pushPose();
        if (depth) {
            // Blocks: sit on the ground, tumble while airborne.
            matrices.translate(0, -minY + (grounded ? 0.001f : 0.12f), 0);
            matrices.mulPose(Axis.YP.rotationDegrees(grounded ? yaw : yaw + age * 8 * spin));
            if (!grounded) {
                matrices.translate(0, cy - minY, 0);
                matrices.mulPose(Axis.XP.rotationDegrees(age * 10 * spin));
                matrices.translate(0, minY - cy, 0);
            }
        } else {
            // Flat items: lie flat on the ground, spin end over end in the air.
            int n = st.count;
            matrices.translate(0, grounded ? 0.012f + 0.046875f * (n - 1) : 0.15f, 0);
            matrices.mulPose(Axis.YP.rotationDegrees(yaw));
            matrices.mulPose(Axis.XP.rotationDegrees(grounded ? 90 : 90 + age * 14 * spin));
            matrices.translate(0, -cy, 0);
        }
        ItemEntityRenderer.renderMultipleFromCount(matrices, c.buffers, light, st, random, box);
        matrices.popPose();
    }
}
