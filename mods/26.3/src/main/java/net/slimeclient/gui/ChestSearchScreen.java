package net.slimeclient.gui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.slimeclient.games.Game;
import net.slimeclient.games.GameSound;
import net.slimeclient.games.Gfx;
import net.slimeclient.world.ChestSearch;
import net.slimeclient.world.Waypoints;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 2.43: type an item, see how much of it is in which chest, click it: the chests are marked in the world. */
public class ChestSearchScreen extends SlimeScreen {
    private static final int GOLD = 0xFFFFC24D, SOFT = 0xFF8C9A90;
    private final StringBuilder input = new StringBuilder();
    private final long openedAt = System.currentTimeMillis();
    private final Map<String, ItemStack> icons = new HashMap<>();
    private List<ChestSearch.Found> found;
    private int selected, first;
    private float bx, by, bw, rowsY;
    private static final float ROW = 24;
    private int shown = 7;

    public ChestSearchScreen() {
        super("Chest Search");
        search();
    }

    /** For the dev test. */
    public void text(String s) {
        input.setLength(0);
        input.append(s);
        search();
    }

    private void search() {
        found = ChestSearch.find(input.toString());
        selected = 0;
        first = 0;
    }

    private ItemStack icon(String id) {
        return icons.computeIfAbsent(id, k -> {
            Identifier i = Identifier.tryParse(k);
            return i == null ? ItemStack.EMPTY : BuiltInRegistries.ITEM.getOptional(i).map(ItemStack::new).orElse(ItemStack.EMPTY);
        });
    }

    @Override
    protected void drawBackground(GuiGraphicsExtractor ctx) {
        ctx.fill(0, 0, width, height, 0x90050806);
    }

    @Override
    protected void draw(GuiGraphicsExtractor ctx, int mx, int my, float delta) {
        bw = Math.min(width - 20, 330);
        shown = Math.max(3, Math.min(8, (int) ((height - 90) / ROW)));
        int n = Math.min(shown, found.size());
        float h = 58 + Math.max(1, n) * ROW + 6;
        bx = (width - bw) / 2;
        by = Math.max(8, height * 0.16f);
        rowsY = by + 50;
        Gfx.glow(ctx, bx, by, bw, h, 12, Gfx.alpha(GOLD, 0.2f), 14);
        Gfx.round(ctx, bx, by, bw, h, 12, 0xF60D0F0C);
        Gfx.outline(ctx, bx, by, bw, h, 12, 1, 0xFF2A2820);
        Gfx.round(ctx, bx + 10, by + 10, bw - 20, 24, 8, 0xFF161A15);
        Gfx.outline(ctx, bx + 10, by + 10, bw - 20, 24, 8, 1, Gfx.alpha(GOLD, 0.6f));
        // a magnifying glass
        Gfx.ring(ctx, bx + 23, by + 21, 4.5f, 1.4f, GOLD);
        for (int i = 0; i < 4; i++) Gfx.rect(ctx, bx + 26 + i, by + 24 + i, 1.6f, 1.6f, GOLD);
        boolean caret = (System.currentTimeMillis() / 500) % 2 == 0;
        if (input.isEmpty()) Gfx.text(ctx, "Which item are you looking for?", bx + 36, by + 18, 0xFF6F7466, 1);
        Gfx.text(ctx, input + (caret ? "_" : ""), bx + 36, by + 18, 0xFFFFFFFF, 1);
        int known = ChestSearch.known();
        Gfx.text(ctx, known == 0 ? "Open your chests once, then they can be searched here." : known + (known == 1 ? " chest" : " chests") + " remembered in this world", bx + 14, by + 39, SOFT, 0.62f);
        if (n == 0) Gfx.center(ctx, known == 0 ? "Nothing remembered yet." : "None of the chests you opened has that.", bx + bw / 2, rowsY + 8, 0xFFB8BFAF, 0.8f);
        for (int i = 0; i < n; i++) {
            ChestSearch.Found f = found.get(first + i);
            float y = rowsY + i * ROW;
            if (Gfx.in(mx, my, bx + 8, y, bw - 16, ROW - 2)) selected = first + i;
            boolean on = selected == first + i;
            if (on) {
                Gfx.round(ctx, bx + 8, y, bw - 16, ROW - 2, 7, 0xFF22241A);
                Gfx.outline(ctx, bx + 8, y, bw - 16, ROW - 2, 7, 1, Gfx.alpha(GOLD, 0.5f));
            }
            ItemStack s = icon(f.id);
            if (!s.isEmpty()) ctx.item(s, (int) bx + 13, (int) y + 3);
            Gfx.text(ctx, HideoutScreen.fit(f.name, bw - 150, 0.85f), bx + 34, y + 4, 0xFFFFFFFF, 0.85f);
            ChestSearch.Box b = f.boxes.get(0);
            double d = b.distance();
            String where = (f.boxes.size() == 1 ? b.name : f.boxes.size() + " chests") + " · " + (d < 1e8 ? "nearest " + Math.round(d) + "m" : Waypoints.dimensionLabel(b.dim));
            Gfx.text(ctx, HideoutScreen.fit(where, bw - 120, 0.62f), bx + 34, y + 13.5f, SOFT, 0.62f);
            String c = "x" + f.count;
            Gfx.text(ctx, c, bx + bw - 18 - Gfx.width(c, 0.95f), y + 7, GOLD, 0.95f);
        }
        if (found.size() > shown) {
            float all = shown * ROW - 4, th = Math.max(14, all * shown / found.size());
            Gfx.round(ctx, bx + bw - 6, rowsY + (all - th) * first / Math.max(1, found.size() - shown), 2.5f, th, 1.25f, 0xFF4A4636);
        }
        Gfx.center(ctx, "Click an item: its chests are marked in the world", bx + bw / 2, by + h + 5, 0xB0D8DAD0, 0.62f);
    }

    private void pick() {
        if (selected < 0 || selected >= found.size()) return;
        ChestSearch.mark(found.get(selected));
        GameSound.play(GameSound.S.SELECT, 1.2f, 0.6f);
        show(null);
    }

    @Override
    protected boolean click(double mx, double my, int button) {
        int i = (int) Math.floor((my - rowsY) / ROW);
        if (mx > bx + 8 && mx < bx + bw - 8 && i >= 0 && i < Math.min(shown, found.size())) {
            selected = first + i;
            pick();
        }
        return true;
    }

    @Override
    protected boolean scroll(double mx, double my, double amount) {
        first = Math.max(0, Math.min(Math.max(0, found.size() - shown), first - (int) Math.signum(amount)));
        return true;
    }

    @Override
    protected boolean key(int key, int mods) {
        if (key == Game.ESC) show(null);
        else if (key == Game.ENTER || key == 335) pick();
        else if (key == Game.BACKSPACE && !input.isEmpty()) {
            input.setLength(input.length() - 1);
            search();
        } else if (key == Game.DOWN || key == Game.UP) {
            selected = Math.max(0, Math.min(found.size() - 1, selected + (key == Game.DOWN ? 1 : -1)));
            first = Math.max(Math.min(first, selected), selected - shown + 1);
        }
        return true;
    }

    @Override
    protected boolean type(char c) {
        if (System.currentTimeMillis() - openedAt < 250 || c < 32) return true; // the O that opened the screen
        if (input.length() < 40) {
            input.append(c);
            search();
        }
        return true;
    }
}
