package net.slimeclient.gui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.slimeclient.games.Game;
import net.slimeclient.games.Gfx;
import net.slimeclient.net.PartyPings;

/** 2.43: hold the ping key, move the mouse towards what you mean, let go. */
public class PingWheelScreen extends SlimeScreen {
    private final int key;
    private final long openedAt = System.currentTimeMillis();
    private int picked = -1;

    public PingWheelScreen(int key) {
        super("Party Ping");
        this.key = key;
    }

    @Override
    protected void drawBackground(GuiGraphicsExtractor ctx) {
        ctx.fill(0, 0, width, height, 0x38000000);
    }

    @Override
    protected void draw(GuiGraphicsExtractor ctx, int mx, int my, float delta) {
        float cx = width / 2f, cy = height / 2f, dx = mx - cx, dy = my - cy, in = Math.min(1, (System.currentTimeMillis() - openedAt) / 130f);
        in = 1 - (1 - in) * (1 - in);
        picked = Math.hypot(dx, dy) < 14 ? -1 : Math.floorMod(Math.round((float) (Math.atan2(dy, dx) + Math.PI / 2) / (float) (Math.PI / 2)), 4);
        for (int i = 0; i < 4; i++) {
            double a = -Math.PI / 2 + i * Math.PI / 2;
            boolean on = picked == i;
            int c = PartyPings.COLORS[i];
            float r = (on ? 23 : 20) * in, x = cx + (float) Math.cos(a) * 52 * in, y = cy + (float) Math.sin(a) * 52 * in;
            if (on) Gfx.glow(ctx, x - r, y - r, r * 2, r * 2, r, Gfx.alpha(c, 0.7f), 12);
            Gfx.circle(ctx, x, y, r, Gfx.alpha(on ? c : 0xFF2A332D, in));
            Gfx.circle(ctx, x, y, r - 1.6f, Gfx.alpha(0xFF0E1310, in));
            Gfx.center(ctx, PartyPings.SIGNS[i], x, y - 10, Gfx.alpha(c, in), 1.5f);
            Gfx.center(ctx, PartyPings.NAMES[i], x, y + 5, Gfx.alpha(on ? 0xFFFFFFFF : 0xFFB8C4BB, in), 0.6f);
        }
        Gfx.circle(ctx, cx, cy, 3, 0xC0FFFFFF);
    }

    private void done(int kind) {
        show(null);
        if (kind >= 0) PartyPings.ping(kind);
    }

    @Override
    protected boolean click(double mx, double my, int button) {
        done(picked);
        return true;
    }

    @Override
    protected boolean key(int k, int mods) {
        if (k == Game.ESC) done(-1);
        return true;
    }

    @Override
    protected boolean keyUp(int k, int mods) {
        if (k == key) done(picked);
        return true;
    }
}
