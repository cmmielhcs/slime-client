package net.slimeclient.module.impl;

import net.slimeclient.SlimeClient;
import net.slimeclient.module.Module;
import net.slimeclient.module.setting.Setting;

import java.lang.reflect.Method;

/**
 * Far Render: a view distance far past the normal limit for little FPS cost. Distant Horizons (installed by the
 * launcher's Far Render setting) draws far chunks as simplified models; this module turns it on and off and sets
 * its distance through Distant Horizons' public API. Without Distant Horizons it does nothing (and says so).
 */
public final class FarRenderModule extends Module {
    public final Setting.Number distance = add(new Setting.Number("Far Distance", 128, 32, 512, 16, " chunks"));

    private int applied = -1;
    private Boolean appliedOn;
    private boolean warned;

    public FarRenderModule() {
        super("Far Render", "See hundreds of chunks far with little FPS cost (needs Far Render on in the launcher's settings, which installs Distant Horizons).",
                Category.RENDER, true);
    }

    /** True when Distant Horizons is installed. */
    public static boolean available() {
        return net.slimeclient.platform.Platform.isModLoaded("distanthorizons");
    }

    @Override
    public void onTick() {
        apply(true);
    }

    @Override
    public void onDisable() {
        apply(false);
    }

    /** Pushes the module state to Distant Horizons whenever it changed. */
    private void apply(boolean on) {
        if (!available()) return;
        int d = (int) Math.round(distance.get());
        if (d == applied && Boolean.valueOf(on).equals(appliedOn)) return;
        try {
            Class<?> api = Class.forName("com.seibel.distanthorizons.api.DhApi$Delayed");
            Object configs = api.getField("configs").get(null);
            if (configs == null) return; // not set up yet: try again next tick
            Object graphics = configs.getClass().getMethod("graphics").invoke(configs);
            set(graphics, "renderingEnabled", on);
            if (on) set(graphics, "chunkRenderDistance", d);
            applied = d;
            appliedOn = on;
        } catch (Throwable e) {
            if (!warned) SlimeClient.LOG.warn("Far Render: could not talk to Distant Horizons", e);
            warned = true;
            applied = d;
            appliedOn = on;
        }
    }

    private static void set(Object config, String name, Object value) throws Exception {
        Method get = config.getClass().getMethod(name);
        get.setAccessible(true);
        Object v = get.invoke(config);
        for (Method m : v.getClass().getMethods()) {
            if (m.getName().equals("setValue") && m.getParameterCount() == 1) {
                m.setAccessible(true);
                m.invoke(v, value);
                return;
            }
        }
    }
}
