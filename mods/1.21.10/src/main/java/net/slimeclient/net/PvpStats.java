package net.slimeclient.net;

import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/**
 * PvP stats (2.25) on servers: hit accuracy (your hits on players per swing – mining and placing blocks don't count),
 * your longest combo (hits on a player in a row without being hit back, at most 3 s apart). Sent to the Slime server
 * every 20 s; it adds them up per server, next to the kills, deaths and killstreaks it already counts.
 */
public final class PvpStats {
    private PvpStats() {}

    private static final long SEND_EVERY = 20_000, COMBO_GAP = 3000;
    private static int swings, hits, combo, bestCombo;
    private static long lastHitAt, lastSent;
    private static int lastHurt;

    private static boolean onServer(Minecraft mc) {
        return mc.player != null && mc.level != null && !mc.hasSingleplayerServer() && mc.getCurrentServer() != null;
    }

    /** The attack key was pressed (Minecraft.startAttack): a swing, unless you aim at a block (mining). */
    public static void onSwing(Minecraft mc) {
        if (!onServer(mc)) return;
        var hr = mc.hitResult;
        if (hr != null && hr.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK) return;
        swings++;
    }

    /** You hit something: a hit when it is a player. */
    public static void onAttack(Entity target) {
        Minecraft mc = Minecraft.getInstance();
        if (!onServer(mc) || !(target instanceof Player) || target == mc.player) return;
        long now = System.currentTimeMillis();
        hits++;
        combo = now - lastHitAt <= COMBO_GAP ? combo + 1 : 1;
        lastHitAt = now;
        bestCombo = Math.max(bestCombo, combo);
    }

    public static void tick(Minecraft mc) {
        if (mc.player == null) return;
        // being hit ends your combo
        int hurt = mc.player.hurtTime;
        if (hurt > lastHurt) combo = 0;
        lastHurt = hurt;
        if (System.currentTimeMillis() - lastHitAt > COMBO_GAP) combo = 0;
        long now = System.currentTimeMillis();
        if (now - lastSent < SEND_EVERY) return;
        lastSent = now;
        if (swings == 0 && hits == 0) return;
        if (!onServer(mc)) {
            swings = hits = bestCombo = 0;
            return;
        }
        JsonObject b = new JsonObject();
        b.addProperty("kind", "pvp");
        b.addProperty("swings", Math.max(swings, hits));
        b.addProperty("hits", hits);
        b.addProperty("combo", bestCombo);
        swings = hits = bestCombo = 0;
        SlimeNet.post("/api/stats/event", b);
    }
}
