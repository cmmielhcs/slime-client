package net.slimeclient.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ServerData;
import net.slimeclient.net.TournamentFeed;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static net.slimeclient.util.Render2D.*;

/**
 * 2.42: the tournament card of the main menus (Slime Client and Slime Client Legacy): a countdown before it starts, one
 * click onto the server once it runs, the Discord server, and a quiet card when it is over.
 */
public final class TournamentCard {
    private TournamentCard() {}

    /** Something to click; {@code main}: JOIN NOW. */
    public record Area(float x, float y, float w, float h, boolean main, Runnable run) {}

    private static final int GOLD = 0xFFFFC94D, LIVE = 0xFFFF545C, OVER = 0xFFA6B2AA, DISCORD = 0xFF5865F2;

    public static int color(TournamentFeed.Tournament t) {
        return t.ended() ? OVER : t.started() ? LIVE : GOLD;
    }

    public static float height(TournamentFeed.Tournament t) {
        return t.ended() ? 40 : 63;
    }

    /** Border, glow and content; the caller has drawn its own dark panel below. {@code time}: seconds, for the pulse. */
    public static List<Area> draw(GuiGraphicsExtractor ctx, TournamentFeed.Tournament t, float x, float y, float w, float e, double mx, double my,
                                  float time, Consumer<String> say, Consumer<ServerData> join) {
        List<Area> out = new ArrayList<>();
        boolean live = t.started();
        int main = color(t);
        float h = height(t), pulse = 0.5f + 0.5f * (float) Math.sin(time * 3.4);
        roundRect(ctx, x, y, w, h, 8, alpha(main, 0.10f * e));
        roundOutline(ctx, x, y, w, h, 8, 1, alpha(main, (live ? 0.55f + 0.45f * pulse : 0.5f) * e));
        float hx = x + 8;
        if (live) {
            roundRect(ctx, hx, y + 7.5f, 4, 4, 2, alpha(main, (0.45f + 0.55f * pulse) * e));
            hx += 7;
        }
        String head = t.ended() ? "TOURNAMENT ENDED" : live ? "TOURNAMENT LIVE" : t.startsAt() > 0 ? "TOURNAMENT IN " : "TOURNAMENT SOON";
        text(ctx, head, hx, y + 7, textAlpha(main, e), 0.7f, false);
        if (t.ended()) {
            text(ctx, clip(t.title(), w - 16, 1.05f), x + 8, y + 16, textAlpha(TEXT, e), 1.05f, true);
            text(ctx, clip("It is over - thanks for playing!", w - 16, 0.75f), x + 8, y + 28.5f, textAlpha(SUBTEXT, e), 0.75f, false);
            return out;
        }
        float used = hx - x + width(head) * 0.7f;
        if (!live && t.startsAt() > 0) {
            text(ctx, t.countdown(), x + used, y + 7, textAlpha(TEXT, e), 0.7f, false);
            used += width(t.countdown()) * 0.7f;
        }
        String count = t.players() + "/" + t.maxPlayers();
        float cw = width(count) * 0.7f;
        if (used + cw + 14 < w) text(ctx, count, x + w - 8 - cw, y + 7, textAlpha(SUBTEXT, e), 0.7f, false);
        // the title, and more Slimepoints while you play there
        String boost = t.boostText();
        float bow = boost.isEmpty() ? 0 : width(boost) * 0.7f + 8;
        text(ctx, clip(t.title(), w - 18 - bow, 1.05f), x + 8, y + 16, textAlpha(TEXT, e), 1.05f, true);
        if (bow > 0) {
            roundRect(ctx, x + w - 8 - bow, y + 15, bow, 10, 3, alpha(0xFF7CFF6B, 0.18f * e));
            text(ctx, boost, x + w - 4 - bow, y + 17.2f, textAlpha(0xFF8CFF7E, e), 0.7f, false);
        }
        // the address, and what the winner gets
        String prize = clip(t.prize(), (w - 16) * 0.45f, 0.7f);
        float pw = width(prize) * 0.7f;
        text(ctx, clip(t.server(), w - 22 - pw, 0.75f), x + 8, y + 29, textAlpha(SUBTEXT, e), 0.75f, false);
        text(ctx, prize, x + w - 8 - pw, y + 29, textAlpha(GOLD, e), 0.7f, false);

        float bx = x + 6, by = y + h - 23, bw = w - 12, bh = 17;
        if (!t.discord().isEmpty()) {
            float dw = width("Discord") * 0.8f + 10, dx = x + w - 6 - dw;
            boolean hov = hovered(mx, my, dx, by, dw, bh);
            roundRect(ctx, dx, by, dw, bh, 5, alpha(hov ? lerpColor(DISCORD, 0xFFFFFFFF, 0.2f) : DISCORD, e));
            centeredText(ctx, "Discord", dx + dw / 2, by + bh / 2 - 3.1f, textAlpha(0xFFFFFFFF, e), 0.8f, false);
            out.add(new Area(dx, by, dw, bh, false, () -> say.accept(TournamentFeed.openDiscord(t) ? "Discord opens in your browser" : "Could not open the Discord link")));
            bw -= dw + 4;
        }
        boolean hov = hovered(mx, my, bx, by, bw, bh), sign = !live && !t.joined() && t.canJoin();
        if (live) {
            glow(ctx, bx, by, bw, bh, 5, alpha(main, (hov ? 0.9f : 0.3f + 0.3f * pulse) * e), 5);
            roundRect(ctx, bx, by, bw, bh, 5, alpha(hov ? 0xFFFF6A5E : 0xFFE8364E, e));
            roundRect(ctx, bx + 5, by + 0.5f, bw - 10, 0.75f, 0.4f, alpha(0x60FFFFFF, e));
        } else roundRect(ctx, bx, by, bw, bh, 5, alpha(sign ? hov ? 0xFFFFD873 : 0xFFF2B632 : hov ? 0x34FFFFFF : 0x1CFFFFFF, e));
        String label = live ? "JOIN NOW" : sign ? "Sign up" : t.joined() ? "You're in!" : "Sign-up closed";
        float sc = live ? 1.1f : 0.95f;
        centeredText(ctx, label, bx + bw / 2, by + bh / 2 - 3.8f * sc, textAlpha(sign ? 0xFF2A1A00 : 0xFFFFFFFF, e), sc, live);
        out.add(new Area(bx, by, bw, bh, live, () -> {
            if (live) join(t, say, join);
            else if (sign) TournamentFeed.signUp(t, m -> Minecraft.getInstance().execute(() -> say.accept(m)));
            else say.accept("It starts soon - join from here");
        }));
        return out;
    }

    /** One line for small windows (Legacy): title, address and the button. */
    public static List<Area> strip(GuiGraphicsExtractor ctx, TournamentFeed.Tournament t, float x, float y, float w, float e, double mx, double my,
                                   float time, Consumer<String> say, Consumer<ServerData> join) {
        List<Area> out = new ArrayList<>();
        boolean live = t.started(), sign = !live && !t.ended() && !t.joined() && t.canJoin();
        int main = color(t);
        float h = 16, pulse = 0.5f + 0.5f * (float) Math.sin(time * 3.4);
        roundRect(ctx, x, y, w, h, 6, alpha(0xE00B0F0D, e));
        roundOutline(ctx, x, y, w, h, 6, 1, alpha(main, (live ? 0.55f + 0.45f * pulse : 0.5f) * e));
        String label = live ? "JOIN" : sign ? "Sign up" : "";
        float right = x + w - 3;
        if (!label.isEmpty()) {
            float bw = width(label) * 0.8f + 12, bx = right - bw;
            boolean hov = hovered(mx, my, bx, y + 2.5f, bw, h - 5);
            roundRect(ctx, bx, y + 2.5f, bw, h - 5, 4, alpha(live ? hov ? 0xFFFF6A5E : 0xFFE8364E : hov ? 0xFFFFD873 : 0xFFF2B632, e));
            centeredText(ctx, label, bx + bw / 2, y + 5, textAlpha(live ? 0xFFFFFFFF : 0xFF2A1A00, e), 0.8f, false);
            out.add(new Area(bx, y + 2.5f, bw, h - 5, live, () -> {
                if (live) join(t, say, join);
                else TournamentFeed.signUp(t, m -> Minecraft.getInstance().execute(() -> say.accept(m)));
            }));
            right = bx - 4;
        }
        String head = t.ended() ? "ENDED " : live ? "LIVE " : t.startsAt() > 0 ? t.countdown() + " " : "SOON ";
        text(ctx, head, x + 7, y + 5.2f, textAlpha(main, e), 0.75f, false);
        float tx = x + 7 + width(head) * 0.75f;
        text(ctx, clip(t.title() + (t.ended() ? "" : " - " + t.server()), right - tx, 0.75f), tx, y + 5.2f, textAlpha(TEXT, e), 0.75f, false);
        return out;
    }

    private static void join(TournamentFeed.Tournament t, Consumer<String> say, Consumer<ServerData> join) {
        String mc = net.minecraft.SharedConstants.getCurrentVersion().name();
        if (!t.mc().isEmpty() && !t.mc().equals(mc)) say.accept("This tournament is on Minecraft " + t.mc() + " - join from the launcher");
        else join.accept(new ServerData(t.title(), t.server(), ServerData.Type.OTHER));
    }

    static String clip(String s, float w, float sc) {
        if (width(s) * sc <= w) return s;
        while (s.length() > 1 && width(s + "...") * sc > w) s = s.substring(0, s.length() - 1);
        return s + "...";
    }
}
