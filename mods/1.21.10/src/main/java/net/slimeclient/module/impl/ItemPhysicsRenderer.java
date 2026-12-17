package net.slimeclient.module.impl;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.AABB;
import net.slimeclient.module.ModuleManager;

/** Renders dropped items lying flat on the ground and tumbling through the air. */
public final class ItemPhysicsRenderer {
    /** Filled in while the item's render state is extracted (the state alone doesn't know these). */
    public static final net.slimeclient.platform.StateKey<Boolean> GROUNDED = net.slimeclient.platform.StateKey.create("slimeclient:grounded");
    public static final net.slimeclient.platform.StateKey<Integer> ID = net.slimeclient.platform.StateKey.create("slimeclient:entity_id");

    private ItemPhysicsRenderer() {}

    public static void submit(ItemEntityRenderState st, PoseStack matrices, SubmitNodeCollector c, RandomSource random) {
        AABB box = st.item.getModelBoundingBox();
        boolean depth = box.getZsize() > 0.0625F;
        float minY = (float) box.minY, cy = (float) (box.minY + box.maxY) / 2f;
        float spin = ModuleManager.ITEM_PHYSICS.spin.f();
        float age = st.ageInTicks;
        int id = net.slimeclient.platform.StateKey.getOr(st, ID, 0);
        float yaw = (id * 47L % 360);
        boolean grounded = net.slimeclient.platform.StateKey.getOr(st, GROUNDED, true);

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
        ItemEntityRenderer.submitMultipleFromCount(matrices, c, st.lightCoords, st, random, box);
        matrices.popPose();
    }
}
