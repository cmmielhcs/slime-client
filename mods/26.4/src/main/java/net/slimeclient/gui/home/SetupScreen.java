package net.slimeclient.gui.home;

import net.minecraft.client.NarratorStatus;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.options.AccessibilityOptionsScreen;
import net.minecraft.client.gui.screens.options.LanguageSelectScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.slimeclient.config.ConfigManager;
import net.slimeclient.gui.MenuBackgrounds;
import net.slimeclient.module.Module;
import net.slimeclient.module.ModuleManager;
import net.slimeclient.module.setting.Setting;
import net.slimeclient.util.Anim;
import net.slimeclient.util.UiSound;
import com.mojang.blaze3d.platform.InputConstants;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static net.slimeclient.util.Render2D.*;

/**
 * 2.38: the first start of the game – a short setup in pages: language and narrator, the menu style, the menu look,
 * then the visual modules most players want, each with a small live picture. Your skin stands on the right and nods
 * at every step. Skip keeps everything as it is (Toggle Sprint on), "Use Minecraft's standard startup" switches to
 * Minecraft's own menus. Nothing is switched on before Done (Better Grass reloads the block models only then).
 */
public class SetupScreen extends Screen {
    private record Hit(float x, float y, float w, float h, Consumer<Integer> action) {}

    private static final String[] TITLES = {"Welcome to Slime Client", "Pick your main menu", "Menu look", "Movement",
            "Grass & fire", "Shield & mounts", "Capes & skins", "Brightness", "Block highlight", "Motion blur", "You're all set"};
    private static final String[] TEXTS = {
            "A few quick choices and you are ready. You can change all of it later with Right Shift.",
            "The menu you see when the game starts. You can switch any time with the gear at the top right.",
            "How the Slime menus (Right Shift) look: see-through Liquid Glass or solid panels.",
            "Sprint without holding a key: you sprint whenever you walk forward.",
            "Green grass on every side of a block, and a lower, lighter fire when you burn.",
            "A smaller shield in your hand, and a see-through horse, pig or camel while you ride it.",
            "Capes that wave in the wind and skins with real 3D layers (hat, jacket, sleeves).",
            "See in caves and at night without torches.",
            "The outline of the block you look at: its colour, seen through walls, and a coloured fill.",
            "A soft blur when you turn the camera fast.",
            "Have fun! Right Shift opens every module, the gear in the main menu changes the menu."};
    private static final int PAGES = TITLES.length;
    private static final int[] COLORS = {0xFF7CFF6B, 0xFF4DD8FF, 0xFFB46BFF, 0xFFFF6BB5, 0xFFFFC94D, 0xFFFF5C5C, 0xFFFFFFFF, 0xFF000000};

    private final List<Hit> hits = new ArrayList<>();
    private final Anim pageAnim = new Anim(0, 9);
    private int page, shownPage;
    private double mouseX, mouseY;
    private MenuAvatar me;
    private long openedAt = System.currentTimeMillis();
    private String dragging;

    // what the player picks; put into the modules at Done
    private final Map<Module, Boolean> on = new LinkedHashMap<>();
    private String style = HomeSettings.style(), glass;
    private boolean wavyCapes, skinLayers;

    public SetupScreen() {
        super(Component.literal("Slime Client setup"));
        for (Module m : new Module[]{toggleSprint(), ModuleManager.BETTER_GRASS, ModuleManager.LOW_FIRE, ModuleManager.LOW_SHIELD,
                ModuleManager.MOUNT_OPACITY, ModuleManager.FULLBRIGHT, ModuleManager.BLOCK_OUTLINE, ModuleManager.MOTION_BLUR})
            if (m != null) on.put(m, m.isEnabled());
        Module sprint = toggleSprint();
        if (sprint != null) on.put(sprint, true); // on unless you switch it off
        glass = ModuleManager.THEME.style.get();
        Map<String, Boolean> look = readLook();
        wavyCapes = look.getOrDefault("wavyCapes", false);
        skinLayers = look.getOrDefault("skinLayers", false);
    }

    /** Not while an automatic test or the launcher's FPS test runs (they need the normal title screen). */
    public static boolean wanted() {
        if (Boolean.getBoolean("slimeclient.setuptest")) return true;
        for (String p : new String[]{"slimeclient.benchmark", "slimeclient.uitest", "slimeclient.scenetest", "slimeclient.hometest", "slimeclient.fxtest"})
            if (System.getProperty(p) != null) return false;
        return true;
    }

    private static Module toggleSprint() {
        return ModuleManager.byName("Toggle Sprint");
    }

    @Override
    protected void init() {
        if (me == null) {
            me = MenuAvatar.me();
            me.wave(600);
        }
    }

    @Override
    public void removed() {
        // the language / accessibility screens come back here, so the skin stays until the setup is over
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    // ------------------------------------------------------------------ pages
    private void go(int to) {
        to = Math.max(0, Math.min(PAGES - 1, to));
        if (to == page) return;
        page = to;
        pageAnim.snap(0);
        if (me != null) me.nod();
        if (page == PAGES - 1 && me != null) me.wave(350);
    }

    /** Done: everything picked goes into the modules, the menu and the launcher's look mods. */
    private void finish() {
        for (var e : on.entrySet()) e.getKey().setEnabled(e.getValue());
        ModuleManager.THEME.style.set(glass);
        if (glass.equals("Liquid Glass") && !ModuleManager.THEME.isEnabled()) ModuleManager.THEME.setEnabled(true);
        ModuleManager.THEME.apply();
        HomeSettings.useStyle(style);
        writeLook();
        close();
    }

    /** Skip: as it is, only Toggle Sprint on. */
    private void skip() {
        Module sprint = toggleSprint();
        if (sprint != null) sprint.setEnabled(true);
        close();
    }

    private void vanillaStartup() {
        HomeSettings.useStyle(HomeSettings.VANILLA);
        close();
    }

    private void close() {
        HomeSettings.setSetupDone();
        HomeSettings.setAskedVanilla();
        minecraft.options.onboardAccessibility = false;
        minecraft.options.save();
        ConfigManager.save();
        if (me != null) me.dispose();
        minecraft.gui.setScreen(new TitleScreen());
    }

    // ------------------------------------------------------------------ look mods file (read by the launcher)
    private static final Path LOOK = Path.of(System.getProperty("user.home"), ".slimeclient", "look-mods.json");

    private static Map<String, Boolean> readLook() {
        Map<String, Boolean> m = new LinkedHashMap<>();
        try {
            var o = com.google.gson.JsonParser.parseString(Files.readString(LOOK, StandardCharsets.UTF_8)).getAsJsonObject();
            for (var e : o.entrySet()) m.put(e.getKey(), e.getValue().getAsBoolean());
        } catch (Exception ignored) {
        }
        return m;
    }

    private void writeLook() {
        try {
            Files.createDirectories(LOOK.getParent());
            Files.writeString(LOOK, "{\"wavyCapes\":" + wavyCapes + ",\"skinLayers\":" + skinLayers + "}", StandardCharsets.UTF_8);
        } catch (Exception ignored) {
        }
    }

    // ------------------------------------------------------------------ drawing
    private void hit(float x, float y, float w, float h, Consumer<Integer> a) {
        hits.add(new Hit(x, y, w, h, a));
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor ctx) { int mx = ctx.mouseX(); int my = ctx.mouseY(); float delta = ctx.partialTicks();
        float px = (float) (mouseX / Math.max(1, width) - 0.5), py = (float) (mouseY / Math.max(1, height) - 0.5);
        float over = 0.05f, bw = width * (1 + over), bh = height * (1 + over);
        float bx = -width * over / 2 - px * width * over, by = -height * over / 2 - py * height * over;
        float t = (System.currentTimeMillis() - openedAt) / 1000f + 5;
        if (!HomeScenes.available() || !HomeScenes.draw(ctx, bx, by, bw, bh, t)) {
            extractPanorama(ctx);
            if (HomeScenes.available()) HomeScenes.draw(ctx, bx, by, bw, bh, t);
        }
        // the left half darker, so the text reads
        ctx.fillGradient(0, 0, width, height, 0x50000000, 0x90000000);
        int edge = (int) (width * 0.62f);
        for (int col = 0; col < edge; col += 2) {
            float k = 1 - col / (float) edge;
            ctx.fill(col, 0, Math.min(edge, col + 2), height, alpha(0xFF000000, 0.55f * k * k));
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx) { int mx = ctx.mouseX(); int my = ctx.mouseY(); float delta = ctx.partialTicks();
        mouseX = mx;
        mouseY = my;
        hits.clear();
        pageAnim.to(1);
        pageAnim.update();
        float a = pageAnim.value;

        // the skin on the right
        float size = Math.min(height * 0.2f, width * 0.11f), cx = width * 0.76f, foot = height * 0.8f;
        if (me != null) {
            ctx.fillGradient((int) (cx - size * 0.9f), (int) (foot - 2), (int) (cx + size * 0.9f), (int) (foot + 4), 0x50000000, 0x00000000);
            me.draw(ctx, cx, foot, size, mouseX, mouseY, (float) (mouseX / Math.max(1, width) - 0.5));
        }

        float x0 = Math.max(18, width * 0.07f), cw = Math.min(300, width * 0.5f), y0 = height * 0.07f;
        // logo and step
        texture(ctx, Identifier.fromNamespaceAndPath("slimeclient", "icon.png"), x0, y0 - 2, 12, 12, 0, 0, 64, 64, 64, 64, 1);
        text(ctx, "SLIME", x0 + 16, y0, ACCENT, 1, true);
        text(ctx, "CLIENT", x0 + 16 + width("SLIME ") , y0, TEXT, 1, true);
        if (page > 0 && page < PAGES - 1) {
            String step = "Step " + page + " of " + (PAGES - 2);
            text(ctx, step, x0 + cw - width(step) * 0.75f, y0 + 1, SUBTEXT, 0.75f, false);
        }
        // progress
        float pw = cw, pyy = y0 + 16;
        roundRect(ctx, x0, pyy, pw, 2, 1, 0x30FFFFFF);
        roundRect(ctx, x0, pyy, pw * (page + a * 0) / (PAGES - 1), 2, 1, ACCENT);

        float slide = (1 - a) * 14;
        float ty = y0 + 28;
        text(ctx, TITLES[page], x0 - slide, ty, textAlpha(TEXT, a), 1.7f, true);
        ty += 20;
        for (String l : wrap(TEXTS[page], cw, 0.85f)) {
            text(ctx, l, x0 - slide, ty, textAlpha(SUBTEXT, a), 0.85f, false);
            ty += 10;
        }
        ty += 6;
        drawPage(ctx, x0 - slide, ty, cw, a);
        drawBottom(ctx, x0, cw);
    }

    private void drawPage(GuiGraphicsExtractor ctx, float x, float y, float w, float a) {
        switch (page) {
            case 0 -> {
                boolean narr = minecraft.options.narrator().get() != NarratorStatus.OFF;
                y = toggleRow(ctx, x, y, w, "Narrator", "Reads the screen out loud", narr, a, b ->
                        minecraft.options.narrator().set(narr ? NarratorStatus.OFF : NarratorStatus.ALL));
                y = linkRow(ctx, x, y, w, "Language", languageName(), a,
                        b -> minecraft.gui.setScreen(new LanguageSelectScreen(this, minecraft.options, minecraft.getLanguageManager())));
                linkRow(ctx, x, y, w, "Accessibility", "Text size, contrast, motion …", a,
                        b -> minecraft.gui.setScreen(new AccessibilityOptionsScreen(this, minecraft.options)));
            }
            case 1 -> {
                String[] ids = {HomeSettings.SLIME, HomeSettings.LEGACY, HomeSettings.VANILLA};
                String[] names = {"Slime Client", "Slime Client Legacy", "Vanilla"};
                String[] subs = {"New: real Minecraft places, your skin, worlds and servers", "The classic Slime menu", "Minecraft's own menus"};
                float cw = (w - 8) / 3, ch = cw * 0.62f;
                for (int i = 0; i < 3; i++) {
                    float cx = x + i * (cw + 4);
                    final String id = ids[i];
                    boolean sel = style.equals(id);
                    roundRect(ctx, cx, y, cw, ch, 5, alpha(0xFF0E1411, a));
                    switch (i) {
                        case 0 -> HomeScenes.thumb(ctx, "village", cx + 1, y + 1, cw - 2, ch - 2, a);
                        case 1 -> MenuBackgrounds.draw(ctx, ModuleManager.SLIME_MENU.background.get(), cx + 1, y + 1, cw - 2, ch - 2, 5, true);
                        default -> {
                            ctx.fillGradient((int) cx + 1, (int) y + 1, (int) (cx + cw - 1), (int) (y + ch - 1), alpha(0xFF6E8DB5, a), alpha(0xFF3C5A3A, a));
                            centeredText(ctx, "MINECRAFT", cx + cw / 2, y + ch * 0.18f, textAlpha(0xFFE0E0E0, a), 0.8f, true);
                        }
                    }
                    mini(ctx, i, cx, y, cw, ch, a);
                    roundOutline(ctx, cx, y, cw, ch, 5, sel ? 1.5f : 1, sel ? textAlpha(ACCENT, a) : alpha(0x30FFFFFF, a));
                    text(ctx, names[i], cx + 1, y + ch + 4, textAlpha(sel ? ACCENT : TEXT, a), 0.75f, false);
                    for (String l : wrap(subs[i], cw, 0.6f)) {
                        text(ctx, l, cx + 1, y + ch + 14, textAlpha(SUBTEXT, a), 0.6f, false);
                        y += 0; // one line is enough for the short texts
                        break;
                    }
                    hit(cx, y, cw, ch + 22, b -> style = id);
                }
            }
            case 2 -> {
                String[] ids = {"Liquid Glass", "Solid"};
                float cw = (w - 6) / 2, ch = cw * 0.62f;
                boolean was = GLASS;
                for (int i = 0; i < 2; i++) {
                    float cx = x + i * (cw + 6);
                    final String id = ids[i];
                    boolean sel = glass.equals(id);
                    roundRect(ctx, cx, y, cw, ch, 5, alpha(0xFF0E1411, a));
                    HomeScenes.thumb(ctx, "cherry", cx + 1, y + 1, cw - 2, ch - 2, a);
                    // a little Slime menu in that look
                    GLASS = i == 0;
                    float px = cx + cw * 0.12f, py = y + ch * 0.16f, pw = cw * 0.76f, ph = ch * 0.68f;
                    glass(ctx, px, py, pw, ph, 5, a, false);
                    for (int r = 0; r < 3; r++) pane(ctx, px + 5, py + 6 + r * (ph - 10) / 3, pw - 10, (ph - 16) / 3, 3, alpha(GLASS ? 0x30FFFFFF : 0xFF1A211D, a));
                    roundRect(ctx, px + pw - 22, py + 9, 13, 6, 3, alpha(ACCENT, a));
                    GLASS = was;
                    roundOutline(ctx, cx, y, cw, ch, 5, sel ? 1.5f : 1, sel ? textAlpha(ACCENT, a) : alpha(0x30FFFFFF, a));
                    text(ctx, id, cx + 1, y + ch + 4, textAlpha(sel ? ACCENT : TEXT, a), 0.8f, false);
                    hit(cx, y, cw, ch + 14, b -> glass = id);
                }
            }
            case 3 -> moduleRow(ctx, x, y, w, toggleSprint(), "Toggle Sprint", "Default: on", a);
            case 4 -> {
                float pv = w * 0.38f, lw = w - pv - 8;
                float gy = y;
                y = moduleRow(ctx, x, y, lw, ModuleManager.BETTER_GRASS, "Better Grass", "Green sides on grass blocks", a);
                grassPreview(ctx, x + w - pv, gy, pv, 26, on(ModuleManager.BETTER_GRASS), a);
                y += 4;
                float fy = y;
                y = moduleRow(ctx, x, y, lw, ModuleManager.LOW_FIRE, "Fire Overlay", "Lower and lighter fire on your screen", a);
                if (on(ModuleManager.LOW_FIRE)) {
                    firePreview(ctx, x + w - pv, fy, pv, pv * 0.6f, a);
                    slider(ctx, x, y, lw, ModuleManager.LOW_FIRE.height, "Height", true, a);
                    slider(ctx, x, y + 22, lw, ModuleManager.LOW_FIRE.opacity, "Opacity", false, a);
                }
            }
            case 5 -> {
                float pv = w * 0.34f, lw = w - pv - 8;
                float sy = y;
                y = moduleRow(ctx, x, y, lw, ModuleManager.LOW_SHIELD, "Shield Size", "A smaller, lower shield in your hand", a);
                if (on(ModuleManager.LOW_SHIELD)) {
                    shieldPreview(ctx, x + w - pv, sy, pv, 64, a);
                    slider(ctx, x, y, lw, ModuleManager.LOW_SHIELD.size, "Size", false, a);
                    slider(ctx, x, y + 22, lw, ModuleManager.LOW_SHIELD.lower, "Height", true, a);
                    y += 46;
                } else y += 10;
                float my = y;
                y = moduleRow(ctx, x, y, lw, ModuleManager.MOUNT_OPACITY, "Mount Opacity", "See past the animal you ride", a);
                if (on(ModuleManager.MOUNT_OPACITY)) {
                    mountPreview(ctx, x + w - pv, my, pv, 52, a);
                    slider(ctx, x, y, lw, ModuleManager.MOUNT_OPACITY.opacity, "Opacity", false, a);
                }
            }
            case 6 -> {
                y = toggleRow(ctx, x, y, w, "Wavy Capes", "Capes move with you and the wind", wavyCapes, a, b -> wavyCapes = !wavyCapes);
                y = toggleRow(ctx, x, y, w, "3D Skin Layers", "Hat, jacket and sleeves stand out in 3D", skinLayers, a, b -> skinLayers = !skinLayers);
                for (String l : wrap("These two are added by the launcher the next time you start the game.", w, 0.65f)) {
                    text(ctx, l, x, y + 2, textAlpha(SUBTEXT, a), 0.65f, false);
                    y += 8;
                }
            }
            case 7 -> {
                y = moduleRow(ctx, x, y, w, ModuleManager.FULLBRIGHT, "Fullbright", "Full brightness everywhere", a);
                brightPreview(ctx, x, y, w * 0.5f, w * 0.22f, on(ModuleManager.FULLBRIGHT), a);
            }
            case 8 -> {
                var bo = ModuleManager.BLOCK_OUTLINE;
                float pv = w * 0.36f;
                y = moduleRow(ctx, x, y, w, bo, "Block Highlight", "Your own outline colour", a);
                if (on(bo)) {
                    outlinePreview(ctx, x + w - pv, y, pv, pv * 0.8f, a);
                    float sw = w - pv - 8;
                    y = swatches(ctx, x, y, sw, "Outline", bo.outlineColor, a);
                    y = miniToggle(ctx, x, y, sw, "Through Walls", bo.throughWalls, a);
                    y = miniToggle(ctx, x, y, sw, "Fill", bo.fill, a);
                    if (bo.fill.on()) {
                        y = swatches(ctx, x, y, sw, "Fill colour", bo.fillColor, a);
                        alphaSlider(ctx, x, y, sw, bo.fillColor, a);
                    }
                }
            }
            case 9 -> {
                var mb = ModuleManager.MOTION_BLUR;
                y = moduleRow(ctx, x, y, w, mb, "Motion Blur", "Smooth blur on fast camera turns", a);
                if (on(mb)) {
                    y = chips(ctx, x, y, w, mb.type, a);
                    slider(ctx, x, y, w * 0.6f, mb.strength, "Strength", false, a);
                }
            }
            default -> {
                List<String> picked = new ArrayList<>();
                for (var e : on.entrySet()) if (e.getValue()) picked.add(e.getKey().name);
                if (wavyCapes) picked.add("Wavy Capes");
                if (skinLayers) picked.add("3D Skin Layers");
                text(ctx, "Menu: " + (style.equals(HomeSettings.LEGACY) ? "Slime Client Legacy" : style) + "   ·   Look: " + glass, x, y, textAlpha(TEXT, a), 0.8f, false);
                y += 14;
                for (String l : wrap(picked.isEmpty() ? "No extra modules." : String.join("  ·  ", picked), w, 0.75f)) {
                    text(ctx, l, x, y, textAlpha(ACCENT, a), 0.75f, false);
                    y += 10;
                }
            }
        }
    }

    /** A tiny sketch of each menu style over its picture. */
    private void mini(GuiGraphicsExtractor ctx, int i, float x, float y, float w, float h, float a) {
        if (i == 0) {
            roundRect(ctx, x + w * 0.62f, y + h * 0.5f, w * 0.32f, h * 0.4f, 2, alpha(0xC00D1210, a));
            roundRect(ctx, x + w * 0.65f, y + h * 0.75f, w * 0.26f, h * 0.1f, 1.5f, alpha(ACCENT_DARK, a));
            roundRect(ctx, x + w * 0.06f, y + h * 0.78f, w * 0.3f, h * 0.12f, 2, alpha(0xC00D1210, a));
        } else if (i == 1) {
            for (int r = 0; r < 3; r++) roundRect(ctx, x + w * 0.3f, y + h * (0.4f + r * 0.16f), w * 0.4f, h * 0.11f, 2, alpha(0xC00D1210, a));
        } else {
            for (int r = 0; r < 3; r++) ctx.fill((int) (x + w * 0.3f), (int) (y + h * (0.45f + r * 0.15f)), (int) (x + w * 0.7f), (int) (y + h * (0.55f + r * 0.15f)), alpha(0xFF6F6F6F, a));
        }
    }

    private String languageName() {
        var lm = minecraft.getLanguageManager();
        var info = lm.getLanguage(lm.getSelected());
        return info == null ? lm.getSelected() : info.toComponent().getString();
    }

    // ------------------------------------------------------------------ controls
    private boolean on(Module m) {
        return m != null && on.getOrDefault(m, false);
    }

    private float moduleRow(GuiGraphicsExtractor ctx, float x, float y, float w, Module m, String name, String sub, float a) {
        if (m == null) return y;
        return toggleRow(ctx, x, y, w, name, sub, on(m), a, b -> on.put(m, !on(m)));
    }

    private float toggleRow(GuiGraphicsExtractor ctx, float x, float y, float w, String name, String sub, boolean value, float a, Consumer<Integer> act) {
        boolean hov = hovered(mouseX, mouseY, x, y, w, 26);
        roundRect(ctx, x, y, w, 26, 6, alpha(hov ? 0x30101512 : 0x20101512, a));
        roundRect(ctx, x, y, w, 26, 6, alpha(hov ? 0x22FFFFFF : 0x14FFFFFF, a));
        text(ctx, name, x + 8, y + 5, textAlpha(TEXT, a), 0.9f, false);
        text(ctx, sub, x + 8, y + 15, textAlpha(SUBTEXT, a), 0.65f, false);
        switchAt(ctx, x + w - 28, y + 8, value, a);
        hit(x, y, w, 26, act);
        return y + 30;
    }

    private void switchAt(GuiGraphicsExtractor ctx, float x, float y, boolean value, float a) {
        roundRect(ctx, x, y, 20, 10, 5, alpha(value ? ACCENT_DARK : 0xFF3A443E, a));
        roundRect(ctx, value ? x + 11 : x + 1, y + 1, 8, 8, 4, alpha(0xFFFFFFFF, a));
    }

    private float linkRow(GuiGraphicsExtractor ctx, float x, float y, float w, String name, String value, float a, Consumer<Integer> act) {
        boolean hov = hovered(mouseX, mouseY, x, y, w, 26);
        roundRect(ctx, x, y, w, 26, 6, alpha(hov ? 0x22FFFFFF : 0x14FFFFFF, a));
        text(ctx, name, x + 8, y + 9, textAlpha(TEXT, a), 0.9f, false);
        String v = value + "  →";
        text(ctx, v, x + w - 8 - width(v) * 0.75f, y + 10, textAlpha(SUBTEXT, a), 0.75f, false);
        hit(x, y, w, 26, act);
        return y + 30;
    }

    private float miniToggle(GuiGraphicsExtractor ctx, float x, float y, float w, String name, Setting.Bool s, float a) {
        text(ctx, name, x, y + 2, textAlpha(TEXT, a), 0.75f, false);
        switchAt(ctx, x + w - 22, y, s.on(), a);
        hit(x, y - 2, w, 14, b -> s.toggle());
        return y + 15;
    }

    /** A slider for a number setting; {@code percent}: shown as % of its range instead of its value. */
    private void slider(GuiGraphicsExtractor ctx, float x, float y, float w, Setting.Number s, String name, boolean percent, float a) {
        double min = s.min, max = s.max, v = s.get();
        float k = (float) ((v - min) / (max - min));
        String val = percent ? Math.round(k * 100) + "%" : name.equals("Opacity") || name.equals("Size") ? Math.round(v * 100) + "%" : String.valueOf(Math.round(v));
        text(ctx, name, x, y, textAlpha(TEXT, a), 0.75f, false);
        text(ctx, val, x + w - width(val) * 0.75f, y, textAlpha(ACCENT, a), 0.75f, false);
        float ty = y + 11;
        roundRect(ctx, x, ty, w, 3, 1.5f, alpha(0x40FFFFFF, a));
        roundRect(ctx, x, ty, w * k, 3, 1.5f, alpha(ACCENT, a));
        roundRect(ctx, x + w * k - 3.5f, ty - 2, 7, 7, 3.5f, alpha(0xFFFFFFFF, a));
        String key = name + s.name;
        if (key.equals(dragging)) {
            double p = Math.max(0, Math.min(1, (mouseX - x) / w));
            double nv = min + Math.round(p * (max - min) / s.step) * s.step;
            s.set(Math.max(min, Math.min(max, nv)));
        }
        hit(x - 4, ty - 5, w + 8, 13, b -> dragging = key);
    }

    private void alphaSlider(GuiGraphicsExtractor ctx, float x, float y, float w, Setting.Color c, float a) {
        float k = (c.argb() >>> 24) / 255f;
        String val = Math.round(k * 100) + "%";
        text(ctx, "Fill opacity", x, y, textAlpha(TEXT, a), 0.75f, false);
        text(ctx, val, x + w - width(val) * 0.75f, y, textAlpha(ACCENT, a), 0.75f, false);
        float ty = y + 11;
        roundRect(ctx, x, ty, w, 3, 1.5f, alpha(0x40FFFFFF, a));
        roundRect(ctx, x, ty, w * k, 3, 1.5f, alpha(c.argb() | 0xFF000000, a));
        roundRect(ctx, x + w * k - 3.5f, ty - 2, 7, 7, 3.5f, alpha(0xFFFFFFFF, a));
        if ("fillalpha".equals(dragging)) {
            int na = (int) Math.round(Math.max(0.04, Math.min(1, (mouseX - x) / w)) * 255);
            c.set((na << 24) | (c.argb() & 0xFFFFFF));
        }
        hit(x - 4, ty - 5, w + 8, 13, b -> dragging = "fillalpha");
    }

    private float swatches(GuiGraphicsExtractor ctx, float x, float y, float w, String name, Setting.Color c, float a) {
        text(ctx, name, x, y + 2, textAlpha(TEXT, a), 0.75f, false);
        float s = 9, sx = x + w - COLORS.length * (s + 3);
        for (int col : COLORS) {
            boolean sel = (c.argb() & 0xFFFFFF) == (col & 0xFFFFFF);
            roundRect(ctx, sx, y, s, s, 4.5f, alpha(col, a));
            if (sel) roundOutline(ctx, sx - 1.5f, y - 1.5f, s + 3, s + 3, 6, 1, textAlpha(TEXT, a));
            else roundOutline(ctx, sx, y, s, s, 4.5f, 1, alpha(0x40FFFFFF, a));
            hit(sx, y, s, s, b -> c.set((c.argb() & 0xFF000000) | (col & 0xFFFFFF)));
            sx += s + 3;
        }
        return y + 15;
    }

    private float chips(GuiGraphicsExtractor ctx, float x, float y, float w, Setting.Choice c, float a) {
        float cx = x;
        for (String o : c.options) {
            float cw = width(o) * 0.75f + 14;
            boolean sel = c.is(o);
            roundRect(ctx, cx, y, cw, 14, 7, alpha(sel ? ACCENT_DARK : 0x20FFFFFF, a));
            centeredText(ctx, o, cx + cw / 2, y + 4, textAlpha(TEXT, a), 0.75f, false);
            hit(cx, y, cw, 14, b -> c.set(o));
            cx += cw + 4;
        }
        return y + 22;
    }

    // ------------------------------------------------------------------ previews (real block textures)
    private static Identifier block(String name) {
        return Identifier.withDefaultNamespace("textures/block/" + name + ".png");
    }

    private void frame(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float a) {
        roundOutline(ctx, x, y, w, h, 4, 1, alpha(0x30FFFFFF, a));
    }

    /** A row of grass blocks seen from the side: green sides with Better Grass, dirt sides without. */
    private void grassPreview(GuiGraphicsExtractor ctx, float x, float y, float w, float h, boolean better, float a) {
        int grass = 0xFF79C05A;
        float s = h / 2;
        int n = (int) Math.ceil(w / s);
        ctx.enableScissor((int) x, (int) y, (int) (x + w), (int) (y + h));
        ctx.fillGradient((int) x, (int) y, (int) (x + w), (int) (y + h), alpha(0xFF8FB8E8, a), alpha(0xFFBFD8F2, a));
        for (int i = 0; i < n; i++) {
            float bx = x + i * s, by = y + h - s - (i % 3 == 1 ? s * 0.5f : 0);
            if (better) tinted(ctx, block("grass_block_top"), bx, by, s, s, 0, 0, 16, 16, 16, 16, alpha(grass, a));
            else {
                tinted(ctx, block("grass_block_side"), bx, by, s, s, 0, 0, 16, 16, 16, 16, alpha(0xFFFFFFFF, a));
                tinted(ctx, block("grass_block_side_overlay"), bx, by, s, s, 0, 0, 16, 16, 16, 16, alpha(grass, a));
            }
            tinted(ctx, block("dirt"), bx, by + s, s, s, 0, 0, 16, 16, 16, 16, alpha(0xFFFFFFFF, a));
        }
        ctx.disableScissor();
        frame(ctx, x, y, w, h, a);
    }

    /** The bottom of your screen while burning: the fire at the chosen height and opacity. */
    private void firePreview(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float a) {
        ctx.enableScissor((int) x, (int) y, (int) (x + w), (int) (y + h));
        tinted(ctx, block("stone"), x, y, w, h, 0, 0, Math.round(16 * w / h * 0.5f), 8, 16, 16, alpha(0xFF9A9A9A, a));
        float lower = (float) (double) ModuleManager.LOW_FIRE.height.get(), op = (float) (double) ModuleManager.LOW_FIRE.opacity.get();
        float fs = w * 0.46f, fy = y + h - fs * 0.85f + lower * fs * 1.1f;
        int frameNo = (int) (System.currentTimeMillis() / 60 % 32);
        int col = alpha(0xFFFFFFFF, op * a);
        tinted(ctx, block("fire_0"), x - fs * 0.15f, fy, fs, fs, 0, frameNo * 16, 16, 16, 16, 512, col);
        tinted(ctx, block("fire_0"), x + w - fs * 0.85f, fy, fs, fs, 0, ((frameNo + 9) % 32) * 16, 16, 16, 16, 512, col);
        ctx.disableScissor();
        frame(ctx, x, y, w, h, a);
    }

    private void shieldPreview(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float a) {
        ctx.enableScissor((int) x, (int) y, (int) (x + w), (int) (y + h));
        ctx.fillGradient((int) x, (int) y, (int) (x + w), (int) (y + h), alpha(0xFF8FB8E8, a), alpha(0xFF6E9A5A, a));
        float sz = (float) (double) ModuleManager.LOW_SHIELD.size.get(), lower = (float) (double) ModuleManager.LOW_SHIELD.lower.get();
        float sw = w * 0.34f * sz, sh = sw * 1.35f;
        float sx = x + w * 0.62f - sw / 2, sy = y + h * 0.42f + lower * h * 2.2f;
        tinted(ctx, block("oak_planks"), sx, sy, sw, sh, 0, 0, 12, 16, 16, 16, alpha(0xFFFFFFFF, a));
        roundOutline(ctx, sx, sy, sw, sh, 1, 1.5f, alpha(0xFF5A5A5A, a));
        ctx.disableScissor();
        frame(ctx, x, y, w, h, a);
    }

    private void mountPreview(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float a) {
        ctx.enableScissor((int) x, (int) y, (int) (x + w), (int) (y + h));
        ctx.fillGradient((int) x, (int) y, (int) (x + w), (int) (y + h * 0.6f), alpha(0xFF8FB8E8, a), alpha(0xFFBFD8F2, a));
        for (float gx = x; gx < x + w; gx += h * 0.4f) tinted(ctx, block("grass_block_top"), gx, y + h * 0.6f, h * 0.4f, h * 0.4f, 0, 0, 16, 16, 16, 16, alpha(0xFF79C05A, a));
        // the horse's neck and head in front of you
        float op = (float) (double) ModuleManager.MOUNT_OPACITY.opacity.get();
        int brown = alpha(0xFF8A5A33, op * a), dark = alpha(0xFF4A2E18, op * a);
        ctx.fill((int) (x + w * 0.38f), (int) (y + h * 0.45f), (int) (x + w * 0.62f), (int) (y + h), brown);
        ctx.fill((int) (x + w * 0.41f), (int) (y + h * 0.25f), (int) (x + w * 0.59f), (int) (y + h * 0.5f), brown);
        ctx.fill((int) (x + w * 0.38f), (int) (y + h * 0.25f), (int) (x + w * 0.62f), (int) (y + h * 0.32f), dark);
        ctx.disableScissor();
        frame(ctx, x, y, w, h, a);
    }

    private void brightPreview(GuiGraphicsExtractor ctx, float x, float y, float w, float h, boolean bright, float a) {
        ctx.enableScissor((int) x, (int) y, (int) (x + w), (int) (y + h));
        float s = h / 2;
        int light = bright ? 0xFFFFFFFF : 0xFF2A2A2A;
        for (float bx = x; bx < x + w; bx += s)
            for (int r = 0; r < 2; r++) tinted(ctx, block(r == 0 && ((int) ((bx - x) / s)) % 3 == 1 ? "diamond_ore" : "stone"), bx, y + r * s, s, s, 0, 0, 16, 16, 16, 16, alpha(light, a));
        ctx.disableScissor();
        frame(ctx, x, y, w, h, a);
    }

    private void outlinePreview(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float a) {
        var bo = ModuleManager.BLOCK_OUTLINE;
        ctx.enableScissor((int) x, (int) y, (int) (x + w), (int) (y + h));
        ctx.fillGradient((int) x, (int) y, (int) (x + w), (int) (y + h), alpha(0xFF8FB8E8, a), alpha(0xFFBFD8F2, a));
        float s = h * 0.42f, bx = x + w / 2 - s / 2, by = y + h / 2 - s / 2;
        tinted(ctx, block("grass_block_side"), bx, by, s, s, 0, 0, 16, 16, 16, 16, alpha(0xFFFFFFFF, a));
        tinted(ctx, block("grass_block_side_overlay"), bx, by, s, s, 0, 0, 16, 16, 16, 16, alpha(0xFF79C05A, a));
        if (bo.fill.on()) ctx.fill((int) bx, (int) by, (int) (bx + s), (int) (by + s), alpha(bo.fillColor.argb(), a));
        // a block in front: the outline shows through it only with Through Walls
        tinted(ctx, block("stone"), bx + s * 0.55f, by + s * 0.45f, s * 0.8f, s * 0.8f, 0, 0, 16, 16, 16, 16, alpha(0xFFFFFFFF, a));
        int oc = bo.outlineColor.argb();
        roundOutline(ctx, bx, by, s, s, 0, 1, alpha(oc, a));
        if (!bo.throughWalls.on()) {
            tinted(ctx, block("stone"), bx + s * 0.55f, by + s * 0.45f, s * 0.8f, s * 0.8f, 0, 0, 16, 16, 16, 16, alpha(0xFFFFFFFF, a));
        }
        ctx.disableScissor();
        frame(ctx, x, y, w, h, a);
    }

    // ------------------------------------------------------------------ bottom bar
    private void drawBottom(GuiGraphicsExtractor ctx, float x0, float cw) {
        float y = height - 34;
        boolean last = page == PAGES - 1;
        if (!last) textButton(ctx, x0, y, page == 0 ? "Skip" : "Skip setup", b -> skip());
        float bw = 74, bx = x0 + cw - bw;
        primary(ctx, bx, y - 4, bw, 18, last ? "Done" : page == 0 ? "Continue" : "Next", b -> {
            if (last) finish();
            else go(page + 1);
        });
        if (page > 0) button(ctx, bx - 56, y - 4, 50, 18, "Back", b -> go(page - 1));
        if (page == 0) textButton(ctx, x0, y + 14, "Use Minecraft's standard startup", b -> vanillaStartup(), 0.6f);
    }

    private void textButton(GuiGraphicsExtractor ctx, float x, float y, String s, Consumer<Integer> act) {
        textButton(ctx, x, y, s, act, 0.85f);
    }

    private void textButton(GuiGraphicsExtractor ctx, float x, float y, String s, Consumer<Integer> act, float sc) {
        float w = width(s) * sc;
        boolean hov = hovered(mouseX, mouseY, x - 2, y - 3, w + 4, 9 * sc + 6);
        text(ctx, s, x, y, hov ? TEXT : SUBTEXT, sc, false);
        if (hov) ctx.fill((int) x, (int) (y + 9 * sc), (int) (x + w), (int) (y + 9 * sc) + 1, 0x80FFFFFF);
        hit(x - 2, y - 3, w + 4, 9 * sc + 6, act);
    }

    private void primary(GuiGraphicsExtractor ctx, float x, float y, float w, float h, String s, Consumer<Integer> act) {
        boolean hov = hovered(mouseX, mouseY, x, y, w, h);
        if (hov) glow(ctx, x, y, w, h, 5, alpha(ACCENT, 0.5f), 4);
        roundRect(ctx, x, y, w, h, 5, hov ? lerpColor(ACCENT_DARK, ACCENT, 0.3f) : ACCENT_DARK);
        centeredText(ctx, s, x + w / 2, y + h / 2 - 4, 0xFFFFFFFF, 0.95f, true);
        hit(x, y, w, h, act);
    }

    private void button(GuiGraphicsExtractor ctx, float x, float y, float w, float h, String s, Consumer<Integer> act) {
        boolean hov = hovered(mouseX, mouseY, x, y, w, h);
        roundRect(ctx, x, y, w, h, 5, hov ? 0x34FFFFFF : 0x1CFFFFFF);
        roundOutline(ctx, x, y, w, h, 5, 1, 0x22FFFFFF);
        centeredText(ctx, s, x + w / 2, y + h / 2 - 4, TEXT, 0.9f, false);
        hit(x, y, w, h, act);
    }

    // ------------------------------------------------------------------ input
    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x(), my = event.y();
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (hovered(mx, my, h.x(), h.y(), h.w(), h.h())) {
                int before = UiSound.played;
                h.action().accept(event.button());
                if (UiSound.played == before && dragging == null) UiSound.play(UiSound.Kind.CLICK);
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        dragging = null;
        return super.mouseReleased(event);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER || key == InputConstants.KEY_RIGHT) {
            if (page == PAGES - 1) finish();
            else go(page + 1);
            return true;
        }
        if (key == InputConstants.KEY_LEFT || key == InputConstants.KEY_BACKSPACE) {
            go(page - 1);
            return true;
        }
        return super.keyPressed(event);
    }

    /** dev (-Psetuptest): straight to a page. */
    public void devPage(int p) {
        go(p);
        pageAnim.snap(1);
    }

    /** dev: switch every option of the page on, to show it all. */
    public void devAllOn() {
        for (var m : on.keySet()) on.put(m, true);
        ModuleManager.BLOCK_OUTLINE.fill.set(true);
        ModuleManager.BLOCK_OUTLINE.throughWalls.set(true);
        wavyCapes = skinLayers = true;
    }
}
