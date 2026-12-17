package net.slimeclient.gui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.slimeclient.games.Game;
import net.slimeclient.games.GameSound;
import net.slimeclient.games.Gfx;
import net.slimeclient.net.FriendWorlds;
import net.slimeclient.net.Friends;
import net.slimeclient.util.Render2D;

import java.util.ArrayList;
import java.util.List;

/**
 * Your Slime friends in game: who is online and where, join them (their server or the world they host), play a game
 * with them, add new friends and answer friend requests.
 */
public class FriendsScreen extends SlimeScreen {
    private static final int ACCENT = 0xFF7CFF6B, RED = 0xFFFF5D5D;
    private final Screen parent;
    private final StringBuilder input = new StringBuilder();
    private final List<float[]> areas = new ArrayList<>();
    private final List<Runnable> actions = new ArrayList<>();
    private boolean typing;
    private float open, time;
    private int scroll;
    private String message, confirmRemove;
    private boolean messageBad;
    private long messageAt, lastNanos;

    public FriendsScreen(Screen parent) {
        super("Friends");
        this.parent = parent;
        Friends.refresh();
    }

    public static void open(Screen parent) {
        show(new FriendsScreen(parent));
    }

    private void hit(float x, float y, float w, float h, Runnable r) {
        areas.add(new float[]{x, y, w, h});
        actions.add(r);
    }

    private void say(String text, boolean bad) {
        message = text;
        messageBad = bad;
        messageAt = System.currentTimeMillis();
    }

    private void addFriend(String name) {
        String n = name.trim();
        if (n.isEmpty()) return;
        Friends.add(n, err -> {
            if (err == null) {
                say("Friend request sent to " + n, false);
                GameSound.play(GameSound.S.COIN);
            } else say(err, true);
        });
    }

    @Override
    protected void draw(GuiGraphicsExtractor ctx, int mx, int my, float delta) {
        long now = System.nanoTime();
        float dt = lastNanos == 0 ? 0 : Math.min(0.05f, (now - lastNanos) / 1e9f);
        lastNanos = now;
        time += dt;
        open = Math.min(1, open + dt * 5);
        Friends.keepFresh(8000);
        areas.clear();
        actions.clear();

        float w = Math.min(width - 16, 420), h = Math.min(height - 16, 300);
        float x = (width - w) / 2, y = (height - h) / 2 + (1 - open) * 10;
        Gfx.glow(ctx, x, y, w, h, 12, Gfx.alpha(Render2D.ACCENT, 0.32f * open), 14);
        Gfx.round(ctx, x, y, w, h, 12, 0xF60B0F0D);
        Gfx.outline(ctx, x, y, w, h, 12, 1, 0xFF1E2621);

        // header
        boolean bh = Gfx.in(mx, my, x + 8, y + 8, 22, 18);
        Gfx.round(ctx, x + 8, y + 8, 22, 18, 6, bh ? 0xFF26302A : 0xFF161D19);
        Gfx.center(ctx, "<", x + 19, y + 13, bh ? ACCENT : 0xFFD8E0DA, 1);
        hit(x + 8, y + 8, 22, 18, () -> show(parent));
        List<Friends.Friend> friends = Friends.list();
        int online = 0;
        for (Friends.Friend f : friends) if (f.online()) online++;
        Gfx.shadowText(ctx, "Friends", x + 38, y + 9, 0xFFFFFFFF, 1.25f);
        Gfx.text(ctx, friends.isEmpty() ? "Your Slime Client friends" : online + " of " + friends.size() + " online", x + 38, y + 22, 0xFF8C9A90, 0.65f);
        float hbx = x + w - 150;
        Gfx.button(ctx, "Minigames", hbx, y + 9, 70, 18, mx, my, 0xFFFFC94D, false);
        hit(hbx, y + 9, 70, 18, () -> MinigamesScreen.open(this));
        Gfx.button(ctx, "Worlds", hbx + 76, y + 9, 64, 18, mx, my, 0xFF4DB8FF, false);
        hit(hbx + 76, y + 9, 64, 18, () -> show(new FriendWorldsScreen(this)));

        if (!Friends.connected()) {
            Gfx.center(ctx, "Start Minecraft from the Slime launcher", x + w / 2, y + h / 2 - 10, 0xFFE8F0EA, 1);
            Gfx.center(ctx, "and sign in to see your friends here.", x + w / 2, y + h / 2 + 4, 0xFF8C9A90, 0.85f);
            drawMessage(ctx, x, y, w, h);
            return;
        }

        // add a friend
        float fy = y + 36, fw = w - 90;
        Gfx.round(ctx, x + 10, fy, fw, 20, 6, 0xFF141A16);
        Gfx.outline(ctx, x + 10, fy, fw, 20, 6, 1, typing ? Gfx.alpha(ACCENT, 0.8f) : 0xFF26302A);
        hit(x + 10, fy, fw, 20, () -> typing = true);
        boolean caret = typing && (System.currentTimeMillis() / 500) % 2 == 0;
        if (input.isEmpty() && !typing) Gfx.text(ctx, "Add a friend by their Minecraft name…", x + 17, fy + 6.5f, 0xFF5C6B61, 0.85f);
        else Gfx.text(ctx, input + (caret ? "_" : ""), x + 17, fy + 6.5f, 0xFFFFFFFF, 0.85f);
        Gfx.button(ctx, "Add", x + w - 74, fy, 64, 20, mx, my, ACCENT, true);
        hit(x + w - 74, fy, 64, 20, () -> {
            addFriend(input.toString());
            input.setLength(0);
        });

        float ly = fy + 28;
        // friend requests
        List<String> requests = Friends.requests();
        if (!requests.isEmpty()) {
            Gfx.text(ctx, "FRIEND REQUESTS", x + 12, ly, 0xFFFFC94D, 0.6f);
            ly += 9;
            float rx = x + 10;
            for (String r : requests) {
                float rw = Gfx.width(r, 0.8f) + 62;
                if (rx + rw > x + w - 10) break;
                Gfx.round(ctx, rx, ly, rw, 18, 6, 0xFF1C1A12);
                Gfx.outline(ctx, rx, ly, rw, 18, 6, 1, 0x66FFC94D);
                Gfx.text(ctx, r, rx + 7, ly + 5, 0xFFFFFFFF, 0.8f);
                Gfx.button(ctx, "Accept", rx + rw - 48, ly + 2, 44, 14, mx, my, ACCENT, true);
                hit(rx + rw - 48, ly + 2, 44, 14, () -> addFriend(r));
                rx += rw + 6;
            }
            ly += 24;
        }

        // the list
        float listTop = ly, listBottom = y + h - 10, rowH = 30;
        int fit = Math.max(1, (int) ((listBottom - listTop) / rowH));
        scroll = Math.max(0, Math.min(scroll, Math.max(0, friends.size() - fit)));
        if (friends.isEmpty()) {
            String t = Friends.loaded() ? "No friends yet – add someone above!" : "Loading your friends…";
            Gfx.center(ctx, t, x + w / 2, listTop + 30, 0xFF8C9A90, 0.9f);
        }
        for (int i = scroll; i < Math.min(friends.size(), scroll + fit); i++) {
            Friends.Friend f = friends.get(i);
            float ry = listTop + (i - scroll) * rowH;
            boolean hv = Gfx.in(mx, my, x + 10, ry, w - 20, rowH - 4);
            Gfx.round(ctx, x + 10, ry, w - 20, rowH - 4, 7, hv ? 0xFF18201B : 0xFF121814);
            // status dot
            int dot = !f.mutual() ? 0xFF6F7D74 : f.world() != null ? 0xFF4DB8FF : f.online() ? ACCENT : 0xFF3A4440;
            if (f.online()) Gfx.circle(ctx, x + 22, ry + 13, 5 + (float) Math.sin(time * 3 + i) * 0.8f, Gfx.alpha(dot, 0.25f));
            Gfx.circle(ctx, x + 22, ry + 13, 3.5f, dot);
            Gfx.text(ctx, f.name(), x + 32, ry + 5, f.online() ? 0xFFFFFFFF : 0xFFB0BAB3, 0.9f);
            if (f.plus()) Gfx.text(ctx, "+", x + 34 + Gfx.width(f.name(), 0.9f), ry + 4, 0xFFFFC94D, 0.9f);
            Gfx.text(ctx, f.where(), x + 32, ry + 15.5f, 0xFF7F8D84, 0.68f);

            float bx = x + w - 18;
            // remove (asks once more)
            boolean sure = f.name().equals(confirmRemove);
            float xw = sure ? 52 : 16;
            bx -= xw;
            Gfx.button(ctx, sure ? "Remove?" : "x", bx, ry + 6, xw, 14, mx, my, RED, sure);
            hit(bx, ry + 6, xw, 14, () -> {
                if (!f.name().equals(confirmRemove)) {
                    confirmRemove = f.name();
                    return;
                }
                confirmRemove = null;
                Friends.remove(f.name(), err -> say(err == null ? f.name() + " removed" : err, err != null));
            });
            if (f.mutual()) {
                bx -= 44;
                Gfx.button(ctx, "Play", bx, ry + 6, 40, 14, mx, my, 0xFFFFC94D, false);
                hit(bx, ry + 6, 40, 14, () -> MinigamesScreen.open(this));
            }
            if (f.online() && f.joinable()) {
                bx -= 44;
                Gfx.button(ctx, "Join", bx, ry + 6, 40, 14, mx, my, ACCENT, true);
                hit(bx, ry + 6, 40, 14, () -> {
                    GameSound.play(GameSound.S.START);
                    if (f.world() != null) say("Asking the Slime launcher to join " + f.name() + "'s world…", false);
                    Friends.join(minecraft, f);
                });
            }
        }
        if (friends.size() > fit) {
            float track = listBottom - listTop, bar = Math.max(14, track * fit / friends.size());
            float by = listTop + (track - bar) * scroll / Math.max(1, friends.size() - fit);
            Gfx.round(ctx, x + w - 7, by, 3, bar, 1.5f, 0x55FFFFFF);
        }
        String fwMsg = FriendWorlds.message();
        if (fwMsg != null && (message == null || System.currentTimeMillis() - messageAt > 3500)) say(fwMsg, true);
        drawMessage(ctx, x, y, w, h);
    }

    private void drawMessage(GuiGraphicsExtractor ctx, float x, float y, float w, float h) {
        if (message == null || System.currentTimeMillis() - messageAt > 3500) return;
        float mw = Gfx.width(message, 0.8f) + 20;
        Gfx.round(ctx, x + w / 2 - mw / 2, y + h - 26, mw, 16, 6, messageBad ? 0xF0201A1A : 0xF0122016);
        Gfx.center(ctx, message, x + w / 2, y + h - 21.5f, messageBad ? 0xFFFFB0B0 : 0xFFB8FFB0, 0.8f);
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
        confirmRemove = null;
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
            if (typing) typing = false;
            else show(parent);
            return true;
        }
        if (!typing) return false;
        if (key == Game.ENTER || key == com.mojang.blaze3d.platform.InputConstants.KEY_NUMPADENTER) {
            addFriend(input.toString());
            input.setLength(0);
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
        if (!typing) {
            if (Character.isLetterOrDigit(c) || c == '_') typing = true;
            else return false;
        }
        if ((Character.isLetterOrDigit(c) || c == '_') && input.length() < 16) input.append(c);
        return true;
    }
}
