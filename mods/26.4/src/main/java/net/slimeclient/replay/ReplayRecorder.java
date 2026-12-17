package net.slimeclient.replay;

import com.mojang.datafixers.util.Pair;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.PacketListener;
import net.minecraft.network.ProtocolInfo;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ClientboundKeepAlivePacket;
import net.minecraft.network.protocol.common.ClientboundPingPacket;
import net.minecraft.network.protocol.configuration.ClientConfigurationPacketListener;
import net.minecraft.network.protocol.configuration.ConfigurationProtocols;
import net.minecraft.network.protocol.game.*;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.decoration.BlockAttachedEntity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.decoration.painting.Painting;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.slimeclient.SlimeClient;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.util.McCompat;

import java.io.BufferedOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.zip.GZIPOutputStream;

/**
 * Recording a replay (2.32), the way the Replay Mod does it: every packet the server sends is saved as it arrives, so
 * the replay rebuilds the world exactly – skins, armour (trims, dyes), elytras, items in hand, particles, sounds, chat.
 * The server never sends you yourself, so your own player is added: where you are, how you look, what you hold, your
 * swings, each tick.
 *
 * <p>A recording can start any time (F7, or by itself when you join): the server's setup from the join is always kept
 * in memory, and the world as it is right then (chunks, players, mobs, items) is written first.
 */
public final class ReplayRecorder {
    private ReplayRecorder() {}

    private static final Minecraft mc = Minecraft.getInstance();
    private static final Object LOCK = new Object();

    // ---------------------------------------------------------------- the session (always kept, it's small)
    private static Connection session;
    private static boolean sessionLocal;
    private static final List<byte[]> config = new ArrayList<>();
    private static byte[] login, respawn;
    /** The latest of each: time, border, spawn, difficulty, view distance, tab list header. */
    private static final Map<Class<?>, byte[]> state = new LinkedHashMap<>();
    private static ConnectionProtocol lastPhase;
    private static RegistryAccess codecFor;
    private static ProtocolInfo<ClientGamePacketListener> game;

    // ---------------------------------------------------------------- the recording
    private static Writer writer;
    private static ReplayFile.Meta meta;
    private static long maxMs;
    private static boolean needSelf, paused;
    private static int selfId = Integer.MIN_VALUE;
    private static ClientLevel selfLevel;
    private static final Map<Integer, Object> lastData = new HashMap<>();
    private static final Map<EquipmentSlot, ItemStack> lastGear = new HashMap<>();
    private static double lx, ly, lz;
    private static float lyaw, lpitch, lhead;
    private static int quiet;
    private static boolean autoDone;
    private static final Set<String> players = new LinkedHashSet<>();

    public static boolean recording() {
        return writer != null;
    }

    public static boolean paused() {
        return paused;
    }

    /** Seconds recorded so far. */
    public static int seconds() {
        return writer == null ? 0 : (int) (writer.now() / 1000);
    }

    public static int maxSeconds() {
        return (int) (maxMs / 1000);
    }

    // ---------------------------------------------------------------- packets as they arrive (the network thread)

    /** Every packet the client gets (Connection.channelRead0). */
    public static void onReceive(Connection c, Packet<?> p) {
        if (c instanceof ReplayConnection) return;
        PacketListener l = c.getPacketListener();
        if (l == null) return;
        ConnectionProtocol phase = l.protocol();
        if (phase != ConnectionProtocol.CONFIGURATION && phase != ConnectionProtocol.PLAY) return;
        try {
            synchronized (LOCK) {
                if (c != session) {
                    // a new server (or singleplayer world): forget the old one
                    session = c;
                    sessionLocal = c.isMemoryConnection();
                    config.clear();
                    login = respawn = null;
                    state.clear();
                    lastPhase = null;
                    autoDone = false;
                }
                if (p instanceof ClientboundBundlePacket b) {
                    for (Packet<? super ClientGamePacketListener> s : b.subPackets()) take(l, phase, s);
                } else take(l, phase, p);
            }
        } catch (Throwable t) {
            SlimeClient.LOG.debug("Replay: couldn't keep {}: {}", p.getClass().getSimpleName(), t.toString());
        }
    }

    private static void take(PacketListener l, ConnectionProtocol phase, Packet<?> p) {
        if (p instanceof ClientboundBundleDelimiterPacket || p instanceof ClientboundKeepAlivePacket || p instanceof ClientboundPingPacket
                || p instanceof ClientboundCustomPayloadPacket || p instanceof ClientboundDebugSamplePacket) return;
        if (phase == ConnectionProtocol.CONFIGURATION) {
            // back in configuration (a proxy moving you to another server): the old setup is gone
            if (lastPhase == ConnectionProtocol.PLAY) {
                config.clear();
                login = respawn = null;
                state.clear();
            }
            lastPhase = phase;
            byte[] b = encodeConfig(p);
            config.add(b);
            if (writer != null) writer.write(ReplayFile.CONFIG, b);
            return;
        }
        lastPhase = phase;
        if (!(l instanceof ClientPacketListener cl)) return;
        ProtocolInfo<ClientGamePacketListener> info = gameCodec(cl.registryAccess());
        byte[] b = encode(info, p);
        if (p instanceof ClientboundLoginPacket) {
            login = b;
            respawn = null;
            state.clear();
            needSelf = true;
        } else if (p instanceof ClientboundRespawnPacket) {
            respawn = b;
            needSelf = true;
        } else if (p instanceof ClientboundSetTimePacket || p instanceof ClientboundInitializeBorderPacket || p instanceof ClientboundSetDefaultSpawnPositionPacket
                || p instanceof ClientboundChangeDifficultyPacket || p instanceof ClientboundSetChunkCacheRadiusPacket
                || p instanceof ClientboundSetSimulationDistancePacket || p instanceof ClientboundTabListPacket) {
            state.put(p.getClass(), b);
        }
        if (writer != null) writer.write(ReplayFile.GAME, b);
    }

    private static ProtocolInfo<ClientGamePacketListener> gameCodec(RegistryAccess access) {
        if (game == null || codecFor != access) {
            game = GameProtocols.CLIENTBOUND_TEMPLATE.bind(RegistryFriendlyByteBuf.decorator(access));
            codecFor = access;
        }
        return game;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static byte[] encode(ProtocolInfo<?> info, Packet<?> p) {
        ByteBuf buf = Unpooled.buffer(256);
        try {
            ((ProtocolInfo) info).codec().encode(buf, p);
            byte[] out = new byte[buf.readableBytes()];
            buf.readBytes(out);
            return out;
        } finally {
            buf.release();
        }
    }

    private static byte[] encodeConfig(Packet<?> p) {
        return encode(ConfigurationProtocols.CLIENTBOUND, p);
    }

    /** A packet made here (your own player, the world when recording starts). */
    private static void put(Packet<? super ClientGamePacketListener> p) {
        if (writer == null || mc.getConnection() == null) return;
        try {
            writer.write(ReplayFile.GAME, encode(gameCodec(mc.getConnection().registryAccess()), p));
        } catch (Throwable t) {
            SlimeClient.LOG.debug("Replay: couldn't write {}: {}", p.getClass().getSimpleName(), t.toString());
        }
    }

    // ---------------------------------------------------------------- start / stop

    public static void toggle(Minecraft mc) {
        if (recording()) stop(mc);
        else start(mc);
    }

    public static void start(Minecraft mc) {
        if (recording() || mc.player == null || mc.level == null || mc.getConnection() == null || ReplayPlayer.busy()) return;
        var mod = ModuleManager.REPLAY;
        if (mod == null || !mod.isEnabled()) {
            McCompat.toast(2, "Replay", "Turn on the Replay module (Right Shift) to record");
            return;
        }
        synchronized (LOCK) {
            if (session != mc.getConnection().getConnection() || login == null) {
                McCompat.toast(2, "Replay", "Rejoin the world once – then F7 records");
                return;
            }
            // whatever already came in is applied first, so the world written below is complete
            mc.packetProcessor().processQueuedPackets();
            File dir = ReplayListScreen.dir();
            File rec = new File(dir, ".recording");
            rec.mkdirs();
            meta = new ReplayFile.Meta();
            meta.date = System.currentTimeMillis();
            meta.name = new SimpleDateFormat("yyyy-MM-dd_HH.mm.ss").format(new Date(meta.date));
            meta.server = mc.hasSingleplayerServer() ? "Singleplayer" : mc.getCurrentServer() != null ? mc.getCurrentServer().ip : "";
            meta.mc = SharedConstants.getCurrentVersion().name();
            meta.protocol = SharedConstants.getProtocolVersion();
            meta.local = sessionLocal;
            meta.selfId = mc.player.getId();
            meta.selfUuid = mc.player.getUUID().toString();
            meta.selfName = mc.player.getGameProfile().name();
            maxMs = mod.maxMinutes() <= 0 ? Long.MAX_VALUE : mod.maxMinutes() * 60_000L;
            players.clear();
            try {
                writer = new Writer(new File(rec, meta.name + ".rec"), new File(rec, meta.name + ".json"));
            } catch (IOException e) {
                SlimeClient.LOG.warn("Replay: couldn't start", e);
                McCompat.toast(2, "Replay", "Couldn't start recording");
                return;
            }
            ReplayFile.writeMeta(writer.json, meta);
            long t0 = System.nanoTime();
            for (byte[] b : config) writer.write(ReplayFile.CONFIG, b);
            writer.write(ReplayFile.GAME, login);
            if (respawn != null) writer.write(ReplayFile.GAME, respawn);
            for (byte[] b : state.values()) writer.write(ReplayFile.GAME, b);
            int chunks = snapshot();
            paused = false;
            SlimeClient.LOG.info("Replay: recording, {} chunks written in {} ms", chunks, (System.nanoTime() - t0) / 1_000_000);
        }
        net.slimeclient.util.UiSound.play(net.slimeclient.util.UiSound.Kind.ON);
        McCompat.toast(2, "● Recording replay", "F7 stops it" + (maxMs == Long.MAX_VALUE ? "" : " – up to " + mod.maxMinutes() + " min"));
    }

    /** The world right now: weather, players in the tab list, every loaded chunk, every entity, you. Returns chunks. */
    private static int snapshot() {
        ClientLevel lv = mc.level;
        ClientPacketListener cl = mc.getConnection();
        LocalPlayer self = mc.player;
        put(new ClientboundGameEventPacket(ClientboundGameEventPacket.LEVEL_CHUNKS_LOAD_START, 0));
        if (lv.isRaining()) {
            put(new ClientboundGameEventPacket(ClientboundGameEventPacket.START_RAINING, 0));
            put(new ClientboundGameEventPacket(ClientboundGameEventPacket.RAIN_LEVEL_CHANGE, lv.getRainLevel(1)));
            put(new ClientboundGameEventPacket(ClientboundGameEventPacket.THUNDER_LEVEL_CHANGE, lv.getThunderLevel(1)));
        }
        put(playerInfo(cl, cl.getOnlinePlayers()));
        var center = self.chunkPosition();
        put(new ClientboundSetChunkCacheCenterPacket(center.x(), center.z()));
        int r = Math.min(64, mc.options.getEffectiveRenderDistance() + 2), n = 0;
        for (int x = center.x() - r; x <= center.x() + r; x++) {
            for (int z = center.z() - r; z <= center.z() + r; z++) {
                LevelChunk c = lv.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false);
                if (c == null || c.isEmpty()) continue;
                try {
                    put(new ClientboundLevelChunkWithLightPacket(c, lv.getLightEngine(), null, null));
                    n++;
                } catch (Throwable t) {
                    SlimeClient.LOG.debug("Replay: chunk {},{} skipped: {}", x, z, t.toString());
                }
            }
        }
        List<Entity> riding = new ArrayList<>();
        for (Entity e : lv.entitiesForRendering()) {
            if (e == self || e.isRemoved()) continue;
            try {
                spawn(e);
                if (!e.getPassengers().isEmpty()) riding.add(e);
            } catch (Throwable t) {
                SlimeClient.LOG.debug("Replay: entity {} skipped: {}", e.getType(), t.toString());
            }
        }
        spawnSelf();
        if (self.getVehicle() != null && !riding.contains(self.getVehicle())) riding.add(self.getVehicle());
        for (Entity v : riding) put(new ClientboundSetPassengersPacket(v));
        // where the camera starts
        put(ClientboundPlayerPositionPacket.of(self.getId(), PositionMoveRotation.of(self), Set.of()));
        return n;
    }

    private static ClientboundPlayerInfoUpdatePacket playerInfo(ClientPacketListener cl, java.util.Collection<PlayerInfo> infos) {
        var listed = cl.getListedOnlinePlayers();
        List<ClientboundPlayerInfoUpdatePacket.Entry> entries = new ArrayList<>();
        for (PlayerInfo i : infos) {
            entries.add(new ClientboundPlayerInfoUpdatePacket.Entry(i.getProfile().id(), i.getProfile(), listed.contains(i), i.getLatency(),
                    i.getGameMode(), i.getTabListDisplayName(), i.showHat(), i.getTabListOrder(), null));
            players.add(i.getProfile().name());
        }
        ClientboundPlayerInfoUpdatePacket p = new ClientboundPlayerInfoUpdatePacket(EnumSet.noneOf(ClientboundPlayerInfoUpdatePacket.Action.class), List.of());
        var acc = (net.slimeclient.mixin.ReplayInfoAccess) p;
        acc.slime$setActions(EnumSet.of(ClientboundPlayerInfoUpdatePacket.Action.ADD_PLAYER, ClientboundPlayerInfoUpdatePacket.Action.UPDATE_GAME_MODE,
                ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LISTED, ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LATENCY,
                ClientboundPlayerInfoUpdatePacket.Action.UPDATE_DISPLAY_NAME, ClientboundPlayerInfoUpdatePacket.Action.UPDATE_HAT,
                ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LIST_ORDER));
        acc.slime$setEntries(entries);
        return p;
    }

    /** An entity as the server would send it: spawn, data, gear, effects. */
    private static void spawn(Entity e) {
        int data = 0;
        if (e instanceof ItemFrame || e instanceof Painting) data = e.getDirection().get3DDataValue();
        else if (e instanceof FallingBlockEntity f) data = Block.getId(f.getBlockState());
        else if (e instanceof FishingHook h) data = h.getOwner() == null ? h.getId() : h.getOwner().getId();
        else if (e instanceof Projectile pr) data = pr.getOwner() == null ? 0 : pr.getOwner().getId();
        else if (e instanceof Warden w) data = w.hasPose(Pose.EMERGING) ? 1 : 0;
        if (e instanceof BlockAttachedEntity b) put(new ClientboundAddEntityPacket(e, data, b.getPos()));
        else put(new ClientboundAddEntityPacket(e.getId(), e.getUUID(), e.getX(), e.getY(), e.getZ(), e.getXRot(), e.getYRot(), e.getType(), data,
                e.getDeltaMovement(), e.getYHeadRot()));
        var values = e.getEntityData().getNonDefaultValues();
        if (values != null && !values.isEmpty()) put(new ClientboundSetEntityDataPacket(e.getId(), values));
        if (e instanceof LivingEntity l) {
            List<Pair<EquipmentSlot, ItemStack>> gear = new ArrayList<>();
            for (EquipmentSlot s : EquipmentSlot.values()) {
                ItemStack st = l.getItemBySlot(s);
                if (!st.isEmpty()) gear.add(Pair.of(s, st.copy()));
            }
            if (!gear.isEmpty()) put(new ClientboundSetEquipmentPacket(e.getId(), gear));
            try {
                var attrs = l.getAttributes().getSyncableAttributes();
                if (!attrs.isEmpty()) put(new ClientboundUpdateAttributesPacket(e.getId(), attrs));
            } catch (Throwable ignored) {
            }
            for (var fx : l.getActiveEffects()) put(new ClientboundUpdateMobEffectPacket(e.getId(), fx, false));
        }
    }

    /** You, as everyone else saw you (the server never sends you yourself). */
    private static void spawnSelf() {
        LocalPlayer self = mc.player;
        ClientPacketListener cl = mc.getConnection();
        PlayerInfo info = cl.getPlayerInfo(self.getUUID());
        if (info != null) put(playerInfo(cl, List.of(info)));
        put(new ClientboundAddEntityPacket(self.getId(), self.getUUID(), self.getX(), self.getY(), self.getZ(), self.getXRot(), self.getYRot(),
                net.minecraft.world.entity.EntityTypes.PLAYER, 0, self.getDeltaMovement(), self.getYHeadRot()));
        lastData.clear();
        List<SynchedEntityData.DataValue<?>> all = new ArrayList<>();
        for (SynchedEntityData.DataItem<?> item : ((net.slimeclient.mixin.ReplayDataAccess) self.getEntityData()).slime$items()) {
            if (item == null) continue;
            SynchedEntityData.DataValue<?> v = item.value();
            all.add(v);
            lastData.put(v.id(), v.value());
        }
        put(new ClientboundSetEntityDataPacket(self.getId(), all));
        lastGear.clear();
        List<Pair<EquipmentSlot, ItemStack>> gear = new ArrayList<>();
        for (EquipmentSlot s : EquipmentSlot.values()) {
            ItemStack st = self.getItemBySlot(s);
            lastGear.put(s, st.copy());
            if (!st.isEmpty()) gear.add(Pair.of(s, st.copy()));
        }
        if (!gear.isEmpty()) put(new ClientboundSetEquipmentPacket(self.getId(), gear));
        try {
            var attrs = self.getAttributes().getSyncableAttributes();
            if (!attrs.isEmpty()) put(new ClientboundUpdateAttributesPacket(self.getId(), attrs));
        } catch (Throwable ignored) {
        }
        selfId = self.getId();
        selfLevel = mc.level;
        lx = self.getX();
        ly = self.getY();
        lz = self.getZ();
        lyaw = self.getYRot();
        lpitch = self.getXRot();
        lhead = self.getYHeadRot();
        quiet = 0;
        needSelf = false;
        players.add(self.getGameProfile().name());
    }

    /** Every tick while recording: you (moves, looks, poses, gear), the length limit, auto recording. */
    public static void tick(Minecraft mc) {
        var mod = ModuleManager.REPLAY;
        if (writer == null) {
            // auto recording: as soon as you're in a world
            if (mod != null && mod.isEnabled() && mc.player != null && mc.getConnection() != null && !autoDone && !ReplayPlayer.busy()
                    && session == mc.getConnection().getConnection() && login != null) {
                autoDone = true;
                if (mod.autoRecord(mc.hasSingleplayerServer())) start(mc);
            }
            return;
        }
        if (mc.player == null || mc.level == null || mc.getConnection() == null || session != mc.getConnection().getConnection()) {
            stop(mc);
            return;
        }
        synchronized (LOCK) {
            try {
                tickSelf();
            } catch (Throwable t) {
                SlimeClient.LOG.debug("Replay: own player: {}", t.toString());
            }
        }
        if (writer != null && writer.now() >= maxMs) stop(mc);
    }

    private static void tickSelf() {
        LocalPlayer self = mc.player;
        if (needSelf || self.getId() != selfId || mc.level != selfLevel) {
            spawnSelf();
            return;
        }
        boolean moved = Math.abs(self.getX() - lx) > 1e-4 || Math.abs(self.getY() - ly) > 1e-4 || Math.abs(self.getZ() - lz) > 1e-4
                || self.getYRot() != lyaw || self.getXRot() != lpitch;
        if (moved || ++quiet >= 20) {
            put(ClientboundEntityPositionSyncPacket.of(self));
            lx = self.getX();
            ly = self.getY();
            lz = self.getZ();
            lyaw = self.getYRot();
            lpitch = self.getXRot();
            quiet = 0;
        }
        if (self.getYHeadRot() != lhead) {
            put(new ClientboundRotateHeadPacket(self, (byte) net.minecraft.util.Mth.packDegrees(self.getYHeadRot())));
            lhead = self.getYHeadRot();
        }
        List<SynchedEntityData.DataValue<?>> changed = new ArrayList<>();
        for (SynchedEntityData.DataItem<?> item : ((net.slimeclient.mixin.ReplayDataAccess) self.getEntityData()).slime$items()) {
            if (item == null) continue;
            Object now = item.getValue();
            int id = item.getAccessor().id();
            if (!lastData.containsKey(id) || !Objects.equals(lastData.get(id), now)) {
                SynchedEntityData.DataValue<?> v = item.value();
                changed.add(v);
                lastData.put(id, v.value());
            }
        }
        if (!changed.isEmpty()) put(new ClientboundSetEntityDataPacket(self.getId(), changed));
        List<Pair<EquipmentSlot, ItemStack>> gear = new ArrayList<>();
        for (EquipmentSlot s : EquipmentSlot.values()) {
            ItemStack st = self.getItemBySlot(s), was = lastGear.get(s);
            if (was == null || !ItemStack.matches(was, st)) {
                gear.add(Pair.of(s, st.copy()));
                lastGear.put(s, st.copy());
            }
        }
        if (!gear.isEmpty()) put(new ClientboundSetEquipmentPacket(self.getId(), gear));
        // a boat / horse you steer moves on your side: the server doesn't tell you where it is
        Entity v = self.getVehicle();
        if (v != null && v.isLocalInstanceAuthoritative()) put(ClientboundEntityPositionSyncPacket.of(v));
    }

    /** Your own swings (LivingEntity.swing on your player). */
    public static void onSwing(LivingEntity e, InteractionHand hand, SwingAnimation animation) {
        if (writer == null || e != mc.player) return;
        synchronized (LOCK) {
            put(new ClientboundSwingAnimationPacket(e, hand, animation));
        }
    }

    /** A marker on the timeline (key K while recording). */
    public static void marker() {
        if (writer == null || meta == null) return;
        long t = writer.now();
        meta.markers.add(new ReplayFile.Marker(t, "Marker " + (meta.markers.size() + 1)));
        ReplayFile.writeMeta(writer.json, meta);
        net.slimeclient.util.UiSound.play(net.slimeclient.util.UiSound.Kind.CLICK);
        McCompat.toast(2, "Replay", "◆ Marker at " + ReplayFile.time(t));
    }

    /** Pausing: packets still go in (the world stays right), but the time stands still. */
    public static void togglePause() {
        if (writer == null) return;
        paused = !paused;
        writer.pause(paused);
        McCompat.toast(2, "Replay", paused ? "Recording paused" : "Recording again");
    }

    public static void stop(Minecraft mc) {
        Writer w;
        ReplayFile.Meta m;
        synchronized (LOCK) {
            if (writer == null) return;
            w = writer;
            m = meta;
            writer = null;
            meta = null;
            paused = false;
        }
        m.duration = w.now();
        m.players.addAll(players);
        net.slimeclient.util.UiSound.play(net.slimeclient.util.UiSound.Kind.OFF);
        if (m.duration < 1000) {
            w.close();
            w.rec.delete();
            w.json.delete();
            McCompat.toast(2, "Replay", "Too short – nothing saved");
            return;
        }
        File out = new File(ReplayListScreen.dir(), m.name + ReplayFile.EXT);
        // a picture of the last frame for the list
        byte[][] thumb = {new byte[0]};
        try {
            McCompat.grabFrame(img -> {
                try (img) {
                    thumb[0] = ReplayThumbs.png(img);
                } catch (Throwable t) {
                    SlimeClient.LOG.debug("Replay: no thumbnail: {}", t.toString());
                }
                finish(w, m, out, thumb[0]);
            });
        } catch (Throwable t) {
            finish(w, m, out, new byte[0]);
        }
    }

    private static void finish(Writer w, ReplayFile.Meta m, File out, byte[] thumb) {
        Thread t = new Thread(() -> {
            try {
                w.close();
                ReplayFile.assemble(w.rec, m, thumb, out);
                w.rec.delete();
                w.json.delete();
                SlimeClient.LOG.info("Replay saved: {} ({}, {} KB)", out.getName(), ReplayFile.time(m.duration), out.length() / 1024);
                mc.execute(() -> McCompat.toast(2, "Replay saved ✔", ReplayFile.time(m.duration) + " · press J to watch it"));
            } catch (Exception ex) {
                SlimeClient.LOG.warn("Couldn't save the replay", ex);
                mc.execute(() -> McCompat.toast(2, "Replay", "Couldn't save the replay"));
            }
        }, "Slime replay save");
        t.setDaemon(false);
        t.start();
    }

    // ---------------------------------------------------------------- the file

    /** Writes records in the background (gzip), with the time each came in. */
    static final class Writer {
        final File rec, json;
        private final DataOutputStream out;
        private final ExecutorService io = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "Slime replay writer");
            t.setDaemon(true);
            return t;
        });
        private final long start = System.nanoTime();
        private long pausedAt = -1, pausedFor;
        private int last;
        private volatile boolean failed;

        Writer(File rec, File json) throws IOException {
            this.rec = rec;
            this.json = json;
            this.out = new DataOutputStream(new BufferedOutputStream(new GZIPOutputStream(new FileOutputStream(rec), 1 << 16), 1 << 16));
        }

        synchronized long now() {
            long ms = (pausedAt >= 0 ? pausedAt : System.nanoTime()) - start - pausedFor;
            return Math.max(last, ms / 1_000_000);
        }

        synchronized void pause(boolean on) {
            if (on && pausedAt < 0) pausedAt = System.nanoTime();
            else if (!on && pausedAt >= 0) {
                pausedFor += System.nanoTime() - pausedAt;
                pausedAt = -1;
            }
        }

        void write(byte kind, byte[] data) {
            int t;
            synchronized (this) {
                t = (int) now();
                last = t;
            }
            io.execute(() -> {
                if (failed) return;
                try {
                    out.writeInt(t);
                    out.writeByte(kind);
                    out.writeInt(data.length);
                    out.write(data);
                } catch (IOException e) {
                    failed = true;
                    SlimeClient.LOG.warn("Replay: writing failed: {}", e.toString());
                }
            });
        }

        void close() {
            io.execute(() -> {
                try {
                    out.close();
                } catch (IOException ignored) {
                }
            });
            io.shutdown();
            try {
                io.awaitTermination(30, TimeUnit.SECONDS);
            } catch (InterruptedException ignored) {
            }
        }
    }
}
