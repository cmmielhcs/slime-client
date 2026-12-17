package net.slimeclient.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.phys.AABB;

/**
 * 2.38 Block Outline extras: the looked-at block filled with a colour, and its edges drawn through the blocks in front
 * (thin bars without a depth test, so they show from every side). {@code fill}/{@code edges}: ARGB, 0 = not drawn.
 */
public final class OutlineShapes {
    private OutlineShapes() {}

    private static final int LIGHT = 0xF000F0;
    private static final net.minecraft.resources.Identifier WHITE = net.minecraft.resources.Identifier.fromNamespaceAndPath("slimeclient", "textures/misc/white.png");

    // ---- 2.38 Animated: the outline slides from block to block instead of jumping
    private static AABB cur;
    private static long lastFrame;

    /**
     * The box to draw this frame: {@code local} is the shape's bounds around block corner {@code ox/oy/oz} (world
     * coordinates); the answer is around the same corner, somewhere on the way from the last box to this one.
     */
    public static AABB animate(AABB local, double ox, double oy, double oz) {
        AABB target = local.move(ox, oy, oz);
        long now = System.nanoTime();
        float dt = lastFrame == 0 ? 1 : (now - lastFrame) / 1e9f;
        lastFrame = now;
        // first outline after a while, or a jump far away: start right there
        if (cur == null || dt > 0.25f || cur.getCenter().distanceToSqr(target.getCenter()) > 64) cur = target;
        else {
            double k = 1 - Math.exp(-dt * 20);
            cur = new AABB(cur.minX + (target.minX - cur.minX) * k, cur.minY + (target.minY - cur.minY) * k, cur.minZ + (target.minZ - cur.minZ) * k,
                    cur.maxX + (target.maxX - cur.maxX) * k, cur.maxY + (target.maxY - cur.maxY) * k, cur.maxZ + (target.maxZ - cur.maxZ) * k);
        }
        return cur.move(-ox, -oy, -oz);
    }

    /** Edges as thin bars: through the blocks in front ({@code through}) or hidden by them like Minecraft's outline. */
    public static void submitEdges(PoseStack pose, SubmitNodeCollector queue, AABB b, int edges, boolean through) {
        AABB o = b.inflate(through ? 0.004 : 0.002);
        double t = through ? 0.009 : 0.006;
        queue.submitCustomGeometry(pose, through ? RenderTypes.textSeeThrough(WHITE) : RenderTypes.debugFilledBox(), (p, vc) -> {
            double[] xs = {o.minX, o.maxX}, ys = {o.minY, o.maxY}, zs = {o.minZ, o.maxZ};
            for (double y : ys) for (double z : zs) box(p, vc, o.minX - t, y - t, z - t, o.maxX + t, y + t, z + t, edges);
            for (double x : xs) for (double z : zs) box(p, vc, x - t, o.minY - t, z - t, x + t, o.maxY + t, z + t, edges);
            for (double x : xs) for (double y : ys) box(p, vc, x - t, y - t, o.minZ - t, x + t, y + t, o.maxZ + t, edges);
        });
    }

    public static void submit(PoseStack pose, SubmitNodeCollector queue, AABB b, int fill, int edges) {
        boolean through = edges != 0;
        if (fill != 0) {
            AABB f = b.inflate(0.003);
            queue.submitCustomGeometry(pose, through ? RenderTypes.textSeeThrough(WHITE) : RenderTypes.debugFilledBox(),
                    (p, vc) -> box(p, vc, f.minX, f.minY, f.minZ, f.maxX, f.maxY, f.maxZ, fill));
        }
        if (through) {
            AABB o = b.inflate(0.004);
            double t = 0.009;
            queue.submitCustomGeometry(pose, RenderTypes.textSeeThrough(WHITE), (p, vc) -> {
                double[] xs = {o.minX, o.maxX}, ys = {o.minY, o.maxY}, zs = {o.minZ, o.maxZ};
                for (double y : ys) for (double z : zs) box(p, vc, o.minX - t, y - t, z - t, o.maxX + t, y + t, z + t, edges);
                for (double x : xs) for (double z : zs) box(p, vc, x - t, o.minY - t, z - t, x + t, o.maxY + t, z + t, edges);
                for (double x : xs) for (double y : ys) box(p, vc, x - t, y - t, o.minZ - t, x + t, y + t, o.maxZ + t, edges);
            });
        }
    }

    /** A box, every face both ways round (the see-through type does not cull, the filled one might). */
    private static void box(PoseStack.Pose p, VertexConsumer vc, double x0, double y0, double z0, double x1, double y1, double z1, int c) {
        float a = (float) x0, b = (float) y0, d = (float) z0, e = (float) x1, f = (float) y1, g = (float) z1;
        quad(p, vc, a, b, d, e, b, d, e, b, g, a, b, g, c); // bottom
        quad(p, vc, a, f, d, a, f, g, e, f, g, e, f, d, c); // top
        quad(p, vc, a, b, d, a, f, d, e, f, d, e, b, d, c); // north
        quad(p, vc, a, b, g, e, b, g, e, f, g, a, f, g, c); // south
        quad(p, vc, a, b, d, a, b, g, a, f, g, a, f, d, c); // west
        quad(p, vc, e, b, d, e, f, d, e, f, g, e, b, g, c); // east
    }

    private static void quad(PoseStack.Pose p, VertexConsumer vc, float x1, float y1, float z1, float x2, float y2, float z2,
                             float x3, float y3, float z3, float x4, float y4, float z4, int c) {
        v(p, vc, x1, y1, z1, c); v(p, vc, x2, y2, z2, c); v(p, vc, x3, y3, z3, c); v(p, vc, x4, y4, z4, c);
        v(p, vc, x4, y4, z4, c); v(p, vc, x3, y3, z3, c); v(p, vc, x2, y2, z2, c); v(p, vc, x1, y1, z1, c);
    }

    private static void v(PoseStack.Pose p, VertexConsumer vc, float x, float y, float z, int c) {
        vc.addVertex(p, x, y, z).setColor(c).setUv(0.5f, 0.5f).setLight(LIGHT);
    }
}
