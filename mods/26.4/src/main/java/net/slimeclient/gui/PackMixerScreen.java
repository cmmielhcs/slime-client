package net.slimeclient.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.slimeclient.config.ConfigManager;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.packmix.PackMixer;
import net.slimeclient.util.Anim;
import net.slimeclient.util.UiSound;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static net.slimeclient.util.Render2D.*;

/**
 * The Pack Mixer's editor: every item your resource packs change, in a searchable grid (left). Click one and pick its look
 * from the packs that have it (right) – or take a whole pack with "Use for all". Done builds the "Slime Mix" pack and puts
 * it on top. Made from tools/pack-mixer/PackMixerScreen.java.tpl for every Minecraft version.
 */
public final class PackMixerScreen extends Screen {
    private final Screen parent;
    private final Map<String, ItemStack> stacks = new HashMap<>();
    private final Anim open = new Anim(0, 10), gridScroll = new Anim(0, 18), listScroll = new Anim(0, 18), selAnim = new Anim(0, 16);
    private final List<Runnable> clicks = new ArrayList<>();
    private final List<float[]> clickAreas = new ArrayList<>();
    private String search = "";
    /** 0 all, 1 items, 2 effects, 3 mixed only. */
    private int filter;
    private boolean dirty, applying;
    private String selected;
    private float gridTarget, gridMax, listTarget, listMax;
    private String status = "";
    private long statusAt;
    // the grid's scrollbar, draggable with the left mouse button
    private float barTop, barSpan;
    private boolean barDrag;
    private float gx0, gy0, gw0, gh0, lx0, ly0, lw0, lh0;

    /** The game's own look of an item (its texture as the current packs have it), uploaded once. */
    private record Look(Object tex, int w, int h) {}

    private final Map<String, Look> looks = new HashMap<>();
    private final Map<String, Object> items = new HashMap<>();

    private PackMixerScreen(Screen parent) {
        super(Component.literal("Pack Mixer"));
        this.parent = parent;
        for (var item : BuiltInRegistries.ITEM) items.put(BuiltInRegistries.ITEM.getKey(item).getPath(), item);
        PackMixer.scan();
    }

    /** The item as a stack – only in a world (in the main menu items have no components yet, so this is null there). */
    private ItemStack stack(String id) {
        if (stacks.containsKey(id)) return stacks.get(id);
        ItemStack s = null;
        try {
            if (items.get(id) instanceof net.minecraft.world.item.Item it) s = new ItemStack(it);
        } catch (Throwable ignored) {
            return null; // not yet: try again later
        }
        stacks.put(id, s);
        return s;
    }

    private Look look(String id) {
        if (looks.containsKey(id)) return looks.get(id);
        Look l = null;
        PackMixer.ensureUpload();
        try {
            String path = PackMixer.defaultTexture(id);
            var res = path == null ? java.util.Optional.<net.minecraft.server.packs.resources.Resource>empty()
                    : Minecraft.getInstance().getResourceManager().getResource(Identifier.withDefaultNamespace(path));
            if (res.isEmpty() && !PackMixer.isEffect(id)) res = Minecraft.getInstance().getResourceManager().getResource(Identifier.withDefaultNamespace("textures/block/" + id + ".png"));
            if (res.isPresent() && net.slimeclient.cosmetic.NametagFx.upload != null) {
                java.awt.image.BufferedImage img;
                try (var in = res.get().open()) {
                    img = javax.imageio.ImageIO.read(in);
                }
                if (img != null) {
                    int w = img.getWidth(), h = Math.min(img.getHeight(), w);
                    int[] px = img.getRGB(0, 0, w, h, null, 0, w);
                    l = new Look(net.slimeclient.cosmetic.NametagFx.upload.apply(new net.slimeclient.cosmetic.NametagFx.Sheet(px, w, h, w, h, 1, 1, 1, w)), w, h);
                }
            }
        } catch (Throwable ignored) {
        }
        looks.put(id, l);
        return l;
    }

    private void releaseLooks() {
        for (Look l : looks.values()) if (l != null && net.slimeclient.cosmetic.NametagFx.release != null) net.slimeclient.cosmetic.NametagFx.release.accept(l.tex);
        looks.clear();
    }

    public static void open(Screen parent) {
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.gui.setScreen(new PackMixerScreen(parent));
    }

    /** From wherever the player is (the module switched on in the Slime menu, a key …). */
    public static void openFromCurrent() {
        Minecraft minecraft = Minecraft.getInstance();
        open(minecraft.gui.screen());
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private List<String> visible() {
        String q = search.toLowerCase(Locale.ROOT).trim().replace(' ', '_');
        List<String> out = new ArrayList<>();
        for (String id : PackMixer.items().keySet()) {
            boolean fx = PackMixer.isEffect(id);
            if (filter == 1 && fx || filter == 2 && !fx || filter == 3 && !PackMixer.choice.containsKey(id)) continue;
            if (!q.isEmpty() && !id.contains(q) && !name(id).toLowerCase(Locale.ROOT).contains(search.toLowerCase(Locale.ROOT).trim())) continue;
            out.add(id);
        }
        return out;
    }

    private String name(String id) {
        if (PackMixer.isEffect(id)) {
            PackMixer.Effect e = PackMixer.effect(id);
            return e == null ? id.substring(3) : e.name();
        }
        ItemStack s = stack(id);
        if (s != null) return s.getHoverName().getString();
        // "diamond_sword" → "Diamond Sword"
        StringBuilder b = new StringBuilder();
        for (String w : id.split("_")) if (!w.isEmpty()) b.append(b.length() > 0 ? " " : "").append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        return b.toString();
    }

    /** The game's own look: its item texture, else the rendered item (in a world), else its first letter. */
    private void defaultIcon(GuiGraphicsExtractor ctx, String id, float x, float y, float size, float a) {
        Look l = look(id);
        if (l != null) {
            fit(ctx, l.tex, x, y, size, l.w, l.h, a);
            return;
        }
        ItemStack s = stack(id);
        if (s != null) ctx.item(s, (int) (x + (size - 16) / 2), (int) (y + (size - 16) / 2));
        else centeredText(ctx, name(id).substring(0, 1), x + size / 2, y + size / 2 - 4, textAlpha(SUBTEXT, a), 0.9f, false);
    }

    /** A texture inside a size×size square, keeping its shape (a wide hotbar stays wide). */
    private static void fit(GuiGraphicsExtractor ctx, Object tex, float x, float y, float size, int w, int h, float a) {
        float s = size / Math.max(w, h), dw = w * s, dh = h * s;
        texture(ctx, (Identifier) tex, x + (size - dw) / 2, y + (size - dh) / 2, dw, dh, 0, 0, w, h, w, h, a);
    }

    private void click(float x, float y, float w, float h, Runnable r) {
        clickAreas.add(new float[] {x, y, w, h});
        clicks.add(r);
    }

    private void say(String s) {
        status = s;
        statusAt = System.currentTimeMillis();
    }

    /** An item as it will look: the picked pack's texture, or the game's own item. */
    private void icon(GuiGraphicsExtractor ctx, String id, float x, float y, float size, float a) {
        String from = PackMixer.choice.get(id);
        if (from != null) {
            for (PackMixer.Variant v : PackMixer.items().getOrDefault(id, List.of())) {
                if (!v.source.name.equals(from)) continue;
                Object t = v.preview();
                if (t != null) {
                    fit(ctx, t, x, y, size, v.texW, v.texH, a);
                    return;
                }
            }
        }
        defaultIcon(ctx, id, x, y, size, a);
    }

    private void draw(GuiGraphicsExtractor ctx, int mouseX, int mouseY) {
        float a = open.to(1);
        clicks.clear();
        clickAreas.clear();
        if (PackMixer.changed) {
            // picks made in Custom Pick
            PackMixer.changed = false;
            dirty = true;
        }
        float pw = Math.min(470, width - 20), ph = Math.min(310, height - 20), px = (width - pw) / 2, py = (height - ph) / 2 + (1 - Anim.easeOutCubic(a)) * 12;
        if (GLASS) glass(ctx, px, py, pw, ph, 10, a, false);
        else roundRect(ctx, px, py, pw, ph, 10, alpha(0xF0101512, a));
        roundOutline(ctx, px, py, pw, ph, 10, 1, alpha(ClickGuiScreen.LINE, a));
        text(ctx, "Pack Mixer", px + 12, py + 10, textAlpha(TEXT, a), 1.15f, true);
        customPick(ctx, mouseX, mouseY, px + pw - 12 - 70, py + 9, 70, a);
        int packs = PackMixer.sources().size(), changed = PackMixer.choice.size();
        text(ctx, packs + " pack" + (packs == 1 ? "" : "s") + "  ·  " + changed + " mixed  ·  items, particles, glint, HUD, sky, sounds … from any of your packs",
                px + 12, py + 24, textAlpha(SUBTEXT, a), 0.68f, false);

        // search + All / Items / Effects / Mixed
        float sx = px + 12, sy = py + 36, gridW = (float) Math.floor((pw - 24) * 0.56f), sw = gridW - 140;
        roundRect(ctx, sx, sy, sw, 16, 5, alpha(0xFF1A211D, a));
        boolean caret = (System.currentTimeMillis() / 500) % 2 == 0;
        text(ctx, search.isEmpty() ? "Search…" : search + (caret ? "_" : ""), sx + 6, sy + 4.5f, textAlpha(search.isEmpty() ? 0xFF6F7D74 : TEXT, a), 0.8f, false);
        float cx = sx + sw + 3;
        String[] chips = {"All", "Items", "Effects", "Mixed"};
        for (int i = 0; i < chips.length; i++) {
            final int f = i;
            cx = chip(ctx, mouseX, mouseY, chips[i], filter == i, cx, sy + 0.5f, a, () -> { filter = f; gridTarget = 0; selected = null; }) - 1;
        }

        // ---------------------------------------------------------------- the grid
        float gx = sx, gy = sy + 22, gw = gridW, gh = py + ph - 34 - gy, cell = 22;
        gx0 = gx; gy0 = gy; gw0 = gw; gh0 = gh;
        roundRect(ctx, gx - 2, gy - 2, gw + 4, gh + 4, 6, alpha(0x40000000, a));
        List<String> list = visible();
        if ((selected == null || !list.contains(selected)) && !list.isEmpty()) selected = list.get(0);
        int cols = Math.max(1, (int) ((gw - 6) / cell));
        int rows = (list.size() + cols - 1) / cols;
        gridMax = Math.max(0, rows * cell - gh);
        gridTarget = Math.max(0, Math.min(gridMax, gridTarget));
        float off = gridScroll.to(gridTarget), ox = gx + (gw - 6 - cols * cell) / 2;
        String hover = null;
        ctx.enableScissor((int) gx, (int) gy, (int) (gx + gw), (int) (gy + gh));
        for (int i = 0; i < list.size(); i++) {
            float x = ox + (i % cols) * cell, y = gy + (i / cols) * cell - off;
            if (y + cell < gy || y > gy + gh) continue;
            String id = list.get(i);
            boolean sel = id.equals(selected), mixed = PackMixer.choice.containsKey(id);
            boolean hv = hovered(mouseX, mouseY, x, y, cell, cell) && mouseY >= gy && mouseY <= gy + gh;
            if (sel) {
                roundRect(ctx, x + 0.5f, y + 0.5f, cell - 1, cell - 1, 5, alpha(0x40000000 | (ACCENT & 0xFFFFFF), a));
                roundOutline(ctx, x + 0.5f, y + 0.5f, cell - 1, cell - 1, 5, 1, alpha(ACCENT, a));
            } else if (hv) roundRect(ctx, x + 0.5f, y + 0.5f, cell - 1, cell - 1, 5, alpha(0x30FFFFFF, a));
            icon(ctx, id, x + 3, y + 3, 16, a);
            if (mixed) roundRect(ctx, x + cell - 6, y + 2, 3.5f, 3.5f, 1.75f, alpha(ACCENT, a));
            if (hv) hover = id;
            if (y >= gy - cell / 2 && y + cell <= gy + gh + cell / 2) click(x, y, cell, cell, () -> {
                if (!id.equals(selected)) {
                    selected = id;
                    listTarget = 0;
                    UiSound.play(UiSound.Kind.CLICK);
                }
            });
        }
        ctx.disableScissor();
        if (PackMixer.scanning && list.isEmpty()) centeredText(ctx, "Reading your resource packs…", gx + gw / 2, gy + gh / 2 - 4, textAlpha(SUBTEXT, a), 0.85f, false);
        else if (list.isEmpty()) {
            centeredText(ctx, filter == 3 ? "Nothing mixed yet" : packs == 0 ? "No resource packs found" : filter == 2 ? "None of your packs changes effects" : "Nothing matches", gx + gw / 2, gy + gh / 2 - 12, textAlpha(TEXT, a), 0.85f, false);
            if (packs == 0) {
                centeredText(ctx, "Put packs (.zip) into your resourcepacks folder – or pick from any pack online", gx + gw / 2, gy + gh / 2, textAlpha(SUBTEXT, a), 0.62f, false);
                float bw = 86, bx = gx + gw / 2 - bw - 3, by = gy + gh / 2 + 12;
                customPick(ctx, mouseX, mouseY, gx + gw / 2 + 3, by, bw, a);
                boolean bh = hovered(mouseX, mouseY, bx, by, bw, 16);
                roundRect(ctx, bx, by, bw, 16, 5, alpha(bh ? ClickGuiScreen.CARD_HOVER : 0xFF1A211D, a));
                centeredText(ctx, "Open Folder", bx + bw / 2, by + 4.5f, textAlpha(bh ? ACCENT : TEXT, a), 0.75f, false);
                click(bx, by, bw, 16, PackMixer::openFolder);
            }
        }
        // its scrollbar: drag it, or click the track to jump
        if (gridMax > 0) {
            float bh = Math.max(16, gh * gh / (gh + gridMax)), by = gy + (gh - bh) * (off / gridMax);
            boolean bhov = hovered(mouseX, mouseY, gx + gw - 8, gy, 10, gh);
            barTop = gy;
            barSpan = gh - bh;
            roundRect(ctx, gx + gw - (bhov || barDrag ? 4.5f : 3.5f), by, bhov || barDrag ? 4 : 2.5f, bh, 1.5f, alpha(barDrag ? ACCENT : bhov ? 0xA0FFFFFF : 0x55FFFFFF, a));
            click(gx + gw - 8, gy, 10, gh, () -> {
                barDrag = true;
                UiSound.play(UiSound.Kind.CLICK);
            });
        }

        // ---------------------------------------------------------------- the picked item's looks
        float lx = gx + gw + 10, lw = px + pw - 12 - lx, ly = sy;
        if (selected != null && PackMixer.items().containsKey(selected)) {
            String id = selected;
            roundRect(ctx, lx, ly, lw, 36, 7, alpha(ClickGuiScreen.CARD, a));
            float sa = selAnim.to(1);
            icon(ctx, id, lx + 6, ly + 6, 24, a * sa);
            String nm = name(id);
            text(ctx, nm, lx + 36, ly + 8, textAlpha(TEXT, a), width(nm) > (lw - 44) / 0.95f ? 0.75f : 0.95f, true);
            String from = PackMixer.choice.get(id);
            text(ctx, from == null ? "Default look" : "From " + label(from), lx + 36, ly + 21, textAlpha(from == null ? SUBTEXT : ACCENT, a), 0.65f, false);

            List<PackMixer.Variant> vs = PackMixer.items().get(id);
            float rowH = 26, top = ly + 42, lh = py + ph - 34 - top;
            lx0 = lx; ly0 = top; lw0 = lw; lh0 = lh;
            listMax = Math.max(0, (vs.size() + 1) * rowH - lh);
            listTarget = Math.max(0, Math.min(listMax, listTarget));
            float loff = listScroll.to(listTarget);
            ctx.enableScissor((int) lx, (int) top, (int) (lx + lw), (int) (top + lh));
            for (int i = -1; i < vs.size(); i++) {
                float y = top + (i + 1) * rowH - loff;
                if (y + rowH < top || y > top + lh) continue;
                PackMixer.Variant v = i < 0 ? null : vs.get(i);
                boolean on = v == null ? from == null : v.source.name.equals(from);
                boolean hv = hovered(mouseX, mouseY, lx, y, lw, rowH - 3) && mouseY >= top && mouseY <= top + lh;
                roundRect(ctx, lx, y, lw, rowH - 3, 6, alpha(on ? 0x30000000 | (ACCENT & 0xFFFFFF) : hv ? ClickGuiScreen.CARD_HOVER : ClickGuiScreen.CARD, a));
                if (on) roundOutline(ctx, lx, y, lw, rowH - 3, 6, 1, alpha(ACCENT, a));
                roundRect(ctx, lx + 3, y + 2.5f, 18, 18, 4, alpha(0x50000000, a));
                if (v == null) {
                    defaultIcon(ctx, id, lx + 4, y + 3.5f, 16, a);
                } else {
                    Object t = v.preview();
                    if (t != null) fit(ctx, t, lx + 4, y + 3.5f, 16, v.texW, v.texH, a);
                    else centeredText(ctx, PackMixer.isEffect(id) ? "fx" : "3D", lx + 12, y + 8, textAlpha(SUBTEXT, a), 0.6f, false);
                }
                String label = v == null ? "Default (your normal packs)" : label(v.source.name);
                float maxW = lw - 30 - (hv && v != null ? 52 : 0);
                text(ctx, ellipsize(label, maxW / 0.75f), lx + 26, y + 8, textAlpha(on ? TEXT : lerpColor(SUBTEXT, TEXT, hv ? 1 : 0), a), 0.75f, false);
                if (y >= top - rowH / 2 && y + rowH <= top + lh + rowH / 2) {
                    final PackMixer.Variant fv = v;
                    if (hv && v != null) {
                        // the whole pack at once
                        float bw = 48, bx = lx + lw - bw - 3, by = y + 4;
                        boolean bh = hovered(mouseX, mouseY, bx, by, bw, rowH - 11);
                        roundRect(ctx, bx, by, bw, rowH - 11, 4, alpha(bh ? ACCENT : 0xFF222B25, a));
                        centeredText(ctx, "Use for all", bx + bw / 2, by + 4, textAlpha(bh ? 0xFF0B1A0E : TEXT, a), 0.6f, false);
                        click(lx, y, lw, rowH - 3, () -> pick(id, fv));
                        click(bx, by, bw, rowH - 11, () -> {
                            int n = PackMixer.useForAll(fv.source);
                            dirty = true;
                            UiSound.play(UiSound.Kind.ON);
                            say(n + " things now from " + label(fv.source.name));
                        });
                    } else click(lx, y, lw, rowH - 3, () -> pick(id, fv));
                }
            }
            ctx.disableScissor();
            if (listMax > 0) {
                float bh = Math.max(14, lh * lh / (lh + listMax));
                roundRect(ctx, lx + lw + 3, top + (lh - bh) * (loff / listMax), 2.5f, bh, 1.25f, alpha(0x55FFFFFF, a));
            }
        } else if (!PackMixer.scanning && !PackMixer.items().isEmpty()) {
            centeredText(ctx, "Pick an item", lx + lw / 2, ly + 60, textAlpha(SUBTEXT, a), 0.8f, false);
        }

        // ---------------------------------------------------------------- bottom: status, Reset, Done
        float by = py + ph - 26;
        String st = applying ? "Building your pack…" : System.currentTimeMillis() - statusAt < 4000 ? status
                : dirty ? "Done builds your pack and puts it on top" : PackMixer.active() ? "Your mix is on" : "";
        text(ctx, st, px + 12, by + 5.5f, textAlpha(applying || dirty ? ACCENT : SUBTEXT, a), 0.7f, false);
        float dw = 64, dx = px + pw - 12 - dw;
        boolean dh = hovered(mouseX, mouseY, dx, by, dw, 18);
        roundRect(ctx, dx, by, dw, 18, 6, alpha(dh ? ACCENT : ACCENT_DARK, a));
        centeredText(ctx, dirty ? "Apply" : "Done", dx + dw / 2, by + 5, textAlpha(0xFF0B1A0E, a), 0.9f, false);
        click(dx, by, dw, 18, this::onClose);
        // Presets (save / load mixes) and Export (the mix as a .zip on your PC)
        float leftEnd = dx - 6 - (PackMixer.choice.isEmpty() ? 0 : 64);
        float ew = 52, ex = leftEnd - ew;
        if (!PackMixer.choice.isEmpty()) {
            boolean eh = hovered(mouseX, mouseY, ex, by, ew, 18);
            roundRect(ctx, ex, by, ew, 18, 6, alpha(eh ? ClickGuiScreen.CARD_HOVER : 0xFF1A211D, a));
            centeredText(ctx, exporting ? "Saving…" : "Export", ex + ew / 2, by + 5, textAlpha(eh ? ACCENT : TEXT, a), 0.8f, false);
            click(ex, by, ew, 18, this::export);
            ex -= 6;
        } else ex = leftEnd;
        float pw2 = 56, prx = ex - pw2;
        boolean prh = hovered(mouseX, mouseY, prx, by, pw2, 18);
        roundRect(ctx, prx, by, pw2, 18, 6, alpha(presetsOpen ? ACCENT_DARK : prh ? ClickGuiScreen.CARD_HOVER : 0xFF1A211D, a));
        centeredText(ctx, "Presets", prx + pw2 / 2, by + 5, textAlpha(presetsOpen ? 0xFF0B1A0E : prh ? ACCENT : TEXT, a), 0.8f, false);
        click(prx, by, pw2, 18, () -> {
            presetsOpen = !presetsOpen;
            presetList = PackMixer.presets();
            UiSound.play(UiSound.Kind.CLICK);
        });
        if (!PackMixer.choice.isEmpty()) {
            float rw = 58, rx = dx - rw - 6;
            boolean rh = hovered(mouseX, mouseY, rx, by, rw, 18);
            roundRect(ctx, rx, by, rw, 18, 6, alpha(rh ? 0xFF3A2020 : 0xFF1A211D, a));
            centeredText(ctx, "Reset All", rx + rw / 2, by + 5, textAlpha(rh ? 0xFFFF7A7A : SUBTEXT, a), 0.8f, false);
            click(rx, by, rw, 18, () -> {
                PackMixer.choice.clear();
                PackMixer.save();
                dirty = true;
                UiSound.play(UiSound.Kind.OFF);
                say("Everything back to its default look");
            });
        }

        if (presetsOpen) drawPresets(ctx, mouseX, mouseY, prx, by, a);

        // the hovered item's name
        if (hover != null && !presetsOpen) {
            String from = PackMixer.choice.get(hover);
            String n = name(hover) + (from != null ? "  ·  " + label(from) : "");
            float tw = width(n) * 0.8f + 10, tx = Math.min(mouseX + 8, width - tw - 4), ty = mouseY - 14;
            roundRect(ctx, tx, ty, tw, 12, 4, alpha(0xF0181E1A, a));
            text(ctx, n, tx + 5, ty + 3, textAlpha(TEXT, a), 0.8f, false);
        }
    }

    // ---------------------------------------------------------------- presets, export
    private boolean presetsOpen, exporting;
    private List<String> presetList = List.of();
    private String presetName = "", current;
    private int presetScroll;

    /** The preset panel above the Presets button: a name and Save, then every saved preset with Load and delete. */
    private void drawPresets(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float bx, float by, float a) {
        // a click anywhere else closes it
        click(0, 0, width, height, () -> presetsOpen = false);
        int rows = Math.min(6, presetList.size());
        float w = 190, h = 44 + Math.max(1, rows) * 18, x = Math.max(4, Math.min(bx, width - w - 4)), y = by - h - 6;
        roundRect(ctx, x, y, w, h, 7, alpha(0xF5131915, a));
        roundOutline(ctx, x, y, w, h, 7, 1, alpha(ClickGuiScreen.LINE, a));
        click(x, y, w, h, () -> {});
        text(ctx, "Presets", x + 8, y + 7, textAlpha(TEXT, a), 0.85f, true);
        // the name + Save
        float fy = y + 20, fw = w - 16 - 44;
        roundRect(ctx, x + 8, fy, fw, 16, 5, alpha(0xFF222B25, a));
        boolean caret = (System.currentTimeMillis() / 500) % 2 == 0;
        text(ctx, presetName.isEmpty() ? "Name your mix…" : presetName + (caret ? "_" : ""), x + 13, fy + 4.5f, textAlpha(presetName.isEmpty() ? 0xFF6F7D74 : TEXT, a), 0.72f, false);
        float sx = x + 8 + fw + 4;
        boolean can = !presetName.isBlank() && !PackMixer.choice.isEmpty();
        boolean sh = can && hovered(mouseX, mouseY, sx, fy, 40, 16);
        roundRect(ctx, sx, fy, 40, 16, 5, alpha(!can ? 0xFF1A211D : sh ? ACCENT : ACCENT_DARK, a));
        centeredText(ctx, "Save", sx + 20, fy + 4.5f, textAlpha(can ? 0xFF0B1A0E : 0xFF6F7D74, a), 0.75f, false);
        if (can) click(sx, fy, 40, 16, this::savePreset);
        // the saved ones
        float ly = fy + 22;
        if (presetList.isEmpty()) {
            text(ctx, PackMixer.choice.isEmpty() ? "Mix something, then save it here" : "No presets yet – name this mix and save it", x + 8, ly + 4, textAlpha(SUBTEXT, a), 0.62f, false);
            return;
        }
        presetScroll = Math.max(0, Math.min(presetList.size() - rows, presetScroll));
        for (int i = 0; i < rows; i++) {
            String n = presetList.get(i + presetScroll);
            float ry = ly + i * 18;
            boolean rh = hovered(mouseX, mouseY, x + 4, ry, w - 8, 16), on = n.equals(current);
            if (rh || on) roundRect(ctx, x + 4, ry, w - 8, 16, 4, alpha(on ? 0x30000000 | (ACCENT & 0xFFFFFF) : 0x18FFFFFF, a));
            text(ctx, ellipsize(n, (w - 70) / 0.75f), x + 10, ry + 4.5f, textAlpha(on ? ACCENT : TEXT, a), 0.75f, false);
            float lx = x + w - 56, dx = x + w - 20;
            boolean lh = hovered(mouseX, mouseY, lx, ry + 2, 32, 12), dh = hovered(mouseX, mouseY, dx, ry + 2, 12, 12);
            roundRect(ctx, lx, ry + 2, 32, 12, 4, alpha(lh ? ACCENT : 0xFF222B25, a));
            centeredText(ctx, "Load", lx + 16, ry + 4.5f, textAlpha(lh ? 0xFF0B1A0E : TEXT, a), 0.6f, false);
            centeredText(ctx, "✕", dx + 6, ry + 4.5f, textAlpha(dh ? 0xFFFF7A7A : SUBTEXT, a), 0.65f, false);
            click(x + 4, ry, w - 8, 16, () -> loadPreset(n));
            click(lx, ry + 2, 32, 12, () -> loadPreset(n));
            click(dx, ry + 2, 12, 12, () -> {
                PackMixer.deletePreset(n);
                presetList = PackMixer.presets();
                if (n.equals(current)) current = null;
                UiSound.play(UiSound.Kind.OFF);
                say("Preset \"" + n + "\" deleted");
            });
        }
    }

    private void savePreset() {
        String n = presetName.trim();
        try {
            PackMixer.savePreset(n);
            current = n;
            presetName = "";
            presetList = PackMixer.presets();
            UiSound.play(UiSound.Kind.ON);
            say("Saved as \"" + n + "\"");
        } catch (Exception e) {
            say("Could not save the preset");
        }
    }

    private void loadPreset(String n) {
        try {
            int k = PackMixer.loadPreset(n);
            current = n;
            presetsOpen = false;
            dirty = true;
            PackMixer.scan();
            UiSound.play(UiSound.Kind.ON);
            say("Loaded \"" + n + "\" (" + k + " picks)");
        } catch (Exception e) {
            say("Could not load \"" + n + "\"");
        }
    }

    /** The mix as a normal texture pack .zip on the PC (Downloads), shown in the file browser. */
    private void export() {
        if (exporting) return;
        exporting = true;
        UiSound.play(UiSound.Kind.CLICK);
        Minecraft minecraft = Minecraft.getInstance();
        String n = current != null ? current : "Mix";
        java.util.concurrent.CompletableFuture.supplyAsync(() -> {
            try {
                return PackMixer.export(n);
            } catch (Throwable t) {
                return null;
            }
        }).thenAccept(file -> minecraft.execute(() -> {
            exporting = false;
            if (file == null) {
                say("Could not save the pack");
                return;
            }
            UiSound.play(UiSound.Kind.ON);
            say("Saved " + file.getFileName() + " to " + file.getParent().getFileName());
            PackMixer.reveal(file);
        }));
    }

    private void pick(String id, PackMixer.Variant v) {
        String now = PackMixer.choice.get(id), want = v == null ? null : v.source.name;
        if (want == null ? now == null : want.equals(now)) return;
        if (want == null) PackMixer.choice.remove(id);
        else PackMixer.choice.put(id, want);
        PackMixer.save();
        dirty = true;
        selAnim.snap(0.4f);
        UiSound.play(UiSound.Kind.ON);
    }

    private static String label(String pack) {
        return PackMixer.label(pack);
    }

    /** The "Custom Pick" button: textures from any pack on Modrinth / CurseForge. */
    private void customPick(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float x, float y, float w, float a) {
        boolean h = hovered(mouseX, mouseY, x, y, w, 16);
        roundRect(ctx, x, y, w, 16, 5, alpha(h ? ACCENT : ACCENT_DARK, a));
        centeredText(ctx, "Custom Pick", x + w / 2, y + 4.5f, textAlpha(0xFF0B1A0E, a), 0.75f, false);
        click(x, y, w, 16, () -> {
            UiSound.play(UiSound.Kind.CLICK);
            PackPickScreen.open(this);
        });
    }

    private static String ellipsize(String s, float max) {
        if (width(s) <= max) return s;
        while (s.length() > 1 && width(s + "…") > max) s = s.substring(0, s.length() - 1);
        return s + "…";
    }

    private float chip(GuiGraphicsExtractor ctx, double mx, double my, String label, boolean sel, float x, float y, float a, Runnable r) {
        float w = width(label) * 0.75f + 12;
        boolean hv = hovered(mx, my, x, y, w, 15);
        roundRect(ctx, x, y, w, 15, 5, alpha(sel ? ACCENT_DARK : hv ? ClickGuiScreen.CARD_HOVER : 0xFF1A211D, a));
        centeredText(ctx, label, x + w / 2, y + 4, textAlpha(sel ? 0xFF0B1A0E : SUBTEXT, a), 0.75f, false);
        click(x, y, w, 15, r);
        return x + w + 4;
    }

    private boolean click(double mx, double my, int button) {
        if (button != 0) return false;
        for (int i = clickAreas.size() - 1; i >= 0; i--) {
            float[] r = clickAreas.get(i);
            if (hovered(mx, my, r[0], r[1], r[2], r[3])) {
                clicks.get(i).run();
                if (barDrag) drag(my);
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
        if (presetsOpen) {
            presetScroll -= (int) Math.signum(v);
            return true;
        }
        if (hovered(mx, my, lx0, ly0, lw0 + 6, lh0)) listTarget = Math.max(0, Math.min(listMax, listTarget - (float) v * 26));
        else gridTarget = Math.max(0, Math.min(gridMax, gridTarget - (float) v * 30));
        return true;
    }

    private boolean key(int key, int mods) {
        if (presetsOpen) {
            // typing goes to the preset's name
            if (key == com.mojang.blaze3d.platform.InputConstants.KEY_BACKSPACE && !presetName.isEmpty()) presetName = (mods & com.mojang.blaze3d.platform.InputConstants.MOD_CONTROL) != 0 ? "" : presetName.substring(0, presetName.length() - 1);
            else if ((key == com.mojang.blaze3d.platform.InputConstants.KEY_RETURN || key == com.mojang.blaze3d.platform.InputConstants.KEY_NUMPADENTER) && !presetName.isBlank() && !PackMixer.choice.isEmpty()) savePreset();
            else if (key == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE) presetsOpen = false;
            return true;
        }
        if (key == com.mojang.blaze3d.platform.InputConstants.KEY_BACKSPACE /* backspace */ && !search.isEmpty()) {
            search = (mods & com.mojang.blaze3d.platform.InputConstants.MOD_CONTROL) != 0 ? "" : search.substring(0, search.length() - 1);
            gridTarget = 0;
            return true;
        }
        if (key == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE /* escape */ || key == com.mojang.blaze3d.platform.InputConstants.KEY_RETURN /* enter */) {
            onClose();
            return true;
        }
        return false;
    }

    private boolean type(char c) {
        if (presetsOpen) {
            if (c >= 32 && presetName.length() < 32) presetName += c;
            return true;
        }
        if (c >= 32 && search.length() < 24) {
            search += c;
            gridTarget = 0;
            return true;
        }
        return false;
    }

    /** Leaving: changes are built into the "Slime Mix" pack, which goes on top (and the module on). */
    @Override
    public void onClose() {
        if (applying) return;
        Minecraft minecraft = Minecraft.getInstance();
        if (!dirty) {
            PackMixer.releasePreviews();
            releaseLooks();
            back(minecraft);
            return;
        }
        applying = true;
        java.util.concurrent.CompletableFuture.supplyAsync(() -> {
            try {
                return PackMixer.build();
            } catch (Throwable t) {
                return -1;
            }
        }).thenAccept(n -> minecraft.execute(() -> {
            applying = false;
            dirty = false;
            if (n < 0) {
                say("Could not build the pack – is a pack file open somewhere?");
                return;
            }
            boolean on = n > 0;
            if (ModuleManager.PACK_MIXER != null) ModuleManager.PACK_MIXER.setEnabledSilently(on);
            ConfigManager.save();
            PackMixer.activate(on);
            UiSound.play(UiSound.Kind.ON);
            PackMixer.releasePreviews();
            releaseLooks();
            back(minecraft);
        }));
    }

    private void back(Minecraft minecraft) {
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
