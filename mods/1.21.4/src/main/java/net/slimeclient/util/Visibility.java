package net.slimeclient.util;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

/**
 * Whether the player can actually see an entity (no blocks in between), so outlines never show things behind walls –
 * Slime Client stays legit. Glass and other see-through blocks don't count as walls. Cached per game tick.
 */
public final class Visibility {
    private Visibility() {}

    private static final Map<Integer, Boolean> CACHE = new HashMap<>();
    private static long tick = Long.MIN_VALUE;

    public static boolean visible(Entity e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || e == null) return false;
        long t = mc.level.getGameTime();
        if (t != tick) {
            tick = t;
            CACHE.clear();
        }
        return CACHE.computeIfAbsent(e.getId(), id -> check(mc, e));
    }

    private static boolean check(Minecraft mc, Entity e) {
        Vec3 eye = mc.player.getEyePosition();
        AABB b = e.getBoundingBox();
        Vec3 c = b.getCenter();
        double dx = b.getXsize() * 0.35, dz = b.getZsize() * 0.35;
        // a few points on the body: seen as soon as any of them is in plain sight
        Vec3[] points = {c, new Vec3(c.x, b.maxY - 0.05, c.z), new Vec3(c.x, b.minY + 0.05, c.z),
                new Vec3(c.x + dx, c.y, c.z + dz), new Vec3(c.x - dx, c.y, c.z - dz)};
        for (Vec3 p : points) {
            if (mc.level.clip(new ClipContext(eye, p, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player)).getType() == HitResult.Type.MISS) return true;
        }
        return false;
    }

    /** How far the view reaches before hitting a block, squared (for picking things only up to the first wall). */
    public static double wallDistanceSqr(Vec3 from, Vec3 to) {
        Minecraft mc = Minecraft.getInstance();
        var hit = mc.level.clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
        return hit.getType() == HitResult.Type.MISS ? Double.MAX_VALUE : hit.getLocation().distanceToSqr(from);
    }
}
