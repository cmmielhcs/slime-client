package net.slimeclient.cosmetic;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.slimeclient.compat.SubmitNodeCollector;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.module.impl.VisualModules;

import java.util.ArrayList;
import java.util.List;

/**
 * Target module: a glowing ring with a soft light veil at the target's feet and crystals orbiting it (the outline
 * itself is the vanilla glow effect, see MinecraftClientMixin / EntityMixin).
 */
public final class TargetRenderer {
    private TargetRenderer() {}

    public static void register() {
        // the pose stack and buffers may be left out in 1.21.5: positions are camera-relative, the camera turn is in the model-view matrix
        net.slimeclient.platform.Hooks.BEFORE_ENTITIES.add((slimeM, slimeQ) -> render(slimeM != null ? slimeM : new PoseStack(),
                new SubmitNodeCollector(slimeQ != null ? slimeQ : net.minecraft.client.Minecraft.getInstance().renderBuffers().bufferSource())));
    }

    private static int argb(int rgb, float a) {
        return ((int) (Math.max(0, Math.min(1, a)) * 255) << 24) | (rgb & 0xFFFFFF);
    }

    /** Quad corners (x, y, z) with one colour per corner. */
    private record Q(float[] p, int[] c) {}

    private static void quad(List<Q> out, float[] p, int c0, int c1, int c2, int c3) {
        out.add(new Q(p, new int[]{c0, c1, c2, c3}));
    }

    private static void render(PoseStack m, SubmitNodeCollector c) {
        VisualModules.Target t = ModuleManager.TARGET;
        if (m == null || c == null || t == null || !t.isEnabled() || t.target == null || !net.slimeclient.util.Visibility.visible(t.target)) return;
        Minecraft mc = Minecraft.getInstance();
        LivingEntity e = t.target;
        float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        Vec3 pos = e.getPosition(pt), cam = mc.gameRenderer.getMainCamera().getPosition();
        float time = NametagRenderer.time() * t.speed.get().floatValue(), size = t.size.get().floatValue();
        float w = e.getBbWidth(), h = e.getBbHeight();
        List<Q> add = new ArrayList<>();
        List<CompanionModel.Quad> solid = new ArrayList<>();

        if (t.ring.on()) {
            float r = w * 0.75f + 0.35f * size, band = 0.07f * size;
            int seg = 56;
            for (int i = 0; i < seg; i++) {
                float a0 = (float) (i * Math.PI * 2 / seg), a1 = (float) ((i + 1) * Math.PI * 2 / seg);
                int col0 = t.ringColor.argb(i / (float) seg), col1 = t.ringColor.argb((i + 1) / (float) seg);
                float p0 = 0.55f + 0.45f * (float) Math.sin(a0 * 3 - time * 4), p1 = 0.55f + 0.45f * (float) Math.sin(a1 * 3 - time * 4);
                float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0), c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
                // the ring itself, lying on the ground
                quad(add, new float[]{c0 * (r - band), 0.03f, s0 * (r - band), c1 * (r - band), 0.03f, s1 * (r - band), c1 * (r + band), 0.03f, s1 * (r + band),
                        c0 * (r + band), 0.03f, s0 * (r + band)}, argb(col0, p0), argb(col1, p1), argb(col1, p1), argb(col0, p0));
                // a light veil rising from it and fading out
                float vh = 0.45f + 0.15f * (float) Math.sin(time * 2);
                quad(add, new float[]{c0 * r, 0.03f, s0 * r, c1 * r, 0.03f, s1 * r, c1 * r, vh, s1 * r, c0 * r, vh, s0 * r},
                        argb(col0, 0.4f * p0), argb(col1, 0.4f * p1), argb(col1, 0), argb(col0, 0));
            }
        }
        if (t.crystals.on()) {
            int n = (int) Math.round(t.crystalCount.get());
            float rr = w * 0.8f + 0.45f * size;
            for (int i = 0; i < n; i++) {
                float ang = time * 1.6f + (float) (i * Math.PI * 2 / n);
                float y = h * 0.55f + (float) Math.sin(time * 2 + i * 1.7) * 0.15f * h;
                float x = (float) Math.cos(ang) * rr, z = (float) Math.sin(ang) * rr;
                int col = t.crystalColor.argb(i / (float) n);
                float cs = 0.13f * size;
                // the crystal: a glowing rotated cube with a bright core, like an end crystal
                List<CompanionModel.Quad> cube = new ArrayList<>();
                AuraFx.cube(cube, x, y, z, cs, cs * 1.5f, cs, time * 2.1f, time * 3.1f + i, (float) Math.PI / 4, col);
                for (CompanionModel.Quad q : cube) quad(add, q.pos.clone(), argb(col, 0.85f), argb(col, 0.85f), argb(col, 0.5f), argb(col, 0.5f));
                AuraFx.cube(solid, x, y, z, cs * 0.45f, cs * 0.7f, cs * 0.45f, -time * 2.5f, time * 1.7f, 0.3f, 0xFFFFFFFF);
                // a fading trail along the orbit
                for (int k = 1; k <= 8; k++) {
                    float a0 = ang - k * 0.09f, a1 = ang - (k - 1) * 0.09f, th = cs * 0.35f * (1 - k / 9f);
                    float x0 = (float) Math.cos(a0) * rr, z0 = (float) Math.sin(a0) * rr, x1 = (float) Math.cos(a1) * rr, z1 = (float) Math.sin(a1) * rr;
                    float al0 = 0.55f * (1 - k / 8f), al1 = 0.55f * (1 - (k - 1) / 8f);
                    quad(add, new float[]{x0, y - th, z0, x1, y - th, z1, x1, y + th, z1, x0, y + th, z0}, argb(col, al0), argb(col, al1), argb(col, al1), argb(col, al0));
                }
            }
        }
        m.pushPose();
        m.translate(pos.x - cam.x, pos.y - cam.y, pos.z - cam.z);
        if (!add.isEmpty()) c.submitCustomGeometry(m, RenderType.dragonRays(), (pose, vc) -> {
            for (Q q : add) {
                AuraTextures.light(vc, pose, q.p, 0, q.c, 0);
            }
        });
        if (!solid.isEmpty()) c.submitCustomGeometry(m, RenderType.entityTranslucent(AuraTextures.white()), (pose, vc) -> {
            for (CompanionModel.Quad q : solid) {
                for (int k = 0; k < 4; k++) {
                    vc.addVertex(pose, q.pos[k * 3], q.pos[k * 3 + 1], q.pos[k * 3 + 2]).setColor(q.color).setUv(0.5f, 0.5f)
                            .setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, 0, 1, 0);
                }
            }
        });
        m.popPose();
    }
}
