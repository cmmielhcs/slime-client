package net.slimeclient.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.slimeclient.packmix.PackBrowser;
import net.slimeclient.packmix.PackMixer;
import net.slimeclient.util.Anim;
import net.slimeclient.util.UiSound;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static net.slimeclient.util.Render2D.*;

/**
 * Custom Pick: single textures from any resource pack on Modrinth and CurseForge, without installing the packs. Pick a
 * kind (Gapples, Swords, Crosshair …), filter by colour, material, resolution, animated, 3D model; click a pack's card
 * and that look goes into the Pack Mixer. Made from tools/pack-mixer/PackPickScreen.java.tpl for every version.
 */
public final class PackPickScreen extends Screen {
    private final Screen parent;
    private final Anim open = new Anim(0, 10), gridScroll = new Anim(0, 18);
    private final List<Runnable> clicks = new ArrayList<>();
    private final List<float[]> clickAreas = new ArrayList<>();
    private int cat = 2, group = 0, colour = -1, res = 0;
    private String material;
    private boolean animatedOnly, modelOnly, hidePicked, searchFocus;
    private PackBrowser.Sort sort = PackBrowser.Sort.TRENDING;
    private PackBrowser.Site site;
    private String search = "", applied = "";
    private long typedAt;
    private float gridTarget, gridMax, barTop, barSpan;
    private boolean barDrag;
    private String status = "";
    private long statusAt;
    // counts, worked out a few times a second
    private long countsAt;
    private int[] groupCounts = new int[0], colourCounts = new int[PackBrowser.COLOURS.length];
    private int matched, checked;
    private List<PackBrowser.Pack> shown = List.of();

    private static final String[] RES = {"Any size", "16x", "32x", "64x", "128x+"};

    private PackPickScreen(Screen parent) {
        super(Component.literal("Custom Pick"));
        this.parent = parent;
        PackMixer.load();
        PackMixer.ensureUpload();
        PackBrowser.reset(sort, "", null);
    }

    public static void open(Screen parent) {
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.gui.setScreen(new PackPickScreen(parent));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private PackBrowser.Group group() {
        List<PackBrowser.Group> gs = PackBrowser.CATEGORIES.get(cat).groups();
        return gs.get(Math.min(group, gs.size() - 1));
    }

    private void click(float x, float y, float w, float h, Runnable r) {
        clickAreas.add(new float[] {x, y, w, h});
        clicks.add(r);
    }

    private void say(String s) {
        status = s;
        statusAt = System.currentTimeMillis();
    }

    private static boolean hasAny(PackBrowser.Pack p, List<String> ids) {
        for (String id : ids) if (p.has.contains(id)) return true;
        return false;
    }

    /** The ids of a group this pack has (in the group's order). */
    private static List<String> owned(PackBrowser.Pack p, List<String> ids) {
        List<String> out = new ArrayList<>();
        for (String id : ids) if (p.has.contains(id)) out.add(id);
        return out;
    }

    private static boolean picked(PackBrowser.Pack p, List<String> ids) {
        for (String id : ids) if (p.key().equals(PackMixer.choice.get(id))) return true;
        return false;
    }

    private boolean resOk(int size) {
        return switch (res) {
            case 1 -> size <= 16;
            case 2 -> size == 32;
            case 3 -> size == 64;
            case 4 -> size >= 128;
            default -> true;
        };
    }

    /** The packs to show (and the counts on the chips). */
    private void filter() {
        List<PackBrowser.Pack> all = PackBrowser.packs();
        List<PackBrowser.Group> gs = PackBrowser.CATEGORIES.get(cat).groups();
        long now = System.currentTimeMillis();
        boolean counts = now - countsAt > 300;
        if (counts) {
            countsAt = now;
            groupCounts = new int[gs.size()];
            checked = 0;
            for (PackBrowser.Pack p : all) {
                if (p.state < 3) continue;
                checked++;
                if (p.state != 3) continue;
                for (int i = 0; i < gs.size(); i++) if (hasAny(p, PackBrowser.ids(gs.get(i), null))) groupCounts[i]++;
            }
        }
        List<String> ids = PackBrowser.ids(group(), material);
        int[] cc = new int[PackBrowser.COLOURS.length];
        List<PackBrowser.Pack> out = new ArrayList<>();
        int m = 0;
        for (PackBrowser.Pack p : all) {
            if (p.state != 3 || !hasAny(p, ids)) continue;
            if (hidePicked && picked(p, ids)) continue;
            m++;
            PackBrowser.Thumb t = PackBrowser.thumb(p, owned(p, ids).get(0));
            if (t.done && t.failed) continue; // nothing to look at (only a model whose textures aren't there)
            boolean filtered = res != 0 || animatedOnly || modelOnly || colour >= 0;
            if (filtered && !t.done) continue;
            if (!resOk(t.size) && res != 0 || animatedOnly && !t.animated || modelOnly && !t.model) continue;
            if (t.colour >= 0) cc[t.colour]++;
            if (colour >= 0 && t.colour != colour) continue;
            out.add(p);
        }
        matched = m;
        if (counts) colourCounts = cc;
        shown = out;
    }

    private void draw(GuiGraphicsExtractor ctx, int mouseX, int mouseY) {
        float a = open.to(1);
        clicks.clear();
        clickAreas.clear();
        // the search goes out a moment after the last key
        if (!search.equals(applied) && System.currentTimeMillis() - typedAt > 500) apply();
        filter();

        float m = 10, left = m, right = width - m;
        float y0 = 8 + (1 - Anim.easeOutCubic(a)) * 10;
        PackBrowser.Group g = group();

        // ---------------------------------------------------------------- row 1: back, title, search, sites
        float bx = left;
        boolean bh = hovered(mouseX, mouseY, bx, y0, 18, 18);
        roundRect(ctx, bx, y0, 18, 18, 6, alpha(bh ? ClickGuiScreen.CARD_HOVER : 0xFF1A211D, a));
        centeredText(ctx, "<", bx + 9, y0 + 5, textAlpha(bh ? ACCENT : TEXT, a), 0.9f, false);
        click(bx, y0, 18, 18, this::onClose);
        text(ctx, g.name() + (material != null ? " · " + cap(material) : ""), left + 24, y0 + 1, textAlpha(TEXT, a), 1.15f, true);
        String more = PackBrowser.mrTotal >= 0 || PackBrowser.cfTotal >= 0 ? "  ·  " + fmt(Math.max(0, PackBrowser.mrTotal) + Math.min(10000, Math.max(0, PackBrowser.cfTotal))) + " packs online" : "";
        text(ctx, shown.size() + " of " + checked + " checked packs" + more, left + 24, y0 + 13, textAlpha(SUBTEXT, a), 0.62f, false);

        float sx = right;
        String[] sites = {"All", "Modrinth", "CurseForge"};
        for (int i = sites.length - 1; i >= 0; i--) {
            PackBrowser.Site s = i == 0 ? null : PackBrowser.Site.values()[i - 1];
            sx -= chipW(sites[i]);
            chip(ctx, mouseX, mouseY, sites[i], site == s, sx, y0 + 1.5f, a, () -> {
                if (site == s) return;
                site = s;
                restart();
            });
            sx -= 3;
        }
        float sw = Math.min(150, Math.max(70, sx - left - 160)), sbx = sx - 6 - sw;
        boolean sh = hovered(mouseX, mouseY, sbx, y0 + 1, sw, 16);
        roundRect(ctx, sbx, y0 + 1, sw, 16, 5, alpha(searchFocus ? 0xFF222B25 : 0xFF1A211D, a));
        if (searchFocus) roundOutline(ctx, sbx, y0 + 1, sw, 16, 5, 1, alpha(ACCENT_DARK, a));
        boolean caret = searchFocus && (System.currentTimeMillis() / 500) % 2 == 0;
        text(ctx, search.isEmpty() && !searchFocus ? "Pack or creator" : search + (caret ? "_" : ""), sbx + 6, y0 + 5.5f, textAlpha(search.isEmpty() && !searchFocus ? 0xFF6F7D74 : TEXT, a), 0.75f, false);
        click(sbx, y0 + 1, sw, 16, () -> searchFocus = true);

        // ---------------------------------------------------------------- row 2: categories, sort
        float y = y0 + 24, x = left;
        for (int i = 0; i < PackBrowser.CATEGORIES.size(); i++) {
            final int c = i;
            x = chip(ctx, mouseX, mouseY, PackBrowser.CATEGORIES.get(i).name(), cat == i, x, y, a, () -> {
                if (cat == c) return;
                cat = c;
                group = 0;
                material = null;
                changedFilter();
            });
        }
        float tx = right;
        PackBrowser.Sort[] sorts = PackBrowser.Sort.values();
        for (int i = sorts.length - 1; i >= 0; i--) {
            PackBrowser.Sort s = sorts[i];
            tx -= chipW(s.label);
            chip(ctx, mouseX, mouseY, s.label, sort == s, tx, y, a, () -> {
                if (sort == s) return;
                sort = s;
                restart();
            });
            tx -= 3;
        }
        line(ctx, left, y + 19, right - left, a);

        // ---------------------------------------------------------------- row 3: the kinds with their counts
        y += 24;
        x = left;
        List<PackBrowser.Group> gs = PackBrowser.CATEGORIES.get(cat).groups();
        for (int i = 0; i < gs.size(); i++) {
            final int gi = i;
            String label = gs.get(i).name() + "  " + (i < groupCounts.length ? groupCounts[i] : 0);
            float w = chipW(label);
            if (x + w > right && x > left) {
                x = left;
                y += 18;
            }
            x = chip(ctx, mouseX, mouseY, label, group == i, x, y, a, () -> {
                if (group == gi) return;
                group = gi;
                material = null;
                changedFilter();
            });
        }

        // ---------------------------------------------------------------- row 4: material, colour, size, more
        y += 20;
        x = left;
        if (g.materials()) {
            List<String> mats = PackBrowser.materials(g);
            x = chip(ctx, mouseX, mouseY, "Any material", material == null, x, y, a, () -> { material = null; changedFilter(); });
            for (String mat : mats) {
                String label = cap(mat);
                if (x + chipW(label) > right && x > left) {
                    x = left;
                    y += 18;
                }
                x = chip(ctx, mouseX, mouseY, label, mat.equals(material), x, y, a, () -> { material = mat.equals(material) ? null : mat; changedFilter(); });
            }
            y += 18;
            x = left;
        }
        // the colours: a swatch and how many packs have that colour
        x = chip(ctx, mouseX, mouseY, "All colours", colour < 0, x, y, a, () -> { colour = -1; gridTarget = 0; });
        for (int i = 0; i < PackBrowser.COLOURS.length; i++) {
            final int ci = i;
            String n = String.valueOf(colourCounts[i]);
            float w = 16 + width(n) * 0.65f;
            if (x + w > right && x > left) {
                x = left;
                y += 18;
            }
            boolean hv = hovered(mouseX, mouseY, x, y, w, 15), sel = colour == i;
            roundRect(ctx, x, y, w, 15, 5, alpha(sel ? 0xFF2A3A2E : hv ? ClickGuiScreen.CARD_HOVER : 0xFF1A211D, a));
            if (sel) roundOutline(ctx, x, y, w, 15, 5, 1, alpha(ACCENT, a));
            roundRect(ctx, x + 3.5f, y + 3.5f, 8, 8, 4, alpha(PackBrowser.SWATCH[i], a));
            if (i == 10 || i == 8) roundOutline(ctx, x + 3.5f, y + 3.5f, 8, 8, 4, 1, alpha(0x40FFFFFF, a));
            text(ctx, n, x + 13.5f, y + 4.5f, textAlpha(sel ? TEXT : SUBTEXT, a), 0.65f, false);
            if (hv) tip = cap(PackBrowser.COLOURS[i]);
            click(x, y, w, 15, () -> { colour = colour == ci ? -1 : ci; gridTarget = 0; UiSound.play(UiSound.Kind.CLICK); });
            x += w + 3;
        }
        x += 6;
        String[] toggles = {RES[res], "Animated", "3D model", "Hide picked"};
        boolean[] on = {res != 0, animatedOnly, modelOnly, hidePicked};
        for (int i = 0; i < toggles.length; i++) {
            final int ti = i;
            if (x + chipW(toggles[i]) > right && x > left) {
                x = left;
                y += 18;
            }
            x = chip(ctx, mouseX, mouseY, toggles[i], on[i], x, y, a, () -> {
                switch (ti) {
                    case 0 -> res = (res + 1) % RES.length;
                    case 1 -> animatedOnly = !animatedOnly;
                    case 2 -> modelOnly = !modelOnly;
                    default -> hidePicked = !hidePicked;
                }
                gridTarget = 0;
            });
        }

        // ---------------------------------------------------------------- the cards
        float gy = y + 22, gh = height - 30 - gy, gx = left, gw = right - left;
        float gap = 6, minW = 104;
        int cols = Math.max(1, (int) ((gw - 6 + gap) / (minW + gap)));
        float cw = (gw - 6 - gap * (cols - 1)) / cols, ch = 84;
        int rows = (shown.size() + cols - 1) / cols;
        gridMax = Math.max(0, rows * (ch + gap) - gh);
        gridTarget = Math.max(0, Math.min(gridMax, gridTarget));
        float off = gridScroll.to(gridTarget);
        List<String> ids = PackBrowser.ids(g, material);
        ctx.enableScissor((int) gx, (int) gy, (int) (gx + gw), (int) (gy + gh));
        for (int i = 0; i < shown.size(); i++) {
            float cx = gx + (i % cols) * (cw + gap), cy = gy + (i / cols) * (ch + gap) - off;
            if (cy + ch < gy || cy > gy + gh) continue;
            card(ctx, mouseX, mouseY, shown.get(i), ids, cx, cy, cw, ch, a, mouseY >= gy && mouseY <= gy + gh);
        }
        ctx.disableScissor();
        if (gridMax > 0) {
            float bh2 = Math.max(16, gh * gh / (gh + gridMax)), by2 = gy + (gh - bh2) * (off / gridMax);
            boolean bhov = hovered(mouseX, mouseY, gx + gw - 8, gy, 10, gh);
            barTop = gy;
            barSpan = gh - bh2;
            roundRect(ctx, gx + gw - (bhov || barDrag ? 4.5f : 3.5f), by2, bhov || barDrag ? 4 : 2.5f, bh2, 1.5f, alpha(barDrag ? ACCENT : bhov ? 0xA0FFFFFF : 0x55FFFFFF, a));
            click(gx + gw - 8, gy, 10, gh, () -> barDrag = true);
        }
        if (shown.isEmpty()) {
            String msg, sub;
            if (PackBrowser.error != null && PackBrowser.packs().isEmpty()) {
                msg = PackBrowser.error;
                sub = "Check your internet connection";
            } else if (PackBrowser.loading() || PackBrowser.pending() > 0 || PackBrowser.thumbsPending() > 0) {
                msg = "Looking through packs…";
                sub = checked + " checked so far";
            } else {
                msg = "No pack with " + g.name().toLowerCase(Locale.ROOT) + " found" + (colour >= 0 || res != 0 || animatedOnly || modelOnly ? " for these filters" : "");
                sub = PackBrowser.more() ? "More packs load below" : "That's every pack";
            }
            centeredText(ctx, msg, gx + gw / 2, gy + gh / 2 - 10, textAlpha(TEXT, a), 0.9f, false);
            centeredText(ctx, sub, gx + gw / 2, gy + gh / 2 + 3, textAlpha(SUBTEXT, a), 0.7f, false);
        }
        // more packs: always a page ahead of the scroll (and while few match)
        boolean nearEnd = off >= gridMax - gh * 1.5f;
        if (!PackBrowser.loading() && PackBrowser.more() && PackBrowser.pending() < 40 && (nearEnd || shown.size() < cols * 6) && PackBrowser.packs().size() < 6000)
            PackBrowser.loadMore();

        // ---------------------------------------------------------------- bottom
        float by = height - 24;
        int pend = PackBrowser.pending();
        String st = System.currentTimeMillis() - statusAt < 3500 ? status
                : pend > 0 || PackBrowser.loading() ? "Checking packs… " + checked + " done, " + pend + " to go"
                : PackBrowser.error != null ? PackBrowser.error
                : "Click a pack to use its " + g.name().toLowerCase(Locale.ROOT) + "  ·  \"Use all\" takes the whole pack";
        text(ctx, st, left, by + 5.5f, textAlpha(System.currentTimeMillis() - statusAt < 3500 ? ACCENT : SUBTEXT, a), 0.7f, false);
        float dw = 64, dx = right - dw;
        boolean dh = hovered(mouseX, mouseY, dx, by, dw, 18);
        roundRect(ctx, dx, by, dw, 18, 6, alpha(dh ? ACCENT : ACCENT_DARK, a));
        centeredText(ctx, "Done", dx + dw / 2, by + 5, textAlpha(0xFF0B1A0E, a), 0.9f, false);
        click(dx, by, dw, 18, this::onClose);
        if (PackBrowser.more()) {
            float lw = 92, lx = dx - lw - 6;
            boolean lh = hovered(mouseX, mouseY, lx, by, lw, 18);
            roundRect(ctx, lx, by, lw, 18, 6, alpha(lh ? ClickGuiScreen.CARD_HOVER : 0xFF1A211D, a));
            centeredText(ctx, PackBrowser.loading() ? "Loading…" : "Load more packs", lx + lw / 2, by + 5, textAlpha(lh ? ACCENT : TEXT, a), 0.75f, false);
            click(lx, by, lw, 18, () -> {
                PackBrowser.loadMore();
                UiSound.play(UiSound.Kind.CLICK);
            });
        }

        if (tip != null) {
            float tw = width(tip) * 0.75f + 10, tx2 = Math.min(mouseX + 8, width - tw - 4), ty = mouseY - 14;
            roundRect(ctx, tx2, ty, tw, 12, 4, alpha(0xF0181E1A, a));
            text(ctx, tip, tx2 + 5, ty + 3, textAlpha(TEXT, a), 0.75f, false);
            tip = null;
        }
    }

    private String tip;

    /** A pack's card: up to three of its textures big and sharp, a shadow under each, its name and creator. */
    private void card(GuiGraphicsExtractor ctx, int mx, int my, PackBrowser.Pack p, List<String> ids, float x, float y, float w, float h, float a, boolean inside) {
        boolean hv = inside && hovered(mx, my, x, y, w, h);
        List<String> own = owned(p, ids);
        boolean sel = picked(p, ids);
        roundRect(ctx, x, y, w, h, 8, alpha(hv ? 0xFF1C2620 : 0xFF141A16, a));
        roundOutline(ctx, x, y, w, h, 8, 1, alpha(sel ? ACCENT : hv ? 0x50FFFFFF : 0x20FFFFFF, a));
        int n = Math.min(3, own.size());
        float area = h - 30, size = Math.min(area - 8, (w - 16 - (n - 1) * 4) / n);
        size = Math.max(12, (float) Math.floor(size));
        float total = n * size + (n - 1) * 4, ix = x + (w - total) / 2, iy = y + 6 + (area - 8 - size) / 2;
        PackBrowser.Thumb first = null;
        boolean moving = false;
        for (int i = 0; i < n; i++) {
            PackBrowser.Thumb t = PackBrowser.thumb(p, own.get(i));
            if (i == 0) first = t;
            moving |= t.animated;
            float tx = ix + i * (size + 4);
            roundRect(ctx, tx + size * 0.15f, iy + size + 1, size * 0.7f, 3, 1.5f, alpha(0x50000000, a));
            Object tex = t.texture();
            if (tex != null) {
                float s = size / Math.max(t.texW, t.texH), dw = t.texW * s, dh = t.texH * s;
                texture(ctx, (Identifier) tex, tx + (size - dw) / 2, iy + (size - dh) / 2, dw, dh, 0, 0, t.texW, t.texH, t.texW, t.texH, a);
            } else if (t.failed) centeredText(ctx, PackMixer.isEffect(own.get(i)) ? "fx" : "3D", tx + size / 2, iy + size / 2 - 3, textAlpha(SUBTEXT, a), 0.7f, false);
            else {
                float pulse = 0.5f + 0.5f * (float) Math.sin(System.currentTimeMillis() / 180.0 + i);
                roundRect(ctx, tx + size * 0.25f, iy + size * 0.25f, size * 0.5f, size * 0.5f, 4, alpha(0x18FFFFFF + ((int) (pulse * 24) << 24), a));
            }
        }
        // badges: resolution, animated, 3D
        float bx = x + 5;
        if (first != null && first.size > 0) bx = badge(ctx, first.size + "x", bx, y + 5, a);
        if (first != null && first.model) bx = badge(ctx, "3D", bx, y + 5, a);
        if (first != null && first.sounds != null) bx = badge(ctx, first.sounds.size() + (first.sounds.size() == 1 ? " sound" : " sounds"), bx, y + 5, a);
        if (moving) {
            // the textures play in the preview; the badge says so at a glance
            float pulse = 0.75f + 0.25f * (float) Math.sin(System.currentTimeMillis() / 260.0);
            float w2 = width("▶ ANIMATED") * 0.55f + 6;
            roundRect(ctx, bx, y + 5, w2, 9, 3, alpha(ACCENT_DARK, a * pulse));
            text(ctx, "▶ ANIMATED", bx + 3, y + 7, textAlpha(0xFF0B1A0E, a), 0.55f, false);
            if (inside && hovered(mx, my, bx, y + 5, w2, 9)) tip = "These textures move in game – the preview plays them";
        }
        String name = ellipsize(p.title, (w - 10) / 0.72f);
        text(ctx, name, x + 6, y + h - 22, textAlpha(TEXT, a), 0.72f, false);
        String by = ellipsize((p.author.isEmpty() ? "" : p.author + " · ") + p.site.label + " · " + fmt(p.downloads) + " ↓", (w - 10) / 0.58f);
        text(ctx, by, x + 6, y + h - 12, textAlpha(SUBTEXT, a), 0.58f, false);
        if (sel) {
            roundRect(ctx, x + w - 15, y + 5, 10, 10, 5, alpha(ACCENT, a));
            centeredText(ctx, "✔", x + w - 10, y + 7, textAlpha(0xFF0B1A0E, a), 0.6f, false);
        }
        if (!hv) return;
        // the whole pack at once
        float uw = 40, ux = x + w - uw - (sel ? 20 : 5), uy = y + 4;
        boolean uh = hovered(mx, my, ux, uy, uw, 12);
        roundRect(ctx, ux, uy, uw, 12, 4, alpha(uh ? ACCENT : 0xE0222B25, a));
        centeredText(ctx, "Use all", ux + uw / 2, uy + 3, textAlpha(uh ? 0xFF0B1A0E : TEXT, a), 0.6f, false);
        if (uh) tip = "Everything this pack changes (" + p.has.size() + ")";
        click(x, y, w, h, () -> pick(p, own));
        click(ux, uy, uw, 12, () -> pickAll(p));
        // sounds: listen to them before picking (each click the next sound)
        if (first != null && first.sounds != null) {
            float pw = 44, px = x + 5, py = y + h - 40;
            boolean ph = hovered(mx, my, px, py, pw, 13);
            roundRect(ctx, px, py, pw, 13, 4, alpha(ph ? ACCENT : 0xE0222B25, a));
            centeredText(ctx, "▶ Listen", px + pw / 2, py + 3.5f, textAlpha(ph ? 0xFF0B1A0E : TEXT, a), 0.6f, false);
            if (ph) tip = "Plays this pack's sounds – click again for the next one";
            final PackBrowser.Thumb ft = first;
            click(px, py, pw, 13, () -> {
                String played = PackBrowser.playNext(p, ft);
                if (played != null) say("♪ " + played + "  ·  " + p.title);
            });
        }
    }

    private float badge(GuiGraphicsExtractor ctx, String s, float x, float y, float a) {
        float w = width(s) * 0.55f + 6;
        roundRect(ctx, x, y, w, 9, 3, alpha(0xC0000000, a));
        text(ctx, s, x + 3, y + 2, textAlpha(SUBTEXT, a), 0.55f, false);
        return x + w + 2;
    }

    /** The group's things from this pack (clicked again: back to what they were). */
    private void pick(PackBrowser.Pack p, List<String> own) {
        String key = p.key();
        boolean all = true;
        for (String id : own) all &= key.equals(PackMixer.choice.get(id));
        if (all) {
            for (String id : own) PackMixer.choice.remove(id);
            say(group().name() + " from " + p.title + " removed");
            UiSound.play(UiSound.Kind.OFF);
        } else {
            PackMixer.online.put(key, p.online());
            for (String id : own) PackMixer.choice.put(id, key);
            say(group().name() + " now from " + p.title);
            UiSound.play(UiSound.Kind.ON);
        }
        PackMixer.save();
        PackMixer.changed = true;
    }

    private void pickAll(PackBrowser.Pack p) {
        String key = p.key();
        PackMixer.online.put(key, p.online());
        for (String id : p.has) PackMixer.choice.put(id, key);
        PackMixer.save();
        PackMixer.changed = true;
        UiSound.play(UiSound.Kind.ON);
        say(p.has.size() + " things now from " + p.title);
    }

    private void restart() {
        gridTarget = 0;
        PackBrowser.dropQueuedThumbs();
        PackBrowser.reset(sort, applied, site);
        UiSound.play(UiSound.Kind.CLICK);
    }

    private void changedFilter() {
        gridTarget = 0;
        colour = -1;
        countsAt = 0;
        PackBrowser.dropQueuedThumbs();
        UiSound.play(UiSound.Kind.CLICK);
    }

    private void apply() {
        applied = search;
        restart();
    }

    private void line(GuiGraphicsExtractor ctx, float x, float y, float w, float a) {
        roundRect(ctx, x, y, w, 1, 0, alpha(0x18FFFFFF, a));
    }

    private static String cap(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private static String fmt(long n) {
        if (n >= 1_000_000) return String.format(Locale.ROOT, "%.1fM", n / 1e6);
        if (n >= 10_000) return (n / 1000) + "k";
        if (n >= 1000) return String.format(Locale.ROOT, "%.1fk", n / 1e3);
        return String.valueOf(n);
    }

    private static String ellipsize(String s, float max) {
        if (width(s) <= max) return s;
        while (s.length() > 1 && width(s + "…") > max) s = s.substring(0, s.length() - 1);
        return s + "…";
    }

    private static float chipW(String label) {
        return width(label) * 0.72f + 12;
    }

    private float chip(GuiGraphicsExtractor ctx, double mx, double my, String label, boolean sel, float x, float y, float a, Runnable r) {
        float w = chipW(label);
        boolean hv = hovered(mx, my, x, y, w, 15);
        roundRect(ctx, x, y, w, 15, 5, alpha(sel ? ACCENT_DARK : hv ? ClickGuiScreen.CARD_HOVER : 0xFF1A211D, a));
        centeredText(ctx, label, x + w / 2, y + 4, textAlpha(sel ? 0xFF0B1A0E : hv ? TEXT : SUBTEXT, a), 0.72f, false);
        click(x, y, w, 15, () -> {
            r.run();
            UiSound.play(UiSound.Kind.CLICK);
        });
        return x + w + 3;
    }

    private boolean click(double mx, double my, int button) {
        if (button != 0) return false;
        boolean wasFocus = searchFocus;
        searchFocus = false;
        for (int i = clickAreas.size() - 1; i >= 0; i--) {
            float[] r = clickAreas.get(i);
            if (hovered(mx, my, r[0], r[1], r[2], r[3])) {
                clicks.get(i).run();
                if (barDrag) drag(my);
                if (wasFocus && !searchFocus && !search.equals(applied)) apply();
                return true;
            }
        }
        return false;
    }

    private boolean drag(double my) {
        if (!barDrag) return false;
        if (barSpan > 0) gridTarget = (float) Math.max(0, Math.min(gridMax, (my - barTop - 8) / barSpan * gridMax));
        return true;
    }

    private boolean release() {
        boolean was = barDrag;
        barDrag = false;
        return was;
    }

    private boolean scroll(double mx, double my, double v) {
        gridTarget = Math.max(0, Math.min(gridMax, gridTarget - (float) v * 40));
        return true;
    }

    private boolean key(int key, int mods) {
        if (key == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE /* escape */) {
            if (searchFocus) {
                searchFocus = false;
                return true;
            }
            onClose();
            return true;
        }
        if (!searchFocus) {
            // typing anywhere starts a search; ctrl+f too
            if (key == com.mojang.blaze3d.platform.InputConstants.KEY_F && (mods & com.mojang.blaze3d.platform.InputConstants.MOD_CONTROL) != 0) searchFocus = true;
            return false;
        }
        if (key == com.mojang.blaze3d.platform.InputConstants.KEY_BACKSPACE /* backspace */ && !search.isEmpty()) {
            search = (mods & com.mojang.blaze3d.platform.InputConstants.MOD_CONTROL) != 0 ? "" : search.substring(0, search.length() - 1);
            typedAt = System.currentTimeMillis();
            return true;
        }
        if (key == com.mojang.blaze3d.platform.InputConstants.KEY_RETURN /* enter */ || key == com.mojang.blaze3d.platform.InputConstants.KEY_NUMPADENTER) {
            searchFocus = false;
            apply();
            return true;
        }
        return false;
    }

    private boolean type(char c) {
        if (c < 32) return false;
        if (!searchFocus) searchFocus = true;
        if (search.length() < 40) {
            search += c;
            typedAt = System.currentTimeMillis();
        }
        return true;
    }

    @Override
    public void onClose() {
        Minecraft minecraft = Minecraft.getInstance();
        PackBrowser.release();
        if (PackMixer.changed) PackMixer.scan();
        Screen parent = this.parent;
        minecraft.gui.setScreen(parent);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor ctx) { int mouseX = ctx.mouseX(); int mouseY = ctx.mouseY(); float delta = ctx.partialTicks();
        ctx.fill(0, 0, width, height, alpha(0xB0050806, open.value));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx) { int mouseX = ctx.mouseX(); int mouseY = ctx.mouseY(); float delta = ctx.partialTicks();
        draw(ctx, mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        return click(event.x(), event.y(), net.slimeclient.util.Mouse.btn(event.button())) || super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        return drag(event.y()) || super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        return release() || super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        return scroll(mouseX, mouseY, vertical);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        return key(event.key(), event.modifiers()) || super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        return type((char) event.codepoint()) || super.charTyped(event);
    }
}
