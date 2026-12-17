package net.slimeclient.module;

import net.minecraft.client.MinecraftClient;

import java.util.ArrayList;
import java.util.List;

/** A Slime Client module: on/off, settings, and hooks the mixins call. */
public abstract class Module {
    public enum Category { HUD, RENDER, PLAYER }

    protected static final MinecraftClient mc = MinecraftClient.getInstance();

    public final String name, description;
    public final Category category;
    public final List<Setting<?>> settings = new ArrayList<Setting<?>>();
    private boolean enabled;
    public float anim;

    protected Module(String name, String description, Category category, boolean enabled) {
        this.name = name;
        this.description = description;
        this.category = category;
        this.enabled = enabled;
    }

    protected <S extends Setting<?>> S add(S s) {
        settings.add(s);
        return s;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean on) {
        if (on == enabled) return;
        enabled = on;
        if (on) onEnable();
        else onDisable();
    }

    public void toggle() {
        setEnabled(!enabled);
    }

    public void onEnable() {}

    public void onDisable() {}

    /** Every client tick while enabled. */
    public void onTick() {}

    /** Every frame while enabled, before the HUD is drawn. */
    public void onFrame() {}
}
