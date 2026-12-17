package net.slimeclient.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.ShieldModel;
import net.slimeclient.compat.SubmitNodeCollector;
import net.minecraft.client.renderer.special.ShieldSpecialRenderer;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.slimeclient.cosmetic.Cosmetics;
import net.slimeclient.cosmetic.ShieldArg;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Shield cosmetics: the texture is picked while the item state is built, then drawn instead of vanilla's. */
@Mixin(ShieldSpecialRenderer.class)
public class BuiltinModelItemRendererMixin implements net.slimeclient.compat.ShieldDrawer {
    @Shadow @Final private ShieldModel model;
    @org.spongepowered.asm.mixin.Unique private int slime$tint = -1;

    @Inject(method = "extractArgument(Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/core/component/DataComponentMap;",
            at = @At("RETURN"), cancellable = true)
    private void slime$pickShield(ItemStack stack, CallbackInfoReturnable<DataComponentMap> cir) {
        if (!stack.is(Items.SHIELD)) return;
        ResourceLocation tex = Cosmetics.shieldFor(Cosmetics.renderingHolder);
        if (tex == null) return;
        ShieldArg arg = new ShieldArg(cir.getReturnValue() != null ? cir.getReturnValue() : DataComponentMap.EMPTY, tex);
        var holder = Cosmetics.renderingHolder;
        if (holder != null && net.slimeclient.cosmetic.ApexFx.bundle(Cosmetics.shieldByTexture(tex)) != null) {
            net.slimeclient.cosmetic.ApexFx.blockState(arg, holder.getId(), holder.isBlocking());
        }
        cir.setReturnValue(arg);
    }

    /** Apex Pass: the page's shield model (depth, glass tank, rings, eyes) and its barrier while blocking. */
    private boolean slime$apexShield(ShieldArg shield, PoseStack matrices, SubmitNodeCollector c, int light, int overlay) {
        String b = net.slimeclient.cosmetic.ApexFx.bundle(Cosmetics.shieldByTexture(shield.texture()));
        if (b == null || !net.slimeclient.cosmetic.ApexFx.has(b, "shield")) return false;
        net.slimeclient.cosmetic.ApexOut o = new net.slimeclient.cosmetic.ApexOut();
        net.slimeclient.cosmetic.ApexFx.shield(o, b, net.slimeclient.cosmetic.NametagRenderer.time(), net.slimeclient.cosmetic.ApexFx.blockU(shield));
        slime$tintApex(o);
        net.slimeclient.cosmetic.ApexRender.submit(matrices, c, o, light, overlay, null);
        return true;
    }

    @Inject(method = "render(Lnet/minecraft/core/component/DataComponentMap;Lnet/minecraft/world/item/ItemDisplayContext;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IIZ)V",
            at = @At("HEAD"), cancellable = true)
    private void slime$customShield(DataComponentMap arg, ItemDisplayContext mode, PoseStack matrices, net.minecraft.client.renderer.MultiBufferSource buffers,
                                    int light, int overlay, boolean foil, CallbackInfo ci) {
        if (!(arg instanceof ShieldArg shield)) return;
        // Shield Status: the same green / red the mod gives the vanilla shield
        slime$tint = shield.tint(); // the holder's own state, taken while the item state was built
        final int slime$t = slime$tint;
        SubmitNodeCollector c = new SubmitNodeCollector(buffers);
        int outline = 0;
        matrices.pushPose();
        matrices.scale(1.0F, -1.0F, -1.0F);
        if (slime$apexShield(shield, matrices, c, light, overlay) || slime$featherShield(shield, matrices, c, light, overlay, outline) || slime$wheelShield(shield, matrices, c, light, overlay, outline) || slime$shapedShield(shield, matrices, c, light, overlay, outline) || slime$roundShield(shield, matrices, c, light, overlay, outline)) {
            matrices.popPose();
            ci.cancel();
            return;
        }
        var rt = model.renderType(shield.texture());
        c.submitModelPart(model.handle(), matrices, rt, light, overlay, null, false, false, slime$tint, null, outline);
        c.submitModelPart(model.plate(), matrices, rt, light, overlay, null, false, foil, slime$tint, null, outline);
        if (Cosmetics.shieldBothSides) c.submitCustomGeometry(matrices, rt, (e, vc) -> slime$backDesign(e, vc, light, overlay, slime$t));
        matrices.popPose();
        ci.cancel();
    }

    /**
     * ULTRA Fallen Angel / Phoenix: the preview page's feather shield (no plate, no handle). Page space (pixels, +y up,
     * front +z) maps onto the plate: y and z flip, the back of the fan sits on the plate's front face (z = -2 px).
     */
    private boolean slime$featherShield(ShieldArg shield, PoseStack matrices, SubmitNodeCollector c, int light, int overlay, int outline) {
        net.slimeclient.cosmetic.Cosmetics.Entry e = Cosmetics.shieldByTexture(shield.texture());
        int set = net.slimeclient.cosmetic.FeatherPack.setIndex(e);
        boolean ice = e != null && "ice".equals(e.set()), knight = e != null && "knight".equals(e.set());
        if (set < 0 && !ice && !knight) return false;
        if (ice) net.slimeclient.cosmetic.IcePack.flavor(e.flavor());
        org.joml.Matrix4f toModel = new org.joml.Matrix4f().translate(0, 0, -2 / 16f).scale(1 / 16f, -1 / 16f, -1 / 16f);
        // Ice Dragon: the dragon-scale shield with the dragon eye
        java.util.List<net.slimeclient.cosmetic.CompanionModel.Quad> quads = slime$tinted(knight ? net.slimeclient.cosmetic.KnightPack.shield(toModel) : ice
                ? net.slimeclient.cosmetic.IcePack.shield(net.slimeclient.cosmetic.NametagRenderer.time(), toModel)
                : net.slimeclient.cosmetic.FeatherPack.shield(set, net.slimeclient.cosmetic.NametagRenderer.time(), toModel));
        if (ice || knight) {
            // opaque parts culled (both windings come in), the glow around the eye see-through
            java.util.List<net.slimeclient.cosmetic.CompanionModel.Quad> opaque = new java.util.ArrayList<>();
            java.util.List<net.slimeclient.cosmetic.CompanionModel.Quad> clear = net.slimeclient.cosmetic.Shapes.seeThrough(quads, opaque);
            slime$quads(matrices, c, net.minecraft.client.renderer.RenderType.entityCutout(shield.texture()), opaque, light, overlay);
            slime$quads(matrices, c, net.minecraft.client.renderer.RenderType.entityTranslucent(shield.texture()), clear, light, overlay);
            return true;
        }
        var rt = net.minecraft.client.renderer.RenderType.entityCutout(shield.texture());
        c.submitCustomGeometry(matrices, rt, (pose, vc) -> {
            for (net.slimeclient.cosmetic.CompanionModel.Quad q : quads) {
                int l = q.bright ? 0xF000F0 : light;
                for (int i = 0; i < 4; i++) {
                    vc.addVertex(pose, q.pos[i * 3], q.pos[i * 3 + 1], q.pos[i * 3 + 2]).setColor(q.color).setUv(q.uv[i * 2], q.uv[i * 2 + 1])
                            .setOverlay(overlay).setLight(l).setNormal(pose, q.nx, q.ny, q.nz);
                }
            }
        });
        return true;
    }

    private static void slime$quads(PoseStack matrices, SubmitNodeCollector c, net.minecraft.client.renderer.RenderType rt,
                                    java.util.List<net.slimeclient.cosmetic.CompanionModel.Quad> quads, int light, int overlay) {
        if (quads.isEmpty()) return;
        c.submitCustomGeometry(matrices, rt, (pose, vc) -> {
            for (net.slimeclient.cosmetic.CompanionModel.Quad q : quads) {
                int l = q.bright ? 0xF000F0 : light;
                for (int i = 0; i < 4; i++) {
                    vc.addVertex(pose, q.pos[i * 3], q.pos[i * 3 + 1], q.pos[i * 3 + 2]).setColor(q.color).setUv(q.uv[i * 2], q.uv[i * 2 + 1])
                            .setOverlay(overlay).setLight(l).setNormal(pose, q.nx, q.ny, q.nz);
                }
            }
        });
    }

    /** Mythic: the round Lucky Wheel with its own 3D model. */
    private boolean slime$wheelShield(ShieldArg shield, PoseStack matrices, SubmitNodeCollector c, int light, int overlay, int outline) {
        if (!Cosmetics.shieldKind(shield.texture(), "wheel")) return false;
        var rt = net.minecraft.client.renderer.RenderType.entityTranslucent(shield.texture());
        c.submitModelPart(model.handle(), matrices, rt, light, overlay, null, false, false, slime$tint, null, outline);
        java.util.List<net.slimeclient.cosmetic.CompanionModel.Quad> quads = slime$tinted(net.slimeclient.cosmetic.WheelShield.build(net.slimeclient.cosmetic.NametagRenderer.time()));
        c.submitCustomGeometry(matrices, rt, (e, vc) -> {
            for (net.slimeclient.cosmetic.CompanionModel.Quad q : quads) {
                for (int i = 0; i < 4; i++) {
                    vc.addVertex(e, q.pos[i * 3], q.pos[i * 3 + 1], q.pos[i * 3 + 2]).setColor(q.color).setUv(q.uv[i * 2], q.uv[i * 2 + 1])
                            .setOverlay(overlay).setLight(q.bright ? 0xF000F0 : light).setNormal(e, q.nx, q.ny, q.nz);
                }
            }
        });
        return true;
    }

    /** Mythic: a plate in its own shape, extruded from its outline. */
    private boolean slime$shapedShield(ShieldArg shield, PoseStack matrices, SubmitNodeCollector c, int light, int overlay, int outline) {
        float[] shape = Cosmetics.shieldShape(shield.texture());
        if (shape == null) return false;
        var rt = net.minecraft.client.renderer.RenderType.entityTranslucent(shield.texture());
        c.submitModelPart(model.handle(), matrices, rt, light, overlay, null, false, false, slime$tint, null, outline);
        java.util.List<net.slimeclient.cosmetic.CompanionModel.Quad> quads = slime$tinted(net.slimeclient.cosmetic.ShapedShield.build(shape,
                Cosmetics.shieldStyle(shield.texture()), net.slimeclient.cosmetic.NametagRenderer.time()));
        c.submitCustomGeometry(matrices, rt, (e, vc) -> {
            for (net.slimeclient.cosmetic.CompanionModel.Quad q : quads) {
                for (int i = 0; i < 4; i++) {
                    vc.addVertex(e, q.pos[i * 3], q.pos[i * 3 + 1], q.pos[i * 3 + 2]).setColor(q.color).setUv(q.uv[i * 2], q.uv[i * 2 + 1])
                            .setOverlay(overlay).setLight(q.bright ? 0xF000F0 : light).setNormal(e, q.nx, q.ny, q.nz);
                }
            }
        });
        return true;
    }

    /** ULTRA: a round, glowing black hole with its own 3D model instead of the plate. */
    private boolean slime$roundShield(ShieldArg shield, PoseStack matrices, SubmitNodeCollector c, int light, int overlay, int outline) {
        if (!Cosmetics.roundShield(shield.texture())) return false;
        var rt = net.minecraft.client.renderer.RenderType.entityTranslucent(shield.texture());
        c.submitModelPart(model.handle(), matrices, rt, light, overlay, null, false, false, slime$tint, null, outline);
        java.util.List<net.slimeclient.cosmetic.CompanionModel.Quad> quads =
                slime$tinted(net.slimeclient.cosmetic.BlackHoleShield.build(net.slimeclient.cosmetic.NametagRenderer.time()));
        c.submitCustomGeometry(matrices, rt, (e, vc) -> {
            for (net.slimeclient.cosmetic.CompanionModel.Quad q : quads) {
                int l = q.bright ? 0xF000F0 : light;
                for (int i = 0; i < 4; i++) {
                    vc.addVertex(e, q.pos[i * 3], q.pos[i * 3 + 1], q.pos[i * 3 + 2]).setColor(q.color).setUv(q.uv[i * 2], q.uv[i * 2 + 1])
                            .setOverlay(overlay).setLight(l).setNormal(e, q.nx, q.ny, q.nz);
                }
            }
        });
        return true;
    }

    /**
     * "Design on Back": the plate's front texture (u 1–13, v 1–23) once more, just outside its back face
     * (z = -1 px, the side seen in first person) and mirrored so it reads the right way from behind.
     */
    private static void slime$backDesign(PoseStack.Pose e, com.mojang.blaze3d.vertex.VertexConsumer vc, int light, int overlay, int tint) {
        float x0 = -6 / 16f, x1 = 6 / 16f, y0 = -11 / 16f, y1 = 11 / 16f, z = -0.98f / 16f;
        float u0 = 1 / 64f, u1 = 13 / 64f, v0 = 1 / 64f, v1 = 23 / 64f;
        slime$vertex(vc, e, x0, y0, z, u1, v0, light, overlay, tint);
        slime$vertex(vc, e, x1, y0, z, u0, v0, light, overlay, tint);
        slime$vertex(vc, e, x1, y1, z, u0, v1, light, overlay, tint);
        slime$vertex(vc, e, x0, y1, z, u1, v1, light, overlay, tint);
    }

    private static void slime$vertex(com.mojang.blaze3d.vertex.VertexConsumer vc, PoseStack.Pose e, float x, float y, float z,
                                     float u, float v, int light, int overlay, int tint) {
        vc.addVertex(e, x, y, z).setColor(net.slimeclient.compat.ShieldStatusCompat.mul(0xFFFFFFFF, tint)).setUv(u, v).setOverlay(overlay).setLight(light).setNormal(e, 0, 0, 1);
    }

    /** Shield Status draws shields itself and hands cosmetic ones back here (ShieldStatusSubmitterMixin). */
    public boolean slimeDrawCosmetic(DataComponentMap arg, ItemDisplayContext mode, PoseStack matrices,
                                     net.minecraft.client.renderer.MultiBufferSource buffers, int light, int overlay, boolean foil) {
        CallbackInfo ci = new CallbackInfo("render", true);
        slime$customShield(arg, mode, matrices, buffers, light, overlay, foil, ci);
        return ci.isCancelled();
    }

    @Inject(method = "<init>", at = @At("RETURN"))
    private void slime$rememberDrawer(CallbackInfo ci) {
        net.slimeclient.compat.ShieldStatusCompat.drawer = this;
    }

    /** Shield Status colour on 3D shield parts (copies: the built quads may be cached). */
    @org.spongepowered.asm.mixin.Unique
    private java.util.List<net.slimeclient.cosmetic.CompanionModel.Quad> slime$tinted(java.util.List<net.slimeclient.cosmetic.CompanionModel.Quad> in) {
        int t = slime$tint;
        if (t == -1 || in == null) return in;
        java.util.List<net.slimeclient.cosmetic.CompanionModel.Quad> out = new java.util.ArrayList<>(in.size());
        for (net.slimeclient.cosmetic.CompanionModel.Quad q : in) {
            net.slimeclient.cosmetic.CompanionModel.Quad c = new net.slimeclient.cosmetic.CompanionModel.Quad();
            System.arraycopy(q.pos, 0, c.pos, 0, 12);
            System.arraycopy(q.uv, 0, c.uv, 0, 8);
            c.color = net.slimeclient.compat.ShieldStatusCompat.mul(q.color, t);
            c.bright = q.bright;
            c.nx = q.nx; c.ny = q.ny; c.nz = q.nz;
            out.add(c);
        }
        return out;
    }

    /** Shield Status colour on an Apex shield (the ApexOut is new for every draw). */
    @org.spongepowered.asm.mixin.Unique
    private void slime$tintApex(net.slimeclient.cosmetic.ApexOut o) {
        int t = slime$tint;
        if (t == -1) return;
        for (net.slimeclient.cosmetic.ApexOut.Batch b : o.batches) {
            for (int i = 0; i < b.n && i < b.col.length; i++) b.col[i] = net.slimeclient.compat.ShieldStatusCompat.mul(b.col[i], t);
        }
    }
}
