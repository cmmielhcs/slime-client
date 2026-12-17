package net.slimeclient.gui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.slimeclient.config.ConfigManager;
import net.slimeclient.games.Game;
import net.slimeclient.games.Gfx;
import net.slimeclient.module.setting.Setting;
import net.slimeclient.util.Render2D;
import net.slimeclient.util.UiSound;

import java.util.ArrayList;
import java.util.List;

/** Edits a word list (the chat's highlight, hide and split words): type a word, Enter adds it, x removes one. */
public class WordsScreen extends SlimeScreen {
    private static final int ACCENT = 0xFF7CFF6B;
    private final Screen parent;
    private final Setting.Words setting;
    private final StringBuilder input = new StringBuilder();
    private final List<float[]> areas = new ArrayList<>();
    private final List<Runnable> actions = new ArrayList<>();
    private float open;
    private int scroll;

    public WordsScreen(Screen parent, Setting.Words setting) {
        super(setting.name);
        this.parent = parent;
        this.setting = setting;
    }

    private void hit(float x, float y, float w, float h, Runnable r) {
        areas.add(new float[]{x, y, w, h});
        actions.add(r);
    }

    private void addWord() {
        String w = input.toString().trim();
        input.setLength(0);
        if (w.isEmpty()) return;
        for (String s : setting.get()) if (s.equalsIgnoreCase(w)) return;
        setting.get().add(w);
        ConfigManager.save();
        UiSound.play(UiSound.Kind.ON);
    }

    @Override
    protected void draw(GuiGraphicsExtractor ctx, int mx, int my, float delta) {
        open = Math.min(1, open + 0.12f);
        areas.clear();
        actions.clear();
        float w = Math.min(width - 20, 300), h = Math.min(height - 20, 250);
        float x = (width - w) / 2, y = (height - h) / 2 + (1 - open) * 8;
        Gfx.glow(ctx, x, y, w, h, 12, Gfx.alpha(Render2D.ACCENT, 0.3f * open), 12);
        Gfx.round(ctx, x, y, w, h, 12, 0xF60B0F0D);
        Gfx.outline(ctx, x, y, w, h, 12, 1, 0xFF1E2621);

        boolean bh = Gfx.in(mx, my, x + 8, y + 8, 22, 18);
        Gfx.round(ctx, x + 8, y + 8, 22, 18, 6, bh ? 0xFF26302A : 0xFF161D19);
        Gfx.center(ctx, "<", x + 19, y + 13, bh ? ACCENT : 0xFFD8E0DA, 1);
        hit(x + 8, y + 8, 22, 18, () -> show(parent));
        Gfx.shadowText(ctx, setting.name, x + 38, y + 9, 0xFFFFFFFF, 1.15f);
        Gfx.text(ctx, setting.hint, x + 38, y + 21, 0xFF8C9A90, 0.62f);

        // the field
        float fy = y + 36, fw = w - 76;
        Gfx.round(ctx, x + 10, fy, fw, 20, 6, 0xFF141A16);
        Gfx.outline(ctx, x + 10, fy, fw, 20, 6, 1, Gfx.alpha(ACCENT, 0.6f));
        String shown = input.toString();
        while (Gfx.width(shown, 0.85f) > fw - 14 && !shown.isEmpty()) shown = shown.substring(1);
        boolean caret = (System.currentTimeMillis() / 500) % 2 == 0;
        if (input.isEmpty()) Gfx.text(ctx, "Type a word…", x + 17, fy + 6.5f, 0xFF5C6B61, 0.85f);
        Gfx.text(ctx, shown + (caret ? "_" : ""), x + 17, fy + 6.5f, 0xFFFFFFFF, 0.85f);
        Gfx.button(ctx, "Add", x + w - 62, fy, 52, 20, mx, my, ACCENT, true);
        hit(x + w - 62, fy, 52, 20, this::addWord);

        // the words
        List<String> words = setting.get();
        float ly = fy + 28, rowH = 18, room = y + h - 10 - ly;
        int fit = Math.max(1, (int) (room / rowH));
        scroll = Math.max(0, Math.min(scroll, Math.max(0, words.size() - fit)));
        if (words.isEmpty()) Gfx.center(ctx, "No words yet – add one above", x + w / 2, ly + 20, 0xFF6F7D74, 0.8f);
        for (int i = scroll; i < Math.min(words.size(), scroll + fit); i++) {
            float ry = ly + (i - scroll) * rowH;
            String word = words.get(i);
            boolean hv = Gfx.in(mx, my, x + 10, ry, w - 20, rowH - 2);
            Gfx.round(ctx, x + 10, ry, w - 20, rowH - 2, 5, hv ? 0xFF1A221D : 0xFF121814);
            Gfx.text(ctx, word, x + 18, ry + 4.5f, 0xFFE8F0EA, 0.85f);
            boolean xh = Gfx.in(mx, my, x + w - 30, ry + 1, 16, rowH - 4);
            Gfx.round(ctx, x + w - 30, ry + 1, 16, rowH - 4, 4, xh ? 0xFFFF5D5D : 0xFF2A1E1E);
            Gfx.center(ctx, "x", x + w - 22, ry + 4, 0xFFFFFFFF, 0.8f);
            int k = i;
            hit(x + w - 30, ry + 1, 16, rowH - 4, () -> {
                words.remove(k);
                ConfigManager.save();
                UiSound.play(UiSound.Kind.OFF);
            });
        }
    }

    @Override
    protected boolean click(double mx, double my, int button) {
        for (int i = areas.size() - 1; i >= 0; i--) {
            float[] r = areas.get(i);
            if (Gfx.in((float) mx, (float) my, r[0], r[1], r[2], r[3])) {
                actions.get(i).run();
                return true;
            }
        }
        return false;
    }

    @Override
    protected boolean scroll(double mx, double my, double amount) {
        scroll += amount > 0 ? -1 : 1;
        return true;
    }

    @Override
    protected boolean key(int key, int mods) {
        if (key == Game.ESC) {
            show(parent);
            return true;
        }
        if (key == Game.ENTER || key == com.mojang.blaze3d.platform.InputConstants.KEY_NUMPADENTER) {
            addWord();
            return true;
        }
        if (key == Game.BACKSPACE) {
            if (!input.isEmpty()) input.setLength(input.length() - 1);
            return true;
        }
        return false;
    }

    @Override
    protected boolean type(char c) {
        if (c >= ' ' && c != 127 && input.length() < 60) input.append(c);
        return true;
    }
}
