package net.slimeclient.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.slimeclient.compat.InputEvents.CharacterEvent;
import net.slimeclient.compat.InputEvents.KeyEvent;
import net.slimeclient.compat.InputEvents.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.slimeclient.config.ConfigManager;
import net.slimeclient.module.impl.VisualModules;
import net.slimeclient.module.setting.Setting;
import net.slimeclient.util.Anim;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static net.slimeclient.util.Render2D.*;

/**
 * Every item in the game in a searchable grid: click one to highlight it (click again to stop). The quick picks add a
 * whole group at once; "Picked" shows only what you chose. Esc or Done goes back to the Slime menu.
 */
public class ItemPickerScreen extends Screen {
    private record Entry(ItemStack stack, String id, String name) {}

    private final Screen parent;
    private final Setting.Items setting;
    private final List<Entry> all = new ArrayList<>();
    private final Anim open = new Anim(0, 10), scroll = new Anim(0, 18);
    private String search = "";
    private boolean onlyPicked;
    private float scrollTarget, maxScroll;
    private final List<Runnable> clicks = new ArrayList<>();
    private final List<float[]> clickAreas = new ArrayList<>();

    public ItemPickerScreen(Screen parent, Setting.Items setting) {
        super(Component.literal("Choose Items"));
        this.parent = parent;
        this.setting = setting;
        for (var item : BuiltInRegistries.ITEM) {
            if (item == Items.AIR) continue;
            ItemStack s = new ItemStack(item);
            all.add(new Entry(s, BuiltInRegistries.ITEM.getKey(item).toString(), s.getHoverName().getString()));
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private List<Entry> visible() {
        String q = search.toLowerCase(Locale.ROOT).trim();
        List<Entry> out = new ArrayList<>();
        for (Entry e : all) {
            if (onlyPicked && !setting.has(e.id)) continue;
            if (!q.isEmpty() && !e.name.toLowerCase(Locale.ROOT).contains(q) && !e.id.contains(q.replace(' ', '_'))) continue;
            out.add(e);
        }
        return out;
    }

    private void click(float x, float y, float w, float h, Runnable r) {
        clickAreas.add(new float[]{x, y, w, h});
        clicks.add(r);
    }

    @Override
    public void renderBackground(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
        ctx.fill(0, 0, width, height, alpha(0xB0050806, open.value));
    }

    @Override
    public void render(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
        renderBackground(ctx, mouseX, mouseY, delta);
        float a = open.to(1);
        clicks.clear();
        clickAreas.clear();
        float pw = Math.min(380, width - 20), ph = Math.min(300, height - 20), px = (width - pw) / 2, py = (height - ph) / 2 + (1 - Anim.easeOutCubic(a)) * 12;
        roundRect(ctx, px, py, pw, ph, 10, alpha(0xF0101512, a));
        roundOutline(ctx, px, py, pw, ph, 10, 1, alpha(ClickGuiScreen.LINE, a));
        text(ctx, setting.pickerTitle + " · Choose Items", px + 12, py + 10, textAlpha(TEXT, a), 1.1f, false);
        text(ctx, setting.get().size() + " picked  ·  " + setting.pickerHint, px + 12, py + 24, textAlpha(SUBTEXT, a), 0.7f, false);

        // search field
        float sx = px + 12, sy = py + 36, sw = pw - 24;
        roundRect(ctx, sx, sy, sw, 16, 5, alpha(0xFF1A211D, a));
        boolean caret = (System.currentTimeMillis() / 500) % 2 == 0;
        text(ctx, search.isEmpty() ? "Type to search…" : search + (caret ? "_" : ""), sx + 6, sy + 4.5f, textAlpha(search.isEmpty() ? 0xFF6F7D74 : TEXT, a), 0.8f, false);

        // chips: All / Picked, the quick picks, Clear
        float cx = sx, cy = sy + 21;
        cx = chip(ctx, mouseX, mouseY, "All", !onlyPicked, cx, cy, a, () -> { onlyPicked = false; scrollTarget = 0; });
        cx = chip(ctx, mouseX, mouseY, "Picked", onlyPicked, cx, cy, a, () -> { onlyPicked = true; scrollTarget = 0; });
        cx += 6;
        for (String[] preset : setting.presets) {
            cx = chip(ctx, mouseX, mouseY, "+ " + preset[0], false, cx, cy, a, () -> {
                for (int i = 1; i < preset.length; i++) setting.get().add("minecraft:" + preset[i]);
                ConfigManager.save();
            });
        }
        chip(ctx, mouseX, mouseY, "Clear", false, cx + 6, cy, a, () -> { setting.get().clear(); ConfigManager.save(); });

        // the grid
        float gx = sx, gy = cy + 21, gw = sw, gh = py + ph - 34 - gy, cell = 20;
        int cols = Math.max(1, (int) (gw / cell));
        List<Entry> list = visible();
        int rows = (list.size() + cols - 1) / cols;
        maxScroll = Math.max(0, rows * cell - gh);
        scrollTarget = Math.max(0, Math.min(maxScroll, scrollTarget));
        float off = scroll.to(scrollTarget);
        float ox = gx + (gw - cols * cell) / 2;
        Entry hover = null;
        ctx.enableScissor((int) gx, (int) gy, (int) (gx + gw), (int) (gy + gh));
        for (int i = 0; i < list.size(); i++) {
            float x = ox + (i % cols) * cell, y = gy + (i / cols) * cell - off;
            if (y + cell < gy || y > gy + gh) continue;
            Entry e = list.get(i);
            boolean picked = setting.has(e.id), hv = hovered(mouseX, mouseY, x, y, cell, cell) && mouseY >= gy && mouseY <= gy + gh;
            if (picked) roundRect(ctx, x + 0.5f, y + 0.5f, cell - 1, cell - 1, 4, alpha(0x553DDC6B, a));
            if (picked) roundOutline(ctx, x + 0.5f, y + 0.5f, cell - 1, cell - 1, 4, 1, alpha(ACCENT, a));
            else if (hv) roundRect(ctx, x + 0.5f, y + 0.5f, cell - 1, cell - 1, 4, alpha(0x30FFFFFF, a));
            ctx.renderItem(e.stack, (int) x + 2, (int) y + 2);
            if (hv) hover = e;
            if (y >= gy - cell / 2 && y + cell <= gy + gh + cell / 2) click(x, y, cell, cell, () -> { setting.toggle(e.id); ConfigManager.save(); });
        }
        ctx.disableScissor();
        if (list.isEmpty()) centeredText(ctx, onlyPicked ? "Nothing picked yet" : "No item matches", gx + gw / 2, gy + gh / 2 - 4, textAlpha(SUBTEXT, a), 0.85f, false);
        if (maxScroll > 0) {
            float bh = Math.max(16, gh * gh / (gh + maxScroll));
            roundRect(ctx, gx + gw + 3, gy + (gh - bh) * (off / maxScroll), 2.5f, bh, 1.25f, alpha(0x55FFFFFF, a));
        }

        // Done
        float bw = 60, bx = px + pw - 12 - bw, by = py + ph - 26;
        boolean dh = hovered(mouseX, mouseY, bx, by, bw, 18);
        roundRect(ctx, bx, by, bw, 18, 6, alpha(dh ? ACCENT : ACCENT_DARK, a));
        centeredText(ctx, "Done", bx + bw / 2, by + 5, textAlpha(0xFF0B1A0E, a), 0.9f, false);
        click(bx, by, bw, 18, this::onClose);

        // the hovered item's name
        if (hover != null) {
            String n = hover.name + (setting.has(hover.id) ? "  ✔" : "");
            float tw = width(n) * 0.8f + 10, tx = Math.min(mouseX + 8, width - tw - 4), ty = mouseY - 14;
            roundRect(ctx, tx, ty, tw, 12, 4, alpha(0xF0181E1A, a));
            text(ctx, n, tx + 5, ty + 3, textAlpha(TEXT, a), 0.8f, false);
        }
    }

    private float chip(GuiGraphics ctx, double mx, double my, String label, boolean sel, float x, float y, float a, Runnable r) {
        float w = width(label) * 0.75f + 12;
        boolean hv = hovered(mx, my, x, y, w, 15);
        roundRect(ctx, x, y, w, 15, 5, alpha(sel ? ACCENT_DARK : hv ? ClickGuiScreen.CARD_HOVER : 0xFF1A211D, a));
        centeredText(ctx, label, x + w / 2, y + 4, textAlpha(sel ? 0xFF0B1A0E : SUBTEXT, a), 0.75f, false);
        click(x, y, w, 15, r);
        return x + w + 4;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        return slime$mouseClicked(new MouseButtonEvent(mouseX, mouseY, button), false);
    }

    private boolean slime$mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        for (int i = clickAreas.size() - 1; i >= 0; i--) {
            float[] r = clickAreas.get(i);
            if (hovered(event.x(), event.y(), r[0], r[1], r[2], r[3])) {
                clicks.get(i).run();
                return true;
            }
        }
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
        if (key == GLFW.GLFW_KEY_BACKSPACE && !search.isEmpty()) {
            search = (event.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0 ? "" : search.substring(0, search.length() - 1);
            scrollTarget = 0;
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_ENTER) {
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
        if (c >= 32 && search.length() < 24) {
            search += c;
            scrollTarget = 0;
            return true;
        }
        return false;
    }

    @Override
    public void onClose() {
        ConfigManager.save();
        if (minecraft != null) minecraft.setScreen(parent);
    }
}
