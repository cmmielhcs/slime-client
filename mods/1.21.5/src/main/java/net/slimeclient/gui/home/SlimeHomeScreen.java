package net.slimeclient.gui.home;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.multiplayer.SafetyScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.slimeclient.compat.InputEvents.KeyEvent;
import net.slimeclient.compat.InputEvents.MouseButtonEvent;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.storage.LevelSummary;
import net.slimeclient.SlimeClient;
import net.slimeclient.cosmetic.Cosmetics;
import net.slimeclient.cosmetic.NametagRenderer;
import net.slimeclient.cosmetic.NametagStyle;
import net.slimeclient.gui.ClickGuiScreen;
import net.slimeclient.gui.MenuBackgrounds;
import net.slimeclient.gui.MenuStyleScreen;
import net.slimeclient.lyrics.LyricsTextures;
import net.slimeclient.lyrics.MediaSession;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.net.Party;
import net.slimeclient.gui.TournamentCard;
import net.slimeclient.gui.TournamentShow;
import net.slimeclient.net.SlimeNet;
import net.slimeclient.net.TournamentFeed;
import net.slimeclient.util.Anim;
import net.slimeclient.util.UiSound;
import com.mojang.blaze3d.platform.InputConstants;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Consumer;

import static net.slimeclient.util.Render2D.*;

/**
 * 2.38: the "Slime Client" main menu style. Your skin stands in the middle (it looks at the mouse, the scene moves a
 * little with it), with Play / Wardrobe / Marketplace on top, your music and account at the bottom left and
 * Singleplayer / Multiplayer on the right. Party members stand next to you. Coming back from a world, everyone walks in
 * and waves.
 */
public class SlimeHomeScreen extends Screen {
    private static final ResourceLocation ICON = ResourceLocation.fromNamespaceAndPath(SlimeClient.MOD_ID, "icon.png");
    private static final int GOLD = 0xFFFFC94D, RED = 0xFFFF6B6B, CARD = 0xE60D1210, CARD_LINE = 0x30FFFFFF;

    /** Set by the client tick while a world is loaded: the next main menu is a "coming back" one. */
    public static boolean wasInWorld;
    private static boolean firstOpen = true;
    private static int lastTab;
    private static boolean lastMulti;

    private enum Tab { PLAY, WARDROBE }

    private record Hit(float x, float y, float w, float h, Consumer<Integer> action) {}

    private final List<Hit> hits = new ArrayList<>();
    private final long opened = System.currentTimeMillis();
    private final boolean cameBack, fadeIn;
    private Tab tab = lastTab == 1 ? Tab.WARDROBE : Tab.PLAY;
    private boolean multi = lastMulti;
    private final Anim tabAnim = new Anim(0, 10), wardrobeAnim = new Anim(0, 9), popupAnim = new Anim(0, 16), serversAnim = new Anim(0, 14), addAnim = new Anim(0, 14);
    private MenuAvatar me;
    private final List<MenuAvatar> party = new ArrayList<>();
    private String partyKey = "";
    private double mouseX, mouseY;
    private boolean gearOpen, serversOpen, addOpen;
    private String addName = "", addIp = "";
    private int addFocus = 1;
    private Cosmetics.Type picking;
    private float wardrobeYaw;
    private boolean draggingSkin;
    private double dragStartX;
    // 2.38: the skin can be picked up and thrown around; the camera leans in when the mouse is on it
    private final Anim hoverAnim = new Anim(0, 7);
    /** the cards drawn last frame: the skin does not react to the mouse under them */
    private final List<float[]> panels = new ArrayList<>();
    private boolean pressSkin, movedSkin;
    private double pressX, pressY;
    /** Play was pressed: the camera rushes into the skin and the screen goes white, then {@link #leaveAction} runs. */
    private long leaveAt = -1;
    private Runnable leaveAction;
    private static final float LEAVE_MS = 620;
    private String toast;
    private long toastAt;

    public SlimeHomeScreen() {
        super(Component.literal("Slime Client"));
        cameBack = wasInWorld;
        fadeIn = firstOpen || wasInWorld;
        // 2.38: on start the camera flies in; coming back from a world it zooms out of the white instead (see camZoom)
        if (firstOpen && !wasInWorld) HomeScenes.introAt = System.currentTimeMillis();
        wasInWorld = false;
        firstOpen = false;
    }

    @Override
    protected void init() {
        if (me == null) {
            me = MenuAvatar.me();
            if (cameBack) me.walkIn(-3.2f, 350, 1500);
            else me.wave(700);
        }
        HomeData.loadWorlds();
        HomeData.pingAll();
    }

    @Override
    public void removed() {
        if (me != null) me.dispose();
        for (MenuAvatar a : party) a.dispose();
        HomeData.stop();
    }

    @Override
    public void tick() {
        HomeData.tick();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    private float since() {
        return (System.currentTimeMillis() - opened) / 1000f;
    }

    private float enter(float delay) {
        return Anim.easeOutCubic(Math.max(0, Math.min(1, (since() - delay) / 0.5f)));
    }

    private void hit(float x, float y, float w, float h, Consumer<Integer> a) {
        hits.add(new Hit(x, y, w, h, a));
    }

    /** dev (-Phometest): 0 plain, 1 gear open, 2 Add server with an address typed. */
    public void devState(int n, String ip) {
        gearOpen = n == 1;
        if (n == 2) {
            openAdd();
            addIp = ip;
        }
    }

    /** dev (-Pdragtest): where the "mouse" is (−1: the real one), and the skin picked up / moved / dropped. */
    public double devMx = -1, devMy = -1;

    public float devSkinX() {
        return me.feetX() != 0 ? me.feetX() : skinCx();
    }

    public float devSkinFoot() {
        return skinFoot();
    }

    public float devSkinSize() {
        return skinSize();
    }

    public void devGrab(double x, double y) {
        devMx = x;
        devMy = y;
        me.grab(x, y);
    }

    public void devDrag(double x, double y) {
        devMx = x;
        devMy = y;
        me.drag(x, y);
    }

    public void devRelease() {
        me.release();
    }

    /** dev: Play, but instead of a world it comes straight back as after leaving one. */
    public void devPlay() {
        leave(() -> {
            wasInWorld = true;
            minecraft.setScreen(new SlimeHomeScreen());
        });
    }

    public void tell(String s) {
        say(s);
    }

    private void say(String s) {
        toast = s;
        toastAt = System.currentTimeMillis();
    }

    // ------------------------------------------------------------------ camera
    /** 0..1 how far the Play rush got (−1: not leaving). */
    private float leaving() {
        if (leaveAt < 0) return -1;
        return Math.min(1, (System.currentTimeMillis() - leaveAt) / LEAVE_MS);
    }

    /** Coming back from a world: 1 right after, 0 when the camera has zoomed back out. */
    private float backZoom() {
        if (!cameBack) return 0;
        float q = Math.min(1, since() / 1.5f);
        return 1 - Anim.easeOutCubic(q);
    }

    /** How much the camera is zoomed in on the skin now (1 = normal). */
    private float camZoom() {
        float z = 1 + 0.11f * Anim.easeOutCubic(hoverAnim.value) * (1 - wardrobeAnim.value);
        float l = leaving();
        if (l > 0) z *= 1 + 2.6f * l * l * l;
        z *= 1 + 1.3f * backZoom();
        return z;
    }

    /** The point the camera zooms on: the skin's face (or its body when it is held). */
    private float camX() {
        return me != null && me.feetX() != 0 ? me.feetX() : skinCx();
    }

    private float camY() {
        float size = skinSize();
        return (me != null && me.feetY() != 0 ? Math.min(me.feetY(), skinFoot()) : skinFoot()) - size * 1.35f;
    }

    private void camPush(GuiGraphics ctx) {
        float z = camZoom(), fx = camX(), fy = camY();
        var m = ctx.pose();
        m.pushPose();
        if (z != 1) {
            m.translate(fx, fy, 0);
            m.scale(z, z, 1);
            m.translate(-fx, -fy, 0);
        }
    }

    private boolean overPanel(double mx, double my) {
        for (float[] p : panels) if (hovered(mx, my, p[0], p[1], p[2], p[3])) return true;
        return my < 30;
    }

    private static void camPop(GuiGraphics ctx) {
        var m = ctx.pose();
        m.popPose();
    }

    /** Play: rush into the skin, then do {@code then} (open the world, join the server). */
    private void leave(Runnable then) {
        if (leaveAt >= 0) return;
        leaveAt = System.currentTimeMillis();
        leaveAction = then;
        gearOpen = serversOpen = false;
        UiSound.play(UiSound.Kind.CLICK);
    }

    // ------------------------------------------------------------------ background
    @Override
    public void renderBackground(GuiGraphics ctx, int mx, int my, float delta) {
        var menu = ModuleManager.SLIME_MENU;
        // parallax: the scene is drawn a bit larger than the screen and slides against the mouse
        float px = (float) (mouseX / Math.max(1, width) - 0.5), py = (float) (mouseY / Math.max(1, height) - 0.5);
        float over = 0.05f;
        float bw = width * (1 + over), bh = height * (1 + over);
        float bx = -width * over / 2 - px * width * over, by = -height * over / 2 - py * height * over;
        boolean animated = "animated".equals(HomeSettings.scene()) || !HomeScenes.available();
        camPush(ctx);
        if (animated) {
            if (!MenuBackgrounds.draw(ctx, menu.background.get(), bx, by, bw, bh, since() + 5, false)) renderPanorama(ctx, delta);
        } else if (!HomeScenes.draw(ctx, bx, by, bw, bh, since() + 5)) {
            // the picture is still loading (or fading in over the panorama)
            renderPanorama(ctx, delta);
            HomeScenes.draw(ctx, bx, by, bw, bh, since() + 5);
        }
        if (!animated) ShaderLook.draw(ctx, width, height, since(), px, py);
        camPop(ctx);
        float w = wardrobeAnim.value;
        // soft dark edges so the panels read, a little darker in the wardrobe
        ctx.fillGradient(0, 0, width, 40, 0xA0000000, 0x00000000);
        ctx.fillGradient(0, height - 70, width, height, 0x00000000, 0xB0000000);
        if (w > 0) ctx.fill(0, 0, width, height, alpha(0xFF000000, 0.35f * w));
    }

    // ------------------------------------------------------------------ drawing
    @Override
    public void render(GuiGraphics ctx, int mx, int my, float delta) {
        // 1.21.4 / 1.21.5 draw no background on their own
        renderBackground(ctx, mx, my, delta);
        mouseX = devMx >= 0 ? devMx : mx;
        mouseY = devMy >= 0 ? devMy : my;
        hits.clear();
        tabAnim.to(tab == Tab.WARDROBE ? 1 : 0);
        wardrobeAnim.to(tab == Tab.WARDROBE ? 1 : 0);
        tabAnim.update();
        wardrobeAnim.update();
        popupAnim.to(gearOpen ? 1 : 0);
        popupAnim.update();
        serversAnim.to(serversOpen ? 1 : 0);
        serversAnim.update();
        addAnim.to(addOpen ? 1 : 0);
        addAnim.update();
        syncParty();

        drawSkins(ctx);
        panels.clear();
        drawTopBar(ctx);
        float w = wardrobeAnim.value;
        if (w < 0.99f) drawPlay(ctx, 1 - w);
        if (w > 0.01f) drawWardrobe(ctx, w);
        if (serversAnim.value > 0.01f) { // popups above the cards
            ctx.pose().pushPose();
            ctx.pose().translate(0, 0, 100);
            drawServers(ctx, serversAnim.value);
            ctx.pose().popPose();
        }
        if (addAnim.value > 0.01f) { // popups above the cards
            ctx.pose().pushPose();
            ctx.pose().translate(0, 0, 200);
            drawAdd(ctx, addAnim.value);
            ctx.pose().popPose();
        }
        if (popupAnim.value > 0.01f) { // popups above the cards
            ctx.pose().pushPose();
            ctx.pose().translate(0, 0, 300);
            drawGear(ctx, popupAnim.value);
            ctx.pose().popPose();
        }
        drawToast(ctx);
        TournamentShow.draw(ctx, width, height);

        if (fadeIn && !cameBack) {
            float f = 1 - Math.min(1, since() / 0.9f);
            if (f > 0) ctx.fill(0, 0, width, height, alpha(0xFF000000, f));
        }
        // 2.38: back from a world the screen comes out of white while the camera zooms out
        if (cameBack) {
            float f = 1 - Math.min(1, since() / 0.7f);
            if (f > 0) ctx.fill(0, 0, width, height, alpha(0xFFFFFFFF, f * f));
        }
        // Play: everything goes bright and white while the camera rushes in
        float l = leaving();
        if (l >= 0) {
            ctx.fill(0, 0, width, height, alpha(0xFFFFFFFF, Math.min(1, l * l * 1.15f)));
            if (l >= 1 && leaveAction != null) {
                Runnable r = leaveAction;
                leaveAction = null;
                minecraft.execute(() -> {
                    r.run();
                    leaveAt = -1; // if it came straight back (world failed to open) the menu works again
                });
            }
        }
    }

    private void drawToast(GuiGraphics ctx) {
        if (toast == null) return;
        float t = (System.currentTimeMillis() - toastAt) / 1000f;
        if (t > 3) {
            toast = null;
            return;
        }
        float a = Math.min(1, Math.min(t / 0.2f, (3 - t) / 0.4f));
        float tw = width(toast) + 20, x = width / 2f - tw / 2, y = 34 + (1 - Math.min(1, t / 0.25f)) * 6;
        roundRect(ctx, x, y, tw, 16, 8, alpha(0xF0111814, a));
        roundOutline(ctx, x, y, tw, 16, 8, 1, alpha(ACCENT, a));
        centeredText(ctx, toast, width / 2f, y + 4.5f, textAlpha(TEXT, a), 1, false);
    }

    // ---- the skins in the middle
    private void syncParty() {
        List<Party.Member> ms = Party.inParty ? Party.members : List.of();
        StringBuilder key = new StringBuilder();
        for (Party.Member m : ms) key.append(m.uuid()).append(',');
        if (key.toString().equals(partyKey)) return;
        partyKey = key.toString();
        for (MenuAvatar a : party) a.dispose();
        party.clear();
        int i = 0;
        for (Party.Member m : ms) {
            UUID id = parse(m.uuid());
            if (id == null || id.equals(me.uuid)) continue;
            MenuAvatar a = new MenuAvatar(id, m.name());
            // alternate right / left of you, a step further out each time
            int slot = i / 2 + 1;
            float off = (i % 2 == 0 ? 1 : -1) * slot * 0.72f;
            a.place(off);
            if (cameBack) a.walkIn(off < 0 ? -3.4f - slot * 0.4f : -3.0f - slot * 0.4f, 350 + i * 160L, 1500);
            party.add(a);
            i++;
        }
    }

    private static UUID parse(String s) {
        if (s == null) return null;
        try {
            if (s.length() == 32) s = s.replaceFirst("(\\w{8})(\\w{4})(\\w{4})(\\w{4})(\\w{12})", "$1-$2-$3-$4-$5");
            return UUID.fromString(s);
        } catch (Exception e) {
            return null;
        }
    }

    private float skinSize() {
        float w = wardrobeAnim.value;
        float play = Math.min(height * 0.15f, width * 0.08f), wardrobe = Math.min(height * 0.22f, width * 0.12f);
        return play + (wardrobe - play) * w;
    }

    private float skinCx() {
        float w = wardrobeAnim.value;
        return width * (0.46f + (0.5f - 0.46f) * w);
    }

    private float skinFoot() {
        float w = wardrobeAnim.value;
        return height * (0.84f + (0.88f - 0.84f) * w);
    }

    private void drawSkins(GuiGraphics ctx) {
        float size = skinSize(), cx = skinCx(), foot = skinFoot();
        float par = (float) (mouseX / Math.max(1, width) - 0.5) * 2;
        float w = wardrobeAnim.value;
        // in the wardrobe the skin turns by dragging instead of with the mouse
        if (!draggingSkin && w > 0.5f) wardrobeYaw *= 0.97f;
        float yawShift = w * wardrobeYaw / 12f;
        // the camera leans in on the skin while the mouse is on it (or it is held)
        boolean onSkin = w < 0.5f && leaveAt < 0 && !gearOpen && !serversOpen && !addOpen && (me.held() || me.over(mouseX, mouseY) && !overPanel(mouseX, mouseY));
        hoverAnim.to(onSkin ? 1 : 0);
        camPush(ctx);
        // party members behind you first, then you in front; each with its shadow on the ground
        for (MenuAvatar a : party) {
            if (w > 0.5f) continue;
            a.shadow(ctx, cx, foot - size * 0.04f, size * 0.92f, 1 - w);
            a.draw(ctx, cx, foot - size * 0.04f, size * 0.92f, mouseX, mouseY, par * 0.6f);
            drawTag(ctx, a, a.screenX(cx, size * 0.92f), a.headTop(foot - size * 0.04f, size * 0.92f), 1 - w);
        }
        me.shadow(ctx, cx, foot, size, 1);
        me.draw(ctx, cx, foot, size, w > 0.5f ? cx + yawShift * size : mouseX, w > 0.5f ? foot - size * 1.6f : mouseY, par * (1 - w) + yawShift);
        drawTag(ctx, me, me.screenX(cx, size), me.headTop(foot + me.lift() * size, size), 1);
        camPop(ctx);
        // the skin is a button: Play → hold to pick it up, click to open the wardrobe; in the wardrobe dragging turns it
        float hx = (me.feetX() != 0 ? me.feetX() : cx) - size * 0.45f, hy = (me.feetY() != 0 ? me.feetY() : foot) - size * 1.95f;
        if (w < 0.5f && leaveAt < 0) hit(hx, hy, size * 0.9f, size * 1.95f, b -> {
            if (b != 0) return;
            pressSkin = true;
            movedSkin = false;
            pressX = mouseX;
            pressY = mouseY;
        });
    }

    /** Your name above the skin: in Minecraft's font, with your Slime nametag colours and effect if you have one. */
    private void drawTag(GuiGraphics ctx, MenuAvatar a, float x, float top, float alpha) {
        if (alpha <= 0.01f || a.arrived() < 0.02f) return;
        boolean self = Cosmetics.isLocalPlayer(a.uuid);
        NametagStyle style = self ? ownStyle() : remoteStyle(a.uuid);
        String name = a.name;
        float sc = Math.max(1, Math.min(1.6f, skinSize() / 40f));
        float nw = NametagRenderer.width(font, name, style != null && style.bold()) * sc;
        float y = top - 12 * sc;
        var m = ctx.pose();
        m.pushPose();
        m.translate(x - nw / 2, y, 0);
        m.scale(sc, sc, 1);
        net.slimeclient.cosmetic.NametagFx.Tex fx = style != null ? NametagRenderer.fx(name, style) : null;
        float pad = 3;
        float tw = fx != null ? fx.sheet.textW() : nw / sc;
        roundRect(ctx, -pad, -2, tw + pad * 2, 12, 3, alpha(0x70000000, alpha));
        if (fx != null) {
            float half = fx.halfWidth();
            var sheet = fx.sheet;
            for (float[] q : net.slimeclient.cosmetic.NametagFx.slices(fx, style, NametagRenderer.time(), 0)) {
                int u0 = Math.round(q[4] * sheet.width()), v0 = Math.round(q[5] * sheet.height()), u1 = Math.round(q[6] * sheet.width()), v1 = Math.round(q[7] * sheet.height());
                if (u1 > u0) texture(ctx, (ResourceLocation) fx.id, q[0] + half, q[1], q[2] - q[0], q[3] - q[1], u0, v0, u1 - u0, v1 - v0, sheet.width(), sheet.height(), alpha);
            }
        } else if (style != null) {
            NametagRenderer.renderGui(ctx, name, style, 0, 0, alpha);
        } else {
            ctx.drawString(font, name, 0, 0, textAlpha(0xFFFFFFFF, alpha), false);
        }
        m.popPose();
    }

    private static NametagStyle ownStyle() {
        var acc = SlimeNet.account;
        return acc.nametagFx != null ? NametagStyle.local(acc.nametagFx) : acc.plus() ? acc.nametag : null;
    }

    private static NametagStyle remoteStyle(UUID id) {
        SlimeNet.Remote r = SlimeNet.remote(id);
        return r == null ? null : r.nametag();
    }

    // ---- top bar: logo, tabs, icons, you, close
    private void drawTopBar(GuiGraphics ctx) {
        float e = enter(0.05f);
        float y = 8 - (1 - e) * 10;
        texture(ctx, ICON, 10, y, 14, 14, 0, 0, 128, 128, 128, 128, e);
        text(ctx, "SLIME", 28, y + 3.5f, textAlpha(ACCENT, e), 1, true);
        text(ctx, " CLIENT", 28 + width("SLIME"), y + 3.5f, textAlpha(TEXT, e), 1, true);

        String[] tabs = {"Play", "Wardrobe", "Marketplace"};
        float total = 0;
        for (String t : tabs) total += width(t) + 22;
        float tabsX = Math.max(30 + width("SLIME CLIENT"), Math.min(width / 2f - total / 2, width - 160 - width(minecraft.getUser().getName()) - total));
        float tx = tabsX;
        for (int i = 0; i < tabs.length; i++) {
            String t = tabs[i];
            float tw = width(t) + 22;
            boolean active = (i == 0 && tab == Tab.PLAY) || (i == 1 && tab == Tab.WARDROBE);
            boolean hov = hovered(mouseX, mouseY, tx, y - 2, tw, 18);
            int col = active ? TEXT : hov ? lerpColor(SUBTEXT, TEXT, 0.6f) : SUBTEXT;
            centeredText(ctx, t, tx + tw / 2, y + 3.5f, textAlpha(col, e), 1, false);
            final int idx = i;
            hit(tx, y - 2, tw, 18, b -> {
                if (idx == 0) setTab(Tab.PLAY);
                else if (idx == 1) setTab(Tab.WARDROBE);
                else minecraft.setScreen(ClickGuiScreen.at("Item Shop"));
            });
            tx += tw;
        }
        // the underline slides between Play and Wardrobe
        float p = tabAnim.value;
        float x0 = tabsX, w0 = width(tabs[0]) + 22, w1 = width(tabs[1]) + 22;
        float ux = x0 + p * w0, uw = (w0 + (w1 - w0) * p) * 0.5f;
        roundRect(ctx, ux + ((w0 + (w1 - w0) * p) - uw) / 2, y + 15, uw, 1.5f, 0.75f, alpha(ACCENT, e));

        // right: Discord, settings, you, close
        float rx = width - 10;
        rx -= 14;
        iconButton(ctx, rx, y, 14, 4, e, b -> minecraft.stop()); // close
        rx -= 6;
        String name = minecraft.getUser().getName();
        float nameW = width(name);
        rx -= 16;
        var skin = minecraft.getSkinManager().getInsecureSkin(minecraft.getGameProfile());
        PlayerFaceRenderer.draw(ctx, skin, (int) rx, (int) y - 1, 16);
        rx -= nameW + 5;
        text(ctx, name, rx, y + 3.5f, textAlpha(TEXT, e), 1, false);
        hit(rx, y - 2, nameW + 21, 18, b -> setTab(Tab.WARDROBE));
        rx -= 22;
        iconButton(ctx, rx, y, 14, 1, e, b -> gearOpen = !gearOpen); // settings
        rx -= 20;
        iconButton(ctx, rx, y, 14, 2, e, b -> minecraft.setScreen(ClickGuiScreen.at("Friends"))); // friends
        rx -= 20;
        iconButton(ctx, rx, y, 14, 3, e, b -> DiscordLink.start(this::say)); // Discord
        rx -= 20;
        iconButton(ctx, rx, y, 14, 5, e, b -> net.slimeclient.gui.HideoutScreen.open(this)); // your hideout, your clan's and your friends'
    }

    /** Small round icon buttons: 1 gear, 2 friends, 3 Discord, 4 close. */
    private void iconButton(GuiGraphics ctx, float x, float y, float s, int icon, float e, Consumer<Integer> a) {
        boolean hov = hovered(mouseX, mouseY, x - 2, y - 2, s + 4, s + 4);
        if (hov) roundRect(ctx, x - 2, y - 2, s + 4, s + 4, 4, alpha(icon == 4 ? RED : 0xFFFFFFFF, 0.14f * e));
        int col = textAlpha(hov ? TEXT : SUBTEXT, e);
        float cx = x + s / 2, cy = y + s / 2;
        switch (icon) {
            case 1 -> { // gear
                roundOutline(ctx, cx - 3.5f, cy - 3.5f, 7, 7, 3.5f, 1.5f, col);
                for (int k = 0; k < 8; k++) {
                    double ang = k * Math.PI / 4;
                    roundRect(ctx, cx + (float) Math.cos(ang) * 5 - 1, cy + (float) Math.sin(ang) * 5 - 1, 2, 2, 0.8f, col);
                }
            }
            case 2 -> { // two people
                roundRect(ctx, cx - 5, cy - 4, 4, 4, 2, col);
                roundRect(ctx, cx + 1, cy - 4, 4, 4, 2, col);
                roundRect(ctx, cx - 6.5f, cy + 1, 7, 4, 2, col);
                roundRect(ctx, cx - 0.5f, cy + 1, 7, 4, 2, col);
            }
            case 3 -> { // Discord: a rounded controller-like face with two eyes
                int dc = hov ? 0xFF5865F2 : col;
                roundRect(ctx, cx - 6, cy - 4, 12, 8.5f, 3.5f, dc);
                roundRect(ctx, cx - 3.2f, cy - 1.2f, 2, 2.4f, 1, 0xFF0D1210);
                roundRect(ctx, cx + 1.2f, cy - 1.2f, 2, 2.4f, 1, 0xFF0D1210);
            }
            case 5 -> { // a house: the Slime Hideouts
                var hm = ctx.pose();
                hm.pushPose();
                hm.translate(cx, cy - 1.2f, 0);
                hm.mulPose(com.mojang.math.Axis.ZP.rotation((float) Math.toRadians(45)));
                roundRect(ctx, -3.6f, -3.6f, 7.2f, 7.2f, 1, col);
                hm.popPose();
                roundRect(ctx, cx - 4, cy - 1, 8, 6, 1, col);
                roundRect(ctx, cx - 1.2f, cy + 1.6f, 2.4f, 3.4f, 0.6f, 0xFF0D1210);
            }
            default -> { // close: an X
                var m = ctx.pose();
                m.pushPose();
                m.translate(cx, cy, 0);
                m.mulPose(com.mojang.math.Axis.ZP.rotation((float) Math.toRadians(45)));
                int xc = hov ? RED : col;
                roundRect(ctx, -5, -0.75f, 10, 1.5f, 0.75f, xc);
                roundRect(ctx, -0.75f, -5, 1.5f, 10, 0.75f, xc);
                m.popPose();
            }
        }
        hit(x - 2, y - 2, s + 4, s + 4, a);
    }

    // ---- Play: the vanilla offer, music, account, Singleplayer / Multiplayer
    private void drawPlay(GuiGraphics ctx, float a) {
        float e = enter(0.25f) * a;
        if (!HomeSettings.askedVanilla()) drawVanillaOffer(ctx, e);
        drawMusic(ctx, enter(0.35f) * a);
        drawAccount(ctx, enter(0.4f) * a);
        drawRightPanel(ctx, enter(0.3f) * a);
        drawTournament(ctx, enter(0.45f) * a);
        // the hint under the skin
        float ha = enter(1.2f) * a * 0.7f;
        if (party.isEmpty()) centeredText(ctx, "Click your skin to change your look, hold to pick it up", skinCx(), skinFoot() + 6, textAlpha(SUBTEXT, ha), 0.75f, false);
    }

    private void drawVanillaOffer(GuiGraphics ctx, float e) {
        float x = 10 - (1 - e) * 20, y = 32, w = 168, h = 66;
        card(ctx, x, y, w, h, e);
        text(ctx, "Prefer vanilla Minecraft?", x + 8, y + 7, textAlpha(TEXT, e), 1, false);
        List<String> lines = wrap("Switch to Minecraft's own main menu, pause screen and loading screens. You can switch back with the gear at the top right of the Slime menu.", w - 16, 0.7f);
        float ly = y + 19;
        for (String l : lines) {
            text(ctx, l, x + 8, ly, textAlpha(SUBTEXT, e), 0.7f, false);
            ly += 7;
        }
        float bw = (w - 20) / 2;
        button(ctx, x + 8, y + h - 18, bw, 13, "Keep Slime Client", false, e, b -> HomeSettings.setAskedVanilla());
        button(ctx, x + 12 + bw, y + h - 18, bw, 13, "Use vanilla", false, e, b -> {
            HomeSettings.setAskedVanilla();
            HomeSettings.useStyle("Vanilla");
            minecraft.setScreen(new net.minecraft.client.gui.screens.TitleScreen());
        });
    }

    private void drawMusic(GuiGraphics ctx, float e) {
        MediaSession.Track t = MediaSession.track();
        if (t == null || e <= 0.01f) return;
        float w = 168, h = 40, x = 10 - (1 - e) * 20, y = height - 34 - h - 8;
        card(ctx, x, y, w, h, e);
        ResourceLocation cover = LyricsTextures.cover();
        float cs = h - 10;
        if (cover != null) texture(ctx, cover, x + 5, y + 5, cs, cs, 0, 0, LyricsTextures.coverSize(), LyricsTextures.coverSize(), LyricsTextures.coverSize(), LyricsTextures.coverSize(), e);
        else roundRect(ctx, x + 5, y + 5, cs, cs, 4, alpha(ACCENT_DARK, e));
        float tx = x + 10 + cs, tw = w - cs - 18;
        text(ctx, clip(t.title(), tw, 0.85f), tx, y + 6, textAlpha(TEXT, e), 0.85f, false);
        text(ctx, clip(t.artist() + " · " + t.app(), tw, 0.7f), tx, y + 15, textAlpha(SUBTEXT, e), 0.7f, false);
        long pos = MediaSession.position(), dur = Math.max(1, t.durationMs());
        float p = Math.max(0, Math.min(1, pos / (float) dur));
        roundRect(ctx, tx, y + 28, tw, 2, 1, alpha(0x40FFFFFF, e));
        roundRect(ctx, tx, y + 28, tw * p, 2, 1, alpha(ACCENT, e));
        text(ctx, time(pos), tx, y + 32, textAlpha(SUBTEXT, e), 0.6f, false);
        String d = time(dur);
        text(ctx, d, tx + tw - width(d) * 0.6f, y + 32, textAlpha(SUBTEXT, e), 0.6f, false);
        if (MediaSession.playing()) for (int k = 0; k < 3; k++) {
            float bh = 2 + (float) Math.abs(Math.sin(since() * 5 + k * 1.7)) * 4;
            roundRect(ctx, x + w - 12 + k * 2.6f, y + 12 - bh, 1.6f, bh, 0.8f, alpha(ACCENT, e));
        }
    }

    private static String time(long ms) {
        long s = ms / 1000;
        return s / 60 + ":" + String.format(Locale.ROOT, "%02d", s % 60);
    }

    private String clip(String s, float w, float sc) {
        if (s == null) return "";
        if (width(s) * sc <= w) return s;
        while (s.length() > 1 && width(s + "…") * sc > w) s = s.substring(0, s.length() - 1);
        return s + "…";
    }

    private void drawAccount(GuiGraphics ctx, float e) {
        if (e <= 0.01f) return;
        float w = 168, h = 26, x = 10 - (1 - e) * 20, y = height - h - 8;
        card(ctx, x, y, w, h, e);
        var skin = minecraft.getSkinManager().getInsecureSkin(minecraft.getGameProfile());
        PlayerFaceRenderer.draw(ctx, skin, (int) x + 5, (int) y + 5, 16);
        String name = minecraft.getUser().getName();
        text(ctx, name, x + 26, y + 5, textAlpha(TEXT, e), 0.9f, false);
        var acc = SlimeNet.account;
        String sub = (acc.plus() ? "Slime+" : "Member") + (acc.points > 0 ? "  •  " + String.format(Locale.US, "%,d SP", acc.points) : "");
        text(ctx, sub, x + 26, y + 15, textAlpha(acc.plus() ? GOLD : SUBTEXT, e), 0.7f, false);
        // change skin, switch account
        float bx = x + w - 48;
        smallIcon(ctx, bx, y + 5, "Skin", e, b -> minecraft.setScreen(new net.slimeclient.gui.SkinScreen(this)));
        smallIcon(ctx, bx + 24, y + 5, "Acc", e, b -> AccountSwitch.open(this));
    }

    private void smallIcon(GuiGraphics ctx, float x, float y, String label, float e, Consumer<Integer> a) {
        boolean hov = hovered(mouseX, mouseY, x, y, 20, 16);
        roundRect(ctx, x, y, 20, 16, 4, alpha(hov ? 0x30FFFFFF : 0x18FFFFFF, e));
        centeredText(ctx, label, x + 10, y + 5, textAlpha(hov ? TEXT : SUBTEXT, e), 0.65f, false);
        hit(x, y, 20, 16, a);
    }

    private void drawRightPanel(GuiGraphics ctx, float e) {
        if (e <= 0.01f) return;
        float w = Math.min(196, width * 0.32f), h = 132, x = width - w - 10 + (1 - e) * 24, y = height - h - 10;
        card(ctx, x, y, w, h, e);
        // Singleplayer | Multiplayer
        float sx = x + 6, sw = w - 12, half = sw / 2;
        roundRect(ctx, sx, y + 6, sw, 15, 5, alpha(0x20FFFFFF, e));
        roundRect(ctx, sx + (multi ? half : 0) + 1, y + 7, half - 2, 13, 4.5f, alpha(ACCENT_DARK, e));
        centeredText(ctx, "Singleplayer", sx + half / 2, y + 10.5f, textAlpha(multi ? SUBTEXT : TEXT, e), 0.85f, false);
        centeredText(ctx, "Multiplayer", sx + half * 1.5f, y + 10.5f, textAlpha(multi ? TEXT : SUBTEXT, e), 0.85f, false);
        hit(sx, y + 6, half, 15, b -> { multi = false; lastMulti = false; });
        hit(sx + half, y + 6, half, 15, b -> { multi = true; lastMulti = true; });
        if (multi) drawMulti(ctx, x, y, w, h, e);
        else drawSingle(ctx, x, y, w, h, e);
    }

    /** 2.42: the pushed tournament, above Singleplayer / Multiplayer (TournamentCard). */
    private void drawTournament(GuiGraphics ctx, float e) {
        TournamentFeed.Tournament t = TournamentFeed.current;
        if (t == null || e <= 0.01f) return;
        float w = Math.min(196, width * 0.32f), h = TournamentCard.height(t), x = width - w - 10 + (1 - e) * 24, y = height - 132 - 10 - 6 - h;
        glow(ctx, x, y, w, h, 8, alpha(TournamentCard.color(t), (t.started() ? 0.55f : t.ended() ? 0.12f : 0.28f) * e), t.started() ? 9 : 6);
        card(ctx, x, y, w, h, e);
        for (TournamentCard.Area a : TournamentCard.draw(ctx, t, x, y, w, e, mouseX, mouseY, since(), this::say, this::join)) {
            hit(a.x(), a.y(), a.w(), a.h(), b -> a.run().run());
            if (a.main()) tourHit = hits.get(hits.size() - 1);
        }
    }

    private Hit tourHit;

    /** dev (-Phometest): the JOIN NOW click. */
    public void devJoinTournament() {
        if (tourHit != null) tourHit.action().accept(0);
    }

    private void drawSingle(GuiGraphics ctx, float x, float y, float w, float h, float e) {
        List<LevelSummary> worlds = HomeData.worlds;
        float cy = y + 27;
        if (worlds.isEmpty()) {
            drawEmpty(ctx, x, cy, w, e, HomeData.worldsLoaded ? "No worlds yet" : "Loading worlds…", "Create one to start playing", 0);
            bigButton(ctx, x + 6, y + h - 46, w - 12, 22, "Create world", e, b -> CreateWorldScreen.openFresh(minecraft, this));
        } else {
            LevelSummary s = worlds.get(0);
            ResourceLocation icon = HomeData.worldIcon(s);
            float is = 40;
            if (icon != null) texture(ctx, icon, x + 6, cy, is, is, 0, 0, 64, 64, 64, 64, e);
            else roundRect(ctx, x + 6, cy, is, is, 4, alpha(0x30FFFFFF, e));
            text(ctx, clip(s.getLevelName(), w - is - 20, 1.1f), x + 12 + is, cy + 8, textAlpha(TEXT, e), 1.1f, true);
            String mode = s.isHardcore() ? "Hardcore" : cap(s.getGameMode().getName());
            text(ctx, mode + ", " + HomeData.played(s.getLastPlayed()), x + 12 + is, cy + 22, textAlpha(SUBTEXT, e), 0.75f, false);
            float bw = w - 12 - 46;
            bigButton(ctx, x + 6, y + h - 46, bw, 22, "Play", e, b -> leave(() -> minecraft.createWorldOpenFlows().openWorld(s.getLevelId(), () -> minecraft.setScreen(this))));
            button(ctx, x + 10 + bw, y + h - 46, 40, 22, "New", false, e, b -> CreateWorldScreen.openFresh(minecraft, this));
        }
        footer(ctx, x, y, w, h, e, worlds.size() + (worlds.size() == 1 ? " world" : " worlds"), "All worlds  →",
                b -> minecraft.setScreen(new SelectWorldScreen(this)));
    }

    private static String cap(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private void drawMulti(GuiGraphics ctx, float x, float y, float w, float h, float e) {
        List<ServerData> saved = HomeData.saved();
        float cy = y + 27;
        if (saved.isEmpty()) {
            drawEmpty(ctx, x, cy, w, e, "No servers yet", "Add one to start playing", 1);
            button(ctx, x + 52, cy + 26, 70, 12, "+ Add server", false, e, b -> openAdd());
        } else {
            ServerData s = saved.get(0);
            ServerData live = HomeData.pinged(s.ip);
            ResourceLocation icon = HomeData.serverIcon(live);
            float is = 40;
            if (icon != null) texture(ctx, icon, x + 6, cy, is, is, 0, 0, 64, 64, 64, 64, e);
            else roundRect(ctx, x + 6, cy, is, is, 4, alpha(0x30FFFFFF, e));
            text(ctx, clip(s.name, w - is - 20, 1.1f), x + 12 + is, cy + 8, textAlpha(TEXT, e), 1.1f, true);
            int on = HomeData.online(s.ip);
            text(ctx, on >= 0 ? String.format(Locale.US, "%,d online", on) : s.ip, x + 12 + is, cy + 22, textAlpha(on >= 0 ? ACCENT : SUBTEXT, e), 0.75f, false);
        }
        float bw = saved.isEmpty() ? w - 12 : w - 12 - 46;
        bigButton(ctx, x + 6, y + h - 46, bw, 22, saved.isEmpty() ? "Choose a server" : "Join", e, b -> {
            if (saved.isEmpty()) serversOpen = true;
            else join(saved.get(0));
        });
        if (!saved.isEmpty()) button(ctx, x + 10 + bw, y + h - 46, 40, 22, "More", false, e, b -> serversOpen = true);
        footer(ctx, x, y, w, h, e, saved.size() + " saved", "All servers  →", b -> openMultiplayer());
    }

    private void openMultiplayer() {
        minecraft.setScreen(minecraft.options.skipMultiplayerWarning ? new JoinMultiplayerScreen(this) : new SafetyScreen(this));
    }

    private void join(ServerData s) {
        ServerData d = new ServerData(s.name, s.ip, ServerData.Type.OTHER);
        leave(() -> ConnectScreen.startConnecting(this, minecraft, ServerAddress.parseString(d.ip), d, false, null));
    }

    private void drawEmpty(GuiGraphics ctx, float x, float cy, float w, float e, String title, String sub, int icon) {
        roundRect(ctx, x + 6, cy, 40, 40, 5, alpha(0x20FFFFFF, e));
        float ix = x + 26, iy = cy + 20;
        if (icon == 0) { // a little world: grass block
            roundRect(ctx, ix - 9, iy - 9, 18, 18, 3, alpha(0xFF6B4A2B, e));
            roundRect(ctx, ix - 9, iy - 9, 18, 6, 2, alpha(0xFF5DB04A, e));
        } else { // a globe
            roundOutline(ctx, ix - 9, iy - 9, 18, 18, 9, 1.4f, textAlpha(TEXT, e));
            roundRect(ctx, ix - 9, iy - 0.6f, 18, 1.2f, 0.6f, textAlpha(TEXT, e));
            roundOutline(ctx, ix - 4, iy - 9, 8, 18, 4, 1.2f, textAlpha(TEXT, e));
        }
        text(ctx, title, x + 52, cy + 6, textAlpha(TEXT, e), 1.1f, true);
        text(ctx, sub, x + 52, cy + 19, textAlpha(SUBTEXT, e), 0.75f, false);
    }

    private void footer(GuiGraphics ctx, float x, float y, float w, float h, float e, String left, String right, Consumer<Integer> a) {
        float fy = y + h - 17;
        ctx.fill((int) x + 6, (int) fy - 4, (int) (x + w - 6), (int) fy - 3, alpha(0x20FFFFFF, e));
        text(ctx, left, x + 8, fy + 2, textAlpha(SUBTEXT, e), 0.75f, false);
        float rw = width(right) * 0.75f;
        boolean hov = hovered(mouseX, mouseY, x + w - rw - 14, fy - 2, rw + 8, 12);
        roundRect(ctx, x + w - rw - 14, fy - 2, rw + 8, 12, 4, alpha(hov ? 0x30FFFFFF : 0x18FFFFFF, e));
        text(ctx, right, x + w - rw - 10, fy + 2, textAlpha(TEXT, e), 0.75f, false);
        hit(x + w - rw - 14, fy - 2, rw + 8, 12, a);
    }

    // ---- the "Choose a server" list
    private void drawServers(GuiGraphics ctx, float a) {
        ctx.fill(0, 0, width, height, alpha(0xFF000000, 0.55f * a));
        float w = Math.min(320, width - 40), h = Math.min(250, height - 50), x = width / 2f - w / 2, y = height / 2f - h / 2 + (1 - a) * 12;
        hit(0, 0, width, height, b -> serversOpen = false);
        card(ctx, x, y, w, h, a);
        hit(x, y, w, h, b -> {});
        text(ctx, "Choose a server", x + 10, y + 9, textAlpha(TEXT, a), 1.2f, true);
        text(ctx, "Big public servers, live player counts", x + 10, y + 22, textAlpha(SUBTEXT, a), 0.75f, false);
        iconButton(ctx, x + w - 20, y + 7, 12, 4, a, b -> serversOpen = false);
        float ry = y + 36, rh = 26;
        int rows = (int) ((h - 60) / rh);
        for (int i = 0; i < Math.min(rows, HomeData.POPULAR.length); i++) {
            HomeData.Popular p = HomeData.POPULAR[i];
            ServerData live = HomeData.pinged(p.ip());
            boolean hov = hovered(mouseX, mouseY, x + 6, ry, w - 12, rh - 2);
            roundRect(ctx, x + 6, ry, w - 12, rh - 2, 5, alpha(hov ? 0x26FFFFFF : 0x12FFFFFF, a));
            ResourceLocation icon = HomeData.serverIcon(live);
            if (icon != null) texture(ctx, icon, x + 9, ry + 2, rh - 6, rh - 6, 0, 0, 64, 64, 64, 64, a);
            else roundRect(ctx, x + 9, ry + 2, rh - 6, rh - 6, 3, alpha(0x30FFFFFF, a));
            text(ctx, p.name(), x + 14 + rh - 6, ry + 4, textAlpha(TEXT, a), 0.9f, false);
            text(ctx, p.tag(), x + 14 + rh - 6, ry + 14, textAlpha(SUBTEXT, a), 0.65f, false);
            int on = HomeData.online(p.ip());
            String c = on >= 0 ? String.format(Locale.US, "%,d", on) : live != null && live.ping < 0 ? "offline" : "…";
            float cw = width(c) * 0.85f;
            text(ctx, c, x + w - 86 - cw, ry + 8, textAlpha(on >= 0 ? ACCENT : SUBTEXT, a), 0.85f, false);
            button(ctx, x + w - 78, ry + 5, 34, 13, "Join", true, a, b -> join(new ServerData(p.name(), p.ip(), ServerData.Type.OTHER)));
            button(ctx, x + w - 40, ry + 5, 30, 13, "Save", false, a, b -> {
                HomeData.addServer(p.name(), p.ip());
                say(p.name() + " added to your servers");
            });
            ry += rh;
        }
        button(ctx, x + 6, y + h - 20, 110, 14, "+ Add your own server", false, a, b -> { serversOpen = false; openAdd(); });
    }

    // ---- 2.38 Add server: name and address on the left, the live server on the right while you type
    private void openAdd() {
        addOpen = true;
        addName = "";
        addIp = "";
        addFocus = 1;
    }

    private void saveAdd() {
        if (addIp.isBlank()) return;
        if (HomeData.addOwn(addName, addIp)) say((addName.isBlank() ? addIp.trim() : addName.trim()) + " added to your servers");
        else say("That server is already in your list");
        addOpen = false;
    }

    private void field(GuiGraphics ctx, float x, float y, float w, String label, String value, String hint, int idx, float a) {
        text(ctx, label, x, y, textAlpha(TEXT, a), 0.75f, false);
        float fy = y + 10, fh = 17;
        boolean focus = addFocus == idx;
        roundRect(ctx, x, fy, w, fh, 4, alpha(0x40000000, a));
        roundOutline(ctx, x, fy, w, fh, 4, 1, focus ? textAlpha(ACCENT, a) : alpha(0x26FFFFFF, a));
        String shown = value;
        while (shown.length() > 0 && width(shown) * 0.85f > w - 12) shown = shown.substring(1);
        if (value.isEmpty()) text(ctx, hint, x + 6, fy + 5, textAlpha(SUBTEXT, a * 0.7f), 0.85f, false);
        else text(ctx, shown, x + 6, fy + 5, textAlpha(TEXT, a), 0.85f, false);
        if (focus && (System.currentTimeMillis() / 500) % 2 == 0)
            ctx.fill((int) (x + 7 + width(shown) * 0.85f), (int) fy + 4, (int) (x + 8 + width(shown) * 0.85f), (int) (fy + fh - 4), textAlpha(TEXT, a));
        hit(x, fy, w, fh, b -> addFocus = idx);
    }

    private void drawAdd(GuiGraphics ctx, float a) {
        ctx.fill(0, 0, width, height, alpha(0xFF000000, 0.55f * a));
        float w = Math.min(430, width - 30), h = Math.min(210, height - 40), x = width / 2f - w / 2, y = height / 2f - h / 2 + (1 - a) * 12;
        hit(0, 0, width, height, b -> addOpen = false);
        card(ctx, x, y, w, h, a);
        hit(x, y, w, h, b -> {});
        text(ctx, "Add server", x + 12, y + 11, textAlpha(TEXT, a), 1.2f, true);
        iconButton(ctx, x + w - 20, y + 9, 12, 4, a, b -> addOpen = false);
        float lw = w * 0.5f - 18;
        field(ctx, x + 12, y + 32, lw, "Server name", addName, "Minecraft Server", 0, a);
        field(ctx, x + 12, y + 66, lw, "Server address", addIp, "play.example.net", 1, a);
        text(ctx, "Tab switches the field, Enter saves.", x + 12, y + 100, textAlpha(SUBTEXT, a), 0.65f, false);

        // the server card
        float cx = x + w * 0.5f + 2, cy = y + 30, cw = w * 0.5f - 14, chh = h - 70;
        roundRect(ctx, cx, cy, cw, chh, 6, alpha(0xFF141A17, a));
        ctx.fillGradient((int) cx + 1, (int) cy + 1, (int) (cx + cw - 1), (int) (cy + chh * 0.45f), alpha(0x5536C46B, a), alpha(0x0036C46B, a));
        roundOutline(ctx, cx, cy, cw, chh, 6, 1, alpha(0x26FFFFFF, a));
        ServerData d = HomeData.preview(addIp);
        HomeData.Look look = HomeData.look(d);
        String badge = switch (look) {
            case ONLINE -> "ONLINE";
            case OUTDATED -> "OTHER VERSION";
            case OFFLINE -> "OFFLINE";
            case PINGING -> "CHECKING…";
            default -> "";
        };
        if (!badge.isEmpty()) {
            int bc = look == HomeData.Look.ONLINE ? ACCENT : look == HomeData.Look.OFFLINE ? 0xFFFF5C5C : look == HomeData.Look.OUTDATED ? 0xFFFFB84D : SUBTEXT;
            float bw = width(badge) * 0.6f + 10;
            roundRect(ctx, cx + cw - bw - 6, cy + 6, bw, 11, 5.5f, alpha(0xC0000000, a));
            roundOutline(ctx, cx + cw - bw - 6, cy + 6, bw, 11, 5.5f, 1, textAlpha(bc, a));
            text(ctx, badge, cx + cw - bw - 1, cy + 9, textAlpha(bc, a), 0.6f, false);
        }
        float is = 32, iy = cy + 24;
        ResourceLocation icon = HomeData.serverIcon(d != null && d.getIconBytes() != null ? d : null);
        if (icon != null) texture(ctx, icon, cx + 8, iy, is, is, 0, 0, 64, 64, 64, 64, a);
        else {
            roundRect(ctx, cx + 8, iy, is, is, 5, alpha(0x30FFFFFF, a));
            centeredText(ctx, "?", cx + 8 + is / 2, iy + is / 2 - 6, textAlpha(SUBTEXT, a), 1.4f, false);
        }
        String name = addName.isBlank() ? "Minecraft Server" : addName.trim();
        text(ctx, clip(name, cw - 16, 1.05f), cx + 8, iy + is + 6, textAlpha(TEXT, a), 1.05f, true);
        float ty = iy + is + 20;
        if (d == null) {
            String hint = addIp.isBlank() ? "Type an address to see the server here" : "…";
            for (String l : wrap(hint, cw - 16, 0.7f)) {
                text(ctx, l, cx + 8, ty, textAlpha(SUBTEXT, a), 0.7f, false);
                ty += 9;
            }
        } else if (look == HomeData.Look.OFFLINE) {
            text(ctx, "Can't reach this server right now", cx + 8, ty, textAlpha(0xFFFF8A8A, a), 0.7f, false);
        } else if (look == HomeData.Look.PINGING) {
            text(ctx, "Asking the server…", cx + 8, ty, textAlpha(SUBTEXT, a), 0.7f, false);
        } else {
            // players · ping · version, then the server's own message of the day in its colours
            String players = d.players == null ? "?" : String.format(Locale.US, "%,d online", d.players.online());
            String ver = d.version == null ? "" : " · " + d.version.getString();
            String line = players + " · " + (d.ping >= 0 ? d.ping + " ms" : "? ms") + ver;
            text(ctx, clip(line, cw - 16, 0.7f), cx + 8, ty, textAlpha(SUBTEXT, a), 0.7f, false);
            ty += 11;
            if (d.motd != null) {
                var pose = ctx.pose();
                pose.pushPose();
                pose.translate(cx + 8, ty, 0);
                pose.scale(0.75f, 0.75f, 1);
                int ly = 0;
                for (var seq : minecraft.font.split(d.motd, (int) ((cw - 16) / 0.75f))) {
                    if (ly > 20) break;
                    ctx.drawString(minecraft.font, seq, 0, ly, textAlpha(0xFFFFFFFF, a), true);
                    ly += 10;
                }
                pose.popPose();
            }
        }
        button(ctx, x + w - 128, y + h - 28, 54, 18, "Cancel", false, a, b -> addOpen = false);
        button(ctx, x + w - 68, y + h - 28, 56, 18, "Save", true, a, b -> saveAdd());
    }

    // ---- gear: the menu style and the vanilla screens
    private void drawGear(GuiGraphics ctx, float a) {
        float w = 196, x = width - w - 10, y = 30 + (1 - a) * 6;
        String[] styles = {"Slime Client", "Legacy", "Vanilla"};
        String[] names = {"Slime Client", "Slime Client Legacy", "Vanilla"};
        int cols = 4, cells = HomeScenes.ALL.length + 2, rows = (cells + cols - 1) / cols;
        float cw = (w - 8 - (cols - 1) * 3) / cols, ch = cw * 9 / 16;
        float h = 22 + styles.length * 16 + 8 + 14 + rows * (ch + 10) + 6 + 3 * 16 + 6;
        hit(0, 0, width, height, b -> gearOpen = false);
        card(ctx, x, y, w, h, a);
        hit(x, y, w, h, b -> {});
        text(ctx, "Main menu style", x + 8, y + 8, textAlpha(SUBTEXT, a), 0.75f, false);
        float ry = y + 20;
        String cur = HomeSettings.style();
        for (int i = 0; i < styles.length; i++) {
            String s = styles[i];
            boolean on = s.equals(cur);
            boolean hov = hovered(mouseX, mouseY, x + 4, ry, w - 8, 15);
            if (hov || on) roundRect(ctx, x + 4, ry, w - 8, 15, 4, alpha(on ? 0x30FFFFFF : 0x18FFFFFF, a));
            roundOutline(ctx, x + 10, ry + 4, 7, 7, 3.5f, 1, textAlpha(on ? ACCENT : SUBTEXT, a));
            if (on) roundRect(ctx, x + 12, ry + 6, 3, 3, 1.5f, alpha(ACCENT, a));
            text(ctx, names[i], x + 22, ry + 4, textAlpha(TEXT, a), 0.85f, false);
            hit(x + 4, ry, w - 8, 15, b -> {
                HomeSettings.useStyle(s);
                gearOpen = false;
                if (!s.equals("Slime Client")) minecraft.setScreen(new net.minecraft.client.gui.screens.TitleScreen());
            });
            ry += 16;
        }
        ry += 4;
        ctx.fill((int) x + 6, (int) ry, (int) (x + w - 6), (int) ry + 1, alpha(0x20FFFFFF, a));
        ry += 4;
        // 2.38: the background – real Minecraft places, Random, or the animated ones of Slime Menu
        text(ctx, "Background", x + 8, ry + 1, textAlpha(SUBTEXT, a), 0.75f, false);
        ry += 12;
        String chosen = HomeSettings.scene();
        for (int i = 0; i < cells; i++) {
            float cx = x + 4 + (i % cols) * (cw + 3), cy = ry + (i / cols) * (ch + 10);
            String id = i == 0 ? HomeScenes.RANDOM : i == cells - 1 ? "animated" : HomeScenes.ALL[i - 1].id();
            String label = i == 0 ? "Random" : i == cells - 1 ? "Animated" : HomeScenes.ALL[i - 1].name();
            boolean on = id.equals(chosen), hov = hovered(mouseX, mouseY, cx, cy, cw, ch + 9);
            roundRect(ctx, cx, cy, cw, ch, 3, alpha(0xFF0E1411, a));
            if (i > 0 && i < cells - 1) HomeScenes.thumb(ctx, id, cx, cy, cw, ch, a);
            else text(ctx, i == 0 ? "?" : "~", cx + cw / 2 - 3, cy + ch / 2 - 5, textAlpha(ACCENT, a), 1.2f, false);
            if (on || hov) roundOutline(ctx, cx - 0.5f, cy - 0.5f, cw + 1, ch + 1, 3.5f, 1, textAlpha(on ? ACCENT : 0x90FFFFFF, a));
            String l = label;
            while (l.length() > 3 && minecraft.font.width(l) * 0.55f > cw) l = l.substring(0, l.length() - 2) + ".";
            text(ctx, l, cx + 1, cy + ch + 2, textAlpha(on ? ACCENT : SUBTEXT, a), 0.55f, false);
            hit(cx, cy, cw, ch + 9, b -> HomeSettings.useScene(id));
        }
        ry += rows * (ch + 10) + 2;
        ctx.fill((int) x + 6, (int) ry, (int) (x + w - 6), (int) ry + 1, alpha(0x20FFFFFF, a));
        ry += 4;
        String[] more = {"Animated backgrounds", "Modules  (Right Shift)", "Minecraft options"};
        for (int i = 0; i < more.length; i++) {
            boolean hov = hovered(mouseX, mouseY, x + 4, ry, w - 8, 15);
            if (hov) roundRect(ctx, x + 4, ry, w - 8, 15, 4, alpha(0x18FFFFFF, a));
            text(ctx, more[i], x + 10, ry + 4, textAlpha(TEXT, a), 0.85f, false);
            final int idx = i;
            hit(x + 4, ry, w - 8, 15, b -> {
                gearOpen = false;
                if (idx == 0) minecraft.setScreen(new MenuStyleScreen(this));
                else if (idx == 1) minecraft.setScreen(new ClickGuiScreen());
                else minecraft.setScreen(new OptionsScreen(this, minecraft.options));
            });
            ry += 16;
        }
    }

    // ---- Wardrobe: what you wear on the left, outfits / emote wheel / shop on the right
    private void drawWardrobe(GuiGraphics ctx, float a) {
        float lw = Math.min(150, width * 0.24f), x = 10 - (1 - a) * 30, y = 32, h = height - y - 12;
        card(ctx, x, y, lw, h, a);
        text(ctx, "Equipped", x + 8, y + 8, textAlpha(TEXT, a), 1, false);
        if (picking != null) {
            drawPicker(ctx, x, y, lw, h, a);
        } else {
            float ry = y + 24;
            for (Cosmetics.Type t : Cosmetics.Type.values()) {
                String id = Cosmetics.selected(t);
                Cosmetics.Entry e = id == null ? null : t.find(id);
                boolean hov = hovered(mouseX, mouseY, x + 4, ry, lw - 8, 20);
                if (hov) roundRect(ctx, x + 4, ry, lw - 8, 20, 4, alpha(0x18FFFFFF, a));
                text(ctx, t.label, x + 10, ry + 3, textAlpha(TEXT, a), 0.85f, false);
                text(ctx, e != null && e.owned() ? e.name() : "Empty", x + 10, ry + 12, textAlpha(e != null ? ACCENT : SUBTEXT, a), 0.65f, false);
                text(ctx, "+", x + lw - 14, ry + 6, textAlpha(SUBTEXT, a), 1, false);
                hit(x + 4, ry, lw - 8, 20, b -> picking = t);
                ry += 21;
                if (ry > y + h - 24) break;
            }
            button(ctx, x + 6, y + h - 20, lw - 12, 14, "Nametag & colours", false, a, b -> minecraft.setScreen(ClickGuiScreen.at("Nametag")));
        }
        float rw = Math.min(170, width * 0.27f), rx = width - rw - 10 + (1 - a) * 30;
        card(ctx, rx, y, rw, h, a);
        text(ctx, "Wardrobe", rx + 8, y + 8, textAlpha(TEXT, a), 1, false);
        // outfit row: ← Outfit #n → + Save this look
        List<HomeData.Outfit> outs = HomeData.outfits();
        float oy = y + 22;
        int idx = Math.max(0, Math.min(HomeData.outfitIndex, outs.size() - 1));
        String oname = outs.isEmpty() ? "No outfits" : outs.get(idx).name();
        button(ctx, rx + 6, oy, 14, 14, "<", false, a, b -> {
            if (!outs.isEmpty()) {
                HomeData.outfitIndex = (idx - 1 + outs.size()) % outs.size();
                HomeData.wear(outs.get(HomeData.outfitIndex));
                me.nod();
            }
        });
        roundRect(ctx, rx + 22, oy, rw - 92, 14, 4, alpha(0x18FFFFFF, a));
        centeredText(ctx, clip(oname, rw - 96, 0.75f), rx + 22 + (rw - 92) / 2, oy + 4, textAlpha(TEXT, a), 0.75f, false);
        button(ctx, rx + rw - 68, oy, 14, 14, ">", false, a, b -> {
            if (!outs.isEmpty()) {
                HomeData.outfitIndex = (idx + 1) % outs.size();
                HomeData.wear(outs.get(HomeData.outfitIndex));
                me.nod();
            }
        });
        button(ctx, rx + rw - 52, oy, 46, 14, "Save look", true, a, b -> {
            HomeData.saveOutfit();
            say("Outfit saved");
        });
        float ry = oy + 22;
        String[] rows = {"Skins", "Emote wheel", "All cosmetics"};
        for (int i = 0; i < rows.length; i++) {
            boolean hov = hovered(mouseX, mouseY, rx + 4, ry, rw - 8, 16);
            if (hov) roundRect(ctx, rx + 4, ry, rw - 8, 16, 4, alpha(0x18FFFFFF, a));
            text(ctx, rows[i], rx + 10, ry + 4.5f, textAlpha(TEXT, a), 0.85f, false);
            text(ctx, "›", rx + rw - 14, ry + 4, textAlpha(SUBTEXT, a), 1, false);
            final int k = i;
            hit(rx + 4, ry, rw - 8, 16, b -> {
                if (k == 0) minecraft.setScreen(new net.slimeclient.gui.SkinScreen(this));
                else if (k == 1) minecraft.setScreen(ClickGuiScreen.at("Emotes"));
                else minecraft.setScreen(ClickGuiScreen.at("Wardrobe"));
            });
            ry += 17;
        }
        ry += 6;
        text(ctx, "MARKETPLACE", rx + 8, ry, textAlpha(SUBTEXT, a), 0.6f, false);
        text(ctx, "Not in your collection yet", rx + 8, ry + 8, textAlpha(TEXT, a), 0.8f, false);
        ry += 20;
        for (Cosmetics.Entry e : HomeData.notOwnedInShop(2)) {
            if (ry + 30 > y + h - 22) break;
            boolean hov = hovered(mouseX, mouseY, rx + 6, ry, rw - 12, 28);
            roundRect(ctx, rx + 6, ry, rw - 12, 28, 5, alpha(hov ? 0x26FFFFFF : 0x12FFFFFF, a));
            ClickGuiScreen.drawPreview(ctx, e, rx + 8, ry + 2, 30, 24, a);
            text(ctx, clip(e.name(), rw - 60, 0.85f), rx + 42, ry + 6, textAlpha(TEXT, a), 0.85f, false);
            text(ctx, e.type().label + "  •  " + String.format(Locale.US, "%,d SP", e.price()), rx + 42, ry + 16, textAlpha(Cosmetics.rarityColor(e.rarity()), a), 0.65f, false);
            hit(rx + 6, ry, rw - 12, 28, b -> minecraft.setScreen(ClickGuiScreen.at("Item Shop")));
            ry += 31;
        }
        bigButton(ctx, rx + 6, y + h - 26, rw - 12, 20, "Open Marketplace", a, b -> minecraft.setScreen(ClickGuiScreen.at("Item Shop")));
        centeredText(ctx, "Drag to turn your skin around.", width / 2f, height - 14, textAlpha(SUBTEXT, a * 0.7f), 0.7f, false);
        // back to Play
        button(ctx, x + lw + 8, y, 44, 14, "← Back", false, a, b -> setTab(Tab.PLAY));
    }

    private void drawPicker(GuiGraphics ctx, float x, float y, float w, float h, float a) {
        Cosmetics.Type t = picking;
        button(ctx, x + w - 46, y + 5, 40, 13, "← Back", false, a, b -> picking = null);
        text(ctx, t.label, x + 8, y + 22, textAlpha(SUBTEXT, a), 0.75f, false);
        List<Cosmetics.Entry> owned = new ArrayList<>();
        for (Cosmetics.Entry e : t.shown()) if (e.owned()) owned.add(e);
        float cw = (w - 16) / 3f, ch = 34, gx = x + 6, gy = y + 32;
        String sel = Cosmetics.selected(t);
        // "none" first
        List<Cosmetics.Entry> cells = new ArrayList<>();
        cells.add(null);
        cells.addAll(owned);
        for (int i = 0; i < cells.size(); i++) {
            float cx = gx + (i % 3) * (cw + 2), cy = gy + (i / 3) * (ch + 2);
            if (cy + ch > y + h - 6) break;
            Cosmetics.Entry e = cells.get(i);
            boolean on = e == null ? sel == null || sel.isEmpty() : e.id().equals(sel);
            boolean hov = hovered(mouseX, mouseY, cx, cy, cw, ch);
            roundRect(ctx, cx, cy, cw, ch, 4, alpha(on ? 0x30FFFFFF : hov ? 0x22FFFFFF : 0x12FFFFFF, a));
            if (on) roundOutline(ctx, cx, cy, cw, ch, 4, 1, alpha(ACCENT, a));
            if (e == null) centeredText(ctx, "None", cx + cw / 2, cy + ch / 2 - 3, textAlpha(SUBTEXT, a), 0.75f, false);
            else ClickGuiScreen.drawPreview(ctx, e, cx + 1, cy + 2, cw - 2, ch - 4, a);
            hit(cx, cy, cw, ch, b -> {
                Cosmetics.select(t, e == null ? null : e.id());
                Cosmetics.save();
                me.nod();
            });
        }
        if (owned.isEmpty()) {
            centeredText(ctx, "You don't own any yet", x + w / 2, gy + ch + 14, textAlpha(SUBTEXT, a), 0.75f, false);
            button(ctx, x + 10, gy + ch + 26, w - 20, 14, "Open Marketplace", true, a, b -> minecraft.setScreen(ClickGuiScreen.at("Item Shop")));
        }
    }

    private void setTab(Tab t) {
        if (tab == t) return;
        tab = t;
        lastTab = t == Tab.WARDROBE ? 1 : 0;
        picking = null;
        me.nod();
        UiSound.play(UiSound.Kind.CLICK);
    }

    // ---- shared widgets
    private void card(GuiGraphics ctx, float x, float y, float w, float h, float a) {
        panels.add(new float[]{x, y, w, h});
        roundRect(ctx, x, y, w, h, 8, alpha(CARD, a));
        roundOutline(ctx, x, y, w, h, 8, 1, alpha(CARD_LINE, a));
    }

    private void button(GuiGraphics ctx, float x, float y, float w, float h, String label, boolean primary, float a, Consumer<Integer> act) {
        boolean hov = hovered(mouseX, mouseY, x, y, w, h);
        int bg = primary ? (hov ? lerpColor(ACCENT_DARK, ACCENT, 0.3f) : ACCENT_DARK) : (hov ? 0x34FFFFFF : 0x1CFFFFFF);
        roundRect(ctx, x, y, w, h, Math.min(5, h / 2), alpha(bg, a));
        if (!primary) roundOutline(ctx, x, y, w, h, Math.min(5, h / 2), 1, alpha(0x22FFFFFF, a));
        float sc = h < 14 ? 0.7f : 0.8f;
        centeredText(ctx, label, x + w / 2, y + h / 2 - 3.5f * sc, textAlpha(TEXT, a), sc, false);
        hit(x, y, w, h, act);
    }

    private void bigButton(GuiGraphics ctx, float x, float y, float w, float h, String label, float a, Consumer<Integer> act) {
        boolean hov = hovered(mouseX, mouseY, x, y, w, h);
        if (hov) glow(ctx, x, y, w, h, 6, alpha(ACCENT, 0.5f * a), 5);
        roundRect(ctx, x, y, w, h, 6, alpha(hov ? lerpColor(ACCENT_DARK, ACCENT, 0.35f) : ACCENT_DARK, a));
        roundRect(ctx, x + 6, y + 0.5f, w - 12, 0.75f, 0.4f, alpha(0x50FFFFFF, a));
        centeredText(ctx, label, x + w / 2, y + h / 2 - 5, textAlpha(0xFFFFFFFF, a), 1.3f, true);
        hit(x, y, w, h, act);
    }

    // ------------------------------------------------------------------ input
    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        return slime$mouseClicked(new MouseButtonEvent(mouseX, mouseY, button), false);
    }

    private boolean slime$mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x(), my = event.y();
        if (leaveAt >= 0) return true;
        if (event.button() == 0 && tab == Tab.WARDROBE) {
            float size = skinSize(), cx = skinCx(), foot = skinFoot();
            if (hovered(mx, my, cx - size * 0.6f, foot - size * 2, size * 1.2f, size * 2)) {
                draggingSkin = true;
                dragStartX = mx;
                return true;
            }
        }
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (hovered(mx, my, h.x(), h.y(), h.w(), h.h())) {
                int before = UiSound.played;
                h.action().accept(event.button());
                if (UiSound.played == before) UiSound.play(UiSound.Kind.CLICK);
                return true;
            }
        }
        return super.mouseClicked(event.x(), event.y(), event.button());
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        return slime$mouseDragged(new MouseButtonEvent(mouseX, mouseY, button), dx, dy);
    }

    private boolean slime$mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (draggingSkin) {
            wardrobeYaw += (float) dx * 2.5f;
            return true;
        }
        if (pressSkin) {
            mouseX = event.x();
            mouseY = event.y();
            if (!movedSkin && Math.hypot(event.x() - pressX, event.y() - pressY) > 4) {
                movedSkin = true;
                me.grab(pressX, pressY);
            }
            if (movedSkin) me.drag(event.x(), event.y());
            return true;
        }
        return super.mouseDragged(event.x(), event.y(), event.button(), dx, dy);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        return slime$mouseReleased(new MouseButtonEvent(mouseX, mouseY, button));
    }

    private boolean slime$mouseReleased(MouseButtonEvent event) {
        draggingSkin = false;
        if (pressSkin && event.button() == 0) {
            pressSkin = false;
            if (movedSkin) me.release();
            else setTab(Tab.WARDROBE);
            movedSkin = false;
            return true;
        }
        return super.mouseReleased(event.x(), event.y(), event.button());
    }

    @Override
    public boolean keyPressed(int key, int scancode, int modifiers) {
        return slime$keyPressed(new KeyEvent(key, scancode, modifiers));
    }

    private boolean slime$keyPressed(KeyEvent event) {
        int key = event.key();
        // Right Shift: the module menu, like in game (not while typing a server)
        if (key == InputConstants.KEY_RSHIFT && !addOpen) {
            minecraft.setScreen(new ClickGuiScreen());
            return true;
        }
        if (addOpen) {
            if (key == InputConstants.KEY_ESCAPE) addOpen = false;
            else if (key == InputConstants.KEY_TAB) addFocus = 1 - addFocus;
            else if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) saveAdd();
            else if (key == InputConstants.KEY_BACKSPACE) {
                String v = addFocus == 0 ? addName : addIp;
                if (!v.isEmpty()) v = Screen.hasControlDown() ? "" : v.substring(0, v.length() - 1);
                if (addFocus == 0) addName = v; else addIp = v;
            } else if (Screen.isPaste(event.key())) {
                String p = minecraft.keyboardHandler.getClipboard().replaceAll("[\\r\\n\\t]", "").trim();
                if (addFocus == 0) addName = (addName + p).substring(0, Math.min(40, addName.length() + p.length()));
                else addIp = (addIp + p.replace(" ", "")).substring(0, Math.min(80, addIp.length() + p.replace(" ", "").length()));
            }
            return true;
        }
        if (key == InputConstants.KEY_ESCAPE) {
            if (serversOpen) serversOpen = false;
            else if (gearOpen) gearOpen = false;
            else if (picking != null) picking = null;
            else if (tab != Tab.PLAY) setTab(Tab.PLAY);
            return true;
        }
        return super.keyPressed(event.key(), event.scancode(), event.modifiers());
    }

    @Override
    public boolean charTyped(char chr, int modifiers) {
        return slime$charTyped(new net.slimeclient.compat.InputEvents.CharacterEvent(chr, modifiers));
    }

    private boolean slime$charTyped(net.slimeclient.compat.InputEvents.CharacterEvent event) {
        if (!addOpen || !net.minecraft.util.StringUtil.isAllowedChatCharacter((char) event.codepoint())) return super.charTyped((char) event.codepoint(), event.modifiers());
        String c = Character.toString(event.codepoint());
        if (addFocus == 0) {
            if (addName.length() < 40) addName += c;
        } else if (!c.isBlank() && addIp.length() < 80) addIp += c;
        return true;
    }
}
