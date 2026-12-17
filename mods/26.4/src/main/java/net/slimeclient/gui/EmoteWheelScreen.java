package net.slimeclient.gui;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.slimeclient.SlimeClient;
import net.slimeclient.emote.Emote;
import net.slimeclient.emote.EmoteSlots;
import net.slimeclient.emote.Emotes;
import net.slimeclient.util.Anim;
import net.slimeclient.util.UiSound;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

import java.util.ArrayList;
import java.util.List;

import static net.slimeclient.util.Render2D.*;

/**
 * The emote wheel (the emote key, B): eight slots on a ring around the middle of the screen, in the Client Theme's
 * colours. They start empty: the + on a slot picks one of the emotes you own for it, a right-click on a filled slot
 * changes it. Point at a slot – with the mouse, in any direction – and click it, or hold the key, point and let go. The
 * middle stops a running emote.
 * Made from tools/emote-wheel/EmoteWheelScreen.java.tpl for every Minecraft version.
 */
public final class EmoteWheelScreen extends Screen {
    private static final int THUMB_W = 224, THUMB_H = 126, N = EmoteSlots.COUNT;
    private final Anim open = new Anim(0, 9);
    private final Anim[] hover = new Anim[N];
    private final Anim centerHover = new Anim(0, 14);
    private final Anim pointer = new Anim(0, 18);
    private final Anim pickerOpen = new Anim(0, 12);
    private final int keyCode;
    private final long openedAt = System.currentTimeMillis();
    /** -1 none, -2 the middle, otherwise the slot pointed at. */
    private int hovered = -1;
    private boolean closing;
    private int picked = -1;
    private long pickedAt;
    /** The slot whose emote is being chosen, or -1 (the wheel). */
    private int editing = -1;
    private List<Emote> choices = List.of();
    private final List<Anim> choiceHover = new ArrayList<>();
    private float pickScroll, pickScrollTarget, pickMax;
    /** Where the picker's tiles and buttons were drawn: x y w h and what they do (index into choices, -1 remove, -2 back). */
    private final List<float[]> pickHits = new ArrayList<>();

    /** {@code keyCode}: the emote key (GLFW), so letting it go after holding it picks what is pointed at. */
    public EmoteWheelScreen(int keyCode) {
        super(Component.literal("Emotes"));
        this.keyCode = keyCode;
        for (int i = 0; i < N; i++) hover[i] = new Anim(0, 16);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private float cx() {
        return width / 2f;
    }

    private float cy() {
        return height / 2f;
    }

    private float radius() {
        return Math.max(78, Math.min(118, Math.min(width, height) * 0.3f));
    }

    /** What the mouse points at: the middle, a slot by direction, or nothing (too close to tell). */
    private int aim(double mx, double my) {
        double dx = mx - cx(), dy = my - cy(), d = Math.sqrt(dx * dx + dy * dy);
        if (d < 26) return -2;
        double a = Math.atan2(dy, dx) + Math.PI / 2;
        if (a < 0) a += Math.PI * 2;
        return (int) Math.round(a / (Math.PI * 2 / N)) % N;
    }

    private static Identifier thumb(Emote e) {
        return Identifier.fromNamespaceAndPath(SlimeClient.MOD_ID, "textures/gui/emotes/emote_" + e.ordinal() + ".png");
    }

    private void draw(GuiGraphicsExtractor ctx, int mouseX, int mouseY) {
        float p = open.to(closing ? 0 : 1);
        if (closing && p < 0.04f) {
            finish();
            return;
        }
        float e = Anim.easeOutCubic(Math.min(1, p)), back = Anim.easeOutBack(Math.min(1, p));
        float a = Math.min(1, p * 1.4f);
        float pk = pickerOpen.to(editing >= 0 && !closing ? 1 : 0);
        float wa = a * (1 - pk * 0.85f);
        // the screen dims, darker toward the middle of the wheel
        roundRect(ctx, 0, 0, width, height, 0, alpha(0x66000000, a));
        float cx = cx(), cy = cy(), R = radius() * (0.55f + 0.45f * back);
        glow(ctx, cx - R - 30, cy - R - 30, (R + 30) * 2, (R + 30) * 2, R + 30, alpha(ACCENT, wa * 0.18f), 18);

        int now = closing || editing >= 0 ? hovered : aim(mouseX, mouseY);
        if (now != hovered && !closing && editing < 0) {
            hovered = now;
            if (now != -1 && p > 0.6f) UiSound.hover();
        }
        float slice = (float) (Math.PI * 2 / N);
        long t = System.currentTimeMillis();

        // the ring behind the cards
        for (int i = 0; i < 72; i++) {
            double ang = i * Math.PI * 2 / 72 - Math.PI / 2 + (t % 60000) / 60000.0 * Math.PI * 2 * 0.15;
            float rx = cx + (float) Math.cos(ang) * R, ry = cy + (float) Math.sin(ang) * R;
            roundRect(ctx, rx - 0.8f, ry - 0.8f, 1.6f, 1.6f, 0.8f, alpha(i % 6 == 0 ? ACCENT : 0x50FFFFFF, wa * 0.7f));
        }

        // the pointer: a line of dots from the middle toward what is aimed at
        float pv = pointer.to(hovered >= 0 && !closing && editing < 0 ? 1 : 0);
        if (hovered >= 0 && pv > 0.02f) {
            double ang = hovered * slice - Math.PI / 2;
            for (int k = 0; k < 7; k++) {
                float rr = 30 + k * (R - 58) / 6f;
                float x = cx + (float) Math.cos(ang) * rr, y = cy + (float) Math.sin(ang) * rr;
                float s = 1.4f + k * 0.25f;
                roundRect(ctx, x - s, y - s, s * 2, s * 2, s, alpha(ACCENT, wa * pv * (0.25f + k * 0.11f)));
            }
        }

        // the slots, flying out from the middle one after another
        float cw = Math.min(64, R * 0.62f), ch = cw * THUMB_H / THUMB_W;
        for (int i = 0; i < N; i++) {
            float stagger = Math.max(0, Math.min(1, (p * 1.25f - i * 0.03f)));
            float out = Anim.easeOutBack(stagger);
            boolean on = hovered == i && editing < 0 || editing == i;
            float h = hover[i].to(on ? 1 : 0);
            Emote em = EmoteSlots.get(i);
            boolean playing = em != null && Emotes.current() == em;
            double ang = i * slice - Math.PI / 2;
            float rr = R * out + h * 6;
            float x = cx + (float) Math.cos(ang) * rr, y = cy + (float) Math.sin(ang) * rr;
            float sc = 1 + 0.22f * h + (picked == i ? 0.25f * pulse(t - pickedAt) : 0);
            float w = cw * sc, hh = ch * sc;
            float ca = wa * Math.min(1, stagger * 1.6f);
            if (em == null) {
                // an empty slot: a soft card with a +
                if (on) glow(ctx, x - w / 2, y - hh / 2, w, hh, 7, alpha(ACCENT, ca * 0.5f * h), 7);
                roundRect(ctx, x - w / 2, y - hh / 2, w, hh, 6, alpha(lerpColor(0x90101412, 0xC0182420, h), ca));
                roundOutline(ctx, x - w / 2, y - hh / 2, w, hh, 6, 1, alpha(lerpColor(0x38FFFFFF, ACCENT, h), ca));
                float ps = 7 + 2 * h;
                int pc = lerpColor(0x90FFFFFF, ACCENT, h);
                roundRect(ctx, x - ps, y - 1, ps * 2, 2, 1, alpha(pc, ca));
                roundRect(ctx, x - 1, y - ps, 2, ps * 2, 1, alpha(pc, ca));
                continue;
            }
            boolean locked = !em.owned();
            if (on || playing) glow(ctx, x - w / 2, y - hh / 2, w, hh, 7, alpha(ACCENT, ca * (playing ? 0.55f : 0.75f * h)), 7);
            roundRect(ctx, x - w / 2 - 1.5f, y - hh / 2 - 1.5f, w + 3, hh + 3, 7, alpha(lerpColor(0xFF101412, ACCENT, h * 0.85f), ca));
            texture(ctx, thumb(em), x - w / 2, y - hh / 2, w, hh, 0, 0, THUMB_W, THUMB_H, THUMB_W, THUMB_H, ca * (locked ? 0.45f : 1));
            roundOutline(ctx, x - w / 2, y - hh / 2, w, hh, 6, 1, alpha(playing ? ACCENT : lerpColor(0x40FFFFFF, 0xFFFFFFFF, h), ca));
            if (locked) {
                float lx = x + w / 2 - 9, ly = y - hh / 2 + 3;
                roundRect(ctx, lx, ly + 2.5f, 6, 4.5f, 1, alpha(0xFFFFD34D, ca));
                roundOutline(ctx, lx + 1, ly, 4, 4, 2, 1, alpha(0xFFFFD34D, ca));
            }
            if (playing) roundRect(ctx, x - 2, y + hh / 2 + 3, 4, 4, 2, alpha(ACCENT, ca));
        }

        // the middle: what is pointed at, or stop / close
        float chv = centerHover.to(hovered == -2 && !closing && editing < 0 ? 1 : 0);
        float cr = 24 + 3 * chv;
        if (GLASS) glass(ctx, cx - cr, cy - cr, cr * 2, cr * 2, cr, wa, true);
        else roundRect(ctx, cx - cr, cy - cr, cr * 2, cr * 2, cr, alpha(0xE0101412, wa));
        roundOutline(ctx, cx - cr, cy - cr, cr * 2, cr * 2, cr, 1, alpha(lerpColor(0x50FFFFFF, ACCENT, chv), wa));
        Emote running = Emotes.current();
        if (hovered >= 0) {
            Emote em = EmoteSlots.get(hovered);
            if (em == null) {
                centeredText(ctx, "Empty", cx, cy - 6, textAlpha(0xFFFFFFFF, wa), 0.85f, true);
                centeredText(ctx, "Add emote", cx, cy + 4, textAlpha(ACCENT, wa), 0.65f, false);
            } else {
                String title = em.title;
                float ts = width(title) > 40 ? 0.7f : 0.85f;
                centeredText(ctx, title, cx, cy - 6, textAlpha(0xFFFFFFFF, wa), ts, true);
                String sub = !em.owned() ? "Locked" : running == em ? "Playing" : "Play";
                centeredText(ctx, sub, cx, cy + 4, textAlpha(!em.owned() ? 0xFFFFD34D : ACCENT, wa), 0.65f, false);
            }
        } else if (running != null) {
            centeredText(ctx, "Stop", cx, cy - 4, textAlpha(chv > 0.5f ? ACCENT : 0xFFFFFFFF, wa), 0.9f, true);
        } else {
            centeredText(ctx, "Emotes", cx, cy - 4, textAlpha(0xFFFFFFFF, wa), 0.85f, true);
        }
        // hint under the wheel
        centeredText(ctx, "Click: play  •  + : add an emote  •  Right-click: change  •  walk to stop", cx, cy + R + ch / 2 + 16,
                textAlpha(0xA0FFFFFF, wa * e), 0.6f, false);

        if (pk > 0.01f) drawPicker(ctx, mouseX, mouseY, a * pk, Anim.easeOutBack(Math.min(1, pk)));
    }

    // ------------------------------------------------------------------ the picker: the emotes you own, for one slot
    private void openPicker(int slot) {
        editing = slot;
        choices = new ArrayList<>();
        for (Emote em : Emote.values()) if (em.owned()) choices.add(em);
        choiceHover.clear();
        for (int i = 0; i < choices.size(); i++) choiceHover.add(new Anim(0, 16));
        pickScroll = pickScrollTarget = 0;
        UiSound.play(UiSound.Kind.CLICK);
    }

    /** Opens the picker for a slot (what the + and a right-click do). */
    public void edit(int slot) {
        if (slot >= 0 && slot < N) openPicker(slot);
    }

    private void closePicker() {
        editing = -1;
        UiSound.play(UiSound.Kind.BACK);
    }

    private void drawPicker(GuiGraphicsExtractor ctx, int mx, int my, float a, float pop) {
        pickHits.clear();
        int cols = Math.max(3, Math.min(5, (int) ((width - 40) / 76)));
        float tw = 66, th = tw * THUMB_H / THUMB_W, gap = 8, rowH = th + 16;
        float pw = cols * tw + (cols - 1) * gap + 24;
        float ph = Math.min(height - 30, 40 + 5 * rowH + 34);
        float px = cx() - pw / 2, py = cy() - ph / 2;
        float sc = 0.9f + 0.1f * pop;
        float x0 = cx() - pw * sc / 2, y0 = cy() - ph * sc / 2;
        if (GLASS) glass(ctx, x0, y0, pw * sc, ph * sc, 10, a, true);
        else roundRect(ctx, x0, y0, pw * sc, ph * sc, 10, alpha(0xF0101412, a));
        roundOutline(ctx, x0, y0, pw * sc, ph * sc, 10, 1, alpha(ACCENT, a * 0.8f));
        Emote cur = EmoteSlots.get(editing);
        centeredText(ctx, cur == null ? "Add an emote" : "Change " + cur.title, cx(), py + 10, textAlpha(0xFFFFFFFF, a), 0.95f, true);
        centeredText(ctx, "Slot " + (editing + 1) + "  •  the emotes you own", cx(), py + 22, textAlpha(0x90FFFFFF, a), 0.6f, false);

        float gx = px + 12, gTop = py + 36, gBottom = py + ph - 32;
        int rows = (choices.size() + cols - 1) / cols;
        pickMax = Math.max(0, rows * rowH - (gBottom - gTop));
        pickScrollTarget = Math.max(0, Math.min(pickMax, pickScrollTarget));
        pickScroll += (pickScrollTarget - pickScroll) * 0.35f;
        ctx.enableScissor((int) px, (int) gTop - 2, (int) (px + pw), (int) gBottom + 2);
        for (int i = 0; i < choices.size(); i++) {
            Emote em = choices.get(i);
            float x = gx + (i % cols) * (tw + gap), y = gTop + (i / cols) * rowH - pickScroll;
            boolean in = mx >= x && mx < x + tw && my >= y && my < y + th + 12 && my >= gTop && my <= gBottom;
            float h = choiceHover.get(i).to(in ? 1 : 0);
            boolean here = em == cur;
            if (in || here) glow(ctx, x, y, tw, th, 6, alpha(ACCENT, a * (here ? 0.5f : 0.6f * h)), 6);
            roundRect(ctx, x - 1, y - 1, tw + 2, th + 2, 6, alpha(lerpColor(0xFF101412, ACCENT, Math.max(h, here ? 0.6f : 0) * 0.85f), a));
            texture(ctx, thumb(em), x, y, tw, th, 0, 0, THUMB_W, THUMB_H, THUMB_W, THUMB_H, a);
            roundOutline(ctx, x, y, tw, th, 5, 1, alpha(lerpColor(0x40FFFFFF, 0xFFFFFFFF, h), a));
            String title = em.title;
            float ts = width(title) * 0.62f > tw ? 0.5f : 0.62f;
            centeredText(ctx, title, x + tw / 2, y + th + 3, textAlpha(here ? ACCENT : 0xFFFFFFFF, a), ts, false);
            if (y + th > gTop && y < gBottom) pickHits.add(new float[]{x, Math.max(gTop, y), tw, Math.min(gBottom, y + th + 12) - Math.max(gTop, y), i});
        }
        ctx.disableScissor();
        if (choices.isEmpty()) centeredText(ctx, "You don't own any emotes yet", cx(), (gTop + gBottom) / 2, textAlpha(0xC0FFFFFF, a), 0.75f, false);
        if (pickMax > 0) {
            float track = gBottom - gTop, bh = Math.max(16, track * track / (track + pickMax));
            roundRect(ctx, px + pw - 6, gTop + (track - bh) * (pickScroll / pickMax), 2.5f, bh, 1.25f, alpha(0x55FFFFFF, a));
        }
        // the buttons: remove (if the slot has one) and back
        float by = py + ph - 25, bw = 70;
        float[][] buttons = cur == null ? new float[][]{{cx() - bw / 2, -2}} : new float[][]{{cx() - bw - 4, -1}, {cx() + 4, -2}};
        for (float[] b : buttons) {
            boolean in = mx >= b[0] && mx < b[0] + bw && my >= by && my < by + 17;
            boolean remove = b[1] == -1;
            roundRect(ctx, b[0], by, bw, 17, 6, alpha(in ? (remove ? 0x60FF4A4A : 0x50000000 | (ACCENT & 0xFFFFFF)) : 0x40000000, a));
            roundOutline(ctx, b[0], by, bw, 17, 6, 1, alpha(in ? (remove ? 0xFFFF6A6A : ACCENT) : 0x40FFFFFF, a));
            centeredText(ctx, remove ? "Remove" : "Back", b[0] + bw / 2, by + 5.5f, textAlpha(0xFFFFFFFF, a), 0.7f, false);
            pickHits.add(new float[]{b[0], by, bw, 17, b[1]});
        }
    }

    private boolean pickerClick(double mx, double my, int button) {
        if (button == 1) {
            closePicker();
            return true;
        }
        for (float[] h : pickHits) {
            if (mx < h[0] || mx >= h[0] + h[2] || my < h[1] || my >= h[1] + h[3]) continue;
            int what = (int) h[4];
            if (what == -2) closePicker();
            else if (what == -1) {
                EmoteSlots.set(editing, null);
                UiSound.play(UiSound.Kind.OFF);
                editing = -1;
            } else {
                EmoteSlots.set(editing, choices.get(what));
                UiSound.play(UiSound.Kind.ON);
                picked = editing;
                pickedAt = System.currentTimeMillis();
                editing = -1;
            }
            return true;
        }
        return true;
    }

    private static float pulse(long ms) {
        float k = ms / 220f;
        return k >= 1 ? 0 : (float) Math.sin(k * Math.PI);
    }

    /** Plays what is on the slot pointed at (with a little pulse before the wheel closes), or adds one to an empty slot. */
    private boolean pick(int i) {
        if (closing) return true;
        if (i == -2) {
            if (Emotes.current() != null) {
                Emotes.stop();
                UiSound.play(UiSound.Kind.OFF);
            } else UiSound.play(UiSound.Kind.BACK);
            close();
            return true;
        }
        if (i < 0) return false;
        Emote em = EmoteSlots.get(i);
        if (em == null || !em.owned()) {
            // empty (or no longer yours): choose one for it
            openPicker(i);
            return true;
        }
        picked = i;
        pickedAt = System.currentTimeMillis();
        UiSound.play(UiSound.Kind.ON);
        Emotes.play(em);
        close();
        return true;
    }

    private void close() {
        closing = true;
    }

    private void finish() {
        if (minecraft != null && minecraft.gui.screen() == this) minecraft.gui.setScreen(null);
    }

    private boolean click(double mx, double my, int button) {
        if (closing) return true;
        if (editing >= 0) return pickerClick(mx, my, button);
        int at = aim(mx, my);
        if (button == 1) {
            // right-click on a slot changes it; anywhere else closes the wheel
            if (at >= 0) {
                openPicker(at);
                return true;
            }
            UiSound.play(UiSound.Kind.BACK);
            close();
            return true;
        }
        return pick(at);
    }

    private boolean scroll(double amount) {
        if (editing < 0) return false;
        pickScrollTarget = Math.max(0, Math.min(pickMax, pickScrollTarget - (float) amount * 24));
        return true;
    }

    private boolean key(int key) {
        if (key == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE && editing >= 0) {
            closePicker();
            return true;
        }
        if (key == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE || key == keyCode && System.currentTimeMillis() - openedAt > 250) {
            // Escape, or the emote key pressed again
            if (!closing) UiSound.play(UiSound.Kind.BACK);
            close();
            return true;
        }
        return false;
    }

    /** Letting go of the emote key after holding it: what is on the slot pointed at is played. */
    private boolean release(int key) {
        if (key != keyCode || System.currentTimeMillis() - openedAt < 280 || closing || editing >= 0) return false;
        if (hovered >= 0 && EmoteSlots.get(hovered) != null || hovered == -2 && Emotes.current() != null) return pick(hovered);
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        return scroll(vertical) || super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor ctx) { int mouseX = ctx.mouseX(); int mouseY = ctx.mouseY(); float delta = ctx.partialTicks();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx) { int mouseX = ctx.mouseX(); int mouseY = ctx.mouseY(); float delta = ctx.partialTicks();
        draw(ctx, mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        return click(event.x(), event.y(), net.slimeclient.util.Mouse.btn(event.button())) || super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        return key(event.key()) || super.keyPressed(event);
    }

    @Override
    public boolean keyReleased(KeyEvent event) {
        return release(event.key()) || super.keyReleased(event);
    }
}
