package net.slimeclient.cosmetic;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Items;
import net.slimeclient.module.ModuleManager;
import org.joml.Vector3f;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Draws animated wings (flapping) and bandanas (fluttering tails) on players. */
public class CosmeticFeatureRenderer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private static final float PX = 1f / 16f;
    /** Packed light for block light 15, sky light 15 – glowing wings ignore darkness. */
    private static final int FULL_BRIGHT = 0xF000F0;

    public CosmeticFeatureRenderer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> ctx) {
        super(ctx);
    }

    @Override
    public void render(PoseStack m, MultiBufferSource vcp, int light, AbstractClientPlayer p,
                       float limbAngle, float limbDistance, float tickDelta, float age, float headYaw, float headPitch) {
        if (p.isInvisible()) return;
        Cosmetics.Look look = Cosmetics.lookFor(p.getUUID());
        if (look == null) return;
        WingState s = WINGS.computeIfAbsent(p.getUUID(), k -> new WingState());
        long now = System.nanoTime();
        float dt = s.last == 0 ? 0 : Math.min(0.1f, (now - s.last) / 1e9f);
        s.last = now;
        if (WINGS.size() > 128) WINGS.entrySet().removeIf(en -> now - en.getValue().last > 30_000_000_000L);
        // movement speed changes once per tick; ease it so the animations don't step
        double mx = p.getX() - p.xo, mz = p.getZ() - p.zo;
        float target = (float) Math.min(1.0, Math.sqrt(mx * mx + mz * mz) * 3.5);
        s.move += (target - s.move) * (1f - (float) Math.exp(-dt * 6f));
        s.tailPhase = (s.tailPhase + dt * (4.4f + s.move * 7f)) % (Math.PI * 2000);
        boolean wingsOn = look.wings() != null && !p.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA);
        boolean angel = wingsOn && "angelkit".equals(look.wings().kind()) && look.wings().set() != null;
        if (angel) renderAngelWings(m, vcp, light, p, look.wings(), s, dt, tickDelta);
        else if (wingsOn) renderWings(m, vcp, light, p, look.wings(), s, dt);
        if (s.angel != null && s.angel.shed != null && !s.angel.shed.isEmpty() && !angel) {
            // wings taken off: the loose feathers still finish falling
            s.angel.shed.update(dt, s.angelSet, s.angel, clock(), s.move, p.getX(), p.getY(), p.getZ(), p.yBodyRot, 0);
            renderShed(m, vcp, light, p, s, tickDelta);
        }
        // ULTRA devil wings shed black feathers while sprinting (Nightshade fewer); they stay in the world behind you
        String wk = wingsOn ? look.wings().kind() : null;
        boolean devil = "devil".equals(wk) || "feathered".equals(wk);
        if (devil || (s.feathers != null && !s.feathers.isEmpty())) {
            if (s.feathers == null) s.feathers = new DevilFeathers();
            if (devil) s.featherTex = "feathered".equals(wk) ? NIGHT_FEATHER : FEATHER;
            float bodyYaw = Mth.rotLerp(tickDelta, p.yBodyRotO, p.yBodyRot);
            s.feathers.update(dt, p.getX(), p.getY(), p.getZ(), bodyYaw, devil && (p.isSprinting() || DevilFeathers.forceEmit) && !p.isSwimming(), devil ? look.wings().scale() : 1,
                    (float) (p.getX() - p.xo) * 20, (float) (p.getZ() - p.zo) * 20, "feathered".equals(wk) ? 6 : 18);
            if (net.minecraft.client.Minecraft.getInstance().screen == null) renderFeathers(m, vcp, light, p, s.feathers, s.featherTex, tickDelta, bodyYaw);
        }
        if (look.bandana() != null && "angelhalo".equals(look.bandana().kind()) && look.bandana().set() != null) renderHalo(m, vcp, light, look.bandana());
        else if (look.bandana() != null) renderBandana(m, vcp, light, look.bandana(), (float) s.tailPhase, s.move, wearsHelmet(p));
        if (look.aura() != null) renderAura(m, vcp, p, look.aura(), tickDelta);
        if (look.companion() != null && look.companion().kind() != null) {
            renderCompanion(m, vcp, light, p, look.companion(), look.companionLeft(), s.move);
        }
    }

    // ------------------------------------------------------------------ companions
    /** Seconds on a clock that never runs out of float precision. */
    private static float clock() {
        return (System.nanoTime() % 3_600_000_000_000L) / 1e9f;
    }

    /** On the shoulder or flying beside the head; model space: +x is the player's left, -y is up. */
    private void renderCompanion(PoseStack m, MultiBufferSource vcp, int light, AbstractClientPlayer p,
                                 Cosmetics.Entry companion, boolean left, float move) {
        String kind = companion.kind();
        boolean shoulder = CompanionModel.onShoulder(kind);
        boolean flying = p.getAbilities().flying || p.isFallFlying();
        float side = left ? 1 : -1;
        m.pushPose();
        getParentModel().body.translateAndRotate(m);
        m.translate(side * CompanionModel.sideOffset(kind) * PX, shoulder ? 0 : -9 * PX, (shoulder ? 0.3f : 1.5f) * PX);
        VertexConsumer vc = vcp.getBuffer(RenderType.entityTranslucent(companion.texture()));
        PoseStack.Pose e = m.last();
        for (CompanionModel.Quad q : CompanionModel.build(kind, clock(), move, flying, p.getUUID().hashCode())) {
            int l = q.bright ? FULL_BRIGHT : light;
            for (int i = 0; i < 4; i++) {
                vc.addVertex(e, q.pos[i * 3], q.pos[i * 3 + 1], q.pos[i * 3 + 2]).setColor(q.color).setUv(q.uv[i * 2], q.uv[i * 2 + 1])
                        .setOverlay(OverlayTexture.NO_OVERLAY).setLight(l).setNormal(e, q.nx, q.ny, q.nz);
            }
        }
        m.popPose();
    }

    /** A visible armor helmet: the bandana then sits on top of it instead of disappearing inside. */
    private static boolean wearsHelmet(AbstractClientPlayer p) {
        return p.getItemBySlot(EquipmentSlot.HEAD).getItem() instanceof ArmorItem a
                && a.getEquipmentSlot() == EquipmentSlot.HEAD
                && !ModuleManager.HIDE_ARMOR.hides(p, EquipmentSlot.HEAD);
    }

    // ------------------------------------------------------------------ wings
    /** Texture split between the inner and outer wing part (matches the generator's ELBOW). */
    private static final float ELBOW = 0.42f;
    private static final Map<UUID, WingState> WINGS = new HashMap<>();

    /** Per-player flap state; everything eases toward its target so speed changes never jump. */
    private static final class WingState {
        double phase, tailPhase;
        float speed = 1.6f, amp = 6f, spread = 16f, fold = 24f, move;
        long last;
        DevilFeathers feathers;
        net.minecraft.resources.ResourceLocation featherTex;
        AngelKit.WingState angel;
        String angelSet;
        net.minecraft.resources.ResourceLocation angelTex;
    }

    // ------------------------------------------------------------------ AngelKit sets (Fallen Angel, Phoenix, The Chosen One)
    /** The rotation that turns a world-aligned billboard toward the viewer while a GUI preview draws the player (else null). */
    public static org.joml.Quaternionf guiBillboard;

    private static void emit(VertexConsumer vc, PoseStack.Pose e, java.util.List<CompanionModel.Quad> quads, int light) {
        for (CompanionModel.Quad q : quads) {
            int l = q.bright ? FULL_BRIGHT : light;
            for (int i = 0; i < 4; i++) {
                vc.addVertex(e, q.pos[i * 3], q.pos[i * 3 + 1], q.pos[i * 3 + 2]).setColor(q.color).setUv(q.uv[i * 2], q.uv[i * 2 + 1])
                        .setOverlay(OverlayTexture.NO_OVERLAY).setLight(l).setNormal(e, q.nx, q.ny, q.nz);
            }
        }
    }

    private void renderAngelWings(PoseStack m, MultiBufferSource vcp, int light, AbstractClientPlayer p,
                                  Cosmetics.Entry wings, WingState s, float dt, float tickDelta) {
        String set = wings.set();
        if (s.angel == null || !set.equals(s.angelSet)) {
            AngelKit.WingState old = s.angel;
            s.angel = new AngelKit.WingState();
            if (old != null) s.angel.shed = old.shed;
        }
        s.angelSet = set;
        s.angelTex = wings.texture();
        float bodyYaw = Mth.rotLerp(tickDelta, p.yBodyRotO, p.yBodyRot);
        float t = clock();
        AngelKit.step(s.angel, set, s.move, (float) (p.getY() * 16), (float) Math.toRadians(bodyYaw), dt);
        boolean cape = p.getSkin().capeTexture() != null && p.isModelPartShown(net.minecraft.world.entity.player.PlayerModelPart.CAPE);
        java.util.List<CompanionModel.Quad> quads = new java.util.ArrayList<>();
        // with a cape the wings sprout from just behind it
        org.joml.Matrix4f base = new org.joml.Matrix4f().translate(0, 0, cape ? 1.3f * PX : 0).mul(AngelKit.bodyBase());
        AngelKit.wings(quads, base, set, s.angel, t, s.move, 0, 0);
        m.pushPose();
        getParentModel().body.translateAndRotate(m);
        emit(vcp.getBuffer(RenderType.entityCutoutNoCull(wings.texture())), m.last(), quads, light);
        m.popPose();
        // Fallen Angel and Phoenix always lose a feather / spark now and then (more when moving), The Chosen One while sprinting
        float rate;
        if ("chosen".equals(set)) rate = (p.isSprinting() || DevilFeathers.forceEmit) && !p.isSwimming() ? 16 : 0;
        else rate = 7 + 9 * s.move;
        if (s.angel.shed == null) s.angel.shed = new FeatherShed();
        s.angel.shed.update(dt, set, s.angel, t, s.move, p.getX(), p.getY(), p.getZ(), bodyYaw, rate);
        renderShed(m, vcp, light, p, s, tickDelta);
    }

    /** The loose feathers, in the world-aligned frame at the feet (see renderFeathers). */
    private void renderShed(PoseStack m, MultiBufferSource vcp, int light, AbstractClientPlayer p, WingState s, float tickDelta) {
        if (net.minecraft.client.Minecraft.getInstance().screen != null || s.angelTex == null) return;
        float bodyYaw = Mth.rotLerp(tickDelta, p.yBodyRotO, p.yBodyRot);
        m.pushPose();
        worldAligned(m, bodyYaw);
        var pos = p.getPosition(tickDelta);
        emit(vcp.getBuffer(RenderType.entityTranslucent(s.angelTex)), m.last(),
                s.angel.shed.quads(pos.x, pos.y, pos.z, AngelKit.glows(s.angelSet)), light);
        m.popPose();
    }

    /** Undoes the living-entity transforms: back to a world-aligned frame (blocks, +y up) at the player's feet. */
    private static void worldAligned(PoseStack m, float bodyYaw) {
        m.translate(0, 1.501f, 0);
        m.scale(1 / 0.9375f, 1 / 0.9375f, 1 / 0.9375f);
        m.scale(-1, -1, 1);
        m.mulPose(Axis.YP.rotationDegrees(-(180f - bodyYaw)));
    }

    /** Broken halo (Fallen Angel) or flame ring (Phoenix) floating above the head. */
    private void renderHalo(PoseStack m, MultiBufferSource vcp, int light, Cosmetics.Entry halo) {
        java.util.List<CompanionModel.Quad> quads = new java.util.ArrayList<>();
        AngelKit.halo(quads, AngelKit.headBase(), halo.set(), clock());
        m.pushPose();
        getParentModel().head.translateAndRotate(m);
        emit(vcp.getBuffer(RenderType.entityCutoutNoCull(halo.texture())), m.last(), quads, light);
        m.popPose();
    }

    // ------------------------------------------------------------------ auras
    /** Aura loop: 40 frames over 4 s, a camera-facing glow around the body (additive, like the preview's shader). */
    private static final int AURA_FRAMES = 40;
    private static final float AURA_W = 44, AURA_H = 48, AURA_Y = 18, AURA_FRONT = 4.5f;

    private void renderAura(PoseStack m, MultiBufferSource vcp, AbstractClientPlayer p, Cosmetics.Entry aura, float tickDelta) {
        net.minecraft.resources.ResourceLocation[] tex = aura.textures();
        net.minecraft.resources.ResourceLocation frame = tex[(int) ((System.currentTimeMillis() / 100) % Math.min(AURA_FRAMES, tex.length))];
        float bodyYaw = Mth.rotLerp(tickDelta, p.yBodyRotO, p.yBodyRot);
        float s = 0.9375f / 16f;
        m.pushPose();
        worldAligned(m, bodyYaw);
        m.translate(0, AURA_Y * s, 0);
        org.joml.Quaternionf rot = guiBillboard != null ? guiBillboard
                : net.minecraft.client.Minecraft.getInstance().getEntityRenderDispatcher().cameraOrientation();
        m.mulPose(rot);
        m.translate(0, 0, AURA_FRONT * s);
        VertexConsumer vc = vcp.getBuffer(RenderType.eyes(frame));
        PoseStack.Pose e = m.last();
        float x = AURA_W / 2 * s, y = AURA_H / 2 * s;
        // both windings: the plane is seen from whichever side the billboard ends up facing
        quad(vc, e, -x, y, 0, x, y, 0, x, -y, 0, -x, -y, 0, 0, 0, 1, 0, 1, 1, 0, 1, FULL_BRIGHT, 0, 0, 1);
        quad(vc, e, -x, -y, 0, x, -y, 0, x, y, 0, -x, y, 0, 0, 1, 1, 1, 1, 0, 0, 0, FULL_BRIGHT, 0, 0, -1);
        m.popPose();
    }

    private static final net.minecraft.resources.ResourceLocation FEATHER =
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(net.slimeclient.SlimeClient.MOD_ID, "textures/cosmetic/wings/devil_feather.png");
    private static final net.minecraft.resources.ResourceLocation NIGHT_FEATHER =
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(net.slimeclient.SlimeClient.MOD_ID, "textures/cosmetic/wings/nightshade_feather.png");
    /** Sprite sheet the 3D Nightshade feathers are built from. */
    private static final net.minecraft.resources.ResourceLocation NIGHT_FEATHERS =
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(net.slimeclient.SlimeClient.MOD_ID, "textures/cosmetic/wings/nightshade_feathers.png");

    /**
     * Feathers are simulated in world space. The feature renderer's matrix is already in the player's
     * model space, so undo the living-entity transforms (in reverse order) to get back to a world-aligned
     * frame at the player's feet: translate(0,-1.501,0), scale(0.9375), scale(-1,-1,1), rotateY(180 - bodyYaw).
     */
    private void renderFeathers(PoseStack m, MultiBufferSource vcp, int light, AbstractClientPlayer p,
                                DevilFeathers feathers, net.minecraft.resources.ResourceLocation tex, float tickDelta, float bodyYaw) {
        m.pushPose();
        m.translate(0, 1.501f, 0);
        m.scale(1 / 0.9375f, 1 / 0.9375f, 1 / 0.9375f);
        m.scale(-1, -1, 1);
        m.mulPose(Axis.YP.rotationDegrees(-(180f - bodyYaw)));
        var pos = p.getPosition(tickDelta);
        VertexConsumer vc = vcp.getBuffer(RenderType.entityTranslucent(tex != null ? tex : FEATHER));
        PoseStack.Pose e = m.last();
        for (CompanionModel.Quad q : feathers.quads(pos.x, pos.y, pos.z)) {
            for (int i = 0; i < 4; i++) {
                vc.addVertex(e, q.pos[i * 3], q.pos[i * 3 + 1], q.pos[i * 3 + 2]).setColor(q.color).setUv(q.uv[i * 2], q.uv[i * 2 + 1])
                        .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(e, q.nx, q.ny, q.nz);
            }
        }
        m.popPose();
    }

    private void renderWings(PoseStack m, MultiBufferSource vcp, int light, AbstractClientPlayer p,
                             Cosmetics.Entry wings, WingState s, float dt) {
        boolean flying = p.getAbilities().flying || p.isFallFlying() || (!p.onGround() && !p.isInWater() && p.getDeltaMovement().y < -0.25);
        float speed = s.move;
        float k = 1f - (float) Math.exp(-dt * 3.5f);
        s.speed += ((flying ? 7.2f : 1.7f + speed * 2.2f) - s.speed) * k;   // radians per second
        s.amp += ((flying ? 30f : 6f + speed * 7f) - s.amp) * k;           // degrees
        s.spread += ((flying ? 26f : 14f) - s.spread) * k;
        s.fold += ((flying ? 6f : 26f) - s.fold) * k;                      // tips tuck in at rest
        s.phase = (s.phase + dt * s.speed) % (Math.PI * 2000);

        int l = wings.glow() ? FULL_BRIGHT : light;
        boolean feathered = "feathered".equals(wings.kind());
        VertexConsumer vc = vcp.getBuffer(RenderType.entityTranslucent(wings.texture()));
        // with a cape the wings sprout from behind it, otherwise the cape would cover them (mini wings above all)
        boolean cape = p.getSkin().capeTexture() != null && p.isModelPartShown(net.minecraft.world.entity.player.PlayerModelPart.CAPE);
        float sc = wings.scale(); // mini wings: same wing, smaller, still anchored at the shoulder blades
        m.pushPose();
        getParentModel().body.translateAndRotate(m);
        if ("devil".equals(wings.kind())) {
            // ULTRA: two pairs – big wings sweeping up, a smaller pair below angled down, flapping a beat later
            wingPair(m, vc, s, l, wings.sheer(), sc * 1.12f, 0, -16f, 0, 0, cape, false);
            wingPair(m, vc, s, l, wings.sheer(), sc * 0.74f, 5.5f * PX * sc, 30f, 0.9f, 10f, cape, false);
        } else {
            wingPair(m, vc, s, l, wings.sheer(), sc, 0, -8f, 0, 0, cape, false);
            if (feathered) {
                // Nightshade: the painted wing is the closed base, rows of single 3D feathers stand off it
                VertexConsumer fv = vcp.getBuffer(RenderType.entityTranslucent(NIGHT_FEATHERS));
                wingPair(m, fv, s, l, wings.sheer(), sc, 0, -8f, 0, 0, cape, true);
            }
        }
        m.popPose();
    }

    /** One left + right pair. {@code roll} tilts the wings up (negative) or down, {@code lag} delays the flap (radians). */
    private void wingPair(PoseStack m, VertexConsumer vc, WingState s, int l, boolean sheer, float sc, float rootY, float roll,
                          float lag, float spreadAdd, boolean cape, boolean feathered) {
        float flap = (float) Math.sin(s.phase - lag) * s.amp;
        // the tip trails the inner wing, which gives the flap a whip-like follow-through
        float tip = s.fold + (float) Math.sin(s.phase - lag - 0.9) * s.amp * 0.55f;
        float w = 22f * PX * sc, wi = w * ELBOW, wo = w - wi, top = -9f * PX * sc, bottom = 11f * PX * sc;
        // the membrane catches the air: it bulges more on the stroke and relaxes at the turn
        float billow = (1.6f + 0.6f * (float) Math.cos(s.phase - lag) * s.amp / 30f) * PX * sc, thick = 0.8f * PX * sc;
        float rootZ = (cape ? 3.4f : 2.2f) * PX + thick / 2;
        for (int side = -1; side <= 1; side += 2) {
            m.pushPose();
            m.translate(side * 1.2f * PX, 2.5f * PX + rootY, rootZ);
            m.mulPose(Axis.YP.rotationDegrees(-side * (s.spread + spreadAdd + flap)));
            m.mulPose(Axis.ZP.rotationDegrees(side * roll));
            float time = NametagRenderer.time();
            wingPart(vc, m.last(), feathered ? WingModel.feathered(side, wi, top, bottom, false, time)
                    : WingModel.part(side, wi, top, bottom, 0, ELBOW, billow, thick, sheer), l);
            m.translate(side * wi, 0, 0);
            m.mulPose(Axis.YP.rotationDegrees(-side * tip));
            wingPart(vc, m.last(), feathered ? WingModel.feathered(side, wo, top, bottom, true, time)
                    : WingModel.part(side, wo, top, bottom, ELBOW, 1, billow * 1.3f, thick, sheer), l);
            m.popPose();
        }
    }

    private static void wingPart(VertexConsumer vc, PoseStack.Pose e, java.util.List<WingModel.Quad> quads, int light) {
        for (WingModel.Quad q : quads) {
            for (int i = 0; i < 4; i++) {
                vc.addVertex(e, q.pos[i * 3], q.pos[i * 3 + 1], q.pos[i * 3 + 2]).setColor(q.color).setUv(q.uv[i * 2], q.uv[i * 2 + 1])
                        .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(e, q.nrm[i * 3], q.nrm[i * 3 + 1], q.nrm[i * 3 + 2]);
            }
        }
    }

    // ------------------------------------------------------------------ bandana
    /** Helmet half-width is 5 px; 4.62 px × 1.115 ≈ 5.15 px clears it without floating. */
    private static final float HELMET_SCALE = 1.115f;

    /** {@code phase} is the eased flutter phase (radians), {@code speed} the eased movement 0..1. */
    private void renderBandana(PoseStack m, MultiBufferSource vcp, int light, Cosmetics.Entry bandana, float phase, float speed,
                               boolean helmet) {
        if ("halo".equals(bandana.kind()) || "firering".equals(bandana.kind()) || "chip".equals(bandana.kind())) {
            // mythic: a 3D halo, ring of fire or poker chip instead of a bandana
            m.pushPose();
            getParentModel().head.translateAndRotate(m);
            VertexConsumer fx = vcp.getBuffer(RenderType.entityTranslucent(bandana.texture()));
            PoseStack.Pose fe = m.last();
            for (CompanionModel.Quad q : HeadFx.build(bandana.kind(), NametagRenderer.time(), helmet)) {
                for (int i = 0; i < 4; i++) {
                    fx.addVertex(fe, q.pos[i * 3], q.pos[i * 3 + 1], q.pos[i * 3 + 2]).setColor(q.color).setUv(q.uv[i * 2], q.uv[i * 2 + 1])
                            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(fe, q.nx, q.ny, q.nz);
                }
            }
            m.popPose();
            return;
        }
        VertexConsumer vc = vcp.getBuffer(RenderType.entityCutoutNoCull(bandana.texture()));
        float r = 4.62f * PX, y0 = -7.2f * PX, y1 = -5.1f * PX;
        float v0 = 0, v1 = 8 / 32f;
        m.pushPose();
        getParentModel().head.translateAndRotate(m);
        // a helmet is drawn 1 px larger than the head on every side; grow the whole bandana just past it
        if (helmet) m.scale(HELMET_SCALE, HELMET_SCALE, HELMET_SCALE);
        PoseStack.Pose e = m.last();
        // band: front, right, back, left (u quarters of the strip)
        box(vc, e, -r, y0, -r, r, y1, -r, 0f, 0.25f, v0, v1, light);
        box(vc, e, -r, y0, r, -r, y1, -r, 0.25f, 0.5f, v0, v1, light);
        box(vc, e, r, y0, r, -r, y1, r, 0.5f, 0.75f, v0, v1, light);
        box(vc, e, r, y0, -r, r, y1, r, 0.75f, 1f, v0, v1, light);

        // knot
        float kz0 = r, kz1 = r + 1.1f * PX, kx = 1.1f * PX, ky0 = -6.9f * PX, ky1 = -5.3f * PX;
        float ku0 = 16 / 64f, ku1 = 32 / 64f, kv0 = 8 / 32f, kv1 = 16 / 32f;
        boolean hole = "blackhole".equals(bandana.kind());
        // ULTRA: the knot box shows the black core (the glowing disk around it is added at the end)
        if (hole) { ku0 = 32 / 64f; ku1 = 40 / 64f; kv0 = 16 / 32f; kv1 = 24 / 32f; }
        box(vc, e, -kx, ky0, kz1, kx, ky1, kz1, ku0, ku1, kv0, kv1, light);
        box(vc, e, -kx, ky0, kz0, -kx, ky1, kz1, ku0, ku1, kv0, kv1, light);
        box(vc, e, kx, ky0, kz0, kx, ky1, kz1, ku0, ku1, kv0, kv1, light);
        quad(vc, e, -kx, ky0, kz0, kx, ky0, kz0, kx, ky0, kz1, -kx, ky0, kz1, ku0, kv0, ku1, kv0, ku1, kv1, ku0, kv1, light, 0, -1, 0);
        quad(vc, e, -kx, ky1, kz0, kx, ky1, kz0, kx, ky1, kz1, -kx, ky1, kz1, ku0, kv0, ku1, kv0, ku1, kv1, ku0, kv1, light, 0, 1, 0);

        // two tails, four segments each, fluttering in the wind
        for (int side = -1; side <= 1; side += 2) {
            m.pushPose();
            m.translate(side * 0.5f * PX, -6.1f * PX, kz1);
            m.mulPose(Axis.ZP.rotationDegrees(side * -16f));
            float segLen = 1.05f * PX, half = 0.6f * PX;
            for (int i = 0; i < 4; i++) {
                float wave = Mth.sin(phase + i * 0.9f + side * 1.3f) * (6f + speed * 14f);
                float angle = (i == 0 ? 18f + speed * 40f : 0f) + wave * (0.4f + i * 0.25f);
                m.mulPose(Axis.XP.rotationDegrees(angle));
                PoseStack.Pose te = m.last();
                float tv0 = (8 + i * 6) / 32f, tv1 = (8 + (i + 1) * 6) / 32f;
                quad(vc, te, -half, 0, 0, half, 0, 0, half, segLen, 0, -half, segLen, 0,
                        0f, tv0, 16 / 64f, tv0, 16 / 64f, tv1, 0f, tv1, light, 0, 0, 1);
                m.translate(0, segLen, 0);
            }
            m.popPose();
        }
        if (hole) {
            // the knot's accretion disk glows and needs blending, so it goes into its own (translucent) buffer last
            VertexConsumer glow = vcp.getBuffer(RenderType.entityTranslucent(bandana.texture()));
            PoseStack.Pose ke = m.last();
            for (CompanionModel.Quad q : BandanaHole.build(0, (ky0 + ky1) / 2, kz1 + 0.6f * PX, NametagRenderer.time())) {
                for (int i = 0; i < 4; i++) {
                    glow.addVertex(ke, q.pos[i * 3], q.pos[i * 3 + 1], q.pos[i * 3 + 2]).setColor(q.color).setUv(q.uv[i * 2], q.uv[i * 2 + 1])
                            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(ke, q.nx, q.ny, q.nz);
                }
            }
        }
        m.popPose();
    }

    /** Vertical face from (x0,y0,z0) to (x1,y1,z1) – the two corners share a vertical edge pair. */
    private static void box(VertexConsumer vc, PoseStack.Pose e, float x0, float y0, float z0, float x1, float y1, float z1,
                            float u0, float u1, float v0, float v1, int light) {
        Vector3f n = new Vector3f(z1 - z0, 0, x0 - x1);
        if (n.lengthSquared() > 0) n.normalize();
        quad(vc, e, x0, y0, z0, x1, y0, z1, x1, y1, z1, x0, y1, z0, u0, v0, u1, v0, u1, v1, u0, v1, light, n.x, n.y, n.z);
    }

    /** Flat quad in the XY plane (z = 0) used for wings. */
    private static void quad(VertexConsumer vc, PoseStack.Pose e, float ax, float ay, float bx, float by, float cx, float cy,
                             float dx, float dy, float u0, float v0, float u1, float v1, float u2, float v2, float u3, float v3, int light) {
        quad(vc, e, ax, ay, 0, bx, by, 0, cx, cy, 0, dx, dy, 0, u0, v0, u1, v1, u2, v2, u3, v3, light, 0, 0, 1);
    }

    private static void quad(VertexConsumer vc, PoseStack.Pose e,
                             float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz,
                             float u0, float v0, float u1, float v1, float u2, float v2, float u3, float v3, int light, float nx, float ny, float nz) {
        vertex(vc, e, ax, ay, az, u0, v0, light, nx, ny, nz);
        vertex(vc, e, bx, by, bz, u1, v1, light, nx, ny, nz);
        vertex(vc, e, cx, cy, cz, u2, v2, light, nx, ny, nz);
        vertex(vc, e, dx, dy, dz, u3, v3, light, nx, ny, nz);
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose e, float x, float y, float z, float u, float v, int light,
                               float nx, float ny, float nz) {
        vc.addVertex(e, x, y, z).setColor(0xFFFFFFFF).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(e, nx, ny, nz);
    }
}
