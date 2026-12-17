package net.slimeclient.module;

import net.slimeclient.module.impl.Huds;
import net.slimeclient.module.impl.Mods;

import java.util.ArrayList;
import java.util.List;

/** Every module of the 1.8.9 client (the ones that work on this version). */
public final class ModuleManager {
    private ModuleManager() {}

    public static final List<Module> MODULES = new ArrayList<Module>();

    public static Mods.ToggleSprint TOGGLE_SPRINT;
    public static Mods.Zoom ZOOM;
    public static Mods.Fullbright FULLBRIGHT;
    public static Mods.TimeChanger TIME_CHANGER;
    public static Mods.ClearWeather CLEAR_WEATHER;
    public static Mods.NoHurtCam NO_HURT_CAM;
    public static Mods.HitColor HIT_COLOR;
    public static Mods.LowFire LOW_FIRE;
    public static Mods.Crosshair CROSSHAIR;
    public static Mods.Theme THEME;
    public static Huds.Reach REACH;
    public static Huds.Combo COMBO;

    private static <M extends Module> M add(M m) {
        MODULES.add(m);
        return m;
    }

    public static void init() {
        THEME = add(new Mods.Theme());
        ZOOM = add(new Mods.Zoom());
        FULLBRIGHT = add(new Mods.Fullbright());
        CROSSHAIR = add(new Mods.Crosshair());
        TIME_CHANGER = add(new Mods.TimeChanger());
        CLEAR_WEATHER = add(new Mods.ClearWeather());
        NO_HURT_CAM = add(new Mods.NoHurtCam());
        HIT_COLOR = add(new Mods.HitColor());
        LOW_FIRE = add(new Mods.LowFire());
        TOGGLE_SPRINT = add(new Mods.ToggleSprint());
        add(new Huds.Fps());
        add(new Huds.Cps());
        add(new Huds.Keystrokes());
        add(new Huds.Ping());
        add(new Huds.Coordinates());
        add(new Huds.Clock());
        add(new Huds.ArmorStatus());
        add(new Huds.Potions());
        add(new Huds.Direction());
        add(new Huds.Speed());
        add(new Huds.Memory());
        add(new Huds.ServerAddress());
        REACH = add(new Huds.Reach());
        COMBO = add(new Huds.Combo());
    }

    public static List<HudModule> huds() {
        List<HudModule> out = new ArrayList<HudModule>();
        for (Module m : MODULES) if (m instanceof HudModule) out.add((HudModule) m);
        return out;
    }

    public static void tick() {
        for (Module m : MODULES) if (m.isEnabled()) m.onTick();
    }

    public static void frame() {
        for (Module m : MODULES) if (m.isEnabled()) m.onFrame();
    }
}
