package net.slimeclient.emote;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.module.impl.EmoteModule;
import net.slimeclient.net.EmoteSync;

import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Who is doing which emote right now: you, and other Slime Client players around you. */
public final class Emotes {
    private Emotes() {}

    private static final float BLEND_OUT = 0.22f, BLEND_IN = 0.18f, WEB_REACH = 14;

    /** An emote being played by someone. */
    public static final class Playing {
        public final Emote emote;
        final long start;
        final boolean self;
        /** How far the Spider Hang goes up, and where its web sticks, above the feet. */
        public final float rise, web;
        long stopping;
        int cue;
        /** Which of the funny emotes' one-off effects already ran. */
        int fx;
        /** 2.28: a player-built emote (then {@link #emote} is only a quiet stand-in). */
        public final CustomEmote.Def custom;

        Playing(Emote emote, long start, boolean self, float web) {
            this(emote, start, self, web, null);
        }

        Playing(Emote emote, long start, boolean self, float web, CustomEmote.Def custom) {
            this.custom = custom;
            this.emote = emote;
            this.start = start;
            this.self = self;
            this.web = web;
            this.rise = Math.max(0, Math.min(1.5f, web - 2.1f));
        }

        public float time() {
            return (System.currentTimeMillis() - start) / 1000f;
        }

        float weight() {
            float in = Math.min(1, time() / BLEND_IN);
            if (stopping == 0) return in;
            return Math.max(0, in * (1 - (System.currentTimeMillis() - stopping) / 1000f / BLEND_OUT));
        }
    }

    private static final Map<UUID, Playing> ACTIVE = new ConcurrentHashMap<>();
    private static CameraType cameraBefore;

    public static Playing of(UUID id) {
        return ACTIVE.get(id);
    }

    public static Iterable<Map.Entry<UUID, Playing>> all() {
        return ACTIVE.entrySet();
    }

    /** The emote you are doing, or null. */
    public static Emote current() {
        Minecraft mc = Minecraft.getInstance();
        Playing p = mc.player == null ? null : ACTIVE.get(mc.player.getUUID());
        return p == null || p.stopping != 0 || p.custom != null ? null : p.emote;
    }

    /** 2.28: plays one of your own built emotes (the Custom Emote key). */
    public static void playCustom(CustomEmote.Def d) {
        Minecraft mc = Minecraft.getInstance();
        EmoteModule m = ModuleManager.EMOTES;
        if (mc.player == null || mc.level == null || m == null || !m.isEnabled()) return;
        if (mc.player.isPassenger() || mc.player.isFallFlying() || !mc.player.isAlive()) return;
        UUID id = mc.player.getUUID();
        drop(id);
        ACTIVE.put(id, new Playing(Emote.TPOSE, System.currentTimeMillis(), true, 0, d));
        if (!m.camera.is("Keep")) {
            if (cameraBefore == null) cameraBefore = mc.options.getCameraType();
            mc.options.setCameraType(m.camera.is("Front") ? CameraType.THIRD_PERSON_FRONT : CameraType.THIRD_PERSON_BACK);
        }
        EmoteSync.send("custom:" + d.id);
    }

    /** 2.28: someone else's built emote. */
    public static void remoteCustom(UUID id, CustomEmote.Def d, long ageMs) {
        Playing now = ACTIVE.get(id);
        if (now != null && now.custom == d && now.stopping == 0) return;
        if (!d.loop && ageMs > d.total) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.level.getPlayerByUUID(id) == null) return;
        drop(id);
        ACTIVE.put(id, new Playing(Emote.TPOSE, System.currentTimeMillis() - ageMs, false, 0, d));
    }

    private static float webHeight(Minecraft mc, Player p) {
        Vec3 from = p.position().add(0, 1, 0), to = from.add(0, WEB_REACH, 0);
        var hit = mc.level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        return hit.getType() == HitResult.Type.MISS ? WEB_REACH + 1 : (float) (hit.getLocation().y - p.getY());
    }

    /** Starts an emote of your own (and, in a party, everyone in it who owns it joins in). */
    public static void play(Emote e) {
        if (start(e, 0)) net.slimeclient.net.Party.emote(e.key);
    }

    /** 2.19: a party member started this emote {@code ageMs} ago – do it with them, in step (only if you own it). */
    public static void partyPlay(Emote e, long ageMs) {
        if (e.seconds > 0 && ageMs > e.seconds * 1000 - 300) return;
        start(e, Math.max(0, ageMs));
    }

    private static boolean start(Emote e, long ageMs) {
        Minecraft mc = Minecraft.getInstance();
        EmoteModule m = ModuleManager.EMOTES;
        if (mc.player == null || mc.level == null || m == null || !m.isEnabled() || !e.owned()) return false;
        if (mc.player.isPassenger() || mc.player.isFallFlying() || !mc.player.isAlive()) return false;
        UUID id = mc.player.getUUID();
        drop(id);
        ACTIVE.put(id, new Playing(e, System.currentTimeMillis() - ageMs, true, webHeight(mc, mc.player)));
        if (e.track != null) EmoteSound.music(id, e.track, true);
        if (!m.camera.is("Keep")) {
            if (cameraBefore == null) cameraBefore = mc.options.getCameraType();
            mc.options.setCameraType(m.camera.is("Front") ? CameraType.THIRD_PERSON_FRONT : CameraType.THIRD_PERSON_BACK);
        }
        EmoteSync.send(e.key);
        return true;
    }

    /** Stops your emote, with a short blend back. */
    public static void stop() {
        Minecraft mc = Minecraft.getInstance();
        Playing p = mc.player == null ? null : ACTIVE.get(mc.player.getUUID());
        if (p == null || p.stopping != 0) return;
        p.stopping = System.currentTimeMillis();
        EmoteSound.fade(mc.player.getUUID());
        if (cameraBefore != null) {
            mc.options.setCameraType(cameraBefore);
            cameraBefore = null;
        }
        EmoteSync.send(null);
    }

    /** Someone else's emote, as the Slime server told it. */
    public static void remote(UUID id, Emote e, long ageMs) {
        Playing now = ACTIVE.get(id);
        if (now != null && now.emote == e && now.custom == null && now.stopping == 0) return;
        if (e.seconds > 0 && ageMs > e.seconds * 1000) return;
        Minecraft mc = Minecraft.getInstance();
        Player p = mc.level == null ? null : mc.level.getPlayerByUUID(id);
        if (p == null) return;
        drop(id);
        ACTIVE.put(id, new Playing(e, System.currentTimeMillis() - ageMs, false, webHeight(mc, p)));
        if (e.track != null) EmoteSound.music(id, e.track, false);
    }

    /** Someone else stopped. */
    public static void remoteStop(UUID id) {
        Playing p = ACTIVE.get(id);
        if (p == null || p.self || p.stopping != 0) return;
        p.stopping = System.currentTimeMillis();
        EmoteSound.fade(id);
    }

    private static void drop(UUID id) {
        ACTIVE.remove(id);
        EmoteSound.cut(id);
    }

    /** Fills a player's render state. */
    public static void extract(UUID id, EmoteState s) {
        Playing p = ACTIVE.get(id);
        if (p == null) s.slime$emote(0, 0, 0, 0);
        else if (p.custom != null) s.slime$emote(-p.custom.handle, p.time(), 0, p.weight());
        else s.slime$emote(p.emote.ordinal() + 1, p.time(), p.rise, p.weight());
    }

    private static boolean moving(Minecraft mc) {
        var o = mc.options;
        return o.keyUp.isDown() || o.keyDown.isDown() || o.keyLeft.isDown() || o.keyRight.isDown() || o.keyJump.isDown() || o.keyShift.isDown()
                || o.keyAttack.isDown() || mc.player.hurtTime > 0;
    }

    private static void poof(Minecraft mc, Player who, double y, int n) {
        for (int i = 0; i < n; i++) {
            double a = Math.random() * Math.PI * 2, r = Math.random() * 0.45;
            mc.level.addParticle(ParticleTypes.POOF, who.getX() + Math.cos(a) * r, who.getY() + y + Math.random() * 0.6, who.getZ() + Math.sin(a) * r,
                    Math.cos(a) * 0.05, 0.03, Math.sin(a) * 0.05);
        }
    }

    /** The funny emotes' puffs, crashes and helicopter wind, once each at their moment. */
    private static void funFx(Minecraft mc, Playing p, Player who, float t) {
        switch (p.emote) {
            case CHAIR -> {
                if (p.fx == 0 && t > 0.12f) {
                    p.fx = 1;
                    poof(mc, who, 0.1, 26);
                }
            }
            case PANCAKE -> {
                if (p.fx == 0 && t > FunFx.HIT) {
                    p.fx = 1;
                    mc.level.playLocalSound(who.getX(), who.getY(), who.getZ(), net.minecraft.sounds.SoundEvents.ANVIL_LAND,
                            net.minecraft.sounds.SoundSource.PLAYERS, 0.55f, 1f, false);
                    for (int i = 0; i < 14; i++) {
                        double a = i * Math.PI * 2 / 14;
                        mc.level.addParticle(ParticleTypes.CLOUD, who.getX() + Math.cos(a) * 0.4, who.getY() + 0.1, who.getZ() + Math.sin(a) * 0.4,
                                Math.cos(a) * 0.12, 0.01, Math.sin(a) * 0.12);
                    }
                }
                if (p.fx == 1 && t > FunFx.LIFT) {
                    p.fx = 2;
                    poof(mc, who, 0.3, 14);
                }
            }
            case HEAD_POP -> {
                if (p.fx == 0 && t > 0.15f) {
                    p.fx = 1;
                    poof(mc, who, 1.5, 6);
                }
            }
            case HELICOPTER -> {
                if (t > 1.3f && t < 4.6f && mc.level.getGameTime() % 2 == 0) {
                    double a = Math.random() * Math.PI * 2;
                    mc.level.addParticle(ParticleTypes.CLOUD, who.getX() + Math.cos(a) * 0.5, who.getY() + 0.05, who.getZ() + Math.sin(a) * 0.5,
                            Math.cos(a) * 0.15, 0, Math.sin(a) * 0.15);
                }
            }
            default -> {}
        }
    }

    public static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            for (UUID id : ACTIVE.keySet()) EmoteSound.cut(id);
            ACTIVE.clear();
            cameraBefore = null;
            EmoteSound.tick(mc);
            return;
        }
        EmoteModule m = ModuleManager.EMOTES;
        Iterator<Map.Entry<UUID, Playing>> it = ACTIVE.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Playing> en = it.next();
            Playing p = en.getValue();
            Player who = mc.level.getPlayerByUUID(en.getKey());
            float t = p.time();
            if (who == null || (p.stopping != 0 && p.weight() <= 0)) {
                EmoteSound.cut(en.getKey());
                it.remove();
                continue;
            }
            EmoteSound.place(en.getKey(), who.position().add(0, 1, 0));
            if (p.stopping != 0) continue;
            if (p.custom != null) {
                if (p.self && (t > 0.25f && moving(mc) || !p.custom.loop && t * 1000 >= p.custom.total || m == null || !m.isEnabled())) stop();
                continue;
            }
            while (p.cue < p.emote.cues.length && p.emote.cues[p.cue].at() <= t) {
                EmoteSound.sfx(p.emote.cues[p.cue++].sfx(), p.self, who.position().add(0, 1, 0));
            }
            funFx(mc, p, who, t);
            if (p.emote == Emote.LEVITATE && mc.level.getGameTime() % 3 == 0) {
                double a = t * 3.1, x = who.getX() + Math.cos(a) * 0.8, z = who.getZ() + Math.sin(a) * 0.8;
                mc.level.addParticle(ParticleTypes.END_ROD, x, who.getY() + 0.5, z, 0, 0.03, 0);
            }
            // a Kurumi duel runs longer than the stance: the emote goes on until the duel is over
            boolean over = p.emote.seconds > 0 && t >= p.emote.seconds && !KurumiDuel.holds(en.getKey());
            if (p.self && (t > 0.25f && moving(mc) || over || m == null || !m.isEnabled())) stop();
        }
        KurumiDuel.tick(mc);
        EmoteSound.tick(mc);
        EmoteSync.tick(mc);
    }
}
