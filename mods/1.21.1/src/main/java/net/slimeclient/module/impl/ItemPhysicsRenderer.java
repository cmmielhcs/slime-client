package net.slimeclient.module.impl;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.slimeclient.module.ModuleManager;

/** Renders dropped items lying flat on the ground and tumbling through the air. */
public final class ItemPhysicsRenderer {
    private ItemPhysicsRenderer() {}

    private static int renderedAmount(int count) {
        if (count > 48) return 5;
        if (count > 32) return 4;
        if (count > 16) return 3;
        return count > 1 ? 2 : 1;
    }

    public static void render(ItemEntity entity, float tickDelta, PoseStack matrices, MultiBufferSource vcp,
                              int light, ItemRenderer itemRenderer, RandomSource random) {
        ItemStack stack = entity.getItem();
        random.setSeed(stack.isEmpty() ? 187 : Item.getId(stack.getItem()) + stack.getDamageValue());
        BakedModel model = itemRenderer.getModel(stack, entity.level(), null, entity.getId());
        boolean depth = model.isGui3d();
        float k = model.getTransforms().getTransform(ItemDisplayContext.GROUND).scale.y();
        float spin = ModuleManager.ITEM_PHYSICS.spin.f();
        float age = entity.getAge() + tickDelta;
        float yaw = (entity.getId() * 47L % 360);
        boolean grounded = entity.onGround();

        matrices.pushPose();
        if (depth) {
            // Blocks: sit on the ground, tumble while airborne.
            matrices.translate(0, -0.25f * k + (grounded ? 0.001f : 0.12f), 0);
            matrices.mulPose(Axis.YP.rotationDegrees(grounded ? yaw : yaw + age * 8 * spin));
            if (!grounded) {
                matrices.translate(0, 0.25f * k, 0);
                matrices.mulPose(Axis.XP.rotationDegrees(age * 10 * spin));
                matrices.translate(0, -0.25f * k, 0);
            }
        } else {
            // Flat items: lie flat on the ground, spin end over end in the air.
            int n = renderedAmount(stack.getCount());
            matrices.translate(0, grounded ? 0.012f + 0.046875f * (n - 1) : 0.15f, 0);
            matrices.mulPose(Axis.YP.rotationDegrees(yaw));
            matrices.mulPose(Axis.XP.rotationDegrees(grounded ? 90 : 90 + age * 14 * spin));
            matrices.translate(0, -0.25f * k, 0);
        }
        ItemEntityRenderer.renderMultipleFromCount(itemRenderer, matrices, vcp, light, stack, model, depth, random);
        matrices.popPose();
    }
}
