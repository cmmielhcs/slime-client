package net.slimeclient.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.slimeclient.compat.InputEvents.KeyEvent;
import net.slimeclient.compat.InputEvents.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.slimeclient.util.Anim;
import net.slimeclient.world.SlimeWorlds;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

import static net.slimeclient.util.Render2D.*;

/** Slime Worlds: pick void, flat (with the surface block you like) or the texture pack test world, then Create. */
public class SlimeWorldsScreen extends Screen {
    private final Screen parent;
    private final Anim open = new Anim(0, 10);
    private SlimeWorlds.Kind kind = SlimeWorlds.Kind.PACK_TEST;
    private int surface;
    private boolean creative = true;
    private final List<float[]> areas = new ArrayList<>();
    private final List<Runnable> actions = new ArrayList<>();

    private static final String[][] KINDS = {
            {"Texture Pack Test", "Armour on stands, chests full of PvP items, the blocks you fight on, dummies to hit and a full kit – test a pack in seconds."},
            {"Flat", "A flat world of the block you pick, nothing else."},
            {"Void", "Nothing at all – just a small glass platform to stand on."}};

    public SlimeWorldsScreen(Screen parent) {
        super(Component.literal("Slime Worlds"));
        this.parent = parent;
    }

    private void click(float x, float y, float w, float h, Runnable r) {
        areas.add(new float[]{x, y, w, h});
        actions.add(r);
    }

    @Override
    public void renderBackground(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
        ctx.fill(0, 0, width, height, alpha(0xE0050806, open.value));
    }

    private float chip(GuiGraphics ctx, int mx, int my, String label, boolean on, float x, float y, float a, Runnable r) {
        float w = width(label) * 0.75f + 12;
        boolean hv = hovered(mx, my, x, y, w, 15);
        roundRect(ctx, x, y, w, 15, 5, alpha(on ? ACCENT_DARK : hv ? ClickGuiScreen.CARD_HOVER : 0xFF1A211D, a));
        centeredText(ctx, label, x + w / 2, y + 4, textAlpha(on ? 0xFF0B1A0E : SUBTEXT, a), 0.75f, false);
        click(x, y, w, 15, r);
        return x + w + 4;
    }

    @Override
    public void render(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
        renderBackground(ctx, mouseX, mouseY, delta);
        float a = open.to(1);
        areas.clear();
        actions.clear();
        float pw = Math.min(380, width - 20), ph = Math.min(250, height - 20), px = (width - pw) / 2, py = (height - ph) / 2 + (1 - Anim.easeOutCubic(a)) * 12;
        roundRect(ctx, px, py, pw, ph, 10, alpha(0xF0101512, a));
        roundOutline(ctx, px, py, pw, ph, 10, 1, alpha(ClickGuiScreen.LINE, a));
        text(ctx, "Slime Worlds", px + 12, py + 10, textAlpha(TEXT, a), 1.2f, false);
        text(ctx, "Singleplayer worlds made for one thing", px + 12, py + 24, textAlpha(SUBTEXT, a), 0.7f, false);

        // the three kinds as cards
        float cy = py + 40, cw = (pw - 24 - 12) / 3, ch = 70;
        SlimeWorlds.Kind[] kinds = {SlimeWorlds.Kind.PACK_TEST, SlimeWorlds.Kind.FLAT, SlimeWorlds.Kind.VOID};
        for (int i = 0; i < 3; i++) {
            float x = px + 12 + i * (cw + 6);
            boolean sel = kind == kinds[i], hv = hovered(mouseX, mouseY, x, cy, cw, ch);
            roundRect(ctx, x, cy, cw, ch, 7, alpha(sel ? 0x553DDC6B : hv ? ClickGuiScreen.CARD_HOVER : ClickGuiScreen.CARD, a));
            if (sel) roundOutline(ctx, x, cy, cw, ch, 7, 1, alpha(ACCENT, a));
            text(ctx, KINDS[i][0], x + 7, cy + 7, textAlpha(sel ? ACCENT : TEXT, a), 0.85f, false);
            List<String> lines = wrap(KINDS[i][1], cw - 14, 0.62f);
            for (int k = 0; k < lines.size() && k < 5; k++) text(ctx, lines.get(k), x + 7, cy + 20 + k * 8, textAlpha(SUBTEXT, a), 0.62f, false);
            final SlimeWorlds.Kind kd = kinds[i];
            click(x, cy, cw, ch, () -> kind = kd);
        }

        float y = cy + ch + 10;
        if (kind == SlimeWorlds.Kind.FLAT) {
            text(ctx, "SURFACE", px + 12, y, textAlpha(0xFF56625A, a), 0.6f, false);
            float x = px + 12, yy = y + 9;
            for (int i = 0; i < SlimeWorlds.SURFACE_NAMES.length; i++) {
                float w = width(SlimeWorlds.SURFACE_NAMES[i]) * 0.75f + 12;
                if (x + w > px + pw - 12) {
                    x = px + 12;
                    yy += 19;
                }
                final int k = i;
                x = chip(ctx, mouseX, mouseY, SlimeWorlds.SURFACE_NAMES[i], surface == i, x, yy, a, () -> surface = k);
            }
            y = yy + 24;
        }
        text(ctx, "GAME MODE", px + 12, y, textAlpha(0xFF56625A, a), 0.6f, false);
        float x = chip(ctx, mouseX, mouseY, "Creative", creative, px + 12, y + 9, a, () -> creative = true);
        chip(ctx, mouseX, mouseY, "Survival", !creative, x, y + 9, a, () -> creative = false);

        // Back and Create
        float bw = 90, by = py + ph - 28;
        boolean ch2 = hovered(mouseX, mouseY, px + pw - 12 - bw, by, bw, 18);
        roundRect(ctx, px + pw - 12 - bw, by, bw, 18, 6, alpha(ch2 ? ACCENT : ACCENT_DARK, a));
        centeredText(ctx, "Create World", px + pw - 12 - bw / 2, by + 5, textAlpha(0xFF0B1A0E, a), 0.9f, false);
        click(px + pw - 12 - bw, by, bw, 18, this::create);
        boolean bh = hovered(mouseX, mouseY, px + 12, by, 60, 18);
        roundRect(ctx, px + 12, by, 60, 18, 6, alpha(bh ? ClickGuiScreen.CARD_HOVER : ClickGuiScreen.CARD, a));
        centeredText(ctx, "Back", px + 42, by + 5, textAlpha(TEXT, a), 0.9f, false);
        click(px + 12, by, 60, 18, this::onClose);
        // friends' open worlds, reachable from the title screen too
        boolean fh = hovered(mouseX, mouseY, px + 78, by, 96, 18);
        roundRect(ctx, px + 78, by, 96, 18, 6, alpha(fh ? ClickGuiScreen.CARD_HOVER : ClickGuiScreen.CARD, a));
        centeredText(ctx, "Friends' Worlds", px + 126, by + 5, textAlpha(TEXT, a), 0.9f, false);
        click(px + 78, by, 96, 18, () -> minecraft.setScreen(new FriendWorldsScreen(this)));
    }

    private static List<String> wrap(String s, float w, float scale) {
        List<String> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : s.split(" ")) {
            if (line.length() > 0 && width(line + " " + word) * scale > w) {
                out.add(line.toString());
                line.setLength(0);
            }
            if (line.length() > 0) line.append(' ');
            line.append(word);
        }
        if (line.length() > 0) out.add(line.toString());
        return out;
    }

    private void create() {
        String base = switch (kind) {
            case VOID -> "Slime Void";
            case FLAT -> "Slime Flat " + SlimeWorlds.SURFACE_NAMES[surface];
            default -> "Slime Pack Test";
        };
        String stamp = new java.text.SimpleDateFormat(" dd.MM HH-mm").format(new java.util.Date());
        SlimeWorlds.create(kind, surface, creative, base + stamp);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        return slime$mouseClicked(new MouseButtonEvent(mouseX, mouseY, button), false);
    }

    private boolean slime$mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        for (int i = areas.size() - 1; i >= 0; i--) {
            float[] r = areas.get(i);
            if (hovered(event.x(), event.y(), r[0], r[1], r[2], r[3])) {
                actions.get(i).run();
                return true;
            }
        }
        return super.mouseClicked(event.x(), event.y(), event.button());
    }

    @Override
    public boolean keyPressed(int key, int scancode, int modifiers) {
        return slime$keyPressed(new KeyEvent(key, scancode, modifiers));
    }

    private boolean slime$keyPressed(KeyEvent event) {
        if (event.key() == GLFW.GLFW_KEY_ESCAPE) {
            onClose();
            return true;
        }
        return super.keyPressed(event.key(), event.scancode(), event.modifiers());
    }

    @Override
    public void onClose() {
        if (minecraft != null) minecraft.setScreen(parent);
    }
}
