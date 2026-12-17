package net.slimeclient.chat;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.slimeclient.games.GameSound;
import net.slimeclient.module.ModuleManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * What happens to each chat message before Minecraft shows it (ChatFilterMixin): messages with a hidden word are dropped,
 * messages with a split word go to the Split Chat window instead, and highlight words are coloured (with a ping).
 */
public final class ChatFilter {
    private ChatFilter() {}

    public record Line(Component text, long at) {}

    /** The Split Chat window's messages, newest last. */
    public static final List<Line> SPLIT = new ArrayList<>();
    /** Set while the mixin re-sends a changed message, so it is not filtered twice. */
    public static boolean busy;
    private static long lastPing;

    /** The message to show instead of {@code msg}: the same object if nothing changes, null to show nothing in the main chat. */
    public static Component process(Component msg) {
        var chat = ModuleManager.CHAT;
        var split = ModuleManager.SPLIT_CHAT;
        var streamer = ModuleManager.STREAMER;
        if (streamer != null && streamer.isEnabled() && streamer.hidesMessage(msg.getString().toLowerCase(Locale.ROOT))) return null;
        boolean chatOn = chat != null && chat.isEnabled(), splitOn = split != null && split.isEnabled();
        if (!chatOn && !splitOn) return msg;
        String plain = msg.getString();
        String low = plain.toLowerCase(Locale.ROOT);
        if (chatOn && any(low, chat.hide.get()) != null) return null;
        Component shown = msg;
        List<String> marks = chatOn ? chat.highlightWords(low) : List.of();
        if (!marks.isEmpty()) {
            String hit = any(low, marks);
            if (hit != null) {
                shown = highlight(msg, marks, chat.color.argb() & 0xFFFFFF, chat.wholeLine.on());
                long now = System.currentTimeMillis();
                if (chat.ping.on() && now - lastPing > 600) {
                    lastPing = now;
                    GameSound.playAlways(GameSound.S.POINT, 1.15f, 0.8f);
                }
            }
        }
        if (splitOn && (any(low, split.words.get()) != null || (split.privateMessages.on() && isPrivate(low)))) {
            synchronized (SPLIT) {
                SPLIT.add(new Line(shown, System.currentTimeMillis()));
                while (SPLIT.size() > 200) SPLIT.remove(0);
            }
            if (!split.alsoMain.on()) return null;
        }
        return shown;
    }

    /** The usual ways servers show a private message. */
    private static boolean isPrivate(String low) {
        return low.contains(" whispers to you") || low.contains(" -> me") || low.contains("-> you") || low.startsWith("from ")
                || low.contains("[msg]") || low.contains("(msg)") || low.contains(" » me") || low.contains("[me <-");
    }

    private static String any(String low, List<String> words) {
        for (String w : words) {
            String k = w.trim().toLowerCase(Locale.ROOT);
            if (!k.isEmpty() && low.contains(k)) return k;
        }
        return null;
    }

    /** The message with every highlight word in the colour (bold); {@code whole} also marks the line with a bar. */
    public static Component highlight(Component msg, List<String> words, int rgb, boolean whole) {
        MutableComponent out = Component.empty();
        TextColor color = TextColor.fromRgb(rgb);
        if (whole) out.append(Component.literal("▌ ").withStyle(Style.EMPTY.withColor(color)));
        msg.visitUnbounded((style, text) -> {
            String low = text.toLowerCase(Locale.ROOT);
            int i = 0;
            while (i < text.length()) {
                int best = -1, len = 0;
                for (String w : words) {
                    String k = w.trim().toLowerCase(Locale.ROOT);
                    if (k.isEmpty()) continue;
                    int at = low.indexOf(k, i);
                    if (at >= 0 && (best < 0 || at < best)) {
                        best = at;
                        len = k.length();
                    }
                }
                if (best < 0) {
                    out.append(Component.literal(text.substring(i)).withStyle(style));
                    break;
                }
                if (best > i) out.append(Component.literal(text.substring(i, best)).withStyle(style));
                out.append(Component.literal(text.substring(best, best + len)).withStyle(style.withColor(color).withBold(true)));
                i = best + len;
            }
            return Optional.empty();
        }, Style.EMPTY);
        return out;
    }
}
