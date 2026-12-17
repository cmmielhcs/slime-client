package net.slimeclient.replay;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.slimeclient.util.Anim;
import net.slimeclient.util.UiSound;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import static net.slimeclient.util.Render2D.*;

/**
 * The replay editor (2.32): play / pause, the speed, a timeline with your markers and camera keyframes, the camera
 * (free flight with tilt, follow a player, through their eyes, from above, along a camera path) and the players in the
 * replay – hide them or watch one. H hides everything for a clean view; Esc leaves the replay.
 */
public final class ReplayScreen extends Screen {
    private static final float[] SPEEDS = {0.1f, 0.25f, 0.5f, 1, 2, 4, 8};
    private static final String[] SPEED_NAMES = {"0.1×", "¼×", "½×", "1×", "2×", "4×", "8×"};

    private final Anim open = new Anim(0, 10);
    private final Anim side = new Anim(0, 8);
    private boolean hidden, scrubbing, looking, showPlayers;
    private long scrubTo = -1, lastScrub;
    private double lastX, lastY;
    private final List<float[]> boxes = new ArrayList<>();
    private float barX, barW, barY;
    private float playerScroll;

    public ReplayScreen() {
        super(Component.literal("Replay"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    boolean typing() {
        return false;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor ctx) { int mouseX = ctx.mouseX(); int mouseY = ctx.mouseY(); float delta = ctx.partialTicks();
    }

    private void box(float x, float y, float w, float h, int action, int arg) {
        boxes.add(new float[]{x, y, w, h, action, arg});
    }

    private static boolean in(double mx, double my, float x, float y, float w, float h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    /** A chip: returns its width. */
    private float chip(GuiGraphicsExtractor ctx, String label, float x, float y, boolean on, int mouseX, int mouseY, float a, int action, int arg) {
        float w = width(label) * 0.8f + 12;
        boolean hover = in(mouseX, mouseY, x, y, w, 15);
        roundRect(ctx, x, y, w, 15, 5, alpha(on ? ACCENT : hover ? 0x40FFFFFF : 0x1EFFFFFF, a));
        centeredText(ctx, label, x + w / 2, y + 4, alpha(on ? 0xFF06210A : TEXT, a), 0.8f, false);
        box(x, y, w, 15, action, arg);
        return w;
    }

    private static float chipWidth(String label) {
        return width(label) * 0.8f + 12;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx) { int mouseX = ctx.mouseX(); int mouseY = ctx.mouseY(); float delta = ctx.partialTicks();
        boxes.clear();
        ReplayFile.Meta m = ReplayPlayer.meta;
        if (m == null) return;
        float p = Anim.easeOutCubic(Math.min(1, open.to(hidden ? 0 : 1)));
        if (p < 0.02f) {
            if (!net.slimeclient.util.ClipRecorder.recording()) text(ctx, "H – show the controls", 8, height - 14, alpha(0xFFFFFFFF, 0.5f), 1, true);
            return;
        }
        long dur = Math.max(1, ReplayPlayer.duration());
        long now = scrubTo >= 0 ? scrubTo : ReplayPlayer.time;

        // ---- top left: what this is
        float ix = 10, iy = 10 - (1 - p) * 60;
        String title = "SLIME REPLAY";
        String when = new SimpleDateFormat("d MMM yyyy, HH:mm").format(new Date(m.date)) + (m.server.isEmpty() ? "" : " · " + m.server);
        float iw = Math.max(width(when) * 0.8f, width(title) * 1.1f) + 24;
        glass(ctx, ix, iy, iw, 36, 9, p, true);
        roundRect(ctx, ix + 10, iy + 10, 6, 6, 3, alpha(ReplayPlayer.playing ? 0xFF7CFF6B : 0xFFFFC94D, p));
        text(ctx, title, ix + 20, iy + 8, alpha(ACCENT, p), 1.1f, true);
        text(ctx, when, ix + 10, iy + 22, alpha(SUBTEXT, p), 0.8f, false);
        float cx0 = ix + iw + 6;
        cx0 += chip(ctx, net.slimeclient.util.ClipRecorder.recording() ? "■ Stop clip (C)" : "● Record clip (C)", cx0, iy + 10, net.slimeclient.util.ClipRecorder.recording(), mouseX, mouseY, p, 6, 3) + 3;

        // ---- top right: the players
        List<Entity> players = ReplayPlayer.players();
        String pl = "☺ Players (" + players.size() + ")";
        float pw = chipWidth(pl);
        chip(ctx, pl, width - 10 - pw, iy + 10, showPlayers, mouseX, mouseY, p, 10, 0);
        float s = Anim.easeOutCubic(Math.min(1, side.to(showPlayers ? 1 : 0))) * p;
        if (s > 0.02f) players(ctx, players, mouseX, mouseY, s, iy + 30);

        // ---- the bottom panel
        float w = width - 20, x = 10, h = 70, y = height - h - 8 + (1 - p) * 90;
        glass(ctx, x, y, w, h, 10, p, true);
        float pbx = x + 10, pby = y + 8;
        boolean hp = in(mouseX, mouseY, pbx, pby, 20, 20);
        roundRect(ctx, pbx, pby, 20, 20, 10, alpha(hp ? ACCENT : ACCENT_DARK, p));
        if (ReplayPlayer.playing) {
            roundRect(ctx, pbx + 6.5f, pby + 6, 2.5f, 8, 1, alpha(0xFF06210A, p));
            roundRect(ctx, pbx + 11, pby + 6, 2.5f, 8, 1, alpha(0xFF06210A, p));
        } else {
            for (int i = 0; i < 8; i++) roundRect(ctx, pbx + 7.5f + i * 0.75f, pby + 6 + i * 0.5f, 1, 8 - i, 0, alpha(0xFF06210A, p));
        }
        box(pbx, pby, 20, 20, 0, 0);
        String t = ReplayFile.time(now) + " / " + ReplayFile.time(dur);
        text(ctx, t, pbx + 26, pby + 6, alpha(TEXT, p), 0.9f, true);

        // the timeline: progress, markers above, camera keyframes below
        barX = pbx + 26 + width("0:00:00 / 0:00:00") * 0.9f + 10;
        barW = x + w - 12 - barX;
        barY = pby + 8;
        float frac = Math.min(1, now / (float) dur);
        boolean hb = in(mouseX, mouseY, barX, barY - 7, barW, 18);
        roundRect(ctx, barX, barY, barW, 4, 2, alpha(0x33FFFFFF, p));
        roundRect(ctx, barX, barY, Math.max(4, barW * frac), 4, 2, alpha(ACCENT, p));
        // markers: little flags
        for (int i = 0; i < m.markers.size(); i++) {
            ReplayFile.Marker k = m.markers.get(i);
            float kx = barX + barW * Math.min(1, k.time() / (float) dur);
            boolean hk = in(mouseX, mouseY, kx - 4, barY - 10, 8, 9);
            roundRect(ctx, kx - 0.5f, barY - 8, 1, 8, 0, alpha(0xFF6BD7FF, p));
            roundRect(ctx, kx, barY - 9, hk ? 6 : 5, hk ? 5 : 4, 1, alpha(0xFF6BD7FF, p));
            if (hk) tip(ctx, k.label() + " · " + ReplayFile.time(k.time()) + "  (right-click deletes)", kx, barY - 22, p);
            box(kx - 4, barY - 10, 8, 9, 7, i);
        }
        // camera keyframes: gold diamonds under the bar
        for (int i = 0; i < ReplayPlayer.keys.size(); i++) {
            double[] k = ReplayPlayer.keys.get(i);
            float kx = barX + barW * (float) Math.min(1, k[0] / dur);
            boolean hk = in(mouseX, mouseY, kx - 4, barY + 5, 8, 9);
            roundRect(ctx, kx - (hk ? 3.5f : 2.5f), barY + 6, hk ? 7 : 5, hk ? 7 : 5, 1.5f, alpha(0xFFFFC94D, p));
            if (hk) tip(ctx, "Keyframe " + (i + 1) + " · " + ReplayFile.time((long) k[0]) + "  (right-click deletes)", kx, barY + 16, p);
            box(kx - 4, barY + 5, 8, 9, 5, i);
        }
        if (ReplayPlayer.keys.size() >= 2) {
            float a = barX + barW * (float) Math.min(1, ReplayPlayer.keys.get(0)[0] / dur), b = barX + barW * (float) Math.min(1, ReplayPlayer.keys.get(ReplayPlayer.keys.size() - 1)[0] / dur);
            roundRect(ctx, a, barY + 8, b - a, 1, 0, alpha(0x88FFC94D, p));
        }
        float hx = barX + barW * frac;
        boolean big = hb || scrubbing;
        roundRect(ctx, hx - (big ? 5 : 4), barY - (big ? 3 : 2), big ? 10 : 8, big ? 10 : 8, 5, alpha(0xFFFFFFFF, p));
        if (hb && !scrubbing) {
            long at = (long) (Math.max(0, Math.min(1, (mouseX - barX) / barW)) * dur);
            tip(ctx, ReplayFile.time(at), mouseX, barY - 20, p * 0.9f);
        }
        box(barX, barY - 7, barW, 18, 1, 0);

        // row 2: speed · camera · target
        float cy = y + 32, cx = x + 10;
        for (int i = 0; i < SPEEDS.length; i++) cx += chip(ctx, SPEED_NAMES[i], cx, cy, ReplayPlayer.speed == SPEEDS[i], mouseX, mouseY, p, 2, i) + 2;
        cx += 8;
        roundRect(ctx, cx - 5, cy + 2, 1, 11, 0, alpha(0x33FFFFFF, p));
        for (ReplayPlayer.Cam c : ReplayPlayer.Cam.values()) cx += chip(ctx, c.label, cx, cy, ReplayPlayer.cam == c, mouseX, mouseY, p, 3, c.ordinal()) + 2;
        if (ReplayPlayer.cam == ReplayPlayer.Cam.FOLLOW || ReplayPlayer.cam == ReplayPlayer.Cam.POV || ReplayPlayer.cam == ReplayPlayer.Cam.TOP) {
            cx += 6;
            cx += chip(ctx, "◉ " + ReplayPlayer.targetName(), cx, cy, false, mouseX, mouseY, p, 4, 0) + 2;
        }
        // row 3: markers & keyframes · exit
        float ry = y + 51, rx = x + 10;
        rx += chip(ctx, "◆ Marker (M)", rx, ry, false, mouseX, mouseY, p, 6, 4) + 2;
        rx += chip(ctx, "+ Keyframe (K)", rx, ry, false, mouseX, mouseY, p, 6, 2) + 2;
        if (!ReplayPlayer.keys.isEmpty()) {
            rx += chip(ctx, ReplayPlayer.linear ? "Path: straight" : "Path: smooth", rx, ry, false, mouseX, mouseY, p, 6, 5) + 2;
            rx += chip(ctx, "Clear keyframes", rx, ry, false, mouseX, mouseY, p, 6, 1) + 2;
        }
        if (ReplayPlayer.flying() && ReplayPlayer.froll != 0) rx += chip(ctx, "Tilt " + Math.round(ReplayPlayer.froll) + "° · R resets", rx, ry, false, mouseX, mouseY, p, 6, 6) + 2;
        float ew = chipWidth("Exit replay");
        chip(ctx, "Exit replay", x + w - 10 - ew, ry, false, mouseX, mouseY, p, 6, 0);

        // hints
        String hint = switch (ReplayPlayer.cam) {
            case FREE -> "WASD fly · Space/Shift up/down · Q/E tilt · drag to look · scroll = speed";
            case FOLLOW -> "drag to circle around · scroll = distance · T = next player";
            case POV -> "through their eyes · T = next player";
            case TOP -> "drag to turn · scroll = height · T = next player";
            case PATH -> ReplayPlayer.keys.size() < 2 ? "fly to a spot, K = keyframe – two or more make a path" : "the camera follows your keyframes";
        };
        text(ctx, hint + "   ·   Space play · ←/→ 5 s · ,/. one tick · H hide · Tab players · Esc leave", x + 4, y - 11, alpha(0xCCFFFFFF, p), 0.7f, true);
    }

    private void tip(GuiGraphicsExtractor ctx, String s, float cx, float y, float a) {
        float w = width(s) * 0.75f + 10;
        float x = Math.max(4, Math.min(width - w - 4, cx - w / 2));
        roundRect(ctx, x, y, w, 12, 4, alpha(0xE0101512, a));
        text(ctx, s, x + 5, y + 3, alpha(TEXT, a), 0.75f, false);
    }

    /** The player list: a face, the name, eye = shown / hidden, ▶ = watch them. */
    private void players(GuiGraphicsExtractor ctx, List<Entity> players, int mouseX, int mouseY, float a, float top) {
        float w = 170, x = width - 10 - w + (1 - a) * 40, rowH = 20;
        int rows = Math.min(players.size(), Math.max(1, (int) ((height - top - 110) / rowH)));
        float h = 26 + Math.max(1, rows) * rowH + 22;
        box(x, top, w, h, 99, 0); // clicks in the panel never turn the camera (checked last: boxes go newest first)
        glass(ctx, x, top, w, h, 9, a, true);
        text(ctx, "PLAYERS", x + 10, top + 8, alpha(ACCENT, a), 0.9f, true);
        if (players.isEmpty()) text(ctx, "Nobody in sight", x + 10, top + 28, alpha(SUBTEXT, a), 0.8f, false);
        float max = Math.max(0, players.size() * rowH - rows * rowH);
        playerScroll = Math.max(0, Math.min(max, playerScroll));
        ctx.enableScissor((int) x, (int) (top + 22), (int) (x + w), (int) (top + 26 + rows * rowH));
        float ry = top + 24 - playerScroll;
        for (int i = 0; i < players.size(); i++, ry += rowH) {
            if (ry + rowH < top + 22 || ry > top + 26 + rows * rowH) continue;
            Entity e = players.get(i);
            boolean shown = !ReplayPlayer.hiddenPlayers.contains(e.getUUID()), watched = e.getId() == ReplayPlayer.target;
            if (watched) roundRect(ctx, x + 6, ry, w - 12, rowH - 2, 5, alpha(0x2A7CFF6B, a));
            if (e instanceof AbstractClientPlayer ap) PlayerFaceExtractor.extractRenderState(ctx, ap.getSkin(), (int) x + 10, (int) ry + 2, 14);
            String name = e.getName().getString();
            text(ctx, name.length() > 16 ? name.substring(0, 15) + "…" : name, x + 30, ry + 5, alpha(shown ? TEXT : SUBTEXT, a), 0.85f, false);
            // eye
            float ex = x + w - 46;
            boolean he = in(mouseX, mouseY, ex, ry + 1, 16, 16);
            roundRect(ctx, ex, ry + 1, 16, 16, 5, alpha(he ? 0x40FFFFFF : 0x1EFFFFFF, a));
            centeredText(ctx, shown ? "◉" : "○", ex + 8, ry + 5, alpha(shown ? ACCENT : SUBTEXT, a), 0.85f, false);
            box(ex, ry + 1, 16, 16, 11, i);
            float wx = x + w - 26;
            boolean hw = in(mouseX, mouseY, wx, ry + 1, 16, 16);
            roundRect(ctx, wx, ry + 1, 16, 16, 5, alpha(hw || watched ? ACCENT : 0x1EFFFFFF, a));
            centeredText(ctx, "▶", wx + 8, ry + 5, alpha(hw || watched ? 0xFF06210A : TEXT, a), 0.85f, false);
            box(wx, ry + 1, 16, 16, 12, i);
        }
        ctx.disableScissor();
        float by = top + h - 19;
        float bw = (w - 26) / 2;
        boolean h1 = in(mouseX, mouseY, x + 10, by, bw, 14), h2 = in(mouseX, mouseY, x + 16 + bw, by, bw, 14);
        roundRect(ctx, x + 10, by, bw, 14, 5, alpha(h1 ? 0x40FFFFFF : 0x1EFFFFFF, a));
        centeredText(ctx, "Show all", x + 10 + bw / 2, by + 3.5f, alpha(TEXT, a), 0.75f, false);
        box(x + 10, by, bw, 14, 13, 1);
        roundRect(ctx, x + 16 + bw, by, bw, 14, 5, alpha(h2 ? 0x40FFFFFF : 0x1EFFFFFF, a));
        centeredText(ctx, "Hide all", x + 16 + bw + bw / 2, by + 3.5f, alpha(TEXT, a), 0.75f, false);
        box(x + 16 + bw, by, bw, 14, 13, 0);
    }

    private long at(double mx) {
        double f = Math.max(0, Math.min(1, (mx - barX) / Math.max(1, barW)));
        return (long) (f * ReplayPlayer.duration());
    }

    /** Scrubbing: forward is cheap and follows the mouse; back is done when you let go. */
    private void scrub(double mx, boolean done) {
        long to = at(mx);
        long nowMs = System.currentTimeMillis();
        if (to >= ReplayPlayer.time && nowMs - lastScrub > 60 || done) {
            ReplayPlayer.seek(to);
            lastScrub = nowMs;
            scrubTo = done ? -1 : to;
        } else scrubTo = to;
        if (done) scrubTo = -1;
    }

    private void togglePlay() {
        if (!ReplayPlayer.playing && ReplayPlayer.time >= ReplayPlayer.duration() - 50) ReplayPlayer.seek(0);
        ReplayPlayer.playing = !ReplayPlayer.playing;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x(), my = event.y();
        boolean right = net.slimeclient.util.Mouse.btn(event.button()) == 1;
        if (!hidden) {
            for (int i = boxes.size() - 1; i >= 0; i--) {
                float[] b = boxes.get(i);
                if (!in(mx, my, b[0], b[1], b[2], b[3])) continue;
                int arg = (int) b[5];
                List<Entity> players = ReplayPlayer.players();
                switch ((int) b[4]) {
                    case 0 -> togglePlay();
                    case 1 -> {
                        scrubbing = true;
                        scrub(mx, false);
                    }
                    case 2 -> ReplayPlayer.speed = SPEEDS[arg];
                    case 3 -> ReplayPlayer.setCam(ReplayPlayer.Cam.values()[arg]);
                    case 4 -> ReplayPlayer.nextTarget();
                    case 5 -> {
                        if (right) ReplayPlayer.removeKey(arg);
                        else ReplayPlayer.seek((long) ReplayPlayer.keys.get(arg)[0]);
                    }
                    case 6 -> {
                        switch (arg) {
                            case 0 -> onClose();
                            case 1 -> ReplayPlayer.clearKeys();
                            case 2 -> ReplayPlayer.addKey();
                            case 3 -> toggleClip();
                            case 4 -> ReplayPlayer.addMarker();
                            case 5 -> ReplayPlayer.linear = !ReplayPlayer.linear;
                            case 6 -> ReplayPlayer.froll = 0;
                            default -> {}
                        }
                    }
                    case 7 -> {
                        if (right) ReplayPlayer.removeMarker(arg);
                        else if (ReplayPlayer.meta != null) ReplayPlayer.seek(ReplayPlayer.meta.markers.get(arg).time());
                    }
                    case 10 -> showPlayers = !showPlayers;
                    case 11 -> {
                        if (arg < players.size()) {
                            var id = players.get(arg).getUUID();
                            if (!ReplayPlayer.hiddenPlayers.remove(id)) ReplayPlayer.hiddenPlayers.add(id);
                        }
                    }
                    case 12 -> {
                        if (arg < players.size()) ReplayPlayer.spectate(players.get(arg));
                    }
                    case 13 -> {
                        if (arg == 1) ReplayPlayer.hiddenPlayers.clear();
                        else for (Entity e : players) ReplayPlayer.hiddenPlayers.add(e.getUUID());
                    }
                    default -> {
                        return true;
                    }
                }
                if ((int) b[4] != 1) UiSound.play(UiSound.Kind.CLICK);
                return true;
            }
        }
        looking = true;
        lastX = mx;
        lastY = my;
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (scrubbing) {
            scrub(event.x(), false);
            return true;
        }
        if (looking) {
            ReplayPlayer.look(event.x() - lastX, event.y() - lastY);
            lastX = event.x();
            lastY = event.y();
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (scrubbing) scrub(event.x(), true);
        scrubbing = false;
        looking = false;
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (showPlayers && mouseX > width - 190 && mouseY > 40 && mouseY < height - 90) {
            playerScroll -= (float) vertical * 20;
            return true;
        }
        ReplayPlayer.scroll(vertical);
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int k = event.key();
        boolean flying = ReplayPlayer.flying();
        switch (k) {
            case InputConstants.KEY_H -> hidden = !hidden;
            case InputConstants.KEY_P -> togglePlay();
            case InputConstants.KEY_SPACE -> {
                if (!flying) togglePlay();
            }
            case InputConstants.KEY_LEFT -> ReplayPlayer.seek(ReplayPlayer.time - 5000);
            case InputConstants.KEY_RIGHT -> ReplayPlayer.seek(ReplayPlayer.time + 5000);
            case InputConstants.KEY_COMMA -> {
                ReplayPlayer.playing = false;
                ReplayPlayer.seek(ReplayPlayer.time - 50);
            }
            case InputConstants.KEY_PERIOD -> {
                ReplayPlayer.playing = false;
                ReplayPlayer.seek(ReplayPlayer.time + 50);
            }
            case InputConstants.KEY_K -> ReplayPlayer.addKey();
            case InputConstants.KEY_M -> ReplayPlayer.addMarker();
            case InputConstants.KEY_C -> toggleClip();
            case InputConstants.KEY_T -> ReplayPlayer.nextTarget();
            case InputConstants.KEY_R -> ReplayPlayer.froll = 0;
            case InputConstants.KEY_TAB -> showPlayers = !showPlayers;
            case InputConstants.KEY_1, InputConstants.KEY_2, InputConstants.KEY_3, InputConstants.KEY_4, InputConstants.KEY_5 ->
                    ReplayPlayer.setCam(ReplayPlayer.Cam.values()[k - InputConstants.KEY_1]);
            default -> {
                return super.keyPressed(event);
            }
        }
        return true;
    }

    /** Dev test: the controls hidden / shown, the player list open. */
    public void devHide(boolean on) {
        hidden = on;
    }

    public void devPlayers(boolean on) {
        showPlayers = on;
    }

    /**
     * ● Clip / C: records the replay as a clip – the controls hide so the video is clean, the replay plays; C (or the
     * button after H) stops it and it is saved for the launcher's Clips page, where it can be cut and shared.
     */
    private void toggleClip() {
        var mc = Minecraft.getInstance();
        if (net.slimeclient.util.ClipRecorder.recording()) {
            net.slimeclient.util.ClipRecorder.stopManual(mc);
            hidden = false;
            return;
        }
        if (!ReplayPlayer.playing) togglePlay();
        hidden = true;
        net.slimeclient.util.ClipRecorder.startManual("Replay");
    }

    @Override
    public void onClose() {
        if (net.slimeclient.util.ClipRecorder.recording()) net.slimeclient.util.ClipRecorder.stopManual(Minecraft.getInstance());
        ReplayPlayer.exit();
    }
}
