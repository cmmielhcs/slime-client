package net.slimeclient.cosmetic;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.slimeclient.compat.SubmitNodeCollector;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import net.slimeclient.SlimeClient;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Plays death effects (DeathFx) where Slime Client players die – yours and everyone else's – and submits
 * them with the world's entities, so they stay visible after the body is gone.
 */
public final class DeathFxRenderer {
    private DeathFxRenderer() {}

    private static final ResourceLocation ATLAS = ResourceLocation.fromNamespaceAndPath(SlimeClient.MOD_ID, "textures/cosmetic/death_fx.png");
    private static final int FULL_BRIGHT = 0xF000F0;
    /** Whether each player in the world was dead last tick – an effect starts on the change to dead. */
    private static final Map<UUID, Boolean> DEAD = new HashMap<>();

    public static void register() {
        CapriPet.chat = msg -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null) mc.player.displayClientMessage(net.minecraft.network.chat.Component.literal(msg), false);
        };
        DeathFx.sounds = (name, x, y, z, volume, pitch) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) return;
            SoundEvent ev = switch (name) {
                case "slime" -> SoundEvents.SLIME_SQUISH;
                case "soul" -> SoundEvents.SOUL_ESCAPE.value();
                case "thunder" -> SoundEvents.LIGHTNING_BOLT_THUNDER;
                case "launch" -> SoundEvents.FIREWORK_ROCKET_LAUNCH;
                case "blast" -> SoundEvents.FIREWORK_ROCKET_BLAST;
                case "dragon" -> SoundEvents.ENDER_DRAGON_DEATH;
                case "explode" -> SoundEvents.GENERIC_EXPLODE.value();
                case "orb" -> SoundEvents.EXPERIENCE_ORB_PICKUP;
                case "beacon" -> SoundEvents.BEACON_ACTIVATE;
                case "chime" -> SoundEvents.AMETHYST_BLOCK_CHIME;
                case "fire" -> SoundEvents.BLAZE_SHOOT;
                case "flap" -> SoundEvents.ENDER_DRAGON_FLAP;
                case "portal" -> SoundEvents.PORTAL_TRIGGER;
                case "glass" -> SoundEvents.GLASS_BREAK;
                default -> null;
            };
            if (ev != null) mc.level.playLocalSound(x, y, z, ev, SoundSource.PLAYERS, volume, pitch, false);
        };
        // the pose stack and buffers may be left out in 1.21.5: positions are camera-relative, the camera turn is in the model-view matrix
        net.slimeclient.platform.Hooks.BEFORE_ENTITIES.add((slimeM, slimeQ) -> render(slimeM != null ? slimeM : new PoseStack(),
                new SubmitNodeCollector(slimeQ != null ? slimeQ : net.minecraft.client.Minecraft.getInstance().renderBuffers().bufferSource())));
    }

    /** Every client tick: start an effect for each player who just died. */
    public static void tick(Minecraft mc) {
        if (mc.level == null) {
            DEAD.clear();
            return;
        }
        Set<UUID> seen = new HashSet<>();
        for (AbstractClientPlayer p : mc.level.players()) {
            UUID id = p.getUUID();
            seen.add(id);
            boolean dead = p.isDeadOrDying() || p.getHealth() <= 0;
            Boolean was = DEAD.put(id, dead);
            if (!dead) GONE.remove(id);
            if (dead && Boolean.FALSE.equals(was) && !p.isInvisible()) play(p);
        }
        DEAD.keySet().retainAll(seen);
    }

    /** Wardrobe "Preview on Me": closes the menu and plays the selected effect a few blocks in front of you. */
    public static void previewSelf() {
        Minecraft mc = Minecraft.getInstance();
        Cosmetics.Entry e = Cosmetics.Type.DEATH.find(Cosmetics.death);
        if (mc.player == null || e == null) return;
        mc.setScreen(null);
        double yaw = Math.toRadians(mc.player.getYRot());
        double x = mc.player.getX() - Math.sin(yaw) * 4, z = mc.player.getZ() + Math.cos(yaw) * 4;
        // the ghost faces you
        if (ApexFx.startDeath(e.id(), x, mc.player.getY(), z, mc.player.getYRot() + 180, mc.player.getSkin().texture()) != null) return;
        if (PackDeath.handles(e.kind())) PackDeath.start(e.kind(), x, mc.player.getY(), z, mc.player.getYRot() + 180, mc.player.getSkin().texture());
        else DeathFx.start(e.kind(), x, mc.player.getY(), z);
    }
    /** Starts the death effect a player wears where they died; the four pack deaths play with a ghost of their body. */
    private static void play(AbstractClientPlayer p) {
        if (PackDeath.capriOn(p.getUUID())) return;
        Cosmetics.Look look = Cosmetics.lookFor(p.getUUID());
        if (look == null || look.death() == null) return;
        String kind = look.death().kind();
        // Apex Pass: the page's death, recorded – the ghost body, the props and the particles
        ApexFx.Death ad = ApexFx.startDeath(look.death().id(), p.getX(), p.getY(), p.getZ(), p.yBodyRot, p.getSkin().texture());
        if (ad != null) {
            GONE.add(p.getUUID());
            ad.owner = p.getUUID();
            ad.light = ApexFx.rig(p.getUUID()).light;
            return;
        }
        if (!PackDeath.handles(kind)) {
            play(p.getUUID(), p.getX(), p.getY(), p.getZ());
            return;
        }
        GONE.add(p.getUUID());
        PackDeath.Effect e = PackDeath.start(kind, p.getX(), p.getY(), p.getZ(), p.yBodyRot, p.getSkin().texture());
        e.owner = p.getUUID();
        // the Knight's last oath: the sword flies off the back, the helm stays on
        e.sword = look.wings() != null && "knight".equals(look.wings().set());
        e.helm = look.bandana() != null && "knight".equals(look.bandana().set());
    }

    /** Capri's laser on a player she killed: it stands in for their body and their own death effect. */
    public static void capri(AbstractClientPlayer v, double[] src) {
        GONE.add(v.getUUID());
        PackDeath.capri(v.getX(), v.getY(), v.getZ(), v.yBodyRot, v.getSkin().texture(), v.getUUID(), src);
    }

    /** Players whose pack death played: their corpse stays hidden until they respawn (nobody gets back up). */
    private static final Set<UUID> GONE = new HashSet<>();

    /** True while a pack death effect stands in for this player's body, and after it until they respawn. */
    public static boolean hidesBody(UUID player) {
        return GONE.contains(player) || PackDeath.hides(player) || ApexFx.hides(player);
    }

    /** Starts the death effect the player wears (if any) at the given spot. */
    public static void play(UUID player, double x, double y, double z) {
        Cosmetics.Look look = Cosmetics.lookFor(player);
        if (look == null || look.death() == null) return;
        net.slimeclient.SlimeClient.LOG.info("Death effect {} for {}", look.death().id(), player);
        DeathFx.start(look.death().kind(), x, y, z);
    }

    private static long lastFrame;

    private static void render(PoseStack m, SubmitNodeCollector c) {
        long now = System.nanoTime();
        float dt = lastFrame == 0 ? 0 : (now - lastFrame) / 1e9f;
        lastFrame = now;
        PackDeath.tick(dt);
        if (m != null && c != null && !PackDeath.active().isEmpty()) renderPack(m, c);
        ApexFx.tick(dt, NametagRenderer.time());
        if (m != null && c != null) renderApex(m, c, dt);
        if (DeathFx.isEmpty() || m == null || c == null) return;
        Camera cam = Minecraft.getInstance().gameRenderer.getMainCamera();
        Vec3 p = cam.getPosition();
        List<DeathFx.Quad> quads = DeathFx.frame(p.x, p.y, p.z, cam.getYRot(), cam.getXRot());
        for (int layer = 0; layer < 3; layer++) {
            final int l = layer;
            if (quads.stream().noneMatch(q -> q.layer == l)) continue;
            RenderType rt = layer == DeathFx.RAYS ? RenderType.dragonRays() : layer == DeathFx.GLOW ? RenderType.eyes(ATLAS) : RenderType.entityTranslucent(ATLAS);
            c.submitCustomGeometry(m, rt, (e, vc) -> {
                for (DeathFx.Quad q : quads) {
                    if (q.layer != l) continue;
                    if (l == DeathFx.RAYS) {
                        // rays and bolts are seen from both sides
                        AuraTextures.light(vc, e, q.pos, 0, q.color, 0);
                    } else {
                        quad(vc, e, q);
                    }
                }
            });
        }
    }

    private static final ResourceLocation FEATHERS = ResourceLocation.fromNamespaceAndPath(SlimeClient.MOD_ID, "textures/cosmetic/death_feathers.png");
    private static final ResourceLocation FLAMES = ResourceLocation.fromNamespaceAndPath(SlimeClient.MOD_ID, "textures/cosmetic/death_flames.png");
    private static final ResourceLocation EMERALD = ResourceLocation.fromNamespaceAndPath(SlimeClient.MOD_ID, "textures/cosmetic/death_emerald.png");
    private static final ResourceLocation PHOENIX = ResourceLocation.fromNamespaceAndPath(SlimeClient.MOD_ID, "textures/cosmetic/death_phoenix.png");

    /** The pack deaths (PackDeath): every layer with its own render type, around the spot of each effect. */
    private static void renderPack(PoseStack m, SubmitNodeCollector c) {
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        for (PackDeath.Effect e : PackDeath.active()) {
            java.util.Map<PackDeath.Layer, List<PackDeath.Quad>> layers = PackDeath.frame(e, (float) (cam.x - e.x), (float) (cam.y - e.y), (float) (cam.z - e.z));
            m.pushPose();
            m.translate(e.x - cam.x, e.y - cam.y, e.z - cam.z);
            ResourceLocation skin = (ResourceLocation) e.skin;
            for (java.util.Map.Entry<PackDeath.Layer, List<PackDeath.Quad>> en : layers.entrySet()) {
                List<PackDeath.Quad> qs = en.getValue();
                if (qs.isEmpty()) continue;
                PackDeath.Layer l = en.getKey();
                RenderType rt = switch (l) {
                    case SKIN -> RenderType.entityCutout(skin);
                    case SKIN_GLOW -> RenderType.eyes(skin);
                    case FEATHERS -> RenderType.entityCutout(FEATHERS);
                    case FEATHERS_SOFT -> RenderType.entityTranslucent(FEATHERS);
                    case FLAMES -> RenderType.entityCutout(FLAMES);
                    case FLAMES_ADD -> RenderType.eyes(FLAMES);
                    case ADD -> RenderType.dragonRays();
                    case COLOR -> RenderType.entityTranslucent(AuraTextures.white());
                    case EMERALD -> RenderType.entityCutout(EMERALD);
                    case PHOENIX -> RenderType.entityTranslucent(PHOENIX);
                };
                c.submitCustomGeometry(m, rt, (pose, vc) -> {
                    for (PackDeath.Quad q : qs) {
                        if (l == PackDeath.Layer.ADD) {
                            // colour only, seen from both sides
                            AuraTextures.light(vc, pose, q.pos, 0, q.colors, 0);
                            continue;
                        }
                        for (int k = 0; k < 4; k++) {
                            vc.addVertex(pose, q.pos[k * 3], q.pos[k * 3 + 1], q.pos[k * 3 + 2]).setColor(q.colors[k]).setUv(q.uv[k * 2], q.uv[k * 2 + 1])
                                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(pose, q.nx, q.ny, q.nz);
                        }
                    }
                });
            }
            m.popPose();
        }
    }

    /** Apex Pass in the world: every player's pet and particles (around their anchor), and the Apex deaths. */
    private static void renderApex(PoseStack m, SubmitNodeCollector c, float dt) {
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        ApexFx.camera(Minecraft.getInstance().gameRenderer.getMainCamera().rotation());
        float t = NametagRenderer.time();
        Minecraft mc = Minecraft.getInstance();
        // in first person your own pet, smoke aura and particles would sit right in your face (and stay a moment after F5)
        UUID self = mc.player != null && mc.options.getCameraType().isFirstPerson() ? mc.player.getUUID() : null;
        for (java.util.Map.Entry<UUID, ApexFx.Rig> en : ApexFx.rigs()) {
            ApexFx.Rig r = en.getValue();
            if (en.getKey().equals(self)) continue;
            ApexOut o = new ApexOut();
            ApexFx.world(o, r, dt, t);
            if (o.isEmpty()) continue;
            m.pushPose();
            m.translate(r.ax - cam.x, r.ay - cam.y, r.az - cam.z);
            ApexRender.submit(m, c, o, r.light, OverlayTexture.NO_OVERLAY, null);
            m.popPose();
        }
        for (ApexFx.Death d : ApexFx.deaths()) {
            ApexOut o = new ApexOut();
            ApexFx.death(o, d);
            if (o.isEmpty()) continue;
            m.pushPose();
            m.translate(d.x - cam.x, d.y - cam.y, d.z - cam.z);
            ApexRender.submit(m, c, o, d.light, OverlayTexture.NO_OVERLAY, (net.minecraft.resources.ResourceLocation) d.skin);
            m.popPose();
        }
    }

    private static void quad(VertexConsumer vc, PoseStack.Pose e, DeathFx.Quad q) {
        for (int k = 0; k < 4; k++) {
            vc.addVertex(e, q.pos[k * 3], q.pos[k * 3 + 1], q.pos[k * 3 + 2]).setColor(q.color[k]).setUv(q.uv[k * 2], q.uv[k * 2 + 1])
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(e, q.nx, q.ny, q.nz);
        }
    }
}
