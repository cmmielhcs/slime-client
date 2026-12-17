package net.slimeclient.gui;

import net.minecraft.client.gui.screen.Screen;
import net.slimeclient.config.ConfigManager;
import net.slimeclient.module.HudModule;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.util.Draw;

/** Drag the HUD elements where you want them, drag a corner to resize; Escape goes back to the Slime menu. */
public class HudEditorScreen extends Screen {
    private final Screen parent;
    private HudModule dragging;
    private float offX, offY;
    private static final float HANDLE = 4;
    private HudModule resizing;
    private float anchorX, anchorY;
    private boolean growLeft, growUp;

    public HudEditorScreen(Screen parent) {
        this.parent = parent;
    }

    @Override
    public boolean shouldPauseGame() {
        return false;
    }

    @Override
    public void render(int mx, int my, float delta) {
        fillGradient(0, 0, width, height, 0x60000000, 0x90000000);
        for (int x = 0; x < width; x += 20) Draw.rect(x, 0, 1, height, 0x10FFFFFF);
        for (int y = 0; y < height; y += 20) Draw.rect(0, y, width, 1, 0x10FFFFFF);
        Draw.centered("Drag to move • Drag a corner to resize • Esc to go back", width / 2f, 8, Draw.SUBTEXT, 1, true);
        if (dragging != null) {
            float w = dragging.width() * dragging.scale.f(), h = dragging.height() * dragging.scale.f();
            dragging.x = Math.max(0, Math.min(1, (mx - offX + w / 2) / width));
            dragging.y = Math.max(0, Math.min(1, (my - offY + h / 2) / height));
        }
        if (resizing != null) resize(mx, my);
        for (HudModule m : ModuleManager.huds()) {
            if (!m.isEnabled()) continue;
            m.render(width, height, true);
            float x = m.left(width), y = m.top(height), w = m.width() * m.scale.f(), h = m.height() * m.scale.f();
            boolean hov = Draw.hovered(mx, my, x, y, w, h) || m == dragging;
            Draw.outline(x - 1, y - 1, w + 2, h + 2, hov ? Draw.ACCENT : Draw.alpha(Draw.ACCENT, 0.35f));
            for (float cx : new float[]{x - 1, x + w + 1}) {
                for (float cy : new float[]{y - 1, y + h + 1}) Draw.rect(cx - 2, cy - 2, 4, 4, hov ? Draw.ACCENT : 0xB0FFFFFF);
            }
        }
    }

    private boolean startResize(int mx, int my) {
        java.util.List<HudModule> list = ModuleManager.huds();
        for (int i = list.size() - 1; i >= 0; i--) {
            HudModule m = list.get(i);
            if (!m.isEnabled()) continue;
            float x = m.left(width), y = m.top(height), w = m.width() * m.scale.f(), h = m.height() * m.scale.f();
            for (float cx : new float[]{x - 1, x + w + 1}) {
                for (float cy : new float[]{y - 1, y + h + 1}) {
                    if (Math.abs(mx - cx) > HANDLE || Math.abs(my - cy) > HANDLE) continue;
                    growLeft = cx < x;
                    growUp = cy < y;
                    anchorX = growLeft ? x + w : x;
                    anchorY = growUp ? y + h : y;
                    resizing = m;
                    return true;
                }
            }
        }
        return false;
    }

    /** The element grows toward the mouse; the opposite corner stays where it is. */
    private void resize(int mx, int my) {
        float w = resizing.width(), h = resizing.height();
        double fit = Math.max(Math.abs(mx - anchorX) / w, Math.abs(my - anchorY) / h);
        resizing.scale.set(Math.max(0.5, Math.min(2.0, fit)));
        float nw = w * resizing.scale.f(), nh = h * resizing.scale.f();
        resizing.x = ((growLeft ? anchorX - nw : anchorX) + nw / 2) / width;
        resizing.y = ((growUp ? anchorY - nh : anchorY) + nh / 2) / height;
    }

    @Override
    protected void mouseClicked(int mx, int my, int button) {
        if (startResize(mx, my)) return;
        java.util.List<HudModule> list = ModuleManager.huds();        for (int i = list.size() - 1; i >= 0; i--) {
            HudModule m = list.get(i);
            if (!m.isEnabled()) continue;
            float x = m.left(width), y = m.top(height);
            if (Draw.hovered(mx, my, x, y, m.width() * m.scale.f(), m.height() * m.scale.f())) {
                dragging = m;
                offX = mx - x;
                offY = my - y;
                return;
            }
        }
    }

    @Override
    protected void mouseReleased(int mx, int my, int button) {
        if (dragging != null || resizing != null) ConfigManager.save();
        dragging = null;
        resizing = null;
    }

    @Override
    protected void keyPressed(char c, int key) {
        if (key == 1) {
            ConfigManager.save();
            client.setScreen(parent);
            return;
        }
        super.keyPressed(c, key);
    }
}
