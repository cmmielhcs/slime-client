package net.slimeclient.emote;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.slimeclient.cosmetic.ApexData;
import net.slimeclient.cosmetic.ApexFx;
import net.slimeclient.emote.EmoteSound.Sfx;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The Time Control duel (as "anime-cosmetics.html" plays it on key H): when one player does Blade Duel and another
 * Pistol Duel within 1.5 s and at most 16 blocks apart, both fight it out for 9.4 s in the middle between them – blinks,
 * dashes, slashes, shots, the clash in the air and the big explosion. Every client sees both emotes, so every client
 * starts the same duel on its own (no server part). The fighters are the real players, posed and moved by the page's
 * recording; the effects are the recording's meshes and particles, played like an Apex death in the world.
 */
public final class KurumiDuel {
    private KurumiDuel() {}

    /** Page pixels in blocks; the fighters start 13 px before and after the middle. */
    private static final float PXW = 1 / 16f, START = 13;
    private static final long WINDOW_MS = 1500;
    private static final double REACH = 16;
    /** The blade fighter (Frost Queen) and the pistol fighter (Original). */
    public static final int BLADE = 1, PISTOL = 2;

    /** What the render state of a fighter carries: the role, the duel's time, its origin from the player's feet, its yaw. */
    public record View(int role, float t, float ox, float oy, float oz, float yaw, float k) {}

    private static final class Duel {
        UUID blade, pistol;
        long start;
        double x, y, z;
        float yaw;
        ApexFx.Death fx;
        int cue;
        boolean over;

        float time() {
            return (System.currentTimeMillis() - start) / 1000f;
        }
    }

    private static final List<Duel> DUELS = new ArrayList<>();
    /** Emotes that already started a duel: one emote fights once. */
    private static final java.util.Set<Emotes.Playing> USED = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

    /** The moments the duel makes a sound: the pistol's 12 shots, the clash in the air, the charged shot and the final blast. */
    private static final float[] CUE_T = {1.77f, 1.92f, 2.07f, 2.47f, 2.62f, 3.32f, 3.36f, 3.97f, 4.12f, 4.47f, 4.82f, 4.94f, 5.06f, 5.75f, 7.1f};
    private static final Sfx[] CUE_S = {Sfx.GUNSHOT, Sfx.GUNSHOT, Sfx.GUNSHOT, Sfx.GUNSHOT, Sfx.GUNSHOT, Sfx.GUNSHOT, Sfx.WHOOSH, Sfx.GUNSHOT,
            Sfx.GUNSHOT, Sfx.GUNSHOT, Sfx.GUNSHOT, Sfx.GUNSHOT, Sfx.GUNSHOT, Sfx.MUSKET, Sfx.MUSKET};

    private static ApexData.Bundle data() {
        ApexData.Bundle b = ApexData.get("kurumiduel");
        return b == null || b.duel == null || b.duelg == null ? null : b;
    }

    private static float length() {
        ApexData.Bundle b = data();
        return b == null ? 9.4f : b.duel.duration();
    }

    private static Duel of(UUID id) {
        for (Duel d : DUELS) if (!d.over && (id.equals(d.blade) || id.equals(d.pistol))) return d;
        return null;
    }

    /** True while {@code id} fights: their emote keeps going until the duel is over. */
    public static boolean holds(UUID id) {
        Duel d = of(id);
        return d != null && d.time() < length();
    }

    private static boolean fighting(Emotes.Playing p, Emote e) {
        return p != null && p.emote == e && p.stopping == 0;
    }

    /** Called every client tick from {@link Emotes#tick}: ends duels, finds new ones, plays the sounds. */
    static void tick(Minecraft mc) {
        if (mc.level == null) {
            for (Duel d : DUELS) if (d.fx != null) ApexFx.stopDeath(d.fx);
            DUELS.clear();
            return;
        }
        float len = length();
        for (int i = DUELS.size() - 1; i >= 0; i--) {
            Duel d = DUELS.get(i);
            boolean on = fighting(Emotes.of(d.blade), Emote.KURUMI_BLADE) && fighting(Emotes.of(d.pistol), Emote.KURUMI_PISTOL);
            float t = d.time();
            if (!on && t < len) {
                // someone walked away: the duel is off, its effects go with it
                if (d.fx != null) ApexFx.stopDeath(d.fx);
                DUELS.remove(i);
                continue;
            }
            if (t >= len) {
                d.over = true;
                DUELS.remove(i);
                continue;
            }
            boolean mine = mc.player != null && (mc.player.getUUID().equals(d.blade) || mc.player.getUUID().equals(d.pistol));
            Vec3 mid = new Vec3(d.x, d.y + 1, d.z);
            while (d.cue < CUE_T.length && CUE_T[d.cue] <= t) EmoteSound.sfx(CUE_S[d.cue++], mine, mid);
        }
        if (data() == null) return;
        List<Map.Entry<UUID, Emotes.Playing>> blades = new ArrayList<>(), pistols = new ArrayList<>();
        for (Map.Entry<UUID, Emotes.Playing> en : Emotes.all()) {
            Emotes.Playing p = en.getValue();
            if (p.stopping != 0 || USED.contains(p) || of(en.getKey()) != null) continue;
            if (p.emote == Emote.KURUMI_BLADE) blades.add(en);
            else if (p.emote == Emote.KURUMI_PISTOL) pistols.add(en);
        }
        for (Map.Entry<UUID, Emotes.Playing> b : blades) {
            Player pb = mc.level.getPlayerByUUID(b.getKey());
            if (pb == null) continue;
            for (Map.Entry<UUID, Emotes.Playing> g : pistols) {
                if (of(g.getKey()) != null || b.getKey().equals(g.getKey())) continue;
                Player pg = mc.level.getPlayerByUUID(g.getKey());
                if (pg == null || Math.abs(b.getValue().start - g.getValue().start) > WINDOW_MS || pb.distanceTo(pg) > REACH) continue;
                start(b.getKey(), pb, g.getKey(), pg, Math.max(b.getValue().start, g.getValue().start));
                USED.add(b.getValue());
                USED.add(g.getValue());
                break;
            }
        }
    }

    private static void start(UUID blade, Player pb, UUID pistol, Player pg, long at) {
        Duel d = new Duel();
        d.blade = blade;
        d.pistol = pistol;
        d.start = at;
        double fx = pg.getX() - pb.getX(), fz = pg.getZ() - pb.getZ(), len = Math.sqrt(fx * fx + fz * fz);
        if (len < 1e-3) {
            // on the same spot: the blade fighter's way
            double yaw = Math.toRadians(pb.yBodyRot);
            fx = -Math.sin(yaw);
            fz = Math.cos(yaw);
            len = 1;
        }
        fx /= len;
        fz /= len;
        // the page: the blade fighter starts 13 px before the middle, looking at the other one (its +z)
        double mx = (pb.getX() + pg.getX()) / 2, mz = (pb.getZ() + pg.getZ()) / 2;
        d.x = mx - fx * START * PXW;
        d.z = mz - fz * START * PXW;
        d.y = Math.min(pb.getY(), pg.getY());
        d.yaw = (float) Math.atan2(fx, fz);
        ApexData.Bundle b = data();
        d.fx = ApexFx.startClip("kurumi", b.duel, d.x, d.y, d.z, d.yaw, d.time());
        // the sounds that are already past are not played late
        float t = d.time();
        while (d.cue < CUE_T.length && CUE_T[d.cue] <= t) d.cue++;
        DUELS.add(d);
        net.slimeclient.SlimeClient.LOG.info("Kurumi duel: {} (blade) against {} (pistol) at {} {} {}, {} s in", pb.getName().getString(), pg.getName().getString(),
                String.format("%.2f", d.x), String.format("%.2f", d.y), String.format("%.2f", d.z), String.format("%.2f", t));
    }

    /** Fills a player's render state: their part in a duel, or null. */
    public static void extract(Entity e, EmoteState s, float partialTick) {
        Duel d = of(e.getUUID());
        if (d == null) {
            s.slime$setDuel(null);
            return;
        }
        Vec3 p = e.getPosition(partialTick);
        float t = d.time();
        float k = Math.min(1, t / .15f) * Math.min(1, Math.max(0, (length() - t) / .25f));
        s.slime$setDuel(new View(e.getUUID().equals(d.blade) ? BLADE : PISTOL, t, (float) (d.x - p.x), (float) (d.y - p.y), (float) (d.z - p.z), d.yaw, k));
    }

    private static ApexData.Clip clip(View v) {
        ApexData.Bundle b = data();
        return b == null ? null : v.role == BLADE ? b.duel : b.duelg;
    }

    /** The fighter's arms, legs and head as the recording has them; false if this player does not fight. */
    public static boolean pose(HumanoidModel<?> m, EmoteState s) {
        View v = s.slime$duel();
        ApexData.Clip c = v == null ? null : clip(v);
        if (c == null) return false;
        float[] b = ApexFx.clipBones(c, v.t);
        ModelPart[] parts = {m.head, m.body, m.rightArm, m.leftArm, m.rightLeg, m.leftLeg};
        float k = v.k;
        for (int i = 0; i < 6; i++) {
            ModelPart p = parts[i];
            int o = i * 6;
            p.x += (b[o] - p.x) * k;
            p.y += (b[o + 1] - p.y) * k;
            p.z += (b[o + 2] - p.z) * k;
            p.xRot += (b[o + 3] - p.xRot) * k;
            p.yRot += (b[o + 4] - p.yRot) * k;
            p.zRot += (b[o + 5] - p.zRot) * k;
        }
        return true;
    }

    /**
     * Moves the fighter to where the recording has them (blinks, dashes, flips), from the frame vanilla leaves after
     * turning the body ({@code bodyYaw} degrees, up +y, front -z, feet at 0). False if this player does not fight.
     */
    public static boolean body(PoseStack m, EmoteState s, float bodyYaw) {
        View v = s.slime$duel();
        ApexData.Clip c = v == null ? null : clip(v);
        if (c == null) return false;
        float[] r = ApexFx.clipRoot(c, v.t);
        // back to the world's axes at the feet, then the duel's frame (page pixels, the blade fighter's start)
        m.mulPose(Axis.YP.rotation((float) Math.toRadians(bodyYaw) - (float) Math.PI));
        m.translate(v.ox, v.oy, v.oz);
        m.mulPose(Axis.YP.rotation(v.yaw));
        m.translate(r[0] * PXW, r[1] * PXW, r[2] * PXW);
        m.mulPose(new org.joml.Quaternionf(r[3], r[4], r[5], r[6]));
        // the page's player faces +z, the model's frame -z
        m.mulPose(Axis.YP.rotation((float) Math.PI));
        return true;
    }
}
