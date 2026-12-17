package net.slimeclient.gui;

import net.slimeclient.compat.InputEvents.CharacterEvent;
import net.slimeclient.compat.InputEvents.KeyEvent;
import net.slimeclient.compat.InputEvents.MouseButtonEvent;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.slimeclient.SlimeClient;
import net.slimeclient.config.ConfigManager;
import net.slimeclient.cosmetic.Cosmetics;
import net.slimeclient.cosmetic.NametagRenderer;
import net.slimeclient.cosmetic.NametagStyle;
import net.slimeclient.module.Module;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.module.setting.Setting;
import net.slimeclient.net.SlimeNet;
import net.slimeclient.util.Anim;
import net.slimeclient.util.Render2D;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;

import static net.slimeclient.util.Render2D.*;

/** The Right Shift menu: module browser, module settings and the cosmetics wardrobe. */
public class ClickGuiScreen extends Screen {
    private enum Page { MODULES, COSMETICS, NAMETAG, SKINS, FRIENDS, SKIES, EMOTES, PACKS, GAMES, SHOP, REWARDS, PARTY, CLAN, WAYPOINTS, PRESETS, WIRE, MORE, CHANGELOG }

    private record SideItem(String label, Module.Category category, Page page) {}

    private record Hit(float x, float y, float w, float h, float cx1, float cy1, float cx2, float cy2, IntConsumer action) {
        boolean contains(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h && mx >= cx1 && mx < cx2 && my >= cy1 && my < cy2;
        }
    }

    private static final SideItem[] SIDE = {
            new SideItem("Modules", null, Page.MODULES),
            new SideItem("Skies", null, Page.SKIES),
            new SideItem("Wardrobe", null, Page.COSMETICS),
            new SideItem("Nametag", null, Page.NAMETAG),
            new SideItem("Emotes", null, Page.EMOTES),
            new SideItem("Item Shop", null, Page.SHOP),
            new SideItem("Friends", null, Page.FRIENDS),
            new SideItem("More", null, Page.MORE),
    };
    private static final ResourceLocation ICON = ResourceLocation.fromNamespaceAndPath(SlimeClient.MOD_ID, "icon.png");
    // panel colours: derived from the Client Theme's background colour (VisualModules.Theme.apply)
    public static int PANEL = 0xF50C100E, SIDEBAR = 0xFF090C0A, CARD = 0xFF141A16, CARD_HOVER = 0xFF1A221D, LINE = 0xFF1E2621;
    private static final float SIDE_W = 116;
    private static int lastSide = 0;
    /** sidebar groups: a small header above the entry at that index */
    private static final int[] GROUP_AT = {0, 2, 6};
    private static final String[] GROUP_NAME = {"CLIENT", "COSMETICS", "OTHER"};
    /** the Modules page filters by category with chips instead of one sidebar entry per category */
    private static final Module.Category[] CATS = {null, Module.Category.HUD, Module.Category.RENDER, Module.Category.PLAYER};
    private static final String[] CAT_NAME = {"All", "HUD", "Render", "Player"};
    private static int modCat = 0;
    /** the More page: everything that opens a screen of its own */
    private static final Page[] MORE_PAGES = net.slimeclient.platform.Platform.isFabric()
            ? new Page[]{Page.CHANGELOG, Page.GAMES, Page.PARTY, Page.CLAN, Page.REWARDS, Page.SKINS, Page.PACKS, Page.WAYPOINTS, Page.PRESETS, Page.WIRE} : new Page[]{Page.CHANGELOG, Page.GAMES, Page.PARTY, Page.CLAN, Page.REWARDS, Page.SKINS, Page.PACKS, Page.WAYPOINTS, Page.PRESETS};
    private static final String[][] MORE_TEXT = {
            {"What's new", "The latest changes, simply explained"},
            {"Minigames", "Play mini games with your friends"}, {"Party", "Team up and play together"}, {"Clan", "Clan chat and Clan Wars"},
            {"Rewards", "Your pass, goals and rewards"}, {"Skins", "Change and manage your skin"},
            {"Pack Mixer", "Mix your own resource pack"}, {"Waypoints", "Mark places and find them again"},
            {"Module Presets", "PvP, Skyblock, chill – or your own"},
            {"SlimeWire", "Add mods while you play"}};
    private final Anim[] moreHover = {new Anim(0, 18), new Anim(0, 18), new Anim(0, 18), new Anim(0, 18), new Anim(0, 18), new Anim(0, 18), new Anim(0, 18), new Anim(0, 18), new Anim(0, 18), new Anim(0, 18), new Anim(0, 18)};
    private static final java.util.Map<String, String> FIT = new java.util.HashMap<>();
    /** the More page shows the changelog */
    private boolean changelog;

    private final Anim open = new Anim(0, 9);
    private final Anim sideSel = new Anim(0, 16);
    private final Anim settingsAnim = new Anim(0, 13);
    private final Anim scroll = new Anim(0, 16);
    private final Anim tabAnim = new Anim(0, 16);
    private final Anim searchAnim = new Anim(0, 16);
    private final Anim editHover = new Anim(0, 18);
    private final Anim backHover = new Anim(0, 18);
    private final Anim[] sideHover = new Anim[SIDE.length];
    private final Anim elytraAnim = new Anim(Cosmetics.capeOnElytra ? 1 : 0, 14);
    private final Anim shieldBackAnim = new Anim(Cosmetics.shieldBothSides ? 1 : 0, 14);
    private final Anim petSideAnim = new Anim(Cosmetics.companionLeft ? 1 : 0, 14);
    private final Anim wingSizeAnim = new Anim(Cosmetics.wingsSmall ? 1 : 0, 14);
    private final Anim capriAnim = new Anim(Cosmetics.capriTalks ? 1 : 0, 14);
    private final Anim noneHover = new Anim(0, 18);
    private final Anim[] skyHover = new Anim[net.slimeclient.module.impl.SkyModule.SKIES.length];
    private final Anim[] emoteHover = new Anim[net.slimeclient.emote.Emote.values().length];
    private String hoverKey;
    private double lastTick;
    private final List<Hit> hits = new ArrayList<>();

    private boolean closing, hitsEnabled = true;
    private int side = lastSide;
    private String search = "";
    private boolean searchFocused;
    private float scrollTarget, maxScroll;
    private Module settingsModule, shownSettingsModule;
    private Setting.Slidable dragging;
    private float dragX, dragW;
    private Cosmetics.Type tab = Cosmetics.Type.CAPE;
    private boolean draggingPreview;
    // shop / purchase dialog
    private final Anim modalAnim = new Anim(0, 12);
    private final Anim[] modalHover = {new Anim(0, 18), new Anim(0, 18)};
    private Cosmetics.Entry buying, shownBuying;
    private boolean buyingPlus, shownPlus, purchasing;
    private net.slimeclient.emote.Emote buyingEmote, shownEmote;
    private String notice;
    private boolean noticeError;
    private long noticeAt;
    private double lastClickX, lastClickY;
    private final Anim settingsScroll = new Anim(0, 16);
    private float settingsTarget, settingsMax;
    private static final int GOLD = 0xFFFFC94D;
    private float previewYaw = 155;
    private long lastPreviewDrag;
    private float alpha = 1, scale = 1;
    private float px, py, pw, ph, mx, mw;

    /** 2.38: opens the Slime menu on a sidebar page by its label ("Wardrobe", "Item Shop", "Emotes", "Friends", …). */
    public static ClickGuiScreen at(String label) {
        for (int i = 0; i < SIDE.length; i++) if (SIDE[i].label.equals(label)) lastSide = i;
        return new ClickGuiScreen();
    }

    /** 2.38: the menu it was opened over with Right Shift (Singleplayer, Multiplayer …); null: the game or the main menu. */
    private Screen back;

    public static ClickGuiScreen over(Screen back) {
        ClickGuiScreen s = new ClickGuiScreen();
        s.back = back;
        return s;
    }

    public ClickGuiScreen() {
        super(Component.literal(SlimeClient.NAME));
        sideSel.snap(side);
        for (int i = 0; i < sideHover.length; i++) sideHover[i] = new Anim(0, 18);
        for (int i = 0; i < skyHover.length; i++) skyHover[i] = new Anim(0, 18);
        for (int i = 0; i < emoteHover.length; i++) emoteHover[i] = new Anim(0, 18);
        if (ModuleManager.THEME != null) {
            ModuleManager.THEME.apply();
            ModuleManager.THEME.playOpenSound();
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        if (closing) return;
        closing = true;
        searchFocused = false;
        lastSide = side;
        net.slimeclient.util.UiSound.play(net.slimeclient.util.UiSound.Kind.BACK);
        ConfigManager.save();
        Cosmetics.save();
    }

    @Override
    public void renderBackground(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
        if (minecraft != null && minecraft.level != null) renderBlurredBackground(ctx);
        if (GLASS) ctx.fillGradient(0, 0, width, height, alpha(0x78040705, alpha), alpha(0xA8040705, alpha));
        else ctx.fillGradient(0, 0, width, height, alpha(0x90040705, alpha), alpha(0xC0040705, alpha));
    }

    // ------------------------------------------------------------------ layout helpers
    private void layout() {
        pw = Math.min(width - 24, 520);
        ph = Math.min(height - 24, 312);
        px = (width - pw) / 2f;
        py = (height - ph) / 2f;
        mx = px + SIDE_W;
        mw = pw - SIDE_W;
    }

    private double lx(double x) {
        return width / 2.0 + (x - width / 2.0) / scale;
    }

    private double ly(double y) {
        return height / 2.0 + (y - height / 2.0) / scale;
    }

    private void hit(float x, float y, float w, float h, IntConsumer action) {
        if (hitsEnabled) hits.add(new Hit(x, y, w, h, -1e5f, -1e5f, 1e5f, 1e5f, action));
    }

    private void clippedHit(float x, float y, float w, float h, float cy1, float cy2, IntConsumer action) {
        if (hitsEnabled) hits.add(new Hit(x, y, w, h, -1e5f, cy1, 1e5f, cy2, action));
    }

    private float sideY(int i) {
        // 8 entries in 3 groups: roomy rows, a gap (with its header) before each group
        int g = (i >= GROUP_AT[1] ? 1 : 0) + (i >= GROUP_AT[2] ? 1 : 0);
        float gap = 14, step = Math.min(20, (ph - 56 - 38 - 2 * gap) / SIDE.length);
        return py + 56 + i * step + g * gap;
    }

    // ------------------------------------------------------------------ render
    @Override
    public void render(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
        float p = open.to(closing ? 0 : 1);
        if (closing && p < 0.03f) {
            if (minecraft != null) minecraft.setScreen(back);
            return;
        }
        alpha = Math.min(1, p * 1.3f);
        scale = 0.9f + 0.1f * (closing ? Anim.easeOutCubic(p) : Anim.easeOutBack(Math.min(1, p)));
        // the background is drawn by Screen.renderWithTooltipAndSubtitles right before render()
        layout();
        hits.clear();

        double mX = lx(mouseX), mY = ly(mouseY);
        curMX = mX;
        curMY = mY;
        var m = ctx.pose();
        m.pushMatrix();
        m.translate(width / 2f, height / 2f);
        m.scale(scale, scale);
        m.translate(-width / 2f, -height / 2f);

        if (GLASS) {
            glass(ctx, px, py, pw, ph, 12, alpha, false);
            // the pointer lights the glass it is over
            if (hovered(mX, mY, px, py, pw, ph)) {
                ctx.enableScissor((int) px + 1, (int) py + 1, (int) (px + pw) - 1, (int) (py + ph) - 1);
                tinted(ctx, GLOW, (float) mX - 80, (float) mY - 80, 160, 160, 0, 0, 64, 64, 64, 64, alpha(0x1CFFFFFF, alpha));
                ctx.disableScissor();
            }
        } else {
            // 2.20 Solid: a soft shadow under the panel, a faint accent halo, the accent light falling in from the top
            // and a hairline edge – like the cards of the launcher
            glow(ctx, px, py + 4, pw, ph, 12, alpha(0xFF000000, alpha), 16);
            glow(ctx, px, py, pw, ph, 12, alpha(ACCENT, alpha * 0.3f), 8);
            roundRect(ctx, px, py, pw, ph, 12, alpha(PANEL, alpha));
            ctx.enableScissor((int) px + 1, (int) py + 1, (int) (px + pw) - 1, (int) (py + ph) - 1);
            int light = ACCENT & 0xFFFFFF;
            tinted(ctx, GLOW, mx - 30, py - 130, 320, 240, 0, 0, 64, 64, 64, 64, alpha(0x26000000 | light, alpha));
            tinted(ctx, GLOW, px + pw - 170, py + ph - 90, 280, 200, 0, 0, 64, 64, 64, 64, alpha(0x10000000 | light, alpha));
            if (hovered(mX, mY, px, py, pw, ph))
                tinted(ctx, GLOW, (float) mX - 70, (float) mY - 70, 140, 140, 0, 0, 64, 64, 64, 64, alpha(0x0CFFFFFF, alpha));
            ctx.disableScissor();
            edge(ctx, px, py, pw, ph, 12, alpha);
        }
        drawSidebar(ctx, mX, mY);

        float s = settingsAnim.to(settingsModule != null ? 1 : 0);
        if (settingsModule != null) shownSettingsModule = settingsModule;
        SideItem item = SIDE[side];
        boolean modal = modalOpen();
        if (s < 0.999f) {
            hitsEnabled = settingsModule == null && !modal;
            if (item.page == Page.MODULES) drawModules(ctx, mX, mY, alpha * (1 - s));
            else if (item.page == Page.SKIES) drawSkies(ctx, mX, mY, alpha * (1 - s));
            else if (item.page == Page.EMOTES) drawEmotes(ctx, mX, mY, alpha * (1 - s));
            else if (item.page == Page.COSMETICS || item.page == Page.SHOP) drawCosmetics(ctx, mX, mY, alpha, item.page == Page.SHOP);
            else if (item.page == Page.MORE) drawMore(ctx, mX, mY, alpha * (1 - s));
            else drawNametag(ctx, mX, mY, alpha);
            hitsEnabled = true;
        }
        if (s > 0.001f && shownSettingsModule != null) drawSettings(ctx, mX, mY, s);
        float md = modalAnim.to(modal ? 1 : 0);
        m.pushMatrix();
        ctx.nextStratum(); // above everything drawn so far, text included
        if (md > 0.01f) drawPurchase(ctx, mX, mY, md);
        drawNotice(ctx);
        m.popMatrix();
        m.popMatrix();
        hoverSound(mX, mY);
    }

    /** One soft tick each time the pointer comes onto something that can be clicked. */
    private void hoverSound(double mX, double mY) {
        String now = null;
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (h.contains(mX, mY)) {
                now = Math.round(h.x) + ":" + Math.round(h.w) + ":" + Math.round(h.h) + ":" + Math.round(h.y + scroll.value + settingsScroll.value);
                break;
            }
        }
        if (now != null && !now.equals(hoverKey) && dragging == null && !closing && open.value > 0.9f) net.slimeclient.util.UiSound.hover();
        hoverKey = now;
    }
    private void drawSidebar(GuiGraphics ctx, double mX, double mY) {
        if (GLASS) {
            pane(ctx, px + 4, py + 4, SIDE_W - 6, ph - 8, 9, alpha(SIDEBAR, alpha));
        } else {
            // 2.20 Solid: the sidebar sits in the panel as a darker inset card
            roundRect(ctx, px + 4, py + 4, SIDE_W - 6, ph - 8, 9, alpha(SIDEBAR, alpha));
            ctx.enableScissor((int) px + 5, (int) py + 5, (int) (px + SIDE_W) - 3, (int) (py + ph) - 5);
            tinted(ctx, GLOW, px - 40, py - 50, 170, 130, 0, 0, 64, 64, 64, 64, alpha(0x1C000000 | (ACCENT & 0xFFFFFF), alpha));
            ctx.disableScissor();
            edge(ctx, px + 4, py + 4, SIDE_W - 6, ph - 8, 9, alpha * 0.7f);
        }

        texture(ctx, ICON, px + 12, py + 13, 20, 20, 0, 0, 128, 128, 128, 128, alpha);
        text(ctx, "SLIME", px + 37, py + 14, textAlpha(ACCENT, alpha), 1.05f, true);
        // rank pill + Slimepoints balance under the wordmark
        SlimeNet.Account acc = SlimeNet.account;
        float rx = px + 37 + width("SLIME") * 1.05f + 4;
        if (acc.plus()) {
            roundRect(ctx, rx, py + 14, 22, 9, 4.5f, alpha(GOLD, alpha));
            centeredText(ctx, "PLUS", rx + 11, py + 16.2f, textAlpha(0xFF2A1A00, alpha), 0.6f, false);
            rx += 24;
        }
        if (SlimeNet.configured() || acc.points > 0) {
            text(ctx, points(acc.points) + " Slimepoints", px + 37, py + 25, textAlpha(acc.plus() ? GOLD : SUBTEXT, alpha), 0.62f, false);
        } else {
            text(ctx, "CLIENT  v" + SlimeClient.VERSION, px + 37, py + 25, textAlpha(SUBTEXT, alpha), 0.62f, false);
        }

        for (int g = 0; g < GROUP_AT.length; g++) text(ctx, GROUP_NAME[g], px + 14, sideY(GROUP_AT[g]) - 10, textAlpha(SUBTEXT, alpha * 0.75f), 0.6f, false);

        float sel = sideSel.to(side);
        int lo = (int) Math.floor(sel), hi = Math.min(SIDE.length - 1, lo + 1);
        float selY = sideY(lo) + (sideY(hi) - sideY(lo)) * (sel - lo);
        float rowH = Math.min(18, sideY(1) - sideY(0));
        roundRect(ctx, px + 8, selY, SIDE_W - 16, rowH, 5, alpha(0x24000000 | (ACCENT & 0xFFFFFF), alpha));
        roundRect(ctx, px + 8, selY + rowH / 2 - 5, 2.5f, 10, 1.25f, alpha(ACCENT, alpha));

        for (int i = 0; i < SIDE.length; i++) {
            float y = sideY(i);
            boolean hov = hovered(mX, mY, px + 8, y, SIDE_W - 16, rowH);
            float h = sideHover[i].to(hov ? 1 : 0);
            int col = i == side ? TEXT : lerpColor(SUBTEXT, TEXT, h);
            text(ctx, SIDE[i].label, px + 17 + h * 2, y + rowH / 2 - 4, textAlpha(col, alpha), 1, false);
            final int idx = i;
            // Skins and Friends open their own screens
            hit(px + 8, y, SIDE_W - 16, rowH, b -> { if (!openExternal(SIDE[idx].page)) selectSide(idx); });
        }

        float by = py + ph - 32;
        // in your own world, the row splits: Edit HUD | Host World (open it for your friends, who join here or in the Slime launcher)
        boolean host = minecraft != null && net.slimeclient.world.WorldHost.canHost(minecraft);
        float ew = host ? (SIDE_W - 24) / 2 : SIDE_W - 20;
        boolean hov = hovered(mX, mY, px + 10, by, ew, 20);
        float h = editHover.to(hov ? 1 : 0);
        pane(ctx, px + 10, by, ew, 20, 6, alpha(lerpColor(CARD, 0xFF1F3324, h), alpha));
        roundOutline(ctx, px + 10, by, ew, 20, 6, 1, alpha(ACCENT, alpha * (0.25f + 0.5f * h)));
        centeredText(ctx, host ? "Edit HUD" : "Edit HUD Layout", px + 10 + ew / 2, by + 6, textAlpha(lerpColor(TEXT, ACCENT, h), alpha), host ? 0.85f : 1, false);
        hit(px + 10, by, ew, 20, b -> {
            ConfigManager.save();
            if (minecraft != null) minecraft.setScreen(new HudEditorScreen());
        });
        if (host) {
            float hx = px + 14 + ew;
            boolean on = net.slimeclient.world.WorldHost.hosting(), hh = hovered(mX, mY, hx, by, ew, 20);
            roundRect(ctx, hx, by, ew, 20, 6, alpha(on ? (hh ? 0xFF3A1E1E : 0xFF2A1616) : hh ? ACCENT : ACCENT_DARK, alpha));
            centeredText(ctx, on ? "Stop Host" : "Host World", hx + ew / 2, by + 6.5f, textAlpha(on ? 0xFFFF8A8A : 0xFF0B1A0E, alpha), 0.75f, false);
            hit(hx, by, ew, 20, b -> net.slimeclient.world.WorldHost.toggle(minecraft));
        }
    }

    /** Pages that are screens of their own; false for the pages drawn inside this panel. */
    private boolean openExternal(Page p) {
        if (p == Page.PACKS) PackMixerScreen.open(this);
        else if (p == Page.SKINS) minecraft.setScreen(new SkinScreen(this));
        else if (p == Page.FRIENDS) FriendsScreen.open(this);
        else if (p == Page.GAMES) MinigamesScreen.open(this);
        else if (p == Page.REWARDS) RewardsScreen.open(this);
        else if (p == Page.PARTY) PartyScreen.open(this);
        else if (p == Page.CLAN) ClanScreen.open(this);
        else if (p == Page.WAYPOINTS) WaypointsScreen.open(this);
        else if (p == Page.WIRE) SlimeWireScreen.open(this);
        else if (p == Page.PRESETS) ModulePresetsScreen.open(this);
        else return false;
        return true;
    }

    /** {@code s} cut with "..." so it fits {@code maxW} at text scale {@code sc}. */
    private static String fit(String s, float maxW, float sc) {
        if (width(s) * sc <= maxW) return s;
        if (FIT.size() > 600) FIT.clear();
        return FIT.computeIfAbsent(maxW + ":" + sc + ":" + s, k -> {
            String t = s;
            while (t.length() > 1 && width(t + "...") * sc > maxW) t = t.substring(0, t.length() - 1);
            return t.trim() + "...";
        });
    }

    public void selectCategory(int c) {
        modCat = c;
    }

    public void selectSide(int idx) {
        if (idx == side) return;
        side = idx;
        changelog = false;
        closeModal();
        settingsModule = null;
        scrollTarget = 0;
        scroll.snap(0);
    }

    private void drawHeader(GuiGraphics ctx, String title, String subtitle, float a) {
        text(ctx, title, mx + 16, py + 15, textAlpha(TEXT, a), 1.25f, true);
        text(ctx, subtitle, mx + 16, py + 29, textAlpha(SUBTEXT, a), 0.7f, false);
    }

    private List<Module> filteredModules() {
        List<Module> out = new ArrayList<>();
        Module.Category cat = CATS[modCat];
        String q = search.toLowerCase(Locale.ROOT).trim();
        for (Module mod : ModuleManager.MODULES) {
            if (cat != null && mod.category != cat) continue;
            if (!q.isEmpty() && !mod.name.toLowerCase(Locale.ROOT).contains(q)
                    && !mod.description.toLowerCase(Locale.ROOT).contains(q)) continue;
            out.add(mod);
        }
        return out;
    }

    private void drawModules(GuiGraphics ctx, double mX, double mY, float a) {
        List<Module> list = filteredModules();
        long on = list.stream().filter(Module::isEnabled).count();
        drawHeader(ctx, SIDE[side].label, list.size() + " modules  •  " + on + " enabled", a);

        // search box
        float sw = 128, sh = 18, sx = mx + mw - sw - 14, sy = py + 14;
        float f = searchAnim.to(searchFocused ? 1 : 0);
        pane(ctx, sx, sy, sw, sh, 6, alpha(CARD, a));
        roundOutline(ctx, sx, sy, sw, sh, 6, 1, alpha(lerpColor(LINE, ACCENT, f), a));
        drawSearchIcon(ctx, sx + 7, sy + 5, alpha(lerpColor(SUBTEXT, ACCENT, f), a));
        boolean caret = searchFocused && (System.currentTimeMillis() / 500) % 2 == 0;
        if (search.isEmpty() && !searchFocused) text(ctx, "Search modules...", sx + 18, sy + 5, textAlpha(0xFF5E6A62, a), 1, false);
        else text(ctx, search + (caret ? "_" : ""), sx + 18, sy + 5, textAlpha(TEXT, a), 1, false);
        hit(sx, sy, sw, sh, b -> searchFocused = true);

        // category chips under the title
        float chx = mx + 16, chy = py + 41;
        for (int c = 0; c < CATS.length; c++) {
            float w = width(CAT_NAME[c]) * 0.8f + 14;
            boolean sel = c == modCat, chh = hovered(mX, mY, chx, chy, w, 13);
            roundRect(ctx, chx, chy, w, 13, 6.5f, alpha(sel ? (0x30000000 | (ACCENT & 0xFFFFFF)) : chh ? CARD_HOVER : CARD, a));
            if (sel) roundOutline(ctx, chx, chy, w, 13, 6.5f, 1, alpha(ACCENT, a * 0.7f));
            text(ctx, CAT_NAME[c], chx + 7, chy + 3.2f, textAlpha(sel ? ACCENT : chh ? TEXT : SUBTEXT, a), 0.8f, false);
            final int ci = c;
            hit(chx, chy, w, 13, b -> { modCat = ci; scrollTarget = 0; scroll.snap(0); });
            chx += w + 5;
        }

        float top = py + 62, bottom = py + ph - 10, left = mx + 14, cw = mw - 28;
        int cols = cw > 420 ? 3 : 2;
        float gap = 6, cardW = (cw - gap * (cols - 1)) / cols, cardH = 40;
        int rows = (list.size() + cols - 1) / cols;
        maxScroll = Math.max(0, rows * (cardH + gap) - gap - (bottom - top));
        scrollTarget = Math.max(0, Math.min(maxScroll, scrollTarget));
        float off = scroll.to(scrollTarget);

        if (list.isEmpty()) {
            centeredText(ctx, "No modules match \"" + search + "\"", mx + mw / 2, top + 50, textAlpha(SUBTEXT, a), 1, false);
        }

        ctx.enableScissor((int) mx, (int) top - 4, (int) (px + pw), (int) bottom + 2);
        for (int i = 0; i < list.size(); i++) {
            Module mod = list.get(i);
            float x = left + (i % cols) * (cardW + gap);
            float y = top + (i / cols) * (cardH + gap) - off;
            if (y > bottom || y + cardH < top - 4) continue;
            boolean hov = hovered(mX, mY, x, y, cardW, cardH) && mY >= top && mY < bottom;
            float h = mod.hoverAnim.to(hov ? 1 : 0);
            float t = mod.toggleAnim.to(mod.isEnabled() ? 1 : 0);
            float yy = y - h * 1.5f;

            if (t > 0.01f) glow(ctx, x, yy, cardW, cardH, 7, alpha(ACCENT, a * t * 0.3f), 2);
            if (GLASS) {
                pane(ctx, x, yy, cardW, cardH, 7, alpha(lerpColor(CARD, CARD_HOVER, h), a));
                roundOutline(ctx, x, yy, cardW, cardH, 7, 1, alpha(lerpColor(LINE, ACCENT, t * 0.7f), a));
            } else {
                // 2.20 Solid: an enabled module is tinted with the accent instead of a heavy green frame
                int base = lerpColor(CARD, CARD_HOVER, h);
                pane(ctx, x, yy, cardW, cardH, 7, alpha(lerpColor(base, lerpColor(base, ACCENT | 0xFF000000, 0.07f), t), a));
                roundOutline(ctx, x, yy, cardW, cardH, 7, 0.5f, alpha(lerpColor(lerpColor(LINE, 0xFF2C3630, h), ACCENT, t * 0.3f), a));
                if (t > 0.01f) roundRect(ctx, x + 1.5f, yy + cardH / 2 - 6, 2, 12, 1, alpha(ACCENT, a * t));
            }


            // name and one line of description on the left, the switch (and the settings dots) on the right
            boolean hasSet = !mod.settings.isEmpty();
            float tx = x + cardW - 29, ty = yy + cardH / 2 - 5.5f, textW = cardW - 47 - (hasSet ? 16 : 0);
            text(ctx, fit(mod.name, textW, 1), x + 9, yy + 9, textAlpha(TEXT, a), 1, false);
            text(ctx, fit(mod.description, textW, 0.68f), x + 9, yy + 23, textAlpha(SUBTEXT, a), 0.68f, false);
            toggle(ctx, tx, ty, t, a);
            if (hasSet) {
                float gx = tx - 17, gy = yy + cardH / 2 - 7;
                boolean gh = hovered(mX, mY, gx, gy, 14, 14);
                if (gh) roundRect(ctx, gx, gy, 14, 14, 7, alpha(0x30FFFFFF, a));
                for (int d = 0; d < 3; d++) roundRect(ctx, gx + 3.5f + d * 2.75f, gy + 6, 1.6f, 1.6f, 0.8f, alpha(gh ? ACCENT : SUBTEXT, a));
                clippedHit(gx, gy, 14, 14, top, bottom, b -> openSettings(mod));
            }
            clippedHit(x, y, cardW, cardH, top, bottom, b -> {
                if (b == 1 && !mod.settings.isEmpty()) openSettings(mod);
                else mod.toggle();
            });
        }
        ctx.disableScissor();
        drawScrollbar(ctx, top, bottom, off, a);
    }

    // ------------------------------------------------------------------ more
    private void drawMore(GuiGraphics ctx, double mX, double mY, float a) {
        if (changelog) {
            drawChangelog(ctx, mX, mY, a);
            return;
        }
        drawHeader(ctx, "More", "Everything else in Slime Client", a);
        float top = py + 48, bottom = py + ph - 14, left = mx + 14, cw = mw - 28, gap = 8;
        int cols = 2, rows = (MORE_PAGES.length + cols - 1) / cols;
        float w = (cw - gap) / cols, h = Math.min(56, (bottom - top - gap * (rows - 1)) / rows);
        for (int i = 0; i < MORE_PAGES.length; i++) {
            float x = left + (i % cols) * (w + gap), y = top + (i / cols) * (h + gap);
            float k = moreHover[i].to(hovered(mX, mY, x, y, w, h) ? 1 : 0), yy = y - k * 1.5f;
            pane(ctx, x, yy, w, h, 8, alpha(lerpColor(CARD, CARD_HOVER, k), a));
            roundOutline(ctx, x, yy, w, h, 8, 1, alpha(lerpColor(LINE, ACCENT, k * 0.8f), a));
            roundRect(ctx, x + 10, yy + h / 2 - 9, 3, 18, 1.5f, alpha(ACCENT, a * (0.45f + 0.55f * k)));
            text(ctx, MORE_TEXT[i][0], x + 20, yy + h / 2 - 9, textAlpha(TEXT, a), 1.05f, false);
            text(ctx, fit(MORE_TEXT[i][1], w - 44, 0.7f), x + 20, yy + h / 2 + 3, textAlpha(SUBTEXT, a), 0.7f, false);
            text(ctx, ">", x + w - 16 + k * 2, yy + h / 2 - 4, textAlpha(lerpColor(SUBTEXT, ACCENT, k), a), 1, false);
            if (MORE_PAGES[i] == Page.CLAN) { // new: clan chat + Clan Wars (2.35)
                float nw = 22, nx = x + 20 + net.slimeclient.games.Gfx.width(MORE_TEXT[i][0], 1.05f) + 6;
                roundRect(ctx, nx, yy + h / 2 - 9, nw, 9, 4, alpha(ACCENT, a * 0.2f));
                text(ctx, "NEW", nx + 4, yy + h / 2 - 7.5f, textAlpha(ACCENT, a), 0.55f, false);
            }
            final Page pg = MORE_PAGES[i];
            hit(x, y, w, h, b -> {
                if (pg == Page.CHANGELOG) {
                    changelog = true;
                    scrollTarget = 0;
                    scroll.snap(0);
                } else openExternal(pg);
            });
        }
    }

    /** More → What's new: one card per version, newest first, each change one simple line. */
    private void drawChangelog(GuiGraphics ctx, double mX, double mY, float a) {
        boolean bh = hovered(mX, mY, mx + 12, py + 10, 52, 13);
        text(ctx, "< Back", mx + 16, py + 13, textAlpha(bh ? ACCENT : SUBTEXT, a), 0.85f, false);
        hit(mx + 12, py + 10, 52, 13, b -> {
            changelog = false;
            scrollTarget = 0;
            scroll.snap(0);
        });
        text(ctx, "What's new", mx + 16, py + 27, textAlpha(TEXT, a), 1.25f, true);
        float top = py + 50, bottom = py + ph - 10, left = mx + 14, cw = mw - 28;
        float off = scroll.to(scrollTarget), y = top - off;
        ctx.enableScissor((int) mx, (int) top - 4, (int) (px + pw), (int) bottom + 2);
        for (int i = 0; i < net.slimeclient.Changelog.ENTRIES.size(); i++) {
            var e = net.slimeclient.Changelog.ENTRIES.get(i);
            List<List<String>> lines = new ArrayList<>();
            float h = 30;
            for (String c : e.changes()) {
                List<String> l = wrap(c, cw - 36, 0.75f);
                lines.add(l);
                h += l.size() * 9 + 4;
            }
            if (y < bottom && y + h > top - 4) {
                boolean newest = i == 0;
                pane(ctx, left, y, cw, h, 8, alpha(CARD, a));
                roundOutline(ctx, left, y, cw, h, 8, 1, alpha(newest ? ACCENT : LINE, a * (newest ? 0.6f : 1)));
                float vw = width(e.version()) * 0.8f + 12;
                roundRect(ctx, left + 10, y + 8, vw, 12, 6, alpha(newest ? ACCENT : 0xFF2A332D, a));
                text(ctx, e.version(), left + 16, y + 10.5f, textAlpha(newest ? 0xFF0B1A0E : TEXT, a), 0.8f, false);
                if (newest) text(ctx, "NEWEST", left + 16 + vw, y + 11.5f, textAlpha(ACCENT, a), 0.6f, false);
                text(ctx, e.date(), left + cw - 10 - width(e.date()) * 0.7f, y + 11, textAlpha(SUBTEXT, a), 0.7f, false);
                float ly = y + 28;
                for (List<String> l : lines) {
                    roundRect(ctx, left + 14, ly + 2, 3, 3, 1.5f, alpha(ACCENT, a));
                    for (String line : l) {
                        text(ctx, line, left + 24, ly, textAlpha(0xFFD8E0DA, a), 0.75f, false);
                        ly += 9;
                    }
                    ly += 4;
                }
            }
            y += h + 8;
        }
        ctx.disableScissor();
        maxScroll = Math.max(0, (y + off - 8) - top - (bottom - top));
        scrollTarget = Math.max(0, Math.min(maxScroll, scrollTarget));
        drawScrollbar(ctx, top, bottom, off, a);
    }

    // ------------------------------------------------------------------ skies
    private static final int THUMB_W = 224, THUMB_H = 126;

    private void drawSkies(GuiGraphics ctx, double mX, double mY, float a) {
        var sky = ModuleManager.SKY;
        var skies = net.slimeclient.module.impl.SkyModule.SKIES;
        drawHeader(ctx, "Skies", skies.length + " animated skies  •  no shader pack needed", a);
        // the switch and the settings of the sky
        float t = sky.toggleAnim.to(sky.isEnabled() ? 1 : 0), tx = mx + mw - 42, ty = py + 17;
        text(ctx, "Sky on", tx - width("Sky on") - 6, ty + 2.5f, textAlpha(lerpColor(SUBTEXT, ACCENT, t), a), 1, false);
        toggle(ctx, tx, ty, t, a);
        hit(tx - 44, ty - 3, 72, 16, b -> sky.toggle());
        float gx = tx - 66, gy = ty - 1;
        boolean gh = hovered(mX, mY, gx, gy, 14, 14);
        if (gh) roundRect(ctx, gx, gy, 14, 14, 7, alpha(0x30FFFFFF, a));
        for (int d = 0; d < 3; d++) roundRect(ctx, gx + 3.5f + d * 2.75f, gy + 6, 1.6f, 1.6f, 0.8f, alpha(gh ? ACCENT : SUBTEXT, a));
        hit(gx, gy, 14, 14, b -> openSettings(sky));

        float top = py + 46, bottom = py + ph - 10, left = mx + 14, cw = mw - 28, gap = 7;
        int cols = 3;
        float tileW = (cw - gap * (cols - 1)) / cols, tileH = tileW * THUMB_H / THUMB_W;
        int rows = (skies.length + cols - 1) / cols;
        maxScroll = Math.max(0, rows * (tileH + gap) - gap - (bottom - top));
        scrollTarget = Math.max(0, Math.min(maxScroll, scrollTarget));
        float off = scroll.to(scrollTarget);
        ctx.enableScissor((int) mx, (int) top - 4, (int) (px + pw), (int) bottom + 2);
        for (int i = 0; i < skies.length; i++) {
            float x = left + (i % cols) * (tileW + gap), y = top + (i / cols) * (tileH + gap) - off;
            if (y > bottom || y + tileH < top - 4) continue;
            boolean hov = hovered(mX, mY, x, y, tileW, tileH) && mY >= top && mY < bottom;
            boolean sel = sky.index() == i;
            float h = skyHover[i].to(hov ? 1 : 0), yy = y - h * 1.5f;
            if (sel) glow(ctx, x, yy, tileW, tileH, 6, alpha(ACCENT, a * 0.6f), 4);
            texture(ctx, ResourceLocation.fromNamespaceAndPath(SlimeClient.MOD_ID, "textures/gui/skies/sky_" + i + ".png"), x, yy, tileW, tileH, 0, 0, THUMB_W, THUMB_H, THUMB_W, THUMB_H, a);
            roundOutline(ctx, x, yy, tileW, tileH, 6, 1, alpha(sel ? ACCENT : lerpColor(0x30FFFFFF, 0x90FFFFFF, h), a));
            text(ctx, skies[i].name(), x + 6, yy + tileH - 11, textAlpha(0xFFFFFFFF, a), 0.8f, true);
            final String name = skies[i].name();
            clippedHit(x, y, tileW, tileH, top, bottom, b -> {
                sky.sky.set(name);
                if (!sky.isEnabled()) sky.toggle();
                ConfigManager.save();
            });
        }
        ctx.disableScissor();
        drawScrollbar(ctx, top, bottom, off, a);
    }

    // ------------------------------------------------------------------ emotes
    private void drawEmotes(GuiGraphics ctx, double mX, double mY, float a) {
        var mod = ModuleManager.EMOTES;
        var emotes = net.slimeclient.emote.Emote.values();
        drawHeader(ctx, "Emotes", "Press B anywhere  •  walk to stop", a);
        float gx = mx + mw - 42 + 14, gy = py + 16;
        boolean gh = hovered(mX, mY, gx, gy, 14, 14);
        if (gh) roundRect(ctx, gx, gy, 14, 14, 7, alpha(0x30FFFFFF, a));
        for (int d = 0; d < 3; d++) roundRect(ctx, gx + 3.5f + d * 2.75f, gy + 6, 1.6f, 1.6f, 0.8f, alpha(gh ? ACCENT : SUBTEXT, a));
        hit(gx, gy, 14, 14, b -> openSettings(mod));

        float top = py + 46, bottom = py + ph - 10, left = mx + 14, cw = mw - 28, gap = 7;
        int cols = 3;
        float tileW = (cw - gap * (cols - 1)) / cols, tileH = tileW * THUMB_H / THUMB_W;
        int rows = (emotes.length + cols - 1) / cols;
        maxScroll = Math.max(0, rows * (tileH + gap) - gap - (bottom - top));
        scrollTarget = Math.max(0, Math.min(maxScroll, scrollTarget));
        float off = scroll.to(scrollTarget);
        ctx.enableScissor((int) mx, (int) top - 4, (int) (px + pw), (int) bottom + 2);
        for (int i = 0; i < emotes.length; i++) {
            float x = left + (i % cols) * (tileW + gap), y = top + (i / cols) * (tileH + gap) - off;
            if (y > bottom || y + tileH < top - 4) continue;
            boolean hov = hovered(mX, mY, x, y, tileW, tileH) && mY >= top && mY < bottom;
            boolean sel = net.slimeclient.emote.Emotes.current() == emotes[i];
            float h = emoteHover[i].to(hov ? 1 : 0), yy = y - h * 1.5f;
            if (sel) glow(ctx, x, yy, tileW, tileH, 6, alpha(ACCENT, a * 0.6f), 4);
            texture(ctx, ResourceLocation.fromNamespaceAndPath(SlimeClient.MOD_ID, "textures/gui/emotes/emote_" + i + ".png"), x, yy, tileW, tileH, 0, 0, THUMB_W, THUMB_H, THUMB_W, THUMB_H, a);
            roundOutline(ctx, x, yy, tileW, tileH, 6, 1, alpha(sel ? ACCENT : lerpColor(0x30FFFFFF, 0x90FFFFFF, h), a));
            boolean locked = !emotes[i].owned();
            if (locked) {
                roundRect(ctx, x, yy, tileW, tileH, 6, alpha(0x96000000, a));
                drawLock(ctx, x + tileW / 2 - 4, yy + tileH / 2 - 9, alpha(0xFFFFFFFF, a));
                String price = emotes[i].pass() ? "Apex Pass" : points(emotes[i].price()) + " SP";
                text(ctx, price, x + 6, yy + 5, textAlpha(emotes[i].pass() ? 0xFFB98CFF : GOLD, a), 0.7f, true);
            }
            text(ctx, emotes[i].title, x + 6, yy + tileH - 11, textAlpha(0xFFFFFFFF, a), 0.8f, true);
            if (emotes[i].track != null) text(ctx, "Music", x + tileW - width("Music") * 0.7f - 6, yy + 5, textAlpha(0xCCFFFFFF, a), 0.7f, true);
            final var emote = emotes[i];
            clippedHit(x, y, tileW, tileH, top, bottom, b -> {
                if (!emote.owned() && emote.pass()) {
                    // only from the Apex Pass: open the Battle Pass instead of a shop
                    net.slimeclient.gui.RewardsScreen.open(this);
                    return;
                }
                if (!emote.owned()) {
                    openBuy(emote);
                    return;
                }
                net.slimeclient.emote.Emotes.play(emote);
                onClose();
            });
        }
        ctx.disableScissor();
        drawScrollbar(ctx, top, bottom, off, a);
    }
    private void drawSearchIcon(GuiGraphics ctx, float x, float y, int color) {
        roundOutline(ctx, x, y, 6, 6, 3, 1, color);
        roundRect(ctx, x + 5.2f, y + 5.2f, 3, 1.4f, 0.7f, color);
    }

    private void drawScrollbar(GuiGraphics ctx, float top, float bottom, float off, float a) {
        drawScrollbar(ctx, px + pw - 6, top, bottom, off, maxScroll, a, 1);
    }

    /** The mouse (layout space) on this frame, for hover effects drawn by helpers. */
    private double curMX, curMY;
    /** Dragging a scrollbar with the mouse: 1 the main list, 2 the settings list; where the thumb was grabbed. */
    private int barDrag;
    private float barGrab, barTop, barSpan, barMax;
    private final Anim barHover = new Anim(0, 14), settingsBarHover = new Anim(0, 14);

    /**
     * A scrollbar at {@code x} that can be grabbed and dragged (for players without a scroll wheel), or clicked anywhere
     * on its track to jump there. {@code which}: 1 main list, 2 settings list.
     */
    private void drawScrollbar(GuiGraphics ctx, float x, float top, float bottom, float off, float max, float a, int which) {
        if (max <= 0) return;
        float track = bottom - top, view = track / (track + max);
        float bh = Math.max(20, track * view), by = top + (track - bh) * (off / max);
        boolean over = curMX >= x - 5 && curMX <= x + 7 && curMY >= top && curMY <= bottom;
        float h = (which == 1 ? barHover : settingsBarHover).to(over || barDrag == which ? 1 : 0);
        float w = 2.5f + 2 * h;
        // the track shows up when the bar is hovered
        if (h > 0.01f) roundRect(ctx, x + 1.25f - w / 2, top, w, track, w / 2, alpha(0x14FFFFFF, a * h));
        roundRect(ctx, x + 1.25f - w / 2, by, w, bh, w / 2, alpha(lerpColor(0x55FFFFFF, ACCENT, barDrag == which ? 1 : h * 0.7f), a));
        final float thumbY = by, thumbH = bh;
        hit(x - 5, top, 12, track, b -> {
            if (b != 0) return;
            barDrag = which;
            barTop = top;
            barSpan = track - thumbH;
            barMax = max;
            // grabbed on the thumb: keep that spot under the mouse; on the track: the thumb centres on the mouse
            barGrab = curMY >= thumbY && curMY <= thumbY + thumbH ? (float) (curMY - thumbY) : thumbH / 2;
            dragBar(curMY);
        });
    }

    private void dragBar(double y) {
        if (barSpan <= 0) return;
        float k = (float) Math.max(0, Math.min(1, (y - barGrab - barTop) / barSpan));
        if (barDrag == 1) {
            scrollTarget = k * barMax;
            scroll.snap(scrollTarget);
        } else if (barDrag == 2) {
            settingsTarget = k * barMax;
            settingsScroll.snap(settingsTarget);
        }
    }

    private void openSettings(Module mod) {
        settingsModule = mod;
        settingsTarget = 0;
        settingsScroll.snap(0);
        searchFocused = false;
    }

    // ------------------------------------------------------------------ module settings
    private void drawSettings(GuiGraphics ctx, double mX, double mY, float s) {
        Module mod = shownSettingsModule;
        float e = Anim.easeOutCubic(s), a = alpha * s, ox = (1 - e) * 40;
        var m = ctx.pose();
        m.pushMatrix();
        m.translate(ox, 0);

        boolean bh = hovered(mX, mY, mx + 12 + ox, py + 12, 46, 14);
        float h = backHover.to(bh ? 1 : 0);
        text(ctx, "< Back", mx + 16 - h * 2, py + 15, textAlpha(lerpColor(SUBTEXT, ACCENT, h), a), 1, false);
        if (settingsModule != null) hit(mx + 12, py + 12, 46, 14, b -> settingsModule = null);

        text(ctx, mod.name, mx + 16, py + 33, textAlpha(TEXT, a), 1.4f, true);
        text(ctx, mod.description, mx + 16, py + 49, textAlpha(SUBTEXT, a), 0.75f, false);

        float top = py + 64, bottom = py + ph - 10;
        float x = mx + 14, w = mw - 28;
        // live preview on the right for modules that have one (crosshair, outline, HUD elements…)
        if (mod.hasPreview()) {
            boolean wide = mod.widePreview();
            float pvw = wide ? w : Math.min(150, w * 0.42f), pvx = x + w - pvw, pvh = wide ? Math.min(104, (bottom - top) * 0.46f) : Math.min(bottom - top, 120);
            if (!wide) w -= pvw + 10;
            roundRect(ctx, pvx, top, pvw, pvh, 8, alpha(0xFF0A0E0C, a));
            roundOutline(ctx, pvx, top, pvw, pvh, 8, 1, alpha(LINE, a));
            ctx.enableScissor((int) pvx + 1, (int) top + 1, (int) (pvx + pvw) - 1, (int) (top + pvh) - 1);
            mod.drawPreview(ctx, pvx, top, pvw, pvh, a);
            ctx.disableScissor();
            text(ctx, "LIVE PREVIEW", pvx + 8, top + 7, textAlpha(wide ? 0xFFD8E0DA : 0xFF6F7D74, a), 0.6f, false);
            if (wide) top += pvh + 8;
        }

        // the settings list scrolls when it is taller than the panel
        float content = 32;
        for (Setting<?> st : mod.settings) {
            if (st instanceof Setting.Choice ch) ch.rows = (ch.options.length + choiceColumns(ch, w - 20) - 1) / choiceColumns(ch, w - 20);
            content += settingHeight(st);
        }
        settingsMax = Math.max(0, content - (bottom - top));
        settingsTarget = Math.max(0, Math.min(settingsMax, settingsTarget));
        float off = settingsScroll.to(settingsTarget);
        float y = top - off;
        ctx.enableScissor((int) x - 2, (int) top - 2, (int) (x + w) + 2, (int) bottom + 2);

        // enabled row
        float t = mod.toggleAnim.to(mod.isEnabled() ? 1 : 0);
        pane(ctx, x, y, w, 26, 6, alpha(CARD, a));
        text(ctx, "Enabled", x + 10, y + 9, textAlpha(TEXT, a), 1, false);
        toggle(ctx, x + w - 30, y + 7.5f, t, a);
        if (settingsModule != null) clippedHit(x, y, w, 26, top, bottom, b -> mod.toggle());
        y += 32;

        for (Setting<?> st : mod.settings) {
            // what is scrolled away costs nothing
            if (y > bottom || y + settingHeight(st) < top) {
                y += settingHeight(st);
                continue;
            }
            if (st instanceof Setting.Bool bool) {
                float bt = bool.anim.to(bool.on() ? 1 : 0);
                pane(ctx, x, y, w, 26, 6, alpha(CARD, a));
                text(ctx, bool.name, x + 10, y + 9, textAlpha(TEXT, a), 1, false);
                toggle(ctx, x + w - 30, y + 7.5f, bt, a);
                if (settingsModule != null) clippedHit(x, y, w, 26, top, bottom, b -> { bool.toggle(); net.slimeclient.util.UiSound.play(bool.on() ? net.slimeclient.util.UiSound.Kind.ON : net.slimeclient.util.UiSound.Kind.OFF); });
                y += 30;
            } else if (st instanceof Setting.Number num) {
                pane(ctx, x, y, w, 32, 6, alpha(CARD, a));
                text(ctx, num.name, x + 10, y + 7, textAlpha(TEXT, a), 1, false);
                String v = num.display();
                text(ctx, v, x + w - 10 - width(v), y + 7, textAlpha(ACCENT, a), 1, false);
                float tx = x + 10, tw = w - 20, ty = y + 21;
                float pct = num.anim.to((float) num.percent());
                roundRect(ctx, tx, ty, tw, 4, 2, alpha(TRACK, a));
                roundRect(ctx, tx, ty, Math.max(4, tw * pct), 4, 2, alpha(ACCENT_DARK, a));
                boolean kh = dragging == num || hovered(mX, mY, tx, ty - 5, tw, 14);
                float k = kh ? 9 : 8;
                roundRect(ctx, tx + tw * pct - k / 2, ty + 2 - k / 2, k, k, k / 2, alpha(0xFFFFFFFF, a));
                if (settingsModule != null) clippedHit(x, y + 14, w, 18, top, bottom, b -> {
                    dragging = num;
                    dragX = tx;
                    dragW = tw;
                });
                y += 36;
            } else if (st instanceof Setting.Choice ch) {
                y = drawChoice(ctx, mX, mY, ch, x, y, w, top, bottom, a);
            } else if (st instanceof Setting.Color col) {
                y = drawColor(ctx, mX, mY, col, x, y, w, top, bottom, a);
            } else if (st instanceof Setting.Items its) {
                y = drawItems(ctx, mX, mY, its, x, y, w, top, bottom, a);
            } else if (st instanceof Setting.Words ws) {
                y = drawWords(ctx, mX, mY, ws, x, y, w, top, bottom, a);
            }
        }
        ctx.disableScissor();
        if (settingsMax > 0) {
            // draggable too; while the panel slides in or out it only shows
            if (settingsModule != null && s > 0.98f) drawScrollbar(ctx, x + w + 4, top, bottom, off, settingsMax, a, 2);
            else {
                float track = bottom - top, bh2 = Math.max(20, track * track / (track + settingsMax));
                roundRect(ctx, x + w + 4, top + (track - bh2) * (off / settingsMax), 2.5f, bh2, 1.25f, alpha(0x55FFFFFF, a));
            }
        }
        m.popMatrix();
    }

    private static float settingHeight(Setting<?> st) {
        if (st instanceof Setting.Number) return 36;
        if (st instanceof Setting.Choice c) return 46 + (c.rows - 1) * (CHIP_H + CHIP_GAP);
        if (st instanceof Setting.Items || st instanceof Setting.Words) return 46;
        if (st instanceof Setting.Color c) return 30 + c.open.value * (c.hasAlpha ? 122 : 106);
        return 30;
    }

    /** The picked items as a row of icons, and "Choose…", which opens the item picker. */
    private float drawItems(GuiGraphics ctx, double mX, double mY, Setting.Items its, float x, float y, float w, float top, float bottom, float a) {
        pane(ctx, x, y, w, 42, 6, alpha(CARD, a));
        String label = its.name + "  ·  " + its.get().size();
        text(ctx, label, x + 10, y + 7, textAlpha(TEXT, a), 1, false);
        float bw = width("Choose…") * 0.75f + 14, bx = x + w - 10 - bw, by = y + 22;
        boolean hv = hovered(mX, mY, bx, by, bw, 14);
        roundRect(ctx, bx, by, bw, 14, 5, alpha(hv ? ACCENT : ACCENT_DARK, a));
        centeredText(ctx, "Choose…", bx + bw / 2, by + 3.5f, textAlpha(0xFF0B1A0E, a), 0.75f, false);
        if (settingsModule != null) clippedHit(x, y, w, 42, top, bottom, b -> minecraft.setScreen(new ItemPickerScreen(this, its)));
        int shown = 0, fit = (int) ((w - 30 - bw) / 15);
        for (String id : its.get()) {
            if (shown >= fit) break;
            var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(net.minecraft.resources.ResourceLocation.tryParse(id));
            if (item.isEmpty()) continue;
            var pose = ctx.pose();
            pose.pushMatrix();
            pose.translate(x + 10 + shown * 15, y + 22);
            pose.scale(0.85f, 0.85f);
            ctx.renderItem(new net.minecraft.world.item.ItemStack(item.get()), 0, 0);
            pose.popMatrix();
            shown++;
        }
        if (its.get().isEmpty()) text(ctx, "Nothing picked yet", x + 10, y + 26, textAlpha(SUBTEXT, a), 0.75f, false);
        return y + 46;
    }

    /** The words of a word list, and "Edit…", which opens the word list screen. */
    private float drawWords(GuiGraphics ctx, double mX, double mY, Setting.Words ws, float x, float y, float w, float top, float bottom, float a) {
        pane(ctx, x, y, w, 42, 6, alpha(CARD, a));
        text(ctx, ws.name + "  ·  " + ws.get().size(), x + 10, y + 7, textAlpha(TEXT, a), 1, false);
        float bw = width("Edit…") * 0.75f + 14, bx = x + w - 10 - bw, by = y + 22;
        boolean hv = hovered(mX, mY, bx, by, bw, 14);
        roundRect(ctx, bx, by, bw, 14, 5, alpha(hv ? ACCENT : ACCENT_DARK, a));
        centeredText(ctx, "Edit…", bx + bw / 2, by + 3.5f, textAlpha(0xFF0B1A0E, a), 0.75f, false);
        if (settingsModule != null) clippedHit(x, y, w, 42, top, bottom, b -> SlimeScreen.show(new WordsScreen(this, ws)));
        StringBuilder sb = new StringBuilder();
        for (String s : ws.get()) {
            String next = sb.length() == 0 ? s : sb + ", " + s;
            if (width(next) * 0.75f > w - 30 - bw) {
                sb.append(sb.length() == 0 ? "" : ", …");
                break;
            }
            sb.setLength(0);
            sb.append(next);
        }
        if (ws.get().isEmpty()) text(ctx, "No words yet", x + 10, y + 26, textAlpha(SUBTEXT, a), 0.75f, false);
        else text(ctx, sb.toString(), x + 10, y + 26, textAlpha(0xFFB9C7BD, a), 0.75f, false);
        return y + 46;
    }

    private static final float CHIP_H = 15, CHIP_GAP = 4;

    private static float chipWidth(String option) {
        return width(option) * 0.75f + 10;
    }

    /** All the options when they fit side by side, otherwise as many equal columns as the widest one allows. */
    private static int choiceColumns(Setting.Choice ch, float room) {
        float total = -CHIP_GAP, widest = 0;
        for (String o : ch.options) {
            total += chipWidth(o) + CHIP_GAP;
            widest = Math.max(widest, chipWidth(o));
        }
        return total <= room ? ch.options.length : Math.max(1, (int) ((room + CHIP_GAP) / (widest + CHIP_GAP)));
    }

    /** A row of chips; a long list goes on over more rows, every chip the same size and still readable. */
    private float drawChoice(GuiGraphics ctx, double mX, double mY, Setting.Choice ch, float x, float y, float w, float top, float bottom, float a) {
        float h = 42 + (ch.rows - 1) * (CHIP_H + CHIP_GAP), room = w - 20;
        pane(ctx, x, y, w, h, 6, alpha(CARD, a));
        text(ctx, ch.name, x + 10, y + 7, textAlpha(TEXT, a), 1, false);
        int columns = choiceColumns(ch, room);
        float cx = x + 10, cy = y + 20, even = (room - CHIP_GAP * (columns - 1)) / columns;
        for (int i = 0; i < ch.options.length; i++) {
            String o = ch.options[i];
            float cw = ch.rows > 1 ? even : chipWidth(o), chipY = cy;
            boolean sel = ch.is(o), hv = hovered(mX, mY, cx, chipY, cw, CHIP_H);
            pane(ctx, cx, chipY, cw, CHIP_H, 5, alpha(sel ? ACCENT_DARK : hv ? CARD_HOVER : CHIP, a));
            int chipText = textAlpha(sel ? 0xFF0B1A0E : SUBTEXT, a);
            if (!ch.fontNames || !net.slimeclient.lyrics.LyricsPreview.name(ctx, o, cx + cw / 2, chipY + CHIP_H / 2, cw - 6, chipText)) centeredText(ctx, o, cx + cw / 2, chipY + 4, chipText, 0.75f, false);
            if (settingsModule != null) clippedHit(cx, chipY, cw, CHIP_H, top, bottom, b -> { ch.set(o); ConfigManager.save(); });
            cx += cw + CHIP_GAP;
            if ((i + 1) % columns == 0) {
                cx = x + 10;
                cy += CHIP_H + CHIP_GAP;
            }
        }
        return y + h + 4;
    }

    private static final int[] SWATCHES = {0xFF7CFF6B, 0xFF3FA2FF, 0xFFFF4DD8, 0xFFFFC94D, 0xFFFF5D5D, 0xFFB47CFF, 0xFF4DFFE0, 0xFFFF9F43,
            0xFFFFFFFF, 0xFF101512};

    /** Colour row: a swatch that opens a picker with hue / saturation / brightness (/ opacity) bars, rainbow and swatches. */
    private float drawColor(GuiGraphics ctx, double mX, double mY, Setting.Color col, float x, float y, float w, float top, float bottom, float a) {
        float open = col.open.to(col.expanded ? 1 : 0), h = 26 + open * (col.hasAlpha ? 122 : 106);
        pane(ctx, x, y, w, h, 6, alpha(CARD, a));
        text(ctx, col.name, x + 10, y + 9, textAlpha(TEXT, a), 1, false);
        float sx = x + w - 40;
        roundRect(ctx, sx - 1, y + 6, 32, 14, 4, alpha(0xFF2A332E, a));
        roundRect(ctx, sx, y + 7, 30, 12, 3.5f, alpha(col.argb() | 0xFF000000, a));
        if (col.rainbow) centeredText(ctx, "RGB", sx + 15, y + 9.5f, textAlpha(0xFF0B1A0E, a), 0.6f, false);
        if (settingsModule != null) clippedHit(x, y, w, 26, top, bottom, b -> col.expanded = !col.expanded);
        if (open > 0.02f) {
            float bx = x + 10, bw = w - 20, by = y + 30;
            String[] labels = col.hasAlpha ? new String[]{"Hue", "Saturation", "Brightness", "Opacity"} : new String[]{"Hue", "Saturation", "Brightness"};
            for (int i = 0; i < labels.length; i++) {
                float rowY = by + i * 16;
                text(ctx, labels[i], bx, rowY + 1, textAlpha(SUBTEXT, a * open), 0.65f, false);
                float tx = bx + 52, tw = bw - 52;
                // the bar: a few segments painted across its range
                int seg = 24;
                for (int k = 0; k < seg; k++) {
                    float f = (k + 0.5f) / seg;
                    int c = switch (i) {
                        case 0 -> col.hueAt(f);
                        case 1 -> col.with(col.hue(), f, Math.max(0.35f, col.bri()));
                        case 2 -> col.with(col.hue(), col.sat(), f);
                        default -> lerpColor(0xFF1A1F1C, col.argb() | 0xFF000000, f);
                    };
                    roundRect(ctx, tx + tw * k / seg, rowY + 1, tw / seg + 0.6f, 6, 0, alpha(c, a * open));
                }
                Setting.Slidable sl = col.channel(i);
                float pct = (float) sl.percent();
                roundRect(ctx, tx + tw * pct - 2, rowY - 1, 4, 10, 2, alpha(0xFFFFFFFF, a * open));
                if (settingsModule != null && open > 0.9f) clippedHit(tx - 3, rowY - 3, tw + 6, 14, top, bottom, b -> {
                    colorDrag = col;
                    dragging = sl;
                    dragX = tx;
                    dragW = tw;
                });
            }
            float ry = by + labels.length * 16 + 2;
            // rainbow toggle + swatches
            float rt = col.rainbow ? 1 : 0;
            text(ctx, "Rainbow", bx, ry + 4, textAlpha(TEXT, a * open), 0.75f, false);
            toggle(ctx, bx + 44, ry + 1, rt, a * open);
            if (settingsModule != null && open > 0.9f) clippedHit(bx, ry, 74, 14, top, bottom, b -> { col.rainbow = !col.rainbow; ConfigManager.save(); });
            float swx = bx + 86, sws = Math.min(12, (bw - 86) / SWATCHES.length - 3);
            for (int sw : SWATCHES) {
                roundRect(ctx, swx, ry + 1, sws, sws, sws / 2, alpha(sw, a * open));
                if (settingsModule != null && open > 0.9f) clippedHit(swx, ry + 1, sws, sws, top, bottom, b -> {
                    col.set((col.argb() & 0xFF000000) | (sw & 0xFFFFFF));
                    net.slimeclient.util.RecentColors.use(sw);
                    ConfigManager.save();
                });
                swx += sws + 3;
            }
            // your most used colours (shared with the launcher and every game version)
            int[] recent = net.slimeclient.util.RecentColors.top();
            float rcy = ry + 18;
            text(ctx, "Most used", bx, rcy + 3, textAlpha(SUBTEXT, a * open), 0.65f, false);
            if (recent.length == 0) text(ctx, "Pick colours – they show up here", bx + 52, rcy + 3, textAlpha(0xFF56625A, a * open), 0.6f, false);
            float rcx = bx + 52;
            for (int rc : recent) {
                if ((col.argb() & 0xFFFFFF) == (rc & 0xFFFFFF)) roundOutline(ctx, rcx - 1.5f, rcy - 0.5f, 15, 15, 7.5f, 1, alpha(0xFFFFFFFF, a * open));
                roundRect(ctx, rcx, rcy + 1, 12, 12, 6, alpha(rc, a * open));
                if (settingsModule != null && open > 0.9f) clippedHit(rcx, rcy + 1, 12, 12, top, bottom, b -> {
                    col.rainbow = false;
                    col.set((col.argb() & 0xFF000000) | (rc & 0xFFFFFF));
                    net.slimeclient.util.RecentColors.use(rc);
                    ConfigManager.save();
                });
                rcx += 16;
            }
        }
        return y + h + 4;
    }


    private static final int[] PALETTE = {0xFF7CFF6B, 0xFF3FA2FF, 0xFFFF4DD8, 0xFFFFC94D, 0xFFFF5D5D,
            0xFFB47CFF, 0xFF4DFFE0, 0xFFFF9F43, 0xFFFFFFFF, 0xFF8C9A90};
    private static NametagStyle draft;
    /** The colour whose bars are being dragged: counted as used when the mouse lets go. */
    private net.slimeclient.module.setting.Setting.Color colorDrag;
    private boolean nametagSaving;

    private void drawNametag(GuiGraphics ctx, double mX, double mY, float a) {
        SlimeNet.Account acc = SlimeNet.account;
        boolean plus = acc.plus();
        // the nametags bought in the Item Shop are colours here too, Slime+ or not – and they work with every motion
        java.util.List<String> fxIds = new java.util.ArrayList<>(), fxNames = new java.util.ArrayList<>();
        for (int i = 0; i < net.slimeclient.cosmetic.NametagFx.IDS.length; i++) {
            String id = net.slimeclient.cosmetic.NametagFx.IDS[i];
            if (SlimeNet.owns("tag", id, "rare", null)) {
                fxIds.add(id);
                fxNames.add(net.slimeclient.cosmetic.NametagFx.NAMES[i]);
            }
        }
        boolean unlocked = plus || !fxIds.isEmpty();
        if (draft == null) draft = acc.nametag != null ? acc.nametag
                : plus || fxIds.isEmpty() ? NametagStyle.DEFAULT : NametagStyle.DEFAULT.withColor(fxIds.get(0)).withMotion("none");
        drawHeader(ctx, "Nametag", plus ? "Slime+ · every Slime Client player sees your nametag"
                : "Your Item Shop nametags · every Slime Client player sees them", a);
        boolean edit = unlocked && hitsEnabled;
        float ea = unlocked ? a : a * 0.45f; // locked: dimmed

        // save / remove in the header
        float bw = 52, bh = 18, by = py + 14, sx = mx + mw - 14 - bw, rx = sx - bw - 6;
        boolean sh = edit && hovered(mX, mY, sx, by, bw, bh), rh = edit && hovered(mX, mY, rx, by, bw, bh);
        roundRect(ctx, sx, by, bw, bh, 6, alpha(sh ? ACCENT : ACCENT_DARK, ea));
        centeredText(ctx, nametagSaving ? "Saving…" : "Save", sx + bw / 2, by + 5.5f, textAlpha(0xFF0B1A0E, ea), 0.85f, false);
        pane(ctx, rx, by, bw, bh, 6, alpha(rh ? CARD_HOVER : CARD, ea));
        centeredText(ctx, "Remove", rx + bw / 2, by + 5.5f, textAlpha(SUBTEXT, ea), 0.85f, false);
        if (edit && !nametagSaving) {
            hit(sx, by, bw, bh, b -> saveNametag(draft));
            hit(rx, by, bw, bh, b -> saveNametag(null));
        }

        // live preview: your name with the badge, like it appears above your head
        float x = mx + 14, w = mw - 28, top = py + 46, ph2 = 44;
        ctx.fillGradient((int) x, (int) top, (int) (x + w), (int) (top + ph2), alpha(0xFF1A2440, a), alpha(0xFF2C3B5E, a));
        roundOutline(ctx, x, top, w, ph2, 6, 1, alpha(LINE, a));
        String name = minecraft != null ? minecraft.getUser().getName() : "Player";
        float sc = 2f, nw = NametagRenderer.width(font, name, draft.bold()) * sc;
        var m = ctx.pose();
        m.pushMatrix();
        m.translate(x + (w - 80) / 2 - nw / 2, top + ph2 / 2 - 8);
        m.scale(sc, sc);
        net.slimeclient.cosmetic.NametagFx.Tex slimeFx = NametagRenderer.fx(name, draft);
        if (slimeFx != null) {
            // an Item Shop effect: its drawn frames, a slice per letter moved by the motion (like above your head)
            float half = slimeFx.halfWidth();
            var fxSheet = slimeFx.sheet;
            for (float[] q : net.slimeclient.cosmetic.NametagFx.slices(slimeFx, draft, NametagRenderer.time(), 0)) {
                int u0 = Math.round(q[4] * fxSheet.width()), v0 = Math.round(q[5] * fxSheet.height()), u1 = Math.round(q[6] * fxSheet.width()), v1 = Math.round(q[7] * fxSheet.height());
                if (u1 > u0) texture(ctx, (ResourceLocation) slimeFx.id, q[0] + half, q[1], q[2] - q[0], q[3] - q[1], u0, v0, u1 - u0, v1 - v0, fxSheet.width(), fxSheet.height(), a);
            }
            nw = slimeFx.sheet.textW() * sc;
        } else {
            ctx.fill(-2, -1, (int) (nw / sc) + 2, 9, alpha(0x40000000, a));
            NametagRenderer.renderGui(ctx, name, draft, 0, 0, a);
        }
        texture(ctx, net.slimeclient.cosmetic.Badges.mine().tex(), nw / sc + 3.5f, -0.5f, 8, 8, 0, net.slimeclient.cosmetic.Badges.mine().frame() * 32, 32, 32, 32, net.slimeclient.cosmetic.Badges.mine().frames() * 32, a);
        m.popMatrix();

        // colour effects and motions as chips
        float y = top + ph2 + 8;
        // your badge, the logo next to your name: every badge you have (Beta, Bug Hunter, Designer, Partner from the owner)
        text(ctx, "BADGE", x, y, textAlpha(0xFF56625A, a), 0.6f, false);
        y = chips(ctx, mX, mY, x, y + 8, w, net.slimeclient.cosmetic.Badges.ownedIds(), net.slimeclient.cosmetic.Badges.ownedNames(),
                net.slimeclient.cosmetic.Badges.mine().id(), a, hitsEnabled, v -> net.slimeclient.net.SlimeExtras.setBadge(v, err -> {
                    if (err != null) notice(err, true);
                }));
        y += 2;
        text(ctx, "COLOR", x, y, textAlpha(0xFF56625A, a), 0.6f, false);
        // Chromatic is the reward for owning every ULTRA item
        boolean chroma = Cosmetics.ownsAllUltra();
        java.util.List<String> colorIds = new java.util.ArrayList<>(fxIds), colorNames = new java.util.ArrayList<>(fxNames);
        if (plus) {
            colorIds.addAll(java.util.List.of(NametagStyle.COLORS));
            for (String cn : NametagStyle.COLOR_NAMES) colorNames.add(cn);
            if (!chroma) colorNames.set(colorNames.size() - 1, "Chromatic · all ULTRA");
        } else if (unlocked) {
            colorIds.add("+plus");
            colorNames.add("More colours · Slime+");
        }
        y = chips(ctx, mX, mY, x, y + 8, w, colorIds.toArray(new String[0]), colorNames.toArray(new String[0]), draft.color(), ea, edit, v -> {
            if (v.equals("+plus")) openPlus();
            else if (v.equals("chromatic") && !chroma) notice("Own all 5 ULTRA items to unlock Chromatic", true);
            else draft = draft.withColor(v);
        });
        text(ctx, "MOTION", x, y + 2, textAlpha(0xFF56625A, a), 0.6f, false);
        y = chips(ctx, mX, mY, x, y + 10, w, NametagStyle.MOTIONS, NametagStyle.MOTION_NAMES, draft.motion(), ea, edit, v -> draft = draft.withMotion(v));

        // colours, bold and speed
        y += 4;
        text(ctx, "COLOR 1", x, y, textAlpha(0xFF56625A, a), 0.6f, false);
        text(ctx, "COLOR 2", x + 118, y, textAlpha(0xFF56625A, a), 0.6f, false);
        swatches(ctx, mX, mY, x, y + 8, draft.c1(), ea, edit, c -> draft = draft.withC1(c));
        swatches(ctx, mX, mY, x + 118, y + 8, draft.c2(), ea, edit, c -> draft = draft.withC2(c));
        // bold + speed live in the preview box's right edge, so they fit on any window size
        float ox = x + w - 72, oy = top + 5;
        text(ctx, "BOLD", ox, oy + 2, textAlpha(0xFF9AA7C0, a), 0.6f, false);
        toggle(ctx, ox + 44, oy, draft.bold() ? 1 : 0, ea);
        if (edit) hit(ox, oy - 2, 66, 15, b -> draft = draft.withBold(!draft.bold()));
        speedButtons(ctx, mX, mY, ox, oy + 19, ea, edit);

        if (!unlocked) {
            // locked: a Slime+ call-to-action on top (a nametag from the Item Shop unlocks the editor too)
            float cw = 200, ch = 66, cx = mx + mw / 2 - cw / 2, cy = py + ph / 2 - ch / 2 + 10;
            glow(ctx, cx, cy, cw, ch, 8, alpha(GOLD, a * 0.6f), 6);
            roundRect(ctx, cx, cy, cw, ch, 8, alpha(0xF2141A10, a));
            roundOutline(ctx, cx, cy, cw, ch, 8, 1, alpha(GOLD, a * 0.8f));
            centeredText(ctx, "Custom nametags are a Slime+ feature", cx + cw / 2, cy + 8, textAlpha(TEXT, a), 0.8f, false);
            centeredText(ctx, "or buy a nametag in the Shop", cx + cw / 2, cy + 18, textAlpha(SUBTEXT, a), 0.65f, false);
            cy += 8;
            boolean gh = hitsEnabled && hovered(mX, mY, cx + 40, cy + 28, cw - 80, 18);
            roundRect(ctx, cx + 40, cy + 28, cw - 80, 18, 6, alpha(gh ? GOLD : 0xFFD9A630, a));
            centeredText(ctx, "Get Slime+", cx + cw / 2, cy + 33.5f, textAlpha(0xFF2A1A00, a), 0.85f, false);
            hit(cx + 40, cy + 28, cw - 80, 18, b -> openPlus());
        }
    }

    /** A wrapping row of selectable chips; returns the y below the last row. */
    private float chips(GuiGraphics ctx, double mX, double mY, float x, float y, float w, String[] ids, String[] names,
                        String selected, float a, boolean edit, java.util.function.Consumer<String> pick) {
        float cx = x, h = 16;
        for (int i = 0; i < ids.length; i++) {
            float cw = width(names[i]) * 0.8f + 14;
            if (cx + cw > x + w) {
                cx = x;
                y += h + 4;
            }
            boolean sel = ids[i].equals(selected), hov = edit && hovered(mX, mY, cx, y, cw, h);
            pane(ctx, cx, y, cw, h, 6, alpha(sel ? 0x38000000 | (ACCENT & 0xFFFFFF) : hov ? CARD_HOVER : CARD, a));
            roundOutline(ctx, cx, y, cw, h, 6, 1, alpha(sel ? ACCENT : LINE, a));
            centeredText(ctx, names[i], cx + cw / 2, y + 4.5f, textAlpha(sel ? TEXT : SUBTEXT, a), 0.8f, false);
            final String id = ids[i];
            if (edit) hit(cx, y, cw, h, b -> pick.accept(id));
            cx += cw + 4;
        }
        return y + h + 4;
    }

    private void swatches(GuiGraphics ctx, double mX, double mY, float x, float y, int current, float a, boolean edit,
                          java.util.function.IntConsumer pick) {
        for (int i = 0; i < PALETTE.length; i++) {
            float sx = x + (i % 5) * 21, sy = y + (i / 5) * 13;
            boolean sel = (PALETTE[i] & 0xFFFFFF) == (current & 0xFFFFFF);
            if (sel) roundOutline(ctx, sx - 1.5f, sy - 1.5f, 18, 13, 3, 1, alpha(0xFFFFFFFF, a));
            roundRect(ctx, sx, sy, 15, 10, 2, alpha(PALETTE[i], a));
            final int c = PALETTE[i];
            if (edit) hit(sx, sy, 15, 10, b -> {
                net.slimeclient.util.RecentColors.use(c);
                pick.accept(c);
            });
        }
        int[] recent = net.slimeclient.util.RecentColors.top();
        for (int i = 0; i < recent.length; i++) {
            float sx = x + i * 21, sy = y + 27;
            boolean sel = (recent[i] & 0xFFFFFF) == (current & 0xFFFFFF);
            if (sel) roundOutline(ctx, sx - 1.5f, sy - 1.5f, 18, 13, 3, 1, alpha(0xFFFFFFFF, a));
            roundRect(ctx, sx, sy, 15, 10, 5, alpha(recent[i], a));
            final int c = recent[i];
            if (edit) hit(sx, sy, 15, 10, b -> {
                net.slimeclient.util.RecentColors.use(c);
                pick.accept(c);
            });
        }
    }

    private void speedButtons(GuiGraphics ctx, double mX, double mY, float x, float y, float a, boolean edit) {
        String v = String.format(Locale.ROOT, "%.2fx", draft.speed());
        pane(ctx, x, y, 14, 14, 4, alpha(CARD, a));
        pane(ctx, x + 52, y, 14, 14, 4, alpha(CARD, a));
        centeredText(ctx, "-", x + 7, y + 3.5f, textAlpha(TEXT, a), 1, false);
        centeredText(ctx, "+", x + 59, y + 3.5f, textAlpha(TEXT, a), 1, false);
        centeredText(ctx, v, x + 33, y + 4, textAlpha(ACCENT, a), 0.75f, false);
        if (edit) {
            hit(x, y, 14, 14, b -> draft = draft.withSpeed(Math.max(0.25f, draft.speed() - 0.25f)));
            hit(x + 52, y, 14, 14, b -> draft = draft.withSpeed(Math.min(3f, draft.speed() + 0.25f)));
        }
    }

    private void saveNametag(NametagStyle style) {
        if (!SlimeNet.configured()) {
            notice("Start Minecraft from the Slime launcher to save", true);
            return;
        }
        nametagSaving = true;
        SlimeNet.setNametag(style, err -> {
            nametagSaving = false;
            if (err != null) notice(err, true);
            else {
                if (style == null) draft = NametagStyle.DEFAULT;
                notice(style == null ? "Custom nametag removed" : "Nametag saved – everyone sees it now", false);
            }
        });
    }

    // ------------------------------------------------------------------ cosmetics & shop
    private static String points(int p) {
        return String.format(Locale.US, "%,d", p);
    }

    /**
     * The wardrobe (only what you own, to wear) or the Item Shop (today's items, to buy): the same page with the same
     * preview and tabs, a different list.
     */
    private void drawCosmetics(GuiGraphics ctx, double mX, double mY, float a, boolean shop) {
        if (shop) {
            long left = Math.max(0, SlimeNet.account.shopResetsAt - System.currentTimeMillis()) / 60000;
            drawHeader(ctx, "Item Shop", SlimeNet.account.shop == null ? "Unlock cosmetics with Slimepoints"
                    : "New items every day · next in " + (left >= 60 ? left / 60 + "h " + left % 60 + "m" : left + "m"), a);
        } else {
            drawHeader(ctx, "Wardrobe", "Everything you own · get more in the Item Shop", a);
        }

        float top = py + 46, bottom = py + ph - 12;
        float bx = mx + 14, bw = 112, bh = bottom - top;
        pane(ctx, bx, top, bw, bh, 8, alpha(CARD, a));
        roundOutline(ctx, bx, top, bw, bh, 8, 1, alpha(LINE, a));
        LocalPlayer player = minecraft != null ? minecraft.player : null;
        float slimeCapri = tab == Cosmetics.Type.COMPANION && "capri".equals(Cosmetics.companion) ? 22 : 0;
        float rowY = bottom - 24 - slimeCapri;
        if (player != null) {
            if (!draggingPreview && System.currentTimeMillis() - lastPreviewDrag > 2500) previewYaw += 0.35f;
            // the 3D model ignores GUI layering, so hide it while the purchase dialog is up
            if (modalAnim.value < 0.02f) drawPlayer(ctx, bx + bw / 2, top + (rowY - top) * 0.58f, Math.min(42, (rowY - top) * 0.29f), player);
            centeredText(ctx, player.getName().getString(), bx + bw / 2, rowY - 22, textAlpha(TEXT, a), 1, true);
            centeredText(ctx, "Drag to rotate", bx + bw / 2, rowY - 11, textAlpha(SUBTEXT, a), 0.65f, false);
            hit(bx, top, bw, rowY - top, b -> draggingPreview = true);
        } else {
            centeredText(ctx, "Join a world", bx + bw / 2, top + (rowY - top) / 2 - 6, textAlpha(SUBTEXT, a), 0.8f, false);
            centeredText(ctx, "to preview", bx + bw / 2, top + (rowY - top) / 2 + 3, textAlpha(SUBTEXT, a), 0.8f, false);
        }
        // bottom row of the preview card: "Design on Back" (shields), "Pet on Left Side" (pets), else "Cape on Elytra"
        ctx.fill((int) bx + 8, (int) rowY - 1, (int) (bx + bw) - 8, (int) rowY, alpha(LINE, a));
        boolean shieldRow = tab == Cosmetics.Type.SHIELD, petRow = tab == Cosmetics.Type.COMPANION, deathRow = tab == Cosmetics.Type.DEATH,
                wingRow = tab == Cosmetics.Type.WINGS;
        float et = shieldRow ? shieldBackAnim.to(Cosmetics.shieldBothSides ? 1 : 0)
                : petRow ? petSideAnim.to(Cosmetics.companionLeft ? 1 : 0)
                : wingRow ? wingSizeAnim.to(Cosmetics.wingsSmall ? 1 : 0) : elytraAnim.to(Cosmetics.capeOnElytra ? 1 : 0);
        String rowLabel = deathRow ? "Preview on Me" : shieldRow ? "Design on Back" : petRow ? "Pet on Left Side" : wingRow ? "Small Wings" : "Cape on Elytra";
        text(ctx, rowLabel, bx + 9, rowY + 9, textAlpha(lerpColor(SUBTEXT, TEXT, et), a), 0.72f, false);
        if (deathRow) centeredText(ctx, "\u25B6", bx + bw - 17, rowY + 8.5f, textAlpha(ACCENT, a), 0.85f, false);
        else toggle(ctx, bx + bw - 29, rowY + 6.5f, et, a);
        hit(bx, rowY, bw, 24, b -> {
            if (deathRow) {
                // closes the menu and plays the selected effect a few blocks in front of you
                net.slimeclient.cosmetic.DeathFxRenderer.previewSelf();
                return;
            }
            if (shieldRow) Cosmetics.shieldBothSides = !Cosmetics.shieldBothSides;
            else if (petRow) Cosmetics.companionLeft = !Cosmetics.companionLeft;
            else if (wingRow) Cosmetics.wingsSmall = !Cosmetics.wingsSmall;
            else Cosmetics.capeOnElytra = !Cosmetics.capeOnElytra;
            Cosmetics.commit();
        });

        if (slimeCapri > 0) {
            // Capri is your pet: whether she talks (voice, speech bubble, chat lines)
            float cy = rowY + 24;
            ctx.fill((int) bx + 8, (int) cy - 1, (int) (bx + bw) - 8, (int) cy, alpha(LINE, a));
            float ct = capriAnim.to(Cosmetics.capriTalks ? 1 : 0);
            text(ctx, "Capri Talks", bx + 9, cy + 8, textAlpha(lerpColor(SUBTEXT, TEXT, ct), a), 0.72f, false);
            toggle(ctx, bx + bw - 29, cy + 5.5f, ct, a);
            hit(bx, cy, bw, bottom - cy, b -> {
                Cosmetics.capriTalks = !Cosmetics.capriTalks;
                Cosmetics.save();
            });
        }

        // tabs – each segment is as wide as its label so all four fit on narrow screens
        float gx = bx + bw + 12, gw = px + pw - 14 - gx;
        Cosmetics.Type[] types = Cosmetics.Type.values();
        float th = 18, raw = 0;
        for (Cosmetics.Type t : types) raw += width(t.label);
        // the labels shrink a little when all tabs don't fit at the usual size
        float ts = Math.min(0.8f, (gw - 4 - types.length * 6) / raw), labels = raw * ts;
        float pad = Math.max(4, (gw - 4 - labels) / types.length);
        float[] segX = new float[types.length + 1];
        segX[0] = gx + 2;
        for (int i = 0; i < types.length; i++) segX[i + 1] = segX[i] + width(types[i].label) * ts + pad;
        float tw = segX[types.length] - gx + 2;
        float tsel = tabAnim.to(tab.ordinal());
        int lo = (int) Math.floor(tsel), hi = Math.min(types.length - 1, lo + 1);
        float f = tsel - lo;
        float selX = segX[lo] + (segX[hi] - segX[lo]) * f;
        float selW = (segX[lo + 1] - segX[lo]) + ((segX[hi + 1] - segX[hi]) - (segX[lo + 1] - segX[lo])) * f;
        pane(ctx, gx, top, tw, th, 6, alpha(CARD, a));
        roundRect(ctx, selX, top + 2, selW, th - 4, 5, alpha(0x38000000 | (ACCENT & 0xFFFFFF), a));
        for (Cosmetics.Type t : types) {
            int i = t.ordinal();
            float d = Math.min(1, Math.abs(tsel - i));
            centeredText(ctx, t.label, (segX[i] + segX[i + 1]) / 2, top + 6, textAlpha(lerpColor(TEXT, SUBTEXT, d), a), ts, false);
            hit(segX[i], top, segX[i + 1] - segX[i], th, b -> switchTab(t));
        }
        // Slime+ button in the header
        SlimeNet.Account acc = SlimeNet.account;
        float sw = 72, sx = px + pw - 14 - sw, sy = py + 14;
        if (!acc.plus()) {
            boolean sh = hovered(mX, mY, sx, sy, sw, 18);
            float h = noneHover.to(sh ? 1 : 0);
            if (h > 0.01f) glow(ctx, sx, sy, sw, 18, 6, alpha(GOLD, a * h * 0.6f), 4);
            roundRect(ctx, sx, sy, sw, 18, 6, alpha(lerpColor(0x30FFC94D, 0x60FFC94D, h), a));
            roundOutline(ctx, sx, sy, sw, 18, 6, 1, alpha(GOLD, a * (0.5f + 0.5f * h)));
            texture(ctx, Cosmetics.BADGE_PLUS, sx + 7, sy + 5, 8, 8, 0, 0, 32, 32, 32, 32, a);
            text(ctx, "Get Slime+", sx + 19, sy + 5.5f, textAlpha(GOLD, a), 0.85f, false);
            hit(sx, sy, sw, 18, b -> openPlus());
        } else {
            texture(ctx, Cosmetics.BADGE_PLUS, sx + 7, sy + 5, 8, 8, 0, 0, 32, 32, 32, 32, a);
            text(ctx, "Slime+ active", sx + 19, sy + 5.5f, textAlpha(GOLD, a), 0.85f, true);
        }

        List<Cosmetics.Entry> list = new java.util.ArrayList<>(tab.shown());
        // the wardrobe lists what you own; the shop what is for sale today (what you have shows as owned)
        if (shop) list.removeIf(en -> en.exclusive() || !SlimeNet.account.inShop(tab.key, en.id()));
        else list.removeIf(en -> !en.owned());
        String selected = Cosmetics.selected(tab);
        // the versions of what you wear: bought once, chosen here
        Cosmetics.Entry worn = tab.find(selected);
        List<Cosmetics.Entry> versions = shop || worn == null || !worn.owned() ? List.of() : worn.versions();
        if (!versions.isEmpty()) {
            // chips of equal width across the grid, however many versions there are
            float vy = top + th + 6, cw = (gw - 5 * (versions.size() - 1)) / versions.size(), vx = gx;
            for (Cosmetics.Entry v : versions) {
                boolean on = v.id().equals(selected);
                roundRect(ctx, vx, vy, cw, 17, 6, alpha(on ? 0x50000000 | (v.accent() & 0xFFFFFF) : CARD, a));
                roundOutline(ctx, vx, vy, cw, 17, 6, 1, alpha(on ? v.accent() : LINE, a));
                centeredText(ctx, v.version(), vx + cw / 2, vy + 5.5f, textAlpha(on ? TEXT : SUBTEXT, a), 0.72f, false);
                float at = vx;
                hit(at, vy, cw, 17, b -> Cosmetics.select(tab, v.id()));
                vx += cw + 5;
            }
        }
        float gTop = top + th + 8 + (versions.isEmpty() ? 0 : 24), gap = 7, cardW = 58, cardH = 82;
        int cols = Math.max(1, (int) ((gw + gap) / (cardW + gap)));
        cardW = (gw - gap * (cols - 1)) / cols;
        int count = list.size() + (shop ? 0 : 1);
        int rows = (count + cols - 1) / cols;
        maxScroll = Math.max(0, rows * (cardH + gap) - gap - (bottom - gTop));
        scrollTarget = Math.max(0, Math.min(maxScroll, scrollTarget));
        float off = scroll.to(scrollTarget);

        ctx.enableScissor((int) gx - 4, (int) gTop - 3, (int) (px + pw), (int) bottom + 2);
        for (int i = 0; i < count; i++) {
            Cosmetics.Entry ent = shop ? list.get(i) : i == 0 ? null : worn(list.get(i - 1), selected);
            String id = ent == null ? "none" : ent.id();
            float x = gx + (i % cols) * (cardW + gap), y = gTop + (i / cols) * (cardH + gap) - off;
            if (y > bottom || y + cardH < gTop - 4) continue;
            boolean owned = ent == null || ent.owned();
            boolean hov = hovered(mX, mY, x, y, cardW, cardH) && mY >= gTop && mY < bottom && hitsEnabled;
            Anim ha = ent == null ? noneHover : ent.hover();
            float h = ha.to(hov ? 1 : 0);
            boolean sel = owned && (id.equals(selected) || (ent == null && (tab.find(selected) == null || !tab.find(selected).owned())));
            int accent = ent == null ? ACCENT : ent.accent();
            float yy = y - h * 1.5f;

            if (sel) glow(ctx, x, yy, cardW, cardH, 7, alpha(accent, a * 0.8f), 4);
            pane(ctx, x, yy, cardW, cardH, 7, alpha(lerpColor(CARD, CARD_HOVER, h), a));
            roundOutline(ctx, x, yy, cardW, cardH, 7, sel ? 1.5f : 1, alpha(sel ? accent : LINE, a));

            float pvTop = yy + 7, pvH = 48, pa = a * (owned ? 1 : 0.4f + 0.25f * h);
            if (ent == null) {
                float cx = x + cardW / 2, cy = pvTop + pvH / 2;
                roundOutline(ctx, cx - 11, cy - 11, 22, 22, 11, 1.5f, alpha(SUBTEXT, a));
                roundRect(ctx, cx - 7, cy - 0.75f, 14, 1.5f, 0.75f, alpha(SUBTEXT, a));
            } else {
                drawPreview(ctx, ent, x, pvTop, cardW, pvH, pa);
            }
            String name = ent == null ? "None" : ent.name();
            String slimeBy = ent == null ? null : net.slimeclient.cosmetic.CustomCapes.by(ent.id());
            centeredText(ctx, name, x + cardW / 2, yy + cardH - (slimeBy != null ? 26 : 23), textAlpha(TEXT, a), 0.75f, false);
            if (slimeBy != null) centeredText(ctx, "by " + slimeBy, x + cardW / 2, yy + cardH - 19, textAlpha(SUBTEXT, a), 0.55f, false);
            if (ent != null && !owned) {
                // price chip
                String price = ent.exclusive() ? ("discord".equals(ent.id()) ? "Discord" : "Slime+") : ent.price() == null ? "Apex Pass" : points(ent.price()) + " SP";
                float cw = width(price) * 0.65f + 10;
                int chip = ent.exclusive() ? GOLD : ACCENT;
                roundRect(ctx, x + cardW / 2 - cw / 2, yy + cardH - 15, cw, 10, 5, alpha(chip & 0x40FFFFFF, a));
                centeredText(ctx, price, x + cardW / 2, yy + cardH - 12.5f, textAlpha(chip, a), 0.65f, false);
                drawLock(ctx, x + 5, yy + 5, alpha(ent.exclusive() ? GOLD : 0xFFB8C2BC, a));
            } else if (shop) {
                centeredText(ctx, "✔ Owned", x + cardW / 2, yy + cardH - 13, textAlpha(ACCENT, a), 0.62f, false);
            } else {
                String rarity = ent == null ? "Default" : ent.rarity().substring(0, 1).toUpperCase(Locale.ROOT) + ent.rarity().substring(1);
                centeredText(ctx, rarity, x + cardW / 2, yy + cardH - 13, textAlpha(ent == null ? SUBTEXT : Cosmetics.rarityColor(ent.rarity()), a), 0.62f, false);
            }
            if (ent != null && ent.limited()) {
                // holiday cosmetics: only in the shop while their holiday runs
                float lw = width("LIMITED") * 0.5f + 8, lx = x + cardW / 2 - lw / 2;
                roundRect(ctx, lx, yy + 3, lw, 8, 4, alpha(0xFFFF3D6E, a));
                centeredText(ctx, "LIMITED", x + cardW / 2, yy + 4.6f, textAlpha(0xFFFFFFFF, a), 0.5f, true);
            }
            if (sel) {
                roundRect(ctx, x + cardW - 13, yy + 4, 9, 9, 4.5f, alpha(accent, a));
                roundRect(ctx, x + cardW - 10.25f, yy + 6.75f, 3.5f, 3.5f, 1.75f, alpha(0xFF0B1A0E, a));
            }
            final Cosmetics.Entry e = ent;
            clippedHit(x, y, cardW, cardH, gTop, bottom, b -> {
                if (e == null || e.owned()) Cosmetics.select(tab, id);
                else if (e.exclusive() && !"discord".equals(e.id())) openPlus();
                else if (e.price() == null) net.slimeclient.gui.RewardsScreen.open(this); // Apex Pass only
                else openBuy(e);
            });
        }
        ctx.disableScissor();
        if (list.isEmpty()) {
            // an empty tab: say why, and where to go
            float ey = gTop + (shop ? 30 : cardH + gap + 24);
            centeredText(ctx, shop ? "No " + tab.label.toLowerCase(Locale.ROOT) + " in today's shop" : "You don't own any " + tab.label.toLowerCase(Locale.ROOT) + " yet",
                    gx + gw / 2, ey, textAlpha(SUBTEXT, a), 0.85f, false);
            String go = shop ? "Look at another tab – or come back tomorrow" : "Open the Item Shop →";
            float tw2 = width(go) * 0.75f + 16;
            boolean gh = !shop && hitsEnabled && hovered(mX, mY, gx + gw / 2 - tw2 / 2, ey + 11, tw2, 15);
            if (!shop) pane(ctx, gx + gw / 2 - tw2 / 2, ey + 11, tw2, 15, 6, alpha(gh ? CARD_HOVER : CARD, a));
            centeredText(ctx, go, gx + gw / 2, ey + 15, textAlpha(shop ? 0xFF56625A : ACCENT, a), 0.75f, false);
            if (!shop) hit(gx + gw / 2 - tw2 / 2, ey + 11, tw2, 15, b -> openShop());
        }
        drawScrollbar(ctx, gTop, bottom, off, a);
    }

    /** Switches to the Item Shop page (same tab). */
    private void openShop() {
        for (int i = 0; i < SIDE.length; i++) if (SIDE[i].page == Page.SHOP) selectSide(i);
    }

    /** Card icons that exist as files (hats, back items, deaths rendered from their 3D preview – tools/wardrobe-icons.js). */
    private static final java.util.Map<String, Boolean> ICON_FILE = new java.util.HashMap<>();
    private static boolean hasIconFile(Cosmetics.Entry ent) {
        if (ent.type() != Cosmetics.Type.BANDANA && ent.type() != Cosmetics.Type.WINGS && ent.type() != Cosmetics.Type.DEATH) return false;
        return ICON_FILE.computeIfAbsent(ent.type().key + "/" + ent.id(), k -> {
            try { return net.minecraft.client.Minecraft.getInstance().getResourceManager().getResource(ent.iconTexture()).isPresent(); }
            catch (Throwable t) { return false; }
        });
    }

    public static void drawPreview(GuiGraphics ctx, Cosmetics.Entry ent, float x, float top, float cardW, float pvH, float a) {
        if (ent.icon() || hasIconFile(ent)) {
            // 3D pack cosmetics and auras: an icon rendered from the preview page itself
            float s = Math.min(cardW - 6, pvH + 6);
            texture(ctx, ent.iconTexture(), x + (cardW - s) / 2, top + (pvH - s) / 2, s, s, 0, 0, 128, 128, 128, 128, a);
            return;
        }
        ResourceLocation tex = ent.texture();
        switch (ent.type()) {
            case CAPE -> {
                float w = pvH * 10 / 16f;
                texture(ctx, tex, x + (cardW - w) / 2, top, w, pvH, 4, 4, 40, 64, 256, 128, a);
            }
            case SHIELD -> {
                if ("shaped".equals(ent.kind())) {
                    // shaped mythic shield: its flat preview (the 3D bolt / skull painted in)
                    float sw = pvH * 16 / 24f;
                    texture(ctx, tex, x + (cardW - sw) / 2, top, sw, pvH, 176, 112, 64, 96, 256, 256, a);
                    break;
                }
                if ("blackhole".equals(ent.kind())) {
                    // the round ULTRA shield: its face-on disk
                    float s = Math.min(cardW - 8, pvH);
                    texture(ctx, tex, x + (cardW - s) / 2, top + (pvH - s) / 2, s, s, 0, 64, 128, 128, 256, 256, a);
                    break;
                }
                if ("wheel".equals(ent.kind())) {
                    // the Lucky Wheel: the whole spinning disk
                    float s = Math.min(cardW - 8, pvH);
                    texture(ctx, tex, x + (cardW - s) / 2, top + (pvH - s) / 2, s, s, 1, 65, 126, 126, 256, 256, a);
                    break;
                }
                float w = pvH * 12 / 22f;
                texture(ctx, tex, x + (cardW - w) / 2, top, w, pvH, 4, 4, 48, 88, 256, 256, a);
            }
            case WINGS -> {
                float s = Math.min(cardW / 2 - 2, pvH * 0.9f), cy = top + (pvH - s) / 2;
                mirroredTexture(ctx, tex, x + cardW / 2 - s, cy, s, s, a);
                texture(ctx, tex, x + cardW / 2, cy, s, s, 0, 0, 128, 128, 128, 128, a);
            }
            case COMPANION -> {
                // animated icon rendered from the real model (tools/companion-previews.ps1)
                int frame = (int) ((System.currentTimeMillis() / 80) % 16);
                ResourceLocation icon = ResourceLocation.fromNamespaceAndPath(SlimeClient.MOD_ID, "textures/cosmetic/companion_icon/" + ent.id() + "/" + frame + ".png");
                float s = Math.min(cardW - 6, pvH + 6);
                texture(ctx, icon, x + (cardW - s) / 2, top + (pvH - s) / 2, s, s, 0, 0, 128, 128, 128, 128, a);
            }
            case DEATH -> {
                // the effect's icon (animated for the mythic one)
                float s = Math.min(cardW - 6, pvH + 4);
                texture(ctx, tex, x + (cardW - s) / 2, top + (pvH - s) / 2, s, s, 0, 0, 64, 64, 64, 64, a);
            }
            case BANDANA -> {
                if ("halo".equals(ent.kind()) || "firering".equals(ent.kind())) {
                    // halo / ring of fire: the glowing band, with a flame or spark on it
                    float bw = cardW - 18, bx = x + 9, cy = top + pvH / 2f;
                    texture(ctx, tex, bx, cy - 3, bw, 6, 0, 0, 128, 16, 128, 64, a);
                    if ("firering".equals(ent.kind())) for (int k = 0; k < 4; k++) texture(ctx, tex, bx + 4 + k * (bw - 16) / 3f, cy - 16, 8, 14, 32, 16, 32, 48, 128, 64, a);
                    break;
                }
                float bw = cardW - 14, bx = x + 7, by = top + 12;
                texture(ctx, tex, bx, by, bw, 9, 0, 0, 128, 16, 128, 64, a);
                texture(ctx, tex, x + cardW / 2 - 5, by + 7, 10, 6, 32, 16, 32, 16, 128, 64, a);
                texture(ctx, tex, x + cardW / 2 - 7, by + 11, 6, 20, 0, 16, 32, 48, 128, 64, a);
                texture(ctx, tex, x + cardW / 2 + 1, by + 11, 6, 20, 0, 16, 32, 48, 128, 64, a);
            }
        }
    }

    /** Horizontally flipped 128x128 texture (negative region width flips the UVs, the quad stays front-facing). */
    private static void mirroredTexture(GuiGraphics ctx, ResourceLocation tex, float x, float y, float w, float h, float a) {
        var m = ctx.pose();
        m.pushMatrix();
        m.translate(x, y);
        m.scale(w / 128f, h / 128f);
        ctx.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, tex, 0, 0, 128f, 0f, 128, 128, -128, 128, 128, 128, alpha(0xFFFFFFFF, a));
        m.popMatrix();
    }

    private void drawLock(GuiGraphics ctx, float x, float y, int col) {
        roundOutline(ctx, x + 1.5f, y, 5, 5, 2.5f, 1, col);
        roundRect(ctx, x, y + 3, 8, 6, 1.5f, col);
    }

    /** Opens a module's settings page (used by the dev UI test). */
    public void showSettings(Module mod) {
        openSettings(mod);
    }

    /** The version of this item you wear, or the item. */
    private static Cosmetics.Entry worn(Cosmetics.Entry e, String selected) {
        for (Cosmetics.Entry v : e.versions()) if (v.id().equals(selected)) return v;
        return e;
    }

    public void selectTab(Cosmetics.Type t) {
        switchTab(t);
    }

    /** Opens the purchase dialog for an item, or closes it with null (used by the dev UI test). */
    public void previewBuy(Cosmetics.Entry e) {
        if (e == null) closeModal();
        else openBuy(e);
    }

    private void switchTab(Cosmetics.Type t) {
        if (tab == t) return;
        tab = t;
        scrollTarget = 0;
        scroll.snap(0);
    }

    private void openBuy(Cosmetics.Entry e) {
        buying = shownBuying = e;
        shownEmote = null;
        buyingPlus = shownPlus = false;
    }

    private void openPlus() {
        buying = shownBuying = null;
        shownEmote = null;
        buyingPlus = shownPlus = true;
    }

    /** Opens the purchase dialog for an emote. */
    public void openBuy(net.slimeclient.emote.Emote e) {
        buying = shownBuying = null;
        buyingPlus = shownPlus = false;
        buyingEmote = shownEmote = e;
    }

    private void closeModal() {
        buying = null;
        buyingPlus = false;
        buyingEmote = null;
    }

    private void notice(String msg, boolean error) {
        notice = msg;
        noticeError = error;
        noticeAt = System.currentTimeMillis();
    }

    private void drawPurchase(GuiGraphics ctx, double mX, double mY, float s) {
        float e = Anim.easeOutCubic(s), a = alpha * s;
        roundRect(ctx, mx, py, mw, ph, 12, alpha(0xB0050806, a));
        float w = 214, h = 118, x = mx + mw / 2 - w / 2, y = py + ph / 2 - h / 2 + (1 - e) * 12;
        boolean plus = shownPlus;
        SlimeNet.Account acc = SlimeNet.account;
        int accent = plus ? GOLD : shownBuying != null ? shownBuying.accent() : ACCENT;
        glow(ctx, x, y, w, h, 10, alpha(accent, a * 0.6f), 6);
        roundRect(ctx, x, y, w, h, 10, alpha(0xFA111814, a));
        roundOutline(ctx, x, y, w, h, 10, 1, alpha(accent, a * 0.7f));

        String title, line1, line2;
        int price;
        if (plus) {
            title = "Slime+";
            line1 = "Golden nametag logo, every Slime+ cosmetic";
            line2 = "and 2x Slimepoints while you play.";
            price = acc.plusPrice;
            texture(ctx, Cosmetics.BADGE_PLUS, x + 12, y + 11, 14, 14, 0, 0, 32, 32, 32, 32, a);
        } else if (shownEmote != null) {
            title = "Unlock " + shownEmote.title;
            line1 = "Emote  •  Yours to keep";
            line2 = "Shows up for every Slime Client player.";
            price = shownEmote.price();
            drawLock(ctx, x + 14, y + 13, alpha(accent, a));
        } else {
            Cosmetics.Entry it = shownBuying;
            title = "Unlock " + it.name();
            line1 = it.name() + " " + it.type().key + "  •  " + it.rarity().substring(0, 1).toUpperCase(Locale.ROOT) + it.rarity().substring(1);
            line2 = "Shows up for every Slime Client player.";
            price = it.price();
            drawLock(ctx, x + 14, y + 13, alpha(accent, a));
        }
        text(ctx, title, x + 32, y + 12, textAlpha(plus ? GOLD : TEXT, a), 1.2f, true);
        text(ctx, line1, x + 12, y + 33, textAlpha(SUBTEXT, a), 0.75f, false);
        text(ctx, line2, x + 12, y + 42, textAlpha(SUBTEXT, a), 0.75f, false);

        boolean connected = SlimeNet.configured();
        boolean enough = acc.points >= price;
        // the Item Shop changes every day: only today's items can be bought (Slime+ always)
        boolean stocked = plus || acc.inShop(shownEmote != null ? "emote" : shownBuying.type().key, shownEmote != null ? shownEmote.key : shownBuying.id());
        String bal = connected ? "You have " + points(acc.points) + " SP" : "Start Minecraft from the Slime launcher to shop.";
        text(ctx, bal, x + 12, y + 57, textAlpha(!connected ? 0xFFFFB86B : enough ? ACCENT : 0xFFFF6B6B, a), 0.75f, false);
        if (connected && !stocked) text(ctx, "Not in today's Item Shop - it changes every day.", x + 12, y + 66, textAlpha(0xFFFFB86B, a), 0.7f, false);
        else if (connected && !enough) text(ctx, "Earn +25 SP every 10 min of play, +100 daily.", x + 12, y + 66, textAlpha(0xFF6F7D74, a), 0.7f, false);

        float bh = 20, by2 = y + h - bh - 10, bw2 = (w - 30) / 2;
        // cancel
        boolean ch = hovered(mX, mY, x + 10, by2, bw2, bh);
        float c = modalHover[0].to(ch ? 1 : 0);
        pane(ctx, x + 10, by2, bw2, bh, 6, alpha(lerpColor(CARD, CARD_HOVER, c), a));
        centeredText(ctx, "Cancel", x + 10 + bw2 / 2, by2 + 6, textAlpha(lerpColor(SUBTEXT, TEXT, c), a), 1, false);
        if (modalOpen()) hits.add(new Hit(x + 10, by2, bw2, bh, -1e5f, -1e5f, 1e5f, 1e5f, b -> closeModal()));
        // buy
        boolean can = connected && enough && stocked && !purchasing;
        float bx2 = x + 20 + bw2;
        boolean bhv = can && hovered(mX, mY, bx2, by2, bw2, bh);
        float bb = modalHover[1].to(bhv ? 1 : 0);
        int fill = can ? lerpColor(plus ? 0xFFD9A630 : ACCENT_DARK, plus ? GOLD : ACCENT, bb) : 0xFF26302A;
        roundRect(ctx, bx2, by2, bw2, bh, 6, alpha(fill, a));
        String label = purchasing ? "Buying..." : !connected ? "Offline" : !stocked ? "Not in shop" : enough ? points(price) + " SP" : "Not enough SP";
        centeredText(ctx, label, bx2 + bw2 / 2, by2 + 6, textAlpha(can ? 0xFF0B1A0E : SUBTEXT, a), 1, false);
        if (modalOpen() && can) hits.add(new Hit(bx2, by2, bw2, bh, -1e5f, -1e5f, 1e5f, 1e5f, b -> confirmPurchase()));
        // clicking outside closes the dialog
        if (modalOpen()) hits.add(0, new Hit(mx, py, mw, ph, -1e5f, -1e5f, 1e5f, 1e5f, b -> {
            if (!hovered(lx(lastClickX), ly(lastClickY), x, y, w, h)) closeModal();
        }));
    }

    private boolean modalOpen() {
        return buying != null || buyingPlus || buyingEmote != null;
    }

    private void confirmPurchase() {
        purchasing = true;
        Cosmetics.Entry item = buying;
        boolean plus = buyingPlus;
        net.slimeclient.emote.Emote emote = buyingEmote;
        SlimeNet.buy(plus ? "plus" : emote != null ? "emote" : item.type().key, plus ? null : emote != null ? emote.key : item.id(), err -> {
            purchasing = false;
            if (err != null) {
                notice(err, true);
                return;
            }
            closeModal();
            if (plus) {
                notice("Welcome to Slime+!", false);
            } else if (emote != null) {
                notice(emote.title + " unlocked", false);
            } else {
                Cosmetics.select(item.type(), item.id());
                notice(item.name() + " unlocked and equipped", false);
            }
        });
    }

    private void drawNotice(GuiGraphics ctx) {
        if (notice == null) return;
        float t = (System.currentTimeMillis() - noticeAt) / 1000f;
        if (t > 3.2f) {
            notice = null;
            return;
        }
        float a = alpha * Math.min(1, Math.min(t / 0.2f, (3.2f - t) / 0.4f));
        float w = width(notice) * 0.85f + 20, x = mx + mw / 2 - w / 2, y = py + ph - 26 + (1 - Math.min(1, t / 0.25f)) * 8;
        int col = noticeError ? 0xFFFF6B6B : ACCENT;
        roundRect(ctx, x, y, w, 16, 8, alpha(0xF0111814, a));
        roundOutline(ctx, x, y, w, 16, 8, 1, alpha(col, a));
        centeredText(ctx, notice, x + w / 2, y + 4.5f, textAlpha(col, a), 0.85f, false);
    }


    private void drawPlayer(GuiGraphics ctx, float x, float y, float size, LocalPlayer player) {
        // the entity is drawn into its own box, centred on (x, y); wide enough for spread wings
        var renderer = minecraft.getEntityRenderDispatcher().getRenderer(player);
        var state = renderer.createRenderState(player, 1f);
        if (state instanceof net.minecraft.client.renderer.entity.state.LivingEntityRenderState l) {
            l.bodyRot = 180;
            l.yRot = 0;
            l.xRot = 0;
            l.boundingBoxWidth /= l.scale;
            l.boundingBoxHeight /= l.scale;
            l.scale = 1;
        }
        state.nameTag = null;
        Quaternionf rot = new Quaternionf().rotateZ((float) Math.PI).rotateX((float) Math.toRadians(-8))
                .rotateY((float) Math.toRadians(previewYaw));
        // picture-in-picture ignores the pose stack, so apply the menu's open/close scale by hand
        org.joml.Vector2f at = ctx.pose().transformPosition(x, y, new org.joml.Vector2f());
        float k = ctx.pose().m00();
        x = at.x; y = at.y; size *= k;
        // room for spread wings and a pet flying beside the head
        int hw = Math.round(size * 1.8f), hh = Math.round(size * 1.6f);
        ctx.submitEntityRenderState(state, size, new Vector3f(0, state.boundingBoxHeight / 2f + 0.0625f, 0), rot, null,
                Math.round(x) - hw, Math.round(y) - hh, Math.round(x) + hw, Math.round(y) + hh);
    }

    // ------------------------------------------------------------------ input
    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        return slime$mouseClicked(new MouseButtonEvent(mouseX, mouseY, button), false);
    }

    private boolean slime$mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mouseX = event.x(), mouseY = event.y();
        int button = event.button();
        if (closing) return true;
        double x = lx(mouseX), y = ly(mouseY);
        lastClickX = mouseX;
        lastClickY = mouseY;
        searchFocused = false;
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (h.contains(x, y)) {
                int sounds = net.slimeclient.util.UiSound.played;
                h.action.accept(button);
                if (net.slimeclient.util.UiSound.played == sounds) net.slimeclient.util.UiSound.play(net.slimeclient.util.UiSound.Kind.CLICK);
                if (dragging != null) slime$mouseDragged(event, 0, 0);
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
        double mouseX = event.x(), mouseY = event.y();
        if (barDrag != 0) {
            dragBar(ly(mouseY));
            return true;
        }
        if (dragging != null) {
            dragging.setFromPercent((lx(mouseX) - dragX) / dragW);
            double pct = (lx(mouseX) - dragX) / dragW;
            if (Math.abs(pct - lastTick) > 0.05) {
                lastTick = pct;
                net.slimeclient.util.UiSound.play(net.slimeclient.util.UiSound.Kind.SLIDE);
            }
            return true;
        }
        if (draggingPreview) {
            previewYaw += (float) dx * 2.2f / scale;
            lastPreviewDrag = System.currentTimeMillis();
            return true;
        }
        return super.mouseDragged(event.x(), event.y(), event.button(), dx, dy);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        return slime$mouseReleased(new MouseButtonEvent(mouseX, mouseY, button));
    }

    private boolean slime$mouseReleased(MouseButtonEvent event) {
        double mouseX = event.x(), mouseY = event.y();
        if (dragging != null) ConfigManager.save();
        if (colorDrag != null) net.slimeclient.util.RecentColors.use(colorDrag.argb());
        colorDrag = null;
        dragging = null;
        barDrag = 0;
        if (draggingPreview) lastPreviewDrag = System.currentTimeMillis();
        draggingPreview = false;
        return super.mouseReleased(event.x(), event.y(), event.button());
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (settingsModule != null) {
            settingsTarget = Math.max(0, Math.min(settingsMax, settingsTarget - (float) vertical * 28));
            return true;
        }
        scrollTarget = Math.max(0, Math.min(maxScroll, scrollTarget - (float) vertical * 28));
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scancode, int modifiers) {
        return slime$keyPressed(new KeyEvent(key, scancode, modifiers));
    }

    private boolean slime$keyPressed(KeyEvent event) {
        int keyCode = event.key(), modifiers = event.modifiers();
        if (keyCode == GLFW.GLFW_KEY_RIGHT_SHIFT) {
            onClose();
            return true;
        }
        if (searchFocused) {
            if (keyCode == GLFW.GLFW_KEY_BACKSPACE && !search.isEmpty()) {
                search = (modifiers & GLFW.GLFW_MOD_CONTROL) != 0 ? "" : search.substring(0, search.length() - 1);
                scrollTarget = 0;
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_ESCAPE || keyCode == GLFW.GLFW_KEY_ENTER) {
                searchFocused = false;
                return true;
            }
        } else if (keyCode == GLFW.GLFW_KEY_ESCAPE && modalOpen()) {
            closeModal();
            return true;
        } else if (keyCode == GLFW.GLFW_KEY_ESCAPE && settingsModule != null) {
            settingsModule = null;
            return true;
        }
        return super.keyPressed(event.key(), event.scancode(), event.modifiers());
    }

    @Override
    public boolean charTyped(char c, int modifiers) {
        return slime$charTyped(new CharacterEvent(c, modifiers));
    }

    private boolean slime$charTyped(CharacterEvent event) {
        char chr = (char) event.codepoint();
        if (SIDE[side].page != Page.MODULES || settingsModule != null) return false;
        if (!searchFocused && Character.isLetterOrDigit(chr)) searchFocused = true;
        if (searchFocused && chr >= 32 && search.length() < 16) {
            search += chr;
            scrollTarget = 0;
            return true;
        }
        return false;
    }
}
