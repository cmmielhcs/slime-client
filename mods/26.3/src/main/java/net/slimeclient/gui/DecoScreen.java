package net.slimeclient.gui;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.slimeclient.cosmetic.Cosmetics;
import net.slimeclient.cosmetic.DecoModels;
import net.slimeclient.games.Game;
import net.slimeclient.games.GameSound;
import net.slimeclient.games.Gfx;
import net.slimeclient.hideout.DecoTextures;
import net.slimeclient.hideout.Hideout;
import net.slimeclient.hideout.HideoutDecos;
import net.slimeclient.hideout.HideoutNet;
import net.slimeclient.net.SlimeNet;
import net.slimeclient.util.Render2D;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** 2.43: the decorations you own (click one to place it) and today's deco shop. Opens with the deco key inside a hideout. */
public class DecoScreen extends SlimeScreen {
    private static final int ACCENT = 0xFF7CFF6B, GOLD = 0xFFFFC94D, SOFT = 0xFF8C9A90;
    private static final String[] KINDS = {"all", "trophy", "light", "furniture", "water", "nature", "tech", "fantasy", "music", "fun"};
    private final List<float[]> areas = new ArrayList<>();
    private final List<Runnable> actions = new ArrayList<>();
    private final long openedAt = System.currentTimeMillis();
    private boolean shop;
    private int kind;
    private float open, scroll, scrollMax;
    private long lastNanos, messageAt;
    private String message, sure;

    public DecoScreen() {
        super("Decorations");
        HideoutNet.refresh();
    }

    /** For the dev test. */
    public void shop(boolean on) {
        shop = on;
    }

    private void hit(float x, float y, float w, float h, Runnable r) {
        areas.add(new float[]{x, y, w, h});
        actions.add(r);
    }

    private static String points(int n) {
        return String.format(Locale.US, "%,d SP", n);
    }

    @Override
    protected void drawBackground(GuiGraphicsExtractor ctx) {
        ctx.fill(0, 0, width, height, 0x60050806);
    }

    @Override
    protected void draw(GuiGraphicsExtractor ctx, int mx, int my, float delta) {
        long now = System.nanoTime();
        float dt = lastNanos == 0 ? 0 : Math.min(0.05f, (now - lastNanos) / 1e9f);
        lastNanos = now;
        open = Math.min(1, open + dt * 6);
        areas.clear();
        actions.clear();
        float w = Math.min(width - 16, 470), h = Math.min(height - 16, 300), x = (width - w) / 2, y = (height - h) / 2 + (1 - open) * 12;
        Gfx.glow(ctx, x, y, w, h, 12, Gfx.alpha(ACCENT, 0.2f * open), 14);
        Gfx.round(ctx, x, y, w, h, 12, 0xF20B0F0D);
        Gfx.outline(ctx, x, y, w, h, 12, 1, 0xFF1E2621);
        Gfx.shadowText(ctx, "Decorations", x + 14, y + 10, 0xFFFFFFFF, 1.2f);
        Gfx.text(ctx, HideoutDecos.count() + " / " + Hideout.maxDeco + " placed here · own it once, place it as often as you like", x + 14, y + 24, SOFT, 0.6f);
        float tx = x + w - 14;
        for (int i = 1; i >= 0; i--) {
            String n = i == 0 ? "Owned" : "Today's shop";
            float tw = Gfx.width(n, 0.75f) + 16;
            tx -= tw;
            boolean on = shop == (i == 1), hv = Gfx.in(mx, my, tx, y + 9, tw, 17);
            Gfx.round(ctx, tx, y + 9, tw, 17, 6, on ? 0xFF1E3324 : hv ? 0xFF1F2823 : 0xFF141A16);
            Gfx.center(ctx, n, tx + tw / 2, y + 15, on ? ACCENT : 0xFFC4CEC7, 0.75f);
            boolean to = i == 1;
            hit(tx, y + 9, tw, 17, () -> {
                shop = to;
                scroll = 0;
                sure = null;
            });
            tx -= 5;
        }
        if (shop) Gfx.text(ctx, points(SlimeNet.account.points), tx - Gfx.width(points(SlimeNet.account.points), 0.75f) - 4, y + 15, GOLD, 0.75f);
        float top = y + 38;
        List<DecoModels.Info> list = new ArrayList<>();
        if (shop) {
            JsonObject d = HideoutNet.data;
            if (d != null) for (String k : new String[]{"featured", "daily"}) for (JsonElement e : d.getAsJsonObject("shop").getAsJsonArray(k)) {
                DecoModels.Info i = HideoutNet.info(e.getAsString());
                if (i != null) list.add(i);
            }
            Gfx.text(ctx, "Changes every day at 00:00 UTC. Bigger pictures and a 3D preview are in the launcher's Item Shop.", x + 14, top, SOFT, 0.6f);
            top += 12;
        } else {
            float cx = x + 14;
            for (int i = 0; i < KINDS.length; i++) {
                String n = Character.toUpperCase(KINDS[i].charAt(0)) + KINDS[i].substring(1);
                float cw = Gfx.width(n, 0.65f) + 11;
                boolean on = kind == i, hv = Gfx.in(mx, my, cx, top, cw, 14);
                Gfx.round(ctx, cx, top, cw, 14, 5, on ? 0xFF1E3324 : hv ? 0xFF1F2823 : 0xFF121814);
                Gfx.center(ctx, n, cx + cw / 2, top + 4.8f, on ? ACCENT : 0xFFB8C4BB, 0.65f);
                int k = i;
                hit(cx, top, cw, 14, () -> {
                    kind = k;
                    scroll = 0;
                });
                cx += cw + 3;
            }
            top += 19;
            for (DecoModels.Info i : HideoutNet.decos) if (HideoutNet.owned.contains(i.id()) && (kind == 0 || i.kind().equals(KINDS[kind])) && (!i.clan() || Hideout.clan)) list.add(i);
        }
        float bottom = y + h - 10, vh = bottom - top, gap = 6;
        int cols = Math.max(3, (int) ((w - 28 + gap) / 78));
        float cw = (w - 28 - gap * (cols - 1)) / cols, ch = shop ? 92 : 80;
        int rows = (list.size() + cols - 1) / cols;
        scrollMax = Math.max(0, rows * (ch + gap) - gap - vh);
        scroll = Math.max(0, Math.min(scroll, scrollMax));
        if (list.isEmpty()) Gfx.center(ctx, HideoutNet.decos.isEmpty() ? "Loading…" : "Nothing here yet – look into today's shop.", x + w / 2, top + vh / 2 - 6, SOFT, 0.8f);
        ctx.enableScissor((int) x, (int) top, (int) (x + w), (int) bottom);
        DecoModels.Info over = null;
        for (int i = 0; i < list.size(); i++) {
            float cx = x + 14 + (i % cols) * (cw + gap), cy = top + (i / cols) * (ch + gap) - scroll;
            if (cy + ch < top || cy > bottom) continue;
            boolean hv = Gfx.in(mx, my, cx, cy, cw, ch) && my >= top && my < bottom;
            DecoModels.Info d = list.get(i);
            card(ctx, mx, my, d, cx, cy, cw, ch, hv);
            if (hv) over = d;
            if (!shop && cy + ch / 2 > top && cy + ch / 2 < bottom) hit(cx, Math.max(top, cy), cw, Math.min(bottom, cy + ch) - Math.max(top, cy), () -> {
                if (!Hideout.edit) say("You are visiting – only the owner can change things here.");
                else {
                    HideoutDecos.start(d);
                    show(null);
                }
            });
        }
        ctx.disableScissor();
        if (scrollMax > 0) {
            float th = Math.max(16, vh * vh / (vh + scrollMax));
            Gfx.round(ctx, x + w - 7, top + (vh - th) * scroll / scrollMax, 2.5f, th, 1.25f, 0xFF3A463E);
        }
        if (over != null && !over.desc().isEmpty()) {
            float dw = Math.min(w - 20, Gfx.width(over.desc(), 0.68f) + 16);
            Gfx.round(ctx, x + w / 2 - dw / 2, y + h + 3 > height - 14 ? y + h - 18 : y + h + 3, dw, 14, 5, 0xF6101512);
            Gfx.center(ctx, HideoutScreen.fit(over.desc(), dw - 10, 0.68f), x + w / 2, (y + h + 3 > height - 14 ? y + h - 18 : y + h + 3) + 4.8f, 0xFFD8E0DA, 0.68f);
        }
        if (message != null && System.currentTimeMillis() - messageAt < 3500) {
            float mw = Gfx.width(message, 0.8f) + 20;
            Gfx.round(ctx, x + w / 2 - mw / 2, y + h - 28, mw, 17, 6, 0xF8201A16);
            Gfx.center(ctx, message, x + w / 2, y + h - 23, 0xFFFFE0C0, 0.8f);
        }
    }

    private void say(String s) {
        message = s;
        messageAt = System.currentTimeMillis();
    }

    private void card(GuiGraphicsExtractor ctx, int mx, int my, DecoModels.Info d, float x, float y, float w, float h, boolean hv) {
        int rc = Cosmetics.rarityColor(d.rarity()) | 0xFF000000;
        if (hv) Gfx.glow(ctx, x, y, w, h, 8, Gfx.alpha(rc, 0.4f), 6);
        Gfx.round(ctx, x, y, w, h, 8, hv ? 0xFF18201B : 0xFF111613);
        Gfx.gradient(ctx, x + 2, y + h * 0.45f, w - 4, h * 0.5f, Gfx.alpha(rc, 0), Gfx.alpha(rc, hv ? 0.24f : 0.14f), 10);
        Gfx.outline(ctx, x, y, w, h, 8, 1, Gfx.alpha(rc, hv ? 0.9f : 0.35f));
        float s = Math.min(w - 8, 56) * (hv ? 1.07f : 1);
        Render2D.tinted(ctx, DecoTextures.ICONS, x + (w - s) / 2, y + 30 - s / 2, s, s, d.icon() % 8 * 128, d.icon() / 8 * 128, 128, 128, 1024, rows(), 0xFFFFFFFF);
        Gfx.center(ctx, HideoutScreen.fit(d.name(), w - 6, 0.65f), x + w / 2, y + 61, 0xFFFFFFFF, 0.65f);
        if (!shop) {
            Gfx.center(ctx, d.mount().equals("wall") ? "wall" : d.mount().equals("ceiling") ? "ceiling" : d.rarity(), x + w / 2, y + 70, Gfx.mix(rc, 0xFFFFFFFF, 0.2f), 0.55f);
            return;
        }
        boolean own = HideoutNet.owned.contains(d.id()), ask = d.id().equals(sure);
        if (own) {
            Gfx.center(ctx, "Owned", x + w / 2, y + 77, ACCENT, 0.7f);
            return;
        }
        Gfx.button(ctx, ask ? "Buy it?" : points(d.price()), x + 5, y + h - 19, w - 10, 14, mx, my, ask ? ACCENT : GOLD, ask);
        hit(x + 5, y + h - 19, w - 10, 14, () -> {
            if (!ask) {
                sure = d.id();
                return;
            }
            sure = null;
            HideoutNet.buy(d.id(), err -> {
                say(err != null ? err : d.name() + " is yours now!");
                GameSound.play(err == null ? GameSound.S.COIN : GameSound.S.WALL, 1, 0.7f);
            });
        });
    }

    /** Height of the icon sheet (8 pictures of 128 pixels in a row). */
    private static int rows() {
        int n = 0;
        for (DecoModels.Info i : HideoutNet.decos) n = Math.max(n, i.icon() + 1);
        return (n + 7) / 8 * 128;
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
        scroll = (float) Math.max(0, Math.min(scrollMax, scroll - amount * 30));
        return true;
    }

    @Override
    protected boolean key(int key, int mods) {
        int own = com.mojang.blaze3d.platform.InputConstants.getKey(net.slimeclient.SlimeClient.pingKey.saveString()).getValue();
        if (key == Game.ESC || key == own && System.currentTimeMillis() - openedAt > 250) {
            show(null);
            return true;
        }
        return false;
    }
}
