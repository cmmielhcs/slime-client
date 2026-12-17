package net.slimeclient.gui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.slimeclient.games.Game;
import net.slimeclient.games.GameSound;
import net.slimeclient.games.Gfx;
import net.slimeclient.net.Clan;
import net.slimeclient.net.Friends;
import net.slimeclient.util.Render2D;

import java.util.ArrayList;
import java.util.List;

/**
 * 2.35: the clan in game (key Y or Slime menu → More → Clan) – the clan chat, the pinned message, the clan level and
 * the Clan Wars running now with the score. Everything else (members, challenges, settings) is in the launcher.
 */
public class ClanScreen extends SlimeScreen {
    private static final int ACCENT = 0xFF7CFF6B, GOLD = 0xFFFFC94D, BLUE = 0xFF7CBCFF;
    private final Screen parent;
    private final List<float[]> areas = new ArrayList<>();
    private final List<Runnable> actions = new ArrayList<>();
    private final StringBuilder input = new StringBuilder();
    private boolean typing = true;
    private float open;
    private long lastNanos;
    private String message;
    private long messageAt;
    private final long openedAt = System.currentTimeMillis();

    public ClanScreen(Screen parent) {
        super("Clan");
        this.parent = parent;
        Clan.poll();
    }

    public static void open(Screen parent) {
        show(new ClanScreen(parent));
    }

    private void hit(float x, float y, float w, float h, Runnable r) {
        areas.add(new float[]{x, y, w, h});
        actions.add(r);
    }

    @Override
    protected void draw(GuiGraphicsExtractor ctx, int mx, int my, float delta) {
        long now = System.nanoTime();
        float dt = lastNanos == 0 ? 0 : Math.min(0.05f, (now - lastNanos) / 1e9f);
        lastNanos = now;
        open = Math.min(1, open + dt * 5);
        areas.clear();
        actions.clear();
        int cc = Clan.inClan ? Clan.color : Render2D.ACCENT;

        float w = Math.min(width - 16, 460), h = Math.min(height - 16, 290);
        float x = (width - w) / 2, y = (height - h) / 2 + (1 - open) * 10;
        Gfx.glow(ctx, x, y, w, h, 12, Gfx.alpha(cc, 0.3f * open), 14);
        Gfx.round(ctx, x, y, w, h, 12, 0xF60B0F0D);
        Gfx.outline(ctx, x, y, w, h, 12, 1, 0xFF1E2621);
        boolean bh = Gfx.in(mx, my, x + 8, y + 8, 22, 18);
        Gfx.round(ctx, x + 8, y + 8, 22, 18, 6, bh ? 0xFF26302A : 0xFF161D19);
        Gfx.center(ctx, "<", x + 19, y + 13, bh ? ACCENT : 0xFFD8E0DA, 1);
        hit(x + 8, y + 8, 22, 18, () -> show(parent));
        if (!Friends.connected()) {
            Gfx.shadowText(ctx, "Clan", x + 38, y + 9, 0xFFFFFFFF, 1.25f);
            Gfx.center(ctx, "Start Minecraft from the Slime launcher to use your clan.", x + w / 2, y + h / 2, 0xFFE8F0EA, 0.9f);
            return;
        }
        if (!Clan.inClan) {
            Gfx.shadowText(ctx, "Clan", x + 38, y + 9, 0xFFFFFFFF, 1.25f);
            Gfx.center(ctx, Clan.known ? "You are not in a clan yet." : "Loading…", x + w / 2, y + h / 2 - 12, 0xFFE8F0EA, 1);
            if (Clan.known) {
                Gfx.center(ctx, "Start or join one in the launcher: Community → Clan.", x + w / 2, y + h / 2 + 2, 0xFF8C9A90, 0.75f);
                Gfx.center(ctx, "Clans get more Slimepoints for play time, a weekly clan chest and Clan Wars.", x + w / 2, y + h / 2 + 14, 0xFF8C9A90, 0.65f);
            }
            return;
        }
        String head = "[" + Clan.tag + "] ";
        Gfx.shadowText(ctx, head, x + 38, y + 9, cc, 1.25f);
        Gfx.shadowText(ctx, Clan.name, x + 38 + Gfx.width(head, 1.25f), y + 9, 0xFFFFFFFF, 1.25f);
        String sub = "Level " + Clan.level + " · " + Clan.online + "/" + Clan.members + " online"
                + (Clan.boost > 0 ? " · +" + Clan.boost + "% Slimepoints for play time now" : "")
                + ("leader".equals(Clan.role) ? " · you lead" : "mod".equals(Clan.role) ? " · you are a moderator" : "");
        Gfx.text(ctx, sub, x + 38, y + 23, 0xFF8C9A90, 0.62f);

        float top = y + 38;
        if (Clan.motd != null && !Clan.motd.isEmpty()) {
            Gfx.round(ctx, x + 10, top, w - 20, 16, 6, Gfx.alpha(cc, 0.14f));
            Gfx.outline(ctx, x + 10, top, w - 20, 16, 6, 1, Gfx.alpha(cc, 0.45f));
            Gfx.text(ctx, fit("Pinned: " + Clan.motd, w - 36, 0.68f), x + 18, top + 5, 0xFFFFFFFF, 0.68f);
            top += 22;
        }
        float bottom = y + h - 10, leftW = (w - 30) * 0.42f, rightW = w - 30 - leftW, left = x + 10, right = left + leftW + 10;

        // ---- wars
        Gfx.text(ctx, "CLAN WARS", left, top, GOLD, 0.6f);
        float wy = top + 10;
        if (Clan.wars.isEmpty()) {
            Gfx.round(ctx, left, wy, leftW, 46, 7, 0xFF121814);
            Gfx.text(ctx, "No Clan War right now.", left + 8, wy + 8, 0xFFE8F0EA, 0.7f);
            Gfx.text(ctx, "Every Monday clans are paired", left + 8, wy + 20, 0xFF7F8D84, 0.6f);
            Gfx.text(ctx, Clan.manages() ? "– or challenge one in the launcher." : "for the war of the week.", left + 8, wy + 30, 0xFF7F8D84, 0.6f);
        }
        for (Clan.War war : Clan.wars) {
            if (wy + 58 > bottom) break;
            Gfx.round(ctx, left, wy, leftW, 54, 7, 0xFF121814);
            boolean ahead = war.me() > war.them(), behind = war.me() < war.them();
            Gfx.outline(ctx, left, wy, leftW, 54, 7, 1, ahead ? 0x806BFF8A : behind ? 0x80FF6B6B : 0xFF1E2621);
            Gfx.text(ctx, fit(("weekly".equals(war.kind()) ? "War of the week · " : "Challenge · ") + war.cat(), leftW - 16, 0.6f), left + 7, wy + 6, 0xFFB8C4BB, 0.6f);
            Gfx.text(ctx, "ends in " + Clan.left(war.end()), left + 7, wy + 15, 0xFF6F7D74, 0.55f);
            Gfx.text(ctx, "[" + war.meTag() + "] " + war.meScore(), left + 7, wy + 26, war.meColor(), 0.85f);
            String th = war.themScore() + " [" + war.themTag() + "]";
            Gfx.text(ctx, th, left + leftW - 7 - Gfx.width(th, 0.85f), wy + 26, war.themColor(), 0.85f);
            double tot = war.me() + war.them();
            float pct = tot <= 0 ? 0.5f : (float) (war.me() / tot), bw = leftW - 14;
            Gfx.round(ctx, left + 7, wy + 41, bw, 5, 2.5f, war.themColor());
            if (pct > 0) Gfx.round(ctx, left + 7, wy + 41, Math.max(5, bw * pct), 5, 2.5f, war.meColor());
            wy += 58;
        }

        // ---- chat
        Gfx.text(ctx, "CLAN CHAT", right, top, GOLD, 0.6f);
        float chatTop = top + 10, chatH = bottom - chatTop - 22;
        Gfx.round(ctx, right, chatTop, rightW, chatH, 6, 0xFF0F1411);
        List<Clan.Line> lines = Clan.chat;
        float cy = chatTop + chatH - 11;
        for (int i = lines.size() - 1; i >= 0 && cy > chatTop + 2; i--) {
            Clan.Line l = lines.get(i);
            if (l.system()) {
                Gfx.text(ctx, fit(l.text(), rightW - 10, 0.6f), right + 5, cy, 0xFF6F7D74, 0.6f);
            } else {
                String n = l.name() + ": ";
                int nc = "leader".equals(l.role()) ? GOLD : "mod".equals(l.role()) ? BLUE : cc;
                Gfx.text(ctx, n, right + 5, cy, nc, 0.62f);
                float nw = Gfx.width(n, 0.62f);
                Gfx.text(ctx, fit(l.text(), rightW - 10 - nw, 0.62f), right + 5 + nw, cy, 0xFFE8F0EA, 0.62f);
            }
            cy -= 9;
        }
        float iy = bottom - 18;
        Gfx.round(ctx, right, iy, rightW - 44, 18, 6, 0xFF141A16);
        Gfx.outline(ctx, right, iy, rightW - 44, 18, 6, 1, typing ? Gfx.alpha(cc, 0.8f) : 0xFF26302A);
        hit(right, iy, rightW - 44, 18, () -> typing = true);
        boolean caret = typing && (System.currentTimeMillis() / 500) % 2 == 0;
        if (input.isEmpty() && !typing) Gfx.text(ctx, "Message your clan…", right + 6, iy + 5.5f, 0xFF5C6B61, 0.75f);
        else Gfx.text(ctx, tail(input + (caret ? "_" : ""), rightW - 56), right + 6, iy + 5.5f, 0xFFFFFFFF, 0.75f);
        Gfx.button(ctx, "Send", right + rightW - 40, iy, 40, 18, mx, my, ACCENT, true);
        hit(right + rightW - 40, iy, 40, 18, this::send);

        if (message != null && System.currentTimeMillis() - messageAt < 3500) {
            float mw = Gfx.width(message, 0.8f) + 20;
            Gfx.round(ctx, x + w / 2 - mw / 2, y + h - 26, mw, 16, 6, 0xF0201A1A);
            Gfx.center(ctx, message, x + w / 2, y + h - 21.5f, 0xFFFFB0B0, 0.8f);
        }
    }

    private static String fit(String s, float w, float scale) {
        if (s == null) return "";
        if (Gfx.width(s, scale) <= w) return s;
        while (s.length() > 2 && Gfx.width(s + "…", scale) > w) s = s.substring(0, s.length() - 1);
        return s + "…";
    }

    private static String tail(String s, float w) {
        while (s.length() > 1 && Gfx.width(s, 0.75f) > w) s = s.substring(1);
        return s;
    }

    private void send() {
        String t = input.toString().trim();
        if (t.isEmpty()) return;
        input.setLength(0);
        Clan.say(t, err -> {
            if (err != null) {
                message = err;
                messageAt = System.currentTimeMillis();
            } else GameSound.play(GameSound.S.TICK, 1.6f, 0.4f);
        });
    }

    @Override
    protected boolean click(double mx, double my, int button) {
        for (int i = areas.size() - 1; i >= 0; i--) {
            float[] r = areas.get(i);
            if (Gfx.in((float) mx, (float) my, r[0], r[1], r[2], r[3])) {
                GameSound.play(GameSound.S.TICK, 1.4f, 0.5f);
                actions.get(i).run();
                return true;
            }
        }
        typing = false;
        return false;
    }

    @Override
    protected boolean key(int key, int mods) {
        if (key == Game.ESC) {
            if (typing && !input.isEmpty()) input.setLength(0);
            else show(parent);
            return true;
        }
        if (!typing) return false;
        if (key == Game.ENTER || key == 335) {
            send();
            return true;
        }
        if (key == Game.BACKSPACE) {
            if (!input.isEmpty()) input.setLength(input.length() - 1);
            return true;
        }
        return true;
    }

    @Override
    protected boolean type(char c) {
        if (System.currentTimeMillis() - openedAt < 250) return true; // the Y that opened the screen
        if (!typing || c < 32 || !Clan.inClan) return false;
        if (input.length() < 200) input.append(c);
        return true;
    }
}
