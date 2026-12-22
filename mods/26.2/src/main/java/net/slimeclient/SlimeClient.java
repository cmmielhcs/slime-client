package net.slimeclient;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.sounds.SoundSource;
import net.slimeclient.config.ConfigManager;
import net.slimeclient.cosmetic.CosmeticFeatureRenderer;
import net.slimeclient.cosmetic.Cosmetics;
import net.slimeclient.gui.ClickGuiScreen;
import net.slimeclient.gui.HudEditorScreen;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.net.SlimeNet;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class SlimeClient {
    public static final String MOD_ID = "slimeclient";
    public static final String NAME = "Slime Client";
    /** The Slime Client version – passed in by the launcher; the mod's own version when started without it. */
    public static final String VERSION = System.getProperty("slimeclient.version", "1.6.0");
    public static final Logger LOG = LoggerFactory.getLogger(NAME);

    private static final KeyMapping.Category CATEGORY =
            KeyMapping.Category.register(net.minecraft.resources.Identifier.fromNamespaceAndPath(MOD_ID, "main"));

    public static KeyMapping menuKey;
    public static KeyMapping zoomKey;
    public static KeyMapping freelookKey;
    private static KeyMapping emoteKey;
    public static KeyMapping customEmoteKey;
    public static KeyMapping mapKey;
    public static KeyMapping clanKey;
    public static KeyMapping lockKey;
    /** 2.43: decorations while in a hideout, party pings everywhere else. */
    public static KeyMapping pingKey;
    public static KeyMapping chestKey;
    public static KeyMapping clipKey, waypointKey, waypointsKey, photoKey, sortKey, replayKey, replaysKey, replayMarkerKey;

    private static boolean menuKeyWasDown;

    /**
     * 2.38: Right Shift (the Slime menu key) also works in every menu outside a world – Singleplayer, Multiplayer,
     * Options, any menu style. Keys go to the open screen there, not to key mappings, so the key is read directly.
     */
    private static void menuInScreens(net.minecraft.client.Minecraft client) {
        var screen = client.gui.screen();
        int key = InputConstants.getKey(menuKey.saveString()).getValue();
        boolean down = key > 0 && InputConstants.isKeyDown(client.getWindow(), key);
        boolean pressed = down && !menuKeyWasDown;
        menuKeyWasDown = down;
        if (!pressed || screen == null || client.level != null) return;
        if (screen instanceof ClickGuiScreen || screen instanceof net.slimeclient.gui.HudEditorScreen
                || screen instanceof net.slimeclient.gui.home.SlimeHomeScreen || screen instanceof net.slimeclient.gui.home.SetupScreen) return;
        // (Shift never types a letter, so a focused text field – like the world search – is no reason to wait)
        client.gui.setScreen(ClickGuiScreen.over(screen instanceof net.minecraft.client.gui.screens.TitleScreen ? null : screen));
    }

    /** Called once by the loader entry (fabric.FabricEntry / fml.FmlEntry). */
    public static void init() {
        menuKey = net.slimeclient.platform.Platform.key(new KeyMapping(
                "key.slimeclient.menu", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, CATEGORY));
        zoomKey = net.slimeclient.platform.Platform.key(new KeyMapping(
                "key.slimeclient.zoom", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_C, CATEGORY));
        freelookKey = net.slimeclient.platform.Platform.key(new KeyMapping(
                "key.slimeclient.freelook", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_LEFT_ALT, CATEGORY));
        emoteKey = net.slimeclient.platform.Platform.key(new KeyMapping(
                "key.slimeclient.emotes", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B, CATEGORY));
        clipKey = net.slimeclient.platform.Platform.key(new KeyMapping(
                "key.slimeclient.clip", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F8, CATEGORY));
        waypointKey = net.slimeclient.platform.Platform.key(new KeyMapping(
                "key.slimeclient.waypoint", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_N, CATEGORY));
        waypointsKey = net.slimeclient.platform.Platform.key(new KeyMapping(
                "key.slimeclient.waypoints", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_U, CATEGORY));
        photoKey = net.slimeclient.platform.Platform.key(new KeyMapping(
                "key.slimeclient.photo", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F6, CATEGORY));
        sortKey = net.slimeclient.platform.Platform.key(new KeyMapping(
                "key.slimeclient.sort", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, CATEGORY));
        replayKey = net.slimeclient.platform.Platform.key(new KeyMapping(
                "key.slimeclient.replay", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F7, CATEGORY));
        replaysKey = net.slimeclient.platform.Platform.key(new KeyMapping(
                "key.slimeclient.replays", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_J, CATEGORY));
        replayMarkerKey = net.slimeclient.platform.Platform.key(new KeyMapping(
                "key.slimeclient.replaymarker", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, CATEGORY));
        mapKey = net.slimeclient.platform.Platform.key(new KeyMapping(
                "key.slimeclient.map", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_M, CATEGORY));
        customEmoteKey = net.slimeclient.platform.Platform.key(new KeyMapping(
                "key.slimeclient.customemote", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, CATEGORY));
        clanKey = net.slimeclient.platform.Platform.key(new KeyMapping(
                "key.slimeclient.clan", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Y, CATEGORY));
        pingKey = net.slimeclient.platform.Platform.key(new KeyMapping(
                "key.slimeclient.ping", InputConstants.Type.KEYSYM, 71 /* G */, CATEGORY));
        chestKey = net.slimeclient.platform.Platform.key(new KeyMapping(
                "key.slimeclient.chests", InputConstants.Type.KEYSYM, 79 /* O */, CATEGORY));
        lockKey = net.slimeclient.platform.Platform.key(new KeyMapping(
                "key.slimeclient.hotbarlock", InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), CATEGORY));
        net.slimeclient.module.impl.ChatTools.ChatMacros.registerKeys(CATEGORY);

        ModuleManager.init();
        net.slimeclient.config.ModulePresets.captureDefaults();
        Cosmetics.load();
        ConfigManager.load();
        // the Client Theme's colours from the start (the title screen, and what the server is told), not only once the menu opened
        if (ModuleManager.THEME != null) ModuleManager.THEME.apply();
        SlimeNet.init();
        net.slimeclient.net.Quests.init();
        net.slimeclient.cosmetic.DeathFxRenderer.register();
        net.slimeclient.cosmetic.TargetRenderer.register();
        net.slimeclient.lyrics.LyricsRenderer.register();

        net.slimeclient.platform.Hooks.ATTACK.add((player, target) -> {
            if (player == Minecraft.getInstance().player) {
                if (ModuleManager.REACH.isEnabled()) ModuleManager.REACH.onAttack(target);
                if (ModuleManager.COMBO.isEnabled()) ModuleManager.COMBO.onAttack(target);
                if (ModuleManager.HIT_SOUND != null) ModuleManager.HIT_SOUND.onAttack(target);
                net.slimeclient.net.PvpStats.onAttack(target);
                lastHit = new java.lang.ref.WeakReference<>(target);
                lastHitAt = System.currentTimeMillis();
            }
        });

        net.slimeclient.platform.Hooks.DISCONNECT.add(() -> SlimeNet.clearWorld());
        net.slimeclient.platform.Hooks.DISCONNECT.add(net.slimeclient.world.WorldMap::disconnect);
        net.slimeclient.platform.Hooks.DISCONNECT.add(net.slimeclient.hideout.Hideout::disconnected);
        net.slimeclient.platform.Hooks.DISCONNECT.add(net.slimeclient.world.ChestSearch::left);
        net.slimeclient.hideout.HideoutDecos.register();

        net.slimeclient.platform.Hooks.END_TICK.add(client -> {
            applyDefaultsOnce(client);
            while (menuKey.consumeClick()) {
                if (client.gui.screen() == null) client.gui.setScreen(new ClickGuiScreen());
            }
            menuInScreens(client);
            while (emoteKey.consumeClick()) {
                if (client.gui.screen() == null) {
                    client.gui.setScreen(new net.slimeclient.gui.EmoteWheelScreen(
                            com.mojang.blaze3d.platform.InputConstants.getKey(emoteKey.saveString()).getValue()));
                }
            }
            // 2.28: your own emote from the launcher's Emote Builder
            while (customEmoteKey.consumeClick()) {
                if (net.slimeclient.util.McCompat.screen() == null) net.slimeclient.emote.CustomEmote.key(client);
            }
            if (client.player != null) net.slimeclient.emote.CustomEmote.refreshMine(false);
            while (clipKey.consumeClick()) net.slimeclient.util.ClipRecorder.save(client);
            while (sortKey.consumeClick()) { /* only used inside inventories (SmartSortMixin) */ }
            // replays (2.26): F7 records, J lists them
            while (replayKey.consumeClick()) {
                if (net.slimeclient.util.McCompat.screen() == null) net.slimeclient.replay.ReplayRecorder.toggle(client);
            }
            // 2.32: a marker on the timeline while recording
            while (replayMarkerKey.consumeClick()) {
                if (net.slimeclient.util.McCompat.screen() == null) net.slimeclient.replay.ReplayRecorder.marker();
            }
            while (replaysKey.consumeClick()) {
                if (net.slimeclient.util.McCompat.screen() == null && !net.slimeclient.replay.ReplayPlayer.busy())
                    net.slimeclient.util.McCompat.setScreen(new net.slimeclient.replay.ReplayListScreen(null));
            }
            net.slimeclient.replay.ReplayPlayer.tick();
            // photo mode (2.25): singleplayer only, F6 again (or Esc) ends it
            while (photoKey.consumeClick()) {
                if (net.slimeclient.util.McCompat.screen() == null) net.slimeclient.photo.PhotoMode.toggle(client);
            }
            while (lockKey.consumeClick()) {
                if (net.slimeclient.util.McCompat.screen() == null && client.player != null) ModuleManager.HOTBAR_LOCK.toggleHeld();
            }
            while (waypointKey.consumeClick()) {
                if (net.slimeclient.util.McCompat.screen() == null && client.player != null)
                    net.slimeclient.util.McCompat.setScreen(new net.slimeclient.gui.WaypointsScreen(null, true));
            }
            // 2.30.1: the big world map
            while (mapKey.consumeClick()) {
                if (net.slimeclient.util.McCompat.screen() == null && client.player != null)
                    net.slimeclient.util.McCompat.setScreen(new net.slimeclient.gui.WorldMapScreen());
            }
            net.slimeclient.world.WorldMap.tick(client);
            // 2.35: the clan chat + Clan Wars
            while (clanKey.consumeClick()) {
                if (net.slimeclient.util.McCompat.screen() == null) net.slimeclient.util.McCompat.setScreen(new net.slimeclient.gui.ClanScreen(null));
            }
            while (waypointsKey.consumeClick()) {
                if (net.slimeclient.util.McCompat.screen() == null)
                    net.slimeclient.util.McCompat.setScreen(new net.slimeclient.gui.WaypointsScreen(null, false));
            }
            hideoutKeys(client); // 2.43
            net.slimeclient.hideout.Hideout.tick(client);
            net.slimeclient.net.PartyPings.tick(client);
            net.slimeclient.world.ChestSearch.tick(client);
            ModuleManager.tick(client);
            SlimeNet.tick(client);
            net.slimeclient.cosmetic.ChatNames.refresh(client);
            checkKill(client);
            checkGone(client);
            checkOthersKills(client);
            net.slimeclient.net.Quests.tick(client);
            net.slimeclient.net.PvpStats.tick(client);
            net.slimeclient.net.Rewards.tick(client);
            net.slimeclient.net.Party.tick(client);
            net.slimeclient.config.ModulePresets.serverTick(client);
            net.slimeclient.net.Clan.tick(client);
            net.slimeclient.world.Waypoints.tick(client);
            net.slimeclient.util.ClipRecorder.tick(client);
            net.slimeclient.emote.Emotes.tick(client);
            net.slimeclient.world.SlimeWorlds.tick(client);
            net.slimeclient.world.WorldHost.tick(client);
            net.slimeclient.net.FriendWorlds.tick(client); net.slimeclient.net.GameNet.tick(client); net.slimeclient.net.UpdateNotice.tick(); net.slimeclient.net.SlimeExtras.tick(client);
            net.slimeclient.cosmetic.DeathFxRenderer.tick(client);
            net.slimeclient.net.TournamentFeed.tick(); // 2.42
            reportActivity(client);
        });

        net.slimeclient.platform.Hooks.HUD.add((ctx, tickCounter) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.gui.hud.isHidden() || mc.gui.screen() instanceof HudEditorScreen) return;
            ModuleManager.renderHud(ctx, false);
            net.slimeclient.gui.TournamentShow.draw(ctx, mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight()); // 2.42
            net.slimeclient.world.Waypoints.renderHud(ctx);
            net.slimeclient.net.PartyPings.renderHud(ctx); // 2.43
            net.slimeclient.world.ChestSearch.renderHud(ctx);
            net.slimeclient.hideout.HideoutDecos.hud(ctx, mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
        });

        net.slimeclient.platform.Hooks.STOPPING.add(client -> {
            ModuleManager.shutdown();
            ConfigManager.save();
            Cosmetics.save();
        });

        DevHomeTest.register(); // 2.38 dev: -Phometest
        DevDragTest.register(); // 2.38 dev: -Pdragtest
        DevSetupTest.register(); // 2.38 dev: -Psetuptest
        DevFxTest.register(); // 2.38 dev: -Pfxtest
        DevSceneTest.register(); // 2.38 dev: menu scene pictures (-Pscenetest)
        net.slimeclient.bench.Benchmark.register(); // the launcher's FPS test (only with -Dslimeclient.benchmark)
        if (Boolean.getBoolean("slimeclient.uitest")) DevUiTest.register();
        if (Boolean.getBoolean("slimeclient.mixtest")) DevMixTest.register();
        if (Boolean.getBoolean("slimeclient.picktest")) DevPickTest.register();
        if (Boolean.getBoolean("slimeclient.presettest")) DevPresetTest.register();
        DevHideoutTest.register(); // 2.43 dev: -Phideouttest
        if (Boolean.getBoolean("slimeclient.audit")) {
            org.spongepowered.asm.mixin.MixinEnvironment.getCurrentEnvironment().audit();
        }
        LOG.info("{} {} loaded – press Right Shift in-game to open the menu.", NAME, VERSION);
    }

    private static long pingDownAt;

    /** G: tap = ping, hold = choose what kind (in a hideout: the decorations). O: Chest Search. */
    private static void hideoutKeys(Minecraft client) {
        boolean free = net.slimeclient.util.McCompat.screen() == null && client.player != null;
        while (pingKey.consumeClick()) {
            if (!free) continue;
            if (net.slimeclient.hideout.Hideout.inside()) {
                if (net.slimeclient.hideout.Hideout.edit) net.slimeclient.util.McCompat.setScreen(new net.slimeclient.gui.DecoScreen());
                else net.slimeclient.util.McCompat.toast(3, "§aHideout", "You are visiting – only the owner can change things here.");
                return;
            }
            if (pingDownAt == 0) pingDownAt = System.currentTimeMillis();
        }
        if (pingDownAt != 0) {
            if (!free) pingDownAt = 0;
            else if (!pingKey.isDown()) {
                pingDownAt = 0;
                net.slimeclient.net.PartyPings.ping(0);
            } else if (System.currentTimeMillis() - pingDownAt > 220) {
                pingDownAt = 0;
                if (net.slimeclient.net.PartyPings.refused() != null) net.slimeclient.net.PartyPings.ping(0); // says why
                else net.slimeclient.util.McCompat.setScreen(new net.slimeclient.gui.PingWheelScreen(InputConstants.getKey(pingKey.saveString()).getValue()));
            }
        }
        while (chestKey.consumeClick()) {
            if (!free || net.slimeclient.hideout.Hideout.inside()) continue;
            if (!ModuleManager.CHEST_SEARCH.isEnabled()) net.slimeclient.util.McCompat.toast(3, "§eChest Search", "Chest Search is off (Slime menu, Modules).");
            else if (net.slimeclient.world.ChestSearch.world() == null) net.slimeclient.util.McCompat.toast(3, "§eChest Search", "Only works in your own worlds and friends' worlds.");
            else net.slimeclient.util.McCompat.setScreen(new net.slimeclient.gui.ChestSearchScreen());
        }
    }

    private static java.lang.ref.WeakReference<net.minecraft.world.entity.Entity> lastHit = new java.lang.ref.WeakReference<>(null);
    private static long lastHitAt;

    /**
     * A kill = something you hit in the last 5 seconds dies. With the Slot Machine pet equipped it hits the
     * jackpot: the reels spin, coins spray out and it goes ka-ching.
     */
    private static void checkKill(Minecraft client) {
        net.minecraft.world.entity.Entity e = lastHit.get();
        if (e == null || client.player == null) return;
        long since = System.currentTimeMillis() - lastHitAt;
        if (since > 5000) { lastHit.clear(); return; }
        if (client.player.getHealth() <= 4 || !client.player.isAlive()) lowAt = System.currentTimeMillis();
        boolean dead = e instanceof net.minecraft.world.entity.LivingEntity le && (le.isDeadOrDying() || le.getHealth() <= 0);
        // many servers never show a player dying: right after your hit they are just gone, or spectating
        boolean gone = e instanceof net.minecraft.world.entity.player.Player p && since < 3000 && client.player.isAlive()
                && e.level() == client.level && (e.isRemoved() || p.isSpectator());
        if (dead) killed(client, e);
        else if (gone && goneAt == 0) goneAt = System.currentTimeMillis();
    }

    /**
     * 2.19.1: a player who vanished is only your kill once nothing says you lost. When you lose a duel the server
     * also takes your opponent away (both go back to the lobby) – that used to count as a kill. Wait a moment for the
     * server's result, and never count it when you were nearly dead yourself.
     */
    private static void checkGone(Minecraft client) {
        if (goneAt == 0) return;
        long now = System.currentTimeMillis();
        if (lastHit.get() == null || client.player == null || net.slimeclient.net.Quests.lostRecently()) {
            goneAt = 0;
            return;
        }
        if (now - goneAt < 2500) return;
        goneAt = 0;
        boolean iLost = now - lowAt < 4000 || !client.player.isAlive() || client.player.isSpectator();
        if (!iLost) killed(client, lastHit.get());
        else lastHit.clear();
    }

    private static long goneAt, lowAt;

    /** You lost: the player you were fighting is not your kill. */
    public static void cancelKill() {
        lastHit.clear();
        goneAt = 0;
    }

    /** The server sent the death of an entity: a kill if it is the one you just hit. */
    public static void onDeathEvent(net.minecraft.world.entity.Entity e) {
        Minecraft client = Minecraft.getInstance();
        if (e == lastHit.get() && client.player != null && System.currentTimeMillis() - lastHitAt <= 5000) killed(client, e);
    }

    /** The server said you won: the player you just hit is beaten, however the server shows it. */
    public static void confirmKill() {
        Minecraft client = Minecraft.getInstance();
        net.minecraft.world.entity.Entity e = lastHit.get();
        if (e instanceof net.minecraft.world.entity.player.Player && client.player != null && System.currentTimeMillis() - lastHitAt <= 6000) killed(client, e);
    }

    private static void killed(Minecraft client, net.minecraft.world.entity.Entity e) {
        lastHit.clear();
        goneAt = 0;
        net.slimeclient.net.Quests.onKill(e);
        String pet = petKind(client.player);
        if (pet == null) return;
        net.slimeclient.cosmetic.CompanionModel.jackpot(client.player.getUUID());
        if (pet.equals("slots")) net.slimeclient.cosmetic.KachingSound.play(client.options.getSoundSourceVolume(SoundSource.MASTER) * client.options.getSoundSourceVolume(SoundSource.PLAYERS));
        else if (pet.equals("capri")) capriStrikes(client, client.player, e);
        else ravenStrikes(client, client.player);
    }

    /** The raven's soul harvest: it caws and dives (RavenPet plays the rest), a cold chime for the soul. */
    private static void ravenStrikes(Minecraft client, net.minecraft.world.entity.player.Player p) {
        client.level.playLocalSound(p.getX(), p.getY() + 1.6, p.getZ(), net.minecraft.sounds.SoundEvents.PARROT_AMBIENT, SoundSource.PLAYERS, 0.9f, 0.5f, false);
        client.level.playLocalSound(p.getX(), p.getY() + 1.6, p.getZ(), net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.8f, 0.6f, false);
    }

    /** Capri: she turns to the victim and pulverizes them with her laser (PackDeath "capri"), then talks trash. */
    private static void capriStrikes(Minecraft client, net.minecraft.world.entity.player.Player killer, net.minecraft.world.entity.Entity victim) {
        if (!(victim instanceof net.minecraft.client.player.AbstractClientPlayer v)) return;
        net.slimeclient.cosmetic.CapriPet.State cs = net.slimeclient.cosmetic.CapriPet.state(killer.getUUID().hashCode());
        net.slimeclient.cosmetic.CapriPet.anchor(cs, killer.getX(), killer.getY(), killer.getZ(), killer.yBodyRot);
        net.slimeclient.cosmetic.CapriPet.strike(cs, v.getX(), v.getY() + 1, v.getZ(), killer == client.player);
        net.slimeclient.cosmetic.DeathFxRenderer.capri(v, cs.hand);
    }

    /** "slots" or "raven" when the player's pet reacts to kills, otherwise null. */
    private static String petKind(net.minecraft.world.entity.player.Player p) {
        net.slimeclient.cosmetic.Cosmetics.Look look = net.slimeclient.cosmetic.Cosmetics.lookFor(p.getUUID());
        String k = look != null && look.companion() != null ? look.companion().kind() : null;
        return "slots".equals(k) || "raven".equals(k) || "capri".equals(k) ? k : null;
    }

    /** Entities already seen dead, so each death counts once. */
    private static final java.util.Set<Integer> SEEN_DEAD = new java.util.HashSet<>();
    /** The game tick each other player last swung their arm. */
    private static final java.util.Map<java.util.UUID, Long> SWUNG = new java.util.HashMap<>();
    private static long ticks;

    /**
     * Other players' Slot Machine pets: the server doesn't say who killed what, so a kill is something that dies
     * right next to a player (within 5 blocks) who swung at it in the last second. That player's machine hits the
     * jackpot and you hear it too – quieter the farther away it is, and from their side.
     */
    private static void checkOthersKills(Minecraft client) {
        ticks++;
        if (client.options != null) net.slimeclient.cosmetic.CapriPet.volume = client.options.getSoundSourceVolume(SoundSource.MASTER)
                * client.options.getSoundSourceVolume(SoundSource.PLAYERS);
        if (client.player != null && "capri".equals(petKind(client.player))) {
            net.slimeclient.cosmetic.CapriPet.State cs = net.slimeclient.cosmetic.CapriPet.state(client.player.getUUID().hashCode());
            net.slimeclient.cosmetic.CapriPet.setLocal(cs, true);
            net.slimeclient.cosmetic.CapriPet.think(cs, System.currentTimeMillis());
        }
        if (client.level == null || client.player == null) {
            SEEN_DEAD.clear();
            SWUNG.clear();
            return;
        }
        for (net.minecraft.client.player.AbstractClientPlayer p : client.level.players()) if (p != client.player && p.swinging) SWUNG.put(p.getUUID(), ticks);
        java.util.Set<Integer> deadNow = new java.util.HashSet<>();
        for (net.minecraft.world.entity.Entity e : client.level.entitiesForRendering()) {
            if (!(e instanceof net.minecraft.world.entity.LivingEntity le) || !(le.isDeadOrDying() || le.getHealth() <= 0)) continue;
            deadNow.add(e.getId());
            if (SEEN_DEAD.contains(e.getId())) continue;
            net.minecraft.client.player.AbstractClientPlayer killer = null;
            double best = 25;
            for (net.minecraft.client.player.AbstractClientPlayer p : client.level.players()) {
                if (p == client.player || p == e || !p.isAlive()) continue;
                Long sw = SWUNG.get(p.getUUID());
                double d = p.distanceToSqr(e);
                if (sw == null || ticks - sw > 20 || d >= best || petKind(p) == null) continue;
                best = d;
                killer = p;
            }
            if (killer == null) continue;
            net.slimeclient.cosmetic.CompanionModel.jackpot(killer.getUUID());
            if ("capri".equals(petKind(killer))) {
                capriStrikes(client, killer, e);
                continue;
            }
            if ("raven".equals(petKind(killer))) {
                ravenStrikes(client, killer);
                continue;
            }
            double dx = killer.getX() - client.player.getX(), dz = killer.getZ() - client.player.getZ(), dist = Math.sqrt(dx * dx + dz * dz);
            float fade = (float) Math.max(0, 1 - dist / 32);
            // which side: the direction to them against where you look
            double yaw = Math.toRadians(client.player.getYRot());
            float pan = dist < 1 ? 0 : (float) ((-dx * Math.cos(yaw) - dz * Math.sin(yaw)) / dist) * 0.8f;
            net.slimeclient.cosmetic.KachingSound.play(client.options.getSoundSourceVolume(SoundSource.MASTER)
                    * client.options.getSoundSourceVolume(SoundSource.PLAYERS) * fade * fade, pan);
        }
        SEEN_DEAD.retainAll(deadNow);
        SEEN_DEAD.addAll(deadNow);
    }

    private static String activity = "";

    /**
     * Tells the launcher what the player is doing (it reads the game log and shows it as the Discord
     * status): "menu", "singleplayer" or "server:<address>".
     */
    private static void reportActivity(Minecraft client) {
        String now;
        if (client.level == null) now = "menu";
        else if (client.isLocalServer()) now = "singleplayer";
        else now = "server:" + (client.getCurrentServer() != null ? client.getCurrentServer().ip : "?");
        if (!now.equals(activity)) {
            activity = now;
            LOG.info("[SlimeRPC] {}", now);
        }
    }

    /** First run with Slime Client: menu music off and view bobbing off. Players can turn them back on. */
    private static void applyDefaultsOnce(Minecraft client) {
        if (ConfigManager.defaultsApplied || client.options == null) return;
        ConfigManager.defaultsApplied = true;
        client.options.getSoundSourceOptionInstance(SoundSource.MUSIC).set(0.0);
        client.options.bobView().set(false);
        client.options.save();
        ConfigManager.save();
    }
}
