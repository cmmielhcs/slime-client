package net.slimeclient.gui.home;

import com.mojang.authlib.GameProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.entity.state.PlayerRenderState;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.client.resources.PlayerSkin;
import net.slimeclient.cosmetic.Cosmetics;
import net.slimeclient.cosmetic.Wearer;
import net.slimeclient.emote.Emote;
import net.slimeclient.emote.EmoteState;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 2.38: a skin standing in the Slime Client main menu and setup – you, or a party member. It is drawn from a render state
 * made by hand (no world is loaded there), wears its Slime cosmetics, looks at the mouse, nods, waves and walks in.
 */
public final class MenuAvatar {
    /** Render state ids the menu skins use; the cosmetic renderer asks {@link #wearer} for them. */
    private static final int FIRST_ID = -737_000;
    private static final Map<Integer, MenuAvatar> LIVE = new ConcurrentHashMap<>();
    private static final Map<UUID, PlayerSkin> SKINS = new ConcurrentHashMap<>();
    private static final Map<UUID, Boolean> ASKED = new ConcurrentHashMap<>();
    private static int nextId = FIRST_ID;

    public final UUID uuid;
    public final String name;
    private final int id;
    private final PlayerRenderState state = new PlayerRenderState();
    private final long born = System.currentTimeMillis();

    // where it stands (screen offset in avatar heights), and the walk towards it
    private float offset, walkFrom;
    private long walkStart = -1, walkMs;
    private long waveAt = -1, nodAt = -1;
    private float headYaw, headPitch, turn, walkPos;
    private long lastNs;

    // 2.38: picked up with the mouse. Positions are feet offsets from its place in avatar heights (y < 0 = in the air).
    private static final int HOME = 0, HELD = 1, FALLING = 2, LANDED = 3, BACK = 4;
    private int mode = HOME;
    private float px, py, vx, vy, roll, rollV, grabDx, grabDy, tx, ty, swing;
    private long landAt;
    /** where it was drawn last: feet x and y, size, home foot y (for the shadow and the mouse) */
    private float lastFeetX, lastFeetY, lastSize, lastHomeY;

    public MenuAvatar(UUID uuid, String name) {
        this.uuid = uuid;
        this.name = name;
        this.id = nextId--;
        LIVE.put(id, this);
        if (!Cosmetics.isLocalPlayer(uuid)) net.slimeclient.net.SlimeNet.MENU_LOOKUPS.add(uuid);
    }

    /** The local player as a menu skin. */
    public static MenuAvatar me() {
        Minecraft mc = Minecraft.getInstance();
        GameProfile p = mc.getGameProfile();
        return new MenuAvatar(p.getId(), p.getName());
    }

    /** Stop drawing this skin's cosmetics (the screen it stood in has closed). */
    public void dispose() {
        LIVE.remove(id);
        net.slimeclient.net.SlimeNet.MENU_LOOKUPS.remove(uuid);
    }

    /** Called by the cosmetic renderer for every player it draws: a menu skin, or null for a player in the world. */
    public static Wearer wearer(int stateId) {
        if (stateId > FIRST_ID || stateId < FIRST_ID - 100_000) return null;
        MenuAvatar a = LIVE.get(stateId);
        return a == null ? null : Wearer.menu(a.uuid, a.walkPos * 0.3);
    }

    // ------------------------------------------------------------------ animations
    /** Walk in from {@code from} (in avatar heights, negative = from the left) over {@code ms}, then wave. */
    public void walkIn(float from, long delayMs, long ms) {
        walkFrom = from;
        walkStart = System.currentTimeMillis() + delayMs;
        walkMs = ms;
        waveAt = walkStart + ms + 150;
    }

    public void wave(long delayMs) {
        waveAt = System.currentTimeMillis() + delayMs;
    }

    public void nod() {
        nodAt = System.currentTimeMillis();
    }

    public void place(float offset) {
        this.offset = offset;
    }

    /** 0..1 how far the walk-in got (1 = standing at its place). */
    public float arrived() {
        if (walkStart < 0) return 1;
        return Math.max(0, Math.min(1, (System.currentTimeMillis() - walkStart) / (float) walkMs));
    }

    /** Picks it up where the mouse is ({@code mx/my} screen pixels). */
    public void grab(double mx, double my) {
        if (lastSize <= 0) return;
        grabDx = Math.max(-0.3f, Math.min(0.3f, (float) (mx - lastFeetX) / lastSize));
        grabDy = Math.max(0.7f, Math.min(1.7f, (float) (lastFeetY - my) / lastSize));
        mode = HELD;
        drag(mx, my);
    }

    public void drag(double mx, double my) {
        if (mode != HELD || lastSize <= 0) return;
        float homeX = lastFeetX - px * lastSize;
        tx = (float) (mx - homeX) / lastSize - grabDx;
        ty = Math.min(0.15f, (float) (my - lastHomeY) / lastSize + grabDy);
    }

    /** Let go: it keeps a bit of the throw, falls, lands with a sneak and walks back if it ended up far away. */
    public void release() {
        if (mode != HELD) return;
        mode = FALLING;
        vy = Math.max(-6, Math.min(6, vy));
        vx = Math.max(-8, Math.min(8, vx));
    }

    public boolean held() {
        return mode == HELD;
    }

    /** True when (mx, my) is on the skin as it was drawn last. */
    public boolean over(double mx, double my) {
        if (lastSize <= 0) return false;
        return Math.abs(mx - lastFeetX) < lastSize * 0.42f && my < lastFeetY + lastSize * 0.05f && my > lastFeetY - lastSize * 1.95f;
    }

    /** The feet as drawn last (for the camera to look at). */
    public float feetX() {
        return lastFeetX;
    }

    public float feetY() {
        return lastFeetY;
    }

    /** Moves the picked-up / falling / walking-back skin one frame on. */
    private void physics(float dt, long now) {
        switch (mode) {
            case HELD -> {
                float k = Math.min(1, dt * 22);
                float nx = px + (tx - px) * k, ny = py + (ty - py) * k;
                if (dt > 0) {
                    vx += ((nx - px) / dt - vx) * Math.min(1, dt * 12);
                    vy += ((ny - py) / dt - vy) * Math.min(1, dt * 12);
                }
                px = nx;
                py = ny;
            }
            case FALLING -> {
                vy += 26 * dt;
                vx *= (float) Math.exp(-dt * 0.8);
                px += vx * dt;
                py += vy * dt;
                if (py >= 0) {
                    py = 0;
                    vy = 0;
                    vx = 0;
                    mode = LANDED;
                    landAt = now;
                    net.slimeclient.util.UiSound.play(net.slimeclient.util.UiSound.Kind.CLICK);
                }
            }
            case LANDED -> {
                if (now - landAt > 420) mode = Math.abs(px) > 0.3f ? BACK : HOME;
            }
            case BACK -> {
                float step = 1.7f * dt;
                walkPos += dt * 9f;
                if (Math.abs(px) <= step) {
                    px = 0;
                    mode = HOME;
                } else px -= Math.signum(px) * step;
            }
            default -> {
                px *= (float) Math.exp(-dt * 6);
                if (py < 0) mode = FALLING;
            }
        }
        // the body swings like hanging from the hand: it leans against the way it is pulled, then wobbles back
        float want = mode == HELD ? Math.max(-38, Math.min(38, -vx * 7f)) : 0;
        rollV += ((want - roll) * 90 - rollV * 11) * dt;
        roll += rollV * dt;
        float sp = (float) Math.hypot(vx, vy);
        if (mode == HELD) swing += dt * (4 + Math.min(14, sp * 3));
    }

    public boolean walking() {
        float a = arrived();
        return walkStart >= 0 && a > 0 && a < 1;
    }

    // ------------------------------------------------------------------ skin
    private PlayerSkin skin() {
        Minecraft mc = Minecraft.getInstance();
        boolean self = Cosmetics.isLocalPlayer(uuid);
        if (self && net.slimeclient.cosmetic.SkinChanger.texture != null) {
            var t = net.slimeclient.cosmetic.SkinChanger.texture;
            PlayerSkin base = base(mc, true);
            return new PlayerSkin(t, null, base.capeTexture(), base.elytraTexture(),
                    net.slimeclient.cosmetic.SkinChanger.slim ? PlayerSkin.Model.SLIM : PlayerSkin.Model.WIDE, base.secure());
        }
        return base(mc, self);
    }

    private PlayerSkin base(Minecraft mc, boolean self) {
        PlayerSkin known = SKINS.get(uuid);
        if (known != null) return known;
        if (self && mc.getGameProfile().getProperties().containsKey("textures")) return mc.getSkinManager().getInsecureSkin(mc.getGameProfile());
        if (ASKED.putIfAbsent(uuid, true) == null) {
            // ask Mojang for the profile with its textures, then the skin manager for the skin itself
            java.util.concurrent.CompletableFuture.supplyAsync(() -> mc.getMinecraftSessionService().fetchProfile(uuid, false))
                    .thenCompose(r -> r == null ? java.util.concurrent.CompletableFuture.completedFuture(java.util.Optional.<PlayerSkin>empty())
                            : mc.getSkinManager().getOrLoad(r.profile()))
                    .thenAccept(s -> s.ifPresent(v -> SKINS.put(uuid, v)));
        }
        return net.minecraft.client.resources.DefaultPlayerSkin.get(uuid);
    }

    /** The cape: your Slime cape (or a party member's), as in the world. */
    private PlayerSkin withCape(PlayerSkin s) {
        Cosmetics.Look look = Cosmetics.lookFor(uuid);
        if (look == null || look.cape() == null) return s;
        var cape = look.cape().texture();
        boolean coat = net.slimeclient.cosmetic.Anime2Fx.ownCoat(net.slimeclient.cosmetic.ApexFx.bundle(look.cape()));
        return new PlayerSkin(s.texture(), s.textureUrl(), coat ? null : cape, s.elytraTexture(), s.model(), s.secure());
    }

    // ------------------------------------------------------------------ drawing
    /**
     * Draws the skin with its feet at ({@code cx}, {@code footY}), {@code size} pixels per block. {@code lookX/lookY} is
     * where it looks (the mouse); {@code parallax} −1..1 turns the whole body a little with the mouse.
     */
    public void draw(GuiGraphics ctx, float cx, float footY, float size, double lookX, double lookY, float parallax) {
        long nowNs = System.nanoTime();
        float dt = lastNs == 0 ? 0 : Math.min(0.05f, (nowNs - lastNs) / 1e9f);
        lastNs = nowNs;
        long now = System.currentTimeMillis();
        float t = (now - born) / 1000f;

        // ---- walk-in: from the side to its place, legs swinging, then it turns to face you
        float arrived = arrived();
        boolean walking = walking();
        float ease = 1 - (1 - arrived) * (1 - arrived);
        float homeX = cx + (walkFrom * (1 - ease) + offset) * size * 1.8f;
        if (walkStart >= 0 && arrived <= 0) return; // not on screen yet
        physics(dt, now);
        float x = homeX + px * size, feetY = footY + py * size;
        lastFeetX = x;
        lastFeetY = feetY;
        lastSize = size;
        lastHomeY = footY;
        boolean back = mode == BACK, crouch = mode == LANDED;
        if (walking) walkPos += dt * 9f;
        float targetTurn = walking ? (walkFrom < 0 ? -80 : 80) : back ? (px > 0 ? 80 : -80) : mode == HELD ? Math.max(-25, Math.min(25, -vx * 4)) : 0;
        turn += (targetTurn - turn) * Math.min(1, dt * (walking || back ? 14 : 5));
        walking |= back;

        // ---- head follows the mouse (and the body a little: parallax)
        float headCx = x, headCy = feetY - size * 1.62f;
        float wantYaw = walking ? 0 : (float) Math.max(-50, Math.min(50, (lookX - headCx) / Math.max(1, size) * 18));
        float wantPitch = walking ? 0 : (float) Math.max(-30, Math.min(35, (lookY - headCy) / Math.max(1, size) * 16));
        headYaw += (wantYaw - headYaw) * Math.min(1, dt * 8);
        headPitch += (wantPitch - headPitch) * Math.min(1, dt * 8);
        float nod = 0;
        if (nodAt > 0) {
            float p = (now - nodAt) / 520f;
            if (p >= 1) nodAt = -1;
            else nod = (float) Math.sin(p * Math.PI * 2) * 16 * (1 - p);
        }

        PlayerRenderState st = state;
        st.entityType = EntityType.PLAYER;
        st.id = id;
        st.skin = withCape(skin());
        st.showHat = st.showJacket = st.showLeftPants = st.showRightPants = st.showLeftSleeve = st.showRightSleeve = true;
        st.showCape = st.skin.capeTexture() != null;
        st.scale = 1;
        st.ageScale = 1;
        st.boundingBoxWidth = 0.6f;
        st.boundingBoxHeight = 1.8f;
        st.eyeHeight = 1.62f;
        st.pose = crouch ? Pose.CROUCHING : Pose.STANDING;
        st.isCrouching = crouch;
        st.nameTag = null;
        st.ageInTicks = t * 20;
        st.bodyRot = 180;
        st.yRot = -headYaw;
        st.xRot = headPitch + nod;
        st.walkAnimationPos = walkPos;
        st.walkAnimationSpeed = walking ? 0.9f : Math.max(0, st.walkAnimationSpeed - dt * 3);
        if (mode == HELD || mode == FALLING) {
            // dangling: arms and legs wobble with how fast it is moved
            st.walkAnimationPos = swing;
            st.walkAnimationSpeed = Math.min(0.75f, 0.22f + (float) Math.hypot(vx, vy) * 0.12f);
        }
        st.capeLean = walking ? 22 : 3 + (float) Math.sin(t * 1.3f) * 1.5f;
        st.capeLean2 = 0;
        st.capeFlap = walking ? (float) Math.sin(walkPos * 0.6f) * 6 : 0;
        // the wave: the Wave emote, faded in and out
        EmoteState es = (EmoteState) (Object) st;
        float wave = waveAt > 0 ? (now - waveAt) / 1000f : -1;
        if (wave >= 0 && wave < Emote.WAVE.seconds) {
            float w = Math.min(1, Math.min(wave / 0.2f, (Emote.WAVE.seconds - wave) / 0.3f));
            es.slime$emote(Emote.WAVE.ordinal() + 1, wave, 0, w);
        } else {
            es.slime$emote(0, 0, 0, 0);
            if (wave >= Emote.WAVE.seconds) waveAt = -1;
        }

        float yaw = turn + parallax * 12; // bodyRot 180 already faces the camera
        float r = (float) Math.toRadians(roll);
        Quaternionf rot = new Quaternionf().rotateZ((float) Math.PI - r).rotateX((float) Math.toRadians(-6)).rotateY((float) Math.toRadians(yaw));
        // the body turns around the hand holding it (or its feet when it stands)
        float pivX = mode == HELD ? x + grabDx * size : x, pivY = mode == HELD ? feetY - grabDy * size : feetY;
        float ox = x - pivX, oy = feetY - size * 0.9f - pivY;
        float ccx = pivX + ox * (float) Math.cos(r) - oy * (float) Math.sin(r), ccy = pivY + ox * (float) Math.sin(r) + oy * (float) Math.cos(r);
        drawState(ctx, st, ccx, ccy, size, new Vector3f(0, 0.9f + 0.0625f, 0), rot);
    }

    /** Where the head top is for a skin drawn at (cx, footY): the nametag goes above it. */
    public float headTop(float footY, float size) {
        return footY - size * 2.0f;
    }

    public float screenX(float cx, float size) {
        float a = arrived();
        float ease = 1 - (1 - a) * (1 - a);
        return cx + (walkFrom * (1 - ease) + offset) * size * 1.8f + px * size;
    }

    /** How high above its ground it is (avatar heights), for the nametag. */
    public float lift() {
        return py;
    }

    /**
     * 2.38: the soft shadow on the ground under the feet, so the skin stands in the picture instead of floating over it.
     * It gets smaller and lighter the higher the skin is held.
     */
    public void shadow(GuiGraphics ctx, float cx, float footY, float size, float alpha) {
        if (walkStart >= 0 && arrived() <= 0) return;
        float h = Math.max(0, -py);
        float k = 1 / (1 + h * 0.8f);
        float x = screenX(cx, size);
        float w = size * 0.95f * (0.55f + 0.45f * k), hgt = size * 0.24f * (0.55f + 0.45f * k);
        int a1 = Math.round(Math.min(1, alpha) * 0.85f * k * 255);
        net.slimeclient.util.Render2D.tinted(ctx, net.slimeclient.util.Render2D.GLOW, x - w / 2, footY - hgt / 2, w, hgt, 0, 0, 64, 64, 64, 64, a1 << 24);
        // contact: a small darker core right under the feet
        int a2 = Math.round(Math.min(1, alpha) * 0.7f * k * k * 255);
        net.slimeclient.util.Render2D.tinted(ctx, net.slimeclient.util.Render2D.GLOW, x - w * 0.3f, footY - hgt * 0.22f, w * 0.6f, hgt * 0.44f, 0, 0, 64, 64, 64, 64, a2 << 24);
    }

    /** 1.21.4 / 1.21.5: the player renderer draws the state straight into the GUI, as the inventory does with an entity. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void drawState(GuiGraphics ctx, PlayerRenderState st, float x, float y, float size, Vector3f off, Quaternionf rot) {
        Minecraft mc = Minecraft.getInstance();
        var renderers = ((net.slimeclient.mixin.PlayerRenderersAccessor) mc.getEntityRenderDispatcher()).slime$playerRenderers();
        net.minecraft.client.renderer.entity.EntityRenderer r = renderers.get(st.skin.model());
        if (r == null) return;
        var pose = ctx.pose();
        pose.pushPose();
        pose.translate(x, y, 50);
        pose.scale(size, size, -size);
        pose.translate(off.x, off.y, off.z);
        pose.mulPose(rot);
        com.mojang.blaze3d.platform.Lighting.setupForEntityInInventory();
        ctx.drawSpecial(buffers -> r.render(st, pose, buffers, 0xF000F0));
        ctx.flush();
        pose.popPose();
        com.mojang.blaze3d.platform.Lighting.setupFor3DItems();
    }
}
