package net.slimeclient.module.impl;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ChatComponent;
import net.slimeclient.config.ConfigManager;
import net.slimeclient.module.HudModule;
import net.slimeclient.module.setting.Setting;
import net.slimeclient.util.Render2D;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Chat: drag the chat anywhere (HUD editor), colour messages with your words (and ping), and hide messages with words you
 * never want to see. Until it is dragged the chat stays where Minecraft puts it (rx &lt; 0); ChatMoveMixin moves it.
 */
public final class ChatModule extends HudModule {
    public final Setting.Words highlight = add(new Setting.Words("Highlight Words", "Messages with these words are coloured, and can ping you."));
    public final Setting.Bool myName = add(new Setting.Bool("Highlight My Name", true));
    public final Setting.Color color = add(new Setting.Color("Highlight Color", 0xFFFFD84D));
    public final Setting.Bool ping = add(new Setting.Bool("Highlight Sound", true));
    public final Setting.Bool wholeLine = add(new Setting.Bool("Mark Whole Line", true));
    public final Setting.Words hide = add(new Setting.Words("Hide Words", "Messages with these words are not shown at all."));
    public final Setting.Bool reset = add(new Setting.Bool("Back To Default Position", false));

    public ChatModule() {
        super("Chat", "Drag the chat anywhere in the HUD editor, highlight messages with your words and hide messages you never want to see.",
                false, -1, 0);
        settings.removeAll(List.of(scale, background, chroma, customColors, textColor, labelColor, backgroundColor));
    }

    /** The highlight words, with your name unless it is your own message. */
    public List<String> highlightWords(String low) {
        if (!myName.on() || mc.player == null) return highlight.get();
        String name = mc.player.getName().getString();
        if (low.contains("<" + name.toLowerCase(Locale.ROOT) + ">")) return highlight.get();
        List<String> out = new ArrayList<>(highlight.get());
        out.add(name);
        return out;
    }

    private static double opt(net.minecraft.client.OptionInstance<Double> o) {
        return o.get();
    }

    @Override
    public float width() {
        return (float) (ChatComponent.getWidth(opt(mc.options.chatWidth())) * opt(mc.options.chatScale())) + 8;
    }

    @Override
    public float height() {
        return (float) (ChatComponent.getHeight(opt(mc.options.chatHeightFocused())) * opt(mc.options.chatScale()));
    }

    private static float defaultY(int sh, float h) {
        return sh - 40 - h;
    }

    @Override
    public float screenX(int sw) {
        return rx < 0 ? 0 : super.screenX(sw);
    }

    @Override
    public float screenY(int sh) {
        return rx < 0 ? defaultY(sh, height()) : super.screenY(sh);
    }

    /** How far the chat is moved from where Minecraft draws it, in GUI pixels. */
    public float[] offset() {
        if (rx < 0) return new float[]{0, 0};
        int sw = mc.getWindow().getGuiScaledWidth(), sh = mc.getWindow().getGuiScaledHeight();
        return new float[]{screenX(sw), screenY(sh) - defaultY(sh, height())};
    }

    @Override
    public void onTick() {
        if (scale.get() != 1.0) scale.set(1.0);
        if (reset.on()) {
            reset.set(false);
            rx = -1;
            ry = 0;
            ConfigManager.save();
        }
    }

    @Override
    public void draw(GuiGraphicsExtractor ctx, boolean editing) {
        if (!editing) return;
        float w = width(), h = height();
        Render2D.roundRect(ctx, 0, 0, w, h, 4, 0x40000000);
        Render2D.text(ctx, "Chat", 6, 5, Render2D.ACCENT, 1, true);
        Render2D.text(ctx, "Drag to move the chat", 6, 17, 0xFFB9C7BD, 0.75f, true);
    }
}
