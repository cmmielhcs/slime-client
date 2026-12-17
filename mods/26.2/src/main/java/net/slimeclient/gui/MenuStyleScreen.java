package net.slimeclient.gui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.slimeclient.games.GameSound;
import net.slimeclient.games.Gfx;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.module.impl.RenderModules;
import net.slimeclient.util.Render2D;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * 2.37: Customize the main menu – pick a background (eight free ones, four Interactive ones that move to your music and
 * My Photo: both Slime+), see it live, and set how dark it is, the floating cubes and where the buttons sit.
 */
public class MenuStyleScreen extends SlimeScreen {
    private static final int GOLD = 0xFFFFC94D, RED = 0xFFFF6B6B;
    private final Screen parent;
    private final List<float[]> areas = new ArrayList<>();
    private final List<Runnable> actions = new ArrayList<>();
    private final long opened = System.currentTimeMillis();
    private float scroll, scrollTo, open;
    private long lastNs;
    private String message;
    private boolean messageBad, draggingDark;
    private long messageAt;
    private float darkX, darkW;

    public MenuStyleScreen(Screen parent) {
        super("Customize Main Menu");
        this.parent = parent;
    }

    private RenderModules.SlimeMenu menu() {
        return ModuleManager.SLIME_MENU;
    }

    private float t() {
        return (System.currentTimeMillis() - opened) / 1000f + 3;
    }

    private void hit(float x, float y, float w, float h, Runnable r) {
        areas.add(new float[]{x, y, w, h});
        actions.add(r);
    }

    private void say(String s, boolean bad) {
        message = s;
        messageBad = bad;
        messageAt = System.currentTimeMillis();
    }

    @Override
    protected void drawBackground(GuiGraphicsExtractor ctx) {
        // the chosen background behind the panel, so you see it at full size too
        if (!MenuBackgrounds.draw(ctx, menu().background.get(), 0, 0, width, height, t(), false)) ctx.fill(0, 0, width, height, 0xFF0A100C);
        ctx.fill(0, 0, width, height, 0xB0050806);
    }

    @Override
    protected void draw(GuiGraphicsExtractor ctx, int mx, int my, float delta) {
        long now = System.nanoTime();
        float dt = lastNs == 0 ? 0 : Math.min(0.05f, (now - lastNs) / 1e9f);
        lastNs = now;
        open = Math.min(1, open + dt * 5);
        scroll += (scrollTo - scroll) * Math.min(1, dt * 16);
        areas.clear();
        actions.clear();
        var m = menu();
        boolean plus = MenuBackgrounds.plus();

        float w = Math.min(width - 16, 520), h = Math.min(height - 16, 310);
        float x = (width - w) / 2, y = (height - h) / 2 + (1 - open) * 10;
        Gfx.glow(ctx, x, y, w, h, 12, Gfx.alpha(Render2D.ACCENT, 0.3f * open), 14);
        Gfx.round(ctx, x, y, w, h, 12, 0xF60B0F0D);
        Gfx.outline(ctx, x, y, w, h, 12, 1, 0xFF1E2621);
        boolean bh = Gfx.in(mx, my, x + 8, y + 8, 22, 18);
        Gfx.round(ctx, x + 8, y + 8, 22, 18, 6, bh ? 0xFF26302A : 0xFF161D19);
        Gfx.center(ctx, "<", x + 19, y + 13, bh ? Render2D.ACCENT : 0xFFD8E0DA, 1);
        hit(x + 8, y + 8, 22, 18, () -> show(parent));
        Gfx.text(ctx, "Customize Main Menu", x + 38, y + 9, 0xFFFFFFFF, 1.25f);
        Gfx.text(ctx, "Backgrounds, music-reactive Interactive ones and your own photo", x + 38, y + 22, 0xFF8C9A90, 0.65f);

        // ---------------------------------------------------------------- live preview (left)
        float pw = Math.min(184, w * 0.4f), ph = pw * 9 / 16f, px = x + 12, py = y + 40;
        ctx.enableScissor((int) px, (int) py, (int) (px + pw), (int) (py + ph));
        String sel = m.background.get();
        if (!MenuBackgrounds.draw(ctx, sel, px, py, pw, ph, t(), false)) MenuBackgrounds.draw(ctx, sel, px, py, pw, ph, t(), true);
        ctx.fill((int) px, (int) py, (int) (px + pw), (int) (py + ph), Gfx.alpha(0xFF000000, m.darkness.f() / 55f * (sel.equals("Panorama") ? 0.78f : 0.39f)));
        miniMenu(ctx, px, py, pw, ph, m);
        ctx.disableScissor();
        Gfx.outline(ctx, px, py, pw, ph, 6, 1, 0x40FFFFFF);
        MenuBackgrounds.Bg cur = MenuBackgrounds.byId(sel);
        Gfx.text(ctx, cur.name(), px, py + ph + 6, 0xFFFFFFFF, 0.9f);
        if (cur.plus() && !plus) Gfx.text(ctx, "Needs Slime+ – shows Slime Night until then", px, py + ph + 17, GOLD, 0.6f);
        else if (cur.interactive()) Gfx.text(ctx, "Moves to the music your PC plays", px, py + ph + 17, 0xFF8C9A90, 0.6f);

        // settings under the preview
        float sy = py + ph + 29;
        // darkness slider
        Gfx.text(ctx, "Darkness", px, sy, 0xFFBFCAC2, 0.7f);
        Gfx.text(ctx, m.darkness.get().intValue() + "%", px + pw - Gfx.width(m.darkness.get().intValue() + "%", 0.7f), sy, 0xFFBFCAC2, 0.7f);
        darkX = px;
        darkW = pw;
        float f = m.darkness.f() / 90f;
        Gfx.round(ctx, px, sy + 11, pw, 4, 2, 0xFF1A221D);
        Gfx.round(ctx, px, sy + 11, Math.max(4, pw * f), 4, 2, Render2D.ACCENT);
        Gfx.round(ctx, px + pw * f - 4, sy + 9, 8, 8, 4, 0xFFFFFFFF);
        hit(px - 4, sy + 6, pw + 8, 14, () -> {
            draggingDark = true;
            setDark(mouseX);
        });
        sy += 22;
        toggle(ctx, "Floating cubes", m.particles.on(), px, sy, pw, mx, my, () -> m.particles.toggle());
        sy += 15;
        // layout
        Gfx.text(ctx, "Buttons", px, sy + 3, 0xFFBFCAC2, 0.7f);
        float segW = 100, segX = px + pw - segW;
        Gfx.round(ctx, segX, sy, segW, 14, 5, 0xFF141A16);
        boolean left = m.layout.is("Left");
        Gfx.round(ctx, segX + 2 + (left ? segW / 2 : 0), sy + 2, segW / 2 - 4, 10, 4, Gfx.alpha(Render2D.ACCENT, 0.9f));
        Gfx.center(ctx, "Center", segX + segW / 4, sy + 4, !left ? 0xFF0B1A0E : 0xFFBFCAC2, 0.6f);
        Gfx.center(ctx, "Left", segX + segW * 0.75f, sy + 4, left ? 0xFF0B1A0E : 0xFFBFCAC2, 0.6f);
        hit(segX, sy, segW / 2, 14, () -> m.layout.set("Center"));
        hit(segX + segW / 2, sy, segW / 2, 14, () -> m.layout.set("Left"));
        sy += 18;
        if (sel.equals("My Photo")) {
            boolean has = MenuBackgrounds.hasPhoto();
            Gfx.button(ctx, has ? "Change photo…" : "Pick a photo…", px, sy, has ? pw - 58 : pw, 16, mx, my, GOLD, true);
            hit(px, sy, has ? pw - 58 : pw, 16, this::pickPhoto);
            if (has) {
                Gfx.button(ctx, "Remove", px + pw - 54, sy, 54, 16, mx, my, RED, false);
                hit(px + pw - 54, sy, 54, 16, () -> {
                    MenuBackgrounds.removePhoto();
                    say("Photo removed", false);
                });
            }
            Gfx.text(ctx, "…or drop a picture on this window", px, sy + 20, 0xFF6F7D74, 0.55f);
        }

        // ---------------------------------------------------------------- the backgrounds (right)
        float gx = px + pw + 14, gw = x + w - 12 - gx, top = y + 40, bottom = y + h - 12;
        int cols = 3;
        float gap = 6, cw = (gw - gap * (cols - 1) - 6) / cols, chh = cw * 9 / 16f + 14;
        List<Object> rows = new ArrayList<>();
        rows.add("BACKGROUNDS");
        List<MenuBackgrounds.Bg> free = new ArrayList<>(), inter = new ArrayList<>(), mine = new ArrayList<>();
        for (MenuBackgrounds.Bg b : MenuBackgrounds.ALL) (b.interactive() ? inter : b.plus() ? mine : free).add(b);
        float content = 0;
        // lay out: header 14, rows of cards
        List<float[]> pos = new ArrayList<>();
        List<MenuBackgrounds.Bg> order = new ArrayList<>();
        List<String> heads = List.of("BACKGROUNDS", "INTERACTIVE  ·  SLIME+", "YOUR PHOTO  ·  SLIME+");
        List<List<MenuBackgrounds.Bg>> groups = List.of(free, inter, mine);
        List<float[]> headPos = new ArrayList<>();
        for (int g = 0; g < 3; g++) {
            headPos.add(new float[]{content});
            content += 14;
            List<MenuBackgrounds.Bg> l = groups.get(g);
            for (int i = 0; i < l.size(); i++) {
                pos.add(new float[]{(i % cols) * (cw + gap), content + (i / cols) * (chh + gap)});
                order.add(l.get(i));
            }
            content += ((l.size() + cols - 1) / cols) * (chh + gap) + 4;
        }
        float maxScroll = Math.max(0, content - (bottom - top));
        scrollTo = Math.max(0, Math.min(scrollTo, maxScroll));
        ctx.enableScissor((int) gx, (int) top, (int) (gx + gw), (int) bottom);
        for (int g = 0; g < 3; g++) {
            float hy = top + headPos.get(g)[0] - scroll;
            Gfx.text(ctx, heads.get(g), gx, hy + 3, g == 0 ? 0xFF8C9A90 : GOLD, 0.6f);
        }
        for (int i = 0; i < order.size(); i++) {
            MenuBackgrounds.Bg b = order.get(i);
            float cx = gx + pos.get(i)[0], cy = top + pos.get(i)[1] - scroll;
            if (cy + chh < top || cy > bottom) continue;
            boolean on = b.id().equals(sel), hv = Gfx.in(mx, my, cx, cy, cw, chh) && my >= top && my < bottom;
            boolean locked = b.plus() && !plus;
            float ih = cw * 9 / 16f;
            Gfx.round(ctx, cx, cy, cw, chh, 6, hv ? 0xFF18201B : 0xFF121814);
            int sx0 = (int) Math.max(cx + 2, gx), sy0 = (int) Math.max(cy + 2, top), sx1 = (int) (cx + cw - 2), sy1 = (int) Math.min(cy + 2 + ih - 2, bottom);
            if (sy1 > sy0) {
                ctx.enableScissor(sx0, sy0, sx1, sy1);
                MenuBackgrounds.draw(ctx, b.id(), cx + 2, cy + 2, cw - 4, ih - 2, t() + i * 1.7f, true);
                if (locked) ctx.fill(sx0, sy0, sx1, sy1, 0x70000000);
                ctx.disableScissor();
            }
            Gfx.outline(ctx, cx, cy, cw, chh, 6, on ? 1.5f : 1, on ? Render2D.ACCENT : hv ? 0xFF2A352E : 0xFF1A221D);
            Gfx.text(ctx, b.name(), cx + 5, cy + ih + 3, on ? Render2D.ACCENT : 0xFFE0E8E2, 0.6f);
            if (b.plus()) {
                String chip = locked ? "SLIME+" : b.interactive() ? "MUSIC" : "PHOTO";
                float chw = Gfx.width(chip, 0.45f) + 6;
                Gfx.round(ctx, cx + cw - chw - 4, cy + 4, chw, 8, 3, locked ? Gfx.alpha(GOLD, 0.9f) : Gfx.alpha(0xFF000000, 0.6f));
                Gfx.text(ctx, chip, cx + cw - chw - 1, cy + 5.5f, locked ? 0xFF2A1A00 : GOLD, 0.45f);
            }
            if (on) Gfx.round(ctx, cx + 4, cy + 4, 6, 6, 3, Render2D.ACCENT);
            final MenuBackgrounds.Bg fb = b;
            if (my >= top && my < bottom) hit(cx, cy, cw, chh, () -> pick(fb));
        }
        ctx.disableScissor();
        if (maxScroll > 0) {
            float trackH = bottom - top, thumb = Math.max(16, trackH * trackH / (trackH + maxScroll));
            Gfx.round(ctx, gx + gw - 3, top, 3, trackH, 1.5f, 0x22FFFFFF);
            Gfx.round(ctx, gx + gw - 3, top + (trackH - thumb) * (scroll / maxScroll), 3, thumb, 1.5f, Gfx.alpha(Render2D.ACCENT, 0.8f));
        }

        if (message != null && System.currentTimeMillis() - messageAt < 3500) {
            float mw = Gfx.width(message, 0.75f) + 20;
            Gfx.round(ctx, x + w / 2 - mw / 2, y + h - 26, mw, 16, 6, messageBad ? 0xF0201A1A : 0xF0122016);
            Gfx.center(ctx, message, x + w / 2, y + h - 21.5f, messageBad ? 0xFFFFB0B0 : 0xFFB8FFB0, 0.75f);
        }
        String photoErr = MenuBackgrounds.photoError;
        if (photoErr != null) {
            say(photoErr, true);
            MenuBackgrounds.photoError = null;
        }
    }

    private double mouseX;

    /** the menu in small: logo and buttons, so you see how it looks */
    private void miniMenu(GuiGraphicsExtractor ctx, float x, float y, float w, float h, RenderModules.SlimeMenu m) {
        float bw = w * 0.36f, cx = m.layout.is("Left") ? x + w * 0.08f + bw / 2 : x + w / 2;
        Gfx.center(ctx, "SLIME CLIENT", cx, y + h * 0.2f, 0xFFFFFFFF, Math.max(0.5f, w / 260f));
        for (int i = 0; i < 4; i++) {
            float by = y + h * 0.36f + i * h * 0.13f;
            Gfx.round(ctx, cx - bw / 2, by, bw, h * 0.1f, 3, 0xA0101512);
            Gfx.outline(ctx, cx - bw / 2, by, bw, h * 0.1f, 3, 1, Gfx.alpha(Render2D.ACCENT, 0.5f));
        }
    }

    private void toggle(GuiGraphicsExtractor ctx, String label, boolean on, float x, float y, float w, int mx, int my, Runnable r) {
        Gfx.text(ctx, label, x, y + 3, 0xFFBFCAC2, 0.7f);
        float tx = x + w - 24;
        Gfx.round(ctx, tx, y, 24, 12, 6, on ? Render2D.ACCENT : 0xFF26302A);
        Gfx.round(ctx, tx + (on ? 13 : 1), y + 1, 10, 10, 5, 0xFFFFFFFF);
        hit(x, y - 2, w, 16, r);
    }

    private void pick(MenuBackgrounds.Bg b) {
        if (b.plus() && !MenuBackgrounds.plus()) {
            GameSound.play(GameSound.S.SOFT);
            say((b.interactive() ? "Interactive backgrounds" : "Your own photo") + " come with Slime+ – get it in the launcher", true);
            return;
        }
        menu().background.set(b.id());
        net.slimeclient.config.ConfigManager.save();
        GameSound.play(GameSound.S.SELECT);
        if (b.id().equals("My Photo") && !MenuBackgrounds.hasPhoto()) pickPhoto();
    }

    private void pickPhoto() {
        if (!MenuBackgrounds.plus()) {
            say("Your own photo comes with Slime+", true);
            return;
        }
        // LWJGL's tinyfd: shipped with most Minecraft versions, not with all – so looked up, not linked
        Thread th = new Thread(() -> {
            try {
                Class<?> fd = Class.forName("org.lwjgl.util.tinyfd.TinyFileDialogs");
                java.lang.reflect.Method openM = null;
                for (var mm : fd.getMethods())
                    if (mm.getName().equals("tinyfd_openFileDialog") && mm.getParameterCount() == 5 && mm.getParameterTypes()[0] == CharSequence.class) openM = mm;
                if (openM == null) throw new IllegalStateException("no tinyfd");
                String r = (String) openM.invoke(null, "Slime Client – pick a photo for the main menu", null, null, "Pictures (*.png, *.jpg)", false);
                if (r != null && !r.isBlank()) usePhoto(Path.of(r.split("\\|")[0]));
            } catch (Throwable e) {
                minecraft.execute(() -> say("The file picker didn't open – drop the picture on this window instead", true));
            }
        }, "Slime photo picker");
        th.setDaemon(true);
        th.start();
    }

    private void usePhoto(Path p) {
        MenuBackgrounds.setPhoto(p).thenAccept(ok -> minecraft.execute(() -> {
            if (!ok) return;
            menu().background.set("My Photo");
            net.slimeclient.config.ConfigManager.save();
            say("Your photo is the main menu background now", false);
            GameSound.play(GameSound.S.COIN);
        }));
    }

    @Override
    public void onFilesDrop(List<Path> paths) {
        if (paths.isEmpty()) return;
        if (!MenuBackgrounds.plus()) {
            say("Your own photo comes with Slime+", true);
            return;
        }
        usePhoto(paths.get(0));
    }

    private void setDark(double mx) {
        float f = (float) Math.max(0, Math.min(1, (mx - darkX) / Math.max(1, darkW)));
        menu().darkness.set((double) Math.round(f * 90));
    }

    @Override
    protected boolean click(double mx, double my, int button) {
        mouseX = mx;
        if (button != 0) return false;
        for (int i = areas.size() - 1; i >= 0; i--) {
            float[] a = areas.get(i);
            if (Gfx.in((float) mx, (float) my, a[0], a[1], a[2], a[3])) {
                actions.get(i).run();
                return true;
            }
        }
        return false;
    }

    @Override
    protected boolean drag(double mx, double my, int button) {
        if (draggingDark) {
            setDark(mx);
            return true;
        }
        return false;
    }

    @Override
    protected boolean release(double mx, double my, int button) {
        if (draggingDark) {
            draggingDark = false;
            net.slimeclient.config.ConfigManager.save();
            return true;
        }
        return false;
    }

    @Override
    protected boolean scroll(double mx, double my, double amount) {
        scrollTo -= (float) amount * 30;
        return true;
    }

    @Override
    protected boolean key(int key, int mods) {
        if (key == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE) {
            net.slimeclient.config.ConfigManager.save();
            show(parent);
            return true;
        }
        return false;
    }
}
