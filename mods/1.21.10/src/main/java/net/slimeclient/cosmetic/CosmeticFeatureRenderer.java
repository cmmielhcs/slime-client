package net.slimeclient.cosmetic;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.Equippable;
import net.slimeclient.module.ModuleManager;
import org.joml.Vector3f;

/**
 * Draws animated wings (flapping) and bandanas (fluttering tails) on players. Each rigid part is
 * submitted as its own piece of custom geometry with the pose it has at that moment.
 */
public class CosmeticFeatureRenderer extends RenderLayer<AvatarRenderState, PlayerModel> {
    private static final float PX = 1f / 16f;
    /** Packed light for block light 15, sky light 15 – glowing wings ignore darkness. */
    private static final int FULL_BRIGHT = 0xF000F0;

    /**
     * Armor is submitted from order 1 upward, and the auras write depth. Drawn in the default order they came first, so
     * armor behind a glow failed the depth test and vanished, leaving the skin. Everything here goes after it instead.
     */
    private static final int AFTER_ARMOR = 64;

    public static OrderedSubmitNodeCollector afterArmor(OrderedSubmitNodeCollector c) {
        return c instanceof SubmitNodeCollector s ? s.order(AFTER_ARMOR) : c;
    }

    public CosmeticFeatureRenderer(RenderLayerParent<AvatarRenderState, PlayerModel> ctx) {
        super(ctx);
    }

    @Override
    public void submit(PoseStack m, SubmitNodeCollector nodes, int light, AvatarRenderState st, float yRot, float xRot) {
        if (st.isInvisible) return;
        OrderedSubmitNodeCollector c = afterArmor(nodes);
        Minecraft mc = Minecraft.getInstance();
        Wearer p = net.slimeclient.gui.home.MenuAvatar.wearer(st.id); // 2.38: skins in the main menu
        if (p == null) {
            if (mc.level == null || !(mc.level.getEntity(st.id) instanceof AbstractClientPlayer ep)) return;
            p = Wearer.of(ep);
        }
        var ai = ModuleManager.AFTERIMAGES;
        if (p.player() != null && ai.isEnabled() && (ai.others.on() || Cosmetics.isLocalPlayer(p.getUUID()))) renderAfterimages(m, c, light, st, p, ai);
        WingState s = WINGS.computeIfAbsent(p.getUUID(), k -> new WingState());
        long now = System.nanoTime();
        float dt = s.last == 0 ? 0 : Math.min(0.1f, (now - s.last) / 1e9f);
        s.last = now;
        if (WINGS.size() > 128) WINGS.entrySet().removeIf(en -> now - en.getValue().last > 30_000_000_000L);
        // movement speed changes once per tick; ease it so the animations don't step
        double mx = p.getX() - p.xo(), mz = p.getZ() - p.zo();
        float target = (float) Math.min(1.0, Math.sqrt(mx * mx + mz * mz) * 3.5);
        s.move += (target - s.move) * (1f - (float) Math.exp(-dt * 6f));
        s.tailPhase = (s.tailPhase + dt * (4.4f + s.move * 7f)) % (Math.PI * 2000);
        // the preview page's walk cycle: 7.2 rad/s at full speed
        s.packPhase = (s.packPhase + dt * 7.2f * s.move) % (Math.PI * 2000);
        // Apex Pass: where the player is (pets, particles), unless this is the inventory / wardrobe preview
        ApexFx.Rig rig = ApexFx.rig(p.getUUID());
        boolean gui = mc.screen != null && light == FULL_BRIGHT;
        if (!gui) {
            boolean was = rig.onGround;
            ApexFx.track(rig, st.x, st.y, st.z, st.bodyRot, p.onGround(), p.flying() || p.isFallFlying(), light);
            ApexFx.flap(rig, dt, was && !p.onGround() && p.dy() > 0.2);
        }
        boolean moving = s.move > 0.35f;
        float time = NametagRenderer.time();
        Cosmetics.Look look = Cosmetics.lookFor(p.getUUID());
        renderApexEmote(m, c, light, st, rig, gui, look);
        if (look == null) {
            ApexFx.pet(rig, null);
            return;
        }
        boolean wingsOn = look.wings() != null && !st.chestEquipment.is(Items.ELYTRA);
        String apexWings = wingsOn ? ApexFx.bundle(look.wings()) : null;
        if (apexWings != null && ApexFx.has(apexWings, "wings")) {
            // the page's wing model on the back, breathing, beating on a jump or while flying
            m.pushPose();
            getParentModel().body.translateAndRotate(m);
            ApexOut o = new ApexOut();
            // small wings: the page's size switch scales the wings about their origin on the back (0, 21.5, -3.6)
            float ws = Cosmetics.wingScale(p.getUUID());
            org.joml.Matrix4f wb = FeatherPack.bone(0, 24, 0);
            if (ws != 1f) wb = new org.joml.Matrix4f(wb).translate(0, 21.5f, -3.6f).scale(ws).translate(0, -21.5f, 3.6f);
            ApexFx.wings(o, rig, apexWings, wb, time, dt, moving, !gui);
            ApexRender.submit(m, c, o, light, OverlayTexture.NO_OVERLAY, null);
            m.popPose();
        } else if (wingsOn) {
            boolean cape = st.showCape && st.skin.cape() != null;
            renderWings(m, c, light, p, look.wings(), s, dt, cape);
        }
        String apexCape = look.cape() != null && st.showCape ? ApexFx.bundle(look.cape()) : null;
        anime2(m, c, light, st, p, look, apexCape);
        if (apexCape != null && !gui) ApexFx.capeParticles(rig, apexCape, dt, moving);
        if (apexCape != null && ApexFx.has(apexCape, "cape")) {
            // the cape's 3D parts (Shinigami: fur collar, skull clasps) on the body
            m.pushPose();
            getParentModel().body.translateAndRotate(m);
            ApexOut o = new ApexOut();
            ApexFx.cape(o, apexCape, FeatherPack.bone(0, 24, 0));
            ApexRender.submit(m, c, o, light, OverlayTexture.NO_OVERLAY, null);
            m.popPose();
        }
        // ULTRA devil wings shed black feathers while sprinting; they stay in the world behind you
        String wk = wingsOn ? look.wings().kind() : null;
        boolean devil = "devil".equals(wk) || "feathered".equals(wk);
        if (devil || (s.feathers != null && !s.feathers.isEmpty())) {
            if (s.feathers == null) s.feathers = new DevilFeathers();
            if (devil) s.featherTex = "feathered".equals(wk) ? NIGHT_FEATHER : FEATHER;
            s.feathers.update(dt, p.getX(), p.getY(), p.getZ(), st.bodyRot, devil && p.isSprinting() && !p.isSwimming(), devil ? look.wings().scale() : 1,
                    (float) (p.getX() - p.xo()) * 20, (float) (p.getZ() - p.zo()) * 20, "feathered".equals(wk) ? 6 : 18);
            if (mc.screen == null) renderFeathers(m, c, light, st, s.feathers, s.featherTex);
        }
        // Fallen Angel / Phoenix wings lose feathers (sparks) all the time, more while walking
        int packSet = wingsOn ? FeatherPack.setIndex(look.wings()) : -1;
        if (packSet >= 0 || (s.shed != null && !s.shed.isEmpty())) {
            if (s.shed == null) s.shed = new FeatherPack.Shed();
            if (packSet >= 0) s.shedSet = packSet;
            s.shedTex = packSet >= 0 ? look.wings().texture() : s.shedTex;
            // the Chosen One's wings only shed their feathers while sprinting
            boolean shedding = packSet >= 0 && (packSet != FeatherPack.CHOSEN || (p.isSprinting() && !p.isSwimming()));
            s.shed.update(s.shedSet, shedding, dt, s.move, p.getX(), p.getY(), p.getZ(), st.bodyRot, look.wings() != null ? look.wings().scale() : 1,
                    packSet >= 0 && packSet != FeatherPack.CHOSEN ? WingIdle.of(p.getUUID().hashCode()).out.burst : 0);
            if (mc.screen == null && s.shedTex != null) renderWorldQuads(m, c, st, s.shed.quads(s.shedSet, st.x, st.y, st.z),
                    s.shedSet == FeatherPack.PHOENIX ? RenderType.eyes(s.shedTex) : RenderType.entityCutout(s.shedTex), light);
        }
        // Ice Dragon wings shed snowflakes (more while walking and during their idle actions)
        boolean ice = wingsOn && "ice".equals(look.wings().set());
        IcePack.State is = ice || IcePack.hasSnow(IcePack.state(p.getUUID().hashCode())) ? IcePack.state(p.getUUID().hashCode()) : null;
        if (is != null) {
            IcePack.snow(is, ice, s.move, ice ? WingIdle.of(p.getUUID().hashCode()).out.burst : 0, st.x, st.y, st.z, st.bodyRot);
            if (mc.screen == null && ice) {
                var cam = mc.gameRenderer.getMainCamera();
                Vector3f r = cam.rotation().transform(new Vector3f(1, 0, 0)), u = cam.rotation().transform(new Vector3f(0, 1, 0));
                renderWorldShapes(m, c, st, IcePack.snowQuads(is, st.x, st.y, st.z, new float[]{r.x, r.y, r.z}, new float[]{u.x, u.y, u.z}),
                        look.wings().texture(), light);
            }
        }
        String apexAura = look.aura() != null ? ApexFx.bundle(look.aura()) : null;
        ApexFx.aura(rig, apexAura);
        if (look.aura() != null && look.aura().kind() != null && !ApexFx.ownAura(apexAura)) renderAura(m, c, st, look.aura().kind(), p);
        chestArmor = !st.chestEquipment.isEmpty();
        if (look.bandana() != null) {
            boolean helmet = wearsHelmet(p, st.headEquipment);
            String apexBand = ApexFx.bundle(look.bandana());
            if (apexBand != null && ApexFx.has(apexBand, "bandana")) {
                // the page's bandana / visor / horns model; its painted hat layer comes from renderBandana below
                m.pushPose();
                boolean neck = ApexFx.neck(apexBand);
                // Bakano's headphones hang around the neck: on the body (its pivot is the neck), they don't turn with the head
                if (neck) getParentModel().body.translateAndRotate(m);
                else getParentModel().head.translateAndRotate(m);
                org.joml.Matrix4f base = new org.joml.Matrix4f().scale(1 / 16f, -1 / 16f, -1 / 16f);
                if (helmet && !neck) base.scale(HELMET_SCALE);
                ApexOut o = new ApexOut();
                ApexFx.view(m.last().pose(), mc.gameRenderer.getMainCamera().rotation(), gui);
                ApexFx.bandana(o, rig, apexBand, base, time, dt, moving, !gui);
                ApexRender.submit(m, c, o, light, OverlayTexture.NO_OVERLAY, null);
                m.popPose();
            }
            renderBandana(m, c, light, look.bandana(), (float) s.tailPhase, s.move, helmet);
        }
        String apexPet = look.companion() != null ? ApexFx.bundle(look.companion()) : null;
        if (apexPet != null && !ApexFx.has(apexPet, "pet")) apexPet = null;
        ApexFx.pet(rig, apexPet);
        if (apexPet == null && look.companion() != null && look.companion().kind() != null) {
            if (CompanionModel.inWorld(look.companion().kind())) renderWorldPet(m, c, light, st, p, look.companion(), s);
            else renderCompanion(m, c, light, p, look.companion(), look.companionLeft(), s.move);
        }
    }

    // ------------------------------------------------------------------ afterimages
    /** Where a player was over the last moments (feet and body yaw), newest last. */
    private static final class Trail {
        final double[] x = new double[96], y = new double[96], z = new double[96];
        final float[] yaw = new float[96];
        final long[] at = new long[96];
        int head, size;
        long lastTick;
        /** Snapshots mode: {x, y, z, yaw, born} of each copy left behind, oldest first. */
        final java.util.ArrayDeque<double[]> snaps = new java.util.ArrayDeque<>();
        long lastSnap;
        double snapX = Double.NaN, snapZ = Double.NaN;
    }

    private static final Map<UUID, Trail> TRAILS = new HashMap<>();

    /** Afterimages: copies of the skin at earlier spots, faded and tinted, drawn with the current pose. */
    // ------------------------------------------------------------------ Apex emotes
    /**
     * The Apex Pass emotes as the page plays them: their props (blossom tree and swing, screwdriver, flask and burp
     * cloud, the demon's horns, claws and tail) in model space, the recorded particles, and the skin's glow.
     */
    private void renderApexEmote(PoseStack m, OrderedSubmitNodeCollector c, int light, AvatarRenderState st, ApexFx.Rig rig, boolean gui, Cosmetics.Look look) {
        net.slimeclient.emote.EmoteState es = (net.slimeclient.emote.EmoteState) st;
        net.slimeclient.emote.Emote em = es.slime$current();
        if (em != null && em.fun()) {
            // the funny emotes' props (the chair, the anvil, …), drawn as if the emote's squash or shrink was not there
            ApexOut o = new ApexOut();
            net.slimeclient.emote.FunFx.props(o, em, es.slime$time(), es.slime$weight());
            ApexRender.submit(m, c, o, light, OverlayTexture.NO_OVERLAY, null);
        }
        String key = em != null && em.apex() ? em.key : null;
        // in a Kurumi duel the weapons and effects come from the duel's recording
        if (es.slime$duel() != null) key = null;
        if (key == null || ApexFx.emote(key) == null) {
            if (!gui) ApexFx.emoteEnded(rig);
            return;
        }
        float t = es.slime$time(), k = es.slime$weight();
        // the props in the style of the bundle's item the player wears (Oak tree, Gold arm, …)
        String style = ApexFx.styled(ApexFx.emoteBundle(key), look);
        ApexOut o = new ApexOut();
        // props that face the camera (Bakano's speech bubble) need to know where it looks from
        ApexFx.view(m.last().pose(), Minecraft.getInstance().gameRenderer.getMainCamera().rotation(), gui);
        ApexFx.emoteProps(o, key, t, style);
        ApexRender.submit(m, c, o, light, OverlayTexture.NO_OVERLAY, null);
        if (!gui) ApexFx.emoteParticles(rig, key, t, style);
        float[] sk = ApexFx.emoteSkin(key, t);
        if (sk != null && sk[3] + sk[4] + sk[5] > 0.02f && k > 0.01f) {
            int glow = ApexFx.argb(sk[3] * k, sk[4] * k, sk[5] * k);
            c.submitModel(getParentModel(), st, m, RenderType.eyes(st.skin.body().texturePath()), light, OverlayTexture.NO_OVERLAY, glow, null, 0, null);
        }
    }

    private void renderAfterimages(PoseStack m, OrderedSubmitNodeCollector c, int light, AvatarRenderState st, Wearer p,
                                   net.slimeclient.module.impl.VisualModules.Afterimages ai) {
        long now = System.currentTimeMillis();
        Trail tr = TRAILS.computeIfAbsent(p.getUUID(), k -> new Trail());
        if (now - tr.lastTick >= 15) {
            tr.lastTick = now;
            tr.head = (tr.head + 1) % tr.x.length;
            tr.x[tr.head] = st.x;
            tr.y[tr.head] = st.y;
            tr.z[tr.head] = st.z;
            tr.yaw[tr.head] = st.bodyRot;
            tr.at[tr.head] = now;
            tr.size = Math.min(tr.x.length, tr.size + 1);
        }
        if (TRAILS.size() > 64) TRAILS.entrySet().removeIf(en -> now - en.getValue().lastTick > 10_000);
        if (ai.mode.is("Snapshots")) {
            snapshots(m, c, light, st, tr, ai, now);
            return;
        }
        int count = (int) Math.round(ai.count.get());
        long spacing = Math.round(ai.spacing.get());
        net.minecraft.resources.ResourceLocation skin = st.skin.body().texturePath();
        for (int k = count; k >= 1; k--) {
            long when = now - k * spacing;
            // the newest sample at or before that moment
            int idx = -1;
            for (int j = 0; j < tr.size; j++) {
                int i = Math.floorMod(tr.head - j, tr.x.length);
                if (tr.at[i] <= when) { idx = i; break; }
            }
            if (idx < 0) continue;
            double dx = tr.x[idx] - st.x, dy = tr.y[idx] - st.y, dz = tr.z[idx] - st.z;
            if (ai.onlyMoving.on() && dx * dx + dy * dy + dz * dz < 0.0025) continue;
            int col = ai.color.argb(k / (float) count);
            float alpha = ((col >>> 24) / 255f) * (ai.fade.on() ? 1 - (k - 1f) / count : 1);
            int tint = ((int) (alpha * 255) << 24) | (col & 0xFFFFFF);
            m.pushPose();
            // back to a world-aligned frame at the feet, over to where the player was, and into that moment's body frame
            m.translate(0, 1.501f, 0);
            m.scale(1 / 0.9375f, 1 / 0.9375f, 1 / 0.9375f);
            m.scale(-1, -1, 1);
            m.mulPose(Axis.YP.rotationDegrees(-(180f - st.bodyRot)));
            m.translate(dx, dy, dz);
            m.mulPose(Axis.YP.rotationDegrees(180f - tr.yaw[idx]));
            m.scale(-1, -1, 1);
            m.scale(0.9375f, 0.9375f, 0.9375f);
            m.translate(0, -1.501f, 0);
            c.submitModel(getParentModel(), st, m, RenderType.entityTranslucent(skin), light, OverlayTexture.NO_OVERLAY, tint, null, 0, null);
            m.popPose();
        }
    }

    /**
     * Snapshots: every "Snapshot Every" seconds a copy is left at that spot; it stays put (it doesn't follow you)
     * and fades out over "Snapshot Fade Time".
     */
    private void snapshots(PoseStack m, OrderedSubmitNodeCollector c, int light, AvatarRenderState st, Trail tr,
                           net.slimeclient.module.impl.VisualModules.Afterimages ai, long now) {
        long every = Math.round(ai.every.get() * 1000), stay = Math.round(ai.stay.get() * 1000);
        double mx = st.x - tr.snapX, mz = st.z - tr.snapZ;
        boolean moved = Double.isNaN(tr.snapX) || mx * mx + mz * mz > 0.0025 || !ai.onlyMoving.on();
        if (now - tr.lastSnap >= every && moved) {
            tr.lastSnap = now;
            tr.snaps.addLast(new double[]{st.x, st.y, st.z, st.bodyRot, now});
            tr.snapX = st.x;
            tr.snapZ = st.z;
        }
        while (!tr.snaps.isEmpty() && now - (long) tr.snaps.peekFirst()[4] > stay) tr.snaps.removeFirst();
        net.minecraft.resources.ResourceLocation skin = st.skin.body().texturePath();
        for (double[] s : tr.snaps) {
            float age = (now - (long) s[4]) / (float) stay;
            int col = ai.color.argb(0.5f);
            float alpha = ((col >>> 24) / 255f) * (ai.fade.on() ? 1 - age : 1);
            if (alpha <= 0.01f) continue;
            int tint = ((int) (alpha * 255) << 24) | (col & 0xFFFFFF);
            m.pushPose();
            m.translate(0, 1.501f, 0);
            m.scale(1 / 0.9375f, 1 / 0.9375f, 1 / 0.9375f);
            m.scale(-1, -1, 1);
            m.mulPose(Axis.YP.rotationDegrees(-(180f - st.bodyRot)));
            m.translate(s[0] - st.x, s[1] - st.y, s[2] - st.z);
            m.mulPose(Axis.YP.rotationDegrees(180f - (float) s[3]));
            m.scale(-1, -1, 1);
            m.scale(0.9375f, 0.9375f, 0.9375f);
            m.translate(0, -1.501f, 0);
            c.submitModel(getParentModel(), st, m, RenderType.entityTranslucent(skin), light, OverlayTexture.NO_OVERLAY, tint, null, 0, null);
            m.popPose();
        }
    }

    // ------------------------------------------------------------------ companions
    /** Seconds on a clock that never runs out of float precision. */
    private static float clock() {
        return (System.nanoTime() % 3_600_000_000_000L) / 1e9f;
    }

    /** On the shoulder or flying beside the head; model space: +x is the player's left, -y is up. */
    private void renderCompanion(PoseStack m, OrderedSubmitNodeCollector c, int light, Wearer p,
                                 Cosmetics.Entry companion, boolean left, float move) {
        String kind = companion.kind();
        boolean shoulder = CompanionModel.onShoulder(kind);
        boolean flying = p.flying() || p.isFallFlying();
        float side = left ? 1 : -1;
        java.util.List<CompanionModel.Quad> quads = CompanionModel.build(kind, clock(), move, flying, p.getUUID().hashCode());
        m.pushPose();
        getParentModel().body.translateAndRotate(m);
        m.translate(side * CompanionModel.sideOffset(kind) * PX, shoulder ? 0 : -9 * PX, (shoulder ? 0.3f : 1.5f) * PX);
        c.submitCustomGeometry(m, RenderType.entityTranslucent(companion.texture()), (e, vc) -> {
            for (CompanionModel.Quad q : quads) {
                int l = q.bright ? FULL_BRIGHT : light;
                for (int i = 0; i < 4; i++) {
                    vc.addVertex(e, q.pos[i * 3], q.pos[i * 3 + 1], q.pos[i * 3 + 2]).setColor(q.color).setUv(q.uv[i * 2], q.uv[i * 2 + 1])
                            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(l).setNormal(e, q.nx, q.ny, q.nz);
                }
            }
        });
        m.popPose();
    }

    /**
     * The raven (RavenPet) and the war horse (KnightPack): they move around in the world on their own, simulated per
     * player and drawn around the feet in a world-aligned frame.
     */
    private void renderWorldPet(PoseStack m, OrderedSubmitNodeCollector c, int light, AvatarRenderState st, Wearer p,
                                Cosmetics.Entry pet, WingState s) {
        int seed = p.getUUID().hashCode();
        float t = NametagRenderer.time();
        java.util.List<CompanionModel.Quad> quads;
        if ("capri".equals(pet.kind())) {
            CapriPet.State cs = CapriPet.state(seed);
            if (p.player() != null && p.player() == net.minecraft.client.Minecraft.getInstance().player) CapriPet.setLocal(cs, true);
            CapriPet.update(cs, t, st.x, st.y, st.z, st.bodyRot);
            net.minecraft.world.phys.Vec3 cam = net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().position();
            java.util.List<CompanionModel.Quad> cq = new java.util.ArrayList<>(96), bq = new java.util.ArrayList<>(4);
            CapriPet.quads(cs, t, st.x, st.y, st.z, cam.x, cam.y, cam.z, cq, bq);
            renderWorldShapes(m, c, st, cq, pet.texture(), light);
            Object bt = CapriPet.bubbleTexture(cs);
            if (bt != null && !bq.isEmpty()) renderWorldShapes(m, c, st, bq, (net.minecraft.resources.ResourceLocation) bt, light);
            return;
        }
        if ("raven".equals(pet.kind())) {
            RavenPet.State rs = RavenPet.state(seed);
            RavenPet.update(rs, t, st.x, st.y, st.z, st.bodyRot, CompanionModel.lastKill(seed), false);
            quads = new java.util.ArrayList<>(1200);
            RavenPet.quads(rs, t, st.x, st.y, st.z, quads, quads);
        } else {
            quads = KnightPack.horse(KnightPack.horse(seed), t, st.x, st.y, st.z, st.bodyRot, s.move);
        }
        renderWorldShapes(m, c, st, quads, pet.texture(), light);
    }

    /** A visible armor helmet: the bandana then sits on top of it instead of disappearing inside. */
    private static boolean wearsHelmet(Wearer p, ItemStack head) {
        Equippable e = head.get(DataComponents.EQUIPPABLE);
        return e != null && e.slot() == EquipmentSlot.HEAD && e.assetId().isPresent()
                && (p.player() == null || !ModuleManager.HIDE_ARMOR.hides(p.player(), EquipmentSlot.HEAD));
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
        double packPhase;
        DevilFeathers feathers;
        FeatherPack.Shed shed;
        int shedSet;
        net.minecraft.resources.ResourceLocation shedTex;
        net.minecraft.resources.ResourceLocation featherTex;
    }

    private static final net.minecraft.resources.ResourceLocation FEATHER =
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(net.slimeclient.SlimeClient.MOD_ID, "textures/cosmetic/wings/devil_feather.png");
    private static final net.minecraft.resources.ResourceLocation NIGHT_FEATHER =
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(net.slimeclient.SlimeClient.MOD_ID, "textures/cosmetic/wings/nightshade_feather.png");
    /** Sprite sheet the 3D Nightshade feathers are built from. */
    private static final net.minecraft.resources.ResourceLocation NIGHT_FEATHERS =
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(net.slimeclient.SlimeClient.MOD_ID, "textures/cosmetic/wings/nightshade_feathers.png");

    /**
     * Feathers are simulated in world space. The layer's pose is already in the player's model space, so
     * undo the living-entity transforms (in reverse order) to get back to a world-aligned frame at the
     * player's feet: translate(0,-1.501,0), scale(0.9375), scale(-1,-1,1), rotateY(180 - bodyRot).
     */
    private void renderFeathers(PoseStack m, OrderedSubmitNodeCollector c, int light, AvatarRenderState st, DevilFeathers feathers,
                                net.minecraft.resources.ResourceLocation tex) {
        m.pushPose();
        m.translate(0, 1.501f, 0);
        m.scale(1 / 0.9375f, 1 / 0.9375f, 1 / 0.9375f);
        m.scale(-1, -1, 1);
        m.mulPose(Axis.YP.rotationDegrees(-(180f - st.bodyRot)));
        java.util.List<CompanionModel.Quad> quads = feathers.quads(st.x, st.y, st.z);
        c.submitCustomGeometry(m, RenderType.entityTranslucent(tex != null ? tex : FEATHER), (e, vc) -> {
            for (CompanionModel.Quad q : quads) {
                for (int i = 0; i < 4; i++) {
                    vc.addVertex(e, q.pos[i * 3], q.pos[i * 3 + 1], q.pos[i * 3 + 2]).setColor(q.color).setUv(q.uv[i * 2], q.uv[i * 2 + 1])
                            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(e, q.nx, q.ny, q.nz);
                }
            }
        });
        m.popPose();
    }

    private void renderWings(PoseStack m, OrderedSubmitNodeCollector c, int light, Wearer p,
                             Cosmetics.Entry wings, WingState s, float dt, boolean cape) {
        boolean flying = p.flying() || p.isFallFlying() || (!p.onGround() && !p.isInWater() && p.dy() < -0.25);
        float speed = s.move;
        float k = 1f - (float) Math.exp(-dt * 3.5f);
        s.speed += ((flying ? 7.2f : 1.7f + speed * 2.2f) - s.speed) * k;   // radians per second
        s.amp += ((flying ? 30f : 6f + speed * 7f) - s.amp) * k;           // degrees
        s.spread += ((flying ? 26f : 14f) - s.spread) * k;
        s.fold += ((flying ? 6f : 26f) - s.fold) * k;                      // tips tuck in at rest
        s.phase = (s.phase + dt * s.speed) % (Math.PI * 2000);

        int l = wings.glow() ? FULL_BRIGHT : light;
        boolean feathered = "feathered".equals(wings.kind());
        RenderType rt = RenderType.entityTranslucent(wings.texture());
        float sc = wings.scale() * Cosmetics.wingScale(p.getUUID()); // mini / small wings: same wing, smaller, still anchored at the shoulder blades
        m.pushPose();
        getParentModel().body.translateAndRotate(m);
        int set = FeatherPack.setIndex(wings);
        int seed = p.getUUID().hashCode();
        if ("ice".equals(wings.set())) {
            // Ice Dragon and its versions: wings of skin over a skeleton, with the dragon tail
            IcePack.flavor(wings.flavor());
            IcePack.State is = IcePack.state(seed);
            IcePack.tick(is, p.getY(), p.yBodyRot());
            float t = NametagRenderer.time();
            WingIdle.Out wo = WingIdle.of(seed).update(t, s.move, true);
            java.util.List<CompanionModel.Quad> quads = new java.util.ArrayList<>(2400);
            Shapes.Out skin = new Shapes.Out(quads), solid = new Shapes.Out(quads), glow = new Shapes.Out(quads);
            org.joml.Matrix4f base = FeatherPack.bone(0, 24, 0);
            IcePack.wings(is, skin, solid, glow, new org.joml.Matrix4f(base), t, (float) s.packPhase, s.move, sc, wo);
            IcePack.tail(is, solid, glow, new org.joml.Matrix4f(base), t, (float) s.packPhase, s.move, sc);
            submitShapes(m, c, wings.texture(), quads, light);
        } else if ("knight".equals(wings.set())) {
            // Knight: the longsword across the back, swinging with the cape
            java.util.List<CompanionModel.Quad> quads = new java.util.ArrayList<>(400);
            KnightPack.sword(new Shapes.Out(quads), FeatherPack.bone(0, 24, 0), NametagRenderer.time(), s.move, (float) s.packPhase, cape);
            submitShapes(m, c, wings.texture(), quads, light);
        } else if (set >= 0) {
            // Fallen Angel / Phoenix: the preview page's feather wings, 1:1, with their idle actions while you stand
            if (set != FeatherPack.CHOSEN) FeatherPack.idle = WingIdle.of(seed).update(NametagRenderer.time(), s.move, true);
            java.util.List<CompanionModel.Quad> quads = FeatherPack.wings(set, NametagRenderer.time(), (float) s.packPhase, s.move, sc);
            FeatherPack.idle = WingIdle.NONE;
            submitQuads(m, c, RenderType.entityCutout(wings.texture()), quads, light);
        } else if ("devil".equals(wings.kind())) {
            // ULTRA: two pairs – big wings sweeping up, a smaller pair below angled down, flapping a beat later
            wingPair(m, c, rt, s, l, wings.sheer(), sc * 1.12f, 0, -16f, 0, 0, cape, false);
            wingPair(m, c, rt, s, l, wings.sheer(), sc * 0.74f, 5.5f * PX * sc, 30f, 0.9f, 10f, cape, false);
        } else {
            wingPair(m, c, rt, s, l, wings.sheer(), sc, 0, -8f, 0, 0, cape, false);
            // Nightshade: the painted wing is the closed base, rows of single 3D feathers stand off it
            if (feathered) wingPair(m, c, RenderType.entityTranslucent(NIGHT_FEATHERS), s, l, wings.sheer(), sc, 0, -8f, 0, 0, cape, true);
        }
        m.popPose();
    }

    /** One left + right pair. {@code roll} tilts the wings up (negative) or down, {@code lag} delays the flap (radians). */
    private void wingPair(PoseStack m, OrderedSubmitNodeCollector c, RenderType rt, WingState s, int l, boolean sheer, float sc, float rootY,
                          float roll, float lag, float spreadAdd, boolean cape, boolean feathered) {
        float flap = (float) Math.sin(s.phase - lag) * s.amp;
        // the tip trails the inner wing, which gives the flap a whip-like follow-through
        float tip = s.fold + (float) Math.sin(s.phase - lag - 0.9) * s.amp * 0.55f;
        float w = 22f * PX * sc, wi = w * ELBOW, wo = w - wi, top = -9f * PX * sc, bottom = 11f * PX * sc;
        // the membrane catches the air: it bulges more on the stroke and relaxes at the turn
        float billow = (1.6f + 0.6f * (float) Math.cos(s.phase - lag) * s.amp / 30f) * PX * sc, thick = 1.2f * PX * sc;
        // with a cape the wings sprout from behind it, otherwise the cape would cover them (mini wings above all)
        float rootZ = (cape ? 3.4f : 2.2f) * PX + thick / 2;
        for (int sd = -1; sd <= 1; sd += 2) {
            final int side = sd;
            m.pushPose();
            m.translate(side * 1.2f * PX, 2.5f * PX + rootY, rootZ);
            m.mulPose(Axis.YP.rotationDegrees(-side * (s.spread + spreadAdd + flap)));
            m.mulPose(Axis.ZP.rotationDegrees(side * roll));
            float time = NametagRenderer.time();
            java.util.List<WingModel.Quad> inner = feathered ? WingModel.feathered(side, wi, top, bottom, false, time)
                    : WingModel.part(side, wi, top, bottom, 0, ELBOW, billow, thick, sheer);
            c.submitCustomGeometry(m, rt, (e, vc) -> wingPart(vc, e, inner, l));
            m.translate(side * wi, 0, 0);
            m.mulPose(Axis.YP.rotationDegrees(-side * tip));
            java.util.List<WingModel.Quad> outer = feathered ? WingModel.feathered(side, wo, top, bottom, true, time)
                    : WingModel.part(side, wo, top, bottom, ELBOW, 1, billow * 1.3f, thick, sheer);
            c.submitCustomGeometry(m, rt, (e, vc) -> wingPart(vc, e, outer, l));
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

    /** Quads in the current pose; bright ones (emissive on the page) ignore darkness. */
    private static void submitQuads(PoseStack m, OrderedSubmitNodeCollector c, RenderType rt, java.util.List<CompanionModel.Quad> quads, int light) {
        c.submitCustomGeometry(m, rt, (e, vc) -> {
            for (CompanionModel.Quad q : quads) {
                int l = q.bright ? FULL_BRIGHT : light;
                for (int i = 0; i < 4; i++) {
                    vc.addVertex(e, q.pos[i * 3], q.pos[i * 3 + 1], q.pos[i * 3 + 2]).setColor(q.color).setUv(q.uv[i * 2], q.uv[i * 2 + 1])
                            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(l).setNormal(e, q.nx, q.ny, q.nz);
                }
            }
        });
    }

    /**
     * Solid shapes (Shapes): opaque quads with back faces culled (they come in both windings where both sides show),
     * see-through ones translucent.
     */
    private static void submitShapes(PoseStack m, OrderedSubmitNodeCollector c, net.minecraft.resources.ResourceLocation tex, java.util.List<CompanionModel.Quad> quads, int light) {
        java.util.List<CompanionModel.Quad> opaque = new java.util.ArrayList<>(quads.size());
        java.util.List<CompanionModel.Quad> clear = Shapes.seeThrough(quads, opaque);
        if (!opaque.isEmpty()) submitQuads(m, c, RenderType.entityCutout(tex), opaque, light);
        if (!clear.isEmpty()) submitQuads(m, c, RenderType.entityTranslucent(tex), clear, light);
    }

    /** {@link #submitShapes} for world-space quads (relative to the player's feet, +y up). */
    private static void renderWorldShapes(PoseStack m, OrderedSubmitNodeCollector c, AvatarRenderState st, java.util.List<CompanionModel.Quad> quads,
                                          net.minecraft.resources.ResourceLocation tex, int light) {
        if (quads.isEmpty()) return;
        m.pushPose();
        m.translate(0, 1.501f, 0);
        m.scale(1 / 0.9375f, 1 / 0.9375f, 1 / 0.9375f);
        m.scale(-1, -1, 1);
        m.mulPose(Axis.YP.rotationDegrees(-(180f - st.bodyRot)));
        submitShapes(m, c, tex, quads, light);
        m.popPose();
    }

    /** World-space quads (relative to the player's feet, +y up), like the shed feathers: undoes the body transforms first. */
    private static void renderWorldQuads(PoseStack m, OrderedSubmitNodeCollector c, AvatarRenderState st, java.util.List<CompanionModel.Quad> quads,
                                         RenderType rt, int light) {
        if (quads.isEmpty()) return;
        m.pushPose();
        m.translate(0, 1.501f, 0);
        m.scale(1 / 0.9375f, 1 / 0.9375f, 1 / 0.9375f);
        m.scale(-1, -1, 1);
        m.mulPose(Axis.YP.rotationDegrees(-(180f - st.bodyRot)));
        submitQuads(m, c, rt, quads, light);
        m.popPose();
    }

    // ------------------------------------------------------------------ aura
    /**
     * Aura: glowing sparks and ribbons of light around the player (AuraFx), drawn additively. Sparks and ribbons face
     * the camera; the effect is world-aligned at the feet, so it doesn't turn with the body.
     */
    private void renderAura(PoseStack m, OrderedSubmitNodeCollector c, AvatarRenderState st, String mode, Wearer p) {
        Minecraft mc = Minecraft.getInstance();
        var cam = mc.gameRenderer.getMainCamera();
        net.minecraft.world.phys.Vec3 cp = cam.position();
        float ex = (float) (cp.x - st.x), ey = (float) (cp.y - st.y), ez = (float) (cp.z - st.z);
        Vector3f right = cam.rotation().transform(new Vector3f(1, 0, 0)), up = cam.rotation().transform(new Vector3f(0, 1, 0));
        float[] buf = new float[12000 * 3];
        int[] col = new int[12000];
        int[] n = {0};
        AuraFx.build(mode, NametagRenderer.time(), p.getUUID().hashCode(), new AuraFx.Out() {
            private void v(float x, float y, float z, int argb) {
                int i = n[0];
                // additive light reads weak on a lit world: lift every colour's strength a little
                argb = (Math.min(255, Math.round((argb >>> 24) * 1.6f)) << 24) | (argb & 0xFFFFFF);
                if (i >= col.length) return;
                buf[i * 3] = x;
                buf[i * 3 + 1] = y;
                buf[i * 3 + 2] = z;
                col[i] = argb;
                n[0] = i + 1;
            }

            @Override
            public void glow(float x, float y, float z, float r, int argb) {
                if ((argb >>> 24) < 3 || n[0] + 40 > col.length) return;
                int rim = argb & 0xFFFFFF;
                int segs = 8;
                for (int k = 0; k < segs; k++) {
                    double a0 = k * Math.PI * 2 / segs, a1 = (k + 1) * Math.PI * 2 / segs;
                    float c0 = (float) Math.cos(a0) * r, s0 = (float) Math.sin(a0) * r, c1 = (float) Math.cos(a1) * r, s1 = (float) Math.sin(a1) * r;
                    v(x, y, z, argb);
                    v(x + right.x * c0 + up.x * s0, y + right.y * c0 + up.y * s0, z + right.z * c0 + up.z * s0, rim);
                    v(x + right.x * c1 + up.x * s1, y + right.y * c1 + up.y * s1, z + right.z * c1 + up.z * s1, rim);
                    v(x + right.x * c1 + up.x * s1, y + right.y * c1 + up.y * s1, z + right.z * c1 + up.z * s1, rim);
                }
            }

            @Override
            public void streak(float ax, float ay, float az, float bx, float by, float bz, float w, int c1, int c2) {
                if (((c1 >>> 24) < 3 && (c2 >>> 24) < 3) || n[0] + 8 > col.length) return;
                Vector3f d = new Vector3f(bx - ax, by - ay, bz - az), view = new Vector3f((ax + bx) / 2 - ex, (ay + by) / 2 - ey, (az + bz) / 2 - ez);
                Vector3f side = d.cross(view, new Vector3f());
                if (side.lengthSquared() < 1e-8f) return;
                side.normalize(w * 0.65f);
                int e1 = c1 & 0xFFFFFF, e2 = c2 & 0xFFFFFF;
                // a bright core fading to nothing at both edges
                v(ax - side.x, ay - side.y, az - side.z, e1);
                v(ax, ay, az, c1);
                v(bx, by, bz, c2);
                v(bx - side.x, by - side.y, bz - side.z, e2);
                v(ax, ay, az, c1);
                v(ax + side.x, ay + side.y, az + side.z, e1);
                v(bx + side.x, by + side.y, bz + side.z, e2);
                v(bx, by, bz, c2);
            }
        });
        if (n[0] == 0) return;
        int count = n[0] - n[0] % 4;
        m.pushPose();
        m.translate(0, 1.501f, 0);
        m.scale(1 / 0.9375f, 1 / 0.9375f, 1 / 0.9375f);
        m.scale(-1, -1, 1);
        m.mulPose(Axis.YP.rotationDegrees(-(180f - st.bodyRot)));
        c.submitCustomGeometry(m, RenderType.dragonRays(), (e, vc) -> {
            // both windings: the render type culls back faces, and which side faces the camera varies
            for (int q = 0; q < count; q += 4) {
                AuraTextures.light(vc, e, buf, q * 3, col, q);
            }
        });
        m.popPose();
    }

    // ------------------------------------------------------------------ bandana
    /** Helmet half-width is 5 px; 4.62 px × 1.115 ≈ 5.15 px clears it without floating. */
    private static final float HELMET_SCALE = 1.115f;
    /** The player wears something on the chest: the shoulder plates sit over it. */
    private static boolean chestArmor;

    /** {@code phase} is the eased flutter phase (radians), {@code speed} the eased movement 0..1. */
    private void renderBandana(PoseStack m, OrderedSubmitNodeCollector c, int light, Cosmetics.Entry bandana, float phase, float speed,
                               boolean helmet) {
        if ("ice".equals(bandana.set()) || "knight".equals(bandana.set())) {
            // Ice Dragon horns / Knight helm (over a helmet too: they are bigger than the head)
            m.pushPose();
            getParentModel().head.translateAndRotate(m);
            java.util.List<CompanionModel.Quad> quads = new java.util.ArrayList<>(900);
            Shapes.Out o = new Shapes.Out(quads);
            org.joml.Matrix4f base = FeatherPack.bone(0, 0, 0);
            if (helmet) base.scale(HELMET_SCALE);
            if ("ice".equals(bandana.set())) {
                IcePack.flavor(bandana.flavor());
                IcePack.horns(o, base);
            } else if (!"knighthelm_pads".equals(bandana.id())) {
                KnightPack.helm(o, base, NametagRenderer.time(), speed, phase);
            }
            submitShapes(m, c, bandana.texture(), quads, light);
            m.popPose();
            if (bandana.id().startsWith("knighthelm_")) {
                // the shoulder plates hang on the arms and swing with them
                for (int sg = -1; sg <= 1; sg += 2) {
                    m.pushPose();
                    (sg < 0 ? getParentModel().rightArm : getParentModel().leftArm).translateAndRotate(m);
                    java.util.List<CompanionModel.Quad> plate = new java.util.ArrayList<>(120);
                    org.joml.Matrix4f arm = FeatherPack.bone(0, 0, 0).translate(sg, 0, 0);
                    if (chestArmor) arm.scale(1.16f);
                    KnightPack.pads(new Shapes.Out(plate), arm, sg);
                    submitShapes(m, c, bandana.texture(), plate, light);
                    m.popPose();
                }
            }
            return;
        }
        int set = FeatherPack.setIndex(bandana);
        if (set >= 0) {
            // broken halo / phoenix flame ring from the preview page, floating above the head
            m.pushPose();
            getParentModel().head.translateAndRotate(m);
            submitQuads(m, c, RenderType.entityCutout(bandana.texture()), FeatherPack.halo(set, NametagRenderer.time(), 1), light);
            m.popPose();
            return;
        }
        if (HeadFx.handles(bandana.kind())) {
            // mythic: a 3D halo, ring of fire or poker chip instead of a bandana
            m.pushPose();
            getParentModel().head.translateAndRotate(m);
            // Apex Pass: only the painted hat layer here (lit like the skin), the 3D model comes from ApexFx
            boolean apex = ApexFx.bundle(bandana) != null && ApexFx.has(ApexFx.bundle(bandana), "bandana");
            java.util.List<CompanionModel.Quad> fxq = HeadFx.build(apex ? "hat" : bandana.kind(), NametagRenderer.time(), helmet);
            int hl = apex ? light : FULL_BRIGHT;
            c.submitCustomGeometry(m, RenderType.entityTranslucent(bandana.texture()), (e, vc) -> {
                for (CompanionModel.Quad q : fxq) {
                    for (int i = 0; i < 4; i++) {
                        vc.addVertex(e, q.pos[i * 3], q.pos[i * 3 + 1], q.pos[i * 3 + 2]).setColor(q.color).setUv(q.uv[i * 2], q.uv[i * 2 + 1])
                                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(hl).setNormal(e, q.nx, q.ny, q.nz);
                    }
                }
            });
            m.popPose();
            return;
        }
        RenderType rt = RenderType.entityCutoutNoCull(bandana.texture());
        float r = 4.62f * PX, y0 = -7.2f * PX, y1 = -5.1f * PX;
        float v0 = 0, v1 = 8 / 32f;
        m.pushPose();
        getParentModel().head.translateAndRotate(m);
        // a helmet is drawn 1 px larger than the head on every side; grow the whole bandana just past it
        if (helmet) m.scale(HELMET_SCALE, HELMET_SCALE, HELMET_SCALE);
        float kz0 = r, kz1 = r + 1.1f * PX, kx = 1.1f * PX, ky0 = -6.9f * PX, ky1 = -5.3f * PX;
        boolean hole = "blackhole".equals(bandana.kind());
        // ULTRA: the knot box shows the black core, and a glowing accretion disk spins around it
        float ku0 = hole ? 32 / 64f : 16 / 64f, ku1 = hole ? 40 / 64f : 32 / 64f, kv0 = hole ? 16 / 32f : 8 / 32f, kv1 = hole ? 24 / 32f : 16 / 32f;
        if (hole) {
            java.util.List<CompanionModel.Quad> disk = BandanaHole.build(0, (ky0 + ky1) / 2, kz1 + 0.6f * PX, NametagRenderer.time());
            c.submitCustomGeometry(m, RenderType.entityTranslucent(bandana.texture()), (e, vc) -> {
                for (CompanionModel.Quad q : disk) {
                    for (int i = 0; i < 4; i++) {
                        vc.addVertex(e, q.pos[i * 3], q.pos[i * 3 + 1], q.pos[i * 3 + 2]).setColor(q.color).setUv(q.uv[i * 2], q.uv[i * 2 + 1])
                                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(e, q.nx, q.ny, q.nz);
                    }
                }
            });
        }
        c.submitCustomGeometry(m, rt, (e, vc) -> {
            // band: front, right, back, left (u quarters of the strip)
            box(vc, e, -r, y0, -r, r, y1, -r, 0f, 0.25f, v0, v1, light);
            box(vc, e, -r, y0, r, -r, y1, -r, 0.25f, 0.5f, v0, v1, light);
            box(vc, e, r, y0, r, -r, y1, r, 0.5f, 0.75f, v0, v1, light);
            box(vc, e, r, y0, -r, r, y1, r, 0.75f, 1f, v0, v1, light);
            // knot
            box(vc, e, -kx, ky0, kz1, kx, ky1, kz1, ku0, ku1, kv0, kv1, light);
            box(vc, e, -kx, ky0, kz0, -kx, ky1, kz1, ku0, ku1, kv0, kv1, light);
            box(vc, e, kx, ky0, kz0, kx, ky1, kz1, ku0, ku1, kv0, kv1, light);
            quad(vc, e, -kx, ky0, kz0, kx, ky0, kz0, kx, ky0, kz1, -kx, ky0, kz1, ku0, kv0, ku1, kv0, ku1, kv1, ku0, kv1, light, 0, -1, 0);
            quad(vc, e, -kx, ky1, kz0, kx, ky1, kz0, kx, ky1, kz1, -kx, ky1, kz1, ku0, kv0, ku1, kv0, ku1, kv1, ku0, kv1, light, 0, 1, 0);
        });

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
                float tv0 = (8 + i * 6) / 32f, tv1 = (8 + (i + 1) * 6) / 32f;
                c.submitCustomGeometry(m, rt, (e, vc) -> quad(vc, e, -half, 0, 0, half, 0, 0, half, segLen, 0, -half, segLen, 0,
                        0f, tv0, 16 / 64f, tv0, 16 / 64f, tv1, 0f, tv1, light, 0, 0, 1));
                m.translate(0, segLen, 0);
            }
            m.popPose();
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

    // ------------------------------------------------------------------ the second anime page (Anime2Fx)
    /**
     * The long coats (a cape box of the page's length, cut out where the page cuts it), the cape's trims swinging with
     * the cape like Minecraft's, and the armour slot on the six body parts.
     */
    private void anime2(PoseStack m, OrderedSubmitNodeCollector c, int light, AvatarRenderState st, Wearer p, Cosmetics.Look look, String apexCape) {
        if (apexCape != null && Anime2Fx.is(ApexFx.family(apexCape))) {
            // Minecraft's cape: rotX(6 + lean / 2 + flap) · rotZ(lean2 / 2) · rotY(180 - lean2 / 2), at (0, 0, 2) on the body
            float a = (float) Math.toRadians(6 + st.capeLean / 2 + st.capeFlap), b = (float) Math.toRadians(st.capeLean2 / 2);
            m.pushPose();
            getParentModel().body.translateAndRotate(m);
            if (!st.chestEquipment.isEmpty()) m.translate(0, -0.053125f, 0.06875f);
            if (Anime2Fx.ownCoat(apexCape) && look.cape() != null) {
                m.pushPose();
                m.translate(0, 0, 2 * PX);
                m.mulPose(new org.joml.Quaternionf().rotationX(a).rotateZ(b).rotateY((float) Math.PI - b));
                float len = Anime2Fx.len(apexCape) * 16;
                c.submitCustomGeometry(m, RenderType.entityCutout(look.cape().texture()), (e, vc) -> coat(vc, e, len, light));
                m.popPose();
            }
            ApexOut o = new ApexOut();
            Anime2Fx.cape(o, apexCape, FeatherPack.bone(0, 24, 0), a, b);
            ApexRender.submit(m, c, o, light, OverlayTexture.NO_OVERLAY, null);
            m.popPose();
        }
        Cosmetics.Entry armor = Cosmetics.armorFor(p.getUUID());
        String ab = armor == null ? null : ApexFx.bundle(armor);
        if (ab == null) return;
        PlayerModel pm = getParentModel();
        net.minecraft.client.model.geom.ModelPart[] parts = {pm.head, pm.body, pm.rightArm, pm.leftArm, pm.rightLeg, pm.leftLeg};
        for (int i = 0; i < 6; i++) {
            String part = Anime2Fx.PARTS[i];
            if (!ApexFx.has(ab, "armor." + part)) continue;
            m.pushPose();
            parts[i].translateAndRotate(m);
            ApexOut o = new ApexOut();
            Anime2Fx.armor(o, ab, part, Anime2Fx.partBase(part));
            ApexRender.submit(m, c, o, light, OverlayTexture.NO_OVERLAY, null);
            m.popPose();
        }
    }

    /** A cape box like Minecraft's (10 x 16 x 1 px, the 64 x 32 cape layout) but {@code len} px long. */
    private static void coat(VertexConsumer vc, PoseStack.Pose e, float len, int light) {
        float x0 = -5 * PX, x1 = 5 * PX, y1 = len * PX, z0 = -PX, z1 = 0;
        float u = 1 / 64f, v = 1 / 32f;
        // outside (seen from behind): u 1..11, v 1..17
        quad(vc, e, x1, 0, z0, x0, 0, z0, x0, y1, z0, x1, y1, z0, 11 * u, v, u, v, u, 17 * v, 11 * u, 17 * v, light, 0, 0, -1);
        // inside: u 12..22
        quad(vc, e, x0, 0, z1, x1, 0, z1, x1, y1, z1, x0, y1, z1, 12 * u, v, 22 * u, v, 22 * u, 17 * v, 12 * u, 17 * v, light, 0, 0, 1);
        // the edges
        quad(vc, e, x0, 0, z0, x0, 0, z1, x0, y1, z1, x0, y1, z0, 0, v, u, v, u, 17 * v, 0, 17 * v, light, -1, 0, 0);
        quad(vc, e, x1, 0, z1, x1, 0, z0, x1, y1, z0, x1, y1, z1, 11 * u, v, 12 * u, v, 12 * u, 17 * v, 11 * u, 17 * v, light, 1, 0, 0);
        quad(vc, e, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, 11 * u, 0, 11 * u, v, 21 * u, v, 21 * u, 0, light, 0, 1, 0);
    }
}
