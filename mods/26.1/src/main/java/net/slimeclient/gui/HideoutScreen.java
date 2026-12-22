package net.slimeclient.gui;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.slimeclient.games.Game;
import net.slimeclient.games.GameSound;
import net.slimeclient.games.Gfx;
import net.slimeclient.hideout.Hideout;
import net.slimeclient.hideout.HideoutNet;
import net.slimeclient.net.Friends;

import java.util.ArrayList;
import java.util.List;

/**
 * 2.43: the Slime Hideouts (Slime menu, main menu): go into yours or your clan's, visit friends, find a player or clan, who
 * may come in, daytime and music, and – for the clan leader and moderators – who may build in the clan hideout.
 */
public class HideoutScreen extends SlimeScreen {
    private static final int ACCENT = 0xFF7CFF6B, GOLD = 0xFFFFC94D, SOFT = 0xFF8C9A90, CARD = 0xFF121814, LINE = 0xFF1E2621;
    private static final String[] TABS = {"Friends", "Find", "Settings", "Clan builders"};
    private final Screen parent;
    private final List<float[]> areas = new ArrayList<>();
    private final List<Runnable> actions = new ArrayList<>();
    private final StringBuilder input = new StringBuilder();
    private int tab;
    private boolean clanSettings;
    private float open, scroll, scrollMax;
    private long lastNanos, messageAt;
    private String message;
    private JsonArray found;

    public HideoutScreen(Screen parent) {
        super("Slime Hideouts");
        this.parent = parent;
        HideoutNet.refresh();
        if (Hideout.message != null && !Hideout.busy()) say(Hideout.message);
        Hideout.message = null;
    }

    public static void open(Screen parent) {
        show(new HideoutScreen(parent));
    }

    /** For the dev test. */
    public void tab(int t) {
        tab = t;
    }

    private void hit(float x, float y, float w, float h, Runnable r) {
        areas.add(new float[]{x, y, w, h});
        actions.add(r);
    }

    private void say(String s) {
        message = s;
        messageAt = System.currentTimeMillis();
    }

    private static String s(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : "";
    }

    private static boolean b(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() && o.get(k).getAsBoolean();
    }

    private static int i(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsInt() : 0;
    }

    private static int color(String hex, int def) {
        try {
            return 0xFF000000 | Integer.parseInt(hex.replace("#", ""), 16);
        } catch (RuntimeException e) {
            return def;
        }
    }

    @Override
    protected void draw(GuiGraphicsExtractor ctx, int mx, int my, float delta) {
        long now = System.nanoTime();
        float dt = lastNanos == 0 ? 0 : Math.min(0.05f, (now - lastNanos) / 1e9f);
        lastNanos = now;
        open = Math.min(1, open + dt * 5);
        areas.clear();
        actions.clear();
        if (Hideout.message != null && !Hideout.busy()) {
            say(Hideout.message);
            Hideout.message = null;
        }
        float w = Math.min(width - 16, 490), h = Math.min(height - 16, 300), x = (width - w) / 2, y = (height - h) / 2 + (1 - open) * 10;
        Gfx.glow(ctx, x, y, w, h, 12, Gfx.alpha(ACCENT, 0.22f * open), 14);
        Gfx.round(ctx, x, y, w, h, 12, 0xF60B0F0D);
        Gfx.outline(ctx, x, y, w, h, 12, 1, LINE);
        boolean bh = Gfx.in(mx, my, x + 8, y + 8, 22, 18);
        Gfx.round(ctx, x + 8, y + 8, 22, 18, 6, bh ? 0xFF26302A : 0xFF161D19);
        Gfx.center(ctx, "<", x + 19, y + 13, bh ? ACCENT : 0xFFD8E0DA, 1);
        hit(x + 8, y + 8, 22, 18, () -> show(parent));
        Gfx.shadowText(ctx, "Slime Hideouts", x + 38, y + 8, 0xFFFFFFFF, 1.25f);
        Gfx.text(ctx, "A small world of your own. Visitors can look around, but never change anything.", x + 38, y + 22, SOFT, 0.62f);
        if (!Friends.connected()) {
            Gfx.center(ctx, "Start Minecraft from the Slime launcher to use hideouts.", x + w / 2, y + h / 2, 0xFFE8F0EA, 0.9f);
            return;
        }
        JsonObject d = HideoutNet.data;
        if (Hideout.busy()) {
            loading(ctx, x, y, w, h);
            return;
        }
        if (d == null) {
            Gfx.center(ctx, HideoutNet.error != null ? HideoutNet.error : "Loading…", x + w / 2, y + h / 2, 0xFFE8F0EA, 0.9f);
            return;
        }
        float top = y + 40, bottom = y + h - 10, lw = (w - 30) * 0.44f, left = x + 10, right = left + lw + 10, rw = w - 30 - lw;
        JsonObject mine = d.getAsJsonObject("me"), clan = d.get("clan").isJsonObject() ? d.getAsJsonObject("clan") : null;
        float cy = top;
        if (Hideout.inside()) {
            Gfx.round(ctx, left, cy, lw, 34, 8, 0xFF152319);
            Gfx.outline(ctx, left, cy, lw, 34, 8, 1, Gfx.alpha(ACCENT, 0.5f));
            Gfx.text(ctx, "You are in", left + 9, cy + 7, SOFT, 0.6f);
            Gfx.text(ctx, fit(Hideout.title, lw - 70, 0.85f), left + 9, cy + 17, 0xFFFFFFFF, 0.85f);
            Gfx.button(ctx, "Leave", left + lw - 52, cy + 8, 44, 18, mx, my, 0xFFFF7A7A, false);
            hit(left + lw - 52, cy + 8, 44, 18, () -> Hideout.leave(null));
            cy += 40;
        }
        cy = place(ctx, mx, my, mine, "My Hideout", ACCENT, left, cy, lw, i(mine, "visits") + (i(mine, "visits") == 1 ? " visit" : " visits") + " so far");
        if (clan != null) {
            String role = b(clan, "edit") ? "You can build here" : "You can visit – builders are picked by the leader";
            place(ctx, mx, my, clan, "[" + s(clan, "tag") + "] " + s(clan, "name"), color(s(clan, "color"), GOLD), left, cy, lw, role);
        } else {
            Gfx.round(ctx, left, cy, lw, 40, 8, CARD);
            Gfx.outline(ctx, left, cy, lw, 40, 8, 1, LINE);
            Gfx.text(ctx, "Clan Hideout", left + 9, cy + 9, 0xFFB8C4BB, 0.85f);
            Gfx.text(ctx, "Join or start a clan to build one together.", left + 9, cy + 23, SOFT, 0.6f);
        }

        float tx = right;
        for (int i = 0; i < TABS.length; i++) {
            if (i == 3 && clan == null) continue;
            float tw = Gfx.width(TABS[i], 0.7f) + 14;
            boolean on = tab == i, hv = Gfx.in(mx, my, tx, top, tw, 16);
            Gfx.round(ctx, tx, top, tw, 16, 6, on ? 0xFF1E3324 : hv ? 0xFF1A211D : 0xFF111613);
            Gfx.center(ctx, TABS[i], tx + tw / 2, top + 5.5f, on ? ACCENT : hv ? 0xFFFFFFFF : 0xFFB0BAB3, 0.7f);
            int k = i;
            hit(tx, top, tw, 16, () -> {
                tab = k;
                scroll = 0;
            });
            tx += tw + 4;
        }
        float by = top + 22, bh2 = bottom - by;
        Gfx.round(ctx, right, by, rw, bh2, 8, 0xFF0F1411);
        Gfx.outline(ctx, right, by, rw, bh2, 8, 1, LINE);
        scrollMax = 0;
        switch (tab) {
            case 1 -> find(ctx, mx, my, right + 8, by + 8, rw - 16, bh2 - 16);
            case 2 -> settings(ctx, mx, my, d, mine, clan, right + 8, by + 8, rw - 16);
            case 3 -> builders(ctx, mx, my, clan, right + 8, by + 8, rw - 16, bh2 - 16);
            default -> friends(ctx, mx, my, d.getAsJsonArray("friends"), right + 8, by + 8, rw - 16, bh2 - 16);
        }
        if (message != null && System.currentTimeMillis() - messageAt < 5000) {
            float mw = Math.min(w - 20, Gfx.width(message, 0.8f) + 20);
            Gfx.round(ctx, x + w / 2 - mw / 2, y + h - 26, mw, 16, 6, 0xF8201A16);
            Gfx.outline(ctx, x + w / 2 - mw / 2, y + h - 26, mw, 16, 6, 1, 0x80FFB45C);
            Gfx.center(ctx, fit(message, mw - 12, 0.8f), x + w / 2, y + h - 21.5f, 0xFFFFE0C0, 0.8f);
        }
    }

    private void loading(GuiGraphicsExtractor ctx, float x, float y, float w, float h) {
        double t = System.nanoTime() / 1e9;
        for (int i = 0; i < 5; i++) {
            float a = (float) Math.max(0, Math.sin(t * 4 - i * 0.6));
            Gfx.round(ctx, x + w / 2 - 38 + i * 16, y + h / 2 - 16 - a * 9, 11, 11, 4, Gfx.mix(0xFF2A4A32, ACCENT, 0.3f + a * 0.7f));
        }
        Gfx.center(ctx, "Opening the hideout…", x + w / 2, y + h / 2 + 8, 0xFFE8F0EA, 0.95f);
    }

    /** One of the two big cards on the left. */
    private float place(GuiGraphicsExtractor ctx, int mx, int my, JsonObject o, String name, int col, float x, float y, float w, String sub) {
        float h = 58;
        boolean here = Hideout.inside() && Hideout.key.equals(s(o, "key"));
        Gfx.round(ctx, x, y, w, h, 8, CARD);
        Gfx.gradient(ctx, x + 1, y + 1, w - 2, 20, Gfx.alpha(col, 0.16f), Gfx.alpha(col, 0), 10);
        Gfx.outline(ctx, x, y, w, h, 8, 1, Gfx.alpha(col, 0.35f));
        // a little house
        float hx = x + 10, hy = y + 9;
        for (int i = 0; i < 7; i++) Gfx.rect(ctx, hx + 7 - i, hy + i, 1 + i * 2, 1, col);
        Gfx.rect(ctx, hx + 2, hy + 7, 11, 8, Gfx.shade(col, 0.75f));
        Gfx.rect(ctx, hx + 6, hy + 10, 3, 5, 0xFF0B0F0D);
        Gfx.text(ctx, fit(name, w - 46, 0.95f), x + 32, y + 8, 0xFFFFFFFF, 0.95f);
        Gfx.text(ctx, fit(sub, w - 42, 0.58f), x + 32, y + 20, SOFT, 0.58f);
        int in = i(o, "inside");
        if (in > 0) {
            Gfx.circle(ctx, x + 14, y + 44, 2.5f, ACCENT);
            Gfx.text(ctx, in + " inside", x + 20, y + 41, ACCENT, 0.65f);
        } else Gfx.text(ctx, i(o, "size") + " x " + i(o, "size") + " blocks", x + 10, y + 41, 0xFF6F7D74, 0.62f);
        Gfx.button(ctx, here ? "You are here" : "Enter", x + w - 76, y + 34, 68, 18, mx, my, col, !here);
        if (!here) hit(x + w - 76, y + 34, 68, 18, () -> Hideout.enter(s(o, "key")));
        return y + h + 6;
    }

    private void friends(GuiGraphicsExtractor ctx, int mx, int my, JsonArray list, float x, float y, float w, float h) {
        if (list.isEmpty()) {
            Gfx.center(ctx, "No friends yet – add some in the Friends screen.", x + w / 2, y + h / 2 - 4, SOFT, 0.7f);
            return;
        }
        float row = 24;
        scrollMax = Math.max(0, list.size() * row - h);
        scroll = Math.min(scroll, scrollMax);
        float ry = y - scroll;
        for (JsonElement e : list) {
            JsonObject f = e.getAsJsonObject();
            if (ry >= y - 1 && ry + row - 3 <= y + h + 1) {
                int in = i(f, "inside");
                boolean ok = b(f, "open");
                Gfx.round(ctx, x, ry, w, row - 3, 6, CARD);
                Gfx.text(ctx, fit(s(f, "name"), w - 130, 0.85f), x + 8, ry + 7, ok ? 0xFFFFFFFF : 0xFF7F8D84, 0.85f);
                Gfx.text(ctx, in > 0 ? in + " inside" : ok ? "" : "closed", x + w - 104, ry + 8, in > 0 ? ACCENT : 0xFF6F7D74, 0.62f);
                if (ok) {
                    Gfx.button(ctx, "Visit", x + w - 52, ry + 3, 46, 15, mx, my, ACCENT, in > 0);
                    hit(x + w - 52, ry + 3, 46, 15, () -> Hideout.enter(s(f, "key")));
                }
            }
            ry += row;
        }
    }

    private void find(GuiGraphicsExtractor ctx, int mx, int my, float x, float y, float w, float h) {
        Gfx.text(ctx, "Player name or clan tag", x, y, SOFT, 0.62f);
        Gfx.round(ctx, x, y + 9, w - 56, 18, 6, 0xFF141A16);
        Gfx.outline(ctx, x, y + 9, w - 56, 18, 6, 1, Gfx.alpha(ACCENT, 0.6f));
        boolean caret = (System.currentTimeMillis() / 500) % 2 == 0;
        Gfx.text(ctx, input + (caret ? "_" : ""), x + 7, y + 14.5f, 0xFFFFFFFF, 0.8f);
        Gfx.button(ctx, "Find", x + w - 50, y + 9, 50, 18, mx, my, ACCENT, true);
        hit(x + w - 50, y + 9, 50, 18, this::search);
        if (found == null) return;
        float ry = y + 36;
        for (JsonElement e : found) {
            JsonObject f = e.getAsJsonObject();
            Gfx.round(ctx, x, ry, w, 24, 6, CARD);
            Gfx.text(ctx, fit(s(f, "title"), w - 80, 0.85f), x + 8, ry + 8, 0xFFFFFFFF, 0.85f);
            if (b(f, "open")) {
                Gfx.button(ctx, "Visit", x + w - 54, ry + 4, 48, 16, mx, my, ACCENT, true);
                hit(x + w - 54, ry + 4, 48, 16, () -> Hideout.enter(s(f, "key")));
            } else Gfx.text(ctx, "closed", x + w - 40, ry + 9, 0xFF6F7D74, 0.65f);
            ry += 28;
        }
    }

    private void search() {
        String q = input.toString().trim();
        if (q.isEmpty()) return;
        HideoutNet.find(q, e -> found = e.getAsJsonArray(), err -> {
            found = null;
            say(err);
        });
    }

    private void settings(GuiGraphicsExtractor ctx, int mx, int my, JsonObject d, JsonObject mine, JsonObject clan, float x, float y, float w) {
        boolean two = clan != null && b(clan, "manage");
        if (!two) clanSettings = false;
        if (two) y = chips(ctx, mx, my, null, new String[]{"My Hideout", "Clan Hideout"}, clanSettings ? 1 : 0, x, y, w, k -> clanSettings = k == 1);
        JsonObject o = clanSettings ? clan : mine;
        String[] visits = clanSettings ? new String[]{"members", "all"} : new String[]{"friends", "all", "closed"}, names = clanSettings ? new String[]{"Clan members", "Everyone"} : new String[]{"Friends", "Everyone", "Nobody"};
        y = chips(ctx, mx, my, "WHO CAN VISIT (nobody of them can change anything)", names, index(visits, s(o, "visit")), x, y, w, k -> set("visit", visits[k]));
        String[] times = strings(d.getAsJsonArray("times")), music = strings(d.getAsJsonArray("music"));
        y = chips(ctx, mx, my, "DAYTIME", nice(times), index(times, s(o, "time")), x, y, w, k -> set("time", times[k]));
        chips(ctx, mx, my, "MUSIC (Minecraft discs, played for everyone inside)", nice(music), index(music, s(o, "music")), x, y, w, k -> set("music", music[k]));
    }

    private void set(String k, String v) {
        JsonObject o = new JsonObject();
        o.addProperty("where", clanSettings ? "clan" : "me");
        o.addProperty(k, v);
        HideoutNet.change("/api/hideout/settings", o, err -> {
            if (err != null) say(err);
        });
    }

    private static String[] strings(JsonArray a) {
        String[] s = new String[a.size()];
        for (int i = 0; i < s.length; i++) s[i] = a.get(i).getAsString();
        return s;
    }

    private static String[] nice(String[] in) {
        String[] s = in.clone();
        for (int i = 0; i < s.length; i++) s[i] = s[i].equals("none") ? "No music" : Character.toUpperCase(s[i].charAt(0)) + s[i].substring(1);
        return s;
    }

    private static int index(String[] a, String v) {
        for (int i = 0; i < a.length; i++) if (a[i].equals(v)) return i;
        return -1;
    }

    private float chips(GuiGraphicsExtractor ctx, int mx, int my, String label, String[] names, int on, float x, float y, float w, java.util.function.IntConsumer pick) {
        if (label != null) {
            Gfx.text(ctx, label, x, y, GOLD, 0.56f);
            y += 9;
        }
        float cx = x;
        for (int i = 0; i < names.length; i++) {
            float cw = Gfx.width(names[i], 0.68f) + 12;
            if (cx + cw > x + w) {
                cx = x;
                y += 18;
            }
            boolean hv = Gfx.in(mx, my, cx, y, cw, 15);
            Gfx.round(ctx, cx, y, cw, 15, 6, on == i ? 0xFF1E3324 : hv ? 0xFF232B26 : 0xFF161D19);
            if (on == i) Gfx.outline(ctx, cx, y, cw, 15, 6, 1, Gfx.alpha(ACCENT, 0.7f));
            Gfx.center(ctx, names[i], cx + cw / 2, y + 5, on == i ? ACCENT : 0xFFD0DAD3, 0.68f);
            int k = i;
            if (on != i) hit(cx, y, cw, 15, () -> pick.accept(k));
            cx += cw + 4;
        }
        return y + 23;
    }

    private void builders(GuiGraphicsExtractor ctx, int mx, int my, JsonObject clan, float x, float y, float w, float h) {
        if (clan == null) return;
        boolean manage = b(clan, "manage");
        Gfx.text(ctx, manage ? "Give members the Hideout permission: they can build in the clan hideout." : "The clan leader and moderators pick who can build.", x, y, SOFT, 0.6f);
        y += 11;
        h -= 11;
        JsonArray list = clan.getAsJsonArray("members");
        float row = 22;
        scrollMax = Math.max(0, list.size() * row - h);
        scroll = Math.min(scroll, scrollMax);
        float ry = y - scroll;
        for (JsonElement e : list) {
            JsonObject m = e.getAsJsonObject();
            if (ry >= y - 1 && ry + row - 3 <= y + h + 1) {
                String role = s(m, "role");
                boolean can = b(m, "edit"), fixed = !role.equals("member");
                Gfx.round(ctx, x, ry, w, row - 3, 6, CARD);
                Gfx.text(ctx, fit(s(m, "name"), w - 130, 0.8f), x + 8, ry + 6.5f, 0xFFFFFFFF, 0.8f);
                if (fixed) Gfx.text(ctx, role.equals("leader") ? "Leader – always" : "Moderator – always", x + w - 82, ry + 7, role.equals("leader") ? GOLD : 0xFF7CBCFF, 0.6f);
                else {
                    float sx = x + w - 34;
                    Gfx.text(ctx, can ? "can build" : "visitor", sx - 40, ry + 7, can ? ACCENT : 0xFF6F7D74, 0.6f);
                    Gfx.round(ctx, sx, ry + 4, 26, 11, 5.5f, can ? 0xFF2F7A42 : 0xFF2A332D);
                    Gfx.circle(ctx, sx + (can ? 20 : 6), ry + 9.5f, 4, can ? ACCENT : 0xFF8C9A90);
                    if (manage) hit(sx - 44, ry, 78, row - 3, () -> {
                        JsonObject o = new JsonObject();
                        o.addProperty("name", s(m, "name"));
                        o.addProperty("on", !can);
                        HideoutNet.change("/api/hideout/builder", o, err -> say(err != null ? err : s(m, "name") + (can ? " can no longer build in the clan hideout." : " can build in the clan hideout now.")));
                    });
                }
            }
            ry += row;
        }
    }

    static String fit(String s, float w, float scale) {
        if (Gfx.width(s, scale) <= w) return s;
        while (s.length() > 2 && Gfx.width(s + "…", scale) > w) s = s.substring(0, s.length() - 1);
        return s + "…";
    }

    @Override
    protected boolean click(double mx, double my, int button) {
        for (int i = areas.size() - 1; i >= 0; i--) {
            float[] r = areas.get(i);
            if (!Gfx.in((float) mx, (float) my, r[0], r[1], r[2], r[3])) continue;
            GameSound.play(GameSound.S.TICK, 1.4f, 0.5f);
            actions.get(i).run();
            return true;
        }
        return false;
    }

    @Override
    protected boolean scroll(double mx, double my, double amount) {
        scroll = (float) Math.max(0, Math.min(scrollMax, scroll - amount * 24));
        return true;
    }

    @Override
    protected boolean key(int key, int mods) {
        if (key == Game.ESC) {
            show(parent);
            return true;
        }
        if (tab != 1) return false;
        if (key == Game.ENTER || key == 335) search();
        else if (key == Game.BACKSPACE && !input.isEmpty()) input.setLength(input.length() - 1);
        return true;
    }

    @Override
    protected boolean type(char c) {
        if (tab != 1 || c < 32) return false;
        if (input.length() < 24) input.append(c);
        return true;
    }
}
