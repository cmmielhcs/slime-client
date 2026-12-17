package net.slimeclient.module.impl;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.util.FormattedCharSequence;
import net.slimeclient.chat.ChatFilter;
import net.slimeclient.gui.SlimeScreen;
import net.slimeclient.module.HudModule;
import net.slimeclient.module.setting.Setting;
import net.slimeclient.util.Render2D;

import java.util.ArrayList;
import java.util.List;

/**
 * Split Chat: a second chat window, anywhere on the screen, for the messages you care about (your words, private
 * messages), so they are not lost in a busy server chat.
 */
public final class SplitChatModule extends HudModule {
    public final Setting.Words words = add(new Setting.Words("Split Words", "Messages with these words go to the second chat window."));
    public final Setting.Bool privateMessages = add(new Setting.Bool("Private Messages", true));
    public final Setting.Bool alsoMain = add(new Setting.Bool("Also In Main Chat", false));
    public final Setting.Number lines = add(new Setting.Number("Lines", 8, 3, 20, 1, ""));
    public final Setting.Number boxWidth = add(new Setting.Number("Width", 220, 120, 360, 10, "px"));
    public final Setting.Bool fade = add(new Setting.Bool("Fade Out", true));

    public SplitChatModule() {
        super("Split Chat", "A second chat window you can drag anywhere, for messages with your words and private messages.",
                false, 0.62f, 0.5f);
        settings.removeAll(List.of(chroma, customColors, textColor, labelColor));
    }

    @Override
    public float width() {
        return boxWidth.f();
    }

    @Override
    public float height() {
        return lines.f() * 9 + 14;
    }

    @Override
    public void draw(GuiGraphicsExtractor ctx, boolean editing) {
        float w = width(), h = height();
        boolean open = editing || SlimeScreen.current() instanceof ChatScreen;
        long now = System.currentTimeMillis();
        List<FormattedCharSequence> shown = new ArrayList<>();
        List<Float> alphas = new ArrayList<>();
        var font = mc.font;
        synchronized (ChatFilter.SPLIT) {
            for (int i = ChatFilter.SPLIT.size() - 1; i >= 0 && shown.size() < lines.get(); i--) {
                ChatFilter.Line line = ChatFilter.SPLIT.get(i);
                float age = (now - line.at()) / 1000f;
                float a = open || !fade.on() ? 1 : age < 9 ? 1 : Math.max(0, 1 - (age - 9));
                if (a <= 0) break;
                List<FormattedCharSequence> parts = font.split(line.text(), (int) w - 10);
                for (int k = parts.size() - 1; k >= 0 && shown.size() < lines.get(); k--) {
                    shown.add(parts.get(k));
                    alphas.add(a);
                }
            }
        }
        if (open) {
            if (background.on()) Render2D.roundRect(ctx, 0, 0, w, h, 4, customColors.on() ? backgroundColor.argb() : 0x80101512);
            Render2D.text(ctx, "Split Chat", 5, 3, Render2D.ACCENT, 0.7f, true);
        }
        if (shown.isEmpty()) {
            if (editing) Render2D.text(ctx, "Messages with your words show here", 5, h - 12, 0xFF8C9A90, 0.75f, true);
            return;
        }
        for (int i = 0; i < shown.size(); i++) {
            float a = alphas.get(i), y = h - 11 - i * 9;
            if (!open && background.on()) Render2D.roundRect(ctx, 0, y - 1, w, 9, 0, Render2D.alpha(customColors.on() ? backgroundColor.argb() : 0x80000000, a));
            if (a > 0.05f) Render2D.text(ctx, shown.get(i), 4, y, Render2D.alpha(0xFFFFFFFF, a), 1, true);
        }
    }
}
