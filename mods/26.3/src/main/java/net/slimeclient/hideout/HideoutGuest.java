package net.slimeclient.hideout;

import com.mojang.authlib.GameProfile;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.phys.Vec3;
import net.slimeclient.SlimeClient;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/** Somebody else in the hideout – or a statue of its owner. Only drawn here: where they are comes from the Slime server. */
public final class HideoutGuest extends RemotePlayer {
    private static final Map<UUID, GameProfile> PROFILES = new ConcurrentHashMap<>();
    private static final Map<UUID, Boolean> ASKED = new ConcurrentHashMap<>();
    private static int nextId = -7400;

    private final UUID skin;
    private final boolean statue;
    private PlayerInfo info;
    private double tx, ty, tz;
    private float tyaw, tpitch;
    private int flags;
    private boolean placed;

    HideoutGuest(ClientLevel level, UUID id, String name, UUID skin, boolean statue) {
        super(level, new GameProfile(id, name));
        this.skin = skin;
        this.statue = statue;
        setId(nextId--);
        // everybody's profile has their skin; it is asked for once per game
        if (ASKED.putIfAbsent(skin, true) == null) CompletableFuture.runAsync(() -> {
            try {
                GameProfile p = HideoutCompat.profile(skin);
                if (p != null) PROFILES.put(skin, p);
            } catch (Throwable t) {
                SlimeClient.LOG.debug("skin of a hideout visitor", t);
            }
        });
        info = new PlayerInfo(new GameProfile(skin, name), false);
    }

    @Override
    protected PlayerInfo getPlayerInfo() {
        GameProfile p = PROFILES.get(skin);
        if (p != null && info != null && info.getProfile() != p) info = new PlayerInfo(p, false);
        return info;
    }

    // the hat, jacket and sleeves are always on: their own settings are not known here
    @Override
    public boolean isModelPartShown(PlayerModelPart part) {
        return true;
    }

    // nothing but this game moves it
    @Override
    protected boolean isLocalClientAuthoritative() {
        return true;
    }

    @Override
    public boolean isSpectator() {
        return false;
    }

    @Override
    public boolean isCreative() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean shouldShowName() {
        return !statue && super.shouldShowName();
    }

    void put(double x, double y, double z, float yaw, float pitch, float size) {
        setPos(x, y, z);
        xo = xOld = x;
        yo = yOld = y;
        zo = zOld = z;
        setYRot(yaw);
        yRotO = yaw;
        setXRot(pitch);
        xRotO = pitch;
        yHeadRot = yHeadRotO = yaw;
        yBodyRot = yBodyRotO = yaw;
        tx = x;
        ty = y;
        tz = z;
        tyaw = yaw;
        tpitch = pitch;
        placed = true;
        var scale = getAttribute(Attributes.SCALE);
        if (scale != null) scale.setBaseValue(size);
    }

    void go(double x, double y, double z, float yaw, float pitch, int f) {
        if (!placed || distanceToSqr(x, y, z) > 100) put(x, y, z, yaw, pitch, 1);
        tx = x;
        ty = y;
        tz = z;
        tyaw = yaw;
        tpitch = pitch;
        if ((f & 4) != 0 && (flags & 4) == 0) HideoutCompat.swing(this);
        flags = f;
    }

    @Override
    public void tick() {
        // moved first: the walking animation is worked out from this movement
        double k = 0.45;
        setDeltaMovement(Vec3.ZERO);
        setPos(getX() + (tx - getX()) * k, getY() + (ty - getY()) * k, getZ() + (tz - getZ()) * k);
        float yaw = getYRot() + Mth.wrapDegrees(tyaw - getYRot()) * 0.5f;
        setYRot(yaw);
        setYHeadRot(yaw);
        setXRot(getXRot() + (tpitch - getXRot()) * 0.5f);
        setShiftKeyDown((flags & 1) != 0);
        setSprinting((flags & 2) != 0);
        super.tick();
        if (statue) {
            yBodyRot = yBodyRotO = tyaw;
            return;
        }
        Pose pose = (flags & 1) != 0 ? Pose.CROUCHING : Pose.STANDING;
        if (getPose() != pose) setPose(pose);
    }
}
