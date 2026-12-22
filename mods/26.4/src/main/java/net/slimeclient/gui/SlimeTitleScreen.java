package net.slimeclient.gui;

import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

import net.minecraft.SharedConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.multiplayer.SafetyScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.slimeclient.SlimeClient;
import net.slimeclient.cosmetic.Cosmetics;
import net.slimeclient.net.SlimeNet;
import net.slimeclient.util.Anim;
import net.slimeclient.util.Render2D;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static net.slimeclient.util.Render2D.*;

import com.mojang.math.Axis;
import com.mojang.realmsclient.RealmsMainScreen;

/** Animated Slime Client title screen: panorama, drifting slimes, glowing logo and staggered buttons. */
public class SlimeTitleScreen extends Screen {
    private static final Identifier ICON = Identifier.fromNamespaceAndPath(SlimeClient.MOD_ID, "icon.png");
    private static final Identifier PARTICLE = Identifier.fromNamespaceAndPath(SlimeClient.MOD_ID, "textures/gui/particle.png");
    private static final int GOLD = 0xFFFFC94D;
    private static boolean firstOpen = true;

    private record Btn(String label, int icon, boolean primary, Runnable action, Anim hover) {}

    private record Particle(float x, float speed, float size, float spin, float phase, float alpha, float depth) {}

    private final List<Btn> buttons = new ArrayList<>();
    private final List<Particle> particles = new ArrayList<>();
    private final long openedAt = System.currentTimeMillis();
    private final boolean fadeIn = firstOpen;
    private float bx, by, bw;
    private double mouseX, mouseY;
    private float glowY = -1;

    public SlimeTitleScreen() {
        super(Component.literal("Slime Client"));
        firstOpen = false;
        Random r = new Random(7);
        for (int i = 0; i < 34; i++) {
            particles.add(new Particle(r.nextFloat(), 0.012f + r.nextFloat() * 0.03f, 3 + r.nextFloat() * 8,
                    (r.nextFloat() - 0.5f) * 40, r.nextFloat(), 0.06f + r.nextFloat() * 0.18f, 0.3f + r.nextFloat()));
        }
    }

    @Override
    protected void init() {
        buttons.clear();
        buttons.add(new Btn("Singleplayer", 0, true, () -> minecraft.gui.setScreen(new SelectWorldScreen(this)), new Anim(0, 16)));
        buttons.add(new Btn("Multiplayer", 1, true, () -> minecraft.gui.setScreen(minecraft.options.skipMultiplayerWarning
                ? new JoinMultiplayerScreen(this) : new SafetyScreen(this)), new Anim(0, 16)));
        // the third row: Slime Worlds and Realms side by side (index 5 is Realms' half of that row, see rect)
        buttons.add(new Btn("Slime Worlds", 2, false, () -> minecraft.gui.setScreen(new SlimeWorldsScreen(this)), new Anim(0, 16)));
        buttons.add(new Btn("Options", 3, false, () -> minecraft.gui.setScreen(new OptionsScreen(this, minecraft.options)), new Anim(0, 16)));
        buttons.add(new Btn("Quit Game", 4, false, () -> minecraft.stop(), new Anim(0, 16)));
        buttons.add(new Btn("Realms", 5, false, () -> minecraft.gui.setScreen(new RealmsMainScreen(this)), new Anim(0, 16)));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    /** where the logo and buttons are centred: the middle, or the left side (Buttons: Left) */
    private float centerX() {
        float w = Math.min(210, width - 40);
        return net.slimeclient.module.ModuleManager.SLIME_MENU.layout.is("Left") && width > 420 ? 36 + w / 2 : width / 2f;
    }

    private float since() {
        return (System.currentTimeMillis() - openedAt) / 1000f;
    }

    /** 0..1 entrance progress for an element that starts {@code delay} seconds after opening. */
    private float enter(float delay) {
        return Anim.easeOutCubic(Math.max(0, Math.min(1, (since() - delay) / 0.55f)));
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor ctx) { int mx = ctx.mouseX(); int my = ctx.mouseY(); float delta = ctx.partialTicks();
        var menu = net.slimeclient.module.ModuleManager.SLIME_MENU;
        // 2.37: the chosen background (Panorama = Minecraft's own), then darkened as much as set
        if (!MenuBackgrounds.draw(ctx, menu.background.get(), 0, 0, width, height, since() + 5, false)) extractPanorama(ctx);
        // the own backgrounds are made to be seen: they get about half the darkening of Minecraft's panorama
        float dark = menu.darkness.f() / 55f * (MenuBackgrounds.shown(menu.background.get()).id().equals("Panorama") ? 1 : 0.5f);
        int a1 = (int) Math.min(255, 0xB0 * dark), a2 = (int) Math.min(255, 0xE0 * dark);
        ctx.fillGradient(0, 0, width, height, (a1 << 24) | (lerpColor(BG, 0xFF000000, 0.6f) & 0xFFFFFF), (a2 << 24) | (lerpColor(BG, 0xFF000000, 0.8f) & 0xFFFFFF));
        // soft green glow behind the logo – one textured quad
        float gx = centerX(), gy = glowY > 0 ? glowY : height * 0.3f;
        tinted(ctx, GLOW, gx - 190, gy - 120, 380, 240, 0, 0, 64, 64, 64, 64, alpha(ACCENT, 0.32f));
        float t = since();
        float px = (float) (mouseX / Math.max(1, width) - 0.5), py = (float) (mouseY / Math.max(1, height) - 0.5);
        var m = ctx.pose();
        if (menu.particles.on()) for (Particle p : particles) {
            float y = 1.1f - ((p.phase() + t * p.speed()) % 1.2f);
            float x = p.x() + (float) Math.sin(t * 0.4f + p.phase() * 9) * 0.01f;
            float sx = (x + px * 0.02f * p.depth()) * width, sy = (y + py * 0.02f * p.depth()) * height;
            m.pushMatrix();
            m.translate(sx, sy);
            m.rotate((float) Math.toRadians(t * p.spin()));
            // the particle texture has the cube and its glow baked in: one quad per particle
            float s = p.size() * 2.3f;
            tinted(ctx, PARTICLE, -s / 2, -s / 2, s, s, 0, 0, 32, 32, 32, 32, alpha(ACCENT, Math.min(1, p.alpha() * 2.4f)));
            m.popMatrix();
        }
    }

    /** Render time bookkeeping, read by the dev UI test. */
    public static long renderNanos, renderFrames;

    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx) { int mx = ctx.mouseX(); int my = ctx.mouseY(); float delta = ctx.partialTicks();
        long start = System.nanoTime();
        drawScreen(ctx, mx, my, delta);
        renderNanos += System.nanoTime() - start;
        renderFrames++;
    }

    private void drawScreen(GuiGraphicsExtractor ctx, int mx, int my, float delta) {
        mouseX = mx;
        mouseY = my;
        // background: drawn by Screen.renderWithTooltipAndSubtitles
        float t = since();

        // ---------------------------------------------------------- logo
        // vertical layout: logo block + buttons (118) centred in the space above the footer
        float le = enter(0.05f);
        float iconS = height < 300 ? 30 : 40;
        float block = iconS + 8 + 22 + 20 + 118;
        float top = Math.max(4, (height - 18 - block) / 2f);
        float logoY = top + (1 - le) * 14 + (float) Math.sin(t * 1.6f) * 2f;
        glowY = top + iconS + 18;
        float cxm = centerX();
        glow(ctx, cxm - iconS / 2, logoY, iconS, iconS, 10, alpha(ACCENT, le), 9);
        texture(ctx, ICON, cxm - iconS / 2, logoY, iconS, iconS, 0, 0, 128, 128, 128, 128, le);
        String a = "SLIME", b = " CLIENT";
        float sc = 2.6f, ww = (width(a) + width(b)) * sc;
        float wx = cxm - ww / 2, wy = top + iconS + 8;
        text(ctx, a, wx, wy, textAlpha(ACCENT, le), sc, true);
        text(ctx, b, wx + width(a) * sc, wy, textAlpha(TEXT, le), sc, true);
        centeredText(ctx, "v" + SlimeClient.VERSION + "  •  Minecraft " + SharedConstants.getCurrentVersion().name(),
                cxm, wy + 25, textAlpha(SUBTEXT, le), 0.8f, false);

        // ---------------------------------------------------------- buttons
        bw = Math.min(210, width - 40);
        bx = cxm - bw / 2;
        by = wy + 22 + 20;
        for (int i = 0; i < buttons.size(); i++) drawButton(ctx, i);

        // ---------------------------------------------------------- account chip
        drawAccount(ctx, enter(0.35f));

        // ---------------------------------------------------------- 2.37: Customize (backgrounds, darkness, layout)
        drawCustomize(ctx, enter(0.4f));
        drawSwitchBack(ctx, enter(0.45f));

        drawTournament(ctx, enter(0.45f)); // 2.42

        // ---------------------------------------------------------- footer
        float fe = enter(0.6f);
        String footer = "Slime Client " + SlimeClient.VERSION;
        text(ctx, footer, 6, height - 12, textAlpha(SUBTEXT, fe), 0.8f, false);
        String c = "Copyright Mojang AB. Do not distribute!";
        text(ctx, c, width - 6 - width(c) * 0.75f, height - 12, textAlpha(SUBTEXT, fe), 0.75f, false);
        String hint = "Right Shift in-game: modules & wardrobe";
        float left = 6 + width(footer) * 0.8f, right = width - 6 - width(c) * 0.75f;
        float hw = width(hint) * 0.75f;
        if (width / 2f - hw / 2 > left + 12 && width / 2f + hw / 2 < right - 12) centeredText(ctx, hint, width / 2f, height - 12, textAlpha(SUBTEXT, fe), 0.75f, false);

        TournamentShow.draw(ctx, width, height);
        if (fadeIn) {
            float f = 1 - Math.min(1, t / 0.9f);
            if (f > 0) ctx.fill(0, 0, width, height, alpha(0xFF000000, f));
        }
    }

    private float[] rect(int i) {
        float h = 24, gap = 6;
        if (i <= 1) return new float[]{bx, by + i * (h + gap), bw, h};
        float half = (bw - gap) / 2;
        // row 3: Slime Worlds | Realms, row 4: Options | Quit
        if (i == 2 || i == 5) return new float[]{i == 2 ? bx : bx + half + gap, by + 2 * (h + gap), half, h};
        float y = by + 3 * (h + gap) + 4;
        return new float[]{i == 3 ? bx : bx + half + gap, y, half, h};
    }

    private void drawButton(GuiGraphicsExtractor ctx, int i) {
        Btn btn = buttons.get(i);
        float[] r = rect(i);
        float e = enter(0.18f + i * 0.07f);
        float x = r[0], y = r[1] + (1 - e) * 16, w = r[2], h = r[3];
        boolean hov = e > 0.9f && hovered(mouseX, mouseY, r[0], r[1], w, h);
        float hv = btn.hover().to(hov ? 1 : 0);
        float lift = hv * 1.5f;
        y -= lift;

        // Liquid Glass: a dark see-through pane lit from inside by the Client Theme's colours – the accent on the left, its
        // partner colour on the right, both breathing – with a soft light under the mouse and a shine running across on hover
        int line = btn.icon() == 4 ? 0xFFFF6B6B : ACCENT, partner = glassPartner(line);
        if (hv > 0.01f) glow(ctx, x, y, w, h, 7, alpha(line, e * hv * 0.75f), 5);
        int base = btn.primary() ? 0xD8000000 | (lerpColor(BG, TEXT, 0.03f) & 0xFFFFFF) : 0xC8000000 | (BG & 0xFFFFFF);
        roundRect(ctx, x, y, w, h, 7, alpha(lerpColor(base, 0xE8000000 | (lerpColor(BG, TEXT, 0.07f) & 0xFFFFFF), hv), e));
        float breathe = 0.5f + 0.5f * (float) Math.sin(since() * 1.4f + i * 0.9f);
        tinted(ctx, GLOW, x, y, w * 0.62f, h, 0, 0, 64, 64, 64, 64, alpha(line, e * (0.26f + 0.12f * breathe + 0.3f * hv)));
        tinted(ctx, GLOW, x + w * 0.38f, y, w * 0.62f, h, 0, 0, 64, 64, 64, 64, alpha(partner, e * (0.2f + 0.12f * (1 - breathe) + 0.26f * hv)));
        if (hv > 0.01f) {
            float lx = (float) Math.max(x + h, Math.min(x + w - h, mouseX));
            tinted(ctx, GLOW, lx - h, y, h * 2, h, 0, 0, 64, 64, 64, 64, alpha(0xFFFFFFFF, e * hv * 0.22f));
            float s = (since() * 0.55f + i * 0.21f) % 1.4f;
            if (s < 1) {
                float sx = x + 4 + s * (w - 8 - h * 0.5f);
                tinted(ctx, GLOW, sx, y + 1, h * 0.5f, h - 2, 0, 0, 64, 64, 64, 64, alpha(0xFFFFFFFF, e * hv * 0.3f * (float) Math.sin(Math.PI * s)));
            }
        }
        roundOutline(ctx, x, y, w, h, 7, 1, alpha(lerpColor(0x38FFFFFF, line, hv * 0.7f), e));
        roundRect(ctx, x + 7, y + 0.5f, w - 14, 0.75f, 0.375f, alpha(0xFFFFFFFF, e * (0.16f + 0.22f * hv)));
        if (btn.primary()) {
            float barH = 8 + hv * 6;
            roundRect(ctx, x + 6, y + h / 2 - barH / 2, 2.5f, barH, 1.25f, alpha(ACCENT, e * (0.55f + 0.45f * hv)));
        }
        int fg = textAlpha(lerpColor(btn.primary() ? TEXT : lerpColor(TEXT, SUBTEXT, 0.3f), btn.icon() == 4 ? 0xFFFF8A8A : 0xFFFFFFFF, hv), e);
        drawIcon(ctx, btn.icon(), x + 16 + hv * 1.5f, y + h / 2, alpha(lerpColor(SUBTEXT, line, hv), e));
        float tx = btn.primary() ? x + w / 2 - width(btn.label()) / 2f : x + 28 + hv * 1.5f;
        text(ctx, btn.label(), tx + (btn.primary() ? hv * 2 : 0), y + h / 2 - 3.5f, fg, 1, true);
    }

    /** The Liquid Glass buttons' second colour: the theme colour, a little lighter. */
    private static int glassPartner(int argb) {
        return lerpColor(argb, 0xFFFFFFFF, 0.28f); // theme colour: the same hue, lighter
    }

    /** Tiny vector icons so buttons read at a glance. */
    private void drawIcon(GuiGraphicsExtractor ctx, int icon, float cx, float cy, int col) {
        switch (icon) {
            case 0 -> { // person
                roundRect(ctx, cx - 2.5f, cy - 5, 5, 5, 2.5f, col);
                roundRect(ctx, cx - 4.5f, cy + 1, 9, 4.5f, 2.5f, col);
            }
            case 1 -> { // two people
                roundRect(ctx, cx - 5.5f, cy - 4.5f, 4.5f, 4.5f, 2.25f, col);
                roundRect(ctx, cx + 1, cy - 4.5f, 4.5f, 4.5f, 2.25f, col);
                roundRect(ctx, cx - 7, cy + 1, 7.5f, 4, 2, col);
                roundRect(ctx, cx - 0.5f, cy + 1, 7.5f, 4, 2, col);
            }
            case 2 -> { // cloud
                roundRect(ctx, cx - 6, cy - 1, 12, 5.5f, 2.75f, col);
                roundRect(ctx, cx - 3, cy - 4.5f, 6.5f, 6.5f, 3.25f, col);
            }
            case 3 -> { // gear
                roundOutline(ctx, cx - 4, cy - 4, 8, 8, 4, 1.5f, col);
                for (int k = 0; k < 4; k++) {
                    float ox = k == 0 ? 0 : k == 1 ? 5 : k == 2 ? 0 : -5, oy = k == 0 ? -5 : k == 1 ? 0 : k == 2 ? 5 : 0;
                    roundRect(ctx, cx + ox - 1, cy + oy - 1, 2, 2, 0.6f, col);
                }
            }
            default -> { // power
                roundOutline(ctx, cx - 4.5f, cy - 4, 9, 9, 4.5f, 1.5f, col);
                roundRect(ctx, cx - 0.75f, cy - 6, 1.5f, 5, 0.75f, col);
            }
        }
    }

    // 2.38: back to the new Slime Client menu (the style chosen in its gear)
    private final net.slimeclient.util.Anim backHover = new net.slimeclient.util.Anim(0, 16);
    private static final String SWITCH_BACK = "New Slime menu";

    private float[] switchBackRect() {
        return new float[]{8, 34, width(SWITCH_BACK) * 0.85f + 20, 18};
    }

    private void drawSwitchBack(GuiGraphicsExtractor ctx, float e) {
        float[] r = switchBackRect();
        float x = r[0] - (1 - e) * 20, y = r[1], w = r[2], h = r[3];
        boolean hov = e > 0.9f && hovered(mouseX, mouseY, r[0], r[1], w, h);
        float hv = backHover.to(hov ? 1 : 0);
        roundRect(ctx, x, y, w, h, 6, alpha(0xB0000000 | (BG & 0xFFFFFF), e));
        roundOutline(ctx, x, y, w, h, 6, 1, alpha(lerpColor(0x28FFFFFF, ACCENT, hv), e));
        roundRect(ctx, x + 7, y + h / 2 - 2, 4, 4, 2, alpha(ACCENT, e));
        text(ctx, SWITCH_BACK, x + 15, y + h / 2 - 3, textAlpha(lerpColor(SUBTEXT, 0xFFFFFFFF, hv), e), 0.85f, false);
    }

    // 2.42: the pushed tournament right of the buttons, or as one line above the footer in a small window
    private java.util.List<TournamentCard.Area> tourAreas = java.util.List.of();
    private String tourNote = "";
    private long tourNoteAt;

    private void drawTournament(GuiGraphicsExtractor ctx, float e) {
        tourAreas = java.util.List.of();
        var t = net.slimeclient.net.TournamentFeed.current;
        if (t != null && e > 0.01f) {
            float room = width - 8 - (bx + bw) - 12, w = Math.min(190, room), h = TournamentCard.height(t);
            if (w >= 126) {
                float x = width - 8 - w + (1 - e) * 20, y = Math.max(44, by + 59 - h / 2);
                glow(ctx, x, y, w, h, 8, alpha(TournamentCard.color(t), (t.started() ? 0.5f : t.ended() ? 0.1f : 0.25f) * e), 7);
                roundRect(ctx, x, y, w, h, 8, alpha(0xE00B0F0D, e));
                tourAreas = TournamentCard.draw(ctx, t, x, y, w, e, mouseX, mouseY, since(), this::tourSay, this::tourJoin);
            } else {
                float sw = Math.min(300, width - 12);
                tourAreas = TournamentCard.strip(ctx, t, (width - sw) / 2, height - 29, sw, e, mouseX, mouseY, since(), this::tourSay, this::tourJoin);
            }
        }
        float left = 1 - (System.currentTimeMillis() - tourNoteAt) / 3500f;
        if (left > 0) {
            float a = Math.min(1, left * 6), w = width(tourNote) * 0.9f + 18;
            roundRect(ctx, (width - w) / 2, 6, w, 17, 6, alpha(0xF00B0F0D, a));
            centeredText(ctx, tourNote, width / 2f, 11, textAlpha(0xFFFFFFFF, a), 0.9f, false);
        }
    }

    private void tourSay(String s) {
        tourNote = s;
        tourNoteAt = System.currentTimeMillis();
    }

    private void tourJoin(net.minecraft.client.multiplayer.ServerData s) {
        net.minecraft.client.gui.screens.ConnectScreen.startConnecting(this, minecraft, net.minecraft.client.multiplayer.resolver.ServerAddress.parseString(s.ip), s, false, null);
    }

    private boolean tourClick(double mx, double my) {
        if (enter(0.45f) < 0.6f) return false;
        for (TournamentCard.Area a : tourAreas) {
            if (!hovered(mx, my, a.x(), a.y(), a.w(), a.h())) continue;
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F, 0.25F));
            a.run().run();
            return true;
        }
        return false;
    }

    /** dev (-Phometest): click JOIN NOW. */
    public void devJoinTournament() {
        for (TournamentCard.Area a : tourAreas) if (a.main()) a.run().run();
    }

    private void drawAccount(GuiGraphicsExtractor ctx, float e) {
        if (minecraft == null) return;
        SlimeNet.Account acc = SlimeNet.account;
        String name = minecraft.getUser().getName();
        boolean plus = acc.plus();
        String rank = plus ? "Slime+" : "Member";
        String pts = String.format(java.util.Locale.US, "%,d SP", acc.points);
        float w = Math.max(width(name), width(rank) * 0.75f + 12 + width(pts) * 0.75f) + 40, h = 28;
        float x = width - w - 8 + (1 - e) * 20, y = 8;
        roundRect(ctx, x, y, w, h, 8, alpha(0xD0000000 | (BG & 0xFFFFFF), e));
        roundOutline(ctx, x, y, w, h, 8, 1, alpha(plus ? GOLD : lerpColor(BG, TEXT, 0.16f), e * (plus ? 0.8f : 1)));
        var skin = minecraft.getSkinManager().createLookup(minecraft.getGameProfile(), false).get();
        PlayerFaceExtractor.extractRenderState(ctx, skin, (int) x + 6, (int) y + 6, 16);
        text(ctx, name, x + 28, y + 6, textAlpha(TEXT, e), 1, true);
        Identifier badge = net.slimeclient.cosmetic.Badges.mine().tex();
        texture(ctx, badge, x + 28, y + 16.5f, 6, 6, 0, net.slimeclient.cosmetic.Badges.mine().frame() * 32, 32, 32, 32, net.slimeclient.cosmetic.Badges.mine().frames() * 32, e);
        text(ctx, rank, x + 36, y + 17, textAlpha(plus ? GOLD : SUBTEXT, e), 0.75f, false);
        if (SlimeNet.configured() || acc.points > 0) {
            float rx = x + 36 + width(rank) * 0.75f + 6;
            text(ctx, "•  " + pts, rx, y + 17, textAlpha(ACCENT, e), 0.75f, false);
        }
    }

    private final net.slimeclient.util.Anim customizeHover = new net.slimeclient.util.Anim(0, 16);

    private float[] customizeRect() {
        float w = width(CUSTOMIZE) + 30, h = 20;
        return new float[]{8, 8, w, h};
    }

    private static final String CUSTOMIZE = "Customize";

    private void drawCustomize(GuiGraphicsExtractor ctx, float e) {
        float[] r = customizeRect();
        float x = r[0] - (1 - e) * 20, y = r[1], w = r[2], h = r[3];
        boolean hov = e > 0.9f && hovered(mouseX, mouseY, r[0], r[1], w, h);
        float hv = customizeHover.to(hov ? 1 : 0);
        if (hv > 0.01f) glow(ctx, x, y, w, h, 7, alpha(ACCENT, e * hv * 0.6f), 5);
        roundRect(ctx, x, y, w, h, 7, alpha(0xD0000000 | (BG & 0xFFFFFF), e));
        roundOutline(ctx, x, y, w, h, 7, 1, alpha(lerpColor(0x38FFFFFF, ACCENT, hv), e));
        // a little brush: handle and tip
        var m = ctx.pose();
        m.pushMatrix();
        m.translate(x + 11, y + h / 2);
        m.rotate((float) Math.toRadians(-40));
        int col = alpha(lerpColor(SUBTEXT, ACCENT, hv), e);
        roundRect(ctx, -1.2f, -6, 2.4f, 7, 1.2f, col);
        roundRect(ctx, -2.4f, 1, 4.8f, 5, 2, alpha(ACCENT, e));
        m.popMatrix();
        text(ctx, CUSTOMIZE, x + 20, y + h / 2 - 3.5f, textAlpha(lerpColor(TEXT, 0xFFFFFFFF, hv), e), 1, true);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x(), my = event.y();
        int button = net.slimeclient.util.Mouse.btn(event.button());
        if (button == 0) {
            if (tourClick(mx, my)) return true;
            float[] cr = customizeRect();
            if (enter(0.4f) > 0.6f && hovered(mx, my, cr[0], cr[1], cr[2], cr[3])) {
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F, 0.25F));
                minecraft.gui.setScreen(new MenuStyleScreen(this));
                return true;
            }
            float[] sb = switchBackRect();
            if (enter(0.45f) > 0.6f && hovered(mx, my, sb[0], sb[1], sb[2], sb[3])) {
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F, 0.25F));
                net.slimeclient.gui.home.HomeSettings.useStyle(net.slimeclient.gui.home.HomeSettings.SLIME);
                minecraft.gui.setScreen(new net.slimeclient.gui.home.SlimeHomeScreen());
                return true;
            }
            for (int i = 0; i < buttons.size(); i++) {
                float[] r = rect(i);
                if (enter(0.18f + i * 0.07f) > 0.6f && hovered(mx, my, r[0], r[1], r[2], r[3])) {
                    minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F, 0.25F));
                    buttons.get(i).action().run();
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }
}
