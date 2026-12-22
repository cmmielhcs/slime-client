package net.slimeclient.module;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.slimeclient.module.impl.HudModules;
import net.slimeclient.module.impl.RenderModules;
import net.slimeclient.module.impl.VisualModules;

import java.util.ArrayList;
import java.util.List;

public final class ModuleManager {
    public static final List<Module> MODULES = new ArrayList<>();

    public static RenderModules.Zoom ZOOM;
    public static RenderModules.ItemPhysics ITEM_PHYSICS;
    public static RenderModules.Fullbright FULLBRIGHT;
    public static RenderModules.LowFire LOW_FIRE;
    public static RenderModules.LowShield LOW_SHIELD;
    public static RenderModules.MountOpacity MOUNT_OPACITY;
    public static RenderModules.BetterGrass BETTER_GRASS;
    public static RenderModules.NoHurtCam NO_HURT_CAM;
    public static net.slimeclient.module.impl.HitColorModule HIT_COLOR;
    public static net.slimeclient.module.impl.HitSoundModule HIT_SOUND;
    public static net.slimeclient.module.impl.ShulkerPreviewModule SHULKER_PREVIEW;
    public static net.slimeclient.module.impl.SkyModule SKY;
    public static net.slimeclient.module.impl.EmoteModule EMOTES;
    public static RenderModules.Crosshair CROSSHAIR;
    public static RenderModules.TimeChanger TIME_CHANGER;
    public static RenderModules.ClearWeather CLEAR_WEATHER;
    public static RenderModules.BlockOutline BLOCK_OUTLINE;
    public static RenderModules.HideArmor HIDE_ARMOR;
    public static RenderModules.OwnNametag OWN_NAMETAG;
    public static RenderModules.NametagLogo NAMETAG_LOGO;
    public static RenderModules.SlimeMenu SLIME_MENU;
    public static RenderModules.Freelook FREELOOK;
    public static HudModules.PotionEffects POTIONS;
    public static HudModules.ReachDisplay REACH;
    public static HudModules.ComboCounter COMBO;
    public static VisualModules.Theme THEME;
    public static VisualModules.BetterHearts BETTER_HEARTS;
    public static VisualModules.BetterArmor BETTER_ARMOR;
    public static VisualModules.ItemHighlight ITEM_HIGHLIGHT;
    public static net.slimeclient.module.impl.DropProtectModule DROP_PROTECT;
    public static net.slimeclient.module.impl.GearModules.DurabilityAlert DURABILITY_ALERT;
    public static net.slimeclient.module.impl.GearModules.BowCharge BOW_CHARGE;
    public static net.slimeclient.module.impl.GearModules.HotbarLock HOTBAR_LOCK;
    public static net.slimeclient.module.impl.SmartSortModule SMART_SORT;
    public static net.slimeclient.module.impl.ResourceTrackerModule RESOURCE_TRACKER;
    public static net.slimeclient.module.impl.ReplayModule REPLAY;
    public static net.slimeclient.module.impl.FarRenderModule FAR_RENDER;
    public static VisualModules.MotionBlur MOTION_BLUR;
    public static VisualModules.Saturation SATURATION;
    public static VisualModules.AspectRatio ASPECT_RATIO;
    public static VisualModules.ViewModel VIEW_MODEL;
    public static VisualModules.Afterimages AFTERIMAGES;
    public static VisualModules.Target TARGET;
    public static VisualModules.TotemParticles TOTEM;
    public static VisualModules.WorldChanger WORLD_CHANGER;
    public static net.slimeclient.module.impl.LyricsModule LYRICS;
    public static net.slimeclient.module.impl.PlaceModules.PartyPingModule PARTY_PINGS;
    public static net.slimeclient.module.impl.PlaceModules.ChestSearchModule CHEST_SEARCH;
    public static net.slimeclient.module.impl.HitboxModule HITBOXES;
    public static net.slimeclient.module.impl.TntTimerModule TNT_TIMER;
    public static net.slimeclient.module.impl.PackMixerModule PACK_MIXER;
    public static net.slimeclient.module.impl.SplitChatModule SPLIT_CHAT;
    public static net.slimeclient.module.impl.ChatModule CHAT;
    public static net.slimeclient.module.impl.BossBarModule BOSS_BAR;
    public static net.slimeclient.module.impl.CosmeticColorsModule COSMETIC_COLORS;
    public static net.slimeclient.module.impl.SongTagModule SONG_TAG;
    public static net.slimeclient.module.impl.CosmeticVisibilityModule COSMETIC_VISIBILITY;
    public static net.slimeclient.module.impl.MinigamesModule MINIGAMES;

    public static net.slimeclient.module.impl.WorldTools.ChunkBorders CHUNK_BORDERS;
    public static net.slimeclient.module.impl.WorldTools.LightLevel LIGHT_LEVEL;
    public static net.slimeclient.module.impl.InfoHud.MobHealth MOB_HEALTH;
    public static net.slimeclient.module.impl.InfoHud.KillFeed KILL_FEED;
    public static net.slimeclient.module.impl.InfoHud.ScoreboardHud SCOREBOARD;
    public static net.slimeclient.module.impl.ChatTools.ChatMacros CHAT_MACROS;
    public static net.slimeclient.module.impl.ChatTools.StreamerMode STREAMER;
    public static net.slimeclient.module.impl.MinimapModule MINIMAP;

    public static net.slimeclient.module.impl.RewardModules.Waypoints WAYPOINTS;
    public static net.slimeclient.module.impl.RewardModules.Clips CLIPS;

    private static boolean started;

    private ModuleManager() {}

    public static void init() {
        ZOOM = add(new RenderModules.Zoom());
        ITEM_PHYSICS = add(new RenderModules.ItemPhysics());
        FREELOOK = add(new RenderModules.Freelook());
        FULLBRIGHT = add(new RenderModules.Fullbright());
        CROSSHAIR = add(new RenderModules.Crosshair());
        BLOCK_OUTLINE = add(new RenderModules.BlockOutline());
        TIME_CHANGER = add(new RenderModules.TimeChanger());
        CLEAR_WEATHER = add(new RenderModules.ClearWeather());
        LOW_FIRE = add(new RenderModules.LowFire());
        LOW_SHIELD = add(new RenderModules.LowShield());
        MOUNT_OPACITY = add(new RenderModules.MountOpacity());
        BETTER_GRASS = add(new RenderModules.BetterGrass());
        NO_HURT_CAM = add(new RenderModules.NoHurtCam());
        HIT_COLOR = add(new net.slimeclient.module.impl.HitColorModule());
        HIT_SOUND = add(new net.slimeclient.module.impl.HitSoundModule());
        SHULKER_PREVIEW = add(new net.slimeclient.module.impl.ShulkerPreviewModule());
        SKY = add(new net.slimeclient.module.impl.SkyModule());
        EMOTES = add(new net.slimeclient.module.impl.EmoteModule());
        HIDE_ARMOR = add(new RenderModules.HideArmor());
        OWN_NAMETAG = add(new RenderModules.OwnNametag());
        NAMETAG_LOGO = add(new RenderModules.NametagLogo());
        SLIME_MENU = add(new RenderModules.SlimeMenu());
        THEME = add(new VisualModules.Theme());
        // 26.3's new renderer (renderpearl) changed the post-effect pipeline: Slime Shaders, Motion Blur and Saturation are left out
        WORLD_CHANGER = add(new VisualModules.WorldChanger());
        TARGET = add(new VisualModules.Target());
        ITEM_HIGHLIGHT = add(new VisualModules.ItemHighlight());
        DROP_PROTECT = add(new net.slimeclient.module.impl.DropProtectModule());
        DURABILITY_ALERT = add(new net.slimeclient.module.impl.GearModules.DurabilityAlert());
        BOW_CHARGE = add(new net.slimeclient.module.impl.GearModules.BowCharge());
        HOTBAR_LOCK = add(new net.slimeclient.module.impl.GearModules.HotbarLock());
        SMART_SORT = add(new net.slimeclient.module.impl.SmartSortModule());
        RESOURCE_TRACKER = add(new net.slimeclient.module.impl.ResourceTrackerModule());
        REPLAY = add(new net.slimeclient.module.impl.ReplayModule());
        FAR_RENDER = add(new net.slimeclient.module.impl.FarRenderModule());
        MOTION_BLUR = new VisualModules.MotionBlur();
        SATURATION = new VisualModules.Saturation();
        ASPECT_RATIO = add(new VisualModules.AspectRatio());
        VIEW_MODEL = add(new VisualModules.ViewModel());
        AFTERIMAGES = add(new VisualModules.Afterimages());
        TOTEM = add(new VisualModules.TotemParticles());
        HITBOXES = add(new net.slimeclient.module.impl.HitboxModule());
        TNT_TIMER = add(new net.slimeclient.module.impl.TntTimerModule());
        PACK_MIXER = add(new net.slimeclient.module.impl.PackMixerModule());
        MINIGAMES = add(new net.slimeclient.module.impl.MinigamesModule());
        COSMETIC_VISIBILITY = add(new net.slimeclient.module.impl.CosmeticVisibilityModule());
        COSMETIC_COLORS = add(new net.slimeclient.module.impl.CosmeticColorsModule());
        SONG_TAG = add(new net.slimeclient.module.impl.SongTagModule());
        BOSS_BAR = add(new net.slimeclient.module.impl.BossBarModule());
        CHAT = add(new net.slimeclient.module.impl.ChatModule());
        SPLIT_CHAT = add(new net.slimeclient.module.impl.SplitChatModule());
        WAYPOINTS = add(new net.slimeclient.module.impl.RewardModules.Waypoints());
        CLIPS = add(new net.slimeclient.module.impl.RewardModules.Clips());
        add(new net.slimeclient.module.impl.RewardModules.ShopTimer());
        add(new net.slimeclient.module.impl.RewardModules.PartyHud());
        add(new RenderModules.ToggleSprint());
        add(new HudModules.Fps());
        add(new HudModules.Cps());
        add(new HudModules.Keystrokes());
        add(new HudModules.Ping());
        add(new HudModules.Coordinates());
        add(new HudModules.Clock());
        add(new HudModules.ArmorStatus());
        POTIONS = add(new HudModules.PotionEffects());
        add(new HudModules.Direction());
        add(new HudModules.Speed());
        add(new HudModules.Memory());
        add(new HudModules.ServerAddress());
        REACH = add(new HudModules.ReachDisplay());
        COMBO = add(new HudModules.ComboCounter());
        LYRICS = add(new net.slimeclient.module.impl.LyricsModule());
        BETTER_HEARTS = add(new VisualModules.BetterHearts());
        BETTER_ARMOR = add(new VisualModules.BetterArmor());
        // 2.43
        PARTY_PINGS = add(new net.slimeclient.module.impl.PlaceModules.PartyPingModule());
        CHEST_SEARCH = add(new net.slimeclient.module.impl.PlaceModules.ChestSearchModule());
        // 2.28
        CHUNK_BORDERS = add(new net.slimeclient.module.impl.WorldTools.ChunkBorders());
        LIGHT_LEVEL = add(new net.slimeclient.module.impl.WorldTools.LightLevel());
        MINIMAP = add(new net.slimeclient.module.impl.MinimapModule());
        add(new net.slimeclient.module.impl.InfoHud.InventoryHud());
        MOB_HEALTH = add(new net.slimeclient.module.impl.InfoHud.MobHealth());
        KILL_FEED = add(new net.slimeclient.module.impl.InfoHud.KillFeed());
        add(new net.slimeclient.module.impl.InfoHud.SessionTimer());
        SCOREBOARD = add(new net.slimeclient.module.impl.InfoHud.ScoreboardHud());
        CHAT_MACROS = add(new net.slimeclient.module.impl.ChatTools.ChatMacros());
        STREAMER = add(new net.slimeclient.module.impl.ChatTools.StreamerMode());
        net.slimeclient.platform.Hooks.GAME_MESSAGE.add((msg, overlay) -> KILL_FEED.onMessage(msg, overlay));
        net.slimeclient.module.impl.WorldTools.register();
    }

    private static <M extends Module> M add(M m) {
        MODULES.add(m);
        return m;
    }

    public static Module byName(String name) {
        for (Module m : MODULES) if (m.name.equals(name)) return m;
        return null;
    }

    public static void tick(Minecraft client) {
        if (!started && client.player != null) {
            // Run enable hooks for modules restored from config once a world is loaded.
            started = true;
            for (Module m : MODULES) if (m.isEnabled()) m.onEnable();
        }
        if (!started) return;
        for (Module m : MODULES) if (m.isEnabled()) m.onTick();
    }

    public static void shutdown() {
        if (FULLBRIGHT != null && FULLBRIGHT.isEnabled() && started) FULLBRIGHT.onDisable();
    }

    public static void renderHud(GuiGraphicsExtractor ctx, boolean editing) {
        int sw = ctx.guiWidth(), sh = ctx.guiHeight();
        for (Module m : MODULES) {
            if (m instanceof HudModule h && h.isEnabled()) h.render(ctx, sw, sh, editing);
        }
        if (!editing) net.slimeclient.module.impl.GearModules.overlay(ctx, sw, sh);
    }
}
