package net.slimeclient.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.slimeclient.compat.InputEvents.CharacterEvent;
import net.slimeclient.compat.InputEvents.KeyEvent;
import net.slimeclient.compat.InputEvents.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.slimeclient.cosmetic.SkinChanger;
import net.slimeclient.util.Anim;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

import static net.slimeclient.util.Render2D.*;

/**
 * Change your skin in game: the skins of your launcher library as little figures, or any player's skin fetched by
 * name. Apply uploads it to your account and shows it on you at once; on a server the others see it after you rejoin.
 */
public class SkinScreen extends Screen {
    private final Screen parent;
    private final List<SkinChanger.Entry> skins;
    private final Anim open = new Anim(0, 10), scroll = new Anim(0, 18);
    private int selected = -1;
    private boolean slim;
    private String name = "", status = "";
    private boolean statusError, busy, nameFocused;
    private float scrollTarget, maxScroll;
    private final List<float[]> areas = new ArrayList<>();
    private final List<Runnable> actions = new ArrayList<>();

    public SkinScreen(Screen parent) {
        super(Component.literal("Skins"));
        this.parent = parent;
        this.skins = new ArrayList<>(SkinChanger.library());
        if (!skins.isEmpty()) select(0);
    }

    private void select(int i) {
        selected = i;
        slim = skins.get(i).slim();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private void click(float x, float y, float w, float h, Runnable r) {
        areas.add(new float[]{x, y, w, h});
        actions.add(r);
    }

    @Override
    public void renderBackground(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
        ctx.fill(0, 0, width, height, alpha(0xB0050806, open.value));
    }

    /** The skin as a little figure seen from the front: head, body, arms, legs and their outer layers. */
    private static void figure(GuiGraphics ctx, ResourceLocation tex, float x, float y, float s, boolean slim, float a) {
        int aw = slim ? 3 : 4;
        // base layer, then the hat / jacket / sleeves / trousers on top
        texture(ctx, tex, x + 4 * s, y, 8 * s, 8 * s, 8, 8, 8, 8, 64, 64, a);
        texture(ctx, tex, x + 4 * s, y + 8 * s, 8 * s, 12 * s, 20, 20, 8, 12, 64, 64, a);
        texture(ctx, tex, x + (4 - aw) * s, y + 8 * s, aw * s, 12 * s, 44, 20, aw, 12, 64, 64, a);
        texture(ctx, tex, x + 12 * s, y + 8 * s, aw * s, 12 * s, 36, 52, aw, 12, 64, 64, a);
        texture(ctx, tex, x + 4 * s, y + 20 * s, 4 * s, 12 * s, 4, 20, 4, 12, 64, 64, a);
        texture(ctx, tex, x + 8 * s, y + 20 * s, 4 * s, 12 * s, 20, 52, 4, 12, 64, 64, a);
        texture(ctx, tex, x + 4 * s - 0.5f * s, y - 0.5f * s, 9 * s, 9 * s, 40, 8, 8, 8, 64, 64, a);
        texture(ctx, tex, x + 4 * s, y + 8 * s, 8 * s, 12 * s, 20, 36, 8, 12, 64, 64, a);
        texture(ctx, tex, x + (4 - aw) * s, y + 8 * s, aw * s, 12 * s, 44, 36, aw, 12, 64, 64, a);
        texture(ctx, tex, x + 12 * s, y + 8 * s, aw * s, 12 * s, 52, 52, aw, 12, 64, 64, a);
        texture(ctx, tex, x + 4 * s, y + 20 * s, 4 * s, 12 * s, 4, 36, 4, 12, 64, 64, a);
        texture(ctx, tex, x + 8 * s, y + 20 * s, 4 * s, 12 * s, 4, 52, 4, 12, 64, 64, a);
    }

    @Override
    public void render(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
        renderBackground(ctx, mouseX, mouseY, delta);
        float a = open.to(1);
        areas.clear();
        actions.clear();
        float pw = Math.min(400, width - 20), ph = Math.min(300, height - 20), px = (width - pw) / 2, py = (height - ph) / 2 + (1 - Anim.easeOutCubic(a)) * 12;
        roundRect(ctx, px, py, pw, ph, 10, alpha(0xF0101512, a));
        roundOutline(ctx, px, py, pw, ph, 10, 1, alpha(ClickGuiScreen.LINE, a));
        text(ctx, "Skins", px + 12, py + 10, textAlpha(TEXT, a), 1.2f, false);
        text(ctx, "Changes for you right away – on a server the others see it after you rejoin.", px + 12, py + 24, textAlpha(SUBTEXT, a), 0.7f, false);

        // left: the library as a grid of figures
        float gx = px + 12, gy = py + 40, gw = pw * 0.6f, gh = ph - 50, cw = 52, ch = 74;
        int cols = Math.max(1, (int) (gw / cw));
        int rows = (skins.size() + cols - 1) / cols;
        maxScroll = Math.max(0, rows * ch - gh);
        scrollTarget = Math.max(0, Math.min(maxScroll, scrollTarget));
        float off = scroll.to(scrollTarget);
        ctx.enableScissor((int) gx, (int) gy, (int) (gx + gw), (int) (gy + gh));
        for (int i = 0; i < skins.size(); i++) {
            float x = gx + (i % cols) * cw, y = gy + (i / cols) * ch - off;
            if (y + ch < gy || y > gy + gh) continue;
            SkinChanger.Entry e = skins.get(i);
            boolean sel = i == selected, hv = hovered(mouseX, mouseY, x + 2, y + 2, cw - 4, ch - 4) && mouseY >= gy && mouseY <= gy + gh;
            roundRect(ctx, x + 2, y + 2, cw - 4, ch - 4, 6, alpha(sel ? 0x553DDC6B : hv ? ClickGuiScreen.CARD_HOVER : ClickGuiScreen.CARD, a));
            if (sel) roundOutline(ctx, x + 2, y + 2, cw - 4, ch - 4, 6, 1, alpha(ACCENT, a));
            ResourceLocation tex = SkinChanger.preview(e);
            if (tex != null) figure(ctx, tex, x + cw / 2 - 16 * 0.9f / 2 * 2, y + 7, 1.8f, e.slim(), a);
            String n = e.name().length() > 9 ? e.name().substring(0, 8) + "…" : e.name();
            centeredText(ctx, n, x + cw / 2, y + ch - 13, textAlpha(sel ? TEXT : SUBTEXT, a), 0.6f, false);
            final int idx = i;
            if (y >= gy - ch / 2 && y + ch <= gy + gh + ch / 2) click(x + 2, y + 2, cw - 4, ch - 4, () -> select(idx));
        }
        ctx.disableScissor();
        if (skins.isEmpty()) centeredText(ctx, "No skins yet – fetch one by name →", gx + gw / 2, gy + gh / 2 - 4, textAlpha(SUBTEXT, a), 0.75f, false);

        // right: the chosen skin big, Classic / Slim, apply, and fetching a player's skin by name
        float rx = px + pw * 0.6f + 22, rw = pw - (rx - px) - 12;
        // the big figure shrinks on small windows so everything below it still fits
        float fs = Math.max(1.1f, Math.min(2.6f, (ph - 40 - 128) / 32f));
        if (selected >= 0) {
            SkinChanger.Entry e = skins.get(selected);
            ResourceLocation tex = SkinChanger.preview(e);
            if (tex != null) figure(ctx, tex, rx + rw / 2 - 16 * fs / 2, py + 40, fs, slim, a);
            centeredText(ctx, e.name(), rx + rw / 2, py + 44 + 32 * fs, textAlpha(TEXT, a), 0.8f, false);
        }
        float by = py + 56 + 32 * fs;
        for (int k = 0; k < 2; k++) {
            boolean on = (k == 1) == slim;
            float bx = rx + k * (rw / 2 + 2), bw = rw / 2 - 2;
            roundRect(ctx, bx, by, bw, 15, 5, alpha(on ? ACCENT_DARK : hovered(mouseX, mouseY, bx, by, bw, 15) ? ClickGuiScreen.CARD_HOVER : 0xFF1A211D, a));
            centeredText(ctx, k == 0 ? "Classic" : "Slim", bx + bw / 2, by + 4, textAlpha(on ? 0xFF0B1A0E : SUBTEXT, a), 0.75f, false);
            final boolean s = k == 1;
            click(bx, by, bw, 15, () -> slim = s);
        }
        float ay = by + 21;
        boolean canApply = selected >= 0 && !busy, ah = canApply && hovered(mouseX, mouseY, rx, ay, rw, 20);
        roundRect(ctx, rx, ay, rw, 20, 6, alpha(canApply ? (ah ? ACCENT : ACCENT_DARK) : 0xFF26302A, a));
        centeredText(ctx, busy ? "Uploading…" : "Apply skin", rx + rw / 2, ay + 6, textAlpha(canApply ? 0xFF0B1A0E : SUBTEXT, a), 0.9f, false);
        if (canApply) click(rx, ay, rw, 20, this::apply);

        float ny = ay + 30;
        text(ctx, "COPY A PLAYER'S SKIN", rx, ny, textAlpha(0xFF56625A, a), 0.6f, false);
        roundRect(ctx, rx, ny + 9, rw - 46, 16, 5, alpha(nameFocused ? 0xFF22302A : 0xFF1A211D, a));
        boolean caret = nameFocused && (System.currentTimeMillis() / 500) % 2 == 0;
        text(ctx, name.isEmpty() && !nameFocused ? "Name…" : name + (caret ? "_" : ""), rx + 5, ny + 13.5f, textAlpha(name.isEmpty() && !nameFocused ? 0xFF6F7D74 : TEXT, a), 0.8f, false);
        click(rx, ny + 9, rw - 46, 16, () -> nameFocused = true);
        boolean fh = hovered(mouseX, mouseY, rx + rw - 42, ny + 9, 42, 16);
        roundRect(ctx, rx + rw - 42, ny + 9, 42, 16, 5, alpha(fh ? ClickGuiScreen.CARD_HOVER : ClickGuiScreen.CARD, a));
        centeredText(ctx, "Get", rx + rw - 21, ny + 13.5f, textAlpha(TEXT, a), 0.8f, false);
        click(rx + rw - 42, ny + 9, 42, 16, this::fetch);
        if (!status.isEmpty()) {
            List<String> lines = wrap(status, rw);
            for (int i = 0; i < lines.size(); i++) text(ctx, lines.get(i), rx, ny + 32 + i * 9, textAlpha(statusError ? 0xFFFF6B6B : ACCENT, a), 0.7f, false);
        }

        // Done, top right
        float dw = 50, dx = px + pw - 12 - dw, dy = py + 9;
        boolean dh = hovered(mouseX, mouseY, dx, dy, dw, 16);
        roundRect(ctx, dx, dy, dw, 16, 6, alpha(dh ? ClickGuiScreen.CARD_HOVER : ClickGuiScreen.CARD, a));
        centeredText(ctx, "Done", dx + dw / 2, dy + 4.5f, textAlpha(TEXT, a), 0.85f, false);
        click(dx, dy, dw, 16, this::onClose);
    }

    private static List<String> wrap(String s, float w) {
        List<String> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : s.split(" ")) {
            if (line.length() > 0 && width(line + " " + word) * 0.7f > w) {
                out.add(line.toString());
                line.setLength(0);
            }
            if (line.length() > 0) line.append(' ');
            line.append(word);
        }
        if (line.length() > 0) out.add(line.toString());
        return out;
    }

    private void apply() {
        SkinChanger.Entry e = skins.get(selected);
        busy = true;
        status = "Uploading to your account…";
        statusError = false;
        SkinChanger.apply(e.png(), slim, e.name(), err -> {
            busy = false;
            statusError = err != null;
            status = err != null ? err : "Done! You wear it now – rejoin a server so the others see it too.";
        });
    }

    private void fetch() {
        if (name.isBlank() || busy) return;
        nameFocused = false;
        status = "Looking up " + name + "…";
        statusError = false;
        SkinChanger.fromPlayer(name.trim()).thenAccept(r -> minecraft.execute(() -> {
            if (r instanceof SkinChanger.Entry e) {
                skins.removeIf(x -> x.id().equals(e.id()));
                skins.add(0, e);
                select(0);
                scrollTarget = 0;
                status = "Got " + e.name() + "'s skin – Apply to wear it.";
            } else {
                statusError = true;
                status = String.valueOf(r);
            }
        }));
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        return slime$mouseClicked(new MouseButtonEvent(mouseX, mouseY, button), false);
    }

    private boolean slime$mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        boolean wasFocused = nameFocused;
        nameFocused = false;
        for (int i = areas.size() - 1; i >= 0; i--) {
            float[] r = areas.get(i);
            if (hovered(event.x(), event.y(), r[0], r[1], r[2], r[3])) {
                actions.get(i).run();
                return true;
            }
        }
        if (wasFocused) return true;
        return super.mouseClicked(event.x(), event.y(), event.button());
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        scrollTarget = Math.max(0, Math.min(maxScroll, scrollTarget - (float) vertical * 30));
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scancode, int modifiers) {
        return slime$keyPressed(new KeyEvent(key, scancode, modifiers));
    }

    private boolean slime$keyPressed(KeyEvent event) {
        int key = event.key();
        if (nameFocused) {
            if (key == GLFW.GLFW_KEY_BACKSPACE && !name.isEmpty()) {
                name = name.substring(0, name.length() - 1);
                return true;
            }
            if (key == GLFW.GLFW_KEY_ENTER) {
                fetch();
                return true;
            }
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                nameFocused = false;
                return true;
            }
        }
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            onClose();
            return true;
        }
        return super.keyPressed(event.key(), event.scancode(), event.modifiers());
    }

    @Override
    public boolean charTyped(char c, int modifiers) {
        return slime$charTyped(new CharacterEvent(c, modifiers));
    }

    private boolean slime$charTyped(CharacterEvent event) {
        char c = (char) event.codepoint();
        if (!nameFocused) {
            if (!(Character.isLetterOrDigit(c) || c == '_')) return false;
            nameFocused = true;
        }
        if ((Character.isLetterOrDigit(c) || c == '_') && name.length() < 16) {
            name += c;
            return true;
        }
        return false;
    }

    @Override
    public void onClose() {
        if (minecraft != null) minecraft.setScreen(parent);
    }
}
