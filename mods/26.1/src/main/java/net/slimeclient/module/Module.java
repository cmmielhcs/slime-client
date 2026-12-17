package net.slimeclient.module;

import net.minecraft.client.Minecraft;
import net.slimeclient.module.setting.Setting;
import net.slimeclient.util.Anim;

import java.util.ArrayList;
import java.util.List;

public abstract class Module {
    public enum Category {
        HUD("HUD"), RENDER("Render"), PLAYER("Player");

        public final String label;

        Category(String label) {
            this.label = label;
        }
    }

    protected static final Minecraft mc = Minecraft.getInstance();

    public final String name;
    public final String description;
    public final Category category;
    public final List<Setting<?>> settings = new ArrayList<>();
    public final Anim toggleAnim = new Anim(0, 14);
    public final Anim hoverAnim = new Anim(0, 18);
    private boolean enabled;

    protected Module(String name, String description, Category category, boolean enabledByDefault) {
        this.name = name;
        this.description = description;
        this.category = category;
        this.enabled = enabledByDefault;
        this.toggleAnim.snap(enabledByDefault ? 1 : 0);
    }

    protected <S extends Setting<?>> S add(S setting) {
        settings.add(setting);
        return setting;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        if (this.enabled == enabled) return;
        this.enabled = enabled;
        if (enabled) onEnable();
        else onDisable();
    }

    public void toggle() {
        setEnabled(!enabled);
        net.slimeclient.util.UiSound.play(enabled ? net.slimeclient.util.UiSound.Kind.ON : net.slimeclient.util.UiSound.Kind.OFF);
    }

    /** Used by the config loader so enable hooks run only once the game is ready. */
    public void setEnabledSilently(boolean enabled) {
        this.enabled = enabled;
        this.toggleAnim.snap(enabled ? 1 : 0);
    }

    /** The preview goes over the settings at their full width, instead of beside them. */
    public boolean widePreview() {
        return false;
    }

    /** Modules with a visual result show a live preview next to their settings. */
    public boolean hasPreview() {
        return false;
    }

    /** Draws the live preview inside the given box (GUI coordinates). */
    public void drawPreview(net.minecraft.client.gui.GuiGraphicsExtractor ctx, float x, float y, float w, float h, float alpha) {}

    public void onEnable() {}

    public void onDisable() {}

    public void onTick() {}
}
