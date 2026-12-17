package net.slimeclient.emote;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.slimeclient.SlimeClient;

import java.util.Map;
import java.util.UUID;

/** The web of the Spider Hang: shot from the hand, then the feet hang from it. */
public final class EmoteRope {
    private EmoteRope() {}

    private static final ResourceLocation WEB = ResourceLocation.fromNamespaceAndPath(SlimeClient.MOD_ID, "textures/emote/web.png");
    private static final int LIGHT = 0xF000F0, COLOR = 0xF2FFFFFF;
    private static final float WIDTH = 0.045f, SHOT_AT = 0.2f, SHOT_TIME = 0.16f, SPLAT = 0.85f;

    public static void render(PoseStack m, OrderedSubmitNodeCollector c) {
        Minecraft mc = Minecraft.getInstance();
        if (m == null || c == null || mc.level == null) return;
        float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        for (Map.Entry<UUID, Emotes.Playing> e : Emotes.all()) {
            Emotes.Playing p = e.getValue();
            if (p.emote != Emote.SPIDER || p.weight() <= 0 || p.time() < SHOT_AT) continue;
            Player who = mc.level.getPlayerByUUID(e.getKey());
            if (who != null) rope(m, c, mc, who, p, pt);
        }
    }

    private static void rope(PoseStack m, OrderedSubmitNodeCollector c, Minecraft mc, Player who, Emotes.Playing p, float pt) {
        float t = p.time(), h = Emote.hang(t);
        Vec3 feet = who.getPosition(pt), cam = mc.gameRenderer.getMainCamera().position();
        double yaw = Math.toRadians(who.yBodyRot);
        // the right hand stretched up; hanging, it is the feet that hold on
        Vec3 hand = feet.add(-Math.cos(yaw) * 0.36, 2.0, -Math.sin(yaw) * 0.36);
        Vec3 hold = feet.add(0, p.rise + 1.7, 0);
        Vec3 from = hand.lerp(hold, h);
        Vec3 top = new Vec3(from.x, feet.y + p.web, from.z);
        float shot = Math.min(1, (t - SHOT_AT) / SHOT_TIME);
        Vec3 to = from.lerp(top, shot);
        Vec3 a = from.subtract(cam), b = to.subtract(cam);
        int alpha = (int) (0xF2 * p.weight()) << 24 | COLOR & 0xFFFFFF;
        boolean stuck = shot >= 1;
        c.submitCustomGeometry(m, RenderType.beaconBeam(WEB, true), (pose, vc) -> {
            line(vc, pose, a, b, alpha);
            if (stuck) splat(vc, pose, b, alpha);
        });
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose e, Vec3 v, float u, float w, int color) {
        vc.addVertex(e, (float) v.x, (float) v.y, (float) v.z).setColor(color).setUv(u, w).setLight(LIGHT).setNormal(e, 0, 1, 0);
    }

    /** A flat strip turned to the camera, which sits at the origin here. */
    private static void line(VertexConsumer vc, PoseStack.Pose e, Vec3 a, Vec3 b, int color) {
        Vec3 side = b.subtract(a).cross(a.add(b).scale(0.5));
        if (side.lengthSqr() < 1e-8) return;
        side = side.normalize().scale(WIDTH);
        float v = (float) a.distanceTo(b) * 2;
        vertex(vc, e, a.add(side), 0, 0, color);
        vertex(vc, e, a.subtract(side), 0.12f, 0, color);
        vertex(vc, e, b.subtract(side), 0.12f, v, color);
        vertex(vc, e, b.add(side), 0, v, color);
    }

    /** Where the web sticks: spread out flat, seen from below. */
    private static void splat(VertexConsumer vc, PoseStack.Pose e, Vec3 at, int color) {
        vertex(vc, e, at.add(-SPLAT, 0, -SPLAT), 0.15f, 0, color);
        vertex(vc, e, at.add(SPLAT, 0, -SPLAT), 1, 0, color);
        vertex(vc, e, at.add(SPLAT, 0, SPLAT), 1, 1, color);
        vertex(vc, e, at.add(-SPLAT, 0, SPLAT), 0.15f, 1, color);
    }
}
