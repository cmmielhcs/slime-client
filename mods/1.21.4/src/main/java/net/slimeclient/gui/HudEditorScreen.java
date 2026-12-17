package net.slimeclient.gui;

import net.slimeclient.compat.InputEvents.CharacterEvent;
import net.slimeclient.compat.InputEvents.KeyEvent;
import net.slimeclient.compat.InputEvents.MouseButtonEvent;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.slimeclient.config.ConfigManager;
import net.slimeclient.module.HudModule;
import net.slimeclient.module.Module;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.util.Anim;
import net.slimeclient.util.Render2D;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

import static net.slimeclient.util.Render2D.*;

/** Drag HUD elements around; drag a corner or scroll to resize. Elements snap to the screen centre and edges. */
public class HudEditorScreen extends Screen {
    private static final float SNAP = 4, MARGIN = 3, HANDLE = 4;
    private final Anim open = new Anim(0, 10);
    private final Anim guideX = new Anim(0, 20), guideY = new Anim(0, 20);
    private HudModule dragging;
    private float offX, offY;
    private boolean snapX, snapY;
    private HudModule resizing;
    private float anchorX, anchorY;
    private boolean growLeft, growUp;

    public HudEditorScreen() {
        super(Component.literal("Edit HUD Layout"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private List<HudModule> huds() {
        List<HudModule> out = new ArrayList<>();
        for (Module m : ModuleManager.MODULES) if (m instanceof HudModule h && h.isEnabled()) out.add(h);
        return out;
    }

    /** The corner of an element under the mouse (resizing handle); also remembers which one it is. */
    private HudModule cornerAt(double mx, double my) {
        List<HudModule> list = huds();
        for (int i = list.size() - 1; i >= 0; i--) {
            HudModule h = list.get(i);
            float s = h.scale.f(), x = h.screenX(width) - 2, y = h.screenY(height) - 2, r = x + h.width() * s + 4, b = y + h.height() * s + 4;
            for (float cx : new float[]{x, r}) {
                for (float cy : new float[]{y, b}) {
                    if (Math.abs(mx - cx) > HANDLE || Math.abs(my - cy) > HANDLE) continue;
                    growLeft = cx == x;
                    growUp = cy == y;
                    return h;
                }
            }
        }
        return null;
    }

    private boolean startResize(double mx, double my) {
        resizing = cornerAt(mx, my);
        if (resizing == null) return false;
        float s = resizing.scale.f(), x = resizing.screenX(width), y = resizing.screenY(height);
        anchorX = growLeft ? x + resizing.width() * s : x;
        anchorY = growUp ? y + resizing.height() * s : y;
        return true;
    }

    /** The element grows toward the mouse; the opposite corner stays where it is. */
    private void resize(double mx, double my) {
        float w = resizing.width(), h = resizing.height();
        double fit = Math.max(Math.abs(mx - anchorX) / w, Math.abs(my - anchorY) / h);
        resizing.scale.set(Math.max(0.5, Math.min(2.0, Math.round(fit * 20) / 20.0)));
        float s = resizing.scale.f();
        resizing.rx = (growLeft ? anchorX - w * s : anchorX) / width;
        resizing.ry = (growUp ? anchorY - h * s : anchorY) / height;
    }

    private HudModule at(double mx, double my) {        List<HudModule> list = huds();
        for (int i = list.size() - 1; i >= 0; i--) {
            HudModule h = list.get(i);
            float s = h.scale.f();
            if (hovered(mx, my, h.screenX(width), h.screenY(height), h.width() * s, h.height() * s)) return h;
        }
        return null;
    }

    @Override
    public void renderBackground(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
        float a = open.value;
        ctx.fill(0, 0, width, height, alpha(0x70050806, a));
        for (int x = 0; x < width; x += 20) ctx.fill(x, 0, x + 1, height, alpha(0x10FFFFFF, a));
        for (int y = 0; y < height; y += 20) ctx.fill(0, y, width, y + 1, alpha(0x10FFFFFF, a));
    }

    @Override
    public void render(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
        // 1.21.4 / 1.21.5 don't draw the screen background on their own
        renderBackground(ctx, mouseX, mouseY, delta);
        float a = open.to(1);
        // background: drawn by Screen.renderWithTooltipAndSubtitles

        float gx = guideX.to(dragging != null && snapX ? 1 : 0), gy = guideY.to(dragging != null && snapY ? 1 : 0);
        if (gx > 0.01f) ctx.fill(width / 2, 0, width / 2 + 1, height, alpha(ACCENT, gx * 0.8f));
        if (gy > 0.01f) ctx.fill(0, height / 2, width, height / 2 + 1, alpha(ACCENT, gy * 0.8f));

        HudModule corner = dragging == null && resizing == null ? cornerAt(mouseX, mouseY) : null;
        HudModule hover = resizing != null ? resizing : dragging != null ? dragging : corner != null ? corner : at(mouseX, mouseY);
        List<HudModule> list = huds();
        for (HudModule h : list) {
            h.render(ctx, width, height, true);
            float s = h.scale.f(), x = h.screenX(width), y = h.screenY(height), w = h.width() * s, hh = h.height() * s;
            float hv = h.hoverAnim.to(h == hover ? 1 : 0);
            roundOutline(ctx, x - 2, y - 2, w + 4, hh + 4, 4, 1, alpha(lerpColor(0x50FFFFFF, ACCENT, hv), a));
            for (float cx : new float[]{x - 2, x + w + 2}) {
                for (float cy : new float[]{y - 2, y + hh + 2}) roundRect(ctx, cx - 2, cy - 2, 4, 4, 1.5f, alpha(lerpColor(0xB0FFFFFF, ACCENT, hv), a));
            }
            if (hv > 0.02f) {
                String label = h.name + "  " + Math.round(s * 100) + "%";
                float lw = width(label) * 0.7f + 8;
                float ly = y - 14 < 2 ? y + hh + 4 : y - 14;
                roundRect(ctx, x - 2, ly, lw, 10, 3, alpha(0xE0101512, a * hv));
                text(ctx, label, x + 2, ly + 2.5f, textAlpha(ACCENT, a * hv), 0.7f, false);
            }
        }

        String hint = list.isEmpty() ? "Enable a HUD module first (Right Shift → HUD)"
                : "Drag to move   •   Drag a corner or scroll to resize   •   Esc to go back";
        float hw = width(hint) * 0.8f + 20;
        float hy = 8 - (1 - Anim.easeOutCubic(a)) * 20;
        roundRect(ctx, width / 2f - hw / 2, hy, hw, 16, 8, alpha(0xE0101512, a));
        roundOutline(ctx, width / 2f - hw / 2, hy, hw, 16, 8, 1, alpha(0x55000000 | (Render2D.ACCENT & 0xFFFFFF), a));
        centeredText(ctx, hint, width / 2f, hy + 4.5f, textAlpha(Render2D.TEXT, a), 0.8f, false);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        return slime$mouseClicked(new MouseButtonEvent(mouseX, mouseY, button), false);
    }

    private boolean slime$mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mouseX = event.x(), mouseY = event.y();
        int button = event.button();
        if (startResize(mouseX, mouseY)) return true;
        dragging = at(mouseX, mouseY);
        if (dragging != null) {
            offX = (float) mouseX - dragging.screenX(width);
            offY = (float) mouseY - dragging.screenY(height);
            return true;
        }
        return super.mouseClicked(event.x(), event.y(), event.button());
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        return slime$mouseDragged(new MouseButtonEvent(mouseX, mouseY, button), dx, dy);
    }

    private boolean slime$mouseDragged(MouseButtonEvent event, double dx, double dy) {
        double mouseX = event.x(), mouseY = event.y();
        if (resizing != null) {
            resize(mouseX, mouseY);
            return true;
        }
        if (dragging == null) return super.mouseDragged(event.x(), event.y(), event.button(), dx, dy);
        float s = dragging.scale.f(), w = dragging.width() * s, h = dragging.height() * s;
        float x = (float) mouseX - offX, y = (float) mouseY - offY;
        snapX = Math.abs(x + w / 2 - width / 2f) < SNAP;
        snapY = Math.abs(y + h / 2 - height / 2f) < SNAP;
        if (snapX) x = width / 2f - w / 2;
        if (snapY) y = height / 2f - h / 2;
        if (Math.abs(x - MARGIN) < SNAP) x = MARGIN;
        if (Math.abs(x + w - (width - MARGIN)) < SNAP) x = width - MARGIN - w;
        if (Math.abs(y - MARGIN) < SNAP) y = MARGIN;
        if (Math.abs(y + h - (height - MARGIN)) < SNAP) y = height - MARGIN - h;
        x = Math.max(0, Math.min(width - w, x));
        y = Math.max(0, Math.min(height - h, y));
        dragging.rx = x / width;
        dragging.ry = y / height;
        return true;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        return slime$mouseReleased(new MouseButtonEvent(mouseX, mouseY, button));
    }

    private boolean slime$mouseReleased(MouseButtonEvent event) {
        double mouseX = event.x(), mouseY = event.y();
        dragging = null;
        resizing = null;
        snapX = snapY = false;
        return super.mouseReleased(event.x(), event.y(), event.button());
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        HudModule h = at(mouseX, mouseY);
        if (h != null) h.scale.set(Math.max(0.5, Math.min(2.0, Math.round((h.scale.get() + (vertical > 0 ? 0.1 : -0.1)) * 10) / 10.0)));
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scancode, int modifiers) {
        return slime$keyPressed(new KeyEvent(key, scancode, modifiers));
    }

    private boolean slime$keyPressed(KeyEvent event) {
        int keyCode = event.key(), modifiers = event.modifiers();
        if (keyCode == GLFW.GLFW_KEY_RIGHT_SHIFT) {
            onClose();
            return true;
        }
        return super.keyPressed(event.key(), event.scancode(), event.modifiers());
    }

    @Override
    public void onClose() {
        ConfigManager.save();
        if (minecraft != null) minecraft.setScreen(new ClickGuiScreen());
    }
}
