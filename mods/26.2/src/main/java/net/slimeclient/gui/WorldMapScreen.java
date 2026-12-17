package net.slimeclient.gui;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.slimeclient.SlimeClient;
import net.slimeclient.util.UiSound;
import net.slimeclient.world.MapArrow;
import net.slimeclient.world.Waypoints;
import net.slimeclient.world.WorldMap;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static net.slimeclient.util.Render2D.*;

/**
 * 2.30.1 the big map (M): everything you have explored in this world, slightly tilted so you see hills and the sides of
 * buildings, white clouds over what you have not seen yet, your waypoints as round marks and you as a blue arrow.
 * Drag to look around, scroll to zoom, right-click to put a waypoint there, C to jump back to yourself. Underground it
 * shows the caves around you instead (Tab switches).
 */
public final class WorldMapScreen extends SlimeScreen {
    private static final float[] ZOOMS = {0.25f, 0.5f, 1, 1.5f, 2, 3, 4, 6};
    private static int zoomIdx = 4;

    private final Minecraft mc = Minecraft.getInstance();
    private double camX, camZ;
    private boolean follow = true, cave, dragging, moved;
    private double lastMx, lastMy;
    private long openedAt = System.currentTimeMillis(), drawnAt;
    private boolean dirty = true;
    private DynamicTexture tex;
    private Identifier texId;
    private int tw, th, ref;
    private int[] buf;
    /** How long the last repaint took (dev test). */
    public float lastPaintMs;
    private float mx0, my0, mw, mh, f = 1;
    private final List<float[]> marks = new ArrayList<>();
    private final List<Waypoints.Point> markPts = new ArrayList<>();
    private float[] zoomIn, zoomOut, centerBtn, layerBtn;

    public WorldMapScreen() {
        super("World map");
        cave = WorldMap.underground(mc);
        if (mc.player != null) {
            camX = mc.player.getX();
            camZ = mc.player.getZ();
            WorldMap.scanNow(mc, false);
            if (cave) WorldMap.scanNow(mc, true);
        }
    }

    // ------------------------------------------------------------------ the picture
    private float scaleGui() {
        return ZOOMS[zoomIdx];
    }

    private void ensureTexture() {
        float want = Math.max(1, Math.min(2, mc.getWindow().getWidth() / (float) Math.max(1, width)));
        while (want > 1 && mw * want * mh * want > 1_000_000) want -= 0.25f;
        int w = Math.max(16, Math.round(mw * want)), h = Math.max(16, Math.round(mh * want));
        if (tex != null && w == tw && h == th) return;
        release();
        f = want;
        tw = w;
        th = h;
        buf = new int[tw * th];
        texId = Identifier.fromNamespaceAndPath(SlimeClient.MOD_ID, "minimap/world");
        tex = new DynamicTexture(() -> "Slime world map", tw, th, false);
        mc.getTextureManager().register(texId, tex);
        dirty = true;
    }

    private void release() {
        if (tex != null) {
            mc.getTextureManager().release(texId);
            tex = null;
        }
    }

    private void repaint() {
        if (mc.player == null) return;
        ref = WorldMap.ref(mc, cave);
        long t0 = System.nanoTime();
        WorldMap.render(buf, tw, th, camX, camZ, scaleGui() * f, ref, cave);
        NativeImage img = tex.getPixels();
        for (int y = 0; y < th; y++) for (int x = 0; x < tw; x++) img.setPixel(x, y, buf[y * tw + x]);
        tex.upload();
        lastPaintMs = (System.nanoTime() - t0) / 1e6f;
        drawnAt = System.currentTimeMillis();
        dirty = false;
    }

    /** World x/z/y → screen. */
    private float sx(double wx) {
        return (float) (mx0 + mw / 2 + (wx - camX) * scaleGui());
    }

    private float sy(double wz, int y) {
        return (float) (my0 + mh / 2 + (wz - camZ) * scaleGui()) - WorldMap.lift(y, ref, scaleGui());
    }

    private double wx(double sx) {
        return camX + (sx - mx0 - mw / 2) / scaleGui();
    }

    private double wz(double sy) {
        return camZ + (sy - my0 - mh / 2) / scaleGui();
    }

    // ------------------------------------------------------------------ drawing
    @Override
    protected void drawBackground(GuiGraphicsExtractor ctx) {
        ctx.fill(0, 0, width, height, 0xD0050806);
    }

    @Override
    protected void draw(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        if (mc.player == null || mc.level == null) {
            onClose();
            return;
        }
        float open = Math.min(1, (System.currentTimeMillis() - openedAt) / 220f);
        float e = 1 - (1 - open) * (1 - open) * (1 - open);
        mx0 = 14;
        my0 = 34;
        mw = width - 28;
        mh = height - 62;
        ensureTexture();
        if (follow) {
            double nx = mc.player.getX(), nz = mc.player.getZ();
            if (Math.abs(nx - camX) > 0.01 || Math.abs(nz - camZ) > 0.01) dirty |= System.currentTimeMillis() - drawnAt > 120;
            camX = nx;
            camZ = nz;
        }
        if (dirty || System.currentTimeMillis() - drawnAt > 700) repaint();

        // header
        String dim = Waypoints.dimensionLabel(Waypoints.dimension());
        text(ctx, "WORLD MAP", 16, 12, alpha(ACCENT, e), 1, true);
        float tx = 16 + width("WORLD MAP") + 8;
        String chip = cave ? dim + " · Caves" : dim;
        float cw = width(chip) * 0.8f + 12;
        roundRect(ctx, tx, 9, cw, 14, 7, alpha(CHIP, e));
        text(ctx, chip, tx + 6, 12.5f, alpha(TEXT, e), 0.8f, false);
        if (!mc.level.dimensionType().hasCeiling()) {
            String lb = cave ? "Show surface (Tab)" : "Show caves (Tab)";
            float lw = width(lb) * 0.75f + 12;
            layerBtn = new float[]{tx + cw + 6, 9, lw, 14};
            boolean h = in(layerBtn, mouseX, mouseY);
            roundRect(ctx, layerBtn[0], 9, lw, 14, 7, alpha(h ? 0x44FFFFFF : 0x22FFFFFF, e));
            text(ctx, lb, layerBtn[0] + 6, 13, alpha(SUBTEXT, e), 0.75f, false);
        } else layerBtn = null;
        // zoom & centre buttons (top right)
        float bx = width - 16;
        centerBtn = button(ctx, bx - 62, 9, 62, follow ? "Following" : "Center (C)", mouseX, mouseY, follow, e);
        zoomIn = button(ctx, bx - 62 - 4 - 16, 9, 16, "+", mouseX, mouseY, false, e);
        zoomOut = button(ctx, bx - 62 - 8 - 32, 9, 16, "-", mouseX, mouseY, false, e);

        // the map
        float pop = 0.96f + 0.04f * e;
        float dx = mx0 + mw * (1 - pop) / 2, dy = my0 + mh * (1 - pop) / 2;
        glow(ctx, mx0, my0, mw, mh, 10, alpha(0xFF000000, 0.5f * e), 10);
        tinted(ctx, texId, dx, dy, mw * pop, mh * pop, 0, 0, tw, th, tw, th, alpha(0xFFFFFFFF, e));
        roundOutline(ctx, mx0 - 1, my0 - 1, mw + 2, mh + 2, 4, 1, alpha(0x40FFFFFF, e));
        ctx.enableScissor((int) mx0, (int) my0, (int) (mx0 + mw), (int) (my0 + mh));

        // waypoints
        marks.clear();
        markPts.clear();
        String here = Waypoints.dimension();
        Waypoints.Point hover = null;
        float hx = 0, hy = 0;
        for (Waypoints.Point p : Waypoints.list()) {
            if (!p.visible || !here.equals(p.dim)) continue;
            float x = sx(p.x + 0.5), y = sy(p.z + 0.5, p.y);
            if (x < mx0 - 20 || y < my0 - 20 || x > mx0 + mw + 20 || y > my0 + mh + 20) continue;
            boolean h = Math.abs(mouseX - x) < 9 && Math.abs(mouseY - y) < 9;
            mark(ctx, p, x, y, h ? 9 : 8, e);
            marks.add(new float[]{x, y});
            markPts.add(p);
            if (h) {
                hover = p;
                hx = x;
                hy = y;
            }
        }
        // other players
        for (Player o : mc.level.players()) {
            if (o == mc.player) continue;
            float x = sx(o.getX()), y = sy(o.getZ(), o.getBlockY());
            roundRect(ctx, x - 3, y - 3, 6, 6, 3, alpha(0xFF101512, e));
            roundRect(ctx, x - 2, y - 2, 4, 4, 2, alpha(0xFFFFFFFF, e));
            if (Math.abs(mouseX - x) < 6 && Math.abs(mouseY - y) < 6) label(ctx, o.getName().getString(), x, y - 10, e);
        }
        // you
        float px = sx(mc.player.getX()), py = sy(mc.player.getZ(), ref);
        float pulse = (float) (0.5 + 0.5 * Math.sin(System.currentTimeMillis() / 300.0));
        roundRect(ctx, px - 10 - pulse * 3, py - 10 - pulse * 3, 20 + pulse * 6, 20 + pulse * 6, 13, alpha(0xFF4AA3FF, 0.16f * (1 - pulse) * e));
        var m = ctx.pose();
        m.pushMatrix();
        m.translate(px, py);
        m.rotate((float) Math.toRadians(mc.player.getYRot() + 180));
        MapArrow.draw(ctx, 18);
        m.popMatrix();
        ctx.disableScissor();
        if (hover != null) {
            double d = Math.sqrt(mc.player.distanceToSqr(hover.x + 0.5, hover.y + 0.5, hover.z + 0.5));
            label(ctx, hover.name + "  " + (d < 1000 ? Math.round(d) + "m" : String.format(Locale.ROOT, "%.1fkm", d / 1000)), hx, hy - 16, e);
        }
        if (follow && WorldMap.chunksKnown(cave) == 0) centeredText(ctx, "Mapping the land around you…", mx0 + mw / 2, my0 + mh / 2 + 26, alpha(TEXT, e), 1, true);

        // footer: where the cursor is, a scale bar, the keys
        boolean hide = net.slimeclient.module.ModuleManager.STREAMER != null && net.slimeclient.module.ModuleManager.STREAMER.hideCoords();
        float fy = height - 20;
        if (in(new float[]{mx0, my0, mw, mh}, mouseX, mouseY) && !hide) {
            int cx = (int) Math.floor(wx(mouseX)), cz = (int) Math.floor(wz(mouseY));
            int cy = WorldMap.heightAt(cx, cz, cave);
            text(ctx, "X " + cx + "   Z " + cz + (cy == Integer.MIN_VALUE ? "" : "   Y " + cy), 16, fy, alpha(TEXT, e), 0.85f, true);
        } else if (hide) text(ctx, "Coordinates hidden (Streamer Mode)", 16, fy, alpha(SUBTEXT, e), 0.85f, true);
        int blocks = niceBlocks(60 / scaleGui());
        float bar = blocks * scaleGui();
        float sbx = width - 16 - bar;
        roundRect(ctx, sbx, fy + 8, bar, 2, 1, alpha(0xCCFFFFFF, e));
        roundRect(ctx, sbx, fy + 4, 1, 6, 0.5f, alpha(0xCCFFFFFF, e));
        roundRect(ctx, sbx + bar - 1, fy + 4, 1, 6, 0.5f, alpha(0xCCFFFFFF, e));
        String bl = blocks + " blocks";
        text(ctx, bl, sbx + bar / 2 - width(bl) * 0.35f, fy - 2, alpha(SUBTEXT, e), 0.7f, true);
        centeredText(ctx, "Drag to move · Scroll to zoom · Right-click: waypoint · C center · M close", width / 2f, fy + 2, alpha(0xAAFFFFFF, e), 0.7f, true);
    }

    private static int niceBlocks(float raw) {
        int[] steps = {5, 10, 20, 25, 50, 100, 200, 250, 500, 1000, 2000};
        for (int s : steps) if (s >= raw * 0.8f) return s;
        return 5000;
    }

    private float[] button(GuiGraphicsExtractor ctx, float x, float y, float w, String t, int mx, int my, boolean on, float e) {
        float[] b = {x, y, w, 14};
        boolean h = in(b, mx, my);
        roundRect(ctx, x, y, w, 14, 7, alpha(on ? ACCENT_DARK : h ? 0x44FFFFFF : 0x22FFFFFF, e));
        centeredText(ctx, t, x + w / 2, y + 3.5f, alpha(on ? 0xFF06210A : TEXT, e), 0.8f, false);
        return b;
    }

    private void label(GuiGraphicsExtractor ctx, String t, float x, float y, float e) {
        float w = width(t) * 0.8f + 10;
        roundRect(ctx, x - w / 2, y - 5, w, 12, 4, alpha(0xE0101512, e));
        centeredText(ctx, t, x, y - 2, alpha(TEXT, e), 0.8f, false);
    }

    /** A waypoint on a map: a coloured disc with a white rim and its initials ("Iron Mine" → IM). */
    public static void mark(GuiGraphicsExtractor ctx, Waypoints.Point p, float x, float y, float r, float a) {
        roundRect(ctx, x - r - 1, y - r + 1, r * 2 + 2, r * 2 + 2, r + 1, alpha(0xFF000000, 0.35f * a));
        roundRect(ctx, x - r, y - r, r * 2, r * 2, r, alpha(0xFFFFFFFF, a));
        float ir = r - Math.max(1.2f, r * 0.16f);
        roundRect(ctx, x - ir, y - ir, ir * 2, ir * 2, ir, alpha(p.color | 0xFF000000, a));
        String s = p.death ? "X" : initials(p.name);
        float sc = (s.length() > 1 ? 0.62f : 0.8f) * r / 8f;
        int lum = ((p.color >> 16) & 255) * 3 + ((p.color >> 8) & 255) * 6 + (p.color & 255);
        centeredText(ctx, s, x + 0.25f, y - 3.6f * sc / 0.8f * 1.1f + 0.5f, alpha(lum > 1900 ? 0xFF101512 : 0xFFFFFFFF, a), sc, false);
    }

    public static String initials(String name) {
        if (name == null || name.isBlank()) return "?";
        StringBuilder b = new StringBuilder();
        for (String w : name.trim().split("\\s+")) {
            if (w.isEmpty()) continue;
            int c = w.codePointAt(0);
            if (Character.isLetterOrDigit(c)) b.appendCodePoint(Character.toUpperCase(c));
            if (b.length() >= 2) break;
        }
        return b.length() == 0 ? name.substring(0, 1) : b.toString();
    }

    private static boolean in(float[] b, double x, double y) {
        return b != null && x >= b[0] && x <= b[0] + b[2] && y >= b[1] && y <= b[1] + b[3];
    }

    // ------------------------------------------------------------------ input
    private void zoom(int dir, double ax, double ay) {
        int n = Math.max(0, Math.min(ZOOMS.length - 1, zoomIdx + dir));
        if (n == zoomIdx) return;
        // keep the spot under the cursor where it is
        double wx = wx(ax), wz = wz(ay);
        zoomIdx = n;
        if (!follow) {
            camX = wx - (ax - mx0 - mw / 2) / scaleGui();
            camZ = wz - (ay - my0 - mh / 2) / scaleGui();
        }
        dirty = true;
        UiSound.play(UiSound.Kind.SLIDE);
    }

    @Override
    protected boolean click(double mx, double my, int button) {
        if (in(zoomIn, mx, my)) {
            zoom(1, mx0 + mw / 2, my0 + mh / 2);
            return true;
        }
        if (in(zoomOut, mx, my)) {
            zoom(-1, mx0 + mw / 2, my0 + mh / 2);
            return true;
        }
        if (in(centerBtn, mx, my)) {
            recenter();
            return true;
        }
        if (in(layerBtn, mx, my)) {
            switchLayer();
            return true;
        }
        if (!in(new float[]{mx0, my0, mw, mh}, mx, my)) return false;
        if (button == 1) {
            addWaypoint((int) Math.floor(wx(mx)), (int) Math.floor(wz(my)));
            return true;
        }
        dragging = true;
        moved = false;
        lastMx = mx;
        lastMy = my;
        return true;
    }

    @Override
    protected boolean drag(double mx, double my, int button) {
        if (!dragging) return false;
        double ddx = mx - lastMx, ddy = my - lastMy;
        if (!moved && ddx * ddx + ddy * ddy < 4) return true;
        moved = true;
        follow = false;
        camX -= ddx / scaleGui();
        camZ -= ddy / scaleGui();
        lastMx = mx;
        lastMy = my;
        dirty = true;
        return true;
    }

    @Override
    protected boolean release(double mx, double my, int button) {
        if (dragging && !moved) {
            // a click on a waypoint centres it
            for (int i = 0; i < marks.size(); i++) {
                float[] k = marks.get(i);
                if (Math.abs(mx - k[0]) < 9 && Math.abs(my - k[1]) < 9) {
                    follow = false;
                    camX = markPts.get(i).x + 0.5;
                    camZ = markPts.get(i).z + 0.5;
                    dirty = true;
                    UiSound.play(UiSound.Kind.CLICK);
                    break;
                }
            }
        }
        dragging = false;
        return true;
    }

    @Override
    protected boolean scroll(double mx, double my, double amount) {
        zoom(amount > 0 ? 1 : -1, mx, my);
        return true;
    }

    private void recenter() {
        follow = true;
        dirty = true;
        UiSound.play(UiSound.Kind.CLICK);
    }

    private void switchLayer() {
        cave = !cave;
        if (cave) WorldMap.scanNow(mc, true);
        dirty = true;
        UiSound.play(UiSound.Kind.CLICK);
    }

    private void addWaypoint(int x, int z) {
        int y = WorldMap.heightAt(x, z, cave);
        if (y == Integer.MIN_VALUE) y = mc.player.getBlockY();
        List<Waypoints.Point> l = Waypoints.list();
        Waypoints.Point p = new Waypoints.Point("Waypoint " + (l.size() + 1), x, y + 1, z, Waypoints.dimension(), Waypoints.COLORS[l.size() % Waypoints.COLORS.length]);
        Waypoints.add(p);
        UiSound.play(UiSound.Kind.ON);
        net.slimeclient.util.McCompat.toast(2, "§a⚑ Waypoint added", p.name + " · " + x + " " + (y + 1) + " " + z + " · rename it with U");
    }

    private static int mapKeyCode() {
        try {
            return InputConstants.getKey(SlimeClient.mapKey.saveString()).getValue();
        } catch (Throwable t) {
            return InputConstants.KEY_M;
        }
    }

    @Override
    protected boolean key(int key, int mods) {
        if (key == InputConstants.KEY_ESCAPE || key == mapKeyCode()) {
            onClose();
            return true;
        }
        if (key == InputConstants.KEY_C) {
            recenter();
            return true;
        }
        if (key == InputConstants.KEY_TAB && !mc.level.dimensionType().hasCeiling()) {
            switchLayer();
            return true;
        }
        if (key == InputConstants.KEY_EQUALS || key == 334 /* keypad + */) {
            zoom(1, mx0 + mw / 2, my0 + mh / 2);
            return true;
        }
        if (key == InputConstants.KEY_MINUS || key == 333 /* keypad - */) {
            zoom(-1, mx0 + mw / 2, my0 + mh / 2);
            return true;
        }
        return false;
    }

    @Override
    public void onClose() {
        show(null);
    }

    @Override
    public void removed() {
        release();
        WorldMap.saveAll();
    }

    /** Dev test: look at a spot. */
    public void devView(double x, double z, int zoom) {
        follow = false;
        camX = x;
        camZ = z;
        zoomIdx = Math.max(0, Math.min(ZOOMS.length - 1, zoom));
        dirty = true;
    }
}
