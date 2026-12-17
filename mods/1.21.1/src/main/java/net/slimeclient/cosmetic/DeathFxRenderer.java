package net.slimeclient.cosmetic;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import net.slimeclient.SlimeClient;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Plays death effects (DeathFx) where Slime Client players die – yours and everyone else's – and draws
 * them into the world after the entities, so they stay visible after the body is gone.
 */
public final class DeathFxRenderer {
    private DeathFxRenderer() {}

    private static final ResourceLocation ATLAS = ResourceLocation.fromNamespaceAndPath(SlimeClient.MOD_ID, "textures/cosmetic/death_fx.png");
    private static final int FULL_BRIGHT = 0xF000F0;
    /** Whether each player in the world was dead last tick – an effect starts on the change to dead. */
    private static final Map<UUID, Boolean> DEAD = new HashMap<>();

    public static void register() {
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
                default -> null;
            };
            if (ev != null) mc.level.playLocalSound(x, y, z, ev, SoundSource.PLAYERS, volume, pitch, false);
        };
        net.slimeclient.platform.Hooks.BEFORE_ENTITIES.add((slimeM, slimeQ) -> render(slimeM, slimeQ, net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera()));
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
            if (dead && Boolean.FALSE.equals(was) && !p.isInvisible()) play(id, p.getX(), p.getY(), p.getZ());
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
        DeathFx.start(e.kind(), mc.player.getX() - Math.sin(yaw) * 4, mc.player.getY(), mc.player.getZ() + Math.cos(yaw) * 4);
    }
    /** Starts the death effect the player wears (if any) at the given spot. */
    public static void play(UUID player, double x, double y, double z) {
        Cosmetics.Look look = Cosmetics.lookFor(player);
        if (look == null || look.death() == null) return;
        net.slimeclient.SlimeClient.LOG.info("Death effect {} for {}", look.death().id(), player);
        DeathFx.start(look.death().kind(), x, y, z);
    }

    private static void render(PoseStack m, MultiBufferSource vcp, Camera cam) {
        if (DeathFx.isEmpty() || m == null || vcp == null || cam == null) return;
        Vec3 c = cam.getPosition();
        List<DeathFx.Quad> quads = DeathFx.frame(c.x, c.y, c.z, cam.getYRot(), cam.getXRot());
        PoseStack.Pose e = m.last();
        // one pass per render layer, so a buffer is never switched mid-write
        for (int layer = 0; layer < 3; layer++) {
            RenderType rl = layer == DeathFx.RAYS ? RenderType.lightning() : layer == DeathFx.GLOW ? RenderType.eyes(ATLAS) : RenderType.entityTranslucent(ATLAS);
            VertexConsumer vc = null;
            for (DeathFx.Quad q : quads) {
                if (q.layer != layer) continue;
                if (vc == null) vc = vcp.getBuffer(rl);
                if (layer == DeathFx.RAYS) {
                    // rays and bolts are seen from both sides
                    for (int k = 0; k < 4; k++) vc.addVertex(e, q.pos[k * 3], q.pos[k * 3 + 1], q.pos[k * 3 + 2]).setColor(q.color[k]);
                    for (int k = 3; k >= 0; k--) vc.addVertex(e, q.pos[k * 3], q.pos[k * 3 + 1], q.pos[k * 3 + 2]).setColor(q.color[k]);
                } else {
                    for (int k = 0; k < 4; k++) {
                        vc.addVertex(e, q.pos[k * 3], q.pos[k * 3 + 1], q.pos[k * 3 + 2]).setColor(q.color[k]).setUv(q.uv[k * 2], q.uv[k * 2 + 1])
                                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(e, q.nx, q.ny, q.nz);
                    }
                }
            }
            if (vc != null && vcp instanceof MultiBufferSource.BufferSource imm) imm.endBatch(rl);
        }
    }
}
