package net.slimeclient.gui;

import net.minecraft.client.gui.screen.Screen;
import net.slimeclient.SlimeClient;
import net.slimeclient.config.ConfigManager;
import net.slimeclient.module.Module;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.module.Setting;
import net.slimeclient.util.Draw;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.List;

import static net.slimeclient.util.Draw.*;

/** The Slime menu (Right Shift): module cards by category, and each module's settings. */
public class ClickGuiScreen extends Screen {
    private static final String[] TABS = {"All Modules", "HUD", "Render", "Player"};
    private int tab;
    private Module settingsOf;
    private float scroll, scrollTarget, scrollMax;
    private long openedAt;
    private Setting.Num draggingNum;
    private Setting.Color draggingHue;
    private float dragX, dragW;

    private final List<Runnable> clicks = new ArrayList<Runnable>();
    private final List<float[]> areas = new ArrayList<float[]>();

    @Override
    public void init() {
        openedAt = System.currentTimeMillis();
    }

    @Override
    public boolean shouldPauseGame() {
        return false;
    }

    @Override
    public void removed() {
        ConfigManager.save();
    }

    private void hit(float x, float y, float w, float h, Runnable r) {
        areas.add(new float[]{x, y, w, h});
        clicks.add(r);
    }

    private List<Module> shown() {
        List<Module> out = new ArrayList<Module>();
        for (Module m : ModuleManager.MODULES) {
            if (tab == 0 || (tab == 1 && m.category == Module.Category.HUD) || (tab == 2 && m.category == Module.Category.RENDER)
                    || (tab == 3 && m.category == Module.Category.PLAYER)) out.add(m);
        }
        return out;
    }

    @Override
    public void render(int mx, int my, float delta) {
        clicks.clear();
        areas.clear();
        float open = Math.min(1, (System.currentTimeMillis() - openedAt) / 180f), e = 1 - (1 - open) * (1 - open) * (1 - open);
        fillGradient(0, 0, width, height, alpha(0xFF020403, 0.55f * e), alpha(0xFF020403, 0.75f * e));
        float pw = Math.min(width - 30, 470), ph = Math.min(height - 30, 290), px = (width - pw) / 2f, py = (height - ph) / 2f;
        GL11.glPushMatrix();
        float s = 0.94f + 0.06f * e;
        GL11.glTranslatef(width / 2f, height / 2f, 0);
        GL11.glScalef(s, s, 1);
        GL11.glTranslatef(-width / 2f, -height / 2f, 0);
        round(px, py, pw, ph, 8, PANEL);
        // sidebar
        float sw = 112;
        round(px, py, sw, ph, 8, SIDEBAR);
        rect(px + sw - 8, py, 8, ph, SIDEBAR);
        round(px + 12, py + 12, 18, 18, 4, ACCENT);
        rect(px + 16, py + 18, 3, 3, 0xFF0C100E);
        rect(px + 23, py + 18, 3, 3, 0xFF0C100E);
        rect(px + 18, py + 24, 6, 2, 0xFF0C100E);
        text("SLIME", px + 36, py + 13, ACCENT, 1.2f, true);
        text("Client " + SlimeClient.VERSION, px + 36, py + 25, SUBTEXT, 0.6f, false);
        text("MODULES", px + 12, py + 44, 0xFF55635A, 0.6f, false);
        for (int i = 0; i < TABS.length; i++) {
            final int k = i;
            float ty = py + 52 + i * 18;
            boolean sel = tab == i && settingsOf == null, hov = hovered(mx, my, px + 8, ty, sw - 16, 16);
            if (sel || hov) round(px + 8, ty, sw - 16, 16, 4, sel ? alpha(ACCENT, 0.16f) : CARD_HOVER);
            if (sel) rect(px + 8, ty + 4, 2, 8, ACCENT);
            text(TABS[i], px + 16, ty + 4, sel ? TEXT : SUBTEXT, 1, false);
            hit(px + 8, ty, sw - 16, 16, new Runnable() {
                public void run() {
                    tab = k;
                    settingsOf = null;
                    scrollTarget = 0;
                }
            });
        }
        float by = py + ph - 26;
        boolean bh = hovered(mx, my, px + 8, by, sw - 16, 18);
        round(px + 8, by, sw - 16, 18, 4, bh ? alpha(ACCENT, 0.22f) : CARD);
        outline(px + 8, by, sw - 16, 18, alpha(ACCENT, 0.45f));
        centered("Edit HUD Layout", px + sw / 2f, by + 5, TEXT, 1, false);
        hit(px + 8, by, sw - 16, 18, new Runnable() {
            public void run() {
                client.setScreen(new HudEditorScreen(ClickGuiScreen.this));
            }
        });

        float ax = px + sw + 12, aw = pw - sw - 24, top = py + 40, bottom = py + ph - 10;
        scroll += (scrollTarget - scroll) * 0.35f;
        if (settingsOf == null) drawModules(mx, my, ax, aw, py, top, bottom);
        else drawSettings(mx, my, ax, aw, py, top, bottom);
        GL11.glPopMatrix();
    }

    private void scissor(float x, float y, float w, float h) {
        net.minecraft.client.util.Window win = new net.minecraft.client.util.Window(client);
        int f = win.getScaleFactor();
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor((int) (x * f), (int) (client.height - (y + h) * f), (int) (w * f), (int) (h * f));
    }

    private void drawModules(int mx, int my, float ax, float aw, float py, float top, float bottom) {
        text(TABS[tab], ax, py + 14, TEXT, 1.4f, true);
        List<Module> list = shown();
        int cols = aw > 300 ? 2 : 1;
        float gap = 6, cw = (aw - gap * (cols - 1)) / cols, ch = 38;
        int rows = (list.size() + cols - 1) / cols;
        scrollMax = Math.max(0, rows * (ch + gap) - (bottom - top));
        scrollTarget = Math.max(0, Math.min(scrollMax, scrollTarget));
        scissor(ax - 2, top - 2, aw + 4, bottom - top + 4);
        for (int i = 0; i < list.size(); i++) {
            final Module m = list.get(i);
            float cx = ax + (i % cols) * (cw + gap), cy = top + (i / cols) * (ch + gap) - scroll;
            if (cy + ch < top || cy > bottom) continue;
            boolean hov = hovered(mx, my, cx, cy, cw, ch) && my >= top && my < bottom;
            m.anim += ((m.isEnabled() ? 1 : 0) - m.anim) * 0.3f;
            round(cx, cy, cw, ch, 5, hov ? CARD_HOVER : CARD);
            if (m.isEnabled()) rect(cx, cy + 8, 2, ch - 16, ACCENT);
            text(m.name, cx + 9, cy + 7, TEXT, 1, false);
            String desc = client.textRenderer.trimToWidth(m.description, (int) ((cw - 50) / 0.7f));
            text(desc, cx + 9, cy + 21, SUBTEXT, 0.7f, false);
            toggle(cx + cw - 28, cy + 8, m.anim);
            if (!m.settings.isEmpty()) text("Settings ›", cx + cw - 46, cy + 25, alpha(ACCENT, hov ? 1 : 0.6f), 0.7f, false);
            if (my >= top && my < bottom) {
                // the card opens the settings; its switch (added after, so it wins) toggles
                hit(cx, cy, cw, ch, new Runnable() {
                    public void run() {
                        if (m.settings.isEmpty()) m.toggle();
                        else {
                            settingsOf = m;
                            scrollTarget = 0;
                            scroll = 0;
                        }
                    }
                });
                hit(cx + cw - 32, cy, 32, 22, new Runnable() {
                    public void run() {
                        m.toggle();
                    }
                });
            }
        }
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        if (scrollMax > 0) {
            float track = bottom - top, bar = Math.max(20, track * track / (track + scrollMax));
            round(ax + aw + 3, top + (track - bar) * (scroll / scrollMax), 3, bar, 1, alpha(TEXT, 0.25f));
        }
    }

    private void drawSettings(int mx, int my, float ax, float aw, float py, float top, float bottom) {
        final Module m = settingsOf;
        boolean bh = hovered(mx, my, ax, py + 10, 40, 12);
        text("‹ Back", ax, py + 12, bh ? ACCENT : SUBTEXT, 1, false);
        hit(ax, py + 10, 40, 12, new Runnable() {
            public void run() {
                settingsOf = null;
                scrollTarget = 0;
            }
        });
        text(m.name, ax + 46, py + 10, TEXT, 1.3f, true);
        String desc = client.textRenderer.trimToWidth(m.description, (int) ((aw - 46) / 0.7f));
        text(desc, ax + 46, py + 24, SUBTEXT, 0.7f, false);
        float y = top - scroll, rh = 24;
        scrollMax = Math.max(0, (m.settings.size() + 1) * (rh + 4) - (bottom - top));
        scrollTarget = Math.max(0, Math.min(scrollMax, scrollTarget));
        scissor(ax - 2, top - 2, aw + 4, bottom - top + 4);
        // the on / off row
        round(ax, y, aw, rh, 5, CARD);
        text("Enabled", ax + 9, y + 8, TEXT, 1, false);
        m.anim += ((m.isEnabled() ? 1 : 0) - m.anim) * 0.3f;
        toggle(ax + aw - 28, y + 7, m.anim);
        hit(ax, y, aw, rh, new Runnable() {
            public void run() {
                m.toggle();
            }
        });
        y += rh + 4;
        for (final Setting<?> st : m.settings) {
            round(ax, y, aw, rh, 5, CARD);
            text(st.name, ax + 9, y + 8, TEXT, 1, false);
            float cx = ax + aw * 0.45f, cw = aw * 0.55f - 10;
            if (st instanceof Setting.Bool) {
                final Setting.Bool b = (Setting.Bool) st;
                b.anim += ((b.on() ? 1 : 0) - b.anim) * 0.3f;
                toggle(ax + aw - 28, y + 7, b.anim);
                hit(ax, y, aw, rh, new Runnable() {
                    public void run() {
                        b.set(!b.on());
                    }
                });
            } else if (st instanceof Setting.Num) {
                final Setting.Num n = (Setting.Num) st;
                final float sx = cx, sw = cw - 40;
                float f = (float) ((n.get() - n.min) / (n.max - n.min));
                round(sx, y + 10, sw, 4, 2, 0xFF2A332D);
                round(sx, y + 10, sw * f, 4, 2, ACCENT);
                round(sx + sw * f - 4, y + 8, 8, 8, 4, 0xFFFFFFFF);
                text(n.text(), sx + sw + 6, y + 8, ACCENT, 1, false);
                hit(sx - 4, y, sw + 8, rh, new Runnable() {
                    public void run() {
                        draggingNum = n;
                        dragX = sx;
                        dragW = sw;
                    }
                });
            } else if (st instanceof Setting.Choice) {
                final Setting.Choice c = (Setting.Choice) st;
                round(cx, y + 4, cw, 16, 4, 0xFF0F1411);
                centered(c.get(), cx + cw / 2f, y + 8, TEXT, 1, false);
                text("‹", cx + 5, y + 8, ACCENT, 1, false);
                text("›", cx + cw - 9, y + 8, ACCENT, 1, false);
                final float half = cx + cw / 2f;
                hit(cx, y, cw / 2f, rh, new Runnable() {
                    public void run() {
                        c.next(-1);
                    }
                });
                hit(half, y, cw / 2f, rh, new Runnable() {
                    public void run() {
                        c.next(1);
                    }
                });
            } else if (st instanceof Setting.Color) {
                final Setting.Color c = (Setting.Color) st;
                final float sx = cx, sw = cw - 54;
                for (int i = 0; i < sw; i++) rect(sx + i, y + 9, 1, 6, 0xFF000000 | java.awt.Color.HSBtoRGB(i / sw, 0.7f, 1f));
                float hx = sx + sw * c.hue();
                round(hx - 2, y + 7, 4, 10, 1, 0xFFFFFFFF);
                round(sx + sw + 6, y + 6, 12, 12, 3, c.argb());
                text("RGB", sx + sw + 24, y + 8, c.rainbow ? ACCENT : SUBTEXT, 1, false);
                hit(sx - 2, y, sw + 4, rh, new Runnable() {
                    public void run() {
                        draggingHue = c;
                        c.rainbow = false;
                        dragX = sx;
                        dragW = sw;
                    }
                });
                hit(sx + sw + 22, y, 30, rh, new Runnable() {
                    public void run() {
                        c.rainbow = !c.rainbow;
                    }
                });
            }
            y += rh + 4;
        }
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        updateDrag(mx);
    }

    private void updateDrag(int mx) {
        float f = Math.max(0, Math.min(1, (mx - dragX) / Math.max(1, dragW)));
        if (draggingNum != null) draggingNum.set(draggingNum.min + f * (draggingNum.max - draggingNum.min));
        if (draggingHue != null) draggingHue.setHue(f);
    }

    /** The open animation scales about the centre: mouse positions go back through it. */
    private int[] unscale(int mx, int my) {
        float open = Math.min(1, (System.currentTimeMillis() - openedAt) / 180f), e = 1 - (1 - open) * (1 - open) * (1 - open);
        float s = 0.94f + 0.06f * e;
        return new int[]{Math.round((mx - width / 2f) / s + width / 2f), Math.round((my - height / 2f) / s + height / 2f)};
    }

    @Override
    protected void mouseClicked(int mx, int my, int button) {
        int[] p = unscale(mx, my);
        // the last area drawn is on top
        for (int i = areas.size() - 1; i >= 0; i--) {
            float[] a = areas.get(i);
            if (hovered(p[0], p[1], a[0], a[1], a[2], a[3])) {
                clicks.get(i).run();
                updateDrag(p[0]);
                return;
            }
        }
    }

    @Override
    protected void mouseReleased(int mx, int my, int button) {
        if (draggingNum != null || draggingHue != null) ConfigManager.save();
        draggingNum = null;
        draggingHue = null;
    }

    @Override
    public void handleMouse() {
        super.handleMouse();
        int d = Mouse.getEventDWheel();
        if (d != 0) scrollTarget = Math.max(0, Math.min(scrollMax, scrollTarget - Math.signum(d) * 30));
    }
}
