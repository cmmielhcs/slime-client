package net.slimeclient.replay;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.platform.InputConstants;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ClientConfigurationPacketListenerImpl;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.ClientRegistryLayer;
import net.minecraft.client.multiplayer.CommonListenerCookie;
import net.minecraft.client.multiplayer.LevelLoadTracker;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.PacketListener;
import net.minecraft.network.ProtocolInfo;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.*;
import net.minecraft.network.protocol.cookie.ClientboundCookieRequestPacket;
import net.minecraft.network.protocol.configuration.ClientboundCodeOfConductPacket;
import net.minecraft.network.protocol.configuration.ConfigurationProtocols;
import net.minecraft.network.protocol.game.*;
import net.minecraft.server.ServerLinks;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.Vec3;
import net.slimeclient.SlimeClient;
import net.slimeclient.util.McCompat;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Watching a replay (2.32), the Replay Mod way: the game joins a "server" that is the replay file – the recorded
 * packets are handed to the normal game code, so everything looks exactly as it did. You are an invisible spectator
 * with a camera of your own: following a player, through their eyes, flying free, from above, or along a camera path.
 * Jumping forward plays the packets fast; jumping back clears the world and plays them again up to there.
 */
public final class ReplayPlayer {
    private ReplayPlayer() {}

    public enum Cam {
        FREE("Free"), FOLLOW("Follow"), POV("First Person"), TOP("Top-Down"), PATH("Camera Path");
        public final String label;

        Cam(String label) {
            this.label = label;
        }
    }

    private enum Phase { IDLE, UNPACKING, JOINING, PLAYING }

    private static final Minecraft mc = Minecraft.getInstance();
    /** Your spectator camera's entity id (never one the server used). */
    public static final int CAMERA_ID = -1_987_654;
    private static final UUID CAMERA_UUID = UUID.nameUUIDFromBytes("slime-replay-camera".getBytes(StandardCharsets.UTF_8));

    private static Phase phase = Phase.IDLE;
    private static volatile double unpacked;
    private static volatile String failed;
    public static File file;
    public static ReplayFile.Meta meta;
    private static ReplayFile.Packets packets;
    private static ReplayConnection conn;
    private static int next;
    /** Records where a new world began (login, configuration, another dimension). */
    private static final List<Integer> worlds = new ArrayList<>();
    private static boolean positioned, fastForward, hudWasHidden;
    private static long joinedAt;
    private static long resumeAt = -1;
    private static boolean resumePlaying;

    /** Playback: the replay time in ms, the speed, playing or paused. */
    public static long time, prevTime;
    public static float speed = 1;
    public static boolean playing;
    /** Dev test: the game keeps ticking while paused (the test is driven by ticks). */
    public static boolean devTicks;

    /** The camera. */
    public static Cam cam = Cam.FOLLOW;
    public static int target = -1;
    private static boolean placeFree;
    public static double fx, fy, fz;
    public static float fyaw, fpitch = 20, froll, orbitYaw, orbitPitch = 18, followDist = 4.5f, topHeight = 22, topYaw;
    public static float flySpeed = 8;
    private static double[] lastCam;
    private static long lastFrame;
    /** Camera path keyframes: {time ms, x, y, z, yaw, pitch, roll}, by time. */
    public static final List<double[]> keys = new ArrayList<>();
    public static boolean linear;
    /** Players hidden in this replay (the player list). */
    public static final Set<UUID> hiddenPlayers = new HashSet<>();

    // ---------------------------------------------------------------- what other code asks

    public static boolean busy() {
        return phase != Phase.IDLE;
    }

    public static boolean active() {
        return phase == Phase.PLAYING && mc.level != null && conn != null;
    }

    /** The replay is shown (also while the world is still loading). */
    public static boolean watching() {
        return (phase == Phase.PLAYING || phase == Phase.JOINING) && conn != null;
    }

    public static long duration() {
        return meta == null ? 0 : Math.max(meta.duration, packets == null ? 0 : packets.duration());
    }

    /** Hidden while watching: your camera, the player you look through, players you hid. */
    public static boolean hidden(Entity e) {
        if (!watching()) return false;
        if (e == mc.player) return true;
        if (cam == Cam.POV && e.getId() == target) return true;
        return e instanceof Player && hiddenPlayers.contains(e.getUUID());
    }

    public static String status() {
        if (failed != null) return failed;
        return switch (phase) {
            case UNPACKING -> "Opening the replay… " + (int) (unpacked * 100) + "%";
            case JOINING -> "Building the world…";
            default -> "";
        };
    }

    /** Ticks are 50 ms / speed while watching – and stand still while paused (the camera still moves). */
    public static float tickMillis(float normal) {
        if (!active()) return normal;
        if (!playing) return devTicks ? normal : 1e9f;
        return 50f / speed;
    }

    // ---------------------------------------------------------------- open / close

    public static void open(File f) {
        if (busy()) return;
        ReplayFile.Header h;
        try {
            h = ReplayFile.header(f);
        } catch (Exception e) {
            McCompat.toast(2, "Replay", "Can't open it: " + e.getMessage());
            return;
        }
        if (h.meta.protocol != 0 && h.meta.protocol != net.minecraft.SharedConstants.getProtocolVersion()) {
            McCompat.toast(2, "Replay", "Recorded on Minecraft " + h.meta.mc + " – open it there");
            return;
        }
        file = f;
        meta = h.meta;
        failed = null;
        unpacked = 0;
        hiddenPlayers.clear();
        cam = Cam.FOLLOW;
        target = -1;
        speed = 1;
        loadKeys();
        // leave the world you're in
        if (mc.level != null) {
            mc.level.disconnect(ClientLevel.DEFAULT_QUIT_MESSAGE);
            mc.disconnect(new ReplayLoadingScreen(), false);
        } else {
            McCompat.setScreen(new ReplayLoadingScreen());
        }
        phase = Phase.UNPACKING;
        Thread t = new Thread(() -> {
            try {
                ReplayFile.Packets p = ReplayFile.unpack(f, new File(ReplayListScreen.dir(), ".cache"), v -> unpacked = v);
                mc.execute(() -> {
                    packets = p;
                    join(0);
                });
            } catch (Exception e) {
                SlimeClient.LOG.warn("Replay: couldn't open {}", f.getName(), e);
                failed = "Couldn't open the replay: " + e.getMessage();
                mc.execute(() -> {
                    phase = Phase.IDLE;
                    McCompat.setScreen(new ReplayListScreen(new TitleScreen()));
                    McCompat.toast(2, "Replay", "Couldn't open it");
                });
            }
        }, "Slime replay open");
        t.setDaemon(true);
        t.start();
    }

    /** Joins the replay "server" and plays it fast up to "at" (ms). */
    private static void join(long at) {
        conn = new ReplayConnection(meta.local);
        GameProfile camera = new GameProfile(CAMERA_UUID, "Camera");
        CommonListenerCookie cookie = new CommonListenerCookie(new LevelLoadTracker(), camera,
                new net.minecraft.client.telemetry.WorldSessionTelemetryManager(net.minecraft.client.telemetry.TelemetryEventSender.DISABLED, false, null, null, null),
                ClientRegistryLayer.createRegistryAccess().compositeAccess(), FeatureFlags.DEFAULT_FLAGS, null, null,
                new ReplayListScreen(new TitleScreen()), new HashMap<>(), null, java.util.Map.of(), ServerLinks.EMPTY, new HashMap<>(), true, net.minecraft.commands.SuggestionBox.EMPTY);
        conn.setupInboundProtocol(ConfigurationProtocols.CLIENTBOUND, new ClientConfigurationPacketListenerImpl(mc, conn, cookie));
        conn.setupOutboundProtocol(ConfigurationProtocols.SERVERBOUND);
        next = 0;
        worlds.clear();
        positioned = false;
        phase = Phase.JOINING;
        joinedAt = System.currentTimeMillis();
        // at least up to the first game packet (the login), so a world exists
        long first = 0;
        try {
            for (int i = 0; i < packets.count; i++) {
                if (packets.read(i).kind() == ReplayFile.GAME) {
                    first = packets.times[i];
                    break;
                }
            }
        } catch (java.io.IOException e) {
            SlimeClient.LOG.warn("Replay: {}", e.toString());
        }
        time = prevTime = Math.max(at, first);
        feed(time, true);
    }

    public static void exit() {
        if (phase == Phase.IDLE) return;
        Phase was = phase;
        phase = Phase.IDLE;
        playing = false;
        saveMeta();
        if (was == Phase.PLAYING) setHud(hudWasHidden);
        ReplayConnection c = conn;
        conn = null;
        if (mc.level != null) mc.disconnect(new ReplayListScreen(new TitleScreen()), false);
        else McCompat.setScreen(new ReplayListScreen(new TitleScreen()));
        if (c != null) c.close();
        if (packets != null) packets.close();
        packets = null;
        meta = null;
        file = null;
    }

    // ---------------------------------------------------------------- every tick

    /** Client tick start: the packets of this tick (50 ms of replay time per tick, faster/slower with the speed). */
    public static void tickStart() {
        if (conn == null) return;
        if (phase == Phase.JOINING) {
            if (mc.level == null) conn.tick(); // configuration: nobody else ticks the connection yet
            feed(time, true); // what had to wait for the game protocol
            // the snapshot of a recording started mid-game comes right after the login: read on until the camera is placed
            if (!positioned && conn.getPacketListener() instanceof ClientPacketListener) {
                long cap = time + 3000;
                while (!positioned && next < packets.count && packets.times[next] <= cap) {
                    int was = next;
                    feed(packets.times[next], true);
                    if (next == was || conn == null) break;
                }
                if (conn == null || packets == null) return;
                if (next > 0) time = prevTime = Math.max(time, packets.times[next - 1]);
            }
            boolean loading = McCompat.screen() instanceof LevelLoadingScreen;
            // the loading screen waits for a real server; the camera placed and its chunk here is enough
            boolean ready = positioned && mc.level != null && mc.player != null
                    && mc.level.getChunkSource().hasChunk(mc.player.getBlockX() >> 4, mc.player.getBlockZ() >> 4);
            if (mc.level != null && mc.player != null && (!loading || ready || System.currentTimeMillis() - joinedAt > 8000)) start();
            return;
        }
        if (phase != Phase.PLAYING || !playing) return;
        prevTime = time;
        time = Math.min(duration(), time + 50);
        feed(time, false);
        if (time >= duration()) playing = false;
    }

    /** Client tick end: keep the screen up (a dimension change shows the loading screen for a moment). */
    public static void tick() {
        if (phase != Phase.PLAYING) return;
        if (mc.level == null || conn == null) {
            exit();
            return;
        }
        if (mc.level.getEntity(target) == null) {
            Entity self = mc.level.getEntity(meta.selfId);
            if (self == null) {
                List<Entity> p = players();
                self = p.isEmpty() ? null : p.get(0);
            }
            if (self != null) {
                target = self.getId();
                if (placeFree) {
                    fx = self.getX();
                    fy = self.getY() + 2;
                    fz = self.getZ();
                    placeFree = false;
                }
            }
        }
        if (mc.player != null) {
            double[] c = lastCam;
            if (c != null) mc.player.setPos(c[0], c[1], c[2]);
        }
        if (McCompat.screen() == null) McCompat.setScreen(new ReplayScreen());
    }

    private static void start() {
        phase = Phase.PLAYING;
        hudWasHidden = mc.gui.hud.isHidden();
        setHud(true);
        if (target < 0 || mc.level.getEntity(target) == null) target = meta.selfId;
        if (mc.level.getEntity(target) == null) {
            List<Entity> p = players();
            target = p.isEmpty() ? -1 : p.get(0).getId();
        }
        Entity t = target >= 0 ? mc.level.getEntity(target) : null;
        if (resumeAt >= 0) {
            // back after a jump into another dimension: same camera, same play / pause
            playing = resumePlaying;
            resumeAt = -1;
        } else {
            Vec3 at = t != null ? t.position() : mc.player.position();
            fx = at.x;
            fy = at.y + 2;
            fz = at.z;
            // the recorded player usually arrives a few packets after the world: tick() picks them up
            placeFree = t == null;
            playing = true;
        }
        McCompat.setScreen(new ReplayScreen());
    }

    /** F1: the HUD hidden while watching. */
    private static void setHud(boolean hidden) {
        if (mc.gui.hud.isHidden() != hidden) mc.gui.hud.toggle();
    }

    // ---------------------------------------------------------------- packets

    private static void feed(long until, boolean fast) {
        if (packets == null || conn == null) return;
        boolean was = fastForward;
        fastForward = fast;
        try {
            while (next < packets.count && packets.times[next] <= until) {
                int i = next++;
                try {
                    if (!apply(i, packets.read(i))) {
                        // still configuring: this packet waits for the game protocol (next tick)
                        next = i;
                        break;
                    }
                } catch (Throwable t) {
                    SlimeClient.LOG.debug("Replay: packet {} skipped: {}", i, t.toString());
                }
                if (conn == null) return;
            }
        } finally {
            fastForward = was;
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    /** False when the packet can't be handled yet (a game packet while still configuring). */
    private static boolean apply(int index, ReplayFile.Record r) {
        PacketListener l = conn.getPacketListener();
        Packet<?> p;
        if (r.kind() == ReplayFile.CONFIG) {
            if (!(l instanceof ClientConfigurationPacketListenerImpl)) return true;
            p = decode(ConfigurationProtocols.CLIENTBOUND, r.data());
        } else {
            if (!(l instanceof ClientPacketListener cl)) return !(l instanceof ClientConfigurationPacketListenerImpl);
            p = decode(gameCodec(cl.registryAccess()), r.data());
        }
        p = filter(index, p);
        if (p == null) return true;
        ((Packet) p).handle(l);
        return true;
    }

    private static RegistryAccess codecFor;
    private static ProtocolInfo<ClientGamePacketListener> game;

    private static ProtocolInfo<ClientGamePacketListener> gameCodec(RegistryAccess access) {
        if (game == null || codecFor != access) {
            game = GameProtocols.CLIENTBOUND_TEMPLATE.bind(RegistryFriendlyByteBuf.decorator(access));
            codecFor = access;
        }
        return game;
    }

    private static Packet<?> decode(ProtocolInfo<?> info, byte[] data) {
        ByteBuf buf = Unpooled.wrappedBuffer(data);
        try {
            return (Packet<?>) info.codec().decode(buf);
        } finally {
            buf.release();
        }
    }

    /** What a replay must not do (open inventories, change your game mode, show death screens, leave …). */
    private static Packet<?> filter(int index, Packet<?> p) {
        // the connection itself
        if (p instanceof ClientboundKeepAlivePacket || p instanceof ClientboundPingPacket || p instanceof ClientboundDisconnectPacket
                || p instanceof ClientboundTransferPacket || p instanceof ClientboundResourcePackPushPacket || p instanceof ClientboundResourcePackPopPacket
                || p instanceof ClientboundCookieRequestPacket || p instanceof ClientboundStoreCookiePacket || p instanceof ClientboundCustomPayloadPacket
                || p instanceof ClientboundCustomReportDetailsPacket || p instanceof ClientboundServerLinksPacket || p instanceof ClientboundShowDialogPacket
                || p instanceof ClientboundClearDialogPacket || p instanceof ClientboundCodeOfConductPacket) return null;
        // things that belong to the player who recorded (in the replay you're the camera)
        if (p instanceof ClientboundContainerClosePacket || p instanceof ClientboundContainerSetContentPacket || p instanceof ClientboundContainerSetDataPacket
                || p instanceof ClientboundContainerSetSlotPacket || p instanceof ClientboundOpenScreenPacket || p instanceof ClientboundMountScreenOpenPacket
                || p instanceof ClientboundOpenBookPacket || p instanceof ClientboundOpenSignEditorPacket || p instanceof ClientboundMerchantOffersPacket
                || p instanceof ClientboundSetHealthPacket || p instanceof ClientboundSetExperiencePacket || p instanceof ClientboundPlayerAbilitiesPacket
                || p instanceof ClientboundSetHeldSlotPacket || p instanceof ClientboundCooldownPacket || p instanceof ClientboundPlayerCombatKillPacket
                || p instanceof ClientboundPlayerCombatEnterPacket || p instanceof ClientboundPlayerCombatEndPacket || p instanceof ClientboundSetCameraPacket
                || p instanceof ClientboundPlayerLookAtPacket || p instanceof ClientboundMoveVehiclePacket || p instanceof ClientboundBlockChangedAckPacket
                || p instanceof ClientboundCommandsPacket || p instanceof ClientboundCommandSuggestionsPacket || p instanceof ClientboundSelectAdvancementsTabPacket
                || p instanceof ClientboundSetCursorItemPacket || p instanceof ClientboundSetPlayerInventoryPacket || p instanceof ClientboundUpdateAdvancementsPacket
                || p instanceof ClientboundAwardStatsPacket || p instanceof ClientboundRecipeBookAddPacket || p instanceof ClientboundRecipeBookRemovePacket
                || p instanceof ClientboundRecipeBookSettingsPacket || p instanceof ClientboundPlaceGhostRecipePacket || p instanceof ClientboundUpdateRecipesPacket
                || p instanceof ClientboundTickingStatePacket || p instanceof ClientboundTickingStepPacket || p instanceof ClientboundPlayerRotationPacket
                || p instanceof ClientboundDeleteChatPacket || p instanceof ClientboundTagQueryPacket || p instanceof ClientboundCustomChatCompletionsPacket
                || p instanceof ClientboundDebugSamplePacket || p instanceof ClientboundGameTestHighlightPosPacket || p instanceof ClientboundTestInstanceBlockStatus
                || p instanceof ClientboundLowDiskSpaceWarningPacket) return null;
        if (p instanceof ClientboundLoginPacket lp) {
            worlds.add(index);
            return new ClientboundLoginPacket(CAMERA_ID, lp.hardcore(), lp.levels(), lp.maxPlayers(), lp.chunkRadius(), lp.simulationDistance(),
                    lp.reducedDebugInfo(), false, lp.doLimitedCrafting(), spectator(lp.commonPlayerSpawnInfo()), false, lp.enforcesSecureChat());
        }
        if (p instanceof ClientboundRespawnPacket rp) {
            if (mc.level == null || rp.commonPlayerSpawnInfo().dimension() != mc.level.dimension()) worlds.add(index);
            return new ClientboundRespawnPacket(spectator(rp.commonPlayerSpawnInfo()), rp.dataToKeep());
        }
        if (p instanceof ClientboundStartConfigurationPacket) {
            worlds.add(index);
            return p;
        }
        if (p instanceof ClientboundGameEventPacket ge) {
            var e = ge.getEvent();
            if (e == ClientboundGameEventPacket.CHANGE_GAME_MODE || e == ClientboundGameEventPacket.WIN_GAME || e == ClientboundGameEventPacket.DEMO_EVENT
                    || e == ClientboundGameEventPacket.IMMEDIATE_RESPAWN || e == ClientboundGameEventPacket.LIMITED_CRAFTING
                    || e == ClientboundGameEventPacket.NO_RESPAWN_BLOCK_AVAILABLE) return null;
            if (fastForward && (e == ClientboundGameEventPacket.PLAY_ARROW_HIT_SOUND || e == ClientboundGameEventPacket.PUFFER_FISH_STING
                    || e == ClientboundGameEventPacket.GUARDIAN_ELDER_EFFECT)) return null;
            return p;
        }
        // the camera takes the first position only (where the recording starts)
        if (p instanceof ClientboundPlayerPositionPacket) {
            if (positioned) return null;
            positioned = true;
            return p;
        }
        // chat: signed chat can't be checked in a replay, it's shown as it looked
        if (p instanceof ClientboundPlayerChatPacket pc) {
            if (fastForward) return null;
            Component content = pc.unsignedContent().orElse(Component.literal(pc.body().content()));
            Component shown;
            try {
                shown = pc.chatType().decorate(content);
            } catch (Throwable t) {
                PlayerInfo i = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(pc.sender());
                shown = Component.literal("<" + (i == null ? "?" : i.getProfile().name()) + "> ").append(content);
            }
            return new ClientboundSystemChatPacket(shown, false);
        }
        if (fastForward && (p instanceof ClientboundSoundPacket || p instanceof ClientboundSoundEntityPacket || p instanceof ClientboundLevelParticlesPacket
                || p instanceof ClientboundLevelEventPacket || p instanceof ClientboundExplodePacket || p instanceof ClientboundStopSoundPacket
                || p instanceof ClientboundSystemChatPacket || p instanceof ClientboundDisguisedChatPacket || p instanceof ClientboundSetTitleTextPacket
                || p instanceof ClientboundSetSubtitleTextPacket || p instanceof ClientboundSetActionBarTextPacket)) return null;
        return p;
    }

    private static CommonPlayerSpawnInfo spectator(CommonPlayerSpawnInfo s) {
        return new CommonPlayerSpawnInfo(s.dimensionType(), s.dimension(), GameType.SPECTATOR, Optional.of(GameType.SPECTATOR), s.isFlat(),
                Optional.empty(), 0, s.seaLevel());
    }

    // ---------------------------------------------------------------- jumping around

    public static void seek(long ms) {
        if (!active() || packets == null) return;
        long to = Math.max(0, Math.min(duration(), ms));
        if (to >= time) {
            feed(to, true);
        } else {
            int target = packets.indexAt(to + 1); // first record after "to"
            int worldNow = lastWorldBefore(next), worldThen = lastWorldBefore(target);
            if (worldNow != worldThen || worldThen < 0) {
                restart(to);
                return;
            }
            clearWorld();
            next = worldThen + 1;
            feed(to, true);
        }
        time = prevTime = to;
        settle();
    }

    private static int lastWorldBefore(int index) {
        int w = -1;
        for (int i : worlds) if (i < index) w = i;
        return w;
    }

    /** Another world (dimension) back then: open the replay again, right at that time. */
    private static void restart(long to) {
        ReplayConnection c = conn;
        resumePlaying = playing;
        resumeAt = to;
        playing = false;
        phase = Phase.JOINING;
        setHud(hudWasHidden);
        mc.disconnect(new ReplayLoadingScreen(), true);
        if (c != null) c.close();
        join(to);
    }

    /** Everything goes: entities and chunks (they come back from the packets). */
    private static void clearWorld() {
        ClientLevel lv = mc.level;
        if (lv == null) return;
        List<Integer> ids = new ArrayList<>();
        for (Entity e : lv.entitiesForRendering()) if (e != mc.player) ids.add(e.getId());
        for (int id : ids) lv.removeEntity(id, Entity.RemovalReason.DISCARDED);
        ClientPacketListener cl = mc.getConnection();
        if (cl != null && mc.player != null) {
            ChunkPos c = mc.player.chunkPosition();
            int r = 40;
            for (int x = c.x() - r; x <= c.x() + r; x++)
                for (int z = c.z() - r; z <= c.z() + r; z++)
                    if (lv.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false) != null) cl.handleForgetLevelChunk(new ClientboundForgetLevelChunkPacket(new ChunkPos(x, z)));
        }
        mc.particleEngine.clearParticles();
        mc.getSoundManager().stop();
    }

    /** After a jump: entities straight where they belong (no gliding from where they were). */
    private static void settle() {
        if (mc.level == null) return;
        for (Entity e : mc.level.entitiesForRendering()) {
            var h = e.getInterpolation();
            if (h == null || !h.hasActiveInterpolation()) continue;
            var t = h.target();
            h.cancel();
            e.snapTo(t.position(), t.yRot(), t.xRot());
            e.setOldPosAndRot();
        }
    }

    // ---------------------------------------------------------------- players

    /** The players in the replay right now (not the camera). */
    public static List<Entity> players() {
        List<Entity> out = new ArrayList<>();
        if (mc.level == null) return out;
        for (var p : mc.level.players()) if (p != mc.player) out.add(p);
        out.sort(Comparator.comparing(e -> e.getName().getString().toLowerCase()));
        return out;
    }

    public static String targetName() {
        Entity e = mc.level == null || target < 0 ? null : mc.level.getEntity(target);
        return e == null ? "–" : e.getName().getString();
    }

    public static void nextTarget() {
        List<Entity> p = players();
        if (p.isEmpty()) return;
        int i = 0;
        for (; i < p.size(); i++) if (p.get(i).getId() == target) break;
        target = p.get((i + 1) % p.size()).getId();
    }

    public static void spectate(Entity e) {
        target = e.getId();
        if (cam == Cam.FREE || cam == Cam.PATH) cam = Cam.FOLLOW;
    }

    // ---------------------------------------------------------------- the camera

    public static void setCam(Cam c) {
        if (lastCam != null && (c == Cam.FREE || c == Cam.PATH)) {
            fx = lastCam[0];
            fy = lastCam[1];
            fz = lastCam[2];
            fyaw = (float) lastCam[3];
            fpitch = (float) lastCam[4];
        }
        cam = c;
    }

    /** Where the camera is this frame: {x, y, z, yaw, pitch, roll}. */
    public static double[] camera(float partial) {
        double t = playing ? prevTime + (time - prevTime) * partial : time;
        flyFrame();
        Entity e = target >= 0 && mc.level != null ? mc.level.getEntity(target) : null;
        double[] out = switch (cam) {
            case FOLLOW, POV, TOP -> {
                if (e == null) yield free();
                Vec3 pos = e.getPosition(partial);
                double x = pos.x, y = pos.y, z = pos.z;
                double eye = e.getEyeHeight();
                float head = e.getViewYRot(partial), look = e.getViewXRot(partial);
                if (cam == Cam.POV) yield new double[]{x, y + eye, z, head, look, 0};
                if (cam == Cam.TOP) yield new double[]{x, y + topHeight, z, topYaw, 89.9, 0};
                float yaw = head + orbitYaw, pitch = orbitPitch;
                double ry = Math.toRadians(yaw), rp = Math.toRadians(pitch);
                double dx = -Math.sin(ry) * Math.cos(rp), dy = -Math.sin(rp), dz = Math.cos(ry) * Math.cos(rp);
                // not into walls or trees: stop in front of the first block behind the player
                double dist = followDist;
                if (mc.level != null && mc.player != null) {
                    Vec3 from = new Vec3(x, y + eye, z), to = from.add(-dx * dist, -dy * dist, -dz * dist);
                    var hit = mc.level.clip(new net.minecraft.world.level.ClipContext(from, to, net.minecraft.world.level.ClipContext.Block.VISUAL,
                            net.minecraft.world.level.ClipContext.Fluid.NONE, mc.player));
                    if (hit.getType() != net.minecraft.world.phys.HitResult.Type.MISS) dist = Math.max(0.3, hit.getLocation().distanceTo(from) - 0.25);
                }
                yield new double[]{x - dx * dist, y + eye - dy * dist, z - dz * dist, yaw, pitch, 0};
            }
            case PATH -> keys.size() >= 2 ? path(t) : free();
            default -> free();
        };
        lastCam = out;
        return out;
    }

    private static double[] free() {
        return new double[]{fx, fy, fz, fyaw, fpitch, froll};
    }

    public static boolean flying() {
        return cam == Cam.FREE || cam == Cam.PATH && keys.size() < 2;
    }

    /** WASD / Space / Shift fly the free camera (Ctrl faster), Q / E tilt it. */
    private static void flyFrame() {
        long now = System.nanoTime();
        float dt = lastFrame == 0 ? 0 : Math.min(0.1f, (now - lastFrame) / 1e9f);
        lastFrame = now;
        if (!flying() || !(McCompat.screen() instanceof ReplayScreen rs) || rs.typing()) return;
        if (down(InputConstants.KEY_Q)) froll -= 40 * dt;
        if (down(InputConstants.KEY_E)) froll += 40 * dt;
        double f = (down(InputConstants.KEY_W) ? 1 : 0) - (down(InputConstants.KEY_S) ? 1 : 0);
        double s = (down(InputConstants.KEY_D) ? 1 : 0) - (down(InputConstants.KEY_A) ? 1 : 0);
        double u = (down(InputConstants.KEY_SPACE) ? 1 : 0) - (down(InputConstants.KEY_LSHIFT) ? 1 : 0);
        if (f == 0 && s == 0 && u == 0) return;
        float v = flySpeed * dt * (down(InputConstants.KEY_LCONTROL) ? 3 : 1);
        double ry = Math.toRadians(fyaw), rp = Math.toRadians(fpitch);
        double ffx = -Math.sin(ry) * Math.cos(rp), ffy = -Math.sin(rp), ffz = Math.cos(ry) * Math.cos(rp);
        double sx = -Math.cos(ry), sz = -Math.sin(ry);
        double len = Math.sqrt(f * f + s * s + u * u);
        fx += (ffx * f + sx * s) / len * v;
        fy += (ffy * f + u) / len * v;
        fz += (ffz * f + sz * s) / len * v;
    }

    private static boolean down(int key) {
        return InputConstants.isKeyDown(key);
    }

    /** Dragging with the mouse: turns the free camera, circles the followed player, turns the top-down view. */
    public static void look(double dx, double dy) {
        switch (cam) {
            case FOLLOW -> {
                orbitYaw += (float) dx * 0.3f;
                orbitPitch = net.slimeclient.util.MathCompat.clamp(orbitPitch + (float) dy * 0.3f, -80, 85);
            }
            case TOP -> topYaw += (float) dx * 0.3f;
            case POV -> {}
            default -> {
                fyaw += (float) dx * 0.25f;
                fpitch = net.slimeclient.util.MathCompat.clamp(fpitch + (float) dy * 0.25f, -90, 90);
            }
        }
    }

    public static void scroll(double v) {
        switch (cam) {
            case FOLLOW -> followDist = net.slimeclient.util.MathCompat.clamp(followDist - (float) v * 0.5f, 1.5f, 16);
            case TOP -> topHeight = net.slimeclient.util.MathCompat.clamp(topHeight - (float) v * 2, 6, 80);
            default -> flySpeed = net.slimeclient.util.MathCompat.clamp(flySpeed + (float) v, 1, 40);
        }
    }

    // ---------------------------------------------------------------- the camera path

    /** A keyframe where the camera is now (the free camera follows the path once there are two). */
    public static void addKey() {
        if (lastCam == null) return;
        long t = time;
        keys.removeIf(k -> Math.abs(k[0] - t) < 25);
        keys.add(new double[]{t, lastCam[0], lastCam[1], lastCam[2], lastCam[3], lastCam[4], lastCam.length > 5 ? lastCam[5] : 0});
        keys.sort(Comparator.comparingDouble(k -> k[0]));
        saveKeys();
    }

    public static void removeKey(int i) {
        if (i >= 0 && i < keys.size()) keys.remove(i);
        saveKeys();
    }

    public static void clearKeys() {
        keys.clear();
        saveKeys();
    }

    private static double[] path(double t) {
        int n = keys.size();
        if (t <= keys.get(0)[0]) return pose(keys.get(0));
        if (t >= keys.get(n - 1)[0]) return pose(keys.get(n - 1));
        int i = 0;
        while (i < n - 2 && t >= keys.get(i + 1)[0]) i++;
        double[] p0 = keys.get(Math.max(0, i - 1)), p1 = keys.get(i), p2 = keys.get(i + 1), p3 = keys.get(Math.min(n - 1, i + 2));
        double u = (t - p1[0]) / Math.max(1e-6, p2[0] - p1[0]);
        double[] out = new double[6];
        for (int c = 1; c <= 3; c++) out[c - 1] = linear ? Mth.lerp(u, p1[c], p2[c]) : catmull(p0[c], p1[c], p2[c], p3[c], u);
        double su = linear ? u : u * u * (3 - 2 * u);
        out[3] = p1[4] + Mth.wrapDegrees(p2[4] - p1[4]) * su;
        out[4] = Mth.lerp(su, p1[5], p2[5]);
        out[5] = Mth.lerp(su, p1[6], p2[6]);
        return out;
    }

    private static double[] pose(double[] k) {
        return new double[]{k[1], k[2], k[3], k[4], k[5], k[6]};
    }

    private static double catmull(double a, double b, double c, double d, double u) {
        return 0.5 * (2 * b + (-a + c) * u + (2 * a - 5 * b + 4 * c - d) * u * u + (-a + 3 * b - 3 * c + d) * u * u * u);
    }

    /** The camera path as points (for drawing it in the world). */
    public static List<double[]> pathPoints() {
        List<double[]> out = new ArrayList<>();
        if (keys.size() < 2) return out;
        double a = keys.get(0)[0], b = keys.get(keys.size() - 1)[0];
        int n = (int) Math.min(400, Math.max(20, (b - a) / 100));
        for (int i = 0; i <= n; i++) out.add(path(a + (b - a) * i / n));
        return out;
    }

    // ---------------------------------------------------------------- markers

    public static void addMarker() {
        if (meta == null) return;
        meta.markers.add(new ReplayFile.Marker(time, "Marker " + (meta.markers.size() + 1)));
        meta.markers.sort(Comparator.comparingLong(ReplayFile.Marker::time));
        metaDirty = true;
    }

    public static void removeMarker(int i) {
        if (meta == null || i < 0 || i >= meta.markers.size()) return;
        meta.markers.remove(i);
        metaDirty = true;
    }

    private static boolean metaDirty;

    private static void saveMeta() {
        if (!metaDirty || file == null || meta == null) return;
        metaDirty = false;
        File f = file;
        ReplayFile.Meta m = meta;
        Thread t = new Thread(() -> {
            try {
                ReplayFile.rewriteMeta(f, m);
            } catch (Exception e) {
                SlimeClient.LOG.warn("Replay: couldn't save the markers: {}", e.toString());
            }
        }, "Slime replay meta");
        t.start();
    }

    // ---------------------------------------------------------------- saved camera path

    private static File keyFile() {
        return file == null ? null : new File(file.getParentFile(), file.getName().replace(ReplayFile.EXT, "") + ".cam.json");
    }

    private static void saveKeys() {
        File f = keyFile();
        if (f == null) return;
        try {
            JsonArray a = new JsonArray();
            for (double[] k : keys) {
                JsonArray r = new JsonArray();
                for (double v : k) r.add(v);
                a.add(r);
            }
            Files.writeString(f.toPath(), new Gson().toJson(a), StandardCharsets.UTF_8);
        } catch (Exception e) {
            SlimeClient.LOG.warn("Replay: couldn't save the camera path: {}", e.toString());
        }
    }

    private static void loadKeys() {
        keys.clear();
        File f = keyFile();
        if (f == null || !f.exists()) return;
        try {
            JsonArray a = new Gson().fromJson(Files.readString(f.toPath(), StandardCharsets.UTF_8), JsonArray.class);
            for (JsonElement el : a) {
                JsonArray r = el.getAsJsonArray();
                if (r.size() < 7) continue;
                double[] k = new double[7];
                for (int i = 0; i < 7; i++) k[i] = r.get(i).getAsDouble();
                keys.add(k);
            }
        } catch (Exception e) {
            SlimeClient.LOG.warn("Replay: couldn't read the camera path: {}", e.toString());
        }
    }
}
