package net.slimeclient.gui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.slimeclient.games.Game;
import net.slimeclient.games.GameSound;
import net.slimeclient.games.Gfx;
import net.slimeclient.net.Friends;
import net.slimeclient.net.Party;
import net.slimeclient.util.Render2D;
import net.slimeclient.world.Waypoints;

import java.util.ArrayList;
import java.util.List;

/**
 * Your waypoints in this world: add one where you stand, rename by adding again, hide, recolour, delete, and share with a
 * friend or the whole party. Waypoints friends shared with you wait at the top. The same code on every Minecraft version.
 */
public class WaypointsScreen extends SlimeScreen {
    private static final int ACCENT = 0xFF7CFF6B, RED = 0xFFFF5D5D, BLUE = 0xFF4DB8FF;
    private final Screen parent;
    private final List<float[]> areas = new ArrayList<>();
    private final List<Runnable> actions = new ArrayList<>();
    private final StringBuilder input = new StringBuilder();
    private boolean typing;
    private float open;
    private long lastNanos;
    private int scroll;
    private List<Waypoints.Point> points;
    private Waypoints.Point sharing;
    private String message, confirmDelete;
    private boolean messageBad;
    private long messageAt;

    public WaypointsScreen(Screen parent, boolean quickAdd) {
        super("Waypoints");
        this.parent = parent;
        this.points = Waypoints.list();
        this.typing = quickAdd;
        Friends.refresh();
    }

    public static void open(Screen parent) {
        show(new WaypointsScreen(parent, false));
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

    private void commit() {
        Waypoints.store(points);
    }

    private void addHere() {
        if (minecraft.player == null) {
            say("Join a world first", true);
            return;
        }
        String n = input.toString().trim();
        Waypoints.Point p = Waypoints.here(n.isEmpty() ? "Waypoint " + (points.size() + 1) : n);
        points.add(p);
        commit();
        input.setLength(0);
        typing = false;
        say("Added " + p.name + " at " + p.x + " " + p.y + " " + p.z, false);
        GameSound.play(GameSound.S.PLACE);
    }

    @Override
    protected void draw(GuiGraphicsExtractor ctx, int mx, int my, float delta) {
        long now = System.nanoTime();
        float dt = lastNanos == 0 ? 0 : Math.min(0.05f, (now - lastNanos) / 1e9f);
        lastNanos = now;
        open = Math.min(1, open + dt * 5);
        areas.clear();
        actions.clear();

        float w = Math.min(width - 16, 430), h = Math.min(height - 16, 290);
        float x = (width - w) / 2, y = (height - h) / 2 + (1 - open) * 10;
        Gfx.glow(ctx, x, y, w, h, 12, Gfx.alpha(Render2D.ACCENT, 0.3f * open), 14);
        Gfx.round(ctx, x, y, w, h, 12, 0xF60B0F0D);
        Gfx.outline(ctx, x, y, w, h, 12, 1, 0xFF1E2621);
        boolean bh = Gfx.in(mx, my, x + 8, y + 8, 22, 18);
        Gfx.round(ctx, x + 8, y + 8, 22, 18, 6, bh ? 0xFF26302A : 0xFF161D19);
        Gfx.center(ctx, "<", x + 19, y + 13, bh ? ACCENT : 0xFFD8E0DA, 1);
        hit(x + 8, y + 8, 22, 18, () -> show(parent));
        Gfx.shadowText(ctx, "Waypoints", x + 38, y + 9, 0xFFFFFFFF, 1.25f);
        String where = Waypoints.worldKey();
        Gfx.text(ctx, where == null ? "Join a world to set waypoints" : where.substring(where.indexOf(':') + 1) + " · " + Waypoints.dimensionLabel(Waypoints.dimension()),
                x + 38, y + 22, 0xFF8C9A90, 0.65f);

        float ly = y + 36;
        // shared with you
        for (Waypoints.Shared s : new ArrayList<>(Waypoints.INCOMING)) {
            if (ly > y + 100) break;
            Gfx.round(ctx, x + 10, ly, w - 20, 20, 7, 0xFF111C24);
            Gfx.outline(ctx, x + 10, ly, w - 20, 20, 7, 1, Gfx.alpha(BLUE, 0.5f));
            Gfx.text(ctx, s.from() + " shared \"" + s.point().name + "\" · " + s.point().x + " " + s.point().y + " " + s.point().z
                    + (s.world().isEmpty() ? "" : " · " + s.world().substring(s.world().indexOf(':') + 1)), x + 18, ly + 6.5f, 0xFFFFFFFF, 0.7f);
            Gfx.button(ctx, "Add", x + w - 96, ly + 3, 40, 14, mx, my, ACCENT, true);
            hit(x + w - 96, ly + 3, 40, 14, () -> {
                Waypoints.accept(s);
                points = Waypoints.list();
                say("Added " + s.point().name, false);
            });
            Gfx.button(ctx, "x", x + w - 50, ly + 3, 34, 14, mx, my, RED, false);
            hit(x + w - 50, ly + 3, 34, 14, () -> Waypoints.dismiss(s));
            ly += 24;
        }

        // add where you stand
        float fw = w - 120;
        Gfx.round(ctx, x + 10, ly, fw, 20, 6, 0xFF141A16);
        Gfx.outline(ctx, x + 10, ly, fw, 20, 6, 1, typing ? Gfx.alpha(ACCENT, 0.8f) : 0xFF26302A);
        hit(x + 10, ly, fw, 20, () -> typing = true);
        boolean caret = typing && (System.currentTimeMillis() / 500) % 2 == 0;
        if (input.isEmpty() && !typing) Gfx.text(ctx, "Name a waypoint where you stand…", x + 17, ly + 6.5f, 0xFF5C6B61, 0.85f);
        else Gfx.text(ctx, input + (caret ? "_" : ""), x + 17, ly + 6.5f, 0xFFFFFFFF, 0.85f);
        Gfx.button(ctx, "Add here", x + w - 104, ly, 94, 20, mx, my, ACCENT, true);
        hit(x + w - 104, ly, 94, 20, this::addHere);
        ly += 28;

        // the list
        String dim = Waypoints.dimension();
        float rowH = 24, bottom = y + h - (sharing != null ? 48 : 10);
        int fit = Math.max(1, (int) ((bottom - ly) / rowH));
        scroll = Math.max(0, Math.min(scroll, Math.max(0, points.size() - fit)));
        if (points.isEmpty()) Gfx.center(ctx, "No waypoints here yet. Tip: the Add Waypoint key (N) adds one in a second.", x + w / 2, ly + 24, 0xFF8C9A90, 0.7f);
        for (int i = scroll; i < Math.min(points.size(), scroll + fit); i++) {
            Waypoints.Point p = points.get(i);
            float ry = ly + (i - scroll) * rowH;
            boolean here = dim.equals(p.dim);
            boolean hv = Gfx.in(mx, my, x + 10, ry, w - 20, rowH - 4);
            Gfx.round(ctx, x + 10, ry, w - 20, rowH - 4, 6, hv ? 0xFF18201B : 0xFF121814);
            // colour dot (click: next colour)
            Gfx.circle(ctx, x + 22, ry + 10, 5, p.visible ? p.color : Gfx.alpha(p.color, 0.3f));
            hit(x + 16, ry + 4, 12, 12, () -> {
                int k = 0;
                for (int c = 0; c < Waypoints.COLORS.length; c++) if (Waypoints.COLORS[c] == p.color) k = c + 1;
                p.color = Waypoints.COLORS[k % Waypoints.COLORS.length];
                commit();
            });
            Gfx.text(ctx, (p.death ? "☠ " : "") + p.name, x + 32, ry + 3, p.visible ? 0xFFFFFFFF : 0xFF7F8D84, 0.8f);
            String sub = p.x + " " + p.y + " " + p.z + " · " + Waypoints.dimensionLabel(p.dim);
            if (here && minecraft.player != null) {
                double d = Math.sqrt(Math.pow(minecraft.player.getX() - p.x, 2) + Math.pow(minecraft.player.getY() - p.y, 2) + Math.pow(minecraft.player.getZ() - p.z, 2));
                sub += " · " + Math.round(d) + " m";
            }
            Gfx.text(ctx, sub, x + 32, ry + 12, 0xFF7F8D84, 0.55f);
            float bx = x + w - 14;
            boolean sure = String.valueOf(p.at).equals(confirmDelete);
            float dw = sure ? 46 : 16;
            bx -= dw;
            Gfx.button(ctx, sure ? "Delete?" : "x", bx, ry + 3, dw, 14, mx, my, RED, sure);
            hit(bx, ry + 3, dw, 14, () -> {
                if (!String.valueOf(p.at).equals(confirmDelete)) {
                    confirmDelete = String.valueOf(p.at);
                    return;
                }
                confirmDelete = null;
                points.remove(p);
                commit();
            });
            bx -= 46;
            Gfx.button(ctx, "Share", bx, ry + 3, 42, 14, mx, my, BLUE, false);
            hit(bx, ry + 3, 42, 14, () -> sharing = sharing == p ? null : p);
            bx -= 46;
            Gfx.button(ctx, p.visible ? "Hide" : "Show", bx, ry + 3, 42, 14, mx, my, ACCENT, false);
            hit(bx, ry + 3, 42, 14, () -> {
                p.visible = !p.visible;
                commit();
            });
        }

        // share with whom
        if (sharing != null) {
            float sy = y + h - 42;
            Gfx.round(ctx, x + 10, sy, w - 20, 32, 7, 0xFF111C24);
            Gfx.text(ctx, "Share \"" + sharing.name + "\" with:", x + 18, sy + 4, 0xFFFFFFFF, 0.7f);
            float sx = x + 18;
            Waypoints.Point p = sharing;
            if (Party.inParty) {
                Gfx.button(ctx, "My party", sx, sy + 14, 52, 14, mx, my, ACCENT, true);
                hit(sx, sy + 14, 52, 14, () -> shareTo(p, "party", "your party"));
                sx += 56;
            }
            int n = 0;
            for (Friends.Friend f : Friends.list()) {
                if (!f.mutual()) continue;
                float bw = Gfx.width(f.name(), 0.65f) + 12;
                if (sx + bw > x + w - 18) break;
                Gfx.button(ctx, f.name(), sx, sy + 14, bw, 14, mx, my, BLUE, false);
                hit(sx, sy + 14, bw, 14, () -> shareTo(p, f.name(), f.name()));
                sx += bw + 4;
                n++;
            }
            if (n == 0 && !Party.inParty) Gfx.text(ctx, "Add friends first (Slime menu → Friends) – both of you.", sx, sy + 17, 0xFF6F7D74, 0.6f);
        }
        if (message != null && System.currentTimeMillis() - messageAt < 3500) {
            float mw = Gfx.width(message, 0.8f) + 20;
            Gfx.round(ctx, x + w / 2 - mw / 2, y + h - 26, mw, 16, 6, messageBad ? 0xF0201A1A : 0xF0122016);
            Gfx.center(ctx, message, x + w / 2, y + h - 21.5f, messageBad ? 0xFFFFB0B0 : 0xFFB8FFB0, 0.8f);
        }
    }

    private void shareTo(Waypoints.Point p, String to, String label) {
        sharing = null;
        Waypoints.share(p, to, err -> {
            if (err == null) {
                say("Sent " + p.name + " to " + label, false);
                GameSound.play(GameSound.S.COIN);
            } else say(err, true);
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
        confirmDelete = null;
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
            if (typing && parent != null) typing = false;
            else show(parent);
            return true;
        }
        if (!typing) return false;
        if (key == Game.ENTER || key == com.mojang.blaze3d.platform.InputConstants.KEY_NUMPADENTER) {
            addHere();
            if (parent == null) show(null);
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
        if (input.length() < 32) input.append(c);
        return true;
    }
}
