package net.slimeclient.module;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.slimeclient.module.impl.HudModules;
import net.slimeclient.module.impl.RenderModules;

import java.util.ArrayList;
import java.util.List;

public final class ModuleManager {
    public static final List<Module> MODULES = new ArrayList<>();

    public static RenderModules.Zoom ZOOM;
    public static RenderModules.ItemPhysics ITEM_PHYSICS;
    public static RenderModules.Fullbright FULLBRIGHT;
    public static RenderModules.LowFire LOW_FIRE;
    public static RenderModules.LowShield LOW_SHIELD;
    public static RenderModules.NoHurtCam NO_HURT_CAM;
    public static net.slimeclient.module.impl.HitColorModule HIT_COLOR;
    public static net.slimeclient.module.impl.ShulkerPreviewModule SHULKER_PREVIEW;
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
        NO_HURT_CAM = add(new RenderModules.NoHurtCam());
        HIT_COLOR = add(new net.slimeclient.module.impl.HitColorModule());
        SHULKER_PREVIEW = add(new net.slimeclient.module.impl.ShulkerPreviewModule());
        HIDE_ARMOR = add(new RenderModules.HideArmor());
        OWN_NAMETAG = add(new RenderModules.OwnNametag());
        NAMETAG_LOGO = add(new RenderModules.NametagLogo());
        SLIME_MENU = add(new RenderModules.SlimeMenu());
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

    public static void renderHud(GuiGraphics ctx, boolean editing) {
        int sw = ctx.guiWidth(), sh = ctx.guiHeight();
        for (Module m : MODULES) {
            if (m instanceof HudModule h && h.isEnabled()) h.render(ctx, sw, sh, editing);
        }
    }
}
