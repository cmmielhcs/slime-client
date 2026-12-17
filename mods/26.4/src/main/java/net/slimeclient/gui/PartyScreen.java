package net.slimeclient.gui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.slimeclient.games.Game;
import net.slimeclient.games.GameSound;
import net.slimeclient.games.Gfx;
import net.slimeclient.net.Friends;
import net.slimeclient.net.Party;
import net.slimeclient.util.Render2D;

import java.util.ArrayList;
import java.util.List;

/**
 * The party in game: invites to answer, the members and where they play, inviting friends, the leader's warp ("take
 * everyone to my server") and the party chat. The same code on every Minecraft version.
 */
public class PartyScreen extends SlimeScreen {
    private static final int ACCENT = 0xFF7CFF6B, RED = 0xFFFF5D5D, GOLD = 0xFFFFC94D;
    private final Screen parent;
    private final List<float[]> areas = new ArrayList<>();
    private final List<Runnable> actions = new ArrayList<>();
    private final StringBuilder input = new StringBuilder();
    private boolean typing;
    private float open;
    private long lastNanos;
    private String message;
    private boolean messageBad;
    private long messageAt;

    public PartyScreen(Screen parent) {
        super("Party");
        this.parent = parent;
        Party.poll();
        Friends.refresh();
    }

    public static void open(Screen parent) {
        show(new PartyScreen(parent));
    }

    private void hit(float x, float y, float w, float h, Runnable r) {
        areas.add(new float[]{x, y, w, h});
        actions.add(r);
    }

    private void done(String err, String ok) {
        message = err == null ? ok : err;
        messageBad = err != null;
        messageAt = System.currentTimeMillis();
        if (err == null && ok != null) GameSound.play(GameSound.S.COIN);
    }

    @Override
    protected void draw(GuiGraphicsExtractor ctx, int mx, int my, float delta) {
        long now = System.nanoTime();
        float dt = lastNanos == 0 ? 0 : Math.min(0.05f, (now - lastNanos) / 1e9f);
        lastNanos = now;
        open = Math.min(1, open + dt * 5);
        areas.clear();
        actions.clear();
        Friends.keepFresh(15000);

        float w = Math.min(width - 16, 440), h = Math.min(height - 16, 290);
        float x = (width - w) / 2, y = (height - h) / 2 + (1 - open) * 10;
        Gfx.glow(ctx, x, y, w, h, 12, Gfx.alpha(Render2D.ACCENT, 0.3f * open), 14);
        Gfx.round(ctx, x, y, w, h, 12, 0xF60B0F0D);
        Gfx.outline(ctx, x, y, w, h, 12, 1, 0xFF1E2621);
        boolean bh = Gfx.in(mx, my, x + 8, y + 8, 22, 18);
        Gfx.round(ctx, x + 8, y + 8, 22, 18, 6, bh ? 0xFF26302A : 0xFF161D19);
        Gfx.center(ctx, "<", x + 19, y + 13, bh ? ACCENT : 0xFFD8E0DA, 1);
        hit(x + 8, y + 8, 22, 18, () -> show(parent));
        Gfx.shadowText(ctx, "Party", x + 38, y + 9, 0xFFFFFFFF, 1.25f);
        Gfx.text(ctx, Party.inParty ? Party.members.size() + " of 8 · led by " + Party.leader : "Play together with up to 8 friends", x + 38, y + 22, 0xFF8C9A90, 0.65f);
        if (!Friends.connected()) {
            Gfx.center(ctx, "Start Minecraft from the Slime launcher to use parties.", x + w / 2, y + h / 2, 0xFFE8F0EA, 0.9f);
            return;
        }
        if (Party.inParty) {
            Gfx.button(ctx, "Leave", x + w - 58, y + 9, 48, 18, mx, my, RED, false);
            hit(x + w - 58, y + 9, 48, 18, () -> Party.leave(err -> done(err, "You left the party")));
        }

        float ly = y + 36;
        // invites waiting for you
        for (Party.Invite inv : Party.invites) {
            Gfx.round(ctx, x + 10, ly, w - 20, 22, 7, 0xFF132217);
            Gfx.outline(ctx, x + 10, ly, w - 20, 22, 7, 1, Gfx.alpha(ACCENT, 0.5f));
            Gfx.text(ctx, inv.from() + " invited you (" + inv.size() + " in the party)", x + 18, ly + 7, 0xFFFFFFFF, 0.8f);
            Gfx.button(ctx, "Join", x + w - 106, ly + 4, 44, 14, mx, my, ACCENT, true);
            hit(x + w - 106, ly + 4, 44, 14, () -> Party.accept(inv, err -> done(err, "You joined " + inv.from() + "'s party")));
            Gfx.button(ctx, "No", x + w - 58, ly + 4, 40, 14, mx, my, RED, false);
            hit(x + w - 58, ly + 4, 40, 14, () -> Party.decline(inv, err -> done(err, null)));
            ly += 26;
        }
        // a warp to follow
        if (Party.offer != null) {
            Gfx.glow(ctx, x + 10, ly, w - 20, 22, 7, Gfx.alpha(ACCENT, 0.4f), 6);
            Gfx.round(ctx, x + 10, ly, w - 20, 22, 7, 0xFF1C3A22);
            Gfx.text(ctx, Party.offer.by() + " warps the party to " + Party.offer.server(), x + 18, ly + 7, 0xFFFFFFFF, 0.8f);
            Gfx.button(ctx, "Join now", x + w - 74, ly + 4, 58, 14, mx, my, ACCENT, true);
            hit(x + w - 74, ly + 4, 58, 14, () -> Party.acceptWarp(minecraft));
            ly += 26;
        }

        float colW = (w - 30) / 2, left = x + 10, right = x + 20 + colW, top = ly, bottom = y + h - 10;
        // members
        Gfx.text(ctx, Party.inParty ? "MEMBERS" : "INVITE FRIENDS", left, top, GOLD, 0.6f);
        float my2 = top + 10;
        if (Party.inParty) {
            for (Party.Member m : Party.members) {
                Gfx.round(ctx, left, my2, colW, 20, 6, 0xFF121814);
                boolean on = !"Offline".equals(m.where());
                Gfx.circle(ctx, left + 9, my2 + 10, 3, on ? ACCENT : 0xFF3A4440);
                Gfx.text(ctx, (m.leader() ? "★ " : "") + m.name(), left + 16, my2 + 3, m.leader() ? GOLD : 0xFFFFFFFF, 0.75f);
                Gfx.text(ctx, m.where(), left + 16, my2 + 11.5f, 0xFF7F8D84, 0.55f);
                if (Party.isLeader && !m.leader()) {
                    Gfx.button(ctx, "x", left + colW - 18, my2 + 4, 14, 12, mx, my, RED, false);
                    hit(left + colW - 18, my2 + 4, 14, 12, () -> Party.kick(m.name(), err -> done(err, m.name() + " removed")));
                    Gfx.button(ctx, "Lead", left + colW - 50, my2 + 4, 30, 12, mx, my, GOLD, false);
                    hit(left + colW - 50, my2 + 4, 30, 12, () -> Party.promote(m.name(), err -> done(err, m.name() + " leads now")));
                }
                my2 += 22;
            }
            for (String p : Party.pending) {
                Gfx.round(ctx, left, my2, colW, 14, 5, 0xFF0F1411);
                Gfx.text(ctx, p + " – invited…", left + 8, my2 + 4, 0xFF6F7D74, 0.6f);
                my2 += 16;
            }
            if (Party.isLeader) {
                my2 += 4;
                Gfx.button(ctx, "Warp party to my server", left, my2, colW, 18, mx, my, ACCENT, true);
                hit(left, my2, colW, 18, () -> Party.warpHere(err -> done(err, "Everyone gets asked to join you")));
                my2 += 24;
            }
            Gfx.text(ctx, "INVITE", left, my2, GOLD, 0.6f);
            my2 += 10;
        }
        // friends to invite (mutual and not in the party yet)
        int shown = 0;
        for (Friends.Friend f : Friends.list()) {
            if (!f.mutual() || my2 + 18 > bottom) continue;
            boolean in = false;
            for (Party.Member m : Party.members) if (m.name().equalsIgnoreCase(f.name())) in = true;
            if (in || Party.pending.contains(f.name())) continue;
            Gfx.round(ctx, left, my2, colW, 16, 5, 0xFF121814);
            Gfx.circle(ctx, left + 8, my2 + 8, 2.5f, f.online() ? ACCENT : 0xFF3A4440);
            Gfx.text(ctx, f.name(), left + 15, my2 + 4.5f, f.online() ? 0xFFFFFFFF : 0xFFB0BAB3, 0.7f);
            Gfx.button(ctx, "Invite", left + colW - 44, my2 + 2, 40, 12, mx, my, ACCENT, true);
            hit(left + colW - 44, my2 + 2, 40, 12, () -> Party.invite(f.name(), err -> done(err, "Invited " + f.name())));
            my2 += 18;
            shown++;
        }
        if (shown == 0) Gfx.text(ctx, Friends.list().isEmpty() ? "Add friends first (Slime menu → Friends)." : "Everyone is invited.", left, my2 + 2, 0xFF6F7D74, 0.6f);

        // chat
        Gfx.text(ctx, "PARTY CHAT", right, top, GOLD, 0.6f);
        float chatTop = top + 10, chatH = bottom - chatTop - 22;
        Gfx.round(ctx, right, chatTop, colW, chatH, 6, 0xFF0F1411);
        if (!Party.inParty) {
            Gfx.center(ctx, "Invite a friend to start a party.", right + colW / 2, chatTop + chatH / 2 - 4, 0xFF6F7D74, 0.65f);
        } else {
            List<Party.Line> lines = Party.chat;
            float cy = chatTop + chatH - 11;
            for (int i = lines.size() - 1; i >= 0 && cy > chatTop + 2; i--) {
                Party.Line l = lines.get(i);
                String t = l.system() ? l.text() : l.from() + ": " + l.text();
                if (Gfx.width(t, 0.62f) > colW - 10) {
                    while (t.length() > 4 && Gfx.width(t + "…", 0.62f) > colW - 10) t = t.substring(0, t.length() - 1);
                    t += "…";
                }
                Gfx.text(ctx, t, right + 5, cy, l.system() ? 0xFF6F7D74 : 0xFFE8F0EA, 0.62f);
                cy -= 9;
            }
            float iy = bottom - 18;
            Gfx.round(ctx, right, iy, colW - 44, 18, 6, 0xFF141A16);
            Gfx.outline(ctx, right, iy, colW - 44, 18, 6, 1, typing ? Gfx.alpha(ACCENT, 0.8f) : 0xFF26302A);
            hit(right, iy, colW - 44, 18, () -> typing = true);
            boolean caret = typing && (System.currentTimeMillis() / 500) % 2 == 0;
            if (input.isEmpty() && !typing) Gfx.text(ctx, "Say something…", right + 6, iy + 5.5f, 0xFF5C6B61, 0.75f);
            else Gfx.text(ctx, tail(input + (caret ? "_" : ""), colW - 56), right + 6, iy + 5.5f, 0xFFFFFFFF, 0.75f);
            Gfx.button(ctx, "Send", right + colW - 40, iy, 40, 18, mx, my, ACCENT, true);
            hit(right + colW - 40, iy, 40, 18, this::send);
        }
        if (message != null && System.currentTimeMillis() - messageAt < 3500) {
            float mw = Gfx.width(message, 0.8f) + 20;
            Gfx.round(ctx, x + w / 2 - mw / 2, y + h - 26, mw, 16, 6, messageBad ? 0xF0201A1A : 0xF0122016);
            Gfx.center(ctx, message, x + w / 2, y + h - 21.5f, messageBad ? 0xFFFFB0B0 : 0xFFB8FFB0, 0.8f);
        }
    }

    private static String tail(String s, float w) {
        while (s.length() > 1 && Gfx.width(s, 0.75f) > w) s = s.substring(1);
        return s;
    }

    private void send() {
        String t = input.toString().trim();
        if (t.isEmpty()) return;
        input.setLength(0);
        Party.say(t, err -> {
            if (err != null) done(err, null);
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
            if (typing) typing = false;
            else show(parent);
            return true;
        }
        if (!typing) return false;
        if (key == Game.ENTER || key == com.mojang.blaze3d.platform.InputConstants.KEY_NUMPADENTER) {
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
        if (!typing || c < 32) return false;
        if (input.length() < 200) input.append(c);
        return true;
    }
}
