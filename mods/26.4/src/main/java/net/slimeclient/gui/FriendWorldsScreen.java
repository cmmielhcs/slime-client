package net.slimeclient.gui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.slimeclient.net.FriendWorlds;
import net.slimeclient.util.Anim;

import java.util.ArrayList;
import java.util.List;

import static net.slimeclient.util.Render2D.*;

/** Friends' Worlds: the worlds your friends have open right now, joined with one click. */
public class FriendWorldsScreen extends Screen {
    private static final float ROW = 32;
    private static final long REFRESH_MS = 5000;
    private final Screen parent;
    private final Anim open = new Anim(0, 10);
    private final List<float[]> areas = new ArrayList<>();
    private final List<Runnable> actions = new ArrayList<>();
    private int first;
    private long nextRefresh;

    public FriendWorldsScreen(Screen parent) {
        super(Component.literal("Friends' Worlds"));
        this.parent = parent;
    }

    private void click(float x, float y, float w, float h, Runnable r) {
        areas.add(new float[]{x, y, w, h});
        actions.add(r);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor ctx) { int mouseX = ctx.mouseX(); int mouseY = ctx.mouseY(); float delta = ctx.partialTicks();
        ctx.fill(0, 0, width, height, alpha(0xE0050806, open.value));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx) { int mouseX = ctx.mouseX(); int mouseY = ctx.mouseY(); float delta = ctx.partialTicks();
        long now = System.currentTimeMillis();
        if (now >= nextRefresh) {
            nextRefresh = now + REFRESH_MS;
            FriendWorlds.refresh();
        }
        float a = open.to(1);
        areas.clear();
        actions.clear();
        float pw = Math.min(340, width - 20), ph = Math.min(230, height - 20), px = (width - pw) / 2, py = (height - ph) / 2 + (1 - Anim.easeOutCubic(a)) * 12;
        roundRect(ctx, px, py, pw, ph, 10, alpha(0xF0101512, a));
        roundOutline(ctx, px, py, pw, ph, 10, 1, alpha(ClickGuiScreen.LINE, a));
        text(ctx, "Friends' Worlds", px + 12, py + 10, textAlpha(TEXT, a), 1.2f, false);
        text(ctx, "Worlds your friends have open right now", px + 12, py + 24, textAlpha(SUBTEXT, a), 0.7f, false);

        List<FriendWorlds.Entry> list = FriendWorlds.worlds();
        float top = py + 40, bottom = py + ph - 44;
        int fit = Math.max(1, (int) ((bottom - top) / ROW));
        first = Math.max(0, Math.min(first, list.size() - fit));
        if (list.isEmpty()) {
            String empty = !FriendWorlds.connected() ? "Open Slime Client from the launcher to see your friends' worlds"
                    : !FriendWorlds.loaded() ? "Looking for worlds…" : "None of your friends is hosting a world right now";
            centeredText(ctx, empty, px + pw / 2, (top + bottom) / 2 - 3, textAlpha(SUBTEXT, a), 0.8f, false);
        }
        String joining = FriendWorlds.joining();
        for (int i = first; i < list.size() && i < first + fit; i++) {
            FriendWorlds.Entry e = list.get(i);
            float y = top + (i - first) * ROW, bw = 62, bx = px + pw - 18 - bw;
            roundRect(ctx, px + 12, y, pw - 24, ROW - 4, 7, alpha(ClickGuiScreen.CARD, a));
            text(ctx, e.name(), px + 20, y + 6, textAlpha(TEXT, a), 0.9f, false);
            text(ctx, e.world(), px + 20, y + 17, textAlpha(SUBTEXT, a), 0.68f, false);
            boolean busy = e.name().equals(joining), hv = joining == null && hovered(mouseX, mouseY, bx, y + 5, bw, 18);
            roundRect(ctx, bx, y + 5, bw, 18, 6, alpha(joining != null ? ClickGuiScreen.CARD_HOVER : hv ? ACCENT : ACCENT_DARK, a));
            centeredText(ctx, busy ? "Joining…" : "Join", bx + bw / 2, y + 10, textAlpha(joining != null ? SUBTEXT : 0xFF0B1A0E, a), 0.85f, false);
            if (joining == null) click(bx, y + 5, bw, 18, () -> FriendWorlds.join(minecraft, e));
        }

        float by = py + ph - 28;
        if (FriendWorlds.message() != null) centeredText(ctx, FriendWorlds.message(), px + pw / 2, by - 11, textAlpha(0xFFFF8A8A, a), 0.7f, false);
        boolean bh = hovered(mouseX, mouseY, px + 12, by, 60, 18);
        roundRect(ctx, px + 12, by, 60, 18, 6, alpha(bh ? ClickGuiScreen.CARD_HOVER : ClickGuiScreen.CARD, a));
        centeredText(ctx, "Back", px + 42, by + 5, textAlpha(TEXT, a), 0.9f, false);
        click(px + 12, by, 60, 18, this::onClose);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        for (int i = areas.size() - 1; i >= 0; i--) {
            float[] r = areas.get(i);
            if (hovered(event.x(), event.y(), r[0], r[1], r[2], r[3])) {
                actions.get(i).run();
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        first += vertical > 0 ? -1 : 1;
        return true;
    }

    @Override
    public void onClose() {
        if (minecraft != null) minecraft.gui.setScreen(parent);
    }
}