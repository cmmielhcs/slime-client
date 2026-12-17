package net.slimeclient.replay;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import static net.slimeclient.util.Render2D.*;

/** While a replay world is made and built: a dark screen with a spinner. */
public final class ReplayLoadingScreen extends Screen {
    public ReplayLoadingScreen() {
        super(Component.literal("Replay"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor ctx) { int mouseX = ctx.mouseX(); int mouseY = ctx.mouseY(); float delta = ctx.partialTicks();
        roundRect(ctx, 0, 0, width, height, 0, 0xFF0B100D);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx) { int mouseX = ctx.mouseX(); int mouseY = ctx.mouseY(); float delta = ctx.partialTicks();
        super.extractRenderState(ctx);
        float cx = width / 2f, cy = height / 2f - 10;
        double t = System.currentTimeMillis() / 140.0;
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4;
            float k = (float) ((Math.sin(t - i * 0.8) + 1) / 2);
            roundRect(ctx, cx + (float) Math.cos(a) * 14 - 2, cy + (float) Math.sin(a) * 14 - 2, 4, 4, 2, alpha(ACCENT, 0.25f + 0.75f * k));
        }
        centeredText(ctx, "SLIME REPLAY", cx, cy + 28, ACCENT, 1.2f, true);
        String s = ReplayPlayer.status();
        centeredText(ctx, s.isEmpty() ? "Loading…" : s, cx, cy + 44, SUBTEXT, 0.9f, false);
    }
}
