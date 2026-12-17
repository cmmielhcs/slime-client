package net.slimeclient.gui;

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
    private enum Page { MODULES, COSMETICS, NAMETAG }

    private record SideItem(String label, Module.Category category, Page page) {}

    private record Hit(float x, float y, float w, float h, float cx1, float cy1, float cx2, float cy2, IntConsumer action) {
        boolean contains(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h && mx >= cx1 && mx < cx2 && my >= cy1 && my < cy2;
        }
    }

    private static final SideItem[] SIDE = {
            new SideItem("All Modules", null, Page.MODULES),
            new SideItem("HUD", Module.Category.HUD, Page.MODULES),
            new SideItem("Render", Module.Category.RENDER, Page.MODULES),
            new SideItem("Player", Module.Category.PLAYER, Page.MODULES),
            new SideItem("Wardrobe", null, Page.COSMETICS),
            new SideItem("Nametag", null, Page.NAMETAG),
    };
    private static final ResourceLocation ICON = ResourceLocation.fromNamespaceAndPath(SlimeClient.MOD_ID, "icon.png");
    private static final int PANEL = 0xF50C100E, SIDEBAR = 0xFF090C0A, CARD = 0xFF141A16, CARD_HOVER = 0xFF1A221D, LINE = 0xFF1E2621;
    private static final float SIDE_W = 116;
    private static int lastSide = 0;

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
    private final Anim noneHover = new Anim(0, 18);
    private final List<Hit> hits = new ArrayList<>();

    private boolean closing, hitsEnabled = true;
    private int side = lastSide;
    private String search = "";
    private boolean searchFocused;
    private float scrollTarget, maxScroll;
    private Module settingsModule, shownSettingsModule;
    private Setting.Number dragging;
    private float dragX, dragW;
    private Cosmetics.Type tab = Cosmetics.Type.CAPE;
    private boolean draggingPreview;
    // shop / purchase dialog
    private final Anim modalAnim = new Anim(0, 12);
    private final Anim[] modalHover = {new Anim(0, 18), new Anim(0, 18)};
    private Cosmetics.Entry buying, shownBuying;
    private boolean buyingPlus, shownPlus, purchasing;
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

    public ClickGuiScreen() {
        super(Component.literal(SlimeClient.NAME));
        sideSel.snap(side);
        for (int i = 0; i < sideHover.length; i++) sideHover[i] = new Anim(0, 18);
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
        ConfigManager.save();
        Cosmetics.save();
    }

    @Override
    public void renderBackground(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
        if (minecraft != null && minecraft.level != null) renderBlurredBackground(delta);
        ctx.fillGradient(0, 0, width, height, alpha(0x90040705, alpha), alpha(0xC0040705, alpha));
    }

    // ------------------------------------------------------------------ layout helpers
    private void layout() {
        pw = Math.min(width - 24, 480);
        ph = Math.min(height - 24, 296);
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
        // tighter rows on small windows so the last item never runs into the Edit HUD button
        float step = ph < 250 ? 18 : 21, gap = ph < 250 ? 14 : 18;
        return py + 56 + i * step + (i >= 4 ? gap : 0);
    }

    // ------------------------------------------------------------------ render
    @Override
    public void render(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
        float p = open.to(closing ? 0 : 1);
        if (closing && p < 0.03f) {
            if (minecraft != null) minecraft.setScreen(null);
            return;
        }
        alpha = Math.min(1, p * 1.3f);
        scale = 0.9f + 0.1f * (closing ? Anim.easeOutCubic(p) : Anim.easeOutBack(Math.min(1, p)));
        renderBackground(ctx, mouseX, mouseY, delta);
        layout();
        hits.clear();

        double mX = lx(mouseX), mY = ly(mouseY);
        var m = ctx.pose();
        m.pushPose();
        m.translate(width / 2f, height / 2f, 0);
        m.scale(scale, scale, 1);
        m.translate(-width / 2f, -height / 2f, 0);

        glow(ctx, px, py, pw, ph, 12, alpha(ACCENT, alpha * 0.7f), 10);
        roundRect(ctx, px, py, pw, ph, 12, alpha(PANEL, alpha));
        drawSidebar(ctx, mX, mY);

        float s = settingsAnim.to(settingsModule != null ? 1 : 0);
        if (settingsModule != null) shownSettingsModule = settingsModule;
        SideItem item = SIDE[side];
        boolean modal = buying != null || buyingPlus;
        if (s < 0.999f) {
            hitsEnabled = settingsModule == null && !modal;
            if (item.page == Page.MODULES) drawModules(ctx, mX, mY, alpha * (1 - s));
            else if (item.page == Page.COSMETICS) drawCosmetics(ctx, mX, mY, alpha);
            else drawNametag(ctx, mX, mY, alpha);
            hitsEnabled = true;
        }
        if (s > 0.001f && shownSettingsModule != null) drawSettings(ctx, mX, mY, s);
        float md = modalAnim.to(modal ? 1 : 0);
        m.pushPose();
        m.translate(0, 0, 400); // above everything drawn so far, text included
        if (md > 0.01f) drawPurchase(ctx, mX, mY, md);
        drawNotice(ctx);
        m.popPose();
        m.popPose();
    }

    private void drawSidebar(GuiGraphics ctx, double mX, double mY) {
        roundRect(ctx, px, py, SIDE_W, ph, 12, alpha(SIDEBAR, alpha));
        ctx.fill((int) (px + SIDE_W - 12), (int) py, (int) (px + SIDE_W), (int) (py + ph), alpha(SIDEBAR, alpha));
        ctx.fill((int) (px + SIDE_W), (int) py + 10, (int) (px + SIDE_W) + 1, (int) (py + ph) - 10, alpha(LINE, alpha));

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

        text(ctx, "MODULES", px + 14, py + 46, textAlpha(0xFF56625A, alpha), 0.6f, false);
        text(ctx, "COSMETICS", px + 14, sideY(4) - 12, textAlpha(0xFF56625A, alpha), 0.6f, false);

        float sel = sideSel.to(side);
        int lo = (int) Math.floor(sel), hi = Math.min(SIDE.length - 1, lo + 1);
        float selY = sideY(lo) + (sideY(hi) - sideY(lo)) * (sel - lo);
        roundRect(ctx, px + 8, selY, SIDE_W - 16, 18, 5, alpha(0x247CFF6B, alpha));
        roundRect(ctx, px + 8, selY + 4, 2.5f, 10, 1.25f, alpha(ACCENT, alpha));

        for (int i = 0; i < SIDE.length; i++) {
            float y = sideY(i);
            boolean hov = hovered(mX, mY, px + 8, y, SIDE_W - 16, 18);
            float h = sideHover[i].to(hov ? 1 : 0);
            int col = i == side ? TEXT : lerpColor(SUBTEXT, TEXT, h);
            text(ctx, SIDE[i].label, px + 17 + h * 2, y + 5, textAlpha(col, alpha), 1, false);
            final int idx = i;
            hit(px + 8, y, SIDE_W - 16, 18, b -> selectSide(idx));
        }

        float by = py + ph - 32;
        boolean hov = hovered(mX, mY, px + 10, by, SIDE_W - 20, 20);
        float h = editHover.to(hov ? 1 : 0);
        roundRect(ctx, px + 10, by, SIDE_W - 20, 20, 6, alpha(lerpColor(CARD, 0xFF1F3324, h), alpha));
        roundOutline(ctx, px + 10, by, SIDE_W - 20, 20, 6, 1, alpha(ACCENT, alpha * (0.25f + 0.5f * h)));
        centeredText(ctx, "Edit HUD Layout", px + SIDE_W / 2, by + 6, textAlpha(lerpColor(TEXT, ACCENT, h), alpha), 1, false);
        hit(px + 10, by, SIDE_W - 20, 20, b -> {
            ConfigManager.save();
            if (minecraft != null) minecraft.setScreen(new HudEditorScreen());
        });
    }

    public void selectSide(int idx) {
        if (idx == side) return;
        side = idx;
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
        Module.Category cat = SIDE[side].category;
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
        roundRect(ctx, sx, sy, sw, sh, 6, alpha(CARD, a));
        roundOutline(ctx, sx, sy, sw, sh, 6, 1, alpha(lerpColor(LINE, ACCENT, f), a));
        drawSearchIcon(ctx, sx + 7, sy + 5, alpha(lerpColor(SUBTEXT, ACCENT, f), a));
        boolean caret = searchFocused && (System.currentTimeMillis() / 500) % 2 == 0;
        if (search.isEmpty() && !searchFocused) text(ctx, "Search modules...", sx + 18, sy + 5, textAlpha(0xFF5E6A62, a), 1, false);
        else text(ctx, search + (caret ? "_" : ""), sx + 18, sy + 5, textAlpha(TEXT, a), 1, false);
        hit(sx, sy, sw, sh, b -> searchFocused = true);

        float top = py + 46, bottom = py + ph - 10, left = mx + 14, cw = mw - 28;
        int cols = cw > 300 ? 3 : 2;
        float gap = 8, cardW = (cw - gap * (cols - 1)) / cols, cardH = 60;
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

            if (t > 0.01f) glow(ctx, x, yy, cardW, cardH, 7, alpha(ACCENT, a * t * 0.5f), 3);
            roundRect(ctx, x, yy, cardW, cardH, 7, alpha(lerpColor(CARD, CARD_HOVER, h), a));
            roundOutline(ctx, x, yy, cardW, cardH, 7, 1, alpha(lerpColor(LINE, ACCENT, t * 0.8f), a));

            text(ctx, mod.name, x + 9, yy + 9, textAlpha(TEXT, a), 1, false);
            List<String> desc = wrap(mod.description, cardW - 18, 0.68f);
            for (int l = 0; l < Math.min(2, desc.size()); l++) {
                String line = desc.get(l);
                if (l == 1 && desc.size() > 2) line = line + "...";
                text(ctx, line, x + 9, yy + 21 + l * 7.5f, textAlpha(SUBTEXT, a), 0.68f, false);
            }
            toggle(ctx, x + 9, yy + cardH - 18, t, a);
            text(ctx, mod.isEnabled() ? "Enabled" : "Disabled", x + 33, yy + cardH - 15.5f,
                    textAlpha(lerpColor(SUBTEXT, ACCENT, t), a), 0.7f, false);

            float gx = x + cardW - 20, gy = yy + cardH - 20;
            if (!mod.settings.isEmpty()) {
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

    private void drawSearchIcon(GuiGraphics ctx, float x, float y, int color) {
        roundOutline(ctx, x, y, 6, 6, 3, 1, color);
        roundRect(ctx, x + 5.2f, y + 5.2f, 3, 1.4f, 0.7f, color);
    }

    private void drawScrollbar(GuiGraphics ctx, float top, float bottom, float off, float a) {
        if (maxScroll <= 0) return;
        float track = bottom - top, view = track / (track + maxScroll);
        float bh = Math.max(20, track * view), by = top + (track - bh) * (off / maxScroll);
        roundRect(ctx, px + pw - 6, by, 2.5f, bh, 1.25f, alpha(0x55FFFFFF, a));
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
        m.pushPose();
        m.translate(ox, 0, 0);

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
            float pvw = Math.min(150, w * 0.42f), pvx = x + w - pvw, pvh = Math.min(bottom - top, 120);
            w -= pvw + 10;
            roundRect(ctx, pvx, top, pvw, pvh, 8, alpha(0xFF0A0E0C, a));
            roundOutline(ctx, pvx, top, pvw, pvh, 8, 1, alpha(LINE, a));
            ctx.enableScissor((int) pvx + 1, (int) top + 1, (int) (pvx + pvw) - 1, (int) (top + pvh) - 1);
            mod.drawPreview(ctx, pvx, top, pvw, pvh, a);
            ctx.disableScissor();
            text(ctx, "LIVE PREVIEW", pvx + 8, top + 7, textAlpha(0xFF6F7D74, a), 0.6f, false);
        }

        // the settings list scrolls when it is taller than the panel
        float content = 32;
        for (Setting<?> st : mod.settings) content += st instanceof Setting.Number ? 36 : 30;
        settingsMax = Math.max(0, content - (bottom - top));
        settingsTarget = Math.max(0, Math.min(settingsMax, settingsTarget));
        float off = settingsScroll.to(settingsTarget);
        float y = top - off;
        ctx.enableScissor((int) x - 2, (int) top - 2, (int) (x + w) + 2, (int) bottom + 2);

        // enabled row
        float t = mod.toggleAnim.to(mod.isEnabled() ? 1 : 0);
        roundRect(ctx, x, y, w, 26, 6, alpha(CARD, a));
        text(ctx, "Enabled", x + 10, y + 9, textAlpha(TEXT, a), 1, false);
        toggle(ctx, x + w - 30, y + 7.5f, t, a);
        if (settingsModule != null) clippedHit(x, y, w, 26, top, bottom, b -> mod.toggle());
        y += 32;

        for (Setting<?> st : mod.settings) {
            if (st instanceof Setting.Bool bool) {
                float bt = bool.anim.to(bool.on() ? 1 : 0);
                roundRect(ctx, x, y, w, 26, 6, alpha(CARD, a));
                text(ctx, bool.name, x + 10, y + 9, textAlpha(TEXT, a), 1, false);
                toggle(ctx, x + w - 30, y + 7.5f, bt, a);
                if (settingsModule != null) clippedHit(x, y, w, 26, top, bottom, b -> bool.toggle());
                y += 30;
            } else if (st instanceof Setting.Number num) {
                roundRect(ctx, x, y, w, 32, 6, alpha(CARD, a));
                text(ctx, num.name, x + 10, y + 7, textAlpha(TEXT, a), 1, false);
                String v = num.display();
                text(ctx, v, x + w - 10 - width(v), y + 7, textAlpha(ACCENT, a), 1, false);
                float tx = x + 10, tw = w - 20, ty = y + 21;
                float pct = num.anim.to((float) num.percent());
                roundRect(ctx, tx, ty, tw, 4, 2, alpha(0xFF26302A, a));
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
            }
        }
        ctx.disableScissor();
        if (settingsMax > 0) {
            float track = bottom - top, bh2 = Math.max(20, track * track / (track + settingsMax));
            roundRect(ctx, x + w + 4, top + (track - bh2) * (off / settingsMax), 2.5f, bh2, 1.25f, alpha(0x55FFFFFF, a));
        }
        m.popPose();
    }

    // ------------------------------------------------------------------ nametag (Slime+)
    private static final int[] PALETTE = {0xFF7CFF6B, 0xFF3FA2FF, 0xFFFF4DD8, 0xFFFFC94D, 0xFFFF5D5D,
            0xFFB47CFF, 0xFF4DFFE0, 0xFFFF9F43, 0xFFFFFFFF, 0xFF8C9A90};
    private static NametagStyle draft;
    private boolean nametagSaving;

    private void drawNametag(GuiGraphics ctx, double mX, double mY, float a) {
        SlimeNet.Account acc = SlimeNet.account;
        boolean plus = acc.plus();
        if (draft == null) draft = acc.nametag != null ? acc.nametag : NametagStyle.DEFAULT;
        drawHeader(ctx, "Nametag", "Slime+ · every Slime Client player sees your nametag", a);
        boolean edit = plus && hitsEnabled;
        float ea = plus ? a : a * 0.45f; // locked: dimmed

        // save / remove in the header
        float bw = 52, bh = 18, by = py + 14, sx = mx + mw - 14 - bw, rx = sx - bw - 6;
        boolean sh = edit && hovered(mX, mY, sx, by, bw, bh), rh = edit && hovered(mX, mY, rx, by, bw, bh);
        roundRect(ctx, sx, by, bw, bh, 6, alpha(sh ? ACCENT : ACCENT_DARK, ea));
        centeredText(ctx, nametagSaving ? "Saving…" : "Save", sx + bw / 2, by + 5.5f, textAlpha(0xFF0B1A0E, ea), 0.85f, false);
        roundRect(ctx, rx, by, bw, bh, 6, alpha(rh ? CARD_HOVER : CARD, ea));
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
        m.pushPose();
        m.translate(x + (w - 80) / 2 - nw / 2, top + ph2 / 2 - 8, 0);
        m.scale(sc, sc, 1);
        ctx.fill(-2, -1, (int) (nw / sc) + 2, 9, alpha(0x40000000, a));
        NametagRenderer.renderGui(ctx, name, draft, 0, 0, a);
        texture(ctx, plus ? Cosmetics.BADGE_PLUS : Cosmetics.BADGE, nw / sc + 3.5f, -0.5f, 8, 8, 0, 0, 32, 32, 32, 32, a);
        m.popPose();

        // colour effects and motions as chips
        float y = top + ph2 + 8;
        text(ctx, "COLOR", x, y, textAlpha(0xFF56625A, a), 0.6f, false);
        // Chromatic is the reward for owning every ULTRA item
        boolean chroma = Cosmetics.ownsAllUltra();
        String[] colorNames = NametagStyle.COLOR_NAMES.clone();
        if (!chroma) colorNames[colorNames.length - 1] = "Chromatic · all ULTRA";
        y = chips(ctx, mX, mY, x, y + 8, w, NametagStyle.COLORS, colorNames, draft.color(), ea, edit, v -> {
            if (v.equals("chromatic") && !chroma) notice("Own all 5 ULTRA items to unlock Chromatic", true);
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

        if (!plus) {
            // locked: a Slime+ call-to-action on top
            float cw = 180, ch = 58, cx = mx + mw / 2 - cw / 2, cy = py + ph / 2 - ch / 2 + 10;
            glow(ctx, cx, cy, cw, ch, 8, alpha(GOLD, a * 0.6f), 6);
            roundRect(ctx, cx, cy, cw, ch, 8, alpha(0xF2141A10, a));
            roundOutline(ctx, cx, cy, cw, ch, 8, 1, alpha(GOLD, a * 0.8f));
            centeredText(ctx, "Custom nametags are a Slime+ feature", cx + cw / 2, cy + 10, textAlpha(TEXT, a), 0.8f, false);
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
            roundRect(ctx, cx, y, cw, h, 6, alpha(sel ? 0x387CFF6B : hov ? CARD_HOVER : CARD, a));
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
            if (edit) hit(sx, sy, 15, 10, b -> pick.accept(c));
        }
    }

    private void speedButtons(GuiGraphics ctx, double mX, double mY, float x, float y, float a, boolean edit) {
        String v = String.format(Locale.ROOT, "%.2fx", draft.speed());
        roundRect(ctx, x, y, 14, 14, 4, alpha(CARD, a));
        roundRect(ctx, x + 52, y, 14, 14, 4, alpha(CARD, a));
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

    private void drawCosmetics(GuiGraphics ctx, double mX, double mY, float a) {
        drawHeader(ctx, "Wardrobe", "Equip what you own, unlock the rest with Slimepoints", a);

        float top = py + 46, bottom = py + ph - 12;
        float bx = mx + 14, bw = 112, bh = bottom - top;
        roundRect(ctx, bx, top, bw, bh, 8, alpha(CARD, a));
        roundOutline(ctx, bx, top, bw, bh, 8, 1, alpha(LINE, a));
        LocalPlayer player = minecraft != null ? minecraft.player : null;
        float rowY = bottom - 24;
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
        boolean shieldRow = tab == Cosmetics.Type.SHIELD, petRow = tab == Cosmetics.Type.COMPANION, deathRow = tab == Cosmetics.Type.DEATH;
        float et = shieldRow ? shieldBackAnim.to(Cosmetics.shieldBothSides ? 1 : 0)
                : petRow ? petSideAnim.to(Cosmetics.companionLeft ? 1 : 0) : elytraAnim.to(Cosmetics.capeOnElytra ? 1 : 0);
        String rowLabel = deathRow ? "Preview on Me" : shieldRow ? "Design on Back" : petRow ? "Pet on Left Side" : "Cape on Elytra";
        text(ctx, rowLabel, bx + 9, rowY + 9, textAlpha(lerpColor(SUBTEXT, TEXT, et), a), 0.72f, false);
        if (deathRow) centeredText(ctx, "\u25B6", bx + bw - 17, rowY + 8.5f, textAlpha(ACCENT, a), 0.85f, false);
        else toggle(ctx, bx + bw - 29, rowY + 6.5f, et, a);
        hit(bx, rowY, bw, bottom - rowY, b -> {
            if (deathRow) {
                // closes the menu and plays the selected effect a few blocks in front of you
                net.slimeclient.cosmetic.DeathFxRenderer.previewSelf();
                return;
            }
            if (shieldRow) Cosmetics.shieldBothSides = !Cosmetics.shieldBothSides;
            else if (petRow) Cosmetics.companionLeft = !Cosmetics.companionLeft;
            else Cosmetics.capeOnElytra = !Cosmetics.capeOnElytra;
            Cosmetics.commit();
        });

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
        roundRect(ctx, gx, top, tw, th, 6, alpha(CARD, a));
        roundRect(ctx, selX, top + 2, selW, th - 4, 5, alpha(0x387CFF6B, a));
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

        List<Cosmetics.Entry> list = tab.entries;
        String selected = Cosmetics.selected(tab);
        float gTop = top + th + 8, gap = 7, cardW = 58, cardH = 82;
        int cols = Math.max(1, (int) ((gw + gap) / (cardW + gap)));
        cardW = (gw - gap * (cols - 1)) / cols;
        int count = list.size() + 1;
        int rows = (count + cols - 1) / cols;
        maxScroll = Math.max(0, rows * (cardH + gap) - gap - (bottom - gTop));
        scrollTarget = Math.max(0, Math.min(maxScroll, scrollTarget));
        float off = scroll.to(scrollTarget);

        ctx.enableScissor((int) gx - 4, (int) gTop - 3, (int) (px + pw), (int) bottom + 2);
        for (int i = 0; i < count; i++) {
            Cosmetics.Entry ent = i == 0 ? null : list.get(i - 1);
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
            roundRect(ctx, x, yy, cardW, cardH, 7, alpha(lerpColor(CARD, CARD_HOVER, h), a));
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
            centeredText(ctx, name, x + cardW / 2, yy + cardH - 23, textAlpha(TEXT, a), 0.75f, false);
            if (ent != null && !owned) {
                // price chip
                String price = ent.exclusive() ? ("discord".equals(ent.id()) ? "Discord" : "Slime+") : points(ent.price()) + " SP";
                float cw = width(price) * 0.65f + 10;
                int chip = ent.exclusive() ? GOLD : ACCENT;
                roundRect(ctx, x + cardW / 2 - cw / 2, yy + cardH - 15, cw, 10, 5, alpha(chip & 0x40FFFFFF, a));
                centeredText(ctx, price, x + cardW / 2, yy + cardH - 12.5f, textAlpha(chip, a), 0.65f, false);
                drawLock(ctx, x + 5, yy + 5, alpha(ent.exclusive() ? GOLD : 0xFFB8C2BC, a));
            } else {
                String rarity = ent == null ? "Default" : ent.rarity().substring(0, 1).toUpperCase(Locale.ROOT) + ent.rarity().substring(1);
                centeredText(ctx, rarity, x + cardW / 2, yy + cardH - 13, textAlpha(ent == null ? SUBTEXT : Cosmetics.rarityColor(ent.rarity()), a), 0.62f, false);
            }
            if (sel) {
                roundRect(ctx, x + cardW - 13, yy + 4, 9, 9, 4.5f, alpha(accent, a));
                roundRect(ctx, x + cardW - 10.25f, yy + 6.75f, 3.5f, 3.5f, 1.75f, alpha(0xFF0B1A0E, a));
            }
            final Cosmetics.Entry e = ent;
            clippedHit(x, y, cardW, cardH, gTop, bottom, b -> {
                if (e == null || e.owned()) Cosmetics.select(tab, id);
                else if (e.exclusive() && !"discord".equals(e.id())) openPlus();
                else openBuy(e);
            });
        }
        ctx.disableScissor();
        drawScrollbar(ctx, gTop, bottom, off, a);
    }

    /** Card icons that exist as files (hats, back items, deaths rendered from their 3D preview – tools/wardrobe-icons.js). */
    private static final java.util.Map<String, Boolean> ICON_FILE = new java.util.HashMap<>();
    private static ResourceLocation iconTex(Cosmetics.Entry ent) { return ResourceLocation.fromNamespaceAndPath(SlimeClient.MOD_ID, "textures/cosmetic/icon/" + ent.type().key + "/" + ent.id() + ".png"); }
    private static boolean hasIconFile(Cosmetics.Entry ent) {
        if (ent.type() != Cosmetics.Type.BANDANA && ent.type() != Cosmetics.Type.WINGS && ent.type() != Cosmetics.Type.DEATH) return false;
        return ICON_FILE.computeIfAbsent(ent.type().key + "/" + ent.id(), k -> {
            try { return net.minecraft.client.Minecraft.getInstance().getResourceManager().getResource(iconTex(ent)).isPresent(); }
            catch (Throwable t) { return false; }
        });
    }

    private void drawPreview(GuiGraphics ctx, Cosmetics.Entry ent, float x, float top, float cardW, float pvH, float a) {
        if (hasIconFile(ent)) {
            float s = Math.min(cardW - 6, pvH + 6);
            texture(ctx, iconTex(ent), x + (cardW - s) / 2, top + (pvH - s) / 2, s, s, 0, 0, 128, 128, 128, 128, a);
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
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        com.mojang.blaze3d.systems.RenderSystem.setShaderColor(1, 1, 1, a);
        var m = ctx.pose();
        m.pushPose();
        m.translate(x, y, 0);
        m.scale(w / 128f, h / 128f, 1);
        ctx.blit(tex, 0, 0, 128, 128, 128f, 0f, -128, 128, 128, 128);
        m.popPose();
        com.mojang.blaze3d.systems.RenderSystem.setShaderColor(1, 1, 1, 1);
    }

    private void drawLock(GuiGraphics ctx, float x, float y, int col) {
        roundOutline(ctx, x + 1.5f, y, 5, 5, 2.5f, 1, col);
        roundRect(ctx, x, y + 3, 8, 6, 1.5f, col);
    }

    /** Opens a module's settings page (used by the dev UI test). */
    public void showSettings(Module mod) {
        openSettings(mod);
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
        buyingPlus = shownPlus = false;
    }

    private void openPlus() {
        buying = shownBuying = null;
        buyingPlus = shownPlus = true;
    }

    private void closeModal() {
        buying = null;
        buyingPlus = false;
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
        boolean stocked = plus || acc.inShop(shownBuying.type().key, shownBuying.id());
        String bal = connected ? "You have " + points(acc.points) + " SP" : "Start Minecraft from the Slime launcher to shop.";
        text(ctx, bal, x + 12, y + 57, textAlpha(!connected ? 0xFFFFB86B : enough ? ACCENT : 0xFFFF6B6B, a), 0.75f, false);
        if (connected && !stocked) text(ctx, "Not in today's Item Shop - it changes every day.", x + 12, y + 66, textAlpha(0xFFFFB86B, a), 0.7f, false);
        else if (connected && !enough) text(ctx, "Earn +25 SP every 10 min of play, +100 daily.", x + 12, y + 66, textAlpha(0xFF6F7D74, a), 0.7f, false);

        float bh = 20, by2 = y + h - bh - 10, bw2 = (w - 30) / 2;
        // cancel
        boolean ch = hovered(mX, mY, x + 10, by2, bw2, bh);
        float c = modalHover[0].to(ch ? 1 : 0);
        roundRect(ctx, x + 10, by2, bw2, bh, 6, alpha(lerpColor(CARD, CARD_HOVER, c), a));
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
        return buying != null || buyingPlus;
    }

    private void confirmPurchase() {
        purchasing = true;
        Cosmetics.Entry item = buying;
        boolean plus = buyingPlus;
        SlimeNet.buy(plus ? "plus" : item.type().key, plus ? null : item.id(), err -> {
            purchasing = false;
            if (err != null) {
                notice(err, true);
                return;
            }
            closeModal();
            if (plus) {
                notice("Welcome to Slime+!", false);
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
        float bodyYaw = player.yBodyRot, yaw = player.getYRot(), pitch = player.getXRot();
        float headYaw = player.yHeadRot, prevHeadYaw = player.yHeadRotO;
        player.yBodyRot = 180;
        player.setYRot(180);
        player.setXRot(0);
        player.yHeadRot = 180;
        player.yHeadRotO = 180;
        Quaternionf rot = new Quaternionf().rotateZ((float) Math.PI).rotateX((float) Math.toRadians(-8))
                .rotateY((float) Math.toRadians(previewYaw));
        // auras face the screen: undo the preview's rotation (and its y flip)
        net.slimeclient.cosmetic.CosmeticFeatureRenderer.guiBillboard = new Quaternionf(rot).conjugate().rotateX((float) Math.PI);
        InventoryScreen.renderEntityInInventory(ctx, x, y, size, new Vector3f(0, player.getBbHeight() / 2f + 0.0625f, 0), rot, null, player);
        net.slimeclient.cosmetic.CosmeticFeatureRenderer.guiBillboard = null;
        player.yBodyRot = bodyYaw;
        player.setYRot(yaw);
        player.setXRot(pitch);
        player.yHeadRot = headYaw;
        player.yHeadRotO = prevHeadYaw;
    }

    // ------------------------------------------------------------------ input
    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (closing) return true;
        double x = lx(mouseX), y = ly(mouseY);
        lastClickX = mouseX;
        lastClickY = mouseY;
        searchFocused = false;
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (h.contains(x, y)) {
                h.action.accept(button);
                if (dragging != null) mouseDragged(mouseX, mouseY, button, 0, 0);
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        if (dragging != null) {
            dragging.setFromPercent((lx(mouseX) - dragX) / dragW);
            return true;
        }
        if (draggingPreview) {
            previewYaw += (float) dx * 2.2f / scale;
            lastPreviewDrag = System.currentTimeMillis();
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (dragging != null) ConfigManager.save();
        dragging = null;
        if (draggingPreview) lastPreviewDrag = System.currentTimeMillis();
        draggingPreview = false;
        return super.mouseReleased(mouseX, mouseY, button);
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
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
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
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char chr, int modifiers) {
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
