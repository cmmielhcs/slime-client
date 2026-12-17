package net.slimeclient.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.ShieldModel;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.slimeclient.cosmetic.Cosmetics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BlockEntityWithoutLevelRenderer.class)
public class BuiltinModelItemRendererMixin {
    @Shadow
    private ShieldModel shieldModel;

    @Inject(method = "renderByItem", at = @At("HEAD"), cancellable = true)
    private void slime$customShield(ItemStack stack, ItemDisplayContext mode, PoseStack matrices,
                                    MultiBufferSource vcp, int light, int overlay, CallbackInfo ci) {
        if (!stack.is(Items.SHIELD)) return;
        ResourceLocation tex = Cosmetics.shieldFor(Cosmetics.renderingHolder);
        if (tex == null) return;
        matrices.pushPose();
        matrices.scale(1.0F, -1.0F, -1.0F);
        Cosmetics.Entry entry = Cosmetics.shieldEntry(tex);
        String kind = entry == null ? null : entry.kind();
        if ("feather".equals(kind) || "triangle".equals(kind)) {
            // ULTRA: Fallen Angel / Phoenix feather fans (AngelKit) or The Chosen One's Trinity triangle
            java.util.List<net.slimeclient.cosmetic.CompanionModel.Quad> quads;
            float time = net.slimeclient.cosmetic.NametagRenderer.time();
            VertexConsumer vc;
            if ("feather".equals(kind)) {
                quads = new java.util.ArrayList<>();
                net.slimeclient.cosmetic.AngelKit.shield(quads, net.slimeclient.cosmetic.AngelKit.shieldBase(), entry.set(), time, 0);
                net.slimeclient.cosmetic.AngelKit.shieldHandle(quads, net.slimeclient.cosmetic.AngelKit.shieldBase(), entry.set());
                vc = vcp.getBuffer(net.minecraft.client.renderer.RenderType.entityCutoutNoCull(tex));
            } else {
                quads = net.slimeclient.cosmetic.CompanionModel.trinityShield(time);
                vc = vcp.getBuffer(net.minecraft.client.renderer.RenderType.entityTranslucent(tex));
            }
            PoseStack.Pose e = matrices.last();
            for (net.slimeclient.cosmetic.CompanionModel.Quad q : quads) {
                for (int i = 0; i < 4; i++) {
                    vc.addVertex(e, q.pos[i * 3], q.pos[i * 3 + 1], q.pos[i * 3 + 2]).setColor(q.color).setUv(q.uv[i * 2], q.uv[i * 2 + 1])
                            .setOverlay(overlay).setLight(q.bright ? 0xF000F0 : light).setNormal(e, q.nx, q.ny, q.nz);
                }
            }
            matrices.popPose();
            ci.cancel();
            return;
        }
        if (Cosmetics.shieldKind(tex, "wheel")) {
            // mythic: the round Lucky Wheel with its own 3D model
            VertexConsumer vc = vcp.getBuffer(net.minecraft.client.renderer.RenderType.entityTranslucent(tex));
            shieldModel.handle().render(matrices, vc, light, overlay);
            PoseStack.Pose e = matrices.last();
            for (net.slimeclient.cosmetic.CompanionModel.Quad q : net.slimeclient.cosmetic.WheelShield.build(net.slimeclient.cosmetic.NametagRenderer.time())) {
                for (int i = 0; i < 4; i++) {
                    vc.addVertex(e, q.pos[i * 3], q.pos[i * 3 + 1], q.pos[i * 3 + 2]).setColor(q.color).setUv(q.uv[i * 2], q.uv[i * 2 + 1])
                            .setOverlay(overlay).setLight(q.bright ? 0xF000F0 : light).setNormal(e, q.nx, q.ny, q.nz);
                }
            }
            matrices.popPose();
            ci.cancel();
            return;
        }        float[] shape = Cosmetics.shieldShape(tex);
        if (shape != null) {
            // mythic: a plate in its own shape, extruded from its outline
            VertexConsumer vc = vcp.getBuffer(net.minecraft.client.renderer.RenderType.entityTranslucent(tex));
            shieldModel.handle().render(matrices, vc, light, overlay);
            PoseStack.Pose e = matrices.last();
            for (net.slimeclient.cosmetic.CompanionModel.Quad q : net.slimeclient.cosmetic.ShapedShield.build(shape, Cosmetics.shieldStyle(tex),
                    net.slimeclient.cosmetic.NametagRenderer.time())) {
                for (int i = 0; i < 4; i++) {
                    vc.addVertex(e, q.pos[i * 3], q.pos[i * 3 + 1], q.pos[i * 3 + 2]).setColor(q.color).setUv(q.uv[i * 2], q.uv[i * 2 + 1])
                            .setOverlay(overlay).setLight(q.bright ? 0xF000F0 : light).setNormal(e, q.nx, q.ny, q.nz);
                }
            }
            matrices.popPose();
            ci.cancel();
            return;
        }
        if (Cosmetics.roundShield(tex)) {
            // ULTRA: a round, glowing black hole with its own 3D model
            VertexConsumer vc = vcp.getBuffer(net.minecraft.client.renderer.RenderType.entityTranslucent(tex));
            shieldModel.handle().render(matrices, vc, light, overlay);
            PoseStack.Pose e = matrices.last();
            for (net.slimeclient.cosmetic.CompanionModel.Quad q : net.slimeclient.cosmetic.BlackHoleShield.build(net.slimeclient.cosmetic.NametagRenderer.time())) {
                int l = q.bright ? 0xF000F0 : light;
                for (int i = 0; i < 4; i++) {
                    vc.addVertex(e, q.pos[i * 3], q.pos[i * 3 + 1], q.pos[i * 3 + 2]).setColor(q.color).setUv(q.uv[i * 2], q.uv[i * 2 + 1])
                            .setOverlay(overlay).setLight(l).setNormal(e, q.nx, q.ny, q.nz);
                }
            }
            matrices.popPose();
            ci.cancel();
            return;
        }
        VertexConsumer vc = ItemRenderer.getFoilBufferDirect(vcp, shieldModel.renderType(tex), true, stack.hasFoil());
        shieldModel.handle().render(matrices, vc, light, overlay);
        shieldModel.plate().render(matrices, vc, light, overlay);
        if (Cosmetics.shieldBothSides) slime$backDesign(matrices.last(), vc, light, overlay);
        matrices.popPose();
        ci.cancel();
    }

    /**
     * "Design on Back": the plate's front texture (u 1–13, v 1–23) once more, just outside its back face
     * (z = -1 px, the side seen in first person) and mirrored so it reads the right way from behind.
     */
    private static void slime$backDesign(PoseStack.Pose e, VertexConsumer vc, int light, int overlay) {
        float x0 = -6 / 16f, x1 = 6 / 16f, y0 = -11 / 16f, y1 = 11 / 16f, z = -0.98f / 16f;
        float u0 = 1 / 64f, u1 = 13 / 64f, v0 = 1 / 64f, v1 = 23 / 64f;
        slime$vertex(vc, e, x0, y0, z, u1, v0, light, overlay);
        slime$vertex(vc, e, x1, y0, z, u0, v0, light, overlay);
        slime$vertex(vc, e, x1, y1, z, u0, v1, light, overlay);
        slime$vertex(vc, e, x0, y1, z, u1, v1, light, overlay);
    }

    private static void slime$vertex(VertexConsumer vc, PoseStack.Pose e, float x, float y, float z, float u, float v, int light, int overlay) {
        vc.addVertex(e, x, y, z).setColor(0xFFFFFFFF).setUv(u, v).setOverlay(overlay).setLight(light).setNormal(e, 0, 0, 1);
    }
}