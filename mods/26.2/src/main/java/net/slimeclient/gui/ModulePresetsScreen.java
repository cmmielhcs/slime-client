package net.slimeclient.gui;

import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.slimeclient.config.ModulePresets;
import net.slimeclient.config.ModulePresets.Preset;
import net.slimeclient.games.Game;
import net.slimeclient.games.GameSound;
import net.slimeclient.games.Gfx;
import net.slimeclient.net.SlimeNet;
import net.slimeclient.util.Render2D;

import java.util.ArrayList;
import java.util.List;

/**
 * Right Shift → More → Module Presets (2.34): the Slime presets (Chill Singleplayer, PvP, Hypixel Skyblock …) and your own.
 * Apply one in a click (with Undo), save your current setup with or without settings, and share presets as a code.
 * The owner changes the Slime presets right here: set the modules up, then "Update" a preset or add a new one.
 * The same code on every Minecraft version.
 */
public class ModulePresetsScreen extends SlimeScreen {
    private static final int ACCENT = 0xFF7CFF6B, RED = 0xFFFF5D5D, BLUE = 0xFF4DB8FF, GOLD = 0xFFFFC94D;
    private static boolean mineTab;
    private static boolean withSettings;
    private final Screen parent;
    private final List<float[]> areas = new ArrayList<>();
    private final List<Runnable> actions = new ArrayList<>();
    private final StringBuilder input = new StringBuilder();
    private boolean typing;
    private float open, tab;
    private long lastNanos;
    private float scroll, scrollTo;
    private String message, confirmDelete, codeFor;
    private boolean messageBad;
    private long messageAt;
    /** the setup before the last Apply, for Undo */
    private JsonObject undo;
    private String undoName;
    private long undoAt;
    /** a preset read from a pasted code, waiting for Apply / Save */
    private Preset pasted;
    private boolean busy;
    /** where the code card's three buttons start in {@code areas} */
    private int pastedHits;

    public ModulePresetsScreen(Screen parent) {
        super("Module Presets");
        this.parent = parent;
        this.tab = mineTab ? 1 : 0;
        ModulePresets.fetch();
    }

    public static void open(Screen parent) {
        show(new ModulePresetsScreen(parent));
    }

    private static boolean owner() {
        return SlimeNet.account != null && SlimeNet.account.owner;
    }

    private void hit(float x, float y, float w, float h, Runnable r) {
        areas.add(new float[]{x, y, w, h});
        actions.add(r);
    }

    private void say(String text, boolean bad) {
        message = text;
        messageBad = bad;
        messageAt = System.currentTimeMillis();
    }

    private boolean inWorld() {
        return minecraft != null && minecraft.player != null;
    }

    private void apply(Preset p, JsonObject data) {
        undo = ModulePresets.snapshot(true);
        undoName = p.name;
        undoAt = System.currentTimeMillis();
        ModulePresets.apply(data, inWorld());
        GameSound.play(GameSound.S.COIN);
        say("Applied \"" + p.name + "\"", false);
    }

    private void copy(Preset p, boolean settings) {
        JsonObject data = settings ? p.data : ModulePresets.modulesOnly(p.data);
        String code = ModulePresets.encode(p.name, data);
        try {
            Minecraft.getInstance().keyboardHandler.setClipboard(code);
            say("Code copied" + (settings ? " (modules + settings)" : " (modules only)") + " – paste it anywhere", false);
        } catch (Exception e) {
            say("Could not copy the code", true);
        }
        codeFor = null;
    }

    private String clipboard() {
        try {
            return Minecraft.getInstance().keyboardHandler.getClipboard();
        } catch (Exception e) {
            return "";
        }
    }

    private void pasteCode() {
        Preset p = ModulePresets.decode(clipboard());
        if (p == null) {
            say("No preset code in your clipboard – copy one first (it starts with SLIME-)", true);
            return;
        }
        pasted = p;
        GameSound.play(GameSound.S.PLACE);
    }

    private String typedName(String fallback) {
        String n = ModulePresets.clip(input.toString(), 32);
        return n.isEmpty() ? fallback : n;
    }

    private void saveCurrent() {
        String n = typedName("My preset " + (ModulePresets.mine().size() + 1));
        ModulePresets.addMine(n, withSettings ? ModulePresets.snapshot(true) : ModulePresets.modulesOnly(ModulePresets.snapshot(false)));
        input.setLength(0);
        typing = false;
        mineTab = true;
        scrollTo = 0;
        say("Saved \"" + n + "\"" + (withSettings ? " with settings" : ""), false);
        GameSound.play(GameSound.S.COIN);
    }

    // ------------------------------------------------------------------ owner: the Slime presets
    private void publish(List<Preset> list, String ok) {
        if (busy) return;
        busy = true;
        say("Saving for everyone…", false);
        ModulePresets.publish(list, err -> {
            busy = false;
            if (err == null) say(ok, false);
            else say(err, true);
        });
    }

    private JsonObject ownerData() {
        return withSettings ? ModulePresets.snapshot(true) : ModulePresets.modulesOnly(ModulePresets.snapshot(false));
    }

    private void ownerAdd() {
        List<Preset> l = ModulePresets.officialCopy();
        String n = typedName("New preset");
        l.add(ModulePresets.newOfficial(n, "", ownerData()));
        input.setLength(0);
        typing = false;
        publish(l, "Added \"" + n + "\" for everyone");
    }

    private void ownerUpdate(Preset p) {
        List<Preset> l = ModulePresets.officialCopy();
        for (int i = 0; i < l.size(); i++) {
            if (!l.get(i).id.equals(p.id)) continue;
            String n = input.toString().isBlank() ? p.name : typedName(p.name);
            l.set(i, ModulePresets.newOfficial(n, p.desc, ownerData()));
            l.get(i).id = p.id;
        }
        input.setLength(0);
        typing = false;
        publish(l, "Updated \"" + p.name + "\" for everyone" + (withSettings ? " (with settings)" : ""));
    }

    private void ownerDelete(Preset p) {
        List<Preset> l = ModulePresets.officialCopy();
        l.removeIf(x -> x.id.equals(p.id));
        publish(l, "Removed \"" + p.name + "\"");
    }

    private void ownerMove(Preset p, int d) {
        List<Preset> l = ModulePresets.officialCopy();
        int i = -1;
        for (int k = 0; k < l.size(); k++) if (l.get(k).id.equals(p.id)) i = k;
        int j = i + d;
        if (i < 0 || j < 0 || j >= l.size()) return;
        l.add(j, l.remove(i));
        publish(l, "Moved \"" + p.name + "\"");
    }

    // ------------------------------------------------------------------ drawing
    @Override
    protected void draw(GuiGraphicsExtractor ctx, int mx, int my, float delta) {
        long now = System.nanoTime();
        float dt = lastNanos == 0 ? 0 : Math.min(0.05f, (now - lastNanos) / 1e9f);
        lastNanos = now;
        open = Math.min(1, open + dt * 5);
        tab += ((mineTab ? 1 : 0) - tab) * Math.min(1, dt * 14);
        scroll += (scrollTo - scroll) * Math.min(1, dt * 16);
        areas.clear();
        actions.clear();

        float w = Math.min(width - 16, 470), h = Math.min(height - 16, 300);
        float x = (width - w) / 2, y = (height - h) / 2 + (1 - open) * 10;
        Gfx.glow(ctx, x, y, w, h, 12, Gfx.alpha(Render2D.ACCENT, 0.3f * open), 14);
        Gfx.round(ctx, x, y, w, h, 12, 0xF60B0F0D);
        Gfx.outline(ctx, x, y, w, h, 12, 1, 0xFF1E2621);
        boolean bh = Gfx.in(mx, my, x + 8, y + 8, 22, 18);
        Gfx.round(ctx, x + 8, y + 8, 22, 18, 6, bh ? 0xFF26302A : 0xFF161D19);
        Gfx.center(ctx, "<", x + 19, y + 13, bh ? ACCENT : 0xFFD8E0DA, 1);
        hit(x + 8, y + 8, 22, 18, () -> show(parent));
        Gfx.shadowText(ctx, "Module Presets", x + 38, y + 9, 0xFFFFFFFF, 1.25f);
        Gfx.text(ctx, "Switch your whole setup in one click – or share it as a code", x + 38, y + 22, 0xFF8C9A90, 0.65f);

        // tabs
        float tw = 74, tx = x + w - tw * 2 - 12, ty = y + 10;
        Gfx.round(ctx, tx, ty, tw * 2, 18, 9, 0xFF141A16);
        Gfx.round(ctx, tx + 2 + tab * tw, ty + 2, tw - 4, 14, 7, Gfx.alpha(ACCENT, 0.9f));
        Gfx.center(ctx, "Slime Presets", tx + tw / 2, ty + 5, tab < 0.5f ? 0xFF0B1A0E : 0xFFBFCAC2, 0.65f);
        Gfx.center(ctx, "My Presets (" + ModulePresets.mine().size() + ")", tx + tw * 1.5f, ty + 5, tab >= 0.5f ? 0xFF0B1A0E : 0xFFBFCAC2, 0.65f);
        hit(tx, ty, tw, 18, () -> switchTab(false));
        hit(tx + tw, ty, tw, 18, () -> switchTab(true));

        // list
        List<Preset> list = mineTab ? ModulePresets.mine() : ModulePresets.official();
        float top = y + 36, bottom = y + h - 40, rowH = 40;
        float maxScroll = Math.max(0, list.size() * rowH - (bottom - top));
        scrollTo = Math.max(0, Math.min(scrollTo, maxScroll));
        Preset hovered = null;
        float hoverY = 0;
        ctx.enableScissor((int) x, (int) top, (int) (x + w), (int) bottom);
        if (list.isEmpty()) {
            Gfx.center(ctx, mineTab ? "No presets of your own yet." : "Loading…", x + w / 2, top + 30, 0xFFBFCAC2, 0.85f);
            if (mineTab) Gfx.center(ctx, "Set your modules up, name it below and press Save current.", x + w / 2, top + 44, 0xFF6F7D74, 0.65f);
        }
        boolean isOwner = owner();
        for (int i = 0; i < list.size(); i++) {
            Preset p = list.get(i);
            float ry = top + i * rowH - scroll;
            if (ry + rowH < top || ry > bottom) continue;
            boolean active = ModulePresets.active(p.data);
            boolean hv = Gfx.in(mx, my, x + 10, ry, w - 20, rowH - 5) && my >= top && my < bottom;
            Gfx.round(ctx, x + 10, ry, w - 20, rowH - 5, 8, hv ? 0xFF18201B : 0xFF121814);
            Gfx.outline(ctx, x + 10, ry, w - 20, rowH - 5, 8, 1, active ? Gfx.alpha(ACCENT, 0.7f) : hv ? 0xFF2A352E : 0xFF1A221D);
            Gfx.round(ctx, x + 16, ry + 8, 3, rowH - 21, 1.5f, active ? ACCENT : p.official ? Gfx.alpha(ACCENT, 0.45f) : Gfx.alpha(BLUE, 0.6f));
            Gfx.text(ctx, p.name, x + 25, ry + 6, 0xFFFFFFFF, 0.9f);
            float nx = x + 25 + Gfx.width(p.name, 0.9f) + 6;
            if (active) nx = chip(ctx, "ACTIVE", nx, ry + 6, ACCENT);
            nx = chip(ctx, p.count() + " modules", nx, ry + 6, 0xFF8C9A90);
            if (p.hasSettings()) nx = chip(ctx, "+ settings", nx, ry + 6, GOLD);
            List<String> srv = ModulePresets.serversOf(p);
            if (!srv.isEmpty()) chip(ctx, "Auto on " + (srv.size() == 1 ? srv.get(0) : srv.get(0) + " +" + (srv.size() - 1)), nx, ry + 6, BLUE);
            String sub = p.desc.isEmpty() ? String.join(" · ", ModulePresets.onNames(p.data)) : p.desc;
            float subMax = w - 20 - 25 - buttonsWidth(p, isOwner) - 14;
            Gfx.text(ctx, fit(sub, subMax, 0.6f), x + 25, ry + 19, 0xFF7F8D84, 0.6f);
            if (hv) {
                hovered = p;
                hoverY = ry;
            }

            // buttons, right to left
            float bx = x + w - 18, by = ry + (rowH - 5) / 2 - 7;
            if (p.id.equals(codeFor)) {
                bx -= 60;
                Gfx.button(ctx, "+ Settings", bx, by, 58, 14, mx, my, GOLD, false);
                final Preset fp = p;
                hit(bx, by, 58, 14, () -> copy(fp, true));
                bx -= 70;
                Gfx.button(ctx, "Modules only", bx, by, 66, 14, mx, my, BLUE, true);
                hit(bx, by, 66, 14, () -> copy(fp, false));
                Gfx.text(ctx, "Copy:", bx - 26, by + 4, 0xFF8C9A90, 0.6f);
                continue;
            }
            final Preset fp = p;
            if (!p.official || isOwner) {
                boolean sure = (p.id + p.official).equals(confirmDelete);
                float dw = sure ? 46 : 16;
                bx -= dw;
                Gfx.button(ctx, sure ? "Delete?" : "x", bx, by, dw, 14, mx, my, RED, sure);
                hit(bx, by, dw, 14, () -> {
                    if (!(fp.id + fp.official).equals(confirmDelete)) {
                        confirmDelete = fp.id + fp.official;
                        return;
                    }
                    confirmDelete = null;
                    if (fp.official) ownerDelete(fp);
                    else {
                        ModulePresets.unbindAll(fp);
                        ModulePresets.mine().remove(fp);
                        ModulePresets.saveMine();
                        say("Deleted \"" + fp.name + "\"", false);
                    }
                });
                bx -= 4;
            }
            if (p.official && isOwner) {
                bx -= 44;
                Gfx.button(ctx, "Update", bx, by, 42, 14, mx, my, GOLD, false);
                hit(bx, by, 42, 14, () -> ownerUpdate(fp));
                bx -= 14;
                Gfx.button(ctx, "v", bx, by, 12, 14, mx, my, 0xFF8C9A90, false);
                hit(bx, by, 12, 14, () -> ownerMove(fp, 1));
                bx -= 14;
                Gfx.button(ctx, "^", bx, by, 12, 14, mx, my, 0xFF8C9A90, false);
                hit(bx, by, 12, 14, () -> ownerMove(fp, -1));
                bx -= 4;
            }
            bx -= 38;
            Gfx.button(ctx, "Code", bx, by, 36, 14, mx, my, BLUE, false);
            hit(bx, by, 36, 14, () -> {
                if (fp.hasSettings()) codeFor = fp.id;
                else copy(fp, false);
            });
            // 2.37: put this preset on by itself whenever you join the server you are on now
            String here = ModulePresets.currentServer();
            boolean bound = here != null && ModulePresets.serversOf(fp).contains(here);
            boolean anyBound = !ModulePresets.serversOf(fp).isEmpty();
            bx -= 46;
            Gfx.button(ctx, bound ? "Linked" : "Server", bx, by, 44, 14, mx, my, BLUE, bound);
            hit(bx, by, 44, 14, () -> {
                if (here == null) {
                    if (anyBound) {
                        ModulePresets.unbindAll(fp);
                        say("\"" + fp.name + "\" no longer goes on by itself", false);
                    } else say("Join a server first – then this preset goes on every time you join it", true);
                    return;
                }
                boolean on = ModulePresets.toggleServer(fp, here);
                GameSound.play(on ? GameSound.S.COIN : GameSound.S.PLACE);
                say(on ? "\"" + fp.name + "\" now goes on every time you join " + here : "\"" + fp.name + "\" no longer goes on for " + here, false);
            });
            bx -= 50;
            Gfx.button(ctx, active ? "Applied" : "Apply", bx, by, 46, 14, mx, my, ACCENT, !active);
            hit(bx, by, 46, 14, () -> apply(fp, fp.data));
        }
        ctx.disableScissor();
        if (maxScroll > 0) {
            float trackH = bottom - top, thumb = Math.max(16, trackH * (bottom - top) / (bottom - top + maxScroll));
            Gfx.round(ctx, x + w - 6, top + (trackH - thumb) * (scroll / maxScroll), 2, thumb, 1, 0x66FFFFFF);
        }

        // bottom bar: name, modules only / + settings, save, paste
        float fy = y + h - 30, fx = x + 10;
        float pasteW = 70, saveW = isOwner && !mineTab ? 96 : 84, segW = 128;
        float fw = w - 20 - pasteW - saveW - segW - 12;
        Gfx.round(ctx, fx, fy, fw, 20, 6, 0xFF141A16);
        Gfx.outline(ctx, fx, fy, fw, 20, 6, 1, typing ? Gfx.alpha(ACCENT, 0.8f) : 0xFF26302A);
        hit(fx, fy, fw, 20, () -> typing = true);
        boolean caret = typing && (System.currentTimeMillis() / 500) % 2 == 0;
        if (input.isEmpty() && !typing) Gfx.text(ctx, "Name your preset…", fx + 7, fy + 6.5f, 0xFF5C6B61, 0.8f);
        else Gfx.text(ctx, fit(input + (caret ? "_" : ""), fw - 12, 0.8f), fx + 7, fy + 6.5f, 0xFFFFFFFF, 0.8f);
        float sx = fx + fw + 4;
        Gfx.round(ctx, sx, fy, segW, 20, 6, 0xFF141A16);
        Gfx.round(ctx, sx + 2 + (withSettings ? segW / 2 : 0), fy + 2, segW / 2 - 4, 16, 5, withSettings ? Gfx.alpha(GOLD, 0.9f) : Gfx.alpha(BLUE, 0.9f));
        Gfx.center(ctx, "Modules only", sx + segW / 4, fy + 6.5f, !withSettings ? 0xFF06121C : 0xFFBFCAC2, 0.62f);
        Gfx.center(ctx, "+ Settings", sx + segW * 0.75f, fy + 6.5f, withSettings ? 0xFF1F1500 : 0xFFBFCAC2, 0.62f);
        hit(sx, fy, segW / 2, 20, () -> withSettings = false);
        hit(sx + segW / 2, fy, segW / 2, 20, () -> withSettings = true);
        float vx = sx + segW + 4;
        if (isOwner && !mineTab) {
            Gfx.button(ctx, busy ? "Saving…" : "+ Slime preset", vx, fy, saveW, 20, mx, my, GOLD, true);
            hit(vx, fy, saveW, 20, this::ownerAdd);
        } else {
            Gfx.button(ctx, "Save current", vx, fy, saveW, 20, mx, my, ACCENT, true);
            hit(vx, fy, saveW, 20, this::saveCurrent);
        }
        Gfx.button(ctx, "Paste code", vx + saveW + 4, fy, pasteW, 20, mx, my, BLUE, false);
        hit(vx + saveW + 4, fy, pasteW, 20, this::pasteCode);
        if (isOwner && !mineTab && ModulePresets.officialFromServer) {
            String rs = "Reset to built-in";
            float rw = Gfx.width(rs, 0.55f);
            boolean rh = Gfx.in(mx, my, x + w - 14 - rw, y + 29, rw, 7);
            Gfx.text(ctx, rs, x + w - 14 - rw, y + 29, rh ? RED : 0xFF5C6B61, 0.55f);
            hit(x + w - 14 - rw, y + 29, rw, 7, () -> publish(null, "Slime presets are back to the built-in ones"));
        }

        // which modules a preset turns on
        if (hovered != null && pasted == null) tooltip(ctx, hovered, x, w, hoverY + rowH - 3, top, bottom);
        if (pasted != null) drawPasted(ctx, mx, my, x, y, w, h);

        // toast with Undo
        long t = System.currentTimeMillis();
        if (undo != null && t - undoAt < 8000) {
            String s = "Applied \"" + undoName + "\"";
            float tw2 = Gfx.width(s, 0.75f) + 70, tx2 = x + w / 2 - tw2 / 2, ty2 = y + h - 56;
            Gfx.round(ctx, tx2, ty2, tw2, 20, 7, 0xF0122016);
            Gfx.outline(ctx, tx2, ty2, tw2, 20, 7, 1, Gfx.alpha(ACCENT, 0.5f));
            Gfx.text(ctx, s, tx2 + 10, ty2 + 6.5f, 0xFFB8FFB0, 0.75f);
            Gfx.button(ctx, "Undo", tx2 + tw2 - 50, ty2 + 3, 42, 14, mx, my, ACCENT, false);
            hit(tx2 + tw2 - 50, ty2 + 3, 42, 14, () -> {
                JsonObject back = undo;
                undo = null;
                ModulePresets.apply(back, inWorld());
                say("Back to your setup from before", false);
            });
        } else if (message != null && t - messageAt < 3500) {
            float mw = Gfx.width(message, 0.75f) + 20;
            Gfx.round(ctx, x + w / 2 - mw / 2, y + h - 54, mw, 16, 6, messageBad ? 0xF0201A1A : 0xF0122016);
            Gfx.center(ctx, message, x + w / 2, y + h - 49.5f, messageBad ? 0xFFFFB0B0 : 0xFFB8FFB0, 0.75f);
        }
    }

    private void switchTab(boolean mine) {
        if (mineTab == mine) return;
        mineTab = mine;
        scrollTo = 0;
        scroll = 0;
        codeFor = null;
        confirmDelete = null;
    }

    private static float buttonsWidth(Preset p, boolean owner) {
        float w = 50 + 38 + 46;
        if (!p.official || owner) w += 20;
        if (p.official && owner) w += 76;
        return w;
    }

    private static float chip(GuiGraphicsExtractor ctx, String s, float x, float y, int color) {
        float cw = Gfx.width(s, 0.5f) + 8;
        Gfx.round(ctx, x, y, cw, 9, 4, Gfx.alpha(color, 0.16f));
        Gfx.text(ctx, s, x + 4, y + 2, color, 0.5f);
        return x + cw + 4;
    }

    private static String fit(String s, float maxW, float sc) {
        if (Gfx.width(s, sc) <= maxW) return s;
        String t = s;
        while (t.length() > 1 && Gfx.width(t + "…", sc) > maxW) t = t.substring(0, t.length() - 1);
        return t.trim() + "…";
    }

    private void tooltip(GuiGraphicsExtractor ctx, Preset p, float x, float w, float y, float top, float bottom) {
        List<String> names = ModulePresets.onNames(p.data);
        if (names.isEmpty()) return;
        float maxW = w - 60;
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String n : names) {
            String next = line.isEmpty() ? n : line + " · " + n;
            if (Gfx.width(next, 0.6f) > maxW && !line.isEmpty()) {
                lines.add(line.toString());
                line = new StringBuilder(n);
            } else line = new StringBuilder(next);
        }
        if (!line.isEmpty()) lines.add(line.toString());
        if (lines.size() > 5) {
            lines = new ArrayList<>(lines.subList(0, 5));
            lines.set(4, lines.get(4) + " …");
        }
        float th = 14 + lines.size() * 9, tx = x + 30;
        float ty = y + th > bottom ? y - (36 + th) - 2 : y;
        ty = Math.max(top, ty);
        Gfx.round(ctx, tx, ty, maxW + 12, th, 6, 0xF8060908);
        Gfx.outline(ctx, tx, ty, maxW + 12, th, 6, 1, Gfx.alpha(ACCENT, 0.35f));
        Gfx.text(ctx, "Turns on:", tx + 6, ty + 4, ACCENT, 0.55f);
        for (int i = 0; i < lines.size(); i++) Gfx.text(ctx, lines.get(i), tx + 6, ty + 12 + i * 9, 0xFFD8E0DA, 0.6f);
    }

    private void drawPasted(GuiGraphicsExtractor ctx, int mx, int my, float x, float y, float w, float h) {
        ctx.fill((int) x, (int) y, (int) (x + w), (int) (y + h), 0xA0000000);
        float cw = Math.min(w - 40, 300), ch = 96, cx = x + (w - cw) / 2, cy = y + (h - ch) / 2;
        Gfx.glow(ctx, cx, cy, cw, ch, 10, Gfx.alpha(BLUE, 0.35f), 12);
        Gfx.round(ctx, cx, cy, cw, ch, 10, 0xFF0E1412);
        Gfx.outline(ctx, cx, cy, cw, ch, 10, 1, Gfx.alpha(BLUE, 0.6f));
        Gfx.text(ctx, "Preset from a code", cx + 12, cy + 10, 0xFF8C9A90, 0.6f);
        Gfx.shadowText(ctx, fit(pasted.name, cw - 24, 1.05f), cx + 12, cy + 20, 0xFFFFFFFF, 1.05f);
        float nx = chip(ctx, pasted.count() + " modules", cx + 12, cy + 35, 0xFF8C9A90);
        chip(ctx, pasted.hasSettings() ? "+ settings" : "modules only", nx, cy + 35, pasted.hasSettings() ? GOLD : BLUE);
        Gfx.text(ctx, fit(String.join(" · ", ModulePresets.onNames(pasted.data)), cw - 24, 0.55f), cx + 12, cy + 49, 0xFF7F8D84, 0.55f);
        float bw = (cw - 32) / 3, by = cy + ch - 26;
        Preset p = pasted;
        pastedHits = areas.size();
        Gfx.button(ctx, "Apply", cx + 12, by, bw, 16, mx, my, ACCENT, true);
        hit(cx + 12, by, bw, 16, () -> {
            pasted = null;
            apply(p, p.data);
        });
        Gfx.button(ctx, "Save to mine", cx + 16 + bw, by, bw, 16, mx, my, BLUE, false);
        hit(cx + 16 + bw, by, bw, 16, () -> {
            pasted = null;
            ModulePresets.addMine(p.name, p.data);
            mineTab = true;
            scrollTo = 0;
            say("Saved \"" + p.name + "\" to My Presets", false);
        });
        Gfx.button(ctx, "Cancel", cx + 20 + bw * 2, by, bw, 16, mx, my, RED, false);
        hit(cx + 20 + bw * 2, by, bw, 16, () -> pasted = null);
    }

    @Override
    protected boolean click(double mx, double my, int button) {
        if (pasted != null) {
            // only the overlay's buttons count
            for (int i = pastedHits; i < Math.min(areas.size(), pastedHits + 3); i++) {
                float[] r = areas.get(i);
                if (Gfx.in((float) mx, (float) my, r[0], r[1], r[2], r[3])) {
                    GameSound.play(GameSound.S.TICK, 1.4f, 0.5f);
                    actions.get(i).run();
                    return true;
                }
            }
            return true;
        }
        for (int i = areas.size() - 1; i >= 0; i--) {
            float[] r = areas.get(i);
            if (Gfx.in((float) mx, (float) my, r[0], r[1], r[2], r[3])) {
                GameSound.play(GameSound.S.TICK, 1.4f, 0.5f);
                boolean wasTyping = typing;
                actions.get(i).run();
                if (wasTyping && typing && !Gfx.in((float) mx, (float) my, r[0], r[1], r[2], r[3])) typing = false;
                return true;
            }
        }
        typing = false;
        confirmDelete = null;
        codeFor = null;
        return false;
    }

    @Override
    protected boolean scroll(double mx, double my, double amount) {
        scrollTo -= (float) amount * 24;
        return true;
    }

    @Override
    protected boolean key(int key, int mods) {
        if (key == Game.ESC) {
            if (pasted != null) pasted = null;
            else if (codeFor != null) codeFor = null;
            else if (typing) typing = false;
            else show(parent);
            return true;
        }
        boolean ctrl = (mods & 2) != 0;
        if (key == com.mojang.blaze3d.platform.InputConstants.KEY_V && ctrl) { // Ctrl+V: into the name field, or read a code
            if (typing) {
                String c = clipboard();
                if (ModulePresets.decode(c) != null) pasteCode();
                else for (char ch : c.toCharArray()) type(ch);
            } else pasteCode();
            return true;
        }
        if (!typing) return false;
        if (key == Game.ENTER || key == 335) {
            if (owner() && !mineTab) ownerAdd();
            else saveCurrent();
            return true;
        }
        if (key == Game.BACKSPACE) {
            if (!input.isEmpty()) input.setLength(input.length() - 1);
            return true;
        }
        return true;
    }

    @Override
    protected boolean type(char c) {
        if (!typing || c < 32) return false;
        if (input.length() < 32) input.append(c);
        return true;
    }
}
