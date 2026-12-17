package net.slimeclient.cosmetic;

import net.minecraft.client.player.AbstractClientPlayer;

import java.util.UUID;

/**
 * 2.38: who wears the cosmetics being drawn – a player in the world, or one of the skins standing in the Slime Client
 * main menu (no world loaded there, so there is no entity to ask). The cosmetic renderer only reads these few things.
 */
public final class Wearer {
    private final AbstractClientPlayer p;
    private final UUID id;
    private final double x, z;

    private Wearer(AbstractClientPlayer p, UUID id, double x, double z) {
        this.p = p;
        this.id = id;
        this.x = x;
        this.z = z;
    }

    public static Wearer of(AbstractClientPlayer p) {
        return new Wearer(p, p.getUUID(), 0, 0);
    }

    /** A menu skin: standing on the ground, never flying; {@code x} moves while it walks in so capes and wings react. */
    public static Wearer menu(UUID id, double x) {
        return new Wearer(null, id, x, 0);
    }

    public AbstractClientPlayer player() {
        return p;
    }

    public UUID getUUID() {
        return id;
    }

    public double getX() {
        return p != null ? p.getX() : x;
    }

    public double getY() {
        return p != null ? p.getY() : 0;
    }

    public double getZ() {
        return p != null ? p.getZ() : z;
    }

    public double xo() {
        return p != null ? p.xo : x;
    }

    public double zo() {
        return p != null ? p.zo : z;
    }

    public float yBodyRot() {
        return p != null ? p.yBodyRot : 0;
    }

    public boolean onGround() {
        return p == null || p.onGround();
    }

    public boolean flying() {
        return p != null && p.getAbilities().flying;
    }

    public boolean isFallFlying() {
        return p != null && p.isFallFlying();
    }

    public boolean isInWater() {
        return p != null && p.isInWater();
    }

    public boolean isSprinting() {
        return p != null && p.isSprinting();
    }

    public boolean isSwimming() {
        return p != null && p.isSwimming();
    }

    public double dy() {
        return p != null ? p.getDeltaMovement().y : 0;
    }
}
